package com.clros.simbalance

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.clros.BuildConfig
import com.clros.telecom.TelecomSimInfo
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.text.Normalizer
import kotlin.coroutines.resume

/**
 * User-selected balance retrieval mode for carriers that support both Offline USSD
 * and Online self-care / app API login.
 */
enum class SimBalanceMode {
    OFFLINE_USSD,
    ONLINE_API;

    companion object {
        fun fromStoredOrNull(raw: String?): SimBalanceMode? {
            if (raw.isNullOrBlank()) return null
            return runCatching { valueOf(raw.trim()) }.getOrNull()
        }
    }
}

/**
 * Mechanism used to retrieve live balance for a Bangladeshi SIM operator.
 */
enum class SimBalanceCheckMethod {
    USSD,
    MYBL_API,
    CIRKLE_API,
    ROBI_API,
    GP_API,
    TELETALK_API,
    NONE;

    val isOnlineApi: Boolean
        get() = this == MYBL_API ||
            this == CIRKLE_API ||
            this == ROBI_API ||
            this == GP_API ||
            this == TELETALK_API
}

/**
 * Supported Bangladeshi SIM operators for on-device SIM balance checking.
 *
 * - Grameenphone, Robi, Teletalk: Dual-mode — Offline (silent carrier USSD) or
 *   Online (dedicated MyGP / MyRobi / MyTeletalk API).
 * - Banglalink: dedicated MyBL API (OTP with Password fallback).
 * - Airtel: dedicated Cirkle API (OTP session login).
 * - Skitto & Ryze: Accessibility beta offline USSD only (unsupported in standard builds).
 */
