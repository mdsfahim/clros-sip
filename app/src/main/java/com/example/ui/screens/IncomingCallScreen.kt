package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.shadow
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.sip.CallUiState
import com.example.ui.theme.LocalAppDisplayMetrics
import com.example.ui.theme.PlusJakartaSansFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val IncomingBgColor = Color(0xFFF5F5F5)
private val IncomingAvatarBg = Color(0xFFCCCCCC)
private val IncomingPrimaryText = Color(0xFF111111)
private val IncomingSecondaryText = Color(0xFF666666)
private val IncomingSimBadgeColor = Color(0xFF444444)
private val IncomingChevronColor = Color(0xFF666666)
private val IncomingDeclineBorder = Color(0xFFCCCCCC)
private val IncomingDeclineRed = Color(0xFFD93025)
private val IncomingReceiveGreen = Color(0xFF1E8E3E)
private val IncomingLabelColor = Color(0xFF222222)

/**
 * Full-screen minimalist light Incoming Call screen matching the HTML specification.
 * Shown automatically when an incoming call arrives on a locked / screen-off device, or when
 * the user taps the floating call overlay pill while unlocked.
 *
 * Both Decline and Receive require an upward swipe gesture (releasing past the threshold or a
 * fast upward flick) with subtle scale lift and chevron fade while dragging. The idle vertical
 * bounce animation runs exclusively on the green Receive button.
 */
@Composable
fun IncomingCallScreen(
    state: CallUiState,
    onSwipeReceive: () -> Unit,
    onSwipeDecline: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showSwipeHint by remember { mutableStateOf(false) }
    val metrics = LocalAppDisplayMetrics.current

    LaunchedEffect(showSwipeHint) {
        if (showSwipeHint) {
            delay(1800L)
            showSwipeHint = false
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(IncomingBgColor)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 430.dp)
                .padding(
                    top = if (metrics.isShortViewport) 28.dp else 48.dp,
                    bottom = if (metrics.isShortViewport) 28.dp else 48.dp
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Caller Header (Avatar + Caller Name/Number + SIM/SIP Slot Badge)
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
                        .background(IncomingAvatarBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Person,
                        contentDescription = "Caller avatar",
                        tint = Color.White,
                        modifier = Modifier
                            .size(metrics.callAvatarSize * 0.69f)
                            .offset(y = 8.dp)
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                Text(
                    text = state.title,
                    fontFamily = PlusJakartaSansFamily,
                    fontSize = 23.5.sp,
                    lineHeight = 30.sp,
                    fontWeight = FontWeight.Normal,
                    color = IncomingPrimaryText,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("incoming_caller_title")
                )

                if (state.displayName.isNotBlank() && state.remoteNumber.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = state.remoteNumber,
                        fontFamily = PlusJakartaSansFamily,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Normal,
                        color = IncomingSecondaryText,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Outlined SIM / SIP Slot Badge (16dp x 20dp, 1.5dp #444444 border)
                Box(
                    modifier = Modifier
                        .width(16.dp)
                        .height(20.dp)
                        .border(
                            width = 1.5.dp,
                            color = IncomingSimBadgeColor,
                            shape = RoundedCornerShape(2.dp)
                        )
                        .testTag("incoming_slot_badge"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "${state.accountSlot.coerceIn(1, 3)}",
                        fontSize = 10.sp,
                        lineHeight = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = IncomingSimBadgeColor
                    )
                }
            }

            // Transient helper feedback if the user taps or releases short without swiping up
            AnimatedVisibility(
                visible = showSwipeHint,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(260))
            ) {
                Text(
                    text = "Swipe up to decline or receive",
                    style = MaterialTheme.typography.bodySmall,
                    color = IncomingSecondaryText,
                    textAlign = TextAlign.Center
                )
            }

            // Bottom Two-Column Swipe-Up Controls
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (metrics.screenWidthDp <= 360) 24.dp else 44.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                // Decline (Swipe Up Only — NO bounce animation)
                SwipeUpCallActionButton(
                    icon = Icons.Rounded.CallEnd,
                    label = stringResource(R.string.action_decline),
                    buttonSize = 68.dp,
                    iconSize = 28.dp,
                    containerColor = Color.White,
                    borderColor = IncomingDeclineBorder,
                    iconTint = IncomingDeclineRed,
                    enableBounceAnimation = false,
                    testTag = "incoming_swipe_decline_button",
                    onSwipeUpCommitted = onSwipeDecline,
                    onTapWithoutSwipe = { showSwipeHint = true }
                )

                // Receive (Swipe Up Only — Idle Bounce-Up Animation Applied Exclusively Here)
                SwipeUpCallActionButton(
                    icon = Icons.Rounded.Call,
                    label = stringResource(R.string.action_receive),
                    buttonSize = 72.dp,
                    iconSize = 30.dp,
                    containerColor = IncomingReceiveGreen,
                    borderColor = null,
                    iconTint = Color.White,
                    enableBounceAnimation = true,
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
    enableBounceAnimation: Boolean,
    testTag: String,
    onSwipeUpCommitted: () -> Unit,
    onTapWithoutSwipe: () -> Unit
) {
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

    // Continuous bounceUp animation (0dp -> -6dp, 1.5s ease-in-out infinite) ONLY on Receive button
    val bounceOffsetPx = if (enableBounceAnimation) {
        val bounceTransition = rememberInfiniteTransition(label = "receive_bounce_up")
        val bounceDp by bounceTransition.animateFloat(
            initialValue = 0f,
            targetValue = -6f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 750, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "receive_bounce_dp"
        )
        if (isDragging || hasCommitted) 0f else with(density) { bounceDp.dp.toPx() }
    } else {
        0f
    }

    val dragProgress = ((-dragOffsetPx.value) / commitThresholdPx).coerceIn(0f, 1f)
    val dragScale = 1f + (0.08f * dragProgress)
    val chevronAlpha = (1f - (dragProgress * 0.85f)).coerceIn(0.15f, 1f)

    Column(
        modifier = Modifier.widthIn(min = 92.dp, max = 128.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Two stacked upward chevrons (^ ^) fading smoothly as the user drags upward
        Column(
            modifier = Modifier
                .padding(bottom = 14.dp)
                .alpha(chevronAlpha),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            UpwardChevron(color = IncomingChevronColor)
            UpwardChevron(color = IncomingChevronColor)
        }

        // Stationary gesture capture box (never moves while dragging -> zero coordinate jitter)
        Box(
            modifier = Modifier
                .size(buttonSize + 12.dp)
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
                                    animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing)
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
            // GPU-accelerated translating & scaling visual button inside the stationary hitbox
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        translationY = dragOffsetPx.value + bounceOffsetPx
                        scaleX = dragScale
                        scaleY = dragScale
                    }
                    .size(buttonSize)
                    .shadow(
                        elevation = when {
                            crossedThreshold -> 12.dp
                            isDragging -> 8.dp
                            borderColor == null -> 4.dp
                            else -> 1.dp
                        },
                        shape = CircleShape,
                        clip = false
                    )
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

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = label,
            fontSize = 13.5.sp,
            lineHeight = 17.sp,
            color = IncomingLabelColor,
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
