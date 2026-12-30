package com.openmusic.app.data.mapper

import com.openmusic.app.domain.model.*
import com.openmusic.app.util.resize
import com.openmusic.innertube.model.*

/**
 * Utility mapper transforming raw InnerTube network response DTOs into
 * clean, immutable domain models consumed by the UI layer.
 */
object ModelMapper {

    private val LEADING_VIDEO_TAG_REGEX = Regex("^(?:#\\w+\\s*[-|:]\\s*|Full\\s+Video\\s*[:|-]\\s*|Official\\s+Video\\s*[:|-]\\s*)", RegexOption.IGNORE_CASE)
    private val TRAILING_VIDEO_TAG_REGEX = Regex("\\s*[\\[(](?:Official\\s*(?:Music\\s*|Audio\\s*|Lyrical\\s*)?Video|Music\\s*Video|Lyrical\\s*Video|Lyric\\s*Video|Official\\s*Audio|Audio|4K|HD|Full\\s*Song)[)\\]]", RegexOption.IGNORE_CASE)
    private val CHANNEL_SIGNATURES = listOf("t-series", "zee music", "sony music", "speed records", "yrf", "tips", "saregama", "aditya music", "lahari music", "geet mp3")
    private val PIPE_METADATA_REGEX = Regex("(?:official|video|4k|hd|singer|movie|lyric|audio)", RegexOption.IGNORE_CASE)

    /**
     * Sanitizes noisy YouTube video titles (e.g. "#Video | Track | 4K", "(Official Video)")
     * into clean, premium song titles.
     */
    fun cleanTrackTitle(title: String): String {
        var t = title.replace(LEADING_VIDEO_TAG_REGEX, "")
        t = t.replace(TRAILING_VIDEO_TAG_REGEX, "")
        t = t.replace(Regex("#\\w+"), "")
        if (t.contains("|")) {
            val parts = t.split("|").map { it.trim() }.filter { it.isNotBlank() }
            if (parts.size > 1) {
                val secondPartLower = parts[1].lowercase()
                if (PIPE_METADATA_REGEX.containsMatchIn(parts[1]) || CHANNEL_SIGNATURES.any { secondPartLower.contains(it) }) {
                    t = parts[0]
                }
            }
        }
        return t.trim().ifBlank { title }
    }

    /**
     * Extracts artist and song title when raw title is formatted as "Artist - Title", "Artist – Title", or "Song by Artist".
     */
    fun extractArtistAndTitle(rawTitle: String): Pair<String, String?> {
        val clean = cleanTrackTitle(rawTitle)
        for (sep in listOf(" - ", " – ", " — ", " | ")) {
            if (clean.contains(sep)) {
                val parts = clean.split(sep, limit = 2).map { it.trim() }
                if (parts.size == 2 && parts[0].isNotBlank() && parts[1].isNotBlank()) {
                    return Pair(parts[1], parts[0])
                }
            }
        }
        if (clean.contains(" by ", ignoreCase = true)) {
            val parts = clean.split(Regex(" by ", RegexOption.IGNORE_CASE), limit = 2).map { it.trim() }
            if (parts.size == 2 && parts[0].isNotBlank() && parts[1].isNotBlank()) {
                return Pair(parts[0], parts[1])
            }
        }
        return Pair(clean, null)
    }

    /**
     * Formats category and genre titles into consistent, high-end typography:
     * e.g. "feel good" -> "Feel Good", "dance & electronic" -> "Dance & Electronic",
     * "r&b & soul" -> "R&B & Soul", "ghazal/sufi" -> "Ghazal / Sufi", "hip-hop" -> "Hip-Hop"
     */
    fun formatCategoryTitle(raw: String): String {
        if (raw.isBlank()) return raw
        val acronyms = setOf("EDM", "R&B", "DJ", "OST", "EP", "TV", "FM", "UK", "US", "K-POP", "J-POP", "C-POP")
        var text = raw.replace("/", " / ")
        text = text.replace(Regex("\\s+"), " ").trim()

        return text.split(" ").joinToString(" ") { word ->
            val upper = word.uppercase()
            when {
                upper in acronyms -> upper
                upper == "R&B" -> "R&B"
                word.equals("and", ignoreCase = true) -> "&"
                word.equals("&", ignoreCase = true) -> "&"
                word.equals("/", ignoreCase = true) -> "/"
                word.contains("-") -> {
                    word.split("-").joinToString("-") { part ->
                        if (part.uppercase() in acronyms) part.uppercase()
                        else part.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
                    }
                }
                else -> word.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
            }
        }
    }

