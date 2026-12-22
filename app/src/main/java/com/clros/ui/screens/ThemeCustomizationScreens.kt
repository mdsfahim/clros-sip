package com.clros.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clros.R
import com.clros.data.NavigationBarStyle
import com.clros.data.RecentCallsInfoStyle
import com.clros.ui.components.DialerHeightConfig
import com.clros.ui.theme.AppColorSource
import com.clros.ui.theme.AppCustomColorShade
import com.clros.ui.theme.AppRadius
import com.clros.ui.theme.AppSpacing
import com.clros.ui.theme.AppThemeMode
import com.clros.ui.theme.CallPulseMotionStyle
import com.clros.ui.theme.LocalAppColors
import com.clros.ui.theme.LocalAppDisplayMetrics
import com.clros.ui.theme.LocalAppTextStyles
import com.clros.ui.theme.PhosphorIcons
import com.clros.ui.theme.pressScale

/**
 * Shared hub top bar for Theme & customization and its sub-pages.
 */
@Composable
internal fun CustomizationTopBar(
    title: String,
    backTestTag: String,
    onBack: () -> Unit
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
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
                .testTag(backTestTag)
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
            text = title,
            style = t.heading6,
            color = c.inkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Hub screen opening separate pages for Themes, Dialer customize, Navigation, and Recent calls screen.
 */
@Composable
fun ThemeCustomizationHubScreen(
    themeMode: AppThemeMode,
    colorSource: AppColorSource,
    customColorShade: AppCustomColorShade,
    dialpadHeightScale: Float,
    navigationBarStyle: NavigationBarStyle,
    recentCallsInfoStyle: RecentCallsInfoStyle,
    callPulseMotionStyle: CallPulseMotionStyle = CallPulseMotionStyle.ADAPTIVE,
    onBack: () -> Unit,
    onOpenThemes: () -> Unit,
    onOpenDialerCustomize: () -> Unit,
    onOpenNavigationSettings: () -> Unit,
    onOpenRecentCallsInfoSettings: () -> Unit,
    onOpenCallPulseSettings: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val metrics = LocalAppDisplayMetrics.current

    val themeSummary = when (colorSource) {
        AppColorSource.DEFAULT -> stringResource(R.string.theme_color_default_title)
        AppColorSource.SYSTEM -> stringResource(R.string.theme_color_system_title)
        AppColorSource.CUSTOM -> customColorShade.label
    }
    val dialerHeightLabel = DialerHeightConfig.labelForScale(dialpadHeightScale)
    val navigationLabel = when (navigationBarStyle) {
        NavigationBarStyle.STANDARD -> stringResource(R.string.navigation_style_standard_title)
        NavigationBarStyle.BOTTOM -> stringResource(R.string.navigation_style_bottom_title)
    }
    val recentCallsInfoLabel = when (recentCallsInfoStyle) {
        RecentCallsInfoStyle.DEFAULT -> stringResource(R.string.recent_calls_info_default_title)
        RecentCallsInfoStyle.COMPACT -> stringResource(R.string.recent_calls_info_compact_title)
    }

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
            CustomizationTopBar(
                title = stringResource(R.string.settings_customization_title),
                backTestTag = "customization_hub_back_button",
                onBack = onBack
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = metrics.horizontalGutter, vertical = AppSpacing.s75),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.s75)
            ) {
                // 1. Themes
                SettingsRowCard(
                    icon = PhosphorIcons.Palette,
                    iconBg = c.mintSoft,
                    iconTint = c.mintOnSoft,
                    title = stringResource(R.string.settings_customization_themes_title),
                    subtitle = "$themeSummary • ${themeMode.label}",
                    onClick = onOpenThemes,
                    testTag = "customization_themes_row",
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

                // 2. Dialer customize
                SettingsRowCard(
                    icon = PhosphorIcons.Keypad,
                    iconBg = c.mintSoft,
                    iconTint = c.mintOnSoft,
                    title = stringResource(R.string.settings_customization_dialer_title),
                    subtitle = stringResource(R.string.settings_customization_dialer_desc),
                    onClick = onOpenDialerCustomize,
                    testTag = "customization_dialer_row",
                    trailing = {
                        CustomizationBadgeTrailing(label = dialerHeightLabel)
                    }
                )

                // 3. Navigation
                SettingsRowCard(
                    icon = PhosphorIcons.LayoutBottom,
                    iconBg = c.mintSoft,
                    iconTint = c.mintOnSoft,
                    title = stringResource(R.string.settings_customization_navigation_title),
                    subtitle = stringResource(R.string.settings_customization_navigation_desc),
                    onClick = onOpenNavigationSettings,
                    testTag = "customization_navigation_row",
                    trailing = {
                        CustomizationBadgeTrailing(label = navigationLabel)
                    }
                )

                // 4. Recent calls screen - Informations
                SettingsRowCard(
                    icon = PhosphorIcons.RowsCompact,
                    iconBg = c.mintSoft,
                    iconTint = c.mintOnSoft,
                    title = stringResource(R.string.settings_customization_recent_calls_title),
                    subtitle = stringResource(R.string.settings_customization_recent_calls_desc),
                    onClick = onOpenRecentCallsInfoSettings,
                    testTag = "customization_recent_calls_info_row",
                    trailing = {
                        CustomizationBadgeTrailing(label = recentCallsInfoLabel)
                    }
                )

                // 5. Call pulse animation
                SettingsRowCard(
                    icon = PhosphorIcons.Waveform,
                    iconBg = c.mintSoft,
                    iconTint = c.mintOnSoft,
                    title = stringResource(R.string.settings_customization_call_pulse_title),
                    subtitle = stringResource(R.string.settings_customization_call_pulse_desc),
                    onClick = onOpenCallPulseSettings,
                    testTag = "customization_call_pulse_row",
                    trailing = {
                        CustomizationBadgeTrailing(label = callPulseMotionStyle.label)
                    }
                )

                // 5. Call pulse animation
                SettingsRowCard(
                    icon = PhosphorIcons.Waveform,
                    iconBg = c.mintSoft,
                    iconTint = c.mintOnSoft,
                    title = stringResource(R.string.settings_customization_call_pulse_title),
                    subtitle = stringResource(R.string.settings_customization_call_pulse_desc),
                    onClick = onOpenCallPulseSettings,
                    testTag = "customization_call_pulse_row",
                    trailing = {
                        CustomizationBadgeTrailing(label = callPulseMotionStyle.label)
                    }
                )

                Spacer(modifier = Modifier.height(AppSpacing.s200))
            }
        }
    }
}

