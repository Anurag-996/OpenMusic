package com.openmusic.app.ui.screen.home

import com.openmusic.app.data.history.PlayRecord
import com.openmusic.app.domain.model.ArtistRef
import com.openmusic.app.domain.model.Song
import kotlin.math.ln
import kotlin.random.Random

/**
 * Genre-agnostic seed selection derived from the user's actual listening taste.
 */
internal data class RecommendationSeeds(
    val primarySeed: Song? = null,
    val contrastSeed: Song? = null,
    val pivotSeed: Song? = null,
    val targetArtist: ArtistRef? = null
)

private const val RECENCY_HALF_LIFE_HOURS = 48.0
private const val MS_PER_HOUR = 3_600_000.0
internal const val RECOMMENDATION_REFRESH_COOLDOWN_MS = 10 * 60 * 1000L // 10 minutes
internal const val RECOMMENDATION_MIN_NEW_PLAYS = 3

/**
 * Decides whether Home should spend network requests fetching fresh recommendations.
 * Prevents refetching on every song start/skip while keeping Home fresh on resume
 * after enough time or listening activity, or immediately on manual refresh.
 */
internal fun shouldRefreshRecommendations(
    lastFetchAtMs: Long,
    nowMs: Long,
    hasRecommendations: Boolean,
    lastSeedSongId: String?,
    currentSongId: String?,
    playsSinceLastFetch: Int,
    isManualRefresh: Boolean = false
): Boolean {
    if (isManualRefresh) return true
    if (currentSongId == null) return false
    if (!hasRecommendations || lastFetchAtMs == 0L) return true
    if (currentSongId == lastSeedSongId) return false
    val elapsedMs = (nowMs - lastFetchAtMs).coerceAtLeast(0L)
    return elapsedMs >= RECOMMENDATION_REFRESH_COOLDOWN_MS ||
        playsSinceLastFetch >= RECOMMENDATION_MIN_NEW_PLAYS
}

/**
 * Canonical artist bucket key used to enforce artist diversity in home pools.
 */
internal fun primaryArtistKey(song: Song): String {
    val first = song.artists.firstOrNull()
    val id = first?.id?.trim().orEmpty()
    if (id.startsWith("UC")) return id
    val normalizedName = (first?.name ?: song.artistNames)
        .lowercase()
        .replace(Regex("[^a-z0-9]+"), " ")
        .trim()
    return normalizedName.ifEmpty { song.id }
}

/**
 * Scores listening history by combining log-scaled play frequency with smooth
 * recency decay so recent taste leads while older binges fade naturally.
 */
internal fun rankTasteRecords(
    history: List<PlayRecord>,
    nowMs: Long = System.currentTimeMillis()
): List<PlayRecord> {
    if (history.isEmpty()) return emptyList()
    return history
        .distinctBy { it.song.id }
        .sortedByDescending { record ->
            val ageHours = ((nowMs - record.timestamp).coerceAtLeast(0L)) / MS_PER_HOUR
            val recencyWeight = 1.0 / (1.0 + ageHours / RECENCY_HALF_LIFE_HOURS)
            val frequencyWeight = 1.0 + ln(1.0 + record.playCount.coerceAtLeast(1).toDouble())
            frequencyWeight * recencyWeight
        }
}

/**
 * Aggregates artist affinity scores directly from ranked listening records.
 */
