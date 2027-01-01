package com.clros.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface CallLogDao {
    @Query("SELECT * FROM call_logs ORDER BY timestampMillis DESC")
    fun observeAllCallLogs(): Flow<List<CallLogEntity>>

    @Query("SELECT * FROM call_logs ORDER BY timestampMillis DESC")
    suspend fun getAllCallLogsOnce(): List<CallLogEntity>

    @Query("SELECT * FROM call_logs WHERE number = :number ORDER BY timestampMillis DESC")
    fun observeLogsForNumber(number: String): Flow<List<CallLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCallLog(log: CallLogEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCallLogs(logs: List<CallLogEntity>)

    @Query("UPDATE call_logs SET displayName = :displayName WHERE id = :id")
    suspend fun updateDisplayNameById(id: Long, displayName: String)

    @Query("UPDATE call_logs SET displayName = :displayName WHERE number = :number")
    suspend fun updateDisplayNameForNumber(number: String, displayName: String)

    @Query("DELETE FROM call_logs WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("DELETE FROM call_logs")
    suspend fun clearAll()
}

@Dao
interface LocalContactDao {
    @Query("SELECT * FROM local_contacts ORDER BY name COLLATE NOCASE ASC")
    fun observeAllContacts(): Flow<List<LocalContactEntity>>

    @Query("SELECT * FROM local_contacts")
    suspend fun getAllContactsOnce(): List<LocalContactEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertContact(contact: LocalContactEntity): Long

    @Query("UPDATE local_contacts SET name = :name, phoneNumber = :phoneNumber WHERE id = :id")
    suspend fun updateContact(id: Long, name: String, phoneNumber: String)

    @Query("UPDATE local_contacts SET isFavorite = :isFavorite WHERE id = :id")
    suspend fun setFavorite(id: Long, isFavorite: Boolean)

    @Query("DELETE FROM local_contacts WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT COUNT(*) FROM local_contacts")
    suspend fun count(): Int
}

@Dao
interface CallRecordingDao {
    @Query("SELECT * FROM call_recordings ORDER BY createdAtMillis DESC")
    fun observeAllRecordings(): Flow<List<CallRecordingEntity>>

    @Query("SELECT * FROM call_recordings ORDER BY createdAtMillis DESC")
    suspend fun getAllRecordingsOnce(): List<CallRecordingEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecording(recording: CallRecordingEntity): Long

    @Query("UPDATE call_recordings SET durationSeconds = :durationSeconds WHERE id = :id")
    suspend fun updateDurationSeconds(id: Long, durationSeconds: Int)

    @Query("DELETE FROM call_recordings WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM call_recordings")
    suspend fun clearAll()
}

@Dao
interface CallNoteDao {
    @Query("SELECT * FROM call_notes ORDER BY updatedAtMillis DESC")
    fun observeAllNotes(): Flow<List<CallNoteEntity>>

    @Query("SELECT * FROM call_notes ORDER BY updatedAtMillis DESC")
    suspend fun getAllNotesOnce(): List<CallNoteEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdateNote(note: CallNoteEntity): Long

    @Query("DELETE FROM call_notes WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM call_notes")
    suspend fun clearAll()
}

@Dao
interface ScheduledCallDao {
    @Query("SELECT * FROM scheduled_calls ORDER BY isCompleted ASC, scheduledAtMillis ASC")
    fun observeAllScheduledCalls(): Flow<List<ScheduledCallEntity>>

    @Query("SELECT * FROM scheduled_calls ORDER BY scheduledAtMillis ASC")
    suspend fun getAllScheduledCallsOnce(): List<ScheduledCallEntity>

    @Query("SELECT * FROM scheduled_calls WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): ScheduledCallEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdate(item: ScheduledCallEntity): Long

    @Query("UPDATE scheduled_calls SET isCompleted = :completed WHERE id = :id")
    suspend fun setCompleted(id: Long, completed: Boolean)

    @Query("DELETE FROM scheduled_calls WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface CallerIdCacheDao {
    @Query("SELECT * FROM caller_id_cache ORDER BY updatedAtMs DESC")
    fun observeAll(): Flow<List<CallerIdCacheEntity>>

    @Query("SELECT * FROM caller_id_cache WHERE normalizedKey IN (:keys) LIMIT 1")
    suspend fun getByAnyKey(keys: List<String>): CallerIdCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: CallerIdCacheEntity)

    @Query("DELETE FROM caller_id_cache WHERE normalizedKey = :normalizedKey")
    suspend fun deleteByKey(normalizedKey: String)

    @Query("DELETE FROM caller_id_cache")
    suspend fun clearAll()
}

@Dao
interface CachedDeviceContactDao {
    @Query("SELECT * FROM cached_device_contacts ORDER BY name COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<CachedDeviceContactEntity>>

    @Query("SELECT * FROM cached_device_contacts ORDER BY name COLLATE NOCASE ASC")
    suspend fun getAllOnce(): List<CachedDeviceContactEntity>

    @Query("SELECT COUNT(*) FROM cached_device_contacts")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<CachedDeviceContactEntity>)

    @Query("DELETE FROM cached_device_contacts")
    suspend fun clearAll()

    @Transaction
    suspend fun replaceAll(items: List<CachedDeviceContactEntity>) {
        clearAll()
        if (items.isNotEmpty()) {
            insertAll(items)
        }
    }
}

@Dao
interface CachedDeviceCallLogDao {
    @Query("SELECT * FROM cached_device_call_logs ORDER BY timestampMillis DESC")
    fun observeAll(): Flow<List<CachedDeviceCallLogEntity>>

    @Query("SELECT * FROM cached_device_call_logs ORDER BY timestampMillis DESC")
    suspend fun getAllOnce(): List<CachedDeviceCallLogEntity>

    @Query("SELECT * FROM cached_device_call_logs WHERE isProvisional = 1")
    suspend fun getProvisionalOnce(): List<CachedDeviceCallLogEntity>

    @Query("SELECT COUNT(*) FROM cached_device_call_logs")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: CachedDeviceCallLogEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<CachedDeviceCallLogEntity>)

    @Query("UPDATE cached_device_call_logs SET displayName = :displayName WHERE id = :id")
    suspend fun updateDisplayNameById(id: Long, displayName: String)

    @Query("DELETE FROM cached_device_call_logs WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("DELETE FROM cached_device_call_logs")
    suspend fun clearAll()

    @Transaction
    suspend fun replaceAll(items: List<CachedDeviceCallLogEntity>) {
        clearAll()
        if (items.isNotEmpty()) {
            insertAll(items)
        }
    }
}
