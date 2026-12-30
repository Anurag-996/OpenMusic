package com.openmusic.innertube.parser

import com.openmusic.innertube.model.*
import kotlinx.serialization.json.*

/**
 * Browse-response parsing: home/explore feed shelves, album and playlist
 * detail headers, artist headers, and mood/genre navigation.
 */
internal object BrowseParser {

    /**
     * Parses browse response sections and shelves into a list of [InnertubeSection] items.
     *
     * @param root Parsed JSON root object of a browse response.
     * @return List of parsed [InnertubeSection] shelves.
     */
    fun parseBrowseSections(root: JsonObject): List<InnertubeSection> {
        val sections = mutableListOf<InnertubeSection>()
        val contents = MediaItemParser.findSectionListContents(root)

        for (sectionJson in contents) {
            val title = MediaItemParser.extractSectionTitle(sectionJson) ?: continue
            val items = mutableListOf<InnertubeMediaItem>()

            val carouselItems = sectionJson.findObject("musicCarouselShelfRenderer")
                ?.findArray("contents")
                ?: sectionJson.findObject("musicShelfRenderer")
                    ?.findArray("contents")

            carouselItems?.forEach { element ->
                if (element is JsonObject) {
                    val parsed = MediaItemParser.parseItem(element)
                    if (parsed != null) {
                        items.add(parsed)
                    }
                }
            }

            if (items.isNotEmpty()) {
                sections.add(InnertubeSection(title = title, items = items))
            }
        }
        return sections
    }

    /**
     * Parses an album or playlist detail page header and item list.
     *
     * @param root Parsed JSON root object of an album or playlist browse response.
     * @return Parsed [InnertubeAlbum] or `null` if unable to parse.
     */
    fun parseAlbumOrPlaylist(root: JsonObject): InnertubeAlbum? {
        val header = root.findObject("musicDetailHeaderRenderer")
            ?: root.findObject("musicEditablePlaylistDetailHeaderRenderer")
            ?: root.findObject("musicResponsiveHeaderRenderer")

        val title = header?.findObject("title")?.extractText() ?: "Album"
        val subtitleRuns = header?.findObject("subtitle")?.findArray("runs")
        var year: String? = null
        val artists = mutableListOf<InnertubeArtist>()

        subtitleRuns?.forEach { run ->
            if (run is JsonObject) {
                val text = run["text"]?.jsonPrimitive?.contentOrNull ?: ""
                val browseId = run.findObject("browseEndpoint")?.get("browseId")?.jsonPrimitive?.contentOrNull
                if (browseId != null && browseId.startsWith("UC")) {
                    artists.add(InnertubeArtist(id = browseId, name = text))
                } else if (text.matches(Regex("\\d{4}"))) {
                    year = text
                }
            }
        }

        if (artists.isEmpty()) {
            val strapline = header?.findObject("straplineTextOne")?.extractText()
                ?: header?.findObject("strapline")?.extractText()
            if (!strapline.isNullOrBlank() && !strapline.contains("views", ignoreCase = true) && !strapline.contains("subscribers", ignoreCase = true)) {
                artists.add(InnertubeArtist(id = "artist_${strapline.hashCode()}", name = strapline))
            }
        }

        val thumbnail = header?.findObject("thumbnail")?.extractThumbnail()

        val songs = mutableListOf<InnertubeSong>()
        val listItems = (MediaItemParser.findMusicResponsiveListItems(root) + MediaItemParser.findMusicMultiRowListItems(root)).distinctBy { it.id }
        for (item in listItems) {
            if (item is InnertubeSong) {
                var resolvedSong = item
                if (resolvedSong.artists.isEmpty() && artists.isNotEmpty()) {
                    resolvedSong = resolvedSong.copy(artists = artists)
                }
                // Album/playlist track rows usually carry no thumbnail of their
                // own — inherit the header artwork instead of showing nothing.
                if (resolvedSong.thumbnail == null) {
                    resolvedSong = resolvedSong.copy(thumbnail = thumbnail)
                }
                songs.add(resolvedSong)
            }
        }

        val browseId = root.findObject("navigationEndpoint")?.findObject("browseEndpoint")
            ?.get("browseId")?.jsonPrimitive?.contentOrNull
            ?: root.findObject("browseEndpoint")?.get("browseId")?.jsonPrimitive?.contentOrNull
            ?: ""

        return InnertubeAlbum(
            id = browseId,
            title = title,
            artists = artists,
            year = year,
            thumbnail = thumbnail,
            trackCount = songs.size,
            songs = songs
        )
    }

