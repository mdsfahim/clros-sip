package com.clros.telecom

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.clros.security.SecureLogger
import com.clros.sip.CallPhase
import com.clros.sip.CallUiState
import com.clros.sip.SipManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ActiveCallLineType {
    SIM,
    SIP
}

data class CrossCallUiState(
    val focusedLine: ActiveCallLineType = ActiveCallLineType.SIM,
    val primaryCall: CallUiState = CallUiState(),
    val secondaryCall: CallUiState? = null
) {
    val hasAnyActiveCall: Boolean
        get() = primaryCall.isActive

    val hasBothLinesActive: Boolean
        get() = primaryCall.isActive && secondaryCall?.isActive == true

    val isSecondaryIncomingRinging: Boolean
        get() = secondaryCall?.phase == CallPhase.INCOMING_RINGING
}

/**
 * Coordinates overlapping cellular SIM and VoIP SIP calls so users can switch between them
 * safely without audio mode collisions, overlapping floating overlays, or screen hijacking.
 */
object CrossCallCoordinator {

    private const val TAG = "CrossCallCoordinator"

    private val mainHandler = Handler(Looper.getMainLooper())

    private val _preferredFocusedLine = MutableStateFlow(ActiveCallLineType.SIM)
    val preferredFocusedLine: StateFlow<ActiveCallLineType> = _preferredFocusedLine.asStateFlow()

    /**
     * Resolves which call should be shown as primary and whether a secondary cross-network call
     * should be surfaced in the top switcher / incoming banner.
     */
    fun resolveState(
        simCall: CallUiState,
        sipCall: CallUiState,
        preferredLine: ActiveCallLineType = _preferredFocusedLine.value
    ): CrossCallUiState {
        val simActive = simCall.isActive
        val sipActive = sipCall.isActive

        return when {
            !simActive && !sipActive -> CrossCallUiState(
                focusedLine = ActiveCallLineType.SIM,
                primaryCall = CallUiState(),
                secondaryCall = null
            )

            simActive && !sipActive -> CrossCallUiState(
                focusedLine = ActiveCallLineType.SIM,
                primaryCall = simCall,
                secondaryCall = null
            )

            !simActive && sipActive -> CrossCallUiState(
                focusedLine = ActiveCallLineType.SIP,
                primaryCall = sipCall,
                secondaryCall = null
            )

            else -> {
                // Both SIM and SIP are active simultaneously.
                // Respect user's focused line unless the focused line is held while the other is
                // actively streaming and neither is ringing.
                val resolvedFocus = when {
                    preferredLine == ActiveCallLineType.SIM &&
                        simCall.phase == CallPhase.ON_HOLD &&
                        sipCall.phase == CallPhase.CONNECTED -> ActiveCallLineType.SIP

                    preferredLine == ActiveCallLineType.SIP &&
                        sipCall.phase == CallPhase.ON_HOLD &&
                        simCall.phase == CallPhase.CONNECTED -> ActiveCallLineType.SIM

                    else -> preferredLine
                }

                if (resolvedFocus == ActiveCallLineType.SIM) {
                    CrossCallUiState(
                        focusedLine = ActiveCallLineType.SIM,
                        primaryCall = simCall,
                        secondaryCall = sipCall
                    )
                } else {
                    CrossCallUiState(
                        focusedLine = ActiveCallLineType.SIP,
                        primaryCall = sipCall,
                        secondaryCall = simCall
                    )
                }
            }
        }
    }

    /**
     * Prevents both SIM and SIP services from attaching competing floating overlay windows at once.
     */
    fun shouldSimShowOverlay(
        simActive: Boolean,
        sipActive: Boolean,
        preferredLine: ActiveCallLineType = _preferredFocusedLine.value
    ): Boolean {
        if (!simActive) return false
        if (!sipActive) return true
        return preferredLine == ActiveCallLineType.SIM
    }

    fun shouldSipShowOverlay(
        simActive: Boolean,
        sipActive: Boolean,
        preferredLine: ActiveCallLineType = _preferredFocusedLine.value
    ): Boolean {
        if (!sipActive) return false
        if (!simActive) return true
        return preferredLine == ActiveCallLineType.SIP
    }

