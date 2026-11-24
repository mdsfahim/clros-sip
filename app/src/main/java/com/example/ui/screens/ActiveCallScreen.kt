package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.sip.CallPhase
import com.example.sip.CallUiState
import com.example.sip.SIP_DEFAULT_DOMAIN
import com.example.ui.theme.ActiveCallBrownDeep
import com.example.ui.theme.ActiveCallBrownMid
import com.example.ui.theme.ActiveCallBrownTop
import com.example.ui.theme.ActiveCallControlBorder
import com.example.ui.theme.ActiveCallControlGlass
import com.example.ui.theme.BrandMint
import com.example.ui.theme.CallHangupRed
import com.example.ui.theme.FloatingCallPillAudioIdle
import com.example.ui.theme.FloatingCallPillBg
import com.example.ui.theme.PlusJakartaSansFamily

private val InCallDtmfRows = listOf(
    listOf('1', '2', '3'),
    listOf('4', '5', '6'),
    listOf('7', '8', '9'),
    listOf('*', '0', '#')
)

/**
 * Full-screen Active Call UI with rich warm brown backdrop (#482610) and high-contrast pure white
 * iconography and labels so every control remains unmistakable.
 */
@Composable
fun ActiveCallScreen(
    state: CallUiState,
    onToggleMute: () -> Unit,
    onToggleHold: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onToggleKeypad: () -> Unit,
    onToggleRecording: () -> Unit,
    onSendDtmf: (Char) -> Unit,
    onMinimize: () -> Unit,
    onAnswer: () -> Unit,
    onHangup: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        ActiveCallBrownTop,
                        ActiveCallBrownMid,
                        ActiveCallBrownDeep
                    ),
                    center = Offset(500f, 340f),
                    radius = 1500f
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 520.dp)
                .padding(horizontal = 24.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Bar: Minimize Chevron + HD VoIP Badge + Recording Indicator
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = onMinimize,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("active_call_minimize_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Minimize call",
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.12f)
                ) {
                    Text(
                        text = "HD VOICE • $SIP_DEFAULT_DOMAIN",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.88f),
                        letterSpacing = 1.sp,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }

                Box(
                    modifier = Modifier.size(48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (state.isRecording) {
                        Surface(
                            shape = CircleShape,
                            color = CallHangupRed.copy(alpha = 0.9f)
                        ) {
                            Text(
                                text = "REC",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }

            // Caller Identity & Live Status/Timer
            Column(
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(96.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFD8D8DA)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Person,
                        contentDescription = "Caller avatar",
                        tint = Color.White,
                        modifier = Modifier.size(64.dp)
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                Text(
                    text = state.title,
                    fontFamily = PlusJakartaSansFamily,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("active_call_title")
                )

                if (state.displayName.isNotBlank() && state.remoteNumber.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = state.remoteNumber,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.78f)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                val statusText = when (state.phase) {
                    CallPhase.OUTGOING_CALLING -> state.statusDetail.ifBlank { "Calling…" }
                    CallPhase.INCOMING_RINGING -> "Incoming call…"
                    CallPhase.ON_HOLD -> "On Hold • ${state.formattedDuration()}"
                    CallPhase.CONNECTED -> state.formattedDuration()
                    CallPhase.IDLE -> ""
                }

                Text(
                    text = statusText,
                    fontFamily = PlusJakartaSansFamily,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White,
                    letterSpacing = 0.8.sp,
                    modifier = Modifier.testTag("active_call_status_timer")
                )
            }

            val isIncomingRinging = state.phase == CallPhase.INCOMING_RINGING

            // Center Controls Grid OR In-Call DTMF Keypad (hidden while still ringing incoming)
            if (isIncomingRinging) {
                Text(
                    text = "Swipe or tap Answer to accept this Bangla Call SIP call",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.72f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 24.dp)
                )
            } else {
                AnimatedContent(
                    targetState = state.isKeypadVisible,
                    label = "call_controls_or_keypad"
                ) { showKeypad ->
                    if (showKeypad) {
                        InCallDtmfPad(
                            dtmfEntered = state.dtmfEntered,
                            onDigitPress = onSendDtmf
                        )
                    } else {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(24.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                CallControlTile(
                                    icon = Icons.Rounded.MicOff,
                                    label = stringResource(R.string.action_mute),
                                    active = state.isMuted,
                                    onClick = onToggleMute,
                                    testTag = "call_mute_button"
                                )
                                CallControlTile(
                                    icon = if (state.isOnHold) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                    label = if (state.isOnHold) "Resume" else stringResource(R.string.action_hold),
                                    active = state.isOnHold,
                                    onClick = onToggleHold,
                                    testTag = "call_hold_button"
                                )
                                CallControlTile(
                                    icon = Icons.Rounded.FiberManualRecord,
                                    label = if (state.isRecording) {
                                        stringResource(R.string.action_recording)
                                    } else {
                                        stringResource(R.string.action_record)
                                    },
                                    active = state.isRecording,
                                    activeTintOverride = CallHangupRed,
                                    onClick = onToggleRecording,
                                    testTag = "call_record_button"
                                )
                            }
                        }
                    }
                }
            }

            // Bottom Action Bar: Decline / Answer (Incoming) OR Speaker | End Call | Keypad (Active)
            if (isIncomingRinging) {
                val pulseTransition = rememberInfiniteTransition(label = "incoming_answer_pulse")
                val pulseScale by pulseTransition.animateFloat(
                    initialValue = 1f,
                    targetValue = 1.09f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 800),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "incoming_pulse_scale"
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 24.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .shadow(14.dp, CircleShape, ambientColor = CallHangupRed, spotColor = CallHangupRed)
                                .clip(CircleShape)
                                .background(CallHangupRed)
                                .clickable(onClick = onHangup)
                                .testTag("incoming_call_decline_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CallEnd,
                                contentDescription = stringResource(R.string.action_decline),
                                tint = Color.White,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.action_decline),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White
                        )
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .scale(pulseScale)
                                .shadow(14.dp, CircleShape, ambientColor = BrandMint, spotColor = BrandMint)
                                .clip(CircleShape)
                                .background(BrandMint)
                                .clickable(onClick = onAnswer)
                                .testTag("incoming_call_answer_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Call,
                                contentDescription = stringResource(R.string.action_answer),
                                tint = Color.White,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.action_answer),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CallControlTile(
                        icon = Icons.AutoMirrored.Rounded.VolumeUp,
                        label = stringResource(R.string.action_speaker),
                        active = state.isSpeakerOn,
                        onClick = onToggleSpeaker,
                        testTag = "call_speaker_button"
                    )

                    // Prominent Red Circular End Call Button
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .shadow(14.dp, CircleShape, ambientColor = CallHangupRed, spotColor = CallHangupRed)
                                .clip(CircleShape)
                                .background(CallHangupRed)
                                .clickable(onClick = onHangup)
                                .testTag("call_end_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CallEnd,
                                contentDescription = stringResource(R.string.action_end_call),
                                tint = Color.White,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.action_end_call),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White
                        )
                    }

                    CallControlTile(
                        icon = Icons.Rounded.Dialpad,
                        label = stringResource(R.string.action_keypad),
                        active = state.isKeypadVisible,
                        onClick = onToggleKeypad,
                        testTag = "call_keypad_button"
                    )
                }
            }
        }
    }
}

