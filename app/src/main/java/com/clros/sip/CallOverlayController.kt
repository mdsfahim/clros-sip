package com.clros.sip

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.content.Context
import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.DisplayMetrics
import android.util.Log
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.FrameLayout
import com.clros.data.BangladeshNumberUtils
import com.clros.data.SecureSessionStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import androidx.compose.ui.graphics.toArgb
import com.clros.ui.theme.AppColorSource
import com.clros.ui.theme.AppCustomColorShade
import com.clros.ui.theme.AppSurfaceTheme
import com.clros.ui.theme.DarkAppColors
import com.clros.ui.theme.ThemePreferenceController
import com.clros.ui.theme.readReducedTransparency
import com.clros.ui.theme.resolveLiquidGlassTokens
import com.clros.ui.theme.resolveSurfaceEffectPolicy
import com.clros.ui.theme.resolveSurfaceThemeRadii
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Pure hit-test and debounce helpers for floating overlay buttons and the caller-info expand area.
 */
internal object OverlayControlTapEvaluator {
    const val DEFAULT_DEBOUNCE_MS: Long = 280L

    fun isWithinExpandedHitBounds(
        x: Float,
        y: Float,
        width: Int,
        height: Int,
        slopPx: Float
    ): Boolean {
        if (width <= 0 || height <= 0) return true
        return x >= -slopPx && x <= width + slopPx && y >= -slopPx && y <= height + slopPx
    }

    fun shouldTriggerDebouncedAction(
        nowMs: Long,
        lastTriggerMs: Long,
        minIntervalMs: Long = DEFAULT_DEBOUNCE_MS
    ): Boolean {
        if (lastTriggerMs <= 0L) return true
        return (nowMs - lastTriggerMs) >= minIntervalMs
    }
}

/**
 * Pure gesture evaluation helpers for [SwipeDismissOverlayContainer] so normal taps on buttons and
 * caller info are never stolen while deliberate upward drags dismiss the floating call popup.
 */
internal object OverlaySwipeGestureEvaluator {
    fun shouldInterceptUpwardSwipe(dx: Float, dy: Float, touchSlopPx: Float): Boolean {
        return dy < -touchSlopPx && abs(dy) > abs(dx)
    }

    fun shouldDismissOnRelease(swipingUp: Boolean, dy: Float, dismissThresholdPx: Float): Boolean {
        return swipingUp && dy <= -dismissThresholdPx
    }
}

/**
 * Root `FrameLayout` for the floating call overlay that cleanly separates normal clicks from
 * upward swipe-to-dismiss gestures via [onInterceptTouchEvent]:
 * - `ACTION_DOWN` always returns `false` so every child button (Answer, Decline, Speaker) and the
 *   caller-info expand area receive touches immediately.
 * - `ACTION_MOVE` intercepts ONLY when the user drags clearly upward past [touchSlopPx], allowing
 *   swipe-up dismissal from anywhere on the overlay (header or action bar).
 */
private class SwipeDismissOverlayContainer(
    context: Context,
    private val cardProvider: () -> View,
    private val touchSlopPx: Float,
    private val dismissThresholdPx: Float,
    private val maxTranslatePx: Float,
    private val isAnimatingOutProvider: () -> Boolean,
    private val onRequestDismissAnimation: (card: View, maxTranslatePx: Float) -> Unit,
    private val onConfigurationUpdated: () -> Unit = {}
) : FrameLayout(context) {

    private var initialRawX = 0f
    private var initialRawY = 0f
    private var swipingUp = false

    override fun onConfigurationChanged(newConfig: Configuration?) {
        super.onConfigurationChanged(newConfig)
        onConfigurationUpdated()
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (isAnimatingOutProvider()) return true
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                initialRawX = ev.rawX
                initialRawY = ev.rawY
                swipingUp = false
                return false
            }

            MotionEvent.ACTION_MOVE -> {
                val dx = ev.rawX - initialRawX
                val dy = ev.rawY - initialRawY
                if (OverlaySwipeGestureEvaluator.shouldInterceptUpwardSwipe(dx, dy, touchSlopPx)) {
                    swipingUp = true
                    applyDragVisual(dy)
                    return true
                }
                return false
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                swipingUp = false
                return false
            }
        }
        return false
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        if (isAnimatingOutProvider()) return true
        val card = cardProvider()
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                initialRawX = ev.rawX
                initialRawY = ev.rawY
                swipingUp = false
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val dx = ev.rawX - initialRawX
                val dy = ev.rawY - initialRawY
                if (!swipingUp && OverlaySwipeGestureEvaluator.shouldInterceptUpwardSwipe(dx, dy, touchSlopPx)) {
                    swipingUp = true
                }
                if (swipingUp) {
                    applyDragVisual(dy)
                }
                return true
            }

            MotionEvent.ACTION_UP -> {
                val dy = ev.rawY - initialRawY
                if (OverlaySwipeGestureEvaluator.shouldDismissOnRelease(swipingUp, dy, dismissThresholdPx)) {
                    swipingUp = false
                    onRequestDismissAnimation(card, maxTranslatePx)
                } else if (swipingUp) {
                    swipingUp = false
                    card.animate().translationY(0f).alpha(1f).setDuration(140L).start()
                }
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                if (swipingUp) {
                    swipingUp = false
                    card.animate().translationY(0f).alpha(1f).setDuration(140L).start()
                }
                return true
            }
        }
        return super.onTouchEvent(ev)
    }

    private fun applyDragVisual(dy: Float) {
        val card = cardProvider()
        val clamped = dy.coerceIn(-maxTranslatePx, 0f)
        card.translationY = clamped
        card.alpha = (1f + clamped / maxTranslatePx).coerceIn(0.25f, 1f)
    }
}

