package com.clros.telecom

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Internal non-exported BroadcastReceiver handling Answer / Decline / Hang Up actions tapped
 * directly from Android system CallStyle notifications for SIM cellular calls.
 */
class SimCallActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        when (intent?.action) {
            ACTION_SIM_ANSWER -> SimCallBridge.answer()
            ACTION_SIM_DECLINE, ACTION_SIM_HANGUP -> SimCallBridge.hangup()
            ACTION_DISMISS_SIM_MISSED ->
                MissedCallNotifier.clearSimMissedNotification(context, cancelTelecomCounter = true)
            ACTION_DISMISS_SIP_MISSED ->
                MissedCallNotifier.clearSipMissedNotification(context)
            ACTION_DISMISS_OFFLINE_MISSED ->
                MissedCallNotifier.clearOfflineMissedNotification(context)
        }
    }

    companion object {
        const val ACTION_SIM_ANSWER = "com.clros.telecom.ACTION_SIM_ANSWER"
        const val ACTION_SIM_DECLINE = "com.clros.telecom.ACTION_SIM_DECLINE"
        const val ACTION_SIM_HANGUP = "com.clros.telecom.ACTION_SIM_HANGUP"
        const val ACTION_DISMISS_SIM_MISSED = "com.clros.telecom.ACTION_DISMISS_SIM_MISSED"
        const val ACTION_DISMISS_SIP_MISSED = "com.clros.telecom.ACTION_DISMISS_SIP_MISSED"
        const val ACTION_DISMISS_OFFLINE_MISSED = "com.clros.telecom.ACTION_DISMISS_OFFLINE_MISSED"
    }
}
