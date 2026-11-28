package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.AppMotion
import com.example.ui.theme.AppRadius
import com.example.ui.theme.AppSpacing
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.LocalAppDisplayMetrics
import com.example.ui.theme.LocalAppTextStyles
import com.example.ui.theme.PhosphorIcons
import com.example.ui.theme.pressScale
import kotlinx.coroutines.delay
import java.util.Locale

enum class OverlayPreviewPhase {
    READY,
    INCOMING,
    ACTIVE,
    SWIPED_AWAY,
    EXPANDED,
    ENDED
}

data class OverlayPreviewState(
    val phase: OverlayPreviewPhase = OverlayPreviewPhase.READY,
    val speakerOn: Boolean = false,
    val elapsedSeconds: Int = 0,
    val wasIncomingBeforeSwipe: Boolean = false
) {
    fun startLiveTest(): OverlayPreviewState = OverlayPreviewState(
        phase = OverlayPreviewPhase.INCOMING,
        speakerOn = false,
        elapsedSeconds = 0,
        wasIncomingBeforeSwipe = false
    )

    fun answer(): OverlayPreviewState = copy(
        phase = OverlayPreviewPhase.ACTIVE,
        elapsedSeconds = 0,
        wasIncomingBeforeSwipe = false
    )

    fun toggleSpeaker(): OverlayPreviewState =
        if (phase == OverlayPreviewPhase.ACTIVE || phase == OverlayPreviewPhase.EXPANDED) {
            copy(speakerOn = !speakerOn)
        } else {
            this
        }

    fun swipeUp(): OverlayPreviewState =
        if (phase == OverlayPreviewPhase.INCOMING || phase == OverlayPreviewPhase.ACTIVE) {
            copy(
                phase = OverlayPreviewPhase.SWIPED_AWAY,
                wasIncomingBeforeSwipe = (phase == OverlayPreviewPhase.INCOMING)
            )
        } else {
            this
        }

    fun restoreFromSwipe(): OverlayPreviewState =
        if (phase == OverlayPreviewPhase.SWIPED_AWAY) {
            copy(
                phase = if (wasIncomingBeforeSwipe) OverlayPreviewPhase.INCOMING else OverlayPreviewPhase.ACTIVE
            )
        } else {
            this
        }

    fun expandFullScreen(): OverlayPreviewState =
        if (phase == OverlayPreviewPhase.INCOMING || phase == OverlayPreviewPhase.ACTIVE) {
            copy(phase = OverlayPreviewPhase.EXPANDED)
        } else {
            this
        }

    fun minimizeToPill(): OverlayPreviewState =
        if (phase == OverlayPreviewPhase.EXPANDED) {
            copy(phase = OverlayPreviewPhase.ACTIVE)
        } else {
            this
        }

    fun declineOrHangup(): OverlayPreviewState = copy(
        phase = OverlayPreviewPhase.ENDED,
        speakerOn = false
    )

    fun tickSecond(): OverlayPreviewState =
        if (phase == OverlayPreviewPhase.ACTIVE || phase == OverlayPreviewPhase.EXPANDED ||
            (phase == OverlayPreviewPhase.SWIPED_AWAY && !wasIncomingBeforeSwipe)
        ) {
            copy(elapsedSeconds = elapsedSeconds + 1)
        } else {
            this
        }

    fun formattedTimer(): String {
        val mins = elapsedSeconds / 60
        val secs = elapsedSeconds % 60
        return String.format(Locale.US, "%02d:%02d", mins, secs)
    }
}

/**
 * Dedicated Floating Call Overlay settings section:
 * 1. Top Enable toggle card
 * 2. Live Permission Checker card (Display over other apps status + Grant / Recheck)
 * 3. Interactive in-page phone mockup Preview with Test Live simulation (no system window spawned)
 */
