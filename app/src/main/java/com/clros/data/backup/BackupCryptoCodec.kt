package com.clros.data.backup

import org.json.JSONArray
import org.json.JSONObject
import java.nio.charset.StandardCharsets
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Pure JVM + Android portable backup encryption codec using PBKDF2-HMAC-SHA256 + AES-256-GCM.
 *
 * Binds unencrypted header metadata (`magic`, `formatVersion`, `createdAtMillis`) as GCM AAD so
 * header tampering or wrong passwords always fail integrity verification before data touches disk.
 */
object BackupCryptoCodec {

    const val FORMAT_MAGIC = "CLROS_BACKUP_V1"
    const val CURRENT_FORMAT_VERSION = 1
    const val KDF_ALGORITHM = "PBKDF2WithHmacSHA256"
    const val DEFAULT_ITERATIONS = 120_000
    const val MIN_PASSWORD_LENGTH = 4
    const val MAX_BACKUP_FILE_BYTES = 32 * 1024 * 1024 // 32 MB safety limit
    const val MAX_CALL_LOGS_RESTORE = 25_000
    const val MAX_SIP_ACCOUNTS_RESTORE = 5

    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val KEY_BITS = 256
    private const val GCM_TAG_BITS = 128
    private const val TRANSFORMATION = "AES/GCM/NoPadding"

    private val secureRandom = SecureRandom()

    fun validateExportPassword(password: String, confirmPassword: String): String? {
        if (password.isBlank()) return "Please enter a backup password"
        if (password.length < MIN_PASSWORD_LENGTH) {
            return "Backup password must be at least $MIN_PASSWORD_LENGTH characters"
        }
        if (password != confirmPassword) {
            return "Passwords do not match"
        }
        return null
    }

    fun parseEnvelopeMetadata(rawText: String): BackupEnvelopeMetadata? {
        if (rawText.isBlank() || rawText.length > MAX_BACKUP_FILE_BYTES) return null
        return runCatching {
            val obj = JSONObject(rawText)
            if (obj.optString("magic", "") != FORMAT_MAGIC) return null
            val version = obj.optInt("formatVersion", 0)
            if (version <= 0 || version > CURRENT_FORMAT_VERSION) return null
            val createdAt = obj.optLong("createdAtMillis", 0L).coerceAtLeast(0L)
            val appVersion = obj.optString("appVersion", "")
            val catObj = obj.optJSONObject("categories") ?: JSONObject()
            val countsObj = obj.optJSONObject("counts") ?: JSONObject()
            val categories = BackupCategories(
                callLogs = catObj.optBoolean("callLogs", false),
                sipAccounts = catObj.optBoolean("sipAccounts", false),
                appSettings = catObj.optBoolean("appSettings", false)
            )
            BackupEnvelopeMetadata(
                formatVersion = version,
                createdAtMillis = createdAt,
                appVersion = appVersion,
                categories = categories,
                callLogCount = countsObj.optInt("callLogs", 0).coerceAtLeast(0),
                sipAccountCount = countsObj.optInt("sipAccounts", 0).coerceAtLeast(0),
                hasAppSettings = countsObj.optBoolean("appSettings", categories.appSettings)
            )
        }.getOrNull()
    }

