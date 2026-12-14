package com.clros.sip

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.ceil

interface BalanceRefreshTimestampStore {
    fun loadAll(): Map<String, List<Long>>
    fun save(key: String, timestamps: List<Long>)
    fun remove(key: String)
}

class InMemoryBalanceRefreshTimestampStore : BalanceRefreshTimestampStore {
    private val map = LinkedHashMap<String, List<Long>>()
    override fun loadAll(): Map<String, List<Long>> = LinkedHashMap(map)
    override fun save(key: String, timestamps: List<Long>) {
        if (timestamps.isEmpty()) map.remove(key) else map[key] = timestamps.toList()
    }
    override fun remove(key: String) {
        map.remove(key)
    }
}

class PrefsBalanceRefreshTimestampStore(context: Context) : BalanceRefreshTimestampStore {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun loadAll(): Map<String, List<Long>> {
        val result = LinkedHashMap<String, List<Long>>()
        prefs.all.forEach { (key, raw) ->
            val csv = raw as? String ?: return@forEach
            val parsed = csv.split(',')
                .mapNotNull { it.trim().toLongOrNull() }
                .filter { it > 0L }
                .sorted()
            if (parsed.isNotEmpty()) {
                result[key] = parsed
            }
        }
        return result
    }

    override fun save(key: String, timestamps: List<Long>) {
        if (timestamps.isEmpty()) {
            remove(key)
        } else {
            prefs.edit().putString(key, timestamps.joinToString(",")).apply()
        }
    }

    override fun remove(key: String) {
        prefs.edit().remove(key).apply()
    }

    companion object {
        private const val PREFS_NAME = "clros_balance_refresh_limits"
    }
}

/**
 * Per-card manual balance refresh rate limiter protecting SIP billing portals and SIM carrier
 * accounts from rapid-tap lockouts:
 * - Enforces a 60-second cooldown between manual refreshes per card.
 * - Enforces a rolling 6-refreshes-per-hour burst cap per card.
 * - Persists timestamps across app restarts and never consumes quota on rejected taps.
 */
