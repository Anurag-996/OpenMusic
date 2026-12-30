package com.openmusic.app

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import com.openmusic.app.data.settings.AppSettings
import com.openmusic.app.network.NetworkStateMonitor
import com.openmusic.app.playback.PlaybackManager
import com.openmusic.app.playback.cipher.CipherService
import com.openmusic.app.playback.cipher.ZemerCipherService
import com.openmusic.app.playback.stream.StreamResolver
import com.openmusic.app.repository.DefaultMusicRepository
import com.openmusic.app.repository.MusicRepository
import com.openmusic.innertube.client.InnerTubeClient
import com.openmusic.innertube.network.NetworkClientProvider
import com.zemer.cipher.ZemerCipher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import timber.log.Timber

/**
 * Root [Application] class for OpenMusic.
 *
 * Serves as the central dependency provider and service locator for singleton components across
 * the application lifecycle, including playback services, network clients, repository
 * layers, and stream decoders.
 *
 * Core Responsibilities:
 * - Initializes logging via [Timber] in debug builds.
 * - Boots and prewarms the [ZemerCipher] deobfuscation engine on a background IO dispatcher.
 * - Monitors network connectivity transitions via [NetworkStateMonitor] to dynamically flush DNS caches.
 * - Configures a shared Coil [ImageLoader] leveraging the resilient InnerTube HTTP transport.
 */
class OpenMusicApplication : Application(), ImageLoaderFactory {

    companion object {
        /**
         * Global singleton instance of [OpenMusicApplication].
         */
        lateinit var instance: OpenMusicApplication
            private set
    }

    /**
     * Active network connectivity monitor listening for network interface switches
     * (e.g. Wi-Fi <-> Cellular) to trigger DNS cache invalidation.
     */
    val networkStateMonitor: NetworkStateMonitor by lazy {
        NetworkStateMonitor(this)
    }

    /**
     * Primary HTTP client communicating with YouTube InnerTube endpoints.
     */
    val innerTubeClient: InnerTubeClient by lazy {
        InnerTubeClient()
    }

    /**
     * Cipher deobfuscation service delegating signature deciphering and n-parameter
     * transforms to the remote/cached Zemer engine.
     */
    val cipherService: CipherService by lazy {
        ZemerCipherService()
    }

    /**
     * Resilient media stream resolver handling fallback across YouTube client configurations
     * and resolving playable audio URLs.
     */
    val streamResolver: StreamResolver by lazy {
        StreamResolver(innerTubeClient, cipherService)
    }

    /**
     * High-level data repository abstracting InnerTube network calls into domain models.
     */
    val musicRepository: MusicRepository by lazy {
        DefaultMusicRepository(
            innerTubeClient = innerTubeClient,
            artistPreviewCacheFile = java.io.File(cacheDir, "artist_preview_cache_v1.json")
        )
    }

    /**
     * Disk cache for the Home catalog, chips, and recommendation pools (30-min TTL).
     */
    internal val homeFeedCache: com.openmusic.app.ui.screen.home.HomeFeedCache by lazy {
        com.openmusic.app.ui.screen.home.HomeFeedCache(java.io.File(cacheDir, "home_feed_cache_v1.json"))
    }

    /**
     * Global media playback coordinator interfacing with ExoPlayer and the foreground playback service.
     */
    val playbackManager: PlaybackManager by lazy {
        PlaybackManager(
            context = this,
            streamResolver = streamResolver,
            okHttpClient = innerTubeClient.okHttpClient,
            musicRepository = musicRepository,
            offlineDownloadManager = offlineDownloadManager
        )
    }

    /**
     * Persistent download quality preference store.
     */
    val downloadSettings: com.openmusic.app.data.settings.DownloadSettings by lazy {
        com.openmusic.app.data.settings.DownloadSettings(this)
    }

    /**
     * Persistent offline audio download manager (stored under `filesDir/offline_downloads`).
     */
    val offlineDownloadManager: com.openmusic.app.data.download.OfflineDownloadManager by lazy {
        com.openmusic.app.data.download.OfflineDownloadManager(
            context = this,
            streamResolver = streamResolver,
            okHttpClient = innerTubeClient.okHttpClient,
            appSettings = appSettings,
            downloadSettings = downloadSettings
        )
    }

    /**
     * Persistent listening history manager tracking playback frequency and recency.
     */
    val listeningHistoryManager: com.openmusic.app.data.history.ListeningHistoryManager by lazy {
        com.openmusic.app.data.history.ListeningHistoryManager(this)
    }

    /**
     * Persistent manager for user-liked songs (separate from listening history).
     */
    val likedSongsManager: com.openmusic.app.data.history.LikedSongsManager by lazy {
        com.openmusic.app.data.history.LikedSongsManager(this)
    }

    /**
     * Persistent search history manager tracking recent query terms.
     */
    val searchHistoryManager: com.openmusic.app.data.history.SearchHistoryManager by lazy {
        com.openmusic.app.data.history.SearchHistoryManager(this)
    }

    /**
     * Persistent appearance preference controlling the active OpenMusic theme.
     */
    val themeSettings: com.openmusic.app.data.settings.ThemeSettings by lazy {
        com.openmusic.app.data.settings.ThemeSettings(this)
    }

    /**
     * Persistent playback, quality, storage, device, car mode, and notification preferences.
     */
    val appSettings: AppSettings by lazy {
        AppSettings(this)
    }

    /**
     * Multi-provider lyrics repository (LRCLIB, SimpMusic, KuGou, YouTube Music)
     * with automatic fallback and offline disk caching.
     */
    val lyricsRepository: com.openmusic.app.data.lyrics.LyricsRepository by lazy {
        com.openmusic.app.data.lyrics.LyricsRepository(
            context = this,
            baseHttpClient = innerTubeClient.okHttpClient,
            innerTubeClient = innerTubeClient,
            appSettings = appSettings
        )
    }

    /**
     * Called when the application is starting, before any activity, service, or receiver objects
     * have been created.
     */
    override fun onCreate() {
        super.onCreate()
        instance = this

        if (BuildConfig.DEBUG) {
            Timber.plant(Timber.DebugTree())
        }

        // Initialize Zemer Cipher deobfuscation and player config engine on IO to keep main thread free
        CoroutineScope(Dispatchers.IO).launch {
            try {
                ZemerCipher.initialize(this@OpenMusicApplication, debugLogging = BuildConfig.DEBUG)
                Timber.tag("OM-App").i("Zemer Cipher initialized successfully")
                cipherService.prewarm()
                Timber.tag("OM-App").i("Cipher engine prewarmed successfully")
            } catch (e: Exception) {
                Timber.tag("OM-App").e(e, "Failed to initialize/prewarm Zemer Cipher")
            }
        }

        // Automatically track listening history as tracks are played
        listeningHistoryManager.startObserving(playbackManager, CoroutineScope(Dispatchers.IO + kotlinx.coroutines.SupervisorJob()))

        // Start network connectivity state monitor for dynamic DNS cache invalidation
        networkStateMonitor.start()
    }

    /**
     * Configures the shared Coil [ImageLoader] instance used for loading artwork throughout the app.
     *
     * Utilizes [NetworkClientProvider.sharedOkHttpClient] to benefit from resilient DNS and connection pooling.
     *
     * @return Configured [ImageLoader] instance.
     */
    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .okHttpClient { NetworkClientProvider.sharedOkHttpClient }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(appSettings.cacheLimitBytes())
                    .build()
            }
            .respectCacheHeaders(false)
            .crossfade(true)
            .build()
    }
}