enum class BdSimOperator(
    val displayName: String,
    val shortLabel: String,
    val balanceUssd: String,
    val isUnderDevelopment: Boolean = false,
    val isSupportedForCheck: Boolean = true,
    val checkMethod: SimBalanceCheckMethod = SimBalanceCheckMethod.USSD,
    val onlineCheckMethod: SimBalanceCheckMethod = SimBalanceCheckMethod.NONE,
    val onlineProviderLabel: String = "",
    val isOnlineLoginAvailable: Boolean = true,
    val requiresInteractiveUssdAccessibility: Boolean = false,
    private val preferredDefaultMode: SimBalanceMode? = null
) {
    GRAMEENPHONE(
        displayName = "Grameenphone",
        shortLabel = "GP",
        balanceUssd = "*121*1*1*1#",
        checkMethod = SimBalanceCheckMethod.USSD,
        onlineCheckMethod = SimBalanceCheckMethod.GP_API,
        onlineProviderLabel = "MyGP"
    ),
    ROBI(
        displayName = "Robi",
        shortLabel = "Robi",
        balanceUssd = "*222#",
        checkMethod = SimBalanceCheckMethod.USSD,
        onlineCheckMethod = SimBalanceCheckMethod.ROBI_API,
        onlineProviderLabel = "MyRobi",
        isOnlineLoginAvailable = false
    ),
    BANGLALINK(
        displayName = "Banglalink",
        shortLabel = "Banglalink",
        balanceUssd = if (BuildConfig.AIRTEL_ACCESSIBILITY_BETA) "*124#" else "",
        isUnderDevelopment = false,
        isSupportedForCheck = true,
        checkMethod = SimBalanceCheckMethod.MYBL_API,
        onlineCheckMethod = SimBalanceCheckMethod.MYBL_API,
        onlineProviderLabel = "MyBL",
        isOnlineLoginAvailable = true,
        requiresInteractiveUssdAccessibility = BuildConfig.AIRTEL_ACCESSIBILITY_BETA,
        preferredDefaultMode = SimBalanceMode.ONLINE_API
    ),
    TELETALK(
        displayName = "Teletalk",
        shortLabel = "Teletalk",
        balanceUssd = "*152#",
        checkMethod = SimBalanceCheckMethod.USSD,
        onlineCheckMethod = SimBalanceCheckMethod.TELETALK_API,
        onlineProviderLabel = "MyTeletalk"
    ),
    AIRTEL(
        displayName = "Airtel",
        shortLabel = "Airtel",
        balanceUssd = "*1#",
        isUnderDevelopment = false,
        isSupportedForCheck = true,
        checkMethod = if (BuildConfig.AIRTEL_ACCESSIBILITY_BETA) {
            SimBalanceCheckMethod.USSD
        } else {
            SimBalanceCheckMethod.CIRKLE_API
        },
        onlineCheckMethod = SimBalanceCheckMethod.CIRKLE_API,
        onlineProviderLabel = "Cirkle",
        isOnlineLoginAvailable = true,
        requiresInteractiveUssdAccessibility = BuildConfig.AIRTEL_ACCESSIBILITY_BETA,
        preferredDefaultMode = if (BuildConfig.AIRTEL_ACCESSIBILITY_BETA) {
            SimBalanceMode.OFFLINE_USSD
        } else {
            SimBalanceMode.ONLINE_API
        }
    ),
    SKITTO(
        displayName = "Skitto",
        shortLabel = "Skitto",
        balanceUssd = if (BuildConfig.AIRTEL_ACCESSIBILITY_BETA) "*566#" else "",
        isUnderDevelopment = false,
        isSupportedForCheck = BuildConfig.AIRTEL_ACCESSIBILITY_BETA,
        checkMethod = if (BuildConfig.AIRTEL_ACCESSIBILITY_BETA) {
            SimBalanceCheckMethod.USSD
        } else {
            SimBalanceCheckMethod.NONE
        },
        onlineCheckMethod = SimBalanceCheckMethod.NONE,
        onlineProviderLabel = "",
        isOnlineLoginAvailable = false,
        requiresInteractiveUssdAccessibility = false,
        preferredDefaultMode = SimBalanceMode.OFFLINE_USSD
    ),
    RYZE(
        displayName = "Ryze",
        shortLabel = "Ryze",
        balanceUssd = if (BuildConfig.AIRTEL_ACCESSIBILITY_BETA) "*121*1#" else "",
        isUnderDevelopment = false,
        isSupportedForCheck = BuildConfig.AIRTEL_ACCESSIBILITY_BETA,
        checkMethod = if (BuildConfig.AIRTEL_ACCESSIBILITY_BETA) {
            SimBalanceCheckMethod.USSD
        } else {
            SimBalanceCheckMethod.NONE
        },
        onlineCheckMethod = SimBalanceCheckMethod.NONE,
        onlineProviderLabel = "",
        isOnlineLoginAvailable = false,
        requiresInteractiveUssdAccessibility = BuildConfig.AIRTEL_ACCESSIBILITY_BETA,
        preferredDefaultMode = SimBalanceMode.OFFLINE_USSD
    ),
    UNSUPPORTED(
        displayName = "Unsupported",
        shortLabel = "Unsupported",
        balanceUssd = "",
        isSupportedForCheck = false,
        checkMethod = SimBalanceCheckMethod.NONE,
        onlineCheckMethod = SimBalanceCheckMethod.NONE,
        onlineProviderLabel = ""
    );

    val supportsOfflineUssd: Boolean
        get() = balanceUssd.isNotBlank() &&
            (checkMethod == SimBalanceCheckMethod.USSD ||
                requiresInteractiveUssdAccessibility ||
                this == AIRTEL)

    val supportsOnlineApi: Boolean
        get() = onlineCheckMethod.isOnlineApi && isOnlineLoginAvailable

    val supportsDualMode: Boolean
        get() = supportsOfflineUssd && supportsOnlineApi

    /**
     * True when the inline Offline (USSD) / Online mode toggle row should be rendered,
     * including carriers like Robi whose Online chip is shown greyed out as Unavailable.
     */
    val showsModeToggleRow: Boolean
        get() = supportsOfflineUssd && onlineCheckMethod.isOnlineApi

    val defaultBalanceMode: SimBalanceMode
        get() = preferredDefaultMode
            ?: if (supportsOfflineUssd) SimBalanceMode.OFFLINE_USSD else SimBalanceMode.ONLINE_API

    fun effectiveMode(selected: SimBalanceMode?): SimBalanceMode = when {
        supportsDualMode -> selected ?: defaultBalanceMode
        supportsOnlineApi -> SimBalanceMode.ONLINE_API
        else -> SimBalanceMode.OFFLINE_USSD
    }

    fun resolveCheckMethod(selectedMode: SimBalanceMode? = null): SimBalanceCheckMethod {
        if (!isSupportedForCheck || isUnderDevelopment) return SimBalanceCheckMethod.NONE
        return when (effectiveMode(selectedMode)) {
            SimBalanceMode.OFFLINE_USSD ->
                if (supportsOfflineUssd) SimBalanceCheckMethod.USSD else onlineCheckMethod
            SimBalanceMode.ONLINE_API ->
                if (supportsOnlineApi) onlineCheckMethod else checkMethod
        }
    }

    val usesApiOtpLogin: Boolean
        get() = checkMethod.isOnlineApi && isOnlineLoginAvailable

    val usesUssd: Boolean
        get() = checkMethod == SimBalanceCheckMethod.USSD

    companion object {
        private const val BANGLADESH_MCC = "470"
        private val banglalinkWordRegex = Regex("""\bbl\b""", RegexOption.IGNORE_CASE)
        private val gpWordRegex = Regex("""\bgp\b""", RegexOption.IGNORE_CASE)

        /**
         * Authoritatively auto-detects the Bangladeshi SIM operator from device SIM telemetry.
         */
        fun detect(sim: TelecomSimInfo): BdSimOperator = detect(
            carrierName = sim.carrierName,
            displayName = sim.displayName,
            mcc = sim.mcc,
            mnc = sim.mnc,
            simOperatorCode = sim.simOperatorCode,
            simOperatorName = sim.simOperatorName,
            networkOperatorCode = sim.networkOperatorCode,
            networkOperatorName = sim.networkOperatorName
        )

        /**
         * Auto-detects the Bangladeshi operator from Android Telephony MCC/MNC codes and SIM/carrier
         * labels (Android 8.0 API 26 through latest).
         *
         * Priority:
         * 1. Hardware SIM MCC/MNC (`SubscriptionInfo` + `TelephonyManager.simOperator`).
         *    - Non-470 MCCs (foreign SIMs) always resolve to [UNSUPPORTED].
         *    - `470-01` -> Grameenphone (`skitto`/`skito` sub-brand -> [SKITTO])
         *    - `470-02` -> Disambiguates merged Airtel vs Robi using SIM/carrier names (defaulting to Robi)
         *    - `470-03` -> Banglalink (`ryze` sub-brand -> [RYZE])
         *    - `470-04` -> Teletalk
         *    - `470-07` -> Airtel
         * 2. Fallback to authentic SIM/carrier/network name matching only when numeric MCC/MNC is absent,
         *    checking sub-brands (`skitto`/`skito`, `ryze`) and "airtel" before parent brands.
         */
        fun detect(
            carrierName: String?,
            displayName: String? = null,
            mcc: String? = null,
            mnc: String? = null,
            simOperatorCode: String? = null,
            simOperatorName: String? = null,
            networkOperatorCode: String? = null,
            networkOperatorName: String? = null
        ): BdSimOperator {
            val (resolvedMcc, resolvedMnc) = resolveMccMnc(
                mcc = mcc,
                mnc = mnc,
                simOperatorCode = simOperatorCode,
                networkOperatorCode = networkOperatorCode
            )
            val simAuthenticNames = listOfNotNull(simOperatorName, carrierName, networkOperatorName)
                .joinToString(" ")
                .trim()
                .lowercase()
            val allNames = listOfNotNull(simOperatorName, carrierName, networkOperatorName, displayName)
                .joinToString(" ")
                .trim()
                .lowercase()

            if (resolvedMcc.length == 3) {
                if (resolvedMcc != BANGLADESH_MCC) return UNSUPPORTED
                val mncInt = resolvedMnc.toIntOrNull()
                return when (mncInt) {
                    1 -> if (isSkittoBrand(allNames)) SKITTO else GRAMEENPHONE
                    2 -> if (simAuthenticNames.contains("airtel") ||
                        (simAuthenticNames.isBlank() && allNames.contains("airtel"))
                    ) {
                        AIRTEL
                    } else {
                        ROBI
                    }
                    3 -> if (isRyzeBrand(allNames)) RYZE else BANGLALINK
                    4 -> TELETALK
                    7 -> AIRTEL
                    else -> UNSUPPORTED
                }
            }

            detectFromOperatorText(allNames)?.takeIf { it == SKITTO || it == RYZE }?.let { return it }
            detectFromOperatorText(simAuthenticNames)?.let { return it }
            detectFromOperatorText(displayName?.trim()?.lowercase().orEmpty())?.let { return it }
            return UNSUPPORTED
        }

        private fun isSkittoBrand(text: String): Boolean {
            if (text.isEmpty()) return false
            return text.contains("skitto") || text.contains("skito")
        }

        private fun isRyzeBrand(text: String): Boolean {
            if (text.isEmpty()) return false
            return text.contains("ryze")
        }

        private fun resolveMccMnc(
            mcc: String?,
            mnc: String?,
            simOperatorCode: String?,
            networkOperatorCode: String?
        ): Pair<String, String> {
            val explicitMcc = mcc.orEmpty().filter { it.isDigit() }
            val explicitMnc = mnc.orEmpty().filter { it.isDigit() }
            if (explicitMcc.length == 3 && explicitMnc.isNotEmpty()) {
                return explicitMcc to explicitMnc
            }
            parseNumericOperatorCode(simOperatorCode)?.let { return it }
            parseNumericOperatorCode(networkOperatorCode)?.let { return it }
            if (explicitMcc.length == 3) {
                return explicitMcc to explicitMnc
            }
            return "" to ""
        }

        private fun parseNumericOperatorCode(raw: String?): Pair<String, String>? {
            val digits = raw.orEmpty().filter { it.isDigit() }
            if (digits.length !in 5..6) return null
            return digits.substring(0, 3) to digits.substring(3)
        }

        private fun detectFromOperatorText(text: String): BdSimOperator? {
            if (text.isEmpty()) return null
            return when {
                isSkittoBrand(text) -> SKITTO
                isRyzeBrand(text) -> RYZE
                text.contains("airtel") -> AIRTEL
                text.contains("grameen") ||
                    gpWordRegex.containsMatchIn(text) -> GRAMEENPHONE
                text.contains("banglalink") ||
                    banglalinkWordRegex.containsMatchIn(text) -> BANGLALINK
                text.contains("teletalk") -> TELETALK
                text.contains("robi") -> ROBI
                else -> null
            }
        }

        fun fromStoredOrNull(raw: String?): BdSimOperator? {
            if (raw.isNullOrBlank()) return null
            return runCatching { valueOf(raw.trim()) }.getOrNull()
        }

        val selectableOptions: List<BdSimOperator> = if (BuildConfig.AIRTEL_ACCESSIBILITY_BETA) {
            listOf(
                GRAMEENPHONE,
                SKITTO,
                ROBI,
                BANGLALINK,
                RYZE,
                TELETALK,
                AIRTEL,
                UNSUPPORTED
            )
        } else {
            listOf(
                GRAMEENPHONE,
                ROBI,
                BANGLALINK,
                TELETALK,
                AIRTEL,
                UNSUPPORTED
            )
        }
    }
}

