package com.clros.sip

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Shared DTMF validation, codec-signaling protection, and serialized dispatch queue
 * ensuring reliable IVR recognition on both cellular (Telecom) and SIP calls.
 */
object DtmfDialPolicy {

    /** ITU-T Q.24 / TIA-464 compliant tone duration for cellular Telecom DTMF. */
    const val SIM_TONE_DURATION_MS: Long = 200L

    /** Minimum silent gap between consecutive cellular DTMF digits so IVRs never merge tones. */
    const val SIM_INTER_DIGIT_PAUSE_MS: Long = 70L

    /** Audible local DTMF playback duration in Linphone active call audio. */
    const val SIP_LOCAL_TONE_DURATION_MS: Int = 180

    /** Pacing interval between consecutive SIP RFC 2833 / SIP INFO digits to prevent packet drop. */
    const val SIP_INTER_DIGIT_SPACING_MS: Long = 190L

    /** Local dialpad keypad tone feedback length. */
    const val LOCAL_FEEDBACK_TONE_MS: Int = 150

    /** Maximum number of recently entered DTMF digits retained in the in-call display strip. */
    const val MAX_ENTERED_DIGITS: Int = 24

    /**
     * Normalizes a candidate DTMF key into an uppercase valid DTMF symbol (`0-9`, `*`, `#`, `A-D`),
     * or returns null if the character is not a valid DTMF signal.
     */
    fun normalizeDtmfDigit(digit: Char): Char? = when (digit) {
        in '0'..'9', '*', '#' -> digit
        'A', 'B', 'C', 'D' -> digit
        'a', 'b', 'c', 'd' -> digit.uppercaseChar()
        else -> null
    }

    /**
     * Returns true if the Linphone audio payload MIME type is RFC 2833/4733 `telephone-event`,
     * which must always remain enabled for SIP DTMF signaling and never be hidden/disabled
     * as a user-selectable voice codec.
     */
    fun isTelephoneEventMime(mimeType: String?): Boolean {
        return mimeType?.trim()?.equals("telephone-event", ignoreCase = true) == true
    }

    fun appendEnteredDigit(existing: String, digit: Char): String {
        val normalized = normalizeDtmfDigit(digit) ?: return existing
        return (existing + normalized).takeLast(MAX_ENTERED_DIGITS)
    }
}

/**
 * Serialized FIFO DTMF queue that transmits rapid digit taps strictly one at a time
 * with clean on-time and inter-digit pause, preventing overlapping tones or premature
 * stop timers from cutting off subsequent digits.
 */
class SerializedDtmfQueue(
    private val scope: CoroutineScope,
    private val toneDurationMs: Long,
    private val interDigitPauseMs: Long,
    private val onStartTone: (Char) -> Boolean,
    private val onStopTone: () -> Unit = {}
) {
    private val lock = Any()
    private val pendingDigits = ArrayDeque<Char>()
    private var drainJob: Job? = null
    private var toneCurrentlyPlaying = false

    fun enqueue(digit: Char): Boolean {
        val normalized = DtmfDialPolicy.normalizeDtmfDigit(digit) ?: return false
        synchronized(lock) {
            pendingDigits.addLast(normalized)
            if (drainJob?.isActive != true) {
                drainJob = scope.launch { drainLoop() }
            }
        }
        return true
    }

    fun clearAndStop() {
        val shouldStop: Boolean
        val jobToCancel: Job?
        synchronized(lock) {
            pendingDigits.clear()
            jobToCancel = drainJob
            drainJob = null
            shouldStop = toneCurrentlyPlaying
            toneCurrentlyPlaying = false
        }
        jobToCancel?.cancel()
        if (shouldStop) {
            runCatching { onStopTone() }
        }
    }

    private suspend fun drainLoop() {
        while (true) {
            val nextDigit = synchronized(lock) {
                if (pendingDigits.isEmpty()) {
                    drainJob = null
                    return
                }
                pendingDigits.removeFirst()
            }

            try {
                // Ensure any lingering prior tone is stopped before starting the next digit
                val wasPlaying = synchronized(lock) {
                    val active = toneCurrentlyPlaying
                    toneCurrentlyPlaying = false
                    active
                }
                if (wasPlaying) {
                    runCatching { onStopTone() }
                }

                val started = runCatching { onStartTone(nextDigit) }.getOrDefault(false)
                if (!started) continue

                synchronized(lock) { toneCurrentlyPlaying = true }
                if (toneDurationMs > 0L) {
                    delay(toneDurationMs)
                }
            } finally {
                val stillPlaying = synchronized(lock) {
                    val active = toneCurrentlyPlaying
                    toneCurrentlyPlaying = false
                    active
                }
                if (stillPlaying) {
                    runCatching { onStopTone() }
                }
            }

            if (interDigitPauseMs > 0L) {
                delay(interDigitPauseMs)
            }
        }
    }
}
