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

// Active call rich warm brown spectrum (#482610 core)
val ActiveCallBrownTop = Color(0xFF5D3418)
val ActiveCallBrownMid = Color(0xFF482610)
val ActiveCallBrownDeep = Color(0xFF321808)
val ActiveCallControlGlass = Color(0x24FFFFFF)
val ActiveCallControlBorder = Color(0x40FFFFFF)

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
