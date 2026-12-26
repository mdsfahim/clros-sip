package com.clros.ui.screens

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.clros.BuildConfig
import com.clros.R
import com.clros.callerid.CALLER_ID_FEATURE_ENABLED
import com.clros.callerid.CallerIdSessionState
import com.clros.callerid.SpamHandlingMode
import com.clros.data.SipNotificationDisplayMode
import com.clros.sip.AppCallingMode
import com.clros.sip.CallNotificationBuilder
import com.clros.sip.MAX_SIP_ACCOUNTS
import com.clros.sip.SIP_DEFAULT_DOMAIN
import com.clros.sip.SipAccountBillingUiState
import com.clros.sip.SipAccountConfig
import com.clros.sip.SipAccountRuntimeState
import com.clros.sip.SipBalanceConsent
import com.clros.sip.SipConnectionState
import com.clros.sip.SipServerSuggestion
import com.clros.sip.SipTransportProtocol
import com.clros.sip.buildDisplayNameSuggestions
import com.clros.sip.buildServerSuggestions
import com.clros.telecom.TelecomSimInfo
import com.clros.data.CallUsageFilter
import com.clros.data.CallUsageStatsCalculator
import com.clros.data.DualSimCallButtonStyle
import com.clros.data.WeeklyCallUsageSummary
import com.clros.ui.AccountPickerTarget
import com.clros.ui.components.DialerHeightConfig
import com.clros.sip.MizuBalanceUiState
import com.clros.simbalance.SimBalancePolicy
import com.clros.simbalance.SimBalanceUiState
import com.clros.ui.components.CallingAccountsSimBalanceSection
import com.clros.ui.components.DialpadCallButtonMode
import com.clros.ui.components.MizuBalanceBadgePill
import com.clros.ui.components.SimBalanceBadgePill
import com.clros.ui.components.SipBalanceBadgePill
import com.clros.ui.components.openTelegramSupportLink
import com.clros.ui.components.resolveDialpadCallButtonMode
import com.clros.ui.theme.AppColorSource
import com.clros.ui.theme.AppCustomColorShade
import com.clros.ui.theme.AppMotion
import com.clros.ui.theme.AppRadius
import com.clros.ui.theme.AppSpacing
import com.clros.ui.theme.AppSurfaceTheme
import com.clros.ui.theme.AppThemeMode
import com.clros.ui.theme.LocalAppColors
import com.clros.ui.theme.LocalAppDisplayMetrics
import com.clros.ui.theme.LocalAppTextStyles
import com.clros.ui.theme.LocalSurfaceEffectPolicy
import com.clros.ui.theme.LocalSurfaceThemeRadii
import com.clros.ui.theme.PhosphorIcons
import com.clros.ui.theme.clayInteractiveSurface
import com.clros.ui.theme.pressScale
import com.clros.ui.theme.surfaceAmbientBackground
import com.clros.ui.theme.surfaceCardContainer
import com.clros.util.DeviceCapabilities

