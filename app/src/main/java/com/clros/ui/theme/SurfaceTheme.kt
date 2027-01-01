package com.clros.ui.theme

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Optional visual surface styles available alongside [DEFAULT] inside Settings -> Themes.
 *
 * - [DEFAULT]: Existing flat, opaque surfaces unchanged.
 * - [FROSTED_GLASS]: Soft airy frosted glass cards floating over blurred colorful blobs.
 * - [CLAY]: Soft puffy matte 3D pastel surfaces with dual inner/outer shadows and thick rounding.
 */
enum class AppSurfaceTheme(val label: String) {
    DEFAULT("Default"),
    FROSTED_GLASS("Frosted Glass"),
    CLAY("Clay")
}

/**
 * Device conditions that automatically drop blur to 0.dp and raise translucent surface opacity
 * to >= 95% when "Real theme effects" is Off.
 */
enum class SurfaceFallbackReason {
    BATTERY_SAVER,
    REDUCED_TRANSPARENCY,
    PRE_ANDROID_12
}

/**
 * Resolved corner radii matched to each [AppSurfaceTheme]'s reference aesthetic.
 */
@Immutable
data class SurfaceThemeRadii(
    val card: Dp,
    val row: Dp,
    val chip: Dp,
    val groupedCard: Dp,
    val sheet: Dp,
    val pill: Dp = 999.dp
)

val DefaultSurfaceThemeRadii = SurfaceThemeRadii(
    card = AppRadius.xxl,
    row = AppRadius.xl,
    chip = AppRadius.lg,
    groupedCard = AppRadius.xxl,
    sheet = AppRadius.xxl
)

fun resolveSurfaceThemeRadii(theme: AppSurfaceTheme): SurfaceThemeRadii = when (theme) {
    AppSurfaceTheme.DEFAULT -> DefaultSurfaceThemeRadii
    AppSurfaceTheme.FROSTED_GLASS -> SurfaceThemeRadii(
        card = 26.dp,
        row = 20.dp,
        chip = 16.dp,
        groupedCard = 26.dp,
        sheet = 28.dp
    )
    AppSurfaceTheme.CLAY -> SurfaceThemeRadii(
        card = 28.dp,
        row = 22.dp,
        chip = 18.dp,
        groupedCard = 28.dp,
        sheet = 30.dp
    )
}

/**
 * Resolved rendering parameters for the active [AppSurfaceTheme] and device safety state.
 */
data class SurfaceEffectPolicy(
    val theme: AppSurfaceTheme,
    val realThemeEffectsEnabled: Boolean,
    val fallbackReasons: Set<SurfaceFallbackReason>,
    val chromeOpacity: Float,
    val cardOpacity: Float,
    val blurRadiusDp: Float,
    val useSpecularRim: Boolean,
    val useClayDepth: Boolean,
    val useLiveShader: Boolean,
    val useAnimatedGradient: Boolean,
    val useAmbientMotion: Boolean,
    val dynamicShadowElevationDp: Float,
    val cardShadowElevationDp: Float,
    val windowBlurRadiusPx: Int
) {
    val isFallbackActive: Boolean
        get() = !realThemeEffectsEnabled &&
            fallbackReasons.isNotEmpty() &&
            theme == AppSurfaceTheme.FROSTED_GLASS

    val isGlassTheme: Boolean
        get() = theme == AppSurfaceTheme.FROSTED_GLASS
}

val LocalAppSurfaceTheme = staticCompositionLocalOf { AppSurfaceTheme.DEFAULT }
val LocalRealThemeEffects = staticCompositionLocalOf { false }
val LocalSurfaceThemeRadii = staticCompositionLocalOf { DefaultSurfaceThemeRadii }
val LocalSurfaceEffectPolicy = staticCompositionLocalOf {
    resolveSurfaceEffectPolicy(
        theme = AppSurfaceTheme.DEFAULT,
        realThemeEffectsEnabled = false,
        isPowerSaveMode = false,
        isReducedTransparency = false,
        sdkInt = Build.VERSION_CODES.S
    )
}

/**
 * Pure policy resolver used by both runtime UI and unit tests.
 */
