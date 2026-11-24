package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Voicemail
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import com.example.R
import com.example.sip.AppCallingMode
import com.example.sip.SipAccountConfig
import com.example.telecom.TelecomSimInfo
import com.example.ui.theme.BrandMint
import com.example.ui.theme.BrandMintOnSoft
import com.example.ui.theme.BrandMintSoft
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkTertiary
import com.example.ui.theme.LocalAppDisplayMetrics
import com.example.ui.theme.PlusJakartaSansFamily
import com.example.ui.theme.SurfaceWhite
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val CallPillGreen = Color(0xFF26C26E)

private data class DialKeySpec(
    val primary: Char,
    val subLabel: String,
    val longPressChar: Char? = null
)

private val DialpadRows = listOf(
    listOf(
        DialKeySpec('1', ""),
        DialKeySpec('2', "ABC"),
        DialKeySpec('3', "DEF")
    ),
    listOf(
        DialKeySpec('4', "GHI"),
        DialKeySpec('5', "JKL"),
        DialKeySpec('6', "MNO")
    ),
    listOf(
        DialKeySpec('7', "PQRS"),
        DialKeySpec('8', "TUV"),
        DialKeySpec('9', "WXYZ")
    ),
    listOf(
        DialKeySpec('*', ","),
        DialKeySpec('0', "+", longPressChar = '+'),
        DialKeySpec('#', ";")
    )
)

/**
 * Compact ColorOS-style Dialpad matching dialpad_design_for_default-sip_mode.html:
 * - In [AppCallingMode.DEFAULT_DIALER_PLUS_SIP], renders a vertical swipeable green Call Pill:
 *   - Page 0: Native SIM card call button(s) (SIM 1 / SIM 2)
 *   - Page 1 (swipe up): SIP call button(s) — shows "+ Add SIP Account" when no account is logged in,
 *     or 1, 2, or 3-account SIP controls once configured.
 *   - On first entry, plays a gentle peek-up discovery animation demonstrating the swipe-up gesture.
 * - In [AppCallingMode.ONLY_SIP], renders SIP account call button(s) directly.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DialpadSheet(
    callingMode: AppCallingMode,
    dialedNumber: String,
    matchedContactLabel: String?,
    activeSims: List<TelecomSimInfo>,
    accounts: List<SipAccountConfig>,
    showSipSwipeHint: Boolean,
    onDismissSipSwipeHint: () -> Unit,
    onDigitPress: (Char) -> Unit,
    onBackspace: () -> Unit,
    onClearAll: () -> Unit,
    onCallWithSim: (TelecomSimInfo?) -> Unit,
    onCallWithAccount: (Int) -> Unit,
    onAddSipAccountClick: () -> Unit,
    onCollapseClick: () -> Unit,
    onSaveNumberClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val isDualSimPlusSip = callingMode == AppCallingMode.DEFAULT_DIALER_PLUS_SIP
    val metrics = LocalAppDisplayMetrics.current

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .shadow(20.dp, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        color = SurfaceWhite
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = metrics.horizontalGutter, vertical = if (metrics.isShortViewport) 6.dp else 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Drag Handle Pill
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onCollapseClick)
                    .padding(vertical = 5.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(30.dp)
                        .height(3.5.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFDADADA))
                )
            }

            // Expandable Dialed Number Preview
            AnimatedVisibility(
                visible = dialedNumber.isNotEmpty(),
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp, bottom = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { onSaveNumberClick(dialedNumber) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("dialpad_add_contact_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = stringResource(R.string.add_contact),
                                tint = BrandMint
                            )
                        }

                        Text(
                            text = dialedNumber,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dialpad_number_display"),
                            textAlign = TextAlign.Center,
                            fontFamily = PlusJakartaSansFamily,
                            fontSize = if (dialedNumber.length > 13) 21.sp else 27.sp,
                            fontWeight = FontWeight.Normal,
                            color = InkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        Spacer(modifier = Modifier.size(48.dp))
                    }

                    if (!matchedContactLabel.isNullOrBlank()) {
                        Text(
                            text = matchedContactLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = BrandMintOnSoft,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // 3x4 T9 Keypad Grid
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(metrics.dialpadRowSpacing)
            ) {
                DialpadRows.forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        row.forEach { key ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = metrics.dialpadKeyMinHeight)
                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .combinedClickable(
                                        onClick = { onDigitPress(key.primary) },
                                        onLongClick = {
                                            key.longPressChar?.let { onDigitPress(it) }
                                        }
                                    )
                                    .testTag("dial_key_${key.primary}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = key.primary.toString(),
                                        fontFamily = PlusJakartaSansFamily,
                                        fontSize = 30.sp,
                                        lineHeight = 32.sp,
                                        fontWeight = FontWeight.Light,
                                        color = InkPrimary
                                    )
                                    if (key.primary == '1') {
                                        Icon(
                                            imageVector = Icons.Rounded.Voicemail,
                                            contentDescription = "Voicemail",
                                            tint = InkTertiary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    } else {
                                        Text(
                                            text = key.subLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontSize = 10.sp,
                                            letterSpacing = 1.sp,
                                            color = InkTertiary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // First-launch SIP Swipe Discovery Pill Hint
            AnimatedVisibility(
                visible = isDualSimPlusSip && showSipSwipeHint,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Surface(
                    shape = CircleShape,
                    color = BrandMintSoft,
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onDismissSipSwipeHint)
                        .testTag("dialpad_sip_swipe_hint")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowUp,
                            contentDescription = null,
                            tint = BrandMintOnSoft,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (accounts.isEmpty()) {
                                "Swipe up on call button to add SIP calling"
                            } else {
                                "Swipe up on call button for SIP calling"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = BrandMintOnSoft
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Bottom Action Row: Hide Dialpad | Swipeable Call Pill | Backspace
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                IconButton(
                    onClick = onCollapseClick,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("dialpad_collapse_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Dialpad,
                        contentDescription = "Hide dialpad",
                        tint = InkPrimary
                    )
                }

                if (isDualSimPlusSip) {
                    SwipeableSimSipCallPill(
                        activeSims = activeSims,
                        accounts = accounts,
                        pillHeightDp = metrics.dialpadPillMinHeight,
                        showDiscoveryPeek = showSipSwipeHint,
                        onDismissHint = onDismissSipSwipeHint,
                        onCallWithSim = onCallWithSim,
                        onCallWithAccount = onCallWithAccount,
                        onAddSipAccountClick = onAddSipAccountClick,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(metrics.dialpadPillMinHeight)
                            .shadow(6.dp, RoundedCornerShape(16.dp), ambientColor = CallPillGreen, spotColor = CallPillGreen)
                            .clip(RoundedCornerShape(16.dp))
                            .background(CallPillGreen)
                    ) {
                        SipCallPillPage(
                            accounts = accounts,
                            endInset = 0.dp,
                            onCallWithAccount = onCallWithAccount,
                            onAddSipAccountClick = onAddSipAccountClick
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .combinedClickable(
                            onClick = onBackspace,
                            onLongClick = onClearAll
                        )
                        .testTag("dialpad_backspace_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Backspace,
                        contentDescription = "Delete digit",
                        tint = if (dialedNumber.isNotEmpty()) Color(0xFF888888) else Color(0xFFD6D6D6),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

/**
 * Two-page vertically swipeable Call Pill for Default Dialer + SIP mode:
 * - Page 0 (default): SIM 1 / SIM 2 native cellular call buttons
 * - Page 1 (swiped up): SIP call buttons (or "+ Add SIP Account" when 0 accounts exist)
 */
