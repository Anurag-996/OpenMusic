package com.openmusic.app.playback.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaStyleNotificationHelper
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import com.openmusic.app.MainActivity
import com.openmusic.app.OpenMusicApplication
import com.openmusic.app.R
import com.openmusic.app.data.settings.PlayerSettings
import com.openmusic.app.domain.model.RepeatMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import timber.log.Timber

/**
 * Background media playback & Android Auto library service for OpenMusic built on
 * AndroidX Media3 [MediaLibraryService].
 *
 * Responsibilities:
 * - Hosts and manages the active [MediaLibrarySession] linked to ExoPlayer.
 * - Exposes browsable Android Auto tabs (Home, Liked Songs, Recent, Queue), search/voice playback,
 *   media resumption, and a live Like/Unlike custom action button.
 * - Bridges lock screen and notification shade controls via [DefaultMediaNotificationProvider] and [MediaStyleNotificationHelper].
 * - Intercepts playlist navigation (Next / Previous) through a [ForwardingPlayer] adapter to route directly
 *   into [PlaybackManager]'s custom queue logic.
 * - Satisfies Android 14+ (API 34) foreground service requirements for [FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK].
 */
@OptIn(UnstableApi::class)
class OpenMusicPlaybackService : MediaLibraryService() {

    companion object {
        /** Notification channel ID dedicated to media playback controls. */
        const val CHANNEL_ID = "openmusic_playback_channel"

        /** Fixed notification ID for the single media playback notification. */
        private const val NOTIFICATION_ID = 1001

        private const val TAG = "OM-PlaybackService"

        /** Action used to transition the service into the foreground immediately upon playback request. */
        const val ACTION_START_FOREGROUND = "com.openmusic.app.action.START_FOREGROUND"

        /** Action used to refresh lock screen control visibility after the user changes Settings. */
        const val ACTION_REFRESH_LOCK_SCREEN = "com.openmusic.app.action.REFRESH_LOCK_SCREEN"

        /** Custom session commands toggled from Android Auto / media controls. */
        private const val ACTION_TOGGLE_LIKE = "com.openmusic.app.action.TOGGLE_LIKE"
        private const val ACTION_TOGGLE_SHUFFLE = "com.openmusic.app.action.TOGGLE_SHUFFLE"
        private const val ACTION_CYCLE_REPEAT = "com.openmusic.app.action.CYCLE_REPEAT"
        private val COMMAND_TOGGLE_LIKE = SessionCommand(ACTION_TOGGLE_LIKE, Bundle.EMPTY)
        private val COMMAND_TOGGLE_SHUFFLE = SessionCommand(ACTION_TOGGLE_SHUFFLE, Bundle.EMPTY)
        private val COMMAND_CYCLE_REPEAT = SessionCommand(ACTION_CYCLE_REPEAT, Bundle.EMPTY)

        /** Tracks whether this service is currently created and alive. */
        @Volatile
        var isRunning: Boolean = false
            private set

        fun refreshLockScreenVisibility(context: Context) {
            if (!isRunning) return
            runCatching {
                val intent = Intent(context, OpenMusicPlaybackService::class.java).apply {
                    action = ACTION_REFRESH_LOCK_SCREEN
                }
                context.startService(intent)
            }
        }
    }

    private var mediaSession: MediaLibrarySession? = null
    private var foregroundStarted: Boolean = false
    private lateinit var autoLibrary: AndroidAutoLibrary
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        foregroundStarted = false
        Timber.tag(TAG).d("OpenMusicPlaybackService created")
        createNotificationChannel()

        val app = application as OpenMusicApplication
        val playbackManager = app.playbackManager
        val likedSongsManager = app.likedSongsManager
        val listeningHistoryManager = app.listeningHistoryManager
        val player = playbackManager.exoPlayer

        autoLibrary = AndroidAutoLibrary(
            packageName = packageName,
            playbackManager = playbackManager,
            likedSongsManager = likedSongsManager,
            listeningHistoryManager = listeningHistoryManager,
            musicRepository = app.musicRepository,
            homeFeedCache = app.homeFeedCache,
            offlineDownloadManager = app.offlineDownloadManager,
            appSettings = app.appSettings
        )

