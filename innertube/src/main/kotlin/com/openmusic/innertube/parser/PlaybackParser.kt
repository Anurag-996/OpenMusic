package com.openmusic.innertube.parser

import com.openmusic.innertube.model.*
import kotlinx.serialization.json.*

/**
 * Playback-adjacent parsing: up-next queue recommendations and lyrics.
 */
internal object PlaybackParser {

    /**
     * Parses the `next` endpoint response to extract recommended songs for queue continuation.
     *
     * @param root Parsed JSON root object of the next response.
     * @return List of queued [InnertubeSong] items.
     */
    fun parseNextQueue(root: JsonObject): List<InnertubeSong> {
        val songs = mutableListOf<InnertubeSong>()
        val playlistPanel = root.findObject("playlistPanelRenderer") ?: return songs
        val contents = playlistPanel.findArray("contents") ?: return songs

        for (item in contents) {
            if (item !is JsonObject) continue
            val renderer = item["playlistPanelVideoRenderer"]?.jsonObject ?: continue
            val videoId = renderer["videoId"]?.jsonPrimitive?.contentOrNull ?: continue
            val title = renderer["title"]?.extractText() ?: "Unknown Song"
            val thumbnail = renderer["thumbnail"]?.extractThumbnail()
            val durationText = renderer["lengthText"]?.extractText()

            val artistRuns = renderer["shortBylineText"]?.findArray("runs")
                ?: renderer["longBylineText"]?.findArray("runs")
            val artists = mutableListOf<InnertubeArtist>()
            artistRuns?.forEach { run ->
                if (run is JsonObject) {
                    val name = run["text"]?.jsonPrimitive?.contentOrNull?.trim() ?: return@forEach
                    val artistId = run.findObject("browseEndpoint")?.get("browseId")?.jsonPrimitive?.contentOrNull
                    if (isArtistText(name)) {
                        artists.add(InnertubeArtist(id = artistId ?: "artist_${name.hashCode()}", name = name))
                    }
                }
            }
            if (artists.isEmpty()) {
                val bylineText = renderer["shortBylineText"]?.extractText()
                    ?: renderer["longBylineText"]?.extractText()
                if (!bylineText.isNullOrBlank()) {
                    val candidate = bylineText.split(Regex("[•·|]")).map { it.trim() }.firstOrNull { isArtistText(it) }
                    if (!candidate.isNullOrBlank()) {
                        artists.add(InnertubeArtist(id = "artist_${candidate.hashCode()}", name = candidate))
                    }
                }
            }

            songs.add(
                InnertubeSong(
                    id = videoId,
                    title = title,
                    artists = artists,
                    durationText = durationText,
                    durationSeconds = parseDurationToSeconds(durationText),
                    thumbnail = thumbnail,
                    explicit = renderer.hasExplicitBadge()
                )
            )
        }
        return songs
    }

    /**
     * Extracts the `MPLYt_...` lyrics browse ID from a `/next` endpoint response.
     */
    fun parseLyricsBrowseId(root: JsonObject): String? {
        val tabs = root.findArray("tabs") ?: return null
        var fallbackLyricsTabId: String? = null
        for (tab in tabs) {
            if (tab !is JsonObject) continue
            val renderer = tab["tabRenderer"]?.jsonObject ?: continue
            val browseId = renderer["endpoint"]
                ?.jsonObject
                ?.get("browseEndpoint")
                ?.jsonObject
                ?.get("browseId")
                ?.jsonPrimitive
                ?.contentOrNull
                ?.takeIf { it.isNotBlank() }
                ?: continue
            if (browseId.startsWith("MPLY")) return browseId
            val title = renderer["title"]?.jsonPrimitive?.contentOrNull.orEmpty()
            if (title.equals("Lyrics", ignoreCase = true)) {
                fallbackLyricsTabId = browseId
            }
        }
        return fallbackLyricsTabId
    }

    /**
     * Parses song lyrics from a lyrics tab or browse response.
     * Supports both `ANDROID_MUSIC` time-synced `timedLyricsData` and plain
     * `musicDescriptionShelfRenderer` responses.
     *
     * @param root Parsed JSON root object.
     * @return Parsed [InnertubeLyrics] or `null` if lyrics are not present.
     */
    fun parseLyrics(root: JsonObject): InnertubeLyrics? {
        val timedArray = root.findArray("timedLyricsData")
        if (timedArray != null) {
            val synced = timedArray.mapNotNull { element ->
                val obj = element as? JsonObject ?: return@mapNotNull null
                val cueRange = obj["cueRange"] as? JsonObject
                val startMs = cueRange?.get("startTimeMilliseconds").toLongMs()
                    ?: cueRange?.get("startTimeMs").toLongMs()
                    ?: obj["startTimeMs"].toLongMs()
                    ?: obj["startTimeMilliseconds"].toLongMs()
                    ?: return@mapNotNull null
                val text = obj["lyricLine"]?.jsonPrimitive?.contentOrNull?.trim()
                    ?.takeIf { it.isNotEmpty() }
                    ?: obj["badgedLyrics"]?.extractText()?.trim()?.takeIf { it.isNotEmpty() }
                    ?: obj["lyrics"]?.extractText()?.trim()?.takeIf { it.isNotEmpty() }
                    ?: return@mapNotNull null
                SyncedLine(timeMs = startMs.coerceAtLeast(0L), text = text)
            }.sortedBy { it.timeMs }

            if (synced.isNotEmpty()) {
                return InnertubeLyrics(
                    plainLyrics = synced.joinToString("\n") { it.text },
                    syncedLyrics = synced,
                    source = "YouTube Music"
                )
            }
        }

        val description = root.findObject("musicDescriptionShelfRenderer")
            ?.get("description")
            ?.extractText()
            ?: root.findObject("description")?.extractText()
            ?: root.findObject("plainText")?.jsonPrimitive?.contentOrNull
        if (!description.isNullOrBlank()) {
            return InnertubeLyrics(
                plainLyrics = description,
                source = "YouTube Music"
            )
        }
        return null
    }

    private fun JsonElement?.toLongMs(): Long? {
        val prim = this as? JsonPrimitive ?: return null
        return prim.longOrNull ?: prim.contentOrNull?.toLongOrNull()
    }
}
