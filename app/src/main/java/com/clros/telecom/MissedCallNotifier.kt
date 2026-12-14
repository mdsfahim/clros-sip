package com.clros.telecom

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.CallLog
import android.provider.ContactsContract
import android.telecom.TelecomManager
import android.content.SharedPreferences
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.clros.MainActivity
import com.clros.R
import com.clros.data.BangladeshNumberUtils
import com.clros.sip.CallNotificationBuilder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Manages CLros Sip's own missed call notifications for both:
 * 1. Cellular SIM missed calls delegated by Android Telecom via
 *    [TelecomManager.ACTION_SHOW_MISSED_CALLS_NOTIFICATION] when CLros Sip is the Default Phone App.
 * 2. Missed incoming SIP calls emitted by [com.clros.sip.SipManager].
 *
 * Notification behavior:
 * - Tapping any missed call notification opens CLros Sip on Recent Calls -> Missed filter.
 * - SIM missed calls include "Call back" and "Message" quick actions.
 * - SIP missed calls include "Call back" ONLY (no Message action).
 * - All Activity-launching actions use [PendingIntent.getActivity] directly to stay compliant with
 *   Android 12+ notification trampoline restrictions.
 */
object MissedCallNotifier {

    const val NOTIFICATION_ID_SIM_MISSED = 2201
    const val NOTIFICATION_ID_SIP_MISSED = 2202
    const val NOTIFICATION_ID_OFFLINE_MISSED = 2203

    const val EXTRA_OPEN_MISSED_CALLS = "com.clros.EXTRA_OPEN_MISSED_CALLS"
    const val EXTRA_MISSED_ACTION = "com.clros.EXTRA_MISSED_ACTION"
    const val EXTRA_MISSED_NUMBER = "com.clros.EXTRA_MISSED_NUMBER"
    const val EXTRA_MISSED_NAME = "com.clros.EXTRA_MISSED_NAME"
    const val EXTRA_MISSED_SIP_SLOT = "com.clros.EXTRA_MISSED_SIP_SLOT"
    const val EXTRA_INTERNAL_AUTH_TAG = "com.clros.EXTRA_MISSED_ACTION_AUTH_TAG"

    const val ACTION_CALLBACK_SIM = "callback_sim"
    const val ACTION_CALLBACK_SIP = "callback_sip"
    const val ACTION_MESSAGE_SIM = "message_sim"

    private const val REQ_OPEN_SIM_MISSED = 4201
    private const val REQ_OPEN_SIP_MISSED = 4202
    private const val REQ_CALLBACK_SIM = 4203
    private const val REQ_MESSAGE_SIM = 4204
    private const val REQ_CALLBACK_SIP = 4205
    private const val REQ_DISMISS_SIM = 4206
    private const val REQ_DISMISS_SIP = 4207
    private const val REQ_OPEN_OFFLINE_MISSED = 4208
    private const val REQ_CALLBACK_OFFLINE_SIP = 4209
    private const val REQ_DISMISS_OFFLINE = 4210

    private const val PREFS_NAME = "clros_missed_badge_prefs_enc"
    private const val LEGACY_PREFS_NAME = "clros_missed_badge_prefs"
    private const val KEY_UNREAD_SIM_COUNT = "unread_sim_missed_count"
    private const val KEY_UNREAD_SIP_COUNT = "unread_sip_missed_count"
    private const val KEY_UNREAD_OFFLINE_COUNT = "unread_offline_missed_count"
    private const val KEY_INTERNAL_ACTION_HMAC_KEY_HEX = "internal_action_hmac_key_hex_v1"

    private val countLock = Any()
    private val hmacKeyLock = Any()
    @Volatile
    private var cachedHmacKeyBytes: ByteArray? = null
    @Volatile
    private var encryptedPrefsCache: SharedPreferences? = null
    private var countsHydrated: Boolean = false
    private var unreadSimMissedCount: Int = 0
    private var unreadSipMissedCount: Int = 0
    private var unreadOfflineMissedCount: Int = 0
    private var unreadSipSingleCallerCanonical: String? = null
    private var unreadSipHasMultipleCallers: Boolean = false
    private var latestSipNumber: String = ""
    private var latestSipName: String? = null
    private var latestSipSlot: Int = 1

