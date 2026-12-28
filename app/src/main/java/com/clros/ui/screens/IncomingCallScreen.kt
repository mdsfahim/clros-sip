package com.clros.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clros.R
import com.clros.data.BangladeshNumberUtils
import com.clros.data.SecureSessionStore
import com.clros.sip.CallUiState
import com.clros.ui.components.CallerAvatarResolver
import com.clros.ui.components.CallerWaveAvatar
import com.clros.ui.theme.AppMotion
import com.clros.ui.theme.AppRadius
import com.clros.ui.theme.AppSpacing
import com.clros.ui.theme.AppSurfaceTheme
import com.clros.ui.theme.LocalAppColors
import com.clros.ui.theme.LocalAppTextStyles
import com.clros.ui.theme.LocalSurfaceEffectPolicy
import com.clros.ui.theme.PhosphorIcons
import com.clros.ui.theme.pressScale
import com.clros.ui.theme.surfaceAmbientBackground
import com.clros.ui.theme.surfaceChromeBackground
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val QuickReplyPresets = listOf(
    "I'll call you right back.",
    "In a meeting right now, please text me.",
    "On my way.",
    "Can't talk right now. What's up?"
)

/**
 * Full-screen Incoming Call UI following the user's clean minimalist mockup and CLros Sip flat
 * Light/Dark surface tokens.
 *
 * Features:
 * - Centered 96dp caller avatar (contact photo bitmap when available, else crisp silhouette).
 * - Contact name + monospaced phone number + optional Bangladesh carrier pill.
 * - Miniature notched SIM/SIP card pill showing system SIM display name or custom SIP name /
 *   `SIP X (<last3>)` when unnamed.
 * - 3-column swipe-up bottom deck: Decline (left), Mint Answer (center, gentle upward bounce),
 *   Message (right, opens Quick Reply SMS sheet).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IncomingCallScreen(
    state: CallUiState,
    onMuteRinger: () -> Unit,
    onSwipeReceive: () -> Unit,
    onSwipeDecline: () -> Unit,
    onReplyWithMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val reducedMotion = remember(context) { AppMotion.isReducedMotion(context) }

    var showQuickReplySheet by remember { mutableStateOf(false) }

    val contactBitmap by produceState<Bitmap?>(initialValue = null, key1 = state.photoUri) {
        value = loadIncomingContactPhoto(context, state.photoUri)
    }

    val carrierBadge = remember(state.remoteNumber) {
        BangladeshNumberUtils.detectOperatorBadge(state.remoteNumber)
    }

    val lineName = remember(state.isSimCall, state.accountSlot, state.accountLabel) {
        resolveCallLineDisplayName(state)
    }

    val hasContactName = state.displayName.isNotBlank()
    val primaryTitle = if (hasContactName) state.displayName else state.remoteNumber.ifBlank { "Unknown" }

    // Idle gentle upward bounce on Answer button (disabled under reduced motion)
    val answerIdleBouncePx = if (reducedMotion) {
        0f
    } else {
        val transition = rememberInfiniteTransition(label = "incoming_answer_bounce")
        val bounce by transition.animateFloat(
            initialValue = 0f,
            targetValue = with(density) { -8.dp.toPx() },
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 900, easing = AppMotion.EaseOutExpo),
                repeatMode = RepeatMode.Reverse
            ),
            label = "answer_bounce_y"
        )
        bounce
    }

    val chevronAlpha = if (reducedMotion) {
        0.55f
    } else {
        val transition = rememberInfiniteTransition(label = "incoming_chevron_alpha")
        val a by transition.animateFloat(
            initialValue = 0.25f,
            targetValue = 0.70f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 850, easing = AppMotion.EaseOutExpo),
                repeatMode = RepeatMode.Reverse
            ),
            label = "chevron_pulse"
        )
        a
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .surfaceAmbientBackground()
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 460.dp)
                .padding(
                    start = AppSpacing.s300,
                    end = AppSpacing.s300,
                    top = AppSpacing.s600,
                    bottom = AppSpacing.s500
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top section: Centered Caller Identity + SIM/SIP Pill
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = AppSpacing.s100),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // 96dp wave-motif caller avatar
                val isSpamCaller = remember(state.remoteNumber, state.isSuspectedSpam) {
                    state.isSuspectedSpam || runCatching {
                        SecureSessionStore(context.applicationContext).isNumberMarkedSpam(state.remoteNumber)
                    }.getOrDefault(false)
                }
                val avatarSpec = remember(hasContactName, state.displayName, isSpamCaller) {
                    CallerAvatarResolver.resolve(
                        isSavedContact = hasContactName && !state.isCallerIdName,
                        displayName = state.displayName,
                        isBlockedOrSpam = isSpamCaller
                    )
                }
                CallerWaveAvatar(
                    spec = avatarSpec,
                    seedKey = state.displayName.ifBlank { state.remoteNumber },
                    size = 96.dp,
                    photoBitmap = contactBitmap,
                    contentDescriptionText = "Caller avatar",
                    modifier = Modifier.border(
                        width = if (isSpamCaller) 2.dp else 1.dp,
                        color = if (isSpamCaller) c.destructive else c.outline,
                        shape = CircleShape
                    )
                )

                if (isSpamCaller) {
                    Spacer(modifier = Modifier.height(AppSpacing.s100))
                    Surface(
                        shape = RoundedCornerShape(AppRadius.xl),
                        color = c.destructiveSoft,
                        border = BorderStroke(1.dp, c.destructive.copy(alpha = 0.45f)),
                        modifier = Modifier.testTag("incoming_call_spam_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s50),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s50)
                        ) {
                            Icon(
                                imageVector = PhosphorIcons.Prohibit,
                                contentDescription = null,
                                tint = c.destructive,
                                modifier = Modifier.size(16.dp)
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
                    Spacer(modifier = Modifier.height(AppSpacing.s100))
                    Surface(
                        shape = CircleShape,
                        color = c.mintSoft,
                        modifier = Modifier.testTag("incoming_call_caller_id_badge")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s25),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s25)
                        ) {
                            Icon(
                                imageVector = PhosphorIcons.ShieldCheck,
                                contentDescription = null,
                                tint = c.mintOnSoft,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = stringResource(R.string.caller_id_badge_label),
                                style = t.caption3,
                                color = c.mintOnSoft
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(AppSpacing.s200))

                // Contact Name / Caller ID Name (or Phone Number if unsaved)
                Text(
                    text = primaryTitle,
                    style = if (hasContactName) t.heading4 else t.monoHeading,
                    color = if (isSpamCaller) c.destructive else c.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("incoming_call_title")
                )

                if (state.secondaryCallerIdName.isNotBlank()) {
                    Spacer(modifier = Modifier.height(AppSpacing.s50))
                    Surface(
                        shape = CircleShape,
                        color = c.mintSoft,
                        modifier = Modifier.testTag("incoming_call_truecaller_name")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s25),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s25)
                        ) {
                            Icon(
                                imageVector = PhosphorIcons.ShieldCheck,
                                contentDescription = null,
                                tint = c.mintOnSoft,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = stringResource(
                                    R.string.caller_id_truename_pill_format,
                                    state.secondaryCallerIdName
                                ),
                                style = t.caption3,
                                color = c.mintOnSoft,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Phone Number subtitle (shown whenever saved contact or Caller ID resolved a name)
                if (hasContactName && state.remoteNumber.isNotBlank()) {
                    Spacer(modifier = Modifier.height(AppSpacing.s75))
                    Text(
                        text = state.remoteNumber,
                        style = t.monoBody,
                        color = c.inkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }

                if (state.callerIdAddress.isNotBlank()) {
                    Spacer(modifier = Modifier.height(AppSpacing.s50))
                    Text(
                        text = state.callerIdAddress,
                        style = t.caption4,
                        color = c.inkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }

                if (carrierBadge != null) {
                    Spacer(modifier = Modifier.height(AppSpacing.s75))
                    Surface(
                        shape = CircleShape,
                        color = c.surfaceMuted,
                        border = BorderStroke(1.dp, c.outline)
                    ) {
                        Text(
                            text = carrierBadge,
                            style = t.caption4,
                            color = c.inkSecondary,
                            modifier = Modifier.padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s25)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(AppSpacing.s200))

                // Miniature notched SIM/SIP pill: "via <SIM/SIP Name>"
                val surfacePolicy = LocalSurfaceEffectPolicy.current
                val isDefaultSurface = surfacePolicy.theme == AppSurfaceTheme.DEFAULT
                Surface(
                    shape = CircleShape,
                    color = if (isDefaultSurface) c.surfaceMuted else Color.Transparent,
                    border = if (isDefaultSurface) BorderStroke(1.dp, c.outline) else null,
                    modifier = Modifier
                        .surfaceChromeBackground(
                            shape = CircleShape,
                            baseColor = c.surfaceMuted,
                            colors = c,
                            policy = surfacePolicy
                        )
                        .testTag("incoming_call_line_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = AppSpacing.s200, vertical = AppSpacing.s75),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                    ) {
                        NotchedLineCardGlyph(
                            isSim = state.isSimCall,
                            slot = state.accountSlot,
                            tint = c.inkPrimary
                        )
                        Text(
                            text = "via $lineName",
                            style = t.caption2,
                            color = c.inkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Bottom section: Repositioned Mute/Muted toggle pill in mid-lower gap cleanly clear of Answer button
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val isMutedState = state.isRingerMuted
                val mutePolicy = LocalSurfaceEffectPolicy.current
                val muteDefault = mutePolicy.theme == AppSurfaceTheme.DEFAULT
                Surface(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .then(
                            if (isMutedState || muteDefault) {
                                Modifier
                            } else {
                                Modifier.surfaceChromeBackground(
                                    shape = CircleShape,
                                    baseColor = c.surfaceMuted,
                                    colors = c,
                                    policy = mutePolicy
                                )
                            }
                        )
                        .clip(CircleShape)
                        .pressScale()
                        .clickable {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onMuteRinger()
                        }
                        .testTag("incoming_call_mute_button"),
                    shape = CircleShape,
                    color = when {
                        isMutedState -> c.warningSoft
                        muteDefault -> c.surfaceMuted
                        else -> Color.Transparent
                    },
                    border = when {
                        isMutedState -> BorderStroke(1.5.dp, c.warning)
                        muteDefault -> BorderStroke(1.dp, c.outline)
                        else -> null
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(
                            horizontal = AppSpacing.s300,
                            vertical = AppSpacing.s100
                        ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                    ) {
                        Icon(
                            imageVector = if (isMutedState) PhosphorIcons.BellSlash else PhosphorIcons.Bell,
                            contentDescription = stringResource(
                                if (isMutedState) R.string.action_muted_ringtone else R.string.action_mute_ringtone
                            ),
                            tint = if (isMutedState) c.warning else c.inkPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(
                                if (isMutedState) R.string.action_muted_ringtone else R.string.action_mute_ringtone
                            ),
                            style = t.buttonSm,
                            color = if (isMutedState) c.warning else c.inkPrimary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(44.dp))

                // Centered 3-column Swipe-Up Action Deck (Decline | Answer | Message) — natural physics
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.Bottom
                ) {
                    // Left Column: Decline
                    VerticalSwipeActionColumn(
                        label = stringResource(R.string.action_decline),
                        armedLabel = stringResource(R.string.action_release_to_decline),
                        icon = PhosphorIcons.PhoneDisconnect,
                        iconContentDescription = stringResource(R.string.action_decline),
                        iconTint = c.destructive,
                        buttonColor = c.surface,
                        buttonBorderColor = c.outline,
                        accentColor = c.destructive,
                        circleSize = 52.dp,
                        iconSize = 22.dp,
                        columnWidth = 76.dp,
                        maxTravel = 88.dp,
                        triggerDistance = 46.dp,
                        idleBouncePx = 0f,
                        chevronAlpha = chevronAlpha,
                        isPrimary = false,
                        resetAfterTrigger = false,
                        reducedMotion = reducedMotion,
                        testTag = "incoming_call_decline_button",
                        onTrigger = onSwipeDecline
                    )

                    // Center Column: Large 76dp Mint Answer button
                    VerticalSwipeActionColumn(
                        label = stringResource(R.string.action_slide_up_to_answer),
                        armedLabel = stringResource(R.string.action_release_to_answer),
                        icon = PhosphorIcons.PhoneFilled,
                        iconContentDescription = stringResource(R.string.action_answer),
                        iconTint = c.onAccent,
                        buttonColor = c.mint,
                        buttonBorderColor = null,
                        accentColor = c.mint,
                        circleSize = 76.dp,
                        iconSize = 32.dp,
                        columnWidth = 104.dp,
                        maxTravel = 104.dp,
                        triggerDistance = 52.dp,
                        idleBouncePx = answerIdleBouncePx,
                        chevronAlpha = chevronAlpha,
                        isPrimary = true,
                        resetAfterTrigger = false,
                        reducedMotion = reducedMotion,
                        testTag = "incoming_call_answer_button",
                        onTrigger = onSwipeReceive
                    )

                    // Right Column: Message quick-reply (resets smoothly after opening sheet)
                    VerticalSwipeActionColumn(
                        label = stringResource(R.string.action_message),
                        armedLabel = stringResource(R.string.action_release_to_message),
                        icon = PhosphorIcons.ChatCircleText,
                        iconContentDescription = stringResource(R.string.action_message),
                        iconTint = c.inkPrimary,
                        buttonColor = c.surface,
                        buttonBorderColor = c.outline,
                        accentColor = c.mint,
                        circleSize = 52.dp,
                        iconSize = 22.dp,
                        columnWidth = 76.dp,
                        maxTravel = 88.dp,
                        triggerDistance = 46.dp,
                        idleBouncePx = 0f,
                        chevronAlpha = chevronAlpha,
                        isPrimary = false,
                        resetAfterTrigger = true,
                        reducedMotion = reducedMotion,
                        testTag = "incoming_call_message_button",
                        onTrigger = { showQuickReplySheet = true }
                    )
                }
            }
        }
    }

    if (showQuickReplySheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showQuickReplySheet = false },
            sheetState = sheetState,
            containerColor = c.surface,
            contentColor = c.inkPrimary,
            shape = RoundedCornerShape(topStart = AppRadius.xxl, topEnd = AppRadius.xxl),
            modifier = Modifier.testTag("incoming_quick_reply_sheet")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = AppSpacing.s300, vertical = AppSpacing.s100),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.s75)
            ) {
                Text(
                    text = stringResource(R.string.incoming_quick_reply_title),
                    style = t.heading6,
                    color = c.inkPrimary
                )
                Text(
                    text = stringResource(R.string.incoming_quick_reply_subtitle),
                    style = t.caption5,
                    color = c.inkSecondary
                )
                Spacer(modifier = Modifier.height(AppSpacing.s50))

                QuickReplyPresets.forEachIndexed { idx, preset ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(AppRadius.xl))
                            .pressScale()
                            .clickable {
                                showQuickReplySheet = false
                                onReplyWithMessage(preset)
                            }
                            .testTag("quick_reply_option_$idx"),
                        shape = RoundedCornerShape(AppRadius.xl),
                        color = c.surfaceMuted,
                        border = BorderStroke(1.dp, c.outline)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = AppSpacing.s200, vertical = AppSpacing.s100),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s100)
                        ) {
                            Icon(
                                imageVector = PhosphorIcons.ChatCircleText,
                                contentDescription = null,
                                tint = c.mintOnSoft,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = preset,
                                style = t.body5,
                                color = c.inkPrimary
                            )
                        }
                    }
                }

                HorizontalDivider(
                    color = c.outline,
                    modifier = Modifier.padding(vertical = AppSpacing.s50)
                )

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(AppRadius.xl))
                        .pressScale()
                        .clickable {
                            showQuickReplySheet = false
                            onReplyWithMessage("")
                        }
                        .testTag("quick_reply_custom"),
                    shape = RoundedCornerShape(AppRadius.xl),
                    color = c.mintSoft,
                    border = BorderStroke(1.dp, c.mint.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AppSpacing.s200, vertical = AppSpacing.s100),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = PhosphorIcons.PencilSimple,
                            contentDescription = null,
                            tint = c.mintOnSoft,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(AppSpacing.s75))
                        Text(
                            text = stringResource(R.string.incoming_quick_reply_custom),
                            style = t.buttonSm,
                            color = c.mintOnSoft
                        )
                    }
                }
                Spacer(modifier = Modifier.height(AppSpacing.s200))
            }
        }
    }
}

/**
 * Pure physics helpers governing incoming-call vertical swipe resistance, progress mapping,
 * and combined distance + upward flick velocity commit evaluation.
 */