@Composable
private fun CallControlTile(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    testTag: String,
    activeTintOverride: Color? = null
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(88.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp)
            .testTag(testTag)
    ) {
        Box(
            modifier = Modifier
                .size(60.dp)
                .clip(CircleShape)
                .background(if (active) Color.White else ActiveCallControlGlass)
                .border(
                    width = 1.dp,
                    color = if (active) Color.White else ActiveCallControlBorder,
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = when {
                    active && activeTintOverride != null -> activeTintOverride
                    active -> ActiveCallBrownMid
                    else -> Color.White
                },
                modifier = Modifier.size(26.dp)
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = Color.White,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun InCallDtmfPad(
    dtmfEntered: String,
    onDigitPress: (Char) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = Color.Black.copy(alpha = 0.34f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = dtmfEntered.ifBlank { "Tap digits to send DTMF" },
                style = MaterialTheme.typography.titleMedium,
                color = if (dtmfEntered.isBlank()) Color.White.copy(alpha = 0.55f) else Color.White,
                letterSpacing = 2.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .padding(bottom = 8.dp)
                    .testTag("in_call_dtmf_display")
            )

            InCallDtmfRows.forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    row.forEach { digit ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .padding(3.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color.White.copy(alpha = 0.08f))
                                .clickable { onDigitPress(digit) }
                                .testTag("in_call_dtmf_$digit"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = digit.toString(),
                                fontFamily = PlusJakartaSansFamily,
                                fontSize = 21.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Minimizable dark floating call pill (#363636) shown at the top of the screen during minimized
 * active calls or incoming ringing calls.
 */
@Composable
fun FloatingCallPill(
    state: CallUiState,
    onExpand: () -> Unit,
    onAnswer: () -> Unit,
    onHangup: () -> Unit,
    onToggleSpeaker: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isIncomingRinging = state.phase == CallPhase.INCOMING_RINGING
    val pulseTransition = rememberInfiniteTransition(label = "answer_pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 520.dp)
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .shadow(16.dp, RoundedCornerShape(30.dp))
            .testTag("floating_call_pill"),
        shape = RoundedCornerShape(30.dp),
        color = FloatingCallPillBg
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Left: Red End / Decline Button
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(CallHangupRed)
                    .clickable(onClick = onHangup)
                    .testTag("floating_pill_end_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.CallEnd,
                    contentDescription = if (isIncomingRinging) "Decline call" else "End call",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }

            // Center: Tappable Caller Info + Timer (expands to full-screen call)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(enabled = !isIncomingRinging, onClick = onExpand)
                    .padding(horizontal = 12.dp, vertical = 4.dp)
                    .testTag("floating_pill_expand_area"),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = state.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = when (state.phase) {
                        CallPhase.INCOMING_RINGING -> "Incoming Bangla Call"
                        CallPhase.OUTGOING_CALLING -> "Calling… • Tap to expand"
                        CallPhase.ON_HOLD -> "On Hold • ${state.formattedDuration()}"
                        CallPhase.CONNECTED -> "${state.formattedDuration()} • Tap to expand"
                        CallPhase.IDLE -> ""
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFBDBDC4),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Right: Pulsing Green Answer Button (Incoming) OR Audio/Speaker Toggle (Active)
            if (isIncomingRinging) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .scale(pulseScale)
                        .clip(CircleShape)
                        .background(BrandMint)
                        .clickable(onClick = onAnswer)
                        .testTag("floating_pill_answer_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Call,
                        contentDescription = "Answer call",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(if (state.isSpeakerOn) BrandMint else FloatingCallPillAudioIdle)
                        .clickable(onClick = onToggleSpeaker)
                        .testTag("floating_pill_speaker_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = "Toggle speaker",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}
