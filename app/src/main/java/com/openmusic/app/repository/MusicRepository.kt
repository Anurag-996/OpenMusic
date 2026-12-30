package com.openmusic.app.repository

import com.openmusic.app.data.mapper.ModelMapper
import com.openmusic.app.domain.model.*
import com.openmusic.innertube.client.InnerTubeClient
import com.openmusic.innertube.model.InnertubeSearchResult
import com.openmusic.innertube.model.SearchFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/**
 * Composite search result containing categorized lists of songs, albums, artists, and playlists.
 *
 * @property query The search query that yielded these results.
 * @property songs Matching songs list.
 * @property albums Matching albums list.
 * @property artists Matching artists list.
 * @property playlists Matching playlists list.
 */
data class SearchResultData(
    val query: String,
    val songs: List<Song> = emptyList(),
    val videos: List<Song> = emptyList(),
    val albums: List<Album> = emptyList(),
    val artists: List<Artist> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val topSong: Song? = null,
    val topArtist: Artist? = null,
    val topAlbum: Album? = null,
    val topPlaylist: Playlist? = null,
    val continuation: String? = null
)

/**
 * High-level repository abstraction for fetching music catalog content from the network.
 */
interface MusicRepository {
    /**
     * Fetches categorized home feed sections (e.g., Quick picks, Recommended albums, Mixed for you).
     *
     * @param params Optional filter token (such as a mood or genre chip parameter).
     * @return [Result] containing a list of non-empty [HomeSection] items, or an error.
     */
    suspend fun getHomeSections(params: String? = null): Result<List<HomeSection>>

    /**
     * Fetches mood & moment filter chips from the home feed.
     */
    suspend fun getHomeChips(): Result<List<HomeChip>>

    /**
     * Fetches Home feed sections and header mood chips together in a single
     * `FEmusic_home` request to avoid duplicating the network call.
     */
    suspend fun getHomeSectionsAndChips(): Result<Pair<List<HomeSection>, List<HomeChip>>> {
        val sections = getHomeSections()
        val chips = getHomeChips().getOrDefault(emptyList())
        return sections.map { it to chips }
    }

    /**
     * Fetches available mood & genre exploration categories.
     */
    suspend fun getMoodAndGenres(): Result<List<MoodGenreItem>>

    /**
     * Fetches curated playlist and album sections for a specific mood/genre category.
     */
    suspend fun getMoodCategorySections(params: String): Result<List<HomeSection>>

    /**
     * Fetches dedicated podcast shelves covering all categories (Popular shows, episodes, genres).
     */
    suspend fun getPodcastsSections(): Result<List<HomeSection>>

    /**
     * Executes a music search returning matching songs only.
     *
     * @param query The search term.
     * @return [Result] containing matching [Song] items.
     */
    suspend fun search(query: String): Result<List<Song>>

    /**
     * Executes a comprehensive music search returning categorized results across songs, albums, artists, and playlists.
     *
     * @param query The search term.
     * @return [Result] containing a [SearchResultData] bundle.
     */
    suspend fun searchAll(query: String): Result<SearchResultData>

    /**
     * Executes a filtered music search (per-chip request) so the
     * selected tab returns a full dedicated payload instead of a client-side
     * slice of the "All" summary.
     *
     * The result is mapped into the same shared [SearchResultData] shape, so
     * callers render it through the identical code path — no duplicated UI logic.
     *
     * @param query The search term.
     * @param filter Target API search filter (songs, albums, artists, playlists).
     * @return [Result] containing a [SearchResultData] bundle dominated by the filtered type.
     */
    suspend fun searchWithFilter(query: String, filter: SearchFilter): Result<SearchResultData>

    /**
     * Loads the next page of a filtered search using its continuation token.
     * Only filtered tabs paginate; the "All" summary is single-shot.
     *
     * @param query The original search term.
     * @param filter The active API search filter.
     * @param continuation Token from the previous page.
     * @return [Result] containing the next [SearchResultData] page, carrying
     * its own follow-up token (or `null` when exhausted).
     */
    suspend fun searchMore(query: String, filter: SearchFilter, continuation: String): Result<SearchResultData>

    /**
     * Resolves a missing artist channel ID by name (artist-filtered search,
     * exact-name match wins). Used when a song's artist carries no browsable
     * channel link, so "Go to artist" still lands on the right page.
     *
     * @param artistName Exact artist display name.
     * @return [Result] containing the channel ID, or `null` when unresolvable.
     */
    suspend fun resolveArtistId(artistName: String): Result<String?>

