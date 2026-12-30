package com.openmusic.innertube.model

import kotlinx.serialization.Serializable

/**
 * Common interface for all media entities parsed from InnerTube responses.
 */
@Serializable
sealed interface InnertubeMediaItem {
    /** Unique identifier (video ID, browse ID, or playlist ID). */
    val id: String
    /** Display title or name. */
    val title: String
    /** Artwork or avatar thumbnail URL. */
    val thumbnail: String?
}

/**
 * Raw song entity parsed from InnerTube renderers.
 */
@Serializable
data class InnertubeSong(
    override val id: String,
    override val title: String,
    val artists: List<InnertubeArtist> = emptyList(),
    val album: InnertubeAlbum? = null,
    val durationText: String? = null,
    val durationSeconds: Int? = null,
    override val thumbnail: String? = null,
    val explicit: Boolean = false,
    val isVideo: Boolean = false,
    val isEpisode: Boolean = false
) : InnertubeMediaItem

/**
 * Raw album entity parsed from InnerTube renderers.
 */
@Serializable
data class InnertubeAlbum(
    override val id: String,
    override val title: String,
    val artists: List<InnertubeArtist> = emptyList(),
    val year: String? = null,
    override val thumbnail: String? = null,
    val trackCount: Int? = null,
    val songs: List<InnertubeSong> = emptyList()
) : InnertubeMediaItem

/**
 * Raw artist entity parsed from InnerTube renderers.
 */
@Serializable
data class InnertubeArtist(
    override val id: String,
    val name: String,
    override val thumbnail: String? = null,
    val subscribers: String? = null,
    val description: String? = null,
    val monthlyListeners: String? = null,
    val sections: List<InnertubeSection> = emptyList()
) : InnertubeMediaItem {
    override val title: String get() = name
}

/**
 * Raw playlist entity parsed from InnerTube renderers.
 */
@Serializable
data class InnertubePlaylist(
    override val id: String,
    override val title: String,
    val author: String? = null,
    val trackCount: Int? = null,
    override val thumbnail: String? = null,
    val songs: List<InnertubeSong> = emptyList()
) : InnertubeMediaItem

/**
 * Section or shelf within an InnerTube browse feed.
 */
@Serializable
data class InnertubeSection(
    val title: String,
    val items: List<InnertubeMediaItem> = emptyList()
)

/**
 * Search response container holding categorized results.
 */
@Serializable
data class InnertubeSearchResult(
    val query: String,
    val topResult: InnertubeMediaItem? = null,
    val summaries: List<InnertubeSection> = emptyList(),
    val songs: List<InnertubeSong> = emptyList(),
    val albums: List<InnertubeAlbum> = emptyList(),
    val artists: List<InnertubeArtist> = emptyList(),
    val playlists: List<InnertubePlaylist> = emptyList(),
    val continuation: String? = null
)

/**
 * Plain and synchronized lyrics container.
 */
@Serializable
data class InnertubeLyrics(
    val plainLyrics: String? = null,
    val syncedLyrics: List<SyncedLine>? = null,
    val source: String? = null
)

/**
 * A single line of synchronized time-coded lyrics.
 *
 * @property timeMs Time offset in milliseconds.
 * @property text Lyrics lyric line text.
 */
@Serializable
data class SyncedLine(
    val timeMs: Long,
    val text: String
)

/**
 * Filter chip returned by InnerTube home browse feed.
 */
@Serializable
data class InnertubeChip(
    val title: String,
    val params: String? = null
)

/**
 * Mood or genre item parsed from InnerTube browse endpoints.
 */
@Serializable
data class InnertubeMoodGenreItem(
    val title: String,
    val stripeColor: Long? = null,
    val browseId: String = "FEmusic_moods_and_genres_category",
    val params: String? = null
)
