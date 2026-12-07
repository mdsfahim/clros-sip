package com.example.telecom

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.DialerRepository
import com.example.security.AppCryptoVault
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Receives [ScheduledCallReminderManager.ACTION_FIRE_REMINDER] alarms to post high-priority
 * scheduled call notifications with a direct Call Now button, and restores alarms after device
 * reboot ([Intent.ACTION_BOOT_COMPLETED]).
 */
class ScheduledCallReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val appCtx = context.applicationContext
        val pendingResult = goAsync()

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                AppCryptoVault.init(appCtx)
                when (action) {
                    Intent.ACTION_BOOT_COMPLETED,
                    Intent.ACTION_TIME_CHANGED,
                    Intent.ACTION_TIMEZONE_CHANGED -> {
                        ScheduledCallReminderManager.rescheduleAllUpcomingBlocking(appCtx)
                    }
                    ScheduledCallReminderManager.ACTION_FIRE_REMINDER -> {
                        val scheduleId = intent.getLongExtra(
                            ScheduledCallReminderManager.EXTRA_SCHEDULE_ID,
                            -1L
                        )
                        val offsetMinutes = intent.getIntExtra(
                            ScheduledCallReminderManager.EXTRA_OFFSET_MINUTES,
                            0
                        )
                        if (scheduleId > 0L) {
                            val repo = DialerRepository(appCtx)
                            val item = repo.getScheduledCallById(scheduleId)
                            if (item != null && !item.isCompleted) {
                                ScheduledCallReminderManager.showReminderNotification(
                                    context = appCtx,
                                    item = item,
                                    offsetMinutes = offsetMinutes
                                )
                            }
                        }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