    /**
     * Resolves an artist preview (channel ID + portrait artwork URL) for quick
     * artist-picker rendering and direct navigation, caching results in memory.
     */
    suspend fun resolveArtistPreview(artist: ArtistRef): Result<Artist?> = Result.success(null)

    /**
     * Synchronously returns a cached artist preview if already resolved in memory.
     */
    fun cachedArtistPreview(artist: ArtistRef): Artist? = null

    /**
     * Resolves a missing song duration via the player endpoint, formatted
     * as "M:SS". Used for songs whose list rows carry no duration text
     * (e.g. card-style tiles), so detail surfaces can still show it.
     *
     * @param videoId Song video ID.
     * @return [Result] containing the formatted duration, or `null`.
     */
    suspend fun resolveSongDuration(videoId: String): Result<String?>

    /**
     * Fetches search autocompletion suggestions for the given partial [input].
     *
     * @param input Partial query string typed by the user.
     * @return [Result] containing a list of suggested query strings.
     */
    suspend fun getSearchSuggestions(input: String): Result<List<String>>

    /**
     * Fetches album details and tracklist for the given [browseId].
     *
     * @param browseId InnerTube browse identifier for the album (e.g. "MPREb_...").
     * @return [Result] containing the parsed [Album].
     */
    suspend fun getAlbum(browseId: String): Result<Album>

    /**
     * Fetches artist details, top songs, and discography for the given [browseId].
     *
     * @param browseId InnerTube channel/browse identifier (e.g. "UC...").
     * @return [Result] containing the parsed [Artist].
     */
    suspend fun getArtist(browseId: String): Result<Artist>

    /**
     * Fetches playlist details and tracks for the given [browseId].
     *
     * @param browseId InnerTube playlist identifier (e.g. "VL...", "RDAMPL...").
     * @return [Result] containing the parsed [Playlist].
     */
    suspend fun getPlaylist(browseId: String): Result<Playlist>

    /**
     * Fetches lyrics text for the given song [browseId].
     *
     * @param browseId InnerTube lyrics browse identifier.
     * @return [Result] containing lyrics as a string, or a fallback message if unavailable.
     */
    suspend fun getLyrics(browseId: String): Result<String>

    /**
     * Fetches related/recommended songs for queue continuation following [videoId].
     *
     * @param videoId Current video/song ID.
     * @return [Result] containing related [Song] items.
     */
    suspend fun getRelatedSongs(videoId: String): Result<List<Song>>
}

/**
 * Default implementation of [MusicRepository] delegating to [InnerTubeClient]
 * and mapping raw DTOs to UI domain models via [ModelMapper] on [Dispatchers.IO].
 *
 * @param innerTubeClient InnerTube API network client.
 */