internal fun rankTasteArtists(
    history: List<PlayRecord>,
    nowMs: Long = System.currentTimeMillis()
): List<ArtistRef> {
    if (history.isEmpty()) return emptyList()
    val scores = mutableMapOf<String, Double>()
    val refs = mutableMapOf<String, ArtistRef>()

    history.forEach { record ->
        val ageHours = ((nowMs - record.timestamp).coerceAtLeast(0L)) / MS_PER_HOUR
        val recencyWeight = 1.0 / (1.0 + ageHours / RECENCY_HALF_LIFE_HOURS)
        val frequencyWeight = 1.0 + ln(1.0 + record.playCount.coerceAtLeast(1).toDouble())
        val contribution = frequencyWeight * recencyWeight

        record.song.artists.forEach { artist ->
            val key = if (artist.id.startsWith("UC")) {
                artist.id
            } else {
                artist.name.lowercase().replace(Regex("[^a-z0-9]+"), " ").trim()
            }
            if (key.isNotEmpty() && artist.name.isNotBlank()) {
                scores[key] = (scores[key] ?: 0.0) + contribution
                val existing = refs[key]
                if (existing == null || (!existing.id.startsWith("UC") && artist.id.startsWith("UC"))) {
                    refs[key] = artist
                }
            }
        }
    }

    return scores.entries
        .sortedByDescending { it.value }
        .mapNotNull { refs[it.key] }
}

/**
 * Selects up to three distinct, genre-agnostic recommendation seeds plus a
 * target artist purely from listening history and live catalog songs:
 * - [primarySeed]: most recent / active track.
 * - [contrastSeed]: highest-scoring track from a *different* primary artist
 *   (falling back to live catalog when the user only has one artist so far).
 * - [pivotSeed]: another distinct unvisited track for exploration, rotating on refresh.
 * - [targetArtist]: rotates among top affinity artists on refresh so the
 *   "Similar to ..." shelf never stays locked to one artist or genre.
 */
internal fun selectRecommendationSeeds(
    history: List<PlayRecord>,
    catalogSongs: List<Song>,
    overridePrimarySeed: Song? = null,
    visitedSeedIds: Set<String> = emptySet(),
    isRefresh: Boolean = false,
    refreshIndex: Int = 0,
    nowMs: Long = System.currentTimeMillis(),
    shuffleSeed: Long = nowMs
): RecommendationSeeds {
    val rankedRecords = rankTasteRecords(history, nowMs)
    val rankedSongs = rankedRecords.map { it.song }
    val primarySeed = overridePrimarySeed ?: history.maxByOrNull { it.timestamp }?.song

    if (primarySeed == null) {
        val random = Random(shuffleSeed)
        val catalogCandidates = catalogSongs.distinctBy { it.id }
        val pool = if (isRefresh) catalogCandidates.shuffled(random) else catalogCandidates
        val pivot = pool.firstOrNull()
        return RecommendationSeeds(pivotSeed = pivot)
    }

    val primaryArtistKey = primaryArtistKey(primarySeed)
    val random = Random(shuffleSeed)

    val historyOtherArtist = rankedSongs.filter {
        it.id != primarySeed.id && primaryArtistKey(it) != primaryArtistKey
    }
    val catalogOtherArtist = catalogSongs.distinctBy { it.id }.filter {
        it.id != primarySeed.id && primaryArtistKey(it) != primaryArtistKey
    }
    val contrastPool = historyOtherArtist.ifEmpty { catalogOtherArtist }
    val contrastSeed = if (isRefresh && contrastPool.isNotEmpty()) {
        val topContrast = contrastPool.take(6)
        topContrast.firstOrNull { it.id !in visitedSeedIds } ?: topContrast.shuffled(random).first()
    } else {
        contrastPool.firstOrNull()
    }

    val contrastArtistKey = contrastSeed?.let(::primaryArtistKey)
    val pivotCandidates = (rankedSongs + catalogSongs)
        .distinctBy { it.id }
        .filter { it.id != primarySeed.id && it.id != contrastSeed?.id }
    val distinctArtistPivots = pivotCandidates.filter {
        val key = primaryArtistKey(it)
        key != primaryArtistKey && key != contrastArtistKey
    }.ifEmpty { pivotCandidates }
    val unvisitedPivots = distinctArtistPivots.filter { it.id !in visitedSeedIds }
        .ifEmpty { distinctArtistPivots }
    val pivotSeed = if (isRefresh && unvisitedPivots.isNotEmpty()) {
        unvisitedPivots.shuffled(random).first()
    } else {
        unvisitedPivots.firstOrNull()
    }

    val topArtists = rankTasteArtists(history, nowMs)
    val targetArtist = when {
        topArtists.isEmpty() -> primarySeed.artists.firstOrNull()
        isRefresh -> topArtists.take(4).let { pool ->
            pool[refreshIndex.mod(pool.size)]
        }
        else -> topArtists.first()
    }

    return RecommendationSeeds(
        primarySeed = primarySeed,
        contrastSeed = contrastSeed,
        pivotSeed = pivotSeed,
        targetArtist = targetArtist
    )
}