        val sessionActivityIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            sessionActivityIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val forwardingPlayer = object : ForwardingPlayer(player) {
            override fun getAvailableCommands(): Player.Commands {
                return super.getAvailableCommands().buildUpon()
                    .add(Player.COMMAND_SEEK_TO_NEXT)
                    .add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                    .add(Player.COMMAND_SEEK_TO_PREVIOUS)
                    .add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                    .add(Player.COMMAND_SET_REPEAT_MODE)
                    .add(Player.COMMAND_SET_SHUFFLE_MODE)
                    .build()
            }

            override fun isCommandAvailable(command: Int): Boolean {
                return command == Player.COMMAND_SEEK_TO_NEXT ||
                        command == Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM ||
                        command == Player.COMMAND_SEEK_TO_PREVIOUS ||
                        command == Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM ||
                        command == Player.COMMAND_SET_REPEAT_MODE ||
                        command == Player.COMMAND_SET_SHUFFLE_MODE ||
                        super.isCommandAvailable(command)
            }

            override fun seekToNext() {
                playbackManager.skipToNext()
            }

            override fun seekToNextMediaItem() {
                playbackManager.skipToNext()
            }

            override fun seekToPrevious() {
                playbackManager.skipToPrevious()
            }

            override fun seekToPreviousMediaItem() {
                playbackManager.skipToPrevious()
            }

            override fun setRepeatMode(repeatMode: Int) {
                super.setRepeatMode(repeatMode)
                val domainMode = when (repeatMode) {
                    Player.REPEAT_MODE_ONE -> RepeatMode.ONE
                    Player.REPEAT_MODE_ALL -> RepeatMode.ALL
                    else -> RepeatMode.OFF
                }
                playbackManager.setRepeatMode(domainMode)
            }

            override fun setShuffleModeEnabled(shuffleModeEnabled: Boolean) {
                super.setShuffleModeEnabled(shuffleModeEnabled)
                playbackManager.setShuffleEnabled(shuffleModeEnabled)
            }
        }

