package com.example.simbalance.robi

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Isolated Robi (`www.robi.com.bd`) Next.js Server Actions API client for OTP login
 * and live dashboard balance retrieval.
 */
object RobiApiClient {

    const val TIMEOUT_MS = 25_000

    private const val SEND_OTP_ACTION = "7f363f342ca6f7d606aae3f94c1c2b6de01e49cf22"
    private const val VERIFY_OTP_ACTION = "7f4ff382c15c0353202d1aec5bccbba7d851de2595"
    private const val GET_BALANCE_ACTION = "7fc528431644cd94a8263237f6040a1bdcca3423e9"

    private const val PATH_EN = "/en"
    private const val PATH_DASHBOARD = "/en/dashboard"

    private const val ROUTER_STATE_EN =
        """["",{"children":[["locale","en","d"],{"children":["__PAGE__",{},null,null]},null,null]},null,null,true]"""
    private const val ROUTER_STATE_DASHBOARD =
        """["",{"children":[["locale","en","d"],{"children":["dashboard",{"children":["__PAGE__",{},null,null]},null,null]},null,null]},null,null,true]"""

    private data class PendingOtpSession(
        val reference: String,
        val cookies: Map<String, String>
    )

    private val pendingOtpSessions = ConcurrentHashMap<String, PendingOtpSession>()
    private val discoveredBalanceActionByRoot = ConcurrentHashMap<String, String>()

    fun isTrustedRobiUrl(rawUrl: String): Boolean {
        val uri = runCatching { URI(rawUrl) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase(Locale.US) ?: return false
        if (scheme != "https") return false
        val host = uri.host?.lowercase(Locale.US)?.trimEnd('.') ?: return false
        return host == "robi.com.bd" || host.endsWith(".robi.com.bd")
    }

    fun normalizeRobiRootUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim().trimEnd('/')
        if (trimmed.isBlank()) return "https://www.robi.com.bd"
        val withScheme = if (trimmed.startsWith("https://", ignoreCase = true)) {
            trimmed
        } else if (trimmed.startsWith("http://", ignoreCase = true)) {
            "https://${trimmed.substring(7)}"
        } else {
            "https://$trimmed"
        }
        val stripped = when {
            withScheme.endsWith("/en/dashboard", ignoreCase = true) ->
                withScheme.dropLast("/en/dashboard".length).trimEnd('/')
            withScheme.endsWith("/en", ignoreCase = true) ->
                withScheme.dropLast("/en".length).trimEnd('/')
            else -> withScheme.trimEnd('/')
        }
        return if (isTrustedRobiUrl(stripped)) stripped else "https://www.robi.com.bd"
    }

    fun normalizeRobiDisplayBaseUrl(rawUrl: String): String =
        "${normalizeRobiRootUrl(rawUrl)}$PATH_EN"

    suspend fun sendOtp(
        rawMsisdn: String,
        baseUrl: String = DEFAULT_ROBI_BASE_URL
    ): RobiApiResult<String> = withContext(Dispatchers.IO) {
        val local = RobiBalanceParser.normalizeMsisdn(rawMsisdn)
            ?: return@withContext RobiApiResult.Failure(
                "Enter a valid 11-digit Bangladesh mobile number (e.g. 01XXXXXXXXX)."
            )
        val cleanRoot = normalizeRobiRootUrl(baseUrl)
        val sessionCookies = LinkedHashMap<String, String>()

        when (val initRes = getPage("$cleanRoot$PATH_EN", sessionCookies)) {
            is RawHttpResult.Success -> RobiHttpHelper.applySetCookieHeaders(initRes.rawCookies, sessionCookies)
            is RawHttpResult.HttpError -> {
                return@withContext RobiApiResult.Failure(
                    message = "Failed to open Robi login page (HTTP ${initRes.code}).",
                    httpCode = initRes.code
                )
            }
            is RawHttpResult.NetworkError -> {
                return@withContext RobiApiResult.Failure(initRes.message, isNetworkError = true)
            }
        }

        val payload = JSONArray().put(
            JSONObject().put("msisdn", local)
        ).toString()

        when (
            val res = postAction(
                urlString = "$cleanRoot$PATH_EN",
                actionId = SEND_OTP_ACTION,
                routerState = ROUTER_STATE_EN,
                body = payload,
                cookiesToSend = sessionCookies,
                originUrl = cleanRoot
            )
        ) {
            is RawHttpResult.Success -> {
                RobiHttpHelper.applySetCookieHeaders(res.rawCookies, sessionCookies)
                when (val parsed = RobiBalanceParser.parseActionResponse(res.body, res.code)) {
                    is RobiActionParseResult.Success -> {
                        val ref = parsed.payload.optString("ref", "").trim()
                        if (ref.isBlank()) {
                            return@withContext RobiApiResult.Failure("Robi did not return an OTP reference.")
                        }
                        pendingOtpSessions[local] = PendingOtpSession(
                            reference = ref,
                            cookies = LinkedHashMap(sessionCookies)
                        )
                        val msg = RobiBalanceParser.extractMessage(parsed.payload)
                            ?: "6-digit OTP sent to ${RobiBalanceParser.formatMsisdnDisplay(local)}"
                        RobiApiResult.Success(local, msg)
                    }
                    is RobiActionParseResult.ActionError -> RobiApiResult.Failure(parsed.message)
                    is RobiActionParseResult.Unreadable -> RobiApiResult.Failure(parsed.message, httpCode = res.code)
                }
            }
            is RawHttpResult.HttpError -> {
                val msg = extractErrorFromActionOrBody(res.body, res.code, "Failed to send OTP (HTTP ${res.code}).")
                RobiApiResult.Failure(message = msg, httpCode = res.code)
            }
            is RawHttpResult.NetworkError -> RobiApiResult.Failure(res.message, isNetworkError = true)
        }
    }

