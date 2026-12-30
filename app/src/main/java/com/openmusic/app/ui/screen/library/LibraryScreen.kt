package com.openmusic.app.ui.screen.library

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.openmusic.app.data.history.ListeningHistoryManager
import com.openmusic.app.domain.model.Album
import com.openmusic.app.domain.model.Artist
import com.openmusic.app.domain.model.ArtistRef
import com.openmusic.app.domain.model.Song
import com.openmusic.app.repository.MusicRepository
import com.openmusic.app.ui.component.AnimatedEqualizerWave
import com.openmusic.app.ui.component.SongMenuSheet
import com.openmusic.app.ui.theme.DesignTokens
import com.openmusic.app.ui.theme.OpenMusicTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val LibraryRail = 10.dp

/**
 * Spotify-style Library derived from real listening history:
 * - Strict 10.dp horizontal rail matching Home, Album, Artist, and Playlist
 * - 2x2 mosaic covers and persistent pin indicators on smart playlists
 * - Cached real artist portraits (never borrowing song covers once resolved)
 * - Sort bottom sheet, flush borderless search drawer with BackHandler
 * - Full SongMenuSheet on long-press and overflow button
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    listeningHistoryManager: ListeningHistoryManager,
    onSongClick: (Song) -> Unit,
    onPlaySongs: (List<Song>) -> Unit,
    onAlbumClick: (Album) -> Unit,
    onArtistClick: (String) -> Unit,
    currentPlayingSongId: String?,
    likedSongsManager: com.openmusic.app.data.history.LikedSongsManager? = null,
    onLikedSongsClick: () -> Unit = {},
    offlineDownloadManager: com.openmusic.app.data.download.OfflineDownloadManager? = null,
    onDownloadsClick: () -> Unit = {},
    compactRows: Boolean = false,
    musicRepository: MusicRepository? = null,
    onPlayNextClick: (Song) -> Unit = {},
    onAddToQueueClick: (Song) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val history by listeningHistoryManager.historyFlow.collectAsState()
    val likedRecords = likedSongsManager?.likedFlow?.collectAsState()?.value ?: emptyList()
    val likedSongs = remember(likedRecords) { likedRecords.map { it.song } }
    val likedIds = remember(likedRecords) { likedRecords.mapTo(HashSet(likedRecords.size)) { it.song.id } }
    val downloadedRecords = offlineDownloadManager?.downloadsFlow?.collectAsState()?.value ?: emptyList()
    val downloadedSongs = remember(downloadedRecords) { downloadedRecords.map { it.song } }
    val downloadedBytes = remember(downloadedRecords) { downloadedRecords.sumOf { it.sizeBytes } }
    val snapshot = remember(history) { buildLibrarySnapshot(history) }
    val focusManager = LocalFocusManager.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val searchFocusRequester = remember { FocusRequester() }

    var isSearchOpen by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var categoryIndex by rememberSaveable { mutableIntStateOf(0) }
    var sortIndex by rememberSaveable { mutableIntStateOf(0) }
    var isGridView by rememberSaveable { mutableStateOf(false) }
    var isSearchFocused by remember { mutableStateOf(false) }
    var showSortSheet by remember { mutableStateOf(false) }
    var menuSong by remember { mutableStateOf<Song?>(null) }
    var resolvedArtistPreviews by remember { mutableStateOf<Map<String, Artist?>>(emptyMap()) }

    val category = LibraryCategory.entries[categoryIndex]
    val sort = LibrarySortMode.entries[sortIndex]

    BackHandler(enabled = isSearchOpen) {
        isSearchOpen = false
        query = ""
        focusManager.clearFocus()
    }

    LaunchedEffect(isSearchOpen) {
        if (isSearchOpen) {
            delay(120)
            searchFocusRequester.requestFocus()
        }
    }

    // Resolve up to 12 missing artist portraits in parallel (reusing the 7-day disk cache).
    val artistCacheKeys = remember(snapshot.artists) {
        snapshot.artists.take(12).joinToString("|") { "${it.id}:${it.name}" }
    }
    LaunchedEffect(artistCacheKeys, musicRepository) {
        val repo = musicRepository ?: return@LaunchedEffect
        val pending = snapshot.artists.take(12).filter { artist ->
            val key = libraryArtistKey(artist.id, artist.name)
            !resolvedArtistPreviews.containsKey(key) &&
                repo.cachedArtistPreview(ArtistRef(artist.id, artist.name)) == null
        }
        pending.forEach { artist ->
            val key = libraryArtistKey(artist.id, artist.name)
            launch {
                val preview = repo.resolveArtistPreview(ArtistRef(artist.id, artist.name)).getOrNull()
                resolvedArtistPreviews = resolvedArtistPreviews + (key to preview)
            }
        }
    }

    val openMenu: (Song) -> Unit = { song ->
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        menuSong = song
    }

    val entries = remember(
        snapshot,
        likedSongs,
        downloadedSongs,
        downloadedBytes,
        category,
        sort,
        query,
        currentPlayingSongId,
        resolvedArtistPreviews,
        musicRepository
    ) {
        buildLibraryEntries(
            snapshot = snapshot,
            likedSongs = likedSongs,
            downloadedSongs = downloadedSongs,
            downloadedBytes = downloadedBytes,
            category = category,
            sort = sort,
            query = query,
            currentPlayingSongId = currentPlayingSongId,
            resolvedArtistPreviews = resolvedArtistPreviews,
            cachedArtistLookup = { ref -> musicRepository?.cachedArtistPreview(ref) }
        )
    }

    val handleEntryClick: (LibraryEntry) -> Unit = { entry ->
        focusManager.clearFocus()
        when (entry.kind) {
            LibraryEntryKind.LIKED -> onLikedSongsClick()
            LibraryEntryKind.DOWNLOADS -> onDownloadsClick()
            LibraryEntryKind.RECENT -> if (entry.songs.isNotEmpty()) onPlaySongs(entry.songs)
            LibraryEntryKind.SONG -> entry.songs.firstOrNull()?.let(onSongClick)
            LibraryEntryKind.ALBUM -> entry.album?.let(onAlbumClick)
            LibraryEntryKind.ARTIST -> {
                val rawId = entry.artistId.orEmpty()
                if (rawId.startsWith("UC")) {
                    onArtistClick(rawId)
                } else if (musicRepository != null) {
                    scope.launch {
                        val resolvedId = musicRepository.resolveArtistId(entry.title).getOrNull()
                        resolvedId?.let(onArtistClick)
                    }
                }
            }
        }
    }

    val header: @Composable () -> Unit = {
        LibraryMasthead(
            isSearchOpen = isSearchOpen,
            onSearchToggle = {
                isSearchOpen = !isSearchOpen
                if (!isSearchOpen) {
                    query = ""
                    focusManager.clearFocus()
                }
            },
            isGridView = isGridView,
            onViewToggle = { isGridView = !isGridView },
            searchField = {
                LibrarySearchDrawer(
                    visible = isSearchOpen,
                    query = query,
                    isFocused = isSearchFocused,
                    focusRequester = searchFocusRequester,
                    onQueryChange = {
                        query = it
                        categoryIndex = LibraryCategory.ALL.ordinal
                    },
                    onFocusChanged = { isSearchFocused = it },
                    onClear = {
                        query = ""
                        focusManager.clearFocus()
                    },
                    onSearchAction = { focusManager.clearFocus() }
                )
            },
            pills = {
                LibraryCategoryPills(
                    selected = category,
                    onSelect = { categoryIndex = it.ordinal }
                )
            },
            sortStrip = {
                LibrarySortStrip(
                    sort = sort,
                    count = entries.size,
                    onSortClick = { showSortSheet = true }
                )
            }
        )
    }

    if (isGridView) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = modifier
                .fillMaxSize()
                .background(OpenMusicTheme.colors.background)
                .statusBarsPadding(),
            contentPadding = PaddingValues(
                top = 18.dp,
                bottom = DesignTokens.Layout.dockClearance
            ),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "library_header", span = { GridItemSpan(maxLineSpan) }) {
                header()
            }

            if (entries.isEmpty()) {
                item(key = "library_empty", span = { GridItemSpan(maxLineSpan) }) {
                    LibraryEmptyState(
                        hasHistory = snapshot.songs.isNotEmpty(),
                        hasQuery = query.isNotBlank()
                    )
                }
            } else {
                gridItemsIndexed(entries, key = { _, entry -> "grid_${entry.id}" }) { index, entry ->
                    LibraryGridItem(
                        entry = entry,
                        modifier = Modifier.padding(
                            start = if (index % 2 == 0) LibraryRail else 0.dp,
                            end = if (index % 2 == 1) LibraryRail else 0.dp
                        ),
                        onClick = { handleEntryClick(entry) },
                        onLongClick = if (entry.kind == LibraryEntryKind.SONG) {
                            { entry.songs.firstOrNull()?.let(openMenu) }
                        } else null
                    )
                }
            }
        }
    } else {
        LazyColumn(
            modifier = modifier
                .fillMaxSize()
                .background(OpenMusicTheme.colors.background)
                .statusBarsPadding(),
            contentPadding = PaddingValues(
                top = 18.dp,
                bottom = DesignTokens.Layout.dockClearance
            )
        ) {
            item(key = "library_header", contentType = "library_header") {
                header()
            }

            if (entries.isEmpty()) {
                item(key = "library_empty", contentType = "library_empty") {
                    LibraryEmptyState(
                        hasHistory = snapshot.songs.isNotEmpty(),
                        hasQuery = query.isNotBlank()
                    )
                }
            } else {
                items(entries, key = { "list_${it.id}" }, contentType = { "library_row" }) { entry ->
                    LibraryListRow(
                        entry = entry,
                        compact = compactRows,
                        onClick = { handleEntryClick(entry) },
                        onLongClick = if (entry.kind == LibraryEntryKind.SONG) {
                            { entry.songs.firstOrNull()?.let(openMenu) }
                        } else null,
                        onPlayClick = if (entry.pinned && entry.songs.isNotEmpty()) {
                            { onPlaySongs(entry.songs) }
                        } else null,
                        onMoreClick = if (entry.kind == LibraryEntryKind.SONG) {
                            { entry.songs.firstOrNull()?.let(openMenu) }
                        } else null
                    )
                }
            }
        }
    }

    if (showSortSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showSortSheet = false },
            sheetState = sheetState,
            containerColor = OpenMusicTheme.colors.surface,
            dragHandle = null
        ) {
            LibrarySortSheetContent(
                selected = sort,
                onSelect = { chosen ->
                    sortIndex = chosen.ordinal
                    showSortSheet = false
                }
            )
        }
    }

    SongMenuSheet(
        song = menuSong,
        onDismiss = { menuSong = null },
        isPlayingCurrent = menuSong?.id == currentPlayingSongId,
        isLiked = menuSong?.let { it.id in likedIds } ?: false,
        onToggleLike = if (likedSongsManager != null && menuSong != null) {
            val target = menuSong!!
            { likedSongsManager.toggleLike(target) }
        } else null,
        onPlay = { song -> onSongClick(song) },
        onPlayNext = onPlayNextClick,
        onAddToQueue = onAddToQueueClick,
        onArtistClick = onArtistClick,
        onResolveArtist = if (musicRepository != null) {
            { ref -> musicRepository.resolveArtistPreview(ref).getOrNull() }
        } else null,
        onResolveDuration = if (musicRepository != null) {
            { id -> musicRepository.resolveSongDuration(id).getOrNull() }
        } else null,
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

private fun libraryArtistKey(id: String?, name: String): String {
    val cleanId = id?.trim().orEmpty()
    return if (cleanId.startsWith("UC")) cleanId else name.trim().lowercase()
}

/** Categories the real listening library can actually populate. */
private enum class LibraryCategory(val label: String) {
    ALL("All"),
    PLAYLISTS("Playlists"),
    SONGS("Songs"),
    ALBUMS("Albums"),
    ARTISTS("Artists")
}

