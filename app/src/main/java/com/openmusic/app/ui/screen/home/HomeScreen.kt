package com.openmusic.app.ui.screen.home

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults.Indicator
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.openmusic.app.domain.model.Album
import com.openmusic.app.domain.model.ArtistRef
import com.openmusic.app.domain.model.HomeChip
import com.openmusic.app.domain.model.Playlist
import com.openmusic.app.domain.model.Song
import com.openmusic.app.ui.component.SongMenuSheet
import com.openmusic.app.ui.theme.DesignTokens
import com.openmusic.app.ui.theme.OpenMusicTheme
import java.util.Calendar

/**
 * Home discovery feed rebuilt against the OpenMusic mobile design.
 *
 * The editorial greeting and mood pills lead into a compact recently-played
 * grid, borderless Quick Picks rows, 122dp discovery carousels, artist
 * portraits and the real InnerTube catalog (including podcasts) rendered in
 * the same visual language.
 */
private data class HomeFeedProjections(
    val speedDialSongs: List<Song>,
    val recentSongs: List<Song>,
    val discoverySongs: List<Song>,
    val similarAnchorName: String,
    val similarAnchorRef: ArtistRef?,
    val similarAnchorKey: String?,
    val similarFallbackArtwork: String?,
    val similarSongs: List<Song>,
    val heavyRotation: List<Song>,
    val yourMixSongs: List<Song>,
    val extraShelves: List<RecommendationShelf>
)

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onSongClick: (Song) -> Unit,
    onAlbumClick: (Album) -> Unit,
    onArtistClick: (String) -> Unit,
    onPlaylistClick: (Playlist) -> Unit,
    onMoodCategoryClick: (title: String, params: String) -> Unit,
    onExploreMoodsAndGenresClick: () -> Unit = {},
    onExploreMoodsClick: () -> Unit = onExploreMoodsAndGenresClick,
    onExploreGenresClick: () -> Unit = onExploreMoodsAndGenresClick,
    onProfileClick: () -> Unit = {},
    onPlayNextClick: (Song) -> Unit = {},
    onAddToQueueClick: (Song) -> Unit = {},
    onPlayAllClick: (List<Song>) -> Unit = { songs -> songs.firstOrNull()?.let(onSongClick) },
    currentPlayingSongId: String?,
    likedSongIds: Set<String> = emptySet(),
    onToggleLike: (Song) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val feedState by viewModel.feedState.collectAsState()
    val resolvedArtistPreviews by viewModel.resolvedArtistPreviews.collectAsState()
    val pullRefreshState = rememberPullToRefreshState()

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onScreenResumed()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val greeting = remember {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        when (hour) {
            in 5..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            in 17..20 -> "Good evening"
            else -> "Good night"
        }
    }

    val haptics = LocalHapticFeedback.current
    var menuSong by remember { mutableStateOf<Song?>(null) }
    val openMenu: (Song) -> Unit = remember(haptics) {
        { song ->
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            menuSong = song
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        if (!feedState.hasAnyContent && feedState.errorMessage != null) {
            StateErrorView(
                icon = Icons.Rounded.WifiOff,
                title = "Couldn't connect to music",
                message = feedState.errorMessage ?: "Please check your connection and try again.",
                onRetry = { viewModel.loadCatalog() },
                modifier = Modifier.padding(innerPadding)
            )
            return@Scaffold
        }

        val listState = rememberLazyListState()
        var filterChangeConsumed by remember { mutableStateOf(false) }
        LaunchedEffect(feedState.selectedChip, feedState.selectedMoodGenre) {
            if (filterChangeConsumed) listState.scrollToItem(0)
            filterChangeConsumed = true
        }

        val isFiltered = feedState.selectedChip != null || feedState.selectedMoodGenre != null

        // Real-data projections memoized on feedState so scroll ticks, active
        // song changes, or opening the menu never re-allocate shelf lists.
        val projections = remember(feedState) {
            val speedDialSongs = feedState.speedDialItems.mapNotNull { it.song }.distinctBy { it.id }
            if (!feedState.isPersonalized) {
                return@remember HomeFeedProjections(
                    speedDialSongs = speedDialSongs,
                    recentSongs = emptyList(),
                    discoverySongs = emptyList(),
                    similarAnchorName = "",
                    similarAnchorRef = null,
                    similarAnchorKey = null,
                    similarFallbackArtwork = null,
                    similarSongs = emptyList(),
                    heavyRotation = emptyList(),
                    yourMixSongs = emptyList(),
                    extraShelves = emptyList()
                )
            }
            val recentSongs = (listOfNotNull(feedState.continueListening) + speedDialSongs)
                .distinctBy { it.id }
                .take(6)
                .ifEmpty { feedState.quickPicks.take(6) }
            val recentIds = recentSongs.mapTo(HashSet(recentSongs.size)) { it.id }

            val discoveryShelf = feedState.recommendedShelves.firstOrNull {
                it.songs.isNotEmpty() && (
                    it.title.contains("daily", ignoreCase = true) ||
                        it.title.contains("discover", ignoreCase = true) ||
                        it.title.contains("mix", ignoreCase = true)
                    )
            }
            val discoverySongs = discoveryShelf?.songs?.take(10)
                ?: feedState.quickPicks.drop(5).take(10)
            val usedShelfIds = mutableSetOf<String>()
            if (discoveryShelf != null) usedShelfIds.add(discoveryShelf.id)

            // Prefer the artist-anchored "Similar to …" shelf for the dedicated
            // section. Falling back to "because" shelves (whose titles differ)
            // keeps a single "Similar to" heading on screen instead of showing
            // the artist shelf twice.
            val similarShelf = feedState.recommendedShelves.firstOrNull {
                it.id !in usedShelfIds && it.songs.isNotEmpty() &&
                    it.title.contains("similar", ignoreCase = true)
            } ?: feedState.recommendedShelves.firstOrNull {
                it.id !in usedShelfIds && it.songs.isNotEmpty() &&
                    it.title.contains("because", ignoreCase = true)
            }
            if (similarShelf != null) usedShelfIds.add(similarShelf.id)
            val similarAnchorSong = feedState.continueListening
                ?: recentSongs.firstOrNull()
                ?: feedState.quickPicks.firstOrNull()
            val isArtistSimilarShelf = similarShelf?.anchorArtist != null ||
                similarShelf?.title?.startsWith("Similar to ", ignoreCase = true) == true
            val similarAnchorName = similarShelf?.anchorArtist?.name
                ?: similarShelf?.title
                    ?.substringAfter("Similar to ", missingDelimiterValue = "")
                    ?.takeIf { it.isNotBlank() }
                ?: feedState.becauseYouListenedToTitle
                ?: similarAnchorSong?.artists?.firstOrNull()?.name
                ?: similarShelf?.subtitle
                ?: "Your taste"
            val similarSongs = (similarShelf?.songs.orEmpty().ifEmpty {
                feedState.becauseYouListenedToSongs
            }).ifEmpty {
                feedState.quickPicks.drop(8).take(10)
            }.take(10)

            val heavyRotation = feedState.heavyRotation.ifEmpty {
                speedDialSongs.drop(6).take(10)
            }
            val yourMixSongs = speedDialSongs.filter { it.id !in recentIds }.take(12)

            val similarAnchorRef = if (isArtistSimilarShelf) {
                similarShelf?.anchorArtist ?: ArtistRef(id = "", name = similarAnchorName)
            } else {
                similarAnchorSong?.artists?.firstOrNull()
            }
            val similarAnchorKey = similarAnchorRef?.let { homeArtistKey(it.id, it.name) }

            HomeFeedProjections(
                speedDialSongs = speedDialSongs,
                recentSongs = recentSongs,
                discoverySongs = discoverySongs,
                similarAnchorName = similarAnchorName,
                similarAnchorRef = similarAnchorRef,
                similarAnchorKey = similarAnchorKey,
                similarFallbackArtwork = if (isArtistSimilarShelf) null else similarAnchorSong?.artworkUrl,
                similarSongs = similarSongs,
                heavyRotation = heavyRotation,
                yourMixSongs = yourMixSongs,
                extraShelves = feedState.recommendedShelves.filter { it.id !in usedShelfIds }
            )
        }

        val artistPool = remember(feedState, resolvedArtistPreviews, projections.speedDialSongs) {
            buildHomeArtistPool(
                catalogSections = feedState.catalogSections,
                recommendedSongs = feedState.recommendedShelves.flatMap { it.songs },
                quickPicks = feedState.quickPicks,
                speedDialSongs = projections.speedDialSongs,
                resolvedPreviews = resolvedArtistPreviews,
                cachedLookup = viewModel::cachedArtistPreview
            )
        }
        val resolvedSimilarArtistArtwork = remember(projections.similarAnchorKey, projections.similarAnchorRef, resolvedArtistPreviews) {
            projections.similarAnchorKey?.let { key ->
                val preview = if (resolvedArtistPreviews.containsKey(key)) {
                    resolvedArtistPreviews[key]
                } else {
                    projections.similarAnchorRef?.let(viewModel::cachedArtistPreview)
                }
                preview?.artworkUrl
            }
        }
        val portraitRequests = remember(artistPool, projections.similarAnchorRef, resolvedSimilarArtistArtwork) {
            val anchorRequest = projections.similarAnchorRef?.takeIf { resolvedSimilarArtistArtwork == null }?.let {
                HomeArtist(id = it.id, name = it.name, artworkUrl = null, lookupKey = homeArtistKey(it.id, it.name))
            }
            (artistPool + listOfNotNull(anchorRequest)).distinctBy { it.lookupKey }
        }
        val portraitRequestKeys = remember(portraitRequests) {
            portraitRequests.joinToString("|") { it.lookupKey }
        }
        LaunchedEffect(portraitRequestKeys) {
            viewModel.resolveArtistPortraits(portraitRequests)
        }

        val onPlayQuickPicks: () -> Unit = remember(feedState.quickPicks, onPlayAllClick) {
            { onPlayAllClick(feedState.quickPicks.take(5)) }
        }
        val onToggleChip: (HomeChip?) -> Unit = remember(viewModel) {
            { viewModel.toggleChip(it) }
        }
        val onArtistTileClick: (HomeArtist) -> Unit = remember(viewModel, onArtistClick) {
            { artist ->
                val id = artist.id
                if (id != null && id.startsWith("UC")) {
                    onArtistClick(id)
                } else {
                    viewModel.resolveArtistId(artist.name) { resolved ->
                        resolved?.let(onArtistClick)
                    }
                }
            }
        }

        PullToRefreshBox(
            isRefreshing = feedState.isRefreshing,
            onRefresh = { viewModel.refresh() },
            state = pullRefreshState,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            indicator = {
                Indicator(
                    modifier = Modifier.align(Alignment.TopCenter),
                    isRefreshing = feedState.isRefreshing,
                    state = pullRefreshState,
                    containerColor = OpenMusicTheme.colors.surfaceElevated,
                    color = OpenMusicTheme.colors.accent
                )
            }
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = DesignTokens.Layout.dockClearance)
            ) {
                item(key = "home_greeting", contentType = "header") {
                    Text(
                        text = greeting,
                        style = MaterialTheme.typography.displayLarge,
                        color = OpenMusicTheme.colors.textPrimary,
                        modifier = Modifier.padding(start = 10.dp, end = 10.dp, top = 22.dp, bottom = 14.dp)
                    )
                }

                item(key = "home_moods", contentType = "chips") {
                    HomeMoodStrip(
                        chips = feedState.chips,
                        selectedChip = feedState.selectedChip,
                        onChipClick = onToggleChip
                    )
                }

                if (!isFiltered) {
                    if (projections.recentSongs.isNotEmpty()) {
                        item(key = "home_recent", contentType = "recent_grid") {
                            RecentlyPlayedGrid(
                                songs = projections.recentSongs,
                                currentPlayingSongId = currentPlayingSongId,
                                onSongClick = onSongClick,
                                onMenuClick = openMenu,
                                modifier = Modifier.padding(bottom = 22.dp)
                            )
                        }
                    }

                    if (feedState.quickPicks.isNotEmpty()) {
                        item(key = "home_quick_picks", contentType = "quick_picks") {
                            QuickPicksList(
                                songs = feedState.quickPicks,
                                currentPlayingSongId = currentPlayingSongId,
                                onSongClick = onSongClick,
                                onMenuClick = openMenu,
                                onPlayAll = onPlayQuickPicks,
                                modifier = Modifier.padding(bottom = 24.dp)
                            )
                        }
                    }

                    if (projections.discoverySongs.isNotEmpty()) {
                        item(key = "home_discovery", contentType = "square_shelf") {
                            SquareSongShelf(
                                title = "Daily Discovery",
                                songs = projections.discoverySongs,
                                currentPlayingSongId = currentPlayingSongId,
                                onSongClick = onSongClick,
                                onMenuClick = openMenu,
                                modifier = Modifier.padding(bottom = 24.dp)
                            )
                        }
                    }

                    if (projections.similarSongs.isNotEmpty()) {
                        item(key = "home_similar", contentType = "similar_shelf") {
                            SimilarToShelf(
                                anchorName = projections.similarAnchorName,
                                anchorArtwork = resolvedSimilarArtistArtwork ?: projections.similarFallbackArtwork,
                                songs = projections.similarSongs,
                                currentPlayingSongId = currentPlayingSongId,
                                onSongClick = onSongClick,
                                onMenuClick = openMenu,
                                modifier = Modifier.padding(bottom = 24.dp)
                            )
                        }
                    }

                    if (projections.heavyRotation.isNotEmpty()) {
                        item(key = "home_heavy", contentType = "square_shelf") {
                            SquareSongShelf(
                                title = "Heavy Rotation",
                                songs = projections.heavyRotation,
                                currentPlayingSongId = currentPlayingSongId,
                                onSongClick = onSongClick,
                                onMenuClick = openMenu,
                                modifier = Modifier.padding(bottom = 24.dp)
                            )
                        }
                    }

                    if (projections.yourMixSongs.isNotEmpty()) {
                        item(key = "home_your_mix", contentType = "square_shelf") {
                            SquareSongShelf(
                                title = "Your Mix",
                                songs = projections.yourMixSongs,
                                currentPlayingSongId = currentPlayingSongId,
                                onSongClick = onSongClick,
                                onMenuClick = openMenu,
                                modifier = Modifier.padding(bottom = 24.dp)
                            )
                        }
                    }

                    if (artistPool.isNotEmpty()) {
                        item(key = "home_artists", contentType = "artist_shelf") {
                            RecommendedArtistsShelf(
                                artists = artistPool,
                                onArtistClick = onArtistTileClick,
                                modifier = Modifier.padding(bottom = 24.dp)
                            )
                        }
                    }

                    // Extra personalized shelves keep the prototype's card language.
                    items(
                        items = projections.extraShelves,
                        key = { "rec_shelf_${it.id}" },
                        contentType = { "recommendation_shelf" }
                    ) { shelf ->
                        Column(modifier = Modifier.padding(bottom = 24.dp)) {
                            if (shelf.songs.isNotEmpty()) {
                                SquareSongShelf(
                                    title = shelf.title,
                                    songs = shelf.songs,
                                    currentPlayingSongId = currentPlayingSongId,
                                    onSongClick = onSongClick,
                                    onMenuClick = openMenu
                                )
                            }
                            if (shelf.albums.isNotEmpty()) {
                                HomeSectionHeader(title = shelf.title)
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    items(
                                        items = shelf.albums,
                                        key = { "rec_alb_${shelf.id}_${it.id}" },
                                        contentType = { "collection_card" }
                                    ) { album ->
                                        CollectionSquareCard(
                                            title = album.title,
                                            subtitle = album.artistNames,
                                            artworkUrl = album.artworkUrl,
                                            onClick = { onAlbumClick(album) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Real catalog sections, including the podcast shelves.
                feedState.catalogSections.forEachIndexed { sectionIndex, section ->
                    catalogSectionItems(
                        section = section,
                        sectionIndex = sectionIndex,
                        onSongClick = onSongClick,
                        onAlbumClick = onAlbumClick,
                        onPlaylistClick = onPlaylistClick,
                        currentPlayingSongId = currentPlayingSongId,
                        onMenuClick = openMenu
                    )
                }

                if (feedState.isCatalogLoading && feedState.catalogSections.isEmpty()) {
                    val isPodcastActive = feedState.selectedChip?.title.equals("Podcasts", ignoreCase = true)
                    if (isPodcastActive) {
                        item(key = "podcast_shimmer_1", contentType = "podcast_shimmer") { PodcastShimmerShelf(isWidescreen = true) }
                        item(key = "podcast_shimmer_2", contentType = "podcast_shimmer") { PodcastShimmerShelf(isWidescreen = true) }
                        item(key = "podcast_shimmer_3", contentType = "podcast_shimmer") { PodcastShimmerShelf(isWidescreen = false) }
                    } else {
                        item(key = "catalog_shimmer_1", contentType = "catalog_shimmer") { CatalogShimmerShelf() }
                        item(key = "catalog_shimmer_2", contentType = "catalog_shimmer") { CatalogShimmerShelf() }
                    }
                }
            }
        }

        SongMenuSheet(
            song = menuSong,
            onDismiss = { menuSong = null },
            isPlayingCurrent = menuSong?.id == currentPlayingSongId,
            isLiked = menuSong?.let { it.id in likedSongIds } ?: false,
            onToggleLike = menuSong?.let { target -> { onToggleLike(target) } },
            onPlay = { song -> onSongClick(song) },
            onPlayNext = onPlayNextClick,
            onAddToQueue = onAddToQueueClick,
            onArtistClick = onArtistClick,
            onResolveArtist = viewModel::resolveArtistPreview,
            onResolveDuration = { id -> viewModel.resolveSongDuration(id) },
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

/** Compact mood strip: 12sp pills, 8dp gaps, accent fill for the active chip. */
@Composable
private fun HomeMoodStrip(
    chips: List<HomeChip>,
    selectedChip: HomeChip?,
    onChipClick: (HomeChip?) -> Unit
) {
    LazyRow(
        contentPadding = PaddingValues(start = 10.dp, end = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 16.dp)
    ) {
        item(key = "chip_all", contentType = "chip") {
            MoodPill(
                label = "All",
                selected = selectedChip == null,
                onClick = { onChipClick(null) }
            )
        }
        items(items = chips, key = { "chip_${it.title}" }, contentType = { "chip" }) { chip ->
            MoodPill(
                label = chip.title,
                selected = selectedChip?.title == chip.title,
                onClick = { onChipClick(chip) }
            )
        }
    }
}

@Composable
private fun MoodPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(999.dp)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(if (selected) OpenMusicTheme.colors.accent else OpenMusicTheme.colors.chipSurface)
            .border(
                width = 0.75.dp,
                color = if (selected) Color.Transparent else OpenMusicTheme.colors.border,
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 13.5.dp, vertical = 6.5.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                fontSize = 12.sp
            ),
            color = if (selected) OpenMusicTheme.colors.onAccent else OpenMusicTheme.colors.chipText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
