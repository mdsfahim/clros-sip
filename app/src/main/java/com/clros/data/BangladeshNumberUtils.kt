package com.clros.data

import com.clros.data.local.CallDirection
import com.clros.data.local.CallLogEntity

/**
 * Bangladesh-aware phone number normalization, short/full carrier & international country
 * identification, and standardized call log status/timer formatting for CLros Phone.
 *
 * Ensures country-code and formatting variants such as:
 * - `+880 1846-567655`, `01846567655`, `01846-567655` -> canonical `01846567655`
 *   (Short: `ROBI • BD`, Full: `Robi • BD`)
 * - `+880 9649-200610`, `0 9649-200610`, `09649200610` -> canonical `09649200610`
 *   (Short: `SIP • BD`, Full: `SIP • BD`)
 * - Non-Bangladesh international numbers (`+1`, `+91`, `+44`, `+971`, etc.) resolve to their
 *   country name based on dialing prefix.
 */
object BangladeshNumberUtils {

    private data class CountryPrefixEntry(
        val prefix: String,
        val shortName: String,
        val fullName: String = shortName,
        val minTotalDigits: Int,
        val maxTotalDigits: Int = minTotalDigits
    )

    // Sorted longest-prefix first for unambiguous longest-prefix international lookup.
    // minTotalDigits..maxTotalDigits represent total international digits (country code + subscriber number).
    private val InternationalCountryPrefixes: List<CountryPrefixEntry> = listOf(
        CountryPrefixEntry("880", "Bangladesh", "Bangladesh", 13, 13),
        CountryPrefixEntry("971", "UAE", "United Arab Emirates", 12, 12),
        CountryPrefixEntry("966", "Saudi Arabia", "Saudi Arabia", 12, 12),
        CountryPrefixEntry("974", "Qatar", "Qatar", 11, 11),
        CountryPrefixEntry("968", "Oman", "Oman", 11, 11),
        CountryPrefixEntry("965", "Kuwait", "Kuwait", 11, 11),
        CountryPrefixEntry("973", "Bahrain", "Bahrain", 11, 11),
        CountryPrefixEntry("977", "Nepal", "Nepal", 13, 13),
        CountryPrefixEntry("975", "Bhutan", "Bhutan", 11, 11),
        CountryPrefixEntry("960", "Maldives", "Maldives", 10, 10),
        CountryPrefixEntry("962", "Jordan", "Jordan", 12, 12),
        CountryPrefixEntry("961", "Lebanon", "Lebanon", 10, 11),
        CountryPrefixEntry("964", "Iraq", "Iraq", 13, 13),
        CountryPrefixEntry("967", "Yemen", "Yemen", 12, 12),
        CountryPrefixEntry("852", "Hong Kong", "Hong Kong", 11, 11),
        CountryPrefixEntry("853", "Macau", "Macau", 11, 11),
        CountryPrefixEntry("886", "Taiwan", "Taiwan", 12, 12),
        CountryPrefixEntry("855", "Cambodia", "Cambodia", 11, 12),
        CountryPrefixEntry("856", "Laos", "Laos", 11, 13),
        CountryPrefixEntry("673", "Brunei", "Brunei", 10, 10),
        CountryPrefixEntry("353", "Ireland", "Ireland", 12, 12),
        CountryPrefixEntry("351", "Portugal", "Portugal", 12, 12),
        CountryPrefixEntry("358", "Finland", "Finland", 12, 13),
        CountryPrefixEntry("420", "Czechia", "Czechia", 12, 12),
        CountryPrefixEntry("380", "Ukraine", "Ukraine", 12, 12),
        CountryPrefixEntry("234", "Nigeria", "Nigeria", 13, 13),
        CountryPrefixEntry("254", "Kenya", "Kenya", 12, 12),
        CountryPrefixEntry("212", "Morocco", "Morocco", 12, 12),
        CountryPrefixEntry("213", "Algeria", "Algeria", 12, 12),
        CountryPrefixEntry("216", "Tunisia", "Tunisia", 11, 11),
        CountryPrefixEntry("91", "India", "India", 12, 12),
        CountryPrefixEntry("92", "Pakistan", "Pakistan", 12, 12),
        CountryPrefixEntry("94", "Sri Lanka", "Sri Lanka", 11, 11),
        CountryPrefixEntry("95", "Myanmar", "Myanmar", 10, 12),
        CountryPrefixEntry("93", "Afghanistan", "Afghanistan", 11, 11),
        CountryPrefixEntry("98", "Iran", "Iran", 12, 12),
        CountryPrefixEntry("90", "Turkey", "Turkey", 12, 12),
        CountryPrefixEntry("44", "UK", "United Kingdom", 12, 12),
        CountryPrefixEntry("60", "Malaysia", "Malaysia", 11, 12),
        CountryPrefixEntry("65", "Singapore", "Singapore", 10, 10),
        CountryPrefixEntry("61", "Australia", "Australia", 11, 11),
        CountryPrefixEntry("64", "New Zealand", "New Zealand", 10, 12),
        CountryPrefixEntry("62", "Indonesia", "Indonesia", 11, 14),
        CountryPrefixEntry("63", "Philippines", "Philippines", 12, 12),
        CountryPrefixEntry("66", "Thailand", "Thailand", 11, 11),
        CountryPrefixEntry("84", "Vietnam", "Vietnam", 11, 12),
        CountryPrefixEntry("86", "China", "China", 13, 13),
        CountryPrefixEntry("81", "Japan", "Japan", 11, 12),
        CountryPrefixEntry("82", "South Korea", "South Korea", 11, 12),
        CountryPrefixEntry("49", "Germany", "Germany", 12, 13),
        CountryPrefixEntry("33", "France", "France", 11, 11),
        CountryPrefixEntry("39", "Italy", "Italy", 11, 12),
        CountryPrefixEntry("34", "Spain", "Spain", 11, 11),
        CountryPrefixEntry("31", "Netherlands", "Netherlands", 11, 11),
        CountryPrefixEntry("32", "Belgium", "Belgium", 10, 11),
        CountryPrefixEntry("41", "Switzerland", "Switzerland", 11, 11),
        CountryPrefixEntry("43", "Austria", "Austria", 12, 13),
        CountryPrefixEntry("45", "Denmark", "Denmark", 10, 10),
        CountryPrefixEntry("46", "Sweden", "Sweden", 11, 11),
        CountryPrefixEntry("47", "Norway", "Norway", 10, 10),
        CountryPrefixEntry("48", "Poland", "Poland", 11, 11),
        CountryPrefixEntry("30", "Greece", "Greece", 12, 12),
        CountryPrefixEntry("40", "Romania", "Romania", 11, 11),
        CountryPrefixEntry("36", "Hungary", "Hungary", 10, 11),
        CountryPrefixEntry("20", "Egypt", "Egypt", 11, 12),
        CountryPrefixEntry("27", "South Africa", "South Africa", 11, 11),
        CountryPrefixEntry("55", "Brazil", "Brazil", 12, 13),
        CountryPrefixEntry("52", "Mexico", "Mexico", 12, 12),
        CountryPrefixEntry("54", "Argentina", "Argentina", 12, 13),
        CountryPrefixEntry("57", "Colombia", "Colombia", 12, 12),
        CountryPrefixEntry("56", "Chile", "Chile", 11, 11),
        CountryPrefixEntry("1", "USA / Canada", "USA / Canada", 11, 11),
        CountryPrefixEntry("7", "Russia", "Russia", 11, 11)
    ).sortedByDescending { it.prefix.length }

