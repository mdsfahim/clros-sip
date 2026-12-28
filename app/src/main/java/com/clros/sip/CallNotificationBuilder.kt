package com.clros.sip

import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import com.clros.CallActivity
import com.clros.MainActivity
import com.clros.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Process-wide visibility tracker for the full-screen call screen ([CallActivity]).
 *
 * - [markOpening] is called right before launching [CallActivity] (e.g. from the floating overlay
 *   or notification intent) so incoming notifications immediately downgrade to the quiet shade
 *   channel with zero banner flash.
 * - [hasOpenedForActiveCall] stays latched `true` until all active calls end, ensuring leaving
 *   or minimizing the full-screen incoming call screen keeps its notification quiet in the shade.
 */
object CallScreenVisibility {
    private val _isFullScreenVisible = MutableStateFlow(false)
    val isFullScreenVisible: StateFlow<Boolean> = _isFullScreenVisible.asStateFlow()

    private val _hasOpenedForActiveCall = MutableStateFlow(false)
    val hasOpenedForActiveCall: StateFlow<Boolean> = _hasOpenedForActiveCall.asStateFlow()

    fun markOpening() {
        _hasOpenedForActiveCall.value = true
    }

    fun onCallScreenStarted() {
        _isFullScreenVisible.value = true
        _hasOpenedForActiveCall.value = true
    }

    fun onCallScreenStopped() {
        _isFullScreenVisible.value = false
    }

    fun resetForIdle() {
        _hasOpenedForActiveCall.value = false
    }
}
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Process-wide visibility tracker for the full-screen call screen ([CallActivity]).
 *
 * - [markOpening] is called right before launching [CallActivity] (e.g. from the floating overlay
 *   or notification intent) so incoming notifications immediately downgrade to the quiet shade
 *   channel with zero banner flash.
 * - [hasOpenedForActiveCall] stays latched `true` until all active calls end, ensuring leaving
 *   or minimizing the full-screen incoming call screen keeps its notification quiet in the shade.
 */
object CallScreenVisibility {
    private val _isFullScreenVisible = MutableStateFlow(false)
    val isFullScreenVisible: StateFlow<Boolean> = _isFullScreenVisible.asStateFlow()

    private val _hasOpenedForActiveCall = MutableStateFlow(false)
    val hasOpenedForActiveCall: StateFlow<Boolean> = _hasOpenedForActiveCall.asStateFlow()

    fun markOpening() {
        _hasOpenedForActiveCall.value = true
    }

    fun onCallScreenStarted() {
        _isFullScreenVisible.value = true
        _hasOpenedForActiveCall.value = true
    }

    fun onCallScreenStopped() {
        _isFullScreenVisible.value = false
    }

    fun resetForIdle() {
        _hasOpenedForActiveCall.value = false
    }
}

/**
 * Pure delivery spec describing how an incoming call notification should be posted so both SIM
 * ([com.clros.telecom.CLrosInCallService]) and SIP ([SipForegroundService]) share identical
 * heads-up banner vs. quiet popup-mode shade rules.
 */
data class IncomingNotificationSpec(
    val channelId: String,
    val silent: Boolean,
    val attachFullScreenIntent: Boolean,
    val priority: Int
)

/**
 * Small status-bar icon and accent color pair for the persistent SIP service notification.
 */
data class SipServiceNotificationVisual(
    val smallIconRes: Int,
    val accentColor: Int
)

