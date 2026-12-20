package com.clros.callerid

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

class CallerIdPrefs(context: Context) {

    private val prefs: SharedPreferences = createSecurePrefs(context.applicationContext)

    fun saveApiKey(apiKey: String) {
        val trimmed = apiKey.trim()
        prefs.edit()
            .putString(KEY_API_KEY, trimmed)
            .putBoolean(KEY_IS_LOGGED_IN, trimmed.isNotEmpty())
            .apply()
        if (trimmed.isNotEmpty()) {
            clearUpgradePause()
        }
    }

    fun getApiKey(): String = prefs.getString(KEY_API_KEY, "").orEmpty()

    fun isLoggedIn(): Boolean = getApiKey().isNotBlank()

    /**
     * Clears the active session token while keeping the installation's stable onboarding deviceId
     * and any user-configured client version overrides intact to avoid triggering anti-abuse
     * OTP number blocks on re-login.
     */
    fun clearSession() {
        prefs.edit()
            .remove(KEY_API_KEY)
            .putBoolean(KEY_IS_LOGGED_IN, false)
            .remove(KEY_OTP_REQUEST_ID)
            .remove(KEY_UPGRADE_PAUSE_UNTIL_MS)
            .remove(KEY_UPGRADE_PAUSE_MESSAGE)
            .apply()
    }

    fun getOrCreateDeviceId(): String {
        val existing = prefs.getString(KEY_DEVICE_ID, "").orEmpty().trim()
        if (existing.length >= 12) return existing
        val created = generateRandomDeviceId()
        prefs.edit().putString(KEY_DEVICE_ID, created).apply()
        return created
    }

    fun getClientConfig(): CallerIdClientConfig {
        return CallerIdClientConfig.fromStored(
            onboardingVersion = prefs.getString(KEY_ONBOARDING_VERSION, null),
            searchVersion = prefs.getString(KEY_SEARCH_VERSION, null),
            androidOsVersion = prefs.getString(KEY_ANDROID_OS_VERSION, null)
        )
    }

    fun saveClientConfig(config: CallerIdClientConfig) {
        prefs.edit()
            .putString(KEY_ONBOARDING_VERSION, config.onboardingVersion.trim())
            .putString(KEY_SEARCH_VERSION, config.searchVersion.trim())
            .putString(KEY_ANDROID_OS_VERSION, config.androidOsVersion.trim())
            .apply()
    }

    fun resetClientConfig() {
        prefs.edit()
            .remove(KEY_ONBOARDING_VERSION)
            .remove(KEY_SEARCH_VERSION)
            .remove(KEY_ANDROID_OS_VERSION)
            .apply()
    }

    fun getUpgradePauseUntilMs(): Long = prefs.getLong(KEY_UPGRADE_PAUSE_UNTIL_MS, 0L)

    fun getUpgradePauseMessage(): String = prefs.getString(KEY_UPGRADE_PAUSE_MESSAGE, "").orEmpty()

    fun setUpgradePause(untilMs: Long, message: String) {
        prefs.edit()
            .putLong(KEY_UPGRADE_PAUSE_UNTIL_MS, untilMs)
            .putString(KEY_UPGRADE_PAUSE_MESSAGE, message.trim())
            .apply()
    }

    fun clearUpgradePause() {
        prefs.edit()
            .remove(KEY_UPGRADE_PAUSE_UNTIL_MS)
            .remove(KEY_UPGRADE_PAUSE_MESSAGE)
            .apply()
    }

    fun getOtpCooldownUntilMs(): Long = prefs.getLong(KEY_OTP_COOLDOWN_UNTIL_MS, 0L)

    fun setOtpCooldownUntilMs(untilMs: Long) {
        prefs.edit().putLong(KEY_OTP_COOLDOWN_UNTIL_MS, untilMs).apply()
    }

    fun saveCountryIso(iso: String) {
        prefs.edit().putString(KEY_COUNTRY_ISO, iso.trim().uppercase()).apply()
    }

    fun getCountryIso(): String = prefs.getString(KEY_COUNTRY_ISO, "BD").orEmpty().ifBlank { "BD" }

    fun saveNumber(number: String) {
        prefs.edit().putString(KEY_NUMBER, number.trim()).apply()
    }

    fun getNumber(): String = prefs.getString(KEY_NUMBER, "").orEmpty()

