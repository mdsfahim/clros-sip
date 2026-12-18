package com.clros.data.backup

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.ContextCompat
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.util.Locale

sealed interface BackupWriteResult {
    data class Success(val entry: BackupFileEntry) : BackupWriteResult
    data object LegacyStoragePermissionRequired : BackupWriteResult
    data class CustomFolderUnavailable(val reason: String) : BackupWriteResult
    data class Failure(val reason: String) : BackupWriteResult
}

sealed interface BackupListResult {
    data class Success(
        val entries: List<BackupFileEntry>,
        val customFolderWarning: String? = null
    ) : BackupListResult
}

/**
 * Handles scoped reading/writing of `.backup` files in:
 * 1. User-chosen SAF folder (`ACTION_OPEN_DOCUMENT_TREE`), or
 * 2. Default system storage `Documents/CLros Phone/Backup` (`MediaStore` on API 29+, public
 *    `Documents` folder on API 26–28), plus
 * 3. Any `.backup` URI picked manually via Android's document picker.
 */
object BackupStorageGateway {

    private const val BACKUP_MIME_TYPE = "application/octet-stream"
    private const val READ_BUFFER_BYTES = 8192

    fun hasLegacyDefaultStoragePermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_EXTERNAL_STORAGE
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun resolveTreeFolderLabel(context: Context, treeUri: Uri): String {
        val docId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull().orEmpty()
        val displayName = runCatching {
            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
            context.contentResolver.query(
                docUri,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0)?.trim() else null
            }
        }.getOrNull()

