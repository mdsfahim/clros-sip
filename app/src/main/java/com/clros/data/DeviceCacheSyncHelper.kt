package com.clros.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CallLog
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import com.clros.data.local.CachedDeviceCallLogEntity
import com.clros.data.local.CachedDeviceContactEntity
import com.clros.data.local.CallDirection
import com.clros.data.local.CallLogEntity
import org.json.JSONArray
import kotlin.math.abs

/**
 * Lightweight, zero-PII fingerprint store and pure helpers for the plain on-device startup cache
 * of Android contacts and SIM call logs.
 *
 * No contact names, phone numbers, or call history entries are ever stored in SharedPreferences
 * or written to error/diagnostic logs.
 */
object DeviceCacheSyncHelper {

    private const val PREFS_NAME = "clros_device_cache_sync_prefs"
    private const val KEY_CONTACTS_FINGERPRINT = "contacts_fingerprint_v1"
    private const val KEY_CALL_LOGS_FINGERPRINT = "call_logs_fingerprint_v1"
    private const val KEY_HAS_MORE_CALL_LOGS = "has_more_call_logs_v1"
    private const val PROVISIONAL_ID_BASE = -5_000_000_000L
    internal const val PROVISIONAL_TTL_MILLIS = 60_000L
    internal const val PROVISIONAL_MATCH_WINDOW_MILLIS = 45_000L

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getSavedContactsFingerprint(context: Context): String? =
        prefs(context).getString(KEY_CONTACTS_FINGERPRINT, null)

    fun saveContactsFingerprint(context: Context, fingerprint: String) {
        prefs(context).edit().putString(KEY_CONTACTS_FINGERPRINT, fingerprint).apply()
    }

    fun clearContactsFingerprint(context: Context) {
        prefs(context).edit().remove(KEY_CONTACTS_FINGERPRINT).apply()
    }

    fun getSavedCallLogsFingerprint(context: Context): String? =
        prefs(context).getString(KEY_CALL_LOGS_FINGERPRINT, null)

    fun saveCallLogsFingerprint(context: Context, fingerprint: String) {
        prefs(context).edit().putString(KEY_CALL_LOGS_FINGERPRINT, fingerprint).apply()
    }

    fun getHasMoreCallLogs(context: Context): Boolean =
        prefs(context).getBoolean(KEY_HAS_MORE_CALL_LOGS, false)

    fun saveHasMoreCallLogs(context: Context, hasMore: Boolean) {
        prefs(context).edit().putBoolean(KEY_HAS_MORE_CALL_LOGS, hasMore).apply()
    }

    fun clearCallLogsFingerprint(context: Context) {
        prefs(context).edit()
            .remove(KEY_CALL_LOGS_FINGERPRINT)
            .remove(KEY_HAS_MORE_CALL_LOGS)
            .apply()
    }

    fun clearAllFingerprints(context: Context) {
        prefs(context).edit()
            .remove(KEY_CONTACTS_FINGERPRINT)
            .remove(KEY_CALL_LOGS_FINGERPRINT)
            .remove(KEY_HAS_MORE_CALL_LOGS)
            .apply()
    }

    /**
     * Computes a compact non-PII fingerprint for Android's [CallLog.Calls] table by reading only
     * integer columns (`_ID`, `DATE`, `DURATION`, `TYPE`). Detects additions, edits, duration
     * changes, and deletions in a few milliseconds without reading numbers or names.
     */
    fun computeCallLogFingerprint(context: Context, limit: Int = 300): String? {
        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CALL_LOG
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPermission) return null

