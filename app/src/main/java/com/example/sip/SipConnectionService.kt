package com.example.sip

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.telecom.CallAudioState
import android.telecom.Connection
import android.telecom.ConnectionRequest
import android.telecom.ConnectionService
import android.telecom.DisconnectCause
import android.telecom.PhoneAccount
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.util.Log
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Self-managed Android Telecom [ConnectionService] for CLros Phone SIP calls.
 *
 * Integrating SIP calls through a `CAPABILITY_SELF_MANAGED` [PhoneAccount] (matching WhatsApp and
 * Telegram's calling architecture) gives Android and OEM audio HALs (ColorOS, HyperOS, OneUI)
 * native call-lifecycle awareness:
 * - Prevents background ringtone throttling/compression while keeping cellular SIM accounts separate.
 * - Arbitrates SIM vs. SIP call conflicts automatically.
 * - Routes speaker, wired headset, and Bluetooth audio consistently through Telecom.
 */
class SipConnectionService : ConnectionService() {

    override fun onCreateIncomingConnection(
        connectionManagerPhoneAccount: PhoneAccountHandle?,
        request: ConnectionRequest?
    ): Connection {
        val extras = request?.extras ?: Bundle.EMPTY
        val token = extras.getString(EXTRA_CALL_TOKEN).orEmpty()
        val number = extras.getString(EXTRA_REMOTE_NUMBER)
            ?: request?.address?.schemeSpecificPart
            ?: ""
        val displayName = extras.getString(EXTRA_DISPLAY_NAME).orEmpty()

        if (token.isBlank() || !SipTelecomBridge.isSessionPendingOrActive(token)) {
            Log.i(TAG, "Canceling stale incoming Telecom connection for token=$token")
            return Connection.createCanceledConnection()
        }

        val conn = SipCallConnection(token).apply {
            setupCommonSelfManagedProperties(
                number = number,
                displayName = displayName,
                enableVoipAudioImmediately = false
            )
            setRinging()
        }
        SipTelecomBridge.attachConnection(token, conn)
        return conn
    }

    override fun onCreateIncomingConnectionFailed(
        connectionManagerPhoneAccount: PhoneAccountHandle?,
        request: ConnectionRequest?
    ) {
        val token = request?.extras?.getString(EXTRA_CALL_TOKEN).orEmpty()
        Log.w(TAG, "Telecom onCreateIncomingConnectionFailed for token=$token; falling back to app presentation")
        if (token.isNotBlank()) {
            SipTelecomBridge.markUiReadyFallback(token)
        }
    }

    override fun onCreateOutgoingConnection(
        connectionManagerPhoneAccount: PhoneAccountHandle?,
        request: ConnectionRequest?
    ): Connection {
        val extras = request?.extras ?: Bundle.EMPTY
        val token = extras.getString(EXTRA_CALL_TOKEN).orEmpty()
        val number = extras.getString(EXTRA_REMOTE_NUMBER)
            ?: request?.address?.schemeSpecificPart
            ?: ""
        val displayName = extras.getString(EXTRA_DISPLAY_NAME).orEmpty()

        if (token.isBlank() || !SipTelecomBridge.isSessionPendingOrActive(token)) {
            return Connection.createCanceledConnection()
        }

        val conn = SipCallConnection(token).apply {
            setupCommonSelfManagedProperties(
                number = number,
                displayName = displayName,
                enableVoipAudioImmediately = true
            )
            setDialing()
        }
        SipTelecomBridge.attachConnection(token, conn)
        return conn
    }

    override fun onCreateOutgoingConnectionFailed(
        connectionManagerPhoneAccount: PhoneAccountHandle?,
        request: ConnectionRequest?
    ) {
        val token = request?.extras?.getString(EXTRA_CALL_TOKEN).orEmpty()
        Log.w(TAG, "Telecom onCreateOutgoingConnectionFailed for token=$token")
        if (token.isNotBlank()) {
            SipTelecomBridge.markUiReadyFallback(token)
        }
    }

    companion object {
        private const val TAG = "SipConnectionService"
        const val ACCOUNT_ID = "clros_phone_sip_self_managed"
        const val EXTRA_CALL_TOKEN = "com.example.sip.EXTRA_TELECOM_TOKEN"
        const val EXTRA_REMOTE_NUMBER = "com.example.sip.EXTRA_TELECOM_NUMBER"
        const val EXTRA_DISPLAY_NAME = "com.example.sip.EXTRA_TELECOM_DISPLAY_NAME"
    }
}

internal class SipCallConnection(
    private val token: String
) : Connection() {

    fun setupCommonSelfManagedProperties(
        number: String,
        displayName: String,
        enableVoipAudioImmediately: Boolean = true
    ) {
        connectionProperties = PROPERTY_SELF_MANAGED
        audioModeIsVoip = enableVoipAudioImmediately
        connectionCapabilities = CAPABILITY_HOLD or CAPABILITY_SUPPORT_HOLD or CAPABILITY_MUTE
        val safeNumber = number.trim().ifBlank { "sip" }
        setAddress(Uri.fromParts(PhoneAccount.SCHEME_SIP, safeNumber, null), TelecomManager.PRESENTATION_ALLOWED)
        val label = displayName.trim().ifBlank { safeNumber }
        setCallerDisplayName(label, TelecomManager.PRESENTATION_ALLOWED)
    }

    override fun onShowIncomingCallUi() {
        SipTelecomBridge.onShowIncomingCallUi(token)
    }

    override fun onAnswer() {
        SipTelecomBridge.dispatchAnswer(token)
    }

    override fun onAnswer(videoState: Int) {
        SipTelecomBridge.dispatchAnswer(token)
    }

    override fun onReject() {
        SipTelecomBridge.dispatchReject(token)
    }

    override fun onReject(replyMessage: String?) {
        SipTelecomBridge.dispatchReject(token)
    }

    override fun onDisconnect() {
        SipTelecomBridge.dispatchDisconnect(token)
    }

    override fun onAbort() {
        SipTelecomBridge.dispatchAbort(token)
    }

    override fun onHold() {
        SipTelecomBridge.dispatchHold(token, hold = true)
    }

    override fun onUnhold() {
        SipTelecomBridge.dispatchHold(token, hold = false)
    }

    override fun onSilence() {
        SipTelecomBridge.dispatchSilenceRinger(token)
    }

    @Suppress("DEPRECATION")
    override fun onCallAudioStateChanged(state: CallAudioState?) {
        if (state != null) {
            SipTelecomBridge.onTelecomAudioStateChanged(
                token = token,
                isMuted = state.isMuted,
                isSpeaker = state.route == CallAudioState.ROUTE_SPEAKER,
                isExternalAudioRoute = com.example.telecom.CallProximityPolicy.isExternalTelecomRoute(state.route)
            )
        }
    }
}

/**
 * Coordinates SIP call lifecycle between Linphone ([SipManager]), [SipForegroundService], and the
 * system self-managed [SipConnectionService].
 */
object SipTelecomBridge {

    interface Callback {
        fun onTelecomAnswerRequested()
        fun onTelecomRejectOrDisconnectRequested()
        fun onTelecomHoldRequested(hold: Boolean)
        fun onTelecomSilenceRingerRequested()
        fun onTelecomAudioStateChanged(
            isMuted: Boolean,
            isSpeaker: Boolean,
            isExternalAudioRoute: Boolean
        )
    }

    private const val TAG = "SipTelecomBridge"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var callback: Callback? = null
    private var activeToken: String? = null
    private var activeConnection: SipCallConnection? = null
    private var uiFallbackJob: Job? = null
    private var isDisconnectingFromManager: Boolean = false

    private val _incomingUiReadyToken = MutableStateFlow<String?>(null)
    val incomingUiReadyToken: StateFlow<String?> = _incomingUiReadyToken.asStateFlow()

    fun setCallback(cb: Callback?) {
        callback = cb
    }

    fun getPhoneAccountHandle(context: Context): PhoneAccountHandle {
        val ctx = context.applicationContext
        return PhoneAccountHandle(
            ComponentName(ctx, SipConnectionService::class.java),
            SipConnectionService.ACCOUNT_ID
        )
    }

    fun ensurePhoneAccountRegistered(context: Context): PhoneAccountHandle? {
        val ctx = context.applicationContext
        val tm = ctx.getSystemService(TelecomManager::class.java) ?: return null
        val handle = getPhoneAccountHandle(ctx)
        return runCatching {
            val builder = PhoneAccount.builder(handle, ctx.getString(R.string.app_name))
                .setAddress(Uri.fromParts(PhoneAccount.SCHEME_SIP, "sip", null))
                .setCapabilities(PhoneAccount.CAPABILITY_SELF_MANAGED)
                .addSupportedUriScheme(PhoneAccount.SCHEME_SIP)
                .addSupportedUriScheme(PhoneAccount.SCHEME_TEL)
                .setHighlightColor(0xFF25C16F.toInt())
                .setShortDescription(ctx.getString(R.string.provider_subtitle))
            runCatching {
                builder.setIcon(Icon.createWithResource(ctx, R.drawable.ic_stat_clros_sip))
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val extras = Bundle().apply {
                    putBoolean(PhoneAccount.EXTRA_LOG_SELF_MANAGED_CALLS, false)
                }
                builder.setExtras(extras)
            }
            tm.registerPhoneAccount(builder.build())
            handle
        }.onFailure { err ->
            Log.w(TAG, "Unable to register self-managed PhoneAccount", err)
        }.getOrNull()
    }

    fun reportIncomingCall(
        context: Context,
        remoteNumber: String,
        displayName: String
    ): String {
        val token = UUID.randomUUID().toString()
        activeToken = token
        _incomingUiReadyToken.value = null
        uiFallbackJob?.cancel()

        val ctx = context.applicationContext
        val tm = ctx.getSystemService(TelecomManager::class.java)
        val handle = ensurePhoneAccountRegistered(ctx)

        if (tm != null && handle != null) {
            val extras = Bundle().apply {
                putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, handle)
                putString(SipConnectionService.EXTRA_CALL_TOKEN, token)
                putString(SipConnectionService.EXTRA_REMOTE_NUMBER, remoteNumber)
                putString(SipConnectionService.EXTRA_DISPLAY_NAME, displayName)
                putParcelable(
                    TelecomManager.EXTRA_INCOMING_CALL_ADDRESS,
                    Uri.fromParts(PhoneAccount.SCHEME_SIP, remoteNumber.ifBlank { "sip" }, null)
                )
            }
            val added = runCatching {
                tm.addNewIncomingCall(handle, extras)
                true
            }.onFailure { err ->
                Log.w(TAG, "addNewIncomingCall failed; releasing immediate fallback UI readiness", err)
            }.getOrDefault(false)

            if (added) {
                // Guarantee prompt ringing even if an exotic OEM ROM delays onShowIncomingCallUi()
                uiFallbackJob = scope.launch {
                    delay(180L)
                    if (activeToken == token && _incomingUiReadyToken.value != token) {
                        _incomingUiReadyToken.value = token
                    }
                }
                return token
            }
        }

        _incomingUiReadyToken.value = token
        return token
    }

    @SuppressLint("MissingPermission")
    fun reportOutgoingCall(
        context: Context,
        remoteNumber: String,
        displayName: String
    ): String {
        val token = UUID.randomUUID().toString()
        activeToken = token
        _incomingUiReadyToken.value = null
        uiFallbackJob?.cancel()

        val ctx = context.applicationContext
        val tm = ctx.getSystemService(TelecomManager::class.java)
        val handle = ensurePhoneAccountRegistered(ctx)

        if (tm != null && handle != null) {
            val extras = Bundle().apply {
                putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, handle)
                putString(SipConnectionService.EXTRA_CALL_TOKEN, token)
                putString(SipConnectionService.EXTRA_REMOTE_NUMBER, remoteNumber)
                putString(SipConnectionService.EXTRA_DISPLAY_NAME, displayName)
            }
            runCatching {
                tm.placeCall(
                    Uri.fromParts(PhoneAccount.SCHEME_SIP, remoteNumber.ifBlank { "sip" }, null),
                    extras
                )
            }.onFailure { err ->
                Log.w(TAG, "Self-managed placeCall failed cleanly; continuing direct SIP audio", err)
            }
        }
        return token
    }

    fun isSessionPendingOrActive(token: String): Boolean = activeToken == token

    internal fun attachConnection(token: String, connection: SipCallConnection) {
        if (activeToken != token) {
            connection.setDisconnected(DisconnectCause(DisconnectCause.CANCELED))
            connection.destroy()
            return
        }
        activeConnection?.let { previous ->
            if (previous !== connection) {
                previous.setDisconnected(DisconnectCause(DisconnectCause.CANCELED))
                previous.destroy()
            }
        }
        activeConnection = connection
    }

    internal fun onShowIncomingCallUi(token: String) {
        if (activeToken != token) return
        uiFallbackJob?.cancel()
        _incomingUiReadyToken.value = token
    }

    internal fun markUiReadyFallback(token: String) {
        if (activeToken != token) return
        uiFallbackJob?.cancel()
        _incomingUiReadyToken.value = token
    }

    fun markConnected() {
        uiFallbackJob?.cancel()
        activeConnection?.let { conn ->
            if (!conn.audioModeIsVoip) {
                runCatching { conn.audioModeIsVoip = true }
            }
            if (conn.state != Connection.STATE_ACTIVE) {
                conn.setActive()
            }
        }
    }

    fun markHold(hold: Boolean) {
        activeConnection?.let { conn ->
            if (hold && conn.state != Connection.STATE_HOLDING) {
                conn.setOnHold()
            } else if (!hold && conn.state != Connection.STATE_ACTIVE) {
                conn.setActive()
            }
        }
    }

    @Suppress("DEPRECATION")
    fun syncSpeakerRoute(speakerOn: Boolean) {
        activeConnection?.let { conn ->
            val route = if (speakerOn) {
                CallAudioState.ROUTE_SPEAKER
            } else {
                CallAudioState.ROUTE_WIRED_OR_EARPIECE
            }
            runCatching { conn.setAudioRoute(route) }
        }
    }

    fun disconnect(causeCode: Int = DisconnectCause.LOCAL) {
        uiFallbackJob?.cancel()
        uiFallbackJob = null
        activeToken = null
        _incomingUiReadyToken.value = null
        val conn = activeConnection ?: return
        activeConnection = null
        isDisconnectingFromManager = true
        runCatching {
            conn.setDisconnected(DisconnectCause(causeCode))
            conn.destroy()
        }
        isDisconnectingFromManager = false
    }

    internal fun dispatchAnswer(token: String) {
        if (activeToken != token) return
        uiFallbackJob?.cancel()
        callback?.onTelecomAnswerRequested()
    }

    internal fun dispatchReject(token: String) {
        if (activeToken != token) return
        uiFallbackJob?.cancel()
        activeToken = null
        _incomingUiReadyToken.value = null
        activeConnection?.let {
            it.setDisconnected(DisconnectCause(DisconnectCause.REJECTED))
            it.destroy()
        }
        activeConnection = null
        if (!isDisconnectingFromManager) {
            callback?.onTelecomRejectOrDisconnectRequested()
        }
    }

    internal fun dispatchDisconnect(token: String) {
        if (activeToken != token) return
        uiFallbackJob?.cancel()
        activeToken = null
        _incomingUiReadyToken.value = null
        activeConnection?.let {
            it.setDisconnected(DisconnectCause(DisconnectCause.LOCAL))
            it.destroy()
        }
        activeConnection = null
        if (!isDisconnectingFromManager) {
            callback?.onTelecomRejectOrDisconnectRequested()
        }
    }

    internal fun dispatchAbort(token: String) {
        if (activeToken != token) return
        uiFallbackJob?.cancel()
        activeToken = null
        _incomingUiReadyToken.value = null
        activeConnection?.let {
            it.setDisconnected(DisconnectCause(DisconnectCause.CANCELED))
            it.destroy()
        }
        activeConnection = null
    }

    internal fun dispatchHold(token: String, hold: Boolean) {
        if (activeToken != token) return
        callback?.onTelecomHoldRequested(hold)
    }

    internal fun dispatchSilenceRinger(token: String) {
        if (activeToken != token) return
        callback?.onTelecomSilenceRingerRequested()
    }

    internal fun onTelecomAudioStateChanged(
        token: String,
        isMuted: Boolean,
        isSpeaker: Boolean,
        isExternalAudioRoute: Boolean
    ) {
        if (activeToken != token) return
        callback?.onTelecomAudioStateChanged(
            isMuted = isMuted,
            isSpeaker = isSpeaker,
            isExternalAudioRoute = isExternalAudioRoute
        )
    }
}
