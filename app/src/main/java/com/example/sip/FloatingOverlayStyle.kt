package com.example.sip

/**
 * Available visual layouts for CLros Phone's top floating call overlay (`TYPE_APPLICATION_OVERLAY`).
 *
 * Every style implements matched Incoming (Decline / Answer) and Received / Active (End / Speaker +
 * live timer) states. All styles except [CLASSIC_PILL] and [TERMINAL_CLI] adapt smoothly between
 * Light and Dark palettes via [FloatingOverlayThemeMode]; [CLASSIC_PILL] and [TERMINAL_CLI]
 * intentionally stay Dark-only.
 */
enum class FloatingOverlayStyle(
    val displayName: String,
    val shortSubtitle: String,
    val supportsLightDarkMode: Boolean = true
) {
    CLASSIC_PILL(
        displayName = "Classic Pill",
        shortSubtitle = "Centered caller info with side action circles",
        supportsLightDarkMode = false
    ),
    DARK_AVATAR_PILL(
        displayName = "Avatar Pill",
        shortSubtitle = "Capsule banner with avatar and paired action circles"
    ),
    CLEAN_LIGHT_CARD(
        displayName = "Clean Card",
        shortSubtitle = "Soft rounded card with full-width action pills"
    ),
    TICKET_STUB(
        displayName = "Ticket Stub",
        shortSubtitle = "Perforated ticket layout with stacked action buttons"
    ),
    BENTO_DARK(
        displayName = "Bento Grid",
        shortSubtitle = "Modular squircle avatar and wide action bar"
    ),
    NEO_BRUTALIST(
        displayName = "Neo-Brutalist",
        shortSubtitle = "Bold high-contrast borders with hard offset shadows"
    ),
    SPLIT_BAR_DARK(
        displayName = "Split Bar",
        shortSubtitle = "Header card over a flush 50/50 split action bar"
    ),
    TERMINAL_CLI(
        displayName = "Terminal CLI",
        shortSubtitle = "Monospace console banner with blinking cursor",
        supportsLightDarkMode = false
    );

    /**
     * Resolves whether this style should render in Dark mode given the user's [themeMode]
     * preference and the current system/app [systemIsDark] state.
     *
     * [TERMINAL_CLI] always resolves to `true` (Dark only).
     */
    fun resolveEffectiveDarkMode(
        themeMode: FloatingOverlayThemeMode,
        systemIsDark: Boolean
    ): Boolean {
        if (!supportsLightDarkMode) return true
        return when (themeMode) {
            FloatingOverlayThemeMode.SYSTEM -> systemIsDark
            FloatingOverlayThemeMode.LIGHT -> false
            FloatingOverlayThemeMode.DARK -> true
        }
    }

    companion object {
        fun fromNameOrDefault(raw: String?): FloatingOverlayStyle {
            if (raw.isNullOrBlank()) return CLASSIC_PILL
            return entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) }
                ?: CLASSIC_PILL
        }
    }
}

/**
 * Appearance preference for Floating Call Overlays.
 * Applies to all styles that have [FloatingOverlayStyle.supportsLightDarkMode] == true.
 */
enum class FloatingOverlayThemeMode(val displayName: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark");

    companion object {
        fun fromNameOrDefault(raw: String?): FloatingOverlayThemeMode {
            if (raw.isNullOrBlank()) return SYSTEM
            return entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) }
                ?: SYSTEM
        }
    }
}
