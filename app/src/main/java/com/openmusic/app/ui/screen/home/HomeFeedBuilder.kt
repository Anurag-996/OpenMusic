package com.openmusic.app.ui.screen.home

import com.openmusic.app.domain.model.Album
import com.openmusic.app.domain.model.HomeChip
import com.openmusic.app.domain.model.HomeSection
import com.openmusic.app.domain.model.MoodGenreItem
import com.openmusic.app.domain.model.Song
import kotlin.random.Random

private val PODCAST_SECTION_REGEX = Regex("\\bpodcasts?\\b|\\bepisodes?\\b|\\bshows?\\b", RegexOption.IGNORE_CASE)
private val PODCAST_DURATION_REGEX = Regex("\\b(hr|hrs|hour|hours|min|mins|minute|minutes)\\b", RegexOption.IGNORE_CASE)

/** True when a catalog shelf title represents podcast/episode/show content. */
internal fun isPodcastSection(title: String): Boolean =
    PODCAST_SECTION_REGEX.containsMatchIn(title)

/**
 * True when an individual [Song] looks like a podcast episode rather than a music track
 * (YouTube Music podcast browse ID, `"min"`/`"hr"` duration label, 20+ min length, or
 * explicit podcast album title).
 */
internal fun isPodcastLikeSong(song: Song): Boolean {
    if (song.album?.id?.startsWith("MPSP") == true) return true
    val durText = song.durationText
    if (!durText.isNullOrBlank() && PODCAST_DURATION_REGEX.containsMatchIn(durText)) return true
    if ((song.durationSeconds ?: 0) >= 1_200) return true
    if (song.album?.title?.contains("podcast", ignoreCase = true) == true) return true
    return false
}

/**
 * Randomly samples 5-6 podcast categories, and 5-6 items per category,
 * ensuring dynamic rotation across loads and pull-to-refresh cycles.
 */
internal fun samplePodcastSections(pool: List<HomeSection>): List<HomeSection> {
    if (pool.isEmpty()) return emptyList()
    val targetShelvesCount = if (pool.size >= 6) (5..6).random() else pool.size
    return pool.shuffled().take(targetShelvesCount).map { section ->
        val targetItemsCount = if (section.songs.size >= 6 || section.playlists.size >= 6) (5..6).random() else 6
        section.copy(
            songs = if (section.songs.size > targetItemsCount) section.songs.shuffled().take(targetItemsCount) else section.songs,
            playlists = if (section.playlists.size > targetItemsCount) section.playlists.shuffled().take(targetItemsCount) else section.playlists,
            albums = if (section.albums.size > targetItemsCount) section.albums.shuffled().take(targetItemsCount) else section.albums
        )
    }
}

/**
 * Seamlessly anchors the actively playing song into Slot 0 without shifting or corrupting
 * the 9-per-page grid layout, preserving the Lucky Die permanently in Slot 8 of Page 0.
 */
internal fun HomeViewModel.updateSlot0WithActiveSong(items: List<SpeedDialItem>, activeSong: Song?): List<SpeedDialItem> {
    if (activeSong == null || items.isEmpty() || isPodcastLikeSong(activeSong)) return items
    if (items.firstOrNull()?.song?.id == activeSong.id) return items

    val mutable = items.toMutableList()
    val oldSlot0 = mutable.firstOrNull()
    val newSlot0 = SpeedDialItem(
        id = "sd_${activeSong.id}",
        title = activeSong.title,
        subtitle = activeSong.artistNames,
        artworkUrl = activeSong.artworkUrl,
        song = activeSong
    )

    val existingIndex = mutable.indexOfFirst { it.song?.id == activeSong.id }
    if (existingIndex > 0) {
        // Swap existing slot with the old Slot 0 track to keep exact 27-item count and prevent page drift
        if (oldSlot0 != null && !oldSlot0.isLucky) {
            mutable[existingIndex] = oldSlot0
        }
    }
    mutable[0] = newSlot0

    // Guarantee Lucky Die is ALWAYS fixed at index 8 (Slot 8 on Page 0)
    if (mutable.size > 8 && !mutable[8].isLucky) {
        val luckyIndex = mutable.indexOfFirst { it.isLucky }
        if (luckyIndex != -1) {
            val displaced = mutable[8]
            mutable[8] = mutable[luckyIndex]
            mutable[luckyIndex] = displaced
        } else {
            mutable[8] = SpeedDialItem(
                id = "lucky_shuffle",
                title = "Lucky Mix",
                subtitle = null,
                isLucky = true
            )
        }
    }
    return mutable
}

