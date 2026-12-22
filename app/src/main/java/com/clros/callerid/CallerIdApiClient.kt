package com.clros.callerid

import android.content.Context
import android.net.Uri
import android.os.Build
import com.clros.BuildConfig
import com.clros.diagnostics.DiagnosticErrorLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit

sealed interface CallerIdOtpSendResult {
    data class Sent(
        val requestId: String,
        val method: String,
        val parsedPhoneNumber: String,
        val message: String
    ) : CallerIdOtpSendResult

    data class AlreadyLoggedIn(val installationId: String) : CallerIdOtpSendResult
    data class UpgradeRequired(val message: String) : CallerIdOtpSendResult
    data class Failure(val message: String, val isRateLimited: Boolean = false) : CallerIdOtpSendResult
}

sealed interface CallerIdOtpVerifyResult {
    data class Verified(val installationId: String) : CallerIdOtpVerifyResult
    data class UpgradeRequired(val message: String) : CallerIdOtpVerifyResult
    data class Failure(val message: String) : CallerIdOtpVerifyResult
}

sealed interface CallerIdApiLookupResult {
    data class Success(val entry: CallerIdEntry) : CallerIdApiLookupResult
    data class NotFound(val message: String) : CallerIdApiLookupResult
    data class Unauthorized(val message: String) : CallerIdApiLookupResult
    data class RateLimited(val message: String) : CallerIdApiLookupResult
    data class UpgradeRequired(val message: String) : CallerIdApiLookupResult
    data class Failure(val message: String) : CallerIdApiLookupResult
}

