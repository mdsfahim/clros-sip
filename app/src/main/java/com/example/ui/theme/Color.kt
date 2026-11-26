package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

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
