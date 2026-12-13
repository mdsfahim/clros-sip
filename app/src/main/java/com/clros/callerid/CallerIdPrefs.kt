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
    }

    fun getApiKey(): String = prefs.getString(KEY_API_KEY, "").orEmpty()

    fun isLoggedIn(): Boolean = getApiKey().isNotBlank()

    fun clearSession() {
        prefs.edit()
            .remove(KEY_API_KEY)
            .putBoolean(KEY_IS_LOGGED_IN, false)
            .remove(KEY_OTP_REQUEST_ID)
            .apply()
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

    fun snapshotSessionState(hasClientSecret: Boolean): CallerIdSessionState = CallerIdSessionState(
        isLoggedIn = isLoggedIn(),
        phoneNumber = getNumber(),
        countryIso = getCountryIso(),
        dialingCode = getDialingCode(),
        autoLookupEnabled = isAutoLookupEnabled(),
        spamHandlingMode = getSpamHandlingMode(),
        hasClientSecret = hasClientSecret
    )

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
