package com.clros.simbalance.cirkle

import java.net.HttpURLConnection
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

internal data class CookieApplyResult(
    val earliestExpiryMs: Long = 0L
)

/**
 * Self-contained HTTP cookie, expiry, header sanitization, and Next.js Server Action ID
 * discovery helper dedicated exclusively to the Airtel (Cirkle) module.
 */
internal object CirkleHttpHelper {

    const val BROWSER_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    private val CONTROL_CHAR_REGEX = Regex("[\\r\\n\\u0000]")
    private val NEXT_ACTION_HASH_REGEX = Regex("""\b([0-9a-f]{40,42})\b""", RegexOption.IGNORE_CASE)
    private val NEXT_SCRIPT_SRC_REGEX = Regex(
        """<script[^>]+src=["']([^"']*/_next/static/chunks/[^"']+\.js(?:\?[^"']*)?)["']""",
        RegexOption.IGNORE_CASE
    )
    private val CREATE_SERVER_REF_REGEX = Regex(
        """createServerReference\)?\(\s*["']([0-9a-f]{40,42})["'][^;)\n]{0,200}?["']([A-Za-z0-9_$]+)["']""",
        RegexOption.IGNORE_CASE
    )

    private val AUTH_COOKIE_NAMES = setOf(
        "session",
        "connect.sid",
        "auth",
        "token",
        "access_token",
        "xsrf-token",
        "next-auth.session-token",
        "__secure-next-auth.session-token"
    )

    private val HTTP_DATE_PATTERNS = listOf(
        "EEE, dd MMM yyyy HH:mm:ss zzz",
        "EEE, dd-MMM-yyyy HH:mm:ss zzz",
        "EEE, dd MMM yy HH:mm:ss zzz",
        "EEE, dd-MMM-yy HH:mm:ss zzz"
    )

    fun sanitizeHeaderValue(raw: String): String =
        CONTROL_CHAR_REGEX.replace(raw.trim(), "")

    fun extractSetCookieHeaders(conn: HttpURLConnection): List<String> {
        val result = mutableListOf<String>()
        conn.headerFields?.forEach { (name, values) ->
            if (name != null && name.equals("Set-Cookie", ignoreCase = true) && values != null) {
                result.addAll(values.filter { it.isNotBlank() })
            }
        }
        return result
    }