/**
 * Shared Android CallStyle notification builder and channel manager used identically by both
 * [com.clros.telecom.CLrosInCallService] (SIM calls) and [SipForegroundService] (SIP calls).
 *
 * Separates call channels so that:
 * - When Floating Call Overlay is OFF (or device is locked), [CHANNEL_INCOMING_BANNER_ID]
 *   (`IMPORTANCE_HIGH` with a silent alert audio URI) enables Android's native heads-up banner
 *   preview and status bar call icon by default without double-ringing.
 * - When Floating Call Overlay is ON on an unlocked screen, [CHANNEL_INCOMING_SHADE_ID]
 *   (`IMPORTANCE_DEFAULT`, silent) keeps the system call notification in the shade WITHOUT
 *   dropping a duplicate heads-up banner over the floating call popup.
 * - Running/minimized calls post on [CHANNEL_ONGOING_CALL_ID] (`IMPORTANCE_DEFAULT` with silent
 *   alert audio URI) so Android 12–16 and OEM skins (ColorOS/OxygenOS/OneUI) enable the status
 *   bar call icon & live timer chip by default with zero audible beep.
 * - Idle background SIP registration stays quiet on [CHANNEL_SERVICE_ID] (`IMPORTANCE_LOW`).
 */
object CallNotificationBuilder {

    const val CHANNEL_SERVICE_ID = "clros_sip_service"
    const val CHANNEL_INCOMING_BANNER_ID = "clros_call_incoming_banner_v3"
    const val CHANNEL_INCOMING_SHADE_ID = "clros_call_incoming_shade_v2"
    const val CHANNEL_ONGOING_CALL_ID = "clros_call_ongoing_v4"
    const val CHANNEL_MISSED_CALL_ID = "clros_call_missed_v2"

    private const val LEGACY_CHANNEL_INCOMING_BANNER_V2_ID = "clros_call_incoming_banner_v2"
    private const val LEGACY_CHANNEL_SIM_INCOMING_BANNER_ID = "clros_sim_incoming_banner"
    private const val LEGACY_CHANNEL_ONGOING_CALL_V3_ID = "clros_call_ongoing_v3"
    private const val LEGACY_CHANNEL_ONGOING_CALL_V2_ID = "clros_call_ongoing_v2"
    private const val LEGACY_CHANNEL_MISSED_CALL_ID = "clros_call_missed"
    private const val CALL_ACCENT_COLOR = 0xFF25C16F.toInt()
    private const val SIP_ONLINE_ACCENT_COLOR = 0xFF25C16F.toInt()
    private const val SIP_PARTIAL_ACCENT_COLOR = 0xFFE39A00.toInt()
    private const val SIP_OFFLINE_ACCENT_COLOR = 0xFF5F6B7A.toInt()

    /**
     * Picks the status-bar small icon and accent tint for the SIP background service notification:
     * - All configured accounts connected -> [R.drawable.ic_stat_sip_online]
     * - Some (e.g. 1 of 2) accounts connected -> [R.drawable.ic_stat_sip_partial]
     * - Offline / paused / no network -> [R.drawable.ic_stat_sip_offline]
     */
    fun resolveSipServiceNotificationVisual(account: SipAccountStatus): SipServiceNotificationVisual {
        if (!account.isNetworkAvailable || account.isManuallyOffline) {
            return SipServiceNotificationVisual(
                smallIconRes = R.drawable.ic_stat_sip_offline,
                accentColor = SIP_OFFLINE_ACCENT_COLOR
            )
        }
        val runtimeAccounts = account.accounts
        if (runtimeAccounts.isNotEmpty()) {
            val totalCount = runtimeAccounts.size
            val onlineCount = runtimeAccounts.count { !it.isPaused && it.state == SipConnectionState.REGISTERED }
            return when {
                onlineCount <= 0 -> SipServiceNotificationVisual(
                    smallIconRes = R.drawable.ic_stat_sip_offline,
                    accentColor = SIP_OFFLINE_ACCENT_COLOR
                )
                onlineCount < totalCount -> SipServiceNotificationVisual(
                    smallIconRes = R.drawable.ic_stat_sip_partial,
                    accentColor = SIP_PARTIAL_ACCENT_COLOR
                )
                else -> SipServiceNotificationVisual(
                    smallIconRes = R.drawable.ic_stat_sip_online,
                    accentColor = SIP_ONLINE_ACCENT_COLOR
                )
            }
        }
        return when {
            account.configuredCount > 0 && account.registeredCount in 1 until account.configuredCount ->
                SipServiceNotificationVisual(
                    smallIconRes = R.drawable.ic_stat_sip_partial,
                    accentColor = SIP_PARTIAL_ACCENT_COLOR
                )
            account.state == SipConnectionState.REGISTERED ||
                (account.configuredCount > 0 && account.registeredCount >= account.configuredCount) ->
                SipServiceNotificationVisual(
                    smallIconRes = R.drawable.ic_stat_sip_online,
                    accentColor = SIP_ONLINE_ACCENT_COLOR
                )
            else -> SipServiceNotificationVisual(
                smallIconRes = R.drawable.ic_stat_sip_offline,
                accentColor = SIP_OFFLINE_ACCENT_COLOR
            )
        }
    }

