package com.clros.callerid

import android.content.Context

sealed interface CallerIdOtpSendResult {
    data class Sent(
        val requestId: String,
        val method: String,
        val parsedPhoneNumber: String,
        val message: String
    ) : CallerIdOtpSendResult

    data class AlreadyLoggedIn(val installationId: String) : CallerIdOtpSendResult
    data class Failure(val message: String) : CallerIdOtpSendResult
}

sealed interface CallerIdOtpVerifyResult {
    data class Verified(val installationId: String) : CallerIdOtpVerifyResult
    data class Failure(val message: String) : CallerIdOtpVerifyResult
}

sealed interface CallerIdApiLookupResult {
    data class Success(val entry: CallerIdEntry) : CallerIdApiLookupResult
    data class NotFound(val message: String) : CallerIdApiLookupResult
    data class Unauthorized(val message: String) : CallerIdApiLookupResult
    data class RateLimited(val message: String) : CallerIdApiLookupResult
    data class Failure(val message: String) : CallerIdApiLookupResult
}

/**
 * Inert F-Droid build stub for Caller ID API integration.
 * Contains no external caller-ID endpoints, headers, credentials, or HTTP calls.
 */
class CallerIdApiClient(
    @Suppress("UNUSED_PARAMETER") context: Context
) {
    fun hasValidClientSecret(): Boolean = false

    suspend fun requestOtp(
        nationalDigits: String,
        dialingCode: Int,
        countryIso: String,
        deviceId: String = ""
    ): CallerIdOtpSendResult = CallerIdOtpSendResult.Failure(
        "Caller ID lookup is not included in F-Droid builds."
    )

    suspend fun verifyOtp(
        otp: String,
        requestId: String,
        nationalDigits: String,
        dialingCode: Int,
        countryIso: String
    ): CallerIdOtpVerifyResult = CallerIdOtpVerifyResult.Failure(
        "Caller ID lookup is not included in F-Droid builds."
    )

    suspend fun lookupNumber(
        rawHandle: String,
        apiKey: String,
        countryIso: String,
        fastScreeningBudget: Boolean = false
    ): CallerIdApiLookupResult = CallerIdApiLookupResult.NotFound(
        "Caller ID lookup is not included in F-Droid builds."
    )

    companion object {
        internal fun secretLiteralsForRedaction(): List<String> = emptyList()
    }
}
