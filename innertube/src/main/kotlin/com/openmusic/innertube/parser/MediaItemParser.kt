package com.openmusic.innertube.parser

import com.openmusic.innertube.model.*
import kotlinx.serialization.json.*

/**
 * Item-level renderer parsing: converts individual `musicTwoRowItemRenderer`,
 * `musicResponsiveListItemRenderer`, and `musicMultiRowListItemRenderer`
 * payloads into typed [InnertubeMediaItem] entities.
 */
internal object MediaItemParser {

    fun findMusicResponsiveListItems(root: JsonElement): List<InnertubeMediaItem> {
        val items = mutableListOf<InnertubeMediaItem>()
        findObjectsRecursively(root, "musicResponsiveListItemRenderer") { itemObj ->
            parseMusicResponsiveListItem(itemObj)?.let { items.add(it) }
        }
        return items
    }

    fun findMusicMultiRowListItems(root: JsonElement): List<InnertubeMediaItem> {
        val items = mutableListOf<InnertubeMediaItem>()
        findObjectsRecursively(root, "musicMultiRowListItemRenderer") { itemObj ->
            parseMusicMultiRowListItem(itemObj)?.let { items.add(it) }
        }
        return items
    }

    fun findMusicTwoRowItems(root: JsonElement): List<InnertubeMediaItem> {
        val items = mutableListOf<InnertubeMediaItem>()
        findObjectsRecursively(root, "musicTwoRowItemRenderer") { itemObj ->
            parseMusicTwoRowItem(itemObj)?.let { items.add(it) }
        }
        return items
    }

    fun findSectionListContents(root: JsonElement): List<JsonObject> {
        val contents = mutableListOf<JsonObject>()
        findObjectsRecursively(root, "sectionListRenderer") { sectionList ->
            sectionList["contents"]?.jsonArray?.forEach { elem ->
                if (elem is JsonObject) contents.add(elem)
            }
        }
        return contents
    }

    fun extractSectionTitle(sectionJson: JsonObject): String? {
        val header = sectionJson.findObject("musicCarouselShelfRenderer")?.get("header")
            ?: sectionJson.findObject("musicShelfRenderer")?.get("title")
        return header?.extractText()
    }

    fun parseItem(obj: JsonObject, fallbackArtists: List<InnertubeArtist> = emptyList()): InnertubeMediaItem? {
        val twoRow = obj["musicTwoRowItemRenderer"]?.jsonObject
        if (twoRow != null) return parseMusicTwoRowItem(twoRow)

        val responsive = obj["musicResponsiveListItemRenderer"]?.jsonObject
        if (responsive != null) return parseMusicResponsiveListItem(responsive, fallbackArtists)

        val multiRow = obj["musicMultiRowListItemRenderer"]?.jsonObject
        if (multiRow != null) return parseMusicMultiRowListItem(multiRow)

        return null
    }

