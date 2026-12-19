package com.clros.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clros.R
import com.clros.data.DualSimCallButtonStyle
import com.clros.sip.AppCallingMode
import com.clros.ui.components.DialerHeightConfig
import com.clros.ui.components.DialpadCallButtonMode
import com.clros.ui.components.resolveDialpadCallButtonMode
import com.clros.ui.theme.AppRadius
import com.clros.ui.theme.AppSpacing
import com.clros.ui.theme.LocalAppColors
import com.clros.ui.theme.LocalAppDisplayMetrics
import com.clros.ui.theme.LocalAppTextStyles
import com.clros.ui.theme.PhosphorIcons
import com.clros.ui.theme.pressScale

/**
 * Full-screen Dialer customize page extracted from the former App Settings bottom sheet.
 * Accessible from Theme and customization -> Dialer customize.
 */
@Composable
fun DialerCustomizeScreen(
    callingMode: AppCallingMode,
    sipFeatureEnabled: Boolean,
    activeSimCount: Int,
    configuredAccountCount: Int,
    dialpadHeightScale: Float,
    dualSimCallButtonStyle: DualSimCallButtonStyle,
    onDialpadHeightScaleChange: (Float) -> Unit,
    onResetDialpadHeightScale: () -> Unit,
    onDualSimCallButtonStyleChange: (DualSimCallButtonStyle) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val metrics = LocalAppDisplayMetrics.current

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
                .testTag("settings_dialer_customize_screen")
        ) {
            CustomizationTopBar(
                title = stringResource(R.string.settings_dialer_height_title),
                backTestTag = "dialer_customize_back_button",
                onBack = onBack
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = metrics.horizontalGutter, vertical = AppSpacing.s75),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.s200)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.settings_dialer_height_subtitle),
                        style = t.caption5,
                        color = c.inkSecondary,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(AppSpacing.s75))
                    Surface(shape = CircleShape, color = c.mintSoft) {
                        Text(
                            text = currentLabel,
                            style = t.monoCaption,
                            color = c.mintOnSoft,
                            modifier = Modifier.padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s50)
                        )
                    }
                }

                // Proportional mini phone display preview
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
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f)
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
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

                                    val mockRows = listOf(
                                        "Rahim Office" to "01712 • GP",
                                        "Support SIP" to "09649 • SIP",
                                        "Home" to "01846 • ROBI"
                                    )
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

                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(dialpadPreviewHeightDp),
                                    shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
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
                        Text(stringResource(R.string.settings_dialer_height_compact), style = t.caption5, color = c.inkSecondary)
                        Text(stringResource(R.string.settings_dialer_height_standard), style = t.caption5, color = c.inkSecondary)
                        Text(stringResource(R.string.settings_dialer_height_tall), style = t.caption5, color = c.inkSecondary)
                        Text(stringResource(R.string.settings_dialer_height_extra_tall), style = t.caption5, color = c.inkSecondary)
                    }
                }

                // Call Button Style selector
                if (showCallButtonOption) {
                    DialerCallButtonStyleSection(
                        isDualSim = isDualSim,
                        dualSimCallButtonStyle = dualSimCallButtonStyle,
                        onDualSimCallButtonStyleChange = onDualSimCallButtonStyleChange
                    )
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
                        onClick = onBack,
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

                Spacer(modifier = Modifier.height(AppSpacing.s200))
            }
        }
    }
}

@Composable
private fun DialerCallButtonStyleSection(
    isDualSim: Boolean,
    dualSimCallButtonStyle: DualSimCallButtonStyle,
    onDualSimCallButtonStyleChange: (DualSimCallButtonStyle) -> Unit
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current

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
