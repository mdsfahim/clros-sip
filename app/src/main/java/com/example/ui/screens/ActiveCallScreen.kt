package com.example.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.sip.CallNetworkQuality
import com.example.sip.CallPhase
import com.example.sip.CallUiState
import com.example.sip.NetworkQualityTier
import com.example.sip.SIP_DEFAULT_PORT
import com.example.ui.theme.ActiveCallBaseBg
import com.example.ui.theme.ActiveCallCardBg
import com.example.ui.theme.ActiveCallHoldAmber
import com.example.ui.theme.ActiveCallHoldAmberSoft
import com.example.ui.theme.ActiveCallInkPrimary
import com.example.ui.theme.ActiveCallInkSecondary
import com.example.ui.theme.ActiveCallInkTertiary
import com.example.ui.theme.ActiveCallMint
import com.example.ui.theme.ActiveCallMintSoft
import com.example.ui.theme.ActiveCallMuteRed
import com.example.ui.theme.ActiveCallMuteRedSoft
import com.example.ui.theme.ActiveCallOutline
import com.example.ui.theme.ActiveCallTileBg
import com.example.ui.theme.ActiveCallTileRaised
import com.example.ui.theme.AppMotion
import com.example.ui.theme.AppRadius
import com.example.ui.theme.AppSpacing
import com.example.ui.theme.FloatingCallPillAudioIdle
import com.example.ui.theme.FloatingCallPillBg
import com.example.ui.theme.LocalAppDisplayMetrics
import com.example.ui.theme.LocalAppTextStyles
import com.example.ui.theme.PhosphorIcons
import com.example.ui.theme.SignalExcellentGreen
import com.example.ui.theme.SignalFairAmber
import com.example.ui.theme.SignalGoodMint
import com.example.ui.theme.SignalPoorRed
import com.example.ui.theme.avatarColorForName
import com.example.ui.theme.pressScale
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
 * Full screen Active Call UI built on flat charcoal surfaces (#181818 / #1F1F1F / #272727 / #313131)
 * with zero background gradients, Manrope + Geist Mono typography, Phosphor icons, top live Muted
 * and On Hold status pills, tap to inspect VoIP signal badge, and SIM/SIP active call recording.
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
    val t = LocalAppTextStyles.current
    val displayMetrics = LocalAppDisplayMetrics.current
    val reducedMotion = remember(context) { AppMotion.isReducedMotion(context) }
    var showNetworkQualitySheet by remember { mutableStateOf(false) }

    val fallbackAccent = remember(state.title) {
        if (state.displayName.isNotBlank()) avatarColorForName(state.displayName) else ActiveCallMint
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
            .background(ActiveCallBaseBg)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 520.dp)
                .padding(horizontal = AppSpacing.s300, vertical = AppSpacing.s100),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top section: Header bar (Minimize | Line badge + live MM:SS timer | REC) + Muted/Held pills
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
                            .pressScale()
                            .testTag("active_call_minimize_button")
                    ) {
                        Icon(
                            imageVector = PhosphorIcons.CaretDown,
                            contentDescription = "Minimize call",
                            tint = ActiveCallInkPrimary,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    // Center header pill: line badge + real time MM:SS duration timer
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = ActiveCallTileBg,
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (state.isOnHold) ActiveCallHoldAmber else ActiveCallOutline
                            ),
                            modifier = Modifier.testTag("active_call_header_timer_pill")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = AppSpacing.s200, vertical = AppSpacing.s75),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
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
                                    style = t.monoCaption,
                                    color = ActiveCallInkSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )

                                AnimatedVisibility(
                                    visible = isOngoingTimerVisible,
                                    enter = fadeIn(AppMotion.stateSpec()),
                                    exit = fadeOut(AppMotion.stateSpec())
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .width(1.dp)
                                                .height(12.dp)
                                                .background(ActiveCallOutline)
                                        )
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (state.phase == CallPhase.ON_HOLD) ActiveCallHoldAmber
                                                    else ActiveCallMint
                                                )
                                        )
                                        Text(
                                            text = state.formattedDurationMmSs(),
                                            style = t.monoBodySm,
                                            color = ActiveCallInkPrimary,
                                            modifier = Modifier.testTag("active_call_status_timer")
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Box(
                        modifier = Modifier.width(72.dp),
                        contentAlignment = Alignment.CenterEnd
                    ) {
                        if (state.isRecording) {
                            Surface(
                                shape = CircleShape,
                                color = ActiveCallMuteRedSoft,
                                border = BorderStroke(1.dp, ActiveCallMuteRed)
                            ) {
                                Text(
                                    text = "REC ${state.formattedRecordingDuration()}",
                                    style = t.monoCaption,
                                    color = ActiveCallInkPrimary,
                                    modifier = Modifier.padding(horizontal = AppSpacing.s75, vertical = AppSpacing.s50)
                                )
                            }
                        }
                    }
                }

                // Live top status pills for Muted (red) and On Hold (amber)
                AnimatedVisibility(
                    visible = !isIncomingRinging && (state.isMuted || state.isOnHold),
                    enter = fadeIn(AppMotion.stateSpec()) + expandVertically(AppMotion.stateSpec()),
                    exit = fadeOut(AppMotion.stateSpec()) + shrinkVertically(AppMotion.stateSpec())
                ) {
                    Row(
                        modifier = Modifier.padding(top = AppSpacing.s75),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (state.isMuted) {
                            ActiveStateStatusPill(
                                icon = PhosphorIcons.MicrophoneSlash,
                                label = stringResource(R.string.status_call_muted),
                                containerColor = ActiveCallMuteRedSoft,
                                borderColor = ActiveCallMuteRed,
                                contentColor = ActiveCallInkPrimary,
                                testTag = "active_call_muted_status_pill"
                            )
                        }
                        if (state.isOnHold) {
                            ActiveStateStatusPill(
                                icon = PhosphorIcons.Pause,
                                label = stringResource(R.string.status_call_on_hold),
                                containerColor = ActiveCallHoldAmberSoft,
                                borderColor = ActiveCallHoldAmber,
                                contentColor = ActiveCallHoldAmber,
                                testTag = "active_call_hold_status_pill"
                            )
                        }
                    }
                }
            }

            // Caller identity (contact picture / tinted avatar + name + status + signal quality badge)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .size(displayMetrics.callAvatarSize)
                        .border(2.dp, contactAccent.copy(alpha = 0.65f), CircleShape)
                        .padding(AppSpacing.s50)
                        .clip(CircleShape)
                        .background(
                            if (contactVisual.bitmap != null) Color.Transparent
                            else if (state.displayName.isNotBlank()) contactAccent.copy(alpha = 0.85f)
                            else ActiveCallTileBg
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
                            style = t.heading3,
                            color = ActiveCallInkPrimary
                        )
                    } else {
                        Icon(
                            imageVector = PhosphorIcons.User,
                            contentDescription = "Caller avatar",
                            tint = ActiveCallInkSecondary,
                            modifier = Modifier.size(48.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(AppSpacing.s200))

                Text(
                    text = state.title,
                    style = if (state.displayName.isBlank()) t.monoHeading else t.heading5,
                    color = ActiveCallInkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("active_call_title")
                )

                if (state.displayName.isNotBlank() && state.remoteNumber.isNotBlank()) {
                    Spacer(modifier = Modifier.height(AppSpacing.s50))
                    Text(
                        text = state.remoteNumber,
                        style = t.monoBodySm,
                        color = ActiveCallInkSecondary
                    )
                }

                Spacer(modifier = Modifier.height(AppSpacing.s100))

                if (isOngoingTimerVisible) {
                    Text(
                        text = buildString {
                            append(if (state.phase == CallPhase.ON_HOLD) "On hold" else "Connected")
                            append(" • ")
                            append(if (state.isSpeakerOn) "Speakerphone" else "Handset")
                        },
                        style = t.body5,
                        color = ActiveCallInkSecondary,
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
                        style = t.body2,
                        color = ActiveCallInkPrimary,
                        modifier = Modifier.testTag("active_call_phase_status")
                    )
                }

                if (!isIncomingRinging) {
                    Spacer(modifier = Modifier.height(AppSpacing.s100))
                    NetworkQualityBadge(
                        quality = state.networkQuality,
                        reducedMotion = reducedMotion,
                        onClick = { showNetworkQualitySheet = true }
                    )
                }
            }

            // Center controls grid or in call DTMF keypad
            if (isIncomingRinging) {
                Text(
                    text = "Tap Answer to accept or minimize to stay on the floating banner",
                    style = t.body6,
                    color = ActiveCallInkSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = AppSpacing.s300)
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
                            CallControlTile(
                                icon = if (state.isMuted) PhosphorIcons.MicrophoneSlash else PhosphorIcons.Microphone,
                                label = stringResource(
                                    if (state.isMuted) R.string.action_muted else R.string.action_mute
                                ),
                                active = state.isMuted,
                                activeContainerColor = ActiveCallMuteRed,
                                activeBorderColor = ActiveCallMuteRed,
                                activeIconTint = ActiveCallInkPrimary,
                                activeLabelColor = ActiveCallMuteRed,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onToggleMute()
                                },
                                testTag = "call_mute_button"
                            )

                            CallControlTile(
                                icon = if (state.isOnHold) PhosphorIcons.Play else PhosphorIcons.Pause,
                                label = stringResource(
                                    if (state.isOnHold) R.string.action_resume else R.string.action_hold
                                ),
                                active = state.isOnHold,
                                enabledVisual = isHoldAvailable,
                                activeContainerColor = ActiveCallHoldAmber,
                                activeBorderColor = ActiveCallHoldAmber,
                                activeIconTint = ActiveCallBaseBg,
                                activeLabelColor = ActiveCallHoldAmber,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onToggleHold()
                                },
                                testTag = "call_hold_button"
                            )

                            val recordLabel = when {
                                state.isRecording -> state.formattedRecordingDuration()
                                state.recordingStandby -> "Standby"
                                else -> stringResource(R.string.action_record)
                            }
                            CallControlTile(
                                icon = PhosphorIcons.Record,
                                label = recordLabel,
                                active = state.isRecording || state.recordingStandby,
                                activeContainerColor = ActiveCallMuteRedSoft,
                                activeBorderColor = ActiveCallMuteRed,
                                activeIconTint = ActiveCallMuteRed,
                                activeLabelColor = ActiveCallInkPrimary,
                                isNumericLabel = state.isRecording,
                                onClick = onToggleRecording,
                                testTag = "call_record_button"
                            )
                        }
                    }
                }
            }

            // Bottom action bar: Decline / Answer (incoming) OR Speaker | End Call | Keypad (active)
            if (isIncomingRinging) {
                val pulseScale = if (reducedMotion) {
                    1f
                } else {
                    val pulseTransition = rememberInfiniteTransition(label = "incoming_answer_pulse")
                    val anim by pulseTransition.animateFloat(
                        initialValue = 1f,
                        targetValue = 1.07f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(durationMillis = 800, easing = AppMotion.EaseOutExpo),
                            repeatMode = RepeatMode.Reverse
                        ),
                        label = "incoming_pulse_scale"
                    )
                    anim
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = AppSpacing.s300),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .clip(CircleShape)
                                .background(ActiveCallMuteRed)
                                .pressScale()
                                .clickable(onClick = onHangup)
                                .testTag("incoming_call_decline_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = PhosphorIcons.PhoneDisconnect,
                                contentDescription = stringResource(R.string.action_decline),
                                tint = ActiveCallInkPrimary,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(AppSpacing.s75))
                        Text(
                            text = stringResource(R.string.action_decline),
                            style = t.caption4,
                            color = ActiveCallInkPrimary
                        )
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .graphicsLayer {
                                    scaleX = pulseScale
                                    scaleY = pulseScale
                                }
                                .clip(CircleShape)
                                .background(ActiveCallMint)
                                .pressScale()
                                .clickable(onClick = onAnswer)
                                .testTag("incoming_call_answer_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = PhosphorIcons.PhoneFilled,
                                contentDescription = stringResource(R.string.action_answer),
                                tint = ActiveCallBaseBg,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(AppSpacing.s75))
                        Text(
                            text = stringResource(R.string.action_answer),
                            style = t.caption4,
                            color = ActiveCallInkPrimary
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = AppSpacing.s200),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CallControlTile(
                        icon = if (state.isSpeakerOn) PhosphorIcons.SpeakerHigh else PhosphorIcons.SpeakerLow,
                        label = if (state.isSpeakerOn) "Speaker" else "Handset",
                        active = state.isSpeakerOn,
                        activeContainerColor = ActiveCallMintSoft,
                        activeBorderColor = ActiveCallMint,
                        activeIconTint = ActiveCallMint,
                        activeLabelColor = ActiveCallMint,
                        onClick = onToggleSpeaker,
                        testTag = "call_speaker_button"
                    )

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .clip(CircleShape)
                                .background(ActiveCallMuteRed)
                                .pressScale()
                                .clickable(onClick = onHangup)
                                .testTag("call_end_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = PhosphorIcons.PhoneDisconnect,
                                contentDescription = stringResource(R.string.action_end_call),
                                tint = ActiveCallInkPrimary,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(AppSpacing.s75))
                        Text(
                            text = stringResource(R.string.action_end_call),
                            style = t.caption4,
                            color = ActiveCallInkPrimary
                        )
                    }

                    CallControlTile(
                        icon = PhosphorIcons.Keypad,
                        label = stringResource(R.string.action_keypad),
                        active = state.isKeypadVisible,
                        activeContainerColor = ActiveCallMintSoft,
                        activeBorderColor = ActiveCallMint,
                        activeIconTint = ActiveCallMint,
                        activeLabelColor = ActiveCallMint,
                        onClick = onToggleKeypad,
                        testTag = "call_keypad_button"
                    )
                }
            }
        }
    }

    if (showNetworkQualitySheet) {
        NetworkQualityDetailsSheet(
            quality = state.networkQuality,
            isSimCall = state.isSimCall,
            reducedMotion = reducedMotion,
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
    val t = LocalAppTextStyles.current
    Surface(
        shape = CircleShape,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s50),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s50)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                style = t.caption3,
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
    NetworkQualityTier.MEASURING -> ActiveCallInkSecondary
}

