package com.clros.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        CallLogEntity::class,
        LocalContactEntity::class,
        CallRecordingEntity::class,
        CallNoteEntity::class,
        ScheduledCallEntity::class,
        CallerIdCacheEntity::class,
        CachedDeviceContactEntity::class,
        CachedDeviceCallLogEntity::class
    ],
    version = 6,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun callLogDao(): CallLogDao
    abstract fun localContactDao(): LocalContactDao
    abstract fun callRecordingDao(): CallRecordingDao
    abstract fun callNoteDao(): CallNoteDao
    abstract fun scheduledCallDao(): ScheduledCallDao
    abstract fun callerIdCacheDao(): CallerIdCacheDao
    abstract fun cachedDeviceContactDao(): CachedDeviceContactDao
    abstract fun cachedDeviceCallLogDao(): CachedDeviceCallLogDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE call_logs ADD COLUMN accountSlot INTEGER NOT NULL DEFAULT 1")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `call_recordings` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `filePath` TEXT NOT NULL,
                        `callerNumber` TEXT NOT NULL,
                        `callerName` TEXT,
                        `accountSlot` INTEGER NOT NULL,
                        `accountLabel` TEXT NOT NULL,
                        `direction` TEXT NOT NULL,
                        `durationSeconds` INTEGER NOT NULL,
                        `fileSizeBytes` INTEGER NOT NULL,
                        `createdAtMillis` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE call_logs ADD COLUMN isCdrImported INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE call_logs ADD COLUMN cdrUuid TEXT")
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `call_notes` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `callLogId` INTEGER,
                        `number` TEXT NOT NULL,
                        `displayName` TEXT,
                        `noteText` TEXT NOT NULL,
                        `callTimestampMillis` INTEGER NOT NULL,
                        `direction` TEXT NOT NULL,
                        `updatedAtMillis` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `scheduled_calls` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `number` TEXT NOT NULL,
                        `displayName` TEXT,
                        `note` TEXT NOT NULL,
                        `scheduledAtMillis` INTEGER NOT NULL,
                        `reminderOffsetsCsv` TEXT NOT NULL,
                        `isCompleted` INTEGER NOT NULL,
                        `createdAtMillis` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `caller_id_cache` (
                        `normalizedKey` TEXT NOT NULL,
                        `displayNumber` TEXT NOT NULL,
                        `callerName` TEXT NOT NULL,
                        `imageUrl` TEXT NOT NULL,
                        `address` TEXT NOT NULL,
                        `isSpam` INTEGER NOT NULL,
                        `spamType` TEXT NOT NULL,
                        `spamScore` INTEGER NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`normalizedKey`)
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `cached_device_contacts` (
                        `contactId` TEXT NOT NULL,
                        `lookupKey` TEXT,
                        `name` TEXT NOT NULL,
                        `phoneNumber` TEXT NOT NULL,
                        `phoneNumbersJson` TEXT NOT NULL,
                        `photoUri` TEXT,
                        `isFavorite` INTEGER NOT NULL,
                        `accountSourceLabel` TEXT NOT NULL,
                        PRIMARY KEY(`contactId`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `cached_device_call_logs` (
                        `id` INTEGER NOT NULL,
                        `number` TEXT NOT NULL,
                        `displayName` TEXT,
                        `direction` TEXT NOT NULL,
                        `durationSeconds` INTEGER NOT NULL,
                        `statusLabel` TEXT NOT NULL,
                        `timestampMillis` INTEGER NOT NULL,
                        `accountSlot` INTEGER NOT NULL,
                        `cdrUuid` TEXT,
                        `isProvisional` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "clros_sip_dialer.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