class BalanceRefreshRateLimiter(
    private val store: BalanceRefreshTimestampStore = InMemoryBalanceRefreshTimestampStore(),
    private val cooldownMs: Long = COOLDOWN_MS,
    private val burstWindowMs: Long = BURST_WINDOW_MS,
    private val maxRefreshesPerWindow: Int = MAX_REFRESHES_PER_HOUR,
    private val clock: () -> Long = { System.currentTimeMillis() }
) {

    sealed class Decision {
        data object Allowed : Decision()
        data class Cooldown(val remainingMillis: Long, val untilEpochMs: Long) : Decision()
        data class BurstLimitReached(val remainingMillis: Long, val untilEpochMs: Long) : Decision()
    }

    private val lock = Any()
    private val historyByKey = LinkedHashMap<String, MutableList<Long>>()
    private val _cooldownUntilByKey = MutableStateFlow<Map<String, Long>>(emptyMap())
    val cooldownUntilByKey: StateFlow<Map<String, Long>> = _cooldownUntilByKey.asStateFlow()

    init {
        val now = clock()
        synchronized(lock) {
            store.loadAll().forEach { (key, list) ->
                val pruned = list.filter { ts -> now - ts in 0L until burstWindowMs }.sorted().toMutableList()
                if (pruned.isNotEmpty()) {
                    historyByKey[key] = pruned
                } else {
                    store.remove(key)
                }
            }
            publishSnapshotLocked(now)
        }
    }

    fun tryAcquire(key: String, nowMs: Long = clock()): Decision {
        synchronized(lock) {
            val list = historyByKey.getOrPut(key) { mutableListOf() }
            pruneKeyLocked(key, list, nowMs)

            // 1. Check 60-second per-tap cooldown first
            val lastTs = list.lastOrNull()
            if (lastTs != null) {
                val cooldownUntil = lastTs + cooldownMs
                val remaining = cooldownUntil - nowMs
                if (remaining > 0L) {
                    // If burst cap is also exceeded and lasts longer, surface the effective unlock time
                    val burstUntil = computeBurstUnlockLocked(list)
                    val effectiveUntil = maxOf(cooldownUntil, burstUntil)
                    publishSnapshotLocked(nowMs)
                    return if (list.size >= maxRefreshesPerWindow && burstUntil > cooldownUntil) {
                        Decision.BurstLimitReached(
                            remainingMillis = (burstUntil - nowMs).coerceAtLeast(1L),
                            untilEpochMs = effectiveUntil
                        )
                    } else {
                        Decision.Cooldown(
                            remainingMillis = remaining,
                            untilEpochMs = effectiveUntil
                        )
                    }
                }
            }

            // 2. Check rolling hourly burst cap
            if (list.size >= maxRefreshesPerWindow) {
                val burstUntil = computeBurstUnlockLocked(list)
                val remaining = burstUntil - nowMs
                if (remaining > 0L) {
                    publishSnapshotLocked(nowMs)
                    return Decision.BurstLimitReached(
                        remainingMillis = remaining,
                        untilEpochMs = burstUntil
                    )
                }
            }

            // 3. Allowed — record timestamp and persist
            list.add(nowMs)
            if (list.size > maxRefreshesPerWindow) {
                while (list.size > maxRefreshesPerWindow) {
                    list.removeAt(0)
                }
            }
            store.save(key, list)
            publishSnapshotLocked(nowMs)
            return Decision.Allowed
        }
    }

    fun pruneExpired(nowMs: Long = clock()) {
        synchronized(lock) {
            val keys = historyByKey.keys.toList()
            keys.forEach { key ->
                val list = historyByKey[key] ?: return@forEach
                pruneKeyLocked(key, list, nowMs)
                if (list.isEmpty()) {
                    historyByKey.remove(key)
                }
            }
            publishSnapshotLocked(nowMs)
        }
    }

    fun remainingCooldownMillis(key: String, nowMs: Long = clock()): Long {
        val until = _cooldownUntilByKey.value[key] ?: return 0L
        return (until - nowMs).coerceAtLeast(0L)
    }

    private fun pruneKeyLocked(key: String, list: MutableList<Long>, nowMs: Long) {
        val before = list.size
        list.removeAll { ts -> ts > nowMs || (nowMs - ts) >= burstWindowMs }
        if (list.size != before) {
            if (list.isEmpty()) {
                store.remove(key)
            } else {
                store.save(key, list)
            }
        }
    }

    private fun computeBurstUnlockLocked(list: List<Long>): Long {
        if (list.size < maxRefreshesPerWindow) return 0L
        val oldestActive = list[list.size - maxRefreshesPerWindow]
        return oldestActive + burstWindowMs
    }

    private fun computeActiveUnlockLocked(list: List<Long>, nowMs: Long): Long {
        val lastTs = list.lastOrNull() ?: return 0L
        val cooldownUntil = lastTs + cooldownMs
        val burstUntil = computeBurstUnlockLocked(list)
        val effectiveUntil = maxOf(cooldownUntil, burstUntil)
        return if (effectiveUntil > nowMs) effectiveUntil else 0L
    }

    private fun publishSnapshotLocked(nowMs: Long) {
        val next = LinkedHashMap<String, Long>()
        historyByKey.forEach { (key, list) ->
            val until = computeActiveUnlockLocked(list, nowMs)
            if (until > nowMs) {
                next[key] = until
            }
        }
        _cooldownUntilByKey.value = next
    }

    companion object {
        const val COOLDOWN_MS: Long = 60_000L
        const val BURST_WINDOW_MS: Long = 60L * 60_000L
        const val MAX_REFRESHES_PER_HOUR: Int = 6

        fun sipKey(accountId: String): String = "sip:$accountId"
        fun mizuKey(accountId: String): String = "mizu:$accountId"
        fun simKey(storageKey: String): String = "sim:$storageKey"

        fun formatCompactWait(remainingMillis: Long): String {
            val clamped = remainingMillis.coerceAtLeast(1_000L)
            return if (clamped < 60_000L) {
                val secs = ceil(clamped / 1000.0).toLong().coerceAtLeast(1L)
                "${secs}s"
            } else {
                val mins = ceil(clamped / 60_000.0).toLong().coerceAtLeast(1L)
                "${mins}m"
            }
        }

        fun formatWaitMessage(decision: Decision): String? = when (decision) {
            Decision.Allowed -> null
            is Decision.Cooldown -> {
                val wait = formatCompactWait(decision.remainingMillis)
                "Wait $wait before refreshing again"
            }
            is Decision.BurstLimitReached -> {
                val wait = formatCompactWait(decision.remainingMillis)
                "Refresh limit reached — try again in $wait"
            }
        }
    }
}
