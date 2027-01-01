package com.clros.data

import android.Manifest
import android.content.ContentProviderOperation
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import com.clros.data.local.AppDatabase
import com.clros.data.local.CallDirection
import com.clros.data.local.CallLogEntity
import com.clros.data.local.CallNoteEntity
import com.clros.data.local.CallRecordingEntity
import com.clros.data.local.LocalContactEntity
import com.clros.data.local.ScheduledCallEntity
import com.clros.security.AppCryptoVault
import com.clros.sip.CdrCallLogDraft
import com.clros.sip.MAX_SIP_ACCOUNTS
import com.clros.telecom.RecordingStorageHelper
import com.clros.telecom.TelecomHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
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
    private val callNoteDao = database.callNoteDao()
    private val scheduledCallDao = database.scheduledCallDao()
    private val cachedDeviceContactDao = database.cachedDeviceContactDao()
    private val cachedDeviceCallLogDao = database.cachedDeviceCallLogDao()

    private val decryptedCallLogMemo = ConcurrentHashMap<Long, Pair<CallLogEntity, CallLogEntity>>()
    private val decryptedContactMemo = ConcurrentHashMap<Long, Pair<LocalContactEntity, LocalContactEntity>>()

    private val olderDeviceLogsFlow = MutableStateFlow<List<CallLogEntity>>(emptyList())
    private val _hasMoreDeviceCallLogs = MutableStateFlow(DeviceCacheSyncHelper.getHasMoreCallLogs(appContext))
    val hasMoreDeviceCallLogs: StateFlow<Boolean> = _hasMoreDeviceCallLogs.asStateFlow()
    private val _isLoadingOlderCallLogs = MutableStateFlow(false)
    val isLoadingOlderCallLogs: StateFlow<Boolean> = _isLoadingOlderCallLogs.asStateFlow()
    private val _hasLoadedCallLogs = MutableStateFlow(false)
    val hasLoadedCallLogs: StateFlow<Boolean> = _hasLoadedCallLogs.asStateFlow()
    @Volatile
    private var prewarmedCallLogs: List<CallLogEntity> = emptyList()

    fun currentCallLogsSnapshot(): List<CallLogEntity> = prewarmedCallLogs

    /**
     * Fast cold-start read of saved Room call logs (plain cached device logs first, then
     * decrypted SIP logs) without waiting for ContactsContract, CallLog.Calls, or full contact
     * table parsing.
     */
    suspend fun warmUpCallLogsCache() = withContext(Dispatchers.IO) {
        val includeDeviceLogs = TelecomHelper.isSimCallingEnabled(appContext) &&
            TelecomHelper.hasReadCallLogPermission(appContext)
        val cachedDeviceLogs = if (includeDeviceLogs) {
            cachedDeviceCallLogDao.getAllOnce().map(DeviceCacheSyncHelper::fromCachedCallLogEntity)
        } else {
            emptyList()
        }
        if (cachedDeviceLogs.isNotEmpty() && prewarmedCallLogs.isEmpty()) {
            prewarmedCallLogs = cachedDeviceLogs
            _hasLoadedCallLogs.value = true
        }
        val rawSipLogs = callLogDao.getAllCallLogsOnce()
        val sipLogs = if (rawSipLogs.isEmpty()) {
            emptyList()
        } else {
            AppCryptoVault.warmUp()
            rawSipLogs.map(::decryptCallLogMemoized)
        }
        val merged = mergeSipAndDeviceCallLogs(sipLogs, cachedDeviceLogs)
        if (merged.isNotEmpty() || prewarmedCallLogs.isEmpty()) {
            prewarmedCallLogs = merged
        }
        _hasLoadedCallLogs.value = true
    }

    private fun decryptCallLogMemoized(raw: CallLogEntity): CallLogEntity {
        val hit = decryptedCallLogMemo[raw.id]
        if (hit != null && hit.first == raw) return hit.second
        val dec = decryptCallLogEntity(raw)
        if (raw.id > 0L) decryptedCallLogMemo[raw.id] = raw to dec
        return dec
    }

    private fun decryptContactMemoized(raw: LocalContactEntity): LocalContactEntity {
        val hit = decryptedContactMemo[raw.id]
        if (hit != null && hit.first == raw) return hit.second
        val dec = decryptContactEntity(raw)
        if (raw.id > 0L) decryptedContactMemo[raw.id] = raw to dec
        return dec
    }

    private val deviceContactsFlow: Flow<List<ContactItem>> =
        cachedDeviceContactDao.observeAll()
            .distinctUntilChanged()
            .map { rows ->
                rows.map(DeviceCacheSyncHelper::fromCachedContactEntity)
            }
            .flowOn(Dispatchers.Default)

    private val deviceCallLogsFlow: Flow<List<CallLogEntity>> =
        combine(
            cachedDeviceCallLogDao.observeAll().distinctUntilChanged(),
            olderDeviceLogsFlow
        ) { cachedRows, olderRows ->
            val topRows = cachedRows.map(DeviceCacheSyncHelper::fromCachedCallLogEntity)
            if (olderRows.isEmpty()) {
                topRows
            } else {
                val seenIds = HashSet<Long>(topRows.size * 2)
                for (r in topRows) seenIds.add(r.id)
                val merged = ArrayList<CallLogEntity>(topRows.size + olderRows.size)
                merged.addAll(topRows)
                for (old in olderRows) {
                    if (seenIds.add(old.id)) merged.add(old)
                }
                merged
            }
        }
            .distinctUntilChanged()
            .flowOn(Dispatchers.Default)

    val callNotes: Flow<List<CallNoteEntity>> =
        callNoteDao.observeAllNotes().map { rows ->
            rows.map(::decryptCallNoteEntity)
        }.flowOn(Dispatchers.Default)

    val scheduledCalls: Flow<List<ScheduledCallEntity>> =
        scheduledCallDao.observeAllScheduledCalls().map { rows ->
            rows.map(::decryptScheduledCallEntity)
        }.flowOn(Dispatchers.Default)

    val contacts: Flow<List<ContactItem>> = combine(
        localContactDao.observeAllContacts().distinctUntilChanged(),
        deviceContactsFlow
    ) { localEntities, deviceList ->
        val localMapped = localEntities.map { rawEntity ->
            val entity = decryptContactMemoized(rawEntity)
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
    }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)

    val callLogs: Flow<List<CallLogEntity>> = combine(
        callLogDao.observeAllCallLogs().distinctUntilChanged(),
        deviceCallLogsFlow,
        contacts.onStart { emit(emptyList()) }
    ) { rawSipLogs, simLogs, allContacts ->
        val sipLogs = rawSipLogs.map(::decryptCallLogMemoized)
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

        mergeSipAndDeviceCallLogs(sipLogs, simLogs)
            .map { log ->
                val logKey = canonicalNumberKey(log.number)
                val resolvedName = if (logKey.isNotEmpty()) {
                    exactKeyToName[logKey]
                        ?: if (logKey.length >= 10) last10ToName[logKey.takeLast(10)] else null
                } else {
                    null
                }
                if (!resolvedName.isNullOrBlank() && resolvedName != log.displayName) {
                    log.copy(displayName = resolvedName)
                } else {
                    log
                }
            }
    }
        .distinctUntilChanged()
        .onEach { merged ->
            prewarmedCallLogs = merged
            if (!_hasLoadedCallLogs.value) {
                _hasLoadedCallLogs.value = true
            }
        }
        .flowOn(Dispatchers.Default)

    fun clearMemoryCaches() {
        decryptedCallLogMemo.clear()
        decryptedContactMemo.clear()
    }

    suspend fun clearDeviceContactsCache() = withContext(Dispatchers.IO) {
        cachedDeviceContactDao.clearAll()
        DeviceCacheSyncHelper.clearContactsFingerprint(appContext)
    }

    suspend fun clearDeviceCallLogsCache() = withContext(Dispatchers.IO) {
        olderDeviceLogsFlow.value = emptyList()
        prewarmedCallLogs = emptyList()
        _hasMoreDeviceCallLogs.value = false
        cachedDeviceCallLogDao.clearAll()
        DeviceCacheSyncHelper.clearCallLogsFingerprint(appContext)
    }

    suspend fun clearAllDeviceCaches() = withContext(Dispatchers.IO) {
        // Preserve any CLros-tagged SIP logs before clearing the device call log cache.
        val currentDeviceLogs = cachedDeviceCallLogDao.getAllOnce()
            .filterNot { it.isProvisional }
            .map(DeviceCacheSyncHelper::fromCachedCallLogEntity)
        if (currentDeviceLogs.isNotEmpty()) {
            importUntrackedDeviceSipLogsToRoom(currentDeviceLogs)
        }
        prewarmedCallLogs = emptyList()
        cachedDeviceCallLogDao.clearAll()
        cachedDeviceContactDao.clearAll()
        DeviceCacheSyncHelper.clearAllFingerprints(appContext)
    }

    /**
     * Immediately persists an incoming, outgoing, or missed SIM call into the plain local cache
     * when it ends/arrives so Recents updates instantaneously and survives immediate app closure.
     * Reconciled automatically once Android commits the authoritative system CallLog row.
     */
    suspend fun recordProvisionalSimCall(
        number: String,
        displayName: String?,
        direction: CallDirection,
        durationSeconds: Int,
        statusLabel: String,
        timestampMillis: Long,
        accountSlot: Int
    ) = withContext(Dispatchers.IO) {
        if (!TelecomHelper.isSimCallingEnabled(appContext)) return@withContext
        if (!TelecomHelper.hasReadCallLogPermission(appContext)) return@withContext
        if (number.isBlank()) return@withContext
        val provisional = DeviceCacheSyncHelper.createProvisionalSimCallEntity(
            number = number,
            displayName = displayName,
            direction = direction,
            durationSeconds = durationSeconds,
            statusLabel = statusLabel,
            timestampMillis = timestampMillis,
            accountSlot = accountSlot
        )
        cachedDeviceCallLogDao.upsert(provisional)
    }

    suspend fun refreshDeviceCallLogs(
        includeSystemSimLogs: Boolean,
        forceFull: Boolean = false
    ) = withContext(Dispatchers.IO) {
        if (!includeSystemSimLogs) {
            // Before clearing device logs when switching Default + SIP -> Only SIP, preserve any
            // CLros-tagged SIP logs that existed only in Android CallLog inside Room.
            val currentDeviceLogs = cachedDeviceCallLogDao.getAllOnce()
                .filterNot { it.isProvisional }
                .map(DeviceCacheSyncHelper::fromCachedCallLogEntity)
            if (currentDeviceLogs.isNotEmpty()) {
                importUntrackedDeviceSipLogsToRoom(currentDeviceLogs)
            }
            clearDeviceCallLogsCache()
            return@withContext
        }

        if (!TelecomHelper.hasReadCallLogPermission(appContext)) {
            clearDeviceCallLogsCache()
            return@withContext
        }

        val now = System.currentTimeMillis()
        val cachedCount = cachedDeviceCallLogDao.count()
        val provisionalRows = cachedDeviceCallLogDao.getProvisionalOnce()
        val hasExpiredProvisional = provisionalRows.any {
            now - it.timestampMillis > DeviceCacheSyncHelper.PROVISIONAL_TTL_MILLIS
        }
        val currentFingerprint = DeviceCacheSyncHelper.computeCallLogFingerprint(appContext, limit = STARTUP_CALL_LOG_LIMIT)
        val savedFingerprint = DeviceCacheSyncHelper.getSavedCallLogsFingerprint(appContext)

        if (!forceFull &&
            !hasExpiredProvisional &&
            !DeviceCacheSyncHelper.hasFingerprintChanged(savedFingerprint, currentFingerprint, cachedCount)
        ) {
            _hasMoreDeviceCallLogs.value = DeviceCacheSyncHelper.getHasMoreCallLogs(appContext)
            return@withContext
        }

        val fetchedLogs = TelecomHelper.readDeviceCallLogs(
            context = appContext,
            limit = STARTUP_CALL_LOG_LIMIT + 1,
            offset = 0
        )
        val hasMore = fetchedLogs.size > STARTUP_CALL_LOG_LIMIT
        val deviceLogs = if (hasMore) fetchedLogs.take(STARTUP_CALL_LOG_LIMIT) else fetchedLogs
        importUntrackedDeviceSipLogsToRoom(deviceLogs)
        val realCachedRows = deviceLogs.map { DeviceCacheSyncHelper.toCachedCallLogEntity(it, isProvisional = false) }
        val keptProvisional = DeviceCacheSyncHelper.reconcileProvisionalCallLogs(
            provisionalRows = provisionalRows,
            realSystemLogs = realCachedRows,
            nowMillis = now
        )
        cachedDeviceCallLogDao.replaceAll(keptProvisional + realCachedRows)
        _hasMoreDeviceCallLogs.value = hasMore
        DeviceCacheSyncHelper.saveHasMoreCallLogs(appContext, hasMore)
        if (currentFingerprint != null) {
            DeviceCacheSyncHelper.saveCallLogsFingerprint(appContext, currentFingerprint)
        }
    }

    /**
     * Loads the next batch of older device call logs beyond the initial [STARTUP_CALL_LOG_LIMIT]
     * strictly on demand when the user taps "Load older calls" in Recents.
     */
    suspend fun loadOlderDeviceCallLogs(pageSize: Int = CALL_LOG_PAGE_SIZE): Int = withContext(Dispatchers.IO) {
        if (!TelecomHelper.isSimCallingEnabled(appContext) || !TelecomHelper.hasReadCallLogPermission(appContext)) {
            _hasMoreDeviceCallLogs.value = false
            return@withContext 0
        }
        if (_isLoadingOlderCallLogs.value) return@withContext 0
        _isLoadingOlderCallLogs.value = true
        try {
            val existingCachedCount = cachedDeviceCallLogDao.getAllOnce().count { !it.isProvisional }
            val currentOlder = olderDeviceLogsFlow.value
            val offset = existingCachedCount + currentOlder.size
            val nextPage = TelecomHelper.readDeviceCallLogs(
                context = appContext,
                limit = pageSize + 1,
                offset = offset
            )
            val hasMore = nextPage.size > pageSize
            val batch = if (hasMore) nextPage.take(pageSize) else nextPage
            if (batch.isNotEmpty()) {
                val seenIds = currentOlder.mapTo(HashSet(currentOlder.size * 2)) { it.id }
                val uniqueNew = batch.filter { seenIds.add(it.id) }
                if (uniqueNew.isNotEmpty()) {
                    olderDeviceLogsFlow.value = currentOlder + uniqueNew
                }
            }
            _hasMoreDeviceCallLogs.value = hasMore
            DeviceCacheSyncHelper.saveHasMoreCallLogs(appContext, hasMore)
            batch.size
        } finally {
            _isLoadingOlderCallLogs.value = false
        }
    }

    /**
     * When Default Dialer + SIP mode is active, syncs device call logs using the fast fingerprint
     * check. Full bidirectional SIP-to-SIM backfill only runs when [runBackfill] is `true` (e.g.
     * mode switch or backup restore) so routine app launches/resumes stay instantaneous.
     */
    suspend fun syncLocalSipLogsToDeviceIfDefaultMode(runBackfill: Boolean = false): Int = withContext(Dispatchers.IO) {
        if (!TelecomHelper.isSimCallingEnabled(appContext)) {
            clearDeviceCallLogsCache()
            return@withContext 0
        }
        if (!TelecomHelper.hasReadCallLogPermission(appContext)) {
            clearDeviceCallLogsCache()
            return@withContext 0
        }
        if (!runBackfill) {
            refreshDeviceCallLogs(includeSystemSimLogs = true, forceFull = false)
            return@withContext 0
        }

        val localSipLogs = callLogDao.getAllCallLogsOnce().map(::decryptCallLogEntity)
        val inserted = TelecomHelper.backfillSipLogsToDevice(appContext, localSipLogs)
        refreshDeviceCallLogs(includeSystemSimLogs = true, forceFull = true)
        inserted
    }

    private suspend fun importUntrackedDeviceSipLogsToRoom(deviceLogs: List<CallLogEntity>) {
        val taggedDeviceSip = deviceLogs.filter { TelecomHelper.isTaggedDeviceSipLog(it) }
        if (taggedDeviceSip.isEmpty()) return
        val existingRoom = callLogDao.getAllCallLogsOnce().map(::decryptCallLogEntity)
        val missing = taggedDeviceSip.filter { dev ->
            existingRoom.none { room -> TelecomHelper.isDuplicateDeviceCallEntry(room, dev) }
        }
        if (missing.isEmpty()) return
        val toInsert = missing.map { dev ->
            encryptCallLogEntity(
                CallLogEntity(
                    number = dev.number,
                    displayName = dev.displayName,
                    direction = dev.direction,
                    durationSeconds = dev.durationSeconds,
                    statusLabel = dev.statusLabel,
                    timestampMillis = dev.timestampMillis,
                    accountSlot = dev.accountSlot.coerceIn(1, MAX_SIP_ACCOUNTS),
                    isCdrImported = false,
                    cdrUuid = null
                )
            )
        }
        callLogDao.insertCallLogs(toInsert)
    }

    suspend fun refreshDeviceContacts(forceFull: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        val hasPermission = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasPermission) {
            clearDeviceContactsCache()
            return@withContext false
        }

        val cachedCount = cachedDeviceContactDao.count()
        val currentFingerprint = DeviceCacheSyncHelper.computeContactsFingerprint(appContext)
        val savedFingerprint = DeviceCacheSyncHelper.getSavedContactsFingerprint(appContext)
        if (!forceFull &&
            !DeviceCacheSyncHelper.hasFingerprintChanged(savedFingerprint, currentFingerprint, cachedCount)
        ) {
            return@withContext true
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

        val refreshedContacts = groupedByContact.values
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
        val cachedEntities = refreshedContacts.map(DeviceCacheSyncHelper::toCachedContactEntity)
        cachedDeviceContactDao.replaceAll(cachedEntities)
        if (refreshedContacts.isNotEmpty()) {
            syncCachedDeviceCallLogNamesFromContacts(refreshedContacts)
        }
        if (currentFingerprint != null) {
            DeviceCacheSyncHelper.saveContactsFingerprint(appContext, currentFingerprint)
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
    ): Long = withContext(Dispatchers.IO) {
        val safeSlot = accountSlot.coerceIn(1, MAX_SIP_ACCOUNTS)
        val insertedId = callLogDao.insertCallLog(
            encryptCallLogEntity(
                CallLogEntity(
                    number = number,
                    displayName = displayName,
                    direction = direction.name,
                    durationSeconds = durationSeconds,
                    statusLabel = statusLabel,
                    timestampMillis = timestampMillis,
                    accountSlot = safeSlot,
                    isCdrImported = isCdrImported,
                    cdrUuid = cdrUuid
                )
            )
        )
        // In Default Dialer + SIP mode, mirror every SIP call into Android's device CallLog
        // just as native SIM calls are stored.
        if (TelecomHelper.isSimCallingEnabled(appContext)) {
            val wroteToDevice = TelecomHelper.writeSipCallLogToDevice(
                context = appContext,
                number = number,
                displayName = displayName,
                direction = direction,
                durationSeconds = durationSeconds,
                timestampMillis = timestampMillis,
                accountSlot = safeSlot
            )
            if (wroteToDevice) {
                DeviceCacheSyncHelper.clearCallLogsFingerprint(appContext)
            }
        }
        insertedId
    }

    /**
     * Compares server CDR drafts against BOTH local SIP call logs and Android system call logs,
     * returning only records that are missing from the device (mismatch). Returns empty when
     * device/system call logs and server logs are already matched.
     */
    suspend fun findUnmatchedCdrDrafts(drafts: List<CdrCallLogDraft>): List<CdrCallLogDraft> = withContext(Dispatchers.IO) {
        if (drafts.isEmpty()) return@withContext emptyList()
        val localLogs = callLogDao.getAllCallLogsOnce().map(::decryptCallLogEntity)
        val systemLogs = cachedDeviceCallLogDao.getAllOnce().map(DeviceCacheSyncHelper::fromCachedCallLogEntity)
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
        if (TelecomHelper.isSimCallingEnabled(appContext)) {
            val decryptedInserted = nonDuplicateDrafts.map { draft ->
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
            }
            val wrote = TelecomHelper.backfillSipLogsToDevice(appContext, decryptedInserted)
            if (wrote > 0) {
                refreshDeviceCallLogs(includeSystemSimLogs = true, forceFull = true)
            }
        }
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
            val rawNotes = callNoteDao.getAllNotesOnce()
            rawNotes.forEach { note ->
                val needsEncrypt = (note.number.isNotEmpty() && !AppCryptoVault.isEncrypted(note.number)) ||
                    (!note.displayName.isNullOrEmpty() && !AppCryptoVault.isEncrypted(note.displayName)) ||
                    (note.noteText.isNotEmpty() && !AppCryptoVault.isEncrypted(note.noteText))
                if (needsEncrypt) {
                    callNoteDao.insertOrUpdateNote(encryptCallNoteEntity(decryptCallNoteEntity(note)))
                }
            }

            val rawScheduled = scheduledCallDao.getAllScheduledCallsOnce()
            rawScheduled.forEach { item ->
                val needsEncrypt = (item.number.isNotEmpty() && !AppCryptoVault.isEncrypted(item.number)) ||
                    (!item.displayName.isNullOrEmpty() && !AppCryptoVault.isEncrypted(item.displayName)) ||
                    (item.note.isNotEmpty() && !AppCryptoVault.isEncrypted(item.note))
                if (needsEncrypt) {
                    scheduledCallDao.insertOrUpdate(encryptScheduledCallEntity(decryptScheduledCallEntity(item)))
                }
            }
        }
    }

    suspend fun deleteCallLogs(ids: List<Long>) = withContext(Dispatchers.IO) {
        val localIds = ids.filter { it > 0L }
        if (localIds.isNotEmpty()) {
            val deletedSipCopies = if (TelecomHelper.isSimCallingEnabled(appContext)) {
                callLogDao.getAllCallLogsOnce()
                    .filter { it.id in localIds }
                    .map(::decryptCallLogEntity)
            } else {
                emptyList()
            }
            callLogDao.deleteByIds(localIds)
            if (deletedSipCopies.isNotEmpty()) {
                val removedDevice = TelecomHelper.deleteMatchingDeviceSipCallLogs(appContext, deletedSipCopies)
                if (removedDevice > 0) {
                    refreshDeviceCallLogs(includeSystemSimLogs = true, forceFull = true)
                }
            }
        }
        val sysIds = ids.filter { it < 0L }
        if (sysIds.isNotEmpty()) {
            cachedDeviceCallLogDao.deleteByIds(sysIds)
            DeviceCacheSyncHelper.clearCallLogsFingerprint(appContext)
        }
    }

    suspend fun clearAllCallLogs() {
        callLogDao.clearAll()
    }

    // ── Call Notes CRUD ──────────────────────────────────────────────────────────

    suspend fun upsertCallNote(note: CallNoteEntity): Long = withContext(Dispatchers.IO) {
        callNoteDao.insertOrUpdateNote(
            encryptCallNoteEntity(
                note.copy(
                    noteText = note.noteText.trim(),
                    updatedAtMillis = System.currentTimeMillis()
                )
            )
        )
    }

    suspend fun deleteCallNoteById(id: Long) = withContext(Dispatchers.IO) {
        if (id > 0L) {
            callNoteDao.deleteById(id)
        }
    }

    // ── Scheduled Calls CRUD ─────────────────────────────────────────────────────

    suspend fun upsertScheduledCall(item: ScheduledCallEntity): Long = withContext(Dispatchers.IO) {
        scheduledCallDao.insertOrUpdate(
            encryptScheduledCallEntity(
                item.copy(
                    number = item.number.trim(),
                    displayName = item.displayName?.trim()?.takeIf { it.isNotBlank() },
                    note = item.note.trim()
                )
            )
        )
    }

    suspend fun getScheduledCallById(id: Long): ScheduledCallEntity? = withContext(Dispatchers.IO) {
        scheduledCallDao.getById(id)?.let(::decryptScheduledCallEntity)
    }

    suspend fun getAllScheduledCallsOnce(): List<ScheduledCallEntity> = withContext(Dispatchers.IO) {
        scheduledCallDao.getAllScheduledCallsOnce().map(::decryptScheduledCallEntity)
    }

    suspend fun markScheduledCallCompleted(id: Long, completed: Boolean = true) = withContext(Dispatchers.IO) {
        if (id > 0L) {
            scheduledCallDao.setCompleted(id, completed)
        }
    }

    suspend fun deleteScheduledCallById(id: Long) = withContext(Dispatchers.IO) {
        if (id > 0L) {
            scheduledCallDao.deleteById(id)
        }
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
                updateAllCallLogCachesDisplayName(cleanPhone, cleanName)
            }
            refreshDeviceContacts(forceFull = true)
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
        updateAllCallLogCachesDisplayName(cleanPhone, cleanName)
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
        updateAllCallLogCachesDisplayName(cleanPhone, cleanName)
    }

    private suspend fun updateAllCallLogCachesDisplayName(number: String, displayName: String) {
        val targetKey = canonicalNumberKey(number)
        if (targetKey.isEmpty()) return
        val encryptedName = AppCryptoVault.encrypt(displayName)
        callLogDao.getAllCallLogsOnce().forEach { row ->
            val decryptedNumber = AppCryptoVault.decrypt(row.number)
            if (canonicalNumberKey(decryptedNumber) == targetKey) {
                callLogDao.updateDisplayNameById(row.id, encryptedName)
                decryptedCallLogMemo.remove(row.id)
            }
        }
        cachedDeviceCallLogDao.getAllOnce().forEach { row ->
            if (canonicalNumberKey(row.number) == targetKey && row.displayName != displayName) {
                cachedDeviceCallLogDao.updateDisplayNameById(row.id, displayName)
            }
        }
        val currentOlder = olderDeviceLogsFlow.value
        if (currentOlder.isNotEmpty()) {
            val patchedOlder = patchCallLogDisplayNames(currentOlder, number, displayName)
            if (patchedOlder !== currentOlder) {
                olderDeviceLogsFlow.value = patchedOlder
            }
        }
        val currentPrewarmed = prewarmedCallLogs
        if (currentPrewarmed.isNotEmpty()) {
            prewarmedCallLogs = patchCallLogDisplayNames(currentPrewarmed, number, displayName)
        }
    }

    private suspend fun syncCachedDeviceCallLogNamesFromContacts(contactsList: List<ContactItem>) {
        val exactKeyToName = HashMap<String, String>(contactsList.size * 2)
        val last10ToName = HashMap<String, String>(contactsList.size * 2)
        for (item in contactsList) {
            val contactName = item.name.trim()
            if (contactName.isEmpty()) continue
            for (entry in item.phoneNumbers) {
                val key = canonicalNumberKey(entry.number)
                if (key.isEmpty()) continue
                exactKeyToName.putIfAbsent(key, contactName)
                if (key.length >= 10) {
                    last10ToName.putIfAbsent(key.takeLast(10), contactName)
                }
            }
        }
        if (exactKeyToName.isEmpty()) return

        cachedDeviceCallLogDao.getAllOnce().forEach { row ->
            val logKey = canonicalNumberKey(row.number)
            if (logKey.isEmpty()) return@forEach
            val resolvedName = exactKeyToName[logKey]
                ?: if (logKey.length >= 10) last10ToName[logKey.takeLast(10)] else null
            if (!resolvedName.isNullOrBlank() && resolvedName != row.displayName) {
                cachedDeviceCallLogDao.updateDisplayNameById(row.id, resolvedName)
            }
        }
        val currentOlder = olderDeviceLogsFlow.value
        if (currentOlder.isNotEmpty()) {
            var changed = false
            val updated = currentOlder.map { log ->
                val logKey = canonicalNumberKey(log.number)
                val resolvedName = if (logKey.isNotEmpty()) {
                    exactKeyToName[logKey]
                        ?: if (logKey.length >= 10) last10ToName[logKey.takeLast(10)] else null
                } else null
                if (!resolvedName.isNullOrBlank() && resolvedName != log.displayName) {
                    changed = true
                    log.copy(displayName = resolvedName)
                } else log
            }
            if (changed) olderDeviceLogsFlow.value = updated
        }
        val currentPrewarmed = prewarmedCallLogs
        if (currentPrewarmed.isNotEmpty()) {
            prewarmedCallLogs = currentPrewarmed.map { log ->
                val logKey = canonicalNumberKey(log.number)
                val resolvedName = if (logKey.isNotEmpty()) {
                    exactKeyToName[logKey]
                        ?: if (logKey.length >= 10) last10ToName[logKey.takeLast(10)] else null
                } else null
                if (!resolvedName.isNullOrBlank() && resolvedName != log.displayName) {
                    log.copy(displayName = resolvedName)
                } else log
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

    private fun encryptCallNoteEntity(entity: CallNoteEntity): CallNoteEntity = entity.copy(
        number = AppCryptoVault.encrypt(entity.number),
        displayName = AppCryptoVault.encryptNullable(entity.displayName),
        noteText = AppCryptoVault.encrypt(entity.noteText)
    )

    private fun decryptCallNoteEntity(entity: CallNoteEntity): CallNoteEntity = entity.copy(
        number = AppCryptoVault.decrypt(entity.number),
        displayName = AppCryptoVault.decryptNullable(entity.displayName),
        noteText = AppCryptoVault.decrypt(entity.noteText)
    )

    private fun encryptScheduledCallEntity(entity: ScheduledCallEntity): ScheduledCallEntity = entity.copy(
        number = AppCryptoVault.encrypt(entity.number),
        displayName = AppCryptoVault.encryptNullable(entity.displayName),
        note = AppCryptoVault.encrypt(entity.note)
    )

    private fun decryptScheduledCallEntity(entity: ScheduledCallEntity): ScheduledCallEntity = entity.copy(
        number = AppCryptoVault.decrypt(entity.number),
        displayName = AppCryptoVault.decryptNullable(entity.displayName),
        note = AppCryptoVault.decrypt(entity.note)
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
            cachedDeviceCallLogDao.deleteByIds(negativeIds)
            refreshDeviceCallLogs(includeSystemSimLogs = true, forceFull = true)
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
            refreshDeviceContacts(forceFull = true)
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
            refreshDeviceContacts(forceFull = true)
        }
        deleted
    }

    companion object {
        const val STARTUP_CALL_LOG_LIMIT = 300
        const val CALL_LOG_PAGE_SIZE = 300

        @Volatile
        private var INSTANCE: DialerRepository? = null

        fun getInstance(context: Context): DialerRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: DialerRepository(context.applicationContext).also { INSTANCE = it }
            }
        }

        fun normalizeDigits(input: String): String {
            return input.filter { it.isDigit() }
        }

        fun canonicalNumberKey(input: String): String {
            return BangladeshNumberUtils.canonicalKey(input)
        }

        fun numbersMatch(a: String, b: String): Boolean {
            return BangladeshNumberUtils.numbersMatch(a, b)
        }

        internal fun patchCallLogDisplayNames(
            logs: List<CallLogEntity>,
            targetNumber: String,
            displayName: String
        ): List<CallLogEntity> {
            val targetKey = canonicalNumberKey(targetNumber)
            val cleanName = displayName.trim()
            if (targetKey.isEmpty() || cleanName.isEmpty() || logs.isEmpty()) return logs
            var changed = false
            val patched = logs.map { log ->
                if (canonicalNumberKey(log.number) == targetKey && log.displayName != cleanName) {
                    changed = true
                    log.copy(displayName = cleanName)
                } else {
                    log
                }
            }
            return if (changed) patched else logs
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

        /**
         * Merges Room SIP call logs with Android device CallLog rows in descending timestamp order.
         * Any device CallLog entry that was written by CLros Sip (`device_sip_slot_` marker) and
         * already exists in Room [sipLogs] is skipped so SIP calls never appear twice while Room
         * keeps authoritative SIP metadata (`id > 0L`, `statusLabel`, and note links).
         */
        internal fun mergeSipAndDeviceCallLogs(
            sipLogs: List<CallLogEntity>,
            deviceLogs: List<CallLogEntity>
        ): List<CallLogEntity> {
            if (deviceLogs.isEmpty()) return sipLogs.sortedByDescending { it.timestampMillis }
            if (sipLogs.isEmpty()) return deviceLogs.sortedByDescending { it.timestampMillis }
            val filteredDevice = deviceLogs.filter { dev ->
                if (!TelecomHelper.isTaggedDeviceSipLog(dev)) return@filter true
                sipLogs.none { room -> TelecomHelper.isDuplicateDeviceCallEntry(room, dev) }
            }
            return (sipLogs + filteredDevice).sortedByDescending { it.timestampMillis }
        }

        /**
         * Pairs each [CallLogEntity] with at most one saved [CallNoteEntity] (returning a map of
         * `callLog.id -> CallNoteEntity`). Matches exact `callLogId` first, then performs global
         * minimum-distance 1-to-1 matching within the call span (`[start - 15s, end + 25s]`) so a
         * note from an earlier call never attaches to a subsequent call to the same number.
         */
        fun pairNotesWithLogs(
            logs: List<CallLogEntity>,
            notes: List<CallNoteEntity>
        ): Map<Long, CallNoteEntity> {
            val activeNotes = notes.filter { it.noteText.isNotBlank() }
            if (logs.isEmpty() || activeNotes.isEmpty()) return emptyMap()

            val result = LinkedHashMap<Long, CallNoteEntity>()
            val usedNoteIds = HashSet<Long>()

            // Pass 1: exact callLogId link
            val notesByLogId = activeNotes
                .filter { it.callLogId != null }
                .sortedByDescending { it.updatedAtMillis }
                .associateBy { it.callLogId!! }
            for (log in logs) {
                val exact = notesByLogId[log.id]
                if (exact != null && usedNoteIds.add(exact.id)) {
                    result[log.id] = exact
                }
            }

            // Pass 2: global minimum-distance 1-to-1 matching by canonical number & call span
            val remainingNotes = activeNotes.filter { it.id !in usedNoteIds && it.callLogId == null }
            val remainingLogs = logs.filter { !result.containsKey(it.id) }
            if (remainingNotes.isEmpty() || remainingLogs.isEmpty()) return result

            data class CandidatePair(
                val logId: Long,
                val note: CallNoteEntity,
                val startDistanceMillis: Long,
                val endDistanceMillis: Long
            )

            val candidates = ArrayList<CandidatePair>()
            for (log in remainingLogs) {
                val logKey = canonicalNumberKey(log.number)
                if (logKey.isEmpty()) continue
                val callEndMillis = log.timestampMillis + (log.durationSeconds.coerceAtLeast(0) * 1000L)
                val windowStart = log.timestampMillis - 15_000L
                val windowEnd = callEndMillis + 25_000L
                for (note in remainingNotes) {
                    if (canonicalNumberKey(note.number) != logKey) continue
                    if (note.callTimestampMillis in windowStart..windowEnd) {
                        candidates.add(
                            CandidatePair(
                                logId = log.id,
                                note = note,
                                startDistanceMillis = abs(note.callTimestampMillis - log.timestampMillis),
                                endDistanceMillis = abs(note.callTimestampMillis - callEndMillis)
                            )
                        )
                    }
                }
            }

            val sortedCandidates = candidates.sortedWith(
                compareBy<CandidatePair>(
                    { it.startDistanceMillis },
                    { it.endDistanceMillis },
                    { -it.note.updatedAtMillis }
                )
            )
            for (candidate in sortedCandidates) {
                if (result.containsKey(candidate.logId)) continue
                if (!usedNoteIds.add(candidate.note.id)) continue
                result[candidate.logId] = candidate.note
            }
            return result
        }
    }
}
