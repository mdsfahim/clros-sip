package com.example.simbalance.cirkle

import java.net.HttpURLConnection
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

internal data class CookieApplyResult(
    val earliestExpiryMs: Long = 0L
)

/**
 * Self-contained HTTP cookie, expiry, and Next.js Server Action ID helper
 * dedicated exclusively to the Airtel (Cirkle) module.
 */
internal object CirkleHttpHelper {

    const val BROWSER_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"

    private val ACTION_ID_REGEX = Regex("""\b(7f[0-9a-f]{38})\b""", RegexOption.IGNORE_CASE)

    private val HTTP_DATE_PATTERNS = listOf(
        "EEE, dd MMM yyyy HH:mm:ss zzz",
        "EEE, dd-MMM-yyyy HH:mm:ss zzz",
        "EEE, dd MMM yy HH:mm:ss zzz",
        "EEE, dd-MMM-yy HH:mm:ss zzz"
    )

    fun extractSetCookieHeaders(conn: HttpURLConnection): List<String> {
        val result = mutableListOf<String>()
        conn.headerFields?.forEach { (name, values) ->
            if (name != null && name.equals("Set-Cookie", ignoreCase = true) && values != null) {
                result.addAll(values.filter { it.isNotBlank() })
            }
        }
        return result
    }

    fun readResponseBody(conn: HttpURLConnection, code: Int): String {
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        return stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
    }

    fun applySetCookieHeaders(
        rawCookies: List<String>,
        target: MutableMap<String, String>,
        nowMs: Long = System.currentTimeMillis()
    ): CookieApplyResult {
        var earliestExpiry = 0L
        for (raw in rawCookies) {
            val segments = raw.split(";").map { it.trim() }.filter { it.isNotEmpty() }
            if (segments.isEmpty()) continue
            val pair = segments.first()
            val eqIdx = pair.indexOf('=')
            if (eqIdx <= 0) continue

            val name = pair.substring(0, eqIdx).trim()
            val value = pair.substring(eqIdx + 1).trim()
            if (name.isEmpty()) continue

            var cookieExpiryMs = 0L
            var isDeleted = value.isEmpty() || value.equals("deleted", ignoreCase = true)

            for (attr in segments.drop(1)) {
                val attrEq = attr.indexOf('=')
                if (attrEq <= 0) continue
                val attrName = attr.substring(0, attrEq).trim().lowercase(Locale.US)
                val attrVal = attr.substring(attrEq + 1).trim()
                when (attrName) {
                    "max-age" -> {
                        val seconds = attrVal.toLongOrNull()
                        if (seconds != null) {
                            if (seconds <= 0L) {
                                isDeleted = true
                            } else {
                                cookieExpiryMs = nowMs + (seconds * 1_000L)
                            }
                        }
                    }
                    "expires" -> {
                        if (cookieExpiryMs == 0L) {
                            val parsedMs = parseHttpDateMillis(attrVal)
                            if (parsedMs != null) {
                                if (parsedMs <= nowMs) {
                                    isDeleted = true
                                } else {
                                    cookieExpiryMs = parsedMs
                                }
                            }
                        }
                    }
                }
            }

            if (isDeleted) {
                target.remove(name)
            } else {
                target[name] = value
                if (cookieExpiryMs > 0L) {
                    earliestExpiry = combineEarliestExpiry(earliestExpiry, cookieExpiryMs)
                }
            }
        }
        return CookieApplyResult(earliestExpiryMs = earliestExpiry)
    }

    fun combineEarliestExpiry(firstMs: Long, secondMs: Long): Long = when {
        firstMs <= 0L -> secondMs.coerceAtLeast(0L)
        secondMs <= 0L -> firstMs
        else -> minOf(firstMs, secondMs)
    }

    fun discoverActionIdFromHtml(html: String, fallbackActionId: String): String {
        if (html.isBlank()) return fallbackActionId
        val matches = ACTION_ID_REGEX.findAll(html)
            .map { it.groupValues[1].lowercase(Locale.US) }
            .distinct()
            .toList()
        if (matches.isEmpty()) return fallbackActionId
        // Prefer an action ID referenced near dashboard/balance context if multiple exist
        val balanceScoped = matches.firstOrNull { id ->
            val idx = html.indexOf(id, ignoreCase = true)
            if (idx < 0) {
                false
            } else {
                val windowStart = (idx - 160).coerceAtLeast(0)
                val windowEnd = (idx + 160).coerceAtMost(html.length)
                val snippet = html.substring(windowStart, windowEnd).lowercase(Locale.US)
                snippet.contains("balance") || snippet.contains("dashboard")
            }
        }
        return balanceScoped ?: matches.firstOrNull { !it.equals(fallbackActionId, ignoreCase = true) } ?: fallbackActionId
    }

    internal fun parseHttpDateMillis(rawDate: String): Long? {
        val cleaned = rawDate.trim()
        if (cleaned.isEmpty()) return null
        for (pattern in HTTP_DATE_PATTERNS) {
            val parsed = runCatching {
                SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("GMT")
                }.parse(cleaned)?.time
            }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }
}
