package com.openmusic.app.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * The three supported OpenMusic visual identities.
 *
 * Every identity is dark-only. Emerald is the signature palette, Ocean is a
 * deep midnight-blue identity, and Ruby is a deliberately cinematic palette.
 *
 * @property storageKey Stable value persisted in [android.content.SharedPreferences].
 * @property displayName Human-readable label shown in Settings.
 * @property description Short mood description used below the label.
 */
enum class OpenMusicThemeId(
    val storageKey: String,
    val displayName: String,
    val description: String
) {
    EMERALD(
        storageKey = "emerald",
        displayName = "Emerald",
        description = "Original green"
    ),
    OCEAN(
        storageKey = "ocean",
        displayName = "Midnight",
        description = "Sapphire blue"
    ),
    RUBY(
        storageKey = "ruby",
        displayName = "Ruby",
        description = "Black & red"
    );

    companion object {
        /** Resolves a persisted key, falling back to the signature Emerald theme. */
        fun fromStorage(value: String?): OpenMusicThemeId =
            entries.firstOrNull { it.storageKey == value } ?: EMERALD
    }
}

/**
 * Semantic color tokens shared by every composable in OpenMusic.
 *
 * Keeping these values in one immutable palette (instead of hardcoded colors in
 * screens) guarantees that the Emerald, Ocean and Ruby identities stay coherent
 * across every screen.
 */
@Immutable
data class OpenMusicColors(
    val themeId: OpenMusicThemeId,

    // Backgrounds and surfaces
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val surfaceCard: Color,
    val surfaceSelected: Color,
    val overlaySurface: Color,
    val navSurface: Color,

    // Accents
    val accent: Color,
    val accentBright: Color,
    val accentPressed: Color,
    val secondaryAccent: Color,
    val accentSoft: Color,
    val accentSubtle: Color,
    val onAccent: Color,
    val onSecondaryAccent: Color,
    val accentContainer: Color,
    val onAccentContainer: Color,
    val surfaceTint: Color,
    val playGradientStart: Color,

    // Text and chrome
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val divider: Color,
    val border: Color,
    val borderStrong: Color,
    val borderFocus: Color,
    val chipSurface: Color,
    val chipBorder: Color,
    val chipText: Color,
    val controlInactive: Color,
    val trackInactive: Color,
    val glassSurface: Color,
    val glassBorder: Color,

    // Semantic status
    val error: Color,
    val onError: Color,
    val warning: Color,

    // Elevated playback surfaces
    val playerGradientTop: Color,
    val playerGradientBottom: Color,
    val artworkGradientTop: Color,
    val artworkGradientBottom: Color,

    // Vinyl centerpiece (emerald values are the original reference treatment)
    val vinyl: VinylColors
)

/**
 * Colors used by the established vinyl-disc rendering. Only the tinted
 * materials change between themes; lighting, grooves and rotation stay intact.
 */
@Immutable
data class VinylColors(
    val backdrop: Color,
    val baseStops: List<Color>,
    val labelStops: List<Color>,
    val labelTextPrimary: Color,
    val labelTextSecondary: Color,
    val spindleStops: List<Color>,
    val pinStops: List<Color>,
    val edge: Color,
    val bore: Color,
    val tint: Color,
    val accent: Color,
    val sheenAccent: Color
)

/**
 * Composition-local palette. Static default keeps previews and tests safe
 * before the root [OpenMusicTheme] enters the composition.
 */
val LocalOpenMusicColors = staticCompositionLocalOf { EmeraldDarkPalette }

/**
 * Theme accessor mirroring MaterialTheme's API.
 *
 * Usage: `OpenMusicTheme.colors.accent`.
 */
object OpenMusicTheme {
    val colors: OpenMusicColors
        @Composable
        @ReadOnlyComposable
        get() = LocalOpenMusicColors.current
}
