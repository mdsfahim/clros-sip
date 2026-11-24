package com.example.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import com.example.data.local.AppDatabase
import com.example.data.local.CallDirection
import com.example.data.local.CallLogEntity
import com.example.data.local.LocalContactEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext

data class ContactItem(
    val id: String,
    val localId: Long? = null,
    val name: String,
    val phoneNumber: String,
    val isFavorite: Boolean = false,
    val isDeviceContact: Boolean = false
)

/**
 * Coordinates Room-persisted call logs and local contacts alongside Android device contacts
 * (`ContactsContract`) whenever `READ_CONTACTS` permission is granted.
 */
class DialerRepository(context: Context) {

    private val appContext = context.applicationContext
    private val database = AppDatabase.getInstance(appContext)
    private val callLogDao = database.callLogDao()
    private val localContactDao = database.localContactDao()

    private val deviceContactsFlow = MutableStateFlow<List<ContactItem>>(emptyList())

    val callLogs: Flow<List<CallLogEntity>> = callLogDao.observeAllCallLogs()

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
                isFavorite = entity.isFavorite,
                isDeviceContact = false
            )
        }
        val existingNumbers = localMapped.map { normalizeDigits(it.phoneNumber) }.toHashSet()
        val dedupedDevice = deviceList.filter { item ->
            val key = normalizeDigits(item.phoneNumber)
            key.isNotEmpty() && !existingNumbers.contains(key)
        }
        (localMapped + dedupedDevice).sortedBy { it.name.lowercase() }
    }

    fun observeLogsForNumber(number: String): Flow<List<CallLogEntity>> {
        return callLogDao.observeLogsForNumber(number)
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

        val results = mutableListOf<ContactItem>()
        val seen = HashSet<String>()
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone._ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.STARRED
        )

        runCatching {
            appContext.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY} ASC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone._ID)
                val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY)
                val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val starIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.STARRED)

                while (cursor.moveToNext()) {
                    val id = if (idIdx >= 0) cursor.getString(idIdx) else continue
                    val name = if (nameIdx >= 0) cursor.getString(nameIdx)?.trim().orEmpty() else ""
                    val number = if (numIdx >= 0) cursor.getString(numIdx)?.trim().orEmpty() else ""
                    val starred = if (starIdx >= 0) cursor.getInt(starIdx) == 1 else false

                    if (name.isBlank() || number.isBlank()) continue
                    val dedupeKey = "${name.lowercase()}_${normalizeDigits(number)}"
                    if (seen.add(dedupeKey)) {
                        results.add(
                            ContactItem(
                                id = "device_$id",
                                localId = null,
                                name = name,
                                phoneNumber = number,
                                isFavorite = starred,
                                isDeviceContact = true
                            )
                        )
                    }
                }
            }
        }

        deviceContactsFlow.value = results
        true
    }

    suspend fun logCall(
        number: String,
        displayName: String?,
        direction: CallDirection,
        durationSeconds: Int,
        statusLabel: String
    ) {
        callLogDao.insertCallLog(
            CallLogEntity(
                number = number,
                displayName = displayName,
                direction = direction.name,
                durationSeconds = durationSeconds,
                statusLabel = statusLabel,
                timestampMillis = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteCallLogs(ids: List<Long>) {
        if (ids.isNotEmpty()) {
            callLogDao.deleteByIds(ids)
        }
    }

    suspend fun clearAllCallLogs() {
        callLogDao.clearAll()
    }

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
    }
}
