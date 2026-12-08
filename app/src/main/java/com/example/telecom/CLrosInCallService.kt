package com.example.telecom

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.os.Build
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import android.telecom.VideoProfile
import android.util.Log
import androidx.core.app.ServiceCompat
import com.example.CallActivity
import com.example.R
import com.example.data.SecureSessionStore
import com.example.sip.CallNetworkQuality
import com.example.sip.CallNotificationBuilder
import com.example.sip.CallOverlayController
import com.example.sip.CallOverlayPresentationPolicy
import com.example.sip.CallPhase
import com.example.sip.CallUiState
import com.example.sip.CompletedRecordingEvent
import com.example.sip.DtmfTonePlayer
import com.example.sip.FloatingOverlayStyle
import com.example.sip.FloatingOverlayThemeMode
import com.example.sip.NetworkQualityTier
import com.example.sip.OverlayPermissionChecker
import com.example.sip.SipManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Native Android [InCallService] required for CLros Sip to operate as the system Default Phone
 * Dialer (`RoleManager.ROLE_DIALER`).
 *
 * Bridges live SIM cellular calls into [SimCallBridge] AND drives both system `CallStyle`
 * notifications (high-priority banner when overlay is off, quiet shade when overlay is active,
 * persistent ongoing call notification when active/minimized) and the fixed top floating popup
 * via [CallOverlayController].
 */
