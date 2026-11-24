package com.example.data.local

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
    val timestampMillis: Long = System.currentTimeMillis()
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
