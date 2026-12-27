package com.clros.sip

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
 * Supported SIP signaling transport protocols (UDP selected by default).
 */
enum class SipTransportProtocol(val label: String, val defaultPort: Int) {
    UDP("UDP", 5060),
    TCP("TCP", 5060),
    TLS("TLS", 5061);

    fun toLinphoneTransport(): TransportType = when (this) {
        UDP -> TransportType.Udp
        TCP -> TransportType.Tcp
        TLS -> TransportType.Tls
    }

    companion object {
        fun fromNameOrDefault(raw: String?): SipTransportProtocol {
            if (raw.isNullOrBlank()) return UDP
            return entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: UDP
        }
    }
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
    val authUsername: String = "",
    val password: String,
    val serverDomain: String = SIP_DEFAULT_DOMAIN,
    val serverPort: Int = SIP_DEFAULT_PORT,
    val outboundProxy: String = "",
    val transport: SipTransportProtocol = SipTransportProtocol.UDP,
    val receiveIncomingCalls: Boolean = true,
    val keepAliveInBackground: Boolean = true
) {
    val effectivePort: Int
        get() = serverPort.takeIf { it in 1..65535 } ?: transport.defaultPort

    fun formattedServerEndpoint(): String {
        val host = serverDomain.trim().ifBlank { SIP_DEFAULT_DOMAIN }
        return if (effectivePort == transport.defaultPort) {
            host
        } else {
            "$host:$effectivePort"
        }
    }

    fun callLineLabel(slotIndex: Int): String =
        formatSipCallLineLabel(slotIndex = slotIndex, displayName = displayName, username = username)
}

data class SipServerSuggestion(
    val serverDomain: String,
    val serverPort: Int = SIP_DEFAULT_PORT,
    val transport: SipTransportProtocol = SipTransportProtocol.UDP,
    val outboundProxy: String = ""
) {
    fun displayLabel(): String {
        val host = serverDomain.trim()
        val portSuffix = if (serverPort in 1..65535 && serverPort != transport.defaultPort) ":$serverPort" else ""
        val transportSuffix = if (transport != SipTransportProtocol.UDP) " • ${transport.label}" else ""
        return "$host$portSuffix$transportSuffix"
    }
}

data class SipAccountRuntimeState(
    val id: String,
    val slotIndex: Int,
    val displayName: String,
    val username: String,
    val serverDomain: String = SIP_DEFAULT_DOMAIN,
    val serverPort: Int = SIP_DEFAULT_PORT,
    val outboundProxy: String = "",
    val transport: SipTransportProtocol = SipTransportProtocol.UDP,
    val state: SipConnectionState = SipConnectionState.OFFLINE,
    val isPaused: Boolean = false,
    val receiveIncomingCalls: Boolean = true,
    val keepAliveInBackground: Boolean = true,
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

enum class DiagnosticMetricFilter(val shortLabel: String) {
    ALL("All"),
    LATENCY("Latency"),
    JITTER("Jitter"),
    PACKET_LOSS("Loss")
}

data class NetworkTelemetrySample(
    val elapsedSeconds: Int,
    val rttMs: Int,
    val jitterMs: Int,
    val packetLossPercent: Float
)

data class MetricSummaryStats(
    val current: Float,
    val avg: Float,
    val peak: Float
)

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
    val networkTransport: String = "Checking…",
    val isWifiCalling: Boolean = false,
    val encryptionLabel: String = "",
    val qualityHistory: List<NetworkTelemetrySample> = emptyList()
)

/**
 * Pure rolling-buffer and normalization helpers for the active SIP call diagnostics graph.
 */
object NetworkDiagnosticsGraphPolicy {

    const val MAX_HISTORY_SAMPLES = 60
    const val ALL_MODE_LATENCY_CEIL_MS = 400f
    const val ALL_MODE_JITTER_CEIL_MS = 100f
    const val ALL_MODE_LOSS_CEIL_PCT = 10f