enum class SettingsRootSection {
    THEME_CUSTOMIZATION,
    FLOATING_OVERLAY,
    CALLING_ACCOUNTS,
    BALANCE,
    SOUND_NOTIFICATION,
    CALL_RECORDING,
    SCHEDULED_CALLS,
    CALLER_ID_SPAM,
    USAGE_STATISTICS,
    BACKUP_RESTORE,
    DIAGNOSTIC_LOGS,
    APP_INFO
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    themeMode: AppThemeMode,
    colorSource: AppColorSource,
    customColorShade: AppCustomColorShade,
    callingMode: AppCallingMode,
    isDefaultDialer: Boolean,
    sipFeatureEnabled: Boolean = true,
    activeSimCount: Int,
    configuredAccountCount: Int,
    autoRecordEnabled: Boolean,
    noiseCancellationEnabled: Boolean = true,
    universalSipBalanceEnabled: Boolean = true,
    recordingsCount: Int,
    hasOverlayPermission: Boolean,
    isFloatingOverlayEnabled: Boolean,
    dialpadHeightScale: Float,
    dualSimCallButtonStyle: DualSimCallButtonStyle,
    navigationBarStyle: com.clros.data.NavigationBarStyle = com.clros.data.NavigationBarStyle.STANDARD,
    recentCallsInfoStyle: com.clros.data.RecentCallsInfoStyle = com.clros.data.RecentCallsInfoStyle.DEFAULT,
    screenPrivacyLockEnabled: Boolean = false,
    onBack: () -> Unit,
    onOpenThemeCustomizationHub: () -> Unit,
    onSelectCallingMode: (AppCallingMode) -> Unit,
    onRequestDefaultDialerRole: () -> Unit,
    onOpenCallingAccounts: () -> Unit,
    onOpenCallRecording: () -> Unit,
    onToggleNoiseCancellation: (Boolean) -> Unit = {},
    simBalanceEnabled: Boolean = false,
    onOpenBalanceSettings: () -> Unit = {},
    onOpenBalanceOverview: () -> Unit = onOpenBalanceSettings,
    callerIdSessionState: CallerIdSessionState = CallerIdSessionState(),
    onOpenCallerIdSpam: () -> Unit = {},
    upcomingScheduledCallsCount: Int = 0,
    onOpenScheduledCalls: () -> Unit = {},
    onOpenUsageStatistics: () -> Unit = {},
    onOpenFloatingOverlay: () -> Unit,
    onOpenSoundNotification: () -> Unit = {},
    onOpenBlocklist: () -> Unit,
    onOpenAdditionalSettings: () -> Unit,
    backupCount: Int = 0,
    onOpenBackupRestore: () -> Unit = {},
    appUpdateState: com.clros.update.AppUpdateUiState = com.clros.update.AppUpdateUiState(),
    onOpenDiagnosticLogs: () -> Unit = {},
    onOpenAppInfo: () -> Unit = {},
    onToggleScreenPrivacyLock: (Boolean) -> Unit = {},
    onNotify: (String) -> Unit = {},
    selectedSection: SettingsRootSection? = null,
    isSplitPane: Boolean = false,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val metrics = LocalAppDisplayMetrics.current
    var showModeSwitcherSheet by remember { mutableStateOf(false) }
    var callNotificationsHealthy by remember(context) {
        mutableStateOf(CallNotificationBuilder.isCallNotificationsHealthy(context))
    }
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                callNotificationsHealthy = CallNotificationBuilder.isCallNotificationsHealthy(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val hasTelephony = remember(context) { DeviceCapabilities.hasCellularTelephony(context) }
    val supportsOverlay = remember(context, hasOverlayPermission) {
        DeviceCapabilities.supportsFloatingOverlay(context)
    }
    val supportsBlocklist = remember(context) { DeviceCapabilities.supportsSystemBlocklist(context) }
    val cardRadius = AppRadius.xxl
    val nestedIconRadius = AppRadius.nested(cardRadius, metrics.cardPaddingHorizontal)

    Box(
        modifier = modifier
            .fillMaxSize()
            .then(if (isSplitPane) Modifier else Modifier.surfaceAmbientBackground())
            .then(
                if (isSplitPane) {
                    Modifier
                } else {
                    Modifier
                        .statusBarsPadding()
                        .navigationBarsPadding()
                }
            ),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(if (isSplitPane) Modifier else Modifier.widthIn(max = 600.dp))
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.s75, vertical = AppSpacing.s100),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .pressScale()
                        .testTag("settings_back_button")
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
                    text = stringResource(R.string.settings_title),
                    style = t.heading6,
                    color = c.inkPrimary
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = metrics.horizontalGutter)
                    .padding(top = AppSpacing.s50, bottom = AppSpacing.s300),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.s75)
            ) {
                if (appUpdateState.isUpdateAvailable) {
                    SettingsUpdateHighlightCard(
                        updateState = appUpdateState,
                        onClick = onOpenAppInfo
                    )
                }

                // Shared computed labels & states
                val themeColorLabel = when (colorSource) {
                    AppColorSource.DEFAULT -> stringResource(R.string.theme_color_default_title)
                    AppColorSource.SYSTEM -> stringResource(R.string.theme_color_system_title)
                    AppColorSource.CUSTOM -> "${stringResource(R.string.theme_color_custom_title)} (${customColorShade.label})"
                }
                val navLabel = when (navigationBarStyle) {
                    com.clros.data.NavigationBarStyle.STANDARD -> stringResource(R.string.navigation_style_standard_title)
                    com.clros.data.NavigationBarStyle.BOTTOM -> stringResource(R.string.navigation_style_bottom_title)
                }
                val recentsInfoLabel = when (recentCallsInfoStyle) {
                    com.clros.data.RecentCallsInfoStyle.DEFAULT -> stringResource(R.string.recent_calls_info_default_title)
                    com.clros.data.RecentCallsInfoStyle.COMPACT -> stringResource(R.string.recent_calls_info_compact_title)
                }
                val isDefaultMode = callingMode == AppCallingMode.DEFAULT_DIALER_PLUS_SIP
                val isSipActive = !isDefaultMode || sipFeatureEnabled
                val anyBalanceEnabled = (sipFeatureEnabled && universalSipBalanceEnabled) ||
                    (isDefaultMode && simBalanceEnabled)
                val balanceSubtitle = when {
                    sipFeatureEnabled && universalSipBalanceEnabled && isDefaultMode && simBalanceEnabled ->
                        stringResource(R.string.settings_balance_subtitle_both_on)
                    sipFeatureEnabled && universalSipBalanceEnabled ->
                        stringResource(R.string.settings_balance_subtitle_sip_on)
                    isDefaultMode && simBalanceEnabled ->
                        stringResource(R.string.settings_balance_subtitle_sim_on)
                    else ->
                        stringResource(R.string.settings_balance_subtitle_off)
                }
                val overlayActive = supportsOverlay && hasOverlayPermission && isFloatingOverlayEnabled
                val overlaySavedPaused = supportsOverlay && !hasOverlayPermission && isFloatingOverlayEnabled
                val overlayBadgeLabel = when {
                    !supportsOverlay -> stringResource(R.string.device_feature_unavailable_badge)
                    !hasOverlayPermission -> "Permission"
                    overlayActive -> "On"
                    else -> "Off"
                }
                val callerIdActive = CALLER_ID_FEATURE_ENABLED &&
                    callerIdSessionState.isLoggedIn &&
                    callerIdSessionState.autoLookupEnabled
                val callerIdSubtitle = when {
                    !CALLER_ID_FEATURE_ENABLED -> stringResource(R.string.settings_caller_id_subtitle_coming_soon)
                    !callerIdSessionState.isLoggedIn -> stringResource(R.string.settings_caller_id_subtitle_sign_in)
                    !callerIdSessionState.autoLookupEnabled -> stringResource(R.string.settings_caller_id_subtitle_off)
                    else -> {
                        val modeLabel = when (callerIdSessionState.spamHandlingMode) {
                            SpamHandlingMode.WARN -> stringResource(R.string.caller_id_spam_warn_title)
                            SpamHandlingMode.SILENCE -> stringResource(R.string.caller_id_spam_silence_title)
                            SpamHandlingMode.AUTO_BLOCK -> stringResource(R.string.caller_id_spam_block_title)
                        }
                        stringResource(R.string.settings_caller_id_subtitle_active, modeLabel)
                    }
                }
                val callerIdBadgeText = when {
                    !CALLER_ID_FEATURE_ENABLED -> stringResource(R.string.settings_caller_id_badge_coming_soon)
                    !callerIdSessionState.isLoggedIn -> stringResource(R.string.settings_caller_id_badge_setup)
                    callerIdSessionState.autoLookupEnabled -> stringResource(R.string.settings_caller_id_badge_active)
                    else -> stringResource(R.string.settings_caller_id_badge_off)
                }

                // 1. Appearance & Display
                SettingsSectionHeader(
                    title = stringResource(R.string.settings_section_appearance),
                    topPadding = AppSpacing.s25
                )
                SettingsGroupedCard {
                    SettingsRowCard(
                        icon = PhosphorIcons.Palette,
                        iconBg = c.mintSoft,
                        iconTint = c.mintOnSoft,
                        title = stringResource(R.string.settings_customization_title),
                        subtitle = "$themeColorLabel • $navLabel • $recentsInfoLabel",
                        onClick = onOpenThemeCustomizationHub,
                        testTag = "settings_customization_row",
                        grouped = true,
                        selected = isSplitPane && selectedSection == SettingsRootSection.THEME_CUSTOMIZATION,
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .background(c.mint)
                                )
                                Spacer(modifier = Modifier.width(AppSpacing.s75))
                                Icon(
                                    imageVector = PhosphorIcons.CaretRight,
                                    contentDescription = null,
                                    tint = c.inkTertiary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    )
                    SettingsGroupDivider()
                    SettingsRowCard(
                        icon = PhosphorIcons.Stack,
                        iconBg = when {
                            overlayActive -> c.mintSoft
                            overlaySavedPaused -> c.warningSoft
                            else -> c.surfaceMuted
                        },
                        iconTint = when {
                            overlayActive -> c.mintOnSoft
                            overlaySavedPaused -> c.warning
                            else -> c.inkSecondary
                        },
                        title = stringResource(R.string.settings_overlay_title),
                        subtitle = when {
                            !supportsOverlay -> stringResource(R.string.device_feature_overlay_unsupported)
                            overlaySavedPaused -> stringResource(R.string.settings_overlay_saved_paused_desc)
                            !hasOverlayPermission -> "Permission check & interactive preview"
                            overlayActive -> "Active • Top floating call pill"
                            else -> "Off • Tap to enable or preview"
                        },
                        enabled = supportsOverlay,
                        onClick = onOpenFloatingOverlay,
                        testTag = "settings_overlay_row",
                        grouped = true,
                        selected = isSplitPane && selectedSection == SettingsRootSection.FLOATING_OVERLAY,
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    shape = CircleShape,
                                    color = when {
                                        !supportsOverlay -> c.surfaceMuted
                                        overlayActive -> c.mintSoft
                                        !hasOverlayPermission -> c.warningSoft
                                        else -> c.surfaceMuted
                                    }
                                ) {
                                    Text(
                                        text = overlayBadgeLabel,
                                        style = t.caption3,
                                        color = when {
                                            !supportsOverlay -> c.inkTertiary
                                            overlayActive -> c.mintOnSoft
                                            !hasOverlayPermission -> c.warning
                                            else -> c.inkSecondary
                                        },
                                        modifier = Modifier.padding(horizontal = AppSpacing.s75, vertical = AppSpacing.s50)
                                    )
                                }
                                if (supportsOverlay) {
                                    Spacer(modifier = Modifier.width(AppSpacing.s75))
                                    Icon(
                                        imageVector = PhosphorIcons.CaretRight,
                                        contentDescription = null,
                                        tint = c.inkTertiary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    )
                }

                // 2. Calling & Accounts
                SettingsSectionHeader(title = stringResource(R.string.settings_section_calling))
                SettingsGroupedCard {
                    SettingsRowCard(
                        icon = if (isDefaultMode) PhosphorIcons.DeviceMobile else PhosphorIcons.Globe,
                        iconBg = c.mintSoft,
                        iconTint = c.mintOnSoft,
                        title = stringResource(R.string.settings_calling_mode),
                        subtitle = if (isDefaultMode) {
                            when {
                                isDefaultDialer && !sipFeatureEnabled -> "Default dialer (SIM only) • SIP calling turned off"
                                isDefaultDialer -> "Default dialer + SIP • SIM and SIP calling active"
                                else -> "Default dialer + SIP • Tap to switch or set default"
                            }
                        } else {
                            "Only SIP account • SIM calling turned off"
                        },
                        onClick = { showModeSwitcherSheet = true },
                        testTag = "settings_calling_mode_row",
                        grouped = true,
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (isDefaultMode && !isDefaultDialer) c.warningSoft else c.mintSoft
                                ) {
                                    Text(
                                        text = when {
                                            isDefaultMode && isDefaultDialer && !sipFeatureEnabled -> "SIM only"
                                            isDefaultMode && isDefaultDialer -> "SIM + SIP"
                                            isDefaultMode -> "Set default"
                                            else -> "SIP only"
                                        },
                                        style = t.caption3,
                                        color = if (isDefaultMode && !isDefaultDialer) c.warning else c.mintOnSoft,
                                        modifier = Modifier.padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s50)
                                    )
                                }
                                Spacer(modifier = Modifier.width(AppSpacing.s75))
                                Icon(
                                    imageVector = PhosphorIcons.CaretRight,
                                    contentDescription = null,
                                    tint = c.inkTertiary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    )
                    SettingsGroupDivider()
                    SettingsRowCard(
                        icon = PhosphorIcons.UserGear,
                        iconBg = if (isSipActive) c.mintSoft else c.surfaceMuted,
                        iconTint = if (isSipActive) c.mintOnSoft else c.inkSecondary,
                        title = stringResource(R.string.settings_calling_accounts),
                        subtitle = when {
                            !isSipActive && configuredAccountCount > 0 -> "Off • $configuredAccountCount saved paused"
                            !isSipActive -> "SIP calling turned off"
                            else -> "$configuredAccountCount of $MAX_SIP_ACCOUNTS SIP accounts configured"
                        },
                        onClick = onOpenCallingAccounts,
                        testTag = "settings_calling_accounts_row",
                        grouped = true,
                        selected = isSplitPane && selectedSection == SettingsRootSection.CALLING_ACCOUNTS,
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (isSipActive) c.mintSoft else c.surfaceMuted
                                ) {
                                    Text(
                                        text = if (isSipActive) "$configuredAccountCount/$MAX_SIP_ACCOUNTS" else "Off",
                                        style = if (isSipActive) t.monoCaption else t.caption3,
                                        color = if (isSipActive) c.mintOnSoft else c.inkSecondary,
                                        modifier = Modifier.padding(horizontal = AppSpacing.s75, vertical = AppSpacing.s50)
                                    )
                                }
                                Spacer(modifier = Modifier.width(AppSpacing.s75))
                                Icon(
                                    imageVector = PhosphorIcons.CaretRight,
                                    contentDescription = null,
                                    tint = c.inkTertiary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    )
                    SettingsGroupDivider()
                    SettingsRowCard(
                        icon = PhosphorIcons.Wallet,
                        iconBg = if (anyBalanceEnabled) c.mintSoft else c.surfaceMuted,
                        iconTint = if (anyBalanceEnabled) c.mintOnSoft else c.inkSecondary,
                        title = stringResource(R.string.settings_balance_title),
                        subtitle = balanceSubtitle,
                        onClick = onOpenBalanceOverview,
                        testTag = "settings_balance_row",
                        grouped = true,
                        selected = isSplitPane && selectedSection == SettingsRootSection.BALANCE,
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (anyBalanceEnabled) c.mintSoft else c.surfaceMuted
                                ) {
                                    Text(
                                        text = stringResource(
                                            if (anyBalanceEnabled) {
                                                R.string.settings_balance_badge_on
                                            } else {
                                                R.string.settings_balance_badge_off
                                            }
                                        ),
                                        style = t.caption3,
                                        color = if (anyBalanceEnabled) c.mintOnSoft else c.inkSecondary,
                                        modifier = Modifier.padding(horizontal = AppSpacing.s75, vertical = AppSpacing.s50)
                                    )
                                }
                                Spacer(modifier = Modifier.width(AppSpacing.s75))
                                Icon(
                                    imageVector = PhosphorIcons.CaretRight,
                                    contentDescription = null,
                                    tint = c.inkTertiary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    )
                }

                // 3. Calls & Sound
                SettingsSectionHeader(title = stringResource(R.string.settings_section_calls_sound))
                SettingsGroupedCard {
                    SettingsRowCard(
                        icon = PhosphorIcons.Bell,
                        iconBg = if (callNotificationsHealthy) c.mintSoft else c.warningSoft,
                        iconTint = if (callNotificationsHealthy) c.mintOnSoft else c.warning,
                        title = stringResource(R.string.settings_sound_notification),
                        subtitle = stringResource(R.string.settings_sound_notification_desc),
                        onClick = onOpenSoundNotification,
                        testTag = "settings_sound_notification_row",
                        grouped = true,
                        selected = isSplitPane && selectedSection == SettingsRootSection.SOUND_NOTIFICATION,
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (callNotificationsHealthy) c.mintSoft else c.warningSoft
                                ) {
                                    Text(
                                        text = stringResource(
                                            if (callNotificationsHealthy) {
                                                R.string.settings_call_notifications_badge_active
                                            } else {
                                                R.string.settings_call_notifications_badge_check
                                            }
                                        ),
                                        style = t.caption3,
                                        color = if (callNotificationsHealthy) c.mintOnSoft else c.warning,
                                        modifier = Modifier.padding(horizontal = AppSpacing.s75, vertical = AppSpacing.s50)
                                    )
                                }
                                Spacer(modifier = Modifier.width(AppSpacing.s75))
                                Icon(
                                    imageVector = PhosphorIcons.CaretRight,
                                    contentDescription = null,
                                    tint = c.inkTertiary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    )
                    SettingsGroupDivider()
                    SettingsRowCard(
                        icon = PhosphorIcons.Record,
                        iconBg = c.destructiveSoft,
                        iconTint = c.destructive,
                        title = stringResource(R.string.settings_call_recording),
                        subtitle = buildString {
                            append(if (autoRecordEnabled) "Auto record on" else "Manual recording")
                            append(" • ")
                            append("$recordingsCount saved")
                        },
                        onClick = onOpenCallRecording,
                        testTag = "settings_call_recording_row",
                        grouped = true,
                        selected = isSplitPane && selectedSection == SettingsRootSection.CALL_RECORDING,
                        trailing = {
                            Icon(
                                imageVector = PhosphorIcons.CaretRight,
                                contentDescription = null,
                                tint = c.inkTertiary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    )
                    SettingsGroupDivider()
                    SettingsRowCard(
                        icon = PhosphorIcons.CalendarClock,
                        iconBg = if (upcomingScheduledCallsCount > 0) c.mintSoft else c.surfaceMuted,
                        iconTint = if (upcomingScheduledCallsCount > 0) c.mintOnSoft else c.inkSecondary,
                        title = stringResource(R.string.settings_scheduled_calls_title),
                        subtitle = stringResource(R.string.settings_scheduled_calls_desc),
                        onClick = onOpenScheduledCalls,
                        testTag = "settings_scheduled_calls_row",
                        grouped = true,
                        selected = isSplitPane && selectedSection == SettingsRootSection.SCHEDULED_CALLS,
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (upcomingScheduledCallsCount > 0) {
                                    Surface(shape = CircleShape, color = c.mintSoft) {
                                        Text(
                                            text = "$upcomingScheduledCallsCount",
                                            style = t.monoCaption,
                                            color = c.mintOnSoft,
                                            modifier = Modifier.padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s50)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(AppSpacing.s75))
                                }
                                Icon(
                                    imageVector = PhosphorIcons.CaretRight,
                                    contentDescription = null,
                                    tint = c.inkTertiary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    )
                    if (CALLER_ID_FEATURE_ENABLED) {
                        SettingsGroupDivider()
                        SettingsRowCard(
                            icon = PhosphorIcons.ShieldCheck,
                            iconBg = if (callerIdActive) c.mintSoft else c.surfaceMuted,
                            iconTint = if (callerIdActive) c.mintOnSoft else c.inkSecondary,
                            title = stringResource(R.string.settings_caller_id_title),
                            subtitle = callerIdSubtitle,
                            enabled = true,
                            onClick = onOpenCallerIdSpam,
                            testTag = "settings_caller_id_row",
                            grouped = true,
                            selected = isSplitPane && selectedSection == SettingsRootSection.CALLER_ID_SPAM,
                            trailing = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Surface(
                                        shape = CircleShape,
                                        color = when {
                                            callerIdActive -> c.mintSoft
                                            callerIdSessionState.isLoggedIn -> c.warningSoft
                                            else -> c.surfaceMuted
                                        }
                                    ) {
                                        Text(
                                            text = callerIdBadgeText,
                                            style = t.caption3,
                                            color = when {
                                                callerIdActive -> c.mintOnSoft
                                                callerIdSessionState.isLoggedIn -> c.warning
                                                else -> c.inkSecondary
                                            },
                                            modifier = Modifier.padding(horizontal = AppSpacing.s75, vertical = AppSpacing.s50)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(AppSpacing.s75))
                                    Icon(
                                        imageVector = PhosphorIcons.CaretRight,
                                        contentDescription = null,
                                        tint = c.inkTertiary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        )
                    }
                    SettingsGroupDivider()
                    SettingsRowCard(
                        icon = PhosphorIcons.Prohibit,
                        iconBg = if (supportsBlocklist) c.destructiveSoft else c.surfaceMuted,
                        iconTint = if (supportsBlocklist) c.destructive else c.inkTertiary,
                        title = stringResource(R.string.settings_blocklist),
                        subtitle = when {
                            supportsBlocklist -> stringResource(R.string.settings_blocklist_desc)
                            !hasTelephony -> stringResource(R.string.device_feature_requires_telephony)
                            else -> stringResource(R.string.device_feature_blocklist_unavailable)
                        },
                        enabled = supportsBlocklist,
                        onClick = onOpenBlocklist,
                        testTag = "settings_blocklist_row",
                        grouped = true,
                        trailing = {
                            if (supportsBlocklist) {
                                Icon(
                                    imageVector = PhosphorIcons.CaretRight,
                                    contentDescription = null,
                                    tint = c.inkTertiary,
                                    modifier = Modifier.size(18.dp)
                                )
                            } else {
                                Surface(shape = CircleShape, color = c.surfaceMuted) {
                                    Text(
                                        text = stringResource(R.string.device_feature_unavailable_badge),
                                        style = t.caption3,
                                        color = c.inkTertiary,
                                        modifier = Modifier.padding(horizontal = AppSpacing.s75, vertical = AppSpacing.s50)
                                    )
                                }
                            }
                        }
                    )
                    SettingsGroupDivider()
                    SettingsRowCard(
                        icon = PhosphorIcons.SlidersHorizontal,
                        iconBg = if (hasTelephony) c.mintSoft else c.surfaceMuted,
                        iconTint = if (hasTelephony) c.mintOnSoft else c.inkTertiary,
                        title = stringResource(R.string.settings_additional_settings),
                        subtitle = if (hasTelephony) {
                            stringResource(R.string.settings_additional_settings_desc)
                        } else {
                            stringResource(R.string.device_feature_requires_telephony)
                        },
                        enabled = hasTelephony,
                        onClick = onOpenAdditionalSettings,
                        testTag = "settings_additional_settings_row",
                        grouped = true,
                        trailing = {
                            if (hasTelephony) {
                                Icon(
                                    imageVector = PhosphorIcons.CaretRight,
                                    contentDescription = null,
                                    tint = c.inkTertiary,
                                    modifier = Modifier.size(18.dp)
                                )
                            } else {
                                Surface(shape = CircleShape, color = c.surfaceMuted) {
                                    Text(
                                        text = stringResource(R.string.device_feature_unavailable_badge),
                                        style = t.caption3,
                                        color = c.inkTertiary,
                                        modifier = Modifier.padding(horizontal = AppSpacing.s75, vertical = AppSpacing.s50)
                                    )
                                }
                            }
                        }
                    )
                }

                // 4. Privacy & Security
                SettingsSectionHeader(title = stringResource(R.string.settings_section_privacy))
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_security_card"),
                    shape = RoundedCornerShape(cardRadius),
                    color = c.surface,
                    border = BorderStroke(1.dp, c.outline)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                horizontal = metrics.cardPaddingHorizontal,
                                vertical = metrics.cardPaddingVertical
                            ),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(nestedIconRadius))
                                    .background(c.mintSoft),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = PhosphorIcons.ShieldCheck,
                                    contentDescription = null,
                                    tint = c.mintOnSoft,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(AppSpacing.s100))
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_security_title),
                                    style = t.body3,
                                    color = c.inkPrimary
                                )
                                Text(
                                    text = stringResource(R.string.settings_security_subtitle),
                                    style = t.caption5,
                                    color = c.inkSecondary
                                )
                            }
                        }

                        HorizontalDivider(color = c.outline)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(AppRadius.md))
                                .toggleable(
                                    value = screenPrivacyLockEnabled,
                                    role = Role.Switch,
                                    onValueChange = onToggleScreenPrivacyLock
                                )
                                .padding(vertical = AppSpacing.s25)
                                .testTag("settings_screen_privacy_row"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_screen_privacy_title),
                                    style = t.body4,
                                    color = c.inkPrimary
                                )
                                Text(
                                    text = stringResource(R.string.settings_screen_privacy_desc),
                                    style = t.caption5,
                                    color = c.inkSecondary
                                )
                            }
                            Spacer(modifier = Modifier.width(AppSpacing.s75))
                            Switch(
                                checked = screenPrivacyLockEnabled,
                                onCheckedChange = null,
                                modifier = Modifier.testTag("settings_screen_privacy_switch"),
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = c.onAccent,
                                    checkedTrackColor = c.mint,
                                    uncheckedThumbColor = c.inkTertiary,
                                    uncheckedTrackColor = c.surfaceMuted,
                                    uncheckedBorderColor = c.outline
                                )
                            )
                        }
                    }
                }

                // 5. Data & Diagnostics
                val diagnosticLogsEnabled by com.clros.diagnostics.DiagnosticErrorLogger.isEnabled.collectAsStateWithLifecycle()
                val diagnosticLogEntries by com.clros.diagnostics.DiagnosticErrorLogger.entries.collectAsStateWithLifecycle()
                val diagnosticLogCount = diagnosticLogEntries.size
                val hasCrashOrError = diagnosticLogEntries.any {
                    it.severity == com.clros.diagnostics.DiagnosticLogSeverity.CRASH ||
                        it.severity == com.clros.diagnostics.DiagnosticLogSeverity.ERROR
                }
                val diagnosticSubtitle = when {
                    !diagnosticLogsEnabled -> stringResource(R.string.settings_diagnostic_logs_subtitle_off)
                    diagnosticLogCount == 0 -> stringResource(R.string.settings_diagnostic_logs_subtitle_on_empty)
                    else -> stringResource(R.string.settings_diagnostic_logs_subtitle_on_count, diagnosticLogCount)
                }

                SettingsSectionHeader(title = stringResource(R.string.settings_section_data_diagnostics))
                SettingsGroupedCard {
                    SettingsRowCard(
                        icon = PhosphorIcons.ChartBar,
                        iconBg = c.mintSoft,
                        iconTint = c.mintOnSoft,
                        title = stringResource(R.string.usage_stats_title),
                        subtitle = stringResource(R.string.usage_stats_preview_subtitle),
                        onClick = onOpenUsageStatistics,
                        testTag = "settings_usage_statistics_row",
                        grouped = true,
                        selected = isSplitPane && selectedSection == SettingsRootSection.USAGE_STATISTICS,
                        trailing = {
                            Icon(
                                imageVector = PhosphorIcons.CaretRight,
                                contentDescription = null,
                                tint = c.inkTertiary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    )
                    SettingsGroupDivider()
                    SettingsRowCard(
                        icon = PhosphorIcons.ClockCounterClockwise,
                        iconBg = c.mintSoft,
                        iconTint = c.mintOnSoft,
                        title = stringResource(R.string.settings_backup_restore_title),
                        subtitle = if (backupCount > 0) {
                            stringResource(
                                R.string.settings_backup_restore_subtitle_count,
                                backupCount,
                                stringResource(R.string.settings_backup_restore_badge)
                            )
                        } else {
                            stringResource(R.string.settings_backup_restore_subtitle_empty)
                        },
                        onClick = onOpenBackupRestore,
                        testTag = "settings_backup_restore_row",
                        grouped = true,
                        selected = isSplitPane && selectedSection == SettingsRootSection.BACKUP_RESTORE,
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (backupCount > 0) {
                                    Surface(shape = CircleShape, color = c.mintSoft) {
                                        Text(
                                            text = "$backupCount",
                                            style = t.monoCaption,
                                            color = c.mintOnSoft,
                                            modifier = Modifier.padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s50)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(AppSpacing.s75))
                                }
                                Icon(
                                    imageVector = PhosphorIcons.CaretRight,
                                    contentDescription = null,
                                    tint = c.inkTertiary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    )
                    SettingsGroupDivider()
                    SettingsRowCard(
                        icon = PhosphorIcons.Note,
                        iconBg = when {
                            !diagnosticLogsEnabled -> c.surfaceMuted
                            hasCrashOrError -> c.destructiveSoft
                            diagnosticLogCount > 0 -> c.warningSoft
                            else -> c.mintSoft
                        },
                        iconTint = when {
                            !diagnosticLogsEnabled -> c.inkSecondary
                            hasCrashOrError -> c.destructive
                            diagnosticLogCount > 0 -> c.warning
                            else -> c.mintOnSoft
                        },
                        title = stringResource(R.string.settings_diagnostic_logs_title),
                        subtitle = diagnosticSubtitle,
                        onClick = onOpenDiagnosticLogs,
                        testTag = "settings_diagnostic_logs_row",
                        grouped = true,
                        selected = isSplitPane && selectedSection == SettingsRootSection.DIAGNOSTIC_LOGS,
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    shape = CircleShape,
                                    color = when {
                                        !diagnosticLogsEnabled -> c.surfaceMuted
                                        hasCrashOrError -> c.destructiveSoft
                                        diagnosticLogCount > 0 -> c.warningSoft
                                        else -> c.mintSoft
                                    }
                                ) {
                                    Text(
                                        text = when {
                                            !diagnosticLogsEnabled -> stringResource(R.string.settings_diagnostic_logs_badge_off)
                                            diagnosticLogCount > 0 -> "$diagnosticLogCount"
                                            else -> stringResource(R.string.settings_diagnostic_logs_badge_on)
                                        },
                                        style = if (diagnosticLogsEnabled && diagnosticLogCount > 0) t.monoCaption else t.caption3,
                                        color = when {
                                            !diagnosticLogsEnabled -> c.inkSecondary
                                            hasCrashOrError -> c.destructive
                                            diagnosticLogCount > 0 -> c.warning
                                            else -> c.mintOnSoft
                                        },
                                        modifier = Modifier.padding(horizontal = AppSpacing.s75, vertical = AppSpacing.s50)
                                    )
                                }
                                Spacer(modifier = Modifier.width(AppSpacing.s75))
                                Icon(
                                    imageVector = PhosphorIcons.CaretRight,
                                    contentDescription = null,
                                    tint = c.inkTertiary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    )
                }

                // 6. About
                SettingsSectionHeader(title = stringResource(R.string.settings_section_about))
                Surface(
                    onClick = onOpenAppInfo,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .pressScale()
                        .testTag("settings_app_info_button"),
                    shape = RoundedCornerShape(cardRadius),
                    color = if (isSplitPane && selectedSection == SettingsRootSection.APP_INFO) {
                        c.mintSoft.copy(alpha = 0.72f)
                    } else {
                        c.surface
                    },
                    border = BorderStroke(
                        1.dp,
                        if (isSplitPane && selectedSection == SettingsRootSection.APP_INFO) c.mint else c.outline
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                horizontal = AppSpacing.s100,
                                vertical = AppSpacing.s100
                            ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(nestedIconRadius.coerceAtLeast(AppRadius.md)))
                                .background(c.surfaceMuted),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = PhosphorIcons.Info,
                                contentDescription = null,
                                tint = c.inkPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(AppSpacing.s100))
                        Text(
                            text = stringResource(R.string.settings_app_info_title),
                            style = t.body2,
                            color = c.inkPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        if (appUpdateState.isUpdateAvailable) {
                            Surface(
                                shape = CircleShape,
                                color = c.mintSoft,
                                modifier = Modifier.testTag("settings_app_info_update_badge")
                            ) {
                                Text(
                                    text = stringResource(R.string.app_update_badge_short),
                                    style = t.caption3,
                                    color = c.mintOnSoft,
                                    modifier = Modifier.padding(
                                        horizontal = AppSpacing.s100,
                                        vertical = AppSpacing.s50
                                    )
                                )
                            }
                            Spacer(modifier = Modifier.width(AppSpacing.s75))
                        }
                        Icon(
                            imageVector = PhosphorIcons.CaretRight,
                            contentDescription = null,
                            tint = c.inkTertiary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // Protocol footer info card (hidden when SIP feature is turned off in Default Phone mode)
                if (isSipActive) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = AppSpacing.s50),
                        shape = RoundedCornerShape(AppRadius.xl),
                        color = c.surfaceMuted,
                        border = BorderStroke(1.dp, c.outline)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s100),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "CLros Phone configuration",
                                style = t.body4,
                                color = c.inkPrimary
                            )
                            Text(
                                text = "Transport: SIP over UDP / TCP / TLS • Custom port & proxy supported",
                                style = t.monoCaption,
                                color = c.inkSecondary
                            )
                        }
                    }
                }
            }
        }
    }

    // Calling mode switcher bottom sheet
    if (showModeSwitcherSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showModeSwitcherSheet = false },
            sheetState = sheetState,
            containerColor = c.surface,
            shape = RoundedCornerShape(topStart = AppRadius.xxl, topEnd = AppRadius.xxl)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = AppSpacing.s300, vertical = AppSpacing.s75),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.s100)
            ) {
                Text(
                    text = stringResource(R.string.calling_mode_title),
                    style = t.heading6,
                    color = c.inkPrimary
                )
                Text(
                    text = "Switch between default phone dialer (SIM + SIP) and SIP only calling anytime.",
                    style = t.caption5,
                    color = c.inkSecondary
                )

                CallingModeOptionCard(
                    title = stringResource(R.string.calling_mode_default_title),
                    subtitle = if (hasTelephony) {
                        stringResource(R.string.calling_mode_default_desc)
                    } else {
                        stringResource(R.string.device_feature_requires_telephony)
                    },
                    icon = PhosphorIcons.Phone,
                    selected = hasTelephony && callingMode == AppCallingMode.DEFAULT_DIALER_PLUS_SIP,
                    enabled = hasTelephony,
                    onClick = {
                        showModeSwitcherSheet = false
                        onSelectCallingMode(AppCallingMode.DEFAULT_DIALER_PLUS_SIP)
                    },
                    testTag = "settings_switch_default_plus_sip"
                )

                CallingModeOptionCard(
                    title = stringResource(R.string.calling_mode_sip_only_title),
                    subtitle = stringResource(R.string.calling_mode_sip_only_desc),
                    icon = PhosphorIcons.Globe,
                    selected = callingMode == AppCallingMode.ONLY_SIP,
                    onClick = {
                        showModeSwitcherSheet = false
                        onSelectCallingMode(AppCallingMode.ONLY_SIP)
                    },
                    testTag = "settings_switch_only_sip"
                )

                if (callingMode == AppCallingMode.DEFAULT_DIALER_PLUS_SIP && !isDefaultDialer) {
                    Button(
                        onClick = {
                            showModeSwitcherSheet = false
                            onRequestDefaultDialerRole()
                        },
                        contentPadding = PaddingValues(horizontal = AppSpacing.s100, vertical = AppSpacing.s75),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = metrics.primaryButtonMinHeight)
                            .pressScale()
                            .testTag("settings_request_default_role_button"),
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = c.mint,
                            contentColor = c.onAccent
                        )
                    ) {
                        Text("Set CLros Phone as default phone app", style = t.buttonMd)
                    }
                }

                Spacer(modifier = Modifier.height(AppSpacing.s75))
            }
        }
    }

}