    /**
     * Strips formatting characters and converts Bangladesh `+880` / `880` / `00880` prefixes
     * into canonical local 11-digit keys (`01XXXXXXXXX` or `096XXXXXXXX`).
     */
    fun canonicalKey(raw: String): String {
        val digits = raw.filter { it.isDigit() }
        if (digits.isEmpty()) return ""

        return when {
            digits.startsWith("00880") && digits.length >= 14 -> {
                val local = "0" + digits.drop(5)
                if (isBangladeshLocalPrefix(local)) local else digits
            }
            digits.startsWith("880") && digits.length >= 12 -> {
                val local = "0" + digits.drop(3)
                if (isBangladeshLocalPrefix(local)) local else digits
            }
            digits.length == 10 && (
                (digits.startsWith("1") && digits[1] in '3'..'9') ||
                    digits.startsWith("96")
                ) -> "0$digits"
            else -> digits
        }
    }

    /**
     * Returns true when two raw phone strings represent the same subscriber number, treating
     * Bangladesh `+880`, `00880`, `880`, and local `01`/`096` variants as identical.
     */
    fun numbersMatch(a: String, b: String): Boolean {
        val keyA = canonicalKey(a)
        val keyB = canonicalKey(b)
        if (keyA.isEmpty() || keyB.isEmpty()) return false
        if (keyA == keyB) return true
        return keyA.length >= 10 && keyB.length >= 10 && keyA.takeLast(10) == keyB.takeLast(10)
    }