/**
 * Rebuilds the unified [HomeFeedState] with strict deduplication across sections.
 * When [isRefresh] is true, items are shuffled to surface fresh content on pull-to-refresh.
 * Shuffles use salted [Random]s over the refresh gesture's seed, so the pipeline's
 * repeated emissions settle on one identical order instead of flickering.
 * When [preserveSpeedDial] is true, the existing speed dial items are kept to prevent
 * periodic background events (e.g. playback ticks) from resetting the user's view.
 */
@Synchronized
internal fun HomeViewModel.rebuildFeed(isRefresh: Boolean = false, preserveSpeedDial: Boolean = false) {
    val seenSongIds = mutableSetOf<String>()
    val seenAlbumIds = mutableSetOf<String>()

    val allowExplicit = appSettings?.allowExplicit?.value ?: true
    val hideUnplayable = appSettings?.hideUnplayable?.value ?: false
    val unplayable = if (hideUnplayable) unplayableIdsLookup() else emptySet()
    val usePersonalization = (appSettings?.personalizedDiscovery?.value ?: true) &&
        !(appSettings?.privateSession?.value ?: false)
    fun filterSong(song: Song): Boolean =
        (allowExplicit || !com.openmusic.app.data.settings.AppSettings.isSongExplicit(song)) &&
            (!hideUnplayable || song.id !in unplayable)

    // Exclude podcast/episode shelves and podcast-like tracks from Speed Dial & Quick Picks
    // (while keeping the dedicated podcast shelves lower on Home untouched).
    val podcastSongIds = rawCatalogSections
        .filter { isPodcastSection(it.title) }
        .flatMap { it.songs }
        .map { it.id }
        .toSet()
    val musicCatalogSections = rawCatalogSections.filterNot { isPodcastSection(it.title) }
    fun filterMusicForHighlights(song: Song): Boolean =
        filterSong(song) && song.id !in podcastSongIds && !isPodcastLikeSong(song)

    // 1. Continue Listening: Most recently played track (when personalization & Private Session allow)
    val continueListening = if (usePersonalization) {
        listeningHistoryManager.getLastPlayedSong()?.takeIf(::filterSong)
    } else {
        null
    }
    if (continueListening != null) {
        seenSongIds.add(continueListening.id)
    }

    // 2. Speed Dial items (3x3 square pagination: 8 top songs + 1 Lucky Die on page 0, up to 26 songs total)
    val catalogQuickPicksSection = musicCatalogSections.firstOrNull {
        it.title.contains("quick", ignoreCase = true) ||
        it.title.contains("picks", ignoreCase = true) ||
        it.songs.isNotEmpty()
    }
    val catalogQuickPicks = (catalogQuickPicksSection?.songs ?: emptyList()).filter(::filterMusicForHighlights)
    val allCatalogSongs = musicCatalogSections.flatMap { it.songs }.filter(::filterMusicForHighlights)

    val rankedHistoryRecords = if (usePersonalization) {
        rankTasteRecords(rawHistory).filter { filterSong(it.song) }
    } else {
        emptyList()
    }
    val userFrequentMusicSongs = rankedHistoryRecords.map { it.song }.filter(::filterMusicForHighlights)

    // One gesture, one order per pool: a salted Random over the refresh seed
    // reproduces the identical shuffle on every pipeline emission, so rows
    // settle once instead of re-rolling per stage.
    fun <T> refreshOrder(source: List<T>, salt: Long): List<T> =
        if (isRefresh) source.shuffled(Random(refreshShuffleSeed + salt)) else source

    // Active anchor song (playing song or last played music track — never a podcast)
    val activeSong = continueListening?.takeIf(::filterMusicForHighlights)
        ?: userFrequentMusicSongs.firstOrNull()
        ?: rawRelatedSongs.firstOrNull(::filterMusicForHighlights)

    val hasRealSongs = cachedSpeedDialItems.count { it.song != null } >= 8
    val cacheHasBlockedSong = cachedSpeedDialItems.any { it.song != null && !filterMusicForHighlights(it.song) }
    val speedDialList: List<SpeedDialItem> = if (preserveSpeedDial && hasRealSongs && !cacheHasBlockedSong) {
        val updated = updateSlot0WithActiveSong(cachedSpeedDialItems, activeSong)
        cachedSpeedDialItems = updated
        updated
    } else if (!isRefresh && hasRealSongs && !cacheHasBlockedSong && catalogQuickPicks.isEmpty() && allCatalogSongs.isEmpty() &&
        rawRelatedSongs.isEmpty() && rawContrastSongs.isEmpty() && rawSecondaryRelatedSongs.isEmpty()
    ) {
        val updated = updateSlot0WithActiveSong(cachedSpeedDialItems, activeSong)
        cachedSpeedDialItems = updated
        updated
    } else {
        val relatedPool = refreshOrder(rawRelatedSongs.filter(::filterMusicForHighlights), 21L)
        val contrastPool = refreshOrder(rawContrastSongs.filter(::filterMusicForHighlights), 22L)
        val pivotPool = refreshOrder(rawSecondaryRelatedSongs.filter(::filterMusicForHighlights), 23L)
        val historyPool = if (isRefresh) {
            userFrequentMusicSongs.take(4) + refreshOrder(userFrequentMusicSongs.drop(4), 24L)
        } else {
            userFrequentMusicSongs
        }
        val liveCatalogPool = refreshOrder((catalogQuickPicks + allCatalogSongs).distinctBy { it.id }, 25L)
        val emergencyPool = refreshOrder(defaultFallbackSongs.filter(::filterMusicForHighlights), 26L)

        val excludedForSpeedDial = mutableSetOf<String>()
        val generated = mutableListOf<SpeedDialItem>()
        if (activeSong != null) {
            excludedForSpeedDial.add(activeSong.id)
            generated.add(
                SpeedDialItem(
                    id = "sd_${activeSong.id}_0",
                    title = activeSong.title,
                    subtitle = activeSong.artistNames,
                    artworkUrl = activeSong.artworkUrl,
                    song = activeSong
                )
            )
        }

        val targetSongCount = 26
        val balancedSongs = buildBalancedSongPool(
            primarySources = listOf(relatedPool, contrastPool, pivotPool, historyPool),
            catalogFallback = liveCatalogPool,
            emergencyFallback = emergencyPool,
            excludedIds = excludedForSpeedDial,
            maxPerArtist = 2,
            maxItems = (targetSongCount - generated.size).coerceAtLeast(0)
        )

        balancedSongs.forEach { song ->
            // Guarantee Lucky Mix occupies Slot 8 on Page 0.
            if (generated.size == 8) {
                generated.add(
                    SpeedDialItem(
                        id = "lucky_shuffle",
                        title = "Lucky Mix",
                        subtitle = null,
                        isLucky = true
                    )
                )
            }
            generated.add(
                SpeedDialItem(
                    id = "sd_${song.id}_${generated.size}",
                    title = song.title,
                    subtitle = song.artistNames,
                    artworkUrl = song.artworkUrl,
                    song = song
                )
            )
        }

        if (generated.size == 8 || (generated.isNotEmpty() && generated.none { it.isLucky })) {
            val insertAt = generated.size.coerceAtMost(8)
            generated.add(
                insertAt,
                SpeedDialItem(
                    id = "lucky_shuffle",
                    title = "Lucky Mix",
                    subtitle = null,
                    isLucky = true
                )
            )
        }

        cachedSpeedDialItems = generated
        val songsToPersist = generated.mapNotNull { it.song }
        if (songsToPersist.isNotEmpty()) {
            listeningHistoryManager.saveCachedSpeedDial(songsToPersist)
        }
        generated
    }

    // 3. Quick Picks: Artist-diverse blend of ranked history, related seeds, and live music catalog (no podcasts)
    val quickPicks = buildBalancedSongPool(
        primarySources = listOf(
            if (isRefresh) refreshOrder(userFrequentMusicSongs.take(8), 30L) else userFrequentMusicSongs.take(6),
            refreshOrder(rawRelatedSongs.filter(::filterMusicForHighlights), 31L),
            refreshOrder(rawContrastSongs.filter(::filterMusicForHighlights), 32L),
            refreshOrder(rawSecondaryRelatedSongs.filter(::filterMusicForHighlights), 33L)
        ),
        catalogFallback = refreshOrder((catalogQuickPicks + allCatalogSongs).distinctBy { it.id }, 34L),
        emergencyFallback = refreshOrder(defaultFallbackSongs.filter(::filterMusicForHighlights), 35L),
        excludedIds = setOfNotNull(continueListening?.id),
        maxPerArtist = 2,
        maxItems = 18
    )

    if (selectedChip == null && selectedMoodGenre == null) {
        quickPicks.take(6).forEach { seenSongIds.add(it.id) }
    }

    // 4. Filter and deduplicate recommended shelves (suppressed during chip/genre filtering)
    val filteredRecommendedShelves = if (selectedChip != null || selectedMoodGenre != null) {
        emptyList()
    } else {
        rawRecommendationShelves.mapNotNull { shelf ->
            val shelfSongs = shelf.songs.filter { filterSong(it) && it.id !in seenSongIds }.distinctBy { it.id }
            val shelfAlbums = shelf.albums.filter { it.id !in seenAlbumIds }.distinctBy { it.id }

            if (shelfSongs.isEmpty() && shelfAlbums.isEmpty()) {
                null
            } else {
                shelfSongs.forEach { seenSongIds.add(it.id) }
                shelfAlbums.forEach { seenAlbumIds.add(it.id) }
                shelf.copy(songs = shelfSongs, albums = shelfAlbums)
            }
        }
    }

    // 5. Catalog sections: preserve each curated section's authentic title and filter out seen items
    val baseSections = if (selectedChip != null || selectedMoodGenre != null) {
        rawCatalogSections
    } else {
        rawCatalogSections.filter { it != catalogQuickPicksSection }
    }
    val seenPlaylistIds = mutableSetOf<String>()
    val remainingSections = baseSections
        .mapNotNull { section ->
            val filteredSongs = section.songs.filter { filterSong(it) && it.id !in seenSongIds }.distinctBy { it.id }
            val filteredAlbums = section.albums.filter { it.id !in seenAlbumIds }.distinctBy { it.id }
            val filteredPlaylists = section.playlists.filter { it.id !in seenPlaylistIds }.distinctBy { it.id }

            if (filteredSongs.isEmpty() && filteredAlbums.isEmpty() && filteredPlaylists.isEmpty()) {
                null
            } else {
                filteredSongs.forEach { seenSongIds.add(it.id) }
                filteredAlbums.forEach { seenAlbumIds.add(it.id) }
                filteredPlaylists.forEach { seenPlaylistIds.add(it.id) }
                section.copy(songs = filteredSongs, albums = filteredAlbums, playlists = filteredPlaylists)
            }
        }

    // Settled once per refresh gesture via salted refreshOrder seeds, so the
    // row keeps one stable order across pipeline emissions. New Phase-2 items
    // still join deterministically rather than re-randomizing the row.
    val moodsToDisplay = refreshOrder(rawMoods, 41L)
    val genresToDisplay = refreshOrder(rawGenres, 42L)

    _feedState.value = HomeFeedState(
        chips = rawChips,
        selectedChip = selectedChip,
        moodItems = moodsToDisplay,
        genreItems = genresToDisplay,
        selectedMoodGenre = selectedMoodGenre,
        speedDialItems = speedDialList,
        continueListening = continueListening,
        becauseYouListenedToTitle = continueListening?.title,
        becauseYouListenedToSongs = filteredRecommendedShelves.firstOrNull { it.id.startsWith("because_") }?.songs ?: emptyList(),
        quickPicks = quickPicks,
        heavyRotation = rankedHistoryRecords
            .filter { it.playCount >= 2 }
            .map { it.song }
            .take(12),
        recommendedShelves = filteredRecommendedShelves,
        catalogSections = remainingSections,
        isCatalogLoading = isCatalogLoading,
        isRecommendationsLoading = isRecommendationsLoading,
        isRefreshing = _feedState.value.isRefreshing,
        refreshCount = refreshCount,
        isPersonalized = usePersonalization,
        errorMessage = null
    )
}