        val libraryCallback = object : MediaLibrarySession.Callback {
            override fun onConnect(
                session: MediaSession,
                controller: MediaSession.ControllerInfo
            ): MediaSession.ConnectionResult {
                val base = super.onConnect(session, controller)
                val sessionCommands = base.availableSessionCommands.buildUpon()
                    .add(COMMAND_TOGGLE_LIKE)
                    .add(COMMAND_TOGGLE_SHUFFLE)
                    .add(COMMAND_CYCLE_REPEAT)
                    .build()
                val status = playbackManager.playbackStatus.value
                return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                    .setAvailableSessionCommands(sessionCommands)
                    .setAvailablePlayerCommands(base.availablePlayerCommands)
                    .setCustomLayout(
                        buildAutoCustomLayout(
                            currentSongId = status.currentSong?.id,
                            likedIds = likedSongsManager.likedIdsFlow.value,
                            shuffleEnabled = status.shuffleEnabled,
                            repeatMode = status.repeatMode
                        )
                    )
                    .build()
            }

            override fun onCustomCommand(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
                customCommand: SessionCommand,
                args: Bundle
            ): ListenableFuture<SessionResult> {
                val status = playbackManager.playbackStatus.value
                return when (customCommand.customAction) {
                    ACTION_TOGGLE_LIKE -> {
                        val currentSong = status.currentSong
                        if (currentSong != null) {
                            val isNowLiked = likedSongsManager.toggleLike(currentSong)
                            val updatedLikes = if (isNowLiked) {
                                likedSongsManager.likedIdsFlow.value + currentSong.id
                            } else {
                                likedSongsManager.likedIdsFlow.value - currentSong.id
                            }
                            session.setCustomLayout(
                                buildAutoCustomLayout(currentSong.id, updatedLikes, status.shuffleEnabled, status.repeatMode)
                            )
                        }
                        Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                    }
                    ACTION_TOGGLE_SHUFFLE -> {
                        playbackManager.toggleShuffle()
                        Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                    }
                    ACTION_CYCLE_REPEAT -> {
                        playbackManager.toggleRepeat()
                        Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                    }
                    else -> super.onCustomCommand(session, controller, customCommand, args)
                }
            }

            override fun onGetLibraryRoot(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                params: LibraryParams?
            ): ListenableFuture<LibraryResult<MediaItem>> {
                val isRecent = params?.isRecent == true
                Timber.tag(TAG).d("onGetLibraryRoot: pkg=%s isRecent=%b", browser.packageName, isRecent)
                return Futures.immediateFuture(
                    LibraryResult.ofItem(
                        autoLibrary.buildRootItem(isRecent = isRecent),
                        autoLibrary.buildRootLibraryParams()
                    )
                )
            }

            override fun onGetChildren(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                parentId: String,
                page: Int,
                pageSize: Int,
                params: LibraryParams?
            ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
                val future = SettableFuture.create<LibraryResult<ImmutableList<MediaItem>>>()
                serviceScope.launch {
                    try {
                        val items = autoLibrary.getChildren(parentId, page, pageSize)
                        future.set(
                            LibraryResult.ofItemList(
                                items,
                                autoLibrary.getChildrenLibraryParams(parentId)
                            )
                        )
                    } catch (e: Exception) {
                        Timber.tag(TAG).e(e, "Failed to load Android Auto children for %s", parentId)
                        future.set(LibraryResult.ofError(LibraryResult.RESULT_ERROR_IO))
                    }
                }
                return future
            }

            override fun onGetItem(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                mediaId: String
            ): ListenableFuture<LibraryResult<MediaItem>> {
                val future = SettableFuture.create<LibraryResult<MediaItem>>()
                serviceScope.launch {
                    try {
                        val item = autoLibrary.getItem(mediaId)
                        if (item != null) {
                            future.set(LibraryResult.ofItem(item, null))
                        } else {
                            future.set(LibraryResult.ofError(LibraryResult.RESULT_ERROR_BAD_VALUE))
                        }
                    } catch (e: Exception) {
                        Timber.tag(TAG).e(e, "Failed to fetch Android Auto item %s", mediaId)
                        future.set(LibraryResult.ofError(LibraryResult.RESULT_ERROR_IO))
                    }
                }
                return future
            }

            override fun onSearch(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                query: String,
                params: LibraryParams?
            ): ListenableFuture<LibraryResult<Void>> {
                val future = SettableFuture.create<LibraryResult<Void>>()
                serviceScope.launch {
                    try {
                        val results = autoLibrary.searchSongs(query)
                        session.notifySearchResultChanged(browser, query, results.size, params)
                        future.set(LibraryResult.ofVoid(params))
                    } catch (e: Exception) {
                        Timber.tag(TAG).e(e, "Android Auto search failed for '%s'", query)
                        future.set(LibraryResult.ofError(LibraryResult.RESULT_ERROR_IO))
                    }
                }
                return future
            }

            override fun onGetSearchResult(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                query: String,
                page: Int,
                pageSize: Int,
                params: LibraryParams?
            ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
                val future = SettableFuture.create<LibraryResult<ImmutableList<MediaItem>>>()
                serviceScope.launch {
                    try {
                        val cached = autoLibrary.getCachedSearchResults(page, pageSize)
                        val result = if (cached.isNotEmpty() || page > 0) {
                            cached
                        } else {
                            autoLibrary.searchSongs(query)
                            autoLibrary.getCachedSearchResults(page, pageSize)
                        }
                        future.set(LibraryResult.ofItemList(result, params))
                    } catch (e: Exception) {
                        Timber.tag(TAG).e(e, "Failed to get Android Auto search results for '%s'", query)
                        future.set(LibraryResult.ofError(LibraryResult.RESULT_ERROR_IO))
                    }
                }
                return future
            }

            override fun onSetMediaItems(
                mediaSession: MediaSession,
                controller: MediaSession.ControllerInfo,
                mediaItems: MutableList<MediaItem>,
                startIndex: Int,
                startPositionMs: Long
            ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
                val first = mediaItems.firstOrNull()
                    ?: return super.onSetMediaItems(mediaSession, controller, mediaItems, startIndex, startPositionMs)

                // Already resolved playable HTTP URI — leave untouched
                if (first.localConfiguration?.uri != null) {
                    return super.onSetMediaItems(mediaSession, controller, mediaItems, startIndex, startPositionMs)
                }

                val future = SettableFuture.create<MediaSession.MediaItemsWithStartPosition>()
                serviceScope.launch {
                    try {
                        val searchQuery = first.requestMetadata.searchQuery?.trim()
                        val resolvedQueueAndIndex = if (!searchQuery.isNullOrEmpty()) {
                            val matches = autoLibrary.searchSongs(searchQuery)
                            if (matches.isNotEmpty()) listOf(matches.first()) to 0 else null
                        } else {
                            val targetId = mediaItems.getOrNull(startIndex)?.mediaId ?: first.mediaId
                            autoLibrary.resolveQueueForMediaId(targetId)
                        }

                        if (resolvedQueueAndIndex == null) {
                            future.setException(IllegalArgumentException("Track not found for Android Auto playback"))
                            return@launch
                        }

                        val (songs, index) = resolvedQueueAndIndex
                        val isRadio = !searchQuery.isNullOrEmpty()
                        val playable = playbackManager.preparePlayableItemForAuto(
                            songs = songs,
                            startIndex = index,
                            isRadio = isRadio
                        )
                        if (playable != null) {
                            future.set(MediaSession.MediaItemsWithStartPosition(listOf(playable), 0, C.TIME_UNSET))
                        } else {
                            future.setException(IllegalStateException("Unable to resolve stream"))
                        }
                    } catch (e: Exception) {
                        Timber.tag(TAG).e(e, "Failed to handle Android Auto onSetMediaItems")
                        future.setException(e)
                    }
                }
                return future
            }

            override fun onPlaybackResumption(
                mediaSession: MediaSession,
                controller: MediaSession.ControllerInfo
            ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
                val resumeSong = autoLibrary.getResumptionSong()
                    ?: return Futures.immediateFailedFuture(IllegalStateException("No track to resume"))
                val future = SettableFuture.create<MediaSession.MediaItemsWithStartPosition>()
                serviceScope.launch {
                    try {
                        val playable = playbackManager.preparePlayableItemForAuto(
                            songs = listOf(resumeSong),
                            startIndex = 0,
                            isRadio = true
                        )
                        if (playable != null) {
                            future.set(MediaSession.MediaItemsWithStartPosition(listOf(playable), 0, C.TIME_UNSET))
                        } else {
                            future.setException(IllegalStateException("Unable to resume track"))
                        }
                    } catch (e: Exception) {
                        Timber.tag(TAG).e(e, "Failed to resume Android Auto playback")
                        future.setException(e)
                    }
                }
                return future
            }
        }

