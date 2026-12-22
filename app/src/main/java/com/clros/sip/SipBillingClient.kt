package com.clros.sip

import com.clros.data.BangladeshNumberUtils
import com.clros.data.local.CallDirection
import com.clros.security.SecureLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.EOFException
import java.io.IOException
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import java.net.UnknownHostException
import java.nio.charset.StandardCharsets
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLException
import javax.net.ssl.SSLHandshakeException
import kotlin.math.abs

/**
 * Supported official billing portals for SIP balance lookup and CDR call log import.
 * Network traffic is strictly allowlisted to these two HTTPS hosts only.
 */
enum class SipBillingProvider(
    val id: String,
    val displayName: String,
    val baseUrl: String,
    val allowedHost: String,
    val fallbackBaseUrls: List<String> = emptyList(),
    val allowedHosts: Set<String> = setOf(allowedHost)
) {
    AMARIP(
        id = "amarip",
        displayName = "BanglaCall / AmarIP",
        baseUrl = "https://billing.amarip.net",
        allowedHost = "billing.amarip.net",
        fallbackBaseUrls = listOf("https://sip.amarip.net"),
        allowedHosts = setOf("billing.amarip.net", "sip.amarip.net")
    ),
    WEBLINK(
        id = "weblink",
        displayName = "Weblink",
        baseUrl = "https://billing.webvoice.net",
        allowedHost = "billing.webvoice.net",
        fallbackBaseUrls = emptyList(),
        allowedHosts = setOf("billing.webvoice.net")
    );

    val allBaseUrls: List<String>
        get() = listOf(baseUrl) + fallbackBaseUrls
}

enum class SipBalanceTier {
    CRITICAL_RED,
    LOW_YELLOW,
    NORMAL
}

/**
 * Per-account user consent state for showing SIP account balance:
 * - [UNASKED]: Show the top "Show SIP balance?" Yes/No prompt banner and `"Balance"` pill.
 * - [ENABLED]: User tapped Yes (AmarIP/Weblink checks balance; other SIPs show Unavailable + Support).
 * - [DECLINED]: User tapped No (no balance network calls; pill displays `"Balance"` and re-asks on tap).
 */
enum class SipBalanceConsent {
    UNASKED,
    ENABLED,
    DECLINED;

    companion object {
        fun fromStoredOrDefault(raw: String?): SipBalanceConsent {
            if (raw.isNullOrBlank()) return UNASKED
            return entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: UNASKED
        }
    }
}

data class SipCdrEntry(
    val id: Long,
    val callUuid: String,
    val callerNumber: String,
    val calleeNumber: String,
    val status: String,
    val sipStatusCode: Int,
    val hangupCause: String,
    val startTimeRaw: String,
    val timestampMillis: Long,
    val durationSeconds: Int,
    val billableDuration: Int,
    val callCost: Double,
    val ratePerMinute: Double
)

data class CdrCallLogDraft(
    val cdrUuid: String,
    val number: String,
    val direction: CallDirection,
    val durationSeconds: Int,
    val statusLabel: String,
    val timestampMillis: Long,
    val accountSlot: Int
)

data class CachedBillingSnapshot(
    val balance: Double,
    val syncedAtMillis: Long
)

/**
 * Visual and interactive status for an account inside Call Log Importer after daily diff evaluation.
 */
enum class SipCdrImporterStatus {
    UNSUPPORTED,
    COOLDOWN_UNAVAILABLE,
    CHECKING,
    IMPORT_AVAILABLE,
    ALL_UP_TO_DATE,
    AUTH_REQUIRED,
    CHECK_FAILED
}

data class SipAccountBillingUiState(
    val accountId: String,
    val accountLabel: String,
    val username: String,
    val accountSlot: Int,
    val provider: SipBillingProvider? = null,
    val balanceConsent: SipBalanceConsent = SipBalanceConsent.UNASKED,
    val balance: Double? = null,
    val lastSyncedAtMillis: Long = 0L,
    val isLoading: Boolean = false,
    val hasError: Boolean = false,
    val errorMessage: String? = null,
    val failedRetryCount: Int = 0,
    val errorBannerDismissed: Boolean = false,
    val unsupportedNoticeDismissed: Boolean = false,
    val hasCustomPassword: Boolean = false,
    val lastCheckSucceeded: Boolean = false,
    val pendingCdrEntries: List<SipCdrEntry> = emptyList(),
    val cdrBannerDismissed: Boolean = false,
    val lastCdrImportAtMillis: Long = 0L,
    val lastCdrCheckAtMillis: Long = 0L,
    val isCheckingCdrDiff: Boolean = false,
    val cachedUnmatchedCdrDrafts: List<CdrCallLogDraft> = emptyList(),
    val cdrCheckAuthRequired: Boolean = false,
    val cdrCheckFailed: Boolean = false
) {
    val isSupported: Boolean
        get() = provider != null

    val isBalanceOptedIn: Boolean
        get() = balanceConsent == SipBalanceConsent.ENABLED

    val canRetry: Boolean
        get() = failedRetryCount < SipBillingClient.MAX_BALANCE_RETRIES

    fun isCdrImportAvailableNow(nowMillis: Long = System.currentTimeMillis()): Boolean {
        return SipBillingClient.canImportCdrToday(
            isSupported = isSupported,
            lastImportAtMillis = lastCdrImportAtMillis,
            nowMillis = nowMillis
        )
    }

    fun resolveImporterStatus(nowMillis: Long = System.currentTimeMillis()): SipCdrImporterStatus {
        return SipBillingClient.resolveCdrImporterStatus(
            isSupported = isSupported,
            isChecking = isCheckingCdrDiff,
            lastImportAtMillis = lastCdrImportAtMillis,
            lastCheckAtMillis = lastCdrCheckAtMillis,
            unmatchedCdrCount = cachedUnmatchedCdrDrafts.size,
            authRequired = cdrCheckAuthRequired,
            checkFailed = cdrCheckFailed,
            nowMillis = nowMillis
        )
    }
}

sealed class SipBillingFetchResult {
    data class Success(
        val balance: Double,
        val token: String,
        val cdrEntries: List<SipCdrEntry>
    ) : SipBillingFetchResult()

    data class Failure(
        val reason: String,
        val isAuthError: Boolean = false,
        val isRateLimited: Boolean = false
    ) : SipBillingFetchResult()
}

/**
 * Persisted per-account safety state for automatic BanglaCall & Weblink offline missed-call checks.
 * Prevents rapid retries, caps daily server checks, backs off on transient failures, and pauses
 * automatically on auth rejection or HTTP 429 rate-limit responses until recovery.
 */
data class OfflineMissedCheckSafetyState(
    val lastCheckAtMillis: Long = 0L,
    val dailyWindowStartMillis: Long = 0L,
    val dailyCheckCount: Int = 0,
    val consecutiveFailures: Int = 0,
    val backoffUntilMillis: Long = 0L,
    val pausedUntilRecovery: Boolean = false,
    val pauseReason: String = ""
)

enum class OfflineMissedCheckDecision {
    ALLOWED,
    INVALID_OFFLINE_TIMESTAMP,
    OFFLINE_TOO_BRIEF,
    PAUSED_FOR_ACCOUNT_SAFETY,
    COOLDOWN_ACTIVE,
    BACKOFF_ACTIVE,
    DAILY_CAP_REACHED
}

enum class OfflineMissedAccountStatusTone {
    READY,
    ATTENTION,
    MUTED
}

/**
 * Plain-language UI row representing whether automatic offline missed-call checks can run
 * for a configured SIP account. Intentionally avoids HTTP or server error codes.
 */
data class OfflineMissedAccountStatusRow(
    val accountId: String,
    val accountLabel: String,
    val providerName: String,
    val isSupportedProvider: Boolean,
    val isBalanceEnabled: Boolean,
    val statusLabel: String,
    val detailText: String,
    val tone: OfflineMissedAccountStatusTone,
    val canResume: Boolean
)

/**
 * Pure-Kotlin HTTPS client for BanglaCall / AmarIP and Weblink billing portals.
 *
 * Security invariants:
 * - Enforces HTTPS-only connections to the two strictly allowlisted hosts.
 * - Disables HTTP redirects to prevent credential or Bearer token forwarding.
 * - Never logs usernames, passwords, tokens, or raw API responses.
 */
