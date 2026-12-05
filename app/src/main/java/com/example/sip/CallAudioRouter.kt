package com.example.sip

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.util.Log
import org.linphone.core.AudioDevice
import org.linphone.core.Call
import org.linphone.core.Core

/**
 * Single authoritative controller for Android [AudioManager] (`MODE_IN_COMMUNICATION`, voice call
 * audio focus, communication device routing) and Linphone [Core]/[Call] [AudioDevice] routing.
 *
 * Keeping audio focus and mode transitions in one place prevents competing audio managers from
 * resetting `MODE_NORMAL` or muting playback during active SIP calls on Android 10–16.
 */
class CallAudioRouter(context: Context) {

    private val audioManager = context.applicationContext
        .getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private var focusRequest: AudioFocusRequest? = null
    private var isSessionActive: Boolean = false
    private var preparedIncomingCall: Call? = null
    private var lastAppliedNoiseCancellation: Boolean? = null

    /**
     * Ensures Linphone's mic/call streams remain dormant during incoming SIP ringing without
     * overriding Telecom's [AudioManager.MODE_RINGTONE] or thrashing the audio HAL on repeated
     * incoming callbacks (such as `IncomingEarlyMedia`).
     */
    fun prepareForIncomingRing(core: Core?, call: Call?) {
        isSessionActive = false
        if (call != null && preparedIncomingCall === call) {
            return
        }
        preparedIncomingCall = call
        runCatching {
            focusRequest?.let { req ->
                audioManager.abandonAudioFocusRequest(req)
            }
            focusRequest = null
            if (shouldResetAudioModeForRing(audioManager.mode)) {
                audioManager.mode = AudioManager.MODE_NORMAL
            }
            audioManager.isMicrophoneMute = false
            call?.speakerMuted = true
            call?.microphoneMuted = true
            core?.isMicEnabled = false
        }.onFailure {
            Log.w(TAG, "Unable to reset AudioManager for incoming ring", it)
        }
    }

    /**
     * Enters `MODE_IN_COMMUNICATION`, acquires voice call audio focus, guarantees audible
     * voice call volume, and routes both Android [AudioManager] and Linphone [Core]/[Call]
     * audio devices to the requested target (earpiece by default, or speakerphone).
     */
    fun activateCallAudio(
        core: Core?,
        call: Call?,
        speakerOn: Boolean,
        micMuted: Boolean,
        noiseCancellationEnabled: Boolean = true
    ) {
        preparedIncomingCall = null
        requestVoiceAudioFocus()
        isSessionActive = true

        runCatching {
            if (audioManager.mode != AudioManager.MODE_IN_COMMUNICATION) {
                audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            }
            audioManager.isMicrophoneMute = micMuted
            ensureAudibleVoiceCallVolume()
        }.onFailure {
            Log.w(TAG, "Failed to set AudioManager MODE_IN_COMMUNICATION", it)
        }

        applyNoiseCancellation(core, noiseCancellationEnabled)
        routeSystemAudio(speakerOn)
        routeLinphoneAudio(core, call, speakerOn, micMuted)
    }

    /**
     * Applies live voice noise cancellation and acoustic echo cancellation to Linphone [Core]
     * and Android's voice-communication audio pipeline.
     */
    fun applyNoiseCancellation(core: Core?, enabled: Boolean) {
        if (lastAppliedNoiseCancellation == enabled && isSessionActive) {
            return
        }
        lastAppliedNoiseCancellation = enabled
        runCatching {
            core?.let { linphoneCore ->
                linphoneCore.isEchoCancellationEnabled = enabled
                linphoneCore.config.setInt("sound", "ec_enabled", if (enabled) 1 else 0)
                linphoneCore.config.setInt("sound", "ns_enabled", if (enabled) 1 else 0)
                linphoneCore.config.setInt("sound", "noise_gate", if (enabled) 1 else 0)
                linphoneCore.config.setInt("sound", "agctype", if (enabled) 1 else 0)
                linphoneCore.config.setInt("sound", "echolimiter", if (enabled) 1 else 0)
            }
        }.onFailure {
            Log.w(TAG, "Unable to update Linphone noise cancellation ($enabled)", it)
        }
        applySystemNoiseSuppressionHint(audioManager, enabled)
    }

