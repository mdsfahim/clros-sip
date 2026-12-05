package com.example.sip

import android.content.Context
import com.example.security.AppCryptoVault
import com.example.security.SecureLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.abs

/**
 * Isolated MizuDroid-style universal SIP balance module for third-party SIP providers.
 *
 * Strictly separate from [SipBillingClient] (BanglaCall / AmarIP and Weblink continue using their
 * existing billing client untouched). Can be toggled off anytime in Settings or removed cleanly
 * without affecting core SIP calling or existing billing/CDR logic.
 */
enum class MizuBalanceSource(val label: String) {
    SIP_HEADER("SIP Server Header"),
    SIP_MESSAGE("SIP Server Message"),
    SIP_NOTIFY("SIP Server Notify"),
    SIP_INFO("SIP Server Info"),
    HTTP_API("Balance API URL")
}

data class MizuParsedBalance(
    val amount: Double?,
    val currency: String = "",
    val displayText: String,
    val source: MizuBalanceSource
)

data class MizuSipBalanceSignal(
    val accountId: String?,
    val username: String,
    val serverDomain: String = "",
    val parsed: MizuParsedBalance,
    val observedAtMillis: Long = System.currentTimeMillis()
)

data class RawSipBalanceDetection(
    val username: String,
    val serverHost: String,
    val parsed: MizuParsedBalance
)

data class MizuBalanceUiState(
    val accountId: String,
    val accountLabel: String,
    val username: String,
    val apiUrl: String = "",
    val balanceText: String? = null,
    val amount: Double? = null,
    val currency: String = "",
    val source: MizuBalanceSource? = null,
    val lastSyncedAtMillis: Long = 0L,
    val isLoading: Boolean = false,
    val errorMessage: String? = null
) {
    val hasBalance: Boolean
        get() = !balanceText.isNullOrBlank()

    val hasApiUrl: Boolean
        get() = apiUrl.isNotBlank()
}

data class MizuBalanceUrlValidation(
    val normalizedUrl: String?,
    val isCleartextHttp: Boolean = false,
    val errorMessage: String? = null
) {
    val isValid: Boolean
        get() = !normalizedUrl.isNullOrBlank() && errorMessage == null
}

sealed class MizuBalanceFetchResult {
    data class Success(val parsed: MizuParsedBalance) : MizuBalanceFetchResult()
    data class Failure(val reason: String) : MizuBalanceFetchResult()
}

data class MizuCachedBalanceSnapshot(
    val displayText: String,
    val amount: Double?,
    val currency: String,
    val source: MizuBalanceSource,
    val syncedAtMillis: Long
)

object MizuBalanceEngine {

    private const val TAG = "MizuBalanceEngine"
    const val AUTO_REFRESH_COOLDOWN_MS = 10L * 60L * 1000L // 10 minutes between automatic API polls
    private const val MAX_RESPONSE_BYTES = 16 * 1024
    private const val CONNECT_TIMEOUT_MS = 8_000
    private const val READ_TIMEOUT_MS = 8_000

    val SIP_BALANCE_HEADER_NAMES: List<String> = listOf(
        "X-Balance",
        "x-balance",
        "Balance",
        "balance",
        "P-Balance",
        "p-balance",
        "X-Account-Balance",
        "P-Account-Balance",
        "Account-Balance",
        "X-Credit",
        "x-credit",
        "Credit",
        "credit",
        "P-Credit",
        "X-User-Balance",
        "User-Balance",
        "X-Remaining-Balance",
        "X-Current-Balance",
        "X-Available-Balance",
        "X-Normalized-Balance",
        "X-Voucher-Balance",
        "X-Billing-Balance",
        "X-Prepaid-Balance",
        "X-VoipSwitch-Balance",
        "X-Call-Balance",
        "X-Balance-Amount",
        "X-Credit-Amount",
        "X-Account-Credit",
        "X-User-Credit",
        "X-Balance-Info",
        "X-Credit-Info",
        "Balance-Info",
        "Credit-Info",
        "Server-Balance",
        "X-Mizu-Balance",
        "X-Wallet-Balance",
        "X-Money",
        "iTelSwitchPlus",
        "iTelSwitch",
        "X-iTelSwitchPlus",
        "P-iTelSwitchPlus",
        "VoipSwitch",
        "VOS3000",
        "PortaBilling",
        "Sippy",
        "Server-Info",
        "X-Server-Info",
        "Account-Info",
        "X-Account-Info",
        "User-Info",
        "X-User-Info"
    )

    val SIP_CURRENCY_HEADER_NAMES: List<String> = listOf(
        "X-Currency",
        "x-currency",
        "Currency",
        "currency",
        "X-Balance-Currency",
        "X-Credit-Currency",
        "P-Currency"
    )

    private val IGNORED_STANDARD_SIP_HEADERS: Set<String> = setOf(
        "via", "v", "from", "f", "to", "t", "call-id", "i", "cseq", "contact", "m",
        "max-forwards", "expires", "content-length", "l", "content-type", "c", "date",
        "timestamp", "authorization", "www-authenticate", "proxy-authenticate",
        "proxy-authorization", "user-agent", "server", "allow", "supported", "k",
        "require", "route", "record-route", "accept", "accept-encoding", "accept-language",
        "event", "o", "subscription-state", "min-expires", "rack", "rseq",
        "session-expires", "min-se", "refer-to", "referred-by", "reason", "retry-after",
        "content-disposition", "content-encoding", "mime-version", "p-associated-uri",
        "p-served-user", "service-route", "path", "privacy", "security-server",
        "security-verify", "authentication-info"
    )

    private val BALANCE_HEADER_KEYWORDS: List<String> = listOf(
        "balance", "credit", "money", "wallet", "prepaid", "deposit", "quota", "fund", "amount", "billing"
    )