    /**
     * Compact label for Recent Calls & Dialpad:
     * - Bangladesh numbers (exact complete length only: 11 local, 13 with +880/880, 15 with 00880):
     *   `GP • BD`, `BL • BD`, `Teletalk • BD`, `Circle • BD`, `ROBI • BD`, `SIP • BD`
     * - Non-Bangladesh international numbers (`+...` or `00...` matching standard country length):
     *   country name only (e.g., `India`, `USA / Canada`, `UK`, `UAE`).
     */
    fun detectOperatorBadge(raw: String): String? {
        val bdShort = detectBangladeshCarrier(raw, fullName = false)
        if (bdShort != null) return bdShort
        return detectInternationalCountry(raw, fullName = false)
    }

    /**
     * Expanded label for Contact Details & Call Details pages:
     * - Bangladesh numbers (exact complete length only):
     *   `Grameenphone • BD`, `Banglalink • BD`, `Teletalk • BD`, `Circle • BD`, `Robi • BD`, `SIP • BD`
     * - Non-Bangladesh international numbers (`+...` or `00...` matching standard country length):
     *   full country name (e.g., `India`, `United Kingdom`, `United Arab Emirates`).
     */
    fun detectFullOperatorBadge(raw: String): String? {
        val bdFull = detectBangladeshCarrier(raw, fullName = true)
        if (bdFull != null) return bdFull
        return detectInternationalCountry(raw, fullName = true)
    }

    private data class SipOperatorEntry(
        val shortName: String,
        val fullName: String
    )

