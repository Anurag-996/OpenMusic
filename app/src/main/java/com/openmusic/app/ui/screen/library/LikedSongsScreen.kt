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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.openmusic.app.data.history.LikedSongsManager
import com.openmusic.app.data.history.LikedSongsSort
import com.openmusic.app.data.history.sortLikedSongRecords
import com.openmusic.app.domain.model.Album
import com.openmusic.app.domain.model.Song
import com.openmusic.app.repository.MusicRepository
import com.openmusic.app.ui.component.AnimatedEqualizerWave
import com.openmusic.app.ui.component.ExplicitBadge
import com.openmusic.app.ui.component.SongMenuSheet
import com.openmusic.app.ui.theme.DesignTokens
import com.openmusic.app.ui.theme.OpenMusicTheme
import kotlinx.coroutines.delay

/**
 * Dedicated Liked Songs playlist screen matching the 10.dp rail and flat
 * Spotify-style hierarchy of Library and Home.
 */
@Composable
fun LikedSongsScreen(
    likedSongsManager: LikedSongsManager,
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
    val records by likedSongsManager.likedFlow.collectAsState()
    val focusManager = LocalFocusManager.current
    val haptics = LocalHapticFeedback.current
    val searchFocusRequester = remember { FocusRequester() }

    var isSearchOpen by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var sortIndex by rememberSaveable { mutableIntStateOf(0) }
    var menuSong by remember { mutableStateOf<Song?>(null) }

    val sort = LikedSongsSort.entries[sortIndex]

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

    val displayedSongs = remember(records, sort, query) {
        val sorted = sortLikedSongRecords(records, sort).map { it.song }
        val clean = query.trim()
        if (clean.isBlank()) sorted
        else sorted.filter { song ->
            song.title.contains(clean, ignoreCase = true) ||
                song.artistNames.contains(clean, ignoreCase = true)
        }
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
        item(key = "liked_topbar", contentType = "topbar") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 6.dp),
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
                IconButton(
                    onClick = {
                        sortIndex = (sortIndex + 1) % LikedSongsSort.entries.size
                    }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SwapVert,
                        contentDescription = "Sort liked songs",
                        tint = colors.textSecondary
                    )
                }
                IconButton(
                    onClick = {
                        isSearchOpen = !isSearchOpen
                        if (!isSearchOpen) {
                            query = ""
                            focusManager.clearFocus()
                        }
                    }
                ) {
                    Icon(
                        imageVector = if (isSearchOpen) Icons.Rounded.Close else Icons.Rounded.Search,
                        contentDescription = "Search liked songs",
                        tint = if (isSearchOpen) colors.accent else colors.textSecondary
                    )
                }
            }
        }

        item(key = "liked_search", contentType = "search") {
            AnimatedVisibility(
                visible = isSearchOpen,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 10.dp, bottom = 12.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.surface)
                        .border(0.75.dp, colors.border, RoundedCornerShape(10.dp))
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
                                text = "Find in Liked Songs",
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

        item(key = "liked_hero", contentType = "hero") {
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
                            imageVector = Icons.Rounded.Favorite,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(38.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Liked Songs",
                            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        val countLabel = "${records.size} ${if (records.size == 1) "song" else "songs"}"
                        Text(
                            text = "$countLabel · ${sort.label}",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (displayedSongs.isNotEmpty()) {
                    val downloadManager = (LocalContext.current.applicationContext as? com.openmusic.app.OpenMusicApplication)
                        ?.offlineDownloadManager
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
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
                        if (downloadManager != null) {
                            IconButton(
                                onClick = { downloadManager.enqueueBatch(displayedSongs) }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ArrowDownward,
                                    contentDescription = "Download all liked songs",
                                    tint = colors.textSecondary
                                )
                            }
                        }
                    }
                }
            }
        }

        if (displayedSongs.isEmpty()) {
            item(key = "liked_empty", contentType = "empty") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                        .padding(horizontal = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                                .background(colors.surface)
                                .border(0.75.dp, colors.border, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Favorite,
                                contentDescription = null,
                                tint = colors.controlInactive,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = if (query.isNotBlank()) "No matching liked songs" else "No liked songs yet",
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(5.dp))
                        Text(
                            text = if (query.isNotBlank()) {
                                "Try a different search."
                            } else {
                                "Tap the heart icon on any song to save it here."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                }
            }
        } else {
            itemsIndexed(
                items = displayedSongs,
                key = { _, song -> "liked_${song.id}" },
                contentType = { _, _ -> "liked_song_row" }
            ) { index, song ->
                LikedSongRow(
                    song = song,
                    isPlaying = song.id == currentPlayingSongId,
                    onClick = { onSongClick(song, displayedSongs, index) },
                    onLongClick = { openMenu(song) },
                    onUnlikeClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        likedSongsManager.unlike(song.id)
                    },
                    onMoreClick = { openMenu(song) }
                )
            }
        }
    }

    SongMenuSheet(
        song = menuSong,
        onDismiss = { menuSong = null },
        isPlayingCurrent = menuSong?.id == currentPlayingSongId,
        isLiked = menuSong?.let { likedSongsManager.isLiked(it.id) } ?: false,
        onToggleLike = menuSong?.let { target -> { likedSongsManager.toggleLike(target) } },
        onPlay = { song ->
            val idx = displayedSongs.indexOfFirst { it.id == song.id }.coerceAtLeast(0)
            onSongClick(song, displayedSongs, idx)
        },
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LikedSongRow(
    song: Song,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onUnlikeClick: () -> Unit,
    onMoreClick: () -> Unit
) {
    val colors = OpenMusicTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 2.dp)
            .clip(RoundedCornerShape(8.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(start = 6.dp, end = 0.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(colors.surfaceElevated)
                .border(
                    width = 0.75.dp,
                    color = if (isPlaying) colors.accent.copy(alpha = 0.55f) else colors.border,
                    shape = RoundedCornerShape(6.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = colors.textMuted.copy(alpha = 0.5f),
                modifier = Modifier.size(18.dp)
            )
            if (!song.artworkUrl.isNullOrBlank()) {
                AsyncImage(
                    model = song.artworkUrl,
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

        Spacer(modifier = Modifier.width(11.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.title,
                style = MaterialTheme.typography.titleLarge,
                color = if (isPlaying) colors.accent else colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (song.isExplicit) {
                    ExplicitBadge(size = 12.5.dp, fontSize = 8.sp)
                    Spacer(modifier = Modifier.width(4.dp))
                }
                Text(
                    text = song.artistNames,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
            }
        }

        IconButton(
            onClick = onUnlikeClick,
            modifier = Modifier.size(34.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Favorite,
                contentDescription = "Remove from Liked Songs",
                tint = colors.accent,
                modifier = Modifier.size(18.dp)
            )
        }
        IconButton(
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
    }
}
