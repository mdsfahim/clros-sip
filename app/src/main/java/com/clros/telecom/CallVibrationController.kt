package com.clros.telecom

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import com.clros.sip.CallPhase

/**
 * Samsung-inspired vibration patterns for incoming calls.
 * Timing arrays alternate [initialDelay, vibrate, pause, vibrate, ...].
 * Amplitude arrays match timing length (0 during delays/pauses, 1..255 during vibration).
 */
enum class IncomingVibrationStyle(
    val timings: LongArray,
    val amplitudes: IntArray
) {
    BASIC(
        timings = longArrayOf(0L, 650L, 850L),
        amplitudes = intArrayOf(0, 220, 0)
    ),
    HEARTBEAT(
        timings = longArrayOf(0L, 180L, 100L, 260L, 900L),
        amplitudes = intArrayOf(0, 170, 0, 255, 0)
    ),
    PULSE(
        timings = longArrayOf(0L, 140L, 120L, 140L, 120L, 140L, 800L),
        amplitudes = intArrayOf(0, 230, 0, 230, 0, 230, 0)
    ),
    TICKTOCK(
        timings = longArrayOf(0L, 120L, 220L, 420L, 620L),
        amplitudes = intArrayOf(0, 180, 0, 240, 0)
    ),
    ZIGZAG(
        timings = longArrayOf(0L, 100L, 80L, 220L, 80L, 380L, 850L),
        amplitudes = intArrayOf(0, 140, 0, 195, 0, 255, 0)
    ),
    WALTZ(
        timings = longArrayOf(0L, 150L, 150L, 150L, 150L, 420L, 850L),
        amplitudes = intArrayOf(0, 160, 0, 160, 0, 245, 0)
    );

    companion object {
        fun fromNameOrDefault(raw: String?): IncomingVibrationStyle {
            if (raw.isNullOrBlank()) return BASIC
            return entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) }
                ?: BASIC
        }
    }
}

/**
 * Single-shot haptic feedback styles played when a call is answered/connected or ended.
 */
enum class CallEventVibrationStyle(
    val timings: LongArray,
    val amplitudes: IntArray
) {
    GENTLE(
        timings = longArrayOf(0L, 40L),
        amplitudes = intArrayOf(0, 120)
    ),
    SHORT(
        timings = longArrayOf(0L, 75L),
        amplitudes = intArrayOf(0, 200)
    ),
    DOUBLE(
        timings = longArrayOf(0L, 45L, 60L, 45L),
        amplitudes = intArrayOf(0, 185, 0, 210)
    ),
    STRONG(
        timings = longArrayOf(0L, 140L),
        amplitudes = intArrayOf(0, 255)
    );

    companion object {
        fun fromNameOrDefault(raw: String?): CallEventVibrationStyle {
            if (raw.isNullOrBlank()) return GENTLE
            return entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) }
                ?: GENTLE
        }
    }
}

enum class CallEventVibrationType {
    ANSWERED,
    ENDED
}

/**
 * Pure JVM policy helper ensuring vibration respects system ringer settings and fires only on
 * meaningful call-phase transitions.
 */
object CallVibrationPolicy {
    fun shouldVibrateIncoming(
        enabled: Boolean,
        ringerMode: Int,
        vibrateWhenRingingEnabled: Boolean
    ): Boolean {
        if (!enabled) return false
        return when (ringerMode) {
            AudioManager.RINGER_MODE_SILENT -> false
            AudioManager.RINGER_MODE_VIBRATE -> true
            else -> vibrateWhenRingingEnabled
        }
    }

    fun shouldVibrateCallEvent(
        enabled: Boolean,
        ringerMode: Int
    ): Boolean {
        if (!enabled) return false
        return ringerMode != AudioManager.RINGER_MODE_SILENT
    }

    fun resolveCallEventTransition(
        previousPhase: CallPhase,
        nextPhase: CallPhase
    ): CallEventVibrationType? {
        if (previousPhase == nextPhase) return null
        return when {
            nextPhase == CallPhase.CONNECTED &&
                (previousPhase == CallPhase.INCOMING_RINGING || previousPhase == CallPhase.OUTGOING_CALLING) ->
                CallEventVibrationType.ANSWERED

            nextPhase == CallPhase.IDLE &&
                (previousPhase == CallPhase.CONNECTED ||
                    previousPhase == CallPhase.OUTGOING_CALLING ||
                    previousPhase == CallPhase.ON_HOLD) ->
                CallEventVibrationType.ENDED

            else -> null
        }
    }
}

/**
 * Shared vibrator dispatcher for SIP incoming ringing, SIM & SIP call answered/ended haptics,
 * and live settings previews.
 */