/** Sorting choices exposed by the sort bottom sheet. */
private enum class LibrarySortMode(val label: String, val subtitle: String) {
    RECENT("Recently Added", "Newest listening first"),
    MOST_PLAYED("Most Played", "Highest play count first"),
    TITLE("A–Z", "Alphabetical order")
}

private enum class LibraryEntryKind { LIKED, DOWNLOADS, RECENT, SONG, ALBUM, ARTIST }

private data class LibraryEntry(
    val id: String,
    val kind: LibraryEntryKind,
    val title: String,
    val creator: String,
    val meta: String,
    val artworkUrl: String?,
    val collageArtworks: List<String> = emptyList(),
    val isRound: Boolean = false,
    val isPlaying: Boolean = false,
    val pinned: Boolean = false,
    val songs: List<Song> = emptyList(),
    val album: Album? = null,
    val artistId: String? = null
)

private fun buildLibraryEntries(
    snapshot: LibrarySnapshot,
    likedSongs: List<Song>,
    downloadedSongs: List<Song>,
    downloadedBytes: Long,
    category: LibraryCategory,
    sort: LibrarySortMode,
    query: String,
    currentPlayingSongId: String?,
    resolvedArtistPreviews: Map<String, Artist?>,
    cachedArtistLookup: (ArtistRef) -> Artist?
): List<LibraryEntry> {
    val librarySort = sort.toLibrarySort()
    val songs = sortSongs(snapshot.songs, librarySort)
    val albums = sortAlbums(snapshot.albums, librarySort)
    val artists = sortArtists(snapshot.artists, librarySort)

    val recentSongs = snapshot.songs
        .map { it.song }
        .take(50)
    val heavyRotationSongs = snapshot.songs
        .filter { it.playCount >= 2 }
        .sortedByDescending { it.playCount }
        .map { it.song }
        .take(30)

    val songEntries = songs.map { item ->
        val song = item.song
        LibraryEntry(
            id = "song_${song.id}",
            kind = LibraryEntryKind.SONG,
            title = song.title,
            creator = song.artistNames,
            meta = "Song · ${song.artistNames}",
            artworkUrl = song.artworkUrl,
            isPlaying = song.id == currentPlayingSongId,
            songs = listOf(song)
        )
    }

    val albumEntries = albums.map { item ->
        LibraryEntry(
            id = "album_${item.id}",
            kind = LibraryEntryKind.ALBUM,
            title = item.title,
            creator = item.artist,
            meta = "Album · ${item.artist}",
            artworkUrl = item.artworkUrl,
            album = Album(
                id = item.id,
                title = item.title,
                artists = listOf(ArtistRef(id = "", name = item.artist)),
                artworkUrl = item.artworkUrl,
                trackCount = item.trackCount
            )
        )
    }

    val artistEntries = artists.map { item ->
        val key = libraryArtistKey(item.id, item.name)
        val preview = if (resolvedArtistPreviews.containsKey(key)) {
            resolvedArtistPreviews[key]
        } else {
            cachedArtistLookup(ArtistRef(item.id, item.name))
        }
        val verifiedId = preview?.id?.takeIf { it.startsWith("UC") } ?: item.id
        LibraryEntry(
            id = "artist_${item.id}",
            kind = LibraryEntryKind.ARTIST,
            title = item.name,
            creator = item.name,
            meta = "Artist · ${item.trackCount} ${if (item.trackCount == 1) "song" else "songs"}",
            artworkUrl = preview?.artworkUrl,
            isRound = true,
            artistId = verifiedId
        )
    }

    // Keep smart playlists pinned across every sort mode, like Spotify.
    val pinnedEntries = if (category == LibraryCategory.ALL || category == LibraryCategory.PLAYLISTS) {
        buildList {
            add(
                LibraryEntry(
                    id = "liked",
                    kind = LibraryEntryKind.LIKED,
                    title = "Liked Songs",
                    creator = "Pinned",
                    meta = "Playlist · ${likedSongs.size} ${if (likedSongs.size == 1) "song" else "songs"}",
                    artworkUrl = null,
                    pinned = true,
                    songs = likedSongs
                )
            )
            add(
                LibraryEntry(
                    id = "downloads",
                    kind = LibraryEntryKind.DOWNLOADS,
                    title = "Downloads",
                    creator = "Pinned",
                    meta = buildString {
                        append("Offline · ${downloadedSongs.size} ${if (downloadedSongs.size == 1) "song" else "songs"}")
                        if (downloadedBytes > 0L) {
                            append(" · ${com.openmusic.app.ui.screen.settings.formatStorageSize(downloadedBytes)}")
                        }
                    },
                    artworkUrl = null,
                    pinned = true,
                    songs = downloadedSongs
                )
            )
            if (recentSongs.isNotEmpty()) {
                add(
                    LibraryEntry(
                        id = "recent",
                        kind = LibraryEntryKind.RECENT,
                        title = "Recently Played",
                        creator = "Pinned",
                        meta = "Playlist · ${recentSongs.size} ${if (recentSongs.size == 1) "song" else "songs"}",
                        artworkUrl = recentSongs.firstOrNull()?.artworkUrl,
                        collageArtworks = recentSongs.mapNotNull { it.artworkUrl?.takeIf(String::isNotBlank) }
                            .distinct()
                            .take(4),
                        pinned = true,
                        songs = recentSongs
                    )
                )
            }
            if (heavyRotationSongs.isNotEmpty()) {
                add(
                    LibraryEntry(
                        id = "heavy",
                        kind = LibraryEntryKind.RECENT,
                        title = "Heavy Rotation",
                        creator = "Pinned",
                        meta = "Playlist · ${heavyRotationSongs.size} ${if (heavyRotationSongs.size == 1) "song" else "songs"}",
                        artworkUrl = heavyRotationSongs.firstOrNull()?.artworkUrl,
                        collageArtworks = heavyRotationSongs.mapNotNull { it.artworkUrl?.takeIf(String::isNotBlank) }
                            .distinct()
                            .take(4),
                        pinned = true,
                        songs = heavyRotationSongs
                    )
                )
            }
        }
    } else {
        emptyList()
    }

    val filtered = when (category) {
        LibraryCategory.ALL -> pinnedEntries + albumEntries + artistEntries + songEntries
        LibraryCategory.PLAYLISTS -> pinnedEntries
        LibraryCategory.SONGS -> songEntries
        LibraryCategory.ALBUMS -> albumEntries
        LibraryCategory.ARTISTS -> artistEntries
    }

    val cleanQuery = query.trim()
    if (cleanQuery.isBlank()) return filtered
    return filtered.filter { entry ->
        entry.title.contains(cleanQuery, ignoreCase = true) ||
            entry.creator.contains(cleanQuery, ignoreCase = true) ||
            entry.meta.contains(cleanQuery, ignoreCase = true)
    }
}

