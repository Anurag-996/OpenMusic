package com.openmusic.app.ui.screen.library

import com.openmusic.app.data.history.PlayRecord
import com.openmusic.app.domain.model.ArtistRef
import com.openmusic.app.domain.model.Song

/**
 * Top-level library filters. Each filter maps to content the app can actually
 * derive or to an explicit empty state; none of them fabricate items.
 */
internal enum class LibraryFilter(val label: String) {
    ALL("All"),
    PLAYLISTS("Playlists"),
    SONGS("Songs"),
    ALBUMS("Albums"),
    ARTISTS("Artists"),
    DOWNLOADS("Downloads")
}

/**
 * Ordering applied to the songs, albums and artists lists.
 */
internal enum class LibrarySort(val label: String, val description: String) {
    RECENT("Recently played", "Newest listening first"),
    MOST_PLAYED("Most played", "Tracks with the highest play count"),
    TITLE("A–Z", "Alphabetical by title")
}

/**
 * A played song together with the history signals used for ordering.
 */
internal data class LibrarySong(
    val song: Song,
    val lastPlayed: Long,
    val playCount: Int
)

/**
 * An album aggregated from played songs that carry an album reference.
 *
 * Most streamed tracks do not include album metadata, so this list is only
 * populated when the source data actually contains a browsable album id.
 */
internal data class LibraryAlbum(
    val id: String,
    val title: String,
    val artist: String,
    val artworkUrl: String?,
    val trackCount: Int,
    val lastPlayed: Long,
    val playCount: Int
)

/**
 * An artist aggregated from the credited artists of played songs.
 */
internal data class LibraryArtist(
    val id: String,
    val name: String,
    val artworkUrl: String?,
    val trackCount: Int,
    val lastPlayed: Long,
    val playCount: Int
)

/**
 * Everything the Library can derive from local listening history.
 */
internal data class LibrarySnapshot(
    val songs: List<LibrarySong>,
    val albums: List<LibraryAlbum>,
    val artists: List<LibraryArtist>,
    val totalPlays: Int
)

/**
 * Builds a deterministic, local snapshot from persisted listening history.
 *
 * The transform is pure so it can be unit-tested and safely cached with
 * `remember` at the screen boundary.
 */
internal fun buildLibrarySnapshot(history: List<PlayRecord>): LibrarySnapshot {
    val songs = history
        .distinctBy { it.song.id }
        .map { LibrarySong(song = it.song, lastPlayed = it.timestamp, playCount = it.playCount) }
        .sortedByDescending { it.lastPlayed }

    val albumGroups = LinkedHashMap<String, MutableList<PlayRecord>>()
    history.forEach { record ->
        val album = record.song.album ?: return@forEach
        if (album.id.isBlank() || album.title.isBlank()) return@forEach
        albumGroups.getOrPut(album.id) { mutableListOf() }.add(record)
    }

    val albums = albumGroups.map { (albumId, records) ->
        val distinctRecords = records.distinctBy { it.song.id }
        LibraryAlbum(
            id = albumId,
            title = distinctRecords.firstNotNullOfOrNull { record ->
                record.song.album?.title?.takeIf { it.isNotBlank() }
            } ?: "Album",
            artist = distinctRecords.firstNotNullOfOrNull { record ->
                record.song.artists.firstOrNull()?.name?.takeIf { it.isNotBlank() }
            } ?: "Various Artists",
            artworkUrl = distinctRecords.firstNotNullOfOrNull { record ->
                record.song.artworkUrl?.takeIf { it.isNotBlank() }
            },
            trackCount = distinctRecords.size,
            lastPlayed = records.maxOf { it.timestamp },
            playCount = records.sumOf { it.playCount }
        )
    }.sortedByDescending { it.lastPlayed }

    val artistGroups = LinkedHashMap<String, MutableList<Pair<PlayRecord, ArtistRef>>>()
    history.forEach { record ->
        record.song.artists.forEach { artist ->
            if (artist.id.isBlank() || artist.name.isBlank()) return@forEach
            artistGroups.getOrPut(artist.id) { mutableListOf() }.add(record to artist)
        }
    }

    val artists = artistGroups.map { (artistId, entries) ->
        LibraryArtist(
            id = artistId,
            name = entries.firstNotNullOfOrNull { (_, artist) ->
                artist.name.takeIf { it.isNotBlank() }
            } ?: "Artist",
            artworkUrl = entries.firstNotNullOfOrNull { (record, _) ->
                record.song.artworkUrl?.takeIf { it.isNotBlank() }
            },
            trackCount = entries.map { it.first.song.id }.distinct().size,
            lastPlayed = entries.maxOf { it.first.timestamp },
            playCount = entries.sumOf { it.first.playCount }
        )
    }.sortedByDescending { it.lastPlayed }

    return LibrarySnapshot(
        songs = songs,
        albums = albums,
        artists = artists,
        totalPlays = history.sumOf { it.playCount }
    )
}

