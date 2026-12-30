package com.openmusic.app.ui.screen.mood

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults.Indicator
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.openmusic.app.data.mapper.ModelMapper
import com.openmusic.app.domain.model.Album
import com.openmusic.app.domain.model.HomeSection
import com.openmusic.app.domain.model.Playlist
import com.openmusic.app.domain.model.Song
import com.openmusic.app.repository.MusicRepository
import com.openmusic.app.ui.component.MediaCard
import com.openmusic.app.ui.component.SkeletonMediaCard
import com.openmusic.app.ui.component.SkeletonSongRow
import com.openmusic.app.ui.component.rememberShimmerBrush
import com.openmusic.app.ui.component.shimmerBackground
import com.openmusic.app.ui.screen.content.DetailTopBar
import com.openmusic.app.ui.screen.content.DetailTrackRow
import com.openmusic.app.ui.theme.OpenMusicTheme
import com.openmusic.app.ui.theme.DesignTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Dedicated category screen displaying curated playlists, albums, and songs for a selected mood or genre.
 *
 * @param categoryTitle Human-readable name of the category (e.g. "Chill", "Workout").
 * @param params InnerTube category browsing parameter token.
 * @param musicRepository Catalog repository for fetching category sections.
 * @param onSongClick Invoked when a track is clicked.
 * @param onAlbumClick Invoked when an album card is clicked.
 * @param onPlaylistClick Invoked when a playlist card is clicked.
 * @param onBackClick Invoked when back arrow is tapped.
 * @param currentPlayingSongId ID of the currently playing track.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoodCategoryScreen(
    categoryTitle: String,
    params: String,
    musicRepository: MusicRepository,
    onSongClick: (Song) -> Unit,
    onAlbumClick: (Album) -> Unit,
    onPlaylistClick: (Playlist) -> Unit,
    onBackClick: () -> Unit,
    currentPlayingSongId: String?,
    modifier: Modifier = Modifier
) {
    var sections by remember { mutableStateOf<List<HomeSection>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var isRefreshing by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val pullRefreshState = rememberPullToRefreshState()

    suspend fun loadCategoryData(refresh: Boolean) {
        if (refresh) isRefreshing = true else isLoading = true
        errorMessage = null

        withContext(Dispatchers.IO) {
            musicRepository.getMoodCategorySections(params)
                .onSuccess { result ->
                    sections = result
                    isLoading = false
                    isRefreshing = false
                }
                .onFailure { error ->
                    errorMessage = error.message ?: "Failed to load $categoryTitle"
                    isLoading = false
                    isRefreshing = false
                }
        }
    }

    LaunchedEffect(params) {
        loadCategoryData(refresh = false)
    }

    val coroutineScope = rememberCoroutineScope()

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = OpenMusicTheme.colors.background,
        topBar = {
            DetailTopBar(
                kind = ModelMapper.formatCategoryTitle(categoryTitle),
                onBackClick = onBackClick
            )
        }
    ) { innerPadding ->
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = {
                coroutineScope.launch { loadCategoryData(refresh = true) }
            },
            state = pullRefreshState,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            indicator = {
                Indicator(
                    modifier = Modifier.align(Alignment.TopCenter),
                    isRefreshing = isRefreshing,
                    state = pullRefreshState,
                    containerColor = OpenMusicTheme.colors.surfaceElevated,
                    color = OpenMusicTheme.colors.accent
                )
            }
        ) {
            if (isLoading) {
                val brush = rememberShimmerBrush()
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 6.dp,
                        end = 6.dp,
                        top = 18.dp,
                        bottom = DesignTokens.Layout.dockClearance
                    )
                ) {
                    items(
                        count = 3,
                        key = { "mood_skeleton_$it" },
                        contentType = { "mood_skeleton_section" }
                    ) {
                        Column(modifier = Modifier.padding(vertical = 12.dp)) {
                            Box(
                                modifier = Modifier
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                                    .width(160.dp)
                                    .height(20.dp)
                                    .shimmerBackground(brush, RoundedCornerShape(DesignTokens.CornerRadius.xs))
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(
                                    count = 4,
                                    key = { "mood_skeleton_card_$it" },
                                    contentType = { "mood_skeleton_card" }
                                ) {
                                    SkeletonMediaCard(brush = brush, size = 122.dp)
                                }
                            }
                        }
                    }
                }
            } else if (sections.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WifiOff,
                            contentDescription = null,
                            tint = OpenMusicTheme.colors.textMuted,
                            modifier = Modifier.size(32.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = errorMessage ?: "No music available for $categoryTitle",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                            color = OpenMusicTheme.colors.textSecondary
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 12.dp,
                        end = 12.dp,
                        top = 6.dp,
                        bottom = DesignTokens.Layout.dockClearance
                    )
                ) {
                    // Each section is emitted as its own lazy items instead of
                    // one tall block. The list therefore composes/recycles a
                    // single header, row, or card shelf at a time while
                    // scrolling, and content types let lazy layout reuse slots.
                    sections.forEachIndexed { sectionIndex, section ->
                        item(
                            key = "mood_sec_header_$sectionIndex",
                            contentType = "mood_section_header"
                        ) {
                            Text(
                                text = ModelMapper.formatCategoryTitle(section.title),
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 17.5.sp,
                                    lineHeight = 22.sp,
                                    letterSpacing = (-0.3).sp
                                ),
                                color = OpenMusicTheme.colors.textPrimary,
                                modifier = Modifier.padding(
                                    start = 6.dp,
                                    end = 6.dp,
                                    top = 16.dp,
                                    bottom = 6.dp
                                )
                            )
                        }

                        if (section.songs.isNotEmpty()) {
                            val isVideoSection = section.title.contains("video", ignoreCase = true) ||
                                    (section.songs.size > 5 && section.albums.isEmpty() && section.playlists.isEmpty())

                            if (isVideoSection) {
                                item(
                                    key = "mood_video_row_$sectionIndex",
                                    contentType = "mood_video_row"
                                ) {
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 6.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        modifier = Modifier.padding(top = 4.dp)
                                    ) {
                                        items(
                                            items = section.songs,
                                            key = { "mood_song_${sectionIndex}_${it.id}" },
                                            contentType = { "mood_video_card" }
                                        ) { song ->
                                            MediaCard(
                                                title = song.title,
                                                subtitle = song.artistNames,
                                                imageUrl = song.artworkUrl,
                                                size = 122.dp,
                                                onClick = { onSongClick(song) }
                                            )
                                        }
                                    }
                                }
                            } else {
                                itemsIndexed(
                                    items = section.songs.take(5),
                                    key = { songIndex, song ->
                                        "mood_song_${sectionIndex}_${song.id}_$songIndex"
                                    },
                                    contentType = { _, _ -> "mood_song_row" }
                                ) { songIndex, song ->
                                    DetailTrackRow(
                                        song = song,
                                        isPlaying = song.id == currentPlayingSongId,
                                        onClick = { onSongClick(song) },
                                        modifier = if (songIndex == 0) {
                                            Modifier.padding(top = 4.dp)
                                        } else {
                                            Modifier
                                        }
                                    )
                                }
                            }
                        }

                        if (section.albums.isNotEmpty() || section.playlists.isNotEmpty()) {
                            item(
                                key = "mood_card_row_$sectionIndex",
                                contentType = "mood_card_row"
                            ) {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.padding(top = 4.dp)
                                ) {
                                    items(
                                        items = section.albums,
                                        key = { "mood_alb_${sectionIndex}_${it.id}" },
                                        contentType = { "album_card" }
                                    ) { album ->
                                        MediaCard(
                                            title = album.title,
                                            subtitle = album.artistNames,
                                            imageUrl = album.artworkUrl,
                                            size = 122.dp,
                                            onClick = { onAlbumClick(album) }
                                        )
                                    }
                                    items(
                                        items = section.playlists,
                                        key = { "mood_pl_${sectionIndex}_${it.id}" },
                                        contentType = { "playlist_card" }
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

                        // Replaces the old per-section bottom padding while
                        // keeping the exact vertical rhythm between sections.
                        item(
                            key = "mood_sec_gap_$sectionIndex",
                            contentType = "mood_section_gap"
                        ) {
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                    }
                }
            }
        }
    }
}