    /**
     * Pure decision helper for whether an incoming call notification should use the high-priority
     * heads-up banner channel ([CHANNEL_INCOMING_BANNER_ID]) or the silent shade channel
     * ([CHANNEL_INCOMING_SHADE_ID]).
     *
     * Whenever the full-screen call screen is open or has already been shown for the current call
     * ([fullScreenSuppressedForCall] == `true`), the heads-up banner stays suppressed for the rest
     * of that ringing call — even if the user minimizes back to another app with overlay OFF.
     */
    fun shouldUseIncomingBannerChannel(
        otherLineActive: Boolean,
        isDeviceLockedOrScreenOff: Boolean,
        overlayActive: Boolean,
        suppressedBannerAfterSwipe: Boolean,
        fullScreenSuppressedForCall: Boolean
    ): Boolean {
        if (otherLineActive) return false
        if (fullScreenSuppressedForCall) return false
        return isDeviceLockedOrScreenOff || (!overlayActive && !suppressedBannerAfterSwipe)
    }

    /**
     * Pure decision helper for whether an incoming call notification should use the high-priority
     * heads-up banner channel ([CHANNEL_INCOMING_BANNER_ID]) or the silent shade channel
     * ([CHANNEL_INCOMING_SHADE_ID]).
     *
     * Whenever the full-screen call screen is open or has already been shown for the current call
     * ([fullScreenSuppressedForCall] == `true`), the heads-up banner stays suppressed for the rest
     * of that ringing call — even if the user minimizes back to another app with overlay OFF.
     */
    fun shouldUseIncomingBannerChannel(
        otherLineActive: Boolean,
        isDeviceLockedOrScreenOff: Boolean,
        overlayActive: Boolean,
        suppressedBannerAfterSwipe: Boolean,
        fullScreenSuppressedForCall: Boolean
    ): Boolean {
        if (otherLineActive) return false
        if (fullScreenSuppressedForCall) return false
        return isDeviceLockedOrScreenOff || (!overlayActive && !suppressedBannerAfterSwipe)
    }

    /**
     * Resolves channel, silent behavior, priority, and full-screen intent attachment for incoming
     * call notifications.
     *
     * When [useBannerChannel] is `true`, we ALWAYS attach `fullScreenIntent` and keep `silent = false`:
     * per Android's `CallStyle` contract, Android launches full screen when the device is off/locked
     * and converts `fullScreenIntent` into a pinned high-priority heads-up banner preview with
     * Answer & Decline actions when the screen is unlocked.
     */
    fun resolveIncomingNotificationSpec(
        useBannerChannel: Boolean,
        useFullScreenIntent: Boolean
    ): IncomingNotificationSpec {
        return if (useBannerChannel) {
            IncomingNotificationSpec(
                channelId = CHANNEL_INCOMING_BANNER_ID,
                silent = false,
                attachFullScreenIntent = true,
                priority = NotificationCompat.PRIORITY_MAX
            )
        } else {
            IncomingNotificationSpec(
                channelId = CHANNEL_INCOMING_SHADE_ID,
                silent = true,
                attachFullScreenIntent = useFullScreenIntent,
                priority = NotificationCompat.PRIORITY_DEFAULT
            )
        }
    }

    private fun silentChannelSoundUri(context: Context): Uri {
        return Uri.parse(
            "${ContentResolver.SCHEME_ANDROID_RESOURCE}://${context.packageName}/${R.raw.silent_channel_alert}"
        )
    }

