package com.example.sip

import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import com.example.CallActivity
import com.example.MainActivity
import com.example.R

/**
 * Shared Android CallStyle notification builder and channel manager used identically by both
 * [com.example.telecom.CLrosInCallService] (SIM calls) and [SipForegroundService] (SIP calls).
 *
 * Separates incoming call channels so that:
 * - When Floating Call Overlay is OFF (or device is locked), [CHANNEL_INCOMING_BANNER_ID]
 *   (`IMPORTANCE_HIGH`) shows Android's native heads-up banner sliding down from the status bar.
 * - When Floating Call Overlay is ON on an unlocked screen, [CHANNEL_INCOMING_SHADE_ID]
 *   (`IMPORTANCE_DEFAULT`, silent) keeps the system call notification in the shade WITHOUT
 *   dropping a duplicate heads-up banner over the black floating call popup.
 * - Running/minimized calls always post on [CHANNEL_ONGOING_CALL_ID] (`IMPORTANCE_LOW`, silent)
 *   so tapping the notification shade returns directly to the Active Call screen.
 */
object CallNotificationBuilder {

    const val CHANNEL_SERVICE_ID = "clros_sip_service"
    const val CHANNEL_INCOMING_BANNER_ID = "clros_call_incoming_banner_v2"
    const val CHANNEL_SIM_INCOMING_BANNER_ID = "clros_sim_incoming_banner"
    const val CHANNEL_INCOMING_SHADE_ID = "clros_call_incoming_shade_v2"
    const val CHANNEL_ONGOING_CALL_ID = "clros_call_ongoing_v3"
    private const val LEGACY_CHANNEL_ONGOING_CALL_ID = "clros_call_ongoing_v2"
    const val CHANNEL_MISSED_CALL_ID = "clros_call_missed_v2"
    private const val LEGACY_CHANNEL_MISSED_CALL_ID = "clros_call_missed"
    private const val ONGOING_CALL_ACCENT_COLOR = 0xFF0E9F6E.toInt()

