package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.sip.CallUiState
import com.example.ui.theme.AppMotion
import com.example.ui.theme.AppRadius
import com.example.ui.theme.AppSpacing
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.LocalAppDisplayMetrics
import com.example.ui.theme.LocalAppTextStyles
import com.example.ui.theme.PhosphorIcons
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Full screen minimalist Incoming Call screen adapting automatically to system Light and Dark themes.
 * Both Decline and Receive require an upward swipe gesture (releasing past the threshold or a fast
 * upward flick) with subtle scale lift and chevron fade while dragging. The idle vertical bounce
 * runs exclusively on the mint Receive button and respects reduced motion.
 */
@Composable
fun IncomingCallScreen(
    state: CallUiState,
    onSwipeReceive: () -> Unit,
    onSwipeDecline: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val metrics = LocalAppDisplayMetrics.current
    val reducedMotion = remember(context) { AppMotion.isReducedMotion(context) }
    var showSwipeHint by remember { mutableStateOf(false) }

    LaunchedEffect(showSwipeHint) {
        if (showSwipeHint) {
            delay(1800L)
            showSwipeHint = false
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
                .widthIn(max = 430.dp)
                .padding(
                    top = if (metrics.isShortViewport) AppSpacing.s400 else AppSpacing.s600,
                    bottom = if (metrics.isShortViewport) AppSpacing.s400 else AppSpacing.s600
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top caller header (avatar + caller name/number + SIM/SIP slot badge)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = metrics.horizontalGutter),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(metrics.callAvatarSize)
                        .clip(CircleShape)
                        .background(c.surfaceRaised)
                        .border(1.dp, c.outline, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = PhosphorIcons.User,
                        contentDescription = "Caller avatar",
                        tint = c.inkSecondary,
                        modifier = Modifier.size(metrics.callAvatarSize * 0.54f)
                    )
                }

                Spacer(modifier = Modifier.height(AppSpacing.s300))

                Text(
                    text = state.title,
                    style = if (state.displayName.isBlank()) t.monoHeading else t.heading5,
                    color = c.inkPrimary,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("incoming_caller_title")
                )

                if (state.displayName.isNotBlank() && state.remoteNumber.isNotBlank()) {
                    Spacer(modifier = Modifier.height(AppSpacing.s50))
                    Text(
                        text = state.remoteNumber,
                        style = t.monoBodySm,
                        color = c.inkSecondary,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.height(AppSpacing.s75))

                // Outlined SIM / SIP slot badge
                Box(
                    modifier = Modifier
                        .width(20.dp)
                        .height(22.dp)
                        .border(
                            width = 1.dp,
                            color = c.outline,
                            shape = RoundedCornerShape(AppRadius.sm)
                        )
                        .testTag("incoming_slot_badge"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "${state.accountSlot.coerceIn(1, 3)}",
                        style = t.monoCaption,
                        color = c.inkSecondary
                    )
                }
            }

            // Transient helper feedback if the user taps or releases short without swiping up
            AnimatedVisibility(
                visible = showSwipeHint,
                enter = fadeIn(AppMotion.stateSpec()),
                exit = fadeOut(AppMotion.stateSpec())
            ) {
                Text(
                    text = "Swipe up to decline or receive",
                    style = t.caption2,
                    color = c.inkSecondary,
                    textAlign = TextAlign.Center
                )
            }

            // Bottom two column swipe up controls
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (metrics.screenWidthDp <= 360) AppSpacing.s300 else AppSpacing.s500),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                // Decline (swipe up only, no bounce animation)
                SwipeUpCallActionButton(
                    icon = PhosphorIcons.PhoneDisconnect,
                    label = stringResource(R.string.action_decline),
                    buttonSize = 68.dp,
                    iconSize = 26.dp,
                    containerColor = c.surface,
                    borderColor = c.outline,
                    iconTint = c.destructive,
                    chevronColor = c.inkTertiary,
                    labelColor = c.inkPrimary,
                    enableBounceAnimation = false,
                    reducedMotion = reducedMotion,
                    testTag = "incoming_swipe_decline_button",
                    onSwipeUpCommitted = onSwipeDecline,
                    onTapWithoutSwipe = { showSwipeHint = true }
                )

                // Receive (swipe up only, subtle idle bounce animation exclusively here)
                SwipeUpCallActionButton(
                    icon = PhosphorIcons.PhoneFilled,
                    label = stringResource(R.string.action_receive),
                    buttonSize = 72.dp,
                    iconSize = 28.dp,
                    containerColor = c.mint,
                    borderColor = null,
                    iconTint = c.onAccent,
                    chevronColor = c.mint,
                    labelColor = c.inkPrimary,
                    enableBounceAnimation = true,
                    reducedMotion = reducedMotion,
                    testTag = "incoming_swipe_receive_button",
                    onSwipeUpCommitted = onSwipeReceive,
                    onTapWithoutSwipe = { showSwipeHint = true }
                )
            }
        }
    }
}

