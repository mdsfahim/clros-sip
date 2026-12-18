package com.clros

import com.clros.data.backup.BackupCryptoCodec
import com.clros.data.backup.BackupFileNameFormatter
import com.clros.simbalance.AirtelArmOutcome
import com.clros.simbalance.AirtelUssdDialogAnalyzer
import com.clros.simbalance.AirtelUssdResult
import com.clros.simbalance.AirtelUssdSessionCoordinator
import com.clros.simbalance.BdSimOperator
import com.clros.simbalance.SimBalanceCheckMethod
import com.clros.simbalance.SimBalanceMode
import com.clros.simbalance.SimBalanceParser
import com.clros.simbalance.SimBalancePolicy
import com.clros.telecom.TelecomSimInfo
import com.clros.simbalance.SimChangeDetector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class BackupAndBanglalinkAndSimChangeTest {

    @Test
    fun backupFileNameFormatter_sanitizesAndFormatsAndDeduplicatesSafely() {
        assertEquals("clros_backup", BackupFileNameFormatter.sanitizeBaseName(null))
        assertEquals("clros_backup", BackupFileNameFormatter.sanitizeBaseName("   ...///   "))
        assertEquals("my_office_phone", BackupFileNameFormatter.sanitizeBaseName("../my/office phone.backup"))
        assertEquals("phone_backup_2026", BackupFileNameFormatter.sanitizeBaseName("phone\\backup<>2026"))

        val fixedMillis = 1_766_000_123_000L
        val expectedDate = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(fixedMillis))
        val expectedTime = SimpleDateFormat("HH-mm-ss", Locale.US).format(Date(fixedMillis))
        val formatted = BackupFileNameFormatter.formatTimestampedFileName("My Backup", fixedMillis)
        assertEquals("My_Backup_${expectedDate}_${expectedTime}.backup", formatted)

        val uniqueFirst = BackupFileNameFormatter.ensureUniqueFileName(
            formatted,
            emptySet()
        )
        assertEquals(formatted, uniqueFirst)

        val uniqueSecond = BackupFileNameFormatter.ensureUniqueFileName(
            formatted,
            setOf(formatted.lowercase(Locale.US))
        )
        assertTrue(uniqueSecond.endsWith("_1.backup"))
        assertFalse(uniqueSecond.equals(formatted, ignoreCase = true))
    }

    @Test
    fun backupPasswordValidation_enforcesMinLengthAndMatch() {
        assertNotNull(BackupCryptoCodec.validateExportPassword("", ""))
        assertNotNull(BackupCryptoCodec.validateExportPassword("123", "123"))
        assertNotNull(BackupCryptoCodec.validateExportPassword("1234", "1235"))
        assertNull(BackupCryptoCodec.validateExportPassword("1234", "1234"))
    }

    @Test
    fun banglalinkOfflineUssd_dualModeAndScreenshotParserMatchRequirements() {
        // Banglalink MUST keep Online MyBL as its default in ALL variants
        assertEquals(SimBalanceMode.ONLINE_API, BdSimOperator.BANGLALINK.defaultBalanceMode)
        assertTrue(BdSimOperator.BANGLALINK.supportsOnlineApi)

        if (BuildConfig.AIRTEL_ACCESSIBILITY_BETA) {
            assertTrue(BdSimOperator.BANGLALINK.supportsOfflineUssd)
            assertTrue(BdSimOperator.BANGLALINK.supportsDualMode)
            assertEquals("*124#", BdSimOperator.BANGLALINK.balanceUssd)
            assertEquals(
                SimBalanceCheckMethod.USSD,
                BdSimOperator.BANGLALINK.resolveCheckMethod(SimBalanceMode.OFFLINE_USSD)
            )
            assertEquals(
                SimBalanceCheckMethod.MYBL_API,
                BdSimOperator.BANGLALINK.resolveCheckMethod(null)
            )
            assertTrue(
                SimBalancePolicy.usesInteractiveAccessibilityUssd(
                    BdSimOperator.BANGLALINK,
                    SimBalanceMode.OFFLINE_USSD
                )
            )
            assertFalse(
                SimBalancePolicy.usesInteractiveAccessibilityUssd(
                    BdSimOperator.BANGLALINK,
                    SimBalanceMode.ONLINE_API
                )
            )
            // Interactive Banglalink *124# never batch-auto-refreshes when offline USSD mode is selected
            assertFalse(
                SimBalancePolicy.canBatchAutoRefresh(
                    BdSimOperator.BANGLALINK,
                    SimBalanceMode.OFFLINE_USSD
                )
            )
            assertTrue(
                SimBalancePolicy.canBatchAutoRefresh(
                    BdSimOperator.BANGLALINK,
                    SimBalanceMode.ONLINE_API
                )
            )
        } else {
            assertFalse(BdSimOperator.BANGLALINK.supportsOfflineUssd)
            assertFalse(BdSimOperator.BANGLALINK.supportsDualMode)
            assertEquals("", BdSimOperator.BANGLALINK.balanceUssd)
            assertEquals(
                SimBalanceCheckMethod.MYBL_API,
                BdSimOperator.BANGLALINK.resolveCheckMethod(SimBalanceMode.OFFLINE_USSD)
            )
        }

        // Exact Banglalink *124# dialog text from screenshot
        val screenshotText = """
            Send command
            Balance: 10.27 Tk. Exp: 02/11/2026.

            1)5GB-7 Days-50TK
            2)150MIN-30 Days-97Tk
            3)10GB-30 Days-150Tk
            4)Best Minute Internet Offers
        """.trimIndent()

        assertTrue(
            AirtelUssdDialogAnalyzer.isLikelyBalanceSummary(
                screenshotText,
                BdSimOperator.BANGLALINK
            )
        )
        // Promo menu without Balance line must NOT match Banglalink summary
        assertFalse(
            AirtelUssdDialogAnalyzer.isLikelyBalanceSummary(
                "1)5GB-7 Days-50TK\n2)150MIN-30 Days-97Tk",
                BdSimOperator.BANGLALINK
            )
        )

        val parsedBl = SimBalanceParser.parse(screenshotText, parsePacks = false)
        assertEquals("10.27", parsedBl.balance)
        assertEquals("02/11/2026", parsedBl.expiry)
        // Promo rows like 5GB / 150MIN MUST NOT be mistaken for active account packs
        assertNull(parsedBl.minutes)
        assertNull(parsedBl.dataPack)
        assertNull(parsedBl.smsPack)

        // Accessibility coordinator carries BdSimOperator.BANGLALINK cleanly
        AirtelUssdSessionCoordinator.cancelAll()
        try {
            val outcome = AirtelUssdSessionCoordinator.armSession(
                storageKey = "sub_21",
                subscriptionId = 21,
                slotIndex = 1,
                operator = BdSimOperator.BANGLALINK
            )
            assertTrue(outcome is AirtelArmOutcome.Armed)
            val armed = outcome as AirtelArmOutcome.Armed
            assertEquals(BdSimOperator.BANGLALINK, armed.session.operator)
            assertTrue(
                AirtelUssdSessionCoordinator.completeFromAccessibility(
                    token = armed.session.token,
                    rawText = screenshotText,
                    parsed = parsedBl,
                    dismissedCleanly = true
                )
            )
            val completed = kotlinx.coroutines.runBlocking { armed.deferred.await() } as AirtelUssdResult.Success
            assertEquals("10.27", completed.parsed.balance)
            assertEquals("02/11/2026", completed.parsed.expiry)
        } finally {
            AirtelUssdSessionCoordinator.cancelAll()
        }
    }

    @Test
    fun simChangeDetector_handlesFirstRunUpgradeTransientRadioAndLiveSwap() {
        val gpSim1 = TelecomSimInfo(
            slotIndex = 1,
            subscriptionId = 101,
            displayName = "Grameenphone",
            carrierName = "Grameenphone",
            mcc = "470",
            mnc = "01"
        )
        val blSim2 = TelecomSimInfo(
            slotIndex = 2,
            subscriptionId = 202,
            displayName = "Banglalink",
            carrierName = "Banglalink",
            mcc = "470",
            mnc = "03"
        )
        val robiSim2 = TelecomSimInfo(
            slotIndex = 2,
            subscriptionId = 303,
            displayName = "Robi",
            carrierName = "Robi",
            mcc = "470",
            mnc = "02"
        )

        // 1. Fresh install (no baseline, no legacy) -> seeds silently with no prompt
        val freshEval = SimChangeDetector.evaluate(
            hasBaseline = false,
            knownSimOperators = emptyMap(),
            legacyStoredOperators = emptyMap(),
            currentSims = listOf(gpSim1, blSim2)
        )
        assertNull(freshEval.prompt)
        assertEquals(
            mapOf("sub_101" to BdSimOperator.GRAMEENPHONE, "sub_202" to BdSimOperator.BANGLALINK),
            freshEval.seedBaselineToSave
        )

        // 2. Upgrade from older app version with matching legacyStoredOperators -> seeds silently
        val upgradeSameSims = SimChangeDetector.evaluate(
            hasBaseline = false,
            knownSimOperators = emptyMap(),
            legacyStoredOperators = mapOf("sub_101" to BdSimOperator.GRAMEENPHONE),
            currentSims = listOf(gpSim1)
        )
        assertNull(upgradeSameSims.prompt)
        assertEquals(mapOf("sub_101" to BdSimOperator.GRAMEENPHONE), upgradeSameSims.seedBaselineToSave)

        // 3. Transient empty radio frame ("No service") must not trigger false SIM change prompt
        val transientEmptySim = TelecomSimInfo(
            slotIndex = 1,
            subscriptionId = 101,
            displayName = "SIM 1",
            carrierName = "No service"
        )
        val transientEval = SimChangeDetector.evaluate(
            hasBaseline = true,
            knownSimOperators = mapOf("sub_101" to BdSimOperator.GRAMEENPHONE),
            legacyStoredOperators = emptyMap(),
            currentSims = listOf(transientEmptySim)
        )
        assertNull(transientEval.prompt)
        assertNull(transientEval.seedBaselineToSave)

        // 4. Existing baseline with same SIMs -> no prompt
        val unchangedEval = SimChangeDetector.evaluate(
            hasBaseline = true,
            knownSimOperators = mapOf("sub_101" to BdSimOperator.GRAMEENPHONE, "sub_202" to BdSimOperator.BANGLALINK),
            legacyStoredOperators = emptyMap(),
            currentSims = listOf(gpSim1, blSim2)
        )
        assertNull(unchangedEval.prompt)

        // 5. Swap SIM 2 from Banglalink (sub_202) to Robi (sub_303) -> prompt highlights only SIM 2
        val swapEval = SimChangeDetector.evaluate(
            hasBaseline = true,
            knownSimOperators = mapOf("sub_101" to BdSimOperator.GRAMEENPHONE, "sub_202" to BdSimOperator.BANGLALINK),
            legacyStoredOperators = emptyMap(),
            currentSims = listOf(gpSim1, robiSim2)
        )
        val prompt = swapEval.prompt
        assertNotNull(prompt)
        assertEquals(setOf("sub_303"), prompt?.focusedKeys)
        assertEquals(1, prompt?.newSims?.size)
        assertEquals(BdSimOperator.ROBI, prompt?.newSims?.firstOrNull()?.operator)
        assertTrue(prompt?.headlineSimNames?.contains("SIM 2") == true)
        assertTrue(prompt?.headlineSimNames?.contains("Robi") == true)

        // 6. Dual-SIM both new -> headline lists both
        val bothNewEval = SimChangeDetector.evaluate(
            hasBaseline = true,
            knownSimOperators = mapOf("sub_99" to BdSimOperator.TELETALK),
            legacyStoredOperators = emptyMap(),
            currentSims = listOf(gpSim1, blSim2)
        )
        assertEquals(setOf("sub_101", "sub_202"), bothNewEval.prompt?.focusedKeys)
        assertEquals(2, bothNewEval.prompt?.newSims?.size)
    }
}