    private val BangladeshSipPrefixMap: Map<String, SipOperatorEntry> = mapOf(
        "09653" to SipOperatorEntry("AAMRA", "AAMRA"),
        "09622" to SipOperatorEntry("ACCESSTEL", "ACCESSTEL"),
        "09610" to SipOperatorEntry("ADN-OrbiTalk", "ADN-OrbiTalk"),
        "09606" to SipOperatorEntry("AgniTalk", "AgniTalk"),
        "09699" to SipOperatorEntry("Alo", "Alo Communications"),
        "09666" to SipOperatorEntry("BDcom-Kothon", "BDcom-Kothon"),
        "09637" to SipOperatorEntry("BDIEX", "BDIEX"),
        "09609" to SipOperatorEntry("BEXIMCO", "BEXIMCO"),
        "09677" to SipOperatorEntry("BRACKNet", "BRACKNet Ltd."),
        "09695" to SipOperatorEntry("Alaap", "Alaap"),
        "09696" to SipOperatorEntry("Alaap", "Alaap"),
        "09697" to SipOperatorEntry("Alaap", "Alaap"),
        "09698" to SipOperatorEntry("Alaap", "Alaap"),
        "09601" to SipOperatorEntry("BTS", "BTS"),
        "09646" to SipOperatorEntry("CCL", "CCL"),
        "09619" to SipOperatorEntry("COLBD", "COLBD"),
        "09669" to SipOperatorEntry("Connect BD", "CONNECT BD"),
        "09611" to SipOperatorEntry("Amber IT", "Amber IT"),
        "09656" to SipOperatorEntry("Dot Net", "Dot Internet"),
        "09604" to SipOperatorEntry("FUSIONNET", "FUSIONNET"),
        "09650" to SipOperatorEntry("GLOVAL", "GLOVAL VOICE.COM"),
        "09618" to SipOperatorEntry("Grameen", "GrameenCyberNet"),
        "09613" to SipOperatorEntry("HRC", "HRC"),
        "09639" to SipOperatorEntry("ICC", "ICC Communication"),
        "09644" to SipOperatorEntry("ICON", "ICON"),
        "09655" to SipOperatorEntry("Idea Tec", "Idea Tec Ltd"),
        "09638" to SipOperatorEntry("Brilliant", "Brilliant Connect"),
        "09658" to SipOperatorEntry("Brilliant", "Brilliant Connect"),
        "09631" to SipOperatorEntry("IS Pros", "IS Pros Limited"),
        "09602" to SipOperatorEntry("ISN", "ISN"),
        "09652" to SipOperatorEntry("KS Net", "KS NETWORK Limited"),
        "09678" to SipOperatorEntry("LINK3", "LINK3 (DialIP)"),
        "09632" to SipOperatorEntry("Media", "Media & Multimedia"),
        "09612" to SipOperatorEntry("METRO NET", "METRO NET"),
        "09614" to SipOperatorEntry("NEXT", "NEXT ONLINE"),
        "09636" to SipOperatorEntry("Nreach", "Nreach Net"),
        "09648" to SipOperatorEntry("Premium", "Premium Connectivity"),
        "09643" to SipOperatorEntry("Race", "Race Online Limited"),
        "09617" to SipOperatorEntry("Ranks", "Ranks ITT"),
        "09640" to SipOperatorEntry("RedData", "RedData"),
        "09603" to SipOperatorEntry("Royal Green", "ROYAL GREEN"),
        "09649" to SipOperatorEntry("Bangla Call", "Bangla Call"),
        "09657" to SipOperatorEntry("Skyview", "Skyview Online Ltd"),
        "09642" to SipOperatorEntry("SSD-TECH", "SSD-TECH"),
        "09645" to SipOperatorEntry("Stardust", "STARDUST Telecom Ltd"),
        "09660" to SipOperatorEntry("Trust", "Trust Innovation LTD"),
        "09647" to SipOperatorEntry("WEBLINK", "WEBLINK")
    )

    private val BangladeshShortCodeSipMap: Map<String, SipOperatorEntry> = mapOf(
        "16525" to SipOperatorEntry("FUSIONNET", "FUSIONNET")
    )

    /**
     * Bangladesh IPTSP prefixes belonging to app-only providers that typically do not issue
     * third-party SIP username/password credentials (BTCL, Intercloud Limited, Amber IT Ltd.,
     * Agni Systems Ltd., ADN Telecom, BDCOM Online Ltd., and Link3 Technologies).
     */
    private val RestrictedAppOnlySipPrefixes: Set<String> = setOf(
        "09695", "09696", "09697", "09698",
        "09638", "09658",
        "09611",
        "09606",
        "09610",
        "09666",
        "09678"
    )

    private val FriendlySipDisplayNameOverrides: Map<String, List<String>> = mapOf(
        "09649" to listOf("AmarIP", "BanglaCall"),
        "09647" to listOf("Weblink"),
        "09604" to listOf("FusionNet"),
        "09612" to listOf("MetroNet"),
        "09677" to listOf("BRACNet"),
        "09650" to listOf("Global Voice"),
        "09614" to listOf("Next Online"),
        "09642" to listOf("SSD-TECH")
    )

