package com.example.telecom

import android.content.ContentValues
import android.content.Context
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import java.io.File
import java.io.FileInputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class PublishedRecording(
    val storedPath: String,
    val sizeBytes: Long,
    val isPublicMediaStore: Boolean
)

/**
 * Publishes completed `.awb` call recordings into Android's public `Music/Call Records` folder via
 * Android 10–17 Scoped Storage ([MediaStore.Audio.Media]) requiring zero storage permissions, and
 * provides unified `content://` + legacy file-path helpers for playback, duration metadata, and deletion.
 */
object RecordingStorageHelper {

    private const val TAG = "RecordingStorageHelper"

    const val PUBLIC_SUBFOLDER = "Call Records"
    val PUBLIC_RELATIVE_PATH: String = "${Environment.DIRECTORY_MUSIC}/$PUBLIC_SUBFOLDER"
    const val PUBLIC_DISPLAY_FOLDER: String = "Music/Call Records"

    fun isContentUri(storedPath: String): Boolean {
        return storedPath.startsWith("content://", ignoreCase = true)
    }

    fun mimeTypeForExtension(extension: String): String {
        return when (extension.lowercase(Locale.US)) {
            "awb" -> "audio/amr-wb"
            "amr" -> "audio/amr"
            "m4a", "mp4" -> "audio/mp4"
            "wav" -> "audio/wav"
            "mp3" -> "audio/mpeg"
            "ogg", "opus" -> "audio/ogg"
            else -> "audio/amr-wb"
        }
    }

