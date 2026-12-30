package com.openmusic.app.playback.stream

import com.openmusic.app.playback.cipher.CipherService
import com.openmusic.app.playback.cipher.PoTokenPair
import com.openmusic.innertube.client.InnerTubeClient
import com.openmusic.innertube.client.YouTubeClientConfig
import com.openmusic.innertube.model.PlayerResponse
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Request
import timber.log.Timber
import java.util.concurrent.TimeUnit

/**
 * OpenMusic StreamResolver.
 * Coordinates InnerTube player requests, format negotiation, cipher deobfuscation,
 * and n-parameter transformation across primary and fallback clients.
 */
class StreamResolver(
    private val innerTubeClient: InnerTubeClient,
    val cipherService: CipherService
) {
    companion object {
        private const val TAG = "OM-Stream"
        private const val DEFAULT_STREAM_TTL_SECONDS = 21600 // 6 hours
        private const val STREAM_CLIENT_FAILURE_TTL_MS = 5 * 60 * 1000L // 5 minutes
        private const val FREE_WINDOW_PROBE_OFFSET = 1_048_576L // 1 MiB GoogleVideo PoToken wall
        private const val FREE_WINDOW_PROBE_END = FREE_WINDOW_PROBE_OFFSET + 1023L
        private const val DEEP_WINDOW_PROBE_OFFSET = 1_572_864L // 1.5 MiB past marginal 1 MiB passes
        private const val DEEP_WINDOW_PROBE_END = DEEP_WINDOW_PROBE_OFFSET + 1023L
        private const val VISITOR_ROTATION_COOLDOWN_MS = 15_000L
    }

    private data class FailedClients(val clientNames: MutableSet<String>, var failedAtMs: Long)
    private val streamClientFailures = java.util.concurrent.ConcurrentHashMap<String, FailedClients>()
    private val visitorMutex = Mutex()

    @Volatile
    private var playbackVisitorData: String? = null

    @Volatile
    private var lastVisitorRotationMs: Long = 0L

    @Volatile
    private var preferredWorkingClient: String? = null

    private val probeHttpClient by lazy {
        innerTubeClient.okHttpClient.newBuilder()
            .callTimeout(6, TimeUnit.SECONDS)
            .build()
    }

    private val candidateClients = listOf(
        YouTubeClientConfig.VISIONOS,
        YouTubeClientConfig.VISIONOS_1_03,
        YouTubeClientConfig.VISIONOS_1_01,
        YouTubeClientConfig.WEB_REMIX,
        YouTubeClientConfig.ANDROID_VR,
        YouTubeClientConfig.WEB_CREATOR,
        YouTubeClientConfig.TVHTML5_SIMPLY
    )

    private fun clientKey(client: YouTubeClientConfig): String = "${client.clientName}:${client.clientVersion}"

    /**
     * Records [clientName] as failed for [videoId] with a 5-minute cooldown window,
     * deprioritizing it in subsequent candidate client resolution attempts.
     */
    fun markClientFailed(videoId: String, clientName: String) {
        if (preferredWorkingClient == clientName) {
            preferredWorkingClient = null
        }
        val now = System.currentTimeMillis()
        streamClientFailures.compute(videoId) { _, existing ->
            if (existing == null || now - existing.failedAtMs > STREAM_CLIENT_FAILURE_TTL_MS) {
                FailedClients(mutableSetOf(clientName), now)
            } else {
                existing.clientNames.add(clientName)
                existing
            }
        }
    }

    /**
     * Clears client failure records for [videoId], or for all tracks if [videoId] is null.
     */
    fun clearClientFailures(videoId: String? = null) {
        if (videoId != null) {
            streamClientFailures.remove(videoId)
        } else {
            streamClientFailures.clear()
        }
    }

    /**
     * Resolves a direct, playable audio stream URL for [videoId].
     *
     * Pipeline:
     * 1. Iterates through candidate clients in priority order (preferring last known working client, deprioritizing failed ones).
     * 2. Fetches STS / BotGuard PoTokens only for web/HTML5 clients that require them.
     * 3. Queries InnerTube `/player` and negotiates optimal audio stream (Opus/WebM preferred).
     * 4. Deobfuscates signature ciphers and applies n-parameter transformations when required.
     * 5. Probes candidate stream URLs with a 1 KB `GET` byte-range request carrying the client's headers so dead 403 CDN URLs fail over immediately before reaching ExoPlayer.
     * 6. Self-heals: if all clients fail, triggers a remote cipher refresh and retries once.
     */
    /**
     * Returns an isolated playback `visitorData` token (fetched from `/visitor_id`) so browse
     * and search traffic never poisons playback client sessions.
     */
    private suspend fun getOrFetchPlaybackVisitorData(): String? {
        playbackVisitorData?.let { return it }
        return visitorMutex.withLock {
            playbackVisitorData?.let { return@withLock it }
            val fresh = innerTubeClient.fetchFreshVisitorData()
            if (fresh != null) {
                playbackVisitorData = fresh
                Timber.tag(TAG).i("Initialized isolated playback visitorData: %s", fresh.take(20))
                fresh
            } else {
                innerTubeClient.visitorData
            }
        }
    }

    /**
     * Rotates the isolated playback `visitorData` token after CDN 403 or bot-check rejections.
     *
     * @param staleValue Token observed by the failing request. If another coroutine already
     * rotated to a newer token, adopts the newer value without issuing another network call.
     * @return The new non-stale `visitorData`, or `null` if rotation is on cooldown or failed.
     */
    suspend fun rotatePlaybackVisitorData(staleValue: String? = playbackVisitorData): String? {
        return visitorMutex.withLock {
            val current = playbackVisitorData
            if (current != null && staleValue != null && current != staleValue) {
                return@withLock current
            }
            val now = System.currentTimeMillis()
            if (current != null && now - lastVisitorRotationMs < VISITOR_ROTATION_COOLDOWN_MS) {
                Timber.tag(TAG).d("Skipping visitorData rotation (cooldown active)")
                return@withLock null
            }
            val fresh = innerTubeClient.fetchFreshVisitorData()
            if (fresh != null && fresh != current) {
                playbackVisitorData = fresh
                lastVisitorRotationMs = now
                clearClientFailures()
                preferredWorkingClient = null
                Timber.tag(TAG).i("Rotated playback visitorData: %s -> %s", current?.take(12), fresh.take(12))
                fresh
            } else {
                null
            }
        }
    }

    suspend fun resolveStream(
        videoId: String,
        playlistId: String? = null,
        isRetryAfterRefresh: Boolean = false,
        excludeFailed: Boolean = false,
        quality: com.openmusic.app.data.settings.DownloadQuality? = null,
        hasRotatedVisitor: Boolean = false
    ): StreamInfo =
        withContext(Dispatchers.IO) {
            Timber.tag(TAG).d(
                "Resolving stream for videoId=%s (isRetry=%b, excludeFailed=%b, rotatedVisitor=%b)",
                videoId,
                isRetryAfterRefresh,
                excludeFailed,
                hasRotatedVisitor
            )

            val sessionVisitorData = getOrFetchPlaybackVisitorData()

            val eligibleClients = candidateClients.filterNot {
                it.loginRequired && innerTubeClient.authCookie.isNullOrBlank()
            }

            // Prioritise: (0) non-failed & preferredWorkingClient, (1) non-failed, (2) previously failed
            val failedSet = streamClientFailures[videoId]?.let {
                if (System.currentTimeMillis() - it.failedAtMs < STREAM_CLIENT_FAILURE_TTL_MS) it.clientNames else null
            } ?: emptySet()

            fun isClientFailed(client: YouTubeClientConfig): Boolean {
                return clientKey(client) in failedSet || client.clientName in failedSet
            }

            val orderedClients = eligibleClients
                .let { list ->
                    if (excludeFailed) {
                        list.filterNot(::isClientFailed)
                    } else {
                        list
                    }
                }
                .sortedBy { client ->
                    when {
                        isClientFailed(client) -> 2
                        clientKey(client) == preferredWorkingClient -> 0
                        else -> 1
                    }
                }

            if (orderedClients.isEmpty()) {
                Timber.tag(TAG).w("No unfailed clients left for %s during retry", videoId)
                throw StreamResolutionException(
                    "No remaining unfailed clients for $videoId",
                    null
                )
            }

            var cachedSts: Int? = null
            var stsLoaded = false
            var lastError: Throwable? = null

            for (client in orderedClients) {
                ensureActive()
                val key = clientKey(client)
                try {
                    Timber.tag(TAG).d("Trying client: %s (previouslyFailed=%b)", key, isClientFailed(client))

                    val sts = if (client.usePlaybackContext) {
                        if (!stsLoaded) {
                            stsLoaded = true
                            cachedSts = try {
                                cipherService.getSignatureTimestamp()
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                Timber.tag(TAG).w(e, "Could not fetch STS from cipher")
                                null
                            }
                        }
                        cachedSts
                    } else {
                        null
                    }

                    // Generate BotGuard PoToken if required by this client
                    var poTokens: PoTokenPair? = null
                    if (client.useWebPoTokens) {
                        val session = sessionVisitorData
                        if (session != null) {
                            val decodedSession = decodePercentEncoded(session)
                            poTokens = cipherService.getPoTokens(videoId, decodedSession)
                        }
                    }

                    // Query InnerTube player endpoint
                    val responseResult = innerTubeClient.player(
                        videoId = videoId,
                        playlistId = playlistId,
                        clientConfig = client,
                        signatureTimestamp = sts,
                        webPlayerPot = poTokens?.playerRequestPoToken,
                        visitorDataOverride = sessionVisitorData
                    )

                    val playerResponse = responseResult.getOrElse { ex ->
                        lastError = ex
                        markClientFailed(videoId, key)
                        Timber.tag(TAG).w(ex, "Client %s request failed: %s", key, ex.message)
                        if (ex is java.net.UnknownHostException) {
                            Timber.tag("OM-Network").w("DNS resolution failed for client %s: %s", key, ex.message)
                        }
                        null
                    }

                    if (playerResponse == null) {
                        continue
                    }

                    if (!playerResponse.playabilityStatus.isOk) {
                        val reason = playerResponse.playabilityStatus.reason
                            ?: "Status: ${playerResponse.playabilityStatus.status}"
                        Timber.tag(TAG).w("Client %s failed playability: %s", key, reason)
                        if (!hasRotatedVisitor &&
                            (playerResponse.playabilityStatus.status == "LOGIN_REQUIRED" ||
                                reason.contains("not a bot", ignoreCase = true)) &&
                            client.clientName == YouTubeClientConfig.VISIONOS.clientName
                        ) {
                            val rotated = rotatePlaybackVisitorData(sessionVisitorData)
                            if (rotated != null) {
                                Timber.tag(TAG).i("Retrying %s immediately after rotating bot-flagged visitorData", videoId)
                                return@withContext resolveStream(
                                    videoId = videoId,
                                    playlistId = playlistId,
                                    isRetryAfterRefresh = isRetryAfterRefresh,
                                    excludeFailed = false,
                                    quality = quality,
                                    hasRotatedVisitor = true
                                )
                            }
                        }
                        markClientFailed(videoId, key)
                        lastError = PlayabilityException(reason, playerResponse.playabilityStatus.status)
                        continue
                    }

                    val streamInfo = extractAndTransformFormat(
                        playerResponse = playerResponse,
                        videoId = videoId,
                        client = client,
                        poTokens = poTokens,
                        quality = quality
                    )

                    if (streamInfo == null) {
                        markClientFailed(videoId, key)
                        Timber.tag(TAG).w("Client %s produced no playable audio formats", key)
                        continue
                    }

                    // Verify byte-range reachability (including past the 1 MiB PoToken gate)
                    // before handing URL to ExoPlayer so 403 URLs fail over cleanly here.
                    val probeStatus = verifyStreamReachable(streamInfo.streamUrl, client, streamInfo.contentLength)
                    if (probeStatus in listOf(401, 403, 404, 410)) {
                        Timber.tag(TAG).w(
                            "Client %s stream CDN rejected probe (HTTP %d), trying next client",
                            key,
                            probeStatus
                        )
                        if (!hasRotatedVisitor && probeStatus == 403 && client.clientName == YouTubeClientConfig.VISIONOS.clientName) {
                            val rotated = rotatePlaybackVisitorData(sessionVisitorData)
                            if (rotated != null) {
                                Timber.tag(TAG).i("Retrying %s immediately after rotating 403-flagged visitorData", videoId)
                                return@withContext resolveStream(
                                    videoId = videoId,
                                    playlistId = playlistId,
                                    isRetryAfterRefresh = isRetryAfterRefresh,
                                    excludeFailed = false,
                                    quality = quality,
                                    hasRotatedVisitor = true
                                )
                            }
                        }
                        markClientFailed(videoId, key)
                        lastError = IllegalStateException("HTTP $probeStatus from CDN ($key)")
                        continue
                    }

                    preferredWorkingClient = key
                    Timber.tag(TAG).i(
                        "Resolved stream successfully: client=%s, itag=%d, mime=%s, probe=%d",
                        key, streamInfo.itag, streamInfo.mimeType, probeStatus
                    )
                    return@withContext streamInfo
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    markClientFailed(videoId, key)
                    Timber.tag(TAG).w(e, "Error resolving with client %s", key)
                    lastError = e
                }
            }

            ensureActive()

            // If all clients failed and we haven't rotated visitorData yet, rotate and retry once.
            if (!hasRotatedVisitor) {
                val rotated = rotatePlaybackVisitorData(sessionVisitorData)
                if (rotated != null) {
                    Timber.tag(TAG).i("All clients failed for %s; retrying once with fresh visitorData", videoId)
                    return@withContext resolveStream(
                        videoId = videoId,
                        playlistId = playlistId,
                        isRetryAfterRefresh = isRetryAfterRefresh,
                        excludeFailed = false,
                        quality = quality,
                        hasRotatedVisitor = true
                    )
                }
            }

            // If all clients failed and we haven't retried yet, trigger cipher self-healing
            if (!isRetryAfterRefresh) {
                Timber.tag(TAG).w("All candidate clients failed for %s. Checking for remote cipher updates...", videoId)
                val refreshed = cipherService.refreshAfterStreamRejection()
                if (refreshed) {
                    clearClientFailures(videoId)
                    Timber.tag(TAG).i("Cipher table updated from remote repo. Retrying stream resolution for %s", videoId)
                    return@withContext resolveStream(
                        videoId = videoId,
                        playlistId = playlistId,
                        isRetryAfterRefresh = true,
                        excludeFailed = false,
                        quality = quality,
                        hasRotatedVisitor = hasRotatedVisitor
                    )
                }
            }

            throw StreamResolutionException(
                "Failed to resolve playable stream for $videoId across all clients",
                lastError
            )
        }

    private fun verifyStreamReachable(url: String, client: YouTubeClientConfig, contentLength: Long?): Int {
        val initialCode = probeRange(url, client, "bytes=0-65535")
        if (initialCode !in 200..299) {
            return initialCode
        }
        // Many rejected CDN URLs still serve the initial ~512 KB–1 MiB free window (or pass marginally at 1 MiB) before returning 403.
        val pastRange = when {
            contentLength == null || contentLength > DEEP_WINDOW_PROBE_OFFSET ->
                "bytes=$DEEP_WINDOW_PROBE_OFFSET-$DEEP_WINDOW_PROBE_END"
            contentLength > FREE_WINDOW_PROBE_OFFSET ->
                "bytes=$FREE_WINDOW_PROBE_OFFSET-$FREE_WINDOW_PROBE_END"
            else -> null
        }
        if (pastRange != null) {
            val pastWindowCode = probeRange(url, client, pastRange)
            if (pastWindowCode == 416 && contentLength == null) {
                return initialCode
            }
            if (pastWindowCode >= 0) {
                return pastWindowCode
            }
        }
        return initialCode
    }

    private fun probeRange(url: String, client: YouTubeClientConfig, rangeHeader: String): Int {
        return try {
            val builder = Request.Builder()
                .url(url)
                .get()
                .header("User-Agent", client.userAgent)
                .header("Range", rangeHeader)
            client.origin?.let { builder.header("Origin", it) }
            client.referer?.let { builder.header("Referer", it) }

            probeHttpClient.newCall(builder.build()).execute().use { response ->
                if (response.isSuccessful) {
                    // Read 1 byte to ensure connection/stream opens cleanly, then close.
                    response.body?.byteStream()?.use { it.read() }
                }
                response.code
            }
        } catch (e: Exception) {
            Timber.tag(TAG).w(e, "Stream probe error for client=%s range=%s (proceeding with ExoPlayer)", client.clientName, rangeHeader)
            -1
        }
    }

    private suspend fun extractAndTransformFormat(
        playerResponse: PlayerResponse,
        videoId: String,
        client: YouTubeClientConfig,
        poTokens: PoTokenPair?,
        quality: com.openmusic.app.data.settings.DownloadQuality? = null
    ): StreamInfo? {
        val streamingData = playerResponse.streamingData ?: return null

        // Select the best audio format within the requested quality tier.
        // Uncapped (streaming + High downloads) keeps the legacy behavior:
        // Opus-first, highest bitrate. Capped tiers take the best format at
        // or under the ceiling, falling back to the lowest available format
        // so a constrained tier always still yields a playable stream.
        val preferOpus = quality?.preferOpus ?: true
        val ceiling = quality?.maxBps
        val candidates = streamingData.adaptiveFormats.filter { it.isAudio }
            .ifEmpty { streamingData.formats }
        val inTier = if (ceiling == null) {
            candidates
        } else {
            candidates.filter { it.bitrate in 1..ceiling }
        }
        val pool = if (inTier.isNotEmpty()) {
            inTier.sortedWith(
                compareByDescending<PlayerResponse.StreamingData.Format> {
                    if (preferOpus && it.mimeType.contains("webm")) 1 else 0
                }.thenByDescending { it.bitrate }
            )
        } else {
            candidates.sortedBy { it.bitrate }
        }

        val selectedFormat = pool.firstOrNull() ?: return null

        // Resolve raw URL: direct vs cipher
        var url: String? = selectedFormat.url

        if (url == null && selectedFormat.resolvedCipherString != null) {
            url = cipherService.deobfuscateStreamUrl(selectedFormat.resolvedCipherString!!, videoId)
        }

        if (url == null) {
            Timber.tag(TAG).w("Could not obtain URL for format itag=%d", selectedFormat.itag)
            return null
        }

        // Apply web transformations for desktop/TV HTML5 clients
        if (clientNeedsTransform(client)) {
            if ("n=" in url) {
                url = cipherService.transformNParam(url)
            }

            if (client.useWebPoTokens && poTokens?.streamingDataPoToken != null) {
                val separator = if ("?" in url) "&" else "?"
                val encodedPot = java.net.URLEncoder.encode(poTokens.streamingDataPoToken, "UTF-8")
                url = "$url${separator}pot=$encodedPot"
            }
        }

        val ttl = streamingData.expiresInSeconds
            ?: deriveTtlFromUrl(url)
            ?: DEFAULT_STREAM_TTL_SECONDS

        return StreamInfo(
            videoId = videoId,
            streamUrl = url,
            itag = selectedFormat.itag,
            mimeType = selectedFormat.mimeType,
            bitrate = selectedFormat.bitrate,
            expiresInSeconds = ttl,
            clientUsed = client.clientName,
            userAgent = client.userAgent,
            origin = client.origin,
            referer = client.referer,
            contentLength = selectedFormat.contentLength,
            clientKey = clientKey(client)
        )
    }

    private fun clientNeedsTransform(client: YouTubeClientConfig): Boolean {
        return client.useWebPoTokens || client.useWebUrlTransforms
    }

    private fun decodePercentEncoded(value: String): String {
        if ('%' !in value) return value
        return Regex("%([0-9A-Fa-f]{2})").replace(value) { match ->
            match.groupValues[1].toInt(16).toChar().toString()
        }
    }

    private fun deriveTtlFromUrl(url: String): Int? {
        return try {
            val expireStr = Regex("[?&]expire=(\\d+)").find(url)?.groupValues?.get(1)
            val expireEpoch = expireStr?.toLongOrNull() ?: return null
            val nowEpoch = System.currentTimeMillis() / 1000
            val diff = (expireEpoch - nowEpoch).toInt()
            if (diff > 0) diff else null
        } catch (e: Exception) {
            null
        }
    }
}