private fun LibrarySortMode.toLibrarySort(): LibrarySort = when (this) {
    LibrarySortMode.RECENT -> LibrarySort.RECENT
    LibrarySortMode.MOST_PLAYED -> LibrarySort.MOST_PLAYED
    LibrarySortMode.TITLE -> LibrarySort.TITLE
}

@Composable
private fun LibraryMasthead(
    isSearchOpen: Boolean,
    onSearchToggle: () -> Unit,
    isGridView: Boolean,
    onViewToggle: () -> Unit,
    searchField: @Composable () -> Unit,
    pills: @Composable () -> Unit,
    sortStrip: @Composable () -> Unit
) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = LibraryRail, end = 2.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Library",
                style = MaterialTheme.typography.displayLarge,
                color = OpenMusicTheme.colors.textPrimary,
                modifier = Modifier.weight(1f)
            )
            LibraryIconButton(
                icon = Icons.Rounded.Search,
                contentDescription = "Search library",
                tint = if (isSearchOpen) OpenMusicTheme.colors.accent else OpenMusicTheme.colors.textSecondary,
                onClick = onSearchToggle
            )
            LibraryIconButton(
                icon = if (isGridView) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
                contentDescription = if (isGridView) "Show list" else "Show grid",
                onClick = onViewToggle
            )
        }

        searchField()
        pills()
        sortStrip()
    }
}