@Composable
fun FloatingOverlaySettingsScreen(
    hasOverlayPermission: Boolean,
    isFloatingOverlayEnabled: Boolean,
    onBack: () -> Unit,
    onToggleFloatingOverlay: (Boolean) -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onRecheckPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val metrics = LocalAppDisplayMetrics.current
    val context = LocalContext.current
    val reducedMotion = remember(context) { AppMotion.isReducedMotion(context) }

    val overlayActive = hasOverlayPermission && isFloatingOverlayEnabled
    val cardRadius = AppRadius.xxl
    val nestedIconRadius = AppRadius.nested(cardRadius, AppSpacing.s200).coerceAtLeast(AppRadius.md)

    var previewState by remember { mutableStateOf(OverlayPreviewState()) }
    var recheckPulseCount by remember { mutableIntStateOf(0) }

    // Drive live call timer inside the in-page preview mockup
    LaunchedEffect(previewState.phase, previewState.wasIncomingBeforeSwipe) {
        val shouldTick = previewState.phase == OverlayPreviewPhase.ACTIVE ||
            previewState.phase == OverlayPreviewPhase.EXPANDED ||
            (previewState.phase == OverlayPreviewPhase.SWIPED_AWAY && !previewState.wasIncomingBeforeSwipe)
        if (shouldTick) {
            while (true) {
                delay(1000L)
                previewState = previewState.tickSecond()
            }
        }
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
                        .testTag("floating_overlay_back_button")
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
                    text = stringResource(R.string.floating_overlay_section_title),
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
                // 1. Enable toggle card (top)
                val enableIconBg by animateColorAsState(
                    targetValue = if (overlayActive) c.mintSoft else c.surfaceMuted,
                    animationSpec = AppMotion.stateSpec(),
                    label = "overlay_enable_icon_bg"
                )
                val enableIconTint by animateColorAsState(
                    targetValue = if (overlayActive) c.mintOnSoft else c.inkSecondary,
                    animationSpec = AppMotion.stateSpec(),
                    label = "overlay_enable_icon_tint"
                )
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("floating_overlay_enable_card"),
                    shape = RoundedCornerShape(cardRadius),
                    color = c.surface,
                    border = BorderStroke(1.dp, if (overlayActive) c.mint.copy(alpha = 0.45f) else c.outline)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 76.dp)
                            .toggleable(
                                value = overlayActive,
                                role = Role.Switch,
                                onValueChange = { desired -> onToggleFloatingOverlay(desired) }
                            )
                            .padding(horizontal = AppSpacing.s200, vertical = AppSpacing.s200),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(nestedIconRadius))
                                .background(enableIconBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = PhosphorIcons.Stack,
                                contentDescription = null,
                                tint = enableIconTint,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(AppSpacing.s100))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.floating_overlay_enable_title),
                                style = t.body1,
                                color = c.inkPrimary
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = when {
                                    overlayActive -> stringResource(R.string.floating_overlay_enable_active_desc)
                                    !hasOverlayPermission -> stringResource(R.string.floating_overlay_enable_needs_perm_desc)
                                    else -> stringResource(R.string.floating_overlay_enable_off_desc)
                                },
                                style = t.caption5,
                                color = if (!hasOverlayPermission) c.warning else c.inkSecondary
                            )
                        }
                        Spacer(modifier = Modifier.width(AppSpacing.s75))
                        Switch(
                            checked = overlayActive,
                            onCheckedChange = null,
                            modifier = Modifier.testTag("floating_overlay_enable_switch"),
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = c.onAccent,
                                checkedTrackColor = c.mint,
                                uncheckedThumbColor = c.surface,
                                uncheckedTrackColor = c.surfaceRaised,
                                uncheckedBorderColor = c.outline
                            )
                        )
                    }
                }

                // 2. Permission Checker card (below Enable)
                val permBadgeBg by animateColorAsState(
                    targetValue = if (hasOverlayPermission) c.mintSoft else c.warningSoft,
                    animationSpec = AppMotion.stateSpec(),
                    label = "overlay_perm_badge_bg"
                )
                val permBadgeFg by animateColorAsState(
                    targetValue = if (hasOverlayPermission) c.mintOnSoft else c.warning,
                    animationSpec = AppMotion.stateSpec(),
                    label = "overlay_perm_badge_fg"
                )
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("floating_overlay_permission_card"),
                    shape = RoundedCornerShape(cardRadius),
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
                                text = stringResource(R.string.floating_overlay_perm_checker_title),
                                style = t.body1,
                                color = c.inkPrimary
                            )
                            Surface(
                                shape = CircleShape,
                                color = permBadgeBg,
                                modifier = Modifier.testTag("floating_overlay_permission_badge")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s50),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.s50)
                                ) {
                                    Icon(
                                        imageVector = if (hasOverlayPermission) PhosphorIcons.CheckCircle else PhosphorIcons.Info,
                                        contentDescription = null,
                                        tint = permBadgeFg,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = stringResource(
                                            if (hasOverlayPermission) R.string.floating_overlay_perm_granted
                                            else R.string.floating_overlay_perm_not_granted
                                        ),
                                        style = t.caption3,
                                        color = permBadgeFg
                                    )
                                }
                            }
                        }

                        Text(
                            text = stringResource(
                                if (hasOverlayPermission) R.string.floating_overlay_perm_granted_desc
                                else R.string.floating_overlay_perm_missing_desc
                            ),
                            style = t.caption5,
                            color = c.inkSecondary
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (!hasOverlayPermission) {
                                Button(
                                    onClick = onRequestOverlayPermission,
                                    shape = CircleShape,
                                    contentPadding = PaddingValues(horizontal = AppSpacing.s200, vertical = AppSpacing.s75),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = c.mint,
                                        contentColor = c.onAccent
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .pressScale()
                                        .testTag("floating_overlay_grant_permission_button")
                                ) {
                                    Text(
                                        text = stringResource(R.string.floating_overlay_grant_button),
                                        style = t.buttonSm,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                OutlinedButton(
                                    onClick = {
                                        recheckPulseCount++
                                        onRecheckPermission()
                                    },
                                    shape = CircleShape,
                                    border = BorderStroke(1.dp, c.outline),
                                    contentPadding = PaddingValues(horizontal = AppSpacing.s100, vertical = AppSpacing.s75),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .pressScale()
                                        .testTag("floating_overlay_recheck_button")
                                ) {
                                    Icon(
                                        imageVector = PhosphorIcons.ArrowsClockwise,
                                        contentDescription = null,
                                        tint = c.inkPrimary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(AppSpacing.s50))
                                    Text(
                                        text = stringResource(R.string.floating_overlay_recheck_button),
                                        style = t.buttonSm,
                                        color = c.inkPrimary
                                    )
                                }
                            } else {
                                OutlinedButton(
                                    onClick = {
                                        recheckPulseCount++
                                        onRecheckPermission()
                                    },
                                    shape = CircleShape,
                                    border = BorderStroke(1.dp, c.outline),
                                    contentPadding = PaddingValues(horizontal = AppSpacing.s100, vertical = AppSpacing.s75),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .pressScale()
                                        .testTag("floating_overlay_recheck_button")
                                ) {
                                    Icon(
                                        imageVector = PhosphorIcons.ArrowsClockwise,
                                        contentDescription = null,
                                        tint = c.inkPrimary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(AppSpacing.s50))
                                    Text(
                                        text = stringResource(R.string.floating_overlay_recheck_button),
                                        style = t.buttonSm,
                                        color = c.inkPrimary
                                    )
                                }
                                OutlinedButton(
                                    onClick = onRequestOverlayPermission,
                                    shape = CircleShape,
                                    border = BorderStroke(1.dp, c.outline),
                                    contentPadding = PaddingValues(horizontal = AppSpacing.s100, vertical = AppSpacing.s75),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .pressScale()
                                        .testTag("floating_overlay_system_settings_button")
                                ) {
                                    Text(
                                        text = stringResource(R.string.floating_overlay_open_system_button),
                                        style = t.buttonSm,
                                        color = c.inkPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        if (recheckPulseCount > 0) {
                            Text(
                                text = stringResource(R.string.settings_overlay_safety_note),
                                style = t.caption5,
                                color = c.inkTertiary
                            )
                        }
                    }
                }

                // 3. Interactive Preview & Test Live Mockup (contained strictly inside this Settings page)
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("floating_overlay_preview_card"),
                    shape = RoundedCornerShape(cardRadius),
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
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.floating_overlay_preview_title),
                                    style = t.body1,
                                    color = c.inkPrimary
                                )
                                Text(
                                    text = stringResource(R.string.floating_overlay_preview_subtitle),
                                    style = t.caption5,
                                    color = c.inkSecondary
                                )
                            }
                            Spacer(modifier = Modifier.width(AppSpacing.s75))
                            val isRunning = previewState.phase != OverlayPreviewPhase.READY
                            Button(
                                onClick = { previewState = previewState.startLiveTest() },
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = AppSpacing.s100, vertical = AppSpacing.s50),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = c.mint,
                                    contentColor = c.onAccent
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .pressScale()
                                    .testTag("floating_overlay_test_live_button")
                            ) {
                                Icon(
                                    imageVector = if (isRunning) PhosphorIcons.ArrowsClockwise else PhosphorIcons.Play,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(AppSpacing.s50))
                                Text(
                                    text = stringResource(
                                        if (isRunning) R.string.floating_overlay_replay
                                        else R.string.floating_overlay_test_live
                                    ),
                                    style = t.buttonSm
                                )
                            }
                        }

                        // Stylized phone screen viewport mockup showing the live floating call pill inside the page
                        FloatingOverlayPhoneMockup(
                            state = previewState,
                            reducedMotion = reducedMotion,
                            onAnswer = { previewState = previewState.answer() },
                            onDeclineOrHangup = { previewState = previewState.declineOrHangup() },
                            onToggleSpeaker = { previewState = previewState.toggleSpeaker() },
                            onExpandFullScreen = { previewState = previewState.expandFullScreen() },
                            onMinimizeToPill = { previewState = previewState.minimizeToPill() },
                            onSwipeUp = { previewState = previewState.swipeUp() },
                            onRestoreFromSwipe = { previewState = previewState.restoreFromSwipe() },
                            onStartTestLive = { previewState = previewState.startLiveTest() }
                        )

                        Text(
                            text = stringResource(R.string.floating_overlay_preview_gestures),
                            style = t.caption5,
                            color = c.inkTertiary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                Spacer(modifier = Modifier.height(AppSpacing.s200))
            }
        }
    }
}