object SipBillingClient {

    private const val TAG = "SipBillingClient"
    const val TELEGRAM_SUPPORT_URL = "https://t.me/Fahim_Dev"
    const val BALANCE_COOLDOWN_MS = 45L * 60L * 1000L // 45 minutes (within 30-60 min policy)
    const val MANUAL_CDR_IMPORT_COOLDOWN_MS = 24L * 60L * 60L * 1000L // 1 import per 24 hours per account
    const val DAILY_CDR_CHECK_COOLDOWN_MS = 24L * 60L * 60L * 1000L // 1 server diff check per 24 hours per account
    const val OFFLINE_MIN_DURATION_MS = 30L * 1000L // Legacy default floor constant
    const val OFFLINE_MISSED_CHECK_COOLDOWN_MS = 10L * 60L * 1000L // Default 10-minute cooldown
    const val DEFAULT_OFFLINE_MISSED_CHECK_ENABLED = true
    const val DEFAULT_OFFLINE_MISSED_CHECK_MINUTES = 10
    val OFFLINE_MISSED_CHECK_MINUTE_OPTIONS: List<Int> = listOf(5, 10, 20)
    const val OFFLINE_MISSED_SETTLE_DELAY_MS = 5_000L // Wait 5s after SIP REGISTERED before contacting portal
    const val OFFLINE_MISSED_MULTI_ACCOUNT_STAGGER_MS = 3_000L // Sequential delay between multiple accounts
    const val OFFLINE_MISSED_DAILY_WINDOW_MS = 24L * 60L * 60L * 1000L // 24-hour rolling safety cap window
    const val OFFLINE_MISSED_MAX_DAILY_CHECKS = 12 // Max 12 automatic offline checks per account per 24h

    fun normalizeOfflineMissedCheckMinutes(rawMinutes: Int): Int {
        return if (rawMinutes in OFFLINE_MISSED_CHECK_MINUTE_OPTIONS) {
            rawMinutes
        } else {
            DEFAULT_OFFLINE_MISSED_CHECK_MINUTES
        }
    }

    fun offlineMissedCheckIntervalMs(minutes: Int): Long {
        return normalizeOfflineMissedCheckMinutes(minutes) * 60L * 1000L
    }

    /**
     * Resolves a user-friendly status row for the Missed calls settings screen without exposing
     * HTTP numbers or technical error codes.
     */
    fun resolveOfflineMissedAccountStatus(
        accountId: String,
        accountLabel: String,
        provider: SipBillingProvider?,
        isBalanceEnabled: Boolean,
        checkerEnabled: Boolean,
        safetyState: OfflineMissedCheckSafetyState,
        nowMillis: Long,
        dailyWindowMs: Long = OFFLINE_MISSED_DAILY_WINDOW_MS,
        maxDailyChecks: Int = OFFLINE_MISSED_MAX_DAILY_CHECKS
    ): OfflineMissedAccountStatusRow {
        val providerLabel = when (provider) {
            SipBillingProvider.AMARIP -> "AmarIP / BanglaCall"
            SipBillingProvider.WEBLINK -> "Weblink"
            null -> ""
        }
        if (provider == null) {
            return OfflineMissedAccountStatusRow(
                accountId = accountId,
                accountLabel = accountLabel,
                providerName = providerLabel,
                isSupportedProvider = false,
                isBalanceEnabled = isBalanceEnabled,
                statusLabel = "Not supported",
                detailText = "Currently only AmarIP / BanglaCall and Weblink accounts are supported.",
                tone = OfflineMissedAccountStatusTone.MUTED,
                canResume = false
            )
        }
        if (!checkerEnabled) {
            return OfflineMissedAccountStatusRow(
                accountId = accountId,
                accountLabel = accountLabel,
                providerName = providerLabel,
                isSupportedProvider = true,
                isBalanceEnabled = isBalanceEnabled,
                statusLabel = "Off",
                detailText = "Turn on the missed call checker above to check this account after reconnecting.",
                tone = OfflineMissedAccountStatusTone.MUTED,
                canResume = false
            )
        }
        if (!isBalanceEnabled) {
            return OfflineMissedAccountStatusRow(
                accountId = accountId,
                accountLabel = accountLabel,
                providerName = providerLabel,
                isSupportedProvider = true,
                isBalanceEnabled = false,
                statusLabel = "Balance check off",
                detailText = "Turn on Balance check for this account (add your web portal password if different from your SIP password) to enable checks.",
                tone = OfflineMissedAccountStatusTone.ATTENTION,
                canResume = false
            )
        }
        if (safetyState.pausedUntilRecovery) {
            val detail = if (safetyState.pauseReason == "rate_limited") {
                "Your provider asked the app to slow down. Wait a little, then tap Resume."
            } else {
                "Could not sign in to your web portal. Check your web password in balance settings, then tap Resume."
            }
            return OfflineMissedAccountStatusRow(
                accountId = accountId,
                accountLabel = accountLabel,
                providerName = providerLabel,
                isSupportedProvider = true,
                isBalanceEnabled = true,
                statusLabel = "Paused",
                detailText = detail,
                tone = OfflineMissedAccountStatusTone.ATTENTION,
                canResume = true
            )
        }
        if (safetyState.backoffUntilMillis > nowMillis) {
            return OfflineMissedAccountStatusRow(
                accountId = accountId,
                accountLabel = accountLabel,
                providerName = providerLabel,
                isSupportedProvider = true,
                isBalanceEnabled = true,
                statusLabel = "Resting",
                detailText = "Waiting briefly after a connection problem before checking again.",
                tone = OfflineMissedAccountStatusTone.ATTENTION,
                canResume = true
            )
        }
        val inActiveDailyWindow = safetyState.dailyWindowStartMillis > 0L &&
            (nowMillis - safetyState.dailyWindowStartMillis) in 0L until dailyWindowMs
        val checksToday = if (inActiveDailyWindow) safetyState.dailyCheckCount.coerceAtLeast(0) else 0
        if (checksToday >= maxDailyChecks) {
            return OfflineMissedAccountStatusRow(
                accountId = accountId,
                accountLabel = accountLabel,
                providerName = providerLabel,
                isSupportedProvider = true,
                isBalanceEnabled = true,
                statusLabel = "Daily limit reached",
                detailText = "Used $maxDailyChecks of $maxDailyChecks checks today. Automatic checks resume tomorrow.",
                tone = OfflineMissedAccountStatusTone.MUTED,
                canResume = false
            )
        }
        val readyDetail = if (checksToday == 0) {
            "Ready to check after your line stays offline. No checks used today."
        } else {
            "$checksToday of $maxDailyChecks checks used today."
        }
        return OfflineMissedAccountStatusRow(
            accountId = accountId,
            accountLabel = accountLabel,
            providerName = providerLabel,
            isSupportedProvider = true,
            isBalanceEnabled = true,
            statusLabel = "Ready",
            detailText = readyDetail,
            tone = OfflineMissedAccountStatusTone.READY,
            canResume = false
        )
    }
    const val OFFLINE_MISSED_BASE_BACKOFF_MS = 20L * 60L * 1000L // 20m -> 40m -> 80m -> 160m -> 4h max
    const val OFFLINE_MISSED_MAX_BACKOFF_MS = 4L * 60L * 60L * 1000L
    const val MAX_BALANCE_RETRIES = 2
    const val LOW_BALANCE_YELLOW_THRESHOLD = 20.0
    const val CRITICAL_BALANCE_RED_THRESHOLD = 10.0

    private const val COOKIE_TOKEN_PREFIX = "cookie:"

    private val OFFLINE_MISSED_HANGUP_CAUSES = setOf(
        "switch_not acceptable here",
        "switch_not_acceptable_here",
        "not acceptable here",
        "local_offline_announce_cancelled",
        "local_target_unknown"
    )

    private val MISSED_STATUSES = setOf(
        "no_answer",
        "noanswer",
        "missed",
        "failed",
        "busy",
        "cancel",
        "cancelled",
        "canceled",
        "unanswered"
    )

