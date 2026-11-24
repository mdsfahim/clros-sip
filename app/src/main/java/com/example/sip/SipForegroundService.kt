package com.example.sip

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Foreground service (`foregroundServiceType="phoneCall"`) that keeps Bangla Call SIP registration
 * and active VoIP audio calls alive cleanly on Android 10 (API 29) and later.
 */
class SipForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var sipManager: SipManager

    override fun onCreate() {
        super.onCreate()
        sipManager = SipManager.getInstance(applicationContext)
        createNotificationChannel()
        promoteToForeground(
            buildNotification(
                sipManager.accountStatus.value,
                sipManager.callState.value
            )
        )
        observeSipState()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_HANGUP -> sipManager.hangup()
            ACTION_STOP -> {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun observeSipState() {
        serviceScope.launch {
            combine(sipManager.accountStatus, sipManager.callState) { account, call ->
                account to call
            }.collect { (account, call) ->
                val notification = buildNotification(account, call)
                val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                runCatching { manager.notify(NOTIFICATION_ID, notification) }
            }
        }
    }

    private fun promoteToForeground(notification: Notification) {
        val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL
        } else {
            0
        }
        try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, serviceType)
        } catch (se: SecurityException) {
            Log.w(TAG, "Foreground phoneCall permission not yet active; stopping service safely", se)
            stopSelf()
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to enter foreground state", t)
        }
    }

    private fun buildNotification(
        account: SipAccountStatus,
        call: CallUiState
    ): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (call.isActive) {
            when (call.phase) {
                CallPhase.INCOMING_RINGING -> "Incoming call • ${call.title}"
                CallPhase.OUTGOING_CALLING -> "Calling ${call.title}…"
                CallPhase.ON_HOLD -> "On Hold • ${call.title}"
                CallPhase.CONNECTED -> "On Call • ${call.title} (${call.formattedDuration()})"
                CallPhase.IDLE -> getString(R.string.provider_name)
            }
        } else {
            val badge = when (account.state) {
                SipConnectionState.REGISTERED -> getString(R.string.status_registered)
                SipConnectionState.CONNECTING -> getString(R.string.status_connecting)
                SipConnectionState.ERROR, SipConnectionState.OFFLINE -> getString(R.string.status_offline)
            }
            "${getString(R.string.provider_name)} • $badge"
        }

        val text = if (call.isActive) {
            "${account.providerName} (${account.domain})"
        } else {
            val userLabel = account.username.ifBlank { "Not signed in" }
            "$userLabel • ${account.domain} (${account.transport.label})"
        }

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setSilent(!call.isActive)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(
                if (call.isActive) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_LOW
            )
            .setContentIntent(openAppIntent)

        if (call.isActive) {
            val hangupIntent = PendingIntent.getService(
                this,
                1,
                Intent(this, SipForegroundService::class.java).apply { action = ACTION_HANGUP },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, getString(R.string.action_end_call), hangupIntent)
        }

        return builder.build()
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel_sip_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.notification_channel_sip_desc)
            setShowBadge(false)
        }
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(channel)
    }

    companion object {
        private const val TAG = "SipForegroundService"
        private const val CHANNEL_ID = "bangla_call_sip_channel"
        private const val NOTIFICATION_ID = 4901
        private const val ACTION_HANGUP = "com.example.sip.ACTION_HANGUP"
        private const val ACTION_STOP = "com.example.sip.ACTION_STOP"

        fun start(context: Context) {
            val intent = Intent(context, SipForegroundService::class.java)
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }.onFailure {
                Log.w(TAG, "Unable to start SipForegroundService", it)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, SipForegroundService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.stopService(intent) }
        }
    }
}