    private val NotificationSipProviderNameOverrides: Map<String, String> = mapOf(
        "09649" to "Bangla Call",
        "09647" to "Weblink",
        "09652" to "KS Network",
        "09617" to "Ranks ITT",
        "09604" to "FusionNet",
        "09612" to "MetroNet",
        "09677" to "BRACNet",
        "09650" to "Global Voice",
        "09614" to "Next Online",
        "09642" to "SSD-TECH",
        "09656" to "Dot Internet",
        "09643" to "Race Online",
        "09622" to "AccessTel",
        "09609" to "Beximco"
    )

    /**
     * Extracts the canonical local 5-digit Bangladesh IPTSP prefix (`096XX`) from local or
     * country-prefixed SIP usernames (`096XX...`, `+88096XX...`, `88096XX...`, `0088096XX...`).
     */
    private fun extractBangladeshSipPrefix5(rawUsername: String): String? {
        val trimmed = rawUsername.trim()
        if (trimmed.isEmpty()) return null
        val digits = trimmed.filter { it.isDigit() }
        val localCandidate = when {
            !trimmed.startsWith("+") && digits.startsWith("0088096") && digits.length >= 9 ->
                "0" + digits.drop(5)
            digits.startsWith("88096") && digits.length >= 7 ->
                "0" + digits.drop(3)
            !trimmed.startsWith("+") && digits.startsWith("096") && digits.length >= 5 ->
                digits
            else -> return null
        }
        return if (localCandidate.length >= 5) localCandidate.take(5) else null
    }

    /**
     * Returns true when [rawUsername] begins with one of the restricted app-only Bangladesh 096XX
     * prefixes (either local `096XX...` or international `+88096XX...` / `88096XX...` / `0088096XX...`).
     */
    fun isRestrictedAppOnlySipUsername(rawUsername: String): Boolean {
        val prefix = extractBangladeshSipPrefix5(rawUsername) ?: return false
        return prefix in RestrictedAppOnlySipPrefixes
    }

    /**
     * Resolves the official Bangladesh IPTSP provider name for SIP status notifications (e.g.
     * `Bangla Call`, `Weblink`, `KS Network`, `Ranks ITT`) strictly from the SIP username's
     * `096XX` prefix—never from the user's custom account Display Name and never returning
     * restricted app-only provider names or server addresses.
     */
    fun detectSipNotificationProviderName(rawUsername: String): String? {
        val prefix = extractBangladeshSipPrefix5(rawUsername) ?: return null
        if (prefix in RestrictedAppOnlySipPrefixes) return null
        NotificationSipProviderNameOverrides[prefix]?.let { return it }
        val entry = BangladeshSipPrefixMap[prefix] ?: return null
        return entry.shortName.trim().takeIf { it.isNotEmpty() }
    }

    /**
     * Masks SIP account usernames exclusively for SIP status notifications, preserving the
     * provider-identifying prefix and the trailing two subscriber digits while hiding the middle
     * digits (e.g., `09649644269` -> `09649****69`).
     */
    fun formatMaskedSipNotificationUsername(rawUsername: String): String {
        val clean = rawUsername.trim()
        if (clean.isEmpty()) return ""

        val base = clean.substringBefore('@').ifBlank { clean }
        val canonical = canonicalKey(base)
        val digitsOnly = base.filter { it.isDigit() }
        val bdSipDigits = when {
            canonical.startsWith("096") && canonical.length == 11 -> canonical
            digitsOnly.startsWith("096") && digitsOnly.length >= 11 -> digitsOnly
            else -> null
        }

        if (bdSipDigits != null) {
            val prefix = bdSipDigits.take(5)
            val tail = bdSipDigits.takeLast(2)
            val maskCount = (bdSipDigits.length - 7).coerceAtLeast(4)
            return prefix + "*".repeat(maskCount) + tail
        }

        val len = base.length
        return when {
            len <= 2 -> "*".repeat(len)
            len <= 4 -> base.first() + "*".repeat((len - 2).coerceAtLeast(2)) + base.last()
            len <= 6 -> base.take(2) + "*".repeat((len - 4).coerceAtLeast(2)) + base.takeLast(2)
            else -> {
                val prefixLen = minOf(5, len - 3)
                val maskCount = (len - prefixLen - 2).coerceAtLeast(4)
                base.take(prefixLen) + "*".repeat(maskCount) + base.takeLast(2)
            }
        }
    }

