package com.example.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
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
import com.example.sip.CallNetworkQuality
import com.example.sip.CallPhase
import com.example.sip.CallUiState
import com.example.sip.NetworkQualityTier
import com.example.sip.SIP_DEFAULT_PORT
import com.example.ui.theme.ActiveCallControlBorder
import com.example.ui.theme.ActiveCallControlGlass
import com.example.ui.theme.ActiveCallHoldAmber
import com.example.ui.theme.ActiveCallHoldAmberRing
import com.example.ui.theme.ActiveCallMuteRed
import com.example.ui.theme.ActiveCallMuteRedRing
import com.example.ui.theme.ActiveCallPlainBase
import com.example.ui.theme.ActiveCallPlainCard
import com.example.ui.theme.ActiveCallSheetBg
import com.example.ui.theme.BrandMint
import com.example.ui.theme.CallHangupRed
import com.example.ui.theme.FloatingCallPillAudioIdle
import com.example.ui.theme.FloatingCallPillBg
import com.example.ui.theme.LocalAppDisplayMetrics
import com.example.ui.theme.PlusJakartaSansFamily
import com.example.ui.theme.SignalExcellentGreen
import com.example.ui.theme.SignalFairAmber
import com.example.ui.theme.SignalGoodMint
import com.example.ui.theme.SignalPoorRed
import com.example.ui.theme.avatarColorForName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

private val InCallDtmfRows = listOf(
    listOf('1', '2', '3'),
    listOf('4', '5', '6'),
    listOf('7', '8', '9'),
    listOf('*', '0', '#')
)

private data class ContactVisualData(
    val bitmap: Bitmap? = null,
    val accentColor: Color
)

/**
 * Full-screen Active Call UI with a plain dark slate backdrop (#14161A) accented by a subtle
 * radial glow sampled from the contact's picture, top live Muted/On Hold status pills,
 * tap-to-inspect real-time VoIP signal strength badge, color-coded Mute & Hold controls,
 * speakerphone toggle, and live duration timer.
 */