class DefaultMusicRepository(
    private val innerTubeClient: InnerTubeClient,
    private val artistPreviewCacheFile: java.io.File? = null
) : MusicRepository {

    companion object {
        private const val ARTIST_CACHE_TTL_MS = 7L * 24 * 60 * 60 * 1000L // 7 days
        private const val ARTIST_CACHE_MAX_ENTRIES = 150
    }

    @kotlinx.serialization.Serializable
    private data class CachedArtistEntry(
        val artist: Artist,
        val savedAtMs: Long
    )

    private val cacheJson = kotlinx.serialization.json.Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val artistPreviewCache = ConcurrentHashMap<String, CachedArtistEntry>()

    @Volatile
    private var artistCacheLoaded = false

    private fun ensureArtistCacheLoaded() {
        if (artistCacheLoaded) return
        synchronized(artistPreviewCache) {
            if (artistCacheLoaded) return
            artistCacheLoaded = true
            val file = artistPreviewCacheFile ?: return
            try {
                if (file.exists()) {
                    val now = System.currentTimeMillis()
                    val decoded = cacheJson.decodeFromString(
                        kotlinx.serialization.builtins.MapSerializer(
                            kotlinx.serialization.serializer<String>(),
                            CachedArtistEntry.serializer()
                        ),
                        file.readText()
                    )
                    decoded.forEach { (key, entry) ->
                        if (now - entry.savedAtMs < ARTIST_CACHE_TTL_MS) {
                            artistPreviewCache[key] = entry
                        }
                    }
                }
            } catch (_: Exception) {
                // Corrupt cache file is safely ignored and overwritten on next write.
            }
        }
    }

    private fun persistArtistCache() {
        val file = artistPreviewCacheFile ?: return
        synchronized(artistPreviewCache) {
            try {
                val snapshot = artistPreviewCache.entries
                    .sortedByDescending { it.value.savedAtMs }
                    .take(ARTIST_CACHE_MAX_ENTRIES)
                    .associate { it.key to it.value }
                file.parentFile?.mkdirs()
                val encoded = cacheJson.encodeToString(
                    kotlinx.serialization.builtins.MapSerializer(
                        kotlinx.serialization.serializer<String>(),
                        CachedArtistEntry.serializer()
                    ),
                    snapshot
                )
                file.writeText(encoded)
            } catch (_: Exception) {
                // Non-fatal cache write failure.
            }
        }
    }

    override suspend fun getHomeSectionsAndChips(): Result<Pair<List<HomeSection>, List<HomeChip>>> =
        withContext(Dispatchers.IO) {
            val homeDeferred = async { innerTubeClient.homeWithChips() }
            val exploreDeferred = async { innerTubeClient.browse("FEmusic_explore") }
            val chartsDeferred = async { innerTubeClient.browse("FEmusic_charts") }

            val homeRes = homeDeferred.await()
            val exploreRes = exploreDeferred.await()
            val chartsRes = chartsDeferred.await()

            val (rawHomeSections, rawHomeChips) = homeRes.getOrNull()
                ?: (emptyList<com.openmusic.innertube.model.InnertubeSection>() to emptyList())
            val homeSections = rawHomeSections.map { ModelMapper.mapSection(it) }
            val exploreSections = exploreRes.getOrNull()?.map { ModelMapper.mapSection(it) } ?: emptyList()
            val chartsSections = chartsRes.getOrNull()?.map { ModelMapper.mapSection(it) } ?: emptyList()
            val chips = rawHomeChips.map { ModelMapper.mapChip(it) }

            val combined = (homeSections + exploreSections + chartsSections).filter {
                it.songs.isNotEmpty() || it.albums.isNotEmpty() || it.playlists.isNotEmpty()
            }.distinctBy { it.title }

            if (combined.isNotEmpty()) {
                Result.success(combined to chips)
            } else if (homeRes.isFailure) {
                Result.failure(homeRes.exceptionOrNull() ?: Exception("Failed to load home"))
            } else {
                Result.success(emptyList<HomeSection>() to chips)
            }
        }

    override suspend fun getHomeSections(params: String?): Result<List<HomeSection>> = withContext(Dispatchers.IO) {
        if (params != null) {
            val res = innerTubeClient.browse("FEmusic_home", params = params)
            val sections = res.getOrNull()?.map { ModelMapper.mapSection(it) }?.filter {
                it.songs.isNotEmpty() || it.albums.isNotEmpty() || it.playlists.isNotEmpty()
            } ?: emptyList()
            return@withContext if (sections.isNotEmpty()) {
                Result.success(sections)
            } else if (res.isFailure) {
                Result.failure(res.exceptionOrNull() ?: Exception("Failed to load filtered home"))
            } else {
                Result.success(emptyList())
            }
        }

        val homeDeferred = async { innerTubeClient.browse("FEmusic_home") }
        val exploreDeferred = async { innerTubeClient.browse("FEmusic_explore") }
        val chartsDeferred = async { innerTubeClient.browse("FEmusic_charts") }

        val homeRes = homeDeferred.await()
        val exploreRes = exploreDeferred.await()
        val chartsRes = chartsDeferred.await()

        val homeSections = homeRes.getOrNull()?.map { ModelMapper.mapSection(it) } ?: emptyList()
        val exploreSections = exploreRes.getOrNull()?.map { ModelMapper.mapSection(it) } ?: emptyList()
        val chartsSections = chartsRes.getOrNull()?.map { ModelMapper.mapSection(it) } ?: emptyList()

        val combined = (homeSections + exploreSections + chartsSections).filter {
            it.songs.isNotEmpty() || it.albums.isNotEmpty() || it.playlists.isNotEmpty()
        }.distinctBy { it.title }

        if (combined.isNotEmpty()) {
            Result.success(combined)
        } else if (homeRes.isFailure) {
            Result.failure(homeRes.exceptionOrNull() ?: Exception("Failed to load home"))
        } else {
            Result.success(emptyList())
        }
    }

    override suspend fun getHomeChips(): Result<List<HomeChip>> = withContext(Dispatchers.IO) {
        innerTubeClient.homeChips().map { chips ->
            chips.map { ModelMapper.mapChip(it) }
        }
    }

    override suspend fun getMoodAndGenres(): Result<List<MoodGenreItem>> = withContext(Dispatchers.IO) {
        innerTubeClient.moodsAndGenres().map { items ->
            items.map { ModelMapper.mapMoodGenre(it) }
        }
    }

    override suspend fun getMoodCategorySections(params: String): Result<List<HomeSection>> = withContext(Dispatchers.IO) {
        innerTubeClient.browse("FEmusic_moods_and_genres_category", params = params).map { sections ->
            sections.map { ModelMapper.mapSection(it) }.filter {
                it.songs.isNotEmpty() || it.albums.isNotEmpty() || it.playlists.isNotEmpty()
            }
        }
    }

    override suspend fun getPodcastsSections(): Result<List<HomeSection>> = withContext(Dispatchers.IO) {
        innerTubeClient.browse("FEmusic_podcasts").map { sections ->
            sections.map { ModelMapper.mapSection(it) }.filter {
                it.songs.isNotEmpty() || it.albums.isNotEmpty() || it.playlists.isNotEmpty()
            }
        }
    }

    override suspend fun search(query: String): Result<List<Song>> = withContext(Dispatchers.IO) {
        innerTubeClient.search(query).map { result ->
            result.songs.map { ModelMapper.mapSong(it) }
        }
    }

    override suspend fun searchAll(query: String): Result<SearchResultData> = withContext(Dispatchers.IO) {
        innerTubeClient.search(query).map { it.toDomain() }
    }

    override suspend fun searchWithFilter(query: String, filter: SearchFilter): Result<SearchResultData> =
        withContext(Dispatchers.IO) {
            // Same endpoint + same parser + same mapping as searchAll; only the
            // filter params differ, so no parsing/mapping logic is duplicated.
            innerTubeClient.search(query, filter.value).map { it.toDomain() }
        }

    override suspend fun searchMore(query: String, filter: SearchFilter, continuation: String): Result<SearchResultData> =
        withContext(Dispatchers.IO) {
            innerTubeClient.search(query, filter.value, continuation).map { it.toDomain() }
        }

    override suspend fun resolveArtistId(artistName: String): Result<String?> =
        withContext(Dispatchers.IO) {
            // Reuses the filtered-search path: no new endpoint or parsing logic.
            searchWithFilter(artistName, SearchFilter.FILTER_ARTIST).map { page ->
                page.artists.firstOrNull {
                    it.name.trim().equals(artistName.trim(), ignoreCase = true)
                }?.id
            }
        }

    private fun artistCacheKey(id: String?, name: String): String {
        val cleanId = id?.trim().orEmpty()
        return if (cleanId.startsWith("UC")) "id:$cleanId" else "name:${name.trim().lowercase()}"
    }

    override fun cachedArtistPreview(artist: ArtistRef): Artist? {
        ensureArtistCacheLoaded()
        val now = System.currentTimeMillis()
        val cleanName = artist.name.trim()
        val entry = artistPreviewCache[artistCacheKey(artist.id, cleanName)]
            ?: cleanName.takeIf { it.isNotEmpty() }?.let { artistPreviewCache["name:${it.lowercase()}"] }
        return entry?.takeIf { now - it.savedAtMs < ARTIST_CACHE_TTL_MS }?.artist
    }

    override suspend fun resolveArtistPreview(artist: ArtistRef): Result<Artist?> =
        withContext(Dispatchers.IO) {
            ensureArtistCacheLoaded()
            cachedArtistPreview(artist)?.let { return@withContext Result.success(it) }

            val cleanName = artist.name.trim()
            val hasChannelId = artist.id.startsWith("UC")
            val cacheKey = artistCacheKey(artist.id, cleanName)
            val normalizedTarget = cleanName.lowercase().filter { it.isLetterOrDigit() }

            val searchMatched = if (cleanName.isNotEmpty()) {
                searchWithFilter(cleanName, SearchFilter.FILTER_ARTIST).getOrNull()?.artists?.let { list ->
                    (if (hasChannelId) list.firstOrNull { it.id == artist.id } else null)
                        ?: list.firstOrNull { it.name.trim().equals(cleanName, ignoreCase = true) }
                        ?: normalizedTarget.takeIf { it.isNotEmpty() }?.let { norm ->
                            list.firstOrNull { it.name.lowercase().filter { c -> c.isLetterOrDigit() } == norm }
                        }
                }
            } else null

            val resolved = when {
                searchMatched != null && (!hasChannelId || searchMatched.id == artist.id) -> searchMatched
                hasChannelId -> getArtist(artist.id).getOrNull()
                else -> searchMatched
            }

            if (resolved != null) {
                val entry = CachedArtistEntry(artist = resolved, savedAtMs = System.currentTimeMillis())
                artistPreviewCache[cacheKey] = entry
                if (resolved.id.startsWith("UC")) {
                    artistPreviewCache["id:${resolved.id}"] = entry
                }
                if (cleanName.isNotEmpty()) {
                    artistPreviewCache["name:${cleanName.lowercase()}"] = entry
                }
                persistArtistCache()
            }
            Result.success(resolved)
        }

    override suspend fun resolveSongDuration(videoId: String): Result<String?> =
        withContext(Dispatchers.IO) {
            innerTubeClient.player(videoId).map { response ->
                response.videoDetails?.lengthSeconds?.toLongOrNull()?.let { formatDurationSecs(it) }
            }
        }

    override suspend fun getSearchSuggestions(input: String): Result<List<String>> =
        withContext(Dispatchers.IO) {
            innerTubeClient.searchSuggestions(input)
        }

    override suspend fun getAlbum(browseId: String): Result<Album> = withContext(Dispatchers.IO) {
        innerTubeClient.album(browseId).map { ModelMapper.mapAlbum(it) }
    }

    override suspend fun getArtist(browseId: String): Result<Artist> = withContext(Dispatchers.IO) {
        innerTubeClient.artist(browseId).map { ModelMapper.mapArtist(it) }
    }

    override suspend fun getPlaylist(browseId: String): Result<Playlist> = withContext(Dispatchers.IO) {
        innerTubeClient.playlist(browseId).map { ModelMapper.mapPlaylist(it) }
    }

    override suspend fun getLyrics(browseId: String): Result<String> = withContext(Dispatchers.IO) {
        val result = if (browseId.startsWith("MPLY")) {
            innerTubeClient.lyrics(browseId)
        } else {
            innerTubeClient.lyricsForVideo(browseId)
        }
        result.map { it.plainLyrics ?: "No lyrics available" }
    }

    override suspend fun getRelatedSongs(videoId: String): Result<List<Song>> = withContext(Dispatchers.IO) {
        innerTubeClient.next(videoId).map { songs ->
            songs.map { ModelMapper.mapSong(it) }
        }
    }
}

