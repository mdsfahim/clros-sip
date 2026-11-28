package com.example.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/**
 * Semantic light & dark color palette adhering to CLros Sip's flat, non-pure-black / non-pure-white
 * surface architecture with signature mint accents.
 *
 * - Light mode uses warm off-white surfaces (#F6F7F6 / #FCFCFB / #ECEEED) — never pure #FFFFFF.
 * - Dark mode strictly uses flat charcoal tokens (#181818 / #1F1F1F / #272727 / #313131) — never pure #000000.
 * - Zero background gradients anywhere.
 */
@Immutable
data class AppColorPalette(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceMuted: Color,
    val surfaceRaised: Color,
    val outline: Color,
    val inkPrimary: Color,
    val inkSecondary: Color,
    val inkTertiary: Color,
    val onAccent: Color,
    val mint: Color,
    val mintPressed: Color,
    val mintSoft: Color,
    val mintOnSoft: Color,
    val destructive: Color,
    val destructiveSoft: Color,
    val warning: Color,
    val warningSoft: Color,
    val partialGreen: Color,
    val partialGreenSoft: Color,
    val partialGreenOnSoft: Color,
    val favoriteGold: Color,
    val scrubberTrack: Color,
    val scrubberFill: Color,
    val scrubberThumbFill: Color,
    val scrubberThumbBorder: Color,
    val bannerBg: Color,
    val bannerText: Color
)

val LightAppColors = AppColorPalette(
    isDark = false,
    background = Color(0xFFF6F7F6),
    surface = Color(0xFFFCFCFB),
    surfaceMuted = Color(0xFFECEEED),
    surfaceRaised = Color(0xFFE3E7E5),
    outline = Color(0xFFDCE1DF),
    inkPrimary = Color(0xFF181A19),
    inkSecondary = Color(0xFF5E6461),
    inkTertiary = Color(0xFF858B88),
    onAccent = Color(0xFFF8FAF9),
    mint = Color(0xFF25D38A),
    mintPressed = Color(0xFF1EB877),
    mintSoft = Color(0xFFE4F6EE),
    mintOnSoft = Color(0xFF157A4E),
    destructive = Color(0xFFE54835),
    destructiveSoft = Color(0xFFFCEAE7),
    warning = Color(0xFFD97706),
    warningSoft = Color(0xFFFEF3DC),
    partialGreen = Color(0xFF84CC16),
    partialGreenSoft = Color(0xFFEEF7D6),
    partialGreenOnSoft = Color(0xFF4D7C0F),
    favoriteGold = Color(0xFFE9B939),
    scrubberTrack = Color(0xFFD8DEDC),
    scrubberFill = Color(0xFF2F3532),
    scrubberThumbFill = Color(0xFFFCFCFB),
    scrubberThumbBorder = Color(0xFF3A403D),
    bannerBg = Color(0xFF272727),
    bannerText = Color(0xFFECEEEB)
)

val DarkAppColors = AppColorPalette(
    isDark = true,
    background = Color(0xFF181818),
    surface = Color(0xFF1F1F1F),
    surfaceMuted = Color(0xFF272727),
    surfaceRaised = Color(0xFF313131),
    outline = Color(0xFF313131),
    inkPrimary = Color(0xFFECEEEB),
    inkSecondary = Color(0xFFA5ABA8),
    inkTertiary = Color(0xFF7B817E),
    onAccent = Color(0xFFF4F7F5),
    mint = Color(0xFF2CE094),
    mintPressed = Color(0xFF21C47F),
    mintSoft = Color(0xFF1A3127),
    mintOnSoft = Color(0xFF6AEBB3),
    destructive = Color(0xFFF06452),
    destructiveSoft = Color(0xFF331D1B),
    warning = Color(0xFFF59E0B),
    warningSoft = Color(0xFF332815),
    partialGreen = Color(0xFFA3E635),
    partialGreenSoft = Color(0xFF283217),
    partialGreenOnSoft = Color(0xFFBEF264),
    favoriteGold = Color(0xFFF2C94C),
    scrubberTrack = Color(0xFF313131),
    scrubberFill = Color(0xFF2CE094),
    scrubberThumbFill = Color(0xFF1F1F1F),
    scrubberThumbBorder = Color(0xFFECEEEB),
    bannerBg = Color(0xFF272727),
    bannerText = Color(0xFFECEEEB)
)

val LocalAppColors = staticCompositionLocalOf { LightAppColors }

/**
 * Derives a Material You [AppColorPalette] from an Android 12+ dynamic [ColorScheme].
 * Replaces the default emerald accent tokens (`mint`, `mintPressed`, `mintSoft`, `mintOnSoft`)
 * and harmonizes surface layers with the system wallpaper palette while preserving unmistakable
 * telephony status colors (destructive red, hold/warning amber, partial green, favorite gold).
 */
