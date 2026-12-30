package com.openmusic.app.ui.screen.content

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.openmusic.app.domain.model.Album
import com.openmusic.app.domain.model.Song
import com.openmusic.app.repository.MusicRepository
import com.openmusic.app.ui.component.AlbumSkeletonView
import com.openmusic.app.ui.component.SongMenuSheet
import com.openmusic.app.ui.theme.OpenMusicTheme
import com.openmusic.app.ui.theme.DesignTokens
import kotlinx.coroutines.launch

/**
 * Detail screen displaying album metadata, cover art, play/shuffle actions, and tracklist.
 *
 * @param albumId Browse identifier of the target album.
 * @param musicRepository Catalog data repository.
 * @param onSongClick Invoked when a track is clicked with track, song list, and index for queue playback.
 * @param onBackClick Invoked when the top bar back button is clicked.
 * @param currentPlayingSongId ID of the currently playing track for equalizer indicators.
 * @param modifier Composable modifier.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlbumScreen(
    albumId: String,
    musicRepository: MusicRepository,
    onSongClick: (Song, List<Song>, Int, String?) -> Unit,
    onBackClick: () -> Unit,
    currentPlayingSongId: String?,
    onPlayNextClick: (Song) -> Unit = {},
    onAddToQueueClick: (Song) -> Unit = {},
    onArtistClick: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var album by remember { mutableStateOf<Album?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var menuSong by remember { mutableStateOf<Song?>(null) }
    val coroutineScope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current

    fun load() {
        coroutineScope.launch {
            isLoading = true
            errorMessage = null
            musicRepository.getAlbum(albumId)
                .onSuccess {
                    album = it
                    isLoading = false
                }
                .onFailure {
                    errorMessage = it.localizedMessage ?: "Failed to load album"
                    isLoading = false
                }
        }
    }

    LaunchedEffect(albumId) {
        load()
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            DetailTopBar(
                kind = "Album",
                onBackClick = onBackClick
            )
        }
    ) { innerPadding ->
        if (isLoading) {
            AlbumSkeletonView(
                modifier = Modifier.padding(innerPadding)
            )
        } else if (errorMessage != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Rounded.WifiOff,
                        contentDescription = null,
                        tint = OpenMusicTheme.colors.accent,
                        modifier = Modifier.size(36.dp)
                    )
                    Spacer(modifier = Modifier.height(DesignTokens.Spacing.md))
                    Text(
                        text = errorMessage!!,
                        color = OpenMusicTheme.colors.textSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 32.dp)
                    )
                    Spacer(modifier = Modifier.height(DesignTokens.Spacing.lg))
                    Button(
                        onClick = { load() },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = OpenMusicTheme.colors.accent,
                            contentColor = OpenMusicTheme.colors.onAccent
                        )
                    ) {
                        Text("Try Again")
                    }
                }
            }
        } else if (album != null) {
            val a = album!!
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(bottom = DesignTokens.Layout.dockClearance)
            ) {
                item(key = "album_hero", contentType = "album_hero") {
                    val metaText = listOfNotNull(
                        a.artistNames.takeIf { it.isNotBlank() },
                        a.year?.takeIf { it.isNotBlank() },
                        if (a.songs.isNotEmpty()) "${a.songs.size} tracks" else null
                    ).joinToString(" • ")

                    DetailHero(
                        artworkUrl = a.artworkUrl,
                        title = a.title,
                        subtitle = metaText
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            DetailAccentPill(
                                label = "Play",
                                icon = Icons.Rounded.PlayArrow,
                                onClick = {
                                    if (a.songs.isNotEmpty()) {
                                        onSongClick(a.songs[0], a.songs, 0, a.title)
                                    }
                                }
                            )
                            DetailSurfacePill(
                                label = "Shuffle",
                                icon = Icons.Rounded.Shuffle,
                                onClick = {
                                    if (a.songs.isNotEmpty()) {
                                        val shuffled = a.songs.shuffled()
                                        onSongClick(shuffled[0], shuffled, 0, a.title)
                                    }
                                }
                            )
                        }
                    }
                }

                itemsIndexed(
                    a.songs,
                    key = { index, song -> "album_track_${song.id}_$index" },
                    contentType = { _, _ -> "album_track_row" }
                ) { index, song ->
                    DetailTrackRow(
                        song = song,
                        isPlaying = song.id == currentPlayingSongId,
                        onClick = { onSongClick(song, a.songs, index, a.title) },
                        onMoreClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            menuSong = song
                        }
                    )
                }
            }

            SongMenuSheet(
                song = menuSong,
                onDismiss = { menuSong = null },
                isPlayingCurrent = menuSong?.id == currentPlayingSongId,
                onPlay = { song ->
                    val index = a.songs.indexOfFirst { it.id == song.id }
                    if (index >= 0) {
                        onSongClick(song, a.songs, index, a.title)
                    }
                },
                onPlayNext = onPlayNextClick,
                onAddToQueue = onAddToQueueClick,
                onArtistClick = onArtistClick,
                onResolveArtist = { ref -> musicRepository.resolveArtistPreview(ref).getOrNull() },
                onResolveDuration = { id -> musicRepository.resolveSongDuration(id).getOrNull() },
                onAlbumClick = {}
            )
        }
    }
}
