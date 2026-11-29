package com.example.ui.screens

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.R
import com.example.sip.AppCallingMode
import com.example.sip.MAX_SIP_ACCOUNTS
import com.example.sip.SIP_DEFAULT_DOMAIN
import com.example.sip.SipAccountBillingUiState
import com.example.sip.SipAccountConfig
import com.example.sip.SipAccountRuntimeState
import com.example.sip.SipConnectionState
import com.example.sip.SipServerSuggestion
import com.example.sip.SipTransportProtocol
import com.example.sip.buildDisplayNameSuggestions
import com.example.sip.buildServerSuggestions
import com.example.telecom.TelecomSimInfo
import com.example.data.DualSimCallButtonStyle
import com.example.ui.AccountPickerTarget
import com.example.ui.components.DialerHeightConfig
import com.example.ui.components.DialpadCallButtonMode
import com.example.ui.components.SipBalanceBadgePill
import com.example.ui.components.resolveDialpadCallButtonMode
import com.example.ui.theme.AppColorSource
import com.example.ui.theme.AppCustomColorShade
import com.example.ui.theme.AppMotion
import com.example.ui.theme.AppRadius
import com.example.ui.theme.AppSpacing
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.LocalAppDisplayMetrics
import com.example.ui.theme.LocalAppTextStyles
import com.example.ui.theme.PhosphorIcons
import com.example.ui.theme.pressScale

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
    onOpenFloatingOverlay: () -> Unit,
    onOpenBlocklist: () -> Unit,
    onOpenAdditionalSettings: () -> Unit,
    onToggleScreenPrivacyLock: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val metrics = LocalAppDisplayMetrics.current
    var showModeSwitcherSheet by remember { mutableStateOf(false) }
    var showDialerHeightSheet by remember { mutableStateOf(false) }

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

                // 3. Floating call overlay -> opens dedicated Floating Overlay section
                val overlayActive = hasOverlayPermission && isFloatingOverlayEnabled
                val overlayBadgeLabel = when {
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
                        !hasOverlayPermission -> "Permission check & interactive preview"
                        overlayActive -> "Active • Top floating call pill"
                        else -> "Off • Tap to enable or preview"
                    },
                    onClick = onOpenFloatingOverlay,
                    testTag = "settings_overlay_row",
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = CircleShape,
                                color = when {
                                    overlayActive -> c.mintSoft
                                    !hasOverlayPermission -> c.warningSoft
                                    else -> c.surfaceMuted
                                }
                            ) {
                                Text(
                                    text = overlayBadgeLabel,
                                    style = t.caption3,
                                    color = when {
                                        overlayActive -> c.mintOnSoft
                                        !hasOverlayPermission -> c.warning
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

                // 4. Blocklist (redirects to Android system blocked numbers manager)
                SettingsRowCard(
                    icon = PhosphorIcons.Prohibit,
                    iconBg = c.destructiveSoft,
                    iconTint = c.destructive,
                    title = stringResource(R.string.settings_blocklist),
                    subtitle = stringResource(R.string.settings_blocklist_desc),
                    onClick = onOpenBlocklist,
                    testTag = "settings_blocklist_row",
                    trailing = {
                        Icon(
                            imageVector = PhosphorIcons.CaretRight,
                            contentDescription = null,
                            tint = c.inkTertiary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                )

                // 5. Additional settings (redirects to Android Calling Accounts / System Call Settings)
                SettingsRowCard(
                    icon = PhosphorIcons.SlidersHorizontal,
                    iconBg = c.mintSoft,
                    iconTint = c.mintOnSoft,
                    title = stringResource(R.string.settings_additional_settings),
                    subtitle = stringResource(R.string.settings_additional_settings_desc),
                    onClick = onOpenAdditionalSettings,
                    testTag = "settings_additional_settings_row",
                    trailing = {
                        Icon(
                            imageVector = PhosphorIcons.CaretRight,
                            contentDescription = null,
                            tint = c.inkTertiary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                )

                Spacer(modifier = Modifier.height(AppSpacing.s75))

                // Security & Encryption overview + optional Screen Privacy Lock (OFF by default)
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

                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s50),
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.s50)
                        ) {
                            listOf(
                                "AES-256 Storage",
                                "HTTPS Checkups",
                                "SRTP / TLS Calls",
                                "Redacted Logs"
                            ).forEach { badge ->
                                Surface(
                                    shape = CircleShape,
                                    color = c.surfaceMuted,
                                    border = BorderStroke(1.dp, c.outline)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = PhosphorIcons.Lock,
                                            contentDescription = null,
                                            tint = c.mint,
                                            modifier = Modifier.size(11.dp)
                                        )
                                        Text(
                                            text = badge,
                                            style = t.monoCaption,
                                            color = c.inkSecondary
                                        )
                                    }
                                }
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

                // Developer credit footer
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = AppSpacing.s100, bottom = AppSpacing.s200)
                        .testTag("settings_developer_credit"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = stringResource(R.string.settings_developer_credit_label),
                        style = t.caption5,
                        color = c.inkTertiary
                    )
                    Text(
                        text = stringResource(R.string.settings_developer_credit_name),
                        style = t.caption2,
                        color = c.inkSecondary
                    )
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
                    subtitle = stringResource(R.string.calling_mode_default_desc),
                    icon = PhosphorIcons.Phone,
                    selected = callingMode == AppCallingMode.DEFAULT_DIALER_PLUS_SIP,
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

    // Dialer customize sheet (live keypad height slider + dual-SIM call button style preview)
    if (showDialerHeightSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val clampedScale = DialerHeightConfig.clamp(dialpadHeightScale)
        val currentLabel = DialerHeightConfig.labelForScale(clampedScale)
        val previewKeyHeight = (DialerHeightConfig.resolveKeyHeightDp(metrics.dialpadKeyMinHeight.value, clampedScale) * 0.44f).dp
        val previewRowGap = (DialerHeightConfig.resolveRowSpacingDp(metrics.dialpadRowSpacing.value, clampedScale) * 0.60f).dp
        val previewPillHeight = (DialerHeightConfig.resolvePillHeightDp(metrics.dialpadPillMinHeight.value, clampedScale) * 0.56f).dp
        val isDefaultScale = kotlin.math.abs(clampedScale - DialerHeightConfig.DEFAULT_SCALE) < 0.015f
        val showCallButtonOption = callingMode == AppCallingMode.DEFAULT_DIALER_PLUS_SIP && sipFeatureEnabled
        val isDualSim = activeSimCount >= 2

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

                // Live miniature dialpad preview matching the actual DialpadSheet layout & height in real time
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dialer_height_live_preview"),
                    shape = RoundedCornerShape(AppRadius.xxl),
                    color = c.background,
                    border = BorderStroke(1.dp, c.outline)
                ) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = AppSpacing.s100),
                        shape = RoundedCornerShape(
                            topStart = AppRadius.xxl,
                            topEnd = AppRadius.xxl,
                            bottomStart = AppRadius.xxl,
                            bottomEnd = AppRadius.xxl
                        ),
                        color = c.surface,
                        border = BorderStroke(1.dp, c.outline.copy(alpha = 0.7f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = AppSpacing.s200, vertical = AppSpacing.s100),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            // Drag handle matching DialpadSheet
                            Box(
                                modifier = Modifier
                                    .width(32.dp)
                                    .height(3.5.dp)
                                    .clip(CircleShape)
                                    .background(c.outline)
                            )
                            Spacer(modifier = Modifier.height(AppSpacing.s75))
                            // Number + carrier badge matching DialpadSheet header
                            Text(
                                text = "01712 345678",
                                style = t.monoBody.copy(fontSize = 18.sp),
                                color = c.inkPrimary,
                                textAlign = TextAlign.Center,
                                maxLines = 1
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Surface(
                                shape = RoundedCornerShape(AppRadius.sm),
                                color = c.surfaceMuted,
                                border = BorderStroke(1.dp, c.outline)
                            ) {
                                Text(
                                    text = "GP • BD",
                                    style = t.caption5.copy(fontSize = 9.sp),
                                    color = c.inkSecondary,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(AppSpacing.s75))

                            // 3x4 T9 Keypad Grid matching DialpadSheet (clean borderless keys + T9 sub-labels)
                            val previewRows = listOf(
                                listOf('1' to "", '2' to "ABC", '3' to "DEF"),
                                listOf('4' to "GHI", '5' to "JKL", '6' to "MNO"),
                                listOf('7' to "PQRS", '8' to "TUV", '9' to "WXYZ"),
                                listOf('*' to "", '0' to "+", '#' to "")
                            )
                            val previewKeyBoxHeight = (previewKeyHeight.value * 1.18f).dp
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(previewRowGap)
                            ) {
                                previewRows.forEach { row ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceEvenly
                                    ) {
                                        row.forEach { (digit, subLabel) ->
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = previewKeyBoxHeight)
                                                    .padding(horizontal = 2.dp, vertical = 1.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Column(
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.Center
                                                ) {
                                                    Text(
                                                        text = digit.toString(),
                                                        style = t.monoDialKey.copy(fontSize = 17.sp, lineHeight = 19.sp),
                                                        color = c.inkPrimary
                                                    )
                                                    if (digit == '1') {
                                                        Icon(
                                                            imageVector = PhosphorIcons.Voicemail,
                                                            contentDescription = null,
                                                            tint = c.inkTertiary,
                                                            modifier = Modifier.size(10.dp)
                                                        )
                                                    } else {
                                                        Text(
                                                            text = subLabel,
                                                            style = t.caption5.copy(fontSize = 8.sp, lineHeight = 10.sp),
                                                            color = c.inkTertiary
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(AppSpacing.s100))

                            // Bottom Action Row matching DialpadSheet: Hide Dialpad | Smart Call Pill | Backspace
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
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = AppSpacing.s25),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(AppSpacing.s100)
                            ) {
                                Box(
                                    modifier = Modifier.size(32.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = PhosphorIcons.Keypad,
                                        contentDescription = null,
                                        tint = c.inkPrimary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }

                                when {
                                    previewButtonMode == DialpadCallButtonMode.SIM_ONLY -> {
                                        Row(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(previewPillHeight)
                                                .clip(RoundedCornerShape(AppRadius.xl))
                                                .background(c.mint)
                                                .padding(horizontal = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                modifier = Modifier.weight(1f),
                                                horizontalArrangement = Arrangement.Center,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    imageVector = PhosphorIcons.PhoneFilled,
                                                    contentDescription = null,
                                                    tint = c.onAccent,
                                                    modifier = Modifier.size(12.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(text = "SIM 1", style = t.monoCaption, color = c.onAccent)
                                            }
                                            if (isDualSim) {
                                                Box(
                                                    modifier = Modifier
                                                        .width(1.dp)
                                                        .height(14.dp)
                                                        .background(c.onAccent.copy(alpha = 0.35f))
                                                )
                                                Row(
                                                    modifier = Modifier.weight(1f),
                                                    horizontalArrangement = Arrangement.Center,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Icon(
                                                        imageVector = PhosphorIcons.PhoneFilled,
                                                        contentDescription = null,
                                                        tint = c.onAccent,
                                                        modifier = Modifier.size(12.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(3.dp))
                                                    Text(text = "SIM 2", style = t.monoCaption, color = c.onAccent)
                                                }
                                            }
                                        }
                                    }

                                    showCallButtonOption && previewButtonMode == DialpadCallButtonMode.SPLIT_ONE_SIM_ONE_SIP -> {
                                        Row(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(previewPillHeight)
                                                .clip(RoundedCornerShape(AppRadius.xl))
                                                .background(c.mint)
                                                .padding(horizontal = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                modifier = Modifier.weight(1f),
                                                horizontalArrangement = Arrangement.Center,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    imageVector = PhosphorIcons.PhoneFilled,
                                                    contentDescription = null,
                                                    tint = c.onAccent,
                                                    modifier = Modifier.size(12.dp)
                                                )
                                                Spacer(modifier = Modifier.width(3.dp))
                                                Text(text = "SIM 1", style = t.monoCaption, color = c.onAccent)
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .width(1.dp)
                                                    .height(14.dp)
                                                    .background(c.onAccent.copy(alpha = 0.35f))
                                            )
                                            Row(
                                                modifier = Modifier.weight(1f),
                                                horizontalArrangement = Arrangement.Center,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    imageVector = PhosphorIcons.PhoneFilled,
                                                    contentDescription = null,
                                                    tint = c.onAccent,
                                                    modifier = Modifier.size(12.dp)
                                                )
                                                Spacer(modifier = Modifier.width(3.dp))
                                                Text(text = "SIP 1", style = t.monoCaption, color = c.onAccent)
                                            }
                                        }
                                    }

                                    showCallButtonOption && previewButtonMode == DialpadCallButtonMode.SWIPEABLE_SIM_SIP -> {
                                        Row(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(previewPillHeight)
                                                .clip(RoundedCornerShape(AppRadius.xl))
                                                .background(c.mint)
                                                .padding(horizontal = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                modifier = Modifier.weight(1f),
                                                horizontalArrangement = Arrangement.Center,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    imageVector = PhosphorIcons.PhoneFilled,
                                                    contentDescription = null,
                                                    tint = c.onAccent,
                                                    modifier = Modifier.size(12.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(text = "SIM 1", style = t.monoCaption, color = c.onAccent)
                                            }
                                            if (isDualSim) {
                                                Box(
                                                    modifier = Modifier
                                                        .width(1.dp)
                                                        .height(14.dp)
                                                        .background(c.onAccent.copy(alpha = 0.35f))
                                                )
                                                Row(
                                                    modifier = Modifier.weight(1f),
                                                    horizontalArrangement = Arrangement.Center,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Icon(
                                                        imageVector = PhosphorIcons.PhoneFilled,
                                                        contentDescription = null,
                                                        tint = c.onAccent,
                                                        modifier = Modifier.size(12.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(3.dp))
                                                    Text(text = "SIM 2", style = t.monoCaption, color = c.onAccent)
                                                }
                                            }
                                            Column(
                                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(width = 2.5.dp, height = 5.dp)
                                                        .clip(CircleShape)
                                                        .background(c.onAccent)
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .size(2.5.dp)
                                                        .clip(CircleShape)
                                                        .background(c.onAccent.copy(alpha = 0.45f))
                                                )
                                            }
                                        }
                                    }

                                    else -> {
                                        val totalLines = (effectiveSimCount + configuredAccountCount).coerceAtLeast(1)
                                        Row(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(previewPillHeight)
                                                .clip(RoundedCornerShape(AppRadius.xl))
                                                .background(c.mint),
                                            horizontalArrangement = Arrangement.Center,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = PhosphorIcons.PhoneFilled,
                                                contentDescription = null,
                                                tint = c.onAccent,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            if (showCallButtonOption) {
                                                Spacer(modifier = Modifier.width(5.dp))
                                                Text(
                                                    text = stringResource(R.string.dialpad_unified_call),
                                                    style = t.caption3,
                                                    color = c.onAccent
                                                )
                                                Spacer(modifier = Modifier.width(5.dp))
                                                Surface(
                                                    shape = CircleShape,
                                                    color = c.onAccent.copy(alpha = 0.22f)
                                                ) {
                                                    Text(
                                                        text = "$totalLines",
                                                        style = t.monoCaption,
                                                        color = c.onAccent,
                                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                Box(
                                    modifier = Modifier.size(32.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = PhosphorIcons.Backspace,
                                        contentDescription = null,
                                        tint = c.inkPrimary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Clamped live height slider (0.80f .. 1.25f)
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
private fun SettingsRowCard(
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String,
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
            .pressScale()
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(cardRadius),
        color = c.surface,
        border = BorderStroke(1.dp, c.outline)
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
                    .background(iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(AppSpacing.s100))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = t.body2,
                    color = c.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = t.caption5,
                    color = c.inkSecondary,
                    maxLines = 1,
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
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val metrics = LocalAppDisplayMetrics.current

    val context = LocalContext.current
    val reducedMotion = remember(context) { AppMotion.isReducedMotion(context) }

    var showAddAccountSheet by remember { mutableStateOf(false) }
    var showAddAccountFullScreen by remember { mutableStateOf(false) }
    var addAccountDraft by remember { mutableStateOf(defaultAddSipAccountDraft(accounts)) }
    var editingAccount by remember { mutableStateOf<SipAccountConfig?>(null) }
    var pendingDeleteAccount by remember { mutableStateOf<SipAccountConfig?>(null) }

    val stateById = remember(accountStates) { accountStates.associateBy { it.id } }
    val rowSwapThresholdPx = with(LocalDensity.current) { 78.dp.toPx() }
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

                Surface(
                    shape = CircleShape,
                    color = if (effectiveSipEnabled) c.mintSoft else c.surfaceMuted,
                    modifier = Modifier.padding(end = AppSpacing.s100)
                ) {
                    Text(
                        text = if (effectiveSipEnabled) "${accounts.size} / $MAX_SIP_ACCOUNTS" else "Off",
                        style = if (effectiveSipEnabled) t.monoCaption else t.caption3,
                        color = if (effectiveSipEnabled) c.mintOnSoft else c.inkSecondary,
                        modifier = Modifier.padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s50)
                    )
                }
            }

            val isSipToggleAvailable = callingMode == AppCallingMode.DEFAULT_DIALER_PLUS_SIP
            val effectiveSipEnabled = !isSipToggleAvailable || sipFeatureEnabled

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = metrics.horizontalGutter, vertical = AppSpacing.s75),
                verticalArrangement = Arrangement.spacedBy(metrics.sectionSpacing)
            ) {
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

                    // Reorderable SIP account cards
                    if (accounts.isNotEmpty()) {
                        Column(
                            modifier = Modifier.animateContentSize(animationSpec = AppMotion.stateSpec()),
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.s100)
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
                                        shape = RoundedCornerShape(AppRadius.xxl),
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
                                                    .padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s100),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                // Drag handle
                                                Box(
                                                    modifier = Modifier
                                                        .size(44.dp)
                                                        .clip(RoundedCornerShape(AppRadius.lg))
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
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                }

                                                // Slot priority badge (1, 2, 3)
                                                Box(
                                                    modifier = Modifier
                                                        .size(32.dp)
                                                        .clip(CircleShape)
                                                        .background(if (index == 0) c.mint else c.mintSoft),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = "${index + 1}",
                                                        style = t.monoBodySm,
                                                        color = if (index == 0) c.onAccent else c.mintOnSoft
                                                    )
                                                }

                                                Spacer(modifier = Modifier.width(AppSpacing.s100))

                                                Column(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .clip(RoundedCornerShape(AppRadius.md))
                                                        .clickable { optionsExpanded = !optionsExpanded }
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                                                    ) {
                                                        Text(
                                                            text = account.displayName,
                                                            style = t.body1,
                                                            color = c.inkPrimary,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                            modifier = Modifier.weight(1f, fill = false)
                                                        )
                                                        Surface(shape = CircleShape, color = badgeBg) {
                                                            Text(
                                                                text = badgeLabel,
                                                                style = t.caption3,
                                                                color = badgeText,
                                                                modifier = Modifier.padding(
                                                                    horizontal = AppSpacing.s75,
                                                                    vertical = AppSpacing.s25
                                                                )
                                                            )
                                                        }
                                                    }
                                                    Spacer(modifier = Modifier.height(AppSpacing.s25))
                                                    Text(
                                                        text = "${account.username} • ${account.formattedServerEndpoint()}",
                                                        style = t.monoCaption,
                                                        color = c.inkSecondary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }

                                                IconButton(
                                                    onClick = { editingAccount = account },
                                                    modifier = Modifier
                                                        .size(40.dp)
                                                        .pressScale()
                                                        .testTag("edit_account_${index + 1}")
                                                ) {
                                                    Icon(
                                                        imageVector = PhosphorIcons.PencilSimple,
                                                        contentDescription = "Edit ${account.displayName}",
                                                        tint = c.mintOnSoft,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }

                                                if (accounts.size > 1) {
                                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                        IconButton(
                                                            onClick = { onReorderAccounts(index, index - 1) },
                                                            enabled = index > 0,
                                                            modifier = Modifier
                                                                .size(32.dp)
                                                                .testTag("move_up_account_${index + 1}")
                                                        ) {
                                                            Icon(
                                                                imageVector = PhosphorIcons.CaretUp,
                                                                contentDescription = "Move up",
                                                                tint = if (index > 0) c.inkSecondary else c.outline,
                                                                modifier = Modifier.size(16.dp)
                                                            )
                                                        }
                                                        IconButton(
                                                            onClick = { onReorderAccounts(index, index + 1) },
                                                            enabled = index < accounts.lastIndex,
                                                            modifier = Modifier
                                                                .size(32.dp)
                                                                .testTag("move_down_account_${index + 1}")
                                                        ) {
                                                            Icon(
                                                                imageVector = PhosphorIcons.CaretDown,
                                                                contentDescription = "Move down",
                                                                tint = if (index < accounts.lastIndex) c.inkSecondary else c.outline,
                                                                modifier = Modifier.size(16.dp)
                                                            )
                                                        }
                                                    }
                                                }

                                                IconButton(
                                                    onClick = { pendingDeleteAccount = account },
                                                    modifier = Modifier
                                                        .size(40.dp)
                                                        .pressScale()
                                                        .testTag("remove_account_${index + 1}")
                                                ) {
                                                    Icon(
                                                        imageVector = PhosphorIcons.Trash,
                                                        contentDescription = "Remove ${account.displayName}",
                                                        tint = c.destructive,
                                                        modifier = Modifier.size(19.dp)
                                                    )
                                                }
                                            }

                                            HorizontalDivider(
                                                color = c.outline.copy(alpha = 0.55f),
                                                modifier = Modifier.padding(horizontal = AppSpacing.s100)
                                            )

                                            // Shrunk summary bar (tap to expand or shrink Receive calls & Background alive)
                                            val summaryDotColor = when {
                                                !account.receiveIncomingCalls -> c.inkTertiary
                                                account.keepAliveInBackground -> c.mint
                                                else -> c.mint.copy(alpha = 0.65f)
                                            }
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(min = 48.dp)
                                                    .clickable { optionsExpanded = !optionsExpanded }
                                                    .padding(horizontal = AppSpacing.s200, vertical = AppSpacing.s75)
                                                    .testTag("sip_acc_options_toggle_${index + 1}"),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(6.dp)
                                                        .clip(CircleShape)
                                                        .background(summaryDotColor)
                                                )
                                                Text(
                                                    text = formatSipCallOptionsSummary(
                                                        receiveIncomingCalls = account.receiveIncomingCalls,
                                                        keepAliveInBackground = account.keepAliveInBackground
                                                    ),
                                                    style = t.caption4,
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
                                                        .size(16.dp)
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
                                                            horizontal = AppSpacing.s200,
                                                            vertical = AppSpacing.s75
                                                        ),
                                                    verticalArrangement = Arrangement.spacedBy(AppSpacing.s50)
                                                ) {
                                                    // 1. Receive calls (Yes / No)
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .heightIn(min = 48.dp),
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
                                                                    .heightIn(min = 36.dp)
                                                                    .widthIn(min = 48.dp)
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
                                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                                                    )
                                                                }
                                                            }
                                                            Box(
                                                                modifier = Modifier
                                                                    .heightIn(min = 36.dp)
                                                                    .widthIn(min = 48.dp)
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
                                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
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
                                                            .heightIn(min = 48.dp),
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
                                                                .scale(0.84f)
                                                                .testTag("sip_acc_bg_alive_${index + 1}")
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
    }

    // Edit saved account dialog
    editingAccount?.let { account ->
        EditSipAccountDialog(
            account = account,
            onDismiss = { editingAccount = null },
            onSave = { name, username, authUsername, password, server, rawPort, transport, outboundProxy ->
                val error = onEditAccount(
                    account.id,
                    name,
                    username,
                    authUsername,
                    password,
                    server,
                    rawPort,
                    transport,
                    outboundProxy
                )
                if (error == null) {
                    editingAccount = null
                }
                error
            }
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
    testTag: String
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
        color = c.mintSoft,
        border = BorderStroke(1.dp, c.mint.copy(alpha = 0.35f))
    ) {
        Box(
            modifier = Modifier.padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s50),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = text,
                style = t.caption4,
                color = c.mintOnSoft,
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



@Composable
private fun EditSipAccountDialog(
    account: SipAccountConfig,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        username: String,
        authUsername: String,
        password: String,
        server: String,
        rawPort: String,
        transport: SipTransportProtocol,
        outboundProxy: String
    ) -> String?
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    var name by remember(account.id) { mutableStateOf(account.displayName) }
    var username by remember(account.id) { mutableStateOf(account.username) }
    var authUsername by remember(account.id) { mutableStateOf(account.authUsername) }
    var password by remember(account.id) { mutableStateOf(account.password) }
    var server by remember(account.id) { mutableStateOf(account.serverDomain) }
    var transport by remember(account.id) { mutableStateOf(account.transport) }
    var rawPort by remember(account.id) {
        mutableStateOf(
            if (account.effectivePort == account.transport.defaultPort) "" else account.effectivePort.toString()
        )
    }
    var outboundProxy by remember(account.id) { mutableStateOf(account.outboundProxy) }
    var passwordVisible by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = c.mint,
        unfocusedBorderColor = c.outline,
        focusedLabelColor = c.mintOnSoft,
        unfocusedLabelColor = c.inkSecondary,
        focusedContainerColor = c.surface,
        unfocusedContainerColor = c.surfaceMuted,
        cursorColor = c.mint
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        shape = RoundedCornerShape(AppRadius.xxl),
        title = {
            Text(
                text = "Edit SIP account",
                style = t.heading6,
                color = c.inkPrimary
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.s100)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(24) },
                    label = { Text(stringResource(R.string.sip_account_name_label), style = t.caption1) },
                    placeholder = { Text("Default: last 3 digits", style = t.body6, color = c.inkTertiary) },
                    textStyle = t.body3.copy(color = c.inkPrimary),
                    singleLine = true,
                    shape = RoundedCornerShape(AppRadius.lg),
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_account_name_input")
                )

                OutlinedTextField(
                    value = username,
                    onValueChange = { raw ->
                        username = raw.filter { !it.isWhitespace() }.take(32)
                        errorText = null
                    },
                    label = { Text(stringResource(R.string.sip_username_label), style = t.caption1) },
                    textStyle = t.monoBody.copy(color = c.inkPrimary),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Text,
                        imeAction = ImeAction.Next
                    ),
                    shape = RoundedCornerShape(AppRadius.lg),
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_account_username_input")
                )

                OutlinedTextField(
                    value = authUsername,
                    onValueChange = { raw ->
                        authUsername = raw.filter { !it.isWhitespace() }.take(48)
                        errorText = null
                    },
                    label = { Text(stringResource(R.string.sip_auth_username_label), style = t.caption1) },
                    placeholder = { Text(stringResource(R.string.sip_auth_username_hint), style = t.body6, color = c.inkTertiary) },
                    supportingText = {
                        Text(
                            text = stringResource(R.string.sip_auth_username_hint),
                            style = t.caption5,
                            color = c.inkTertiary
                        )
                    },
                    textStyle = t.monoBodySm.copy(color = c.inkPrimary),
                    singleLine = true,
                    shape = RoundedCornerShape(AppRadius.lg),
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_account_auth_username_input")
                )

                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        errorText = null
                    },
                    label = { Text(stringResource(R.string.sip_password_label), style = t.caption1) },
                    textStyle = t.body3.copy(color = c.inkPrimary),
                    singleLine = true,
                    visualTransformation = if (passwordVisible) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    trailingIcon = {
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(
                                imageVector = if (passwordVisible) PhosphorIcons.EyeSlash else PhosphorIcons.Eye,
                                contentDescription = "Toggle password",
                                tint = c.inkSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Next
                    ),
                    shape = RoundedCornerShape(AppRadius.lg),
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_account_password_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75),
                    verticalAlignment = Alignment.Top
                ) {
                    OutlinedTextField(
                        value = server,
                        onValueChange = {
                            server = it.trim()
                            errorText = null
                        },
                        label = { Text(stringResource(R.string.sip_server_label), style = t.caption1) },
                        placeholder = { Text(SIP_DEFAULT_DOMAIN, style = t.monoBodySm, color = c.inkTertiary) },
                        textStyle = t.monoBodySm.copy(color = c.inkPrimary),
                        singleLine = true,
                        shape = RoundedCornerShape(AppRadius.lg),
                        colors = fieldColors,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("edit_account_server_input")
                    )
                    OutlinedTextField(
                        value = rawPort,
                        onValueChange = { raw ->
                            rawPort = raw.filter { it.isDigit() }.take(5)
                            errorText = null
                        },
                        label = { Text(stringResource(R.string.sip_port_label), style = t.caption1) },
                        placeholder = { Text(transport.defaultPort.toString(), style = t.monoBodySm, color = c.inkTertiary) },
                        textStyle = t.monoBodySm.copy(color = c.inkPrimary),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Next
                        ),
                        shape = RoundedCornerShape(AppRadius.lg),
                        colors = fieldColors,
                        modifier = Modifier
                            .width(88.dp)
                            .testTag("edit_account_port_input")
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.s50)) {
                    Text(
                        text = stringResource(R.string.sip_transport_label),
                        style = t.caption4,
                        color = c.inkSecondary
                    )
                    SipTransportSelectorRow(
                        selected = transport,
                        onSelect = {
                            transport = it
                            errorText = null
                        },
                        radius = AppRadius.lg,
                        tagPrefix = "edit_account_transport"
                    )
                }

                OutlinedTextField(
                    value = outboundProxy,
                    onValueChange = {
                        outboundProxy = it.trim().take(96)
                        errorText = null
                    },
                    label = { Text(stringResource(R.string.sip_outbound_proxy_label), style = t.caption1) },
                    placeholder = { Text(stringResource(R.string.sip_outbound_proxy_placeholder), style = t.monoBodySm, color = c.inkTertiary) },
                    textStyle = t.monoBodySm.copy(color = c.inkPrimary),
                    singleLine = true,
                    shape = RoundedCornerShape(AppRadius.lg),
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_account_outbound_proxy_input")
                )

                if (!errorText.isNullOrBlank()) {
                    Text(
                        text = errorText.orEmpty(),
                        style = t.caption5,
                        color = c.destructive
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val err = onSave(
                        name,
                        username,
                        authUsername,
                        password,
                        server,
                        rawPort,
                        transport,
                        outboundProxy
                    )
                    if (err != null) {
                        errorText = err
                    }
                },
                contentPadding = PaddingValues(horizontal = AppSpacing.s100, vertical = AppSpacing.s75),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = c.mint,
                    contentColor = c.onAccent
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .pressScale()
                    .testTag("edit_account_save_button")
            ) {
                Text("Save changes", style = t.buttonSm)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                contentPadding = PaddingValues(horizontal = AppSpacing.s100, vertical = AppSpacing.s75),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .pressScale()
            ) {
                Text("Cancel", style = t.buttonSm, color = c.inkSecondary)
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountPickerBottomSheet(
    target: AccountPickerTarget,
    activeSims: List<TelecomSimInfo>,
    accounts: List<SipAccountConfig>,
    accountStates: List<SipAccountRuntimeState>,
    billingStates: Map<String, SipAccountBillingUiState> = emptyMap(),
    onSelectSim: (TelecomSimInfo) -> Unit,
    onSelectAccount: (Int) -> Unit,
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
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "CALL WITH \"${sim.displayName.uppercase()}\"",
                                    style = t.buttonSm,
                                    color = c.inkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "SIM ${sim.slotIndex} • Cellular",
                                    style = t.monoCaption,
                                    color = c.inkSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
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
                        val showBalancePill = billing != null && billing.isSupported &&
                            (billing.balance != null || billing.isLoading || billing.hasError)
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
                                    text = "CALL WITH \"${acc.displayName.uppercase()}\" ($last3)",
                                    style = t.buttonSm,
                                    color = c.inkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (showBalancePill && billing != null) {
                                    SipBalanceBadgePill(
                                        billing = billing,
                                        isAccountOnline = runtimeState == SipConnectionState.REGISTERED,
                                        compactForTightChip = true,
                                        onClick = null,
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
    onSelectAccount: (Int) -> Unit,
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
                            val showBalancePill = billing != null && billing.isSupported &&
                                (billing.balance != null || billing.isLoading || billing.hasError)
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
                                    if (showBalancePill && billing != null) {
                                        SipBalanceBadgePill(
                                            billing = billing,
                                            isAccountOnline = runtimeState == SipConnectionState.REGISTERED,
                                            compactForTightChip = true,
                                            onClick = null,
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