@Composable
private fun NetworkQualityBadge(
    quality: CallNetworkQuality,
    reducedMotion: Boolean,
    onClick: () -> Unit
) {
    val t = LocalAppTextStyles.current
    val tierColor by animateColorAsState(
        targetValue = signalTierColor(quality.tier),
        animationSpec = AppMotion.stateSpec(),
        label = "signal_tier_color"
    )

    Surface(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
            .pressScale()
            .clickable(onClick = onClick)
            .testTag("active_call_network_quality_badge"),
        shape = CircleShape,
        color = ActiveCallTileBg,
        border = BorderStroke(1.dp, tierColor.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s75),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
        ) {
            SignalStrengthBars(
                bars = quality.bars,
                activeColor = tierColor,
                isMeasuring = quality.tier == NetworkQualityTier.MEASURING,
                reducedMotion = reducedMotion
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
                style = t.caption4,
                color = ActiveCallInkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Icon(
                imageVector = PhosphorIcons.Info,
                contentDescription = "Inspect network quality details",
                tint = ActiveCallInkSecondary,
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
    reducedMotion: Boolean,
    barWidth: Dp = 3.5.dp,
    barSpacing: Dp = 2.5.dp,
    maxHeight: Dp = 14.dp
) {
    val pulseAlpha = if (isMeasuring && !reducedMotion) {
        val pulseTransition = rememberInfiniteTransition(label = "signal_measure_pulse")
        val anim by pulseTransition.animateFloat(
            initialValue = 0.30f,
            targetValue = 0.85f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 700, easing = AppMotion.EaseOutExpo),
                repeatMode = RepeatMode.Reverse
            ),
            label = "signal_pulse_alpha"
        )
        anim
    } else {
        0.7f
    }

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
                    else -> ActiveCallTileRaised
                },
                animationSpec = AppMotion.stateSpec(),
                label = "signal_bar_$idx"
            )
            Box(
                modifier = Modifier
                    .width(barWidth)
                    .height(barHeight)
                    .clip(RoundedCornerShape(AppRadius.sm))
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
    reducedMotion: Boolean,
    onDismiss: () -> Unit
) {
    val t = LocalAppTextStyles.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val tierColor = signalTierColor(quality.tier)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ActiveCallCardBg,
        contentColor = ActiveCallInkPrimary,
        shape = RoundedCornerShape(topStart = AppRadius.xxl, topEnd = AppRadius.xxl),
        modifier = Modifier.testTag("network_quality_details_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = AppSpacing.s300, vertical = AppSpacing.s75),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.s200)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.network_quality_title),
                        style = t.heading6,
                        color = ActiveCallInkPrimary
                    )
                    Spacer(modifier = Modifier.height(AppSpacing.s25))
                    Text(
                        text = if (isSimCall) "Native cellular voice connection"
                        else stringResource(R.string.network_quality_subtitle),
                        style = t.caption5,
                        color = ActiveCallInkSecondary
                    )
                }

                Surface(
                    shape = RoundedCornerShape(AppRadius.xl),
                    color = ActiveCallTileBg,
                    border = BorderStroke(1.dp, tierColor.copy(alpha = 0.50f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s75),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                    ) {
                        SignalStrengthBars(
                            bars = quality.bars,
                            activeColor = tierColor,
                            isMeasuring = quality.tier == NetworkQualityTier.MEASURING,
                            reducedMotion = reducedMotion,
                            barWidth = 4.dp,
                            maxHeight = 16.dp
                        )
                        Column {
                            Text(
                                text = quality.tier.label,
                                style = t.caption3,
                                color = tierColor
                            )
                            if (quality.mosScore >= 0f) {
                                Text(
                                    text = String.format(Locale.US, "MOS %.1f/5", quality.mosScore),
                                    style = t.monoCaption,
                                    color = ActiveCallInkSecondary
                                )
                            }
                        }
                    }
                }
            }

            // 2x2 real time telemetry metric grid (VoIP SIP calls)
            if (!isSimCall) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.s100)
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
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.s100)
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

            // Audio codec and network transport footer card
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(AppRadius.xl),
                color = ActiveCallTileBg,
                border = BorderStroke(1.dp, ActiveCallOutline)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = AppSpacing.s200, vertical = AppSpacing.s100),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.s100)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.network_metric_codec),
                            style = t.caption5,
                            color = ActiveCallInkSecondary
                        )
                        Text(
                            text = quality.codecLabel,
                            style = t.monoBodySm,
                            color = ActiveCallInkPrimary,
                            modifier = Modifier.testTag("metric_codec_value")
                        )
                    }
                    HorizontalDivider(color = ActiveCallOutline)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.network_metric_transport),
                            style = t.caption5,
                            color = ActiveCallInkSecondary
                        )
                        Text(
                            text = if (isSimCall) "${quality.networkTransport} • Native telecom"
                            else "${quality.networkTransport} • SIP UDP $SIP_DEFAULT_PORT",
                            style = t.monoBodySm,
                            color = ActiveCallInkPrimary,
                            modifier = Modifier.testTag("metric_transport_value")
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(AppSpacing.s75))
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
    val t = LocalAppTextStyles.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(AppRadius.xl),
        color = ActiveCallTileBg,
        border = BorderStroke(1.dp, ActiveCallOutline)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = AppSpacing.s200, vertical = AppSpacing.s100),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.s50)
        ) {
            Text(
                text = label,
                style = t.caption5,
                color = ActiveCallInkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = t.monoTitle,
                color = ActiveCallInkPrimary,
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
            red = (rSum / count).toInt().coerceIn(48, 225),
            green = (gSum / count).toInt().coerceIn(48, 225),
            blue = (bSum / count).toInt().coerceIn(48, 225)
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
    isNumericLabel: Boolean = false,
    activeContainerColor: Color = ActiveCallInkPrimary,
    activeBorderColor: Color = ActiveCallInkPrimary,
    activeIconTint: Color = ActiveCallBaseBg,
    activeLabelColor: Color = ActiveCallInkPrimary
) {
    val t = LocalAppTextStyles.current
    val containerColor by animateColorAsState(
        targetValue = if (active) activeContainerColor else ActiveCallTileBg,
        animationSpec = AppMotion.stateSpec(),
        label = "tile_bg_$testTag"
    )
    val borderColor by animateColorAsState(
        targetValue = if (active) activeBorderColor else ActiveCallOutline,
        animationSpec = AppMotion.stateSpec(),
        label = "tile_border_$testTag"
    )
    val iconTint by animateColorAsState(
        targetValue = if (active) activeIconTint else ActiveCallInkPrimary,
        animationSpec = AppMotion.stateSpec(),
        label = "tile_icon_$testTag"
    )
    val labelColor by animateColorAsState(
        targetValue = if (active) activeLabelColor else ActiveCallInkSecondary,
        animationSpec = AppMotion.stateSpec(),
        label = "tile_label_$testTag"
    )
    val activeScale by animateFloatAsState(
        targetValue = if (active) 1.03f else 1f,
        animationSpec = AppMotion.stateSpec(),
        label = "tile_scale_$testTag"
    )

    val metrics = LocalAppDisplayMetrics.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .widthIn(min = 76.dp, max = 104.dp)
            .alpha(if (enabledVisual || active) 1f else 0.45f)
            .clip(RoundedCornerShape(AppRadius.xl))
            .pressScale(enabled = enabledVisual || active)
            .clickable(onClick = onClick)
            .padding(horizontal = AppSpacing.s50, vertical = AppSpacing.s50)
            .testTag(testTag)
    ) {
        Box(
            modifier = Modifier
                .size(metrics.callControlTileSize)
                .graphicsLayer {
                    scaleX = activeScale
                    scaleY = activeScale
                }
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
        Spacer(modifier = Modifier.height(AppSpacing.s75))
        Text(
            text = label,
            style = if (isNumericLabel) t.monoCaption else if (active) t.caption3 else t.caption4,
            color = labelColor,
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
    val t = LocalAppTextStyles.current
    val outerRadius = AppRadius.xxl
    val padPadding = AppSpacing.s100
    val keyRadius = AppRadius.nested(outerRadius, padPadding).coerceAtLeast(AppRadius.md)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(outerRadius),
        color = ActiveCallCardBg,
        border = BorderStroke(1.dp, ActiveCallOutline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = padPadding, vertical = padPadding),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = dtmfEntered.ifBlank { "Tap digits to send DTMF" },
                style = if (dtmfEntered.isBlank()) t.body5 else t.monoTitle,
                color = if (dtmfEntered.isBlank()) ActiveCallInkTertiary else ActiveCallInkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .padding(bottom = AppSpacing.s75)
                    .testTag("in_call_dtmf_display")
            )

            InCallDtmfRows.forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.s50)
                ) {
                    row.forEach { digit ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .padding(vertical = AppSpacing.s25)
                                .clip(RoundedCornerShape(keyRadius))
                                .background(ActiveCallTileBg)
                                .border(1.dp, ActiveCallOutline, RoundedCornerShape(keyRadius))
                                .pressScale()
                                .clickable { onDigitPress(digit) }
                                .testTag("in_call_dtmf_$digit"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = digit.toString(),
                                style = t.monoTitle,
                                color = ActiveCallInkPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * In app fallback floating call pill shown when system overlay permission is not granted.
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
    val context = LocalContext.current
    val t = LocalAppTextStyles.current
    val reducedMotion = remember(context) { AppMotion.isReducedMotion(context) }
    val isIncomingRinging = state.phase == CallPhase.INCOMING_RINGING

    val pulseScale = if (isIncomingRinging && !reducedMotion) {
        val pulseTransition = rememberInfiniteTransition(label = "answer_pulse")
        val anim by pulseTransition.animateFloat(
            initialValue = 1f,
            targetValue = 1.08f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 850, easing = AppMotion.EaseOutExpo),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pulse_scale"
        )
        anim
    } else {
        1f
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 520.dp)
            .statusBarsPadding()
            .padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s75)
            .testTag("floating_call_pill"),
        shape = RoundedCornerShape(AppRadius.xxl),
        color = FloatingCallPillBg,
        border = BorderStroke(1.dp, ActiveCallOutline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s100),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Left: Red End / Decline button
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(ActiveCallMuteRed)
                    .pressScale()
                    .clickable(onClick = onHangup)
                    .testTag("floating_pill_end_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = PhosphorIcons.PhoneDisconnect,
                    contentDescription = if (isIncomingRinging) "Decline call" else "End call",
                    tint = ActiveCallInkPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }

            // Center: Tappable caller info + timer / muted / held state
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(AppRadius.xl))
                    .pressScale()
                    .clickable(onClick = onExpand)
                    .padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s50)
                    .testTag("floating_pill_expand_area"),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = state.title,
                    style = if (state.displayName.isBlank()) t.monoBody else t.body1,
                    color = ActiveCallInkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(AppSpacing.s25))
                Text(
                    text = when (state.phase) {
                        CallPhase.INCOMING_RINGING -> "Incoming • Tap to expand"
                        CallPhase.OUTGOING_CALLING -> "Calling… • Tap to expand"
                        CallPhase.ON_HOLD -> {
                            val muteTag = if (state.isMuted) "Muted • " else ""
                            "${muteTag}On hold • ${state.formattedDuration()}"
                        }
                        CallPhase.CONNECTED -> {
                            val prefix = buildString {
                                if (state.isRecording) append("REC • ")
                                if (state.isMuted) append("Muted • ")
                            }
                            "$prefix${state.formattedDuration()} • Tap to expand"
                        }
                        CallPhase.IDLE -> ""
                    },
                    style = t.monoCaption,
                    color = when {
                        state.isOnHold -> ActiveCallHoldAmber
                        state.isMuted || state.isRecording -> ActiveCallMuteRed
                        else -> ActiveCallInkSecondary
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Right: Mint Answer button (incoming) OR Speaker toggle (active)
            if (isIncomingRinging) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .graphicsLayer {
                            scaleX = pulseScale
                            scaleY = pulseScale
                        }
                        .clip(CircleShape)
                        .background(ActiveCallMint)
                        .pressScale()
                        .clickable(onClick = onAnswer)
                        .testTag("floating_pill_answer_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = PhosphorIcons.PhoneFilled,
                        contentDescription = "Answer call",
                        tint = ActiveCallBaseBg,
                        modifier = Modifier.size(20.dp)
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(if (state.isSpeakerOn) ActiveCallMint else ActiveCallTileRaised)
                        .pressScale()
                        .clickable(onClick = onToggleSpeaker)
                        .testTag("floating_pill_speaker_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = PhosphorIcons.SpeakerHigh,
                        contentDescription = "Toggle speaker",
                        tint = if (state.isSpeakerOn) ActiveCallBaseBg else FloatingCallPillAudioIdle,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