    /**
     * Called when a call starts or arrives on [line]. If the opposite line is NOT active, focus
     * switches immediately to [line]. If the opposite line IS already active, focus stays on the
     * existing active line so the incoming cross-call appears safely in the switcher banner.
     */
    fun onLineBecameActive(line: ActiveCallLineType, otherLineActive: Boolean) {
        if (!otherLineActive) {
            _preferredFocusedLine.value = line
        }
    }

    fun focusLine(line: ActiveCallLineType) {
        _preferredFocusedLine.value = line
    }

    /**
     * Safely holds the currently focused call, releases/transitions audio, and answers the
     * incoming call on [targetLine].
     */
    fun answerCrossCallAndHoldCurrent(
        context: Context,
        sipManager: SipManager,
        targetLine: ActiveCallLineType
    ) {
        runOnMain {
            runCatching {
                when (targetLine) {
                    ActiveCallLineType.SIP -> {
                        // Currently on SIM -> hold SIM first, then focus and answer SIP
                        if (SimCallBridge.callState.value.isActive) {
                            SimCallBridge.holdActiveCallIfConnected()
                        }
                        _preferredFocusedLine.value = ActiveCallLineType.SIP
                        sipManager.answerCall()
                    }

                    ActiveCallLineType.SIM -> {
                        // Currently on SIP -> hold SIP & release VoIP audio mode first, then answer SIM
                        if (sipManager.callState.value.isActive) {
                            sipManager.holdForCrossCall()
                        }
                        _preferredFocusedLine.value = ActiveCallLineType.SIM
                        SimCallBridge.answer()
                    }
                }
            }.onFailure { err ->
                SecureLogger.e(TAG, "Failed answering cross-network call on $targetLine", err)
            }
        }
    }

    /**
     * Declines or hangs up the secondary cross-network call without disturbing the focused call.
     */
    fun declineOrEndSecondaryCall(
        sipManager: SipManager,
        secondaryLine: ActiveCallLineType
    ) {
        runOnMain {
            runCatching {
                when (secondaryLine) {
                    ActiveCallLineType.SIM -> SimCallBridge.hangup()
                    ActiveCallLineType.SIP -> sipManager.hangup()
                }
            }.onFailure { err ->
                SecureLogger.e(TAG, "Failed ending secondary call on $secondaryLine", err)
            }
        }
    }

    /**
     * Safely switches between an active SIM call and an active/held SIP call with strict
     * hold -> audio handoff -> resume sequencing.
     */
    fun switchBetweenLines(
        context: Context,
        sipManager: SipManager
    ) {
        runOnMain {
            val simCall = SimCallBridge.callState.value
            val sipCall = sipManager.callState.value
            if (!simCall.isActive || !sipCall.isActive) return@runOnMain

            val resolved = resolveState(simCall, sipCall, _preferredFocusedLine.value)
            runCatching {
                if (resolved.focusedLine == ActiveCallLineType.SIM) {
                    // SIM -> SIP
                    SimCallBridge.holdActiveCallIfConnected()
                    _preferredFocusedLine.value = ActiveCallLineType.SIP
                    if (sipCall.phase == CallPhase.INCOMING_RINGING) {
                        sipManager.answerCall()
                    } else {
                        sipManager.resumeFromCrossCall()
                    }
                } else {
                    // SIP -> SIM
                    sipManager.holdForCrossCall()
                    _preferredFocusedLine.value = ActiveCallLineType.SIM
                    if (simCall.phase == CallPhase.INCOMING_RINGING) {
                        SimCallBridge.answer()
                    } else {
                        SimCallBridge.unholdActiveCallIfHeld()
                    }
                }
            }.onFailure { err ->
                SecureLogger.e(TAG, "Failed switching between SIM and SIP calls", err)
            }
        }
    }

    internal fun resetForTest() {
        _preferredFocusedLine.value = ActiveCallLineType.SIM
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }
}