@Composable
private fun FloatingOverlayPhoneMockup(
    state: OverlayPreviewState,
    reducedMotion: Boolean,
    onAnswer: () -> Unit,
    onDeclineOrHangup: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onExpandFullScreen: () -> Unit,
    onMinimizeToPill: () -> Unit,
    onSwipeUp: () -> Unit,
    onRestoreFromSwipe: () -> Unit,
    onStartTestLive: () -> Unit
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val mockupRadius = AppRadius.xl

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(276.dp)
            .clip(RoundedCornerShape(mockupRadius))
            .background(c.background)
            .border(1.5.dp, c.outline, RoundedCornerShape(mockupRadius))
            .clipToBounds()
            .testTag("floating_overlay_mockup_viewport")
    ) {
        // Simulated background app screen beneath the floating call overlay
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s75),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.s75)
        ) {
            // Mock status bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.s50),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "9:41",
                    style = t.monoCaption,
                    color = c.inkSecondary
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.s50),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .width(12.dp)
                            .height(6.dp)
                            .clip(CircleShape)
                            .background(c.inkTertiary.copy(alpha = 0.5f))
                    )
                    Box(
                        modifier = Modifier
                            .width(16.dp)
                            .height(8.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .border(1.dp, c.inkTertiary.copy(alpha = 0.7f), RoundedCornerShape(3.dp))
                            .padding(1.5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(1.5.dp))
                                .background(c.mint)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(AppSpacing.s75))

            // Background app skeleton content showing user stays in their current app
            repeat(3) { idx ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(AppRadius.lg),
                    color = c.surface,
                    border = BorderStroke(1.dp, c.outline.copy(alpha = 0.75f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(AppSpacing.s100),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s100)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(if (idx == 0) c.mintSoft else c.surfaceMuted)
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(if (idx == 1) 0.52f else 0.68f)
                                    .height(9.dp)
                                    .clip(CircleShape)
                                    .background(c.surfaceRaised)
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(if (idx == 2) 0.38f else 0.85f)
                                    .height(7.dp)
                                    .clip(CircleShape)
                                    .background(c.surfaceMuted)
                            )
                        }
                    }
                }
            }
        }

        // Floating Call Pill Overlay inside the mockup (mirrors real CallOverlayController dark charcoal pill)
        val showPill = state.phase == OverlayPreviewPhase.READY ||
            state.phase == OverlayPreviewPhase.INCOMING ||
            state.phase == OverlayPreviewPhase.ACTIVE
        var dragOffsetY by remember(state.phase) { mutableFloatStateOf(0f) }
        val animatedDragY by animateFloatAsState(
            targetValue = dragOffsetY,
            animationSpec = AppMotion.stateSpec(),
            label = "mockup_pill_drag_y"
        )

        AnimatedVisibility(
            visible = showPill,
            enter = if (reducedMotion) {
                fadeIn(animationSpec = AppMotion.stateSpec())
            } else {
                slideInVertically(animationSpec = AppMotion.layoutSpec(), initialOffsetY = { -it }) +
                    fadeIn(animationSpec = AppMotion.stateSpec())
            },
            exit = if (reducedMotion) {
                fadeOut(animationSpec = AppMotion.stateSpec())
            } else {
                slideOutVertically(animationSpec = AppMotion.stateSpec(), targetOffsetY = { -it }) +
                    fadeOut(animationSpec = AppMotion.stateSpec())
            },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 28.dp, start = AppSpacing.s100, end = AppSpacing.s100)
        ) {
            MockupFloatingCallPill(
                state = state,
                reducedMotion = reducedMotion,
                modifier = Modifier
                    .graphicsLayer { translationY = animatedDragY }
                    .pointerInput(state.phase) {
                        if (state.phase == OverlayPreviewPhase.INCOMING || state.phase == OverlayPreviewPhase.ACTIVE) {
                            detectVerticalDragGestures(
                                onDragEnd = {
                                    if (dragOffsetY < -44f) {
                                        dragOffsetY = 0f
                                        onSwipeUp()
                                    } else {
                                        dragOffsetY = 0f
                                    }
                                },
                                onDragCancel = { dragOffsetY = 0f },
                                onVerticalDrag = { _, dragAmount ->
                                    val next = (dragOffsetY + dragAmount).coerceIn(-120f, 12f)
                                    dragOffsetY = next
                                }
                            )
                        }
                    },
                onAnswer = onAnswer,
                onDeclineOrHangup = onDeclineOrHangup,
                onToggleSpeaker = onToggleSpeaker,
                onExpandFullScreen = {
                    if (state.phase == OverlayPreviewPhase.READY) {
                        onStartTestLive()
                    } else {
                        onExpandFullScreen()
                    }
                }
            )
        }

        // Full-screen expanded preview overlay inside the mockup frame
        AnimatedVisibility(
            visible = state.phase == OverlayPreviewPhase.EXPANDED,
            enter = AppMotion.subtlePopupEnter(reducedMotion),
            exit = AppMotion.subtlePopupExit(reducedMotion),
            modifier = Modifier.fillMaxSize()
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("floating_overlay_mockup_expanded"),
                color = Color(0xFF1A1D1B)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(AppSpacing.s200),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color(0xFF2B302D)
                        ) {
                            Text(
                                text = stringResource(R.string.floating_overlay_preview_expanded_title),
                                style = t.caption4,
                                color = Color(0xFFECEEEB),
                                modifier = Modifier.padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s50)
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = c.mintSoft,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable(onClick = onMinimizeToPill)
                                .testTag("floating_overlay_mockup_minimize_button")
                        ) {
                            Text(
                                text = stringResource(R.string.floating_overlay_preview_minimize),
                                style = t.caption3,
                                color = c.mintOnSoft,
                                modifier = Modifier.padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s50)
                            )
                        }
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(c.mint.copy(alpha = 0.22f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "SR",
                                style = t.heading6,
                                color = c.mint
                            )
                        }
                        Spacer(modifier = Modifier.height(AppSpacing.s75))
                        Text(
                            text = "Sarah Rahman",
                            style = t.body1,
                            color = Color(0xFFECEEEB)
                        )
                        Text(
                            text = "Line 1 • ${state.formattedTimer()}",
                            style = t.monoCaption,
                            color = Color(0xFFA5ABA8)
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s200),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(if (state.speakerOn) c.mint else Color(0xFF313131))
                                .clickable(onClick = onToggleSpeaker),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = PhosphorIcons.SpeakerHigh,
                                contentDescription = stringResource(R.string.action_speaker),
                                tint = if (state.speakerOn) c.onAccent else Color(0xFFECEEEB),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFE54835))
                                .clickable(onClick = onDeclineOrHangup),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = PhosphorIcons.PhoneDisconnect,
                                contentDescription = stringResource(R.string.action_end_call),
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }

        // Bottom status chip inside mockup explaining current interactive state
        AnimatedContent(
            targetState = state.phase,
            transitionSpec = {
                fadeIn(animationSpec = AppMotion.stateSpec()) togetherWith fadeOut(animationSpec = AppMotion.stateSpec())
            },
            label = "mockup_bottom_hint",
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s100)
        ) { phase ->
            when (phase) {
                OverlayPreviewPhase.READY -> {
                    MockupHintPill(
                        text = stringResource(R.string.floating_overlay_preview_idle_hint),
                        actionLabel = null,
                        onAction = null
                    )
                }
                OverlayPreviewPhase.SWIPED_AWAY -> {
                    MockupHintPill(
                        text = stringResource(R.string.floating_overlay_preview_swiped_hint),
                        actionLabel = stringResource(R.string.floating_overlay_preview_restore),
                        onAction = onRestoreFromSwipe
                    )
                }
                OverlayPreviewPhase.ENDED -> {
                    MockupHintPill(
                        text = stringResource(R.string.floating_overlay_preview_ended_hint),
                        actionLabel = stringResource(R.string.floating_overlay_test_live),
                        onAction = onStartTestLive
                    )
                }
                OverlayPreviewPhase.INCOMING -> {
                    MockupHintPill(
                        text = "Incoming demo • Tap green to answer or swipe pill up",
                        actionLabel = null,
                        onAction = null
                    )
                }
                OverlayPreviewPhase.ACTIVE -> {
                    MockupHintPill(
                        text = "Active call demo • Tap caller to expand or toggle speaker",
                        actionLabel = null,
                        onAction = null
                    )
                }
                OverlayPreviewPhase.EXPANDED -> {
                    Spacer(modifier = Modifier.height(0.dp))
                }
            }
        }
    }
}

