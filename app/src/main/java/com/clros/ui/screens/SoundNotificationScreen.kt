package com.clros.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.clros.R
import com.clros.sip.CallNotificationBuilder
import com.clros.telecom.CallEventVibrationStyle
import com.clros.telecom.CallVibrationController
import com.clros.telecom.IncomingVibrationStyle
import com.clros.ui.theme.AppRadius
import com.clros.ui.theme.AppSpacing
import com.clros.ui.theme.LocalAppColors
import com.clros.ui.theme.LocalAppDisplayMetrics
import com.clros.ui.theme.LocalAppTextStyles
import com.clros.ui.theme.PhosphorIcons

private enum class ExpandedVibrationSection {
    NONE,
    INCOMING,
    CALL_EVENT
}

/**
 * Compact Sound and notification settings screen consolidating the Call notifications shortcut
 * and tap-to-expand accordion cards for Samsung-style incoming call vibration patterns and
 * combined answer/end call haptic feedback.
 */
@Composable
fun SoundNotificationScreen(
    incomingVibrationEnabled: Boolean,
    incomingVibrationStyle: IncomingVibrationStyle,
    callEventVibrationEnabled: Boolean,
    callEventVibrationStyle: CallEventVibrationStyle,
    noiseCancellationEnabled: Boolean = true,
    micBoostDb: Int = 0,
    onBack: () -> Unit,
    onToggleNoiseCancellation: (Boolean) -> Unit = {},
    onSelectMicBoostDb: (Int) -> Unit = {},
    onToggleIncomingVibration: (Boolean) -> Unit,
    onSelectIncomingVibrationStyle: (IncomingVibrationStyle) -> Unit,
    onToggleCallEventVibration: (Boolean) -> Unit,
    onSelectCallEventVibrationStyle: (CallEventVibrationStyle) -> Unit,
    onNotify: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val metrics = LocalAppDisplayMetrics.current

    var expandedSection by remember { mutableStateOf(ExpandedVibrationSection.NONE) }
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

    val openNotifErrorMsg = stringResource(R.string.settings_call_notifications_open_error)
    val cardRadius = AppRadius.xxl
    val nestedIconRadius = AppRadius.nested(cardRadius, metrics.cardPaddingHorizontal)
    val incomingLabel = incomingPatternLabel(incomingVibrationStyle)
    val callEventLabel = callEventStyleLabel(callEventVibrationStyle)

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
                title = stringResource(R.string.settings_sound_notification),
                backTestTag = "sound_notification_back_button",
                onBack = onBack
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = metrics.horizontalGutter)
                    .padding(bottom = AppSpacing.s300),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.s100)
            ) {
                // Section: Notifications
                Text(
                    text = stringResource(R.string.sound_notification_section_notifications),
                    style = t.caption3,
                    color = c.inkSecondary,
                    modifier = Modifier.padding(start = AppSpacing.s50, top = AppSpacing.s50)
                )

                Surface(
                    shape = RoundedCornerShape(cardRadius),
                    color = c.surface,
                    border = BorderStroke(1.dp, c.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(cardRadius))
                        .clickable {
                            runCatching {
                                context.startActivity(
                                    CallNotificationBuilder.createAppNotificationSettingsIntent(context)
                                )
                            }.onFailure {
                                onNotify(openNotifErrorMsg)
                            }
                        }
                        .testTag("sound_notifications_call_notifications_row")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 64.dp)
                            .padding(
                                horizontal = metrics.cardPaddingHorizontal,
                                vertical = AppSpacing.s100
                            ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(nestedIconRadius))
                                .background(if (callNotificationsHealthy) c.mintSoft else c.warningSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = PhosphorIcons.Bell,
                                contentDescription = null,
                                tint = if (callNotificationsHealthy) c.mintOnSoft else c.warning,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(AppSpacing.s100))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_call_notifications),
                                style = t.body1,
                                color = c.inkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(
                                    if (callNotificationsHealthy) {
                                        R.string.settings_call_notifications_desc_active
                                    } else {
                                        R.string.settings_call_notifications_desc_check
                                    }
                                ),
                                style = t.caption5,
                                color = c.inkSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(AppSpacing.s75))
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
                        Spacer(modifier = Modifier.width(AppSpacing.s50))
                        Icon(
                            imageVector = PhosphorIcons.CaretRight,
                            contentDescription = null,
                            tint = c.inkTertiary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // Noise cancellation toggle (SIM + SIP)
                Surface(
                    shape = RoundedCornerShape(cardRadius),
                    color = c.surface,
                    border = BorderStroke(1.dp, c.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(cardRadius))
                        .toggleable(
                            value = noiseCancellationEnabled,
                            role = Role.Switch,
                            onValueChange = onToggleNoiseCancellation
                        )
                        .testTag("settings_noise_cancellation_row")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 64.dp)
                            .padding(
                                horizontal = metrics.cardPaddingHorizontal,
                                vertical = AppSpacing.s100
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
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(AppSpacing.s100))
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.settings_noise_cancellation_title),
                                style = t.body1,
                                color = c.inkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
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

                // Microphone boost selector (SIP uplink gain: Off, +3, +6, +9, +12 dB)
                val activeBoostDb = com.clros.data.SecureSessionStore.normalizeMicBoostDb(micBoostDb)
                val boostActive = activeBoostDb > 0
                Surface(
                    shape = RoundedCornerShape(cardRadius),
                    color = c.surface,
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (boostActive) c.mint.copy(alpha = 0.55f) else c.outline
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_mic_boost_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                horizontal = metrics.cardPaddingHorizontal,
                                vertical = AppSpacing.s100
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
                                    .background(if (boostActive) c.mintSoft else c.surfaceMuted),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = PhosphorIcons.Microphone,
                                    contentDescription = null,
                                    tint = if (boostActive) c.mintOnSoft else c.inkSecondary,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(AppSpacing.s100))
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_mic_boost_title),
                                    style = t.body1,
                                    color = c.inkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = stringResource(R.string.settings_mic_boost_desc),
                                    style = t.caption5,
                                    color = c.inkSecondary
                                )
                            }
                            Spacer(modifier = Modifier.width(AppSpacing.s75))
                            Surface(
                                shape = CircleShape,
                                color = if (boostActive) c.mintSoft else c.surfaceMuted
                            ) {
                                Text(
                                    text = if (activeBoostDb == 0) {
                                        stringResource(R.string.settings_mic_boost_off)
                                    } else {
                                        "+$activeBoostDb dB"
                                    },
                                    style = t.caption3,
                                    color = if (boostActive) c.mintOnSoft else c.inkSecondary,
                                    modifier = Modifier.padding(horizontal = AppSpacing.s75, vertical = AppSpacing.s50)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s50)
                        ) {
                            com.clros.data.SecureSessionStore.MIC_BOOST_STEPS_DB.forEach { stepDb ->
                                val selected = activeBoostDb == stepDb
                                val chipLabel = if (stepDb == 0) {
                                    stringResource(R.string.settings_mic_boost_off)
                                } else {
                                    "+$stepDb"
                                }
                                Surface(
                                    shape = RoundedCornerShape(AppRadius.lg),
                                    color = if (selected) c.mint else c.surfaceMuted,
                                    border = if (selected) null else BorderStroke(1.dp, c.outline),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(AppRadius.lg))
                                        .clickable(role = Role.RadioButton) {
                                            onSelectMicBoostDb(stepDb)
                                        }
                                        .semantics { this.selected = selected }
                                        .testTag("settings_mic_boost_chip_$stepDb")
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = AppSpacing.s50)
                                    ) {
                                        Text(
                                            text = chipLabel,
                                            style = t.caption3.copy(
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                            ),
                                            color = if (selected) c.onAccent else c.inkPrimary,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }

                        Text(
                            text = stringResource(R.string.settings_mic_boost_note),
                            style = t.caption5,
                            color = c.inkTertiary
                        )
                    }
                }

                // Section: Call vibration
                Text(
                    text = stringResource(R.string.sound_notification_section_vibration),
                    style = t.caption3,
                    color = c.inkSecondary,
                    modifier = Modifier.padding(start = AppSpacing.s50, top = AppSpacing.s75)
                )

                // Card 1: Incoming call vibration (accordion, collapsed by default)
                val incomingExpanded = incomingVibrationEnabled &&
                    expandedSection == ExpandedVibrationSection.INCOMING
                Surface(
                    shape = RoundedCornerShape(cardRadius),
                    color = c.surface,
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (incomingExpanded) c.mint.copy(alpha = 0.55f) else c.outline
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        CompactVibrationAccordionHeader(
                            title = stringResource(R.string.sound_incoming_vibration_title),
                            activeLabel = incomingLabel,
                            activeTimings = incomingVibrationStyle.timings,
                            activeAmplitudes = incomingVibrationStyle.amplitudes,
                            enabled = incomingVibrationEnabled,
                            expanded = incomingExpanded,
                            iconRadius = nestedIconRadius,
                            headerTestTag = "sound_incoming_vibration_header",
                            toggleTestTag = "sound_incoming_vibration_toggle",
                            onHeaderClick = {
                                if (incomingVibrationEnabled) {
                                    expandedSection = if (expandedSection == ExpandedVibrationSection.INCOMING) {
                                        ExpandedVibrationSection.NONE
                                    } else {
                                        ExpandedVibrationSection.INCOMING
                                    }
                                }
                            },
                            onCheckedChange = { enabled ->
                                onToggleIncomingVibration(enabled)
                                if (enabled) {
                                    CallVibrationController.previewIncomingPattern(
                                        context,
                                        incomingVibrationStyle
                                    )
                                } else if (expandedSection == ExpandedVibrationSection.INCOMING) {
                                    expandedSection = ExpandedVibrationSection.NONE
                                }
                            }
                        )

                        AnimatedVisibility(
                            visible = incomingExpanded,
                            enter = expandVertically(tween(220)) + fadeIn(tween(180)),
                            exit = shrinkVertically(tween(180)) + fadeOut(tween(140))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = AppSpacing.s100)
                            ) {
                                HorizontalDivider(
                                    color = c.outline,
                                    modifier = Modifier.padding(horizontal = metrics.cardPaddingHorizontal)
                                )
                                Spacer(modifier = Modifier.height(AppSpacing.s100))
                                PatternGrid(
                                    items = IncomingVibrationStyle.entries.map { style ->
                                        VibrationGridItem(
                                            label = incomingPatternLabel(style),
                                            timings = style.timings,
                                            amplitudes = style.amplitudes,
                                            isSelected = incomingVibrationStyle == style,
                                            testTag = "incoming_vibration_option_${style.name.lowercase()}",
                                            onClick = {
                                                onSelectIncomingVibrationStyle(style)
                                                CallVibrationController.previewIncomingPattern(context, style)
                                            }
                                        )
                                    },
                                    horizontalPadding = metrics.cardPaddingHorizontal
                                )
                                Spacer(modifier = Modifier.height(AppSpacing.s75))
                                Text(
                                    text = stringResource(R.string.sound_incoming_vibration_note),
                                    style = t.caption5,
                                    color = c.inkTertiary,
                                    modifier = Modifier
                                        .padding(horizontal = metrics.cardPaddingHorizontal)
                                        .testTag("sound_incoming_vibration_note")
                                )
                            }
                        }
                    }
                }

                // Card 2: Answer & end vibration (accordion, collapsed by default)
                val callEventExpanded = callEventVibrationEnabled &&
                    expandedSection == ExpandedVibrationSection.CALL_EVENT
                Surface(
                    shape = RoundedCornerShape(cardRadius),
                    color = c.surface,
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (callEventExpanded) c.mint.copy(alpha = 0.55f) else c.outline
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        CompactVibrationAccordionHeader(
                            title = stringResource(R.string.sound_call_event_vibration_title),
                            activeLabel = callEventLabel,
                            activeTimings = callEventVibrationStyle.timings,
                            activeAmplitudes = callEventVibrationStyle.amplitudes,
                            enabled = callEventVibrationEnabled,
                            expanded = callEventExpanded,
                            iconRadius = nestedIconRadius,
                            headerTestTag = "sound_call_event_vibration_header",
                            toggleTestTag = "sound_call_event_vibration_toggle",
                            onHeaderClick = {
                                if (callEventVibrationEnabled) {
                                    expandedSection = if (expandedSection == ExpandedVibrationSection.CALL_EVENT) {
                                        ExpandedVibrationSection.NONE
                                    } else {
                                        ExpandedVibrationSection.CALL_EVENT
                                    }
                                }
                            },
                            onCheckedChange = { enabled ->
                                onToggleCallEventVibration(enabled)
                                if (enabled) {
                                    CallVibrationController.previewCallEvent(
                                        context,
                                        callEventVibrationStyle
                                    )
                                } else if (expandedSection == ExpandedVibrationSection.CALL_EVENT) {
                                    expandedSection = ExpandedVibrationSection.NONE
                                }
                            }
                        )

                        AnimatedVisibility(
                            visible = callEventExpanded,
                            enter = expandVertically(tween(220)) + fadeIn(tween(180)),
                            exit = shrinkVertically(tween(180)) + fadeOut(tween(140))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = AppSpacing.s100)
                            ) {
                                HorizontalDivider(
                                    color = c.outline,
                                    modifier = Modifier.padding(horizontal = metrics.cardPaddingHorizontal)
                                )
                                Spacer(modifier = Modifier.height(AppSpacing.s100))
                                PatternGrid(
                                    items = CallEventVibrationStyle.entries.map { style ->
                                        VibrationGridItem(
                                            label = callEventStyleLabel(style),
                                            timings = style.timings,
                                            amplitudes = style.amplitudes,
                                            isSelected = callEventVibrationStyle == style,
                                            testTag = "call_event_vibration_option_${style.name.lowercase()}",
                                            onClick = {
                                                onSelectCallEventVibrationStyle(style)
                                                CallVibrationController.previewCallEvent(context, style)
                                            }
                                        )
                                    },
                                    horizontalPadding = metrics.cardPaddingHorizontal
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactVibrationAccordionHeader(
    title: String,
    activeLabel: String,
    activeTimings: LongArray,
    activeAmplitudes: IntArray,
    enabled: Boolean,
    expanded: Boolean,
    iconRadius: Dp,
    headerTestTag: String,
    toggleTestTag: String,
    onHeaderClick: () -> Unit,
    onCheckedChange: (Boolean) -> Unit
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val metrics = LocalAppDisplayMetrics.current

    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(200),
        label = "vibration_chevron_rotation"
    )
    val iconBg by animateColorAsState(
        targetValue = if (enabled) c.mintSoft else c.surfaceMuted,
        animationSpec = tween(180),
        label = "vibration_header_icon_bg"
    )
    val iconTint by animateColorAsState(
        targetValue = if (enabled) c.mintOnSoft else c.inkTertiary,
        animationSpec = tween(180),
        label = "vibration_header_icon_tint"
    )
    val stateDesc = when {
        !enabled -> stringResource(R.string.sound_vibration_off)
        expanded -> "$activeLabel, expanded"
        else -> "$activeLabel, collapsed"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .semantics { stateDescription = stateDesc }
            .clickable(
                enabled = enabled,
                role = Role.Button,
                onClick = onHeaderClick
            )
            .padding(
                start = metrics.cardPaddingHorizontal,
                end = AppSpacing.s100,
                top = AppSpacing.s100,
                bottom = AppSpacing.s100
            )
            .testTag(headerTestTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(iconRadius))
                .background(iconBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = PhosphorIcons.Waveform,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(19.dp)
            )
        }
        Spacer(modifier = Modifier.width(AppSpacing.s100))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = t.body1,
                color = if (enabled) c.inkPrimary else c.inkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(AppSpacing.s25))
            if (enabled) {
                Surface(
                    shape = CircleShape,
                    color = c.mintSoft
                ) {
                    Row(
                        modifier = Modifier.padding(
                            horizontal = AppSpacing.s75,
                            vertical = AppSpacing.s25
                        ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s50)
                    ) {
                        Text(
                            text = activeLabel,
                            style = t.caption3,
                            color = c.mintOnSoft,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        VibrationMiniWaveform(
                            timings = activeTimings,
                            amplitudes = activeAmplitudes,
                            barColor = c.mintOnSoft,
                            compact = true
                        )
                    }
                }
            } else {
                Text(
                    text = stringResource(R.string.sound_vibration_off),
                    style = t.caption4,
                    color = c.inkTertiary,
                    maxLines = 1
                )
            }
        }
        AnimatedVisibility(
            visible = enabled,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(120))
        ) {
            Icon(
                imageVector = PhosphorIcons.CaretDown,
                contentDescription = null,
                tint = if (expanded) c.mintOnSoft else c.inkTertiary,
                modifier = Modifier
                    .padding(horizontal = AppSpacing.s50)
                    .size(18.dp)
                    .rotate(chevronRotation)
            )
        }
        Spacer(modifier = Modifier.width(AppSpacing.s50))
        Switch(
            checked = enabled,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = c.onAccent,
                checkedTrackColor = c.mint,
                uncheckedThumbColor = c.inkSecondary,
                uncheckedTrackColor = c.surfaceMuted
            ),
            modifier = Modifier.testTag(toggleTestTag)
        )
    }
}

