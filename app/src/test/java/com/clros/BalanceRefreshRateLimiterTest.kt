package com.clros

import com.clros.sip.BalanceRefreshRateLimiter
import com.clros.sip.InMemoryBalanceRefreshTimestampStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BalanceRefreshRateLimiterTest {

    @Test
    fun enforcesSixtySecondCooldownPerCardAndFormatsWaitMessage() {
        var now = 1_000_000L
        val limiter = BalanceRefreshRateLimiter(
            store = InMemoryBalanceRefreshTimestampStore(),
            clock = { now }
        )
        val sipKey = BalanceRefreshRateLimiter.sipKey("acc_1")

        // First manual refresh is allowed
        assertEquals(BalanceRefreshRateLimiter.Decision.Allowed, limiter.tryAcquire(sipKey))
        assertEquals(60_000L, limiter.remainingCooldownMillis(sipKey, now))

        // Immediate repeat tap 18 seconds later is blocked with 42s remaining
        now += 18_000L
        val blocked = limiter.tryAcquire(sipKey)
        assertTrue(blocked is BalanceRefreshRateLimiter.Decision.Cooldown)
        val cooldown = blocked as BalanceRefreshRateLimiter.Decision.Cooldown
        assertEquals(42_000L, cooldown.remainingMillis)
        assertEquals(
            "Wait 42s before refreshing again",
            BalanceRefreshRateLimiter.formatWaitMessage(cooldown)
        )

        // Exactly at 60s elapsed, refresh is allowed again
        now += 42_000L
        assertEquals(BalanceRefreshRateLimiter.Decision.Allowed, limiter.tryAcquire(sipKey))
        assertNull(BalanceRefreshRateLimiter.formatWaitMessage(BalanceRefreshRateLimiter.Decision.Allowed))
    }

    @Test
    fun isolatesCooldownsAcrossSipMizuAndSimCards() {
        val now = 2_000_000L
        val limiter = BalanceRefreshRateLimiter(
            store = InMemoryBalanceRefreshTimestampStore(),
            clock = { now }
        )

        val sipA = BalanceRefreshRateLimiter.sipKey("acc_a")
        val sipB = BalanceRefreshRateLimiter.sipKey("acc_b")
        val mizuA = BalanceRefreshRateLimiter.mizuKey("acc_a")
        val sim1 = BalanceRefreshRateLimiter.simKey("sim_1")

        assertEquals(BalanceRefreshRateLimiter.Decision.Allowed, limiter.tryAcquire(sipA))
        assertTrue(limiter.tryAcquire(sipA) is BalanceRefreshRateLimiter.Decision.Cooldown)

        // Other cards remain completely unaffected
        assertEquals(BalanceRefreshRateLimiter.Decision.Allowed, limiter.tryAcquire(sipB))
        assertEquals(BalanceRefreshRateLimiter.Decision.Allowed, limiter.tryAcquire(mizuA))
        assertEquals(BalanceRefreshRateLimiter.Decision.Allowed, limiter.tryAcquire(sim1))
    }

    @Test
    fun enforcesRollingSixPerHourBurstLimitAndUnlocksAfterOldestExpires() {
        var now = 10_000_000L
        val limiter = BalanceRefreshRateLimiter(
            store = InMemoryBalanceRefreshTimestampStore(),
            clock = { now }
        )
        val simKey = BalanceRefreshRateLimiter.simKey("sim_slot_1")
        val firstTapTime = now

        // 6 refreshes spaced 2 minutes apart all succeed
        repeat(BalanceRefreshRateLimiter.MAX_REFRESHES_PER_HOUR) { idx ->
            assertEquals(
                "Refresh #${idx + 1} should be allowed",
                BalanceRefreshRateLimiter.Decision.Allowed,
                limiter.tryAcquire(simKey)
            )
            now += 2L * 60_000L
        }

        // 7th refresh after 2 more minutes (12m total elapsed) hits the rolling hourly cap
        val blocked = limiter.tryAcquire(simKey)
        assertTrue(
            "Expected BurstLimitReached but got $blocked",
            blocked is BalanceRefreshRateLimiter.Decision.BurstLimitReached
        )
        val burst = blocked as BalanceRefreshRateLimiter.Decision.BurstLimitReached
        val expectedRemaining = (firstTapTime + BalanceRefreshRateLimiter.BURST_WINDOW_MS) - now
        assertEquals(expectedRemaining, burst.remainingMillis)
        assertEquals(
            "Refresh limit reached — try again in 48m",
            BalanceRefreshRateLimiter.formatWaitMessage(burst)
        )

        // Once the first tap ages past 60 minutes, a new refresh is allowed
        now = firstTapTime + BalanceRefreshRateLimiter.BURST_WINDOW_MS
        assertEquals(BalanceRefreshRateLimiter.Decision.Allowed, limiter.tryAcquire(simKey))
    }

    @Test
    fun rejectedTapsNeverConsumeHourlyQuotaOrExtendCooldown() {
        var now = 20_000_000L
        val limiter = BalanceRefreshRateLimiter(
            store = InMemoryBalanceRefreshTimestampStore(),
            clock = { now }
        )
        val key = BalanceRefreshRateLimiter.sipKey("acc_spam")

        assertEquals(BalanceRefreshRateLimiter.Decision.Allowed, limiter.tryAcquire(key))
        val originalUntil = limiter.cooldownUntilByKey.value[key]

        // Hammer 20 rejected taps within the 60s window
        repeat(20) {
            now += 1_000L
            val res = limiter.tryAcquire(key)
            assertTrue(res is BalanceRefreshRateLimiter.Decision.Cooldown)
            assertEquals(originalUntil, limiter.cooldownUntilByKey.value[key])
        }

        // Advance past the original 60s mark; all 5 remaining hourly slots must still be available
        now = originalUntil!!
        repeat(BalanceRefreshRateLimiter.MAX_REFRESHES_PER_HOUR - 1) {
            assertEquals(BalanceRefreshRateLimiter.Decision.Allowed, limiter.tryAcquire(key))
            now += BalanceRefreshRateLimiter.COOLDOWN_MS
        }

        // Now 6 real refreshes have happened, so the 7th is blocked by the burst cap
        assertTrue(limiter.tryAcquire(key) is BalanceRefreshRateLimiter.Decision.BurstLimitReached)
    }

    @Test
    fun persistsCooldownAndBurstHistoryAcrossInstancesAndPrunesExpiredEntries() {
        var now = 30_000_000L
        val sharedStore = InMemoryBalanceRefreshTimestampStore()
        val key = BalanceRefreshRateLimiter.mizuKey("acc_mizu")

        val firstInstance = BalanceRefreshRateLimiter(store = sharedStore, clock = { now })
        assertEquals(BalanceRefreshRateLimiter.Decision.Allowed, firstInstance.tryAcquire(key))

        // Simulate app restart 25 seconds later
        now += 25_000L
        val restartedInstance = BalanceRefreshRateLimiter(store = sharedStore, clock = { now })
        val blocked = restartedInstance.tryAcquire(key)
        assertTrue(blocked is BalanceRefreshRateLimiter.Decision.Cooldown)
        assertEquals(35_000L, (blocked as BalanceRefreshRateLimiter.Decision.Cooldown).remainingMillis)

        // Advance past cooldown and prune expired snapshot entries
        now += 36_000L
        restartedInstance.pruneExpired(now)
        assertTrue(restartedInstance.cooldownUntilByKey.value.isEmpty())
    }
}
