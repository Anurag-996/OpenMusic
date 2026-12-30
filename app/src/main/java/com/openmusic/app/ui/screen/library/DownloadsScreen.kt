package com.openmusic.app.ui.screen.library

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.openmusic.app.data.download.DownloadProgress
import com.openmusic.app.data.download.DownloadedSongRecord
import com.openmusic.app.data.download.DownloadsSort
import com.openmusic.app.data.download.OfflineDownloadManager
import com.openmusic.app.data.download.sortDownloadedRecords
import com.openmusic.app.data.history.LikedSongsManager
import com.openmusic.app.domain.model.Album
import com.openmusic.app.domain.model.Song
import com.openmusic.app.repository.MusicRepository
import com.openmusic.app.ui.component.AnimatedEqualizerWave
import com.openmusic.app.ui.component.ExplicitBadge
import com.openmusic.app.ui.component.SongMenuSheet
import com.openmusic.app.ui.screen.settings.formatStorageSize
import com.openmusic.app.ui.theme.DesignTokens
import com.openmusic.app.ui.theme.OpenMusicTheme
import kotlinx.coroutines.delay

/**
 * Dedicated Offline Downloads screen matching the 10.dp rail and flat
 * Spotify-style hierarchy of Liked Songs, Library, and Home.
 */
