package com.example.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import com.example.data.local.AppDatabase
import com.example.data.local.CallDirection
import com.example.data.local.CallLogEntity
import com.example.data.local.CallRecordingEntity
import com.example.data.local.LocalContactEntity
import com.example.telecom.TelecomHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext
import java.io.File

data class ContactPhoneEntry(
    val number: String,
    val label: String = "Mobile"
)

data class ContactItem(
    val id: String,
    val localId: Long? = null,
    val name: String,
    val phoneNumber: String,
    val phoneNumbers: List<ContactPhoneEntry> = listOf(ContactPhoneEntry(phoneNumber)),
    val photoUri: String? = null,
    val isFavorite: Boolean = false,
    val isDeviceContact: Boolean = false,
    val accountSourceLabel: String = if (isDeviceContact) "Device" else "CLros Sip"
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
        val localMapped = localEntities.map { entity ->
            ContactItem(
                id = "local_${entity.id}",
                localId = entity.id,
                name = entity.name,
                phoneNumber = entity.phoneNumber,
                phoneNumbers = listOf(ContactPhoneEntry(entity.phoneNumber, "SIP")),
                photoUri = null,
                isFavorite = entity.isFavorite,
                isDeviceContact = false,
                accountSourceLabel = "CLros Sip"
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
    }

    val callLogs: Flow<List<CallLogEntity>> = combine(
        callLogDao.observeAllCallLogs(),
        deviceCallLogsFlow,
        contacts
    ) { sipLogs, simLogs, allContacts ->
        (sipLogs + simLogs)
            .sortedByDescending { it.timestampMillis }
            .map { log ->
                val matchedContact = allContacts.firstOrNull { item ->
                    item.phoneNumbers.any { entry -> numbersMatch(entry.number, log.number) }
                }
                if (matchedContact != null && matchedContact.name.isNotBlank()) {
                    log.copy(displayName = matchedContact.name)
                } else {
                    log
                }
            }
    }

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
                val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY)
                val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val typeIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.TYPE)
                val labelIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.LABEL)
                val photoIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.PHOTO_URI)
                val starIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.STARRED)
                val accTypeIdx = cursor.getColumnIndex(ContactsContract.RawContacts.ACCOUNT_TYPE)

                while (cursor.moveToNext()) {
                    val contactId = if (contactIdIdx >= 0) cursor.getString(contactIdIdx) else continue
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

                    if (name.isBlank() || number.isBlank()) continue
                    val normalized = canonicalNumberKey(number)
                    if (normalized.isEmpty()) continue

                    val typeLabel = ContactsContract.CommonDataKinds.Phone
                        .getTypeLabel(appContext.resources, phoneType, customLabel)
                        .toString()
                        .ifBlank { "Mobile" }

                    val acc = groupedByContact.getOrPut(contactId) {
                        ContactAccumulator(
                            contactId = contactId,
                            name = name,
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
        accountSlot: Int = 1
    ) {
        callLogDao.insertCallLog(
            CallLogEntity(
                number = number,
                displayName = displayName,
                direction = direction.name,
                durationSeconds = durationSeconds,
                statusLabel = statusLabel,
                timestampMillis = System.currentTimeMillis(),
                accountSlot = accountSlot.coerceIn(1, 3)
            )
        )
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
        callRecordingDao.insertRecording(
            CallRecordingEntity(
                filePath = filePath,
                callerNumber = callerNumber,
                callerName = callerName,
                accountSlot = accountSlot.coerceIn(1, 3),
                accountLabel = accountLabel,
                direction = direction.name,
                durationSeconds = durationSeconds,
                fileSizeBytes = fileSizeBytes,
                createdAtMillis = createdAtMillis
            )
        )
    }

    suspend fun deleteRecording(recording: CallRecordingEntity) = withContext(Dispatchers.IO) {
        runCatching {
            val file = File(recording.filePath)
            if (file.exists()) file.delete()
        }
        callRecordingDao.deleteById(recording.id)
    }

    val recordings: Flow<List<CallRecordingEntity>> = callRecordingDao.observeAllRecordings()

    suspend fun addLocalContact(name: String, phoneNumber: String) {
        val cleanName = name.trim()
        val cleanPhone = phoneNumber.trim()
        if (cleanName.isEmpty() || cleanPhone.isEmpty()) return
        localContactDao.insertContact(
            LocalContactEntity(
                name = cleanName,
                phoneNumber = cleanPhone
            )
        )
        callLogDao.updateDisplayNameForNumber(cleanPhone, cleanName)
    }

    suspend fun updateLocalContact(localId: Long, name: String, phoneNumber: String) {
        val cleanName = name.trim()
        val cleanPhone = phoneNumber.trim()
        if (cleanName.isEmpty() || cleanPhone.isEmpty()) return
        localContactDao.updateContact(localId, cleanName, cleanPhone)
        callLogDao.updateDisplayNameForNumber(cleanPhone, cleanName)
    }

    suspend fun toggleLocalFavorite(localId: Long, newFavorite: Boolean) {
        localContactDao.setFavorite(localId, newFavorite)
    }

    suspend fun deleteLocalContact(localId: Long) {
        localContactDao.deleteById(localId)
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
    }
}