        mediaSession = MediaLibrarySession.Builder(this, forwardingPlayer, libraryCallback)
            .setSessionActivity(pendingIntent)
            .build()

        addSession(mediaSession!!)

        // Keep Android Auto custom buttons (Heart, Shuffle, Repeat) & folder counts synced reactively.
        serviceScope.launch {
            combine(
                playbackManager.playbackStatus
                    .map { Triple(it.currentSong?.id, it.shuffleEnabled, it.repeatMode) }
                    .distinctUntilChanged(),
                likedSongsManager.likedIdsFlow
            ) { (songId, shuffleEnabled, repeatMode), likedIds ->
                buildAutoCustomLayout(songId, likedIds, shuffleEnabled, repeatMode)
            }.collect { layout ->
                mediaSession?.setCustomLayout(layout)
            }
        }
        serviceScope.launch {
            likedSongsManager.likedIdsFlow
                .map { it.size to it.firstOrNull() }
                .distinctUntilChanged()
                .collect {
                    mediaSession?.notifyChildrenChanged(
                        AndroidAutoLibrary.TAB_LIKED_ID,
                        likedSongsManager.likedFlow.value.size,
                        null
                    )
                }
        }
        serviceScope.launch {
            listeningHistoryManager.historyFlow
                .map { it.size to it.firstOrNull()?.song?.id }
                .distinctUntilChanged()
                .collect { (size, _) ->
                    mediaSession?.notifyChildrenChanged(AndroidAutoLibrary.TAB_RECENT_ID, size, null)
                }
        }
        serviceScope.launch {
            playbackManager.playbackStatus
                .map { it.queue.size to it.queue.firstOrNull()?.id }
                .distinctUntilChanged()
                .collect { (size, _) ->
                    mediaSession?.notifyChildrenChanged(AndroidAutoLibrary.TAB_QUEUE_ID, size, null)
                }
        }

