package com.openmusic.innertube.parser

import com.openmusic.innertube.model.*
import kotlinx.serialization.json.JsonObject

/**
 * Robust JSON parser extracting structured entities (songs, albums, artists, playlists, lyrics)
 * from YouTube InnerTube's deeply nested component renderers.
 *
 * Implementation is split by responsibility across focused parsers in this
 * package ([SearchParser], [BrowseParser], [PlaybackParser], [MediaItemParser],
 * [JsonParsing]); this object preserves the single public entry point.
 */
object ResponseParser {

    /**
     * Parses a search response into categorized [InnertubeSearchResult] collections.
     *
     * @param root Parsed JSON root object of the search response.
     * @param query The search query string.
     * @return Categorized [InnertubeSearchResult].
     */
    fun parseSearch(root: JsonObject, query: String): InnertubeSearchResult =
        SearchParser.parseSearch(root, query)

    /**
     * Parses a paginated follow-up response into categorized items plus the next token.
     *
     * @param root Parsed JSON root object of the continuation response.
     * @param query The original search query string.
     * @return Categorized [InnertubeSearchResult] carrying [InnertubeSearchResult.continuation].
     */
    fun parseSearchContinuation(root: JsonObject, query: String): InnertubeSearchResult =
        SearchParser.parseSearchContinuation(root, query)

    /**
     * Parses browse response sections and shelves into a list of [InnertubeSection] items.
     *
     * @param root Parsed JSON root object of a browse response.
     * @return List of parsed [InnertubeSection] shelves.
     */
    fun parseBrowseSections(root: JsonObject): List<InnertubeSection> =
        BrowseParser.parseBrowseSections(root)

    /**
     * Parses an album or playlist detail page header and item list.
     *
     * @param root Parsed JSON root object of an album or playlist browse response.
     * @return Parsed [InnertubeAlbum] or `null` if unable to parse.
     */
    fun parseAlbumOrPlaylist(root: JsonObject): InnertubeAlbum? =
        BrowseParser.parseAlbumOrPlaylist(root)

    /**
     * Parses an artist channel page header into an [InnertubeArtist].
     *
     * @param root Parsed JSON root object of the artist browse response.
     * @param artistId Channel ID of the artist.
     * @return Parsed [InnertubeArtist].
     */
    fun parseArtist(root: JsonObject, artistId: String): InnertubeArtist =
        BrowseParser.parseArtist(root, artistId)

    /**
     * Parses the `next` endpoint response to extract recommended songs for queue continuation.
     *
     * @param root Parsed JSON root object of the next response.
     * @return List of queued [InnertubeSong] items.
     */
    fun parseNextQueue(root: JsonObject): List<InnertubeSong> =
        PlaybackParser.parseNextQueue(root)

    /**
     * Extracts the `MPLYt_...` lyrics browse ID from a `/next` endpoint response.
     */
    fun parseLyricsBrowseId(root: JsonObject): String? =
        PlaybackParser.parseLyricsBrowseId(root)

    /**
     * Parses song lyrics from a lyrics tab or browse response.
     *
     * @param root Parsed JSON root object.
     * @return Parsed [InnertubeLyrics] or `null` if lyrics are not present.
     */
    fun parseLyrics(root: JsonObject): InnertubeLyrics? =
        PlaybackParser.parseLyrics(root)

    /**
     * Parses home mood & moment filter chips from browse response.
     */
    fun parseHomeChips(root: JsonObject): List<InnertubeChip> =
        BrowseParser.parseHomeChips(root)

    /**
     * Parses mood and genre navigation cards from browse response.
     */
    fun parseMoodAndGenres(root: JsonObject): List<InnertubeMoodGenreItem> =
        BrowseParser.parseMoodAndGenres(root)
}
