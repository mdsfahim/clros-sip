package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * User-selectable theme mode persisted in Settings (Light, Dark, or follow System).
 */
enum class AppThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

/**
 * Process-wide reactive holder for [AppThemeMode] so MainActivity and CallActivity
 * update immediately when the user changes theme in Settings.
 */
object ThemePreferenceController {
    private val _themeMode = MutableStateFlow(AppThemeMode.SYSTEM)
    val themeMode: StateFlow<AppThemeMode> = _themeMode.asStateFlow()

    fun setThemeMode(mode: AppThemeMode) {
        _themeMode.value = mode
    }
}

@Composable
fun resolveDarkTheme(mode: AppThemeMode): Boolean {
    val systemDark = isSystemInDarkTheme()
    return when (mode) {
        AppThemeMode.SYSTEM -> systemDark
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
    onPrimary = c.background,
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
    content: @Composable () -> Unit
) {
    val palette = if (darkTheme) DarkAppColors else LightAppColors
    val colorScheme = if (darkTheme) buildDarkMaterialScheme(palette) else buildLightMaterialScheme(palette)
    val displayMetrics = rememberAppDisplayMetrics()

    CompositionLocalProvider(
        LocalAppColors provides palette,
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
