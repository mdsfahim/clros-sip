package com.clros.sip

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.DrawableRes
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.clros.CallActivity
import com.clros.R
import com.clros.data.BangladeshNumberUtils
import com.clros.data.SecureSessionStore
import com.clros.data.SipNotificationDisplayMode
import com.clros.simbalance.BdSimOperator
import com.clros.simbalance.SimBalancePolicy
import com.clros.telecom.CallVibrationController
import com.clros.telecom.TelecomHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Persistent `phoneCall` Foreground Service keeping CLros Sip multi-account UDP SIP registration
 * alive in the background and presenting incoming/ongoing SIP calls identically to SIM calls:
 *
 * - Screen OFF / Locked: Full-screen incoming UI + high-priority CallStyle notification.
 * - Screen ON & Overlay ENABLED: Fixed top floating call popup + quiet CallStyle notification in
 *   the shade (NO duplicate heads-up banner, even after swiping up the popup).
 * - Screen ON & Overlay DISABLED: High-priority CallStyle notification banner sliding down from
 *   the status bar; minimized active calls remain accessible via the persistent ongoing call notification.
 * - Incoming Ringing: Single unified exclusive-focus ringtone + vibration controller that ignores
 *   transient notification ducking, keeps ringing across popup swipe-up, and silences on hardware
 *   volume/power buttons or the full-screen incoming Mute button.
 */
class SipForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var sipManager: SipManager
    private lateinit var notificationManager: NotificationManager
    private lateinit var audioManager: AudioManager
    private lateinit var overlayController: CallOverlayController
    private lateinit var sessionStore: SecureSessionStore
    private lateinit var mizuStore: MizuBalanceStore
    private var callWakeLock: PowerManager.WakeLock? = null
    private var callWifiLock: WifiManager.WifiLock? = null

    private var isIncomingRingingActive: Boolean = false
    private var activeRingSessionToken: Long = 0L
    private var activeRingtone: Ringtone? = null
    private var fallbackMediaPlayer: MediaPlayer? = null
    private var ringAudioFocusRequest: AudioFocusRequest? = null
    private var hardwareSilenceReceiverRegistered: Boolean = false
    private var lastObservedRingVolume: Int = -1
    private var incomingPopupShownForCall: Boolean = false
    private var fullScreenShownForCall: Boolean = false
    private var lastCallPostedAsBanner: Boolean = false

    private var lastCallPhase: CallPhase = CallPhase.IDLE
    private var lastServiceKey: String? = null
    private var lastCallKey: String? = null
    private var hasEnteredForeground: Boolean = false
    private var isObservingSipState: Boolean = false

    private val hardwareSilenceReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (!isIncomingRingingActive) return
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    sipManager.silenceIncomingRinger()
                }
                AudioManager.RINGER_MODE_CHANGED_ACTION -> {
                    val mode = audioManager.ringerMode
                    if (mode == AudioManager.RINGER_MODE_SILENT || mode == AudioManager.RINGER_MODE_VIBRATE) {
                        sipManager.silenceIncomingRinger()
                    }
                }
                ACTION_VOLUME_CHANGED -> {
                    val streamType = intent.getIntExtra(EXTRA_VOLUME_STREAM_TYPE, AudioManager.STREAM_RING)
                    if (streamType == AudioManager.STREAM_RING || streamType == AudioManager.STREAM_NOTIFICATION) {
                        val currentVol = runCatching { audioManager.getStreamVolume(AudioManager.STREAM_RING) }
                            .getOrDefault(lastObservedRingVolume)
                        if (lastObservedRingVolume < 0 || currentVol != lastObservedRingVolume) {
                            sipManager.silenceIncomingRinger()
                        }
                    }
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        sipManager = SipManager.getInstance(applicationContext)
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        CallNotificationBuilder.ensureChannels(this, notificationManager)

        sessionStore = SecureSessionStore(applicationContext)
        mizuStore = MizuBalanceStore(applicationContext)
        CallOverlayController.setRuntimeOptIn(sessionStore.isFloatingOverlayEnabled())
        CallOverlayController.setRuntimeStyle(sessionStore.getFloatingOverlayStyle())
        CallOverlayController.setRuntimeThemeMode(sessionStore.getFloatingOverlayThemeMode())
        overlayController = CallOverlayController(
            context = this,
            onAnswer = {
                if (com.clros.telecom.SimCallBridge.callState.value.isActive) {
                    com.clros.telecom.CrossCallCoordinator.answerCrossCallAndHoldCurrent(
                        context = applicationContext,
                        sipManager = sipManager,
                        targetLine = com.clros.telecom.ActiveCallLineType.SIP
                    )
                } else {
                    sipManager.answerCall()
                }
            },
            onDeclineOrHangup = {
                sipManager.hangup()
            },
            onToggleSpeaker = {
                sipManager.toggleSpeaker()
            },
            onExpandFullScreen = {
                val flags = CallOverlayPresentationPolicy.onExpandFullScreen()
                CallOverlayController.resetPopupDismissed()
                // Launch CallActivity BEFORE dismissing the visible overlay window so Android
                // 14–16 preserves the visible-window Background Activity Launch (BAL) exemption.
                CallActivity.launch(this)
                sipManager.setMinimized(
                    minimized = flags.isMinimized,
                    showFloatingOverlay = flags.showFloatingOverlay
                )
                overlayController.dismiss()
            },
            onSwipeUpDismiss = {
                // Popup hidden visually; ringtone keeps playing and notification + in-app bar remain active
                sipManager.onOverlaySwipedUp()
            }
        )
        sipManager.setBeforeCallAudioTransitionListener {
            stopIncomingRinging()
        }
        promoteToForeground(
            notificationId = SERVICE_NOTIFICATION_ID,
            notification = buildServiceNotification(sipManager.accountStatus.value)
        )
        if (restoreSessionIfNeeded() && sipManager.shouldKeepBackgroundServiceAliveNow()) {
            observeSipState()
        } else {
            stopAndHideServiceNotification()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_ANSWER -> {
                if (com.clros.telecom.SimCallBridge.callState.value.isActive) {
                    com.clros.telecom.CrossCallCoordinator.answerCrossCallAndHoldCurrent(
                        context = applicationContext,
                        sipManager = sipManager,
                        targetLine = com.clros.telecom.ActiveCallLineType.SIP
                    )
                } else {
                    sipManager.answerCall()
                }
            }

            ACTION_DECLINE, ACTION_HANGUP -> {
                sipManager.hangup()
            }

            ACTION_STOP -> {
                stopAndHideServiceNotification()
                return START_NOT_STICKY
            }

            else -> {
                if (!restoreSessionIfNeeded() || !sipManager.shouldKeepBackgroundServiceAliveNow()) {
                    stopAndHideServiceNotification()
                    return START_NOT_STICKY
                }
                if (!isObservingSipState) {
                    promoteToForeground(
                        notificationId = SERVICE_NOTIFICATION_ID,
                        notification = buildServiceNotification(sipManager.accountStatus.value)
                    )
                    observeSipState()
                }
            }
        }
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        if (!sipManager.shouldKeepBackgroundServiceAliveNow()) {
            stopAndHideServiceNotification()
            return
        }
        if (!restoreSessionIfNeeded() || !sipManager.shouldKeepBackgroundServiceAliveNow()) {
            stopAndHideServiceNotification()
            return
        }
        sipManager.refreshRegistrationIfLoggedIn()
        val currentCall = sipManager.callState.value
        if (currentCall.phase == CallPhase.IDLE) {
            runCatching {
                notificationManager.notify(
                    SERVICE_NOTIFICATION_ID,
                    buildServiceNotification(sipManager.accountStatus.value)
                )
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        sipManager.setBeforeCallAudioTransitionListener(null)
        stopIncomingRinging()
        overlayController.dismiss()
        clearIncomingOrActiveCallNotification()
        runCatching { notificationManager.cancel(SERVICE_NOTIFICATION_ID) }
        releaseWakeLock()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun restoreSessionIfNeeded(): Boolean {
        val store = sessionStore
        val sipFeatureEnabled = store.getCallingMode() != AppCallingMode.DEFAULT_DIALER_PLUS_SIP ||
            store.isSipFeatureEnabled()
        val savedAccounts = store.getSavedSession()?.accounts.orEmpty()
        val pausedIds = store.getPausedSipAccountIds()
        val hasActiveCall = sipManager.callState.value.isActive
        if (!sipFeatureEnabled && !hasActiveCall) {
            sipManager.setSipFeatureEnabled(false, savedAccounts = savedAccounts)
            return false
        }
        val currentStatus = sipManager.accountStatus.value
        if (currentStatus.configuredCount == 0 && currentStatus.state == SipConnectionState.OFFLINE) {
            if (savedAccounts.isNotEmpty()) {
                if (!SipManager.shouldKeepServiceAliveInBackground(
                        sipFeatureEnabled = sipFeatureEnabled,
                        accounts = savedAccounts,
                        pausedIds = pausedIds,
                        hasActiveCall = hasActiveCall
                    )
                ) {
                    return false
                }
                sipManager.syncAccounts(
                    accounts = savedAccounts,
                    goOnline = true,
                    pausedIds = pausedIds
                )
            } else if (!hasActiveCall) {
                return false
            }
        }
        return SipManager.shouldKeepServiceAliveInBackground(
            sipFeatureEnabled = sipFeatureEnabled,
            accounts = savedAccounts.ifEmpty {
                currentStatus.accounts.map {
                    SipAccountConfig(
                        id = it.id,
                        displayName = it.displayName,
                        username = it.username,
                        password = "",
                        receiveIncomingCalls = it.receiveIncomingCalls,
                        keepAliveInBackground = it.keepAliveInBackground
                    )
                }
            },
            pausedIds = pausedIds,
            hasActiveCall = hasActiveCall
        )
    }

    private fun observeSipState() {
        if (isObservingSipState) return
        isObservingSipState = true
        serviceScope.launch {
            val overlayVisualFlow = combine(
                CallOverlayController.runtimeStyle,
                CallOverlayController.runtimeThemeMode
            ) { style, themeMode -> style to themeMode }

            val overlayGateFlow = combine(
                CallOverlayController.runtimeOptIn,
                CallOverlayController.popupDismissed,
                overlayVisualFlow
            ) { optIn, dismissed, visual ->
                Triple(optIn, dismissed, visual)
            }

            val crossCallGateFlow = combine(
                com.clros.telecom.SimCallBridge.callState,
                com.clros.telecom.CrossCallCoordinator.preferredFocusedLine
            ) { simCall, preferredLine ->
                simCall.isActive to preferredLine
            }

            combine(
                sipManager.accountStatus,
                sipManager.callState,
                overlayGateFlow,
                SipTelecomBridge.incomingUiReadyToken,
                crossCallGateFlow
            ) { account, call, gate, telecomReadyToken, crossGate ->
                SipPresentationSnapshot(
                    account = account,
                    call = call,
                    overlayOptIn = gate.first,
                    popupDismissed = gate.second,
                    overlayStyle = gate.third.first,
                    overlayThemeMode = gate.third.second,
                    telecomIncomingUiReady = telecomReadyToken != null,
                    simCallActive = crossGate.first,
                    preferredFocusedLine = crossGate.second
                )
            }.collect { snap ->
                updateOverlayAndNotifications(
                    account = snap.account,
                    call = snap.call,
                    overlayOptIn = snap.overlayOptIn,
                    popupDismissed = snap.popupDismissed,
                    overlayStyle = snap.overlayStyle,
                    overlayThemeMode = snap.overlayThemeMode,
                    telecomIncomingUiReady = snap.telecomIncomingUiReady,
                    simCallActive = snap.simCallActive,
                    preferredFocusedLine = snap.preferredFocusedLine
                )
            }
        }
        serviceScope.launch {
            notificationPrefsRevision.collect {
                if (!sipManager.callState.value.isActive && !sipManager.shouldKeepBackgroundServiceAliveNow()) {
                    stopAndHideServiceNotification()
                    return@collect
                }
                val account = sipManager.accountStatus.value
                val serviceKey = buildServiceNotificationKey(account)
                if (serviceKey != lastServiceKey) {
                    lastServiceKey = serviceKey
                    runCatching {
                        notificationManager.notify(SERVICE_NOTIFICATION_ID, buildServiceNotification(account))
                    }
                }
            }
        }
        serviceScope.launch {
            CallScreenVisibility.hasOpenedForActiveCall.collect { opened ->
                if (opened && sipManager.callState.value.phase == CallPhase.INCOMING_RINGING) {
                    updateOverlayAndNotifications(
                        account = sipManager.accountStatus.value,
                        call = sipManager.callState.value,
                        overlayOptIn = CallOverlayController.runtimeOptIn.value,
                        popupDismissed = CallOverlayController.popupDismissed.value,
                        overlayStyle = CallOverlayController.runtimeStyle.value,
                        overlayThemeMode = CallOverlayController.runtimeThemeMode.value,
                        telecomIncomingUiReady = SipTelecomBridge.incomingUiReadyToken.value != null,
                        simCallActive = com.clros.telecom.SimCallBridge.callState.value.isActive,
                        preferredFocusedLine = com.clros.telecom.CrossCallCoordinator.preferredFocusedLine.value
                    )
                }
            }
        }
    }

    private fun updateOverlayAndNotifications(
        account: SipAccountStatus,
        call: CallUiState,
        overlayOptIn: Boolean,
        popupDismissed: Boolean,
        overlayStyle: FloatingOverlayStyle,
        overlayThemeMode: FloatingOverlayThemeMode,
        telecomIncomingUiReady: Boolean,
        simCallActive: Boolean,
        preferredFocusedLine: com.clros.telecom.ActiveCallLineType
    ) {
        val lockedOrOff = CallNotificationBuilder.isDeviceLockedOrScreenOff(this)

        if (call.phase != CallPhase.INCOMING_RINGING) {
            incomingPopupShownForCall = false
            fullScreenShownForCall = false
            if (!call.isActive && !simCallActive) {
                CallScreenVisibility.resetForIdle()
            }
        } else if (CallScreenVisibility.hasOpenedForActiveCall.value || CallScreenVisibility.isFullScreenVisible.value) {
            fullScreenShownForCall = true
        }

        // 1. Fixed top floating call popup ONLY when CallOverlayPresentationPolicy AND
        // CrossCallCoordinator permit SIP to own the overlay window (prevents dual SIM+SIP popups)
        val systemOverlayGranted = overlayController.canDrawOverlays()
        val crossOverlayAllowed = com.clros.telecom.CrossCallCoordinator.shouldSipShowOverlay(
            simActive = simCallActive,
            sipActive = call.isActive,
            preferredLine = preferredFocusedLine
        )
        val showOverlay = crossOverlayAllowed && CallOverlayPresentationPolicy.shouldDisplayFloatingOverlay(
            call = call,
            systemOverlayGranted = systemOverlayGranted,
            userOptedIn = overlayOptIn,
            popupDismissed = popupDismissed,
            isDeviceLockedOrScreenOff = lockedOrOff
        )
        val overlayActive = if (showOverlay) {
            overlayController.showOrUpdate(
                call = call,
                userOptedIn = true,
                style = overlayStyle,
                themeMode = overlayThemeMode
            )
        } else {
            overlayController.dismiss()
            false
        }
        if (call.phase == CallPhase.INCOMING_RINGING && overlayActive) {
            incomingPopupShownForCall = true
        }

        // 2. Sync foreground & system CallStyle notifications
        val serviceKey = buildServiceNotificationKey(account)

        when (call.phase) {
            CallPhase.INCOMING_RINGING -> {
                val useFullScreen = lockedOrOff && !call.isMinimized && !simCallActive && !fullScreenShownForCall
                // Keep quiet shade channel if overlay is active, user swiped up the floating popup,
                // OR full-screen CallActivity is visible / has already been opened for this call.
                val suppressedBannerAfterSwipe = popupDismissed && incomingPopupShownForCall
                val useBannerChannel = CallNotificationBuilder.shouldUseIncomingBannerChannel(
                    otherLineActive = simCallActive,
                    isDeviceLockedOrScreenOff = lockedOrOff,
                    overlayActive = overlayActive,
                    suppressedBannerAfterSwipe = suppressedBannerAfterSwipe,
                    fullScreenSuppressedForCall = fullScreenShownForCall
                )

                val callKey = "INCOMING|${call.remoteNumber}|${call.title}|${call.secondaryCallerIdName}|${call.accountSlot}|$useBannerChannel|$useFullScreen|$simCallActive"
                if (callKey != lastCallKey) {
                    val downgradingFromBanner = lastCallPostedAsBanner && !useBannerChannel
                    lastCallKey = callKey
                    lastCallPostedAsBanner = useBannerChannel
                    acquireWakeLock(timeoutMs = 90_000L)
                    val answerPending = createServiceActionPendingIntent(REQ_ACTION_ANSWER, ACTION_ANSWER)
                    val declinePending = createServiceActionPendingIntent(REQ_ACTION_DECLINE, ACTION_DECLINE)
                    if (downgradingFromBanner) {
                        // Anchor foreground service on the quiet status notification briefly and
                        // cancel the old banner ID so Android 12–16 / OEM skins dismiss the
                        // heads-up preview immediately instead of letting it linger over CallActivity.
                        promoteToForeground(
                            notificationId = SERVICE_NOTIFICATION_ID,
                            notification = buildServiceNotification(account)
                        )
                        runCatching { notificationManager.cancel(CALL_NOTIFICATION_ID) }
                    }
                    // Promote the silent CallStyle notification FIRST so NotificationManager
                    // finishes channel evaluation before ringtone playback begins.
                    promoteToForeground(
                        notificationId = CALL_NOTIFICATION_ID,
                        notification = CallNotificationBuilder.buildIncomingCallNotification(
                            context = this,
                            call = call,
                            useBannerChannel = useBannerChannel,
                            useFullScreenIntent = useFullScreen,
                            openCallRequestCode = REQ_OPEN_INCOMING_CALL,
                            answerIntent = answerPending,
                            declineIntent = declinePending
                        ),
                        fallbackNotification = CallNotificationBuilder.buildFallbackIncomingCallNotification(
                            context = this,
                            call = call,
                            useBannerChannel = useBannerChannel,
                            openCallRequestCode = REQ_OPEN_INCOMING_CALL,
                            answerIntent = answerPending,
                            declineIntent = declinePending
                        )
                    )
                    // Keep the SIP connection status notification visible separately while ringing
                    lastServiceKey = serviceKey
                    runCatching {
                        notificationManager.notify(
                            SERVICE_NOTIFICATION_ID,
                            buildServiceNotification(account)
                        )
                    }
                } else if (serviceKey != lastServiceKey) {
                    lastServiceKey = serviceKey
                    runCatching {
                        notificationManager.notify(
                            SERVICE_NOTIFICATION_ID,
                            buildServiceNotification(account)
                        )
                    }
                }

                // Never hijack active cellular SIM voice audio with SIP ringtone playback;
                // the CallActivity cross-call switcher banner & notification handle alerting cleanly.
                if (!call.isRingerMuted && !simCallActive) {
                    if (telecomIncomingUiReady) {
                        startIncomingRinging()
                    }
                } else {
                    stopIncomingRinging()
                }
            }

            CallPhase.OUTGOING_CALLING, CallPhase.CONNECTED, CallPhase.ON_HOLD -> {
                stopIncomingRinging()
                lastCallPostedAsBanner = false
                val callKey = "${call.phase}|${call.remoteNumber}|${call.title}|${call.secondaryCallerIdName}|${call.isMuted}|${call.isRecording}"
                if (callKey != lastCallKey) {
                    lastCallKey = callKey
                    acquireWakeLock(timeoutMs = 3_600_000L)
                    val hangupPending = createServiceActionPendingIntent(REQ_ACTION_HANGUP, ACTION_HANGUP)
                    promoteToForeground(
                        notificationId = CALL_NOTIFICATION_ID,
                        notification = CallNotificationBuilder.buildOngoingCallNotification(
                            context = this,
                            call = call,
                            openCallRequestCode = REQ_OPEN_ACTIVE_CALL,
                            hangupIntent = hangupPending
                        ),
                        fallbackNotification = CallNotificationBuilder.buildFallbackOngoingCallNotification(
                            context = this,
                            call = call,
                            openCallRequestCode = REQ_OPEN_ACTIVE_CALL,
                            hangupIntent = hangupPending
                        )
                    )
                    // Keep the SIP connection status notification open separately during active SIP calls
                    lastServiceKey = serviceKey
                    runCatching {
                        notificationManager.notify(
                            SERVICE_NOTIFICATION_ID,
                            buildServiceNotification(account)
                        )
                    }
                } else if (serviceKey != lastServiceKey) {
                    lastServiceKey = serviceKey
                    runCatching {
                        notificationManager.notify(
                            SERVICE_NOTIFICATION_ID,
                            buildServiceNotification(account)
                        )
                    }
                }
            }

            CallPhase.IDLE -> {
                stopIncomingRinging()
                if (!sipManager.shouldKeepBackgroundServiceAliveNow()) {
                    stopAndHideServiceNotification()
                    return
                }
                if (lastCallPhase != CallPhase.IDLE) {
                    lastCallKey = null
                    lastServiceKey = serviceKey
                    releaseWakeLock()
                    promoteToForeground(
                        notificationId = SERVICE_NOTIFICATION_ID,
                        notification = buildServiceNotification(account)
                    )
                    clearIncomingOrActiveCallNotification()
                } else if (serviceKey != lastServiceKey) {
                    lastServiceKey = serviceKey
                    runCatching {
                        notificationManager.notify(
                            SERVICE_NOTIFICATION_ID,
                            buildServiceNotification(account)
                        )
                    }
                }
            }
        }
        lastCallPhase = call.phase
    }

    private fun startIncomingRinging() {
        if (isIncomingRingingActive) return
        isIncomingRingingActive = true
        val sessionToken = ++activeRingSessionToken
        lastObservedRingVolume = runCatching {
            audioManager.getStreamVolume(AudioManager.STREAM_RING)
        }.getOrDefault(-1)
        registerHardwareSilenceReceiver()

        requestRingAudioFocus()

        val ringerMode = runCatching { audioManager.ringerMode }.getOrDefault(AudioManager.RINGER_MODE_NORMAL)
        if (ringerMode == AudioManager.RINGER_MODE_NORMAL) {
            // Only clear stuck VoIP/in-call modes; never override MODE_RINGTONE -> MODE_NORMAL
            // mid-ring, which causes AudioFlinger HAL routing glitches on Android 10–16.
            runCatching {
                if (CallAudioRouter.shouldResetAudioModeForRing(audioManager.mode)) {
                    audioManager.mode = AudioManager.MODE_NORMAL
                }
            }
            startRingtonePlayback(sessionToken)
        }

        if (shouldVibrateOnIncoming(ringerMode)) {
            startIncomingVibration()
        }
    }

    private fun stopIncomingRinging() {
        val hasPlayers = isIncomingRingingActive ||
            activeRingtone != null ||
            fallbackMediaPlayer != null ||
            ringAudioFocusRequest != null
        if (!hasPlayers) return

        isIncomingRingingActive = false
        activeRingSessionToken++
        unregisterHardwareSilenceReceiver()

        stopAllRingtonePlayers()
        stopIncomingVibration()

        ringAudioFocusRequest?.let { req ->
            runCatching { audioManager.abandonAudioFocusRequest(req) }
        }
        ringAudioFocusRequest = null
        lastObservedRingVolume = -1
    }

    private fun stopAllRingtonePlayers() {
        runCatching { activeRingtone?.stop() }
        activeRingtone = null

        runCatching {
            fallbackMediaPlayer?.apply {
                setOnPreparedListener(null)
                setOnErrorListener(null)
                if (isPlaying) stop()
                reset()
                release()
            }
        }
        fallbackMediaPlayer = null
    }

    private fun requestRingAudioFocus() {
        if (ringAudioFocusRequest != null) return
        runCatching {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(attrs)
                .setWillPauseWhenDucked(false)
                .setAcceptsDelayedFocusGain(false)
                .setOnAudioFocusChangeListener { focusChange ->
                    // Calls are primary: ignore transient ducking from non-call notifications
                    if (focusChange == AudioManager.AUDIOFOCUS_LOSS) {
                        stopIncomingRinging()
                    }
                }
                .build()
            audioManager.requestAudioFocus(req)
            ringAudioFocusRequest = req
        }
    }

    private fun startRingtonePlayback(sessionToken: Long) {
        stopAllRingtonePlayers()
        if (!isIncomingRingingActive || activeRingSessionToken != sessionToken) return

        val ringUri = RingtoneManager.getActualDefaultRingtoneUri(applicationContext, RingtoneManager.TYPE_RINGTONE)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ?: return

        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        // Primary: Async MediaPlayer decodes off the main UI thread with PARTIAL_WAKE_LOCK so
        // overlay/notification UI work or screen-off power states never starve the audio buffer.
        val mediaPlayerStarted = runCatching {
            val player = MediaPlayer().apply {
                setAudioAttributes(attrs)
                setWakeMode(applicationContext, PowerManager.PARTIAL_WAKE_LOCK)
                setDataSource(applicationContext, ringUri)
                isLooping = true
                setVolume(1.0f, 1.0f)
                setOnPreparedListener { prepared ->
                    if (isIncomingRingingActive &&
                        activeRingSessionToken == sessionToken &&
                        fallbackMediaPlayer === prepared
                    ) {
                        runCatching { prepared.start() }
                    } else {
                        runCatching { prepared.release() }
                    }
                }
                setOnErrorListener { errored, _, _ ->
                    if (fallbackMediaPlayer === errored) {
                        fallbackMediaPlayer = null
                    }
                    runCatching { errored.release() }
                    if (isIncomingRingingActive && activeRingSessionToken == sessionToken) {
                        startSystemRingtoneFallback(ringUri, attrs)
                    }
                    true
                }
            }
            fallbackMediaPlayer = player
            player.prepareAsync()
            true
        }.getOrDefault(false)

        if (mediaPlayerStarted) return

        startSystemRingtoneFallback(ringUri, attrs)
    }

    private fun startSystemRingtoneFallback(
        ringUri: android.net.Uri,
        attrs: AudioAttributes
    ) {
        runCatching {
            val ringtone = RingtoneManager.getRingtone(applicationContext, ringUri) ?: return
            ringtone.audioAttributes = attrs
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                ringtone.isLooping = true
            }
            ringtone.play()
            activeRingtone = ringtone
        }.onFailure {
            Log.w(TAG, "Unable to start fallback ringtone playback", it)
        }
    }

    private fun shouldVibrateOnIncoming(ringerMode: Int): Boolean {
        val store = sessionStore
        return com.clros.telecom.CallVibrationPolicy.shouldVibrateIncoming(
            enabled = store.isIncomingCallVibrationEnabled(),
            ringerMode = ringerMode,
            vibrateWhenRingingEnabled = CallVibrationController.isSystemVibrateWhenRingingEnabled(applicationContext)
        )
    }

    private fun startIncomingVibration() {
        val store = sessionStore
        CallVibrationController.startIncomingLoop(
            context = applicationContext,
            enabled = store.isIncomingCallVibrationEnabled(),
            style = store.getIncomingCallVibrationStyle()
        )
    }

    private fun stopIncomingVibration() {
        CallVibrationController.stopIncoming(applicationContext)
    }

    private fun registerHardwareSilenceReceiver() {
        if (hardwareSilenceReceiverRegistered) return
        lastObservedRingVolume = runCatching { audioManager.getStreamVolume(AudioManager.STREAM_RING) }
            .getOrDefault(-1)
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(AudioManager.RINGER_MODE_CHANGED_ACTION)
            addAction(ACTION_VOLUME_CHANGED)
        }
        runCatching {
            ContextCompat.registerReceiver(
                this,
                hardwareSilenceReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            hardwareSilenceReceiverRegistered = true
        }
    }

    private fun unregisterHardwareSilenceReceiver() {
        if (!hardwareSilenceReceiverRegistered) return
        hardwareSilenceReceiverRegistered = false
        runCatching { unregisterReceiver(hardwareSilenceReceiver) }
    }

    private fun promoteToForeground(
        notificationId: Int,
        notification: Notification,
        fallbackNotification: Notification? = null
    ) {
        val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL
        } else {
            0
        }
        val safeFallback = fallbackNotification ?: buildMinimalSafeServiceNotification()
        try {
            ServiceCompat.startForeground(this, notificationId, notification, serviceType)
            hasEnteredForeground = true
        } catch (se: SecurityException) {
            com.clros.security.SecureLogger.w(
                TAG,
                "Foreground phoneCall promotion blocked (${se.javaClass.simpleName})",
                se
            )
            if (fallbackNotification != null) {
                val promotedFallback = runCatching {
                    ServiceCompat.startForeground(this, notificationId, fallbackNotification, serviceType)
                    hasEnteredForeground = true
                    true
                }.getOrDefault(false)
                if (!promotedFallback) {
                    runCatching { notificationManager.notify(notificationId, fallbackNotification) }
                    if (!hasEnteredForeground) {
                        stopSelf()
                    }
                }
            } else {
                if (!hasEnteredForeground) {
                    stopSelf()
                }
            }
        } catch (t: Throwable) {
            com.clros.security.SecureLogger.e(
                TAG,
                "Failed to enter foreground state (${t.javaClass.simpleName})",
                t
            )
            // Retry once with minimal non-RemoteViews notification in case a custom notification view failed
            val promotedFallback = runCatching {
                ServiceCompat.startForeground(this, notificationId, safeFallback, serviceType)
                hasEnteredForeground = true
                true
            }.onFailure { fallbackErr ->
                com.clros.security.SecureLogger.e(
                    TAG,
                    "Fallback foreground promotion also failed (${fallbackErr.javaClass.simpleName})",
                    fallbackErr
                )
            }.getOrDefault(false)

            if (!promotedFallback) {
                if (fallbackNotification != null) {
                    runCatching { notificationManager.notify(notificationId, fallbackNotification) }
                }
                // CRITICAL: If startForeground() has never succeeded after startForegroundService(),
                // stopSelf() immediately to prevent fatal ForegroundServiceDidNotStartInTimeException.
                if (!hasEnteredForeground) {
                    stopSelf()
                }
            }
        }
    }

    private fun buildMinimalSafeServiceNotification(): Notification {
        val openAppIntent = CallNotificationBuilder.createOpenActivityPendingIntent(
            context = this,
            requestCode = REQ_OPEN_APP,
            openCallUi = false
        )
        return NotificationCompat.Builder(this, CallNotificationBuilder.CHANNEL_SERVICE_ID)
            .setSmallIcon(R.drawable.ic_sip_status_online)
            .setContentTitle(getString(R.string.provider_name))
            .setContentText("Calling service active")
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openAppIntent)
            .build()
    }

    private fun resolveNotificationBalanceText(
        acc: SipAccountRuntimeState,
        sessionStore: SecureSessionStore,
        mizuStore: MizuBalanceStore
    ): String? {
        val savedAccount = sessionStore.getSavedSession()?.accounts?.firstOrNull { it.id == acc.id }
        val billingProvider = if (savedAccount != null) {
            SipBillingClient.detectBillingProvider(savedAccount)
        } else {
            SipBillingClient.detectBillingProvider(
                username = acc.username,
                serverDomain = acc.serverDomain
            )
        }
        if (billingProvider != null) {
            val consent = sessionStore.getBalanceConsent(acc.id)
            if (consent != SipBalanceConsent.DECLINED) {
                val cached = sessionStore.getCachedBillingSnapshot(acc.id)
                if (cached != null) {
                    return SipBillingClient.formatTakaBalance(cached.balance, compactForTightChip = false)
                }
            }
        }
        if (mizuStore.isEnabled()) {
            val mizuCached = mizuStore.getCachedBalance(acc.id)
            if (mizuCached != null && mizuCached.displayText.isNotBlank()) {
                return mizuCached.displayText.trim()
            }
        }
        return null
    }

    private fun resolveActiveSimNotificationRows(sessionStore: SecureSessionStore): List<String> {
        if (!sessionStore.isShowSimBalanceOnNotification()) return emptyList()
        if (!TelecomHelper.isSimCallingEnabled(applicationContext)) return emptyList()
        val activeSims = runCatching { TelecomHelper.getActiveSims(applicationContext) }
            .getOrDefault(emptyList())
        if (activeSims.isEmpty()) return emptyList()

        val includePacks = sessionStore.isIncludeSimPacksOnNotification()
        val inputs = activeSims.mapNotNull { sim ->
            val operator = BdSimOperator.detect(sim)
            if (operator.isUnderDevelopment || !operator.isSupportedForCheck) {
                return@mapNotNull null
            }
            val key = SimBalancePolicy.storageKey(sim)
            val cached = sessionStore.getCachedSimBalance(key)
                ?.takeIf { it.operator == operator }
                ?: return@mapNotNull null
            SimNotificationRowInput(
                slotIndex = sim.slotIndex,
                operator = operator,
                balance = cached.balance,
                minutes = cached.minutes,
                dataPack = cached.dataPack
            )
        }
        return formatSimNotificationRows(inputs, includePacks = includePacks)
    }

    private fun buildServiceNotificationKey(account: SipAccountStatus): String {
        val displayMode = sessionStore.getSipNotificationDisplayMode()
        val hideUsername = sessionStore.isHideSipUsernameInNotification()
        val showSim = sessionStore.isShowSimBalanceOnNotification()
        val includeSimPacks = sessionStore.isIncludeSimPacksOnNotification()
        val simRowsKey = resolveActiveSimNotificationRows(sessionStore).joinToString(";")
        val perAccount = account.accounts.joinToString(";") { acc ->
            val displayLabel = resolveAccountDisplayLabel(acc)
            val detailLabel = when (displayMode) {
                SipNotificationDisplayMode.OFF -> ""
                SipNotificationDisplayMode.PROVIDER_NAME -> resolveNotificationProviderName(acc).orEmpty()
                SipNotificationDisplayMode.BALANCE -> resolveNotificationBalanceText(acc, sessionStore, mizuStore).orEmpty()
            }
            "${acc.id}:$displayLabel:$detailLabel:${acc.username}:${acc.state}:${acc.isPaused}"
        }
        return "$displayMode|$hideUsername|$showSim|$includeSimPacks|$simRowsKey|${account.state}|" +
            "${account.isNetworkAvailable}|${account.isManuallyOffline}|" +
            "${account.registeredCount}/${account.configuredCount}|$perAccount"
    }

    private fun buildServiceNotification(account: SipAccountStatus): Notification {
        val openAppIntent = CallNotificationBuilder.createOpenActivityPendingIntent(
            context = this,
            requestCode = REQ_OPEN_APP,
            openCallUi = false
        )

        val appName = getString(R.string.provider_name)
        val displayMode = sessionStore.getSipNotificationDisplayMode()
        val hideUsername = sessionStore.isHideSipUsernameInNotification()
        val runtimeAccounts = account.accounts.take(MAX_SIP_ACCOUNTS)
        val collapsedViews = RemoteViews(packageName, R.layout.notification_sip_status_collapsed)
        val expandedViews = RemoteViews(packageName, R.layout.notification_sip_status_expanded)

        val fallbackTitle: String
        val fallbackBody: String

        if (runtimeAccounts.isEmpty()) {
            val statusLabel = statusLabelFor(account.state, isPaused = account.isManuallyOffline, isNetworkAvailable = account.isNetworkAvailable)
            val headerText = "$appName • $statusLabel"
            val bodyText = if (!hideUsername && account.username.isNotBlank()) {
                maskNotificationUsername(account.username)
            } else {
                account.statusMessage.ifBlank { getString(R.string.status_offline) }
            }
            val iconRes = iconResForState(account.state, isPaused = account.isManuallyOffline, isNetworkAvailable = account.isNetworkAvailable)

            collapsedViews.setViewVisibility(R.id.sip_notif_header_icon, View.VISIBLE)
            collapsedViews.setImageViewResource(R.id.sip_notif_header_icon, iconRes)
            collapsedViews.setTextViewText(R.id.sip_notif_title, headerText)
            collapsedViews.setViewVisibility(R.id.sip_notif_single_body, View.VISIBLE)
            collapsedViews.setTextViewText(R.id.sip_notif_single_body, bodyText)
            collapsedViews.setViewVisibility(R.id.sip_notif_multi_row, View.GONE)

            expandedViews.setViewVisibility(R.id.sip_big_header_icon, View.VISIBLE)
            expandedViews.setImageViewResource(R.id.sip_big_header_icon, iconRes)
            expandedViews.setTextViewText(R.id.sip_big_title, headerText)
            expandedViews.setViewVisibility(R.id.sip_big_single_body, View.VISIBLE)
            expandedViews.setTextViewText(R.id.sip_big_single_body, bodyText)
            expandedViews.setViewVisibility(R.id.sip_big_row_1, View.GONE)
            expandedViews.setViewVisibility(R.id.sip_big_row_2, View.GONE)
            expandedViews.setViewVisibility(R.id.sip_big_row_3, View.GONE)
            expandedViews.setViewVisibility(R.id.sip_big_row_4, View.GONE)
            expandedViews.setViewVisibility(R.id.sip_big_row_5, View.GONE)

            fallbackTitle = headerText
            fallbackBody = bodyText
        } else if (runtimeAccounts.size == 1) {
            val single = runtimeAccounts.first()
            val displayName = resolveAccountDisplayLabel(single)
            val providerName = resolveNotificationProviderName(single)
            val balanceText = if (displayMode == SipNotificationDisplayMode.BALANCE) {
                resolveNotificationBalanceText(single, sessionStore, mizuStore)
            } else {
                null
            }
            val statusLabel = statusLabelFor(single.state, single.isPaused, account.isNetworkAvailable)
            val iconRes = iconResForState(single.state, single.isPaused, account.isNetworkAvailable)

            val headerText = "$appName • $displayName ($statusLabel)"
            val bodyText = formatSingleAccountNotificationBody(
                username = single.username,
                providerName = providerName,
                balanceText = balanceText,
                displayMode = displayMode,
                hideUsername = hideUsername
            )
            val hasBody = bodyText.isNotBlank()

            collapsedViews.setViewVisibility(R.id.sip_notif_header_icon, View.VISIBLE)
            collapsedViews.setImageViewResource(R.id.sip_notif_header_icon, iconRes)
            collapsedViews.setTextViewText(R.id.sip_notif_title, headerText)
            collapsedViews.setViewVisibility(R.id.sip_notif_single_body, if (hasBody) View.VISIBLE else View.GONE)
            collapsedViews.setTextViewText(R.id.sip_notif_single_body, bodyText)
            collapsedViews.setViewVisibility(R.id.sip_notif_multi_row, View.GONE)

            expandedViews.setViewVisibility(R.id.sip_big_header_icon, View.VISIBLE)
            expandedViews.setImageViewResource(R.id.sip_big_header_icon, iconRes)
            expandedViews.setTextViewText(R.id.sip_big_title, headerText)
            expandedViews.setViewVisibility(R.id.sip_big_single_body, if (hasBody) View.VISIBLE else View.GONE)
            expandedViews.setTextViewText(R.id.sip_big_single_body, bodyText)
            expandedViews.setViewVisibility(R.id.sip_big_row_1, View.GONE)
            expandedViews.setViewVisibility(R.id.sip_big_row_2, View.GONE)
            expandedViews.setViewVisibility(R.id.sip_big_row_3, View.GONE)
            expandedViews.setViewVisibility(R.id.sip_big_row_4, View.GONE)
            expandedViews.setViewVisibility(R.id.sip_big_row_5, View.GONE)

            fallbackTitle = headerText
            fallbackBody = if (hasBody) bodyText else statusLabel
        } else {
            val headerText = "$appName • ${runtimeAccounts.size} accounts"

            collapsedViews.setViewVisibility(R.id.sip_notif_header_icon, View.GONE)
            collapsedViews.setTextViewText(R.id.sip_notif_title, headerText)
            collapsedViews.setViewVisibility(R.id.sip_notif_single_body, View.GONE)
            collapsedViews.setViewVisibility(R.id.sip_notif_multi_row, View.VISIBLE)

            expandedViews.setViewVisibility(R.id.sip_big_header_icon, View.GONE)
            expandedViews.setTextViewText(R.id.sip_big_title, headerText)
            expandedViews.setViewVisibility(R.id.sip_big_single_body, View.GONE)

            val rawDisplayNames = runtimeAccounts.map { acc -> resolveAccountDisplayLabel(acc) }
            val totalChars = rawDisplayNames.sumOf { it.length }
            val (bodyTextSizeSp, maxNameChars) = when {
                runtimeAccounts.size == 2 && totalChars <= 22 -> 11.5f to 14
                runtimeAccounts.size == 2 -> 10.5f to 10
                runtimeAccounts.size == 3 && totalChars <= 18 -> 11.0f to 9
                runtimeAccounts.size == 3 && totalChars <= 26 -> 10.0f to 7
                runtimeAccounts.size == 3 -> 9.5f to 5
                runtimeAccounts.size == 4 && totalChars <= 20 -> 9.5f to 6
                runtimeAccounts.size == 4 -> 9.0f to 4
                totalChars <= 18 -> 9.0f to 4
                else -> 8.5f to 3
            }
            val expandedRowTextSp = if (runtimeAccounts.size >= 4) 11.0f else 11.5f

            val slotIds = listOf(
                CollapsedSlotViews(
                    groupId = R.id.sip_slot_1_group,
                    openId = R.id.sip_slot_1_open,
                    nameId = R.id.sip_slot_1_name,
                    iconId = R.id.sip_slot_1_icon,
                    closeId = R.id.sip_slot_1_close
                ),
                CollapsedSlotViews(
                    groupId = R.id.sip_slot_2_group,
                    openId = R.id.sip_slot_2_open,
                    nameId = R.id.sip_slot_2_name,
                    iconId = R.id.sip_slot_2_icon,
                    closeId = R.id.sip_slot_2_close
                ),
                CollapsedSlotViews(
                    groupId = R.id.sip_slot_3_group,
                    openId = R.id.sip_slot_3_open,
                    nameId = R.id.sip_slot_3_name,
                    iconId = R.id.sip_slot_3_icon,
                    closeId = R.id.sip_slot_3_close
                ),
                CollapsedSlotViews(
                    groupId = R.id.sip_slot_4_group,
                    openId = R.id.sip_slot_4_open,
                    nameId = R.id.sip_slot_4_name,
                    iconId = R.id.sip_slot_4_icon,
                    closeId = R.id.sip_slot_4_close
                ),
                CollapsedSlotViews(
                    groupId = R.id.sip_slot_5_group,
                    openId = R.id.sip_slot_5_open,
                    nameId = R.id.sip_slot_5_name,
                    iconId = R.id.sip_slot_5_icon,
                    closeId = R.id.sip_slot_5_close
                )
            )
            val expandedRowIds = listOf(
                ExpandedRowViews(R.id.sip_big_row_1, R.id.sip_big_row_1_icon, R.id.sip_big_row_1_text),
                ExpandedRowViews(R.id.sip_big_row_2, R.id.sip_big_row_2_icon, R.id.sip_big_row_2_text),
                ExpandedRowViews(R.id.sip_big_row_3, R.id.sip_big_row_3_icon, R.id.sip_big_row_3_text),
                ExpandedRowViews(R.id.sip_big_row_4, R.id.sip_big_row_4_icon, R.id.sip_big_row_4_text),
                ExpandedRowViews(R.id.sip_big_row_5, R.id.sip_big_row_5_icon, R.id.sip_big_row_5_text)
            )

            val sepIds = listOf(
                R.id.sip_sep_1_2 to 2,
                R.id.sip_sep_2_3 to 3,
                R.id.sip_sep_3_4 to 4,
                R.id.sip_sep_4_5 to 5
            )
            sepIds.forEach { (sepId, minCount) ->
                collapsedViews.setViewVisibility(sepId, if (runtimeAccounts.size >= minCount) View.VISIBLE else View.GONE)
                collapsedViews.setTextViewTextSize(sepId, TypedValue.COMPLEX_UNIT_SP, bodyTextSizeSp)
            }

            val fallbackParts = mutableListOf<String>()
            for (idx in 0 until MAX_SIP_ACCOUNTS) {
                val acc = runtimeAccounts.getOrNull(idx)
                val slot = slotIds[idx]
                val exp = expandedRowIds[idx]
                if (acc == null) {
                    collapsedViews.setViewVisibility(slot.groupId, View.GONE)
                    expandedViews.setViewVisibility(exp.rowId, View.GONE)
                } else {
                    val displayName = rawDisplayNames[idx]
                    val compactDisplay = compactAccountName(displayName, maxNameChars)
                    val providerName = resolveNotificationProviderName(acc)
                    val balanceText = if (displayMode == SipNotificationDisplayMode.BALANCE) {
                        resolveNotificationBalanceText(acc, sessionStore, mizuStore)
                    } else {
                        null
                    }
                    val iconRes = iconResForState(acc.state, acc.isPaused, account.isNetworkAvailable)
                    val statusLabel = statusLabelFor(acc.state, acc.isPaused, account.isNetworkAvailable)

                    // Collapsed view stays compact with account Display Names + status icons
                    collapsedViews.setViewVisibility(slot.groupId, View.VISIBLE)
                    collapsedViews.setViewVisibility(slot.nameId, View.VISIBLE)
                    collapsedViews.setTextViewText(slot.nameId, compactDisplay)
                    collapsedViews.setTextViewTextSize(slot.nameId, TypedValue.COMPLEX_UNIT_SP, bodyTextSizeSp)
                    collapsedViews.setImageViewResource(slot.iconId, iconRes)
                    collapsedViews.setTextViewTextSize(slot.openId, TypedValue.COMPLEX_UNIT_SP, bodyTextSizeSp)
                    collapsedViews.setTextViewTextSize(slot.closeId, TypedValue.COMPLEX_UNIT_SP, bodyTextSizeSp)

                    // Expanded view shows Display Name + masked username (and optional IPTSP provider name or balance)
                    expandedViews.setViewVisibility(exp.rowId, View.VISIBLE)
                    expandedViews.setImageViewResource(exp.iconId, iconRes)
                    expandedViews.setTextViewTextSize(exp.textId, TypedValue.COMPLEX_UNIT_SP, expandedRowTextSp)
                    val expandedLine = formatMultiAccountExpandedRow(
                        displayName = displayName,
                        username = acc.username,
                        providerName = providerName,
                        balanceText = balanceText,
                        statusLabel = statusLabel,
                        displayMode = displayMode,
                        hideUsername = hideUsername
                    )
                    expandedViews.setTextViewText(exp.textId, expandedLine)
                    fallbackParts.add("($compactDisplay: $statusLabel)")
                }
            }

            fallbackTitle = headerText
            fallbackBody = fallbackParts.joinToString(" • ")
        }

        // Render cached SIM balance rows underneath SIP accounts on the EXPANDED view only;
        // collapsed view remains strictly SIP connection status as-is.
        val simRows = resolveActiveSimNotificationRows(sessionStore)
        val simRowIds = listOf(
            ExpandedRowViews(R.id.sim_big_row_1, R.id.sim_big_row_1_icon, R.id.sim_big_row_1_text),
            ExpandedRowViews(R.id.sim_big_row_2, R.id.sim_big_row_2_icon, R.id.sim_big_row_2_text),
            ExpandedRowViews(R.id.sim_big_row_3, R.id.sim_big_row_3_icon, R.id.sim_big_row_3_text)
        )
        expandedViews.setViewVisibility(
            R.id.sim_big_divider,
            if (simRows.isNotEmpty()) View.VISIBLE else View.GONE
        )
        val simTextSizeSp = if (runtimeAccounts.size >= 4) 11.0f else 11.5f
        simRowIds.forEachIndexed { idx, rowViews ->
            val line = simRows.getOrNull(idx)
            if (line != null) {
                expandedViews.setViewVisibility(rowViews.rowId, View.VISIBLE)
                expandedViews.setImageViewResource(rowViews.iconId, R.drawable.ic_sim_notification_status)
                expandedViews.setTextViewTextSize(rowViews.textId, TypedValue.COMPLEX_UNIT_SP, simTextSizeSp)
                expandedViews.setTextViewText(rowViews.textId, line)
            } else {
                expandedViews.setViewVisibility(rowViews.rowId, View.GONE)
            }
        }

        val serviceVisual = CallNotificationBuilder.resolveSipServiceNotificationVisual(account)
        return NotificationCompat.Builder(this, CallNotificationBuilder.CHANNEL_SERVICE_ID)
            .setSmallIcon(serviceVisual.smallIconRes)
            .setColor(serviceVisual.accentColor)
            .setContentTitle(fallbackTitle)
            .setContentText(fallbackBody)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomContentView(collapsedViews)
            .setCustomBigContentView(expandedViews)
            .setGroup(SERVICE_NOTIFICATION_GROUP)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentIntent(openAppIntent)
            .build()
    }

    @DrawableRes
    private fun iconResForState(
        state: SipConnectionState,
        isPaused: Boolean,
        isNetworkAvailable: Boolean
    ): Int = when {
        isPaused -> R.drawable.ic_sip_status_paused
        !isNetworkAvailable -> R.drawable.ic_sip_status_offline
        state == SipConnectionState.REGISTERED -> R.drawable.ic_sip_status_online
        state == SipConnectionState.CONNECTING -> R.drawable.ic_sip_status_connecting
        state == SipConnectionState.ERROR -> R.drawable.ic_sip_status_error
        else -> R.drawable.ic_sip_status_offline
    }

    private fun statusLabelFor(
        state: SipConnectionState,
        isPaused: Boolean,
        isNetworkAvailable: Boolean
    ): String = when {
        isPaused -> getString(R.string.status_sip_paused)
        !isNetworkAvailable -> getString(R.string.status_offline)
        state == SipConnectionState.REGISTERED -> getString(R.string.status_sip_online)
        state == SipConnectionState.CONNECTING -> getString(R.string.status_connecting)
        state == SipConnectionState.ERROR -> getString(R.string.status_sip_failed)
        else -> getString(R.string.status_offline)
    }

    private fun compactAccountName(name: String, maxChars: Int): String {
        val clean = name.trim()
        return if (clean.length <= maxChars) {
            clean
        } else {
            clean.take((maxChars - 1).coerceAtLeast(2)) + "…"
        }
    }

    private fun clearIncomingOrActiveCallNotification() {
        runCatching { notificationManager.cancel(CALL_NOTIFICATION_ID) }
    }

    private fun stopAndHideServiceNotification() {
        stopIncomingRinging()
        overlayController.dismiss()
        clearIncomingOrActiveCallNotification()
        lastServiceKey = null
        lastCallKey = null
        lastCallPostedAsBanner = false
        lastCallPhase = CallPhase.IDLE
        releaseWakeLock()
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        runCatching { notificationManager.cancel(SERVICE_NOTIFICATION_ID) }
        stopSelf()
    }

    private fun createServiceActionPendingIntent(
        requestCode: Int,
        action: String
    ): PendingIntent {
        val intent = Intent(this, SipForegroundService::class.java).apply {
            this.action = action
        }
        return PendingIntent.getService(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun acquireWakeLock(timeoutMs: Long) {
        runCatching {
            val lock = callWakeLock ?: (getSystemService(Context.POWER_SERVICE) as PowerManager)
                .newWakeLock(
                    PowerManager.PARTIAL_WAKE_LOCK,
                    "CLrosSip:IncomingCallWakeLock"
                ).apply {
                    setReferenceCounted(false)
                    callWakeLock = this
                }
            lock.acquire(timeoutMs)
        }
        runCatching {
            val wifiManager = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            if (wifiManager != null) {
                val wifiLock = callWifiLock ?: run {
                    val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                    } else {
                        @Suppress("DEPRECATION")
                        WifiManager.WIFI_MODE_FULL_HIGH_PERF
                    }
                    wifiManager.createWifiLock(mode, "CLrosSip:ActiveCallWifiLock").apply {
                        setReferenceCounted(false)
                        callWifiLock = this
                    }
                }
                if (!wifiLock.isHeld) {
                    wifiLock.acquire()
                }
            }
        }.onFailure {
            Log.w(TAG, "Unable to acquire low-latency Wi-Fi lock for call", it)
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            callWakeLock?.let { lock ->
                if (lock.isHeld) lock.release()
            }
            callWakeLock = null
        }
        runCatching {
            callWifiLock?.let { wifiLock ->
                if (wifiLock.isHeld) wifiLock.release()
            }
            callWifiLock = null
        }
    }

    private data class CollapsedSlotViews(
        val groupId: Int,
        val openId: Int,
        val nameId: Int,
        val iconId: Int,
        val closeId: Int
    )

    private data class ExpandedRowViews(
        val rowId: Int,
        val iconId: Int,
        val textId: Int
    )

    private data class SipPresentationSnapshot(
        val account: SipAccountStatus,
        val call: CallUiState,
        val overlayOptIn: Boolean,
        val popupDismissed: Boolean,
        val overlayStyle: FloatingOverlayStyle,
        val overlayThemeMode: FloatingOverlayThemeMode,
        val telecomIncomingUiReady: Boolean,
        val simCallActive: Boolean,
        val preferredFocusedLine: com.clros.telecom.ActiveCallLineType
    )

    data class SimNotificationRowInput(
        val slotIndex: Int,
        val operator: BdSimOperator,
        val balance: String?,
        val minutes: String?,
        val dataPack: String?
    )

    companion object {
        private const val TAG = "SipForegroundService"
        private const val SERVICE_NOTIFICATION_ID = 4901
        private const val CALL_NOTIFICATION_ID = 4902
        private const val SERVICE_NOTIFICATION_GROUP = "clros_sip_connection_status"

        private const val REQ_OPEN_APP = 100
        private const val REQ_OPEN_INCOMING_CALL = 101
        private const val REQ_OPEN_ACTIVE_CALL = 102
        private const val REQ_ACTION_ANSWER = 201
        private const val REQ_ACTION_DECLINE = 202
        private const val REQ_ACTION_HANGUP = 203

        private const val ACTION_VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION"
        private const val EXTRA_VOLUME_STREAM_TYPE = "android.media.EXTRA_VOLUME_STREAM_TYPE"

        const val EXTRA_OPEN_CALL_UI = "com.clros.sip.EXTRA_OPEN_CALL_UI"
        private const val ACTION_ANSWER = "com.clros.sip.ACTION_ANSWER"
        private const val ACTION_DECLINE = "com.clros.sip.ACTION_DECLINE"
        private const val ACTION_HANGUP = "com.clros.sip.ACTION_HANGUP"
        private const val ACTION_STOP = "com.clros.sip.ACTION_STOP"

        private val notificationPrefsRevision = MutableStateFlow(0)

        /**
         * Returns the user's account Display Name (defaulting to last 3 digits if blank),
         * always kept intact across single-account headers and compact multi-account pills.
         */
        fun resolveAccountDisplayLabel(acc: SipAccountRuntimeState): String {
            return acc.displayName.trim().ifBlank { autoDefaultAccountName(acc.username) }
        }

        /**
         * Resolves the Bangladesh IPTSP provider name (e.g., Bangla Call, Weblink, KS Network,
         * Ranks ITT) strictly from the SIP username prefix—never from user Display Name, never
         * from server addresses, and returning null for restricted or unknown numbers.
         */
        fun resolveNotificationProviderName(acc: SipAccountRuntimeState): String? {
            return BangladeshNumberUtils.detectSipNotificationProviderName(acc.username)
        }

        /**
         * Masks the SIP username for status notifications while preserving prefix and trailing
         * 2 digits (e.g., `09649644269` -> `09649****69`).
         */
        fun maskNotificationUsername(username: String): String {
            return BangladeshNumberUtils.formatMaskedSipNotificationUsername(username)
        }

        /**
         * Formats the single-account notification body line with masked username and optional
         * IPTSP provider name or cached account balance (no server address or transport tag).
         */
        fun formatSingleAccountNotificationBody(
            username: String,
            providerName: String?,
            balanceText: String? = null,
            displayMode: SipNotificationDisplayMode = SipNotificationDisplayMode.PROVIDER_NAME,
            hideUsername: Boolean = false
        ): String {
            val suffix = when (displayMode) {
                SipNotificationDisplayMode.OFF -> ""
                SipNotificationDisplayMode.PROVIDER_NAME -> providerName?.trim().orEmpty()
                SipNotificationDisplayMode.BALANCE -> balanceText?.trim().orEmpty()
            }
            if (hideUsername) return suffix
            val maskedUser = maskNotificationUsername(username)
            return if (suffix.isNotEmpty()) {
                "$maskedUser • $suffix"
            } else {
                maskedUser
            }
        }

        /**
         * Formats each expanded row in multi-account notifications, preserving Display Name,
         * optionally masking the username, and switching the detail suffix by [displayMode].
         */
        fun formatMultiAccountExpandedRow(
            displayName: String,
            username: String,
            providerName: String?,
            balanceText: String? = null,
            statusLabel: String,
            displayMode: SipNotificationDisplayMode = SipNotificationDisplayMode.PROVIDER_NAME,
            hideUsername: Boolean = false
        ): String {
            val cleanDisplay = displayName.trim()
            val details = formatSingleAccountNotificationBody(
                username = username,
                providerName = providerName,
                balanceText = balanceText,
                displayMode = displayMode,
                hideUsername = hideUsername
            )
            return if (details.isNotEmpty()) {
                "$cleanDisplay ($details) • $statusLabel"
            } else {
                "$cleanDisplay • $statusLabel"
            }
        }

        /**
         * Formats active cached SIM balance rows for the expanded status notification, e.g.
         * `Banglalink • ৳24.70` or `Banglalink • ৳24.70 • 49 min • 6.95 GB`.
         * Disambiguates carrier labels with `(SIM N)` only when two active rows share the same operator.
         */
        fun formatSimNotificationRows(
            sims: List<SimNotificationRowInput>,
            includePacks: Boolean
        ): List<String> {
            val valid = sims.mapNotNull { entry ->
                if (entry.operator.isUnderDevelopment || !entry.operator.isSupportedForCheck) {
                    return@mapNotNull null
                }
                val rawBal = entry.balance?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                entry to rawBal
            }.take(3)
            if (valid.isEmpty()) return emptyList()

            val countsByOperator = valid.groupingBy { it.first.operator }.eachCount()
            return valid.map { (entry, rawBal) ->
                val operatorCount = countsByOperator[entry.operator] ?: 1
                val carrierLabel = if (operatorCount > 1) {
                    "${entry.operator.displayName} (SIM ${entry.slotIndex})"
                } else {
                    entry.operator.displayName
                }
                val formattedBalance = if (
                    rawBal.contains("৳") ||
                    rawBal.contains("Tk", ignoreCase = true) ||
                    rawBal.contains("BDT", ignoreCase = true)
                ) {
                    rawBal
                } else {
                    "৳$rawBal"
                }
                val parts = mutableListOf(carrierLabel, formattedBalance)
                if (includePacks) {
                    entry.minutes?.trim()?.takeIf { it.isNotEmpty() }?.let { rawMin ->
                        parts.add(if (rawMin.any { it.isLetter() }) rawMin else "$rawMin min")
                    }
                    entry.dataPack?.trim()?.takeIf { it.isNotEmpty() }?.let { rawData ->
                        parts.add(rawData)
                    }
                }
                parts.joinToString(" • ")
            }
        }

        fun refreshNotification() {
            notificationPrefsRevision.value = notificationPrefsRevision.value + 1
        }

        fun start(context: Context) {
            val intent = Intent(context, SipForegroundService::class.java)
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }.onFailure { err ->
                com.clros.security.SecureLogger.w(TAG, "Unable to start SipForegroundService", err)
            }
        }

        fun stop(context: Context) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            val intent = Intent(context, SipForegroundService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.stopService(intent) }
            runCatching {
                nm?.cancel(CALL_NOTIFICATION_ID)
                nm?.cancel(SERVICE_NOTIFICATION_ID)
            }
        }
    }
}
