package com.example.sip

import org.linphone.core.TransportType

enum class SipTransportProtocol(val label: String, val port: Int) {
    UDP("UDP 5060", 5060),
    TCP("TCP 5060", 5060);

    fun toLinphoneTransport(): TransportType = when (this) {
        UDP -> TransportType.Udp
        TCP -> TransportType.Tcp
    }
}

enum class SipConnectionState {
    OFFLINE,
    CONNECTING,
    REGISTERED,
    ERROR
}

data class SipAccountStatus(
    val state: SipConnectionState = SipConnectionState.OFFLINE,
    val username: String = "",
    val domain: String = SIP_DEFAULT_DOMAIN,
    val providerName: String = SIP_PROVIDER_NAME,
    val transport: SipTransportProtocol = SipTransportProtocol.UDP,
    val statusMessage: String = "Disconnected"
)

enum class CallPhase {
    IDLE,
    INCOMING_RINGING,
    OUTGOING_CALLING,
    CONNECTED,
    ON_HOLD
}

data class CallUiState(
    val phase: CallPhase = CallPhase.IDLE,
    val remoteNumber: String = "",
    val displayName: String = "",
    val isIncoming: Boolean = false,
    val durationSeconds: Int = 0,
    val isMuted: Boolean = false,
    val isOnHold: Boolean = false,
    val isSpeakerOn: Boolean = false,
    val isRecording: Boolean = false,
    val isMinimized: Boolean = false,
    val isKeypadVisible: Boolean = false,
    val dtmfEntered: String = "",
    val statusDetail: String = ""
) {
    val isActive: Boolean
        get() = phase != CallPhase.IDLE

    val title: String
        get() = displayName.ifBlank { remoteNumber.ifBlank { "Unknown" } }

    fun formattedDuration(): String {
        val mins = durationSeconds / 60
        val secs = durationSeconds % 60
        return "%02d:%02d".format(mins, secs)
    }
}

data class CompletedCallEvent(
    val number: String,
    val displayName: String?,
    val isIncoming: Boolean,
    val wasConnected: Boolean,
    val durationSeconds: Int,
    val endReason: String
)

val SIP_PROVIDER_NAME: String = com.example.BuildConfig.SIP_PROVIDER_NAME
val SIP_DEFAULT_DOMAIN: String = com.example.BuildConfig.SIP_DEFAULT_DOMAIN
val SIP_DEFAULT_PORT: Int = com.example.BuildConfig.SIP_DEFAULT_PORT
val SIP_USERNAME_REGEX = Regex("^09649\\d{6}$")
