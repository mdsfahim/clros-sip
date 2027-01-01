package com.clros.ui.theme

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Strict B2 spacing tokens: 0, 2, 4, 8, 12, 16, 24, 32, 40, 48, 64, 80, 96 dp.
 */
object AppSpacing {
    val s0: Dp = 0.dp
    val s25: Dp = 2.dp
    val s50: Dp = 4.dp
    val s75: Dp = 8.dp
    val s100: Dp = 12.dp
    val s200: Dp = 16.dp
    val s300: Dp = 24.dp
    val s400: Dp = 32.dp
    val s500: Dp = 40.dp
    val s600: Dp = 48.dp
    val s700: Dp = 64.dp
    val s800: Dp = 80.dp
    val s900: Dp = 96.dp
}

/**
 * B3 corner radii aligned to Tailwind's radius scale with nested radius math:
 * innerRadius = outerRadius - gap (applied when gap < 32dp and result > 2dp).
 */
object AppRadius {
    val sm: Dp = 4.dp
    val md: Dp = 8.dp
    val lg: Dp = 12.dp
    val xl: Dp = 16.dp
    val xxl: Dp = 24.dp

    fun nested(outer: Dp, gap: Dp): Dp {
        if (gap >= 32.dp) return outer
        val candidate = outer - gap
        return if (candidate > 2.dp) candidate else 0.dp
    }
}

/**
 * Gentle, responsive motion primitives:
 * - Decelerating curves with zero harsh bounce/overshoot
 * - Snappy yet smooth layout (~320ms) and state (~220ms) shifts
 * - Transform and opacity only, honoring Android reduced-motion settings
 */
object AppMotion {
    val EaseOutExpo = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
    val GentleDecelerate = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    const val LayoutDurationMs = 340
    const val StateDurationMs = 220
    const val DialpadMorphDurationMs = 300

