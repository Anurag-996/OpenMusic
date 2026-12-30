package com.openmusic.app.domain.model

import kotlinx.serialization.Serializable

/**
 * Represents a playable track with metadata for display and playback.
 *
 * @property id Unique YouTube video ID of the song.
 * @property title Title of the song.
 * @property artists List of credited artists.
 * @property album Reference to the parent album, if known.
 * @property durationSeconds Duration in seconds.
 * @property durationText Human-readable duration string (e.g. "3:45").
 * @property artworkUrl URL pointing to the song's thumbnail/album art.
 * @property isLiked Whether this song has been marked as a favorite.
 */
@Serializable
data class Song(
    val id: String,
    val title: String,
    val artists: List<ArtistRef> = emptyList(),
    val album: AlbumRef? = null,
    val durationSeconds: Int? = null,
    val durationText: String? = null,
    val artworkUrl: String? = null,
    val isLiked: Boolean = false,
    val isExplicit: Boolean = false
) {
    /**
     * Formatted comma-separated list of artist names, with smart title extraction and graceful fallback.
     */
    val artistNames: String
        get() {
            val valid = artists.map { it.name.trim() }.filter { it.isNotBlank() && !it.equals("Unknown Artist", ignoreCase = true) }
            if (valid.isNotEmpty()) {
                return valid.joinToString(", ")
            }
            val clean = title.trim()
            for (sep in listOf(" - ", " – ", " — ")) {
                if (clean.contains(sep)) {
                    val parts = clean.split(sep, limit = 2)
                    if (parts.size == 2 && parts[0].isNotBlank()) return parts[0].trim()
                }
            }
            if (clean.contains(" by ", ignoreCase = true)) {
                val parts = clean.split(Regex(" by ", RegexOption.IGNORE_CASE), limit = 2)
                if (parts.size == 2 && parts[1].isNotBlank()) return parts[1].trim()
            }
            return "Various Artists"
        }
}

/**
 * Lightweight reference to an artist.
 *
 * @property id Channel or browse identifier.
 * @property name Display name of the artist.
 */
@Serializable
data class ArtistRef(
    val id: String,
    val name: String
)

/**
 * Lightweight reference to an album.
 *
 * @property id Browse identifier of the album.
 * @property title Title of the album.
 */
@Serializable
data class AlbumRef(
    val id: String,
    val title: String
)

/**
 * Represents a musical album or EP with its associated tracks.
 *
 * @property id Unique browse identifier for the album.
 * @property title Title of the album.
 * @property artists Credited artist references.
 * @property year Release year as string.
 * @property artworkUrl URL pointing to the cover artwork.
 * @property trackCount Total number of tracks in the album.
 * @property songs List of songs included in this album.
 */
@Serializable
data class Album(
    val id: String,
    val title: String,
    val artists: List<ArtistRef> = emptyList(),
    val year: String? = null,
    val artworkUrl: String? = null,
    val trackCount: Int? = null,
    val songs: List<Song> = emptyList()
) {
    /**
     * Formatted comma-separated list of artist names, or "Various Artists" if none present.
     */
    val artistNames: String
        get() {
            val valid = artists.map { it.name.trim() }.filter { it.isNotBlank() && !it.equals("Unknown Artist", ignoreCase = true) }
            if (valid.isNotEmpty()) {
                return valid.joinToString(", ")
            }
            return "Various Artists"
        }
}

/**
 * Detailed artist profile including discography and top tracks.
 *
 * @property id Channel or browse identifier.
 * @property name Artist name.
 * @property artworkUrl Artist profile or banner image URL.
 * @property subscribers Formatted subscriber count string.
 * @property topSongs Featured or most popular songs by this artist.
 * @property albums Albums released by this artist.
 */
@Serializable
data class Artist(
    val id: String,
    val name: String,
    val artworkUrl: String? = null,
    val subscribers: String? = null,
    val description: String? = null,
    val monthlyListeners: String? = null,
    val sections: List<HomeSection> = emptyList(),
    val topSongs: List<Song> = emptyList(),
    val albums: List<Album> = emptyList()
)

/**
 * Represents a curated or user playlist.
 *
 * @property id Unique browse or playlist identifier.
 * @property title Playlist title.
 * @property author Creator or curator name.
 * @property trackCount Total tracks count.
 * @property artworkUrl Playlist cover artwork URL.
 * @property songs Ordered list of songs in this playlist.
 */
@Serializable
data class Playlist(
    val id: String,
    val title: String,
    val author: String? = null,
    val trackCount: Int? = null,
    val artworkUrl: String? = null,
    val songs: List<Song> = emptyList()
)

/**
 * Represents a section or carousel displayed on the home discovery feed.
 *
 * @property title Display title of the section (e.g. "Recommended music").
 * @property songs Songs contained in this section.
 * @property albums Albums contained in this section.
 * @property playlists Playlists contained in this section.
 */
@Serializable
data class HomeSection(
    val title: String,
    val songs: List<Song> = emptyList(),
    val albums: List<Album> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val artists: List<Artist> = emptyList()
)

/**
 * Filter chip for mood or moments on the home screen.
 */
@Serializable
data class HomeChip(
    val title: String,
    val params: String? = null
)

/**
 * Mood or genre item for exploratory browsing.
 */
@Serializable
data class MoodGenreItem(
    val title: String,
    val stripeColor: Long? = null,
    val browseId: String = "FEmusic_moods_and_genres_category",
    val params: String? = null
)

/**
 * Playback queue repetition mode.
 */
enum class RepeatMode {
    /** Do not repeat; playback stops at queue end. */
    OFF,
    /** Repeat the entire queue upon reaching the end. */
    ALL,
    /** Continuously repeat the currently playing song. */
    ONE
}

/**
 * High-level state of the underlying media player engine.
 */
enum class PlayerState {
    /** Player is idle or stopped. */
    IDLE,
    /** Player is buffering media data. */
    BUFFERING,
    /** Player has sufficient media buffered and is ready to play. */
    READY,
    /** Current media or queue has reached playback end. */
    ENDED
}

/**
 * Snapshot of active playback state exposed to the UI layer.
 *
 * @property currentSong Currently active [Song], or `null` if nothing is loaded.
 * @property isPlaying Whether playback is actively progressing.
 * @property playerState Current [PlayerState] from ExoPlayer.
 * @property currentPositionMs Current playback position in milliseconds.
 * @property totalDurationMs Total duration of the active song in milliseconds.
 * @property shuffleEnabled Whether queue shuffle mode is active.
 * @property repeatMode Active [RepeatMode] setting.
 * @property queue Current playlist queue of songs.
 * @property queueIndex Index of the current song within the queue.
 * @property errorMessage Human-readable error message if playback failed.
 */
data class PlaybackStatus(
    val currentSong: Song? = null,
    val isPlaying: Boolean = false,
    val playerState: PlayerState = PlayerState.IDLE,
    val currentPositionMs: Long = 0L,
    val totalDurationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val queue: List<Song> = emptyList(),
    val queueIndex: Int = -1,
    val errorMessage: String? = null,
    val streamQualityBadge: String? = null,
    val playbackSource: String? = null
)
