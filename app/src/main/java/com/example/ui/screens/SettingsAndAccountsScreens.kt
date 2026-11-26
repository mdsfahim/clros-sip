package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.R
import com.example.sip.AppCallingMode
import com.example.sip.MAX_SIP_ACCOUNTS
import com.example.sip.SIP_DEFAULT_DOMAIN
import com.example.sip.SIP_DEFAULT_PORT
import com.example.sip.SipAccountConfig
import com.example.sip.SipAccountRuntimeState
import com.example.sip.SipConnectionState
import com.example.telecom.TelecomSimInfo
import com.example.ui.AccountPickerTarget
import com.example.ui.theme.AppRadius
import com.example.ui.theme.AppSpacing
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.LocalAppDisplayMetrics
import com.example.ui.theme.LocalAppTextStyles
import com.example.ui.theme.PhosphorIcons
import com.example.ui.theme.pressScale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    themeMode: AppThemeMode,
    callingMode: AppCallingMode,
    isDefaultDialer: Boolean,
    configuredAccountCount: Int,
    autoRecordEnabled: Boolean,
    recordingsCount: Int,
    hasOverlayPermission: Boolean,
    isFloatingOverlayEnabled: Boolean,
    onBack: () -> Unit,
    onSelectThemeMode: (AppThemeMode) -> Unit,
    onSelectCallingMode: (AppCallingMode) -> Unit,
    onRequestDefaultDialerRole: () -> Unit,
    onOpenCallingAccounts: () -> Unit,
    onOpenCallRecording: () -> Unit,
    onToggleFloatingOverlay: (Boolean) -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onOpenBlocklist: () -> Unit,
    onOpenAdditionalSettings: () -> Unit,
    onSpamShieldClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val metrics = LocalAppDisplayMetrics.current
    var showModeSwitcherSheet by remember { mutableStateOf(false) }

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
                verticalArrangement = Arrangement.spacedBy(metrics.sectionSpacing)
            ) {
                // Theme selector card (Light / Dark / System)
                SettingsThemeSelectorCard(
                    selectedMode = themeMode,
                    onSelectMode = onSelectThemeMode
                )

                // 0. Calling mode
                val isDefaultMode = callingMode == AppCallingMode.DEFAULT_DIALER_PLUS_SIP
                SettingsRowCard(
                    icon = if (isDefaultMode) PhosphorIcons.DeviceMobile else PhosphorIcons.Globe,
                    iconBg = c.mintSoft,
                    iconTint = c.mintOnSoft,
                    title = stringResource(R.string.settings_calling_mode),
                    subtitle = if (isDefaultMode) {
                        if (isDefaultDialer) "Default dialer + SIP • SIM and SIP calling active"
                        else "Default dialer + SIP • Tap to switch or set default"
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
                    iconBg = c.mintSoft,
                    iconTint = c.mintOnSoft,
                    title = stringResource(R.string.settings_calling_accounts),
                    subtitle = "$configuredAccountCount of $MAX_SIP_ACCOUNTS SIP UDP accounts configured",
                    onClick = onOpenCallingAccounts,
                    testTag = "settings_calling_accounts_row",
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(shape = CircleShape, color = c.mintSoft) {
                                Text(
                                    text = "$configuredAccountCount/$MAX_SIP_ACCOUNTS",
                                    style = t.monoCaption,
                                    color = c.mintOnSoft,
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

                // 3. Floating call overlay
                val overlayActive = hasOverlayPermission && isFloatingOverlayEnabled
                val overlayStatusSubtitle = when {
                    !hasOverlayPermission -> "System permission off • Using system call notifications"
                    overlayActive -> "Enabled • Top dark call popup active (swipe up to hide)"
                    else -> "Disabled • Using system call notifications"
                }
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_overlay_row"),
                    shape = RoundedCornerShape(cardRadius),
                    color = c.surface,
                    border = BorderStroke(1.dp, c.outline)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .toggleable(
                                    value = overlayActive,
                                    role = Role.Switch,
                                    onValueChange = { desired -> onToggleFloatingOverlay(desired) }
                                )
                                .padding(
                                    start = metrics.cardPaddingHorizontal,
                                    end = metrics.cardPaddingHorizontal,
                                    top = metrics.cardPaddingVertical,
                                    bottom = AppSpacing.s100
                                ),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(nestedIconRadius.coerceAtLeast(AppRadius.md)))
                                    .background(if (overlayActive) c.mintSoft else c.surfaceMuted),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = PhosphorIcons.Stack,
                                    contentDescription = null,
                                    tint = if (overlayActive) c.mintOnSoft else c.inkSecondary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(AppSpacing.s200))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.settings_overlay_title),
                                    style = t.body1,
                                    color = c.inkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(AppSpacing.s25))
                                Text(
                                    text = overlayStatusSubtitle,
                                    style = t.caption5,
                                    color = if (!hasOverlayPermission) c.inkTertiary else c.inkSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(AppSpacing.s75))
                            Switch(
                                checked = overlayActive,
                                onCheckedChange = null,
                                modifier = Modifier.testTag("settings_overlay_switch"),
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = c.onAccent,
                                    checkedTrackColor = c.mint,
                                    uncheckedThumbColor = c.surface,
                                    uncheckedTrackColor = c.surfaceRaised,
                                    uncheckedBorderColor = c.outline
                                )
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    start = metrics.cardPaddingHorizontal,
                                    end = metrics.cardPaddingHorizontal,
                                    bottom = AppSpacing.s100
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.settings_overlay_safety_note),
                                style = t.caption5,
                                color = c.inkTertiary,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = if (hasOverlayPermission) "System settings" else "Grant in Settings",
                                style = t.caption3,
                                color = c.mintOnSoft,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .pressScale()
                                    .clickable(onClick = onOpenOverlaySettings)
                                    .padding(horizontal = AppSpacing.s75, vertical = AppSpacing.s50)
                                    .testTag("settings_overlay_system_link")
                            )
                        }
                    }
                }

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

                // 6. Spam and caller ID shield
                SettingsRowCard(
                    icon = PhosphorIcons.ShieldCheck,
                    iconBg = c.warningSoft,
                    iconTint = c.warning,
                    title = stringResource(R.string.settings_spam_shield),
                    subtitle = stringResource(R.string.settings_spam_shield_desc),
                    onClick = onSpamShieldClick,
                    testTag = "settings_spam_shield_row",
                    trailing = {
                        Surface(
                            shape = CircleShape,
                            color = c.warningSoft
                        ) {
                            Text(
                                text = stringResource(R.string.badge_coming_soon),
                                style = t.caption3,
                                color = c.warning,
                                modifier = Modifier.padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s50)
                            )
                        }
                    }
                )

                Spacer(modifier = Modifier.height(AppSpacing.s75))

                // Protocol footer info card
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(AppRadius.xl),
                    color = c.surfaceMuted,
                    border = BorderStroke(1.dp, c.outline)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = AppSpacing.s200, vertical = AppSpacing.s200),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.s50)
                    ) {
                        Text(
                            text = "CLros Sip configuration",
                            style = t.body4,
                            color = c.inkPrimary
                        )
                        Text(
                            text = "Transport: SIP over UDP $SIP_DEFAULT_PORT • Custom SIP server supported",
                            style = t.monoCaption,
                            color = c.inkSecondary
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
                        Text("Set CLros Sip as default phone app", style = t.buttonMd)
                    }
                }

                Spacer(modifier = Modifier.height(AppSpacing.s75))
            }
        }
    }
}

