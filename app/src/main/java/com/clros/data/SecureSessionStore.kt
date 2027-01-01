package com.clros.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.clros.BuildConfig
import com.clros.data.local.CallDirection
import com.clros.simbalance.BdSimOperator
import com.clros.simbalance.CachedSimBalanceSnapshot
import com.clros.simbalance.SimBalanceConsent
import com.clros.simbalance.SimBalanceMode
import com.clros.simbalance.SimBalancePackItem
import com.clros.simbalance.cirkle.CirkleLineAccount
import com.clros.simbalance.cirkle.DEFAULT_CIRKLE_BASE_URL
import com.clros.simbalance.gp.GpLineAccount
import com.clros.simbalance.mybl.MyBlSession
import com.clros.simbalance.robi.DEFAULT_ROBI_BASE_URL
import com.clros.simbalance.robi.RobiLineAccount
import com.clros.simbalance.teletalk.TeletalkLineAccount
import com.clros.sip.AppCallingMode
import com.clros.sip.CachedBillingSnapshot
import com.clros.sip.CdrCallLogDraft
import com.clros.sip.FloatingOverlayStyle
import com.clros.sip.FloatingOverlayThemeMode
import com.clros.sip.MAX_SIP_ACCOUNTS
import com.clros.sip.OfflineMissedCheckSafetyState
import com.clros.telecom.CallEventVibrationStyle
import com.clros.telecom.IncomingVibrationStyle
import com.clros.sip.OverlayPermissionChecker
import com.clros.sip.SIP_DEFAULT_DOMAIN
import com.clros.sip.SipAccountConfig
import com.clros.sip.SipAudioCodecItem
import com.clros.sip.SipBalanceConsent
import com.clros.sip.SipBillingClient
import com.clros.sip.SipNetworkQualityMode
import com.clros.sip.SipServerSuggestion
import com.clros.sip.SipTransportProtocol
import com.clros.sip.resolveAccountDisplayName
import com.clros.ui.theme.AppColorSource
import com.clros.ui.theme.AppCustomColorShade
import com.clros.ui.theme.AppThemeMode
import org.json.JSONArray
import org.json.JSONObject

data class SavedMultiSipSession(
    val accounts: List<SipAccountConfig>,
    val rememberMe: Boolean
)

/**
 * Persists ordered CLros Phone SIP accounts (up to 5), calling mode preference, dynamic color
 * setting, suggestion history, auto-record setting, and onboarding hints using AES-256
 * EncryptedSharedPreferences backed by Android Keystore.
 */
class SecureSessionStore(context: Context) {

    private val appContext = context.applicationContext

    private val prefs: SharedPreferences
        get() = getOrCreateSharedPrefs(appContext)

    fun getCallingMode(): AppCallingMode {
        val stored = prefs.getString(KEY_CALLING_MODE, null) ?: return AppCallingMode.UNSET
        return runCatching { AppCallingMode.valueOf(stored) }.getOrDefault(AppCallingMode.UNSET)
    }

    fun setCallingMode(mode: AppCallingMode) {
        prefs.edit().putString(KEY_CALLING_MODE, mode.name).apply()
    }

    fun isSipFeatureEnabled(): Boolean {
        return prefs.getBoolean(KEY_SIP_FEATURE_ENABLED, true)
    }