fun buildDynamicAppColors(scheme: ColorScheme, darkTheme: Boolean): AppColorPalette {
    val base = if (darkTheme) DarkAppColors else LightAppColors
    val pressedAccent = if (darkTheme) {
        lerp(scheme.primary, Color.Black, 0.14f)
    } else {
        lerp(scheme.primary, Color.Black, 0.12f)
    }
    return base.copy(
        isDark = darkTheme,
        background = scheme.surface,
        surface = if (darkTheme) scheme.surfaceContainerLow else scheme.surfaceContainerLowest,
        surfaceMuted = if (darkTheme) scheme.surfaceContainer else scheme.surfaceContainerLow,
        surfaceRaised = if (darkTheme) scheme.surfaceContainerHigh else scheme.surfaceContainerHigh,
        outline = scheme.outlineVariant,
        inkPrimary = scheme.onSurface,
        inkSecondary = scheme.onSurfaceVariant,
        inkTertiary = scheme.outline,
        onAccent = scheme.onPrimary,
        mint = scheme.primary,
        mintPressed = pressedAccent,
        mintSoft = scheme.primaryContainer,
        mintOnSoft = scheme.onPrimaryContainer,
        scrubberTrack = scheme.surfaceContainerHighest,
        scrubberFill = scheme.primary,
        scrubberThumbFill = if (darkTheme) scheme.surfaceContainerLow else scheme.surfaceContainerLowest,
        scrubberThumbBorder = scheme.onSurface
    )
}

/**
 * Selects where the app derives its primary accent color palette:
 * - [DEFAULT]: CLros Phone's signature emerald green palette.
 * - [SYSTEM]: Android 12+ Material You dynamic wallpaper colors.
 * - [CUSTOM]: One of 8 curated high-contrast color shades.
 */
enum class AppColorSource(val label: String) {
    DEFAULT("Default"),
    SYSTEM("System"),
    CUSTOM("Custom")
}

/**
 * Eight curated, Light- and Dark-calibrated accent color shades for Custom theme mode.
 */
enum class AppCustomColorShade(
    val label: String,
    val lightPrimary: Color,
    val lightPressed: Color,
    val lightSoft: Color,
    val lightOnSoft: Color,
    val lightOnAccent: Color,
    val darkPrimary: Color,
    val darkPressed: Color,
    val darkSoft: Color,
    val darkOnSoft: Color,
    val darkOnAccent: Color
) {
    TEAL(
        label = "Teal",
        lightPrimary = Color(0xFF0D9488),
        lightPressed = Color(0xFF0F766E),
        lightSoft = Color(0xFFCCFBF1),
        lightOnSoft = Color(0xFF115E59),
        lightOnAccent = Color(0xFFF8FAFC),
        darkPrimary = Color(0xFF2DD4BF),
        darkPressed = Color(0xFF14B8A6),
        darkSoft = Color(0xFF132F2D),
        darkOnSoft = Color(0xFF5EEAD4),
        darkOnAccent = Color(0xFF0B1F1E)
    ),
    OCEAN(
        label = "Ocean",
        lightPrimary = Color(0xFF2563EB),
        lightPressed = Color(0xFF1D4ED8),
        lightSoft = Color(0xFFDBEAFE),
        lightOnSoft = Color(0xFF1E40AF),
        lightOnAccent = Color(0xFFF8FAFC),
        darkPrimary = Color(0xFF60A5FA),
        darkPressed = Color(0xFF3B82F6),
        darkSoft = Color(0xFF17253B),
        darkOnSoft = Color(0xFF93C5FD),
        darkOnAccent = Color(0xFF0E1A2B)
    ),
    INDIGO(
        label = "Indigo",
        lightPrimary = Color(0xFF4F46E5),
        lightPressed = Color(0xFF4338CA),
        lightSoft = Color(0xFFE0E7FF),
        lightOnSoft = Color(0xFF3730A3),
        lightOnAccent = Color(0xFFF8FAFC),
        darkPrimary = Color(0xFF818CF8),
        darkPressed = Color(0xFF6366F1),
        darkSoft = Color(0xFF1E1E3A),
        darkOnSoft = Color(0xFFA5B4FC),
        darkOnAccent = Color(0xFF131329)
    ),
    VIOLET(
        label = "Violet",
        lightPrimary = Color(0xFF7C3AED),
        lightPressed = Color(0xFF6D28D9),
        lightSoft = Color(0xFFEDE9FE),
        lightOnSoft = Color(0xFF5B21B6),
        lightOnAccent = Color(0xFFFAF8FF),
        darkPrimary = Color(0xFFA78BFA),
        darkPressed = Color(0xFF8B5CF6),
        darkSoft = Color(0xFF281D3B),
        darkOnSoft = Color(0xFFC4B5FD),
        darkOnAccent = Color(0xFF1A112A)
    ),
    ROSE(
        label = "Rose",
        lightPrimary = Color(0xFFE11D48),
        lightPressed = Color(0xFFBE123C),
        lightSoft = Color(0xFFFFE4E6),
        lightOnSoft = Color(0xFF9F1239),
        lightOnAccent = Color(0xFFFFF8F9),
        darkPrimary = Color(0xFFFB7185),
        darkPressed = Color(0xFFF43F5E),
        darkSoft = Color(0xFF361B23),
        darkOnSoft = Color(0xFFFDA4AF),
        darkOnAccent = Color(0xFF291018)
    ),
    TANGERINE(
        label = "Tangerine",
        lightPrimary = Color(0xFFEA580C),
        lightPressed = Color(0xFFC2410C),
        lightSoft = Color(0xFFFFEDD5),
        lightOnSoft = Color(0xFF9A3412),
        lightOnAccent = Color(0xFFFFFAF5),
        darkPrimary = Color(0xFFFB923C),
        darkPressed = Color(0xFFF97316),
        darkSoft = Color(0xFF352115),
        darkOnSoft = Color(0xFFFDBA74),
        darkOnAccent = Color(0xFF29170B)
    ),
    AMBER(
        label = "Amber",
        lightPrimary = Color(0xFFD97706),
        lightPressed = Color(0xFFB45309),
        lightSoft = Color(0xFFFEF3C7),
        lightOnSoft = Color(0xFF92400E),
        lightOnAccent = Color(0xFFFFFCF5),
        darkPrimary = Color(0xFFFBBF24),
        darkPressed = Color(0xFFF59E0B),
        darkSoft = Color(0xFF332813),
        darkOnSoft = Color(0xFFFDE68A),
        darkOnAccent = Color(0xFF261C09)
    ),
    SLATE(
        label = "Slate",
        lightPrimary = Color(0xFF475569),
        lightPressed = Color(0xFF334155),
        lightSoft = Color(0xFFE2E8F0),
        lightOnSoft = Color(0xFF1E293B),
        lightOnAccent = Color(0xFFF8FAFC),
        darkPrimary = Color(0xFF94A3B8),
        darkPressed = Color(0xFF64748B),
        darkSoft = Color(0xFF232A34),
        darkOnSoft = Color(0xFFCBD5E1),
        darkOnAccent = Color(0xFF141921)
    );

    companion object {
        fun fromNameOrDefault(raw: String?): AppCustomColorShade {
            if (raw.isNullOrBlank()) return OCEAN
            return entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: OCEAN
        }
    }
}

