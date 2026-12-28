package com.clros.data

import android.content.Context
import com.clros.data.local.CallDirection
import com.clros.data.local.CallNoteEntity
import com.clros.sip.CallUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap

data class ActiveCallNoteDraft(
    val callSessionKey: String = "",
    val noteId: Long? = null,
    val number: String = "",
    val displayName: String? = null,
    val direction: CallDirection = CallDirection.OUTGOING,
    val callTimestampMillis: Long = 0L,
    val text: String = "",
    val isSaving: Boolean = false,
    val isSaved: Boolean = false
)

/**
 * Process-wide auto-saving note draft store for live calls (both SIP and SIM).
 *
 * Uses a per-call `callSessionId` in [callSessionKey] and serializes all Room mutations with a
 * [Mutex] (`sessionNoteIds`) so concurrent typing debounces, Done-flushes, and call-end events can
 * never insert duplicate notes or leak a draft from one call into a subsequent call to the same number.
 */
object ActiveCallNoteStore {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val persistMutex = Mutex()
    private val sessionNoteIds = ConcurrentHashMap<String, Long>()
    private var saveJob: Job? = null

    private val _draft = MutableStateFlow(ActiveCallNoteDraft())
    val draft: StateFlow<ActiveCallNoteDraft> = _draft.asStateFlow()

    /**
     * Ensures the draft is bound to the currently active [callState]. If a different call starts,
     * finalizes any pending text for the previous session first, then resets cleanly for the new call.
     */
    fun bindToCall(callState: CallUiState, appContextForFlush: Context? = null) {
        if (!callState.isActive) return
        val number = callState.remoteNumber.trim()
        if (number.isEmpty()) return
        val sessionKey = buildSessionKey(callState)
        val current = _draft.value
        if (current.callSessionKey == sessionKey) {
            val resolvedName = callState.displayName.trim().takeIf { it.isNotBlank() }
            if (resolvedName != null && current.displayName.isNullOrBlank()) {
                _draft.value = current.copy(displayName = resolvedName)
            }
            val exactStart = callState.callStartedAtMillis
            if (exactStart > 0L && current.callTimestampMillis != exactStart) {
                _draft.value = _draft.value.copy(callTimestampMillis = exactStart)
            }
            return
        }

        // Flush previous call draft cleanly if a new call replaced it before end callback ran
        val ctx = appContextForFlush?.applicationContext
        if (ctx != null && current.callSessionKey.isNotBlank() && current.number.isNotBlank()) {
            val staleSnapshot = current
            scope.launch {
                finalizeSnapshotLocked(
                    appContext = ctx,
                    snapshot = staleSnapshot,
                    callLogId = null,
                    numberOverride = staleSnapshot.number,
                    displayNameOverride = staleSnapshot.displayName,
                    callTimestampOverride = staleSnapshot.callTimestampMillis,
                    directionOverride = staleSnapshot.direction
                )
            }
        }

        saveJob?.cancel()
        val now = System.currentTimeMillis()
        val callStart = callState.callStartedAtMillis.takeIf { it > 0L }
            ?: if (callState.durationSeconds > 0) now - (callState.durationSeconds * 1000L) else now

        _draft.value = ActiveCallNoteDraft(
            callSessionKey = sessionKey,
            noteId = sessionNoteIds[sessionKey],
            number = number,
            displayName = callState.displayName.trim().takeIf { it.isNotBlank() },
            direction = if (callState.isIncoming) CallDirection.INCOMING else CallDirection.OUTGOING,
            callTimestampMillis = callStart,
            text = "",
            isSaving = false,
            isSaved = false
        )
    }

    /**
     * Updates the active call note text and immediately schedules an encrypted Room auto-save.
     * Clearing all text removes the persisted note automatically.
     */
    fun updateNoteText(context: Context, callState: CallUiState, newText: String) {
        bindToCall(callState, appContextForFlush = context)
        val current = _draft.value
        if (current.number.isBlank()) return

        _draft.value = current.copy(
            text = newText,
            isSaving = true,
            isSaved = false
        )
        val appCtx = context.applicationContext
        val expectedKey = current.callSessionKey

        saveJob?.cancel()
        saveJob = scope.launch {
            delay(320L)
            persistNow(appCtx, expectedKey)
        }
    }

    /**
     * Immediately flushes any pending unsaved text (e.g. when closing the note sheet or hanging up).
     */
    fun flushSave(context: Context) {
        val current = _draft.value
        if (current.callSessionKey.isBlank() || current.number.isBlank()) return
        saveJob?.cancel()
        val appCtx = context.applicationContext
        val expectedKey = current.callSessionKey
        scope.launch {
            persistNow(appCtx, expectedKey)
        }
    }

