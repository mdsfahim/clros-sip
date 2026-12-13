package com.clros.sip

import android.media.AudioManager
import android.media.ToneGenerator

/**
 * Plays crisp native hardware DTMF tones for keypad input using Android's ToneGenerator.
 * Supports both dialpad mode (`STREAM_DTMF`) and in-call audible feedback (`STREAM_VOICE_CALL`),
 * stopping any previous tone cleanly before starting the next digit.
 */
class DtmfTonePlayer {

    private var dialpadGenerator: ToneGenerator? = null
    private var voiceCallGenerator: ToneGenerator? = null

    @Synchronized
    private fun ensureGenerator(inVoiceCall: Boolean): ToneGenerator? {
        return if (inVoiceCall) {
            if (voiceCallGenerator == null) {
                voiceCallGenerator = runCatching {
                    ToneGenerator(AudioManager.STREAM_VOICE_CALL, 64)
                }.getOrNull() ?: ensureGenerator(inVoiceCall = false)
            }
            voiceCallGenerator
        } else {
            if (dialpadGenerator == null) {
                dialpadGenerator = runCatching {
                    ToneGenerator(AudioManager.STREAM_DTMF, 72)
                }.getOrNull()
            }
            dialpadGenerator
        }
    }

    @Synchronized
    fun playDigit(
        digit: Char,
        inVoiceCall: Boolean = false,
        durationMs: Int = DtmfDialPolicy.LOCAL_FEEDBACK_TONE_MS
    ) {
        val tone = when (digit) {
            '0', '+' -> ToneGenerator.TONE_DTMF_0
            '1' -> ToneGenerator.TONE_DTMF_1
            '2' -> ToneGenerator.TONE_DTMF_2
            '3' -> ToneGenerator.TONE_DTMF_3
            '4' -> ToneGenerator.TONE_DTMF_4
            '5' -> ToneGenerator.TONE_DTMF_5
            '6' -> ToneGenerator.TONE_DTMF_6
            '7' -> ToneGenerator.TONE_DTMF_7
            '8' -> ToneGenerator.TONE_DTMF_8
            '9' -> ToneGenerator.TONE_DTMF_9
            '*' -> ToneGenerator.TONE_DTMF_S
            '#' -> ToneGenerator.TONE_DTMF_P
            'A', 'a' -> ToneGenerator.TONE_DTMF_A
            'B', 'b' -> ToneGenerator.TONE_DTMF_B
            'C', 'c' -> ToneGenerator.TONE_DTMF_C
            'D', 'd' -> ToneGenerator.TONE_DTMF_D
            else -> return
        }
        val gen = ensureGenerator(inVoiceCall) ?: return
        runCatching {
            gen.stopTone()
            gen.startTone(tone, durationMs)
        }.onFailure {
            // Recreate generator once if the audio server invalidated the previous instance
            if (inVoiceCall) {
                runCatching { voiceCallGenerator?.release() }
                voiceCallGenerator = null
            } else {
                runCatching { dialpadGenerator?.release() }
                dialpadGenerator = null
            }
            runCatching {
                ensureGenerator(inVoiceCall)?.startTone(tone, durationMs)
            }
        }
    }

    @Synchronized
    fun stop() {
        runCatching { dialpadGenerator?.stopTone() }
        runCatching { voiceCallGenerator?.stopTone() }
    }

    @Synchronized
    fun release() {
        runCatching { dialpadGenerator?.stopTone() }
        runCatching { dialpadGenerator?.release() }
        dialpadGenerator = null
        runCatching { voiceCallGenerator?.stopTone() }
        runCatching { voiceCallGenerator?.release() }
        voiceCallGenerator = null
    }
}
