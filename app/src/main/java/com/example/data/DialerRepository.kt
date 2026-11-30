package com.example.data

import android.Manifest
import android.content.ContentProviderOperation
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import com.example.data.local.AppDatabase
import com.example.data.local.CallDirection
import com.example.data.local.CallLogEntity
import com.example.data.local.CallRecordingEntity
import com.example.data.local.LocalContactEntity
import com.example.security.AppCryptoVault
import com.example.sip.CdrCallLogDraft
import com.example.sip.MAX_SIP_ACCOUNTS
import com.example.telecom.RecordingStorageHelper
import com.example.telecom.TelecomHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlin.math.abs

enum class ContactPhoneType(
    val label: String,
    val androidType: Int
) {
    MOBILE("Mobile", ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE),
    HOME("Home", ContactsContract.CommonDataKinds.Phone.TYPE_HOME),
    WORK("Work", ContactsContract.CommonDataKinds.Phone.TYPE_WORK)
}

data class ContactPhoneEntry(
    val number: String,
    val label: String = "Mobile"
)

data class ContactItem(
    val id: String,
    val localId: Long? = null,
    val deviceContactId: Long? = null,
    val lookupKey: String? = null,
    val name: String,
    val phoneNumber: String,
    val phoneNumbers: List<ContactPhoneEntry> = listOf(ContactPhoneEntry(phoneNumber)),
    val photoUri: String? = null,
    val isFavorite: Boolean = false,
    val isDeviceContact: Boolean = false,
    val accountSourceLabel: String = if (isDeviceContact) "Device" else "CLros Phone"
)

/**
 * Coordinates Room-persisted SIP call logs, call recordings, and local contacts alongside Android
 * device contacts (`ContactsContract`) and system SIM call logs (`CallLog.Calls`) when operating
 * in Default Dialer + SIP mode.
 */
class DialerRepository(context: Context) {

    private val appContext = context.applicationContext
    private val database = AppDatabase.getInstance(appContext)
    private val callLogDao = database.callLogDao()
    private val localContactDao = database.localContactDao()
    private val callRecordingDao = database.callRecordingDao()

    private val deviceContactsFlow = MutableStateFlow<List<ContactItem>>(emptyList())
    private val deviceCallLogsFlow = MutableStateFlow<List<CallLogEntity>>(emptyList())

    val contacts: Flow<List<ContactItem>> = combine(
        localContactDao.observeAllContacts(),
        deviceContactsFlow
    ) { localEntities, deviceList ->
        val localMapped = localEntities.map { rawEntity ->
            val entity = decryptContactEntity(rawEntity)
            ContactItem(
                id = "local_${entity.id}",
                localId = entity.id,
                name = entity.name,
                phoneNumber = entity.phoneNumber,
                phoneNumbers = listOf(ContactPhoneEntry(entity.phoneNumber, "SIP")),
                photoUri = null,
                isFavorite = entity.isFavorite,
                isDeviceContact = false,
                accountSourceLabel = "CLros Phone"
            )
        }
        val existingNumbers = localMapped.map { canonicalNumberKey(it.phoneNumber) }.toHashSet()
        val dedupedDevice = deviceList.filter { item ->
            item.phoneNumbers.any { entry ->
                val key = canonicalNumberKey(entry.number)
                key.isNotEmpty() && !existingNumbers.contains(key)
            }
        }
        (localMapped + dedupedDevice).sortedBy { it.name.lowercase() }
    }.flowOn(Dispatchers.Default)

    val callLogs: Flow<List<CallLogEntity>> = combine(
        callLogDao.observeAllCallLogs(),
        deviceCallLogsFlow,
        contacts
    ) { rawSipLogs, simLogs, allContacts ->
        val sipLogs = rawSipLogs.map(::decryptCallLogEntity)
        val exactKeyToName = HashMap<String, String>(allContacts.size * 2)
        val last10ToName = HashMap<String, String>(allContacts.size * 2)
        for (item in allContacts) {
            val contactName = item.name
            if (contactName.isBlank()) continue
            for (entry in item.phoneNumbers) {
                val key = canonicalNumberKey(entry.number)
                if (key.isEmpty()) continue
                exactKeyToName.putIfAbsent(key, contactName)
                if (key.length >= 10) {
                    last10ToName.putIfAbsent(key.takeLast(10), contactName)
                }
            }
        }

        (sipLogs + simLogs)
            .sortedByDescending { it.timestampMillis }
            .map { log ->
                val logKey = canonicalNumberKey(log.number)
                val resolvedName = if (logKey.isNotEmpty()) {
                    exactKeyToName[logKey]
                        ?: if (logKey.length >= 10) last10ToName[logKey.takeLast(10)] else null
                } else {
                    null
                }
                if (!resolvedName.isNullOrBlank()) {
                    log.copy(displayName = resolvedName)
                } else {
                    log
                }
            }
    }.flowOn(Dispatchers.Default)

