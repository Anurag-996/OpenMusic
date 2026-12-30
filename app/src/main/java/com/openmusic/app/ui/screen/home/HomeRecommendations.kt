package com.openmusic.app.ui.screen.home

import androidx.lifecycle.viewModelScope
import com.openmusic.app.domain.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

internal fun HomeViewModel.fetchRecommendations(isRefresh: Boolean = false, newSeedSong: Song? = null) {
    recommendationJob?.cancel()
    recommendationJob = viewModelScope.launch(Dispatchers.IO) {
        fetchRecommendationsInternal(isRefresh = isRefresh, newSeedSong = newSeedSong)
        val hasNewRelated = rawRelatedSongs.isNotEmpty() ||
            rawContrastSongs.isNotEmpty() ||
            rawSecondaryRelatedSongs.isNotEmpty()
        val preserve = if (isRefresh) false else (!hasNewRelated && cachedSpeedDialItems.isNotEmpty())
        rebuildFeed(isRefresh = isRefresh, preserveSpeedDial = preserve)
        persistHomeFeedCache()
    }
}

internal suspend fun HomeViewModel.fetchRecommendationsInternal(
    isRefresh: Boolean = false,
    newSeedSong: Song? = null
) {
    isRecommendationsLoading = true
    try {
        if (appSettings?.offlineMode?.value == true) {
            return
        }
        val usePersonalization = (appSettings?.personalizedDiscovery?.value ?: true) &&
            !(appSettings?.privateSession?.value ?: false)
        if (!usePersonalization) {
            rawRecommendationShelves = emptyList()
            rawRelatedSongs = emptyList()
            rawContrastSongs = emptyList()
            rawSecondaryRelatedSongs = emptyList()
            lastRecommendedSeedSongId = null
            return
        }
        val allowExplicit = appSettings?.allowExplicit?.value ?: true
        val hideUnplayable = appSettings?.hideUnplayable?.value ?: false
        val unplayable = if (hideUnplayable) unplayableIdsLookup() else emptySet()
        val podcastSongIds = rawCatalogSections
            .filter { isPodcastSection(it.title) }
            .flatMap { it.songs }
            .map { it.id }
            .toSet()
        fun filterSongs(list: List<Song>): List<Song> = list.filter { song ->
            (allowExplicit || !com.openmusic.app.data.settings.AppSettings.isSongExplicit(song)) &&
                (!hideUnplayable || song.id !in unplayable) &&
                song.id !in podcastSongIds &&
                !isPodcastLikeSong(song)
        }

        val catalogSongs = filterSongs(
            rawCatalogSections
                .filterNot { isPodcastSection(it.title) }
                .flatMap { it.songs }
                .distinctBy { it.id }
        )
    val shuffleSeed = refreshShuffleSeed.takeIf { it != 0L } ?: System.currentTimeMillis()
    val seeds = selectRecommendationSeeds(
        history = if (usePersonalization) rawHistory.filterNot { isPodcastLikeSong(it.song) || it.song.id in podcastSongIds } else emptyList(),
        catalogSongs = catalogSongs,
        overridePrimarySeed = if (usePersonalization) newSeedSong?.takeUnless { isPodcastLikeSong(it) || it.id in podcastSongIds } else null,
        visitedSeedIds = visitedSeedIds,
        isRefresh = isRefresh,
        refreshIndex = refreshCount,
        shuffleSeed = shuffleSeed
    )

    val seedSong = seeds.primarySeed
    val contrastSeed = seeds.contrastSeed
    val pivotSeed = seeds.pivotSeed
    val targetArtist = seeds.targetArtist
    val needFallbackCharts = catalogSongs.isEmpty()

    if (isRefresh) {
        contrastSeed?.id?.let { visitedSeedIds.add(it) }
        pivotSeed?.id?.let { visitedSeedIds.add(it) }
        if (visitedSeedIds.size > 30) {
            visitedSeedIds.clear()
        }
    }

    val shelves = mutableListOf<RecommendationShelf>()

    coroutineScope {
        val primaryDeferred = async {
            if (seedSong != null) {
                musicRepository.getRelatedSongs(seedSong.id).getOrNull().orEmpty()
            } else emptyList()
        }

        val contrastDeferred = async {
            if (contrastSeed != null && contrastSeed.id != seedSong?.id) {
                musicRepository.getRelatedSongs(contrastSeed.id).getOrNull().orEmpty()
            } else emptyList()
        }

        val pivotDeferred = async {
            if (pivotSeed != null && pivotSeed.id != seedSong?.id && pivotSeed.id != contrastSeed?.id) {
                musicRepository.getRelatedSongs(pivotSeed.id).getOrNull().orEmpty()
            } else emptyList()
        }

        val artistDeferred = async {
            val name = targetArtist?.name?.takeIf { it.isNotBlank() }
            if (name != null) {
                musicRepository.searchAll(name).getOrNull()
            } else null
        }

        val fallbackChartsDeferred = async {
            if (needFallbackCharts) {
                musicRepository.search("Top music charts").getOrNull().orEmpty()
            } else emptyList()
        }

        val primaryRelated = filterSongs(primaryDeferred.await())
        val contrastRelated = filterSongs(contrastDeferred.await())
        val pivotRelated = filterSongs(pivotDeferred.await())
        val artistData = artistDeferred.await()?.let { data ->
            data.copy(songs = filterSongs(data.songs))
        }
        val fallbackCharts = filterSongs(fallbackChartsDeferred.await())

        rawRelatedSongs = primaryRelated.distinctBy { it.id }
        rawContrastSongs = contrastRelated.distinctBy { it.id }
        rawSecondaryRelatedSongs = pivotRelated.distinctBy { it.id }

        // Priority 1: Related to the active/most recent song
        val mainRelated = primaryRelated.ifEmpty { pivotRelated }
        if (mainRelated.isNotEmpty() && seedSong != null) {
            val pool = if (isRefresh) mainRelated.shuffled() else mainRelated
            shelves.add(
                RecommendationShelf(
                    id = "because_${seedSong.id}",
                    title = "Because You Listened To",
                    subtitle = seedSong.title,
                    isSubtitleEmphasized = true,
                    songs = pool.take(12)
                )
            )
        }

        // Priority 2: Related to a distinct artist from the user's history/catalog (genre-agnostic contrast)
        if (contrastRelated.isNotEmpty() && contrastSeed != null) {
            val pool = if (isRefresh) contrastRelated.shuffled() else contrastRelated
            shelves.add(
                RecommendationShelf(
                    id = "contrast_${contrastSeed.id}",
                    title = "Because You Love",
                    subtitle = contrastSeed.title,
                    isSubtitleEmphasized = true,
                    songs = pool.take(12)
                )
            )
        }

        // Priority 3: Similar to a top affinity artist (rotates across top 4 artists on refresh)
        if (artistData != null && targetArtist != null && (artistData.songs.isNotEmpty() || artistData.albums.isNotEmpty())) {
            shelves.add(
                RecommendationShelf(
                    id = "artist_${targetArtist.name.hashCode()}",
                    title = "Similar to ${targetArtist.name}",
                    subtitle = "Tracks and albums matching this vibe",
                    songs = (if (isRefresh) artistData.songs.shuffled() else artistData.songs).take(8),
                    albums = artistData.albums.take(6),
                    anchorArtist = targetArtist
                )
            )
        }

        // Priority 4: Exploration wave from a rotating unvisited seed (or catalog track on cold start)
        if (pivotRelated.isNotEmpty() && pivotSeed != null) {
            val pool = if (isRefresh) pivotRelated.shuffled() else pivotRelated
            shelves.add(
                RecommendationShelf(
                    id = "daily_${pivotSeed.id}",
                    title = "Discovery Wave",
                    subtitle = "Inspired by ${pivotSeed.title}",
                    songs = pool.take(10)
                )
            )
        }

        // Offline/empty-catalog fallback only: avoid fixed generic chart queries when live Home catalog exists
        if (needFallbackCharts && fallbackCharts.isNotEmpty()) {
            val pool = if (isRefresh) fallbackCharts.shuffled() else fallbackCharts
            shelves.add(
                RecommendationShelf(
                    id = "trending_charts",
                    title = "Trending Right Now",
                    subtitle = "Popular tracks",
                    songs = pool.take(12)
                )
            )
        }
    }

        rawRecommendationShelves = shelves
        lastRecommendedSeedSongId = seedSong?.id
        lastRecommendationsFetchAtMs = System.currentTimeMillis()
        playsSinceLastRecommendationFetch = 0
    } finally {
        isRecommendationsLoading = false
    }
}