    /**
     * Switches live audio routing between earpiece (or connected headset) and speakerphone
     * while maintaining `MODE_IN_COMMUNICATION`.
     */
    fun applyRoute(
        core: Core?,
        call: Call?,
        speakerOn: Boolean,
        micMuted: Boolean
    ) {
        if (!isSessionActive) {
            activateCallAudio(core, call, speakerOn, micMuted)
            return
        }

        runCatching {
            if (audioManager.mode != AudioManager.MODE_IN_COMMUNICATION) {
                audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            }
            audioManager.isMicrophoneMute = micMuted
        }

        routeSystemAudio(speakerOn)
        routeLinphoneAudio(core, call, speakerOn, micMuted)
    }

    /**
     * Synchronizes microphone mute state across Android [AudioManager], Linphone [Core], and [Call].
     */
    fun applyMute(core: Core?, call: Call?, muted: Boolean) {
        runCatching {
            audioManager.isMicrophoneMute = muted
            call?.microphoneMuted = muted
            core?.isMicEnabled = !muted
        }
    }

    /**
     * Cleanly exits `MODE_IN_COMMUNICATION`, clears communication device pinning, and abandons
     * voice call audio focus when all SIP calls have ended.
     */
    fun releaseCallAudio() {
        isSessionActive = false
        preparedIncomingCall = null
        lastAppliedNoiseCancellation = null
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                audioManager.clearCommunicationDevice()
            } else {
                @Suppress("DEPRECATION")
                audioManager.isSpeakerphoneOn = false
            }
            audioManager.isMicrophoneMute = false
            audioManager.mode = AudioManager.MODE_NORMAL
            focusRequest?.let { req ->
                audioManager.abandonAudioFocusRequest(req)
            }
            focusRequest = null
        }.onFailure {
            Log.w(TAG, "Error releasing call audio session", it)
        }
    }

    private fun requestVoiceAudioFocus() {
        if (focusRequest != null) return
        runCatching {
            val attributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
            val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(attributes)
                .setAcceptsDelayedFocusGain(false)
                .setOnAudioFocusChangeListener { /* Managed explicitly per call lifecycle */ }
                .build()
            audioManager.requestAudioFocus(request)
            focusRequest = request
        }.onFailure {
            Log.w(TAG, "Unable to request voice audio focus", it)
        }
    }

    private fun ensureAudibleVoiceCallVolume() {
        runCatching {
            val current = audioManager.getStreamVolume(AudioManager.STREAM_VOICE_CALL)
            if (current <= 0) {
                val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_VOICE_CALL)
                if (max > 0) {
                    audioManager.setStreamVolume(
                        AudioManager.STREAM_VOICE_CALL,
                        (max / 2).coerceAtLeast(1),
                        0
                    )
                }
            }
        }
    }

    private fun routeSystemAudio(speakerOn: Boolean) {
        runCatching {
            if (audioManager.mode != AudioManager.MODE_IN_COMMUNICATION) {
                audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val available = audioManager.availableCommunicationDevices
                val targetDevice = if (speakerOn) {
                    available.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                } else {
                    val bleHeadset = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        available.firstOrNull { it.type == AudioDeviceInfo.TYPE_BLE_HEADSET }
                    } else {
                        null
                    }
                    bleHeadset
                        ?: available.firstOrNull { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO }
                        ?: available.firstOrNull { it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET }
                        ?: available.firstOrNull { it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES }
                        ?: available.firstOrNull { it.type == AudioDeviceInfo.TYPE_USB_HEADSET }
                        ?: available.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE }
                        ?: available.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                }
                if (targetDevice != null) {
                    if (audioManager.communicationDevice?.id != targetDevice.id) {
                        audioManager.setCommunicationDevice(targetDevice)
                    }
                } else if (!speakerOn && audioManager.communicationDevice != null) {
                    audioManager.clearCommunicationDevice()
                }
            } else {
                @Suppress("DEPRECATION")
                if (audioManager.isSpeakerphoneOn != speakerOn) {
                    audioManager.isSpeakerphoneOn = speakerOn
                }
            }
        }.onFailure {
            Log.w(TAG, "Failed to route system audio (speakerOn=$speakerOn)", it)
        }
    }

    private fun routeLinphoneAudio(
        core: Core?,
        call: Call?,
        speakerOn: Boolean,
        micMuted: Boolean
    ) {
        val linphoneCore = core ?: return
        runCatching {
            val allDevices = linphoneCore.extendedAudioDevices.ifEmpty { linphoneCore.audioDevices }
            if (allDevices.isEmpty()) return

            // 1. Bind Microphone / Recording AudioDevice (prefer Bluetooth/Headset when speaker is off)
            val recordDevices = allDevices.filter {
                it.hasCapability(AudioDevice.Capabilities.CapabilityRecord) ||
                    it.hasCapability(AudioDevice.Capabilities.CapabilityAll)
            }
            val preferredInput = if (speakerOn) {
                recordDevices.firstOrNull { it.type == AudioDevice.Type.Microphone }
                    ?: recordDevices.firstOrNull { it.type == AudioDevice.Type.Headset }
                    ?: recordDevices.firstOrNull { it.type == AudioDevice.Type.Bluetooth }
                    ?: recordDevices.firstOrNull()
            } else {
                recordDevices.firstOrNull { it.type == AudioDevice.Type.Bluetooth }
                    ?: recordDevices.firstOrNull { it.type == AudioDevice.Type.Headset }
                    ?: recordDevices.firstOrNull { it.type == AudioDevice.Type.Microphone }
                    ?: recordDevices.firstOrNull()
            }

            if (preferredInput != null) {
                if (linphoneCore.defaultInputAudioDevice?.id != preferredInput.id) {
                    linphoneCore.defaultInputAudioDevice = preferredInput
                }
                if (linphoneCore.inputAudioDevice?.id != preferredInput.id) {
                    linphoneCore.inputAudioDevice = preferredInput
                }
                if (call != null && call.inputAudioDevice?.id != preferredInput.id) {
                    call.inputAudioDevice = preferredInput
                }
            }

            // 2. Bind Earpiece / Bluetooth / Speaker Playback AudioDevice
            val playbackDevices = allDevices.filter {
                it.hasCapability(AudioDevice.Capabilities.CapabilityPlay) ||
                    it.hasCapability(AudioDevice.Capabilities.CapabilityAll)
            }
            val preferredOutput = if (speakerOn) {
                playbackDevices.firstOrNull { it.type == AudioDevice.Type.Speaker }
                    ?: playbackDevices.firstOrNull()
            } else {
                playbackDevices.firstOrNull { it.type == AudioDevice.Type.Bluetooth }
                    ?: playbackDevices.firstOrNull { it.type == AudioDevice.Type.Headset }
                    ?: playbackDevices.firstOrNull { it.type == AudioDevice.Type.Headphones }
                    ?: playbackDevices.firstOrNull { it.type == AudioDevice.Type.Earpiece }
                    ?: playbackDevices.firstOrNull { it.type == AudioDevice.Type.Speaker }
                    ?: playbackDevices.firstOrNull()
            }

            if (preferredOutput != null) {
                if (linphoneCore.defaultOutputAudioDevice?.id != preferredOutput.id) {
                    linphoneCore.defaultOutputAudioDevice = preferredOutput
                }
                if (linphoneCore.outputAudioDevice?.id != preferredOutput.id) {
                    linphoneCore.outputAudioDevice = preferredOutput
                }
                if (call != null && call.outputAudioDevice?.id != preferredOutput.id) {
                    call.outputAudioDevice = preferredOutput
                }
            }

            // 3. Guarantee unmuted speaker output and synchronized mic state
            if (call?.speakerMuted == true) {
                call.speakerMuted = false
            }
            if (call != null && call.microphoneMuted != micMuted) {
                call.microphoneMuted = micMuted
            }
            if (linphoneCore.isMicEnabled != !micMuted) {
                linphoneCore.isMicEnabled = !micMuted
            }
        }.onFailure {
            Log.w(TAG, "Failed to route Linphone audio devices (speakerOn=$speakerOn)", it)
        }
    }

    companion object {
        private const val TAG = "CallAudioRouter"

        /**
         * Returns true only when [AudioManager] is stuck in a voice-call DSP mode that would
         * compress or distort an incoming ringtone. Preserves [AudioManager.MODE_NORMAL] and
         * [AudioManager.MODE_RINGTONE] to prevent AudioFlinger mode-switch glitches.
         */
        fun shouldResetAudioModeForRing(currentMode: Int): Boolean {
            return currentMode == AudioManager.MODE_IN_COMMUNICATION ||
                currentMode == AudioManager.MODE_IN_CALL
        }

        /**
         * Requests Android's hardware/HAL uplink noise suppression for active SIM or SIP calls
         * on devices whose audio HAL honors `noise_suppression` parameters.
         */
        fun applySystemNoiseSuppressionHint(context: Context, enabled: Boolean) {
            val am = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                ?: return
            applySystemNoiseSuppressionHint(am, enabled)
        }

        internal fun applySystemNoiseSuppressionHint(audioManager: AudioManager, enabled: Boolean) {
            val toggle = if (enabled) "on" else "off"
            runCatching {
                audioManager.setParameters("noise_suppression=$toggle")
            }
            runCatching {
                audioManager.setParameters("fluencetype=${if (enabled) "dualmic" else "none"}")
            }
        }
    }
}