class CLrosInCallService : InCallService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var notificationManager: NotificationManager
    private lateinit var overlayController: CallOverlayController
    private var lastNotificationKey: String? = null
    private var incomingPopupShownForCall: Boolean = false
    private var isInForeground: Boolean = false

    override fun onCreate() {
        super.onCreate()
        SimCallBridge.init(applicationContext)
        SimCallBridge.attachService(this)

        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        CallNotificationBuilder.ensureChannels(this, notificationManager)

        val sessionStore = SecureSessionStore(applicationContext)
        SimCallBridge.setAutoRecordEnabled(sessionStore.isAutoRecordEnabled())
        SimCallBridge.setNoiseCancellationEnabled(sessionStore.isNoiseCancellationEnabled())
        CallOverlayController.setRuntimeOptIn(sessionStore.isFloatingOverlayEnabled())
        CallOverlayController.setRuntimeStyle(sessionStore.getFloatingOverlayStyle())
        CallOverlayController.setRuntimeThemeMode(sessionStore.getFloatingOverlayThemeMode())

        overlayController = CallOverlayController(
            context = this,
            onAnswer = {
                // Answering from the floating popup keeps the overlay on top
                SimCallBridge.answer()
            },
            onDeclineOrHangup = {
                SimCallBridge.hangup()
            },
            onToggleSpeaker = {
                SimCallBridge.toggleSpeaker()
            },
            onExpandFullScreen = {
                val flags = CallOverlayPresentationPolicy.onExpandFullScreen()
                CallOverlayController.resetPopupDismissed()
                // Launch CallActivity BEFORE dismissing the visible overlay window so Android
                // 14–16 preserves the visible-window Background Activity Launch (BAL) exemption.
                CallActivity.launch(this)
                SimCallBridge.setMinimized(
                    minimized = flags.isMinimized,
                    showFloatingOverlay = flags.showFloatingOverlay
                )
                overlayController.dismiss()
            },
            onSwipeUpDismiss = {
                // Popup hidden; persistent notification + in-app Return bar remain active
                SimCallBridge.onOverlaySwipedUp()
            }
        )

        observeSimCallPresentation()
    }

    override fun onDestroy() {
        overlayController.dismiss()
        cancelSimCallNotification()
        serviceScope.cancel()
        SimCallBridge.detachService(this)
        super.onDestroy()
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        if (!TelecomHelper.isSimCallingEnabled(applicationContext)) return

        val initialState = readInitialCallState(call)
        val isIncoming = initialState == Call.STATE_RINGING

        // Multi-call prevention: if a call is already active, block a second outgoing call
        if (!isIncoming && SimCallBridge.hasActiveDifferentCall(call)) {
            runCatching { call.disconnect() }
            SimCallBridge.emitCallNotSentFeedback(applicationContext)
            return
        }

        val lockedOrOff = CallNotificationBuilder.isDeviceLockedOrScreenOff(applicationContext)
        val flags = if (isIncoming) {
            CallOverlayPresentationPolicy.onIncomingCallArrived(lockedOrOff)
        } else {
            CallOverlayPresentationPolicy.onOutgoingCallStarted()
        }

        CallOverlayController.resetPopupDismissed()
        SimCallBridge.onCallAdded(
            call = call,
            startMinimized = flags.isMinimized,
            startWithFloatingOverlay = flags.showFloatingOverlay
        )

        if (!flags.isMinimized) {
            CallActivity.launch(this)
        }
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)
        SimCallBridge.onCallRemoved(call)
    }

    @Suppress("DEPRECATION")
    override fun onCallAudioStateChanged(audioState: CallAudioState?) {
        super.onCallAudioStateChanged(audioState)
        if (audioState != null) {
            SimCallBridge.onAudioStateChanged(
                isMuted = audioState.isMuted,
                isSpeaker = audioState.route == CallAudioState.ROUTE_SPEAKER,
                isExternalAudioRoute = CallProximityPolicy.isExternalTelecomRoute(audioState.route)
            )
        }
    }

    private fun observeSimCallPresentation() {
        serviceScope.launch {
            combine(
                SimCallBridge.callState,
                CallOverlayController.runtimeOptIn,
                CallOverlayController.popupDismissed,
                CallOverlayController.runtimeStyle,
                CallOverlayController.runtimeThemeMode
            ) { call, overlayOptIn, popupDismissed, overlayStyle, overlayThemeMode ->
                SimOverlayPresentation(
                    call = call,
                    overlayOptIn = overlayOptIn,
                    popupDismissed = popupDismissed,
                    overlayStyle = overlayStyle,
                    overlayThemeMode = overlayThemeMode
                )
            }.collect { snap ->
                updateOverlayAndNotification(
                    call = snap.call,
                    overlayOptIn = snap.overlayOptIn,
                    popupDismissed = snap.popupDismissed,
                    overlayStyle = snap.overlayStyle,
                    overlayThemeMode = snap.overlayThemeMode
                )
            }
        }
    }

    private data class SimOverlayPresentation(
        val call: CallUiState,
        val overlayOptIn: Boolean,
        val popupDismissed: Boolean,
        val overlayStyle: FloatingOverlayStyle,
        val overlayThemeMode: FloatingOverlayThemeMode
    )

    private fun updateOverlayAndNotification(
        call: CallUiState,
        overlayOptIn: Boolean,
        popupDismissed: Boolean,
        overlayStyle: FloatingOverlayStyle,
        overlayThemeMode: FloatingOverlayThemeMode
    ) {
        if (!call.isActive || !call.isSimCall) {
            incomingPopupShownForCall = false
            overlayController.dismiss()
            if (lastNotificationKey != null) {
                lastNotificationKey = null
                cancelSimCallNotification()
            }
            return
        }

        if (call.phase != CallPhase.INCOMING_RINGING) {
            incomingPopupShownForCall = false
        }

        val lockedOrOff = CallNotificationBuilder.isDeviceLockedOrScreenOff(this)
        val systemOverlayGranted = overlayController.canDrawOverlays()
        val showOverlay = CallOverlayPresentationPolicy.shouldDisplayFloatingOverlay(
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

        when (call.phase) {
            CallPhase.INCOMING_RINGING -> {
                val useFullScreen = lockedOrOff && !call.isMinimized
                // When the floating popup is showing (or was swiped up into the shade), stay on the
                // quiet shade channel so Android does NOT drop a duplicate heads-up banner.
                val suppressedBannerAfterSwipe = popupDismissed && incomingPopupShownForCall
                val useBannerChannel = lockedOrOff || (!overlayActive && !suppressedBannerAfterSwipe)
                val key = "SIM_IN|${call.remoteNumber}|${call.title}|$useBannerChannel|$useFullScreen"
                if (key != lastNotificationKey) {
                    lastNotificationKey = key
                    val answerPending = createSimActionPendingIntent(
                        REQ_SIM_ANSWER,
                        SimCallActionReceiver.ACTION_SIM_ANSWER
                    )
                    val declinePending = createSimActionPendingIntent(
                        REQ_SIM_DECLINE,
                        SimCallActionReceiver.ACTION_SIM_DECLINE
                    )
                    val notification = CallNotificationBuilder.buildIncomingCallNotification(
                        context = this,
                        call = call,
                        useBannerChannel = useBannerChannel,
                        useFullScreenIntent = useFullScreen,
                        openCallRequestCode = REQ_OPEN_SIM_INCOMING,
                        answerIntent = answerPending,
                        declineIntent = declinePending
                    )
                    val fallbackNotification = CallNotificationBuilder.buildFallbackIncomingCallNotification(
                        context = this,
                        call = call,
                        useBannerChannel = useBannerChannel,
                        openCallRequestCode = REQ_OPEN_SIM_INCOMING,
                        answerIntent = answerPending,
                        declineIntent = declinePending
                    )
                    postSimCallNotification(notification, fallbackNotification)
                }
            }

            CallPhase.OUTGOING_CALLING, CallPhase.CONNECTED, CallPhase.ON_HOLD -> {
                val key = "SIM_ON|${call.phase}|${call.remoteNumber}|${call.title}|${call.isMuted}|${call.isRecording}"
                if (key != lastNotificationKey) {
                    lastNotificationKey = key
                    val hangupPending = createSimActionPendingIntent(
                        REQ_SIM_HANGUP,
                        SimCallActionReceiver.ACTION_SIM_HANGUP
                    )
                    val notification = CallNotificationBuilder.buildOngoingCallNotification(
                        context = this,
                        call = call,
                        openCallRequestCode = REQ_OPEN_SIM_ONGOING,
                        hangupIntent = hangupPending
                    )
                    val fallbackNotification = CallNotificationBuilder.buildFallbackOngoingCallNotification(
                        context = this,
                        call = call,
                        openCallRequestCode = REQ_OPEN_SIM_ONGOING,
                        hangupIntent = hangupPending
                    )
                    postSimCallNotification(notification, fallbackNotification)
                }
            }

            CallPhase.IDLE -> {
                overlayController.dismiss()
                if (lastNotificationKey != null) {
                    lastNotificationKey = null
                    cancelSimCallNotification()
                }
            }
        }
    }

    private fun postSimCallNotification(
        callStyleNotification: Notification,
        fallbackNotification: Notification
    ) {
        val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL
        } else {
            0
        }
        val promoted = runCatching {
            ServiceCompat.startForeground(
                this,
                SIM_CALL_NOTIFICATION_ID,
                callStyleNotification,
                serviceType
            )
            isInForeground = true
            true
        }.onFailure { err ->
            Log.w(TAG, "Unable to promote CLrosInCallService to foreground; posting fallback notification", err)
        }.getOrDefault(false)

        if (!promoted) {
            runCatching {
                notificationManager.notify(SIM_CALL_NOTIFICATION_ID, fallbackNotification)
            }.onFailure { err ->
                Log.e(TAG, "Unable to post fallback SIM call notification", err)
            }
        }
    }

    private fun createSimActionPendingIntent(requestCode: Int, action: String): PendingIntent {
        val intent = Intent(this, SimCallActionReceiver::class.java).apply {
            this.action = action
        }
        return PendingIntent.getBroadcast(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun cancelSimCallNotification() {
        if (isInForeground) {
            isInForeground = false
            runCatching {
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            }
        }
        runCatching { notificationManager.cancel(SIM_CALL_NOTIFICATION_ID) }
    }

    private fun readInitialCallState(call: Call): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            call.details.state
        } else {
            @Suppress("DEPRECATION")
            call.state
        }
    }

    companion object {
        private const val TAG = "CLrosInCallService"
        private const val SIM_CALL_NOTIFICATION_ID = 4910
        private const val REQ_OPEN_SIM_INCOMING = 301
        private const val REQ_OPEN_SIM_ONGOING = 302
        private const val REQ_SIM_ANSWER = 311
        private const val REQ_SIM_DECLINE = 312
        private const val REQ_SIM_HANGUP = 313
    }
}

