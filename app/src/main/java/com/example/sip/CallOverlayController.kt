package com.example.sip

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.example.R
import com.example.data.BangladeshNumberUtils
import com.example.data.SecureSessionStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs

/**
 * Draws the fixed charcoal floating call popup (`#383838`) at the top of the screen via Android's
 * `TYPE_APPLICATION_OVERLAY` window.
 *
 * Security & UX guarantees:
 * - Strictly anchored at the top below the status bar (NO `FLAG_LAYOUT_IN_SCREEN`, NO vertical drag).
 * - Rejects obscured/spoofed touches (`filterTouchesWhenObscured = true`) on all interactive views.
 * - Swiping UP smoothly animates the popup off-screen and hides it while keeping the call active
 *   in the system notification shade.
 * - Tapping the center caller info opens the full-screen call screen.
 */
class CallOverlayController(
    private val context: Context,
    private val onAnswer: () -> Unit,
    private val onDeclineOrHangup: () -> Unit,
    private val onToggleSpeaker: () -> Unit,
    private val onExpandFullScreen: () -> Unit,
    private val onSwipeUpDismiss: () -> Unit = {}
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var rootView: View? = null
    private var pillContainer: View? = null
    private var isAnimatingOut: Boolean = false

    private var titleText: TextView? = null
    private var numberText: TextView? = null
    private var slotBadgeText: TextView? = null
    private var subtitleText: TextView? = null
    private var recDotView: View? = null
    private var answerButton: ImageButton? = null
    private var speakerButton: ImageButton? = null
    private var endButton: ImageButton? = null
    private var answerPulseAnimator: ObjectAnimator? = null

    val isShowing: Boolean
        get() = rootView != null

    fun canDrawOverlays(): Boolean = OverlayPermissionChecker.hasVerifiedOverlayPermission(context)

    fun showOrUpdate(call: CallUiState, userOptedIn: Boolean = runtimeOptIn.value): Boolean {
        if (!userOptedIn || !call.isActive || !call.isMinimized || !canDrawOverlays() || popupDismissed.value) {
            dismiss()
            return false
        }

        if (rootView == null) {
            attachOverlayView()
        }
        bindState(call)
        return rootView != null
    }

    fun dismiss() {
        isAnimatingOut = false
        stopAnswerPulse()
        rootView?.let { view ->
            runCatching { windowManager.removeView(view) }
        }
        rootView = null
        pillContainer = null
        titleText = null
        numberText = null
        slotBadgeText = null
        subtitleText = null
        recDotView = null
        answerButton = null
        speakerButton = null
        endButton = null
    }

    private fun attachOverlayView() {
        val density = context.resources.displayMetrics.density
        fun dp(value: Int): Int = (value * density).toInt()

        val outerContainer = FrameLayout(context).apply {
            filterTouchesWhenObscured = true
            clipChildren = false
            clipToPadding = false
            setPadding(dp(12), dp(6), dp(12), dp(8))
        }

        val pillBackground = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(24).toFloat()
            setColor(Color.parseColor("#272727"))
            setStroke(dp(1), Color.parseColor("#313131"))
        }

        val pillCard = LinearLayout(context).apply {
            filterTouchesWhenObscured = true
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = pillBackground
            elevation = dp(4).toFloat()
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }

        val pillRow = LinearLayout(context).apply {
            filterTouchesWhenObscured = true
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        // Left: Red Decline / Hangup Circular Button
        val endBtn = ImageButton(context).apply {
            filterTouchesWhenObscured = true
            layoutParams = LinearLayout.LayoutParams(dp(48), dp(48))
            background = circleDrawable(Color.parseColor("#E54835"))
            setImageResource(R.drawable.ic_overlay_call_end)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(12), dp(12), dp(12), dp(12))
            contentDescription = context.getString(R.string.action_end_call)
            setOnClickListener { onDeclineOrHangup() }
        }

        // Center: Tappable Caller Info + Line Badge + Live Timer (swipe up to hide popup)
        val centerCol = LinearLayout(context).apply {
            filterTouchesWhenObscured = true
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(10)
                marginEnd = dp(10)
            }
            setPadding(dp(6), dp(2), dp(6), dp(2))
        }

        val callerTv = TextView(context).apply {
            setTextColor(Color.parseColor("#ECEEEB"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.CENTER
        }

        val numberTv = TextView(context).apply {
            setTextColor(Color.parseColor("#C2C8C5"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.DEFAULT
            fontFeatureSettings = "tnum"
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.CENTER
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(1)
            }
        }

        val metaRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(3)
            }
        }

        val slotBadgeBg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(4).toFloat()
            setStroke(dp(1), Color.parseColor("#7B817E"))
            setColor(Color.TRANSPARENT)
        }

        val slotTv = TextView(context).apply {
            background = slotBadgeBg
            setTextColor(Color.parseColor("#ECEEEB"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            fontFeatureSettings = "tnum"
            gravity = Gravity.CENTER
            minWidth = dp(20)
            setPadding(dp(4), dp(1), dp(4), dp(1))
        }

        val recDot = View(context).apply {
            layoutParams = LinearLayout.LayoutParams(dp(7), dp(7)).apply {
                marginStart = dp(5)
            }
            background = circleDrawable(Color.parseColor("#E54835"))
            visibility = View.GONE
        }

        val subTv = TextView(context).apply {
            setTextColor(Color.parseColor("#A5ABA8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = Typeface.DEFAULT
            fontFeatureSettings = "tnum"
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginStart = dp(5)
            }
        }

        metaRow.addView(slotTv)
        metaRow.addView(recDot)
        metaRow.addView(subTv)
        centerCol.addView(callerTv)
        centerCol.addView(numberTv)
        centerCol.addView(metaRow)

        // Right: Pulsing Mint Answer Button (shown when ringing)
        val ansBtn = ImageButton(context).apply {
            filterTouchesWhenObscured = true
            layoutParams = LinearLayout.LayoutParams(dp(48), dp(48))
            background = circleDrawable(Color.parseColor("#2CE094"))
            setImageResource(R.drawable.ic_overlay_call)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(13), dp(13), dp(13), dp(13))
            contentDescription = context.getString(R.string.action_answer)
            setOnClickListener { onAnswer() }
        }

        // Right: Speaker Toggle Button (shown after answering / active call)
        val spkBtn = ImageButton(context).apply {
            filterTouchesWhenObscured = true
            layoutParams = LinearLayout.LayoutParams(dp(48), dp(48))
            background = circleDrawable(Color.parseColor("#313131"))
            setImageResource(R.drawable.ic_overlay_speaker)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(12), dp(12), dp(12), dp(12))
            contentDescription = context.getString(R.string.action_speaker)
            visibility = View.GONE
            setOnClickListener { onToggleSpeaker() }
        }

        pillRow.addView(endBtn)
        pillRow.addView(centerCol)
        pillRow.addView(ansBtn)
        pillRow.addView(spkBtn)

        pillCard.addView(pillRow)

        outerContainer.addView(
            pillCard,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
        )

        // Fixed at the top below system status bar (no FLAG_LAYOUT_IN_SCREEN, never drags around)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(10)
        }

        // Fixed top popup: tap center to expand full screen; swipe UP to dismiss into notification shade
        val touchSlop = dp(8)
        val dismissThresholdPx = dp(36).toFloat()
        val maxTranslatePx = dp(110).toFloat()

        fun attachSwipeUpListener(target: View, triggerExpandOnTap: Boolean) {
            var initialTouchY = 0f
            var swipingUp = false
            var moved = false

            target.setOnTouchListener { _, event ->
                if (isAnimatingOut) return@setOnTouchListener true
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        initialTouchY = event.rawY
                        swipingUp = false
                        moved = false
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dy = event.rawY - initialTouchY
                        if (abs(dy) > touchSlop) moved = true
                        if (dy < -touchSlop) {
                            swipingUp = true
                            val clamped = dy.coerceAtLeast(-maxTranslatePx)
                            pillCard.translationY = clamped
                            pillCard.alpha = (1f + clamped / maxTranslatePx).coerceIn(0.25f, 1f)
                        } else if (swipingUp) {
                            // Never allow dragging downward below top anchor
                            pillCard.translationY = 0f
                            pillCard.alpha = 1f
                        }
                        true
                    }
                    MotionEvent.ACTION_UP -> {
                        val dy = event.rawY - initialTouchY
                        if (swipingUp && dy <= -dismissThresholdPx) {
                            animateUpAndDismiss(pillCard, maxTranslatePx)
                        } else if (swipingUp) {
                            pillCard.animate()
                                .translationY(0f)
                                .alpha(1f)
                                .setDuration(140L)
                                .start()
                        } else if (!moved && triggerExpandOnTap) {
                            onExpandFullScreen()
                        }
                        true
                    }
                    MotionEvent.ACTION_CANCEL -> {
                        if (swipingUp) {
                            pillCard.animate()
                                .translationY(0f)
                                .alpha(1f)
                                .setDuration(140L)
                                .start()
                        }
                        true
                    }
                    else -> false
                }
            }
        }

        attachSwipeUpListener(centerCol, triggerExpandOnTap = true)
        attachSwipeUpListener(pillCard, triggerExpandOnTap = false)

        runCatching {
            windowManager.addView(outerContainer, params)
            rootView = outerContainer
            pillContainer = pillCard
            titleText = callerTv
            numberText = numberTv
            slotBadgeText = slotTv
            subtitleText = subTv
            recDotView = recDot
            answerButton = ansBtn
            speakerButton = spkBtn
            endButton = endBtn
        }.onFailure { err ->
            Log.e(TAG, "Unable to attach floating call overlay window", err)
            rootView = null
            pillContainer = null
            if (err is WindowManager.BadTokenException || err is SecurityException) {
                OverlayPermissionChecker.recordRuntimeAttachmentDenied()
                runCatching {
                    SecureSessionStore(context.applicationContext).setFloatingOverlayEnabled(false)
                }
                setRuntimeOptIn(false)
            }
        }
    }

    private fun animateUpAndDismiss(card: View, distancePx: Float) {
        isAnimatingOut = true
        card.animate()
            .translationY(-distancePx)
            .alpha(0f)
            .setDuration(160L)
            .setListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    card.animate().setListener(null)
                    markPopupDismissed()
                    dismiss()
                    onSwipeUpDismiss()
                }
            })
            .start()
    }

    private fun bindState(call: CallUiState) {
        val isIncoming = call.phase == CallPhase.INCOMING_RINGING
        titleText?.text = call.title
        val miniNumber = formatMiniNumber(call)
        numberText?.apply {
            if (miniNumber != null) {
                text = miniNumber
                visibility = View.VISIBLE
            } else {
                text = ""
                visibility = View.GONE
            }
        }
        slotBadgeText?.text = formatSlotBadge(call)
        recDotView?.visibility = if (call.isRecording) View.VISIBLE else View.GONE
        subtitleText?.text = formatMetaSubtitle(call)

        endButton?.contentDescription = context.getString(
            if (isIncoming) R.string.action_decline else R.string.action_end_call
        )

        if (isIncoming) {
            answerButton?.visibility = View.VISIBLE
            speakerButton?.visibility = View.GONE
            startAnswerPulse()
        } else {
            stopAnswerPulse()
            answerButton?.visibility = View.GONE
            speakerButton?.visibility = View.VISIBLE
            speakerButton?.background = circleDrawable(
                Color.parseColor(if (call.isSpeakerOn) "#2CE094" else "#313131")
            )
        }
    }

    private fun startAnswerPulse() {
        val btn = answerButton ?: return
        if (answerPulseAnimator?.isRunning == true) return
        answerPulseAnimator = ObjectAnimator.ofPropertyValuesHolder(
            btn,
            PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.1f),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.1f)
        ).apply {
            duration = 750L
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            start()
        }
    }

    private fun stopAnswerPulse() {
        answerPulseAnimator?.cancel()
        answerPulseAnimator = null
        answerButton?.apply {
            scaleX = 1f
            scaleY = 1f
        }
    }

    private fun circleDrawable(color: Int): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(color)
        }
    }

    companion object {
        private const val TAG = "CallOverlayController"
        private val _runtimeOptIn = MutableStateFlow(false)
        val runtimeOptIn: StateFlow<Boolean> = _runtimeOptIn.asStateFlow()

        private val _popupDismissed = MutableStateFlow(false)
        val popupDismissed: StateFlow<Boolean> = _popupDismissed.asStateFlow()

        fun setRuntimeOptIn(enabled: Boolean) {
            _runtimeOptIn.value = enabled
        }

        fun markPopupDismissed() {
            _popupDismissed.value = true
        }

        fun resetPopupDismissed() {
            _popupDismissed.value = false
        }

        fun formatSlotBadge(call: CallUiState): String {
            val slot = call.accountSlot.coerceAtLeast(1)
            return if (call.isSimCall) "SIM$slot" else "SIP$slot"
        }

        fun formatMiniNumber(call: CallUiState): String? {
            val name = call.displayName.trim()
            val number = call.remoteNumber.trim()
            if (name.isEmpty() || number.isEmpty()) return null
            if (name.equals(number, ignoreCase = true)) return null
            return number
        }

        fun formatMetaSubtitle(call: CallUiState): String {
            val dir = if (call.isIncoming) "in" else "out"
            val carrierOrCountry = BangladeshNumberUtils.detectFullOperatorBadge(call.remoteNumber)
            val prefix = when (call.phase) {
                CallPhase.INCOMING_RINGING -> "in"
                CallPhase.OUTGOING_CALLING -> "out"
                CallPhase.ON_HOLD -> "$dir • Hold ${call.formattedDuration()}"
                CallPhase.CONNECTED -> "$dir • ${call.formattedDuration()}"
                CallPhase.IDLE -> ""
            }
            if (prefix.isEmpty()) return carrierOrCountry.orEmpty()
            return if (!carrierOrCountry.isNullOrBlank()) {
                "$prefix • $carrierOrCountry"
            } else {
                prefix
            }
        }
    }
}