/**
 * Builds an [AppColorPalette] tinted with the selected [AppCustomColorShade] while keeping
 * flat off-white / charcoal surfaces and unmistakable telephony safety status colors intact.
 */
fun buildCustomAppColors(shade: AppCustomColorShade, darkTheme: Boolean): AppColorPalette {
    val base = if (darkTheme) DarkAppColors else LightAppColors
    return if (darkTheme) {
        base.copy(
            onAccent = shade.darkOnAccent,
            mint = shade.darkPrimary,
            mintPressed = shade.darkPressed,
            mintSoft = shade.darkSoft,
            mintOnSoft = shade.darkOnSoft,
            scrubberFill = shade.darkPrimary
        )
    } else {
        base.copy(
            onAccent = shade.lightOnAccent,
            mint = shade.lightPrimary,
            mintPressed = shade.lightPressed,
            mintSoft = shade.lightSoft,
            mintOnSoft = shade.lightOnSoft,
            scrubberFill = shade.lightPrimary
        )
    }
}

// Flat dark call screen tokens strictly from the approved non-pure-black palette
val ActiveCallBaseBg = Color(0xFF181818)
val ActiveCallCardBg = Color(0xFF1F1F1F)
val ActiveCallTileBg = Color(0xFF272727)
val ActiveCallTileRaised = Color(0xFF313131)
val ActiveCallOutline = Color(0xFF313131)
val ActiveCallInkPrimary = Color(0xFFECEEEB)
val ActiveCallInkSecondary = Color(0xFFA5ABA8)
val ActiveCallInkTertiary = Color(0xFF7B817E)

// Semantic call states & signal quality tiers
val ActiveCallMuteRed = Color(0xFFE54835)
val ActiveCallMuteRedSoft = Color(0xFF331D1B)
val ActiveCallHoldAmber = Color(0xFFF59E0B)
val ActiveCallHoldAmberSoft = Color(0xFF332815)
val ActiveCallMint = Color(0xFF2CE094)
val ActiveCallMintSoft = Color(0xFF1A3127)
val SignalExcellentGreen = Color(0xFF2CE094)
val SignalGoodMint = Color(0xFF5CE8AC)
val SignalFairAmber = Color(0xFFF59E0B)
val SignalPoorRed = Color(0xFFF06452)

// Floating call pill
val FloatingCallPillBg = Color(0xFF272727)
val FloatingCallPillAudioIdle = Color(0xFFA5ABA8)

// Balanced contact avatar palette (soft high-contrast tones, never harsh neon)
val ContactAvatarPalette = listOf(
    Color(0xFFD9A726),
    Color(0xFF2E6FD1),
    Color(0xFF4CA83B),
    Color(0xFFE07D3C),
    Color(0xFF2FA88F),
    Color(0xFF73B02A),
    Color(0xFFD65169),
    Color(0xFF5671D4)
)

fun avatarColorForName(name: String): Color {
    if (name.isBlank()) return ContactAvatarPalette.first()
    val index = (name.trim().hashCode() and Int.MAX_VALUE) % ContactAvatarPalette.size
    return ContactAvatarPalette[index]
}