    private val COMPLETED_STATUSES = setOf(
        "completed",
        "answered",
        "connected",
        "success",
        "ok"
    )

    private val MISSED_SIP_CODES = setOf(408, 480, 486, 487, 488, 500, 502, 503, 504, 600, 603)

    private val RATE_LIMIT_HINT_TOKENS = listOf(
        "too many",
        "rate limit",
        "ratelimit",
        "account locked",
        "temporarily locked",
        "temporarily blocked",
        "temporarily disabled",
        "try again later"
    )

    internal fun isRateLimitResponse(httpCode: Int, serverHint: String?): Boolean {
        if (httpCode == 429 || httpCode == 423) return true
        val normHint = serverHint?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (normHint.isEmpty()) return false
        return RATE_LIMIT_HINT_TOKENS.any { token -> normHint.contains(token) }
    }

    /**
     * Multi-layer account safety gate for automatic BanglaCall & Weblink offline missed-call checks:
     * 1. Account must have been offline for at least [minOfflineMs] (30s anti-flicker).
     * 2. Account must not be paused due to prior auth rejection or rate-limiting.
     * 3. Account must not be inside a transient-failure exponential backoff window.
     * 4. At least [cooldownMs] (10 minutes) must have elapsed since the previous check for this account.
     * 5. Account must be under [maxDailyChecks] (12) checks in the active 24-hour window.
     */
    fun evaluateOfflineMissedCallSafety(
        wentOfflineAtMillis: Long,
        safetyState: OfflineMissedCheckSafetyState,
        nowMillis: Long,
        minOfflineMs: Long = OFFLINE_MIN_DURATION_MS,
        cooldownMs: Long = OFFLINE_MISSED_CHECK_COOLDOWN_MS,
        maxDailyChecks: Int = OFFLINE_MISSED_MAX_DAILY_CHECKS,
        dailyWindowMs: Long = OFFLINE_MISSED_DAILY_WINDOW_MS
    ): OfflineMissedCheckDecision {
        if (wentOfflineAtMillis <= 0L) return OfflineMissedCheckDecision.INVALID_OFFLINE_TIMESTAMP
        val offlineDuration = nowMillis - wentOfflineAtMillis
        if (offlineDuration < minOfflineMs) return OfflineMissedCheckDecision.OFFLINE_TOO_BRIEF
        if (safetyState.pausedUntilRecovery) return OfflineMissedCheckDecision.PAUSED_FOR_ACCOUNT_SAFETY
        if (safetyState.backoffUntilMillis > nowMillis) return OfflineMissedCheckDecision.BACKOFF_ACTIVE
        if (safetyState.lastCheckAtMillis > 0L) {
            val sinceLastCheck = nowMillis - safetyState.lastCheckAtMillis
            if (sinceLastCheck in 0L until cooldownMs) return OfflineMissedCheckDecision.COOLDOWN_ACTIVE
        }
        val inActiveDailyWindow = safetyState.dailyWindowStartMillis > 0L &&
            (nowMillis - safetyState.dailyWindowStartMillis) in 0L until dailyWindowMs
        if (inActiveDailyWindow && safetyState.dailyCheckCount >= maxDailyChecks) {
            return OfflineMissedCheckDecision.DAILY_CAP_REACHED
        }
        return OfflineMissedCheckDecision.ALLOWED
    }

    /**
     * Convenience boolean wrapper over [evaluateOfflineMissedCallSafety].
     */
    fun shouldCheckOfflineMissedCalls(
        wentOfflineAtMillis: Long,
        lastCheckAtMillis: Long,
        nowMillis: Long,
        minOfflineMs: Long = OFFLINE_MIN_DURATION_MS,
        cooldownMs: Long = OFFLINE_MISSED_CHECK_COOLDOWN_MS,
        safetyState: OfflineMissedCheckSafetyState? = null
    ): Boolean {
        val effectiveState = safetyState ?: OfflineMissedCheckSafetyState(lastCheckAtMillis = lastCheckAtMillis)
        return evaluateOfflineMissedCallSafety(
            wentOfflineAtMillis = wentOfflineAtMillis,
            safetyState = effectiveState,
            nowMillis = nowMillis,
            minOfflineMs = minOfflineMs,
            cooldownMs = cooldownMs
        ) == OfflineMissedCheckDecision.ALLOWED
    }

    /**
     * Computes exponential backoff duration for consecutive transient failures:
     * 1 -> 20m, 2 -> 40m, 3 -> 80m, 4 -> 160m, 5+ -> 4h cap.
     */
    fun computeOfflineMissedCheckBackoffMs(consecutiveFailures: Int): Long {
        if (consecutiveFailures <= 0) return 0L
        val shift = (consecutiveFailures - 1).coerceAtMost(4)
        val raw = OFFLINE_MISSED_BASE_BACKOFF_MS * (1L shl shift)
        return raw.coerceAtMost(OFFLINE_MISSED_MAX_BACKOFF_MS)
    }

    /**
     * Records a check attempt immediately BEFORE performing the network request so rapid/flapping
     * reconnects or process restarts can never bypass the 10-minute cooldown or 24-hour cap.
     */
    fun recordOfflineMissedCheckAttempt(
        state: OfflineMissedCheckSafetyState,
        nowMillis: Long,
        dailyWindowMs: Long = OFFLINE_MISSED_DAILY_WINDOW_MS
    ): OfflineMissedCheckSafetyState {
        val inActiveDailyWindow = state.dailyWindowStartMillis > 0L &&
            (nowMillis - state.dailyWindowStartMillis) in 0L until dailyWindowMs
        val nextWindowStart = if (inActiveDailyWindow) state.dailyWindowStartMillis else nowMillis
        val nextDailyCount = if (inActiveDailyWindow) state.dailyCheckCount + 1 else 1
        return state.copy(
            lastCheckAtMillis = nowMillis,
            dailyWindowStartMillis = nextWindowStart,
            dailyCheckCount = nextDailyCount
        )
    }

    /**
     * Clears transient failure backoff and any pause lock after a successful billing check while
     * preserving the 10-minute cooldown timestamp and 24-hour usage counter.
     */
    fun recordOfflineMissedCheckSuccess(
        state: OfflineMissedCheckSafetyState
    ): OfflineMissedCheckSafetyState {
        return state.copy(
            consecutiveFailures = 0,
            backoffUntilMillis = 0L,
            pausedUntilRecovery = false,
            pauseReason = ""
        )
    }

    /**
     * Updates account safety state after a failed automatic check:
     * - Auth rejection or rate-limit (HTTP 429): immediately pauses automatic checks until recovery.
     * - Transient network/server error: increments failure counter and applies exponential backoff.
     */
    fun recordOfflineMissedCheckFailure(
        state: OfflineMissedCheckSafetyState,
        isAuthError: Boolean,
        isRateLimited: Boolean,
        nowMillis: Long
    ): OfflineMissedCheckSafetyState {
        val nextFailures = (state.consecutiveFailures + 1).coerceAtMost(10)
        if (isAuthError || isRateLimited) {
            return state.copy(
                consecutiveFailures = nextFailures,
                backoffUntilMillis = 0L,
                pausedUntilRecovery = true,
                pauseReason = if (isRateLimited) "rate_limited" else "auth_error"
            )
        }
        val backoffMs = computeOfflineMissedCheckBackoffMs(nextFailures)
        return state.copy(
            consecutiveFailures = nextFailures,
            backoffUntilMillis = nowMillis + backoffMs
        )
    }

    /**
     * Clears pause/backoff locks when the user updates account/billing credentials or completes a
     * successful login, while keeping cooldown and daily counters intact to prevent bursts.
     */
    fun clearOfflineMissedCheckSafetyLock(
        state: OfflineMissedCheckSafetyState
    ): OfflineMissedCheckSafetyState {
        return state.copy(
            consecutiveFailures = 0,
            backoffUntilMillis = 0L,
            pausedUntilRecovery = false,
            pauseReason = ""
        )
    }

