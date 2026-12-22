package com.clros.ui.theme

import com.clros.sip.CallPhase

/**
 * User-selectable subtle pulsing motion style applied to the in-app Return-to-Call bar,
 * all 8 floating call overlays, and [com.clros.ui.screens.ActiveCallScreen].
 *
 * [ADAPTIVE] (the default) maps each call scene to a distinct, calm motion cue so users can
 * immediately tell incoming ringing, outgoing dialing, connected, and on-hold calls apart.
 */
enum class CallPulseMotionStyle(
    val label: String,
    val shortSummary: String
) {
    ADAPTIVE(
        label = "Adaptive",
        shortSummary = "Different motion per call state"
    ),
    BREATH(
        label = "Breath",
        shortSummary = "Gentle fade and soft glow everywhere"
    ),
    RIPPLE(
        label = "Ripple",
        shortSummary = "Expanding halo ring around active badge"
    ),
    BEACON(
        label = "Beacon",
        shortSummary = "Crisp status-dot cadence pulse"
    ),
    OFF(
        label = "Off",
        shortSummary = "Static indicators with no pulse"
    );

    /**
     * Resolves the concrete scene motion effect to render for a given [phase].
     * When [reducedMotion] is true, always returns [ResolvedCallPulseEffect.NONE].
     */
    fun resolveEffect(
        phase: CallPhase,
        reducedMotion: Boolean = false
    ): ResolvedCallPulseEffect {
        if (reducedMotion || phase == CallPhase.IDLE) return ResolvedCallPulseEffect.NONE
        return when (this) {
            OFF -> ResolvedCallPulseEffect.NONE
            BREATH -> ResolvedCallPulseEffect.BREATH
            RIPPLE -> ResolvedCallPulseEffect.RIPPLE
            BEACON -> ResolvedCallPulseEffect.BEACON
            ADAPTIVE -> when (phase) {
                CallPhase.INCOMING_RINGING -> ResolvedCallPulseEffect.RIPPLE
                CallPhase.OUTGOING_CALLING -> ResolvedCallPulseEffect.BEACON
                CallPhase.CONNECTED -> ResolvedCallPulseEffect.BREATH
                CallPhase.ON_HOLD -> ResolvedCallPulseEffect.HOLD_FADE
                CallPhase.IDLE -> ResolvedCallPulseEffect.NONE
            }
        }
    }

    companion object {
        fun fromNameOrDefault(raw: String?): CallPulseMotionStyle {
            if (raw.isNullOrBlank()) return ADAPTIVE
            return entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: ADAPTIVE
        }
    }
}

/**
 * Concrete motion pattern executed for a single call phase.
 */
enum class ResolvedCallPulseEffect(
    val cycleDurationMs: Int
) {
    NONE(cycleDurationMs = 0),
    RIPPLE(cycleDurationMs = 1150),
    BEACON(cycleDurationMs = 820),
    BREATH(cycleDurationMs = 1700),
    HOLD_FADE(cycleDurationMs = 2000)
}