/**
 * Formats a second count as "M:SS".
 */
private fun formatDurationSecs(totalSeconds: Long): String {
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d".format(minutes, seconds)
}

/**
 * Shared InnerTube → domain mapping for every search path (summary + filtered).
 * Defined once so both flows stay identical by construction.
 */
private fun InnertubeSearchResult.toDomain(): SearchResultData {    val mappedTopSong = (topResult as? com.openmusic.innertube.model.InnertubeSong)?.let { ModelMapper.mapSong(it) }
    val mappedTopArtist = (topResult as? com.openmusic.innertube.model.InnertubeArtist)?.let { ModelMapper.mapArtist(it) }
    val mappedTopAlbum = (topResult as? com.openmusic.innertube.model.InnertubeAlbum)?.let { ModelMapper.mapAlbum(it) }
    val mappedTopPlaylist = (topResult as? com.openmusic.innertube.model.InnertubePlaylist)?.let { ModelMapper.mapPlaylist(it) }
    val (videoItems, songItems) = songs.partition { it.isVideo }

    return SearchResultData(
        query = query,
        songs = songItems.map { ModelMapper.mapSong(it) },
        videos = videoItems.map { ModelMapper.mapSong(it) },
        albums = albums.map { ModelMapper.mapAlbum(it) },
        artists = artists.map { ModelMapper.mapArtist(it) },
        playlists = playlists.map { ModelMapper.mapPlaylist(it) },
        topSong = mappedTopSong,
        topArtist = mappedTopArtist,
        topAlbum = mappedTopAlbum,
        topPlaylist = mappedTopPlaylist,
        continuation = continuation
    )
}