    private val BALANCE_TEXT_CUE_REGEX = Regex(
        "(?:balance|credit|bal\\b|remaining|taka|bdt|usd|eur|gbp|inr|aed|sar|myr|sgd|pkr|tk\\b|৳|\\$|€|£|₹|¥)",
        RegexOption.IGNORE_CASE
    )

    private val SIP_URI_USER_REGEX = Regex("sips?:([^@;>\\s]+)@([^:;>\\s]+)", RegexOption.IGNORE_CASE)
    private val BELLE_SIP_HOST_REGEX = Regex("from\\s+\\[(?:UDP|TCP|TLS)://\\[?([^:\\]]+)", RegexOption.IGNORE_CASE)

    val PLACEHOLDER_CHIPS: List<String> = listOf(
        "USERNAME",
        "PASSWORD",
        "AUTHUSER",
        "DOMAIN"
    )

    /**
     * Strictly excludes BanglaCall / AmarIP and Weblink so they always remain on [SipBillingClient].
     */
    fun isEligibleAccount(account: SipAccountConfig): Boolean {
        return SipBillingClient.detectBillingProvider(account) == null
    }

    /**
     * Passively inspects SIP response/event headers for common MizuDroid / softswitch balance tags.
     */
    fun extractFromHeaders(
        headerLookup: (String) -> String?,
        source: MizuBalanceSource = MizuBalanceSource.SIP_HEADER
    ): MizuParsedBalance? {
        val rawBalance = SIP_BALANCE_HEADER_NAMES.firstNotNullOfOrNull { name ->
            runCatching { headerLookup(name)?.trim() }.getOrNull()?.takeIf { it.isNotBlank() }
        } ?: return null

        val headerCurrency = SIP_CURRENCY_HEADER_NAMES.firstNotNullOfOrNull { name ->
            runCatching { headerLookup(name)?.trim() }.getOrNull()?.takeIf { it.isNotBlank() }
        }.orEmpty()

        return parseRawBalancePayload(
            raw = rawBalance,
            source = source,
            fallbackCurrency = headerCurrency
        )
    }

    /**
     * Parses balance from free-form SIP MESSAGE, NOTIFY, INFO, Warning, or 200 OK reason text.
     * Requires an explicit balance/credit/currency cue (or JSON/XML balance field) so standard
     * SIP status phrases or voicemail MWI notifications are never mistaken for account balances.
     */
    fun parseBalanceFromMessageText(
        raw: String,
        source: MizuBalanceSource,
        fallbackCurrency: String = ""
    ): MizuParsedBalance? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null

        // Skip SDP payloads and standard voicemail-only MWI bodies
        if (trimmed.startsWith("v=0") && trimmed.contains("\no=")) return null
        val lower = trimmed.lowercase(Locale.US)
        if (lower.contains("messages-waiting:") && !BALANCE_TEXT_CUE_REGEX.containsMatchIn(trimmed)) {
            return null
        }

        // JSON or XML structured balance payloads
        if (trimmed.startsWith("{") || (trimmed.contains("<") && trimmed.contains(">"))) {
            parseRawBalancePayload(trimmed, source, fallbackCurrency)?.let { return it }
        }

        // MizuDroid "CREDIT,Credit: 2 USD" or "Balance: 45.20 BDT" / "Your balance is 120.50 Tk"
        if (!BALANCE_TEXT_CUE_REGEX.containsMatchIn(trimmed) && fallbackCurrency.isBlank()) {
            return null
        }

        // Softswitch key=value / Credit-Limit / Total-Limit / Currency formats (e.g. iTelSwitchPlus / KS Network)
        parseKeyValueSoftswitchBalance(trimmed, source, fallbackCurrency)?.let { return it }

        // Prefer the number immediately following a balance/credit keyword when multiple numbers exist
        // Handles both "Balance: 45.20 BDT" and "Your balance is BDT 45.20" / "Balance: Tk. 120.50"
        val labeledRegex = Regex(
            "(?:balance|credit|bal|remaining|amount|wallet|money)\\s*[:=\\-]?\\s*(?:is\\s+)?((?:(?:[৳$€£₹¥]|BDT|USD|EUR|GBP|INR|AED|SAR|MYR|SGD|CAD|AUD|PKR|NPR|JPY|CNY|TRY|ZAR|CHF|TK|TAKA)\\.?\\s*)?-?\\d{1,12}(?:,\\d{3})*(?:\\.\\d{1,6})?(?:\\s*(?:[A-Za-z]{2,5}|[৳$€£₹¥]))?)",
            RegexOption.IGNORE_CASE
        )
        labeledRegex.find(trimmed)?.groupValues?.getOrNull(1)?.let { snippet ->
            val cueCurr = detectCurrencyInText(snippet).ifBlank {
                detectCurrencyInText(trimmed).ifBlank { fallbackCurrency }
            }
            parseTextBalance(snippet, source, cueCurr)?.let { return it }
        }

