package com.example.telecom

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaMetadataRetriever
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.DocumentsContract
import android.provider.Settings
import androidx.core.content.ContextCompat
import java.io.File
import java.io.FileOutputStream

enum class OemRomFamily(
    val displayName: String,
    val backgroundPermissionLabel: String,
    val suggestedRecordingsFolderHint: String
) {
    COLOR_OS(
        displayName = "ColorOS (OPPO)",
        backgroundPermissionLabel = "Allow Background Activity & Auto-Launch",
        suggestedRecordingsFolderHint = "Recordings / Music / SoundRecorder (or exported ODialer files)"
    ),
    REALME_UI(
        displayName = "Realme UI",
        backgroundPermissionLabel = "Allow Background Activity & Auto-Launch",
        suggestedRecordingsFolderHint = "Recordings / Music / SoundRecorder (or exported ODialer files)"
    ),
    OXYGEN_OS(
        displayName = "OxygenOS (OnePlus)",
        backgroundPermissionLabel = "Allow Background Activity & Auto-Launch",
        suggestedRecordingsFolderHint = "Recordings / Music / SoundRecorder"
    ),
    HYPER_OS(
        displayName = "HyperOS / MIUI (Xiaomi)",
        backgroundPermissionLabel = "Enable Autostart & No Battery Restrictions",
        suggestedRecordingsFolderHint = "MIUI / sound_recorder / call_rec"
    ),
    ONE_UI(
        displayName = "One UI (Samsung)",
        backgroundPermissionLabel = "Set Battery to Unrestricted",
        suggestedRecordingsFolderHint = "Recordings / Call  or  Internal Storage / Call"
    ),
    STOCK(
        displayName = "Android",
        backgroundPermissionLabel = "Allow Unrestricted Battery Usage",
        suggestedRecordingsFolderHint = "Recordings / Call"
    )
}

enum class SimRecordAudioSource(
    val label: String,
    val subtitle: String
) {
    AUTO(
        label = "Auto (OEM Tuned)",
        subtitle = "Uses VOICE_CALL if system-permitted; otherwise selects best non-silenced path"
    ),
    VOICE_CALL(
        label = "Voice Call (Direct)",
        subtitle = "Native two-way line source (requires OEM/system grant; auto-falls back if blocked)"
    ),
    VOICE_RECOGNITION(
        label = "Voice Recognition (Low-AEC)",
        subtitle = "Best clarity on ColorOS, Realme UI & One UI without echo cancellation"
    ),
    VOICE_COMMUNICATION(
        label = "Voice Communication",
        subtitle = "Standard VoIP/call microphone pipeline (reliable on ColorOS)"
    ),
    MIC(
        label = "Microphone (Raw)",
        subtitle = "Direct device microphone capture"
    ),
    UNPROCESSED(
        label = "Unprocessed (Raw)",
        subtitle = "Raw microphone input without OEM voice cancellation"
    )
}

data class OemRecordingReadiness(
    val oemFamily: OemRomFamily = OemRomFamily.STOCK,
    val isDefaultDialer: Boolean = false,
    val hasMicPermission: Boolean = false,
    val isBatteryUnrestricted: Boolean = false,
    val isAccessibilityHelperEnabled: Boolean = false,
    val accessibilityHealth: AccessibilityHelperHealth = AccessibilityHelperHealth.DISABLED,
    val accessibilitySignals: AccessibilityHelperSignals = AccessibilityHelperSignals(),
    val hasPrivilegedVoiceCallGrant: Boolean = false
) {
    val allUserPermissionsReady: Boolean
        get() = isDefaultDialer && hasMicPermission && isBatteryUnrestricted && isAccessibilityHelperEnabled
}

data class ImportedOemRecording(
    val filePath: String,
    val callerNumber: String,
    val callerName: String?,
    val durationSeconds: Int,
    val fileSizeBytes: Long,
    val createdAtMillis: Long,
    val sourceLabel: String
)

