package com.clros.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clros.R
import com.clros.data.BangladeshNumberUtils
import com.clros.data.DualSimCallButtonStyle
import com.clros.sip.AppCallingMode
import com.clros.sip.SipAccountConfig
import com.clros.telecom.TelecomSimInfo
import com.clros.ui.theme.AppMotion
import com.clros.ui.theme.AppRadius
import com.clros.ui.theme.AppSpacing
import com.clros.ui.theme.AppSurfaceTheme
import com.clros.ui.theme.LocalAppColors
import com.clros.ui.theme.LocalAppDisplayMetrics
import com.clros.ui.theme.LocalAppTextStyles
import com.clros.ui.theme.LocalSurfaceEffectPolicy
import com.clros.ui.theme.PhosphorIcons
import com.clros.ui.theme.clayInteractiveSurface
import com.clros.ui.theme.pressScale
import com.clros.ui.theme.surfaceChromeBackground
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val AllowedDialChars = setOf('+', '*', '#', ',', ';')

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

object DialerHeightConfig {
    const val MIN_SCALE: Float = 0.80f
    const val DEFAULT_SCALE: Float = 1.00f
    const val MAX_SCALE: Float = 1.60f

    fun clamp(scale: Float): Float {
        if (!scale.isFinite()) return DEFAULT_SCALE
        return scale.coerceIn(MIN_SCALE, MAX_SCALE)
    }

    fun labelForScale(scale: Float): String {
        val clamped = clamp(scale)
        val pct = (clamped * 100f).roundToInt()
        val tier = when {
            clamped <= 0.90f -> "Compact"
            clamped < 1.12f -> "Standard"
            clamped < 1.38f -> "Tall"
            else -> "Extra tall"
        }
        return "$tier ($pct%)"
    }

    fun resolveKeyHeightDp(baseKeyHeightDp: Float, scale: Float): Float {
        return (baseKeyHeightDp * clamp(scale)).coerceIn(48f, 112f)
    }

    fun resolveRowSpacingDp(baseSpacingDp: Float, scale: Float): Float {
        return (baseSpacingDp * clamp(scale)).coerceIn(2f, 16f)
    }

    fun resolvePillHeightDp(basePillHeightDp: Float, scale: Float): Float {
        val factor = 1.0f + (clamp(scale) - 1.0f) * 0.25f
        return (basePillHeightDp * factor).coerceIn(48f, 70f)
    }

    fun resolveRecentsBottomPaddingDp(scale: Float): Float {
        return (380f * clamp(scale)).coerceIn(320f, 640f)
    }

    /**
     * Estimates the percentage of vertical screen height covered by the dialpad sheet across
     * [MIN_SCALE]..[MAX_SCALE] (~36% at 80%, ~44% at 100%, up to ~65% at 160%).
     */
    fun estimatedScreenCoveragePercent(scale: Float): Int {
        val clamped = clamp(scale)
        val fraction = (clamped - MIN_SCALE) / (MAX_SCALE - MIN_SCALE)
        return (36f + fraction * 29f).roundToInt().coerceIn(36, 65)
    }

    fun estimatedScreenCoverageFraction(scale: Float): Float {
        return estimatedScreenCoveragePercent(scale) / 100f
    }
}

object DialpadTextEditor {
    const val MAX_LENGTH: Int = 24

    data class EditResult(
        val text: String,
        val cursor: Int
    )

    fun insertDigit(
        current: String,
        selectionStart: Int,
        selectionEnd: Int,
        digit: Char,
        maxLength: Int = MAX_LENGTH
    ): EditResult {
        val start = minOf(selectionStart, selectionEnd).coerceIn(0, current.length)
        val end = maxOf(selectionStart, selectionEnd).coerceIn(0, current.length)
        val selectedLen = end - start
        if (current.length - selectedLen >= maxLength) {
            return EditResult(current, end)
        }
        val updated = buildString {
            append(current.substring(0, start))
            append(digit)
            append(current.substring(end))
        }.take(maxLength)
        val nextCursor = (start + 1).coerceIn(0, updated.length)
        return EditResult(updated, nextCursor)
    }

    fun deleteBackward(
        current: String,
        selectionStart: Int,
        selectionEnd: Int
    ): EditResult {
        if (current.isEmpty()) return EditResult("", 0)
        val start = minOf(selectionStart, selectionEnd).coerceIn(0, current.length)
        val end = maxOf(selectionStart, selectionEnd).coerceIn(0, current.length)
        return if (start != end) {
            val updated = current.removeRange(start, end)
            EditResult(updated, start.coerceIn(0, updated.length))
        } else if (start > 0) {
            val updated = current.removeRange(start - 1, start)
            EditResult(updated, (start - 1).coerceIn(0, updated.length))
        } else {
            EditResult(current, 0)
        }
    }
}

enum class DialpadCallButtonMode {
    SIM_ONLY,
    SIP_ONLY,
    SWIPEABLE_SIM_SIP,
    SPLIT_ONE_SIM_ONE_SIP,
    UNIFIED_ACCOUNT_PICKER
}