@Composable
private fun SettingsThemeSelectorCard(
    selectedMode: AppThemeMode,
    onSelectMode: (AppThemeMode) -> Unit
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val metrics = LocalAppDisplayMetrics.current
    val cardRadius = AppRadius.xxl
    val nestedIconRadius = AppRadius.nested(cardRadius, metrics.cardPaddingHorizontal)

    val activeIcon = when (selectedMode) {
        AppThemeMode.LIGHT -> PhosphorIcons.Sun
        AppThemeMode.DARK -> PhosphorIcons.Moon
        AppThemeMode.SYSTEM -> PhosphorIcons.CircleHalf
    }

    val options = listOf(
        Triple(AppThemeMode.LIGHT, stringResource(R.string.settings_theme_light), PhosphorIcons.Sun),
        Triple(AppThemeMode.DARK, stringResource(R.string.settings_theme_dark), PhosphorIcons.Moon),
        Triple(AppThemeMode.SYSTEM, stringResource(R.string.settings_theme_system), PhosphorIcons.CircleHalf)
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_theme_card"),
        shape = RoundedCornerShape(cardRadius),
        color = c.surface,
        border = BorderStroke(1.dp, c.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = metrics.cardPaddingHorizontal, vertical = metrics.cardPaddingVertical),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.s200)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(nestedIconRadius.coerceAtLeast(AppRadius.md)))
                        .background(c.mintSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = activeIcon,
                        contentDescription = null,
                        tint = c.mintOnSoft,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(AppSpacing.s200))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_theme_title),
                        style = t.body1,
                        color = c.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(AppSpacing.s25))
                    Text(
                        text = stringResource(R.string.settings_theme_desc),
                        style = t.caption5,
                        color = c.inkSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(AppRadius.xl))
                    .background(c.surfaceMuted)
                    .padding(AppSpacing.s50),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.s50)
            ) {
                options.forEach { (mode, label, icon) ->
                    val isSelected = selectedMode == mode
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp)
                            .clip(RoundedCornerShape(AppRadius.lg))
                            .pressScale()
                            .clickable { onSelectMode(mode) }
                            .testTag("settings_theme_option_${mode.name.lowercase()}"),
                        shape = RoundedCornerShape(AppRadius.lg),
                        color = if (isSelected) c.mintSoft else Color.Transparent,
                        border = if (isSelected) BorderStroke(1.dp, c.mint.copy(alpha = 0.45f)) else null
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = AppSpacing.s75, vertical = AppSpacing.s75),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = if (isSelected) c.mintOnSoft else c.inkSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(AppSpacing.s50))
                            Text(
                                text = label,
                                style = if (isSelected) t.caption3 else t.caption4,
                                color = if (isSelected) c.mintOnSoft else c.inkSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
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
                .padding(horizontal = metrics.cardPaddingHorizontal, vertical = metrics.cardPaddingVertical),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(nestedIconRadius.coerceAtLeast(AppRadius.md)))
                    .background(iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(AppSpacing.s200))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = t.body1,
                    color = c.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(AppSpacing.s25))
                Text(
                    text = subtitle,
                    style = t.caption5,
                    color = c.inkSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(AppSpacing.s75))
            trailing()
        }
    }
}

