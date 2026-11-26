package com.example.sip

import org.linphone.core.TransportType

/**
 * CLros Sip supports two calling modes selectable on first launch and switchable anytime in Settings.
 */
enum class AppCallingMode {
    UNSET,
    DEFAULT_DIALER_PLUS_SIP,
    ONLY_SIP
}

/**
 * CLros Sip accounts register exclusively over UDP port 5060 (no TCP/TLS).
 */
enum class SipTransportProtocol(val label: String, val port: Int) {
    UDP("UDP 5060", 5060);

    fun toLinphoneTransport(): TransportType = TransportType.Udp
}

enum class SipConnectionState {
    OFFLINE,
    CONNECTING,
    REGISTERED,
    ERROR
}

data class SipAccountConfig(
    val id: String,
    val displayName: String,
    val username: String,
    val password: String,
    val serverDomain: String = SIP_DEFAULT_DOMAIN
) {
    fun callLineLabel(slotIndex: Int): String =
        formatSipCallLineLabel(slotIndex = slotIndex, displayName = displayName, username = username)
}

data class SipAccountRuntimeState(
    val id: String,
    val slotIndex: Int,
    val displayName: String,
    val username: String,
    val serverDomain: String = SIP_DEFAULT_DOMAIN,
    val state: SipConnectionState = SipConnectionState.OFFLINE,
    val isPaused: Boolean = false,
    val statusMessage: String = "Offline"
) {
    val callLineLabel: String
        get() = formatSipCallLineLabel(slotIndex = slotIndex, displayName = displayName, username = username)
}

data class SipAccountStatus(
    val state: SipConnectionState = SipConnectionState.OFFLINE,
    val primaryDisplayName: String = "",
    val username: String = "",
    val domain: String = SIP_DEFAULT_DOMAIN,
    val providerName: String = SIP_PROVIDER_NAME,
    val transport: SipTransportProtocol = SipTransportProtocol.UDP,
    val configuredCount: Int = 0,
    val registeredCount: Int = 0,
    val isManuallyOffline: Boolean = false,
    val isNetworkAvailable: Boolean = true,
    val accounts: List<SipAccountRuntimeState> = emptyList(),
    val statusMessage: String = "Disconnected"
) {
    val primaryHeaderTitle: String
        get() = when {
            primaryDisplayName.isNotBlank() && username.isNotBlank() -> "$primaryDisplayName ($username)"
            username.isNotBlank() -> username
            else -> providerName
        }
}

enum class CallPhase {
    IDLE,
    INCOMING_RINGING,
    OUTGOING_CALLING,
    CONNECTED,
    ON_HOLD
}

enum class NetworkQualityTier(val label: String, val defaultBars: Int) {
    MEASURING("Connecting", 0),
    EXCELLENT("Excellent", 4),
    GOOD("Good", 3),
    FAIR("Fair", 2),
    POOR("Poor", 1),
    DISCONNECTED("Offline", 0)
}

data class CallNetworkQuality(
    val tier: NetworkQualityTier = NetworkQualityTier.MEASURING,
    val bars: Int = 0,
    val mosScore: Float = -1f,
    val rttMs: Int = 0,
    val packetLossPercent: Float = 0f,
    val jitterMs: Int = 0,
    val uploadKbps: Int = 0,
    val downloadKbps: Int = 0,
    val codecLabel: String = "UDP Audio",
    val networkTransport: String = "Checking…"
)