    suspend fun verifyOtpAndFetchDashboard(
        rawMsisdn: String,
        otp: String,
        baseUrl: String = DEFAULT_ROBI_BASE_URL
    ): RobiApiResult<RobiAuthResult> = withContext(Dispatchers.IO) {
        val local = RobiBalanceParser.normalizeMsisdn(rawMsisdn)
            ?: return@withContext RobiApiResult.Failure("Enter a valid 11-digit mobile number.")
        val cleanOtp = otp.trim()
        if (!RobiBalanceParser.isValidSixDigitOtp(cleanOtp)) {
            return@withContext RobiApiResult.Failure("OTP must contain exactly six digits.")
        }

        val pending = pendingOtpSessions[local]
            ?: return@withContext RobiApiResult.Failure("Please request a new OTP first.")

        val cleanRoot = normalizeRobiRootUrl(baseUrl)
        val sessionCookies = LinkedHashMap(pending.cookies)

        val verifyPayload = JSONArray()
            .put(
                JSONObject()
                    .put("ref", pending.reference)
                    .put("otp", cleanOtp)
            )
            .put(JSONObject.NULL)
            .toString()

        val verifyMsg: String
        var cookieExpiryMs = 0L
        when (
            val verifyRes = postAction(
                urlString = "$cleanRoot$PATH_EN",
                actionId = VERIFY_OTP_ACTION,
                routerState = ROUTER_STATE_EN,
                body = verifyPayload,
                cookiesToSend = sessionCookies,
                originUrl = cleanRoot
            )
        ) {
            is RawHttpResult.Success -> {
                cookieExpiryMs = RobiHttpHelper.combineEarliestExpiry(
                    cookieExpiryMs,
                    RobiHttpHelper.applySetCookieHeaders(verifyRes.rawCookies, sessionCookies).earliestExpiryMs
                )
                when (val parsed = RobiBalanceParser.parseActionResponse(verifyRes.body, verifyRes.code)) {
                    is RobiActionParseResult.Success -> {
                        pendingOtpSessions.remove(local)
                        verifyMsg = RobiBalanceParser.extractMessage(parsed.payload) ?: "Robi verified"
                    }
                    is RobiActionParseResult.ActionError -> {
                        pendingOtpSessions[local] = pending.copy(cookies = LinkedHashMap(sessionCookies))
                        return@withContext RobiApiResult.Failure(parsed.message)
                    }
                    is RobiActionParseResult.Unreadable -> {
                        return@withContext RobiApiResult.Failure(parsed.message, httpCode = verifyRes.code)
                    }
                }
            }
            is RawHttpResult.HttpError -> {
                val msg = extractErrorFromActionOrBody(
                    verifyRes.body,
                    verifyRes.code,
                    "OTP verification failed (HTTP ${verifyRes.code})."
                )
                return@withContext RobiApiResult.Failure(
                    message = msg,
                    isUnauthorized = verifyRes.code == 401 || verifyRes.code == 403,
                    httpCode = verifyRes.code
                )
            }
            is RawHttpResult.NetworkError -> {
                return@withContext RobiApiResult.Failure(verifyRes.message, isNetworkError = true)
            }
        }

        var summary: RobiBalanceSummary? = null
        when (
            val dash = fetchDashboardWithCookies(
                rootUrl = cleanRoot,
                accessToken = "",
                sessionCookies = sessionCookies,
                allowTimeoutRetry = true,
                existingExpiryMs = cookieExpiryMs
            )
        ) {
            is RobiApiResult.Success -> {
                summary = dash.data
                cookieExpiryMs = RobiHttpHelper.combineEarliestExpiry(cookieExpiryMs, dash.sessionExpiresAtMs)
            }
            is RobiApiResult.Failure -> {
                cookieExpiryMs = RobiHttpHelper.combineEarliestExpiry(cookieExpiryMs, dash.sessionExpiresAtMs)
            }
        }

        val cookieHeader = formatCookieHeader(sessionCookies)
        RobiApiResult.Success(
            data = RobiAuthResult(
                normalizedMsisdn = local,
                accessToken = "",
                sessionCookie = cookieHeader,
                sessionExpiresAtMs = cookieExpiryMs,
                summary = summary,
                message = verifyMsg
            ),
            message = verifyMsg,
            updatedSessionCookie = cookieHeader,
            sessionExpiresAtMs = cookieExpiryMs
        )
    }