fun resolveDialpadCallButtonMode(
    callingMode: AppCallingMode,
    activeSimCount: Int,
    sipAccountCount: Int,
    dualSimStyle: DualSimCallButtonStyle,
    sipFeatureEnabled: Boolean = true
): DialpadCallButtonMode {
    if (callingMode != AppCallingMode.DEFAULT_DIALER_PLUS_SIP) {
        return DialpadCallButtonMode.SIP_ONLY
    }
    if (!sipFeatureEnabled) {
        return DialpadCallButtonMode.SIM_ONLY
    }
    val effectiveSims = activeSimCount.coerceAtLeast(1)
    return when (dualSimStyle) {
        DualSimCallButtonStyle.UNIFIED_BUTTON -> DialpadCallButtonMode.UNIFIED_ACCOUNT_PICKER
        DualSimCallButtonStyle.SWIPE_UP_FOR_SIP -> DialpadCallButtonMode.SWIPEABLE_SIM_SIP
        DualSimCallButtonStyle.AUTO -> when {
            effectiveSims == 1 && sipAccountCount == 1 -> DialpadCallButtonMode.SPLIT_ONE_SIM_ONE_SIP
            effectiveSims == 1 && sipAccountCount >= 2 -> DialpadCallButtonMode.UNIFIED_ACCOUNT_PICKER
            else -> DialpadCallButtonMode.SWIPEABLE_SIM_SIP
        }
    }
}

data class SplitCallPillInsets(
    val outerStartDp: Float,
    val outerEndDp: Float,
    val leftStartDp: Float,
    val leftEndDp: Float,
    val rightStartDp: Float,
    val rightEndDp: Float
)

object SplitCallPillLayout {
    const val EDGE_DOT_RAIL_WIDTH_DP: Float = 14f

    /**
     * Resolves padding for 2-item split call pills (2 SIMs or 2 SIP accounts).
     *
     * Outer horizontal padding is strictly 0dp on both edges so two `weight(1f)` halves around
     * the 1dp vertical divider always divide the full pill width strictly 50/50. When swipe edge
     * dots are overlaid on the right edge, only the right half's trailing text inset expands
     * slightly to clear the dots without shifting the center divider.
     */
    fun resolveInsets(hasEdgeDots: Boolean): SplitCallPillInsets {
        return SplitCallPillInsets(
            outerStartDp = 0f,
            outerEndDp = 0f,
            leftStartDp = 10f,
            leftEndDp = 8f,
            rightStartDp = 8f,
            rightEndDp = if (hasEdgeDots) EDGE_DOT_RAIL_WIDTH_DP else 10f
        )
    }
}