    private fun getSecurePrefs(appCtx: Context): SharedPreferences {
        encryptedPrefsCache?.let { return it }
        val created = run {
            var lastError: Throwable? = null
            var result: SharedPreferences? = null
            for (attempt in 0 until 3) {
                try {
                    val masterKey = MasterKey.Builder(appCtx)
                        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                        .build()
                    result = EncryptedSharedPreferences.create(
                        appCtx,
                        PREFS_NAME,
                        masterKey,
                        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
                    )
                    break
                } catch (t: Throwable) {
                    lastError = t
                    if (attempt < 2) {
                        runCatching { Thread.sleep(40L) }
                    }
                }
            }
            result ?: run {
                if (lastError is java.security.GeneralSecurityException ||
                    lastError?.cause is java.security.GeneralSecurityException
                ) {
                    runCatching { appCtx.deleteSharedPreferences(PREFS_NAME) }
                }
                val masterKey = MasterKey.Builder(appCtx)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build()
                runCatching {
                    EncryptedSharedPreferences.create(
                        appCtx,
                        PREFS_NAME,
                        masterKey,
                        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
                    )
                }.getOrElse {
                    runCatching { appCtx.deleteSharedPreferences(PREFS_NAME) }
                    EncryptedSharedPreferences.create(
                        appCtx,
                        PREFS_NAME,
                        masterKey,
                        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
                    )
                }
            }
        }
        encryptedPrefsCache = created
        return created
    }

    private fun getOrCreateActionHmacKey(context: Context): ByteArray {
        cachedHmacKeyBytes?.let { return it }
        return synchronized(hmacKeyLock) {
            cachedHmacKeyBytes?.let { return@synchronized it }
            val prefs = getSecurePrefs(context.applicationContext)
            val existingHex = prefs.getString(KEY_INTERNAL_ACTION_HMAC_KEY_HEX, null)?.trim()
            val decoded = existingHex?.let(::hexToBytesOrNull)?.takeIf { it.size == 32 }
            val keyBytes = decoded ?: ByteArray(32).also { fresh ->
                SecureRandom().nextBytes(fresh)
                prefs.edit().putString(KEY_INTERNAL_ACTION_HMAC_KEY_HEX, bytesToHex(fresh)).apply()
            }
            cachedHmacKeyBytes = keyBytes
            keyBytes
        }
    }

    internal fun buildActionAuthPayload(action: String, number: String, sipSlot: Int): String {
        return "${action.trim()}|${number.trim()}|$sipSlot"
    }