private data class VibrationGridItem(
    val label: String,
    val timings: LongArray,
    val amplitudes: IntArray,
    val isSelected: Boolean,
    val testTag: String,
    val onClick: () -> Unit
)

@Composable
private fun PatternGrid(
    items: List<VibrationGridItem>,
    horizontalPadding: Dp
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.s75)
    ) {
        items.chunked(2).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
            ) {
                rowItems.forEach { item ->
                    VibrationPatternTile(
                        item = item,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (rowItems.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun VibrationPatternTile(
    item: VibrationGridItem,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val tileShape = RoundedCornerShape(AppRadius.lg)

    val bgColor by animateColorAsState(
        targetValue = if (item.isSelected) c.mintSoft else c.surfaceMuted.copy(alpha = 0.55f),
        animationSpec = tween(160),
        label = "vibration_tile_bg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (item.isSelected) c.mint else c.outline,
        animationSpec = tween(160),
        label = "vibration_tile_border"
    )
    val barColor by animateColorAsState(
        targetValue = if (item.isSelected) c.mintOnSoft else c.inkTertiary.copy(alpha = 0.7f),
        animationSpec = tween(160),
        label = "vibration_tile_bar"
    )

    Row(
        modifier = modifier
            .heightIn(min = 50.dp)
            .clip(tileShape)
            .background(bgColor)
            .border(
                width = if (item.isSelected) 1.5.dp else 1.dp,
                color = borderColor,
                shape = tileShape
            )
            .semantics { selected = item.isSelected }
            .clickable(role = Role.RadioButton, onClick = item.onClick)
            .padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s75)
            .testTag(item.testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.s50)
        ) {
            Text(
                text = item.label,
                style = t.caption3.copy(
                    fontWeight = if (item.isSelected) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = if (item.isSelected) c.mintOnSoft else c.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            VibrationMiniWaveform(
                timings = item.timings,
                amplitudes = item.amplitudes,
                barColor = barColor,
                compact = false
            )
        }
        Spacer(modifier = Modifier.width(AppSpacing.s50))
        Box(
            modifier = Modifier
                .size(18.dp)
                .clip(CircleShape)
                .background(if (item.isSelected) c.mint else c.surface),
            contentAlignment = Alignment.Center
        ) {
            if (item.isSelected) {
                Icon(
                    imageVector = PhosphorIcons.Check,
                    contentDescription = null,
                    tint = c.onAccent,
                    modifier = Modifier.size(11.dp)
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .border(1.dp, c.outline, CircleShape)
                )
            }
        }
    }
}

@Composable
private fun VibrationMiniWaveform(
    timings: LongArray,
    amplitudes: IntArray,
    barColor: Color,
    compact: Boolean
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 3.dp)
    ) {
        // Render vibration pulses (odd indices in timing arrays) proportionally
        for (i in 1 until timings.size step 2) {
            val dur = timings[i]
            val amp = amplitudes.getOrElse(i) { 180 }
            val widthDp = if (compact) {
                ((dur / 65f).coerceIn(3f, 12f)).dp
            } else {
                ((dur / 45f).coerceIn(4f, 16f)).dp
            }
            val heightDp = if (compact) {
                ((amp / 255f) * 5f + 3f).dp
            } else {
                ((amp / 255f) * 6f + 4f).dp
            }
            Box(
                modifier = Modifier
                    .width(widthDp)
                    .height(heightDp)
                    .clip(CircleShape)
                    .background(barColor)
            )
        }
    }
}

@Composable
private fun incomingPatternLabel(style: IncomingVibrationStyle): String = when (style) {
    IncomingVibrationStyle.BASIC -> stringResource(R.string.sound_incoming_pattern_basic)
    IncomingVibrationStyle.HEARTBEAT -> stringResource(R.string.sound_incoming_pattern_heartbeat)
    IncomingVibrationStyle.PULSE -> stringResource(R.string.sound_incoming_pattern_pulse)
    IncomingVibrationStyle.TICKTOCK -> stringResource(R.string.sound_incoming_pattern_ticktock)
    IncomingVibrationStyle.ZIGZAG -> stringResource(R.string.sound_incoming_pattern_zigzag)
    IncomingVibrationStyle.WALTZ -> stringResource(R.string.sound_incoming_pattern_waltz)
}

@Composable
private fun callEventStyleLabel(style: CallEventVibrationStyle): String = when (style) {
    CallEventVibrationStyle.GENTLE -> stringResource(R.string.sound_call_event_style_gentle)
    CallEventVibrationStyle.SHORT -> stringResource(R.string.sound_call_event_style_short)
    CallEventVibrationStyle.DOUBLE -> stringResource(R.string.sound_call_event_style_double)
    CallEventVibrationStyle.STRONG -> stringResource(R.string.sound_call_event_style_strong)
}