    /**
     * Returns true when a server CDR entry represents a missed incoming call for [ownUsername],
     * including explicit server offline/failure indicators:
     * - `"status": "failed"`
     * - `"hangup_cause"` matching `switch_Not Acceptable Here`,
     *   `local_offline_announce_cancelled`, or `local_target_unknown`
     */
    fun isServerMissedCallCdr(
        entry: SipCdrEntry,
        ownUsername: String
    ): Boolean {
        val ownKey = BangladeshNumberUtils.canonicalKey(ownUsername)
        val callerKey = BangladeshNumberUtils.canonicalKey(entry.callerNumber)
        val calleeKey = BangladeshNumberUtils.canonicalKey(entry.calleeNumber)
        val isIncoming = ownKey.isNotEmpty() && calleeKey == ownKey && callerKey != ownKey
        if (!isIncoming) return false

        val wasConnected = entry.durationSeconds > 0 ||
            (entry.status == "completed" && entry.sipStatusCode in 200..299 && entry.durationSeconds > 0)
        if (wasConnected) return false

        val normStatus = entry.status.trim().lowercase(Locale.ROOT)
        if (normStatus in COMPLETED_STATUSES) return false

        val normCause = entry.hangupCause.trim().lowercase(Locale.ROOT)
        val matchesExplicitCause = OFFLINE_MISSED_HANGUP_CAUSES.any { pattern ->
            normCause == pattern || normCause.contains(pattern)
        }
        if (matchesExplicitCause) return true
        return normStatus in MISSED_STATUSES || entry.sipStatusCode in MISSED_SIP_CODES
    }

    /**
     * Builds ordered candidate login usernames to bridge formatting differences between SIP
     * registration credentials and billing portal accounts (e.g., `09647...` <-> `8809647...`).
     */
    internal fun buildLoginUsernameCandidates(rawUsername: String): List<String> {
        val trimmed = rawUsername.trim()
        if (trimmed.isEmpty()) return emptyList()
        val candidates = LinkedHashSet<String>()
        candidates.add(trimmed)

        val digits = trimmed.filter { it.isDigit() }
        if (digits.isNotEmpty() && digits != trimmed) {
            candidates.add(digits)
        }
        when {
            digits.startsWith("0088096") && digits.length == 15 -> {
                val local11 = "0" + digits.drop(5)
                candidates.add(local11)
                candidates.add("88$local11")
                candidates.add(local11.drop(1))
            }
            digits.startsWith("88096") && digits.length == 13 -> {
                val local11 = "0" + digits.drop(3)
                candidates.add(local11)
                candidates.add(local11.drop(1))
            }
            digits.startsWith("096") && digits.length == 11 -> {
                candidates.add("88$digits")
                candidates.add(digits.drop(1))
            }
            digits.startsWith("96") && digits.length == 10 -> {
                candidates.add("0$digits")
                candidates.add("880$digits")
            }
        }
        return candidates.toList()
    }

    /**
     * Automatic/post-call balance network checks are strictly allowed ONLY when the user explicitly
     * tapped Yes for this SIP account AND the account belongs to a supported provider.
     */
    fun shouldAutoFetchBalance(
        consent: SipBalanceConsent,
        isSupported: Boolean
    ): Boolean = isSupported && consent == SipBalanceConsent.ENABLED

    /**
     * Returns true when a SIP account is eligible to run an on-demand server call log import.
     * Enforces 1 successful import per 24 hours per supported account (silently surfaced in UI
     * as "Import unavailable, try again later").
     */
    fun canImportCdrToday(
        isSupported: Boolean,
        lastImportAtMillis: Long,
        nowMillis: Long
    ): Boolean {
        if (!isSupported) return false
        if (lastImportAtMillis <= 0L) return true
        val elapsed = nowMillis - lastImportAtMillis
        return elapsed >= MANUAL_CDR_IMPORT_COOLDOWN_MS
    }

    /**
     * Returns true when a supported account may perform its once-daily server vs. device call log
     * mismatch check. Never queries the server if already checked or imported within the last 24h.
     */
    fun canCheckCdrToday(
        isSupported: Boolean,
        lastCheckAtMillis: Long,
        lastImportAtMillis: Long,
        nowMillis: Long
    ): Boolean {
        if (!isSupported) return false
        if (!canImportCdrToday(isSupported = true, lastImportAtMillis = lastImportAtMillis, nowMillis = nowMillis)) {
            return false
        }
        if (lastCheckAtMillis <= 0L) return true
        val elapsed = nowMillis - lastCheckAtMillis
        return elapsed < 0L || elapsed >= DAILY_CDR_CHECK_COOLDOWN_MS
    }

    /**
     * Resolves the Call Log Importer display status for an account:
     * - Shows [SipCdrImporterStatus.IMPORT_AVAILABLE] ONLY when the daily server vs. device diff
     *   found at least one unmatched server call log.
     * - Shows [SipCdrImporterStatus.ALL_UP_TO_DATE] when the daily check matched all server logs
     *   against existing device/system call logs.
     */
    fun resolveCdrImporterStatus(
        isSupported: Boolean,
        isChecking: Boolean,
        lastImportAtMillis: Long,
        lastCheckAtMillis: Long,
        unmatchedCdrCount: Int,
        authRequired: Boolean,
        checkFailed: Boolean,
        nowMillis: Long
    ): SipCdrImporterStatus {
        if (!isSupported) return SipCdrImporterStatus.UNSUPPORTED
        if (!canImportCdrToday(isSupported = true, lastImportAtMillis = lastImportAtMillis, nowMillis = nowMillis)) {
            return SipCdrImporterStatus.COOLDOWN_UNAVAILABLE
        }
        if (isChecking) return SipCdrImporterStatus.CHECKING
        if (authRequired) return SipCdrImporterStatus.AUTH_REQUIRED
        if (checkFailed) return SipCdrImporterStatus.CHECK_FAILED
        val hasFreshCheckToday = lastCheckAtMillis > 0L &&
            (nowMillis - lastCheckAtMillis) in 0L until DAILY_CDR_CHECK_COOLDOWN_MS
        return if (hasFreshCheckToday) {
            if (unmatchedCdrCount > 0) {
                SipCdrImporterStatus.IMPORT_AVAILABLE
            } else {
                SipCdrImporterStatus.ALL_UP_TO_DATE
            }
        } else {
            SipCdrImporterStatus.CHECKING
        }
    }
    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 30_000
    private const val MAX_TRANSIENT_IO_ATTEMPTS = 2

    private val ALLOWED_HOSTS = SipBillingProvider.entries.flatMap { it.allowedHosts }.toSet()