@Composable
private fun CustomizationBadgeTrailing(label: String) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(shape = CircleShape, color = c.mintSoft) {
            Text(
                text = label,
                style = t.caption3,
                color = c.mintOnSoft,
                maxLines = 1,
                softWrap = false,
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

/**
 * Navigation style sub-page: Standard (top tabs + FAB) vs Bottom (dialpad circle left + icon pill right).
 */
@Composable
fun NavigationSettingsScreen(
    navigationBarStyle: NavigationBarStyle,
    onBack: () -> Unit,
    onSelectNavigationBarStyle: (NavigationBarStyle) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val metrics = LocalAppDisplayMetrics.current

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
            CustomizationTopBar(
                title = stringResource(R.string.navigation_settings_title),
                backTestTag = "navigation_settings_back_button",
                onBack = onBack
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = metrics.horizontalGutter, vertical = AppSpacing.s75),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.s200)
            ) {
                // Live mini phone preview reflecting active navigation bar placement
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.s75)) {
                    Text(
                        text = stringResource(R.string.navigation_preview_label),
                        style = t.caption2,
                        color = c.inkSecondary,
                        modifier = Modifier.padding(horizontal = AppSpacing.s50)
                    )
                    NavigationLivePreviewCard(style = navigationBarStyle)
                }

                // Selector cards
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.s75)) {
                    Text(
                        text = stringResource(R.string.navigation_settings_section_label),
                        style = t.caption2,
                        color = c.inkSecondary,
                        modifier = Modifier.padding(horizontal = AppSpacing.s50)
                    )

                    CustomizationRadioOptionCard(
                        icon = PhosphorIcons.RowsCompact,
                        title = stringResource(R.string.navigation_style_standard_title),
                        subtitle = stringResource(R.string.navigation_style_standard_desc),
                        selected = navigationBarStyle == NavigationBarStyle.STANDARD,
                        onClick = { onSelectNavigationBarStyle(NavigationBarStyle.STANDARD) },
                        testTag = "navigation_style_standard"
                    )

                    CustomizationRadioOptionCard(
                        icon = PhosphorIcons.LayoutBottom,
                        title = stringResource(R.string.navigation_style_bottom_title),
                        subtitle = stringResource(R.string.navigation_style_bottom_desc),
                        selected = navigationBarStyle == NavigationBarStyle.BOTTOM,
                        onClick = { onSelectNavigationBarStyle(NavigationBarStyle.BOTTOM) },
                        testTag = "navigation_style_bottom"
                    )
                }

                Spacer(modifier = Modifier.height(AppSpacing.s200))
            }
        }
    }
}