data class CallUiState(
    val phase: CallPhase = CallPhase.IDLE,
    val remoteNumber: String = "",
    val displayName: String = "",
    val photoUri: String? = null,
    val accountSlot: Int = 1,
    val accountLabel: String = "",
    val isIncoming: Boolean = false,
    val isSimCall: Boolean = false,
    val durationSeconds: Int = 0,
    val isMuted: Boolean = false,
    val isOnHold: Boolean = false,
    val isSpeakerOn: Boolean = false,
    val isRecording: Boolean = false,
    val recordingSeconds: Int = 0,
    val recordingStandby: Boolean = false,
    val recordingAudioLevel: Float = 0f,
    val recordingSourceLabel: String = "",
    val isRecordingSilencedByOs: Boolean = false,
    val isMinimized: Boolean = false,
    val isKeypadVisible: Boolean = false,
    val isRingerMuted: Boolean = false,
    val dtmfEntered: String = "",
    val statusDetail: String = "",
    val networkQuality: CallNetworkQuality = CallNetworkQuality()
) {
    val isActive: Boolean
        get() = phase != CallPhase.IDLE

    val title: String
        get() = displayName.ifBlank { remoteNumber.ifBlank { "Unknown" } }

    fun formattedDuration(): String {
        val hours = durationSeconds / 3600
        val mins = (durationSeconds % 3600) / 60
        val secs = durationSeconds % 60
        return if (hours > 0) {
            "%02d:%02d:%02d".format(hours, mins, secs)
        } else {
            "%02d:%02d".format(mins, secs)
        }
    }

    /**
     * Strict zero-padded MM:SS call duration format for the Active Call screen header timer pill.
     */
    fun formattedDurationMmSs(): String {
        val totalMins = durationSeconds / 60
        val secs = durationSeconds % 60
        return "%02d:%02d".format(totalMins, secs)
    }

    fun formattedRecordingDuration(): String {
        val mins = recordingSeconds / 60
        val secs = recordingSeconds % 60
        return "%02d:%02d".format(mins, secs)
    }
}

data class CompletedCallEvent(
    val number: String,
    val displayName: String?,
    val accountSlot: Int,
    val accountLabel: String,
    val isIncoming: Boolean,
    val wasConnected: Boolean,
    val durationSeconds: Int,
    val ringDurationSeconds: Int = 0,
    val endReason: String
)

data class CompletedRecordingEvent(
    val filePath: String,
    val callerNumber: String,
    val callerName: String?,
    val accountSlot: Int,
    val accountLabel: String,
    val isIncoming: Boolean,
    val durationSeconds: Int,
    val fileSizeBytes: Long
)

fun autoDefaultAccountName(username: String): String {
    val digits = username.filter { it.isDigit() }
    return digits.takeLast(3).ifEmpty { username.take(8).ifEmpty { "SIP" } }
}

fun resolveAccountDisplayName(customName: String?, username: String): String {
    val trimmed = customName?.trim().orEmpty()
    if (trimmed.isNotEmpty()) return trimmed.take(18)
    return autoDefaultAccountName(username)
}

/**
 * Formats a SIP account line label for call screens and popups:
 * - If the user set a custom account name, returns that custom name (e.g. "Office").
 * - If the user did not set a custom name (blank or auto-generated last-3-digit fallback),
 *   returns "SIP <slot> (<last3Digits>)" (e.g. "SIP 1 (610)").
 */
fun formatSipCallLineLabel(slotIndex: Int, displayName: String, username: String): String {
    val slot = slotIndex.coerceAtLeast(1)
    val trimmedName = displayName.trim()
    val fallback = autoDefaultAccountName(username)
    val digits = username.filter { it.isDigit() }
    val last3 = digits.takeLast(3).ifEmpty { username.take(8) }
    val isAutoGenerated = trimmedName.isEmpty() ||
        trimmedName.equals(fallback, ignoreCase = true) ||
        trimmedName.equals("SIP $slot", ignoreCase = true) ||
        trimmedName.equals("SIP", ignoreCase = true)
    return if (isAutoGenerated) {
        if (last3.isNotEmpty()) "SIP $slot ($last3)" else "SIP $slot"
    } else {
        trimmedName
    }
}

fun isValidSipUsername(username: String): Boolean {
    val trimmed = username.trim()
    return trimmed.length >= 3 && trimmed.none { it.isWhitespace() }
}

fun isValidSipServer(server: String): Boolean {
    val trimmed = server.trim()
    return trimmed.length >= 3 && trimmed.none { it.isWhitespace() }
}

const val MAX_SIP_ACCOUNTS = 3
val SIP_PROVIDER_NAME: String = com.example.BuildConfig.SIP_PROVIDER_NAME
val SIP_DEFAULT_DOMAIN: String = com.example.BuildConfig.SIP_DEFAULT_DOMAIN
val SIP_DEFAULT_PORT: Int = com.example.BuildConfig.SIP_DEFAULT_PORT
