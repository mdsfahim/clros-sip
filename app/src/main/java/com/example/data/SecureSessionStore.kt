package com.example.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.example.sip.SipTransportProtocol

data class SavedSipCredentials(
    val username: String,
    val password: String,
    val transport: SipTransportProtocol,
    val rememberMe: Boolean
)

/**
 * Persists Bangla Call SIP credentials and transport preference using AES-256
 * EncryptedSharedPreferences backed by Android Keystore.
 */
class SecureSessionStore(context: Context) {

    private val appContext = context.applicationContext

    private val prefs: SharedPreferences by lazy {
        createEncryptedPrefs()
    }

    private fun createEncryptedPrefs(): SharedPreferences {
        return try {
            buildEncryptedPrefs()
        } catch (_: Exception) {
            // If Android Keystore keys were invalidated (e.g., backup restore),
            // reset the corrupted encrypted file and recreate fresh encrypted storage.
            appContext.deleteSharedPreferences(PREFS_FILE_NAME)
            buildEncryptedPrefs()
        }
    }

    private fun buildEncryptedPrefs(): SharedPreferences {
        val masterKey = MasterKey.Builder(appContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()

        return EncryptedSharedPreferences.create(
            appContext,
            PREFS_FILE_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    fun saveSession(
        username: String,
        password: String,
        transport: SipTransportProtocol,
        rememberMe: Boolean
    ) {
        prefs.edit().apply {
            if (rememberMe) {
                putString(KEY_USERNAME, username)
                putString(KEY_PASSWORD, password)
                putString(KEY_TRANSPORT, transport.name)
                putBoolean(KEY_REMEMBER_ME, true)
                putBoolean(KEY_IS_LOGGED_IN, true)
            } else {
                remove(KEY_USERNAME)
                remove(KEY_PASSWORD)
                putString(KEY_TRANSPORT, transport.name)
                putBoolean(KEY_REMEMBER_ME, false)
                putBoolean(KEY_IS_LOGGED_IN, false)
            }
            apply()
        }
    }

    fun updateTransport(transport: SipTransportProtocol) {
        prefs.edit().putString(KEY_TRANSPORT, transport.name).apply()
    }

    fun getSavedSession(): SavedSipCredentials? {
        val loggedIn = prefs.getBoolean(KEY_IS_LOGGED_IN, false)
        val rememberMe = prefs.getBoolean(KEY_REMEMBER_ME, false)
        if (!loggedIn || !rememberMe) return null

        val username = prefs.getString(KEY_USERNAME, null)?.trim().orEmpty()
        val password = prefs.getString(KEY_PASSWORD, null).orEmpty()
        if (username.isEmpty() || password.isEmpty()) return null

        val transportName = prefs.getString(KEY_TRANSPORT, SipTransportProtocol.UDP.name)
        val transport = SipTransportProtocol.entries.firstOrNull { it.name == transportName }
            ?: SipTransportProtocol.UDP

        return SavedSipCredentials(
            username = username,
            password = password,
            transport = transport,
            rememberMe = true
        )
    }

    fun getPreferredTransport(): SipTransportProtocol {
        val name = prefs.getString(KEY_TRANSPORT, SipTransportProtocol.UDP.name)
        return SipTransportProtocol.entries.firstOrNull { it.name == name }
            ?: SipTransportProtocol.UDP
    }

    fun clearSession() {
        prefs.edit().clear().apply()
    }

    companion object {
        private const val PREFS_FILE_NAME = "clros_sip_secure_session"
        private const val KEY_USERNAME = "sip_username"
        private const val KEY_PASSWORD = "sip_password"
        private const val KEY_TRANSPORT = "sip_transport"
        private const val KEY_REMEMBER_ME = "sip_remember_me"
        private const val KEY_IS_LOGGED_IN = "sip_is_logged_in"
    }
}
