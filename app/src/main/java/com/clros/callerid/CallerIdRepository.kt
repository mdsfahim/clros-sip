package com.clros.callerid

import android.content.Context
import com.clros.data.local.AppDatabase
import com.clros.data.local.CallerIdCacheDao
import com.clros.data.local.LocalContactDao
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap

class CallerIdRepository internal constructor(
    private val appContext: Context,
    private val dao: CallerIdCacheDao,
    private val localContactDao: LocalContactDao,
    private val prefs: CallerIdPrefs,
    private val apiClient: CallerIdApiClient
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _sessionState = MutableStateFlow(
        prefs.snapshotSessionState(hasClientSecret = apiClient.hasValidClientSecret())
    )
    val sessionState: StateFlow<CallerIdSessionState> = _sessionState.asStateFlow()

    val entries: StateFlow<List<CallerIdEntry>> = dao.observeAll()
        .map { list -> list.map { CallerIdEntry.fromEntity(it) } }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    /**
     * Reactive multi-key cache map for synchronous O(1) resolution across call screens,
     * Recents, and Call Details without main-thread I/O or network calls.
     */
    val cacheIndex: StateFlow<Map<String, CallerIdEntry>> = entries
        .map { list -> buildCacheIndex(list, prefs.getCountryIso()) }
        .stateIn(scope, SharingStarted.Eagerly, emptyMap())

    private val inFlightMutex = Mutex()
    private val inFlightLookups = mutableMapOf<String, CompletableDeferred<CallerIdLookupResult>>()
    private val negativeSessionCacheMs = ConcurrentHashMap<String, Long>()
    @Volatile
    private var rateLimitUntilMs: Long = 0L

    fun refreshSessionState() {
        _sessionState.value = prefs.snapshotSessionState(hasClientSecret = apiClient.hasValidClientSecret())
    }

    fun setCountrySelection(iso: String, dialingCode: Int) {
        prefs.saveCountryIso(iso)
        prefs.saveDialingCode(dialingCode)
        refreshSessionState()
    }

    fun setAutoLookupEnabled(enabled: Boolean) {
        prefs.setAutoLookupEnabled(enabled)
        refreshSessionState()
    }

    fun setSpamHandlingMode(mode: SpamHandlingMode) {
        prefs.setSpamHandlingMode(mode)
        refreshSessionState()
    }

    fun getSpamHandlingMode(): SpamHandlingMode = prefs.getSpamHandlingMode()

    fun signOut() {
        prefs.clearSession()
        negativeSessionCacheMs.clear()
        rateLimitUntilMs = 0L
        refreshSessionState()
    }

    fun signInWithManualToken(rawToken: String): Result<Unit> {
        val validationError = CallerIdSessionTokenValidator.validate(rawToken)
        if (validationError != null) {
            return Result.failure(IllegalArgumentException(validationError))
        }
        val cleaned = CallerIdSessionTokenValidator.normalize(rawToken)
        prefs.saveApiKey(cleaned)
        prefs.clearUpgradePause()
        negativeSessionCacheMs.clear()
        rateLimitUntilMs = 0L
        refreshSessionState()
        return Result.success(Unit)
    }

    fun saveClientConfig(
        onboardingVersion: String,
        searchVersion: String,
        androidOsVersion: String
    ): String? {
        val validationError = CallerIdClientConfig.validate(
            onboardingVersion = onboardingVersion,
            searchVersion = searchVersion,
            androidOsVersion = androidOsVersion
        )
        if (validationError != null) return validationError
        prefs.saveClientConfig(
            CallerIdClientConfig(
                onboardingVersion = onboardingVersion.trim(),
                searchVersion = searchVersion.trim(),
                androidOsVersion = androidOsVersion.trim()
            )
        )
        prefs.clearUpgradePause()
        negativeSessionCacheMs.clear()
        refreshSessionState()
        return null
    }

    fun resetClientConfig() {
        prefs.resetClientConfig()
        prefs.clearUpgradePause()
        negativeSessionCacheMs.clear()
        refreshSessionState()
    }

    fun clearUpgradePause() {
        prefs.clearUpgradePause()
        refreshSessionState()
    }

    suspend fun requestOtp(rawPhoneInput: String, iso: String, dialingCode: Int): CallerIdOtpSendResult {
        val normalized = CallerIdUtils.normalizeNumberForOtp(rawPhoneInput)
        if (normalized.length !in 7..13) {
            return CallerIdOtpSendResult.Failure("Enter a valid phone number.")
        }
        val nowMs = System.currentTimeMillis()
        val cooldownUntil = prefs.getOtpCooldownUntilMs()
        if (nowMs < cooldownUntil) {
            val remainingSeconds = ((cooldownUntil - nowMs) / 1000L).coerceAtLeast(1L)
            return CallerIdOtpSendResult.Failure(
                message = "Please wait ${remainingSeconds}s before requesting another OTP to avoid getting your number blocked, or use a manual session token.",
                isRateLimited = true
            )
        }

        prefs.saveCountryIso(iso)
        prefs.saveDialingCode(dialingCode)
        prefs.saveNumber(normalized)
        refreshSessionState()

        val stableDeviceId = prefs.getOrCreateDeviceId()
        val clientConfig = prefs.getClientConfig()
        val result = apiClient.requestOtp(
            nationalDigits = normalized,
            dialingCode = dialingCode,
            countryIso = iso,
            deviceId = stableDeviceId,
            clientConfig = clientConfig
        )

        return when (result) {
            is CallerIdOtpSendResult.Sent -> {
                prefs.saveOtpRequestId(result.requestId)
                prefs.clearUpgradePause()
                prefs.setOtpCooldownUntilMs(System.currentTimeMillis() + OTP_COOLDOWN_MS)
                refreshSessionState()
                result
            }
            is CallerIdOtpSendResult.AlreadyLoggedIn -> {
                // Do NOT rotate deviceId, fire a second OTP request, or probe automatically.
                prefs.setOtpCooldownUntilMs(System.currentTimeMillis() + OTP_COOLDOWN_MS)
                refreshSessionState()
                CallerIdOtpSendResult.Failure(
                    "The server reports an existing session on this device. Avoid retrying OTP repeatedly—paste an active session token below if needed."
                )
            }
            is CallerIdOtpSendResult.UpgradeRequired -> {
                prefs.setUpgradePause(System.currentTimeMillis() + UPGRADE_PAUSE_MS, result.message)
                refreshSessionState()
                result
            }
            is CallerIdOtpSendResult.Failure -> {
                if (result.isRateLimited) {
                    prefs.setOtpCooldownUntilMs(System.currentTimeMillis() + OTP_BLOCK_COOLDOWN_MS)
                }
                result
            }
        }
    }

    suspend fun verifyOtp(otp: String): CallerIdOtpVerifyResult {
        if (!CallerIdUtils.isValidOtp(otp)) {
            return CallerIdOtpVerifyResult.Failure("Enter a valid numeric OTP code.")
        }
        val requestId = prefs.getOtpRequestId()
        val number = prefs.getNumber()
        val dialingCode = prefs.getDialingCode()
        val iso = prefs.getCountryIso()
        if (requestId.isBlank() || number.isBlank()) {
            return CallerIdOtpVerifyResult.Failure("No pending OTP request found. Send OTP again.")
        }

        return when (
            val result = apiClient.verifyOtp(
                otp = otp,
                requestId = requestId,
                nationalDigits = number,
                dialingCode = dialingCode,
                countryIso = iso,
                clientConfig = prefs.getClientConfig()
            )
        ) {
            is CallerIdOtpVerifyResult.Verified -> {
                prefs.saveApiKey(result.installationId)
                prefs.clearUpgradePause()
                prefs.setOtpCooldownUntilMs(0L)
                negativeSessionCacheMs.clear()
                rateLimitUntilMs = 0L
                refreshSessionState()
                result
            }
            is CallerIdOtpVerifyResult.UpgradeRequired -> {
                prefs.setUpgradePause(System.currentTimeMillis() + UPGRADE_PAUSE_MS, result.message)
                refreshSessionState()
                result
            }
            is CallerIdOtpVerifyResult.Failure -> result
        }
    }

    fun findCachedSync(rawHandle: String?): CallerIdEntry? {
        if (!CALLER_ID_FEATURE_ENABLED) return null
        if (rawHandle.isNullOrBlank()) return null
        val index = cacheIndex.value
        if (index.isEmpty()) return null
        val keys = CallerIdUtils.lookupCandidateKeys(rawHandle, prefs.getCountryIso())
        for (key in keys) {
            index[key]?.let { return it }
        }
        return null
    }

    /**
     * Checks both Android device Contacts and app-local Room contacts so saved contacts
     * never trigger external Caller ID network lookups.
     */
    suspend fun isSavedContact(rawHandle: String?): Boolean {
        if (rawHandle.isNullOrBlank()) return false
        if (!CallerIdUtils.lookupDeviceContactName(appContext, rawHandle).isNullOrBlank()) {
            return true
        }
        val iso = prefs.getCountryIso()
        val targetKeys = CallerIdUtils.lookupCandidateKeys(rawHandle, iso).toSet()
        if (targetKeys.isEmpty()) return false
        val localContacts = runCatching { localContactDao.getAllContactsOnce() }.getOrDefault(emptyList())
        return localContacts.any { contact ->
            CallerIdUtils.lookupCandidateKeys(contact.phoneNumber, iso).any { it in targetKeys }
        }
    }

    /**
     * Resolves a number from Room cache first using a 7-day freshness TTL.
     * - Fresh cached entry (< 7 days) and ![forceRefresh] -> returns immediately from cache.
     * - Stale cached entry (>= 7 days) -> attempts a live Truecaller refresh; if offline or rate-limited,
     *   gracefully falls back to the existing cached entry so names never disappear.
     * - Deduplicates concurrent network requests for the same canonical number.
     */
    suspend fun lookupWithCache(
        rawHandle: String,
        forceRefresh: Boolean = false,
        fastScreeningBudget: Boolean = false,
        nowMs: Long = System.currentTimeMillis()
    ): CallerIdLookupResult {
        val iso = prefs.getCountryIso()
        val candidates = CallerIdUtils.lookupCandidateKeys(rawHandle, iso)
        val primaryKey = candidates.firstOrNull()
            ?: return CallerIdLookupResult.Error("Enter a valid phone number.")

        val existingCached = findCachedSync(rawHandle) ?: if (candidates.isNotEmpty()) {
            runCatching { dao.getByAnyKey(candidates) }.getOrNull()?.let { CallerIdEntry.fromEntity(it) }
        } else {
            null
        }

        if (!forceRefresh && existingCached != null && existingCached.isFresh(nowMs)) {
            return CallerIdLookupResult.Success(existingCached, fromCache = true)
        }

        if (!prefs.isLoggedIn()) {
            if (!forceRefresh && existingCached != null) {
                return CallerIdLookupResult.Success(existingCached, fromCache = true)
            }
            return CallerIdLookupResult.Error("Sign in to Caller ID with OTP first.")
        }
        if (!CallerIdUtils.isLookupablePhoneNumber(rawHandle)) {
            return CallerIdLookupResult.Error("Enter a valid phone number (7–15 digits).")
        }
        if (!forceRefresh && nowMs < prefs.getUpgradePauseUntilMs()) {
            if (existingCached != null) {
                return CallerIdLookupResult.Success(existingCached, fromCache = true)
            }
            val msg = prefs.getUpgradePauseMessage().ifBlank {
                "Client version needs an update (HTTP 426). Your session is safe and lookups are paused."
            }
            return CallerIdLookupResult.UpgradeRequired(msg)
        }
        if (!forceRefresh && nowMs < rateLimitUntilMs) {
            if (existingCached != null) {
                return CallerIdLookupResult.Success(existingCached, fromCache = true)
            }
            return CallerIdLookupResult.Error("Lookup temporarily paused due to rate limit.")
        }

        val (deferred, isOwner) = inFlightMutex.withLock {
            val existing = inFlightLookups[primaryKey]
            if (existing != null) {
                existing to false
            } else {
                val created = CompletableDeferred<CallerIdLookupResult>()
                inFlightLookups[primaryKey] = created
                created to true
            }
        }

        if (!isOwner) {
            return deferred.await()
        }

        val result = try {
            when (
                val apiRes = apiClient.lookupNumber(
                    rawHandle = rawHandle,
                    apiKey = prefs.getApiKey(),
                    countryIso = iso,
                    fastScreeningBudget = fastScreeningBudget,
                    clientConfig = prefs.getClientConfig()
                )
            ) {
                is CallerIdApiLookupResult.Success -> {
                    negativeSessionCacheMs.remove(primaryKey)
                    if (prefs.getUpgradePauseUntilMs() > 0L) {
                        prefs.clearUpgradePause()
                        refreshSessionState()
                    }
                    dao.upsert(apiRes.entry.toEntity())
                    CallerIdLookupResult.Success(apiRes.entry, fromCache = false)
                }
                is CallerIdApiLookupResult.NotFound -> {
                    negativeSessionCacheMs[primaryKey] = System.currentTimeMillis()
                    if (!forceRefresh && existingCached != null) {
                        CallerIdLookupResult.Success(existingCached, fromCache = true)
                    } else {
                        CallerIdLookupResult.NotFound(apiRes.message)
                    }
                }
                is CallerIdApiLookupResult.Unauthorized -> {
                    // Clear dead session while keeping the stable deviceId and version overrides intact.
                    prefs.clearSession()
                    refreshSessionState()
                    if (!forceRefresh && existingCached != null) {
                        CallerIdLookupResult.Success(existingCached, fromCache = true)
                    } else {
                        CallerIdLookupResult.Error(apiRes.message)
                    }
                }
                is CallerIdApiLookupResult.RateLimited -> {
                    rateLimitUntilMs = System.currentTimeMillis() + RATE_LIMIT_COOLDOWN_MS
                    if (!forceRefresh && existingCached != null) {
                        CallerIdLookupResult.Success(existingCached, fromCache = true)
                    } else {
                        CallerIdLookupResult.Error(apiRes.message)
                    }
                }
                is CallerIdApiLookupResult.UpgradeRequired -> {
                    // Keep the active session intact and pause lookups so callers don't hammer 426.
                    prefs.setUpgradePause(System.currentTimeMillis() + UPGRADE_PAUSE_MS, apiRes.message)
                    refreshSessionState()
                    if (!forceRefresh && existingCached != null) {
                        CallerIdLookupResult.Success(existingCached, fromCache = true)
                    } else {
                        CallerIdLookupResult.UpgradeRequired(apiRes.message)
                    }
                }
                is CallerIdApiLookupResult.Failure -> {
                    // Do not poison negative cache on transient network/server errors.
                    if (!forceRefresh && existingCached != null) {
                        CallerIdLookupResult.Success(existingCached, fromCache = true)
                    } else {
                        CallerIdLookupResult.Error(apiRes.message)
                    }
                }
            }
        } catch (ce: CancellationException) {
            if (!deferred.isCompleted) {
                deferred.complete(CallerIdLookupResult.Error("Lookup cancelled."))
            }
            throw ce
        } catch (t: Throwable) {
            CallerIdLookupResult.Error(t.message ?: "Lookup failed.")
        } finally {
            inFlightMutex.withLock {
                inFlightLookups.remove(primaryKey)
            }
        }

        if (!deferred.isCompleted) {
            deferred.complete(result)
        }
        return result
    }

    fun isRecentlyAttemptedInSession(rawHandle: String): Boolean {
        if (rawHandle.isBlank()) return false
        val key = CallerIdUtils.canonicalKey(rawHandle, prefs.getCountryIso())
        val lastAttempt = negativeSessionCacheMs[key] ?: return false
        return (System.currentTimeMillis() - lastAttempt) < NEGATIVE_CACHE_TTL_MS
    }

    fun isFreshlyCachedSync(rawHandle: String?, nowMs: Long = System.currentTimeMillis()): Boolean {
        val cached = findCachedSync(rawHandle) ?: return false
        return cached.isFresh(nowMs)
    }

    /**
     * Universal live call lookup used across incoming & outgoing SIM and SIP calls for ALL numbers
     * (both saved Contacts and unsaved callers).
     * - Returns immediately from Room cache when fresh (< 7 days).
     * - Automatically refreshes entries older than 7 days (stale-while-revalidate), preserving
     *   cached names if offline or rate-limited.
     */
    suspend fun lookupForCall(
        rawHandle: String,
        fastScreeningBudget: Boolean = false,
        skipSavedContacts: Boolean = false,
        nowMs: Long = System.currentTimeMillis()
    ): CallerIdEntry? {
        if (!CALLER_ID_FEATURE_ENABLED) return null
        if (!CallerIdUtils.isLookupablePhoneNumber(rawHandle)) return null
        if (skipSavedContacts && isSavedContact(rawHandle)) return null

        val cached = findCachedSync(rawHandle) ?: run {
            val candidates = CallerIdUtils.lookupCandidateKeys(rawHandle, prefs.getCountryIso())
            if (candidates.isNotEmpty()) {
                runCatching { dao.getByAnyKey(candidates) }.getOrNull()?.let { CallerIdEntry.fromEntity(it) }
            } else {
                null
            }
        }

        if (cached != null && cached.isFresh(nowMs)) {
            return cached
        }

        if (!prefs.isAutoLookupEnabled() || !prefs.isLoggedIn()) return cached
        if (nowMs < prefs.getUpgradePauseUntilMs()) return cached
        if (nowMs < rateLimitUntilMs) return cached
        if (cached == null && isRecentlyAttemptedInSession(rawHandle)) return null

        return when (
            val res = lookupWithCache(
                rawHandle = rawHandle,
                forceRefresh = cached != null,
                fastScreeningBudget = fastScreeningBudget,
                nowMs = nowMs
            )
        ) {
            is CallerIdLookupResult.Success -> res.entry
            else -> cached
        }
    }

    /**
     * Backward-compatible entry point delegating to [lookupForCall] for all numbers (saved and unsaved).
     */
    suspend fun lookupIfUnknownForCall(
        rawHandle: String,
        fastScreeningBudget: Boolean = false
    ): CallerIdEntry? = lookupForCall(
        rawHandle = rawHandle,
        fastScreeningBudget = fastScreeningBudget,
        skipSavedContacts = false
    )

    suspend fun upsertEntryForTestOrManual(entry: CallerIdEntry) {
        dao.upsert(entry.toEntity())
    }

    suspend fun deleteCachedEntry(normalizedKey: String) {
        dao.deleteByKey(normalizedKey)
    }

    suspend fun clearCache() {
        negativeSessionCacheMs.clear()
        dao.clearAll()
    }

    sealed interface CallerIdLookupResult {
        data class Success(val entry: CallerIdEntry, val fromCache: Boolean) : CallerIdLookupResult
        data class NotFound(val message: String) : CallerIdLookupResult
        data class UpgradeRequired(val message: String) : CallerIdLookupResult
        data class Error(val message: String) : CallerIdLookupResult
    }

    companion object {
        private const val NEGATIVE_CACHE_TTL_MS = 10 * 60 * 1000L
        private const val RATE_LIMIT_COOLDOWN_MS = 5 * 60 * 1000L
        private const val UPGRADE_PAUSE_MS = 30 * 60 * 1000L
        private const val OTP_COOLDOWN_MS = 60 * 1000L
        private const val OTP_BLOCK_COOLDOWN_MS = 5 * 60 * 1000L

        @Volatile
        private var INSTANCE: CallerIdRepository? = null

        fun getInstance(context: Context): CallerIdRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: run {
                    val appCtx = context.applicationContext
                    val db = AppDatabase.getInstance(appCtx)
                    CallerIdRepository(
                        appContext = appCtx,
                        dao = db.callerIdCacheDao(),
                        localContactDao = db.localContactDao(),
                        prefs = CallerIdPrefs(appCtx),
                        apiClient = CallerIdApiClient(appCtx)
                    ).also { INSTANCE = it }
                }
            }
        }

        internal fun resolveCallerDisplay(
            savedContactName: String?,
            cachedEntry: CallerIdEntry?,
            locallyMarkedSpam: Boolean
        ): ResolvedCallerDisplay? {
            val saved = savedContactName?.trim().orEmpty()
            if (saved.isNotEmpty()) {
                return ResolvedCallerDisplay(
                    name = saved,
                    isFromCallerId = false,
                    callerIdName = cachedEntry?.callerName.orEmpty(),
                    isSpam = locallyMarkedSpam,
                    spamScore = if (locallyMarkedSpam) 1 else 0,
                    imageUrl = cachedEntry?.imageUrl.orEmpty(),
                    address = cachedEntry?.address.orEmpty()
                )
            }
            if (cachedEntry != null) {
                return ResolvedCallerDisplay(
                    name = cachedEntry.callerName,
                    isFromCallerId = true,
                    callerIdName = cachedEntry.callerName,
                    isSpam = cachedEntry.isSpam || locallyMarkedSpam,
                    spamScore = cachedEntry.spamScore,
                    spamType = cachedEntry.spamType,
                    imageUrl = cachedEntry.imageUrl,
                    address = cachedEntry.address
                )
            }
            if (locallyMarkedSpam) {
                return ResolvedCallerDisplay(
                    name = "Suspected Spam",
                    isFromCallerId = false,
                    isSpam = true,
                    spamScore = 1,
                    spamType = "Marked spam"
                )
            }
            return null
        }

        internal fun selectHandlesForPrefetch(
            visibleHandles: List<String>,
            countryIso: String,
            isLoggedIn: Boolean,
            autoLookupEnabled: Boolean,
            includeSavedContacts: Boolean,
            isContact: (String) -> Boolean,
            isFreshlyCached: (String) -> Boolean,
            isRecentlyAttempted: (String) -> Boolean
        ): List<String> {
            if (!isLoggedIn || !autoLookupEnabled || visibleHandles.isEmpty()) return emptyList()
            val seenCanonicalKeys = LinkedHashSet<String>(visibleHandles.size)
            val result = ArrayList<String>(visibleHandles.size)
            for (handle in visibleHandles) {
                if (!CallerIdUtils.isLookupablePhoneNumber(handle)) continue
                val canonical = CallerIdUtils.canonicalKey(handle, countryIso)
                if (!seenCanonicalKeys.add(canonical)) continue
                if (!includeSavedContacts && isContact(handle)) continue
                if (isFreshlyCached(handle)) continue
                if (isRecentlyAttempted(handle)) continue
                result.add(handle)
            }
            return result
        }

        internal fun selectUnknownHandlesForPrefetch(
            visibleHandles: List<String>,
            countryIso: String,
            isLoggedIn: Boolean,
            autoLookupEnabled: Boolean,
            isContact: (String) -> Boolean,
            isCached: (String) -> Boolean,
            isRecentlyAttempted: (String) -> Boolean
        ): List<String> = selectHandlesForPrefetch(
            visibleHandles = visibleHandles,
            countryIso = countryIso,
            isLoggedIn = isLoggedIn,
            autoLookupEnabled = autoLookupEnabled,
            includeSavedContacts = false,
            isContact = isContact,
            isFreshlyCached = isCached,
            isRecentlyAttempted = isRecentlyAttempted
        )

        internal fun buildCacheIndex(
            entries: List<CallerIdEntry>,
            defaultRegionIso: String
        ): Map<String, CallerIdEntry> {
            val map = LinkedHashMap<String, CallerIdEntry>(entries.size * 4)
            for (entry in entries) {
                map.putIfAbsent(entry.normalizedKey, entry)
                val keys = CallerIdUtils.lookupCandidateKeys(entry.displayNumber, defaultRegionIso)
                for (k in keys) {
                    map.putIfAbsent(k, entry)
                }
            }
            return map
        }
    }
}
