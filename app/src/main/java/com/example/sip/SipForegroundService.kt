package com.example.sip

import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.SecureSessionStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Persistent `phoneCall` Foreground Service keeping CLros Sip multi-account UDP SIP registration
 * alive in the background. When an incoming or minimized active call occurs, renders the ColorOS
 * floating call pill drawn over other apps via [CallOverlayController] (with automatic heads-up
 * notification fallback when overlay permission is not granted) so the user can answer and keep
 * using other apps without interruption, tapping the pill only when they want the full call screen.
 */
class SipForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var sipManager: SipManager
    private lateinit var notificationManager: NotificationManager
    private lateinit var overlayController: CallOverlayController
    private var callWakeLock: PowerManager.WakeLock? = null
    private var lastCallPhase: CallPhase = CallPhase.IDLE
    private var lastServiceKey: String? = null
    private var lastCallKey: String? = null

    override fun onCreate() {
        super.onCreate()
        sipManager = SipManager.getInstance(applicationContext)
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        CallOverlayController.setRuntimeOptIn(
            SecureSessionStore(applicationContext).isFloatingOverlayEnabled()
        )
        overlayController = CallOverlayController(
            context = this,
            onAnswer = {
                // Keep minimized so the answered call stays on the floating overlay pill
                sipManager.answerCall()
            },
            onDeclineOrHangup = {
                sipManager.hangup()
            },
            onToggleSpeaker = {
                sipManager.toggleSpeaker()
            },
            onExpandFullScreen = {
                sipManager.setMinimized(false)
                overlayController.dismiss()
                launchMainActivity(openCallUi = true)
            }
        )
        createNotificationChannels()
        promoteToForeground(
            notificationId = SERVICE_NOTIFICATION_ID,
            notification = buildServiceNotification(sipManager.accountStatus.value)
        )
        observeSipState()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_ANSWER -> {
                // Stay in the notification / floating overlay pill without hijacking the user's app
                sipManager.answerCall()
            }

            ACTION_DECLINE, ACTION_HANGUP -> {
                sipManager.hangup()
            }

            ACTION_STOP -> {
                overlayController.dismiss()
                clearIncomingOrActiveCallNotification()
                releaseWakeLock()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }

            else -> {
                restoreSessionIfNeeded()
            }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        overlayController.dismiss()
        clearIncomingOrActiveCallNotification()
        releaseWakeLock()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun restoreSessionIfNeeded() {
        val currentStatus = sipManager.accountStatus.value
        if (currentStatus.configuredCount == 0 && currentStatus.state == SipConnectionState.OFFLINE) {
            val saved = SecureSessionStore(applicationContext).getSavedSession()
            if (saved != null && saved.accounts.isNotEmpty()) {
                sipManager.syncAccounts(saved.accounts, goOnline = true)
            }
        }
    }

    private fun observeSipState() {
        serviceScope.launch {
            combine(
                sipManager.accountStatus,
                sipManager.callState,
                CallOverlayController.runtimeOptIn
            ) { account, call, overlayOptIn ->
                Triple(account, call, overlayOptIn)
            }.collect { (account, call, overlayOptIn) ->
                updateOverlayAndNotifications(account, call, overlayOptIn)
            }
        }
    }

    private fun updateOverlayAndNotifications(
        account: SipAccountStatus,
        call: CallUiState,
        overlayOptIn: Boolean
    ) {
        // 1. Draw-over-other-apps floating pill ONLY when user opted in and call is active & minimized
        val overlayActive = if (overlayOptIn && call.isActive && call.isMinimized) {
            overlayController.showOrUpdate(call, userOptedIn = true)
        } else {
            overlayController.dismiss()
            false
        }

        // 2. Sync foreground & call notifications
        val serviceKey = "${account.state}|${account.username}|${account.registeredCount}/${account.configuredCount}"

        when (call.phase) {
            CallPhase.INCOMING_RINGING -> {
                val lockedOrOff = isDeviceLockedOrScreenOff()
                val useFullScreen = lockedOrOff && !call.isMinimized
                val callKey = "INCOMING|${call.remoteNumber}|${call.title}|${call.accountSlot}|$overlayActive|$useFullScreen"
                if (callKey != lastCallKey) {
                    lastCallKey = callKey
                    lastServiceKey = null
                    acquireWakeLock(timeoutMs = 90_000L)
                    promoteToForeground(
                        notificationId = CALL_NOTIFICATION_ID,
                        notification = buildIncomingCallNotification(call, useFullScreenIntent = useFullScreen)
                    )
                    runCatching { notificationManager.cancel(SERVICE_NOTIFICATION_ID) }
                }
            }

            CallPhase.OUTGOING_CALLING, CallPhase.CONNECTED, CallPhase.ON_HOLD -> {
                val callKey = "${call.phase}|${call.remoteNumber}|${call.title}|${call.isMuted}|${call.isRecording}"
                if (callKey != lastCallKey) {
                    lastCallKey = callKey
                    lastServiceKey = null
                    acquireWakeLock(timeoutMs = 3_600_000L)
                    promoteToForeground(
                        notificationId = CALL_NOTIFICATION_ID,
                        notification = buildOngoingCallNotification(call)
                    )
                    runCatching { notificationManager.cancel(SERVICE_NOTIFICATION_ID) }
                }
            }

            CallPhase.IDLE -> {
                if (lastCallPhase != CallPhase.IDLE) {
                    lastCallKey = null
                    lastServiceKey = serviceKey
                    releaseWakeLock()
                    promoteToForeground(
                        notificationId = SERVICE_NOTIFICATION_ID,
                        notification = buildServiceNotification(account)
                    )
                    clearIncomingOrActiveCallNotification()
                } else if (serviceKey != lastServiceKey) {
                    lastServiceKey = serviceKey
                    runCatching {
                        notificationManager.notify(
                            SERVICE_NOTIFICATION_ID,
                            buildServiceNotification(account)
                        )
                    }
                }
            }
        }
        lastCallPhase = call.phase
    }

    private fun promoteToForeground(notificationId: Int, notification: Notification) {
        val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL
        } else {
            0
        }
        try {
            ServiceCompat.startForeground(this, notificationId, notification, serviceType)
        } catch (se: SecurityException) {
            Log.w(TAG, "Foreground phoneCall permission not yet active; stopping safely", se)
            stopSelf()
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to enter foreground state", t)
        }
    }

    private fun buildServiceNotification(account: SipAccountStatus): Notification {
        val openAppIntent = createOpenActivityPendingIntent(
            requestCode = REQ_OPEN_APP,
            openCallUi = false
        )

        val badge = when (account.state) {
            SipConnectionState.REGISTERED -> getString(R.string.status_registered)
            SipConnectionState.CONNECTING -> getString(R.string.status_connecting)
            SipConnectionState.ERROR, SipConnectionState.OFFLINE -> getString(R.string.status_offline)
        }
        val subtitle = if (account.configuredCount > 1) {
            "${account.registeredCount}/${account.configuredCount} accounts • ${account.domain} (UDP 5060)"
        } else {
            val userLabel = account.username.ifBlank { "Not signed in" }
            "$userLabel • ${account.domain} (UDP 5060)"
        }

        return NotificationCompat.Builder(this, CHANNEL_SERVICE_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("${getString(R.string.provider_name)} • $badge")
            .setContentText(subtitle)
            .setOngoing(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentIntent(openAppIntent)
            .build()
    }

    /**
     * High-priority incoming call notification with inline Answer / Decline actions.
     * Attaches `setFullScreenIntent` ONLY when the device is locked or screen-off so unlocked
     * incoming calls stay on the floating overlay pill without interrupting other apps.
     */
    private fun buildIncomingCallNotification(
        call: CallUiState,
        useFullScreenIntent: Boolean
    ): Notification {
        val openCallIntent = createOpenActivityPendingIntent(
            requestCode = REQ_OPEN_INCOMING_CALL,
            openCallUi = true
        )
        val answerIntent = createServiceActionPendingIntent(REQ_ACTION_ANSWER, ACTION_ANSWER)
        val declineIntent = createServiceActionPendingIntent(REQ_ACTION_DECLINE, ACTION_DECLINE)

        val callerPerson = Person.Builder()
            .setName(call.title)
            .setImportant(true)
            .build()

        val lineInfo = call.accountLabel.ifBlank { "UDP 5060" }
        val builder = NotificationCompat.Builder(this, CHANNEL_INCOMING_CALL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(call.title)
            .setContentText("Incoming Line ${call.accountSlot} • $lineInfo")
            .setOngoing(true)
            .setAutoCancel(false)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_MAX)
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
        notification.flags = notification.flags or Notification.FLAG_INSISTENT
        return notification
    }

    private fun isDeviceLockedOrScreenOff(): Boolean {
        val keyguard = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        val power = getSystemService(Context.POWER_SERVICE) as? PowerManager
        return keyguard?.isKeyguardLocked == true || power?.isInteractive == false
    }

    private fun buildOngoingCallNotification(call: CallUiState): Notification {
        val openCallIntent = createOpenActivityPendingIntent(
            requestCode = REQ_OPEN_ACTIVE_CALL,
            openCallUi = true
        )
        val hangupIntent = createServiceActionPendingIntent(REQ_ACTION_HANGUP, ACTION_HANGUP)

        val callerPerson = Person.Builder()
            .setName(call.title)
            .setImportant(true)
            .build()

        val recTag = if (call.isRecording) " • REC" else ""
        val subtitle = when (call.phase) {
            CallPhase.OUTGOING_CALLING -> "Calling via Line ${call.accountSlot}…"
            CallPhase.ON_HOLD -> "On Hold • Line ${call.accountSlot}$recTag"
            CallPhase.CONNECTED -> if (call.isMuted) {
                "Muted • Line ${call.accountSlot}$recTag • Tap to open"
            } else {
                "Connected • Line ${call.accountSlot}$recTag • Tap to open"
            }
            else -> getString(R.string.provider_name)
        }

        val builder = NotificationCompat.Builder(this, CHANNEL_ONGOING_CALL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(call.title)
            .setContentText(subtitle)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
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

    private fun clearIncomingOrActiveCallNotification() {
        runCatching { notificationManager.cancel(CALL_NOTIFICATION_ID) }
    }

    private fun createOpenActivityPendingIntent(
        requestCode: Int,
        openCallUi: Boolean
    ): PendingIntent {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_CALL_UI, openCallUi)
        }
        return PendingIntent.getActivity(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun createServiceActionPendingIntent(
        requestCode: Int,
        action: String
    ): PendingIntent {
        val intent = Intent(this, SipForegroundService::class.java).apply {
            this.action = action
        }
        return PendingIntent.getService(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun launchMainActivity(openCallUi: Boolean) {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_CALL_UI, openCallUi)
        }
        runCatching { startActivity(intent) }
    }

    private fun createNotificationChannels() {
        val serviceChannel = NotificationChannel(
            CHANNEL_SERVICE_ID,
            getString(R.string.notification_channel_sip_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.notification_channel_sip_desc)
            setShowBadge(false)
            setSound(null, null)
        }

        val ringtoneUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        val ringtoneAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val incomingCallChannel = NotificationChannel(
            CHANNEL_INCOMING_CALL_ID,
            getString(R.string.notification_channel_incoming_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = getString(R.string.notification_channel_incoming_desc)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            enableVibration(true)
            vibrationPattern = longArrayOf(0L, 600L, 400L, 600L)
            setSound(ringtoneUri, ringtoneAttributes)
        }

        val ongoingCallChannel = NotificationChannel(
            CHANNEL_ONGOING_CALL_ID,
            getString(R.string.notification_channel_ongoing_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = getString(R.string.notification_channel_ongoing_desc)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
        }

        notificationManager.createNotificationChannel(serviceChannel)
        notificationManager.createNotificationChannel(incomingCallChannel)
        notificationManager.createNotificationChannel(ongoingCallChannel)
    }

    private fun acquireWakeLock(timeoutMs: Long) {
        runCatching {
            val lock = callWakeLock ?: (getSystemService(Context.POWER_SERVICE) as PowerManager)
                .newWakeLock(
                    PowerManager.PARTIAL_WAKE_LOCK,
                    "CLrosSip:IncomingCallWakeLock"
                ).apply {
                    setReferenceCounted(false)
                    callWakeLock = this
                }
            lock.acquire(timeoutMs)
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            callWakeLock?.let { lock ->
                if (lock.isHeld) lock.release()
            }
            callWakeLock = null
        }
    }

    companion object {
        private const val TAG = "SipForegroundService"
        private const val CHANNEL_SERVICE_ID = "clros_sip_service"
        private const val CHANNEL_INCOMING_CALL_ID = "clros_sip_incoming_call"
        private const val CHANNEL_ONGOING_CALL_ID = "clros_sip_ongoing_call"
        private const val SERVICE_NOTIFICATION_ID = 4901
        private const val CALL_NOTIFICATION_ID = 4902

        private const val REQ_OPEN_APP = 100
        private const val REQ_OPEN_INCOMING_CALL = 101
        private const val REQ_OPEN_ACTIVE_CALL = 102
        private const val REQ_ACTION_ANSWER = 201
        private const val REQ_ACTION_DECLINE = 202
        private const val REQ_ACTION_HANGUP = 203

        const val EXTRA_OPEN_CALL_UI = "com.example.sip.EXTRA_OPEN_CALL_UI"
        private const val ACTION_ANSWER = "com.example.sip.ACTION_ANSWER"
        private const val ACTION_DECLINE = "com.example.sip.ACTION_DECLINE"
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
