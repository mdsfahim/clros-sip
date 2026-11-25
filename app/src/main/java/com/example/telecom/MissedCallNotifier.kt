package com.example.telecom

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.CallLog
import android.provider.ContactsContract
import android.telecom.TelecomManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.BangladeshNumberUtils
import com.example.sip.CallNotificationBuilder

/**
 * Manages CLros Sip's own missed call notifications for both:
 * 1. Cellular SIM missed calls delegated by Android Telecom via
 *    [TelecomManager.ACTION_SHOW_MISSED_CALLS_NOTIFICATION] when CLros Sip is the Default Phone App.
 * 2. Missed incoming SIP calls emitted by [com.example.sip.SipManager].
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

    const val EXTRA_OPEN_MISSED_CALLS = "com.example.EXTRA_OPEN_MISSED_CALLS"
    const val EXTRA_MISSED_ACTION = "com.example.EXTRA_MISSED_ACTION"
    const val EXTRA_MISSED_NUMBER = "com.example.EXTRA_MISSED_NUMBER"
    const val EXTRA_MISSED_NAME = "com.example.EXTRA_MISSED_NAME"
    const val EXTRA_MISSED_SIP_SLOT = "com.example.EXTRA_MISSED_SIP_SLOT"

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

    private val sipLock = Any()
    private var unreadSipMissedCount: Int = 0
    private var unreadSipSingleCallerCanonical: String? = null
    private var unreadSipHasMultipleCallers: Boolean = false
    private var latestSipNumber: String = ""
    private var latestSipName: String? = null
    private var latestSipSlot: Int = 1

    fun showOrUpdateSimMissedCall(
        context: Context,
        count: Int,
        rawPhoneNumber: String?
    ) {
        val appCtx = context.applicationContext
        val notificationManager =
            appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        CallNotificationBuilder.ensureChannels(appCtx, notificationManager)

        if (count <= 0) {
            notificationManager.cancel(NOTIFICATION_ID_SIM_MISSED)
            return
        }

        if (!canPostNotifications(appCtx)) return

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
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(contentText)
            .setCategory(NotificationCompat.CATEGORY_MISSED_CALL)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setNumber(count)
            .setShowWhen(true)
            .setWhen(System.currentTimeMillis())
            .setContentIntent(openMissedIntent)
            .setDeleteIntent(dismissIntent)

        // Single SIM missed call with a dialable number -> "Call back" and "Message"
        if (count == 1 && cleanNumber.isNotBlank()) {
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

        notificationManager.notify(NOTIFICATION_ID_SIM_MISSED, builder.build())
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
        val sameCallerOnly: Boolean
        val slot = accountSlot.coerceAtLeast(1)

        synchronized(sipLock) {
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
        }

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
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(contentText)
            .setCategory(NotificationCompat.CATEGORY_MISSED_CALL)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setNumber(count)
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

        notificationManager.notify(NOTIFICATION_ID_SIP_MISSED, builder.build())
    }

    @SuppressLint("MissingPermission")
    fun clearSimMissedNotification(
        context: Context,
        cancelTelecomCounter: Boolean = true
    ) {
        val appCtx = context.applicationContext
        val notificationManager =
            appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        notificationManager?.cancel(NOTIFICATION_ID_SIM_MISSED)

        if (cancelTelecomCounter && TelecomHelper.isDefaultDialer(appCtx)) {
            runCatching {
                val telecomManager = appCtx.getSystemService(TelecomManager::class.java)
                telecomManager?.cancelMissedCallsNotification()
            }
        }
    }

    fun clearSipMissedNotification(context: Context) {
        synchronized(sipLock) {
            unreadSipMissedCount = 0
            unreadSipSingleCallerCanonical = null
            unreadSipHasMultipleCallers = false
            latestSipNumber = ""
            latestSipName = null
            latestSipSlot = 1
        }
        val appCtx = context.applicationContext
        val notificationManager =
            appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        notificationManager?.cancel(NOTIFICATION_ID_SIP_MISSED)
    }

    fun clearAllMissedNotifications(
        context: Context,
        cancelTelecomCounter: Boolean = true
    ) {
        clearSimMissedNotification(context, cancelTelecomCounter = cancelTelecomCounter)
        clearSipMissedNotification(context)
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
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_MISSED_ACTION, action)
            putExtra(EXTRA_MISSED_NUMBER, number)
            if (!displayName.isNullOrBlank()) {
                putExtra(EXTRA_MISSED_NAME, displayName)
            }
            putExtra(EXTRA_MISSED_SIP_SLOT, sipSlot)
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
