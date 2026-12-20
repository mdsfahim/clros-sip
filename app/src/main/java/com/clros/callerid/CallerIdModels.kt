package com.clros.callerid

import com.clros.data.local.CallerIdCacheEntity

/**
 * Master toggle for the Caller ID & Spam feature.
 */
const val CALLER_ID_FEATURE_ENABLED: Boolean = true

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

data class CallerIdClientConfig(
    val onboardingVersion: String = DEFAULT_ONBOARDING_VERSION,
    val searchVersion: String = DEFAULT_SEARCH_VERSION,
    val androidOsVersion: String = DEFAULT_ANDROID_OS_VERSION
) {
    val isCustom: Boolean
        get() = onboardingVersion != DEFAULT_ONBOARDING_VERSION ||
            searchVersion != DEFAULT_SEARCH_VERSION ||
            androidOsVersion != DEFAULT_ANDROID_OS_VERSION

    fun onboardingUserAgent(): String = "Truecaller/$onboardingVersion (Android;$androidOsVersion)"

    fun searchUserAgent(): String = "Truecaller/$searchVersion (Android;$androidOsVersion)"

    fun parseOnboardingVersionTriple(): Triple<Int, Int, Int> = parseVersionTriple(onboardingVersion)

    companion object {
        const val DEFAULT_ONBOARDING_VERSION = "26.50.6"
        const val DEFAULT_SEARCH_VERSION = "26.50.6"
        const val DEFAULT_ANDROID_OS_VERSION = "14"

        private val APP_VERSION_REGEX = Regex("^\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}$")
        private val OS_VERSION_REGEX = Regex("^\\d{1,2}(\\.\\d{1,2})?$")

        fun isValidAppVersion(raw: String?): Boolean {
            val trimmed = raw.orEmpty().trim()
            return APP_VERSION_REGEX.matches(trimmed)
        }

        fun isValidOsVersion(raw: String?): Boolean {
            val trimmed = raw.orEmpty().trim()
            if (!OS_VERSION_REGEX.matches(trimmed)) return false
            val major = trimmed.substringBefore('.').toIntOrNull() ?: return false
            return major in 8..20
        }

        fun parseVersionTriple(version: String): Triple<Int, Int, Int> {
            val parts = version.trim().split('.')
            val major = parts.getOrNull(0)?.toIntOrNull() ?: 26
            val minor = parts.getOrNull(1)?.toIntOrNull() ?: 50
            val build = parts.getOrNull(2)?.toIntOrNull() ?: 6
            return Triple(major, minor, build)
        }

        fun validate(
            onboardingVersion: String,
            searchVersion: String,
            androidOsVersion: String
        ): String? {
            if (!isValidAppVersion(searchVersion)) {
                return "Search version must use X.Y.Z format (for example, 26.50.6)."
            }
            if (!isValidAppVersion(onboardingVersion)) {
                return "Onboarding version must use X.Y.Z format (for example, 26.50.6)."
            }
            if (!isValidOsVersion(androidOsVersion)) {
                return "Android OS version must be a number between 8 and 20 (for example, 14)."
            }
            return null
        }

        fun fromStored(
            onboardingVersion: String?,
            searchVersion: String?,
            androidOsVersion: String?
        ): CallerIdClientConfig {
            val safeOnboarding = onboardingVersion?.trim().takeIf { isValidAppVersion(it) }
                ?: DEFAULT_ONBOARDING_VERSION
            val safeSearch = searchVersion?.trim().takeIf { isValidAppVersion(it) }
                ?: DEFAULT_SEARCH_VERSION
            val safeOs = androidOsVersion?.trim().takeIf { isValidOsVersion(it) }
                ?: DEFAULT_ANDROID_OS_VERSION
            return CallerIdClientConfig(
                onboardingVersion = safeOnboarding,
                searchVersion = safeSearch,
                androidOsVersion = safeOs
            )
        }
    }
}

object CallerIdSessionTokenValidator {
    private const val MIN_TOKEN_LENGTH = 12
    private const val MAX_TOKEN_LENGTH = 512

    fun normalize(raw: String?): String = raw.orEmpty().trim()

    fun validate(raw: String?): String? {
        val trimmed = normalize(raw)
        if (trimmed.isEmpty()) return "Paste a session token first."
        if (trimmed.any { it.isWhitespace() }) return "Session token cannot contain spaces or line breaks."
        if (trimmed.length < MIN_TOKEN_LENGTH || trimmed.length > MAX_TOKEN_LENGTH) {
            return "Session token length looks invalid."
        }
        return null
    }
}

data class CallerIdSessionState(
    val isLoggedIn: Boolean = false,
    val phoneNumber: String = "",
    val countryIso: String = "BD",
    val dialingCode: Int = 880,
    val autoLookupEnabled: Boolean = true,
    val spamHandlingMode: SpamHandlingMode = SpamHandlingMode.WARN,
    val hasClientSecret: Boolean = true,
    val clientConfig: CallerIdClientConfig = CallerIdClientConfig(),
    val isUpgradeRequiredPaused: Boolean = false,
    val upgradeRequiredMessage: String = ""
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