        return parseTextBalance(trimmed, source, fallbackCurrency)
    }

    /**
     * Parses softswitch status/header lines such as:
     * - `Balance=14.2416 Credit-Limit=0.0 Total-Limit=14.2416 Currency=BDT`
     * - `Registered. 14.2416 Credit-Limit=0.0 Total-Limit=14.2416 Currency=USD`
     */
    private fun parseKeyValueSoftswitchBalance(
        text: String,
        source: MizuBalanceSource,
        fallbackCurrency: String
    ): MizuParsedBalance? {
        val hasSoftswitchMarkers = text.contains("Credit-Limit", ignoreCase = true) ||
            text.contains("Total-Limit", ignoreCase = true) ||
            Regex("\\b(?:account[-_ ]?|remaining[-_ ]?|available[-_ ]?)?balance\\s*[=:]", RegexOption.IGNORE_CASE)
                .containsMatchIn(text)
        if (!hasSoftswitchMarkers) return null

        val kvCurrency = Regex(
            "\\bcurr(?:ency)?\\s*[:=]\\s*([৳$€£₹¥]|[A-Za-z]{2,8})",
            RegexOption.IGNORE_CASE
        ).find(text)?.groupValues?.getOrNull(1).orEmpty()

        val resolvedCurrency = normalizeCurrencyToken(kvCurrency).ifBlank {
            detectCurrencyInText(text).ifBlank { normalizeCurrencyToken(fallbackCurrency) }
        }

        val explicitBalanceVal = Regex(
            "\\b(?:account[-_ ]?|remaining[-_ ]?|available[-_ ]?)?(?:balance|bal|wallet|money)\\s*[:=]\\s*(-?\\d{1,12}(?:,\\d{3})*(?:\\.\\d{1,6})?)",
            RegexOption.IGNORE_CASE
        ).find(text)?.groupValues?.getOrNull(1)

        val leadingBeforeLimitVal = if (explicitBalanceVal == null) {
            Regex(
                "(?:registered\\.?\\s+)?(-?\\d{1,12}(?:,\\d{3})*(?:\\.\\d{1,6})?)\\s+(?:credit[-_ ]?limit|total[-_ ]?limit)\\s*[:=]",
                RegexOption.IGNORE_CASE
            ).find(text)?.groupValues?.getOrNull(1)
        } else {
            null
        }

        val totalLimitVal = if (explicitBalanceVal == null && leadingBeforeLimitVal == null) {
            Regex(
                "\\btotal[-_ ]?limit\\s*[:=]\\s*(-?\\d{1,12}(?:,\\d{3})*(?:\\.\\d{1,6})?)",
                RegexOption.IGNORE_CASE
            ).find(text)?.groupValues?.getOrNull(1)
        } else {
            null
        }

        val rawNum = (explicitBalanceVal ?: leadingBeforeLimitVal ?: totalLimitVal)
            ?.replace(",", "")
            ?: return null
        val amount = rawNum.toDoubleOrNull()?.takeIf { it.isFinite() } ?: return null
        return MizuParsedBalance(
            amount = amount,
            currency = resolvedCurrency,
            displayText = formatBalanceDisplay(amount, resolvedCurrency, compactForTightChip = false),
            source = source
        )
    }

    private val PURE_AMOUNT_MESSAGE_REGEX = Regex(
        "^\\s*[৳$€£₹¥]?\\s*-?\\d{1,9}(?:,\\d{3})*(?:\\.\\d{1,6})?\\s*(?:[A-Za-z]{2,5}|[৳$€£₹¥])?\\s*$"
    )

    /**
     * Parses balance text from an incoming SIP MESSAGE body, allowing standalone numeric amounts
     * when the sender is a server/system balance address (e.g. `sip:110.76.128.122` or `sip:balance@...`).
     */
    fun parseSystemSipMessageBody(
        rawBody: String,
        fromHeaderOrUri: String = "",
        fallbackCurrency: String = ""
    ): MizuParsedBalance? {
        parseBalanceFromMessageText(rawBody, MizuBalanceSource.SIP_MESSAGE, fallbackCurrency)?.let { return it }

        val trimmed = rawBody.trim()
        if (trimmed.isEmpty() || !PURE_AMOUNT_MESSAGE_REGEX.matches(trimmed)) return null

        val fromLower = fromHeaderOrUri.lowercase(Locale.US)
        val isServerSender = fromLower.contains("balance") ||
            fromLower.contains("credit") ||
            fromLower.contains("billing") ||
            fromLower.contains("account") ||
            fromLower.contains("system") ||
            fromLower.contains("admin") ||
            (fromLower.contains("sip:") && !fromLower.contains("@"))
        return if (isServerSender) {
            parseTextBalance(trimmed, MizuBalanceSource.SIP_MESSAGE, fallbackCurrency)
        } else {
            null
        }
    }

    /**
     * Inspects an in-memory received Belle-SIP log block (`received [N] new bytes from [...]` or
     * `message received from [...]`) to extract ANY proprietary SIP balance header, Warning,
     * Contact param, 200 OK reason phrase, or non-SDP MESSAGE/NOTIFY/INFO/200-OK body.
     * Strictly ignores outgoing (`sent [...]` / `message sent to [...]`) packets.
     */
    fun extractFromRawSipLogMessage(rawLog: String): RawSipBalanceDetection? {
        if (rawLog.isBlank()) return null
        val isOutgoing = rawLog.contains("message sent to [", ignoreCase = true) ||
            rawLog.contains("sent [", ignoreCase = true)
        if (isOutgoing) return null
        val isIncoming = (rawLog.contains("received [", ignoreCase = true) && rawLog.contains("from [", ignoreCase = true)) ||
            rawLog.contains("message received from [", ignoreCase = true)
        if (!isIncoming) return null

        val serverHost = BELLE_SIP_HOST_REGEX.find(rawLog)?.groupValues?.getOrNull(1)?.trim().orEmpty()
        val sipStartIdx = listOf(
            rawLog.indexOf("SIP/2.0 "),
            rawLog.indexOf("MESSAGE "),
            rawLog.indexOf("NOTIFY "),
            rawLog.indexOf("INFO "),
            rawLog.indexOf("INVITE "),
            rawLog.indexOf("BYE ")
        ).filter { it >= 0 }.minOrNull() ?: return null

        val sipPacket = rawLog.substring(sipStartIdx)
        val normalized = sipPacket.replace("\r\n", "\n")
        val splitIdx = normalized.indexOf("\n\n")
        val headerBlock = if (splitIdx >= 0) normalized.substring(0, splitIdx) else normalized
        val bodyBlock = if (splitIdx >= 0) normalized.substring(splitIdx + 2).trim() else ""

        val lines = headerBlock.lines()
        val startLine = lines.firstOrNull()?.trim().orEmpty()
        if (startLine.isEmpty()) return null

        val source = when {
            startLine.startsWith("MESSAGE ", ignoreCase = true) -> MizuBalanceSource.SIP_MESSAGE
            startLine.startsWith("NOTIFY ", ignoreCase = true) -> MizuBalanceSource.SIP_NOTIFY
            startLine.startsWith("INFO ", ignoreCase = true) -> MizuBalanceSource.SIP_INFO
            else -> MizuBalanceSource.SIP_HEADER
        }

        val headers = mutableListOf<Pair<String, String>>()
        for (i in 1 until lines.size) {
            val line = lines[i]
            val colon = line.indexOf(':')
            if (colon <= 0) continue
            val name = line.substring(0, colon).trim()
            val value = line.substring(colon + 1).trim()
            if (name.isNotEmpty() && value.isNotEmpty()) {
                headers.add(name to value)
            }
        }

        val contentType = headers.firstOrNull { it.first.equals("Content-Type", ignoreCase = true) || it.first == "c" }
            ?.second?.lowercase(Locale.US).orEmpty()
        val fromHeader = headers.firstOrNull { it.first.equals("From", ignoreCase = true) || it.first == "f" }
            ?.second.orEmpty()

        // Resolve local SIP username from Request-URI, To, or Contact
        var detectedUser = ""
        if (!startLine.startsWith("SIP/2.0", ignoreCase = true)) {
            SIP_URI_USER_REGEX.find(startLine)?.groupValues?.getOrNull(1)?.let { detectedUser = it.trim() }
        }
        if (detectedUser.isEmpty()) {
            val toVal = headers.firstOrNull { it.first.equals("To", ignoreCase = true) || it.first == "t" }?.second.orEmpty()
            SIP_URI_USER_REGEX.find(toVal)?.groupValues?.getOrNull(1)?.let { detectedUser = it.trim() }
        }
        if (detectedUser.isEmpty()) {
            val contactVal = headers.firstOrNull { it.first.equals("Contact", ignoreCase = true) || it.first == "m" }?.second.orEmpty()
            SIP_URI_USER_REGEX.find(contactVal)?.groupValues?.getOrNull(1)?.let { detectedUser = it.trim() }
        }

        // Detect any currency header in the packet
        val packetCurrency = headers.firstOrNull { (name, _) ->
            val low = name.lowercase(Locale.US)
            low.contains("currency") || low == "curr" || low == "x-curr" || low.endsWith("-unit")
        }?.second.orEmpty()

        // 1. Any custom/proprietary header whose name OR value carries balance/softswitch billing fields
        for ((name, value) in headers) {
            val lowName = name.lowercase(Locale.US)
            val hasExplicitValueMarker = value.contains("Balance=", ignoreCase = true) ||
                value.contains("Balance:", ignoreCase = true) ||
                value.contains("Credit-Limit=", ignoreCase = true) ||
                value.contains("Total-Limit=", ignoreCase = true) ||
                value.contains("Account-Balance", ignoreCase = true) ||
                value.contains("Available-Balance", ignoreCase = true)
            if (lowName in IGNORED_STANDARD_SIP_HEADERS && !hasExplicitValueMarker) continue
            val isBalanceHeader = BALANCE_HEADER_KEYWORDS.any { lowName.contains(it) } ||
                lowName == "bal" || lowName == "x-bal" || lowName == "p-bal" ||
                lowName.endsWith("-bal") || lowName.endsWith("_bal") ||
                lowName.contains("itelswitch") || lowName.contains("voipswitch") ||
                lowName.contains("vos3000") || lowName.contains("portabilling") ||
                hasExplicitValueMarker
            if (isBalanceHeader) {
                parseRawBalancePayload(value, source, packetCurrency)?.let { parsed ->
                    return RawSipBalanceDetection(detectedUser, serverHost, parsed)
                }
            }
        }

        // 2. Warning / Contact / P-Asserted-Identity / Remote-Party-ID / Subject / Organization / quoted From-To display names
        val quotedDisplayRegex = Regex("\"([^\"]{2,80})\"")
        for ((name, value) in headers) {
            val lowName = name.lowercase(Locale.US)
            if (lowName == "warning" || lowName == "contact" || lowName == "p-asserted-identity" ||
                lowName == "remote-party-id" || lowName == "subject" || lowName == "organization"
            ) {
                if (value.contains("balance", ignoreCase = true) || value.contains("credit", ignoreCase = true)) {
                    parseBalanceFromMessageText(value, source, packetCurrency)?.let { parsed ->
                        return RawSipBalanceDetection(detectedUser, serverHost, parsed)
                    }
                }
            } else if (lowName == "from" || lowName == "f" || lowName == "to" || lowName == "t") {
                val displayName = quotedDisplayRegex.find(value)?.groupValues?.getOrNull(1).orEmpty()
                if (displayName.contains("balance", ignoreCase = true) ||
                    displayName.contains("credit", ignoreCase = true)
                ) {
                    parseBalanceFromMessageText(displayName, source, packetCurrency)?.let { parsed ->
                        return RawSipBalanceDetection(detectedUser, serverHost, parsed)
                    }
                }
            }
        }

        // 3. SIP 200 OK status line reason phrase (e.g. "SIP/2.0 200 OK Balance: 45.20 BDT")
        if (startLine.startsWith("SIP/2.0 200", ignoreCase = true)) {
            val reasonPart = startLine.removePrefix("SIP/2.0 200").trim().removePrefix("OK").trim()
            if (reasonPart.isNotEmpty()) {
                parseBalanceFromMessageText(reasonPart, source, packetCurrency)?.let { parsed ->
                    return RawSipBalanceDetection(detectedUser, serverHost, parsed)
                }
            }
        }

        // 4. Non-SDP SIP body (MESSAGE, NOTIFY, INFO, or 200 OK with body)
        if (bodyBlock.isNotEmpty() && !contentType.contains("sdp")) {
            val parsedBody = if (source == MizuBalanceSource.SIP_MESSAGE) {
                parseSystemSipMessageBody(bodyBlock, fromHeader, packetCurrency)
            } else {
                parseBalanceFromMessageText(bodyBlock, source, packetCurrency)
            }
            if (parsedBody != null) {
                return RawSipBalanceDetection(detectedUser, serverHost, parsedBody)
            }
        }

        return null
    }

    /**
     * Parses plain-text, JSON, XML, or key=value balance responses returned by SIP servers or
     * MizuDroid-style Balance API endpoints.
     */
    fun parseRawBalancePayload(
        raw: String,
        source: MizuBalanceSource,
        fallbackCurrency: String = ""
    ): MizuParsedBalance? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null

        // 1. JSON response (e.g. {"balance": 12.50, "currency": "USD"} or {"data": {"credit": "45"}})
        if (trimmed.startsWith("{")) {
            parseJsonBalance(trimmed, source, fallbackCurrency)?.let { return it }
        }

        // 2. XML response (e.g. <response><balance>12.50</balance><currency>USD</currency></response>)
        if (trimmed.contains("<") && trimmed.contains(">")) {
            parseXmlBalance(trimmed, source, fallbackCurrency)?.let { return it }
        }

        // 3. Softswitch key=value / iTelSwitchPlus / Credit-Limit strings
        parseKeyValueSoftswitchBalance(trimmed, source, fallbackCurrency)?.let { return it }

        // 4. Plain text (e.g. "Balance: $12.50", "12.50 USD", "BDT 45.20")
        return parseTextBalance(trimmed, source, fallbackCurrency)
    }

    private fun parseJsonBalance(
        raw: String,
        source: MizuBalanceSource,
        fallbackCurrency: String
    ): MizuParsedBalance? {
        val currencyKeys = listOf("currency", "curr", "currency_code", "currencyCode", "symbol", "unit")
        val balanceKeys = listOf(
            "balance",
            "credit",
            "account_balance",
            "accountBalance",
            "remaining_balance",
            "remainingBalance",
            "amount",
            "wallet",
            "money",
            "available_balance"
        )

        val viaOrgJson = runCatching {
            val root = JSONObject(raw)
            val candidates = listOfNotNull(
                root,
                root.optJSONObject("data"),
                root.optJSONObject("account"),
                root.optJSONObject("result"),
                root.optJSONObject("user")
            )
            var detectedCurrency = fallbackCurrency
            for (obj in candidates) {
                for (cKey in currencyKeys) {
                    val cVal = obj.optString(cKey, "").trim()
                    if (cVal.isNotBlank() && !cVal.equals("null", ignoreCase = true)) {
                        detectedCurrency = cVal
                        break
                    }
                }
                if (detectedCurrency.isNotBlank()) break
            }
            for (obj in candidates) {
                for (key in balanceKeys) {
                    if (!obj.has(key) || obj.isNull(key)) continue
                    val value = obj.opt(key) ?: continue
                    when (value) {
                        is Number -> {
                            val amt = value.toDouble()
                            if (amt.isFinite()) {
                                val normCurr = normalizeCurrencyToken(detectedCurrency)
                                return@runCatching MizuParsedBalance(
                                    amount = amt,
                                    currency = normCurr,
                                    displayText = formatBalanceDisplay(amt, normCurr, compactForTightChip = false),
                                    source = source
                                )
                            }
                        }
                        is String -> {
                            parseTextBalance(value, source, detectedCurrency)?.let { return@runCatching it }
                        }
                    }
                }
            }
            null
        }.getOrNull()
        if (viaOrgJson != null) return viaOrgJson

        // Lightweight pure-Kotlin JSON key fallback (also works in pure JVM tests without org.json)
        val currKeyPattern = currencyKeys.joinToString("|")
        val currRegex = Regex("\"(?:$currKeyPattern)\"\\s*:\\s*\"([^\"]+)\"", RegexOption.IGNORE_CASE)
        val fallbackDetectedCurrency = currRegex.find(raw)?.groupValues?.getOrNull(1)?.trim()
            ?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
            ?: fallbackCurrency

        val balKeyPattern = balanceKeys.joinToString("|")
        val balRegex = Regex(
            "\"(?:$balKeyPattern)\"\\s*:\\s*(?:\"([^\"]+)\"|(-?\\d+(?:\\.\\d+)?))",
            RegexOption.IGNORE_CASE
        )
        val balMatch = balRegex.find(raw) ?: return null
        val matchedVal = balMatch.groupValues[1].ifBlank { balMatch.groupValues[2] }.trim()
        return parseTextBalance(matchedVal, source, fallbackDetectedCurrency)
    }

    private fun parseXmlBalance(
        raw: String,
        source: MizuBalanceSource,
        fallbackCurrency: String
    ): MizuParsedBalance? {
        val currencyRegex = Regex("<(?:currency|curr|unit)[^>]*>([^<]+)</(?:currency|curr|unit)>", RegexOption.IGNORE_CASE)
        val xmlCurrency = currencyRegex.find(raw)?.groupValues?.getOrNull(1)?.trim().orEmpty()
            .ifBlank { fallbackCurrency }

        val balanceRegex = Regex(
            "<(?:balance|credit|amount|account_balance|remaining_balance|money)[^>]*>([^<]+)</(?:balance|credit|amount|account_balance|remaining_balance|money)>",
            RegexOption.IGNORE_CASE
        )
        val matchedText = balanceRegex.find(raw)?.groupValues?.getOrNull(1)?.trim() ?: return null
        return parseTextBalance(matchedText, source, xmlCurrency)
    }

    private fun parseTextBalance(
        raw: String,
        source: MizuBalanceSource,
        fallbackCurrency: String
    ): MizuParsedBalance? {
        val cleaned = raw
            .replace("\r", " ")
            .replace("\n", " ")
            .trim()
        if (cleaned.isEmpty()) return null

        // Reject obvious HTML error pages
        val lower = cleaned.lowercase(Locale.US)
        if (lower.contains("<html") || lower.contains("<!doctype") || lower.contains("404 not found")) {
            return null
        }

        val amountRegex = Regex("(-?\\d{1,12}(?:,\\d{3})*(?:\\.\\d{1,6})?)")
        val match = amountRegex.find(cleaned) ?: return null
        val numericText = match.groupValues[1].replace(",", "")
        val amount = numericText.toDoubleOrNull()?.takeIf { it.isFinite() } ?: return null

        val detectedCurrency = detectCurrencyInText(cleaned).ifBlank {
            normalizeCurrencyToken(fallbackCurrency)
        }
        return MizuParsedBalance(
            amount = amount,
            currency = detectedCurrency,
            displayText = formatBalanceDisplay(amount, detectedCurrency, compactForTightChip = false),
            source = source
        )
    }

    private fun detectCurrencyInText(text: String): String {
        val symbols = listOf("৳", "$", "€", "£", "₹", "¥")
        symbols.firstOrNull { text.contains(it) }?.let { return it }

        val codeRegex = Regex("\\b(USD|EUR|GBP|BDT|INR|AED|SAR|MYR|SGD|CAD|AUD|PKR|NPR|JPY|CNY|TRY|ZAR|CHF|TK|TAKA)\\b", RegexOption.IGNORE_CASE)
        val matchedCode = codeRegex.find(text)?.groupValues?.getOrNull(1).orEmpty()
        return normalizeCurrencyToken(matchedCode)
    }

    private fun normalizeCurrencyToken(raw: String): String {
        val t = raw.trim()
        if (t.isEmpty()) return ""
        return when (t.uppercase(Locale.US)) {
            "NONE", "N/A", "NA", "NULL", "DEFAULT", "-" -> ""
            "USD", "$" -> "$"
            "EUR", "€" -> "€"
            "GBP", "£" -> "£"
            "BDT", "TK", "TAKA", "৳" -> "৳"
            "INR", "₹" -> "₹"
            "JPY", "CNY", "¥" -> "¥"
            else -> t.uppercase(Locale.US).take(6)
        }
    }

    fun formatBalanceDisplay(
        amount: Double,
        currency: String,
        compactForTightChip: Boolean = true
    ): String {
        val absVal = abs(amount)
        val sign = if (amount < 0.0) "-" else ""
        val symbols = DecimalFormatSymbols(Locale.US)
        val formattedNumber = when {
            compactForTightChip && absVal >= 1_000_000.0 ->
                DecimalFormat("0.##", symbols).format(absVal / 1_000_000.0) + "M"
            compactForTightChip && absVal >= 100_000.0 ->
                DecimalFormat("0.#", symbols).format(absVal / 1_000.0) + "K"
            else ->
                DecimalFormat("#,##0.00", symbols).format(absVal)
        }

        val normCurr = normalizeCurrencyToken(currency)
        return when {
            normCurr.isEmpty() -> "$sign$formattedNumber"
            normCurr.length == 1 -> "$sign$normCurr$formattedNumber"
            else -> "$sign$formattedNumber $normCurr"
        }
    }

    /**
     * Validates a MizuDroid-style Balance API URL (with or without leading `*`).
     * Enforces web schemes (`https://` / `http://`) and blocks loopback/private/link-local hosts.
     */
    fun validateAndNormalizeUrl(rawInput: String): MizuBalanceUrlValidation {
        val stripped = rawInput.trim().removePrefix("*").trim()
        if (stripped.isEmpty()) {
            return MizuBalanceUrlValidation(normalizedUrl = null, errorMessage = null)
        }
        if (stripped.any { it.isWhitespace() }) {
            return MizuBalanceUrlValidation(
                normalizedUrl = null,
                errorMessage = "Balance URL cannot contain spaces"
            )
        }

        val probeUrl = stripped
            .replace("USERNAME", "user", ignoreCase = false)
            .replace("PASSWORD", "pass", ignoreCase = false)
            .replace("AUTHUSER", "auth", ignoreCase = false)
            .replace("MD5CHECKSUM", "0000", ignoreCase = false)
            .replace("DOMAIN", "sip.example.com", ignoreCase = false)
            .replace(Regex("\\{[a-zA-Z0-9_]+\\}|%[a-zA-Z0-9_]+%"), "val")

        val uri = runCatching { URI(probeUrl) }.getOrNull()
            ?: return MizuBalanceUrlValidation(
                normalizedUrl = null,
                errorMessage = "Enter a valid https:// URL"
            )

        val scheme = uri.scheme?.lowercase(Locale.US).orEmpty()
        if (scheme == "http") {
            return MizuBalanceUrlValidation(
                normalizedUrl = null,
                isCleartextHttp = true,
                errorMessage = "Use https:// for Balance API URLs so credentials stay encrypted"
            )
        }
        if (scheme != "https") {
            return MizuBalanceUrlValidation(
                normalizedUrl = null,
                errorMessage = "Only https:// URLs are supported"
            )
        }
        val host = uri.host?.trim()?.lowercase(Locale.US).orEmpty()
        if (host.isEmpty() || !host.contains(".") && !host.contains(":")) {
            return MizuBalanceUrlValidation(
                normalizedUrl = null,
                errorMessage = "URL must include a valid public server domain"
            )
        }
        if (isBlockedHost(host)) {
            return MizuBalanceUrlValidation(
                normalizedUrl = null,
                errorMessage = "Local or private network URLs are not allowed"
            )
        }
        if (uri.port != -1 && uri.port !in 1..65535) {
            return MizuBalanceUrlValidation(
                normalizedUrl = null,
                errorMessage = "Invalid port number in URL"
            )
        }

        return MizuBalanceUrlValidation(
            normalizedUrl = stripped,
            isCleartextHttp = scheme == "http",
            errorMessage = null
        )
    }

    internal fun isBlockedHost(rawHost: String): Boolean {
        val host = rawHost.trim().lowercase(Locale.US).removePrefix("[").removeSuffix("]")
        if (host.isEmpty()) return true
        if (host == "localhost" || host.endsWith(".localhost") || host.endsWith(".local") || host.endsWith(".internal")) {
            return true
        }
        if (host == "::1" || host == "0:0:0:0:0:0:0:1" || host.startsWith("fe80:") || host.startsWith("fc") || host.startsWith("fd")) {
            return true
        }
        val ipv4Parts = host.split(".")
        if (ipv4Parts.size == 4 && ipv4Parts.all { it.toIntOrNull() in 0..255 }) {
            val a = ipv4Parts[0].toInt()
            val b = ipv4Parts[1].toInt()
            return when {
                a == 0 -> true
                a == 10 -> true
                a == 127 -> true
                a == 169 && b == 254 -> true
                a == 172 && b in 16..31 -> true
                a == 192 && b == 168 -> true
                a == 100 && b in 64..127 -> true
                else -> false
            }
        }
        return false
    }

    /**
     * Expands MizuDroid-compatible placeholders (`USERNAME`, `PASSWORD`, `AUTHUSER`, `DOMAIN`,
     * `MD5CHECKSUM`, plus `{username}` / `%username%` variants) with URL-encoded values.
     */
    fun expandUrlTemplate(normalizedTemplate: String, account: SipAccountConfig): String {
        val user = account.username.trim()
        val authUser = account.authUsername.trim().ifBlank { user }
        val pass = account.password
        val domain = account.serverDomain.trim()
        val md5Checksum = md5Hex("$user$pass")

        val encUser = urlEncode(user)
        val encAuth = urlEncode(authUser)
        val encPass = urlEncode(pass)
        val encDomain = urlEncode(domain)

        return normalizedTemplate
            .removePrefix("*")
            .trim()
            .replace("AUTHUSER", encAuth)
            .replace("{authuser}", encAuth, ignoreCase = true)
            .replace("%authuser%", encAuth, ignoreCase = true)
            .replace("USERNAME", encUser)
            .replace("{username}", encUser, ignoreCase = true)
            .replace("%username%", encUser, ignoreCase = true)
            .replace("PASSWORD", encPass)
            .replace("{password}", encPass, ignoreCase = true)
            .replace("%password%", encPass, ignoreCase = true)
            .replace("MD5CHECKSUM", md5Checksum)
            .replace("{md5}", md5Checksum, ignoreCase = true)
            .replace("DOMAIN", domain)
            .replace("{domain}", encDomain, ignoreCase = true)
            .replace("%domain%", encDomain, ignoreCase = true)
    }

    private fun urlEncode(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name())

    private fun md5Hex(input: String): String {
        val digest = MessageDigest.getInstance("MD5").digest(input.toByteArray(StandardCharsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    /**
     * Executes a guarded HTTP/HTTPS GET request against a user-configured MizuDroid Balance API URL.
     * Enforces resolved-IP checks, no redirects, bounded body reads, and redacted logging.
     */
    suspend fun fetchBalanceFromUrl(
        templateUrl: String,
        account: SipAccountConfig
    ): MizuBalanceFetchResult = withContext(Dispatchers.IO) {
        val validation = validateAndNormalizeUrl(templateUrl)
        val safeTemplate = validation.normalizedUrl
            ?: return@withContext MizuBalanceFetchResult.Failure(
                validation.errorMessage ?: "Invalid Balance API URL"
            )

        val expanded = expandUrlTemplate(safeTemplate, account)
        val url = runCatching { URL(expanded) }.getOrNull()
            ?: return@withContext MizuBalanceFetchResult.Failure("Invalid Balance API URL")

        val host = url.host?.trim()?.lowercase(Locale.US).orEmpty()
        if (isBlockedHost(host)) {
            return@withContext MizuBalanceFetchResult.Failure("Local or private network URLs are blocked")
        }

        // Verify resolved DNS addresses are not loopback/private/link-local before connecting
        val resolvedSafe = runCatching {
            val addresses = InetAddress.getAllByName(host)
            addresses.isNotEmpty() && addresses.none { addr ->
                addr.isLoopbackAddress ||
                    addr.isAnyLocalAddress ||
                    addr.isLinkLocalAddress ||
                    addr.isSiteLocalAddress ||
                    addr.isMulticastAddress ||
                    isBlockedHost(addr.hostAddress.orEmpty())
            }
        }.getOrDefault(false)
        if (!resolvedSafe) {
            return@withContext MizuBalanceFetchResult.Failure("Unable to verify public balance server host")
        }

        var conn: HttpURLConnection? = null
        try {
            val opened = url.openConnection() as? HttpURLConnection
                ?: return@withContext MizuBalanceFetchResult.Failure("Unsupported connection type")
            conn = opened
            opened.requestMethod = "GET"
            opened.instanceFollowRedirects = false
            opened.useCaches = false
            opened.connectTimeout = CONNECT_TIMEOUT_MS
            opened.readTimeout = READ_TIMEOUT_MS
            opened.setRequestProperty("Accept", "application/json, text/plain, application/xml, */*")
            opened.setRequestProperty("User-Agent", "CLrosPhone/BalanceCheck")

            val status = opened.responseCode
            if (status in 300..399) {
                return@withContext MizuBalanceFetchResult.Failure("Balance server redirected (redirects blocked for safety)")
            }
            if (status == 401 || status == 403) {
                return@withContext MizuBalanceFetchResult.Failure("Balance server rejected account credentials")
            }
            if (status !in 200..299) {
                return@withContext MizuBalanceFetchResult.Failure("Balance server returned HTTP $status")
            }

            // Check optional response HTTP headers first, then read bounded body
            val bodyBytes = ByteArrayOutputStream()
            opened.inputStream.use { stream ->
                val buf = ByteArray(2048)
                var total = 0
                while (total < MAX_RESPONSE_BYTES) {
                    val read = stream.read(buf, 0, minOf(buf.size, MAX_RESPONSE_BYTES - total))
                    if (read <= 0) break
                    bodyBytes.write(buf, 0, read)
                    total += read
                }
            }
            val bodyText = bodyBytes.toString(StandardCharsets.UTF_8.name())
            val parsed = parseRawBalancePayload(bodyText, MizuBalanceSource.HTTP_API)
                ?: extractFromHeaders({ name -> opened.getHeaderField(name) }, MizuBalanceSource.HTTP_API)
                ?: return@withContext MizuBalanceFetchResult.Failure("Could not read balance from server response")

            MizuBalanceFetchResult.Success(parsed)
        } catch (t: Throwable) {
            SecureLogger.w(TAG, "Balance API request failed (${t.javaClass.simpleName})")
            val msg = when (t) {
                is java.net.UnknownHostException -> "Balance server host could not be reached"
                is java.net.SocketTimeoutException -> "Balance request timed out"
                is javax.net.ssl.SSLException -> "Secure HTTPS handshake failed"
                else -> "Could not connect to balance server"
            }
            MizuBalanceFetchResult.Failure(msg)
        } finally {
            runCatching { conn?.disconnect() }
        }
    }
}

/**
 * Isolated encrypted SharedPreferences store dedicated exclusively to the MizuDroid-style
 * universal SIP balance feature. Deleting this file cleanly removes all persistence for it.
 */
class MizuBalanceStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    fun isEnabled(): Boolean = prefs.getBoolean(KEY_ENABLED, true)

    fun setEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    fun getApiUrl(accountId: String): String {
        if (accountId.isBlank()) return ""
        val raw = prefs.getString("$KEY_URL_PREFIX$accountId", null) ?: return ""
        return AppCryptoVault.decrypt(raw).trim()
    }

    fun setApiUrl(accountId: String, rawUrl: String) {
        if (accountId.isBlank()) return
        val cleaned = rawUrl.trim()
        prefs.edit().apply {
            if (cleaned.isEmpty()) {
                remove("$KEY_URL_PREFIX$accountId")
            } else {
                putString("$KEY_URL_PREFIX$accountId", AppCryptoVault.encrypt(cleaned))
            }
        }.apply()
    }

    fun getCachedBalance(accountId: String): MizuCachedBalanceSnapshot? {
        if (accountId.isBlank()) return null
        val enc = prefs.getString("$KEY_CACHE_PREFIX$accountId", null) ?: return null
        val jsonStr = AppCryptoVault.decrypt(enc)
        return runCatching {
            val obj = JSONObject(jsonStr)
            val displayText = obj.optString("displayText", "").trim()
            if (displayText.isEmpty()) return null
            val hasAmt = obj.has("amount") && !obj.isNull("amount")
            val amount = if (hasAmt) obj.optDouble("amount") else null
            val currency = obj.optString("currency", "")
            val sourceName = obj.optString("source", MizuBalanceSource.SIP_HEADER.name)
            val source = MizuBalanceSource.entries.firstOrNull { it.name == sourceName }
                ?: MizuBalanceSource.SIP_HEADER
            val syncedAt = obj.optLong("syncedAt", 0L)
            MizuCachedBalanceSnapshot(
                displayText = displayText,
                amount = amount?.takeIf { it.isFinite() },
                currency = currency,
                source = source,
                syncedAtMillis = syncedAt
            )
        }.getOrNull()
    }

    fun saveCachedBalance(accountId: String, parsed: MizuParsedBalance, syncedAtMillis: Long) {
        if (accountId.isBlank()) return
        val obj = JSONObject().apply {
            put("displayText", parsed.displayText)
            if (parsed.amount != null && parsed.amount.isFinite()) {
                put("amount", parsed.amount)
            }
            put("currency", parsed.currency)
            put("source", parsed.source.name)
            put("syncedAt", syncedAtMillis)
        }
        prefs.edit()
            .putString("$KEY_CACHE_PREFIX$accountId", AppCryptoVault.encrypt(obj.toString()))
            .apply()
    }

    fun clearCachedBalance(accountId: String) {
        if (accountId.isBlank()) return
        prefs.edit().remove("$KEY_CACHE_PREFIX$accountId").apply()
    }

    fun clearAccount(accountId: String) {
        if (accountId.isBlank()) return
        prefs.edit()
            .remove("$KEY_URL_PREFIX$accountId")
            .remove("$KEY_CACHE_PREFIX$accountId")
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "clros_mizu_balance_prefs_v1"
        private const val KEY_ENABLED = "mizu_balance_enabled"
        private const val KEY_URL_PREFIX = "mizu_balance_url_"
        private const val KEY_CACHE_PREFIX = "mizu_balance_cache_"
    }
}
