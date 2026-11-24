package com.example.data

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.util.Log
import com.example.data.local.CallRecordingEntity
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
import java.io.File

data class RecordingPlaybackState(
    val activeRecordingId: Long? = null,
    val isPlaying: Boolean = false,
    val positionMs: Int = 0,
    val durationMs: Int = 0,
    val errorMessage: String? = null
)

/**
 * In-app audio player for recorded SIP `.wav` calls using Android [MediaPlayer] with smooth
 * 200ms progress polling and interactive seek support.
 */
class CallRecordingPlayer {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaPlayer: MediaPlayer? = null
    private var progressJob: Job? = null

    private val _playbackState = MutableStateFlow(RecordingPlaybackState())
    val playbackState: StateFlow<RecordingPlaybackState> = _playbackState.asStateFlow()

    fun togglePlay(recording: CallRecordingEntity): Boolean {
        val current = _playbackState.value
        if (current.activeRecordingId == recording.id && mediaPlayer != null) {
            return runCatching {
                val player = mediaPlayer ?: return false
                if (player.isPlaying) {
                    player.pause()
                    stopProgressPolling()
                    _playbackState.update { it.copy(isPlaying = false, positionMs = player.currentPosition) }
                } else {
                    player.start()
                    startProgressPolling()
                    _playbackState.update { it.copy(isPlaying = true) }
                }
                true
            }.getOrDefault(false)
        }

        val file = File(recording.filePath)
        if (!file.exists() || file.length() <= 44L) {
            stop()
            _playbackState.value = RecordingPlaybackState(errorMessage = "Recording file is missing or empty")
            return false
        }

        stop()

        return runCatching {
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setDataSource(file.absolutePath)
                prepare()
                setOnCompletionListener {
                    stopProgressPolling()
                    _playbackState.update { state ->
                        state.copy(isPlaying = false, positionMs = state.durationMs)
                    }
                }
                start()
            }
            mediaPlayer = player
            _playbackState.value = RecordingPlaybackState(
                activeRecordingId = recording.id,
                isPlaying = true,
                positionMs = 0,
                durationMs = player.duration.coerceAtLeast(recording.durationSeconds * 1000)
            )
            startProgressPolling()
            true
        }.onFailure { err ->
            Log.e(TAG, "Failed to play call recording ${recording.filePath}", err)
            stop()
            _playbackState.value = RecordingPlaybackState(errorMessage = "Unable to play recording")
        }.getOrDefault(false)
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
        mediaPlayer?.let { player ->
            runCatching {
                if (player.isPlaying) player.stop()
                player.reset()
                player.release()
            }
        }
        mediaPlayer = null
        _playbackState.value = RecordingPlaybackState()
    }

    fun release() {
        stop()
        scope.cancel()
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