fun resolveSurfaceEffectPolicy(
    theme: AppSurfaceTheme,
    realThemeEffectsEnabled: Boolean,
    isPowerSaveMode: Boolean,
    isReducedTransparency: Boolean,
    sdkInt: Int = Build.VERSION.SDK_INT,
    performanceConfig: com.clros.data.DevicePerformanceConfig = com.clros.data.DevicePerformanceProfile.current
): SurfaceEffectPolicy {
    val reasons = linkedSetOf<SurfaceFallbackReason>()
    if (isPowerSaveMode) reasons.add(SurfaceFallbackReason.BATTERY_SAVER)
    if (isReducedTransparency) reasons.add(SurfaceFallbackReason.REDUCED_TRANSPARENCY)
    if (sdkInt < Build.VERSION_CODES.S) reasons.add(SurfaceFallbackReason.PRE_ANDROID_12)

    val fallbackActive = !realThemeEffectsEnabled && reasons.isNotEmpty()
    val supportsRenderEffect = sdkInt >= Build.VERSION_CODES.S

    return when (theme) {
        AppSurfaceTheme.DEFAULT -> SurfaceEffectPolicy(
            theme = theme,
            realThemeEffectsEnabled = realThemeEffectsEnabled,
            fallbackReasons = reasons,
            chromeOpacity = 1f,
            cardOpacity = 1f,
            blurRadiusDp = 0f,
            useSpecularRim = false,
            useClayDepth = false,
            useLiveShader = false,
            useAnimatedGradient = false,
            useAmbientMotion = false,
            dynamicShadowElevationDp = 0f,
            cardShadowElevationDp = 0f,
            windowBlurRadiusPx = 0
        )

        AppSurfaceTheme.FROSTED_GLASS -> {
            val isLowTier = performanceConfig.tier == com.clros.data.DevicePerformanceTier.LOW
            val opacity = when {
                isLowTier && !realThemeEffectsEnabled -> 0.90f
                isLowTier -> 0.86f
                realThemeEffectsEnabled -> 0.70f
                fallbackActive -> 0.96f
                else -> 0.78f
            }
            val cardOpacity = when {
                isLowTier && !realThemeEffectsEnabled -> 0.88f
                isLowTier -> 0.84f
                realThemeEffectsEnabled -> 0.66f
                fallbackActive -> 0.96f
                else -> 0.74f
            }
            val rawBlurDp = when {
                isLowTier && !realThemeEffectsEnabled -> 0f
                realThemeEffectsEnabled && supportsRenderEffect -> 18f
                fallbackActive -> 0f
                supportsRenderEffect -> 10f
                else -> 0f
            }
            val blurDp = rawBlurDp.coerceAtMost(performanceConfig.maxBlurRadiusDp)
            val rawWindowBlurPx = if (supportsRenderEffect && (realThemeEffectsEnabled || (!fallbackActive && !isLowTier))) {
                if (realThemeEffectsEnabled) 44 else 22
            } else {
                0
            }
            val windowBlurPx = rawWindowBlurPx.coerceAtMost(performanceConfig.maxWindowBlurPx)
            SurfaceEffectPolicy(
                theme = theme,
                realThemeEffectsEnabled = realThemeEffectsEnabled,
                fallbackReasons = reasons,
                chromeOpacity = opacity,
                cardOpacity = cardOpacity,
                blurRadiusDp = blurDp,
                useSpecularRim = false,
                useClayDepth = false,
                useLiveShader = false,
                useAnimatedGradient = false,
                useAmbientMotion = realThemeEffectsEnabled && performanceConfig.allowAmbientMotion,
                dynamicShadowElevationDp = (if (realThemeEffectsEnabled) 14f else 5f)
                    .coerceAtMost(performanceConfig.maxDynamicShadowElevationDp),
                cardShadowElevationDp = (if (realThemeEffectsEnabled) 8f else 2f)
                    .coerceAtMost(performanceConfig.maxCardShadowElevationDp),
                windowBlurRadiusPx = windowBlurPx
            )
        }

        AppSurfaceTheme.CLAY -> SurfaceEffectPolicy(
            theme = theme,
            realThemeEffectsEnabled = realThemeEffectsEnabled,
            fallbackReasons = reasons,
            chromeOpacity = 1f,
            cardOpacity = 1f,
            blurRadiusDp = 0f,
            useSpecularRim = false,
            useClayDepth = true,
            useLiveShader = false,
            useAnimatedGradient = false,
            useAmbientMotion = realThemeEffectsEnabled && performanceConfig.allowAmbientMotion,
            dynamicShadowElevationDp = (if (realThemeEffectsEnabled) 13f else 6f)
                .coerceAtMost(performanceConfig.maxDynamicShadowElevationDp),
            cardShadowElevationDp = (if (realThemeEffectsEnabled) 9f else 4f)
                .coerceAtMost(performanceConfig.maxCardShadowElevationDp),
            windowBlurRadiusPx = 0
        )
    }
}

/**
 * Applies each preset's reference surface palette overlay while keeping the user's chosen
 * accent colors (`mint`, `mintPressed`, `mintSoft`, `mintOnSoft`, `onAccent`).
 *
 * - [AppSurfaceTheme.DEFAULT]: returns [basePalette] untouched.
 * - [AppSurfaceTheme.FROSTED_GLASS]: misty airy white canvas in Light mode (smoky slate in Dark).
 * - [AppSurfaceTheme.CLAY]: soft cool matte lavender-grey canvas in Light (plum-charcoal in Dark).
 */