    fun parseMusicTwoRowItem(obj: JsonObject): InnertubeMediaItem? {
        val title = obj["title"]?.extractText() ?: return null
        val thumbnail = obj["thumbnailRenderer"]?.extractThumbnail()
            ?: obj.findObject("thumbnail")?.extractThumbnail()

        val navEndpoint = obj["navigationEndpoint"]?.jsonObject
        val watchEndpoint = navEndpoint?.findObject("watchEndpoint")
        val browseEndpoint = navEndpoint?.findObject("browseEndpoint")

        val rawBrowseId = browseEndpoint?.get("browseId")?.jsonPrimitive?.contentOrNull
            ?: obj.findObject("browseEndpoint")?.get("browseId")?.jsonPrimitive?.contentOrNull

        // Search for videoId in navigationEndpoint, thumbnailOverlay, or any watchEndpoint
        val videoId = watchEndpoint?.get("videoId")?.jsonPrimitive?.contentOrNull
            ?: obj.findObject("watchEndpoint")?.get("videoId")?.jsonPrimitive?.contentOrNull
            ?: obj.findObject("playlistItemData")?.get("videoId")?.jsonPrimitive?.contentOrNull
            ?: if (rawBrowseId?.startsWith("MPED") == true) rawBrowseId.removePrefix("MPED") else null

        val browseId = if (rawBrowseId?.startsWith("MPED") == true) null else rawBrowseId

        val subtitleRuns = obj["subtitle"]?.findArray("runs")
        val artists = mutableListOf<InnertubeArtist>()
        var year: String? = null

        subtitleRuns?.forEach { run ->
            if (run is JsonObject) {
                val text = run["text"]?.jsonPrimitive?.contentOrNull?.trim() ?: ""
                val bId = run.findObject("browseEndpoint")?.get("browseId")?.jsonPrimitive?.contentOrNull
                if (bId != null && bId.startsWith("UC")) {
                    artists.add(InnertubeArtist(id = bId, name = text))
                } else if (text.matches(Regex("\\d{4}"))) {
                    year = text
                } else if (isArtistText(text) && (bId == null || !bId.startsWith("MPREb_"))) {
                    artists.add(InnertubeArtist(id = bId ?: "artist_${text.hashCode()}", name = text))
                }
            }
        }

        if (artists.isEmpty()) {
            val subtitleText = obj["subtitle"]?.extractText()
            if (!subtitleText.isNullOrBlank()) {
                val candidate = subtitleText.split(Regex("[•·|]")).map { it.trim() }.firstOrNull { isArtistText(it) }
                if (!candidate.isNullOrBlank()) {
                    artists.add(InnertubeArtist(id = "artist_${candidate.hashCode()}", name = candidate))
                }
            }
        }

        // If a videoId is present, this item is a playable song/video, NOT a playlist
        if (videoId != null) {
            return InnertubeSong(
                id = videoId,
                title = title,
                artists = artists,
                thumbnail = thumbnail,
                explicit = obj.hasExplicitBadge()
            )
        }

        if (browseId != null) {
            return when {
                browseId.startsWith("MPREb_") || browseId.startsWith("FEmusic_library_album") -> {
                    InnertubeAlbum(
                        id = browseId,
                        title = title,
                        artists = artists,
                        year = year,
                        thumbnail = thumbnail
                    )
                }
                browseId.startsWith("UC") -> {
                    InnertubeArtist(
                        id = browseId,
                        name = title,
                        thumbnail = thumbnail
                    )
                }
                else -> {
                    InnertubePlaylist(
                        id = browseId,
                        title = title,
                        author = artists.firstOrNull()?.name,
                        thumbnail = thumbnail
                    )
                }
            }
        }
        return null
    }

