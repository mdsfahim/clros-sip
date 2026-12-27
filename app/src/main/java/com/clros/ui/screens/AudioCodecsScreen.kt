package com.clros.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.clros.R
import com.clros.sip.EffectiveSipNetworkProfile
import com.clros.sip.EffectiveSipProfileState
import com.clros.sip.SipAudioCodecItem
import com.clros.sip.SipNetworkQualityMode
import com.clros.ui.theme.AppMotion
import com.clros.ui.theme.AppRadius
import com.clros.ui.theme.AppSpacing
import com.clros.ui.theme.LocalAppColors
import com.clros.ui.theme.LocalAppDisplayMetrics
import com.clros.ui.theme.LocalAppTextStyles
import com.clros.ui.theme.PhosphorIcons
import com.clros.ui.theme.pressScale

/**
 * SIP Audio Codecs priority & toggle management screen opened from
 * Calling Accounts -> 3-dot overflow menu -> Audio codecs.
 */
@Composable
fun AudioCodecsScreen(
    codecs: List<SipAudioCodecItem>,
    networkQualityMode: SipNetworkQualityMode = SipNetworkQualityMode.AUTO,
    effectiveNetworkProfile: EffectiveSipProfileState = EffectiveSipProfileState(),
    onSelectNetworkQualityMode: (SipNetworkQualityMode) -> Unit = {},
    onBack: () -> Unit,
    onToggleCodec: (codecId: String, enabled: Boolean) -> Unit,
    onMoveCodec: (fromIndex: Int, toIndex: Int) -> Unit,
    onResetToDefaults: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val metrics = LocalAppDisplayMetrics.current
    val haptics = LocalHapticFeedback.current

    val rowSwapThresholdPx = with(LocalDensity.current) { 74.dp.toPx() }
    var draggingCodecId by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }

    val currentCodecs by rememberUpdatedState(codecs)
    val currentOnMove by rememberUpdatedState(onMoveCodec)
    val enabledCount = remember(codecs) { codecs.count { it.enabled } }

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
            // Top bar with Back + Title + Reset to defaults button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.s75, vertical = AppSpacing.s100),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .pressScale()
                            .testTag("audio_codecs_back_button")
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
                        text = stringResource(R.string.audio_codecs_title),
                        style = t.heading6,
                        color = c.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                TextButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onResetToDefaults()
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .pressScale()
                        .testTag("audio_codecs_reset_button")
                ) {
                    Icon(
                        imageVector = PhosphorIcons.ArrowsClockwise,
                        contentDescription = null,
                        tint = c.mint,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.audio_codecs_reset_defaults),
                        style = t.buttonSm,
                        color = c.mint
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = metrics.horizontalGutter, vertical = AppSpacing.s75),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.s100)
            ) {
                // Network Optimization Mode Card (2G / Crowded Wi-Fi)
                val isLowNetActive = effectiveNetworkProfile.profile == EffectiveSipNetworkProfile.LOW_NETWORK
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("audio_network_mode_card"),
                    shape = RoundedCornerShape(AppRadius.xxl),
                    color = c.surface,
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (isLowNetActive) c.mint.copy(alpha = 0.55f) else c.outline
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                horizontal = metrics.cardPaddingHorizontal,
                                vertical = metrics.cardPaddingVertical
                            ),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.s100)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                        ) {
                            Text(
                                text = stringResource(R.string.audio_network_mode_title),
                                style = t.body3,
                                color = c.inkPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                shape = CircleShape,
                                color = if (isLowNetActive) c.mintSoft else c.surfaceMuted
                            ) {
                                Text(
                                    text = effectiveNetworkProfile.reason,
                                    style = t.monoCaption,
                                    color = if (isLowNetActive) c.mintOnSoft else c.inkSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(
                                        horizontal = AppSpacing.s100,
                                        vertical = AppSpacing.s50
                                    )
                                )
                            }
                        }
                        Text(
                            text = stringResource(R.string.audio_network_mode_desc),
                            style = t.body6,
                            color = c.inkSecondary
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .selectableGroup(),
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                        ) {
                            val modeOptions = listOf(
                                Triple(
                                    SipNetworkQualityMode.AUTO,
                                    stringResource(R.string.audio_network_mode_auto),
                                    "audio_network_mode_auto"
                                ),
                                Triple(
                                    SipNetworkQualityMode.STANDARD,
                                    stringResource(R.string.audio_network_mode_standard),
                                    "audio_network_mode_standard"
                                ),
                                Triple(
                                    SipNetworkQualityMode.LOW_NETWORK,
                                    stringResource(R.string.audio_network_mode_low),
                                    "audio_network_mode_low"
                                )
                            )
                            modeOptions.forEach { (mode, label, tag) ->
                                val selected = networkQualityMode == mode
                                Surface(
                                    shape = RoundedCornerShape(AppRadius.lg),
                                    color = if (selected) c.mintSoft else c.surfaceMuted,
                                    border = BorderStroke(
                                        width = if (selected) 1.5.dp else 1.dp,
                                        color = if (selected) c.mint else c.outline
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(AppRadius.lg))
                                        .selectable(
                                            selected = selected,
                                            role = Role.RadioButton,
                                            onClick = {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onSelectNetworkQualityMode(mode)
                                            }
                                        )
                                        .pressScale()
                                        .testTag(tag)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = AppSpacing.s75, vertical = AppSpacing.s100)
                                    ) {
                                        Text(
                                            text = label,
                                            style = t.buttonSm,
                                            color = if (selected) c.mintOnSoft else c.inkPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }
                        }
                        Text(
                            text = stringResource(R.string.audio_network_mode_note),
                            style = t.caption5,
                            color = c.inkSecondary
                        )
                    }
                }

                // Concise Priority & Active Count Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.s100)
                ) {
                    Text(
                        text = stringResource(R.string.audio_codecs_subtitle),
                        style = t.body6,
                        color = c.inkSecondary,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        shape = CircleShape,
                        color = c.mintSoft
                    ) {
                        Text(
                            text = "$enabledCount/${codecs.size}",
                            style = t.monoCaption,
                            color = c.mintOnSoft,
                            modifier = Modifier.padding(
                                horizontal = AppSpacing.s100,
                                vertical = AppSpacing.s50
                            )
                        )
                    }
                }

                // Reorderable Audio Codec Cards
                Column(
                    modifier = Modifier.animateContentSize(animationSpec = AppMotion.stateSpec()),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                ) {
                    codecs.forEachIndexed { index, codec ->
                        key(codec.id) {
                            val isDragging = draggingCodecId == codec.id
                            val isLastEnabled = codec.enabled && enabledCount <= 1

                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .zIndex(if (isDragging) 10f else 0f)
                                    .graphicsLayer {
                                        translationY = if (isDragging) dragOffsetY else 0f
                                        scaleX = if (isDragging) 1.02f else 1f
                                        scaleY = if (isDragging) 1.02f else 1f
                                    }
                                    .testTag("audio_codec_card_${index + 1}"),
                                shape = RoundedCornerShape(AppRadius.xxl),
                                color = if (codec.enabled) c.surface else c.surfaceMuted.copy(alpha = 0.72f),
                                border = BorderStroke(
                                    width = if (isDragging) 1.5.dp else 1.dp,
                                    color = when {
                                        isDragging -> c.mint
                                        codec.enabled -> c.outline
                                        else -> c.outline.copy(alpha = 0.65f)
                                    }
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(
                                            start = AppSpacing.s75,
                                            end = AppSpacing.s100,
                                            top = AppSpacing.s75,
                                            bottom = AppSpacing.s75
                                        ),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    // Drag handle (drag up / down to prioritize)
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(RoundedCornerShape(AppRadius.lg))
                                            .pointerInput(codec.id) {
                                                detectDragGestures(
                                                    onDragStart = {
                                                        draggingCodecId = codec.id
                                                        dragOffsetY = 0f
                                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    },
                                                    onDragCancel = {
                                                        draggingCodecId = null
                                                        dragOffsetY = 0f
                                                    },
                                                    onDragEnd = {
                                                        draggingCodecId = null
                                                        dragOffsetY = 0f
                                                    },
                                                    onDrag = { change, dragAmount ->
                                                        change.consume()
                                                        dragOffsetY += dragAmount.y
                                                        val curIdx = currentCodecs.indexOfFirst { it.id == codec.id }
                                                        if (curIdx >= 0) {
                                                            if (dragOffsetY > rowSwapThresholdPx && curIdx < currentCodecs.lastIndex) {
                                                                currentOnMove(curIdx, curIdx + 1)
                                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                dragOffsetY -= rowSwapThresholdPx
                                                            } else if (dragOffsetY < -rowSwapThresholdPx && curIdx > 0) {
                                                                currentOnMove(curIdx, curIdx - 1)
                                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                dragOffsetY += rowSwapThresholdPx
                                                            }
                                                        }
                                                    }
                                                )
                                            }
                                            .testTag("audio_codec_drag_handle_${index + 1}"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = PhosphorIcons.DotsSixVertical,
                                            contentDescription = "Drag to reorder ${codec.displayName}",
                                            tint = if (isDragging) c.mint else c.inkTertiary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }

                                    // Priority rank pill (#1, #2, ...)
                                    Box(
                                        modifier = Modifier
                                            .size(30.dp)
                                            .clip(CircleShape)
                                            .background(
                                                when {
                                                    codec.enabled && index == 0 -> c.mint
                                                    codec.enabled -> c.mintSoft
                                                    else -> c.surfaceMuted
                                                }
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "${index + 1}",
                                            style = t.monoCaption,
                                            color = when {
                                                codec.enabled && index == 0 -> c.onAccent
                                                codec.enabled -> c.mintOnSoft
                                                else -> c.inkTertiary
                                            }
                                        )
                                    }

                                    Spacer(modifier = Modifier.width(AppSpacing.s100))

                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = codec.displayName,
                                            style = t.body1,
                                            color = if (codec.enabled) c.inkPrimary else c.inkSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${codec.rateSummary} • ${codec.qualityHint}",
                                            style = t.caption5,
                                            color = if (codec.enabled) c.inkSecondary else c.inkTertiary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    Spacer(modifier = Modifier.width(AppSpacing.s50))

                                    Switch(
                                        checked = codec.enabled,
                                        onCheckedChange = { checked ->
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onToggleCodec(codec.id, checked)
                                        },
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = c.onAccent,
                                            checkedTrackColor = if (isLastEnabled) c.mint.copy(alpha = 0.85f) else c.mint,
                                            uncheckedThumbColor = c.inkSecondary,
                                            uncheckedTrackColor = c.surfaceMuted,
                                            uncheckedBorderColor = c.outline
                                        ),
                                        modifier = Modifier.testTag("audio_codec_switch_${index + 1}")
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(AppSpacing.s50))

                // Bottom Warning Card explaining codec negotiation & fallback risks
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("audio_codecs_warning_card"),
                    shape = RoundedCornerShape(AppRadius.xxl),
                    color = c.warningSoft,
                    border = BorderStroke(1.dp, c.warning.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                horizontal = metrics.cardPaddingHorizontal,
                                vertical = metrics.cardPaddingVertical
                            ),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s100),
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(c.warning.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = PhosphorIcons.Info,
                                contentDescription = null,
                                tint = c.warning,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.audio_codecs_warning_title),
                                style = t.body3,
                                color = c.inkPrimary
                            )
                            Text(
                                text = stringResource(R.string.audio_codecs_warning_body),
                                style = t.caption5,
                                color = c.inkSecondary
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(AppSpacing.s200))
            }
        }
    }
}
