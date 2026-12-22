package com.clros.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.clros.R
import com.clros.sip.CallPhase
import com.clros.ui.theme.AppMotion
import com.clros.ui.theme.AppRadius
import com.clros.ui.theme.AppSpacing
import com.clros.ui.theme.CallPulseMotionStyle
import com.clros.ui.theme.LocalAppColors
import com.clros.ui.theme.LocalAppDisplayMetrics
import com.clros.ui.theme.LocalAppTextStyles
import com.clros.ui.theme.PhosphorIcons
import com.clros.ui.theme.ResolvedCallPulseEffect
import com.clros.ui.theme.pressScale

/**
 * Reusable subtle status-dot + optional halo ring driven by [CallPulseMotionStyle] and [CallPhase].
 * Respects system reduced-motion settings automatically.
 */
@Composable
fun CallPulseIndicator(
    phase: CallPhase,
    pulseStyle: CallPulseMotionStyle,
    color: Color,
    dotSize: Dp = 8.dp,
    reducedMotion: Boolean = false,
    modifier: Modifier = Modifier
) {
    val effect = pulseStyle.resolveEffect(phase, reducedMotion)
    val haloSize = dotSize * 2.4f

    if (effect == ResolvedCallPulseEffect.NONE) {
        Box(
            modifier = modifier.size(haloSize),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(dotSize)
                    .clip(CircleShape)
                    .background(color)
            )
        }
        return
    }

    val transition = rememberInfiniteTransition(label = "call_pulse_${effect.name}")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = effect.cycleDurationMs,
                easing = if (effect == ResolvedCallPulseEffect.RIPPLE) LinearEasing else AppMotion.GentleDecelerate
            ),
            repeatMode = if (effect == ResolvedCallPulseEffect.RIPPLE) RepeatMode.Restart else RepeatMode.Reverse
        ),
        label = "call_pulse_progress"
    )

    Box(
        modifier = modifier.size(haloSize),
        contentAlignment = Alignment.Center
    ) {
        when (effect) {
            ResolvedCallPulseEffect.RIPPLE -> {
                val ringScale = 0.65f + (progress * 1.15f)
                val ringAlpha = (1f - progress) * 0.55f
                Box(
                    modifier = Modifier
                        .size(dotSize * 1.35f)
                        .graphicsLayer {
                            scaleX = ringScale
                            scaleY = ringScale
                            alpha = ringAlpha
                        }
                        .clip(CircleShape)
                        .background(color)
                )
                Box(
                    modifier = Modifier
                        .size(dotSize)
                        .clip(CircleShape)
                        .background(color)
                )
            }
            ResolvedCallPulseEffect.BEACON -> {
                val dotScale = 0.85f + (progress * 0.30f)
                val dotAlpha = 0.45f + (progress * 0.55f)
                Box(
                    modifier = Modifier
                        .size(dotSize * 1.6f)
                        .graphicsLayer {
                            scaleX = 0.85f + (progress * 0.25f)
                            scaleY = 0.85f + (progress * 0.25f)
                            alpha = 0.16f + (progress * 0.14f)
                        }
                        .clip(CircleShape)
                        .background(color)
                )
                Box(
                    modifier = Modifier
                        .size(dotSize)
                        .graphicsLayer {
                            scaleX = dotScale
                            scaleY = dotScale
                            alpha = dotAlpha
                        }
                        .clip(CircleShape)
                        .background(color)
                )
            }
            ResolvedCallPulseEffect.BREATH -> {
                val haloScale = 0.9f + (progress * 0.42f)
                Box(
                    modifier = Modifier
                        .size(dotSize * 1.55f)
                        .graphicsLayer {
                            scaleX = haloScale
                            scaleY = haloScale
                            alpha = 0.12f + (progress * 0.18f)
                        }
                        .clip(CircleShape)
                        .background(color)
                )
                Box(
                    modifier = Modifier
                        .size(dotSize)
                        .alpha(0.7f + (progress * 0.3f))
                        .clip(CircleShape)
                        .background(color)
                )
            }
            ResolvedCallPulseEffect.HOLD_FADE -> {
                Box(
                    modifier = Modifier
                        .size(dotSize)
                        .alpha(0.32f + (progress * 0.68f))
                        .clip(CircleShape)
                        .background(color)
                )
            }
            ResolvedCallPulseEffect.NONE -> Unit
        }
    }
}

/**
 * Customization sub-screen inside Theme & Customize allowing users to pick the active
 * [CallPulseMotionStyle] with a live scene preview across Incoming, Calling, Connected, and Hold.
 */
