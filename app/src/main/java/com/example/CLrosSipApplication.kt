package com.example

import android.app.Application
import android.app.NotificationManager
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.example.data.ActiveCallNoteStore
import com.example.data.BangladeshNumberUtils
import com.example.data.DialerRepository
import com.example.data.SecureSessionStore
import com.example.data.local.CallDirection
import com.example.security.AppCryptoVault
import com.example.security.ScreenPrivacyController
import com.example.sip.CallNotificationBuilder
import com.example.sip.CallOverlayController
import com.example.sip.OverlayPermissionChecker
import com.example.sip.SipBillingClient
import com.example.sip.SipBillingFetchResult
import com.example.sip.SipManager
import com.example.telecom.MissedCallNotifier
import com.example.telecom.SimCallBridge
import com.example.ui.theme.ThemePreferenceController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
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
        (getSystemService(NotificationManager::class.java))?.let { nm ->
            CallNotificationBuilder.ensureChannels(applicationContext, nm)
        }
        com.example.update.AppUpdateNotifier.ensureChannel(applicationContext)
        com.example.update.AppUpdateManager.init(applicationContext)
        com.example.update.AppUpdateCheckJobService.schedulePeriodicChecks(applicationContext)
        val sessionStore = SecureSessionStore(applicationContext)
        ScreenPrivacyController.setEnabled(sessionStore.isScreenPrivacyLockEnabled())
        ThemePreferenceController.setThemeMode(sessionStore.getAppThemeMode())
        ThemePreferenceController.setColorSource(sessionStore.getAppColorSource())
        ThemePreferenceController.setCustomColorShade(sessionStore.getCustomColorShade())
        val repository = DialerRepository(applicationContext)
        appScope.launch {
            repository.encryptLegacyPlaintextRowsIfNeeded()
            com.example.telecom.ScheduledCallReminderManager.rescheduleAllUpcomingBlocking(applicationContext)
        }
        val sipManager = SipManager.getInstance(applicationContext)

        val autoRecord = sessionStore.isAutoRecordEnabled()
        val noiseCancel = sessionStore.isNoiseCancellationEnabled()
        sipManager.setAutoRecordEnabled(autoRecord)
        sipManager.setNoiseCancellationEnabled(noiseCancel)
        SimCallBridge.init(applicationContext)
        SimCallBridge.setAutoRecordEnabled(autoRecord)
        SimCallBridge.setNoiseCancellationEnabled(noiseCancel)

        val overlayEnabled = sessionStore.isFloatingOverlayEnabled() &&
            OverlayPermissionChecker.hasVerifiedOverlayPermission(applicationContext, forceLiveProbe = true)
        CallOverlayController.setRuntimeOptIn(overlayEnabled)
        CallOverlayController.setRuntimeStyle(sessionStore.getFloatingOverlayStyle())
        CallOverlayController.setRuntimeThemeMode(sessionStore.getFloatingOverlayThemeMode())

        // Persist completed SIP calls even if MainActivity / DialerViewModel was never opened
        appScope.launch {
            sipManager.completedCalls.collect { event ->
                val direction = when {
                    event.isIncoming && !event.wasConnected -> CallDirection.MISSED
                    event.isIncoming -> CallDirection.INCOMING
                    else -> CallDirection.OUTGOING
                }
                val statusLabel = if (event.wasDeclined) {
                    "Declined"
                } else {
                    BangladeshNumberUtils.formatCallStatusLabel(
                        direction = direction,
                        durationSeconds = event.durationSeconds,
                        ringDurationSeconds = event.ringDurationSeconds,
                        wasConnected = event.wasConnected
                    )
                }
                val callTimestamp = System.currentTimeMillis()
                val insertedLogId = repository.logCall(
                    number = event.number,
                    displayName = event.displayName,
                    direction = direction,
                    durationSeconds = event.durationSeconds,
                    statusLabel = statusLabel,
                    accountSlot = event.accountSlot,
                    timestampMillis = callTimestamp
                )
                ActiveCallNoteStore.onSipCallCompleted(
                    context = applicationContext,
                    number = event.number,
                    displayName = event.displayName,
                    callLogId = insertedLogId,
                    callTimestampMillis = callTimestamp,
                    direction = direction
                )
                if (event.wasConnected) {
                    sessionStore.incrementCompletedCallCount()
                }
                // Never show a missed-call notification when the user explicitly declined the call
                if (direction == CallDirection.MISSED && !event.wasDeclined) {
                    MissedCallNotifier.recordAndShowSipMissedCall(
                        context = applicationContext,
                        number = event.number,
                        displayName = event.displayName,
                        accountSlot = event.accountSlot
                    )
                }
            }
        }

        // Offline Missed Call Alert: when a supported SIP account returns online after >= 10 minutes
        // offline (guarded by a 30-minute per-account cooldown), check server CDRs once and notify.
        appScope.launch {
            val inFlightOfflineChecks = java.util.Collections.synchronizedSet(mutableSetOf<String>())
            sipManager.accountReconnectedAfterOffline.collect { reconnect ->
                val account = reconnect.account
                val provider = SipBillingClient.detectBillingProvider(account) ?: return@collect
                val now = System.currentTimeMillis()
                val lastCheck = sessionStore.getLastOfflineMissedCheckAtMillis(account.id)
                if (!SipBillingClient.shouldCheckOfflineMissedCalls(
                        wentOfflineAtMillis = reconnect.wentOfflineAtMillis,
                        lastCheckAtMillis = lastCheck,
                        nowMillis = now
                    )
                ) {
                    return@collect
                }
                if (!inFlightOfflineChecks.add(account.id)) return@collect
                // Stamp cooldown immediately so unstable/flapping networks never repeat server requests
                sessionStore.setLastOfflineMissedCheckAtMillis(account.id, now)

                launch {
                    try {
                        val effectivePassword = sessionStore.getBillingPasswordOverride(account.id)
                            ?: account.password
                        val cachedToken = sessionStore.getBillingToken(account.id)
                        val result = SipBillingClient.fetchBalanceAndCdr(
                            provider = provider,
                            username = account.username,
                            password = effectivePassword,
                            cachedToken = cachedToken,
                            includeCdr = true
                        )
                        if (result is SipBillingFetchResult.Success) {
                            sessionStore.setBillingToken(account.id, result.token)
                            sessionStore.saveCachedBillingSnapshot(account.id, result.balance, now)

                            val notifiedUuids = sessionStore.getNotifiedOfflineMissedUuids()
                            val windowStart = reconnect.wentOfflineAtMillis - 120_000L
                            val savedAccounts = sessionStore.getSavedSession()?.accounts.orEmpty()
                            val slotIdx = (savedAccounts.indexOfFirst { it.id == account.id }.takeIf { it >= 0 } ?: 0) + 1
                            val accountLabel = account.callLineLabel(slotIdx)

                            val candidateMissedDrafts = result.cdrEntries
                                .filter { entry ->
                                    entry.timestampMillis >= windowStart &&
                                        entry.callUuid !in notifiedUuids &&
                                        SipBillingClient.isServerMissedCallCdr(entry, account.username)
                                }
                                .mapNotNull { entry ->
                                    SipBillingClient.toCallLogDraft(
                                        entry = entry,
                                        ownUsername = account.username,
                                        accountSlot = slotIdx
                                    )
                                }
                                .filter { it.direction == CallDirection.MISSED }

                            if (candidateMissedDrafts.isNotEmpty()) {
                                val unmatched = repository.findUnmatchedCdrDrafts(candidateMissedDrafts)
                                if (unmatched.isNotEmpty()) {
                                    repository.importCdrCallLogs(unmatched)
                                    sessionStore.markOfflineMissedUuidsNotified(unmatched.map { it.cdrUuid })
                                    sessionStore.markCdrUuidsImported(unmatched.map { it.cdrUuid })
                                    MissedCallNotifier.showOfflineMissedCallsNotification(
                                        context = applicationContext,
                                        items = unmatched.map { draft ->
                                            MissedCallNotifier.OfflineMissedCallItem(
                                                number = draft.number,
                                                displayName = null,
                                                accountSlot = draft.accountSlot,
                                                accountLabel = accountLabel,
                                                timestampMillis = draft.timestampMillis
                                            )
                                        }
                                    )
                                } else {
                                    sessionStore.markOfflineMissedUuidsNotified(candidateMissedDrafts.map { it.cdrUuid })
                                }
                            }
                        }
                    } finally {
                        inFlightOfflineChecks.remove(account.id)
                    }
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

        // Track completed connected SIM calls for usage
        appScope.launch {
            SimCallBridge.simCallEndedEvents.collect {
                sessionStore.incrementCompletedCallCount()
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
