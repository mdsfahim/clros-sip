package com.clros

import com.clros.data.ContactPhoneEntry
import com.clros.data.DeviceCacheSyncHelper
import com.clros.data.DevicePerformanceProfile
import com.clros.data.DevicePerformanceTier
import com.clros.data.local.CallDirection
import com.clros.data.local.CachedDeviceCallLogEntity
import android.app.Application
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class DeviceCacheSyncTest {

    @Test
    fun hasFingerprintChanged_returnsFalseWhenUnchangedAndCachePopulated() {
        val fp = DeviceCacheSyncHelper.formatFingerprint(count = 42, maxId = 900L, secondary = 12345L, rollingHash = 999L)
        assertFalse(
            DeviceCacheSyncHelper.hasFingerprintChanged(
                saved = fp,
                current = fp,
                cachedRowCount = 42
            )
        )
    }

    @Test
    fun hasFingerprintChanged_detectsAdditionsEditsDeletionsAndEmptyCache() {
        val base = DeviceCacheSyncHelper.formatFingerprint(count = 10, maxId = 50L, secondary = 100L, rollingHash = 777L)
        val added = DeviceCacheSyncHelper.formatFingerprint(count = 11, maxId = 51L, secondary = 101L, rollingHash = 888L)
        val edited = DeviceCacheSyncHelper.formatFingerprint(count = 10, maxId = 50L, secondary = 101L, rollingHash = 779L)
        val deleted = DeviceCacheSyncHelper.formatFingerprint(count = 9, maxId = 50L, secondary = 95L, rollingHash = 650L)

        assertTrue(DeviceCacheSyncHelper.hasFingerprintChanged(saved = base, current = added, cachedRowCount = 10))
        assertTrue(DeviceCacheSyncHelper.hasFingerprintChanged(saved = base, current = edited, cachedRowCount = 10))
        assertTrue(DeviceCacheSyncHelper.hasFingerprintChanged(saved = base, current = deleted, cachedRowCount = 10))
        assertTrue(DeviceCacheSyncHelper.hasFingerprintChanged(saved = base, current = base, cachedRowCount = 0))
        assertFalse(
            DeviceCacheSyncHelper.hasFingerprintChanged(
                saved = "0|0|0|0",
                current = "0|0|0|0",
                cachedRowCount = 0
            )
        )
        assertTrue(DeviceCacheSyncHelper.hasFingerprintChanged(saved = null, current = base, cachedRowCount = 10))
        assertTrue(DeviceCacheSyncHelper.hasFingerprintChanged(saved = base, current = null, cachedRowCount = 10))
    }

    @Test
    fun reconcileProvisionalCallLogs_keepsUncommittedAndDropsMatchedOrExpired() {
        val now = 1_700_000_000_000L
        val unmatchedRecent = DeviceCacheSyncHelper.createProvisionalSimCallEntity(
            number = "01711111111",
            displayName = "Alice",
            direction = CallDirection.MISSED,
            durationSeconds = 0,
            statusLabel = "Missed • 12s ring",
            timestampMillis = now - 5_000L,
            accountSlot = 1
        )
        val matchedRecent = DeviceCacheSyncHelper.createProvisionalSimCallEntity(
            number = "+8801822222222",
            displayName = "Bob",
            direction = CallDirection.INCOMING,
            durationSeconds = 45,
            statusLabel = "45s",
            timestampMillis = now - 10_000L,
            accountSlot = 1
        )
        val expiredOld = DeviceCacheSyncHelper.createProvisionalSimCallEntity(
            number = "01933333333",
            displayName = "Old",
            direction = CallDirection.OUTGOING,
            durationSeconds = 12,
            statusLabel = "12s",
            timestampMillis = now - DeviceCacheSyncHelper.PROVISIONAL_TTL_MILLIS - 1_000L,
            accountSlot = 1
        )

        val realCommitted = CachedDeviceCallLogEntity(
            id = -1_000_123L,
            number = "01822222222",
            displayName = "Bob",
            direction = CallDirection.INCOMING.name,
            durationSeconds = 45,
            statusLabel = "45s",
            timestampMillis = now - 8_000L,
            accountSlot = 1,
            isProvisional = false
        )

        val kept = DeviceCacheSyncHelper.reconcileProvisionalCallLogs(
            provisionalRows = listOf(unmatchedRecent, matchedRecent, expiredOld),
            realSystemLogs = listOf(realCommitted),
            nowMillis = now
        )

        assertEquals(1, kept.size)
        assertEquals(unmatchedRecent.id, kept.first().id)
        assertTrue(kept.first().isProvisional)
    }

    @Test
    fun phoneEntriesJson_roundTripsMultipleEntriesAndFallback() {
        val entries = listOf(
            ContactPhoneEntry("+8801711000000", "Mobile"),
            ContactPhoneEntry("02999888", "Work")
        )
        val json = DeviceCacheSyncHelper.serializePhoneEntries(entries)
        val parsed = DeviceCacheSyncHelper.deserializePhoneEntries(json, fallbackNumber = "000")
        assertEquals(entries, parsed)

        val fallback = DeviceCacheSyncHelper.deserializePhoneEntries("invalid-json", fallbackNumber = "01711000000")
        assertEquals(listOf(ContactPhoneEntry("01711000000", "Mobile")), fallback)
    }

    @Test
    fun phoneEntries_readsLegacyJsonArrayFallback() {
        val legacy = "[{\"n\":\"01711000000\",\"l\":\"Mobile\"},{\"n\":\"02999888\",\"l\":\"Work\"}]"
        val parsed = DeviceCacheSyncHelper.deserializePhoneEntries(legacy, fallbackNumber = "000")
        assertEquals(
            listOf(
                ContactPhoneEntry("01711000000", "Mobile"),
                ContactPhoneEntry("02999888", "Work")
            ),
            parsed
        )
    }

    @Test
    fun devicePerformanceProfile_classifiesEntryLevel6GbAsLowAndFlagshipAsHigh() {
        assertEquals(
            DevicePerformanceTier.LOW,
            DevicePerformanceProfile.classifyTier(
                isLowRamDevice = false,
                totalRamMb = 5800,
                memoryClassMb = 256,
                cpuCores = 8,
                maxCpuFreqMhz = 2300,
                isEntryLevelSoc = true
            )
        )
        assertEquals(
            DevicePerformanceTier.HIGH,
            DevicePerformanceProfile.classifyTier(
                isLowRamDevice = false,
                totalRamMb = 8192,
                memoryClassMb = 384,
                cpuCores = 8,
                maxCpuFreqMhz = 3200,
                isEntryLevelSoc = false
            )
        )
    }
}
