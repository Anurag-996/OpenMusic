package com.openmusic.app.ui.screen.home

import com.openmusic.app.data.history.PlayQualificationTracker
import com.openmusic.app.domain.model.ArtistRef
import com.openmusic.app.domain.model.HomeChip
import com.openmusic.app.domain.model.HomeSection
import com.openmusic.app.domain.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class HomeOptimizationTest {

    private val sampleSong = Song(
        id = "s1",
        title = "Track 1",
        artists = listOf(ArtistRef("UC_A", "Artist A")),
        album = null,
        durationSeconds = 210,
        artworkUrl = "https://example.com/1.jpg"
    )

    @Test
    fun `PlayQualificationTracker ignores quick skips and resets on track switch`() {
        val tracker = PlayQualificationTracker(minQualifiedMs = 15_000L)

        // Start track s1, listen 3s, skip to s2 -> never marked recorded.
        assertEquals(15_000L, tracker.onStateChanged("s1", isPlaying = true, nowMs = 1_000L))
        assertEquals(15_000L, tracker.onStateChanged("s2", isPlaying = true, nowMs = 4_000L))
        assertFalse(tracker.markRecorded("s1"))

        // Pause s2 at 10s, resume later -> only 5s left.
        assertNull(tracker.onStateChanged("s2", isPlaying = false, nowMs = 14_000L))
        assertEquals(5_000L, tracker.onStateChanged("s2", isPlaying = true, nowMs = 30_000L))
        assertTrue(tracker.markRecorded("s2"))
        // Cannot record the same track session twice.
        assertFalse(tracker.markRecorded("s2"))
        assertNull(tracker.onStateChanged("s2", isPlaying = true, nowMs = 40_000L))
    }

    @Test
    fun `HomeFeedCache round-trips feed snapshot including anchorArtist and validates TTL`() {
        val dir = createTempDirectory("home-cache-test").toFile()
        val file = File(dir, "home_feed_cache_v1.json")
        try {
            val cache = HomeFeedCache(file)
            val savedAt = 10_000_000L
            val snapshot = CachedHomeFeed(
                savedAtMs = savedAt,
                recommendationsSavedAtMs = savedAt,
                lastSeedSongId = "s1",
                chips = listOf(HomeChip("Relax", "params_relax")),
                catalogSections = listOf(HomeSection(title = "Top Picks", songs = listOf(sampleSong))),
                recommendedShelves = listOf(
                    RecommendationShelf(
                        id = "artist_1",
                        title = "Similar to Artist A",
                        songs = listOf(sampleSong),
                        anchorArtist = ArtistRef("UC_A", "Artist A")
                    )
                ),
                relatedSongs = listOf(sampleSong)
            )

            cache.save(snapshot)
            val loaded = cache.load()
            assertNotNull(loaded)
            assertEquals("s1", loaded!!.lastSeedSongId)
            assertEquals("UC_A", loaded.recommendedShelves.first().anchorArtist?.id)
            assertTrue(loaded.isFresh(nowMs = savedAt + 10 * 60_000L))
            assertFalse(loaded.isFresh(nowMs = savedAt + HOME_FEED_CACHE_TTL_MS))

            // Corrupt file returns null instead of crashing.
            file.writeText("{not valid json")
            assertNull(cache.load())
        } finally {
            dir.deleteRecursively()
        }
    }
}