    fun extractFlatHeaders(conn: HttpURLConnection): Map<String, String> {
        val map = LinkedHashMap<String, String>()
        conn.headerFields?.forEach { (name, values) ->
            if (!name.isNullOrBlank() && !values.isNullOrEmpty()) {
                map[name] = values.joinToString(", ")
            }
        }
        return map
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
        var earliestAuthExpiryMs = 0L
        var earliestAnyExpiryMs = 0L

        for (raw in rawCookies) {
            val segments = raw.split(";").map { it.trim() }.filter { it.isNotEmpty() }
            if (segments.isEmpty()) continue
            val pair = segments.first()
            val eqIdx = pair.indexOf('=')
            if (eqIdx <= 0) continue

            val name = sanitizeHeaderValue(pair.substring(0, eqIdx).trim())
            val value = sanitizeHeaderValue(pair.substring(eqIdx + 1).trim())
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
                        if (seconds == null || seconds <= 0L) {
                            isDeleted = true
                        } else {
                            cookieExpiryMs = nowMs + (seconds * 1_000L)
                        }
                    }
                    "expires" -> {
                        val parsedMs = parseHttpDateMillis(attrVal)
                        if (parsedMs != null) {
                            if (parsedMs <= nowMs) {
                                isDeleted = true
                            } else if (cookieExpiryMs == 0L) {
                                // Per RFC 6265, Max-Age takes precedence over Expires
                                cookieExpiryMs = parsedMs
                            }
                        } else if (attrVal.contains("1970")) {
                            isDeleted = true
                        }
                    }
                }
            }

            if (isDeleted) {
                target.remove(name)
            } else {
                target[name] = value
                if (cookieExpiryMs > nowMs) {
                    val lowerKey = name.lowercase(Locale.US)
                    val isAuthCookie = AUTH_COOKIE_NAMES.any { lowerKey == it || lowerKey.contains(it) }
                    if (isAuthCookie) {
                        earliestAuthExpiryMs = combineEarliestExpiry(earliestAuthExpiryMs, cookieExpiryMs)
                    } else {
                        earliestAnyExpiryMs = combineEarliestExpiry(earliestAnyExpiryMs, cookieExpiryMs)
                    }
                }
            }
        }

        val resolved = if (earliestAuthExpiryMs > 0L) earliestAuthExpiryMs else earliestAnyExpiryMs
        return CookieApplyResult(earliestExpiryMs = resolved)
    }

    fun combineEarliestExpiry(firstMs: Long, secondMs: Long): Long = when {
        firstMs <= 0L -> secondMs.coerceAtLeast(0L)
        secondMs <= 0L -> firstMs
        else -> minOf(firstMs, secondMs)
    }

    fun discoverActionIdFromHtml(html: String, fallbackActionId: String): String {
        return discoverActionIdFromSource(
            source = html,
            fallbackActionId = fallbackActionId,
            keywords = listOf("balance", "dashboard", "getBalance", "subscriber")
        ) ?: fallbackActionId
    }

    /**
     * Extracts same-origin Next.js static chunk URLs referenced by an HTML page,
     * prioritizing chunks likely to contain auth/OTP/dashboard server actions.
     */
    fun extractNextScriptUrls(html: String, pageBaseUrl: String, maxUrls: Int = 6): List<String> {
        if (html.isBlank() || maxUrls <= 0) return emptyList()
        val cleanBase = pageBaseUrl.trim().trimEnd('/')
        val resolved = NEXT_SCRIPT_SRC_REGEX.findAll(html)
            .map { it.groupValues[1].trim() }
            .filter { it.isNotEmpty() }
            .map { raw ->
                when {
                    raw.startsWith("http://") || raw.startsWith("https://") -> raw
                    raw.startsWith("//") -> "https:$raw"
                    raw.startsWith("/") -> "$cleanBase$raw"
                    else -> "$cleanBase/$raw"
                }
            }
            .distinct()
            .toList()

        val priorityTerms = listOf("page", "otp", "auth", "login", "signin", "dashboard", "app", "layout")
        return resolved
            .sortedByDescending { url ->
                val lower = url.lowercase(Locale.US)
                var score = 0
                priorityTerms.forEachIndexed { idx, term ->
                    if (lower.contains(term)) score += (priorityTerms.size - idx)
                }
                score
            }
            .take(maxUrls)
    }

    /**
     * Searches HTML or JS bundle text for a Next.js Server Action hash matching [keywords],
     * preferring explicit `createServerReference("<hash>", ..., "<exportName>")` bindings.
     */
    fun discoverActionIdFromSource(
        source: String,
        fallbackActionId: String,
        keywords: List<String>,
        excludeIds: Set<String> = emptySet()
    ): String? {
        if (source.isBlank()) return null
        val excluded = (excludeIds + fallbackActionId)
            .filter { it.isNotBlank() }
            .map { it.lowercase(Locale.US) }
            .toSet()
        val lowerKeywords = keywords.map { it.lowercase(Locale.US) }

        // 1. Prefer explicit createServerReference bindings where the action name matches a keyword.
        for (match in CREATE_SERVER_REF_REGEX.findAll(source)) {
            val hash = match.groupValues[1].lowercase(Locale.US)
            val name = match.groupValues[2].lowercase(Locale.US)
            if (hash !in excluded && lowerKeywords.any { name.contains(it) }) {
                return hash
            }
        }

        // 2. Fallback: find the action hash closest to any keyword.
        for (kw in keywords) {
            var idx = source.indexOf(kw, ignoreCase = true)
            while (idx >= 0) {
                val windowStart = (idx - 350).coerceAtLeast(0)
                val windowEnd = (idx + 350).coerceAtMost(source.length)
                val slice = source.substring(windowStart, windowEnd)
                val relIdx = idx - windowStart
                val nearest = NEXT_ACTION_HASH_REGEX.findAll(slice)
                    .map { it.groupValues[1].lowercase(Locale.US) to it.range.first }
                    .filter { (hash, _) -> hash !in excluded }
                    .minByOrNull { (_, pos) -> abs(pos - relIdx) }
                    ?.first
                if (!nearest.isNullOrBlank()) return nearest
                idx = source.indexOf(kw, startIndex = idx + kw.length, ignoreCase = true)
            }
        }

        // 3. Only return an unmatched hash when there is a single unambiguous candidate.
        val allMatches = NEXT_ACTION_HASH_REGEX.findAll(source)
            .map { it.groupValues[1].lowercase(Locale.US) }
            .distinct()
            .filter { it !in excluded }
            .toList()
        return if (allMatches.size == 1) allMatches.first() else null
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
