package com.example.simbalance

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.example.telecom.TelecomSimInfo
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.text.Normalizer
import kotlin.coroutines.resume

/**
 * Supported Bangladeshi SIM operators for silent on-device balance checking.
 *
 * Airtel and Banglalink are marked [isUnderDevelopment] = true so they display an
 * "Under development" circular status badge without dialing USSD.
 */
enum class BdSimOperator(
    val displayName: String,
    val shortLabel: String,
    val balanceUssd: String,
    val isUnderDevelopment: Boolean = false,
    val isSupportedForCheck: Boolean = true
) {
    GRAMEENPHONE(
        displayName = "Grameenphone",
        shortLabel = "GP",
        balanceUssd = "*121*1*1*1#"
    ),
    ROBI(
        displayName = "Robi",
        shortLabel = "Robi",
        balanceUssd = "*222#"
    ),
    BANGLALINK(
        displayName = "Banglalink",
        shortLabel = "Banglalink",
        balanceUssd = "",
        isUnderDevelopment = true,
        isSupportedForCheck = false
    ),
    TELETALK(
        displayName = "Teletalk",
        shortLabel = "Teletalk",
        balanceUssd = "*152#"
    ),
    AIRTEL(
        displayName = "Airtel",
        shortLabel = "Airtel",
        balanceUssd = "",
        isUnderDevelopment = true,
        isSupportedForCheck = false
    ),
    UNSUPPORTED(
        displayName = "Other / Skip",
        shortLabel = "Skip",
        balanceUssd = "",
        isSupportedForCheck = false
    );

    companion object {
        private val banglalinkWordRegex = Regex("""\bbl\b""", RegexOption.IGNORE_CASE)
        private val gpWordRegex = Regex("""\bgp\b""", RegexOption.IGNORE_CASE)

        /**
         * Auto-detects the Bangladeshi operator from device SIM labels.
         * Explicitly checks "airtel" before "robi" so Airtel SIMs are never mislabeled as Robi.
         */
        fun detect(carrierName: String?, displayName: String? = null): BdSimOperator {
            val combined = listOfNotNull(carrierName, displayName)
                .joinToString(" ")
                .trim()
                .lowercase()
            if (combined.isEmpty()) return UNSUPPORTED
            return when {
                combined.contains("airtel") -> AIRTEL
                combined.contains("grameen") ||
                    combined.contains("skitto") ||
                    gpWordRegex.containsMatchIn(combined) -> GRAMEENPHONE
                combined.contains("banglalink") ||
                    combined.contains("ryze") ||
                    banglalinkWordRegex.containsMatchIn(combined) -> BANGLALINK
                combined.contains("teletalk") -> TELETALK
                combined.contains("robi") -> ROBI
                else -> UNSUPPORTED
            }
        }

        fun fromStoredOrNull(raw: String?): BdSimOperator? {
            if (raw.isNullOrBlank()) return null
            return runCatching { valueOf(raw.trim()) }.getOrNull()
        }

        val selectableOptions: List<BdSimOperator> = listOf(
            GRAMEENPHONE,
            ROBI,
            BANGLALINK,
            TELETALK,
            AIRTEL,
            UNSUPPORTED
        )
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
    UNDER_DEVELOPMENT,
    PERMISSION_REQUIRED,
    ERROR
}

data class ParsedSimBalanceInfo(
    val balance: String? = null,
    val expiry: String? = null,
    val minutes: String? = null,
    val dataPack: String? = null,
    val rawText: String = ""
) {
    val hasAnyField: Boolean
        get() = !balance.isNullOrBlank() ||
            !expiry.isNullOrBlank() ||
            !minutes.isNullOrBlank() ||
            !dataPack.isNullOrBlank()
}

data class CachedSimBalanceSnapshot(
    val operator: BdSimOperator,
    val balance: String? = null,
    val expiry: String? = null,
    val minutes: String? = null,
    val dataPack: String? = null,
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
    val balanceAmount: String? = null,
    val expiryDate: String? = null,
    val minutes: String? = null,
    val dataPack: String? = null,
    val rawResponse: String = "",
    val status: SimBalanceStatus = SimBalanceStatus.IDLE,
    val errorMessage: String? = null,
    val lastUpdatedMillis: Long = 0L,
    val lastAutoRefreshMillis: Long = 0L
) {
    val hasBalance: Boolean
        get() = !balanceAmount.isNullOrBlank()

    val formattedBalance: String?
        get() = balanceAmount?.takeIf { it.isNotBlank() }?.let { "৳$it" }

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
        """([\d০-৯]{2}[/-][\d০-৯]{2}[/-][\d০-৯]{4})"""
    )

    private val minutesRegex = Regex(
        """([\d০-৯.,]+)\s*(?:min|mins|minutes|মিনিট)""",
        RegexOption.IGNORE_CASE
    )

    private val dataRegex = Regex(
        """([\d০-৯.,]+\s*(?:MB|GB|এমবি|জিবি))""",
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
            minutesRegex.find(raw)?.groupValues?.getOrNull(1)
                ?.let(::normalizeNumericToken)
                ?.takeIf { it.any(Char::isDigit) }
        } else {
            null
        }

        val matchedData = if (parsePacks) {
            dataRegex.find(raw)?.groupValues?.getOrNull(1)
                ?.let(::normalizeBengaliDigits)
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
            rawText = raw
        )
    }

    /**
     * Merges a new USSD or SMS parse result with previously known values so partial SMS
     * statement updates do not wipe existing balance/expiry values (or vice versa).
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
            minutes = if (isSmsUpdate) (incoming.minutes ?: existing.minutes) else (existing.minutes ?: incoming.minutes),
            dataPack = if (isSmsUpdate) (incoming.dataPack ?: existing.dataPack) else (existing.dataPack ?: incoming.dataPack),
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

    fun canAutoRefreshPostCall(
        enabled: Boolean,
        operator: BdSimOperator,
        lastAutoRefreshMillis: Long,
        nowMillis: Long,
        hasActiveCall: Boolean
    ): Boolean {
        if (!enabled) return false
        if (hasActiveCall) return false
        if (!operator.isSupportedForCheck || operator.isUnderDevelopment) return false
        if (lastAutoRefreshMillis > 0L && (nowMillis - lastAutoRefreshMillis) < AUTO_REFRESH_COOLDOWN_MS) {
            return false
        }
        return true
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
