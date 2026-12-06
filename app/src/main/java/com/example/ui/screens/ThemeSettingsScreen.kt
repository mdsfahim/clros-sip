package com.example.ui.screens

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.AppColorSource
import com.example.ui.theme.AppCustomColorShade
import com.example.ui.theme.AppRadius
import com.example.ui.theme.AppSpacing
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.LocalAppDisplayMetrics
import com.example.ui.theme.LocalAppTextStyles
import com.example.ui.theme.PhosphorIcons
import com.example.ui.theme.pressScale
import com.example.util.DeviceCapabilities

@Composable
fun ThemeSettingsScreen(
    themeMode: AppThemeMode,
    colorSource: AppColorSource,
    customColorShade: AppCustomColorShade,
    onBack: () -> Unit,
    onSelectThemeMode: (AppThemeMode) -> Unit,
    onSelectColorSource: (AppColorSource) -> Unit,
    onSelectCustomShade: (AppCustomColorShade) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val metrics = LocalAppDisplayMetrics.current
    val cardRadius = AppRadius.xxl
    val supportsSystemDynamic = DeviceCapabilities.supportsSystemDynamicColor()
    val supportsSystemDarkTheme = DeviceCapabilities.supportsSystemDarkTheme()
    val effectiveThemeMode = if (!supportsSystemDarkTheme && themeMode == AppThemeMode.SYSTEM) {
        AppThemeMode.LIGHT
    } else {
        themeMode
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
                        .testTag("theme_settings_back_button")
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
                    text = stringResource(R.string.settings_theme_title),
                    style = t.heading6,
                    color = c.inkPrimary
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = metrics.horizontalGutter, vertical = AppSpacing.s75),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.s200)
            ) {
                // Live mini preview card reflecting active brightness + color source immediately
                ThemeLivePreviewCard(
                    themeMode = effectiveThemeMode,
                    colorSource = colorSource,
                    customColorShade = customColorShade
                )

                // Brightness section (System / Light / Dark)
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.s75)) {
                    Text(
                        text = stringResource(R.string.theme_section_appearance),
                        style = t.caption2,
                        color = c.inkSecondary,
                        modifier = Modifier.padding(horizontal = AppSpacing.s50)
                    )
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("theme_brightness_card"),
                        shape = RoundedCornerShape(cardRadius),
                        color = c.surface,
                        border = BorderStroke(1.dp, c.outline)
                    ) {
                        val brightnessOptions = listOf(
                            Triple(AppThemeMode.SYSTEM, stringResource(R.string.settings_theme_system), PhosphorIcons.CircleHalf),
                            Triple(AppThemeMode.LIGHT, stringResource(R.string.settings_theme_light), PhosphorIcons.Sun),
                            Triple(AppThemeMode.DARK, stringResource(R.string.settings_theme_dark), PhosphorIcons.Moon)
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(AppSpacing.s75),
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                            ) {
                                brightnessOptions.forEach { (mode, label, icon) ->
                                    val optionEnabled = mode != AppThemeMode.SYSTEM || supportsSystemDarkTheme
                                    val isSelected = optionEnabled && effectiveThemeMode == mode
                                    Surface(
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .clip(RoundedCornerShape(AppRadius.lg))
                                            .then(
                                                if (optionEnabled) {
                                                    Modifier
                                                        .pressScale()
                                                        .clickable(role = Role.RadioButton) { onSelectThemeMode(mode) }
                                                } else {
                                                    Modifier
                                                }
                                            )
                                            .semantics {
                                                selected = isSelected
                                                if (!optionEnabled) disabled()
                                            }
                                            .testTag("settings_theme_option_${mode.name.lowercase()}"),
                                        shape = RoundedCornerShape(AppRadius.lg),
                                        color = when {
                                            isSelected -> c.mintSoft
                                            !optionEnabled -> c.surfaceMuted.copy(alpha = 0.55f)
                                            else -> c.surfaceMuted
                                        },
                                        border = if (isSelected) BorderStroke(1.5.dp, c.mint) else null
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(
                                                horizontal = AppSpacing.s75,
                                                vertical = AppSpacing.s100
                                            ),
                                            horizontalArrangement = Arrangement.Center,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = icon,
                                                contentDescription = null,
                                                tint = when {
                                                    isSelected -> c.mintOnSoft
                                                    !optionEnabled -> c.inkTertiary.copy(alpha = 0.55f)
                                                    else -> c.inkSecondary
                                                },
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(AppSpacing.s50))
                                            Text(
                                                text = label,
                                                style = if (isSelected) t.caption2 else t.caption4,
                                                color = when {
                                                    isSelected -> c.mintOnSoft
                                                    !optionEnabled -> c.inkTertiary.copy(alpha = 0.65f)
                                                    else -> c.inkSecondary
                                                },
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                }
                            }
                            if (!supportsSystemDarkTheme) {
                                Text(
                                    text = stringResource(R.string.theme_brightness_system_unavailable),
                                    style = t.caption5,
                                    color = c.inkTertiary,
                                    modifier = Modifier
                                        .padding(horizontal = AppSpacing.s50, vertical = 2.dp)
                                        .testTag("theme_brightness_system_unavailable_note")
                                )
                            }
                        }
                    }
                }

                // Color style section: Default, System, Custom (8 shades)
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.s75)) {
                    Text(
                        text = stringResource(R.string.theme_section_color_style),
                        style = t.caption2,
                        color = c.inkSecondary,
                        modifier = Modifier.padding(horizontal = AppSpacing.s50)
                    )

                    // 1. Default — app's signature emerald colors
                    ColorSourceOptionCard(
                        icon = PhosphorIcons.PhoneFilled,
                        title = stringResource(R.string.theme_color_default_title),
                        subtitle = stringResource(R.string.theme_color_default_desc),
                        swatchColor = Color(0xFF25D38A),
                        selected = colorSource == AppColorSource.DEFAULT,
                        enabled = true,
                        onClick = { onSelectColorSource(AppColorSource.DEFAULT) },
                        testTag = "theme_color_source_default"
                    )

                    // 2. System — adapt Android's Material You colors
                    ColorSourceOptionCard(
                        icon = PhosphorIcons.DeviceMobile,
                        title = stringResource(R.string.theme_color_system_title),
                        subtitle = if (supportsSystemDynamic) {
                            stringResource(R.string.theme_color_system_desc)
                        } else {
                            stringResource(R.string.theme_color_system_unavailable)
                        },
                        swatchColor = if (colorSource == AppColorSource.SYSTEM) c.mint else c.inkSecondary,
                        selected = colorSource == AppColorSource.SYSTEM,
                        enabled = supportsSystemDynamic,
                        onClick = { onSelectColorSource(AppColorSource.SYSTEM) },
                        testTag = "theme_color_source_system"
                    )

                    // 3. Custom — 8 curated color shades
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("theme_color_source_custom_container"),
                        shape = RoundedCornerShape(cardRadius),
                        color = c.surface,
                        border = BorderStroke(
                            width = if (colorSource == AppColorSource.CUSTOM) 1.5.dp else 1.dp,
                            color = if (colorSource == AppColorSource.CUSTOM) c.mint else c.outline
                        )
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            val customSwatchColor = if (c.isDark) {
                                customColorShade.darkPrimary
                            } else {
                                customColorShade.lightPrimary
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 72.dp)
                                    .clip(RoundedCornerShape(cardRadius))
                                    .pressScale()
                                    .clickable(role = Role.RadioButton) {
                                        onSelectColorSource(AppColorSource.CUSTOM)
                                    }
                                    .semantics { selected = colorSource == AppColorSource.CUSTOM }
                                    .padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s100)
                                    .testTag("theme_color_source_custom"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(AppRadius.md))
                                        .background(if (colorSource == AppColorSource.CUSTOM) c.mintSoft else c.surfaceMuted),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = PhosphorIcons.Palette,
                                        contentDescription = null,
                                        tint = if (colorSource == AppColorSource.CUSTOM) c.mintOnSoft else c.inkSecondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(AppSpacing.s100))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.theme_color_custom_title),
                                        style = t.body2,
                                        color = c.inkPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = if (colorSource == AppColorSource.CUSTOM) {
                                            stringResource(R.string.theme_color_custom_selected_desc, customColorShade.label)
                                        } else {
                                            stringResource(R.string.theme_color_custom_desc)
                                        },
                                        style = t.caption5,
                                        color = c.inkSecondary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.width(AppSpacing.s100))
                                SelectionRadioDot(
                                    swatchColor = customSwatchColor,
                                    selected = colorSource == AppColorSource.CUSTOM
                                )
                            }

                            AnimatedVisibility(
                                visible = colorSource == AppColorSource.CUSTOM,
                                enter = expandVertically() + fadeIn(),
                                exit = shrinkVertically() + fadeOut()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(
                                            start = AppSpacing.s100,
                                            end = AppSpacing.s100,
                                            bottom = AppSpacing.s200,
                                            top = AppSpacing.s50
                                        ),
                                    verticalArrangement = Arrangement.spacedBy(AppSpacing.s100)
                                ) {
                                    val shades = AppCustomColorShade.entries
                                    shades.chunked(4).forEach { rowShades ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                                        ) {
                                            rowShades.forEach { shade ->
                                                CustomColorSwatchItem(
                                                    shade = shade,
                                                    isDark = c.isDark,
                                                    selected = customColorShade == shade,
                                                    onClick = { onSelectCustomShade(shade) },
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(AppSpacing.s200))
            }
        }
    }
}

