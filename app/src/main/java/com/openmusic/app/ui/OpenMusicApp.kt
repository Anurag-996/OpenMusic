package com.openmusic.app.ui

import android.os.Build
import androidx.compose.animation.*
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.openmusic.app.OpenMusicApplication
import com.openmusic.app.data.settings.ThemeSettings
import com.openmusic.app.domain.model.Album
import com.openmusic.app.domain.model.Song
import com.openmusic.app.navigation.Screen
import com.openmusic.app.ui.component.BottomNavBar
import com.openmusic.app.ui.component.MiniPlayer
import com.openmusic.app.ui.component.SongMenuSheet
import com.openmusic.app.ui.screen.content.AlbumScreen
import com.openmusic.app.ui.screen.content.ArtistScreen
import com.openmusic.app.ui.screen.content.LyricsScreen
import com.openmusic.app.ui.screen.content.PlaylistScreen
import com.openmusic.app.ui.screen.home.HomeScreen
import com.openmusic.app.ui.screen.home.HomeViewModel
import com.openmusic.app.ui.screen.library.LibraryScreen
import com.openmusic.app.ui.screen.mood.GenresScreen
import com.openmusic.app.ui.screen.mood.MoodCategoryScreen
import com.openmusic.app.ui.screen.mood.MoodsAndGenresScreen
import com.openmusic.app.ui.screen.mood.MoodsScreen
import com.openmusic.app.ui.screen.player.NowPlayingScreen
import com.openmusic.app.ui.screen.player.QueueScreen
import com.openmusic.app.ui.screen.search.SearchScreen
import com.openmusic.app.ui.screen.search.SearchViewModel
import com.openmusic.app.ui.screen.settings.SettingsAboutScreen
import com.openmusic.app.ui.screen.settings.SettingsAppearanceScreen
import com.openmusic.app.ui.screen.settings.SettingsCarModeScreen
import com.openmusic.app.ui.screen.settings.SettingsDataSaverScreen
import com.openmusic.app.ui.screen.settings.SettingsDevicesScreen
import com.openmusic.app.ui.screen.settings.SettingsExplicitScreen
import com.openmusic.app.ui.screen.settings.SettingsLicensesScreen
import com.openmusic.app.ui.screen.settings.SettingsLyricsScreen
import com.openmusic.app.ui.screen.settings.SettingsNotificationsScreen
import com.openmusic.app.ui.screen.settings.SettingsPlaybackScreen
import com.openmusic.app.ui.screen.settings.SettingsPrivacyScreen
import com.openmusic.app.ui.screen.settings.SettingsQualityScreen
import com.openmusic.app.ui.screen.settings.SettingsScreen
import com.openmusic.app.ui.screen.settings.SettingsStorageScreen

import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.openmusic.app.playback.PlaybackManager
import com.openmusic.app.repository.MusicRepository
import com.openmusic.app.ui.screen.player.NowPlayingSheet
import com.openmusic.app.ui.theme.OpenMusicTheme
import com.openmusic.app.ui.theme.DesignTokens
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * Root composable representing the primary user interface scaffold of OpenMusic.
 *
 * Hosts the top-level [NavHost], global [BottomNavBar], persistent [MiniPlayer],
 * and the sliding [NowPlayingSheet] overlay.
 *
 * @param navController The navigation controller managing app-wide backstack and transitions.
 */