    /**
     * Masks SIP account usernames exclusively for SIP status notifications, preserving the
     * provider-identifying prefix and the trailing two subscriber digits while hiding the middle
     * digits (e.g., `09649644269` -> `09649****69`).
     */
    fun formatMaskedSipNotificationUsername(rawUsername: String): String {
        val clean = rawUsername.trim()
        if (clean.isEmpty()) return ""

        val base = clean.substringBefore('@').ifBlank { clean }
        val canonical = canonicalKey(base)
        val digitsOnly = base.filter { it.isDigit() }
        val bdSipDigits = when {
            canonical.startsWith("096") && canonical.length == 11 -> canonical
            digitsOnly.startsWith("096") && digitsOnly.length >= 11 -> digitsOnly
            else -> null
        }

        if (bdSipDigits != null) {
            val prefix = bdSipDigits.take(5)
            val tail = bdSipDigits.takeLast(2)
            val maskCount = (bdSipDigits.length - 7).coerceAtLeast(4)
            return prefix + "*".repeat(maskCount) + tail
        }

        val len = base.length
        return when {
            len <= 2 -> "*".repeat(len)
            len <= 4 -> base.first() + "*".repeat((len - 2).coerceAtLeast(2)) + base.last()
            len <= 6 -> base.take(2) + "*".repeat((len - 4).coerceAtLeast(2)) + base.takeLast(2)
            else -> {
                val prefixLen = minOf(5, len - 3)
                val maskCount = (len - prefixLen - 2).coerceAtLeast(4)
                base.take(prefixLen) + "*".repeat(maskCount) + base.takeLast(2)
            }
        }
    }

    /**
     * Suggests known SIP server addresses when the entered username belongs to AmarIP (`09649`),
     * Weblink (`09647`), or KS Network (`09652`). Weblink and KS Network intentionally suggest
     * only their IP addresses (`103.129.202.202` and `110.76.128.122`).
     */
    fun suggestSipServerAddresses(rawUsername: String): List<String> {
        val prefix = extractBangladeshSipPrefix5(rawUsername) ?: return emptyList()
        return when (prefix) {
            "09649" -> listOf("103.170.231.10", "sip.amarip.net")
            "09647" -> listOf("103.129.202.202")
            "09652" -> listOf("110.76.128.122")
            else -> emptyList()
        }
    }

    /**
     * Suggests human-friendly SIP account display name(s) once the user enters a complete 11-digit
     * Bangladesh SIP username (`096XXXXXXXX`, or country-prefixed `88096XXXXXXXX` / `+88096XXXXXXXX`
     * / `0088096XXXXXXXX`), excluding restricted app-only providers.
     *
     * Examples:
     * - `09649******` -> `["AmarIP", "BanglaCall"]`
     * - `09647******` -> `["Weblink"]`
     * - Other non-restricted `096XX******` -> matching IPTSP operator display name from [BangladeshSipPrefixMap].
     */
    fun suggestSipOperatorDisplayNames(rawUsername: String): List<String> {
        val trimmed = rawUsername.trim()
        if (trimmed.isEmpty() || isRestrictedAppOnlySipUsername(trimmed)) return emptyList()
        val digits = trimmed.filter { it.isDigit() }
        val local11 = when {
            !trimmed.startsWith("+") && digits.startsWith("0088096") && digits.length == 15 ->
                "0" + digits.drop(5)
            digits.startsWith("88096") && digits.length == 13 ->
                "0" + digits.drop(3)
            !trimmed.startsWith("+") && digits.startsWith("096") && digits.length == 11 ->
                digits
            else -> return emptyList()
        }
        val prefix = local11.take(5)
        if (prefix in RestrictedAppOnlySipPrefixes) return emptyList()
        FriendlySipDisplayNameOverrides[prefix]?.let { return it }
        val entry = BangladeshSipPrefixMap[prefix] ?: return emptyList()
        val cleanShort = entry.shortName.trim()
        if (cleanShort.isEmpty()) return emptyList()
        return listOf(cleanShort.take(18))
    }

