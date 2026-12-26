package com.clros.ui.screens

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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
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
import com.clros.R
import com.clros.ui.theme.AppColorSource
import com.clros.ui.theme.AppCustomColorShade
import com.clros.ui.theme.AppRadius
import com.clros.ui.theme.AppSpacing
import com.clros.ui.theme.AppSurfaceTheme
import com.clros.ui.theme.AppThemeMode
import com.clros.ui.theme.LocalAppColors
import com.clros.ui.theme.LocalAppDisplayMetrics
import com.clros.ui.theme.LocalAppTextStyles
import com.clros.ui.theme.LocalSettingsSplitPane
import com.clros.ui.theme.LocalSurfaceEffectPolicy
import com.clros.ui.theme.LocalSurfaceThemeRadii
import com.clros.ui.theme.PhosphorIcons
import com.clros.ui.theme.SurfacePresetSwatchPreview
import com.clros.ui.theme.clayInteractiveSurface
import com.clros.ui.theme.pressScale
import com.clros.ui.theme.surfaceAmbientBackground
import com.clros.ui.theme.surfaceCardContainer
import com.clros.ui.theme.surfaceChromeBackground
import com.clros.util.DeviceCapabilities

@Composable
fun ThemeSettingsScreen(
    themeMode: AppThemeMode,
    colorSource: AppColorSource,
    customColorShade: AppCustomColorShade,
    surfaceTheme: AppSurfaceTheme = AppSurfaceTheme.DEFAULT,
    realThemeEffectsEnabled: Boolean = false,
    onBack: () -> Unit,
    onSelectThemeMode: (AppThemeMode) -> Unit,
    onSelectColorSource: (AppColorSource) -> Unit,
    onSelectCustomShade: (AppCustomColorShade) -> Unit,
    onSelectSurfaceTheme: (AppSurfaceTheme) -> Unit = {},
    onSetRealThemeEffectsEnabled: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val metrics = LocalAppDisplayMetrics.current
    val surfacePolicy = LocalSurfaceEffectPolicy.current
    val radii = LocalSurfaceThemeRadii.current
    val isDefaultSurface = surfacePolicy.theme == AppSurfaceTheme.DEFAULT
    val isSplitPane = LocalSettingsSplitPane.current
    val cardRadius = radii.card
    val supportsSystemDynamic = DeviceCapabilities.supportsSystemDynamicColor()
    val supportsSystemDarkTheme = DeviceCapabilities.supportsSystemDarkTheme()
    val effectiveThemeMode = if (!supportsSystemDarkTheme && themeMode == AppThemeMode.SYSTEM) {
        AppThemeMode.LIGHT
    } else {
        themeMode
    }
    var showRealEffectsWarningDialog by remember { mutableStateOf(false) }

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
                    customColorShade = customColorShade,
                    surfaceTheme = surfaceTheme
                )

                // Brightness section (System / Light / Dark)
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.s75)) {
                    Text(
                        text = stringResource(R.string.theme_section_appearance),
                        style = t.caption2,
                        color = c.inkSecondary,
                        modifier = Modifier.padding(horizontal = AppSpacing.s50)
                    )
                    val brightnessShape = RoundedCornerShape(cardRadius)
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .surfaceCardContainer(
                                shape = brightnessShape,
                                baseColor = c.surface,
                                colors = c,
                                policy = surfacePolicy,
                                cornerRadiusDp = cardRadius
                            )
                            .testTag("theme_brightness_card"),
                        shape = brightnessShape,
                        color = if (isDefaultSurface) c.surface else Color.Transparent,
                        border = if (isDefaultSurface) BorderStroke(1.dp, c.outline) else null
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
                    val customShape = RoundedCornerShape(cardRadius)
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .surfaceCardContainer(
                                shape = customShape,
                                baseColor = c.surface,
                                colors = c,
                                policy = surfacePolicy,
                                selected = colorSource == AppColorSource.CUSTOM,
                                cornerRadiusDp = cardRadius
                            )
                            .testTag("theme_color_source_custom_container"),
                        shape = customShape,
                        color = if (isDefaultSurface) c.surface else Color.Transparent,
                        border = if (isDefaultSurface) {
                            BorderStroke(
                                width = if (colorSource == AppColorSource.CUSTOM) 1.5.dp else 1.dp,
                                color = if (colorSource == AppColorSource.CUSTOM) c.mint else c.outline
                            )
                        } else {
                            null
                        }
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

                // Surface style section: Default, Frosted Glass, Liquid Glass, Clay + Real theme effects toggle
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.s75)) {
                    Text(
                        text = stringResource(R.string.theme_section_surface_style),
                        style = t.caption2,
                        color = c.inkSecondary,
                        modifier = Modifier.padding(horizontal = AppSpacing.s50)
                    )

                    val surfaceOptions = listOf(
                        Triple(
                            AppSurfaceTheme.DEFAULT,
                            stringResource(R.string.theme_surface_default_title),
                            stringResource(R.string.theme_surface_default_desc)
                        ),
                        Triple(
                            AppSurfaceTheme.FROSTED_GLASS,
                            stringResource(R.string.theme_surface_frosted_title),
                            stringResource(R.string.theme_surface_frosted_desc)
                        ),
                        Triple(
                            AppSurfaceTheme.LIQUID_GLASS,
                            stringResource(R.string.theme_surface_liquid_title),
                            stringResource(R.string.theme_surface_liquid_desc)
                        ),
                        Triple(
                            AppSurfaceTheme.CLAY,
                            stringResource(R.string.theme_surface_clay_title),
                            stringResource(R.string.theme_surface_clay_desc)
                        )
                    )

                    surfaceOptions.forEach { (preset, title, subtitle) ->
                        SurfaceStyleOptionCard(
                            preset = preset,
                            title = title,
                            subtitle = subtitle,
                            selected = surfaceTheme == preset,
                            onClick = { onSelectSurfaceTheme(preset) },
                            testTag = "theme_surface_${preset.name.lowercase()}"
                        )
                    }

                    // Opt-in Real theme effects toggle (Off by default, confirmation dialog before enabling)
                    val realEffectsShape = RoundedCornerShape(cardRadius)
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .surfaceCardContainer(
                                shape = realEffectsShape,
                                baseColor = c.surface,
                                colors = c,
                                policy = surfacePolicy,
                                selected = realThemeEffectsEnabled,
                                selectedAccent = c.warning,
                                cornerRadiusDp = cardRadius
                            )
                            .testTag("theme_real_effects_card"),
                        shape = realEffectsShape,
                        color = if (isDefaultSurface) c.surface else Color.Transparent,
                        border = if (isDefaultSurface) {
                            BorderStroke(
                                width = if (realThemeEffectsEnabled) 1.5.dp else 1.dp,
                                color = if (realThemeEffectsEnabled) c.warning else c.outline
                            )
                        } else {
                            null
                        }
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s100),
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .clickable(role = Role.Switch) {
                                        if (realThemeEffectsEnabled) {
                                            onSetRealThemeEffectsEnabled(false)
                                        } else {
                                            showRealEffectsWarningDialog = true
                                        }
                                    }
                                    .testTag("theme_real_effects_row"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.theme_real_effects_title),
                                        style = t.body2,
                                        color = c.inkPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = stringResource(R.string.theme_real_effects_desc),
                                        style = t.caption5,
                                        color = c.inkSecondary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.width(AppSpacing.s100))
                                Switch(
                                    checked = realThemeEffectsEnabled,
                                    onCheckedChange = { shouldEnable ->
                                        if (shouldEnable) {
                                            showRealEffectsWarningDialog = true
                                        } else {
                                            onSetRealThemeEffectsEnabled(false)
                                        }
                                    },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = c.onAccent,
                                        checkedTrackColor = c.warning,
                                        uncheckedThumbColor = c.inkSecondary,
                                        uncheckedTrackColor = c.surfaceMuted
                                    ),
                                    modifier = Modifier.testTag("theme_real_effects_switch")
                                )
                            }

                            AnimatedVisibility(visible = surfacePolicy.isFallbackActive) {
                                Surface(
                                    shape = RoundedCornerShape(AppRadius.md),
                                    color = c.surfaceMuted,
                                    border = BorderStroke(1.dp, c.outline),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("theme_surface_fallback_notice")
                                ) {
                                    Text(
                                        text = stringResource(R.string.theme_surface_fallback_note),
                                        style = t.caption5,
                                        color = c.inkSecondary,
                                        modifier = Modifier.padding(
                                            horizontal = AppSpacing.s100,
                                            vertical = AppSpacing.s75
                                        )
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(AppSpacing.s200))
            }
        }
    }

    if (showRealEffectsWarningDialog) {
        AlertDialog(
            onDismissRequest = { showRealEffectsWarningDialog = false },
            containerColor = c.surface,
            titleContentColor = c.inkPrimary,
            textContentColor = c.inkSecondary,
            title = {
                Text(
                    text = stringResource(R.string.theme_real_effects_dialog_title),
                    style = t.heading6
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.theme_real_effects_dialog_body),
                    style = t.body5
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showRealEffectsWarningDialog = false
                        onSetRealThemeEffectsEnabled(true)
                    },
                    modifier = Modifier.testTag("theme_real_effects_confirm_button")
                ) {
                    Text(
                        text = stringResource(R.string.theme_real_effects_enable_action),
                        style = t.buttonMd,
                        color = c.warning
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showRealEffectsWarningDialog = false },
                    modifier = Modifier.testTag("theme_real_effects_cancel_button")
                ) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        style = t.buttonMd,
                        color = c.inkSecondary
                    )
                }
            }
        )
    }
}