    fun formatCdrQueryTimeUtc(epochMs: Long): String {
        val formatter = SimpleDateFormat("yyyy-MM-dd'T'HH:mm", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return formatter.format(Date(epochMs.coerceAtLeast(0L)))
    }

    fun buildCdrUrl(
        baseUrl: String,
        dateFromUtc: String,
        dateToUtc: String,
        page: Int = 1,
        perPage: Int = 25
    ): String {
        val cleanBase = baseUrl.trimEnd('/')
        val fromEnc = URLEncoder.encode(dateFromUtc, StandardCharsets.UTF_8.name())
        val toEnc = URLEncoder.encode(dateToUtc, StandardCharsets.UTF_8.name())
        return "$cleanBase/api/cdr?date_from=$fromEnc&date_to=$toEnc&page=$page&per_page=$perPage"
    }

    /**
     * Fetches a bounded window of server CDR records from `/api/cdr` across the provider's
     * allowlisted hosts (e.g. `billing.amarip.net` with `sip.amarip.net` fallback) when
     * `/api/clients/me` omits CDRs.
     */
    suspend fun fetchCdrPage(
        provider: SipBillingProvider,
        token: String,
        dateFromMillis: Long,
        dateToMillis: Long,
        page: Int = 1,
        perPage: Int = 25
    ): List<SipCdrEntry> = withContext(Dispatchers.IO) {
        val cleanToken = sanitizeHeaderValue(token)
        if (cleanToken.isEmpty()) return@withContext emptyList()
        val authHeaders = if (cleanToken.startsWith(COOKIE_TOKEN_PREFIX)) {
            mapOf("Cookie" to cleanToken.removePrefix(COOKIE_TOKEN_PREFIX))
        } else {
            mapOf("Authorization" to "Bearer $cleanToken")
        }
        val dateFromUtc = formatCdrQueryTimeUtc(dateFromMillis)
        val dateToUtc = formatCdrQueryTimeUtc(dateToMillis.coerceAtLeast(dateFromMillis))

        for (baseUrl in provider.allBaseUrls) {
            val url = buildCdrUrl(
                baseUrl = baseUrl,
                dateFromUtc = dateFromUtc,
                dateToUtc = dateToUtc,
                page = page.coerceAtLeast(1),
                perPage = perPage.coerceIn(1, 100)
            )
            val result = runCatching {
                executeAllowlistedRequest(
                    initialUrl = url,
                    provider = provider,
                    method = "GET",
                    headers = authHeaders,
                    originBaseUrl = baseUrl
                )
            }.onFailure { t ->
                SecureLogger.w(TAG, "CDR page fetch failed for ${provider.id} at $baseUrl", t)
            }.getOrNull() ?: continue

            if (result.code in 200..299) {
                val root = runCatching { JSONObject(result.body) }.getOrNull() ?: continue
                val array = findCdrArray(root) ?: root.optJSONArray("data") ?: continue
                val parsed = parseCdrArray(array)
                if (parsed.isNotEmpty() || baseUrl == provider.allBaseUrls.last()) {
                    return@withContext parsed
                }
            }
        }
        emptyList()
    }

    /**
     * Detects whether a SIP account belongs to BanglaCall / AmarIP or Weblink based on its
     * SIP number prefix or server host/IP. Returns null for all other providers.
     */
    fun detectBillingProvider(account: SipAccountConfig): SipBillingProvider? {
        return detectBillingProvider(
            username = account.username,
            serverDomain = account.serverDomain,
            outboundProxy = account.outboundProxy
        )
    }

    fun detectBillingProvider(
        username: String,
        serverDomain: String,
        outboundProxy: String = ""
    ): SipBillingProvider? {
        val localDigits = normalizeBangladeshSipPrefixDigits(username)
        val server = serverDomain.trim().lowercase(Locale.ROOT)
        val proxy = outboundProxy.trim().lowercase(Locale.ROOT)

        if (
            localDigits.startsWith("09649") ||
            server.contains("amarip.net") ||
            server == "103.170.231.10" ||
            proxy.contains("amarip.net") ||
            proxy.contains("103.170.231.10")
        ) {
            return SipBillingProvider.AMARIP
        }

        if (
            localDigits.startsWith("09647") ||
            server.contains("webvoice.net") ||
            server == "103.129.202.202" ||
            proxy.contains("webvoice.net") ||
            proxy.contains("103.129.202.202")
        ) {
            return SipBillingProvider.WEBLINK
        }

        return null
    }

    fun shouldRefreshBalance(
        lastSyncedAtMillis: Long,
        nowMillis: Long,
        force: Boolean,
        cooldownMs: Long = BALANCE_COOLDOWN_MS
    ): Boolean {
        if (force) return true
        if (lastSyncedAtMillis <= 0L) return true
        val elapsed = nowMillis - lastSyncedAtMillis
        return elapsed < 0L || elapsed >= cooldownMs
    }

    /**
     * Formats Taka balance safely for both small (`৳1.56`) and large (`৳10,000.00`, `৳99,999.99`)
     * amounts without clipping. For ultra-large 7+ digit balances inside narrow pills, optional
     * compact notation (`৳1.25M`) keeps UI crisp while exact mode always prints full digits.
     */
    fun formatTakaBalance(amount: Double, compactForTightChip: Boolean = false): String {
        if (!amount.isFinite()) return "৳0.00"
        val negative = amount < 0.0
        val absVal = abs(amount)
        val sign = if (negative) "-" else ""
        val symbols = DecimalFormatSymbols(Locale.US)

        if (compactForTightChip && absVal >= 1_000_000.0) {
            val formatted = DecimalFormat("#,##0.00", symbols).format(absVal / 1_000_000.0)
            return "${sign}৳${formatted}M"
        }

        val formatter = DecimalFormat("#,##0.00", symbols)
        return "${sign}৳${formatter.format(absVal)}"
    }

    /**
     * Classifies a SIP balance for pill color coding:
     * - `< 10` -> Red (critical)
     * - `< 20` -> Yellow (low)
     * - `>= 20` -> Normal theme accent
     */
    fun resolveBalanceTier(balance: Double): SipBalanceTier {
        if (!balance.isFinite()) return SipBalanceTier.NORMAL
        return when {
            balance < CRITICAL_BALANCE_RED_THRESHOLD -> SipBalanceTier.CRITICAL_RED
            balance < LOW_BALANCE_YELLOW_THRESHOLD -> SipBalanceTier.LOW_YELLOW
            else -> SipBalanceTier.NORMAL
        }
    }

    suspend fun fetchBalanceAndCdr(
        provider: SipBillingProvider,
        username: String,
        password: String,
        cachedToken: String?,
        includeCdr: Boolean = true
    ): SipBillingFetchResult = withContext(Dispatchers.IO) {
        val cleanUser = username.trim()
        if (cleanUser.isEmpty() || password.isEmpty()) {
            return@withContext SipBillingFetchResult.Failure("Missing credentials", isAuthError = true)
        }

        // 1. Try existing Bearer token first to avoid unnecessary logins
        if (!cachedToken.isNullOrBlank()) {
            when (val meResult = fetchClientsMe(provider, cachedToken, includeCdr = includeCdr)) {
                is ClientsMeResponse.Success -> {
                    return@withContext SipBillingFetchResult.Success(
                        balance = meResult.balance,
                        token = cachedToken,
                        cdrEntries = meResult.cdrEntries
                    )
                }
                is ClientsMeResponse.Unauthorized -> {
                    // Fall through to fresh /api/login
                }
                is ClientsMeResponse.RateLimited -> {
                    return@withContext SipBillingFetchResult.Failure(
                        reason = meResult.reason,
                        isAuthError = false,
                        isRateLimited = true
                    )
                }
                is ClientsMeResponse.NetworkError -> {
                    if (meResult.isOfflineDns) {
                        return@withContext SipBillingFetchResult.Failure(meResult.reason, isAuthError = false)
                    }
                    // Stale/corrupted cached session or transient proxy reset: fall through to fresh /api/login
                }
            }
        }

        // 2. Authenticate via POST /api/login (trying canonical Bangladesh username format fallbacks on auth rejection)
        val candidates = buildLoginUsernameCandidates(cleanUser)
        var lastLoginFailure: LoginResponse.Failure? = null
        var freshToken: String? = null
        for (candidate in candidates) {
            when (val loginRes = performLogin(provider, candidate, password)) {
                is LoginResponse.Success -> {
                    freshToken = loginRes.token
                    break
                }
                is LoginResponse.Failure -> {
                    lastLoginFailure = loginRes
                    // Immediately abort on rate-limit or non-auth errors — never retry login candidates
                    if (loginRes.isRateLimited || !loginRes.isAuthError) {
                        return@withContext SipBillingFetchResult.Failure(
                            reason = loginRes.reason,
                            isAuthError = false,
                            isRateLimited = loginRes.isRateLimited
                        )
                    }
                }
            }
        }

        val resolvedToken = freshToken ?: return@withContext SipBillingFetchResult.Failure(
            reason = lastLoginFailure?.reason ?: "Invalid billing password",
            isAuthError = lastLoginFailure?.isAuthError ?: true,
            isRateLimited = lastLoginFailure?.isRateLimited ?: false
        )

        // 3. Fetch GET /api/clients/me with fresh Bearer token (or session cookie)
        when (val meResult = fetchClientsMe(provider, resolvedToken, includeCdr = includeCdr)) {
            is ClientsMeResponse.Success -> {
                SipBillingFetchResult.Success(
                    balance = meResult.balance,
                    token = resolvedToken,
                    cdrEntries = meResult.cdrEntries
                )
            }
            is ClientsMeResponse.Unauthorized -> {
                SipBillingFetchResult.Failure("Authentication rejected", isAuthError = true)
            }
            is ClientsMeResponse.RateLimited -> {
                SipBillingFetchResult.Failure(meResult.reason, isAuthError = false, isRateLimited = true)
            }
            is ClientsMeResponse.NetworkError -> {
                SipBillingFetchResult.Failure(meResult.reason, isAuthError = false)
            }
        }
    }

    private sealed class LoginResponse {
        data class Success(val token: String) : LoginResponse()
        data class Failure(
            val reason: String,
            val isAuthError: Boolean,
            val isRateLimited: Boolean = false
        ) : LoginResponse()
    }

    private sealed class ClientsMeResponse {
        data class Success(val balance: Double, val cdrEntries: List<SipCdrEntry>) : ClientsMeResponse()
        data object Unauthorized : ClientsMeResponse()
        data class RateLimited(val reason: String) : ClientsMeResponse()
        data class NetworkError(val reason: String, val isOfflineDns: Boolean = false) : ClientsMeResponse()
    }

    private data class RawHttpResult(
        val code: Int,
        val body: String,
        val cookies: String
    )

    internal fun sanitizeHeaderValue(raw: String): String {
        return raw.replace("\r", "").replace("\n", "").trim()
    }

    internal fun classifyNetworkException(t: Throwable): Pair<String, Boolean> {
        val cause = t.cause
        return when {
            t is UnknownHostException || cause is UnknownHostException ->
                "No internet or DNS error" to true
            t is SocketTimeoutException || cause is SocketTimeoutException ->
                "Server timed out" to false
            t is SSLHandshakeException || t is SSLException || cause is SSLException ->
                "SSL certificate error" to false
            t is ConnectException || cause is ConnectException ->
                "Could not reach server" to false
            t is EOFException || t is SocketException || cause is EOFException || cause is SocketException ->
                "Connection reset by server" to false
            else -> {
                val label = t.javaClass.simpleName.takeIf { it.isNotBlank() }?.take(28) ?: "IO"
                "Network error ($label)" to false
            }
        }
    }

    private fun isRetryableIoFailure(t: Throwable): Boolean {
        if (t is UnknownHostException || t.cause is UnknownHostException) return false
        if (t is SSLHandshakeException || t is SSLException || t.cause is SSLException) return false
        return t is IOException || t.cause is IOException
    }

    private fun executeAllowlistedRequest(
        initialUrl: String,
        provider: SipBillingProvider,
        method: String,
        headers: Map<String, String> = emptyMap(),
        jsonBody: String? = null,
        stopWhenBalanceFound: Boolean = false,
        originBaseUrl: String = provider.baseUrl
    ): RawHttpResult? {
        var currentUrl = initialUrl
        var currentMethod = method
        var currentBody = jsonBody

        for (redirectHop in 0..3) {
            val conn = openAllowlistedConnection(currentUrl, provider) ?: return null
            try {
                conn.requestMethod = currentMethod
                conn.setRequestProperty("Accept", "application/json, text/plain, */*")
                conn.setRequestProperty("Connection", "close")
                conn.setRequestProperty("Origin", originBaseUrl)
                conn.setRequestProperty("Referer", "${originBaseUrl.trimEnd('/')}/")
                headers.forEach { (k, v) ->
                    val safeVal = sanitizeHeaderValue(v)
                    if (safeVal.isNotEmpty()) {
                        conn.setRequestProperty(k, safeVal)
                    }
                }
                if (currentBody != null && (currentMethod == "POST" || currentMethod == "PUT")) {
                    conn.doOutput = true
                    conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                    OutputStreamWriter(conn.outputStream, StandardCharsets.UTF_8).use { writer ->
                        writer.write(currentBody)
                        writer.flush()
                    }
                }

                val code = conn.responseCode
                if (code == HttpURLConnection.HTTP_MOVED_PERM ||
                    code == HttpURLConnection.HTTP_MOVED_TEMP ||
                    code == HttpURLConnection.HTTP_SEE_OTHER ||
                    code == 307 ||
                    code == 308
                ) {
                    val location = conn.getHeaderField("Location")?.trim().orEmpty()
                    if (location.isEmpty()) {
                        return RawHttpResult(code, readResponseBody(conn, isError = true), extractCookies(conn))
                    }
                    val resolved = runCatching { URL(URL(currentUrl), location) }.getOrNull() ?: return null
                    val resolvedHost = resolved.host.lowercase(Locale.ROOT)
                    if (!resolved.protocol.equals("https", ignoreCase = true) ||
                        resolvedHost !in provider.allowedHosts
                    ) {
                        // Never forward credentials or tokens off the allowlisted host
                        return null
                    }
                    currentUrl = resolved.toString()
                    if (code == HttpURLConnection.HTTP_SEE_OTHER) {
                        currentMethod = "GET"
                        currentBody = null
                    }
                    continue
                }

                val body = readResponseBody(
                    conn = conn,
                    isError = code !in 200..299,
                    stopWhenBalanceFound = stopWhenBalanceFound && code in 200..299
                )
                val cookies = extractCookies(conn)
                return RawHttpResult(code = code, body = body, cookies = cookies)
            } finally {
                conn.disconnect()
            }
        }
        return null
    }

    private fun extractCookies(conn: HttpURLConnection): String {
        val rawHeaders = conn.headerFields?.entries
            ?.filter { it.key.equals("Set-Cookie", ignoreCase = true) }
            ?.flatMap { it.value.orEmpty() }
            .orEmpty()
        if (rawHeaders.isEmpty()) return ""
        return rawHeaders
            .mapNotNull { header -> header.substringBefore(';').trim().takeIf { it.contains('=') } }
            .distinct()
            .joinToString("; ")
    }

    private suspend fun performLogin(
        provider: SipBillingProvider,
        username: String,
        password: String
    ): LoginResponse {
        val payload = JSONObject()
            .put("username", username)
            .put("password", password)
            .toString()

        var lastThrowable: Throwable? = null
        for (attempt in 1..MAX_TRANSIENT_IO_ATTEMPTS) {
            try {
                val result = executeAllowlistedRequest(
                    initialUrl = "${provider.baseUrl}/api/login",
                    provider = provider,
                    method = "POST",
                    jsonBody = payload
                ) ?: return LoginResponse.Failure("Blocked invalid host", isAuthError = false)

                val code = result.code
                val body = result.body
                if (code !in 200..299) {
                    val serverHint = extractServerErrorHint(body)
                    val rateLimited = isRateLimitResponse(code, serverHint)
                    val isAuth = !rateLimited && (
                        code == HttpURLConnection.HTTP_UNAUTHORIZED ||
                            code == HttpURLConnection.HTTP_FORBIDDEN ||
                            code == HttpURLConnection.HTTP_BAD_REQUEST ||
                            code == 422
                        )
                    return LoginResponse.Failure(
                        reason = when {
                            rateLimited && !serverHint.isNullOrBlank() -> serverHint
                            rateLimited -> "Rate limited ($code)"
                            isAuth && !serverHint.isNullOrBlank() -> serverHint
                            isAuth -> "Invalid billing password"
                            else -> "Server error ($code)"
                        },
                        isAuthError = isAuth,
                        isRateLimited = rateLimited
                    )
                }

                val json = runCatching { JSONObject(body) }.getOrNull()
                val token = if (json != null) extractAuthToken(json) else ""
                if (token.isNotEmpty()) {
                    return LoginResponse.Success(sanitizeHeaderValue(token))
                }
                if (result.cookies.isNotBlank()) {
                    return LoginResponse.Success("$COOKIE_TOKEN_PREFIX${sanitizeHeaderValue(result.cookies)}")
                }
                return LoginResponse.Failure("Missing session token", isAuthError = true)
            } catch (t: Throwable) {
                lastThrowable = t
                SecureLogger.w(TAG, "Billing login attempt $attempt failed for ${provider.id}", t)
                if (attempt < MAX_TRANSIENT_IO_ATTEMPTS && isRetryableIoFailure(t)) {
                    delay(350L)
                    continue
                }
                break
            }
        }
        val (reason, _) = lastThrowable?.let { classifyNetworkException(it) } ?: ("Connection failed" to false)
        return LoginResponse.Failure(reason, isAuthError = false)
    }

    private suspend fun fetchClientsMe(
        provider: SipBillingProvider,
        token: String,
        includeCdr: Boolean
    ): ClientsMeResponse {
        val cleanToken = sanitizeHeaderValue(token)
        val authHeaders = if (cleanToken.startsWith(COOKIE_TOKEN_PREFIX)) {
            mapOf("Cookie" to cleanToken.removePrefix(COOKIE_TOKEN_PREFIX))
        } else {
            mapOf("Authorization" to "Bearer $cleanToken")
        }

        var lastThrowable: Throwable? = null
        for (attempt in 1..MAX_TRANSIENT_IO_ATTEMPTS) {
            try {
                val result = executeAllowlistedRequest(
                    initialUrl = "${provider.baseUrl}/api/clients/me",
                    provider = provider,
                    method = "GET",
                    headers = authHeaders,
                    stopWhenBalanceFound = !includeCdr
                ) ?: return ClientsMeResponse.NetworkError("Blocked invalid host")

                val code = result.code
                val serverHint = if (code !in 200..299) extractServerErrorHint(result.body) else null
                if (code !in 200..299 && isRateLimitResponse(code, serverHint)) {
                    return ClientsMeResponse.RateLimited(serverHint ?: "Rate limited ($code)")
                }
                if (code == HttpURLConnection.HTTP_UNAUTHORIZED || code == HttpURLConnection.HTTP_FORBIDDEN) {
                    return ClientsMeResponse.Unauthorized
                }
                if (code !in 200..299) {
                    return ClientsMeResponse.NetworkError("Server error ($code)")
                }

                val parsed = parseClientsMePayload(result.body, includeCdr = includeCdr)
                    ?: return ClientsMeResponse.NetworkError("Balance unavailable in response")
                return ClientsMeResponse.Success(balance = parsed.first, cdrEntries = parsed.second)
            } catch (t: Throwable) {
                lastThrowable = t
                SecureLogger.w(TAG, "Billing profile fetch attempt $attempt failed for ${provider.id}", t)
                if (attempt < MAX_TRANSIENT_IO_ATTEMPTS && isRetryableIoFailure(t)) {
                    delay(350L)
                    continue
                }
                break
            }
        }
        val (reason, isOfflineDns) = lastThrowable?.let { classifyNetworkException(it) } ?: ("Network error" to false)
        return ClientsMeResponse.NetworkError(reason = reason, isOfflineDns = isOfflineDns)
    }

    internal fun extractAuthToken(json: JSONObject): String {
        val keys = listOf("token", "access_token", "accessToken", "jwt", "auth_token", "bearer_token")
        for (key in keys) {
            val direct = json.optString(key, "").trim()
            if (direct.isNotEmpty() && !direct.equals("null", ignoreCase = true)) return direct
        }
        val nestedContainers = listOf("data", "result", "user", "client", "session")
        for (containerKey in nestedContainers) {
            val nested = json.optJSONObject(containerKey) ?: continue
            for (key in keys) {
                val found = nested.optString(key, "").trim()
                if (found.isNotEmpty() && !found.equals("null", ignoreCase = true)) return found
            }
        }
        return ""
    }

    private fun extractServerErrorHint(body: String): String? {
        val json = runCatching { JSONObject(body) }.getOrNull() ?: return null
        val candidate = json.optString("detail", "").trim()
            .ifEmpty { json.optString("message", "").trim() }
            .ifEmpty { json.optString("error", "").trim() }
        return candidate.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }?.take(72)
    }

