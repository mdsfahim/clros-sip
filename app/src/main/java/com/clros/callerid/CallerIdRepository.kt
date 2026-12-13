package com.clros.callerid

import android.content.Context
import com.clros.data.local.AppDatabase
import com.clros.data.local.CallerIdCacheDao
import com.clros.data.local.LocalContactDao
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

    suspend fun requestOtp(rawPhoneInput: String, iso: String, dialingCode: Int): CallerIdOtpSendResult {
        val normalized = CallerIdUtils.normalizeNumberForOtp(rawPhoneInput)
        if (normalized.length !in 7..13) {
            return CallerIdOtpSendResult.Failure("Enter a valid phone number.")
        }
        prefs.saveCountryIso(iso)
        prefs.saveDialingCode(dialingCode)
        prefs.saveNumber(normalized)
        refreshSessionState()

        return when (val result = apiClient.requestOtp(normalized, dialingCode, iso)) {
            is CallerIdOtpSendResult.Sent -> {
                prefs.saveOtpRequestId(result.requestId)
                refreshSessionState()
                result
            }
            is CallerIdOtpSendResult.AlreadyLoggedIn -> {
                prefs.saveApiKey(result.installationId)
                negativeSessionCacheMs.clear()
                rateLimitUntilMs = 0L
                refreshSessionState()
                result
            }
            is CallerIdOtpSendResult.Failure -> result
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

        return when (val result = apiClient.verifyOtp(otp, requestId, number, dialingCode, iso)) {
            is CallerIdOtpVerifyResult.Verified -> {
                prefs.saveApiKey(result.installationId)
                negativeSessionCacheMs.clear()
                rateLimitUntilMs = 0L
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
     * Resolves a number from Room cache first; only queries API if missing (or [forceRefresh] is true),
     * deduplicating concurrent requests for the same canonical number.
     */
    suspend fun lookupWithCache(
        rawHandle: String,
        forceRefresh: Boolean = false,
        fastScreeningBudget: Boolean = false
    ): CallerIdLookupResult {
        val iso = prefs.getCountryIso()
        val candidates = CallerIdUtils.lookupCandidateKeys(rawHandle, iso)
        val primaryKey = candidates.firstOrNull()
            ?: return CallerIdLookupResult.Error("Enter a valid phone number.")

        if (!forceRefresh) {
            findCachedSync(rawHandle)?.let {
                return CallerIdLookupResult.Success(it, fromCache = true)
            }
            if (candidates.isNotEmpty()) {
                runCatching { dao.getByAnyKey(candidates) }.getOrNull()?.let {
                    return CallerIdLookupResult.Success(CallerIdEntry.fromEntity(it), fromCache = true)
                }
            }
        }

        if (!prefs.isLoggedIn()) {
            return CallerIdLookupResult.Error("Sign in to Caller ID with OTP first.")
        }
        if (!CallerIdUtils.isLookupablePhoneNumber(rawHandle)) {
            return CallerIdLookupResult.Error("Enter a valid phone number (7–15 digits).")
        }
        if (!forceRefresh && System.currentTimeMillis() < rateLimitUntilMs) {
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
                    fastScreeningBudget = fastScreeningBudget
                )
            ) {
                is CallerIdApiLookupResult.Success -> {
                    negativeSessionCacheMs.remove(primaryKey)
                    dao.upsert(apiRes.entry.toEntity())
                    CallerIdLookupResult.Success(apiRes.entry, fromCache = false)
                }
                is CallerIdApiLookupResult.NotFound -> {
                    negativeSessionCacheMs[primaryKey] = System.currentTimeMillis()
                    CallerIdLookupResult.NotFound(apiRes.message)
                }
                is CallerIdApiLookupResult.Unauthorized -> {
                    prefs.saveApiKey("")
                    refreshSessionState()
                    CallerIdLookupResult.Error(apiRes.message)
                }
                is CallerIdApiLookupResult.RateLimited -> {
                    rateLimitUntilMs = System.currentTimeMillis() + RATE_LIMIT_COOLDOWN_MS
                    CallerIdLookupResult.Error(apiRes.message)
                }
                is CallerIdApiLookupResult.Failure -> {
                    negativeSessionCacheMs[primaryKey] = System.currentTimeMillis()
                    CallerIdLookupResult.Error(apiRes.message)
                }
            }
        } finally {
            inFlightMutex.withLock {
                inFlightLookups.remove(primaryKey)
            }
        }

        deferred.complete(result)
        return result
    }

    fun isRecentlyAttemptedInSession(rawHandle: String): Boolean {
        if (rawHandle.isBlank()) return false
        val key = CallerIdUtils.canonicalKey(rawHandle, prefs.getCountryIso())
        val lastAttempt = negativeSessionCacheMs[key] ?: return false
        return (System.currentTimeMillis() - lastAttempt) < NEGATIVE_CACHE_TTL_MS
    }

    /**
     * Used during live incoming/outgoing calls, CallScreeningService, and visible history prefetch.
     * Skips saved contacts, disabled auto-lookup, logged-out state, and recently attempted numbers.
     */
    suspend fun lookupIfUnknownForCall(
        rawHandle: String,
        fastScreeningBudget: Boolean = false
    ): CallerIdEntry? {
        if (!CALLER_ID_FEATURE_ENABLED) return null
        if (!CallerIdUtils.isLookupablePhoneNumber(rawHandle)) return null
        if (isSavedContact(rawHandle)) return null

        findCachedSync(rawHandle)?.let { return it }

        val candidates = CallerIdUtils.lookupCandidateKeys(rawHandle, prefs.getCountryIso())
        if (candidates.isNotEmpty()) {
            runCatching { dao.getByAnyKey(candidates) }.getOrNull()?.let {
                return CallerIdEntry.fromEntity(it)
            }
        }

        if (!prefs.isAutoLookupEnabled() || !prefs.isLoggedIn()) return null
        if (System.currentTimeMillis() < rateLimitUntilMs) return null
        if (isRecentlyAttemptedInSession(rawHandle)) return null

        return when (
            val res = lookupWithCache(
                rawHandle = rawHandle,
                forceRefresh = false,
                fastScreeningBudget = fastScreeningBudget
            )
        ) {
            is CallerIdLookupResult.Success -> res.entry
            else -> null
        }
    }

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
        data class Error(val message: String) : CallerIdLookupResult
    }

    companion object {
        private const val NEGATIVE_CACHE_TTL_MS = 10 * 60 * 1000L
        private const val RATE_LIMIT_COOLDOWN_MS = 5 * 60 * 1000L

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
                    isSpam = locallyMarkedSpam,
                    spamScore = if (locallyMarkedSpam) 1 else 0
                )
            }
            if (cachedEntry != null) {
                return ResolvedCallerDisplay(
                    name = cachedEntry.callerName,
                    isFromCallerId = true,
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

        internal fun selectUnknownHandlesForPrefetch(
            visibleHandles: List<String>,
            countryIso: String,
            isLoggedIn: Boolean,
            autoLookupEnabled: Boolean,
            isContact: (String) -> Boolean,
            isCached: (String) -> Boolean,
            isRecentlyAttempted: (String) -> Boolean
        ): List<String> {
            if (!isLoggedIn || !autoLookupEnabled || visibleHandles.isEmpty()) return emptyList()
            val seenCanonicalKeys = LinkedHashSet<String>(visibleHandles.size)
            val result = ArrayList<String>(visibleHandles.size)
            for (handle in visibleHandles) {
                if (!CallerIdUtils.isLookupablePhoneNumber(handle)) continue
                val canonical = CallerIdUtils.canonicalKey(handle, countryIso)
                if (!seenCanonicalKeys.add(canonical)) continue
                if (isContact(handle)) continue
                if (isCached(handle)) continue
                if (isRecentlyAttempted(handle)) continue
                result.add(handle)
            }
            return result
        }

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
