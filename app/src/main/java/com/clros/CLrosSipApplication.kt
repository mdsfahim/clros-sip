package com.clros

import android.app.Application
import android.app.NotificationManager
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.clros.data.ActiveCallNoteStore
import com.clros.data.BangladeshNumberUtils
import com.clros.data.DialerRepository
import com.clros.data.SecureSessionStore
import com.clros.data.local.CallDirection
import com.clros.security.AppCryptoVault
import com.clros.security.ScreenPrivacyController
import com.clros.security.SecureLogger
import com.clros.sip.AccountOfflineReconnectEvent
import com.clros.sip.CallNotificationBuilder
import com.clros.sip.CallOverlayController
import com.clros.sip.OfflineMissedCheckDecision
import com.clros.sip.OverlayPermissionChecker
import com.clros.sip.SipBillingClient
import com.clros.sip.SipBillingFetchResult
import com.clros.sip.SipManager
import com.clros.telecom.MissedCallNotifier
import com.clros.telecom.SimCallBridge
import com.clros.ui.theme.ThemePreferenceController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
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
        val perfConfig = com.clros.data.DevicePerformanceProfile.init(applicationContext)
        AppCryptoVault.init(applicationContext)
        AppCryptoVault.configureCacheLimit(perfConfig.decryptCacheEntries)
        com.clros.ui.components.AvatarCacheManager.applyBudgets(
            photoCacheKb = perfConfig.photoCacheKb,
            waveAvatarCacheKb = perfConfig.waveAvatarCacheKb
        )
        val sessionStore = SecureSessionStore(applicationContext)
        com.clros.diagnostics.DiagnosticErrorLogger.installCrashHandler()
        // Frame-critical visual & privacy preferences remain synchronous to prevent launch flicker
        ScreenPrivacyController.setEnabled(sessionStore.isScreenPrivacyLockEnabled())
        ThemePreferenceController.setThemeMode(sessionStore.getAppThemeMode())
        ThemePreferenceController.setColorSource(sessionStore.getAppColorSource())
        ThemePreferenceController.setCustomColorShade(sessionStore.getCustomColorShade())
        ThemePreferenceController.setSurfaceTheme(sessionStore.getSurfaceTheme())
        ThemePreferenceController.setRealThemeEffectsEnabled(sessionStore.isRealThemeEffectsEnabled())

        val repository = DialerRepository.getInstance(applicationContext)
        val sipManager = SipManager.getInstance(applicationContext)
        // Register process-wide exact-digits contact resolvers immediately so incoming SIP & SIM
        // calls resolve saved contacts even when the app wakes in the background without UI.
        sipManager.setDisplayNameResolver { number ->
            com.clros.data.ExactContactLookup.findContactByExactDigits(applicationContext, number)?.displayName
        }
        sipManager.setPhotoUriResolver { number ->
            com.clros.data.ExactContactLookup.findContactByExactDigits(applicationContext, number)?.photoUri
        }
        SimCallBridge.setContactResolver { number ->
            val match = com.clros.data.ExactContactLookup.findContactByExactDigits(applicationContext, number)
            Pair(match?.displayName, match?.photoUri)
        }

        // Immediately prewarm saved Room call logs on IO (plain rows first) before deferred tasks
        appScope.launch {
            repository.warmUpCallLogsCache()
        }

        // Defer non-frame-critical startup work off the main thread for faster cold app open
        appScope.launch {
            // Pre-unwrap DEK immediately on IO so first Room read never stalls the UI thread
            AppCryptoVault.warmUp()
            if (perfConfig.backgroundInitDelayMs > 0L) {
                delay(perfConfig.backgroundInitDelayMs)
            }
            com.clros.diagnostics.DiagnosticErrorLogger.init(
                context = applicationContext,
                enabled = sessionStore.isDiagnosticLoggingEnabled()
            )
            (getSystemService(NotificationManager::class.java))?.let { nm ->
                CallNotificationBuilder.ensureChannels(applicationContext, nm)
            }
            com.clros.update.AppUpdateNotifier.ensureChannel(applicationContext)
            com.clros.update.AppUpdateManager.init(applicationContext)
            com.clros.update.AppUpdateCheckJobService.schedulePeriodicChecks(applicationContext)

            val autoRecord = sessionStore.isAutoRecordEnabled()
            val noiseCancel = sessionStore.isNoiseCancellationEnabled()
            val micBoostDb = sessionStore.getMicBoostDb()
            sipManager.setAutoRecordEnabled(autoRecord)
            sipManager.setNoiseCancellationEnabled(noiseCancel)
            sipManager.setMicBoostDb(micBoostDb)
            sipManager.setNetworkQualityMode(sessionStore.getSipNetworkQualityMode())

            SimCallBridge.init(applicationContext)
            SimCallBridge.setAutoRecordEnabled(autoRecord)
            SimCallBridge.setNoiseCancellationEnabled(noiseCancel)

            val overlayEnabled = sessionStore.isFloatingOverlayEnabled() &&
                OverlayPermissionChecker.hasVerifiedOverlayPermission(applicationContext, forceLiveProbe = false)
            CallOverlayController.setRuntimeOptIn(overlayEnabled)
            CallOverlayController.setRuntimeStyle(sessionStore.getFloatingOverlayStyle())
            CallOverlayController.setRuntimeThemeMode(sessionStore.getFloatingOverlayThemeMode())

            repository.encryptLegacyPlaintextRowsIfNeeded()
            com.clros.telecom.ScheduledCallReminderManager.rescheduleAllUpcomingBlocking(applicationContext)
        }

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

        // Offline Missed Call Alert for BanglaCall & Weblink:
        // - Requires >= 30s offline (anti-flicker) and runs at most once per 10-minute window per account
        // - Waits a 5s settle delay to verify link stability before hitting the portal
        // - Staggers multiple accounts sequentially (3s apart) to prevent burst logins
        // - Enforces 12 checks/24h cap, exponential backoff on transient failures, and immediate
        //   circuit-breaker pause on auth rejection or HTTP 429 rate-limiting until recovery.
        val queuedOrInFlightOfflineChecks = java.util.Collections.synchronizedSet(mutableSetOf<String>())
        val offlineReconnectQueue = Channel<AccountOfflineReconnectEvent>(capacity = Channel.UNLIMITED)

        appScope.launch {
            sipManager.accountReconnectedAfterOffline.collect { reconnect ->
                val account = reconnect.account
                if (!sessionStore.isOfflineMissedCheckEnabled()) return@collect
                if (SipBillingClient.detectBillingProvider(account) == null) return@collect
                if (sessionStore.getBalanceConsent(account.id) != com.clros.sip.SipBalanceConsent.ENABLED) return@collect
                if (!queuedOrInFlightOfflineChecks.add(account.id)) return@collect
                val sent = offlineReconnectQueue.trySend(reconnect).isSuccess
                if (!sent) {
                    queuedOrInFlightOfflineChecks.remove(account.id)
                }
            }
        }

        appScope.launch {
            var lastServerCheckAttemptAtMillis = 0L
            for (reconnect in offlineReconnectQueue) {
                val account = reconnect.account
                try {
                    if (!sessionStore.isOfflineMissedCheckEnabled()) continue
                    val provider = SipBillingClient.detectBillingProvider(account) ?: continue
                    if (sessionStore.getBalanceConsent(account.id) != com.clros.sip.SipBalanceConsent.ENABLED) continue

                    // Wait brief settle delay so flapping connections abort locally without server traffic
                    val elapsedSinceReconnect = (System.currentTimeMillis() - reconnect.reconnectedAtMillis)
                        .coerceAtLeast(0L)
                    val remainingSettleMs = SipBillingClient.OFFLINE_MISSED_SETTLE_DELAY_MS - elapsedSinceReconnect
                    if (remainingSettleMs > 0L) {
                        delay(remainingSettleMs)
                    }
                    if (!sessionStore.isOfflineMissedCheckEnabled()) continue
                    if (sessionStore.getBalanceConsent(account.id) != com.clros.sip.SipBalanceConsent.ENABLED) continue
                    if (!sipManager.isAccountCurrentlyRegistered(account.id)) continue

                    // Stagger sequential checks if multiple accounts reconnected together
                    if (lastServerCheckAttemptAtMillis > 0L) {
                        val elapsedSincePrevAccount = (System.currentTimeMillis() - lastServerCheckAttemptAtMillis)
                            .coerceAtLeast(0L)
                        val remainingStaggerMs =
                            SipBillingClient.OFFLINE_MISSED_MULTI_ACCOUNT_STAGGER_MS - elapsedSincePrevAccount
                        if (remainingStaggerMs > 0L) {
                            delay(remainingStaggerMs)
                        }
                        if (!sessionStore.isOfflineMissedCheckEnabled()) continue
                        if (sessionStore.getBalanceConsent(account.id) != com.clros.sip.SipBalanceConsent.ENABLED) continue
                        if (!sipManager.isAccountCurrentlyRegistered(account.id)) continue
                    }

                    val now = System.currentTimeMillis()
                    val intervalMs = SipBillingClient.offlineMissedCheckIntervalMs(
                        sessionStore.getOfflineMissedCheckMinutes()
                    )
                    val safetyState = sessionStore.getOfflineMissedCheckSafetyState(account.id)
                    val decision = SipBillingClient.evaluateOfflineMissedCallSafety(
                        wentOfflineAtMillis = reconnect.wentOfflineAtMillis,
                        safetyState = safetyState,
                        nowMillis = now,
                        minOfflineMs = intervalMs,
                        cooldownMs = intervalMs
                    )
                    if (decision != OfflineMissedCheckDecision.ALLOWED) continue

                    // Stamp attempt BEFORE network request so flapping or restarts never cause rapid checks
                    val stampedState = SipBillingClient.recordOfflineMissedCheckAttempt(safetyState, now)
                    sessionStore.saveOfflineMissedCheckSafetyState(account.id, stampedState)
                    lastServerCheckAttemptAtMillis = now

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
                    when (result) {
                        is SipBillingFetchResult.Success -> {
                            sessionStore.saveOfflineMissedCheckSafetyState(
                                account.id,
                                SipBillingClient.recordOfflineMissedCheckSuccess(stampedState)
                            )
                            sessionStore.setBillingToken(account.id, result.token)
                            sessionStore.saveCachedBillingSnapshot(account.id, result.balance, now)
                            com.clros.sip.SipForegroundService.refreshNotification()

                            val notifiedUuids = sessionStore.getNotifiedOfflineMissedUuids()
                            val windowStart = reconnect.wentOfflineAtMillis - 120_000L
                            val savedAccounts = sessionStore.getSavedSession()?.accounts.orEmpty()
                            val slotIdx = (savedAccounts.indexOfFirst { it.id == account.id }.takeIf { it >= 0 } ?: 0) + 1
                            val accountLabel = account.callLineLabel(slotIdx)

                            val cdrEntries = if (result.cdrEntries.isNotEmpty()) {
                                result.cdrEntries
                            } else {
                                SipBillingClient.fetchCdrPage(
                                    provider = provider,
                                    token = result.token,
                                    dateFromMillis = windowStart,
                                    dateToMillis = now,
                                    page = 1,
                                    perPage = 25
                                )
                            }

                            val candidateMissedDrafts = cdrEntries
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
                        is SipBillingFetchResult.Failure -> {
                            if (result.isAuthError) {
                                sessionStore.setBillingToken(account.id, null)
                            }
                            val failedState = SipBillingClient.recordOfflineMissedCheckFailure(
                                state = stampedState,
                                isAuthError = result.isAuthError,
                                isRateLimited = result.isRateLimited,
                                nowMillis = System.currentTimeMillis()
                            )
                            sessionStore.saveOfflineMissedCheckSafetyState(account.id, failedState)
                            SecureLogger.w(
                                "OfflineMissedCheck",
                                "Missed-call check failed for ${provider.id} (paused=${failedState.pausedUntilRecovery}, failures=${failedState.consecutiveFailures})"
                            )
                        }
                    }
                } finally {
                    queuedOrInFlightOfflineChecks.remove(account.id)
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

        appScope.launch {
            val callingMode = sessionStore.getCallingMode()
            val saved = sessionStore.getSavedSession()
            val sipEffectivelyEnabled = callingMode != com.clros.sip.AppCallingMode.DEFAULT_DIALER_PLUS_SIP ||
                sessionStore.isSipFeatureEnabled()
            sipManager.setSipFeatureEnabled(sipEffectivelyEnabled, savedAccounts = saved?.accounts.orEmpty())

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

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        when (com.clros.data.DevicePerformanceProfile.resolveTrimAction(level)) {
            com.clros.data.MemoryTrimAction.CLEAR_ALL -> {
                com.clros.ui.components.AvatarCacheManager.trimMemory(clearAll = true)
                AppCryptoVault.trimMemory(clearAll = true)
                DialerRepository.getInstance(applicationContext).clearMemoryCaches()
            }
            com.clros.data.MemoryTrimAction.TRIM_HALF -> {
                com.clros.ui.components.AvatarCacheManager.trimMemory(clearAll = false)
                AppCryptoVault.trimMemory(clearAll = false)
            }
            com.clros.data.MemoryTrimAction.NONE -> Unit
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        com.clros.ui.components.AvatarCacheManager.trimMemory(clearAll = true)
        AppCryptoVault.trimMemory(clearAll = true)
        DialerRepository.getInstance(applicationContext).clearMemoryCaches()
    }
}
