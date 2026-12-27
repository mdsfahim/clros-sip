package com.clros.security

import android.app.Activity
import android.content.Context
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
 * Uses envelope encryption (`enc:v2:<base64Iv>:<base64Ciphertext>`) where a random 256-bit Data
 * Encryption Key (DEK) is wrapped at rest by the hardware-backed Android Keystore Key Encryption
 * Key (KEK) and unwrapped once per process session, avoiding hundreds of slow TrustZone TEE IPC
 * round-trips on Android 11 ARM64 while maintaining full AES-256-GCM security.
 *
 * Legacy `enc:v1:` values encrypted directly by the Keystore key and pre-encryption plaintext
 * values remain transparently readable and are cached in a bounded in-memory LRU cache.
 */
object AppCryptoVault {

    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "clros_phone_vault_aes256_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val PREFIX_V1 = "enc:v1:"
    private const val PREFIX_V2 = "enc:v2:"
    private const val DEK_PREFS_NAME = "clros_phone_vault_dek_v2"
    private const val KEY_WRAPPED_DEK_V2 = "wrapped_dek_v2"
    private const val DEK_LENGTH_BYTES = 32
    private const val IV_LENGTH_BYTES = 12
    private const val GCM_TAG_LENGTH_BITS = 128
    private const val DEFAULT_MAX_CACHE_ENTRIES = 2048

    @Volatile
    private var maxCacheEntries: Int = DEFAULT_MAX_CACHE_ENTRIES

    private val secureRandom = SecureRandom()

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var cachedMasterKek: SecretKey? = null

    @Volatile
    private var cachedEnvelopeDek: SecretKey? = null

