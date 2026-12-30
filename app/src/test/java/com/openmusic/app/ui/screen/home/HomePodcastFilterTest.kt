package com.openmusic.app.ui.screen.home

import com.openmusic.app.domain.model.AlbumRef
import com.openmusic.app.domain.model.ArtistRef
import com.openmusic.app.domain.model.Song
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomePodcastFilterTest {

    private fun sampleSong(
        id: String = "s1",
        title: String = "Track",
        durationText: String? = "3:24",
        durationSeconds: Int? = 204,
        albumId: String = "MPREb_123",
        albumTitle: String = "Sample Album"
    ) = Song(
        id = id,
        title = title,
        artists = listOf(ArtistRef("UC1", "Artist")),
        album = AlbumRef(albumId, albumTitle),
        durationText = durationText,
        durationSeconds = durationSeconds,
        artworkUrl = null
    )

    @Test
    fun isPodcastSection_detectsPodcastEpisodeAndShowTitles() {
        assertTrue(isPodcastSection("Popular podcasts"))
        assertTrue(isPodcastSection("Latest episodes"))
        assertTrue(isPodcastSection("Top shows for you"))
        assertFalse(isPodcastSection("Quick picks"))
        assertFalse(isPodcastSection("Recommended albums"))
    }

    @Test
    fun isPodcastLikeSong_filtersEpisodesWithoutBlockingNormalMusic() {
        assertTrue(isPodcastLikeSong(sampleSong(albumId = "MPSP_999")))
        assertTrue(isPodcastLikeSong(sampleSong(durationText = "42 min", durationSeconds = 2520)))
        assertTrue(isPodcastLikeSong(sampleSong(durationText = "1 hr 12 min", durationSeconds = 4320)))
        assertTrue(isPodcastLikeSong(sampleSong(durationText = "35:00", durationSeconds = 2100)))
        assertTrue(isPodcastLikeSong(sampleSong(albumTitle = "Daily Tech Podcast")))

        assertFalse(isPodcastLikeSong(sampleSong(title = "Pasoori", durationText = "3:44", durationSeconds = 224)))
        assertFalse(isPodcastLikeSong(sampleSong(title = "All Too Well (10 Minute Version)", durationText = "10:13", durationSeconds = 613)))
    }
}