@Composable
private fun SettingsSectionHeader(
    title: String,
    topPadding: Dp = AppSpacing.s100
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    Text(
        text = title,
        style = t.caption3,
        color = c.inkSecondary,
        modifier = Modifier.padding(
            start = AppSpacing.s75,
            top = topPadding
        )
    )
}

@Composable
private fun SettingsGroupedCard(
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    val c = LocalAppColors.current
    val surfacePolicy = LocalSurfaceEffectPolicy.current
    val radii = LocalSurfaceThemeRadii.current
    val isDefault = surfacePolicy.theme == AppSurfaceTheme.DEFAULT
    val cardShape = RoundedCornerShape(radii.groupedCard)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .surfaceCardContainer(
                shape = cardShape,
                baseColor = c.surface,
                colors = c,
                policy = surfacePolicy,
                cornerRadiusDp = radii.groupedCard
            ),
        shape = cardShape,
        color = if (isDefault) c.surface else Color.Transparent,
        border = if (isDefault) BorderStroke(1.dp, c.outline) else null
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            content = content
        )
    }
}

@Composable
private fun SettingsGroupDivider() {
    val c = LocalAppColors.current
    HorizontalDivider(
        color = c.outline.copy(alpha = 0.7f),
        modifier = Modifier.padding(start = 62.dp)
    )
}

