package com.example.data

import com.example.data.local.CallDirection
import com.example.data.local.CallLogEntity

/**
 * Bangladesh-aware phone number normalization, carrier/operator identification, and standardized
 * call log status/timer formatting for CLros Sip.
 *
 * Ensures country-code and formatting variants such as:
 * - `+880 1846-567655`, `01846567655`, `01846-567655` -> canonical `01846567655` (`BD • ROBI`)
 * - `+880 9649-200610`, `0 9649-200610`, `09649200610` -> canonical `09649200610` (`BD • SIP`)
 * resolve to the exact same record across Recents, Contacts, Call Details, and Recording pairing.
 */
object BangladeshNumberUtils {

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
     * Detects Bangladesh telecom operator & IPTSP (SIP) prefixes and returns the compact badge
     * string (e.g., `BD • GP`, `BD • BL`, `BD • Teletalk`, `BD • Circle`, `BD • ROBI`, `BD • SIP`).
     * Supports partial numbers while typing on the dialpad (as soon as prefix digits are entered).
     */
    fun detectOperatorBadge(raw: String): String? {
        val digits = raw.filter { it.isDigit() }
        if (digits.length < 3) return null

        val local = when {
            digits.startsWith("00880") -> "0" + digits.drop(5)
            digits.startsWith("880") -> "0" + digits.drop(3)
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
            local.startsWith("013") || local.startsWith("017") -> "BD • GP"
            local.startsWith("014") || local.startsWith("019") -> "BD • BL"
            local.startsWith("015") -> "BD • Teletalk"
            local.startsWith("016") -> "BD • Circle"
            local.startsWith("018") -> "BD • ROBI"
            local.startsWith("096") -> "BD • SIP"
            else -> null
        }
    }

    /**
     * Formats phone type + detected Bangladesh carrier for Contact Details rows,
     * e.g., `Mobile | BD • ROBI` or `Mobile | BD • SIP`.
     */
    fun formatNumberSubtitle(phoneLabel: String, number: String): String {
        val cleanLabel = phoneLabel.trim().ifBlank { "Mobile" }
        val carrier = detectOperatorBadge(number)
        return if (carrier != null) "$cleanLabel | $carrier" else cleanLabel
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
     * Produces standardized call status text:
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
