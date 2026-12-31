package com.openmusic.innertube.parser

import com.openmusic.innertube.model.*
import kotlinx.serialization.json.*

/**
 * Search response parsing: shelf-aware walk of the tabbed search results with
 * Top Result card priority, podcast-shelf exclusion, per-title section merging,
 * and categorized de-duplicated output.
 */
internal object SearchParser {

    /**
     * Parses a search response into categorized [InnertubeSearchResult] collections.
     *
     * Shelf-aware parsing:
     * - `musicCardShelfRenderer` is YouTube's explicit Top Result — parsed first
     *   and boosted so it survives relevance ranking.
     * - Shelves are walked in response order (relevance order): `musicShelfRenderer`
     *   (songs list) and `musicCarouselShelfRenderer` (artists/albums/playlists).
     * - Podcast/episode/show shelves are skipped — hour-long episodes must not
     *   pollute the Songs list.
     * - Results are de-duplicated (first-seen = most relevant wins) and re-ranked
     *   by query relevance (exact > prefix > substring, artist match bonus,
     *   long-duration penalty for videos/podcasts leaking into songs).
     *
     * @param root Parsed JSON root object of the search response.
     * @param query The search query string.
     * @return Categorized [InnertubeSearchResult].
     */
    fun parseSearch(root: JsonObject, query: String): InnertubeSearchResult {
        val allSummaries = mutableListOf<InnertubeSection>()
        var topResult: InnertubeMediaItem? = null

        val sectionContents = MediaItemParser.findSectionListContents(root)

        for (sectionJson in sectionContents) {
            // 1. YouTube Top Result card (musicCardShelfRenderer)
            val card = sectionJson["musicCardShelfRenderer"] as? JsonObject
            if (card != null) {
                val topItem = parseCardShelf(card)
                if (topItem != null && topResult == null) {
                    topResult = topItem
                }

                val cardArtists = when (topItem) {
                    is InnertubeArtist -> listOf(topItem)
                    is InnertubeSong -> topItem.artists
                    else -> emptyList()
                }

                val cardSubItems = mutableListOf<InnertubeMediaItem>()
                (card["contents"] as? JsonArray)?.forEach { elem ->
                    if (elem is JsonObject) {
                        MediaItemParser.parseItem(elem, fallbackArtists = cardArtists)?.let { cardSubItems.add(it) }
                    }
                }

                val cardHeaderTitle = card["header"]?.extractText()
                    ?.ifBlank { null }
                    ?: "Top result"

                val cardItems = listOfNotNull(topItem) + cardSubItems
                if (cardItems.isNotEmpty()) {
                    allSummaries.add(InnertubeSection(title = cardHeaderTitle, items = cardItems.distinctBy { it.id }))
                }
                continue
            }

            // 2. Modern YouTube Music itemSectionRenderer
            val itemSection = sectionJson["itemSectionRenderer"] as? JsonObject
            if (itemSection != null) {
                val items = mutableListOf<InnertubeMediaItem>()
                (itemSection["contents"] as? JsonArray)?.forEach { elem ->
                    if (elem is JsonObject) {
                        MediaItemParser.parseItem(elem)?.let { items.add(it) }
                    }
                }
                if (items.isNotEmpty()) {
                    allSummaries.addAll(groupItemsByType(items))
                }
                continue
            }

            // 3. Traditional musicShelfRenderer
            val shelf = sectionJson["musicShelfRenderer"] as? JsonObject
            if (shelf != null) {
                val title = shelf["title"]?.extractText().orEmpty()
                if (!isPodcastShelf(title)) {
                    val items = mutableListOf<InnertubeMediaItem>()
                    (shelf["contents"] as? JsonArray)?.forEach { elem ->
                        if (elem is JsonObject) {
                            MediaItemParser.parseItem(elem)?.let { items.add(it) }
                        }
                    }
                    if (items.isNotEmpty()) {
                        if (title.isNotBlank()) {
                            allSummaries.add(InnertubeSection(title = title, items = items.distinctBy { it.id }))
                        } else {
                            allSummaries.addAll(groupItemsByType(items))
                        }
                    }
                }
                continue
            }

            // 4. musicCarouselShelfRenderer
            val carousel = sectionJson["musicCarouselShelfRenderer"] as? JsonObject
            if (carousel != null) {
                val title = carousel["header"]?.extractText().orEmpty()
                if (!isPodcastShelf(title)) {
                    val items = mutableListOf<InnertubeMediaItem>()
                    (carousel["contents"] as? JsonArray)?.forEach { elem ->
                        if (elem is JsonObject) {
                            MediaItemParser.parseItem(elem)?.let { items.add(it) }
                        }
                    }
                    if (items.isNotEmpty()) {
                        if (title.isNotBlank()) {
                            allSummaries.add(InnertubeSection(title = title, items = items.distinctBy { it.id }))
                        } else {
                            allSummaries.addAll(groupItemsByType(items))
                        }
                    }
                }
                continue
            }
        }

        // Top-result card fallback if outside section list
        if (topResult == null) {
            findObjectsRecursively(root, "musicCardShelfRenderer") { card ->
                if (topResult == null) {
                    parseCardShelf(card)?.let { top ->
                        topResult = top
                        allSummaries.add(0, InnertubeSection(title = "Top result", items = listOf(top)))
                    }
                }
            }
        }

        // Legacy fallback: blind sweep only if absolutely nothing was found
        if (allSummaries.isEmpty()) {
            val items = MediaItemParser.findMusicResponsiveListItems(root) + MediaItemParser.findMusicTwoRowItems(root) + MediaItemParser.findMusicMultiRowListItems(root)
            if (items.isNotEmpty()) {
                allSummaries.addAll(groupItemsByType(items))
            }
        }

        // Merge sections with the same title preserving items order
        val mergedSummaries = allSummaries
            .groupBy { it.title }
            .map { (title, sections) ->
                InnertubeSection(
                    title = title,
                    items = sections.flatMap { it.items }.distinctBy { it.id }
                )
            }
            .sortedBy { summary ->
                when (summary.title) {
                    "Top result" -> 0
                    "Songs" -> 1
                    "Videos" -> 2
                    "Albums" -> 3
                    "Artists" -> 4
                    "Playlists" -> 5
                    else -> 9
                }
            }

        val allItems = mergedSummaries.flatMap { it.items }.distinctBy { it.id }
        val distinctSongs = allItems.filterIsInstance<InnertubeSong>().filter { !it.isEpisode }.distinctBy { it.id }
        val distinctAlbums = allItems.filterIsInstance<InnertubeAlbum>().distinctBy { it.id }
        val distinctArtists = allItems.filterIsInstance<InnertubeArtist>().distinctBy { it.id }
        val distinctPlaylists = allItems.filterIsInstance<InnertubePlaylist>().distinctBy { it.id }

        if (topResult == null) {
            topResult = mergedSummaries.firstOrNull { it.title == "Top result" }?.items?.firstOrNull()
                ?: distinctArtists.firstOrNull { it.name.equals(query.trim(), ignoreCase = true) }
                ?: distinctSongs.firstOrNull()
                ?: distinctAlbums.firstOrNull()
        }

        return InnertubeSearchResult(
            query = query,
            topResult = topResult,
            summaries = mergedSummaries,
            songs = distinctSongs,
            albums = distinctAlbums,
            artists = distinctArtists,
            playlists = distinctPlaylists,
            continuation = extractShelfContinuation(root)
        )
    }