@Composable
internal fun SettingsRowCard(
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String,
    enabled: Boolean = true,
    grouped: Boolean = false,
    selected: Boolean = false,
    trailing: @Composable () -> Unit
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val metrics = LocalAppDisplayMetrics.current
    val surfacePolicy = LocalSurfaceEffectPolicy.current
    val radii = LocalSurfaceThemeRadii.current
    val isDefault = surfacePolicy.theme == AppSurfaceTheme.DEFAULT
    val cardRadius = if (grouped) 0.dp else radii.card
    val cardShape = RoundedCornerShape(cardRadius)
    val nestedIconRadius = AppRadius.nested(radii.card, metrics.cardPaddingHorizontal)
    val minHeight = if (grouped) 66.dp else 72.dp

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = minHeight)
            .then(
                if (!grouped && !isDefault) {
                    Modifier.surfaceCardContainer(
                        shape = cardShape,
                        baseColor = if (enabled) c.surface else c.surfaceMuted.copy(alpha = 0.65f),
                        colors = c,
                        policy = surfacePolicy,
                        selected = selected && enabled,
                        cornerRadiusDp = cardRadius
                    )
                } else {
                    Modifier
                }
            )
            .clip(cardShape)
            .then(
                if (enabled) {
                    Modifier
                        .then(if (grouped) Modifier else Modifier.pressScale())
                        .clickable(onClick = onClick)
                } else {
                    Modifier
                }
            )
            .semantics { if (!enabled) disabled() }
            .testTag(testTag),
        shape = cardShape,
        color = when {
            selected && enabled && grouped -> c.mintSoft.copy(alpha = if (surfacePolicy.theme == AppSurfaceTheme.LIQUID_GLASS) 0.58f else 0.72f)
            selected && enabled && isDefault -> c.mintSoft.copy(alpha = 0.72f)
            !grouped && !isDefault -> Color.Transparent
            grouped && enabled -> Color.Transparent
            grouped -> c.surfaceMuted.copy(alpha = 0.45f)
            enabled -> c.surface
            else -> c.surfaceMuted.copy(alpha = 0.65f)
        },
        border = if (grouped || !isDefault) {
            null
        } else {
            BorderStroke(1.dp, if (enabled) c.outline else c.outline.copy(alpha = 0.6f))
        }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = minHeight)
                .padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s100),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val iconShape = RoundedCornerShape(nestedIconRadius.coerceAtLeast(AppRadius.md))
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .then(
                        if (enabled && surfacePolicy.useClayDepth) {
                            Modifier.clayInteractiveSurface(
                                shape = iconShape,
                                baseColor = iconBg,
                                isDark = c.isDark,
                                policy = surfacePolicy,
                                elevationDp = 2.dp
                            )
                        } else {
                            Modifier
                                .clip(iconShape)
                                .background(if (enabled) iconBg else c.surfaceMuted.copy(alpha = 0.7f))
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (enabled) iconTint else c.inkTertiary.copy(alpha = 0.6f),
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(AppSpacing.s100))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = t.body2,
                    color = if (enabled) c.inkPrimary else c.inkTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = t.caption5,
                    color = if (enabled) c.inkSecondary else c.inkTertiary,
                    maxLines = if (enabled) 1 else 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(AppSpacing.s75))
            trailing()
        }
    }
}

/**
 * Formats the compact single-line summary shown on a shrunk SIP account card in Calling Accounts.
 */
fun formatSipCallOptionsSummary(
    receiveIncomingCalls: Boolean,
    keepAliveInBackground: Boolean
): String = when {
    !receiveIncomingCalls -> "Receive: No"
    keepAliveInBackground -> "Receive: Yes · Background: On"
    else -> "Receive: Yes · Background: Off"
}