@Composable
private fun SwipeableSimSipCallPill(
    activeSims: List<TelecomSimInfo>,
    accounts: List<SipAccountConfig>,
    pillHeightDp: Dp,
    showDiscoveryPeek: Boolean,
    onDismissHint: () -> Unit,
    onCallWithSim: (TelecomSimInfo?) -> Unit,
    onCallWithAccount: (Int) -> Unit,
    onAddSipAccountClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pillHeightPx = with(LocalDensity.current) { pillHeightDp.toPx() }
    val coroutineScope = rememberCoroutineScope()

    var currentPage by remember { mutableIntStateOf(0) } // 0 = SIM, 1 = SIP
    val trackOffsetPx = remember { Animatable(0f) }

    // First-launch subtle peek animation revealing the swiped-up SIP row
    LaunchedEffect(showDiscoveryPeek) {
        if (showDiscoveryPeek && currentPage == 0) {
            delay(550L)
            repeat(2) {
                if (currentPage != 0) return@LaunchedEffect
                trackOffsetPx.animateTo(
                    targetValue = -pillHeightPx * 0.68f,
                    animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing)
                )
                delay(650L)
                trackOffsetPx.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessLow
                    )
                )
                delay(650L)
            }
        }
    }

    val dragState = rememberDraggableState { delta ->
        coroutineScope.launch {
            val proposed = trackOffsetPx.value + delta
            val clamped = when {
                proposed > 0f -> proposed * 0.25f
                proposed < -pillHeightPx -> -pillHeightPx + (proposed + pillHeightPx) * 0.25f
                else -> proposed
            }
            trackOffsetPx.snapTo(clamped)
        }
    }

    fun animateToPage(targetPage: Int) {
        val clampedPage = targetPage.coerceIn(0, 1)
        if (clampedPage == 1 && showDiscoveryPeek) {
            onDismissHint()
        }
        currentPage = clampedPage
        coroutineScope.launch {
            trackOffsetPx.animateTo(
                targetValue = -clampedPage * pillHeightPx,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            )
        }
    }

    Box(
        modifier = modifier
            .height(pillHeightDp)
            .shadow(6.dp, RoundedCornerShape(16.dp), ambientColor = CallPillGreen, spotColor = CallPillGreen)
            .clip(RoundedCornerShape(16.dp))
            .background(CallPillGreen)
            .clipToBounds()
            .draggable(
                state = dragState,
                orientation = Orientation.Vertical,
                onDragStopped = { velocity ->
                    val threshold = pillHeightPx * 0.22f
                    val targetPage = when {
                        velocity < -320f -> 1
                        velocity > 320f -> 0
                        currentPage == 0 && trackOffsetPx.value < -threshold -> 1
                        currentPage == 1 && trackOffsetPx.value > -pillHeightPx + threshold -> 0
                        else -> currentPage
                    }
                    animateToPage(targetPage)
                }
            )
            .testTag("swipeable_call_pill")
    ) {
        // Page 0: Native SIM Call Buttons (full 52dp height with real layout IntOffset for accurate touch hit-testing)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .offset { IntOffset(0, trackOffsetPx.value.roundToInt()) }
        ) {
            SimCallPillPage(
                activeSims = activeSims,
                onCallWithSim = onCallWithSim
            )
        }

        // Page 1: Swiped-Up SIP Call Buttons / Add Account (full 52dp height positioned cleanly below Page 0)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .offset { IntOffset(0, (trackOffsetPx.value + pillHeightPx).roundToInt()) }
        ) {
            SipCallPillPage(
                accounts = accounts,
                endInset = 18.dp,
                onCallWithAccount = onCallWithAccount,
                onAddSipAccountClick = {
                    if (showDiscoveryPeek) onDismissHint()
                    onAddSipAccountClick()
                }
            )
        }

        // Tappable Vertical 2-Dot Page Indicator on right edge (SIM = top dot, SIP = bottom dot)
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .width(22.dp)
                .clickable { animateToPage(if (currentPage == 0) 1 else 0) }
                .testTag("swipeable_call_pill_toggle"),
            contentAlignment = Alignment.Center
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(3.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 3.dp, height = if (currentPage == 0) 8.dp else 3.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = if (currentPage == 0) 0.95f else 0.42f))
                )
                Box(
                    modifier = Modifier
                        .size(width = 3.dp, height = if (currentPage == 1) 8.dp else 3.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = if (currentPage == 1) 0.95f else 0.42f))
                )
            }
        }
    }
}

