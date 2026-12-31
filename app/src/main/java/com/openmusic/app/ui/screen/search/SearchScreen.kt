package com.openmusic.app.ui.screen.search

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NorthWest
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.openmusic.app.domain.model.Album
import com.openmusic.app.domain.model.Artist
import com.openmusic.app.domain.model.Playlist
import com.openmusic.app.domain.model.Song
import com.openmusic.app.ui.component.SearchResultsSkeletonView
import com.openmusic.app.ui.component.SkeletonSongRow
import com.openmusic.app.ui.theme.DesignTokens
import com.openmusic.app.ui.theme.OpenMusicTheme

/**
 * Returns whether search category filter chips should be visible: hidden while
 * idle or typing, and shown once a search has been triggered or completed.
 */
internal fun shouldShowSearchChips(
    isLoading: Boolean,
    isFilterLoading: Boolean,
    hasSearchResult: Boolean,
    hasSearchError: Boolean
): Boolean = isLoading || isFilterLoading || hasSearchResult || hasSearchError

/**
 * Search with a flush borderless input bar, sleek filter pills, a slim minimal
 * top-result card and clean borderless result rows.
 */
@Composable
fun SearchScreen(
    viewModel: SearchViewModel,
    onSongClick: (Song) -> Unit,
    onAlbumClick: (Album) -> Unit,
    onArtistClick: (Artist) -> Unit,
    onPlaylistClick: (Playlist) -> Unit,
    currentPlayingSongId: String?,
    likedSongIds: Set<String> = emptySet(),
    onToggleLike: (Song) -> Unit = {},
    onBackClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val query by viewModel.query.collectAsState()
    val searchHistory by viewModel.searchHistory.collectAsState()
    val suggestions by viewModel.suggestions.collectAsState()
    val searchResult by viewModel.searchResult.collectAsState()
    val selectedFilter by viewModel.selectedFilter.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val isFilterLoading by viewModel.isFilterLoading.collectAsState()
    val isLoadingMore by viewModel.isLoadingMore.collectAsState()
    val searchError by viewModel.searchError.collectAsState()

    val focusManager = LocalFocusManager.current
    var isSearchFocused by remember { mutableStateOf(false) }
    val resultsListState = rememberLazyListState()

    LaunchedEffect(selectedFilter, searchResult?.query) {
        if (searchResult != null) resultsListState.scrollToItem(0)
    }

    val resultsTailVisible by remember {
        derivedStateOf {
            val layout = resultsListState.layoutInfo
            val total = layout.totalItemsCount
            total > 0 && layout.visibleItemsInfo.lastOrNull()?.index?.let { it >= total - 3 } == true
        }
    }
    LaunchedEffect(resultsTailVisible, selectedFilter, searchResult?.continuation) {
        if (resultsTailVisible && selectedFilter != SearchFilter.ALL && searchResult?.continuation != null) {
            viewModel.loadMore()
        }
    }

    val showChips = shouldShowSearchChips(
        isLoading = isLoading,
        isFilterLoading = isFilterLoading,
        hasSearchResult = searchResult != null,
        hasSearchError = searchError != null
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(OpenMusicTheme.colors.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .padding(start = 6.dp, end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            focusManager.clearFocus()
                            onBackClick()
                        },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = OpenMusicTheme.colors.textPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(4.dp))

                    BasicTextField(
                        value = query,
                        onValueChange = { viewModel.onQueryChange(it) },
                        modifier = Modifier
                            .weight(1f)
                            .onFocusChanged { isSearchFocused = it.isFocused },
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            color = OpenMusicTheme.colors.textPrimary,
                            fontSize = 16.5.sp
                        ),
                        singleLine = true,
                        cursorBrush = SolidColor(OpenMusicTheme.colors.accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                focusManager.clearFocus()
                                viewModel.search()
                            }
                        ),
                        decorationBox = { innerTextField ->
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                if (query.isEmpty()) {
                                    Text(
                                        text = "Songs, artists, albums, playlists",
                                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.5.sp),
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
                        enter = fadeIn() + scaleIn(initialScale = 0.85f),
                        exit = fadeOut()
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(start = 8.dp)
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(OpenMusicTheme.colors.surfaceElevated)
                                .border(0.75.dp, OpenMusicTheme.colors.border, CircleShape)
                                .clickable { viewModel.clearQuery() },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Clear search",
                                tint = OpenMusicTheme.colors.textSecondary,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                }

                val focusLineFraction by animateFloatAsState(
                    targetValue = if (isSearchFocused) 1f else 0f,
                    animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                    label = "searchFocusLine"
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(0.75.dp)
                            .align(Alignment.BottomCenter)
                            .background(OpenMusicTheme.colors.border)
                    )
                    if (focusLineFraction > 0.01f) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(focusLineFraction)
                                .height(1.5.dp)
                                .background(OpenMusicTheme.colors.accent)
                        )
                    }
                }

                AnimatedVisibility(
                    visible = showChips,
                    enter = expandVertically(tween(180)) + fadeIn(tween(180)),
                    exit = shrinkVertically(tween(150)) + fadeOut(tween(120))
                ) {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val order = listOf(
                            SearchFilter.ALL,
                            SearchFilter.SONGS,
                            SearchFilter.ARTISTS,
                            SearchFilter.ALBUMS,
                            SearchFilter.PLAYLISTS,
                            SearchFilter.VIDEOS
                        )
                        items(order, key = { it.name }) { filter ->
                            val selected = filter == selectedFilter
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(
                                        if (selected) OpenMusicTheme.colors.accent
                                        else OpenMusicTheme.colors.chipSurface
                                    )
                                    .border(
                                        width = 0.75.dp,
                                        color = if (selected) Color.Transparent
                                        else OpenMusicTheme.colors.chipBorder,
                                        shape = RoundedCornerShape(999.dp)
                                    )
                                    .clickable {
                                        focusManager.clearFocus()
                                        viewModel.selectFilter(filter)
                                    }
                                    .padding(horizontal = 13.5.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = filter.label,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                    ),
                                    color = if (selected) OpenMusicTheme.colors.onAccent
                                    else OpenMusicTheme.colors.chipText
                                )
                            }
                        }
                    }
                }
            }

            Box(modifier = Modifier.weight(1f)) {
                when {
                    isLoading -> {
                        SearchResultsSkeletonView(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(top = 4.dp, bottom = DesignTokens.Layout.dockClearance)
                        )
                    }

                    isFilterLoading -> {
                        FilterTabSkeleton(
                            filter = selectedFilter,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(top = 4.dp, bottom = DesignTokens.Layout.dockClearance)
                        )
                    }

                    suggestions.isNotEmpty() && searchResult == null -> {
                        val historyMatches = searchHistory
                            .filter { it.contains(query, ignoreCase = true) && it != query }
                            .take(4)
                        val freshSuggestions = suggestions.filter { suggestion ->
                            historyMatches.none { it.equals(suggestion, ignoreCase = true) }
                        }
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(top = 4.dp, bottom = DesignTokens.Layout.dockClearance)
                        ) {
                            items(historyMatches, key = { "hm_$it" }) { historyItem ->
                                SuggestionRow(
                                    text = historyItem,
                                    icon = Icons.Rounded.History,
                                    onClick = {
                                        focusManager.clearFocus()
                                        viewModel.search(historyItem)
                                    },
                                    onInsert = { viewModel.insertQuery(historyItem) }
                                )
                            }
                            items(freshSuggestions, key = { "sg_$it" }) { suggestion ->
                                SuggestionRow(
                                    text = suggestion,
                                    icon = Icons.AutoMirrored.Rounded.TrendingUp,
                                    onClick = {
                                        focusManager.clearFocus()
                                        viewModel.search(suggestion)
                                    },
                                    onInsert = { viewModel.insertQuery(suggestion) }
                                )
                            }
                        }
                    }

                    searchResult != null -> {
                        val result = searchResult!!
                        val hasAnyResults = result.songs.isNotEmpty() || result.videos.isNotEmpty() ||
                            result.albums.isNotEmpty() || result.artists.isNotEmpty() ||
                            result.playlists.isNotEmpty()

                        if (!hasAnyResults) {
                            EmptySearchState(
                                title = "No results for \"${result.query}\"",
                                message = "Try another song, artist, album, or playlist"
                            )
                        } else {
                            LazyColumn(
                                state = resultsListState,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(top = 2.dp, bottom = DesignTokens.Layout.dockClearance)
                            ) {
                                if (selectedFilter == SearchFilter.ALL) {
                                    item(key = "top_result") {
                                        val topArtist = result.topArtist
                                        val topSong = result.topSong ?: if (topArtist == null && result.topAlbum == null && result.topPlaylist == null) result.songs.firstOrNull() else null
                                        val topAlbum = result.topAlbum
                                        val topPlaylist = result.topPlaylist
                                        when {
                                            topArtist != null -> TopResultCard(
                                                title = topArtist.name,
                                                subtitle = topArtist.subscribers ?: "",
                                                typeLabel = "Artist",
                                                imageUrl = topArtist.artworkUrl,
                                                isCircular = true,
                                                onClick = {
                                                    focusManager.clearFocus()
                                                    onArtistClick(topArtist)
                                                }
                                            )
                                            topSong != null -> TopResultCard(
                                                title = topSong.title,
                                                subtitle = topSong.artistNames,
                                                typeLabel = "Song",
                                                imageUrl = topSong.artworkUrl,
                                                isPlaying = topSong.id == currentPlayingSongId,
                                                isExplicit = topSong.isExplicit,
                                                onClick = {
                                                    focusManager.clearFocus()
                                                    onSongClick(topSong)
                                                }
                                            )
                                            topAlbum != null -> TopResultCard(
                                                title = topAlbum.title,
                                                subtitle = topAlbum.artistNames,
                                                typeLabel = "Album",
                                                imageUrl = topAlbum.artworkUrl,
                                                onClick = {
                                                    focusManager.clearFocus()
                                                    onAlbumClick(topAlbum)
                                                }
                                            )
                                            topPlaylist != null -> TopResultCard(
                                                title = topPlaylist.title,
                                                subtitle = topPlaylist.author ?: "YouTube",
                                                typeLabel = "Playlist",
                                                imageUrl = topPlaylist.artworkUrl,
                                                onClick = {
                                                    focusManager.clearFocus()
                                                    onPlaylistClick(topPlaylist)
                                                }
                                            )
                                        }
                                    }

                                    if (result.songs.isNotEmpty()) {
                                        item(key = "hdr_songs") {
                                            SearchSectionHeader(
                                                title = "Songs",
                                                actionText = if (result.songs.size > 4) "See all" else null,
                                                onActionClick = {
                                                    focusManager.clearFocus()
                                                    viewModel.selectFilter(SearchFilter.SONGS)
                                                }
                                            )
                                        }
                                        items(result.songs.take(4), key = { "s_${it.id}" }) { song ->
                                            SearchSongRow(
                                                title = song.title,
                                                subtitle = song.artistNames,
                                                imageUrl = song.artworkUrl,
                                                isPlaying = song.id == currentPlayingSongId,
                                                isLiked = song.id in likedSongIds,
                                                isExplicit = song.isExplicit,
                                                onToggleLike = { onToggleLike(song) },
                                                onClick = {
                                                    focusManager.clearFocus()
                                                    onSongClick(song)
                                                }
                                            )
                                        }
                                    }

                                    if (result.artists.isNotEmpty()) {
                                        item(key = "hdr_artists") {
                                            SearchSectionHeader(
                                                title = "Artists",
                                                actionText = if (result.artists.size > 4) "See all" else null,
                                                onActionClick = {
                                                    focusManager.clearFocus()
                                                    viewModel.selectFilter(SearchFilter.ARTISTS)
                                                }
                                            )
                                        }
                                        items(result.artists.take(4), key = { "ar_${it.id}" }) { artist ->
                                            SearchCollectionRow(
                                                title = artist.name,
                                                subtitle = formatSearchMeta("Artist", artist.subscribers),
                                                imageUrl = artist.artworkUrl,
                                                isCircular = true,
                                                onClick = {
                                                    focusManager.clearFocus()
                                                    onArtistClick(artist)
                                                }
                                            )
                                        }
                                    }

                                    if (result.albums.isNotEmpty()) {
                                        item(key = "hdr_albums") {
                                            SearchSectionHeader(
                                                title = "Albums",
                                                actionText = if (result.albums.size > 4) "See all" else null,
                                                onActionClick = {
                                                    focusManager.clearFocus()
                                                    viewModel.selectFilter(SearchFilter.ALBUMS)
                                                }
                                            )
                                        }
                                        items(result.albums.take(4), key = { "a_${it.id}" }) { album ->
                                            SearchCollectionRow(
                                                title = album.title,
                                                subtitle = formatSearchMeta("Album", album.artistNames),
                                                imageUrl = album.artworkUrl,
                                                onClick = {
                                                    focusManager.clearFocus()
                                                    onAlbumClick(album)
                                                }
                                            )
                                        }
                                    }

                                    if (result.playlists.isNotEmpty()) {
                                        item(key = "hdr_playlists") {
                                            SearchSectionHeader(
                                                title = "Playlists",
                                                actionText = if (result.playlists.size > 4) "See all" else null,
                                                onActionClick = {
                                                    focusManager.clearFocus()
                                                    viewModel.selectFilter(SearchFilter.PLAYLISTS)
                                                }
                                            )
                                        }
                                        items(result.playlists.take(4), key = { "p_${it.id}" }) { playlist ->
                                            SearchCollectionRow(
                                                title = playlist.title,
                                                subtitle = formatSearchMeta("Playlist", playlist.author ?: "YouTube"),
                                                imageUrl = playlist.artworkUrl,
                                                onClick = {
                                                    focusManager.clearFocus()
                                                    onPlaylistClick(playlist)
                                                }
                                            )
                                        }
                                    }

                                    if (result.videos.isNotEmpty()) {
                                        item(key = "hdr_videos") {
                                            SearchSectionHeader(
                                                title = "Videos",
                                                actionText = if (result.videos.size > 4) "See all" else null,
                                                onActionClick = {
                                                    focusManager.clearFocus()
                                                    viewModel.selectFilter(SearchFilter.VIDEOS)
                                                }
                                            )
                                        }
                                        items(result.videos.take(4), key = { "v_${it.id}" }) { video ->
                                            SearchSongRow(
                                                title = video.title,
                                                subtitle = video.artistNames,
                                                imageUrl = video.artworkUrl,
                                                isPlaying = video.id == currentPlayingSongId,
                                                isLiked = video.id in likedSongIds,
                                                isExplicit = video.isExplicit,
                                                onToggleLike = { onToggleLike(video) },
                                                onClick = {
                                                    focusManager.clearFocus()
                                                    onSongClick(video)
                                                }
                                            )
                                        }
                                    }
                                }

                                if (selectedFilter != SearchFilter.ALL) {
                                    val header = when (selectedFilter) {
                                        SearchFilter.SONGS -> "Songs" to result.songs.size
                                        SearchFilter.VIDEOS -> "Videos" to result.videos.size
                                        SearchFilter.ALBUMS -> "Albums" to result.albums.size
                                        SearchFilter.ARTISTS -> "Artists" to result.artists.size
                                        SearchFilter.PLAYLISTS -> "Playlists" to result.playlists.size
                                        SearchFilter.ALL -> "Results" to 0
                                    }
                                    item(key = "filter_header") {
                                        SearchSectionHeader(
                                            title = "${header.first} · ${header.second}",
                                            topPadding = 8.dp
                                        )
                                    }

                                    when (selectedFilter) {
                                        SearchFilter.SONGS -> items(result.songs, key = { "fs_${it.id}" }) { song ->
                                            SearchSongRow(
                                                title = song.title,
                                                subtitle = song.artistNames,
                                                imageUrl = song.artworkUrl,
                                                isPlaying = song.id == currentPlayingSongId,
                                                isLiked = song.id in likedSongIds,
                                                isExplicit = song.isExplicit,
                                                onToggleLike = { onToggleLike(song) },
                                                onClick = {
                                                    focusManager.clearFocus()
                                                    onSongClick(song)
                                                }
                                            )
                                        }
                                        SearchFilter.VIDEOS -> items(result.videos, key = { "fv_${it.id}" }) { video ->
                                            SearchSongRow(
                                                title = video.title,
                                                subtitle = video.artistNames,
                                                imageUrl = video.artworkUrl,
                                                isPlaying = video.id == currentPlayingSongId,
                                                isLiked = video.id in likedSongIds,
                                                isExplicit = video.isExplicit,
                                                onToggleLike = { onToggleLike(video) },
                                                onClick = {
                                                    focusManager.clearFocus()
                                                    onSongClick(video)
                                                }
                                            )
                                        }
                                        SearchFilter.ALBUMS -> items(result.albums, key = { "fa_${it.id}" }) { album ->
                                            SearchCollectionRow(
                                                title = album.title,
                                                subtitle = formatSearchMeta("Album", album.artistNames),
                                                imageUrl = album.artworkUrl,
                                                onClick = {
                                                    focusManager.clearFocus()
                                                    onAlbumClick(album)
                                                }
                                            )
                                        }
                                        SearchFilter.ARTISTS -> items(result.artists, key = { "far_${it.id}" }) { artist ->
                                            SearchCollectionRow(
                                                title = artist.name,
                                                subtitle = formatSearchMeta("Artist", artist.subscribers),
                                                imageUrl = artist.artworkUrl,
                                                isCircular = true,
                                                onClick = {
                                                    focusManager.clearFocus()
                                                    onArtistClick(artist)
                                                }
                                            )
                                        }
                                        SearchFilter.PLAYLISTS -> items(result.playlists, key = { "fp_${it.id}" }) { playlist ->
                                            SearchCollectionRow(
                                                title = playlist.title,
                                                subtitle = formatSearchMeta("Playlist", playlist.author ?: "YouTube"),
                                                imageUrl = playlist.artworkUrl,
                                                onClick = {
                                                    focusManager.clearFocus()
                                                    onPlaylistClick(playlist)
                                                }
                                            )
                                        }
                                        SearchFilter.ALL -> Unit
                                    }
                                }

                                if (isLoadingMore && selectedFilter != SearchFilter.ALL) {
                                    item(key = "loading_more") {
                                        Column(modifier = Modifier.padding(top = 8.dp)) {
                                            val isArtists = selectedFilter == SearchFilter.ARTISTS
                                            repeat(3) {
                                                SkeletonSongRow(
                                                    isCircular = isArtists,
                                                    showTrailing = selectedFilter == SearchFilter.ALBUMS ||
                                                        selectedFilter == SearchFilter.PLAYLISTS,
                                                    thumbSize = 46.dp
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    searchError != null -> {
                        ErrorSearchState(
                            errorDetail = searchError,
                            onRetry = {
                                focusManager.clearFocus()
                                if (selectedFilter == SearchFilter.ALL) viewModel.search()
                                else viewModel.selectFilter(selectedFilter)
                            }
                        )
                    }

                    else -> {
                        if (searchHistory.isNotEmpty()) {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(top = 10.dp, bottom = DesignTokens.Layout.dockClearance)
                            ) {
                                item(key = "recent_hdr") {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 16.dp, end = 10.dp, top = 8.dp, bottom = 4.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Recent searches",
                                            style = MaterialTheme.typography.titleMedium.copy(
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                letterSpacing = (-0.1).sp
                                            ),
                                            color = OpenMusicTheme.colors.textSecondary
                                        )
                                        TextButton(
                                            onClick = { viewModel.clearAllHistory() },
                                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = "Clear",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = OpenMusicTheme.colors.textSecondary
                                            )
                                        }
                                    }
                                }
                                items(searchHistory.take(6), key = { "rh_$it" }) { historyItem ->
                                    RecentSearchRow(
                                        text = historyItem,
                                        onClick = {
                                            focusManager.clearFocus()
                                            viewModel.search(historyItem)
                                        },
                                        onInsert = { viewModel.insertQuery(historyItem) },
                                        onRemove = { viewModel.deleteHistoryItem(historyItem) }
                                    )
                                }
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 32.dp),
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
                                            imageVector = Icons.Rounded.Search,
                                            contentDescription = null,
                                            tint = OpenMusicTheme.colors.controlInactive,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(14.dp))
                                    Text(
                                        text = "Search songs, artists, albums, or playlists",
                                        style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                                        color = OpenMusicTheme.colors.textSecondary,
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SuggestionRow(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    onInsert: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = OpenMusicTheme.colors.textMuted,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.titleLarge,
            color = OpenMusicTheme.colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        IconButton(onClick = onInsert, modifier = Modifier.size(34.dp)) {
            Icon(
                imageVector = Icons.Rounded.NorthWest,
                contentDescription = "Insert query",
                tint = OpenMusicTheme.colors.textSecondary,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun RecentSearchRow(
    text: String,
    onClick: () -> Unit,
    onInsert: () -> Unit,
    onRemove: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Rounded.History,
            contentDescription = null,
            tint = OpenMusicTheme.colors.textMuted,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.titleLarge,
            color = OpenMusicTheme.colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        IconButton(onClick = onInsert, modifier = Modifier.size(30.dp)) {
            Icon(
                imageVector = Icons.Rounded.NorthWest,
                contentDescription = "Insert query",
                tint = OpenMusicTheme.colors.textSecondary,
                modifier = Modifier.size(15.dp)
            )
        }
        IconButton(onClick = onRemove, modifier = Modifier.size(30.dp)) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Remove recent search",
                tint = OpenMusicTheme.colors.textMuted,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

@Composable
private fun EmptySearchState(title: String, message: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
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
                    imageVector = Icons.Rounded.SearchOff,
                    contentDescription = null,
                    tint = OpenMusicTheme.colors.controlInactive,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = OpenMusicTheme.colors.textPrimary,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = OpenMusicTheme.colors.textSecondary,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
    }
}

@Composable
private fun ErrorSearchState(errorDetail: String?, onRetry: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = Icons.Rounded.WifiOff,
                contentDescription = null,
                tint = OpenMusicTheme.colors.textMuted,
                modifier = Modifier.size(28.dp)
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "Couldn't load results",
                style = MaterialTheme.typography.titleLarge,
                color = OpenMusicTheme.colors.textPrimary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = errorDetail ?: "Check your connection and try again",
                style = MaterialTheme.typography.bodySmall,
                color = OpenMusicTheme.colors.textSecondary,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            Spacer(modifier = Modifier.height(18.dp))
            Button(
                onClick = onRetry,
                colors = ButtonDefaults.buttonColors(
                    containerColor = OpenMusicTheme.colors.accent,
                    contentColor = OpenMusicTheme.colors.onAccent
                ),
                shape = RoundedCornerShape(999.dp),
                contentPadding = PaddingValues(horizontal = 22.dp, vertical = 10.dp)
            ) {
                Text("Try again", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
