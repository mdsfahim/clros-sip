package com.clros.ui.theme

import android.content.res.Configuration
import android.view.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Physical bottom edge of the handheld device mapped from the current display rotation:
 * - Portrait (`ROTATION_0` / `ROTATION_180`) -> [BOTTOM]
 * - Rotated counter-clockwise (`ROTATION_90`, earpiece left) -> [RIGHT]
 * - Rotated clockwise (`ROTATION_270`, earpiece right) -> [LEFT]
 */
enum class PhysicalBottomEdge {
    BOTTOM,
    LEFT,
    RIGHT
}

/**
 * True when Settings is currently displayed inside a two-pane landscape/big-screen layout.
 */
val LocalSettingsSplitPane = compositionLocalOf { false }

/**
 * Minimum container width required before switching to side-by-side landscape layouts.
 */
val LandscapeTwoPaneMinWidth: Dp = 560.dp

@Composable
fun rememberPhysicalBottomEdge(): PhysicalBottomEdge {
    // Reading configuration ensures recomposition on orientation/rotation updates.
    val config = LocalConfiguration.current
    val view = LocalView.current
    val rotation = view.display?.rotation ?: Surface.ROTATION_0
    return resolvePhysicalBottomEdge(rotation, config.orientation)
}

internal fun resolvePhysicalBottomEdge(
    rotation: Int,
    orientation: Int
): PhysicalBottomEdge {
    if (orientation != Configuration.ORIENTATION_LANDSCAPE) {
        return PhysicalBottomEdge.BOTTOM
    }
    return when (rotation) {
        Surface.ROTATION_90 -> PhysicalBottomEdge.RIGHT
        Surface.ROTATION_270 -> PhysicalBottomEdge.LEFT
        else -> PhysicalBottomEdge.BOTTOM
    }
}