@Composable
fun CallingAccountsScreen(
    callingMode: AppCallingMode,
    sipFeatureEnabled: Boolean = true,
    accounts: List<SipAccountConfig>,
    accountStates: List<SipAccountRuntimeState>,
    displayNameHistory: List<String>,
    serverSuggestionHistory: List<SipServerSuggestion>,
    onBack: () -> Unit,
    onSetSipFeatureEnabled: (Boolean) -> Unit = {},
    onUpdateAccountCallOptions: (accountId: String, receiveIncomingCalls: Boolean, keepAliveInBackground: Boolean) -> Unit = { _, _, _ -> },
    onAddAccount: (
        customName: String,
        username: String,
        authUsername: String,
        password: String,
        serverDomain: String,
        rawPort: String,
        transport: SipTransportProtocol,
        outboundProxy: String
    ) -> String?,
    onEditAccount: (
        accountId: String,
        customName: String,
        username: String,
        authUsername: String,
        password: String,
        serverDomain: String,
        rawPort: String,
        transport: SipTransportProtocol,
        outboundProxy: String
    ) -> String?,
    onRemoveAccount: (String) -> Unit,
    onReorderAccounts: (fromIndex: Int, toIndex: Int) -> Unit,
    onOpenCallLogImporter: () -> Unit = {},
    onOpenAudioCodecs: () -> Unit = {},
    onOpenMissedCallsSettings: () -> Unit = {},
    universalSipBalanceEnabled: Boolean = false,
    mizuBalanceStates: Map<String, MizuBalanceUiState> = emptyMap(),
    onOpenMizuBalanceDialog: (String) -> Unit = {},
    simBalanceEnabled: Boolean = false,
    simBalanceStates: List<SimBalanceUiState> = emptyList(),
    onConfigureSimOperators: () -> Unit = {},
    onRefreshSimBalance: (String) -> Unit = {},
    onOpenSimBalanceDetail: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val metrics = LocalAppDisplayMetrics.current

    val context = LocalContext.current
    val reducedMotion = remember(context) { AppMotion.isReducedMotion(context) }

    var showOverflowMenu by remember { mutableStateOf(false) }
    var showAddAccountSheet by remember { mutableStateOf(false) }
    var showAddAccountFullScreen by remember { mutableStateOf(false) }
    var addAccountDraft by remember { mutableStateOf(defaultAddSipAccountDraft(accounts)) }
    var editingAccount by remember { mutableStateOf<SipAccountConfig?>(null) }
    var editAccountDraft by remember { mutableStateOf(AddSipAccountDraft()) }
    var pendingDeleteAccount by remember { mutableStateOf<SipAccountConfig?>(null) }

    val stateById = remember(accountStates) { accountStates.associateBy { it.id } }
    val rowSwapThresholdPx = with(LocalDensity.current) { 64.dp.toPx() }
    var draggingAccountId by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }

    val currentAccounts by rememberUpdatedState(accounts)
    val currentOnReorder by rememberUpdatedState(onReorderAccounts)

    Box(
        modifier = modifier
            .fillMaxSize()
            .surfaceAmbientBackground()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
            contentAlignment = Alignment.TopCenter
        ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
        ) {
            // Top bar with X/3 counter pill
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.s75, vertical = AppSpacing.s100),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .pressScale()
                            .testTag("calling_accounts_back_button")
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
                        text = stringResource(R.string.settings_calling_accounts),
                        style = t.heading6,
                        color = c.inkPrimary
                    )
                }

                val isSipToggleAvailable = callingMode == AppCallingMode.DEFAULT_DIALER_PLUS_SIP
                val effectiveSipEnabled = !isSipToggleAvailable || sipFeatureEnabled

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = CircleShape,
                        color = if (effectiveSipEnabled) c.mintSoft else c.surfaceMuted
                    ) {
                        Text(
                            text = if (effectiveSipEnabled) "${accounts.size} / $MAX_SIP_ACCOUNTS" else "Off",
                            style = if (effectiveSipEnabled) t.monoCaption else t.caption3,
                            color = if (effectiveSipEnabled) c.mintOnSoft else c.inkSecondary,
                            modifier = Modifier.padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s50)
                        )
                    }
                    Box {
                        IconButton(
                            onClick = { showOverflowMenu = true },
                            modifier = Modifier
                                .size(48.dp)
                                .pressScale()
                                .testTag("calling_accounts_more_button")
                        ) {
                            Icon(
                                imageVector = PhosphorIcons.DotsThreeVertical,
                                contentDescription = stringResource(R.string.calling_accounts_more_options_cd),
                                tint = c.inkPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false },
                            containerColor = c.surface,
                            shape = RoundedCornerShape(AppRadius.xl),
                            border = BorderStroke(1.dp, c.outline),
                            modifier = Modifier.testTag("calling_accounts_more_menu")
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = stringResource(R.string.calling_accounts_menu_call_logs),
                                        style = t.body3,
                                        color = c.inkPrimary
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = PhosphorIcons.ClockCounterClockwise,
                                        contentDescription = null,
                                        tint = c.mint,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    onOpenCallLogImporter()
                                },
                                modifier = Modifier.testTag("calling_accounts_menu_call_logs")
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = stringResource(R.string.calling_accounts_menu_audio_codecs),
                                        style = t.body3,
                                        color = c.inkPrimary
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = PhosphorIcons.SlidersHorizontal,
                                        contentDescription = null,
                                        tint = c.mint,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    onOpenAudioCodecs()
                                },
                                modifier = Modifier.testTag("calling_accounts_menu_audio_codecs")
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = stringResource(R.string.calling_accounts_menu_missed_calls),
                                        style = t.body3,
                                        color = c.inkPrimary
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = PhosphorIcons.PhoneMissed,
                                        contentDescription = null,
                                        tint = c.mint,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    onOpenMissedCallsSettings()
                                },
                                modifier = Modifier.testTag("calling_accounts_menu_missed_calls")
                            )
                        }
                    }
                }
            }

            val isSipToggleAvailable = callingMode == AppCallingMode.DEFAULT_DIALER_PLUS_SIP
            val effectiveSipEnabled = !isSipToggleAvailable || sipFeatureEnabled

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = metrics.horizontalGutter, vertical = AppSpacing.s50),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.s75)
            ) {
                if (isSipToggleAvailable && simBalanceEnabled && simBalanceStates.isNotEmpty()) {
                    CallingAccountsSimBalanceSection(
                        simStates = simBalanceStates,
                        onConfigureOperators = onConfigureSimOperators,
                        onRefreshSim = onRefreshSimBalance,
                        onOpenSimDetail = onOpenSimBalanceDetail
                    )
                }

                // Master SIP feature switch when running in Default Phone mode
                if (isSipToggleAvailable) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sip_feature_master_card"),
                        shape = RoundedCornerShape(AppRadius.xxl),
                        color = c.surface,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (sipFeatureEnabled) c.mint.copy(alpha = 0.45f) else c.outline
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = AppSpacing.s200, vertical = AppSpacing.s100),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s100)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(if (sipFeatureEnabled) c.mintSoft else c.surfaceMuted),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = PhosphorIcons.Globe,
                                    contentDescription = null,
                                    tint = if (sipFeatureEnabled) c.mintOnSoft else c.inkSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.sip_feature_master_title),
                                    style = t.body1,
                                    color = c.inkPrimary
                                )
                                Text(
                                    text = stringResource(
                                        if (sipFeatureEnabled) R.string.sip_feature_master_enabled_desc
                                        else R.string.sip_feature_master_disabled_desc
                                    ),
                                    style = t.caption5,
                                    color = c.inkSecondary
                                )
                            }
                            Switch(
                                checked = sipFeatureEnabled,
                                onCheckedChange = onSetSipFeatureEnabled,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = c.onAccent,
                                    checkedTrackColor = c.mint,
                                    uncheckedThumbColor = c.inkSecondary,
                                    uncheckedTrackColor = c.surfaceMuted,
                                    uncheckedBorderColor = c.outline
                                ),
                                modifier = Modifier.testTag("sip_feature_master_switch")
                            )
                        }
                    }
                }

                if (!effectiveSipEnabled) {
                    // Calm paused notice when SIP feature is turned off in Default Phone mode
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sip_feature_paused_card"),
                        shape = RoundedCornerShape(AppRadius.xxl),
                        color = c.surfaceMuted,
                        border = BorderStroke(1.dp, c.outline)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(AppSpacing.s200),
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.s50)
                        ) {
                            Text(
                                text = stringResource(R.string.sip_feature_paused_notice_title),
                                style = t.body2,
                                color = c.inkPrimary
                            )
                            Text(
                                text = if (accounts.isNotEmpty()) {
                                    stringResource(R.string.sip_feature_paused_notice_body, accounts.size)
                                } else {
                                    stringResource(R.string.sip_feature_paused_empty_body)
                                },
                                style = t.caption5,
                                color = c.inkSecondary
                            )
                        }
                    }
                } else {
                    Text(
                        text = if (accounts.isEmpty()) {
                            "Add a SIP account below to enable SIP calling from the swipe up call button."
                        } else {
                            stringResource(R.string.calling_accounts_subtitle)
                        },
                        style = t.caption5,
                        color = c.inkSecondary,
                        modifier = Modifier.padding(horizontal = AppSpacing.s50)
                    )

                    // Reorderable compact SIP account cards
                    if (accounts.isNotEmpty()) {
                        Column(
                            modifier = Modifier.animateContentSize(animationSpec = AppMotion.stateSpec()),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            accounts.forEachIndexed { index, account ->
                                key(account.id) {
                                    val runtime = stateById[account.id]
                                    val isDragging = draggingAccountId == account.id
                                    val statusState = runtime?.state ?: SipConnectionState.OFFLINE
                                    val isPaused = runtime?.isPaused == true
                                    val (badgeBg, badgeText, badgeLabel) = when {
                                        isPaused -> Triple(c.surfaceMuted, c.inkSecondary, "Paused")
                                        !account.receiveIncomingCalls && statusState == SipConnectionState.REGISTERED ->
                                            Triple(c.mintSoft, c.mintOnSoft, stringResource(R.string.sip_status_outbound_only))
                                        statusState == SipConnectionState.REGISTERED -> Triple(c.mintSoft, c.mintOnSoft, "${account.transport.label} registered")
                                        statusState == SipConnectionState.CONNECTING -> Triple(c.warningSoft, c.warning, "Connecting…")
                                        statusState == SipConnectionState.ERROR -> Triple(c.destructiveSoft, c.destructive, "Failed")
                                        else -> Triple(c.surfaceMuted, c.inkSecondary, "Offline")
                                    }
                                    var optionsExpanded by remember(account.id) { mutableStateOf(false) }
                                    val chevronRotation by animateFloatAsState(
                                        targetValue = if (optionsExpanded) 180f else 0f,
                                        animationSpec = AppMotion.stateSpec(),
                                        label = "sip_options_chevron_${account.id}"
                                    )

                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .zIndex(if (isDragging) 10f else 0f)
                                            .graphicsLayer {
                                                translationY = if (isDragging) dragOffsetY else 0f
                                                scaleX = if (isDragging) 1.02f else 1f
                                                scaleY = if (isDragging) 1.02f else 1f
                                            }
                                            .testTag("sip_account_card_${index + 1}"),
                                        shape = RoundedCornerShape(AppRadius.xl),
                                        color = c.surface,
                                        border = BorderStroke(
                                            width = if (isDragging) 1.5.dp else 1.dp,
                                            color = if (isDragging) c.mint else c.outline
                                        )
                                    ) {
                                        Column(modifier = Modifier.fillMaxWidth()) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 6.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                // Compact drag handle
                                                Box(
                                                    modifier = Modifier
                                                        .width(28.dp)
                                                        .height(38.dp)
                                                        .clip(RoundedCornerShape(AppRadius.md))
                                                        .pointerInput(account.id) {
                                                            detectDragGestures(
                                                                onDragStart = {
                                                                    draggingAccountId = account.id
                                                                    dragOffsetY = 0f
                                                                },
                                                                onDragCancel = {
                                                                    draggingAccountId = null
                                                                    dragOffsetY = 0f
                                                                },
                                                                onDragEnd = {
                                                                    draggingAccountId = null
                                                                    dragOffsetY = 0f
                                                                },
                                                                onDrag = { change, dragAmount ->
                                                                    change.consume()
                                                                    dragOffsetY += dragAmount.y
                                                                    val curIdx = currentAccounts.indexOfFirst { it.id == account.id }
                                                                    if (curIdx >= 0) {
                                                                        if (dragOffsetY > rowSwapThresholdPx && curIdx < currentAccounts.lastIndex) {
                                                                            currentOnReorder(curIdx, curIdx + 1)
                                                                            dragOffsetY -= rowSwapThresholdPx
                                                                        } else if (dragOffsetY < -rowSwapThresholdPx && curIdx > 0) {
                                                                            currentOnReorder(curIdx, curIdx - 1)
                                                                            dragOffsetY += rowSwapThresholdPx
                                                                        }
                                                                    }
                                                                }
                                                            )
                                                        }
                                                        .testTag("drag_handle_${index + 1}"),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = PhosphorIcons.DotsSixVertical,
                                                        contentDescription = "Drag to reorder ${account.displayName}",
                                                        tint = if (isDragging) c.mint else c.inkTertiary,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }

                                                // Compact slot priority badge (1..5)
                                                Box(
                                                    modifier = Modifier
                                                        .size(26.dp)
                                                        .clip(CircleShape)
                                                        .background(if (index == 0) c.mint else c.mintSoft),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = "${index + 1}",
                                                        style = t.monoCaption,
                                                        color = if (index == 0) c.onAccent else c.mintOnSoft
                                                    )
                                                }

                                                Spacer(modifier = Modifier.width(AppSpacing.s75))

                                                Column(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .clip(RoundedCornerShape(AppRadius.sm))
                                                        .clickable { optionsExpanded = !optionsExpanded }
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        Text(
                                                            text = account.displayName,
                                                            style = t.body3,
                                                            color = c.inkPrimary,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                            modifier = Modifier.weight(1f, fill = false)
                                                        )
                                                        Surface(shape = CircleShape, color = badgeBg) {
                                                            Text(
                                                                text = badgeLabel,
                                                                style = t.caption5,
                                                                color = badgeText,
                                                                maxLines = 1,
                                                                modifier = Modifier.padding(
                                                                    horizontal = 6.dp,
                                                                    vertical = 1.dp
                                                                )
                                                            )
                                                        }
                                                    }
                                                    Spacer(modifier = Modifier.height(1.dp))
                                                    Text(
                                                        text = "${account.username} • ${account.formattedServerEndpoint()}",
                                                        style = t.monoCaption,
                                                        color = c.inkSecondary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }

                                                IconButton(
                                                    onClick = {
                                                        editingAccount = account
                                                        editAccountDraft = account.toAddSipAccountDraft()
                                                    },
                                                    modifier = Modifier
                                                        .size(36.dp)
                                                        .pressScale()
                                                        .testTag("edit_account_${index + 1}")
                                                ) {
                                                    Icon(
                                                        imageVector = PhosphorIcons.PencilSimple,
                                                        contentDescription = "Edit ${account.displayName}",
                                                        tint = c.mintOnSoft,
                                                        modifier = Modifier.size(17.dp)
                                                    )
                                                }

                                                IconButton(
                                                    onClick = { pendingDeleteAccount = account },
                                                    modifier = Modifier
                                                        .size(36.dp)
                                                        .pressScale()
                                                        .testTag("remove_account_${index + 1}")
                                                ) {
                                                    Icon(
                                                        imageVector = PhosphorIcons.Trash,
                                                        contentDescription = "Remove ${account.displayName}",
                                                        tint = c.destructive,
                                                        modifier = Modifier.size(17.dp)
                                                    )
                                                }
                                            }

                                            HorizontalDivider(
                                                color = c.outline.copy(alpha = 0.45f),
                                                modifier = Modifier.padding(horizontal = AppSpacing.s75)
                                            )

                                            // Compact summary bar (tap to expand or collapse Receive calls & Background alive)
                                            val summaryDotColor = when {
                                                !account.receiveIncomingCalls -> c.inkTertiary
                                                account.keepAliveInBackground -> c.mint
                                                else -> c.mint.copy(alpha = 0.65f)
                                            }
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(min = 34.dp)
                                                    .clickable { optionsExpanded = !optionsExpanded }
                                                    .padding(horizontal = AppSpacing.s100, vertical = 5.dp)
                                                    .testTag("sip_acc_options_toggle_${index + 1}"),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(5.dp)
                                                        .clip(CircleShape)
                                                        .background(summaryDotColor)
                                                )
                                                Text(
                                                    text = formatSipCallOptionsSummary(
                                                        receiveIncomingCalls = account.receiveIncomingCalls,
                                                        keepAliveInBackground = account.keepAliveInBackground
                                                    ),
                                                    style = t.caption5,
                                                    color = c.inkSecondary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Icon(
                                                    imageVector = PhosphorIcons.CaretDown,
                                                    contentDescription = stringResource(
                                                        if (optionsExpanded) R.string.sip_call_options_collapse_cd
                                                        else R.string.sip_call_options_expand_cd
                                                    ),
                                                    tint = c.inkSecondary,
                                                    modifier = Modifier
                                                        .size(14.dp)
                                                        .rotate(chevronRotation)
                                                )
                                            }

                                            // Expandable compact menu: Receive calls (Yes / No) + Background alive
                                            AnimatedVisibility(
                                                visible = optionsExpanded,
                                                enter = expandVertically(animationSpec = AppMotion.stateSpec()) +
                                                    fadeIn(animationSpec = AppMotion.stateSpec()),
                                                exit = shrinkVertically(animationSpec = AppMotion.stateSpec()) +
                                                    fadeOut(animationSpec = AppMotion.stateSpec())
                                            ) {
                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .background(c.surfaceMuted.copy(alpha = 0.45f))
                                                        .padding(
                                                            horizontal = AppSpacing.s100,
                                                            vertical = 4.dp
                                                        ),
                                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                                ) {
                                                    // 1. Receive calls (Yes / No)
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .heightIn(min = 40.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                                                    ) {
                                                        Column(
                                                            modifier = Modifier.weight(1f),
                                                            verticalArrangement = Arrangement.spacedBy(1.dp)
                                                        ) {
                                                            Text(
                                                                text = stringResource(R.string.sip_receive_calls_label),
                                                                style = t.caption3,
                                                                color = c.inkPrimary,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                            Text(
                                                                text = stringResource(
                                                                    if (account.receiveIncomingCalls) R.string.sip_receive_calls_yes_desc
                                                                    else R.string.sip_receive_calls_no_desc
                                                                ),
                                                                style = t.caption5,
                                                                color = c.inkSecondary,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                        }

                                                        Row(
                                                            modifier = Modifier
                                                                .clip(RoundedCornerShape(AppRadius.md))
                                                                .background(c.surfaceMuted)
                                                                .padding(2.dp),
                                                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                                                            verticalAlignment = Alignment.CenterVertically
                                                        ) {
                                                            val yesSelected = account.receiveIncomingCalls
                                                            Box(
                                                                modifier = Modifier
                                                                    .heightIn(min = 32.dp)
                                                                    .widthIn(min = 42.dp)
                                                                    .clip(RoundedCornerShape(AppRadius.sm))
                                                                    .clickable {
                                                                        if (!yesSelected) {
                                                                            onUpdateAccountCallOptions(
                                                                                account.id,
                                                                                true,
                                                                                account.keepAliveInBackground
                                                                            )
                                                                        }
                                                                    }
                                                                    .testTag("sip_acc_receive_yes_${index + 1}"),
                                                                contentAlignment = Alignment.Center
                                                            ) {
                                                                Surface(
                                                                    shape = RoundedCornerShape(AppRadius.sm),
                                                                    color = if (yesSelected) c.mintSoft else Color.Transparent,
                                                                    border = if (yesSelected) BorderStroke(1.dp, c.mint.copy(alpha = 0.45f)) else null
                                                                ) {
                                                                    Text(
                                                                        text = stringResource(R.string.sip_receive_calls_yes),
                                                                        style = if (yesSelected) t.caption3 else t.caption4,
                                                                        color = if (yesSelected) c.mintOnSoft else c.inkSecondary,
                                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                                    )
                                                                }
                                                            }
                                                            Box(
                                                                modifier = Modifier
                                                                    .heightIn(min = 32.dp)
                                                                    .widthIn(min = 42.dp)
                                                                    .clip(RoundedCornerShape(AppRadius.sm))
                                                                    .clickable {
                                                                        if (yesSelected) {
                                                                            onUpdateAccountCallOptions(
                                                                                account.id,
                                                                                false,
                                                                                account.keepAliveInBackground
                                                                            )
                                                                        }
                                                                    }
                                                                    .testTag("sip_acc_receive_no_${index + 1}"),
                                                                contentAlignment = Alignment.Center
                                                            ) {
                                                                Surface(
                                                                    shape = RoundedCornerShape(AppRadius.sm),
                                                                    color = if (!yesSelected) c.surface else Color.Transparent,
                                                                    border = if (!yesSelected) BorderStroke(1.dp, c.outline) else null
                                                                ) {
                                                                    Text(
                                                                        text = stringResource(R.string.sip_receive_calls_no),
                                                                        style = if (!yesSelected) t.caption3 else t.caption4,
                                                                        color = if (!yesSelected) c.inkPrimary else c.inkSecondary,
                                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                                    )
                                                                }
                                                            }
                                                        }
                                                    }

                                                    HorizontalDivider(color = c.outline.copy(alpha = 0.45f))

                                                    // 2. Background alive (only active when Receive calls is Yes)
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .heightIn(min = 40.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                                                    ) {
                                                        Column(
                                                            modifier = Modifier.weight(1f),
                                                            verticalArrangement = Arrangement.spacedBy(1.dp)
                                                        ) {
                                                            Text(
                                                                text = stringResource(R.string.sip_background_alive_label),
                                                                style = t.caption3,
                                                                color = if (account.receiveIncomingCalls) c.inkPrimary else c.inkTertiary,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                            Text(
                                                                text = stringResource(
                                                                    when {
                                                                        !account.receiveIncomingCalls -> R.string.sip_background_alive_disabled_desc
                                                                        account.keepAliveInBackground -> R.string.sip_background_alive_on_desc
                                                                        else -> R.string.sip_background_alive_off_desc
                                                                    }
                                                                ),
                                                                style = t.caption5,
                                                                color = if (account.receiveIncomingCalls) c.inkSecondary else c.inkTertiary,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                        }
                                                        Switch(
                                                            checked = account.receiveIncomingCalls && account.keepAliveInBackground,
                                                            enabled = account.receiveIncomingCalls,
                                                            onCheckedChange = { checked ->
                                                                onUpdateAccountCallOptions(
                                                                    account.id,
                                                                    account.receiveIncomingCalls,
                                                                    checked
                                                                )
                                                            },
                                                            colors = SwitchDefaults.colors(
                                                                checkedThumbColor = c.onAccent,
                                                                checkedTrackColor = c.mint,
                                                                uncheckedThumbColor = c.inkSecondary,
                                                                uncheckedTrackColor = c.surfaceMuted,
                                                                uncheckedBorderColor = c.outline
                                                            ),
                                                            modifier = Modifier
                                                                .scale(0.80f)
                                                                .testTag("sip_acc_bg_alive_${index + 1}")
                                                        )
                                                    }

                                                    // 3. Isolated MizuDroid-style Balance row for non-BanglaCall/Weblink SIP accounts
                                                    val mizuState = if (universalSipBalanceEnabled) {
                                                        mizuBalanceStates[account.id]
                                                    } else {
                                                        null
                                                    }
                                                    if (mizuState != null) {
                                                        HorizontalDivider(
                                                            color = c.outline.copy(alpha = 0.45f)
                                                        )
                                                        Row(
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .heightIn(min = 48.dp)
                                                                .clip(RoundedCornerShape(AppRadius.sm))
                                                                .clickable { onOpenMizuBalanceDialog(account.id) }
                                                                .padding(vertical = 4.dp)
                                                                .testTag("sip_acc_mizu_balance_${index + 1}"),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                                                        ) {
                                                            Column(
                                                                modifier = Modifier.weight(1f),
                                                                verticalArrangement = Arrangement.spacedBy(1.dp)
                                                            ) {
                                                                Text(
                                                                    text = stringResource(R.string.mizu_balance_setup_row_label),
                                                                    style = t.caption3,
                                                                    color = c.inkPrimary,
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis
                                                                )
                                                                Text(
                                                                    text = stringResource(
                                                                        if (mizuState.hasApiUrl) R.string.mizu_balance_setup_row_desc_configured
                                                                        else R.string.mizu_balance_setup_row_desc_auto
                                                                    ),
                                                                    style = t.caption5,
                                                                    color = c.inkSecondary,
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis
                                                                )
                                                            }
                                                            MizuBalanceBadgePill(
                                                                state = mizuState,
                                                                isAccountOnline = runtime?.state == SipConnectionState.REGISTERED,
                                                                compactForTightChip = true,
                                                                onClick = null,
                                                                testTag = "sip_acc_mizu_balance_pill_${index + 1}"
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Compact "+ Add account" action button -> opens swipeable AddSipAccountBottomSheet
                    if (accounts.size < MAX_SIP_ACCOUNTS) {
                        Button(
                            onClick = {
                                addAccountDraft = defaultAddSipAccountDraft(accounts)
                                showAddAccountFullScreen = false
                                showAddAccountSheet = true
                            },
                            contentPadding = PaddingValues(horizontal = AppSpacing.s200, vertical = AppSpacing.s100),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = metrics.primaryButtonMinHeight.coerceAtLeast(52.dp))
                                .pressScale()
                                .testTag("open_add_account_popup_button"),
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = c.mint,
                                contentColor = c.onAccent
                            )
                        ) {
                            Icon(
                                imageVector = PhosphorIcons.Plus,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(AppSpacing.s75))
                            Text(
                                text = stringResource(R.string.calling_accounts_add_button),
                                style = t.buttonMd
                            )
                        }
                    } else {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("calling_accounts_limit_card"),
                            shape = RoundedCornerShape(AppRadius.xl),
                            color = c.mintSoft,
                            border = BorderStroke(1.dp, c.mint.copy(alpha = 0.35f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = AppSpacing.s200, vertical = AppSpacing.s100),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                            ) {
                                Icon(
                                    imageVector = PhosphorIcons.CheckCircle,
                                    contentDescription = null,
                                    tint = c.mintOnSoft,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = stringResource(R.string.calling_accounts_limit_reached),
                                    style = t.caption4,
                                    color = c.mintOnSoft
                                )
                            }
                        }
                    }

                    // Dialpad multi account hint card
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(AppRadius.xl),
                        color = c.surfaceMuted,
                        border = BorderStroke(1.dp, c.outline)
                    ) {
                        Text(
                            text = if (callingMode == AppCallingMode.DEFAULT_DIALER_PLUS_SIP) {
                                "Swipe up on the dialpad call button to access SIP calling: 1 account shows 1 call button • 2 accounts show 2 side by side buttons • 3–5 accounts open the SIP options picker."
                            } else {
                                "Dialpad behavior: 1 account shows 1 call button • 2 accounts show 2 side by side buttons • 3–5 accounts open the calling account picker. Drag handles up or down to set Slot 1 priority."
                            },
                            style = t.caption5,
                            color = c.inkSecondary,
                            modifier = Modifier.padding(AppSpacing.s200)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(AppSpacing.s200))
            }
        }
        }

        // Swipeable Add SIP account bottom sheet (compact 3 fields -> swipe up to expand all options)
        AddSipAccountBottomSheet(
            visible = showAddAccountSheet,
            draft = addAccountDraft,
            onDraftChange = { addAccountDraft = it },
            accounts = accounts,
            displayNameHistory = displayNameHistory,
            serverSuggestionHistory = serverSuggestionHistory,
            onDismiss = { showAddAccountSheet = false },
            onOpenFullPage = {
                showAddAccountSheet = false
                showAddAccountFullScreen = true
            },
            onSave = { submitted ->
                val error = onAddAccount(
                    submitted.displayName,
                    submitted.username,
                    submitted.authUsername,
                    submitted.password,
                    submitted.server,
                    submitted.port,
                    submitted.transport,
                    submitted.outboundProxy
                )
                if (error == null) {
                    showAddAccountSheet = false
                    addAccountDraft = defaultAddSipAccountDraft(accounts)
                }
                error
            }
        )

        // Dedicated full-screen Add SIP account page ("More options" from bottom sheet)
        AnimatedVisibility(
            visible = showAddAccountFullScreen,
            enter = AppMotion.screenEnter(reducedMotion),
            exit = AppMotion.screenExit(reducedMotion)
        ) {
            AddSipAccountFullScreen(
                draft = addAccountDraft,
                onDraftChange = { addAccountDraft = it },
                accounts = accounts,
                displayNameHistory = displayNameHistory,
                serverSuggestionHistory = serverSuggestionHistory,
                onBack = { showAddAccountFullScreen = false },
                onSave = { submitted ->
                    val error = onAddAccount(
                        submitted.displayName,
                        submitted.username,
                        submitted.authUsername,
                        submitted.password,
                        submitted.server,
                        submitted.port,
                        submitted.transport,
                        submitted.outboundProxy
                    )
                    if (error == null) {
                        showAddAccountFullScreen = false
                        addAccountDraft = defaultAddSipAccountDraft(accounts)
                    }
                    error
                }
            )
        }
        // Swipe-up Edit SIP account bottom sheet (opens pre-expanded with all options, matching Add SIP)
        AddSipAccountBottomSheet(
            visible = editingAccount != null,
            draft = editAccountDraft,
            onDraftChange = { editAccountDraft = it },
            accounts = accounts,
            displayNameHistory = displayNameHistory,
            serverSuggestionHistory = serverSuggestionHistory,
            onDismiss = { editingAccount = null },
            onSave = { submitted ->
                val targetAccount = editingAccount ?: return@AddSipAccountBottomSheet "Account not found."
                val error = onEditAccount(
                    targetAccount.id,
                    submitted.displayName,
                    submitted.username,
                    submitted.authUsername,
                    submitted.password,
                    submitted.server,
                    submitted.port,
                    submitted.transport,
                    submitted.outboundProxy
                )
                if (error == null) {
                    editingAccount = null
                }
                error
            },
            isEditMode = true,
            startExpanded = true
        )
    }

    // Confirm delete SIP account dialog
    pendingDeleteAccount?.let { accountToDelete ->
        val slotIndex = accounts.indexOfFirst { it.id == accountToDelete.id }.coerceAtLeast(0)
        val displayLabel = accountToDelete.callLineLabel(slotIndex)
        val isLastOnlySipAccount =
            callingMode == AppCallingMode.ONLY_SIP && accounts.size <= 1
        AlertDialog(
            onDismissRequest = { pendingDeleteAccount = null },
            containerColor = c.surface,
            titleContentColor = c.inkPrimary,
            textContentColor = c.inkSecondary,
            title = {
                Text(
                    text = stringResource(R.string.remove_account_dialog_title),
                    style = t.heading6,
                    color = c.inkPrimary
                )
            },
            text = {
                Text(
                    text = if (isLastOnlySipAccount) {
                        "Remove $displayLabel (${accountToDelete.username})? Since this is your only SIP account in Only SIP mode, removing it will sign out to the SIP login screen."
                    } else {
                        "Remove $displayLabel (${accountToDelete.username}) from your configured SIP accounts? You can add it again later."
                    },
                    style = t.body3,
                    color = c.inkSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDeleteAccount = null
                        onRemoveAccount(accountToDelete.id)
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = c.destructive,
                        contentColor = c.onAccent
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("confirm_remove_account_button")
                ) {
                    Text(
                        text = stringResource(R.string.remove_account_dialog_confirm),
                        style = t.buttonMd
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingDeleteAccount = null },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("cancel_remove_account_button")
                ) {
                    Text(
                        text = "Cancel",
                        style = t.buttonMd,
                        color = c.inkSecondary
                    )
                }
            }
        )
    }
}

@Composable
internal fun SuggestionChipPill(
    text: String,
    onClick: () -> Unit,
    testTag: String,
    selected: Boolean = false
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    Surface(
        modifier = Modifier
            .heightIn(min = 34.dp)
            .clip(CircleShape)
            .pressScale()
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = CircleShape,
        color = if (selected) c.mint else c.mintSoft,
        border = BorderStroke(1.dp, if (selected) c.mint else c.mint.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s50),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (selected) {
                Icon(
                    imageVector = PhosphorIcons.Check,
                    contentDescription = null,
                    tint = c.onAccent,
                    modifier = Modifier.size(13.dp)
                )
            }
            Text(
                text = text,
                style = t.caption4,
                color = if (selected) c.onAccent else c.mintOnSoft,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
internal fun SipTransportSelectorRow(
    selected: SipTransportProtocol,
    onSelect: (SipTransportProtocol) -> Unit,
    radius: androidx.compose.ui.unit.Dp,
    tagPrefix: String
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(radius))
            .background(c.surfaceMuted)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SipTransportProtocol.entries.forEach { proto ->
            val isSelected = selected == proto
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(AppRadius.md))
                    .pressScale()
                    .clickable { onSelect(proto) }
                    .testTag("${tagPrefix}_${proto.name.lowercase()}"),
                shape = RoundedCornerShape(AppRadius.md),
                color = if (isSelected) c.mintSoft else Color.Transparent,
                border = if (isSelected) BorderStroke(1.dp, c.mint.copy(alpha = 0.45f)) else null
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = proto.label,
                        style = if (isSelected) t.caption3 else t.caption4,
                        color = if (isSelected) c.mintOnSoft else c.inkSecondary,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}



@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountPickerBottomSheet(
    target: AccountPickerTarget,
    activeSims: List<TelecomSimInfo>,
    accounts: List<SipAccountConfig>,
    accountStates: List<SipAccountRuntimeState>,
    billingStates: Map<String, SipAccountBillingUiState> = emptyMap(),
    universalSipBalanceEnabled: Boolean = false,
    mizuBalanceStates: Map<String, MizuBalanceUiState> = emptyMap(),
    simBalanceEnabled: Boolean = false,
    simBalanceStates: List<SimBalanceUiState> = emptyList(),
    onSelectSim: (TelecomSimInfo) -> Unit,
    onSelectAccount: (Int) -> Unit,
    onBalancePillClick: (String) -> Unit = {},
    onMizuBalancePillClick: (String) -> Unit = {},
    onSimBalancePillClick: (String) -> Unit = {},
    onDismiss: () -> Unit
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val stateById = remember(accountStates) { accountStates.associateBy { it.id } }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = c.surface,
        shape = RoundedCornerShape(topStart = AppRadius.xxl, topEnd = AppRadius.xxl)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = AppSpacing.s200, vertical = AppSpacing.s50),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.s75)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.s50),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "Select calling account",
                    style = t.body1,
                    color = c.inkPrimary
                )
                Text(
                    text = "Calling ${target.displayName?.takeIf { it.isNotBlank() } ?: target.number}",
                    style = if (target.displayName.isNullOrBlank()) t.monoCaption else t.caption5,
                    color = c.inkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Native SIM options
            if (target.includeSimOptions && activeSims.isNotEmpty()) {
                activeSims.forEach { sim ->
                    val simState = if (simBalanceEnabled) {
                        val key = SimBalancePolicy.storageKey(sim)
                        simBalanceStates.firstOrNull { it.storageKey == key }
                            ?: simBalanceStates.firstOrNull {
                                it.subscriptionId == sim.subscriptionId && it.slotIndex == sim.slotIndex
                            }
                    } else {
                        null
                    }
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(AppRadius.lg))
                            .pressScale()
                            .clickable { onSelectSim(sim) }
                            .testTag("sim_picker_option_${sim.slotIndex}"),
                        shape = RoundedCornerShape(AppRadius.lg),
                        color = c.surfaceMuted,
                        border = BorderStroke(1.dp, c.outline)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(c.surfaceRaised),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = PhosphorIcons.SimCard,
                                    contentDescription = null,
                                    tint = c.inkPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = "SIM${sim.slotIndex} \"${sim.displayName.uppercase()}\"",
                                        style = t.buttonSm,
                                        color = c.inkPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (simState != null) {
                                        SimBalanceBadgePill(
                                            state = simState,
                                            compactInRow = true,
                                            onClick = {
                                                onDismiss()
                                                onSimBalancePillClick(simState.storageKey)
                                            },
                                            testTag = "sim_picker_balance_${sim.slotIndex}"
                                        )
                                    }
                                }
                                val simSubLine = buildString {
                                    append("SIM ${sim.slotIndex} • ")
                                    if (simState != null) {
                                        append(simState.operator.shortLabel)
                                        val exp = simState.compactExpiryDate
                                        if (!simState.operator.isUnderDevelopment && !exp.isNullOrBlank()) {
                                            append(" • Exp ")
                                            append(exp)
                                        }
                                    } else {
                                        append("Cellular")
                                    }
                                }
                                Text(
                                    text = simSubLine,
                                    style = t.monoCaption,
                                    color = c.inkSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Icon(
                                imageVector = PhosphorIcons.Phone,
                                contentDescription = "Call with ${sim.displayName}",
                                tint = c.mint,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // SIP UDP account options
            accounts.forEachIndexed { idx, acc ->
                val last3 = acc.username.takeLast(3)
                val runtimeState = stateById[acc.id]?.state ?: SipConnectionState.OFFLINE
                val dotColor = when (runtimeState) {
                    SipConnectionState.REGISTERED -> c.mint
                    SipConnectionState.CONNECTING -> c.warning
                    else -> c.destructive
                }

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(AppRadius.lg))
                        .pressScale()
                        .clickable { onSelectAccount(idx) }
                        .testTag("account_picker_option_${idx + 1}"),
                    shape = RoundedCornerShape(AppRadius.lg),
                    color = c.surfaceMuted,
                    border = BorderStroke(1.dp, c.outline)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(c.mint),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${idx + 1}",
                                style = t.monoBodySm,
                                color = c.onAccent
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        val billing = billingStates[acc.id]
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "SIP${idx + 1} \"${acc.displayName.uppercase()}\" ($last3)",
                                    style = t.buttonSm,
                                    color = c.inkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                val mizuState = if (universalSipBalanceEnabled && billing?.isSupported != true) {
                                    mizuBalanceStates[acc.id]
                                } else {
                                    null
                                }
                                if (mizuState != null) {
                                    MizuBalanceBadgePill(
                                        state = mizuState,
                                        isAccountOnline = runtimeState == SipConnectionState.REGISTERED,
                                        compactForTightChip = true,
                                        compactInRow = true,
                                        onClick = {
                                            onDismiss()
                                            onMizuBalancePillClick(acc.id)
                                        },
                                        testTag = "account_picker_mizu_balance_${idx + 1}"
                                    )
                                } else if (billing != null) {
                                    SipBalanceBadgePill(
                                        billing = billing,
                                        isAccountOnline = runtimeState == SipConnectionState.REGISTERED,
                                        compactForTightChip = true,
                                        onClick = if (billing.balanceConsent != SipBalanceConsent.ENABLED) {
                                            {
                                                onDismiss()
                                                onBalancePillClick(acc.id)
                                            }
                                        } else null,
                                        testTag = "account_picker_balance_${idx + 1}"
                                    )
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(AppSpacing.s50)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(dotColor)
                                )
                                Text(
                                    text = "${acc.username} • ${acc.formattedServerEndpoint()}",
                                    style = t.monoCaption,
                                    color = c.inkSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Icon(
                            imageVector = PhosphorIcons.Phone,
                            contentDescription = "Call with ${acc.displayName}",
                            tint = c.mint,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            HorizontalDivider(
                color = c.outline,
                modifier = Modifier.padding(top = AppSpacing.s25)
            )

            TextButton(
                onClick = onDismiss,
                contentPadding = PaddingValues(horizontal = AppSpacing.s100, vertical = AppSpacing.s50),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .pressScale()
                    .testTag("account_picker_cancel")
            ) {
                Text(
                    text = "CANCEL",
                    style = t.buttonSm,
                    color = c.inkSecondary
                )
            }
        }
    }
}

@Composable
fun SipAccountDialDialog(
    target: AccountPickerTarget,
    accounts: List<SipAccountConfig>,
    accountStates: List<SipAccountRuntimeState>,
    billingStates: Map<String, SipAccountBillingUiState> = emptyMap(),
    universalSipBalanceEnabled: Boolean = false,
    mizuBalanceStates: Map<String, MizuBalanceUiState> = emptyMap(),
    onSelectAccount: (Int) -> Unit,
    onBalancePillClick: (String) -> Unit = {},
    onMizuBalancePillClick: (String) -> Unit = {},
    onDismiss: () -> Unit
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val stateById = remember(accountStates) { accountStates.associateBy { it.id } }
    val calleeHeadline = target.displayName?.takeIf { it.isNotBlank() } ?: target.number

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        shape = RoundedCornerShape(AppRadius.xxl),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.s25)) {
                Text(
                    text = stringResource(R.string.dial_popup_title),
                    style = t.heading6,
                    color = c.inkPrimary
                )
                Text(
                    text = if (!target.displayName.isNullOrBlank()) {
                        "Dialing $calleeHeadline (${target.number})"
                    } else {
                        "Dialing ${target.number}"
                    },
                    style = t.monoCaption,
                    color = c.inkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.s100)
            ) {
                accounts.forEachIndexed { idx, acc ->
                    val runtimeState = stateById[acc.id]?.state ?: SipConnectionState.OFFLINE
                    val (dotColor, statusText) = when (runtimeState) {
                        SipConnectionState.REGISTERED -> c.mint to "Online"
                        SipConnectionState.CONNECTING -> c.warning to "Connecting"
                        else -> c.destructive to "Offline"
                    }

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(AppRadius.xl))
                            .pressScale()
                            .clickable { onSelectAccount(idx) }
                            .testTag("sip_dial_dialog_account_${idx + 1}"),
                        shape = RoundedCornerShape(AppRadius.xl),
                        color = c.surfaceMuted,
                        border = BorderStroke(1.dp, c.outline)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s100),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(c.mint),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${idx + 1}",
                                    style = t.monoBodySm,
                                    color = c.onAccent
                                )
                            }
                            Spacer(modifier = Modifier.width(AppSpacing.s100))
                            val billing = billingStates[acc.id]
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = acc.displayName,
                                        style = t.body4,
                                        color = c.inkPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    val mizuState = if (universalSipBalanceEnabled && billing?.isSupported != true) {
                                        mizuBalanceStates[acc.id]
                                    } else {
                                        null
                                    }
                                    if (mizuState != null) {
                                        MizuBalanceBadgePill(
                                            state = mizuState,
                                            isAccountOnline = runtimeState == SipConnectionState.REGISTERED,
                                            compactForTightChip = true,
                                            onClick = {
                                                onDismiss()
                                                onMizuBalancePillClick(acc.id)
                                            },
                                            testTag = "sip_dial_dialog_mizu_balance_${idx + 1}"
                                        )
                                    } else if (billing != null) {
                                        SipBalanceBadgePill(
                                            billing = billing,
                                            isAccountOnline = runtimeState == SipConnectionState.REGISTERED,
                                            compactForTightChip = true,
                                            onClick = if (billing.balanceConsent != SipBalanceConsent.ENABLED) {
                                                {
                                                    onDismiss()
                                                    onBalancePillClick(acc.id)
                                                }
                                            } else null,
                                            testTag = "sip_dial_dialog_balance_${idx + 1}"
                                        )
                                    }
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.s50)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(dotColor)
                                    )
                                    Text(
                                        text = "${acc.username} • $statusText",
                                        style = t.monoCaption,
                                        color = c.inkSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(AppSpacing.s100))
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(c.mintSoft),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = PhosphorIcons.Phone,
                                    contentDescription = "Call with ${acc.displayName}",
                                    tint = c.mintOnSoft,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                contentPadding = PaddingValues(horizontal = AppSpacing.s100, vertical = AppSpacing.s75),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .pressScale()
                    .testTag("sip_dial_dialog_cancel")
            ) {
                Text(
                    text = stringResource(R.string.action_cancel),
                    style = t.buttonSm,
                    color = c.inkSecondary
                )
            }
        }
    )
}