@Composable
private fun ThemeLivePreviewCard(
    themeMode: AppThemeMode,
    colorSource: AppColorSource,
    customColorShade: AppCustomColorShade
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val activeStyleSummary = when (colorSource) {
        AppColorSource.DEFAULT -> stringResource(R.string.theme_color_default_title)
        AppColorSource.SYSTEM -> stringResource(R.string.theme_color_system_title)
        AppColorSource.CUSTOM -> "${stringResource(R.string.theme_color_custom_title)} • ${customColorShade.label}"
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("theme_live_preview_card"),
        shape = RoundedCornerShape(AppRadius.xxl),
        color = c.surface,
        border = BorderStroke(1.dp, c.outline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.s200, vertical = AppSpacing.s100),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.s50)
            ) {
                Surface(
                    shape = CircleShape,
                    color = c.mintSoft
                ) {
                    Text(
                        text = "$activeStyleSummary • ${themeMode.label}",
                        style = t.caption3,
                        color = c.mintOnSoft,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s50)
                    )
                }
                Text(
                    text = stringResource(R.string.theme_preview_caption),
                    style = t.caption5,
                    color = c.inkSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(AppSpacing.s100))
            Surface(
                shape = CircleShape,
                color = c.mint,
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = PhosphorIcons.PhoneFilled,
                        contentDescription = null,
                        tint = c.onAccent,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ColorSourceOptionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    swatchColor: Color,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val cardRadius = AppRadius.xxl

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .clip(RoundedCornerShape(cardRadius))
            .then(
                if (enabled) {
                    Modifier
                        .pressScale()
                        .clickable(role = Role.RadioButton, onClick = onClick)
                } else {
                    Modifier
                }
            )
            .semantics {
                this.selected = selected
                if (!enabled) disabled()
            }
            .testTag(testTag),
        shape = RoundedCornerShape(cardRadius),
        color = if (enabled) c.surface else c.surfaceMuted.copy(alpha = 0.65f),
        border = BorderStroke(
            width = if (selected && enabled) 1.5.dp else 1.dp,
            color = if (selected && enabled) c.mint else c.outline.copy(alpha = if (enabled) 1f else 0.6f)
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
                    .size(38.dp)
                    .clip(RoundedCornerShape(AppRadius.md))
                    .background(
                        when {
                            selected && enabled -> c.mintSoft
                            !enabled -> c.surfaceMuted.copy(alpha = 0.7f)
                            else -> c.surfaceMuted
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = when {
                        selected && enabled -> c.mintOnSoft
                        !enabled -> c.inkTertiary.copy(alpha = 0.6f)
                        else -> c.inkSecondary
                    },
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
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(AppSpacing.s100))
            SelectionRadioDot(
                swatchColor = swatchColor,
                selected = selected && enabled,
                enabled = enabled
            )
        }
    }
}