    private val balanceFastRegex = Regex(
        """"(?:balance|account_balance|current_balance|remaining_balance|wallet_balance|available_balance|credit)"\s*:\s*(?:"([^"]+)"|(-?\d+(?:\.\d+)?))"""
    )

    internal fun extractFastBalance(body: String): Double? {
        val match = balanceFastRegex.find(body) ?: return null
        val rawFastValue = match.groupValues.getOrNull(1)?.takeIf { it.isNotEmpty() }
            ?: match.groupValues.getOrNull(2)?.takeIf { it.isNotEmpty() }
        return parseDoubleFlexible(rawFastValue)
    }

    internal fun parseClientsMePayload(
        body: String,
        includeCdr: Boolean = true
    ): Pair<Double, List<SipCdrEntry>>? {
        if (!includeCdr) {
            // Fast path after initial one-time CDR import: extract balance only without
            // allocating a full JSONArray of server CDR objects.
            val fastBalance = extractFastBalance(body)
            if (fastBalance != null) {
                return fastBalance to emptyList()
            }
            val root = runCatching { JSONObject(body) }.getOrNull() ?: return null
            val balance = extractBalance(root) ?: return null
            return balance to emptyList()
        }

        val root = runCatching { JSONObject(body) }.getOrNull()
        if (root == null) {
            // If a very large CDR payload was truncated or reset mid-stream, salvage the balance cleanly.
            val salvaged = extractFastBalance(body) ?: return null
            return salvaged to emptyList()
        }
        val balance = runCatching { extractBalance(root) }.getOrNull()
            ?: extractFastBalance(body)
            ?: return null
        val cdrArray = runCatching { findCdrArray(root) }.getOrNull()
        val entries = if (cdrArray != null) {
            runCatching { parseCdrArray(cdrArray) }.getOrDefault(emptyList())
        } else {
            emptyList()
        }
        return balance to entries
    }

