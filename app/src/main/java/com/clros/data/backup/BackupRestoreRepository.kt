package com.clros.data.backup

import android.content.Context
import android.net.Uri
import com.clros.BuildConfig
import com.clros.callerid.CallerIdPrefs
import com.clros.callerid.SpamHandlingMode
import com.clros.data.BangladeshNumberUtils
import com.clros.data.DualSimCallButtonStyle
import com.clros.data.SecureSessionStore
import com.clros.data.SipNotificationDisplayMode
import com.clros.data.local.AppDatabase
import com.clros.data.local.CallDirection
import com.clros.data.local.CallLogEntity
import com.clros.diagnostics.DiagnosticErrorLogger
import com.clros.security.AppCryptoVault
import com.clros.security.ScreenPrivacyController
import com.clros.simbalance.BdSimOperator
import com.clros.simbalance.SimBalanceConsent
import com.clros.simbalance.SimBalanceMode
import com.clros.sip.AppCallingMode
import com.clros.sip.FloatingOverlayStyle
import com.clros.sip.FloatingOverlayThemeMode
import com.clros.sip.MAX_SIP_ACCOUNTS
import com.clros.sip.MizuBalanceStore
import com.clros.sip.SIP_DEFAULT_DOMAIN
import com.clros.sip.SipAccountConfig
import com.clros.sip.SipAudioCodecItem
import com.clros.sip.SipBalanceConsent
import com.clros.sip.SipTransportProtocol
import com.clros.sip.resolveAccountDisplayName
import com.clros.telecom.TelecomHelper
import com.clros.ui.components.DialerHeightConfig
import com.clros.ui.theme.AppColorSource
import com.clros.ui.theme.AppCustomColorShade
import com.clros.ui.theme.AppThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs

/**
 * Coordinates snapshot collection, password-encrypted export, and atomic Merge/Replace restore
 * across Room Call Logs, SecureSessionStore SIP accounts & settings, MizuBalanceStore, and
 * CallerIdPrefs.
 */
class BackupRestoreRepository(context: Context) {

    private val appContext = context.applicationContext
    private val database = AppDatabase.getInstance(appContext)
    private val callLogDao = database.callLogDao()
    private val sessionStore = SecureSessionStore(appContext)
    private val mizuBalanceStore = MizuBalanceStore(appContext)
    private val callerIdPrefs = CallerIdPrefs(appContext)

    fun getLocationConfig(): BackupLocationConfig = BackupLocationConfig(
        customTreeUri = sessionStore.getBackupCustomTreeUri(),
        customFolderLabel = sessionStore.getBackupCustomFolderLabel()
    )

    fun saveCustomLocation(treeUri: Uri, label: String): BackupLocationConfig {
        sessionStore.setBackupCustomLocation(treeUri.toString(), label)
        return getLocationConfig()
    }

    fun resetLocationToDefault(): BackupLocationConfig {
        sessionStore.setBackupCustomLocation(null, null)
        return getLocationConfig()
    }

    fun getDefaultBaseName(): String = sessionStore.getBackupDefaultBaseName()

    fun saveDefaultBaseName(name: String) {
        sessionStore.setBackupDefaultBaseName(name)
    }

    suspend fun listPreviousBackups(): BackupListResult = withContext(Dispatchers.IO) {
        BackupStorageGateway.listPreviousBackups(appContext, getLocationConfig())
    }

    suspend fun inspectPickedBackupFile(uri: Uri): BackupFileEntry = withContext(Dispatchers.IO) {
        BackupStorageGateway.inspectPickedBackupEntry(appContext, uri)
    }