@Composable
private fun MockupFloatingCallPill(
    state: OverlayPreviewState,
    reducedMotion: Boolean,
    onAnswer: () -> Unit,
    onDeclineOrHangup: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onExpandFullScreen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val isIncoming = state.phase == OverlayPreviewPhase.INCOMING || state.phase == OverlayPreviewPhase.READY

    val pulseTransition = rememberInfiniteTransition(label = "mockup_answer_pulse")
    val answerScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (!reducedMotion && state.phase == OverlayPreviewPhase.INCOMING) 1.07f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 720, easing = AppMotion.GentleDecelerate),
            repeatMode = RepeatMode.Reverse
        ),
        label = "mockup_answer_scale"
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("floating_overlay_mockup_pill"),
        shape = RoundedCornerShape(AppRadius.xxl),
        color = Color(0xFF272727),
        border = BorderStroke(1.dp, Color(0xFF3A3A3A)),
        shadowElevation = 4.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s75),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left: Red Decline / Hangup button
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFE54835))
                        .pressScale()
                        .clickable {
                            if (state.phase != OverlayPreviewPhase.READY) onDeclineOrHangup()
                        }
                        .testTag("mockup_overlay_decline_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = PhosphorIcons.PhoneDisconnect,
                        contentDescription = stringResource(R.string.action_end_call),
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }

                // Center: Caller info + Slot badge + Live Timer
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(AppRadius.md))
                        .clickable(onClick = onExpandFullScreen)
                        .padding(horizontal = AppSpacing.s75, vertical = 2.dp)
                        .testTag("mockup_overlay_caller_area"),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Sarah Rahman",
                        style = t.body2,
                        color = Color(0xFFECEEEB),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s50)
                    ) {
                        Box(
                            modifier = Modifier
                                .border(1.dp, Color(0xFF7B817E), RoundedCornerShape(4.dp))
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = "1",
                                style = t.monoCaption,
                                color = Color(0xFFECEEEB)
                            )
                        }
                        Text(
                            text = when (state.phase) {
                                OverlayPreviewPhase.ACTIVE -> state.formattedTimer()
                                OverlayPreviewPhase.INCOMING -> "Incoming SIP call"
                                else -> "Preview • Line 1"
                            },
                            style = t.monoCaption,
                            color = Color(0xFFA5ABA8),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Right: Answer (green pulsing) when incoming, Speaker toggle when active
                if (isIncoming) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .graphicsLayer {
                                scaleX = answerScale
                                scaleY = answerScale
                            }
                            .clip(CircleShape)
                            .background(Color(0xFF2CE094))
                            .pressScale()
                            .clickable(onClick = onAnswer)
                            .testTag("mockup_overlay_answer_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = PhosphorIcons.PhoneFilled,
                            contentDescription = stringResource(R.string.action_answer),
                            tint = Color(0xFF10241A),
                            modifier = Modifier.size(19.dp)
                        )
                    }
                } else {
                    val speakerBg by animateColorAsState(
                        targetValue = if (state.speakerOn) c.mint else Color(0xFF3A3A3A),
                        animationSpec = AppMotion.stateSpec(),
                        label = "mockup_speaker_bg"
                    )
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(speakerBg)
                            .pressScale()
                            .clickable(onClick = onToggleSpeaker)
                            .testTag("mockup_overlay_speaker_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = PhosphorIcons.SpeakerHigh,
                            contentDescription = stringResource(R.string.action_speaker),
                            tint = if (state.speakerOn) c.onAccent else Color(0xFFECEEEB),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(AppSpacing.s50))

            // Subtle swipe-up handle bar matching CallOverlayController
            Box(
                modifier = Modifier
                    .width(34.dp)
                    .height(3.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF6B706D))
            )
        }
    }
}

@Composable
private fun MockupHintPill(
    text: String,
    actionLabel: String?,
    onAction: (() -> Unit)?
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    Surface(
        shape = RoundedCornerShape(AppRadius.lg),
        color = c.surface.copy(alpha = 0.95f),
        border = BorderStroke(1.dp, c.outline)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s75),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
        ) {
            Text(
                text = text,
                style = t.caption5,
                color = c.inkSecondary,
                modifier = Modifier.weight(1f, fill = actionLabel != null),
                textAlign = if (actionLabel == null) TextAlign.Center else TextAlign.Start
            )
            if (actionLabel != null && onAction != null) {
                Surface(
                    shape = CircleShape,
                    color = c.mintSoft,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(onClick = onAction)
                        .testTag("mockup_hint_action_button")
                ) {
                    Text(
                        text = actionLabel,
                        style = t.caption3,
                        color = c.mintOnSoft,
                        modifier = Modifier.padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s50)
                    )
                }
            }
        }
    }
}