/**
 * Draws the fixed top floating call popup via Android's `TYPE_APPLICATION_OVERLAY` window using
 * the user's selected [FloatingOverlayStyle] and [FloatingOverlayThemeMode].
 *
 * UX & compatibility guarantees:
 * - Uses a display-bound `TYPE_APPLICATION_OVERLAY` `WindowContext` on Android 11–16 so input
 *   dispatch, display metrics, and status-bar/cutout insets work reliably across OEMs.
 * - Strictly anchored below the status bar and camera cutout (`fitInsetsTypes` on API 30+).
 * - Uses [SwipeDismissOverlayContainer] (`onInterceptTouchEvent`) so normal taps always reach
 *   buttons and caller info while upward drags smoothly dismiss the popup.
 */
class CallOverlayController(
    private val context: Context,
    private val onAnswer: () -> Unit,
    private val onDeclineOrHangup: () -> Unit,
    private val onToggleSpeaker: () -> Unit,
    private val onExpandFullScreen: () -> Unit,
    private val onSwipeUpDismiss: () -> Unit = {}
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val overlayContext: Context = resolveOverlayWindowContext(context)
    private val windowManager: WindowManager =
        (overlayContext.getSystemService(Context.WINDOW_SERVICE) as? WindowManager)
            ?: (context.getSystemService(Context.WINDOW_SERVICE) as WindowManager)

    private val displayManager: DisplayManager? =
        (context.applicationContext ?: context).getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager

    private var activeBinding: CallOverlayViewBinding? = null
    private var attachedRootView: View? = null
    private var attachedWindowParams: WindowManager.LayoutParams? = null
    private var attachedStyle: FloatingOverlayStyle? = null
    private var attachedEffectiveDark: Boolean? = null
    private var attachedSurfaceTheme: AppSurfaceTheme? = null
    private var attachedRealEffects: Boolean? = null
    private var attachedColorSource: AppColorSource? = null
    private var attachedCustomShade: AppCustomColorShade? = null
    private var registeredDisplayListener: DisplayManager.DisplayListener? = null
    private var isAnimatingOut: Boolean = false

    val isShowing: Boolean
        get() = activeBinding != null && attachedRootView != null

    fun canDrawOverlays(): Boolean {
        // When our real overlay window is already attached, avoid running the 10s invisible 0x0
        // WindowManager attach/detach probe mid-call (which can disrupt OEM input focus).
        if (isShowing) {
            val appCtx = context.applicationContext ?: context
            return runCatching { Settings.canDrawOverlays(appCtx) }.getOrDefault(false)
        }
        return OverlayPermissionChecker.hasVerifiedOverlayPermission(context)
    }

    fun showOrUpdate(
        call: CallUiState,
        userOptedIn: Boolean = runtimeOptIn.value,
        style: FloatingOverlayStyle = runtimeStyle.value,
        themeMode: FloatingOverlayThemeMode = runtimeThemeMode.value
    ): Boolean {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { showOrUpdate(call, userOptedIn, style, themeMode) }
            return isShowing
        }

        if (!CallOverlayPresentationPolicy.shouldDisplayFloatingOverlay(
                call = call,
                systemOverlayGranted = canDrawOverlays(),
                userOptedIn = userOptedIn,
                popupDismissed = popupDismissed.value,
                isDeviceLockedOrScreenOff = CallNotificationBuilder.isDeviceLockedOrScreenOff(context)
            )
        ) {
            dismiss()
            return false
        }

        val systemIsDark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val currentSurfaceTheme = ThemePreferenceController.surfaceTheme.value
        val currentRealEffects = ThemePreferenceController.realThemeEffectsEnabled.value
        val currentColorSource = ThemePreferenceController.colorSource.value
        val currentCustomShade = ThemePreferenceController.customColorShade.value
        val effectiveDark = if (currentSurfaceTheme == AppSurfaceTheme.LIQUID_GLASS) {
            true
        } else {
            style.resolveEffectiveDarkMode(themeMode, systemIsDark)
        }

        if (activeBinding == null ||
            attachedRootView == null ||
            attachedStyle != style ||
            attachedEffectiveDark != effectiveDark ||
            attachedSurfaceTheme != currentSurfaceTheme ||
            attachedRealEffects != currentRealEffects ||
            attachedColorSource != currentColorSource ||
            attachedCustomShade != currentCustomShade
        ) {
            dismiss()
            attachOverlayView(style, effectiveDark)
        } else {
            updateOverlayWindowWidthIfNeeded()
        }
        activeBinding?.bind(call)
        return activeBinding != null && attachedRootView != null
    }

    fun dismiss() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { dismiss() }
            return
        }
        isAnimatingOut = false
        unregisterDisplayOrientationListener()
        val binding = activeBinding
        val root = attachedRootView
        activeBinding = null
        attachedRootView = null
        attachedWindowParams = null
        attachedStyle = null
        attachedEffectiveDark = null
        attachedSurfaceTheme = null
        attachedRealEffects = null
        attachedColorSource = null
        attachedCustomShade = null
        binding?.release()
        if (root != null) {
            runCatching { windowManager.removeViewImmediate(root) }
                .onFailure { runCatching { windowManager.removeView(root) } }
        }
    }

    private fun attachOverlayView(style: FloatingOverlayStyle, isDark: Boolean) {
        val density = overlayContext.resources.displayMetrics.density
        fun dp(value: Int): Int = (value * density).toInt()

        val safeAnswer: () -> Unit = {
            if (!isAnimatingOut) {
                Log.d(TAG, "Overlay control: Answer tapped (style=$style)")
                onAnswer()
            }
        }
        val safeDeclineOrHangup: () -> Unit = {
            if (!isAnimatingOut) {
                Log.d(TAG, "Overlay control: Decline/Hangup tapped (style=$style)")
                onDeclineOrHangup()
            }
        }
        val safeToggleSpeaker: () -> Unit = {
            if (!isAnimatingOut) {
                Log.d(TAG, "Overlay control: Speaker tapped (style=$style)")
                onToggleSpeaker()
            }
        }

        val binding = CallOverlayStyleViews.create(
            context = overlayContext,
            style = style,
            isDark = isDark,
            onAnswer = safeAnswer,
            onDeclineOrHangup = safeDeclineOrHangup,
            onToggleSpeaker = safeToggleSpeaker
        )

        // Direct ACTION_DOWN -> ACTION_UP tap-to-expand on the caller-info area (while still
        // allowing SwipeDismissOverlayContainer to intercept deliberate upward swipes).
        binding.tapExpandView.apply {
            isClickable = true
            isFocusable = false
            val expandSlopPx = dp(16).toFloat()
            var lastExpandAtMs = 0L
            var expandCancelled = false

            fun fireExpand() {
                if (isAnimatingOut) return
                val now = SystemClock.elapsedRealtime()
                if (!OverlayControlTapEvaluator.shouldTriggerDebouncedAction(now, lastExpandAtMs)) return
                lastExpandAtMs = now
                Log.d(TAG, "Overlay control: Expand full screen tapped (style=$style)")
                onExpandFullScreen()
            }

            setOnTouchListener { view, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        expandCancelled = false
                        view.isPressed = true
                        true
                    }

                    MotionEvent.ACTION_MOVE -> {
                        val inside = OverlayControlTapEvaluator.isWithinExpandedHitBounds(
                            x = event.x,
                            y = event.y,
                            width = view.width,
                            height = view.height,
                            slopPx = expandSlopPx
                        )
                        view.isPressed = inside
                        true
                    }

                    MotionEvent.ACTION_UP -> {
                        val inside = !expandCancelled && OverlayControlTapEvaluator.isWithinExpandedHitBounds(
                            x = event.x,
                            y = event.y,
                            width = view.width,
                            height = view.height,
                            slopPx = expandSlopPx
                        )
                        view.isPressed = false
                        if (inside) {
                            fireExpand()
                        }
                        true
                    }

                    MotionEvent.ACTION_CANCEL -> {
                        expandCancelled = true
                        view.isPressed = false
                        true
                    }

                    else -> false
                }
            }
            setOnClickListener {
                fireExpand()
            }
        }

        val systemTouchSlop = runCatching { ViewConfiguration.get(overlayContext).scaledTouchSlop.toFloat() }
            .getOrDefault(dp(12).toFloat())
        val touchSlopPx = maxOf(systemTouchSlop, dp(18).toFloat())
        val dismissThresholdPx = dp(36).toFloat()
        val maxTranslatePx = dp(110).toFloat()

        val gestureRoot = SwipeDismissOverlayContainer(
            context = overlayContext,
            cardProvider = { binding.swipeTargetCard },
            touchSlopPx = touchSlopPx,
            dismissThresholdPx = dismissThresholdPx,
            maxTranslatePx = maxTranslatePx,
            isAnimatingOutProvider = { isAnimatingOut },
            onRequestDismissAnimation = { card, maxDist -> animateUpAndDismiss(card, maxDist) },
            onConfigurationUpdated = { mainHandler.post { updateOverlayWindowWidthIfNeeded() } }
        ).apply {
            clipChildren = false
            clipToPadding = false
            addView(
                binding.outerView,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT
                )
            )
        }

        // Fixed at the top below system status bar & display cutout (no FLAG_LAYOUT_IN_SCREEN).
        // Covers full width in portrait and 55% of screen width (horizontally centered) in landscape.
        val params = WindowManager.LayoutParams(
            resolveCurrentOverlayWindowWidthPx(),
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            title = "CLrosCallOverlay"
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(10)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                fitInsetsTypes = WindowInsets.Type.statusBars() or WindowInsets.Type.displayCutout()
                isFitInsetsIgnoringVisibility = false
            }
            val powerSave = runCatching {
                overlayContext.getSystemService(android.os.PowerManager::class.java)?.isPowerSaveMode == true
            }.getOrDefault(false)
            val surfacePolicy = resolveSurfaceEffectPolicy(
                theme = ThemePreferenceController.surfaceTheme.value,
                realThemeEffectsEnabled = ThemePreferenceController.realThemeEffectsEnabled.value,
                isPowerSaveMode = powerSave,
                isReducedTransparency = readReducedTransparency(overlayContext),
                sdkInt = Build.VERSION.SDK_INT
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && surfacePolicy.windowBlurRadiusPx > 0) {
                flags = flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
                blurBehindRadius = surfacePolicy.windowBlurRadiusPx
            }
            if (surfacePolicy.theme != AppSurfaceTheme.DEFAULT) {
                val radii = resolveSurfaceThemeRadii(surfacePolicy.theme)
                val cornerPx = dp(radii.card.value.roundToInt()).toFloat()
                val alphaByte = (surfacePolicy.chromeOpacity.coerceIn(0.60f, 1f) * 255f).roundToInt()
                val drawable = when (surfacePolicy.theme) {
                    AppSurfaceTheme.FROSTED_GLASS -> {
                        val cTop = if (isDark) AndroidColor.argb(alphaByte, 34, 41, 61) else AndroidColor.argb(alphaByte, 252, 253, 255)
                        val cBot = if (isDark) AndroidColor.argb(alphaByte, 24, 29, 44) else AndroidColor.argb(alphaByte, 236, 240, 248)
                        GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(cTop, cBot)).apply {
                            cornerRadius = cornerPx
                            setStroke(dp(1).coerceAtLeast(1), if (isDark) 0x38FFFFFF else 0xDCFFFFFF.toInt())
                        }
                    }
                    AppSurfaceTheme.LIQUID_GLASS -> {
                        val activeAccent = when (ThemePreferenceController.colorSource.value) {
                            AppColorSource.CUSTOM -> ThemePreferenceController.customColorShade.value.darkPrimary
                            AppColorSource.SYSTEM -> {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    androidx.compose.ui.graphics.Color(
                                        overlayContext.getColor(android.R.color.system_accent1_300)
                                    )
                                } else {
                                    DarkAppColors.mint
                                }
                            }
                            AppColorSource.DEFAULT -> DarkAppColors.mint
                        }
                        val lg = resolveLiquidGlassTokens(activeAccent)
                        fun withAlpha(color: androidx.compose.ui.graphics.Color, alpha: Int): Int {
                            val rgb = color.toArgb() and 0x00FFFFFF
                            return (alpha.coerceIn(0, 255) shl 24) or rgb
                        }
                        val cTop = withAlpha(lg.bgTop, alphaByte)
                        val cMid = withAlpha(lg.bgMid, alphaByte)
                        val cBot = withAlpha(lg.bgBottom, alphaByte)
                        val rim = withAlpha(lg.rimGlow, 150)
                        GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(cTop, cMid, cBot)).apply {
                            cornerRadius = cornerPx
                            setStroke(dp(1).coerceAtLeast(1), rim)
                        }
                    }
                    AppSurfaceTheme.CLAY -> {
                        val cTop = if (isDark) AndroidColor.rgb(53, 56, 82) else AndroidColor.rgb(252, 252, 255)
                        val cBot = if (isDark) AndroidColor.rgb(38, 40, 60) else AndroidColor.rgb(225, 228, 241)
                        GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(cTop, cBot)).apply {
                            cornerRadius = cornerPx
                            setStroke(dp(1).coerceAtLeast(1), if (isDark) 0x30FFFFFF else 0xD0FFFFFF.toInt())
                        }
                    }
                    AppSurfaceTheme.DEFAULT -> null
                }
                if (drawable != null) {
                    binding.swipeTargetCard.background = drawable
                }
                binding.swipeTargetCard.alpha = 1f
                binding.swipeTargetCard.elevation = dp(surfacePolicy.dynamicShadowElevationDp.roundToInt().coerceAtLeast(2)).toFloat()
            }
        }

        runCatching {
            windowManager.addView(gestureRoot, params)
            activeBinding = binding
            attachedRootView = gestureRoot
            attachedWindowParams = params
            attachedStyle = style
            attachedEffectiveDark = isDark
            attachedSurfaceTheme = ThemePreferenceController.surfaceTheme.value
            attachedRealEffects = ThemePreferenceController.realThemeEffectsEnabled.value
            attachedColorSource = ThemePreferenceController.colorSource.value
            attachedCustomShade = ThemePreferenceController.customColorShade.value
            registerDisplayOrientationListener()
        }.onFailure { err ->
            Log.e(TAG, "Unable to attach floating call overlay window", err)
            binding.release()
            activeBinding = null
            attachedRootView = null
            attachedWindowParams = null
            attachedStyle = null
            attachedEffectiveDark = null
            if (err is WindowManager.BadTokenException || err is SecurityException) {
                OverlayPermissionChecker.recordRuntimeAttachmentDenied()
                runCatching {
                    SecureSessionStore(context.applicationContext).setFloatingOverlayEnabled(false)
                }
                setRuntimeOptIn(false)
            }
        }
    }

    private fun resolveCurrentOverlayWindowWidthPx(): Int {
        val (widthPx, heightPx) = resolveCurrentDisplayBoundsPx()
        val isLandscapeConfig = overlayContext.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        return resolveOverlayWindowWidthPx(
            displayWidthPx = widthPx,
            displayHeightPx = heightPx,
            isLandscapeConfig = isLandscapeConfig
        )
    }

    private fun resolveCurrentDisplayBoundsPx(): Pair<Int, Int> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = runCatching { windowManager.currentWindowMetrics.bounds }.getOrNull()
            if (bounds != null && bounds.width() > 0 && bounds.height() > 0) {
                return bounds.width() to bounds.height()
            }
        }
        val defaultDisplay = runCatching { displayManager?.getDisplay(Display.DEFAULT_DISPLAY) }.getOrNull()
        if (defaultDisplay != null) {
            val dm = DisplayMetrics()
            @Suppress("DEPRECATION")
            val ok = runCatching { defaultDisplay.getRealMetrics(dm) }.isSuccess
            if (ok && dm.widthPixels > 0 && dm.heightPixels > 0) {
                return dm.widthPixels to dm.heightPixels
            }
        }
        val resDm = overlayContext.resources.displayMetrics
        return resDm.widthPixels to resDm.heightPixels
    }

    private fun updateOverlayWindowWidthIfNeeded() {
        val root = attachedRootView ?: return
        val params = attachedWindowParams ?: return
        if (!root.isAttachedToWindow) return
        val desiredWidth = resolveCurrentOverlayWindowWidthPx()
        if (params.width != desiredWidth) {
            params.width = desiredWidth
            runCatching { windowManager.updateViewLayout(root, params) }
        }
    }

    private fun registerDisplayOrientationListener() {
        if (registeredDisplayListener != null) return
        val dm = displayManager ?: return
        val listener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) = Unit
            override fun onDisplayRemoved(displayId: Int) = Unit
            override fun onDisplayChanged(displayId: Int) {
                if (displayId == Display.DEFAULT_DISPLAY) {
                    updateOverlayWindowWidthIfNeeded()
                }
            }
        }
        runCatching {
            dm.registerDisplayListener(listener, mainHandler)
            registeredDisplayListener = listener
        }
    }

    private fun unregisterDisplayOrientationListener() {
        val listener = registeredDisplayListener ?: return
        registeredDisplayListener = null
        runCatching { displayManager?.unregisterDisplayListener(listener) }
    }

    private fun animateUpAndDismiss(card: View, distancePx: Float) {
        isAnimatingOut = true
        Log.d(TAG, "Overlay control: Swipe-up dismiss triggered")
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

    companion object {
        private const val TAG = "CallOverlayController"
        const val LANDSCAPE_WIDTH_FRACTION: Float = 0.55f

        /**
         * Returns `MATCH_PARENT` in portrait and exactly 55% of the screen width in landscape
         * so the floating call overlay never spans edge-to-edge over landscape videos or games.
         */
        fun resolveOverlayWindowWidthPx(
            displayWidthPx: Int,
            displayHeightPx: Int,
            isLandscapeConfig: Boolean = displayWidthPx > displayHeightPx
        ): Int {
            val isLandscape = displayWidthPx > displayHeightPx ||
                (displayWidthPx > 0 && displayHeightPx <= 0 && isLandscapeConfig)
            if (!isLandscape || displayWidthPx <= 0) {
                return WindowManager.LayoutParams.MATCH_PARENT
            }
            return (displayWidthPx * LANDSCAPE_WIDTH_FRACTION).roundToInt().coerceAtLeast(1)
        }

        private val _runtimeOptIn = MutableStateFlow(false)
        val runtimeOptIn: StateFlow<Boolean> = _runtimeOptIn.asStateFlow()

        private val _runtimeStyle = MutableStateFlow(FloatingOverlayStyle.CLASSIC_PILL)
        val runtimeStyle: StateFlow<FloatingOverlayStyle> = _runtimeStyle.asStateFlow()

        private val _runtimeThemeMode = MutableStateFlow(FloatingOverlayThemeMode.SYSTEM)
        val runtimeThemeMode: StateFlow<FloatingOverlayThemeMode> = _runtimeThemeMode.asStateFlow()

        private val _popupDismissed = MutableStateFlow(false)
        val popupDismissed: StateFlow<Boolean> = _popupDismissed.asStateFlow()

        private fun resolveOverlayWindowContext(baseContext: Context): Context {
            val appCtx = baseContext.applicationContext ?: baseContext
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val displayManager = appCtx.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
                val defaultDisplay = displayManager?.getDisplay(Display.DEFAULT_DISPLAY)
                if (defaultDisplay != null) {
                    return runCatching {
                        appCtx
                            .createDisplayContext(defaultDisplay)
                            .createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null)
                    }.getOrDefault(baseContext)
                }
            }
            return baseContext
        }

        fun setRuntimeOptIn(enabled: Boolean) {
            _runtimeOptIn.value = enabled
        }

        fun setRuntimeStyle(style: FloatingOverlayStyle) {
            _runtimeStyle.value = style
        }

        fun setRuntimeThemeMode(mode: FloatingOverlayThemeMode) {
            _runtimeThemeMode.value = mode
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

        fun isOutgoingRinging(call: CallUiState): Boolean {
            if (call.phase != CallPhase.OUTGOING_CALLING) return false
            return call.statusDetail.contains("ring", ignoreCase = true)
        }

        fun formatOutgoingStatus(call: CallUiState): String =
            if (isOutgoingRinging(call)) "Ringing…" else "Calling…"

        fun formatOverlayPrimaryStatus(
            call: CallUiState,
            includeRecordingSuffix: Boolean = false
        ): String = when (call.phase) {
            CallPhase.OUTGOING_CALLING -> formatOutgoingStatus(call)
            CallPhase.ON_HOLD -> {
                val rec = if (includeRecordingSuffix && call.isRecording) " • REC" else ""
                "Hold ${call.formattedDuration()}$rec"
            }
            CallPhase.CONNECTED -> {
                val rec = if (includeRecordingSuffix && call.isRecording) " • REC" else ""
                "${call.formattedDuration()}$rec"
            }
            CallPhase.INCOMING_RINGING -> "Incoming call"
            CallPhase.IDLE -> ""
        }

        fun formatNeoBrutalistSubtitle(call: CallUiState): String {
            val slot = formatSlotBadge(call)
            val statusToken = when (call.phase) {
                CallPhase.INCOMING_RINGING -> "INCOMING"
                CallPhase.OUTGOING_CALLING -> if (isOutgoingRinging(call)) "RINGING" else "CALLING"
                CallPhase.ON_HOLD -> "HOLD ${call.formattedDuration()}"
                CallPhase.CONNECTED -> call.formattedDuration()
                CallPhase.IDLE -> ""
            }
            return if (statusToken.isNotEmpty()) "$statusToken · $slot" else slot
        }

        fun formatTerminalPromptAction(call: CallUiState): Pair<String, String> {
            val slot = formatSlotBadge(call)
            return when (call.phase) {
                CallPhase.INCOMING_RINGING -> "incoming_call.sh" to "call --from "
                CallPhase.OUTGOING_CALLING -> {
                    val verb = if (isOutgoingRinging(call)) "ringing" else "calling"
                    "outgoing_call.sh • $slot" to "$verb "
                }
                CallPhase.ON_HOLD -> "active_call.sh • $slot" to "hold ${call.formattedDuration()} "
                CallPhase.CONNECTED -> "active_call.sh • $slot" to "active ${call.formattedDuration()} "
                CallPhase.IDLE -> "call.sh • $slot" to "idle "
            }
        }

        fun formatMetaSubtitle(call: CallUiState): String {
            val carrierOrCountry = BangladeshNumberUtils.detectFullOperatorBadge(call.remoteNumber)
            val trueNameTag = call.secondaryCallerIdName
                .takeIf { it.isNotBlank() }
                ?.let { "ID · $it" }
            val prefix = when (call.phase) {
                CallPhase.INCOMING_RINGING,
                CallPhase.IDLE -> ""
                CallPhase.OUTGOING_CALLING -> formatOutgoingStatus(call)
                CallPhase.ON_HOLD -> "Hold ${call.formattedDuration()}"
                CallPhase.CONNECTED -> call.formattedDuration()
            }
            val parts = listOfNotNull(
                prefix.takeIf { it.isNotBlank() },
                trueNameTag,
                carrierOrCountry?.takeIf { it.isNotBlank() }
            )
            return parts.joinToString(" • ")
        }

        fun formatTerminalMetaLine(call: CallUiState): String {
            return formatTerminalMetaLine(
                savedNumber = formatMiniNumber(call),
                slotLabel = formatSlotBadge(call),
                carrierOrCountry = BangladeshNumberUtils.detectFullOperatorBadge(call.remoteNumber),
                isRecording = call.isRecording,
                truecallerName = call.secondaryCallerIdName.takeIf { it.isNotBlank() }
            )
        }

        fun formatTerminalMetaLine(
            savedNumber: String?,
            slotLabel: String,
            carrierOrCountry: String?,
            isRecording: Boolean = false,
            truecallerName: String? = null
        ): String {
            val parts = mutableListOf<String>()
            val num = savedNumber?.trim().orEmpty()
            if (num.isNotEmpty()) parts.add(num)
            val idName = truecallerName?.trim().orEmpty()
            if (idName.isNotEmpty()) parts.add("ID:$idName")
            val slot = slotLabel.trim()
            if (slot.isNotEmpty()) parts.add("[$slot]")
            if (isRecording) parts.add("REC")
            val badge = carrierOrCountry?.trim().orEmpty()
            if (badge.isNotEmpty()) parts.add(badge)
            return "# " + parts.joinToString(" • ")
        }
    }
}