    fun appendSample(
        history: List<NetworkTelemetrySample>,
        sample: NetworkTelemetrySample,
        maxSamples: Int = MAX_HISTORY_SAMPLES
    ): List<NetworkTelemetrySample> {
        val safeMax = maxSamples.coerceAtLeast(1)
        val sanitized = NetworkTelemetrySample(
            elapsedSeconds = sample.elapsedSeconds.coerceAtLeast(0),
            rttMs = sample.rttMs.coerceIn(0, 9999),
            jitterMs = sample.jitterMs.coerceIn(0, 9999),
            packetLossPercent = if (sample.packetLossPercent.isFinite()) {
                sample.packetLossPercent.coerceIn(0f, 100f)
            } else {
                0f
            }
        )
        val updated = if (history.lastOrNull()?.elapsedSeconds == sanitized.elapsedSeconds) {
            history.dropLast(1) + sanitized
        } else {
            history + sanitized
        }
        return if (updated.size > safeMax) {
            updated.takeLast(safeMax)
        } else {
            updated
        }
    }

    fun withMergedSnapshot(
        previous: CallNetworkQuality,
        snapshot: CallNetworkQuality,
        elapsedSeconds: Int,
        shouldRecordSample: Boolean,
        maxSamples: Int = MAX_HISTORY_SAMPLES
    ): CallNetworkQuality {
        val nextHistory = if (shouldRecordSample) {
            appendSample(
                history = previous.qualityHistory,
                sample = NetworkTelemetrySample(
                    elapsedSeconds = elapsedSeconds,
                    rttMs = snapshot.rttMs,
                    jitterMs = snapshot.jitterMs,
                    packetLossPercent = snapshot.packetLossPercent
                ),
                maxSamples = maxSamples
            )
        } else {
            previous.qualityHistory
        }
        return snapshot.copy(qualityHistory = nextHistory)
    }

    fun computeYAxisCeil(
        history: List<NetworkTelemetrySample>,
        filter: DiagnosticMetricFilter
    ): Float = when (filter) {
        DiagnosticMetricFilter.ALL -> 1f
        DiagnosticMetricFilter.LATENCY -> {
            val peak = history.maxOfOrNull { it.rttMs.toFloat() } ?: 0f
            when {
                peak <= 100f -> 120f
                peak <= 180f -> 200f
                peak <= 270f -> 300f
                peak <= 380f -> 400f
                peak <= 550f -> 600f
                peak <= 900f -> 1000f
                else -> (kotlin.math.ceil(peak / 200.0) * 200.0).toFloat().coerceAtLeast(1000f)
            }
        }
        DiagnosticMetricFilter.JITTER -> {
            val peak = history.maxOfOrNull { it.jitterMs.toFloat() } ?: 0f
            when {
                peak <= 32f -> 40f
                peak <= 52f -> 60f
                peak <= 85f -> 100f
                peak <= 130f -> 150f
                peak <= 180f -> 200f
                else -> (kotlin.math.ceil(peak / 50.0) * 50.0).toFloat().coerceAtLeast(200f)
            }
        }
        DiagnosticMetricFilter.PACKET_LOSS -> {
            val peak = history.maxOfOrNull { it.packetLossPercent } ?: 0f
            when {
                peak <= 4f -> 5f
                peak <= 8.5f -> 10f
                peak <= 17f -> 20f
                peak <= 45f -> 50f
                else -> 100f
            }
        }
    }

    fun normalizeMetricValue(
        sample: NetworkTelemetrySample,
        metric: DiagnosticMetricFilter,
        yAxisCeil: Float
    ): Float {
        if (yAxisCeil <= 0f) return 0f
        return when (metric) {
            DiagnosticMetricFilter.LATENCY -> (sample.rttMs.toFloat() / yAxisCeil).coerceIn(0f, 1f)
            DiagnosticMetricFilter.JITTER -> (sample.jitterMs.toFloat() / yAxisCeil).coerceIn(0f, 1f)
            DiagnosticMetricFilter.PACKET_LOSS -> (sample.packetLossPercent / yAxisCeil).coerceIn(0f, 1f)
            DiagnosticMetricFilter.ALL -> normalizeMetricValue(sample, DiagnosticMetricFilter.LATENCY, ALL_MODE_LATENCY_CEIL_MS)
        }
    }

