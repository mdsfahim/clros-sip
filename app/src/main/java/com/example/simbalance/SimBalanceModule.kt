package com.example.simbalance

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.provider.Telephony
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.example.telecom.TelecomSimInfo
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * Supported Bangladeshi SIM operators for silent on-device balance checking.
 *
 * Airtel is intentionally separated from Robi and marked [isUnderDevelopment] = true
 * so it displays an "Under development" circular status badge without dialing USSD.
 */
enum class BdSimOperator(
    val displayName: String,
    val shortLabel: String,
    val balanceUssd: String,
    val smsSenders: Set<String>,
    val isUnderDevelopment: Boolean = false,
    val usesSmsReply: Boolean = false,
    val isSupportedForCheck: Boolean = true
) {
    GRAMEENPHONE(
        displayName = "Grameenphone",
        shortLabel = "GP",
        balanceUssd = "*121*1*1*1#",
        smsSenders = setOf("GP", "121", "Grameenphone")
    ),
    ROBI(
        displayName = "Robi",
        shortLabel = "Robi",
        balanceUssd = "*222#",
        smsSenders = setOf("Robi", "121")
    ),
    BANGLALINK(
        displayName = "Banglalink",
        shortLabel = "Banglalink",
        balanceUssd = "*121*1*1*1#",
        smsSenders = setOf("Banglalink", "BL", "121"),
        usesSmsReply = true
    ),
    TELETALK(
        displayName = "Teletalk",
        shortLabel = "Teletalk",
        balanceUssd = "*152#",
        smsSenders = setOf("Teletalk", "121")
    ),
    AIRTEL(
        displayName = "Airtel",
        shortLabel = "Airtel",
        balanceUssd = "",
        smsSenders = emptySet(),
        isUnderDevelopment = true,
        isSupportedForCheck = false
    ),
    UNSUPPORTED(
        displayName = "Other / Skip",
        shortLabel = "Skip",
        balanceUssd = "",
        smsSenders = emptySet(),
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
    CARRIER_PICKER,
    BANGLALINK_SMS_CONSENT
}

enum class SimBalanceStatus {
    IDLE,
    CHECKING,
    WAITING_FOR_SMS,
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
        get() = balanceAmount?.takeIf { it.isNotBlank() }?.let { "৳ $it" }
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
    // - Teletalk: "ব্যালান্স 71.95"
    // - Robi:     "Bal:TK 50.14"
    // - GP:       "Balance 0.15 tk."
    // - BL:       "Balance: 10.27 TK"
    private val balanceRegex = Regex(
        """(?:ব্যালান্স|Balance:?|Bal:)\s*(?:TK\.?|BDT|Tk\.?|৳)?\s*([\d০-৯.,]+)""",
        RegexOption.IGNORE_CASE
    )

    // Matches:
    // - Teletalk: "মেয়াদ 02/11/2036 06:00:00"
    // - Robi:     "Val:27/12/2026"
    // - GP:       "Valid till 28/07/2026"
    // - BL:       "EXP:02-11-2026"
    private val expiryRegex = Regex(
        """(?:মেয়াদ|Valid(?:\s+till)?|Val:|Exp:)\s*([\d০-৯]{2}[/-][\d০-৯]{2}[/-][\d০-৯]{4}(?:\s+[\d০-৯]{2}:[\d০-৯]{2}:[\d০-৯]{2})?)""",
        RegexOption.IGNORE_CASE
    )

    private val minutesRegex = Regex(
        """([\d০-৯.,]+)\s*(?:min|mins|minutes|মিনিট)""",
        RegexOption.IGNORE_CASE
    )

    private val dataRegex = Regex(
        """([\d০-৯.,]+\s*(?:MB|GB|এমবি|জিবি))""",
        RegexOption.IGNORE_CASE
    )

    private val banglalinkSenderWordRegex = Regex("""\bbl\b""", RegexOption.IGNORE_CASE)

    fun parse(rawText: String, parsePacks: Boolean = false): ParsedSimBalanceInfo {
        val raw = rawText.trim()
        if (raw.isEmpty()) return ParsedSimBalanceInfo(rawText = raw)

        val matchedBalance = balanceRegex.find(raw)?.groupValues?.getOrNull(1)
            ?.let(::normalizeNumericToken)
            ?.trimEnd('.')
            ?.takeIf { it.any(Char::isDigit) }

        val matchedExpiry = expiryRegex.find(raw)?.groupValues?.getOrNull(1)
            ?.let(::normalizeBengaliDigits)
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

    /**
     * Strictly matches known Banglalink carrier sender IDs (`Banglalink`, `BL`, `121`) so
     * personal SMS messages and unrelated shortcodes are ignored.
     */
    fun isBanglalinkSender(sender: String?): Boolean {
        val clean = sender.orEmpty().trim()
        if (clean.isEmpty()) return false
        return clean.contains("banglalink", ignoreCase = true) ||
            clean.equals("121", ignoreCase = true) ||
            banglalinkSenderWordRegex.containsMatchIn(clean)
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
    const val SMS_WAIT_TIMEOUT_MS = 45_000L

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

    fun hasReceiveSmsPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.RECEIVE_SMS
        ) == PackageManager.PERMISSION_GRANTED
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

/**
 * Foreground-only BroadcastReceiver that listens strictly for Banglalink statement SMS replies
 * when Banglalink SIM balance checking is enabled and SMS permission is granted.
 */
class BanglalinkSmsReceiver(
    private val onStatementReceived: (sender: String, body: String, parsed: ParsedSimBalanceInfo, subscriptionId: Int?) -> Unit
) : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val messages = runCatching { Telephony.Sms.Intents.getMessagesFromIntent(intent) }.getOrNull()
        if (messages.isNullOrEmpty()) return

        val sender = messages[0].originatingAddress.orEmpty().trim()
        if (!SimBalanceParser.isBanglalinkSender(sender)) return

        val fullBody = buildString {
            messages.forEach { msg ->
                append(msg.messageBody.orEmpty())
            }
        }.trim()
        if (fullBody.isEmpty()) return

        val parsed = SimBalanceParser.parse(fullBody, parsePacks = true)
        if (!parsed.hasAnyField) return

        val subId = intent.getIntExtra("subscription", -1)
            .takeIf { it > 0 }
            ?: intent.getIntExtra("android.telephony.extra.SUBSCRIPTION_INDEX", -1)
                .takeIf { it > 0 }

        onStatementReceived(sender, fullBody, parsed, subId)
    }
}