    fun sealPayload(
        payload: BackupPayload,
        password: String,
        appVersion: String,
        createdAtMillis: Long = System.currentTimeMillis(),
        iterations: Int = DEFAULT_ITERATIONS
    ): String {
        require(payload.categories.hasAnySelected) { "Select at least one category to back up" }
        require(password.length >= MIN_PASSWORD_LENGTH) {
            "Backup password must be at least $MIN_PASSWORD_LENGTH characters"
        }

        val salt = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { secureRandom.nextBytes(it) }
        val safeIterations = iterations.coerceIn(10_000, 500_000)

        val key = deriveAesKey(password, salt, safeIterations)
        val plainBytes = serializePayload(payload).toByteArray(StandardCharsets.UTF_8)
        val aad = buildAad(CURRENT_FORMAT_VERSION, createdAtMillis)

        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        cipher.updateAAD(aad)
        val cipherBytes = cipher.doFinal(plainBytes)

        val counts = JSONObject()
            .put("callLogs", if (payload.categories.callLogs) payload.callLogs.size else 0)
            .put("sipAccounts", if (payload.categories.sipAccounts) payload.sipAccounts.size else 0)
            .put("appSettings", payload.categories.appSettings && payload.appSettings != null)

        val catJson = JSONObject()
            .put("callLogs", payload.categories.callLogs)
            .put("sipAccounts", payload.categories.sipAccounts)
            .put("appSettings", payload.categories.appSettings)

        return JSONObject()
            .put("magic", FORMAT_MAGIC)
            .put("formatVersion", CURRENT_FORMAT_VERSION)
            .put("createdAtMillis", createdAtMillis)
            .put("appVersion", appVersion)
            .put("categories", catJson)
            .put("counts", counts)
            .put("kdf", KDF_ALGORITHM)
            .put("iterations", safeIterations)
            .put("salt", encodeBase64(salt))
            .put("iv", encodeBase64(iv))
            .put("cipher", encodeBase64(cipherBytes))
            .toString()
    }

    fun openPayload(rawText: String, password: String): BackupOpenResult {
        if (password.isEmpty()) {
            return BackupOpenResult.Failure("Please enter the backup password", wrongPassword = true)
        }
        if (rawText.isBlank()) {
            return BackupOpenResult.Failure("Backup file is empty or unreadable")
        }
        if (rawText.toByteArray(StandardCharsets.UTF_8).size > MAX_BACKUP_FILE_BYTES) {
            return BackupOpenResult.Failure("Backup file exceeds the 32 MB safety limit")
        }

        val root = runCatching { JSONObject(rawText) }.getOrNull()
            ?: return BackupOpenResult.Failure("This file is not a valid CLros Phone backup")

        if (root.optString("magic", "") != FORMAT_MAGIC) {
            return BackupOpenResult.Failure("Unsupported backup format")
        }
        val formatVersion = root.optInt("formatVersion", 0)
        if (formatVersion <= 0 || formatVersion > CURRENT_FORMAT_VERSION) {
            return BackupOpenResult.Failure("This backup requires a newer version of CLros Phone")
        }
        val metadata = parseEnvelopeMetadata(rawText)
            ?: return BackupOpenResult.Failure("Backup header metadata is corrupted")

        val iterations = root.optInt("iterations", DEFAULT_ITERATIONS)
        if (iterations !in 10_000..1_000_000) {
            return BackupOpenResult.Failure("Backup key parameters are invalid")
        }

        val salt = runCatching { decodeBase64(root.getString("salt")) }.getOrNull()
        val iv = runCatching { decodeBase64(root.getString("iv")) }.getOrNull()
        val cipherBytes = runCatching { decodeBase64(root.getString("cipher")) }.getOrNull()
        if (salt == null || iv == null || cipherBytes == null ||
            salt.size < 8 || iv.size != IV_BYTES || cipherBytes.size < 16
        ) {
            return BackupOpenResult.Failure("Backup encryption data is corrupted")
        }

        val plainText = try {
            val key = deriveAesKey(password, salt, iterations)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(buildAad(formatVersion, metadata.createdAtMillis))
            String(cipher.doFinal(cipherBytes), StandardCharsets.UTF_8)
        } catch (_: AEADBadTagException) {
            return BackupOpenResult.Failure(
                "Incorrect backup password or file was modified",
                wrongPassword = true
            )
        } catch (_: GeneralSecurityException) {
            return BackupOpenResult.Failure(
                "Could not decrypt backup with this password",
                wrongPassword = true
            )
        } catch (t: Throwable) {
            return BackupOpenResult.Failure(t.message ?: "Failed to decrypt backup")
        }

        val payload = parsePayload(plainText, metadata.categories)
            ?: return BackupOpenResult.Failure("Decrypted backup contents are corrupted")

        return BackupOpenResult.Success(metadata = metadata, payload = payload)
    }

