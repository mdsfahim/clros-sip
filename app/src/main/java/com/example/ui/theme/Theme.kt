package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color

private val ColorOsMintScheme = lightColorScheme(
    primary = BrandMint,
    onPrimary = Color.White,
    primaryContainer = BrandMintSoft,
    onPrimaryContainer = BrandMintOnSoft,
    secondary = Color(0xFF1E9E6B),
    onSecondary = Color.White,
    secondaryContainer = SurfacePillNeutral,
    onSecondaryContainer = InkPrimary,
    tertiary = ActiveCallBrownMid,
    onTertiary = Color.White,
    background = SurfaceLight,
    onBackground = InkPrimary,
    surface = SurfaceWhite,
    onSurface = InkPrimary,
    surfaceVariant = SurfaceMuted,
    onSurfaceVariant = InkSecondary,
    outline = SurfaceDivider,
    outlineVariant = Color(0xFFD8D8DC),
    error = CallHangupRed,
    onError = Color.White,
    errorContainer = StatusRedBg,
    onErrorContainer = CallHangupRed
)

@Composable
fun CLrosSipTheme(
    content: @Composable () -> Unit
) {
    val displayMetrics = rememberAppDisplayMetrics()
    CompositionLocalProvider(LocalAppDisplayMetrics provides displayMetrics) {
        MaterialTheme(
            colorScheme = ColorOsMintScheme,
            typography = AppTypography,
            content = content
        )
    }
}