    suspend fun createAndSaveBackup(
        categories: BackupCategories,
        baseName: String,
        password: String
    ): BackupWriteResult = withContext(Dispatchers.IO) {
        if (!categories.hasAnySelected) {
            return@withContext BackupWriteResult.Failure("Select at least one category to back up")
        }
        val location = getLocationConfig()
        if (!location.isCustomFolder && !BackupStorageGateway.hasLegacyDefaultStoragePermission(appContext)) {
            return@withContext BackupWriteResult.LegacyStoragePermissionRequired
        }

        val now = System.currentTimeMillis()
        val sanitizedBase = BackupFileNameFormatter.sanitizeBaseName(baseName)
        sessionStore.setBackupDefaultBaseName(sanitizedBase)

        val payload = collectPayload(categories)
        val encoded = runCatching {
            BackupCryptoCodec.sealPayload(
                payload = payload,
                password = password,
                appVersion = BuildConfig.VERSION_NAME,
                createdAtMillis = now
            )
        }.getOrElse { err ->
            return@withContext BackupWriteResult.Failure(err.message ?: "Failed to encrypt backup")
        }

        val fileName = BackupFileNameFormatter.formatTimestampedFileName(sanitizedBase, now)
        BackupStorageGateway.writeBackup(
            context = appContext,
            location = location,
            desiredFileName = fileName,
            encodedEnvelope = encoded
        )
    }

    suspend fun decryptBackupFile(
        uriString: String,
        password: String
    ): BackupOpenResult = withContext(Dispatchers.IO) {
        val rawText = BackupStorageGateway.readBackupFileText(appContext, uriString)
            .getOrElse { err ->
                return@withContext BackupOpenResult.Failure(err.message ?: "Unable to read backup file")
            }
        BackupCryptoCodec.openPayload(rawText, password)
    }

    suspend fun deleteBackupFile(entry: BackupFileEntry): Boolean = withContext(Dispatchers.IO) {
        BackupStorageGateway.deleteBackupEntry(appContext, entry)
    }

    suspend fun applyRestoredPayload(
        payload: BackupPayload,
        mode: BackupRestoreMode
    ): BackupRestoreSummary = withContext(Dispatchers.IO) {
        var restoredLogs = 0
        var skippedDuplicateLogs = 0
        var restoredAccounts = 0
        var skippedAccounts = 0
        var restoredSettings = false

        if (payload.categories.callLogs) {
            val (inserted, skipped) = applyCallLogsRestore(payload.callLogs, mode)
            restoredLogs = inserted
            skippedDuplicateLogs = skipped
        }

        if (payload.categories.sipAccounts) {
            val (appliedCount, skippedCount) = applySipAccountsRestore(payload.sipAccounts, mode)
            restoredAccounts = appliedCount
            skippedAccounts = skippedCount
        }

        if (payload.categories.appSettings && payload.appSettings != null) {
            applyAppSettingsRestore(payload.appSettings, mode)
            restoredSettings = true
        }

        BackupRestoreSummary(
            restoredCallLogs = restoredLogs,
            skippedDuplicateCallLogs = skippedDuplicateLogs,
            restoredSipAccounts = restoredAccounts,
            skippedSipAccounts = skippedAccounts,
            restoredSettings = restoredSettings
        )
    }

    private suspend fun collectPayload(categories: BackupCategories): BackupPayload {
        val callLogs = if (categories.callLogs) collectCallLogsForBackup() else emptyList()
        val sipAccounts = if (categories.sipAccounts) collectSipAccountsForBackup() else emptyList()
        val appSettings = if (categories.appSettings) collectAppSettingsForBackup() else null
        return BackupPayload(
            categories = categories,
            callLogs = callLogs,
            sipAccounts = sipAccounts,
            appSettings = appSettings
        )
    }

