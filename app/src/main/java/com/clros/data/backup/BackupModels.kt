package com.clros.data.backup

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class BackupCategories(
    val callLogs: Boolean = true,
    val sipAccounts: Boolean = true,
    val appSettings: Boolean = true
) {
    val hasAnySelected: Boolean
        get() = callLogs || sipAccounts || appSettings

    fun summaryLabels(): List<String> = buildList {
        if (callLogs) add("Call logs")
        if (sipAccounts) add("SIP accounts")
        if (appSettings) add("App settings")
    }
}

enum class BackupRestoreMode {
    MERGE,
    REPLACE
}

data class BackupEnvelopeMetadata(
    val formatVersion: Int,
    val createdAtMillis: Long,
    val appVersion: String,
    val categories: BackupCategories,
    val callLogCount: Int,
    val sipAccountCount: Int,
    val hasAppSettings: Boolean
)

data class BackupCallLogItem(
    val number: String,
    val displayName: String? = null,
    val direction: String,
    val durationSeconds: Int,
    val statusLabel: String,
    val timestampMillis: Long,
    val accountSlot: Int,
    val isCdrImported: Boolean = false,
    val cdrUuid: String? = null
)

data class BackupSipAccountItem(
    val id: String,
    val displayName: String,
    val username: String,
    val authUsername: String = "",
    val password: String,
    val serverDomain: String,
    val serverPort: Int,
    val outboundProxy: String = "",
    val transport: String,
    val receiveIncomingCalls: Boolean = true,
    val keepAliveInBackground: Boolean = true,
    val isPaused: Boolean = false,
    val billingPasswordOverride: String? = null,
    val balanceConsent: String = "UNASKED",
    val mizuApiUrl: String = ""
)

data class BackupAudioCodecPref(
    val mimeType: String,
    val clockRate: Int,
    val channels: Int,
    val enabled: Boolean
)

data class BackupAppSettings(
    val callingMode: String? = null,
    val sipFeatureEnabled: Boolean? = null,
    val universalSipBalanceEnabled: Boolean? = null,
    val sipNotificationDisplayMode: String? = null,
    val hideSipUsernameInNotification: Boolean? = null,
    val showSimBalanceOnNotification: Boolean? = null,
    val includeSimPacksOnNotification: Boolean? = null,
    val autoRecordCalls: Boolean? = null,
    val noiseCancellationEnabled: Boolean? = null,
    val audioCodecs: List<BackupAudioCodecPref>? = null,
    val dialpadHeightScale: Float? = null,
    val dualSimCallButtonStyle: String? = null,
    val navigationBarStyle: String? = null,
    val recentCallsInfoStyle: String? = null,
    val incomingCallVibrationEnabled: Boolean? = null,
    val incomingCallVibrationStyle: String? = null,
    val callEventVibrationEnabled: Boolean? = null,
    val callEventVibrationStyle: String? = null,
    val themeMode: String? = null,
    val colorSource: String? = null,
    val customColorShade: String? = null,
    val floatingOverlayEnabled: Boolean? = null,
    val floatingOverlayStyle: String? = null,
    val floatingOverlayThemeMode: String? = null,
    val screenPrivacyLockEnabled: Boolean? = null,
    val diagnosticLoggingEnabled: Boolean? = null,
    val simBalanceConsent: String? = null,
    val simOperatorSelections: Map<String, String>? = null,
    val simBalanceModes: Map<String, String>? = null,
    val blockedNumbers: List<String>? = null,
    val spamNumbers: List<String>? = null,
    val callerIdAutoLookup: Boolean? = null,
    val callerIdSpamMode: String? = null,
    val callerIdCountryIso: String? = null
)

data class BackupPayload(
    val categories: BackupCategories,
    val callLogs: List<BackupCallLogItem> = emptyList(),
    val sipAccounts: List<BackupSipAccountItem> = emptyList(),
    val appSettings: BackupAppSettings? = null
)

data class BackupFileEntry(
    val uriString: String,
    val fileName: String,
    val displayPath: String,
    val sizeBytes: Long,
    val lastModifiedMillis: Long,
    val isFromCustomFolder: Boolean = false,
    val metadata: BackupEnvelopeMetadata? = null,
    val isCorruptOrUnsupported: Boolean = false
)

