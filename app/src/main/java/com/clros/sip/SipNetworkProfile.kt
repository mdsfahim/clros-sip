package com.clros.sip

import kotlin.math.abs

/**
 * User-selectable SIP network optimization mode stored locally.
 *
 * - [AUTO]: Automatically adapts between [EffectiveSipNetworkProfile.STANDARD] and
 *   [EffectiveSipNetworkProfile.LOW_NETWORK] based on link type, Wi-Fi signal strength,
 *   estimated bandwidth, and live call telemetry (RTT, jitter, packet loss).
 * - [STANDARD]: Always keeps the user's normal codec order and baseline buffering.
 * - [LOW_NETWORK]: Always enforces the 2G / crowded Wi-Fi optimization profile.
 */
enum class SipNetworkQualityMode(val label: String) {
    AUTO("Auto"),
    STANDARD("Standard"),
    LOW_NETWORK("Low-network");

    companion object {
        fun fromNameOrDefault(raw: String?): SipNetworkQualityMode {
            if (raw.isNullOrBlank()) return AUTO
            return entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: AUTO
        }
    }
}

/**
 * Effective runtime profile currently applied to Linphone Core.
 */
enum class EffectiveSipNetworkProfile {
    STANDARD,
    LOW_NETWORK
}

/**
 * Snapshot of passive network capabilities and optional live call telemetry.
 */
data class SipNetworkSignals(
    val is2gOrSlowCellular: Boolean = false,
    val linkDownstreamKbps: Int = 0,
    val linkUpstreamKbps: Int = 0,
    val wifiRssiDbm: Int = 0,
    val rttMs: Int = 0,
    val packetLossPercent: Float = 0f,
    val jitterMs: Int = 0,
    val hasLiveStats: Boolean = false
)

/**
 * Resolved runtime profile paired with a concise human-readable reason for the UI badge.
 */
data class EffectiveSipProfileState(
    val profile: EffectiveSipNetworkProfile = EffectiveSipNetworkProfile.STANDARD,
    val reason: String = "Standard"
)

/**
 * Pure Kotlin policy engine governing automatic 2G / crowded Wi-Fi detection (with hysteresis),
 * low-bandwidth codec prioritization, Opus FEC/DTX parameters, and WMM Voice QoS DSCP markings.
 */
object SipNetworkProfilePolicy {
    const val NORMAL_JITTER_MS = 100
    const val LOW_NET_JITTER_MS = 220

    const val NORMAL_KEEP_ALIVE_MS = 25_000
    const val LOW_NET_KEEP_ALIVE_MS = 15_000

    const val NORMAL_NO_RTP_TIMEOUT_SEC = 60
    const val LOW_NET_NO_RTP_TIMEOUT_SEC = 90

    const val NORMAL_UPLOAD_PTIME = 20
    const val LOW_NET_UPLOAD_PTIME = 40

    // DiffServ QoS markings mapped to Wi-Fi WMM AC_VO (voice priority over best-effort traffic)
    const val DSCP_SIP_CS3 = 0x18 // 24
    const val DSCP_AUDIO_EF = 0x2E // 46

    const val LOW_BANDWIDTH_THRESHOLD_KBPS = 250
    const val WEAK_WIFI_RSSI_DBM = -75
    const val CONGESTED_RTT_MS = 220
    const val CONGESTED_PACKET_LOSS_PCT = 3.5f
    const val CONGESTED_JITTER_MS = 60

    const val HEALTHY_SAMPLES_TO_RECOVER = 4

    val LOW_NETWORK_CODEC_ORDER: List<String> = listOf(
        "G729",
        "GSM",
        "opus",
        "iLBC",
        "speex",
        "PCMU",
        "PCMA",
        "G722"
    )

    fun opusSendFmtp(profile: EffectiveSipNetworkProfile): String = when (profile) {
        EffectiveSipNetworkProfile.LOW_NETWORK ->
            "useinbandfec=1;usedtx=1;maxaveragebitrate=16000;ptime=40"
        EffectiveSipNetworkProfile.STANDARD ->
            "useinbandfec=1;usedtx=0;maxaveragebitrate=32000;ptime=20"
    }