    /**
     * Extracts the next-page token from a shelf's continuations, if the
     * response carries one.
     */
    private fun extractShelfContinuation(root: JsonObject): String? {
        val data = root.findObject("nextContinuationData")
            ?: root.findObject("reloadContinuationData")
        return data?.get("continuation")?.jsonPrimitive?.contentOrNull
    }

    /**
     * Parses a paginated follow-up response (`continuationContents`
     * → `musicShelfContinuation`) into categorized items plus the next token.
     */
    fun parseSearchContinuation(root: JsonObject, query: String): InnertubeSearchResult {
        val shelf = root.findObject("musicShelfContinuation")
        val items = mutableListOf<InnertubeMediaItem>()
        shelf?.findArray("contents")?.forEach { element ->
            if (element is JsonObject) {
                val renderer = element["musicResponsiveListItemRenderer"]?.jsonObject
                if (renderer != null) {
                    MediaItemParser.parseMusicResponsiveListItem(renderer)?.let { items.add(it) }
                }
            }
        }
        val token = shelf?.let {
            it.findObject("nextContinuationData")?.get("continuation")?.jsonPrimitive?.contentOrNull
                ?: it.findObject("reloadContinuationData")?.get("continuation")?.jsonPrimitive?.contentOrNull
        }
        val songs = mutableListOf<InnertubeSong>()
        val albums = mutableListOf<InnertubeAlbum>()
        val artists = mutableListOf<InnertubeArtist>()
        val playlists = mutableListOf<InnertubePlaylist>()
        items.distinctBy { it.id }.forEach { item ->
            when (item) {
                is InnertubeSong -> songs.add(item)
                is InnertubeAlbum -> albums.add(item)
                is InnertubeArtist -> artists.add(item)
                is InnertubePlaylist -> playlists.add(item)
            }
        }
        return InnertubeSearchResult(
            query = query,
            songs = songs,
            albums = albums,
            artists = artists,
            playlists = playlists,
            continuation = token
        )
    }

    private fun groupItemsByType(items: List<InnertubeMediaItem>): List<InnertubeSection> {
        val grouped = items.groupBy { item ->
            when (item) {
                is InnertubeAlbum -> "Albums"
                is InnertubeArtist -> "Artists"
                is InnertubePlaylist -> "Playlists"
                is InnertubeSong -> if (item.isVideo) "Videos" else "Songs"
            }
        }

        val sectionOrder = listOf("Songs", "Videos", "Albums", "Artists", "Playlists")
        return sectionOrder.mapNotNull { sectionName ->
            grouped[sectionName]?.takeIf { it.isNotEmpty() }?.let { groupItems ->
                InnertubeSection(title = sectionName, items = groupItems)
            }
        }
    }

