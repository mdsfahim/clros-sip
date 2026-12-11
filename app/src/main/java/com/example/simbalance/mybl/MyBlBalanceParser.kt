package com.example.simbalance.mybl

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

object MyBlBalanceParser {

    /**
     * Normalizes a Bangladesh mobile number into standard 11-digit local format (`01XXXXXXXXX`).
     * Accepts `01XXXXXXXXX`, `1XXXXXXXXX`, `8801XXXXXXXXX`, `+8801XXXXXXXXX`, or `008801XXXXXXXXX`
     * without operator-specific starting-digit restrictions (supports MNP).
     */
    fun normalizeBanglalinkMsisdn(raw: String): String? {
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
        val clean = normalizeBanglalinkMsisdn(localMsisdn) ?: return localMsisdn.filter { it.isDigit() }
        return "88$clean"
    }

    fun formatMsisdnDisplay(raw: String): String {
        val local = normalizeBanglalinkMsisdn(raw) ?: return raw.trim()
        return "${local.substring(0, 5)}-${local.substring(5)}"
    }

    /**
     * Extracts plain numeric amount (e.g. "42.50") from formatted currency text ("৳ 42.50", "Tk 42.50")
     * so SIM badge pills avoid duplicating the currency symbol.
     */
    fun extractPlainAmount(formattedBalance: String): String? {
        val trimmed = formattedBalance.trim()
        if (trimmed.isEmpty() || trimmed == "—") return null
        val cleaned = trimmed
            .replace("৳", "")
            .replace("BDT", "", ignoreCase = true)
            .replace("Tk.", "", ignoreCase = true)
            .replace("Tk", "", ignoreCase = true)
            .replace(",", "")
            .trim()
        return cleaned.takeIf { it.any(Char::isDigit) }
    }

    fun extractAuthTokens(jsonBody: String, fallbackMsisdn: String = ""): MyBlAuthTokens? {
        val root = parseObject(jsonBody) ?: return null
        val accessToken = (
            findFirstStringDeep(root, listOf("access_token", "accessToken"))
                ?: findFirstStringDeep(root, listOf("jwt", "id_token", "auth_token", "token"))
            ).orEmpty()
        if (accessToken.isBlank()) return null

        val refreshToken = findFirstStringDeep(
            root,
            listOf("refresh_token", "refreshToken")
        ).orEmpty()
        val msg = findFirstStringDeep(
            root,
            listOf("message", "msg", "status_message", "detail")
        ).orEmpty()
        val foundMsisdn = findFirstStringDeep(
            root,
            listOf("msisdn", "mobile", "phone", "phone_number")
        )?.let { normalizeBanglalinkMsisdn(it) ?: it } ?: fallbackMsisdn

        return MyBlAuthTokens(
            accessToken = accessToken,
            refreshToken = refreshToken,
            normalizedMsisdn = foundMsisdn,
            message = msg
        )
    }

    fun extractMessage(jsonBody: String): String? {
        val root = parseObject(jsonBody) ?: return null
        val primary = findFirstStringDeep(
            root,
            listOf("message", "error_description", "error", "msg", "detail", "status_message", "title")
        )?.takeIf { it.isNotBlank() }

        val details = extractValidationErrors(root)
        return when {
            !primary.isNullOrBlank() && details.isNotEmpty() -> {
                val joined = details.joinToString("; ")
                if (primary.contains(joined, ignoreCase = true)) primary else "$primary: $joined"
            }
            !primary.isNullOrBlank() -> primary
            details.isNotEmpty() -> details.joinToString("; ")
            else -> null
        }
    }

