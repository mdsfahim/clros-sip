package com.clros.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class CallDirection {
    OUTGOING,
    INCOMING,
    MISSED
}

@Entity(tableName = "call_logs")
data class CallLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val number: String,
    val displayName: String? = null,
    val direction: String = CallDirection.OUTGOING.name,
    val durationSeconds: Int = 0,
    val statusLabel: String = "Outgoing",
    val timestampMillis: Long = System.currentTimeMillis(),
    val accountSlot: Int = 1,
    val isCdrImported: Boolean = false,
    val cdrUuid: String? = null
) {
    val callDirection: CallDirection
        get() = CallDirection.entries.firstOrNull { it.name == direction }
            ?: CallDirection.OUTGOING
}

@Entity(tableName = "local_contacts")
data class LocalContactEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val phoneNumber: String,
    val isFavorite: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "call_recordings")
data class CallRecordingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val filePath: String,
    val callerNumber: String,
    val callerName: String? = null,
    val accountSlot: Int = 1,
    val accountLabel: String = "",
    val direction: String = CallDirection.OUTGOING.name,
    val durationSeconds: Int = 0,
    val fileSizeBytes: Long = 0L,
    val createdAtMillis: Long = System.currentTimeMillis()
) {
    val title: String
        get() = callerName?.takeIf { it.isNotBlank() } ?: callerNumber.ifBlank { "Unknown" }

    val callDirection: CallDirection
        get() = CallDirection.entries.firstOrNull { it.name == direction }
            ?: CallDirection.OUTGOING
}

@Entity(tableName = "call_notes")
data class CallNoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val callLogId: Long? = null,
    val number: String,
    val displayName: String? = null,
    val noteText: String,
    val callTimestampMillis: Long = System.currentTimeMillis(),
    val direction: String = CallDirection.OUTGOING.name,
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "scheduled_calls")
data class ScheduledCallEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val number: String,
    val displayName: String? = null,
    val note: String = "",
    val scheduledAtMillis: Long,
    val reminderOffsetsCsv: String = "10",
    val isCompleted: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis()
) {
    val reminderOffsetsMinutes: Set<Int>
        get() = reminderOffsetsCsv
            .split(',')
            .mapNotNull { it.trim().toIntOrNull() }
            .filter { it in SUPPORTED_OFFSETS_MINUTES }
            .toSet()

    val title: String
        get() = displayName?.takeIf { it.isNotBlank() } ?: number.ifBlank { "Unknown" }

    companion object {
        val SUPPORTED_OFFSETS_MINUTES: List<Int> = listOf(60, 30, 10, 5)
    }
}

@Entity(tableName = "caller_id_cache")
data class CallerIdCacheEntity(
    @PrimaryKey val normalizedKey: String,
    val displayNumber: String,
    val callerName: String,
    val imageUrl: String = "",
    val address: String = "",
    val isSpam: Boolean = false,
    val spamType: String = "",
    val spamScore: Int = 0,
    val updatedAtMs: Long = System.currentTimeMillis()
)

/**
 * Plain (unencrypted) on-device startup cache for Android ContactsContract entries.
 * Stored strictly inside private app storage for instant cold launch; never written to logs.
 */
@Entity(tableName = "cached_device_contacts")
data class CachedDeviceContactEntity(
    @PrimaryKey val contactId: String,
    val lookupKey: String? = null,
    val name: String,
    val phoneNumber: String,
    val phoneNumbersJson: String = "[]",
    val photoUri: String? = null,
    val isFavorite: Boolean = false,
    val accountSourceLabel: String = "Device"
)

/**
 * Plain (unencrypted) on-device startup cache for Android CallLog.Calls entries plus provisional
 * rows saved immediately when an incoming, outgoing, or missed SIM call finishes.
 * Stored strictly inside private app storage for instant cold launch; never written to logs.
 */
@Entity(tableName = "cached_device_call_logs")
data class CachedDeviceCallLogEntity(
    @PrimaryKey val id: Long,
    val number: String,
    val displayName: String? = null,
    val direction: String = CallDirection.OUTGOING.name,
    val durationSeconds: Int = 0,
    val statusLabel: String = "Outgoing",
    val timestampMillis: Long = System.currentTimeMillis(),
    val accountSlot: Int = 1,
    val cdrUuid: String? = null,
    val isProvisional: Boolean = false
)
