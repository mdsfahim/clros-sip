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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.clros.BuildConfig
import com.clros.R
import com.clros.callerid.CALLER_ID_FEATURE_ENABLED
import com.clros.callerid.CallerIdSessionState
import com.clros.callerid.SpamHandlingMode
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
import com.clros.ui.theme.AppThemeMode
import com.clros.ui.theme.LocalAppColors
import com.clros.ui.theme.LocalAppDisplayMetrics
import com.clros.ui.theme.LocalAppTextStyles
import com.clros.ui.theme.PhosphorIcons
import com.clros.ui.theme.pressScale
import com.clros.util.DeviceCapabilities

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
    screenPrivacyLockEnabled: Boolean = false,
    onBack: () -> Unit,
    onOpenThemeSettings: () -> Unit,
    onDialpadHeightScaleChange: (Float) -> Unit,
    onResetDialpadHeightScale: () -> Unit,
    onDualSimCallButtonStyleChange: (DualSimCallButtonStyle) -> Unit,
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
    onOpenFloatingOverlay: () -> Unit,
    onOpenBlocklist: () -> Unit,
    onOpenAdditionalSettings: () -> Unit,
    appUpdateState: com.clros.update.AppUpdateUiState = com.clros.update.AppUpdateUiState(),
    onOpenDiagnosticLogs: () -> Unit = {},
    onOpenAppInfo: () -> Unit = {},
    onToggleScreenPrivacyLock: (Boolean) -> Unit = {},
    onNotify: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val metrics = LocalAppDisplayMetrics.current
    var showModeSwitcherSheet by remember { mutableStateOf(false) }
    var showDialerHeightSheet by remember { mutableStateOf(false) }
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
            .background(c.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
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
                    .padding(horizontal = metrics.horizontalGutter, vertical = AppSpacing.s75),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.s75)
            ) {
                if (appUpdateState.isUpdateAvailable) {
                    SettingsUpdateHighlightCard(
                        updateState = appUpdateState,
                        onClick = onOpenAppInfo
                    )
                }

                // Theme button row -> opens dedicated Theme section (Default / System / Custom 8 shades + brightness)
                val themeColorLabel = when (colorSource) {
                    AppColorSource.DEFAULT -> stringResource(R.string.theme_color_default_title)
                    AppColorSource.SYSTEM -> stringResource(R.string.theme_color_system_title)
                    AppColorSource.CUSTOM -> "${stringResource(R.string.theme_color_custom_title)} (${customColorShade.label})"
                }
                SettingsRowCard(
                    icon = PhosphorIcons.Palette,
                    iconBg = c.mintSoft,
                    iconTint = c.mintOnSoft,
                    title = stringResource(R.string.settings_theme_title),
                    subtitle = "$themeColorLabel • ${themeMode.label}",
                    onClick = onOpenThemeSettings,
                    testTag = "settings_theme_row",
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

                // Dialer height setting -> opens live slider + miniature dialpad preview sheet
                val dialerHeightLabel = DialerHeightConfig.labelForScale(dialpadHeightScale)
                SettingsRowCard(
                    icon = PhosphorIcons.Keypad,
                    iconBg = c.mintSoft,
                    iconTint = c.mintOnSoft,
                    title = stringResource(R.string.settings_dialer_height_title),
                    subtitle = stringResource(R.string.settings_dialer_height_subtitle),
                    onClick = { showDialerHeightSheet = true },
                    testTag = "settings_dialer_height_row",
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(shape = CircleShape, color = c.mintSoft) {
                                Text(
                                    text = dialerHeightLabel,
                                    style = t.caption3,
                                    color = c.mintOnSoft,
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

                // 0. Calling mode
                val isDefaultMode = callingMode == AppCallingMode.DEFAULT_DIALER_PLUS_SIP
                val isSipActive = !isDefaultMode || sipFeatureEnabled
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

                // 1. Calling accounts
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

                // 2. Call recording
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
                    trailing = {
                        Icon(
                            imageVector = PhosphorIcons.CaretRight,
                            contentDescription = null,
                            tint = c.inkTertiary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                )

                // 2b. Noise cancellation (SIM + SIP)
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(cardRadius))
                        .toggleable(
                            value = noiseCancellationEnabled,
                            role = Role.Switch,
                            onValueChange = onToggleNoiseCancellation
                        )
                        .testTag("settings_noise_cancellation_row"),
                    shape = RoundedCornerShape(cardRadius),
                    color = c.surface,
                    border = BorderStroke(1.dp, c.outline)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 64.dp)
                            .padding(
                                horizontal = metrics.cardPaddingHorizontal,
                                vertical = metrics.cardPaddingVertical
                            ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(nestedIconRadius))
                                .background(if (noiseCancellationEnabled) c.mintSoft else c.surfaceMuted),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = PhosphorIcons.Waveform,
                                contentDescription = null,
                                tint = if (noiseCancellationEnabled) c.mintOnSoft else c.inkSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(AppSpacing.s100))
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.settings_noise_cancellation_title),
                                style = t.body3,
                                color = c.inkPrimary
                            )
                            Text(
                                text = stringResource(R.string.settings_noise_cancellation_desc),
                                style = t.caption5,
                                color = c.inkSecondary
                            )
                        }
                        Spacer(modifier = Modifier.width(AppSpacing.s75))
                        Switch(
                            checked = noiseCancellationEnabled,
                            onCheckedChange = null,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = c.onAccent,
                                checkedTrackColor = c.mint,
                                uncheckedThumbColor = c.inkSecondary,
                                uncheckedTrackColor = c.surfaceMuted,
                                uncheckedBorderColor = c.outline
                            ),
                            modifier = Modifier.testTag("settings_noise_cancellation_switch")
                        )
                    }
                }

                // 2c. Balance -> opens dedicated Balance settings section (Universal SIP balance & SIM balance)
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
                SettingsRowCard(
                    icon = PhosphorIcons.Wallet,
                    iconBg = if (anyBalanceEnabled) c.mintSoft else c.surfaceMuted,
                    iconTint = if (anyBalanceEnabled) c.mintOnSoft else c.inkSecondary,
                    title = stringResource(R.string.settings_balance_title),
                    subtitle = balanceSubtitle,
                    onClick = onOpenBalanceOverview,
                    testTag = "settings_balance_row",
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

                // 2c2. Caller ID & Spam -> marked Coming soon & disabled while turned off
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
                SettingsRowCard(
                    icon = PhosphorIcons.ShieldCheck,
                    iconBg = if (callerIdActive) c.mintSoft else c.surfaceMuted,
                    iconTint = when {
                        !CALLER_ID_FEATURE_ENABLED -> c.inkTertiary
                        callerIdActive -> c.mintOnSoft
                        else -> c.inkSecondary
                    },
                    title = stringResource(R.string.settings_caller_id_title),
                    subtitle = callerIdSubtitle,
                    enabled = CALLER_ID_FEATURE_ENABLED,
                    onClick = if (CALLER_ID_FEATURE_ENABLED) onOpenCallerIdSpam else ({}),
                    testTag = "settings_caller_id_row",
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = CircleShape,
                                color = when {
                                    !CALLER_ID_FEATURE_ENABLED -> c.surfaceMuted
                                    callerIdActive -> c.mintSoft
                                    callerIdSessionState.isLoggedIn -> c.warningSoft
                                    else -> c.surfaceMuted
                                }
                            ) {
                                Text(
                                    text = callerIdBadgeText,
                                    style = t.caption3,
                                    color = when {
                                        !CALLER_ID_FEATURE_ENABLED -> c.inkTertiary
                                        callerIdActive -> c.mintOnSoft
                                        callerIdSessionState.isLoggedIn -> c.warning
                                        else -> c.inkSecondary
                                    },
                                    modifier = Modifier.padding(horizontal = AppSpacing.s75, vertical = AppSpacing.s50)
                                )
                            }
                            if (CALLER_ID_FEATURE_ENABLED) {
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

                // 2d. Scheduled calls -> opens upcoming & past scheduled call reminders
                SettingsRowCard(
                    icon = PhosphorIcons.CalendarClock,
                    iconBg = if (upcomingScheduledCallsCount > 0) c.mintSoft else c.surfaceMuted,
                    iconTint = if (upcomingScheduledCallsCount > 0) c.mintOnSoft else c.inkSecondary,
                    title = stringResource(R.string.settings_scheduled_calls_title),
                    subtitle = stringResource(R.string.settings_scheduled_calls_desc),
                    onClick = onOpenScheduledCalls,
                    testTag = "settings_scheduled_calls_row",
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

                // 3. Floating call overlay -> opens dedicated Floating Overlay section
                val overlayActive = supportsOverlay && hasOverlayPermission && isFloatingOverlayEnabled
                val overlayBadgeLabel = when {
                    !supportsOverlay -> stringResource(R.string.device_feature_unavailable_badge)
                    !hasOverlayPermission -> "Permission"
                    overlayActive -> "On"
                    else -> "Off"
                }
                SettingsRowCard(
                    icon = PhosphorIcons.Stack,
                    iconBg = if (overlayActive) c.mintSoft else c.surfaceMuted,
                    iconTint = if (overlayActive) c.mintOnSoft else c.inkSecondary,
                    title = stringResource(R.string.settings_overlay_title),
                    subtitle = when {
                        !supportsOverlay -> stringResource(R.string.device_feature_overlay_unsupported)
                        !hasOverlayPermission -> "Permission check & interactive preview"
                        overlayActive -> "Active • Top floating call pill"
                        else -> "Off • Tap to enable or preview"
                    },
                    enabled = supportsOverlay,
                    onClick = onOpenFloatingOverlay,
                    testTag = "settings_overlay_row",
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

                // 3b. Call notifications -> opens Android App Notification Settings for banners & status bar icons
                val openNotifErrorMsg = stringResource(R.string.settings_call_notifications_open_error)
                SettingsRowCard(
                    icon = PhosphorIcons.Bell,
                    iconBg = if (callNotificationsHealthy) c.mintSoft else c.warningSoft,
                    iconTint = if (callNotificationsHealthy) c.mintOnSoft else c.warning,
                    title = stringResource(R.string.settings_call_notifications),
                    subtitle = stringResource(
                        if (callNotificationsHealthy) {
                            R.string.settings_call_notifications_desc_active
                        } else {
                            R.string.settings_call_notifications_desc_check
                        }
                    ),
                    onClick = {
                        runCatching {
                            context.startActivity(
                                CallNotificationBuilder.createAppNotificationSettingsIntent(context)
                            )
                        }.onFailure {
                            onNotify(openNotifErrorMsg)
                        }
                    },
                    testTag = "settings_call_notifications_row",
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

                // 4. Blocklist (redirects to Android system blocked numbers manager)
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

                // 5. Additional settings (redirects to Android Calling Accounts / System Call Settings)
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

                Spacer(modifier = Modifier.height(AppSpacing.s75))

                // Minimized Security & Encryption card + Screen Privacy Lock toggle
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

                // Protocol footer info card (hidden when SIP feature is turned off in Default Phone mode)
                if (isSipActive) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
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

                // Error & Crash Logs row -> opens dedicated problem-only DiagnosticLogsScreen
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

                // Error & Crash Logs row -> opens dedicated problem-only DiagnosticLogsScreen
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

                // Bottom App info button opening dedicated App Info section
                Surface(
                    onClick = onOpenAppInfo,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = AppSpacing.s25, bottom = AppSpacing.s200)
                        .heightIn(min = 56.dp)
                        .pressScale()
                        .testTag("settings_app_info_button"),
                    shape = RoundedCornerShape(cardRadius),
                    color = c.surface,
                    border = BorderStroke(1.dp, c.outline)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                horizontal = metrics.cardPaddingHorizontal,
                                vertical = metrics.cardPaddingVertical
                            ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(nestedIconRadius))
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
                            style = t.body3,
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

    // Dialer customize sheet (proportional mini phone display preview + 80%..160% height slider + call button style)
    if (showDialerHeightSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val clampedScale = DialerHeightConfig.clamp(dialpadHeightScale)
        val currentLabel = DialerHeightConfig.labelForScale(clampedScale)
        val coveragePercent = DialerHeightConfig.estimatedScreenCoveragePercent(clampedScale)
        val coverageFraction = DialerHeightConfig.estimatedScreenCoverageFraction(clampedScale)
        val isDefaultScale = kotlin.math.abs(clampedScale - DialerHeightConfig.DEFAULT_SCALE) < 0.015f
        val showCallButtonOption = callingMode == AppCallingMode.DEFAULT_DIALER_PLUS_SIP && sipFeatureEnabled
        val isDualSim = activeSimCount >= 2

        val phoneScreenHeightDp = 340f
        val dialpadPreviewHeightDp = (phoneScreenHeightDp * coverageFraction).dp
        val previewPillHeight = (22f + (clampedScale - DialerHeightConfig.MIN_SCALE) * 10f).coerceIn(22f, 30f).dp
        val previewKeyFontSize = (11f + (clampedScale - DialerHeightConfig.MIN_SCALE) * 3.5f).coerceIn(11f, 14f).sp

        ModalBottomSheet(
            onDismissRequest = { showDialerHeightSheet = false },
            sheetState = sheetState,
            containerColor = c.surface,
            shape = RoundedCornerShape(topStart = AppRadius.xxl, topEnd = AppRadius.xxl),
            modifier = Modifier.testTag("settings_dialer_height_sheet")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = AppSpacing.s300, vertical = AppSpacing.s75),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.s100)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_dialer_height_title),
                            style = t.heading6,
                            color = c.inkPrimary
                        )
                        Text(
                            text = stringResource(R.string.settings_dialer_height_subtitle),
                            style = t.caption5,
                            color = c.inkSecondary
                        )
                    }
                    Surface(shape = CircleShape, color = c.mintSoft) {
                        Text(
                            text = currentLabel,
                            style = t.monoCaption,
                            color = c.mintOnSoft,
                            modifier = Modifier.padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s50)
                        )
                    }
                }

                // Proportional mini phone display preview showing exact screen area covered by the dialpad
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                ) {
                    Surface(
                        modifier = Modifier
                            .width(196.dp)
                            .height(phoneScreenHeightDp.dp + 12.dp)
                            .testTag("dialer_height_live_preview"),
                        shape = RoundedCornerShape(26.dp),
                        color = c.surfaceRaised,
                        border = BorderStroke(2.dp, c.outline)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(5.dp)
                                .clip(RoundedCornerShape(21.dp))
                                .background(c.background)
                        ) {
                            Column(modifier = Modifier.fillMaxSize()) {
                                // Top visible phone area (status bar + mock recents list behind dialpad)
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f)
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    // Mini phone status bar & camera punch-hole
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "9:41",
                                            style = t.monoCaption.copy(fontSize = 8.sp, lineHeight = 10.sp),
                                            color = c.inkSecondary
                                        )
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(c.inkTertiary)
                                        )
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(width = 6.dp, height = 4.dp)
                                                    .clip(RoundedCornerShape(1.dp))
                                                    .background(c.inkTertiary)
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .size(width = 10.dp, height = 5.dp)
                                                    .clip(RoundedCornerShape(1.5.dp))
                                                    .background(c.mint)
                                            )
                                        }
                                    }

                                    // Mini app bar
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = stringResource(R.string.app_name),
                                            style = t.caption5.copy(fontSize = 9.sp, lineHeight = 11.sp),
                                            color = c.inkPrimary,
                                            maxLines = 1
                                        )
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(c.mint)
                                        )
                                    }

                                    // Mock recent call rows showing how much of the recents feed stays visible
                                    val mockRows = listOf("Rahim Office" to "01712 • GP", "Support SIP" to "09649 • SIP", "Home" to "01846 • ROBI")
                                    mockRows.forEach { (title, sub) ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(16.dp)
                                                    .clip(CircleShape)
                                                    .background(c.surfaceMuted)
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = title,
                                                    style = t.caption5.copy(fontSize = 8.sp, lineHeight = 10.sp),
                                                    color = c.inkSecondary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = sub,
                                                    style = t.caption5.copy(fontSize = 7.sp, lineHeight = 9.sp),
                                                    color = c.inkTertiary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }

                                // Docked live-scaling mini dialpad occupying exact coverageFraction of mini screen
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(dialpadPreviewHeightDp),
                                    shape = RoundedCornerShape(
                                        topStart = 16.dp,
                                        topEnd = 16.dp,
                                        bottomStart = 0.dp,
                                        bottomEnd = 0.dp
                                    ),
                                    color = c.surface,
                                    border = BorderStroke(1.dp, c.outline)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 8.dp, vertical = 5.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .width(22.dp)
                                                .height(2.5.dp)
                                                .clip(CircleShape)
                                                .background(c.outline)
                                        )
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Text(
                                            text = "01712 345678",
                                            style = t.monoCaption.copy(fontSize = 10.sp, lineHeight = 12.sp),
                                            color = c.inkPrimary,
                                            maxLines = 1
                                        )
                                        Spacer(modifier = Modifier.height(3.dp))

                                        val previewRows = listOf(
                                            listOf('1' to "", '2' to "ABC", '3' to "DEF"),
                                            listOf('4' to "GHI", '5' to "JKL", '6' to "MNO"),
                                            listOf('7' to "PQRS", '8' to "TUV", '9' to "WXYZ"),
                                            listOf('*' to "", '0' to "+", '#' to "")
                                        )
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .weight(1f),
                                            verticalArrangement = Arrangement.SpaceEvenly
                                        ) {
                                            previewRows.forEach { row ->
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .weight(1f),
                                                    horizontalArrangement = Arrangement.SpaceEvenly,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    row.forEach { (digit, subLabel) ->
                                                        Column(
                                                            modifier = Modifier.weight(1f),
                                                            horizontalAlignment = Alignment.CenterHorizontally,
                                                            verticalArrangement = Arrangement.Center
                                                        ) {
                                                            Text(
                                                                text = digit.toString(),
                                                                style = t.monoDialKey.copy(
                                                                    fontSize = previewKeyFontSize,
                                                                    lineHeight = (previewKeyFontSize.value + 1f).sp
                                                                ),
                                                                color = c.inkPrimary
                                                            )
                                                            if (subLabel.isNotEmpty()) {
                                                                Text(
                                                                    text = subLabel,
                                                                    style = t.caption5.copy(fontSize = 6.sp, lineHeight = 7.sp),
                                                                    color = c.inkTertiary
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(4.dp))

                                        // Bottom mini call button row reflecting selected Call Button Style
                                        val effectiveSimCount = activeSimCount.coerceAtLeast(1)
                                        val previewButtonMode = resolveDialpadCallButtonMode(
                                            callingMode = callingMode,
                                            activeSimCount = effectiveSimCount,
                                            sipAccountCount = configuredAccountCount.coerceAtLeast(
                                                if (!isDualSim && dualSimCallButtonStyle == DualSimCallButtonStyle.AUTO) 1 else configuredAccountCount
                                            ),
                                            dualSimStyle = dualSimCallButtonStyle,
                                            sipFeatureEnabled = sipFeatureEnabled
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = PhosphorIcons.Keypad,
                                                contentDescription = null,
                                                tint = c.inkSecondary,
                                                modifier = Modifier.size(11.dp)
                                            )
                                            Row(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(previewPillHeight)
                                                    .clip(RoundedCornerShape(AppRadius.lg))
                                                    .background(c.mint)
                                                    .padding(horizontal = 6.dp),
                                                horizontalArrangement = Arrangement.Center,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    imageVector = PhosphorIcons.PhoneFilled,
                                                    contentDescription = null,
                                                    tint = c.onAccent,
                                                    modifier = Modifier.size(10.dp)
                                                )
                                                Spacer(modifier = Modifier.width(3.dp))
                                                val pillText = when {
                                                    previewButtonMode == DialpadCallButtonMode.SIM_ONLY ->
                                                        if (isDualSim) "SIM 1 | 2" else "SIM 1"
                                                    showCallButtonOption && previewButtonMode == DialpadCallButtonMode.SPLIT_ONE_SIM_ONE_SIP ->
                                                        "SIM | SIP"
                                                    showCallButtonOption && previewButtonMode == DialpadCallButtonMode.SWIPEABLE_SIM_SIP ->
                                                        if (isDualSim) "SIM 1 | 2" else "SIM 1"
                                                    showCallButtonOption -> stringResource(R.string.dialpad_unified_call)
                                                    else -> "SIP"
                                                }
                                                Text(
                                                    text = pillText,
                                                    style = t.monoCaption.copy(fontSize = 8.sp, lineHeight = 10.sp),
                                                    color = c.onAccent,
                                                    maxLines = 1
                                                )
                                            }
                                            Icon(
                                                imageVector = PhosphorIcons.Backspace,
                                                contentDescription = null,
                                                tint = c.inkSecondary,
                                                modifier = Modifier.size(11.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = c.surfaceMuted,
                        border = BorderStroke(1.dp, c.outline),
                        modifier = Modifier.testTag("dialer_height_coverage_badge")
                    ) {
                        Text(
                            text = stringResource(R.string.settings_dialer_height_coverage_format, coveragePercent),
                            style = t.caption4,
                            color = c.inkSecondary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = AppSpacing.s50)
                        )
                    }
                }

                // Clamped live height slider (0.80f .. 1.60f)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.settings_dialer_height_section_label),
                        style = t.caption3,
                        color = c.inkSecondary
                    )
                    Slider(
                        value = clampedScale,
                        onValueChange = { onDialpadHeightScaleChange(it) },
                        valueRange = DialerHeightConfig.MIN_SCALE..DialerHeightConfig.MAX_SCALE,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_dialer_height_slider"),
                        colors = SliderDefaults.colors(
                            thumbColor = c.mint,
                            activeTrackColor = c.mint,
                            inactiveTrackColor = c.surfaceRaised
                        )
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.settings_dialer_height_compact),
                            style = t.caption5,
                            color = c.inkSecondary
                        )
                        Text(
                            text = stringResource(R.string.settings_dialer_height_standard),
                            style = t.caption5,
                            color = c.inkSecondary
                        )
                        Text(
                            text = stringResource(R.string.settings_dialer_height_tall),
                            style = t.caption5,
                            color = c.inkSecondary
                        )
                        Text(
                            text = stringResource(R.string.settings_dialer_height_extra_tall),
                            style = t.caption5,
                            color = c.inkSecondary
                        )
                    }
                }

                // Call Button Style selector (available for both Single-SIM and Dual-SIM users)
                if (showCallButtonOption) {
                    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.s75)) {
                        Text(
                            text = stringResource(
                                if (isDualSim) R.string.settings_dual_sim_button_section_label
                                else R.string.settings_call_button_section_label
                            ),
                            style = t.caption3,
                            color = c.inkSecondary
                        )
                        val styleOptions = if (isDualSim) {
                            listOf(
                                Triple(
                                    DualSimCallButtonStyle.SWIPE_UP_FOR_SIP,
                                    stringResource(R.string.settings_dual_sim_button_swipe_title),
                                    stringResource(R.string.settings_dual_sim_button_swipe_desc)
                                ),
                                Triple(
                                    DualSimCallButtonStyle.UNIFIED_BUTTON,
                                    stringResource(R.string.settings_dual_sim_button_unified_title),
                                    stringResource(R.string.settings_dual_sim_button_unified_desc)
                                )
                            )
                        } else {
                            listOf(
                                Triple(
                                    DualSimCallButtonStyle.AUTO,
                                    stringResource(R.string.settings_call_button_auto_title),
                                    stringResource(R.string.settings_call_button_auto_desc)
                                ),
                                Triple(
                                    DualSimCallButtonStyle.SWIPE_UP_FOR_SIP,
                                    stringResource(R.string.settings_dual_sim_button_swipe_title),
                                    stringResource(R.string.settings_single_sim_button_swipe_desc)
                                ),
                                Triple(
                                    DualSimCallButtonStyle.UNIFIED_BUTTON,
                                    stringResource(R.string.settings_dual_sim_button_unified_title),
                                    stringResource(R.string.settings_dual_sim_button_unified_desc)
                                )
                            )
                        }

                        if (isDualSim) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                            ) {
                                styleOptions.forEach { (style, title, desc) ->
                                    val selected = dualSimCallButtonStyle == style ||
                                        (style == DualSimCallButtonStyle.SWIPE_UP_FOR_SIP &&
                                            dualSimCallButtonStyle == DualSimCallButtonStyle.AUTO)
                                    Surface(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(AppRadius.xl))
                                            .pressScale()
                                            .clickable { onDualSimCallButtonStyleChange(style) }
                                            .testTag("dual_sim_button_style_${style.name.lowercase()}"),
                                        shape = RoundedCornerShape(AppRadius.xl),
                                        color = if (selected) c.mintSoft else c.surfaceMuted,
                                        border = BorderStroke(
                                            width = if (selected) 1.5.dp else 1.dp,
                                            color = if (selected) c.mint else c.outline
                                        )
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(AppSpacing.s100),
                                            verticalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Text(
                                                text = title,
                                                style = t.body5,
                                                color = if (selected) c.mintOnSoft else c.inkPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = desc,
                                                style = t.caption5,
                                                color = c.inkSecondary,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.s75)) {
                                styleOptions.forEach { (style, title, desc) ->
                                    val selected = dualSimCallButtonStyle == style
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 52.dp)
                                            .clip(RoundedCornerShape(AppRadius.xl))
                                            .pressScale()
                                            .clickable { onDualSimCallButtonStyleChange(style) }
                                            .testTag("dual_sim_button_style_${style.name.lowercase()}"),
                                        shape = RoundedCornerShape(AppRadius.xl),
                                        color = if (selected) c.mintSoft else c.surfaceMuted,
                                        border = BorderStroke(
                                            width = if (selected) 1.5.dp else 1.dp,
                                            color = if (selected) c.mint else c.outline
                                        )
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s75),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Text(
                                                    text = title,
                                                    style = t.body5,
                                                    color = if (selected) c.mintOnSoft else c.inkPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = desc,
                                                    style = t.caption5,
                                                    color = c.inkSecondary,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            if (selected) {
                                                Spacer(modifier = Modifier.width(AppSpacing.s75))
                                                Icon(
                                                    imageVector = PhosphorIcons.CheckCircle,
                                                    contentDescription = "Selected",
                                                    tint = c.mint,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.s100),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onResetDialpadHeightScale,
                        enabled = !isDefaultScale,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .pressScale()
                            .testTag("settings_dialer_height_reset_button")
                    ) {
                        Text(
                            text = stringResource(R.string.settings_dialer_height_reset),
                            style = t.buttonSm,
                            color = if (isDefaultScale) c.inkTertiary else c.mintOnSoft
                        )
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    Button(
                        onClick = { showDialerHeightSheet = false },
                        contentPadding = PaddingValues(horizontal = AppSpacing.s300, vertical = AppSpacing.s75),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .pressScale()
                            .testTag("settings_dialer_height_done_button"),
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = c.mint,
                            contentColor = c.onAccent
                        )
                    ) {
                        Text(text = stringResource(R.string.action_done), style = t.buttonSm)
                    }
                }

                Spacer(modifier = Modifier.height(AppSpacing.s50))
            }
        }
    }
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
    trailing: @Composable () -> Unit
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val metrics = LocalAppDisplayMetrics.current
    val cardRadius = AppRadius.xxl
    val nestedIconRadius = AppRadius.nested(cardRadius, metrics.cardPaddingHorizontal)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .clip(RoundedCornerShape(cardRadius))
            .then(
                if (enabled) {
                    Modifier
                        .pressScale()
                        .clickable(onClick = onClick)
                } else {
                    Modifier
                }
            )
            .semantics { if (!enabled) disabled() }
            .testTag(testTag),
        shape = RoundedCornerShape(cardRadius),
        color = if (enabled) c.surface else c.surfaceMuted.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, if (enabled) c.outline else c.outline.copy(alpha = 0.6f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 72.dp)
                .padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s100),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(nestedIconRadius.coerceAtLeast(AppRadius.md)))
                    .background(if (enabled) iconBg else c.surfaceMuted.copy(alpha = 0.7f)),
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
    showProviderNameOnNotification: Boolean = true,
    accounts: List<SipAccountConfig>,
    accountStates: List<SipAccountRuntimeState>,
    displayNameHistory: List<String>,
    serverSuggestionHistory: List<SipServerSuggestion>,
    onBack: () -> Unit,
    onSetSipFeatureEnabled: (Boolean) -> Unit = {},
    onSetShowProviderNameOnNotification: (Boolean) -> Unit = {},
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
    usagePreviewSummary: WeeklyCallUsageSummary = CallUsageStatsCalculator.computeLast7Days(emptyList(), CallUsageFilter.ALL),
    onOpenUsageStatistics: () -> Unit = {},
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
            .background(c.background)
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
                                        text = stringResource(R.string.calling_accounts_menu_usage_stats),
                                        style = t.body3,
                                        color = c.inkPrimary
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = PhosphorIcons.ChartBar,
                                        contentDescription = null,
                                        tint = c.mint,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    onOpenUsageStatistics()
                                },
                                modifier = Modifier.testTag("calling_accounts_menu_usage_stats")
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

                    // Notification display preference directly below Add account button
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("calling_accounts_notif_provider_card"),
                        shape = RoundedCornerShape(AppRadius.xl),
                        color = c.surface,
                        border = BorderStroke(1.dp, c.outline)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = AppSpacing.s200, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.s100)
                        ) {
                            Text(
                                text = stringResource(R.string.sip_notif_show_provider_title),
                                style = t.body3,
                                color = c.inkPrimary
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(AppSpacing.s100)
                            ) {
                                val yesSelected = showProviderNameOnNotification
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(AppRadius.lg))
                                        .pressScale()
                                        .clickable { onSetShowProviderNameOnNotification(true) }
                                        .testTag("notif_provider_name_yes"),
                                    shape = RoundedCornerShape(AppRadius.lg),
                                    color = if (yesSelected) c.mintSoft else c.surfaceMuted,
                                    border = BorderStroke(
                                        1.dp,
                                        if (yesSelected) c.mint else c.outline
                                    )
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = stringResource(R.string.sip_notif_show_provider_yes),
                                            style = if (yesSelected) t.buttonSm else t.body5,
                                            color = if (yesSelected) c.mintOnSoft else c.inkSecondary
                                        )
                                    }
                                }
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(AppRadius.lg))
                                        .pressScale()
                                        .clickable { onSetShowProviderNameOnNotification(false) }
                                        .testTag("notif_provider_name_no"),
                                    shape = RoundedCornerShape(AppRadius.lg),
                                    color = if (!yesSelected) c.mintSoft else c.surfaceMuted,
                                    border = BorderStroke(
                                        1.dp,
                                        if (!yesSelected) c.mint else c.outline
                                    )
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = stringResource(R.string.sip_notif_show_provider_no),
                                            style = if (!yesSelected) t.buttonSm else t.body5,
                                            color = if (!yesSelected) c.mintOnSoft else c.inkSecondary
                                        )
                                    }
                                }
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

                // Inline 7-day Usage Statistics preview card (opens full-screen interactive view)
                UsageStatisticsPreviewCard(
                    summary = usagePreviewSummary,
                    onOpenDetails = onOpenUsageStatistics
                )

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
