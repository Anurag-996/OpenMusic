package com.openmusic.app.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Centralized palette definitions for the three OpenMusic identities.
 *
 * Emerald values are the original calibrated tokens. Ocean and Ruby are built
 * from the same semantic roles so every screen can use one API.
 */

// ─────────────────────────────────────────────────────────────────────────────
// Vinyl material definitions
// ─────────────────────────────────────────────────────────────────────────────

internal val EmeraldVinylColors = VinylColors(
    backdrop = Color(0xFF080C09),
    baseStops = listOf(
        Color(0xFF162019),
        Color(0xFF111914),
        Color(0xFF0C130F),
        Color(0xFF070B09),
        Color(0xFF040605)
    ),
    labelStops = listOf(
        Color(0xFF1B3224),
        Color(0xFF102016),
        Color(0xFF0A140E),
        Color(0xFF050B07)
    ),
    labelTextPrimary = Color(0xFFD1DDD5),
    labelTextSecondary = Color(0xFF8E9E93),
    spindleStops = listOf(
        Color(0xFF5A7263),
        Color(0xFF2A382F),
        Color(0xFF1E2822),
        Color(0xFF2A382F),
        Color(0xFF5A7263)
    ),
    pinStops = listOf(
        Color(0xEEFFFFFF),
        Color(0xFFD1DDD5),
        Color(0xFF6B8072),
        Color(0xFF232D26)
    ),
    edge = Color(0xFF090E0B),
    bore = Color(0xFF020403),
    tint = Color(0xF8050806),
    accent = Color(0xFF10B981),
    sheenAccent = Color(0xFF34D399)
)

internal val OceanVinylColors = VinylColors(
    backdrop = Color(0xFF07090E),
    baseStops = listOf(
        Color(0xFF16243A),
        Color(0xFF101B2C),
        Color(0xFF0B1421),
        Color(0xFF070C14),
        Color(0xFF04070C)
    ),
    labelStops = listOf(
        Color(0xFF1B3550),
        Color(0xFF12263B),
        Color(0xFF0C1928),
        Color(0xFF060E16)
    ),
    labelTextPrimary = Color(0xFFD6E1F0),
    labelTextSecondary = Color(0xFF93A6C0),
    spindleStops = listOf(
        Color(0xFF5A6E86),
        Color(0xFF2A3544),
        Color(0xFF1E2733),
        Color(0xFF2A3544),
        Color(0xFF5A6E86)
    ),
    pinStops = listOf(
        Color(0xEEDCE7F5),
        Color(0xFFD1DDEA),
        Color(0xFF6B8096),
        Color(0xFF232D3A)
    ),
    edge = Color(0xFF05080E),
    bore = Color(0xFF020304),
    tint = Color(0xF8050810),
    accent = Color(0xFF4C78ED),
    sheenAccent = Color(0xFF7799F5)
)

internal val RubyVinylColors = VinylColors(
    backdrop = Color(0xFF09090B),
    baseStops = listOf(
        Color(0xFF1E1517),
        Color(0xFF171113),
        Color(0xFF110D0F),
        Color(0xFF0A0809),
        Color(0xFF050506)
    ),
    labelStops = listOf(
        Color(0xFF322024),
        Color(0xFF211518),
        Color(0xFF150F11),
        Color(0xFF0A0708)
    ),
    labelTextPrimary = Color(0xFFE6D9DB),
    labelTextSecondary = Color(0xFFB9A1A5),
    spindleStops = listOf(
        Color(0xFF7A5C60),
        Color(0xFF3A2A2D),
        Color(0xFF281E20),
        Color(0xFF3A2A2D),
        Color(0xFF7A5C60)
    ),
    pinStops = listOf(
        Color(0xEEE8DDDE),
        Color(0xFFE8DDDE),
        Color(0xFF8A7074),
        Color(0xFF2D2426)
    ),
    edge = Color(0xFF0A0708),
    bore = Color(0xFF030303),
    tint = Color(0xF80A0506),
    accent = Color(0xFFE53945),
    sheenAccent = Color(0xFFFF6670)
)


