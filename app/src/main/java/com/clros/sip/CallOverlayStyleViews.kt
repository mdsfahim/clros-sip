package com.clros.sip

import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.DashPathEffect
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.provider.Settings
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewOutlineProvider
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.clros.R
import com.clros.ui.theme.CallPulseMotionStyle
import com.clros.ui.theme.ResolvedCallPulseEffect

/**
 * Immutable render key for floating overlay action controls so 1-second call duration ticks
 * update only text labels without recreating button backgrounds or interrupting active touches.
 */
internal data class OverlayButtonRenderState(
    val incoming: Boolean,
    val speakerOn: Boolean
)

/**
 * Contract returned by [CallOverlayStyleViews.create] so [CallOverlayController] can bind live
 * [CallUiState] updates, attach swipe-up/tap-expand gestures, and tear down animators cleanly
 * across all 8 floating overlay designs without coupling to individual view trees.
 */
internal interface CallOverlayViewBinding {
    val outerView: View
    val swipeTargetCard: View
    val tapExpandView: View
    fun bind(call: CallUiState)
    fun release()
}

/**
 * Native Android View & custom Drawable builders for all 8 [FloatingOverlayStyle] designs in both
 * Light and Dark palettes (with [FloatingOverlayStyle.TERMINAL_CLI] staying authentically dark).
 *
 * Interactive controls register permanent click listeners at view creation (with tactile & press
 * feedback) and diff visual button updates via [OverlayButtonRenderState] so timer ticks never
 * swallow taps. We intentionally omit `filterTouchesWhenObscured` because OEM system overlays
 * (Smart Sidebar, Live Alerts, screen dimmers) mark overlay windows as partially obscured and
 * would otherwise silently drop every button tap and swipe gesture.
 */
internal object CallOverlayStyleViews {

    fun create(
        context: Context,
        style: FloatingOverlayStyle,
        isDark: Boolean,
        onAnswer: () -> Unit,
        onDeclineOrHangup: () -> Unit,
        onToggleSpeaker: () -> Unit
    ): CallOverlayViewBinding {
        val baseBinding = when (style) {
            FloatingOverlayStyle.CLASSIC_PILL ->
                buildClassicPill(context, isDark, onAnswer, onDeclineOrHangup, onToggleSpeaker)
            FloatingOverlayStyle.DARK_AVATAR_PILL ->
                buildAvatarPill(context, isDark, onAnswer, onDeclineOrHangup, onToggleSpeaker)
            FloatingOverlayStyle.CLEAN_LIGHT_CARD ->
                buildCleanCard(context, isDark, onAnswer, onDeclineOrHangup, onToggleSpeaker)
            FloatingOverlayStyle.TICKET_STUB ->
                buildTicketStub(context, isDark, onAnswer, onDeclineOrHangup, onToggleSpeaker)
            FloatingOverlayStyle.BENTO_DARK ->
                buildBentoGrid(context, isDark, onAnswer, onDeclineOrHangup, onToggleSpeaker)
            FloatingOverlayStyle.NEO_BRUTALIST ->
                buildNeoBrutalist(context, isDark, onAnswer, onDeclineOrHangup, onToggleSpeaker)
            FloatingOverlayStyle.SPLIT_BAR_DARK ->
                buildSplitBar(context, isDark, onAnswer, onDeclineOrHangup, onToggleSpeaker)
            FloatingOverlayStyle.TERMINAL_CLI ->
                buildTerminalCli(context, onAnswer, onDeclineOrHangup, onToggleSpeaker)
        }
        return OverlayPulseBindingDecorator(
            delegate = baseBinding,
            context = context,
            pulseStyleProvider = { CallOverlayController.runtimePulseStyle.value }
        )
    }

    // -------------------------------------------------------------------------
    // 1. Classic Pill (22dp rounded rectangle, 50dp circles — Light & Dark modes)
    // -------------------------------------------------------------------------
    private fun buildClassicPill(
        context: Context,
        isDark: Boolean,
        onAnswer: () -> Unit,
        onDeclineOrHangup: () -> Unit,
        onToggleSpeaker: () -> Unit
    ): CallOverlayViewBinding {
        val dp = context.dpHelper()
        val bg = if (isDark) "#1E1F21" else "#FFFFFF"
        val border = if (isDark) "#2E3033" else "#DFE4EC"
        val titleColor = if (isDark) "#DCDEDF" else "#141820"
        val numberColor = if (isDark) "#A7ACAA" else "#475467"
        val subColor = if (isDark) "#959A98" else "#667085"
        val slotTextColor = if (isDark) "#D5D8D6" else "#1F2937"
        val slotStroke = if (isDark) "#6F7372" else "#B8C1D1"
        val declineBg = if (isDark) "#C63628" else "#D93829"
        val answerBg = if (isDark) "#21C17A" else "#1FB872"
        val answerIconColor = Color.WHITE
        val spkInactiveBg = if (isDark) "#2E2F31" else "#ECEFF4"
        val spkInactiveIcon = if (isDark) Color.WHITE else Color.parseColor("#1F2937")

        val outer = createOuterContainer(context, dp)
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = roundedDrawable(Color.parseColor(bg), dp(22).toFloat(), dp(1), Color.parseColor(border))
            elevation = dp(8).toFloat()
            setPadding(dp(12), dp(11), dp(12), dp(11))
        }