@Composable
private fun NavigationLivePreviewCard(style: NavigationBarStyle) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("navigation_live_preview_card"),
        shape = RoundedCornerShape(AppRadius.xxl),
        color = c.surface,
        border = BorderStroke(1.dp, c.outline)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = AppSpacing.s200, horizontal = AppSpacing.s100),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .width(204.dp)
                    .height(216.dp),
                shape = RoundedCornerShape(24.dp),
                color = c.surfaceRaised,
                border = BorderStroke(2.dp, c.outline)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(5.dp)
                        .clip(RoundedCornerShape(19.dp))
                        .background(c.background)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Mini top bar
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = t.caption3.copy(fontSize = 9.sp, lineHeight = 11.sp),
                                color = c.inkPrimary
                            )
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(c.surfaceMuted)
                            )
                        }

                        if (style == NavigationBarStyle.STANDARD) {
                            // Top tabs visible in Standard mode
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                Text(
                                    text = stringResource(R.string.tab_phone),
                                    style = t.caption3.copy(fontSize = 8.sp, lineHeight = 10.sp),
                                    color = c.mintOnSoft
                                )
                                Text(
                                    text = stringResource(R.string.tab_contacts),
                                    style = t.caption5.copy(fontSize = 8.sp, lineHeight = 10.sp),
                                    color = c.inkTertiary
                                )
                            }
                        }

                        // Sample mock rows
                        repeat(if (style == NavigationBarStyle.STANDARD) 3 else 4) {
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
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .width(72.dp)
                                            .height(5.dp)
                                            .clip(CircleShape)
                                            .background(c.inkTertiary.copy(alpha = 0.45f))
                                    )
                                    Box(
                                        modifier = Modifier
                                            .width(44.dp)
                                            .height(4.dp)
                                            .clip(CircleShape)
                                            .background(c.outline)
                                    )
                                }
                            }
                        }
                    }

                    if (style == NavigationBarStyle.STANDARD) {
                        // Bottom-right dialpad circle FAB
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(10.dp)
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(c.mint),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = PhosphorIcons.Keypad,
                                contentDescription = null,
                                tint = c.onAccent,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    } else {
                        // Bottom mode: separate dialpad circle on left + icon-only pill on right
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(c.mint),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = PhosphorIcons.Keypad,
                                    contentDescription = null,
                                    tint = c.onAccent,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(30.dp),
                                shape = CircleShape,
                                color = c.surface,
                                border = BorderStroke(1.dp, c.outline)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceEvenly,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(c.mintSoft),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = PhosphorIcons.ClockCounterClockwise,
                                            contentDescription = null,
                                            tint = c.mintOnSoft,
                                            modifier = Modifier.size(12.dp)
                                        )
                                    }
                                    Icon(
                                        imageVector = PhosphorIcons.AddressBook,
                                        contentDescription = null,
                                        tint = c.inkSecondary,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Icon(
                                        imageVector = PhosphorIcons.Wallet,
                                        contentDescription = null,
                                        tint = c.inkSecondary,
                                        modifier = Modifier.size(12.dp)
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

/**
 * Recent calls screen - Informations sub-page: Default vs Compact.
 */
@Composable
fun RecentCallsInfoSettingsScreen(
    recentCallsInfoStyle: RecentCallsInfoStyle,
    onBack: () -> Unit,
    onSelectRecentCallsInfoStyle: (RecentCallsInfoStyle) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val metrics = LocalAppDisplayMetrics.current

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
            CustomizationTopBar(
                title = stringResource(R.string.recent_calls_info_title),
                backTestTag = "recent_calls_info_back_button",
                onBack = onBack
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = metrics.horizontalGutter, vertical = AppSpacing.s75),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.s200)
            ) {
                // Live reactive preview comparing saved contact, SIP saved contact, and unsaved number
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.s75)) {
                    Text(
                        text = stringResource(R.string.recent_calls_info_preview_label),
                        style = t.caption2,
                        color = c.inkSecondary,
                        modifier = Modifier.padding(horizontal = AppSpacing.s50)
                    )
                    RecentCallsInfoPreviewCard(style = recentCallsInfoStyle)
                }

                // Option cards
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.s75)) {
                    Text(
                        text = stringResource(R.string.recent_calls_info_section_label),
                        style = t.caption2,
                        color = c.inkSecondary,
                        modifier = Modifier.padding(horizontal = AppSpacing.s50)
                    )

                    CustomizationRadioOptionCard(
                        icon = PhosphorIcons.ClockCounterClockwise,
                        title = stringResource(R.string.recent_calls_info_default_title),
                        subtitle = stringResource(R.string.recent_calls_info_default_desc),
                        selected = recentCallsInfoStyle == RecentCallsInfoStyle.DEFAULT,
                        onClick = { onSelectRecentCallsInfoStyle(RecentCallsInfoStyle.DEFAULT) },
                        testTag = "recent_calls_info_default"
                    )

                    CustomizationRadioOptionCard(
                        icon = PhosphorIcons.RowsCompact,
                        title = stringResource(R.string.recent_calls_info_compact_title),
                        subtitle = stringResource(R.string.recent_calls_info_compact_desc),
                        selected = recentCallsInfoStyle == RecentCallsInfoStyle.COMPACT,
                        onClick = { onSelectRecentCallsInfoStyle(RecentCallsInfoStyle.COMPACT) },
                        testTag = "recent_calls_info_compact"
                    )
                }

                Spacer(modifier = Modifier.height(AppSpacing.s200))
            }
        }
    }
}