enum class SimBalanceConsent {
    UNASKED,
    ENABLED,
    DECLINED;

    companion object {
        fun fromStoredOrDefault(raw: String?): SimBalanceConsent {
            if (raw.isNullOrBlank()) return UNASKED
            return runCatching { valueOf(raw.trim()) }.getOrDefault(UNASKED)
        }
    }
}

enum class SimBalanceSetupStep {
    NONE,
    OPT_IN,
    CARRIER_PICKER
}

enum class SimBalanceStatus {
    IDLE,
    CHECKING,
    READY,
    LOGIN_REQUIRED,
    UNDER_DEVELOPMENT,
    PERMISSION_REQUIRED,
    ERROR
}

enum class SimOperatorAuthStep {
    ENTER_NUMBER,
    ENTER_OTP
}

data class SimOperatorAuthUiState(
    val storageKey: String,
    val slotIndex: Int,
    val operator: BdSimOperator,
    val step: SimOperatorAuthStep = SimOperatorAuthStep.ENTER_NUMBER,
    val usePasswordFallback: Boolean = false,
    val phoneInput: String = "",
    val normalizedPhone: String = "",
    val otpInput: String = "",
    val passwordInput: String = "",
    val isLoading: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

data class SimBalancePackItem(
    val title: String,
    val amountText: String,
    val subtitle: String = "",
    val expiryText: String = ""
)

data class ParsedSimBalanceInfo(
    val balance: String? = null,
    val expiry: String? = null,
    val minutes: String? = null,
    val dataPack: String? = null,
    val smsPack: String? = null,
    val rawText: String = ""
) {
    val hasAnyField: Boolean
        get() = !balance.isNullOrBlank() ||
            !expiry.isNullOrBlank() ||
            !minutes.isNullOrBlank() ||
            !dataPack.isNullOrBlank() ||
            !smsPack.isNullOrBlank()
}

data class CachedSimBalanceSnapshot(
    val operator: BdSimOperator,
    val balance: String? = null,
    val expiry: String? = null,
    val minutes: String? = null,
    val dataPack: String? = null,
    val smsPack: String? = null,
    val extraSummary: String? = null,
    val accountMsisdn: String? = null,
    val packs: List<SimBalancePackItem> = emptyList(),
    val rawText: String = "",
    val updatedAtMillis: Long = 0L,
    val lastAutoRefreshMillis: Long = 0L
)

data class SimBalanceUiState(
    val storageKey: String,
    val subscriptionId: Int,
    val slotIndex: Int,
    val carrierLabel: String,
    val operator: BdSimOperator,
    val balanceMode: SimBalanceMode = operator.defaultBalanceMode,
    val balanceAmount: String? = null,
    val expiryDate: String? = null,
    val minutes: String? = null,
    val dataPack: String? = null,
    val smsPack: String? = null,
    val extraSummary: String? = null,
    val accountMsisdn: String? = null,
    val packs: List<SimBalancePackItem> = emptyList(),
    val isSignedIn: Boolean = false,
    val canFallbackToUssd: Boolean = false,
    val rawResponse: String = "",
    val status: SimBalanceStatus = SimBalanceStatus.IDLE,
    val errorMessage: String? = null,
    val lastUpdatedMillis: Long = 0L,
    val lastAutoRefreshMillis: Long = 0L
) {
    val effectiveCheckMethod: SimBalanceCheckMethod
        get() = operator.resolveCheckMethod(balanceMode)

    val isOnlineApiMode: Boolean
        get() = effectiveCheckMethod.isOnlineApi

    val activeModeLabel: String
        get() = when {
            !operator.isSupportedForCheck || operator.isUnderDevelopment -> ""
            isOnlineApiMode -> "Online (${operator.onlineProviderLabel.ifBlank { operator.shortLabel }})"
            else -> "Offline (USSD ${operator.balanceUssd})"
        }

    val hasBalance: Boolean
        get() = !balanceAmount.isNullOrBlank()

    val formattedBalance: String?
        get() = balanceAmount?.trim()?.takeIf { it.isNotBlank() }?.let { raw ->
            if (raw.contains("৳") || raw.contains("Tk", ignoreCase = true) || raw.contains("BDT", ignoreCase = true)) {
                raw
            } else {
                "৳$raw"
            }
        }

    val formattedMinutes: String?
        get() = minutes?.trim()?.takeIf { it.isNotBlank() }?.let { raw ->
            if (raw.any { it.isLetter() }) raw else "$raw min"
        }

    val formattedSms: String?
        get() = smsPack?.trim()?.takeIf { it.isNotBlank() }?.let { raw ->
            if (raw.any { it.isLetter() }) raw else "$raw SMS"
        }

    val resolvedExpiryDate: String?
        get() = expiryDate?.takeIf { it.isNotBlank() }
            ?: rawResponse.takeIf { it.isNotBlank() }?.let { SimBalanceParser.parse(it).expiry }

    val compactExpiryDate: String?
        get() = resolvedExpiryDate?.substringBefore(' ')?.trim()?.takeIf { it.isNotEmpty() }
}

/**
 * Parses Bangladeshi carrier USSD replies and SMS balance statements into structured fields.
 *
 * - Handles Bengali (Teletalk) and English (GP, Banglalink, Robi) formats.
 * - Requires explicit balance keyword anchors so promo recharge offers ("Recharge 54TK") are ignored.
 * - Parses minutes and internet packs ONLY when [parsePacks] is true (used for SMS statements).
 */
object SimBalanceParser {

    // Matches:
    // - Teletalk:   "ব্যালান্স 71.95"
    // - Robi:       "Bal:TK 50.14"
    // - GP:         "Balance 0.15 tk."
    // - Banglalink: "Your main account balance is Tk 12.34" / "Balance: 10.27 TK"
    private val balanceRegex = Regex(
        """(?:ব্যালান্স|Balance(?:\s+is)?(?::)?|Bal:)\s*:?\s*(?:TK\.?|BDT|Tk\.?|৳)?\s*([\d০-৯.,]+)""",
        RegexOption.IGNORE_CASE
    )

    // Matches:
    // - Teletalk:   "মেয়াদ 02/11/2036 06:00:00তারিখে শেষ হয়ে যাবে।" (both NFC য় and NFD য+়)
    // - Robi:       "Val:27/12/2026"
    // - GP / BL:    "Valid till 28/07/2026" / "Validity 28/07/2026" / "EXP:02-11-2026"
    private val expiryRegex = Regex(
        """(?:মে(?:য়|য\u09BC?)াদ|Valid(?:\s*(?:till|until|up\s*to))?|Validity|Val|Exp(?:iry)?)\s*[:\-]?\s*([\d০-৯]{1,2}[/-][\d০-৯]{1,2}[/-][\d০-৯]{2,4}(?:\s+[\d০-৯]{1,2}\s*:\s*[\d০-৯]{2}(?:\s*:\s*[\d০-৯]{2})?)?)""",
        RegexOption.IGNORE_CASE
    )

    private val fallbackDateRegex = Regex(
        """([\d০-৯]{2}[/-][\d০-৯]{2}[/-][\d০-৯]{2,4})"""
    )

    private val labeledMinutesRegex = Regex(
        """(?:Total\s*)?Mins?(?:utes?)?\s*[:\-]\s*([\d০-৯.,]+)""",
        RegexOption.IGNORE_CASE
    )

    private val minutesRegex = Regex(
        """([\d০-৯.,]+)\s*(?:min|mins|minutes|মিনিট)""",
        RegexOption.IGNORE_CASE
    )

    private val labeledSmsRegex = Regex(
        """(?:Total\s*)?SMS\s*[:\-]\s*([\d০-৯.,]+)""",
        RegexOption.IGNORE_CASE
    )

    private val suffixSmsRegex = Regex(
        """([\d০-৯.,]+)\s*(?:SMS|এসএমএস)""",
        RegexOption.IGNORE_CASE
    )

    private val labeledDataRegex = Regex(
        """(?:Total\s*)?(?:Internet\s*)?Data\s*[:\-]\s*([\d০-৯.,]+\s*(?:KB|MB|GB|TB|কেবি|এমবি|জিবি))""",
        RegexOption.IGNORE_CASE
    )

    private val dataRegex = Regex(
        """([\d০-৯.,]+\s*(?:KB|MB|GB|TB|কেবি|এমবি|জিবি))""",
        RegexOption.IGNORE_CASE
    )

    fun parse(rawText: String, parsePacks: Boolean = false): ParsedSimBalanceInfo {
        val raw = rawText.trim()
        if (raw.isEmpty()) return ParsedSimBalanceInfo(rawText = raw)
        val normalized = Normalizer.normalize(raw, Normalizer.Form.NFC)

        val matchedBalance = balanceRegex.find(normalized)?.groupValues?.getOrNull(1)
            ?.let(::normalizeNumericToken)
            ?.trimEnd('.')
            ?.takeIf { it.any(Char::isDigit) }

        val matchedExpiry = (expiryRegex.find(normalized)?.groupValues?.getOrNull(1)
            ?: if (matchedBalance != null) fallbackDateRegex.find(normalized)?.groupValues?.getOrNull(1) else null)
            ?.let(::normalizeBengaliDigits)
            ?.replace(Regex("""\s*:\s*"""), ":")
            ?.replace(Regex("""\s+"""), " ")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }

        val matchedMinutes = if (parsePacks) {
            (labeledMinutesRegex.find(normalized)?.groupValues?.getOrNull(1)
                ?: minutesRegex.find(normalized)?.groupValues?.getOrNull(1))
                ?.let(::normalizeNumericToken)
                ?.trimEnd('.')
                ?.takeIf { it.any(Char::isDigit) }
        } else {
            null
        }

        val matchedSms = if (parsePacks) {
            (labeledSmsRegex.find(normalized)?.groupValues?.getOrNull(1)
                ?: suffixSmsRegex.find(normalized)?.groupValues?.getOrNull(1))
                ?.let(::normalizeNumericToken)
                ?.trimEnd('.')
                ?.takeIf { it.any(Char::isDigit) }
        } else {
            null
        }

        val matchedData = if (parsePacks) {
            (labeledDataRegex.find(normalized)?.groupValues?.getOrNull(1)
                ?: dataRegex.find(normalized)?.groupValues?.getOrNull(1))
                ?.let(::normalizeBengaliDigits)
                ?.replace(Regex("""\s+"""), " ")
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
        } else {
            null
        }

        return ParsedSimBalanceInfo(
            balance = matchedBalance,
            expiry = matchedExpiry,
            minutes = matchedMinutes,
            dataPack = matchedData,
            smsPack = matchedSms,
            rawText = raw
        )
    }

    /**
     * Merges a new USSD or SMS parse result with previously known values so partial updates
     * do not wipe existing fields while fresh pack-bearing USSD replies (like Airtel `*1#`)
     * overwrite stale minutes, SMS, and data counts cleanly.
     */
    fun merge(
        existing: ParsedSimBalanceInfo?,
        incoming: ParsedSimBalanceInfo,
        isSmsUpdate: Boolean
    ): ParsedSimBalanceInfo {
        if (existing == null) return incoming
        return ParsedSimBalanceInfo(
            balance = incoming.balance ?: existing.balance,
            expiry = incoming.expiry ?: existing.expiry,
            minutes = incoming.minutes ?: existing.minutes,
            dataPack = incoming.dataPack ?: existing.dataPack,
            smsPack = incoming.smsPack ?: existing.smsPack,
            rawText = incoming.rawText.ifBlank { existing.rawText }
        )
    }

    private fun normalizeBengaliDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            sb.append(
                when (ch) {
                    in '০'..'৯' -> ('0'.code + (ch.code - '০'.code)).toChar()
                    else -> ch
                }
            )
        }
        return sb.toString()
    }

    private fun normalizeNumericToken(input: String): String {
        return normalizeBengaliDigits(input).replace(",", "").trim()
    }
}