        val endBtn = circleIconButton(context, dp, 50, declineBg, R.drawable.ic_overlay_call_end, Color.WHITE, R.string.action_end_call, onDeclineOrHangup).apply {
            val pad = dp(13); setPadding(pad, pad, pad, pad)
        }
        val centerCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(10); marginEnd = dp(10)
            }
        }
        val titleTv = singleLineText(context, titleColor, 17f, bold = true, gravity = Gravity.CENTER).apply {
            includeFontPadding = false
        }
        val numberTv = singleLineText(context, numberColor, 12.5f, bold = false, gravity = Gravity.CENTER).apply {
            fontFeatureSettings = "tnum"
            includeFontPadding = false
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(2)
            }
            visibility = View.GONE
        }
        val slotMeta = createSlotMetaRow(
            context = context,
            dp = dp,
            gravity = Gravity.CENTER,
            slotTextColorHex = slotTextColor,
            slotStrokeColorHex = slotStroke,
            subTextColorHex = subColor,
            slotTextSp = 11f,
            subTextSp = 12f,
            badgeCornerDp = 5,
            badgePadHDp = 6,
            badgePadVDp = 2,
            topMarginDp = 4
        )
        centerCol.addView(titleTv); centerCol.addView(numberTv); centerCol.addView(slotMeta.row)

        val ansBtn = circleIconButton(context, dp, 50, answerBg, R.drawable.ic_overlay_call, answerIconColor, R.string.action_answer, onAnswer).apply {
            val pad = dp(13); setPadding(pad, pad, pad, pad)
        }
        val spkBtn = circleIconButton(context, dp, 50, spkInactiveBg, R.drawable.ic_overlay_speaker, spkInactiveIcon, R.string.action_speaker, onToggleSpeaker).apply {
            val pad = dp(13); setPadding(pad, pad, pad, pad)
            visibility = View.GONE
        }

        card.addView(endBtn); card.addView(centerCol); card.addView(ansBtn); card.addView(spkBtn)
        outer.addView(card, matchWrapParams())

        var pulse: ObjectAnimator? = null
        var lastControlState: OverlayButtonRenderState? = null
        return object : CallOverlayViewBinding {
            override val outerView: View = outer
            override val swipeTargetCard: View = card
            override val tapExpandView: View = centerCol
            override fun bind(call: CallUiState) {
                val incoming = call.phase == CallPhase.INCOMING_RINGING
                titleTv.setTextIfChanged(call.title)
                val mini = CallOverlayController.formatMiniNumber(call)
                numberTv.setTextIfChanged(mini.orEmpty())
                numberTv.setVisibilityIfChanged(if (mini != null) View.VISIBLE else View.GONE)
                slotMeta.bind(call)

                val nextControlState = OverlayButtonRenderState(incoming, call.isSpeakerOn)
                if (lastControlState != nextControlState) {
                    lastControlState = nextControlState
                    endBtn.contentDescription = context.getString(if (incoming) R.string.action_decline else R.string.action_end_call)
                    if (incoming) {
                        ansBtn.visibility = View.VISIBLE; spkBtn.visibility = View.GONE
                        pulse = if (shouldPulseAnswerButton(context)) {
                            startPulseIfNeeded(ansBtn, pulse)
                        } else {
                            stopPulse(ansBtn, pulse)
                        }
                    } else {
                        pulse = stopPulse(ansBtn, pulse)
                        ansBtn.visibility = View.GONE; spkBtn.visibility = View.VISIBLE
                        spkBtn.background = circleDrawable(Color.parseColor(if (call.isSpeakerOn) answerBg else spkInactiveBg))
                        spkBtn.setColorFilter(if (call.isSpeakerOn) answerIconColor else spkInactiveIcon)
                    }
                } else if (incoming) {
                    pulse = if (shouldPulseAnswerButton(context)) {
                        startPulseIfNeeded(ansBtn, pulse)
                    } else {
                        stopPulse(ansBtn, pulse)
                    }
                }
            }
            override fun release() { pulse = stopPulse(ansBtn, pulse) }
        }
    }

    // -------------------------------------------------------------------------
    // 2. Avatar Pill (full capsule, circular avatar left, twin action circles right)
    // -------------------------------------------------------------------------
    private fun buildAvatarPill(
        context: Context,
        isDark: Boolean,
        onAnswer: () -> Unit,
        onDeclineOrHangup: () -> Unit,
        onToggleSpeaker: () -> Unit
    ): CallOverlayViewBinding {
        val dp = context.dpHelper()
        val bg = if (isDark) "#23252C" else "#FFFFFF"
        val border = if (isDark) "#303440" else "#E2E6EC"
        val titleColor = if (isDark) "#FFFFFF" else "#141820"
        val mutedColor = if (isDark) "#A1A7B5" else "#646D7C"
        val spkInactiveBg = if (isDark) "#3D414C" else "#ECEFF4"
        val spkInactiveIcon = if (isDark) Color.WHITE else Color.parseColor("#1D2330")

        val outer = createOuterContainer(context, dp)
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = roundedDrawable(Color.parseColor(bg), dp(999).toFloat(), dp(1), Color.parseColor(border))
            elevation = dp(6).toFloat()
            setPadding(dp(8), dp(6), dp(8), dp(6))
        }

        val avatarTv = avatarBadgeView(context, dp, 40, isCircle = true, "#2563EB", "#0EA5E9", Color.WHITE).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
        }
        val infoCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(8); marginEnd = dp(8)
            }
        }
        val topLabelTv = singleLineText(context, mutedColor, 10.5f, bold = false, gravity = Gravity.START).apply {
            includeFontPadding = false
        }
        val nameTv = singleLineText(context, titleColor, 14.5f, bold = true, gravity = Gravity.START).apply {
            includeFontPadding = false
        }
        val midNumberTv = singleLineText(context, mutedColor, 11f, bold = false, gravity = Gravity.START).apply {
            fontFeatureSettings = "tnum"
            includeFontPadding = false
            visibility = View.GONE
        }
        val slotPillBg = if (isDark) "#323642" else "#EEF1F6"
        val slotPillStroke = if (isDark) "#464C5C" else "#D0D7E2"
        val bottomRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(2)
            }
        }
        val slotPillTv = TextView(context).apply {
            background = roundedDrawable(Color.parseColor(slotPillBg), dp(999).toFloat(), dp(1), Color.parseColor(slotPillStroke))
            setTextColor(Color.parseColor(titleColor))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            includeFontPadding = false
            gravity = Gravity.CENTER
            setPadding(dp(6), dp(1), dp(6), dp(1))
        }
        val bottomLineTv = singleLineText(context, mutedColor, 11f, bold = false, gravity = Gravity.START).apply {
            fontFeatureSettings = "tnum"
            includeFontPadding = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginStart = dp(5)
            }
        }
        bottomRow.addView(slotPillTv); bottomRow.addView(bottomLineTv)
        infoCol.addView(topLabelTv); infoCol.addView(nameTv); infoCol.addView(midNumberTv); infoCol.addView(bottomRow)

        val endBtn = circleIconButton(context, dp, 40, "#F02E14", R.drawable.ic_overlay_call_end, Color.WHITE, R.string.action_decline, onDeclineOrHangup).apply {
            val pad = dp(10); setPadding(pad, pad, pad, pad)
        }
        val ansBtn = circleIconButton(context, dp, 40, "#1ED74B", R.drawable.ic_overlay_call, Color.WHITE, R.string.action_answer, onAnswer).apply {
            val pad = dp(10); setPadding(pad, pad, pad, pad)
            (layoutParams as LinearLayout.LayoutParams).marginStart = dp(6)
        }
        val spkBtn = circleIconButton(context, dp, 40, spkInactiveBg, R.drawable.ic_overlay_speaker, spkInactiveIcon, R.string.action_speaker, onToggleSpeaker).apply {
            val pad = dp(10); setPadding(pad, pad, pad, pad)
            (layoutParams as LinearLayout.LayoutParams).marginStart = dp(6)
            visibility = View.GONE
        }

        card.addView(avatarTv); card.addView(infoCol); card.addView(endBtn); card.addView(ansBtn); card.addView(spkBtn)
        outer.addView(card, matchWrapParams())

        var pulse: ObjectAnimator? = null
        var lastControlState: OverlayButtonRenderState? = null
        return object : CallOverlayViewBinding {
            override val outerView: View = outer
            override val swipeTargetCard: View = card
            override val tapExpandView: View = infoCol
            override fun bind(call: CallUiState) {
                val incoming = call.phase == CallPhase.INCOMING_RINGING
                val slotLabel = CallOverlayController.formatSlotBadge(call)
                val mini = CallOverlayController.formatMiniNumber(call)
                avatarTv.setTextIfChanged(callerInitial(call.title))
                slotPillTv.setTextIfChanged(slotLabel)
                if (incoming) {
                    topLabelTv.setVisibilityIfChanged(View.VISIBLE)
                    topLabelTv.setTextIfChanged("Incoming call")
                    nameTv.setTextIfChanged(call.title)
                    midNumberTv.setVisibilityIfChanged(View.GONE)
                    val incomingMeta = mini ?: CallOverlayController.formatMetaSubtitle(call)
                    bottomLineTv.setTextIfChanged(incomingMeta)
                    bottomLineTv.setVisibilityIfChanged(if (incomingMeta.isNotBlank()) View.VISIBLE else View.GONE)
                } else {
                    topLabelTv.setVisibilityIfChanged(View.GONE)
                    nameTv.setTextIfChanged(call.title)
                    midNumberTv.setTextIfChanged(mini.orEmpty())
                    midNumberTv.setVisibilityIfChanged(if (mini != null) View.VISIBLE else View.GONE)
                    val primaryStatus = CallOverlayController.formatOverlayPrimaryStatus(
                        call = call,
                        includeRecordingSuffix = true
                    )
                    bottomLineTv.setTextIfChanged(primaryStatus)
                    bottomLineTv.setVisibilityIfChanged(if (primaryStatus.isNotBlank()) View.VISIBLE else View.GONE)
                }

                val nextControlState = OverlayButtonRenderState(incoming, call.isSpeakerOn)
                if (lastControlState != nextControlState) {
                    lastControlState = nextControlState
                    if (incoming) {
                        ansBtn.visibility = View.VISIBLE; spkBtn.visibility = View.GONE
                        endBtn.contentDescription = context.getString(R.string.action_decline)
                        pulse = if (shouldPulseAnswerButton(context)) {
                            startPulseIfNeeded(ansBtn, pulse)
                        } else {
                            stopPulse(ansBtn, pulse)
                        }
                    } else {
                        pulse = stopPulse(ansBtn, pulse)
                        ansBtn.visibility = View.GONE; spkBtn.visibility = View.VISIBLE
                        endBtn.contentDescription = context.getString(R.string.action_end_call)
                        spkBtn.background = circleDrawable(Color.parseColor(if (call.isSpeakerOn) "#1ED74B" else spkInactiveBg))
                        spkBtn.setColorFilter(if (call.isSpeakerOn) Color.WHITE else spkInactiveIcon)
                    }
                } else if (incoming) {
                    pulse = if (shouldPulseAnswerButton(context)) {
                        startPulseIfNeeded(ansBtn, pulse)
                    } else {
                        stopPulse(ansBtn, pulse)
                    }
                }
            }
            override fun release() { pulse = stopPulse(ansBtn, pulse) }
        }
    }

    // -------------------------------------------------------------------------
    // 3. Clean Card (soft white / dark slate card + full-width bottom action pills)
    // -------------------------------------------------------------------------
    private fun buildCleanCard(
        context: Context,
        isDark: Boolean,
        onAnswer: () -> Unit,
        onDeclineOrHangup: () -> Unit,
        onToggleSpeaker: () -> Unit
    ): CallOverlayViewBinding {
        val dp = context.dpHelper()
        val bg = if (isDark) "#1B1F27" else "#FFFFFF"
        val border = if (isDark) "#2B3140" else "#E6EAF0"
        val titleColor = if (isDark) "#F4F6FA" else "#141820"
        val numberColor = if (isDark) "#B8C0D0" else "#4B5563"
        val subColor = if (isDark) "#97A0B3" else "#6B7280"
        val declineBg = if (isDark) "#2A303E" else "#F1F3F6"
        val declineFg = if (isDark) "#E2E8F0" else "#475569"
        val endBg = if (isDark) "#3E1E22" else "#FEE2E2"
        val endFg = if (isDark) "#FCA5A5" else "#DC2626"

        val outer = createOuterContainer(context, dp)
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedDrawable(Color.parseColor(bg), dp(22).toFloat(), dp(1), Color.parseColor(border))
            elevation = dp(8).toFloat()
            setPadding(dp(14), dp(14), dp(14), dp(14))
        }

        val headerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val avatarTv = avatarBadgeView(context, dp, 46, isCircle = true, "#5B9BFF", "#38D4BA", Color.WHITE)
        val textCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(12) }
        }
        val titleTv = singleLineText(context, titleColor, 16.5f, bold = true, gravity = Gravity.START).apply {
            includeFontPadding = false
        }
        val numberTv = singleLineText(context, numberColor, 12f, bold = false, gravity = Gravity.START).apply {
            fontFeatureSettings = "tnum"
            includeFontPadding = false
            visibility = View.GONE
        }
        val slotStroke = if (isDark) "#5A6478" else "#B8C2D1"
        val slotMeta = createSlotMetaRow(
            context = context,
            dp = dp,
            gravity = Gravity.START or Gravity.CENTER_VERTICAL,
            slotTextColorHex = titleColor,
            slotStrokeColorHex = slotStroke,
            subTextColorHex = subColor,
            slotTextSp = 10f,
            subTextSp = 11.5f,
            badgeCornerDp = 5,
            badgePadHDp = 5,
            badgePadVDp = 1,
            topMarginDp = 3
        )
        textCol.addView(titleTv); textCol.addView(numberTv); textCol.addView(slotMeta.row)
        headerRow.addView(avatarTv); headerRow.addView(textCol)

        var currentlyIncoming = true
        val btnRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(12)
            }
        }
        val leftBtn = pillLabelButton(context, dp, declineBg, declineFg, "Decline", onDeclineOrHangup).apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(46), 1f).apply { marginEnd = dp(8) }
        }
        val rightBtn = pillLabelButton(context, dp, "#18C95E", "#FFFFFF", "Answer", {
            if (currentlyIncoming) onAnswer() else onToggleSpeaker()
        }).apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(46), 1f)
        }
        btnRow.addView(leftBtn); btnRow.addView(rightBtn)

        card.addView(headerRow); card.addView(btnRow)
        outer.addView(card, matchWrapParams())

        var lastControlState: OverlayButtonRenderState? = null
        return object : CallOverlayViewBinding {
            override val outerView: View = outer
            override val swipeTargetCard: View = card
            override val tapExpandView: View = headerRow
            override fun bind(call: CallUiState) {
                val incoming = call.phase == CallPhase.INCOMING_RINGING
                val mini = CallOverlayController.formatMiniNumber(call)
                avatarTv.text = callerInitial(call.title)
                titleTv.text = call.title
                numberTv.text = mini.orEmpty()
                numberTv.visibility = if (mini != null) View.VISIBLE else View.GONE
                slotMeta.bind(call)

                val nextControlState = OverlayButtonRenderState(incoming, call.isSpeakerOn)
                if (lastControlState != nextControlState) {
                    lastControlState = nextControlState
                    currentlyIncoming = incoming
                    if (incoming) {
                        leftBtn.text = "Decline"
                        leftBtn.setTextColor(Color.parseColor(declineFg))
                        leftBtn.background = roundedDrawable(Color.parseColor(declineBg), dp(14).toFloat(), 0, 0)
                        rightBtn.text = "Answer"
                        rightBtn.setTextColor(Color.WHITE)
                        rightBtn.background = roundedDrawable(Color.parseColor("#18C95E"), dp(14).toFloat(), 0, 0)
                    } else {
                        leftBtn.text = "End"
                        leftBtn.setTextColor(Color.parseColor(endFg))
                        leftBtn.background = roundedDrawable(Color.parseColor(endBg), dp(14).toFloat(), 0, 0)
                        rightBtn.text = if (call.isSpeakerOn) "Speaker On" else "Speaker"
                        rightBtn.setTextColor(if (call.isSpeakerOn) Color.WHITE else Color.parseColor(declineFg))
                        rightBtn.background = roundedDrawable(Color.parseColor(if (call.isSpeakerOn) "#18C95E" else declineBg), dp(14).toFloat(), 0, 0)
                    }
                }
            }
            override fun release() = Unit
        }
    }

    // -------------------------------------------------------------------------
    // 4. Ticket Stub (perforated vertical dashed tear line + top/bottom notches)
    // -------------------------------------------------------------------------
    private fun buildTicketStub(
        context: Context,
        isDark: Boolean,
        onAnswer: () -> Unit,
        onDeclineOrHangup: () -> Unit,
        onToggleSpeaker: () -> Unit
    ): CallOverlayViewBinding {
        val dp = context.dpHelper()
        val bg = if (isDark) "#1C2029" else "#FFFFFF"
        val dashColor = if (isDark) "#3A4254" else "#CFD6E0"
        val titleColor = if (isDark) "#F4F6FA" else "#141820"
        val numberColor = if (isDark) "#B8C0D0" else "#4B5563"
        val subColor = if (isDark) "#97A0B3" else "#6B7280"
        val mutedBtnBg = if (isDark) "#2A303E" else "#F1F3F6"
        val mutedBtnFg = if (isDark) "#E2E8F0" else "#475569"
        val endBtnBg = if (isDark) "#3E1E22" else "#FEE2E2"
        val endBtnFg = if (isDark) "#FCA5A5" else "#DC2626"

        val outer = createOuterContainer(context, dp)
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = TicketStubDrawable(
                fillColor = Color.parseColor(bg),
                dashColor = Color.parseColor(dashColor),
                cornerRadiusPx = dp(20).toFloat(),
                notchRadiusPx = dp(7).toFloat(),
                dividerFraction = 0.68f
            )
            elevation = dp(7).toFloat()
            setPadding(dp(14), dp(12), dp(12), dp(12))
        }

        val leftBody = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.68f).apply {
                marginEnd = dp(10)
            }
        }
        val avatarTv = avatarBadgeView(context, dp, 46, isCircle = true, "#5B9BFF", "#38D4BA", Color.WHITE)
        val infoCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(10) }
        }
        val titleTv = singleLineText(context, titleColor, 15.5f, bold = true, gravity = Gravity.START).apply {
            includeFontPadding = false
        }
        val numberTv = singleLineText(context, numberColor, 11.5f, bold = false, gravity = Gravity.START).apply {
            fontFeatureSettings = "tnum"
            includeFontPadding = false
            visibility = View.GONE
        }
        val slotStroke = if (isDark) "#5A6478" else "#B8C2D1"
        val slotMeta = createSlotMetaRow(
            context = context,
            dp = dp,
            gravity = Gravity.START or Gravity.CENTER_VERTICAL,
            slotTextColorHex = titleColor,
            slotStrokeColorHex = slotStroke,
            subTextColorHex = subColor,
            slotTextSp = 9.5f,
            subTextSp = 11f,
            badgeCornerDp = 5,
            badgePadHDp = 4,
            badgePadVDp = 1,
            topMarginDp = 3
        )
        infoCol.addView(titleTv); infoCol.addView(numberTv); infoCol.addView(slotMeta.row)
        leftBody.addView(avatarTv); leftBody.addView(infoCol)

        var currentlyIncoming = true
        val stubCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.32f).apply {
                marginStart = dp(8)
            }
        }
        val topBtn = pillLabelButton(context, dp, mutedBtnBg, mutedBtnFg, "Decline", onDeclineOrHangup, textSp = 13f).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(38))
        }
        val bottomBtn = pillLabelButton(context, dp, "#18A93E", "#FFFFFF", "Answer", {
            if (currentlyIncoming) onAnswer() else onToggleSpeaker()
        }, textSp = 13f).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(38)).apply { topMargin = dp(6) }
        }
        stubCol.addView(topBtn); stubCol.addView(bottomBtn)

        card.addView(leftBody); card.addView(stubCol)
        outer.addView(card, matchWrapParams())

        var lastControlState: OverlayButtonRenderState? = null
        return object : CallOverlayViewBinding {
            override val outerView: View = outer
            override val swipeTargetCard: View = card
            override val tapExpandView: View = leftBody
            override fun bind(call: CallUiState) {
                val incoming = call.phase == CallPhase.INCOMING_RINGING
                val mini = CallOverlayController.formatMiniNumber(call)
                avatarTv.text = callerInitial(call.title)
                titleTv.text = call.title
                numberTv.text = mini.orEmpty()
                numberTv.visibility = if (mini != null) View.VISIBLE else View.GONE
                slotMeta.bind(call)

                val nextControlState = OverlayButtonRenderState(incoming, call.isSpeakerOn)
                if (lastControlState != nextControlState) {
                    lastControlState = nextControlState
                    currentlyIncoming = incoming
                    if (incoming) {
                        topBtn.text = "Decline"
                        topBtn.setTextColor(Color.parseColor(mutedBtnFg))
                        topBtn.background = roundedDrawable(Color.parseColor(mutedBtnBg), dp(12).toFloat(), 0, 0)
                        bottomBtn.text = "Answer"
                        bottomBtn.setTextColor(Color.WHITE)
                        bottomBtn.background = roundedDrawable(Color.parseColor("#18A93E"), dp(12).toFloat(), 0, 0)
                    } else {
                        topBtn.text = "End"
                        topBtn.setTextColor(Color.parseColor(endBtnFg))
                        topBtn.background = roundedDrawable(Color.parseColor(endBtnBg), dp(12).toFloat(), 0, 0)
                        bottomBtn.text = if (call.isSpeakerOn) "Spk On" else "Speaker"
                        bottomBtn.setTextColor(if (call.isSpeakerOn) Color.WHITE else Color.parseColor(mutedBtnFg))
                        bottomBtn.background = roundedDrawable(Color.parseColor(if (call.isSpeakerOn) "#18A93E" else mutedBtnBg), dp(12).toFloat(), 0, 0)
                    }
                }
            }
            override fun release() = Unit
        }
    }

    // -------------------------------------------------------------------------
    // 5. Bento Grid (modular squircle avatar + inner header + compact X + wide bar)
    // -------------------------------------------------------------------------
    private fun buildBentoGrid(
        context: Context,
        isDark: Boolean,
        onAnswer: () -> Unit,
        onDeclineOrHangup: () -> Unit,
        onToggleSpeaker: () -> Unit
    ): CallOverlayViewBinding {
        val dp = context.dpHelper()
        val outerBg = if (isDark) "#13161E" else "#EEF2F7"
        val outerBorder = if (isDark) "#232836" else "#D7DFEB"
        val innerBg = if (isDark) "#1E222D" else "#FFFFFF"
        val titleColor = if (isDark) "#FFFFFF" else "#121620"
        val numberColor = if (isDark) "#B8C0D0" else "#475569"
        val subColor = if (isDark) "#8E97AB" else "#647084"
        val declineBg = if (isDark) "#2E1D23" else "#FDE8E8"
        val declineFg = if (isDark) "#F87171" else "#DC2626"
        val spkInactiveBg = if (isDark) "#1E222D" else "#FFFFFF"
        val spkInactiveFg = if (isDark) "#E5E7EB" else "#1F2937"

        val outer = createOuterContainer(context, dp)
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedDrawable(Color.parseColor(outerBg), dp(22).toFloat(), dp(1), Color.parseColor(outerBorder))
            elevation = dp(8).toFloat()
            setPadding(dp(10), dp(10), dp(10), dp(10))
        }

        val topRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val avatarTv = avatarBadgeView(context, dp, 52, isCircle = false, "#818CF8", "#38BDF8", Color.WHITE, cornerDp = 14)
        val headerTile = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(52)
            background = roundedDrawable(Color.parseColor(innerBg), dp(14).toFloat(), 0, 0)
            setPadding(dp(12), dp(6), dp(12), dp(6))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(8) }
        }
        val titleTv = singleLineText(context, titleColor, 15f, bold = true, gravity = Gravity.START).apply {
            includeFontPadding = false
        }
        val numberTv = singleLineText(context, numberColor, 11.5f, bold = false, gravity = Gravity.START).apply {
            fontFeatureSettings = "tnum"
            includeFontPadding = false
            visibility = View.GONE
        }
        val slotStroke = if (isDark) "#535C73" else "#B8C2D1"
        val slotMeta = createSlotMetaRow(
            context = context,
            dp = dp,
            gravity = Gravity.START or Gravity.CENTER_VERTICAL,
            slotTextColorHex = titleColor,
            slotStrokeColorHex = slotStroke,
            subTextColorHex = subColor,
            slotTextSp = 9.5f,
            subTextSp = 11f,
            badgeCornerDp = 5,
            badgePadHDp = 4,
            badgePadVDp = 1,
            topMarginDp = 3
        )
        headerTile.addView(titleTv); headerTile.addView(numberTv); headerTile.addView(slotMeta.row)
        topRow.addView(avatarTv); topRow.addView(headerTile)

        var currentlyIncoming = true
        val bottomRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(8)
            }
        }
        val declineBtn = pillLabelButton(context, dp, declineBg, declineFg, "✕", onDeclineOrHangup, radiusDp = 14, textSp = 17f).apply {
            layoutParams = LinearLayout.LayoutParams(dp(52), dp(44))
        }
        val primaryBar = pillLabelButton(context, dp, "#1FD15E", "#FFFFFF", "Answer", {
            if (currentlyIncoming) onAnswer() else onToggleSpeaker()
        }, radiusDp = 14, textSp = 14.5f).apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(44), 1f).apply { marginStart = dp(8) }
        }
        bottomRow.addView(declineBtn); bottomRow.addView(primaryBar)

        card.addView(topRow); card.addView(bottomRow)
        outer.addView(card, matchWrapParams())

        var lastControlState: OverlayButtonRenderState? = null
        return object : CallOverlayViewBinding {
            override val outerView: View = outer
            override val swipeTargetCard: View = card
            override val tapExpandView: View = topRow
            override fun bind(call: CallUiState) {
                val incoming = call.phase == CallPhase.INCOMING_RINGING
                val mini = CallOverlayController.formatMiniNumber(call)
                avatarTv.text = callerInitial(call.title)
                titleTv.text = call.title
                numberTv.text = mini.orEmpty()
                numberTv.visibility = if (mini != null) View.VISIBLE else View.GONE
                slotMeta.bind(call)

                val nextControlState = OverlayButtonRenderState(incoming, call.isSpeakerOn)
                if (lastControlState != nextControlState) {
                    lastControlState = nextControlState
                    currentlyIncoming = incoming
                    if (incoming) {
                        declineBtn.text = "✕"
                        declineBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
                        declineBtn.contentDescription = context.getString(R.string.action_decline)
                        primaryBar.text = "Answer"
                        primaryBar.setTextColor(Color.WHITE)
                        primaryBar.background = roundedDrawable(Color.parseColor("#1FD15E"), dp(14).toFloat(), 0, 0)
                    } else {
                        declineBtn.text = "End"
                        declineBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                        declineBtn.contentDescription = context.getString(R.string.action_end_call)
                        primaryBar.text = if (call.isSpeakerOn) "Speaker On" else "Speaker"
                        primaryBar.setTextColor(if (call.isSpeakerOn) Color.WHITE else Color.parseColor(spkInactiveFg))
                        primaryBar.background = roundedDrawable(Color.parseColor(if (call.isSpeakerOn) "#1FD15E" else spkInactiveBg), dp(14).toFloat(), 0, 0)
                    }
                }
            }
            override fun release() = Unit
        }
    }

    // -------------------------------------------------------------------------
    // 6. Neo-Brutalist (yellow / dark obsidian card with thick border & hard shadow)
    // -------------------------------------------------------------------------
    private fun buildNeoBrutalist(
        context: Context,
        isDark: Boolean,
        onAnswer: () -> Unit,
        onDeclineOrHangup: () -> Unit,
        onToggleSpeaker: () -> Unit
    ): CallOverlayViewBinding {
        val dp = context.dpHelper()
        val cardFill = Color.parseColor(if (isDark) "#161616" else "#FFE05D")
        val ink = Color.parseColor(if (isDark) "#FFE05D" else "#111111")
        val titleColor = if (isDark) "#FFFFFF" else "#111111"
        val numberColor = if (isDark) "#E5E7EB" else "#262626"
        val subColor = if (isDark) "#FFE05D" else "#111111"
        val avatarBg = if (isDark) "#FFE05D" else "#111111"
        val avatarFg = if (isDark) "#111111" else "#FFE05D"
        val noBg = Color.parseColor(if (isDark) "#242424" else "#FFFFFF")
        val noFg = Color.parseColor(if (isDark) "#FFFFFF" else "#111111")

        val outer = createOuterContainer(context, dp)
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = BrutalistShadowDrawable(cardFill, ink, ink, dp(14).toFloat(), dp(2).toFloat(), dp(4).toFloat())
            setPadding(dp(12), dp(10), dp(14), dp(14))
        }

        val avatarTv = TextView(context).apply {
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(44))
            background = roundedDrawable(Color.parseColor(avatarBg), dp(10).toFloat(), 0, 0)
            setTextColor(Color.parseColor(avatarFg))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            gravity = Gravity.CENTER
        }
        val infoCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(10); marginEnd = dp(8)
            }
        }
        val titleTv = singleLineText(context, titleColor, 15f, bold = true, gravity = Gravity.START).apply {
            includeFontPadding = false
        }
        val numberTv = singleLineText(context, numberColor, 11.5f, bold = true, gravity = Gravity.START).apply {
            fontFeatureSettings = "tnum"
            includeFontPadding = false
            visibility = View.GONE
        }
        val subTv = singleLineText(context, subColor, 10f, bold = true, gravity = Gravity.START).apply {
            letterSpacing = 0.06f
            fontFeatureSettings = "tnum"
            includeFontPadding = false
        }
        infoCol.addView(titleTv); infoCol.addView(numberTv); infoCol.addView(subTv)

        var currentlyIncoming = true
        val leftBtn = TextView(context).apply {
            gravity = Gravity.CENTER
            text = "NO"
            setTextColor(noFg)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            background = BrutalistShadowDrawable(noBg, ink, ink, dp(10).toFloat(), dp(2).toFloat(), dp(2).toFloat())
            layoutParams = LinearLayout.LayoutParams(dp(50), dp(40))
            enableOverlayControl(onDeclineOrHangup)
        }
        val rightBtn = TextView(context).apply {
            gravity = Gravity.CENTER
            text = "YES"
            setTextColor(Color.parseColor("#111111"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            background = BrutalistShadowDrawable(Color.parseColor("#38D976"), ink, ink, dp(10).toFloat(), dp(2).toFloat(), dp(2).toFloat())
            layoutParams = LinearLayout.LayoutParams(dp(54), dp(40)).apply { marginStart = dp(6) }
            enableOverlayControl { if (currentlyIncoming) onAnswer() else onToggleSpeaker() }
        }

        card.addView(avatarTv); card.addView(infoCol); card.addView(leftBtn); card.addView(rightBtn)
        outer.addView(card, matchWrapParams())

        var lastControlState: OverlayButtonRenderState? = null
        return object : CallOverlayViewBinding {
            override val outerView: View = outer
            override val swipeTargetCard: View = card
            override val tapExpandView: View = infoCol
            override fun bind(call: CallUiState) {
                val incoming = call.phase == CallPhase.INCOMING_RINGING
                val mini = CallOverlayController.formatMiniNumber(call)
                avatarTv.setTextIfChanged(callerInitial(call.title))
                titleTv.setTextIfChanged(call.title)
                numberTv.setTextIfChanged(mini.orEmpty())
                numberTv.setVisibilityIfChanged(if (mini != null) View.VISIBLE else View.GONE)
                subTv.setTextIfChanged(CallOverlayController.formatNeoBrutalistSubtitle(call))

                val nextControlState = OverlayButtonRenderState(incoming, call.isSpeakerOn)
                if (lastControlState != nextControlState) {
                    lastControlState = nextControlState
                    currentlyIncoming = incoming
                    if (incoming) {
                        leftBtn.text = "NO"
                        leftBtn.setTextColor(noFg)
                        leftBtn.background = BrutalistShadowDrawable(noBg, ink, ink, dp(10).toFloat(), dp(2).toFloat(), dp(2).toFloat())
                        rightBtn.text = "YES"
                        rightBtn.setTextColor(Color.parseColor("#111111"))
                        rightBtn.background = BrutalistShadowDrawable(Color.parseColor("#38D976"), ink, ink, dp(10).toFloat(), dp(2).toFloat(), dp(2).toFloat())
                    } else {
                        leftBtn.text = "END"
                        leftBtn.setTextColor(Color.WHITE)
                        leftBtn.background = BrutalistShadowDrawable(Color.parseColor("#EF4444"), ink, ink, dp(10).toFloat(), dp(2).toFloat(), dp(2).toFloat())
                        rightBtn.text = "SPK"
                        val spkBg = if (call.isSpeakerOn) Color.parseColor("#38D976") else noBg
                        rightBtn.setTextColor(if (call.isSpeakerOn) Color.parseColor("#111111") else noFg)
                        rightBtn.background = BrutalistShadowDrawable(spkBg, ink, ink, dp(10).toFloat(), dp(2).toFloat(), dp(2).toFloat())
                    }
                }
            }
            override fun release() = Unit
        }
    }

    // -------------------------------------------------------------------------
    // 7. Split Bar (rounded header over flush 50/50 full-bleed split bottom bar)
    // -------------------------------------------------------------------------
    private fun buildSplitBar(
        context: Context,
        isDark: Boolean,
        onAnswer: () -> Unit,
        onDeclineOrHangup: () -> Unit,
        onToggleSpeaker: () -> Unit
    ): CallOverlayViewBinding {
        val dp = context.dpHelper()
        val bg = if (isDark) "#171A22" else "#FFFFFF"
        val border = if (isDark) "#282E3D" else "#DFE4EC"
        val titleColor = if (isDark) "#FFFFFF" else "#141820"
        val numberColor = if (isDark) "#B8C0D0" else "#4B5563"
        val subColor = if (isDark) "#929BB0" else "#667085"
        val spkInactiveBg = if (isDark) "#252B38" else "#EEF1F6"
        val spkInactiveFg = if (isDark) "#F3F4F6" else "#1E2430"

        val outer = createOuterContainer(context, dp)
        val radiusPx = dp(18).toFloat()
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedDrawable(Color.parseColor(bg), radiusPx, dp(1), Color.parseColor(border))
            elevation = dp(8).toFloat()
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, radiusPx)
                }
            }
            clipToOutline = true
        }

        val headerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(11), dp(14), dp(11))
        }
        val avatarTv = avatarBadgeView(context, dp, 44, isCircle = true, "#F472B6", "#8B5CF6", Color.WHITE)
        val infoCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(12) }
        }
        val titleTv = singleLineText(context, titleColor, 16f, bold = true, gravity = Gravity.START).apply {
            includeFontPadding = false
        }
        val numberTv = singleLineText(context, numberColor, 12f, bold = false, gravity = Gravity.START).apply {
            fontFeatureSettings = "tnum"
            includeFontPadding = false
            visibility = View.GONE
        }
        val slotStroke = if (isDark) "#535C73" else "#B8C2D1"
        val slotMeta = createSlotMetaRow(
            context = context,
            dp = dp,
            gravity = Gravity.START or Gravity.CENTER_VERTICAL,
            slotTextColorHex = titleColor,
            slotStrokeColorHex = slotStroke,
            subTextColorHex = subColor,
            slotTextSp = 10f,
            subTextSp = 11.5f,
            badgeCornerDp = 5,
            badgePadHDp = 5,
            badgePadVDp = 1,
            topMarginDp = 3
        )
        infoCol.addView(titleTv); infoCol.addView(numberTv); infoCol.addView(slotMeta.row)
        headerRow.addView(avatarTv); headerRow.addView(infoCol)

        var currentlyIncoming = true
        val splitRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(46))
        }
        val leftSeg = TextView(context).apply {
            gravity = Gravity.CENTER
            text = "Decline"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setBackgroundColor(Color.parseColor("#EF4444"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
            enableOverlayControl(onDeclineOrHangup)
        }
        val rightSeg = TextView(context).apply {
            gravity = Gravity.CENTER
            text = "Answer"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setBackgroundColor(Color.parseColor("#22C55E"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
            enableOverlayControl { if (currentlyIncoming) onAnswer() else onToggleSpeaker() }
        }
        splitRow.addView(leftSeg); splitRow.addView(rightSeg)

        card.addView(headerRow); card.addView(splitRow)
        outer.addView(card, matchWrapParams())

        var lastControlState: OverlayButtonRenderState? = null
        return object : CallOverlayViewBinding {
            override val outerView: View = outer
            override val swipeTargetCard: View = card
            override val tapExpandView: View = headerRow
            override fun bind(call: CallUiState) {
                val incoming = call.phase == CallPhase.INCOMING_RINGING
                val mini = CallOverlayController.formatMiniNumber(call)
                avatarTv.text = callerInitial(call.title)
                titleTv.text = call.title
                numberTv.text = mini.orEmpty()
                numberTv.visibility = if (mini != null) View.VISIBLE else View.GONE
                slotMeta.bind(call)

                val nextControlState = OverlayButtonRenderState(incoming, call.isSpeakerOn)
                if (lastControlState != nextControlState) {
                    lastControlState = nextControlState
                    currentlyIncoming = incoming
                    if (incoming) {
                        leftSeg.text = "Decline"
                        rightSeg.text = "Answer"
                        rightSeg.setBackgroundColor(Color.parseColor("#22C55E"))
                        rightSeg.setTextColor(Color.WHITE)
                    } else {
                        leftSeg.text = "End"
                        rightSeg.text = if (call.isSpeakerOn) "Speaker On" else "Speaker"
                        rightSeg.setBackgroundColor(Color.parseColor(if (call.isSpeakerOn) "#22C55E" else spkInactiveBg))
                        rightSeg.setTextColor(if (call.isSpeakerOn) Color.WHITE else Color.parseColor(spkInactiveFg))
                    }
                }
            }
            override fun release() = Unit
        }
    }

    // -------------------------------------------------------------------------
    // 8. Terminal CLI (ALWAYS DARK — macOS dots, monospace prompt + blinking cursor)
    // -------------------------------------------------------------------------
    private fun buildTerminalCli(
        context: Context,
        onAnswer: () -> Unit,
        onDeclineOrHangup: () -> Unit,
        onToggleSpeaker: () -> Unit
    ): CallOverlayViewBinding {
        val dp = context.dpHelper()
        val outer = createOuterContainer(context, dp)
        val radiusPx = dp(14).toFloat()
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedDrawable(Color.parseColor("#0D1117"), radiusPx, dp(1), Color.parseColor("#262C36"))
            elevation = dp(8).toFloat()
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, radiusPx)
                }
            }
            clipToOutline = true
        }

        // Titlebar with macOS traffic-light dots + script name
        val titleBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor("#161B22"))
            setPadding(dp(12), dp(8), dp(12), dp(8))
        }
        listOf("#FF5F56", "#FFBD2E", "#27C93F").forEachIndexed { idx, hex ->
            titleBar.addView(View(context).apply {
                background = circleDrawable(Color.parseColor(hex))
                layoutParams = LinearLayout.LayoutParams(dp(9), dp(9)).apply {
                    if (idx > 0) marginStart = dp(6)
                }
            })
        }
        val scriptTv = TextView(context).apply {
            text = "incoming_call.sh"
            setTextColor(Color.parseColor("#8B949E"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = Typeface.MONOSPACE
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                marginStart = dp(10)
            }
        }
        titleBar.addView(scriptTv)

        val divider = View(context).apply {
            setBackgroundColor(Color.parseColor("#262C36"))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1))
        }

        // Prompt section: command line + blinking cursor + optional saved contact number comment
        val promptContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        val promptRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val promptTv = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.MONOSPACE
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val cursorView = View(context).apply {
            setBackgroundColor(Color.parseColor("#4ADE80"))
            layoutParams = LinearLayout.LayoutParams(dp(7), dp(15)).apply { marginStart = dp(4) }
        }
        val blinkAnim = ObjectAnimator.ofFloat(cursorView, View.ALPHA, 1f, 0.1f).apply {
            duration = 520L
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            start()
        }
        promptRow.addView(promptTv); promptRow.addView(cursorView)

        val numberLineTv = TextView(context).apply {
            setTextColor(Color.parseColor("#8B949E"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.MONOSPACE
            fontFeatureSettings = "tnum"
            includeFontPadding = false
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(3)
            }
            visibility = View.GONE
        }
        promptContainer.addView(promptRow); promptContainer.addView(numberLineTv)

        var currentlyIncoming = true
        val btnRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(12), 0, dp(12), dp(12))
        }
        val leftBtn = TextView(context).apply {
            gravity = Gravity.CENTER
            text = "[REJECT]"
            setTextColor(Color.parseColor("#F87171"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            background = roundedDrawable(Color.parseColor("#161B22"), dp(8).toFloat(), dp(1), Color.parseColor("#30363D"))
            layoutParams = LinearLayout.LayoutParams(0, dp(40), 1f).apply { marginEnd = dp(8) }
            enableOverlayControl(onDeclineOrHangup)
        }
        val rightBtn = TextView(context).apply {
            gravity = Gravity.CENTER
            text = "[ACCEPT]"
            setTextColor(Color.parseColor("#4ADE80"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            background = roundedDrawable(Color.parseColor("#12231B"), dp(8).toFloat(), dp(1), Color.parseColor("#2E6F48"))
            layoutParams = LinearLayout.LayoutParams(0, dp(40), 1f)
            enableOverlayControl { if (currentlyIncoming) onAnswer() else onToggleSpeaker() }
        }
        btnRow.addView(leftBtn); btnRow.addView(rightBtn)

        card.addView(titleBar); card.addView(divider); card.addView(promptContainer); card.addView(btnRow)
        outer.addView(card, matchWrapParams())

        var lastControlState: OverlayButtonRenderState? = null
        return object : CallOverlayViewBinding {
            override val outerView: View = outer
            override val swipeTargetCard: View = card
            override val tapExpandView: View = promptContainer
            override fun bind(call: CallUiState) {
                val incoming = call.phase == CallPhase.INCOMING_RINGING
                val safeCaller = call.title.replace("\"", "'")
                numberLineTv.setTextIfChanged(CallOverlayController.formatTerminalMetaLine(call))
                numberLineTv.setVisibilityIfChanged(View.VISIBLE)
                val (scriptName, promptVerb) = CallOverlayController.formatTerminalPromptAction(call)
                scriptTv.setTextIfChanged(scriptName)
                promptTv.text = buildCliSpan("$ ", promptVerb, "\"$safeCaller\"")

                val nextControlState = OverlayButtonRenderState(incoming, call.isSpeakerOn)
                if (lastControlState != nextControlState) {
                    lastControlState = nextControlState
                    currentlyIncoming = incoming
                    if (incoming) {
                        leftBtn.text = "[REJECT]"
                        rightBtn.text = "[ACCEPT]"
                        rightBtn.background = roundedDrawable(Color.parseColor("#12231B"), dp(8).toFloat(), dp(1), Color.parseColor("#2E6F48"))
                    } else {
                        leftBtn.text = "[END]"
                        rightBtn.text = if (call.isSpeakerOn) "[SPK:ON]" else "[SPEAKER]"
                        rightBtn.background = roundedDrawable(
                            Color.parseColor(if (call.isSpeakerOn) "#1A3B2A" else "#161B22"),
                            dp(8).toFloat(),
                            dp(1),
                            Color.parseColor(if (call.isSpeakerOn) "#4ADE80" else "#30363D")
                        )
                    }
                }
            }
            override fun release() {
                blinkAnim.cancel()
            }
        }
    }

    // -------------------------------------------------------------------------
    // Shared View & Drawable Helpers
    // -------------------------------------------------------------------------
    private fun Context.dpHelper(): (Int) -> Int {
        val density = resources.displayMetrics.density
        return { value -> (value * density).toInt() }
    }

    @Suppress("ClickableViewAccessibility")
    private fun View.enableOverlayControl(onClick: () -> Unit) {
        isClickable = true
        isFocusable = false
        isHapticFeedbackEnabled = true
        val hitSlopPx = 20f * resources.displayMetrics.density
        var lastFiredAtMs = 0L
        var cancelled = false

        fun fireControl() {
            val now = SystemClock.elapsedRealtime()
            if (!OverlayControlTapEvaluator.shouldTriggerDebouncedAction(now, lastFiredAtMs)) return
            lastFiredAtMs = now
            performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            onClick()
        }

        // Direct ACTION_DOWN -> ACTION_UP tap handling with generous slop + parent swipe isolation
        // so overlay action buttons never drop taps on OEM WindowManagers (ColorOS/OxygenOS/API 34–36)
        // or during 1-second timer updates / Answer pulse animations.
        setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    cancelled = false
                    view.parent?.requestDisallowInterceptTouchEvent(true)
                    view.isPressed = true
                    view.alpha = 0.78f
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val inside = OverlayControlTapEvaluator.isWithinExpandedHitBounds(
                        x = event.x,
                        y = event.y,
                        width = view.width,
                        height = view.height,
                        slopPx = hitSlopPx
                    )
                    view.isPressed = inside
                    view.alpha = if (inside) 0.78f else 1f
                    true
                }

                MotionEvent.ACTION_UP -> {
                    val inside = !cancelled && OverlayControlTapEvaluator.isWithinExpandedHitBounds(
                        x = event.x,
                        y = event.y,
                        width = view.width,
                        height = view.height,
                        slopPx = hitSlopPx
                    )
                    view.isPressed = false
                    view.alpha = 1f
                    view.parent?.requestDisallowInterceptTouchEvent(false)
                    if (inside) {
                        fireControl()
                    }
                    true
                }

                MotionEvent.ACTION_CANCEL -> {
                    cancelled = true
                    view.isPressed = false
                    view.alpha = 1f
                    view.parent?.requestDisallowInterceptTouchEvent(false)
                    true
                }

                else -> false
            }
        }
        // Keep standard OnClickListener for TalkBack / accessibility services / performClick()
        setOnClickListener {
            fireControl()
        }
    }

    private fun TextView.setTextIfChanged(value: CharSequence) {
        if (text?.toString() != value.toString()) {
            text = value
        }
    }

    private fun View.setVisibilityIfChanged(newVisibility: Int) {
        if (visibility != newVisibility) {
            visibility = newVisibility
        }
    }

    private fun createOuterContainer(context: Context, dp: (Int) -> Int): FrameLayout =
        FrameLayout(context).apply {
            clipChildren = false
            clipToPadding = false
            setPadding(dp(12), dp(6), dp(12), dp(10))
        }

    private data class OverlaySlotMetaViews(
        val row: LinearLayout,
        val slotTv: TextView,
        val recDot: View,
        val subTv: TextView
    ) {
        fun bind(call: CallUiState) {
            val slotText = CallOverlayController.formatSlotBadge(call)
            if (slotTv.text?.toString() != slotText) {
                slotTv.text = slotText
            }
            val recVisibility = if (call.isRecording) View.VISIBLE else View.GONE
            if (recDot.visibility != recVisibility) {
                recDot.visibility = recVisibility
            }
            val meta = CallOverlayController.formatMetaSubtitle(call)
            if (subTv.text?.toString() != meta) {
                subTv.text = meta
            }
            val subVisibility = if (meta.isNotEmpty()) View.VISIBLE else View.GONE
            if (subTv.visibility != subVisibility) {
                subTv.visibility = subVisibility
            }
        }
    }

    private fun createSlotMetaRow(
        context: Context,
        dp: (Int) -> Int,
        gravity: Int,
        slotTextColorHex: String,
        slotStrokeColorHex: String,
        subTextColorHex: String,
        slotTextSp: Float,
        subTextSp: Float,
        badgeCornerDp: Int,
        badgePadHDp: Int,
        badgePadVDp: Int,
        topMarginDp: Int
    ): OverlaySlotMetaViews {
        val metaRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            this.gravity = gravity
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(topMarginDp)
            }
        }
        val slotTv = TextView(context).apply {
            background = roundedDrawable(
                Color.TRANSPARENT,
                dp(badgeCornerDp).toFloat(),
                dp(1),
                Color.parseColor(slotStrokeColorHex)
            )
            setTextColor(Color.parseColor(slotTextColorHex))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, slotTextSp)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            includeFontPadding = false
            this.gravity = Gravity.CENTER
            setPadding(dp(badgePadHDp), dp(badgePadVDp), dp(badgePadHDp), dp(badgePadVDp))
        }
        val recDot = View(context).apply {
            layoutParams = LinearLayout.LayoutParams(dp(6), dp(6)).apply { marginStart = dp(5) }
            background = circleDrawable(Color.parseColor("#E54835"))
            visibility = View.GONE
        }
        val subTv = singleLineText(context, subTextColorHex, subTextSp, bold = false, gravity = Gravity.START).apply {
            fontFeatureSettings = "tnum"
            includeFontPadding = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginStart = dp(6)
            }
        }
        metaRow.addView(slotTv)
        metaRow.addView(recDot)
        metaRow.addView(subTv)
        return OverlaySlotMetaViews(metaRow, slotTv, recDot, subTv)
    }

    private fun matchWrapParams(): FrameLayout.LayoutParams =
        FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT)

    private fun singleLineText(
        context: Context,
        colorHex: String,
        sizeSp: Float,
        bold: Boolean,
        gravity: Int
    ): TextView = TextView(context).apply {
        setTextColor(Color.parseColor(colorHex))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        typeface = if (bold) Typeface.create(Typeface.DEFAULT, Typeface.BOLD) else Typeface.DEFAULT
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        this.gravity = gravity
    }

    private fun circleIconButton(
        context: Context,
        dp: (Int) -> Int,
        sizeDp: Int,
        bgHex: String,
        iconRes: Int,
        tintColor: Int,
        contentDescRes: Int,
        onClick: () -> Unit
    ): ImageButton = ImageButton(context).apply {
        layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp))
        background = circleDrawable(Color.parseColor(bgHex))
        setImageResource(iconRes)
        setColorFilter(tintColor)
        scaleType = ImageView.ScaleType.CENTER_INSIDE
        val pad = dp(12)
        setPadding(pad, pad, pad, pad)
        contentDescription = context.getString(contentDescRes)
        enableOverlayControl(onClick)
    }

    private fun pillLabelButton(
        context: Context,
        dp: (Int) -> Int,
        bgHex: String,
        fgHex: String,
        label: String,
        onClick: () -> Unit,
        radiusDp: Int = 14,
        textSp: Float = 14f
    ): TextView = TextView(context).apply {
        gravity = Gravity.CENTER
        text = label
        setTextColor(Color.parseColor(fgHex))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, textSp)
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        background = roundedDrawable(Color.parseColor(bgHex), dp(radiusDp).toFloat(), 0, 0)
        enableOverlayControl(onClick)
    }

    private fun avatarBadgeView(
        context: Context,
        dp: (Int) -> Int,
        sizeDp: Int,
        isCircle: Boolean,
        startHex: String,
        endHex: String,
        fgColor: Int,
        cornerDp: Int = 14
    ): TextView = TextView(context).apply {
        layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp))
        background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(Color.parseColor(startHex), Color.parseColor(endHex))
        ).apply {
            shape = if (isCircle) GradientDrawable.OVAL else GradientDrawable.RECTANGLE
            if (!isCircle) cornerRadius = dp(cornerDp).toFloat()
        }
        setTextColor(fgColor)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        gravity = Gravity.CENTER
        text = "C"
    }

    private fun circleDrawable(color: Int): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(color)
        }

    private fun roundedDrawable(fillColor: Int, radiusPx: Float, strokePx: Int, strokeColor: Int): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
            setColor(fillColor)
            if (strokePx > 0) setStroke(strokePx, strokeColor)
        }

    private fun callerInitial(title: String): String {
        val letter = title.trim().firstOrNull { it.isLetterOrDigit() } ?: 'C'
        return letter.uppercaseChar().toString()
    }

    private fun buildCliSpan(prefix: String, cmd: String, arg: String): CharSequence =
        SpannableStringBuilder().apply {
            val s0 = length
            append(prefix)
            setSpan(ForegroundColorSpan(Color.parseColor("#60A5FA")), s0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            val s1 = length
            append(cmd)
            setSpan(ForegroundColorSpan(Color.parseColor("#4ADE80")), s1, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            val s2 = length
            append(arg)
            setSpan(ForegroundColorSpan(Color.parseColor("#BFDBFE")), s2, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }

    private fun isSystemReducedMotion(context: Context): Boolean =
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) == 0f
        }.getOrDefault(false)

    private fun shouldPulseAnswerButton(context: Context): Boolean =
        CallOverlayController.runtimePulseStyle.value != CallPulseMotionStyle.OFF &&
            !isSystemReducedMotion(context)

    private fun startPulseIfNeeded(view: View, current: ObjectAnimator?): ObjectAnimator {
        if (current?.isRunning == true) return current
        return ObjectAnimator.ofPropertyValuesHolder(
            view,
            PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.09f),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.09f)
        ).apply {
            duration = 750L
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            start()
        }
    }

    private fun stopPulse(view: View, current: ObjectAnimator?): ObjectAnimator? {
        current?.cancel()
        view.scaleX = 1f
        view.scaleY = 1f
        return null
    }

    /**
     * Wraps every overlay style binding with a tiny non-interactive pulsing status dot/halo
     * keyed by `(ResolvedCallPulseEffect, color)` so 1-second timer ticks never restart animations
     * or steal touch events from buttons or swipe-up dismissal.
     */
    private class OverlayPulseBindingDecorator(
        private val delegate: CallOverlayViewBinding,
        private val context: Context,
        private val pulseStyleProvider: () -> CallPulseMotionStyle
    ) : CallOverlayViewBinding {
        override val outerView: View = delegate.outerView
        override val swipeTargetCard: View = delegate.swipeTargetCard
        override val tapExpandView: View = delegate.tapExpandView

        private val pulseDot: OverlayPulseDotView? = (outerView as? FrameLayout)?.let { root ->
            val dp = context.dpHelper()
            OverlayPulseDotView(context, dp).apply {
                isClickable = false
                isFocusable = false
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                elevation = dp(16).toFloat()
                root.addView(
                    this,
                    FrameLayout.LayoutParams(dp(20), dp(20)).apply {
                        gravity = Gravity.TOP or Gravity.END
                        topMargin = dp(2)
                        marginEnd = dp(4)
                    }
                )
            }
        }

        override fun bind(call: CallUiState) {
            delegate.bind(call)
            val dot = pulseDot ?: return
            val reduced = isSystemReducedMotion(context)
            val effect = pulseStyleProvider().resolveEffect(call.phase, reduced)
            val color = when {
                call.phase == CallPhase.ON_HOLD -> Color.parseColor("#F59E0B")
                call.isRecording -> Color.parseColor("#EF4444")
                call.phase == CallPhase.INCOMING_RINGING -> Color.parseColor("#10B981")
                else -> Color.parseColor("#22C55E")
            }
            dot.visibility = if (call.phase == CallPhase.IDLE) View.GONE else View.VISIBLE
            dot.update(effect, color)
        }

        override fun release() {
            pulseDot?.stop()
            delegate.release()
        }
    }

    /** Lightweight canvas-drawn status dot + halo matching Compose [CallPulseIndicator]. */
    private class OverlayPulseDotView(
        context: Context,
        private val dp: (Int) -> Int
    ) : View(context) {
        private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val ringStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.WHITE
            strokeWidth = dp(1).toFloat().coerceAtLeast(1.5f)
        }

        private var activeEffect: ResolvedCallPulseEffect? = null
        private var activeColor: Int = Color.parseColor("#22C55E")
        private var progress: Float = 0f
        private var animator: ValueAnimator? = null

        fun update(effect: ResolvedCallPulseEffect, color: Int) {
            val changed = activeEffect != effect || activeColor != color
            if (!changed) return
            activeEffect = effect
            activeColor = color
            corePaint.color = color
            haloPaint.color = color
            restartAnimator(effect)
            invalidate()
        }

        private fun restartAnimator(effect: ResolvedCallPulseEffect) {
            animator?.cancel()
            animator = null
            progress = 0f
            if (effect == ResolvedCallPulseEffect.NONE || effect.cycleDurationMs <= 0) return
            animator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = effect.cycleDurationMs.toLong()
                repeatCount = ValueAnimator.INFINITE
                repeatMode = if (effect == ResolvedCallPulseEffect.RIPPLE) {
                    ValueAnimator.RESTART
                } else {
                    ValueAnimator.REVERSE
                }
                interpolator = if (effect == ResolvedCallPulseEffect.RIPPLE) {
                    LinearInterpolator()
                } else {
                    AccelerateDecelerateInterpolator()
                }
                addUpdateListener { anim ->
                    progress = anim.animatedValue as Float
                    invalidate()
                }
                start()
            }
        }

        fun stop() {
            animator?.cancel()
            animator = null
            activeEffect = null
        }

        override fun onDetachedFromWindow() {
            stop()
            super.onDetachedFromWindow()
        }

        override fun onDraw(canvas: Canvas) {
            val cx = width / 2f
            val cy = height / 2f
            val baseRadius = dp(4).toFloat()
            when (activeEffect ?: ResolvedCallPulseEffect.NONE) {
                ResolvedCallPulseEffect.RIPPLE -> {
                    haloPaint.alpha = (((1f - progress) * 0.58f) * 255).toInt().coerceIn(0, 255)
                    canvas.drawCircle(cx, cy, baseRadius * (1.0f + progress * 1.25f), haloPaint)
                    corePaint.alpha = 255
                    canvas.drawCircle(cx, cy, baseRadius, corePaint)
                    canvas.drawCircle(cx, cy, baseRadius, ringStrokePaint)
                }
                ResolvedCallPulseEffect.BEACON -> {
                    haloPaint.alpha = (((0.18f + progress * 0.16f)) * 255).toInt().coerceIn(0, 255)
                    canvas.drawCircle(cx, cy, baseRadius * (1.45f + progress * 0.35f), haloPaint)
                    corePaint.alpha = (((0.48f + progress * 0.52f)) * 255).toInt().coerceIn(0, 255)
                    canvas.drawCircle(cx, cy, baseRadius * (0.85f + progress * 0.25f), corePaint)
                    canvas.drawCircle(cx, cy, baseRadius * (0.85f + progress * 0.25f), ringStrokePaint)
                }
                ResolvedCallPulseEffect.BREATH -> {
                    haloPaint.alpha = (((0.14f + progress * 0.20f)) * 255).toInt().coerceIn(0, 255)
                    canvas.drawCircle(cx, cy, baseRadius * (1.35f + progress * 0.55f), haloPaint)
                    corePaint.alpha = (((0.72f + progress * 0.28f)) * 255).toInt().coerceIn(0, 255)
                    canvas.drawCircle(cx, cy, baseRadius, corePaint)
                    canvas.drawCircle(cx, cy, baseRadius, ringStrokePaint)
                }
                ResolvedCallPulseEffect.HOLD_FADE -> {
                    corePaint.alpha = (((0.35f + progress * 0.65f)) * 255).toInt().coerceIn(0, 255)
                    canvas.drawCircle(cx, cy, baseRadius, corePaint)
                    canvas.drawCircle(cx, cy, baseRadius, ringStrokePaint)
                }
                ResolvedCallPulseEffect.NONE -> {
                    corePaint.alpha = 255
                    canvas.drawCircle(cx, cy, baseRadius, corePaint)
                    canvas.drawCircle(cx, cy, baseRadius, ringStrokePaint)
                }
            }
        }
    }

    /** Custom perforated ticket background with circular top/bottom cutouts and vertical dash line. */
    private class TicketStubDrawable(
        private val fillColor: Int,
        private val dashColor: Int,
        private val cornerRadiusPx: Float,
        private val notchRadiusPx: Float,
        private val dividerFraction: Float
    ) : Drawable() {
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = fillColor
        }
        private val dashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = dashColor
            strokeWidth = 3f
            pathEffect = DashPathEffect(floatArrayOf(10f, 8f), 0f)
        }

        override fun draw(canvas: Canvas) {
            val rect = RectF(bounds)
            if (rect.width() <= 0f || rect.height() <= 0f) return
            val dividerX = rect.left + rect.width() * dividerFraction
            val basePath = Path().apply {
                addRoundRect(rect, cornerRadiusPx, cornerRadiusPx, Path.Direction.CW)
            }
            val notchPath = Path().apply {
                addCircle(dividerX, rect.top, notchRadiusPx, Path.Direction.CW)
                addCircle(dividerX, rect.bottom, notchRadiusPx, Path.Direction.CW)
            }
            basePath.op(notchPath, Path.Op.DIFFERENCE)
            canvas.drawPath(basePath, fillPaint)
            canvas.drawLine(dividerX, rect.top + notchRadiusPx + 6f, dividerX, rect.bottom - notchRadiusPx - 6f, dashPaint)
        }

        override fun setAlpha(alpha: Int) { fillPaint.alpha = alpha; dashPaint.alpha = alpha }
        override fun setColorFilter(colorFilter: ColorFilter?) { fillPaint.colorFilter = colorFilter }
        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    /** Neo-Brutalist card/button background with crisp ink border and hard offset drop shadow. */
    private class BrutalistShadowDrawable(
        fillColor: Int,
        borderColor: Int,
        shadowColor: Int,
        private val radiusPx: Float,
        private val strokePx: Float,
        private val offsetPx: Float
    ) : Drawable() {
        private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = shadowColor }
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = fillColor }
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; color = borderColor; strokeWidth = strokePx
        }

        override fun draw(canvas: Canvas) {
            val b = bounds
            if (b.width() <= 0 || b.height() <= 0) return
            val halfStroke = strokePx / 2f
            val shadowRect = RectF(
                b.left + offsetPx,
                b.top + offsetPx,
                b.right.toFloat(),
                b.bottom.toFloat()
            )
            val mainRect = RectF(
                b.left + halfStroke,
                b.top + halfStroke,
                b.right - offsetPx - halfStroke,
                b.bottom - offsetPx - halfStroke
            )
            canvas.drawRoundRect(shadowRect, radiusPx, radiusPx, shadowPaint)
            canvas.drawRoundRect(mainRect, radiusPx, radiusPx, fillPaint)
            canvas.drawRoundRect(mainRect, radiusPx, radiusPx, borderPaint)
        }

        override fun setAlpha(alpha: Int) { shadowPaint.alpha = alpha; fillPaint.alpha = alpha; borderPaint.alpha = alpha }
        override fun setColorFilter(colorFilter: ColorFilter?) { fillPaint.colorFilter = colorFilter }
        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }
}
