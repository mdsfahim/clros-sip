package com.clros

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.clros.callerid.CallerIdEntry
import com.clros.callerid.CallerIdLookupState
import com.clros.callerid.CallerIdOtpStage
import com.clros.callerid.CallerIdPrefs
import com.clros.callerid.CallerIdRepository
import com.clros.callerid.CallerIdSessionState
import com.clros.callerid.SpamHandlingMode
import com.clros.data.DualSimCallButtonStyle
import com.clros.data.local.CallDirection
import com.clros.data.local.CallLogEntity
import com.clros.simbalance.BdSimOperator
import com.clros.simbalance.SimBalanceStatus
import com.clros.simbalance.SimBalanceUiState
import com.clros.sip.AppCallingMode
import com.clros.sip.BalanceRefreshRateLimiter
import com.clros.sip.CallPhase
import com.clros.sip.CallUiState
import com.clros.sip.SipAccountBillingUiState
import com.clros.sip.SipAccountConfig
import com.clros.sip.SipAccountRuntimeState
import com.clros.sip.SipAccountStatus
import com.clros.sip.SipBalanceConsent
import com.clros.sip.SipBillingProvider
import com.clros.sip.SipConnectionState
import com.clros.ui.DialerUiState
import com.clros.ui.screens.ActiveCallScreen
import com.clros.ui.screens.BalanceOverviewScreen
import com.clros.ui.screens.CallerIdSpamScreen
import com.clros.ui.screens.DialerMainScreen
import com.clros.ui.screens.IncomingCallScreen
import com.clros.ui.screens.SettingsScreen
import com.clros.ui.theme.AppColorSource
import com.clros.ui.theme.AppCustomColorShade
import com.clros.ui.theme.AppThemeMode
import com.clros.ui.theme.CLrosSipTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class CallerIdAndBalanceRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun callerIdSpamScreenShowsRoleCardSpamModesAndManualSpamResult() {
        var requestedRole = false
        var selectedSpamMode: SpamHandlingMode? = null
        val spamEntry = CallerIdEntry(
            normalizedKey = "+8801712345678",
            displayNumber = "+8801712345678",
            callerName = "Promo Robocall",
            address = "Dhaka, BD",
            isSpam = true,
            spamType = "Telemarketer",
            spamScore = 31
        )

        composeRule.setContent {
            CLrosSipTheme {
                CallerIdSpamScreen(
                    sessionState = CallerIdSessionState(
                        isLoggedIn = true,
                        phoneNumber = "1700000000",
                        countryIso = "BD",
                        dialingCode = 880,
                        autoLookupEnabled = true,
                        spamHandlingMode = SpamHandlingMode.WARN,
                        hasClientSecret = true
                    ),
                    otpStage = CallerIdOtpStage.Idle,
                    lookupState = CallerIdLookupState.Result(entry = spamEntry, fromCache = false),
                    cachedEntries = listOf(spamEntry),
                    supportsCallScreeningRole = true,
                    isDefaultCallScreeningApp = false,
                    onRefreshCallScreeningRole = {},
                    onRequestCallScreeningRole = { requestedRole = true },
                    onSelectCountry = { _, _ -> },
                    onRequestOtp = { _, _, _ -> },
                    onVerifyOtp = {},
                    onSignInWithManualToken = { null },
                    onSaveClientConfig = { _, _, _ -> null },
                    onResetClientConfig = {},
                    onRetryAfterUpgradePause = {},
                    onSignOut = {},
                    onSetAutoLookupEnabled = {},
                    onSetSpamHandlingMode = { selectedSpamMode = it },
                    onLookupNumber = { _, _ -> },
                    onCallNumber = {},
                    onDeleteCachedEntry = {},
                    onClearCache = {},
                    onBack = {}
                )
            }
        }

        composeRule.onNodeWithTag("caller_id_role_request_button")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        assertTrue(requestedRole)

        composeRule.onNodeWithTag("spam_mode_silence")
            .performScrollTo()
            .performClick()
        assertEquals(SpamHandlingMode.SILENCE, selectedSpamMode)

        composeRule.onNodeWithTag("caller_id_search_result_card")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("Promo Robocall")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun callerIdProtectionHubSignedInPromotesInstantSearchAndTopBarSignOut() {
        var lookedUpNumber: String? = null
        var signedOut = false

        composeRule.setContent {
            CLrosSipTheme {
                CallerIdSpamScreen(
                    sessionState = CallerIdSessionState(
                        isLoggedIn = true,
                        phoneNumber = "1700000000",
                        countryIso = "BD",
                        dialingCode = 880,
                        autoLookupEnabled = true,
                        spamHandlingMode = SpamHandlingMode.WARN,
                        hasClientSecret = true
                    ),
                    otpStage = CallerIdOtpStage.Idle,
                    lookupState = CallerIdLookupState.Idle,
                    cachedEntries = emptyList(),
                    supportsCallScreeningRole = true,
                    isDefaultCallScreeningApp = true,
                    onRefreshCallScreeningRole = {},
                    onRequestCallScreeningRole = {},
                    onSelectCountry = { _, _ -> },
                    onRequestOtp = { _, _, _ -> },
                    onVerifyOtp = {},
                    onSignInWithManualToken = { null },
                    onSaveClientConfig = { _, _, _ -> null },
                    onResetClientConfig = {},
                    onRetryAfterUpgradePause = {},
                    onSignOut = { signedOut = true },
                    onSetAutoLookupEnabled = {},
                    onSetSpamHandlingMode = {},
                    onLookupNumber = { query, _ -> lookedUpNumber = query },
                    onCallNumber = {},
                    onDeleteCachedEntry = {},
                    onClearCache = {},
                    onBack = {}
                )
            }
        }

        // Top-bar sign-out pill and promoted instant search pill are immediately reachable
        composeRule.onNodeWithTag("caller_id_search_input")
            .performScrollTo()
            .assertIsDisplayed()
            .performTextInput("+8801712345678")

        composeRule.onNodeWithTag("caller_id_search_clear_button").assertIsDisplayed()
        composeRule.onNodeWithTag("caller_id_search_button")
            .assertIsEnabled()
            .performClick()
        assertEquals("+8801712345678", lookedUpNumber)

        composeRule.onNodeWithTag("caller_id_sign_out_button")
            .assertIsDisplayed()
            .performClick()
        assertTrue(signedOut)
    }

    @Test
    fun callerIdProtectionHubSignedOutShowsOnboardingStepperCard() {
        composeRule.setContent {
            CLrosSipTheme {
                CallerIdSpamScreen(
                    sessionState = CallerIdSessionState(
                        isLoggedIn = false,
                        countryIso = "BD",
                        dialingCode = 880,
                        hasClientSecret = true
                    ),
                    otpStage = CallerIdOtpStage.Idle,
                    lookupState = CallerIdLookupState.Idle,
                    cachedEntries = emptyList(),
                    supportsCallScreeningRole = true,
                    isDefaultCallScreeningApp = false,
                    onRefreshCallScreeningRole = {},
                    onRequestCallScreeningRole = {},
                    onSelectCountry = { _, _ -> },
                    onRequestOtp = { _, _, _ -> },
                    onVerifyOtp = {},
                    onSignInWithManualToken = { null },
                    onSaveClientConfig = { _, _, _ -> null },
                    onResetClientConfig = {},
                    onRetryAfterUpgradePause = {},
                    onSignOut = {},
                    onSetAutoLookupEnabled = {},
                    onSetSpamHandlingMode = {},
                    onLookupNumber = { _, _ -> },
                    onCallNumber = {},
                    onDeleteCachedEntry = {},
                    onClearCache = {},
                    onBack = {}
                )
            }
        }

        composeRule.onNodeWithTag("caller_id_account_card")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithTag("caller_id_phone_input")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithTag("caller_id_send_otp_button")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun balanceOverviewScreenDisplaysSimAndSipBalancesAndTopRightSettingsButton() {
        var openedSettings = false
        val simState = SimBalanceUiState(
            storageKey = "sim_1",
            subscriptionId = 1,
            slotIndex = 1,
            carrierLabel = "Grameenphone",
            operator = BdSimOperator.GRAMEENPHONE,
            balanceAmount = "৳45.20",
            status = SimBalanceStatus.READY
        )
        val sipAccount = SipAccountConfig(
            id = "acc_1",
            displayName = "BanglaCall",
            username = "8809612000111",
            password = "secret",
            serverDomain = "sip.banglacall.com"
        )
        val sipRuntime = SipAccountRuntimeState(
            id = "acc_1",
            slotIndex = 0,
            displayName = "BanglaCall",
            username = "8809612000111",
            serverDomain = "sip.banglacall.com",
            state = SipConnectionState.REGISTERED,
            statusMessage = "Online"
        )

        composeRule.setContent {
            CLrosSipTheme {
                BalanceOverviewScreen(
                    callingMode = AppCallingMode.DEFAULT_DIALER_PLUS_SIP,
                    sipFeatureEnabled = true,
                    accounts = listOf(sipAccount),
                    accountStates = listOf(sipRuntime),
                    billingStates = emptyMap(),
                    universalSipBalanceEnabled = true,
                    mizuBalanceStates = emptyMap(),
                    simBalanceEnabled = true,
                    simBalanceStates = listOf(simState),
                    onBack = {},
                    onOpenBalanceSettings = { openedSettings = true },
                    onRefreshSimBalance = {},
                    onOpenSimBalanceDetail = {},
                    onRetrySipBalance = {},
                    onOpenSipBalanceOptIn = {},
                    onOpenSipBalanceUnavailable = {},
                    onOpenMizuBalanceDialog = {}
                )
            }
        }

        composeRule.onNodeWithTag("balance_hub_sim_card_1").assertIsDisplayed()
        composeRule.onNodeWithTag("balance_hub_sip_card_1").assertIsDisplayed()
        composeRule.onNodeWithTag("balance_hub_sim_cooldown_1", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithTag("balance_hub_sip_cooldown_1", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithTag("balance_hub_settings_button")
            .assertIsDisplayed()
            .performClick()
        assertTrue(openedSettings)
    }

    @Test
    fun balanceOverviewScreenDisplaysActiveCooldownLabelsAndStillHandlesRepeatTaps() {
        var tappedSimKey: String? = null
        var tappedSipAccountId: String? = null
        val simState = SimBalanceUiState(
            storageKey = "sim_1",
            subscriptionId = 1,
            slotIndex = 1,
            carrierLabel = "Grameenphone",
            operator = BdSimOperator.GRAMEENPHONE,
            balanceAmount = "৳45.20",
            status = SimBalanceStatus.READY
        )
        val sipAccount = SipAccountConfig(
            id = "acc_1",
            displayName = "BanglaCall",
            username = "8809612000111",
            password = "secret",
            serverDomain = "sip.banglacall.com"
        )
        val sipRuntime = SipAccountRuntimeState(
            id = "acc_1",
            slotIndex = 0,
            displayName = "BanglaCall",
            username = "8809612000111",
            serverDomain = "sip.banglacall.com",
            state = SipConnectionState.REGISTERED,
            statusMessage = "Online"
        )
        val sipBilling = SipAccountBillingUiState(
            accountId = "acc_1",
            accountLabel = "BanglaCall",
            username = "8809612000111",
            accountSlot = 0,
            provider = SipBillingProvider.AMARIP,
            balanceConsent = SipBalanceConsent.ENABLED,
            balance = 120.0
        )
        val futureUntil = System.currentTimeMillis() + 45_000L
        val cooldownMap = mapOf(
            BalanceRefreshRateLimiter.simKey("sim_1") to futureUntil,
            BalanceRefreshRateLimiter.sipKey("acc_1") to futureUntil
        )

        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            CLrosSipTheme {
                BalanceOverviewScreen(
                    callingMode = AppCallingMode.DEFAULT_DIALER_PLUS_SIP,
                    sipFeatureEnabled = true,
                    accounts = listOf(sipAccount),
                    accountStates = listOf(sipRuntime),
                    billingStates = mapOf("acc_1" to sipBilling),
                    universalSipBalanceEnabled = true,
                    mizuBalanceStates = emptyMap(),
                    simBalanceEnabled = true,
                    simBalanceStates = listOf(simState),
                    refreshCooldownUntilByKey = cooldownMap,
                    onBack = {},
                    onOpenBalanceSettings = {},
                    onRefreshSimBalance = { tappedSimKey = it },
                    onOpenSimBalanceDetail = {},
                    onRetrySipBalance = { tappedSipAccountId = it },
                    onOpenSipBalanceOptIn = {},
                    onOpenSipBalanceUnavailable = {},
                    onOpenMizuBalanceDialog = {}
                )
            }
        }
        composeRule.mainClock.advanceTimeBy(300L)

        composeRule.onNodeWithTag("balance_hub_sim_cooldown_1", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("balance_hub_sip_cooldown_1", useUnmergedTree = true).assertIsDisplayed()

        // Repeat taps during cooldown still reach callbacks so ViewModel can emit the wait-time toast
        composeRule.onNodeWithTag("balance_hub_sim_refresh_1").performClick()
        composeRule.onNodeWithTag("balance_hub_sip_card_1").performClick()
        composeRule.mainClock.advanceTimeByFrame()

        assertEquals("sim_1", tappedSimKey)
        assertEquals("acc_1", tappedSipAccountId)
    }

    @Test
    fun sipPillPopupShowsBalanceButtonAndTriggersBalanceNavigation() {
        var openedBalance = false
        val sipAccount = SipAccountConfig(
            id = "acc_1",
            displayName = "Weblink",
            username = "1001",
            password = "secret",
            serverDomain = "sip.weblink.example"
        )
        val sipRuntime = SipAccountRuntimeState(
            id = "acc_1",
            slotIndex = 0,
            displayName = "Weblink",
            username = "1001",
            serverDomain = "sip.weblink.example",
            state = SipConnectionState.REGISTERED,
            statusMessage = "Online"
        )

        composeRule.setContent {
            CLrosSipTheme {
                DialerMainScreen(
                    uiState = DialerUiState(
                        callingMode = AppCallingMode.DEFAULT_DIALER_PLUS_SIP,
                        isSipFeatureEnabled = true,
                        isDefaultDialer = true,
                        isLoggedIn = true
                    ),
                    accountStatus = SipAccountStatus(
                        state = SipConnectionState.REGISTERED,
                        statusMessage = "Online",
                        username = "1001",
                        domain = "sip.weblink.example"
                    ),
                    accounts = listOf(sipAccount),
                    accountStates = listOf(sipRuntime),
                    activeSims = emptyList(),
                    callLogs = emptyList(),
                    filteredCallLogs = emptyList(),
                    contacts = emptyList(),
                    t9Matches = emptyList(),
                    onSelectTab = {},
                    onSelectCallHistoryFilter = {},
                    onToggleEditMode = {},
                    onToggleLogGroupSelection = {},
                    onToggleSelectAllLogs = {},
                    onDeleteSelectedLogs = {},
                    onCallClick = { _, _ -> },
                    onOpenCallDetails = {},
                    onOpenContactDetails = {},
                    onSearchQueryChange = {},
                    onRequestSyncContacts = {},
                    onOpenAddContact = {},
                    onEditContact = {},
                    onDeleteContact = {},
                    onOpenDialpad = {},
                    onCloseDialpad = {},
                    onDialDigit = {},
                    onDialBackspace = {},
                    onUpdateDialedNumber = { _, _ -> },
                    onDialClear = {},
                    onFillDialpadNumber = {},
                    onPasteClipboardNumber = {},
                    onDismissClipboardNumber = {},
                    onCallSimFromDialpad = {},
                    onCallFromDialpad = {},
                    onOpenUnifiedAccountPicker = {},
                    onAddSipAccountFromDialpad = {},
                    onDismissSipSwipeHint = {},
                    onToggleAccountPaused = {},
                    onOpenCallingAccounts = {},
                    onOpenBalance = { openedBalance = true },
                    onOpenSettings = {},
                    onRequestSetDefaultDialer = {},
                    onEditBeforeCalling = {},
                    onAddToExistingContact = {},
                    onToggleContactFavorite = {},
                    onAddToBlocklist = { _, _ -> },
                    onToggleSpam = { _, _ -> },
                    onDeleteCallLogGroup = {},
                    onNotify = {}
                )
            }
        }

        composeRule.onNodeWithTag("sip_status_pill").performClick()
        composeRule.onNodeWithTag("popup_account_settings").assertIsDisplayed()
        composeRule.onNodeWithTag("popup_balance_button")
            .assertIsDisplayed()
            .performClick()
        assertTrue(openedBalance)
    }

    @Test
    fun settingsCallerIdRowIsEnabledAndOpensCallerIdScreen() {
        var openedCallerId = false

        composeRule.setContent {
            CLrosSipTheme {
                SettingsScreen(
                    themeMode = AppThemeMode.SYSTEM,
                    colorSource = AppColorSource.DEFAULT,
                    customColorShade = AppCustomColorShade.OCEAN,
                    callingMode = AppCallingMode.DEFAULT_DIALER_PLUS_SIP,
                    isDefaultDialer = true,
                    activeSimCount = 1,
                    configuredAccountCount = 1,
                    autoRecordEnabled = false,
                    recordingsCount = 0,
                    hasOverlayPermission = true,
                    isFloatingOverlayEnabled = true,
                    dialpadHeightScale = 1f,
                    dualSimCallButtonStyle = DualSimCallButtonStyle.AUTO,
                    onBack = {},
                    onOpenThemeCustomizationHub = {},
                    onSelectCallingMode = {},
                    onRequestDefaultDialerRole = {},
                    onOpenCallingAccounts = {},
                    onOpenCallRecording = {},
                    onOpenCallerIdSpam = { openedCallerId = true },
                    onOpenFloatingOverlay = {},
                    onOpenBlocklist = {},
                    onOpenAdditionalSettings = {}
                )
            }
        }

        composeRule.onNodeWithTag("settings_caller_id_row")
            .performScrollTo()
            .assertIsDisplayed()
            .assertIsEnabled()
            .performClick()
        assertTrue(openedCallerId)
    }

    @Test
    fun activeCallScreenShowsSavedContactTitleAndTruecallerNameUnderneath() {
        val state = CallUiState(
            phase = CallPhase.OUTGOING_CALLING,
            remoteNumber = "+8801712345678",
            displayName = "Mom",
            isCallerIdName = false,
            callerIdName = "Fatema Begum",
            callerIdAddress = "Dhaka, Bangladesh",
            isSimCall = true,
            accountSlot = 1,
            accountLabel = "Grameenphone",
            statusDetail = "Calling…"
        )

        composeRule.setContent {
            CLrosSipTheme {
                ActiveCallScreen(
                    state = state,
                    onToggleMute = {},
                    onToggleHold = {},
                    onToggleSpeaker = {},
                    onToggleKeypad = {},
                    onToggleRecording = {},
                    onAddCall = {},
                    onSendDtmf = {},
                    onMinimize = {},
                    onHangup = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("active_call_title").assertIsDisplayed()
        composeRule.onNodeWithText("Mom").assertIsDisplayed()
        composeRule.onNodeWithTag("active_call_truecaller_name").assertIsDisplayed()
        composeRule.onNodeWithText("Caller ID · Fatema Begum • Dhaka, Bangladesh").assertIsDisplayed()
    }

    @Test
    fun incomingCallScreenShowsSavedContactTitleAndTruecallerNameUnderneath() {
        val state = CallUiState(
            phase = CallPhase.INCOMING_RINGING,
            remoteNumber = "+8801712345678",
            displayName = "Brother",
            isCallerIdName = false,
            callerIdName = "Tanvir Hasan",
            callerIdAddress = "Chattogram, Bangladesh",
            isIncoming = true,
            isSimCall = false,
            accountSlot = 1,
            accountLabel = "SIP 1"
        )

        composeRule.setContent {
            CLrosSipTheme {
                IncomingCallScreen(
                    state = state,
                    onMuteRinger = {},
                    onSwipeReceive = {},
                    onSwipeDecline = {},
                    onReplyWithMessage = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("incoming_call_title").assertIsDisplayed()
        composeRule.onNodeWithText("Brother").assertIsDisplayed()
        composeRule.onNodeWithTag("incoming_call_truecaller_name").assertIsDisplayed()
        composeRule.onNodeWithText("Caller ID · Tanvir Hasan").assertIsDisplayed()
    }

    @Test
    fun callerIdPrefsClearSessionKeepsStableDeviceIdAndClientOverrides() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefs = CallerIdPrefs(ctx)
        prefs.saveApiKey("stale_installation_token")
        val customConfig = com.clros.callerid.CallerIdClientConfig(
            onboardingVersion = "26.51.5",
            searchVersion = "26.52.1",
            androidOsVersion = "15"
        )
        prefs.saveClientConfig(customConfig)
        prefs.setUpgradePause(System.currentTimeMillis() + 60_000L, "Client must be upgraded (HTTP 426)")
        val beforeDeviceId = prefs.getOrCreateDeviceId()
        assertTrue(prefs.isLoggedIn())

        prefs.clearSession()

        assertFalse(prefs.isLoggedIn())
        assertEquals(beforeDeviceId, prefs.getOrCreateDeviceId())
        assertEquals(customConfig, prefs.getClientConfig())
        assertEquals(0L, prefs.getUpgradePauseUntilMs())
    }

    @Test
    fun recentsShowsCompactShieldAndLongCallerIdNamesForSavedAndUnsavedRows() {
        val now = System.currentTimeMillis()
        val unsavedLog = CallLogEntity(
            id = 101L,
            number = "+8801711000101",
            displayName = null,
            direction = CallDirection.INCOMING.name,
            timestampMillis = now
        )
        val savedLog = CallLogEntity(
            id = 102L,
            number = "+8801711000102",
            displayName = "Office Support",
            direction = CallDirection.OUTGOING.name,
            timestampMillis = now - 60_000L
        )
        val cacheEntries = listOf(
            CallerIdEntry(
                normalizedKey = "+8801711000101",
                displayNumber = "+8801711000101",
                callerName = "Muhammad Abdullah Al Mamun Enterprise Solutions"
            ),
            CallerIdEntry(
                normalizedKey = "+8801711000102",
                displayNumber = "+8801711000102",
                callerName = "Grameenphone Corporate Account Support Desk"
            )
        )
        val cacheIndex = CallerIdRepository.buildCacheIndex(cacheEntries, "BD")

        composeRule.setContent {
            CLrosSipTheme {
                DialerMainScreen(
                    uiState = DialerUiState(
                        callingMode = AppCallingMode.DEFAULT_DIALER_PLUS_SIP,
                        isSipFeatureEnabled = true,
                        isDefaultDialer = true,
                        isLoggedIn = true
                    ),
                    accountStatus = SipAccountStatus(
                        state = SipConnectionState.REGISTERED,
                        statusMessage = "Online",
                        username = "1001",
                        domain = "sip.example.com"
                    ),
                    accounts = emptyList(),
                    accountStates = emptyList(),
                    activeSims = emptyList(),
                    callLogs = listOf(unsavedLog, savedLog),
                    filteredCallLogs = listOf(unsavedLog, savedLog),
                    contacts = emptyList(),
                    t9Matches = emptyList(),
                    callerIdCacheIndex = cacheIndex,
                    callerIdCountryIso = "BD",
                    onSelectTab = {},
                    onSelectCallHistoryFilter = {},
                    onToggleEditMode = {},
                    onToggleLogGroupSelection = {},
                    onToggleSelectAllLogs = {},
                    onDeleteSelectedLogs = {},
                    onCallClick = { _, _ -> },
                    onOpenCallDetails = {},
                    onOpenContactDetails = {},
                    onSearchQueryChange = {},
                    onRequestSyncContacts = {},
                    onOpenAddContact = {},
                    onEditContact = {},
                    onDeleteContact = {},
                    onOpenDialpad = {},
                    onCloseDialpad = {},
                    onDialDigit = {},
                    onDialBackspace = {},
                    onUpdateDialedNumber = { _, _ -> },
                    onDialClear = {},
                    onFillDialpadNumber = {},
                    onPasteClipboardNumber = {},
                    onDismissClipboardNumber = {},
                    onCallSimFromDialpad = {},
                    onCallFromDialpad = {},
                    onOpenUnifiedAccountPicker = {},
                    onAddSipAccountFromDialpad = {},
                    onDismissSipSwipeHint = {},
                    onToggleAccountPaused = {},
                    onOpenCallingAccounts = {},
                    onOpenBalance = {},
                    onOpenSettings = {},
                    onRequestSetDefaultDialer = {},
                    onEditBeforeCalling = {},
                    onAddToExistingContact = {},
                    onToggleContactFavorite = {},
                    onAddToBlocklist = { _, _ -> },
                    onToggleSpam = { _, _ -> },
                    onDeleteCallLogGroup = {},
                    onNotify = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Unsaved long Caller ID name renders with compact inline shield badge (no bulky text pill)
        composeRule.onNodeWithTag("call_log_row_101").assertIsDisplayed()
        composeRule.onNodeWithTag("call_log_caller_id_badge_101", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Caller ID").assertDoesNotExist()

        // Saved contact renders secondary Truecaller name cleanly underneath
        composeRule.onNodeWithTag("call_log_row_102").assertIsDisplayed()
        composeRule.onNodeWithTag("call_log_truecaller_name_102", useUnmergedTree = true).assertIsDisplayed()
    }
}