internal object IncomingSwipePhysics {
    const val FLICK_MIN_PROGRESS = 0.28f

    /**
     * Maps raw vertical drag distance to visual offset:
     * - Upward drags track 1:1 up to `-maxUpTravelPx`, then apply soft rubber-band damping.
     * - Slight downward bumps apply gentle resistance up to `maxDownOffsetPx`.
     */
    fun rubberBandOffset(
        rawDragPx: Float,
        maxUpTravelPx: Float,
        maxDownOffsetPx: Float = maxUpTravelPx * 0.16f
    ): Float {
        if (maxUpTravelPx <= 0f) return 0f
        return when {
            rawDragPx < -maxUpTravelPx -> {
                val over = (-rawDragPx) - maxUpTravelPx
                val resisted = (over * 0.28f) / (1f + (over / maxUpTravelPx))
                -maxUpTravelPx - resisted
            }
            rawDragPx <= 0f -> rawDragPx
            else -> {
                val resistedDown = (rawDragPx * 0.24f) / (1f + (rawDragPx / maxUpTravelPx))
                resistedDown.coerceAtMost(maxDownOffsetPx)
            }
        }
    }

    fun dragProgress(offsetPx: Float, triggerDistancePx: Float): Float {
        if (triggerDistancePx <= 0f) return 0f
        return ((-offsetPx) / triggerDistancePx).coerceIn(0f, 1f)
    }

