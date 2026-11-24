package com.example.sip

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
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
 * alive in the background and presenting incoming/ongoing SIP calls identically to SIM calls:
 *
 * - Screen OFF / Locked: Full-screen incoming UI + high-priority CallStyle notification.
 * - Screen ON & Overlay ENABLED: Fixed black floating call popup at the top (no drag, swipe up to
 *   hide) + quiet CallStyle notification in the shade (NO duplicate heads-up banner).
 * - Screen ON & Overlay DISABLED: High-priority CallStyle notification banner sliding down from
 *   the status bar; minimized active calls remain accessible via the persistent ongoing call notification.
 */
class SipForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var sipManager: SipManager
    private lateinit var notificationManager: NotificationManager
    private lateinit var overlayController: CallOverlayController
    private var callWakeLock: PowerManager.WakeLock? = null
    private var popupRingtone: Ringtone? = null
    private var lastCallPhase: CallPhase = CallPhase.IDLE
    private var lastServiceKey: String? = null
    private var lastCallKey: String? = null

    override fun onCreate() {
        super.onCreate()
        sipManager = SipManager.getInstance(applicationContext)
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        CallNotificationBuilder.ensureChannels(this, notificationManager)

        CallOverlayController.setRuntimeOptIn(
            SecureSessionStore(applicationContext).isFloatingOverlayEnabled()
        )
        overlayController = CallOverlayController(
            context = this,
            onAnswer = {
                sipManager.answerCall()
            },
            onDeclineOrHangup = {
                sipManager.hangup()
            },
            onToggleSpeaker = {
                sipManager.toggleSpeaker()
            },
            onExpandFullScreen = {
                CallOverlayController.resetPopupDismissed()
                sipManager.setMinimized(false)
                overlayController.dismiss()
                launchMainActivity(openCallUi = true)
            },
            onSwipeUpDismiss = {
                // Popup hidden; call remains active in the system notification shade
            }
        )
        promoteToForeground(
            notificationId = SERVICE_NOTIFICATION_ID,
            notification = buildServiceNotification(sipManager.accountStatus.value)
        )
        observeSipState()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_ANSWER -> {
                sipManager.answerCall()
            }

            ACTION_DECLINE, ACTION_HANGUP -> {
                sipManager.hangup()
            }

            ACTION_STOP -> {
                stopPopupRingtone()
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
        stopPopupRingtone()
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
                CallOverlayController.runtimeOptIn,
                CallOverlayController.popupDismissed
            ) { account, call, overlayOptIn, popupDismissed ->
                SipPresentationSnapshot(account, call, overlayOptIn, popupDismissed)
            }.collect { snap ->
                updateOverlayAndNotifications(
                    account = snap.account,
                    call = snap.call,
                    overlayOptIn = snap.overlayOptIn,
                    popupDismissed = snap.popupDismissed
                )
            }
        }
    }

    private fun updateOverlayAndNotifications(
        account: SipAccountStatus,
        call: CallUiState,
        overlayOptIn: Boolean,
        popupDismissed: Boolean
    ) {
        val lockedOrOff = CallNotificationBuilder.isDeviceLockedOrScreenOff(this)

        // 1. Fixed top black floating call popup ONLY when user opted in, not swiped up, and call is active & minimized
        val showOverlay = overlayOptIn && !popupDismissed && call.isActive && call.isMinimized && !lockedOrOff
        val overlayActive = if (showOverlay) {
            overlayController.showOrUpdate(call, userOptedIn = true)
        } else {
            overlayController.dismiss()
            false
        }

        // 2. Sync foreground & system CallStyle notifications
        val serviceKey = "${account.state}|${account.username}|${account.registeredCount}/${account.configuredCount}"

        when (call.phase) {
            CallPhase.INCOMING_RINGING -> {
                val useFullScreen = lockedOrOff && !call.isMinimized
                // When the floating popup is visible on an unlocked screen, post to the quiet shade
                // channel (no duplicate heads-up banner) and play audible ringtone directly.
                val useBannerChannel = !overlayActive || lockedOrOff
                if (!useBannerChannel) {
                    startPopupRingtone()
                } else {
                    stopPopupRingtone()
                }

                val callKey = "INCOMING|${call.remoteNumber}|${call.title}|${call.accountSlot}|$useBannerChannel|$useFullScreen"
                if (callKey != lastCallKey) {
                    lastCallKey = callKey
                    lastServiceKey = null
                    acquireWakeLock(timeoutMs = 90_000L)
                    promoteToForeground(
                        notificationId = CALL_NOTIFICATION_ID,
                        notification = CallNotificationBuilder.buildIncomingCallNotification(
                            context = this,
                            call = call,
                            useBannerChannel = useBannerChannel,
                            useFullScreenIntent = useFullScreen,
                            openCallRequestCode = REQ_OPEN_INCOMING_CALL,
                            answerIntent = createServiceActionPendingIntent(REQ_ACTION_ANSWER, ACTION_ANSWER),
                            declineIntent = createServiceActionPendingIntent(REQ_ACTION_DECLINE, ACTION_DECLINE)
                        )
                    )
                    runCatching { notificationManager.cancel(SERVICE_NOTIFICATION_ID) }
                }
            }

            CallPhase.OUTGOING_CALLING, CallPhase.CONNECTED, CallPhase.ON_HOLD -> {
                stopPopupRingtone()
                val callKey = "${call.phase}|${call.remoteNumber}|${call.title}|${call.isMuted}|${call.isRecording}"
                if (callKey != lastCallKey) {
                    lastCallKey = callKey
                    lastServiceKey = null
                    acquireWakeLock(timeoutMs = 3_600_000L)
                    promoteToForeground(
                        notificationId = CALL_NOTIFICATION_ID,
                        notification = CallNotificationBuilder.buildOngoingCallNotification(
                            context = this,
                            call = call,
                            openCallRequestCode = REQ_OPEN_ACTIVE_CALL,
                            hangupIntent = createServiceActionPendingIntent(REQ_ACTION_HANGUP, ACTION_HANGUP)
                        )
                    )
                    runCatching { notificationManager.cancel(SERVICE_NOTIFICATION_ID) }
                }
            }

            CallPhase.IDLE -> {
                stopPopupRingtone()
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

    private fun startPopupRingtone() {
        if (popupRingtone?.isPlaying == true) return
        runCatching {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE) ?: return
            val ringtone = RingtoneManager.getRingtone(applicationContext, uri) ?: return
            ringtone.audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                ringtone.isLooping = true
            }
            ringtone.play()
            popupRingtone = ringtone
        }
    }

    private fun stopPopupRingtone() {
        runCatching { popupRingtone?.stop() }
        popupRingtone = null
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
        val openAppIntent = CallNotificationBuilder.createOpenActivityPendingIntent(
            context = this,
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

        return NotificationCompat.Builder(this, CallNotificationBuilder.CHANNEL_SERVICE_ID)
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

    private fun clearIncomingOrActiveCallNotification() {
        runCatching { notificationManager.cancel(CALL_NOTIFICATION_ID) }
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

    private data class SipPresentationSnapshot(
        val account: SipAccountStatus,
        val call: CallUiState,
        val overlayOptIn: Boolean,
        val popupDismissed: Boolean
    )

    companion object {
        private const val TAG = "SipForegroundService"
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