        val defaultProvider = DefaultMediaNotificationProvider.Builder(this)
            .setChannelId(CHANNEL_ID)
            .setNotificationId(NOTIFICATION_ID)
            .build().apply {
                setSmallIcon(R.drawable.ic_stat_openmusic)
            }
        val visibilityAwareProvider = object : androidx.media3.session.MediaNotification.Provider {
            override fun createNotification(
                mediaSession: MediaSession,
                customLayout: com.google.common.collect.ImmutableList<androidx.media3.session.CommandButton>,
                actionFactory: androidx.media3.session.MediaNotification.ActionFactory,
                onNotificationChangedCallback: androidx.media3.session.MediaNotification.Provider.Callback
            ): androidx.media3.session.MediaNotification {
                val mediaNotification = defaultProvider.createNotification(
                    mediaSession,
                    customLayout,
                    actionFactory,
                    onNotificationChangedCallback
                )
                val showOnLockScreen = com.openmusic.app.data.settings.AppSettings.isLockScreenControlsEnabled(this@OpenMusicPlaybackService)
                mediaNotification.notification.visibility = if (showOnLockScreen) {
                    androidx.core.app.NotificationCompat.VISIBILITY_PUBLIC
                } else {
                    androidx.core.app.NotificationCompat.VISIBILITY_SECRET
                }
                return mediaNotification
            }

            override fun handleCustomCommand(
                session: MediaSession,
                action: String,
                extras: android.os.Bundle
            ): Boolean = defaultProvider.handleCustomCommand(session, action, extras)
        }
        setMediaNotificationProvider(visibilityAwareProvider)

