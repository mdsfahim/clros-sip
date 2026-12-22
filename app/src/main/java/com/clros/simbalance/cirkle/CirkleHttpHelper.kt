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
        """<(?:script[^>]+src|link[^>]+href)=["']([^"']*/_next/static/chunks/[^"']+\.js(?:\?[^"']*)?)["']""",
        RegexOption.IGNORE_CASE
    )
    private val NEXT_CHUNK_PATH_REGEX = Regex(
        """(?:https?://[A-Za-z0-9.\-:]+)?(?:/_next/)?static/chunks/[A-Za-z0-9_.\-/\[\]%@]+\.js(?:\?[^"'\\\s)]*)?"""
    )
    private val CREATE_SERVER_REF_REGEX = Regex(
        """createServerReference\)?\(\s*["']([0-9a-f]{40,42})["'][^;)\n]{0,260}?["']([A-Za-z0-9_$]+)["']""",
        RegexOption.IGNORE_CASE
    )
    private val CREATE_SERVER_REF_ANY_REGEX = Regex(
        """createServerReference\)?\(\s*["']([0-9a-f]{40,42})["']""",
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
     * Extracts same-origin Next.js static chunk URLs referenced by HTML, RSC flight data,
     * or JS chunk manifests, prioritizing chunks likely to contain auth/OTP/dashboard server actions.
     */
    fun extractNextScriptUrls(
        html: String,
        pageBaseUrl: String,
        maxUrls: Int = 6,
        includeInlineChunkPaths: Boolean = true
    ): List<String> {
        if (html.isBlank() || maxUrls <= 0) return emptyList()
        val cleanBase = pageBaseUrl.trim().trimEnd('/')
        val baseHost = runCatching { java.net.URL(cleanBase).host.lowercase(Locale.US) }.getOrDefault("")
        val unescaped = if (includeInlineChunkPaths) html.replace("\\/", "/") else html

        val rawMatches = LinkedHashSet<String>()
        NEXT_SCRIPT_SRC_REGEX.findAll(unescaped).forEach { rawMatches.add(it.groupValues[1].trim()) }
        if (includeInlineChunkPaths) {
            NEXT_CHUNK_PATH_REGEX.findAll(unescaped).forEach { match ->
                val raw = match.value.trim()
                val normalized = if (raw.startsWith("static/chunks/")) "/_next/$raw" else raw
                rawMatches.add(normalized)
            }
        }

        val resolved = rawMatches
            .filter { it.isNotEmpty() }
            .map { raw ->
                when {
                    raw.startsWith("http://") || raw.startsWith("https://") -> raw
                    raw.startsWith("//") -> "https:$raw"
                    raw.startsWith("/") -> "$cleanBase$raw"
                    else -> "$cleanBase/$raw"
                }
            }
            .filter { url ->
                if (baseHost.isBlank()) true
                else runCatching { java.net.URL(url).host.lowercase(Locale.US) == baseHost }.getOrDefault(false)
            }
            .distinct()
            .toList()

        val priorityTerms = listOf(
            "verify", "otp", "auth", "login", "signin", "page", "dashboard", "account", "app", "layout"
        )
        return resolved
            .sortedByDescending { url ->
                val lower = url.lowercase(Locale.US)
                var score = 0
                priorityTerms.forEachIndexed { idx, term ->
                    if (lower.contains(term)) score += (priorityTerms.size - idx)
                }
                if (lower.contains("polyfills") || lower.contains("framework")) score -= 2
                score
            }
            .take(maxUrls)
    }

    /**
     * Searches HTML or JS bundle text for ranked Next.js Server Action hash candidates matching
     * [keywords]:
     * 1. Explicit `createServerReference("<hash>", ..., "<exportName>")` matching a keyword.
     * 2. Action hashes nearest to any keyword occurrence (excluding chunk path strings).
     * 3. Any other `createServerReference("<hash>", ...)` binding (handles minified/unnamed exports).
     * 4. Up to 2 remaining standalone action hashes when no higher-confidence match was found.
     */
    fun discoverActionCandidatesFromSource(
        source: String,
        fallbackActionId: String,
        keywords: List<String>,
        excludeIds: Set<String> = emptySet(),
        includeUnmatched: Boolean = true,
        exactBindingOnly: Boolean = false
    ): List<String> {
        if (source.isBlank()) return emptyList()
        val excluded = (excludeIds + fallbackActionId)
            .filter { it.isNotBlank() }
            .map { it.lowercase(Locale.US) }
            .toSet()
        val lowerKeywords = keywords.map { it.lowercase(Locale.US) }

        val tier1 = LinkedHashSet<String>()
        val tier2 = LinkedHashSet<String>()
        val tier3 = LinkedHashSet<String>()

        // 1. Explicit createServerReference bindings where the action name matches a keyword.
        for (match in CREATE_SERVER_REF_REGEX.findAll(source)) {
            val hash = match.groupValues[1].lowercase(Locale.US)
            val name = match.groupValues[2].lowercase(Locale.US)
            if (hash !in excluded && lowerKeywords.any { name.contains(it) }) {
                tier1.add(hash)
            }
        }
        if (exactBindingOnly) return tier1.toList()

        // 2. Action hashes closest to any keyword occurrence (ignoring chunk URL strings).
        for (kw in keywords) {
            var idx = source.indexOf(kw, ignoreCase = true)
            while (idx >= 0) {
                val contextStart = (idx - 64).coerceAtLeast(0)
                val contextEnd = (idx + kw.length + 64).coerceAtMost(source.length)
                val nearContext = source.substring(contextStart, contextEnd).lowercase(Locale.US)
                val looksLikeChunkPath = nearContext.contains("static/chunks/") && nearContext.contains(".js")
                if (!looksLikeChunkPath) {
                    val windowStart = (idx - 450).coerceAtLeast(0)
                    val windowEnd = (idx + 450).coerceAtMost(source.length)
                    val slice = source.substring(windowStart, windowEnd)
                    val relIdx = idx - windowStart
                    NEXT_ACTION_HASH_REGEX.findAll(slice)
                        .map { it.groupValues[1].lowercase(Locale.US) to it.range }
                        .filter { (hash, range) ->
                            if (hash in excluded || hash in tier1) return@filter false
                            val hCtxStart = (range.first - 48).coerceAtLeast(0)
                            val hCtxEnd = (range.last + 48).coerceAtMost(slice.length)
                            val hCtx = slice.substring(hCtxStart, hCtxEnd).lowercase(Locale.US)
                            !(hCtx.contains("static/chunks/") && hCtx.contains(".js"))
                        }
                        .sortedBy { (_, range) -> abs(range.first - relIdx) }
                        .forEach { (hash, _) -> tier2.add(hash) }
                }
                idx = source.indexOf(kw, startIndex = idx + kw.length, ignoreCase = true)
            }
        }

        val ranked = ArrayList<String>(tier1.size + tier2.size + tier3.size)
        ranked.addAll(tier1)
        ranked.addAll(tier2)
        if (!includeUnmatched) return ranked

        // 3. Any remaining createServerReference hash (handles minified/unnamed server references).
        for (match in CREATE_SERVER_REF_ANY_REGEX.findAll(source)) {
            val hash = match.groupValues[1].lowercase(Locale.US)
            if (hash !in excluded && hash !in tier1 && hash !in tier2) {
                tier3.add(hash)
            }
        }

        ranked.addAll(tier3)
        if (ranked.isNotEmpty()) return ranked

        // 4. Fallback: standalone action hashes only when very few exist in the source.
        val allMatches = NEXT_ACTION_HASH_REGEX.findAll(source)
            .map { it.groupValues[1].lowercase(Locale.US) }
            .distinct()
            .filter { it !in excluded }
            .toList()
        return if (allMatches.size <= 2) allMatches else emptyList()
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
    ): String? = discoverActionCandidatesFromSource(
        source = source,
        fallbackActionId = fallbackActionId,
        keywords = keywords,
        excludeIds = excludeIds
    ).firstOrNull()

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
