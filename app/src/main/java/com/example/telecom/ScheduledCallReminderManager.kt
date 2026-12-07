package com.example.telecom

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.DialerRepository
import com.example.data.local.ScheduledCallEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Schedules, cancels, and posts local reminder notifications for [ScheduledCallEntity] entries.
 *
 * Fires notifications for every user-selected pre-call offset (`60`, `30`, `10`, `5` minutes)
 * **plus** `0` minutes (exact scheduled time), each including a direct `Call now` action button
 * that launches [MainActivity] directly (Android 12+ trampoline compliant).
 */
object ScheduledCallReminderManager {

    const val CHANNEL_ID = "clros_scheduled_call_reminders"
    const val ACTION_FIRE_REMINDER = "com.example.ACTION_FIRE_SCHEDULED_CALL_REMINDER"

    const val EXTRA_SCHEDULE_ID = "com.example.EXTRA_SCHEDULED_CALL_ID"
    const val EXTRA_OFFSET_MINUTES = "com.example.EXTRA_SCHEDULED_OFFSET_MINUTES"
    const val EXTRA_CALL_NOW_NUMBER = "com.example.EXTRA_SCHEDULED_CALL_NOW_NUMBER"
    const val EXTRA_CALL_NOW_NAME = "com.example.EXTRA_SCHEDULED_CALL_NOW_NAME"
    const val EXTRA_OPEN_SCHEDULED_CALLS = "com.example.EXTRA_OPEN_SCHEDULED_CALLS"