@Composable
private fun SurfaceStyleOptionCard(
    preset: AppSurfaceTheme,
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val surfacePolicy = LocalSurfaceEffectPolicy.current
    val radii = LocalSurfaceThemeRadii.current
    val isDefaultSurface = surfacePolicy.theme == AppSurfaceTheme.DEFAULT
    val cardShape = RoundedCornerShape(radii.card)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .surfaceCardContainer(
                shape = cardShape,
                baseColor = c.surface,
                colors = c,
                policy = surfacePolicy,
                selected = selected,
                cornerRadiusDp = radii.card
            )
            .clip(cardShape)
            .pressScale()
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { this.selected = selected }
            .testTag(testTag),
        shape = cardShape,
        color = if (isDefaultSurface) c.surface else Color.Transparent,
        border = if (isDefaultSurface) {
            BorderStroke(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) c.mint else c.outline
            )
        } else {
            null
        }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 70.dp)
                .padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s100),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SurfacePresetSwatchPreview(
                preset = preset,
                accentColor = c.mint,
                isDark = c.isDark
            )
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
            SelectionRadioDot(
                swatchColor = c.mint,
                selected = selected
            )
        }
    }
}

@Composable
private fun ThemeLivePreviewCard(
    themeMode: AppThemeMode,
    colorSource: AppColorSource,
    customColorShade: AppCustomColorShade,
    surfaceTheme: AppSurfaceTheme = AppSurfaceTheme.DEFAULT
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val surfacePolicy = LocalSurfaceEffectPolicy.current
    val radii = LocalSurfaceThemeRadii.current
    val previewShape = RoundedCornerShape(radii.card)
    val activeStyleSummary = when (colorSource) {
        AppColorSource.DEFAULT -> stringResource(R.string.theme_color_default_title)
        AppColorSource.SYSTEM -> stringResource(R.string.theme_color_system_title)
        AppColorSource.CUSTOM -> "${stringResource(R.string.theme_color_custom_title)} • ${customColorShade.label}"
    }
    val surfaceSuffix = if (surfaceTheme == AppSurfaceTheme.DEFAULT) "" else " • ${surfaceTheme.label}"

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .surfaceChromeBackground(
                shape = previewShape,
                baseColor = c.surface,
                colors = c,
                policy = surfacePolicy
            )
            .testTag("theme_live_preview_card"),
        shape = previewShape,
        color = if (surfaceTheme == AppSurfaceTheme.DEFAULT) c.surface else Color.Transparent,
        border = if (surfaceTheme == AppSurfaceTheme.DEFAULT) BorderStroke(1.dp, c.outline) else null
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
                        text = "$activeStyleSummary • ${themeMode.label}$surfaceSuffix",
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
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .then(
                        if (surfaceTheme == AppSurfaceTheme.DEFAULT) {
                            Modifier.clip(CircleShape).background(c.mint)
                        } else {
                            Modifier.clayInteractiveSurface(
                                shape = CircleShape,
                                baseColor = c.mint,
                                isDark = c.isDark,
                                policy = surfacePolicy
                            )
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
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
    val surfacePolicy = LocalSurfaceEffectPolicy.current
    val radii = LocalSurfaceThemeRadii.current
    val isDefaultSurface = surfacePolicy.theme == AppSurfaceTheme.DEFAULT
    val cardShape = RoundedCornerShape(radii.card)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .surfaceCardContainer(
                shape = cardShape,
                baseColor = if (enabled) c.surface else c.surfaceMuted.copy(alpha = 0.65f),
                colors = c,
                policy = surfacePolicy,
                selected = selected && enabled,
                cornerRadiusDp = radii.card
            )
            .clip(cardShape)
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
        shape = cardShape,
        color = if (!isDefaultSurface) Color.Transparent else if (enabled) c.surface else c.surfaceMuted.copy(alpha = 0.65f),
        border = if (isDefaultSurface) {
            BorderStroke(
                width = if (selected && enabled) 1.5.dp else 1.dp,
                color = if (selected && enabled) c.mint else c.outline.copy(alpha = if (enabled) 1f else 0.6f)
            )
        } else {
            null
        }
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
