package com.clros.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

val LocalAppColorSource = staticCompositionLocalOf { AppColorSource.DEFAULT }

/**
 * User-selectable theme mode persisted in Settings (Light, Dark, or follow System).
 */
enum class AppThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

/**
 * Process-wide reactive holder for [AppThemeMode], [AppColorSource], and [AppCustomColorShade]
 * so MainActivity and CallActivity update immediately when the user changes theme in Settings.
 */
object ThemePreferenceController {
    private val _themeMode = MutableStateFlow(AppThemeMode.SYSTEM)
    val themeMode: StateFlow<AppThemeMode> = _themeMode.asStateFlow()

    private val _colorSource = MutableStateFlow(AppColorSource.DEFAULT)
    val colorSource: StateFlow<AppColorSource> = _colorSource.asStateFlow()

    private val _customColorShade = MutableStateFlow(AppCustomColorShade.OCEAN)
    val customColorShade: StateFlow<AppCustomColorShade> = _customColorShade.asStateFlow()

    private val _surfaceTheme = MutableStateFlow(AppSurfaceTheme.DEFAULT)
    val surfaceTheme: StateFlow<AppSurfaceTheme> = _surfaceTheme.asStateFlow()

    private val _realThemeEffectsEnabled = MutableStateFlow(false)
    val realThemeEffectsEnabled: StateFlow<Boolean> = _realThemeEffectsEnabled.asStateFlow()

    fun setThemeMode(mode: AppThemeMode) {
        _themeMode.value = mode
    }

    fun setColorSource(source: AppColorSource) {
        _colorSource.value = source
    }

    fun setCustomColorShade(shade: AppCustomColorShade) {
        _customColorShade.value = shade
    }

    fun setSurfaceTheme(theme: AppSurfaceTheme) {
        _surfaceTheme.value = theme
    }

    fun setRealThemeEffectsEnabled(enabled: Boolean) {
        _realThemeEffectsEnabled.value = enabled
    }
}

@Composable
fun resolveDarkTheme(mode: AppThemeMode): Boolean {
    val systemDark = isSystemInDarkTheme()
    return when (mode) {
        AppThemeMode.SYSTEM -> if (com.clros.util.DeviceCapabilities.supportsSystemDarkTheme()) systemDark else false
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }
}

private fun buildLightMaterialScheme(c: AppColorPalette) = lightColorScheme(
    primary = c.mint,
    onPrimary = c.onAccent,
    primaryContainer = c.mintSoft,
    onPrimaryContainer = c.mintOnSoft,
    secondary = c.mintOnSoft,
    onSecondary = c.onAccent,
    secondaryContainer = c.surfaceMuted,
    onSecondaryContainer = c.inkPrimary,
    tertiary = c.surfaceRaised,
    onTertiary = c.inkPrimary,
    background = c.background,
    onBackground = c.inkPrimary,
    surface = c.surface,
    onSurface = c.inkPrimary,
    surfaceVariant = c.surfaceMuted,
    onSurfaceVariant = c.inkSecondary,
    outline = c.outline,
    outlineVariant = c.outline,
    error = c.destructive,
    onError = c.onAccent,
    errorContainer = c.destructiveSoft,
    onErrorContainer = c.destructive
)

private fun buildDarkMaterialScheme(c: AppColorPalette) = darkColorScheme(
    primary = c.mint,
    onPrimary = c.onAccent,
    primaryContainer = c.mintSoft,
    onPrimaryContainer = c.mintOnSoft,
    secondary = c.mintOnSoft,
    onSecondary = c.background,
    secondaryContainer = c.surfaceMuted,
    onSecondaryContainer = c.inkPrimary,
    tertiary = c.surfaceRaised,
    onTertiary = c.inkPrimary,
    background = c.background,
    onBackground = c.inkPrimary,
    surface = c.surface,
    onSurface = c.inkPrimary,
    surfaceVariant = c.surfaceMuted,
    onSurfaceVariant = c.inkSecondary,
    outline = c.outline,
    outlineVariant = c.outline,
    error = c.destructive,
    onError = c.onAccent,
    errorContainer = c.destructiveSoft,
    onErrorContainer = c.destructive
)

@Composable
fun CLrosSipTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    colorSource: AppColorSource = AppColorSource.DEFAULT,
    customColorShade: AppCustomColorShade = AppCustomColorShade.OCEAN,
    surfaceTheme: AppSurfaceTheme? = null,
    realThemeEffectsEnabled: Boolean? = null,
    content: @Composable () -> Unit
) {
    val activeSurfaceTheme by ThemePreferenceController.surfaceTheme.collectAsState()
    val activeRealEffects by ThemePreferenceController.realThemeEffectsEnabled.collectAsState()
    val resolvedSurfaceTheme = surfaceTheme ?: activeSurfaceTheme
    val resolvedRealEffects = realThemeEffectsEnabled ?: activeRealEffects
    val surfaceEffectPolicy = rememberSurfaceEffectPolicy(
        theme = resolvedSurfaceTheme,
        realThemeEffectsEnabled = resolvedRealEffects
    )
    val useSystemDynamic = colorSource == AppColorSource.SYSTEM && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val context = LocalContext.current
    val (rawScheme, rawPalette) = when {
        useSystemDynamic -> {
            val dynamicScheme = if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            dynamicScheme to buildDynamicAppColors(dynamicScheme, darkTheme)
        }
        colorSource == AppColorSource.CUSTOM -> {
            val customPalette = buildCustomAppColors(customColorShade, darkTheme)
            val scheme = if (darkTheme) buildDarkMaterialScheme(customPalette) else buildLightMaterialScheme(customPalette)
            scheme to customPalette
        }
        else -> {
            val defaultPalette = if (darkTheme) DarkAppColors else LightAppColors
            val scheme = if (darkTheme) buildDarkMaterialScheme(defaultPalette) else buildLightMaterialScheme(defaultPalette)
            scheme to defaultPalette
        }
    }
    val palette = resolveSurfacePaletteOverlay(rawPalette, resolvedSurfaceTheme)
    val colorScheme = if (resolvedSurfaceTheme == AppSurfaceTheme.DEFAULT) {
        rawScheme
    } else if (palette.isDark) {
        buildDarkMaterialScheme(palette)
    } else {
        buildLightMaterialScheme(palette)
    }
    val surfaceRadii = resolveSurfaceThemeRadii(resolvedSurfaceTheme)
    val displayMetrics = rememberAppDisplayMetrics()

    CompositionLocalProvider(
        LocalAppColors provides palette,
        LocalAppColorSource provides colorSource,
        LocalAppSurfaceTheme provides resolvedSurfaceTheme,
        LocalRealThemeEffects provides resolvedRealEffects,
        LocalSurfaceEffectPolicy provides surfaceEffectPolicy,
        LocalSurfaceThemeRadii provides surfaceRadii,
        LocalAppTextStyles provides DefaultAppTextStyles,
        LocalAppDisplayMetrics provides displayMetrics
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            content = content
        )
    }
}
