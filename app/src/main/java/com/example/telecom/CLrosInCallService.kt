package com.example.telecom

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import android.telecom.VideoProfile
import com.example.CallActivity
import com.example.data.SecureSessionStore
import com.example.sip.CallNetworkQuality
import com.example.sip.CallNotificationBuilder
import com.example.sip.CallOverlayController
import com.example.sip.CallPhase
import com.example.sip.CallUiState
import com.example.sip.CompletedRecordingEvent
import com.example.sip.DtmfTonePlayer
import com.example.sip.NetworkQualityTier
import com.example.sip.OverlayPermissionChecker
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

    override fun onCreate() {
        super.onCreate()
        SimCallBridge.init(applicationContext)
        SimCallBridge.attachService(this)

        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        CallNotificationBuilder.ensureChannels(this, notificationManager)

        val sessionStore = SecureSessionStore(applicationContext)
        SimCallBridge.setAutoRecordEnabled(sessionStore.isAutoRecordEnabled())
        SimCallBridge.setNoiseCancellationEnabled(sessionStore.isNoiseCancellationEnabled())
        SimCallBridge.setSimSpeakerAssistEnabled(sessionStore.isSimSpeakerAssistEnabled())
        SimCallBridge.setPreferredAudioSource(sessionStore.getSimRecordAudioSource())
        CallOverlayController.setRuntimeOptIn(sessionStore.isFloatingOverlayEnabled())

        overlayController = CallOverlayController(
            context = this,
            onAnswer = {
                // Keep minimized when answered from the floating popup so the user stays in their app
                SimCallBridge.answer()
            },
            onDeclineOrHangup = {
                SimCallBridge.hangup()
            },
            onToggleSpeaker = {
                SimCallBridge.toggleSpeaker()
            },
            onExpandFullScreen = {
                CallOverlayController.resetPopupDismissed()
                SimCallBridge.setMinimized(false)
                overlayController.dismiss()
                CallActivity.launch(this)
            },
            onSwipeUpDismiss = {
                // Popup hidden; ongoing/incoming system notification remains active in the shade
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
        val lockedOrOff = CallNotificationBuilder.isDeviceLockedOrScreenOff(applicationContext)

        // Unlocked incoming calls stay minimized so either the fixed black popup (overlay ON)
        // or Android's heads-up notification banner (overlay OFF) handles them without hijacking screen.
        // Screen-off/locked incoming calls and outgoing calls open full screen immediately.
        val startMinimized = isIncoming && !lockedOrOff
        CallOverlayController.resetPopupDismissed()
        SimCallBridge.onCallAdded(call, startMinimized = startMinimized)

        if (!startMinimized) {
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
                isSpeaker = audioState.route == CallAudioState.ROUTE_SPEAKER
            )
        }
    }

    private fun observeSimCallPresentation() {
        serviceScope.launch {
            combine(
                SimCallBridge.callState,
                CallOverlayController.runtimeOptIn,
                CallOverlayController.popupDismissed
            ) { call, overlayOptIn, popupDismissed ->
                Triple(call, overlayOptIn, popupDismissed)
            }.collect { (call, overlayOptIn, popupDismissed) ->
                updateOverlayAndNotification(call, overlayOptIn, popupDismissed)
            }
        }
    }

    private fun updateOverlayAndNotification(
        call: CallUiState,
        overlayOptIn: Boolean,
        popupDismissed: Boolean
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
        val systemOverlayGranted = OverlayPermissionChecker.hasVerifiedOverlayPermission(this)
        val showOverlay = systemOverlayGranted && overlayOptIn && !popupDismissed && call.isMinimized && !lockedOrOff
        val overlayActive = if (showOverlay) {
            overlayController.showOrUpdate(call, userOptedIn = true)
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
                // When the black popup is showing (or was swiped up into the shade), stay on the
                // quiet shade channel so Android does NOT drop a duplicate heads-up banner.
                val suppressedBannerAfterSwipe = popupDismissed && incomingPopupShownForCall
                val useBannerChannel = lockedOrOff || (!overlayActive && !suppressedBannerAfterSwipe)
                val key = "SIM_IN|${call.remoteNumber}|${call.title}|$useBannerChannel|$useFullScreen"
                if (key != lastNotificationKey) {
                    lastNotificationKey = key
                    val notification = CallNotificationBuilder.buildIncomingCallNotification(
                        context = this,
                        call = call,
                        useBannerChannel = useBannerChannel,
                        useFullScreenIntent = useFullScreen,
                        openCallRequestCode = REQ_OPEN_SIM_INCOMING,
                        answerIntent = createSimActionPendingIntent(
                            REQ_SIM_ANSWER,
                            SimCallActionReceiver.ACTION_SIM_ANSWER
                        ),
                        declineIntent = createSimActionPendingIntent(
                            REQ_SIM_DECLINE,
                            SimCallActionReceiver.ACTION_SIM_DECLINE
                        )
                    )
                    runCatching { notificationManager.notify(SIM_CALL_NOTIFICATION_ID, notification) }
                }
            }

            CallPhase.OUTGOING_CALLING, CallPhase.CONNECTED, CallPhase.ON_HOLD -> {
                val key = "SIM_ON|${call.phase}|${call.remoteNumber}|${call.title}|${call.isMuted}|${call.isRecording}"
                if (key != lastNotificationKey) {
                    lastNotificationKey = key
                    val notification = CallNotificationBuilder.buildOngoingCallNotification(
                        context = this,
                        call = call,
                        openCallRequestCode = REQ_OPEN_SIM_ONGOING,
                        hangupIntent = createSimActionPendingIntent(
                            REQ_SIM_HANGUP,
                            SimCallActionReceiver.ACTION_SIM_HANGUP
                        )
                    )
                    runCatching { notificationManager.notify(SIM_CALL_NOTIFICATION_ID, notification) }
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
    private var simSpeakerAssistEnabled: Boolean = false
    private var preferredAudioSource: SimRecordAudioSource = SimRecordAudioSource.AUTO
    private var speakerActivatedByAssist: Boolean = false
    private var savedVoiceCallVolumeBeforeRec: Int? = null
    private var autoRecordTriggeredForCall: Boolean = false
    private var incomingRingStartMillis: Long = 0L
    private var simCallWasConnected: Boolean = false
    private var simCallEndedEmittedForCall: Boolean = false
    private var ringRecordedForCall: Boolean = false

    private val _callState = MutableStateFlow(CallUiState())
    val callState: StateFlow<CallUiState> = _callState.asStateFlow()

    private val _completedRecordings = MutableSharedFlow<CompletedRecordingEvent>(extraBufferCapacity = 8)
    val completedRecordings: SharedFlow<CompletedRecordingEvent> = _completedRecordings.asSharedFlow()

    private val _simCallEndedEvents = MutableSharedFlow<SimCallEndedEvent>(extraBufferCapacity = 4)
    val simCallEndedEvents: SharedFlow<SimCallEndedEvent> = _simCallEndedEvents.asSharedFlow()

    private val _feedbackMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val feedbackMessages: SharedFlow<String> = _feedbackMessages.asSharedFlow()

    private val _simRecordingRestrictedEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val simRecordingRestrictedEvents: SharedFlow<Unit> = _simRecordingRestrictedEvents.asSharedFlow()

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

    fun setSimSpeakerAssistEnabled(enabled: Boolean) {
        simSpeakerAssistEnabled = enabled
    }

    fun setPreferredAudioSource(source: SimRecordAudioSource) {
        preferredAudioSource = source
    }

    fun setContactResolver(resolver: (String) -> Pair<String?, String?>) {
        contactResolver = resolver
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

    fun onCallAdded(call: Call, startMinimized: Boolean = false) {
        currentCall?.unregisterCallback(callCallback)
        currentCall = call
        autoRecordTriggeredForCall = false
        incomingRingStartMillis = 0L
        simCallWasConnected = false
        simCallEndedEmittedForCall = false
        ringRecordedForCall = false
        call.registerCallback(callCallback)
        appContext?.let { ctx ->
            noiseCancellationEnabled = SecureSessionStore(ctx).isNoiseCancellationEnabled()
            com.example.sip.CallAudioRouter.applySystemNoiseSuppressionHint(ctx, noiseCancellationEnabled)
        }
        syncFromCall(call, readCallState(call), initialMinimizedOverride = startMinimized)
        _callState.update { if (it.isActive) it.copy(isNoiseCancellationEnabled = noiseCancellationEnabled) else it }
    }

    fun onCallRemoved(call: Call) {
        if (currentCall === call) {
            val snapshot = _callState.value
            recordMissedSimRingIfNeeded(snapshot)
            finalizeSimRecordingIfNeeded(snapshot, emitToast = false)
            emitSimCallEndedIfConnected(snapshot)
            call.unregisterCallback(callCallback)
            currentCall = null
            autoRecordTriggeredForCall = false
            incomingRingStartMillis = 0L
            simCallWasConnected = false
            simCallEndedEmittedForCall = false
            ringRecordedForCall = false
            stopTimer()
            CallOverlayController.resetPopupDismissed()
            _callState.value = CallUiState()
        }
    }

    fun clearForSipOnlyMode() {
        finalizeSimRecordingIfNeeded(_callState.value, emitToast = false)
        currentCall?.unregisterCallback(callCallback)
        currentCall = null
        autoRecordTriggeredForCall = false
        incomingRingStartMillis = 0L
        simCallWasConnected = false
        simCallEndedEmittedForCall = false
        ringRecordedForCall = false
        stopTimer()
        CallOverlayController.resetPopupDismissed()
        _callState.value = CallUiState()
    }

    fun onAudioStateChanged(isMuted: Boolean, isSpeaker: Boolean) {
        _callState.update { state ->
            if (!state.isActive) state else state.copy(isMuted = isMuted, isSpeakerOn = isSpeaker)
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
                if (nextSpeaker) CallAudioState.ROUTE_SPEAKER else CallAudioState.ROUTE_EARPIECE
            )
        }
        _callState.update { if (it.isActive) it.copy(isSpeakerOn = nextSpeaker) else it }
    }

    fun toggleRecording() {
        val current = _callState.value
        if (!current.isActive || !current.isSimCall) return

        // Before SIM call connects, allow arming/disarming recording standby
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
                callerTitle = current.title,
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

    fun setMinimized(minimized: Boolean) {
        if (minimized) {
            CallOverlayController.resetPopupDismissed()
        }
        _callState.update { if (it.isActive) it.copy(isMinimized = minimized) else it }
    }

    /**
     * Places an additional cellular call via Telecom while holding the active SIM call if needed.
     */
    fun placeAddCall(context: Context, number: String): Boolean {
        val cleaned = number.trim()
        if (cleaned.isEmpty()) return false
        runCatching {
            val call = currentCall
            if (call != null && _callState.value.phase == CallPhase.CONNECTED) {
                call.hold()
            }
        }
        val activeSlot = _callState.value.accountSlot
        val matchedSim = TelecomHelper.getActiveSims(context).firstOrNull { it.slotIndex == activeSlot }
        val placed = TelecomHelper.placeSimCall(context, cleaned, matchedSim)
        if (!placed) {
            _feedbackMessages.tryEmit("Unable to place additional SIM call")
        }
        return placed
    }

    private fun ensureRecorder(): SimCallRecorder? {
        if (simRecorder == null) {
            appContext?.let { simRecorder = SimCallRecorder(it) }
        }
        return simRecorder
    }

    @Suppress("DEPRECATION")
    private fun launchSimRecordingSession(
        recorder: SimCallRecorder,
        remoteNumber: String,
        callerTitle: String,
        isAutoStart: Boolean
    ) {
        val ctx = appContext ?: return
        recordingStartJob?.cancel()
        recordingStartJob = scope.launch {
            val fgsContext = SimRecordingForegroundService.startAndAwaitForeground(ctx, callerTitle)
            if (!isActive || !_callState.value.isActive || !_callState.value.isRecording) {
                SimRecordingForegroundService.stop(ctx)
                return@launch
            }

            val helperContext = CallRecordingAccessibilityService.activeServiceContext()
            val helperCheck = CallRecordingAccessibilityService.checkHealth(ctx)
            val helperActive = helperContext != null && helperCheck.isOperational
            if (helperCheck.health == AccessibilityHelperHealth.MALFUNCTIONING &&
                !OemRecordingHelper.hasPrivilegedVoiceCallGrant(ctx)
            ) {
                _feedbackMessages.tryEmit(
                    "Call Recording Helper malfunctioned in Android settings — toggle it Off & On to avoid silent recordings"
                )
            }
            val result = withContext(Dispatchers.IO) {
                recorder.start(
                    captureContext = helperContext ?: fgsContext,
                    secondaryCaptureContext = if (helperContext != null) fgsContext else null,
                    hasAccessibilityHelper = helperActive,
                    remoteNumber = remoteNumber,
                    preferredSource = preferredAudioSource,
                    onFallbackFromDirectLine = { sourceLabel ->
                        scope.launch {
                            if (!_callState.value.isActive || !_callState.value.isRecording) return@launch
                            if (simSpeakerAssistEnabled && !_callState.value.isSpeakerOn) {
                                speakerActivatedByAssist = true
                                runCatching { serviceRef?.setAudioRoute(CallAudioState.ROUTE_SPEAKER) }
                                _callState.update { if (it.isActive) it.copy(isSpeakerOn = true) else it }
                                _feedbackMessages.tryEmit("Direct line restricted by OS — switched to $sourceLabel + Speaker Assist")
                            } else {
                                if (!_callState.value.isSpeakerOn) {
                                    boostEarpieceCallVolumeForRecording(ctx)
                                }
                                if (preferredAudioSource == SimRecordAudioSource.VOICE_CALL) {
                                    _feedbackMessages.tryEmit("OS restricted VOICE_CALL — switched to $sourceLabel")
                                }
                            }
                        }
                    },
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
                SimRecordingForegroundService.stop(ctx)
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
                SimRecordingForegroundService.stop(ctx)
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
                _simRecordingRestrictedEvents.tryEmit(Unit)
                _feedbackMessages.tryEmit("Unable to start SIM call recording on this device")
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun finalizeSimRecordingIfNeeded(snapshot: CallUiState, emitToast: Boolean) {
        recordingStartJob?.cancel()
        recordingStartJob = null

        val recorder = simRecorder
        val wasRecording = recorder?.isRecording == true

        if (speakerActivatedByAssist) {
            speakerActivatedByAssist = false
            runCatching { serviceRef?.setAudioRoute(CallAudioState.ROUTE_EARPIECE) }
            _callState.update { if (it.isActive) it.copy(isSpeakerOn = false) else it }
        }
        restoreEarpieceCallVolumeAfterRecording()

        if (!wasRecording || recorder == null) {
            appContext?.let { SimRecordingForegroundService.stop(it) }
            return
        }

        val ctx = appContext
        scope.launch(Dispatchers.IO) {
            val stopResult = recorder.stop()
            ctx?.let { SimRecordingForegroundService.stop(it) }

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
            } else if (stopResult.wasSilencedByOs || !stopResult.hadAudibleAudio) {
                _simRecordingRestrictedEvents.tryEmit(Unit)
                val helperHealth = ctx?.let { CallRecordingAccessibilityService.checkHealth(it).health }
                val silenceHint = when (helperHealth) {
                    AccessibilityHelperHealth.MALFUNCTIONING ->
                        "Call Recording Helper malfunctioned in Android settings — open Accessibility settings and toggle it Off, then back On"
                    AccessibilityHelperHealth.HEALTHY_CONNECTED ->
                        "Device silenced direct SIM capture — try enabling Speaker Assist or linking your Built-in Recorder folder in Call Recording settings"
                    else ->
                        "Android silenced SIM capture — enable Call Recording Helper in Call Recording settings to unblock Android 10–17 SIM recording"
                }
                _feedbackMessages.tryEmit(silenceHint)
            } else if (emitToast) {
                _feedbackMessages.tryEmit("Recording too short — discarded")
            }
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
        initialMinimizedOverride: Boolean? = null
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
            emitSimCallEndedIfConnected(current)
            autoRecordTriggeredForCall = false
            incomingRingStartMillis = 0L
            simCallWasConnected = false
            simCallEndedEmittedForCall = false
            ringRecordedForCall = false
            stopTimer()
            CallOverlayController.resetPopupDismissed()
            _callState.value = CallUiState()
            return
        }

        val isFreshCall = !current.isActive
        var recordingNow = current.isRecording
        var recordingStandby = if (isFreshCall) autoRecordEnabled else current.recordingStandby
        var recordingSecs = current.recordingSeconds
        var recordingSrcLabel = current.recordingSourceLabel
        var autoRecordRecorder: SimCallRecorder? = null

        if (phase == CallPhase.CONNECTED) {
            simCallWasConnected = true
            incomingRingStartMillis = 0L
            startTimer()
            if (!recordingNow && !autoRecordTriggeredForCall && (autoRecordEnabled || recordingStandby)) {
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

        val (resolvedSlot, accountHandleLabel) = runCatching {
            val svc = serviceRef ?: return@runCatching (1 to "SIM 1")
            val handle = call.details?.accountHandle
            val activeSims = TelecomHelper.getActiveSims(svc)
            val matchedSim = if (handle != null) {
                activeSims.firstOrNull { sim ->
                    sim.phoneAccountHandle == handle ||
                        (sim.phoneAccountHandle?.id != null && sim.phoneAccountHandle.id == handle.id) ||
                        (sim.subscriptionId > 0 && handle.id.contains(sim.subscriptionId.toString()))
                }
            } else {
                null
            } ?: activeSims.firstOrNull()

            val tm = svc.getSystemService(android.telecom.TelecomManager::class.java)
            val phoneAccountLabel = handle?.let {
                tm?.getPhoneAccount(it)?.label?.toString()?.trim()
            }.orEmpty()

            val slot = matchedSim?.slotIndex ?: 1
            val systemSimName = matchedSim?.displayName?.takeIf { it.isNotBlank() }
                ?: phoneAccountLabel.takeIf { it.isNotBlank() }
                ?: matchedSim?.carrierName?.takeIf { it.isNotBlank() }
                ?: "SIM $slot"
            slot to systemSimName
        }.getOrDefault(1 to "SIM 1")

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

        _callState.value = current.copy(
            phase = phase,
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
                callerTitle = displayName.ifBlank { number },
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

    private fun boostEarpieceCallVolumeForRecording(context: Context) {
        runCatching {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_VOICE_CALL)
            if (maxVol <= 0) return
            val currentVol = am.getStreamVolume(AudioManager.STREAM_VOICE_CALL)
            val targetVol = ((maxVol * 9) / 10).coerceAtLeast(1).coerceAtMost(maxVol)
            if (currentVol < targetVol) {
                if (savedVoiceCallVolumeBeforeRec == null) {
                    savedVoiceCallVolumeBeforeRec = currentVol
                }
                am.setStreamVolume(AudioManager.STREAM_VOICE_CALL, targetVol, 0)
            }
        }
    }

    private fun restoreEarpieceCallVolumeAfterRecording() {
        val original = savedVoiceCallVolumeBeforeRec ?: return
        savedVoiceCallVolumeBeforeRec = null
        val ctx = appContext ?: return
        runCatching {
            val am = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            am.setStreamVolume(AudioManager.STREAM_VOICE_CALL, original, 0)
        }
    }

    private fun stopTimer() {
        timerJob?.cancel()
        timerJob = null
    }
}
