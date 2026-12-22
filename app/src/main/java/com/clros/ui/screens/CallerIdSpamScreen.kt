package com.clros.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.clros.R
import com.clros.callerid.CALLER_ID_COUNTRY_PRESETS
import com.clros.callerid.CallerIdCountryPreset
import com.clros.callerid.CallerIdEntry
import com.clros.callerid.CallerIdLookupState
import com.clros.callerid.CallerIdOtpStage
import com.clros.callerid.CallerIdSessionState
import com.clros.callerid.SpamHandlingMode
import com.clros.ui.theme.AppMotion
import com.clros.ui.theme.AppSpacing
import com.clros.ui.theme.LocalAppColors
import com.clros.ui.theme.LocalAppDisplayMetrics
import com.clros.ui.theme.LocalAppTextStyles
import com.clros.ui.theme.PhosphorIcons
import com.clros.ui.theme.pressScale

/**
 * Redesigned CLros Phone Protection Hub for Caller ID & Spam.
 *
 * - Uses [WindowInsets.navigationBars.union(WindowInsets.ime)] so the scroll viewport lifts cleanly
 *   above the soft keyboard with zero double bottom padding.
 * - Promotes the Instant Number Search Pill right below the Protection Hero Banner when signed in
 *   and collapses the OTP sign-in stepper into a top-bar Sign out pill.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CallerIdSpamScreen(
    sessionState: CallerIdSessionState,
    otpStage: CallerIdOtpStage,
    lookupState: CallerIdLookupState,
    cachedEntries: List<CallerIdEntry>,
    supportsCallScreeningRole: Boolean,
    isDefaultCallScreeningApp: Boolean,
    onRefreshCallScreeningRole: () -> Unit,
    onRequestCallScreeningRole: () -> Unit,
    onSelectCountry: (iso: String, dialingCode: Int) -> Unit,
    onRequestOtp: (phoneNumber: String, iso: String, dialingCode: Int) -> Unit,
    onVerifyOtp: (otpCode: String) -> Unit,
    onSignInWithManualToken: (token: String) -> String?,
    onSaveClientConfig: (onboardingVersion: String, searchVersion: String, androidOsVersion: String) -> String?,
    onResetClientConfig: () -> Unit,
    onRetryAfterUpgradePause: () -> Unit,
    onSignOut: () -> Unit,
    onSetAutoLookupEnabled: (Boolean) -> Unit,
    onSetSpamHandlingMode: (SpamHandlingMode) -> Unit,
    onLookupNumber: (query: String, forceRefresh: Boolean) -> Unit,
    onCallNumber: (String) -> Unit,
    onDeleteCachedEntry: (String) -> Unit,
    onClearCache: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val safeBack: () -> Unit = {
        keyboardController?.hide()
        focusManager.clearFocus(force = true)
        onBack()
    }
    BackHandler(onBack = safeBack)
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val metrics = LocalAppDisplayMetrics.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val reducedMotion = remember(context) { AppMotion.isReducedMotion(context) }
    val isImeVisible = WindowInsets.isImeVisible

    DisposableEffect(Unit) {
        onDispose {
            keyboardController?.hide()
            focusManager.clearFocus(force = true)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                onRefreshCallScreeningRole()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var phoneInput by rememberSaveable(sessionState.phoneNumber) {
        mutableStateOf(sessionState.phoneNumber)
    }
    var otpInput by rememberSaveable { mutableStateOf("") }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var cacheExpanded by rememberSaveable { mutableStateOf(false) }
    var compatExpanded by rememberSaveable { mutableStateOf(false) }

    val selectedCountry: CallerIdCountryPreset = remember(sessionState.countryIso) {
        CALLER_ID_COUNTRY_PRESETS.firstOrNull {
            it.iso.equals(sessionState.countryIso, ignoreCase = true)
        } ?: CALLER_ID_COUNTRY_PRESETS.first()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(c.background)
            .statusBarsPadding()
            .testTag("caller_id_spam_screen"),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
        ) {
            // Top bar with Back, Title, and compact Sign-Out pill when signed in
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.s75, vertical = AppSpacing.s100),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = safeBack,
                    modifier = Modifier
                        .size(48.dp)
                        .pressScale()
                        .testTag("caller_id_back_button")
                ) {
                    Icon(
                        imageVector = PhosphorIcons.ArrowLeft,
                        contentDescription = "Back",
                        tint = c.inkPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(AppSpacing.s50))
                Text(
                    text = stringResource(R.string.settings_caller_id_title),
                    style = t.heading6,
                    color = c.inkPrimary,
                    modifier = Modifier.weight(1f)
                )
                if (sessionState.isLoggedIn) {
                    Surface(
                        shape = CircleShape,
                        color = c.surface,
                        border = BorderStroke(1.dp, c.outline),
                        modifier = Modifier
                            .heightIn(min = 38.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onSignOut)
                            .pressScale()
                            .testTag("caller_id_sign_out_button")
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s50),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = stringResource(R.string.caller_id_sign_out_cta),
                                style = t.caption3,
                                color = c.destructive
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(AppSpacing.s50))
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = metrics.horizontalGutter, vertical = AppSpacing.s50),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.s200)
            ) {
                // 1. Atmospheric Protection Hero Banner (status, inline Auto-lookup toggle, role CTA)
                CallerIdProtectionHeroCard(
                    sessionState = sessionState,
                    cachedCount = cachedEntries.size,
                    supportsCallScreeningRole = supportsCallScreeningRole,
                    isDefaultCallScreeningApp = isDefaultCallScreeningApp,
                    onSetAutoLookupEnabled = onSetAutoLookupEnabled,
                    onRequestCallScreeningRole = onRequestCallScreeningRole
                )

                // 1b. Calm HTTP 426 upgrade banner (keeps active session intact and pauses lookups)
                if (sessionState.isUpgradeRequiredPaused) {
                    CallerIdUpgradeRequiredBanner(
                        message = sessionState.upgradeRequiredMessage,
                        onUpdateVersion = { compatExpanded = true },
                        onRetry = onRetryAfterUpgradePause
                    )
                }

                // 2. Contextual Primary Spotlight:
                //    - Signed in: Instant Number Search Pill right at top
                //    - Signed out: Guided 2-step OTP Sign-In first
                if (sessionState.isLoggedIn) {
                    CallerIdInstantSearchDock(
                        searchQuery = searchQuery,
                        onSearchQueryChange = { searchQuery = it },
                        lookupState = lookupState,
                        isImeVisible = isImeVisible,
                        reducedMotion = reducedMotion,
                        onLookupNumber = onLookupNumber,
                        onCallNumber = onCallNumber
                    )
                } else {
                    CallerIdOnboardingCard(
                        sessionState = sessionState,
                        otpStage = otpStage,
                        selectedCountry = selectedCountry,
                        phoneInput = phoneInput,
                        onPhoneInputChange = { phoneInput = it },
                        otpInput = otpInput,
                        onOtpInputChange = { otpInput = it },
                        isImeVisible = isImeVisible,
                        reducedMotion = reducedMotion,
                        onSelectCountry = onSelectCountry,
                        onRequestOtp = onRequestOtp,
                        onVerifyOtp = onVerifyOtp,
                        onSignInWithManualToken = onSignInWithManualToken
                    )
                }

                // 3. Tactile 3-Tile Horizontal Spam Protection Switcher (Warn | Silence | Auto-block)
                SpamModeTileSelector(
                    selectedMode = sessionState.spamHandlingMode,
                    reducedMotion = reducedMotion,
                    onSelectMode = onSetSpamHandlingMode
                )

                // 4. Signed-out fallback search dock (allows checking cached numbers even before sign-in)
                if (!sessionState.isLoggedIn) {
                    CallerIdInstantSearchDock(
                        searchQuery = searchQuery,
                        onSearchQueryChange = { searchQuery = it },
                        lookupState = lookupState,
                        isImeVisible = isImeVisible,
                        reducedMotion = reducedMotion,
                        onLookupNumber = onLookupNumber,
                        onCallNumber = onCallNumber
                    )
                }

                // 5. Compact Expandable Saved Lookups Drawer
                CallerIdSavedLookupsDrawer(
                    cachedEntries = cachedEntries,
                    expanded = cacheExpanded,
                    onToggleExpanded = { cacheExpanded = !cacheExpanded },
                    onCallNumber = onCallNumber,
                    onDeleteCachedEntry = onDeleteCachedEntry,
                    onClearCache = onClearCache
                )

                // 6. Expandable Client Compatibility Override Drawer (fixes future HTTP 426 bumps)
                CallerIdClientCompatibilityDrawer(
                    clientConfig = sessionState.clientConfig,
                    expanded = compatExpanded,
                    onToggleExpanded = { compatExpanded = !compatExpanded },
                    isImeVisible = isImeVisible,
                    reducedMotion = reducedMotion,
                    onSaveConfig = onSaveClientConfig,
                    onResetDefaults = onResetClientConfig
                )

                Spacer(modifier = Modifier.height(AppSpacing.s200))
            }
        }
    }
}
