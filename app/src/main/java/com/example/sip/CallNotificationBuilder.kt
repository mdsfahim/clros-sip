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
    const val CHANNEL_INCOMING_BANNER_ID = "clros_call_incoming_banner"
    const val CHANNEL_SIM_INCOMING_BANNER_ID = "clros_sim_incoming_banner"
    const val CHANNEL_INCOMING_SHADE_ID = "clros_call_incoming_shade"
    const val CHANNEL_ONGOING_CALL_ID = "clros_call_ongoing_v2"
    const val CHANNEL_MISSED_CALL_ID = "clros_call_missed"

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

        val ringtoneUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        val ringtoneAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val incomingBannerChannel = NotificationChannel(
            CHANNEL_INCOMING_BANNER_ID,
            context.getString(R.string.notification_channel_incoming_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.notification_channel_incoming_desc)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            enableVibration(true)
            vibrationPattern = longArrayOf(0L, 600L, 400L, 600L)
            setSound(ringtoneUri, ringtoneAttributes)
        }

        // SIM incoming banner: IMPORTANCE_HIGH heads-up banner without duplicate sound (Telecom rings natively)
        val simIncomingBannerChannel = NotificationChannel(
            CHANNEL_SIM_INCOMING_BANNER_ID,
            context.getString(R.string.notification_channel_incoming_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.notification_channel_incoming_desc)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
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
            enableVibration(false)
            setSound(null, null)
        }

        val ongoingCallChannel = NotificationChannel(
            CHANNEL_ONGOING_CALL_ID,
            context.getString(R.string.notification_channel_ongoing_name),
            NotificationManager.IMPORTANCE_LOW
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
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = context.getString(R.string.notification_channel_missed_desc)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setShowBadge(true)
        }

        notificationManager.createNotificationChannel(serviceChannel)
        notificationManager.createNotificationChannel(incomingBannerChannel)
        notificationManager.createNotificationChannel(simIncomingBannerChannel)
        notificationManager.createNotificationChannel(incomingShadeChannel)
        notificationManager.createNotificationChannel(ongoingCallChannel)
        notificationManager.createNotificationChannel(missedCallChannel)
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
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(call.title)
            .setContentText(subtitle)
            .setOngoing(true)
            .setAutoCancel(false)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(
                if (useBannerChannel) NotificationCompat.PRIORITY_MAX
                else NotificationCompat.PRIORITY_DEFAULT
            )
            .setSilent(!useBannerChannel)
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

        val notification = builder.build()
        if (useBannerChannel && !call.isSimCall) {
            notification.flags = notification.flags or Notification.FLAG_INSISTENT
        }
        return notification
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
            CallPhase.OUTGOING_CALLING -> "Calling via $lineLabel…"
            CallPhase.ON_HOLD -> "On Hold • $lineLabel$recTag"
            CallPhase.CONNECTED -> if (call.isMuted) {
                "Muted • $lineLabel$recTag • Tap to return"
            } else {
                "Ongoing • $lineLabel$recTag • Tap to return"
            }
            else -> context.getString(R.string.provider_name)
        }

        val builder = NotificationCompat.Builder(context, CHANNEL_ONGOING_CALL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(call.title)
            .setContentText(subtitle)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openCallIntent)
            .setStyle(
                NotificationCompat.CallStyle.forOngoingCall(
                    callerPerson,
                    hangupIntent
                )
            )

        if (call.phase == CallPhase.CONNECTED) {
            builder
                .setUsesChronometer(true)
                .setWhen(System.currentTimeMillis() - (call.durationSeconds * 1000L))
        }

        return builder.build()
    }
}