    private fun detectBangladeshCarrier(raw: String, fullName: Boolean): String? {
        val trimmed = raw.trim()
        val digits = trimmed.filter { it.isDigit() }

        // Check known Bangladesh IPTSP 5-digit short codes (e.g. 16525 -> FUSIONNET)
        val shortCodeCandidate = when {
            !trimmed.startsWith("+") && digits.startsWith("00880") && digits.length == 10 -> digits.drop(5)
            digits.startsWith("880") && digits.length == 8 -> digits.drop(3)
            !trimmed.startsWith("+") && !digits.startsWith("00") && digits.length == 5 -> digits
            else -> null
        }
        if (shortCodeCandidate != null) {
            BangladeshShortCodeSipMap[shortCodeCandidate]?.let { entry ->
                val label = if (fullName) entry.fullName else entry.shortName
                return "$label • BD"
            }
        }

        // Require exact complete digit count so incomplete or over-length numbers show no badge:
        // - Local 01XXXXXXXXX or 096XXXXXXXX: exactly 11 digits
        // - +8801XXXXXXXXX / 8801XXXXXXXXX / +88096XXXXXXXX: exactly 13 digits
        // - 008801XXXXXXXXX / 0088096XXXXXXXX: exactly 15 digits
        val local = when {
            !trimmed.startsWith("+") && digits.startsWith("00880") -> {
                if (digits.length != 15) return null
                "0" + digits.drop(5)
            }
            digits.startsWith("880") -> {
                if (digits.length != 13) return null
                "0" + digits.drop(3)
            }
            trimmed.startsWith("+") || digits.startsWith("00") -> return null
            digits.startsWith("0") -> {
                if (digits.length != 11) return null
                digits
            }
            else -> return null
        }

        if (local.length != 11) return null

        return when {
            local.startsWith("013") || local.startsWith("017") ->
                if (fullName) "Grameenphone • BD" else "GP • BD"
            local.startsWith("014") || local.startsWith("019") ->
                if (fullName) "Banglalink • BD" else "BL • BD"
            local.startsWith("015") -> "Teletalk • BD"
            local.startsWith("016") -> "Circle • BD"
            local.startsWith("018") ->
                if (fullName) "Robi • BD" else "ROBI • BD"
            local.startsWith("096") -> {
                val sipEntry = BangladeshSipPrefixMap[local.take(5)]
                if (sipEntry != null) {
                    val label = if (fullName) sipEntry.fullName else sipEntry.shortName
                    "$label • BD"
                } else {
                    "SIP • BD"
                }
            }
            else -> null
        }
    }

    private fun detectInternationalCountry(raw: String, fullName: Boolean): String? {
        val trimmed = raw.trim()
        val digits = trimmed.filter { it.isDigit() }
        val intlDigits = when {
            trimmed.startsWith("+") -> digits
            digits.startsWith("00") -> digits.drop(2)
            else -> return null
        }
        if (intlDigits.isEmpty() || intlDigits.startsWith("880")) return null

        val match = InternationalCountryPrefixes.firstOrNull { entry ->
            intlDigits.startsWith(entry.prefix)
        } ?: return null

        if (intlDigits.length !in match.minTotalDigits..match.maxTotalDigits) return null
        return if (fullName) match.fullName else match.shortName
    }

    /**
     * Formats phone type + detected Bangladesh carrier (short or full) or international country
     * for Contact Details / picker rows, e.g., `Mobile | Grameenphone • BD` or `Mobile | India`.
     */
    fun formatNumberSubtitle(
        phoneLabel: String,
        number: String,
        fullCarrierName: Boolean = false
    ): String {
        val cleanLabel = phoneLabel.trim().ifBlank { "Mobile" }
        val carrier = if (fullCarrierName) {
            detectFullOperatorBadge(number)
        } else {
            detectOperatorBadge(number)
        }
        return if (carrier != null) "$cleanLabel | $carrier" else cleanLabel
    }