    fun extractOtpSendMetadata(jsonBody: String): Map<String, String> {
        val root = parseObject(jsonBody) ?: return emptyMap()
        val candidateKeys = listOf(
            "otp_token",
            "otpToken",
            "token",
            "token_key",
            "secret_token",
            "secretToken",
            "hash",
            "ref",
            "reference",
            "otp_id",
            "otpId",
            "request_id",
            "requestId",
            "session_id",
            "sessionId",
            "verification_id",
            "verificationId",
            "validation_id",
            "validationId",
            "key",
            "secret"
        )
        val captured = LinkedHashMap<String, String>()
        for (key in candidateKeys) {
            val found = findFirstStringDeep(root, listOf(key))
            if (!found.isNullOrBlank()) {
                captured[key] = found
            }
        }
        return captured
    }

    private fun extractValidationErrors(root: JSONObject): List<String> {
        val errorsElem = findElement(root, "errors") ?: return emptyList()
        val messages = LinkedHashSet<String>()
        when (errorsElem) {
            is JSONObject -> {
                val keys = errorsElem.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val value = errorsElem.opt(k)
                    when {
                        value is JSONArray -> {
                            for (i in 0 until value.length()) {
                                primitiveToCleanString(value.opt(i))?.let { messages.add(it) }
                            }
                        }
                        isJsonPrimitive(value) -> {
                            primitiveToCleanString(value)?.let { messages.add(it) }
                        }
                    }
                }
            }
            is JSONArray -> {
                for (i in 0 until errorsElem.length()) {
                    val item = errorsElem.opt(i)
                    when {
                        isJsonPrimitive(item) -> primitiveToCleanString(item)?.let { messages.add(it) }
                        item is JSONObject -> {
                            findFirstStringShallow(item, listOf("message", "msg", "detail"))
                                ?.let { messages.add(it) }
                        }
                    }
                }
            }
            else -> {
                if (isJsonPrimitive(errorsElem)) {
                    primitiveToCleanString(errorsElem)?.let { messages.add(it) }
                }
            }
        }
        return messages.toList()
    }

    fun parseBalanceDetails(
        jsonBody: String,
        fetchedAtMs: Long = System.currentTimeMillis()
    ): MyBlBalanceSummary? {
        val root = parseObject(jsonBody) ?: return null
        val payload = unwrapPayload(root)

        val mainBalanceRaw = findMainBalanceText(payload)
        val mainBalanceText = formatCurrencyIfNumeric(mainBalanceRaw)
        val expiryText = findMainBalanceExpiry(payload)
        val connectionType = findFirstStringDeep(
            payload,
            listOf("connection_type", "account_type", "sim_type", "user_type", "package_name", "plan_name")
        ).orEmpty()
        val loanRaw = findFirstScalarText(
            payload,
            listOf("emergency_balance", "loan_balance", "due_loan", "jhotpot_loan", "loan_amount", "loan")
        )
        val loanBalanceText = if (!loanRaw.isNullOrBlank() && loanRaw != "0" && loanRaw != "0.0" && loanRaw != "0.00") {
            formatCurrencyIfNumeric(loanRaw)
        } else {
            ""
        }

        val packs = mutableListOf<MyBlBalancePack>()
        val internetParts = mutableListOf<String>()
        val voiceParts = mutableListOf<String>()
        val smsParts = mutableListOf<String>()

        collectSectionPacks(payload, "internet", MyBlBalanceCategory.INTERNET, packs, internetParts)
        collectSectionPacks(payload, "data", MyBlBalanceCategory.INTERNET, packs, internetParts)
        collectSectionPacks(payload, "data_balance", MyBlBalanceCategory.INTERNET, packs, internetParts)
        collectSectionPacks(payload, "data_packs", MyBlBalanceCategory.INTERNET, packs, internetParts)
        collectSectionPacks(payload, "mb_balance", MyBlBalanceCategory.INTERNET, packs, internetParts)

        collectSectionPacks(payload, "voice", MyBlBalanceCategory.VOICE, packs, voiceParts)
        collectSectionPacks(payload, "minutes", MyBlBalanceCategory.VOICE, packs, voiceParts)
        collectSectionPacks(payload, "minute", MyBlBalanceCategory.VOICE, packs, voiceParts)
        collectSectionPacks(payload, "talktime", MyBlBalanceCategory.VOICE, packs, voiceParts)
        collectSectionPacks(payload, "voice_balance", MyBlBalanceCategory.VOICE, packs, voiceParts)

        collectSectionPacks(payload, "sms", MyBlBalanceCategory.SMS, packs, smsParts)
        collectSectionPacks(payload, "sms_balance", MyBlBalanceCategory.SMS, packs, smsParts)

        // Generic bundle/detail arrays that mix categories
        listOf("bundles", "details", "balances", "packs", "bonuses", "bonus", "items", "accounts")
            .forEach { arrayKey ->
                val elem = findElement(payload, arrayKey) ?: return@forEach
                when (elem) {
                    is JSONArray -> {
                        for (i in 0 until elem.length()) {
                            val item = elem.opt(i) ?: continue
                            parseGenericPackElement(item, null)?.let { pack ->
                                if (packs.none { it.title == pack.title && it.amountText == pack.amountText }) {
                                    packs.add(pack)
                                }
                                when (pack.category) {
                                    MyBlBalanceCategory.INTERNET -> if (internetParts.isEmpty()) internetParts.add(pack.amountText)
                                    MyBlBalanceCategory.VOICE -> if (voiceParts.isEmpty()) voiceParts.add(pack.amountText)
                                    MyBlBalanceCategory.SMS -> if (smsParts.isEmpty()) smsParts.add(pack.amountText)
                                    else -> Unit
                                }
                            }
                        }
                    }
                    is JSONObject -> {
                        val keys = elem.keys()
                        while (keys.hasNext()) {
                            val k = keys.next()
                            val v = elem.opt(k) ?: continue
                            val inferred = inferCategory(k)
                            parseGenericPackElement(v, formatKeyTitle(k), inferred)?.let { pack ->
                                if (packs.none { it.title == pack.title && it.amountText == pack.amountText }) {
                                    packs.add(pack)
                                }
                                when (pack.category) {
                                    MyBlBalanceCategory.INTERNET -> if (internetParts.isEmpty()) internetParts.add(pack.amountText)
                                    MyBlBalanceCategory.VOICE -> if (voiceParts.isEmpty()) voiceParts.add(pack.amountText)
                                    MyBlBalanceCategory.SMS -> if (smsParts.isEmpty()) smsParts.add(pack.amountText)
                                    else -> Unit
                                }
                            }
                        }
                    }
                }
            }

        val internetTotal = internetParts.firstOrNull().orEmpty().ifBlank {
            findScalarTotal(payload, listOf("total_internet", "internet_balance", "total_data", "remaining_data"), "MB")
        }
        val voiceTotal = voiceParts.firstOrNull().orEmpty().ifBlank {
            findScalarTotal(payload, listOf("total_voice", "voice_balance", "total_minutes", "remaining_minutes", "minutes"), "Min")
        }
        val smsTotal = smsParts.firstOrNull().orEmpty().ifBlank {
            findScalarTotal(payload, listOf("total_sms", "sms_balance", "remaining_sms", "sms"), "SMS")
        }

        // If everything structured is still blank, surface primitive top-level fields inside payload as packs
        if (mainBalanceText.isBlank() && internetTotal.isBlank() && voiceTotal.isBlank() && smsTotal.isBlank() && packs.isEmpty()) {
            val keys = payload.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = payload.opt(k)
                if (isJsonPrimitive(v) && k !in IGNORED_KEYS) {
                    val valueStr = primitiveToCleanString(v).orEmpty()
                    if (valueStr.isNotEmpty()) {
                        packs.add(
                            MyBlBalancePack(
                                title = formatKeyTitle(k),
                                amountText = valueStr,
                                category = inferCategory(k)
                            )
                        )
                    }
                }
            }
        }

        val hasAnyData = mainBalanceText.isNotBlank() ||
            internetTotal.isNotBlank() ||
            voiceTotal.isNotBlank() ||
            smsTotal.isNotBlank() ||
            loanBalanceText.isNotBlank() ||
            packs.isNotEmpty()

        if (!hasAnyData) return null

        return MyBlBalanceSummary(
            mainBalanceText = mainBalanceText.ifBlank { "—" },
            mainBalanceSubtitle = connectionType.ifBlank { "MyBL Account" },
            expiryText = expiryText,
            connectionType = connectionType,
            internetTotalText = internetTotal,
            voiceTotalText = voiceTotal,
            smsTotalText = smsTotal,
            loanBalanceText = loanBalanceText,
            packs = packs,
            rawJson = jsonBody,
            fetchedAtMs = fetchedAtMs
        )
    }

    private val IGNORED_KEYS = setOf("status", "status_code", "code", "success", "message", "msg")
    private val NON_BALANCE_CONTAINERS = setOf("paygo", "threshold", "roaming_balance", "roaming", "rate_cutter")
    private val EXPIRY_KEYS = listOf("expiry_date", "valid_till", "expire_date", "expired_at", "expires_in", "validity", "expiry")

    private fun parseObject(jsonBody: String): JSONObject? {
        val trimmed = jsonBody.trim()
        if (trimmed.isEmpty() || !trimmed.startsWith("{")) return null
        return try {
            JSONObject(trimmed)
        } catch (_: Throwable) {
            null
        }
    }

    private fun unwrapPayload(root: JSONObject): JSONObject {
        var current = root
        for (key in listOf("data", "result", "response")) {
            val child = current.optJSONObject(key)
            if (child != null) {
                current = child
            }
        }
        return current
    }

    private fun findMainBalanceText(obj: JSONObject): String {
        val candidateKeys = listOf(
            "main_balance",
            "core_balance",
            "account_balance",
            "total_balance",
            "remaining_balance",
            "balance_text",
            "balance",
            "main",
            "core",
            "amount"
        )
        for (key in candidateKeys) {
            val el = findElement(obj, key, excludedContainers = NON_BALANCE_CONTAINERS) ?: continue
            extractPrimaryValueText(el)?.let { if (it.isNotBlank()) return it }
        }
        return ""
    }

    private fun findMainBalanceExpiry(payload: JSONObject): String {
        val topExpiry = findFirstStringShallow(payload, EXPIRY_KEYS)?.takeUnless { it.startsWith("9999-") }
        if (!topExpiry.isNullOrBlank()) return topExpiry

        val balanceObj = payload.optJSONObject("balance")
        if (balanceObj != null) {
            val nestedBalanceObj = balanceObj.optJSONObject("remaining_balance")
                ?: balanceObj.optJSONObject("main_balance")
            if (nestedBalanceObj != null) {
                findFirstStringShallow(nestedBalanceObj, EXPIRY_KEYS)
                    ?.takeUnless { it.startsWith("9999-") }
                    ?.let { return it }
            }
            findFirstStringShallow(balanceObj, EXPIRY_KEYS)
                ?.takeUnless { it.startsWith("9999-") }
                ?.let { return it }
        }

        return findFirstStringDeep(payload, EXPIRY_KEYS)
            ?.takeUnless { it.startsWith("9999-") }
            .orEmpty()
    }

    private fun collectSectionPacks(
        payload: JSONObject,
        key: String,
        category: MyBlBalanceCategory,
        outPacks: MutableList<MyBlBalancePack>,
        outSummaries: MutableList<String>
    ) {
        val elem = findElement(payload, key, excludedContainers = NON_BALANCE_CONTAINERS) ?: return
        val unitDefault = when (category) {
            MyBlBalanceCategory.INTERNET -> "MB"
            MyBlBalanceCategory.VOICE -> "Min"
            MyBlBalanceCategory.SMS -> "SMS"
            else -> ""
        }
        when {
            isJsonPrimitive(elem) -> {
                val raw = primitiveToCleanString(elem).orEmpty()
                if (raw.isNotEmpty()) {
                    val formatted = formatPackAmount(raw, unitDefault, category)
                    outSummaries.add(formatted)
                }
            }
            elem is JSONObject -> {
                val amount = extractAmountWithUnit(elem, unitDefault, category)
                val expiry = findFirstStringShallow(elem, EXPIRY_KEYS)
                    ?.takeUnless { it.startsWith("9999-") }
                    .orEmpty()
                val title = findFirstStringShallow(elem, listOf("package_name", "title", "name", "pack_name", "label"))
                    ?.ifBlank { null }
                    ?: defaultCategoryTitle(category)
                if (amount.isNotBlank()) {
                    outSummaries.add(amount)
                    outPacks.add(
                        MyBlBalancePack(
                            title = title,
                            amountText = amount,
                            expiryText = expiry,
                            category = category
                        )
                    )
                }
                // Check nested list inside section object (e.g. internet.packs / internet.details)
                listOf("packs", "bundles", "details", "items", "list").forEach { nestedKey ->
                    val nested = elem.optJSONArray(nestedKey)
                    if (nested != null) {
                        for (i in 0 until nested.length()) {
                            val item = nested.opt(i) ?: continue
                            parseGenericPackElement(item, null, category)?.let { pack ->
                                if (outPacks.none { it.title == pack.title && it.amountText == pack.amountText }) {
                                    outPacks.add(pack)
                                }
                            }
                        }
                    }
                }
            }
            elem is JSONArray -> {
                val sectionPacks = mutableListOf<MyBlBalancePack>()
                val rawEntries = mutableListOf<Pair<Double, String>>()
                for (i in 0 until elem.length()) {
                    val item = elem.opt(i) ?: continue
                    parseGenericPackElement(item, null, category)?.let { pack ->
                        sectionPacks.add(pack)
                        outPacks.add(pack)
                        parseNumericValueAndUnit(item, unitDefault)?.let { rawEntries.add(it) }
                    }
                }
                if (outSummaries.isEmpty() && sectionPacks.isNotEmpty()) {
                    val summed = formatSummedSectionTotal(rawEntries, sectionPacks, category)
                    if (summed.isNotBlank()) {
                        outSummaries.add(summed)
                    }
                }
            }
        }
    }

    private fun parseGenericPackElement(
        elem: Any?,
        fallbackTitle: String?,
        forcedCategory: MyBlBalanceCategory? = null
    ): MyBlBalancePack? {
        if (elem == null || elem === JSONObject.NULL) return null
        if (isJsonPrimitive(elem)) {
            val valStr = primitiveToCleanString(elem).orEmpty()
            if (valStr.isEmpty()) return null
            val title = fallbackTitle ?: return null
            val cat = forcedCategory ?: inferCategory(title)
            return MyBlBalancePack(
                title = title,
                amountText = formatByCategory(valStr, cat),
                category = cat
            )
        }
        if (elem !is JSONObject) return null
        val title = findFirstStringShallow(
            elem,
            listOf("package_name", "title", "name", "pack_name", "bundle_name", "display_name", "label", "type", "balance_type")
        )?.ifBlank { null } ?: fallbackTitle ?: "Balance"
        val cat = forcedCategory ?: inferCategory("$title ${findFirstStringShallow(elem, listOf("unit", "category")).orEmpty()}")
        val defaultUnit = when (cat) {
            MyBlBalanceCategory.INTERNET -> "MB"
            MyBlBalanceCategory.VOICE -> "Min"
            MyBlBalanceCategory.SMS -> "SMS"
            else -> ""
        }
        val rawRemaining = findFirstStringShallow(
            elem,
            listOf(
                "remaining_text",
                "balance_text",
                "amount_text",
                "remaining",
                "available",
                "remaining_balance",
                "balance",
                "value",
                "amount",
                "total",
                "volume"
            )
        ).orEmpty()
        if (rawRemaining.isBlank()) return null

        val rawTotal = findFirstStringShallow(elem, listOf("total", "total_volume", "total_amount", "original"))
        val remNum = rawRemaining.toDoubleOrNull()
        val totalNum = rawTotal?.toDoubleOrNull()
        // Skip Banglalink 0/0 placeholder slots (e.g. BONUS with remaining=0 and total=0)
        if (remNum != null && remNum <= 0.0 && (totalNum == null || totalNum <= 0.0)) {
            return null
        }

        val explicitUnit = findFirstStringShallow(elem, listOf("unit", "uom", "measure_unit")).orEmpty()
        val unitToUse = explicitUnit.ifBlank { defaultUnit }
        val amountText = formatPackAmount(rawRemaining, unitToUse, cat)
        val subtitle = if (!rawTotal.isNullOrBlank()) "of ${formatPackAmount(rawTotal, unitToUse, cat)}" else ""
        val expiry = findFirstStringShallow(elem, EXPIRY_KEYS)
            ?.takeUnless { it.startsWith("9999-") }
            .orEmpty()

        return MyBlBalancePack(
            title = title,
            amountText = if (cat == MyBlBalanceCategory.MAIN || cat == MyBlBalanceCategory.LOAN) {
                formatCurrencyIfNumeric(amountText)
            } else {
                amountText
            },
            subtitle = subtitle,
            expiryText = expiry,
            category = cat
        )
    }

    private fun extractAmountWithUnit(
        obj: JSONObject,
        defaultUnit: String,
        category: MyBlBalanceCategory = MyBlBalanceCategory.OTHER
    ): String {
        val rawAmount = findFirstStringShallow(
            obj,
            listOf(
                "remaining_text",
                "balance_text",
                "amount_text",
                "remaining",
                "available",
                "remaining_balance",
                "balance",
                "value",
                "amount",
                "total",
                "volume"
            )
        ).orEmpty()
        if (rawAmount.isBlank()) return ""
        val explicitUnit = findFirstStringShallow(obj, listOf("unit", "uom", "measure_unit")).orEmpty()
        val unitToUse = explicitUnit.ifBlank { defaultUnit }
        return formatPackAmount(rawAmount, unitToUse, category)
    }

    private fun formatPackAmount(raw: String, unit: String, category: MyBlBalanceCategory): String {
        val trimmed = raw.trim()
        val num = trimmed.toDoubleOrNull() ?: return appendUnitIfNumeric(trimmed, unit)
        if (category == MyBlBalanceCategory.INTERNET && unit.equals("MB", ignoreCase = true) && num >= 3072.0) {
            return String.format(Locale.US, "%.2f GB", num / 1024.0)
        }
        return appendUnitIfNumeric(trimmed, unit)
    }

    private fun parseNumericValueAndUnit(elem: Any?, defaultUnit: String): Pair<Double, String>? {
        if (elem !is JSONObject) return null
        val raw = findFirstStringShallow(
            elem,
            listOf("remaining", "available", "remaining_balance", "balance", "value", "amount", "total", "volume")
        ) ?: return null
        val num = raw.toDoubleOrNull() ?: return null
        val unit = findFirstStringShallow(elem, listOf("unit", "uom", "measure_unit"))?.ifBlank { null } ?: defaultUnit
        return num to unit
    }

    private fun formatSummedSectionTotal(
        entries: List<Pair<Double, String>>,
        sectionPacks: List<MyBlBalancePack>,
        category: MyBlBalanceCategory
    ): String {
        if (entries.size <= 1) {
            return sectionPacks.firstOrNull()?.amountText.orEmpty()
        }
        return when (category) {
            MyBlBalanceCategory.INTERNET -> {
                val totalMb = entries.sumOf { (value, unit) ->
                    when (unit.uppercase(Locale.US)) {
                        "GB" -> value * 1024.0
                        "TB" -> value * 1024.0 * 1024.0
                        "KB" -> value / 1024.0
                        else -> value
                    }
                }
                if (totalMb >= 3072.0 || entries.any { it.second.equals("GB", ignoreCase = true) }) {
                    String.format(Locale.US, "%.2f GB", totalMb / 1024.0)
                } else {
                    formatCompactNumber(totalMb) + " MB"
                }
            }
            MyBlBalanceCategory.VOICE -> {
                val totalMin = entries.sumOf { (value, _) -> value }
                val preferredUnit = entries.firstOrNull()?.second?.ifBlank { null } ?: "Min"
                "${formatCompactNumber(totalMin)} $preferredUnit"
            }
            MyBlBalanceCategory.SMS -> {
                val totalSms = entries.sumOf { (value, _) -> value }
                val preferredUnit = entries.firstOrNull()?.second?.ifBlank { null } ?: "SMS"
                "${formatCompactNumber(totalSms)} $preferredUnit"
            }
            else -> sectionPacks.firstOrNull()?.amountText.orEmpty()
        }
    }

    private fun formatCompactNumber(value: Double): String {
        val rounded = kotlin.math.round(value)
        return if (kotlin.math.abs(value - rounded) < 0.005) {
            rounded.toLong().toString()
        } else {
            String.format(Locale.US, "%.2f", value)
        }
    }

    private fun findScalarTotal(obj: JSONObject, keys: List<String>, defaultUnit: String): String {
        val raw = findFirstScalarText(obj, keys) ?: return ""
        return appendUnitIfNumeric(raw, defaultUnit)
    }

    private fun extractPrimaryValueText(el: Any?, depth: Int = 0): String? {
        if (el == null || el === JSONObject.NULL) return null
        return when {
            isJsonPrimitive(el) -> primitiveToCleanString(el)
            el is JSONObject -> {
                val scalar = findFirstStringShallow(
                    el,
                    listOf("balance_text", "text", "remaining", "amount", "balance", "value", "total", "available")
                )
                if (!scalar.isNullOrBlank()) return scalar
                if (depth < 2) {
                    for (nestedKey in listOf("remaining_balance", "main_balance", "core_balance", "account_balance", "available_balance")) {
                        val nested = el.opt(nestedKey)?.takeIf { it !== JSONObject.NULL } ?: continue
                        extractPrimaryValueText(nested, depth + 1)?.let { return it }
                    }
                }
                null
            }
            else -> null
        }
    }

    private fun formatByCategory(raw: String, category: MyBlBalanceCategory): String = when (category) {
        MyBlBalanceCategory.MAIN, MyBlBalanceCategory.LOAN -> formatCurrencyIfNumeric(raw)
        MyBlBalanceCategory.INTERNET -> formatPackAmount(raw, "MB", MyBlBalanceCategory.INTERNET)
        MyBlBalanceCategory.VOICE -> appendUnitIfNumeric(raw, "Min")
        MyBlBalanceCategory.SMS -> appendUnitIfNumeric(raw, "SMS")
        MyBlBalanceCategory.OTHER -> raw
    }

    internal fun formatCurrencyIfNumeric(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        if (trimmed.contains("৳") || trimmed.contains("BDT", ignoreCase = true) || trimmed.contains("Tk", ignoreCase = true)) {
            return trimmed
        }
        val num = trimmed.toDoubleOrNull()
        return if (num != null) {
            "৳ ${String.format(Locale.US, "%.2f", num)}"
        } else {
            trimmed
        }
    }

    private fun appendUnitIfNumeric(raw: String, unit: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || unit.isBlank()) return trimmed
        if (trimmed.any { it.isLetter() } || trimmed.contains("৳")) return trimmed
        return "$trimmed $unit"
    }

    private fun inferCategory(hint: String): MyBlBalanceCategory {
        val lower = hint.lowercase(Locale.US)
        return when {
            lower.contains("main") || lower.contains("core") || lower.contains("tk") || lower.contains("bdt") -> MyBlBalanceCategory.MAIN
            lower.contains("internet") || lower.contains("data") || lower.contains("mb") || lower.contains("gb") || lower.contains("4g") -> MyBlBalanceCategory.INTERNET
            lower.contains("voice") || lower.contains("min") || lower.contains("talk") || lower.contains("call") -> MyBlBalanceCategory.VOICE
            lower.contains("sms") || lower.contains("message") -> MyBlBalanceCategory.SMS
            lower.contains("loan") || lower.contains("emergency") || lower.contains("jhotpot") -> MyBlBalanceCategory.LOAN
            else -> MyBlBalanceCategory.OTHER
        }
    }

    private fun defaultCategoryTitle(category: MyBlBalanceCategory): String = when (category) {
        MyBlBalanceCategory.MAIN -> "Main Balance"
        MyBlBalanceCategory.INTERNET -> "Internet Balance"
        MyBlBalanceCategory.VOICE -> "Voice Minutes"
        MyBlBalanceCategory.SMS -> "SMS Balance"
        MyBlBalanceCategory.LOAN -> "Emergency Loan"
        MyBlBalanceCategory.OTHER -> "Balance"
    }

    private fun formatKeyTitle(key: String): String =
        key.split('_', '-')
            .filter { it.isNotBlank() }
            .joinToString(" ") { part ->
                part.replaceFirstChar { ch -> if (ch.isLowerCase()) ch.titlecase(Locale.US) else ch.toString() }
            }

    private fun findElement(
        root: JSONObject,
        key: String,
        excludedContainers: Set<String> = emptySet()
    ): Any? {
        root.opt(key)?.takeIf { it !== JSONObject.NULL }?.let { return it }
        val keys = root.keys()
        while (keys.hasNext()) {
            val entryKey = keys.next()
            if (entryKey in excludedContainers) continue
            val value = root.opt(entryKey)
            if (value is JSONObject) {
                value.opt(key)?.takeIf { it !== JSONObject.NULL }?.let { return it }
            }
        }
        return null
    }

    private fun findFirstScalarText(obj: JSONObject, keys: List<String>): String? {
        for (k in keys) {
            val el = findElement(obj, k, excludedContainers = NON_BALANCE_CONTAINERS) ?: continue
            if (isJsonPrimitive(el)) {
                val txt = primitiveToCleanString(el)
                if (!txt.isNullOrEmpty()) return txt
            }
        }
        return null
    }

    private fun findFirstStringShallow(obj: JSONObject, keys: List<String>): String? {
        for (k in keys) {
            val el = obj.opt(k) ?: continue
            if (isJsonPrimitive(el)) {
                val str = primitiveToCleanString(el)
                if (!str.isNullOrEmpty()) return str
            }
        }
        return null
    }

    private fun findFirstStringDeep(root: JSONObject, keys: List<String>): String? {
        val queue = ArrayDeque<JSONObject>()
        queue.add(root)
        while (queue.isNotEmpty()) {
            val curr = queue.removeFirst()
            for (k in keys) {
                val el = curr.opt(k) ?: continue
                if (isJsonPrimitive(el)) {
                    val value = primitiveToCleanString(el)
                    if (!value.isNullOrEmpty()) return value
                } else if (el is JSONArray) {
                    for (i in 0 until el.length()) {
                        val item = el.opt(i)
                        if (isJsonPrimitive(item)) {
                            val firstPrimitive = primitiveToCleanString(item)
                            if (!firstPrimitive.isNullOrEmpty()) return firstPrimitive
                        }
                    }
                }
            }
            val entryKeys = curr.keys()
            while (entryKeys.hasNext()) {
                val entryKey = entryKeys.next()
                if (entryKey in NON_BALANCE_CONTAINERS) continue
                when (val child = curr.opt(entryKey)) {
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

    private fun isJsonPrimitive(value: Any?): Boolean =
        value != null &&
            value !== JSONObject.NULL &&
            value !is JSONObject &&
            value !is JSONArray

    private fun primitiveToCleanString(value: Any?): String? {
        if (!isJsonPrimitive(value)) return null
        return value.toString().trim().takeIf { it.isNotEmpty() }
    }
}
