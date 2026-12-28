package com.clros.telecom

import android.Manifest
import android.annotation.SuppressLint
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.BlockedNumberContract
import android.provider.CallLog
import android.telecom.PhoneAccount
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.clros.data.BangladeshNumberUtils
import com.clros.data.SecureSessionStore
import com.clros.data.local.CallDirection
import com.clros.data.local.CallLogEntity
import com.clros.sip.AppCallingMode
import kotlin.math.abs

data class TelecomSimInfo(
    val slotIndex: Int,
    val subscriptionId: Int,
    val displayName: String,
    val carrierName: String,
    val phoneAccountHandle: PhoneAccountHandle? = null,
    val iccId: String = "",
    val mcc: String = "",
    val mnc: String = "",
    val simOperatorCode: String = "",
    val simOperatorName: String = "",
    val networkOperatorCode: String = "",
    val networkOperatorName: String = ""
)

object TelecomHelper {

    private const val DELETE_BATCH_SIZE = 200
    const val CLROS_SIP_ACCOUNT_ID_PREFIX = "clros_sip_slot_"
    const val DEVICE_SIP_LOG_MARKER_PREFIX = "device_sip_slot_"

    fun isTaggedDeviceSipAccountId(phoneAccId: String?): Boolean {
        return phoneAccId?.trim()?.startsWith(CLROS_SIP_ACCOUNT_ID_PREFIX, ignoreCase = true) == true
    }

    fun parseTaggedDeviceSipSlot(phoneAccId: String?): Int? {
        val trimmed = phoneAccId?.trim().orEmpty()
        if (!trimmed.startsWith(CLROS_SIP_ACCOUNT_ID_PREFIX, ignoreCase = true)) return null
        return trimmed.substring(CLROS_SIP_ACCOUNT_ID_PREFIX.length).toIntOrNull()?.coerceIn(1, 5)
    }

    fun isTaggedDeviceSipLog(log: CallLogEntity): Boolean {
        return log.cdrUuid?.startsWith(DEVICE_SIP_LOG_MARKER_PREFIX) == true
    }

    fun buildDeviceSipAccountId(accountSlot: Int): String {
        return "$CLROS_SIP_ACCOUNT_ID_PREFIX${accountSlot.coerceIn(1, 5)}"
    }

    fun hasWriteCallLogPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_CALL_LOG
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasReadCallLogPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CALL_LOG
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun isSimCallingEnabled(context: Context): Boolean {
        return SecureSessionStore(context.applicationContext).getCallingMode() ==
            AppCallingMode.DEFAULT_DIALER_PLUS_SIP
    }