    fun setSipFeatureEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SIP_FEATURE_ENABLED, enabled).apply()
    }

    fun isDiagnosticLoggingEnabled(): Boolean {
        return prefs.getBoolean(KEY_DIAGNOSTIC_LOGGING_ENABLED, true)
    }

    fun setDiagnosticLoggingEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DIAGNOSTIC_LOGGING_ENABLED, enabled).apply()
    }

    fun hasSeenSipSwipeHint(): Boolean = prefs.getBoolean(KEY_SIP_SWIPE_HINT_SHOWN, false)

    fun markSipSwipeHintShown() {
        prefs.edit().putBoolean(KEY_SIP_SWIPE_HINT_SHOWN, true).apply()
    }

    fun getLastDetectedClipboardNumber(): String? =
        prefs.getString(KEY_LAST_DETECTED_CLIPBOARD_NUMBER, null)?.takeIf { it.isNotBlank() }

    fun setLastDetectedClipboardNumber(number: String) {
        val trimmed = number.trim()
        if (trimmed.isEmpty()) return
        prefs.edit().putString(KEY_LAST_DETECTED_CLIPBOARD_NUMBER, trimmed).apply()
    }

    fun saveAccounts(accounts: List<SipAccountConfig>, rememberMe: Boolean) {
        val previousById = getSavedSession()?.accounts.orEmpty().associateBy { it.id }
        val trimmed = accounts.take(MAX_SIP_ACCOUNTS)
        trimmed.forEach { acc ->
            recordAccountSuggestionHistory(acc)
            val prev = previousById[acc.id]
            if (prev != null && (prev.password != acc.password || prev.username != acc.username)) {
                clearOfflineMissedCheckSafetyPause(acc.id)
            }
        }
        prefs.edit().apply {
            if (rememberMe && trimmed.isNotEmpty()) {
                val jsonArray = JSONArray()
                trimmed.forEach { acc ->
                    val obj = JSONObject()
                    obj.put("id", acc.id)
                    obj.put("displayName", acc.displayName)
                    obj.put("username", acc.username)
                    obj.put("authUsername", acc.authUsername)
                    obj.put("password", acc.password)
                    obj.put("serverDomain", acc.serverDomain)
                    obj.put("serverPort", acc.effectivePort)
                    obj.put("outboundProxy", acc.outboundProxy)
                    obj.put("transport", acc.transport.name)
                    obj.put("receiveIncomingCalls", acc.receiveIncomingCalls)
                    obj.put("keepAliveInBackground", acc.keepAliveInBackground)
                    jsonArray.put(obj)
                }
                putString(KEY_ACCOUNTS_JSON, jsonArray.toString())
                putBoolean(KEY_REMEMBER_ME, true)
                putBoolean(KEY_IS_LOGGED_IN, true)
            } else {
                remove(KEY_ACCOUNTS_JSON)
                putBoolean(KEY_REMEMBER_ME, false)
                putBoolean(KEY_IS_LOGGED_IN, false)
            }
            remove(LEGACY_KEY_USERNAME)
            remove(LEGACY_KEY_PASSWORD)
            remove(LEGACY_KEY_TRANSPORT)
            apply()
        }
        synchronized(sessionCacheLock) {
            cachedSavedSession = if (rememberMe && trimmed.isNotEmpty()) {
                SavedMultiSipSession(accounts = trimmed.toList(), rememberMe = true)
            } else {
                null
            }
            hasLoadedSavedSession = true
        }
    }

    fun recordAccountSuggestionHistory(account: SipAccountConfig) {
        val cleanName = account.displayName.trim()
        if (cleanName.isNotEmpty()) {
            val existingNames = getDisplayNameHistory().toMutableList()
            existingNames.removeAll { it.equals(cleanName, ignoreCase = true) }
            existingNames.add(0, cleanName)
            val arr = JSONArray()
            existingNames.take(12).forEach { arr.put(it) }
            prefs.edit().putString(KEY_DISPLAY_NAME_HISTORY, arr.toString()).apply()
        }

        val cleanServer = account.serverDomain.trim()
        if (cleanServer.isNotEmpty()) {
            val entry = SipServerSuggestion(
                serverDomain = cleanServer,
                serverPort = account.effectivePort,
                outboundProxy = account.outboundProxy.trim(),
                transport = account.transport
            )
            val existingServers = getServerSuggestionHistory().toMutableList()
            existingServers.removeAll {
                it.serverDomain.equals(entry.serverDomain, ignoreCase = true) &&
                    it.serverPort == entry.serverPort &&
                    it.transport == entry.transport &&
                    it.outboundProxy.equals(entry.outboundProxy, ignoreCase = true)
            }
            existingServers.add(0, entry)
            val arr = JSONArray()
            existingServers.take(12).forEach { item ->
                arr.put(
                    JSONObject()
                        .put("s", item.serverDomain)
                        .put("p", item.serverPort)
                        .put("o", item.outboundProxy)
                        .put("t", item.transport.name)
                )
            }
            prefs.edit().putString(KEY_SERVER_HISTORY, arr.toString()).apply()
        }
    }

    fun getDisplayNameHistory(): List<String> {
        val raw = prefs.getString(KEY_DISPLAY_NAME_HISTORY, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i, "").trim()
                    if (v.isNotEmpty()) add(v)
                }
            }
        }.getOrDefault(emptyList())
    }

    fun getServerSuggestionHistory(): List<SipServerSuggestion> {
        val raw = prefs.getString(KEY_SERVER_HISTORY, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val srv = obj.optString("s", "").trim()
                    if (srv.isEmpty()) continue
                    val transport = SipTransportProtocol.fromNameOrDefault(obj.optString("t", ""))
                    val port = obj.optInt("p", transport.defaultPort).takeIf { it in 1..65535 }
                        ?: transport.defaultPort
                    val proxy = obj.optString("o", "").trim()
                    add(
                        SipServerSuggestion(
                            serverDomain = srv,
                            serverPort = port,
                            outboundProxy = proxy,
                            transport = transport
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun getSavedSession(): SavedMultiSipSession? {
        if (hasLoadedSavedSession) return cachedSavedSession
        return synchronized(sessionCacheLock) {
            if (hasLoadedSavedSession) return@synchronized cachedSavedSession
            val loaded = readSavedSessionFromPrefs()
            cachedSavedSession = loaded
            hasLoadedSavedSession = true
            loaded
        }
    }

    private fun readSavedSessionFromPrefs(): SavedMultiSipSession? {
        val loggedIn = prefs.getBoolean(KEY_IS_LOGGED_IN, false)
        val rememberMe = prefs.getBoolean(KEY_REMEMBER_ME, false)
        if (!loggedIn || !rememberMe) return null

        val rawJson = prefs.getString(KEY_ACCOUNTS_JSON, null)
        if (!rawJson.isNullOrBlank()) {
            val parsed = parseAccountsJson(rawJson)
            if (parsed.isNotEmpty()) {
                return SavedMultiSipSession(accounts = parsed, rememberMe = true)
            }
        }

        val legacyUser = prefs.getString(LEGACY_KEY_USERNAME, null)?.trim().orEmpty()
        val legacyPass = prefs.getString(LEGACY_KEY_PASSWORD, null).orEmpty()
        if (legacyUser.isNotEmpty() && legacyPass.isNotEmpty()) {
            val migrated = listOf(
                SipAccountConfig(
                    id = "acc_migrated_$legacyUser",
                    displayName = resolveAccountDisplayName(null, legacyUser),
                    username = legacyUser,
                    password = legacyPass,
                    serverDomain = SIP_DEFAULT_DOMAIN
                )
            )
            saveAccounts(migrated, rememberMe = true)
            return SavedMultiSipSession(accounts = migrated, rememberMe = true)
        }
        return null
    }

    fun clearSession() {
        prefs.edit()
            .remove(KEY_ACCOUNTS_JSON)
            .remove(KEY_PAUSED_SIP_ACCOUNT_IDS)
            .remove(LEGACY_KEY_USERNAME)
            .remove(LEGACY_KEY_PASSWORD)
            .remove(LEGACY_KEY_TRANSPORT)
            .putBoolean(KEY_IS_LOGGED_IN, false)
            .apply()
        synchronized(sessionCacheLock) {
            cachedSavedSession = null
            hasLoadedSavedSession = true
        }
    }

    fun getPausedSipAccountIds(): Set<String> {
        val raw = prefs.getString(KEY_PAUSED_SIP_ACCOUNT_IDS, null) ?: return emptySet()
        return runCatching {
            val arr = JSONArray(raw)
            buildSet {
                for (i in 0 until arr.length()) {
                    val id = arr.optString(i, "").trim()
                    if (id.isNotEmpty()) add(id)
                }
            }
        }.getOrDefault(emptySet())
    }

    fun setPausedSipAccountIds(ids: Set<String>) {
        val arr = JSONArray()
        ids.forEach { if (it.isNotBlank()) arr.put(it) }
        prefs.edit().putString(KEY_PAUSED_SIP_ACCOUNT_IDS, arr.toString()).apply()
    }

    fun getBlockedNumbers(): Set<String> {
        val raw = prefs.getString(KEY_BLOCKED_NUMBERS, null) ?: return emptySet()
        return runCatching {
            val arr = JSONArray(raw)
            buildSet {
                for (i in 0 until arr.length()) {
                    val key = arr.optString(i, "").trim()
                    if (key.isNotEmpty()) add(key)
                }
            }
        }.getOrDefault(emptySet())
    }

    fun addBlockedNumber(rawNumber: String) {
        val key = BangladeshNumberUtils.canonicalKey(rawNumber).ifBlank { rawNumber.trim() }
        if (key.isBlank()) return
        val updated = getBlockedNumbers().toMutableSet()
        updated.add(key)
        val arr = JSONArray()
        updated.forEach { arr.put(it) }
        prefs.edit().putString(KEY_BLOCKED_NUMBERS, arr.toString()).apply()
    }

    fun isNumberBlocked(rawNumber: String): Boolean {
        val key = BangladeshNumberUtils.canonicalKey(rawNumber).ifBlank { rawNumber.trim() }
        if (key.isBlank()) return false
        return getBlockedNumbers().contains(key)
    }

    fun getSpamNumbers(): Set<String> {
        val raw = prefs.getString(KEY_SPAM_NUMBERS, null) ?: return emptySet()
        return runCatching {
            val arr = JSONArray(raw)
            buildSet {
                for (i in 0 until arr.length()) {
                    val key = arr.optString(i, "").trim()
                    if (key.isNotEmpty()) add(key)
                }
            }
        }.getOrDefault(emptySet())
    }

    fun setNumberSpam(rawNumber: String, isSpam: Boolean): Set<String> {
        val key = BangladeshNumberUtils.canonicalKey(rawNumber).ifBlank { rawNumber.trim() }
        val updated = getSpamNumbers().toMutableSet()
        if (key.isNotBlank()) {
            if (isSpam) updated.add(key) else updated.remove(key)
            val arr = JSONArray()
            updated.forEach { arr.put(it) }
            prefs.edit().putString(KEY_SPAM_NUMBERS, arr.toString()).apply()
        }
        return updated
    }

    fun isNumberMarkedSpam(rawNumber: String): Boolean {
        val key = BangladeshNumberUtils.canonicalKey(rawNumber).ifBlank { rawNumber.trim() }
        if (key.isBlank()) return false
        return getSpamNumbers().contains(key) || getBlockedNumbers().contains(key)
    }

    fun setBlockedNumbers(numbers: Collection<String>) {
        val clean = numbers.mapNotNull { raw ->
            BangladeshNumberUtils.canonicalKey(raw).ifBlank { raw.trim() }.takeIf { it.isNotBlank() }
        }.distinct()
        val arr = JSONArray()
        clean.forEach { arr.put(it) }
        prefs.edit().putString(KEY_BLOCKED_NUMBERS, arr.toString()).apply()
    }

    fun setSpamNumbers(numbers: Collection<String>) {
        val clean = numbers.mapNotNull { raw ->
            BangladeshNumberUtils.canonicalKey(raw).ifBlank { raw.trim() }.takeIf { it.isNotBlank() }
        }.distinct()
        val arr = JSONArray()
        clean.forEach { arr.put(it) }
        prefs.edit().putString(KEY_SPAM_NUMBERS, arr.toString()).apply()
    }

    fun getDualSimCallButtonStyle(): DualSimCallButtonStyle {
        val raw = prefs.getString(KEY_DUAL_SIM_CALL_BUTTON_STYLE, null)
            ?: return DualSimCallButtonStyle.AUTO
        return runCatching { DualSimCallButtonStyle.valueOf(raw) }
            .getOrDefault(DualSimCallButtonStyle.AUTO)
    }

    fun setDualSimCallButtonStyle(style: DualSimCallButtonStyle) {
        prefs.edit().putString(KEY_DUAL_SIM_CALL_BUTTON_STYLE, style.name).apply()
    }

    fun isAutoRecordEnabled(): Boolean = prefs.getBoolean(KEY_AUTO_RECORD, false)

    fun setAutoRecordEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_RECORD, enabled).apply()
    }

    fun hasShownOverlayPrompt(): Boolean = prefs.getBoolean(KEY_OVERLAY_PROMPT_SHOWN, false)

    fun markOverlayPromptShown() {
        prefs.edit().putBoolean(KEY_OVERLAY_PROMPT_SHOWN, true).apply()
    }

    fun hasBeenDefaultDialerOnce(): Boolean = prefs.getBoolean(KEY_WAS_EVER_DEFAULT_DIALER, false)

    fun markWasDefaultDialer() {
        prefs.edit().putBoolean(KEY_WAS_EVER_DEFAULT_DIALER, true).apply()
    }

    fun clearWasDefaultDialer() {
        prefs.edit().putBoolean(KEY_WAS_EVER_DEFAULT_DIALER, false).apply()
    }

    /**
     * Persisted user opt-in preference for the floating call popup overlay.
     * Defaults to `false` on fresh installs and is only mutated by explicit user actions (never
     * automatically cleared on transient permission delays or APK updates).
     */
    fun isFloatingOverlayEnabled(): Boolean {
        return prefs.getBoolean(KEY_FLOATING_OVERLAY_ENABLED, false)
    }

    /**
     * Convenience helper returning `true` only when the user has opted in AND Android currently
     * grants verified overlay permission.
     */
    fun isFloatingOverlayEffectivelyActive(): Boolean {
        return isFloatingOverlayEnabled() && OverlayPermissionChecker.hasVerifiedOverlayPermission(appContext)
    }

    fun setFloatingOverlayEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_FLOATING_OVERLAY_ENABLED, enabled).apply()
    }

    fun getFloatingOverlayStyle(): FloatingOverlayStyle =
        FloatingOverlayStyle.fromNameOrDefault(prefs.getString(KEY_FLOATING_OVERLAY_STYLE, null))

    fun setFloatingOverlayStyle(style: FloatingOverlayStyle) {
        prefs.edit().putString(KEY_FLOATING_OVERLAY_STYLE, style.name).apply()
    }

    fun getFloatingOverlayThemeMode(): FloatingOverlayThemeMode =
        FloatingOverlayThemeMode.fromNameOrDefault(prefs.getString(KEY_FLOATING_OVERLAY_THEME_MODE, null))

    fun setFloatingOverlayThemeMode(mode: FloatingOverlayThemeMode) {
        prefs.edit().putString(KEY_FLOATING_OVERLAY_THEME_MODE, mode.name).apply()
    }

    fun getAppThemeMode(): AppThemeMode {
        val raw = prefs.getString(KEY_APP_THEME_MODE, null) ?: return AppThemeMode.SYSTEM
        return runCatching { AppThemeMode.valueOf(raw) }.getOrDefault(AppThemeMode.SYSTEM)
    }

    fun setAppThemeMode(mode: AppThemeMode) {
        prefs.edit().putString(KEY_APP_THEME_MODE, mode.name).apply()
    }

    fun getAppColorSource(): AppColorSource {
        val raw = prefs.getString(KEY_COLOR_SOURCE, null)
        if (!raw.isNullOrBlank()) {
            return runCatching { AppColorSource.valueOf(raw) }.getOrDefault(AppColorSource.DEFAULT)
        }
        return AppColorSource.DEFAULT
    }

    fun setAppColorSource(source: AppColorSource) {
        prefs.edit()
            .putString(KEY_COLOR_SOURCE, source.name)
            .putBoolean(KEY_DYNAMIC_COLOR_ENABLED, source == AppColorSource.SYSTEM)
            .apply()
    }

    fun getCustomColorShade(): AppCustomColorShade {
        return AppCustomColorShade.fromNameOrDefault(prefs.getString(KEY_CUSTOM_COLOR_SHADE, null))
    }

    fun setCustomColorShade(shade: AppCustomColorShade) {
        prefs.edit().putString(KEY_CUSTOM_COLOR_SHADE, shade.name).apply()
    }

    fun getSurfaceTheme(): com.clros.ui.theme.AppSurfaceTheme {
        val raw = prefs.getString(KEY_SURFACE_THEME, null) ?: return com.clros.ui.theme.AppSurfaceTheme.DEFAULT
        return runCatching { com.clros.ui.theme.AppSurfaceTheme.valueOf(raw) }
            .getOrDefault(com.clros.ui.theme.AppSurfaceTheme.DEFAULT)
    }

    fun setSurfaceTheme(theme: com.clros.ui.theme.AppSurfaceTheme) {
        prefs.edit().putString(KEY_SURFACE_THEME, theme.name).apply()
    }

    fun isRealThemeEffectsEnabled(): Boolean {
        return prefs.getBoolean(KEY_REAL_THEME_EFFECTS_ENABLED, false)
    }

    fun setRealThemeEffectsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_REAL_THEME_EFFECTS_ENABLED, enabled).apply()
    }

    fun getDialpadHeightScale(): Float {
        val raw = prefs.getFloat(KEY_DIALPAD_HEIGHT_SCALE, 1.00f)
        return if (raw.isFinite()) raw.coerceIn(0.80f, 1.60f) else 1.00f
    }

    fun setDialpadHeightScale(scale: Float) {
        val safe = if (scale.isFinite()) scale.coerceIn(0.80f, 1.60f) else 1.00f
        prefs.edit().putFloat(KEY_DIALPAD_HEIGHT_SCALE, safe).apply()
    }

    fun getNavigationBarStyle(): NavigationBarStyle {
        val raw = prefs.getString(KEY_NAVIGATION_BAR_STYLE, null)
            ?: return NavigationBarStyle.STANDARD
        return NavigationBarStyle.fromNameOrDefault(raw)
    }

    fun setNavigationBarStyle(style: NavigationBarStyle) {
        prefs.edit().putString(KEY_NAVIGATION_BAR_STYLE, style.name).apply()
    }

    fun getRecentCallsInfoStyle(): RecentCallsInfoStyle {
        val raw = prefs.getString(KEY_RECENT_CALLS_INFO_STYLE, null)
            ?: return RecentCallsInfoStyle.DEFAULT
        return RecentCallsInfoStyle.fromNameOrDefault(raw)
    }

    fun setRecentCallsInfoStyle(style: RecentCallsInfoStyle) {
        prefs.edit().putString(KEY_RECENT_CALLS_INFO_STYLE, style.name).apply()
    }

    fun isIncomingCallVibrationEnabled(): Boolean =
        prefs.getBoolean(KEY_INCOMING_CALL_VIBRATION_ENABLED, true)

    fun setIncomingCallVibrationEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_INCOMING_CALL_VIBRATION_ENABLED, enabled).apply()
    }

    fun getIncomingCallVibrationStyle(): IncomingVibrationStyle {
        val raw = prefs.getString(KEY_INCOMING_CALL_VIBRATION_STYLE, null)
            ?: return IncomingVibrationStyle.BASIC
        return IncomingVibrationStyle.fromNameOrDefault(raw)
    }

    fun setIncomingCallVibrationStyle(style: IncomingVibrationStyle) {
        prefs.edit().putString(KEY_INCOMING_CALL_VIBRATION_STYLE, style.name).apply()
    }

    fun isCallEventVibrationEnabled(): Boolean =
        prefs.getBoolean(KEY_CALL_EVENT_VIBRATION_ENABLED, true)

    fun setCallEventVibrationEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CALL_EVENT_VIBRATION_ENABLED, enabled).apply()
    }

    fun getCallEventVibrationStyle(): CallEventVibrationStyle {
        val raw = prefs.getString(KEY_CALL_EVENT_VIBRATION_STYLE, null)
            ?: return CallEventVibrationStyle.GENTLE
        return CallEventVibrationStyle.fromNameOrDefault(raw)
    }

    fun setCallEventVibrationStyle(style: CallEventVibrationStyle) {
        prefs.edit().putString(KEY_CALL_EVENT_VIBRATION_STYLE, style.name).apply()
    }

    fun getSipNotificationDisplayMode(): SipNotificationDisplayMode {
        val raw = prefs.getString(KEY_SIP_NOTIFICATION_DISPLAY_MODE, null)
        if (!raw.isNullOrBlank()) {
            return SipNotificationDisplayMode.entries.firstOrNull {
                it.name.equals(raw.trim(), ignoreCase = true)
            } ?: SipNotificationDisplayMode.PROVIDER_NAME
        }
        return if (prefs.contains(KEY_SHOW_PROVIDER_NAME_ON_NOTIFICATION)) {
            if (prefs.getBoolean(KEY_SHOW_PROVIDER_NAME_ON_NOTIFICATION, true)) {
                SipNotificationDisplayMode.PROVIDER_NAME
            } else {
                SipNotificationDisplayMode.OFF
            }
        } else {
            SipNotificationDisplayMode.PROVIDER_NAME
        }
    }

    fun setSipNotificationDisplayMode(mode: SipNotificationDisplayMode) {
        prefs.edit()
            .putString(KEY_SIP_NOTIFICATION_DISPLAY_MODE, mode.name)
            .putBoolean(
                KEY_SHOW_PROVIDER_NAME_ON_NOTIFICATION,
                mode == SipNotificationDisplayMode.PROVIDER_NAME
            )
            .apply()
    }

    fun isShowProviderNameOnNotification(): Boolean =
        getSipNotificationDisplayMode() == SipNotificationDisplayMode.PROVIDER_NAME

    fun setShowProviderNameOnNotification(show: Boolean) {
        setSipNotificationDisplayMode(
            if (show) SipNotificationDisplayMode.PROVIDER_NAME else SipNotificationDisplayMode.OFF
        )
    }

    fun isHideSipUsernameInNotification(): Boolean =
        prefs.getBoolean(KEY_HIDE_SIP_USERNAME_IN_NOTIFICATION, false)

    fun setHideSipUsernameInNotification(hide: Boolean) {
        prefs.edit().putBoolean(KEY_HIDE_SIP_USERNAME_IN_NOTIFICATION, hide).apply()
    }

    fun isShowSimBalanceOnNotification(): Boolean =
        prefs.getBoolean(KEY_SHOW_SIM_BALANCE_ON_NOTIFICATION, true)

    fun setShowSimBalanceOnNotification(show: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_SIM_BALANCE_ON_NOTIFICATION, show).apply()
    }

    fun isIncludeSimPacksOnNotification(): Boolean =
        prefs.getBoolean(KEY_INCLUDE_SIM_PACKS_ON_NOTIFICATION, false)

    fun setIncludeSimPacksOnNotification(include: Boolean) {
        prefs.edit().putBoolean(KEY_INCLUDE_SIM_PACKS_ON_NOTIFICATION, include).apply()
    }

    fun isNoiseCancellationEnabled(): Boolean =
        prefs.getBoolean(KEY_NOISE_CANCELLATION_ENABLED, true)

    fun setNoiseCancellationEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NOISE_CANCELLATION_ENABLED, enabled).apply()
    }

    fun getMicBoostDb(): Int =
        normalizeMicBoostDb(prefs.getInt(KEY_MIC_BOOST_DB, 0))

    fun setMicBoostDb(boostDb: Int) {
        prefs.edit().putInt(KEY_MIC_BOOST_DB, normalizeMicBoostDb(boostDb)).apply()
    }

    fun getSipNetworkQualityMode(): SipNetworkQualityMode =
        SipNetworkQualityMode.fromNameOrDefault(
            prefs.getString(KEY_SIP_NETWORK_QUALITY_MODE, SipNetworkQualityMode.AUTO.name)
        )

    fun setSipNetworkQualityMode(mode: SipNetworkQualityMode) {
        prefs.edit().putString(KEY_SIP_NETWORK_QUALITY_MODE, mode.name).apply()
    }

    fun getAudioCodecPreferences(): List<SipAudioCodecItem>? {
        val raw = prefs.getString(KEY_AUDIO_CODECS_JSON, null) ?: return null
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val mime = obj.optString("m", "").trim()
                    if (mime.isEmpty()) continue
                    val rate = obj.optInt("r", 8000).coerceAtLeast(8000)
                    val ch = obj.optInt("c", 1).coerceIn(1, 2)
                    val enabled = obj.optBoolean("e", true)
                    add(
                        SipAudioCodecItem(
                            mimeType = mime,
                            clockRate = rate,
                            channels = ch,
                            enabled = enabled
                        )
                    )
                }
            }.takeIf { it.isNotEmpty() }
        }.getOrNull()
    }

    fun setAudioCodecPreferences(codecs: List<SipAudioCodecItem>?) {
        prefs.edit().apply {
            if (codecs.isNullOrEmpty()) {
                remove(KEY_AUDIO_CODECS_JSON)
            } else {
                val arr = JSONArray()
                codecs.forEach { codec ->
                    arr.put(
                        JSONObject()
                            .put("m", codec.mimeType)
                            .put("r", codec.clockRate)
                            .put("c", codec.channels)
                            .put("e", codec.enabled)
                    )
                }
                putString(KEY_AUDIO_CODECS_JSON, arr.toString())
            }
            apply()
        }
    }

    fun getAccountOfflineSinceMillis(accountId: String): Long {
        if (accountId.isBlank()) return 0L
        return prefs.getLong("$KEY_OFFLINE_SINCE_PREFIX$accountId", 0L).coerceAtLeast(0L)
    }

    fun setAccountOfflineSinceMillis(accountId: String, timestampMillis: Long) {
        if (accountId.isBlank()) return
        prefs.edit().apply {
            if (timestampMillis <= 0L) {
                remove("$KEY_OFFLINE_SINCE_PREFIX$accountId")
            } else {
                putLong("$KEY_OFFLINE_SINCE_PREFIX$accountId", timestampMillis)
            }
            apply()
        }
    }

    fun getLastOfflineMissedCheckAtMillis(accountId: String): Long {
        if (accountId.isBlank()) return 0L
        return getOfflineMissedCheckSafetyState(accountId).lastCheckAtMillis
    }

    fun setLastOfflineMissedCheckAtMillis(accountId: String, timestampMillis: Long) {
        if (accountId.isBlank()) return
        val safeTs = timestampMillis.coerceAtLeast(0L)
        val current = getOfflineMissedCheckSafetyState(accountId)
        saveOfflineMissedCheckSafetyState(accountId, current.copy(lastCheckAtMillis = safeTs))
    }

    fun getOfflineMissedCheckSafetyState(accountId: String): OfflineMissedCheckSafetyState {
        if (accountId.isBlank()) return OfflineMissedCheckSafetyState()
        val legacyLastCheck = prefs.getLong("$KEY_LAST_OFFLINE_MISSED_CHECK_PREFIX$accountId", 0L).coerceAtLeast(0L)
        val raw = prefs.getString("$KEY_OFFLINE_MISSED_SAFETY_PREFIX$accountId", null)
            ?: return OfflineMissedCheckSafetyState(lastCheckAtMillis = legacyLastCheck)
        return runCatching {
            val obj = JSONObject(raw)
            OfflineMissedCheckSafetyState(
                lastCheckAtMillis = obj.optLong("lastCheck", legacyLastCheck).coerceAtLeast(0L),
                dailyWindowStartMillis = obj.optLong("dailyStart", 0L).coerceAtLeast(0L),
                dailyCheckCount = obj.optInt("dailyCount", 0).coerceAtLeast(0),
                consecutiveFailures = obj.optInt("failures", 0).coerceAtLeast(0),
                backoffUntilMillis = obj.optLong("backoffUntil", 0L).coerceAtLeast(0L),
                pausedUntilRecovery = obj.optBoolean("paused", false),
                pauseReason = obj.optString("pauseReason", "")
            )
        }.getOrDefault(OfflineMissedCheckSafetyState(lastCheckAtMillis = legacyLastCheck))
    }

    fun saveOfflineMissedCheckSafetyState(accountId: String, state: OfflineMissedCheckSafetyState) {
        if (accountId.isBlank()) return
        val obj = JSONObject()
            .put("lastCheck", state.lastCheckAtMillis.coerceAtLeast(0L))
            .put("dailyStart", state.dailyWindowStartMillis.coerceAtLeast(0L))
            .put("dailyCount", state.dailyCheckCount.coerceAtLeast(0))
            .put("failures", state.consecutiveFailures.coerceAtLeast(0))
            .put("backoffUntil", state.backoffUntilMillis.coerceAtLeast(0L))
            .put("paused", state.pausedUntilRecovery)
            .put("pauseReason", state.pauseReason)
        prefs.edit()
            .putLong("$KEY_LAST_OFFLINE_MISSED_CHECK_PREFIX$accountId", state.lastCheckAtMillis.coerceAtLeast(0L))
            .putString("$KEY_OFFLINE_MISSED_SAFETY_PREFIX$accountId", obj.toString())
            .apply()
    }

    fun clearOfflineMissedCheckSafetyPause(accountId: String) {
        if (accountId.isBlank()) return
        val current = getOfflineMissedCheckSafetyState(accountId)
        if (!current.pausedUntilRecovery && current.consecutiveFailures == 0 && current.backoffUntilMillis == 0L) {
            return
        }
        saveOfflineMissedCheckSafetyState(
            accountId,
            SipBillingClient.clearOfflineMissedCheckSafetyLock(current)
        )
    }

    fun isOfflineMissedCheckEnabled(): Boolean =
        prefs.getBoolean(
            KEY_OFFLINE_MISSED_CHECK_ENABLED,
            SipBillingClient.DEFAULT_OFFLINE_MISSED_CHECK_ENABLED
        )

    fun setOfflineMissedCheckEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_OFFLINE_MISSED_CHECK_ENABLED, enabled).apply()
    }

    fun getOfflineMissedCheckMinutes(): Int =
        SipBillingClient.normalizeOfflineMissedCheckMinutes(
            prefs.getInt(
                KEY_OFFLINE_MISSED_CHECK_MINUTES,
                SipBillingClient.DEFAULT_OFFLINE_MISSED_CHECK_MINUTES
            )
        )

    fun setOfflineMissedCheckMinutes(minutes: Int) {
        val normalized = SipBillingClient.normalizeOfflineMissedCheckMinutes(minutes)
        prefs.edit().putInt(KEY_OFFLINE_MISSED_CHECK_MINUTES, normalized).apply()
    }

    fun getNotifiedOfflineMissedUuids(): Set<String> {
        val raw = prefs.getString(KEY_NOTIFIED_OFFLINE_MISSED_UUIDS, null) ?: return emptySet()
        return runCatching {
            val arr = JSONArray(raw)
            buildSet {
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i, "").trim()
                    if (v.isNotEmpty()) add(v)
                }
            }
        }.getOrDefault(emptySet())
    }

    fun markOfflineMissedUuidsNotified(uuids: Collection<String>) {
        val clean = uuids.map { it.trim() }.filter { it.isNotEmpty() }
        if (clean.isEmpty()) return
        val merged = LinkedHashSet<String>(clean).apply {
            addAll(getNotifiedOfflineMissedUuids())
        }.take(400)
        val arr = JSONArray()
        merged.forEach { arr.put(it) }
        prefs.edit().putString(KEY_NOTIFIED_OFFLINE_MISSED_UUIDS, arr.toString()).apply()
    }

    fun getSuccessfulRecordingCount(): Int = prefs.getInt(KEY_SUCCESSFUL_RECORDING_COUNT, 0).coerceAtLeast(0)

    fun incrementSuccessfulRecordingCount(): Int {
        val next = getSuccessfulRecordingCount() + 1
        prefs.edit().putInt(KEY_SUCCESSFUL_RECORDING_COUNT, next).apply()
        return next
    }

    fun getCompletedCallCount(): Int = prefs.getInt(KEY_COMPLETED_CALL_COUNT, 0).coerceAtLeast(0)

    fun incrementCompletedCallCount(): Int {
        val next = getCompletedCallCount() + 1
        prefs.edit().putInt(KEY_COMPLETED_CALL_COUNT, next).apply()
        return next
    }

    fun hasShownAutoRecordSuggestion(): Boolean =
        prefs.getBoolean(KEY_SHOWN_AUTO_RECORD_SUGGESTION, false)

    fun markAutoRecordSuggestionShown() {
        prefs.edit().putBoolean(KEY_SHOWN_AUTO_RECORD_SUGGESTION, true).apply()
    }

    fun hasShownFloatingOverlaySuggestion(): Boolean =
        prefs.getBoolean(KEY_SHOWN_FLOATING_OVERLAY_SUGGESTION, false)

    fun markFloatingOverlaySuggestionShown() {
        prefs.edit().putBoolean(KEY_SHOWN_FLOATING_OVERLAY_SUGGESTION, true).apply()
    }

    /**
     * Records observed ring duration (in seconds) when an incoming SIM call ends unanswered while
     * CLros Sip is active, so system SIM call logs can display `Missed (rang for X s)`.
     */
    fun recordSimMissedRingDuration(number: String, callStartOrEndMillis: Long, ringSeconds: Int) {
        val key = BangladeshNumberUtils.canonicalKey(number)
        if (key.isEmpty() || ringSeconds <= 0) return
        val existing = readSimMissedRingEntries().toMutableList()
        existing.add(0, SimMissedRingEntry(key, callStartOrEndMillis, ringSeconds))
        val trimmed = existing.take(40)
        val arr = JSONArray()
        trimmed.forEach { entry ->
            arr.put(
                JSONObject()
                    .put("k", entry.canonicalKey)
                    .put("t", entry.timestampMillis)
                    .put("r", entry.ringSeconds)
            )
        }
        prefs.edit().putString(KEY_SIM_MISSED_RING_CACHE, arr.toString()).apply()
    }

    fun getSimMissedRingEntries(): List<SimMissedRingEntry> = readSimMissedRingEntries()

    // --- Screen Privacy Lock (default OFF for a calling app; toggleable in Settings) ---

    fun isScreenPrivacyLockEnabled(): Boolean = prefs.getBoolean(KEY_SCREEN_PRIVACY_LOCK, false)

    fun setScreenPrivacyLockEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SCREEN_PRIVACY_LOCK, enabled).apply()
    }

    // --- Encrypted SIP Billing Credentials, Tokens, Cached Balances & CDR Tracking ---

    fun getBillingPasswordOverride(accountId: String): String? {
        if (accountId.isBlank()) return null
        return prefs.getString("$KEY_BILLING_PASS_PREFIX$accountId", null)?.takeIf { it.isNotEmpty() }
    }

    fun setBillingPasswordOverride(accountId: String, password: String?) {
        if (accountId.isBlank()) return
        prefs.edit().apply {
            if (password.isNullOrEmpty()) {
                remove("$KEY_BILLING_PASS_PREFIX$accountId")
            } else {
                putString("$KEY_BILLING_PASS_PREFIX$accountId", password)
            }
            apply()
        }
        clearOfflineMissedCheckSafetyPause(accountId)
    }

    fun getBillingToken(accountId: String): String? {
        if (accountId.isBlank()) return null
        return prefs.getString("$KEY_BILLING_TOKEN_PREFIX$accountId", null)?.takeIf { it.isNotBlank() }
    }

    fun setBillingToken(accountId: String, token: String?) {
        if (accountId.isBlank()) return
        prefs.edit().apply {
            if (token.isNullOrBlank()) {
                remove("$KEY_BILLING_TOKEN_PREFIX$accountId")
            } else {
                putString("$KEY_BILLING_TOKEN_PREFIX$accountId", token)
            }
            apply()
        }
        if (!token.isNullOrBlank()) {
            clearOfflineMissedCheckSafetyPause(accountId)
        }
    }

    fun getCachedBillingSnapshot(accountId: String): CachedBillingSnapshot? {
        if (accountId.isBlank()) return null
        val raw = prefs.getString("$KEY_BILLING_CACHE_PREFIX$accountId", null) ?: return null
        return runCatching {
            val obj = JSONObject(raw)
            val balance = obj.getDouble("b")
            val syncedAt = obj.getLong("t")
            if (balance.isFinite() && syncedAt > 0L) {
                CachedBillingSnapshot(balance = balance, syncedAtMillis = syncedAt)
            } else {
                null
            }
        }.getOrNull()
    }

    fun saveCachedBillingSnapshot(accountId: String, balance: Double, syncedAtMillis: Long) {
        if (accountId.isBlank() || !balance.isFinite()) return
        val json = JSONObject()
            .put("b", balance)
            .put("t", syncedAtMillis)
            .toString()
        prefs.edit().putString("$KEY_BILLING_CACHE_PREFIX$accountId", json).apply()
    }

    fun getDismissedUnsupportedBalanceIds(): Set<String> {
        return prefs.getStringSet(KEY_DISMISSED_UNSUPPORTED_BALANCE_IDS, emptySet())
            ?.toSet()
            .orEmpty()
    }

    fun dismissUnsupportedBalanceNotice(accountId: String) {
        if (accountId.isBlank()) return
        val updated = getDismissedUnsupportedBalanceIds().toMutableSet().apply { add(accountId) }
        prefs.edit().putStringSet(KEY_DISMISSED_UNSUPPORTED_BALANCE_IDS, updated).apply()
    }

    fun getImportedCdrUuids(): Set<String> {
        val raw = prefs.getString(KEY_IMPORTED_CDR_UUIDS, null) ?: return emptySet()
        return runCatching {
            val arr = JSONArray(raw)
            buildSet {
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i, "").trim()
                    if (v.isNotEmpty()) add(v)
                }
            }
        }.getOrDefault(emptySet())
    }

    fun markCdrUuidsImported(uuids: Collection<String>) {
        val clean = uuids.map { it.trim() }.filter { it.isNotEmpty() }
        if (clean.isEmpty()) return
        val merged = LinkedHashSet<String>(clean).apply {
            addAll(getImportedCdrUuids())
        }.take(500)
        val arr = JSONArray()
        merged.forEach { arr.put(it) }
        prefs.edit().putString(KEY_IMPORTED_CDR_UUIDS, arr.toString()).apply()
    }

    fun isInitialCdrImportSettled(accountId: String): Boolean {
        if (accountId.isBlank()) return true
        val stored = prefs.getStringSet(KEY_INITIAL_CDR_SETTLED_ACCOUNT_IDS, null)
        if (stored != null) {
            return accountId in stored
        }
        // Seamless upgrade: if this device already imported server CDRs before v1.1.5.2,
        // treat existing accounts as already settled so we never re-query server call logs.
        if (getImportedCdrUuids().isNotEmpty()) {
            markInitialCdrImportSettled(accountId)
            return true
        }
        return false
    }

    fun markInitialCdrImportSettled(accountId: String) {
        if (accountId.isBlank()) return
        markInitialCdrImportSettled(listOf(accountId))
    }

    fun markInitialCdrImportSettled(accountIds: Collection<String>) {
        val clean = accountIds.map { it.trim() }.filter { it.isNotEmpty() }
        if (clean.isEmpty()) return
        val existing = prefs.getStringSet(KEY_INITIAL_CDR_SETTLED_ACCOUNT_IDS, emptySet())
            ?.toMutableSet()
            ?: mutableSetOf()
        existing.addAll(clean)
        prefs.edit().putStringSet(KEY_INITIAL_CDR_SETTLED_ACCOUNT_IDS, existing).apply()
    }

    fun getLastCdrImportAtMillis(accountId: String): Long {
        if (accountId.isBlank()) return 0L
        return prefs.getLong("$KEY_LAST_CDR_IMPORT_PREFIX$accountId", 0L).coerceAtLeast(0L)
    }

    fun setLastCdrImportAtMillis(accountId: String, timestampMillis: Long) {
        if (accountId.isBlank()) return
        prefs.edit()
            .putLong("$KEY_LAST_CDR_IMPORT_PREFIX$accountId", timestampMillis.coerceAtLeast(0L))
            .apply()
    }

    fun getLastCdrCheckAtMillis(accountId: String): Long {
        if (accountId.isBlank()) return 0L
        return prefs.getLong("$KEY_LAST_CDR_CHECK_PREFIX$accountId", 0L).coerceAtLeast(0L)
    }

    fun setLastCdrCheckAtMillis(accountId: String, timestampMillis: Long) {
        if (accountId.isBlank()) return
        prefs.edit()
            .putLong("$KEY_LAST_CDR_CHECK_PREFIX$accountId", timestampMillis.coerceAtLeast(0L))
            .apply()
    }

    fun getCachedCdrDrafts(accountId: String): List<CdrCallLogDraft> {
        if (accountId.isBlank()) return emptyList()
        val raw = prefs.getString("$KEY_CACHED_CDR_DRAFTS_PREFIX$accountId", null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val number = obj.optString("n", "").trim()
                    if (number.isEmpty()) continue
                    val direction = runCatching {
                        CallDirection.valueOf(obj.optString("d", CallDirection.OUTGOING.name))
                    }.getOrDefault(CallDirection.OUTGOING)
                    add(
                        CdrCallLogDraft(
                            cdrUuid = obj.optString("u", "").trim(),
                            number = number,
                            direction = direction,
                            durationSeconds = obj.optInt("dur", 0).coerceAtLeast(0),
                            statusLabel = obj.optString("s", "Completed"),
                            timestampMillis = obj.optLong("t", 0L).coerceAtLeast(0L),
                            accountSlot = obj.optInt("slot", 1).coerceIn(1, MAX_SIP_ACCOUNTS)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun setCachedCdrDrafts(accountId: String, drafts: List<CdrCallLogDraft>) {
        if (accountId.isBlank()) return
        prefs.edit().apply {
            if (drafts.isEmpty()) {
                remove("$KEY_CACHED_CDR_DRAFTS_PREFIX$accountId")
            } else {
                val arr = JSONArray()
                drafts.take(100).forEach { draft ->
                    arr.put(
                        JSONObject()
                            .put("u", draft.cdrUuid)
                            .put("n", draft.number)
                            .put("d", draft.direction.name)
                            .put("dur", draft.durationSeconds)
                            .put("s", draft.statusLabel)
                            .put("t", draft.timestampMillis)
                            .put("slot", draft.accountSlot)
                    )
                }
                putString("$KEY_CACHED_CDR_DRAFTS_PREFIX$accountId", arr.toString())
            }
            apply()
        }
    }

    fun getBalanceConsent(accountId: String): SipBalanceConsent {
        if (accountId.isBlank()) return SipBalanceConsent.UNASKED
        val raw = prefs.getString("$KEY_BALANCE_CONSENT_PREFIX$accountId", null)
        return SipBalanceConsent.fromStoredOrDefault(raw)
    }

    fun setBalanceConsent(accountId: String, consent: SipBalanceConsent) {
        if (accountId.isBlank()) return
        prefs.edit().apply {
            if (consent == SipBalanceConsent.UNASKED) {
                remove("$KEY_BALANCE_CONSENT_PREFIX$accountId")
            } else {
                putString("$KEY_BALANCE_CONSENT_PREFIX$accountId", consent.name)
            }
            apply()
        }
    }

    fun clearBillingDataForAccount(accountId: String) {
        if (accountId.isBlank()) return
        val updatedDismissed = getDismissedUnsupportedBalanceIds().toMutableSet().apply { remove(accountId) }
        val updatedSettled = prefs.getStringSet(KEY_INITIAL_CDR_SETTLED_ACCOUNT_IDS, null)
            ?.toMutableSet()
            ?.apply { remove(accountId) }
        prefs.edit().apply {
            remove("$KEY_BILLING_PASS_PREFIX$accountId")
            remove("$KEY_BILLING_TOKEN_PREFIX$accountId")
            remove("$KEY_BILLING_CACHE_PREFIX$accountId")
            remove("$KEY_LAST_CDR_IMPORT_PREFIX$accountId")
            remove("$KEY_LAST_CDR_CHECK_PREFIX$accountId")
            remove("$KEY_CACHED_CDR_DRAFTS_PREFIX$accountId")
            remove("$KEY_BALANCE_CONSENT_PREFIX$accountId")
            remove("$KEY_OFFLINE_SINCE_PREFIX$accountId")
            remove("$KEY_LAST_OFFLINE_MISSED_CHECK_PREFIX$accountId")
            putStringSet(KEY_DISMISSED_UNSUPPORTED_BALANCE_IDS, updatedDismissed)
            if (updatedSettled != null) {
                putStringSet(KEY_INITIAL_CDR_SETTLED_ACCOUNT_IDS, updatedSettled)
            }
            apply()
        }
    }

    // --- SIM Card Balance Persistence (Bangladeshi Operators) ---

    fun getSimBalanceConsent(): SimBalanceConsent {
        val raw = prefs.getString(KEY_SIM_BALANCE_CONSENT, null)
        return SimBalanceConsent.fromStoredOrDefault(raw)
    }

    fun setSimBalanceConsent(consent: SimBalanceConsent) {
        prefs.edit().apply {
            if (consent == SimBalanceConsent.UNASKED) {
                remove(KEY_SIM_BALANCE_CONSENT)
            } else {
                putString(KEY_SIM_BALANCE_CONSENT, consent.name)
            }
            apply()
        }
    }

    fun getSimOperatorSelections(): Map<String, BdSimOperator> {
        val raw = prefs.getString(KEY_SIM_OPERATOR_MAP, null) ?: return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            buildMap {
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val key = keys.next().trim()
                    if (key.isEmpty()) continue
                    val op = BdSimOperator.fromStoredOrNull(obj.optString(key, "")) ?: continue
                    put(key, op)
                }
            }
        }.getOrDefault(emptyMap())
    }

    fun saveSimOperatorSelections(selections: Map<String, BdSimOperator>) {
        val obj = JSONObject()
        selections.forEach { (key, op) ->
            if (key.isNotBlank()) {
                obj.put(key, op.name)
            }
        }
        prefs.edit().putString(KEY_SIM_OPERATOR_MAP, obj.toString()).apply()
    }

    fun getSimBalanceModes(): Map<String, SimBalanceMode> {
        val raw = prefs.getString(KEY_SIM_BALANCE_MODE_MAP, null) ?: return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            buildMap {
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val key = keys.next().trim()
                    if (key.isEmpty()) continue
                    val mode = SimBalanceMode.fromStoredOrNull(obj.optString(key, "")) ?: continue
                    put(key, mode)
                }
            }
        }.getOrDefault(emptyMap())
    }

    fun saveSimBalanceModes(modes: Map<String, SimBalanceMode>) {
        val obj = JSONObject()
        modes.forEach { (key, mode) ->
            if (key.isNotBlank()) {
                obj.put(key, mode.name)
            }
        }
        prefs.edit().putString(KEY_SIM_BALANCE_MODE_MAP, obj.toString()).apply()
    }

    fun getCachedSimBalance(storageKey: String): CachedSimBalanceSnapshot? {
        if (storageKey.isBlank()) return null
        val raw = prefs.getString("$KEY_SIM_BALANCE_CACHE_PREFIX$storageKey", null) ?: return null
        return runCatching {
            val obj = JSONObject(raw)
            val op = BdSimOperator.fromStoredOrNull(obj.optString("op", "")) ?: return null
            val packsArr = obj.optJSONArray("packs")
            val packs = if (packsArr != null) {
                buildList {
                    for (i in 0 until packsArr.length()) {
                        val pObj = packsArr.optJSONObject(i) ?: continue
                        val title = pObj.optString("t", "").trim()
                        val amount = pObj.optString("a", "").trim()
                        if (title.isNotEmpty() && amount.isNotEmpty()) {
                            add(
                                SimBalancePackItem(
                                    title = title,
                                    amountText = amount,
                                    subtitle = pObj.optString("s", ""),
                                    expiryText = pObj.optString("e", "")
                                )
                            )
                        }
                    }
                }
            } else {
                emptyList()
            }
            CachedSimBalanceSnapshot(
                operator = op,
                balance = obj.optString("bal", "").takeIf { it.isNotBlank() },
                expiry = obj.optString("exp", "").takeIf { it.isNotBlank() },
                minutes = obj.optString("min", "").takeIf { it.isNotBlank() },
                dataPack = obj.optString("data", "").takeIf { it.isNotBlank() },
                smsPack = obj.optString("sms", "").takeIf { it.isNotBlank() },
                extraSummary = obj.optString("extra", "").takeIf { it.isNotBlank() },
                accountMsisdn = obj.optString("msisdn", "").takeIf { it.isNotBlank() },
                packs = packs,
                rawText = obj.optString("raw", ""),
                updatedAtMillis = obj.optLong("upd", 0L).coerceAtLeast(0L),
                lastAutoRefreshMillis = obj.optLong("auto", 0L).coerceAtLeast(0L)
            )
        }.getOrNull()
    }

    fun setCachedSimBalance(storageKey: String, snapshot: CachedSimBalanceSnapshot) {
        if (storageKey.isBlank()) return
        val packsArr = JSONArray().apply {
            snapshot.packs.take(12).forEach { pack ->
                put(
                    JSONObject()
                        .put("t", pack.title)
                        .put("a", pack.amountText)
                        .put("s", pack.subtitle)
                        .put("e", pack.expiryText)
                )
            }
        }
        val obj = JSONObject()
            .put("op", snapshot.operator.name)
            .put("bal", snapshot.balance.orEmpty())
            .put("exp", snapshot.expiry.orEmpty())
            .put("min", snapshot.minutes.orEmpty())
            .put("data", snapshot.dataPack.orEmpty())
            .put("sms", snapshot.smsPack.orEmpty())
            .put("extra", snapshot.extraSummary.orEmpty())
            .put("msisdn", snapshot.accountMsisdn.orEmpty())
            .put("packs", packsArr)
            .put("raw", snapshot.rawText.take(600))
            .put("upd", snapshot.updatedAtMillis)
            .put("auto", snapshot.lastAutoRefreshMillis)
        prefs.edit().putString("$KEY_SIM_BALANCE_CACHE_PREFIX$storageKey", obj.toString()).apply()
    }

    fun clearCachedSimBalance(storageKey: String) {
        if (storageKey.isBlank()) return
        prefs.edit().remove("$KEY_SIM_BALANCE_CACHE_PREFIX$storageKey").apply()
    }

    // --- Separate Encrypted Banglalink (MyBL) Session Persistence ---

    fun getMyBlSession(storageKey: String): MyBlSession? {
        if (storageKey.isBlank()) return null
        val raw = prefs.getString("$KEY_MYBL_SESSION_PREFIX$storageKey", null) ?: return null
        return runCatching {
            val obj = JSONObject(raw)
            MyBlSession(
                msisdn = obj.optString("msisdn", ""),
                accessToken = obj.optString("accessToken", ""),
                refreshToken = obj.optString("refreshToken", ""),
                lastBalanceJson = "",
                lastFetchedAtMs = obj.optLong("lastFetchedAtMs", 0L).coerceAtLeast(0L),
                requiresReauth = obj.optBoolean("requiresReauth", false)
            )
        }.getOrNull()
    }

    fun saveMyBlSession(storageKey: String, session: MyBlSession) {
        if (storageKey.isBlank()) return
        val obj = JSONObject()
            .put("msisdn", session.msisdn)
            .put("accessToken", session.accessToken)
            .put("refreshToken", session.refreshToken)
            .put("lastFetchedAtMs", session.lastFetchedAtMs)
            .put("requiresReauth", session.requiresReauth)
        prefs.edit().putString("$KEY_MYBL_SESSION_PREFIX$storageKey", obj.toString()).apply()
    }

    fun clearMyBlSession(storageKey: String) {
        if (storageKey.isBlank()) return
        prefs.edit().remove("$KEY_MYBL_SESSION_PREFIX$storageKey").apply()
    }

    // --- Separate Encrypted Airtel (Cirkle) Session Persistence ---

    fun getCirkleSession(storageKey: String): CirkleLineAccount? {
        if (storageKey.isBlank()) return null
        val raw = prefs.getString("$KEY_CIRKLE_SESSION_PREFIX$storageKey", null) ?: return null
        return runCatching {
            val obj = JSONObject(raw)
            CirkleLineAccount(
                id = storageKey,
                msisdn = obj.optString("msisdn", ""),
                label = obj.optString("label", ""),
                baseUrl = obj.optString("baseUrl", DEFAULT_CIRKLE_BASE_URL).ifBlank { DEFAULT_CIRKLE_BASE_URL },
                accessToken = obj.optString("accessToken", ""),
                sessionCookie = obj.optString("sessionCookie", ""),
                sessionExpiresAtMs = obj.optLong("sessionExpiresAtMs", 0L).coerceAtLeast(0L),
                requiresReauth = obj.optBoolean("requiresReauth", false),
                lastDashboardJson = "",
                lastFetchedAtMs = obj.optLong("lastFetchedAtMs", 0L).coerceAtLeast(0L)
            )
        }.getOrNull()
    }

    fun saveCirkleSession(storageKey: String, session: CirkleLineAccount) {
        if (storageKey.isBlank()) return
        val obj = JSONObject()
            .put("msisdn", session.msisdn)
            .put("label", session.label)
            .put("baseUrl", session.baseUrl.ifBlank { DEFAULT_CIRKLE_BASE_URL })
            .put("accessToken", session.accessToken)
            .put("sessionCookie", session.sessionCookie)
            .put("sessionExpiresAtMs", session.sessionExpiresAtMs)
            .put("requiresReauth", session.requiresReauth)
            .put("lastFetchedAtMs", session.lastFetchedAtMs)
        prefs.edit().putString("$KEY_CIRKLE_SESSION_PREFIX$storageKey", obj.toString()).apply()
    }

    fun clearCirkleSession(storageKey: String) {
        if (storageKey.isBlank()) return
        prefs.edit().remove("$KEY_CIRKLE_SESSION_PREFIX$storageKey").apply()
    }

    // --- Separate Encrypted Robi (MyRobi) Session Persistence ---

    fun getRobiSession(storageKey: String): RobiLineAccount? {
        if (storageKey.isBlank()) return null
        val raw = prefs.getString("$KEY_ROBI_SESSION_PREFIX$storageKey", null) ?: return null
        return runCatching {
            val obj = JSONObject(raw)
            RobiLineAccount(
                id = storageKey,
                msisdn = obj.optString("msisdn", ""),
                label = obj.optString("label", ""),
                baseUrl = obj.optString("baseUrl", DEFAULT_ROBI_BASE_URL).ifBlank { DEFAULT_ROBI_BASE_URL },
                accessToken = obj.optString("accessToken", ""),
                sessionCookie = obj.optString("sessionCookie", ""),
                sessionExpiresAtMs = obj.optLong("sessionExpiresAtMs", 0L).coerceAtLeast(0L),
                requiresReauth = obj.optBoolean("requiresReauth", false),
                lastDashboardJson = "",
                lastFetchedAtMs = obj.optLong("lastFetchedAtMs", 0L).coerceAtLeast(0L)
            )
        }.getOrNull()
    }

    fun saveRobiSession(storageKey: String, session: RobiLineAccount) {
        if (storageKey.isBlank()) return
        val obj = JSONObject()
            .put("msisdn", session.msisdn)
            .put("label", session.label)
            .put("baseUrl", session.baseUrl.ifBlank { DEFAULT_ROBI_BASE_URL })
            .put("accessToken", session.accessToken)
            .put("sessionCookie", session.sessionCookie)
            .put("sessionExpiresAtMs", session.sessionExpiresAtMs)
            .put("requiresReauth", session.requiresReauth)
            .put("lastFetchedAtMs", session.lastFetchedAtMs)
        prefs.edit().putString("$KEY_ROBI_SESSION_PREFIX$storageKey", obj.toString()).apply()
    }

    fun clearRobiSession(storageKey: String) {
        if (storageKey.isBlank()) return
        prefs.edit().remove("$KEY_ROBI_SESSION_PREFIX$storageKey").apply()
    }

    // --- Separate Encrypted Grameenphone (MyGP) Session Persistence ---

    fun getGpSession(storageKey: String): GpLineAccount? {
        if (storageKey.isBlank()) return null
        val raw = prefs.getString("$KEY_GP_SESSION_PREFIX$storageKey", null) ?: return null
        return runCatching {
            val obj = JSONObject(raw)
            GpLineAccount(
                id = storageKey,
                msisdn = obj.optString("msisdn", ""),
                label = obj.optString("label", ""),
                accessToken = obj.optString("accessToken", ""),
                refreshToken = obj.optString("refreshToken", ""),
                sessionCookie = obj.optString("sessionCookie", ""),
                cachedAccountTitle = obj.optString("cachedAccountTitle", ""),
                cachedConnectionType = obj.optString("cachedConnectionType", ""),
                sessionExpiresAtMs = obj.optLong("sessionExpiresAtMs", 0L).coerceAtLeast(0L),
                requiresReauth = obj.optBoolean("requiresReauth", false),
                lastSummaryJson = "",
                lastFetchedAtMs = obj.optLong("lastFetchedAtMs", 0L).coerceAtLeast(0L)
            )
        }.getOrNull()
    }

    fun saveGpSession(storageKey: String, session: GpLineAccount) {
        if (storageKey.isBlank()) return
        val obj = JSONObject()
            .put("msisdn", session.msisdn)
            .put("label", session.label)
            .put("accessToken", session.accessToken)
            .put("refreshToken", session.refreshToken)
            .put("sessionCookie", session.sessionCookie)
            .put("cachedAccountTitle", session.cachedAccountTitle)
            .put("cachedConnectionType", session.cachedConnectionType)
            .put("sessionExpiresAtMs", session.sessionExpiresAtMs)
            .put("requiresReauth", session.requiresReauth)
            .put("lastFetchedAtMs", session.lastFetchedAtMs)
        prefs.edit().putString("$KEY_GP_SESSION_PREFIX$storageKey", obj.toString()).apply()
    }

    fun clearGpSession(storageKey: String) {
        if (storageKey.isBlank()) return
        prefs.edit().remove("$KEY_GP_SESSION_PREFIX$storageKey").apply()
    }

    // --- Separate Encrypted Teletalk (MyTeletalk) Session + Password Persistence ---

    fun getTeletalkSession(storageKey: String): TeletalkLineAccount? {
        if (storageKey.isBlank()) return null
        val raw = prefs.getString("$KEY_TELETALK_SESSION_PREFIX$storageKey", null) ?: return null
        return runCatching {
            val obj = JSONObject(raw)
            TeletalkLineAccount(
                id = storageKey,
                msisdn = obj.optString("msisdn", ""),
                password = obj.optString("password", ""),
                sessionCookie = obj.optString("sessionCookie", ""),
                lastSummaryJson = "",
                lastFetchedAtMs = obj.optLong("lastFetchedAtMs", 0L).coerceAtLeast(0L)
            )
        }.getOrNull()
    }

    fun saveTeletalkSession(storageKey: String, session: TeletalkLineAccount) {
        if (storageKey.isBlank()) return
        val obj = JSONObject()
            .put("msisdn", session.msisdn)
            .put("password", session.password)
            .put("sessionCookie", session.sessionCookie)
            .put("lastFetchedAtMs", session.lastFetchedAtMs)
        prefs.edit().putString("$KEY_TELETALK_SESSION_PREFIX$storageKey", obj.toString()).apply()
    }

    fun clearTeletalkSession(storageKey: String) {
        if (storageKey.isBlank()) return
        prefs.edit().remove("$KEY_TELETALK_SESSION_PREFIX$storageKey").apply()
    }

    private fun readSimMissedRingEntries(): List<SimMissedRingEntry> {
        val raw = prefs.getString(KEY_SIM_MISSED_RING_CACHE, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val k = obj.optString("k", "")
                    val t = obj.optLong("t", 0L)
                    val r = obj.optInt("r", 0)
                    if (k.isNotEmpty() && t > 0L && r > 0) {
                        add(SimMissedRingEntry(k, t, r))
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun parseAccountsJson(raw: String): List<SipAccountConfig> {
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val username = obj.optString("username", "").trim()
                    val password = obj.optString("password", "")
                    if (username.isEmpty() || password.isEmpty()) continue
                    val id = obj.optString("id", "").ifBlank { "acc_${i}_$username" }
                    val serverDomain = obj.optString("serverDomain", "").trim().ifBlank { SIP_DEFAULT_DOMAIN }
                    val transport = SipTransportProtocol.fromNameOrDefault(obj.optString("transport", ""))
                    val parsedPort = obj.optInt("serverPort", transport.defaultPort)
                        .takeIf { it in 1..65535 } ?: transport.defaultPort
                    val authUsername = obj.optString("authUsername", "").trim()
                    val outboundProxy = obj.optString("outboundProxy", "").trim()
                    val displayName = resolveAccountDisplayName(
                        obj.optString("displayName", ""),
                        username
                    )
                    val receiveIncoming = obj.optBoolean("receiveIncomingCalls", true)
                    val keepAliveBg = obj.optBoolean("keepAliveInBackground", true)
                    add(
                        SipAccountConfig(
                            id = id,
                            displayName = displayName,
                            username = username,
                            authUsername = authUsername,
                            password = password,
                            serverDomain = serverDomain,
                            serverPort = parsedPort,
                            outboundProxy = outboundProxy,
                            transport = transport,
                            receiveIncomingCalls = receiveIncoming,
                            keepAliveInBackground = keepAliveBg
                        )
                    )
                }
            }.take(MAX_SIP_ACCOUNTS)
        }.getOrDefault(emptyList())
    }

    // --- Backup & Restore Preferences ---

    fun getBackupCustomTreeUri(): String? =
        prefs.getString(KEY_BACKUP_CUSTOM_TREE_URI, null)?.takeIf { it.isNotBlank() }

    fun getBackupCustomFolderLabel(): String? =
        prefs.getString(KEY_BACKUP_CUSTOM_FOLDER_LABEL, null)?.takeIf { it.isNotBlank() }

    fun setBackupCustomLocation(treeUri: String?, folderLabel: String?) {
        prefs.edit().apply {
            if (treeUri.isNullOrBlank()) {
                remove(KEY_BACKUP_CUSTOM_TREE_URI)
                remove(KEY_BACKUP_CUSTOM_FOLDER_LABEL)
            } else {
                putString(KEY_BACKUP_CUSTOM_TREE_URI, treeUri.trim())
                if (folderLabel.isNullOrBlank()) {
                    remove(KEY_BACKUP_CUSTOM_FOLDER_LABEL)
                } else {
                    putString(KEY_BACKUP_CUSTOM_FOLDER_LABEL, folderLabel.trim())
                }
            }
            apply()
        }
    }

    fun getBackupDefaultBaseName(): String =
        prefs.getString(KEY_BACKUP_DEFAULT_BASE_NAME, null)?.takeIf { it.isNotBlank() }
            ?: com.clros.data.backup.BackupFileNameFormatter.DEFAULT_BASE_NAME

    fun setBackupDefaultBaseName(baseName: String) {
        val safe = com.clros.data.backup.BackupFileNameFormatter.sanitizeBaseName(baseName)
        prefs.edit().putString(KEY_BACKUP_DEFAULT_BASE_NAME, safe).apply()
    }

    // --- Known SIM Signatures for SIM Change Detector ---

    fun hasKnownSimBaseline(): Boolean = prefs.contains(KEY_KNOWN_SIM_OPERATOR_MAP)

    fun getKnownSimOperators(): Map<String, BdSimOperator> {
        val raw = prefs.getString(KEY_KNOWN_SIM_OPERATOR_MAP, null) ?: return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            buildMap {
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val key = keys.next().trim()
                    if (key.isEmpty()) continue
                    val op = BdSimOperator.fromStoredOrNull(obj.optString(key, "")) ?: continue
                    put(key, op)
                }
            }
        }.getOrDefault(emptyMap())
    }

    fun saveKnownSimOperators(known: Map<String, BdSimOperator>) {
        val obj = JSONObject()
        known.forEach { (key, op) ->
            if (key.isNotBlank()) {
                obj.put(key, op.name)
            }
        }
        prefs.edit().putString(KEY_KNOWN_SIM_OPERATOR_MAP, obj.toString()).apply()
    }

    companion object {
        private const val PREFS_FILE_NAME = "clros_sip_secure_session"
        private const val KEY_CALLING_MODE = "pref_calling_mode_v1"
        private const val KEY_SIP_FEATURE_ENABLED = "pref_sip_feature_enabled_v1"
        private const val KEY_SIP_SWIPE_HINT_SHOWN = "pref_sip_swipe_hint_shown"
        private const val KEY_ACCOUNTS_JSON = "sip_accounts_udp_v2"
        private const val KEY_REMEMBER_ME = "sip_remember_me"
        private const val KEY_IS_LOGGED_IN = "sip_is_logged_in"
        private const val KEY_AUTO_RECORD = "pref_auto_record_calls"
        private const val KEY_OVERLAY_PROMPT_SHOWN = "pref_overlay_prompt_shown"
        private const val KEY_WAS_EVER_DEFAULT_DIALER = "pref_was_ever_default_dialer_v1"
        private const val KEY_FLOATING_OVERLAY_ENABLED = "pref_floating_overlay_enabled"
        private const val KEY_APP_THEME_MODE = "pref_app_theme_mode_v1"
        private const val KEY_DYNAMIC_COLOR_ENABLED = "pref_dynamic_color_enabled_v1"
        private const val KEY_COLOR_SOURCE = "pref_app_color_source_v1"
        private const val KEY_CUSTOM_COLOR_SHADE = "pref_app_custom_color_shade_v1"
        private const val KEY_SURFACE_THEME = "pref_app_surface_theme_v1"
        private const val KEY_REAL_THEME_EFFECTS_ENABLED = "pref_real_theme_effects_enabled_v1"
        private const val KEY_DISPLAY_NAME_HISTORY = "pref_sip_display_name_history_v1"
        private const val KEY_SERVER_HISTORY = "pref_sip_server_history_v1"
        private const val KEY_SIM_MISSED_RING_CACHE = "pref_sim_missed_ring_cache_v1"
        private const val KEY_PAUSED_SIP_ACCOUNT_IDS = "pref_paused_sip_account_ids_v1"
        private const val KEY_BLOCKED_NUMBERS = "pref_blocked_sip_numbers_v1"
        private const val KEY_SPAM_NUMBERS = "pref_spam_numbers_v1"
        private const val KEY_DUAL_SIM_CALL_BUTTON_STYLE = "pref_dual_sim_call_button_style_v1"
        private const val KEY_DIALPAD_HEIGHT_SCALE = "pref_dialpad_height_scale_v1"
        private const val KEY_NAVIGATION_BAR_STYLE = "pref_navigation_bar_style_v1"
        private const val KEY_RECENT_CALLS_INFO_STYLE = "pref_recent_calls_info_style_v1"
        private const val KEY_INCOMING_CALL_VIBRATION_ENABLED = "pref_incoming_call_vibration_enabled_v1"
        private const val KEY_INCOMING_CALL_VIBRATION_STYLE = "pref_incoming_call_vibration_style_v1"
        private const val KEY_CALL_EVENT_VIBRATION_ENABLED = "pref_call_event_vibration_enabled_v1"
        private const val KEY_CALL_EVENT_VIBRATION_STYLE = "pref_call_event_vibration_style_v1"
        private const val KEY_SUCCESSFUL_RECORDING_COUNT = "pref_successful_recording_count_v1"
        private const val KEY_COMPLETED_CALL_COUNT = "pref_completed_call_count_v1"
        private const val KEY_SHOWN_AUTO_RECORD_SUGGESTION = "pref_shown_auto_record_suggestion_v1"
        private const val KEY_SHOWN_FLOATING_OVERLAY_SUGGESTION = "pref_shown_floating_overlay_suggestion_v1"
        private const val KEY_SCREEN_PRIVACY_LOCK = "pref_screen_privacy_lock_v1"
        private const val KEY_SHOW_PROVIDER_NAME_ON_NOTIFICATION = "pref_show_provider_name_on_notification_v1"
        private const val KEY_SIP_NOTIFICATION_DISPLAY_MODE = "pref_sip_notification_display_mode_v1"
        private const val KEY_HIDE_SIP_USERNAME_IN_NOTIFICATION = "pref_hide_sip_username_in_notification_v1"
        private const val KEY_SHOW_SIM_BALANCE_ON_NOTIFICATION = "pref_show_sim_balance_on_notification_v1"
        private const val KEY_INCLUDE_SIM_PACKS_ON_NOTIFICATION = "pref_include_sim_packs_on_notification_v1"
        private const val KEY_NOISE_CANCELLATION_ENABLED = "pref_noise_cancellation_enabled_v1"
        private const val KEY_AUDIO_CODECS_JSON = "pref_sip_audio_codecs_v1"
        private const val KEY_OFFLINE_SINCE_PREFIX = "pref_sip_offline_since_"
        private const val KEY_LAST_OFFLINE_MISSED_CHECK_PREFIX = "pref_sip_last_offline_missed_check_"
        private const val KEY_OFFLINE_MISSED_SAFETY_PREFIX = "pref_sip_offline_missed_safety_v1_"
        private const val KEY_OFFLINE_MISSED_CHECK_ENABLED = "pref_sip_offline_missed_check_enabled_v1"
        private const val KEY_OFFLINE_MISSED_CHECK_MINUTES = "pref_sip_offline_missed_check_minutes_v1"
        private const val KEY_NOTIFIED_OFFLINE_MISSED_UUIDS = "pref_notified_offline_missed_uuids_v1"
        private const val KEY_BILLING_PASS_PREFIX = "pref_sip_billing_pass_"
        private const val KEY_BILLING_TOKEN_PREFIX = "pref_sip_billing_token_"
        private const val KEY_BILLING_CACHE_PREFIX = "pref_sip_billing_cache_"
        private const val KEY_DISMISSED_UNSUPPORTED_BALANCE_IDS = "pref_dismissed_unsupported_balance_ids_v1"
        private const val KEY_IMPORTED_CDR_UUIDS = "pref_imported_cdr_uuids_v1"
        private const val KEY_INITIAL_CDR_SETTLED_ACCOUNT_IDS = "pref_initial_cdr_settled_account_ids_v1"
        private const val KEY_LAST_CDR_IMPORT_PREFIX = "pref_sip_last_cdr_import_at_"
        private const val KEY_LAST_CDR_CHECK_PREFIX = "pref_sip_last_cdr_check_at_"
        private const val KEY_CACHED_CDR_DRAFTS_PREFIX = "pref_sip_cached_cdr_drafts_"
        private const val KEY_BALANCE_CONSENT_PREFIX = "pref_sip_balance_consent_"
        private const val KEY_LAST_DETECTED_CLIPBOARD_NUMBER = "pref_last_detected_clipboard_number_v1"
        private const val KEY_FLOATING_OVERLAY_STYLE = "pref_floating_overlay_style_v1"
        private const val KEY_FLOATING_OVERLAY_THEME_MODE = "pref_floating_overlay_theme_mode_v1"
        private const val KEY_SIM_BALANCE_CONSENT = "pref_sim_balance_consent_v1"
        private const val KEY_SIM_OPERATOR_MAP = "pref_sim_operator_map_v1"
        private const val KEY_SIM_BALANCE_MODE_MAP = "sim_balance_mode_map_v1"
        private const val KEY_SIM_BALANCE_CACHE_PREFIX = "pref_sim_balance_cache_"
        private const val KEY_MYBL_SESSION_PREFIX = "pref_mybl_session_v1_"
        private const val KEY_CIRKLE_SESSION_PREFIX = "pref_cirkle_session_v1_"
        private const val KEY_ROBI_SESSION_PREFIX = "robi_session_v1_"
        private const val KEY_GP_SESSION_PREFIX = "gp_session_v1_"
        private const val KEY_TELETALK_SESSION_PREFIX = "teletalk_session_v1_"
        private const val KEY_DIAGNOSTIC_LOGGING_ENABLED = "pref_diagnostic_logging_enabled_v1"
        private const val KEY_BACKUP_CUSTOM_TREE_URI = "pref_backup_custom_tree_uri_v1"
        private const val KEY_BACKUP_CUSTOM_FOLDER_LABEL = "pref_backup_custom_folder_label_v1"
        private const val KEY_BACKUP_DEFAULT_BASE_NAME = "pref_backup_default_base_name_v1"
        private const val KEY_KNOWN_SIM_OPERATOR_MAP = "pref_known_sim_operator_map_v1"
        private const val KEY_MIC_BOOST_DB = "pref_mic_boost_db_v1"
        private const val KEY_SIP_NETWORK_QUALITY_MODE = "pref_sip_network_quality_mode_v1"

        val MIC_BOOST_STEPS_DB: List<Int> = listOf(0, 3, 6, 9, 12)

        fun normalizeMicBoostDb(rawDb: Int): Int {
            return MIC_BOOST_STEPS_DB.minByOrNull { kotlin.math.abs(it - rawDb) } ?: 0
        }

        private const val LEGACY_KEY_USERNAME = "sip_username"
        private const val LEGACY_KEY_PASSWORD = "sip_password"
        private const val LEGACY_KEY_TRANSPORT = "sip_transport"

        private val prefsLock = Any()
        private val sessionCacheLock = Any()

        @Volatile
        private var hasLoadedSavedSession: Boolean = false

        @Volatile
        private var cachedSavedSession: SavedMultiSipSession? = null

        @Volatile
        private var sharedEncryptedPrefs: SharedPreferences? = null

        private fun getOrCreateSharedPrefs(appContext: Context): SharedPreferences {
            sharedEncryptedPrefs?.let { return it }
            return synchronized(prefsLock) {
                sharedEncryptedPrefs?.let { return@synchronized it }
                val created = run {
                    var lastError: Throwable? = null
                    var result: SharedPreferences? = null
                    for (attempt in 0 until 3) {
                        try {
                            result = buildEncryptedPrefs(appContext)
                            break
                        } catch (t: Throwable) {
                            lastError = t
                            if (attempt < 2) {
                                runCatching { Thread.sleep(40L) }
                            }
                        }
                    }
                    result ?: run {
                        // Only wipe if unrecoverable Keystore/AEAD corruption persisted across retries
                        if (lastError is java.security.GeneralSecurityException ||
                            lastError?.cause is java.security.GeneralSecurityException
                        ) {
                            runCatching { appContext.deleteSharedPreferences(PREFS_FILE_NAME) }
                            buildEncryptedPrefs(appContext)
                        } else {
                            runCatching { buildEncryptedPrefs(appContext) }.getOrElse {
                                runCatching { appContext.deleteSharedPreferences(PREFS_FILE_NAME) }
                                buildEncryptedPrefs(appContext)
                            }
                        }
                    }
                }
                sharedEncryptedPrefs = created
                created
            }
        }

        private fun buildEncryptedPrefs(appContext: Context): SharedPreferences {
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
    }
}

enum class SipNotificationDisplayMode {
    OFF,
    PROVIDER_NAME,
    BALANCE
}

enum class DualSimCallButtonStyle {
    AUTO,
    SWIPE_UP_FOR_SIP,
    UNIFIED_BUTTON
}

enum class NavigationBarStyle {
    STANDARD,
    BOTTOM;

    companion object {
        fun fromNameOrDefault(raw: String?): NavigationBarStyle {
            if (raw.isNullOrBlank()) return STANDARD
            return entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) }
                ?: STANDARD
        }
    }
}

enum class RecentCallsInfoStyle {
    DEFAULT,
    COMPACT;

    companion object {
        fun fromNameOrDefault(raw: String?): RecentCallsInfoStyle {
            if (raw.isNullOrBlank()) return DEFAULT
            return entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) }
                ?: DEFAULT
        }
    }
}

data class SimMissedRingEntry(
    val canonicalKey: String,
    val timestampMillis: Long,
    val ringSeconds: Int
)