        if (!displayName.isNullOrBlank()) return displayName
        if (docId.contains(':')) {
            val tail = docId.substringAfter(':').trim('/')
            if (tail.isNotEmpty()) return tail
        }
        return treeUri.lastPathSegment?.substringAfter(':')?.ifBlank { null } ?: "Selected folder"
    }

    fun writeBackup(
        context: Context,
        location: BackupLocationConfig,
        desiredFileName: String,
        encodedEnvelope: String
    ): BackupWriteResult {
        val bytes = encodedEnvelope.toByteArray(StandardCharsets.UTF_8)
        if (bytes.size > BackupCryptoCodec.MAX_BACKUP_FILE_BYTES) {
            return BackupWriteResult.Failure("Backup archive exceeds 32 MB safety limit")
        }

        val customTreeRaw = location.customTreeUri
        if (!customTreeRaw.isNullOrBlank()) {
            val treeUri = runCatching { Uri.parse(customTreeRaw) }.getOrNull()
                ?: return BackupWriteResult.CustomFolderUnavailable("Selected folder link is invalid")
            return writeToSafTree(
                context = context,
                treeUri = treeUri,
                folderLabel = location.displayLocation,
                desiredFileName = desiredFileName,
                bytes = bytes,
                encodedEnvelope = encodedEnvelope
            )
        }

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            writeToMediaStoreDefault(context, desiredFileName, bytes, encodedEnvelope)
        } else {
            writeToLegacyDefault(context, desiredFileName, bytes, encodedEnvelope)
        }
    }

    fun listPreviousBackups(
        context: Context,
        location: BackupLocationConfig
    ): BackupListResult {
        val customTreeRaw = location.customTreeUri
        if (!customTreeRaw.isNullOrBlank()) {
            val treeUri = runCatching { Uri.parse(customTreeRaw) }.getOrNull()
            if (treeUri != null) {
                val safEntries = runCatching {
                    listSafTreeBackups(context, treeUri, location.displayLocation)
                }
                if (safEntries.isSuccess) {
                    return BackupListResult.Success(
                        entries = safEntries.getOrDefault(emptyList())
                            .sortedByDescending { it.lastModifiedMillis }
                    )
                }
                val fallbackDefault = listDefaultBackups(context)
                return BackupListResult.Success(
                    entries = fallbackDefault.sortedByDescending { it.lastModifiedMillis },
                    customFolderWarning = "Could not access selected folder. Showing default backups or re-pick folder."
                )
            }
        }

        return BackupListResult.Success(
            entries = listDefaultBackups(context).sortedByDescending { it.lastModifiedMillis }
        )
    }

    fun readBackupFileText(
        context: Context,
        uriString: String
    ): Result<String> {
        val uri = runCatching { Uri.parse(uriString) }.getOrNull()
            ?: return Result.failure(IllegalArgumentException("Invalid backup file URI"))

        return runCatching {
            if (uri.scheme.equals("file", ignoreCase = true)) {
                val filePath = uri.path.orEmpty()
                val file = File(filePath)
                if (!file.exists() || !file.canRead()) {
                    throw IllegalStateException("Backup file is missing or unreadable")
                }
                if (file.length() > BackupCryptoCodec.MAX_BACKUP_FILE_BYTES) {
                    throw IllegalStateException("Backup file exceeds 32 MB safety limit")
                }
                file.readText(StandardCharsets.UTF_8)
            } else {
                val resolver = context.contentResolver
                val sizeHint = queryDisplayNameAndSize(context, uri).second
                if (sizeHint > BackupCryptoCodec.MAX_BACKUP_FILE_BYTES) {
                    throw IllegalStateException("Backup file exceeds 32 MB safety limit")
                }
                resolver.openInputStream(uri)?.use { input ->
                    readBoundedUtf8(input, BackupCryptoCodec.MAX_BACKUP_FILE_BYTES)
                } ?: throw IllegalStateException("Unable to open backup file")
            }
        }
    }

    fun inspectPickedBackupEntry(
        context: Context,
        uri: Uri
    ): BackupFileEntry {
        val (displayName, sizeBytes) = queryDisplayNameAndSize(context, uri)
        val safeName = displayName.ifBlank {
            uri.lastPathSegment?.substringAfterLast('/') ?: "selected.backup"
        }
        val rawText = readBackupFileText(context, uri.toString()).getOrNull()
        val meta = rawText?.let { BackupCryptoCodec.parseEnvelopeMetadata(it) }
        val resolvedSize = when {
            sizeBytes > 0L -> sizeBytes
            rawText != null -> rawText.toByteArray(StandardCharsets.UTF_8).size.toLong()
            else -> 0L
        }
        return BackupFileEntry(
            uriString = uri.toString(),
            fileName = safeName,
            displayPath = safeName,
            sizeBytes = resolvedSize,
            lastModifiedMillis = meta?.createdAtMillis ?: System.currentTimeMillis(),
            isFromCustomFolder = true,
            metadata = meta,
            isCorruptOrUnsupported = (rawText == null || meta == null)
        )
    }

    fun deleteBackupEntry(
        context: Context,
        entry: BackupFileEntry
    ): Boolean {
        val uri = runCatching { Uri.parse(entry.uriString) }.getOrNull() ?: return false
        return runCatching {
            when {
                uri.scheme.equals("file", ignoreCase = true) -> {
                    val file = File(uri.path.orEmpty())
                    file.exists() && file.delete()
                }
                DocumentsContract.isDocumentUri(context, uri) -> {
                    DocumentsContract.deleteDocument(context.contentResolver, uri)
                }
                else -> {
                    context.contentResolver.delete(uri, null, null) > 0
                }
            }
        }.getOrDefault(false)
    }

    private fun writeToMediaStoreDefault(
        context: Context,
        desiredFileName: String,
        bytes: ByteArray,
        encodedEnvelope: String
    ): BackupWriteResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return BackupWriteResult.Failure("MediaStore backup requires Android 10+")
        }
        val existingNames = listMediaStoreDefaultBackups(context)
            .mapTo(HashSet()) { it.fileName.lowercase(Locale.US) }
        val uniqueName = BackupFileNameFormatter.ensureUniqueFileName(desiredFileName, existingNames)

        val resolver = context.contentResolver
        val collection = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, uniqueName)
            put(MediaStore.MediaColumns.MIME_TYPE, BACKUP_MIME_TYPE)
            put(MediaStore.MediaColumns.RELATIVE_PATH, BackupFileNameFormatter.DEFAULT_RELATIVE_PATH)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }

        val itemUri = runCatching { resolver.insert(collection, values) }.getOrElse { err ->
            return BackupWriteResult.Failure(err.message ?: "Unable to create backup file in Documents")
        } ?: return BackupWriteResult.Failure("Unable to create backup file in Documents")

        return try {
            resolver.openOutputStream(itemUri, "w")?.use { out ->
                out.write(bytes)
                out.flush()
            } ?: error("Failed to open output stream for backup file")

            val commitValues = ContentValues().apply {
                put(MediaStore.MediaColumns.IS_PENDING, 0)
            }
            resolver.update(itemUri, commitValues, null, null)

            val meta = BackupCryptoCodec.parseEnvelopeMetadata(encodedEnvelope)
            BackupWriteResult.Success(
                BackupFileEntry(
                    uriString = itemUri.toString(),
                    fileName = uniqueName,
                    displayPath = "${BackupFileNameFormatter.DEFAULT_DISPLAY_FOLDER}/$uniqueName",
                    sizeBytes = bytes.size.toLong(),
                    lastModifiedMillis = meta?.createdAtMillis ?: System.currentTimeMillis(),
                    isFromCustomFolder = false,
                    metadata = meta
                )
            )
        } catch (t: Throwable) {
            runCatching { resolver.delete(itemUri, null, null) }
            BackupWriteResult.Failure(t.message ?: "Failed saving backup file")
        }
    }

    @Suppress("DEPRECATION")
    private fun writeToLegacyDefault(
        context: Context,
        desiredFileName: String,
        bytes: ByteArray,
        encodedEnvelope: String
    ): BackupWriteResult {
        if (!hasLegacyDefaultStoragePermission(context)) {
            return BackupWriteResult.LegacyStoragePermissionRequired
        }
        val docsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
        val backupDir = File(File(docsDir, "CLros Phone"), "Backup")
        if (!backupDir.exists() && !backupDir.mkdirs()) {
            return BackupWriteResult.Failure("Could not create ${BackupFileNameFormatter.DEFAULT_DISPLAY_FOLDER}")
        }
        val existingNames = backupDir.listFiles()
            ?.mapTo(HashSet()) { it.name.lowercase(Locale.US) }
            ?: emptySet()
        val uniqueName = BackupFileNameFormatter.ensureUniqueFileName(desiredFileName, existingNames)
        val targetFile = File(backupDir, uniqueName)

        return try {
            FileOutputStream(targetFile).use { out ->
                out.write(bytes)
                out.flush()
            }
            val meta = BackupCryptoCodec.parseEnvelopeMetadata(encodedEnvelope)
            BackupWriteResult.Success(
                BackupFileEntry(
                    uriString = Uri.fromFile(targetFile).toString(),
                    fileName = uniqueName,
                    displayPath = "${BackupFileNameFormatter.DEFAULT_DISPLAY_FOLDER}/$uniqueName",
                    sizeBytes = bytes.size.toLong(),
                    lastModifiedMillis = targetFile.lastModified().takeIf { it > 0L }
                        ?: meta?.createdAtMillis
                        ?: System.currentTimeMillis(),
                    isFromCustomFolder = false,
                    metadata = meta
                )
            )
        } catch (t: Throwable) {
            runCatching { if (targetFile.exists()) targetFile.delete() }
            BackupWriteResult.Failure(t.message ?: "Failed saving backup file")
        }
    }

    private fun writeToSafTree(
        context: Context,
        treeUri: Uri,
        folderLabel: String,
        desiredFileName: String,
        bytes: ByteArray,
        encodedEnvelope: String
    ): BackupWriteResult {
        val resolver = context.contentResolver
        val treeDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
            ?: return BackupWriteResult.CustomFolderUnavailable("Selected folder link is no longer valid")
        val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)

        val existingNames = runCatching {
            listSafTreeBackups(context, treeUri, folderLabel)
                .mapTo(HashSet()) { it.fileName.lowercase(Locale.US) }
        }.getOrElse {
            return BackupWriteResult.CustomFolderUnavailable(
                "Permission to '$folderLabel' expired or folder was removed"
            )
        }
        val uniqueName = BackupFileNameFormatter.ensureUniqueFileName(desiredFileName, existingNames)

        val createdUri = runCatching {
            DocumentsContract.createDocument(resolver, parentDocUri, BACKUP_MIME_TYPE, uniqueName)
        }.getOrElse { err ->
            return BackupWriteResult.CustomFolderUnavailable(
                err.message ?: "Cannot write to '$folderLabel'"
            )
        } ?: return BackupWriteResult.CustomFolderUnavailable("Cannot create file inside '$folderLabel'")

        return try {
            resolver.openOutputStream(createdUri, "wt")?.use { out ->
                out.write(bytes)
                out.flush()
            } ?: error("Failed to open output stream in selected folder")

            val actualName = queryDisplayNameAndSize(context, createdUri).first.ifBlank { uniqueName }
            val meta = BackupCryptoCodec.parseEnvelopeMetadata(encodedEnvelope)
            BackupWriteResult.Success(
                BackupFileEntry(
                    uriString = createdUri.toString(),
                    fileName = actualName,
                    displayPath = "$folderLabel/$actualName",
                    sizeBytes = bytes.size.toLong(),
                    lastModifiedMillis = meta?.createdAtMillis ?: System.currentTimeMillis(),
                    isFromCustomFolder = true,
                    metadata = meta
                )
            )
        } catch (t: Throwable) {
            runCatching { DocumentsContract.deleteDocument(resolver, createdUri) }
            BackupWriteResult.Failure(t.message ?: "Failed writing backup to selected folder")
        }
    }

    private fun listDefaultBackups(context: Context): List<BackupFileEntry> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            listMediaStoreDefaultBackups(context)
        } else {
            listLegacyDefaultBackups(context)
        }
    }

    private fun listMediaStoreDefaultBackups(context: Context): List<BackupFileEntry> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return emptyList()
        val resolver = context.contentResolver
        val collection = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DATE_MODIFIED,
            MediaStore.MediaColumns.RELATIVE_PATH
        )
        val selection = "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ? AND ${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?"
        val selectionArgs = arrayOf("${BackupFileNameFormatter.DEFAULT_RELATIVE_PATH}%", "%.backup")
        val results = mutableListOf<BackupFileEntry>()

        runCatching {
            resolver.query(
                collection,
                projection,
                selection,
                selectionArgs,
                "${MediaStore.MediaColumns.DATE_MODIFIED} DESC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val nameIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
                val dateIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED)
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idIdx)
                    val name = cursor.getString(nameIdx).orEmpty().trim()
                    if (!name.endsWith(BackupFileNameFormatter.BACKUP_EXTENSION, ignoreCase = true)) continue
                    val size = cursor.getLong(sizeIdx).coerceAtLeast(0L)
                    val modMillis = cursor.getLong(dateIdx).coerceAtLeast(0L) * 1000L
                    val itemUri = ContentUris.withAppendedId(collection, id)
                    val rawText = readBackupFileText(context, itemUri.toString()).getOrNull()
                    val meta = rawText?.let { BackupCryptoCodec.parseEnvelopeMetadata(it) }
                    results.add(
                        BackupFileEntry(
                            uriString = itemUri.toString(),
                            fileName = name,
                            displayPath = "${BackupFileNameFormatter.DEFAULT_DISPLAY_FOLDER}/$name",
                            sizeBytes = size,
                            lastModifiedMillis = meta?.createdAtMillis ?: modMillis,
                            isFromCustomFolder = false,
                            metadata = meta,
                            isCorruptOrUnsupported = (size > BackupCryptoCodec.MAX_BACKUP_FILE_BYTES) || (rawText != null && meta == null)
                        )
                    )
                }
            }
        }
        return results
    }

    @Suppress("DEPRECATION")
    private fun listLegacyDefaultBackups(context: Context): List<BackupFileEntry> {
        if (!hasLegacyDefaultStoragePermission(context)) return emptyList()
        val docsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
        val backupDir = File(File(docsDir, "CLros Phone"), "Backup")
        if (!backupDir.exists() || !backupDir.isDirectory) return emptyList()
        val files = backupDir.listFiles { file ->
            file.isFile && file.name.endsWith(BackupFileNameFormatter.BACKUP_EXTENSION, ignoreCase = true)
        } ?: return emptyList()

        return files.map { file ->
            val rawText = if (file.length() <= BackupCryptoCodec.MAX_BACKUP_FILE_BYTES) {
                runCatching { file.readText(StandardCharsets.UTF_8) }.getOrNull()
            } else {
                null
            }
            val meta = rawText?.let { BackupCryptoCodec.parseEnvelopeMetadata(it) }
            BackupFileEntry(
                uriString = Uri.fromFile(file).toString(),
                fileName = file.name,
                displayPath = "${BackupFileNameFormatter.DEFAULT_DISPLAY_FOLDER}/${file.name}",
                sizeBytes = file.length().coerceAtLeast(0L),
                lastModifiedMillis = meta?.createdAtMillis ?: file.lastModified().coerceAtLeast(0L),
                isFromCustomFolder = false,
                metadata = meta,
                isCorruptOrUnsupported = (file.length() > BackupCryptoCodec.MAX_BACKUP_FILE_BYTES) || (rawText != null && meta == null)
            )
        }
    }

    private fun listSafTreeBackups(
        context: Context,
        treeUri: Uri,
        folderLabel: String
    ): List<BackupFileEntry> {
        val resolver = context.contentResolver
        val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        )
        val results = mutableListOf<BackupFileEntry>()
        resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
            val modIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
            val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)

            while (cursor.moveToNext()) {
                val docId = if (idIdx >= 0) cursor.getString(idIdx).orEmpty() else ""
                val name = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty().trim() else ""
                val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx).orEmpty() else ""
                if (docId.isEmpty() || mime == DocumentsContract.Document.MIME_TYPE_DIR) continue
                if (!name.endsWith(BackupFileNameFormatter.BACKUP_EXTENSION, ignoreCase = true)) continue

                val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                val size = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) cursor.getLong(sizeIdx).coerceAtLeast(0L) else 0L
                val modMillis = if (modIdx >= 0 && !cursor.isNull(modIdx)) cursor.getLong(modIdx).coerceAtLeast(0L) else 0L
                val rawText = readBackupFileText(context, docUri.toString()).getOrNull()
                val meta = rawText?.let { BackupCryptoCodec.parseEnvelopeMetadata(it) }
                results.add(
                    BackupFileEntry(
                        uriString = docUri.toString(),
                        fileName = name,
                        displayPath = "$folderLabel/$name",
                        sizeBytes = size,
                        lastModifiedMillis = meta?.createdAtMillis ?: modMillis,
                        isFromCustomFolder = true,
                        metadata = meta,
                        isCorruptOrUnsupported = (size > BackupCryptoCodec.MAX_BACKUP_FILE_BYTES) || (rawText != null && meta == null)
                    )
                )
            }
        }
        return results
    }

    private fun queryDisplayNameAndSize(context: Context, uri: Uri): Pair<String, Long> {
        var name = ""
        var size = 0L
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                        name = cursor.getString(nameIdx).orEmpty().trim()
                    }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        size = cursor.getLong(sizeIdx).coerceAtLeast(0L)
                    }
                }
            }
        }
        return name to size
    }

    private fun readBoundedUtf8(input: java.io.InputStream, maxBytes: Int): String {
        val buffer = ByteArray(READ_BUFFER_BYTES)
        val out = ByteArrayOutputStream()
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            total += read
            if (total > maxBytes) {
                throw IllegalStateException("Backup file exceeds 32 MB safety limit")
            }
            out.write(buffer, 0, read)
        }
        return String(out.toByteArray(), StandardCharsets.UTF_8)
    }
}