        setListener(object : Listener {
            override fun onForegroundServiceStartNotAllowedException() {
                Timber.tag(TAG).w("Foreground service start not allowed by system")
            }
        })
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Timber.tag(TAG).d("onStartCommand: action=%s, flags=%d, startId=%d", intent?.action, flags, startId)
        when (intent?.action) {
            ACTION_START_FOREGROUND -> {
                if (!foregroundStarted) {
                    startInitialForegroundNotification()
                }
            }
            ACTION_REFRESH_LOCK_SCREEN -> {
                val session = mediaSession
                val playbackManager = (application as OpenMusicApplication).playbackManager
                if (session != null) {
                    onUpdateNotification(session, playbackManager.isPlaybackActiveOrTransitioning())
                }
            }
        }
        return super.onStartCommand(intent, flags, startId)
    }

    override fun onUpdateNotification(session: MediaSession, startInForegroundRequired: Boolean) {
        val playbackManager = (application as OpenMusicApplication).playbackManager
        // Keep the service promoted to foreground during asynchronous track transitions
        // (STATE_ENDED -> resolveStream -> prepare) so Doze/Android 12+ cannot drop it.
        val keepForeground = startInForegroundRequired || playbackManager.isTransitioning
        if (keepForeground) {
            foregroundStarted = true
        }
        super.onUpdateNotification(session, keepForeground)
    }

    /**
     * Posts an initial foreground notification immediately upon service start to fulfill
     * Android foreground service execution requirements before Media3 posts its first playback notification.
     */
    private fun startInitialForegroundNotification() {
        try {
            val sessionActivityIntent = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                this,
                0,
                sessionActivityIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )

            val session = mediaSession ?: return
            val song = (application as OpenMusicApplication).playbackManager.playbackStatus.value.currentSong
            val title = song?.title?.takeIf { it.isNotBlank() } ?: "OpenMusic"
            val artist = song?.artistNames?.takeIf { it.isNotBlank() } ?: "Loading..."

            val lockVisibility = if (com.openmusic.app.data.settings.AppSettings.isLockScreenControlsEnabled(this)) {
                androidx.core.app.NotificationCompat.VISIBILITY_PUBLIC
            } else {
                androidx.core.app.NotificationCompat.VISIBILITY_SECRET
            }
            val notification = androidx.core.app.NotificationCompat.Builder(this, CHANNEL_ID)
                .setStyle(MediaStyleNotificationHelper.MediaStyle(session))
                .setContentTitle(title)
                .setContentText(artist)
                .setSmallIcon(R.drawable.ic_stat_openmusic)
                .setContentIntent(pendingIntent)
                .setOngoing(true)
                .setVisibility(lockVisibility)
                .setPriority(androidx.core.app.NotificationCompat.PRIORITY_LOW)
                .build()

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                androidx.core.app.ServiceCompat.startForeground(
                    this,
                    NOTIFICATION_ID,
                    notification,
                    android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                )
            } else {
                androidx.core.app.ServiceCompat.startForeground(
                    this,
                    NOTIFICATION_ID,
                    notification,
                    0
                )
            }
            foregroundStarted = true
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Error starting initial foreground notification")
        }
    }

    private fun buildAutoCustomLayout(
        currentSongId: String?,
        likedIds: Set<String>,
        shuffleEnabled: Boolean,
        repeatMode: RepeatMode
    ): ImmutableList<CommandButton> {
        if (currentSongId == null) return ImmutableList.of()
        val isLiked = currentSongId in likedIds
        val likeButton = CommandButton.Builder()
            .setDisplayName(if (isLiked) "Remove from Liked Songs" else "Like song")
            .setIconResId(if (isLiked) R.drawable.ic_aa_favorite_filled else R.drawable.ic_aa_favorite_border)
            .setSessionCommand(COMMAND_TOGGLE_LIKE)
            .build()
        val shuffleButton = CommandButton.Builder()
            .setDisplayName(if (shuffleEnabled) "Shuffle on" else "Shuffle off")
            .setIconResId(if (shuffleEnabled) R.drawable.ic_aa_shuffle else R.drawable.ic_aa_shuffle_off)
            .setSessionCommand(COMMAND_TOGGLE_SHUFFLE)
            .build()
        val repeatIcon = when (repeatMode) {
            RepeatMode.OFF -> R.drawable.ic_aa_repeat_off
            RepeatMode.ALL -> R.drawable.ic_aa_repeat
            RepeatMode.ONE -> R.drawable.ic_aa_repeat_one
        }
        val repeatLabel = when (repeatMode) {
            RepeatMode.OFF -> "Repeat off"
            RepeatMode.ALL -> "Repeat all"
            RepeatMode.ONE -> "Repeat one"
        }
        val repeatButton = CommandButton.Builder()
            .setDisplayName(repeatLabel)
            .setIconResId(repeatIcon)
            .setSessionCommand(COMMAND_CYCLE_REPEAT)
            .build()
        return ImmutableList.of(likeButton, shuffleButton, repeatButton)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? {
        return mediaSession
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val name = "OpenMusic Playback"
            val descriptionText = "Music playback controls and information"
            val importance = NotificationManager.IMPORTANCE_LOW
            val channel = NotificationChannel(CHANNEL_ID, name, importance).apply {
                description = descriptionText
                setShowBadge(false)
            }
            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val playbackManager = (application as OpenMusicApplication).playbackManager
        if (PlayerSettings.isStopOnTaskClear(this)) {
            Timber.tag(TAG).d("Task removed with stop-on-clear enabled: pausing and stopping service")
            runCatching { playbackManager.pausePlayback() }
            stopSelf()
            return
        }
        // Keep playing if active or resolving the next track; Media3's default
        // super.onTaskRemoved() calls stopSelf() whenever player state is momentarily
        // STATE_ENDED or transitioning in the background.
        if (!playbackManager.isPlaybackActiveOrTransitioning()) {
            super.onTaskRemoved(rootIntent)
        }
    }

    override fun onDestroy() {
        Timber.tag(TAG).d("OpenMusicPlaybackService destroyed")
        isRunning = false
        foregroundStarted = false
        serviceScope.cancel()
        mediaSession?.run {
            removeSession(this)
            release()
            mediaSession = null
        }
        super.onDestroy()
    }
}
