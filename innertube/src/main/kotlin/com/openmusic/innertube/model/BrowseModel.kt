package com.openmusic.innertube.model

import kotlinx.serialization.Serializable

/**
 * Request payload for InnerTube `browse` endpoint.
 *
 * @property context Standard InnerTube client context.
 * @property browseId Target browse identifier (e.g. channel, album, or playlist ID).
 * @property params Optional filter or sorting parameters.
 * @property continuation Pagination continuation token.
 */
@Serializable
data class BrowseRequestBody(
    val context: InnerTubeContext,
    val browseId: String? = null,
    val params: String? = null,
    val continuation: String? = null
)

/**
 * Request payload for InnerTube `next` endpoint for queue population and track recommendations.
 *
 * @property context Standard InnerTube client context.
 * @property videoId Active video ID.
 * @property playlistId Optional active playlist ID.
 * @property playlistSetVideoId Optional index or video ID within playlist.
 * @property continuation Pagination continuation token.
 * @property isAudioOnly Whether to request audio-only recommendations.
 */
@Serializable
data class NextRequestBody(
    val context: InnerTubeContext,
    val videoId: String? = null,
    val playlistId: String? = null,
    val playlistSetVideoId: String? = null,
    val continuation: String? = null,
    val isAudioOnly: Boolean = true
)

/**
 * Request payload for InnerTube `search` endpoint.
 *
 * @property context Standard InnerTube client context.
 * @property query Search query string.
 * @property params Optional filter parameters.
 * @property continuation Pagination continuation token.
 */
@Serializable
data class SearchRequestBody(
    val context: InnerTubeContext,
    val query: String,
    val params: String? = null,
    val continuation: String? = null
)

/**
 * Request payload for InnerTube search autocompletion suggestions endpoint.
 *
 * @property context Standard InnerTube client context.
 * @property input Partial search query entered by user.
 */
@Serializable
data class SearchSuggestionsRequestBody(
    val context: InnerTubeContext,
    val input: String
)
