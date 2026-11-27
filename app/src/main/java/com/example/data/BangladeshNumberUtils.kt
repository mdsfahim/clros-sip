package com.example.data

import com.example.data.local.CallDirection
import com.example.data.local.CallLogEntity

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
        val fullName: String = shortName
    )

    // Sorted longest-prefix first for unambiguous longest-prefix international lookup.
    private val InternationalCountryPrefixes: List<CountryPrefixEntry> = listOf(
        CountryPrefixEntry("880", "Bangladesh"),
        CountryPrefixEntry("971", "UAE", "United Arab Emirates"),
        CountryPrefixEntry("966", "Saudi Arabia"),
        CountryPrefixEntry("974", "Qatar"),
        CountryPrefixEntry("968", "Oman"),
        CountryPrefixEntry("965", "Kuwait"),
        CountryPrefixEntry("973", "Bahrain"),
        CountryPrefixEntry("977", "Nepal"),
        CountryPrefixEntry("975", "Bhutan"),
        CountryPrefixEntry("960", "Maldives"),
        CountryPrefixEntry("962", "Jordan"),
        CountryPrefixEntry("961", "Lebanon"),
        CountryPrefixEntry("964", "Iraq"),
        CountryPrefixEntry("967", "Yemen"),
        CountryPrefixEntry("852", "Hong Kong"),
        CountryPrefixEntry("853", "Macau"),
        CountryPrefixEntry("886", "Taiwan"),
        CountryPrefixEntry("855", "Cambodia"),
        CountryPrefixEntry("856", "Laos"),
        CountryPrefixEntry("673", "Brunei"),
        CountryPrefixEntry("353", "Ireland"),
        CountryPrefixEntry("351", "Portugal"),
        CountryPrefixEntry("358", "Finland"),
        CountryPrefixEntry("420", "Czechia"),
        CountryPrefixEntry("380", "Ukraine"),
        CountryPrefixEntry("234", "Nigeria"),
        CountryPrefixEntry("254", "Kenya"),
        CountryPrefixEntry("212", "Morocco"),
        CountryPrefixEntry("213", "Algeria"),
        CountryPrefixEntry("216", "Tunisia"),
        CountryPrefixEntry("91", "India"),
        CountryPrefixEntry("92", "Pakistan"),
        CountryPrefixEntry("94", "Sri Lanka"),
        CountryPrefixEntry("95", "Myanmar"),
        CountryPrefixEntry("93", "Afghanistan"),
        CountryPrefixEntry("98", "Iran"),
        CountryPrefixEntry("90", "Turkey"),
        CountryPrefixEntry("44", "UK", "United Kingdom"),
        CountryPrefixEntry("60", "Malaysia"),
        CountryPrefixEntry("65", "Singapore"),
        CountryPrefixEntry("61", "Australia"),
        CountryPrefixEntry("64", "New Zealand"),
        CountryPrefixEntry("62", "Indonesia"),
        CountryPrefixEntry("63", "Philippines"),
        CountryPrefixEntry("66", "Thailand"),
        CountryPrefixEntry("84", "Vietnam"),
        CountryPrefixEntry("86", "China"),
        CountryPrefixEntry("81", "Japan"),
        CountryPrefixEntry("82", "South Korea"),
        CountryPrefixEntry("49", "Germany"),
        CountryPrefixEntry("33", "France"),
        CountryPrefixEntry("39", "Italy"),
        CountryPrefixEntry("34", "Spain"),
        CountryPrefixEntry("31", "Netherlands"),
        CountryPrefixEntry("32", "Belgium"),
        CountryPrefixEntry("41", "Switzerland"),
        CountryPrefixEntry("43", "Austria"),
        CountryPrefixEntry("45", "Denmark"),
        CountryPrefixEntry("46", "Sweden"),
        CountryPrefixEntry("47", "Norway"),
        CountryPrefixEntry("48", "Poland"),
        CountryPrefixEntry("30", "Greece"),
        CountryPrefixEntry("40", "Romania"),
        CountryPrefixEntry("36", "Hungary"),
        CountryPrefixEntry("20", "Egypt"),
        CountryPrefixEntry("27", "South Africa"),
        CountryPrefixEntry("55", "Brazil"),
        CountryPrefixEntry("52", "Mexico"),
        CountryPrefixEntry("54", "Argentina"),
        CountryPrefixEntry("57", "Colombia"),
        CountryPrefixEntry("56", "Chile"),
        CountryPrefixEntry("1", "USA / Canada"),
        CountryPrefixEntry("7", "Russia")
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
     * - Bangladesh numbers: `GP • BD`, `BL • BD`, `Teletalk • BD`, `Circle • BD`, `ROBI • BD`, `SIP • BD`
     * - Non-Bangladesh international numbers (`+...` or `00...`): country name only (e.g., `India`, `USA / Canada`, `UK`, `UAE`).
     */
    fun detectOperatorBadge(raw: String): String? {
        val bdShort = detectBangladeshCarrier(raw, fullName = false)
        if (bdShort != null) return bdShort
        return detectInternationalCountry(raw, fullName = false)
    }

    /**
     * Expanded label for Contact Details & Call Details pages:
     * - Bangladesh numbers: `Grameenphone • BD`, `Banglalink • BD`, `Teletalk • BD`, `Circle • BD`, `Robi • BD`, `SIP • BD`
     * - Non-Bangladesh international numbers (`+...` or `00...`): full country name (e.g., `India`, `United Kingdom`, `United Arab Emirates`).
     */
    fun detectFullOperatorBadge(raw: String): String? {
        val bdFull = detectBangladeshCarrier(raw, fullName = true)
        if (bdFull != null) return bdFull
        return detectInternationalCountry(raw, fullName = true)
    }

    private fun detectBangladeshCarrier(raw: String, fullName: Boolean): String? {
        val trimmed = raw.trim()
        val digits = trimmed.filter { it.isDigit() }
        if (digits.length < 3) return null

        val local = when {
            digits.startsWith("00880") -> "0" + digits.drop(5)
            digits.startsWith("880") -> "0" + digits.drop(3)
            trimmed.startsWith("+") || digits.startsWith("00") -> return null
            digits.startsWith("0") -> digits
            digits.length == 10 && (
                (digits.startsWith("1") && digits[1] in '3'..'9') ||
                    digits.startsWith("96")
                ) -> "0$digits"
            else -> return null
        }

        // Standard Bangladesh mobile & IPTSP numbers have 11 local digits (allow partial typing 3..11)
        if (local.length !in 3..11) return null

        return when {
            local.startsWith("013") || local.startsWith("017") ->
                if (fullName) "Grameenphone • BD" else "GP • BD"
            local.startsWith("014") || local.startsWith("019") ->
                if (fullName) "Banglalink • BD" else "BL • BD"
            local.startsWith("015") -> "Teletalk • BD"
            local.startsWith("016") -> "Circle • BD"
            local.startsWith("018") ->
                if (fullName) "Robi • BD" else "ROBI • BD"
            local.startsWith("096") -> "SIP • BD"
            else -> null
        }
    }

    private fun detectInternationalCountry(raw: String, fullName: Boolean): String? {
        val trimmed = raw.trim()
        val digits = trimmed.filter { it.isDigit() }
        val intlDigits = when {
            trimmed.startsWith("+") -> digits
            digits.startsWith("00") && digits.length >= 5 -> digits.drop(2)
            else -> return null
        }
        if (intlDigits.length < 4 || intlDigits.startsWith("880")) return null

        val match = InternationalCountryPrefixes.firstOrNull { entry ->
            intlDigits.startsWith(entry.prefix)
        } ?: return null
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
