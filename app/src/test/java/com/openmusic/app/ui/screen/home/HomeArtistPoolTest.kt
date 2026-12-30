package com.openmusic.app.ui.screen.home

import com.openmusic.app.domain.model.Artist
import com.openmusic.app.domain.model.ArtistRef
import com.openmusic.app.domain.model.HomeSection
import com.openmusic.app.domain.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Verifies Recommended Artists pool assembly so song album covers never leak
 * into artist avatars while resolved portraits populate stably.
 */
class HomeArtistPoolTest {

    @Test
    fun `never substitutes song artwork for unlinked or unresolved song artists`() {
        val song = Song(
            id = "track_1",
            title = "SLAVA FUNK",
            artists = listOf(
                ArtistRef("UC_M", "MVSTERIOUS"),
                ArtistRef("", "Hxmr")
            ),
            artworkUrl = "https://example.com/song_cover.jpg"
        )

        val pool = buildHomeArtistPool(
            catalogSections = emptyList(),
            recommendedSongs = listOf(song),
            quickPicks = emptyList(),
            speedDialSongs = emptyList()
        )

        assertEquals(2, pool.size)
        assertNull(pool[0].artworkUrl)
        assertTrue(pool[0].isLoadingArtwork)
        assertNull(pool[1].artworkUrl)
        assertTrue(pool[1].isLoadingArtwork)
    }

    @Test
    fun `preserves verified catalog artist portraits and applies resolved portraits`() {
        val catalogArtist = Artist(
            id = "UC_CAT",
            name = "Arijit Singh",
            artworkUrl = "https://example.com/arijit_portrait.jpg"
        )
        val song = Song(
            id = "track_2",
            title = "Close Eyes",
            artists = listOf(ArtistRef("", "DVRST")),
            artworkUrl = "https://example.com/close_eyes_song.jpg"
        )
        val resolvedDvrst = Artist(
            id = "UC_DVRST",
            name = "DVRST",
            artworkUrl = "https://example.com/dvrst_portrait.jpg"
        )
        val dvrstKey = homeArtistKey("", "DVRST")

        val pool = buildHomeArtistPool(
            catalogSections = listOf(HomeSection(title = "Artists", artists = listOf(catalogArtist))),
            recommendedSongs = listOf(song),
            quickPicks = emptyList(),
            speedDialSongs = emptyList(),
            resolvedPreviews = mapOf(dvrstKey to resolvedDvrst)
        )

        assertEquals(2, pool.size)
        assertEquals("https://example.com/arijit_portrait.jpg", pool[0].artworkUrl)
        assertFalse(pool[0].isLoadingArtwork)
        assertEquals("https://example.com/dvrst_portrait.jpg", pool[1].artworkUrl)
        assertEquals("UC_DVRST", pool[1].id)
        assertEquals(dvrstKey, pool[1].lookupKey)
        assertFalse(pool[1].isLoadingArtwork)
    }

    @Test
    fun `omits entries when artist portrait lookup resolves to null`() {
        val song = Song(
            id = "track_3",
            title = "Obscure Track",
            artists = listOf(ArtistRef("", "Small Artist")),
            artworkUrl = "https://example.com/song.jpg"
        )
        val key = homeArtistKey("", "Small Artist")

        val pool = buildHomeArtistPool(
            catalogSections = emptyList(),
            recommendedSongs = listOf(song),
            quickPicks = emptyList(),
            speedDialSongs = emptyList(),
            resolvedPreviews = mapOf(key to null)
        )

        assertTrue(pool.isEmpty())
    }

    @Test
    fun `prioritizes channel linked artists ahead of unlinked uploaders`() {
        val unlinkedUpload = Song(
            id = "vid_1",
            title = "Fan Upload",
            artists = listOf(ArtistRef("", "Fan Uploader"))
        )
        val officialSong = Song(
            id = "trk_1",
            title = "Kesariya",
            artists = listOf(ArtistRef("UC_ARIJIT", "Arijit Singh"))
        )

        val pool = buildHomeArtistPool(
            catalogSections = emptyList(),
            recommendedSongs = listOf(unlinkedUpload, officialSong),
            quickPicks = emptyList(),
            speedDialSongs = emptyList()
        )

        assertEquals(2, pool.size)
        assertEquals("Arijit Singh", pool[0].name)
        assertEquals("Fan Uploader", pool[1].name)
    }
}