    private suspend fun collectCallLogsForBackup(): List<BackupCallLogItem> {
        val roomDecrypted = callLogDao.getAllCallLogsOnce().map { entity ->
            entity.copy(
                number = AppCryptoVault.decrypt(entity.number),
                displayName = AppCryptoVault.decryptNullable(entity.displayName),
                statusLabel = AppCryptoVault.decrypt(entity.statusLabel),
                cdrUuid = AppCryptoVault.decryptNullable(entity.cdrUuid)
            )
        }
        val deviceLogs = if (TelecomHelper.hasReadCallLogPermission(appContext)) {
            runCatching { TelecomHelper.readDeviceCallLogs(appContext) }.getOrDefault(emptyList())
        } else {
            emptyList()
        }

        val combined = ArrayList<CallLogEntity>(roomDecrypted.size + deviceLogs.size)
        combined.addAll(roomDecrypted)
        for (dev in deviceLogs) {
            if (dev.number.isBlank()) continue
            val isDup = combined.any { existing -> isDuplicateCallLog(existing, dev) }
            if (!isDup) {
                combined.add(dev)
            }
        }

        return combined
            .sortedByDescending { it.timestampMillis }
            .take(BackupCryptoCodec.MAX_CALL_LOGS_RESTORE)
            .map { row ->
                BackupCallLogItem(
                    number = row.number,
                    displayName = row.displayName,
                    direction = row.direction,
                    durationSeconds = row.durationSeconds.coerceAtLeast(0),
                    statusLabel = row.statusLabel,
                    timestampMillis = row.timestampMillis.coerceAtLeast(0L),
                    accountSlot = row.accountSlot.coerceIn(1, MAX_SIP_ACCOUNTS),
                    isCdrImported = row.isCdrImported,
                    cdrUuid = row.cdrUuid
                )
            }
    }

    private fun collectSipAccountsForBackup(): List<BackupSipAccountItem> {
        val accounts = sessionStore.getSavedSession()?.accounts.orEmpty()
        val pausedIds = sessionStore.getPausedSipAccountIds()
        return accounts.take(MAX_SIP_ACCOUNTS).map { acc ->
            BackupSipAccountItem(
                id = acc.id,
                displayName = acc.displayName,
                username = acc.username,
                authUsername = acc.authUsername,
                password = acc.password,
                serverDomain = acc.serverDomain,
                serverPort = acc.effectivePort,
                outboundProxy = acc.outboundProxy,
                transport = acc.transport.name,
                receiveIncomingCalls = acc.receiveIncomingCalls,
                keepAliveInBackground = acc.keepAliveInBackground,
                isPaused = acc.id in pausedIds,
                billingPasswordOverride = sessionStore.getBillingPasswordOverride(acc.id),
                balanceConsent = sessionStore.getBalanceConsent(acc.id).name,
                mizuApiUrl = mizuBalanceStore.getApiUrl(acc.id)
            )
        }
    }

    private fun collectAppSettingsForBackup(): BackupAppSettings {
        val codecs = sessionStore.getAudioCodecPreferences()?.map {
            BackupAudioCodecPref(
                mimeType = it.mimeType,
                clockRate = it.clockRate,
                channels = it.channels,
                enabled = it.enabled
            )
        }
        return BackupAppSettings(
            callingMode = sessionStore.getCallingMode().name,
            sipFeatureEnabled = sessionStore.isSipFeatureEnabled(),
            universalSipBalanceEnabled = mizuBalanceStore.isEnabled(),
            sipNotificationDisplayMode = sessionStore.getSipNotificationDisplayMode().name,
            hideSipUsernameInNotification = sessionStore.isHideSipUsernameInNotification(),
            showSimBalanceOnNotification = sessionStore.isShowSimBalanceOnNotification(),
            includeSimPacksOnNotification = sessionStore.isIncludeSimPacksOnNotification(),
            autoRecordCalls = sessionStore.isAutoRecordEnabled(),
            noiseCancellationEnabled = sessionStore.isNoiseCancellationEnabled(),
            audioCodecs = codecs,
            dialpadHeightScale = sessionStore.getDialpadHeightScale(),
            dualSimCallButtonStyle = sessionStore.getDualSimCallButtonStyle().name,
            navigationBarStyle = sessionStore.getNavigationBarStyle().name,
            recentCallsInfoStyle = sessionStore.getRecentCallsInfoStyle().name,
            incomingCallVibrationEnabled = sessionStore.isIncomingCallVibrationEnabled(),
            incomingCallVibrationStyle = sessionStore.getIncomingCallVibrationStyle().name,
            callEventVibrationEnabled = sessionStore.isCallEventVibrationEnabled(),
            callEventVibrationStyle = sessionStore.getCallEventVibrationStyle().name,
            themeMode = sessionStore.getAppThemeMode().name,
            colorSource = sessionStore.getAppColorSource().name,
            customColorShade = sessionStore.getCustomColorShade().name,
            floatingOverlayEnabled = sessionStore.isFloatingOverlayEnabled(),
            floatingOverlayStyle = sessionStore.getFloatingOverlayStyle().name,
            floatingOverlayThemeMode = sessionStore.getFloatingOverlayThemeMode().name,
            screenPrivacyLockEnabled = sessionStore.isScreenPrivacyLockEnabled(),
            diagnosticLoggingEnabled = sessionStore.isDiagnosticLoggingEnabled(),
            simBalanceConsent = sessionStore.getSimBalanceConsent().name,
            simOperatorSelections = sessionStore.getSimOperatorSelections().mapValues { it.value.name },
            simBalanceModes = sessionStore.getSimBalanceModes().mapValues { it.value.name },
            blockedNumbers = sessionStore.getBlockedNumbers().toList(),
            spamNumbers = sessionStore.getSpamNumbers().toList(),
            callerIdAutoLookup = callerIdPrefs.isAutoLookupEnabled(),
            callerIdSpamMode = callerIdPrefs.getSpamHandlingMode().name,
            callerIdCountryIso = callerIdPrefs.getCountryIso()
        )
    }

