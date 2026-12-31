package com.openmusic.innertube.client

import com.openmusic.innertube.model.*
import com.openmusic.innertube.parser.ResponseParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import com.openmusic.innertube.network.NetworkClientProvider
import timber.log.Timber
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * HTTP client for communicating with YouTube InnerTube private API endpoints.
 *
 * Handles context generation for various client configurations (e.g. WEB_REMIX, VISIONOS),
 * visitor data tracking, and parsing responses into typed Kotlin models.
 *
 * @param okHttpClient HTTP client used for executing requests, defaulting to [NetworkClientProvider.sharedOkHttpClient].
 * @param json Kotlinx serialization JSON parser configured for lenient parsing.
 */
class InnerTubeClient(
    val okHttpClient: OkHttpClient = NetworkClientProvider.sharedOkHttpClient,
    val json: Json = createDefaultJson()
) {
    companion object {
        private const val TAG = "OM-InnerTube"
        private const val NETWORK_TAG = "OM-Network"
        private const val BASE_URL = "https://music.youtube.com/youtubei/v1"
        private const val YOUTUBE_BASE_URL = "https://www.youtube.com/youtubei/v1"
        private const val SW_JS_DATA_URL = "https://music.youtube.com/sw.js_data"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        /**
         * Returns the default production [OkHttpClient] configured with resilient DNS.
         */
        fun createDefaultOkHttpClient(): OkHttpClient {
            return NetworkClientProvider.sharedOkHttpClient
        }

        /**
         * Creates a Kotlinx [Json] instance configured with lenient parsing and ignoring unknown keys.
         */
        fun createDefaultJson(): Json {
            return Json {
                ignoreUnknownKeys = true
                isLenient = true
                encodeDefaults = true
                coerceInputValues = true
            }
        }
    }

    /**
     * YouTube visitor ID token captured from response headers or bodies.
     */
    @Volatile
    var visitorData: String? = null

    /**
     * Live `WEB_REMIX` client version discovered from `sw.js_data`, if fetched.
     */
    @Volatile
    private var webRemixClientVersion: String? = null

    /**
     * Optional authentication cookie header for signed-in sessions.
     */
    @Volatile
    var authCookie: String? = null

    /**
     * ISO 3166-1 alpha-2 country code used for InnerTube localization.
     * Defaults to the device locale country, falling back to "US".
     */
    @Volatile
    var localeCountry: String = run {
        val c = java.util.Locale.getDefault().country
        if (c.isNotBlank() && c.length == 2) c.uppercase() else "US"
    }

    /**
     * ISO 639 language code used for InnerTube localization.
     * Defaults to the device locale language, falling back to "en".
     */
    @Volatile
    var localeLanguage: String = run {
        val l = java.util.Locale.getDefault().language
        if (l.isNotBlank()) l.lowercase() else "en"
    }

    /**
     * Computes the Accept-Language header value matching the client's locale.
     */
    fun getAcceptLanguageHeader(): String {
        val languageTag = localeLanguage.replace('_', '-')
        val regionalTag = if ('-' in languageTag || localeCountry.isEmpty()) languageTag else "$languageTag-$localeCountry"
        val fallback = languageTag.substringBefore('-')
        return if (regionalTag == fallback) regionalTag else "$regionalTag,$fallback;q=0.9"
    }

    private fun effectiveClientVersion(clientConfig: YouTubeClientConfig): String {
        return if (clientConfig == YouTubeClientConfig.WEB_REMIX) {
            webRemixClientVersion ?: clientConfig.clientVersion
        } else {
            clientConfig.clientVersion
        }
    }

    /**
     * Builds the standard [InnerTubeContext] payload required by all InnerTube requests.
     *
     * @param clientConfig Target client persona configuration.
     * @param includeClientScreen Whether to include `clientScreen` (e.g. `"WATCH"`), reserved for player calls.
     * @return Fully populated [InnerTubeContext].
     */
    fun buildContext(
        clientConfig: YouTubeClientConfig,
        includeVisitorData: Boolean = true,
        visitorDataOverride: String? = null,
        includeClientScreen: Boolean = false
    ): InnerTubeContext {
        return InnerTubeContext(
            client = InnerTubeContext.ClientInfo(
                clientName = clientConfig.clientName,
                clientVersion = effectiveClientVersion(clientConfig),
                clientScreen = if (includeClientScreen) clientConfig.clientScreen else null,
                deviceMake = clientConfig.deviceMake,
                deviceModel = clientConfig.deviceModel,
                osName = clientConfig.osName,
                osVersion = clientConfig.osVersion,
                androidSdkVersion = clientConfig.androidSdkVersion,
                platform = clientConfig.platform,
                hl = localeLanguage,
                gl = localeCountry,
                visitorData = if (includeVisitorData) (visitorDataOverride ?: visitorData) else null,
                userAgent = if (clientConfig == YouTubeClientConfig.WEB_REMIX) null else clientConfig.userAgent
            )
        )
    }

    /**
     * Constructs an OkHttp [Request] targeted at an InnerTube endpoint.
     */
    private fun buildRequest(
        endpoint: String,
        bodyJson: String,
        clientConfig: YouTubeClientConfig,
        baseUrl: String = BASE_URL,
        includeVisitorData: Boolean = true,
        visitorDataOverride: String? = null
    ): Request {
        val url = "$baseUrl/$endpoint?prettyPrint=false"
        val requestBody = bodyJson.toRequestBody(JSON_MEDIA_TYPE)

        val builder = Request.Builder()
            .url(url)
            .post(requestBody)
            .header("User-Agent", clientConfig.userAgent)
            .header("Content-Type", "application/json")
            .header("X-YouTube-Client-Name", clientConfig.clientId)
            .header("X-YouTube-Client-Version", effectiveClientVersion(clientConfig))
            .header("X-Goog-Api-Format-Version", "1")
            .header("Accept-Language", getAcceptLanguageHeader())

        clientConfig.referer?.let { builder.header("Referer", it) }
        clientConfig.origin?.let {
            builder.header("Origin", it)
            builder.header("X-Origin", it)
        }
        if (includeVisitorData) {
            (visitorDataOverride ?: visitorData)?.let { builder.header("X-Goog-Visitor-Id", it) }
        }
        if (clientConfig.loginSupported) {
            authCookie?.let { builder.header("Cookie", it) }
        }

        return builder.build()
    }

    /**
     * Executes an asynchronous POST request to the specified endpoint on [Dispatchers.IO].
     */
    private suspend fun executePost(
        endpoint: String,
        bodyJson: String,
        clientConfig: YouTubeClientConfig = YouTubeClientConfig.WEB_REMIX,
        baseUrl: String = BASE_URL,
        includeVisitorData: Boolean = true,
        visitorDataOverride: String? = null
    ): String = withContext(Dispatchers.IO) {
        val request = buildRequest(endpoint, bodyJson, clientConfig, baseUrl, includeVisitorData, visitorDataOverride)
        Timber.tag(NETWORK_TAG).d("POST %s (client: %s, url: %s)", endpoint, clientConfig.clientName, baseUrl)

        val response = try {
            okHttpClient.newCall(request).execute()
        } catch (e: java.net.UnknownHostException) {
            Timber.tag(NETWORK_TAG).e(e, "DNS resolution failure for %s (%s)", baseUrl, e.message)
            throw e
        } catch (e: java.net.SocketTimeoutException) {
            Timber.tag(NETWORK_TAG).e(e, "Connection timeout for %s (%s)", baseUrl, e.message)
            throw e
        } catch (e: java.net.ConnectException) {
            Timber.tag(NETWORK_TAG).e(e, "Connection failed for %s (%s)", baseUrl, e.message)
            throw e
        } catch (e: IOException) {
            Timber.tag(NETWORK_TAG).e(e, "Network IO failure on POST %s: %s", endpoint, e.message)
            throw e
        }

        val bodyString = response.use { resp ->
            val headerVisitorId = resp.header("X-Goog-Visitor-Id")
            if (visitorDataOverride == null && visitorData == null && !headerVisitorId.isNullOrBlank()) {
                visitorData = headerVisitorId
                Timber.tag(TAG).d("Captured visitorData from header: %s", visitorData?.take(20))
            }
            val body = resp.body?.string() ?: throw IOException("Empty body on $endpoint")
            if (!resp.isSuccessful) {
                val code = resp.code
                val errorMsg = "HTTP $code on $endpoint: $body"
                Timber.tag(NETWORK_TAG).e(errorMsg)
                throw IOException(errorMsg)
            }
            body
        }

        // Try extracting visitorData if not yet set
        if (visitorDataOverride == null && visitorData == null) {
            extractVisitorDataFromBody(bodyString)?.let { extracted ->
                visitorData = extracted
                Timber.tag(TAG).d("Captured visitorData: %s", extracted.take(20))
            }
        }

        bodyString
    }

    private fun extractVisitorDataFromBody(bodyString: String): String? {
        return try {
            Regex("\"visitorData\"\\s*:\\s*\"([^\"]+)\"").find(bodyString)?.groupValues?.get(1)
        } catch (e: Exception) {
            Timber.tag(TAG).w(e, "Could not extract visitorData")
            null
        }
    }

    /**
     * Parses `(visitorData, clientVersion)` from YouTube Music's `sw.js_data` payload
     * after stripping the XSSI `)]}'` prefix.
     */
    internal fun parseSwJsData(rawBody: String): Pair<String?, String?> {
        return try {
            val cleaned = rawBody.trimStart().removePrefix(")]}'").trimStart()
            val root = json.parseToJsonElement(cleaned) as? JsonArray ?: return null to null
            val payload = (root.getOrNull(0) as? JsonArray)?.getOrNull(2) as? JsonArray
                ?: return null to null
            val clientInfo = (payload.getOrNull(0) as? JsonArray)?.getOrNull(0) as? JsonArray
            val parsedVisitor = (clientInfo?.getOrNull(13) as? JsonPrimitive)?.contentOrNull
                ?.takeIf { it.isNotBlank() }
                ?: (payload.getOrNull(6) as? JsonPrimitive)?.contentOrNull
                    ?.takeIf { it.isNotBlank() }
            val parsedVersion = (clientInfo?.getOrNull(16) as? JsonPrimitive)?.contentOrNull
                ?.takeIf { it.startsWith("1.") }
            parsedVisitor to parsedVersion
        } catch (e: Exception) {
            Timber.tag(TAG).w(e, "Could not parse sw.js_data")
            null to null
        }
    }

    private suspend fun fetchVisitorDataFromSwJs(): String? = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(SW_JS_DATA_URL)
            .get()
            .header("User-Agent", YouTubeClientConfig.WEB_REMIX.userAgent)
            .header("Accept-Language", getAcceptLanguageHeader())
            .header("Referer", "https://music.youtube.com/")
            .build()

        okHttpClient.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) {
                Timber.tag(TAG).w("sw.js_data returned HTTP %d", resp.code)
                return@use null
            }
            val body = resp.body?.string() ?: return@use null
            val (parsedVisitor, parsedVersion) = parseSwJsData(body)
            if (parsedVersion != null) {
                webRemixClientVersion = parsedVersion
            }
            parsedVisitor
        }
    }

    /**
     * Populates [visitorData] on demand from YouTube Music's `sw.js_data` (falling back
     * to `visitor_id`) when no browse/search call has set it yet.
     */
    suspend fun ensureVisitorData(): String? {
        visitorData?.let { return it }
        return fetchFreshVisitorData()
    }

    /**
     * Fetches a brand-new `visitorData` token from YouTube Music's `sw.js_data` endpoint
     * (falling back to InnerTube's `visitor_id` endpoint) without overwriting an
     * already-active browse/search [visitorData].
     *
     * Used by [com.openmusic.app.playback.stream.StreamResolver] to isolate playback sessions
     * from browse/PoToken traffic and recover from poisoned `visitorData` tokens that cause
     * GoogleVideo CDN `HTTP 403` cutoffs past 1 MiB.
     */
    suspend fun fetchFreshVisitorData(): String? {
        return runCatching {
            val fromSwJs = runCatching { fetchVisitorDataFromSwJs() }
                .onFailure {
                    if (it is CancellationException) throw it
                    Timber.tag(TAG).d(it, "sw.js_data fetch failed; falling back to visitor_id")
                }
                .getOrNull()
            val fresh = fromSwJs ?: run {
                val context = buildContext(YouTubeClientConfig.WEB_REMIX, includeVisitorData = false)
                val bodyJson = """{"context":${json.encodeToString(context)}}"""
                val bodyString = executePost("visitor_id", bodyJson, YouTubeClientConfig.WEB_REMIX, includeVisitorData = false)
                extractVisitorDataFromBody(bodyString)
            }
            if (fresh != null) {
                if (visitorData == null) {
                    visitorData = fresh
                }
                Timber.tag(TAG).d("Fetched fresh visitorData: %s", fresh.take(20))
            }
            fresh
        }.onFailure {
            if (it is CancellationException) throw it
        }.getOrNull()
    }

    /**
     * Calls the `player` endpoint to obtain playback metadata and streaming formats for [videoId].
     *
     * @param videoId Target YouTube video ID.
     * @param playlistId Optional playlist context ID.
     * @param clientConfig InnerTube client persona to emulate.
     * @param signatureTimestamp Timestamp used for signature deciphering verification.
     * @param webPlayerPot Proof of Origin token (PO Token) for integrity validation.
     * @return [Result] containing [PlayerResponse] on success.
     */
    suspend fun player(
        videoId: String,
        playlistId: String? = null,
        clientConfig: YouTubeClientConfig = YouTubeClientConfig.WEB_REMIX,
        signatureTimestamp: Int? = null,
        webPlayerPot: String? = null,
        visitorDataOverride: String? = null
    ): Result<PlayerResponse> = runCatching {
        val isNativeMobile = !clientConfig.usePlaybackContext && clientConfig.platform == "MOBILE"
        val context = buildContext(
            clientConfig = clientConfig,
            includeVisitorData = !isNativeMobile,
            visitorDataOverride = visitorDataOverride,
            includeClientScreen = true
        )
        val playbackContext = if (clientConfig.usePlaybackContext && signatureTimestamp != null) {
            PlayerRequestBody.PlaybackContext(
                contentPlaybackContext = PlayerRequestBody.PlaybackContext.ContentPlaybackContext(
                    signatureTimestamp = signatureTimestamp
                )
            )
        } else {
            null
        }

        val integrity = webPlayerPot?.let {
            PlayerRequestBody.ServiceIntegrityDimensions(poToken = it)
        }

        val body = PlayerRequestBody(
            context = context,
            videoId = videoId,
            playlistId = playlistId,
            playbackContext = playbackContext,
            serviceIntegrityDimensions = integrity
        )

        val bodyJson = json.encodeToString(body)
        val responseString = executePost(
            endpoint = "player",
            bodyJson = bodyJson,
            clientConfig = clientConfig,
            baseUrl = clientConfig.apiBaseUrl,
            includeVisitorData = !isNativeMobile,
            visitorDataOverride = visitorDataOverride
        )
        json.decodeFromString<PlayerResponse>(responseString)
    }.onFailure {
        if (it is CancellationException) throw it
    }

    private suspend fun executeSearchPost(
        query: String,
        params: String?,
        continuation: String?,
        visitorDataOverride: String?
    ): String {
        val context = buildContext(
            clientConfig = YouTubeClientConfig.WEB_REMIX,
            visitorDataOverride = visitorDataOverride,
            includeClientScreen = false
        )
        val body = SearchRequestBody(context = context, query = query, params = params, continuation = continuation)
        val bodyJson = json.encodeToString(body)
        return executePost(
            endpoint = "search",
            bodyJson = bodyJson,
            clientConfig = YouTubeClientConfig.WEB_REMIX,
            visitorDataOverride = visitorDataOverride
        )
    }

    /**
     * Executes a catalog search on InnerTube for [query].
     *
     * On an `HTTP 403` response, fetches a fresh `visitorData` token (via `sw.js_data` / `visitor_id`)
     * and retries once before surfacing the error.
     *
     * @param query Search query string.
     * @param params Optional filter params token.
     * @return [Result] containing [InnertubeSearchResult].
     */
    suspend fun search(
        query: String,
        params: String? = null,
        continuation: String? = null
    ): Result<InnertubeSearchResult> = runCatching {
        val initialVisitor = ensureVisitorData()
        val responseString = try {
            executeSearchPost(query, params, continuation, visitorDataOverride = initialVisitor)
        } catch (e: IOException) {
            if (e.message?.startsWith("HTTP 403 on search") == true) {
                val freshVisitor = fetchFreshVisitorData()
                if (freshVisitor != null && freshVisitor != initialVisitor) {
                    val retried = executeSearchPost(query, params, continuation, visitorDataOverride = freshVisitor)
                    visitorData = freshVisitor
                    retried
                } else {
                    throw e
                }
            } else {
                throw e
            }
        }
        val root = json.parseToJsonElement(responseString).jsonObject
        if (continuation != null) {
            ResponseParser.parseSearchContinuation(root, query)
        } else {
            ResponseParser.parseSearch(root, query)
        }
    }

    /**
     * Queries search autocompletion suggestions for partial [input].
     *
     * @param input Partial text string.
     * @return [Result] containing list of suggestion strings.
     */
    suspend fun searchSuggestions(input: String): Result<List<String>> = runCatching {
        val context = buildContext(YouTubeClientConfig.WEB_REMIX)
        val body = SearchSuggestionsRequestBody(context = context, input = input)
        val bodyJson = json.encodeToString(body)
        val responseString = executePost("music/get_search_suggestions", bodyJson, YouTubeClientConfig.WEB_REMIX)
        val root = json.parseToJsonElement(responseString).jsonObject

        val suggestions = mutableListOf<String>()
        val matches = Regex("\"query\"\\s*:\\s*\"([^\"]+)\"").findAll(responseString)
        for (m in matches) {
            suggestions.add(m.groupValues[1])
        }
        suggestions.distinct()
    }

    /**
     * Fetches browse sections for [browseId] (e.g., "FEmusic_home").
     *
     * @param browseId Browse identifier.
     * @param params Optional continuation or filter params.
     * @return [Result] containing list of [InnertubeSection].
     */
    suspend fun browse(
        browseId: String = "FEmusic_home",
        params: String? = null
    ): Result<List<InnertubeSection>> = runCatching {
        val context = buildContext(YouTubeClientConfig.WEB_REMIX)
        val body = BrowseRequestBody(context = context, browseId = browseId, params = params)
        val bodyJson = json.encodeToString(body)
        val responseString = executePost("browse", bodyJson, YouTubeClientConfig.WEB_REMIX)
        val root = json.parseToJsonElement(responseString).jsonObject
        ResponseParser.parseBrowseSections(root)
    }

    /**
     * Fetches album metadata and tracklist for [browseId].
     *
     * @param browseId Album browse identifier.
     * @return [Result] containing [InnertubeAlbum].
     */
    suspend fun album(browseId: String): Result<InnertubeAlbum> = runCatching {
        val context = buildContext(YouTubeClientConfig.WEB_REMIX)
        val body = BrowseRequestBody(context = context, browseId = browseId)
        val bodyJson = json.encodeToString(body)
        val responseString = executePost("browse", bodyJson, YouTubeClientConfig.WEB_REMIX)
        val root = json.parseToJsonElement(responseString).jsonObject
        ResponseParser.parseAlbumOrPlaylist(root)
            ?: throw IOException("Failed to parse album: $browseId")
    }

    /**
     * Fetches artist details, top tracks, and albums for [browseId].
     *
     * @param browseId Artist channel browse identifier.
     * @return [Result] containing [InnertubeArtist].
     */
    suspend fun artist(browseId: String): Result<InnertubeArtist> = runCatching {
        val context = buildContext(YouTubeClientConfig.WEB_REMIX)
        val body = BrowseRequestBody(context = context, browseId = browseId)
        val bodyJson = json.encodeToString(body)
        val responseString = executePost("browse", bodyJson, YouTubeClientConfig.WEB_REMIX)
        val root = json.parseToJsonElement(responseString).jsonObject
        ResponseParser.parseArtist(root, browseId)
    }

    /**
     * Fetches playlist tracks and metadata for [browseId].
     *
     * @param browseId Playlist browse identifier.
     * @return [Result] containing [InnertubePlaylist].
     */
    suspend fun playlist(browseId: String): Result<InnertubePlaylist> = runCatching {
        val context = buildContext(YouTubeClientConfig.WEB_REMIX)
        val body = BrowseRequestBody(context = context, browseId = browseId)
        val bodyJson = json.encodeToString(body)
        val responseString = executePost("browse", bodyJson, YouTubeClientConfig.WEB_REMIX)
        val root = json.parseToJsonElement(responseString).jsonObject
        val album = ResponseParser.parseAlbumOrPlaylist(root)
            ?: throw IOException("Failed to parse playlist: $browseId")
        InnertubePlaylist(
            id = album.id,
            title = album.title,
            author = album.artists.firstOrNull()?.name,
            trackCount = album.trackCount,
            thumbnail = album.thumbnail,
            songs = album.songs
        )
    }

    /**
     * Fetches the next queue / related song recommendations for [videoId].
     *
     * @param videoId Currently active song ID.
     * @param playlistId Optional playlist context ID.
     * @return [Result] containing list of recommended [InnertubeSong] items.
     */
    suspend fun next(
        videoId: String,
        playlistId: String? = null
    ): Result<List<InnertubeSong>> = runCatching {
        val context = buildContext(YouTubeClientConfig.WEB_REMIX)
        val effectivePlaylistId = playlistId ?: "RDAMVM$videoId"
        val body = NextRequestBody(context = context, videoId = videoId, playlistId = effectivePlaylistId)
        val bodyJson = json.encodeToString(body)
        val responseString = executePost("next", bodyJson, YouTubeClientConfig.WEB_REMIX)
        val root = json.parseToJsonElement(responseString).jsonObject
        ResponseParser.parseNextQueue(root)
    }

    /**
     * Fetches lyrics for the given [browseId].
     * Tries `ANDROID_MUSIC` first so YouTube Music returns time-synced `timedLyricsData`,
     * then falls back to `WEB_REMIX` for plain lyrics if needed.
     *
     * @param browseId Lyrics browse identifier (`MPLYt_...`).
     * @return [Result] containing [InnertubeLyrics].
     */
    suspend fun lyrics(browseId: String): Result<InnertubeLyrics> = runCatching {
        val androidLyrics = runCatching {
            val androidCfg = YouTubeClientConfig.ANDROID_MUSIC
            val context = buildContext(androidCfg, includeVisitorData = false)
            val body = BrowseRequestBody(context = context, browseId = browseId)
            val bodyJson = json.encodeToString(body)
            val responseString = executePost(
                endpoint = "browse",
                bodyJson = bodyJson,
                clientConfig = androidCfg,
                baseUrl = androidCfg.apiBaseUrl,
                includeVisitorData = false
            )
            val root = json.parseToJsonElement(responseString).jsonObject
            ResponseParser.parseLyrics(root)
        }.onFailure { e ->
            Timber.tag(TAG).d(e, "ANDROID_MUSIC lyrics fetch failed for %s; falling back to WEB_REMIX", browseId)
        }.getOrNull()

        if (androidLyrics != null && !androidLyrics.syncedLyrics.isNullOrEmpty()) {
            return@runCatching androidLyrics
        }

        val webLyrics = runCatching {
            val context = buildContext(YouTubeClientConfig.WEB_REMIX)
            val body = BrowseRequestBody(context = context, browseId = browseId)
            val bodyJson = json.encodeToString(body)
            val responseString = executePost("browse", bodyJson, YouTubeClientConfig.WEB_REMIX)
            val root = json.parseToJsonElement(responseString).jsonObject
            ResponseParser.parseLyrics(root)
        }.getOrNull()

        when {
            webLyrics != null && !webLyrics.syncedLyrics.isNullOrEmpty() -> webLyrics
            androidLyrics != null && !androidLyrics.plainLyrics.isNullOrBlank() -> androidLyrics
            webLyrics != null -> webLyrics
            else -> throw IOException("No lyrics found")
        }
    }

    /**
     * Resolves the real `MPLYt_...` lyrics browse ID from `/next` for a raw YouTube
     * [videoId] and fetches its plain lyrics via `browse`.
     */
    suspend fun lyricsForVideo(videoId: String): Result<InnertubeLyrics> = runCatching {
        val context = buildContext(YouTubeClientConfig.WEB_REMIX)
        val nextBody = NextRequestBody(context = context, videoId = videoId, playlistId = "RDAMVM$videoId")
        val nextResponse = executePost("next", json.encodeToString(nextBody), YouTubeClientConfig.WEB_REMIX)
        val nextRoot = json.parseToJsonElement(nextResponse).jsonObject
        val browseId = ResponseParser.parseLyricsBrowseId(nextRoot)
            ?: throw IOException("No lyrics tab found for videoId=$videoId")
        lyrics(browseId).getOrThrow()
    }

    /**
     * Fetches mood & moment filter chips from the home feed header.
     */
    suspend fun homeChips(): Result<List<InnertubeChip>> = runCatching {
        val context = buildContext(YouTubeClientConfig.WEB_REMIX)
        val body = BrowseRequestBody(context = context, browseId = "FEmusic_home")
        val bodyJson = json.encodeToString(body)
        val responseString = executePost("browse", bodyJson, YouTubeClientConfig.WEB_REMIX)
        val root = json.parseToJsonElement(responseString).jsonObject
        ResponseParser.parseHomeChips(root)
    }

    /**
     * Fetches both home browse sections and header mood chips in a single
     * `FEmusic_home` request to avoid duplicating the payload on cold start/refresh.
     */
    suspend fun homeWithChips(): Result<Pair<List<InnertubeSection>, List<InnertubeChip>>> = runCatching {
        val context = buildContext(YouTubeClientConfig.WEB_REMIX)
        val body = BrowseRequestBody(context = context, browseId = "FEmusic_home")
        val bodyJson = json.encodeToString(body)
        val responseString = executePost("browse", bodyJson, YouTubeClientConfig.WEB_REMIX)
        val root = json.parseToJsonElement(responseString).jsonObject
        ResponseParser.parseBrowseSections(root) to ResponseParser.parseHomeChips(root)
    }.onFailure {
        if (it is CancellationException) throw it
    }

    /**
     * Fetches moods and genres categories from FEmusic_moods_and_genres.
     */
    suspend fun moodsAndGenres(): Result<List<InnertubeMoodGenreItem>> = runCatching {
        val context = buildContext(YouTubeClientConfig.WEB_REMIX)
        val body = BrowseRequestBody(context = context, browseId = "FEmusic_moods_and_genres")
        val bodyJson = json.encodeToString(body)
        val responseString = executePost("browse", bodyJson, YouTubeClientConfig.WEB_REMIX)
        val root = json.parseToJsonElement(responseString).jsonObject
        ResponseParser.parseMoodAndGenres(root)
    }
}
