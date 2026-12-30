package com.clros.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.telephony.TelephonyManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.clros.R
import com.clros.data.ActiveCallNoteStore
import com.clros.data.BangladeshNumberUtils
import com.clros.data.SecureSessionStore
import com.clros.sip.CallNetworkQuality
import com.clros.sip.CallOverlayController
import com.clros.sip.CallPhase
import com.clros.sip.CallUiState
import com.clros.sip.NetworkQualityTier
import com.clros.sip.SIP_DEFAULT_PORT
import com.clros.telecom.OemRecordingHelper
import com.clros.ui.components.CallerAvatarResolver
import com.clros.ui.components.CallerWaveAvatar
import com.clros.ui.components.CarrierSignalStatusCard
import com.clros.ui.components.ConferenceManagePill
import com.clros.ui.components.ConferenceParticipantsSheet
import com.clros.ui.components.NetworkDiagnosticsGraphCard
import com.clros.ui.components.SecondaryCallBanner
import com.clros.ui.theme.AppMotion
import com.clros.ui.theme.AppRadius
import com.clros.ui.theme.AppSpacing
import com.clros.ui.theme.AppSurfaceTheme
import com.clros.ui.theme.LandscapeTwoPaneMinWidth
import com.clros.ui.theme.LocalAppColors
import com.clros.ui.theme.LocalAppTextStyles
import com.clros.ui.theme.LocalSurfaceEffectPolicy
import com.clros.ui.theme.PhosphorIcons
import com.clros.ui.theme.SignalExcellentGreen
import com.clros.ui.theme.SignalFairAmber
import com.clros.ui.theme.SignalGoodMint
import com.clros.ui.theme.SignalPoorRed
import com.clros.ui.theme.clayInteractiveSurface
import com.clros.ui.theme.pressScale
import com.clros.ui.theme.surfaceAmbientBackground
import com.clros.ui.theme.surfaceChromeBackground
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Locale

private val InCallDtmfRows = listOf(
    listOf('1', '2', '3'),
    listOf('4', '5', '6'),
    listOf('7', '8', '9'),
    listOf('*', '0', '#')
)

data class LiveDeviceNetworkStatus(
    val isConnected: Boolean = true,
    val transportLabel: String = "WiFi",
    val cellularTechLabel: String = "4G VoLTE",
    val cellularSignalLevel: Int? = null,
    val wifiSignalLevel: Int? = null
)

data class CallNetworkPillState(
    val isConnected: Boolean,
    val tier: NetworkQualityTier,
    val bars: Int,
    val label: String
)

fun signalLevelToQualityTier(level: Int): NetworkQualityTier = when {
    level >= 4 -> NetworkQualityTier.EXCELLENT
    level == 3 -> NetworkQualityTier.GOOD
    level == 2 -> NetworkQualityTier.FAIR
    else -> NetworkQualityTier.POOR
}

/**
 * Resolves the Active Call quality pill state (`{signal bars} Excellent / Good / Fair / Poor`):
 * - SIP VoIP calls display real-time VoIP quality bars and tier from RTP/RTCP telemetry.
 * - SIM cellular calls display live cellular signal strength bars and tier (or Wi-Fi signal bars
 *   when Telecom explicitly reports VoWiFi via [Call.Details.PROPERTY_WIFI]).
 */
fun resolveCallNetworkPill(
    isSimCall: Boolean,
    isWifiCalling: Boolean,
    tier: NetworkQualityTier,
    liveNetwork: LiveDeviceNetworkStatus,
    bars: Int = tier.defaultBars
): CallNetworkPillState {
    return if (isSimCall) {
        if (tier == NetworkQualityTier.DISCONNECTED) {
            return CallNetworkPillState(
                isConnected = false,
                tier = NetworkQualityTier.DISCONNECTED,
                bars = 0,
                label = NetworkQualityTier.DISCONNECTED.label
            )
        }
        if (tier == NetworkQualityTier.MEASURING) {
            return CallNetworkPillState(
                isConnected = true,
                tier = NetworkQualityTier.MEASURING,
                bars = 0,
                label = NetworkQualityTier.MEASURING.label
            )
        }
        val liveLevel = if (isWifiCalling) {
            liveNetwork.wifiSignalLevel ?: liveNetwork.cellularSignalLevel
        } else {
            liveNetwork.cellularSignalLevel
        }
        val resolvedTier = if (liveLevel != null) signalLevelToQualityTier(liveLevel) else tier
        val resolvedBars = if (liveLevel != null) {
            resolvedTier.defaultBars
        } else {
            bars.coerceIn(0, 4).takeIf { it > 0 } ?: resolvedTier.defaultBars
        }
        CallNetworkPillState(
            isConnected = true,
            tier = resolvedTier,
            bars = resolvedBars,
            label = resolvedTier.label
        )
    } else {
        val connected = liveNetwork.isConnected && tier != NetworkQualityTier.DISCONNECTED
        if (!connected) {
            CallNetworkPillState(
                isConnected = false,
                tier = NetworkQualityTier.DISCONNECTED,
                bars = 0,
                label = NetworkQualityTier.DISCONNECTED.label
            )
        } else {
            val resolvedBars = if (tier == NetworkQualityTier.MEASURING) {
                0
            } else {
                bars.coerceIn(0, 4).takeIf { it > 0 } ?: tier.defaultBars
            }
            CallNetworkPillState(
                isConnected = true,
                tier = tier,
                bars = resolvedBars,
                label = tier.label
            )
        }
    }
}

