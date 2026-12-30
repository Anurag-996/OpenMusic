package com.openmusic.app.ui.screen.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForwardIos
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults.Indicator
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil.compose.AsyncImage
import com.openmusic.app.data.history.ListeningHistoryManager
import com.openmusic.app.data.history.PlayRecord
import com.openmusic.app.domain.model.Album
import com.openmusic.app.domain.model.Artist
import com.openmusic.app.domain.model.ArtistRef
import com.openmusic.app.domain.model.HomeChip
import com.openmusic.app.domain.model.HomeSection
import com.openmusic.app.domain.model.MoodGenreItem
import com.openmusic.app.domain.model.Playlist
import com.openmusic.app.domain.model.Song
import com.openmusic.app.ui.screen.mood.curatedMoodCategories
import com.openmusic.app.ui.screen.mood.curatedGenreCategories
import com.openmusic.app.repository.MusicRepository
import com.openmusic.app.repository.SearchResultData
import com.openmusic.app.ui.component.AnimatedEqualizerWave
import com.openmusic.app.ui.component.MediaCard
import com.openmusic.app.ui.component.MoodGenreCard
import com.openmusic.app.ui.component.SongMenuSheet
import com.openmusic.app.ui.component.SkeletonMediaCard
import com.openmusic.app.ui.component.SkeletonSongRow
import com.openmusic.app.ui.component.SkeletonVideoCard
import com.openmusic.app.ui.component.SongItemRow
import com.openmusic.app.ui.component.rememberShimmerBrush
import com.openmusic.app.ui.component.shimmerBackground
import com.openmusic.app.ui.theme.DesignTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Calendar

/**
 * ViewModel managing the Home screen discovery feed, persistent listening history,
 * deduplication, pull-to-refresh gestures, and reactive updates on screen resume.
 *
 * @param musicRepository Catalog data repository.
 * @param listeningHistoryManager User playback history manager.
 */
