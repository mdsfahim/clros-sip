package com.example.telecom

import android.Manifest
import android.annotation.SuppressLint
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.BlockedNumberContract
import android.provider.CallLog
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telephony.SubscriptionManager
import androidx.core.content.ContextCompat
import com.example.BuildConfig
import com.example.data.BangladeshNumberUtils
import com.example.data.SecureSessionStore
import com.example.data.local.CallDirection
import com.example.data.local.CallLogEntity
import com.example.sip.AppCallingMode
import kotlin.math.abs

data class TelecomSimInfo(
    val slotIndex: Int,
    val subscriptionId: Int,
    val displayName: String,
    val carrierName: String,
    val phoneAccountHandle: PhoneAccountHandle? = null,
    val iccId: String = ""
)

object TelecomHelper {

    private const val DELETE_BATCH_SIZE = 200

    fun isSimCallingEnabled(context: Context): Boolean {
        if (BuildConfig.SIP_ONLY_EDITION) return false
        return SecureSessionStore(context.applicationContext).getCallingMode() ==
            AppCallingMode.DEFAULT_DIALER_PLUS_SIP
    }

    /**
     * Enables or disables [CLrosInCallService] at the Android component level so that in
     * Only SIP mode the app does not bind to or intercept cellular SIM calls.
     */
    fun setInCallServiceEnabled(context: Context, enabled: Boolean) {
        if (BuildConfig.SIP_ONLY_EDITION) return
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
        if (BuildConfig.SIP_ONLY_EDITION) return false
        val roleManager = context.getSystemService(RoleManager::class.java)
        if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_DIALER)) {
            if (roleManager.isRoleHeld(RoleManager.ROLE_DIALER)) return true
        }
        val telecomManager = context.getSystemService(TelecomManager::class.java)
        return telecomManager?.defaultDialerPackage == context.packageName
    }

    fun createDefaultDialerIntent(context: Context): Intent? {
        setInCallServiceEnabled(context, true)
        val roleManager = context.getSystemService(RoleManager::class.java)
        if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_DIALER)) {
            return roleManager.createRequestRoleIntent(RoleManager.ROLE_DIALER)
        }
        @Suppress("DEPRECATION")
        return Intent(TelecomManager.ACTION_CHANGE_DEFAULT_DIALER).apply {
            putExtra(TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME, context.packageName)
        }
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
        val phoneAccounts: List<PhoneAccountHandle> = runCatching {
            telecomManager?.callCapablePhoneAccounts.orEmpty()
        }.getOrDefault(emptyList())

        val subscriptionManager = context.getSystemService(SubscriptionManager::class.java)
        val subs = runCatching {
            subscriptionManager?.activeSubscriptionInfoList.orEmpty()
        }.getOrDefault(emptyList())

        if (subs.isNotEmpty()) {
            return subs
                .sortedBy { it.simSlotIndex }
                .take(2)
                .mapIndexed { idx, sub ->
                    val slot = (sub.simSlotIndex + 1).coerceAtLeast(idx + 1)
                    val carrier = sub.carrierName?.toString()?.trim().orEmpty()
                    val display = sub.displayName?.toString()?.trim().orEmpty()
                        .ifBlank { carrier }
                        .ifBlank { "SIM $slot" }
                    val matchedHandle = phoneAccounts.firstOrNull { handle ->
                        handle.id.contains(sub.subscriptionId.toString()) ||
                            (!sub.iccId.isNullOrBlank() && handle.id.contains(sub.iccId))
                    } ?: phoneAccounts.getOrNull(idx)

                    TelecomSimInfo(
                        slotIndex = slot,
                        subscriptionId = sub.subscriptionId,
                        displayName = display.take(14),
                        carrierName = carrier.ifBlank { display },
                        phoneAccountHandle = matchedHandle,
                        iccId = sub.iccId.orEmpty()
                    )
                }
        }

        if (phoneAccounts.isNotEmpty()) {
            return phoneAccounts.take(2).mapIndexed { idx, handle ->
                val label = runCatching {
                    telecomManager?.getPhoneAccount(handle)?.label?.toString()?.trim()
                }.getOrNull().orEmpty().ifBlank { "SIM ${idx + 1}" }
                TelecomSimInfo(
                    slotIndex = idx + 1,
                    subscriptionId = idx + 1,
                    displayName = label.take(14),
                    carrierName = label,
                    phoneAccountHandle = handle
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

        val hasCallPhone = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CALL_PHONE
        ) == PackageManager.PERMISSION_GRANTED

        val uri = Uri.fromParts("tel", cleaned, null)

        if (hasCallPhone) {
            val telecomManager = context.getSystemService(TelecomManager::class.java)
            if (telecomManager != null) {
                val extras = Bundle().apply {
                    simInfo?.phoneAccountHandle?.let { handle ->
                        putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, handle)
                    }
                }
                val placed = runCatching {
                    telecomManager.placeCall(uri, extras)
                    true
                }.getOrDefault(false)
                if (placed) return true
            }
            return runCatching {
                val intent = Intent(Intent.ACTION_CALL, uri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    simInfo?.phoneAccountHandle?.let { handle ->
                        putExtra(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, handle)
                    }
                }
                context.startActivity(intent)
                true
            }.getOrDefault(false)
        }

        return runCatching {
            val intent = Intent(Intent.ACTION_DIAL, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun readDeviceCallLogs(context: Context, limit: Int = Int.MAX_VALUE): List<CallLogEntity> {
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

                    val slot = resolveSimSlotForPhoneAccountId(phoneAccId, activeSims)

                    // Negative IDs distinguish system SIM call logs from Room SIP call logs
                    result.add(
                        CallLogEntity(
                            id = -1_000_000L - sysId,
                            number = number,
                            displayName = cachedName,
                            direction = direction.name,
                            durationSeconds = durationSec,
                            statusLabel = statusLabel,
                            timestampMillis = dateMs,
                            accountSlot = slot
                        )
                    )
                    count++
                }
            }
        }
        return result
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
     * Resolves a system `CallLog.Calls.PHONE_ACCOUNT_ID` string to the matching physical SIM slot
     * (1 or 2) by comparing against active SIM PhoneAccountHandle IDs, ICCIDs, and subscription IDs
     * before falling back to heuristic parsing.
     */
    fun resolveSimSlotForPhoneAccountId(
        phoneAccId: String,
        activeSims: List<TelecomSimInfo>
    ): Int {
        val trimmed = phoneAccId.trim()
        if (trimmed.isNotEmpty() && activeSims.isNotEmpty()) {
            // 1. Exact PhoneAccountHandle ID match
            activeSims.firstOrNull { sim ->
                val handleId = sim.phoneAccountHandle?.id?.trim().orEmpty()
                handleId.isNotEmpty() && handleId.equals(trimmed, ignoreCase = true)
            }?.let { return it.slotIndex }

            // 2. ICCID match (common on Qualcomm / MediaTek / ColorOS / One UI)
            activeSims.firstOrNull { sim ->
                val icc = sim.iccId.trim()
                icc.length >= 6 && (trimmed.contains(icc, ignoreCase = true) || icc.contains(trimmed, ignoreCase = true))
            }?.let { return it.slotIndex }

            // 3. Exact or delimited Subscription ID match
            val numericAccId = trimmed.toIntOrNull()
            activeSims.firstOrNull { sim ->
                sim.subscriptionId > 0 && (
                    numericAccId == sim.subscriptionId ||
                        trimmed.equals("sub${sim.subscriptionId}", ignoreCase = true) ||
                        trimmed.contains("sub_${sim.subscriptionId}", ignoreCase = true)
                    )
            }?.let { return it.slotIndex }
        }

        return if (trimmed.contains("sim2", ignoreCase = true) || trimmed.endsWith("2")) 2 else 1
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
