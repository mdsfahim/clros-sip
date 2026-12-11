package com.example.simbalance.robi

import java.util.Locale

const val DEFAULT_ROBI_BASE_URL = "https://www.robi.com.bd/en"

data class RobiBalanceSummary(
    val mainBalance: Double? = null,
    val balanceUnit: String = "৳",
    val availableBalance: String = "",
    val balanceValidity: String = "",
    val internetBalance: Double? = null,
    val internetBalanceStr: String = "",
    val internetUnit: String = "GB",
    val voiceBalance: Int? = null,
    val voiceUnit: String = "Mins",
    val smsBalance: Int? = null,
    val smsUnit: String = "SMS",
    val points: Int? = null,
    val loyaltyCategory: String = "",
    val rawJson: String = "",
    val fetchedAtMs: Long = System.currentTimeMillis()
) {
    val mainBalanceDisplay: String
        get() = when {
            mainBalance != null -> {
                val unit = balanceUnit.ifBlank { "৳" }
                "$unit ${String.format(Locale.US, "%.2f", mainBalance)}"
            }
            availableBalance.isNotBlank() -> availableBalance
            else -> "—"
        }

    val plainMainBalanceAmount: String?
        get() = when {
            mainBalance != null -> String.format(Locale.US, "%.2f", mainBalance)
            availableBalance.isNotBlank() -> availableBalance
            else -> null
        }

    val internetBalanceDisplay: String
        get() = when {
            internetBalanceStr.isNotBlank() -> internetBalanceStr
            internetBalance != null -> "${String.format(Locale.US, "%.2f", internetBalance)} ${internetUnit.ifBlank { "GB" }}"
            else -> "—"
        }

    val voiceBalanceDisplay: String
        get() = voiceBalance?.let { "$it ${voiceUnit.ifBlank { "Mins" }}" } ?: "—"

    val smsBalanceDisplay: String
        get() = smsBalance?.let { "$it ${smsUnit.ifBlank { "SMS" }}" } ?: "—"

    val extraSummaryLine: String?
        get() {
            val parts = buildList {
                loyaltyCategory.takeIf { it.isNotBlank() }?.let { add(it) }
                points?.takeIf { it > 0 }?.let { add("$it pts") }
            }
            return parts.takeIf { it.isNotEmpty() }?.joinToString(" • ")
        }
}

data class RobiLineAccount(
    val id: String = "",
    val msisdn: String = "",
    val label: String = "",
    val baseUrl: String = DEFAULT_ROBI_BASE_URL,
    val accessToken: String = "",
    val sessionCookie: String = "",
    val sessionExpiresAtMs: Long = 0L,
    val requiresReauth: Boolean = false,
    val lastDashboardJson: String = "",
    val lastFetchedAtMs: Long = 0L
) {
    val isVerified: Boolean
        get() = msisdn.isNotBlank() && (
            accessToken.isNotBlank() ||
                sessionCookie.isNotBlank() ||
                lastDashboardJson.isNotBlank()
            )
}

data class RobiAuthResult(
    val normalizedMsisdn: String,
    val accessToken: String = "",
    val sessionCookie: String = "",
    val sessionExpiresAtMs: Long = 0L,
    val summary: RobiBalanceSummary? = null,
    val message: String = ""
)

sealed interface RobiApiResult<out T> {
    data class Success<T>(
        val data: T,
        val message: String = "",
        val updatedSessionCookie: String = "",
        val sessionExpiresAtMs: Long = 0L
    ) : RobiApiResult<T>

    data class Failure(
        val message: String,
        val isUnauthorized: Boolean = false,
        val isNetworkError: Boolean = false,
        val httpCode: Int = 0,
        val updatedSessionCookie: String = "",
        val sessionExpiresAtMs: Long = 0L
    ) : RobiApiResult<Nothing>
}