/**
 * Interleaves [sources] in round-robin order so no single seed or genre dominates,
 * deduplicating by song ID and capping occurrences per primary artist.
 */
internal fun interleaveSongSources(
    sources: List<List<Song>>,
    excludedIds: Set<String> = emptySet(),
    maxPerArtist: Int = 2,
    maxItems: Int = 26
): List<Song> {
    if (maxItems <= 0 || sources.isEmpty()) return emptyList()
    val queues = sources.map { ArrayDeque(it.distinctBy { song -> song.id }) }
    val seenIds = excludedIds.toMutableSet()
    val artistCounts = mutableMapOf<String, Int>()
    val result = mutableListOf<Song>()

    var madeProgress = true
    while (result.size < maxItems && madeProgress) {
        madeProgress = false
        for (queue in queues) {
            while (queue.isNotEmpty()) {
                val candidate = queue.removeFirst()
                if (candidate.id in seenIds) continue
                val artistKey = primaryArtistKey(candidate)
                val count = artistCounts[artistKey] ?: 0
                if (count >= maxPerArtist) continue

                seenIds.add(candidate.id)
                artistCounts[artistKey] = count + 1
                result.add(candidate)
                madeProgress = true
                break
            }
            if (result.size >= maxItems) break
        }
    }
    return result
}

/**
 * Builds a balanced song pool from dynamic recommendation & live catalog sources,
 * resorting to [emergencyFallback] only if dynamic sources cannot fill the pool.
 */
internal fun buildBalancedSongPool(
    primarySources: List<List<Song>>,
    catalogFallback: List<Song>,
    emergencyFallback: List<Song>,
    excludedIds: Set<String> = emptySet(),
    maxPerArtist: Int = 2,
    maxItems: Int = 26
): List<Song> {
    val result = mutableListOf<Song>()
    val used = excludedIds.toMutableSet()

    val primary = interleaveSongSources(
        sources = primarySources,
        excludedIds = used,
        maxPerArtist = maxPerArtist,
        maxItems = maxItems
    )
    result.addAll(primary)
    primary.forEach { used.add(it.id) }

    if (result.size < maxItems && catalogFallback.isNotEmpty()) {
        val fromCatalog = interleaveSongSources(
            sources = listOf(catalogFallback),
            excludedIds = used,
            maxPerArtist = maxPerArtist,
            maxItems = maxItems - result.size
        )
        result.addAll(fromCatalog)
        fromCatalog.forEach { used.add(it.id) }
    }

    // Relax artist cap on real/catalog songs before ever falling back to static tracks.
    if (result.size < maxItems) {
        val relaxedReal = (primarySources.flatten() + catalogFallback)
            .distinctBy { it.id }
            .filter { it.id !in used }
            .take(maxItems - result.size)
        result.addAll(relaxedReal)
        relaxedReal.forEach { used.add(it.id) }
    }

    // Emergency offline-only fallback: never mixes in when real/catalog songs fill the pool.
    if (result.isEmpty() && emergencyFallback.isNotEmpty()) {
        result.addAll(
            emergencyFallback
                .distinctBy { it.id }
                .filter { it.id !in used }
                .take(maxItems)
        )
    }

    return result
}