    fun ensureChannels(context: Context, notificationManager: NotificationManager) {
        val silentSoundUri = silentChannelSoundUri(context)
        val ringtoneAudioAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val callStatusAudioAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        // Keep idle SIP background service quiet so it does not clutter the status bar by default.
        val serviceChannel = NotificationChannel(
            CHANNEL_SERVICE_ID,
            context.getString(R.string.notification_channel_sip_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = context.getString(R.string.notification_channel_sip_desc)
            setShowBadge(false)
            setSound(null, null)
        }

        // Unified SIM + SIP incoming call banner channel: IMPORTANCE_HIGH with a silent WAV URI so
        // Android 12–16 & ColorOS/OxygenOS enable Banner preview + Status bar icon by default
        // without double-ringing alongside Telecom or CLros Phone's ringtone.
        val incomingBannerChannel = NotificationChannel(
            CHANNEL_INCOMING_BANNER_ID,
            context.getString(R.string.notification_channel_incoming_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.notification_channel_incoming_desc)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setShowBadge(false)
            enableVibration(false)
            setSound(silentSoundUri, ringtoneAudioAttrs)
        }

        // Non-banner shade channel for when the floating call popup is active on an unlocked screen.
        val incomingShadeChannel = NotificationChannel(
            CHANNEL_INCOMING_SHADE_ID,
            context.getString(R.string.notification_channel_incoming_shade_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = context.getString(R.string.notification_channel_incoming_shade_desc)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
        }

        // Active calls channel: IMPORTANCE_DEFAULT with a silent WAV URI so Android 12–16 and
        // ColorOS/OxygenOS enable the status bar call icon & live timer chip by default with zero
        // audible chime when a call connects or updates.
        val ongoingCallChannel = NotificationChannel(
            CHANNEL_ONGOING_CALL_ID,
            context.getString(R.string.notification_channel_ongoing_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = context.getString(R.string.notification_channel_ongoing_desc)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setShowBadge(false)
            enableVibration(false)
            setSound(silentSoundUri, callStatusAudioAttrs)
        }

        val missedCallChannel = NotificationChannel(
            CHANNEL_MISSED_CALL_ID,
            context.getString(R.string.notification_channel_missed_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.notification_channel_missed_desc)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setShowBadge(true)
            enableLights(true)
        }

        notificationManager.createNotificationChannel(serviceChannel)
        notificationManager.createNotificationChannel(incomingBannerChannel)
        notificationManager.createNotificationChannel(incomingShadeChannel)
        notificationManager.createNotificationChannel(ongoingCallChannel)
        notificationManager.createNotificationChannel(missedCallChannel)

        // Remove superseded & duplicate legacy channels so Settings shows clean, fresh defaults.
        runCatching { notificationManager.deleteNotificationChannel(LEGACY_CHANNEL_INCOMING_BANNER_V2_ID) }
        runCatching { notificationManager.deleteNotificationChannel(LEGACY_CHANNEL_SIM_INCOMING_BANNER_ID) }
        runCatching { notificationManager.deleteNotificationChannel(LEGACY_CHANNEL_ONGOING_CALL_V3_ID) }
        runCatching { notificationManager.deleteNotificationChannel(LEGACY_CHANNEL_ONGOING_CALL_V2_ID) }
        runCatching { notificationManager.deleteNotificationChannel(LEGACY_CHANNEL_MISSED_CALL_ID) }
    }

    /**
     * Returns `true` when app notifications are allowed and both the incoming heads-up banner
     * channel (`IMPORTANCE_HIGH`) and active call status-bar channel (`IMPORTANCE_DEFAULT`+)
     * remain enabled by the user.
     */
    fun isCallNotificationsHealthy(context: Context): Boolean {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return false
        ensureChannels(context, nm)
        if (!nm.areNotificationsEnabled()) return false
        val incomingImportance = nm.getNotificationChannel(CHANNEL_INCOMING_BANNER_ID)?.importance
            ?: NotificationManager.IMPORTANCE_NONE
        val ongoingImportance = nm.getNotificationChannel(CHANNEL_ONGOING_CALL_ID)?.importance
            ?: NotificationManager.IMPORTANCE_NONE
        return incomingImportance >= NotificationManager.IMPORTANCE_HIGH &&
            ongoingImportance >= NotificationManager.IMPORTANCE_DEFAULT
    }

    /**
     * Opens Android's App Notification Settings for CLros Phone so users can inspect or customize
     * Incoming calls banner previews and Active calls status bar icons in one tap.
     */
    fun createAppNotificationSettingsIntent(context: Context): Intent {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return if (intent.resolveActivity(context.packageManager) != null) {
            intent
        } else {
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", context.packageName, null)
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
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
        val spec = resolveIncomingNotificationSpec(
            useBannerChannel = useBannerChannel,
            useFullScreenIntent = useFullScreenIntent
        )
        val openCallIntent = createOpenCallActivityPendingIntent(
            context = context,
            requestCode = openCallRequestCode
        )
        val callerPerson = Person.Builder()
            .setName(call.title)
            .setImportant(true)
            .build()

        val baseSubtitle = if (call.isSimCall) {
            val simTag = call.accountLabel.ifBlank { "SIM" }
            "Incoming cellular call • $simTag"
        } else {
            val lineInfo = call.accountLabel.ifBlank { "UDP 5060" }
            "Incoming Line ${call.accountSlot} • $lineInfo"
        }
        val subtitle = formatCallerSubtitle(baseSubtitle, call.secondaryCallerIdName)

        val builder = NotificationCompat.Builder(context, spec.channelId)
            .setSmallIcon(R.drawable.ic_stat_call_incoming)
            .setColor(CALL_ACCENT_COLOR)
            .setContentTitle(call.title)
            .setContentText(subtitle)
            .setOngoing(true)
            .setAutoCancel(false)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(spec.priority)
            .setOnlyAlertOnce(true)
            .setSilent(spec.silent)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openCallIntent)
            .addPerson(callerPerson)
            .setStyle(
                NotificationCompat.CallStyle.forIncomingCall(
                    callerPerson,
                    declineIntent,
                    answerIntent
                )
            )

        if (spec.attachFullScreenIntent) {
            builder.setFullScreenIntent(openCallIntent, true)
        }

        return builder.build()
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
        val baseSubtitle = when (call.phase) {
            CallPhase.OUTGOING_CALLING -> if (call.statusDetail.startsWith("Ringing", ignoreCase = true)) {
                "Ringing via $lineLabel…"
            } else {
                "Calling via $lineLabel…"
            }
            CallPhase.ON_HOLD -> "On Hold • $lineLabel$recTag"
            CallPhase.CONNECTED -> if (call.isMuted) {
                "Muted • $lineLabel$recTag • Tap to return"
            } else {
                "Ongoing • $lineLabel$recTag • Tap to return"
            }
            else -> context.getString(R.string.provider_name)
        }
        val subtitle = formatCallerSubtitle(baseSubtitle, call.secondaryCallerIdName)

        val builder = NotificationCompat.Builder(context, CHANNEL_ONGOING_CALL_ID)
            .setSmallIcon(R.drawable.ic_stat_call_active)
            .setContentTitle(call.title)
            .setContentText(subtitle)
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setColorized(true)
            .setColor(CALL_ACCENT_COLOR)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openCallIntent)
            .addPerson(callerPerson)
            .setStyle(
                NotificationCompat.CallStyle.forOngoingCall(
                    callerPerson,
                    hangupIntent
                )
            )

        if (call.phase == CallPhase.CONNECTED) {
            builder
                .setShowWhen(true)
                .setUsesChronometer(true)
                .setWhen(System.currentTimeMillis() - (call.durationSeconds * 1000L))
        }

        return builder.build()
    }

    /**
     * Standard non-CallStyle incoming notification used as a defense-in-depth fallback if OEM
     * restrictions block foreground-service promotion for `CallStyle`.
     */
    fun buildFallbackIncomingCallNotification(
        context: Context,
        call: CallUiState,
        useBannerChannel: Boolean,
        openCallRequestCode: Int,
        answerIntent: PendingIntent,
        declineIntent: PendingIntent
    ): Notification {
        val spec = resolveIncomingNotificationSpec(
            useBannerChannel = useBannerChannel,
            useFullScreenIntent = false
        )
        val openCallIntent = createOpenCallActivityPendingIntent(
            context = context,
            requestCode = openCallRequestCode
        )
        val baseSubtitle = if (call.isSimCall) {
            "Incoming cellular call • ${call.accountLabel.ifBlank { "SIM" }}"
        } else {
            "Incoming Line ${call.accountSlot} • ${call.accountLabel.ifBlank { "UDP 5060" }}"
        }
        val subtitle = formatCallerSubtitle(baseSubtitle, call.secondaryCallerIdName)
        val builder = NotificationCompat.Builder(context, spec.channelId)
            .setSmallIcon(R.drawable.ic_stat_call_incoming)
            .setColor(CALL_ACCENT_COLOR)
            .setContentTitle(call.title)
            .setContentText(subtitle)
            .setOngoing(true)
            .setAutoCancel(false)
            .setSilent(spec.silent)
            .setOnlyAlertOnce(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(spec.priority)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openCallIntent)
            .addAction(0, context.getString(R.string.action_decline), declineIntent)
            .addAction(0, context.getString(R.string.action_answer), answerIntent)

        if (spec.attachFullScreenIntent) {
            builder.setFullScreenIntent(openCallIntent, true)
        }

        return builder.build()
    }

    /**
     * Standard non-CallStyle ongoing notification used as a defense-in-depth fallback if OEM
     * restrictions ever prevent `ServiceCompat.startForeground` with `CallStyle`.
     */
    fun buildFallbackOngoingCallNotification(
        context: Context,
        call: CallUiState,
        openCallRequestCode: Int,
        hangupIntent: PendingIntent
    ): Notification {
        val openCallIntent = createOpenCallActivityPendingIntent(
            context = context,
            requestCode = openCallRequestCode
        )
        val lineLabel = if (call.isSimCall) {
            call.accountLabel.ifBlank { "SIM" }
        } else {
            "Line ${call.accountSlot}"
        }
        val baseSubtitle = when (call.phase) {
            CallPhase.OUTGOING_CALLING -> "Calling via $lineLabel • Tap to return"
            CallPhase.ON_HOLD -> "On Hold • $lineLabel • Tap to return"
            CallPhase.CONNECTED -> "Ongoing • $lineLabel • Tap to return"
            else -> context.getString(R.string.return_to_call_bar_tap_hint)
        }
        val subtitle = formatCallerSubtitle(baseSubtitle, call.secondaryCallerIdName)
        val builder = NotificationCompat.Builder(context, CHANNEL_ONGOING_CALL_ID)
            .setSmallIcon(R.drawable.ic_stat_call_active)
            .setContentTitle(call.title)
            .setContentText(subtitle)
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setColor(CALL_ACCENT_COLOR)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openCallIntent)
            .addAction(0, context.getString(R.string.notification_action_return_to_call), openCallIntent)
            .addAction(0, context.getString(R.string.notification_action_hang_up), hangupIntent)

        if (call.phase == CallPhase.CONNECTED) {
            builder
                .setShowWhen(true)
                .setUsesChronometer(true)
                .setWhen(System.currentTimeMillis() - (call.durationSeconds * 1000L))
        }
        return builder.build()
    }

    fun formatCallerSubtitle(baseSubtitle: String, secondaryCallerIdName: String): String {
        val idName = secondaryCallerIdName.trim()
        if (idName.isEmpty()) return baseSubtitle
        return if (baseSubtitle.isBlank()) "ID · $idName" else "ID · $idName • $baseSubtitle"
    }
}