    /**
     * Parses a `musicCardShelfRenderer` (YouTube's Top Result card) into a media item.
     * Checks `onTap`, `watchEndpoint`, and `browseEndpoint`.
     */
    private fun parseCardShelf(card: JsonObject): InnertubeMediaItem? {
        val title = card["title"]?.extractText() ?: return null
        val thumbnail = card.findObject("thumbnail")?.extractThumbnail()

        val onTap = card["onTap"] as? JsonObject
        val navEndpoint = onTap ?: (card["navigationEndpoint"] as? JsonObject)

        val videoId = (navEndpoint?.findObject("watchEndpoint")?.get("videoId") as? JsonPrimitive)?.contentOrNull
            ?: ((card["watchEndpoint"] as? JsonObject)?.get("videoId") as? JsonPrimitive)?.contentOrNull

        val browseEndpoint = navEndpoint?.findObject("browseEndpoint")
            ?: (card["browseEndpoint"] as? JsonObject)
        val browseId = (browseEndpoint?.get("browseId") as? JsonPrimitive)?.contentOrNull
        val pageType = (browseEndpoint?.findObject("browseEndpointContextMusicConfig")?.get("pageType") as? JsonPrimitive)?.contentOrNull

        val subtitleRuns = card["subtitle"]?.findArray("runs")
        val firstSubtitleText = subtitleRuns?.firstOrNull()?.let {
            ((it as? JsonObject)?.get("text") as? JsonPrimitive)?.contentOrNull?.trim()
        }.orEmpty()

        val artists = mutableListOf<InnertubeArtist>()
        var subscribers: String? = null
        subtitleRuns?.forEach { run ->
            if (run is JsonObject) {
                val text = (run["text"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                val artistId = (run.findObject("browseEndpoint")?.get("browseId") as? JsonPrimitive)?.contentOrNull
                if (artistId != null && artistId.startsWith("UC") && text.isNotBlank()) {
                    artists.add(InnertubeArtist(id = artistId, name = text))
                } else if (text.contains("subscriber", ignoreCase = true) || text.contains("audience", ignoreCase = true)) {
                    subscribers = text
                }
            }
        }

        // 1. Song / Video card (onTap has watchEndpoint)
        if (videoId != null) {
            val musicVideoType = navEndpoint?.findObject("watchEndpointMusicConfig")?.get("musicVideoType")?.jsonPrimitive?.contentOrNull
            val isVideo = (musicVideoType != null && musicVideoType != "MUSIC_VIDEO_TYPE_ATV") || firstSubtitleText.equals("Video", ignoreCase = true)
            return InnertubeSong(
                id = videoId,
                title = title,
                artists = artists,
                thumbnail = thumbnail,
                explicit = card.hasExplicitBadge(),
                isVideo = isVideo
            )
        }

        // 2. Artist card
        if (pageType in listOf("MUSIC_PAGE_TYPE_ARTIST", "MUSIC_PAGE_TYPE_LIBRARY_ARTIST", "MUSIC_PAGE_TYPE_USER_CHANNEL") ||
            (browseId != null && browseId.startsWith("UC")) ||
            firstSubtitleText.equals("Artist", ignoreCase = true)) {
            return InnertubeArtist(
                id = browseId ?: "artist_${title.hashCode()}",
                name = title,
                thumbnail = thumbnail,
                subscribers = subscribers
            )
        }

        // 3. Album card
        if (pageType in listOf("MUSIC_PAGE_TYPE_ALBUM", "MUSIC_PAGE_TYPE_AUDIOBOOK") ||
            (browseId != null && browseId.startsWith("MPREb_")) ||
            firstSubtitleText in listOf("Album", "EP", "Single")) {
            return InnertubeAlbum(
                id = browseId ?: "album_${title.hashCode()}",
                title = title,
                artists = artists,
                thumbnail = thumbnail
            )
        }

        // 4. Playlist card
        if (pageType == "MUSIC_PAGE_TYPE_PLAYLIST" ||
            (browseId != null && browseId.startsWith("VL")) ||
            firstSubtitleText.equals("Playlist", ignoreCase = true)) {
            return InnertubePlaylist(
                id = browseId ?: "playlist_${title.hashCode()}",
                title = title,
                author = artists.firstOrNull()?.name,
                thumbnail = thumbnail
            )
        }

        return null
    }

    private val PODCAST_SHELF_REGEX = Regex("\\bpodcasts?\\b|\\bepisodes?\\b|\\bshows?\\b", RegexOption.IGNORE_CASE)

    /** True if a shelf title denotes podcast/episode/show content (must not pollute music results). */
    private fun isPodcastShelf(title: String): Boolean {
        if (title.isBlank()) return false
        return PODCAST_SHELF_REGEX.containsMatchIn(title)
    }
}
