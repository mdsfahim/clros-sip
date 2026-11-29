package com.example.data

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.os.PowerManager
import com.example.data.local.CallRecordingEntity
import com.example.security.AppCryptoVault
import com.example.security.SecureLogger
import com.example.telecom.RecordingStorageHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class RecordingPlaybackState(
    val activeRecordingId: Long? = null,
    val isPlaying: Boolean = false,
    val positionMs: Int = 0,
    val durationMs: Int = 0,
    val isEarpieceMode: Boolean = false,
    val showReceiverModeTip: Boolean = false,
    val errorMessage: String? = null
)

/**
 * In-app audio player for recorded SIP & SIM calls using Android [MediaPlayer] with smooth 200ms
 * progress polling, interactive scrubbing, and **real hardware proximity-sensor receiver mode**
 * that automatically switches playback from loudspeaker to earpiece (with screen-off wake lock)
 * when the phone is held to the user's ear.
 */
class CallRecordingPlayer(
    context: Context,
    private val onResolvedDurationSeconds: ((recordingId: Long, durationSeconds: Int) -> Unit)? = null
) {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val sensorManager = appContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val powerManager = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
    private val proximitySensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_PROXIMITY)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaPlayer: MediaPlayer? = null
    private var activeRecording: CallRecordingEntity? = null
    private var progressJob: Job? = null
    private var proximityRegistered = false
    private var proximityWakeLock: PowerManager.WakeLock? = null
    private var hasShownReceiverTipThisSession = false

    private val _playbackState = MutableStateFlow(RecordingPlaybackState())
    val playbackState: StateFlow<RecordingPlaybackState> = _playbackState.asStateFlow()

    private val proximityListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent?) {
            if (event == null || event.sensor.type != Sensor.TYPE_PROXIMITY) return
            val maxRange = proximitySensor?.maximumRange ?: 5f
            val distance = event.values.firstOrNull() ?: maxRange
            val isNearEar = distance < maxRange && distance < 5f
            if (_playbackState.value.isPlaying && isNearEar != _playbackState.value.isEarpieceMode) {
                switchAudioOutputRoute(useEarpiece = isNearEar)
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    fun dismissReceiverModeTip() {
        hasShownReceiverTipThisSession = true
        _playbackState.update { it.copy(showReceiverModeTip = false) }
    }

    fun togglePlay(recording: CallRecordingEntity): Boolean {
        val current = _playbackState.value
        if (current.activeRecordingId == recording.id && mediaPlayer != null) {
            return runCatching {
                val player = mediaPlayer ?: return false
                if (player.isPlaying) {
                    player.pause()
                    stopProgressPolling()
                    unregisterProximitySensorAndRestoreAudio()
                    _playbackState.update {
                        it.copy(
                            isPlaying = false,
                            isEarpieceMode = false,
                            positionMs = player.currentPosition
                        )
                    }
                } else {
                    if (player.currentPosition >= player.duration.coerceAtLeast(1) - 120) {
                        player.seekTo(0)
                    }
                    player.start()
                    registerProximitySensor()
                    startProgressPolling()
                    val shouldShowTip = !hasShownReceiverTipThisSession
                    hasShownReceiverTipThisSession = true
                    _playbackState.update {
                        it.copy(
                            isPlaying = true,
                            showReceiverModeTip = it.showReceiverModeTip || shouldShowTip
                        )
                    }
                }
                true
            }.getOrDefault(false)
        }

        if (!RecordingStorageHelper.existsAndValid(appContext, recording.filePath, minBytes = 32L)) {
            stop()
            _playbackState.value = RecordingPlaybackState(errorMessage = "Recording file is missing or empty")
            return false
        }

        stop()
        activeRecording = recording

        return startPreparedPlayer(
            recording = recording,
            startPositionMs = 0,
            useEarpiece = false
        )
    }

    fun seekTo(positionMs: Int) {
        val player = mediaPlayer ?: return
        runCatching {
            val clamped = positionMs.coerceIn(0, player.duration.coerceAtLeast(0))
            player.seekTo(clamped)
            _playbackState.update { it.copy(positionMs = clamped) }
        }
    }

    fun stopIfPlaying(recordingId: Long) {
        if (_playbackState.value.activeRecordingId == recordingId) {
            stop()
        }
    }

    fun stop() {
        stopProgressPolling()
        unregisterProximitySensorAndRestoreAudio()
        releaseCurrentMediaPlayer()
        activeRecording = null
        _playbackState.value = RecordingPlaybackState()
    }

    fun release() {
        stop()
        scope.cancel()
    }

    private fun startPreparedPlayer(
        recording: CallRecordingEntity,
        startPositionMs: Int,
        useEarpiece: Boolean
    ): Boolean {
        if (!RecordingStorageHelper.existsAndValid(appContext, recording.filePath, minBytes = 32L)) return false

        return runCatching {
            applyAudioRoute(useEarpiece)

            val usage = if (useEarpiece) {
                AudioAttributes.USAGE_VOICE_COMMUNICATION
            } else {
                AudioAttributes.USAGE_MEDIA
            }

            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(usage)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                RecordingStorageHelper.setMediaPlayerDataSource(appContext, this, recording.filePath)
                prepare()
                if (startPositionMs > 0 && startPositionMs < duration) {
                    seekTo(startPositionMs)
                }
                setOnCompletionListener {
                    stopProgressPolling()
                    unregisterProximitySensorAndRestoreAudio()
                    _playbackState.update { state ->
                        state.copy(
                            isPlaying = false,
                            isEarpieceMode = false,
                            positionMs = state.durationMs
                        )
                    }
                }
                start()
            }

            mediaPlayer = player
            registerProximitySensor()
            val shouldShowTip = !hasShownReceiverTipThisSession
            hasShownReceiverTipThisSession = true
            val resolvedDurationMs = if (player.duration > 0) {
                player.duration
            } else {
                (recording.durationSeconds * 1000).coerceAtLeast(1)
            }
            if (player.duration > 0) {
                val resolvedSec = ((player.duration + 500) / 1000).coerceAtLeast(1)
                if (kotlin.math.abs(resolvedSec - recording.durationSeconds) >= 2) {
                    onResolvedDurationSeconds?.invoke(recording.id, resolvedSec)
                }
            }

            _playbackState.value = RecordingPlaybackState(
                activeRecordingId = recording.id,
                isPlaying = true,
                positionMs = startPositionMs.coerceIn(0, resolvedDurationMs),
                durationMs = resolvedDurationMs,
                isEarpieceMode = useEarpiece,
                showReceiverModeTip = shouldShowTip || _playbackState.value.showReceiverModeTip
            )
            startProgressPolling()
            true
        }.onFailure { err ->
            SecureLogger.e(TAG, "Failed to play call recording ${AppCryptoVault.redactPath(recording.filePath)}", err)
            stop()
            _playbackState.value = RecordingPlaybackState(errorMessage = "Unable to play recording")
        }.getOrDefault(false)
    }

    private fun switchAudioOutputRoute(useEarpiece: Boolean) {
        val recording = activeRecording ?: return
        val currentPos = runCatching { mediaPlayer?.currentPosition ?: _playbackState.value.positionMs }
            .getOrDefault(_playbackState.value.positionMs)
        val wasPlaying = _playbackState.value.isPlaying
        if (!wasPlaying) return

        // Recreate MediaPlayer cleanly with matching AudioAttributes (VOICE_COMMUNICATION vs MEDIA)
        // at the exact playback position so routing switches cleanly across Android 10–16 & ColorOS.
        stopProgressPolling()
        releaseCurrentMediaPlayer()
        startPreparedPlayer(
            recording = recording,
            startPositionMs = currentPos,
            useEarpiece = useEarpiece
        )
    }

    private fun applyAudioRoute(useEarpiece: Boolean) {
        val am = audioManager ?: return
        if (useEarpiece) {
            acquireProximityWakeLock()
            runCatching {
                am.mode = AudioManager.MODE_IN_COMMUNICATION
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val earpiece = am.availableCommunicationDevices.firstOrNull {
                        it.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE
                    }
                    if (earpiece != null) {
                        am.setCommunicationDevice(earpiece)
                    }
                } else {
                    @Suppress("DEPRECATION")
                    am.isSpeakerphoneOn = false
                }
            }
        } else {
            releaseProximityWakeLock()
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    am.clearCommunicationDevice()
                } else {
                    @Suppress("DEPRECATION")
                    am.isSpeakerphoneOn = true
                }
                am.mode = AudioManager.MODE_NORMAL
            }
        }
    }

    private fun registerProximitySensor() {
        val sensor = proximitySensor ?: return
        if (!proximityRegistered) {
            runCatching {
                sensorManager?.registerListener(
                    proximityListener,
                    sensor,
                    SensorManager.SENSOR_DELAY_NORMAL
                )
                proximityRegistered = true
            }
        }
    }

    private fun unregisterProximitySensorAndRestoreAudio() {
        if (proximityRegistered) {
            runCatching { sensorManager?.unregisterListener(proximityListener) }
            proximityRegistered = false
        }
        releaseProximityWakeLock()
        audioManager?.let { am ->
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    am.clearCommunicationDevice()
                } else {
                    @Suppress("DEPRECATION")
                    am.isSpeakerphoneOn = false
                }
                am.mode = AudioManager.MODE_NORMAL
            }
        }
    }

    private fun acquireProximityWakeLock() {
        val pm = powerManager ?: return
        runCatching {
            if (proximityWakeLock == null && pm.isWakeLockLevelSupported(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK)) {
                proximityWakeLock = pm.newWakeLock(
                    PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK,
                    "CLrosSip:RecordingReceiverProximity"
                ).apply { setReferenceCounted(false) }
            }
            if (proximityWakeLock?.isHeld == false) {
                proximityWakeLock?.acquire(15 * 60 * 1000L)
            }
        }
    }

    private fun releaseProximityWakeLock() {
        runCatching {
            if (proximityWakeLock?.isHeld == true) {
                proximityWakeLock?.release()
            }
        }
    }

    private fun releaseCurrentMediaPlayer() {
        mediaPlayer?.let { player ->
            runCatching {
                if (player.isPlaying) player.stop()
                player.reset()
                player.release()
            }
        }
        mediaPlayer = null
    }

    private fun startProgressPolling() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive) {
                val player = mediaPlayer ?: break
                val pos = runCatching { player.currentPosition }.getOrNull() ?: break
                val dur = runCatching { player.duration }.getOrNull() ?: 0
                val playing = runCatching { player.isPlaying }.getOrDefault(false)
                _playbackState.update {
                    it.copy(
                        isPlaying = playing,
                        positionMs = pos,
                        durationMs = dur.coerceAtLeast(it.durationMs)
                    )
                }
                if (!playing) break
                delay(200L)
            }
        }
    }

    private fun stopProgressPolling() {
        progressJob?.cancel()
        progressJob = null
    }

    companion object {
        private const val TAG = "CallRecordingPlayer"
    }
}
