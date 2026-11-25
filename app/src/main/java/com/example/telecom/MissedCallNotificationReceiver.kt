package com.example.telecom

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telecom.TelecomManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Receives Android Telecom's [TelecomManager.ACTION_SHOW_MISSED_CALLS_NOTIFICATION] broadcast when
 * CLros Sip holds the Default Phone App role (`ROLE_DIALER`).
 *
 * Declaring this receiver in the manifest prevents Android Telecom from falling back to the
 * stock system Phone app's missed call notification and lets CLros Sip post its own notification
 * that opens CLros Sip's Recent Calls -> Missed filter.
 */
class MissedCallNotificationReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != TelecomManager.ACTION_SHOW_MISSED_CALLS_NOTIFICATION) return
        val appCtx = context.applicationContext
        if (!TelecomHelper.isDefaultDialer(appCtx)) return

        val count = intent.getIntExtra(TelecomManager.EXTRA_NOTIFICATION_COUNT, 0)
        val phoneNumber = intent.getStringExtra(TelecomManager.EXTRA_NOTIFICATION_PHONE_NUMBER)

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                MissedCallNotifier.showOrUpdateSimMissedCall(
                    context = appCtx,
                    count = count,
                    rawPhoneNumber = phoneNumber
                )
            } finally {
                pendingResult.finish()
            }
        }
    }
}