/**
 * Redesigned Active Call Screen following the user's clean minimalist mockup and CLros Sip flat
 * theme-adaptive Light/Dark surfaces (`LocalAppColors`).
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
    onToggleNoiseCancellation: () -> Unit = {},
    onAddCall: (String) -> Unit,
    onMergeCalls: () -> Unit = {},
    onSwapCalls: () -> Unit = {},
    onSeparateParticipant: (String) -> Unit = {},
    onDisconnectParticipant: (String) -> Unit = {},
    onSendDtmf: (Char) -> Unit,
    onMinimize: () -> Unit,
    onHangup: () -> Unit,
    modifier: Modifier = Modifier,
    isNearEar: Boolean = false
) {
    val context = LocalContext.current
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val haptics = LocalHapticFeedback.current
    val reducedMotion = remember(context) { AppMotion.isReducedMotion(context) }

    var showNetworkQualitySheet by remember { mutableStateOf(false) }
    var showAddCallSheet by remember { mutableStateOf(false) }
    var showConferenceSheet by remember { mutableStateOf(false) }
    var showNoteSheet by remember { mutableStateOf(false) }
    val noteDraft by ActiveCallNoteStore.draft.collectAsState()

    LaunchedEffect(state.conference.canManageParticipants) {
        if (!state.conference.canManageParticipants) {
            showConferenceSheet = false
        }
    }

    LaunchedEffect(
        state.isActive,
        state.callSessionId,
        state.remoteNumber,
        state.displayName,
        state.isSimCall,
        state.accountSlot
    ) {
        if (state.isActive && state.remoteNumber.isNotBlank()) {
            ActiveCallNoteStore.bindToCall(state, appContextForFlush = context)
        } else {
            showNoteSheet = false
        }
    }

    val liveNetwork = rememberLiveDeviceNetworkStatus(context)

    val contactBitmap by produceState<Bitmap?>(initialValue = null, key1 = state.photoUri) {
        value = loadActiveContactBitmap(context, state.photoUri)
    }

    val lineName = remember(state.isSimCall, state.accountSlot, state.accountLabel) {
        resolveCallLineDisplayName(state)
    }
    val carrierBadge = remember(state.remoteNumber) {
        BangladeshNumberUtils.detectOperatorBadge(state.remoteNumber)
    }
    val techBadge = remember(state.isSimCall, state.isWifiCalling, state.networkQuality.codecLabel, liveNetwork.cellularTechLabel) {
        if (state.isSimCall) {
            if (state.isWifiCalling) "VoWiFi" else liveNetwork.cellularTechLabel
        } else {
            state.networkQuality.codecLabel.ifBlank { "UDP Audio" }
        }
    }

    val isHoldAvailable = state.phase == CallPhase.CONNECTED || state.phase == CallPhase.ON_HOLD
    val isOngoingTimerVisible = state.phase == CallPhase.CONNECTED || state.phase == CallPhase.ON_HOLD
    val hasContactName = state.displayName.isNotBlank()

    Box(
        modifier = modifier
            .fillMaxSize()
            .surfaceAmbientBackground(),
        contentAlignment = Alignment.TopCenter
    ) {
        val topBarContent: @Composable () -> Unit = {
            // Top bar: Minimize (left) | Live Muted / Held chips (center) | REC badge (right)
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val minimizePolicy = LocalSurfaceEffectPolicy.current
                    val isMinimizeDefault = minimizePolicy.theme == AppSurfaceTheme.DEFAULT
                    Surface(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onMinimize()
                        },
                        shape = CircleShape,
                        color = if (isMinimizeDefault) c.surfaceMuted else Color.Transparent,
                        border = if (isMinimizeDefault) BorderStroke(1.dp, c.outline) else null,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .surfaceChromeBackground(
                                shape = CircleShape,
                                baseColor = c.surfaceMuted,
                                colors = c,
                                policy = minimizePolicy
                            )
                            .pressScale()
                            .testTag("active_call_minimize_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = PhosphorIcons.MinimizeWindow,
                                contentDescription = stringResource(R.string.action_minimize_call_cd),
                                tint = c.inkPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(R.string.action_minimize),
                                style = t.buttonXsm,
                                color = c.inkPrimary,
                                maxLines = 1
                            )
                        }
                    }

                    // Center live badges when muted or on hold
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AnimatedVisibility(
                            visible = state.isMuted || state.isOnHold,
                            enter = fadeIn(AppMotion.stateSpec()) + expandVertically(AppMotion.stateSpec()),
                            exit = fadeOut(AppMotion.stateSpec()) + shrinkVertically(AppMotion.stateSpec())
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (state.isMuted) {
                                    ActiveStatePill(
                                        icon = PhosphorIcons.MicrophoneSlash,
                                        label = stringResource(R.string.status_call_muted),
                                        containerColor = c.destructiveSoft,
                                        borderColor = c.destructive,
                                        contentColor = c.destructive,
                                        testTag = "active_call_muted_status_pill"
                                    )
                                }
                                if (state.isOnHold) {
                                    ActiveStatePill(
                                        icon = PhosphorIcons.Pause,
                                        label = stringResource(R.string.status_call_on_hold),
                                        containerColor = c.warningSoft,
                                        borderColor = c.warning,
                                        contentColor = c.warning,
                                        testTag = "active_call_hold_status_pill"
                                    )
                                }
                            }
                        }
                    }

                    Box(
                        modifier = Modifier.widthIn(min = 84.dp),
                        contentAlignment = Alignment.CenterEnd
                    ) {
                        if (state.isRecording) {
                            Surface(
                                shape = CircleShape,
                                color = c.destructiveSoft,
                                border = BorderStroke(1.dp, c.destructive)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = AppSpacing.s75, vertical = AppSpacing.s50),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.s50)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(c.destructive)
                                    )
                                    Text(
                                        text = "REC ${state.formattedRecordingDuration()}",
                                        style = t.monoCaption,
                                        color = c.destructive
                                    )
                                }
                            }
                        } else if (state.recordingStandby) {
                            Surface(
                                shape = CircleShape,
                                color = c.surfaceMuted,
                                border = BorderStroke(1.dp, c.outline)
                            ) {
                                Text(
                                    text = "REC ARM",
                                    style = t.monoCaption,
                                    color = c.inkSecondary,
                                    modifier = Modifier.padding(horizontal = AppSpacing.s75, vertical = AppSpacing.s50)
                                )
                            }
                        }
                    }
                }
            }
        }

        val callerInfoContent: @Composable (Boolean) -> Unit = { isTwoPane ->
            // In two-pane landscape the keypad occupies the right column, so caller info stays full-height and keeps its timer stack.
            val collapseForKeypad = !isTwoPane && state.isKeypadVisible
            val avatarSize by animateDpAsState(
                targetValue = when {
                    isTwoPane && state.conference.hasSecondaryCall -> 52.dp
                    isTwoPane -> 64.dp
                    state.isKeypadVisible -> 50.dp
                    state.conference.hasSecondaryCall -> 58.dp
                    else -> 78.dp
                },
                animationSpec = tween(durationMillis = if (reducedMotion) 0 else 200),
                label = "active_call_avatar_size"
            )
            val afterAvatarSpace by animateDpAsState(
                targetValue = if (collapseForKeypad || isTwoPane) AppSpacing.s75 else AppSpacing.s100,
                animationSpec = tween(durationMillis = if (reducedMotion) 0 else 180),
                label = "active_call_after_avatar_space"
            )

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val isSpamCaller = remember(state.remoteNumber, state.isSuspectedSpam) {
                    state.isSuspectedSpam || runCatching {
                        SecureSessionStore(context.applicationContext).isNumberMarkedSpam(state.remoteNumber)
                    }.getOrDefault(false)
                }
                val avatarSpec = remember(hasContactName, state.displayName, isSpamCaller, state.isCallerIdName) {
                    CallerAvatarResolver.resolve(
                        isSavedContact = hasContactName && !state.isCallerIdName,
                        displayName = state.displayName,
                        isBlockedOrSpam = isSpamCaller
                    )
                }
                CallerWaveAvatar(
                    spec = avatarSpec,
                    seedKey = state.displayName.ifBlank { state.remoteNumber },
                    size = avatarSize,
                    photoBitmap = contactBitmap,
                    contentDescriptionText = "Caller avatar",
                    modifier = Modifier.border(
                        width = if (isSpamCaller) 2.dp else 1.dp,
                        color = if (isSpamCaller) c.destructive else c.outline,
                        shape = CircleShape
                    )
                )

                if (isSpamCaller) {
                    Spacer(modifier = Modifier.height(AppSpacing.s50))
                    Surface(
                        shape = CircleShape,
                        color = c.destructiveSoft,
                        border = BorderStroke(1.dp, c.destructive.copy(alpha = 0.45f)),
                        modifier = Modifier.testTag("active_call_spam_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = AppSpacing.s100, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s50)
                        ) {
                            Icon(
                                imageVector = PhosphorIcons.Prohibit,
                                contentDescription = null,
                                tint = c.destructive,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = buildString {
                                    append(stringResource(R.string.caller_id_spam_banner_title))
                                    if (state.spamScore > 0 || state.spamType.isNotBlank()) {
                                        append(" • ")
                                        append(com.clros.callerid.CallerIdUtils.formatSpamSubtitle(state.spamType, state.spamScore))
                                    }
                                },
                                style = t.caption3,
                                color = c.destructive,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                } else if (state.isCallerIdName) {
                    Spacer(modifier = Modifier.height(AppSpacing.s50))
                    Surface(
                        shape = CircleShape,
                        color = c.mintSoft,
                        modifier = Modifier.testTag("active_call_caller_id_badge")
                    ) {
                        Text(
                            text = buildString {
                                append(stringResource(R.string.caller_id_badge_label))
                                if (state.callerIdAddress.isNotBlank()) {
                                    append(" • ")
                                    append(state.callerIdAddress)
                                }
                            },
                            style = t.caption3,
                            color = c.mintOnSoft,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = AppSpacing.s100, vertical = 2.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(afterAvatarSpace))

                // Caller Name / Number
                Text(
                    text = state.title,
                    style = when {
                        hasContactName && (collapseForKeypad || isTwoPane) -> t.heading6
                        hasContactName -> t.heading4
                        collapseForKeypad || isTwoPane -> t.title1
                        else -> t.monoHeading
                    },
                    color = if (isSpamCaller) c.destructive else c.inkPrimary,
                    maxLines = if (isTwoPane) 2 else 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("active_call_title")
                )

                if (state.secondaryCallerIdName.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Surface(
                        shape = CircleShape,
                        color = c.mintSoft,
                        modifier = Modifier.testTag("active_call_truecaller_name")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = AppSpacing.s100, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s25)
                        ) {
                            Icon(
                                imageVector = PhosphorIcons.ShieldCheck,
                                contentDescription = null,
                                tint = c.mintOnSoft,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = buildString {
                                    append(
                                        stringResource(
                                            R.string.caller_id_truename_pill_format,
                                            state.secondaryCallerIdName
                                        )
                                    )
                                    if (!collapseForKeypad && state.callerIdAddress.isNotBlank()) {
                                        append(" • ")
                                        append(state.callerIdAddress)
                                    }
                                },
                                style = t.caption3,
                                color = c.mintOnSoft,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (hasContactName && state.remoteNumber.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                    ) {
                        Text(
                            text = state.remoteNumber,
                            style = t.monoBodySm,
                            color = c.inkSecondary
                        )
                        if (carrierBadge != null) {
                            Text(
                                text = carrierBadge,
                                style = t.caption5,
                                color = c.inkTertiary
                            )
                        }
                    }
                } else if (carrierBadge != null) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = carrierBadge,
                        style = t.caption4,
                        color = c.inkSecondary
                    )
                }

                Spacer(modifier = Modifier.height(AppSpacing.s75))

                // SIM/SIP Meta Row: Notched glyph + "Calling via <SIM/SIP Name>" + Tech Badge
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75),
                    modifier = Modifier.testTag("active_call_line_meta")
                ) {
                    NotchedLineCardGlyph(
                        isSim = state.isSimCall,
                        slot = state.accountSlot,
                        tint = c.inkSecondary
                    )
                    Text(
                        text = "Calling via $lineName",
                        style = t.body6,
                        color = c.inkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Surface(
                        shape = RoundedCornerShape(AppRadius.sm),
                        color = c.surfaceMuted,
                        border = BorderStroke(1.dp, c.outline)
                    ) {
                        Text(
                            text = techBadge,
                            style = t.monoCaption,
                            color = c.inkSecondary,
                            modifier = Modifier.padding(horizontal = AppSpacing.s75, vertical = 2.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(AppSpacing.s75))

                // Live Quality Pill: {SignalStrengthBars} Excellent / Good / Fair / Poor (matching quality popup)
                val networkPillState = remember(
                    state.isSimCall,
                    state.isWifiCalling,
                    state.networkQuality.tier,
                    state.networkQuality.bars,
                    liveNetwork
                ) {
                    resolveCallNetworkPill(
                        isSimCall = state.isSimCall,
                        isWifiCalling = state.isWifiCalling,
                        tier = state.networkQuality.tier,
                        liveNetwork = liveNetwork,
                        bars = state.networkQuality.bars
                    )
                }
                val pillTierColor by animateColorAsState(
                    targetValue = signalTierColor(networkPillState.tier, c.inkSecondary),
                    animationSpec = AppMotion.stateSpec(),
                    label = "live_quality_pill_color"
                )

                Surface(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .pressScale()
                        .clickable { showNetworkQualitySheet = true }
                        .testTag("active_call_network_quality_badge"),
                    shape = CircleShape,
                    color = c.surfaceMuted,
                    border = BorderStroke(1.dp, pillTierColor.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier.padding(
                            horizontal = if (collapseForKeypad) 12.dp else AppSpacing.s200,
                            vertical = AppSpacing.s50
                        ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                    ) {
                        SignalStrengthBars(
                            bars = networkPillState.bars,
                            activeColor = pillTierColor,
                            inactiveColor = c.outline,
                            isMeasuring = networkPillState.tier == NetworkQualityTier.MEASURING,
                            reducedMotion = reducedMotion,
                            barWidth = 3.dp,
                            barSpacing = 2.dp,
                            maxHeight = 13.dp
                        )
                        Text(
                            text = networkPillState.label,
                            style = t.caption3,
                            color = pillTierColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        AnimatedVisibility(
                            visible = collapseForKeypad,
                            enter = fadeIn(AppMotion.stateSpec()),
                            exit = fadeOut(AppMotion.stateSpec())
                        ) {
                            val pillRightText = if (isOngoingTimerVisible) {
                                state.formattedDurationMmSs()
                            } else {
                                resolveActiveCallStatusLabel(
                                    phase = state.phase,
                                    statusDetail = state.statusDetail,
                                    onHoldLabel = stringResource(R.string.status_call_on_hold)
                                )
                            }
                            if (pillRightText.isNotBlank()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(1.dp)
                                            .height(12.dp)
                                            .background(c.outline)
                                    )
                                    Text(
                                        text = pillRightText,
                                        style = if (isOngoingTimerVisible) t.monoCaption else t.caption3,
                                        color = if (state.phase == CallPhase.ON_HOLD) c.warning else c.inkPrimary,
                                        maxLines = 1,
                                        modifier = Modifier.testTag("active_call_pill_timer")
                                    )
                                }
                            }
                        }
                    }
                }

                // Call Status & Live Timer Stack below pill (returns when dialpad closes)
                AnimatedVisibility(
                    visible = !collapseForKeypad,
                    enter = fadeIn(AppMotion.stateSpec()) + expandVertically(AppMotion.stateSpec()),
                    exit = fadeOut(AppMotion.stateSpec()) + shrinkVertically(AppMotion.stateSpec())
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Spacer(modifier = Modifier.height(if (isTwoPane) AppSpacing.s75 else AppSpacing.s100))

                        val statusLabel = resolveActiveCallStatusLabel(
                            phase = state.phase,
                            statusDetail = state.statusDetail,
                            onHoldLabel = stringResource(R.string.status_call_on_hold)
                        )
                        if (statusLabel.isNotBlank()) {
                            Text(
                                text = statusLabel,
                                style = t.body5,
                                color = if (state.phase == CallPhase.ON_HOLD) c.warning else c.inkSecondary,
                                modifier = Modifier.testTag("active_call_phase_status")
                            )
                        }

                        if (isOngoingTimerVisible) {
                            if (statusLabel.isNotBlank()) {
                                Spacer(modifier = Modifier.height(AppSpacing.s25))
                            }
                            Text(
                                text = state.formattedDurationMmSs(),
                                style = t.monoBody,
                                color = c.inkPrimary,
                                modifier = Modifier.testTag("active_call_status_timer")
                            )
                        }
                    }
                }

                AnimatedVisibility(
                    visible = state.conference.isConferenceActive && state.conference.canManageParticipants && !collapseForKeypad,
                    enter = fadeIn(AppMotion.stateSpec()) + expandVertically(AppMotion.stateSpec()),
                    exit = fadeOut(AppMotion.stateSpec()) + shrinkVertically(AppMotion.stateSpec())
                ) {
                    ConferenceManagePill(
                        participantCount = state.conference.participantCount,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showConferenceSheet = true
                        },
                        modifier = Modifier.padding(top = AppSpacing.s75)
                    )
                }

                AnimatedVisibility(
                    visible = state.isRecording,
                    enter = fadeIn(AppMotion.stateSpec()) + expandVertically(AppMotion.stateSpec()),
                    exit = fadeOut(AppMotion.stateSpec()) + shrinkVertically(AppMotion.stateSpec())
                ) {
                    LiveRecordingCaptureStrip(
                        isSimCall = state.isSimCall,
                        audioLevel = state.recordingAudioLevel,
                        sourceLabel = state.recordingSourceLabel,
                        isSilencedByOs = state.isRecordingSilencedByOs,
                        modifier = Modifier.padding(top = AppSpacing.s75)
                    )
                }

                AnimatedVisibility(
                    visible = state.conference.hasSecondaryCall,
                    enter = fadeIn(AppMotion.stateSpec()) + expandVertically(AppMotion.stateSpec()),
                    exit = fadeOut(AppMotion.stateSpec()) + shrinkVertically(AppMotion.stateSpec())
                ) {
                    SecondaryCallBanner(
                        conference = state.conference,
                        onSwap = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSwapCalls()
                        },
                        modifier = Modifier
                            .widthIn(max = 340.dp)
                            .padding(top = AppSpacing.s75)
                    )
                }
            }
        }

        val controlsOrKeypadContent: @Composable (Modifier, Boolean) -> Unit = { areaModifier, compact ->
            // Middle Controls Area: Weighted so bottom bar is NEVER pushed off screen
            AnimatedContent(
                targetState = state.isKeypadVisible,
                modifier = areaModifier,
                contentAlignment = Alignment.Center,
                label = "active_call_controls_or_keypad"
            ) { showKeypad ->
                if (showKeypad) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                        contentAlignment = Alignment.Center
                    ) {
                        InCallDtmfPad(
                            dtmfEntered = state.dtmfEntered,
                            onDigitPress = onSendDtmf,
                            compact = compact
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = if (compact) 340.dp else 310.dp),
                            verticalArrangement = Arrangement.spacedBy(if (compact) AppSpacing.s100 else AppSpacing.s200)
                        ) {
                        // Row 1: Record | Hold | Merge (when ready) / Add call
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            val isRecordAvailable = remember(state.isSimCall) {
                                !state.isSimCall || OemRecordingHelper.hasPrivilegedVoiceCallGrant(context)
                            }
                            val recordLabel = when {
                                state.isRecording -> state.formattedRecordingDuration()
                                state.recordingStandby -> "Standby"
                                else -> stringResource(R.string.action_record)
                            }
                            MinimalCallControlItem(
                                icon = PhosphorIcons.Record,
                                label = recordLabel,
                                active = state.isRecording || state.recordingStandby,
                                enabledVisual = isRecordAvailable,
                                activeBg = c.destructiveSoft,
                                activeTint = c.destructive,
                                isMonoLabel = state.isRecording,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onToggleRecording()
                                },
                                testTag = "call_record_button",
                                modifier = Modifier.weight(1f)
                            )

                            MinimalCallControlItem(
                                icon = if (state.isOnHold) PhosphorIcons.Play else PhosphorIcons.Pause,
                                label = stringResource(
                                    if (state.isOnHold) R.string.action_resume else R.string.action_hold
                                ),
                                active = state.isOnHold,
                                enabledVisual = isHoldAvailable,
                                activeBg = c.warningSoft,
                                activeTint = c.warning,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onToggleHold()
                                },
                                testTag = "call_hold_button",
                                modifier = Modifier.weight(1f)
                            )

                            if (state.conference.canMerge) {
                                MinimalCallControlItem(
                                    icon = PhosphorIcons.ShareNetwork,
                                    label = stringResource(R.string.conference_action_merge),
                                    active = true,
                                    activeBg = c.mintSoft,
                                    activeTint = c.mintOnSoft,
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onMergeCalls()
                                    },
                                    testTag = "call_merge_button",
                                    modifier = Modifier.weight(1f)
                                )
                            } else {
                                MinimalCallControlItem(
                                    icon = PhosphorIcons.Plus,
                                    label = stringResource(R.string.action_add_call),
                                    active = false,
                                    enabledVisual = isHoldAvailable && !state.conference.hasSecondaryCall,
                                    activeBg = c.mintSoft,
                                    activeTint = c.mintOnSoft,
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        showAddCallSheet = true
                                    },
                                    testTag = "call_add_button",
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        // Row 2: Mute | Noise cancel (aligned under 3-column grid)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            MinimalCallControlItem(
                                icon = if (state.isMuted) PhosphorIcons.MicrophoneSlash else PhosphorIcons.Microphone,
                                label = stringResource(
                                    if (state.isMuted) R.string.action_muted else R.string.action_mute
                                ),
                                active = state.isMuted,
                                activeBg = c.destructiveSoft,
                                activeTint = c.destructive,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onToggleMute()
                                },
                                testTag = "call_mute_button",
                                modifier = Modifier.weight(1f)
                            )
                            MinimalCallControlItem(
                                icon = PhosphorIcons.Waveform,
                                label = stringResource(R.string.action_noise_cancel),
                                active = state.isNoiseCancellationEnabled,
                                activeBg = c.mintSoft,
                                activeTint = c.mintOnSoft,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onToggleNoiseCancellation()
                                },
                                testTag = "call_noise_cancel_button",
                                modifier = Modifier.weight(1f)
                            )
                            val hasSavedNote = noteDraft.text.isNotBlank()
                            MinimalCallControlItem(
                                icon = PhosphorIcons.Note,
                                label = stringResource(R.string.action_note),
                                active = hasSavedNote || showNoteSheet,
                                activeBg = c.mintSoft,
                                activeTint = c.mintOnSoft,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    ActiveCallNoteStore.bindToCall(state, appContextForFlush = context)
                                    showNoteSheet = true
                                },
                                testTag = "call_note_button",
                                modifier = Modifier.weight(1f)
                            )
                        }
                        }
                    }
                }
            }
        }

        val bottomActionBarContent: @Composable (Boolean) -> Unit = { isTwoPane ->
            // Bottom Action Bar: Centered tight cluster (Speaker | End Call | Keypad) — shrinks smoothly when dialpad opens
            val secondaryButtonSize by animateDpAsState(
                targetValue = when {
                    isTwoPane -> 48.dp
                    state.isKeypadVisible -> 44.dp
                    else -> 52.dp
                },
                animationSpec = tween(durationMillis = if (reducedMotion) 0 else 180),
                label = "bottom_sec_btn_size"
            )
            val secondaryIconSize by animateDpAsState(
                targetValue = if (state.isKeypadVisible) 22.dp else 26.dp,
                animationSpec = tween(durationMillis = if (reducedMotion) 0 else 180),
                label = "bottom_sec_icon_size"
            )
            val endButtonSize by animateDpAsState(
                targetValue = when {
                    isTwoPane && state.isKeypadVisible -> 52.dp
                    isTwoPane -> 58.dp
                    state.isKeypadVisible -> 52.dp
                    else -> 64.dp
                },
                animationSpec = tween(durationMillis = if (reducedMotion) 0 else 180),
                label = "bottom_end_btn_size"
            )
            val endIconSize by animateDpAsState(
                targetValue = if (state.isKeypadVisible) 24.dp else 28.dp,
                animationSpec = tween(durationMillis = if (reducedMotion) 0 else 180),
                label = "bottom_end_icon_size"
            )
            val bottomSpacing by animateDpAsState(
                targetValue = if (state.isKeypadVisible || isTwoPane) 24.dp else 28.dp,
                animationSpec = tween(durationMillis = if (reducedMotion) 0 else 180),
                label = "bottom_row_spacing"
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = if (state.isKeypadVisible || isTwoPane) AppSpacing.s50 else AppSpacing.s100),
                horizontalArrangement = Arrangement.spacedBy(bottomSpacing, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BottomSecondaryControlButton(
                    icon = if (state.isSpeakerOn) PhosphorIcons.SpeakerHigh else PhosphorIcons.SpeakerLow,
                    contentDescription = if (state.isSpeakerOn) "Speaker on" else "Speaker off",
                    active = state.isSpeakerOn,
                    buttonSize = secondaryButtonSize,
                    iconSize = secondaryIconSize,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleSpeaker()
                    },
                    testTag = "call_speaker_button"
                )

                val endCallPolicy = LocalSurfaceEffectPolicy.current
                Box(
                    modifier = Modifier
                        .size(endButtonSize)
                        .then(
                            if (endCallPolicy.theme == AppSurfaceTheme.DEFAULT || endCallPolicy.theme == AppSurfaceTheme.FROSTED_GLASS) {
                                Modifier
                                    .clip(CircleShape)
                                    .background(c.destructive)
                            } else {
                                Modifier.clayInteractiveSurface(
                                    shape = CircleShape,
                                    baseColor = c.destructive,
                                    isDark = c.isDark,
                                    policy = endCallPolicy
                                )
                            }
                        )
                        .pressScale()
                        .clickable {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onHangup()
                        }
                        .testTag("call_end_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = PhosphorIcons.PhoneDisconnect,
                        contentDescription = stringResource(R.string.action_end_call),
                        tint = c.onAccent,
                        modifier = Modifier.size(endIconSize)
                    )
                }

                BottomSecondaryControlButton(
                    icon = PhosphorIcons.Keypad,
                    contentDescription = stringResource(R.string.action_keypad),
                    active = state.isKeypadVisible,
                    buttonSize = secondaryButtonSize,
                    iconSize = secondaryIconSize,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleKeypad()
                    },
                    testTag = "call_keypad_button"
                )
            }
        }

        BoxWithConstraints(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            val isLandscapeTwoPane = maxWidth >= LandscapeTwoPaneMinWidth && maxWidth > maxHeight
            if (isLandscapeTwoPane) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                        .padding(horizontal = AppSpacing.s200, vertical = AppSpacing.s50),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    topBarContent()
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(top = AppSpacing.s50),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s200),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(0.45f)
                                .fillMaxHeight(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState())
                                    .padding(horizontal = AppSpacing.s75, vertical = AppSpacing.s50),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                callerInfoContent(true)
                            }
                        }
                        Column(
                            modifier = Modifier
                                .weight(0.55f)
                                .fillMaxHeight(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            controlsOrKeypadContent(
                                Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                true
                            )
                            bottomActionBarContent(true)
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .widthIn(max = 500.dp)
                        .padding(horizontal = AppSpacing.s200, vertical = AppSpacing.s75),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    topBarContent()
                    callerInfoContent(false)
                    controlsOrKeypadContent(
                        Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        false
                    )
                    bottomActionBarContent(false)
                }
            }
        }

        if (isNearEar) {
            val shieldCd = stringResource(R.string.active_call_proximity_shield_cd)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .semantics { contentDescription = shieldCd }
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                event.changes.forEach { it.consume() }
                            }
                        }
                    }
                    .testTag("active_call_proximity_shield")
            )
        }
    }

    if (showNetworkQualitySheet) {
        val syncedPillState = remember(
            state.isSimCall,
            state.isWifiCalling,
            state.networkQuality.tier,
            state.networkQuality.bars,
            liveNetwork
        ) {
            resolveCallNetworkPill(
                isSimCall = state.isSimCall,
                isWifiCalling = state.isWifiCalling,
                tier = state.networkQuality.tier,
                liveNetwork = liveNetwork,
                bars = state.networkQuality.bars
            )
        }
        NetworkQualityDetailsSheet(
            quality = state.networkQuality.copy(
                tier = syncedPillState.tier,
                bars = syncedPillState.bars
            ),
            isSimCall = state.isSimCall,
            liveNetwork = liveNetwork,
            reducedMotion = reducedMotion,
            onDismiss = { showNetworkQualitySheet = false }
        )
    }

    if (showAddCallSheet) {
        AddCallDialerSheet(
            lineName = lineName,
            onDismiss = { showAddCallSheet = false },
            onDialNumber = { targetNumber ->
                showAddCallSheet = false
                onAddCall(targetNumber)
            }
        )
    }

    if (showConferenceSheet && state.conference.canManageParticipants) {
        ConferenceParticipantsSheet(
            isSimCall = state.isSimCall,
            conference = state.conference,
            onSeparateParticipant = onSeparateParticipant,
            onDisconnectParticipant = onDisconnectParticipant,
            onAddAnotherCaller = { showAddCallSheet = true },
            onDismiss = { showConferenceSheet = false }
        )
    }

    if (showNoteSheet) {
        ActiveCallNoteModalSheet(
            callerTitle = state.title,
            noteText = noteDraft.text,
            isSaving = noteDraft.isSaving,
            isSaved = noteDraft.isSaved,
            onNoteChange = { updated ->
                ActiveCallNoteStore.updateNoteText(context, state, updated)
            },
            onDismiss = {
                ActiveCallNoteStore.flushSave(context)
                showNoteSheet = false
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ActiveCallNoteModalSheet(
    callerTitle: String,
    noteText: String,
    isSaving: Boolean,
    isSaved: Boolean,
    onNoteChange: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = c.surface,
        contentColor = c.inkPrimary,
        shape = RoundedCornerShape(topStart = AppRadius.xxl, topEnd = AppRadius.xxl),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = AppSpacing.s100, bottom = AppSpacing.s50)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(c.outline)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = AppSpacing.s200)
                .padding(bottom = AppSpacing.s200),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.s100)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.call_note_sheet_title),
                        style = t.title2,
                        color = c.inkPrimary
                    )
                    Text(
                        text = callerTitle,
                        style = t.caption4,
                        color = c.inkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                val statusText = when {
                    isSaving -> stringResource(R.string.call_note_saving_status)
                    isSaved && noteText.isNotBlank() -> stringResource(R.string.call_note_saved_status)
                    else -> stringResource(R.string.call_note_autosave_hint)
                }
                val isPositiveStatus = isSaved && noteText.isNotBlank() && !isSaving
                Surface(
                    shape = CircleShape,
                    color = if (isPositiveStatus) c.mintSoft else c.surfaceMuted,
                    border = BorderStroke(1.dp, if (isPositiveStatus) c.mint.copy(alpha = 0.35f) else c.outline)
                ) {
                    Text(
                        text = statusText,
                        style = t.caption5,
                        color = if (isPositiveStatus) c.mintOnSoft else c.inkSecondary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            OutlinedTextField(
                value = noteText,
                onValueChange = onNoteChange,
                placeholder = {
                    Text(
                        text = stringResource(R.string.call_note_placeholder),
                        style = t.body5,
                        color = c.inkTertiary
                    )
                },
                textStyle = t.body5.copy(color = c.inkPrimary),
                minLines = 4,
                maxLines = 8,
                shape = RoundedCornerShape(AppRadius.xl),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = c.mint,
                    unfocusedBorderColor = c.outline,
                    focusedContainerColor = c.surfaceMuted,
                    unfocusedContainerColor = c.surfaceMuted,
                    cursorColor = c.mint
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("active_call_note_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (noteText.isNotBlank()) {
                    TextButton(
                        onClick = { onNoteChange("") },
                        modifier = Modifier.testTag("active_call_note_clear_button")
                    ) {
                        Text(
                            text = stringResource(R.string.call_note_clear),
                            style = t.buttonSm,
                            color = c.destructive
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.width(1.dp))
                }

                Button(
                    onClick = onDismiss,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = c.mint,
                        contentColor = c.onAccent
                    ),
                    modifier = Modifier.testTag("active_call_note_done_button")
                ) {
                    Text(
                        text = stringResource(R.string.action_done),
                        style = t.buttonSm
                    )
                }
            }
        }
    }
}

@Composable
private fun MinimalCallControlItem(
    icon: ImageVector,
    label: String,
    active: Boolean,
    activeBg: Color,
    activeTint: Color,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
    enabledVisual: Boolean = true,
    isMonoLabel: Boolean = false
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val bgColor by animateColorAsState(
        targetValue = if (active) activeBg else Color.Transparent,
        animationSpec = AppMotion.stateSpec(),
        label = "minimal_control_bg"
    )
    val iconColor by animateColorAsState(
        targetValue = if (active) activeTint else c.inkPrimary,
        animationSpec = AppMotion.stateSpec(),
        label = "minimal_control_icon"
    )

    Column(
        modifier = modifier
            .alpha(if (enabledVisual) 1f else 0.40f)
            .clip(RoundedCornerShape(AppRadius.xl))
            .pressScale()
            .clickable(onClick = onClick)
            .padding(vertical = AppSpacing.s75)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(AppSpacing.s75)
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(bgColor),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = iconColor,
                modifier = Modifier.size(26.dp)
            )
        }
        Text(
            text = label,
            style = if (isMonoLabel) t.monoCaption else t.caption4,
            color = if (active) activeTint else c.inkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun BottomSecondaryControlButton(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    buttonSize: Dp,
    iconSize: Dp,
    onClick: () -> Unit,
    testTag: String
) {
    val c = LocalAppColors.current
    val bg by animateColorAsState(
        targetValue = if (active) c.mintSoft else Color.Transparent,
        animationSpec = AppMotion.stateSpec(),
        label = "bottom_sec_bg"
    )
    val tint by animateColorAsState(
        targetValue = if (active) c.mintOnSoft else c.inkPrimary,
        animationSpec = AppMotion.stateSpec(),
        label = "bottom_sec_tint"
    )
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(buttonSize)
            .clip(CircleShape)
            .background(bg)
            .pressScale()
            .clickable(onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
private fun ActiveStatePill(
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

@Composable
private fun InCallDtmfPad(
    dtmfEntered: String,
    onDigitPress: (Char) -> Unit,
    compact: Boolean = false
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val haptics = LocalHapticFeedback.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 280.dp)
            .padding(vertical = if (compact) AppSpacing.s25 else AppSpacing.s50),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(if (compact) AppSpacing.s50 else AppSpacing.s75)
    ) {
        Text(
            text = dtmfEntered.ifEmpty { "Enter DTMF tones" },
            style = t.monoBodySm,
            color = if (dtmfEntered.isEmpty()) c.inkTertiary else c.inkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("in_call_dtmf_display")
        )
        InCallDtmfRows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                row.forEach { digit ->
                    Surface(
                        modifier = Modifier
                            .size(if (compact) 48.dp else 52.dp)
                            .pressScale()
                            .clip(CircleShape)
                            .semantics { contentDescription = "DTMF key $digit" }
                            .clickable {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onDigitPress(digit)
                            }
                            .testTag("in_call_dtmf_$digit"),
                        shape = CircleShape,
                        color = c.surfaceMuted,
                        border = BorderStroke(1.dp, c.outline)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = digit.toString(),
                                style = t.title1,
                                color = c.inkPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddCallDialerSheet(
    lineName: String,
    onDismiss: () -> Unit,
    onDialNumber: (String) -> Unit
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var enteredNumber by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = c.surface,
        contentColor = c.inkPrimary,
        shape = RoundedCornerShape(topStart = AppRadius.xxl, topEnd = AppRadius.xxl),
        modifier = Modifier.testTag("add_call_dialer_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = AppSpacing.s300, vertical = AppSpacing.s100),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(AppSpacing.s200)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(AppSpacing.s25)
            ) {
                Text(
                    text = stringResource(R.string.action_add_call),
                    style = t.heading6,
                    color = c.inkPrimary
                )
                Text(
                    text = stringResource(R.string.conference_add_sheet_hint),
                    style = t.caption4,
                    color = c.inkSecondary,
                    textAlign = TextAlign.Center
                )
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(AppRadius.xl),
                color = c.surfaceMuted,
                border = BorderStroke(1.dp, c.outline)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppSpacing.s200, vertical = AppSpacing.s100),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = enteredNumber.ifEmpty { "Enter number" },
                        style = t.monoHeading,
                        color = if (enteredNumber.isEmpty()) c.inkTertiary else c.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (enteredNumber.isNotEmpty()) {
                        IconButton(
                            onClick = { enteredNumber = enteredNumber.dropLast(1) },
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = PhosphorIcons.Backspace,
                                contentDescription = "Delete digit",
                                tint = c.inkSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            InCallDtmfRows.forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    row.forEach { digit ->
                        Surface(
                            modifier = Modifier
                                .size(58.dp)
                                .pressScale()
                                .clip(CircleShape)
                                .clickable {
                                    if (enteredNumber.length < 24) {
                                        enteredNumber += digit
                                    }
                                },
                            shape = CircleShape,
                            color = c.surfaceMuted,
                            border = BorderStroke(1.dp, c.outline)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = digit.toString(),
                                    style = t.monoHeading,
                                    color = c.inkPrimary
                                )
                            }
                        }
                    }
                }
            }

            Button(
                onClick = {
                    val cleaned = enteredNumber.trim()
                    if (cleaned.isNotEmpty()) {
                        onDialNumber(cleaned)
                    }
                },
                enabled = enteredNumber.isNotBlank(),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = c.mint,
                    contentColor = c.onAccent
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("add_call_confirm_button")
            ) {
                Icon(
                    imageVector = PhosphorIcons.PhoneFilled,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(AppSpacing.s75))
                Text(
                    text = "Call via $lineName",
                    style = t.buttonMd
                )
            }

            Spacer(modifier = Modifier.height(AppSpacing.s100))
        }
    }
}

private fun signalTierColor(tier: NetworkQualityTier, fallbackInk: Color): Color = when (tier) {
    NetworkQualityTier.EXCELLENT -> SignalExcellentGreen
    NetworkQualityTier.GOOD -> SignalGoodMint
    NetworkQualityTier.FAIR -> SignalFairAmber
    NetworkQualityTier.POOR, NetworkQualityTier.DISCONNECTED -> SignalPoorRed
    NetworkQualityTier.MEASURING -> fallbackInk
}

@Composable
private fun SignalStrengthBars(
    bars: Int,
    activeColor: Color,
    inactiveColor: Color,
    isMeasuring: Boolean,
    reducedMotion: Boolean,
    barWidth: Dp = 4.dp,
    barSpacing: Dp = 2.5.dp,
    maxHeight: Dp = 16.dp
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
                    else -> inactiveColor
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
    liveNetwork: LiveDeviceNetworkStatus,
    reducedMotion: Boolean,
    onDismiss: () -> Unit
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val tierColor = signalTierColor(quality.tier, c.inkSecondary)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = c.surface,
        contentColor = c.inkPrimary,
        shape = RoundedCornerShape(topStart = AppRadius.xxl, topEnd = AppRadius.xxl),
        modifier = Modifier.testTag("network_quality_details_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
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
                        color = c.inkPrimary
                    )
                    Spacer(modifier = Modifier.height(AppSpacing.s25))
                    Text(
                        text = if (isSimCall) "Native cellular voice connection"
                        else stringResource(R.string.network_quality_subtitle),
                        style = t.caption5,
                        color = c.inkSecondary
                    )
                }

                Surface(
                    shape = RoundedCornerShape(AppRadius.xl),
                    color = c.surfaceMuted,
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
                            inactiveColor = c.outline,
                            isMeasuring = quality.tier == NetworkQualityTier.MEASURING,
                            reducedMotion = reducedMotion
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
                                    color = c.inkSecondary
                                )
                            }
                        }
                    }
                }
            }

            if (isSimCall) {
                CarrierSignalStatusCard(
                    quality = quality,
                    liveNetwork = liveNetwork
                )
            } else {
                NetworkDiagnosticsGraphCard(
                    quality = quality,
                    reducedMotion = reducedMotion
                )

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

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(AppRadius.xl),
                color = c.surfaceMuted,
                border = BorderStroke(1.dp, c.outline)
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
                            color = c.inkSecondary
                        )
                        Text(
                            text = if (isSimCall) {
                                if (quality.isWifiCalling) "VoWiFi" else liveNetwork.cellularTechLabel
                            } else {
                                quality.codecLabel
                            },
                            style = t.monoCaption,
                            color = c.inkPrimary
                        )
                    }
                    HorizontalDivider(color = c.outline)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.network_metric_transport),
                            style = t.caption5,
                            color = c.inkSecondary
                        )
                        Text(
                            text = if (isSimCall) {
                                if (quality.isWifiCalling) "VoWiFi • Wi-Fi Calling"
                                else "Cellular • ${liveNetwork.cellularTechLabel}"
                            } else {
                                "${liveNetwork.transportLabel} • SIP"
                            },
                            style = t.monoCaption,
                            color = c.inkPrimary
                        )
                    }
                    if (!isSimCall && quality.encryptionLabel.isNotBlank()) {
                        HorizontalDivider(color = c.outline)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.network_metric_encryption),
                                style = t.caption5,
                                color = c.inkSecondary
                            )
                            Text(
                                text = quality.encryptionLabel,
                                style = t.monoCaption,
                                color = if (quality.encryptionLabel.contains("SRTP", ignoreCase = true) ||
                                    quality.encryptionLabel.contains("TLS", ignoreCase = true)
                                ) {
                                    c.mintOnSoft
                                } else {
                                    c.inkPrimary
                                },
                                modifier = Modifier.testTag("metric_encryption_value")
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(AppSpacing.s100))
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
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(AppRadius.xl),
        color = c.surfaceMuted,
        border = BorderStroke(1.dp, c.outline)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = AppSpacing.s200, vertical = AppSpacing.s100),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.s50)
        ) {
            Text(
                text = label,
                style = t.caption5,
                color = c.inkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = t.monoBody,
                color = c.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag(testTag)
            )
        }
    }
}

@Composable
private fun rememberLiveDeviceNetworkStatus(context: Context): LiveDeviceNetworkStatus {
    var status by remember(context) { mutableStateOf(readCurrentNetworkStatus(context)) }

    DisposableEffect(context) {
        val cm = runCatching {
            context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        }.getOrNull()
        if (cm == null) {
            return@DisposableEffect onDispose {}
        }
        val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
        var isActive = true
        val refreshOnMain = {
            mainHandler.post {
                if (isActive) {
                    status = readCurrentNetworkStatus(context)
                }
            }
        }
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                refreshOnMain()
            }

            override fun onLost(network: Network) {
                refreshOnMain()
            }

            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                refreshOnMain()
            }
        }
        runCatching { cm.registerDefaultNetworkCallback(callback) }
            .onFailure { err ->
                com.clros.security.SecureLogger.w(
                    "ActiveCallScreen",
                    "Unable to register network callback during call",
                    err
                )
            }
        onDispose {
            isActive = false
            mainHandler.removeCallbacksAndMessages(null)
            runCatching { cm.unregisterNetworkCallback(callback) }
        }
    }

    // Periodically refresh cellular & Wi-Fi signal strength so SIM call quality bars stay live
    LaunchedEffect(context) {
        while (true) {
            delay(3000L)
            status = readCurrentNetworkStatus(context)
        }
    }
    return status
}

@SuppressLint("MissingPermission")
private fun readCurrentNetworkStatus(context: Context): LiveDeviceNetworkStatus {
    val caps = runCatching {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val active = cm?.activeNetwork
        active?.let { cm.getNetworkCapabilities(it) }
    }.getOrNull()
    val hasInternet = runCatching {
        caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    }.getOrDefault(false)

    val transport = when {
        !hasInternet || caps == null -> "Offline"
        runCatching { caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) }.getOrDefault(false) -> "WiFi"
        runCatching { caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) }.getOrDefault(false) -> "Cellular"
        runCatching { caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) }.getOrDefault(false) -> "Ethernet"
        else -> "Network"
    }

    val wifiSignalLevel = if (
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
        caps != null &&
        runCatching { caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) }.getOrDefault(false)
    ) {
        val rssi = runCatching { caps.signalStrength }.getOrDefault(NetworkCapabilities.SIGNAL_STRENGTH_UNSPECIFIED)
        if (rssi != NetworkCapabilities.SIGNAL_STRENGTH_UNSPECIFIED && rssi < 0) {
            when {
                rssi >= -55 -> 4
                rssi >= -67 -> 3
                rssi >= -78 -> 2
                else -> 1
            }
        } else {
            null
        }
    } else {
        null
    }

    val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
    val cellularSignalLevel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        runCatching {
            tm?.signalStrength?.level?.coerceIn(0, 4)
        }.getOrNull()
    } else {
        null
    }

    val cellTech = runCatching {
        val hasPhoneState = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPhoneState || tm == null) return@runCatching "Cellular"
        when (tm.dataNetworkType) {
            TelephonyManager.NETWORK_TYPE_NR -> "5G"
            TelephonyManager.NETWORK_TYPE_LTE -> "4G VoLTE"
            TelephonyManager.NETWORK_TYPE_HSPAP,
            TelephonyManager.NETWORK_TYPE_HSPA,
            TelephonyManager.NETWORK_TYPE_HSDPA,
            TelephonyManager.NETWORK_TYPE_HSUPA,
            TelephonyManager.NETWORK_TYPE_UMTS -> "3G"
            TelephonyManager.NETWORK_TYPE_EDGE,
            TelephonyManager.NETWORK_TYPE_GPRS,
            TelephonyManager.NETWORK_TYPE_GSM -> "2G"
            else -> "Cellular"
        }
    }.getOrDefault("Cellular")

    return LiveDeviceNetworkStatus(
        isConnected = hasInternet,
        transportLabel = transport,
        cellularTechLabel = cellTech,
        cellularSignalLevel = cellularSignalLevel,
        wifiSignalLevel = wifiSignalLevel
    )
}

private suspend fun loadActiveContactBitmap(context: Context, photoUri: String?): Bitmap? {
    val cleanUri = photoUri?.takeIf { it.isNotBlank() } ?: return null
    val edge = maxOf(com.clros.data.DevicePerformanceProfile.current.avatarMaxEdgePx, 256)
    return com.clros.ui.components.ContactPhotoCache.load(context, cleanUri, maxEdgePx = edge)
}

@Composable
private fun LiveRecordingCaptureStrip(
    isSimCall: Boolean,
    audioLevel: Float,
    sourceLabel: String,
    isSilencedByOs: Boolean,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val displaySource = sourceLabel.ifBlank {
        if (isSimCall) "SIM Mic" else "SIP Two-Way"
    }

    val containerColor = if (isSilencedByOs) c.warningSoft else c.surfaceMuted
    val borderColor = if (isSilencedByOs) c.warning.copy(alpha = 0.55f) else c.outline
    val labelColor = if (isSilencedByOs) c.warning else c.inkSecondary

    Surface(
        modifier = modifier.testTag("active_call_recording_level_strip"),
        shape = CircleShape,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s50),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
        ) {
            if (isSilencedByOs) {
                Icon(
                    imageVector = PhosphorIcons.MicrophoneSlash,
                    contentDescription = "Recording silenced by OS",
                    tint = c.warning,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "Muted by OS · Try Speaker",
                    style = t.caption3,
                    color = c.warning,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            } else if (isSimCall) {
                RecordingVoiceLevelBars(
                    level = audioLevel,
                    activeColor = c.destructive,
                    inactiveColor = c.outline
                )
                Text(
                    text = displaySource,
                    style = t.monoCaption,
                    color = labelColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(c.destructive)
                )
                Text(
                    text = displaySource,
                    style = t.monoCaption,
                    color = labelColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun RecordingVoiceLevelBars(
    level: Float,
    activeColor: Color,
    inactiveColor: Color
) {
    val reducedMotion = AppMotion.isReducedMotion(LocalContext.current)
    val clamped = level.coerceIn(0f, 1f)
    val barWeights = remember { listOf(0.55f, 0.85f, 1.0f, 0.8f, 0.5f) }
    val barThresholds = remember { listOf(0.06f, 0.16f, 0.28f, 0.45f, 0.65f) }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier
            .height(14.dp)
            .testTag("active_call_recording_level_bars")
    ) {
        barWeights.forEachIndexed { idx, weight ->
            val targetHeight = (3f + (11f * clamped * weight)).coerceIn(3f, 14f).dp
            val animatedHeight by animateDpAsState(
                targetValue = targetHeight,
                animationSpec = tween(durationMillis = if (reducedMotion) 0 else 95),
                label = "rec_bar_$idx"
            )
            val isLit = clamped >= barThresholds[idx]
            Box(
                modifier = Modifier
                    .width(2.5.dp)
                    .height(animatedHeight)
                    .clip(RoundedCornerShape(1.5.dp))
                    .background(if (isLit) activeColor else inactiveColor)
            )
        }
    }
}

/**
 * Resolves the concise status text shown beneath the signal quality pill (and beside the pill
 * while the in-call keypad is open). Avoids repeating the carrier/account name already shown in
 * the top "Calling via <Line>" row, and returns an empty string during [CallPhase.CONNECTED] so
 * only the live call timer is displayed once answered.
 */
internal fun resolveActiveCallStatusLabel(
    phase: CallPhase,
    statusDetail: String,
    onHoldLabel: String
): String = when (phase) {
    CallPhase.OUTGOING_CALLING -> if (statusDetail.trim().startsWith("Ringing", ignoreCase = true)) {
        "Ringing…"
    } else {
        "Calling…"
    }
    CallPhase.ON_HOLD -> onHoldLabel
    CallPhase.CONNECTED -> ""
    else -> statusDetail
}