@Composable
private fun RecentCallsInfoPreviewCard(style: RecentCallsInfoStyle) {
    val c = LocalAppColors.current
    val isCompact = style == RecentCallsInfoStyle.COMPACT

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("recent_calls_info_preview_card"),
        shape = RoundedCornerShape(AppRadius.xxl),
        color = c.surface,
        border = BorderStroke(1.dp, c.outline)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            PreviewCallRow(
                initials = "RO",
                title = "Rahim Office",
                number = "01712 345678",
                isSavedContact = true,
                isSim = true,
                slot = 1,
                time = "10:24 AM",
                carrier = "GP",
                isCompact = isCompact
            )
            HorizontalDivider(
                color = c.outline.copy(alpha = 0.6f),
                modifier = Modifier.padding(horizontal = AppSpacing.s100)
            )
            PreviewCallRow(
                initials = "SS",
                title = "Support SIP",
                number = "09649 112233",
                isSavedContact = true,
                isSim = false,
                slot = 1,
                time = "Yesterday",
                carrier = "SIP",
                isCompact = isCompact
            )
            HorizontalDivider(
                color = c.outline.copy(alpha = 0.6f),
                modifier = Modifier.padding(horizontal = AppSpacing.s100)
            )
            PreviewCallRow(
                initials = "#",
                title = "01846 998877",
                number = "01846 998877",
                isSavedContact = false,
                isSim = true,
                slot = 2,
                time = "Mon",
                carrier = "ROBI",
                isCompact = isCompact
            )
        }
    }
}

