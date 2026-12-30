package com.openmusic.app.ui.screen.content

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.openmusic.app.domain.model.Album
import com.openmusic.app.domain.model.Playlist
import com.openmusic.app.domain.model.Song
import com.openmusic.app.repository.MusicRepository
import com.openmusic.app.ui.component.PlaylistSkeletonView
import com.openmusic.app.ui.component.SongMenuSheet
import com.openmusic.app.ui.theme.DesignTokens
import com.openmusic.app.ui.theme.OpenMusicTheme
import kotlinx.coroutines.launch

/**
 * Collection detail for playlists and podcast shows, restyled to the OpenMusic
 * design: 52dp slide bar, 184dp hero, Play/Shuffle pills and compact rows.
 *
 * @param playlistId Browse or playlist identifier.
 * @param musicRepository Catalog data repository.
 * @param onSongClick Invoked when a track is tapped for queue playback.
 * @param onBackClick Invoked when the back button is tapped.
 * @param currentPlayingSongId Currently playing track ID.
 * @param modifier Composable modifier.
 */
@Composable
fun PlaylistScreen(
    playlistId: String,
    musicRepository: MusicRepository,
    onSongClick: (Song, List<Song>, Int, String?) -> Unit,
    onBackClick: () -> Unit,
    currentPlayingSongId: String?,
    isPlaying: Boolean = false,
    onPlayNextClick: (Song) -> Unit = {},
    onAddToQueueClick: (Song) -> Unit = {},
    onArtistClick: (String) -> Unit = {},
    onAlbumClick: (Album) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var playlist by remember { mutableStateOf<Playlist?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var menuSong by remember { mutableStateOf<Song?>(null) }
    val coroutineScope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current

    fun load() {
        coroutineScope.launch {
            isLoading = true
            errorMessage = null
            musicRepository.getPlaylist(playlistId)
                .onSuccess {
                    playlist = it
                    isLoading = false
                }
                .onFailure {
                    errorMessage = it.localizedMessage ?: "Failed to load playlist"
                    isLoading = false
                }
        }
    }

    LaunchedEffect(playlistId) {
        load()
    }

    val p = playlist
    val isPodcastShow = p != null &&
        (p.id.startsWith("MPSP") || p.title.contains("podcast", ignoreCase = true))

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            DetailTopBar(
                kind = if (isPodcastShow) "Podcast" else "Playlist",
                onBackClick = onBackClick
            )
        }
    ) { innerPadding ->
        when {
            isLoading -> {
                PlaylistSkeletonView(
                    modifier = Modifier.padding(innerPadding)
                )
            }

            errorMessage != null -> {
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
                            ),
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text("Try Again")
                        }
                    }
                }
            }

            p != null -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentPadding = PaddingValues(bottom = DesignTokens.Layout.dockClearance)
                ) {
                    item(key = "playlist_hero", contentType = "playlist_hero") {
                        val subtitle = listOfNotNull(
                            p.author?.takeIf { it.isNotBlank() },
                            if (isPodcastShow) {
                                "${p.songs.size} ${if (p.songs.size == 1) "episode" else "episodes"}"
                            } else {
                                "${p.songs.size} ${if (p.songs.size == 1) "song" else "songs"}"
                            }
                        ).joinToString(" · ")

                        DetailHero(
                            artworkUrl = p.artworkUrl,
                            title = p.title,
                            subtitle = subtitle
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                DetailAccentPill(
                                    label = "Play",
                                    icon = Icons.Rounded.PlayArrow,
                                    onClick = {
                                        if (p.songs.isNotEmpty()) {
                                            onSongClick(p.songs[0], p.songs, 0, p.title)
                                        }
                                    }
                                )
                                DetailSurfacePill(
                                    label = "Shuffle",
                                    icon = Icons.Rounded.Shuffle,
                                    onClick = {
                                        if (p.songs.isNotEmpty()) {
                                            val shuffled = p.songs.shuffled()
                                            onSongClick(shuffled[0], shuffled, 0, p.title)
                                        }
                                    }
                                )
                            }
                        }
                    }

                    if (p.songs.isEmpty()) {
                        item(key = "playlist_empty", contentType = "playlist_empty") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 48.dp, horizontal = 24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (isPodcastShow) {
                                        "No episodes found for this show"
                                    } else {
                                        "No tracks available in this playlist"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = OpenMusicTheme.colors.textMuted,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    } else {
                        itemsIndexed(
                            p.songs,
                            key = { index, song -> "playlist_track_${song.id}_$index" },
                            contentType = { _, _ -> "playlist_track_row" }
                        ) { index, song ->
                            val isCurrent = song.id == currentPlayingSongId
                            DetailTrackRow(
                                song = song,
                                isPlaying = isCurrent,
                                isPlaybackActive = isPlaying && isCurrent,
                                onClick = { onSongClick(song, p.songs, index, p.title) },
                                onMoreClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    menuSong = song
                                }
                            )
                        }
                    }
                }

                SongMenuSheet(
                    song = menuSong,
                    onDismiss = { menuSong = null },
                    isPlayingCurrent = menuSong?.id == currentPlayingSongId,
                    isPlaybackActive = isPlaying,
                    onPlay = { song ->
                        val index = p.songs.indexOfFirst { it.id == song.id }
                        if (index >= 0) {
                            onSongClick(song, p.songs, index, p.title)
                        }
                    },
                    onPlayNext = onPlayNextClick,
                    onAddToQueue = onAddToQueueClick,
                    onArtistClick = onArtistClick,
                    onResolveArtist = { ref -> musicRepository.resolveArtistPreview(ref).getOrNull() },
                    onResolveDuration = { id -> musicRepository.resolveSongDuration(id).getOrNull() },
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
        }
    }
}
