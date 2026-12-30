package com.openmusic.app.ui.screen.home

import com.openmusic.app.data.history.PlayRecord
import com.openmusic.app.domain.model.ArtistRef
import com.openmusic.app.domain.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeRecommendationEngineTest {

    private fun song(
        id: String,
        artistId: String,
        artistName: String,
        title: String = "Track $id"
    ): Song = Song(
        id = id,
        title = title,
        artists = listOf(ArtistRef(artistId, artistName)),
        album = null,
        durationSeconds = 200,
        artworkUrl = "https://example.com/$id.jpg"
    )

    @Test
    fun `rankTasteRecords balances play frequency against recency decay`() {
        val now = 1_000_000_000_000L
        val hourMs = 3_600_000L
        val staleBinge = PlayRecord(
            song = song("stale", "UC_A", "Artist A"),
            timestamp = now - 30 * 24 * hourMs, // 30 days ago
            playCount = 10
        )
        val recentFavorite = PlayRecord(
            song = song("recent", "UC_B", "Artist B"),
            timestamp = now - 2 * hourMs, // 2 hours ago
            playCount = 4
        )
        val ranked = rankTasteRecords(listOf(staleBinge, recentFavorite), nowMs = now)
        assertEquals("recent", ranked.first().song.id)
    }

    @Test
    fun `selectRecommendationSeeds picks distinct-artist contrast and pivot without language bias`() {
        val now = 1_000_000_000_000L
        val history = listOf(
            PlayRecord(song("j1", "UC_JAZZ", "Miles Davis"), timestamp = now - 1000, playCount = 3),
            PlayRecord(song("j2", "UC_JAZZ", "Miles Davis"), timestamp = now - 2000, playCount = 2),
            PlayRecord(song("m1", "UC_METAL", "Gojira"), timestamp = now - 3000, playCount = 5),
            PlayRecord(song("l1", "UC_LOFI", "Nujabes"), timestamp = now - 4000, playCount = 4)
        )

        val seeds = selectRecommendationSeeds(
            history = history,
            catalogSongs = emptyList(),
            isRefresh = false,
            nowMs = now,
            shuffleSeed = 42L
        )

        assertEquals("j1", seeds.primarySeed?.id)
        assertNotEquals(primaryArtistKey(seeds.primarySeed!!), primaryArtistKey(seeds.contrastSeed!!))
        assertNotEquals(primaryArtistKey(seeds.primarySeed!!), primaryArtistKey(seeds.pivotSeed!!))
        assertNotEquals(primaryArtistKey(seeds.contrastSeed!!), primaryArtistKey(seeds.pivotSeed!!))
    }

    @Test
    fun `selectRecommendationSeeds rotates targetArtist and avoids visited pivots on refresh`() {
        val now = 1_000_000_000_000L
        val history = listOf(
            PlayRecord(song("a1", "UC_A", "Artist A"), timestamp = now - 1_000, playCount = 6),
            PlayRecord(song("b1", "UC_B", "Artist B"), timestamp = now - 2_000, playCount = 5),
            PlayRecord(song("c1", "UC_C", "Artist C"), timestamp = now - 3_000, playCount = 4),
            PlayRecord(song("d1", "UC_D", "Artist D"), timestamp = now - 4_000, playCount = 3)
        )

        val refresh0 = selectRecommendationSeeds(
            history = history,
            catalogSongs = emptyList(),
            visitedSeedIds = setOf("c1"),
            isRefresh = true,
            refreshIndex = 0,
            nowMs = now,
            shuffleSeed = 7L
        )
        val refresh1 = selectRecommendationSeeds(
            history = history,
            catalogSongs = emptyList(),
            visitedSeedIds = setOf("c1"),
            isRefresh = true,
            refreshIndex = 1,
            nowMs = now,
            shuffleSeed = 7L
        )

        assertNotEquals(refresh0.targetArtist?.id, refresh1.targetArtist?.id)
        assertNotEquals("c1", refresh0.pivotSeed?.id)
    }

    @Test
    fun `buildBalancedSongPool caps artist dominance and omits emergency fallback when live songs exist`() {
        val sameArtist = (1..5).map { song("s$it", "UC_DOM", "Dominant") }
        val otherArtist = (1..4).map { song("o$it", "UC_OTH", "Other") }
        val catalog = (1..4).map { song("c$it", "UC_CAT$it", "Catalog $it") }
        val emergency = listOf(song("em1", "UC_EM", "Fixed Fallback"))

        val pool = buildBalancedSongPool(
            primarySources = listOf(sameArtist, otherArtist),
            catalogFallback = catalog,
            emergencyFallback = emergency,
            maxPerArtist = 2,
            maxItems = 8
        )

        assertEquals(8, pool.size)
        assertTrue(pool.count { primaryArtistKey(it) == "UC_DOM" } <= 2)
        assertTrue(pool.count { primaryArtistKey(it) == "UC_OTH" } <= 2)
        assertFalse(pool.any { it.id == "em1" })
        assertEquals(pool.size, pool.map { it.id }.distinct().size)
    }

    @Test
    fun `buildBalancedSongPool uses emergency fallback only when all dynamic sources are empty`() {
        val emergency = listOf(
            song("em1", "UC_EM1", "Fallback 1"),
            song("em2", "UC_EM2", "Fallback 2")
        )

        val pool = buildBalancedSongPool(
            primarySources = emptyList(),
            catalogFallback = emptyList(),
            emergencyFallback = emergency,
            maxItems = 10
        )

        assertEquals(listOf("em1", "em2"), pool.map { it.id })
    }

    @Test
    fun `shouldRefreshRecommendations skips single track changes within cooldown`() {
        val fetchedAt = 1_000_000L
        // 1 or 2 new songs within 10 minutes should NOT hit the network
        assertFalse(
            shouldRefreshRecommendations(
                lastFetchAtMs = fetchedAt,
                nowMs = fetchedAt + 60_000L,
                hasRecommendations = true,
                lastSeedSongId = "s1",
                currentSongId = "s2",
                playsSinceLastFetch = 1
            )
        )
        assertFalse(
            shouldRefreshRecommendations(
                lastFetchAtMs = fetchedAt,
                nowMs = fetchedAt + 5 * 60_000L,
                hasRecommendations = true,
                lastSeedSongId = "s1",
                currentSongId = "s3",
                playsSinceLastFetch = 2
            )
        )
        // Same song never refetches even after cooldown
        assertFalse(
            shouldRefreshRecommendations(
                lastFetchAtMs = fetchedAt,
                nowMs = fetchedAt + RECOMMENDATION_REFRESH_COOLDOWN_MS + 1_000L,
                hasRecommendations = true,
                lastSeedSongId = "s1",
                currentSongId = "s1",
                playsSinceLastFetch = 5
            )
        )
        // 3+ new tracks triggers refresh
        assertTrue(
            shouldRefreshRecommendations(
                lastFetchAtMs = fetchedAt,
                nowMs = fetchedAt + 60_000L,
                hasRecommendations = true,
                lastSeedSongId = "s1",
                currentSongId = "s4",
                playsSinceLastFetch = RECOMMENDATION_MIN_NEW_PLAYS
            )
        )
        // Cooldown elapsed with a new track triggers refresh
        assertTrue(
            shouldRefreshRecommendations(
                lastFetchAtMs = fetchedAt,
                nowMs = fetchedAt + RECOMMENDATION_REFRESH_COOLDOWN_MS,
                hasRecommendations = true,
                lastSeedSongId = "s1",
                currentSongId = "s2",
                playsSinceLastFetch = 1
            )
        )
        // Manual refresh always bypasses cooldown
        assertTrue(
            shouldRefreshRecommendations(
                lastFetchAtMs = fetchedAt,
                nowMs = fetchedAt + 1_000L,
                hasRecommendations = true,
                lastSeedSongId = "s1",
                currentSongId = "s1",
                playsSinceLastFetch = 0,
                isManualRefresh = true
            )
        )
    }
}
