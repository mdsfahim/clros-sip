package com.clros

import com.clros.ui.theme.AppSurfaceTheme
import com.clros.ui.theme.DarkAppColors
import com.clros.ui.theme.LightAppColors
import com.clros.ui.theme.SurfaceFallbackReason
import com.clros.ui.theme.resolveSurfaceEffectPolicy
import com.clros.ui.theme.resolveSurfacePaletteOverlay
import com.clros.ui.theme.resolveSurfaceThemeRadii
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SurfaceThemePolicyTest {

    @Test
    fun defaultThemeRemainsFlatOpaqueAndUntouched() {
        val policy = resolveSurfaceEffectPolicy(
            theme = AppSurfaceTheme.DEFAULT,
            realThemeEffectsEnabled = false,
            isPowerSaveMode = false,
            isReducedTransparency = false,
            sdkInt = 34
        )
        assertEquals(1f, policy.chromeOpacity, 0.0001f)
        assertEquals(1f, policy.cardOpacity, 0.0001f)
        assertEquals(0f, policy.blurRadiusDp, 0.0001f)
        assertEquals(0, policy.windowBlurRadiusPx)
        assertFalse(policy.useSpecularRim)
        assertFalse(policy.useClayDepth)
        assertFalse(policy.useLiveShader)
        assertFalse(policy.useAmbientMotion)
        assertFalse(policy.isFallbackActive)
        assertEquals(LightAppColors, resolveSurfacePaletteOverlay(LightAppColors, AppSurfaceTheme.DEFAULT))
        assertEquals(DarkAppColors, resolveSurfacePaletteOverlay(DarkAppColors, AppSurfaceTheme.DEFAULT))
    }

    @Test
    fun frostedGlassNormalOnAndroid12PlusUsesBalancedTranslucencyAndBlur() {
        val policy = resolveSurfaceEffectPolicy(
            theme = AppSurfaceTheme.FROSTED_GLASS,
            realThemeEffectsEnabled = false,
            isPowerSaveMode = false,
            isReducedTransparency = false,
            sdkInt = 31
        )
        assertTrue(policy.chromeOpacity in 0.75f..0.85f)
        assertTrue(policy.cardOpacity in 0.70f..0.82f)
        assertTrue(policy.blurRadiusDp > 0f)
        assertTrue(policy.windowBlurRadiusPx > 0)
        assertFalse(policy.useAmbientMotion)
        assertFalse(policy.isFallbackActive)
    }

    @Test
    fun frostedGlassDropsBlurAndRaisesOpacityUnderBatterySaver() {
        val policy = resolveSurfaceEffectPolicy(
            theme = AppSurfaceTheme.FROSTED_GLASS,
            realThemeEffectsEnabled = false,
            isPowerSaveMode = true,
            isReducedTransparency = false,
            sdkInt = 34
        )
        assertTrue(policy.isFallbackActive)
        assertTrue(SurfaceFallbackReason.BATTERY_SAVER in policy.fallbackReasons)
        assertEquals(0f, policy.blurRadiusDp, 0.0001f)
        assertEquals(0, policy.windowBlurRadiusPx)
        assertTrue(policy.chromeOpacity >= 0.95f)
        assertTrue(policy.cardOpacity >= 0.95f)
    }

    @Test
    fun liquidGlassDropsBlurAndRaisesOpacityUnderReducedTransparency() {
        val policy = resolveSurfaceEffectPolicy(
            theme = AppSurfaceTheme.LIQUID_GLASS,
            realThemeEffectsEnabled = false,
            isPowerSaveMode = false,
            isReducedTransparency = true,
            sdkInt = 34
        )
        assertTrue(policy.isFallbackActive)
        assertTrue(SurfaceFallbackReason.REDUCED_TRANSPARENCY in policy.fallbackReasons)
        assertEquals(0f, policy.blurRadiusDp, 0.0001f)
        assertEquals(0, policy.windowBlurRadiusPx)
        assertTrue(policy.chromeOpacity >= 0.95f)
        assertTrue(policy.cardOpacity >= 0.95f)
        assertTrue(policy.useSpecularRim)
        assertFalse(policy.useLiveShader)
        assertFalse(policy.useAnimatedGradient)
    }

    @Test
    fun liquidGlassDropsBlurAndRaisesOpacityPreAndroid12() {
        val policy = resolveSurfaceEffectPolicy(
            theme = AppSurfaceTheme.LIQUID_GLASS,
            realThemeEffectsEnabled = false,
            isPowerSaveMode = false,
            isReducedTransparency = false,
            sdkInt = 30
        )
        assertTrue(policy.isFallbackActive)
        assertTrue(SurfaceFallbackReason.PRE_ANDROID_12 in policy.fallbackReasons)
        assertEquals(0f, policy.blurRadiusDp, 0.0001f)
        assertEquals(0, policy.windowBlurRadiusPx)
        assertTrue(policy.chromeOpacity >= 0.95f)
        assertTrue(policy.cardOpacity >= 0.95f)
        assertTrue(policy.useSpecularRim)
    }

    @Test
    fun liquidGlassRealEffectsEnablesAgslAndAmbientMotionOnAndroid13Plus() {
        val policy = resolveSurfaceEffectPolicy(
            theme = AppSurfaceTheme.LIQUID_GLASS,
            realThemeEffectsEnabled = true,
            isPowerSaveMode = true,
            isReducedTransparency = true,
            sdkInt = 33
        )
        assertFalse(policy.isFallbackActive)
        assertTrue(policy.useLiveShader)
        assertFalse(policy.useAnimatedGradient)
        assertTrue(policy.useAmbientMotion)
        assertTrue(policy.windowBlurRadiusPx > 0)
        assertTrue(policy.blurRadiusDp > 0f)
    }

    @Test
    fun liquidGlassRealEffectsUsesAnimatedGradientFallbackPreAndroid13() {
        val policy = resolveSurfaceEffectPolicy(
            theme = AppSurfaceTheme.LIQUID_GLASS,
            realThemeEffectsEnabled = true,
            isPowerSaveMode = false,
            isReducedTransparency = false,
            sdkInt = 30
        )
        assertFalse(policy.useLiveShader)
        assertTrue(policy.useAnimatedGradient)
        assertTrue(policy.useAmbientMotion)
        assertEquals(0f, policy.blurRadiusDp, 0.0001f)
        assertEquals(0, policy.windowBlurRadiusPx)
    }

    @Test
    fun clayUsesDepthWithoutBlurAndThickestCornerRadii() {
        val staticClay = resolveSurfaceEffectPolicy(
            theme = AppSurfaceTheme.CLAY,
            realThemeEffectsEnabled = false,
            isPowerSaveMode = true,
            isReducedTransparency = false,
            sdkInt = 30
        )
        assertEquals(1f, staticClay.chromeOpacity, 0.0001f)
        assertEquals(1f, staticClay.cardOpacity, 0.0001f)
        assertEquals(0f, staticClay.blurRadiusDp, 0.0001f)
        assertTrue(staticClay.useClayDepth)
        assertFalse(staticClay.isFallbackActive)
        assertEquals(0, staticClay.windowBlurRadiusPx)

        val realClay = resolveSurfaceEffectPolicy(
            theme = AppSurfaceTheme.CLAY,
            realThemeEffectsEnabled = true,
            isPowerSaveMode = false,
            isReducedTransparency = false,
            sdkInt = 34
        )
        assertTrue(realClay.dynamicShadowElevationDp > staticClay.dynamicShadowElevationDp)
        assertTrue(realClay.cardShadowElevationDp > staticClay.cardShadowElevationDp)

        val defaultRadii = resolveSurfaceThemeRadii(AppSurfaceTheme.DEFAULT)
        val clayRadii = resolveSurfaceThemeRadii(AppSurfaceTheme.CLAY)
        assertTrue(clayRadii.card > defaultRadii.card)
        assertTrue(clayRadii.row > defaultRadii.row)
    }

    @Test
    fun paletteOverlayPreservesUserAccentAndAdaptsLiquidGlassFromForestTeal() {
        val frostedLight = resolveSurfacePaletteOverlay(LightAppColors, AppSurfaceTheme.FROSTED_GLASS)
        assertFalse(frostedLight.isDark)
        assertEquals(LightAppColors.mint, frostedLight.mint)

        val frostedDark = resolveSurfacePaletteOverlay(DarkAppColors, AppSurfaceTheme.FROSTED_GLASS)
        assertTrue(frostedDark.isDark)
        assertEquals(DarkAppColors.mint, frostedDark.mint)

        val liquidDefault = resolveSurfacePaletteOverlay(LightAppColors, AppSurfaceTheme.LIQUID_GLASS)
        assertTrue(liquidDefault.isDark)
        assertTrue(liquidDefault.background.green > liquidDefault.background.red)

        val oceanBase = com.clros.ui.theme.buildCustomAppColors(com.clros.ui.theme.AppCustomColorShade.OCEAN, darkTheme = false)
        val liquidOcean = resolveSurfacePaletteOverlay(oceanBase, AppSurfaceTheme.LIQUID_GLASS)
        assertTrue(liquidOcean.isDark)
        assertTrue(liquidOcean.background != liquidDefault.background)
        assertTrue(liquidOcean.background.blue > liquidDefault.background.blue)

        val clayLight = resolveSurfacePaletteOverlay(LightAppColors, AppSurfaceTheme.CLAY)
        assertFalse(clayLight.isDark)
        assertEquals(LightAppColors.mint, clayLight.mint)
    }
}