    fun parseMusicResponsiveListItem(
        obj: JsonObject,
        fallbackArtists: List<InnertubeArtist> = emptyList()
    ): InnertubeMediaItem? {
        val flexColumns = obj["flexColumns"]?.jsonArray ?: return null
        if (flexColumns.isEmpty()) return null

        val titleCol = flexColumns.getOrNull(0)?.jsonObject
        val title = titleCol?.extractText() ?: return null

        val thumbnail = obj.findObject("thumbnail")?.extractThumbnail()

        val navEndpoint = obj["navigationEndpoint"]?.jsonObject
            ?: titleCol.findObject("navigationEndpoint")
            ?: obj.findObject("navigationEndpoint")
        val overlayPlayEndpoint = obj.findObject("overlay")?.findObject("playNavigationEndpoint")

        val videoId = obj.findObject("playlistItemData")?.get("videoId")?.jsonPrimitive?.contentOrNull
            ?: navEndpoint?.findObject("watchEndpoint")?.get("videoId")?.jsonPrimitive?.contentOrNull
            ?: overlayPlayEndpoint?.findObject("watchEndpoint")?.get("videoId")?.jsonPrimitive?.contentOrNull
            ?: obj.findObject("watchEndpoint")?.get("videoId")?.jsonPrimitive?.contentOrNull

        val browseEndpoint = navEndpoint?.findObject("browseEndpoint")
            ?: titleCol.findObject("browseEndpoint")
        val browseId = browseEndpoint?.get("browseId")?.jsonPrimitive?.contentOrNull
        val pageType = browseEndpoint?.findObject("browseEndpointContextMusicConfig")?.get("pageType")?.jsonPrimitive?.contentOrNull

        val secondCol = flexColumns.getOrNull(1)?.jsonObject
        val subtitleRuns = secondCol?.findArray("runs")
        val firstSubtitleText = subtitleRuns?.firstOrNull()?.let {
            (it as? JsonObject)?.get("text")?.jsonPrimitive?.contentOrNull?.trim()
        }.orEmpty()

        // 1. Episode check - exclude podcast episodes from music search
        if (pageType == "MUSIC_PAGE_TYPE_NON_MUSIC_AUDIO_TRACK_PAGE" || firstSubtitleText.equals("Episode", ignoreCase = true)) {
            return null
        }

        val artists = mutableListOf<InnertubeArtist>()
        var album: InnertubeAlbum? = null
        var durationText: String? = null

        subtitleRuns?.forEach { run ->
            if (run is JsonObject) {
                val text = run["text"]?.jsonPrimitive?.contentOrNull?.trim() ?: ""
                val bEndpoint = run.findObject("browseEndpoint")
                val bId = bEndpoint?.get("browseId")?.jsonPrimitive?.contentOrNull
                if (bId != null) {
                    if (bId.startsWith("UC")) {
                        artists.add(InnertubeArtist(id = bId, name = text))
                    } else if (bId.startsWith("MPREb_")) {
                        album = InnertubeAlbum(id = bId, title = text)
                    }
                } else if (text.matches(Regex("\\d+:\\d+"))) {
                    durationText = text
                } else if (isArtistText(text)) {
                    artists.add(InnertubeArtist(id = "artist_${text.hashCode()}", name = text))
                }
            }
        }

        if (artists.isEmpty()) {
            val subtitleText = secondCol?.extractText()
            if (!subtitleText.isNullOrBlank()) {
                val candidate = subtitleText.split(Regex("[•·|]")).map { it.trim() }.firstOrNull { isArtistText(it) }
                if (!candidate.isNullOrBlank()) {
                    artists.add(InnertubeArtist(id = "artist_${candidate.hashCode()}", name = candidate))
                }
            }
        }

        val effectiveArtists = artists.ifEmpty { fallbackArtists }

        val fixedColumns = obj["fixedColumns"]?.jsonArray
        if (durationText == null && fixedColumns != null && fixedColumns.isNotEmpty()) {
            val fixedColObj = fixedColumns.getOrNull(0)
            if (fixedColObj is JsonObject) {
                durationText = fixedColObj.extractText()
            }
        }

        // 2. Artist check
        if (pageType in listOf("MUSIC_PAGE_TYPE_ARTIST", "MUSIC_PAGE_TYPE_LIBRARY_ARTIST", "MUSIC_PAGE_TYPE_USER_CHANNEL") ||
            (browseId != null && browseId.startsWith("UC")) ||
            (videoId == null && firstSubtitleText.equals("Artist", ignoreCase = true))) {
            return InnertubeArtist(
                id = browseId ?: "artist_${title.hashCode()}",
                name = title,
                thumbnail = thumbnail
            )
        }

        // 3. Album check
        if (pageType in listOf("MUSIC_PAGE_TYPE_ALBUM", "MUSIC_PAGE_TYPE_AUDIOBOOK") ||
            (browseId != null && (browseId.startsWith("MPREb_") || browseId.startsWith("FEmusic_library_album"))) ||
            (videoId == null && firstSubtitleText in listOf("Album", "EP", "Single"))) {
            val albumId = browseId ?: obj.findObject("playlistId")?.jsonPrimitive?.contentOrNull ?: "album_${title.hashCode()}"
            return InnertubeAlbum(
                id = albumId,
                title = title,
                artists = effectiveArtists,
                thumbnail = thumbnail
            )
        }

        // 4. Playlist check
        if (pageType == "MUSIC_PAGE_TYPE_PLAYLIST" ||
            (browseId != null && browseId.startsWith("VL")) ||
            (videoId == null && firstSubtitleText.equals("Playlist", ignoreCase = true))) {
            return InnertubePlaylist(
                id = browseId ?: "playlist_${title.hashCode()}",
                title = title,
                author = effectiveArtists.firstOrNull()?.name,
                thumbnail = thumbnail
            )
        }

        // 5. Song / Video check
        if (videoId != null) {
            val musicVideoType = overlayPlayEndpoint?.findObject("watchEndpointMusicConfig")?.get("musicVideoType")?.jsonPrimitive?.contentOrNull
                ?: navEndpoint?.findObject("watchEndpointMusicConfig")?.get("musicVideoType")?.jsonPrimitive?.contentOrNull
            val isVideo = (musicVideoType != null && musicVideoType != "MUSIC_VIDEO_TYPE_ATV") || firstSubtitleText.equals("Video", ignoreCase = true)
            return InnertubeSong(
                id = videoId,
                title = title,
                artists = effectiveArtists,
                album = album,
                durationText = durationText,
                durationSeconds = parseDurationToSeconds(durationText),
                thumbnail = thumbnail,
                explicit = obj.hasExplicitBadge(),
                isVideo = isVideo
            )
        }

        return null
    }