data class BackupLocationConfig(
    val customTreeUri: String? = null,
    val customFolderLabel: String? = null
) {
    val isCustomFolder: Boolean
        get() = !customTreeUri.isNullOrBlank()

    val displayLocation: String
        get() = if (isCustomFolder) {
            customFolderLabel?.takeIf { it.isNotBlank() } ?: BackupFileNameFormatter.DEFAULT_DISPLAY_FOLDER
        } else {
            BackupFileNameFormatter.DEFAULT_DISPLAY_FOLDER
        }
}

sealed interface BackupOpenResult {
    data class Success(
        val metadata: BackupEnvelopeMetadata,
        val payload: BackupPayload
    ) : BackupOpenResult

    data class Failure(val reason: String, val wrongPassword: Boolean = false) : BackupOpenResult
}

data class BackupRestoreSummary(
    val restoredCallLogs: Int = 0,
    val skippedDuplicateCallLogs: Int = 0,
    val restoredSipAccounts: Int = 0,
    val skippedSipAccounts: Int = 0,
    val restoredSettings: Boolean = false
)

data class BackupRestoreCandidate(
    val entry: BackupFileEntry,
    val metadata: BackupEnvelopeMetadata,
    val payload: BackupPayload
)

data class BackupUiState(
    val categories: BackupCategories = BackupCategories(),
    val baseNameInput: String = BackupFileNameFormatter.DEFAULT_BASE_NAME,
    val locationConfig: BackupLocationConfig = BackupLocationConfig(),
    val previousBackups: List<BackupFileEntry> = emptyList(),
    val isLoadingList: Boolean = false,
    val isBusy: Boolean = false,
    val customFolderWarning: String? = null,
    val showCreatePasswordDialog: Boolean = false,
    val pendingUnlockTarget: BackupFileEntry? = null,
    val unlockErrorMessage: String? = null,
    val pendingRestoreCandidate: BackupRestoreCandidate? = null,
    val pendingDeleteTarget: BackupFileEntry? = null,
    val errorMessage: String? = null
)

object BackupFileNameFormatter {
    const val DEFAULT_BASE_NAME = "clros_backup"
    const val BACKUP_EXTENSION = ".backup"
    const val DEFAULT_RELATIVE_PATH = "Documents/CLros Phone/Backup"
    const val DEFAULT_DISPLAY_FOLDER = "Documents/CLros Phone/Backup"

    fun sanitizeBaseName(raw: String?): String {
        val cleaned = raw.orEmpty()
            .trim()
            .removeSuffix(BACKUP_EXTENSION)
            .replace('/', '_')
            .replace('\\', '_')
            .replace("..", "_")
            .replace(Regex("[^A-Za-z0-9._\\- ]"), "_")
            .replace(Regex("\\s+"), "_")
            .replace(Regex("_+"), "_")
            .trim('.', '_', '-', ' ')
            .take(48)
        return cleaned.ifEmpty { DEFAULT_BASE_NAME }
    }

    fun formatTimestampedFileName(
        baseName: String?,
        timestampMillis: Long = System.currentTimeMillis()
    ): String {
        val safeBase = sanitizeBaseName(baseName)
        val datePart = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(timestampMillis))
        val timePart = SimpleDateFormat("HH-mm-ss", Locale.US).format(Date(timestampMillis))
        return "${safeBase}_${datePart}_${timePart}$BACKUP_EXTENSION"
    }

    fun ensureUniqueFileName(
        desiredFileName: String,
        existingNamesLower: Set<String>
    ): String {
        if (desiredFileName.lowercase(Locale.US) !in existingNamesLower) {
            return desiredFileName
        }
        val stem = desiredFileName.removeSuffix(BACKUP_EXTENSION)
        for (suffix in 1..99) {
            val candidate = "${stem}_$suffix$BACKUP_EXTENSION"
            if (candidate.lowercase(Locale.US) !in existingNamesLower) {
                return candidate
            }
        }
        return "${stem}_${System.currentTimeMillis() % 10000}$BACKUP_EXTENSION"
    }
}
