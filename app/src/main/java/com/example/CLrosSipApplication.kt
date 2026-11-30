package com.example

import android.app.Application
import android.net.Uri
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.example.data.BangladeshNumberUtils
import com.example.data.DialerRepository
import com.example.data.SecureSessionStore
import com.example.data.local.CallDirection
import com.example.security.AppCryptoVault
import com.example.security.ScreenPrivacyController
import com.example.sip.CallOverlayController
import com.example.sip.OverlayPermissionChecker
import com.example.sip.SipManager
import com.example.telecom.MissedCallNotifier
import com.example.telecom.OemRecordingHelper
import com.example.telecom.SimCallBridge
import com.example.ui.theme.ThemePreferenceController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Application entry point wiring process-wide lifecycle observation and Room persistence for
 * completed SIP call logs and SIM/SIP call recordings — ensuring calls handled exclusively via
 * [CallActivity] or background services are always logged and saved cleanly.
 */
class CLrosSipApplication : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        AppCryptoVault.init(applicationContext)
        val sessionStore = SecureSessionStore(applicationContext)
        ScreenPrivacyController.setEnabled(sessionStore.isScreenPrivacyLockEnabled())
        ThemePreferenceController.setThemeMode(sessionStore.getAppThemeMode())
        ThemePreferenceController.setColorSource(sessionStore.getAppColorSource())
        ThemePreferenceController.setCustomColorShade(sessionStore.getCustomColorShade())
        val repository = DialerRepository(applicationContext)
        appScope.launch {
            repository.encryptLegacyPlaintextRowsIfNeeded()
        }
        val sipManager = SipManager.getInstance(applicationContext)

        val autoRecord = sessionStore.isAutoRecordEnabled()
        sipManager.setAutoRecordEnabled(autoRecord)
        SimCallBridge.init(applicationContext)
        SimCallBridge.setAutoRecordEnabled(autoRecord)
        SimCallBridge.setSimSpeakerAssistEnabled(sessionStore.isSimSpeakerAssistEnabled())
        SimCallBridge.setPreferredAudioSource(sessionStore.getSimRecordAudioSource())

        val overlayEnabled = sessionStore.isFloatingOverlayEnabled() &&
            OverlayPermissionChecker.hasVerifiedOverlayPermission(applicationContext, forceLiveProbe = true)
        CallOverlayController.setRuntimeOptIn(overlayEnabled)

        // Persist completed SIP calls even if MainActivity / DialerViewModel was never opened
        appScope.launch {
            sipManager.completedCalls.collect { event ->
                val direction = when {
                    event.isIncoming && !event.wasConnected -> CallDirection.MISSED
                    event.isIncoming -> CallDirection.INCOMING
                    else -> CallDirection.OUTGOING
                }
                val statusLabel = BangladeshNumberUtils.formatCallStatusLabel(
                    direction = direction,
                    durationSeconds = event.durationSeconds,
                    ringDurationSeconds = event.ringDurationSeconds,
                    wasConnected = event.wasConnected
                )
                repository.logCall(
                    number = event.number,
                    displayName = event.displayName,
                    direction = direction,
                    durationSeconds = event.durationSeconds,
                    statusLabel = statusLabel,
                    accountSlot = event.accountSlot
                )
                if (event.wasConnected) {
                    sessionStore.incrementCompletedCallCount()
                }
                if (direction == CallDirection.MISSED) {
                    MissedCallNotifier.recordAndShowSipMissedCall(
                        context = applicationContext,
                        number = event.number,
                        displayName = event.displayName,
                        accountSlot = event.accountSlot
                    )
                }
            }
        }

        // Persist completed SIP & SIM recordings even if only CallActivity was opened
        appScope.launch {
            sipManager.completedRecordings.collect { rec ->
                val direction = if (rec.isIncoming) CallDirection.INCOMING else CallDirection.OUTGOING
                repository.saveRecording(
                    filePath = rec.filePath,
                    callerNumber = rec.callerNumber,
                    callerName = rec.callerName,
                    accountSlot = rec.accountSlot,
                    accountLabel = rec.accountLabel,
                    direction = direction,
                    durationSeconds = rec.durationSeconds,
                    fileSizeBytes = rec.fileSizeBytes
                )
                sessionStore.incrementSuccessfulRecordingCount()
            }
        }

        appScope.launch {
            SimCallBridge.completedRecordings.collect { rec ->
                val direction = if (rec.isIncoming) CallDirection.INCOMING else CallDirection.OUTGOING
                repository.saveRecording(
                    filePath = rec.filePath,
                    callerNumber = rec.callerNumber,
                    callerName = rec.callerName,
                    accountSlot = rec.accountSlot,
                    accountLabel = rec.accountLabel,
                    direction = direction,
                    durationSeconds = rec.durationSeconds,
                    fileSizeBytes = rec.fileSizeBytes
                )
                sessionStore.incrementSuccessfulRecordingCount()
            }
        }

        // Flag one-time setup suggestion only if Android actually restricted SIM recording
        appScope.launch {
            SimCallBridge.simRecordingRestrictedEvents.collect {
                if (!sessionStore.hasShownRecordingSetupSuggestion()) {
                    sessionStore.setPendingRecordingSetupSuggestion(true)
                }
            }
        }

        // Track completed connected SIM calls & import newly saved files from a linked OEM recordings folder
        appScope.launch {
            SimCallBridge.simCallEndedEvents.collect { ended ->
                sessionStore.incrementCompletedCallCount()
                val folderRaw = sessionStore.getOemRecordingsFolderUri()?.takeIf { it.isNotBlank() }
                    ?: return@collect
                delay(2_500L)
                runCatching {
                    val existingPaths = repository.recordings.first().map { it.filePath }.toSet()
                    val imported = OemRecordingHelper.importRecordingsFromFolder(
                        context = applicationContext,
                        treeUri = Uri.parse(folderRaw),
                        existingPaths = existingPaths
                    )
                    val endedDir = if (ended.isIncoming) CallDirection.INCOMING else CallDirection.OUTGOING
                    val nowMs = System.currentTimeMillis()
                    imported.forEach { rec ->
                        val isLikelyThisCall = (nowMs - rec.createdAtMillis) in -10_000L..120_000L ||
                            DialerRepository.numbersMatch(rec.callerNumber, ended.remoteNumber)
                        val number = if (isLikelyThisCall && ended.remoteNumber.isNotBlank() &&
                            rec.callerNumber.filter { it.isDigit() }.length < 5
                        ) {
                            ended.remoteNumber
                        } else {
                            rec.callerNumber
                        }
                        val name = if (isLikelyThisCall && !ended.displayName.isNullOrBlank()) {
                            ended.displayName
                        } else {
                            rec.callerName
                        }
                        repository.saveRecording(
                            filePath = rec.filePath,
                            callerNumber = number,
                            callerName = name,
                            accountSlot = if (isLikelyThisCall) ended.accountSlot else 1,
                            accountLabel = rec.sourceLabel,
                            direction = if (isLikelyThisCall) endedDir else CallDirection.INCOMING,
                            durationSeconds = rec.durationSeconds,
                            fileSizeBytes = rec.fileSizeBytes,
                            createdAtMillis = rec.createdAtMillis
                        )
                    }
                }
            }
        }

        val callingMode = sessionStore.getCallingMode()
        val sipEffectivelyEnabled = callingMode != com.example.sip.AppCallingMode.DEFAULT_DIALER_PLUS_SIP ||
            sessionStore.isSipFeatureEnabled()
        sipManager.setSipFeatureEnabled(sipEffectivelyEnabled, savedAccounts = sessionStore.getSavedSession()?.accounts.orEmpty())

        val saved = sessionStore.getSavedSession()
        if (sipEffectivelyEnabled &&
            saved != null &&
            saved.accounts.isNotEmpty() &&
            sipManager.accountStatus.value.configuredCount == 0
        ) {
            sipManager.syncAccounts(
                accounts = saved.accounts,
                goOnline = true,
                pausedIds = sessionStore.getPausedSipAccountIds()
            )
        }

        ProcessLifecycleOwner.get().lifecycle.addObserver(
            object : DefaultLifecycleObserver {
                override fun onStart(owner: LifecycleOwner) {
                    sipManager.setAppInForeground(true)
                }

                override fun onStop(owner: LifecycleOwner) {
                    sipManager.setAppInForeground(false)
                }
            }
        )
    }
}