    /**
     * Parses an artist channel page header into an [InnertubeArtist].
     *
     * @param root Parsed JSON root object of the artist browse response.
     * @param artistId Channel ID of the artist.
     * @return Parsed [InnertubeArtist].
     */
    fun parseArtist(root: JsonObject, artistId: String): InnertubeArtist {
        val header = root.findObject("musicVisualHeaderRenderer")
            ?: root.findObject("musicImmersiveHeaderRenderer")
            ?: root.findObject("musicHeaderRenderer")

        val name = header?.findObject("title")?.extractText() ?: "Artist"
        val thumbnail = header?.findObject("thumbnail")?.extractThumbnail()
        val subs = header?.findObject("subscriptionButton")?.findObject("subscriberCountText")?.extractText()

        // Full artist page body: Top songs shelf, Albums/Singles/Videos
        // carousels, playlists and "Fans might also like" (same idea as a
        // full artist page: header + dynamic sections, not header-only).
        val sections = parseBrowseSections(root)

        val description = root.findObject("musicDescriptionShelfRenderer")
            ?.findObject("description")?.extractText()

        val monthlyListeners = root.findObject("monthlyListenerCount")?.extractText()

        return InnertubeArtist(
            id = artistId,
            name = name,
            thumbnail = thumbnail,
            subscribers = subs,
            description = description,
            monthlyListeners = monthlyListeners,
            sections = sections
        )
    }

    /**
     * Parses home mood & moment filter chips from browse response.
     */
    fun parseHomeChips(root: JsonObject): List<InnertubeChip> {
        val chips = mutableListOf<InnertubeChip>()
        findObjectsRecursively(root, "chipCloudChipRenderer") { chipObj ->
            val title = chipObj.findObject("text")?.extractText()
            val params = chipObj.findObject("navigationEndpoint")?.findObject("browseEndpoint")
                ?.get("params")?.jsonPrimitive?.contentOrNull
            if (!title.isNullOrBlank()) {
                chips.add(InnertubeChip(title = title, params = params))
            }
        }
        return chips.distinctBy { it.title }
    }

    /**
     * Parses mood and genre navigation cards from browse response.
     */
    fun parseMoodAndGenres(root: JsonObject): List<InnertubeMoodGenreItem> {
        val items = mutableListOf<InnertubeMoodGenreItem>()
        findObjectsRecursively(root, "musicNavigationButtonRenderer") { btnObj ->
            val title = btnObj.findObject("buttonText")?.extractText()
            val stripeColor = btnObj.findObject("solid")?.get("leftStripeColor")
                ?.jsonPrimitive?.longOrNull
            val browseEndpoint = btnObj.findObject("clickCommand")?.findObject("browseEndpoint")
            val browseId = browseEndpoint?.get("browseId")?.jsonPrimitive?.contentOrNull ?: "FEmusic_moods_and_genres_category"
            val params = browseEndpoint?.get("params")?.jsonPrimitive?.contentOrNull
            if (!title.isNullOrBlank() && params != null) {
                items.add(
                    InnertubeMoodGenreItem(
                        title = title,
                        stripeColor = stripeColor,
                        browseId = browseId,
                        params = params
                    )
                )
            }
        }
        return items.distinctBy { it.title }
    }
}