    fun ensureChannels(context: Context, notificationManager: NotificationManager) {
        val serviceChannel = NotificationChannel(
            CHANNEL_SERVICE_ID,
            context.getString(R.string.notification_channel_sip_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = context.getString(R.string.notification_channel_sip_desc)
            setShowBadge(false)
            setSound(null, null)
        }

        val incomingBannerChannel = NotificationChannel(
            CHANNEL_INCOMING_BANNER_ID,
            context.getString(R.string.notification_channel_incoming_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.notification_channel_incoming_desc)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
        }

        // SIM incoming banner: IMPORTANCE_HIGH heads-up banner without duplicate sound (Telecom rings natively)
        val simIncomingBannerChannel = NotificationChannel(
            CHANNEL_SIM_INCOMING_BANNER_ID,
            context.getString(R.string.notification_channel_incoming_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.notification_channel_incoming_desc)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
        }

        // Non-banner channel for when the floating call popup is active on an unlocked screen
        val incomingShadeChannel = NotificationChannel(
            CHANNEL_INCOMING_SHADE_ID,
            context.getString(R.string.notification_channel_incoming_shade_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = context.getString(R.string.notification_channel_incoming_shade_desc)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
        }

        // Per Android CallStyle guidance, ongoing call channels MUST use IMPORTANCE_DEFAULT (silent)
        // so Android 12–16 displays the live status-bar call timer chip and persistent shade card.
        val ongoingCallChannel = NotificationChannel(
            CHANNEL_ONGOING_CALL_ID,
            context.getString(R.string.notification_channel_ongoing_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = context.getString(R.string.notification_channel_ongoing_desc)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
        }

        val missedCallChannel = NotificationChannel(
            CHANNEL_MISSED_CALL_ID,
            context.getString(R.string.notification_channel_missed_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.notification_channel_missed_desc)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setShowBadge(true)
            enableLights(true)
        }

        notificationManager.createNotificationChannel(serviceChannel)
        notificationManager.createNotificationChannel(incomingBannerChannel)
        notificationManager.createNotificationChannel(simIncomingBannerChannel)
        notificationManager.createNotificationChannel(incomingShadeChannel)
        notificationManager.createNotificationChannel(ongoingCallChannel)
        notificationManager.createNotificationChannel(missedCallChannel)
        runCatching { notificationManager.deleteNotificationChannel(LEGACY_CHANNEL_ONGOING_CALL_ID) }
        runCatching { notificationManager.deleteNotificationChannel(LEGACY_CHANNEL_MISSED_CALL_ID) }
    }

    fun isDeviceLockedOrScreenOff(context: Context): Boolean {
        val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        val power = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        return keyguard?.isKeyguardLocked == true || power?.isInteractive == false
    }

    fun createOpenActivityPendingIntent(
        context: Context,
        requestCode: Int,
        openCallUi: Boolean
    ): PendingIntent {
        val intent = if (openCallUi) {
            CallActivity.createIntent(context)
        } else {
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun createOpenCallActivityPendingIntent(
        context: Context,
        requestCode: Int
    ): PendingIntent {
        return PendingIntent.getActivity(
            context,
            requestCode,
            CallActivity.createIntent(context),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun buildIncomingCallNotification(
        context: Context,
        call: CallUiState,
        useBannerChannel: Boolean,
        useFullScreenIntent: Boolean,
        openCallRequestCode: Int,
        answerIntent: PendingIntent,
        declineIntent: PendingIntent
    ): Notification {
        val channelId = when {
            !useBannerChannel -> CHANNEL_INCOMING_SHADE_ID
            call.isSimCall -> CHANNEL_SIM_INCOMING_BANNER_ID
            else -> CHANNEL_INCOMING_BANNER_ID
        }
        val openCallIntent = createOpenCallActivityPendingIntent(
            context = context,
            requestCode = openCallRequestCode
        )
        val callerPerson = Person.Builder()
            .setName(call.title)
            .setImportant(true)
            .build()

        val subtitle = if (call.isSimCall) {
            val simTag = call.accountLabel.ifBlank { "SIM" }
            "Incoming cellular call • $simTag"
        } else {
            val lineInfo = call.accountLabel.ifBlank { "UDP 5060" }
            "Incoming Line ${call.accountSlot} • $lineInfo"
        }

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_clros_sip)
            .setContentTitle(call.title)
            .setContentText(subtitle)
            .setOngoing(true)
            .setAutoCancel(false)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(
                if (useBannerChannel) NotificationCompat.PRIORITY_MAX
                else NotificationCompat.PRIORITY_DEFAULT
            )
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openCallIntent)
            .setStyle(
                NotificationCompat.CallStyle.forIncomingCall(
                    callerPerson,
                    declineIntent,
                    answerIntent
                )
            )

        if (useFullScreenIntent) {
            builder.setFullScreenIntent(openCallIntent, true)
        }

        return builder.build()
    }

    fun buildOngoingCallNotification(
        context: Context,
        call: CallUiState,
        openCallRequestCode: Int,
        hangupIntent: PendingIntent
    ): Notification {
        val openCallIntent = createOpenCallActivityPendingIntent(
            context = context,
            requestCode = openCallRequestCode
        )
        val callerPerson = Person.Builder()
            .setName(call.title)
            .setImportant(true)
            .build()

        val lineLabel = if (call.isSimCall) {
            call.accountLabel.ifBlank { "SIM" }
        } else {
            "Line ${call.accountSlot}"
        }
        val recTag = if (call.isRecording) " • REC" else ""
        val subtitle = when (call.phase) {
            CallPhase.OUTGOING_CALLING -> if (call.statusDetail.startsWith("Ringing", ignoreCase = true)) {
                "Ringing via $lineLabel…"
            } else {
                "Calling via $lineLabel…"
            }
            CallPhase.ON_HOLD -> "On Hold • $lineLabel$recTag"
            CallPhase.CONNECTED -> if (call.isMuted) {
                "Muted • $lineLabel$recTag • Tap to return"
            } else {
                "Ongoing • $lineLabel$recTag • Tap to return"
            }
            else -> context.getString(R.string.provider_name)
        }

        val builder = NotificationCompat.Builder(context, CHANNEL_ONGOING_CALL_ID)
            .setSmallIcon(R.drawable.ic_stat_clros_sip)
            .setContentTitle(call.title)
            .setContentText(subtitle)
            .setOngoing(true)
            .setAutoCancel(false)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setColorized(true)
            .setColor(ONGOING_CALL_ACCENT_COLOR)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openCallIntent)
            .addPerson(callerPerson)
            .setStyle(
                NotificationCompat.CallStyle.forOngoingCall(
                    callerPerson,
                    hangupIntent
                )
            )

        if (call.phase == CallPhase.CONNECTED) {
            builder
                .setShowWhen(true)
                .setUsesChronometer(true)
                .setWhen(System.currentTimeMillis() - (call.durationSeconds * 1000L))
        }

        return builder.build()
    }

    /**
     * Standard non-CallStyle incoming notification used as a defense-in-depth fallback if OEM
     * restrictions block foreground-service promotion for `CallStyle`.
     */
    fun buildFallbackIncomingCallNotification(
        context: Context,
        call: CallUiState,
        useBannerChannel: Boolean,
        openCallRequestCode: Int,
        answerIntent: PendingIntent,
        declineIntent: PendingIntent
    ): Notification {
        val channelId = when {
            !useBannerChannel -> CHANNEL_INCOMING_SHADE_ID
            call.isSimCall -> CHANNEL_SIM_INCOMING_BANNER_ID
            else -> CHANNEL_INCOMING_BANNER_ID
        }
        val openCallIntent = createOpenCallActivityPendingIntent(
            context = context,
            requestCode = openCallRequestCode
        )
        val subtitle = if (call.isSimCall) {
            "Incoming cellular call • ${call.accountLabel.ifBlank { "SIM" }}"
        } else {
            "Incoming Line ${call.accountSlot} • ${call.accountLabel.ifBlank { "UDP 5060" }}"
        }
        return NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_clros_sip)
            .setContentTitle(call.title)
            .setContentText(subtitle)
            .setOngoing(true)
            .setAutoCancel(false)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(
                if (useBannerChannel) NotificationCompat.PRIORITY_HIGH
                else NotificationCompat.PRIORITY_DEFAULT
            )
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openCallIntent)
            .addAction(0, context.getString(R.string.action_decline), declineIntent)
            .addAction(0, context.getString(R.string.action_answer), answerIntent)
            .build()
    }

    /**
     * Standard non-CallStyle ongoing notification used as a defense-in-depth fallback if OEM
     * restrictions ever prevent `ServiceCompat.startForeground` with `CallStyle`.
     */
    fun buildFallbackOngoingCallNotification(
        context: Context,
        call: CallUiState,
        openCallRequestCode: Int,
        hangupIntent: PendingIntent
    ): Notification {
        val openCallIntent = createOpenCallActivityPendingIntent(
            context = context,
            requestCode = openCallRequestCode
        )
        val lineLabel = if (call.isSimCall) {
            call.accountLabel.ifBlank { "SIM" }
        } else {
            "Line ${call.accountSlot}"
        }
        val subtitle = when (call.phase) {
            CallPhase.OUTGOING_CALLING -> "Calling via $lineLabel • Tap to return"
            CallPhase.ON_HOLD -> "On Hold • $lineLabel • Tap to return"
            CallPhase.CONNECTED -> "Ongoing • $lineLabel • Tap to return"
            else -> context.getString(R.string.return_to_call_bar_tap_hint)
        }
        val builder = NotificationCompat.Builder(context, CHANNEL_ONGOING_CALL_ID)
            .setSmallIcon(R.drawable.ic_stat_clros_sip)
            .setContentTitle(call.title)
            .setContentText(subtitle)
            .setOngoing(true)
            .setAutoCancel(false)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setColor(ONGOING_CALL_ACCENT_COLOR)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openCallIntent)
            .addAction(0, context.getString(R.string.notification_action_return_to_call), openCallIntent)
            .addAction(0, context.getString(R.string.notification_action_hang_up), hangupIntent)

        if (call.phase == CallPhase.CONNECTED) {
            builder
                .setShowWhen(true)
                .setUsesChronometer(true)
                .setWhen(System.currentTimeMillis() - (call.durationSeconds * 1000L))
        }
        return builder.build()
    }
}