    suspend fun fetchDashboard(
        line: RobiLineAccount,
        allowTimeoutRetry: Boolean = true
    ): RobiApiResult<RobiBalanceSummary> = withContext(Dispatchers.IO) {
        val cleanRoot = normalizeRobiRootUrl(line.baseUrl)
        val cleanToken = line.accessToken.trim()
            .removePrefix("Bearer ")
            .removePrefix("bearer ")
            .trim()
        val cleanCookie = line.sessionCookie.trim()

        if (cleanCookie.isBlank() && cleanToken.isBlank()) {
            return@withContext RobiApiResult.Failure(
                message = "One-time OTP verification required to reload live Robi balance.",
                isUnauthorized = true
            )
        }

        val cookies = parseCookieHeader(cleanCookie)
        fetchDashboardWithCookies(
            rootUrl = cleanRoot,
            accessToken = cleanToken,
            sessionCookies = cookies,
            allowTimeoutRetry = allowTimeoutRetry,
            existingExpiryMs = line.sessionExpiresAtMs
        )
    }

    private suspend fun fetchDashboardWithCookies(
        rootUrl: String,
        accessToken: String,
        sessionCookies: MutableMap<String, String>,
        allowTimeoutRetry: Boolean,
        existingExpiryMs: Long = 0L
    ): RobiApiResult<RobiBalanceSummary> {
        val actionId = discoveredBalanceActionByRoot[rootUrl] ?: GET_BALANCE_ACTION
        val firstRes = postDashboardActionWithRetry(
            rootUrl = rootUrl,
            actionId = actionId,
            sessionCookies = sessionCookies,
            accessToken = accessToken,
            allowTimeoutRetry = allowTimeoutRetry
        )

        var res = firstRes
        var retriedActionDiscovery = false

        if (shouldDiscoverNewActionId(res)) {
            val pageRes = getPage("$rootUrl$PATH_DASHBOARD", sessionCookies)
            if (pageRes is RawHttpResult.Success) {
                RobiHttpHelper.applySetCookieHeaders(pageRes.rawCookies, sessionCookies)
                val discovered = RobiHttpHelper.discoverActionIdFromHtml(pageRes.body, actionId)
                if (discovered != actionId) {
                    discoveredBalanceActionByRoot[rootUrl] = discovered
                    retriedActionDiscovery = true
                    res = postAction(
                        urlString = "$rootUrl$PATH_DASHBOARD",
                        actionId = discovered,
                        routerState = ROUTER_STATE_DASHBOARD,
                        body = "[]",
                        cookiesToSend = sessionCookies,
                        originUrl = rootUrl,
                        accessToken = accessToken
                    )
                }
            }
        }

        return when (res) {
            is RawHttpResult.Success -> {
                val appliedExp = RobiHttpHelper.applySetCookieHeaders(res.rawCookies, sessionCookies).earliestExpiryMs
                val finalExpiry = if (appliedExp > 0L) appliedExp else existingExpiryMs
                val updatedCookieHeader = formatCookieHeader(sessionCookies)
                when (val parsed = RobiBalanceParser.parseActionResponse(res.body, res.code)) {
                    is RobiActionParseResult.Success -> {
                        val obj = parsed.payload
                        val dataObj = obj.optJSONObject("data")
                            ?: return RobiApiResult.Failure(
                                message = "Robi returned no balance data.",
                                isUnauthorized = true,
                                httpCode = res.code,
                                updatedSessionCookie = updatedCookieHeader,
                                sessionExpiresAtMs = finalExpiry
                            )
                        val summary = RobiBalanceParser.parseDashboardDataObject(
                            data = dataObj,
                            rawJson = obj.toString()
                        ) ?: return RobiApiResult.Failure(
                            message = "Robi returned no balance data.",
                            httpCode = res.code,
                            updatedSessionCookie = updatedCookieHeader,
                            sessionExpiresAtMs = finalExpiry
                        )
                        RobiApiResult.Success(
                            data = summary,
                            updatedSessionCookie = updatedCookieHeader,
                            sessionExpiresAtMs = finalExpiry
                        )
                    }
                    is RobiActionParseResult.ActionError -> {
                        RobiApiResult.Failure(
                            message = parsed.message,
                            isUnauthorized = looksLikeAuthError(parsed.message),
                            httpCode = res.code,
                            updatedSessionCookie = updatedCookieHeader,
                            sessionExpiresAtMs = finalExpiry
                        )
                    }
                    is RobiActionParseResult.Unreadable -> {
                        if (retriedActionDiscovery) discoveredBalanceActionByRoot.remove(rootUrl)
                        RobiApiResult.Failure(
                            message = parsed.message,
                            isUnauthorized = false,
                            httpCode = res.code,
                            updatedSessionCookie = updatedCookieHeader,
                            sessionExpiresAtMs = finalExpiry
                        )
                    }
                }
            }
            is RawHttpResult.HttpError -> {
                val appliedExp = RobiHttpHelper.applySetCookieHeaders(res.rawCookies, sessionCookies).earliestExpiryMs
                val finalExpiry = if (appliedExp > 0L) appliedExp else existingExpiryMs
                val updatedCookieHeader = formatCookieHeader(sessionCookies)
                val unauth = res.code == 401 || res.code == 403
                val defaultMsg = if (unauth) {
                    "Session expired. Re-verify with OTP."
                } else {
                    "Unable to reload balance (HTTP ${res.code})."
                }
                val msg = extractErrorFromActionOrBody(res.body, res.code, defaultMsg)
                RobiApiResult.Failure(
                    message = msg,
                    isUnauthorized = unauth || looksLikeAuthError(msg),
                    httpCode = res.code,
                    updatedSessionCookie = updatedCookieHeader,
                    sessionExpiresAtMs = finalExpiry
                )
            }
            is RawHttpResult.NetworkError -> RobiApiResult.Failure(res.message, isNetworkError = true)
        }
    }