    fun parseMusicMultiRowListItem(obj: JsonObject): InnertubeMediaItem? {
        val title = obj["title"]?.extractText() ?: return null
        val thumbnail = obj["thumbnailRenderer"]?.extractThumbnail()
            ?: obj.findObject("thumbnail")?.extractThumbnail()

        val titleBrowseId = obj["title"]?.findObject("browseEndpoint")?.get("browseId")?.jsonPrimitive?.contentOrNull
        val titleVideoId = obj["title"]?.findObject("watchEndpoint")?.get("videoId")?.jsonPrimitive?.contentOrNull

        val videoId = titleVideoId
            ?: obj.findObject("watchEndpoint")?.get("videoId")?.jsonPrimitive?.contentOrNull
            ?: obj.findObject("playlistItemData")?.get("videoId")?.jsonPrimitive?.contentOrNull
            ?: if (titleBrowseId?.startsWith("MPED") == true) titleBrowseId.removePrefix("MPED") else null
            ?: obj.findObject("browseEndpoint")?.get("browseId")?.jsonPrimitive?.contentOrNull?.let {
                if (it.startsWith("MPED")) it.removePrefix("MPED") else null
            }

        val secondTitleRuns = obj["secondTitle"]?.findArray("runs")
        val subtitleRuns = obj["subtitle"]?.findArray("runs")
        val allRuns = (secondTitleRuns ?: emptyList()) + (subtitleRuns ?: emptyList())

        val artists = mutableListOf<InnertubeArtist>()
        var durationText: String? = null

        allRuns.forEach { run ->
            if (run is JsonObject) {
                val text = run["text"]?.jsonPrimitive?.contentOrNull?.trim() ?: ""
                val bId = run.findObject("browseEndpoint")?.get("browseId")?.jsonPrimitive?.contentOrNull
                if (bId != null && bId.startsWith("UC")) {
                    artists.add(InnertubeArtist(id = bId, name = text))
                } else if (isDurationText(text)) {
                    durationText = text
                } else if (isArtistText(text) && (bId == null || !bId.startsWith("MPREb_"))) {
                    artists.add(InnertubeArtist(id = bId ?: "artist_${text.hashCode()}", name = text))
                }
            }
        }

        if (durationText == null) {
            val secondTitleText = obj["secondTitle"]?.extractText()
            val subtitleText = obj["subtitle"]?.extractText()
            val combined = listOfNotNull(secondTitleText, subtitleText).joinToString(" • ")
            for (part in combined.split(Regex("[•·|]")).map { it.trim() }) {
                if (isDurationText(part)) {
                    durationText = part
                    break
                }
            }
        }

        if (durationText == null) {
            durationText = obj.findObject("playbackProgress")?.findObject("durationText")?.extractText()
                ?: obj.findObject("musicPlaybackProgressRenderer")?.findObject("durationText")?.extractText()
        }

        if (artists.isEmpty()) {
            val secondTitleText = obj["secondTitle"]?.extractText()
            val subtitleText = obj["subtitle"]?.extractText()
            val combined = listOfNotNull(secondTitleText, subtitleText).joinToString(" • ")
            if (combined.isNotBlank()) {
                val candidate = combined.split(Regex("[•·|]")).map { it.trim() }.firstOrNull { isArtistText(it) }
                if (!candidate.isNullOrBlank()) {
                    artists.add(InnertubeArtist(id = "artist_${candidate.hashCode()}", name = candidate))
                }
            }
        }

        val cleanedDuration = durationText?.replace("•", "")?.replace("·", "")?.trim()

        if (videoId != null) {
            return InnertubeSong(
                id = videoId,
                title = title,
                artists = artists,
                durationText = cleanedDuration,
                durationSeconds = parseDurationToSeconds(cleanedDuration),
                thumbnail = thumbnail,
                explicit = obj.hasExplicitBadge()
            )
        }

        val browseId = titleBrowseId ?: obj.findObject("browseEndpoint")?.get("browseId")?.jsonPrimitive?.contentOrNull
        if (browseId != null) {
            val authorName = artists.firstOrNull()?.name
                ?: obj["secondTitle"]?.extractText()?.split(Regex("[•·|]"))?.firstOrNull()?.trim()
            return when {
                browseId.startsWith("MPREb_") -> {
                    InnertubeAlbum(
                        id = browseId,
                        title = title,
                        artists = artists,
                        thumbnail = thumbnail
                    )
                }
                browseId.startsWith("UC") -> {
                    InnertubeArtist(
                        id = browseId,
                        name = title,
                        thumbnail = thumbnail
                    )
                }
                else -> {
                    InnertubePlaylist(
                        id = browseId,
                        title = title,
                        author = authorName,
                        thumbnail = thumbnail
                    )
                }
            }
        }

        return null
    }
}