    /**
     * Enables or disables [CLrosInCallService] at the Android component level so that in
     * Only SIP mode the app does not bind to or intercept cellular SIM calls.
     */
    fun setInCallServiceEnabled(context: Context, enabled: Boolean) {
        runCatching {
            val appCtx = context.applicationContext
            val component = ComponentName(appCtx, CLrosInCallService::class.java)
            val desiredState = if (enabled) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }
            if (appCtx.packageManager.getComponentEnabledSetting(component) != desiredState) {
                appCtx.packageManager.setComponentEnabledSetting(
                    component,
                    desiredState,
                    PackageManager.DONT_KILL_APP
                )
            }
        }
    }

    fun isDefaultDialer(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = context.getSystemService(RoleManager::class.java)
            if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_DIALER)) {
                if (roleManager.isRoleHeld(RoleManager.ROLE_DIALER)) return true
            }
        }
        val telecomManager = context.getSystemService(TelecomManager::class.java)
        return telecomManager?.defaultDialerPackage == context.packageName
    }

    fun createDefaultDialerIntent(context: Context): Intent? {
        setInCallServiceEnabled(context, true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = context.getSystemService(RoleManager::class.java)
            if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_DIALER)) {
                return roleManager.createRequestRoleIntent(RoleManager.ROLE_DIALER)
            }
        }
        @Suppress("DEPRECATION")
        return Intent(TelecomManager.ACTION_CHANGE_DEFAULT_DIALER).apply {
            putExtra(TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME, context.packageName)
        }
    }

    private fun isValidSubId(subId: Int): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            SubscriptionManager.isValidSubscriptionId(subId)
        } else {
            subId != SubscriptionManager.INVALID_SUBSCRIPTION_ID && subId >= 0
        }
    }

    /**
     * Authoritatively resolves the Android telephony subscription ID backing a [PhoneAccountHandle]
     * using `TelephonyManager.getSubscriptionId(handle)` (API 30+) or
     * `TelephonyManager.createForPhoneAccountHandle(handle).subscriptionId` (API 30+).
     *
     * On Android 8–10 (API 26–29), callers fall back cleanly to ICCID, subscription token, label,
     * and slot-index matching.
     */
    @SuppressLint("MissingPermission")
    fun resolveSubscriptionIdForHandle(
        telephonyManager: TelephonyManager?,
        handle: PhoneAccountHandle?
    ): Int? {
        if (telephonyManager == null || handle == null) return null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val subId = runCatching { telephonyManager.getSubscriptionId(handle) }
                .getOrDefault(SubscriptionManager.INVALID_SUBSCRIPTION_ID)
            if (isValidSubId(subId)) return subId
            val scopedSubId = runCatching {
                telephonyManager.createForPhoneAccountHandle(handle)?.subscriptionId
                    ?: SubscriptionManager.INVALID_SUBSCRIPTION_ID
            }.getOrDefault(SubscriptionManager.INVALID_SUBSCRIPTION_ID)
            return scopedSubId.takeIf { isValidSubId(it) }
        }
        return null
    }

    @SuppressLint("MissingPermission")
    fun getActiveSims(context: Context): List<TelecomSimInfo> {
        if (!isSimCallingEnabled(context)) return emptyList()

        val hasPhoneState = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasPhoneState) {
            return listOf(
                TelecomSimInfo(
                    slotIndex = 1,
                    subscriptionId = -1,
                    displayName = "SIM 1",
                    carrierName = "SIM 1"
                )
            )
        }

        val telecomManager = context.getSystemService(TelecomManager::class.java)
        val telephonyManager = context.getSystemService(TelephonyManager::class.java)
        val allPhoneAccounts: List<PhoneAccountHandle> = runCatching {
            telecomManager?.callCapablePhoneAccounts.orEmpty()
        }.getOrDefault(emptyList())
        val phoneAccounts: List<PhoneAccountHandle> = allPhoneAccounts.filter { handle ->
            runCatching {
                telecomManager?.getPhoneAccount(handle)
                    ?.hasCapabilities(PhoneAccount.CAPABILITY_SIM_SUBSCRIPTION) == true
            }.getOrDefault(false)
        }.ifEmpty { allPhoneAccounts }

        val subscriptionManager = context.getSystemService(SubscriptionManager::class.java)
        val subs = runCatching {
            subscriptionManager?.activeSubscriptionInfoList.orEmpty()
        }.getOrDefault(emptyList())

        if (subs.isNotEmpty()) {
            val sortedSubs = subs.sortedBy { it.simSlotIndex }.take(3)
            val handleMetadata = phoneAccounts.map { handle ->
                val resolvedSubId = resolveSubscriptionIdForHandle(telephonyManager, handle)
                val label = runCatching {
                    telecomManager?.getPhoneAccount(handle)?.label?.toString()?.trim().orEmpty()
                }.getOrDefault("")
                Triple(handle, resolvedSubId, label)
            }
            val usedHandles = mutableSetOf<PhoneAccountHandle>()

            return sortedSubs.mapIndexed { idx, sub ->
                val slot = if (sub.simSlotIndex >= 0) sub.simSlotIndex + 1 else idx + 1
                val rawMcc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    runCatching { sub.mccString?.trim().orEmpty() }.getOrDefault("")
                } else {
                    @Suppress("DEPRECATION")
                    runCatching { sub.mcc.takeIf { it > 0 }?.toString().orEmpty() }.getOrDefault("")
                }
                val rawMnc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    runCatching { sub.mncString?.trim().orEmpty() }.getOrDefault("")
                } else {
                    @Suppress("DEPRECATION")
                    runCatching {
                        sub.mnc.takeIf { it > 0 }?.toString()?.padStart(2, '0').orEmpty()
                    }.getOrDefault("")
                }

                val scopedTm = if (isValidSubId(sub.subscriptionId)) {
                    runCatching { telephonyManager?.createForSubscriptionId(sub.subscriptionId) }.getOrNull()
                } else {
                    null
                }
                val fallbackTm = if (sortedSubs.size == 1) telephonyManager else null
                val simOpCode = runCatching { scopedTm?.simOperator?.trim().orEmpty() }.getOrDefault("")
                    .ifBlank { runCatching { fallbackTm?.simOperator?.trim().orEmpty() }.getOrDefault("") }
                val simOpName = runCatching { scopedTm?.simOperatorName?.trim().orEmpty() }.getOrDefault("")
                    .ifBlank { runCatching { fallbackTm?.simOperatorName?.trim().orEmpty() }.getOrDefault("") }
                val netOpCode = runCatching { scopedTm?.networkOperator?.trim().orEmpty() }.getOrDefault("")
                    .ifBlank { runCatching { fallbackTm?.networkOperator?.trim().orEmpty() }.getOrDefault("") }
                val netOpName = runCatching { scopedTm?.networkOperatorName?.trim().orEmpty() }.getOrDefault("")
                    .ifBlank { runCatching { fallbackTm?.networkOperatorName?.trim().orEmpty() }.getOrDefault("") }

                val carrier = sub.carrierName?.toString()?.trim().orEmpty()
                    .ifBlank { simOpName }
                    .ifBlank { netOpName }
                val display = sub.displayName?.toString()?.trim().orEmpty()
                    .ifBlank { carrier }
                    .ifBlank { "SIM $slot" }
                val icc = runCatching { sub.iccId.orEmpty() }.getOrDefault("")

                val unused = handleMetadata.filter { (h, _, _) -> h !in usedHandles }
                val matchedEntry =
                    // 1. Authoritative TelephonyManager PhoneAccountHandle -> subscriptionId lookup
                    unused.firstOrNull { (_, subId, _) -> subId != null && subId == sub.subscriptionId }
                        // 2. Non-redacted ICCID match (privileged / legacy devices)
                        ?: unused.firstOrNull { (h, _, _) ->
                            icc.length >= 6 && (h.id.contains(icc, ignoreCase = true) || icc.contains(h.id, ignoreCase = true))
                        }
                        // 3. Strict exact/delimited subscription ID token match (never bare substring on an ICCID!)
                        ?: unused.firstOrNull { (h, _, _) ->
                            matchesSubscriptionIdToken(h.id, sub.subscriptionId)
                        }
                        // 4. Unique PhoneAccount label match (skipped if both SIMs share identical carrier names)
                        ?: unused.singleOrNull { (_, _, paLabel) ->
                            paLabel.isNotBlank() && (
                                paLabel.equals(display, ignoreCase = true) ||
                                    (carrier.isNotBlank() && paLabel.equals(carrier, ignoreCase = true))
                                )
                        }
                        // 5. Strict slot-index fallback without ever reusing an already-claimed handle
                        ?: handleMetadata.getOrNull(idx)?.takeIf { (h, _, _) -> h !in usedHandles }
                        ?: unused.firstOrNull()

                val matchedHandle = matchedEntry?.first?.also { usedHandles.add(it) }

                TelecomSimInfo(
                    slotIndex = slot,
                    subscriptionId = sub.subscriptionId,
                    displayName = display.take(14),
                    carrierName = carrier.ifBlank { display },
                    phoneAccountHandle = matchedHandle,
                    iccId = icc,
                    mcc = rawMcc,
                    mnc = rawMnc,
                    simOperatorCode = simOpCode,
                    simOperatorName = simOpName,
                    networkOperatorCode = netOpCode,
                    networkOperatorName = netOpName
                )
            }
        }

        if (phoneAccounts.isNotEmpty()) {
            val singleFallbackTm = if (phoneAccounts.size == 1) telephonyManager else null
            val fallbackSimOpCode = runCatching { singleFallbackTm?.simOperator?.trim().orEmpty() }.getOrDefault("")
            val fallbackSimOpName = runCatching { singleFallbackTm?.simOperatorName?.trim().orEmpty() }.getOrDefault("")
            val fallbackNetOpCode = runCatching { singleFallbackTm?.networkOperator?.trim().orEmpty() }.getOrDefault("")
            val fallbackNetOpName = runCatching { singleFallbackTm?.networkOperatorName?.trim().orEmpty() }.getOrDefault("")

            return phoneAccounts.take(3).mapIndexed { idx, handle ->
                val resolvedSubId = resolveSubscriptionIdForHandle(telephonyManager, handle)
                val scopedTm = resolvedSubId?.takeIf { isValidSubId(it) }?.let { subId ->
                    runCatching { telephonyManager?.createForSubscriptionId(subId) }.getOrNull()
                }
                val simOpCode = runCatching { scopedTm?.simOperator?.trim().orEmpty() }.getOrDefault("")
                    .ifBlank { fallbackSimOpCode }
                val simOpName = runCatching { scopedTm?.simOperatorName?.trim().orEmpty() }.getOrDefault("")
                    .ifBlank { fallbackSimOpName }
                val netOpCode = runCatching { scopedTm?.networkOperator?.trim().orEmpty() }.getOrDefault("")
                    .ifBlank { fallbackNetOpCode }
                val netOpName = runCatching { scopedTm?.networkOperatorName?.trim().orEmpty() }.getOrDefault("")
                    .ifBlank { fallbackNetOpName }
                val label = runCatching {
                    telecomManager?.getPhoneAccount(handle)?.label?.toString()?.trim()
                }.getOrNull().orEmpty()
                    .ifBlank { simOpName }
                    .ifBlank { netOpName }
                    .ifBlank { "SIM ${idx + 1}" }
                TelecomSimInfo(
                    slotIndex = idx + 1,
                    subscriptionId = resolvedSubId ?: (idx + 1),
                    displayName = label.take(14),
                    carrierName = label,
                    phoneAccountHandle = handle,
                    simOperatorCode = simOpCode,
                    simOperatorName = simOpName,
                    networkOperatorCode = netOpCode,
                    networkOperatorName = netOpName
                )
            }
        }

        return listOf(
            TelecomSimInfo(
                slotIndex = 1,
                subscriptionId = -1,
                displayName = "SIM 1",
                carrierName = "SIM 1"
            )
        )
    }

    @SuppressLint("MissingPermission")
    fun placeSimCall(
        context: Context,
        number: String,
        simInfo: TelecomSimInfo? = null
    ): Boolean {
        if (!isSimCallingEnabled(context)) return false
        val cleaned = number.trim()
        if (cleaned.isEmpty()) return false

        val effectiveSim = simInfo?.let { target ->
            if (target.phoneAccountHandle != null) {
                target
            } else {
                getActiveSims(context).firstOrNull { sim ->
                    (target.subscriptionId > 0 && sim.subscriptionId == target.subscriptionId) ||
                        sim.slotIndex == target.slotIndex
                } ?: target
            }
        }
        SimCallBridge.recordPendingOutgoingSim(cleaned, effectiveSim)

        val hasCallPhone = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CALL_PHONE
        ) == PackageManager.PERMISSION_GRANTED

        val uri = Uri.fromParts("tel", cleaned, null)

        if (hasCallPhone) {
            val telecomManager = context.getSystemService(TelecomManager::class.java)
            if (telecomManager != null) {
                val extras = Bundle().apply {
                    effectiveSim?.phoneAccountHandle?.let { handle ->
                        putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, handle)
                    }
                }
                val placed = runCatching {
                    telecomManager.placeCall(uri, extras)
                    true
                }.getOrDefault(false)
                if (placed) return true
            }
            val started = runCatching {
                val intent = Intent(Intent.ACTION_CALL, uri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    effectiveSim?.phoneAccountHandle?.let { handle ->
                        putExtra(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, handle)
                    }
                }
                context.startActivity(intent)
                true
            }.getOrDefault(false)
            if (!started) {
                SimCallBridge.clearPendingOutgoingSim()
            }
            return started
        }

        SimCallBridge.clearPendingOutgoingSim()
        return runCatching {
            val intent = Intent(Intent.ACTION_DIAL, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun readDeviceCallLogs(
        context: Context,
        limit: Int = Int.MAX_VALUE,
        offset: Int = 0
    ): List<CallLogEntity> {
        if (!isSimCallingEnabled(context)) return emptyList()
        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CALL_LOG
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPermission) return emptyList()

        val result = mutableListOf<CallLogEntity>()
        val activeSims = getActiveSims(context)
        val trackedMissedRings = SecureSessionStore(context.applicationContext).getSimMissedRingEntries()
        val projection = arrayOf(
            CallLog.Calls._ID,
            CallLog.Calls.NUMBER,
            CallLog.Calls.CACHED_NAME,
            CallLog.Calls.TYPE,
            CallLog.Calls.DATE,
            CallLog.Calls.DURATION,
            CallLog.Calls.PHONE_ACCOUNT_ID
        )

        runCatching {
            context.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                projection,
                null,
                null,
                "${CallLog.Calls.DATE} DESC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(CallLog.Calls._ID)
                val numIdx = cursor.getColumnIndex(CallLog.Calls.NUMBER)
                val nameIdx = cursor.getColumnIndex(CallLog.Calls.CACHED_NAME)
                val typeIdx = cursor.getColumnIndex(CallLog.Calls.TYPE)
                val dateIdx = cursor.getColumnIndex(CallLog.Calls.DATE)
                val durIdx = cursor.getColumnIndex(CallLog.Calls.DURATION)
                val accIdx = cursor.getColumnIndex(CallLog.Calls.PHONE_ACCOUNT_ID)

                if (offset > 0 && !cursor.moveToPosition(offset - 1)) {
                    return@use
                }

                var count = 0
                while (cursor.moveToNext() && count < limit) {
                    val sysId = if (idIdx >= 0) cursor.getLong(idIdx) else (count + 1L)
                    val number = if (numIdx >= 0) cursor.getString(numIdx)?.trim().orEmpty() else ""
                    if (number.isBlank()) continue
                    val cachedName = if (nameIdx >= 0) cursor.getString(nameIdx)?.trim()?.takeIf { it.isNotBlank() } else null
                    val callType = if (typeIdx >= 0) cursor.getInt(typeIdx) else CallLog.Calls.OUTGOING_TYPE
                    val dateMs = if (dateIdx >= 0) cursor.getLong(dateIdx) else System.currentTimeMillis()
                    val durationSec = if (durIdx >= 0) cursor.getInt(durIdx).coerceAtLeast(0) else 0
                    val phoneAccId = if (accIdx >= 0) cursor.getString(accIdx).orEmpty() else ""

                    val direction = when (callType) {
                        CallLog.Calls.INCOMING_TYPE -> CallDirection.INCOMING
                        CallLog.Calls.MISSED_TYPE, CallLog.Calls.REJECTED_TYPE, CallLog.Calls.BLOCKED_TYPE -> CallDirection.MISSED
                        else -> CallDirection.OUTGOING
                    }

                    val matchedRingSec = if (direction == CallDirection.MISSED && trackedMissedRings.isNotEmpty()) {
                        val canonical = BangladeshNumberUtils.canonicalKey(number)
                        trackedMissedRings.firstOrNull { entry ->
                            entry.canonicalKey == canonical && abs(entry.timestampMillis - dateMs) <= 30_000L
                        }?.ringSeconds ?: 0
                    } else {
                        0
                    }

                    val statusLabel = BangladeshNumberUtils.formatCallStatusLabel(
                        direction = direction,
                        durationSeconds = durationSec,
                        ringDurationSeconds = matchedRingSec,
                        wasConnected = durationSec > 0
                    )

                    val taggedSipSlot = parseTaggedDeviceSipSlot(phoneAccId)
                    val slot = taggedSipSlot ?: resolveSimSlotForPhoneAccountId(phoneAccId, activeSims)

                    // Negative IDs distinguish system Android CallLog rows from Room rows.
                    // Rows written by CLros Sip carry DEVICE_SIP_LOG_MARKER_PREFIX so the
                    // repository merges them with Room SIP logs cleanly without duplicates.
                    result.add(
                        CallLogEntity(
                            id = -1_000_000L - sysId,
                            number = number,
                            displayName = cachedName,
                            direction = direction.name,
                            durationSeconds = durationSec,
                            statusLabel = statusLabel,
                            timestampMillis = dateMs,
                            accountSlot = slot,
                            cdrUuid = taggedSipSlot?.let { "$DEVICE_SIP_LOG_MARKER_PREFIX$it" }
                        )
                    )
                    count++
                }
            }
        }
        return result
    }

    /**
     * Writes a single SIP call log entry into Android's native device call log ([CallLog.Calls])
     * when Default Dialer + SIP mode is active and [Manifest.permission.WRITE_CALL_LOG] is granted.
     * Deduplicates against existing device call log entries before inserting.
     */
    @SuppressLint("MissingPermission")
    fun writeSipCallLogToDevice(
        context: Context,
        number: String,
        displayName: String?,
        direction: CallDirection,
        durationSeconds: Int,
        timestampMillis: Long,
        accountSlot: Int
    ): Boolean {
        if (!isSimCallingEnabled(context)) return false
        if (!hasWriteCallLogPermission(context)) return false
        val cleaned = number.trim()
        if (cleaned.isEmpty()) return false

        val existing = if (hasReadCallLogPermission(context)) {
            readDeviceCallLogs(context, limit = 500)
        } else {
            emptyList()
        }
        val candidate = CallLogEntity(
            number = cleaned,
            displayName = displayName,
            direction = direction.name,
            durationSeconds = durationSeconds.coerceAtLeast(0),
            statusLabel = "",
            timestampMillis = timestampMillis,
            accountSlot = accountSlot.coerceIn(1, 5)
        )
        if (existing.any { isDuplicateDeviceCallEntry(candidate, it) }) {
            return false
        }
        return insertSingleSipCallLogRow(context, candidate)
    }

    /**
     * Backfills past in-app SIP call logs into Android's device [CallLog.Calls] provider without
     * duplicates (used when switching from Only SIP mode to Default Dialer + SIP mode or on sync).
     * Returns the number of newly inserted device call log rows.
     */
    @SuppressLint("MissingPermission")
    fun backfillSipLogsToDevice(
        context: Context,
        sipLogs: List<CallLogEntity>
    ): Int {
        if (sipLogs.isEmpty()) return 0
        if (!isSimCallingEnabled(context)) return 0
        if (!hasWriteCallLogPermission(context)) return 0

        val existing = if (hasReadCallLogPermission(context)) {
            readDeviceCallLogs(context).toMutableList()
        } else {
            mutableListOf()
        }

        var insertedCount = 0
        for (log in sipLogs.sortedBy { it.timestampMillis }) {
            if (log.number.isBlank()) continue
            if (existing.any { isDuplicateDeviceCallEntry(log, it) }) continue
            if (insertSingleSipCallLogRow(context, log)) {
                insertedCount++
                existing.add(
                    log.copy(
                        id = -2_000_000L - insertedCount,
                        cdrUuid = "$DEVICE_SIP_LOG_MARKER_PREFIX${log.accountSlot.coerceIn(1, 5)}"
                    )
                )
            }
        }
        return insertedCount
    }

    /**
     * Deletes device [CallLog.Calls] entries that were written by CLros Sip matching any of the
     * deleted Room SIP [sipLogs] so deleted SIP calls do not reappear from the system call log.
     */
    @SuppressLint("MissingPermission")
    fun deleteMatchingDeviceSipCallLogs(
        context: Context,
        sipLogs: List<CallLogEntity>
    ): Int {
        if (sipLogs.isEmpty() || !hasWriteCallLogPermission(context) || !hasReadCallLogPermission(context)) {
            return 0
        }
        val deviceTaggedSipRows = readDeviceCallLogs(context).filter { isTaggedDeviceSipLog(it) }
        if (deviceTaggedSipRows.isEmpty()) return 0
        val idsToDelete = deviceTaggedSipRows
            .filter { devRow -> sipLogs.any { local -> isDuplicateDeviceCallEntry(local, devRow) } }
            .map { it.id }
        return if (idsToDelete.isNotEmpty()) deleteDeviceCallLogs(context, idsToDelete) else 0
    }

    internal fun isDuplicateDeviceCallEntry(a: CallLogEntity, b: CallLogEntity): Boolean {
        val keyA = BangladeshNumberUtils.canonicalKey(a.number)
        val keyB = BangladeshNumberUtils.canonicalKey(b.number)
        if (keyA.isEmpty() || keyA != keyB) return false
        val timeDelta = abs(a.timestampMillis - b.timestampMillis)
        val durationDelta = abs(a.durationSeconds - b.durationSeconds)
        return timeDelta <= 30_000L && durationDelta <= 8
    }

    @SuppressLint("MissingPermission")
    private fun insertSingleSipCallLogRow(context: Context, log: CallLogEntity): Boolean {
        val callType = when (runCatching { CallDirection.valueOf(log.direction) }.getOrDefault(CallDirection.OUTGOING)) {
            CallDirection.INCOMING -> CallLog.Calls.INCOMING_TYPE
            CallDirection.MISSED -> CallLog.Calls.MISSED_TYPE
            CallDirection.OUTGOING -> CallLog.Calls.OUTGOING_TYPE
        }
        val values = ContentValues().apply {
            put(CallLog.Calls.NUMBER, log.number.trim())
            if (!log.displayName.isNullOrBlank()) {
                put(CallLog.Calls.CACHED_NAME, log.displayName.trim())
            }
            put(CallLog.Calls.TYPE, callType)
            put(CallLog.Calls.DATE, log.timestampMillis)
            put(CallLog.Calls.DURATION, log.durationSeconds.coerceAtLeast(0))
            put(CallLog.Calls.NEW, 0)
            put(CallLog.Calls.PHONE_ACCOUNT_ID, buildDeviceSipAccountId(log.accountSlot))
        }
        return runCatching {
            context.contentResolver.insert(CallLog.Calls.CONTENT_URI, values) != null
        }.getOrDefault(false)
    }

    /**
     * Deletes system Android SIM call log rows corresponding to CLros Sip's negative call log IDs
     * (`id = -1_000_000L - sysId`). Requires [Manifest.permission.WRITE_CALL_LOG].
     */
    fun deleteDeviceCallLogs(context: Context, negativeIds: List<Long>): Int {
        if (negativeIds.isEmpty()) return 0
        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_CALL_LOG
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPermission) return 0

        val sysIds = negativeIds
            .filter { it < -1_000_000L }
            .map { -1_000_000L - it }
            .filter { it > 0L }
            .distinct()
        if (sysIds.isEmpty()) return 0

        var deletedTotal = 0
        sysIds.chunked(DELETE_BATCH_SIZE).forEach { batch ->
            runCatching {
                val placeholders = batch.joinToString(",") { "?" }
                val args = batch.map { it.toString() }.toTypedArray()
                deletedTotal += context.contentResolver.delete(
                    CallLog.Calls.CONTENT_URI,
                    "${CallLog.Calls._ID} IN ($placeholders)",
                    args
                )
            }
        }
        return deletedTotal
    }

    /**
     * Checks whether [handleId] references [subscriptionId] as an exact integer or as a
     * non-digit-bounded token (e.g., `"sub_2"` or `"2"`), avoiding false positives where single-digit
     * subscription IDs (`1`, `2`) match arbitrary digits inside an ICCID string.
     */
    internal fun matchesSubscriptionIdToken(handleId: String?, subscriptionId: Int): Boolean {
        if (subscriptionId <= 0) return false
        val trimmed = handleId?.trim().orEmpty()
        if (trimmed.isEmpty()) return false
        if (trimmed.toIntOrNull() == subscriptionId) return true
        val tokenRegex = Regex("(^|[^0-9])$subscriptionId([^0-9]|$)")
        return tokenRegex.containsMatchIn(trimmed)
    }

    /**
     * Matches an explicit live-call [PhoneAccountHandle] (via its ID, resolved subscription ID, and
     * optional label) against [activeSims] without bare substring collisions.
     */
    internal fun matchSimForCallHandle(
        handleId: String?,
        resolvedSubId: Int?,
        phoneAccountLabel: String?,
        activeSims: List<TelecomSimInfo>,
        handle: PhoneAccountHandle? = null
    ): TelecomSimInfo? {
        if (activeSims.isEmpty()) return null
        val trimmedId = handleId?.trim().orEmpty()
        val trimmedLabel = phoneAccountLabel?.trim().orEmpty()

        // 1. Exact PhoneAccountHandle equality or exact handle ID string match
        if (handle != null) {
            activeSims.firstOrNull { it.phoneAccountHandle == handle }?.let { return it }
        }
        if (trimmedId.isNotEmpty()) {
            activeSims.firstOrNull { sim ->
                val simHandleId = sim.phoneAccountHandle?.id?.trim().orEmpty()
                simHandleId.isNotEmpty() && simHandleId.equals(trimmedId, ignoreCase = true)
            }?.let { return it }
        }

        // 2. Authoritative TelephonyManager PhoneAccountHandle -> subscriptionId match
        if (resolvedSubId != null && resolvedSubId > 0) {
            activeSims.firstOrNull { it.subscriptionId == resolvedSubId }?.let { return it }
        }

        // 3. ICCID match (when available)
        if (trimmedId.isNotEmpty()) {
            activeSims.firstOrNull { sim ->
                val icc = sim.iccId.trim()
                icc.length >= 6 && (trimmedId.contains(icc, ignoreCase = true) || icc.contains(trimmedId, ignoreCase = true))
            }?.let { return it }

            // 4. Exact / delimited subscription ID token match
            activeSims.firstOrNull { sim ->
                matchesSubscriptionIdToken(trimmedId, sim.subscriptionId)
            }?.let { return it }
        }

        // 5. Unique label match (ignored if multiple active SIMs share the same carrier name)
        if (trimmedLabel.isNotEmpty()) {
            activeSims.singleOrNull { sim ->
                sim.displayName.equals(trimmedLabel, ignoreCase = true) ||
                    sim.carrierName.equals(trimmedLabel, ignoreCase = true)
            }?.let { return it }
        }

        // 6. Explicit SIM slot token fallback (e.g., "sim2", "slot_2", never ICCID digits)
        if (trimmedId.isNotEmpty()) {
            val slotHint = parseExplicitSlotHint(trimmedId)
            if (slotHint != null) {
                activeSims.firstOrNull { it.slotIndex == slotHint }?.let { return it }
            }
        }
        return null
    }

    private fun parseExplicitSlotHint(value: String): Int? {
        val trimmed = value.trim()
        if (trimmed.isEmpty()) return null
        val explicitRegex = Regex("(?i)(?:sim|slot)[_\\-\\s]*([12])(?:[^0-9]|$)")
        explicitRegex.find(trimmed)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { return it }
        if (trimmed == "1" || trimmed == "2") return trimmed.toInt()
        return null
    }

    /**
     * Resolves an active call's [PhoneAccountHandle] against [activeSims] using Android's
     * authoritative `TelephonyManager.getSubscriptionId(handle)` alongside handle/label matching.
     */
    @SuppressLint("MissingPermission")
    fun resolveSimForCallHandle(
        context: Context,
        handle: PhoneAccountHandle?,
        activeSims: List<TelecomSimInfo>
    ): TelecomSimInfo? {
        if (handle == null) return null
        val telecomManager = context.getSystemService(TelecomManager::class.java)
        val telephonyManager = context.getSystemService(TelephonyManager::class.java)
        val resolvedSubId = resolveSubscriptionIdForHandle(telephonyManager, handle)
        val phoneAccountLabel = runCatching {
            telecomManager?.getPhoneAccount(handle)?.label?.toString()?.trim()
        }.getOrNull()
        return matchSimForCallHandle(
            handleId = handle.id,
            resolvedSubId = resolvedSubId,
            phoneAccountLabel = phoneAccountLabel,
            activeSims = activeSims,
            handle = handle
        )
    }

    /**
     * Resolves a system `CallLog.Calls.PHONE_ACCOUNT_ID` string to the matching physical SIM slot
     * (1 or 2) by comparing against active SIM PhoneAccountHandle IDs, ICCIDs, and subscription IDs
     * before falling back to heuristic parsing.
     */
    fun resolveSimSlotForPhoneAccountId(
        phoneAccId: String,
        activeSims: List<TelecomSimInfo>
    ): Int {
        val matched = matchSimForCallHandle(
            handleId = phoneAccId,
            resolvedSubId = null,
            phoneAccountLabel = null,
            activeSims = activeSims
        )
        if (matched != null) return matched.slotIndex

        val trimmed = phoneAccId.trim()
        return parseExplicitSlotHint(trimmed)
            ?: if (trimmed.contains("sim2", ignoreCase = true) ||
                trimmed.endsWith("2") && trimmed.length <= 4
            ) 2 else 1
    }

    /**
     * Inserts [number] into Android's native system blocklist ([BlockedNumberContract]) when
     * CLros Sip is permitted to write blocked numbers (i.e. holds Default Phone App role).
     */
    fun addNumberToSystemBlocklist(context: Context, number: String): Boolean {
        val cleaned = number.trim()
        if (cleaned.isEmpty()) return false
        return runCatching {
            if (!BlockedNumberContract.canCurrentUserBlockNumbers(context)) return@runCatching false
            if (BlockedNumberContract.isBlocked(context, cleaned)) return@runCatching true
            val values = ContentValues().apply {
                put(BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER, cleaned)
            }
            context.contentResolver.insert(
                BlockedNumberContract.BlockedNumbers.CONTENT_URI,
                values
            ) != null
        }.getOrDefault(false)
    }

    fun isNumberSystemBlocked(context: Context, number: String): Boolean {
        val cleaned = number.trim()
        if (cleaned.isEmpty()) return false
        return runCatching {
            BlockedNumberContract.canCurrentUserBlockNumbers(context) &&
                BlockedNumberContract.isBlocked(context, cleaned)
        }.getOrDefault(false)
    }

    /**
     * Returns Android's native system Blocked Numbers filter management screen intent.
     */
    fun createSystemBlocklistIntent(context: Context): Intent? {
        val telecomManager = context.getSystemService(TelecomManager::class.java) ?: return null
        return runCatching {
            telecomManager.createManageBlockedNumbersIntent()
        }.getOrNull()
    }

    /**
     * Returns ordered intents for opening Android's native Calling Accounts / System Call Settings
     * page (carrier call forwarding, call waiting, voicemail, and SIM call preferences).
     */
    fun createSystemCallSettingsIntents(): List<Intent> {
        return listOf(
            Intent(TelecomManager.ACTION_CHANGE_PHONE_ACCOUNTS),
            Intent(TelecomManager.ACTION_CONFIGURE_PHONE_ACCOUNT),
            Intent().setComponent(
                ComponentName(
                    "com.android.phone",
                    "com.android.phone.CallFeaturesSetting"
                )
            )
        )
    }
}