@Composable
private fun PreviewCallRow(
    initials: String,
    title: String,
    number: String,
    isSavedContact: Boolean,
    isSim: Boolean,
    slot: Int,
    time: String,
    carrier: String,
    isCompact: Boolean
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.s100, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(if (isSim) c.surfaceMuted else c.mintSoft),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = initials,
                style = t.caption3,
                color = if (isSim) c.inkSecondary else c.mintOnSoft
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = if (isSavedContact) t.body3 else t.monoBodySm,
                color = c.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(3.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = if (isSim) PhosphorIcons.PhoneOutgoing else PhosphorIcons.PhoneIncoming,
                    contentDescription = null,
                    tint = if (isSim) c.inkTertiary else c.mint,
                    modifier = Modifier.size(13.dp)
                )
                CallLogAccountBadge(
                    isSimLog = isSim,
                    slot = slot,
                    isCompact = isCompact
                )
                if (isSavedContact && !isCompact) {
                    Text(
                        text = number,
                        style = t.monoCaption,
                        color = c.inkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = time,
                style = t.monoCaption,
                color = c.inkTertiary,
                maxLines = 1
            )
            Text(
                text = carrier,
                style = t.caption5,
                color = c.inkSecondary,
                maxLines = 1
            )
        }
    }
}

/**
 * Shared SIM / SIP badge for both the live preview and real Recent calls rows.
 * Default mode renders "SIM 1" / "SIP 1" text; Compact mode replaces the text
 * with a SIM icon or custom Wi-Fi-in-SIM icon plus a compact slot digit.
 */
@Composable
internal fun CallLogAccountBadge(
    isSimLog: Boolean,
    slot: Int,
    isCompact: Boolean,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val bgColor = if (isSimLog) c.surfaceMuted else c.mintSoft
    val fgColor = if (isSimLog) c.inkSecondary else c.mintOnSoft

    Surface(
        shape = CircleShape,
        color = bgColor,
        modifier = modifier
    ) {
        if (isCompact) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
            ) {
                Icon(
                    imageVector = if (isSimLog) PhosphorIcons.SimCard else PhosphorIcons.SimWifi,
                    contentDescription = if (isSimLog) "SIM $slot" else "SIP $slot",
                    tint = fgColor,
                    modifier = Modifier.size(12.dp)
                )
                Text(
                    text = slot.toString(),
                    style = t.monoCaption.copy(
                        fontSize = 10.sp,
                        lineHeight = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = fgColor,
                    maxLines = 1,
                    softWrap = false
                )
            }
        } else {
            Text(
                text = if (isSimLog) "SIM $slot" else "SIP $slot",
                style = t.monoCaption,
                color = fgColor,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
            )
        }
    }
}

@Composable
private fun CustomizationRadioOptionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val borderColor by animateColorAsState(
        targetValue = if (selected) c.mint else c.outline,
        animationSpec = tween(durationMillis = 180),
        label = "customization_radio_border"
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .clip(RoundedCornerShape(AppRadius.xxl))
            .pressScale()
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { this.selected = selected }
            .testTag(testTag),
        shape = RoundedCornerShape(AppRadius.xxl),
        color = c.surface,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = borderColor
        )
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
                    .size(40.dp)
                    .clip(RoundedCornerShape(AppRadius.md))
                    .background(if (selected) c.mintSoft else c.surfaceMuted),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (selected) c.mintOnSoft else c.inkSecondary,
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
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(AppSpacing.s100))
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(if (selected) c.mint else Color.Transparent)
                    .border(
                        width = 2.dp,
                        color = if (selected) c.mint else c.outline,
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (selected) {
                    Icon(
                        imageVector = PhosphorIcons.Check,
                        contentDescription = null,
                        tint = c.onAccent,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}
