package com.example.telecom

import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaMetadataRetriever
import androidx.core.content.ContextCompat
import java.io.File

/**
 * Lightweight helpers for checking privileged Android cellular voice-line capture grants
 * (`CAPTURE_AUDIO_OUTPUT`, available on rooted / priv-app / custom-ROM builds) and reading
 * recorded audio durations.
 */
object OemRecordingHelper {

    private const val PERMISSION_CAPTURE_AUDIO_OUTPUT = "android.permission.CAPTURE_AUDIO_OUTPUT"

    /**
     * Returns `true` when Android has granted system-level voice-line capture permission
     * (`CAPTURE_AUDIO_OUTPUT`), such as on rooted devices, Magisk priv-app installs, or custom ROMs.
     * On standard unprivileged Android 10–17 devices, this always returns `false`.
     */
    fun hasPrivilegedVoiceCallGrant(context: Context): Boolean {
        return runCatching {
            ContextCompat.checkSelfPermission(
                context.applicationContext,
                PERMISSION_CAPTURE_AUDIO_OUTPUT
            ) == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
    }

    /**
     * Reads the actual media duration in whole seconds (rounded to nearest second, minimum 1s)
     * from a recorded audio file, or returns 0 if unavailable.
     */
    fun extractAudioDurationSecondsOrZero(file: File): Int {
        if (!file.exists() || file.length() <= 44L) return 0
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val ms = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            if (ms > 0L) ((ms + 500L) / 1000L).toInt().coerceAtLeast(1) else 0
        } catch (_: Exception) {
            0
        } finally {
            runCatching { retriever.release() }
        }
    }
}
