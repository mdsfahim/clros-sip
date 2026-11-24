package com.example.telecom

import android.content.Intent
import android.os.Build
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import android.telecom.VideoProfile
import com.example.MainActivity
import com.example.sip.CallNetworkQuality
import com.example.sip.CallPhase
import com.example.sip.CallUiState
import com.example.sip.DtmfTonePlayer
import com.example.sip.NetworkQualityTier
import com.example.sip.SipForegroundService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Native Android [InCallService] required for CLros Sip to register and operate as the system
 * Default Phone Dialer (`RoleManager.ROLE_DIALER`). Bridges live SIM cellular calls into
 * [SimCallBridge] so CLros Sip renders them in the same Incoming and Active Call UI.
 */
class CLrosInCallService : InCallService() {

    override fun onCreate() {
        super.onCreate()
        SimCallBridge.attachService(this)
    }

    override fun onDestroy() {
        SimCallBridge.detachService(this)
        super.onDestroy()
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        if (!TelecomHelper.isSimCallingEnabled(applicationContext)) return
        SimCallBridge.onCallAdded(call)
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(SipForegroundService.EXTRA_OPEN_CALL_UI, true)
        }
        runCatching { startActivity(launchIntent) }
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
}

object SimCallBridge {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val dtmfPlayer = DtmfTonePlayer()

    private var serviceRef: CLrosInCallService? = null
    private var currentCall: Call? = null
    private var timerJob: Job? = null
    private var contactResolver: ((String) -> Pair<String?, String?>)? = null

    private val _callState = MutableStateFlow(CallUiState())
    val callState: StateFlow<CallUiState> = _callState.asStateFlow()

    private val callCallback = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) {
            syncFromCall(call, state)
        }

        override fun onDetailsChanged(call: Call, details: Call.Details) {
            syncFromCall(call, readCallState(call))
        }
    }

    fun setContactResolver(resolver: (String) -> Pair<String?, String?>) {
        contactResolver = resolver
    }

    fun attachService(service: CLrosInCallService) {
        serviceRef = service
    }

    fun detachService(service: CLrosInCallService) {
        if (serviceRef === service) {
            serviceRef = null
        }
    }

    fun onCallAdded(call: Call) {
        currentCall?.unregisterCallback(callCallback)
        currentCall = call
        call.registerCallback(callCallback)
        syncFromCall(call, readCallState(call))
    }

    fun onCallRemoved(call: Call) {
        if (currentCall === call) {
            call.unregisterCallback(callCallback)
            currentCall = null
            stopTimer()
            _callState.value = CallUiState()
        }
    }

    fun clearForSipOnlyMode() {
        currentCall?.unregisterCallback(callCallback)
        currentCall = null
        stopTimer()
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
        _callState.update { if (it.isActive) it.copy(isMinimized = minimized) else it }
    }

    private fun readCallState(call: Call): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            call.details.state
        } else {
            @Suppress("DEPRECATION")
            call.state
        }
    }

    private fun syncFromCall(call: Call, telecomState: Int) {
        val number = call.details?.handle?.schemeSpecificPart?.trim().orEmpty()
        val resolved = contactResolver?.invoke(number)
        val displayName = call.details?.callerDisplayName?.takeIf { it.isNotBlank() }
            ?: resolved?.first
            ?: ""
        val photoUri = resolved?.second

        val phase = when (telecomState) {
            Call.STATE_RINGING -> CallPhase.INCOMING_RINGING
            Call.STATE_DIALING, Call.STATE_CONNECTING, Call.STATE_SELECT_PHONE_ACCOUNT -> CallPhase.OUTGOING_CALLING
            Call.STATE_ACTIVE -> CallPhase.CONNECTED
            Call.STATE_HOLDING -> CallPhase.ON_HOLD
            Call.STATE_DISCONNECTED, Call.STATE_DISCONNECTING -> CallPhase.IDLE
            else -> _callState.value.phase
        }

        if (phase == CallPhase.IDLE) {
            stopTimer()
            _callState.value = CallUiState()
            return
        }

        if (phase == CallPhase.CONNECTED) {
            startTimer()
        } else if (phase == CallPhase.INCOMING_RINGING || phase == CallPhase.OUTGOING_CALLING) {
            stopTimer()
        }

        val current = _callState.value
        val accountHandleLabel = runCatching {
            val svc = serviceRef ?: return@runCatching "SIM"
            val tm = svc.getSystemService(android.telecom.TelecomManager::class.java)
            call.details?.accountHandle?.let { tm?.getPhoneAccount(it)?.label?.toString() }
        }.getOrNull().orEmpty().ifBlank { "SIM" }

        val simQualityTier = when (phase) {
            CallPhase.CONNECTED, CallPhase.ON_HOLD -> NetworkQualityTier.EXCELLENT
            else -> NetworkQualityTier.MEASURING
        }

        _callState.value = current.copy(
            phase = phase,
            remoteNumber = number,
            displayName = displayName,
            photoUri = photoUri,
            accountSlot = 1,
            accountLabel = accountHandleLabel,
            isIncoming = phase == CallPhase.INCOMING_RINGING || current.isIncoming,
            isSimCall = true,
            isOnHold = phase == CallPhase.ON_HOLD,
            isMinimized = if (phase == CallPhase.INCOMING_RINGING && !current.isActive) false else current.isMinimized,
            statusDetail = when (phase) {
                CallPhase.INCOMING_RINGING -> "Incoming SIM call"
                CallPhase.OUTGOING_CALLING -> "Calling via $accountHandleLabel…"
                CallPhase.ON_HOLD -> "On Hold"
                CallPhase.CONNECTED -> "$accountHandleLabel • Cellular"
                CallPhase.IDLE -> ""
            },
            networkQuality = CallNetworkQuality(
                tier = simQualityTier,
                bars = simQualityTier.defaultBars,
                codecLabel = "Cellular Voice",
                networkTransport = "Cellular"
            )
        )
    }

    private fun startTimer() {
        if (timerJob?.isActive == true) return
        timerJob = scope.launch {
            while (isActive) {
                delay(1000L)
                _callState.update { s ->
                    if (s.phase == CallPhase.CONNECTED && !s.isOnHold) {
                        s.copy(durationSeconds = s.durationSeconds + 1)
                    } else s
                }
            }
        }
    }

    private fun stopTimer() {
        timerJob?.cancel()
        timerJob = null
    }
}
