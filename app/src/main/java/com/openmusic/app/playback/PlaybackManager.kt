package com.openmusic.app.playback

import android.content.Context
import android.content.Intent
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.PowerManager
import kotlin.math.abs
import kotlin.math.roundToInt
import com.openmusic.app.data.settings.AppSettings
import com.openmusic.app.network.NetworkStateMonitor
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.openmusic.app.domain.model.*
import com.openmusic.app.data.settings.PlayerSettings
import com.openmusic.app.playback.service.OpenMusicPlaybackService
import com.openmusic.app.playback.service.computeCenterSquareCrop
import com.openmusic.app.playback.service.isLikelyNonSquareArtworkUrl
import com.openmusic.app.playback.stream.StreamErrorType
import com.openmusic.app.playback.stream.StreamInfo
import com.openmusic.app.playback.stream.StreamResolutionException
import com.openmusic.app.playback.stream.StreamResolver
import com.openmusic.app.playback.stream.YouTubeChunkedDataSource
import com.openmusic.app.repository.MusicRepository
import com.openmusic.innertube.client.YouTubeClientConfig
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import okhttp3.OkHttpClient
import timber.log.Timber
import java.util.concurrent.ConcurrentHashMap

/**
 * Central playback controller for OpenMusic.
 *
 * Implements professional streaming queue architectures:
 * - **Non-Destructive History**: Visited tracks are preserved in queue history, allowing backwards navigation.
 * - **Bidirectional Shuffled Playback**: Remembers playback history stack and cycles cleanly through unplayed indices without repeat.
 * - **Source-Aware Queue Management**: Distinguishes between fixed collections (Albums/Playlists) and infinite radio streams.
 * - **Zero-Latency In-Memory Stream Cache**: Pre-resolves upcoming track CDN URLs in the background for instant track transitions.
 * - **Self-Healing Failover**: Automatically skips unplayable or Geo-restricted tracks up to a threshold instead of dying.
 * - **Controlled Continuous Autoplay**: Batches initial radio recommendations (~10 songs) and fetches small novel chunks (6 songs) when running low.
 * - **ExoPlayer Audio Attributes & Wake Locks**: Battery-optimized foreground playback with noisy audio handling.
 */