class CallerIdApiClient(
    context: Context,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(18, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .build(),
    private val screeningClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(2, TimeUnit.SECONDS)
        .readTimeout(2500, TimeUnit.MILLISECONDS)
        .writeTimeout(2, TimeUnit.SECONDS)
        .build()
) {
    private val appContext = context.applicationContext

    fun hasValidClientSecret(): Boolean {
        return isValidClientSecret(readClientSecret())
    }

    private fun readClientSecret(): String {
        val raw = runCatching { BuildConfig.TRUECALLER_CLIENT_SECRET }.getOrDefault("")
        return normalizeClientSecret(raw)
    }

    suspend fun requestOtp(
        nationalDigits: String,
        dialingCode: Int,
        countryIso: String,
        deviceId: String = CallerIdPrefs.generateRandomDeviceId(),
        clientConfig: CallerIdClientConfig = CallerIdClientConfig()
    ): CallerIdOtpSendResult = withContext(Dispatchers.IO) {
        val secret = readClientSecret()
        if (!isValidClientSecret(secret)) {
            return@withContext CallerIdOtpSendResult.Failure(
                "Caller ID client secret is not configured in build secrets."
            )
        }
        if (!CallerIdUtils.isInternetAvailable(appContext)) {
            return@withContext CallerIdOtpSendResult.Failure("No internet connection.")
        }

        runCatching {
            val (majorVer, minorVer, buildVer) = clientConfig.parseOnboardingVersionTriple()
            val appObj = JSONObject()
                .put("buildVersion", buildVer)
                .put("majorVersion", majorVer)
                .put("minorVersion", minorVer)
                .put("store", "GOOGLE_PLAY")

            val effectiveDeviceId = deviceId.trim().ifBlank { CallerIdPrefs.generateRandomDeviceId() }
            val deviceObj = JSONObject()
                .put("deviceId", effectiveDeviceId)
                .put("language", "en")
                .put("manufacturer", Build.MANUFACTURER)
                .put("model", Build.MODEL)
                .put("osName", "Android")
                .put("osVersion", clientConfig.androidOsVersion)
                .put("mobileServices", JSONArray().put("GMS"))

            val installationDetails = JSONObject()
                .put("app", appObj)
                .put("device", deviceObj)
                .put("language", "en")

            val payload = JSONObject()
                .put("countryCode", countryIso.uppercase())
                .put("dialingCode", dialingCode)
                .put("installationDetails", installationDetails)
                .put("phoneNumber", nationalDigits)
                .put("region", "region-2")
                .put("sequenceNo", 2)

            val request = Request.Builder()
                .url(SEND_OTP_URL)
                .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                .addHeader("content-type", "application/json; charset=UTF-8")
                .addHeader("accept-encoding", "gzip")
                .addHeader("user-agent", clientConfig.onboardingUserAgent())
                .addHeader("clientsecret", secret)
                .build()

            client.newCall(request).execute().use { response ->
                val text = decodeBody(response.body?.bytes())
                if (isUpgradeRequiredResponse(response.code, text)) {
                    return@withContext CallerIdOtpSendResult.UpgradeRequired(
                        formatUpgradeRequiredMessage(text)
                    )
                }
                if (!response.isSuccessful) {
                    val isRateLimited = response.code == 429
                    val fallback = if (isRateLimited) {
                        "Too many OTP requests or number temporarily blocked. Wait before retrying or use a manual session token."
                    } else {
                        "Could not send OTP."
                    }
                    return@withContext CallerIdOtpSendResult.Failure(
                        message = extractHttpErrorMessage(response.code, text, fallback),
                        isRateLimited = isRateLimited
                    )
                }
                val json = JSONObject(text)
                if (!json.has("status")) {
                    return@withContext CallerIdOtpSendResult.Failure("Unexpected server response.")
                }
                when (val status = json.getInt("status")) {
                    1, 9 -> {
                        val requestId = json.optString("requestId", "")
                        if (requestId.isBlank()) {
                            CallerIdOtpSendResult.Failure("Missing OTP request reference from server.")
                        } else {
                            CallerIdOtpSendResult.Sent(
                                requestId = requestId,
                                method = json.optString("method", ""),
                                parsedPhoneNumber = json.optString("parsedPhoneNumber", ""),
                                message = json.optString("message", "")
                            )
                        }
                    }
                    3 -> {
                        val installId = json.optString("installationId", "")
                        if (installId.isNotBlank()) {
                            CallerIdOtpSendResult.AlreadyLoggedIn(installId)
                        } else {
                            CallerIdOtpSendResult.Failure("Missing session token in response.")
                        }
                    }
                    5, 6 -> CallerIdOtpSendResult.Failure(
                        message = json.optString(
                            "message",
                            "Too many OTP requests or number temporarily blocked. Wait before retrying or use a manual session token."
                        ),
                        isRateLimited = true
                    )
                    else -> CallerIdOtpSendResult.Failure(
                        json.optString("message", "Unable to send OTP (status $status).")
                    )
                }
            }
        }.getOrElse { err ->
            CallerIdOtpSendResult.Failure(friendlyNetworkError(err, "Failed to send OTP."))
        }
    }

    suspend fun verifyOtp(
        otp: String,
        requestId: String,
        nationalDigits: String,
        dialingCode: Int,
        countryIso: String,
        clientConfig: CallerIdClientConfig = CallerIdClientConfig()
    ): CallerIdOtpVerifyResult = withContext(Dispatchers.IO) {
        val secret = readClientSecret()
        if (!isValidClientSecret(secret)) {
            return@withContext CallerIdOtpVerifyResult.Failure(
                "Caller ID client secret is not configured in build secrets."
            )
        }
        if (!CallerIdUtils.isInternetAvailable(appContext)) {
            return@withContext CallerIdOtpVerifyResult.Failure("No internet connection.")
        }

        val payload = JSONObject()
            .put("token", otp.trim())
            .put("requestId", requestId)
            .put("phoneNumber", nationalDigits)
            .put("dialingCode", dialingCode)
            .put("countryCode", countryIso.uppercase())

        val userAgent = clientConfig.onboardingUserAgent()
        runCatching {
            val (code, text) = postOnboardingJson(VERIFY_OTP_URL, payload, secret, userAgent)
            if (isUpgradeRequiredResponse(code, text)) {
                return@withContext CallerIdOtpVerifyResult.UpgradeRequired(
                    formatUpgradeRequiredMessage(text)
                )
            }
            if (code !in 200..299) {
                return@withContext CallerIdOtpVerifyResult.Failure(
                    extractHttpErrorMessage(code, text, "OTP verification failed.")
                )
            }
            val json = JSONObject(text)
            if (!json.has("status")) {
                return@withContext CallerIdOtpVerifyResult.Failure("Unexpected verification response.")
            }
            when (val status = json.getInt("status")) {
                2 -> {
                    if (json.optBoolean("suspended", false)) {
                        CallerIdOtpVerifyResult.Failure("This Caller ID account has been suspended.")
                    } else {
                        val installId = json.optString("installationId", "")
                        if (installId.isNotBlank()) {
                            CallerIdOtpVerifyResult.Verified(installId)
                        } else {
                            CallerIdOtpVerifyResult.Failure("Session token missing in response.")
                        }
                    }
                }
                11, 40101 -> CallerIdOtpVerifyResult.Failure("Invalid OTP code. Check and try again.")
                7 -> CallerIdOtpVerifyResult.Failure("OTP retry limit exceeded. Request a new code.")
                17 -> {
                    val (completeCode, completeText) = postOnboardingJson(COMPLETE_ONBOARDING_URL, payload, secret, userAgent)
                    if (isUpgradeRequiredResponse(completeCode, completeText)) {
                        CallerIdOtpVerifyResult.UpgradeRequired(formatUpgradeRequiredMessage(completeText))
                    } else if (completeCode !in 200..299) {
                        CallerIdOtpVerifyResult.Failure("Onboarding completion failed (HTTP $completeCode).")
                    } else {
                        val completeObj = JSONObject(completeText)
                        val installId = completeObj.optString("installationId", "")
                        if (installId.isNotBlank()) {
                            CallerIdOtpVerifyResult.Verified(installId)
                        } else {
                            CallerIdOtpVerifyResult.Failure("Could not complete account setup.")
                        }
                    }
                }
                else -> CallerIdOtpVerifyResult.Failure(
                    json.optString("message", "Verification failed (status $status).")
                )
            }
        }.getOrElse { err ->
            CallerIdOtpVerifyResult.Failure(friendlyNetworkError(err, "OTP verification failed."))
        }
    }

    suspend fun lookupNumber(
        rawHandle: String,
        apiKey: String,
        countryIso: String,
        fastScreeningBudget: Boolean = false,
        clientConfig: CallerIdClientConfig = CallerIdClientConfig()
    ): CallerIdApiLookupResult = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext CallerIdApiLookupResult.Unauthorized("Sign in to Caller ID first.")
        }
        val phoneNumber = CallerIdUtils.extractNumberFromSipOrSim(rawHandle)
        if (!CallerIdUtils.isLookupablePhoneNumber(phoneNumber)) {
            return@withContext CallerIdApiLookupResult.Failure("Enter a valid phone number.")
        }
        if (!CallerIdUtils.isInternetAvailable(appContext)) {
            return@withContext CallerIdApiLookupResult.Failure("No internet connection.")
        }

        val url = "$SEARCH_URL?q=${Uri.encode(phoneNumber)}" +
            "&countryCode=${Uri.encode(countryIso.uppercase())}" +
            "&type=4&locAddr=&encoding=json"

        val initialUserAgent = clientConfig.searchUserAgent()
        val httpClient = if (fastScreeningBudget) screeningClient else client

        runCatching {
            var response = executeSearchCall(httpClient, url, apiKey, initialUserAgent)
            if (isUpgradeRequiredResponse(response.code, response.bodyText) &&
                !initialUserAgent.equals(FALLBACK_SEARCH_USER_AGENT, ignoreCase = true)
            ) {
                response = executeSearchCall(httpClient, url, apiKey, FALLBACK_SEARCH_USER_AGENT)
            }
            if (isUpgradeRequiredResponse(response.code, response.bodyText)) {
                return@withContext CallerIdApiLookupResult.UpgradeRequired(
                    formatUpgradeRequiredMessage(response.bodyText)
                )
            }
            when (response.code) {
                401, 403 -> return@withContext CallerIdApiLookupResult.Unauthorized(
                    "Session expired. Sign in again or paste an active session token."
                )
                429 -> return@withContext CallerIdApiLookupResult.RateLimited(
                    extractHttpErrorMessage(
                        response.code,
                        response.bodyText,
                        "Lookup rate limit reached. Try again shortly."
                    )
                )
            }
            if (!response.isSuccessful) {
                return@withContext CallerIdApiLookupResult.Failure(
                    extractHttpErrorMessage(response.code, response.bodyText, "Lookup failed.")
                )
            }
            if (response.bodyText.isBlank()) {
                return@withContext CallerIdApiLookupResult.Failure("Empty response from server.")
            }
            parseSearchResponse(response.bodyText, rawHandle, phoneNumber, countryIso)
        }.getOrElse { err ->
            CallerIdApiLookupResult.Failure(friendlyNetworkError(err, "Lookup failed."))
        }
    }

    private data class RawSearchResponse(
        val code: Int,
        val isSuccessful: Boolean,
        val bodyText: String
    )

    private fun executeSearchCall(
        httpClient: OkHttpClient,
        url: String,
        apiKey: String,
        userAgent: String
    ): RawSearchResponse {
        val request = Request.Builder()
            .url(url)
            .addHeader("accept", "application/json")
            .addHeader("authorization", "Bearer $apiKey")
            .addHeader("accept-encoding", "gzip")
            .addHeader("user-agent", userAgent)
            .build()

        httpClient.newCall(request).execute().use { response ->
            val rawBytes = response.body?.bytes()
            return RawSearchResponse(
                code = response.code,
                isSuccessful = response.isSuccessful,
                bodyText = decodeBody(rawBytes)
            )
        }
    }

    private fun postOnboardingJson(
        url: String,
        payload: JSONObject,
        secret: String,
        userAgent: String
    ): Pair<Int, String> {
        val request = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .addHeader("content-type", "application/json; charset=UTF-8")
            .addHeader("accept-encoding", "gzip")
            .addHeader("user-agent", userAgent)
            .addHeader("clientsecret", secret)
            .build()

        client.newCall(request).execute().use { response ->
            val text = decodeBody(response.body?.bytes())
            return response.code to text
        }
    }

    private fun decodeBody(bytes: ByteArray?): String {
        if (bytes == null || bytes.isEmpty()) return ""
        return if (CallerIdUtils.isGzipEncoded(bytes)) {
            CallerIdUtils.decompressGzip(bytes)
        } else {
            String(bytes, StandardCharsets.UTF_8)
        }
    }

    private fun extractHttpErrorMessage(code: Int, rawBody: String, fallback: String): String {
        val jsonMsg = runCatching {
            val obj = JSONObject(rawBody)
            obj.optString("message", "").ifBlank { obj.optString("error", "") }
        }.getOrNull()?.trim().orEmpty()
        val rawResult = when {
            code == 429 -> jsonMsg.ifBlank { "Too many requests. Please try again later." }
            jsonMsg.isNotEmpty() -> "$jsonMsg (HTTP $code)"
            else -> "$fallback (HTTP $code)"
        }
        return DiagnosticErrorLogger.sanitizeText(rawResult)
    }

    private fun friendlyNetworkError(err: Throwable, fallback: String): String {
        return when (err) {
            is java.net.SocketTimeoutException -> "Request timed out. Check your connection."
            is java.net.UnknownHostException -> "Cannot reach Caller ID server. Check internet."
            is IllegalArgumentException -> {
                val msg = err.message.orEmpty()
                if (msg.contains("clientsecret", ignoreCase = true) ||
                    msg.contains("authorization", ignoreCase = true)
                ) {
                    "Caller ID configuration error. Check build secrets."
                } else {
                    DiagnosticErrorLogger.sanitizeText(msg).take(140).takeIf { it.isNotBlank() } ?: fallback
                }
            }
            else -> {
                val raw = err.message.orEmpty()
                DiagnosticErrorLogger.sanitizeText(raw).take(140).takeIf { it.isNotBlank() } ?: fallback
            }
        }
    }

    companion object {
        private const val CLIENT_SECRET_PLACEHOLDER = "your_truecaller_client_secret_here"
        private const val SEND_OTP_URL = "https://account-asia-south1.truecaller.com/v2/sendOnboardingOtp"
        private const val VERIFY_OTP_URL = "https://account-asia-south1.truecaller.com/v1/verifyOnboardingOtp"
        private const val COMPLETE_ONBOARDING_URL = "https://account-asia-south1.truecaller.com/v1/completeOnboarding"
        private const val SEARCH_URL = "https://search5-noneu.truecaller.com/v2/search"
        private const val UPGRADE_REQUIRED_STATUS_CODE = 42601
        internal const val FALLBACK_SEARCH_USER_AGENT = "Truecaller/26.51.5 (Android;16)"
        private val JSON_MEDIA_TYPE = "application/json; charset=UTF-8".toMediaType()

        internal fun isUpgradeRequiredResponse(httpCode: Int, rawBody: String): Boolean {
            if (httpCode == 426) return true
            if (rawBody.isBlank()) return false
            return runCatching {
                val obj = JSONObject(rawBody)
                obj.optInt("status", -1) == UPGRADE_REQUIRED_STATUS_CODE ||
                    obj.optInt("code", -1) == UPGRADE_REQUIRED_STATUS_CODE
            }.getOrDefault(false)
        }

        internal fun formatUpgradeRequiredMessage(rawBody: String): String {
            val serverMessage = runCatching {
                val obj = JSONObject(rawBody)
                obj.optString("message", "").ifBlank { obj.optString("error", "") }
            }.getOrNull()?.trim().orEmpty()
            return if (serverMessage.isNotEmpty() && !serverMessage.equals("Client must be upgraded", ignoreCase = true)) {
                DiagnosticErrorLogger.sanitizeText("HTTP 426 · Session safe · ${serverMessage.take(80)}")
            } else {
                "HTTP 426 · Session safe · Update client version"
            }
        }

        internal fun secretLiteralsForRedaction(): List<String> = buildList {
            val rawTruecaller = runCatching { BuildConfig.TRUECALLER_CLIENT_SECRET }.getOrDefault("")
            val cleaned = normalizeClientSecret(rawTruecaller)
            if (cleaned.length >= 6 && !cleaned.equals(CLIENT_SECRET_PLACEHOLDER, ignoreCase = true)) {
                add(cleaned)
                val rawTrimmed = rawTruecaller.trim()
                if (rawTrimmed.length >= 6 && rawTrimmed != cleaned) {
                    add(rawTrimmed)
                }
            }
        }

        internal fun normalizeClientSecret(raw: String?): String {
            var cleaned = raw.orEmpty()
                .replace("\r", "")
                .replace("\n", "")
                .trim()
            if (cleaned.length >= 2 &&
                ((cleaned.startsWith('"') && cleaned.endsWith('"')) ||
                    (cleaned.startsWith('\'') && cleaned.endsWith('\'')))
            ) {
                cleaned = cleaned.substring(1, cleaned.length - 1).trim()
            }
            return cleaned
        }

        internal fun isValidClientSecret(raw: String?): Boolean {
            val normalized = normalizeClientSecret(raw)
            return normalized.isNotEmpty() &&
                !normalized.equals(CLIENT_SECRET_PLACEHOLDER, ignoreCase = true)
        }

        internal fun parseSearchResponse(
            jsonStr: String,
            rawHandle: String,
            extractedPhone: String,
            defaultRegionIso: String
        ): CallerIdApiLookupResult {
            val root = runCatching { JSONObject(jsonStr) }.getOrNull()
                ?: return CallerIdApiLookupResult.Failure("Invalid server response.")
            val data = root.optJSONArray("data")
            if (data == null || data.length() == 0) {
                return CallerIdApiLookupResult.NotFound("No Caller ID record found for $extractedPhone")
            }
            val first = data.optJSONObject(0)
                ?: return CallerIdApiLookupResult.NotFound("No Caller ID record found for $extractedPhone")
            val callerName = first.optString("name", "").trim()
            val imageUrl = first.optString("image", "").trim()

            var address = ""
            val addresses = first.optJSONArray("addresses")
            if (addresses != null && addresses.length() > 0) {
                val addr = addresses.optJSONObject(0)
                if (addr != null) {
                    val city = addr.optString("city", "").trim()
                    val cc = addr.optString("countryCode", "").trim()
                    val countryName = if (cc.isNotEmpty()) CallerIdUtils.getCountryNameByIso(cc) else ""
                    address = when {
                        city.isNotEmpty() && countryName.isNotEmpty() -> "$city, $countryName"
                        city.isNotEmpty() -> city
                        countryName.isNotEmpty() -> countryName
                        else -> ""
                    }
                }
            }

            val spamObj = first.optJSONObject("spamInfo")
            val spamScore = spamObj?.optInt("spamScore", 0) ?: first.optInt("spamScore", 0)
            val spamType = spamObj?.optString("spamType", "").orEmpty()
                .ifBlank { first.optString("spamType", "") }
            val isSpam = spamObj != null || spamScore > 0 || spamType.isNotBlank()

            if (callerName.isBlank() && !isSpam) {
                return CallerIdApiLookupResult.NotFound("No caller name available for $extractedPhone")
            }

            val effectiveName = callerName.ifBlank { "Suspected Spam" }
            val canonical = CallerIdUtils.canonicalKey(extractedPhone.ifBlank { rawHandle }, defaultRegionIso)
            val phonesArray = first.optJSONArray("phones")
            val formattedE164 = phonesArray?.optJSONObject(0)?.optString("e164Format", "").orEmpty()
            val displayNum = formattedE164.ifBlank { extractedPhone.ifBlank { rawHandle } }

            return CallerIdApiLookupResult.Success(
                CallerIdEntry(
                    normalizedKey = canonical,
                    displayNumber = displayNum,
                    callerName = effectiveName,
                    imageUrl = imageUrl,
                    address = address,
                    isSpam = isSpam,
                    spamType = spamType,
                    spamScore = spamScore,
                    updatedAtMs = System.currentTimeMillis()
                )
            )
        }
    }
}
