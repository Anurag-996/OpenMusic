package com.openmusic.app.navigation

/**
 * Sealed hierarchy defining all navigation destinations within OpenMusic.
 *
 * Each object defines a navigation [route] string matching the Compose Navigation route pattern,
 * along with helper functions (`createRoute`) for screens that require dynamic arguments.
 *
 * @property route The navigation route pattern or destination key.
 */
sealed class Screen(val route: String) {
    /** Main explore/recommendations home feed. */
    object Home : Screen("home")

    /** Search tab for discovering songs, albums, artists, and playlists. */
    object Search : Screen("search")

    /** Personal library screen displaying playlists, favorites, and history. */
    object Library : Screen("library")

    /** Dedicated Liked Songs smart playlist screen. */
    object LikedSongs : Screen("liked_songs")

    /** Dedicated Offline Downloads playlist screen. */
    object Downloads : Screen("downloads")

    /** Full-screen playback view featuring album art, transport controls, and lyrics access. */
    object NowPlaying : Screen("now_playing")

    /** Active play queue list allowing reordering and item removal. */
    object Queue : Screen("queue")

    /** Application settings and configuration screen. */
    object Settings : Screen("settings")

    /** Data Saver settings. */
    object SettingsDataSaver : Screen("settings_data_saver?focusKey={focusKey}") {
        fun createRoute(focusKey: String? = null): String =
            if (focusKey.isNullOrBlank()) "settings_data_saver" else "settings_data_saver?focusKey=$focusKey"
    }

    /** Playback & Equalizer settings. */
    object SettingsPlayback : Screen("settings_playback?focusKey={focusKey}") {
        fun createRoute(focusKey: String? = null): String =
            if (focusKey.isNullOrBlank()) "settings_playback" else "settings_playback?focusKey=$focusKey"
    }

    /** Lyrics provider settings. */
    object SettingsLyrics : Screen("settings_lyrics?focusKey={focusKey}") {
        fun createRoute(focusKey: String? = null): String =
            if (focusKey.isNullOrBlank()) "settings_lyrics" else "settings_lyrics?focusKey=$focusKey"
    }

    /** Audio quality & download tiers settings. */
    object SettingsQuality : Screen("settings_quality?focusKey={focusKey}") {
        fun createRoute(focusKey: String? = null): String =
            if (focusKey.isNullOrBlank()) "settings_quality" else "settings_quality?focusKey=$focusKey"
    }

    /** Downloads, storage and cache usage settings. */
    object SettingsStorage : Screen("settings_storage?focusKey={focusKey}") {
        fun createRoute(focusKey: String? = null): String =
            if (focusKey.isNullOrBlank()) "settings_storage" else "settings_storage?focusKey=$focusKey"
    }

    /** Appearance settings. */
    object SettingsAppearance : Screen("settings_appearance?focusKey={focusKey}") {
        fun createRoute(focusKey: String? = null): String =
            if (focusKey.isNullOrBlank()) "settings_appearance" else "settings_appearance?focusKey=$focusKey"
    }

    /** Explicit content filter settings. */
    object SettingsExplicit : Screen("settings_explicit?focusKey={focusKey}") {
        fun createRoute(focusKey: String? = null): String =
            if (focusKey.isNullOrBlank()) "settings_explicit" else "settings_explicit?focusKey=$focusKey"
    }

    /** Devices & output routing settings. */
    object SettingsDevices : Screen("settings_devices?focusKey={focusKey}") {
        fun createRoute(focusKey: String? = null): String =
            if (focusKey.isNullOrBlank()) "settings_devices" else "settings_devices?focusKey=$focusKey"
    }

    /** Car Mode driving controls settings. */
    object SettingsCarMode : Screen("settings_car?focusKey={focusKey}") {
        fun createRoute(focusKey: String? = null): String =
            if (focusKey.isNullOrBlank()) "settings_car" else "settings_car?focusKey=$focusKey"
    }

    /** Notification preferences settings. */
    object SettingsNotifications : Screen("settings_notifications?focusKey={focusKey}") {
        fun createRoute(focusKey: String? = null): String =
            if (focusKey.isNullOrBlank()) "settings_notifications" else "settings_notifications?focusKey=$focusKey"
    }

    /** Privacy and listening history settings. */
    object SettingsPrivacy : Screen("settings_privacy?focusKey={focusKey}") {
        fun createRoute(focusKey: String? = null): String =
            if (focusKey.isNullOrBlank()) "settings_privacy" else "settings_privacy?focusKey=$focusKey"
    }

    /** About application information. */
    object SettingsAbout : Screen("settings_about?focusKey={focusKey}") {
        fun createRoute(focusKey: String? = null): String =
            if (focusKey.isNullOrBlank()) "settings_about" else "settings_about?focusKey=$focusKey"
    }

    /** Full-screen Open Source Licenses & attributions page. */
    object SettingsLicenses : Screen("settings_licenses?focusKey={focusKey}") {
        fun createRoute(focusKey: String? = null): String =
            if (focusKey.isNullOrBlank()) "settings_licenses" else "settings_licenses?focusKey=$focusKey"
    }

    /** Detail screen for browsing an album and its tracklist. */
    object Album : Screen("album/{albumId}") {
        /** Builds a concrete navigation route for the specified [albumId]. */
        fun createRoute(albumId: String): String = "album/$albumId"
    }

    /** Detail screen for viewing an artist's profile, top tracks, and discography. */
    object Artist : Screen("artist/{artistId}") {
        /** Builds a concrete navigation route for the specified [artistId]. */
        fun createRoute(artistId: String): String = "artist/$artistId"
    }

    /** Detail screen for viewing a playlist and its songs. */
    object Playlist : Screen("playlist/{playlistId}") {
        /** Builds a concrete navigation route for the specified [playlistId]. */
        fun createRoute(playlistId: String): String = "playlist/$playlistId"
    }

    /** Dedicated lyrics viewer screen with plain or synchronized text. */
    object Lyrics : Screen("lyrics/{songId}") {
        /** Builds a concrete navigation route for the specified [songId]. */
        fun createRoute(songId: String): String = "lyrics/$songId"
    }

    /** Screen showing all mood & moment exploration categories. */
    object Moods : Screen("moods")

    /** Screen showing all genre & style exploration categories. */
    object Genres : Screen("genres")

    /** Screen showing all available mood & genre exploration categories. */
    object MoodsAndGenres : Screen("moods_and_genres")

    /** Detail screen displaying curated music sections for a specific mood or genre category. */
    object MoodCategory : Screen("mood_category/{categoryTitle}?params={params}") {
        /** Builds a concrete navigation route for the specified [title] and [params]. */
        fun createRoute(title: String, params: String): String {
            val encodedTitle = java.net.URLEncoder.encode(title, "UTF-8")
            val encodedParams = java.net.URLEncoder.encode(params, "UTF-8")
            return "mood_category/$encodedTitle?params=$encodedParams"
        }
    }
}
