package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R

/**
 * Approved single primary typeface: Manrope (Normal..Bold, never 900/Black, never italic).
 */
val ManropeFamily = FontFamily(
    Font(R.font.manrope, FontWeight.Normal),
    Font(R.font.manrope, FontWeight.Medium),
    Font(R.font.manrope, FontWeight.SemiBold),
    Font(R.font.manrope, FontWeight.Bold)
)

/**
 * Approved numeric & telemetry monospace typeface: Geist Mono (used strictly for phone numbers,
 * dialpad digits, live call timers, recording timestamps, and slot badges).
 */
val GeistMonoFamily = FontFamily(
    Font(R.font.geist_mono, FontWeight.Normal),
    Font(R.font.geist_mono, FontWeight.Medium),
    Font(R.font.geist_mono, FontWeight.SemiBold)
)

/**
 * Named typography tokens locked strictly to the Tailwind type scale:
 * 12/16, 14/20, 16/24, 18/28, 20/28, 24/32, 30/36, 36/40, 48/48, 60/60.
 */
@Immutable
data class AppTextStyles(
    // Headings
    val heading1: TextStyle = TextStyle(fontFamily = ManropeFamily, fontWeight = FontWeight.SemiBold, fontSize = 60.sp, lineHeight = 60.sp, letterSpacing = (-0.5).sp),
    val heading2: TextStyle = TextStyle(fontFamily = ManropeFamily, fontWeight = FontWeight.SemiBold, fontSize = 48.sp, lineHeight = 48.sp, letterSpacing = (-0.4).sp),
    val heading3: TextStyle = TextStyle(fontFamily = ManropeFamily, fontWeight = FontWeight.SemiBold, fontSize = 36.sp, lineHeight = 40.sp, letterSpacing = (-0.3).sp),
    val heading4: TextStyle = TextStyle(fontFamily = ManropeFamily, fontWeight = FontWeight.SemiBold, fontSize = 30.sp, lineHeight = 36.sp, letterSpacing = (-0.25).sp),
    val heading5: TextStyle = TextStyle(fontFamily = ManropeFamily, fontWeight = FontWeight.SemiBold, fontSize = 24.sp, lineHeight = 32.sp, letterSpacing = (-0.2).sp),
    val heading6: TextStyle = TextStyle(fontFamily = ManropeFamily, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 28.sp),
    // Titles
    val title1: TextStyle = TextStyle(fontFamily = ManropeFamily, fontWeight = FontWeight.Medium, fontSize = 20.sp, lineHeight = 28.sp),
    val title2: TextStyle = TextStyle(fontFamily = ManropeFamily, fontWeight = FontWeight.Medium, fontSize = 18.sp, lineHeight = 28.sp),
    val title3: TextStyle = TextStyle(fontFamily = ManropeFamily, fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 24.sp),
    val title4: TextStyle = TextStyle(fontFamily = ManropeFamily, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),
    val title5: TextStyle = TextStyle(fontFamily = ManropeFamily, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
    // Body
    val body1: TextStyle = TextStyle(fontFamily = ManropeFamily, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 24.sp),
    val body2: TextStyle = TextStyle(fontFamily = ManropeFamily, fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 24.sp),
    val body3: TextStyle = TextStyle(fontFamily = ManropeFamily, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp),
    val body4: TextStyle = TextStyle(fontFamily = ManropeFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    val body5: TextStyle = TextStyle(fontFamily = ManropeFamily, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),
    val body6: TextStyle = TextStyle(fontFamily = ManropeFamily, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    // Buttons
    val buttonLg: TextStyle = TextStyle(fontFamily = ManropeFamily, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 28.sp),
    val buttonMd: TextStyle = TextStyle(fontFamily = ManropeFamily, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 24.sp),
    val buttonSm: TextStyle = TextStyle(fontFamily = ManropeFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    val buttonXsm: TextStyle = TextStyle(fontFamily = ManropeFamily, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 16.sp),
    // Captions
    val caption1: TextStyle = TextStyle(fontFamily = ManropeFamily, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),
    val caption2: TextStyle = TextStyle(fontFamily = ManropeFamily, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    val caption3: TextStyle = TextStyle(fontFamily = ManropeFamily, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 16.sp),
    val caption4: TextStyle = TextStyle(fontFamily = ManropeFamily, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
    val caption5: TextStyle = TextStyle(fontFamily = ManropeFamily, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp),
    // Geist Mono Numeric Styles (strictly on the same Tailwind scale steps)
    val monoDialKey: TextStyle = TextStyle(fontFamily = GeistMonoFamily, fontWeight = FontWeight.Medium, fontSize = 30.sp, lineHeight = 36.sp, fontFeatureSettings = "tnum"),
    val monoHeading: TextStyle = TextStyle(fontFamily = GeistMonoFamily, fontWeight = FontWeight.SemiBold, fontSize = 24.sp, lineHeight = 32.sp, fontFeatureSettings = "tnum"),
    val monoTitle: TextStyle = TextStyle(fontFamily = GeistMonoFamily, fontWeight = FontWeight.Medium, fontSize = 18.sp, lineHeight = 28.sp, fontFeatureSettings = "tnum"),
    val monoBody: TextStyle = TextStyle(fontFamily = GeistMonoFamily, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp, fontFeatureSettings = "tnum"),
    val monoBodySm: TextStyle = TextStyle(fontFamily = GeistMonoFamily, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp, fontFeatureSettings = "tnum"),
    val monoCaption: TextStyle = TextStyle(fontFamily = GeistMonoFamily, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp, fontFeatureSettings = "tnum")
)

val DefaultAppTextStyles = AppTextStyles()

val LocalAppTextStyles = staticCompositionLocalOf { DefaultAppTextStyles }

val AppTypography = Typography(
    displayLarge = DefaultAppTextStyles.heading1,
    displayMedium = DefaultAppTextStyles.heading2,
    displaySmall = DefaultAppTextStyles.heading4,
    headlineLarge = DefaultAppTextStyles.heading3,
    headlineMedium = DefaultAppTextStyles.heading5,
    headlineSmall = DefaultAppTextStyles.heading6,
    titleLarge = DefaultAppTextStyles.heading6,
    titleMedium = DefaultAppTextStyles.title3,
    titleSmall = DefaultAppTextStyles.title4,
    bodyLarge = DefaultAppTextStyles.body3,
    bodyMedium = DefaultAppTextStyles.body6,
    bodySmall = DefaultAppTextStyles.caption5,
    labelLarge = DefaultAppTextStyles.buttonSm,
    labelMedium = DefaultAppTextStyles.caption4,
    labelSmall = DefaultAppTextStyles.caption3
)