    fun isReducedMotion(context: Context): Boolean {
        return runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) == 0f
        }.getOrDefault(false)
    }

    fun <T> layoutSpec(): TweenSpec<T> = tween(
        durationMillis = (LayoutDurationMs * com.clros.data.DevicePerformanceProfile.current.motionDurationScale)
            .toInt()
            .coerceAtLeast(120),
        easing = EaseOutExpo
    )

    fun <T> stateSpec(): TweenSpec<T> = tween(
        durationMillis = (StateDurationMs * com.clros.data.DevicePerformanceProfile.current.motionDurationScale)
            .toInt()
            .coerceAtLeast(90),
        easing = GentleDecelerate
    )

    fun <T> dialpadMorphSpec(reducedMotion: Boolean = false): TweenSpec<T> = tween(
        durationMillis = if (reducedMotion) 0 else (
            DialpadMorphDurationMs * com.clros.data.DevicePerformanceProfile.current.motionDurationScale
            ).toInt().coerceAtLeast(120),
        easing = EaseOutExpo
    )

    fun screenEnter(reducedMotion: Boolean = false): EnterTransition {
        val lightweight = reducedMotion ||
            com.clros.data.DevicePerformanceProfile.shouldUseLightweightScreenTransitions()
        return if (lightweight) {
            fadeIn(animationSpec = stateSpec())
        } else {
            slideInHorizontally(
                animationSpec = layoutSpec(),
                initialOffsetX = { (it * 0.08f).toInt() }
            ) + fadeIn(animationSpec = stateSpec())
        }
    }

    fun screenExit(reducedMotion: Boolean = false): ExitTransition {
        val lightweight = reducedMotion ||
            com.clros.data.DevicePerformanceProfile.shouldUseLightweightScreenTransitions()
        return if (lightweight) {
            fadeOut(animationSpec = stateSpec())
        } else {
            slideOutHorizontally(
                animationSpec = layoutSpec(),
                targetOffsetX = { (it * 0.08f).toInt() }
            ) + fadeOut(animationSpec = stateSpec())
        }
    }

    fun sheetEnter(reducedMotion: Boolean = false): EnterTransition {
        return if (reducedMotion) {
            fadeIn(animationSpec = stateSpec())
        } else {
            slideInVertically(
                animationSpec = layoutSpec(),
                initialOffsetY = { it }
            ) + fadeIn(animationSpec = stateSpec())
        }
    }

    fun sheetExit(reducedMotion: Boolean = false): ExitTransition {
        return if (reducedMotion) {
            fadeOut(animationSpec = stateSpec())
        } else {
            slideOutVertically(
                animationSpec = layoutSpec(),
                targetOffsetY = { it }
            ) + fadeOut(animationSpec = stateSpec())
        }
    }

    fun fabEnter(reducedMotion: Boolean = false): EnterTransition {
        return if (reducedMotion) {
            fadeIn(animationSpec = stateSpec())
        } else {
            scaleIn(animationSpec = stateSpec(), initialScale = 0.88f) + fadeIn(animationSpec = stateSpec())
        }
    }

    fun fabExit(reducedMotion: Boolean = false): ExitTransition {
        return if (reducedMotion) {
            fadeOut(animationSpec = stateSpec())
        } else {
            scaleOut(animationSpec = stateSpec(), targetScale = 0.88f) + fadeOut(animationSpec = stateSpec())
        }
    }

    fun bannerEnter(reducedMotion: Boolean = false): EnterTransition {
        return if (reducedMotion) {
            fadeIn(animationSpec = stateSpec())
        } else {
            slideInVertically(
                animationSpec = layoutSpec(),
                initialOffsetY = { it / 2 }
            ) + fadeIn(animationSpec = stateSpec())
        }
    }

    fun bannerExit(reducedMotion: Boolean = false): ExitTransition {
        return if (reducedMotion) {
            fadeOut(animationSpec = stateSpec())
        } else {
            slideOutVertically(
                animationSpec = stateSpec(),
                targetOffsetY = { it / 2 }
            ) + fadeOut(animationSpec = stateSpec())
        }
    }

    fun gentleExpandEnter(reducedMotion: Boolean = false): EnterTransition {
        return if (reducedMotion) {
            fadeIn(animationSpec = stateSpec())
        } else {
            expandVertically(animationSpec = stateSpec()) + fadeIn(animationSpec = stateSpec())
        }
    }

    fun gentleExpandExit(reducedMotion: Boolean = false): ExitTransition {
        return if (reducedMotion) {
            fadeOut(animationSpec = stateSpec())
        } else {
            shrinkVertically(animationSpec = stateSpec()) + fadeOut(animationSpec = stateSpec())
        }
    }

    fun subtlePopupEnter(reducedMotion: Boolean = false): EnterTransition {
        return if (reducedMotion) {
            fadeIn(animationSpec = stateSpec())
        } else {
            scaleIn(animationSpec = stateSpec(), initialScale = 0.96f) + fadeIn(animationSpec = stateSpec())
        }
    }

    fun subtlePopupExit(reducedMotion: Boolean = false): ExitTransition {
        return if (reducedMotion) {
            fadeOut(animationSpec = stateSpec())
        } else {
            scaleOut(animationSpec = stateSpec(), targetScale = 0.96f) + fadeOut(animationSpec = stateSpec())
        }
    }
}

/**
 * B9 tactile active state: subtle 0.98f press compression using transform-only graphicsLayer
 * on the B7 weighted curve, respecting reduced motion.
 */
fun Modifier.pressScale(
    enabled: Boolean = true,
    pressedScale: Float = 0.98f
): Modifier = composed {
    if (!enabled) return@composed this
    val context = LocalContext.current
    val reducedMotion = remember(context) { AppMotion.isReducedMotion(context) }
    if (reducedMotion) return@composed this

    var isPressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = AppMotion.stateSpec(),
        label = "press_scale"
    )

    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    awaitFirstDown(requireUnconsumed = false)
                    isPressed = true
                    waitForUpOrCancellation()
                    isPressed = false
                }
            }
        }
}
