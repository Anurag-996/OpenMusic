package com.openmusic.app.ui.screen.content

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.openmusic.app.domain.model.Album
import com.openmusic.app.util.resize
import com.openmusic.app.domain.model.Artist
import com.openmusic.app.domain.model.Playlist
import com.openmusic.app.domain.model.Song
import com.openmusic.app.repository.MusicRepository
import com.openmusic.app.ui.component.ArtistSkeletonView
import com.openmusic.app.ui.component.MediaCard
import com.openmusic.app.ui.component.SongMenuSheet
import com.openmusic.app.ui.theme.OpenMusicTheme
import com.openmusic.app.ui.theme.DesignTokens
import kotlinx.coroutines.launch

/**
 * Detail screen displaying an artist profile with avatar, subscriber count,
 * top popular songs, and discography albums carousel.
 *
 * @param artistId Channel or browse identifier of the artist.
 * @param musicRepository Catalog data repository.
 * @param onSongClick Invoked when a song is tapped.
 * @param onAlbumClick Invoked when an album card is tapped.
 * @param onBackClick Invoked when the back arrow is tapped.
 * @param currentPlayingSongId ID of the active track.
 * @param modifier Composable modifier.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArtistScreen(
    artistId: String,
    musicRepository: MusicRepository,
    onSongClick: (Song, String?) -> Unit,
    onAlbumClick: (Album) -> Unit,
    onArtistClick: (String) -> Unit = {},
    onPlaylistClick: (Playlist) -> Unit = {},
    onShuffleClick: (List<Song>, String?) -> Unit = { _, _ -> },
    onRadioClick: (List<Song>, String?) -> Unit = { _, _ -> },
    onPlayNextClick: (Song) -> Unit = {},
    onAddToQueueClick: (Song) -> Unit = {},
    onBackClick: () -> Unit,
    currentPlayingSongId: String?,
    modifier: Modifier = Modifier
) {
    var artist by remember { mutableStateOf<Artist?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var menuSong by remember { mutableStateOf<Song?>(null) }
    val coroutineScope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current

    fun load() {
        coroutineScope.launch {
            isLoading = true
            errorMessage = null
            musicRepository.getArtist(artistId)
                .onSuccess {
                    artist = it
                    isLoading = false
                }
                .onFailure {
                    errorMessage = it.localizedMessage ?: "Failed to load artist"
                    isLoading = false
                }
        }
    }

    LaunchedEffect(artistId) {
        load()
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        if (isLoading) {
            // Banner is edge-to-edge like the content: only bottom inset applies.
            ArtistSkeletonView(
                modifier = Modifier.padding(bottom = innerPadding.calculateBottomPadding())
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
        } else if (artist != null) {
            val a = artist!!
            var aboutExpanded by remember(a.id) { mutableStateOf(false) }
            val topSongs = remember(a) {
                a.sections.firstOrNull {
                    it.title.contains("top", ignoreCase = true) ||
                        it.title.equals("songs", ignoreCase = true)
                }?.songs?.takeIf { it.isNotEmpty() }
                    ?: a.sections.firstOrNull { it.songs.isNotEmpty() }?.songs
                    ?: emptyList()
            }
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = innerPadding.calculateBottomPadding()),
                contentPadding = PaddingValues(bottom = DesignTokens.Layout.dockClearance)
            ) {
                item(key = "artist_hero", contentType = "artist_hero") {
                    // Full-bleed banner portrait with fade + overlay navigation
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(340.dp)
                    ) {
                        val bannerArtworkUrl = remember(a.artworkUrl) {
                            a.artworkUrl?.resize(width = 1080)
                        }
                        AsyncImage(
                            model = bannerArtworkUrl,
                            contentDescription = a.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        0.0f to Color.Transparent,
                                        0.55f to Color.Black.copy(alpha = 0.35f),
                                        1.0f to MaterialTheme.colorScheme.background
                                    )
                                )
                        )
                        IconButton(
                            onClick = onBackClick,
                            modifier = Modifier
                                .statusBarsPadding()
                                .padding(start = 10.dp, top = 6.dp)
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.40f))
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.BottomStart)
                                .padding(horizontal = 10.dp, vertical = 12.dp)
                        ) {
                            Text(
                                text = a.name,
                                style = MaterialTheme.typography.headlineLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 28.sp,
                                    letterSpacing = (-0.5).sp,
                                    shadow = Shadow(
                                        color = Color.Black.copy(alpha = 0.6f),
                                        offset = Offset(0f, 2f),
                                        blurRadius = 8f
                                    )
                                ),
                                color = Color.White
                            )
                            val stats = listOfNotNull(
                                a.subscribers?.let { "$it subscribers" },
                                a.monthlyListeners
                            )
                            if (stats.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = stats.joinToString(" • "),
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                                    color = Color.White.copy(alpha = 0.75f)
                                )
                            }
                        }
                    }
                }

                // Action row: Radio pill + shuffle-play FAB, one shared height
                if (topSongs.isNotEmpty()) {
                    item(key = "artist_actions", contentType = "artist_actions") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp)
                                .padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val seed = topSongs.first()
                                    coroutineScope.launch {
                                        val related = musicRepository.getRelatedSongs(seed.id).getOrNull().orEmpty()
                                        val radioLabel = a.name.takeIf { it.isNotBlank() }?.let { "$it Radio" } ?: "Artist Radio"
                                        onRadioClick(listOf(seed) + related.filter { it.id != seed.id }.take(24), radioLabel)
                                    }
                                },
                                shape = RoundedCornerShape(DesignTokens.CornerRadius.full),
                                border = androidx.compose.foundation.BorderStroke(0.75.dp, OpenMusicTheme.colors.borderStrong),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = Color.Transparent,
                                    contentColor = OpenMusicTheme.colors.textPrimary
                                ),
                                contentPadding = PaddingValues(horizontal = 18.dp),
                                modifier = Modifier.fillMaxHeight()
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Radio,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = OpenMusicTheme.colors.textPrimary
                                )
                                Spacer(modifier = Modifier.width(7.dp))
                                Text(
                                    text = "Radio",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.5.sp
                                    )
                                )
                            }
                            Spacer(modifier = Modifier.weight(1f))
                            Surface(
                                onClick = { onShuffleClick(topSongs.shuffled(), a.name) },
                                shape = CircleShape,
                                color = OpenMusicTheme.colors.accent,
                                modifier = Modifier.size(44.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Shuffle,
                                        contentDescription = "Shuffle play",
                                        tint = OpenMusicTheme.colors.onAccent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // About section (plain minimal text with expand/collapse)
                if (!a.description.isNullOrBlank()) {
                    item(key = "artist_about", contentType = "artist_about") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 10.dp, end = 10.dp, top = 20.dp, bottom = 8.dp)
                        ) {
                            Text(
                                text = "About",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 16.5.sp
                                ),
                                color = OpenMusicTheme.colors.textPrimary
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = a.description,
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
                                color = OpenMusicTheme.colors.textSecondary,
                                maxLines = if (aboutExpanded) Int.MAX_VALUE else 3,
                                overflow = TextOverflow.Ellipsis
                            )
                            TextButton(
                                onClick = { aboutExpanded = !aboutExpanded },
                                contentPadding = PaddingValues(horizontal = 0.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = if (aboutExpanded) "Show less" else "Show more",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.5.sp
                                    ),
                                    color = OpenMusicTheme.colors.accentBright
                                )
                            }
                        }
                    }
                }

                // Dynamic artist page sections (Top songs, Albums, Singles,
                // Videos, Playlists, Fans might also like)
                a.sections.forEach { section ->
                    if (section.songs.isNotEmpty()) {
                        item(
                            key = "sec_songs_${section.title}",
                            contentType = "artist_section_header"
                        ) {
                            ArtistSectionHeader(title = section.title)
                        }
                        items(
                            items = section.songs,
                            key = { "sec_song_${section.title}_${it.id}" },
                            contentType = { "artist_song_row" }
                        ) { song ->
                            DetailTrackRow(
                                song = song,
                                isPlaying = song.id == currentPlayingSongId,
                                onClick = { onSongClick(song, a.name) },
                                onMoreClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    menuSong = song
                                }
                            )
                        }
                    }

                    if (section.albums.isNotEmpty() || section.playlists.isNotEmpty()) {
                        item(
                            key = "sec_hdr_${section.title}",
                            contentType = "artist_section_header"
                        ) {
                            ArtistSectionHeader(title = section.title)
                        }
                        item(
                            key = "sec_row_${section.title}",
                            contentType = "artist_card_row"
                        ) {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.padding(top = 2.dp, bottom = 4.dp)
                            ) {
                                items(
                                    items = section.albums,
                                    key = { "sec_alb_${it.id}" },
                                    contentType = { "artist_album_card" }
                                ) { album ->
                                    MediaCard(
                                        title = album.title,
                                        subtitle = album.year ?: album.artistNames,
                                        imageUrl = album.artworkUrl,
                                        size = 122.dp,
                                        onClick = { onAlbumClick(album) }
                                    )
                                }
                                items(
                                    items = section.playlists,
                                    key = { "sec_pl_${it.id}" },
                                    contentType = { "artist_playlist_card" }
                                ) { playlist ->
                                    MediaCard(
                                        title = playlist.title,
                                        subtitle = playlist.author ?: "Playlist",
                                        imageUrl = playlist.artworkUrl,
                                        size = 122.dp,
                                        onClick = { onPlaylistClick(playlist) }
                                    )
                                }
                            }
                        }
                    }

                    if (section.artists.isNotEmpty()) {
                        item(
                            key = "sec_ahdr_${section.title}",
                            contentType = "artist_section_header"
                        ) {
                            ArtistSectionHeader(title = section.title)
                        }
                        item(
                            key = "sec_arow_${section.title}",
                            contentType = "artist_card_row"
                        ) {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.padding(top = 2.dp, bottom = 4.dp)
                            ) {
                                items(
                                    items = section.artists,
                                    key = { "sec_art_${it.id}" },
                                    contentType = { "artist_avatar_card" }
                                ) { related ->
                                    MediaCard(
                                        title = related.name,
                                        subtitle = related.subscribers ?: "Artist",
                                        imageUrl = related.artworkUrl,
                                        size = 122.dp,
                                        isCircular = true,
                                        onClick = { onArtistClick(related.id) }
                                    )
                                }
                            }
                        }
                    }
                }

            }

                SongMenuSheet(
                    song = menuSong,
                    onDismiss = { menuSong = null },
                    isPlayingCurrent = menuSong?.id == currentPlayingSongId,
                    onPlay = { song -> onSongClick(song, artist?.name) },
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

/**
 * Compact section header matching the artist screen's typographic scale.
 */
@Composable
private fun ArtistSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium.copy(
            fontWeight = FontWeight.SemiBold,
            fontSize = 16.5.sp
        ),
        color = OpenMusicTheme.colors.textPrimary,
        modifier = Modifier.padding(
            start = 10.dp,
            end = 10.dp,
            top = 20.dp,
            bottom = 8.dp
        )
    )
}
