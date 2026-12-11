package com.example.simbalance.teletalk

const val DEFAULT_TELETALK_BASE_URL = "https://teletalk.com.bd"

data class TeletalkBalanceSummary(
    val subscriberName: String = "Subscriber",
    val mainBalance: String = "N/A",
    val mainValidTill: String = "N/A",
    val dataPackage: String = "N/A",
    val remainingData: String = "N/A",
    val dataValidTill: String = "N/A",
    val fetchedAtMs: Long = System.currentTimeMillis()
) {
    val plainMainBalanceAmount: String?
        get() = mainBalance.trim()
            .takeIf { it.isNotBlank() && !it.equals("N/A", ignoreCase = true) }
            ?.replace("৳", "")
            ?.replace("TK", "", ignoreCase = true)
            ?.replace("BDT", "", ignoreCase = true)
            ?.trim()
            ?.takeIf { it.isNotBlank() }

    val cleanExpiryDate: String?
        get() = mainValidTill.trim()
            .takeIf { it.isNotBlank() && !it.equals("N/A", ignoreCase = true) }

    val cleanRemainingData: String?
        get() = remainingData.trim()
            .takeIf { it.isNotBlank() && !it.equals("N/A", ignoreCase = true) }

    val cleanDataPackage: String?
        get() = dataPackage.trim()
            .takeIf { it.isNotBlank() && !it.equals("N/A", ignoreCase = true) }

    val cleanDataValidTill: String?
        get() = dataValidTill.trim()
            .takeIf { it.isNotBlank() && !it.equals("N/A", ignoreCase = true) }

    val extraSummaryLine: String?
        get() {
            val parts = buildList {
                subscriberName.trim()
                    .takeIf { it.isNotBlank() && !it.equals("Subscriber", ignoreCase = true) }
                    ?.let { add(it) }
                cleanDataPackage?.let { add(it) }
            }
            return parts.takeIf { it.isNotEmpty() }?.joinToString(" • ")
        }
}

data class TeletalkLineAccount(
    val id: String = "",
    val msisdn: String = "",
    val password: String = "",
    val sessionCookie: String = "",
    val lastSummaryJson: String = "",
    val lastFetchedAtMs: Long = 0L
) {
    val isConnected: Boolean
        get() = msisdn.isNotBlank() && (
            password.isNotBlank() ||
                sessionCookie.isNotBlank() ||
                lastSummaryJson.isNotBlank()
            )
}

data class TeletalkAuthResult(
    val normalizedMsisdn: String,
    val sessionCookie: String = "",
    val summary: TeletalkBalanceSummary,
    val warningMessage: String? = null
)

sealed interface TeletalkApiResult<out T> {
    data class Success<T>(
        val data: T,
        val message: String = ""
    ) : TeletalkApiResult<T>

    data class Failure(
        val message: String,
        val isUnauthorized: Boolean = false,
        val isNetworkError: Boolean = false,
        val httpCode: Int = 0
    ) : TeletalkApiResult<Nothing>
}