    /**
     * Evaluates the effective SIP network profile and updated consecutive healthy sample counter.
     * In [SipNetworkQualityMode.AUTO], poor conditions trigger [EffectiveSipNetworkProfile.LOW_NETWORK]
     * immediately, while stepping back to [EffectiveSipNetworkProfile.STANDARD] requires
     * [HEALTHY_SAMPLES_TO_RECOVER] consecutive healthy readings to prevent mid-call flapping.
     */
    fun evaluateProfile(
        mode: SipNetworkQualityMode,
        signals: SipNetworkSignals,
        currentProfile: EffectiveSipNetworkProfile,
        consecutiveHealthySamples: Int
    ): Pair<EffectiveSipProfileState, Int> {
        return when (mode) {
            SipNetworkQualityMode.STANDARD ->
                EffectiveSipProfileState(EffectiveSipNetworkProfile.STANDARD, "Manual standard") to 0

            SipNetworkQualityMode.LOW_NETWORK ->
                EffectiveSipProfileState(EffectiveSipNetworkProfile.LOW_NETWORK, "Manual low-network") to 0

            SipNetworkQualityMode.AUTO -> {
                val triggerReason = detectLowNetworkReason(signals)
                if (triggerReason != null) {
                    EffectiveSipProfileState(EffectiveSipNetworkProfile.LOW_NETWORK, triggerReason) to 0
                } else if (currentProfile == EffectiveSipNetworkProfile.LOW_NETWORK) {
                    val nextHealthy = consecutiveHealthySamples + 1
                    if (nextHealthy >= HEALTHY_SAMPLES_TO_RECOVER) {
                        EffectiveSipProfileState(EffectiveSipNetworkProfile.STANDARD, "Auto • Good link") to 0
                    } else {
                        EffectiveSipProfileState(
                            EffectiveSipNetworkProfile.LOW_NETWORK,
                            "Stabilizing link"
                        ) to nextHealthy
                    }
                } else {
                    EffectiveSipProfileState(EffectiveSipNetworkProfile.STANDARD, "Auto • Good link") to 0
                }
            }
        }
    }

    /**
     * Reorders the user's audio codec list to prefer low-bandwidth, loss-resilient codecs
     * (`G.729` -> `GSM` -> low-bitrate `Opus` -> `iLBC` -> `Speex` -> `PCMU/PCMA`) while strictly
     * preserving which codecs the user enabled or disabled.
     */
    fun reorderCodecsForLowNetwork(userCodecs: List<SipAudioCodecItem>): List<SipAudioCodecItem> {
        if (userCodecs.isEmpty()) return userCodecs
        val sorted = userCodecs.sortedWith(
            compareBy<SipAudioCodecItem> { item -> if (item.enabled) 0 else 1 }
                .thenBy { item ->
                    val idx = LOW_NETWORK_CODEC_ORDER.indexOfFirst {
                        it.equals(item.mimeType, ignoreCase = true)
                    }
                    if (idx >= 0) idx else 100
                }
                .thenBy { item -> item.clockRate }
        )
        return sorted
    }

    fun isWeakWifiRssi(rssiDbm: Int): Boolean {
        return rssiDbm < 0 && abs(rssiDbm) >= abs(WEAK_WIFI_RSSI_DBM)
    }

    private fun detectLowNetworkReason(signals: SipNetworkSignals): String? {
        if (signals.is2gOrSlowCellular) return "2G / slow cellular"
        val lowDown = signals.linkDownstreamKbps in 1..LOW_BANDWIDTH_THRESHOLD_KBPS
        val lowUp = signals.linkUpstreamKbps in 1..LOW_BANDWIDTH_THRESHOLD_KBPS
        if (lowDown || lowUp) return "Low bandwidth link"
        if (isWeakWifiRssi(signals.wifiRssiDbm)) return "Weak Wi-Fi signal"
        if (signals.hasLiveStats) {
            if (signals.packetLossPercent >= CONGESTED_PACKET_LOSS_PCT) return "High packet loss"
            if (signals.rttMs >= CONGESTED_RTT_MS) return "High latency"
            if (signals.jitterMs >= CONGESTED_JITTER_MS) return "Crowded Wi-Fi jitter"
        }
        return null
    }
}
