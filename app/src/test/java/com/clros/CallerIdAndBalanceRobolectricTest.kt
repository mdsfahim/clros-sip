package com.clros

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.clros.callerid.CallerIdEntry
import com.clros.callerid.CallerIdLookupState
import com.clros.callerid.CallerIdOtpStage
import com.clros.callerid.CallerIdSessionState
import com.clros.callerid.SpamHandlingMode
import com.clros.data.DualSimCallButtonStyle
import com.clros.simbalance.BdSimOperator
import com.clros.simbalance.SimBalanceStatus
import com.clros.simbalance.SimBalanceUiState
import com.clros.sip.AppCallingMode
import com.clros.sip.SipAccountConfig
import com.clros.sip.SipAccountRuntimeState
import com.clros.sip.SipAccountStatus
import com.clros.sip.SipConnectionState
import com.clros.ui.DialerUiState
import com.clros.ui.screens.BalanceOverviewScreen
import com.clros.ui.screens.CallerIdSpamScreen
import com.clros.ui.screens.DialerMainScreen
import com.clros.ui.screens.SettingsScreen
import com.clros.ui.theme.AppColorSource
import com.clros.ui.theme.AppCustomColorShade
import com.clros.ui.theme.AppThemeMode
import com.clros.ui.theme.CLrosSipTheme
import org.junit.Assert.assertEquals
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
        composeRule.onNodeWithTag("balance_hub_settings_button")
            .assertIsDisplayed()
            .performClick()
        assertTrue(openedSettings)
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
                    onOpenThemeSettings = {},
                    onDialpadHeightScaleChange = {},
                    onResetDialpadHeightScale = {},
                    onDualSimCallButtonStyleChange = {},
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
}