class PlaybackManager(
    private val context: Context,
    private val streamResolver: StreamResolver,
    private val okHttpClient: OkHttpClient,
    private val musicRepository: MusicRepository,
    private val offlineDownloadManager: com.openmusic.app.data.download.OfflineDownloadManager? = null
) {
    companion object {
        private const val TAG = "OM-Playback"

        /** Maximum number of self-healing retries for a single song on 403 / cipher rejection. */
        private const val MAX_RETRY_ATTEMPTS = 1

        /** Maximum consecutive track failures before halting auto-advance to prevent infinite loop. */
        private const val MAX_CONSECUTIVE_ERRORS = 2

        /** Safety timeout for the transition WakeLock/WifiLock held between songs. */
        private const val TRANSITION_WAKE_LOCK_TIMEOUT_MS = 60_000L

        /** Backoff before retrying a transient network IO drop (e.g. radio wake / handoff). */
        private const val NETWORK_RETRY_BACKOFF_MS = 1_200L

        /** Number of related tracks to fetch at a time for upcoming autoplay buffer. */
        private const val AUTOPLAY_CHUNK_SIZE = 6

        /** Initial recommended queue size when initiating playback from Search or Home. */
        private const val INITIAL_RECOMMENDED_BATCH = 10

        /** Threshold of remaining upcoming tracks before prefetching the next small batch. */
        private const val PREFETCH_THRESHOLD = 2

        /** Max number of already-played songs retained before the active track in Radio queues. */
        private const val MAX_PLAYED_QUEUE_HISTORY = 20

        /** Natural silence between tracks when Gapless Playback is turned off. */
        private const val NON_GAPLESS_GAP_MS = 1_200L
    }

    /**
     * Identifies the genesis of the active queue to determine whether foreign tracks
     * should be injected (RADIO) or preserved strictly until playback completion (COLLECTION).
     */
    private enum class QueueSource {
        RADIO,
        COLLECTION
    }

    private data class CachedStream(
        val streamInfo: StreamInfo,
        val cachedAtMs: Long
    ) {
        fun isValid(): Boolean {
            val ttlMs = (streamInfo.expiresInSeconds - 120).coerceAtLeast(60) * 1000L
            return System.currentTimeMillis() < cachedAtMs + ttlMs
        }
    }

    private data class StreamHttpHeaders(
        val userAgent: String,
        val origin: String? = null,
        val referer: String? = null
    )

    private var queueSource: QueueSource = QueueSource.RADIO
    private val playbackHistory = ArrayDeque<Int>()
    private val unplayedShuffledIndices = mutableListOf<Int>()
    private val streamCache = ConcurrentHashMap<String, CachedStream>()
    private val squareArtworkCache = object : LinkedHashMap<String, ByteArray>(12, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ByteArray>?): Boolean =
            size > 12
    }
    private val activeStreamHeaders = ConcurrentHashMap<String, StreamHttpHeaders>()
    private var consecutiveErrors = 0
    private var lastResolvedClient: String? = null
    private var retryAttempts = 0

    private val coroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val _playbackStatus = MutableStateFlow(PlaybackStatus())
    val playbackStatus: StateFlow<PlaybackStatus> = _playbackStatus.asStateFlow()

    private var positionJob: Job? = null
    private var prefetchJob: Job? = null
    private var prepareJob: Job? = null
    private var preResolveJob: Job? = null
    private var preResolvingSongId: String? = null
    private var sleepTimerJob: Job? = null
    private var isFetchingAutoplay = false

    @Volatile
    var isTransitioning: Boolean = false
        private set

    private var transitionLockTimeoutJob: Job? = null
    private val wakeLockLock = Any()
    private val transitionWakeLock: PowerManager.WakeLock? by lazy {
        runCatching {
            val pm = context.applicationContext.getSystemService(Context.POWER_SERVICE) as PowerManager
            pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "OpenMusic:TrackTransition").apply {
                setReferenceCounted(false)
            }
        }.getOrNull()
    }
    private val transitionWifiLock: WifiManager.WifiLock? by lazy {
        runCatching {
            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                WifiManager.WIFI_MODE_FULL_LOW_LATENCY
            } else {
                @Suppress("DEPRECATION")
                WifiManager.WIFI_MODE_FULL_HIGH_PERF
            }
            wm.createWifiLock(mode, "OpenMusic:TrackTransitionWifi").apply {
                setReferenceCounted(false)
            }
        }.getOrNull()
    }

    /** Returns true while audio is actively playing, buffering, or resolving the next track. */
    fun isPlaybackActiveOrTransitioning(): Boolean {
        val status = _playbackStatus.value
        return status.isPlaying || status.playerState == PlayerState.BUFFERING || isTransitioning
    }

    private fun acquireTransitionWakeLocks() {
        isTransitioning = true
        synchronized(wakeLockLock) {
            runCatching {
                transitionWakeLock?.let { if (!it.isHeld) it.acquire(TRANSITION_WAKE_LOCK_TIMEOUT_MS) }
            }
            if (NetworkStateMonitor.isWifiConnected(context)) {
                runCatching {
                    transitionWifiLock?.let { if (!it.isHeld) it.acquire() }
                }
            }
            transitionLockTimeoutJob?.cancel()
            transitionLockTimeoutJob = coroutineScope.launch {
                delay(TRANSITION_WAKE_LOCK_TIMEOUT_MS)
                Timber.tag(TAG).w("Transition wake locks reached %dms safety timeout; releasing", TRANSITION_WAKE_LOCK_TIMEOUT_MS)
                releaseTransitionWakeLocks()
            }
        }
    }

    private fun releaseTransitionWakeLocks() {
        isTransitioning = false
        synchronized(wakeLockLock) {
            transitionLockTimeoutJob?.cancel()
            transitionLockTimeoutJob = null
            runCatching { transitionWakeLock?.let { if (it.isHeld) it.release() } }
            runCatching { transitionWifiLock?.let { if (it.isHeld) it.release() } }
        }
    }

    private val _sleepTimerEndsAtMs = MutableStateFlow<Long?>(null)

    /** Epoch millis when the sleep timer fires, or `null` when inactive. */
    val sleepTimerEndsAtMs: StateFlow<Long?> = _sleepTimerEndsAtMs.asStateFlow()

    private var equalizer: Equalizer? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var attachedAudioSessionId: Int = C.AUDIO_SESSION_ID_UNSET

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    private val monoAudioProcessor = MonoAudioProcessor(enabled = AppSettings.isMonoAudioEnabled(context))

    @Volatile
    private var crossfadeSeconds: Int = AppSettings.crossfadeSecondsSnapshot(context)

    @Volatile
    private var automixEnabled: Boolean = AppSettings.isAutomixEnabled(context)

    @Volatile
    private var gaplessEnabled: Boolean = AppSettings.isGaplessEnabled(context)

    private var trackGapJob: Job? = null

    private val _unplayableSongIds = ConcurrentHashMap.newKeySet<String>()
    val unplayableSongIds: Set<String> get() = _unplayableSongIds

    init {
        // Restore persisted playback modes and speed from player settings.
        if (PlayerSettings.isRememberModes(context)) {
            val restoredRepeat = runCatching {
                RepeatMode.valueOf(PlayerSettings.persistedRepeatMode(context) ?: "OFF")
            }.getOrDefault(RepeatMode.OFF)
            _playbackStatus.update {
                it.copy(
                    repeatMode = restoredRepeat,
                    shuffleEnabled = PlayerSettings.persistedShuffle(context)
                )
            }
        }
    }

    private var _exoPlayer: ExoPlayer? = null
    val exoPlayer: ExoPlayer
        @Synchronized get() {
            var player = _exoPlayer
            if (player == null) {
                player = createExoPlayer()
                _exoPlayer = player
            }
            return player
        }

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    private fun createExoPlayer(): ExoPlayer {
        val httpDataSourceFactory = OkHttpDataSource.Factory(okHttpClient)
        val resolvingDataSourceFactory = ResolvingDataSource.Factory(httpDataSourceFactory) { dataSpec ->
            val headers = activeStreamHeaders[dataSpec.uri.toString()]
            if (headers != null) {
                val requestHeaders = buildMap {
                    putAll(dataSpec.httpRequestHeaders)
                    if (headers.userAgent.isNotBlank()) {
                        put("User-Agent", headers.userAgent)
                    }
                    headers.origin?.let { put("Origin", it) }
                    headers.referer?.let { put("Referer", it) }
                }
                dataSpec.withRequestHeaders(requestHeaders)
            } else {
                dataSpec
            }
        }
        val chunkedDataSourceFactory = YouTubeChunkedDataSource.Factory(resolvingDataSourceFactory)

        val dataSourceFactory = DefaultDataSource.Factory(context, chunkedDataSourceFactory)
        val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory)

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val renderersFactory = object : DefaultRenderersFactory(context) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(arrayOf(monoAudioProcessor))
                    .build()
            }
        }

        return ExoPlayer.Builder(context, renderersFactory)
            .setMediaSourceFactory(mediaSourceFactory)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setPauseAtEndOfMediaItems(!AppSettings.isGaplessEnabled(context))
            .build().apply {
                addListener(PlayerEventListener())
                setPlaybackSpeed(PlayerSettings.persistedSpeed(context))
                repeatMode = if (_playbackStatus.value.repeatMode == RepeatMode.ONE) {
                    Player.REPEAT_MODE_ONE
                } else {
                    Player.REPEAT_MODE_OFF
                }
            }
    }

    private inner class PlayerEventListener : Player.Listener {
        override fun onPlaybackStateChanged(state: Int) {
            when (state) {
                Player.STATE_IDLE -> {
                    _playbackStatus.update {
                        it.copy(
                            playerState = PlayerState.IDLE,
                            totalDurationMs = exoPlayer.duration.coerceAtLeast(0L),
                            currentPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                        )
                    }
                }
                Player.STATE_BUFFERING -> {
                    _playbackStatus.update {
                        it.copy(
                            playerState = PlayerState.BUFFERING,
                            totalDurationMs = exoPlayer.duration.coerceAtLeast(0L),
                            currentPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                        )
                    }
                }
                Player.STATE_READY -> {
                    consecutiveErrors = 0
                    retryAttempts = 0
                    releaseTransitionWakeLocks()
                    applyAudioEffects()
                    _playbackStatus.update {
                        it.copy(
                            playerState = PlayerState.READY,
                            totalDurationMs = exoPlayer.duration.coerceAtLeast(0L),
                            currentPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L),
                            errorMessage = null
                        )
                    }
                }
                Player.STATE_ENDED -> {
                    Timber.tag(TAG).d("ExoPlayer STATE_ENDED: triggering next song or loop handler")
                    acquireTransitionWakeLocks()
                    onSongEnded()
                }
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _playbackStatus.update { it.copy(isPlaying = isPlaying) }
            if (isPlaying) {
                startPositionTracker()
            } else {
                stopPositionTracker()
                // Release transition locks if paused externally (lock screen, notification,
                // headphone unplug) when no track transition or autoplay fetch is in flight.
                if (exoPlayer.playbackState != Player.STATE_ENDED &&
                    !isFetchingAutoplay &&
                    prepareJob?.isActive != true
                ) {
                    releaseTransitionWakeLocks()
                }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            Timber.tag(TAG).e(error, "ExoPlayer error: %s (errorCode=%d)", error.message, error.errorCode)

            val currentSong = _playbackStatus.value.currentSong
            val causeChain = generateSequence<Throwable>(error) { it.cause }
            val isHttpRejection = causeChain.any {
                it is androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException &&
                    it.responseCode in setOf(401, 403, 404, 410)
            } || error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS

            val isTransientNetworkError = error.errorCode in setOf(
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
                PlaybackException.ERROR_CODE_IO_UNSPECIFIED
            ) || causeChain.any {
                it is java.net.SocketTimeoutException ||
                    it is java.net.UnknownHostException ||
                    it is java.net.ConnectException ||
                    it is javax.net.ssl.SSLException
            }

            if ((isHttpRejection || isTransientNetworkError) && currentSong != null && retryAttempts < MAX_RETRY_ATTEMPTS) {
                retryAttempts++
                acquireTransitionWakeLocks()
                Timber.tag(TAG).w(
                    "Playback %s error for %s. Attempting self-healing recovery (attempt %d)...",
                    if (isHttpRejection) "HTTP rejection" else "transient network",
                    currentSong.title,
                    retryAttempts
                )
                coroutineScope.launch {
                    try {
                        if (!isHttpRejection) {
                            delay(NETWORK_RETRY_BACKOFF_MS)
                            prepareAndPlay(currentSong, isRetry = true, excludeFailed = false)
                            return@launch
                        }
                        streamCache.remove(currentSong.id)
                        val rotated = streamResolver.rotatePlaybackVisitorData()
                        if (rotated != null) {
                            // Fresh visitorData session invalidates prior URLs and client cooldowns.
                            streamCache.clear()
                            streamResolver.clearClientFailures(currentSong.id)
                            Timber.tag(TAG).i("Rotated playback visitorData after HTTP rejection; retrying %s with all clients", currentSong.title)
                            prepareAndPlay(currentSong, isRetry = true, excludeFailed = false)
                        } else {
                            lastResolvedClient?.let { client ->
                                streamResolver.markClientFailed(currentSong.id, client)
                                // Purge pre-fetched cache entries built from the rejected client
                                // so failover tracks do not hit the same CDN 403 immediately.
                                streamCache.entries.removeIf { it.value.streamInfo.clientKey == client }
                            }
                            streamResolver.cipherService.refreshAfterStreamRejection()
                            prepareAndPlay(currentSong, isRetry = true, excludeFailed = true)
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Timber.tag(TAG).e(e, "Self-healing retry failed for %s", currentSong.title)
                        handleErrorFailoverOrStop(error.localizedMessage ?: "Playback error")
                    }
                }
                return
            }

            handleErrorFailoverOrStop(error.localizedMessage ?: "Playback error")
        }
    }

    private fun effectiveFadeHalfMs(): Long {
        return when {
            crossfadeSeconds > 0 -> (crossfadeSeconds * 500L).coerceAtLeast(250L)
            automixEnabled && _playbackStatus.value.queue.size > 1 -> 1500L
            else -> 0L
        }
    }

    private fun startPositionTracker() {
        positionJob?.cancel()
        positionJob = coroutineScope.launch {
            while (isActive) {
                val player = exoPlayer
                val positionMs = player.currentPosition.coerceAtLeast(0L)
                val durationMs = player.duration.coerceAtLeast(0L)

                val fadeHalfMs = effectiveFadeHalfMs()
                val targetVolume = if (fadeHalfMs > 0L && durationMs > fadeHalfMs * 3L) {
                    val remainingMs = (durationMs - positionMs).coerceAtLeast(0L)
                    when {
                        positionMs < fadeHalfMs -> (positionMs / fadeHalfMs.toFloat()).coerceIn(0.05f, 1f)
                        remainingMs < fadeHalfMs -> (remainingMs / fadeHalfMs.toFloat()).coerceIn(0.05f, 1f)
                        else -> 1f
                    }
                } else {
                    1f
                }
                if (abs(player.volume - targetVolume) > 0.01f) {
                    player.volume = targetVolume
                }

                _playbackStatus.update {
                    it.copy(
                        currentPositionMs = positionMs,
                        totalDurationMs = durationMs
                    )
                }
                delay(if (fadeHalfMs > 0L) 250L else 500L)
            }
        }
    }

    private fun stopPositionTracker() {
        positionJob?.cancel()
        positionJob = null
        // Never leave volume faded down when paused/stopped mid-transition.
        if (_exoPlayer != null && abs(_exoPlayer!!.volume - 1f) > 0.01f) {
            _exoPlayer?.volume = 1f
        }
    }

    /**
     * Appends a small chunk of novel related tracks to the end of [currentQueue].
     * Guarantees strict deduplication against existing tracks without inflating the
     * queue with duplicate copies when candidates are already present.
     */
    private fun appendRelatedTracks(
        currentQueue: List<Song>,
        relatedSongs: List<Song>,
        limit: Int = AUTOPLAY_CHUNK_SIZE
    ): List<Song> = appendNovelRelatedTracks(currentQueue, relatedSongs, limit)

    private fun shiftIndexTracking(droppedCount: Int) {
        if (droppedCount <= 0) return
        val shiftedHistory = playbackHistory
            .map { it - droppedCount }
            .filter { it >= 0 }
        playbackHistory.clear()
        playbackHistory.addAll(shiftedHistory)

        val shiftedShuffle = unplayedShuffledIndices
            .map { it - droppedCount }
            .filter { it >= 0 }
        unplayedShuffledIndices.clear()
        unplayedShuffledIndices.addAll(shiftedShuffle)
    }

    /**
     * Pre-fetches a small batch of related tracks in the background following [song]
     * if the upcoming queue is low (<= PREFETCH_THRESHOLD).
     */
    private fun filterAllowedSongs(songs: List<Song>): List<Song> {
        val allowExplicit = AppSettings.isAllowExplicitEnabled(context)
        val hideUnplayable = AppSettings.isHideUnplayableEnabled(context)
        return songs.filter { song ->
            (allowExplicit || !AppSettings.isSongExplicit(song)) &&
                (!hideUnplayable || song.id !in _unplayableSongIds)
        }
    }

    private fun prefetchRelatedSongs(song: Song, limit: Int = AUTOPLAY_CHUNK_SIZE) {
        if (queueSource == QueueSource.COLLECTION) return

        prefetchJob?.cancel()
        prefetchJob = coroutineScope.launch(Dispatchers.IO) {
            try {
                val related = musicRepository.getRelatedSongs(song.id).getOrNull() ?: return@launch
                val filtered = filterAllowedSongs(related.filter { it.id != song.id })
                if (filtered.isNotEmpty()) {
                    withContext(Dispatchers.Main) {
                        var droppedFromTrim = 0
                        _playbackStatus.update { current ->
                            droppedFromTrim = 0
                            val upcomingCount = current.queue.size - 1 - current.queueIndex
                            if (current.currentSong?.id == song.id &&
                                current.repeatMode != RepeatMode.ONE &&
                                upcomingCount <= PREFETCH_THRESHOLD
                            ) {
                                val appended = appendRelatedTracks(current.queue, filtered, limit)
                                if (appended.size == current.queue.size) {
                                    current
                                } else {
                                    val trimmed = trimPlayedQueuePrefix(
                                        queue = appended,
                                        queueIndex = current.queueIndex,
                                        maxHistoryBeforeCurrent = MAX_PLAYED_QUEUE_HISTORY
                                    )
                                    droppedFromTrim = trimmed.droppedCount
                                    Timber.tag(TAG).d(
                                        "Prefetched %d related tracks (dropped %d old). Total queue: %d",
                                        appended.size - current.queue.size,
                                        trimmed.droppedCount,
                                        trimmed.queue.size
                                    )
                                    current.copy(queue = trimmed.queue, queueIndex = trimmed.queueIndex)
                                }
                            } else current
                        }
                        shiftIndexTracking(droppedFromTrim)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.tag(TAG).w(e, "Background prefetch of related tracks failed: %s", e.message)
            }
        }
    }

    /**
     * Pre-resolves the direct stream audio URL of the upcoming track into [streamCache]
     * so track transitions happen with zero latency.
     */
    private fun preResolveNextStream(nextSong: Song) {
        val cached = streamCache[nextSong.id]
        if (cached != null && cached.isValid()) return
        if (preResolveJob?.isActive == true && preResolvingSongId == nextSong.id) return
        if (prepareJob?.isActive == true && _playbackStatus.value.currentSong?.id == nextSong.id) return

        preResolveJob?.cancel()
        preResolvingSongId = nextSong.id
        preResolveJob = coroutineScope.launch(Dispatchers.IO) {
            try {
                val ceiling = AppSettings.effectiveStreamQualityCeiling(
                    context,
                    NetworkStateMonitor.isMeteredConnection(context),
                    NetworkStateMonitor.downstreamBandwidthKbps(context)
                )
                val streamInfo = streamResolver.resolveStream(nextSong.id, quality = ceiling)
                ensureActive()
                streamCache[nextSong.id] = CachedStream(streamInfo, System.currentTimeMillis())
                Timber.tag(TAG).d("Pre-resolved audio stream for next track: %s (%s)", nextSong.title, streamInfo.clientUsed)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.tag(TAG).w(e, "Pre-resolving audio stream failed for next track: %s", nextSong.title)
            } finally {
                if (preResolvingSongId == nextSong.id) {
                    preResolvingSongId = null
                }
            }
        }
    }

    /**
     * Determines the immediate upcoming track and initiates background pre-resolution
     * and radio prefetching when buffer is low.
     */
    private fun triggerUpcomingPreFetch(
        currentIndex: Int,
        allowRadioPrefetch: Boolean = true
    ) {
        val current = _playbackStatus.value
        val immediateNextIdx = if (current.shuffleEnabled) {
            unplayedShuffledIndices.firstOrNull()
        } else {
            if (currentIndex + 1 in current.queue.indices) currentIndex + 1 else null
        }

        if (immediateNextIdx != null && immediateNextIdx in current.queue.indices) {
            val nextSong = current.queue[immediateNextIdx]
            if (offlineDownloadManager?.getPlayableLocalFile(nextSong.id) == null) {
                preResolveNextStream(nextSong)
            }
        }

        if (allowRadioPrefetch &&
            !AppSettings.isOfflineModeEnabled(context) &&
            queueSource == QueueSource.RADIO &&
            current.repeatMode == RepeatMode.OFF
        ) {
            val upcomingCount = current.queue.size - 1 - currentIndex
            if (upcomingCount <= PREFETCH_THRESHOLD && PlayerSettings.isAutoplayEnabled(context)) {
                val anchorSong = current.queue.getOrNull(currentIndex) ?: current.currentSong
                if (anchorSong != null) {
                    prefetchRelatedSongs(anchorSong, limit = AUTOPLAY_CHUNK_SIZE)
                }
            }
        }
    }

    /**
     * Fetches a small batch of related tracks when the playback queue runs out,
     * maintaining continuous playback without dropping any previous queue history.
     */
    private fun fetchAndPlayRelated(currentSong: Song) {
        if (AppSettings.isOfflineModeEnabled(context)) {
            _playbackStatus.update { it.copy(playerState = PlayerState.ENDED, isPlaying = false) }
            return
        }
        if (isFetchingAutoplay) return
        isFetchingAutoplay = true
        acquireTransitionWakeLocks()

        coroutineScope.launch {
            var handoffToPrepare = false
            try {
                Timber.tag(TAG).d("Fetching related tracks for continuous autoplay following: %s", currentSong.id)
                val relatedResult = musicRepository.getRelatedSongs(currentSong.id)
                val relatedSongs = filterAllowedSongs(
                    relatedResult.getOrNull()?.filter { it.id != currentSong.id } ?: emptyList()
                )

                if (relatedSongs.isNotEmpty()) {
                    val currentQueue = _playbackStatus.value.queue
                    val appendedQueue = appendRelatedTracks(currentQueue, relatedSongs, AUTOPLAY_CHUNK_SIZE)
                    if (appendedQueue.size > currentQueue.size) {
                        val trimmed = trimPlayedQueuePrefix(
                            queue = appendedQueue,
                            queueIndex = currentQueue.size.coerceAtMost(appendedQueue.lastIndex),
                            maxHistoryBeforeCurrent = MAX_PLAYED_QUEUE_HISTORY
                        )
                        shiftIndexTracking(trimmed.droppedCount)
                        val nextTrackIndex = trimmed.queueIndex
                        val nextTrack = trimmed.queue[nextTrackIndex]

                        _playbackStatus.update {
                            it.copy(
                                queue = trimmed.queue,
                                queueIndex = nextTrackIndex,
                                currentSong = nextTrack
                            )
                        }
                        handoffToPrepare = true
                        prepareAndPlay(nextTrack)
                        triggerUpcomingPreFetch(nextTrackIndex)
                    } else if (currentQueue.isNotEmpty()) {
                        val firstSong = currentQueue[0]
                        _playbackStatus.update { it.copy(queueIndex = 0, currentSong = firstSong) }
                        handoffToPrepare = true
                        prepareAndPlay(firstSong)
                        triggerUpcomingPreFetch(0)
                    }
                } else {
                    if (_playbackStatus.value.queue.isNotEmpty()) {
                        val firstSong = _playbackStatus.value.queue[0]
                        _playbackStatus.update { it.copy(queueIndex = 0, currentSong = firstSong) }
                        handoffToPrepare = true
                        prepareAndPlay(firstSong)
                        triggerUpcomingPreFetch(0)
                    } else {
                        _playbackStatus.update { it.copy(playerState = PlayerState.ENDED, isPlaying = false) }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.tag(TAG).e(e, "Error fetching related songs for autoplay")
                _playbackStatus.update { it.copy(playerState = PlayerState.ENDED, isPlaying = false) }
            } finally {
                isFetchingAutoplay = false
                if (!handoffToPrepare) {
                    releaseTransitionWakeLocks()
                }
            }
        }
    }

    /**
     * Plays a single [song] starting a fresh continuous radio playback session.
     * Automatically pre-fetches an initial recommended batch of ~10 tracks for continuous play.
     */
    fun playSong(song: Song, sourceLabel: String? = null) {
        val cleanSource = sourceLabel?.trim()?.takeIf { it.isNotEmpty() }
        consecutiveErrors = 0
        retryAttempts = 0
        queueSource = QueueSource.RADIO
        playbackHistory.clear()
        unplayedShuffledIndices.clear()

        val current = _playbackStatus.value
        if (current.currentSong?.id == song.id) {
            if (cleanSource != null && current.playbackSource != cleanSource) {
                _playbackStatus.update { it.copy(playbackSource = cleanSource) }
            }
            if (prepareJob?.isActive == true && current.errorMessage == null) {
                return
            }
            if (!exoPlayer.isPlaying) {
                if (exoPlayer.playbackState == Player.STATE_IDLE || exoPlayer.playerError != null || current.errorMessage != null) {
                    _playbackStatus.update { it.copy(errorMessage = null) }
                    prepareAndPlay(song)
                } else {
                    exoPlayer.play()
                }
            }
            return
        }

        _playbackStatus.update {
            it.copy(
                queue = listOf(song),
                queueIndex = 0,
                currentSong = song,
                errorMessage = null,
                playbackSource = cleanSource
            )
        }
        prepareAndPlay(song)
        prefetchRelatedSongs(song, limit = INITIAL_RECOMMENDED_BATCH)
    }

    /**
     * Plays a song at [index] within the existing playback queue.
     * Never drops past songs.
     */
    fun playQueueIndex(index: Int) {
        consecutiveErrors = 0
        retryAttempts = 0
        val current = _playbackStatus.value
        if (index !in current.queue.indices) return
        val targetSong = current.queue[index]

        if (index == current.queueIndex && current.currentSong?.id == targetSong.id) {
            if (prepareJob?.isActive == true && current.errorMessage == null) {
                return
            }
            if (!exoPlayer.isPlaying) {
                if (exoPlayer.playbackState == Player.STATE_IDLE || exoPlayer.playerError != null || current.errorMessage != null) {
                    _playbackStatus.update { it.copy(errorMessage = null) }
                    prepareAndPlay(targetSong)
                } else {
                    exoPlayer.play()
                }
            }
            return
        }

        if (current.queueIndex in current.queue.indices) {
            playbackHistory.addLast(current.queueIndex)
            if (playbackHistory.size > 50) {
                playbackHistory.removeFirst()
            }
        }

        unplayedShuffledIndices.remove(index)

        _playbackStatus.update {
            it.copy(
                queueIndex = index,
                currentSong = targetSong,
                errorMessage = null
            )
        }
        prepareAndPlay(targetSong)
        // Don't immediately expand the queue right under the user's finger when they
        // manually tap a track near the end; autoplay still fetches seamlessly when
        // the track finishes or when advancing with Next.
        triggerUpcomingPreFetch(index, allowRadioPrefetch = false)
    }

    /**
     * Replaces the current queue with [songs] (e.g. Album or Playlist) and begins playback at [startIndex].
     * Does NOT inject unrelated tracks while playing through the collection.
     */
    fun playQueue(songs: List<Song>, startIndex: Int = 0, sourceLabel: String? = null) {
        if (songs.isEmpty()) return
        val cleanSource = sourceLabel?.trim()?.takeIf { it.isNotEmpty() }
        consecutiveErrors = 0
        retryAttempts = 0
        queueSource = QueueSource.COLLECTION
        playbackHistory.clear()
        unplayedShuffledIndices.clear()

        val clampedIndex = startIndex.coerceIn(0, songs.lastIndex)
        val selectedSong = songs[clampedIndex]

        _playbackStatus.update {
            it.copy(
                queue = songs,
                queueIndex = clampedIndex,
                currentSong = selectedSong,
                errorMessage = null,
                playbackSource = cleanSource
            )
        }

        if (_playbackStatus.value.shuffleEnabled) {
            val remaining = songs.indices.filter { it != clampedIndex }.shuffled()
            unplayedShuffledIndices.addAll(remaining)
        }

        prepareAndPlay(selectedSong)
        triggerUpcomingPreFetch(clampedIndex)
    }

    /**
     * Inserts [song] immediately after the currently playing song in the queue.
     */
    fun playNext(song: Song) {
        val current = _playbackStatus.value
        val list = current.queue.toMutableList()
        val insertIndex = (current.queueIndex + 1).coerceAtMost(list.size)
        list.add(insertIndex, song)
        _playbackStatus.update { it.copy(queue = list) }
        preResolveNextStream(song)
    }

    /**
     * Appends [song] to the end of the current playback queue.
     */
    fun addToQueue(song: Song) {
        val current = _playbackStatus.value
        val list = current.queue.toMutableList()
        list.add(song)
        _playbackStatus.update { it.copy(queue = list) }
    }

    /**
     * Removes the track at [index] from the queue, adjusting the current queue index accordingly.
     */
    fun removeFromQueue(index: Int) {
        val current = _playbackStatus.value
        if (index !in current.queue.indices) return
        val list = current.queue.toMutableList()
        list.removeAt(index)
        unplayedShuffledIndices.remove(index)
        val newIndex = when {
            index < current.queueIndex -> current.queueIndex - 1
            index == current.queueIndex -> current.queueIndex.coerceAtMost(list.lastIndex)
            else -> current.queueIndex
        }
        _playbackStatus.update { it.copy(queue = list, queueIndex = newIndex) }
    }

    /**
     * Moves a queue item from [from] index to [to] index, maintaining accurate current song pointer.
     */
    fun moveQueueItem(from: Int, to: Int) {
        val current = _playbackStatus.value
        if (from !in current.queue.indices || to !in current.queue.indices) return
        val list = current.queue.toMutableList()
        val item = list.removeAt(from)
        list.add(to, item)

        val newIndex = when (current.queueIndex) {
            from -> to
            in (minOf(from, to)..maxOf(from, to)) -> {
                if (from < to) current.queueIndex - 1 else current.queueIndex + 1
            }
            else -> current.queueIndex
        }
        _playbackStatus.update { it.copy(queue = list, queueIndex = newIndex) }
    }

    /**
     * Toggles playback between play and pause. If idle with a selected song, prepares and starts playback.
     */
    fun togglePlayPause() {
        if (exoPlayer.isPlaying) {
            exoPlayer.pause()
        } else {
            val status = _playbackStatus.value
            val song = status.currentSong
            if (song != null && (exoPlayer.playbackState == Player.STATE_IDLE || exoPlayer.playerError != null || status.errorMessage != null)) {
                consecutiveErrors = 0
                retryAttempts = 0
                _playbackStatus.update { it.copy(errorMessage = null) }
                prepareAndPlay(song)
            } else {
                exoPlayer.play()
            }
        }
    }

    /**
     * Seeks playback to [positionMs] milliseconds.
     */
    fun seekTo(positionMs: Long) {
        exoPlayer.seekTo(positionMs)
        _playbackStatus.update { it.copy(currentPositionMs = positionMs) }
    }

    /**
     * Reads the live ExoPlayer hardware audio clock directly on the main thread
     * without waiting for the 250–500 ms status polling loop.
     */
    fun currentPositionMsSnapshot(): Long =
        _exoPlayer?.currentPosition?.coerceAtLeast(0L) ?: _playbackStatus.value.currentPositionMs

    /**
     * Current ExoPlayer playback speed multiplier (e.g. `1.0f`, `1.25f`).
     */
    fun currentPlaybackSpeed(): Float =
        _exoPlayer?.playbackParameters?.speed?.coerceAtLeast(0.25f) ?: 1f

    private fun determineNextIndex(): Int? {
        val current = _playbackStatus.value
        if (current.queue.isEmpty()) return null

        if (current.shuffleEnabled) {
            if (unplayedShuffledIndices.isNotEmpty()) {
                return unplayedShuffledIndices.removeAt(0)
            } else if (current.repeatMode == RepeatMode.ALL && current.queue.size > 1) {
                val remaining = current.queue.indices.filter { it != current.queueIndex }.shuffled()
                unplayedShuffledIndices.addAll(remaining)
                if (unplayedShuffledIndices.isNotEmpty()) {
                    return unplayedShuffledIndices.removeAt(0)
                }
            }
            return null
        } else {
            val nextIdx = current.queueIndex + 1
            return if (nextIdx in current.queue.indices) nextIdx else null
        }
    }

    /**
     * Skips to the next song according to shuffle, repeat, and autoplay modes.
     * Implements fail-safe transitions and background continuous streaming.
     */
    fun skipToNext(isAutoAdvance: Boolean = false) {
        cancelTrackGap()
        if (!isAutoAdvance) {
            consecutiveErrors = 0
            retryAttempts = 0
        }
        val current = _playbackStatus.value
        if (current.queue.isEmpty()) return

        val nextIdx = determineNextIndex()

        if (nextIdx != null) {
            if (current.queueIndex in current.queue.indices) {
                playbackHistory.addLast(current.queueIndex)
                if (playbackHistory.size > 50) {
                    playbackHistory.removeFirst()
                }
            }

            val nextSong = current.queue[nextIdx]
            _playbackStatus.update {
                it.copy(
                    queueIndex = nextIdx,
                    currentSong = nextSong,
                    errorMessage = null
                )
            }
            prepareAndPlay(nextSong)
            triggerUpcomingPreFetch(nextIdx)
        } else if (current.repeatMode == RepeatMode.ALL && current.queue.isNotEmpty()) {
            if (current.queueIndex in current.queue.indices) {
                playbackHistory.addLast(current.queueIndex)
            }
            val firstSong = current.queue[0]
            _playbackStatus.update { it.copy(queueIndex = 0, currentSong = firstSong, errorMessage = null) }
            prepareAndPlay(firstSong)
            triggerUpcomingPreFetch(0)
        } else if (isAutoAdvance && consecutiveErrors > 0) {
            haltPlaybackWithError("Playback failed across available tracks.")
        } else {
            current.currentSong?.let { song ->
                if (!PlayerSettings.isAutoplayEnabled(context)) {
                    Timber.tag(TAG).d("Autoplay disabled: stopping at queue end")
                    releaseTransitionWakeLocks()
                    _playbackStatus.update { it.copy(playerState = PlayerState.ENDED, isPlaying = false) }
                    return
                }
                if (queueSource == QueueSource.COLLECTION) {
                    Timber.tag(TAG).d("Collection finished. Smoothly transitioning to continuous Autoplay radio.")
                    queueSource = QueueSource.RADIO
                }
                fetchAndPlayRelated(song)
            } ?: run {
                releaseTransitionWakeLocks()
                _playbackStatus.update { it.copy(playerState = PlayerState.ENDED, isPlaying = false) }
            }
        }
    }

    /**
     * Skips to the previous song.
     * If playback has progressed past 3 seconds, restarts the track (standard streaming behavior).
     * Follows visited listening history in shuffle mode before falling back to sequential index.
     */
    fun skipToPrevious() {
        cancelTrackGap()
        consecutiveErrors = 0
        retryAttempts = 0
        val current = _playbackStatus.value
        if (exoPlayer.currentPosition > 3000L) {
            exoPlayer.seekTo(0L)
            return
        }
        if (current.queue.isEmpty()) return

        // 1. Pop from actual listening history if available
        if (playbackHistory.isNotEmpty()) {
            val prevIdx = playbackHistory.removeLast()
            if (prevIdx in current.queue.indices) {
                val prevSong = current.queue[prevIdx]
                _playbackStatus.update { it.copy(queueIndex = prevIdx, currentSong = prevSong) }
                prepareAndPlay(prevSong)
                triggerUpcomingPreFetch(prevIdx)
                return
            }
        }

        // 2. Fallback to previous sequential index
        val prevIndex = current.queueIndex - 1
        if (prevIndex in current.queue.indices) {
            val prevSong = current.queue[prevIndex]
            _playbackStatus.update { it.copy(queueIndex = prevIndex, currentSong = prevSong) }
            prepareAndPlay(prevSong)
            triggerUpcomingPreFetch(prevIndex)
        } else if (current.repeatMode == RepeatMode.ALL && current.queue.isNotEmpty()) {
            val lastIdx = current.queue.lastIndex
            val lastSong = current.queue[lastIdx]
            _playbackStatus.update { it.copy(queueIndex = lastIdx, currentSong = lastSong) }
            prepareAndPlay(lastSong)
            triggerUpcomingPreFetch(lastIdx)
        } else {
            exoPlayer.seekTo(0L)
        }
    }

    /**
     * Configures shuffle mode. Pre-generates an unplayed shuffled deck of remaining tracks
     * so that each track is played once before repeat.
     */
    fun setShuffleEnabled(enabled: Boolean) {
        _playbackStatus.update { it.copy(shuffleEnabled = enabled) }
        runCatching { PlayerSettings(context).setShufflePersisted(enabled) }
        unplayedShuffledIndices.clear()
        if (enabled) {
            val currentIdx = _playbackStatus.value.queueIndex
            val remaining = _playbackStatus.value.queue.indices.filter { it != currentIdx }.shuffled()
            unplayedShuffledIndices.addAll(remaining)
            Timber.tag(TAG).d("Shuffle enabled with %d unplayed tracks", unplayedShuffledIndices.size)
        }
    }

    fun toggleShuffle() {
        setShuffleEnabled(!_playbackStatus.value.shuffleEnabled)
    }

    /**
     * Configures repeat mode. Directly updates ExoPlayer repeat state for ONE vs ALL/OFF.
     */
    fun setRepeatMode(mode: RepeatMode) {
        _playbackStatus.update { it.copy(repeatMode = mode) }
        runCatching { PlayerSettings(context).setRepeatModePersisted(mode.name) }
        exoPlayer.repeatMode = if (mode == RepeatMode.ONE) {
            Player.REPEAT_MODE_ONE
        } else {
            Player.REPEAT_MODE_OFF
        }
    }

    fun toggleRepeat() {
        val nextMode = when (_playbackStatus.value.repeatMode) {
            RepeatMode.OFF -> RepeatMode.ALL
            RepeatMode.ALL -> RepeatMode.ONE
            RepeatMode.ONE -> RepeatMode.OFF
        }
        setRepeatMode(nextMode)
    }

    /**
     * Pauses playback immediately.
     */
    fun pausePlayback() {
        cancelTrackGap()
        releaseTransitionWakeLocks()
        exoPlayer.pause()
    }

    /**
     * Applies a persistent playback speed multiplier.
     */
    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2f)
        runCatching { PlayerSettings(context).setPlaybackSpeed(clamped) }
        exoPlayer.setPlaybackSpeed(clamped)
    }

    /**
     * Applies gapless transition behavior immediately to the active ExoPlayer instance.
     */
    fun setGaplessPlayback(enabled: Boolean) {
        gaplessEnabled = enabled
        _exoPlayer?.pauseAtEndOfMediaItems = !enabled
        if (enabled) {
            cancelTrackGap()
        }
    }

    private fun cancelTrackGap() {
        trackGapJob?.cancel()
        trackGapJob = null
    }

    /**
     * Toggles stereo-to-mono downmixing live inside ExoPlayer.
     */
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    fun setMonoAudio(enabled: Boolean) {
        monoAudioProcessor.enabled = enabled
    }

    /**
     * Updates the smooth fade-out / fade-in crossfade duration (0..12s).
     */
    fun setCrossfadeSeconds(seconds: Int) {
        crossfadeSeconds = seconds.coerceIn(0, 12)
        if (effectiveFadeHalfMs() == 0L) {
            _exoPlayer?.volume = 1f
        }
    }

    /**
     * Enables or disables automatic subtle fade transitions between consecutive queue tracks.
     */
    fun setAutomixEnabled(enabled: Boolean) {
        automixEnabled = enabled
        if (effectiveFadeHalfMs() == 0L) {
            _exoPlayer?.volume = 1f
        }
    }

    /**
     * Clears cached stream URLs so subsequent tracks resolve using updated quality caps.
     */
    fun invalidateStreamCache() {
        streamCache.clear()
    }

    /**
     * Binds or updates Android [Equalizer] and [LoudnessEnhancer] effects on the
     * active ExoPlayer audio session ID using persisted [AppSettings] values.
     */
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    fun applyAudioEffects() {
        val player = _exoPlayer ?: return
        val sessionId = player.audioSessionId
        if (sessionId == C.AUDIO_SESSION_ID_UNSET || sessionId == 0) return

        runCatching {
            if (attachedAudioSessionId != sessionId) {
                equalizer?.release()
                loudnessEnhancer?.release()
                equalizer = Equalizer(0, sessionId)
                loudnessEnhancer = LoudnessEnhancer(sessionId)
                attachedAudioSessionId = sessionId
            }

            val gainsDb = AppSettings.eqBandsSnapshot(context)
            val eq = equalizer
            if (eq != null) {
                val hasCustomGain = gainsDb.any { abs(it) >= 0.1f }
                eq.enabled = hasCustomGain
                if (hasCustomGain) {
                    val range = eq.bandLevelRange
                    val minMb = range[0].toInt()
                    val maxMb = range[1].toInt()
                    val bandCount = eq.numberOfBands.toInt()
                    val targetsHz = AppSettings.EQ_CENTER_FREQS_HZ
                    for (bandIdx in 0 until bandCount) {
                        val centerHz = eq.getCenterFreq(bandIdx.toShort()) / 1000
                        val nearestIdx = targetsHz.indices.minByOrNull { abs(targetsHz[it] - centerHz) } ?: 0
                        val clampedDb = gainsDb[nearestIdx].coerceIn(-6f, 6f)
                        val levelMb = (clampedDb * 100f).roundToInt().coerceIn(minMb, maxMb)
                        eq.setBandLevel(bandIdx.toShort(), levelMb.toShort())
                    }
                }
            }

            val targetGain = AppSettings.normalizeGainMbSnapshot(context)
            loudnessEnhancer?.let { enhancer ->
                if (targetGain != null && targetGain != 0) {
                    enhancer.setTargetGain(targetGain)
                    enhancer.enabled = true
                } else {
                    enhancer.enabled = false
                }
            }
        }.onFailure { e ->
            Timber.tag(TAG).d(e, "AudioEffect binding skipped on this device session=%d", sessionId)
        }
    }

    /**
     * Arms a one-shot sleep timer that pauses playback after [minutes].
     * Non-positive values cancel the timer.
     */
    fun startSleepTimer(minutes: Int) {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        if (minutes <= 0) {
            _sleepTimerEndsAtMs.value = null
            return
        }
        val endsAt = System.currentTimeMillis() + minutes * 60_000L
        _sleepTimerEndsAtMs.value = endsAt
        sleepTimerJob = coroutineScope.launch {
            delay(minutes * 60_000L)
            exoPlayer.pause()
            _sleepTimerEndsAtMs.value = null
        }
    }

    /**
     * Cancels the armed sleep timer, if any.
     */
    fun cancelSleepTimer() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        _sleepTimerEndsAtMs.value = null
    }

    private fun onSongEnded() {
        val current = _playbackStatus.value
        when (current.repeatMode) {
            RepeatMode.ONE -> {
                Timber.tag(TAG).d("RepeatMode.ONE active: repeating current track from beginning")
                exoPlayer.seekTo(0L)
                exoPlayer.play()
            }
            RepeatMode.ALL, RepeatMode.OFF -> {
                if (gaplessEnabled) {
                    Timber.tag(TAG).d("Gapless ON: advancing immediately (repeat=%s)", current.repeatMode)
                    skipToNext(isAutoAdvance = true)
                } else {
                    Timber.tag(TAG).d("Gapless OFF: pausing %dms before next track", NON_GAPLESS_GAP_MS)
                    cancelTrackGap()
                    acquireTransitionWakeLocks()
                    trackGapJob = coroutineScope.launch {
                        delay(NON_GAPLESS_GAP_MS)
                        trackGapJob = null
                        skipToNext(isAutoAdvance = true)
                    }
                }
            }
        }
    }

    /**
     * Starts [OpenMusicPlaybackService] in the foreground immediately with [ACTION_START_FOREGROUND].
     */
    private fun startPlaybackService() {
        if (OpenMusicPlaybackService.isRunning) {
            return
        }
        try {
            val intent = Intent(context, OpenMusicPlaybackService::class.java).apply {
                action = OpenMusicPlaybackService.ACTION_START_FOREGROUND
            }
            androidx.core.content.ContextCompat.startForegroundService(context, intent)
            Timber.tag(TAG).d("Started OpenMusicPlaybackService on playback initiation")
        } catch (e: Exception) {
            Timber.tag(TAG).w(e, "Could not start OpenMusicPlaybackService: %s", e.message)
        }
    }

    /**
     * Stops the background [OpenMusicPlaybackService].
     */
    private fun stopPlaybackService() {
        try {
            val intent = Intent(context, OpenMusicPlaybackService::class.java)
            context.stopService(intent)
            Timber.tag(TAG).d("Stopped OpenMusicPlaybackService")
        } catch (e: Exception) {
            Timber.tag(TAG).w(e, "Could not stop OpenMusicPlaybackService: %s", e.message)
        }
    }

    /**
     * Asynchronously resolves the audio stream for [song] via [StreamResolver] and begins playback.
     * Uses [streamCache] for instant playback if pre-resolved. Implements self-healing auto-skip
     * for unplayable tracks.
     *
     * @param song Track to play.
     * @param isRetry True if this is an automatic self-healing attempt after a stream or cipher failure.
     */
    private fun prepareAndPlay(song: Song, isRetry: Boolean = false, excludeFailed: Boolean = isRetry) {
        cancelTrackGap()
        prepareJob?.cancel()
        if (preResolvingSongId == song.id) {
            preResolveJob?.cancel()
            preResolvingSongId = null
        }

        if (!AppSettings.isAllowExplicitEnabled(context) && AppSettings.isSongExplicit(song)) {
            val current = _playbackStatus.value
            val startIdx = current.queueIndex
            val queue = current.queue
            if (queue.size > 1 && startIdx in queue.indices) {
                var offset = 1
                while (offset < queue.size) {
                    val candidateIdx = (startIdx + offset) % queue.size
                    val candidate = queue[candidateIdx]
                    if (!AppSettings.isSongExplicit(candidate)) {
                        _playbackStatus.update {
                            it.copy(queueIndex = candidateIdx, currentSong = candidate, errorMessage = null)
                        }
                        prepareAndPlay(candidate)
                        triggerUpcomingPreFetch(candidateIdx)
                        return
                    }
                    offset++
                }
            }
            haltPlaybackWithError("Explicit content is restricted in Settings.")
            return
        }
        val localDownload = offlineDownloadManager?.getPlayableLocalFile(song.id)
        if (localDownload == null && AppSettings.isOfflineModeEnabled(context)) {
            haltPlaybackWithError("Offline Mode is enabled. Only downloaded songs can play.")
            return
        }
        if (effectiveFadeHalfMs() == 0L) {
            _exoPlayer?.volume = 1f
        }

        if (!isRetry) {
            retryAttempts = 0
        }
        val resumePositionMs = if (isRetry) exoPlayer.currentPosition.coerceAtLeast(0L) else 0L

        _playbackStatus.update {
            it.copy(
                playerState = PlayerState.BUFFERING,
                currentSong = song,
                errorMessage = null,
                streamQualityBadge = null
            )
        }

        val localArtworkUri = localDownload?.let { offlineDownloadManager?.artworkFileFor(it) }?.let { Uri.fromFile(it) }
        val artistLine = song.artistNames
        val albumTitle = song.album?.title?.takeIf { it.isNotBlank() }
        val mediaMetadata = MediaMetadata.Builder()
            .setTitle(song.title)
            .setDisplayTitle(song.title)
            .setSubtitle(artistLine)
            .setDescription(albumTitle)
            .setArtist(artistLine)
            .setAlbumArtist(artistLine)
            .setAlbumTitle(albumTitle)
            .setArtworkUri(localArtworkUri ?: song.artworkUrl?.let { Uri.parse(it) })
            .build()

        exoPlayer.playlistMetadata = MediaMetadata.Builder()
            .setTitle("OpenMusic Queue")
            .build()
        acquireTransitionWakeLocks()
        startPlaybackService()

        if (localDownload != null) {
            val localFile = offlineDownloadManager!!.audioFileFor(localDownload)
            _playbackStatus.update {
                it.copy(streamQualityBadge = "OFFLINE")
            }
            val offlineItem = MediaItem.Builder()
                .setMediaId(song.id)
                .setUri(Uri.fromFile(localFile))
                .setMediaMetadata(mediaMetadata)
                .build()
            if (resumePositionMs > 0L) {
                exoPlayer.setMediaItem(offlineItem, resumePositionMs)
            } else {
                exoPlayer.setMediaItem(offlineItem)
            }
            exoPlayer.prepare()
            exoPlayer.play()
            Timber.tag(TAG).i("Playing offline download for %s (%s)", song.title, localFile.name)
            return
        }

        prepareJob = coroutineScope.launch {
            try {
                val cached = if (!isRetry) streamCache[song.id] else null
                val streamInfo = if (cached != null && cached.isValid()) {
                    Timber.tag(TAG).d("Playing %s from memory stream cache (client=%s)", song.title, cached.streamInfo.clientUsed)
                    cached.streamInfo
                } else {
                    Timber.tag(TAG).d("Resolving stream for playback: %s - %s (isRetry=%b)", song.title, song.id, isRetry)
                    val ceiling = AppSettings.effectiveStreamQualityCeiling(
                        context,
                        NetworkStateMonitor.isMeteredConnection(context),
                        NetworkStateMonitor.downstreamBandwidthKbps(context)
                    )
                    val resolved = streamResolver.resolveStream(
                        videoId = song.id,
                        excludeFailed = excludeFailed,
                        quality = ceiling,
                        hasRotatedVisitor = isRetry && !excludeFailed
                    )
                    ensureActive()
                    streamCache[song.id] = CachedStream(resolved, System.currentTimeMillis())
                    resolved
                }

                ensureActive()
                lastResolvedClient = streamInfo.clientKey
                _playbackStatus.update {
                    it.copy(streamQualityBadge = AppSettings.formatStreamBadge(streamInfo.mimeType, streamInfo.bitrate))
                }
                if (activeStreamHeaders.size > 30) {
                    activeStreamHeaders.clear()
                }
                activeStreamHeaders[streamInfo.streamUrl] = StreamHttpHeaders(
                    userAgent = streamInfo.userAgent,
                    origin = streamInfo.origin,
                    referer = streamInfo.referer
                )

                val playableMetadata = buildSongMediaMetadata(
                    song = song,
                    squareArtworkData = resolveSquareArtworkBytes(song.artworkUrl)
                )
                val playableMediaItem = MediaItem.Builder()
                    .setMediaId(song.id)
                    .setUri(streamInfo.streamUrl)
                    .setMediaMetadata(playableMetadata)
                    .build()

                if (resumePositionMs > 0L) {
                    exoPlayer.setMediaItem(playableMediaItem, resumePositionMs)
                } else {
                    exoPlayer.setMediaItem(playableMediaItem)
                }
                exoPlayer.prepare()
                exoPlayer.play()
                Timber.tag(TAG).i("Preparing playback for %s via client %s", song.title, streamInfo.clientKey)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isActive) return@launch
                Timber.tag(TAG).e(e, "Failed to prepare stream for %s", song.title)

                val friendlyMessage = when (e) {
                    is StreamResolutionException -> when (val type = e.errorType) {
                        is StreamErrorType.DnsFailure -> "Cannot reach music servers. Check network/DNS connection."
                        is StreamErrorType.NetworkUnavailable -> "Network unavailable. Please check your internet connection."
                        is StreamErrorType.Timeout -> "Connection timed out while loading song."
                        is StreamErrorType.PlayabilityFailure -> {
                            _unplayableSongIds.add(song.id)
                            "Song unavailable: ${type.reason}"
                        }
                        is StreamErrorType.HttpFailure -> "Streaming server error: ${type.code}"
                        is StreamErrorType.NoPlayableFormats -> {
                            _unplayableSongIds.add(song.id)
                            "No playable audio formats found for this song."
                        }
                        is StreamErrorType.Unknown -> "Unable to play track: ${e.message}"
                    }
                    is java.net.UnknownHostException -> "Cannot reach music servers. Check network/DNS connection."
                    is java.net.SocketTimeoutException -> "Connection timed out while loading song."
                    else -> "Failed to load song: ${e.message ?: "Unknown error"}"
                }
                handleErrorFailoverOrStop(friendlyMessage)
            }
        }
    }

    /**
     * Resolves [songs] starting at [startIndex] for Android Auto / MediaLibraryService callbacks,
     * returning a ready-to-play [MediaItem] with active stream headers populated so Media3 can
     * start ExoPlayer directly with zero empty-playlist flicker or race conditions.
     *
     * Must be invoked on the main thread (updates ExoPlayer metadata and starts foreground service).
     */
    suspend fun preparePlayableItemForAuto(
        songs: List<Song>,
        startIndex: Int,
        isRadio: Boolean = false
    ): MediaItem? {
        if (songs.isEmpty()) return null
        val clampedIndex = startIndex.coerceIn(0, songs.lastIndex)
        val selectedSong = songs[clampedIndex]

        if (!AppSettings.isAllowExplicitEnabled(context) && AppSettings.isSongExplicit(selectedSong)) {
            haltPlaybackWithError("Explicit content is restricted in Settings.")
            return null
        }
        val localDownload = offlineDownloadManager?.getPlayableLocalFile(selectedSong.id)
        if (localDownload == null && AppSettings.isOfflineModeEnabled(context)) {
            haltPlaybackWithError("Offline Mode is enabled. Only downloaded songs can play.")
            return null
        }

        prepareJob?.cancel()
        consecutiveErrors = 0
        retryAttempts = 0
        queueSource = if (isRadio) QueueSource.RADIO else QueueSource.COLLECTION
        playbackHistory.clear()
        unplayedShuffledIndices.clear()

        if (_playbackStatus.value.shuffleEnabled && !isRadio) {
            unplayedShuffledIndices.addAll(songs.indices.filter { it != clampedIndex }.shuffled())
        }
        if (effectiveFadeHalfMs() == 0L) {
            _exoPlayer?.volume = 1f
        }

        _playbackStatus.update {
            it.copy(
                queue = songs,
                queueIndex = clampedIndex,
                currentSong = selectedSong,
                playerState = PlayerState.BUFFERING,
                errorMessage = null,
                streamQualityBadge = null
            )
        }

        val localArtworkUri = localDownload?.let { offlineDownloadManager?.artworkFileFor(it) }?.let { Uri.fromFile(it) }
        val artistLine = selectedSong.artistNames
        val albumTitle = selectedSong.album?.title?.takeIf { it.isNotBlank() }
        val mediaMetadata = MediaMetadata.Builder()
            .setTitle(selectedSong.title)
            .setDisplayTitle(selectedSong.title)
            .setSubtitle(artistLine)
            .setDescription(albumTitle)
            .setArtist(artistLine)
            .setAlbumArtist(artistLine)
            .setAlbumTitle(albumTitle)
            .setArtworkUri(localArtworkUri ?: selectedSong.artworkUrl?.let { Uri.parse(it) })
            .build()

        exoPlayer.playlistMetadata = MediaMetadata.Builder()
            .setTitle(if (isRadio) "OpenMusic Radio" else "OpenMusic Queue")
            .build()
        acquireTransitionWakeLocks()
        startPlaybackService()

        if (localDownload != null) {
            val localFile = offlineDownloadManager!!.audioFileFor(localDownload)
            _playbackStatus.update {
                it.copy(streamQualityBadge = "OFFLINE")
            }
            if (!isRadio) {
                triggerUpcomingPreFetch(clampedIndex)
            }
            Timber.tag(TAG).i("Serving offline download to Android Auto: %s", selectedSong.title)
            return MediaItem.Builder()
                .setMediaId(selectedSong.id)
                .setUri(Uri.fromFile(localFile))
                .setMediaMetadata(mediaMetadata)
                .build()
        }

        return try {
            val cached = streamCache[selectedSong.id]
            val streamInfo = if (cached != null && cached.isValid()) {
                cached.streamInfo
            } else {
                val ceiling = AppSettings.effectiveStreamQualityCeiling(
                    context,
                    NetworkStateMonitor.isMeteredConnection(context),
                    NetworkStateMonitor.downstreamBandwidthKbps(context)
                )
                val resolved = streamResolver.resolveStream(
                    videoId = selectedSong.id,
                    excludeFailed = false,
                    quality = ceiling,
                    hasRotatedVisitor = false
                )
                streamCache[selectedSong.id] = CachedStream(resolved, System.currentTimeMillis())
                resolved
            }

            lastResolvedClient = streamInfo.clientKey
            _playbackStatus.update {
                it.copy(streamQualityBadge = AppSettings.formatStreamBadge(streamInfo.mimeType, streamInfo.bitrate))
            }
            if (activeStreamHeaders.size > 30) {
                activeStreamHeaders.clear()
            }
            activeStreamHeaders[streamInfo.streamUrl] = StreamHttpHeaders(
                userAgent = streamInfo.userAgent,
                origin = streamInfo.origin,
                referer = streamInfo.referer
            )

            if (isRadio) {
                prefetchRelatedSongs(selectedSong, limit = INITIAL_RECOMMENDED_BATCH)
            } else {
                triggerUpcomingPreFetch(clampedIndex)
            }

            val playableMetadata = buildSongMediaMetadata(
                song = selectedSong,
                squareArtworkData = resolveSquareArtworkBytes(selectedSong.artworkUrl)
            )
            MediaItem.Builder()
                .setMediaId(selectedSong.id)
                .setUri(streamInfo.streamUrl)
                .setMediaMetadata(playableMetadata)
                .build()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Failed to resolve Android Auto stream for %s", selectedSong.title)
            haltPlaybackWithError("Failed to load song: ${e.message ?: "Unknown error"}")
            null
        }
    }

    private fun buildSongMediaMetadata(song: Song, squareArtworkData: ByteArray?): MediaMetadata {
        val artistLine = song.artistNames
        val albumTitle = song.album?.title?.takeIf { it.isNotBlank() }
        val builder = MediaMetadata.Builder()
            .setTitle(song.title)
            .setDisplayTitle(song.title)
            .setSubtitle(artistLine)
            .setDescription(albumTitle)
            .setArtist(artistLine)
            .setAlbumArtist(artistLine)
            .setAlbumTitle(albumTitle)
            .setArtworkUri(song.artworkUrl?.let { Uri.parse(it) })
        if (squareArtworkData != null) {
            builder.setArtworkData(squareArtworkData, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
        }
        return builder.build()
    }

    /**
     * Fetches and center-crops 16:9 / 4:3 YouTube video thumbnails (`i.ytimg.com`) into
     * compact 512x512 square JPEGs so Android Auto Now Playing shows clean square artwork.
     * Leaves already-square `googleusercontent.com` covers untouched as `artworkUri`.
     */
    private suspend fun resolveSquareArtworkBytes(artworkUrl: String?): ByteArray? {
        if (!isLikelyNonSquareArtworkUrl(artworkUrl) || artworkUrl.isNullOrBlank()) return null
        synchronized(squareArtworkCache) {
            squareArtworkCache[artworkUrl]?.let { return it }
        }
        return withContext(Dispatchers.IO) {
            try {
                val request = okhttp3.Request.Builder().url(artworkUrl).build()
                val rawBytes = okHttpClient.newCall(request).execute().use { resp ->
                    if (!resp.isSuccessful) return@withContext null
                    resp.body?.bytes()
                } ?: return@withContext null

                val source = android.graphics.BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size)
                    ?: return@withContext null
                try {
                    // Trim common near-black horizontal letterbox bars on 4:3 hqdefault thumbnails.
                    var topTrim = 0
                    var bottomTrim = source.height - 1
                    val w = source.width
                    val h = source.height
                    if (w > h && h >= 120) {
                        fun isDarkRow(y: Int): Boolean {
                            val step = (w / 12).coerceAtLeast(1)
                            var sum = 0
                            var count = 0
                            var x = step / 2
                            while (x < w) {
                                val p = source.getPixel(x, y)
                                val r = (p shr 16) and 0xFF
                                val g = (p shr 8) and 0xFF
                                val b = p and 0xFF
                                sum += r + g + b
                                count++
                                x += step
                            }
                            return count > 0 && (sum / (count * 3)) < 18
                        }
                        val maxTrim = h / 4
                        while (topTrim < maxTrim && isDarkRow(topTrim)) topTrim++
                        while (bottomTrim > h - 1 - maxTrim && isDarkRow(bottomTrim)) bottomTrim--
                    }
                    val trimmedHeight = (bottomTrim - topTrim + 1).coerceAtLeast(1)
                    val crop = computeCenterSquareCrop(w, trimmedHeight)
                    val side = crop[2]
                    if (side <= 0) return@withContext null

                    val cropped = android.graphics.Bitmap.createBitmap(
                        source,
                        crop[0],
                        topTrim + crop[1],
                        side,
                        side
                    )
                    val scaled = if (side > 512) {
                        android.graphics.Bitmap.createScaledBitmap(cropped, 512, 512, true)
                    } else {
                        cropped
                    }
                    try {
                        val out = java.io.ByteArrayOutputStream()
                        scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG, 88, out)
                        val bytes = out.toByteArray()
                        synchronized(squareArtworkCache) {
                            squareArtworkCache[artworkUrl] = bytes
                        }
                        bytes
                    } finally {
                        if (scaled !== cropped) scaled.recycle()
                        if (cropped !== source) cropped.recycle()
                    }
                } finally {
                    source.recycle()
                }
            } catch (e: Exception) {
                Timber.tag(TAG).d(e, "Skipping square artwork crop for %s", artworkUrl)
                null
            }
        }
    }

    private fun handleErrorFailoverOrStop(errorMessage: String) {
        retryAttempts = 0

        if (consecutiveErrors < MAX_CONSECUTIVE_ERRORS && _playbackStatus.value.queue.size > 1) {
            consecutiveErrors++
            Timber.tag(TAG).w("Playback error encountered. Auto-advancing to next track in queue (failover %d/%d)", consecutiveErrors, MAX_CONSECUTIVE_ERRORS)
            skipToNext(isAutoAdvance = true)
        } else {
            haltPlaybackWithError(errorMessage)
        }
    }

    private fun haltPlaybackWithError(errorMessage: String) {
        cancelTrackGap()
        consecutiveErrors = 0
        retryAttempts = 0
        releaseTransitionWakeLocks()
        _exoPlayer?.volume = 1f
        exoPlayer.stop()
        exoPlayer.clearMediaItems()
        _playbackStatus.update {
            it.copy(
                playerState = PlayerState.IDLE,
                isPlaying = false,
                errorMessage = errorMessage
            )
        }
        stopPlaybackService()
    }

    fun release() {
        cancelTrackGap()
        positionJob?.cancel()
        prefetchJob?.cancel()
        prepareJob?.cancel()
        preResolveJob?.cancel()
        preResolvingSongId = null
        releaseTransitionWakeLocks()
        streamCache.clear()
        activeStreamHeaders.clear()
        playbackHistory.clear()
        unplayedShuffledIndices.clear()
        runCatching { equalizer?.release() }
        runCatching { loudnessEnhancer?.release() }
        equalizer = null
        loudnessEnhancer = null
        attachedAudioSessionId = C.AUDIO_SESSION_ID_UNSET
        _exoPlayer?.release()
        _exoPlayer = null
        stopPlaybackService()
    }
}