    /**
     * Compact uniform pill text for Recent Calls rows (`In`, `Out`, `Miss`).
     */
    fun shortDirectionLabel(direction: CallDirection): String = when (direction) {
        CallDirection.INCOMING -> "In"
        CallDirection.OUTGOING -> "Out"
        CallDirection.MISSED -> "Miss"
    }

    /**
     * Compact duration formatter: `6 s`, `1m 12s`, `1h 02m 05s`.
     */
    fun formatDurationCompact(seconds: Int): String {
        val safe = seconds.coerceAtLeast(0)
        return when {
            safe < 60 -> "$safe s"
            safe < 3600 -> {
                val m = safe / 60
                val s = safe % 60
                if (s == 0) "${m}m" else "${m}m ${s}s"
            }
            else -> {
                val h = safe / 3600
                val m = (safe % 3600) / 60
                val s = safe % 60
                "${h}h ${m}m ${s}s"
            }
        }
    }

    /**
     * Produces standardized call status text for Detail screens:
     * - Connected incoming: `Incoming (6 s)`
     * - Connected outgoing: `Outgoing (8 s)`
     * - Unconnected outgoing: `Outgoing (Not Connected)`
     * - Missed with tracked ring time: `Missed (rang for 2 s)`
     * - Missed without ring time: `Missed`
     */
    fun formatCallStatusLabel(
        direction: CallDirection,
        durationSeconds: Int,
        ringDurationSeconds: Int = 0,
        wasConnected: Boolean = durationSeconds > 0
    ): String {
        return when (direction) {
            CallDirection.INCOMING -> {
                if (durationSeconds > 0 || wasConnected) {
                    "Incoming (${formatDurationCompact(durationSeconds)})"
                } else {
                    "Incoming (0 s)"
                }
            }
            CallDirection.OUTGOING -> {
                if (durationSeconds > 0) {
                    "Outgoing (${formatDurationCompact(durationSeconds)})"
                } else {
                    "Outgoing (Not Connected)"
                }
            }
            CallDirection.MISSED -> {
                if (ringDurationSeconds > 0) {
                    "Missed (rang for ${formatDurationCompact(ringDurationSeconds)})"
                } else {
                    "Missed"
                }
            }
        }
    }

    /**
     * Normalizes both freshly recorded and legacy Room/system call log rows into the unified
     * status display string while preserving tracked missed ring durations.
     */
    fun displayStatusLabel(log: CallLogEntity): String {
        return when (log.callDirection) {
            CallDirection.INCOMING -> {
                if (log.durationSeconds > 0) {
                    "Incoming (${formatDurationCompact(log.durationSeconds)})"
                } else {
                    "Incoming (0 s)"
                }
            }
            CallDirection.OUTGOING -> {
                if (log.durationSeconds > 0) {
                    "Outgoing (${formatDurationCompact(log.durationSeconds)})"
                } else {
                    "Outgoing (Not Connected)"
                }
            }
            CallDirection.MISSED -> {
                val raw = log.statusLabel.trim()
                when {
                    raw.startsWith("Missed (rang for", ignoreCase = true) -> raw
                    raw.contains("declined", ignoreCase = true) || raw.contains("rejected", ignoreCase = true) -> {
                        "Missed (Declined)"
                    }
                    else -> "Missed"
                }
            }
        }
    }

    private fun isBangladeshLocalPrefix(local: String): Boolean {
        if (local.length !in 10..11) return false
        return local.startsWith("013") ||
            local.startsWith("014") ||
            local.startsWith("015") ||
            local.startsWith("016") ||
            local.startsWith("017") ||
            local.startsWith("018") ||
            local.startsWith("019") ||
            local.startsWith("096")
    }
}
