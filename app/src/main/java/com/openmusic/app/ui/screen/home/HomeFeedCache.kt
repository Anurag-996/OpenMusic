package com.openmusic.app.ui.screen.home

import com.openmusic.app.domain.model.HomeChip
import com.openmusic.app.domain.model.HomeSection
import com.openmusic.app.domain.model.Song
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

internal const val HOME_FEED_CACHE_TTL_MS = 30 * 60 * 1000L // 30 minutes

/**
 * Disk snapshot of the Home catalog, chips, and recommendation pools so cold app
 * restarts render immediately with zero network traffic while the cache is fresh.
 */
@Serializable
internal data class CachedHomeFeed(
    val savedAtMs: Long,
    val recommendationsSavedAtMs: Long = 0L,
    val lastSeedSongId: String? = null,
    val chips: List<HomeChip> = emptyList(),
    val catalogSections: List<HomeSection> = emptyList(),
    val recommendedShelves: List<RecommendationShelf> = emptyList(),
    val relatedSongs: List<Song> = emptyList(),
    val contrastSongs: List<Song> = emptyList(),
    val secondaryRelatedSongs: List<Song> = emptyList()
) {
    fun isFresh(nowMs: Long = System.currentTimeMillis(), ttlMs: Long = HOME_FEED_CACHE_TTL_MS): Boolean {
        val age = (nowMs - savedAtMs).coerceAtLeast(0L)
        return catalogSections.isNotEmpty() && age < ttlMs
    }
}

/**
 * Small JSON file cache backing [HomeViewModel] across cold starts.
 */
class HomeFeedCache(
    private val cacheFile: File
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Synchronized
    internal fun load(): CachedHomeFeed? {
        return try {
            if (!cacheFile.exists()) return null
            json.decodeFromString(CachedHomeFeed.serializer(), cacheFile.readText())
        } catch (_: Exception) {
            null
        }
    }

    @Synchronized
    internal fun save(snapshot: CachedHomeFeed) {
        try {
            cacheFile.parentFile?.mkdirs()
            cacheFile.writeText(json.encodeToString(CachedHomeFeed.serializer(), snapshot))
        } catch (_: Exception) {
            // Non-fatal cache write failure.
        }
    }
}