    private fun deriveAesKey(password: String, salt: ByteArray, iterations: Int): SecretKeySpec {
        val chars = password.toCharArray()
        val spec = PBEKeySpec(chars, salt, iterations, KEY_BITS)
        return try {
            val factory = SecretKeyFactory.getInstance(KDF_ALGORITHM)
            val keyBytes = factory.generateSecret(spec).encoded
            SecretKeySpec(keyBytes, "AES")
        } finally {
            spec.clearPassword()
            chars.fill('\u0000')
        }
    }

    private fun buildAad(formatVersion: Int, createdAtMillis: Long): ByteArray {
        return "$FORMAT_MAGIC:$formatVersion:$createdAtMillis".toByteArray(StandardCharsets.UTF_8)
    }

    internal fun serializePayload(payload: BackupPayload): String {
        val root = JSONObject()
        root.put(
            "categories",
            JSONObject()
                .put("callLogs", payload.categories.callLogs)
                .put("sipAccounts", payload.categories.sipAccounts)
                .put("appSettings", payload.categories.appSettings)
        )

        if (payload.categories.callLogs) {
            val arr = JSONArray()
            payload.callLogs.take(MAX_CALL_LOGS_RESTORE).forEach { log ->
                arr.put(
                    JSONObject()
                        .put("number", log.number)
                        .put("displayName", log.displayName ?: JSONObject.NULL)
                        .put("direction", log.direction)
                        .put("durationSeconds", log.durationSeconds.coerceAtLeast(0))
                        .put("statusLabel", log.statusLabel)
                        .put("timestampMillis", log.timestampMillis.coerceAtLeast(0L))
                        .put("accountSlot", log.accountSlot.coerceIn(1, MAX_SIP_ACCOUNTS_RESTORE))
                        .put("isCdrImported", log.isCdrImported)
                        .put("cdrUuid", log.cdrUuid ?: JSONObject.NULL)
                )
            }
            root.put("callLogs", arr)
        }

        if (payload.categories.sipAccounts) {
            val arr = JSONArray()
            payload.sipAccounts.take(MAX_SIP_ACCOUNTS_RESTORE).forEach { acc ->
                arr.put(
                    JSONObject()
                        .put("id", acc.id)
                        .put("displayName", acc.displayName)
                        .put("username", acc.username)
                        .put("authUsername", acc.authUsername)
                        .put("password", acc.password)
                        .put("serverDomain", acc.serverDomain)
                        .put("serverPort", acc.serverPort.coerceIn(1, 65535))
                        .put("outboundProxy", acc.outboundProxy)
                        .put("transport", acc.transport)
                        .put("receiveIncomingCalls", acc.receiveIncomingCalls)
                        .put("keepAliveInBackground", acc.keepAliveInBackground)
                        .put("isPaused", acc.isPaused)
                        .put("billingPasswordOverride", acc.billingPasswordOverride ?: JSONObject.NULL)
                        .put("balanceConsent", acc.balanceConsent)
                        .put("mizuApiUrl", acc.mizuApiUrl)
                )
            }
            root.put("sipAccounts", arr)
        }

        if (payload.categories.appSettings && payload.appSettings != null) {
            root.put("appSettings", serializeSettings(payload.appSettings))
        }

        return root.toString()
    }