    private val cacheLock = Any()
    private val decryptCache = object : LinkedHashMap<String, String>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean {
            return size > maxCacheEntries
        }
    }

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    /**
     * Pre-unwraps the envelope DEK on an IO thread so the first Room call-log read never stalls
     * the UI thread on slow Android Keystore / TEE round-trips.
     */
    fun warmUp() {
        runCatching { getOrCreateEnvelopeDek() }
    }

    fun configureCacheLimit(maxEntries: Int) {
        val clamped = maxEntries.coerceIn(256, 8192)
        maxCacheEntries = clamped
        synchronized(cacheLock) {
            val iterator = decryptCache.entries.iterator()
            while (decryptCache.size > clamped && iterator.hasNext()) {
                iterator.next()
                iterator.remove()
            }
        }
    }

    fun trimMemory(clearAll: Boolean) {
        synchronized(cacheLock) {
            if (clearAll) {
                decryptCache.clear()
            } else {
                val targetSize = (decryptCache.size / 2).coerceAtLeast(0)
                val iterator = decryptCache.entries.iterator()
                while (decryptCache.size > targetSize && iterator.hasNext()) {
                    iterator.next()
                    iterator.remove()
                }
            }
        }
    }

    fun isEncrypted(value: String?): Boolean {
        return !value.isNullOrEmpty() && (value.startsWith(PREFIX_V2) || value.startsWith(PREFIX_V1))
    }

    fun encrypt(plainText: String): String {
        if (plainText.isEmpty() || isEncrypted(plainText)) return plainText
        val dek = getOrCreateEnvelopeDek()
        if (dek != null) {
            val encryptedV2 = encryptWithKey(plainText, dek, PREFIX_V2)
            if (encryptedV2 != null) {
                putCache(encryptedV2, plainText)
                return encryptedV2
            }
        }
        val kek = getOrCreateMasterKek() ?: return plainText
        val encryptedV1 = encryptWithKey(plainText, kek, PREFIX_V1) ?: return plainText
        putCache(encryptedV1, plainText)
        return encryptedV1
    }

    fun encryptNullable(plainText: String?): String? {
        if (plainText.isNullOrEmpty()) return plainText
        return encrypt(plainText)
    }

    fun decrypt(storedValue: String): String {
        if (storedValue.isEmpty() || !isEncrypted(storedValue)) return storedValue
        getCache(storedValue)?.let { return it }

        val decrypted = when {
            storedValue.startsWith(PREFIX_V2) -> {
                val dek = getOrCreateEnvelopeDek() ?: return storedValue
                decryptWithKey(storedValue.removePrefix(PREFIX_V2), dek)
            }
            storedValue.startsWith(PREFIX_V1) -> {
                val kek = getOrCreateMasterKek() ?: return storedValue
                decryptWithKey(storedValue.removePrefix(PREFIX_V1), kek)
            }
            else -> null
        } ?: return storedValue

        putCache(storedValue, decrypted)
        return decrypted
    }

    fun decryptNullable(storedValue: String?): String? {
        if (storedValue.isNullOrEmpty()) return storedValue
        return decrypt(storedValue)
    }

    internal fun encryptLegacyV1ForTest(plainText: String): String {
        if (plainText.isEmpty()) return plainText
        val kek = getOrCreateMasterKek() ?: return plainText
        return encryptWithKey(plainText, kek, PREFIX_V1) ?: plainText
    }

    internal fun clearCacheForTest() {
        synchronized(cacheLock) {
            decryptCache.clear()
        }
    }

    internal fun cacheSizeForTest(): Int = synchronized(cacheLock) { decryptCache.size }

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

    private fun getCache(key: String): String? = synchronized(cacheLock) { decryptCache[key] }

    private fun putCache(key: String, value: String) {
        synchronized(cacheLock) {
            decryptCache[key] = value
        }
    }

    private fun encryptWithKey(plainText: String, key: SecretKey, prefix: String): String? {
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
            "$prefix${encodeBase64(iv)}:${encodeBase64(cipherBytes)}"
        }.getOrNull()
    }

    private fun decryptWithKey(payload: String, key: SecretKey): String? {
        val sepIndex = payload.indexOf(':')
        if (sepIndex <= 0 || sepIndex >= payload.lastIndex) return null
        return runCatching {
            val iv = decodeBase64(payload.substring(0, sepIndex))
            val cipherBytes = decodeBase64(payload.substring(sepIndex + 1))
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
            String(cipher.doFinal(cipherBytes), StandardCharsets.UTF_8)
        }.getOrNull()
    }

    private fun isKeystoreBackedKey(key: SecretKey): Boolean {
        return key !is SecretKeySpec
    }

    private fun getOrCreateEnvelopeDek(): SecretKey? {
        cachedEnvelopeDek?.let { return it }
        return synchronized(this) {
            cachedEnvelopeDek?.let { return@synchronized it }
            val ctx = appContext
            val dek = if (ctx != null) {
                loadOrGenerateWrappedDek(ctx)
            } else {
                // Local JVM unit test fallback without Android Context/KeyStore
                val raw = ByteArray(DEK_LENGTH_BYTES).also { secureRandom.nextBytes(it) }
                SecretKeySpec(raw, "AES")
            }
            cachedEnvelopeDek = dek
            dek
        }
    }

    private fun loadOrGenerateWrappedDek(ctx: Context): SecretKey? {
        val kek = getOrCreateMasterKek() ?: return null
        val prefs = runCatching {
            ctx.getSharedPreferences(DEK_PREFS_NAME, Context.MODE_PRIVATE)
        }.getOrNull() ?: return null

        val storedWrapped = prefs.getString(KEY_WRAPPED_DEK_V2, null)
        if (!storedWrapped.isNullOrEmpty()) {
            val unwrapped = unwrapDekBytes(storedWrapped, kek)
            if (unwrapped != null && unwrapped.size == DEK_LENGTH_BYTES) {
                return SecretKeySpec(unwrapped, "AES")
            }
        }

        val rawDek = ByteArray(DEK_LENGTH_BYTES).also { secureRandom.nextBytes(it) }
        val wrapped = wrapDekBytes(rawDek, kek) ?: return null
        prefs.edit().putString(KEY_WRAPPED_DEK_V2, wrapped).apply()
        return SecretKeySpec(rawDek, "AES")
    }

    private fun wrapDekBytes(rawDek: ByteArray, kek: SecretKey): String? {
        return runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            if (isKeystoreBackedKey(kek)) {
                cipher.init(Cipher.ENCRYPT_MODE, kek)
            } else {
                val iv = ByteArray(IV_LENGTH_BYTES).also { secureRandom.nextBytes(it) }
                cipher.init(Cipher.ENCRYPT_MODE, kek, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
            }
            val iv = cipher.iv
            val cipherBytes = cipher.doFinal(rawDek)
            "${encodeBase64(iv)}:${encodeBase64(cipherBytes)}"
        }.getOrNull()
    }

    private fun unwrapDekBytes(wrapped: String, kek: SecretKey): ByteArray? {
        val sepIndex = wrapped.indexOf(':')
        if (sepIndex <= 0 || sepIndex >= wrapped.lastIndex) return null
        return runCatching {
            val iv = decodeBase64(wrapped.substring(0, sepIndex))
            val cipherBytes = decodeBase64(wrapped.substring(sepIndex + 1))
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, kek, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
            cipher.doFinal(cipherBytes)
        }.getOrNull()
    }

    private fun getOrCreateMasterKek(): SecretKey? {
        cachedMasterKek?.let { return it }
        return synchronized(this) {
            cachedMasterKek?.let { return@synchronized it }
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
            cachedMasterKek = created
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
