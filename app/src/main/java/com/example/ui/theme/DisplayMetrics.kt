package com.example.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class DisplayDensityTier {
    /** System Display Size is enlarged or viewport is narrow (<= 360dp) or font scale >= 1.25x. */
    COMPACT_LARGE_DISPLAY,
    /** Standard handheld viewport (361dp..430dp). */
    STANDARD,
    /** Spacious viewport (small Display Size setting, large phone, foldable, or tablet > 430dp). */
    SPACIOUS
}

/**
 * Reactive layout spacing and component sizing tokens derived directly from Android's live
 * Display Size (`screenWidthDp`, `screenHeightDp`, `densityDpi`) and Font Size (`fontScale`).
 *
 * Never overrides [androidx.compose.ui.platform.LocalDensity] — allows every `sp` font size to
 * scale natively while adapting gutters, avatars, dialpad key geometry, and minimum heights so
 * no screen clips or overflows when Android's Display Size or Font Size changes.
 */
@Immutable
data class AppDisplayMetrics(
    val tier: DisplayDensityTier = DisplayDensityTier.STANDARD,
    val screenWidthDp: Int = 390,
    val screenHeightDp: Int = 844,
    val fontScale: Float = 1f,
    val horizontalGutter: Dp = 20.dp,
    val cardPaddingHorizontal: Dp = 16.dp,
    val cardPaddingVertical: Dp = 14.dp,
    val sectionSpacing: Dp = 12.dp,
    val listAvatarSize: Dp = 44.dp,
    val detailAvatarSize: Dp = 96.dp,
    val callAvatarSize: Dp = 104.dp,
    val dialpadKeyMinHeight: Dp = 56.dp,
    val dialpadRowSpacing: Dp = 4.dp,
    val dialpadPillMinHeight: Dp = 52.dp,
    val callControlTileSize: Dp = 64.dp,
    val callControlIconSize: Dp = 26.dp,
    val primaryButtonMinHeight: Dp = 52.dp,
    val quickActionCircleSize: Dp = 48.dp,
    val isShortViewport: Boolean = false
)

val LocalAppDisplayMetrics = compositionLocalOf { AppDisplayMetrics() }

@Composable
fun rememberAppDisplayMetrics(): AppDisplayMetrics {
    val config = LocalConfiguration.current
    val widthDp = config.screenWidthDp.coerceAtLeast(300)
    val heightDp = config.screenHeightDp.coerceAtLeast(480)
    val fontScale = config.fontScale.coerceIn(0.8f, 2.0f)

    return remember(widthDp, heightDp, fontScale) {
        val isShort = heightDp < 700
        val tier = when {
            widthDp <= 360 || fontScale >= 1.25f -> DisplayDensityTier.COMPACT_LARGE_DISPLAY
            widthDp > 430 && fontScale <= 1.1f -> DisplayDensityTier.SPACIOUS
            else -> DisplayDensityTier.STANDARD
        }

        // Scale non-text layout anchors smoothly with Android Display Size so elements grow/shrink
        // proportionally with the user's chosen Display Size while preserving comfortable breathing room.
        val widthFactor = (widthDp / 390f).coerceIn(0.84f, 1.15f)
        val fontBreathFactor = (1f + (fontScale - 1f).coerceAtLeast(0f) * 0.25f).coerceIn(1f, 1.22f)

        AppDisplayMetrics(
            tier = tier,
            screenWidthDp = widthDp,
            screenHeightDp = heightDp,
            fontScale = fontScale,
            horizontalGutter = when (tier) {
                DisplayDensityTier.COMPACT_LARGE_DISPLAY -> 14.dp
                DisplayDensityTier.STANDARD -> 20.dp
                DisplayDensityTier.SPACIOUS -> 24.dp
            },
            cardPaddingHorizontal = when (tier) {
                DisplayDensityTier.COMPACT_LARGE_DISPLAY -> 12.dp
                DisplayDensityTier.STANDARD -> 16.dp
                DisplayDensityTier.SPACIOUS -> 18.dp
            },
            cardPaddingVertical = when (tier) {
                DisplayDensityTier.COMPACT_LARGE_DISPLAY -> 11.dp
                DisplayDensityTier.STANDARD -> 14.dp
                DisplayDensityTier.SPACIOUS -> 16.dp
            },
            sectionSpacing = when (tier) {
                DisplayDensityTier.COMPACT_LARGE_DISPLAY -> 10.dp
                DisplayDensityTier.STANDARD -> 12.dp
                DisplayDensityTier.SPACIOUS -> 14.dp
            },
            listAvatarSize = (42f * widthFactor).dp.coerceIn(38.dp, 48.dp),
            detailAvatarSize = (94f * widthFactor).dp.coerceIn(76.dp, 108.dp),
            callAvatarSize = (if (isShort) 82f else 102f * widthFactor).dp.coerceIn(76.dp, 114.dp),
            dialpadKeyMinHeight = (if (isShort) 48f else 56f * widthFactor).dp.coerceIn(48.dp, 64.dp),
            dialpadRowSpacing = if (isShort || tier == DisplayDensityTier.COMPACT_LARGE_DISPLAY) 2.dp else 4.dp,
            dialpadPillMinHeight = (52f * fontBreathFactor).dp.coerceIn(50.dp, 62.dp),
            callControlTileSize = (if (isShort) 56f else 64f * widthFactor).dp.coerceIn(54.dp, 72.dp),
            callControlIconSize = (25f * widthFactor).dp.coerceIn(22.dp, 28.dp),
            primaryButtonMinHeight = (50f * fontBreathFactor).dp.coerceIn(48.dp, 62.dp),
            quickActionCircleSize = (48f * widthFactor).dp.coerceIn(48.dp, 54.dp),
            isShortViewport = isShort
        )
    }
}