    suspend fun refreshDeviceCallLogs(includeSystemSimLogs: Boolean) = withContext(Dispatchers.IO) {
        if (!includeSystemSimLogs) {
            deviceCallLogsFlow.value = emptyList()
            return@withContext
        }
        deviceCallLogsFlow.value = TelecomHelper.readDeviceCallLogs(appContext)
    }

    suspend fun refreshDeviceContacts(): Boolean = withContext(Dispatchers.IO) {
        val hasPermission = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasPermission) {
            deviceContactsFlow.value = emptyList()
            return@withContext false
        }

        data class ContactAccumulator(
            val contactId: String,
            val lookupKey: String?,
            val name: String,
            var photoUri: String?,
            var isFavorite: Boolean,
            var accountSourceLabel: String,
            val numbers: MutableList<ContactPhoneEntry> = mutableListOf(),
            val seenDigits: MutableSet<String> = HashSet()
        )

        val groupedByContact = LinkedHashMap<String, ContactAccumulator>()
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.LOOKUP_KEY,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.TYPE,
            ContactsContract.CommonDataKinds.Phone.LABEL,
            ContactsContract.CommonDataKinds.Phone.PHOTO_URI,
            ContactsContract.CommonDataKinds.Phone.STARRED,
            ContactsContract.RawContacts.ACCOUNT_TYPE
        )

        runCatching {
            appContext.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY} ASC"
            )?.use { cursor ->
                val contactIdIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                val lookupKeyIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.LOOKUP_KEY)
                val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY)
                val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val typeIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.TYPE)
                val labelIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.LABEL)
                val photoIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.PHOTO_URI)
                val starIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.STARRED)
                val accTypeIdx = cursor.getColumnIndex(ContactsContract.RawContacts.ACCOUNT_TYPE)

                while (cursor.moveToNext()) {
                    val contactId = if (contactIdIdx >= 0) cursor.getString(contactIdIdx) else continue
                    val lookupKey = if (lookupKeyIdx >= 0) cursor.getString(lookupKeyIdx)?.trim()?.takeIf { it.isNotBlank() } else null
                    val name = if (nameIdx >= 0) cursor.getString(nameIdx)?.trim().orEmpty() else ""
                    val number = if (numIdx >= 0) cursor.getString(numIdx)?.trim().orEmpty() else ""
                    val phoneType = if (typeIdx >= 0) cursor.getInt(typeIdx) else ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE
                    val customLabel = if (labelIdx >= 0) cursor.getString(labelIdx) else null
                    val photoUri = if (photoIdx >= 0) cursor.getString(photoIdx)?.takeIf { it.isNotBlank() } else null
                    val starred = if (starIdx >= 0) cursor.getInt(starIdx) == 1 else false
                    val accountType = if (accTypeIdx >= 0) cursor.getString(accTypeIdx).orEmpty() else ""
                    val sourceLabel = when {
                        accountType.contains("google", ignoreCase = true) -> "Google"
                        accountType.contains("sim", ignoreCase = true) -> "SIM"
                        else -> "Device"
                    }

                    if (number.isBlank()) continue
                    val effectiveName = name.ifBlank { number }
                    val normalized = canonicalNumberKey(number)
                    if (normalized.isEmpty()) continue

                    val typeLabel = ContactsContract.CommonDataKinds.Phone
                        .getTypeLabel(appContext.resources, phoneType, customLabel)
                        .toString()
                        .ifBlank { "Mobile" }

                    val acc = groupedByContact.getOrPut(contactId) {
                        ContactAccumulator(
                            contactId = contactId,
                            lookupKey = lookupKey,
                            name = effectiveName,
                            photoUri = photoUri,
                            isFavorite = starred,
                            accountSourceLabel = sourceLabel
                        )
                    }
                    if (acc.photoUri.isNullOrBlank() && !photoUri.isNullOrBlank()) {
                        acc.photoUri = photoUri
                    }
                    if (sourceLabel == "Google") {
                        acc.accountSourceLabel = "Google"
                    }
                    if (starred) acc.isFavorite = true
                    if (acc.seenDigits.add(normalized)) {
                        acc.numbers.add(ContactPhoneEntry(number = number, label = typeLabel))
                    }
                }
            }
        }

        deviceContactsFlow.value = groupedByContact.values
            .filter { it.numbers.isNotEmpty() }
            .map { acc ->
                ContactItem(
                    id = "device_${acc.contactId}",
                    localId = null,
                    deviceContactId = acc.contactId.toLongOrNull(),
                    lookupKey = acc.lookupKey,
                    name = acc.name,
                    phoneNumber = acc.numbers.first().number,
                    phoneNumbers = acc.numbers.toList(),
                    photoUri = acc.photoUri,
                    isFavorite = acc.isFavorite,
                    isDeviceContact = true,
                    accountSourceLabel = acc.accountSourceLabel
                )
            }
        true
    }

    suspend fun logCall(
        number: String,
        displayName: String?,
        direction: CallDirection,
        durationSeconds: Int,
        statusLabel: String,
        accountSlot: Int = 1,
        timestampMillis: Long = System.currentTimeMillis(),
        isCdrImported: Boolean = false,
        cdrUuid: String? = null
    ) {
        callLogDao.insertCallLog(
            encryptCallLogEntity(
                CallLogEntity(
                    number = number,
                    displayName = displayName,
                    direction = direction.name,
                    durationSeconds = durationSeconds,
                    statusLabel = statusLabel,
                    timestampMillis = timestampMillis,
                    accountSlot = accountSlot.coerceIn(1, MAX_SIP_ACCOUNTS),
                    isCdrImported = isCdrImported,
                    cdrUuid = cdrUuid
                )
            )
        )
    }

    /**
     * Compares server CDR drafts against BOTH local SIP call logs and Android system call logs,
     * returning only records that are missing from the device (mismatch). Returns empty when
     * device/system call logs and server logs are already matched.
     */
    suspend fun findUnmatchedCdrDrafts(drafts: List<CdrCallLogDraft>): List<CdrCallLogDraft> = withContext(Dispatchers.IO) {
        if (drafts.isEmpty()) return@withContext emptyList()
        val localLogs = callLogDao.getAllCallLogsOnce().map(::decryptCallLogEntity)
        val systemLogs = deviceCallLogsFlow.value
        val combinedLogs = if (systemLogs.isEmpty()) localLogs else (localLogs + systemLogs)
        filterNewCdrDraftsForMerge(drafts, combinedLogs)
    }

    /**
     * Imports provider CDR call logs into the encrypted local call log database while strictly
     * preserving all existing device/local call logs (merge-only, zero deletions) and skipping
     * duplicates by `cdrUuid` or by matching `(canonical number, timestamp window, duration)`.
     */
    suspend fun importCdrCallLogs(drafts: List<CdrCallLogDraft>): Int = withContext(Dispatchers.IO) {
        if (drafts.isEmpty()) return@withContext 0
        val nonDuplicateDrafts = findUnmatchedCdrDrafts(drafts)
        if (nonDuplicateDrafts.isEmpty()) return@withContext 0

        val toInsert = nonDuplicateDrafts.map { draft ->
            encryptCallLogEntity(
                CallLogEntity(
                    number = draft.number,
                    displayName = null,
                    direction = draft.direction.name,
                    durationSeconds = draft.durationSeconds,
                    statusLabel = draft.statusLabel,
                    timestampMillis = draft.timestampMillis,
                    accountSlot = draft.accountSlot.coerceIn(1, MAX_SIP_ACCOUNTS),
                    isCdrImported = true,
                    cdrUuid = draft.cdrUuid
                )
            )
        }
        callLogDao.insertCallLogs(toInsert)
        toInsert.size
    }

    /**
     * One-time idempotent background upgrade that encrypts any legacy plaintext Room rows
     * stored before AES-256-GCM field encryption was enabled. Zero data loss.
     */
    suspend fun encryptLegacyPlaintextRowsIfNeeded() = withContext(Dispatchers.IO) {
        runCatching {
            val rawLogs = callLogDao.getAllCallLogsOnce()
            val plainLogs = rawLogs.filter {
                (it.number.isNotEmpty() && !AppCryptoVault.isEncrypted(it.number)) ||
                    (!it.displayName.isNullOrEmpty() && !AppCryptoVault.isEncrypted(it.displayName)) ||
                    (it.statusLabel.isNotEmpty() && !AppCryptoVault.isEncrypted(it.statusLabel)) ||
                    (!it.cdrUuid.isNullOrEmpty() && !AppCryptoVault.isEncrypted(it.cdrUuid))
            }
            if (plainLogs.isNotEmpty()) {
                callLogDao.insertCallLogs(plainLogs.map { encryptCallLogEntity(decryptCallLogEntity(it)) })
            }

            val rawContacts = localContactDao.getAllContactsOnce()
            rawContacts.forEach { contact ->
                val needsEncrypt = (contact.name.isNotEmpty() && !AppCryptoVault.isEncrypted(contact.name)) ||
                    (contact.phoneNumber.isNotEmpty() && !AppCryptoVault.isEncrypted(contact.phoneNumber))
                if (needsEncrypt) {
                    val dec = decryptContactEntity(contact)
                    localContactDao.insertContact(encryptContactEntity(dec))
                }
            }

            val rawRecordings = callRecordingDao.getAllRecordingsOnce()
            rawRecordings.forEach { rec ->
                val needsEncrypt = (rec.callerNumber.isNotEmpty() && !AppCryptoVault.isEncrypted(rec.callerNumber)) ||
                    (!rec.callerName.isNullOrEmpty() && !AppCryptoVault.isEncrypted(rec.callerName)) ||
                    (rec.filePath.isNotEmpty() && !AppCryptoVault.isEncrypted(rec.filePath)) ||
                    (rec.accountLabel.isNotEmpty() && !AppCryptoVault.isEncrypted(rec.accountLabel))
                if (needsEncrypt) {
                    val dec = decryptRecordingEntity(rec)
                    callRecordingDao.insertRecording(encryptRecordingEntity(dec))
                }
            }
        }
    }

    suspend fun deleteCallLogs(ids: List<Long>) {
        val localIds = ids.filter { it > 0L }
        if (localIds.isNotEmpty()) {
            callLogDao.deleteByIds(localIds)
        }
        val sysIds = ids.filter { it < 0L }.toSet()
        if (sysIds.isNotEmpty()) {
            deviceCallLogsFlow.value = deviceCallLogsFlow.value.filterNot { it.id in sysIds }
        }
    }

    suspend fun clearAllCallLogs() {
        callLogDao.clearAll()
    }

    suspend fun saveRecording(
        filePath: String,
        callerNumber: String,
        callerName: String?,
        accountSlot: Int,
        accountLabel: String,
        direction: CallDirection,
        durationSeconds: Int,
        fileSizeBytes: Long,
        createdAtMillis: Long = System.currentTimeMillis()
    ) {
        // Audio files stay playable in Music/Call Records; sensitive metadata in Room is AES-256-GCM encrypted.
        callRecordingDao.insertRecording(
            encryptRecordingEntity(
                CallRecordingEntity(
                    filePath = filePath,
                    callerNumber = callerNumber,
                    callerName = callerName,
                    accountSlot = accountSlot.coerceIn(1, MAX_SIP_ACCOUNTS),
                    accountLabel = accountLabel,
                    direction = direction.name,
                    durationSeconds = durationSeconds,
                    fileSizeBytes = fileSizeBytes,
                    createdAtMillis = createdAtMillis
                )
            )
        )
    }

    suspend fun updateRecordingDuration(id: Long, durationSeconds: Int) {
        callRecordingDao.updateDurationSeconds(id, durationSeconds.coerceAtLeast(1))
    }

    suspend fun deleteRecording(recording: CallRecordingEntity) = withContext(Dispatchers.IO) {
        RecordingStorageHelper.deleteRecording(appContext, recording.filePath)
        callRecordingDao.deleteById(recording.id)
    }

    val recordings: Flow<List<CallRecordingEntity>> =
        callRecordingDao.observeAllRecordings().map { rows ->
            rows.map(::decryptRecordingEntity)
        }.flowOn(Dispatchers.Default)

    suspend fun saveContactToSystemContacts(
        name: String,
        phoneNumber: String,
        phoneType: ContactPhoneType = ContactPhoneType.MOBILE
    ): Result<String> = withContext(Dispatchers.IO) {
        val cleanName = name.trim()
        val cleanPhone = phoneNumber.trim()
        if (cleanName.isEmpty() && cleanPhone.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Enter a name or phone number"))
        }

        val hasWritePermission = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.WRITE_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasWritePermission) {
            return@withContext Result.failure(SecurityException("WRITE_CONTACTS permission not granted"))
        }

        val effectiveDisplayName = cleanName.ifEmpty { cleanPhone }
        val operations = ArrayList<ContentProviderOperation>().apply {
            add(
                ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
                    .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, null)
                    .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, null)
                    .build()
            )
            add(
                ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                    .withValue(
                        ContactsContract.Data.MIMETYPE,
                        ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE
                    )
                    .withValue(
                        ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME,
                        effectiveDisplayName
                    )
                    .build()
            )
            if (cleanPhone.isNotEmpty()) {
                add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                        .withValue(
                            ContactsContract.Data.MIMETYPE,
                            ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE
                        )
                        .withValue(ContactsContract.CommonDataKinds.Phone.NUMBER, cleanPhone)
                        .withValue(ContactsContract.CommonDataKinds.Phone.TYPE, phoneType.androidType)
                        .build()
                )
            }
        }

        runCatching {
            appContext.contentResolver.applyBatch(ContactsContract.AUTHORITY, operations)
            if (cleanPhone.isNotEmpty() && cleanName.isNotEmpty()) {
                updateEncryptedCallLogDisplayName(cleanPhone, cleanName)
            }
            refreshDeviceContacts()
            effectiveDisplayName
        }
    }

    suspend fun addLocalContact(name: String, phoneNumber: String) {
        val cleanName = name.trim()
        val cleanPhone = phoneNumber.trim()
        if (cleanName.isEmpty() || cleanPhone.isEmpty()) return
        localContactDao.insertContact(
            encryptContactEntity(
                LocalContactEntity(
                    name = cleanName,
                    phoneNumber = cleanPhone
                )
            )
        )
        updateEncryptedCallLogDisplayName(cleanPhone, cleanName)
    }

    suspend fun updateLocalContact(localId: Long, name: String, phoneNumber: String) {
        val cleanName = name.trim()
        val cleanPhone = phoneNumber.trim()
        if (cleanName.isEmpty() || cleanPhone.isEmpty()) return
        localContactDao.updateContact(
            id = localId,
            name = AppCryptoVault.encrypt(cleanName),
            phoneNumber = AppCryptoVault.encrypt(cleanPhone)
        )
        updateEncryptedCallLogDisplayName(cleanPhone, cleanName)
    }

    private suspend fun updateEncryptedCallLogDisplayName(number: String, displayName: String) {
        val targetKey = canonicalNumberKey(number)
        if (targetKey.isEmpty()) return
        val encryptedName = AppCryptoVault.encrypt(displayName)
        callLogDao.getAllCallLogsOnce().forEach { row ->
            val decryptedNumber = AppCryptoVault.decrypt(row.number)
            if (canonicalNumberKey(decryptedNumber) == targetKey) {
                callLogDao.updateDisplayNameById(row.id, encryptedName)
            }
        }
    }

    private fun encryptCallLogEntity(entity: CallLogEntity): CallLogEntity = entity.copy(
        number = AppCryptoVault.encrypt(entity.number),
        displayName = AppCryptoVault.encryptNullable(entity.displayName),
        statusLabel = AppCryptoVault.encrypt(entity.statusLabel),
        cdrUuid = AppCryptoVault.encryptNullable(entity.cdrUuid)
    )

    private fun decryptCallLogEntity(entity: CallLogEntity): CallLogEntity = entity.copy(
        number = AppCryptoVault.decrypt(entity.number),
        displayName = AppCryptoVault.decryptNullable(entity.displayName),
        statusLabel = AppCryptoVault.decrypt(entity.statusLabel),
        cdrUuid = AppCryptoVault.decryptNullable(entity.cdrUuid)
    )

    private fun encryptContactEntity(entity: LocalContactEntity): LocalContactEntity = entity.copy(
        name = AppCryptoVault.encrypt(entity.name),
        phoneNumber = AppCryptoVault.encrypt(entity.phoneNumber)
    )

    private fun decryptContactEntity(entity: LocalContactEntity): LocalContactEntity = entity.copy(
        name = AppCryptoVault.decrypt(entity.name),
        phoneNumber = AppCryptoVault.decrypt(entity.phoneNumber)
    )

    private fun encryptRecordingEntity(entity: CallRecordingEntity): CallRecordingEntity = entity.copy(
        filePath = AppCryptoVault.encrypt(entity.filePath),
        callerNumber = AppCryptoVault.encrypt(entity.callerNumber),
        callerName = AppCryptoVault.encryptNullable(entity.callerName),
        accountLabel = AppCryptoVault.encrypt(entity.accountLabel)
    )

    private fun decryptRecordingEntity(entity: CallRecordingEntity): CallRecordingEntity = entity.copy(
        filePath = AppCryptoVault.decrypt(entity.filePath),
        callerNumber = AppCryptoVault.decrypt(entity.callerNumber),
        callerName = AppCryptoVault.decryptNullable(entity.callerName),
        accountLabel = AppCryptoVault.decrypt(entity.accountLabel)
    )

    suspend fun toggleLocalFavorite(localId: Long, newFavorite: Boolean) {
        localContactDao.setFavorite(localId, newFavorite)
    }

    suspend fun deleteLocalContact(localId: Long) {
        localContactDao.deleteById(localId)
    }

    suspend fun deleteSystemCallLogs(negativeIds: List<Long>): Int = withContext(Dispatchers.IO) {
        val deleted = TelecomHelper.deleteDeviceCallLogs(appContext, negativeIds)
        if (deleted > 0) {
            deviceCallLogsFlow.value = TelecomHelper.readDeviceCallLogs(appContext)
        }
        deleted
    }

    suspend fun setDeviceContactFavorite(contactId: Long, starred: Boolean): Boolean = withContext(Dispatchers.IO) {
        val hasWrite = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.WRITE_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasWrite) return@withContext false

        val updated = runCatching {
            val uri = ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contactId)
            val values = ContentValues().apply {
                put(ContactsContract.Contacts.STARRED, if (starred) 1 else 0)
            }
            appContext.contentResolver.update(uri, values, null, null) > 0
        }.getOrDefault(false)

        if (updated) {
            refreshDeviceContacts()
        }
        updated
    }

    suspend fun deleteDeviceContact(contactId: Long, lookupKey: String?): Boolean = withContext(Dispatchers.IO) {
        val hasWrite = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.WRITE_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasWrite) return@withContext false

        val deleted = runCatching {
            val uri = if (!lookupKey.isNullOrBlank()) {
                ContactsContract.Contacts.getLookupUri(contactId, lookupKey)
            } else {
                ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contactId)
            }
            appContext.contentResolver.delete(uri, null, null) > 0
        }.getOrDefault(false)

        if (deleted) {
            refreshDeviceContacts()
        }
        deleted
    }

    companion object {
        fun normalizeDigits(input: String): String {
            return input.filter { it.isDigit() }
        }

        fun canonicalNumberKey(input: String): String {
            return BangladeshNumberUtils.canonicalKey(input)
        }

        fun numbersMatch(a: String, b: String): Boolean {
            return BangladeshNumberUtils.numbersMatch(a, b)
        }

        /**
         * Filters provider CDR drafts against existing device/local call logs so merging never
         * deletes pre-existing calls and avoids inserting duplicate records for calls already
         * recorded on the device.
         */
        internal fun filterNewCdrDraftsForMerge(
            drafts: List<CdrCallLogDraft>,
            existingLogs: List<CallLogEntity>
        ): List<CdrCallLogDraft> {
            if (drafts.isEmpty()) return emptyList()
            val existingUuids = existingLogs
                .mapNotNull { it.cdrUuid?.takeIf(String::isNotBlank) }
                .toHashSet()
            val result = ArrayList<CdrCallLogDraft>(drafts.size)
            for (draft in drafts) {
                if (draft.cdrUuid.isNotBlank() && !existingUuids.add(draft.cdrUuid)) continue
                val draftKey = canonicalNumberKey(draft.number)
                val alreadyRecorded = existingLogs.any { row ->
                    val rowKey = canonicalNumberKey(row.number)
                    rowKey.isNotEmpty() &&
                        rowKey == draftKey &&
                        abs(row.timestampMillis - draft.timestampMillis) <= 120_000L &&
                        abs(row.durationSeconds - draft.durationSeconds) <= 8
                }
                if (alreadyRecorded) continue
                result.add(draft)
            }
            return result
        }
    }
}