fun resolveSurfacePaletteOverlay(
    basePalette: AppColorPalette,
    theme: AppSurfaceTheme
): AppColorPalette {
    return when (theme) {
        AppSurfaceTheme.DEFAULT -> basePalette

        AppSurfaceTheme.FROSTED_GLASS -> {
            if (basePalette.isDark) {
                basePalette.copy(
                    background = Color(0xFF141824),
                    surface = Color(0xFF202638),
                    surfaceMuted = Color(0xFF293046),
                    surfaceRaised = Color(0xFF333B55),
                    outline = Color(0x30FFFFFF),
                    inkPrimary = Color(0xFFF0F3FA),
                    inkSecondary = Color(0xFFAAB3C8),
                    inkTertiary = Color(0xFF7B859E),
                    bannerBg = Color(0xFF283047),
                    bannerText = Color(0xFFF0F3FA)
                )
            } else {
                basePalette.copy(
                    background = Color(0xFFEBEEF5),
                    surface = Color(0xFFF8FAFE),
                    surfaceMuted = Color(0xFFE4E8F2),
                    surfaceRaised = Color(0xFFFFFFFF),
                    outline = Color(0xC8FFFFFF),
                    inkPrimary = Color(0xFF191C26),
                    inkSecondary = Color(0xFF52596B),
                    inkTertiary = Color(0xFF7C8497),
                    scrubberTrack = Color(0xFFD5DBE8),
                    scrubberThumbFill = Color(0xFFF8FAFE),
                    bannerBg = Color(0xFF232736),
                    bannerText = Color(0xFFF4F6FB)
                )
            }
        }

        AppSurfaceTheme.CLAY -> {
            if (basePalette.isDark) {
                basePalette.copy(
                    background = Color(0xFF1F2130),
                    surface = Color(0xFF2B2E43),
                    surfaceMuted = Color(0xFF343750),
                    surfaceRaised = Color(0xFF3E4260),
                    outline = Color(0x1CFFFFFF),
                    inkPrimary = Color(0xFFF1F2FC),
                    inkSecondary = Color(0xFFA8ACC7),
                    inkTertiary = Color(0xFF7E82A0),
                    bannerBg = Color(0xFF343750),
                    bannerText = Color(0xFFF1F2FC)
                )
            } else {
                basePalette.copy(
                    background = Color(0xFFEBECF5),
                    surface = Color(0xFFF5F6FC),
                    surfaceMuted = Color(0xFFE1E4F0),
                    surfaceRaised = Color(0xFFFFFFFF),
                    outline = Color(0xB8FFFFFF),
                    inkPrimary = Color(0xFF1E2133),
                    inkSecondary = Color(0xFF5A607A),
                    inkTertiary = Color(0xFF868CA6),
                    scrubberTrack = Color(0xFFD6DAE9),
                    scrubberThumbFill = Color(0xFFF5F6FC),
                    bannerBg = Color(0xFF282B42),
                    bannerText = Color(0xFFF5F6FC)
                )
            }
        }
    }
}

private fun readPowerSaveMode(context: Context): Boolean {
    return runCatching {
        context.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true
    }.getOrDefault(false)
}

internal fun readReducedTransparency(context: Context): Boolean {
    val resolver = context.contentResolver
    return runCatching {
        val reduceTransparencyGlobal = Settings.Global.getInt(resolver, "reduce_transparency", 0) == 1
        val reduceTransparencySecure = Settings.Secure.getInt(resolver, "reduce_transparency", 0) == 1
        val highContrast = Settings.Secure.getInt(resolver, "high_text_contrast_enabled", 0) == 1
        val disableWindowBlurs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Settings.Global.getInt(resolver, "disable_window_blurs", 0) == 1
        } else {
            false
        }
        reduceTransparencyGlobal || reduceTransparencySecure || highContrast || disableWindowBlurs
    }.getOrDefault(false)
}

@Composable
fun rememberSurfaceEffectPolicy(
    theme: AppSurfaceTheme,
    realThemeEffectsEnabled: Boolean
): SurfaceEffectPolicy {
    val context = LocalContext.current
    var isPowerSaveMode by remember(context) { mutableStateOf(readPowerSaveMode(context)) }
    var isReducedTransparency by remember(context) { mutableStateOf(readReducedTransparency(context)) }

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent?) {
                if (intent?.action == PowerManager.ACTION_POWER_SAVE_MODE_CHANGED) {
                    isPowerSaveMode = readPowerSaveMode(ctx)
                }
            }
        }
        runCatching {
            context.registerReceiver(
                receiver,
                IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
            )
        }
        isPowerSaveMode = readPowerSaveMode(context)
        isReducedTransparency = readReducedTransparency(context)
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    val perfConfig = remember { com.clros.data.DevicePerformanceProfile.current }
    return remember(theme, realThemeEffectsEnabled, isPowerSaveMode, isReducedTransparency, perfConfig) {
        resolveSurfaceEffectPolicy(
            theme = theme,
            realThemeEffectsEnabled = realThemeEffectsEnabled,
            isPowerSaveMode = isPowerSaveMode,
            isReducedTransparency = isReducedTransparency,
            sdkInt = Build.VERSION.SDK_INT,
            performanceConfig = perfConfig
        )
    }
}
