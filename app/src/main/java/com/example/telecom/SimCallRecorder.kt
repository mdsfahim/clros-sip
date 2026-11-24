package com.example.telecom

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import java.io.File

/**
 * Records cellular SIM call audio into the shared internal `recordings/` directory as `.m4a`
 * (MPEG-4 AAC) using the best available Android voice audio source with graceful fallback
 * across Android 10–16 devices.
 */
class SimCallRecorder(context: Context) {

    private val appContext = context.applicationContext
    private var mediaRecorder: MediaRecorder? = null
    private var outputFile: File? = null

    val isRecording: Boolean
        get() = mediaRecorder != null

    fun hasAudioPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun start(remoteNumber: String): Boolean {
        if (mediaRecorder != null) return true
        if (!hasAudioPermission()) {
            Log.w(TAG, "Cannot start SIM call recording: RECORD_AUDIO not granted")
            return false
        }

        val recDir = File(appContext.filesDir, "recordings").apply { mkdirs() }
        val safeNum = remoteNumber.filter { it.isDigit() }.takeLast(11).ifBlank { "sim" }
        val targetFile = File(recDir, "clros_sim_${safeNum}_${System.currentTimeMillis()}.m4a")

        val audioSources = listOf(
            MediaRecorder.AudioSource.VOICE_COMMUNICATION,
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            MediaRecorder.AudioSource.MIC
        )

        for (source in audioSources) {
            val recorder = createRecorderInstance()
            val started = runCatching {
                recorder.setAudioSource(source)
                recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                recorder.setAudioSamplingRate(44100)
                recorder.setAudioEncodingBitRate(96000)
                recorder.setOutputFile(targetFile.absolutePath)
                recorder.prepare()
                recorder.start()
                true
            }.onFailure { err ->
                Log.w(TAG, "MediaRecorder failed with audio source $source", err)
                runCatching { recorder.reset() }
                runCatching { recorder.release() }
            }.getOrDefault(false)

            if (started) {
                mediaRecorder = recorder
                outputFile = targetFile
                return true
            }
        }

        runCatching { if (targetFile.exists()) targetFile.delete() }
        return false
    }

    fun stop(): File? {
        val recorder = mediaRecorder ?: return null
        val file = outputFile
        mediaRecorder = null
        outputFile = null

        runCatching { recorder.stop() }.onFailure { err ->
            Log.w(TAG, "MediaRecorder stop warning", err)
        }
        runCatching { recorder.reset() }
        runCatching { recorder.release() }

        return if (file != null && file.exists() && file.length() > MIN_VALID_BYTES) {
            file
        } else {
            if (file != null && file.exists()) {
                runCatching { file.delete() }
            }
            null
        }
    }

    private fun createRecorderInstance(): MediaRecorder {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(appContext)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
    }

    companion object {
        private const val TAG = "SimCallRecorder"
        private const val MIN_VALID_BYTES = 1024L
    }
}