@Composable
fun OpenMusicApp(
    navController: NavHostController = rememberNavController()
) {
    val app = OpenMusicApplication.instance
    val playbackManager = app.playbackManager
    val musicRepository = app.musicRepository

    // Only the track identity is needed by the navigation host. Collecting the
    // full playback status here would recompose every destination twice a second
    // while the position tracker runs, which shows up as jank during scrolling.
    val initialPlayingSongId = remember(playbackManager) {
        playbackManager.playbackStatus.value.currentSong?.id
    }
    val currentPlayingSongId by remember(playbackManager) {
        playbackManager.playbackStatus
            .map { it.currentSong?.id }
            .distinctUntilChanged()
    }.collectAsState(initial = initialPlayingSongId)
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    val isTopLevelDestination = currentRoute in listOf(
        Screen.Home.route,
        Screen.Search.route,
        Screen.Library.route,
        Screen.Settings.route
    )
    val isLyricsDestination = currentRoute == Screen.Lyrics.route

    // Full-screen Now Playing sheet expansion state (full-screen overlay)
    var isNowPlayingExpanded by rememberSaveable { mutableStateOf(false) }
    var fadeOutSheetForLyrics by remember { mutableStateOf(false) }

    val hasCurrentSong = currentPlayingSongId != null
    if (!hasCurrentSong && isNowPlayingExpanded) {
        isNowPlayingExpanded = false
    }

    // A low-intensity backdrop blur is only drawn on Android 12+. Older
    // devices keep the same translucent fallback without the blur layer.
    val liquidGlassEnabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val dockHazeState = rememberHazeState(blurEnabled = liquidGlassEnabled)

    val initialPlaybackError = remember(playbackManager) {
        playbackManager.playbackStatus.value.errorMessage
    }
    val playbackErrorMessage by remember(playbackManager) {
        playbackManager.playbackStatus
            .map { it.errorMessage }
            .distinctUntilChanged()
    }.collectAsState(initial = initialPlaybackError)
    val playbackSnackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(playbackErrorMessage) {
        val message = playbackErrorMessage
        if (!message.isNullOrBlank()) {
            playbackSnackbarHostState.currentSnackbarData?.dismiss()
            playbackSnackbarHostState.showSnackbar(
                message = message,
                duration = SnackbarDuration.Long
            )
        } else {
            playbackSnackbarHostState.currentSnackbarData?.dismiss()
        }
    }

    val listeningHistoryManager = app.listeningHistoryManager
    val likedSongsManager = app.likedSongsManager
    val likedSongIds by likedSongsManager.likedIdsFlow.collectAsState()
    val homeViewModel: HomeViewModel = viewModel(
        factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return HomeViewModel(
                    musicRepository = musicRepository,
                    listeningHistoryManager = listeningHistoryManager,
                    homeFeedCache = app.homeFeedCache,
                    appSettings = app.appSettings,
                    unplayableIdsLookup = { playbackManager.unplayableSongIds },
                    isMeteredLookup = { com.openmusic.app.network.NetworkStateMonitor.isMeteredConnection(app) }
                ) as T
            }
        }
    )
    val searchViewModel: SearchViewModel = viewModel(
        factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return SearchViewModel(
                    musicRepository = musicRepository,
                    searchHistoryManager = app.searchHistoryManager,
                    appSettings = app.appSettings,
                    unplayableIdsLookup = { playbackManager.unplayableSongIds }
                ) as T
            }
        }
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Full-bleed content behind the floating dock (this is what the
        // translucent MiniPlayer reveals); lists reserve dockClearance
        // at their ends so nothing hides underneath it.
        NavHost(
            navController = navController,
            startDestination = Screen.Home.route,
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (liquidGlassEnabled) Modifier.hazeSource(dockHazeState)
                    else Modifier
                )
        ) {
                composable(Screen.Home.route) {
                    HomeScreen(
                        viewModel = homeViewModel,
                        onSongClick = { song -> playbackManager.playSong(song, sourceLabel = "Home") },
                        onAlbumClick = { album -> navController.navigate(Screen.Album.createRoute(album.id)) },
                        onArtistClick = { artistId -> navController.navigate(Screen.Artist.createRoute(artistId)) },
                        onPlaylistClick = { playlist -> navController.navigate(Screen.Playlist.createRoute(playlist.id)) },
                        onMoodCategoryClick = { title, params ->
                            navController.navigate(Screen.MoodCategory.createRoute(title, params))
                        },
                        onExploreMoodsAndGenresClick = {
                            navController.navigate(Screen.MoodsAndGenres.route)
                        },
                        onProfileClick = {
                            navController.navigate(Screen.Settings.route)
                        },
                        onPlayNextClick = { song -> playbackManager.playNext(song) },
                        onAddToQueueClick = { song -> playbackManager.addToQueue(song) },
                        onPlayAllClick = { songs -> playbackManager.playQueue(songs, 0, sourceLabel = "Home") },
                        currentPlayingSongId = currentPlayingSongId,
                        likedSongIds = likedSongIds,
                        onToggleLike = { song -> likedSongsManager.toggleLike(song) }
                    )
                }

                composable(Screen.Search.route) {
                    SearchScreen(
                        viewModel = searchViewModel,
                        onSongClick = { song -> playbackManager.playSong(song, sourceLabel = "Search") },
                        onAlbumClick = { album -> navController.navigate(Screen.Album.createRoute(album.id)) },
                        onArtistClick = { artist -> navController.navigate(Screen.Artist.createRoute(artist.id)) },
                        onPlaylistClick = { playlist -> navController.navigate(Screen.Playlist.createRoute(playlist.id)) },
                        currentPlayingSongId = currentPlayingSongId,
                        likedSongIds = likedSongIds,
                        onToggleLike = { song -> likedSongsManager.toggleLike(song) },
                        onBackClick = { navController.popBackStack() }
                    )
                }

                composable(Screen.Library.route) {
                    val compactLibraryRows by app.themeSettings.compactLibraryRows.collectAsState()
                    LibraryScreen(
                        listeningHistoryManager = listeningHistoryManager,
                        onSongClick = { song -> playbackManager.playSong(song, sourceLabel = "Library") },
                        onPlaySongs = { songs -> playbackManager.playQueue(songs, 0, sourceLabel = "Library") },
                        onAlbumClick = { album -> navController.navigate(Screen.Album.createRoute(album.id)) },
                        onArtistClick = { artistId -> navController.navigate(Screen.Artist.createRoute(artistId)) },
                        currentPlayingSongId = currentPlayingSongId,
                        likedSongsManager = likedSongsManager,
                        onLikedSongsClick = { navController.navigate(Screen.LikedSongs.route) },
                        offlineDownloadManager = app.offlineDownloadManager,
                        onDownloadsClick = { navController.navigate(Screen.Downloads.route) },
                        compactRows = compactLibraryRows,
                        musicRepository = musicRepository,
                        onPlayNextClick = { song -> playbackManager.playNext(song) },
                        onAddToQueueClick = { song -> playbackManager.addToQueue(song) }
                    )
                }

                composable(Screen.LikedSongs.route) {
                    com.openmusic.app.ui.screen.library.LikedSongsScreen(
                        likedSongsManager = likedSongsManager,
                        onBackClick = { navController.popBackStack() },
                        onSongClick = { _, songs, index -> playbackManager.playQueue(songs, index, sourceLabel = "Liked Songs") },
                        onPlayAll = { songs, shuffle ->
                            if (songs.isNotEmpty()) {
                                playbackManager.setShuffleEnabled(shuffle)
                                val start = if (shuffle) kotlin.random.Random.nextInt(songs.size) else 0
                                playbackManager.playQueue(songs, start, sourceLabel = "Liked Songs")
                            }
                        },
                        onAlbumClick = { album -> navController.navigate(Screen.Album.createRoute(album.id)) },
                        onArtistClick = { artistId -> navController.navigate(Screen.Artist.createRoute(artistId)) },
                        currentPlayingSongId = currentPlayingSongId,
                        musicRepository = musicRepository,
                        onPlayNextClick = { song -> playbackManager.playNext(song) },
                        onAddToQueueClick = { song -> playbackManager.addToQueue(song) }
                    )
                }

                composable(Screen.Downloads.route) {
                    com.openmusic.app.ui.screen.library.DownloadsScreen(
                        offlineDownloadManager = app.offlineDownloadManager,
                        likedSongsManager = likedSongsManager,
                        onBackClick = { navController.popBackStack() },
                        onSongClick = { _, songs, index -> playbackManager.playQueue(songs, index, sourceLabel = "Downloads") },
                        onPlayAll = { songs, shuffle ->
                            if (songs.isNotEmpty()) {
                                playbackManager.setShuffleEnabled(shuffle)
                                val start = if (shuffle) kotlin.random.Random.nextInt(songs.size) else 0
                                playbackManager.playQueue(songs, start, sourceLabel = "Downloads")
                            }
                        },
                        onAlbumClick = { album -> navController.navigate(Screen.Album.createRoute(album.id)) },
                        onArtistClick = { artistId -> navController.navigate(Screen.Artist.createRoute(artistId)) },
                        currentPlayingSongId = currentPlayingSongId,
                        musicRepository = musicRepository,
                        onPlayNextClick = { song -> playbackManager.playNext(song) },
                        onAddToQueueClick = { song -> playbackManager.addToQueue(song) }
                    )
                }

                composable(
                    route = Screen.Settings.route,
                    exitTransition = {
                        if (targetState.destination.route?.startsWith("settings_") == true) {
                            slideOutHorizontally(tween(240, easing = FastOutSlowInEasing)) { (-it * 0.18f).toInt() }
                        } else null
                    },
                    popEnterTransition = {
                        if (initialState.destination.route?.startsWith("settings_") == true) {
                            slideInHorizontally(tween(240, easing = FastOutSlowInEasing)) { (-it * 0.18f).toInt() }
                        } else null
                    }
                ) {
                    SettingsScreen(
                        onBackClick = { navController.popBackStack() },
                        onNavigateRoute = { route -> navController.navigate(route) },
                        themeSettings = app.themeSettings,
                        appSettings = app.appSettings
                    )
                }

                settingsSubComposable(Screen.SettingsDataSaver.route) { focusKey ->
                    SettingsDataSaverScreen(
                        appSettings = app.appSettings,
                        themeSettings = app.themeSettings,
                        playbackManager = playbackManager,
                        onBackClick = { navController.popBackStack() },
                        focusKey = focusKey
                    )
                }

                settingsSubComposable(Screen.SettingsPlayback.route) { focusKey ->
                    SettingsPlaybackScreen(
                        appSettings = app.appSettings,
                        themeSettings = app.themeSettings,
                        playbackManager = playbackManager,
                        onBackClick = { navController.popBackStack() },
                        focusKey = focusKey
                    )
                }

                settingsSubComposable(Screen.SettingsLyrics.route) { focusKey ->
                    SettingsLyricsScreen(
                        appSettings = app.appSettings,
                        themeSettings = app.themeSettings,
                        onBackClick = { navController.popBackStack() },
                        focusKey = focusKey
                    )
                }

                settingsSubComposable(Screen.SettingsQuality.route) { focusKey ->
                    SettingsQualityScreen(
                        appSettings = app.appSettings,
                        themeSettings = app.themeSettings,
                        playbackManager = playbackManager,
                        onBackClick = { navController.popBackStack() },
                        focusKey = focusKey
                    )
                }

                settingsSubComposable(Screen.SettingsStorage.route) { focusKey ->
                    SettingsStorageScreen(
                        appSettings = app.appSettings,
                        themeSettings = app.themeSettings,
                        playbackManager = playbackManager,
                        onBackClick = { navController.popBackStack() },
                        focusKey = focusKey
                    )
                }

                settingsSubComposable(Screen.SettingsAppearance.route) { focusKey ->
                    SettingsAppearanceScreen(
                        themeSettings = app.themeSettings,
                        onBackClick = { navController.popBackStack() },
                        focusKey = focusKey
                    )
                }

                settingsSubComposable(Screen.SettingsExplicit.route) { focusKey ->
                    SettingsExplicitScreen(
                        appSettings = app.appSettings,
                        themeSettings = app.themeSettings,
                        onBackClick = { navController.popBackStack() },
                        focusKey = focusKey
                    )
                }

                settingsSubComposable(Screen.SettingsDevices.route) { focusKey ->
                    SettingsDevicesScreen(
                        appSettings = app.appSettings,
                        themeSettings = app.themeSettings,
                        onBackClick = { navController.popBackStack() },
                        focusKey = focusKey
                    )
                }

                settingsSubComposable(Screen.SettingsCarMode.route) { focusKey ->
                    SettingsCarModeScreen(
                        appSettings = app.appSettings,
                        themeSettings = app.themeSettings,
                        onBackClick = { navController.popBackStack() },
                        focusKey = focusKey
                    )
                }

                settingsSubComposable(Screen.SettingsNotifications.route) { focusKey ->
                    SettingsNotificationsScreen(
                        appSettings = app.appSettings,
                        themeSettings = app.themeSettings,
                        onBackClick = { navController.popBackStack() },
                        focusKey = focusKey
                    )
                }

                settingsSubComposable(Screen.SettingsPrivacy.route) { focusKey ->
                    SettingsPrivacyScreen(
                        listeningHistoryManager = listeningHistoryManager,
                        searchHistoryManager = app.searchHistoryManager,
                        appSettings = app.appSettings,
                        themeSettings = app.themeSettings,
                        onBackClick = { navController.popBackStack() },
                        focusKey = focusKey
                    )
                }

                settingsSubComposable(Screen.SettingsAbout.route) { focusKey ->
                    SettingsAboutScreen(
                        themeSettings = app.themeSettings,
                        onBackClick = { navController.popBackStack() },
                        onOpenLicensesClick = { navController.navigate(Screen.SettingsLicenses.createRoute(null)) },
                        focusKey = focusKey
                    )
                }

                settingsSubComposable(Screen.SettingsLicenses.route) {
                    SettingsLicensesScreen(
                        themeSettings = app.themeSettings,
                        onBackClick = { navController.popBackStack() }
                    )
                }

                // Backward-compatible route fallback if any component triggers Screen.NowPlaying
                composable(Screen.NowPlaying.route) {
                    LaunchedEffect(Unit) {
                        isNowPlayingExpanded = true
                        navController.popBackStack()
                    }
                }

            composable(Screen.Queue.route) {
                QueueDestination(
                    playbackManager = playbackManager,
                    onBackClick = { navController.popBackStack() }
                )
            }

            composable(
                route = Screen.Album.route,
                arguments = listOf(navArgument("albumId") { type = NavType.StringType })
            ) { backStackEntry ->
                val albumId = backStackEntry.arguments?.getString("albumId") ?: ""
                AlbumScreen(
                    albumId = albumId,
                    musicRepository = musicRepository,
                    onSongClick = { _, songs, index, albumTitle ->
                        playbackManager.playQueue(songs, index, sourceLabel = albumTitle)
                    },
                    onBackClick = { navController.popBackStack() },
                    currentPlayingSongId = currentPlayingSongId,
                    onPlayNextClick = { song -> playbackManager.playNext(song) },
                    onAddToQueueClick = { song -> playbackManager.addToQueue(song) },
                    onArtistClick = { id -> navController.navigate(Screen.Artist.createRoute(id)) }
                )
            }

            composable(
                route = Screen.Artist.route,
                arguments = listOf(navArgument("artistId") { type = NavType.StringType })
            ) { backStackEntry ->
                val artistId = backStackEntry.arguments?.getString("artistId") ?: ""
                ArtistScreen(
                    artistId = artistId,
                    musicRepository = musicRepository,
                    onSongClick = { song, artistName -> playbackManager.playSong(song, sourceLabel = artistName) },
                    onAlbumClick = { album -> navController.navigate(Screen.Album.createRoute(album.id)) },
                    onArtistClick = { id -> navController.navigate(Screen.Artist.createRoute(id)) },
                    onPlaylistClick = { playlist -> navController.navigate(Screen.Playlist.createRoute(playlist.id)) },
                    onShuffleClick = { songs, artistName -> playbackManager.playQueue(songs, 0, sourceLabel = artistName) },
                    onRadioClick = { songs, radioLabel -> playbackManager.playQueue(songs, 0, sourceLabel = radioLabel) },
                    onPlayNextClick = { song -> playbackManager.playNext(song) },
                    onAddToQueueClick = { song -> playbackManager.addToQueue(song) },
                    onBackClick = { navController.popBackStack() },
                    currentPlayingSongId = currentPlayingSongId
                )
            }

            composable(
                route = Screen.Playlist.route,
                arguments = listOf(navArgument("playlistId") { type = NavType.StringType })
            ) { backStackEntry ->
                val playlistId = backStackEntry.arguments?.getString("playlistId") ?: ""
                // Playlist only needs the transport flag, so keep the
                // high-frequency position updates out of this destination.
                val initialIsPlaying = remember(playbackManager) {
                    playbackManager.playbackStatus.value.isPlaying
                }
                val isPlaying by remember(playbackManager) {
                    playbackManager.playbackStatus
                        .map { it.isPlaying }
                        .distinctUntilChanged()
                }.collectAsState(initial = initialIsPlaying)
                PlaylistScreen(
                    playlistId = playlistId,
                    musicRepository = musicRepository,
                    onSongClick = { _, songs, index, playlistTitle ->
                        playbackManager.playQueue(songs, index, sourceLabel = playlistTitle)
                    },
                    onBackClick = { navController.popBackStack() },
                    currentPlayingSongId = currentPlayingSongId,
                    isPlaying = isPlaying,
                    onPlayNextClick = { song -> playbackManager.playNext(song) },
                    onAddToQueueClick = { song -> playbackManager.addToQueue(song) },
                    onArtistClick = { id -> navController.navigate(Screen.Artist.createRoute(id)) },
                    onAlbumClick = { album -> navController.navigate(Screen.Album.createRoute(album.id)) }
                )
            }

            composable(
                route = Screen.Lyrics.route,
                arguments = listOf(navArgument("songId") { type = NavType.StringType }),
                enterTransition = {
                    val enterEase = CubicBezierEasing(0.2f, 0f, 0f, 1f)
                    fadeIn(tween(260, easing = FastOutSlowInEasing)) +
                        slideInVertically(tween(340, easing = enterEase)) { (it * 0.10f).toInt() } +
                        scaleIn(initialScale = 0.95f, animationSpec = tween(340, easing = enterEase))
                },
                exitTransition = {
                    fadeOut(tween(180, easing = FastOutSlowInEasing))
                },
                popEnterTransition = {
                    fadeIn(tween(220, easing = FastOutSlowInEasing))
                },
                popExitTransition = {
                    val exitEase = CubicBezierEasing(0.4f, 0f, 1f, 1f)
                    fadeOut(tween(220, easing = FastOutSlowInEasing)) +
                        slideOutVertically(tween(280, easing = exitEase)) { (it * 0.08f).toInt() } +
                        scaleOut(targetScale = 0.96f, animationSpec = tween(280, easing = exitEase))
                }
            ) {
                // Only the track identity matters here; position ticks would
                // otherwise recompose the whole lyrics destination.
                val initialLyricsSong = remember(playbackManager) {
                    playbackManager.playbackStatus.value.currentSong
                }
                val lyricsSong by remember(playbackManager) {
                    playbackManager.playbackStatus
                        .map { it.currentSong }
                        .distinctUntilChanged()
                }.collectAsState(initial = initialLyricsSong)
                val lyricsPositionFlow = remember(playbackManager) {
                    playbackManager.playbackStatus
                        .map { it.currentPositionMs }
                        .distinctUntilChanged()
                }
                val lyricsIsPlayingFlow = remember(playbackManager) {
                    playbackManager.playbackStatus
                        .map { it.isPlaying }
                        .distinctUntilChanged()
                }
                LyricsScreen(
                    song = lyricsSong,
                    lyricsRepository = app.lyricsRepository,
                    appSettings = app.appSettings,
                    positionMsFlow = lyricsPositionFlow,
                    isPlayingFlow = lyricsIsPlayingFlow,
                    initialPositionMs = playbackManager.currentPositionMsSnapshot(),
                    initialIsPlaying = playbackManager.playbackStatus.value.isPlaying,
                    livePositionMsProvider = { playbackManager.currentPositionMsSnapshot() },
                    playbackSpeedProvider = { playbackManager.currentPlaybackSpeed() },
                    onSeekTo = { position -> playbackManager.seekTo(position) },
                    onBackClick = { navController.popBackStack() }
                )
            }

            composable(Screen.Moods.route) {
                MoodsScreen(
                    onCategoryClick = { title, params ->
                        navController.navigate(Screen.MoodCategory.createRoute(title, params))
                    },
                    onBackClick = { navController.popBackStack() }
                )
            }

            composable(Screen.Genres.route) {
                GenresScreen(
                    onCategoryClick = { title, params ->
                        navController.navigate(Screen.MoodCategory.createRoute(title, params))
                    },
                    onBackClick = { navController.popBackStack() }
                )
            }

            composable(Screen.MoodsAndGenres.route) {
                MoodsAndGenresScreen(
                    musicRepository = musicRepository,
                    onCategoryClick = { title, params ->
                        navController.navigate(Screen.MoodCategory.createRoute(title, params))
                    },
                    onBackClick = { navController.popBackStack() }
                )
            }

            composable(
                route = Screen.MoodCategory.route,
                arguments = listOf(
                    navArgument("categoryTitle") { type = NavType.StringType },
                    navArgument("params") {
                        type = NavType.StringType
                        defaultValue = ""
                        nullable = true
                    }
                )
            ) { backStackEntry ->
                val rawTitle = backStackEntry.arguments?.getString("categoryTitle") ?: ""
                val rawParams = backStackEntry.arguments?.getString("params") ?: ""
                val title = try { java.net.URLDecoder.decode(rawTitle, "UTF-8") } catch (_: Exception) { rawTitle }
                val params = try { java.net.URLDecoder.decode(rawParams, "UTF-8") } catch (_: Exception) { rawParams }

                MoodCategoryScreen(
                    categoryTitle = title,
                    params = params,
                    musicRepository = musicRepository,
                    onSongClick = { song -> playbackManager.playSong(song, sourceLabel = title.ifBlank { null }) },
                    onAlbumClick = { album -> navController.navigate(Screen.Album.createRoute(album.id)) },
                    onPlaylistClick = { playlist -> navController.navigate(Screen.Playlist.createRoute(playlist.id)) },
                    onBackClick = { navController.popBackStack() },
                    currentPlayingSongId = currentPlayingSongId
                )
            }
        }

        // Floating overlay dock: identical geometry to the Scaffold
        // bottomBar, now composited over full-bleed content so the
        // translucent MiniPlayer reveals scrolling content behind it.
        Column(
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
        // Persistent MiniPlayer docked above bottom navigation (hidden on full-screen Lyrics)
        AnimatedVisibility(
            visible = hasCurrentSong && !isLyricsDestination,
            enter = slideInVertically(
                initialOffsetY = { fullHeight -> fullHeight },
                animationSpec = androidx.compose.animation.core.tween(280, easing = androidx.compose.animation.core.FastOutSlowInEasing)
            ) + fadeIn(animationSpec = androidx.compose.animation.core.tween(220)),
            exit = slideOutVertically(
                targetOffsetY = { fullHeight -> fullHeight },
                animationSpec = androidx.compose.animation.core.tween(240, easing = androidx.compose.animation.core.FastOutSlowInEasing)
            ) + fadeOut(animationSpec = androidx.compose.animation.core.tween(180))
        ) {
            MiniPlayerHost(
                playbackManager = playbackManager,
                likedSongsManager = likedSongsManager,
                onClick = { isNowPlayingExpanded = true },
                hazeState = dockHazeState.takeIf { liquidGlassEnabled }
            )
        }

        if (isTopLevelDestination) {
            // Tight YouTube-style gap: no extra spacer between the floating
            // mini player and the navigation bar.
            BottomNavBar(
                currentRoute = currentRoute,
                hazeState = dockHazeState.takeIf { liquidGlassEnabled },
                onNavigate = { route ->
                    if (route != currentRoute) {
                        navController.navigate(route) {
                            popUpTo(Screen.Home.route) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
        } else if (!isLyricsDestination) {
            // System inset below the MiniPlayer (combines with MiniPlayer's 6.dp bottom padding = 10.dp).
            Spacer(modifier = Modifier.navigationBarsPadding().padding(bottom = 4.dp))
        }
        }

    // Full-screen Now Playing overlay sheet
    NowPlayingSheetHost(
        playbackManager = playbackManager,
        likedSongsManager = likedSongsManager,
        themeSettings = app.themeSettings,
        appSettings = app.appSettings,
        musicRepository = musicRepository,
        lyricsRepository = app.lyricsRepository,
        isExpanded = isNowPlayingExpanded && hasCurrentSong,
        fadeOutOnDismiss = fadeOutSheetForLyrics,
        onDismissFadeComplete = { fadeOutSheetForLyrics = false },
        onDismiss = {
            fadeOutSheetForLyrics = false
            isNowPlayingExpanded = false
        },
        onLyricsClick = { song ->
            fadeOutSheetForLyrics = true
            navController.navigate(Screen.Lyrics.createRoute(song.id))
            isNowPlayingExpanded = false
        },
        onArtistClick = { artistId ->
            isNowPlayingExpanded = false
            navController.navigate(Screen.Artist.createRoute(artistId))
        },
        onAlbumClick = { album ->
            isNowPlayingExpanded = false
            navController.navigate(Screen.Album.createRoute(album.id))
        }
    )

        SnackbarHost(
            hostState = playbackSnackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    bottom = when {
                        hasCurrentSong && isTopLevelDestination -> 156.dp
                        hasCurrentSong -> 104.dp
                        isTopLevelDestination -> 84.dp
                        else -> 16.dp
                    }
                )
        ) { snackbarData ->
            Snackbar(
                snackbarData = snackbarData,
                shape = RoundedCornerShape(12.dp),
                containerColor = OpenMusicTheme.colors.navSurface,
                contentColor = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

/**
 * Queue destination that owns its own playback-status collection.
 *
 * Keeping this here (instead of in [OpenMusicApp]) confines the twice-per-second
 * position updates to the queue itself and leaves the navigation host, currently
 * scrolling screens included, untouched.
 */
private data class QueueScreenState(
    val queue: List<Song>,
    val queueIndex: Int,
    val currentSong: Song?
)

@Composable
private fun QueueDestination(
    playbackManager: PlaybackManager,
    onBackClick: () -> Unit
) {
    val initialState = remember(playbackManager) {
        playbackManager.playbackStatus.value.let {
            QueueScreenState(it.queue, it.queueIndex, it.currentSong)
        }
    }
    // Position ticks are intentionally excluded: the queue only changes when
    // the track list or active index changes, so it must not recompose twice
    // a second while the user scrolls.
    val queueState by remember(playbackManager) {
        playbackManager.playbackStatus
            .map { QueueScreenState(it.queue, it.queueIndex, it.currentSong) }
            .distinctUntilChanged { old, new ->
                old.queue === new.queue &&
                    old.queueIndex == new.queueIndex &&
                    old.currentSong?.id == new.currentSong?.id
            }
    }.collectAsState(initial = initialState)

    QueueScreen(
        queue = queueState.queue,
        queueIndex = queueState.queueIndex,
        currentSong = queueState.currentSong,
        onSongClick = { index -> playbackManager.playQueueIndex(index) },
        onRemoveIndex = { index -> playbackManager.removeFromQueue(index) },
        onMoveIndex = { from, to -> playbackManager.moveQueueItem(from, to) },
        onBackClick = onBackClick
    )
}

private data class MiniPlayerState(
    val song: Song?,
    val isPlaying: Boolean,
    val totalDurationMs: Long
)

/**
 * MiniPlayer host that collects playback status locally so transient position
 * ticks do not invalidate the whole app scaffold.
 *
 * Position is passed as a separate [State] and read only by the progress line,
 * so the player chrome does not recompose on every tracker tick.
 */
@Composable
private fun MiniPlayerHost(
    playbackManager: PlaybackManager,
    likedSongsManager: com.openmusic.app.data.history.LikedSongsManager,
    onClick: () -> Unit,
    hazeState: dev.chrisbanes.haze.HazeState? = null
) {
    val initialState = remember(playbackManager) {
        playbackManager.playbackStatus.value.let {
            MiniPlayerState(it.currentSong, it.isPlaying, it.totalDurationMs)
        }
    }
    val initialPosition = remember(playbackManager) {
        playbackManager.playbackStatus.value.currentPositionMs
    }
    val playerState by remember(playbackManager) {
        playbackManager.playbackStatus
            .map { MiniPlayerState(it.currentSong, it.isPlaying, it.totalDurationMs) }
            .distinctUntilChanged()
    }.collectAsState(initial = initialState)
    val positionState = remember(playbackManager) {
        playbackManager.playbackStatus
            .map { it.currentPositionMs }
            .distinctUntilChanged()
    }.collectAsState(initial = initialPosition)
    val likedIds by likedSongsManager.likedIdsFlow.collectAsState()

    val song = playerState.song ?: return
    MiniPlayer(
        song = song,
        isPlaying = playerState.isPlaying,
        totalDurationMs = playerState.totalDurationMs,
        currentPositionMs = positionState,
        onPlayPauseClick = { playbackManager.togglePlayPause() },
        onSkipNextClick = { playbackManager.skipToNext() },
        onSkipPreviousClick = { playbackManager.skipToPrevious() },
        onClick = onClick,
        isLiked = song.id in likedIds,
        onToggleLike = { likedSongsManager.toggleLike(song) },
        hazeState = hazeState
    )
}

/**
 * Now Playing overlay host. Playback status is collected inside the overlay so
 * only the expanded player (plus its lightweight idle wrapper) reacts to
 * position updates.
 */
@Composable
private fun NowPlayingSheetHost(
    playbackManager: PlaybackManager,
    likedSongsManager: com.openmusic.app.data.history.LikedSongsManager,
    themeSettings: ThemeSettings,
    appSettings: com.openmusic.app.data.settings.AppSettings,
    musicRepository: MusicRepository,
    lyricsRepository: com.openmusic.app.data.lyrics.LyricsRepository,
    isExpanded: Boolean,
    fadeOutOnDismiss: Boolean = false,
    onDismissFadeComplete: () -> Unit = {},
    onDismiss: () -> Unit,
    onLyricsClick: (Song) -> Unit,
    onArtistClick: (String) -> Unit,
    onAlbumClick: (Album) -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val view = androidx.compose.ui.platform.LocalView.current
    val playbackStatus by playbackManager.playbackStatus.collectAsState()
    val likedIds by likedSongsManager.likedIdsFlow.collectAsState()
    val artworkStyle by themeSettings.nowPlayingArtworkStyle.collectAsState()
    val artworkGlowEnabled by themeSettings.subtleArtworkGlow.collectAsState()
    val is45Rpm by themeSettings.vinylRpm45.collectAsState()
    val spinInertia by themeSettings.spinInertia.collectAsState()
    val artworkScalePercent by themeSettings.mainPlayerArtworkPercent.collectAsState()
    val showAudioQualityBadges by themeSettings.showAudioQualityBadges.collectAsState()
    val pauseCanvasOnCellular by appSettings.dataSaverPauseCanvas.collectAsState()
    val carAuto by appSettings.carAuto.collectAsState()
    val carKeepAwake by appSettings.carKeepAwake.collectAsState()
    val carLargeTouch by appSettings.carLargeTouch.collectAsState()
    var isMetered by remember(isExpanded, pauseCanvasOnCellular) {
        mutableStateOf(com.openmusic.app.network.NetworkStateMonitor.isMeteredConnection(context))
    }
    var isBluetoothConnected by remember(isExpanded, carAuto) {
        mutableStateOf(com.openmusic.app.network.NetworkStateMonitor.isBluetoothAudioConnected(context))
    }
    DisposableEffect(isExpanded, pauseCanvasOnCellular, context) {
        if (!isExpanded || !pauseCanvasOnCellular) return@DisposableEffect onDispose {}
        val cm = context.applicationContext.getSystemService(android.content.Context.CONNECTIVITY_SERVICE)
            as? android.net.ConnectivityManager
        val callback = object : android.net.ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: android.net.Network) {
                isMetered = com.openmusic.app.network.NetworkStateMonitor.isMeteredConnection(context)
            }
            override fun onLost(network: android.net.Network) {
                isMetered = com.openmusic.app.network.NetworkStateMonitor.isMeteredConnection(context)
            }
            override fun onCapabilitiesChanged(
                network: android.net.Network,
                caps: android.net.NetworkCapabilities
            ) {
                isMetered = !caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
            }
        }
        runCatching {
            cm?.registerDefaultNetworkCallback(callback)
        }
        onDispose { runCatching { cm?.unregisterNetworkCallback(callback) } }
    }
    DisposableEffect(isExpanded, carAuto, context) {
        if (!isExpanded || !carAuto) return@DisposableEffect onDispose {}
        val am = context.applicationContext.getSystemService(android.content.Context.AUDIO_SERVICE)
            as? android.media.AudioManager
        val callback = object : android.media.AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out android.media.AudioDeviceInfo>?) {
                isBluetoothConnected = com.openmusic.app.network.NetworkStateMonitor.isBluetoothAudioConnected(context)
            }
            override fun onAudioDevicesRemoved(removedDevices: Array<out android.media.AudioDeviceInfo>?) {
                isBluetoothConnected = com.openmusic.app.network.NetworkStateMonitor.isBluetoothAudioConnected(context)
            }
        }
        runCatching { am?.registerAudioDeviceCallback(callback, null) }
        onDispose { runCatching { am?.unregisterAudioDeviceCallback(callback) } }
    }
    val pauseMotionOnCellular = pauseCanvasOnCellular && isMetered
    val isCarModeActive = carAuto && isBluetoothConnected

    DisposableEffect(isExpanded, isCarModeActive, carKeepAwake) {
        val prev = view.keepScreenOn
        if (isExpanded && isCarModeActive && carKeepAwake) {
            view.keepScreenOn = true
        }
        onDispose { view.keepScreenOn = prev }
    }
    val songId = playbackStatus.currentSong?.id
    val currentSongState = androidx.compose.runtime.rememberUpdatedState(playbackStatus.currentSong)
    val preferredLyricsProvider by appSettings.lyricsProvider.collectAsState()
    val lyricsKeepScreenAwake by appSettings.lyricsKeepScreenAwake.collectAsState()
    val lyricsFontPercent by appSettings.lyricsFontPercent.collectAsState()
    var menuSong by remember { mutableStateOf<Song?>(null) }

    // Fetch lyrics once per track (or when the user changes provider) while the player is open;
    // playback ticks must not re-trigger the request.
    val lyricsState by produceState(
        initialValue = LyricsUiState(),
        songId,
        isExpanded,
        preferredLyricsProvider,
        lyricsRepository
    ) {
        val song = currentSongState.value
        if (song == null || !isExpanded) {
            value = LyricsUiState()
            return@produceState
        }
        value = LyricsUiState(isLoading = true)
        value = LyricsUiState(result = lyricsRepository.getLyrics(song), isLoading = false)
    }

    NowPlayingSheet(
        isExpanded = isExpanded,
        playbackStatus = playbackStatus,
        onDismiss = onDismiss,
        onPlayPauseClick = { playbackManager.togglePlayPause() },
        onSkipNextClick = { playbackManager.skipToNext() },
        onSkipPreviousClick = { playbackManager.skipToPrevious() },
        onSeekTo = { position -> playbackManager.seekTo(position) },
        livePositionMsProvider = { playbackManager.currentPositionMsSnapshot() },
        onToggleShuffle = { playbackManager.toggleShuffle() },
        onToggleRepeat = { playbackManager.toggleRepeat() },
        onLyricsClick = {
            playbackStatus.currentSong?.let(onLyricsClick)
        },
        artworkStyle = artworkStyle,
        artworkGlowEnabled = artworkGlowEnabled && !pauseMotionOnCellular,
        is45Rpm = is45Rpm,
        spinInertia = spinInertia,
        artworkScalePercent = artworkScalePercent,
        pauseMotion = pauseMotionOnCellular,
        showAudioQualityBadges = showAudioQualityBadges,
        largeTouchControls = isCarModeActive && carLargeTouch,
        onToggleRpm = { themeSettings.setVinylRpm45(!is45Rpm) },
        lyricsResult = lyricsState.result,
        isLyricsLoading = lyricsState.isLoading,
        lyricsKeepScreenAwake = lyricsKeepScreenAwake,
        lyricsFontPercent = lyricsFontPercent,
        lyricsProvider = preferredLyricsProvider,
        onSelectLyricsProvider = { provider -> appSettings.setLyricsProvider(provider) },
        onQueueSongClick = { index -> playbackManager.playQueueIndex(index) },
        onMoveQueueItem = { from, to -> playbackManager.moveQueueItem(from, to) },
        onMenuClick = { menuSong = playbackStatus.currentSong },
        isLiked = songId != null && songId in likedIds,
        onToggleLike = {
            playbackStatus.currentSong?.let { likedSongsManager.toggleLike(it) }
        },
        fadeOutOnDismiss = fadeOutOnDismiss,
        onDismissFadeComplete = onDismissFadeComplete
    )

    SongMenuSheet(
        song = menuSong,
        onDismiss = { menuSong = null },
        isPlayingCurrent = menuSong?.id == songId,
        isLiked = menuSong?.let { it.id in likedIds } ?: false,
        onToggleLike = menuSong?.let { target -> { likedSongsManager.toggleLike(target) } },
        onPlay = { song -> playbackManager.playSong(song) },
        onPlayNext = { song -> playbackManager.playNext(song) },
        onAddToQueue = { song -> playbackManager.addToQueue(song) },
        onArtistClick = onArtistClick,
        onResolveArtist = { ref -> musicRepository.resolveArtistPreview(ref).getOrNull() },
        onAlbumClick = { song ->
            song.album?.let { ref ->
                onAlbumClick(
                    Album(
                        id = ref.id,
                        title = ref.title,
                        artists = song.artists,
                        artworkUrl = song.artworkUrl
                    )
                )
            }
        }
    )
}

/** Lyrics payload shown inside the expanded Now Playing stage. */
private data class LyricsUiState(
    val result: com.openmusic.app.data.lyrics.LyricsResult? = null,
    val isLoading: Boolean = false
)

/**
 * Registers a Settings sub-page route with an optional `focusKey` argument
 * and crisp 240ms right-to-left slide transitions matching the HTML layout.
 */
private fun NavGraphBuilder.settingsSubComposable(
    route: String,
    content: @Composable (focusKey: String?) -> Unit
) {
    composable(
        route = route,
        arguments = listOf(
            navArgument("focusKey") {
                type = NavType.StringType
                nullable = true
                defaultValue = null
            }
        ),
        enterTransition = {
            slideInHorizontally(tween(240, easing = FastOutSlowInEasing)) { it }
        },
        exitTransition = {
            slideOutHorizontally(tween(240, easing = FastOutSlowInEasing)) { -it / 5 }
        },
        popEnterTransition = {
            slideInHorizontally(tween(240, easing = FastOutSlowInEasing)) { -it / 5 }
        },
        popExitTransition = {
            slideOutHorizontally(tween(240, easing = FastOutSlowInEasing)) { it }
        }
    ) { backStackEntry ->
        val focusKey = backStackEntry.arguments?.getString("focusKey")
        content(focusKey)
    }
}