    private suspend fun applyCallLogsRestore(
        items: List<BackupCallLogItem>,
        mode: BackupRestoreMode
    ): Pair<Int, Int> {
        val normalizedIncoming = items.mapNotNull { item ->
            val number = item.number.trim()
            if (number.isEmpty()) return@mapNotNull null
            val dir = runCatching { CallDirection.valueOf(item.direction.trim()) }
                .getOrDefault(CallDirection.OUTGOING)
            CallLogEntity(
                number = number,
                displayName = item.displayName?.trim()?.takeIf { it.isNotEmpty() },
                direction = dir.name,
                durationSeconds = item.durationSeconds.coerceAtLeast(0),
                statusLabel = item.statusLabel.ifBlank { dir.name },
                timestampMillis = item.timestampMillis.coerceAtLeast(0L),
                accountSlot = item.accountSlot.coerceIn(1, MAX_SIP_ACCOUNTS),
                isCdrImported = item.isCdrImported,
                cdrUuid = item.cdrUuid?.trim()?.takeIf { it.isNotEmpty() }
            )
        }

        if (mode == BackupRestoreMode.REPLACE) {
            callLogDao.clearAll()
            if (normalizedIncoming.isEmpty()) return 0 to 0
            val encrypted = normalizedIncoming.map(::encryptEntity)
            callLogDao.insertCallLogs(encrypted)
            return normalizedIncoming.size to 0
        }

        val existingDecrypted = callLogDao.getAllCallLogsOnce().map { row ->
            row.copy(
                number = AppCryptoVault.decrypt(row.number),
                displayName = AppCryptoVault.decryptNullable(row.displayName),
                statusLabel = AppCryptoVault.decrypt(row.statusLabel),
                cdrUuid = AppCryptoVault.decryptNullable(row.cdrUuid)
            )
        }
        val toInsert = mutableListOf<CallLogEntity>()
        val runningKnown = existingDecrypted.toMutableList()
        var skipped = 0

        for (candidate in normalizedIncoming) {
            val dup = runningKnown.any { existing -> isDuplicateCallLog(existing, candidate) }
            if (dup) {
                skipped++
            } else {
                toInsert.add(candidate)
                runningKnown.add(candidate)
            }
        }
        if (toInsert.isNotEmpty()) {
            callLogDao.insertCallLogs(toInsert.map(::encryptEntity))
        }
        return toInsert.size to skipped
    }

