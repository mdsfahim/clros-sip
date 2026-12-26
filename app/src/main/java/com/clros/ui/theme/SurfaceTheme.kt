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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Optional visual surface styles available alongside [DEFAULT] inside Settings -> Themes.
 *
 * - [DEFAULT]: Existing flat, opaque surfaces unchanged.
 * - [FROSTED_GLASS]: Soft airy frosted glass cards floating over blurred colorful blobs.
 * - [LIQUID_GLASS]: Glossy translucent deep-blue-to-violet dark glass with glowing inner rims.
 * - [CLAY]: Soft puffy matte 3D pastel surfaces with dual inner/outer shadows and thick rounding.
 */
enum class AppSurfaceTheme(val label: String) {
    DEFAULT("Default"),
    FROSTED_GLASS("Frosted Glass"),
    LIQUID_GLASS("Liquid Glass"),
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
    AppSurfaceTheme.LIQUID_GLASS -> SurfaceThemeRadii(
        card = 24.dp,
        row = 20.dp,
        chip = 16.dp,
        groupedCard = 24.dp,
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
            (theme == AppSurfaceTheme.FROSTED_GLASS || theme == AppSurfaceTheme.LIQUID_GLASS)

    val isGlassTheme: Boolean
        get() = theme == AppSurfaceTheme.FROSTED_GLASS || theme == AppSurfaceTheme.LIQUID_GLASS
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
    sdkInt: Int = Build.VERSION.SDK_INT
): SurfaceEffectPolicy {
    val reasons = linkedSetOf<SurfaceFallbackReason>()
    if (isPowerSaveMode) reasons.add(SurfaceFallbackReason.BATTERY_SAVER)
    if (isReducedTransparency) reasons.add(SurfaceFallbackReason.REDUCED_TRANSPARENCY)
    if (sdkInt < Build.VERSION_CODES.S) reasons.add(SurfaceFallbackReason.PRE_ANDROID_12)

    val fallbackActive = !realThemeEffectsEnabled && reasons.isNotEmpty()
    val supportsRenderEffect = sdkInt >= Build.VERSION_CODES.S
    val supportsAgslShader = sdkInt >= Build.VERSION_CODES.TIRAMISU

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
            val opacity = when {
                realThemeEffectsEnabled -> 0.70f
                fallbackActive -> 0.96f
                else -> 0.78f
            }
            val cardOpacity = when {
                realThemeEffectsEnabled -> 0.66f
                fallbackActive -> 0.96f
                else -> 0.74f
            }
            val blurDp = when {
                realThemeEffectsEnabled && supportsRenderEffect -> 18f
                fallbackActive -> 0f
                supportsRenderEffect -> 10f
                else -> 0f
            }
            val windowBlurPx = if (supportsRenderEffect && (realThemeEffectsEnabled || !fallbackActive)) {
                if (realThemeEffectsEnabled) 44 else 22
            } else {
                0
            }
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
                useAmbientMotion = realThemeEffectsEnabled,
                dynamicShadowElevationDp = if (realThemeEffectsEnabled) 14f else 5f,
                cardShadowElevationDp = if (realThemeEffectsEnabled) 8f else 2f,
                windowBlurRadiusPx = windowBlurPx
            )
        }

        AppSurfaceTheme.LIQUID_GLASS -> {
            val opacity = when {
                realThemeEffectsEnabled -> 0.58f
                fallbackActive -> 0.95f
                else -> 0.70f
            }
            val cardOpacity = when {
                realThemeEffectsEnabled -> 0.46f
                fallbackActive -> 0.95f
                else -> 0.58f
            }
            val blurDp = when {
                realThemeEffectsEnabled && supportsRenderEffect -> 24f
                fallbackActive -> 0f
                supportsRenderEffect -> 12f
                else -> 0f
            }
            val windowBlurPx = if (supportsRenderEffect && (realThemeEffectsEnabled || !fallbackActive)) {
                if (realThemeEffectsEnabled) 58 else 28
            } else {
                0
            }
            SurfaceEffectPolicy(
                theme = theme,
                realThemeEffectsEnabled = realThemeEffectsEnabled,
                fallbackReasons = reasons,
                chromeOpacity = opacity,
                cardOpacity = cardOpacity,
                blurRadiusDp = blurDp,
                useSpecularRim = true,
                useClayDepth = false,
                useLiveShader = realThemeEffectsEnabled && supportsAgslShader,
                useAnimatedGradient = realThemeEffectsEnabled && !supportsAgslShader,
                useAmbientMotion = realThemeEffectsEnabled,
                dynamicShadowElevationDp = if (realThemeEffectsEnabled) 18f else 6f,
                cardShadowElevationDp = if (realThemeEffectsEnabled) 10f else 3f,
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
            useAmbientMotion = realThemeEffectsEnabled,
            dynamicShadowElevationDp = if (realThemeEffectsEnabled) 13f else 6f,
            cardShadowElevationDp = if (realThemeEffectsEnabled) 9f else 4f,
            windowBlurRadiusPx = 0
        )
    }
}

/**
 * Dynamic dark-glass color ramp derived from the active user accent color.
 * Defaults to deep forest teal -> emerald green under the app's Default emerald palette,
 * and smoothly re-tints when the user switches to System (Material You) or Custom shades.
 */