/**
 * Manufacturer-aware SIM call recording helper covering ColorOS (OPPO), Realme UI, OxygenOS,
 * HyperOS / MIUI (Xiaomi / Redmi / POCO), One UI (Samsung), and stock Android.
 */
object OemRecordingHelper {

    private const val PERMISSION_CAPTURE_AUDIO_OUTPUT = "android.permission.CAPTURE_AUDIO_OUTPUT"

    fun detectRomFamily(): OemRomFamily {
        val manufacturer = Build.MANUFACTURER.orEmpty().lowercase()
        val brand = Build.BRAND.orEmpty().lowercase()
        val display = Build.DISPLAY.orEmpty().lowercase()

        val hasOplusProp = readSystemProperty("ro.build.version.oplusrom").isNotBlank() ||
            readSystemProperty("ro.build.version.opporom").isNotBlank()
        val hasMiuiProp = readSystemProperty("ro.miui.ui.version.name").isNotBlank() ||
            readSystemProperty("ro.mi.os.version.name").isNotBlank()
        val hasOneUiProp = readSystemProperty("ro.build.version.oneui").isNotBlank()

        return when {
            manufacturer.contains("realme") || brand.contains("realme") -> OemRomFamily.REALME_UI
            manufacturer.contains("oneplus") || brand.contains("oneplus") -> OemRomFamily.OXYGEN_OS
            manufacturer.contains("oppo") || brand.contains("oppo") || hasOplusProp -> OemRomFamily.COLOR_OS
            manufacturer.contains("xiaomi") || brand.contains("xiaomi") ||
                brand.contains("redmi") || brand.contains("poco") || hasMiuiProp -> OemRomFamily.HYPER_OS
            manufacturer.contains("samsung") || brand.contains("samsung") ||
                hasOneUiProp || display.contains("oneui") -> OemRomFamily.ONE_UI
            else -> OemRomFamily.STOCK
        }
    }

    fun readReadiness(context: Context): OemRecordingReadiness {
        val appContext = context.applicationContext
        val rom = detectRomFamily()
        val defaultDialer = TelecomHelper.isDefaultDialer(appContext)
        val micGranted = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        val powerManager = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val batteryUnrestricted = runCatching {
            powerManager?.isIgnoringBatteryOptimizations(appContext.packageName) == true
        }.getOrDefault(false)
        val accessibilityCheck = CallRecordingAccessibilityService.checkHealth(appContext)
        val privilegedAudio = hasPrivilegedVoiceCallGrant(appContext)

        return OemRecordingReadiness(
            oemFamily = rom,
            isDefaultDialer = defaultDialer,
            hasMicPermission = micGranted,
            isBatteryUnrestricted = batteryUnrestricted,
            isAccessibilityHelperEnabled = accessibilityCheck.isOperational,
            accessibilityHealth = accessibilityCheck.health,
            accessibilitySignals = accessibilityCheck.signals,
            hasPrivilegedVoiceCallGrant = privilegedAudio
        )
    }