@Composable
private fun LibraryIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    tint: Color = OpenMusicTheme.colors.textSecondary
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(40.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun LibrarySearchDrawer(
    visible: Boolean,
    query: String,
    isFocused: Boolean,
    focusRequester: FocusRequester,
    onQueryChange: (String) -> Unit,
    onFocusChanged: (Boolean) -> Unit,
    onClear: () -> Unit,
    onSearchAction: () -> Unit
) {
    val underlineColor by animateColorAsState(
        targetValue = if (isFocused) OpenMusicTheme.colors.accent else OpenMusicTheme.colors.border,
        animationSpec = tween(180),
        label = "library_search_underline"
    )
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = LibraryRail, end = LibraryRail, bottom = 12.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = if (isFocused) OpenMusicTheme.colors.accent else OpenMusicTheme.colors.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(focusRequester)
                        .onFocusChanged { onFocusChanged(it.isFocused) },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = OpenMusicTheme.colors.textPrimary,
                        fontSize = 14.5.sp
                    ),
                    singleLine = true,
                    cursorBrush = SolidColor(OpenMusicTheme.colors.accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSearchAction() }),
                    decorationBox = { innerTextField ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (query.isEmpty()) {
                                Text(
                                    text = "Find in your library",
                                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 14.5.sp),
                                    color = OpenMusicTheme.colors.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            innerTextField()
                        }
                    }
                )
                AnimatedVisibility(
                    visible = query.isNotEmpty(),
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    Box(
                        modifier = Modifier
                            .padding(start = 8.dp)
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(OpenMusicTheme.colors.surfaceElevated)
                            .clickable(onClick = onClear),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Clear filter",
                            tint = OpenMusicTheme.colors.textPrimary,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (isFocused) 1.5.dp else 0.75.dp)
                    .background(underlineColor)
            )
        }
    }
}