    private fun applySipAccountsRestore(
        incomingItems: List<BackupSipAccountItem>,
        mode: BackupRestoreMode
    ): Pair<Int, Int> {
        val validIncoming = incomingItems.mapNotNull { item ->
            val username = item.username.trim()
            val password = item.password
            if (username.isEmpty() || password.isEmpty()) return@mapNotNull null
            val domain = item.serverDomain.trim().ifBlank { SIP_DEFAULT_DOMAIN }
            val transport = SipTransportProtocol.fromNameOrDefault(item.transport)
            val port = item.serverPort.takeIf { it in 1..65535 } ?: transport.defaultPort
            val resolvedId = item.id.trim().ifBlank {
                "acc_${username}_${domain}".replace(Regex("[^A-Za-z0-9_.-]"), "_")
            }
            val cfg = SipAccountConfig(
                id = resolvedId,
                displayName = resolveAccountDisplayName(item.displayName, username),
                username = username,
                authUsername = item.authUsername.trim(),
                password = password,
                serverDomain = domain,
                serverPort = port,
                outboundProxy = item.outboundProxy.trim(),
                transport = transport,
                receiveIncomingCalls = item.receiveIncomingCalls,
                keepAliveInBackground = item.keepAliveInBackground
            )
            cfg to item
        }

        if (mode == BackupRestoreMode.REPLACE) {
            val previousIds = sessionStore.getSavedSession()?.accounts.orEmpty().map { it.id }
            previousIds.forEach { sessionStore.clearBillingDataForAccount(it) }
            val capped = validIncoming.take(MAX_SIP_ACCOUNTS)
            val configs = capped.map { it.first }
            if (configs.isEmpty()) {
                sessionStore.clearSession()
                return 0 to (validIncoming.size - capped.size).coerceAtLeast(0)
            }
            sessionStore.saveAccounts(configs, rememberMe = true)
            val pausedSet = capped.filter { it.second.isPaused }.mapTo(LinkedHashSet()) { it.first.id }
            sessionStore.setPausedSipAccountIds(pausedSet)
            applyAccountExtras(capped)
            return capped.size to (validIncoming.size - capped.size).coerceAtLeast(0)
        }

        val existingAccounts = sessionStore.getSavedSession()?.accounts.orEmpty().toMutableList()
        val pausedSet = sessionStore.getPausedSipAccountIds().toMutableSet()
        val appliedPairs = mutableListOf<Pair<SipAccountConfig, BackupSipAccountItem>>()
        var restoredCount = 0
        var skippedCount = 0

        for ((cfg, meta) in validIncoming) {
            val existingIdx = existingAccounts.indexOfFirst {
                it.id == cfg.id ||
                    (it.username.equals(cfg.username, ignoreCase = true) &&
                        it.serverDomain.equals(cfg.serverDomain, ignoreCase = true))
            }
            if (existingIdx >= 0) {
                val keptId = existingAccounts[existingIdx].id
                val updated = cfg.copy(id = keptId)
                existingAccounts[existingIdx] = updated
                if (meta.isPaused) pausedSet.add(keptId) else pausedSet.remove(keptId)
                appliedPairs.add(updated to meta)
                restoredCount++
            } else if (existingAccounts.size < MAX_SIP_ACCOUNTS) {
                existingAccounts.add(cfg)
                if (meta.isPaused) pausedSet.add(cfg.id)
                appliedPairs.add(cfg to meta)
                restoredCount++
            } else {
                skippedCount++
            }
        }

        if (existingAccounts.isNotEmpty()) {
            sessionStore.saveAccounts(existingAccounts, rememberMe = true)
            sessionStore.setPausedSipAccountIds(pausedSet)
            applyAccountExtras(appliedPairs)
        }
        return restoredCount to skippedCount
    }

    private fun applyAccountExtras(pairs: List<Pair<SipAccountConfig, BackupSipAccountItem>>) {
        for ((cfg, meta) in pairs) {
            meta.billingPasswordOverride?.let { pass ->
                sessionStore.setBillingPasswordOverride(cfg.id, pass)
            }
            val consent = SipBalanceConsent.fromStoredOrDefault(meta.balanceConsent)
            sessionStore.setBalanceConsent(cfg.id, consent)
            if (meta.mizuApiUrl.isNotBlank()) {
                mizuBalanceStore.setApiUrl(cfg.id, meta.mizuApiUrl)
            }
        }
    }