    /**
     * Called when a SIP call finishes and its Room [callLogId] is inserted: flushes any unsaved
     * text, binds `callLogId` and exact `callTimestampMillis` to the single persisted note row,
     * then resets the live draft for the next call.
     */
    fun onSipCallCompleted(
        context: Context,
        number: String,
        displayName: String?,
        callLogId: Long,
        callTimestampMillis: Long,
        direction: CallDirection
    ) {
        val current = _draft.value
        if (current.number.isBlank()) return
        if (!DialerRepository.numbersMatch(current.number, number)) return

        saveJob?.cancel()
        val appCtx = context.applicationContext
        val snapshot = current
        _draft.value = ActiveCallNoteDraft()

        scope.launch {
            finalizeSnapshotLocked(
                appContext = appCtx,
                snapshot = snapshot,
                callLogId = callLogId.takeIf { it > 0L },
                numberOverride = number.ifBlank { snapshot.number },
                displayNameOverride = displayName?.takeIf { it.isNotBlank() } ?: snapshot.displayName,
                callTimestampOverride = callTimestampMillis,
                directionOverride = direction
            )
        }
    }

    /**
     * Called when a cellular SIM call ends (whether connected or not connected): finalizes any
     * saved or pending note with the call's exact start timestamp and clears the active draft so it
     * can never bleed into the next SIM call.
     */
    fun onSimCallEnded(context: Context, endedCallState: CallUiState? = null) {
        val current = _draft.value
        val expectedKey = endedCallState?.takeIf { it.remoteNumber.isNotBlank() }?.let(::buildSessionKey)
        if (current.callSessionKey.isBlank()) return
        if (expectedKey != null && current.callSessionKey != expectedKey) return

        saveJob?.cancel()
        val appCtx = context.applicationContext
        val snapshot = current
        _draft.value = ActiveCallNoteDraft()

        val exactStart = endedCallState?.callStartedAtMillis?.takeIf { it > 0L }
            ?: snapshot.callTimestampMillis.takeIf { it > 0L }
            ?: System.currentTimeMillis()

        scope.launch {
            finalizeSnapshotLocked(
                appContext = appCtx,
                snapshot = snapshot,
                callLogId = null,
                numberOverride = snapshot.number,
                displayNameOverride = snapshot.displayName,
                callTimestampOverride = exactStart,
                directionOverride = snapshot.direction
            )
        }
    }

    private suspend fun persistNow(appContext: Context, expectedSessionKey: String) {
        persistMutex.withLock {
            val current = _draft.value
            if (current.callSessionKey != expectedSessionKey || current.number.isBlank()) return@withLock
            val repo = DialerRepository.getInstance(appContext)
            val existingId = sessionNoteIds[expectedSessionKey] ?: current.noteId
            val trimmed = current.text.trim()
            if (trimmed.isEmpty()) {
                if (existingId != null) {
                    repo.deleteCallNoteById(existingId)
                    sessionNoteIds.remove(expectedSessionKey)
                }
                if (_draft.value.callSessionKey == expectedSessionKey) {
                    _draft.value = _draft.value.copy(
                        noteId = null,
                        isSaving = false,
                        isSaved = false
                    )
                }
                return@withLock
            }
            val savedId = repo.upsertCallNote(
                CallNoteEntity(
                    id = existingId ?: 0L,
                    callLogId = null,
                    number = current.number,
                    displayName = current.displayName,
                    noteText = trimmed,
                    callTimestampMillis = current.callTimestampMillis.takeIf { it > 0L }
                        ?: System.currentTimeMillis(),
                    direction = current.direction.name,
                    updatedAtMillis = System.currentTimeMillis()
                )
            )
            sessionNoteIds[expectedSessionKey] = savedId
            if (_draft.value.callSessionKey == expectedSessionKey) {
                _draft.value = _draft.value.copy(
                    noteId = savedId,
                    isSaving = false,
                    isSaved = true
                )
            }
        }
    }

    private suspend fun finalizeSnapshotLocked(
        appContext: Context,
        snapshot: ActiveCallNoteDraft,
        callLogId: Long?,
        numberOverride: String,
        displayNameOverride: String?,
        callTimestampOverride: Long,
        directionOverride: CallDirection
    ) {
        persistMutex.withLock {
            val repo = DialerRepository.getInstance(appContext)
            val existingId = sessionNoteIds.remove(snapshot.callSessionKey) ?: snapshot.noteId
            val trimmed = snapshot.text.trim()
            if (trimmed.isEmpty()) {
                if (existingId != null) {
                    repo.deleteCallNoteById(existingId)
                }
                return@withLock
            }
            repo.upsertCallNote(
                CallNoteEntity(
                    id = existingId ?: 0L,
                    callLogId = callLogId,
                    number = numberOverride,
                    displayName = displayNameOverride,
                    noteText = trimmed,
                    callTimestampMillis = callTimestampOverride,
                    direction = directionOverride.name,
                    updatedAtMillis = System.currentTimeMillis()
                )
            )
        }
    }

    private fun buildSessionKey(callState: CallUiState): String {
        val kind = if (callState.isSimCall) "sim" else "sip"
        val dir = if (callState.isIncoming) "in" else "out"
        val canonical = DialerRepository.canonicalNumberKey(callState.remoteNumber)
            .ifEmpty { callState.remoteNumber.trim() }
        return "$kind:$dir:${callState.accountSlot}:$canonical:${callState.callSessionId}"
    }
}