    private fun findCdrArray(root: JSONObject): JSONArray? {
        val arrayKeys = listOf("cdr", "cdrs", "calls", "call_logs", "records")
        for (key in arrayKeys) {
            root.optJSONArray(key)?.let { return it }
        }
        val nestedContainers = listOf("client", "data", "account", "user", "result")
        for (container in nestedContainers) {
            val obj = root.optJSONObject(container) ?: continue
            for (key in arrayKeys) {
                obj.optJSONArray(key)?.let { return it }
            }
        }
        return null
    }

    internal fun extractBalance(root: JSONObject): Double? {
        val balanceKeys = listOf(
            "balance",
            "account_balance",
            "current_balance",
            "remaining_balance",
            "wallet_balance",
            "available_balance",
            "credit"
        )
        for (key in balanceKeys) {
            if (root.has(key) && !root.isNull(key)) {
                parseDoubleFlexible(root.opt(key))?.let { return it }
            }
        }
        val containers = listOf("client", "data", "account", "user", "result", "profile")
        for (container in containers) {
            val nested = root.optJSONObject(container) ?: continue
            for (key in balanceKeys) {
                if (nested.has(key) && !nested.isNull(key)) {
                    parseDoubleFlexible(nested.opt(key))?.let { return it }
                }
            }
            // Check 2-level nesting such as data.client.balance
            val subNested = nested.optJSONObject("client") ?: nested.optJSONObject("account")
            if (subNested != null) {
                for (key in balanceKeys) {
                    if (subNested.has(key) && !subNested.isNull(key)) {
                        parseDoubleFlexible(subNested.opt(key))?.let { return it }
                    }
                }
            }
        }
        return null
    }

    internal fun parseDoubleFlexible(raw: Any?): Double? = when (raw) {
        is Number -> raw.toDouble().takeIf { it.isFinite() }
        is String -> {
            val trimmed = raw.trim()
            trimmed.toDoubleOrNull()?.takeIf { it.isFinite() } ?: run {
                val cleaned = trimmed
                    .replace(",", "")
                    .replace("৳", "")
                    .replace("BDT", "", ignoreCase = true)
                    .replace("TK", "", ignoreCase = true)
                    .replace("$", "")
                    .trim()
                cleaned.toDoubleOrNull()?.takeIf { it.isFinite() }
            }
        }
        else -> null
    }