@Composable
private fun SimCallPillPage(
    activeSims: List<TelecomSimInfo>,
    onCallWithSim: (TelecomSimInfo?) -> Unit
) {
    val sims = activeSims.ifEmpty {
        listOf(TelecomSimInfo(slotIndex = 1, subscriptionId = -1, displayName = "SIM 1", carrierName = "SIM 1"))
    }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(end = 18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        sims.take(2).forEachIndexed { idx, sim ->
            if (idx > 0) {
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(24.dp)
                        .background(Color.White.copy(alpha = 0.28f))
                )
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable { onCallWithSim(sim) }
                    .padding(horizontal = 8.dp)
                    .testTag("dialpad_sim_call_${sim.slotIndex}"),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SimSlotPhoneIcon(slotNumber = sim.slotIndex)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = sim.displayName,
                    color = Color.White,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SimSlotPhoneIcon(slotNumber: Int) {
    Box(
        modifier = Modifier.size(21.dp),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.Call,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = "$slotNumber",
            color = Color.White,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(x = 2.dp, y = (-2).dp)
        )
    }
}

@Composable
private fun SipCallPillPage(
    accounts: List<SipAccountConfig>,
    endInset: Dp,
    onCallWithAccount: (Int) -> Unit,
    onAddSipAccountClick: () -> Unit
) {
    when {
        accounts.isEmpty() -> {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(end = endInset)
                    .clickable(onClick = onAddSipAccountClick)
                    .padding(horizontal = 12.dp)
                    .testTag("dialpad_add_sip_account_button"),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.PersonAdd,
                    contentDescription = stringResource(R.string.dialpad_add_account),
                    tint = Color.White,
                    modifier = Modifier.size(19.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.dialpad_add_account),
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        accounts.size == 1 -> {
            val acc = accounts.first()
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(end = endInset)
                    .clickable { onCallWithAccount(0) }
                    .padding(horizontal = 12.dp)
                    .testTag("dialpad_call_button"),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Call,
                    contentDescription = "Call with ${acc.displayName}",
                    tint = Color.White,
                    modifier = Modifier.size(19.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = acc.displayName,
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        accounts.size == 2 -> {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(end = endInset),
                verticalAlignment = Alignment.CenterVertically
            ) {
                accounts.forEachIndexed { idx, acc ->
                    if (idx > 0) {
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(26.dp)
                                .background(Color.White.copy(alpha = 0.34f))
                        )
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable { onCallWithAccount(idx) }
                            .padding(horizontal = 8.dp)
                            .testTag("dialpad_call_account_${idx + 1}"),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Call,
                            contentDescription = "Call with ${acc.displayName}",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = acc.displayName,
                            color = Color.White,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        else -> {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(end = endInset)
                    .clickable { onCallWithAccount(-1) }
                    .padding(horizontal = 12.dp)
                    .testTag("dialpad_call_picker_button"),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Call,
                    contentDescription = stringResource(R.string.dial_popup_title),
                    tint = Color.White,
                    modifier = Modifier.size(19.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.dialpad_sip_call_multi),
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.24f)
                ) {
                    Text(
                        text = "${accounts.size}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}
