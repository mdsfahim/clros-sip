package com.clros.simbalance.gp

import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.util.Locale

sealed interface GpJsonParseResult {
    data class Success(val payload: JSONObject) : GpJsonParseResult
    data class Failure(val message: String, val httpCode: Int = 0) : GpJsonParseResult
}

sealed interface GpDashboardParseResult {
    data class Success(val summary: GpBalanceSummary) : GpDashboardParseResult
    data class Failure(val message: String) : GpDashboardParseResult
}

/**
 * Isolated Grameenphone (`MyGP`) response & `__NEXT_DATA__` HTML dashboard parser
 * built exclusively on Android's built-in `org.json`.
 */
object GpDashboardParser {

    private val msisdnRegex = Regex("^01\\d{9}$")
    private val otpRegex = Regex("^\\d{1,8}$")
    private val controlCharRegex = Regex("[\\r\\n\\u0000]")
    private val nextDataScriptRegex = Regex(
        """<script\b[^>]*\bid\s*=\s*["']__NEXT_DATA__["'][^>]*>(.*?)</script>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )

    fun normalizeMsisdn(raw: String): String? {
        val digits = raw.filter { it.isDigit() }
        val local = when {
            digits.length == 13 && digits.startsWith("8801") -> digits.substring(2)
            digits.length == 14 && digits.startsWith("08801") -> digits.substring(3)
            digits.length == 15 && digits.startsWith("008801") -> digits.substring(4)
            digits.length == 10 && digits.startsWith("1") -> "0$digits"
            digits.length == 11 && digits.startsWith("01") -> digits
            else -> return null
        }
        return if (msisdnRegex.matches(local)) local else null
    }

    fun formatMsisdnDisplay(msisdn: String): String {
        val local = normalizeMsisdn(msisdn) ?: return msisdn.trim()
        return "${local.substring(0, 5)}-${local.substring(5)}"
    }

    fun isValidOtp(raw: String): Boolean = otpRegex.matches(raw.trim())

    fun sanitizeToken(raw: String): String {
        val cleaned = raw.trim()
            .removePrefix("Bearer ")
            .removePrefix("bearer ")
            .trim()
        return controlCharRegex.replace(cleaned, "")
    }

    fun sanitizeHeaderValue(raw: String): String =
        controlCharRegex.replace(raw.trim(), "")

    fun parseJsonResponse(body: String, httpCode: Int): GpJsonParseResult {
        val parsedValue = try {
            val trimmed = body.trim()
            if (trimmed.isEmpty()) null else JSONTokener(trimmed).nextValue()
        } catch (_: Throwable) {
            null
        }

        if (parsedValue == null) {
            return if (httpCode >= 400) {
                GpJsonParseResult.Failure("Grameenphone returned HTTP $httpCode.", httpCode)
            } else {
                GpJsonParseResult.Failure("Grameenphone returned an unreadable response.", httpCode)
            }
        }

        if (httpCode >= 400) {
            val obj = parsedValue as? JSONObject
            var message: String? = null
            var errorsElement: Any? = obj?.opt("errors")?.takeIf { it !== JSONObject.NULL }

            val rawMessageEl = obj?.opt("message")?.takeIf { it !== JSONObject.NULL }
            if (rawMessageEl != null) {
                when (rawMessageEl) {
                    is JSONObject -> errorsElement = rawMessageEl
                    is JSONArray -> {
                        val parts = mutableListOf<String>()
                        for (i in 0 until rawMessageEl.length()) {
                            primitiveString(rawMessageEl.opt(i))?.takeIf { it.isNotBlank() }?.let { parts.add(it) }
                        }
                        message = parts.joinToString("; ").ifBlank { null }
                    }
                    else -> {
                        message = rawMessageEl.toString().trim().ifBlank { null }
                    }
                }
            }

            if (errorsElement is JSONObject) {
                val collected = mutableListOf<String>()
                val keys = errorsElement.keys()
                while (keys.hasNext()) {
                    val value = errorsElement.opt(keys.next())
                    if (value is JSONArray) {
                        for (i in 0 until value.length()) {
                            elementToDisplayString(value.opt(i)).takeIf { it.isNotBlank() }?.let { collected.add(it) }
                        }
                    } else if (value != null && value !== JSONObject.NULL) {
                        elementToDisplayString(value).takeIf { it.isNotBlank() }?.let { collected.add(it) }
                    }
                }
                if (collected.isNotEmpty()) {
                    message = collected.joinToString("; ")
                }
            }

            if (message.isNullOrBlank() && obj != null) {
                message = apiErrorDetail(obj).ifBlank { null }
            }

            val fullMsg = if (!message.isNullOrBlank()) {
                "Grameenphone returned HTTP $httpCode: $message"
            } else {
                "Grameenphone returned HTTP $httpCode."
            }
            return GpJsonParseResult.Failure(fullMsg, httpCode)
        }

        if (parsedValue !is JSONObject) {
            return GpJsonParseResult.Failure(
                "Grameenphone returned an unexpected response format.",
                httpCode
            )
        }

        return GpJsonParseResult.Success(parsedValue)
    }

    fun apiErrorDetail(obj: JSONObject): String {
        val candidates = listOf("message", "error", "errors")
        for (key in candidates) {
            val str = elementToDisplayString(obj.opt(key))
            if (str.isNotBlank()) return str
        }
        val dataObj = obj.optJSONObject("data")
        if (dataObj != null) {
            for (key in listOf("message", "error")) {
                val str = elementToDisplayString(dataObj.opt(key))
                if (str.isNotBlank()) return str
            }
        }
        return ""
    }

    fun isTruthyStatus(obj: JSONObject): Boolean {
        if (!obj.has("status")) return false
        val value = obj.opt("status") ?: return false
        if (value === JSONObject.NULL) return false
        return when (value) {
            is Boolean -> value
            is Number -> value.toDouble() != 0.0
            is String -> {
                val s = value.trim().lowercase(Locale.US)
                s.isNotEmpty() && s != "false" && s != "0" && s != "null"
            }
            else -> false
        }
    }

    fun isExplicitFalseStatus(obj: JSONObject): Boolean {
        if (!obj.has("status")) return false
        val value = obj.opt("status")
        return value is Boolean && !value
    }

    fun extractAccessToken(verifyObj: JSONObject): String? {
        val direct = primitiveString(verifyObj.opt("access_token"))
            ?.let(::sanitizeToken)
            ?.takeIf { it.isNotBlank() }
        if (direct != null) return direct

        val tokenEl = verifyObj.opt("token")
        if (tokenEl is JSONObject) {
            val nested = primitiveString(tokenEl.opt("token"))
                ?.let(::sanitizeToken)
                ?.takeIf { it.isNotBlank() }
            if (nested != null) return nested
        } else if (tokenEl != null && tokenEl !== JSONObject.NULL) {
            val single = primitiveString(tokenEl)
                ?.let(::sanitizeToken)
                ?.takeIf { it.isNotBlank() }
            if (single != null) return single
        }

        return null
    }

    fun extractRefreshToken(verifyObj: JSONObject): String? {
        val direct = primitiveString(verifyObj.opt("refresh_token"))
            ?.let(::sanitizeToken)
            ?.takeIf { it.isNotBlank() }
        if (direct != null) return direct

        val tokenObj = verifyObj.optJSONObject("token")
        if (tokenObj != null) {
            val nested = primitiveString(tokenObj.opt("refresh_token"))
                ?.let(::sanitizeToken)
                ?.takeIf { it.isNotBlank() }
            if (nested != null) return nested
        }
        return null
    }

    fun extractExpiresInSeconds(verifyObj: JSONObject): Long {
        val direct = parseDoubleElement(verifyObj.opt("expires_in"))?.toLong() ?: 0L
        if (direct > 0L) return direct
        val tokenObj = verifyObj.optJSONObject("token")
        if (tokenObj != null) {
            val nested = parseDoubleElement(tokenObj.opt("expires_in"))?.toLong() ?: 0L
            if (nested > 0L) return nested
        }
        return 0L
    }

    fun parseAccountMetadata(accountObj: JSONObject): Pair<String, String> {
        val rootData = accountObj.optJSONObject("data") ?: accountObj
        val title = listOf("name", "customerName", "customer_name", "fullName", "full_name")
            .firstNotNullOfOrNull { key -> primitiveString(rootData.opt(key))?.takeIf { it.isNotBlank() } }
            .orEmpty()
        val connType = listOf("connectionType", "connection_type", "customerType", "customer_type", "serviceType", "packageType")
            .firstNotNullOfOrNull { key -> primitiveString(rootData.opt(key))?.takeIf { it.isNotBlank() } }
            .orEmpty()
        return title to connType
    }

    fun extractFallbackBalance(accountObj: JSONObject): Double? {
        val rootData = accountObj.optJSONObject("data")
        return extractBalanceFromObject(rootData) ?: extractBalanceFromObject(accountObj)
    }

    private fun extractBalanceFromObject(obj: JSONObject?): Double? {
        if (obj == null) return null
        val keys = listOf(
            "balance",
            "mainBalance",
            "main_balance",
            "accountBalance",
            "account_balance",
            "availableBalance",
            "available_balance"
        )
        for (key in keys) {
            val value = parseDoubleElement(obj.opt(key))
            if (value != null) return value
        }
        return null
    }

    private fun extractNextDataJson(pageHtml: String): String? {
        val idIdx = pageHtml.indexOf("__NEXT_DATA__")
        if (idIdx >= 0) {
            val scriptStart = pageHtml.lastIndexOf("<script", startIndex = idIdx, ignoreCase = true)
            if (scriptStart >= 0 && (idIdx - scriptStart) < 256) {
                val tagClose = pageHtml.indexOf('>', startIndex = idIdx)
                if (tagClose > idIdx) {
                    val scriptEnd = pageHtml.indexOf("</script", startIndex = tagClose + 1, ignoreCase = true)
                    if (scriptEnd > tagClose) {
                        val content = pageHtml.substring(tagClose + 1, scriptEnd).trim()
                        if (content.isNotEmpty()) return content
                    }
                }
            }
        }
        return nextDataScriptRegex.find(pageHtml)?.groupValues?.getOrNull(1)?.trim()
    }

    fun parseDashboardHtml(
        pageHtml: String,
        accountTitle: String = "",
        connectionType: String = "",
        fetchedAtMs: Long = System.currentTimeMillis(),
        fallbackBalance: Double? = null
    ): GpDashboardParseResult {
        val nextDataRaw = extractNextDataJson(pageHtml)
            ?: return GpDashboardParseResult.Failure("Dashboard did not include its Next.js data block.")

        val nextDataObj = try {
            JSONObject(nextDataRaw)
        } catch (_: Throwable) {
            return GpDashboardParseResult.Failure("Dashboard returned invalid page data.")
        }

        val pagePropsObj = nextDataObj.optJSONObject("props")?.optJSONObject("pageProps")
            ?: return GpDashboardParseResult.Failure("Dashboard did not include page properties.")

        val dashboardData = pagePropsObj.optJSONObject("dashboard_basic_data") ?: JSONObject()

        val requiredFields = listOf("balance", "int_available", "voice_available", "sms_available")
        val missingKeys = requiredFields.filter { field -> !dashboardData.has(field) }
        val hasAnyNonNull = requiredFields.any { field ->
            dashboardData.has(field) && !dashboardData.isNull(field)
        }

        if (missingKeys.isNotEmpty() || (!hasAnyNonNull && fallbackBalance == null)) {
            val nullOrMissingFields = requiredFields.filter { field ->
                !dashboardData.has(field) || dashboardData.isNull(field)
            }
            val fieldsDesc = describeResponseShape(dashboardData, "dashboard_basic_data")
                .joinToString("; ")
                .ifBlank { "(none)" }
            return GpDashboardParseResult.Failure(
                "Dashboard did not return all expected balance fields. " +
                    "Missing fields: ${nullOrMissingFields.joinToString(", ")}. " +
                    "Available dashboard fields and types: $fieldsDesc"
            )
        }

        val balanceEl = dashboardData.opt("balance")
        val rawBalanceText = elementToDisplayString(balanceEl)
        val numericBalance = parseDoubleElement(balanceEl)
            ?: extractBalanceFromObject(pagePropsObj)
            ?: fallbackBalance
        val mainBalanceText = when {
            numericBalance != null -> "৳ ${String.format(Locale.US, "%.2f", numericBalance)}"
            rawBalanceText.isNotBlank() -> "৳ $rawBalanceText"
            else -> "—"
        }

        val internetStr = elementToDisplayString(dashboardData.opt("int_available")).ifBlank { "0 MB" }
        val voiceRaw = formatNumericOrString(dashboardData.opt("voice_available")).ifBlank { "0" }
        val voiceDisplay = if (voiceRaw.contains("min", ignoreCase = true)) voiceRaw else "$voiceRaw Min"

        val smsRaw = formatNumericOrString(dashboardData.opt("sms_available")).ifBlank { "0" }
        val smsDisplay = if (smsRaw.contains("sms", ignoreCase = true)) smsRaw else "$smsRaw SMS"

        return GpDashboardParseResult.Success(
            GpBalanceSummary(
                mainBalance = numericBalance,
                mainBalanceText = mainBalanceText,
                internetAvailable = internetStr,
                voiceRaw = voiceRaw,
                voiceDisplay = voiceDisplay,
                smsRaw = smsRaw,
                smsDisplay = smsDisplay,
                accountTitle = accountTitle,
                connectionType = connectionType,
                fetchedAtMs = fetchedAtMs
            )
        )
    }

    fun describeResponseShape(
        value: Any?,
        path: String = "data",
        fields: MutableList<String> = mutableListOf()
    ): List<String> {
        if (fields.size >= 40) return fields
        if (value == null || value === JSONObject.NULL) {
            fields.add("$path: NoneType")
            return fields
        }
        when (value) {
            is JSONObject -> {
                if (value.length() == 0) {
                    fields.add("$path: empty object")
                }
                val keys = value.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val item = value.opt(key)
                    val itemPath = "$path.$key"
                    if (item is JSONObject || item is JSONArray) {
                        describeResponseShape(item, itemPath, fields)
                    } else {
                        fields.add("$itemPath: ${jsonTypeName(item)}")
                    }
                    if (fields.size >= 40) break
                }
            }
            is JSONArray -> {
                if (value.length() == 0) {
                    fields.add("$path: empty array")
                }
                val limit = minOf(value.length(), 3)
                for (idx in 0 until limit) {
                    val item = value.opt(idx)
                    val itemPath = "$path[$idx]"
                    if (item is JSONObject || item is JSONArray) {
                        describeResponseShape(item, itemPath, fields)
                    } else {
                        fields.add("$itemPath: ${jsonTypeName(item)}")
                    }
                    if (fields.size >= 40) break
                }
            }
            else -> fields.add("$path: ${jsonTypeName(value)}")
        }
        return fields
    }

    private fun jsonTypeName(value: Any?): String {
        if (value == null || value === JSONObject.NULL) return "null"
        return when (value) {
            is JSONObject -> "object"
            is JSONArray -> "array"
            is Boolean -> "bool"
            is Int, is Long, is Short, is Byte -> "int"
            is Float, is Double -> "float"
            is Number -> if (value.toString().contains('.')) "float" else "int"
            else -> "str"
        }
    }

    fun summaryToJson(summary: GpBalanceSummary): String {
        val obj = JSONObject()
        if (summary.mainBalance != null) {
            obj.put("mainBalance", summary.mainBalance)
        } else {
            obj.put("mainBalance", JSONObject.NULL)
        }
        obj.put("mainBalanceText", summary.mainBalanceText)
        obj.put("internetAvailable", summary.internetAvailable)
        obj.put("voiceRaw", summary.voiceRaw)
        obj.put("voiceDisplay", summary.voiceDisplay)
        obj.put("smsRaw", summary.smsRaw)
        obj.put("smsDisplay", summary.smsDisplay)
        obj.put("accountTitle", summary.accountTitle)
        obj.put("connectionType", summary.connectionType)
        obj.put("fetchedAtMs", summary.fetchedAtMs)
        return obj.toString()
    }

    fun summaryFromJson(rawJson: String, fallbackFetchedAtMs: Long = 0L): GpBalanceSummary? {
        if (rawJson.isBlank()) return null
        return runCatching {
            val obj = JSONObject(rawJson)
            val mainBalance = if (obj.has("mainBalance") && !obj.isNull("mainBalance")) {
                parseDoubleElement(obj.opt("mainBalance"))
            } else {
                null
            }
            val parsedFetchedAt = obj.optLong("fetchedAtMs", 0L)
            GpBalanceSummary(
                mainBalance = mainBalance,
                mainBalanceText = obj.optString("mainBalanceText", "—"),
                internetAvailable = obj.optString("internetAvailable", "—"),
                voiceRaw = obj.optString("voiceRaw", ""),
                voiceDisplay = obj.optString("voiceDisplay", "—"),
                smsRaw = obj.optString("smsRaw", ""),
                smsDisplay = obj.optString("smsDisplay", "—"),
                accountTitle = obj.optString("accountTitle", ""),
                connectionType = obj.optString("connectionType", ""),
                fetchedAtMs = if (parsedFetchedAt > 0L) parsedFetchedAt else fallbackFetchedAtMs
            )
        }.getOrNull()
    }

    private fun primitiveString(value: Any?): String? {
        if (value == null || value === JSONObject.NULL || value is JSONObject || value is JSONArray) return null
        return value.toString().trim()
    }

    private fun parseDoubleElement(value: Any?): Double? {
        if (value == null || value === JSONObject.NULL) return null
        return when (value) {
            is Number -> value.toDouble()
            is String -> value.trim().toDoubleOrNull()
            else -> null
        }
    }

    private fun formatNumericOrString(value: Any?): String {
        if (value == null || value === JSONObject.NULL) return ""
        return when (value) {
            is Number -> {
                val d = value.toDouble()
                if (d % 1.0 == 0.0) d.toLong().toString() else value.toString().trim()
            }
            is String -> value.trim()
            else -> value.toString().trim()
        }
    }

    private fun elementToDisplayString(value: Any?): String {
        if (value == null || value === JSONObject.NULL) return ""
        return when (value) {
            is JSONObject, is JSONArray -> value.toString()
            else -> value.toString().trim()
        }
    }
}