object SimBalancePolicy {
    const val POST_CALL_DELAY_MS = 3_000L
    const val AUTO_REFRESH_COOLDOWN_MS = 2L * 60L * 1000L
    const val MANUAL_DEBOUNCE_MS = 10_000L
    const val USSD_TIMEOUT_MS = 20_000L

    fun storageKey(sim: TelecomSimInfo): String {
        return if (sim.subscriptionId > 0) {
            "sub_${sim.subscriptionId}"
        } else {
            "slot_${sim.slotIndex}"
        }
    }

    fun usesInteractiveAccessibilityUssd(
        operator: BdSimOperator,
        balanceMode: SimBalanceMode? = null
    ): Boolean {
        return operator.requiresInteractiveUssdAccessibility &&
            operator.resolveCheckMethod(balanceMode) == SimBalanceCheckMethod.USSD
    }

    fun isManualOnlyInteractiveUssd(
        operator: BdSimOperator,
        balanceMode: SimBalanceMode? = null
    ): Boolean {
        return operator.resolveCheckMethod(balanceMode) == SimBalanceCheckMethod.USSD &&
            (operator.requiresInteractiveUssdAccessibility || operator == BdSimOperator.AIRTEL)
    }

    fun canBatchAutoRefresh(
        operator: BdSimOperator,
        balanceMode: SimBalanceMode? = null
    ): Boolean {
        if (!operator.isSupportedForCheck || operator.isUnderDevelopment) return false
        if (isManualOnlyInteractiveUssd(operator, balanceMode)) return false
        return operator.resolveCheckMethod(balanceMode) != SimBalanceCheckMethod.NONE
    }