    internal fun parsePayload(rawJson: String, fallbackCategories: BackupCategories): BackupPayload? {
        return runCatching {
            val root = JSONObject(rawJson)
            val catObj = root.optJSONObject("categories")
            val categories = if (catObj != null) {
                BackupCategories(
                    callLogs = catObj.optBoolean("callLogs", fallbackCategories.callLogs),
                    sipAccounts = catObj.optBoolean("sipAccounts", fallbackCategories.sipAccounts),
                    appSettings = catObj.optBoolean("appSettings", fallbackCategories.appSettings)
                )
            } else {
                fallbackCategories
            }

            val callLogs = if (categories.callLogs && root.has("callLogs")) {
                val arr = root.optJSONArray("callLogs") ?: JSONArray()
                buildList {
                    val count = minOf(arr.length(), MAX_CALL_LOGS_RESTORE)
                    for (i in 0 until count) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val number = obj.optString("number", "").trim()
                        if (number.isEmpty()) continue
                        val rawDisplayName = if (obj.isNull("displayName")) null else obj.optString("displayName", "").takeIf { it.isNotBlank() }
                        val rawCdrUuid = if (obj.isNull("cdrUuid")) null else obj.optString("cdrUuid", "").takeIf { it.isNotBlank() }
                        add(
                            BackupCallLogItem(
                                number = number,
                                displayName = rawDisplayName,
                                direction = obj.optString("direction", "OUTGOING"),
                                durationSeconds = obj.optInt("durationSeconds", 0).coerceAtLeast(0),
                                statusLabel = obj.optString("statusLabel", "Outgoing"),
                                timestampMillis = obj.optLong("timestampMillis", 0L).coerceAtLeast(0L),
                                accountSlot = obj.optInt("accountSlot", 1).coerceIn(1, MAX_SIP_ACCOUNTS_RESTORE),
                                isCdrImported = obj.optBoolean("isCdrImported", false),
                                cdrUuid = rawCdrUuid
                            )
                        )
                    }
                }
            } else {
                emptyList()
            }

            val sipAccounts = if (categories.sipAccounts && root.has("sipAccounts")) {
                val arr = root.optJSONArray("sipAccounts") ?: JSONArray()
                buildList {
                    val count = minOf(arr.length(), MAX_SIP_ACCOUNTS_RESTORE)
                    for (i in 0 until count) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val username = obj.optString("username", "").trim()
                        val password = obj.optString("password", "")
                        if (username.isEmpty() || password.isEmpty()) continue
                        val billingPass = if (obj.isNull("billingPasswordOverride")) {
                            null
                        } else {
                            obj.optString("billingPasswordOverride", "").takeIf { it.isNotEmpty() }
                        }
                        add(
                            BackupSipAccountItem(
                                id = obj.optString("id", "").trim(),
                                displayName = obj.optString("displayName", "").trim(),
                                username = username,
                                authUsername = obj.optString("authUsername", "").trim(),
                                password = password,
                                serverDomain = obj.optString("serverDomain", "").trim(),
                                serverPort = obj.optInt("serverPort", 5060).coerceIn(1, 65535),
                                outboundProxy = obj.optString("outboundProxy", "").trim(),
                                transport = obj.optString("transport", "UDP"),
                                receiveIncomingCalls = obj.optBoolean("receiveIncomingCalls", true),
                                keepAliveInBackground = obj.optBoolean("keepAliveInBackground", true),
                                isPaused = obj.optBoolean("isPaused", false),
                                billingPasswordOverride = billingPass,
                                balanceConsent = obj.optString("balanceConsent", "UNASKED"),
                                mizuApiUrl = obj.optString("mizuApiUrl", "").trim()
                            )
                        )
                    }
                }
            } else {
                emptyList()
            }

            val appSettings = if (categories.appSettings && root.has("appSettings")) {
                root.optJSONObject("appSettings")?.let(::parseSettings)
            } else {
                null
            }