    /**
     * Maps an [InnertubeSong] DTO into a domain [Song] model.
     * Thumbnails are upgraded to 1080x1080 for crystal-clear playback display.
     *
     * @param item Raw song DTO from InnerTube.
     * @return Domain [Song] model.
     */
    fun mapSong(item: InnertubeSong): Song {
        var cleanTitle = cleanTrackTitle(item.title)
        val mappedArtists = item.artists.map { ArtistRef(id = it.id, name = it.name) }.toMutableList()

        if (mappedArtists.isEmpty()) {
            val (titlePart, extractedArtist) = extractArtistAndTitle(item.title)
            cleanTitle = titlePart
            if (extractedArtist != null) {
                mappedArtists.add(ArtistRef(id = "artist_${extractedArtist.hashCode()}", name = extractedArtist))
            }
        }

        return Song(
            id = item.id,
            title = cleanTitle,
            artists = mappedArtists,
            album = item.album?.let { AlbumRef(id = it.id, title = it.title) },
            durationSeconds = item.durationSeconds,
            durationText = item.durationText,
            artworkUrl = item.thumbnail?.resize(1080, 1080),
            isExplicit = item.explicit
        )
    }

    /**
     * Maps an [InnertubeAlbum] DTO into a domain [Album] model.
     *
     * @param item Raw album DTO from InnerTube.
     * @return Domain [Album] model.
     */
    fun mapAlbum(item: InnertubeAlbum): Album {
        return Album(
            id = item.id,
            title = item.title,
            artists = item.artists.map { ArtistRef(id = it.id, name = it.name) },
            year = item.year,
            artworkUrl = item.thumbnail?.resize(1080, 1080),
            trackCount = item.trackCount ?: if (item.songs.isNotEmpty()) item.songs.size else null,
            songs = item.songs.map { mapSong(it) }
        )
    }

    /**
     * Maps an [InnertubeArtist] DTO into a domain [Artist] model.
     *
     * @param item Raw artist DTO from InnerTube.
     * @return Domain [Artist] model.
     */
    fun mapArtist(item: InnertubeArtist): Artist {
        return Artist(
            id = item.id,
            name = item.name,
            artworkUrl = item.thumbnail?.resize(1080, 1080),
            subscribers = item.subscribers,
            description = item.description,
            monthlyListeners = item.monthlyListeners,
            sections = item.sections.map { mapSection(it) }
        )
    }

    /**
     * Maps an [InnertubePlaylist] DTO into a domain [Playlist] model.
     *
     * @param item Raw playlist DTO from InnerTube.
     * @return Domain [Playlist] model.
     */
    fun mapPlaylist(item: InnertubePlaylist): Playlist {
        return Playlist(
            id = item.id,
            title = item.title,
            author = item.author,
            trackCount = item.trackCount ?: if (item.songs.isNotEmpty()) item.songs.size else null,
            artworkUrl = item.thumbnail?.resize(1080, 1080),
            songs = item.songs.map { mapSong(it) }
        )
    }

    /**
     * Maps an [InnertubeSection] DTO into a categorized domain [HomeSection] model,
     * separating items into songs, albums, and playlists.
     *
     * @param section Raw section DTO from InnerTube browse response.
     * @return Domain [HomeSection] model.
     */
    fun mapSection(section: InnertubeSection): HomeSection {
        val songs = mutableListOf<Song>()
        val albums = mutableListOf<Album>()
        val playlists = mutableListOf<Playlist>()
        val artists = mutableListOf<Artist>()

        for (item in section.items) {
            when (item) {
                is InnertubeSong -> songs.add(mapSong(item))
                is InnertubeAlbum -> albums.add(mapAlbum(item))
                is InnertubePlaylist -> {
                    if (item.id.isNotBlank() && !item.id.startsWith("MPED")) {
                        val count = item.trackCount
                        // Only filter out if explicitly known to have 0 tracks
                        if (count == null || count > 0) {
                            playlists.add(mapPlaylist(item))
                        }
                    }
                }
                is InnertubeArtist -> artists.add(mapArtist(item))
            }
        }

        return HomeSection(
            title = section.title,
            songs = songs,
            albums = albums,
            playlists = playlists,
            artists = artists
        )
    }

    /**
     * Maps an [InnertubeChip] DTO into a domain [HomeChip] model.
     */
    fun mapChip(item: InnertubeChip): HomeChip {
        return HomeChip(
            title = formatCategoryTitle(item.title),
            params = item.params
        )
    }

    /**
     * Maps an [InnertubeMoodGenreItem] DTO into a domain [MoodGenreItem] model.
     */
    fun mapMoodGenre(item: InnertubeMoodGenreItem): MoodGenreItem {
        return MoodGenreItem(
            title = formatCategoryTitle(item.title),
            stripeColor = item.stripeColor,
            browseId = item.browseId,
            params = item.params
        )
    }
}