// ─────────────────────────────────────────────────────────────────────────────
// Emerald Green — the original OpenMusic signature palette
// ─────────────────────────────────────────────────────────────────────────────

internal val EmeraldDarkPalette = OpenMusicColors(
    themeId = OpenMusicThemeId.EMERALD,
    background = Color(0xFF101012),
    surface = Color(0xFF19191C),
    surfaceElevated = Color(0xFF222226),
    surfaceCard = Color(0xFF19191C),
    surfaceSelected = Color(0xFF222226),
    overlaySurface = Color(0xEB101012),
    navSurface = Color(0xFF101012),
    accent = Color(0xFF10B981),
    accentBright = Color(0xFF34D399),
    accentPressed = Color(0xFF059669),
    secondaryAccent = Color(0xFF34D399),
    accentSoft = Color(0x2910B981),
    accentSubtle = Color(0x1410B981),
    onAccent = Color(0xFF03150F),
    onSecondaryAccent = Color(0xFF03150F),
    accentContainer = Color(0x2910B981),
    onAccentContainer = Color(0xFF6EE7B7),
    surfaceTint = Color(0xFF10B981),
    playGradientStart = Color(0xFF34D399),
    textPrimary = Color(0xFFF5F5F7),
    textSecondary = Color(0xFF9A9AA4),
    textMuted = Color(0xFF63636D),
    divider = Color(0x0FFFFFFF),
    border = Color(0x0FFFFFFF),
    borderStrong = Color(0x1FFFFFFF),
    borderFocus = Color(0x7010B981),
    chipSurface = Color(0xFF1B1B1F),
    chipBorder = Color(0x0FFFFFFF),
    chipText = Color(0xFFD2D2DC),
    controlInactive = Color(0xFF63636D),
    trackInactive = Color(0x14FFFFFF),
    glassSurface = Color(0xFF1A1A1E),
    glassBorder = Color(0x14FFFFFF),
    error = Color(0xFFF43F5E),
    onError = Color(0xFF1E040A),
    warning = Color(0xFFF59E0B),
    playerGradientTop = Color(0xFF19191C),
    playerGradientBottom = Color(0xFF101012),
    artworkGradientTop = Color(0xFF222226),
    artworkGradientBottom = Color(0xFF101012),
    vinyl = EmeraldVinylColors
)

// ─────────────────────────────────────────────────────────────────────────────
// Ocean Blue — deep midnight foundation with restrained sapphire
// ─────────────────────────────────────────────────────────────────────────────

internal val OceanDarkPalette = OpenMusicColors(
    themeId = OpenMusicThemeId.OCEAN,
    background = Color(0xFF101012),
    surface = Color(0xFF19191C),
    surfaceElevated = Color(0xFF222226),
    surfaceCard = Color(0xFF19191C),
    surfaceSelected = Color(0xFF222226),
    overlaySurface = Color(0xEB101012),
    navSurface = Color(0xFF101012),
    accent = Color(0xFF3B82F6),
    accentBright = Color(0xFF60A5FA),
    accentPressed = Color(0xFF2563EB),
    secondaryAccent = Color(0xFF60A5FA),
    accentSoft = Color(0x293B82F6),
    accentSubtle = Color(0x143B82F6),
    // Deep ink on sapphire keeps controls rich and avoids white glyphs.
    onAccent = Color(0xFF041024),
    onSecondaryAccent = Color(0xFF041024),
    accentContainer = Color(0x293B82F6),
    onAccentContainer = Color(0xFF93C5FD),
    surfaceTint = Color(0xFF3B82F6),
    playGradientStart = Color(0xFF60A5FA),
    textPrimary = Color(0xFFF5F5F7),
    textSecondary = Color(0xFF9A9AA4),
    textMuted = Color(0xFF63636D),
    divider = Color(0x0FFFFFFF),
    border = Color(0x0FFFFFFF),
    borderStrong = Color(0x1FFFFFFF),
    borderFocus = Color(0x753B82F6),
    chipSurface = Color(0xFF1B1B1F),
    chipBorder = Color(0x0FFFFFFF),
    chipText = Color(0xFFD2D2DC),
    controlInactive = Color(0xFF63636D),
    trackInactive = Color(0x14FFFFFF),
    glassSurface = Color(0xFF1A1A1E),
    glassBorder = Color(0x14FFFFFF),
    error = Color(0xFFF43F5E),
    onError = Color(0xFF1E040A),
    warning = Color(0xFFFBBF24),
    playerGradientTop = Color(0xFF19191C),
    playerGradientBottom = Color(0xFF101012),
    artworkGradientTop = Color(0xFF222226),
    artworkGradientBottom = Color(0xFF101012),
    vinyl = OceanVinylColors
)