@Composable
private fun LibraryCategoryPills(
    selected: LibraryCategory,
    onSelect: (LibraryCategory) -> Unit
) {
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp)
    ) {
        val useFlushRow = maxWidth in 350.dp..460.dp && fontScale <= 1.15f
        val pillHorizontalPadding = when {
            maxWidth >= 400.dp -> 16.dp
            maxWidth >= 375.dp -> 14.5.dp
            else -> 12.dp
        }

        if (useFlushRow) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = LibraryRail),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                LibraryCategory.entries.forEach { category ->
                    LibraryCategoryPill(
                        category = category,
                        selected = category == selected,
                        horizontalPadding = pillHorizontalPadding,
                        onClick = { onSelect(category) }
                    )
                }
            }
        } else {
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = LibraryRail),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(LibraryCategory.entries, key = { it.name }) { category ->
                    LibraryCategoryPill(
                        category = category,
                        selected = category == selected,
                        horizontalPadding = 14.dp,
                        onClick = { onSelect(category) }
                    )
                }
            }
        }
    }
}

@Composable
private fun LibraryCategoryPill(
    category: LibraryCategory,
    selected: Boolean,
    horizontalPadding: Dp,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(
                if (selected) OpenMusicTheme.colors.accent
                else OpenMusicTheme.colors.chipSurface
            )
            .border(
                width = 0.75.dp,
                color = if (selected) Color.Transparent else OpenMusicTheme.colors.chipBorder,
                shape = RoundedCornerShape(999.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = horizontalPadding, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = category.label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = if (selected) OpenMusicTheme.colors.onAccent
            else OpenMusicTheme.colors.chipText,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun LibrarySortStrip(
    sort: LibrarySortMode,
    count: Int,
    onSortClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = LibraryRail, end = LibraryRail, top = 2.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .clickable(onClick = onSortClick)
                .padding(end = 6.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.SwapVert,
                contentDescription = null,
                tint = OpenMusicTheme.colors.textPrimary,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = sort.label,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp
                ),
                color = OpenMusicTheme.colors.textPrimary
            )
        }
        Text(
            text = "$count ${if (count == 1) "item" else "items"}",
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
            color = OpenMusicTheme.colors.textMuted
        )
    }
}