            BackupPayload(
                categories = categories,
                callLogs = callLogs,
                sipAccounts = sipAccounts,
                appSettings = appSettings
            )
        }.getOrNull()
    }

    private fun serializeSettings(s: BackupAppSettings): JSONObject {
        val obj = JSONObject()
        s.callingMode?.let { obj.put("callingMode", it) }
        s.sipFeatureEnabled?.let { obj.put("sipFeatureEnabled", it) }
        s.universalSipBalanceEnabled?.let { obj.put("universalSipBalanceEnabled", it) }
        s.sipNotificationDisplayMode?.let { obj.put("sipNotificationDisplayMode", it) }
        s.hideSipUsernameInNotification?.let { obj.put("hideSipUsernameInNotification", it) }
        s.showSimBalanceOnNotification?.let { obj.put("showSimBalanceOnNotification", it) }
        s.includeSimPacksOnNotification?.let { obj.put("includeSimPacksOnNotification", it) }
        s.autoRecordCalls?.let { obj.put("autoRecordCalls", it) }
        s.noiseCancellationEnabled?.let { obj.put("noiseCancellationEnabled", it) }
        s.dialpadHeightScale?.let { obj.put("dialpadHeightScale", it.toDouble()) }
        s.dualSimCallButtonStyle?.let { obj.put("dualSimCallButtonStyle", it) }
        s.navigationBarStyle?.let { obj.put("navigationBarStyle", it) }
        s.recentCallsInfoStyle?.let { obj.put("recentCallsInfoStyle", it) }
        s.incomingCallVibrationEnabled?.let { obj.put("incomingCallVibrationEnabled", it) }
        s.incomingCallVibrationStyle?.let { obj.put("incomingCallVibrationStyle", it) }
        s.callEventVibrationEnabled?.let { obj.put("callEventVibrationEnabled", it) }
        s.callEventVibrationStyle?.let { obj.put("callEventVibrationStyle", it) }
        s.themeMode?.let { obj.put("themeMode", it) }
        s.colorSource?.let { obj.put("colorSource", it) }
        s.customColorShade?.let { obj.put("customColorShade", it) }
        s.floatingOverlayEnabled?.let { obj.put("floatingOverlayEnabled", it) }
        s.floatingOverlayStyle?.let { obj.put("floatingOverlayStyle", it) }
        s.floatingOverlayThemeMode?.let { obj.put("floatingOverlayThemeMode", it) }
        s.screenPrivacyLockEnabled?.let { obj.put("screenPrivacyLockEnabled", it) }
        s.diagnosticLoggingEnabled?.let { obj.put("diagnosticLoggingEnabled", it) }
        s.simBalanceConsent?.let { obj.put("simBalanceConsent", it) }
        s.callerIdAutoLookup?.let { obj.put("callerIdAutoLookup", it) }
        s.callerIdSpamMode?.let { obj.put("callerIdSpamMode", it) }
        s.callerIdCountryIso?.let { obj.put("callerIdCountryIso", it) }

        s.audioCodecs?.let { list ->
            val arr = JSONArray()
            list.forEach { codec ->
                arr.put(
                    JSONObject()
                        .put("m", codec.mimeType)
                        .put("r", codec.clockRate)
                        .put("c", codec.channels)
                        .put("e", codec.enabled)
                )
            }
            obj.put("audioCodecs", arr)
        }

        s.simOperatorSelections?.let { map ->
            val mObj = JSONObject()
            map.forEach { (k, v) -> if (k.isNotBlank()) mObj.put(k, v) }
            obj.put("simOperatorSelections", mObj)
        }

        s.simBalanceModes?.let { map ->
            val mObj = JSONObject()
            map.forEach { (k, v) -> if (k.isNotBlank()) mObj.put(k, v) }
            obj.put("simBalanceModes", mObj)
        }

        s.blockedNumbers?.let { list ->
            val arr = JSONArray()
            list.forEach { arr.put(it) }
            obj.put("blockedNumbers", arr)
        }

        s.spamNumbers?.let { list ->
            val arr = JSONArray()
            list.forEach { arr.put(it) }
            obj.put("spamNumbers", arr)
        }

        return obj
    }

    private fun parseSettings(obj: JSONObject): BackupAppSettings {
        fun optStringOrNull(key: String): String? =
            if (obj.has(key) && !obj.isNull(key)) obj.optString(key, "").takeIf { it.isNotBlank() } else null

        fun optBoolOrNull(key: String): Boolean? =
            if (obj.has(key) && !obj.isNull(key)) obj.optBoolean(key) else null

        fun optStringMap(key: String): Map<String, String>? {
            val mObj = obj.optJSONObject(key) ?: return null
            return buildMap {
                val keys = mObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next().trim()
                    val v = mObj.optString(k, "").trim()
                    if (k.isNotEmpty() && v.isNotEmpty()) put(k, v)
                }
            }
        }

        fun optStringList(key: String): List<String>? {
            val arr = obj.optJSONArray(key) ?: return null
            return buildList {
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i, "").trim()
                    if (v.isNotEmpty()) add(v)
                }
            }
        }

        val audioCodecs = obj.optJSONArray("audioCodecs")?.let { arr ->
            buildList {
                for (i in 0 until arr.length()) {
                    val c = arr.optJSONObject(i) ?: continue
                    val mime = c.optString("m", "").trim()
                    if (mime.isEmpty()) continue
                    add(
                        BackupAudioCodecPref(
                            mimeType = mime,
                            clockRate = c.optInt("r", 8000).coerceAtLeast(8000),
                            channels = c.optInt("c", 1).coerceIn(1, 2),
                            enabled = c.optBoolean("e", true)
                        )
                    )
                }
            }
        }

        val dialpadScale = if (obj.has("dialpadHeightScale") && !obj.isNull("dialpadHeightScale")) {
            obj.optDouble("dialpadHeightScale", 1.0).toFloat()
                .takeIf { it.isFinite() }
                ?.coerceIn(0.80f, 1.60f)
        } else {
            null
        }

        return BackupAppSettings(
            callingMode = optStringOrNull("callingMode"),
            sipFeatureEnabled = optBoolOrNull("sipFeatureEnabled"),
            universalSipBalanceEnabled = optBoolOrNull("universalSipBalanceEnabled"),
            sipNotificationDisplayMode = optStringOrNull("sipNotificationDisplayMode"),
            hideSipUsernameInNotification = optBoolOrNull("hideSipUsernameInNotification"),
            showSimBalanceOnNotification = optBoolOrNull("showSimBalanceOnNotification"),
            includeSimPacksOnNotification = optBoolOrNull("includeSimPacksOnNotification"),
            autoRecordCalls = optBoolOrNull("autoRecordCalls"),
            noiseCancellationEnabled = optBoolOrNull("noiseCancellationEnabled"),
            audioCodecs = audioCodecs,
            dialpadHeightScale = dialpadScale,
            dualSimCallButtonStyle = optStringOrNull("dualSimCallButtonStyle"),
            navigationBarStyle = optStringOrNull("navigationBarStyle"),
            recentCallsInfoStyle = optStringOrNull("recentCallsInfoStyle"),
            incomingCallVibrationEnabled = optBoolOrNull("incomingCallVibrationEnabled"),
            incomingCallVibrationStyle = optStringOrNull("incomingCallVibrationStyle"),
            callEventVibrationEnabled = optBoolOrNull("callEventVibrationEnabled"),
            callEventVibrationStyle = optStringOrNull("callEventVibrationStyle"),
            themeMode = optStringOrNull("themeMode"),
            colorSource = optStringOrNull("colorSource"),
            customColorShade = optStringOrNull("customColorShade"),
            floatingOverlayEnabled = optBoolOrNull("floatingOverlayEnabled"),
            floatingOverlayStyle = optStringOrNull("floatingOverlayStyle"),
            floatingOverlayThemeMode = optStringOrNull("floatingOverlayThemeMode"),
            screenPrivacyLockEnabled = optBoolOrNull("screenPrivacyLockEnabled"),
            diagnosticLoggingEnabled = optBoolOrNull("diagnosticLoggingEnabled"),
            simBalanceConsent = optStringOrNull("simBalanceConsent"),
            simOperatorSelections = optStringMap("simOperatorSelections"),
            simBalanceModes = optStringMap("simBalanceModes"),
            blockedNumbers = optStringList("blockedNumbers"),
            spamNumbers = optStringList("spamNumbers"),
            callerIdAutoLookup = optBoolOrNull("callerIdAutoLookup"),
            callerIdSpamMode = optStringOrNull("callerIdSpamMode"),
            callerIdCountryIso = optStringOrNull("callerIdCountryIso")
        )
    }

    private fun encodeBase64(bytes: ByteArray): String =
        Base64.getEncoder().encodeToString(bytes)

    private fun decodeBase64(raw: String): ByteArray =
        Base64.getDecoder().decode(raw.trim())
}
