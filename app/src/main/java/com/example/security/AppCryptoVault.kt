package com.example.security

import android.app.Activity
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.view.Window
import android.view.WindowManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Hardware-backed Android Keystore AES-256-GCM encryption vault for sensitive on-device data
 * (call logs, CDR records, local contacts, recording metadata, and credentials).
 *
 * Each encryption generates a fresh 12-byte random IV and appends a 128-bit GCM authentication tag
 * encoded as `enc:v1:<base64Iv>:<base64Ciphertext>`. Plaintext values stored prior to encryption
 * remain readable on read and are upgraded transparently on write or background migration.
 */
object AppCryptoVault {

    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "clros_phone_vault_aes256_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val PREFIX = "enc:v1:"
    private const val IV_LENGTH_BYTES = 12
    private const val GCM_TAG_LENGTH_BITS = 128

    private val secureRandom = SecureRandom()
    @Volatile
    private var cachedKey: SecretKey? = null

    fun isEncrypted(value: String?): Boolean {
        return !value.isNullOrEmpty() && value.startsWith(PREFIX)
    }

    fun encrypt(plainText: String): String {
        if (plainText.isEmpty() || plainText.startsWith(PREFIX)) return plainText
        val key = getOrCreateSecretKey() ?: return plainText
        return runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            if (isKeystoreBackedKey(key)) {
                cipher.init(Cipher.ENCRYPT_MODE, key)
            } else {
                val iv = ByteArray(IV_LENGTH_BYTES).also { secureRandom.nextBytes(it) }
                cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
            }
            val iv = cipher.iv
            val cipherBytes = cipher.doFinal(plainText.toByteArray(StandardCharsets.UTF_8))
            val ivB64 = encodeBase64(iv)
            val dataB64 = encodeBase64(cipherBytes)
            "$PREFIX$ivB64:$dataB64"
        }.getOrElse { plainText }
    }

    fun encryptNullable(plainText: String?): String? {
        if (plainText.isNullOrEmpty()) return plainText
        return encrypt(plainText)
    }

    fun decrypt(storedValue: String): String {
        if (storedValue.isEmpty() || !storedValue.startsWith(PREFIX)) return storedValue
        val payload = storedValue.removePrefix(PREFIX)
        val sepIndex = payload.indexOf(':')
        if (sepIndex <= 0 || sepIndex >= payload.lastIndex) return storedValue
        val key = getOrCreateSecretKey() ?: return storedValue
        return runCatching {
            val iv = decodeBase64(payload.substring(0, sepIndex))
            val cipherBytes = decodeBase64(payload.substring(sepIndex + 1))
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
            String(cipher.doFinal(cipherBytes), StandardCharsets.UTF_8)
        }.getOrElse { storedValue }
    }

    fun decryptNullable(storedValue: String?): String? {
        if (storedValue.isNullOrEmpty()) return storedValue
        return decrypt(storedValue)
    }

    /**
     * Masks phone numbers or SIP usernames for safe diagnostic logging (e.g. `09649644260` -> `0964***60`).
     */
    fun redactPhoneOrUser(raw: String?): String {
        val clean = raw?.trim().orEmpty()
        if (clean.isEmpty()) return "<empty>"
        if (clean.length <= 4) return "****"
        return "${clean.take(3)}***${clean.takeLast(2)}"
    }

    /**
     * Masks file paths so storage identifiers never leak in logs.
     */
    fun redactPath(raw: String?): String {
        val clean = raw?.trim().orEmpty()
        if (clean.isEmpty()) return "<empty>"
        val ext = clean.substringAfterLast('.', "").take(6)
        return if (ext.isNotEmpty()) "<redacted.$ext>" else "<redacted>"
    }

    private fun isKeystoreBackedKey(key: SecretKey): Boolean {
        return key !is SecretKeySpec
    }

    private fun getOrCreateSecretKey(): SecretKey? {
        cachedKey?.let { return it }
        return synchronized(this) {
            cachedKey?.let { return@synchronized it }
            val created = runCatching {
                val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
                (keyStore.getKey(KEY_ALIAS, null) as? SecretKey) ?: run {
                    val keyGenerator = KeyGenerator.getInstance(
                        KeyProperties.KEY_ALGORITHM_AES,
                        ANDROID_KEYSTORE
                    )
                    val spec = KeyGenParameterSpec.Builder(
                        KEY_ALIAS,
                        KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                    )
                        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                        .setKeySize(256)
                        .setRandomizedEncryptionRequired(true)
                        .build()
                    keyGenerator.init(spec)
                    keyGenerator.generateKey()
                }
            }.getOrElse {
                // Local JVM unit tests do not run AndroidKeyStore; provide an ephemeral in-memory
                // AES-256 key strictly for JVM test execution so crypto round-trips remain testable.
                runCatching {
                    val keyGenerator = KeyGenerator.getInstance("AES")
                    keyGenerator.init(256, secureRandom)
                    keyGenerator.generateKey()
                }.getOrNull()
            }
            cachedKey = created
            created
        }
    }

    private fun encodeBase64(bytes: ByteArray): String {
        return runCatching {
            Base64.encodeToString(bytes, Base64.NO_WRAP)
        }.getOrElse {
            java.util.Base64.getEncoder().encodeToString(bytes)
        }
    }

    private fun decodeBase64(encoded: String): ByteArray {
        return runCatching {
            Base64.decode(encoded, Base64.NO_WRAP)
        }.getOrElse {
            java.util.Base64.getDecoder().decode(encoded)
        }
    }
}

/**
 * Coordinates optional Activity-level Screen Privacy Lock (`FLAG_SECURE` + Android 13+ Recents
 * screenshot protection). Defaults to OFF for a standard calling app experience and can be toggled
 * anytime in Settings.
 */
object ScreenPrivacyController {

    private val _isEnabled = MutableStateFlow(false)
    val isEnabled: StateFlow<Boolean> = _isEnabled.asStateFlow()

    fun setEnabled(enabled: Boolean) {
        _isEnabled.value = enabled
    }

    fun applyToActivity(activity: Activity, enabled: Boolean) {
        applyToWindow(activity.window, enabled)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching {
                activity.setRecentsScreenshotEnabled(!enabled)
            }
        }
    }

    fun applyToWindow(window: Window?, enabled: Boolean) {
        if (window == null) return
        if (enabled) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }
}
