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
 * Reactive layout spacing and sizing tokens derived from Android's live Display Size and Font Size,
 * snapped strictly to the B2 spacing scale (0, 2, 4, 8, 12, 16, 24, 32, 40, 48, 64, 80, 96 dp).
 *
 * Never overrides LocalDensity so every sp font size scales natively with Android Font Size.
 */
@Immutable
data class AppDisplayMetrics(
    val tier: DisplayDensityTier = DisplayDensityTier.STANDARD,
    val screenWidthDp: Int = 390,
    val screenHeightDp: Int = 844,
    val fontScale: Float = 1f,
    val horizontalGutter: Dp = AppSpacing.s200,
    val cardPaddingHorizontal: Dp = AppSpacing.s200,
    val cardPaddingVertical: Dp = AppSpacing.s200,
    val sectionSpacing: Dp = AppSpacing.s100,
    val listAvatarSize: Dp = AppSpacing.s500,
    val detailAvatarSize: Dp = AppSpacing.s900,
    val callAvatarSize: Dp = AppSpacing.s900,
    val dialpadKeyMinHeight: Dp = AppSpacing.s600,
    val dialpadRowSpacing: Dp = AppSpacing.s50,
    val dialpadPillMinHeight: Dp = AppSpacing.s600,
    val callControlTileSize: Dp = AppSpacing.s700,
    val callControlIconSize: Dp = AppSpacing.s300,
    val primaryButtonMinHeight: Dp = AppSpacing.s600,
    val quickActionCircleSize: Dp = AppSpacing.s600,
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

        AppDisplayMetrics(
            tier = tier,
            screenWidthDp = widthDp,
            screenHeightDp = heightDp,
            fontScale = fontScale,
            horizontalGutter = when (tier) {
                DisplayDensityTier.COMPACT_LARGE_DISPLAY -> AppSpacing.s100 // 12dp
                DisplayDensityTier.STANDARD -> AppSpacing.s200 // 16dp
                DisplayDensityTier.SPACIOUS -> AppSpacing.s300 // 24dp
            },
            cardPaddingHorizontal = when (tier) {
                DisplayDensityTier.COMPACT_LARGE_DISPLAY -> AppSpacing.s100 // 12dp
                DisplayDensityTier.STANDARD -> AppSpacing.s200 // 16dp
                DisplayDensityTier.SPACIOUS -> AppSpacing.s200 // 16dp
            },
            cardPaddingVertical = when (tier) {
                DisplayDensityTier.COMPACT_LARGE_DISPLAY -> AppSpacing.s100 // 12dp
                DisplayDensityTier.STANDARD -> AppSpacing.s200 // 16dp
                DisplayDensityTier.SPACIOUS -> AppSpacing.s200 // 16dp
            },
            sectionSpacing = when (tier) {
                DisplayDensityTier.COMPACT_LARGE_DISPLAY -> AppSpacing.s75 // 8dp
                DisplayDensityTier.STANDARD -> AppSpacing.s100 // 12dp
                DisplayDensityTier.SPACIOUS -> AppSpacing.s200 // 16dp
            },
            listAvatarSize = when (tier) {
                DisplayDensityTier.COMPACT_LARGE_DISPLAY -> AppSpacing.s500 // 40dp
                DisplayDensityTier.STANDARD -> AppSpacing.s500 // 40dp
                DisplayDensityTier.SPACIOUS -> AppSpacing.s600 // 48dp
            },
            detailAvatarSize = when {
                isShort || tier == DisplayDensityTier.COMPACT_LARGE_DISPLAY -> AppSpacing.s800 // 80dp
                else -> AppSpacing.s900 // 96dp
            },
            callAvatarSize = when {
                isShort || tier == DisplayDensityTier.COMPACT_LARGE_DISPLAY -> AppSpacing.s800 // 80dp
                else -> AppSpacing.s900 // 96dp
            },
            dialpadKeyMinHeight = if (isShort || tier == DisplayDensityTier.COMPACT_LARGE_DISPLAY) {
                AppSpacing.s600 // 48dp
            } else {
                AppSpacing.s700 // 64dp (or 48dp on compact)
            },
            dialpadRowSpacing = if (isShort || tier == DisplayDensityTier.COMPACT_LARGE_DISPLAY) {
                AppSpacing.s25 // 2dp
            } else {
                AppSpacing.s50 // 4dp
            },
            dialpadPillMinHeight = AppSpacing.s600, // 48dp min, expands cleanly with font scale
            callControlTileSize = if (isShort) AppSpacing.s600 else AppSpacing.s700, // 48dp / 64dp
            callControlIconSize = AppSpacing.s300, // 24dp
            primaryButtonMinHeight = AppSpacing.s600, // 48dp min accessible target
            quickActionCircleSize = AppSpacing.s600, // 48dp
            isShortViewport = isShort
        )
    }
}
