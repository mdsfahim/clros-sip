package com.example.ui.components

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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.BangladeshNumberUtils
import com.example.sip.CallOverlayController
import com.example.sip.FloatingOverlayStyle
import com.example.ui.theme.AppRadius
import com.example.ui.theme.AppSpacing
import com.example.ui.theme.PhosphorIcons
import com.example.ui.theme.pressScale

/**
 * Shared Jetpack Compose renderer for all 8 [FloatingOverlayStyle] designs in both Incoming and
 * Received/Active states, with full Light & Dark palettes (and Dark-only [FloatingOverlayStyle.TERMINAL_CLI]).
 *
 * Used by both the interactive **Test Live** phone mockup in Floating Call Overlay settings
 * (`interactive = true`) and the visual cards in the dedicated **Overlay Style** gallery
 * (`interactive = false`).
 */
@Composable
fun FloatingOverlayStyledCard(
    style: FloatingOverlayStyle,
    isDark: Boolean,
    isIncoming: Boolean,
    speakerOn: Boolean,
    timerText: String,
    callerName: String = "Ava Mitchell",
    callerNumber: String = "+880 1711-000123",
    slotLabel: String = "SIM1",
    reducedMotion: Boolean = false,
    interactive: Boolean = true,
    onAnswer: () -> Unit = {},
    onDeclineOrHangup: () -> Unit = {},
    onToggleSpeaker: () -> Unit = {},
    onExpandFullScreen: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val effectiveDark = if (style.supportsLightDarkMode) isDark else true
    val initial = callerName.trim().firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "A"
    val savedNumber = resolveSavedContactNumber(callerName, callerNumber)
    val operatorBadge = BangladeshNumberUtils.detectFullOperatorBadge(callerNumber)
    val metaLine = if (isIncoming) {
        operatorBadge.orEmpty()
    } else {
        listOfNotNull(timerText.takeIf { it.isNotBlank() }, operatorBadge).joinToString(" • ")
    }

    val pulseTransition = rememberInfiniteTransition(label = "overlay_preview_pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (isIncoming && !reducedMotion && interactive) 1.07f else 1f,
        animationSpec = infiniteRepeatable(tween(750), RepeatMode.Reverse),
        label = "answer_pulse_scale"
    )
    val cursorAlpha by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (reducedMotion) 1f else 0.12f,
        animationSpec = infiniteRepeatable(tween(520), RepeatMode.Reverse),
        label = "terminal_cursor_alpha"
    )

    when (style) {
        FloatingOverlayStyle.CLASSIC_PILL -> ClassicPillPreview(
            isDark = effectiveDark,
            isIncoming = isIncoming,
            speakerOn = speakerOn,
            callerName = callerName,
            savedNumber = savedNumber,
            slotLabel = slotLabel,
            metaLine = metaLine,
            pulseScale = pulseScale,
            interactive = interactive,
            onAnswer = onAnswer,
            onDeclineOrHangup = onDeclineOrHangup,
            onToggleSpeaker = onToggleSpeaker,
            onExpandFullScreen = onExpandFullScreen,
            modifier = modifier
        )

        FloatingOverlayStyle.DARK_AVATAR_PILL -> AvatarPillPreview(
            isDark = effectiveDark,
            isIncoming = isIncoming,
            speakerOn = speakerOn,
            timerText = timerText,
            callerName = callerName,
            savedNumber = savedNumber,
            slotLabel = slotLabel,
            initial = initial,
            pulseScale = pulseScale,
            interactive = interactive,
            onAnswer = onAnswer,
            onDeclineOrHangup = onDeclineOrHangup,
            onToggleSpeaker = onToggleSpeaker,
            onExpandFullScreen = onExpandFullScreen,
            modifier = modifier
        )

        FloatingOverlayStyle.CLEAN_LIGHT_CARD -> CleanCardPreview(
            isDark = effectiveDark,
            isIncoming = isIncoming,
            speakerOn = speakerOn,
            callerName = callerName,
            savedNumber = savedNumber,
            slotLabel = slotLabel,
            metaLine = metaLine,
            initial = initial,
            interactive = interactive,
            onAnswer = onAnswer,
            onDeclineOrHangup = onDeclineOrHangup,
            onToggleSpeaker = onToggleSpeaker,
            onExpandFullScreen = onExpandFullScreen,
            modifier = modifier
        )

        FloatingOverlayStyle.TICKET_STUB -> TicketStubPreview(
            isDark = effectiveDark,
            isIncoming = isIncoming,
            speakerOn = speakerOn,
            callerName = callerName,
            savedNumber = savedNumber,
            slotLabel = slotLabel,
            metaLine = metaLine,
            initial = initial,
            interactive = interactive,
            onAnswer = onAnswer,
            onDeclineOrHangup = onDeclineOrHangup,
            onToggleSpeaker = onToggleSpeaker,
            onExpandFullScreen = onExpandFullScreen,
            modifier = modifier
        )

        FloatingOverlayStyle.BENTO_DARK -> BentoGridPreview(
            isDark = effectiveDark,
            isIncoming = isIncoming,
            speakerOn = speakerOn,
            callerName = callerName,
            savedNumber = savedNumber,
            slotLabel = slotLabel,
            metaLine = metaLine,
            initial = initial,
            interactive = interactive,
            onAnswer = onAnswer,
            onDeclineOrHangup = onDeclineOrHangup,
            onToggleSpeaker = onToggleSpeaker,
            onExpandFullScreen = onExpandFullScreen,
            modifier = modifier
        )

        FloatingOverlayStyle.NEO_BRUTALIST -> NeoBrutalistPreview(
            isDark = effectiveDark,
            isIncoming = isIncoming,
            speakerOn = speakerOn,
            timerText = timerText,
            callerName = callerName,
            savedNumber = savedNumber,
            slotLabel = slotLabel,
            initial = initial,
            interactive = interactive,
            onAnswer = onAnswer,
            onDeclineOrHangup = onDeclineOrHangup,
            onToggleSpeaker = onToggleSpeaker,
            onExpandFullScreen = onExpandFullScreen,
            modifier = modifier
        )

        FloatingOverlayStyle.SPLIT_BAR_DARK -> SplitBarPreview(
            isDark = effectiveDark,
            isIncoming = isIncoming,
            speakerOn = speakerOn,
            callerName = callerName,
            savedNumber = savedNumber,
            slotLabel = slotLabel,
            metaLine = metaLine,
            initial = initial,
            interactive = interactive,
            onAnswer = onAnswer,
            onDeclineOrHangup = onDeclineOrHangup,
            onToggleSpeaker = onToggleSpeaker,
            onExpandFullScreen = onExpandFullScreen,
            modifier = modifier
        )

        FloatingOverlayStyle.TERMINAL_CLI -> TerminalCliPreview(
            isIncoming = isIncoming,
            speakerOn = speakerOn,
            timerText = timerText,
            callerName = callerName,
            savedNumber = savedNumber,
            slotLabel = slotLabel,
            operatorBadge = operatorBadge,
            cursorAlpha = cursorAlpha,
            interactive = interactive,
            onAnswer = onAnswer,
            onDeclineOrHangup = onDeclineOrHangup,
            onToggleSpeaker = onToggleSpeaker,
            onExpandFullScreen = onExpandFullScreen,
            modifier = modifier
        )
    }
}

