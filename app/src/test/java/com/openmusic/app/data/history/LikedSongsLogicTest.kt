package com.openmusic.app.data.history

import com.openmusic.app.domain.model.ArtistRef
import com.openmusic.app.domain.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LikedSongsLogicTest {

    private fun song(id: String, title: String, artist: String) = Song(
        id = id,
        title = title,
        artists = listOf(ArtistRef(id = "UC_$artist", name = artist))
    )

    @Test
    fun `applyLikeToggle adds newest first marks isLiked and removes on second toggle`() {
        val s1 = song("1", "Alpha", "Zed")
        val s2 = song("2", "Beta", "Amy")

        val (after1, liked1) = applyLikeToggle(emptyList(), s1, nowMs = 100L)
        assertTrue(liked1)
        assertEquals(listOf("1"), after1.map { it.song.id })
        assertTrue(after1.first().song.isLiked)

        val (after2, liked2) = applyLikeToggle(after1, s2, nowMs = 200L)
        assertTrue(liked2)
        assertEquals(listOf("2", "1"), after2.map { it.song.id })

        val (afterUnlike, liked3) = applyLikeToggle(after2, s1, nowMs = 300L)
        assertFalse(liked3)
        assertEquals(listOf("2"), afterUnlike.map { it.song.id })
    }

    @Test
    fun `applyLikeToggle enforces maximum size cap`() {
        val s1 = song("1", "One", "A")
        val s2 = song("2", "Two", "B")
        val s3 = song("3", "Three", "C")

        val (r1, _) = applyLikeToggle(emptyList(), s1, nowMs = 1L, maxItems = 2)
        val (r2, _) = applyLikeToggle(r1, s2, nowMs = 2L, maxItems = 2)
        val (r3, _) = applyLikeToggle(r2, s3, nowMs = 3L, maxItems = 2)

        assertEquals(listOf("3", "2"), r3.map { it.song.id })
    }

    @Test
    fun `sortLikedSongRecords orders by recency title and artist`() {
        val records = listOf(
            LikedSongRecord(song("1", "Delta", "Charlie"), likedAt = 10L),
            LikedSongRecord(song("2", "Alpha", "Bravo"), likedAt = 30L),
            LikedSongRecord(song("3", "Charlie", "Alpha"), likedAt = 20L)
        )

        assertEquals(listOf("2", "3", "1"), sortLikedSongRecords(records, LikedSongsSort.RECENT).map { it.song.id })
        assertEquals(listOf("2", "3", "1"), sortLikedSongRecords(records, LikedSongsSort.TITLE).map { it.song.id })
        assertEquals(listOf("3", "2", "1"), sortLikedSongRecords(records, LikedSongsSort.ARTIST).map { it.song.id })
    }
}