// ─────────────────────────────────────────────────────────────────────────────
// Ruby Dark — cinematic black and restrained ruby
// ─────────────────────────────────────────────────────────────────────────────

internal val RubyDarkPalette = OpenMusicColors(
    themeId = OpenMusicThemeId.RUBY,
    background = Color(0xFF101012),
    surface = Color(0xFF19191C),
    surfaceElevated = Color(0xFF222226),
    surfaceCard = Color(0xFF19191C),
    surfaceSelected = Color(0xFF222226),
    overlaySurface = Color(0xEB101012),
    navSurface = Color(0xFF101012),
    accent = Color(0xFFF43F5E),
    accentBright = Color(0xFFFB7185),
    accentPressed = Color(0xFFE11D48),
    secondaryAccent = Color(0xFFFB7185),
    accentSoft = Color(0x29F43F5E),
    accentSubtle = Color(0x14F43F5E),
    onAccent = Color(0xFF1E040A),
    onSecondaryAccent = Color(0xFF1E040A),
    accentContainer = Color(0x29F43F5E),
    onAccentContainer = Color(0xFFFDA4AF),
    surfaceTint = Color(0xFFF43F5E),
    playGradientStart = Color(0xFFFB7185),
    textPrimary = Color(0xFFF5F5F7),
    textSecondary = Color(0xFF9A9AA4),
    textMuted = Color(0xFF63636D),
    divider = Color(0x0FFFFFFF),
    border = Color(0x0FFFFFFF),
    borderStrong = Color(0x1FFFFFFF),
    borderFocus = Color(0x75F43F5E),
    chipSurface = Color(0xFF1B1B1F),
    chipBorder = Color(0x0FFFFFFF),
    chipText = Color(0xFFD2D2DC),
    controlInactive = Color(0xFF63636D),
    trackInactive = Color(0x14FFFFFF),
    glassSurface = Color(0xFF1A1A1E),
    glassBorder = Color(0x1FFFFFFF),
    error = Color(0xFFFF6B6B),
    onError = Color(0xFF1A0507),
    warning = Color(0xFFFBBF24),
    playerGradientTop = Color(0xFF19191C),
    playerGradientBottom = Color(0xFF101012),
    artworkGradientTop = Color(0xFF222226),
    artworkGradientBottom = Color(0xFF101012),
    vinyl = RubyVinylColors
)

/**
 * Resolves the palette for a theme, optionally applying pure #000000 OLED surfaces.
 *
 * Every OpenMusic identity is dark-only.
 */
internal fun paletteFor(
    themeId: OpenMusicThemeId,
    pureOled: Boolean = false
): OpenMusicColors {
    val base = when (themeId) {
        OpenMusicThemeId.EMERALD -> EmeraldDarkPalette
        OpenMusicThemeId.OCEAN -> OceanDarkPalette
        OpenMusicThemeId.RUBY -> RubyDarkPalette
    }
    if (!pureOled) return base
    return base.copy(
        background = Color(0xFF000000),
        surface = Color(0xFF0D0D10),
        surfaceCard = Color(0xFF0D0D10),
        surfaceElevated = Color(0xFF16161A),
        surfaceSelected = Color(0xFF16161A),
        overlaySurface = Color(0xEB000000),
        navSurface = Color(0xFF000000),
        chipSurface = Color(0xFF101013),
        glassSurface = Color(0xFF0F0F12),
        playerGradientTop = Color(0xFF0D0D10),
        playerGradientBottom = Color(0xFF000000),
        artworkGradientBottom = Color(0xFF000000)
    )
}