data class SimCallEndedEvent(
    val remoteNumber: String,
    val displayName: String?,
    val accountSlot: Int,
    val isIncoming: Boolean
)

object SimCallBridge {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val dtmfPlayer = DtmfTonePlayer()

    private var appContext: Context? = null
    private var simRecorder: SimCallRecorder? = null
    private var serviceRef: CLrosInCallService? = null
    private var currentCall: Call? = null
    private var timerJob: Job? = null
    private var recordingStartJob: Job? = null
    private var contactResolver: ((String) -> Pair<String?, String?>)? = null
    private var autoRecordEnabled: Boolean = false
    private var noiseCancellationEnabled: Boolean = true
    private var autoRecordTriggeredForCall: Boolean = false
    private var incomingRingStartMillis: Long = 0L
    private var simCallWasConnected: Boolean = false
    private var simCallEndedEmittedForCall: Boolean = false
    private var simNoteFinalizedForCall: Boolean = false
    private var ringRecordedForCall: Boolean = false
    private var pendingOutgoingSim: PendingOutgoingSim? = null

    private data class PendingOutgoingSim(
        val rawNumber: String,
        val canonicalKey: String,
        val simInfo: TelecomSimInfo,
        val recordedAtMs: Long
    )

    private const val PENDING_OUTGOING_SIM_WINDOW_MS = 15_000L

    private val _callState = MutableStateFlow(CallUiState())
    val callState: StateFlow<CallUiState> = _callState.asStateFlow()

    private val _completedRecordings = MutableSharedFlow<CompletedRecordingEvent>(extraBufferCapacity = 8)
    val completedRecordings: SharedFlow<CompletedRecordingEvent> = _completedRecordings.asSharedFlow()

    private val _simCallEndedEvents = MutableSharedFlow<SimCallEndedEvent>(extraBufferCapacity = 4)
    val simCallEndedEvents: SharedFlow<SimCallEndedEvent> = _simCallEndedEvents.asSharedFlow()

    private val _feedbackMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val feedbackMessages: SharedFlow<String> = _feedbackMessages.asSharedFlow()

