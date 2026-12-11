package com.example.simbalance.gp

import android.util.Base64
import org.json.JSONObject
import java.net.HttpURLConnection
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

internal data class GpCookieApplyResult(
    val earliestExpiryMs: Long = 0L
)

/**
 * Self-contained HTTP cookie, expiry, and JWT expiration helper dedicated
 * exclusively to the Grameenphone (MyGP) module.
 */
internal object GpHttpHelper {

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
    ): GpCookieApplyResult {
        var earliestExpiry = 0L
        for (raw in rawCookies) {
            val segments = raw.split(";").map { it.trim() }.filter { it.isNotEmpty() }
            if (segments.isEmpty()) continue
            val pair = segments.first()
            val eqIdx = pair.indexOf('=')
            if (eqIdx <= 0) continue

            val name = GpDashboardParser.sanitizeHeaderValue(pair.substring(0, eqIdx).trim())
            val value = GpDashboardParser.sanitizeHeaderValue(pair.substring(eqIdx + 1).trim())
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
        return GpCookieApplyResult(earliestExpiryMs = earliestExpiry)
    }

    fun combineEarliestExpiry(vararg timestampsMs: Long): Long {
        var earliest = 0L
        for (ts in timestampsMs) {
            if (ts <= 0L) continue
            earliest = if (earliest == 0L) ts else minOf(earliest, ts)
        }
        return earliest
    }

    fun decodeJwtExpiryMs(jwt: String): Long {
        val parts = jwt.trim().split('.')
        if (parts.size < 2) return 0L
        return runCatching {
            val payloadBytes = Base64.decode(parts[1], Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
            val payloadJson = JSONObject(String(payloadBytes, Charsets.UTF_8))
            val expSec = payloadJson.optLong("exp", 0L)
            if (expSec > 0L) expSec * 1_000L else 0L
        }.getOrDefault(0L)
    }

    private fun parseHttpDateMillis(rawDate: String): Long? {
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