    fun summarizeMetric(
        history: List<NetworkTelemetrySample>,
        metric: DiagnosticMetricFilter
    ): MetricSummaryStats {
        if (history.isEmpty()) return MetricSummaryStats(0f, 0f, 0f)
        val values = history.map { sample ->
            when (metric) {
                DiagnosticMetricFilter.LATENCY -> sample.rttMs.toFloat()
                DiagnosticMetricFilter.JITTER -> sample.jitterMs.toFloat()
                DiagnosticMetricFilter.PACKET_LOSS -> sample.packetLossPercent
                DiagnosticMetricFilter.ALL -> sample.rttMs.toFloat()
            }
        }
        return MetricSummaryStats(
            current = values.last(),
            avg = values.average().toFloat(),
            peak = values.maxOrNull() ?: 0f
        )
    }

    fun formatDurationTick(elapsedSeconds: Int): String {
        val safe = elapsedSeconds.coerceAtLeast(0)
        return "%d:%02d".format(safe / 60, safe % 60)
    }
}

object CallSessionIdGenerator {
    private val counter = java.util.concurrent.atomic.AtomicLong(1L)
    fun next(): Long = counter.getAndIncrement()
}

data class CallUiState(
    val phase: CallPhase = CallPhase.IDLE,
    val callSessionId: Long = 0L,
    val callStartedAtMillis: Long = 0L,
    val remoteNumber: String = "",
    val displayName: String = "",
    val photoUri: String? = null,
    val isCallerIdName: Boolean = false,
    val callerIdName: String = "",
    val callerIdAddress: String = "",
    val isSuspectedSpam: Boolean = false,
    val spamType: String = "",
    val spamScore: Int = 0,
    val accountSlot: Int = 1,
    val accountLabel: String = "",
    val isIncoming: Boolean = false,
    val isSimCall: Boolean = false,
    val isWifiCalling: Boolean = false,
    val durationSeconds: Int = 0,
    val isMuted: Boolean = false,
    val isOnHold: Boolean = false,
    val isSpeakerOn: Boolean = false,
    val isExternalAudioRoute: Boolean = false,
    val isNoiseCancellationEnabled: Boolean = true,
    val isRecording: Boolean = false,
    val recordingSeconds: Int = 0,
    val recordingStandby: Boolean = false,
    val recordingAudioLevel: Float = 0f,
    val recordingSourceLabel: String = "",
    val isRecordingSilencedByOs: Boolean = false,
    val isMinimized: Boolean = false,
    val showFloatingOverlay: Boolean = false,
    val isKeypadVisible: Boolean = false,
    val isRingerMuted: Boolean = false,
    val dtmfEntered: String = "",
    val statusDetail: String = "",
    val networkQuality: CallNetworkQuality = CallNetworkQuality(),
    val conference: CallConferenceState = CallConferenceState()
) {
    val isActive: Boolean
        get() = phase != CallPhase.IDLE

    val title: String
        get() = displayName.ifBlank { remoteNumber.ifBlank { "Unknown" } }

    /**
     * Distinct Caller ID name (online lookup, SIP display header, or carrier CNAP) shown alongside
     * a saved contact's primary title across call screens, floating overlays, and notifications.
     */
    val secondaryCallerIdName: String
        get() = com.clros.data.ExactContactLookup.resolveSecondaryCallerIdName(
            savedContactName = displayName,
            isCallerIdPrimary = isCallerIdName,
            candidateCallerIdName = callerIdName,
            remoteNumber = remoteNumber
        )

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

/**
 * Pure presentation & multi-call policy governing full-screen CallActivity vs. floating overlay
 * visibility and preventing simultaneous outgoing calls while any call is already running.
 */
object CallOverlayPresentationPolicy {

    data class CallDisplayFlags(
        val isMinimized: Boolean,
        val showFloatingOverlay: Boolean
    )

    /** Incoming call: screen ON & unlocked -> floating overlay; screen OFF or locked -> full screen. */
    fun onIncomingCallArrived(isDeviceLockedOrScreenOff: Boolean): CallDisplayFlags {
        return if (isDeviceLockedOrScreenOff) {
            CallDisplayFlags(isMinimized = false, showFloatingOverlay = false)
        } else {
            CallDisplayFlags(isMinimized = true, showFloatingOverlay = true)
        }
    }

    /** Dialed (outgoing) call always opens full-screen Active Call with NO floating overlay. */
    fun onOutgoingCallStarted(): CallDisplayFlags {
        return CallDisplayFlags(isMinimized = false, showFloatingOverlay = false)
    }

    /** Answering preserves current mode (answering from floating overlay keeps it on top). */
    fun onIncomingCallAnswered(current: CallUiState): CallDisplayFlags {
        return CallDisplayFlags(
            isMinimized = current.isMinimized,
            showFloatingOverlay = current.showFloatingOverlay
        )
    }

    /** Tapping overlay, persistent notification, or in-app bar opens full screen and hides overlay. */
    fun onExpandFullScreen(): CallDisplayFlags {
        return CallDisplayFlags(isMinimized = false, showFloatingOverlay = false)
    }

    /** Pressing Back / Home from CallActivity returns to previous screen with NO floating overlay. */
    fun onNavigateBackFromCallScreen(): CallDisplayFlags {
        return CallDisplayFlags(isMinimized = true, showFloatingOverlay = false)
    }

    /** Tapping the Active Call top-left Minimize pill button explicitly opens the floating overlay. */
    fun onMinimizeButtonClicked(): CallDisplayFlags {
        return CallDisplayFlags(isMinimized = true, showFloatingOverlay = true)
    }

    /** Swiping up the floating overlay hides ONLY the overlay; call remains active in background. */
    fun onOverlaySwipedUp(): CallDisplayFlags {
        return CallDisplayFlags(isMinimized = true, showFloatingOverlay = false)
    }

    /** Unified gate deciding whether the floating overlay window should be attached right now. */
    fun shouldDisplayFloatingOverlay(
        call: CallUiState,
        systemOverlayGranted: Boolean,
        userOptedIn: Boolean,
        popupDismissed: Boolean,
        isDeviceLockedOrScreenOff: Boolean
    ): Boolean {
        return systemOverlayGranted &&
            userOptedIn &&
            !popupDismissed &&
            call.isActive &&
            call.isMinimized &&
            call.showFloatingOverlay &&
            !isDeviceLockedOrScreenOff
    }

    /** Multi-call prevention: blocks dialing another call whenever any SIM or SIP call is running. */
    fun canPlaceOutgoingCall(
        hasActiveSimCall: Boolean,
        hasActiveSipCall: Boolean
    ): Boolean = !hasActiveSimCall && !hasActiveSipCall
}

data class CompletedCallEvent(
    val number: String,
    val displayName: String?,
    val accountSlot: Int,
    val accountLabel: String,
    val isIncoming: Boolean,
    val wasConnected: Boolean,
    val wasDeclined: Boolean = false,
    val durationSeconds: Int,
    val ringDurationSeconds: Int = 0,
    val endReason: String
)

/**
 * Represents a configurable SIP audio codec entry (ordered by SDP negotiation priority).
 */
data class SipAudioCodecItem(
    val mimeType: String,
    val clockRate: Int,
    val channels: Int = 1,
    val enabled: Boolean = true
) {
    val id: String
        get() = "${mimeType.trim().uppercase()}_${clockRate}_$channels"

    val displayName: String
        get() = when (mimeType.trim().uppercase()) {
            "OPUS" -> "Opus"
            "PCMU" -> "PCMU (G.711u)"
            "PCMA" -> "PCMA (G.711a)"
            "G722" -> "G.722 (HD)"
            "G729" -> "G.729"
            "GSM" -> "GSM"
            "SPEEX" -> "Speex"
            "ILBC" -> "iLBC"
            "AMR" -> "AMR-NB"
            "AMR-WB" -> "AMR-WB"
            else -> mimeType.trim()
        }

    val rateSummary: String
        get() {
            val khz = if (clockRate % 1000 == 0) {
                "${clockRate / 1000} kHz"
            } else {
                String.format(java.util.Locale.US, "%.1f kHz", clockRate / 1000.0)
            }
            val ch = if (channels > 1) "Stereo" else "Mono"
            return "$khz • $ch"
        }

    val qualityHint: String
        get() = when (mimeType.trim().uppercase()) {
            "OPUS" -> "Adaptive wideband voice"
            "G722" -> "HD wideband voice"
            "PCMU", "PCMA" -> "Universal PSTN compatibility"
            "G729" -> "Low bandwidth • 8 kbps"
            "GSM" -> "Legacy mobile low bandwidth"
            "SPEEX" -> "Flexible VoIP voice"
            else -> "Standard SIP audio"
        }
}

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

fun parseSipPort(rawPort: String, transport: SipTransportProtocol = SipTransportProtocol.UDP): Int? {
    val trimmed = rawPort.trim()
    if (trimmed.isEmpty()) return transport.defaultPort
    val parsed = trimmed.toIntOrNull() ?: return null
    return parsed.takeIf { it in 1..65535 }
}

fun isValidOutboundProxy(proxy: String): Boolean {
    val trimmed = proxy.trim()
    if (trimmed.isEmpty()) return true
    if (trimmed.any { it.isWhitespace() }) return false
    val stripped = trimmed
        .removePrefix("sip:")
        .removePrefix("sips:")
        .substringBefore(";")
    return stripped.length >= 3
}

/**
 * Generates tap-to-fill display name suggestions combining:
 * 1. Provider names detected from a complete 11-digit Bangladesh SIP username (e.g., `09649******`
 *    -> `AmarIP`, `BanglaCall`; `09647******` -> `Weblink`; and other `096XX` operators), and
 * 2. Previously entered account display names (e.g., if "Office" exists, suggests "Office 2").
 */
fun buildDisplayNameSuggestions(
    existingAccounts: List<SipAccountConfig>,
    historyNames: List<String> = emptyList(),
    query: String = "",
    username: String = ""
): List<String> {
    val providerSuggestions = com.clros.data.BangladeshNumberUtils.suggestSipOperatorDisplayNames(username)
    if (providerSuggestions.isEmpty() && existingAccounts.isEmpty() && historyNames.isEmpty()) {
        return emptyList()
    }
    val existingLower = existingAccounts.map { it.displayName.trim().lowercase() }.toSet()
    val suggestions = LinkedHashSet<String>()
    val seenLower = HashSet<String>()
    val trailingNumRegex = Regex("^(.*?)(\\s*\\d+)$")

    fun addUnique(rawCandidate: String) {
        val clean = rawCandidate.trim().take(18)
        if (clean.isNotEmpty() && seenLower.add(clean.lowercase())) {
            suggestions.add(clean)
        }
    }

    // 1. Always surface 11-digit SIP operator name suggestions first (even on the 1st account)
    providerSuggestions.forEach { addUnique(it) }

    // 2. Suggest next numbered increment from the most recently added accounts
    existingAccounts.asReversed().forEach { acc ->
        val raw = acc.displayName.trim()
        if (raw.isEmpty() || raw.all { it.isDigit() }) return@forEach
        val match = trailingNumRegex.matchEntire(raw)
        val base = (match?.groupValues?.get(1) ?: raw).trim()
        if (base.isNotEmpty()) {
            var nextNum = (match?.groupValues?.get(2)?.trim()?.toIntOrNull() ?: 1) + 1
            while (nextNum <= 9) {
                val candidate = "$base $nextNum".take(18)
                if (candidate.lowercase() !in existingLower) {
                    addUnique(candidate)
                    break
                }
                nextNum++
            }
        }
    }

    // 3. Include distinct previously used names
    (existingAccounts.asReversed().map { it.displayName.trim() } + historyNames.map { it.trim() })
        .filter { it.isNotEmpty() && !it.all { ch -> ch.isDigit() } }
        .forEach { name -> addUnique(name) }

    val q = query.trim()
    val filtered = if (q.isEmpty()) {
        suggestions.toList()
    } else {
        suggestions.filter {
            (it in providerSuggestions) ||
                (it.contains(q, ignoreCase = true) && !it.equals(q, ignoreCase = true))
        }.ifEmpty { suggestions.toList() }
    }
    return filtered.take(6)
}

/**
 * Generates tap-to-fill server suggestions (domain + port + transport + outbound proxy) combining:
 * 1. Provider server addresses detected from AmarIP (`09649`), Weblink (`09647`), or KS Network (`09652`) usernames, and
 * 2. Previously configured accounts and remembered server history.
 */
fun buildServerSuggestions(
    existingAccounts: List<SipAccountConfig>,
    historyServers: List<SipServerSuggestion> = emptyList(),
    query: String = "",
    username: String = ""
): List<SipServerSuggestion> {
    val providerHosts = com.clros.data.BangladeshNumberUtils.suggestSipServerAddresses(username)
    if (providerHosts.isEmpty() && existingAccounts.isEmpty() && historyServers.isEmpty()) return emptyList()
    val seen = LinkedHashMap<String, SipServerSuggestion>()
    val providerKeys = HashSet<String>()

    // 1. Always surface AmarIP / Weblink / KS Network server suggestions first (even on the 1st account)
    providerHosts.forEach { rawHost ->
        val host = rawHost.trim()
        if (host.isNotEmpty()) {
            val port = SipTransportProtocol.UDP.defaultPort
            val key = "${host.lowercase()}:$port:${SipTransportProtocol.UDP.name}:"
            providerKeys.add(key)
            seen.putIfAbsent(
                key,
                SipServerSuggestion(
                    serverDomain = host,
                    serverPort = port,
                    transport = SipTransportProtocol.UDP,
                    outboundProxy = ""
                )
            )
        }
    }

    existingAccounts.asReversed().forEach { acc ->
        val host = acc.serverDomain.trim()
        if (host.isNotEmpty()) {
            val port = acc.effectivePort
            val key = "${host.lowercase()}:$port:${acc.transport.name}:${acc.outboundProxy.trim().lowercase()}"
            seen.putIfAbsent(
                key,
                SipServerSuggestion(
                    serverDomain = host,
                    serverPort = port,
                    transport = acc.transport,
                    outboundProxy = acc.outboundProxy.trim()
                )
            )
        }
    }
    historyServers.forEach { item ->
        val host = item.serverDomain.trim()
        if (host.isNotEmpty()) {
            val port = item.serverPort.takeIf { it in 1..65535 } ?: item.transport.defaultPort
            val key = "${host.lowercase()}:$port:${item.transport.name}:${item.outboundProxy.trim().lowercase()}"
            seen.putIfAbsent(key, item.copy(serverDomain = host, serverPort = port, outboundProxy = item.outboundProxy.trim()))
        }
    }
    val allEntries = seen.entries.toList()
    val q = query.trim()
    val filtered = if (q.isEmpty()) {
        allEntries.map { it.value }
    } else {
        allEntries.filter { (key, item) ->
            key in providerKeys || item.serverDomain.contains(q, ignoreCase = true)
        }.map { it.value }.ifEmpty { allEntries.map { it.value } }
    }
    return filtered.take(6)
}

const val MAX_SIP_ACCOUNTS = 5
val SIP_PROVIDER_NAME: String = com.clros.BuildConfig.SIP_PROVIDER_NAME
val SIP_DEFAULT_DOMAIN: String = com.clros.BuildConfig.SIP_DEFAULT_DOMAIN
val SIP_DEFAULT_PORT: Int = com.clros.BuildConfig.SIP_DEFAULT_PORT