/**
 * Adaptive Light/Dark Dialpad Sheet with Geist Mono keypad digits, Phosphor icons,
 * flat non-pure surfaces, full-perimeter border, and weighted decelerating motion.
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
@Composable
fun DialpadSheet(
    callingMode: AppCallingMode,
    dialedNumber: String,
    activeSims: List<TelecomSimInfo>,
    accounts: List<SipAccountConfig>,
    showSipSwipeHint: Boolean,
    onDismissSipSwipeHint: () -> Unit,
    onDigitPress: (Char) -> Unit,
    onBackspace: () -> Unit,
    onClearAll: () -> Unit,
    onCallWithSim: (TelecomSimInfo?) -> Unit,
    onCallWithAccount: (Int) -> Unit,
    onOpenUnifiedAccountPicker: () -> Unit = { onCallWithAccount(-1) },
    onAddSipAccountClick: () -> Unit,
    onCollapseClick: () -> Unit,
    onSaveNumberClick: (String) -> Unit,
    onUpdateDialedNumber: ((String, Char?) -> Unit)? = null,
    clipboardSuggestedNumber: String? = null,
    onPasteClipboardNumber: () -> Unit = {},
    onDismissClipboardNumber: () -> Unit = {},
    dialpadHeightScale: Float = DialerHeightConfig.DEFAULT_SCALE,
    dualSimCallButtonStyle: DualSimCallButtonStyle = DualSimCallButtonStyle.AUTO,
    sipFeatureEnabled: Boolean = true,
    isLandscapeSidePane: Boolean = false,
    modifier: Modifier = Modifier
) {
    val buttonMode = remember(callingMode, activeSims.size, accounts.size, dualSimCallButtonStyle, sipFeatureEnabled) {
        resolveDialpadCallButtonMode(
            callingMode = callingMode,
            activeSimCount = activeSims.size,
            sipAccountCount = accounts.size,
            dualSimStyle = dualSimCallButtonStyle,
            sipFeatureEnabled = sipFeatureEnabled
        )
    }
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val metrics = LocalAppDisplayMetrics.current
    val clampedScale = DialerHeightConfig.clamp(dialpadHeightScale)
    val scaledKeyHeight = DialerHeightConfig.resolveKeyHeightDp(metrics.dialpadKeyMinHeight.value, clampedScale).dp
    val scaledRowSpacing = DialerHeightConfig.resolveRowSpacingDp(metrics.dialpadRowSpacing.value, clampedScale).dp
    val scaledPillHeight = DialerHeightConfig.resolvePillHeightDp(metrics.dialpadPillMinHeight.value, clampedScale).dp
    val scaledVerticalPad = (if (metrics.isShortViewport) 6f else 10f * clampedScale).coerceIn(4f, 18f).dp
    val hasClipboardPrefill = dialedNumber.isEmpty() && !clipboardSuggestedNumber.isNullOrBlank()
    val effectiveRowSpacing = if (isLandscapeSidePane) 2.dp else scaledRowSpacing
    val effectivePillHeight = if (isLandscapeSidePane) 46.dp else scaledPillHeight
    val effectiveVerticalPad = if (isLandscapeSidePane) 6.dp else scaledVerticalPad
    val effectiveHorizontalPad = if (isLandscapeSidePane) 12.dp else metrics.horizontalGutter
    val landscapeHeaderHeight = 72.dp

    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val textFieldState = remember {
        TextFieldState(
            initialText = dialedNumber,
            initialSelection = TextRange(dialedNumber.length)
        )
    }
    var lastLocalEditText by remember { mutableStateOf(dialedNumber) }
    val dialpadInputTransformation = remember {
        InputTransformation {
            val currentText = asCharSequence()
            var hasInvalid = false
            for (i in 0 until currentText.length) {
                val ch = currentText[i]
                if (!ch.isDigit() && ch !in AllowedDialChars) {
                    hasInvalid = true
                    break
                }
            }
            if (hasInvalid || length > DialpadTextEditor.MAX_LENGTH) {
                val filtered = buildString(minOf(length, DialpadTextEditor.MAX_LENGTH)) {
                    for (i in 0 until currentText.length) {
                        if (this.length >= DialpadTextEditor.MAX_LENGTH) break
                        val ch = currentText[i]
                        if (ch.isDigit() || ch in AllowedDialChars) append(ch)
                    }
                }
                replace(0, length, filtered)
            }
        }
    }

    LaunchedEffect(dialedNumber) {
        if (dialedNumber != textFieldState.text.toString()) {
            lastLocalEditText = dialedNumber
            textFieldState.edit {
                replace(0, length, dialedNumber)
                selection = TextRange(dialedNumber.length)
            }
        }
    }

    LaunchedEffect(textFieldState) {
        snapshotFlow { textFieldState.text.toString() }
            .collect { current ->
                if (current != lastLocalEditText && current != dialedNumber && onUpdateDialedNumber != null) {
                    lastLocalEditText = current
                    onUpdateDialedNumber(current, null)
                }
            }
    }

    DisposableEffect(Unit) {
        onDispose {
            keyboardController?.hide()
            focusManager.clearFocus(force = true)
        }
    }

    val handleDigitInput: (Char) -> Unit = { digit ->
        if (hasClipboardPrefill) {
            onDismissClipboardNumber()
        }
        if (onUpdateDialedNumber != null) {
            val current = textFieldState.text.toString()
            val currentSelection = textFieldState.selection
            val result = DialpadTextEditor.insertDigit(
                current = current,
                selectionStart = currentSelection.start,
                selectionEnd = currentSelection.end,
                digit = digit
            )
            lastLocalEditText = result.text
            textFieldState.edit {
                replace(0, length, result.text)
                selection = TextRange(result.cursor)
            }
            onUpdateDialedNumber(result.text, digit)
        } else {
            onDigitPress(digit)
        }
    }

    val handleBackspaceInput: () -> Unit = {
        if (hasClipboardPrefill) {
            onDismissClipboardNumber()
        } else if (onUpdateDialedNumber != null) {
            val current = textFieldState.text.toString()
            val currentSelection = textFieldState.selection
            val result = DialpadTextEditor.deleteBackward(
                current = current,
                selectionStart = currentSelection.start,
                selectionEnd = currentSelection.end
            )
            lastLocalEditText = result.text
            textFieldState.edit {
                replace(0, length, result.text)
                selection = TextRange(result.cursor)
            }
            if (result.text != dialedNumber) {
                onUpdateDialedNumber(result.text, null)
            }
        } else {
            onBackspace()
        }
    }

    val handleClearInput: () -> Unit = {
        if (hasClipboardPrefill) {
            onDismissClipboardNumber()
        }
        lastLocalEditText = ""
        textFieldState.edit {
            replace(0, length, "")
            selection = TextRange(0)
        }
        onClearAll()
    }

    val surfacePolicy = LocalSurfaceEffectPolicy.current
    val isDefaultSurface = surfacePolicy.theme == AppSurfaceTheme.DEFAULT
    val sheetShape = if (isLandscapeSidePane) {
        RoundedCornerShape(topStart = AppRadius.xxl, bottomStart = AppRadius.xxl)
    } else {
        RoundedCornerShape(topStart = AppRadius.xxl, topEnd = AppRadius.xxl)
    }
    Surface(
        modifier = (if (isLandscapeSidePane) modifier.fillMaxSize() else modifier.fillMaxWidth())
            .surfaceChromeBackground(
                shape = sheetShape,
                baseColor = c.surface,
                colors = c,
                policy = surfacePolicy
            ),
        shape = sheetShape,
        color = if (isDefaultSurface) c.surface else Color.Transparent,
        border = if (isDefaultSurface) BorderStroke(1.dp, c.outline) else null
    ) {
        Column(
            modifier = Modifier
                .then(if (isLandscapeSidePane) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
                .navigationBarsPadding()
                .padding(
                    horizontal = effectiveHorizontalPad,
                    vertical = effectiveVerticalPad
                ),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (!isLandscapeSidePane) {
                // Drag Handle Pill (portrait bottom sheet only)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onCollapseClick)
                        .padding(vertical = AppSpacing.s50),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(AppSpacing.s400)
                            .height(AppSpacing.s50)
                            .clip(CircleShape)
                            .background(c.outline)
                    )
                }
            }

            val context = LocalContext.current
            val reducedMotion = remember(context) { AppMotion.isReducedMotion(context) }
            val carrierBadge = remember(dialedNumber) {
                BangladeshNumberUtils.detectOperatorBadge(dialedNumber)
            }

            if (isLandscapeSidePane) {
                // Permanently reserved empty typing area in landscape (no '+' icon when empty,
                // clipboard prefill and typed number + '+' icon + carrier badge fit without shifting buttons).
                val headerShape = RoundedCornerShape(AppRadius.xl)
                Surface(
                    shape = headerShape,
                    color = c.surfaceMuted.copy(alpha = if (c.isDark) 0.36f else 0.48f),
                    border = BorderStroke(1.dp, c.outline.copy(alpha = 0.38f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(landscapeHeaderHeight)
                        .testTag("dialpad_landscape_header_slot")
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        when {
                            hasClipboardPrefill -> {
                                val clipNum = clipboardSuggestedNumber.orEmpty()
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(headerShape)
                                        .pressScale()
                                        .clickable(onClick = onPasteClipboardNumber)
                                        .padding(horizontal = AppSpacing.s100, vertical = 4.dp)
                                        .testTag("dialpad_clipboard_prefill"),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)
                                ) {
                                    val prefillStyle = if (clipNum.length > 10) t.monoTitle else t.monoHeading
                                    Text(
                                        text = clipNum,
                                        style = prefillStyle,
                                        color = c.inkSecondary,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Surface(
                                        shape = CircleShape,
                                        color = c.mintSoft,
                                        border = BorderStroke(1.dp, c.mint.copy(alpha = 0.35f))
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(
                                                horizontal = AppSpacing.s100,
                                                vertical = 2.dp
                                            ),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = PhosphorIcons.Copy,
                                                contentDescription = null,
                                                tint = c.mintOnSoft,
                                                modifier = Modifier.size(11.dp)
                                            )
                                            Text(
                                                text = stringResource(R.string.dialpad_clipboard_tap_to_paste),
                                                style = t.caption5,
                                                color = c.mintOnSoft,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }

                            dialedNumber.isNotEmpty() -> {
                                Box(modifier = Modifier.fillMaxSize()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(AppSpacing.s600)
                                            .align(Alignment.TopCenter)
                                            .padding(top = 1.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        IconButton(
                                            onClick = { onSaveNumberClick(dialedNumber) },
                                            modifier = Modifier
                                                .size(AppSpacing.s600)
                                                .pressScale()
                                                .testTag("dialpad_add_contact_button")
                                        ) {
                                            Icon(
                                                imageVector = PhosphorIcons.Plus,
                                                contentDescription = stringResource(R.string.add_contact),
                                                tint = c.mint,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }

                                        val displayStyle = if (dialedNumber.length > 10) t.monoTitle else t.monoHeading
                                        DisposableEffect(Unit) {
                                            onDispose {
                                                focusManager.clearFocus(force = true)
                                            }
                                        }
                                        InterceptPlatformTextInput(
                                            interceptor = { _, _ -> awaitCancellation() }
                                        ) {
                                            BasicTextField(
                                                state = textFieldState,
                                                inputTransformation = dialpadInputTransformation,
                                                lineLimits = TextFieldLineLimits.SingleLine,
                                                textStyle = displayStyle.copy(
                                                    color = c.inkPrimary,
                                                    textAlign = TextAlign.Center
                                                ),
                                                cursorBrush = SolidColor(c.mint),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("dialpad_number_display")
                                            )
                                        }

                                        Spacer(modifier = Modifier.size(AppSpacing.s600))
                                    }

                                    if (carrierBadge != null) {
                                        Surface(
                                            shape = RoundedCornerShape(AppRadius.sm),
                                            color = c.surfaceMuted,
                                            border = BorderStroke(1.dp, c.outline),
                                            modifier = Modifier
                                                .align(Alignment.BottomCenter)
                                                .padding(bottom = 3.dp)
                                                .testTag("dialpad_carrier_badge")
                                        ) {
                                            Text(
                                                text = carrierBadge,
                                                style = t.caption5,
                                                color = c.inkSecondary,
                                                maxLines = 1,
                                                softWrap = false,
                                                modifier = Modifier.padding(
                                                    horizontal = AppSpacing.s75,
                                                    vertical = 1.dp
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
            } else {
                // Expandable Dialed Number Preview (or Launch Clipboard Prefill) in portrait
                AnimatedVisibility(
                    visible = dialedNumber.isNotEmpty() || hasClipboardPrefill,
                    enter = expandVertically(animationSpec = AppMotion.stateSpec()) + fadeIn(animationSpec = AppMotion.stateSpec()),
                    exit = shrinkVertically(animationSpec = AppMotion.stateSpec()) + fadeOut(animationSpec = AppMotion.stateSpec())
                ) {
                    if (hasClipboardPrefill) {
                        val clipNum = clipboardSuggestedNumber.orEmpty()
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(AppRadius.xl))
                                .pressScale()
                                .clickable(onClick = onPasteClipboardNumber)
                                .padding(
                                    horizontal = AppSpacing.s100,
                                    vertical = AppSpacing.s75
                                )
                                .testTag("dialpad_clipboard_prefill"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.s50)
                        ) {
                            val prefillStyle = if (clipNum.length > 13) t.monoTitle else t.monoHeading
                            Text(
                                text = clipNum,
                                style = prefillStyle,
                                color = c.inkSecondary,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Surface(
                                shape = CircleShape,
                                color = c.mintSoft,
                                border = BorderStroke(1.dp, c.mint.copy(alpha = 0.35f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(
                                        horizontal = AppSpacing.s100,
                                        vertical = 3.dp
                                    ),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = PhosphorIcons.Copy,
                                        contentDescription = null,
                                        tint = c.mintOnSoft,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.dialpad_clipboard_tap_to_paste),
                                        style = t.caption3,
                                        color = c.mintOnSoft,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    top = AppSpacing.s25,
                                    bottom = AppSpacing.s75
                                ),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = { onSaveNumberClick(dialedNumber) },
                                    modifier = Modifier
                                        .size(AppSpacing.s600)
                                        .pressScale()
                                        .testTag("dialpad_add_contact_button")
                                ) {
                                    Icon(
                                        imageVector = PhosphorIcons.Plus,
                                        contentDescription = stringResource(R.string.add_contact),
                                        tint = c.mint,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }

                                val displayStyle = if (dialedNumber.length > 13) t.monoTitle else t.monoHeading
                                DisposableEffect(Unit) {
                                    onDispose {
                                        focusManager.clearFocus(force = true)
                                    }
                                }
                                InterceptPlatformTextInput(
                                    interceptor = { _, _ -> awaitCancellation() }
                                ) {
                                    BasicTextField(
                                        state = textFieldState,
                                        inputTransformation = dialpadInputTransformation,
                                        lineLimits = TextFieldLineLimits.SingleLine,
                                        textStyle = displayStyle.copy(
                                            color = c.inkPrimary,
                                            textAlign = TextAlign.Center
                                        ),
                                        cursorBrush = SolidColor(c.mint),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("dialpad_number_display")
                                    )
                                }

                                Spacer(modifier = Modifier.size(AppSpacing.s600))
                            }

                            AnimatedVisibility(
                                visible = carrierBadge != null,
                                enter = AppMotion.gentleExpandEnter(reducedMotion),
                                exit = AppMotion.gentleExpandExit(reducedMotion)
                            ) {
                                if (carrierBadge != null) {
                                    Surface(
                                        shape = RoundedCornerShape(AppRadius.sm),
                                        color = c.surfaceMuted,
                                        border = BorderStroke(1.dp, c.outline),
                                        modifier = Modifier.testTag("dialpad_carrier_badge")
                                    ) {
                                        Text(
                                            text = carrierBadge,
                                            style = t.caption5,
                                            color = c.inkSecondary,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.padding(
                                                horizontal = AppSpacing.s75,
                                                vertical = AppSpacing.s25
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3x4 T9 Keypad Grid
            if (isLandscapeSidePane) {
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    val estimatedRowHeight = (maxHeight - (effectiveRowSpacing * 3)) / 4f
                    val digitStyle = when {
                        estimatedRowHeight < 42.dp -> t.monoDialKey.copy(fontSize = 18.sp, lineHeight = 20.sp)
                        estimatedRowHeight < 52.dp -> t.monoDialKey.copy(fontSize = 22.sp, lineHeight = 24.sp)
                        estimatedRowHeight < 64.dp -> t.monoDialKey.copy(fontSize = 26.sp, lineHeight = 29.sp)
                        else -> t.monoDialKey
                    }
                    val subLabelStyle = when {
                        estimatedRowHeight < 42.dp -> t.caption5.copy(fontSize = 8.sp, lineHeight = 9.sp)
                        estimatedRowHeight < 52.dp -> t.caption5.copy(fontSize = 9.sp, lineHeight = 10.sp)
                        else -> t.caption5
                    }
                    val voicemailIconSize = when {
                        estimatedRowHeight < 42.dp -> 11.dp
                        estimatedRowHeight < 52.dp -> 13.dp
                        else -> 15.dp
                    }
                    val showSubLabel = estimatedRowHeight >= 30.dp

                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(effectiveRowSpacing)
                    ) {
                        DialpadRows.forEach { row ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                row.forEach { key ->
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                            .padding(horizontal = AppSpacing.s50)
                                            .pressScale()
                                            .clip(RoundedCornerShape(AppRadius.xl))
                                            .combinedClickable(
                                                onClick = { handleDigitInput(key.primary) },
                                                onLongClick = {
                                                    key.longPressChar?.let { handleDigitInput(it) }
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
                                                style = digitStyle,
                                                color = c.inkPrimary
                                            )
                                            if (showSubLabel) {
                                                if (key.primary == '1') {
                                                    Icon(
                                                        imageVector = PhosphorIcons.Voicemail,
                                                        contentDescription = "Voicemail",
                                                        tint = c.inkTertiary,
                                                        modifier = Modifier.size(voicemailIconSize)
                                                    )
                                                } else {
                                                    Text(
                                                        text = key.subLabel,
                                                        style = subLabelStyle,
                                                        color = c.inkTertiary,
                                                        maxLines = 1
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(effectiveRowSpacing)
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
                                        .heightIn(min = scaledKeyHeight)
                                        .padding(
                                            horizontal = AppSpacing.s50,
                                            vertical = AppSpacing.s25
                                        )
                                        .pressScale()
                                        .clip(RoundedCornerShape(AppRadius.xl))
                                        .combinedClickable(
                                            onClick = { handleDigitInput(key.primary) },
                                            onLongClick = {
                                                key.longPressChar?.let { handleDigitInput(it) }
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
                                            style = t.monoDialKey,
                                            color = c.inkPrimary
                                        )
                                        if (key.primary == '1') {
                                            Icon(
                                                imageVector = PhosphorIcons.Voicemail,
                                                contentDescription = "Voicemail",
                                                tint = c.inkTertiary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        } else {
                                            Text(
                                                text = key.subLabel,
                                                style = t.caption5,
                                                color = c.inkTertiary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // First-launch SIP Swipe Discovery Pill Hint (only when swipeable pill is active)
            AnimatedVisibility(
                visible = buttonMode == DialpadCallButtonMode.SWIPEABLE_SIM_SIP && showSipSwipeHint,
                enter = fadeIn(animationSpec = AppMotion.stateSpec()) + expandVertically(animationSpec = AppMotion.stateSpec()),
                exit = fadeOut(animationSpec = AppMotion.stateSpec()) + shrinkVertically(animationSpec = AppMotion.stateSpec())
            ) {
                Surface(
                    shape = CircleShape,
                    color = c.mintSoft,
                    border = BorderStroke(1.dp, c.mint.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .padding(top = AppSpacing.s75)
                        .pressScale()
                        .clip(CircleShape)
                        .clickable(onClick = onDismissSipSwipeHint)
                        .testTag("dialpad_sip_swipe_hint")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s50),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s50)
                    ) {
                        Icon(
                            imageVector = PhosphorIcons.CaretUp,
                            contentDescription = null,
                            tint = c.mintOnSoft,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (accounts.isEmpty()) {
                                "Swipe up on call button to add SIP calling"
                            } else {
                                "Swipe up on call button for SIP calling"
                            },
                            style = t.caption3,
                            color = c.mintOnSoft
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(if (isLandscapeSidePane) 4.dp else AppSpacing.s100))

            // Bottom Action Row: Hide Dialpad | Smart Call Pill | Backspace
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = AppSpacing.s50),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.s100)
            ) {
                IconButton(
                    onClick = onCollapseClick,
                    modifier = Modifier
                        .size(AppSpacing.s600)
                        .pressScale()
                        .testTag("dialpad_collapse_button")
                ) {
                    Icon(
                        imageVector = PhosphorIcons.Keypad,
                        contentDescription = "Hide dialpad",
                        tint = c.inkPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }

                when (buttonMode) {
                    DialpadCallButtonMode.SIM_ONLY -> {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(effectivePillHeight)
                                .pressScale()
                                .then(
                                    if (isDefaultSurface || surfacePolicy.theme == AppSurfaceTheme.FROSTED_GLASS) {
                                        Modifier
                                            .clip(RoundedCornerShape(AppRadius.xl))
                                            .background(c.mint)
                                    } else {
                                        Modifier.clayInteractiveSurface(
                                            shape = RoundedCornerShape(AppRadius.xl),
                                            baseColor = c.mint,
                                            isDark = c.isDark,
                                            policy = surfacePolicy
                                        )
                                    }
                                )
                                .testTag("dialpad_sim_only_call_pill")
                        ) {
                            SimCallPillPage(
                                activeSims = activeSims,
                                onCallWithSim = onCallWithSim,
                                hasEdgeDots = false
                            )
                        }
                    }

                    DialpadCallButtonMode.SPLIT_ONE_SIM_ONE_SIP -> {
                        SplitOneSimOneSipCallPill(
                            sim = activeSims.firstOrNull() ?: TelecomSimInfo(
                                slotIndex = 1,
                                subscriptionId = -1,
                                displayName = "SIM 1",
                                carrierName = "SIM 1"
                            ),
                            account = accounts.first(),
                            pillHeightDp = effectivePillHeight,
                            onCallWithSim = onCallWithSim,
                            onCallWithAccount = { onCallWithAccount(0) },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    DialpadCallButtonMode.UNIFIED_ACCOUNT_PICKER -> {
                        val totalLines = activeSims.size.coerceAtLeast(1) + accounts.size
                        UnifiedAccountPickerCallPill(
                            totalLines = totalLines,
                            pillHeightDp = effectivePillHeight,
                            onClick = onOpenUnifiedAccountPicker,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    DialpadCallButtonMode.SWIPEABLE_SIM_SIP -> {
                        SwipeableSimSipCallPill(
                            activeSims = activeSims,
                            accounts = accounts,
                            pillHeightDp = effectivePillHeight,
                            showDiscoveryPeek = showSipSwipeHint,
                            onDismissHint = onDismissSipSwipeHint,
                            onCallWithSim = onCallWithSim,
                            onCallWithAccount = onCallWithAccount,
                            onAddSipAccountClick = onAddSipAccountClick,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    DialpadCallButtonMode.SIP_ONLY -> {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(effectivePillHeight)
                                .pressScale()
                                .clip(RoundedCornerShape(AppRadius.xl))
                                .background(c.mint)
                        ) {
                            SipCallPillPage(
                                accounts = accounts,
                                hasEdgeDots = false,
                                onCallWithAccount = onCallWithAccount,
                                onAddSipAccountClick = onAddSipAccountClick
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .size(AppSpacing.s600)
                        .pressScale()
                        .clip(CircleShape)
                        .combinedClickable(
                            onClick = handleBackspaceInput,
                            onLongClick = handleClearInput
                        )
                        .testTag("dialpad_backspace_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = PhosphorIcons.Backspace,
                        contentDescription = "Delete digit",
                        tint = if (dialedNumber.isNotEmpty() || hasClipboardPrefill) c.inkPrimary else c.inkTertiary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SplitOneSimOneSipCallPill(
    sim: TelecomSimInfo,
    account: SipAccountConfig,
    pillHeightDp: Dp,
    onCallWithSim: (TelecomSimInfo?) -> Unit,
    onCallWithAccount: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    Row(
        modifier = modifier
            .height(pillHeightDp)
            .clip(RoundedCornerShape(AppRadius.xl))
            .background(c.mint)
            .testTag("dialpad_split_sim_sip_pill"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .pressScale()
                .clickable { onCallWithSim(sim) }
                .padding(horizontal = AppSpacing.s100)
                .testTag("dialpad_sim_call_${sim.slotIndex}"),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SimSlotPhoneIcon(slotNumber = sim.slotIndex)
            Spacer(modifier = Modifier.width(AppSpacing.s75))
            Text(
                text = sim.displayName,
                style = t.buttonSm,
                color = c.onAccent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Box(
            modifier = Modifier
                .width(1.dp)
                .height(AppSpacing.s300)
                .background(c.onAccent.copy(alpha = 0.30f))
        )
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .pressScale()
                .clickable(onClick = onCallWithAccount)
                .padding(horizontal = AppSpacing.s100)
                .testTag("dialpad_call_account_1"),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = PhosphorIcons.PhoneFilled,
                contentDescription = "Call with ${account.displayName}",
                tint = c.onAccent,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(AppSpacing.s50))
            Text(
                text = account.displayName,
                style = t.buttonSm,
                color = c.onAccent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun UnifiedAccountPickerCallPill(
    totalLines: Int,
    pillHeightDp: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    Row(
        modifier = modifier
            .height(pillHeightDp)
            .pressScale()
            .clip(RoundedCornerShape(AppRadius.xl))
            .background(c.mint)
            .clickable(onClick = onClick)
            .padding(horizontal = AppSpacing.s200)
            .testTag("dialpad_unified_call_button"),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = PhosphorIcons.PhoneFilled,
            contentDescription = stringResource(R.string.dial_popup_title),
            tint = c.onAccent,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(AppSpacing.s75))
        Text(
            text = stringResource(R.string.dialpad_unified_call),
            style = t.buttonSm,
            color = c.onAccent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (totalLines > 1) {
            Spacer(modifier = Modifier.width(AppSpacing.s75))
            Surface(
                shape = CircleShape,
                color = c.onAccent.copy(alpha = 0.22f)
            ) {
                Text(
                    text = "$totalLines",
                    style = t.monoCaption,
                    color = c.onAccent,
                    modifier = Modifier.padding(horizontal = AppSpacing.s75, vertical = AppSpacing.s25)
                )
            }
        }
    }
}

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
    val c = LocalAppColors.current
    val context = LocalContext.current
    val reducedMotion = remember(context) { AppMotion.isReducedMotion(context) }
    val pillHeightPx = with(LocalDensity.current) { pillHeightDp.toPx() }
    val coroutineScope = rememberCoroutineScope()

    var currentPage by remember { mutableIntStateOf(0) }
    val trackOffsetPx = remember { Animatable(0f) }

    // First-launch weighted decelerating peek animation revealing the swiped-up SIP row
    LaunchedEffect(showDiscoveryPeek, reducedMotion) {
        if (showDiscoveryPeek && currentPage == 0 && !reducedMotion) {
            delay(550L)
            repeat(2) {
                if (currentPage != 0) return@LaunchedEffect
                trackOffsetPx.animateTo(
                    targetValue = -pillHeightPx * 0.68f,
                    animationSpec = AppMotion.layoutSpec()
                )
                delay(650L)
                trackOffsetPx.animateTo(
                    targetValue = 0f,
                    animationSpec = AppMotion.layoutSpec()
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
            if (reducedMotion) {
                trackOffsetPx.snapTo(-clampedPage * pillHeightPx)
            } else {
                trackOffsetPx.animateTo(
                    targetValue = -clampedPage * pillHeightPx,
                    animationSpec = AppMotion.layoutSpec()
                )
            }
        }
    }

    Box(
        modifier = modifier
            .height(pillHeightDp)
            .clip(RoundedCornerShape(AppRadius.xl))
            .background(c.mint)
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

        Box(
            modifier = Modifier
                .fillMaxSize()
                .offset { IntOffset(0, (trackOffsetPx.value + pillHeightPx).roundToInt()) }
        ) {
            SipCallPillPage(
                accounts = accounts,
                hasEdgeDots = true,
                onCallWithAccount = onCallWithAccount,
                onAddSipAccountClick = {
                    if (showDiscoveryPeek) onDismissHint()
                    onAddSipAccountClick()
                }
            )
        }

        // Slim Tappable Vertical 2-Dot Page Indicator overlaid cleanly on right edge
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .width(SplitCallPillLayout.EDGE_DOT_RAIL_WIDTH_DP.dp)
                .padding(end = 3.dp)
                .clickable { animateToPage(if (currentPage == 0) 1 else 0) }
                .testTag("swipeable_call_pill_toggle"),
            contentAlignment = Alignment.Center
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(AppSpacing.s50),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 3.dp, height = if (currentPage == 0) AppSpacing.s75 else 3.dp)
                        .clip(CircleShape)
                        .background(c.onAccent.copy(alpha = if (currentPage == 0) 0.95f else 0.42f))
                )
                Box(
                    modifier = Modifier
                        .size(width = 3.dp, height = if (currentPage == 1) AppSpacing.s75 else 3.dp)
                        .clip(CircleShape)
                        .background(c.onAccent.copy(alpha = if (currentPage == 1) 0.95f else 0.42f))
                )
            }
        }
    }
}

@Composable
private fun SimCallPillPage(
    activeSims: List<TelecomSimInfo>,
    onCallWithSim: (TelecomSimInfo?) -> Unit,
    hasEdgeDots: Boolean = true
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val sims = activeSims.ifEmpty {
        listOf(TelecomSimInfo(slotIndex = 1, subscriptionId = -1, displayName = "SIM 1", carrierName = "SIM 1"))
    }
    val visibleSims = sims.take(2)
    val isSplit = visibleSims.size == 2
    val splitInsets = remember(hasEdgeDots) { SplitCallPillLayout.resolveInsets(hasEdgeDots) }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .then(
                if (!isSplit) {
                    Modifier.padding(horizontal = 16.dp)
                } else {
                    Modifier.padding(
                        start = splitInsets.outerStartDp.dp,
                        end = splitInsets.outerEndDp.dp
                    )
                }
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        visibleSims.forEachIndexed { idx, sim ->
            if (idx > 0) {
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(AppSpacing.s300)
                        .background(c.onAccent.copy(alpha = 0.30f))
                )
            }
            Row(
                modifier = Modifier
                    .weight(1f, fill = true)
                    .fillMaxHeight()
                    .pressScale()
                    .clickable { onCallWithSim(sim) }
                    .padding(
                        start = when {
                            !isSplit -> AppSpacing.s75
                            idx == 0 -> splitInsets.leftStartDp.dp
                            else -> splitInsets.rightStartDp.dp
                        },
                        end = when {
                            !isSplit -> AppSpacing.s75
                            idx == 0 -> splitInsets.leftEndDp.dp
                            else -> splitInsets.rightEndDp.dp
                        }
                    )
                    .testTag("dialpad_sim_call_${sim.slotIndex}"),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SimSlotPhoneIcon(slotNumber = sim.slotIndex)
                Spacer(modifier = Modifier.width(AppSpacing.s75))
                Text(
                    text = sim.displayName,
                    style = t.buttonSm,
                    color = c.onAccent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SimSlotPhoneIcon(slotNumber: Int) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    Box(
        modifier = Modifier.size(22.dp),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = PhosphorIcons.PhoneFilled,
            contentDescription = null,
            tint = c.onAccent,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = "$slotNumber",
            style = t.monoCaption,
            color = c.onAccent,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(x = 3.dp, y = (-3).dp)
        )
    }
}

@Composable
private fun SipCallPillPage(
    accounts: List<SipAccountConfig>,
    hasEdgeDots: Boolean,
    onCallWithAccount: (Int) -> Unit,
    onAddSipAccountClick: () -> Unit
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val singleSymmetricInset = if (hasEdgeDots) 16.dp else AppSpacing.s100

    when {
        accounts.isEmpty() -> {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .pressScale()
                    .clickable(onClick = onAddSipAccountClick)
                    .padding(horizontal = singleSymmetricInset)
                    .testTag("dialpad_add_sip_account_button"),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = PhosphorIcons.UserPlus,
                    contentDescription = stringResource(R.string.dialpad_add_account),
                    tint = c.onAccent,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(AppSpacing.s75))
                Text(
                    text = stringResource(R.string.dialpad_add_account),
                    style = t.buttonSm,
                    color = c.onAccent,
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
                    .pressScale()
                    .clickable { onCallWithAccount(0) }
                    .padding(horizontal = singleSymmetricInset)
                    .testTag("dialpad_call_button"),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = PhosphorIcons.PhoneFilled,
                    contentDescription = "Call with ${acc.displayName}",
                    tint = c.onAccent,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(AppSpacing.s75))
                Text(
                    text = acc.displayName,
                    style = t.buttonSm,
                    color = c.onAccent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        accounts.size == 2 -> {
            val splitInsets = remember(hasEdgeDots) { SplitCallPillLayout.resolveInsets(hasEdgeDots) }
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        start = splitInsets.outerStartDp.dp,
                        end = splitInsets.outerEndDp.dp
                    ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                accounts.forEachIndexed { idx, acc ->
                    if (idx > 0) {
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(AppSpacing.s300)
                                .background(c.onAccent.copy(alpha = 0.30f))
                        )
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f, fill = true)
                            .fillMaxHeight()
                            .pressScale()
                            .clickable { onCallWithAccount(idx) }
                            .padding(
                                start = if (idx == 0) splitInsets.leftStartDp.dp else splitInsets.rightStartDp.dp,
                                end = if (idx == 0) splitInsets.leftEndDp.dp else splitInsets.rightEndDp.dp
                            )
                            .testTag("dialpad_call_account_${idx + 1}"),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = PhosphorIcons.PhoneFilled,
                            contentDescription = "Call with ${acc.displayName}",
                            tint = c.onAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(AppSpacing.s50))
                        Text(
                            text = acc.displayName,
                            style = t.buttonSm,
                            color = c.onAccent,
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
                    .pressScale()
                    .clickable { onCallWithAccount(-1) }
                    .padding(horizontal = singleSymmetricInset)
                    .testTag("dialpad_call_picker_button"),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = PhosphorIcons.PhoneFilled,
                    contentDescription = stringResource(R.string.dial_popup_title),
                    tint = c.onAccent,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(AppSpacing.s75))
                Text(
                    text = stringResource(R.string.dialpad_sip_call_multi),
                    style = t.buttonSm,
                    color = c.onAccent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.width(AppSpacing.s75))
                Surface(
                    shape = CircleShape,
                    color = c.onAccent.copy(alpha = 0.22f)
                ) {
                    Text(
                        text = "${accounts.size}",
                        style = t.monoCaption,
                        color = c.onAccent,
                        modifier = Modifier.padding(horizontal = AppSpacing.s75, vertical = AppSpacing.s25)
                    )
                }
            }
        }
    }
}