internal fun resolveSavedContactNumber(callerName: String, callerNumber: String): String? {
    val name = callerName.trim()
    val number = callerNumber.trim()
    if (name.isEmpty() || number.isEmpty()) return null
    if (name.equals(number, ignoreCase = true)) return null
    return number
}

private fun Modifier.optionalClick(enabled: Boolean, onClick: () -> Unit): Modifier =
    if (enabled) this.clickable(onClick = onClick) else this

@Composable
private fun OverlaySlotMetaRow(
    slotLabel: String,
    metaLine: String,
    slotBorderColor: Color,
    slotTextColor: Color,
    metaTextColor: Color,
    centered: Boolean = false,
    badgeCornerRadius: Dp = 6.dp,
    badgeFontSize: Float = 10.5f,
    metaFontSize: Float = 11.5f,
    badgeHorizontalPadding: Dp = 5.dp,
    badgeVerticalPadding: Dp = 1.dp
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (centered) {
            Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
        } else {
            Arrangement.spacedBy(6.dp)
        }
    ) {
        Box(
            modifier = Modifier
                .border(1.dp, slotBorderColor, RoundedCornerShape(badgeCornerRadius))
                .padding(horizontal = badgeHorizontalPadding, vertical = badgeVerticalPadding),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = slotLabel,
                color = slotTextColor,
                style = TextStyle(fontFeatureSettings = "tnum"),
                fontSize = badgeFontSize.sp,
                lineHeight = (badgeFontSize + 2f).sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
        if (metaLine.isNotBlank()) {
            Text(
                text = metaLine,
                color = metaTextColor,
                style = TextStyle(fontFeatureSettings = "tnum"),
                fontSize = metaFontSize.sp,
                lineHeight = (metaFontSize + 2.5f).sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ClassicPillPreview(
    isDark: Boolean,
    isIncoming: Boolean,
    speakerOn: Boolean,
    callerName: String,
    savedNumber: String?,
    slotLabel: String,
    metaLine: String,
    pulseScale: Float,
    interactive: Boolean,
    onAnswer: () -> Unit,
    onDeclineOrHangup: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onExpandFullScreen: () -> Unit,
    modifier: Modifier
) {
    val bg = if (isDark) Color(0xFF1E1F21) else Color(0xFFFFFFFF)
    val border = if (isDark) Color(0xFF2E3033) else Color(0xFFDFE4EC)
    val titleColor = if (isDark) Color(0xFFDCDEDF) else Color(0xFF141820)
    val numberColor = if (isDark) Color(0xFFA7ACAA) else Color(0xFF475467)
    val subColor = if (isDark) Color(0xFF959A98) else Color(0xFF667085)
    val slotBorderColor = if (isDark) Color(0xFF6F7372) else Color(0xFFB8C1D1)
    val slotTextColor = if (isDark) Color(0xFFD5D8D6) else Color(0xFF1F2937)
    val declineBg = if (isDark) Color(0xFFC63628) else Color(0xFFD93829)
    val answerBg = if (isDark) Color(0xFF21C17A) else Color(0xFF1FB872)
    val answerIconTint = Color.White
    val spkInactive = if (isDark) Color(0xFF2E2F31) else Color(0xFFECEFF4)
    val spkInactiveIcon = if (isDark) Color.White else Color(0xFF1F2937)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("floating_overlay_mockup_pill"),
        shape = RoundedCornerShape(22.dp),
        color = bg,
        border = BorderStroke(1.dp, border),
        shadowElevation = 6.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left: Crimson Decline / Hangup circle with white handset
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .clip(CircleShape)
                    .background(declineBg)
                    .then(if (interactive) Modifier.pressScale() else Modifier)
                    .optionalClick(interactive, onDeclineOrHangup)
                    .testTag("mockup_overlay_decline_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = PhosphorIcons.PhoneDisconnect,
                    contentDescription = stringResource(if (isIncoming) R.string.action_decline else R.string.action_end_call),
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }

            // Center: Caller name, saved number, outlined [SIM1]/[SIP1] badge + carrier/country
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(AppRadius.md))
                    .optionalClick(interactive, onExpandFullScreen)
                    .padding(horizontal = 10.dp, vertical = 0.dp)
                    .testTag("mockup_overlay_caller_area"),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = callerName,
                    color = titleColor,
                    fontSize = 16.5.sp,
                    lineHeight = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (savedNumber != null) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = savedNumber,
                        color = numberColor,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                        fontSize = 12.5.sp,
                        lineHeight = 15.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                OverlaySlotMetaRow(
                    slotLabel = slotLabel,
                    metaLine = metaLine,
                    slotBorderColor = slotBorderColor,
                    slotTextColor = slotTextColor,
                    metaTextColor = subColor,
                    centered = true,
                    badgeCornerRadius = 5.dp,
                    badgeFontSize = 11f,
                    metaFontSize = 12f,
                    badgeHorizontalPadding = 6.dp,
                    badgeVerticalPadding = 2.dp
                )
            }

            // Right: Emerald Answer circle when incoming, Speaker toggle when active
            if (isIncoming) {
                Box(
                    modifier = Modifier
                        .size(50.dp)
                        .graphicsLayer { scaleX = pulseScale; scaleY = pulseScale }
                        .clip(CircleShape)
                        .background(answerBg)
                        .then(if (interactive) Modifier.pressScale() else Modifier)
                        .optionalClick(interactive, onAnswer)
                        .testTag("mockup_overlay_answer_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = PhosphorIcons.PhoneFilled,
                        contentDescription = stringResource(R.string.action_answer),
                        tint = answerIconTint,
                        modifier = Modifier.size(22.dp)
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(50.dp)
                        .clip(CircleShape)
                        .background(if (speakerOn) answerBg else spkInactive)
                        .then(if (interactive) Modifier.pressScale() else Modifier)
                        .optionalClick(interactive, onToggleSpeaker)
                        .testTag("mockup_overlay_speaker_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = PhosphorIcons.SpeakerHigh,
                        contentDescription = stringResource(R.string.action_speaker),
                        tint = if (speakerOn) answerIconTint else spkInactiveIcon,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AvatarPillPreview(
    isDark: Boolean,
    isIncoming: Boolean,
    speakerOn: Boolean,
    timerText: String,
    callerName: String,
    savedNumber: String?,
    slotLabel: String,
    initial: String,
    pulseScale: Float,
    interactive: Boolean,
    onAnswer: () -> Unit,
    onDeclineOrHangup: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onExpandFullScreen: () -> Unit,
    modifier: Modifier
) {
    val bg = if (isDark) Color(0xFF23252C) else Color(0xFFFFFFFF)
    val border = if (isDark) Color(0xFF323642) else Color(0xFFE2E6EC)
    val titleColor = if (isDark) Color.White else Color(0xFF141820)
    val subColor = if (isDark) Color(0xFFA0A6B4) else Color(0xFF667085)
    val spkInactive = if (isDark) Color(0xFF3D414C) else Color(0xFFECEFF4)
    val spkInactiveIcon = if (isDark) Color.White else Color(0xFF1D2330)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("floating_overlay_mockup_pill"),
        shape = CircleShape,
        color = bg,
        border = BorderStroke(1.dp, border),
        shadowElevation = 4.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GradientAvatar(
                initial = initial,
                size = 38.dp,
                shape = CircleShape,
                colors = listOf(Color(0xFF2563EB), Color(0xFF0EA5E9))
            )

            val slotPillBg = if (isDark) Color(0xFF323642) else Color(0xFFEEF1F6)
            val slotPillBorder = if (isDark) Color(0xFF464C5C) else Color(0xFFD0D7E2)

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp)
                    .optionalClick(interactive, onExpandFullScreen)
                    .testTag("floating_overlay_mockup_caller_area"),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                if (isIncoming) {
                    Text(
                        text = "Incoming call",
                        color = subColor,
                        fontSize = 10.sp,
                        lineHeight = 12.sp,
                        maxLines = 1
                    )
                    Text(
                        text = callerName,
                        color = titleColor,
                        fontSize = 14.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(slotPillBg)
                                .border(1.dp, slotPillBorder, CircleShape)
                                .padding(horizontal = 6.dp, vertical = 1.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = slotLabel,
                                color = titleColor,
                                style = TextStyle(fontFeatureSettings = "tnum"),
                                fontSize = 9.5.sp,
                                lineHeight = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                        if (savedNumber != null) {
                            Text(
                                text = savedNumber,
                                color = subColor,
                                style = TextStyle(fontFeatureSettings = "tnum"),
                                fontSize = 10.5.sp,
                                lineHeight = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                } else {
                    Text(
                        text = callerName,
                        color = titleColor,
                        fontSize = 14.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (savedNumber != null) {
                        Text(
                            text = savedNumber,
                            color = subColor,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                            fontSize = 10.5.sp,
                            lineHeight = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(slotPillBg)
                                .border(1.dp, slotPillBorder, CircleShape)
                                .padding(horizontal = 6.dp, vertical = 1.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = slotLabel,
                                color = titleColor,
                                style = TextStyle(fontFeatureSettings = "tnum"),
                                fontSize = 9.5.sp,
                                lineHeight = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                        Text(
                            text = timerText,
                            color = subColor,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                            fontSize = 10.5.sp,
                            lineHeight = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFF02E14))
                        .then(if (interactive) Modifier.pressScale() else Modifier)
                        .optionalClick(interactive, onDeclineOrHangup)
                        .testTag("floating_overlay_mockup_decline_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = PhosphorIcons.PhoneDisconnect,
                        contentDescription = stringResource(if (isIncoming) R.string.action_decline else R.string.action_end_call),
                        tint = Color.White,
                        modifier = Modifier.size(17.dp)
                    )
                }
                if (isIncoming) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .graphicsLayer { scaleX = pulseScale; scaleY = pulseScale }
                            .clip(CircleShape)
                            .background(Color(0xFF1ED74B))
                            .then(if (interactive) Modifier.pressScale() else Modifier)
                            .optionalClick(interactive, onAnswer)
                            .testTag("floating_overlay_mockup_answer_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = PhosphorIcons.PhoneFilled,
                            contentDescription = stringResource(R.string.action_answer),
                            tint = Color.White,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(if (speakerOn) Color(0xFF1ED74B) else spkInactive)
                            .then(if (interactive) Modifier.pressScale() else Modifier)
                            .optionalClick(interactive, onToggleSpeaker)
                            .testTag("floating_overlay_mockup_speaker_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = PhosphorIcons.SpeakerHigh,
                            contentDescription = stringResource(R.string.action_speaker),
                            tint = if (speakerOn) Color.White else spkInactiveIcon,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CleanCardPreview(
    isDark: Boolean,
    isIncoming: Boolean,
    speakerOn: Boolean,
    callerName: String,
    savedNumber: String?,
    slotLabel: String,
    metaLine: String,
    initial: String,
    interactive: Boolean,
    onAnswer: () -> Unit,
    onDeclineOrHangup: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onExpandFullScreen: () -> Unit,
    modifier: Modifier
) {
    val bg = if (isDark) Color(0xFF1B1F27) else Color(0xFFFFFFFF)
    val border = if (isDark) Color(0xFF2B3140) else Color(0xFFE6EAF0)
    val titleColor = if (isDark) Color(0xFFF4F6FA) else Color(0xFF141820)
    val numberColor = if (isDark) Color(0xFFB8C0D0) else Color(0xFF4B5563)
    val subColor = if (isDark) Color(0xFF97A0B3) else Color(0xFF6B7280)
    val slotBorderColor = if (isDark) Color(0xFF636E84) else Color(0xFFB8C1D1)
    val neutralBg = if (isDark) Color(0xFF2A303E) else Color(0xFFF1F3F6)
    val neutralFg = if (isDark) Color(0xFFE2E8F0) else Color(0xFF475569)
    val endBg = if (isDark) Color(0xFF3E1E22) else Color(0xFFFEE2E2)
    val endFg = if (isDark) Color(0xFFFCA5A5) else Color(0xFFDC2626)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .shadow(6.dp, RoundedCornerShape(22.dp))
            .testTag("floating_overlay_mockup_pill"),
        shape = RoundedCornerShape(22.dp),
        color = bg,
        border = BorderStroke(1.dp, border)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .optionalClick(interactive, onExpandFullScreen)
                    .testTag("floating_overlay_mockup_caller_area"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                GradientAvatar(
                    initial = initial,
                    size = 44.dp,
                    shape = CircleShape,
                    colors = listOf(Color(0xFF5B9BFF), Color(0xFF38D4BA))
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = callerName,
                        color = titleColor,
                        fontSize = 15.5.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (savedNumber != null) {
                        Text(
                            text = savedNumber,
                            color = numberColor,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                            fontSize = 11.5.sp,
                            lineHeight = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    OverlaySlotMetaRow(
                        slotLabel = slotLabel,
                        metaLine = metaLine,
                        slotBorderColor = slotBorderColor,
                        slotTextColor = titleColor,
                        metaTextColor = subColor,
                        badgeCornerRadius = 5.dp,
                        badgeFontSize = 10f,
                        metaFontSize = 11.5f
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isIncoming) neutralBg else endBg)
                        .optionalClick(interactive, onDeclineOrHangup)
                        .testTag("floating_overlay_mockup_decline_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = PhosphorIcons.PhoneDisconnect,
                        contentDescription = null,
                        tint = if (isIncoming) neutralFg else endFg,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isIncoming) "Decline" else "End",
                        color = if (isIncoming) neutralFg else endFg,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                val rightBg = if (isIncoming || speakerOn) Color(0xFF18C95E) else neutralBg
                val rightFg = if (isIncoming || speakerOn) Color.White else neutralFg
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(rightBg)
                        .optionalClick(interactive, if (isIncoming) onAnswer else onToggleSpeaker)
                        .testTag(if (isIncoming) "floating_overlay_mockup_answer_button" else "floating_overlay_mockup_speaker_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = if (isIncoming) PhosphorIcons.Phone else PhosphorIcons.SpeakerHigh,
                        contentDescription = null,
                        tint = rightFg,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isIncoming) "Answer" else if (speakerOn) "Speaker On" else "Speaker",
                        color = rightFg,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun TicketStubPreview(
    isDark: Boolean,
    isIncoming: Boolean,
    speakerOn: Boolean,
    callerName: String,
    savedNumber: String?,
    slotLabel: String,
    metaLine: String,
    initial: String,
    interactive: Boolean,
    onAnswer: () -> Unit,
    onDeclineOrHangup: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onExpandFullScreen: () -> Unit,
    modifier: Modifier
) {
    val bg = if (isDark) Color(0xFF1C2029) else Color(0xFFFFFFFF)
    val dashColor = if (isDark) Color(0xFF3A4254) else Color(0xFFCFD6E0)
    val titleColor = if (isDark) Color(0xFFF4F6FA) else Color(0xFF141820)
    val numberColor = if (isDark) Color(0xFFB8C0D0) else Color(0xFF4B5563)
    val subColor = if (isDark) Color(0xFF97A0B3) else Color(0xFF6B7280)
    val slotBorderColor = if (isDark) Color(0xFF636E84) else Color(0xFFB8C1D1)
    val neutralBg = if (isDark) Color(0xFF2A303E) else Color(0xFFF1F3F6)
    val neutralFg = if (isDark) Color(0xFFE2E8F0) else Color(0xFF475569)
    val endBg = if (isDark) Color(0xFF3E1E22) else Color(0xFFFEE2E2)
    val endFg = if (isDark) Color(0xFFFCA5A5) else Color(0xFFDC2626)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .drawBehind {
                val cornerPx = 20.dp.toPx()
                val notchR = 7.dp.toPx()
                val dividerX = size.width * 0.67f
                val base = Path().apply {
                    addRoundRect(RoundRect(Rect(Offset.Zero, size), CornerRadius(cornerPx, cornerPx)))
                }
                val notches = Path().apply {
                    addOval(Rect(Offset(dividerX - notchR, -notchR), Size(notchR * 2, notchR * 2)))
                    addOval(Rect(Offset(dividerX - notchR, size.height - notchR), Size(notchR * 2, notchR * 2)))
                }
                val ticket = Path.combine(PathOperation.Difference, base, notches)
                drawPath(ticket, color = bg)
                drawPath(ticket, color = dashColor.copy(alpha = 0.55f), style = Stroke(width = 1.dp.toPx()))
                drawLine(
                    color = dashColor,
                    start = Offset(dividerX, notchR + 4.dp.toPx()),
                    end = Offset(dividerX, size.height - notchR - 4.dp.toPx()),
                    strokeWidth = 1.5.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 7f), 0f)
                )
            }
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag("floating_overlay_mockup_pill")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(0.67f)
                    .padding(end = 10.dp)
                    .optionalClick(interactive, onExpandFullScreen)
                    .testTag("floating_overlay_mockup_caller_area"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GradientAvatar(
                    initial = initial,
                    size = 44.dp,
                    shape = CircleShape,
                    colors = listOf(Color(0xFF5B9BFF), Color(0xFF38D4BA))
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = callerName,
                        color = titleColor,
                        fontSize = 15.sp,
                        lineHeight = 17.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (savedNumber != null) {
                        Text(
                            text = savedNumber,
                            color = numberColor,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                            fontSize = 11.sp,
                            lineHeight = 13.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    OverlaySlotMetaRow(
                        slotLabel = slotLabel,
                        metaLine = metaLine,
                        slotBorderColor = slotBorderColor,
                        slotTextColor = titleColor,
                        metaTextColor = subColor,
                        badgeCornerRadius = 5.dp,
                        badgeFontSize = 9.5f,
                        metaFontSize = 10.5f
                    )
                }
            }

            Column(
                modifier = Modifier
                    .weight(0.33f)
                    .padding(start = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isIncoming) neutralBg else endBg)
                        .optionalClick(interactive, onDeclineOrHangup)
                        .testTag("floating_overlay_mockup_decline_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isIncoming) "Decline" else "End",
                        color = if (isIncoming) neutralFg else endFg,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                val bottomBg = if (isIncoming || speakerOn) Color(0xFF18A93E) else neutralBg
                val bottomFg = if (isIncoming || speakerOn) Color.White else neutralFg
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(bottomBg)
                        .optionalClick(interactive, if (isIncoming) onAnswer else onToggleSpeaker)
                        .testTag(if (isIncoming) "floating_overlay_mockup_answer_button" else "floating_overlay_mockup_speaker_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isIncoming) "Answer" else if (speakerOn) "Spk On" else "Speaker",
                        color = bottomFg,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun BentoGridPreview(
    isDark: Boolean,
    isIncoming: Boolean,
    speakerOn: Boolean,
    callerName: String,
    savedNumber: String?,
    slotLabel: String,
    metaLine: String,
    initial: String,
    interactive: Boolean,
    onAnswer: () -> Unit,
    onDeclineOrHangup: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onExpandFullScreen: () -> Unit,
    modifier: Modifier
) {
    val outerBg = if (isDark) Color(0xFF13161E) else Color(0xFFEEF2F7)
    val outerBorder = if (isDark) Color(0xFF232836) else Color(0xFFD7DFEB)
    val innerBg = if (isDark) Color(0xFF1E222D) else Color(0xFFFFFFFF)
    val titleColor = if (isDark) Color.White else Color(0xFF121620)
    val numberColor = if (isDark) Color(0xFFB8C0D0) else Color(0xFF475569)
    val subColor = if (isDark) Color(0xFF8E97AB) else Color(0xFF647084)
    val slotBorderColor = if (isDark) Color(0xFF5D687E) else Color(0xFFB8C1D1)
    val declineBg = if (isDark) Color(0xFF2E1D23) else Color(0xFFFDE8E8)
    val declineFg = if (isDark) Color(0xFFF87171) else Color(0xFFDC2626)
    val spkInactiveBg = if (isDark) Color(0xFF1E222D) else Color(0xFFFFFFFF)
    val spkInactiveFg = if (isDark) Color(0xFFE5E7EB) else Color(0xFF1F2937)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .shadow(6.dp, RoundedCornerShape(22.dp))
            .testTag("floating_overlay_mockup_pill"),
        shape = RoundedCornerShape(22.dp),
        color = outerBg,
        border = BorderStroke(1.dp, outerBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .optionalClick(interactive, onExpandFullScreen)
                    .testTag("floating_overlay_mockup_caller_area"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GradientAvatar(
                    initial = initial,
                    size = 48.dp,
                    shape = RoundedCornerShape(14.dp),
                    colors = listOf(Color(0xFF818CF8), Color(0xFF38BDF8))
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 50.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(innerBg)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = callerName,
                        color = titleColor,
                        fontSize = 14.5.sp,
                        lineHeight = 16.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (savedNumber != null) {
                        Text(
                            text = savedNumber,
                            color = numberColor,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                            fontSize = 11.sp,
                            lineHeight = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    OverlaySlotMetaRow(
                        slotLabel = slotLabel,
                        metaLine = metaLine,
                        slotBorderColor = slotBorderColor,
                        slotTextColor = titleColor,
                        metaTextColor = subColor,
                        badgeCornerRadius = 5.dp,
                        badgeFontSize = 9.5f,
                        metaFontSize = 10.5f
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 48.dp, height = 40.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(declineBg)
                        .optionalClick(interactive, onDeclineOrHangup)
                        .testTag("floating_overlay_mockup_decline_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isIncoming) "✕" else "End",
                        color = declineFg,
                        fontSize = if (isIncoming) 16.sp else 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                val barBg = if (isIncoming || speakerOn) Color(0xFF1FD15E) else spkInactiveBg
                val barFg = if (isIncoming || speakerOn) Color.White else spkInactiveFg
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(barBg)
                        .optionalClick(interactive, if (isIncoming) onAnswer else onToggleSpeaker)
                        .testTag(if (isIncoming) "floating_overlay_mockup_answer_button" else "floating_overlay_mockup_speaker_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = if (isIncoming) PhosphorIcons.Phone else PhosphorIcons.SpeakerHigh,
                        contentDescription = null,
                        tint = barFg,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isIncoming) "Answer" else if (speakerOn) "Speaker On" else "Speaker",
                        color = barFg,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun NeoBrutalistPreview(
    isDark: Boolean,
    isIncoming: Boolean,
    speakerOn: Boolean,
    timerText: String,
    callerName: String,
    savedNumber: String?,
    slotLabel: String,
    initial: String,
    interactive: Boolean,
    onAnswer: () -> Unit,
    onDeclineOrHangup: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onExpandFullScreen: () -> Unit,
    modifier: Modifier
) {
    val cardFill = if (isDark) Color(0xFF161616) else Color(0xFFFFE05D)
    val ink = if (isDark) Color(0xFFFFE05D) else Color(0xFF111111)
    val titleColor = if (isDark) Color.White else Color(0xFF111111)
    val numberColor = if (isDark) Color(0xFFE5E7EB) else Color(0xFF262626)
    val subColor = if (isDark) Color(0xFFFFE05D) else Color(0xFF111111)
    val avatarBg = if (isDark) Color(0xFFFFE05D) else Color(0xFF111111)
    val avatarFg = if (isDark) Color(0xFF111111) else Color(0xFFFFE05D)
    val noBg = if (isDark) Color(0xFF242424) else Color.White
    val noFg = if (isDark) Color.White else Color(0xFF111111)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .drawBehind {
                val r = 14.dp.toPx()
                val off = 4.dp.toPx()
                val stroke = 2.dp.toPx()
                drawRoundRect(
                    color = ink,
                    topLeft = Offset(off, off),
                    size = Size(size.width - off, size.height - off),
                    cornerRadius = CornerRadius(r, r)
                )
                drawRoundRect(
                    color = cardFill,
                    topLeft = Offset.Zero,
                    size = Size(size.width - off, size.height - off),
                    cornerRadius = CornerRadius(r, r)
                )
                drawRoundRect(
                    color = ink,
                    topLeft = Offset(stroke / 2f, stroke / 2f),
                    size = Size(size.width - off - stroke, size.height - off - stroke),
                    cornerRadius = CornerRadius(r, r),
                    style = Stroke(width = stroke)
                )
            }
            .padding(start = 12.dp, top = 10.dp, end = 16.dp, bottom = 14.dp)
            .testTag("floating_overlay_mockup_pill")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(avatarBg),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = initial,
                    color = avatarFg,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 10.dp)
                    .optionalClick(interactive, onExpandFullScreen)
                    .testTag("floating_overlay_mockup_caller_area")
            ) {
                Text(
                    text = callerName,
                    color = titleColor,
                    fontSize = 14.5.sp,
                    lineHeight = 16.5.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (savedNumber != null) {
                    Text(
                        text = savedNumber,
                        color = numberColor,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                        fontSize = 11.sp,
                        lineHeight = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = if (isIncoming) "INCOMING · $slotLabel" else "$timerText · $slotLabel",
                    color = subColor,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                    fontSize = 9.5.sp,
                    lineHeight = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.6.sp,
                    maxLines = 1
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                BrutalistMiniButton(
                    label = if (isIncoming) "NO" else "END",
                    fill = if (isIncoming) noBg else Color(0xFFEF4444),
                    textColor = if (isIncoming) noFg else Color.White,
                    ink = ink,
                    interactive = interactive,
                    onClick = onDeclineOrHangup,
                    tag = "floating_overlay_mockup_decline_button"
                )
                BrutalistMiniButton(
                    label = if (isIncoming) "YES" else "SPK",
                    fill = if (isIncoming || speakerOn) Color(0xFF38D976) else noBg,
                    textColor = if (isIncoming || speakerOn) Color(0xFF111111) else noFg,
                    ink = ink,
                    interactive = interactive,
                    onClick = if (isIncoming) onAnswer else onToggleSpeaker,
                    tag = if (isIncoming) "floating_overlay_mockup_answer_button" else "floating_overlay_mockup_speaker_button"
                )
            }
        }
    }
}

@Composable
private fun BrutalistMiniButton(
    label: String,
    fill: Color,
    textColor: Color,
    ink: Color,
    interactive: Boolean,
    onClick: () -> Unit,
    tag: String
) {
    Box(
        modifier = Modifier
            .size(width = 48.dp, height = 38.dp)
            .drawBehind {
                val r = 9.dp.toPx()
                val off = 2.5.dp.toPx()
                val stroke = 2.dp.toPx()
                drawRoundRect(
                    color = ink,
                    topLeft = Offset(off, off),
                    size = Size(size.width - off, size.height - off),
                    cornerRadius = CornerRadius(r, r)
                )
                drawRoundRect(
                    color = fill,
                    topLeft = Offset.Zero,
                    size = Size(size.width - off, size.height - off),
                    cornerRadius = CornerRadius(r, r)
                )
                drawRoundRect(
                    color = ink,
                    topLeft = Offset(stroke / 2f, stroke / 2f),
                    size = Size(size.width - off - stroke, size.height - off - stroke),
                    cornerRadius = CornerRadius(r, r),
                    style = Stroke(width = stroke)
                )
            }
            .optionalClick(interactive, onClick)
            .padding(end = 2.dp, bottom = 2.dp)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Black
        )
    }
}

@Composable
private fun SplitBarPreview(
    isDark: Boolean,
    isIncoming: Boolean,
    speakerOn: Boolean,
    callerName: String,
    savedNumber: String?,
    slotLabel: String,
    metaLine: String,
    initial: String,
    interactive: Boolean,
    onAnswer: () -> Unit,
    onDeclineOrHangup: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onExpandFullScreen: () -> Unit,
    modifier: Modifier
) {
    val bg = if (isDark) Color(0xFF171A22) else Color(0xFFFFFFFF)
    val border = if (isDark) Color(0xFF282E3D) else Color(0xFFDFE4EC)
    val titleColor = if (isDark) Color.White else Color(0xFF141820)
    val numberColor = if (isDark) Color(0xFFB8C0D0) else Color(0xFF4B5563)
    val subColor = if (isDark) Color(0xFF929BB0) else Color(0xFF667085)
    val slotBorderColor = if (isDark) Color(0xFF636E84) else Color(0xFFB8C1D1)
    val spkInactiveBg = if (isDark) Color(0xFF252B38) else Color(0xFFEEF1F6)
    val spkInactiveFg = if (isDark) Color(0xFFF3F4F6) else Color(0xFF1E2430)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .shadow(6.dp, RoundedCornerShape(18.dp))
            .testTag("floating_overlay_mockup_pill"),
        shape = RoundedCornerShape(18.dp),
        color = bg,
        border = BorderStroke(1.dp, border)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .optionalClick(interactive, onExpandFullScreen)
                    .padding(horizontal = 14.dp, vertical = 11.dp)
                    .testTag("floating_overlay_mockup_caller_area"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                GradientAvatar(
                    initial = initial,
                    size = 42.dp,
                    shape = CircleShape,
                    colors = listOf(Color(0xFFF472B6), Color(0xFF8B5CF6))
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = callerName,
                        color = titleColor,
                        fontSize = 15.5.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (savedNumber != null) {
                        Text(
                            text = savedNumber,
                            color = numberColor,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                            fontSize = 11.5.sp,
                            lineHeight = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    OverlaySlotMetaRow(
                        slotLabel = slotLabel,
                        metaLine = metaLine,
                        slotBorderColor = slotBorderColor,
                        slotTextColor = titleColor,
                        metaTextColor = subColor,
                        badgeCornerRadius = 5.dp,
                        badgeFontSize = 10f,
                        metaFontSize = 11.5f
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(Color(0xFFEF4444))
                        .optionalClick(interactive, onDeclineOrHangup)
                        .testTag("floating_overlay_mockup_decline_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isIncoming) "Decline" else "End",
                        color = Color.White,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                val rightBg = if (isIncoming || speakerOn) Color(0xFF22C55E) else spkInactiveBg
                val rightFg = if (isIncoming || speakerOn) Color.White else spkInactiveFg
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(rightBg)
                        .optionalClick(interactive, if (isIncoming) onAnswer else onToggleSpeaker)
                        .testTag(if (isIncoming) "floating_overlay_mockup_answer_button" else "floating_overlay_mockup_speaker_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isIncoming) "Answer" else if (speakerOn) "Speaker On" else "Speaker",
                        color = rightFg,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun TerminalCliPreview(
    isIncoming: Boolean,
    speakerOn: Boolean,
    timerText: String,
    callerName: String,
    savedNumber: String?,
    slotLabel: String,
    operatorBadge: String?,
    cursorAlpha: Float,
    interactive: Boolean,
    onAnswer: () -> Unit,
    onDeclineOrHangup: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onExpandFullScreen: () -> Unit,
    modifier: Modifier
) {
    val terminalMetaLine = CallOverlayController.formatTerminalMetaLine(
        savedNumber = savedNumber,
        slotLabel = slotLabel,
        carrierOrCountry = operatorBadge
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .shadow(6.dp, RoundedCornerShape(14.dp))
            .testTag("floating_overlay_mockup_pill"),
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF0D1117),
        border = BorderStroke(1.dp, Color(0xFF262C36))
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // macOS-style title bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF161B22))
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(Color(0xFFFF5F56), Color(0xFFFFBD2E), Color(0xFF27C93F)).forEachIndexed { idx, dotColor ->
                    if (idx > 0) Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = if (isIncoming) "incoming_call.sh" else "active_call.sh • $slotLabel",
                    color = Color(0xFF8B949E),
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(Color(0xFF262C36))
            )

            // Monospace prompt + blinking block cursor + unified number/slot/carrier comment line
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .optionalClick(interactive, onExpandFullScreen)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("floating_overlay_mockup_caller_area")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val prompt = buildAnnotatedString {
                        withStyle(SpanStyle(color = Color(0xFF60A5FA))) { append("$ ") }
                        withStyle(SpanStyle(color = Color(0xFF4ADE80))) {
                            append(if (isIncoming) "call --from " else "active $timerText ")
                        }
                        withStyle(SpanStyle(color = Color(0xFFBFDBFE))) { append("\"$callerName\"") }
                    }
                    Text(
                        text = prompt,
                        style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.5.sp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Box(
                        modifier = Modifier
                            .size(width = 7.dp, height = 14.dp)
                            .alpha(cursorAlpha)
                            .background(Color(0xFF4ADE80))
                    )
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = terminalMetaLine,
                    color = Color(0xFF8B949E),
                    style = TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Outlined terminal command buttons
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF161B22))
                        .border(1.dp, Color(0xFF30363D), RoundedCornerShape(8.dp))
                        .optionalClick(interactive, onDeclineOrHangup)
                        .testTag("floating_overlay_mockup_decline_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isIncoming) "[REJECT]" else "[END]",
                        color = Color(0xFFF87171),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }

                val rightFill = if (isIncoming) Color(0xFF12231B) else if (speakerOn) Color(0xFF1A3B2A) else Color(0xFF161B22)
                val rightStroke = if (isIncoming) Color(0xFF2E6F48) else if (speakerOn) Color(0xFF4ADE80) else Color(0xFF30363D)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(rightFill)
                        .border(1.dp, rightStroke, RoundedCornerShape(8.dp))
                        .optionalClick(interactive, if (isIncoming) onAnswer else onToggleSpeaker)
                        .testTag(if (isIncoming) "floating_overlay_mockup_answer_button" else "floating_overlay_mockup_speaker_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isIncoming) "[ACCEPT]" else if (speakerOn) "[SPK:ON]" else "[SPEAKER]",
                        color = Color(0xFF4ADE80),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }
    }
}

@Composable
private fun GradientAvatar(
    initial: String,
    size: Dp,
    shape: androidx.compose.ui.graphics.Shape,
    colors: List<Color>
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(shape)
            .background(Brush.linearGradient(colors)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = initial,
            color = Color.White,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold
        )
    }
}