    private const val NOTIFICATION_ID_BASE = 25_000
    private val ALL_POSSIBLE_OFFSETS = listOf(60, 30, 10, 5, 0)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun ensureChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.notification_channel_scheduled_calls_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.notification_channel_scheduled_calls_desc)
            enableVibration(true)
        }
        nm.createNotificationChannel(channel)
    }

    /**
     * Pure helper returning the list of `(offsetMinutes, triggerAtMillis)` pairs to schedule for
     * [item] relative to [nowMillis]. Includes all chosen pre-call offsets plus `0` (exact time),
     * skipping triggers already in the past.
     */
    fun computeTriggerTimestamps(
        item: ScheduledCallEntity,
        nowMillis: Long = System.currentTimeMillis()
    ): List<Pair<Int, Long>> {
        if (item.isCompleted) return emptyList()
        val offsets = (item.reminderOffsetsMinutes + 0).sortedDescending()
        return offsets.mapNotNull { offsetMin ->
            val triggerAt = item.scheduledAtMillis - (offsetMin * 60_000L)
            if (triggerAt > nowMillis - 5_000L) {
                offsetMin to triggerAt.coerceAtLeast(nowMillis + 1_000L)
            } else {
                null
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun scheduleAlarmsForItem(context: Context, item: ScheduledCallEntity) {
        if (item.id <= 0L) return
        ensureChannel(context)
        cancelAlarmsForItem(context, item.id)
        if (item.isCompleted) return

        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val triggers = computeTriggerTimestamps(item)
        if (triggers.isEmpty()) return

        val canUseExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { alarmManager.canScheduleExactAlarms() }.getOrDefault(false)
        } else {
            true
        }

        for ((offsetMinutes, triggerAtMillis) in triggers) {
            val pi = buildAlarmPendingIntent(context, item.id, offsetMinutes)
            runCatching {
                if (canUseExact) {
                    alarmManager.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        triggerAtMillis,
                        pi
                    )
                } else {
                    alarmManager.setAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        triggerAtMillis,
                        pi
                    )
                }
            }
        }
    }

    fun cancelAlarmsForItem(context: Context, scheduleId: Long) {
        if (scheduleId <= 0L) return
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        for (offset in ALL_POSSIBLE_OFFSETS) {
            val pi = buildAlarmPendingIntent(context, scheduleId, offset)
            runCatching { alarmManager.cancel(pi) }
            pi.cancel()
        }
        val nm = context.getSystemService(NotificationManager::class.java)
        for (offset in ALL_POSSIBLE_OFFSETS) {
            nm?.cancel(notificationIdFor(scheduleId, offset))
        }
    }

    fun rescheduleAllUpcomingAsync(context: Context) {
        val appCtx = context.applicationContext
        scope.launch {
            rescheduleAllUpcomingBlocking(appCtx)
        }
    }

    suspend fun rescheduleAllUpcomingBlocking(context: Context) {
        val appCtx = context.applicationContext
        ensureChannel(appCtx)
        val repo = DialerRepository(appCtx)
        val now = System.currentTimeMillis()
        val items = runCatching { repo.getAllScheduledCallsOnce() }.getOrDefault(emptyList())
        items.filter { !it.isCompleted && it.scheduledAtMillis > now - 60_000L }
            .forEach { item -> scheduleAlarmsForItem(appCtx, item) }
    }

    @SuppressLint("MissingPermission")
    fun showReminderNotification(
        context: Context,
        item: ScheduledCallEntity,
        offsetMinutes: Int
    ) {
        val appCtx = context.applicationContext
        ensureChannel(appCtx)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                appCtx,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val nm = appCtx.getSystemService(NotificationManager::class.java) ?: return
        val notifId = notificationIdFor(item.id, offsetMinutes)

        val timingLabel = when (offsetMinutes) {
            60 -> appCtx.getString(R.string.scheduled_call_notif_in_1h)
            30 -> appCtx.getString(R.string.scheduled_call_notif_in_30m)
            10 -> appCtx.getString(R.string.scheduled_call_notif_in_10m)
            5 -> appCtx.getString(R.string.scheduled_call_notif_in_5m)
            else -> appCtx.getString(R.string.scheduled_call_notif_due_now)
        }
        val timeFormatted = SimpleDateFormat("hh:mm a", Locale.getDefault())
            .format(Date(item.scheduledAtMillis))

        val title = "$timingLabel • ${item.title}"
        val body = buildString {
            append(item.number)
            append(" • ")
            append(timeFormatted)
            if (item.note.isNotBlank()) {
                append("\n")
                append(item.note)
            }
        }

        val openIntent = Intent(appCtx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_SCHEDULED_CALLS, true)
            putExtra(EXTRA_SCHEDULE_ID, item.id)
        }
        val openPendingIntent = PendingIntent.getActivity(
            appCtx,
            requestCodeFor(item.id, offsetMinutes, isCallNow = false),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val callNowIntent = Intent(appCtx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_CALL_NOW_NUMBER, item.number)
            putExtra(EXTRA_CALL_NOW_NAME, item.displayName)
            putExtra(EXTRA_SCHEDULE_ID, item.id)
        }
        val callNowPendingIntent = PendingIntent.getActivity(
            appCtx,
            requestCodeFor(item.id, offsetMinutes, isCallNow = true),
            callNowIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(appCtx, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_call_active)
            .setContentTitle(title)
            .setContentText(
                if (item.note.isNotBlank()) item.note else "${item.number} • $timeFormatted"
            )
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openPendingIntent)
            .addAction(
                R.drawable.ic_stat_call_active,
                appCtx.getString(R.string.scheduled_call_notif_action_call_now),
                callNowPendingIntent
            )
            .build()

        nm.notify(notifId, notification)
    }

    private fun buildAlarmPendingIntent(
        context: Context,
        scheduleId: Long,
        offsetMinutes: Int
    ): PendingIntent {
        val intent = Intent(context.applicationContext, ScheduledCallReceiver::class.java).apply {
            action = ACTION_FIRE_REMINDER
            putExtra(EXTRA_SCHEDULE_ID, scheduleId)
            putExtra(EXTRA_OFFSET_MINUTES, offsetMinutes)
        }
        return PendingIntent.getBroadcast(
            context.applicationContext,
            requestCodeFor(scheduleId, offsetMinutes, isCallNow = false),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun requestCodeFor(scheduleId: Long, offsetMinutes: Int, isCallNow: Boolean): Int {
        val base = ((scheduleId % 100_000L).toInt() * 16) + offsetBucket(offsetMinutes) * 2
        return NOTIFICATION_ID_BASE + base + if (isCallNow) 1 else 0
    }

    private fun notificationIdFor(scheduleId: Long, offsetMinutes: Int): Int {
        return NOTIFICATION_ID_BASE + ((scheduleId % 100_000L).toInt() * 8) + offsetBucket(offsetMinutes)
    }

    private fun offsetBucket(offsetMinutes: Int): Int = when (offsetMinutes) {
        60 -> 1
        30 -> 2
        10 -> 3
        5 -> 4
        else -> 0
    }
}
