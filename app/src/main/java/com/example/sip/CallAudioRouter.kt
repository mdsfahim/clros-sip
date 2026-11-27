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

    /**
     * Ensures [AudioManager] stays strictly in [AudioManager.MODE_NORMAL] and Linphone's mic/call
     * streams remain dormant during incoming SIP ringing so the system Ringtone player is never
     * compressed by voice-communication DSP pipelines.
     */
    fun prepareForIncomingRing(core: Core?, call: Call?) {
        isSessionActive = false
        runCatching {
            focusRequest?.let { req ->
                audioManager.abandonAudioFocusRequest(req)
            }
            focusRequest = null
            if (audioManager.mode != AudioManager.MODE_NORMAL) {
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
        micMuted: Boolean
    ) {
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

        routeSystemAudio(speakerOn)
        routeLinphoneAudio(core, call, speakerOn, micMuted)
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
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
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
                    audioManager.setCommunicationDevice(targetDevice)
                } else if (!speakerOn) {
                    audioManager.clearCommunicationDevice()
                }
            } else {
                @Suppress("DEPRECATION")
                audioManager.isSpeakerphoneOn = speakerOn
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
                linphoneCore.defaultInputAudioDevice = preferredInput
                linphoneCore.inputAudioDevice = preferredInput
                call?.inputAudioDevice = preferredInput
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
                linphoneCore.defaultOutputAudioDevice = preferredOutput
                linphoneCore.outputAudioDevice = preferredOutput
                call?.outputAudioDevice = preferredOutput
            }

            // 3. Guarantee unmuted speaker output and synchronized mic state
            call?.speakerMuted = false
            call?.microphoneMuted = micMuted
            linphoneCore.isMicEnabled = !micMuted
        }.onFailure {
            Log.w(TAG, "Failed to route Linphone audio devices (speakerOn=$speakerOn)", it)
        }
    }

    companion object {
        private const val TAG = "CallAudioRouter"
    }
}