@Composable
fun CallPulseSettingsScreen(
    selectedStyle: CallPulseMotionStyle,
    onBack: () -> Unit,
    onSelectStyle: (CallPulseMotionStyle) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val metrics = LocalAppDisplayMetrics.current
    val context = LocalContext.current
    val reducedMotion = remember(context) { AppMotion.isReducedMotion(context) }

    var previewPhase by remember { mutableStateOf(CallPhase.OUTGOING_CALLING) }
    val previewScenes = remember {
        listOf(
            CallPhase.INCOMING_RINGING to "Incoming",
            CallPhase.OUTGOING_CALLING to "Calling",
            CallPhase.CONNECTED to "Active",
            CallPhase.ON_HOLD to "Hold"
        )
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
                title = stringResource(R.string.call_pulse_settings_title),
                backTestTag = "call_pulse_settings_back_button",
                onBack = onBack
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = metrics.horizontalGutter, vertical = AppSpacing.s75),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.s200)
            ) {
                // Live interactive scene preview
                Surface(
                    shape = RoundedCornerShape(AppRadius.xxl),
                    color = c.surface,
                    border = BorderStroke(1.dp, c.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(AppSpacing.s200),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.s100)
                    ) {
                        val barColor = when (previewPhase) {
                            CallPhase.ON_HOLD -> Color(0xFFB45309)
                            CallPhase.INCOMING_RINGING -> Color(0xFF047857)
                            else -> Color(0xFF0E8A5F)
                        }
                        val statusLabel = when (previewPhase) {
                            CallPhase.INCOMING_RINGING -> "Incoming call"
                            CallPhase.OUTGOING_CALLING -> "Calling…"
                            CallPhase.CONNECTED -> "00:42 • Connected"
                            CallPhase.ON_HOLD -> "01:15 • On hold"
                            CallPhase.IDLE -> ""
                        }
                        val activeEffect = selectedStyle.resolveEffect(previewPhase, reducedMotion)
                        val effectLabel = when (activeEffect) {
                            ResolvedCallPulseEffect.RIPPLE -> "Ripple ring"
                            ResolvedCallPulseEffect.BEACON -> "Beacon dot"
                            ResolvedCallPulseEffect.BREATH -> "Soft breath"
                            ResolvedCallPulseEffect.HOLD_FADE -> "Slow amber fade"
                            ResolvedCallPulseEffect.NONE -> if (reducedMotion) "Reduced motion" else "Static"
                        }

                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = barColor,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CallPulseIndicator(
                                    phase = previewPhase,
                                    pulseStyle = selectedStyle,
                                    color = if (previewPhase == CallPhase.ON_HOLD) Color(0xFFFDE68A) else Color(0xFFA7F3D0),
                                    dotSize = 9.dp,
                                    reducedMotion = reducedMotion
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Alex Rahman",
                                        style = t.body4,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = statusLabel,
                                        style = t.monoCaption,
                                        color = Color.White.copy(alpha = 0.9f),
                                        maxLines = 1
                                    )
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = Color.White.copy(alpha = 0.18f)
                                ) {
                                    Text(
                                        text = effectLabel,
                                        style = t.caption5,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s50)
                        ) {
                            previewScenes.forEach { (scenePhase, sceneLabel) ->
                                val isSelected = previewPhase == scenePhase
                                Surface(
                                    shape = CircleShape,
                                    color = if (isSelected) c.mintSoft else c.surfaceMuted,
                                    border = if (isSelected) BorderStroke(1.dp, c.mint) else null,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .clip(CircleShape)
                                        .pressScale()
                                        .clickable(role = Role.Tab) { previewPhase = scenePhase }
                                        .semantics { selected = isSelected }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = sceneLabel,
                                            style = if (isSelected) t.caption3 else t.caption5,
                                            color = if (isSelected) c.mintOnSoft else c.inkSecondary,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Style selector options
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.s75)) {
                    Text(
                        text = stringResource(R.string.call_pulse_section_label),
                        style = t.caption2,
                        color = c.inkSecondary,
                        modifier = Modifier.padding(horizontal = AppSpacing.s50)
                    )
                    CallPulseMotionStyle.entries.forEach { style ->
                        val isSelected = selectedStyle == style
                        Surface(
                            shape = RoundedCornerShape(AppRadius.xl),
                            color = if (isSelected) c.mintSoft else c.surface,
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) c.mint else c.outline
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 60.dp)
                                .clip(RoundedCornerShape(AppRadius.xl))
                                .pressScale()
                                .clickable(role = Role.RadioButton) { onSelectStyle(style) }
                                .semantics { selected = isSelected }
                                .testTag("call_pulse_option_${style.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = AppSpacing.s200, vertical = AppSpacing.s100),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(AppSpacing.s100)
                            ) {
                                CallPulseIndicator(
                                    phase = previewPhase,
                                    pulseStyle = style,
                                    color = if (isSelected) c.mint else c.inkTertiary,
                                    dotSize = 7.dp,
                                    reducedMotion = reducedMotion
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = style.label,
                                        style = t.body4,
                                        color = if (isSelected) c.mintOnSoft else c.inkPrimary
                                    )
                                    Text(
                                        text = style.shortSummary,
                                        style = t.caption5,
                                        color = if (isSelected) c.mintOnSoft.copy(alpha = 0.85f) else c.inkSecondary
                                    )
                                }
                                if (isSelected) {
                                    Icon(
                                        imageVector = PhosphorIcons.Check,
                                        contentDescription = null,
                                        tint = c.mintOnSoft,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                if (reducedMotion) {
                    Text(
                        text = stringResource(R.string.call_pulse_reduced_motion_note),
                        style = t.caption5,
                        color = c.inkTertiary,
                        modifier = Modifier.padding(horizontal = AppSpacing.s50)
                    )
                }

                Spacer(modifier = Modifier.height(AppSpacing.s200))
            }
        }
    }
}