    internal fun parseCdrArray(array: JSONArray): List<SipCdrEntry> {
        val results = ArrayList<SipCdrEntry>(array.length().coerceAtMost(200))
        val limit = array.length().coerceAtMost(200)
        for (i in 0 until limit) {
            val obj = array.optJSONObject(i) ?: continue
            val caller = sanitizePhoneNumber(obj.optString("caller_number", ""))
            val callee = sanitizePhoneNumber(obj.optString("callee_number", ""))
            if (caller.isEmpty() && callee.isEmpty()) continue

            val id = obj.optLong("id", 0L)
            val uuid = obj.optString("call_uuid", "").trim().ifEmpty {
                "cdr_${id}_${caller}_${callee}_${obj.optString("start_time", "")}"
            }.take(96)
            val status = obj.optString("status", "").trim().lowercase(Locale.ROOT)
            val sipCode = obj.optInt("sip_status_code", 0)
            val hangupCause = obj.optString("hangup_cause", "").trim()
            val startRaw = obj.optString("start_time", "").trim()
                .ifEmpty { obj.optString("created_at", "").trim() }
            val timestampMs = parseIsoTimestampMillis(startRaw)
            if (timestampMs <= 0L) continue

            val duration = obj.optInt("duration", 0).coerceAtLeast(0)
            val billable = obj.optInt("billable_duration", duration).coerceAtLeast(0)
            val callCost = parseDoubleFlexible(obj.opt("call_cost")) ?: 0.0
            val ratePerMin = parseDoubleFlexible(obj.opt("rate_per_minute")) ?: 0.0

            results.add(
                SipCdrEntry(
                    id = id,
                    callUuid = uuid,
                    callerNumber = caller,
                    calleeNumber = callee,
                    status = status,
                    sipStatusCode = sipCode,
                    hangupCause = hangupCause,
                    startTimeRaw = startRaw,
                    timestampMillis = timestampMs,
                    durationSeconds = duration,
                    billableDuration = billable,
                    callCost = callCost,
                    ratePerMinute = ratePerMin
                )
            )
        }
        return results.sortedByDescending { it.timestampMillis }
    }

    /**
     * Converts a server CDR record into an in-app call log draft relative to the user's SIP number.
     */
    fun toCallLogDraft(
        entry: SipCdrEntry,
        ownUsername: String,
        accountSlot: Int
    ): CdrCallLogDraft? {
        val ownKey = BangladeshNumberUtils.canonicalKey(ownUsername)
        val callerKey = BangladeshNumberUtils.canonicalKey(entry.callerNumber)
        val calleeKey = BangladeshNumberUtils.canonicalKey(entry.calleeNumber)

        val isOutgoing = ownKey.isNotEmpty() && callerKey == ownKey && calleeKey != ownKey
        val isIncoming = ownKey.isNotEmpty() && calleeKey == ownKey && callerKey != ownKey

        val remoteNumber: String
        val direction: CallDirection
        val wasConnected = entry.durationSeconds > 0 ||
            (entry.status == "completed" && entry.sipStatusCode in 200..299 && entry.durationSeconds > 0)

        when {
            isOutgoing -> {
                remoteNumber = entry.calleeNumber.ifBlank { entry.callerNumber }
                direction = CallDirection.OUTGOING
            }
            isIncoming -> {
                remoteNumber = entry.callerNumber.ifBlank { entry.calleeNumber }
                direction = if (wasConnected) CallDirection.INCOMING else CallDirection.MISSED
            }
            else -> {
                remoteNumber = entry.calleeNumber.ifBlank { entry.callerNumber }
                direction = if (wasConnected) CallDirection.OUTGOING else CallDirection.OUTGOING
            }
        }

        if (remoteNumber.isBlank()) return null

        val statusLabel = BangladeshNumberUtils.formatCallStatusLabel(
            direction = direction,
            durationSeconds = entry.durationSeconds,
            ringDurationSeconds = 0,
            wasConnected = wasConnected
        )

        return CdrCallLogDraft(
            cdrUuid = entry.callUuid,
            number = remoteNumber,
            direction = direction,
            durationSeconds = entry.durationSeconds,
            statusLabel = statusLabel,
            timestampMillis = entry.timestampMillis,
            accountSlot = accountSlot.coerceIn(1, MAX_SIP_ACCOUNTS)
        )
    }

    /**
     * Parses server CDR timestamps into UTC epoch millis.
     * Billing servers emit international UTC (+0) timestamps (with or without a trailing `Z`),
     * so all zone-less timestamps are explicitly parsed in UTC (+0) and automatically render in
     * the user's device local timezone across missed-call notifications and call log imports.
     */
    internal fun parseIsoTimestampMillis(raw: String): Long {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return 0L

        val hasExplicitZone = trimmed.endsWith("Z", ignoreCase = true) ||
            Regex("[+-]\\d{2}:?\\d{2}$").containsMatchIn(trimmed)

        // Normalize fractional seconds to exactly 3 digits (ms) and space separator to 'T'
        val spaceNormalized = trimmed.replace(" ", "T")
        val normalized = Regex("""\.(\d+)""").replace(spaceNormalized) { match ->
            val frac = match.groupValues[1]
            val ms = when {
                frac.length >= 3 -> frac.substring(0, 3)
                else -> frac.padEnd(3, '0')
            }
            ".$ms"
        }

        val utcZone = TimeZone.getTimeZone("UTC")
        val patterns = if (hasExplicitZone) {
            listOf(
                "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
                "yyyy-MM-dd'T'HH:mm:ssXXX",
                "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
                "yyyy-MM-dd'T'HH:mm:ss'Z'"
            )
        } else {
            listOf(
                "yyyy-MM-dd'T'HH:mm:ss.SSS",
                "yyyy-MM-dd'T'HH:mm:ss"
            )
        }

        for (pattern in patterns) {
            val parsed = runCatching {
                val sdf = SimpleDateFormat(pattern, Locale.US).apply {
                    isLenient = false
                    // Always default to UTC (+0) so naive server timestamps convert cleanly to local device time
                    timeZone = utcZone
                }
                sdf.parse(normalized)?.time ?: 0L
            }.getOrDefault(0L)
            if (parsed > 0L) return parsed
        }
        return 0L
    }

    private fun openAllowlistedConnection(
        endpointUrl: String,
        provider: SipBillingProvider
    ): HttpsURLConnection? {
        return runCatching {
            val parsed = URL(endpointUrl)
            if (!parsed.protocol.equals("https", ignoreCase = true)) return null
            val host = parsed.host.lowercase(Locale.ROOT)
            if (host !in provider.allowedHosts || host !in ALLOWED_HOSTS) return null

            val conn = parsed.openConnection() as? HttpsURLConnection ?: return null
            conn.instanceFollowRedirects = false
            conn.useCaches = false
            conn.connectTimeout = CONNECT_TIMEOUT_MS
            conn.readTimeout = READ_TIMEOUT_MS
            conn.setRequestProperty(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) CLrosPhone/${com.clros.BuildConfig.VERSION_NAME}"
            )
            conn
        }.getOrNull()
    }

    private fun readResponseBody(
        conn: HttpURLConnection,
        isError: Boolean,
        stopWhenBalanceFound: Boolean = false
    ): String {
        val stream = (if (isError) conn.errorStream else conn.inputStream) ?: return ""
        return BufferedReader(InputStreamReader(stream, StandardCharsets.UTF_8)).use { reader ->
            val sb = StringBuilder()
            val buf = CharArray(4096)
            var total = 0
            val maxBytes = 2 * 1024 * 1024 // 2 MB safety cap
            try {
                while (total < maxBytes) {
                    val read = reader.read(buf)
                    if (read <= 0) break
                    sb.append(buf, 0, read)
                    total += read
                    if (stopWhenBalanceFound && extractFastBalance(sb.toString()) != null) {
                        break
                    }
                }
            } catch (ioe: IOException) {
                // If the server reset or timed out mid-stream while streaming a large CDR list
                // AFTER already delivering the balance field, salvage the partial payload cleanly.
                if (!isError && sb.isNotEmpty() && extractFastBalance(sb.toString()) != null) {
                    return sb.toString()
                }
                throw ioe
            }
            sb.toString()
        }
    }

    private fun sanitizePhoneNumber(raw: String): String {
        val filtered = raw.trim().filter { it.isDigit() || it == '+' || it == '*' || it == '#' }
        return filtered.take(32)
    }

    private fun normalizeBangladeshSipPrefixDigits(raw: String): String {
        val digits = raw.filter { it.isDigit() }
        return when {
            digits.startsWith("88096") -> digits.removePrefix("88")
            digits.startsWith("96") && digits.length >= 10 -> "0$digits"
            else -> digits
        }
    }
}