@Composable
fun CallingAccountsScreen(
    callingMode: AppCallingMode,
    accounts: List<SipAccountConfig>,
    accountStates: List<SipAccountRuntimeState>,
    onBack: () -> Unit,
    onAddAccount: (serverDomain: String, customName: String, username: String, password: String) -> String?,
    onEditAccount: (accountId: String, serverDomain: String, customName: String, username: String, password: String) -> String?,
    onRemoveAccount: (String) -> Unit,
    onReorderAccounts: (fromIndex: Int, toIndex: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val metrics = LocalAppDisplayMetrics.current

    var newServer by remember { mutableStateOf(SIP_DEFAULT_DOMAIN) }
    var newName by remember { mutableStateOf("") }
    var newUsername by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var formError by remember { mutableStateOf<String?>(null) }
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

                Surface(
                    shape = CircleShape,
                    color = c.mintSoft,
                    modifier = Modifier.padding(end = AppSpacing.s100)
                ) {
                    Text(
                        text = "${accounts.size} / $MAX_SIP_ACCOUNTS",
                        style = t.monoCaption,
                        color = c.mintOnSoft,
                        modifier = Modifier.padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s50)
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = metrics.horizontalGutter, vertical = AppSpacing.s75),
                verticalArrangement = Arrangement.spacedBy(metrics.sectionSpacing)
            ) {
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
                    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.s100)) {
                        accounts.forEachIndexed { index, account ->
                            key(account.id) {
                                val runtime = stateById[account.id]
                                val isDragging = draggingAccountId == account.id
                                val statusState = runtime?.state ?: SipConnectionState.OFFLINE
                                val isPaused = runtime?.isPaused == true
                                val (badgeBg, badgeText, badgeLabel) = when {
                                    isPaused -> Triple(c.surfaceMuted, c.inkSecondary, "Paused")
                                    statusState == SipConnectionState.REGISTERED -> Triple(c.mintSoft, c.mintOnSoft, "UDP registered")
                                    statusState == SipConnectionState.CONNECTING -> Triple(c.warningSoft, c.warning, "Connecting…")
                                    statusState == SipConnectionState.ERROR -> Triple(c.destructiveSoft, c.destructive, "Failed")
                                    else -> Triple(c.surfaceMuted, c.inkSecondary, "Offline")
                                }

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

                                        Column(modifier = Modifier.weight(1f)) {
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
                                                text = "${account.username} • ${account.serverDomain}",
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
                                }
                            }
                        }
                    }
                }

                // Inline add SIP account card (when < 3 accounts)
                if (accounts.size < MAX_SIP_ACCOUNTS) {
                    val fieldColors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = c.mint,
                        unfocusedBorderColor = c.outline,
                        focusedLabelColor = c.mintOnSoft,
                        unfocusedLabelColor = c.inkSecondary,
                        focusedContainerColor = c.surface,
                        unfocusedContainerColor = c.surfaceMuted,
                        cursorColor = c.mint
                    )

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(AppRadius.xxl),
                        color = c.surface,
                        border = BorderStroke(1.dp, c.outline)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(AppSpacing.s200),
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.s100)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.add_sip_account_title),
                                    style = t.body1,
                                    color = c.inkPrimary
                                )
                                Surface(shape = CircleShape, color = c.mintSoft) {
                                    Text(
                                        text = "UDP $SIP_DEFAULT_PORT only",
                                        style = t.monoCaption,
                                        color = c.mintOnSoft,
                                        modifier = Modifier.padding(horizontal = AppSpacing.s75, vertical = AppSpacing.s50)
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = newServer,
                                onValueChange = {
                                    newServer = it.trim()
                                    formError = null
                                },
                                label = { Text("SIP server", style = t.caption1) },
                                placeholder = { Text(SIP_DEFAULT_DOMAIN, style = t.monoBodySm, color = c.inkTertiary) },
                                textStyle = t.monoBodySm.copy(color = c.inkPrimary),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Uri,
                                    imeAction = ImeAction.Next
                                ),
                                shape = RoundedCornerShape(AppRadius.nested(AppRadius.xxl, AppSpacing.s200).coerceAtLeast(AppRadius.md)),
                                colors = fieldColors,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("add_account_server_input")
                            )

                            OutlinedTextField(
                                value = newName,
                                onValueChange = { newName = it.take(24) },
                                label = { Text("Account name (optional)", style = t.caption1) },
                                placeholder = { Text("Default: last 3 digits", style = t.body6, color = c.inkTertiary) },
                                textStyle = t.body3.copy(color = c.inkPrimary),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Text,
                                    imeAction = ImeAction.Next
                                ),
                                shape = RoundedCornerShape(AppRadius.nested(AppRadius.xxl, AppSpacing.s200).coerceAtLeast(AppRadius.md)),
                                colors = fieldColors,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("add_account_name_input")
                            )

                            OutlinedTextField(
                                value = newUsername,
                                onValueChange = { raw ->
                                    newUsername = raw.filter { !it.isWhitespace() }.take(24)
                                    formError = null
                                },
                                label = { Text("Username", style = t.caption1) },
                                placeholder = { Text("096********", style = t.monoBodySm, color = c.inkTertiary) },
                                textStyle = t.monoBody.copy(color = c.inkPrimary),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Phone,
                                    imeAction = ImeAction.Next
                                ),
                                shape = RoundedCornerShape(AppRadius.nested(AppRadius.xxl, AppSpacing.s200).coerceAtLeast(AppRadius.md)),
                                colors = fieldColors,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("add_account_username_input")
                            )

                            OutlinedTextField(
                                value = newPassword,
                                onValueChange = {
                                    newPassword = it
                                    formError = null
                                },
                                label = { Text("Auth secret", style = t.caption1) },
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
                                            contentDescription = "Toggle auth secret",
                                            tint = c.inkSecondary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                },
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Password,
                                    imeAction = ImeAction.Done
                                ),
                                shape = RoundedCornerShape(AppRadius.nested(AppRadius.xxl, AppSpacing.s200).coerceAtLeast(AppRadius.md)),
                                colors = fieldColors,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("add_account_password_input")
                            )

                            if (!formError.isNullOrBlank()) {
                                Text(
                                    text = formError.orEmpty(),
                                    style = t.caption5,
                                    color = c.destructive
                                )
                            }

                            Button(
                                onClick = {
                                    val err = onAddAccount(newServer, newName, newUsername, newPassword)
                                    if (err == null) {
                                        newName = ""
                                        newUsername = ""
                                        newPassword = ""
                                        formError = null
                                    } else {
                                        formError = err
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = AppSpacing.s100, vertical = AppSpacing.s75),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = metrics.primaryButtonMinHeight)
                                    .pressScale()
                                    .testTag("add_account_submit_button"),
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
                                Text("Save and register UDP", style = t.buttonMd)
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
                            "Swipe up on the dialpad call button to access SIP calling: 1 account shows 1 call button • 2 accounts show 2 side by side buttons • 3 accounts open the SIP options picker."
                        } else {
                            "Dialpad behavior: 1 account shows 1 call button • 2 accounts show 2 side by side buttons • 3 accounts open the calling account picker. Drag handles up or down to set Slot 1 priority."
                        },
                        style = t.caption5,
                        color = c.inkSecondary,
                        modifier = Modifier.padding(AppSpacing.s200)
                    )
                }

                Spacer(modifier = Modifier.height(AppSpacing.s200))
            }
        }
    }

    // Edit saved account dialog
    editingAccount?.let { account ->
        EditSipAccountDialog(
            account = account,
            onDismiss = { editingAccount = null },
            onSave = { server, name, username, password ->
                val error = onEditAccount(account.id, server, name, username, password)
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
private fun EditSipAccountDialog(
    account: SipAccountConfig,
    onDismiss: () -> Unit,
    onSave: (server: String, name: String, username: String, password: String) -> String?
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    var server by remember(account.id) { mutableStateOf(account.serverDomain) }
    var name by remember(account.id) { mutableStateOf(account.displayName) }
    var username by remember(account.id) { mutableStateOf(account.username) }
    var password by remember(account.id) { mutableStateOf(account.password) }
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
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.s100)) {
                Text(
                    text = "Transport: UDP $SIP_DEFAULT_PORT only",
                    style = t.monoCaption,
                    color = c.inkSecondary
                )

                OutlinedTextField(
                    value = server,
                    onValueChange = {
                        server = it.trim()
                        errorText = null
                    },
                    label = { Text("SIP server", style = t.caption1) },
                    placeholder = { Text(SIP_DEFAULT_DOMAIN, style = t.monoBodySm, color = c.inkTertiary) },
                    textStyle = t.monoBodySm.copy(color = c.inkPrimary),
                    singleLine = true,
                    shape = RoundedCornerShape(AppRadius.lg),
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_account_server_input")
                )

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(24) },
                    label = { Text("Account name (optional)", style = t.caption1) },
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
                        username = raw.filter { !it.isWhitespace() }.take(24)
                        errorText = null
                    },
                    label = { Text("Username", style = t.caption1) },
                    textStyle = t.monoBody.copy(color = c.inkPrimary),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Phone,
                        imeAction = ImeAction.Next
                    ),
                    shape = RoundedCornerShape(AppRadius.lg),
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_account_username_input")
                )

                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        errorText = null
                    },
                    label = { Text("Auth secret", style = t.caption1) },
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
                                contentDescription = "Toggle auth secret",
                                tint = c.inkSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done
                    ),
                    shape = RoundedCornerShape(AppRadius.lg),
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_account_password_input")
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
                    val err = onSave(server, name, username, password)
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
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "CALL WITH \"${acc.displayName.uppercase()}\" ($last3)",
                                style = t.buttonSm,
                                color = c.inkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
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
                                    text = "${acc.username} • ${acc.serverDomain}",
                                    style = t.monoCaption,
                                    color = c.inkSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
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
                modifier = Modifier.fillMaxWidth(),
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
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = acc.displayName,
                                    style = t.body4,
                                    color = c.inkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(AppSpacing.s25))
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
                            Spacer(modifier = Modifier.width(AppSpacing.s75))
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
                text = "Allow CLros Sip to display a fixed dark call popup at the top when calls arrive or are minimized. Swipe up to hide it into the notification shade with no duplicate banner. If you keep it off, Android uses the standard call notification banner instead.",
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
