package com.clros.telecom

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.clros.data.DialerRepository
import com.clros.data.SecureSessionStore
import com.clros.security.AppCryptoVault
import com.clros.sip.AppCallingMode
import com.clros.sip.CallOverlayController
import com.clros.sip.OverlayPermissionChecker
import com.clros.update.AppUpdateCheckJobService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Receives [ScheduledCallReminderManager.ACTION_FIRE_REMINDER] alarms to post high-priority
 * scheduled call notifications with a direct Call Now button, and restores alarms/state after
 * device reboot ([Intent.ACTION_BOOT_COMPLETED]) or APK upgrade ([Intent.ACTION_MY_PACKAGE_REPLACED]).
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
                    Intent.ACTION_MY_PACKAGE_REPLACED,
                    Intent.ACTION_TIME_CHANGED,
                    Intent.ACTION_TIMEZONE_CHANGED -> {
                        ScheduledCallReminderManager.rescheduleAllUpcomingBlocking(appCtx)
                        if (action == Intent.ACTION_MY_PACKAGE_REPLACED || action == Intent.ACTION_BOOT_COMPLETED) {
                            AppUpdateCheckJobService.schedulePeriodicChecks(appCtx)
                            val sessionStore = SecureSessionStore(appCtx)
                            val isSimMode = sessionStore.getCallingMode() == AppCallingMode.DEFAULT_DIALER_PLUS_SIP
                            TelecomHelper.setInCallServiceEnabled(appCtx, isSimMode)
                            val overlayOptIn = sessionStore.isFloatingOverlayEnabled() &&
                                OverlayPermissionChecker.hasVerifiedOverlayPermission(appCtx, forceLiveProbe = false)
                            CallOverlayController.setRuntimeOptIn(overlayOptIn)
                        }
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
                            val repo = DialerRepository.getInstance(appCtx)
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
