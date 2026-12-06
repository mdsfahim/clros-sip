package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.sip.FloatingOverlayStyle
import com.example.sip.FloatingOverlayThemeMode
import com.example.ui.components.FloatingOverlayStyledCard
import com.example.ui.theme.AppMotion
import com.example.ui.theme.AppRadius
import com.example.ui.theme.AppSpacing
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.LocalAppDisplayMetrics
import com.example.ui.theme.LocalAppTextStyles
import com.example.ui.theme.PhosphorIcons
import com.example.ui.theme.pressScale
import com.example.util.DeviceCapabilities

/**
 * Dedicated Overlay Style gallery screen opened from the "Change style" button in Floating Call
 * Overlay settings. Lets users pick from all 8 overlay styles and choose System / Light / Dark
 * overlay appearance (with Terminal CLI staying authentically Dark-only) while comparing both
 * Incoming and Received call states live.
 */
@Composable
fun FloatingOverlayStyleScreen(
    selectedStyle: FloatingOverlayStyle,
    selectedThemeMode: FloatingOverlayThemeMode,
    onBack: () -> Unit,
    onSelectStyle: (FloatingOverlayStyle) -> Unit,
    onSelectThemeMode: (FloatingOverlayThemeMode) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val metrics = LocalAppDisplayMetrics.current
    val context = LocalContext.current
    val reducedMotion = remember(context) { AppMotion.isReducedMotion(context) }
    val supportsSystemDarkTheme = DeviceCapabilities.supportsSystemDarkTheme()
    val effectiveThemeMode = if (!supportsSystemDarkTheme && selectedThemeMode == FloatingOverlayThemeMode.SYSTEM) {
        FloatingOverlayThemeMode.LIGHT
    } else {
        selectedThemeMode
    }

    var previewIncoming by remember { mutableStateOf(true) }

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
                        .testTag("floating_overlay_style_back_button")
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
                    text = stringResource(R.string.floating_overlay_style_section_title),
                    style = t.heading6,
                    color = c.inkPrimary
                )
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = metrics.horizontalGutter),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.s200)
            ) {
                // Controls card: Appearance (System / Light / Dark) + Preview State (Incoming / Received)
                item(key = "overlay_style_controls") {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("floating_overlay_style_controls_card"),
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
                            Text(
                                text = stringResource(R.string.floating_overlay_style_appearance_label),
                                style = t.caption3,
                                color = c.inkSecondary
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(CircleShape)
                                    .background(c.surfaceMuted)
                                    .padding(4.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                FloatingOverlayThemeMode.entries.forEach { mode ->
                                    val optionEnabled = mode != FloatingOverlayThemeMode.SYSTEM || supportsSystemDarkTheme
                                    val active = optionEnabled && mode == effectiveThemeMode
                                    val pillBg by animateColorAsState(
                                        targetValue = if (active) c.mint else Color.Transparent,
                                        animationSpec = AppMotion.stateSpec(),
                                        label = "overlay_mode_bg_${mode.name}"
                                    )
                                    val pillFg by animateColorAsState(
                                        targetValue = when {
                                            active -> c.onAccent
                                            !optionEnabled -> c.inkTertiary.copy(alpha = 0.55f)
                                            else -> c.inkSecondary
                                        },
                                        animationSpec = AppMotion.stateSpec(),
                                        label = "overlay_mode_fg_${mode.name}"
                                    )
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 40.dp)
                                            .clip(CircleShape)
                                            .background(pillBg)
                                            .then(
                                                if (optionEnabled) {
                                                    Modifier.clickable { onSelectThemeMode(mode) }
                                                } else {
                                                    Modifier
                                                }
                                            )
                                            .semantics { if (!optionEnabled) disabled() }
                                            .testTag("floating_overlay_theme_mode_${mode.name.lowercase()}"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = mode.displayName,
                                            style = t.caption3,
                                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                            color = pillFg
                                        )
                                    }
                                }
                            }
                            if (!supportsSystemDarkTheme) {
                                Text(
                                    text = stringResource(R.string.theme_brightness_system_unavailable),
                                    style = t.caption5,
                                    color = c.inkTertiary,
                                    modifier = Modifier.testTag("floating_overlay_system_theme_unavailable_note")
                                )
                            }

                            Spacer(modifier = Modifier.height(2.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.floating_overlay_style_preview_state_label),
                                    style = t.caption3,
                                    color = c.inkSecondary
                                )
                                Row(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(c.surfaceMuted)
                                        .padding(3.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    listOf(
                                        true to stringResource(R.string.floating_overlay_style_state_incoming),
                                        false to stringResource(R.string.floating_overlay_style_state_received)
                                    ).forEach { (incomingFlag, label) ->
                                        val active = previewIncoming == incomingFlag
                                        Box(
                                            modifier = Modifier
                                                .heightIn(min = 36.dp)
                                                .clip(CircleShape)
                                                .background(if (active) c.surface else Color.Transparent)
                                                .clickable { previewIncoming = incomingFlag }
                                                .padding(horizontal = 14.dp, vertical = 6.dp)
                                                .testTag(if (incomingFlag) "overlay_preview_toggle_incoming" else "overlay_preview_toggle_received"),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = label,
                                                style = t.caption3,
                                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                                color = if (active) c.inkPrimary else c.inkSecondary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // All 8 selectable style cards with live previews
                items(
                    items = FloatingOverlayStyle.entries,
                    key = { it.name }
                ) { style ->
                    val isSelected = style == selectedStyle
                    val effectiveDark = style.resolveEffectiveDarkMode(
                        themeMode = effectiveThemeMode,
                        systemIsDark = c.isDark
                    )
                    val borderColor by animateColorAsState(
                        targetValue = if (isSelected) c.mint else c.outline,
                        animationSpec = AppMotion.stateSpec(),
                        label = "style_card_border_${style.name}"
                    )
                    // Contrasting preview backdrop so light overlays pop cleanly on light screens & dark on dark
                    val stageBackdrop = when {
                        style == FloatingOverlayStyle.NEO_BRUTALIST && !effectiveDark -> Color(0xFFF6F4EC)
                        effectiveDark -> Color(0xFF0E1117)
                        else -> Color(0xFFE9EEF5)
                    }

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(AppRadius.xxl))
                            .clickable { onSelectStyle(style) }
                            .testTag("floating_overlay_style_option_${style.name.lowercase()}"),
                        shape = RoundedCornerShape(AppRadius.xxl),
                        color = c.surface,
                        border = BorderStroke(if (isSelected) 2.dp else 1.dp, borderColor)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(AppSpacing.s200),
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.s100)
                        ) {
                            // Live visual preview stage
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(AppRadius.xl))
                                    .background(stageBackdrop)
                                    .padding(horizontal = 12.dp, vertical = 16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                FloatingOverlayStyledCard(
                                    style = style,
                                    isDark = effectiveDark,
                                    isIncoming = previewIncoming,
                                    speakerOn = false,
                                    timerText = "00:42",
                                    callerName = "Ava Mitchell",
                                    callerNumber = "+880 1711-000123",
                                    slotLabel = "SIM1",
                                    reducedMotion = reducedMotion,
                                    interactive = false
                                )
                            }

                            // Style title, subtitle, and status badges
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = style.displayName,
                                            style = t.body1,
                                            fontWeight = FontWeight.Bold,
                                            color = c.inkPrimary
                                        )
                                        if (!style.supportsLightDarkMode) {
                                            Surface(
                                                shape = CircleShape,
                                                color = c.surfaceMuted
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.floating_overlay_style_dark_only_badge),
                                                    style = t.caption5,
                                                    color = c.inkSecondary,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = style.shortSubtitle,
                                        style = t.caption5,
                                        color = c.inkSecondary
                                    )
                                }

                                Spacer(modifier = Modifier.width(AppSpacing.s75))

                                if (isSelected) {
                                    Surface(
                                        shape = CircleShape,
                                        color = c.mintSoft
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = PhosphorIcons.CheckCircle,
                                                contentDescription = null,
                                                tint = c.mintOnSoft,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Text(
                                                text = stringResource(R.string.floating_overlay_style_selected_badge),
                                                style = t.caption3,
                                                color = c.mintOnSoft
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                item(key = "overlay_style_bottom_spacer") {
                    Spacer(modifier = Modifier.height(AppSpacing.s300))
                }
            }
        }
    }
}