    private fun applyAppSettingsRestore(
        settings: BackupAppSettings,
        mode: BackupRestoreMode
    ) {
        settings.callingMode?.let { raw ->
            runCatching { AppCallingMode.valueOf(raw) }.getOrNull()?.let { callingMode ->
                if (callingMode != AppCallingMode.UNSET) {
                    sessionStore.setCallingMode(callingMode)
                }
            }
        }
        settings.sipFeatureEnabled?.let { sessionStore.setSipFeatureEnabled(it) }
        settings.universalSipBalanceEnabled?.let { mizuBalanceStore.setEnabled(it) }
        settings.sipNotificationDisplayMode?.let { raw ->
            SipNotificationDisplayMode.entries.firstOrNull { it.name == raw }
                ?.let(sessionStore::setSipNotificationDisplayMode)
        }
        settings.hideSipUsernameInNotification?.let { sessionStore.setHideSipUsernameInNotification(it) }
        settings.showSimBalanceOnNotification?.let { sessionStore.setShowSimBalanceOnNotification(it) }
        settings.includeSimPacksOnNotification?.let { sessionStore.setIncludeSimPacksOnNotification(it) }
        settings.autoRecordCalls?.let { sessionStore.setAutoRecordEnabled(it) }
        settings.noiseCancellationEnabled?.let { sessionStore.setNoiseCancellationEnabled(it) }
        settings.audioCodecs?.takeIf { it.isNotEmpty() }?.let { list ->
            val mapped = list.map {
                SipAudioCodecItem(
                    mimeType = it.mimeType,
                    clockRate = it.clockRate,
                    channels = it.channels,
                    enabled = it.enabled
                )
            }
            sessionStore.setAudioCodecPreferences(mapped)
        }
        settings.dialpadHeightScale?.let { sessionStore.setDialpadHeightScale(it) }
        settings.dualSimCallButtonStyle?.let { raw ->
            runCatching { DualSimCallButtonStyle.valueOf(raw) }.getOrNull()
                ?.let(sessionStore::setDualSimCallButtonStyle)
        }
        settings.navigationBarStyle?.let { raw ->
            com.clros.data.NavigationBarStyle.fromNameOrDefault(raw)
                .let(sessionStore::setNavigationBarStyle)
        }
        settings.recentCallsInfoStyle?.let { raw ->
            com.clros.data.RecentCallsInfoStyle.fromNameOrDefault(raw)
                .let(sessionStore::setRecentCallsInfoStyle)
        }
        settings.incomingCallVibrationEnabled?.let(sessionStore::setIncomingCallVibrationEnabled)
        settings.incomingCallVibrationStyle?.let { raw ->
            com.clros.telecom.IncomingVibrationStyle.fromNameOrDefault(raw)
                .let(sessionStore::setIncomingCallVibrationStyle)
        }
        settings.callEventVibrationEnabled?.let(sessionStore::setCallEventVibrationEnabled)
        settings.callEventVibrationStyle?.let { raw ->
            com.clros.telecom.CallEventVibrationStyle.fromNameOrDefault(raw)
                .let(sessionStore::setCallEventVibrationStyle)
        }
        settings.themeMode?.let { raw ->
            runCatching { AppThemeMode.valueOf(raw) }.getOrNull()
                ?.let(sessionStore::setAppThemeMode)
        }
        settings.colorSource?.let { raw ->
            runCatching { AppColorSource.valueOf(raw) }.getOrNull()
                ?.let(sessionStore::setAppColorSource)
        }
        settings.customColorShade?.let { raw ->
            AppCustomColorShade.fromNameOrDefault(raw).let(sessionStore::setCustomColorShade)
        }
        settings.floatingOverlayEnabled?.let { sessionStore.setFloatingOverlayEnabled(it) }
        settings.floatingOverlayStyle?.let { raw ->
            FloatingOverlayStyle.fromNameOrDefault(raw).let(sessionStore::setFloatingOverlayStyle)
        }
        settings.floatingOverlayThemeMode?.let { raw ->
            FloatingOverlayThemeMode.fromNameOrDefault(raw).let(sessionStore::setFloatingOverlayThemeMode)
        }
        settings.screenPrivacyLockEnabled?.let { enabled ->
            sessionStore.setScreenPrivacyLockEnabled(enabled)
            ScreenPrivacyController.setEnabled(enabled)
        }
        settings.diagnosticLoggingEnabled?.let { enabled ->
            sessionStore.setDiagnosticLoggingEnabled(enabled)
            DiagnosticErrorLogger.setEnabled(appContext, enabled)
        }
        settings.simBalanceConsent?.let { raw ->
            SimBalanceConsent.fromStoredOrDefault(raw).let(sessionStore::setSimBalanceConsent)
        }
        settings.simOperatorSelections?.let { map ->
            val parsed = map.mapNotNull { (k, v) ->
                BdSimOperator.fromStoredOrNull(v)?.let { k to it }
            }.toMap()
            if (mode == BackupRestoreMode.REPLACE) {
                sessionStore.saveSimOperatorSelections(parsed)
            } else if (parsed.isNotEmpty()) {
                val merged = LinkedHashMap(sessionStore.getSimOperatorSelections())
                merged.putAll(parsed)
                sessionStore.saveSimOperatorSelections(merged)
            }
        }
        settings.simBalanceModes?.let { map ->
            val parsed = map.mapNotNull { (k, v) ->
                SimBalanceMode.fromStoredOrNull(v)?.let { k to it }
            }.toMap()
            if (mode == BackupRestoreMode.REPLACE) {
                sessionStore.saveSimBalanceModes(parsed)
            } else if (parsed.isNotEmpty()) {
                val merged = LinkedHashMap(sessionStore.getSimBalanceModes())
                merged.putAll(parsed)
                sessionStore.saveSimBalanceModes(merged)
            }
        }
        settings.blockedNumbers?.let { blocked ->
            if (mode == BackupRestoreMode.REPLACE) {
                sessionStore.setBlockedNumbers(blocked)
            } else {
                val merged = sessionStore.getBlockedNumbers().toMutableSet()
                merged.addAll(blocked)
                sessionStore.setBlockedNumbers(merged)
            }
        }
        settings.spamNumbers?.let { spam ->
            if (mode == BackupRestoreMode.REPLACE) {
                sessionStore.setSpamNumbers(spam)
            } else {
                val merged = sessionStore.getSpamNumbers().toMutableSet()
                merged.addAll(spam)
                sessionStore.setSpamNumbers(merged)
            }
        }
        settings.callerIdAutoLookup?.let { callerIdPrefs.setAutoLookupEnabled(it) }
        settings.callerIdSpamMode?.let { raw ->
            SpamHandlingMode.fromNameOrDefault(raw).let(callerIdPrefs::setSpamHandlingMode)
        }
        settings.callerIdCountryIso?.let { callerIdPrefs.saveCountryIso(it) }
    }