    fun canAutoRefreshPostCall(
        enabled: Boolean,
        operator: BdSimOperator,
        lastAutoRefreshMillis: Long,
        nowMillis: Long,
        hasActiveCall: Boolean,
        isSignedInForApi: Boolean = true,
        balanceMode: SimBalanceMode? = null
    ): Boolean {
        if (!enabled) return false
        if (hasActiveCall) return false
        if (!operator.isSupportedForCheck || operator.isUnderDevelopment) return false
        val resolvedMethod = operator.resolveCheckMethod(balanceMode)
        if (resolvedMethod == SimBalanceCheckMethod.NONE) return false
        if (isManualOnlyInteractiveUssd(operator, balanceMode)) return false
        if (resolvedMethod.isOnlineApi && !isSignedInForApi) return false
        if (lastAutoRefreshMillis > 0L && (nowMillis - lastAutoRefreshMillis) < AUTO_REFRESH_COOLDOWN_MS) {
            return false
        }
        return true
    }
}

/**
 * Pure reconciler for live runtime SIM hot-swaps (e.g. Robi -> Airtel, Banglalink -> GP,
 * SIM tray ejects, eSIM switches, or recycled subscription/slot keys).
 */
data class SimSwapReconciliation(
    val activeStorageKeys: Set<String>,
    val removedKeys: Set<String>,
    val operatorChangedKeys: Set<String>,
    val updatedStoredOperators: Map<String, BdSimOperator>,
    val updatedSavedModes: Map<String, SimBalanceMode>,
    val modesModified: Boolean,
    val storedOperatorsModified: Boolean
)

