package com.clros.callerid

import com.clros.BuildConfig
import com.clros.data.local.CallerIdCacheEntity

/**
 * Master toggle for the Caller ID & Spam feature. Automatically disabled in F-Droid builds.
 */
val CALLER_ID_FEATURE_ENABLED: Boolean = !BuildConfig.FDROID_BUILD

data class CallerIdCountryPreset(
    val iso: String,
    val dialingCode: Int,
    val name: String
)

val CALLER_ID_COUNTRY_PRESETS: List<CallerIdCountryPreset> = listOf(
    CallerIdCountryPreset("BD", 880, "Bangladesh"),
    CallerIdCountryPreset("US", 1, "United States"),
    CallerIdCountryPreset("GB", 44, "United Kingdom"),
    CallerIdCountryPreset("IN", 91, "India"),
    CallerIdCountryPreset("PK", 92, "Pakistan"),
    CallerIdCountryPreset("AE", 971, "United Arab Emirates"),
    CallerIdCountryPreset("SA", 966, "Saudi Arabia"),
    CallerIdCountryPreset("MY", 60, "Malaysia"),
    CallerIdCountryPreset("SG", 65, "Singapore"),
    CallerIdCountryPreset("CA", 1, "Canada"),
    CallerIdCountryPreset("AU", 61, "Australia"),
    CallerIdCountryPreset("DE", 49, "Germany"),
    CallerIdCountryPreset("FR", 33, "France"),
    CallerIdCountryPreset("IT", 39, "Italy"),
    CallerIdCountryPreset("JP", 81, "Japan"),
    CallerIdCountryPreset("KR", 82, "South Korea")
)

/**
 * Configurable incoming spam call handling mode.
 * Defaults to [WARN] so users always see a clear red warning and can opt in to silencing or auto-blocking.
 */
enum class SpamHandlingMode(val label: String) {
    WARN("Warn only"),
    SILENCE("Silence spam"),
    AUTO_BLOCK("Auto-block spam");

    companion object {
        fun fromNameOrDefault(raw: String?): SpamHandlingMode {
            if (raw.isNullOrBlank()) return WARN
            return entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: WARN
        }
    }
}

data class CallerIdEntry(
    val normalizedKey: String,
    val displayNumber: String,
    val callerName: String,
    val imageUrl: String = "",
    val address: String = "",
    val isSpam: Boolean = false,
    val spamType: String = "",
    val spamScore: Int = 0,
    val updatedAtMs: Long = System.currentTimeMillis()
) {
    fun isFresh(nowMs: Long = System.currentTimeMillis(), ttlMs: Long = CACHE_TTL_MS): Boolean {
        val age = nowMs - updatedAtMs
        return age in 0L until ttlMs
    }

    fun toEntity(): CallerIdCacheEntity = CallerIdCacheEntity(
        normalizedKey = normalizedKey,
        displayNumber = displayNumber,
        callerName = callerName,
        imageUrl = imageUrl,
        address = address,
        isSpam = isSpam,
        spamType = spamType,
        spamScore = spamScore,
        updatedAtMs = updatedAtMs
    )

    companion object {
        const val CACHE_TTL_MS: Long = 7L * 24L * 60L * 60L * 1000L

        fun fromEntity(entity: CallerIdCacheEntity): CallerIdEntry = CallerIdEntry(
            normalizedKey = entity.normalizedKey,
            displayNumber = entity.displayNumber,
            callerName = entity.callerName,
            imageUrl = entity.imageUrl,
            address = entity.address,
            isSpam = entity.isSpam,
            spamType = entity.spamType,
            spamScore = entity.spamScore,
            updatedAtMs = entity.updatedAtMs
        )
    }
}

data class CallerIdSessionState(
    val isLoggedIn: Boolean = false,
    val phoneNumber: String = "",
    val countryIso: String = "BD",
    val dialingCode: Int = 880,
    val autoLookupEnabled: Boolean = true,
    val spamHandlingMode: SpamHandlingMode = SpamHandlingMode.WARN,
    val hasClientSecret: Boolean = true
)

sealed interface CallerIdOtpStage {
    data object Idle : CallerIdOtpStage
    data object SendingOtp : CallerIdOtpStage
    data class OtpSent(
        val method: String = "",
        val parsedPhoneNumber: String = "",
        val message: String = ""
    ) : CallerIdOtpStage
    data object VerifyingOtp : CallerIdOtpStage
    data class Error(val message: String) : CallerIdOtpStage
}

sealed interface CallerIdLookupState {
    data object Idle : CallerIdLookupState
    data class Loading(val query: String) : CallerIdLookupState
    data class Result(val entry: CallerIdEntry, val fromCache: Boolean) : CallerIdLookupState
    data class NotFound(val query: String, val message: String) : CallerIdLookupState
    data class Error(val message: String) : CallerIdLookupState
}

data class ResolvedCallerDisplay(
    val name: String,
    val isFromCallerId: Boolean,
    val callerIdName: String = "",
    val isSpam: Boolean = false,
    val spamScore: Int = 0,
    val spamType: String = "",
    val imageUrl: String = "",
    val address: String = ""
)