    fun shouldCommitSwipe(
        offsetPx: Float,
        velocityYPxPerSec: Float,
        triggerDistancePx: Float,
        flickVelocityPxPerSec: Float
    ): Boolean {
        if (triggerDistancePx <= 0f) return false
        if (offsetPx <= -triggerDistancePx) return true
        val progress = dragProgress(offsetPx, triggerDistancePx)
        return progress >= FLICK_MIN_PROGRESS && velocityYPxPerSec <= -flickVelocityPxPerSec
    }
}

@Composable
private fun VerticalSwipeActionColumn(
    label: String,
    armedLabel: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconContentDescription: String,
    iconTint: Color,
    buttonColor: Color,
    buttonBorderColor: Color?,
    accentColor: Color,
    circleSize: androidx.compose.ui.unit.Dp,
    iconSize: androidx.compose.ui.unit.Dp,
    columnWidth: androidx.compose.ui.unit.Dp,
    maxTravel: androidx.compose.ui.unit.Dp,
    triggerDistance: androidx.compose.ui.unit.Dp,
    idleBouncePx: Float,
    chevronAlpha: Float,
    isPrimary: Boolean,
    resetAfterTrigger: Boolean,
    reducedMotion: Boolean,
    testTag: String,
    onTrigger: () -> Unit
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val currentOnTrigger by rememberUpdatedState(onTrigger)

    val maxUpTravelPx = with(density) { maxTravel.toPx() }
    val triggerDistancePx = with(density) { triggerDistance.toPx() }
    val flickVelocityPxPerSec = with(density) { 620.dp.toPx() }
    val touchAreaSize = circleSize + 20.dp

    val offsetY = remember { Animatable(0f) }
    var isDragging by remember { mutableStateOf(false) }
    var isCommitted by remember { mutableStateOf(false) }
    var isArmed by remember { mutableStateOf(false) }

    val progress = IncomingSwipePhysics.dragProgress(offsetY.value, triggerDistancePx)
    val buttonScale by animateFloatAsState(
        targetValue = when {
            isCommitted -> 1.10f
            isArmed -> 1.10f
            isDragging -> 1.05f
            else -> 1.0f
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "incoming_swipe_scale"
    )
    val chevronColor by animateColorAsState(
        targetValue = if (isDragging || isArmed) accentColor else c.inkTertiary,
        animationSpec = tween(durationMillis = 120),
        label = "incoming_swipe_chevron_tint"
    )
    val labelColor by animateColorAsState(
        targetValue = if (isArmed) {
            if (accentColor == c.mint) c.mintOnSoft else accentColor
        } else {
            c.inkPrimary
        },
        animationSpec = tween(durationMillis = 120),
        label = "incoming_swipe_label_tint"
    )
    val idleBlend by animateFloatAsState(
        targetValue = if (isDragging || isCommitted) 0f else 1f,
        animationSpec = tween(durationMillis = 140),
        label = "incoming_swipe_idle_blend"
    )

    Column(
        modifier = Modifier.width(columnWidth),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier.size(touchAreaSize),
            contentAlignment = Alignment.Center
        ) {
            // Expanding vertical halo track cue visible while dragging
            if (progress > 0.02f || isDragging) {
                val trackHeight = circleSize + 10.dp + (maxTravel * (0.35f + 0.65f * progress))
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 10.dp)
                        .width(circleSize + 10.dp)
                        .height(trackHeight)
                        .clip(CircleShape)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    accentColor.copy(alpha = 0.06f + 0.24f * progress),
                                    accentColor.copy(alpha = 0.02f + 0.08f * progress)
                                )
                            )
                        )
                        .border(
                            width = if (isArmed) 1.5.dp else 1.dp,
                            color = accentColor.copy(alpha = 0.14f + 0.56f * progress),
                            shape = CircleShape
                        )
                )
            }

            // Animated upward chevrons above both small and primary Answer controls
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy((-5).dp),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .graphicsLayer {
                        translationY = with(density) { (if (isPrimary) -20.dp else -16.dp).toPx() } +
                            (offsetY.value * 0.28f)
                        alpha = (chevronAlpha + (1f - chevronAlpha) * progress).coerceIn(0f, 1f)
                    }
            ) {
                Icon(
                    imageVector = PhosphorIcons.CaretUp,
                    contentDescription = null,
                    tint = chevronColor.copy(alpha = if (isArmed) 1f else 0.7f),
                    modifier = Modifier.size(if (isPrimary) 16.dp else 14.dp)
                )
                Icon(
                    imageVector = PhosphorIcons.CaretUp,
                    contentDescription = null,
                    tint = chevronColor,
                    modifier = Modifier.size(if (isPrimary) 16.dp else 14.dp)
                )
            }

            // Generous grab hitbox wrapping the draggable circular button
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationY = offsetY.value + (idleBouncePx * idleBlend)
                        scaleX = buttonScale
                        scaleY = buttonScale
                    }
                    .pointerInput(isCommitted, maxUpTravelPx, triggerDistancePx) {
                        if (isCommitted) return@pointerInput
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val pointerId = down.id
                            val velocityTracker = VelocityTracker()
                            velocityTracker.addPointerInputChange(down)
                            var rawDragY = 0f
                            var lastMappedY = 0f
                            var crossedThreshold = false
                            var dragCompleted = false

                            isDragging = true
                            isArmed = false
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            scope.launch { offsetY.stop() }

                            try {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                                    if (!change.pressed) {
                                        velocityTracker.addPointerInputChange(change)
                                        dragCompleted = true
                                        break
                                    }
                                    val deltaY = change.positionChange().y
                                    if (deltaY != 0f) {
                                        change.consume()
                                        rawDragY += deltaY
                                        val mappedY = IncomingSwipePhysics.rubberBandOffset(
                                            rawDragPx = rawDragY,
                                            maxUpTravelPx = maxUpTravelPx
                                        )
                                        lastMappedY = mappedY
                                        velocityTracker.addPointerInputChange(change)
                                        scope.launch { offsetY.snapTo(mappedY) }

                                        val nowArmed = mappedY <= -triggerDistancePx
                                        if (nowArmed && !crossedThreshold) {
                                            crossedThreshold = true
                                            isArmed = true
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        } else if (!nowArmed && crossedThreshold) {
                                            crossedThreshold = false
                                            isArmed = false
                                        }
                                    }
                                }
                            } finally {
                                val velocityY = velocityTracker.calculateVelocity().y
                                val shouldCommit = dragCompleted && IncomingSwipePhysics.shouldCommitSwipe(
                                    offsetPx = lastMappedY,
                                    velocityYPxPerSec = velocityY,
                                    triggerDistancePx = triggerDistancePx,
                                    flickVelocityPxPerSec = flickVelocityPxPerSec
                                )

                                isDragging = false
                                if (shouldCommit) {
                                    isArmed = true
                                    if (!crossedThreshold) {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    }
                                    isCommitted = !resetAfterTrigger
                                    scope.launch {
                                        if (reducedMotion) {
                                            offsetY.snapTo(-maxUpTravelPx)
                                        } else {
                                            offsetY.animateTo(
                                                targetValue = -maxUpTravelPx * 1.08f,
                                                animationSpec = spring(
                                                    dampingRatio = 0.82f,
                                                    stiffness = 620f
                                                )
                                            )
                                        }
                                        currentOnTrigger()
                                        if (resetAfterTrigger) {
                                            isArmed = false
                                            offsetY.animateTo(
                                                targetValue = 0f,
                                                animationSpec = spring(
                                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                                    stiffness = Spring.StiffnessMediumLow
                                                )
                                            )
                                        }
                                    }
                                } else {
                                    isArmed = false
                                    scope.launch {
                                        if (reducedMotion) {
                                            offsetY.snapTo(0f)
                                        } else {
                                            offsetY.animateTo(
                                                targetValue = 0f,
                                                animationSpec = spring(
                                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                                    stiffness = Spring.StiffnessMediumLow
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    .testTag(testTag),
                contentAlignment = Alignment.Center
            ) {
                // Soft outer pulse ring while dragging or armed
                if (progress > 0.05f) {
                    Box(
                        modifier = Modifier
                            .size(circleSize + (14.dp * progress))
                            .clip(CircleShape)
                            .border(
                                width = if (isArmed) 2.5.dp else 1.5.dp,
                                color = accentColor.copy(alpha = 0.25f + 0.55f * progress),
                                shape = CircleShape
                            )
                    )
                }

                // Crisp circular action handle
                Box(
                    modifier = Modifier
                        .size(circleSize)
                        .clip(CircleShape)
                        .background(buttonColor)
                        .then(
                            if (buttonBorderColor != null) {
                                Modifier.border(
                                    width = if (isArmed) 1.5.dp else 1.dp,
                                    color = if (isArmed) accentColor else buttonBorderColor,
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
                        contentDescription = iconContentDescription,
                        tint = if (isArmed && buttonBorderColor != null) accentColor else iconTint,
                        modifier = Modifier.size(iconSize)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(2.dp))

        Box(
            modifier = Modifier.height(36.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            Text(
                text = if (isArmed) armedLabel else label,
                style = if (isPrimary || isArmed) t.caption2 else t.caption4,
                color = labelColor,
                textAlign = TextAlign.Center,
                maxLines = 2
            )
        }
    }
}

/**
 * Miniature notched SIM/SIP card icon with slot number centered inside, shared by Incoming Call
 * and Active Call screens.
 */
@Composable
internal fun NotchedLineCardGlyph(
    isSim: Boolean,
    slot: Int,
    tint: Color,
    modifier: Modifier = Modifier
) {
    val label = if (isSim) slot.coerceAtLeast(1).toString() else "S${slot.coerceAtLeast(1)}"
    val fontScale = androidx.compose.ui.platform.LocalConfiguration.current.fontScale.coerceIn(0.85f, 1.45f)
    Box(
        modifier = modifier.size(width = (16f * fontScale).dp, height = (20f * fontScale).dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val notch = w * 0.28f
            val strokePx = 1.4.dp.toPx()
            val path = Path().apply {
                moveTo(strokePx, strokePx)
                lineTo(w - notch, strokePx)
                lineTo(w - strokePx, notch)
                lineTo(w - strokePx, h - strokePx)
                lineTo(strokePx, h - strokePx)
                close()
            }
            drawPath(
                path = path,
                color = tint,
                style = Stroke(
                    width = strokePx,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )
        }
        Text(
            text = label,
            color = tint,
            fontSize = if (isSim) 9.sp else 7.sp,
            fontWeight = FontWeight.SemiBold,
            lineHeight = 10.sp,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(top = 2.dp)
        )
    }
}

internal fun resolveCallLineDisplayName(state: CallUiState): String {
    val label = state.accountLabel.trim()
    if (label.isNotEmpty()) return label
    val slot = state.accountSlot.coerceAtLeast(1)
    return if (state.isSimCall) "SIM $slot" else "SIP $slot"
}

private suspend fun loadIncomingContactPhoto(context: Context, photoUri: String?): Bitmap? =
    withContext(Dispatchers.IO) {
        if (photoUri.isNullOrBlank()) return@withContext null
        runCatching {
            context.contentResolver.openInputStream(Uri.parse(photoUri))?.use { stream ->
                BitmapFactory.decodeStream(stream)
            }
        }.getOrNull()
    }