/**
 * Applies the selected ordering to the song list.
 */
internal fun sortSongs(songs: List<LibrarySong>, sort: LibrarySort): List<LibrarySong> {
    return when (sort) {
        LibrarySort.RECENT -> songs.sortedWith(
            compareByDescending<LibrarySong> { it.lastPlayed }
                .thenBy { it.song.title.lowercase() }
        )

        LibrarySort.MOST_PLAYED -> songs.sortedWith(
            compareByDescending<LibrarySong> { it.playCount }
                .thenByDescending { it.lastPlayed }
                .thenBy { it.song.title.lowercase() }
        )

        LibrarySort.TITLE -> songs.sortedBy { it.song.title.lowercase() }
    }
}

/**
 * Applies the selected ordering to the album list.
 */
internal fun sortAlbums(albums: List<LibraryAlbum>, sort: LibrarySort): List<LibraryAlbum> {
    return when (sort) {
        LibrarySort.RECENT -> albums.sortedWith(
            compareByDescending<LibraryAlbum> { it.lastPlayed }
                .thenBy { it.title.lowercase() }
        )

        LibrarySort.MOST_PLAYED -> albums.sortedWith(
            compareByDescending<LibraryAlbum> { it.playCount }
                .thenByDescending { it.lastPlayed }
                .thenBy { it.title.lowercase() }
        )

        LibrarySort.TITLE -> albums.sortedBy { it.title.lowercase() }
    }
}

/**
 * Applies the selected ordering to the artist list.
 */
internal fun sortArtists(artists: List<LibraryArtist>, sort: LibrarySort): List<LibraryArtist> {
    return when (sort) {
        LibrarySort.RECENT -> artists.sortedWith(
            compareByDescending<LibraryArtist> { it.lastPlayed }
                .thenBy { it.name.lowercase() }
        )

        LibrarySort.MOST_PLAYED -> artists.sortedWith(
            compareByDescending<LibraryArtist> { it.playCount }
                .thenByDescending { it.lastPlayed }
                .thenBy { it.name.lowercase() }
        )

        LibrarySort.TITLE -> artists.sortedBy { it.name.lowercase() }
    }
}

/**
 * Pluralized count label shared by summaries and row metadata.
 */
internal fun libraryCountLabel(count: Int, singular: String): String =
    "$count $singular${if (count == 1) "" else "s"}"

/**
 * Compact header summary backed by real history counters.
 */
internal fun librarySummary(trackCount: Int, artistCount: Int, playCount: Int): String {
    if (trackCount == 0 && artistCount == 0) {
        return "Songs and artists you play will appear here."
    }

    return listOf(
        libraryCountLabel(trackCount, "track"),
        libraryCountLabel(artistCount, "artist"),
        libraryCountLabel(playCount, "play")
    ).joinToString(" · ")
}