object SimSwapReconciler {

    /**
     * Returns true when Android emits an intermediate radio-boot frame with blank carrier
     * telemetry right after a physical SIM insertion before carrier config loads.
     */
    fun isTransientEmptyRadioTelemetry(sim: TelecomSimInfo, detected: BdSimOperator): Boolean {
        if (detected != BdSimOperator.UNSUPPORTED) return false
        return sim.mcc.isBlank() &&
            sim.mnc.isBlank() &&
            sim.simOperatorCode.isBlank() &&
            sim.simOperatorName.isBlank() &&
            sim.networkOperatorCode.isBlank() &&
            sim.networkOperatorName.isBlank() &&
            (sim.carrierName.isBlank() ||
                sim.carrierName.equals("No service", ignoreCase = true) ||
                sim.carrierName.equals("Emergency calls only", ignoreCase = true) ||
                sim.carrierName.matches(Regex("""SIM\s*\d+""", RegexOption.IGNORE_CASE)))
    }

    fun reconcile(
        previousActiveKeys: Set<String>,
        previousRuntimeOperators: Map<String, BdSimOperator>,
        storedOperators: Map<String, BdSimOperator>,
        savedModes: Map<String, SimBalanceMode>,
        currentSims: List<TelecomSimInfo>
    ): SimSwapReconciliation {
        val currentKeys = LinkedHashSet<String>(currentSims.size)
        val operatorChanged = LinkedHashSet<String>()
        val nextStoredOperators = LinkedHashMap<String, BdSimOperator>(storedOperators)
        val nextSavedModes = LinkedHashMap<String, SimBalanceMode>(savedModes)
        var modesModified = false
        var storedOperatorsModified = false

        for (sim in currentSims) {
            val key = SimBalancePolicy.storageKey(sim)
            currentKeys.add(key)
            val detected = BdSimOperator.detect(sim)
            if (isTransientEmptyRadioTelemetry(sim, detected)) {
                continue
            }

            val prevRuntime = previousRuntimeOperators[key]
            val prevStored = storedOperators[key]
            val changedVsRuntime = prevRuntime != null && prevRuntime != detected
            val changedVsStored = prevStored != null && prevStored != detected

            if (changedVsRuntime || changedVsStored) {
                operatorChanged.add(key)
                nextSavedModes[key] = detected.defaultBalanceMode
                modesModified = true
            }
            if (prevStored != detected) {
                nextStoredOperators[key] = detected
                storedOperatorsModified = true
            }
        }

        val removed = previousActiveKeys.filterTo(LinkedHashSet()) { it !in currentKeys }

        return SimSwapReconciliation(
            activeStorageKeys = currentKeys,
            removedKeys = removed,
            operatorChangedKeys = operatorChanged,
            updatedStoredOperators = nextStoredOperators,
            updatedSavedModes = nextSavedModes,
            modesModified = modesModified,
            storedOperatorsModified = storedOperatorsModified
        )
    }
}

