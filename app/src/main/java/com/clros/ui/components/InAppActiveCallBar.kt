package com.clros.ui.components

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.offset
import com.clros.R
import com.clros.sip.CallOverlayController
import com.clros.sip.CallPhase
import com.clros.sip.CallUiState
import com.clros.ui.screens.CallPulseIndicator
import com.clros.ui.theme.AppMotion
import com.clros.ui.theme.AppSpacing
import com.clros.ui.theme.CallPulseMotionStyle
import com.clros.ui.theme.LocalAppColors
import com.clros.ui.theme.LocalAppTextStyles
import com.clros.ui.theme.PhosphorIcons
import com.clros.ui.theme.ResolvedCallPulseEffect
import com.clros.ui.theme.pressScale

/**
 * Persistent in-app Return to Call bar displayed cleanly at the top of the app whenever any SIM or
 * SIP call is active. Sits below the system status bar on the app's background so Light/Dark status
 * bar icons always remain crisp, while rendering a high-contrast emerald live-call pill with caller
 * info, ticking timer, tap-to-return action, and quick End / Answer controls.
 */
@Composable
fun InAppActiveCallBar(
    callState: CallUiState,
    onReturnToCall: () -> Unit,
    onAnswer: () -> Unit,
    onHangup: () -> Unit,
    modifier: Modifier = Modifier,
    pulseStyle: CallPulseMotionStyle = CallPulseMotionStyle.ADAPTIVE
) {
    if (!callState.isActive) return

    val context = LocalContext.current
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val reducedMotion = androidx.compose.runtime.remember(context) { AppMotion.isReducedMotion(context) }

    val isIncoming = callState.phase == CallPhase.INCOMING_RINGING
    val isOnHold = callState.phase == CallPhase.ON_HOLD
    val barColor = when {
        isOnHold -> Color(0xFFB45309)
        isIncoming -> Color(0xFF047857)
        else -> Color(0xFF0E8A5F)
    }
    val pulseDotColor = if (isOnHold) Color(0xFFFDE68A) else Color(0xFFA7F3D0)
    val resolvedEffect = pulseStyle.resolveEffect(callState.phase, reducedMotion)
    val badgeScale = if (resolvedEffect == ResolvedCallPulseEffect.RIPPLE || resolvedEffect == ResolvedCallPulseEffect.BEACON) {
        val transition = rememberInfiniteTransition(label = "in_app_call_badge_${resolvedEffect.name}")
        val animated by transition.animateFloat(
            initialValue = 1f,
            targetValue = if (resolvedEffect == ResolvedCallPulseEffect.RIPPLE) 1.05f else 1.035f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = resolvedEffect.cycleDurationMs / 2),
                repeatMode = RepeatMode.Reverse
            ),
            label = "in_app_call_badge_scale"
        )
        animated
    } else {
        1f
    }

    val slotBadge = CallOverlayController.formatSlotBadge(callState)
    val subtitleText = when (callState.phase) {
        CallPhase.INCOMING_RINGING -> stringResource(R.string.return_to_call_bar_incoming_hint)
        CallPhase.OUTGOING_CALLING -> if (CallOverlayController.isOutgoingRinging(callState)) {
            stringResource(R.string.return_to_call_bar_ringing_hint)
        } else {
            stringResource(R.string.return_to_call_bar_calling_hint)
        }
        CallPhase.ON_HOLD -> "${callState.formattedDuration()} • ${stringResource(R.string.return_to_call_bar_hold_hint)}"
        CallPhase.CONNECTED -> "${callState.formattedDuration()} • ${stringResource(R.string.return_to_call_bar_tap_hint)}"
        CallPhase.IDLE -> ""
    }
    val returnContentDesc = "${callState.title}, $subtitleText"

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(c.background)
            .statusBarsPadding()
            .padding(horizontal = AppSpacing.s200, vertical = AppSpacing.s75)
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = barColor,
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
            shadowElevation = 3.dp,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .semantics { contentDescription = returnContentDesc }
                .clickable(role = Role.Button, onClick = onReturnToCall)
                .testTag("in_app_return_to_call_bar")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier.size(36.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .graphicsLayer {
                                scaleX = badgeScale
                                scaleY = badgeScale
                            }
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = PhosphorIcons.Phone,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    CallPulseIndicator(
                        phase = callState.phase,
                        pulseStyle = pulseStyle,
                        color = pulseDotColor,
                        dotSize = 7.dp,
                        reducedMotion = reducedMotion,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 4.dp, y = (-4).dp)
                            .testTag("in_app_call_bar_pulse_indicator")
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = callState.title,
                            style = t.body4,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.2f)
                        ) {
                            Text(
                                text = slotBadge,
                                style = t.monoCaption,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    }

                    Text(
                        text = subtitleText,
                        style = t.monoCaption,
                        color = Color.White.copy(alpha = 0.92f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(6.dp))

                if (isIncoming) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            onClick = onHangup,
                            shape = CircleShape,
                            color = Color(0xFFDC2626),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(38.dp)
                                .pressScale()
                                .testTag("in_app_call_bar_decline_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = PhosphorIcons.PhoneDisconnect,
                                    contentDescription = stringResource(R.string.action_decline),
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Surface(
                            onClick = onAnswer,
                            shape = CircleShape,
                            color = Color.White,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(38.dp)
                                .pressScale()
                                .testTag("in_app_call_bar_answer_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = PhosphorIcons.Phone,
                                    contentDescription = stringResource(R.string.action_answer),
                                    tint = Color(0xFF047857),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                } else {
                    Surface(
                        onClick = onHangup,
                        shape = CircleShape,
                        color = Color(0xFFDC2626),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(38.dp)
                            .pressScale()
                            .testTag("in_app_call_bar_end_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = PhosphorIcons.PhoneDisconnect,
                                contentDescription = stringResource(R.string.action_end_call),
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
