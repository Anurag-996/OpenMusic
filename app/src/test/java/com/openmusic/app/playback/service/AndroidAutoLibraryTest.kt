package com.openmusic.app.playback.service

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AndroidAutoLibraryTest {

    @Test
    fun buildAndParseSongMediaId_roundTrips() {
        val id = buildAutoSongMediaId("liked", "abc_123:xyz")
        val parsed = parseAutoMediaId(id)
        assertEquals(ParsedAutoMediaId(tab = "liked", songId = "abc_123:xyz"), parsed)

        val albumSongId = buildAutoSongMediaId("album~MPREb_123", "vid_9")
        assertEquals(
            ParsedAutoMediaId(tab = "album~MPREb_123", songId = "vid_9"),
            parseAutoMediaId(albumSongId)
        )
    }

    @Test
    fun buildAndParseCollectionId_validatesKindAndBrowseId() {
        assertEquals("album" to "MPREb_abc", parseAutoCollectionId(buildAutoCollectionId("album", "MPREb_abc")))
        assertEquals("playlist" to "VLPL123", parseAutoCollectionId(buildAutoCollectionId("playlist", "VLPL123")))
        assertNull(parseAutoCollectionId("aa_home"))
        assertNull(parseAutoCollectionId("album:"))
        assertNull(parseAutoCollectionId("artist:UC123"))
        assertNull(parseAutoCollectionId("song:liked:123"))
    }

    @Test
    fun parseAutoMediaId_rejectsMalformedOrFolderIds() {
        assertNull(parseAutoMediaId("aa_root"))
        assertNull(parseAutoMediaId("aa_liked"))
        assertNull(parseAutoMediaId("song:"))
        assertNull(parseAutoMediaId("song:liked"))
        assertNull(parseAutoMediaId("song::abc"))
        assertNull(parseAutoMediaId("song:liked:"))
    }

    @Test
    fun paginateAutoItems_slicesSafely() {
        val items = (0 until 10).toList()
        assertEquals(listOf(0, 1, 2, 3), paginateAutoItems(items, page = 0, pageSize = 4))
        assertEquals(listOf(4, 5, 6, 7), paginateAutoItems(items, page = 1, pageSize = 4))
        assertEquals(listOf(8, 9), paginateAutoItems(items, page = 2, pageSize = 4))
        assertEquals(emptyList<Int>(), paginateAutoItems(items, page = 3, pageSize = 4))
        assertEquals(emptyList<Int>(), paginateAutoItems(items, page = -1, pageSize = 4))
        assertEquals(emptyList<Int>(), paginateAutoItems(items, page = 0, pageSize = 0))
    }

    @Test
    fun nonMusicAutoHomeSection_filtersPodcastsAndVideos() {
        assertTrue(isNonMusicAutoHomeSection("Popular episodes"))
        assertTrue(isNonMusicAutoHomeSection("Top Podcasts"))
        assertTrue(isNonMusicAutoHomeSection("New music videos"))
        assertTrue(isNonMusicAutoHomeSection("Video charts"))
        assertFalse(isNonMusicAutoHomeSection("Trending"))
        assertFalse(isNonMusicAutoHomeSection("New albums & singles"))
        assertFalse(isNonMusicAutoHomeSection("Old School Romance"))
    }

    @Test
    fun squareArtworkHelpers_detectYtImgAndCenterCrop() {
        assertTrue(isLikelyNonSquareArtworkUrl("https://i.ytimg.com/vi/dhYOPzcsbGM/hq720.jpg?sqp=1"))
        assertFalse(isLikelyNonSquareArtworkUrl("https://yt3.googleusercontent.com/abc=w1080-h1080-p-l90-rj"))
        assertFalse(isLikelyNonSquareArtworkUrl(null))

        assertArrayEquals(intArrayOf(280, 0, 720), computeCenterSquareCrop(1280, 720))
        assertArrayEquals(intArrayOf(0, 60, 480), computeCenterSquareCrop(480, 600))
        assertArrayEquals(intArrayOf(0, 0, 500), computeCenterSquareCrop(500, 500))
        assertArrayEquals(intArrayOf(0, 0, 0), computeCenterSquareCrop(0, 720))
    }
}
