package com.clros

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.clros.callerid.CallerIdPrefs
import com.clros.callerid.SpamHandlingMode
import com.clros.data.SecureSessionStore
import com.clros.data.SipNotificationDisplayMode
import com.clros.data.backup.BackupAppSettings
import com.clros.data.backup.BackupAudioCodecPref
import com.clros.data.backup.BackupCallLogItem
import com.clros.data.backup.BackupCategories
import com.clros.data.backup.BackupCryptoCodec
import com.clros.data.backup.BackupEnvelopeMetadata
import com.clros.data.backup.BackupFileEntry
import com.clros.data.backup.BackupLocationConfig
import com.clros.data.backup.BackupOpenResult
import com.clros.data.backup.BackupPayload
import com.clros.data.backup.BackupRestoreCandidate
import com.clros.data.backup.BackupRestoreMode
import com.clros.data.backup.BackupRestoreRepository
import com.clros.data.backup.BackupSipAccountItem
import com.clros.data.backup.BackupStorageGateway
import com.clros.data.backup.BackupUiState
import com.clros.data.local.AppDatabase
import com.clros.data.local.CallLogEntity
import com.clros.security.AppCryptoVault
import com.clros.simbalance.BdSimOperator
import com.clros.simbalance.DetectedNewSimInfo
import com.clros.simbalance.PendingSimChangePrompt
import com.clros.simbalance.SimBalanceConsent
import com.clros.simbalance.SimBalanceMode
import com.clros.sip.AppCallingMode
import com.clros.sip.MizuBalanceStore
import com.clros.sip.SipAccountConfig
import com.clros.sip.SipBalanceConsent
import com.clros.sip.SipTransportProtocol
import com.clros.telecom.TelecomSimInfo
import com.clros.ui.components.SimChangeDetectorTopBanner
import com.clros.ui.components.SimOperatorPickerDialog
import com.clros.ui.screens.BackupRestoreScreen
import com.clros.ui.theme.CLrosSipTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class BackupAndSimChangeRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `backupCryptoCodec seals opens selectively and rejects wrong password or tampered header`() {
        val fullPayload = BackupPayload(
            categories = BackupCategories(callLogs = true, sipAccounts = true, appSettings = true),
            callLogs = listOf(
                BackupCallLogItem(
                    number = "+8801712345678",
                    displayName = "Alice",
                    direction = "OUTGOING",
                    durationSeconds = 95,
                    statusLabel = "1m 35s",
                    timestampMillis = 1_766_000_000_000L,
                    accountSlot = 1,
                    isCdrImported = true,
                    cdrUuid = "cdr-uuid-1"
                )
            ),
            sipAccounts = listOf(
                BackupSipAccountItem(
                    id = "acc_1",
                    displayName = "Office",
                    username = "09649000011",
                    authUsername = "09649000011",
                    password = "sipSecretPassword!",
                    serverDomain = "sip.example.com",
                    serverPort = 5060,
                    outboundProxy = "proxy.example.com",
                    transport = "TLS",
                    receiveIncomingCalls = true,
                    keepAliveInBackground = false,
                    isPaused = true,
                    billingPasswordOverride = "billPass99",
                    balanceConsent = "GRANTED",
                    mizuApiUrl = "https://billing.example.com/api"
                )
            ),
            appSettings = BackupAppSettings(
                callingMode = "DEFAULT_DIALER_PLUS_SIP",
                sipFeatureEnabled = true,
                universalSipBalanceEnabled = true,
                sipNotificationDisplayMode = "BALANCE",
                showSimBalanceOnNotification = true,
                includeSimPacksOnNotification = false,
                autoRecordCalls = true,
                noiseCancellationEnabled = true,
                audioCodecs = listOf(BackupAudioCodecPref("opus", 48000, 2, true)),
                dialpadHeightScale = 1.15f,
                simBalanceConsent = "ENABLED",
                simOperatorSelections = mapOf("sub_1" to "BANGLALINK"),
                simBalanceModes = mapOf("sub_1" to "ONLINE_API"),
                blockedNumbers = listOf("01900000000"),
                spamNumbers = listOf("01800000000"),
                callerIdAutoLookup = true,
                callerIdSpamMode = "WARN_ONLY",
                callerIdCountryIso = "BD"
            )
        )

        val encoded = BackupCryptoCodec.sealPayload(
            payload = fullPayload,
            password = "StrongPass#2026",
            appVersion = "1.2.10beta",
            createdAtMillis = 1_766_000_555_000L,
            iterations = 10_000
        )

        // Wrong password fails cleanly with wrongPassword = true
        val wrong = BackupCryptoCodec.openPayload(encoded, "WrongPass!")
        assertTrue(wrong is BackupOpenResult.Failure)
        assertTrue((wrong as BackupOpenResult.Failure).wrongPassword)

        // Tampering createdAtMillis breaks GCM AAD binding
        val tampered = encoded.replace("1766000555000", "1766000555001")
        val tamperedOpen = BackupCryptoCodec.openPayload(tampered, "StrongPass#2026")
        assertTrue(tamperedOpen is BackupOpenResult.Failure)
        assertTrue((tamperedOpen as BackupOpenResult.Failure).wrongPassword)

        // Corrupt JSON / unsupported magic
        assertNull(BackupCryptoCodec.parseEnvelopeMetadata("{not-json"))
        assertTrue(BackupCryptoCodec.openPayload("""{"magic":"OTHER"}""", "StrongPass#2026") is BackupOpenResult.Failure)

        // Valid password recovers all 3 categories intact
        val opened = BackupCryptoCodec.openPayload(encoded, "StrongPass#2026") as BackupOpenResult.Success
        assertEquals(1, opened.metadata.callLogCount)
        assertEquals(1, opened.metadata.sipAccountCount)
        assertTrue(opened.metadata.hasAppSettings)
        assertEquals("sipSecretPassword!", opened.payload.sipAccounts.first().password)
        assertEquals("billPass99", opened.payload.sipAccounts.first().billingPasswordOverride)
        assertTrue(opened.payload.sipAccounts.first().isPaused)
        assertEquals("BANGLALINK", opened.payload.appSettings?.simOperatorSelections?.get("sub_1"))

        // Selective export: SIP accounts ONLY
        val sipOnlyEncoded = BackupCryptoCodec.sealPayload(
            payload = fullPayload.copy(
                categories = BackupCategories(callLogs = false, sipAccounts = true, appSettings = false),
                callLogs = emptyList(),
                appSettings = null
            ),
            password = "SipOnlyPass",
            appVersion = "1.2.10beta",
            iterations = 10_000
        )
        val sipOnlyOpened = BackupCryptoCodec.openPayload(sipOnlyEncoded, "SipOnlyPass") as BackupOpenResult.Success
        assertFalse(sipOnlyOpened.payload.categories.callLogs)
        assertTrue(sipOnlyOpened.payload.categories.sipAccounts)
        assertFalse(sipOnlyOpened.payload.categories.appSettings)
        assertTrue(sipOnlyOpened.payload.callLogs.isEmpty())
        assertEquals(1, sipOnlyOpened.payload.sipAccounts.size)
        assertNull(sipOnlyOpened.payload.appSettings)
    }

    @Test
    fun `backupStorageGateway marks unreadable or corrupt picked files cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val badFile = File(context.cacheDir, "corrupt_${System.nanoTime()}.backup").apply {
            writeText("not-a-valid-backup-json")
        }
        try {
            val badEntry = BackupStorageGateway.inspectPickedBackupEntry(context, Uri.fromFile(badFile))
            assertTrue(badEntry.isCorruptOrUnsupported)

            val missingFile = File(context.cacheDir, "missing_${System.nanoTime()}.backup")
            val missingEntry = BackupStorageGateway.inspectPickedBackupEntry(context, Uri.fromFile(missingFile))
            assertTrue(missingEntry.isCorruptOrUnsupported)
        } finally {
            badFile.delete()
        }
    }

    @Test
    fun `backupRestoreRepository applies Merge and Replace across Room SIP and Settings`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = AppDatabase.getInstance(context)
        val dao = db.callLogDao()
        val sessionStore = SecureSessionStore(context)
        val mizuStore = MizuBalanceStore(context)
        val callerIdPrefs = CallerIdPrefs(context)
        val repo = BackupRestoreRepository(context)

        // Seed existing data
        dao.clearAll()
        dao.insertCallLog(
            CallLogEntity(
                number = AppCryptoVault.encrypt("01711111111"),
                displayName = AppCryptoVault.encryptNullable("Existing User"),
                direction = "INCOMING",
                durationSeconds = 40,
                statusLabel = AppCryptoVault.encrypt("0m 40s"),
                timestampMillis = 1_766_000_000_000L,
                accountSlot = 1
            )
        )
        sessionStore.saveAccounts(
            listOf(
                SipAccountConfig(
                    id = "existing_acc",
                    displayName = "Existing",
                    username = "1001",
                    password = "pw1",
                    serverDomain = "old.example.com",
                    transport = SipTransportProtocol.UDP
                )
            ),
            rememberMe = true
        )
        sessionStore.setCallingMode(AppCallingMode.ONLY_SIP)
        sessionStore.setSipNotificationDisplayMode(SipNotificationDisplayMode.PROVIDER_NAME)

        val incomingPayload = BackupPayload(
            categories = BackupCategories(callLogs = true, sipAccounts = true, appSettings = true),
            callLogs = listOf(
                // Duplicate of existing log (should skip on MERGE)
                BackupCallLogItem(
                    number = "01711111111",
                    displayName = "Existing User",
                    direction = "INCOMING",
                    durationSeconds = 40,
                    statusLabel = "0m 40s",
                    timestampMillis = 1_766_000_005_000L,
                    accountSlot = 1
                ),
                // Brand new log (should insert)
                BackupCallLogItem(
                    number = "01822222222",
                    displayName = "New Backup Contact",
                    direction = "OUTGOING",
                    durationSeconds = 75,
                    statusLabel = "1m 15s",
                    timestampMillis = 1_766_000_900_000L,
                    accountSlot = 2
                )
            ),
            sipAccounts = listOf(
                BackupSipAccountItem(
                    id = "restored_acc",
                    displayName = "Restored SIP",
                    username = "2002",
                    password = "pw2",
                    serverDomain = "new.example.com",
                    serverPort = 5061,
                    transport = "TLS",
                    isPaused = false,
                    billingPasswordOverride = "bill2",
                    balanceConsent = "GRANTED",
                    mizuApiUrl = "https://mizu.new.example/bal"
                )
            ),
            appSettings = BackupAppSettings(
                callingMode = "DEFAULT_DIALER_PLUS_SIP",
                sipNotificationDisplayMode = "BALANCE",
                simBalanceConsent = "ENABLED",
                simBalanceModes = mapOf("sub_7" to "OFFLINE_USSD"),
                blockedNumbers = listOf("01912345678"),
                callerIdSpamMode = "SILENCE"
            )
        )

        // 1. MERGE keeps existing + adds new without duplicating existing log
        val mergeSummary = repo.applyRestoredPayload(incomingPayload, BackupRestoreMode.MERGE)
        assertEquals(1, mergeSummary.restoredCallLogs)
        assertEquals(1, mergeSummary.skippedDuplicateCallLogs)
        assertEquals(1, mergeSummary.restoredSipAccounts)
        assertTrue(mergeSummary.restoredSettings)
        assertEquals(2, dao.getAllCallLogsOnce().size)
        assertEquals(2, sessionStore.getSavedSession()?.accounts?.size)
        assertEquals(AppCallingMode.DEFAULT_DIALER_PLUS_SIP, sessionStore.getCallingMode())
        assertEquals(SipNotificationDisplayMode.BALANCE, sessionStore.getSipNotificationDisplayMode())
        assertEquals(SimBalanceConsent.ENABLED, sessionStore.getSimBalanceConsent())
        assertEquals("https://mizu.new.example/bal", mizuStore.getApiUrl("restored_acc"))
        assertEquals(SpamHandlingMode.SILENCE, callerIdPrefs.getSpamHandlingMode())

        // 2. REPLACE wipes prior Room logs and prior SIP accounts cleanly
        val replaceSummary = repo.applyRestoredPayload(incomingPayload, BackupRestoreMode.REPLACE)
        assertEquals(2, replaceSummary.restoredCallLogs)
        assertEquals(1, replaceSummary.restoredSipAccounts)
        assertEquals(2, dao.getAllCallLogsOnce().size)
        val accountsAfterReplace = sessionStore.getSavedSession()?.accounts.orEmpty()
        assertEquals(1, accountsAfterReplace.size)
        assertEquals("restored_acc", accountsAfterReplace.first().id)

        dao.clearAll()
        sessionStore.clearSession()
    }

    @Test
    fun `backupRestoreScreen toggles categories disables create when none selected and opens dialogs`() {
        var callLogsChecked = true
        var sipChecked = true
        var settingsChecked = true
        var createClicked = false
        var unlockedEntry: BackupFileEntry? = null

        val sampleEntry = BackupFileEntry(
            uriString = "content://backups/1",
            fileName = "clros_backup_2026-12-18_10-30-00.backup",
            displayPath = "Documents/CLros Phone/Backup/clros_backup_2026-12-18_10-30-00.backup",
            sizeBytes = 2048L,
            lastModifiedMillis = 1_766_000_000_000L,
            metadata = BackupEnvelopeMetadata(
                formatVersion = 1,
                createdAtMillis = 1_766_000_000_000L,
                appVersion = "1.2.10beta",
                categories = BackupCategories(callLogs = true, sipAccounts = true, appSettings = false),
                callLogCount = 12,
                sipAccountCount = 2,
                hasAppSettings = false
            )
        )

        composeTestRule.setContent {
            CLrosSipTheme {
                val categories = BackupCategories(
                    callLogs = callLogsChecked,
                    sipAccounts = sipChecked,
                    appSettings = settingsChecked
                )
                BackupRestoreScreen(
                    state = BackupUiState(
                        categories = categories,
                        locationConfig = BackupLocationConfig(),
                        previousBackups = listOf(sampleEntry)
                    ),
                    onBack = {},
                    onToggleCallLogs = { callLogsChecked = it },
                    onToggleSipAccounts = { sipChecked = it },
                    onToggleAppSettings = { settingsChecked = it },
                    onBaseNameChange = {},
                    onChooseFolder = {},
                    onResetFolder = {},
                    onOpenCreatePasswordDialog = { createClicked = true },
                    onDismissCreatePasswordDialog = {},
                    onConfirmBackupPassword = {},
                    onRefreshList = {},
                    onPickExternalBackup = {},
                    onRequestUnlockBackup = { unlockedEntry = it },
                    onDismissUnlockDialog = {},
                    onSubmitUnlockPassword = {},
                    onDismissRestoreModeDialog = {},
                    onConfirmRestoreMode = {},
                    onRequestDeleteBackup = {},
                    onDismissDeleteDialog = {},
                    onConfirmDeleteBackup = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("backup_checkbox_call_logs").assertIsOn()
        composeTestRule.onNodeWithTag("backup_checkbox_sip_accounts").assertIsOn()
        composeTestRule.onNodeWithTag("backup_checkbox_app_settings").assertIsOn()
        composeTestRule.onNodeWithTag("backup_create_button").assertIsEnabled()

        // Deselect all 3 -> Create button becomes disabled
        composeTestRule.onNodeWithTag("backup_checkbox_call_logs").performClick()
        composeTestRule.onNodeWithTag("backup_checkbox_sip_accounts").performClick()
        composeTestRule.onNodeWithTag("backup_checkbox_app_settings").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("backup_checkbox_call_logs").assertIsOff()
        composeTestRule.onNodeWithTag("backup_create_button").assertIsNotEnabled()
        assertFalse(createClicked)

        // Restore CTA on previous backup card triggers callback
        composeTestRule.onNodeWithTag("backup_entry_restore_0").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(sampleEntry.fileName, unlockedEntry?.fileName)
    }

    @Test
    fun `simChangeDetectorTopBanner and picker highlight detected SIM and offline balance options`() {
        var accepted = false
        var declined = false
        val newSim = TelecomSimInfo(
            slotIndex = 2,
            subscriptionId = 55,
            displayName = "Banglalink",
            carrierName = "Banglalink",
            mcc = "470",
            mnc = "03"
        )
        val existingSim = TelecomSimInfo(
            slotIndex = 1,
            subscriptionId = 44,
            displayName = "Grameenphone",
            carrierName = "Grameenphone",
            mcc = "470",
            mnc = "01"
        )
        val prompt = PendingSimChangePrompt(
            newSims = listOf(
                DetectedNewSimInfo(
                    storageKey = "sub_55",
                    slotIndex = 2,
                    carrierLabel = "Banglalink",
                    operator = BdSimOperator.BANGLALINK
                )
            )
        )

        composeTestRule.setContent {
            CLrosSipTheme {
                SimChangeDetectorTopBanner(
                    prompt = prompt,
                    onAcceptYes = { accepted = true },
                    onDeclineNo = { declined = true }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("sim_change_detector_banner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("sim_change_banner_yes").performClick()
        composeTestRule.onNodeWithTag("sim_change_banner_no").performClick()
        assertTrue(accepted)
        assertTrue(declined)

        // Verify Picker highlights the newly detected SIM first with "New" badge
        composeTestRule.setContent {
            CLrosSipTheme {
                SimOperatorPickerDialog(
                    activeSims = listOf(existingSim, newSim),
                    draftOperators = mapOf(
                        "sub_44" to BdSimOperator.GRAMEENPHONE,
                        "sub_55" to BdSimOperator.BANGLALINK
                    ),
                    draftModes = mapOf(
                        "sub_44" to SimBalanceMode.OFFLINE_USSD,
                        "sub_55" to BdSimOperator.BANGLALINK.defaultBalanceMode
                    ),
                    highlightedNewSimKeys = setOf("sub_55"),
                    highlightedHeadline = "SIM 2 · Banglalink",
                    onSaveAndContinue = {},
                    onDismiss = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("sim_operator_picker_change_banner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("sim_picker_new_badge_2").assertIsDisplayed()
        if (BuildConfig.AIRTEL_ACCESSIBILITY_BETA) {
            composeTestRule.onNodeWithTag("sim_mode_offline_2").assertIsDisplayed()
            composeTestRule.onNodeWithTag("sim_mode_online_2").assertIsDisplayed()
        } else {
            composeTestRule.onNodeWithText("Online only (MyBL)", substring = true).assertIsDisplayed()
        }
    }
}