    fun saveDialingCode(dialingCode: Int) {
        prefs.edit().putInt(KEY_DIALING_CODE, dialingCode).apply()
    }

    fun getDialingCode(): Int = prefs.getInt(KEY_DIALING_CODE, 880)

    fun saveOtpRequestId(requestId: String) {
        prefs.edit().putString(KEY_OTP_REQUEST_ID, requestId).apply()
    }

    fun getOtpRequestId(): String = prefs.getString(KEY_OTP_REQUEST_ID, "").orEmpty()

    fun setAutoLookupEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_LOOKUP, enabled).apply()
    }

    fun isAutoLookupEnabled(): Boolean = prefs.getBoolean(KEY_AUTO_LOOKUP, true)

    fun setSpamHandlingMode(mode: SpamHandlingMode) {
        prefs.edit().putString(KEY_SPAM_MODE, mode.name).apply()
    }

    fun getSpamHandlingMode(): SpamHandlingMode =
        SpamHandlingMode.fromNameOrDefault(prefs.getString(KEY_SPAM_MODE, SpamHandlingMode.WARN.name))

    fun snapshotSessionState(
        hasClientSecret: Boolean,
        nowMs: Long = System.currentTimeMillis()
    ): CallerIdSessionState {
        val pauseUntil = getUpgradePauseUntilMs()
        val isPaused = nowMs < pauseUntil
        return CallerIdSessionState(
            isLoggedIn = isLoggedIn(),
            phoneNumber = getNumber(),
            countryIso = getCountryIso(),
            dialingCode = getDialingCode(),
            autoLookupEnabled = isAutoLookupEnabled(),
            spamHandlingMode = getSpamHandlingMode(),
            hasClientSecret = hasClientSecret,
            clientConfig = getClientConfig(),
            isUpgradeRequiredPaused = isPaused,
            upgradeRequiredMessage = if (isPaused) {
                getUpgradePauseMessage().ifBlank {
                    "Client version needs an update (HTTP 426). Your session is safe and lookups are paused."
                }
            } else {
                ""
            }
        )
    }

    companion object {
        private const val PREFS_NAME = "clros_caller_id_prefs"
        private const val FALLBACK_PREFS_NAME = "clros_caller_id_prefs_fallback"
        private const val KEY_API_KEY = "api_key"
        private const val KEY_IS_LOGGED_IN = "is_logged_in"
        private const val KEY_COUNTRY_ISO = "country_name_code"
        private const val KEY_NUMBER = "number"
        private const val KEY_DIALING_CODE = "dialing_code"
        private const val KEY_OTP_REQUEST_ID = "otp_request_id"
        private const val KEY_AUTO_LOOKUP = "auto_lookup_enabled"
        private const val KEY_SPAM_MODE = "spam_handling_mode"
        private const val KEY_DEVICE_ID = "onboarding_device_id"
        private const val KEY_ONBOARDING_VERSION = "client_onboarding_version"
        private const val KEY_SEARCH_VERSION = "client_search_version"
        private const val KEY_ANDROID_OS_VERSION = "client_android_os_version"
        private const val KEY_UPGRADE_PAUSE_UNTIL_MS = "upgrade_pause_until_ms"
        private const val KEY_UPGRADE_PAUSE_MESSAGE = "upgrade_pause_message"
        private const val KEY_OTP_COOLDOWN_UNTIL_MS = "otp_cooldown_until_ms"
        private const val DEVICE_ID_CHARS = "0123456789abcdefghijklmnopqrstuvwxyz"
        private val secureRandom = java.security.SecureRandom()

        internal fun generateRandomDeviceId(length: Int = 16): String {
            val sb = StringBuilder(length)
            repeat(length) {
                sb.append(DEVICE_ID_CHARS[secureRandom.nextInt(DEVICE_ID_CHARS.length)])
            }
            return sb.toString()
        }

        private fun createSecurePrefs(context: Context): SharedPreferences {
            return runCatching {
                val masterKey = MasterKey.Builder(context)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build()
                EncryptedSharedPreferences.create(
                    context,
                    PREFS_NAME,
                    masterKey,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
                )
            }.getOrElse {
                context.getSharedPreferences(FALLBACK_PREFS_NAME, Context.MODE_PRIVATE)
            }
        }
    }
}