@Composable
private fun SwipeUpCallActionButton(
    icon: ImageVector,
    label: String,
    buttonSize: Dp,
    iconSize: Dp,
    containerColor: Color,
    borderColor: Color?,
    iconTint: Color,
    chevronColor: Color,
    labelColor: Color,
    enableBounceAnimation: Boolean,
    reducedMotion: Boolean,
    testTag: String,
    onSwipeUpCommitted: () -> Unit,
    onTapWithoutSwipe: () -> Unit
) {
    val t = LocalAppTextStyles.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()

    val currentOnCommit by rememberUpdatedState(onSwipeUpCommitted)
    val currentOnTapWithoutSwipe by rememberUpdatedState(onTapWithoutSwipe)

    val maxDragPx = with(density) { 112.dp.toPx() }
    val commitThresholdPx = with(density) { 64.dp.toPx() }
    val minFlickDistancePx = with(density) { 18.dp.toPx() }
    val flickVelocityThresholdPxPerSec = with(density) { 650.dp.toPx() }

    val dragOffsetPx = remember { Animatable(0f) }
    var isDragging by remember { mutableStateOf(false) }
    var crossedThreshold by remember { mutableStateOf(false) }
    var hasCommitted by remember { mutableStateOf(false) }

    // Continuous subtle bounce animation exclusively on Receive button when motion is enabled
    val bounceOffsetPx = if (enableBounceAnimation && !reducedMotion) {
        val bounceTransition = rememberInfiniteTransition(label = "receive_bounce_up")
        val bounceDp by bounceTransition.animateFloat(
            initialValue = 0f,
            targetValue = -6f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 800, easing = AppMotion.EaseOutExpo),
                repeatMode = RepeatMode.Reverse
            ),
            label = "receive_bounce_dp"
        )
        if (isDragging || hasCommitted) 0f else with(density) { bounceDp.dp.toPx() }
    } else {
        0f
    }

    val dragProgress = ((-dragOffsetPx.value) / commitThresholdPx).coerceIn(0f, 1f)
    val dragScale = 1f + (0.06f * dragProgress)
    val chevronAlpha = (1f - (dragProgress * 0.85f)).coerceIn(0.15f, 1f)

    Column(
        modifier = Modifier.widthIn(min = 92.dp, max = 128.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .padding(bottom = AppSpacing.s100)
                .alpha(chevronAlpha),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(AppSpacing.s25)
        ) {
            UpwardChevron(color = chevronColor)
            UpwardChevron(color = chevronColor)
        }

        // Stationary gesture capture box (zero coordinate jitter while dragging)
        Box(
            modifier = Modifier
                .size(buttonSize + AppSpacing.s100)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (hasCommitted) return@awaitEachGesture

                        val velocityTracker = VelocityTracker()
                        velocityTracker.addPosition(down.uptimeMillis, down.position)

                        isDragging = true
                        crossedThreshold = false
                        var totalDragY = 0f
                        var cancelled = false

                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            val change = event.changes.firstOrNull { it.id == down.id }
                                ?: event.changes.firstOrNull()
                                ?: break

                            if (!change.pressed) {
                                velocityTracker.addPosition(change.uptimeMillis, change.position)
                                change.consume()
                                break
                            }

                            if (change.isConsumed) {
                                cancelled = true
                                break
                            }

                            velocityTracker.addPosition(change.uptimeMillis, change.position)
                            val rawDeltaY = change.position.y - down.position.y
                            totalDragY = rawDeltaY.coerceIn(-maxDragPx, 0f)
                            if (rawDeltaY < -4f) {
                                change.consume()
                            }

                            coroutineScope.launch {
                                dragOffsetPx.snapTo(totalDragY)
                            }

                            val nowCrossed = -totalDragY >= commitThresholdPx
                            if (nowCrossed && !crossedThreshold) {
                                crossedThreshold = true
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            } else if (!nowCrossed && crossedThreshold) {
                                crossedThreshold = false
                            }
                        }

                        val velocityY = velocityTracker.calculateVelocity().y
                        val passedDistance = -totalDragY >= commitThresholdPx
                        val passedFastFlick = velocityY <= -flickVelocityThresholdPxPerSec &&
                            -totalDragY >= minFlickDistancePx

                        isDragging = false
                        crossedThreshold = false

                        if (!cancelled && (passedDistance || passedFastFlick) && !hasCommitted) {
                            hasCommitted = true
                            coroutineScope.launch {
                                dragOffsetPx.animateTo(
                                    targetValue = -maxDragPx,
                                    animationSpec = AppMotion.stateSpec()
                                )
                            }
                            currentOnCommit()
                        } else {
                            if (!cancelled) {
                                currentOnTapWithoutSwipe()
                            }
                            coroutineScope.launch {
                                dragOffsetPx.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                        stiffness = Spring.StiffnessMedium
                                    )
                                )
                            }
                        }
                    }
                }
                .testTag(testTag),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        translationY = dragOffsetPx.value + bounceOffsetPx
                        scaleX = dragScale
                        scaleY = dragScale
                    }
                    .size(buttonSize)
                    .clip(CircleShape)
                    .background(containerColor)
                    .then(
                        if (borderColor != null) {
                            Modifier.border(
                                width = if (crossedThreshold) 2.dp else 1.dp,
                                color = if (crossedThreshold) iconTint else borderColor,
                                shape = CircleShape
                            )
                        } else {
                            Modifier
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = "Swipe up to $label",
                    tint = iconTint,
                    modifier = Modifier.size(iconSize)
                )
            }
        }

        Spacer(modifier = Modifier.height(AppSpacing.s75))

        Text(
            text = label,
            style = t.caption1,
            color = labelColor,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun UpwardChevron(color: Color) {
    Canvas(modifier = Modifier.size(width = 15.dp, height = 9.dp)) {
        val strokeWidth = 1.8.dp.toPx()
        val path = Path().apply {
            moveTo(strokeWidth, size.height - strokeWidth)
            lineTo(size.width / 2f, strokeWidth)
            lineTo(size.width - strokeWidth, size.height - strokeWidth)
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(
                width = strokeWidth,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
    }
}