internal data class TrimmedQueue(
    val queue: List<Song>,
    val queueIndex: Int,
    val droppedCount: Int
)

/**
 * Pure helper that appends only songs whose IDs are not already present in [currentQueue].
 */
internal fun appendNovelRelatedTracks(
    currentQueue: List<Song>,
    relatedSongs: List<Song>,
    limit: Int
): List<Song> {
    if (limit <= 0 || relatedSongs.isEmpty()) return currentQueue
    val existingIds = currentQueue.mapTo(HashSet(currentQueue.size)) { it.id }
    val novelTracks = relatedSongs.filter { existingIds.add(it.id) }.take(limit)
    return if (novelTracks.isEmpty()) currentQueue else currentQueue + novelTracks
}

/**
 * Pure helper that caps the number of already-played songs kept ahead of [queueIndex],
 * shifting [queueIndex] accordingly so the active track and all upcoming tracks stay intact.
 */
internal fun trimPlayedQueuePrefix(
    queue: List<Song>,
    queueIndex: Int,
    maxHistoryBeforeCurrent: Int
): TrimmedQueue {
    if (queue.isEmpty() || queueIndex !in queue.indices || maxHistoryBeforeCurrent < 0) {
        return TrimmedQueue(queue = queue, queueIndex = queueIndex, droppedCount = 0)
    }
    val dropped = (queueIndex - maxHistoryBeforeCurrent).coerceAtLeast(0)
    if (dropped == 0) {
        return TrimmedQueue(queue = queue, queueIndex = queueIndex, droppedCount = 0)
    }
    return TrimmedQueue(
        queue = queue.subList(dropped, queue.size).toList(),
        queueIndex = queueIndex - dropped,
        droppedCount = dropped
    )
}