    private suspend fun postDashboardActionWithRetry(
        rootUrl: String,
        actionId: String,
        sessionCookies: MutableMap<String, String>,
        accessToken: String,
        allowTimeoutRetry: Boolean
    ): RawHttpResult {
        val first = postAction(
            urlString = "$rootUrl$PATH_DASHBOARD",
            actionId = actionId,
            routerState = ROUTER_STATE_DASHBOARD,
            body = "[]",
            cookiesToSend = sessionCookies,
            originUrl = rootUrl,
            accessToken = accessToken
        )
        if (allowTimeoutRetry && first is RawHttpResult.NetworkError && first.isTimeout) {
            delay(500L)
            return postAction(
                urlString = "$rootUrl$PATH_DASHBOARD",
                actionId = actionId,
                routerState = ROUTER_STATE_DASHBOARD,
                body = "[]",
                cookiesToSend = sessionCookies,
                originUrl = rootUrl,
                accessToken = accessToken
            )
        }
        return first
    }

    private fun shouldDiscoverNewActionId(res: RawHttpResult): Boolean = when (res) {
        is RawHttpResult.Success -> RobiBalanceParser.parseActionResponse(res.body, res.code) is RobiActionParseResult.Unreadable
        is RawHttpResult.HttpError -> res.code == 400 || res.code == 404
        is RawHttpResult.NetworkError -> false
    }

    private fun extractErrorFromActionOrBody(body: String, code: Int, fallback: String): String {
        return when (val parsed = RobiBalanceParser.parseActionResponse(body, code)) {
            is RobiActionParseResult.ActionError -> parsed.message
            is RobiActionParseResult.Success -> RobiBalanceParser.extractMessage(parsed.payload) ?: fallback
            is RobiActionParseResult.Unreadable -> RobiBalanceParser.extractMessage(body) ?: fallback
        }
    }

    private fun looksLikeAuthError(msg: String): Boolean {
        val lower = msg.lowercase(Locale.US)
        return lower.contains("unauth") ||
            lower.contains("session") ||
            lower.contains("expired") ||
            lower.contains("login") ||
            lower.contains("sign in") ||
            lower.contains("token") ||
            lower.contains("401") ||
            lower.contains("403")
    }