@Composable
fun DownloadsScreen(
    offlineDownloadManager: OfflineDownloadManager,
    likedSongsManager: LikedSongsManager? = null,
    onBackClick: () -> Unit,
    onSongClick: (Song, List<Song>, Int) -> Unit,
    onPlayAll: (List<Song>, Boolean) -> Unit,
    onAlbumClick: (Album) -> Unit,
    onArtistClick: (String) -> Unit,
    currentPlayingSongId: String?,
    musicRepository: MusicRepository? = null,
    onPlayNextClick: (Song) -> Unit = {},
    onAddToQueueClick: (Song) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = OpenMusicTheme.colors
    val records by offlineDownloadManager.downloadsFlow.collectAsState()
    val progressMap by offlineDownloadManager.progressFlow.collectAsState()
    val likedIds = likedSongsManager?.likedIdsFlow?.collectAsState()?.value ?: emptySet()
    val focusManager = LocalFocusManager.current
    val haptics = LocalHapticFeedback.current
    val searchFocusRequester = remember { FocusRequester() }

    var isSearchOpen by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var sortIndex by rememberSaveable { mutableIntStateOf(0) }
    var menuSong by remember { mutableStateOf<Song?>(null) }

    val sort = DownloadsSort.entries[sortIndex]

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

    val activeDownloads = remember(progressMap) {
        progressMap.values.toList()
    }
    val totalBytes = remember(records) {
        records.sumOf { it.sizeBytes }
    }
    val displayedRecords = remember(records, sort, query) {
        val sorted = sortDownloadedRecords(records, sort)
        val clean = query.trim()
        if (clean.isBlank()) sorted
        else sorted.filter { rec ->
            rec.song.title.contains(clean, ignoreCase = true) ||
                rec.song.artistNames.contains(clean, ignoreCase = true)
        }
    }
    val displayedSongs = remember(displayedRecords) {
        displayedRecords.map { it.song }
    }

    val openMenu: (Song) -> Unit = { song ->
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        menuSong = song
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(bottom = DesignTokens.Layout.dockClearance)
    ) {
        item(key = "dl_top_bar", contentType = "top_bar") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 2.dp, end = 6.dp, top = 6.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBackClick) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = colors.textPrimary
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                if (records.isNotEmpty()) {
                    IconButton(onClick = {
                        sortIndex = (sortIndex + 1) % DownloadsSort.entries.size
                    }) {
                        Icon(
                            imageVector = Icons.Rounded.SwapVert,
                            contentDescription = "Sort: ${sort.label}",
                            tint = colors.textSecondary
                        )
                    }
                    IconButton(onClick = {
                        isSearchOpen = !isSearchOpen
                        if (!isSearchOpen) {
                            query = ""
                            focusManager.clearFocus()
                        }
                    }) {
                        Icon(
                            imageVector = if (isSearchOpen) Icons.Rounded.Close else Icons.Rounded.Search,
                            contentDescription = "Search downloads",
                            tint = if (isSearchOpen) colors.accent else colors.textSecondary
                        )
                    }
                }
            }
        }

        item(key = "dl_search", contentType = "search") {
            AnimatedVisibility(
                visible = isSearchOpen,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.surfaceElevated)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = colors.textMuted,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            Text(
                                text = "Find in downloads",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textMuted
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.textPrimary),
                            cursorBrush = SolidColor(colors.accent),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(searchFocusRequester)
                        )
                    }
                    if (query.isNotEmpty()) {
                        IconButton(
                            onClick = { query = "" },
                            modifier = Modifier.size(22.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Clear search",
                                tint = colors.textMuted,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }

        item(key = "dl_hero", contentType = "hero") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 10.dp, top = 4.dp, bottom = 16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(84.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(colors.accent, colors.accent.copy(alpha = 0.55f), Color(0xFF14151B))
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ArrowDownward,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(38.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Downloads",
                            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        val countLabel = "${records.size} ${if (records.size == 1) "song" else "songs"}"
                        val sizePart = if (totalBytes > 0L) " · ${formatStorageSize(totalBytes)}" else ""
                        Text(
                            text = "$countLabel$sizePart · ${sort.label}",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (displayedSongs.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { onPlayAll(displayedSongs, false) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.accent,
                                contentColor = colors.onAccent
                            ),
                            shape = RoundedCornerShape(999.dp),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Play", style = MaterialTheme.typography.labelLarge)
                        }
                        OutlinedButton(
                            onClick = { onPlayAll(displayedSongs, true) },
                            shape = RoundedCornerShape(999.dp),
                            border = androidx.compose.foundation.BorderStroke(0.75.dp, colors.borderStrong),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.textPrimary),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shuffle,
                                contentDescription = null,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Shuffle", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }

        if (activeDownloads.isNotEmpty()) {
            item(key = "dl_active_hdr", contentType = "header") {
                Text(
                    text = "DOWNLOADING (${activeDownloads.size})",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.8.sp
                    ),
                    color = colors.accent,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
            items(
                items = activeDownloads,
                key = { "active_${it.song.id}" },
                contentType = { "active_download" }
            ) { progress ->
                ActiveDownloadRow(
                    progress = progress,
                    onCancelClick = { offlineDownloadManager.cancelDownload(progress.song.id) }
                )
            }
            item(key = "dl_active_gap", contentType = "gap") {
                Spacer(modifier = Modifier.height(10.dp))
            }
        }

        if (displayedRecords.isEmpty() && activeDownloads.isEmpty()) {
            item(key = "dl_empty", contentType = "empty") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                        .padding(horizontal = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Rounded.ArrowDownward,
                            contentDescription = null,
                            tint = colors.textMuted,
                            modifier = Modifier.size(40.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = if (query.isNotBlank()) "No matching downloads" else "No downloads yet",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (query.isNotBlank()) {
                                "Try a different song or artist name."
                            } else {
                                "Tap the menu on any song and choose Download to listen offline."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            itemsIndexed(
                items = displayedRecords,
                key = { _, rec -> "dl_${rec.song.id}" },
                contentType = { _, _ -> "downloaded_song" }
            ) { index, record ->
                DownloadedSongRow(
                    record = record,
                    localArtworkFile = offlineDownloadManager.artworkFileFor(record),
                    isPlaying = record.song.id == currentPlayingSongId,
                    onClick = { onSongClick(record.song, displayedSongs, index) },
                    onMoreClick = { openMenu(record.song) }
                )
            }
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
        onPlay = { song ->
            val idx = displayedSongs.indexOfFirst { it.id == song.id }
            if (idx >= 0) onSongClick(song, displayedSongs, idx)
        },
        onPlayNext = onPlayNextClick,
        onAddToQueue = onAddToQueueClick,
        onArtistClick = onArtistClick,
        onResolveArtist = if (musicRepository != null) {
            { ref -> musicRepository.resolveArtistPreview(ref).getOrNull() }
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

@Composable
private fun ActiveDownloadRow(
    progress: DownloadProgress,
    onCancelClick: () -> Unit
) {
    val colors = OpenMusicTheme.colors
    val pct = (progress.fraction * 100f).toInt().coerceIn(0, 100)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(colors.surfaceElevated),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = colors.textMuted,
                modifier = Modifier.size(18.dp)
            )
            if (!progress.song.artworkUrl.isNullOrBlank()) {
                AsyncImage(
                    model = progress.song.artworkUrl,
                    contentDescription = progress.song.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = progress.song.title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            if (progress.totalBytes > 0L) {
                LinearProgressIndicator(
                    progress = { progress.fraction },
                    color = colors.accent,
                    trackColor = colors.surfaceElevated,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(CircleShape)
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "$pct% · ${formatStorageSize(progress.downloadedBytes)} / ${formatStorageSize(progress.totalBytes)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary
                )
            } else {
                LinearProgressIndicator(
                    color = colors.accent,
                    trackColor = colors.surfaceElevated,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(CircleShape)
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = if (progress.downloadedBytes > 0L) {
                        "Downloading · ${formatStorageSize(progress.downloadedBytes)}"
                    } else {
                        "Preparing..."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary
                )
            }
        }
        IconButton(onClick = onCancelClick) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Cancel download",
                tint = colors.textMuted,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DownloadedSongRow(
    record: DownloadedSongRecord,
    localArtworkFile: java.io.File?,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onMoreClick: () -> Unit
) {
    val colors = OpenMusicTheme.colors
    val song = record.song
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onMoreClick
            )
            .padding(start = 10.dp, end = 4.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(50.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(colors.surfaceElevated)
                .border(0.75.dp, colors.border, RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = colors.textMuted.copy(alpha = 0.55f),
                modifier = Modifier.size(18.dp)
            )
            val artModel: Any? = localArtworkFile ?: song.artworkUrl
            if (artModel != null) {
                AsyncImage(
                    model = artModel,
                    contentDescription = song.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            if (isPlaying) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.52f)),
                    contentAlignment = Alignment.Center
                ) {
                    AnimatedEqualizerWave(isAnimating = true, barColor = colors.accentBright)
                }
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.Medium,
                    fontSize = 14.5.sp
                ),
                color = if (isPlaying) colors.accentBright else colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Downloaded",
                    tint = colors.accent,
                    modifier = Modifier.size(13.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                if (song.isExplicit) {
                    ExplicitBadge(size = 12.dp, fontSize = 8.sp)
                    Spacer(modifier = Modifier.width(4.dp))
                }
                Text(
                    text = "${song.artistNames} · ${formatStorageSize(record.sizeBytes)}",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        IconButton(onClick = onMoreClick) {
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = "More options",
                tint = colors.textMuted,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
