package com.example.sip

import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.provider.Settings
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs

/**
 * Draws the ColorOS charcoal floating call pill (`#383838`) over other apps via Android's
 * `TYPE_APPLICATION_OVERLAY` window. Incoming calls appear without interrupting the active app,
 * answering stays docked on this floating pill so the user can keep multitasking, and tapping
 * the center caller banner opens the full-screen call screen.
 */
class CallOverlayController(
    private val context: Context,
    private val onAnswer: () -> Unit,
    private val onDeclineOrHangup: () -> Unit,
    private val onToggleSpeaker: () -> Unit,
    private val onExpandFullScreen: () -> Unit
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var rootView: View? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    private var titleText: TextView? = null
    private var slotBadgeText: TextView? = null
    private var subtitleText: TextView? = null
    private var recDotView: View? = null
    private var answerButton: ImageButton? = null
    private var speakerButton: ImageButton? = null
    private var endButton: ImageButton? = null
    private var answerPulseAnimator: ObjectAnimator? = null

    val isShowing: Boolean
        get() = rootView != null

    fun canDrawOverlays(): Boolean = Settings.canDrawOverlays(context)

    fun showOrUpdate(call: CallUiState, userOptedIn: Boolean = runtimeOptIn.value): Boolean {
        if (!userOptedIn || !call.isActive || !call.isMinimized || !canDrawOverlays()) {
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
        stopAnswerPulse()
        rootView?.let { view ->
            runCatching { windowManager.removeView(view) }
        }
        rootView = null
        layoutParams = null
        titleText = null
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
            setPadding(dp(12), dp(8), dp(12), dp(8))
        }

        val pillBackground = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(28).toFloat()
            setColor(Color.parseColor("#383838"))
        }

        val pillRow = LinearLayout(context).apply {
            filterTouchesWhenObscured = true
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = pillBackground
            elevation = dp(12).toFloat()
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }

        // Left: Red Decline / Hangup Circular Button
        val endBtn = ImageButton(context).apply {
            filterTouchesWhenObscured = true
            layoutParams = LinearLayout.LayoutParams(dp(48), dp(48))
            background = circleDrawable(Color.parseColor("#F04E23"))
            setImageResource(R.drawable.ic_overlay_call_end)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(12), dp(12), dp(12), dp(12))
            contentDescription = context.getString(R.string.action_end_call)
            setOnClickListener { onDeclineOrHangup() }
        }

        // Center: Tappable Caller Info + Slot Badge + Live Timer (also draggable vertically)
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
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16.5f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.CENTER
        }

        val metaRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(2)
            }
        }

        val slotBadgeBg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(3).toFloat()
            setStroke(dp(1), Color.parseColor("#9E9EA4"))
            setColor(Color.TRANSPARENT)
        }

        val slotTv = TextView(context).apply {
            background = slotBadgeBg
            setTextColor(Color.parseColor("#D4D4DA"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            minWidth = dp(15)
            setPadding(dp(4), dp(1), dp(4), dp(1))
        }

        val recDot = View(context).apply {
            layoutParams = LinearLayout.LayoutParams(dp(7), dp(7)).apply {
                marginStart = dp(6)
            }
            background = circleDrawable(Color.parseColor("#F04E23"))
            visibility = View.GONE
        }

        val subTv = TextView(context).apply {
            setTextColor(Color.parseColor("#C2C2C8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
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
        centerCol.addView(callerTv)
        centerCol.addView(metaRow)

        // Right: Pulsing Mint Answer Button (shown when ringing)
        val ansBtn = ImageButton(context).apply {
            filterTouchesWhenObscured = true
            layoutParams = LinearLayout.LayoutParams(dp(48), dp(48))
            background = circleDrawable(Color.parseColor("#2AC77A"))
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
            background = circleDrawable(Color.parseColor("#9E9E9E"))
            setImageResource(R.drawable.ic_overlay_speaker)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(12), dp(12), dp(12), dp(12))
            contentDescription = context.getString(R.string.action_speaker)
            visibility = View.GONE
            setOnClickListener { onToggleSpeaker() }
        }

        // Subtle 3-dot drag indicator on far right (matching ColorOS pill)
        val dotsCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginStart = dp(6)
            }
        }
        repeat(3) { idx ->
            dotsCol.addView(
                View(context).apply {
                    layoutParams = LinearLayout.LayoutParams(dp(4), dp(4)).apply {
                        if (idx > 0) topMargin = dp(3)
                    }
                    background = circleDrawable(Color.parseColor("#66FFFFFF"))
                }
            )
        }

        pillRow.addView(endBtn)
        pillRow.addView(centerCol)
        pillRow.addView(ansBtn)
        pillRow.addView(spkBtn)
        pillRow.addView(dotsCol)

        outerContainer.addView(
            pillRow,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
        )

        // Keep overlay strictly below system status bar (no FLAG_LAYOUT_IN_SCREEN)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(12)
        }

        // Tap center area to open full call screen; drag vertically to reposition pill over any app
        var initialY = 0
        var initialTouchY = 0f
        var moved = false
        val touchSlop = dp(8)
        centerCol.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    initialY = params.y
                    initialTouchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dy = (event.rawY - initialTouchY).toInt()
                    if (abs(dy) > touchSlop) moved = true
                    if (moved) {
                        val maxY = (context.resources.displayMetrics.heightPixels - dp(120)).coerceAtLeast(dp(40))
                        params.y = (initialY + dy).coerceIn(dp(16), maxY)
                        runCatching { windowManager.updateViewLayout(outerContainer, params) }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        onExpandFullScreen()
                    }
                    true
                }
                else -> false
            }
        }

        runCatching {
            windowManager.addView(outerContainer, params)
            rootView = outerContainer
            layoutParams = params
            titleText = callerTv
            slotBadgeText = slotTv
            subtitleText = subTv
            recDotView = recDot
            answerButton = ansBtn
            speakerButton = spkBtn
            endButton = endBtn
        }.onFailure { err ->
            Log.e(TAG, "Unable to attach floating call overlay window", err)
            rootView = null
        }
    }

    private fun bindState(call: CallUiState) {
        val isIncoming = call.phase == CallPhase.INCOMING_RINGING
        titleText?.text = call.title
        slotBadgeText?.text = call.accountSlot.toString()
        recDotView?.visibility = if (call.isRecording) View.VISIBLE else View.GONE

        subtitleText?.text = when (call.phase) {
            CallPhase.INCOMING_RINGING -> {
                val accTag = call.accountLabel.ifBlank { "UDP" }
                "Incoming • $accTag"
            }
            CallPhase.OUTGOING_CALLING -> "Calling… • Tap to open"
            CallPhase.ON_HOLD -> "On Hold • ${call.formattedDuration()}"
            CallPhase.CONNECTED -> "${call.formattedDuration()} • Tap to open"
            CallPhase.IDLE -> ""
        }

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
                Color.parseColor(if (call.isSpeakerOn) "#2AC77A" else "#9E9E9E")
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

        fun setRuntimeOptIn(enabled: Boolean) {
            _runtimeOptIn.value = enabled
        }
    }
}
