package com.example.ui

/**
 * One-time, non-intrusive floating suggestions shown on the main dialer screen.
 * Each suggestion can appear at most once across the lifetime of the app install.
 */
enum class FeatureSuggestion {
    /** Shown once after 3 successful recordings if Auto Call Recording is still off. */
    AUTO_CALL_RECORDING,
    /** Shown once after 3 completed calls if Floating Call Overlay is still off. */
    FLOATING_CALL_OVERLAY
}

/**
 * Immutable input snapshot evaluated by [FeatureSuggestionEngine] to select at most one eligible
 * suggestion at a time.
 */
data class FeatureSuggestionSnapshot(
    val successfulRecordingCount: Int,
    val autoRecordEnabled: Boolean,
    val hasShownAutoRecordSuggestion: Boolean,
    val completedCallCount: Int,
    val floatingOverlayEnabled: Boolean,
    val hasShownFloatingOverlaySuggestion: Boolean
)

/**
 * Pure decision engine for CLros Phone's one-time floating feature suggestions.
 *
 * Priority order (at most one banner visible at a time):
 * 1. [FeatureSuggestion.AUTO_CALL_RECORDING] — after [AUTO_RECORD_THRESHOLD] (3) successful
 *    recordings when Auto-Record is still off and this tip has never been shown.
 * 2. [FeatureSuggestion.FLOATING_CALL_OVERLAY] — after [FLOATING_OVERLAY_THRESHOLD] (3) completed
 *    calls when Floating Call Overlay is still off and this tip has never been shown.
 */
object FeatureSuggestionEngine {
    const val AUTO_RECORD_THRESHOLD = 3
    const val FLOATING_OVERLAY_THRESHOLD = 3

    fun nextSuggestion(snapshot: FeatureSuggestionSnapshot): FeatureSuggestion? {
        if (
            !snapshot.autoRecordEnabled &&
            !snapshot.hasShownAutoRecordSuggestion &&
            snapshot.successfulRecordingCount >= AUTO_RECORD_THRESHOLD
        ) {
            return FeatureSuggestion.AUTO_CALL_RECORDING
        }

        if (
            !snapshot.floatingOverlayEnabled &&
            !snapshot.hasShownFloatingOverlaySuggestion &&
            snapshot.completedCallCount >= FLOATING_OVERLAY_THRESHOLD
        ) {
            return FeatureSuggestion.FLOATING_CALL_OVERLAY
        }

        return null
    }
}