@Composable
private fun LibrarySortSheetContent(
    selected: LibrarySortMode,
    onSelect: (LibrarySortMode) -> Unit
) {
    val colors = OpenMusicTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 18.dp, bottom = 28.dp)
    ) {
        Text(
            text = "Sort by",
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            color = colors.textPrimary,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
        )
        Spacer(modifier = Modifier.height(6.dp))
        LibrarySortMode.entries.forEach { mode ->
            val isSelected = mode == selected
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelect(mode) }
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = mode.label,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                        ),
                        color = if (isSelected) colors.accent else colors.textPrimary
                    )
                    Text(
                        text = mode.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Selected",
                        tint = colors.accent,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LibraryListRow(
    entry: LibraryEntry,
    compact: Boolean = false,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    onPlayClick: (() -> Unit)? = null,
    onMoreClick: (() -> Unit)? = null
) {
    val colors = OpenMusicTheme.colors
    val endOuter = if (onMoreClick != null) 2.dp else 4.dp
    val endInner = if (onMoreClick != null) 0.dp else 6.dp
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = endOuter)
            .clip(RoundedCornerShape(8.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(start = 6.dp, end = endInner, top = if (compact) 4.dp else 6.dp, bottom = if (compact) 4.dp else 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        LibraryArtwork(
            entry = entry,
            modifier = Modifier.size(if (compact) 46.dp else 54.dp),
            shape = if (entry.isRound) CircleShape else RoundedCornerShape(6.dp),
            iconSize = if (entry.pinned) 20.dp else 18.dp
        )

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.title,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = if (entry.isPlaying || entry.pinned) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = if (entry.isPlaying) colors.accent else colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (entry.pinned) {
                    Icon(
                        imageVector = Icons.Rounded.PushPin,
                        contentDescription = "Pinned",
                        tint = colors.accent,
                        modifier = Modifier
                            .padding(end = 4.dp)
                            .size(12.dp)
                    )
                }
                Text(
                    text = entry.meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        when {
            entry.pinned -> Box(
                modifier = Modifier
                    .padding(start = 8.dp)
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(if (entry.songs.isNotEmpty()) colors.accent else colors.surfaceElevated)
                    .then(
                        if (onPlayClick != null) Modifier.clickable(onClick = onPlayClick)
                        else Modifier
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Play ${entry.title}",
                    tint = if (entry.songs.isNotEmpty()) colors.onAccent else colors.textMuted,
                    modifier = Modifier.size(16.dp)
                )
            }
            onMoreClick != null -> IconButton(
                onClick = onMoreClick,
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "More options",
                    tint = colors.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
            else -> Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.controlInactive,
                modifier = Modifier
                    .padding(start = 8.dp)
                    .size(16.dp)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LibraryGridItem(
    entry: LibraryEntry,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    val colors = OpenMusicTheme.colors
    val textAlign = if (entry.isRound) TextAlign.Center else null
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        horizontalAlignment = if (entry.isRound) Alignment.CenterHorizontally else Alignment.Start
    ) {
        LibraryArtwork(
            entry = entry,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
            shape = if (entry.isRound) CircleShape else RoundedCornerShape(8.dp),
            iconSize = if (entry.pinned) 38.dp else 28.dp
        )
        Spacer(modifier = Modifier.height(7.dp))
        Text(
            text = entry.title,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = if (entry.isPlaying || entry.pinned) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = if (entry.isPlaying) colors.accent else colors.textPrimary,
            textAlign = textAlign,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(2.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (entry.isRound) Arrangement.Center else Arrangement.Start
        ) {
            if (entry.pinned) {
                Icon(
                    imageVector = Icons.Rounded.PushPin,
                    contentDescription = "Pinned",
                    tint = colors.accent,
                    modifier = Modifier
                        .padding(end = 3.dp)
                        .size(11.dp)
                )
            }
            Text(
                text = entry.meta,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                color = colors.textSecondary,
                textAlign = textAlign,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun LibraryArtwork(
    entry: LibraryEntry,
    modifier: Modifier,
    shape: androidx.compose.ui.graphics.Shape,
    iconSize: Dp
) {
    val colors = OpenMusicTheme.colors
    val context = LocalContext.current
    Box(
        modifier = modifier
            .clip(shape)
            .background(colors.surfaceElevated)
            .border(
                width = 0.75.dp,
                color = if (entry.isPlaying) colors.accent.copy(alpha = 0.55f) else colors.border,
                shape = shape
            ),
        contentAlignment = Alignment.Center
    ) {
        when {
            entry.pinned && entry.collageArtworks.size >= 4 -> {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        CollageTile(entry.collageArtworks[0], Modifier.weight(1f).fillMaxSize())
                        Spacer(modifier = Modifier.width(1.dp))
                        CollageTile(entry.collageArtworks[1], Modifier.weight(1f).fillMaxSize())
                    }
                    Spacer(modifier = Modifier.height(1.dp))
                    Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        CollageTile(entry.collageArtworks[2], Modifier.weight(1f).fillMaxSize())
                        Spacer(modifier = Modifier.width(1.dp))
                        CollageTile(entry.collageArtworks[3], Modifier.weight(1f).fillMaxSize())
                    }
                }
            }
            entry.pinned && !entry.artworkUrl.isNullOrBlank() -> {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(entry.artworkUrl)
                        .crossfade(180)
                        .build(),
                    contentDescription = entry.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            entry.pinned -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                listOf(colors.accent, colors.accent.copy(alpha = 0.55f), Color(0xFF101216))
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = when (entry.id) {
                            "liked" -> Icons.Rounded.Favorite
                            "downloads" -> Icons.Rounded.ArrowDownward
                            "heavy" -> Icons.Rounded.Whatshot
                            else -> Icons.Rounded.History
                        },
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(iconSize)
                    )
                }
            }
            else -> {
                Icon(
                    imageVector = if (entry.kind == LibraryEntryKind.ARTIST) Icons.Rounded.Person
                    else Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = colors.textMuted.copy(alpha = 0.55f),
                    modifier = Modifier.size(iconSize)
                )
                if (!entry.artworkUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(entry.artworkUrl)
                            .crossfade(200)
                            .build(),
                        contentDescription = entry.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        if (entry.isPlaying) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.52f)),
                contentAlignment = Alignment.Center
            ) {
                AnimatedEqualizerWave(
                    isAnimating = true,
                    barColor = colors.accentBright
                )
            }
        }
    }
}

@Composable
private fun CollageTile(url: String, modifier: Modifier) {
    AsyncImage(
        model = url,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier
    )
}

@Composable
private fun LibraryEmptyState(
    hasHistory: Boolean,
    hasQuery: Boolean
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(240.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(OpenMusicTheme.colors.surface)
                    .border(0.75.dp, OpenMusicTheme.colors.border, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = OpenMusicTheme.colors.controlInactive,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = when {
                    hasQuery -> "No matching library items"
                    !hasHistory -> "Your library is empty"
                    else -> "Nothing here yet"
                },
                style = MaterialTheme.typography.titleLarge,
                color = OpenMusicTheme.colors.textPrimary
            )
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = if (!hasHistory) {
                    "Play a track and it will appear here."
                } else {
                    "Try a different filter or search."
                },
                style = MaterialTheme.typography.bodySmall,
                color = OpenMusicTheme.colors.textSecondary
            )
        }
    }
}