object CallVibrationController {

    private fun getVibrator(context: Context): Vibrator? {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        }.getOrNull()
    }

    fun readRingerMode(context: Context): Int {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        return runCatching { am?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL }
            .getOrDefault(AudioManager.RINGER_MODE_NORMAL)
    }

    fun isSystemVibrateWhenRingingEnabled(context: Context): Boolean {
        @Suppress("DEPRECATION")
        return runCatching {
            Settings.System.getInt(
                context.contentResolver,
                Settings.System.VIBRATE_WHEN_RINGING,
                1
            ) != 0
        }.getOrDefault(true)
    }

    fun shouldVibrateIncomingNow(context: Context, enabled: Boolean): Boolean {
        return CallVibrationPolicy.shouldVibrateIncoming(
            enabled = enabled,
            ringerMode = readRingerMode(context),
            vibrateWhenRingingEnabled = isSystemVibrateWhenRingingEnabled(context)
        )
    }

    fun startIncomingLoop(
        context: Context,
        enabled: Boolean,
        style: IncomingVibrationStyle
    ) {
        if (!shouldVibrateIncomingNow(context, enabled)) return
        val vibrator = getVibrator(context) ?: return
        if (!vibrator.hasVibrator()) return
        val effect = buildEffect(vibrator, style.timings, style.amplitudes, repeat = 0)
        dispatch(vibrator, effect, isRingtone = true)
    }

    fun stopIncoming(context: Context) {
        runCatching { getVibrator(context)?.cancel() }
    }

    fun playCallEvent(
        context: Context,
        enabled: Boolean,
        style: CallEventVibrationStyle
    ) {
        if (!CallVibrationPolicy.shouldVibrateCallEvent(enabled, readRingerMode(context))) return
        val vibrator = getVibrator(context) ?: return
        if (!vibrator.hasVibrator()) return
        val effect = buildEffect(vibrator, style.timings, style.amplitudes, repeat = -1)
        dispatch(vibrator, effect, isRingtone = false)
    }

    fun previewIncomingPattern(context: Context, style: IncomingVibrationStyle) {
        val vibrator = getVibrator(context) ?: return
        if (!vibrator.hasVibrator()) return
        // Trim trailing loop pause for crisp preview feel
        val previewTimings = if (style.timings.size >= 4) {
            style.timings.copyOfRange(0, style.timings.size - 1)
        } else {
            style.timings
        }
        val previewAmplitudes = if (style.amplitudes.size >= 4) {
            style.amplitudes.copyOfRange(0, style.amplitudes.size - 1)
        } else {
            style.amplitudes
        }
        runCatching { vibrator.cancel() }
        val effect = buildEffect(vibrator, previewTimings, previewAmplitudes, repeat = -1)
        dispatch(vibrator, effect, isRingtone = false)
    }

    fun previewCallEvent(context: Context, style: CallEventVibrationStyle) {
        val vibrator = getVibrator(context) ?: return
        if (!vibrator.hasVibrator()) return
        runCatching { vibrator.cancel() }
        val effect = buildEffect(vibrator, style.timings, style.amplitudes, repeat = -1)
        dispatch(vibrator, effect, isRingtone = false)
    }

    private fun buildEffect(
        vibrator: Vibrator,
        timings: LongArray,
        amplitudes: IntArray,
        repeat: Int
    ): VibrationEffect {
        return if (vibrator.hasAmplitudeControl() && amplitudes.size == timings.size) {
            VibrationEffect.createWaveform(timings, amplitudes, repeat)
        } else {
            VibrationEffect.createWaveform(timings, repeat)
        }
    }

    private fun dispatch(
        vibrator: Vibrator,
        effect: VibrationEffect,
        isRingtone: Boolean
    ) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val usage = if (isRingtone) {
                    VibrationAttributes.USAGE_RINGTONE
                } else {
                    VibrationAttributes.USAGE_COMMUNICATION_REQUEST
                }
                val vibAttrs = VibrationAttributes.Builder()
                    .setUsage(usage)
                    .build()
                vibrator.vibrate(effect, vibAttrs)
            } else {
                @Suppress("DEPRECATION")
                val usage = if (isRingtone) {
                    AudioAttributes.USAGE_NOTIFICATION_RINGTONE
                } else {
                    AudioAttributes.USAGE_VOICE_COMMUNICATION_SIGNALLING
                }
                val audioAttrs = AudioAttributes.Builder()
                    .setUsage(usage)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                @Suppress("DEPRECATION")
                vibrator.vibrate(effect, audioAttrs)
            }
        }
    }
}