    /**
     * Builds a clean, filesystem-safe filename for `Music/Call Records` such as
     * `CLros_Rahim_01712345678_20261128_143025.awb`.
     */
    fun buildPublicFileName(
        callerName: String?,
        callerNumber: String,
        isSim: Boolean,
        extension: String = "awb",
        timestampMillis: Long = System.currentTimeMillis()
    ): String {
        val cleanExt = extension.trim().trimStart('.').lowercase(Locale.US).ifBlank { "awb" }
        val safeName = callerName
            ?.trim()
            ?.replace(Regex("[^\\p{L}\\p{N}\\s-]"), "")
            ?.replace(Regex("\\s+"), "_")
            ?.take(24)
            .orEmpty()
        val safeNumber = callerNumber
            .filter { it.isDigit() || it == '+' }
            .replace("+", "")
            .takeLast(14)
        val label = when {
            safeName.isNotBlank() && safeNumber.isNotBlank() && !safeName.equals(safeNumber, ignoreCase = true) ->
                "${safeName}_$safeNumber"
            safeName.isNotBlank() -> safeName
            safeNumber.isNotBlank() -> safeNumber
            else -> if (isSim) "SIM_Call" else "SIP_Call"
        }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(timestampMillis))
        val prefix = if (isSim) "CLros" else "CLros_SIP"
        return "${prefix}_${label}_$stamp.$cleanExt"
    }

    /**
     * Copies [sourceFile] into the public `Music/Call Records` folder via Scoped Storage
     * [MediaStore.Audio.Media] and deletes the temporary [sourceFile] on success.
     *
     * Falls back cleanly to keeping [sourceFile] in app storage if an OEM blocks MediaStore insert.
     */
    fun publishRecordingToPublicFolder(
        context: Context,
        sourceFile: File,
        callerName: String?,
        callerNumber: String,
        isSim: Boolean,
        timestampMillis: Long = System.currentTimeMillis()
    ): PublishedRecording {
        if (!sourceFile.exists() || sourceFile.length() <= 0L) {
            return PublishedRecording(
                storedPath = sourceFile.absolutePath,
                sizeBytes = sourceFile.length().coerceAtLeast(0L),
                isPublicMediaStore = false
            )
        }

        val appContext = context.applicationContext
        val resolver = appContext.contentResolver
        val ext = sourceFile.extension.ifBlank { "awb" }
        val displayName = buildPublicFileName(
            callerName = callerName,
            callerNumber = callerNumber,
            isSim = isSim,
            extension = ext,
            timestampMillis = timestampMillis
        )
        val mimeType = mimeTypeForExtension(ext)
        val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Audio.Media.TITLE, displayName.substringBeforeLast('.'))
            put(MediaStore.Audio.Media.MIME_TYPE, mimeType)
            put(MediaStore.Audio.Media.RELATIVE_PATH, PUBLIC_RELATIVE_PATH)
            put(MediaStore.Audio.Media.IS_MUSIC, 1)
            put(MediaStore.Audio.Media.DATE_ADDED, timestampMillis / 1000L)
            put(MediaStore.Audio.Media.DATE_MODIFIED, timestampMillis / 1000L)
            put(MediaStore.Audio.Media.IS_PENDING, 1)
        }

        var insertedUri: Uri? = null
        return try {
            insertedUri = resolver.insert(collection, values)
            if (insertedUri == null) {
                Log.w(TAG, "MediaStore insert returned null; keeping local file ${sourceFile.name}")
                return PublishedRecording(
                    storedPath = sourceFile.absolutePath,
                    sizeBytes = sourceFile.length(),
                    isPublicMediaStore = false
                )
            }

            var copiedBytes = 0L
            resolver.openOutputStream(insertedUri)?.use { out ->
                FileInputStream(sourceFile).use { input ->
                    copiedBytes = input.copyTo(out)
                }
                out.flush()
            } ?: throw IllegalStateException("Unable to open MediaStore output stream")

            if (copiedBytes <= 0L) {
                throw IllegalStateException("Copied 0 bytes into MediaStore")
            }

            val finalizeValues = ContentValues().apply {
                put(MediaStore.Audio.Media.IS_PENDING, 0)
            }
            resolver.update(insertedUri, finalizeValues, null, null)

            // Clean up temporary internal file now that the public Music/Call Records copy is ready
            runCatching { sourceFile.delete() }

            PublishedRecording(
                storedPath = insertedUri.toString(),
                sizeBytes = copiedBytes,
                isPublicMediaStore = true
            )
        } catch (err: Exception) {
            Log.w(TAG, "Failed publishing recording to $PUBLIC_DISPLAY_FOLDER; keeping local copy", err)
            insertedUri?.let { uri -> runCatching { resolver.delete(uri, null, null) } }
            PublishedRecording(
                storedPath = sourceFile.absolutePath,
                sizeBytes = sourceFile.length(),
                isPublicMediaStore = false
            )
        }
    }

    fun existsAndValid(context: Context, storedPath: String, minBytes: Long = 32L): Boolean {
        if (storedPath.isBlank()) return false
        return if (isContentUri(storedPath)) {
            runCatching {
                val uri = Uri.parse(storedPath)
                context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                    val len = afd.length
                    len < 0L || len >= minBytes
                } ?: false
            }.getOrDefault(false)
        } else {
            val file = File(storedPath)
            file.exists() && file.length() >= minBytes
        }
    }

    fun setMediaPlayerDataSource(context: Context, player: MediaPlayer, storedPath: String) {
        if (isContentUri(storedPath)) {
            player.setDataSource(context.applicationContext, Uri.parse(storedPath))
        } else {
            player.setDataSource(storedPath)
        }
    }

    fun extractDurationSecondsOrZero(context: Context, storedPath: String): Int {
        if (storedPath.isBlank()) return 0
        val retriever = MediaMetadataRetriever()
        return try {
            if (isContentUri(storedPath)) {
                retriever.setDataSource(context.applicationContext, Uri.parse(storedPath))
            } else {
                val file = File(storedPath)
                if (!file.exists() || file.length() <= 32L) return 0
                retriever.setDataSource(file.absolutePath)
            }
            val ms = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            if (ms > 0L) ((ms + 500L) / 1000L).toInt().coerceAtLeast(1) else 0
        } catch (_: Exception) {
            0
        } finally {
            runCatching { retriever.release() }
        }
    }

    fun deleteRecording(context: Context, storedPath: String): Boolean {
        if (storedPath.isBlank()) return false
        return runCatching {
            if (isContentUri(storedPath)) {
                context.applicationContext.contentResolver.delete(Uri.parse(storedPath), null, null) > 0
            } else {
                val file = File(storedPath)
                if (file.exists()) file.delete() else false
            }
        }.getOrDefault(false)
    }
}
