package com.clros.simbalance.cirkle

import org.json.JSONArray
import org.json.JSONObject

sealed interface CirkleActionParseResult {
    data class Success(val payload: JSONObject) : CirkleActionParseResult
    data class ActionError(val message: String) : CirkleActionParseResult
    data class Unreadable(val message: String) : CirkleActionParseResult
}

object CirkleBalanceParser {

    /**
     * Normalizes a Bangladesh mobile number into standard 11-digit local format (`01XXXXXXXXX`).
     * Supports MNP numbers across all 01X prefixes.
     */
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
        return if (local.length == 11 && local.startsWith("01")) local else null
    }

    fun toInternationalMsisdn(localMsisdn: String): String {
        val clean = normalizeMsisdn(localMsisdn) ?: return localMsisdn.filter { it.isDigit() }
        return "88$clean"
    }

    fun formatMsisdnDisplay(raw: String): String {
        val local = normalizeMsisdn(raw) ?: return raw.trim()
        return "${local.substring(0, 5)}-${local.substring(5)}"
    }

    fun isValidSixDigitOtp(otp: String): Boolean {
        val clean = otp.trim()
        return clean.length == 6 && clean.all { it.isDigit() }
    }

    fun normalizeBaseUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim().trimEnd('/')
        if (trimmed.isBlank()) return DEFAULT_CIRKLE_BASE_URL
        return if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "https://$trimmed"
        }
    }

    fun extractMessage(jsonBody: String): String? {
        val obj = parseObject(jsonBody) ?: return null
        return extractMessage(obj) ?: extractMessageDeep(obj)
    }

    fun extractMessage(obj: JSONObject): String? {
        val keys = listOf("message", "error_description", "error", "msg", "detail", "status_message", "title")
        for (k in keys) {
            val v = cleanString(obj, k)
            if (v.isNotBlank()) return v
        }
        return null
    }

    /**
     * Parses a Next.js App Router RSC `text/x-component` response (`index:json`)
     * or a direct JSON payload containing `"success"`.
     */
    fun parseActionResponse(
        responseText: String,
        httpCode: Int = 200
    ): CirkleActionParseResult {
        for (line in responseText.lineSequence()) {
            val sepIdx = line.indexOf(':')
            if (sepIdx < 0) continue
            val payload = line.substring(sepIdx + 1)
            val obj = parseObject(payload) ?: continue
            val ok = readBooleanOrNull(obj, "success") ?: continue
            return if (!ok) {
                CirkleActionParseResult.ActionError(
                    message = extractMessage(obj) ?: "Cirkle action failed."
                )
            } else {
                CirkleActionParseResult.Success(obj)
            }
        }

        // Fallback if plain JSON was returned directly
        val directObj = parseObject(responseText)
        if (directObj != null) {
            val ok = readBooleanOrNull(directObj, "success")
            if (ok != null) {
                return if (!ok) {
                    CirkleActionParseResult.ActionError(
                        message = extractMessage(directObj) ?: "Cirkle action failed."
                    )
                } else {
                    CirkleActionParseResult.Success(directObj)
                }
            }
        }

        return CirkleActionParseResult.Unreadable(
            "Could not read Cirkle's response (HTTP $httpCode). The site may have changed its login flow."
        )
    }

    /**
     * Extracts a human-readable error message from a Next.js RSC stream (`1:{...}` or `1:E{...}`),
     * direct JSON payload, or concise plain-text error response.
     */
    fun extractErrorMessage(responseText: String): String? {
        val trimmed = responseText.trim()
        if (trimmed.isEmpty()) return null

        for (line in trimmed.lineSequence()) {
            val sepIdx = line.indexOf(':')
            if (sepIdx < 0) continue
            val rawPayload = line.substring(sepIdx + 1).trim()
            val jsonCandidate = if (rawPayload.startsWith("E{")) rawPayload.drop(1) else rawPayload
            val obj = parseObject(jsonCandidate) ?: continue
            val msg = extractMessage(obj)
                ?: obj.optJSONObject("data")?.let { extractMessage(it) }
            if (!msg.isNullOrBlank()) return msg
        }

        extractMessage(trimmed)?.takeIf { it.isNotBlank() }?.let { return it }

        val looksLikeHtml = trimmed.startsWith("<!", ignoreCase = true) ||
            trimmed.startsWith("<html", ignoreCase = true) ||
            trimmed.contains("<body", ignoreCase = true) ||
            trimmed.contains("<script", ignoreCase = true)
        if (!looksLikeHtml && trimmed.length <= 240 && !trimmed.startsWith("0:{")) {
            val cleanPlain = trimmed
                .replace(Regex("[\\r\\n\\t]+"), " ")
                .replace(Regex("\\s{2,}"), " ")
                .trim()
            if (cleanPlain.isNotEmpty() && cleanPlain.any { it.isLetterOrDigit() }) {
                return cleanPlain
            }
        }
        return null
    }

    fun parseDashboard(
        jsonBody: String,
        fetchedAtMs: Long = System.currentTimeMillis()
    ): CirkleBalanceSummary? {
        val root = when (val parsed = parseActionResponse(jsonBody)) {
            is CirkleActionParseResult.Success -> parsed.payload
            is CirkleActionParseResult.ActionError -> return null
            is CirkleActionParseResult.Unreadable -> parseObject(jsonBody) ?: return null
        }

        val ok = readBooleanOrNull(root, "success")
        if (ok == false && !root.has("data")) return null

        val data = root.optJSONObject("data")
            ?: root.optJSONObject("result")
            ?: root

        return parseDashboardDataObject(data, rawJson = root.toString(), fetchedAtMs = fetchedAtMs)
    }

    fun parseDashboardDataObject(
        data: JSONObject,
        rawJson: String = data.toString(),
        fetchedAtMs: Long = System.currentTimeMillis()
    ): CirkleBalanceSummary? {
        val available = cleanString(data, "availableBalance")
        val mainBalance = getDoubleOrNull(data, "mainBalance")
            ?: getDoubleOrNull(data, "main_balance")
            ?: getDoubleOrNull(data, "core_balance")
        val balanceUnit = cleanString(data, "balanceUnit").ifBlank { "৳" }
        val validity = cleanString(data, "balanceValidity")
            .ifBlank { cleanString(data, "balance_validity") }
            .ifBlank { cleanString(data, "expiry_date") }

        val internetBalance = getDoubleOrNull(data, "internetBalance")
            ?: getDoubleOrNull(data, "internet_balance")
        val internetBalanceStr = cleanString(data, "internetBalanceStr")
            .ifBlank { cleanString(data, "internet_balance_str") }
        val internetUnit = cleanString(data, "internetUnit").ifBlank { "GB" }

        val voiceBalance = getIntOrNull(data, "voiceBalance")
            ?: getIntOrNull(data, "voice_balance")
        val voiceUnit = cleanString(data, "voiceUnit").ifBlank { "Mins" }

        val smsBalance = getIntOrNull(data, "smsBalance")
            ?: getIntOrNull(data, "sms_balance")
        val smsUnit = cleanString(data, "smsUnit").ifBlank { "SMS" }

        val points = getIntOrNull(data, "points")
            ?: getIntOrNull(data, "loyaltyPoints")
        val loyaltyCategory = cleanString(data, "loyaltyCategory")
            .ifBlank { cleanString(data, "loyalty_category") }
            .ifBlank { cleanString(data, "tier") }

        val hasAnyMetric = mainBalance != null ||
            internetBalance != null ||
            internetBalanceStr.isNotBlank() ||
            voiceBalance != null ||
            smsBalance != null ||
            points != null ||
            loyaltyCategory.isNotBlank() ||
            validity.isNotBlank() ||
            available.isNotBlank()

        if (!hasAnyMetric) return null

        return CirkleBalanceSummary(
            mainBalance = mainBalance,
            balanceUnit = balanceUnit,
            availableBalance = available,
            balanceValidity = validity,
            internetBalance = internetBalance,
            internetBalanceStr = internetBalanceStr,
            internetUnit = internetUnit,
            voiceBalance = voiceBalance,
            voiceUnit = voiceUnit,
            smsBalance = smsBalance,
            smsUnit = smsUnit,
            points = points,
            loyaltyCategory = loyaltyCategory,
            rawJson = rawJson,
            fetchedAtMs = fetchedAtMs
        )
    }

    private fun parseObject(jsonBody: String): JSONObject? {
        val trimmed = jsonBody.trim()
        if (trimmed.isEmpty() || !trimmed.startsWith("{")) return null
        return try {
            JSONObject(trimmed)
        } catch (_: Throwable) {
            null
        }
    }

    private fun extractMessageDeep(root: JSONObject): String? {
        val keys = listOf("message", "error_description", "error", "msg", "detail", "status_message", "title")
        val queue = ArrayDeque<JSONObject>()
        queue.add(root)
        while (queue.isNotEmpty()) {
            val curr = queue.removeFirst()
            for (k in keys) {
                val found = cleanString(curr, k)
                if (found.isNotBlank()) return found
            }
            val entryKeys = curr.keys()
            while (entryKeys.hasNext()) {
                val key = entryKeys.next()
                when (val child = curr.opt(key)) {
                    is JSONObject -> queue.add(child)
                    is JSONArray -> {
                        for (i in 0 until child.length()) {
                            val item = child.opt(i)
                            if (item is JSONObject) queue.add(item)
                        }
                    }
                }
            }
        }
        return null
    }

    private fun readBooleanOrNull(obj: JSONObject, key: String): Boolean? {
        if (!obj.has(key)) return null
        val value = obj.opt(key) ?: return null
        return when (value) {
            is Boolean -> value
            is String -> when (value.trim().lowercase()) {
                "true" -> true
                "false" -> false
                else -> null
            }
            else -> null
        }
    }

    private fun cleanString(obj: JSONObject, key: String): String {
        if (!obj.has(key)) return ""
        val value = obj.opt(key) ?: return ""
        if (value === JSONObject.NULL || value is JSONObject || value is JSONArray) return ""
        val raw = value.toString().trim()
        if (raw.isEmpty() ||
            raw.equals("\$undefined", ignoreCase = true) ||
            raw.equals("undefined", ignoreCase = true) ||
            raw.equals("null", ignoreCase = true)
        ) {
            return ""
        }
        return raw
    }

    private fun getDoubleOrNull(obj: JSONObject, key: String): Double? {
        val str = cleanString(obj, key)
        if (str.isEmpty()) return null
        return str.toDoubleOrNull()
    }

    private fun getIntOrNull(obj: JSONObject, key: String): Int? {
        val str = cleanString(obj, key)
        if (str.isEmpty()) return null
        return str.toIntOrNull() ?: str.toDoubleOrNull()?.toInt()
    }
}