    private fun encryptEntity(entity: CallLogEntity): CallLogEntity = entity.copy(
        number = AppCryptoVault.encrypt(entity.number),
        displayName = AppCryptoVault.encryptNullable(entity.displayName),
        statusLabel = AppCryptoVault.encrypt(entity.statusLabel),
        cdrUuid = AppCryptoVault.encryptNullable(entity.cdrUuid)
    )

    companion object {
        internal fun isDuplicateCallLog(a: CallLogEntity, b: CallLogEntity): Boolean {
            val uuidA = a.cdrUuid?.trim().orEmpty()
            val uuidB = b.cdrUuid?.trim().orEmpty()
            if (uuidA.isNotEmpty() && uuidB.isNotEmpty() && uuidA == uuidB) {
                return true
            }
            val keyA = BangladeshNumberUtils.canonicalKey(a.number).ifBlank { a.number.trim() }
            val keyB = BangladeshNumberUtils.canonicalKey(b.number).ifBlank { b.number.trim() }
            if (keyA.isEmpty() || !keyA.equals(keyB, ignoreCase = true)) return false
            if (!a.direction.equals(b.direction, ignoreCase = true)) return false
            val timeDelta = abs(a.timestampMillis - b.timestampMillis)
            val durationDelta = abs(a.durationSeconds - b.durationSeconds)
            return timeDelta <= 30_000L && durationDelta <= 8
        }
    }
}