@Composable
fun OverlayPermissionDialog(
    onEnableOverlay: () -> Unit,
    onDismiss: () -> Unit
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        shape = RoundedCornerShape(AppRadius.xxl),
        icon = {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(c.mintSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = PhosphorIcons.Stack,
                    contentDescription = null,
                    tint = c.mintOnSoft,
                    modifier = Modifier.size(24.dp)
                )
            }
        },
        title = {
            Text(
                text = "Enable floating call overlay",
                style = t.heading6,
                color = c.inkPrimary
            )
        },
        text = {
            Text(
                text = "Allow CLros Phone to display a fixed dark call popup at the top when calls arrive or are minimized. Swipe up to hide it into the notification shade with no duplicate banner. If you keep it off, Android uses the standard call notification banner instead.",
                style = t.body6,
                color = c.inkSecondary
            )
        },
        confirmButton = {
            Button(
                onClick = onEnableOverlay,
                contentPadding = PaddingValues(horizontal = AppSpacing.s100, vertical = AppSpacing.s75),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = c.mint,
                    contentColor = c.onAccent
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .pressScale()
                    .testTag("overlay_dialog_enable_button")
            ) {
                Text("Allow in Settings", style = t.buttonSm)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                contentPadding = PaddingValues(horizontal = AppSpacing.s100, vertical = AppSpacing.s75),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .pressScale()
                    .testTag("overlay_dialog_later_button")
            ) {
                Text("Keep off", style = t.buttonSm, color = c.inkSecondary)
            }
        }
    )
}
