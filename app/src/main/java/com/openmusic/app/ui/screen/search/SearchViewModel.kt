package com.openmusic.app.ui.screen.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.openmusic.app.data.history.SearchHistoryManager
import com.openmusic.app.repository.MusicRepository
import com.openmusic.app.repository.SearchResultData
import com.openmusic.innertube.model.SearchFilter as ApiSearchFilter
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Content type filter chips on the Search screen.
 *
 * @property label User-facing filter display name.
 */
enum class SearchFilter(val label: String) {
    ALL("All"),
    SONGS("Songs"),
    VIDEOS("Videos"),
    ALBUMS("Albums"),
    ARTISTS("Artists"),
    PLAYLISTS("Playlists");

    /**
     * API filter backing this chip. `null` for [ALL], which
     * uses the single unfiltered summary request.
     */
    val apiFilter: ApiSearchFilter?
        get() = when (this) {
            ALL -> null
            SONGS -> ApiSearchFilter.FILTER_SONG
            VIDEOS -> ApiSearchFilter.FILTER_VIDEO
            ALBUMS -> ApiSearchFilter.FILTER_ALBUM
            ARTISTS -> ApiSearchFilter.FILTER_ARTIST
            // Community playlists carry artist-related user collections,
            // which is what an artist-name query is expected to surface.
            PLAYLISTS -> ApiSearchFilter.FILTER_COMMUNITY_PLAYLIST
        }
}

/**
 * ViewModel managing search input state, debounced autocompletion suggestions,
 * persistent search history, and categorized result queries.
 *
 * @param musicRepository Catalog data repository.
 * @param searchHistoryManager Persistent search history storage manager.
 */