    internal fun computeActionAuthTag(secretKey: ByteArray, action: String, number: String, sipSlot: Int): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(secretKey, "HmacSHA256"))
        val digest = mac.doFinal(buildActionAuthPayload(action, number, sipSlot).toByteArray(StandardCharsets.UTF_8))
        return bytesToHex(digest)
    }

    internal fun verifyActionAuthTag(
        secretKey: ByteArray,
        action: String,
        number: String,
        sipSlot: Int,
        providedTag: String?
    ): Boolean {
        val candidate = providedTag?.trim().orEmpty()
        if (candidate.length != 64) return false
        val providedBytes = hexToBytesOrNull(candidate) ?: return false
        val expectedBytes = hexToBytesOrNull(computeActionAuthTag(secretKey, action, number, sipSlot))
            ?: return false
        return MessageDigest.isEqual(expectedBytes, providedBytes)
    }

    fun signInternalAction(
        context: Context,
        action: String,
        number: String,
        sipSlot: Int
    ): String {
        val key = getOrCreateActionHmacKey(context)
        return computeActionAuthTag(key, action, number, sipSlot)
    }

    fun verifyInternalAction(
        context: Context,
        action: String,
        number: String,
        sipSlot: Int,
        providedTag: String?
    ): Boolean {
        if (providedTag.isNullOrBlank()) return false
        return runCatching {
            val key = getOrCreateActionHmacKey(context)
            verifyActionAuthTag(key, action, number, sipSlot, providedTag)
        }.getOrDefault(false)
    }

    private fun bytesToHex(bytes: ByteArray): String {
        val out = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            val v = b.toInt() and 0xFF
            out.append(HEX_CHARS[v ushr 4])
            out.append(HEX_CHARS[v and 0x0F])
        }
        return out.toString()
    }

    private fun hexToBytesOrNull(hex: String): ByteArray? {
        if (hex.length % 2 != 0) return null
        val out = ByteArray(hex.length / 2)
        for (i in out.indices) {
            val hi = Character.digit(hex[i * 2], 16)
            val lo = Character.digit(hex[i * 2 + 1], 16)
            if (hi < 0 || lo < 0) return null
            out[i] = ((hi shl 4) or lo).toByte()
        }
        return out
    }

    private const val HEX_CHARS = "0123456789abcdef"

    private fun hydrateCountsLocked(appCtx: Context) {
        if (countsHydrated) return
        val prefs = getSecurePrefs(appCtx)
        if (!prefs.contains(KEY_UNREAD_SIM_COUNT) && !prefs.contains(KEY_UNREAD_SIP_COUNT)) {
            runCatching {
                val legacy = appCtx.getSharedPreferences(LEGACY_PREFS_NAME, Context.MODE_PRIVATE)
                val legacySim = legacy.getInt(KEY_UNREAD_SIM_COUNT, 0).coerceAtLeast(0)
                val legacySip = legacy.getInt(KEY_UNREAD_SIP_COUNT, 0).coerceAtLeast(0)
                if (legacySim > 0 || legacySip > 0) {
                    prefs.edit()
                        .putInt(KEY_UNREAD_SIM_COUNT, legacySim)
                        .putInt(KEY_UNREAD_SIP_COUNT, legacySip)
                        .apply()
                }
                appCtx.deleteSharedPreferences(LEGACY_PREFS_NAME)
            }
        }
        unreadSimMissedCount = prefs.getInt(KEY_UNREAD_SIM_COUNT, 0).coerceAtLeast(0)
        unreadSipMissedCount = prefs.getInt(KEY_UNREAD_SIP_COUNT, 0).coerceAtLeast(0)
        unreadOfflineMissedCount = prefs.getInt(KEY_UNREAD_OFFLINE_COUNT, 0).coerceAtLeast(0)
        countsHydrated = true
    }

    private fun persistCountsLocked(appCtx: Context): Int {
        val prefs = getSecurePrefs(appCtx)
        prefs.edit()
            .putInt(KEY_UNREAD_SIM_COUNT, unreadSimMissedCount)
            .putInt(KEY_UNREAD_SIP_COUNT, unreadSipMissedCount)
            .putInt(KEY_UNREAD_OFFLINE_COUNT, unreadOfflineMissedCount)
            .apply()
        return LauncherBadgeHelper.normalizeBadgeCount(
            simCount = unreadSimMissedCount,
            sipCount = unreadSipMissedCount,
            offlineCount = unreadOfflineMissedCount
        )
    }

    fun getUnreadMissedCount(context: Context): Int {
        val appCtx = context.applicationContext
        return synchronized(countLock) {
            hydrateCountsLocked(appCtx)
            LauncherBadgeHelper.normalizeBadgeCount(
                simCount = unreadSimMissedCount,
                sipCount = unreadSipMissedCount,
                offlineCount = unreadOfflineMissedCount
            )
        }
    }

    /**
     * Returns true when either the persisted unread missed-call counter is non-zero OR any
     * missed-call notification (SIM, live SIP, or offline SIP) is currently posted in the shade.
     */
    fun hasPendingMissedBadgeOrNotifications(context: Context): Boolean {
        val appCtx = context.applicationContext
        if (getUnreadMissedCount(appCtx) > 0) return true
        val notificationManager =
            appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return false
        return runCatching {
            notificationManager.activeNotifications.any { sbn ->
                sbn.id == NOTIFICATION_ID_SIM_MISSED ||
                    sbn.id == NOTIFICATION_ID_SIP_MISSED ||
                    sbn.id == NOTIFICATION_ID_OFFLINE_MISSED
            }
        }.getOrDefault(false)
    }

    fun showOrUpdateSimMissedCall(
        context: Context,
        count: Int,
        rawPhoneNumber: String?
    ) {
        val appCtx = context.applicationContext
        val safeSimCount = count.coerceAtLeast(0)
        val totalBadgeCount = synchronized(countLock) {
            hydrateCountsLocked(appCtx)
            unreadSimMissedCount = safeSimCount
            persistCountsLocked(appCtx)
        }

        val notificationManager =
            appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        if (notificationManager != null) {
            CallNotificationBuilder.ensureChannels(appCtx, notificationManager)
        }

        if (safeSimCount <= 0) {
            notificationManager?.cancel(NOTIFICATION_ID_SIM_MISSED)
            LauncherBadgeHelper.applyLauncherBadgeCount(appCtx, totalBadgeCount)
            return
        }

        LauncherBadgeHelper.applyLauncherBadgeCount(appCtx, totalBadgeCount)
        if (notificationManager == null || !canPostNotifications(appCtx)) return

        val cleanNumber = rawPhoneNumber?.trim().orEmpty()
        val resolvedName = if (cleanNumber.isNotBlank()) {
            resolveCallerDisplayName(appCtx, cleanNumber)
        } else {
            null
        }
        val carrierBadge = if (cleanNumber.isNotBlank()) {
            BangladeshNumberUtils.detectOperatorBadge(cleanNumber)
        } else {
            null
        }

        val unknownLabel = appCtx.getString(R.string.missed_call_unknown_caller)
        val callerDisplay = when {
            !resolvedName.isNullOrBlank() -> resolvedName
            cleanNumber.isNotBlank() -> cleanNumber
            else -> unknownLabel
        }

        val title = if (count == 1) {
            appCtx.getString(R.string.missed_call_title_single)
        } else {
            appCtx.getString(R.string.missed_call_title_multiple, count)
        }

        val contentText = if (count == 1) {
            when {
                !resolvedName.isNullOrBlank() && cleanNumber.isNotBlank() ->
                    "$resolvedName • $cleanNumber"
                cleanNumber.isNotBlank() && !carrierBadge.isNullOrBlank() ->
                    "$cleanNumber • $carrierBadge"
                else -> callerDisplay
            }
        } else {
            if (callerDisplay != unknownLabel) {
                "Latest: $callerDisplay"
            } else {
                appCtx.getString(R.string.missed_call_tap_to_view)
            }
        }

        val openMissedIntent = createOpenMissedCallsPendingIntent(appCtx, REQ_OPEN_SIM_MISSED)
        val dismissIntent = PendingIntent.getBroadcast(
            appCtx,
            REQ_DISMISS_SIM,
            Intent(appCtx, SimCallActionReceiver::class.java).apply {
                action = SimCallActionReceiver.ACTION_DISMISS_SIM_MISSED
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(appCtx, CallNotificationBuilder.CHANNEL_MISSED_CALL_ID)
            .setSmallIcon(R.drawable.ic_stat_missed_call)
            .setColor(ContextCompat.getColor(appCtx, R.color.missed_call_notification_accent))
            .setContentTitle(title)
            .setContentText(contentText)
            .setCategory(NotificationCompat.CATEGORY_MISSED_CALL)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setNumber(safeSimCount)
            .setBadgeIconType(NotificationCompat.BADGE_ICON_SMALL)
            .setShowWhen(true)
            .setWhen(System.currentTimeMillis())
            .setContentIntent(openMissedIntent)
            .setDeleteIntent(dismissIntent)

        // Single SIM missed call with a dialable number -> "Call back" and "Message"
        if (safeSimCount == 1 && cleanNumber.isNotBlank()) {
            val callbackIntent = createActionPendingIntent(
                context = appCtx,
                requestCode = REQ_CALLBACK_SIM,
                action = ACTION_CALLBACK_SIM,
                number = cleanNumber,
                displayName = resolvedName
            )
            val messageIntent = createActionPendingIntent(
                context = appCtx,
                requestCode = REQ_MESSAGE_SIM,
                action = ACTION_MESSAGE_SIM,
                number = cleanNumber,
                displayName = resolvedName
            )
            builder.addAction(
                0,
                appCtx.getString(R.string.missed_call_action_callback),
                callbackIntent
            )
            builder.addAction(
                0,
                appCtx.getString(R.string.missed_call_action_message),
                messageIntent
            )
        }

        val notification = builder.build()
        LauncherBadgeHelper.applyNotificationBadgeCount(notification, safeSimCount)
        notificationManager.notify(NOTIFICATION_ID_SIM_MISSED, notification)
    }

    fun recordAndShowSipMissedCall(
        context: Context,
        number: String,
        displayName: String?,
        accountSlot: Int
    ) {
        val appCtx = context.applicationContext
        val cleanNumber = number.trim()
        val resolvedName = displayName?.trim()?.takeIf { it.isNotBlank() }
            ?: if (cleanNumber.isNotBlank()) resolveCallerDisplayName(appCtx, cleanNumber) else null
        val canonical = BangladeshNumberUtils.canonicalKey(cleanNumber).ifBlank { cleanNumber }

        val count: Int
        val totalBadgeCount: Int
        val sameCallerOnly: Boolean
        val slot = accountSlot.coerceAtLeast(1)

        synchronized(countLock) {
            hydrateCountsLocked(appCtx)
            if (unreadSipMissedCount == 0) {
                unreadSipSingleCallerCanonical = canonical.takeIf { it.isNotBlank() }
                unreadSipHasMultipleCallers = false
            } else if (canonical.isBlank() || unreadSipSingleCallerCanonical != canonical) {
                unreadSipHasMultipleCallers = true
            }
            unreadSipMissedCount += 1
            latestSipNumber = cleanNumber
            latestSipName = resolvedName
            latestSipSlot = slot
            count = unreadSipMissedCount
            sameCallerOnly = !unreadSipHasMultipleCallers
            totalBadgeCount = persistCountsLocked(appCtx)
        }

        LauncherBadgeHelper.applyLauncherBadgeCount(appCtx, totalBadgeCount)

        val notificationManager =
            appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        CallNotificationBuilder.ensureChannels(appCtx, notificationManager)
        if (!canPostNotifications(appCtx)) return

        val unknownLabel = appCtx.getString(R.string.missed_call_unknown_caller)
        val callerDisplay = when {
            !resolvedName.isNullOrBlank() -> resolvedName
            cleanNumber.isNotBlank() -> cleanNumber
            else -> unknownLabel
        }

        val title = if (count == 1) {
            appCtx.getString(R.string.missed_sip_call_title_single)
        } else {
            appCtx.getString(R.string.missed_sip_call_title_multiple, count)
        }

        val lineLabel = "SIP $slot"
        val contentText = if (count == 1) {
            "$callerDisplay • $lineLabel"
        } else {
            "Latest: $callerDisplay • $lineLabel"
        }

        val openMissedIntent = createOpenMissedCallsPendingIntent(appCtx, REQ_OPEN_SIP_MISSED)
        val dismissIntent = PendingIntent.getBroadcast(
            appCtx,
            REQ_DISMISS_SIP,
            Intent(appCtx, SimCallActionReceiver::class.java).apply {
                action = SimCallActionReceiver.ACTION_DISMISS_SIP_MISSED
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(appCtx, CallNotificationBuilder.CHANNEL_MISSED_CALL_ID)
            .setSmallIcon(R.drawable.ic_stat_missed_call)
            .setColor(ContextCompat.getColor(appCtx, R.color.missed_call_notification_accent))
            .setContentTitle(title)
            .setContentText(contentText)
            .setCategory(NotificationCompat.CATEGORY_MISSED_CALL)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setNumber(count)
            .setBadgeIconType(NotificationCompat.BADGE_ICON_SMALL)
            .setShowWhen(true)
            .setWhen(System.currentTimeMillis())
            .setContentIntent(openMissedIntent)
            .setDeleteIntent(dismissIntent)

        // SIP missed call -> "Call back" action ONLY (no Message action)
        if (sameCallerOnly && cleanNumber.isNotBlank()) {
            val callbackIntent = createActionPendingIntent(
                context = appCtx,
                requestCode = REQ_CALLBACK_SIP,
                action = ACTION_CALLBACK_SIP,
                number = cleanNumber,
                displayName = resolvedName,
                sipSlot = slot
            )
            builder.addAction(
                0,
                appCtx.getString(R.string.missed_call_action_callback),
                callbackIntent
            )
        }

        val notification = builder.build()
        LauncherBadgeHelper.applyNotificationBadgeCount(notification, count)
        notificationManager.notify(NOTIFICATION_ID_SIP_MISSED, notification)
    }

    @SuppressLint("MissingPermission")
    fun clearSimMissedNotification(
        context: Context,
        cancelTelecomCounter: Boolean = true
    ) {
        val appCtx = context.applicationContext
        val totalRemaining = synchronized(countLock) {
            hydrateCountsLocked(appCtx)
            unreadSimMissedCount = 0
            persistCountsLocked(appCtx)
        }
        val notificationManager =
            appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        notificationManager?.cancel(NOTIFICATION_ID_SIM_MISSED)

        if (cancelTelecomCounter && TelecomHelper.isDefaultDialer(appCtx)) {
            runCatching {
                val telecomManager = appCtx.getSystemService(TelecomManager::class.java)
                telecomManager?.cancelMissedCallsNotification()
            }
        }
        markSystemMissedCallsAsRead(appCtx)
        LauncherBadgeHelper.applyLauncherBadgeCount(appCtx, totalRemaining)
    }

    data class OfflineMissedCallItem(
        val number: String,
        val displayName: String?,
        val accountSlot: Int,
        val accountLabel: String,
        val timestampMillis: Long
    )

    /**
     * Posts a dedicated "Missed call (offline)" notification when server CDR sync detects calls
     * that arrived while the user was offline. All timestamps are already converted from UTC (+0)
     * to epoch millis and rendered in the device's local timezone.
     */
    fun showOfflineMissedCallsNotification(
        context: Context,
        items: List<OfflineMissedCallItem>
    ) {
        if (items.isEmpty()) return
        val appCtx = context.applicationContext
        val sorted = items.sortedByDescending { it.timestampMillis }
        val count = sorted.size
        val totalBadgeCount = synchronized(countLock) {
            hydrateCountsLocked(appCtx)
            unreadOfflineMissedCount = count
            persistCountsLocked(appCtx)
        }
        LauncherBadgeHelper.applyLauncherBadgeCount(appCtx, totalBadgeCount)

        val notificationManager =
            appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        CallNotificationBuilder.ensureChannels(appCtx, notificationManager)
        if (!canPostNotifications(appCtx)) return

        val latest = sorted.first()
        val cleanNumber = latest.number.trim()
        val resolvedName = latest.displayName?.trim()?.takeIf { it.isNotBlank() }
            ?: if (cleanNumber.isNotBlank()) resolveCallerDisplayName(appCtx, cleanNumber) else null
        val unknownLabel = appCtx.getString(R.string.missed_call_unknown_caller)
        val callerDisplay = when {
            !resolvedName.isNullOrBlank() -> resolvedName
            cleanNumber.isNotBlank() -> cleanNumber
            else -> unknownLabel
        }

        val localTimeLabel = formatLocalNotificationTime(appCtx, latest.timestampMillis)
        val title = if (count == 1) {
            appCtx.getString(R.string.missed_call_offline_title_single)
        } else {
            appCtx.getString(R.string.missed_call_offline_title_multiple, count)
        }
        val lineLabel = latest.accountLabel.ifBlank { "SIP ${latest.accountSlot.coerceAtLeast(1)}" }
        val contentText = if (count == 1) {
            "$callerDisplay • $lineLabel • $localTimeLabel"
        } else {
            "Latest: $callerDisplay • $localTimeLabel"
        }

        val openMissedIntent = createOpenMissedCallsPendingIntent(appCtx, REQ_OPEN_OFFLINE_MISSED)
        val dismissIntent = PendingIntent.getBroadcast(
            appCtx,
            REQ_DISMISS_OFFLINE,
            Intent(appCtx, SimCallActionReceiver::class.java).apply {
                action = SimCallActionReceiver.ACTION_DISMISS_OFFLINE_MISSED
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val whenMillis = latest.timestampMillis.takeIf { it > 0L } ?: System.currentTimeMillis()
        val builder = NotificationCompat.Builder(appCtx, CallNotificationBuilder.CHANNEL_MISSED_CALL_ID)
            .setSmallIcon(R.drawable.ic_stat_missed_call)
            .setColor(ContextCompat.getColor(appCtx, R.color.missed_call_notification_accent))
            .setContentTitle(title)
            .setContentText(contentText)
            .setCategory(NotificationCompat.CATEGORY_MISSED_CALL)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setNumber(count)
            .setBadgeIconType(NotificationCompat.BADGE_ICON_SMALL)
            .setShowWhen(true)
            .setWhen(whenMillis)
            .setContentIntent(openMissedIntent)
            .setDeleteIntent(dismissIntent)

        if (count > 1) {
            val inbox = NotificationCompat.InboxStyle().setBigContentTitle(title)
            sorted.take(5).forEach { item ->
                val itemNum = item.number.trim()
                val itemName = item.displayName?.trim()?.takeIf { it.isNotBlank() }
                    ?: if (itemNum.isNotBlank()) resolveCallerDisplayName(appCtx, itemNum) else null
                val itemCaller = itemName ?: itemNum.ifBlank { unknownLabel }
                val itemTime = formatLocalNotificationTime(appCtx, item.timestampMillis)
                inbox.addLine("$itemCaller • $itemTime")
            }
            builder.setStyle(inbox)
        }

        val distinctCallers = sorted.map {
            BangladeshNumberUtils.canonicalKey(it.number).ifBlank { it.number.trim() }
        }.toSet()
        if (distinctCallers.size == 1 && cleanNumber.isNotBlank()) {
            val callbackIntent = createActionPendingIntent(
                context = appCtx,
                requestCode = REQ_CALLBACK_OFFLINE_SIP,
                action = ACTION_CALLBACK_SIP,
                number = cleanNumber,
                displayName = resolvedName,
                sipSlot = latest.accountSlot.coerceAtLeast(1)
            )
            builder.addAction(
                0,
                appCtx.getString(R.string.missed_call_action_callback),
                callbackIntent
            )
        }

        val notification = builder.build()
        LauncherBadgeHelper.applyNotificationBadgeCount(notification, count)
        notificationManager.notify(NOTIFICATION_ID_OFFLINE_MISSED, notification)
    }

    private fun formatLocalNotificationTime(context: Context, timestampMillis: Long): String {
        if (timestampMillis <= 0L) return ""
        val timeText = android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date(timestampMillis))
        return if (android.text.format.DateUtils.isToday(timestampMillis)) {
            timeText
        } else {
            val dateText = android.text.format.DateFormat.getMediumDateFormat(context).format(java.util.Date(timestampMillis))
            "$dateText, $timeText"
        }
    }

    fun clearSipMissedNotification(context: Context) {
        val appCtx = context.applicationContext
        val totalRemaining = synchronized(countLock) {
            hydrateCountsLocked(appCtx)
            unreadSipMissedCount = 0
            unreadSipSingleCallerCanonical = null
            unreadSipHasMultipleCallers = false
            latestSipNumber = ""
            latestSipName = null
            latestSipSlot = 1
            persistCountsLocked(appCtx)
        }
        val notificationManager =
            appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        notificationManager?.cancel(NOTIFICATION_ID_SIP_MISSED)
        LauncherBadgeHelper.applyLauncherBadgeCount(appCtx, totalRemaining)
    }

    fun clearOfflineMissedNotification(context: Context) {
        val appCtx = context.applicationContext
        val totalRemaining = synchronized(countLock) {
            hydrateCountsLocked(appCtx)
            unreadOfflineMissedCount = 0
            persistCountsLocked(appCtx)
        }
        val notificationManager =
            appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        notificationManager?.cancel(NOTIFICATION_ID_OFFLINE_MISSED)
        LauncherBadgeHelper.applyLauncherBadgeCount(appCtx, totalRemaining)
    }

    @SuppressLint("MissingPermission")
    fun clearAllMissedNotifications(
        context: Context,
        cancelTelecomCounter: Boolean = true
    ) {
        val appCtx = context.applicationContext
        synchronized(countLock) {
            hydrateCountsLocked(appCtx)
            unreadSimMissedCount = 0
            unreadSipMissedCount = 0
            unreadOfflineMissedCount = 0
            unreadSipSingleCallerCanonical = null
            unreadSipHasMultipleCallers = false
            latestSipNumber = ""
            latestSipName = null
            latestSipSlot = 1
            persistCountsLocked(appCtx)
        }
        val notificationManager =
            appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        notificationManager?.cancel(NOTIFICATION_ID_SIM_MISSED)
        notificationManager?.cancel(NOTIFICATION_ID_SIP_MISSED)
        notificationManager?.cancel(NOTIFICATION_ID_OFFLINE_MISSED)

        if (cancelTelecomCounter && TelecomHelper.isDefaultDialer(appCtx)) {
            runCatching {
                val telecomManager = appCtx.getSystemService(TelecomManager::class.java)
                telecomManager?.cancelMissedCallsNotification()
            }
        }
        markSystemMissedCallsAsRead(appCtx)
        LauncherBadgeHelper.applyLauncherBadgeCount(appCtx, 0)
    }

    @SuppressLint("MissingPermission")
    private fun markSystemMissedCallsAsRead(context: Context) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALL_LOG) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        runCatching {
            val values = ContentValues().apply {
                put(CallLog.Calls.IS_READ, 1)
                put(CallLog.Calls.NEW, 0)
            }
            context.contentResolver.update(
                CallLog.Calls.CONTENT_URI,
                values,
                "${CallLog.Calls.TYPE} = ? AND (${CallLog.Calls.IS_READ} = 0 OR ${CallLog.Calls.NEW} = 1)",
                arrayOf(CallLog.Calls.MISSED_TYPE.toString())
            )
        }
    }

    private fun canPostNotifications(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }
        return true
    }

    private fun createOpenMissedCallsPendingIntent(
        context: Context,
        requestCode: Int
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_MISSED_CALLS, true)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun createActionPendingIntent(
        context: Context,
        requestCode: Int,
        action: String,
        number: String,
        displayName: String? = null,
        sipSlot: Int = 1
    ): PendingIntent {
        val cleanNumber = number.trim()
        val authTag = signInternalAction(context, action, cleanNumber, sipSlot)
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_MISSED_ACTION, action)
            putExtra(EXTRA_MISSED_NUMBER, cleanNumber)
            if (!displayName.isNullOrBlank()) {
                putExtra(EXTRA_MISSED_NAME, displayName)
            }
            putExtra(EXTRA_MISSED_SIP_SLOT, sipSlot)
            putExtra(EXTRA_INTERNAL_AUTH_TAG, authTag)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun resolveCallerDisplayName(context: Context, phoneNumber: String): String? {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            val lookupUri = Uri.withAppendedPath(
                ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                Uri.encode(phoneNumber)
            )
            val fromContacts = runCatching {
                context.contentResolver.query(
                    lookupUri,
                    arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        cursor.getString(0)?.trim()?.takeIf { it.isNotBlank() }
                    } else {
                        null
                    }
                }
            }.getOrNull()
            if (!fromContacts.isNullOrBlank()) return fromContacts
        }

        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            return runCatching {
                context.contentResolver.query(
                    CallLog.Calls.CONTENT_URI,
                    arrayOf(CallLog.Calls.CACHED_NAME, CallLog.Calls.NUMBER),
                    "${CallLog.Calls.TYPE} = ?",
                    arrayOf(CallLog.Calls.MISSED_TYPE.toString()),
                    "${CallLog.Calls.DATE} DESC"
                )?.use { cursor ->
                    val nameIdx = cursor.getColumnIndex(CallLog.Calls.CACHED_NAME)
                    val numIdx = cursor.getColumnIndex(CallLog.Calls.NUMBER)
                    val targetKey = BangladeshNumberUtils.canonicalKey(phoneNumber)
                    var inspected = 0
                    while (cursor.moveToNext() && inspected < 15) {
                        inspected++
                        val rowNum = if (numIdx >= 0) cursor.getString(numIdx).orEmpty() else ""
                        val rowName = if (nameIdx >= 0) cursor.getString(nameIdx)?.trim() else null
                        if (!rowName.isNullOrBlank() &&
                            (rowNum == phoneNumber ||
                                (targetKey.isNotEmpty() && BangladeshNumberUtils.canonicalKey(rowNum) == targetKey))
                        ) {
                            return@use rowName
                        }
                    }
                    null
                }
            }.getOrNull()
        }

        return null
    }
}