    private val callCallback = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) {
            syncFromCall(call, state)
        }

        override fun onDetailsChanged(call: Call, details: Call.Details) {
            syncFromCall(call, readCallState(call))
        }
    }

    fun init(context: Context) {
        val ctx = context.applicationContext
        appContext = ctx
        if (simRecorder == null) {
            simRecorder = SimCallRecorder(ctx)
        }
    }

    fun setAutoRecordEnabled(enabled: Boolean) {
        autoRecordEnabled = enabled
    }

    fun setNoiseCancellationEnabled(enabled: Boolean) {
        noiseCancellationEnabled = enabled
        appContext?.let { ctx ->
            if (_callState.value.isActive) {
                com.example.sip.CallAudioRouter.applySystemNoiseSuppressionHint(ctx, enabled)
            }
        }
        _callState.update { if (it.isActive) it.copy(isNoiseCancellationEnabled = enabled) else it }
    }

    fun toggleNoiseCancellation() {
        val next = !noiseCancellationEnabled
        noiseCancellationEnabled = next
        appContext?.let { ctx ->
            SecureSessionStore(ctx).setNoiseCancellationEnabled(next)
            com.example.sip.CallAudioRouter.applySystemNoiseSuppressionHint(ctx, next)
        }
        _callState.update { if (it.isActive) it.copy(isNoiseCancellationEnabled = next) else it }
        _feedbackMessages.tryEmit(
            if (next) "Noise cancellation on" else "Noise cancellation off"
        )
    }

    fun isPrivilegedSimRecordingAvailable(): Boolean {
        val ctx = appContext ?: return false
        return OemRecordingHelper.hasPrivilegedVoiceCallGrant(ctx)
    }

    fun setContactResolver(resolver: (String) -> Pair<String?, String?>) {
        contactResolver = resolver
    }

    fun recordPendingOutgoingSim(number: String, simInfo: TelecomSimInfo?) {
        if (simInfo == null) {
            pendingOutgoingSim = null
            return
        }
        val cleaned = number.trim()
        pendingOutgoingSim = PendingOutgoingSim(
            rawNumber = cleaned,
            canonicalKey = com.example.data.BangladeshNumberUtils.canonicalKey(cleaned),
            simInfo = simInfo,
            recordedAtMs = android.os.SystemClock.elapsedRealtime()
        )
    }

    fun clearPendingOutgoingSim() {
        pendingOutgoingSim = null
    }

    fun attachService(service: CLrosInCallService) {
        serviceRef = service
        init(service.applicationContext)
    }

    fun detachService(service: CLrosInCallService) {
        if (serviceRef === service) {
            serviceRef = null
        }
    }

    fun hasActiveDifferentCall(candidate: Call): Boolean {
        return currentCall != null && currentCall !== candidate && _callState.value.isActive
    }

    fun emitCallNotSentFeedback(context: Context) {
        _feedbackMessages.tryEmit(context.getString(R.string.error_call_not_sent_active_call))
    }

    fun onCallAdded(
        call: Call,
        startMinimized: Boolean = false,
        startWithFloatingOverlay: Boolean = false
    ) {
        currentCall?.unregisterCallback(callCallback)
        currentCall = call
        autoRecordTriggeredForCall = false
        incomingRingStartMillis = 0L
        simCallWasConnected = false
        simCallEndedEmittedForCall = false
        simNoteFinalizedForCall = false
        ringRecordedForCall = false
        call.registerCallback(callCallback)
        appContext?.let { ctx ->
            noiseCancellationEnabled = SecureSessionStore(ctx).isNoiseCancellationEnabled()
            com.example.sip.CallAudioRouter.applySystemNoiseSuppressionHint(ctx, noiseCancellationEnabled)
        }
        syncFromCall(
            call = call,
            telecomState = readCallState(call),
            initialMinimizedOverride = startMinimized,
            initialShowOverlayOverride = startWithFloatingOverlay
        )
        _callState.update { if (it.isActive) it.copy(isNoiseCancellationEnabled = noiseCancellationEnabled) else it }
    }

    fun onCallRemoved(call: Call) {
        if (currentCall === call) {
            val snapshot = _callState.value
            recordMissedSimRingIfNeeded(snapshot)
            finalizeSimRecordingIfNeeded(snapshot, emitToast = false)
            finalizeSimNoteIfNeeded(snapshot)
            emitSimCallEndedIfConnected(snapshot)
            call.unregisterCallback(callCallback)
            currentCall = null
            autoRecordTriggeredForCall = false
            incomingRingStartMillis = 0L
            simCallWasConnected = false
            simCallEndedEmittedForCall = false
            simNoteFinalizedForCall = false
            ringRecordedForCall = false
            stopTimer()
            pendingOutgoingSim = null
            CallOverlayController.resetPopupDismissed()
            _callState.value = CallUiState()
        }
    }

    fun clearForSipOnlyMode() {
        val snapshot = _callState.value
        finalizeSimRecordingIfNeeded(snapshot, emitToast = false)
        finalizeSimNoteIfNeeded(snapshot)
        currentCall?.unregisterCallback(callCallback)
        currentCall = null
        autoRecordTriggeredForCall = false
        incomingRingStartMillis = 0L
        simCallWasConnected = false
        simCallEndedEmittedForCall = false
        simNoteFinalizedForCall = false
        ringRecordedForCall = false
        pendingOutgoingSim = null
        stopTimer()
        CallOverlayController.resetPopupDismissed()
        _callState.value = CallUiState()
    }

    fun onAudioStateChanged(
        isMuted: Boolean,
        isSpeaker: Boolean,
        isExternalAudioRoute: Boolean = false
    ) {
        _callState.update { state ->
            if (!state.isActive) {
                state
            } else {
                state.copy(
                    isMuted = isMuted,
                    isSpeakerOn = isSpeaker,
                    isExternalAudioRoute = isExternalAudioRoute
                )
            }
        }
    }

    fun answer() {
        runCatching { currentCall?.answer(VideoProfile.STATE_AUDIO_ONLY) }
    }

    fun hangup() {
        val call = currentCall ?: return
        val state = readCallState(call)
        runCatching {
            if (state == Call.STATE_RINGING) {
                call.reject(false, null)
            } else {
                call.disconnect()
            }
        }
    }

    @Suppress("DEPRECATION")
    fun silenceIncomingRinger() {
        appContext?.let { ctx ->
            runCatching {
                val tm = ctx.getSystemService(Context.TELECOM_SERVICE) as? android.telecom.TelecomManager
                tm?.silenceRinger()
            }
        }
        _callState.update { state ->
            if (state.phase == CallPhase.INCOMING_RINGING && !state.isRingerMuted) {
                state.copy(isRingerMuted = true)
            } else {
                state
            }
        }
    }

    fun toggleMute() {
        val next = !_callState.value.isMuted
        runCatching { serviceRef?.setMuted(next) }
        _callState.update { if (it.isActive) it.copy(isMuted = next) else it }
    }

    fun toggleHold() {
        val call = currentCall ?: return
        val nextHold = !_callState.value.isOnHold
        runCatching {
            if (nextHold) call.hold() else call.unhold()
        }
    }

    @Suppress("DEPRECATION")
    fun toggleSpeaker() {
        val nextSpeaker = !_callState.value.isSpeakerOn
        runCatching {
            serviceRef?.setAudioRoute(
                if (nextSpeaker) {
                    CallAudioState.ROUTE_SPEAKER
                } else {
                    CallAudioState.ROUTE_WIRED_OR_EARPIECE
                }
            )
        }
        _callState.update { if (it.isActive) it.copy(isSpeakerOn = nextSpeaker) else it }
    }

    fun toggleRecording() {
        val current = _callState.value
        if (!current.isActive || !current.isSimCall) return

        val ctx = appContext
        if (ctx == null || !OemRecordingHelper.hasPrivilegedVoiceCallGrant(ctx)) {
            val message = ctx?.getString(R.string.sim_recording_policy_unavailable_toast)
                ?: "SIM call recording is unavailable due to Android & Google policies"
            _feedbackMessages.tryEmit(message)
            return
        }

        // Before SIM call connects (on privileged/rooted devices), allow arming/disarming standby
        if (current.phase == CallPhase.OUTGOING_CALLING || current.phase == CallPhase.INCOMING_RINGING) {
            val nextStandby = !current.recordingStandby
            _callState.update { it.copy(recordingStandby = nextStandby) }
            _feedbackMessages.tryEmit(
                if (nextStandby) "Recording armed — will start on answer" else "Recording standby off"
            )
            return
        }

        val recorder = ensureRecorder()
        if (recorder == null) {
            _feedbackMessages.tryEmit("Call recorder unavailable")
            return
        }

        if (!current.isRecording) {
            if (!recorder.hasAudioPermission()) {
                _feedbackMessages.tryEmit("Microphone permission is required for call recording")
                return
            }
            if (recordingStartJob?.isActive == true) return
            autoRecordTriggeredForCall = true
            _callState.update {
                it.copy(
                    isRecording = true,
                    recordingStandby = false,
                    recordingSeconds = 0,
                    recordingAudioLevel = 0f,
                    recordingSourceLabel = "Starting…",
                    isRecordingSilencedByOs = false
                )
            }
            launchSimRecordingSession(
                recorder = recorder,
                remoteNumber = current.remoteNumber,
                isAutoStart = false
            )
        } else {
            finalizeSimRecordingIfNeeded(current, emitToast = true)
            _callState.update {
                it.copy(
                    isRecording = false,
                    recordingStandby = false,
                    recordingSeconds = 0,
                    recordingAudioLevel = 0f,
                    recordingSourceLabel = "",
                    isRecordingSilencedByOs = false
                )
            }
        }
    }

    fun sendDtmf(digit: Char) {
        dtmfPlayer.playDigit(digit)
        currentCall?.let { call ->
            runCatching {
                call.playDtmfTone(digit)
                scope.launch {
                    delay(140L)
                    runCatching { call.stopDtmfTone() }
                }
            }
        }
        _callState.update { if (it.isActive) it.copy(dtmfEntered = (it.dtmfEntered + digit).takeLast(24)) else it }
    }

    fun toggleKeypad() {
        _callState.update { if (it.isActive) it.copy(isKeypadVisible = !it.isKeypadVisible) else it }
    }

    fun setMinimized(minimized: Boolean, showFloatingOverlay: Boolean = false) {
        val showOverlay = minimized && showFloatingOverlay
        if (showOverlay || !minimized) {
            CallOverlayController.resetPopupDismissed()
        }
        _callState.update {
            if (!it.isActive) {
                it
            } else {
                it.copy(
                    isMinimized = minimized,
                    showFloatingOverlay = showOverlay
                )
            }
        }
    }

    fun onOverlaySwipedUp() {
        val flags = CallOverlayPresentationPolicy.onOverlaySwipedUp()
        _callState.update {
            if (!it.isActive) {
                it
            } else {
                it.copy(
                    isMinimized = flags.isMinimized,
                    showFloatingOverlay = flags.showFloatingOverlay
                )
            }
        }
    }

    /**
     * Multi-call prevention: blocks dialing another SIM call while any SIM or SIP call is active.
     */
    fun placeAddCall(context: Context, number: String): Boolean {
        val hasActiveSip = runCatching {
            SipManager.getInstance(context.applicationContext).callState.value.isActive
        }.getOrDefault(false)
        if (!CallOverlayPresentationPolicy.canPlaceOutgoingCall(
                hasActiveSimCall = _callState.value.isActive,
                hasActiveSipCall = hasActiveSip
            )
        ) {
            emitCallNotSentFeedback(context)
            return false
        }
        val cleaned = number.trim()
        if (cleaned.isEmpty()) return false
        val activeSlot = _callState.value.accountSlot
        val matchedSim = TelecomHelper.getActiveSims(context).firstOrNull { it.slotIndex == activeSlot }
        val placed = TelecomHelper.placeSimCall(context, cleaned, matchedSim)
        if (!placed) {
            _feedbackMessages.tryEmit("Unable to place SIM call")
        }
        return placed
    }

    private fun ensureRecorder(): SimCallRecorder? {
        if (simRecorder == null) {
            appContext?.let { simRecorder = SimCallRecorder(it) }
        }
        return simRecorder
    }

    private fun launchSimRecordingSession(
        recorder: SimCallRecorder,
        remoteNumber: String,
        isAutoStart: Boolean
    ) {
        val ctx = appContext ?: return
        if (!OemRecordingHelper.hasPrivilegedVoiceCallGrant(ctx)) return

        recordingStartJob?.cancel()
        recordingStartJob = scope.launch {
            val result = withContext(Dispatchers.IO) {
                recorder.start(
                    remoteNumber = remoteNumber,
                    onCaptureTelemetry = { level, compactSource, isSilenced ->
                        _callState.update { state ->
                            if (!state.isActive || !state.isRecording) {
                                state
                            } else {
                                state.copy(
                                    recordingAudioLevel = level,
                                    recordingSourceLabel = compactSource,
                                    isRecordingSilencedByOs = isSilenced
                                )
                            }
                        }
                    }
                )
            }

            if (!isActive || !_callState.value.isActive || !_callState.value.isRecording) {
                if (result.started) {
                    withContext(Dispatchers.IO) { recorder.stop() }
                }
                return@launch
            }

            if (result.started) {
                _callState.update { state ->
                    if (!state.isActive || !state.isRecording) state
                    else state.copy(recordingSourceLabel = result.compactSourceLabel)
                }
                if (!isAutoStart) {
                    _feedbackMessages.tryEmit("SIM recording started (${result.activeSourceLabel})")
                }
            } else {
                _callState.update { state ->
                    if (!state.isActive) state else state.copy(
                        isRecording = false,
                        recordingStandby = false,
                        recordingSeconds = 0,
                        recordingAudioLevel = 0f,
                        recordingSourceLabel = "",
                        isRecordingSilencedByOs = false
                    )
                }
                _feedbackMessages.tryEmit("Unable to capture SIM voice line on this device")
            }
        }
    }

    private fun finalizeSimRecordingIfNeeded(snapshot: CallUiState, emitToast: Boolean) {
        recordingStartJob?.cancel()
        recordingStartJob = null

        val recorder = simRecorder
        val wasRecording = recorder?.isRecording == true
        if (!wasRecording || recorder == null) {
            return
        }

        val ctx = appContext
        scope.launch(Dispatchers.IO) {
            val stopResult = recorder.stop()
            val savedFile = stopResult.file
            if (savedFile != null && stopResult.hadAudibleAudio) {
                val fileDuration = OemRecordingHelper.extractAudioDurationSecondsOrZero(savedFile)
                val duration = when {
                    fileDuration > 0 -> fileDuration
                    stopResult.durationSeconds > 0 -> stopResult.durationSeconds
                    snapshot.recordingSeconds > 0 -> snapshot.recordingSeconds
                    else -> 1
                }
                val published = if (ctx != null) {
                    RecordingStorageHelper.publishRecordingToPublicFolder(
                        context = ctx,
                        sourceFile = savedFile,
                        callerName = snapshot.displayName.takeIf { it.isNotBlank() },
                        callerNumber = snapshot.remoteNumber,
                        isSim = true
                    )
                } else {
                    PublishedRecording(
                        storedPath = savedFile.absolutePath,
                        sizeBytes = savedFile.length(),
                        isPublicMediaStore = false
                    )
                }
                _completedRecordings.tryEmit(
                    CompletedRecordingEvent(
                        filePath = published.storedPath,
                        callerNumber = snapshot.remoteNumber,
                        callerName = snapshot.displayName.takeIf { it.isNotBlank() },
                        accountSlot = snapshot.accountSlot,
                        accountLabel = snapshot.accountLabel.ifBlank { "SIM" },
                        isIncoming = snapshot.isIncoming,
                        durationSeconds = duration,
                        fileSizeBytes = published.sizeBytes
                    )
                )
                if (emitToast) {
                    _feedbackMessages.tryEmit(
                        if (published.isPublicMediaStore) {
                            "Saved to ${RecordingStorageHelper.PUBLIC_DISPLAY_FOLDER}"
                        } else {
                            "Call recording saved"
                        }
                    )
                }
            } else if (emitToast) {
                _feedbackMessages.tryEmit("Unable to capture SIM voice line on this device")
            }
        }
    }

    private fun finalizeSimNoteIfNeeded(snapshot: CallUiState) {
        if (simNoteFinalizedForCall || !snapshot.isActive) return
        simNoteFinalizedForCall = true
        appContext?.let { ctx ->
            com.example.data.ActiveCallNoteStore.onSimCallEnded(ctx, snapshot)
        }
    }

    private fun emitSimCallEndedIfConnected(snapshot: CallUiState) {
        if (!simCallWasConnected || simCallEndedEmittedForCall) return
        simCallEndedEmittedForCall = true
        _simCallEndedEvents.tryEmit(
            SimCallEndedEvent(
                remoteNumber = snapshot.remoteNumber,
                displayName = snapshot.displayName.takeIf { it.isNotBlank() },
                accountSlot = snapshot.accountSlot,
                isIncoming = snapshot.isIncoming
            )
        )
    }

    private fun readCallState(call: Call): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            call.details.state
        } else {
            @Suppress("DEPRECATION")
            call.state
        }
    }

    private fun syncFromCall(
        call: Call,
        telecomState: Int,
        initialMinimizedOverride: Boolean? = null,
        initialShowOverlayOverride: Boolean? = null
    ) {
        val number = call.details?.handle?.schemeSpecificPart?.trim().orEmpty()
        val resolved = contactResolver?.invoke(number)
        val displayName = call.details?.callerDisplayName?.takeIf { it.isNotBlank() }
            ?: resolved?.first
            ?: ""
        val photoUri = resolved?.second

        val current = _callState.value
        val phase = when (telecomState) {
            Call.STATE_RINGING -> CallPhase.INCOMING_RINGING
            Call.STATE_DIALING, Call.STATE_CONNECTING, Call.STATE_SELECT_PHONE_ACCOUNT -> CallPhase.OUTGOING_CALLING
            Call.STATE_ACTIVE -> CallPhase.CONNECTED
            Call.STATE_HOLDING -> CallPhase.ON_HOLD
            Call.STATE_DISCONNECTED, Call.STATE_DISCONNECTING -> CallPhase.IDLE
            else -> current.phase
        }

        if (phase == CallPhase.IDLE) {
            recordMissedSimRingIfNeeded(current)
            finalizeSimRecordingIfNeeded(current, emitToast = false)
            finalizeSimNoteIfNeeded(current)
            emitSimCallEndedIfConnected(current)
            autoRecordTriggeredForCall = false
            incomingRingStartMillis = 0L
            simCallWasConnected = false
            simCallEndedEmittedForCall = false
            simNoteFinalizedForCall = false
            ringRecordedForCall = false
            pendingOutgoingSim = null
            stopTimer()
            CallOverlayController.resetPopupDismissed()
            _callState.value = CallUiState()
            return
        }

        val isFreshCall = !current.isActive
        val privilegedSimRec = isPrivilegedSimRecordingAvailable()
        var recordingNow = current.isRecording
        var recordingStandby = if (isFreshCall) (autoRecordEnabled && privilegedSimRec) else current.recordingStandby
        var recordingSecs = current.recordingSeconds
        var recordingSrcLabel = current.recordingSourceLabel
        var autoRecordRecorder: SimCallRecorder? = null

        if (phase == CallPhase.CONNECTED) {
            simCallWasConnected = true
            incomingRingStartMillis = 0L
            startTimer()
            if (privilegedSimRec && !recordingNow && !autoRecordTriggeredForCall && (autoRecordEnabled || recordingStandby)) {
                autoRecordTriggeredForCall = true
                val recorder = ensureRecorder()
                if (recorder != null && recorder.hasAudioPermission()) {
                    recordingNow = true
                    recordingStandby = false
                    recordingSecs = 0
                    recordingSrcLabel = "Starting…"
                    autoRecordRecorder = recorder
                }
            }
        } else if (phase == CallPhase.INCOMING_RINGING) {
            if (incomingRingStartMillis == 0L) {
                incomingRingStartMillis = System.currentTimeMillis()
            }
            stopTimer()
        } else if (phase == CallPhase.OUTGOING_CALLING) {
            stopTimer()
        }

        val isIncomingDirection = phase == CallPhase.INCOMING_RINGING ||
            (!isFreshCall && current.isIncoming) ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && runCatching {
                call.details?.callDirection == Call.Details.DIRECTION_INCOMING
            }.getOrDefault(false))

        val pendingHint = if (isIncomingDirection) {
            null
        } else {
            pendingOutgoingSim?.takeIf { hint ->
                val withinWindow = (android.os.SystemClock.elapsedRealtime() - hint.recordedAtMs) <= PENDING_OUTGOING_SIM_WINDOW_MS
                val sameNumber = hint.rawNumber == number ||
                    (hint.canonicalKey.isNotEmpty() &&
                        hint.canonicalKey == com.example.data.BangladeshNumberUtils.canonicalKey(number))
                withinWindow && sameNumber
            }?.simInfo
        }

        val (resolvedSlot, accountHandleLabel) = runCatching {
            val svc = serviceRef ?: return@runCatching (
                pendingHint?.let { it.slotIndex to it.displayName.ifBlank { "SIM ${it.slotIndex}" } }
                    ?: (1 to "SIM 1")
                )
            val handle = call.details?.accountHandle
            val activeSims = TelecomHelper.getActiveSims(svc)
            val matchedSim = TelecomHelper.resolveSimForCallHandle(svc, handle, activeSims)

            val tm = svc.getSystemService(android.telecom.TelecomManager::class.java)
            val phoneAccountLabel = handle?.let {
                runCatching { tm?.getPhoneAccount(it)?.label?.toString()?.trim() }.getOrNull()
            }.orEmpty()

            when {
                matchedSim != null -> {
                    if (phase != CallPhase.OUTGOING_CALLING || handle != null) {
                        pendingOutgoingSim = null
                    }
                    val slot = matchedSim.slotIndex
                    val systemSimName = matchedSim.displayName.takeIf { it.isNotBlank() }
                        ?: phoneAccountLabel.takeIf { it.isNotBlank() }
                        ?: matchedSim.carrierName.takeIf { it.isNotBlank() }
                        ?: "SIM $slot"
                    slot to systemSimName
                }

                // While Telecom is still binding the SIM (handle == null in CONNECTING/DIALING) or
                // when an OEM wraps handle.id opaquely, honor the SIM the user explicitly tapped
                // rather than falling back to SIM 1.
                pendingHint != null -> {
                    val slot = pendingHint.slotIndex
                    val name = pendingHint.displayName.takeIf { it.isNotBlank() }
                        ?: phoneAccountLabel.takeIf { it.isNotBlank() }
                        ?: pendingHint.carrierName.takeIf { it.isNotBlank() }
                        ?: "SIM $slot"
                    slot to name
                }

                !isFreshCall && current.isSimCall && current.accountSlot > 0 -> {
                    current.accountSlot to current.accountLabel.ifBlank { "SIM ${current.accountSlot}" }
                }

                handle != null -> {
                    val guessedSlot = TelecomHelper.resolveSimSlotForPhoneAccountId(handle.id, activeSims)
                    val guessedSim = activeSims.firstOrNull { it.slotIndex == guessedSlot }
                    val slot = guessedSim?.slotIndex ?: guessedSlot
                    val label = guessedSim?.displayName?.takeIf { it.isNotBlank() }
                        ?: phoneAccountLabel.takeIf { it.isNotBlank() }
                        ?: "SIM $slot"
                    slot to label
                }

                else -> {
                    val first = activeSims.firstOrNull()
                    val slot = first?.slotIndex ?: 1
                    val name = first?.displayName?.takeIf { it.isNotBlank() } ?: "SIM $slot"
                    slot to name
                }
            }
        }.getOrDefault(
            pendingHint?.let { it.slotIndex to it.displayName.ifBlank { "SIM ${it.slotIndex}" } }
                ?: (1 to "SIM 1")
        )

        val isWifiCalling = runCatching {
            call.details?.hasProperty(Call.Details.PROPERTY_WIFI) == true
        }.getOrDefault(false)

        val simQualityTier = when (phase) {
            CallPhase.CONNECTED, CallPhase.ON_HOLD -> NetworkQualityTier.EXCELLENT
            else -> NetworkQualityTier.MEASURING
        }

        val minimized = when {
            initialMinimizedOverride != null -> initialMinimizedOverride
            isFreshCall && phase == CallPhase.INCOMING_RINGING -> false
            else -> current.isMinimized
        }
        val showOverlay = when {
            initialShowOverlayOverride != null -> initialShowOverlayOverride && minimized
            isFreshCall -> false
            else -> current.showFloatingOverlay && minimized
        }

        val resolvedSessionId = if (isFreshCall || current.callSessionId == 0L) {
            com.example.sip.CallSessionIdGenerator.next()
        } else {
            current.callSessionId
        }
        val resolvedStartMillis = if (isFreshCall || current.callStartedAtMillis <= 0L) {
            runCatching { call.details?.creationTimeMillis }.getOrNull()?.takeIf { it > 0L }
                ?: System.currentTimeMillis()
        } else {
            current.callStartedAtMillis
        }

        _callState.value = current.copy(
            phase = phase,
            callSessionId = resolvedSessionId,
            callStartedAtMillis = resolvedStartMillis,
            remoteNumber = number,
            displayName = displayName,
            photoUri = photoUri,
            accountSlot = resolvedSlot,
            accountLabel = accountHandleLabel,
            isIncoming = phase == CallPhase.INCOMING_RINGING || current.isIncoming,
            isSimCall = true,
            isWifiCalling = isWifiCalling,
            isOnHold = phase == CallPhase.ON_HOLD,
            isRecording = recordingNow,
            recordingStandby = recordingStandby,
            recordingSeconds = recordingSecs,
            recordingSourceLabel = recordingSrcLabel,
            isMinimized = minimized,
            showFloatingOverlay = showOverlay,
            statusDetail = when (phase) {
                CallPhase.INCOMING_RINGING -> "Incoming SIM call"
                CallPhase.OUTGOING_CALLING -> "Calling via $accountHandleLabel…"
                CallPhase.ON_HOLD -> "On Hold"
                CallPhase.CONNECTED -> if (isWifiCalling) "$accountHandleLabel • VoWiFi" else "$accountHandleLabel • Cellular"
                CallPhase.IDLE -> ""
            },
            networkQuality = CallNetworkQuality(
                tier = simQualityTier,
                bars = simQualityTier.defaultBars,
                codecLabel = if (isWifiCalling) "Wi-Fi Calling" else "Cellular Voice",
                networkTransport = if (isWifiCalling) "VoWiFi" else "Cellular",
                isWifiCalling = isWifiCalling
            )
        )

        autoRecordRecorder?.let { recorder ->
            launchSimRecordingSession(
                recorder = recorder,
                remoteNumber = number,
                isAutoStart = true
            )
        }
    }

    private fun startTimer() {
        if (timerJob?.isActive == true) return
        timerJob = scope.launch {
            while (isActive) {
                delay(1000L)
                _callState.update { s ->
                    if (s.phase == CallPhase.CONNECTED && !s.isOnHold) {
                        s.copy(
                            durationSeconds = s.durationSeconds + 1,
                            recordingSeconds = if (s.isRecording) s.recordingSeconds + 1 else s.recordingSeconds
                        )
                    } else if (s.phase == CallPhase.ON_HOLD && s.isRecording) {
                        s.copy(recordingSeconds = s.recordingSeconds + 1)
                    } else s
                }
            }
        }
    }

    private fun recordMissedSimRingIfNeeded(snapshot: CallUiState) {
        if (ringRecordedForCall) return
        if (!snapshot.isIncoming || simCallWasConnected || incomingRingStartMillis <= 0L) return
        val number = snapshot.remoteNumber.trim()
        if (number.isEmpty()) return
        val elapsedSec = ((System.currentTimeMillis() - incomingRingStartMillis) / 1000L)
            .toInt()
            .coerceAtLeast(1)
        ringRecordedForCall = true
        appContext?.let { ctx ->
            SecureSessionStore(ctx).recordSimMissedRingDuration(
                number = number,
                callStartOrEndMillis = incomingRingStartMillis,
                ringSeconds = elapsedSec
            )
        }
    }

    private fun stopTimer() {
        timerJob?.cancel()
        timerJob = null
    }
}