class HomeViewModel(
    internal val musicRepository: MusicRepository,
    internal val listeningHistoryManager: ListeningHistoryManager,
    internal val homeFeedCache: HomeFeedCache? = null,
    internal val appSettings: com.openmusic.app.data.settings.AppSettings? = null,
    internal val unplayableIdsLookup: () -> Set<String> = { emptySet() },
    internal val isMeteredLookup: () -> Boolean = { false }
) : ViewModel() {

    internal val _feedState = MutableStateFlow(
        HomeFeedState(
            chips = defaultFallbackChips,
            moodItems = defaultFallbackMoods,
            genreItems = defaultFallbackGenres
        )
    )
    val feedState: StateFlow<HomeFeedState> = _feedState.asStateFlow()

    private val _resolvedArtistPreviews = MutableStateFlow<Map<String, Artist?>>(emptyMap())
    val resolvedArtistPreviews: StateFlow<Map<String, Artist?>> = _resolvedArtistPreviews.asStateFlow()
    private val activeArtistResolutionKeys = mutableSetOf<String>()

    // Cached raw data
    internal var rawHistory: List<PlayRecord> = emptyList()
    internal var rawCatalogSections: List<HomeSection> = emptyList()
    internal var defaultCatalogSections: List<HomeSection> = emptyList()
    internal var rawChips: List<HomeChip> = defaultFallbackChips
    internal var rawMoods: List<MoodGenreItem> = defaultFallbackMoods
    internal var rawGenres: List<MoodGenreItem> = defaultFallbackGenres
    internal var rawRecommendationShelves: List<RecommendationShelf> = emptyList()
    internal var rawRelatedSongs: List<Song> = emptyList()
    internal var rawContrastSongs: List<Song> = emptyList()
    internal var rawSecondaryRelatedSongs: List<Song> = emptyList()
    internal var cachedSpeedDialItems: List<SpeedDialItem> = emptyList()
    internal var lastTrackedSongId: String? = null
    internal val visitedSeedIds = mutableSetOf<String>()
    internal var selectedChip: HomeChip? = null
    internal var selectedMoodGenre: MoodGenreItem? = null

    // Recommendation caching & lifecycle
    internal var allPodcastSectionsPool: List<HomeSection> = emptyList()
    internal var recommendationJob: Job? = null
    internal var lastRecommendedSeedSongId: String? = null
    internal var lastRecommendedArtist: String? = null
    internal var lastCatalogFetchAtMs: Long = 0L
    internal var lastRecommendationsFetchAtMs: Long = 0L
    internal var playsSinceLastRecommendationFetch: Int = 0
    internal var isCatalogLoading: Boolean = true
    internal var isRecommendationsLoading: Boolean = false
    internal var refreshCount: Int = 0

    /**
     * Shuffle seed fixed once per pull-to-refresh gesture. Every [rebuildFeed]
     * emission of the same refresh reuses it, so moods/genres keep one stable
     * order instead of re-shuffling on each pipeline stage.
     */
    internal var refreshShuffleSeed: Long = 0L

    init {
        // Step 1: Immediately load local history cache (0ms delay)
        rawHistory = listeningHistoryManager.historyFlow.value
        lastTrackedSongId = rawHistory.firstOrNull()?.song?.id

        // Restore persistent speed dial cache from disk immediately
        val persistedSpeedDialSongs = listeningHistoryManager.getCachedSpeedDial()
        if (persistedSpeedDialSongs.isNotEmpty()) {
            val restored = mutableListOf<SpeedDialItem>()
            // Page 0: First 8 tracks
            persistedSpeedDialSongs.take(8).forEach { song ->
                restored.add(
                    SpeedDialItem(
                        id = "sd_${song.id}",
                        title = song.title,
                        subtitle = song.artistNames,
                        artworkUrl = song.artworkUrl,
                        song = song
                    )
                )
            }
            // Page 0: Slot 8 (9th item) is Lucky Die
            restored.add(
                SpeedDialItem(
                    id = "lucky_shuffle",
                    title = "Lucky Mix",
                    subtitle = null,
                    isLucky = true
                )
            )
            // Page 1 & 2: remaining tracks (up to 18 tracks)
            persistedSpeedDialSongs.drop(8).take(18).forEach { song ->
                restored.add(
                    SpeedDialItem(
                        id = "sd_${song.id}",
                        title = song.title,
                        subtitle = song.artistNames,
                        artworkUrl = song.artworkUrl,
                        song = song
                    )
                )
            }
            val activeSong = listeningHistoryManager.getLastPlayedSong()
            cachedSpeedDialItems = updateSlot0WithActiveSong(restored, activeSong)
        }
        rebuildFeed(isRefresh = false, preserveSpeedDial = cachedSpeedDialItems.isNotEmpty())

        // Step 2: Reactively observe live history updates from playback (local only, 0 network).
        // Network recommendation refreshes happen lazily on Home resume once stale, or on pull-to-refresh.
        viewModelScope.launch {
            listeningHistoryManager.historyFlow.collectLatest { history ->
                rawHistory = history
                val currentLastSongId = history.firstOrNull()?.song?.id
                if (currentLastSongId != null && currentLastSongId != lastTrackedSongId) {
                    lastTrackedSongId = currentLastSongId
                    playsSinceLastRecommendationFetch++
                }
                rebuildFeed(preserveSpeedDial = true)
            }
        }

        // Step 2b: Immediately apply Settings changes (Explicit, Unplayable, Privacy) live.
        appSettings?.let { settings ->
            viewModelScope.launch {
                combine(settings.allowExplicit, settings.hideUnplayable) { a, h -> a to h }
                    .drop(1)
                    .collectLatest {
                        rebuildFeed(isRefresh = false, preserveSpeedDial = false)
                    }
            }
            viewModelScope.launch {
                combine(settings.personalizedDiscovery, settings.privateSession) { p, s -> p to s }
                    .drop(1)
                    .collectLatest { (personalized, privateSess) ->
                        if (!personalized || privateSess) {
                            rawRecommendationShelves = emptyList()
                            rawRelatedSongs = emptyList()
                            rawContrastSongs = emptyList()
                            rawSecondaryRelatedSongs = emptyList()
                            lastRecommendedSeedSongId = null
                            rebuildFeed(isRefresh = false, preserveSpeedDial = false)
                        } else if (!settings.offlineMode.value) {
                            fetchRecommendations(isRefresh = true)
                        } else {
                            rebuildFeed(isRefresh = false, preserveSpeedDial = false)
                        }
                    }
            }
        }

        // Step 3: Load disk Home cache on IO first; skip network calls on cold launch while fresh (< 30 min).
        viewModelScope.launch(Dispatchers.IO) {
            val cached = homeFeedCache?.load()
            if (cached != null) {
                if (cached.catalogSections.isNotEmpty()) {
                    rawCatalogSections = cached.catalogSections
                    defaultCatalogSections = cached.catalogSections
                    lastCatalogFetchAtMs = cached.savedAtMs
                }
                if (cached.chips.isNotEmpty()) {
                    rawChips = cached.chips
                }
                val allowPersonalizedCache = (appSettings?.personalizedDiscovery?.value ?: true) &&
                    !(appSettings?.privateSession?.value ?: false)
                if (allowPersonalizedCache) {
                    if (cached.recommendedShelves.isNotEmpty()) {
                        rawRecommendationShelves = cached.recommendedShelves
                    }
                    if (cached.relatedSongs.isNotEmpty()) rawRelatedSongs = cached.relatedSongs
                    if (cached.contrastSongs.isNotEmpty()) rawContrastSongs = cached.contrastSongs
                    if (cached.secondaryRelatedSongs.isNotEmpty()) rawSecondaryRelatedSongs = cached.secondaryRelatedSongs
                    lastRecommendationsFetchAtMs = cached.recommendationsSavedAtMs
                    lastRecommendedSeedSongId = cached.lastSeedSongId
                }
                isCatalogLoading = false
                rebuildFeed(isRefresh = false, preserveSpeedDial = cachedSpeedDialItems.count { it.song != null } >= 8)
                if (cached.isFresh()) {
                    return@launch
                }
            }
            loadData(isRefresh = false)
        }
    }

    /**
     * Called whenever the Home screen becomes active/resumed.
     * Syncs local state immediately and fetches fresh recommendations only if
     * the cooldown elapsed or enough new tracks were played since the last fetch.
     */
    fun onScreenResumed() {
        val currentHistory = listeningHistoryManager.historyFlow.value
        val currentLastSong = currentHistory.firstOrNull()?.song
        val currentLastSongId = currentLastSong?.id
        if (currentHistory != rawHistory) {
            if (currentLastSongId != null && currentLastSongId != lastTrackedSongId) {
                lastTrackedSongId = currentLastSongId
                playsSinceLastRecommendationFetch++
            }
            rawHistory = currentHistory
        }
        // Immediate local sync of Slot 0 / continue listening with 0 network cost
        rebuildFeed(preserveSpeedDial = true)

        if (!isCatalogLoading && !isRecommendationsLoading &&
            appSettings?.offlineMode?.value != true &&
            shouldRefreshRecommendations(
                lastFetchAtMs = lastRecommendationsFetchAtMs,
                nowMs = System.currentTimeMillis(),
                hasRecommendations = rawRecommendationShelves.isNotEmpty(),
                lastSeedSongId = lastRecommendedSeedSongId,
                currentSongId = currentLastSongId,
                playsSinceLastFetch = playsSinceLastRecommendationFetch
            )
        ) {
            fetchRecommendations(isRefresh = false, newSeedSong = currentLastSong)
        }
    }

    /**
     * Records a track play directly for immediate UI feedback.
     */
    fun recordSongPlay(song: Song) {
        listeningHistoryManager.recordPlay(song)
    }

    /**
     * Resolves an artist channel ID for [artistName], invoking [onResolved] on
     * the main thread with the ID or `null`. Direct channel links are used
     * as-is by callers; this covers names without one.
     */
    fun resolveArtistId(artistName: String, onResolved: (String?) -> Unit) {
        viewModelScope.launch {
            val id = musicRepository.resolveArtistId(artistName).getOrNull()
            onResolved(id)
        }
    }

    /**
     * Resolves an artist preview (channel ID + portrait image) for [artist].
     */
    suspend fun resolveArtistPreview(artist: ArtistRef): Artist? {
        return musicRepository.resolveArtistPreview(artist).getOrNull()
    }

    /**
     * Synchronously returns any already-cached portrait preview for [artist].
     */
    fun cachedArtistPreview(artist: ArtistRef): Artist? {
        return musicRepository.cachedArtistPreview(artist)
    }

    /**
     * Resolves real artist portrait images in parallel for Recommended Artists
     * entries so song covers are never reused as artist avatars.
     */
    internal fun resolveArtistPortraits(artists: List<HomeArtist>) {
        // Defer non-cached artist portrait searches while Data Saver "Download Audio Only" is on cellular.
        if (appSettings?.dataSaverDownloadAudioOnly?.value == true && isMeteredLookup()) return
        val pending = artists.filter { target ->
            target.artworkUrl == null &&
                !_resolvedArtistPreviews.value.containsKey(target.lookupKey) &&
                activeArtistResolutionKeys.add(target.lookupKey)
        }
        if (pending.isEmpty()) return

        viewModelScope.launch {
            pending.forEach { target ->
                launch {
                    try {
                        val resolved = musicRepository.resolveArtistPreview(
                            ArtistRef(id = target.id.orEmpty(), name = target.name)
                        ).getOrNull()
                        _resolvedArtistPreviews.update { it + (target.lookupKey to resolved) }
                    } finally {
                        activeArtistResolutionKeys.remove(target.lookupKey)
                    }
                }
            }
        }
    }

    /**
     * Resolves a missing song duration for menu detail display.
     *
     * @return Formatted "M:SS" duration, or `null` when unresolvable.
     */
    suspend fun resolveSongDuration(songId: String): String? {
        return musicRepository.resolveSongDuration(songId).getOrNull()
    }

    /**
     * Refresh logic:
     * If a chip or mood is active, refresh that filtered feed.
     * Otherwise, refresh all home sections, chips, and moods in parallel.
     */
    fun refresh() {
        if (_feedState.value.isRefreshing) return
        refreshCount++
        // One gesture, one shuffle order for the whole pipeline.
        refreshShuffleSeed = System.nanoTime()
        loadData(isRefresh = true)
    }

    fun loadCatalog() {
        loadData(isRefresh = false)
    }

    /**
     * Toggles a mood/moment chip. Tapping an active chip clears it and restores full feed.
     */
    fun toggleChip(chip: HomeChip?) {
        if (chip == null || chip == selectedChip || chip.title.equals("All", ignoreCase = true)) {
            clearFilter()
            return
        }

        selectedChip = chip
        selectedMoodGenre = null
        isCatalogLoading = true
        // Instantly reset feed state to eliminate any flash of old home recommendations
        _feedState.value = _feedState.value.copy(
            isCatalogLoading = true,
            selectedChip = chip,
            selectedMoodGenre = null,
            speedDialItems = emptyList(),
            quickPicks = emptyList(),
            recommendedShelves = emptyList(),
            becauseYouListenedToSongs = emptyList(),
            catalogSections = emptyList()
        )
        viewModelScope.launch(Dispatchers.IO) {
            val isPodcast = chip.title.equals("Podcasts", ignoreCase = true)
            if (isPodcast && allPodcastSectionsPool.isNotEmpty()) {
                rawCatalogSections = samplePodcastSections(allPodcastSectionsPool)
                isCatalogLoading = false
                rebuildFeed(preserveSpeedDial = true)
                return@launch
            }

            val homeDeferred = async { musicRepository.getHomeSections(params = chip.params) }
            val podcastDeferred = if (isPodcast) async { musicRepository.getPodcastsSections() } else null
            val matchingMood = if (!isPodcast) {
                rawMoods.firstOrNull { it.title.equals(chip.title, ignoreCase = true) }
                    ?: curatedMoodCategories.firstOrNull { it.title.equals(chip.title, ignoreCase = true) }
            } else null
            val matchingGenre = if (!isPodcast && matchingMood == null) {
                rawGenres.firstOrNull { it.title.equals(chip.title, ignoreCase = true) }
                    ?: curatedGenreCategories.firstOrNull { it.title.equals(chip.title, ignoreCase = true) }
            } else null
            val moodParam = matchingMood?.params ?: matchingGenre?.params
            val moodDeferred = if (moodParam != null) {
                async { musicRepository.getMoodCategorySections(moodParam) }
            } else null

            val homeRes = homeDeferred.await()
            val podcastRes = podcastDeferred?.await()
            val moodRes = moodDeferred?.await()

            val homeSections = homeRes.getOrNull() ?: emptyList()
            val podcastSections = podcastRes?.getOrNull() ?: emptyList()
            val moodSections = moodRes?.getOrNull() ?: emptyList()
            val combined = (homeSections + podcastSections + moodSections).distinctBy { it.title }.filter {
                it.songs.isNotEmpty() || it.albums.isNotEmpty() || it.playlists.isNotEmpty()
            }

            if (isPodcast) {
                if (combined.isNotEmpty()) {
                    allPodcastSectionsPool = combined
                }
                rawCatalogSections = samplePodcastSections(if (combined.isNotEmpty()) combined else homeSections)
            } else {
                rawCatalogSections = if (combined.isNotEmpty()) combined else homeSections
            }
            isCatalogLoading = false
            rebuildFeed(preserveSpeedDial = true)
        }
    }

    /**
     * Selects a mood or genre exploration category and loads curated sections.
     */
    fun selectMoodGenre(item: MoodGenreItem) {
        if (item.params == null) return
        if (selectedMoodGenre?.title == item.title) {
            clearFilter()
            return
        }

        selectedMoodGenre = item
        selectedChip = null
        isCatalogLoading = true
        _feedState.value = _feedState.value.copy(
            isCatalogLoading = true,
            selectedMoodGenre = item,
            selectedChip = null,
            speedDialItems = emptyList(),
            quickPicks = emptyList(),
            recommendedShelves = emptyList(),
            becauseYouListenedToSongs = emptyList(),
            catalogSections = emptyList()
        )
        viewModelScope.launch(Dispatchers.IO) {
            musicRepository.getMoodCategorySections(item.params)
                .onSuccess { sections ->
                    rawCatalogSections = sections
                    isCatalogLoading = false
                    rebuildFeed(preserveSpeedDial = true)
                }
                .onFailure {
                    isCatalogLoading = false
                    rebuildFeed(preserveSpeedDial = true)
                }
        }
    }

    /**
     * Clears all active mood/genre filters and restores the full Home feed.
     */
    fun clearFilter() {
        selectedChip = null
        selectedMoodGenre = null
        if (defaultCatalogSections.isNotEmpty()) {
            rawCatalogSections = defaultCatalogSections
            rebuildFeed(preserveSpeedDial = true)
        } else {
            loadData(isRefresh = false)
        }
    }

    private fun loadData(isRefresh: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            if (appSettings?.offlineMode?.value == true) {
                isCatalogLoading = false
                _feedState.value = _feedState.value.copy(isCatalogLoading = false, isRefreshing = false)
                rebuildFeed(isRefresh = false, preserveSpeedDial = true)
                return@launch
            }
            if (isRefresh) {
                _feedState.value = _feedState.value.copy(isRefreshing = true)
            } else {
                isCatalogLoading = true
                _feedState.value = _feedState.value.copy(isCatalogLoading = true)
            }

            val currentChip = selectedChip
            val currentMood = selectedMoodGenre

            if (currentChip != null) {
                val isPodcast = currentChip.title.equals("Podcasts", ignoreCase = true)
                val homeDeferred = async { musicRepository.getHomeSections(params = currentChip.params) }
                val podcastDeferred = if (isPodcast) async { musicRepository.getPodcastsSections() } else null
                val matchingMood = if (!isPodcast) {
                    rawMoods.firstOrNull { it.title.equals(currentChip.title, ignoreCase = true) }
                        ?: curatedMoodCategories.firstOrNull { it.title.equals(currentChip.title, ignoreCase = true) }
                } else null
                val matchingGenre = if (!isPodcast && matchingMood == null) {
                    rawGenres.firstOrNull { it.title.equals(currentChip.title, ignoreCase = true) }
                        ?: curatedGenreCategories.firstOrNull { it.title.equals(currentChip.title, ignoreCase = true) }
                } else null
                val moodParam = matchingMood?.params ?: matchingGenre?.params
                val moodDeferred = if (moodParam != null) {
                    async { musicRepository.getMoodCategorySections(moodParam) }
                } else null

                val homeRes = homeDeferred.await()
                val podcastRes = podcastDeferred?.await()
                val moodRes = moodDeferred?.await()

                val homeSections = homeRes.getOrNull() ?: emptyList()
                val podcastSections = podcastRes?.getOrNull() ?: emptyList()
                val moodSections = moodRes?.getOrNull() ?: emptyList()
                val combined = (homeSections + podcastSections + moodSections).distinctBy { it.title }.filter {
                    it.songs.isNotEmpty() || it.albums.isNotEmpty() || it.playlists.isNotEmpty()
                }

                if (isPodcast) {
                    if (combined.isNotEmpty()) {
                        allPodcastSectionsPool = combined
                    }
                    val poolToSample = if (combined.isNotEmpty()) combined else (allPodcastSectionsPool.ifEmpty { homeSections })
                    rawCatalogSections = samplePodcastSections(poolToSample)
                } else {
                    rawCatalogSections = if (combined.isNotEmpty()) combined else homeSections
                }
                isCatalogLoading = false
                _feedState.value = _feedState.value.copy(isRefreshing = false)
                rebuildFeed(isRefresh = isRefresh, preserveSpeedDial = true)
                return@launch
            }

            if (currentMood?.params != null) {
                musicRepository.getMoodCategorySections(currentMood.params)
                    .onSuccess { sections ->
                        rawCatalogSections = sections
                        isCatalogLoading = false
                        _feedState.value = _feedState.value.copy(isRefreshing = false)
                        rebuildFeed(isRefresh = isRefresh, preserveSpeedDial = true)
                    }
                    .onFailure {
                        isCatalogLoading = false
                        _feedState.value = _feedState.value.copy(isRefreshing = false)
                        rebuildFeed(isRefresh = isRefresh, preserveSpeedDial = true)
                    }
                return@launch
            }

            // Phase 1: Single `FEmusic_home` request for both catalog sections and chips
            // (+ explore & charts in parallel), eliminating the old duplicate home browse call.
            val homeAndChipsRes = musicRepository.getHomeSectionsAndChips()
            val (sections, chips) = homeAndChipsRes.getOrNull() ?: (emptyList<HomeSection>() to emptyList())

            rawCatalogSections = sections
            if (sections.isNotEmpty()) {
                defaultCatalogSections = sections
                lastCatalogFetchAtMs = System.currentTimeMillis()
            }
            if (chips.isNotEmpty()) {
                rawChips = chips
            }

            // Immediately rebuild feed with catalog sections so home UI appears instantly
            isCatalogLoading = false
            _feedState.value = _feedState.value.copy(isCatalogLoading = false, isRefreshing = false)
            val shouldPreserveOnCatalog = !isRefresh && cachedSpeedDialItems.count { it.song != null } >= 8
            rebuildFeed(isRefresh = isRefresh, preserveSpeedDial = shouldPreserveOnCatalog)
            persistHomeFeedCache()

            // Background fetch for rich personalized recommendation shelves
            fetchRecommendationsInternal(isRefresh = isRefresh)
            val hasFreshRecs = rawRelatedSongs.isNotEmpty() ||
                rawContrastSongs.isNotEmpty() ||
                rawSecondaryRelatedSongs.isNotEmpty()
            rebuildFeed(isRefresh = isRefresh, preserveSpeedDial = !isRefresh && !hasFreshRecs)
            persistHomeFeedCache()
        }
    }

    internal fun persistHomeFeedCache() {
        val cache = homeFeedCache ?: return
        if (defaultCatalogSections.isEmpty() && rawRecommendationShelves.isEmpty()) return
        cache.save(
            CachedHomeFeed(
                savedAtMs = lastCatalogFetchAtMs.takeIf { it > 0L } ?: System.currentTimeMillis(),
                recommendationsSavedAtMs = lastRecommendationsFetchAtMs,
                lastSeedSongId = lastRecommendedSeedSongId,
                chips = rawChips,
                catalogSections = defaultCatalogSections,
                recommendedShelves = rawRecommendationShelves,
                relatedSongs = rawRelatedSongs,
                contrastSongs = rawContrastSongs,
                secondaryRelatedSongs = rawSecondaryRelatedSongs
            )
        )
    }
}
