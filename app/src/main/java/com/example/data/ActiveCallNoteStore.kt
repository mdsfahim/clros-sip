package com.example.data

import android.content.Context
import com.example.data.local.CallDirection
import com.example.data.local.CallNoteEntity
import com.example.sip.CallUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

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
 * Works seamlessly whether the user is viewing [com.example.CallActivity] or the in-app
 * [com.example.ui.screens.ActiveCallScreen] inside [com.example.MainActivity]. Every text edit
 * auto-saves to Room (`call_notes`) via [DialerRepository] with a short debounce, and when the
 * call completes the persisted note is linked to the newly inserted `callLogId`.
 */
object ActiveCallNoteStore {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var saveJob: Job? = null

    private val _draft = MutableStateFlow(ActiveCallNoteDraft())
    val draft: StateFlow<ActiveCallNoteDraft> = _draft.asStateFlow()

    /**
     * Ensures the draft is bound to the currently active [callState]. If a different call starts,
     * resets the draft cleanly without discarding any already-saved note for the previous call.
     */
    fun bindToCall(callState: CallUiState) {
        if (!callState.isActive) return
        val number = callState.remoteNumber.trim()
        if (number.isEmpty()) return
        val sessionKey = buildSessionKey(callState)
        val current = _draft.value
        if (current.callSessionKey == sessionKey) {
            // Update displayName if it resolved later during the call
            val resolvedName = callState.displayName.trim().takeIf { it.isNotBlank() }
            if (resolvedName != null && current.displayName.isNullOrBlank()) {
                _draft.value = current.copy(displayName = resolvedName)
            }
            return
        }
        saveJob?.cancel()
        val now = System.currentTimeMillis()
        val approxStart = if (callState.durationSeconds > 0) {
            now - (callState.durationSeconds * 1000L)
        } else {
            now
        }
        _draft.value = ActiveCallNoteDraft(
            callSessionKey = sessionKey,
            noteId = null,
            number = number,
            displayName = callState.displayName.trim().takeIf { it.isNotBlank() },
            direction = if (callState.isIncoming) CallDirection.INCOMING else CallDirection.OUTGOING,
            callTimestampMillis = approxStart,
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
        bindToCall(callState)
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
     * text, binds `callLogId` and exact `callTimestampMillis` to the persisted note, then resets
     * the live draft for the next call.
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
            val repo = DialerRepository(appCtx)
            val trimmed = snapshot.text.trim()
            if (trimmed.isEmpty()) {
                snapshot.noteId?.let { repo.deleteCallNoteById(it) }
                return@launch
            }
            repo.upsertCallNote(
                CallNoteEntity(
                    id = snapshot.noteId ?: 0L,
                    callLogId = callLogId.takeIf { it > 0L },
                    number = number.ifBlank { snapshot.number },
                    displayName = displayName?.takeIf { it.isNotBlank() } ?: snapshot.displayName,
                    noteText = trimmed,
                    callTimestampMillis = callTimestampMillis,
                    direction = direction.name,
                    updatedAtMillis = System.currentTimeMillis()
                )
            )
        }
    }

    /**
     * Called when a cellular SIM call ends: flushes any pending draft (timestamp-paired with the
     * Android system CallLog entry) and clears the active draft for the next call.
     */
    fun onSimCallEnded(context: Context) {
        val current = _draft.value
        if (current.callSessionKey.isBlank()) return
        saveJob?.cancel()
        val appCtx = context.applicationContext
        val snapshot = current
        _draft.value = ActiveCallNoteDraft()

        scope.launch {
            val repo = DialerRepository(appCtx)
            val trimmed = snapshot.text.trim()
            if (trimmed.isEmpty()) {
                snapshot.noteId?.let { repo.deleteCallNoteById(it) }
                return@launch
            }
            repo.upsertCallNote(
                CallNoteEntity(
                    id = snapshot.noteId ?: 0L,
                    callLogId = null,
                    number = snapshot.number,
                    displayName = snapshot.displayName,
                    noteText = trimmed,
                    callTimestampMillis = snapshot.callTimestampMillis.takeIf { it > 0L }
                        ?: System.currentTimeMillis(),
                    direction = snapshot.direction.name,
                    updatedAtMillis = System.currentTimeMillis()
                )
            )
        }
    }

    private suspend fun persistNow(appContext: Context, expectedSessionKey: String) {
        val current = _draft.value
        if (current.callSessionKey != expectedSessionKey || current.number.isBlank()) return
        val repo = DialerRepository(appContext)
        val trimmed = current.text.trim()
        if (trimmed.isEmpty()) {
            val existingId = current.noteId
            if (existingId != null) {
                repo.deleteCallNoteById(existingId)
            }
            if (_draft.value.callSessionKey == expectedSessionKey) {
                _draft.value = _draft.value.copy(
                    noteId = null,
                    isSaving = false,
                    isSaved = false
                )
            }
            return
        }
        val savedId = repo.upsertCallNote(
            CallNoteEntity(
                id = current.noteId ?: 0L,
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
        if (_draft.value.callSessionKey == expectedSessionKey) {
            _draft.value = _draft.value.copy(
                noteId = savedId,
                isSaving = false,
                isSaved = true
            )
        }
    }

    private fun buildSessionKey(callState: CallUiState): String {
        val kind = if (callState.isSimCall) "sim" else "sip"
        val dir = if (callState.isIncoming) "in" else "out"
        val canonical = DialerRepository.canonicalNumberKey(callState.remoteNumber)
            .ifEmpty { callState.remoteNumber.trim() }
        return "$kind:$dir:${callState.accountSlot}:$canonical"
    }
}
