package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// ColorOS / Realme inspired light & mint dialer tokens
val BrandMint = Color(0xFF25D38A)
val BrandMintPressed = Color(0xFF1FB877)
val BrandMintSoft = Color(0xFFE8F8F0)
val BrandMintOnSoft = Color(0xFF168A57)

val SurfaceLight = Color(0xFFFAFAFA)
val SurfaceWhite = Color(0xFFFFFFFF)
val SurfaceMuted = Color(0xFFF3F4F6)
val SurfacePillNeutral = Color(0xFFEAEAEB)
val SurfaceDivider = Color(0xFFE8E9EC)

val InkPrimary = Color(0xFF141414)
val InkSecondary = Color(0xFF7A7A80)
val InkTertiary = Color(0xFFA0A0A8)

val StatusGreen = Color(0xFF25D38A)
val StatusGreenBg = Color(0xFFE8F8F0)
val StatusAmber = Color(0xFFD97706)
val StatusAmberBg = Color(0xFFFEF3C7)
val StatusRed = Color(0xFFF04E23)
val StatusRedBg = Color(0xFFFEECE7)

// Active call clean plain dark surface (#14161A) with subtle contact picture gradient accent
val ActiveCallPlainBase = Color(0xFF14161A)
val ActiveCallPlainCard = Color(0xFF1E2128)
val ActiveCallSheetBg = Color(0xFF1C2027)
val ActiveCallBrownTop = Color(0xFF1E2128)
val ActiveCallBrownMid = Color(0xFF14161A)
val ActiveCallBrownDeep = Color(0xFF101216)
val ActiveCallControlGlass = Color(0x1EFFFFFF)
val ActiveCallControlBorder = Color(0x36FFFFFF)

// Color-coded Active Call Toggle States & VoIP Signal Quality Tiers
val ActiveCallMuteRed = Color(0xFFEF4444)
val ActiveCallMuteRedRing = Color(0xFFFF7B7B)
val ActiveCallHoldAmber = Color(0xFFF59E0B)
val ActiveCallHoldAmberRing = Color(0xFFFCD34D)
val SignalExcellentGreen = Color(0xFF25D38A)
val SignalGoodMint = Color(0xFF4ADE80)
val SignalFairAmber = Color(0xFFF59E0B)
val SignalPoorRed = Color(0xFFFF453A)

// Floating call pill (#363636 core)
val FloatingCallPillBg = Color(0xFF363636)
val FloatingCallPillAudioIdle = Color(0xFF9E9E9E)

val CallHangupRed = Color(0xFFF04E23)
val FavoriteGold = Color(0xFFF7C644)

// Vibrant contact avatar palette matching ColorOS Contacts
val ContactAvatarPalette = listOf(
    Color(0xFFF7C644),
    Color(0xFF2772D6),
    Color(0xFF6AC238),
    Color(0xFFF3934E),
    Color(0xFF47BFA6),
    Color(0xFF82C92C),
    Color(0xFFE85D75),
    Color(0xFF5E7CE2)
)

fun avatarColorForName(name: String): Color {
    if (name.isBlank()) return ContactAvatarPalette.first()
    val index = (name.trim().hashCode() and Int.MAX_VALUE) % ContactAvatarPalette.size
    return ContactAvatarPalette[index]
}
