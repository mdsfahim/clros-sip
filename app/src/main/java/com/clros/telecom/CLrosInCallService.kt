package com.clros.telecom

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
import com.clros.CallActivity
import com.clros.R
import com.clros.data.BangladeshNumberUtils
import com.clros.data.DialerRepository
import com.clros.data.SecureSessionStore
import com.clros.data.local.CallDirection
import com.clros.sip.CallConferencePolicy
import com.clros.sip.CallConferenceState
import com.clros.sip.CallNetworkQuality
import com.clros.sip.CallNotificationBuilder
import com.clros.sip.CallOverlayController
import com.clros.sip.CallOverlayPresentationPolicy
import com.clros.sip.CallPhase
import com.clros.sip.CallScreenVisibility
import com.clros.sip.CallUiState
import com.clros.sip.CompletedRecordingEvent
import com.clros.sip.ConferenceActionCheck
import com.clros.sip.ConferenceParticipant
import com.clros.sip.DtmfDialPolicy
import com.clros.sip.DtmfTonePlayer
import com.clros.sip.FloatingOverlayStyle
import com.clros.sip.FloatingOverlayThemeMode
import com.clros.sip.NetworkQualityTier
import com.clros.sip.OverlayPermissionChecker
import com.clros.sip.SerializedDtmfQueue
import com.clros.sip.SipManager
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
    private var fullScreenShownForCall: Boolean = false
    private var lastPostedWasBanner: Boolean = false
    private var isInForeground: Boolean = false
    private var lastObservedSimPhase: CallPhase = CallPhase.IDLE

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
        val isConferenceParent = runCatching {
            call.details?.hasProperty(Call.Details.PROPERTY_CONFERENCE) == true
        }.getOrDefault(false)
        val isConferenceChild = runCatching { call.parent != null }.getOrDefault(false)
        val hasActiveSip = runCatching {
            SipManager.getInstance(applicationContext).callState.value.isActive
        }.getOrDefault(false)

        // Strictly prevent mixing SIM and SIP calls into one conference.
        if (!isIncoming && hasActiveSip) {
            runCatching { call.disconnect() }
            SimCallBridge.emitFeedback("SIM and SIP calls cannot be merged into one conference")
            return
        }

        // Allow conference parents, conference children, incoming call-waiting, and Add-Call legs
        // initiated from the active SIM call screen. Block unintended duplicate outgoing dials.
        if (!isIncoming && !isConferenceParent && !isConferenceChild &&
            SimCallBridge.hasActiveDifferentCall(call) &&
            !SimCallBridge.isExpectingAdditionalSimCall()
        ) {
            runCatching { call.disconnect() }
            SimCallBridge.emitCallNotSentFeedback(applicationContext)
            return
        }

        val hadExistingSimCall = SimCallBridge.callState.value.isActive
        val lockedOrOff = CallNotificationBuilder.isDeviceLockedOrScreenOff(applicationContext)
        val flags = if (isIncoming) {
            CallOverlayPresentationPolicy.onIncomingCallArrived(lockedOrOff)
        } else {
            CallOverlayPresentationPolicy.onOutgoingCallStarted()
        }

        CrossCallCoordinator.onLineBecameActive(
            line = ActiveCallLineType.SIM,
            otherLineActive = hasActiveSip
        )

        if (!hadExistingSimCall && !hasActiveSip) {
            CallOverlayController.resetPopupDismissed()
        }
        SimCallBridge.onCallAdded(
            call = call,
            startMinimized = if (hadExistingSimCall || hasActiveSip) false else flags.isMinimized,
            startWithFloatingOverlay = if (hadExistingSimCall || hasActiveSip) false else flags.showFloatingOverlay
        )

        if (!flags.isMinimized || hadExistingSimCall || hasActiveSip) {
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
            val overlayVisualFlow = combine(
                CallOverlayController.runtimeStyle,
                CallOverlayController.runtimeThemeMode
            ) { style, themeMode -> style to themeMode }

            val crossCallGateFlow = combine(
                SipManager.getInstance(applicationContext).callState,
                CrossCallCoordinator.preferredFocusedLine
            ) { sipCall, preferredLine -> sipCall.isActive to preferredLine }

            combine(
                SimCallBridge.callState,
                CallOverlayController.runtimeOptIn,
                CallOverlayController.popupDismissed,
                overlayVisualFlow,
                crossCallGateFlow
            ) { call, overlayOptIn, popupDismissed, visual, crossGate ->
                SimOverlayPresentation(
                    call = call,
                    overlayOptIn = overlayOptIn,
                    popupDismissed = popupDismissed,
                    overlayStyle = visual.first,
                    overlayThemeMode = visual.second,
                    sipCallActive = crossGate.first,
                    preferredFocusedLine = crossGate.second
                )
            }.collect { snap ->
                updateOverlayAndNotification(
                    call = snap.call,
                    overlayOptIn = snap.overlayOptIn,
                    popupDismissed = snap.popupDismissed,
                    overlayStyle = snap.overlayStyle,
                    overlayThemeMode = snap.overlayThemeMode,
                    sipCallActive = snap.sipCallActive,
                    preferredFocusedLine = snap.preferredFocusedLine
                )
            }
        }
        serviceScope.launch {
            CallScreenVisibility.hasOpenedForActiveCall.collect { opened ->
                val simCall = SimCallBridge.callState.value
                if (opened && simCall.isActive && simCall.isSimCall && simCall.phase == CallPhase.INCOMING_RINGING) {
                    updateOverlayAndNotification(
                        call = simCall,
                        overlayOptIn = CallOverlayController.runtimeOptIn.value,
                        popupDismissed = CallOverlayController.popupDismissed.value,
                        overlayStyle = CallOverlayController.runtimeStyle.value,
                        overlayThemeMode = CallOverlayController.runtimeThemeMode.value,
                        sipCallActive = SipManager.getInstance(applicationContext).callState.value.isActive,
                        preferredFocusedLine = CrossCallCoordinator.preferredFocusedLine.value
                    )
                }
            }
        }
    }

    private data class SimOverlayPresentation(
        val call: CallUiState,
        val overlayOptIn: Boolean,
        val popupDismissed: Boolean,
        val overlayStyle: FloatingOverlayStyle,
        val overlayThemeMode: FloatingOverlayThemeMode,
        val sipCallActive: Boolean,
        val preferredFocusedLine: ActiveCallLineType
    )

    private fun updateOverlayAndNotification(
        call: CallUiState,
        overlayOptIn: Boolean,
        popupDismissed: Boolean,
        overlayStyle: FloatingOverlayStyle,
        overlayThemeMode: FloatingOverlayThemeMode,
        sipCallActive: Boolean,
        preferredFocusedLine: ActiveCallLineType
    ) {
        val nextPhase = if (call.isActive && call.isSimCall) call.phase else CallPhase.IDLE
        val phaseEvent = CallVibrationPolicy.resolveCallEventTransition(
            previousPhase = lastObservedSimPhase,
            nextPhase = nextPhase
        )
        lastObservedSimPhase = nextPhase
        if (phaseEvent != null) {
            val vibStore = SecureSessionStore(applicationContext)
            CallVibrationController.playCallEvent(
                context = applicationContext,
                enabled = vibStore.isCallEventVibrationEnabled(),
                style = vibStore.getCallEventVibrationStyle()
            )
        }

        if (!call.isActive || !call.isSimCall) {
            incomingPopupShownForCall = false
            fullScreenShownForCall = false
            lastPostedWasBanner = false
            if (!sipCallActive) {
                CallScreenVisibility.resetForIdle()
            }
            overlayController.dismiss()
            if (lastNotificationKey != null) {
                lastNotificationKey = null
                cancelSimCallNotification()
            }
            return
        }

        if (call.phase != CallPhase.INCOMING_RINGING) {
            incomingPopupShownForCall = false
            fullScreenShownForCall = false
            lastPostedWasBanner = false
        } else if (CallScreenVisibility.hasOpenedForActiveCall.value || CallScreenVisibility.isFullScreenVisible.value) {
            fullScreenShownForCall = true
        }

        val lockedOrOff = CallNotificationBuilder.isDeviceLockedOrScreenOff(this)
        val systemOverlayGranted = overlayController.canDrawOverlays()
        val crossOverlayAllowed = CrossCallCoordinator.shouldSimShowOverlay(
            simActive = call.isActive,
            sipActive = sipCallActive,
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

        when (call.phase) {
            CallPhase.INCOMING_RINGING -> {
                val useFullScreen = lockedOrOff && !call.isMinimized && !sipCallActive && !fullScreenShownForCall
                // When the floating popup is showing, was swiped up into the shade, OR full-screen
                // CallActivity is visible / has already opened for this call, stay on the quiet
                // shade channel so Android does NOT drop a duplicate heads-up banner.
                val suppressedBannerAfterSwipe = popupDismissed && incomingPopupShownForCall
                val useBannerChannel = CallNotificationBuilder.shouldUseIncomingBannerChannel(
                    otherLineActive = sipCallActive,
                    isDeviceLockedOrScreenOff = lockedOrOff,
                    overlayActive = overlayActive,
                    suppressedBannerAfterSwipe = suppressedBannerAfterSwipe,
                    fullScreenSuppressedForCall = fullScreenShownForCall
                )
                val key = "SIM_IN|${call.remoteNumber}|${call.title}|${call.secondaryCallerIdName}|$useBannerChannel|$useFullScreen|$sipCallActive"
                if (key != lastNotificationKey) {
                    val downgradingFromBanner = lastPostedWasBanner && !useBannerChannel
                    lastNotificationKey = key
                    lastPostedWasBanner = useBannerChannel
                    if (downgradingFromBanner) {
                        cancelSimCallNotification()
                    }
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
                val key = "SIM_ON|${call.phase}|${call.remoteNumber}|${call.title}|${call.secondaryCallerIdName}|${call.isMuted}|${call.isRecording}"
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
    private var activeDtmfCall: Call? = null
    private val simDtmfQueue = SerializedDtmfQueue(
        scope = scope,
        toneDurationMs = DtmfDialPolicy.SIM_TONE_DURATION_MS,
        interDigitPauseMs = DtmfDialPolicy.SIM_INTER_DIGIT_PAUSE_MS,
        onStartTone = { digit ->
            val target = resolveDtmfTargetCall()
            if (target == null) {
                false
            } else {
                activeDtmfCall = target
                runCatching {
                    target.playDtmfTone(digit)
                    true
                }.getOrDefault(false)
            }
        },
        onStopTone = {
            val target = activeDtmfCall ?: currentCall
            activeDtmfCall = null
            if (target != null) {
                runCatching { target.stopDtmfTone() }
            }
        }
    )

    private var appContext: Context? = null
    private var simRecorder: SimCallRecorder? = null
    private var serviceRef: CLrosInCallService? = null
    private var currentCall: Call? = null
    private var secondaryCall: Call? = null
    private val trackedCallsLock = Any()
    private val trackedCalls = LinkedHashSet<Call>()
    private var pendingAddCallAtMs: Long = 0L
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
    private const val PENDING_ADD_CALL_WINDOW_MS = 20_000L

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
            syncAllCalls()
        }

        override fun onDetailsChanged(call: Call, details: Call.Details) {
            syncAllCalls()
        }

        override fun onParentChanged(call: Call, parent: Call?) {
            syncAllCalls()
        }

        override fun onChildrenChanged(call: Call, children: MutableList<Call>?) {
            synchronized(trackedCallsLock) {
                children?.forEach { child ->
                    if (trackedCalls.add(child)) {
                        runCatching { child.registerCallback(this) }
                    }
                }
            }
            syncAllCalls()
        }

        override fun onConferenceableCallsChanged(call: Call, conferenceableCalls: MutableList<Call>?) {
            syncAllCalls()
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
                com.clros.sip.CallAudioRouter.applySystemNoiseSuppressionHint(ctx, enabled)
            }
        }
        _callState.update { if (it.isActive) it.copy(isNoiseCancellationEnabled = enabled) else it }
    }

    fun toggleNoiseCancellation() {
        val next = !noiseCancellationEnabled
        noiseCancellationEnabled = next
        appContext?.let { ctx ->
            SecureSessionStore(ctx).setNoiseCancellationEnabled(next)
            com.clros.sip.CallAudioRouter.applySystemNoiseSuppressionHint(ctx, next)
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
            canonicalKey = com.clros.data.BangladeshNumberUtils.canonicalKey(cleaned),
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
            if (trackedCalls.isEmpty()) {
                simDtmfQueue.clearAndStop()
                dtmfPlayer.release()
            }
        }
    }

    fun hasActiveDifferentCall(candidate: Call): Boolean {
        return synchronized(trackedCallsLock) {
            trackedCalls.any { it !== candidate && !isCallEnded(it) }
        } && _callState.value.isActive
    }

    fun isExpectingAdditionalSimCall(): Boolean {
        val ts = pendingAddCallAtMs
        if (ts <= 0L) return false
        val within = (android.os.SystemClock.elapsedRealtime() - ts) <= PENDING_ADD_CALL_WINDOW_MS
        if (!within) pendingAddCallAtMs = 0L
        return within
    }

    fun emitFeedback(message: String) {
        if (message.isNotBlank()) {
            _feedbackMessages.tryEmit(message)
        }
    }

    fun emitCallNotSentFeedback(context: Context) {
        _feedbackMessages.tryEmit(context.getString(R.string.error_call_not_sent_active_call))
    }

    fun onCallAdded(
        call: Call,
        startMinimized: Boolean = false,
        startWithFloatingOverlay: Boolean = false
    ) {
        val wasIdle = synchronized(trackedCallsLock) {
            val idle = !_callState.value.isActive && trackedCalls.none { !isCallEnded(it) }
            if (trackedCalls.add(call)) {
                runCatching { call.registerCallback(callCallback) }
            }
            runCatching { call.children }.getOrDefault(emptyList()).forEach { child ->
                if (trackedCalls.add(child)) {
                    runCatching { child.registerCallback(callCallback) }
                }
            }
            idle
        }
        if (wasIdle) {
            autoRecordTriggeredForCall = false
            incomingRingStartMillis = 0L
            simCallWasConnected = false
            simCallEndedEmittedForCall = false
            simNoteFinalizedForCall = false
            ringRecordedForCall = false
            appContext?.let { ctx ->
                noiseCancellationEnabled = SecureSessionStore(ctx).isNoiseCancellationEnabled()
                com.clros.sip.CallAudioRouter.applySystemNoiseSuppressionHint(ctx, noiseCancellationEnabled)
            }
        } else if (!isConferenceParentCall(call) && readCallState(call) != Call.STATE_RINGING) {
            pendingAddCallAtMs = 0L
        }
        syncAllCalls(
            initialMinimizedOverride = if (wasIdle) startMinimized else null,
            initialShowOverlayOverride = if (wasIdle) startWithFloatingOverlay else null
        )
        _callState.update { if (it.isActive) it.copy(isNoiseCancellationEnabled = noiseCancellationEnabled) else it }
    }

    fun onCallRemoved(call: Call) {
        runCatching { call.unregisterCallback(callCallback) }
        val remainingLive = synchronized(trackedCallsLock) {
            trackedCalls.remove(call)
            trackedCalls.any { !isCallEnded(it) }
        }
        if (!remainingLive) {
            teardownSimSessionToIdle()
        } else {
            syncAllCalls()
        }
    }

    fun clearForSipOnlyMode() {
        simDtmfQueue.clearAndStop()
        dtmfPlayer.stop()
        val snapshot = _callState.value
        finalizeSimRecordingIfNeeded(snapshot, emitToast = false)
        finalizeSimNoteIfNeeded(snapshot)
        val snapshotCalls = synchronized(trackedCallsLock) {
            trackedCalls.toList().also { trackedCalls.clear() }
        }
        snapshotCalls.forEach { call ->
            runCatching { call.unregisterCallback(callCallback) }
        }
        currentCall = null
        secondaryCall = null
        pendingAddCallAtMs = 0L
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

    private fun teardownSimSessionToIdle() {
        simDtmfQueue.clearAndStop()
        dtmfPlayer.stop()
        val snapshot = _callState.value
        recordMissedSimRingIfNeeded(snapshot)
        persistProvisionalSimCallIfNeeded(snapshot)
        finalizeSimRecordingIfNeeded(snapshot, emitToast = false)
        finalizeSimNoteIfNeeded(snapshot)
        emitSimCallEndedIfConnected(snapshot)
        val snapshotCalls = synchronized(trackedCallsLock) {
            trackedCalls.toList().also { trackedCalls.clear() }
        }
        snapshotCalls.forEach { call ->
            runCatching { call.unregisterCallback(callCallback) }
        }
        currentCall = null
        secondaryCall = null
        pendingAddCallAtMs = 0L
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
        val ctx = appContext
        val sipManager = ctx?.let { runCatching { SipManager.getInstance(it) }.getOrNull() }
        if (sipManager != null && sipManager.callState.value.isActive) {
            sipManager.holdForCrossCall()
            CrossCallCoordinator.focusLine(ActiveCallLineType.SIM)
        }
        val target = synchronized(trackedCallsLock) {
            trackedCalls.firstOrNull { readCallState(it) == Call.STATE_RINGING } ?: currentCall
        }
        runCatching { target?.answer(VideoProfile.STATE_AUDIO_ONLY) }
            .onFailure { err ->
                com.clros.security.SecureLogger.e("SimCallBridge", "Unable to answer incoming SIM call", err)
                _feedbackMessages.tryEmit("Unable to answer incoming SIM call")
            }
    }

    fun hangup() {
        val call = synchronized(trackedCallsLock) {
            currentCall ?: trackedCalls.firstOrNull { !isCallEnded(it) }
        } ?: return
        val state = readCallState(call)
        runCatching {
            if (state == Call.STATE_RINGING) {
                call.reject(false, null)
            } else {
                call.disconnect()
            }
        }.onFailure { err ->
            com.clros.security.SecureLogger.e("SimCallBridge", "Unable to end SIM call", err)
            _feedbackMessages.tryEmit("Unable to end call right now")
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
        if (nextHold) {
            val canHold = runCatching {
                call.details?.can(Call.Details.CAPABILITY_HOLD) == true ||
                    call.details?.can(Call.Details.CAPABILITY_SUPPORT_HOLD) == true
            }.getOrDefault(true)
            if (!canHold) {
                _feedbackMessages.tryEmit("This carrier line does not support holding right now")
                return
            }
        }
        runCatching {
            if (nextHold) call.hold() else call.unhold()
        }.onFailure { err ->
            com.clros.security.SecureLogger.w("SimCallBridge", "Unable to change hold state on SIM line", err)
            _feedbackMessages.tryEmit("Unable to change hold state on this SIM line")
        }
    }

    /**
     * Explicitly holds the active SIM call when switching focus to an active/incoming SIP call.
     */
    fun holdActiveCallIfConnected(): Boolean {
        val call = currentCall ?: return false
        val st = readCallState(call)
        if (st == Call.STATE_HOLDING) return true
        if (st != Call.STATE_ACTIVE) return false
        return runCatching {
            call.hold()
            true
        }.onFailure { err ->
            com.clros.security.SecureLogger.w("SimCallBridge", "Unable to hold SIM call for cross-call switch", err)
        }.getOrDefault(false)
    }

    /**
     * Explicitly unholds a held SIM call when switching focus back from SIP to SIM.
     */
    fun unholdActiveCallIfHeld(): Boolean {
        val call = currentCall ?: return false
        val st = readCallState(call)
        if (st == Call.STATE_ACTIVE) return true
        if (st != Call.STATE_HOLDING) return false
        return runCatching {
            call.unhold()
            true
        }.onFailure { err ->
            com.clros.security.SecureLogger.w("SimCallBridge", "Unable to unhold SIM call for cross-call switch", err)
        }.getOrDefault(false)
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

    private fun isCallReadyForDtmf(call: Call?): Boolean {
        if (call == null || isCallEnded(call)) return false
        return when (readCallState(call)) {
            Call.STATE_ACTIVE,
            Call.STATE_DIALING,
            Call.STATE_CONNECTING -> true
            else -> false
        }
    }

    private fun resolveDtmfTargetCall(): Call? {
        if (isCallReadyForDtmf(currentCall)) return currentCall
        trackedCalls.firstOrNull { isCallReadyForDtmf(it) }?.let { return it }
        return currentCall?.takeIf { !isCallEnded(it) }
    }

    fun sendDtmf(digit: Char) {
        val normalized = DtmfDialPolicy.normalizeDtmfDigit(digit) ?: return
        dtmfPlayer.playDigit(normalized, inVoiceCall = true)
        if (_callState.value.isActive) {
            simDtmfQueue.enqueue(normalized)
            _callState.update {
                if (it.isActive) {
                    it.copy(dtmfEntered = DtmfDialPolicy.appendEnteredDigit(it.dtmfEntered, normalized))
                } else {
                    it
                }
            }
        }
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
     * Places an additional SIM call on the same SIM line to establish or expand a SIM conference.
     * Strictly rejects mixing with an active SIP call and enforces carrier/limit guardrails.
     */
    fun placeAddCall(context: Context, number: String): Boolean {
        val hasActiveSip = runCatching {
            SipManager.getInstance(context.applicationContext).callState.value.isActive
        }.getOrDefault(false)
        val liveCalls = liveTrackedCalls()
        val topLevel = topLevelLiveCalls(liveCalls)
        if (topLevel.size >= 2) {
            _feedbackMessages.tryEmit("Merge or end one of the current calls before adding another caller")
            return false
        }
        val existingNumbers = collectLiveParticipantNumbers(liveCalls)
        val hasIncomingWaiting = liveCalls.any { readCallState(it) == Call.STATE_RINGING }
        when (val check = CallConferencePolicy.validateAddCall(
            isSimCall = true,
            hasOtherTransportActive = hasActiveSip,
            currentPhase = _callState.value.phase,
            hasIncomingWaitingCall = hasIncomingWaiting,
            existingParticipantNumbers = existingNumbers,
            targetNumber = number
        )) {
            is ConferenceActionCheck.Blocked -> {
                _feedbackMessages.tryEmit(check.reason)
                return false
            }
            ConferenceActionCheck.Allowed -> Unit
        }

        val cleaned = number.trim().replace(" ", "")
        val activeSlot = _callState.value.accountSlot
        val matchedSim = TelecomHelper.getActiveSims(context).firstOrNull { it.slotIndex == activeSlot }
        pendingAddCallAtMs = android.os.SystemClock.elapsedRealtime()
        val placed = runCatching {
            TelecomHelper.placeSimCall(context, cleaned, matchedSim)
        }.getOrDefault(false)
        if (!placed) {
            pendingAddCallAtMs = 0L
            _feedbackMessages.tryEmit("Unable to place additional SIM call")
        }
        return placed
    }

    /**
     * Merges the active and held SIM calls (or adds a new connected leg into an existing SIM
     * conference) via Android Telecom carrier conference APIs.
     */
    fun mergeCalls() {
        val liveCalls = liveTrackedCalls()
        val topLevel = topLevelLiveCalls(liveCalls)
        val (primary, secondary) = selectPrimaryAndSecondary(topLevel)
        val hasUnanswered = topLevel.any { isDialingOrRingingState(readCallState(it)) }
        val carrierSupports = primary != null && secondary != null && canMergeTelecomCalls(primary, secondary)

        when (val check = CallConferencePolicy.validateMergeCalls(
            isSimCall = true,
            totalCallLegs = topLevel.size,
            hasUnansweredSecondaryCall = hasUnanswered,
            carrierSupportsMerge = carrierSupports
        )) {
            is ConferenceActionCheck.Blocked -> {
                _feedbackMessages.tryEmit(check.reason)
                return
            }
            ConferenceActionCheck.Allowed -> Unit
        }

        val p = primary ?: return
        val s = secondary ?: return
        val merged = runCatching {
            when {
                p.conferenceableCalls.contains(s) -> {
                    p.conference(s)
                    true
                }
                s.conferenceableCalls.contains(p) -> {
                    s.conference(p)
                    true
                }
                p.details?.can(Call.Details.CAPABILITY_MERGE_CONFERENCE) == true -> {
                    p.mergeConference()
                    true
                }
                s.details?.can(Call.Details.CAPABILITY_MERGE_CONFERENCE) == true -> {
                    s.mergeConference()
                    true
                }
                else -> false
            }
        }.onFailure { err ->
            Log.w("SimCallBridge", "SIM conference merge failed", err)
        }.getOrDefault(false)

        if (merged) {
            _feedbackMessages.tryEmit("Merging calls into conference…")
        } else {
            _feedbackMessages.tryEmit("Your mobile carrier does not support conference calling on this line")
        }
    }

    /**
     * Swaps between the active SIM call/conference and the held secondary SIM call.
     */
    fun swapCalls() {
        val conf = _callState.value.conference
        when (val check = CallConferencePolicy.validateSwapCalls(
            hasSecondaryCall = conf.hasSecondaryCall,
            isSecondaryRingingOrDialing = conf.isSecondaryRingingOrDialing
        )) {
            is ConferenceActionCheck.Blocked -> {
                _feedbackMessages.tryEmit(check.reason)
                return
            }
            ConferenceActionCheck.Allowed -> Unit
        }

        val p = currentCall
        val s = secondaryCall
        if (p == null || s == null) {
            _feedbackMessages.tryEmit("No second call available to swap")
            return
        }
        val swapped = runCatching {
            when {
                p.details?.can(Call.Details.CAPABILITY_SWAP_CONFERENCE) == true -> {
                    p.swapConference()
                    true
                }
                readCallState(s) == Call.STATE_HOLDING -> {
                    s.unhold()
                    true
                }
                readCallState(p) == Call.STATE_HOLDING -> {
                    p.unhold()
                    true
                }
                else -> {
                    p.hold()
                    s.unhold()
                    true
                }
            }
        }.onFailure { err ->
            Log.w("SimCallBridge", "SIM call swap failed", err)
        }.getOrDefault(false)

        if (!swapped) {
            _feedbackMessages.tryEmit("Unable to swap calls on this SIM line")
        }
    }

    /**
     * Separates one participant from a carrier SIM conference into a private active call while
     * placing the remaining conference participants on hold.
     */
    fun separateParticipant(participantId: String) {
        val liveCalls = liveTrackedCalls()
        val child = liveCalls.firstOrNull { call ->
            callParticipantId(call) == participantId &&
                runCatching { call.parent != null }.getOrDefault(false)
        }
        val canSeparate = child != null && runCatching {
            child.details?.can(Call.Details.CAPABILITY_SEPARATE_FROM_CONFERENCE) == true
        }.getOrDefault(false)

        when (val check = CallConferencePolicy.validateSeparateParticipant(
            isSimCall = true,
            participantFound = child != null,
            canSeparate = canSeparate
        )) {
            is ConferenceActionCheck.Blocked -> {
                _feedbackMessages.tryEmit(check.reason)
                return
            }
            ConferenceActionCheck.Allowed -> Unit
        }

        runCatching {
            child?.splitFromConference()
            _feedbackMessages.tryEmit("Switching to private call…")
        }.onFailure { err ->
            Log.w("SimCallBridge", "Failed to separate SIM conference participant", err)
            _feedbackMessages.tryEmit("Unable to separate caller on this carrier")
        }
    }

    /**
     * Disconnects a single participant from a SIM conference or drops the secondary leg.
     */
    fun disconnectParticipant(participantId: String) {
        val target = liveTrackedCalls().firstOrNull { callParticipantId(it) == participantId }
        if (target == null) {
            _feedbackMessages.tryEmit("Participant is no longer connected")
            return
        }
        runCatching {
            if (readCallState(target) == Call.STATE_RINGING) {
                target.reject(false, null)
            } else {
                target.disconnect()
            }
        }.onFailure { err ->
            Log.w("SimCallBridge", "Failed to disconnect SIM participant", err)
            _feedbackMessages.tryEmit("Unable to drop participant right now")
        }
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
            com.clros.data.ActiveCallNoteStore.onSimCallEnded(ctx, snapshot)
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
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                call.details?.state ?: Call.STATE_DISCONNECTED
            } else {
                @Suppress("DEPRECATION")
                call.state
            }
        }.onFailure { err ->
            com.clros.security.SecureLogger.w("SimCallBridge", "Failed reading Telecom Call state", err)
        }.getOrDefault(Call.STATE_DISCONNECTED)
    }

    private fun isCallEnded(call: Call): Boolean {
        val st = readCallState(call)
        return st == Call.STATE_DISCONNECTED || st == Call.STATE_DISCONNECTING
    }

    private fun isDialingOrRingingState(state: Int): Boolean {
        return state == Call.STATE_RINGING ||
            state == Call.STATE_DIALING ||
            state == Call.STATE_CONNECTING ||
            state == Call.STATE_SELECT_PHONE_ACCOUNT
    }

    private fun isConferenceParentCall(call: Call): Boolean {
        val hasProp = runCatching {
            call.details?.hasProperty(Call.Details.PROPERTY_CONFERENCE) == true
        }.getOrDefault(false)
        val hasChildren = runCatching { call.children.isNotEmpty() }.getOrDefault(false)
        return hasProp || hasChildren
    }

    private fun callParticipantId(call: Call): String = "sim_${System.identityHashCode(call)}"

    private fun extractCallNumber(call: Call): String {
        return runCatching { call.details?.handle?.schemeSpecificPart?.trim().orEmpty() }.getOrDefault("")
    }

    private data class SimCallerIdentity(
        val number: String,
        val savedContactName: String,
        val headerCallerName: String,
        val photoUri: String?
    )

    private fun resolveCallerInfo(call: Call): SimCallerIdentity {
        val number = extractCallNumber(call)
        val rawCarrierHeader = com.clros.data.ExactContactLookup.sanitizeCallerHeaderName(
            rawHeaderName = runCatching { call.details?.callerDisplayName }.getOrNull(),
            remoteNumber = number
        ).orEmpty()
        val resolved = contactResolver?.invoke(number)
        val directContact = if (resolved?.first.isNullOrBlank() && number.isNotBlank()) {
            appContext?.let { ctx ->
                com.clros.data.ExactContactLookup.findContactByExactDigits(ctx, number)
            }
        } else {
            null
        }
        val savedName = resolved?.first?.trim()?.takeIf { it.isNotEmpty() }
            ?: directContact?.displayName.orEmpty()
        val photoUri = resolved?.second ?: directContact?.photoUri
        return SimCallerIdentity(
            number = number,
            savedContactName = savedName,
            headerCallerName = rawCarrierHeader,
            photoUri = photoUri
        )
    }

    private fun liveTrackedCalls(): List<Call> {
        return synchronized(trackedCallsLock) {
            // Ensure any Telecom-created child legs are registered in trackedCalls.
            trackedCalls.toList().forEach { call ->
                runCatching { call.children }.getOrDefault(emptyList()).forEach { child ->
                    if (trackedCalls.add(child)) {
                        runCatching { child.registerCallback(callCallback) }
                    }
                }
            }
            trackedCalls.filter { !isCallEnded(it) }
        }
    }

    private fun topLevelLiveCalls(liveCalls: List<Call>): List<Call> {
        return liveCalls.filter { runCatching { it.parent == null }.getOrDefault(true) }
    }

    private fun collectLiveParticipantNumbers(liveCalls: List<Call>): List<String> {
        val out = mutableListOf<String>()
        liveCalls.forEach { call ->
            if (!isConferenceParentCall(call)) {
                val num = extractCallNumber(call)
                if (num.isNotBlank()) out.add(num)
            }
        }
        return out
    }

    private fun canMergeTelecomCalls(a: Call, b: Call): Boolean {
        return runCatching {
            a.conferenceableCalls.contains(b) ||
                b.conferenceableCalls.contains(a) ||
                a.details?.can(Call.Details.CAPABILITY_MERGE_CONFERENCE) == true ||
                b.details?.can(Call.Details.CAPABILITY_MERGE_CONFERENCE) == true
        }.getOrDefault(false)
    }

    private fun selectPrimaryAndSecondary(topLevel: List<Call>): Pair<Call?, Call?> {
        if (topLevel.isEmpty()) return null to null
        val primary = topLevel.firstOrNull { readCallState(it) == Call.STATE_RINGING }
            ?: topLevel.firstOrNull { isDialingOrRingingState(readCallState(it)) }
            ?: topLevel.firstOrNull { readCallState(it) == Call.STATE_ACTIVE }
            ?: topLevel.firstOrNull { readCallState(it) == Call.STATE_HOLDING }
            ?: topLevel.first()
        val secondary = topLevel.firstOrNull { it !== primary }
        return primary to secondary
    }

    private fun buildConferenceState(
        topLevel: List<Call>,
        primary: Call,
        secondary: Call?,
        primaryPhase: CallPhase
    ): CallConferenceState {
        val conferenceParent = topLevel.firstOrNull { isConferenceParentCall(it) }
        val isConferenceActive = conferenceParent != null

        val participants = mutableListOf<ConferenceParticipant>()
        if (conferenceParent != null) {
            val confHeld = readCallState(conferenceParent) == Call.STATE_HOLDING
            val children = runCatching { conferenceParent.children }.getOrDefault(emptyList())
                .filter { !isCallEnded(it) }
            children.forEach { child ->
                val (num, name, photo) = resolveCallerInfo(child)
                val childState = readCallState(child)
                val canSep = runCatching {
                    child.details?.can(Call.Details.CAPABILITY_SEPARATE_FROM_CONFERENCE) == true
                }.getOrDefault(false)
                participants.add(
                    ConferenceParticipant(
                        id = callParticipantId(child),
                        number = num,
                        displayName = name,
                        photoUri = photo,
                        isOnHold = confHeld || childState == Call.STATE_HOLDING,
                        isRingingOrDialing = isDialingOrRingingState(childState),
                        isInConference = true,
                        canSeparate = canSep,
                        canDisconnect = true
                    )
                )
            }
            topLevel.filter { it !== conferenceParent }.forEach { other ->
                val (num, name, photo) = resolveCallerInfo(other)
                val st = readCallState(other)
                participants.add(
                    ConferenceParticipant(
                        id = callParticipantId(other),
                        number = num,
                        displayName = name,
                        photoUri = photo,
                        isOnHold = st == Call.STATE_HOLDING,
                        isRingingOrDialing = isDialingOrRingingState(st),
                        isInConference = false,
                        canSeparate = false,
                        canDisconnect = true
                    )
                )
            }
        } else if (topLevel.size >= 2) {
            topLevel.forEach { leg ->
                val (num, name, photo) = resolveCallerInfo(leg)
                val st = readCallState(leg)
                participants.add(
                    ConferenceParticipant(
                        id = callParticipantId(leg),
                        number = num,
                        displayName = name,
                        photoUri = photo,
                        isOnHold = st == Call.STATE_HOLDING,
                        isRingingOrDialing = isDialingOrRingingState(st),
                        isInConference = false,
                        canSeparate = false,
                        canDisconnect = true
                    )
                )
            }
        }

        val hasSecondary = secondary != null
        val secondaryState = secondary?.let { readCallState(it) } ?: -1
        val isSecondaryRingingOrDialing = secondary != null && isDialingOrRingingState(secondaryState)
        val (secNumber, secName) = when {
            secondary == null -> "" to ""
            isConferenceParentCall(secondary) -> {
                val childCount = runCatching { secondary.children.count { !isCallEnded(it) } }
                    .getOrDefault(0)
                    .coerceAtLeast(2)
                "$childCount callers" to "Conference call"
            }
            else -> {
                val (num, name, _) = resolveCallerInfo(secondary)
                num to name
            }
        }
        val secStatus = when (secondaryState) {
            Call.STATE_HOLDING -> "On hold"
            Call.STATE_RINGING -> "Incoming…"
            Call.STATE_DIALING, Call.STATE_CONNECTING, Call.STATE_SELECT_PHONE_ACCOUNT -> "Calling…"
            Call.STATE_ACTIVE -> "Active"
            else -> if (hasSecondary) "On hold" else ""
        }

        val anyDialingOrRinging = topLevel.any { isDialingOrRingingState(readCallState(it)) }
        val carrierSupportsMerge = secondary != null && canMergeTelecomCalls(primary, secondary)
        val canMerge = topLevel.size >= 2 && !anyDialingOrRinging && carrierSupportsMerge
        val carrierMergeUnsupported = topLevel.size >= 2 && !anyDialingOrRinging && !carrierSupportsMerge
        val canSwap = hasSecondary && !isSecondaryRingingOrDialing &&
            (primaryPhase == CallPhase.CONNECTED || primaryPhase == CallPhase.ON_HOLD)
        val totalCallers = if (conferenceParent != null) {
            val childCount = runCatching { conferenceParent.children.count { !isCallEnded(it) } }
                .getOrDefault(0)
                .coerceAtLeast(2)
            childCount + topLevel.count { it !== conferenceParent }
        } else {
            topLevel.size
        }
        val canAddCall = (primaryPhase == CallPhase.CONNECTED || primaryPhase == CallPhase.ON_HOLD) &&
            !anyDialingOrRinging &&
            topLevel.size < 2 &&
            totalCallers < CallConferencePolicy.MAX_SIM_CONFERENCE_PARTICIPANTS
        val canManageParticipants = isConferenceActive && participants.isNotEmpty()

        return CallConferenceState(
            isConferenceActive = isConferenceActive,
            participants = participants,
            secondaryCallNumber = secNumber,
            secondaryCallName = secName,
            secondaryCallStatus = secStatus,
            hasSecondaryCall = hasSecondary,
            isSecondaryRingingOrDialing = isSecondaryRingingOrDialing,
            canAddCall = canAddCall,
            canMerge = canMerge,
            canSwap = canSwap,
            canManageParticipants = canManageParticipants,
            carrierMergeUnsupported = carrierMergeUnsupported
        )
    }

    private fun syncAllCalls(
        initialMinimizedOverride: Boolean? = null,
        initialShowOverlayOverride: Boolean? = null
    ) {
        val liveCalls = liveTrackedCalls()
        val topLevel = topLevelLiveCalls(liveCalls)
        if (topLevel.isEmpty()) {
            if (_callState.value.isActive || trackedCalls.isNotEmpty()) {
                teardownSimSessionToIdle()
            }
            return
        }

        val (primary, secondary) = selectPrimaryAndSecondary(topLevel)
        val call = primary ?: return
        currentCall = call
        secondaryCall = secondary

        val telecomState = readCallState(call)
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
            teardownSimSessionToIdle()
            return
        }

        val conferenceState = buildConferenceState(
            topLevel = topLevel,
            primary = call,
            secondary = secondary,
            primaryPhase = phase
        )

        val primaryIsConference = isConferenceParentCall(call)
        val callerIdentity = if (primaryIsConference) {
            val count = conferenceState.participants.count { it.isInConference }.coerceAtLeast(2)
            val subtitle = conferenceState.summaryNames.ifBlank { "$count callers" }
            SimCallerIdentity(
                number = subtitle,
                savedContactName = "Conference call",
                headerCallerName = "",
                photoUri = null
            )
        } else {
            resolveCallerInfo(call)
        }
        val number = callerIdentity.number
        val savedContactName = callerIdentity.savedContactName
        val headerCallerName = callerIdentity.headerCallerName
        val photoUri = callerIdentity.photoUri

        val isFreshCall = !current.isActive
        val privilegedSimRec = isPrivilegedSimRecordingAvailable()
        var recordingNow = current.isRecording
        var recordingStandby = if (isFreshCall) (autoRecordEnabled && privilegedSimRec) else current.recordingStandby
        var recordingSecs = current.recordingSeconds
        var recordingSrcLabel = current.recordingSourceLabel
        var autoRecordRecorder: SimCallRecorder? = null

        val anyCallConnected = topLevel.any {
            val s = readCallState(it)
            s == Call.STATE_ACTIVE || s == Call.STATE_HOLDING
        }
        if (phase == CallPhase.CONNECTED || anyCallConnected) {
            simCallWasConnected = true
            if (phase != CallPhase.INCOMING_RINGING) {
                incomingRingStartMillis = 0L
            }
            startTimer()
            if (phase == CallPhase.CONNECTED &&
                privilegedSimRec &&
                !recordingNow &&
                !autoRecordTriggeredForCall &&
                (autoRecordEnabled || recordingStandby)
            ) {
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
            (!isFreshCall && current.isIncoming && !primaryIsConference && topLevel.size == 1) ||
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
                        hint.canonicalKey == com.clros.data.BangladeshNumberUtils.canonicalKey(number))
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
            com.clros.sip.CallSessionIdGenerator.next()
        } else {
            current.callSessionId
        }
        val resolvedStartMillis = if (isFreshCall || current.callStartedAtMillis <= 0L) {
            runCatching { call.details?.creationTimeMillis }.getOrNull()?.takeIf { it > 0L }
                ?: System.currentTimeMillis()
        } else {
            current.callStartedAtMillis
        }

        val appCtx = appContext
        val hasSavedSimContact = !primaryIsConference && savedContactName.isNotBlank()
        val cachedSimCallerId = if (!primaryIsConference && number.isNotBlank() && appCtx != null) {
            runCatching { com.clros.callerid.CallerIdRepository.getInstance(appCtx).findCachedSync(number) }.getOrNull()
        } else {
            null
        }
        val locallyMarkedSimSpam = if (!primaryIsConference && number.isNotBlank() && appCtx != null) {
            runCatching { SecureSessionStore(appCtx).isNumberMarkedSpam(number) }.getOrDefault(false)
        } else {
            false
        }
        val effectiveSimCallerIdName = cachedSimCallerId?.callerName.orEmpty().ifBlank { headerCallerName }
        val effectiveSimDisplayName = if (hasSavedSimContact) {
            savedContactName
        } else {
            effectiveSimCallerIdName
        }
        val isFromCallerId = !hasSavedSimContact && effectiveSimCallerIdName.isNotBlank()
        val effectiveSimSpam = if (hasSavedSimContact) {
            locallyMarkedSimSpam
        } else {
            locallyMarkedSimSpam || (cachedSimCallerId?.isSpam == true)
        }

        _callState.value = current.copy(
            phase = phase,
            callSessionId = resolvedSessionId,
            callStartedAtMillis = resolvedStartMillis,
            remoteNumber = number,
            displayName = effectiveSimDisplayName,
            photoUri = photoUri,
            isCallerIdName = isFromCallerId,
            callerIdName = effectiveSimCallerIdName,
            callerIdAddress = cachedSimCallerId?.address.orEmpty(),
            isSuspectedSpam = effectiveSimSpam,
            spamType = if (hasSavedSimContact) "" else cachedSimCallerId?.spamType.orEmpty(),
            spamScore = if (hasSavedSimContact) 0 else (cachedSimCallerId?.spamScore ?: 0),
            accountSlot = resolvedSlot,
            accountLabel = accountHandleLabel,
            isIncoming = isIncomingDirection,
            isSimCall = true,
            isWifiCalling = isWifiCalling,
            isOnHold = phase == CallPhase.ON_HOLD,
            isRecording = recordingNow,
            recordingStandby = recordingStandby,
            recordingSeconds = recordingSecs,
            recordingSourceLabel = recordingSrcLabel,
            isMinimized = minimized,
            showFloatingOverlay = showOverlay,
            isKeypadVisible = if (isFreshCall) false else current.isKeypadVisible,
            dtmfEntered = if (isFreshCall) "" else current.dtmfEntered,
            statusDetail = when (phase) {
                CallPhase.INCOMING_RINGING -> "Incoming SIM call"
                CallPhase.OUTGOING_CALLING -> "Calling via $accountHandleLabel…"
                CallPhase.ON_HOLD -> if (primaryIsConference) "Conference on Hold" else "On Hold"
                CallPhase.CONNECTED -> when {
                    primaryIsConference -> "$accountHandleLabel • Conference"
                    isWifiCalling -> "$accountHandleLabel • VoWiFi"
                    else -> "$accountHandleLabel • Cellular"
                }
                CallPhase.IDLE -> ""
            },
            networkQuality = CallNetworkQuality(
                tier = simQualityTier,
                bars = simQualityTier.defaultBars,
                codecLabel = if (isWifiCalling) "Wi-Fi Calling" else "Cellular Voice",
                networkTransport = if (isWifiCalling) "VoWiFi" else "Cellular",
                isWifiCalling = isWifiCalling
            ),
            conference = conferenceState
        )

        val needsSimCallerIdLookup = cachedSimCallerId == null || !cachedSimCallerId.isFresh()
        if (!primaryIsConference && needsSimCallerIdLookup && number.isNotBlank() && appCtx != null) {
            scope.launch(Dispatchers.IO) {
                val repo = com.clros.callerid.CallerIdRepository.getInstance(appCtx)
                val lookedUp = repo.lookupForCall(number) ?: return@launch
                _callState.update { cur ->
                    if (cur.isActive && cur.isSimCall && cur.remoteNumber == number) {
                        val isUnsavedDisplay = cur.displayName.isBlank() || cur.isCallerIdName
                        if (isUnsavedDisplay) {
                            cur.copy(
                                displayName = lookedUp.callerName,
                                isCallerIdName = true,
                                callerIdName = lookedUp.callerName,
                                callerIdAddress = lookedUp.address,
                                isSuspectedSpam = cur.isSuspectedSpam || lookedUp.isSpam,
                                spamType = lookedUp.spamType,
                                spamScore = lookedUp.spamScore
                            )
                        } else {
                            cur.copy(
                                callerIdName = lookedUp.callerName,
                                callerIdAddress = lookedUp.address
                            )
                        }
                    } else {
                        cur
                    }
                }
            }
        }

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

    private fun persistProvisionalSimCallIfNeeded(snapshot: CallUiState) {
        if (!snapshot.isActive) return
        val number = snapshot.remoteNumber.trim()
        if (number.isEmpty()) return
        val ctx = appContext ?: return
        val wasConnected = simCallWasConnected
        val direction = when {
            snapshot.isIncoming && wasConnected -> CallDirection.INCOMING
            snapshot.isIncoming -> CallDirection.MISSED
            else -> CallDirection.OUTGOING
        }
        val durationSec = if (wasConnected) snapshot.durationSeconds.coerceAtLeast(0) else 0
        val ringStart = incomingRingStartMillis
        val now = System.currentTimeMillis()
        val ringSec = if (direction == CallDirection.MISSED && ringStart > 0L) {
            ((now - ringStart) / 1000L).toInt().coerceAtLeast(1)
        } else {
            0
        }
        val timestampMillis = when {
            direction == CallDirection.MISSED && ringStart > 0L -> ringStart
            snapshot.callStartedAtMillis > 0L -> snapshot.callStartedAtMillis
            else -> now
        }
        val statusLabel = BangladeshNumberUtils.formatCallStatusLabel(
            direction = direction,
            durationSeconds = durationSec,
            ringDurationSeconds = ringSec,
            wasConnected = wasConnected
        )
        val displayName = snapshot.displayName.takeIf { it.isNotBlank() }
        val accountSlot = snapshot.accountSlot.coerceIn(1, 5)
        scope.launch {
            runCatching {
                DialerRepository.getInstance(ctx).recordProvisionalSimCall(
                    number = number,
                    displayName = displayName,
                    direction = direction,
                    durationSeconds = durationSec,
                    statusLabel = statusLabel,
                    timestampMillis = timestampMillis,
                    accountSlot = accountSlot
                )
            }
        }
    }

    private fun stopTimer() {
        timerJob?.cancel()
        timerJob = null
    }
}