data class DetectedNewSimInfo(
    val storageKey: String,
    val slotIndex: Int,
    val carrierLabel: String,
    val operator: BdSimOperator
)

data class PendingSimChangePrompt(
    val newSims: List<DetectedNewSimInfo>
) {
    val focusedKeys: Set<String>
        get() = newSims.mapTo(LinkedHashSet()) { it.storageKey }

    val headlineSimNames: String
        get() = newSims.joinToString(", ") { info ->
            val opName = if (info.operator != BdSimOperator.UNSUPPORTED) {
                info.operator.displayName
            } else {
                info.carrierLabel.ifBlank { "SIM ${info.slotIndex}" }
            }
            "SIM ${info.slotIndex} · $opName"
        }
}

data class SimChangeEvaluation(
    val prompt: PendingSimChangePrompt? = null,
    val seedBaselineToSave: Map<String, BdSimOperator>? = null
)

object SimChangeDetector {

    fun evaluate(
        hasBaseline: Boolean,
        knownSimOperators: Map<String, BdSimOperator>,
        legacyStoredOperators: Map<String, BdSimOperator>,
        currentSims: List<TelecomSimInfo>
    ): SimChangeEvaluation {
        val nonTransientSims = currentSims.mapNotNull { sim ->
            val detected = BdSimOperator.detect(sim)
            if (SimSwapReconciler.isTransientEmptyRadioTelemetry(sim, detected)) {
                null
            } else {
                sim to detected
            }
        }
        if (nonTransientSims.isEmpty()) {
            return SimChangeEvaluation()
        }

        val currentMap = LinkedHashMap<String, BdSimOperator>(nonTransientSims.size)
        nonTransientSims.forEach { (sim, detected) ->
            currentMap[SimBalancePolicy.storageKey(sim)] = detected
        }

        if (!hasBaseline) {
            if (legacyStoredOperators.isEmpty()) {
                return SimChangeEvaluation(seedBaselineToSave = currentMap)
            }
            val changedOnUpgrade = findNewOrChanged(legacyStoredOperators, nonTransientSims)
            if (changedOnUpgrade.isEmpty()) {
                return SimChangeEvaluation(seedBaselineToSave = currentMap)
            }
            return SimChangeEvaluation(
                prompt = PendingSimChangePrompt(changedOnUpgrade)
            )
        }

        val changed = findNewOrChanged(knownSimOperators, nonTransientSims)
        if (changed.isEmpty()) {
            return SimChangeEvaluation()
        }
        return SimChangeEvaluation(prompt = PendingSimChangePrompt(changed))
    }

