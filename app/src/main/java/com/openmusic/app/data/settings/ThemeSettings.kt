package com.openmusic.app.data.settings

import android.content.Context
import com.openmusic.app.ui.theme.OpenMusicThemeId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Persists the selected OpenMusic visual identity and Now Playing artwork
 * presentation.
 *
 * A hot [StateFlow] applies switches immediately; SharedPreferences keeps the
 * choice across process restarts without introducing a new dependency.
 */
class ThemeSettings(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    private val _theme = MutableStateFlow(
        OpenMusicThemeId.fromStorage(prefs.getString(KEY_THEME, null))
    )

    /** Currently selected theme, collected by the root composable. */
    val theme: StateFlow<OpenMusicThemeId> = _theme.asStateFlow()

    private val _nowPlayingArtworkStyle = MutableStateFlow(
        NowPlayingArtworkStyle.fromStorage(
            prefs.getString(KEY_NOW_PLAYING_ARTWORK_STYLE, null)
        )
    )

    /** Whether Now Playing shows the vinyl disc or the square album cover. */
    val nowPlayingArtworkStyle: StateFlow<NowPlayingArtworkStyle> =
        _nowPlayingArtworkStyle.asStateFlow()

    private val _pureOledBlack = MutableStateFlow(
        prefs.getBoolean(KEY_PURE_OLED_BLACK, false)
    )

    /** Whether surfaces use pure #000000 black for OLED displays. */
    val pureOledBlack: StateFlow<Boolean> = _pureOledBlack.asStateFlow()

    private val _subtleArtworkGlow = MutableStateFlow(
        prefs.getBoolean(KEY_SUBTLE_ARTWORK_GLOW, true)
    )

    /** Whether Now Playing shows a subtle radial accent glow behind the artwork. */
    val subtleArtworkGlow: StateFlow<Boolean> = _subtleArtworkGlow.asStateFlow()

    private val _compactLibraryRows = MutableStateFlow(
        prefs.getBoolean(KEY_COMPACT_LIBRARY_ROWS, false)
    )

    /** Whether Library list rows use compact 44dp artwork thumbnails. */
    val compactLibraryRows: StateFlow<Boolean> = _compactLibraryRows.asStateFlow()

    private val _vinylRpm45 = MutableStateFlow(
        prefs.getBoolean(KEY_VINYL_RPM_45, false)
    )

    /** Whether the Now Playing turntable spins at 45 RPM instead of 33⅓ RPM. */
    val vinylRpm45: StateFlow<Boolean> = _vinylRpm45.asStateFlow()

    private val _spinInertia = MutableStateFlow(
        prefs.getBoolean(KEY_SPIN_INERTIA, true)
    )

    /** Whether the turntable disc eases smoothly during play/pause transitions. */
    val spinInertia: StateFlow<Boolean> = _spinInertia.asStateFlow()

    private val _showAudioQualityBadges = MutableStateFlow(
        prefs.getBoolean(KEY_QUALITY_BADGES, true)
    )

    /** Whether format badges (Opus / Adaptive / Lossless) are displayed in the player. */
    val showAudioQualityBadges: StateFlow<Boolean> = _showAudioQualityBadges.asStateFlow()

    private val _mainPlayerArtworkPercent = MutableStateFlow(
        prefs.getInt(KEY_MAIN_PLAYER_ARTWORK_PERCENT, DEFAULT_ARTWORK_PERCENT)
            .coerceIn(MIN_ARTWORK_PERCENT, MAX_ARTWORK_PERCENT)
    )

    /** Main player centerpiece artwork scale percentage (85..115, default 100). */
    val mainPlayerArtworkPercent: StateFlow<Int> = _mainPlayerArtworkPercent.asStateFlow()

    /** Selects a theme and persists it for the next launch. */
    fun setTheme(theme: OpenMusicThemeId) {
        if (_theme.value == theme) return
        prefs.edit().putString(KEY_THEME, theme.storageKey).apply()
        _theme.value = theme
    }

    /** Selects a Now Playing artwork presentation and persists it. */
    fun setNowPlayingArtworkStyle(style: NowPlayingArtworkStyle) {
        if (_nowPlayingArtworkStyle.value == style) return
        prefs.edit().putString(KEY_NOW_PLAYING_ARTWORK_STYLE, style.storageKey).apply()
        _nowPlayingArtworkStyle.value = style
    }

    /** Toggles pure #000000 OLED black background mode. */
    fun setPureOledBlack(enabled: Boolean) {
        if (_pureOledBlack.value == enabled) return
        prefs.edit().putBoolean(KEY_PURE_OLED_BLACK, enabled).apply()
        _pureOledBlack.value = enabled
    }

    /** Toggles the subtle radial artwork glow in Now Playing. */
    fun setSubtleArtworkGlow(enabled: Boolean) {
        if (_subtleArtworkGlow.value == enabled) return
        prefs.edit().putBoolean(KEY_SUBTLE_ARTWORK_GLOW, enabled).apply()
        _subtleArtworkGlow.value = enabled
    }

    /** Toggles compact 44dp list rows on the Library screen. */
    fun setCompactLibraryRows(enabled: Boolean) {
        if (_compactLibraryRows.value == enabled) return
        prefs.edit().putBoolean(KEY_COMPACT_LIBRARY_ROWS, enabled).apply()
        _compactLibraryRows.value = enabled
    }

    /** Toggles turntable speed between 33⅓ RPM and 45 RPM. */
    fun setVinylRpm45(is45Rpm: Boolean) {
        if (_vinylRpm45.value == is45Rpm) return
        prefs.edit().putBoolean(KEY_VINYL_RPM_45, is45Rpm).apply()
        _vinylRpm45.value = is45Rpm
    }

    /** Toggles smooth turntable acceleration and braking inertia physics. */
    fun setSpinInertia(enabled: Boolean) {
        if (_spinInertia.value == enabled) return
        prefs.edit().putBoolean(KEY_SPIN_INERTIA, enabled).apply()
        _spinInertia.value = enabled
    }

    /** Toggles visibility of stream quality badges in the player UI. */
    fun setShowAudioQualityBadges(enabled: Boolean) {
        if (_showAudioQualityBadges.value == enabled) return
        prefs.edit().putBoolean(KEY_QUALITY_BADGES, enabled).apply()
        _showAudioQualityBadges.value = enabled
    }

    /** Updates main player artwork size percentage within the realistic 85%–115% range. */
    fun setMainPlayerArtworkPercent(percent: Int) {
        val clamped = percent.coerceIn(MIN_ARTWORK_PERCENT, MAX_ARTWORK_PERCENT)
        if (_mainPlayerArtworkPercent.value == clamped) return
        prefs.edit().putInt(KEY_MAIN_PLAYER_ARTWORK_PERCENT, clamped).apply()
        _mainPlayerArtworkPercent.value = clamped
    }

    companion object {
        const val MIN_ARTWORK_PERCENT = 85
        const val MAX_ARTWORK_PERCENT = 115
        const val DEFAULT_ARTWORK_PERCENT = 100
        const val ARTWORK_PERCENT_STEP = 5

        private const val PREFS_NAME = "appearance_settings"
        private const val KEY_THEME = "selected_theme"
        private const val KEY_NOW_PLAYING_ARTWORK_STYLE = "now_playing_artwork_style"
        private const val KEY_PURE_OLED_BLACK = "pure_oled_black"
        private const val KEY_SUBTLE_ARTWORK_GLOW = "subtle_artwork_glow"
        private const val KEY_COMPACT_LIBRARY_ROWS = "compact_library_rows"
        private const val KEY_VINYL_RPM_45 = "vinyl_rpm_45"
        private const val KEY_SPIN_INERTIA = "spin_inertia_physics"
        private const val KEY_QUALITY_BADGES = "show_audio_quality_badges"
        private const val KEY_MAIN_PLAYER_ARTWORK_PERCENT = "main_player_artwork_percent"
    }
}