@Composable
private fun SelectionRadioDot(
    swatchColor: Color,
    selected: Boolean,
    enabled: Boolean = true
) {
    val c = LocalAppColors.current
    Box(
        modifier = Modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(if (selected && enabled) swatchColor else Color.Transparent)
            .border(
                width = 2.dp,
                color = when {
                    selected && enabled -> swatchColor
                    !enabled -> c.outline.copy(alpha = 0.5f)
                    else -> c.outline
                },
                shape = CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        if (selected && enabled) {
            Icon(
                imageVector = PhosphorIcons.Check,
                contentDescription = null,
                tint = c.onAccent,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

@Composable
private fun CustomColorSwatchItem(
    shade: AppCustomColorShade,
    isDark: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val primary = if (isDark) shade.darkPrimary else shade.lightPrimary
    val soft = if (isDark) shade.darkSoft else shade.lightSoft
    val onAccent = if (isDark) shade.darkOnAccent else shade.lightOnAccent

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(AppRadius.lg))
            .background(if (selected) c.surfaceMuted else Color.Transparent)
            .pressScale()
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics {
                this.selected = selected
                contentDescription = "${shade.label} theme color"
            }
            .padding(vertical = AppSpacing.s75, horizontal = AppSpacing.s25)
            .testTag("theme_custom_shade_${shade.name.lowercase()}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(AppSpacing.s50)
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(soft)
                .border(
                    width = if (selected) 2.5.dp else 1.dp,
                    color = if (selected) primary else c.outline,
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(primary),
                contentAlignment = Alignment.Center
            ) {
                if (selected) {
                    Icon(
                        imageVector = PhosphorIcons.Check,
                        contentDescription = null,
                        tint = onAccent,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
        Text(
            text = shade.label,
            style = if (selected) t.caption3 else t.caption5,
            color = if (selected) c.inkPrimary else c.inkSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