    fun hasPrivilegedVoiceCallGrant(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context.applicationContext,
            PERMISSION_CAPTURE_AUDIO_OUTPUT
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Returns the manufacturer-tuned prioritized list of [MediaRecorder.AudioSource] values.
     * - When [hasPrivilegedVoiceCallGrant] is true, `VOICE_CALL` is attempted first.
     * - When [hasAccessibilityHelper] is true, `VOICE_RECOGNITION` is always prioritized first
     *   across all ROM families to satisfy Android 10–17's `AudioPolicyService` concurrent-capture
     *   exemption for Accessibility Services during active cellular calls.
     */
    fun preferredAudioSources(
        romFamily: OemRomFamily,
        selectedSource: SimRecordAudioSource,
        hasPrivilegedVoiceCallGrant: Boolean = false,
        hasAccessibilityHelper: Boolean = false
    ): List<Int> {
        val unprivilegedChain = if (hasAccessibilityHelper) {
            listOf(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                MediaRecorder.AudioSource.MIC,
                MediaRecorder.AudioSource.UNPROCESSED
            )
        } else {
            when (romFamily) {
                OemRomFamily.COLOR_OS,
                OemRomFamily.REALME_UI,
                OemRomFamily.OXYGEN_OS -> listOf(
                    MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    MediaRecorder.AudioSource.MIC,
                    MediaRecorder.AudioSource.UNPROCESSED
                )

                OemRomFamily.HYPER_OS -> listOf(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                    MediaRecorder.AudioSource.MIC,
                    MediaRecorder.AudioSource.UNPROCESSED
                )

                OemRomFamily.ONE_UI -> listOf(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                    MediaRecorder.AudioSource.MIC,
                    MediaRecorder.AudioSource.UNPROCESSED
                )

                OemRomFamily.STOCK -> listOf(
                    MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    MediaRecorder.AudioSource.MIC,
                    MediaRecorder.AudioSource.UNPROCESSED
                )
            }
        }

        val oemAutoChain = if (hasPrivilegedVoiceCallGrant) {
            val privileged = if (romFamily == OemRomFamily.ONE_UI) {
                listOf(MediaRecorder.AudioSource.VOICE_CALL)
            } else {
                listOf(
                    MediaRecorder.AudioSource.VOICE_CALL,
                    MediaRecorder.AudioSource.VOICE_DOWNLINK
                )
            }
            privileged + unprivilegedChain
        } else {
            unprivilegedChain
        }

        val pinned = when (selectedSource) {
            SimRecordAudioSource.AUTO -> return oemAutoChain
            SimRecordAudioSource.VOICE_CALL -> MediaRecorder.AudioSource.VOICE_CALL
            SimRecordAudioSource.VOICE_RECOGNITION -> MediaRecorder.AudioSource.VOICE_RECOGNITION
            SimRecordAudioSource.VOICE_COMMUNICATION -> MediaRecorder.AudioSource.VOICE_COMMUNICATION
            SimRecordAudioSource.MIC -> MediaRecorder.AudioSource.MIC
            SimRecordAudioSource.UNPROCESSED -> MediaRecorder.AudioSource.UNPROCESSED
        }

        return (listOf(pinned) + unprivilegedChain).distinct()
    }

    fun isDirectLineSource(source: Int): Boolean {
        return source == MediaRecorder.AudioSource.VOICE_CALL ||
            source == MediaRecorder.AudioSource.VOICE_DOWNLINK
    }

    fun audioSourceLabel(source: Int): String {
        return when (source) {
            MediaRecorder.AudioSource.VOICE_CALL -> "Direct Voice Call"
            MediaRecorder.AudioSource.VOICE_DOWNLINK -> "Voice Downlink"
            MediaRecorder.AudioSource.VOICE_RECOGNITION -> "Voice Recognition (Low-AEC)"
            MediaRecorder.AudioSource.VOICE_COMMUNICATION -> "Voice Communication"
            MediaRecorder.AudioSource.MIC -> "Device Microphone"
            MediaRecorder.AudioSource.UNPROCESSED -> "Unprocessed (Raw)"
            MediaRecorder.AudioSource.DEFAULT -> "Default Microphone"
            else -> "Voice Source $source"
        }
    }

    fun compactAudioSourceLabel(source: Int): String {
        return when (source) {
            MediaRecorder.AudioSource.VOICE_CALL -> "Direct Line"
            MediaRecorder.AudioSource.VOICE_DOWNLINK -> "Downlink"
            MediaRecorder.AudioSource.VOICE_COMMUNICATION -> "Voice Comm"
            MediaRecorder.AudioSource.MIC -> "Mic"
            MediaRecorder.AudioSource.VOICE_RECOGNITION -> "Voice Rec"
            MediaRecorder.AudioSource.UNPROCESSED -> "Raw Mic"
            MediaRecorder.AudioSource.DEFAULT -> "Default Mic"
            else -> "Mic"
        }
    }

    /**
     * Opens the manufacturer's built-in Autostart / Background Activity / Battery exemption screen
     * for ColorOS, Realme UI, OxygenOS, HyperOS/MIUI, or One UI, with safe fallback to Android
     * App Details so it never crashes on any ROM build.
     */
    fun openOemBackgroundPermissions(context: Context): Boolean {
        val rom = detectRomFamily()
        val pkg = context.packageName

        val candidateIntents = buildList {
            when (rom) {
                OemRomFamily.COLOR_OS,
                OemRomFamily.REALME_UI,
                OemRomFamily.OXYGEN_OS -> {
                    add(
                        Intent().setComponent(
                            ComponentName(
                                "com.oplus.battery",
                                "com.oplus.powermanager.fuelgaue.PowerUsageModelActivity"
                            )
                        )
                    )
                    add(
                        Intent().setComponent(
                            ComponentName(
                                "com.coloros.safecenter",
                                "com.coloros.safecenter.permission.startup.StartupAppListActivity"
                            )
                        )
                    )
                    add(
                        Intent().setComponent(
                            ComponentName(
                                "com.coloros.safecenter",
                                "com.coloros.safecenter.startupapp.StartupAppListActivity"
                            )
                        )
                    )
                    add(
                        Intent().setComponent(
                            ComponentName(
                                "com.oplus.safecenter",
                                "com.oplus.safecenter.startupapp.StartupAppListActivity"
                            )
                        )
                    )
                }

                OemRomFamily.HYPER_OS -> {
                    add(
                        Intent().setComponent(
                            ComponentName(
                                "com.miui.securitycenter",
                                "com.miui.permcenter.autostart.AutoStartManagementActivity"
                            )
                        )
                    )
                    add(
                        Intent("miui.intent.action.OP_AUTO_START").addCategory(Intent.CATEGORY_DEFAULT)
                    )
                }

                OemRomFamily.ONE_UI -> {
                    add(
                        Intent().setComponent(
                            ComponentName(
                                "com.samsung.android.lool",
                                "com.samsung.android.sm.battery.ui.BatteryActivity"
                            )
                        )
                    )
                    add(
                        Intent().setComponent(
                            ComponentName(
                                "com.samsung.android.sm",
                                "com.samsung.android.sm.ui.battery.BatteryActivity"
                            )
                        )
                    )
                }

                OemRomFamily.STOCK -> Unit
            }

            add(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:$pkg")
                )
            )
        }

        for (intent in candidateIntents) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val launched = runCatching {
                context.startActivity(intent)
                true
            }.getOrDefault(false)
            if (launched) return true
        }
        return false
    }

    /**
     * Imports OEM-created call recording files (e.g., One UI `Recordings/Call`, HyperOS
     * `MIUI/sound_recorder/call_rec`, or user-exported ODialer files) from a Storage Access
     * Framework tree URI granted by the user. Uses zero broad storage permissions.
     */
    fun importRecordingsFromFolder(
        context: Context,
        treeUri: Uri,
        existingPaths: Set<String>
    ): List<ImportedOemRecording> {
        val appContext = context.applicationContext
        val resolver = appContext.contentResolver
        val romLabel = "${detectRomFamily().displayName.substringBefore(" ")} Rec"
        val recDir = File(appContext.filesDir, "recordings").apply { mkdirs() }
        val existingNames = existingPaths.map { File(it).name }.toHashSet()

        val parentDocId = runCatching {
            DocumentsContract.getTreeDocumentId(treeUri)
        }.getOrNull() ?: return emptyList()

        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )

        val audioExtensions = setOf("awb", "m4a", "mp3", "wav", "amr", "aac", "ogg", "3gp", "opus")
        val imported = mutableListOf<ImportedOemRecording>()

        runCatching {
            resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val sizeIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_SIZE)
                val modIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

                var count = 0
                while (cursor.moveToNext() && count < 60) {
                    val docId = cursor.getString(idIdx) ?: continue
                    val displayName = cursor.getString(nameIdx)?.trim().orEmpty()
                    val mime = cursor.getString(mimeIdx).orEmpty()
                    val size = cursor.getLong(sizeIdx)
                    val lastMod = cursor.getLong(modIdx).takeIf { it > 0L } ?: System.currentTimeMillis()

                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) continue
                    val ext = displayName.substringAfterLast('.', "").lowercase()
                    if (!mime.startsWith("audio/") && ext !in audioExtensions) continue
                    if (size in 1L..512L) continue

                    val sanitizedName = "oem_${lastMod}_${displayName.replace(Regex("[^A-Za-z0-9._-]"), "_")}"
                    if (sanitizedName in existingNames) continue

                    val destFile = File(recDir, sanitizedName)
                    if (destFile.exists() && destFile.length() > 512L) {
                        existingNames.add(sanitizedName)
                        continue
                    }

                    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                    val copied = runCatching {
                        resolver.openInputStream(docUri)?.use { input ->
                            FileOutputStream(destFile).use { output ->
                                input.copyTo(output)
                            }
                        }
                        destFile.exists() && destFile.length() > 512L
                    }.getOrDefault(false)

                    if (!copied) {
                        runCatching { if (destFile.exists()) destFile.delete() }
                        continue
                    }

                    val durationSec = extractAudioDurationSeconds(destFile)
                    val (parsedNumber, parsedName) = parseCallerMetadataFromFilename(displayName)

                    imported.add(
                        ImportedOemRecording(
                            filePath = destFile.absolutePath,
                            callerNumber = parsedNumber,
                            callerName = parsedName,
                            durationSeconds = durationSec,
                            fileSizeBytes = destFile.length(),
                            createdAtMillis = lastMod,
                            sourceLabel = romLabel
                        )
                    )
                    existingNames.add(sanitizedName)
                    count++
                }
            }
        }

        return imported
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

    private fun extractAudioDurationSeconds(file: File): Int {
        return extractAudioDurationSecondsOrZero(file).coerceAtLeast(1)
    }

    private fun parseCallerMetadataFromFilename(filename: String): Pair<String, String?> {
        val base = filename.substringBeforeLast('.').trim()
        // Extract longest phone-like digit sequence (5..15 digits)
        val digitMatches = Regex("\\+?\\d[\\d\\s\\-]{4,16}\\d").findAll(base).toList()
        val bestPhone = digitMatches
            .map { it.value.replace(Regex("[\\s\\-]"), "") }
            .firstOrNull { candidate ->
                val digits = candidate.filter { it.isDigit() }
                // Avoid pure 8-digit date stamps like 20261124 if another phone exists
                digits.length in 5..15 && !(digits.length == 8 && digits.startsWith("20"))
            }
            ?: digitMatches.firstOrNull()?.value?.replace(Regex("[\\s\\-]"), "")
            ?: base.take(18)

        val cleanedLabel = base
            .replace(Regex("^(Call recording|Call|Record|Rec)[\\s_\\-]+", RegexOption.IGNORE_CASE), "")
            .replace(Regex("[_\\-]?\\d{6,14}.*$"), "")
            .replace('_', ' ')
            .trim()
            .takeIf { it.isNotBlank() && it.any { ch -> ch.isLetter() } }

        return bestPhone to cleanedLabel
    }

    private fun readSystemProperty(key: String): String {
        return runCatching {
            val clazz = Class.forName("android.os.SystemProperties")
            val getMethod = clazz.getMethod("get", String::class.java, String::class.java)
            (getMethod.invoke(null, key, "") as? String).orEmpty().trim()
        }.getOrDefault("")
    }
}