    private sealed interface RawHttpResult {
        data class Success(val code: Int, val body: String, val rawCookies: List<String>) : RawHttpResult
        data class HttpError(val code: Int, val body: String, val rawCookies: List<String>) : RawHttpResult
        data class NetworkError(val message: String, val isTimeout: Boolean = false) : RawHttpResult
    }

    private fun getPage(
        urlString: String,
        cookiesToSend: Map<String, String>
    ): RawHttpResult {
        if (!isTrustedRobiUrl(urlString)) {
            return RawHttpResult.NetworkError("Blocked untrusted Robi endpoint URL.")
        }
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("User-Agent", RobiHttpHelper.BROWSER_USER_AGENT)
                setRequestProperty("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                setRequestProperty("Accept-Language", "en-US,en;q=0.6")
                if (cookiesToSend.isNotEmpty()) {
                    setRequestProperty("Cookie", formatCookieHeader(cookiesToSend))
                }
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
            }
            val code = conn.responseCode
            val cookies = RobiHttpHelper.extractSetCookieHeaders(conn)
            val body = RobiHttpHelper.readResponseBody(conn, code)
            if (code in 200..299) {
                RawHttpResult.Success(code, body, cookies)
            } else {
                RawHttpResult.HttpError(code, body, cookies)
            }
        } catch (_: SocketTimeoutException) {
            RawHttpResult.NetworkError(
                message = "Robi request timed out after ${TIMEOUT_MS / 1000} seconds.",
                isTimeout = true
            )
        } catch (_: Exception) {
            RawHttpResult.NetworkError("Unable to connect to Robi. Check your internet connection.")
        } finally {
            try { conn?.disconnect() } catch (_: Exception) {}
        }
    }

    private fun postAction(
        urlString: String,
        actionId: String,
        routerState: String,
        body: String,
        cookiesToSend: Map<String, String>,
        originUrl: String,
        accessToken: String = ""
    ): RawHttpResult {
        if (!isTrustedRobiUrl(urlString)) {
            return RawHttpResult.NetworkError("Blocked untrusted Robi endpoint URL.")
        }
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                setRequestProperty("User-Agent", RobiHttpHelper.BROWSER_USER_AGENT)
                setRequestProperty("Origin", originUrl)
                setRequestProperty("Accept", "text/x-component")
                setRequestProperty("Accept-Language", "en-US,en;q=0.6")
                setRequestProperty("Content-Type", "text/plain;charset=UTF-8")
                setRequestProperty("Next-Action", actionId)
                setRequestProperty("Next-Router-State-Tree", percentEncode(routerState))
                setRequestProperty("Referer", urlString)
                if (accessToken.isNotBlank()) {
                    setRequestProperty("Authorization", "Bearer $accessToken")
                }
                if (cookiesToSend.isNotEmpty()) {
                    setRequestProperty("Cookie", formatCookieHeader(cookiesToSend))
                }
                doOutput = true
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
            }
            conn.outputStream.use { os ->
                os.write(body.toByteArray(Charsets.UTF_8))
            }
            val code = conn.responseCode
            val responseCookies = RobiHttpHelper.extractSetCookieHeaders(conn)
            val responseBody = RobiHttpHelper.readResponseBody(conn, code)
            if (code in 200..299) {
                RawHttpResult.Success(code, responseBody, responseCookies)
            } else {
                RawHttpResult.HttpError(code, responseBody, responseCookies)
            }
        } catch (_: SocketTimeoutException) {
            RawHttpResult.NetworkError(
                message = "Robi request timed out after ${TIMEOUT_MS / 1000} seconds.",
                isTimeout = true
            )
        } catch (_: Exception) {
            RawHttpResult.NetworkError("Unable to connect to Robi. Check your internet connection.")
        } finally {
            try { conn?.disconnect() } catch (_: Exception) {}
        }
    }

    private fun percentEncode(value: String): String =
        URLEncoder.encode(value, "UTF-8")
            .replace("+", "%20")
            .replace("%7E", "~")

    private fun parseCookieHeader(cookieHeader: String): LinkedHashMap<String, String> {
        val map = LinkedHashMap<String, String>()
        if (cookieHeader.isBlank()) return map
        for (part in cookieHeader.split(";")) {
            val trimmed = part.trim()
            val eqIdx = trimmed.indexOf('=')
            if (eqIdx > 0) {
                val k = trimmed.substring(0, eqIdx).trim()
                val v = trimmed.substring(eqIdx + 1).trim()
                if (k.isNotEmpty() && v.isNotEmpty()) {
                    map[k] = v
                }
            }
        }
        return map
    }

    private fun formatCookieHeader(cookies: Map<String, String>): String =
        cookies.entries.joinToString("; ") { "${it.key}=${it.value}" }
}