@OptIn(ExperimentalMaterial3Api::class)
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
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    var showNetworkQualitySheet by remember { mutableStateOf(false) }

    val fallbackAccent = remember(state.title) {
        if (state.displayName.isNotBlank()) avatarColorForName(state.displayName) else Color(0xFF3E6B89)
    }

    val contactVisual by produceState(
        initialValue = ContactVisualData(bitmap = null, accentColor = fallbackAccent),
        key1 = state.photoUri,
        key2 = fallbackAccent
    ) {
        value = loadContactVisual(context, state.photoUri, fallbackAccent)
    }

    val contactAccent = contactVisual.accentColor
    val isIncomingRinging = state.phase == CallPhase.INCOMING_RINGING
    val isHoldAvailable = state.phase == CallPhase.CONNECTED || state.phase == CallPhase.ON_HOLD

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ActiveCallPlainBase)
            .drawBehind {
                // Subtle soft radial gradient tinted from the contact picture over the plain dark surface
                val center = Offset(size.width * 0.5f, size.height * 0.22f)
                val radius = size.maxDimension * 0.62f
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            contactAccent.copy(alpha = 0.28f),
                            contactAccent.copy(alpha = 0.10f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = radius
                    )
                )
            }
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
            // Top Section: Header Bar (Minimize | Line Badge + Live MM:SS Timer Pill | REC) + Muted/Held Pills
            val isOngoingTimerVisible = state.phase == CallPhase.CONNECTED || state.phase == CallPhase.ON_HOLD
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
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

                    // Center Header Pill: Line Badge + Real-Time MM:SS Duration Timer
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.10f),
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (state.isOnHold) ActiveCallHoldAmberRing.copy(alpha = 0.45f)
                                else Color.White.copy(alpha = 0.16f)
                            ),
                            modifier = Modifier.testTag("active_call_header_timer_pill")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 13.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val compactLineTag = when {
                                    state.isSimCall -> "SIM ${state.accountSlot}"
                                    state.accountLabel.isNotBlank() -> {
                                        if (isOngoingTimerVisible) "SIP ${state.accountSlot}"
                                        else "SIP ${state.accountSlot} • ${state.accountLabel}"
                                    }
                                    else -> if (isOngoingTimerVisible) "SIP" else "CLros Sip • UDP"
                                }
                                Text(
                                    text = compactLineTag,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = Color.White.copy(alpha = 0.84f),
                                    letterSpacing = 0.4.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )

                                AnimatedVisibility(
                                    visible = isOngoingTimerVisible,
                                    enter = fadeIn(tween(200)),
                                    exit = fadeOut(tween(150))
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .width(1.dp)
                                                .height(12.dp)
                                                .background(Color.White.copy(alpha = 0.22f))
                                        )
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (state.phase == CallPhase.ON_HOLD) ActiveCallHoldAmber
                                                    else BrandMint
                                                )
                                        )
                                        Text(
                                            text = state.formattedDurationMmSs(),
                                            fontFamily = PlusJakartaSansFamily,
                                            fontSize = 14.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color.White,
                                            letterSpacing = 0.8.sp,
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontFeatureSettings = "tnum"
                                            ),
                                            modifier = Modifier.testTag("active_call_status_timer")
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Box(
                        modifier = Modifier.width(64.dp),
                        contentAlignment = Alignment.CenterEnd
                    ) {
                        if (state.isRecording) {
                            Surface(
                                shape = CircleShape,
                                color = CallHangupRed.copy(alpha = 0.92f)
                            ) {
                                Text(
                                    text = "REC ${state.formattedRecordingDuration()}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 10.sp,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }

                // Live Top Status Pills for Muted (Red) and On Hold (Amber)
                AnimatedVisibility(
                    visible = !isIncomingRinging && (state.isMuted || state.isOnHold),
                    enter = fadeIn(tween(180)) + expandVertically(tween(180)),
                    exit = fadeOut(tween(160)) + shrinkVertically(tween(160))
                ) {
                    Row(
                        modifier = Modifier.padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (state.isMuted) {
                            ActiveStateStatusPill(
                                icon = Icons.Rounded.MicOff,
                                label = stringResource(R.string.status_call_muted),
                                containerColor = ActiveCallMuteRed.copy(alpha = 0.22f),
                                borderColor = ActiveCallMuteRedRing.copy(alpha = 0.65f),
                                contentColor = Color(0xFFFFB4B4),
                                testTag = "active_call_muted_status_pill"
                            )
                        }
                        if (state.isOnHold) {
                            ActiveStateStatusPill(
                                icon = Icons.Rounded.Pause,
                                label = stringResource(R.string.status_call_on_hold),
                                containerColor = ActiveCallHoldAmber.copy(alpha = 0.22f),
                                borderColor = ActiveCallHoldAmberRing.copy(alpha = 0.65f),
                                contentColor = Color(0xFFFDE68A),
                                testTag = "active_call_hold_status_pill"
                            )
                        }
                    }
                }
            }

            // Caller Identity (Contact Picture / Tinted Avatar + Name + Timer + VoIP Signal Quality Badge)
            val displayMetrics = LocalAppDisplayMetrics.current
            Column(
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(displayMetrics.callAvatarSize)
                        .border(2.dp, contactAccent.copy(alpha = 0.55f), CircleShape)
                        .padding(3.dp)
                        .clip(CircleShape)
                        .background(
                            if (contactVisual.bitmap != null) Color.Transparent
                            else if (state.displayName.isNotBlank()) contactAccent.copy(alpha = 0.85f)
                            else Color(0xFF2C313A)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = contactVisual.bitmap
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Caller photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else if (state.displayName.isNotBlank()) {
                        Text(
                            text = state.displayName.trim().first().uppercase(),
                            fontFamily = PlusJakartaSansFamily,
                            fontSize = 38.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Person,
                            contentDescription = "Caller avatar",
                            tint = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(56.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = state.title,
                    fontFamily = PlusJakartaSansFamily,
                    fontSize = 27.sp,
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
                        color = Color.White.copy(alpha = 0.72f)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Call Phase & Audio Route Status Line (elapsed MM:SS timer lives in the top header pill)
                if (isOngoingTimerVisible) {
                    Text(
                        text = buildString {
                            append(if (state.phase == CallPhase.ON_HOLD) "On Hold" else "Connected")
                            append(" • ")
                            append(if (state.isSpeakerOn) "Speakerphone" else "Handset")
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = Color.White.copy(alpha = 0.80f),
                        modifier = Modifier.testTag("active_call_audio_route_label")
                    )
                } else {
                    val statusText = when (state.phase) {
                        CallPhase.OUTGOING_CALLING -> state.statusDetail.ifBlank { "Calling…" }
                        CallPhase.INCOMING_RINGING -> if (state.isSimCall) "Incoming SIM call…" else "Incoming UDP call…"
                        else -> ""
                    }
                    Text(
                        text = statusText,
                        fontFamily = PlusJakartaSansFamily,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White.copy(alpha = 0.9f),
                        letterSpacing = 0.5.sp,
                        modifier = Modifier.testTag("active_call_phase_status")
                    )
                }

                // Real-Time Signal Strength + Quality Badge (Tap to open live VoIP diagnostics)
                if (!isIncomingRinging) {
                    Spacer(modifier = Modifier.height(10.dp))
                    NetworkQualityBadge(
                        quality = state.networkQuality,
                        onClick = { showNetworkQualitySheet = true }
                    )
                }
            }

            // Center Controls Grid OR In-Call DTMF Keypad
            if (isIncomingRinging) {
                Text(
                    text = "Tap Answer to accept or minimize to stay on the floating banner",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.70f),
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
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            // Color-coded Mute Tile (Red when muted)
                            CallControlTile(
                                icon = if (state.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                                label = stringResource(
                                    if (state.isMuted) R.string.action_muted else R.string.action_mute
                                ),
                                active = state.isMuted,
                                activeContainerColor = ActiveCallMuteRed,
                                activeBorderColor = ActiveCallMuteRedRing,
                                activeIconTint = Color.White,
                                activeLabelColor = Color(0xFFFFB4B4),
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onToggleMute()
                                },
                                testTag = "call_mute_button"
                            )

                            // Color-coded Hold / Resume Tile (Amber when held; dimmed while ringing)
                            CallControlTile(
                                icon = if (state.isOnHold) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                label = stringResource(
                                    if (state.isOnHold) R.string.action_resume else R.string.action_hold
                                ),
                                active = state.isOnHold,
                                enabledVisual = isHoldAvailable,
                                activeContainerColor = ActiveCallHoldAmber,
                                activeBorderColor = ActiveCallHoldAmberRing,
                                activeIconTint = Color(0xFF14161A),
                                activeLabelColor = Color(0xFFFDE68A),
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onToggleHold()
                                },
                                testTag = "call_hold_button"
                            )

                            val recordLabel = when {
                                state.isRecording -> state.formattedRecordingDuration()
                                state.recordingStandby -> "Rec Standby"
                                else -> stringResource(R.string.action_record)
                            }
                            CallControlTile(
                                icon = Icons.Rounded.FiberManualRecord,
                                label = recordLabel,
                                active = state.isRecording || state.recordingStandby,
                                activeContainerColor = Color.White,
                                activeBorderColor = Color.White,
                                activeIconTint = CallHangupRed,
                                onClick = onToggleRecording,
                                testTag = "call_record_button"
                            )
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
                        icon = if (state.isSpeakerOn) {
                            Icons.AutoMirrored.Rounded.VolumeUp
                        } else {
                            Icons.AutoMirrored.Rounded.VolumeDown
                        },
                        label = if (state.isSpeakerOn) "Speaker" else "Handset",
                        active = state.isSpeakerOn,
                        onClick = onToggleSpeaker,
                        testTag = "call_speaker_button"
                    )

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

    // Tap-to-Inspect Live VoIP Connection Quality Bottom Sheet
    if (showNetworkQualitySheet) {
        NetworkQualityDetailsSheet(
            quality = state.networkQuality,
            isSimCall = state.isSimCall,
            onDismiss = { showNetworkQualitySheet = false }
        )
    }
}

@Composable
private fun ActiveStateStatusPill(
    icon: ImageVector,
    label: String,
    containerColor: Color,
    borderColor: Color,
    contentColor: Color,
    testTag: String
) {
    Surface(
        shape = CircleShape,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = contentColor
            )
        }
    }
}

private fun signalTierColor(tier: NetworkQualityTier): Color = when (tier) {
    NetworkQualityTier.EXCELLENT -> SignalExcellentGreen
    NetworkQualityTier.GOOD -> SignalGoodMint
    NetworkQualityTier.FAIR -> SignalFairAmber
    NetworkQualityTier.POOR, NetworkQualityTier.DISCONNECTED -> SignalPoorRed
    NetworkQualityTier.MEASURING -> Color(0xFF94A3B8)
}

@Composable
private fun NetworkQualityBadge(
    quality: CallNetworkQuality,
    onClick: () -> Unit
) {
    val tierColor by animateColorAsState(
        targetValue = signalTierColor(quality.tier),
        animationSpec = tween(220),
        label = "signal_tier_color"
    )

    Surface(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .testTag("active_call_network_quality_badge"),
        shape = CircleShape,
        color = Color.White.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, tierColor.copy(alpha = 0.36f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SignalStrengthBars(
                bars = quality.bars,
                activeColor = tierColor,
                isMeasuring = quality.tier == NetworkQualityTier.MEASURING
            )

            val summaryText = buildString {
                append(quality.tier.label)
                if (quality.networkTransport.isNotBlank() &&
                    quality.networkTransport != "Offline" &&
                    quality.networkTransport != "Checking…"
                ) {
                    append(" • ")
                    append(quality.networkTransport)
                }
            }
            Text(
                text = summaryText,
                style = MaterialTheme.typography.labelSmall,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White.copy(alpha = 0.90f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Icon(
                imageVector = Icons.Rounded.Info,
                contentDescription = "Inspect network quality details",
                tint = Color.White.copy(alpha = 0.52f),
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

@Composable
private fun SignalStrengthBars(
    bars: Int,
    activeColor: Color,
    isMeasuring: Boolean,
    barWidth: Dp = 3.5.dp,
    barSpacing: Dp = 2.5.dp,
    maxHeight: Dp = 14.dp
) {
    val pulseTransition = rememberInfiniteTransition(label = "signal_measure_pulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.30f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 700),
            repeatMode = RepeatMode.Reverse
        ),
        label = "signal_pulse_alpha"
    )

    val heights = listOf(
        maxHeight * 0.36f,
        maxHeight * 0.58f,
        maxHeight * 0.80f,
        maxHeight
    )

    Row(
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(barSpacing),
        modifier = Modifier.height(maxHeight)
    ) {
        heights.forEachIndexed { idx, barHeight ->
            val isLit = !isMeasuring && (idx + 1) <= bars
            val barColor by animateColorAsState(
                targetValue = when {
                    isMeasuring -> activeColor.copy(alpha = pulseAlpha)
                    isLit -> activeColor
                    else -> Color.White.copy(alpha = 0.22f)
                },
                animationSpec = tween(200),
                label = "signal_bar_$idx"
            )
            Box(
                modifier = Modifier
                    .width(barWidth)
                    .height(barHeight)
                    .clip(RoundedCornerShape(2.dp))
                    .background(barColor)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NetworkQualityDetailsSheet(
    quality: CallNetworkQuality,
    isSimCall: Boolean,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val tierColor = signalTierColor(quality.tier)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ActiveCallSheetBg,
        contentColor = Color.White,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        modifier = Modifier.testTag("network_quality_details_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 22.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Sheet Header with Live Signal Meter & Quality Rating
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.network_quality_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (isSimCall) "Native cellular voice connection"
                        else stringResource(R.string.network_quality_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.64f)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = tierColor.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, tierColor.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SignalStrengthBars(
                            bars = quality.bars,
                            activeColor = tierColor,
                            isMeasuring = quality.tier == NetworkQualityTier.MEASURING,
                            barWidth = 4.dp,
                            maxHeight = 16.dp
                        )
                        Column {
                            Text(
                                text = quality.tier.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = tierColor
                            )
                            if (quality.mosScore >= 0f) {
                                Text(
                                    text = String.format(Locale.US, "MOS %.1f/5", quality.mosScore),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 10.sp,
                                    color = Color.White.copy(alpha = 0.72f)
                                )
                            }
                        }
                    }
                }
            }

            // 2x2 Real-Time Telemetry Metric Grid (for VoIP SIP calls)
            if (!isSimCall) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TelemetryMetricCard(
                        label = stringResource(R.string.network_metric_latency),
                        value = if (quality.rttMs > 0) "${quality.rttMs} ms" else "—",
                        modifier = Modifier.weight(1f),
                        testTag = "metric_latency_value"
                    )
                    TelemetryMetricCard(
                        label = stringResource(R.string.network_metric_packet_loss),
                        value = String.format(Locale.US, "%.1f%%", quality.packetLossPercent),
                        modifier = Modifier.weight(1f),
                        testTag = "metric_packet_loss_value"
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TelemetryMetricCard(
                        label = stringResource(R.string.network_metric_jitter),
                        value = if (quality.jitterMs > 0) "${quality.jitterMs} ms" else "—",
                        modifier = Modifier.weight(1f),
                        testTag = "metric_jitter_value"
                    )
                    TelemetryMetricCard(
                        label = stringResource(R.string.network_metric_bandwidth),
                        value = if (quality.uploadKbps > 0 || quality.downloadKbps > 0) {
                            "↑${quality.uploadKbps} / ↓${quality.downloadKbps} kbps"
                        } else {
                            "—"
                        },
                        modifier = Modifier.weight(1f),
                        testTag = "metric_bandwidth_value"
                    )
                }
            }

            // Audio Codec & Network Transport Footer Card
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = ActiveCallPlainCard,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.network_metric_codec),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.65f)
                        )
                        Text(
                            text = quality.codecLabel,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            modifier = Modifier.testTag("metric_codec_value")
                        )
                    }
                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.network_metric_transport),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.65f)
                        )
                        Text(
                            text = if (isSimCall) "${quality.networkTransport} • Native Telecom"
                            else "${quality.networkTransport} • SIP UDP $SIP_DEFAULT_PORT",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            modifier = Modifier.testTag("metric_transport_value")
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun TelemetryMetricCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    testTag: String
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = ActiveCallPlainCard,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.60f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                fontFamily = PlusJakartaSansFamily,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag(testTag)
            )
        }
    }
}

private suspend fun loadContactVisual(
    context: Context,
    photoUri: String?,
    fallbackAccent: Color
): ContactVisualData = withContext(Dispatchers.IO) {
    if (photoUri.isNullOrBlank()) {
        return@withContext ContactVisualData(bitmap = null, accentColor = fallbackAccent)
    }
    val bmp = runCatching {
        context.contentResolver.openInputStream(Uri.parse(photoUri))?.use { stream ->
            BitmapFactory.decodeStream(stream)
        }
    }.getOrNull() ?: return@withContext ContactVisualData(bitmap = null, accentColor = fallbackAccent)

    val extractedAccent = extractSubtleAccentColor(bmp, fallbackAccent)
    ContactVisualData(bitmap = bmp, accentColor = extractedAccent)
}

private fun extractSubtleAccentColor(bitmap: Bitmap, fallback: Color): Color {
    return runCatching {
        val tiny = Bitmap.createScaledBitmap(bitmap, 16, 16, true)
        var rSum = 0L
        var gSum = 0L
        var bSum = 0L
        var count = 0L
        for (x in 0 until tiny.width) {
            for (y in 0 until tiny.height) {
                val pixel = tiny.getPixel(x, y)
                val alpha = (pixel ushr 24) and 0xFF
                if (alpha < 128) continue
                rSum += (pixel ushr 16) and 0xFF
                gSum += (pixel ushr 8) and 0xFF
                bSum += pixel and 0xFF
                count++
            }
        }
        if (tiny !== bitmap) tiny.recycle()
        if (count == 0L) fallback
        else Color(
            red = (rSum / count).toInt().coerceIn(40, 235),
            green = (gSum / count).toInt().coerceIn(40, 235),
            blue = (bSum / count).toInt().coerceIn(40, 235)
        )
    }.getOrDefault(fallback)
}

@Composable
private fun CallControlTile(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    testTag: String,
    enabledVisual: Boolean = true,
    activeContainerColor: Color = Color.White,
    activeBorderColor: Color = Color.White,
    activeIconTint: Color = ActiveCallPlainBase,
    activeLabelColor: Color = Color.White
) {
    val containerColor by animateColorAsState(
        targetValue = if (active) activeContainerColor else ActiveCallControlGlass,
        animationSpec = tween(durationMillis = 200),
        label = "tile_bg_$testTag"
    )
    val borderColor by animateColorAsState(
        targetValue = if (active) activeBorderColor else ActiveCallControlBorder,
        animationSpec = tween(durationMillis = 200),
        label = "tile_border_$testTag"
    )
    val iconTint by animateColorAsState(
        targetValue = if (active) activeIconTint else Color.White,
        animationSpec = tween(durationMillis = 200),
        label = "tile_icon_$testTag"
    )
    val labelColor by animateColorAsState(
        targetValue = if (active) activeLabelColor else Color.White.copy(alpha = 0.90f),
        animationSpec = tween(durationMillis = 200),
        label = "tile_label_$testTag"
    )
    val activeScale by animateFloatAsState(
        targetValue = if (active) 1.05f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "tile_scale_$testTag"
    )

    val metrics = LocalAppDisplayMetrics.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .widthIn(min = 76.dp, max = 104.dp)
            .alpha(if (enabledVisual || active) 1f else 0.48f)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 4.dp)
            .testTag(testTag)
    ) {
        Box(
            modifier = Modifier
                .size(metrics.callControlTileSize)
                .scale(activeScale)
                .clip(CircleShape)
                .background(containerColor)
                .border(
                    width = if (active) 1.5.dp else 1.dp,
                    color = borderColor,
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = iconTint,
                modifier = Modifier.size(metrics.callControlIconSize)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = labelColor,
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
        color = Color.White.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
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
 * In-app fallback floating call pill shown only when system overlay permission is not granted.
 * Answering stays docked on the pill; tapping the center expands the full call screen.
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

            // Center: Tappable Caller Info + Timer / Muted / Held State
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(onClick = onExpand)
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
                        CallPhase.INCOMING_RINGING -> "Incoming • Tap to expand"
                        CallPhase.OUTGOING_CALLING -> "Calling… • Tap to expand"
                        CallPhase.ON_HOLD -> {
                            val muteTag = if (state.isMuted) "Muted • " else ""
                            "${muteTag}On Hold • ${state.formattedDuration()}"
                        }
                        CallPhase.CONNECTED -> {
                            val prefix = buildString {
                                if (state.isRecording) append("● REC • ")
                                if (state.isMuted) append("Muted • ")
                            }
                            "$prefix${state.formattedDuration()} • Tap to expand"
                        }
                        CallPhase.IDLE -> ""
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = when {
                        state.isOnHold -> ActiveCallHoldAmberRing
                        state.isMuted -> ActiveCallMuteRedRing
                        state.isRecording -> Color(0xFFFF8A65)
                        else -> Color(0xFFBDBDC4)
                    },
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