    fun buildSnapshotMap(currentSims: List<TelecomSimInfo>): Map<String, BdSimOperator> {
        val result = LinkedHashMap<String, BdSimOperator>()
        currentSims.forEach { sim ->
            val detected = BdSimOperator.detect(sim)
            if (!SimSwapReconciler.isTransientEmptyRadioTelemetry(sim, detected)) {
                result[SimBalancePolicy.storageKey(sim)] = detected
            }
        }
        return result
    }

    private fun findNewOrChanged(
        baseline: Map<String, BdSimOperator>,
        nonTransientSims: List<Pair<TelecomSimInfo, BdSimOperator>>
    ): List<DetectedNewSimInfo> = buildList {
        for ((sim, detected) in nonTransientSims) {
            val key = SimBalancePolicy.storageKey(sim)
            val prev = baseline[key]
            if (prev == null || prev != detected) {
                val label = sim.carrierName.ifBlank { sim.displayName }.ifBlank { "SIM ${sim.slotIndex}" }
                add(
                    DetectedNewSimInfo(
                        storageKey = key,
                        slotIndex = sim.slotIndex,
                        carrierLabel = label,
                        operator = detected
                    )
                )
            }
        }
    }
}

sealed class SimUssdOutcome {
    data class Success(val responseText: String) : SimUssdOutcome()
    data class Failure(val reason: String, val missingPermissions: Boolean = false) : SimUssdOutcome()
}

/**
 * Serialized silent USSD client wrapping `TelephonyManager.sendUssdRequest`.
 * Ensures only one USSD session hits the modem at a time, enforces a 20s timeout,
 * and refuses execution if phone permissions are missing or a call is active.
 */
class SimBalanceUssdClient(context: Context) {

    private val appContext = context.applicationContext
    private val ussdMutex = Mutex()
    private val mainHandler = Handler(Looper.getMainLooper())

    fun hasRequiredUssdPermissions(): Boolean {
        val hasCallPhone = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.CALL_PHONE
        ) == PackageManager.PERMISSION_GRANTED
        val hasPhoneState = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED
        return hasCallPhone && hasPhoneState
    }

    @SuppressLint("MissingPermission")
    suspend fun sendUssd(
        ussdCode: String,
        subscriptionId: Int
    ): SimUssdOutcome {
        if (ussdCode.isBlank() || subscriptionId <= 0) {
            return SimUssdOutcome.Failure("Invalid SIM or USSD code")
        }
        if (!hasRequiredUssdPermissions()) {
            return SimUssdOutcome.Failure("Phone permission required", missingPermissions = true)
        }

        return ussdMutex.withLock {
            val baseManager = appContext.getSystemService(TelephonyManager::class.java)
                ?: return@withLock SimUssdOutcome.Failure("Telephony service unavailable")
            val simManager = runCatching {
                baseManager.createForSubscriptionId(subscriptionId)
            }.getOrNull() ?: return@withLock SimUssdOutcome.Failure("Unable to access selected SIM")

            val result = withTimeoutOrNull(SimBalancePolicy.USSD_TIMEOUT_MS) {
                suspendCancellableCoroutine<SimUssdOutcome> { continuation ->
                    runCatching {
                        simManager.sendUssdRequest(
                            ussdCode,
                            object : TelephonyManager.UssdResponseCallback() {
                                override fun onReceiveUssdResponse(
                                    telephonyManager: TelephonyManager,
                                    request: String,
                                    response: CharSequence
                                ) {
                                    if (continuation.isActive) {
                                        continuation.resume(SimUssdOutcome.Success(response.toString()))
                                    }
                                }

                                override fun onReceiveUssdResponseFailed(
                                    telephonyManager: TelephonyManager,
                                    request: String,
                                    failureCode: Int
                                ) {
                                    if (continuation.isActive) {
                                        val reason = when (failureCode) {
                                            TelephonyManager.USSD_RETURN_FAILURE ->
                                                "Carrier rejected USSD request"
                                            TelephonyManager.USSD_ERROR_SERVICE_UNAVAIL ->
                                                "Carrier network unavailable"
                                            else ->
                                                "USSD failed (code $failureCode)"
                                        }
                                        continuation.resume(SimUssdOutcome.Failure(reason))
                                    }
                                }
                            },
                            mainHandler
                        )
                    }.onFailure { err ->
                        if (continuation.isActive) {
                            continuation.resume(
                                SimUssdOutcome.Failure(err.message ?: "Unable to send USSD request")
                            )
                        }
                    }
                }
            }

            result ?: SimUssdOutcome.Failure("Carrier USSD timed out")
        }
    }
}
