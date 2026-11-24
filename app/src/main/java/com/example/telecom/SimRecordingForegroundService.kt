package com.example.telecom

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.CallActivity
import com.example.R

/**
 * Dedicated non-exported foreground service (`foregroundServiceType="microphone"`) started ONLY
 * while actively recording a cellular SIM call and stopped immediately when recording ends.
 *
 * Prevents Android 11–16 / ColorOS / HyperOS / One UI from silently muting audio capture inside
 * an [android.telecom.InCallService].
 */
class SimRecordingForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        val hasMic = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMic) {
            stopSelf()
            return START_NOT_STICKY
        }

        val callerTitle = intent?.getStringExtra(EXTRA_CALLER_TITLE)
            ?.takeIf { it.isNotBlank() }
            ?: "SIM Call"

        ensureChannel()
        val notification = buildRecordingNotification(callerTitle)

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                ServiceCompat.startForeground(
                    this,
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        }.onFailure {
            stopSelf()
        }

        return START_NOT_STICKY
    }

    override fun onDestroy() {
        runCatching {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        }
        super.onDestroy()
    }

    private fun ensureChannel() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_recording_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_recording_desc)
                setShowBadge(false)
                setSound(null, null)
                enableVibration(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildRecordingNotification(callerTitle: String): Notification {
        val openCallIntent = PendingIntent.getActivity(
            this,
            REQ_OPEN_CALL,
            CallActivity.createIntent(this),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Recording SIM call")
            .setContentText("Capturing call audio with $callerTitle")
            .setOngoing(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openCallIntent)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "clros_sim_recording_v1"
        private const val NOTIFICATION_ID = 4915
        private const val REQ_OPEN_CALL = 321
        private const val ACTION_START = "com.example.telecom.ACTION_START_SIM_RECORDING"
        private const val ACTION_STOP = "com.example.telecom.ACTION_STOP_SIM_RECORDING"
        private const val EXTRA_CALLER_TITLE = "extra_caller_title"

        fun start(context: Context, callerTitle: String) {
            val intent = Intent(context, SimRecordingForegroundService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_CALLER_TITLE, callerTitle)
            }
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, SimRecordingForegroundService::class.java))
            }
        }
    }
}