class SearchViewModel(
    private val musicRepository: MusicRepository,
    private val searchHistoryManager: SearchHistoryManager,
    private val appSettings: com.openmusic.app.data.settings.AppSettings? = null,
    private val unplayableIdsLookup: () -> Set<String> = { emptySet() }
) : ViewModel() {

    private fun applyContentFilters(data: SearchResultData): SearchResultData {
        val allowExplicit = appSettings?.allowExplicit?.value ?: true
        val hideUnplayable = appSettings?.hideUnplayable?.value ?: false
        if (allowExplicit && !hideUnplayable) return data
        val unplayable = if (hideUnplayable) unplayableIdsLookup() else emptySet()
        fun allowed(song: com.openmusic.app.domain.model.Song): Boolean =
            (allowExplicit || !com.openmusic.app.data.settings.AppSettings.isSongExplicit(song)) &&
                (!hideUnplayable || song.id !in unplayable)
        return data.copy(
            songs = data.songs.filter(::allowed),
            videos = data.videos.filter(::allowed),
            topSong = data.topSong?.takeIf(::allowed)
        )
    }

    private val _query = MutableStateFlow("")

    /** Active search query string entered in the search bar. */
    val query: StateFlow<String> = _query.asStateFlow()

    /** Stream of recent search history terms ordered chronologically. */
    val searchHistory: StateFlow<List<String>> = searchHistoryManager.historyFlow

    private val _suggestions = MutableStateFlow<List<String>>(emptyList())

    /** Autocompletion query suggestions matching current [query]. */
    val suggestions: StateFlow<List<String>> = _suggestions.asStateFlow()

    private val _searchResult = MutableStateFlow<SearchResultData?>(null)

    /** Active search result bundle, or `null` when idle or searching. */
    val searchResult: StateFlow<SearchResultData?> = _searchResult.asStateFlow()

    private val _selectedFilter = MutableStateFlow(SearchFilter.ALL)

    /** Currently selected content type filter chip. */
    val selectedFilter: StateFlow<SearchFilter> = _selectedFilter.asStateFlow()

    private val _isLoading = MutableStateFlow(false)

    /** Whether a network search query is actively in-flight. */
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _isFilterLoading = MutableStateFlow(false)

    /** Whether a per-chip filtered request is in-flight. Stale results are
     * cleared first, so the UI shows a full skeleton instead of the
     * previous tab's content under a progress bar. */
    val isFilterLoading: StateFlow<Boolean> = _isFilterLoading.asStateFlow()

    private val _isLoadingMore = MutableStateFlow(false)

    /** Whether a pagination follow-up is in-flight (bottom shimmer shows). */
    val isLoadingMore: StateFlow<Boolean> = _isLoadingMore.asStateFlow()

    private val _searchError = MutableStateFlow<String?>(null)

    /**
     * Last search/filter failure message, or `null` when the screen should
     * show content, skeletons, suggestions or history instead. Set only when
     * a request actually fails — never while typing — so the error UI can't
     * flash before a search runs.
     */
    val searchError: StateFlow<String?> = _searchError.asStateFlow()

    private var debounceJob: Job? = null

    private var searchJob: Job? = null

    /** Unfiltered "All" summary, kept so chip switches never lose it. */
    private var allResult: SearchResultData? = null

    /** Per-chip filtered pages cached by chip. */
    private val filterPages = mutableMapOf<SearchFilter, SearchResultData>()

    private var filterFetchJob: Job? = null

    private var loadMoreJob: Job? = null

    private fun clearActiveResults(clearSuggestions: Boolean) {
        if (clearSuggestions) _suggestions.value = emptyList()
        searchJob?.cancel()
        filterFetchJob?.cancel()
        loadMoreJob?.cancel()
        _isLoading.value = false
        _isFilterLoading.value = false
        _isLoadingMore.value = false
        _searchResult.value = null
        _searchError.value = null
        allResult = null
        filterPages.clear()
        _selectedFilter.value = SearchFilter.ALL
    }

    private fun scheduleSuggestions(queryText: String, delayMs: Long = 300L) {
        if (appSettings?.offlineMode?.value == true) return
        debounceJob?.cancel()
        debounceJob = viewModelScope.launch {
            if (delayMs > 0L) delay(delayMs)
            musicRepository.getSearchSuggestions(queryText)
                .onSuccess { _suggestions.value = it }
        }
    }

    /**
     * Updates query string, clears any previously submitted results so chips
     * hide while typing, and schedules debounced autocompletion suggestions.
     *
     * @param newQuery New query text.
     */
    fun onQueryChange(newQuery: String) {
        if (newQuery == _query.value) return
        _query.value = newQuery
        debounceJob?.cancel()
        clearActiveResults(clearSuggestions = newQuery.isBlank())
        if (newQuery.isBlank()) return

        scheduleSuggestions(newQuery, delayMs = 300L)
    }

    /**
     * Inserts text into search bar without executing search immediately (e.g. NorthWest arrow tap),
     * enabling the user to continue typing or refine query.
     */
    fun insertQuery(newQuery: String) {
        _query.value = newQuery
        clearActiveResults(clearSuggestions = false)
        scheduleSuggestions(newQuery, delayMs = 0L)
    }

    private fun formatSearchError(error: Throwable): String {
        val raw = error.localizedMessage?.trim().orEmpty()
        if (raw.startsWith("HTTP ") && raw.contains(":")) {
            return raw.substringBefore(":").trim()
        }
        return raw.take(120).ifBlank { error::class.simpleName ?: "Unknown error" }
    }

    /**
     * Triggers a comprehensive catalog search for [searchQuery] and records it to persistent history.
     *
     * @param searchQuery The query string to search for.
     */
    fun search(searchQuery: String = _query.value) {
        val trimmed = searchQuery.trim()
        if (trimmed.isBlank()) return
        _query.value = trimmed
        debounceJob?.cancel()
        clearActiveResults(clearSuggestions = true)
        if (appSettings?.offlineMode?.value == true) {
            _searchError.value = "Offline Mode is enabled. Turn it off in Settings to search."
            return
        }
        _isLoading.value = true
        searchHistoryManager.addQuery(trimmed)

        searchJob = viewModelScope.launch {
            musicRepository.searchAll(trimmed)
                .onSuccess { raw ->
                    val filtered = applyContentFilters(raw)
                    allResult = filtered
                    _searchResult.value = filtered
                    _isLoading.value = false
                }
                .onFailure {
                    _searchError.value = formatSearchError(it)
                    _isLoading.value = false
                }
        }
    }

    /**
     * Selects a content category filter chip.
     *
     * Each chip (except All) fires its own filtered API request
     * on first selection and serves the cached page afterwards — so Songs,
     * Albums, Artists and Playlists each return full dedicated payloads instead
     * of thin client-side slices of the summary. A first-time chip switch
     * clears the stale list so the UI shows a skeleton while loading.
     *
     * @param filter Target [SearchFilter].
     */
    fun selectFilter(filter: SearchFilter) {
        if (filter == _selectedFilter.value && _searchResult.value != null) return
        _selectedFilter.value = filter
        filterFetchJob?.cancel()
        loadMoreJob?.cancel()
        _isLoadingMore.value = false

        val apiFilter = filter.apiFilter
        if (apiFilter == null) {
            allResult?.let { _searchResult.value = it }
            return
        }

        filterPages[filter]?.let {
            _searchResult.value = it
            return
        }

        val querySnapshot = _query.value
        if (querySnapshot.isBlank()) return
        // Fresh chip load: drop the previous tab's results so the screen shows
        // a skeleton instead of stale content under a progress bar.
        _searchResult.value = null
        _searchError.value = null
        if (appSettings?.offlineMode?.value == true) {
            _searchError.value = "Offline Mode is enabled. Turn it off in Settings to search."
            return
        }
        _isFilterLoading.value = true
        filterFetchJob = viewModelScope.launch {
            musicRepository.searchWithFilter(querySnapshot, apiFilter)
                .onSuccess { rawPage ->
                    val page = applyContentFilters(rawPage)
                    filterPages[filter] = page
                    // Stale guard: only publish if query/chip didn't move on.
                    if (_query.value == querySnapshot && _selectedFilter.value == filter) {
                        _searchResult.value = page
                        _isFilterLoading.value = false
                    }
                }
                .onFailure {
                    if (_query.value == querySnapshot && _selectedFilter.value == filter) {
                        _searchError.value = formatSearchError(it)
                        _isFilterLoading.value = false
                    }
                }
        }
    }

    /**
     * Appends the next page of the active filtered tab using its
     * continuation token. No-op on "All" (single-shot), while already
     * loading, or when the token is exhausted.
     */
    fun loadMore() {
        val filter = _selectedFilter.value
        val apiFilter = filter.apiFilter ?: return
        val current = _searchResult.value ?: return
        val token = current.continuation ?: return
        if (_isLoadingMore.value || _isLoading.value || _isFilterLoading.value) return
        if (appSettings?.offlineMode?.value == true) return
        val querySnapshot = _query.value
        if (querySnapshot.isBlank()) return
        _isLoadingMore.value = true
        loadMoreJob?.cancel()
        loadMoreJob = viewModelScope.launch {
            musicRepository.searchMore(querySnapshot, apiFilter, token)
                .onSuccess { rawPage ->
                    val page = applyContentFilters(rawPage)
                    if (_query.value == querySnapshot && _selectedFilter.value == filter) {
                        val merged = current.copy(
                            songs = (current.songs + page.songs).distinctBy { it.id },
                            videos = (current.videos + page.videos).distinctBy { it.id },
                            albums = (current.albums + page.albums).distinctBy { it.id },
                            artists = (current.artists + page.artists).distinctBy { it.id },
                            playlists = (current.playlists + page.playlists).distinctBy { it.id },
                            continuation = page.continuation
                        )
                        filterPages[filter] = merged
                        _searchResult.value = merged
                    }
                    _isLoadingMore.value = false
                }
                .onFailure {
                    _isLoadingMore.value = false
                }
        }
    }

    /**
     * Removes an individual search term from history.
     */
    fun deleteHistoryItem(item: String) {
        searchHistoryManager.removeQuery(item)
    }

    /**
     * Clears all recent search history.
     */
    fun clearAllHistory() {
        searchHistoryManager.clearAll()
    }

    /**
     * Resets the active search query and clears results.
     */
    fun clearQuery() {
        _query.value = ""
        debounceJob?.cancel()
        clearActiveResults(clearSuggestions = true)
    }

    /**
     * Handles back action: clears search results and suggestions if present, returning to idle state.
     */
    fun onBack() {
        clearQuery()
    }
}