        val projection = arrayOf(
            CallLog.Calls._ID,
            CallLog.Calls.DATE,
            CallLog.Calls.DURATION,
            CallLog.Calls.TYPE
        )
        return runCatching {
            context.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                projection,
                null,
                null,
                "${CallLog.Calls.DATE} DESC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(CallLog.Calls._ID)
                val dateIdx = cursor.getColumnIndex(CallLog.Calls.DATE)
                val durIdx = cursor.getColumnIndex(CallLog.Calls.DURATION)
                val typeIdx = cursor.getColumnIndex(CallLog.Calls.TYPE)
                var count = 0
                var maxId = 0L
                var maxDate = 0L
                var hash = 1125899906842597L
                while (cursor.moveToNext() && count < limit) {
                    val id = if (idIdx >= 0) cursor.getLong(idIdx) else 0L
                    val date = if (dateIdx >= 0) cursor.getLong(dateIdx) else 0L
                    val dur = if (durIdx >= 0) cursor.getInt(durIdx) else 0
                    val type = if (typeIdx >= 0) cursor.getInt(typeIdx) else 0
                    count++
                    if (id > maxId) maxId = id
                    if (date > maxDate) maxDate = date
                    val rowHash = (id * 31L) xor (date * 17L) xor ((dur.toLong() shl 4) + type.toLong())
                    hash += rowHash
                }
                formatFingerprint(count, maxId, maxDate, hash)
            }
        }.getOrNull()
    }

    /**
     * Computes a compact non-PII fingerprint for Android's [ContactsContract.CommonDataKinds.Phone]
     * table by reading only integer metadata (`CONTACT_ID`, `_ID`, `DATA_VERSION`, `STARRED`, and
     * `CONTACT_LAST_UPDATED_TIMESTAMP`).
     * Detects additions, edits (renames, phone changes, photo updates, favorites), and deletions.
     */
    fun computeContactsFingerprint(context: Context): String? {
        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPermission) return null

        val projectionWithTimestamp = arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone._ID,
            ContactsContract.Data.DATA_VERSION,
            ContactsContract.CommonDataKinds.Phone.STARRED,
            ContactsContract.Contacts.CONTACT_LAST_UPDATED_TIMESTAMP
        )
        val fallbackProjection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone._ID,
            ContactsContract.Data.DATA_VERSION,
            ContactsContract.CommonDataKinds.Phone.STARRED
        )
        return runCatching {
            val resolver = context.contentResolver
            val cursor = runCatching {
                resolver.query(
                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    projectionWithTimestamp,
                    null,
                    null,
                    null
                )
            }.getOrElse {
                resolver.query(
                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    fallbackProjection,
                    null,
                    null,
                    null
                )
            }
            cursor?.use { c ->
                val contactIdIdx = c.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                val dataIdIdx = c.getColumnIndex(ContactsContract.CommonDataKinds.Phone._ID)
                val versionIdx = c.getColumnIndex(ContactsContract.Data.DATA_VERSION)
                val starIdx = c.getColumnIndex(ContactsContract.CommonDataKinds.Phone.STARRED)
                val updatedAtIdx = c.getColumnIndex(ContactsContract.Contacts.CONTACT_LAST_UPDATED_TIMESTAMP)
                var count = 0
                var maxContactId = 0L
                var totalVersion = 0L
                var maxUpdatedAt = 0L
                var hash = 1469598103934665603L
                while (c.moveToNext()) {
                    val contactId = if (contactIdIdx >= 0) c.getLong(contactIdIdx) else 0L
                    val dataId = if (dataIdIdx >= 0) c.getLong(dataIdIdx) else 0L
                    val version = if (versionIdx >= 0) c.getLong(versionIdx) else 0L
                    val starred = if (starIdx >= 0) c.getLong(starIdx) else 0L
                    val updatedAt = if (updatedAtIdx >= 0) c.getLong(updatedAtIdx) else 0L
                    count++
                    if (contactId > maxContactId) maxContactId = contactId
                    totalVersion += version
                    if (updatedAt > maxUpdatedAt) maxUpdatedAt = updatedAt
                    hash += computeContactRowHash(
                        contactId = contactId,
                        dataId = dataId,
                        version = version,
                        starred = starred,
                        updatedAt = updatedAt
                    )
                }
                formatContactsFingerprint(
                    count = count,
                    maxContactId = maxContactId,
                    totalVersion = totalVersion,
                    maxUpdatedAt = maxUpdatedAt,
                    rollingHash = hash
                )
            }
        }.getOrNull()
    }

    internal fun computeContactRowHash(
        contactId: Long,
        dataId: Long,
        version: Long,
        starred: Long,
        updatedAt: Long
    ): Long {
        return (contactId * 37L) xor
            (dataId * 23L) xor
            (version * 13L) xor
            (starred shl 2) xor
            (updatedAt * 31L)
    }

    internal fun formatContactsFingerprint(
        count: Int,
        maxContactId: Long,
        totalVersion: Long,
        maxUpdatedAt: Long,
        rollingHash: Long
    ): String {
        return "$count|$maxContactId|$totalVersion|$maxUpdatedAt|$rollingHash"
    }

    internal fun formatFingerprint(count: Int, maxId: Long, secondary: Long, rollingHash: Long): String {
        return "$count|$maxId|$secondary|$rollingHash"
    }

    internal fun hasFingerprintChanged(saved: String?, current: String?, cachedRowCount: Int): Boolean {
        if (current == null) return true
        if (saved.isNullOrBlank()) return true
        // Empty cache when provider reports rows should always refill
        if (cachedRowCount == 0 && !current.startsWith("0|")) return true
        return saved != current
    }

    internal fun buildProvisionalId(timestampMillis: Long, number: String): Long {
        val positiveTimePart = (timestampMillis.coerceAtLeast(0L) % 1_000_000_000L) * 1_000L
        val numSalt = (number.hashCode().toLong() and 0x3FFL) % 1_000L
        return PROVISIONAL_ID_BASE - positiveTimePart - numSalt
    }

    internal fun createProvisionalSimCallEntity(
        number: String,
        displayName: String?,
        direction: CallDirection,
        durationSeconds: Int,
        statusLabel: String,
        timestampMillis: Long,
        accountSlot: Int
    ): CachedDeviceCallLogEntity {
        val cleaned = number.trim()
        return CachedDeviceCallLogEntity(
            id = buildProvisionalId(timestampMillis, cleaned),
            number = cleaned,
            displayName = displayName?.takeIf { it.isNotBlank() },
            direction = direction.name,
            durationSeconds = durationSeconds.coerceAtLeast(0),
            statusLabel = statusLabel,
            timestampMillis = timestampMillis,
            accountSlot = accountSlot.coerceIn(1, 5),
            cdrUuid = null,
            isProvisional = true
        )
    }

    /**
     * Retains recent provisional SIM call rows only when Android's committed [realSystemLogs]
     * do not yet contain a matching row (same canonical number, direction, and close timestamp).
     * Expired provisional rows (> [PROVISIONAL_TTL_MILLIS]) are dropped automatically.
     */
    internal fun reconcileProvisionalCallLogs(
        provisionalRows: List<CachedDeviceCallLogEntity>,
        realSystemLogs: List<CachedDeviceCallLogEntity>,
        nowMillis: Long = System.currentTimeMillis()
    ): List<CachedDeviceCallLogEntity> {
        if (provisionalRows.isEmpty()) return emptyList()
        return provisionalRows.filter { provisional ->
            if (!provisional.isProvisional) return@filter false
            if (nowMillis - provisional.timestampMillis > PROVISIONAL_TTL_MILLIS) return@filter false
            val provKey = BangladeshNumberUtils.canonicalKey(provisional.number)
            if (provKey.isEmpty()) return@filter false
            val matchedBySystem = realSystemLogs.any { real ->
                real.direction == provisional.direction &&
                    BangladeshNumberUtils.canonicalKey(real.number) == provKey &&
                    abs(real.timestampMillis - provisional.timestampMillis) <= PROVISIONAL_MATCH_WINDOW_MILLIS
            }
            !matchedBySystem
        }
    }

    private const val PHONE_FIELD_SEP = '\u001F'
    private const val PHONE_ENTRY_SEP = '\u001E'

    fun serializePhoneEntries(entries: List<ContactPhoneEntry>): String {
        if (entries.isEmpty()) return ""
        val sb = StringBuilder(entries.size * 24)
        for (i in entries.indices) {
            if (i > 0) sb.append(PHONE_ENTRY_SEP)
            val entry = entries[i]
            sb.append(entry.number.replace(PHONE_FIELD_SEP, ' ').replace(PHONE_ENTRY_SEP, ' '))
            sb.append(PHONE_FIELD_SEP)
            sb.append(entry.label.replace(PHONE_FIELD_SEP, ' ').replace(PHONE_ENTRY_SEP, ' '))
        }
        return sb.toString()
    }

    fun deserializePhoneEntries(encoded: String, fallbackNumber: String): List<ContactPhoneEntry> {
        if (encoded.isBlank()) {
            return if (fallbackNumber.isNotBlank()) listOf(ContactPhoneEntry(fallbackNumber)) else emptyList()
        }
        // Transparent fallback for legacy JSONArray rows written by 1.2.17.4beta
        if (encoded.startsWith("[")) {
            return runCatching {
                val array = JSONArray(encoded)
                buildList(array.length()) {
                    for (i in 0 until array.length()) {
                        val obj = array.optJSONObject(i) ?: continue
                        val number = obj.optString("n").trim()
                        if (number.isEmpty()) continue
                        val label = obj.optString("l").ifBlank { "Mobile" }
                        add(ContactPhoneEntry(number = number, label = label))
                    }
                }.ifEmpty {
                    if (fallbackNumber.isNotBlank()) listOf(ContactPhoneEntry(fallbackNumber)) else emptyList()
                }
            }.getOrElse {
                if (fallbackNumber.isNotBlank()) listOf(ContactPhoneEntry(fallbackNumber)) else emptyList()
            }
        }
        val result = ArrayList<ContactPhoneEntry>(2)
        var start = 0
        val len = encoded.length
        while (start <= len) {
            val sep = encoded.indexOf(PHONE_ENTRY_SEP, start)
            val end = if (sep == -1) len else sep
            if (end > start) {
                val fieldSep = encoded.indexOf(PHONE_FIELD_SEP, start)
                if (fieldSep != -1 && fieldSep < end) {
                    val number = encoded.substring(start, fieldSep).trim()
                    if (number.isNotEmpty()) {
                        val label = encoded.substring(fieldSep + 1, end).ifBlank { "Mobile" }
                        result.add(ContactPhoneEntry(number = number, label = label))
                    }
                } else {
                    val number = encoded.substring(start, end).trim()
                    if (number.isNotEmpty() && (number.any { it.isDigit() } || number[0] == '+' || number[0] == '*' || number[0] == '#')) {
                        result.add(ContactPhoneEntry(number = number, label = "Mobile"))
                    }
                }
            }
            if (sep == -1) break
            start = sep + 1
        }
        return if (result.isNotEmpty()) {
            result
        } else if (fallbackNumber.isNotBlank()) {
            listOf(ContactPhoneEntry(fallbackNumber))
        } else {
            emptyList()
        }
    }

    fun toCachedContactEntity(item: ContactItem): CachedDeviceContactEntity {
        val rawId = item.deviceContactId?.toString()
            ?: item.id.removePrefix("device_").ifBlank { item.phoneNumber }
        return CachedDeviceContactEntity(
            contactId = rawId,
            lookupKey = item.lookupKey,
            name = item.name,
            phoneNumber = item.phoneNumber,
            phoneNumbersJson = serializePhoneEntries(item.phoneNumbers),
            photoUri = item.photoUri,
            isFavorite = item.isFavorite,
            accountSourceLabel = item.accountSourceLabel
        )
    }

    fun fromCachedContactEntity(entity: CachedDeviceContactEntity): ContactItem {
        return ContactItem(
            id = "device_${entity.contactId}",
            localId = null,
            deviceContactId = entity.contactId.toLongOrNull(),
            lookupKey = entity.lookupKey,
            name = entity.name,
            phoneNumber = entity.phoneNumber,
            phoneNumbers = deserializePhoneEntries(entity.phoneNumbersJson, entity.phoneNumber),
            photoUri = entity.photoUri,
            isFavorite = entity.isFavorite,
            isDeviceContact = true,
            accountSourceLabel = entity.accountSourceLabel
        )
    }

    fun toCachedCallLogEntity(entity: CallLogEntity, isProvisional: Boolean = false): CachedDeviceCallLogEntity {
        return CachedDeviceCallLogEntity(
            id = entity.id,
            number = entity.number,
            displayName = entity.displayName,
            direction = entity.direction,
            durationSeconds = entity.durationSeconds,
            statusLabel = entity.statusLabel,
            timestampMillis = entity.timestampMillis,
            accountSlot = entity.accountSlot,
            cdrUuid = entity.cdrUuid,
            isProvisional = isProvisional
        )
    }

    fun fromCachedCallLogEntity(entity: CachedDeviceCallLogEntity): CallLogEntity {
        return CallLogEntity(
            id = entity.id,
            number = entity.number,
            displayName = entity.displayName,
            direction = entity.direction,
            durationSeconds = entity.durationSeconds,
            statusLabel = entity.statusLabel,
            timestampMillis = entity.timestampMillis,
            accountSlot = entity.accountSlot,
            isCdrImported = false,
            cdrUuid = entity.cdrUuid
        )
    }
}