@Immutable
data class LiquidGlassTokens(
    val accent: Color,
    val emeraldGlow: Color,
    val background: Color,
    val bgTop: Color,
    val bgMid: Color,
    val bgBottom: Color,
    val surface: Color,
    val surfaceMuted: Color,
    val surfaceRaised: Color,
    val outline: Color,
    val cardTopTint: Color,
    val cardBottomTint: Color,
    val chromeHighlightTint: Color,
    val orbPrimary: Color,
    val orbSecondary: Color,
    val orbTertiary: Color,
    val rimGlow: Color,
    val shadowTint: Color,
    val softContainer: Color,
    val onSoft: Color
)

fun resolveLiquidGlassTokens(baseAccent: Color): LiquidGlassTokens {
    val emeraldAnchor = Color(0xFF10B981)
    val tealAnchor = Color(0xFF0D9488)
    val mintAnchor = Color(0xFF34D399)
    val vibrantAccent = if (baseAccent.luminance() < 0.22f) {
        lerp(baseAccent, Color.White, 0.28f)
    } else {
        baseAccent
    }
    val rimGlow = lerp(vibrantAccent, emeraldAnchor, 0.36f)
    return LiquidGlassTokens(
        accent = vibrantAccent,
        emeraldGlow = emeraldAnchor,
        background = lerp(Color(0xFF051A18), vibrantAccent, 0.10f),
        bgTop = lerp(Color(0xFF041917), vibrantAccent, 0.08f),
        bgMid = lerp(Color(0xFF092F27), vibrantAccent, 0.16f),
        bgBottom = lerp(Color(0xFF0D4033), vibrantAccent, 0.22f),
        surface = lerp(Color(0xFF0A2421), vibrantAccent, 0.15f),
        surfaceMuted = lerp(Color(0xFF10302C), vibrantAccent, 0.20f),
        surfaceRaised = lerp(Color(0xFF153E38), vibrantAccent, 0.24f),
        outline = lerp(rimGlow, Color.White, 0.36f).copy(alpha = 0.34f),
        cardTopTint = lerp(Color(0xFF164A3E), vibrantAccent, 0.28f),
        cardBottomTint = lerp(Color(0xFF051816), vibrantAccent, 0.12f),
        chromeHighlightTint = lerp(Color(0xFF1B5749), vibrantAccent, 0.30f),
        orbPrimary = lerp(emeraldAnchor, vibrantAccent, 0.52f),
        orbSecondary = lerp(tealAnchor, vibrantAccent, 0.44f),
        orbTertiary = lerp(mintAnchor, vibrantAccent, 0.48f),
        rimGlow = rimGlow,
        shadowTint = lerp(Color(0xFF031412), vibrantAccent, 0.18f),
        softContainer = lerp(Color(0xFF0D2E28), vibrantAccent, 0.30f),
        onSoft = lerp(vibrantAccent, Color.White, 0.55f)
    )
}

/**
 * Applies each preset's reference surface palette overlay while keeping the user's chosen
 * accent colors (`mint`, `mintPressed`, `mintSoft`, `mintOnSoft`, `onAccent`).
 *
 * - [AppSurfaceTheme.DEFAULT]: returns [basePalette] untouched.
 * - [AppSurfaceTheme.FROSTED_GLASS]: misty airy white canvas in Light mode (smoky slate in Dark).
 * - [AppSurfaceTheme.LIQUID_GLASS]: deep forest teal -> emerald green by default, adapting to System/Custom palettes.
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

        AppSurfaceTheme.LIQUID_GLASS -> {
            val lg = resolveLiquidGlassTokens(basePalette.mint)
            val pressedAccent = lerp(lg.accent, Color.Black, 0.14f)
            val darkOnAccent = if (lg.accent.luminance() > 0.52f) {
                Color(0xFF051C19)
            } else {
                Color(0xFFF4FFFB)
            }

            basePalette.copy(
                isDark = true,
                background = lg.background,
                surface = lg.surface,
                surfaceMuted = lg.surfaceMuted,
                surfaceRaised = lg.surfaceRaised,
                outline = lg.outline,
                inkPrimary = Color(0xFFF1FBF8),
                inkSecondary = lerp(Color(0xFFC2DDD6), lg.accent, 0.12f),
                inkTertiary = lerp(Color(0xFF7EA39B), lg.accent, 0.10f),
                onAccent = darkOnAccent,
                mint = lg.accent,
                mintPressed = pressedAccent,
                mintSoft = lg.softContainer,
                mintOnSoft = lg.onSoft,
                scrubberTrack = lg.surfaceMuted,
                scrubberFill = lg.accent,
                scrubberThumbFill = Color(0xFFF1FBF8),
                scrubberThumbBorder = lg.rimGlow,
                bannerBg = lg.surfaceMuted,
                bannerText = Color(0xFFF1FBF8)
            )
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

    return remember(theme, realThemeEffectsEnabled, isPowerSaveMode, isReducedTransparency) {
        resolveSurfaceEffectPolicy(
            theme = theme,
            realThemeEffectsEnabled = realThemeEffectsEnabled,
            isPowerSaveMode = isPowerSaveMode,
            isReducedTransparency = isReducedTransparency,
            sdkInt = Build.VERSION.SDK_INT
        )
    }
}
