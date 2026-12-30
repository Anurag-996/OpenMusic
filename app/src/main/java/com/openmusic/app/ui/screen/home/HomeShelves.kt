package com.openmusic.app.ui.screen.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import com.openmusic.app.domain.model.Album
import com.openmusic.app.domain.model.Artist
import com.openmusic.app.domain.model.ArtistRef
import com.openmusic.app.domain.model.HomeSection
import com.openmusic.app.domain.model.Playlist
import com.openmusic.app.domain.model.Song
import com.openmusic.app.ui.component.AnimatedEqualizerWave
import com.openmusic.app.ui.component.ExplicitBadge
import com.openmusic.app.ui.component.rememberShimmerBrush
import com.openmusic.app.ui.component.shimmerBackground
import com.openmusic.app.ui.theme.DesignTokens
import com.openmusic.app.ui.theme.OpenMusicTheme

/** Canonical lookup key for deduplicating Home artists across sections and songs. */
internal fun homeArtistKey(id: String?, name: String): String {
    val cleanId = id?.trim().orEmpty()
    return if (cleanId.startsWith("UC")) cleanId else name.trim().lowercase()
}

/** Lightweight artist projection used by the Recommended Artists carousel. */
internal data class HomeArtist(
    val id: String?,
    val name: String,
    val artworkUrl: String?,
    val lookupKey: String = homeArtistKey(id, name),
    val isLoadingArtwork: Boolean = false
)

/**
 * Builds the deduplicated Recommended Artists list without using song cover
 * art as a substitute for real artist portraits.
 */
internal fun buildHomeArtistPool(
    catalogSections: List<HomeSection>,
    recommendedSongs: List<Song>,
    quickPicks: List<Song>,
    speedDialSongs: List<Song>,
    resolvedPreviews: Map<String, Artist?> = emptyMap(),
    cachedLookup: (ArtistRef) -> Artist? = { null },
    limit: Int = 12
): List<HomeArtist> {
    val seen = mutableSetOf<String>()
    val result = mutableListOf<HomeArtist>()

    fun add(rawId: String?, rawName: String?, verifiedArtistArtwork: String?) {
        if (result.size >= limit) return
        val cleanName = rawName?.trim().orEmpty()
        if (cleanName.isBlank() || cleanName.equals("Unknown Artist", true)) return
        val key = homeArtistKey(rawId, cleanName)
        if (!seen.add(key)) return

        val ref = ArtistRef(id = rawId.orEmpty(), name = cleanName)
        val hasAttemptedMap = resolvedPreviews.containsKey(key)
        val cached = if (hasAttemptedMap) resolvedPreviews[key] else cachedLookup(ref)
        val verifiedArt = verifiedArtistArtwork?.takeIf { it.isNotBlank() }
        val portraitUrl = verifiedArt ?: cached?.artworkUrl
        val resolvedId = cached?.id?.takeIf { it.startsWith("UC") } ?: rawId
        val resolutionDone = portraitUrl != null || hasAttemptedMap || cached != null
        // Exclude entries confirmed to have no Music artist portrait (e.g., uploaders)
        // so empty placeholder silhouettes never displace real artists.
        if (resolutionDone && portraitUrl == null) return

        result.add(
            HomeArtist(
                id = resolvedId,
                name = cleanName,
                artworkUrl = portraitUrl,
                lookupKey = key,
                isLoadingArtwork = !resolutionDone
            )
        )
    }

    catalogSections.forEach { section ->
        section.artists.forEach { add(it.id, it.name, it.artworkUrl) }
    }
    val allSongs = recommendedSongs + quickPicks + speedDialSongs + catalogSections.flatMap { it.songs }
    // Prioritize official channel-linked artists before fallback name-only credits.
    allSongs.forEach { song ->
        song.artists.filter { it.id.startsWith("UC") }
            .forEach { add(it.id, it.name, verifiedArtistArtwork = null) }
    }
    allSongs.forEach { song ->
        song.artists.filterNot { it.id.startsWith("UC") }
            .forEach { add(it.id, it.name, verifiedArtistArtwork = null) }
    }
    return result
}

private val Hairline = 0.75.dp

/**
 * Scroll-tuned artwork loader for Home feed cards and rows:
 * - Decodes directly to the target pixel size (reusing the original URL disk cache entry).
 * - Disables per-item crossfades so recycling tiles during fast flings never stack GPU blends.
 */
@Composable
private fun HomeArtwork(
    url: String?,
    contentDescription: String?,
    targetWidth: Dp,
    targetHeight: Dp = targetWidth,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val widthPx = remember(targetWidth, density) { with(density) { targetWidth.roundToPx().coerceAtLeast(1) } }
    val heightPx = remember(targetHeight, density) { with(density) { targetHeight.roundToPx().coerceAtLeast(1) } }
    val request = remember(context, url, widthPx, heightPx) {
        if (url.isNullOrBlank()) null
        else ImageRequest.Builder(context)
            .data(url)
            .size(widthPx, heightPx)
            .precision(Precision.INEXACT)
            .crossfade(false)
            .build()
    }
    AsyncImage(
        model = request,
        contentDescription = contentDescription,
        contentScale = ContentScale.Crop,
        modifier = modifier
    )
}

@Composable
internal fun HomeSectionHeader(
    title: String,
    actionText: String? = null,
    onActionClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            color = OpenMusicTheme.colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        if (actionText != null && onActionClick != null) {
            Text(
                text = actionText,
                style = MaterialTheme.typography.labelMedium,
                color = OpenMusicTheme.colors.textSecondary,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onActionClick)
                    .padding(horizontal = 2.dp, vertical = 2.dp)
            )
        }
    }
}

/**
 * Compact 2-column × 3-row recommendation grid: 54dp elevated cards with
 * concentric 44dp rounded artwork, ambient accent glow and clean two-line
 * track/artist metadata.
 */
@Composable
internal fun RecentlyPlayedGrid(
    songs: List<Song>,
    currentPlayingSongId: String?,
    onSongClick: (Song) -> Unit,
    onMenuClick: (Song) -> Unit,
    modifier: Modifier = Modifier
) {
    if (songs.isEmpty()) return
    val rows = remember(songs) { songs.take(6).chunked(2) }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        rows.forEach { rowSongs ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rowSongs.forEach { song ->
                    RecentTile(
                        song = song,
                        isPlaying = song.id == currentPlayingSongId,
                        onClick = { onSongClick(song) },
                        onLongClick = { onMenuClick(song) },
                        modifier = Modifier.weight(1f)
                    )
                }
                if (rowSongs.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun RecentTile(
    song: Song,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = OpenMusicTheme.colors
    val cardShape = RoundedCornerShape(11.dp)
    val artShape = RoundedCornerShape(6.dp)
    val glowAlpha = if (isPlaying) 0.16f else 0.04f

    Row(
        modifier = modifier
            .height(54.dp)
            .clip(cardShape)
            .background(colors.surface)
            .drawWithCache {
                val brush = Brush.radialGradient(
                    colors = listOf(
                        colors.accent.copy(alpha = glowAlpha),
                        Color.Transparent
                    ),
                    center = Offset(size.height * 0.5f, size.height * 0.5f),
                    radius = size.width * 0.85f
                )
                onDrawBehind { drawRect(brush = brush) }
            }
            .border(
                width = Hairline,
                color = if (isPlaying) colors.accent.copy(alpha = 0.42f) else colors.border,
                shape = cardShape
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(start = 5.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(artShape)
                .background(colors.surfaceElevated)
                .border(Hairline, colors.border, artShape),
            contentAlignment = Alignment.Center
        ) {
            HomeArtwork(
                url = song.artworkUrl,
                contentDescription = song.title,
                targetWidth = 44.dp,
                modifier = Modifier.fillMaxSize()
            )
            if (isPlaying) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.48f)),
                    contentAlignment = Alignment.Center
                ) {
                    AnimatedEqualizerWave(
                        isAnimating = true,
                        barColor = colors.accentBright
                    )
                }
            }
        }
        Spacer(modifier = Modifier.width(9.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.15).sp
                ),
                color = if (isPlaying) colors.accent else colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (song.artistNames.isNotBlank() || song.isExplicit) {
                Spacer(modifier = Modifier.height(1.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (song.isExplicit) {
                        ExplicitBadge(size = 11.5.dp, fontSize = 7.5.sp)
                        if (song.artistNames.isNotBlank()) {
                            Spacer(modifier = Modifier.width(4.dp))
                        }
                    }
                    if (song.artistNames.isNotBlank()) {
                        Text(
                            text = song.artistNames,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Borderless artwork-first track row, 46dp artwork aligned to the 10dp home rail.
 */
@Composable
internal fun CompactSongRow(
    song: Song,
    isPlaying: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp)
            .clip(RoundedCornerShape(8.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 6.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(OpenMusicTheme.colors.surfaceElevated)
                .border(
                    width = Hairline,
                    color = if (isPlaying) OpenMusicTheme.colors.accent.copy(alpha = 0.55f)
                    else OpenMusicTheme.colors.border,
                    shape = RoundedCornerShape(6.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            HomeArtwork(
                url = song.artworkUrl,
                contentDescription = song.title,
                targetWidth = 46.dp,
                modifier = Modifier.fillMaxSize()
            )
            if (isPlaying) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.52f)),
                    contentAlignment = Alignment.Center
                ) {
                    AnimatedEqualizerWave(
                        isAnimating = true,
                        barColor = OpenMusicTheme.colors.accent
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(11.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.title,
                style = MaterialTheme.typography.titleLarge,
                color = if (isPlaying) OpenMusicTheme.colors.accent else OpenMusicTheme.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(1.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (song.isExplicit) {
                    ExplicitBadge(size = 12.5.dp, fontSize = 8.sp)
                    Spacer(modifier = Modifier.width(4.dp))
                }
                Text(
                    text = song.artistNames,
                    style = MaterialTheme.typography.bodySmall,
                    color = OpenMusicTheme.colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
            }
        }
    }
}

@Composable
internal fun QuickPicksList(
    songs: List<Song>,
    currentPlayingSongId: String?,
    onSongClick: (Song) -> Unit,
    onMenuClick: (Song) -> Unit,
    onPlayAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (songs.isEmpty()) return
    val visibleSongs = remember(songs) { songs.take(5) }
    Column(
        modifier = modifier.fillMaxWidth()
    ) {
        HomeSectionHeader(
            title = "Quick Picks",
            actionText = "Play all",
            onActionClick = onPlayAll
        )
        visibleSongs.forEach { song ->
            CompactSongRow(
                song = song,
                isPlaying = song.id == currentPlayingSongId,
                onClick = { onSongClick(song) },
                onLongClick = { onMenuClick(song) }
            )
        }
    }
}

/** 122dp square artwork card used by every discovery carousel. */
@Composable
internal fun SquareSongCard(
    title: String,
    subtitle: String?,
    artworkUrl: String?,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    isExplicit: Boolean = false,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .width(122.dp)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Box(
            modifier = Modifier
                .size(122.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(OpenMusicTheme.colors.surfaceElevated)
                .border(
                    width = Hairline,
                    color = if (isPlaying) OpenMusicTheme.colors.accent.copy(alpha = 0.6f)
                    else OpenMusicTheme.colors.border,
                    shape = RoundedCornerShape(8.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            HomeArtwork(
                url = artworkUrl,
                contentDescription = title,
                targetWidth = 122.dp,
                modifier = Modifier.fillMaxSize()
            )
            if (isPlaying) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center
                ) {
                    AnimatedEqualizerWave(
                        isAnimating = true,
                        barColor = OpenMusicTheme.colors.accent
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(7.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = if (isPlaying) OpenMusicTheme.colors.accent else OpenMusicTheme.colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (!subtitle.isNullOrBlank() || isExplicit) {
            Spacer(modifier = Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isExplicit) {
                    ExplicitBadge(size = 12.dp, fontSize = 8.sp)
                    if (!subtitle.isNullOrBlank()) {
                        Spacer(modifier = Modifier.width(4.dp))
                    }
                }
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = OpenMusicTheme.colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
            }
        }
    }
}

@Composable
internal fun SquareSongShelf(
    title: String,
    songs: List<Song>,
    currentPlayingSongId: String?,
    onSongClick: (Song) -> Unit,
    onMenuClick: (Song) -> Unit,
    modifier: Modifier = Modifier
) {
    if (songs.isEmpty()) return
    Column(modifier = modifier.fillMaxWidth()) {
        HomeSectionHeader(title = title)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(
                items = songs,
                key = { "sq_${title}_${it.id}" },
                contentType = { "square_song_card" }
            ) { song ->
                SquareSongCard(
                    title = song.title,
                    subtitle = song.artistNames,
                    artworkUrl = song.artworkUrl,
                    isPlaying = song.id == currentPlayingSongId,
                    isExplicit = song.isExplicit,
                    onClick = { onSongClick(song) },
                    onLongClick = { onMenuClick(song) }
                )
            }
        }
    }
}

/**
 * Artist-anchored "Similar To" header plus 122dp carousel.
 */
@Composable
internal fun SimilarToShelf(
    anchorName: String,
    anchorArtwork: String?,
    songs: List<Song>,
    currentPlayingSongId: String?,
    onSongClick: (Song) -> Unit,
    onMenuClick: (Song) -> Unit,
    modifier: Modifier = Modifier
) {
    if (songs.isEmpty()) return
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(OpenMusicTheme.colors.surfaceElevated)
                    .border(Hairline, OpenMusicTheme.colors.borderStrong, CircleShape)
            ) {
                HomeArtwork(
                    url = anchorArtwork,
                    contentDescription = anchorName,
                    targetWidth = 30.dp,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Spacer(modifier = Modifier.width(9.dp))
            Column {
                Text(
                    text = "SIMILAR TO",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = OpenMusicTheme.colors.textMuted
                )
                Text(
                    text = anchorName,
                    style = MaterialTheme.typography.headlineSmall,
                    color = OpenMusicTheme.colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(
                items = songs,
                key = { "sim_${it.id}" },
                contentType = { "square_song_card" }
            ) { song ->
                SquareSongCard(
                    title = song.title,
                    subtitle = song.artistNames,
                    artworkUrl = song.artworkUrl,
                    isPlaying = song.id == currentPlayingSongId,
                    isExplicit = song.isExplicit,
                    onClick = { onSongClick(song) },
                    onLongClick = { onMenuClick(song) }
                )
            }
        }
    }
}

@Composable
internal fun RecommendedArtistsShelf(
    artists: List<HomeArtist>,
    onArtistClick: (HomeArtist) -> Unit,
    modifier: Modifier = Modifier
) {
    if (artists.isEmpty()) return
    val colors = OpenMusicTheme.colors
    val hasLoadingArtist = remember(artists) { artists.any { it.isLoadingArtwork } }
    val shimmer = if (hasLoadingArtist) rememberShimmerBrush() else null

    Column(modifier = modifier.fillMaxWidth()) {
        HomeSectionHeader(title = "Recommended Artists")
        LazyRow(
            contentPadding = PaddingValues(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(
                items = artists,
                key = { "artist_${it.lookupKey}" },
                contentType = { "artist_card" }
            ) { artist ->
                Column(
                    modifier = Modifier
                        .width(90.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onArtistClick(artist) },
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(90.dp)
                            .clip(CircleShape)
                            .background(colors.surfaceElevated)
                            .border(Hairline, colors.borderStrong, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        when {
                            artist.artworkUrl != null -> HomeArtwork(
                                url = artist.artworkUrl,
                                contentDescription = artist.name,
                                targetWidth = 90.dp,
                                modifier = Modifier.fillMaxSize()
                            )
                            artist.isLoadingArtwork && shimmer != null -> Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .shimmerBackground(shimmer, CircleShape)
                            )
                            else -> Icon(
                                imageVector = Icons.Rounded.Person,
                                contentDescription = artist.name,
                                tint = colors.textMuted,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(7.dp))
                    Text(
                        text = artist.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = OpenMusicTheme.colors.textPrimary,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/** 16:9 card used for podcast episodes, shows and music videos. */
@Composable
internal fun VideoItemCard(
    song: Song,
    isPlaying: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null
) {
    Column(
        modifier = modifier
            .width(150.dp)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(8.dp))
                .background(OpenMusicTheme.colors.surfaceElevated)
                .border(
                    width = Hairline,
                    color = if (isPlaying) OpenMusicTheme.colors.accent.copy(alpha = 0.6f)
                    else OpenMusicTheme.colors.border,
                    shape = RoundedCornerShape(8.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            HomeArtwork(
                url = song.artworkUrl,
                contentDescription = song.title,
                targetWidth = 150.dp,
                targetHeight = 84.dp,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(5.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.72f)),
                contentAlignment = Alignment.Center
            ) {
                if (isPlaying) {
                    AnimatedEqualizerWave(
                        isAnimating = true,
                        barColor = OpenMusicTheme.colors.accent
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Play",
                        tint = Color.White,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(7.dp))
        Text(
            text = song.title,
            style = MaterialTheme.typography.titleMedium,
            color = if (isPlaying) OpenMusicTheme.colors.accent else OpenMusicTheme.colors.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(2.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (song.isExplicit) {
                ExplicitBadge(size = 12.dp, fontSize = 8.sp)
                Spacer(modifier = Modifier.width(4.dp))
            }
            Text(
                text = song.artistNames,
                style = MaterialTheme.typography.bodySmall,
                color = OpenMusicTheme.colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
        }
    }
}

/** Square card for albums and playlists, sharing the 122dp shelf geometry. */
@Composable
internal fun CollectionSquareCard(
    title: String,
    subtitle: String?,
    artworkUrl: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .width(122.dp)
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .size(122.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(OpenMusicTheme.colors.surfaceElevated)
                .border(Hairline, OpenMusicTheme.colors.border, RoundedCornerShape(8.dp))
        ) {
            HomeArtwork(
                url = artworkUrl,
                contentDescription = title,
                targetWidth = 122.dp,
                modifier = Modifier.fillMaxSize()
            )
        }
        Spacer(modifier = Modifier.height(7.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = OpenMusicTheme.colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = OpenMusicTheme.colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Emits one real catalog section using the prototype's compact language:
 * borderless 46dp rows for music lists, 16:9 cards for podcasts/videos and
 * 122dp square cards for albums and playlists.
 */
internal fun LazyListScope.catalogSectionItems(
    section: HomeSection,
    sectionIndex: Int,
    onSongClick: (Song) -> Unit,
    onAlbumClick: (Album) -> Unit,
    onPlaylistClick: (Playlist) -> Unit,
    currentPlayingSongId: String?,
    onMenuClick: (Song) -> Unit
) {
    val isVideoSection = section.title.contains("video", ignoreCase = true) ||
            section.title.contains("podcast", ignoreCase = true) ||
            section.title.contains("episode", ignoreCase = true) ||
            section.title.contains("show", ignoreCase = true) ||
            section.songs.any { it.durationText?.contains("hr") == true || it.durationText?.contains("min") == true }

    val hasCards = section.albums.isNotEmpty() || section.playlists.isNotEmpty()
    val hasSongs = section.songs.isNotEmpty()

    item(key = "catalog_header_${sectionIndex}_${section.title}", contentType = "catalog_header") {
        HomeSectionHeader(
            title = section.title,
            modifier = Modifier.padding(
                top = 10.dp,
                bottom = if (!hasSongs && !hasCards) 22.dp else 0.dp
            )
        )
    }

    if (hasSongs) {
        if (isVideoSection) {
            item(key = "catalog_video_row_$sectionIndex", contentType = "catalog_video_row") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(top = 4.dp, bottom = if (!hasCards) 22.dp else 0.dp)
                ) {
                    items(
                        items = section.songs,
                        key = { "cat_vid_${sectionIndex}_${it.id}" },
                        contentType = { "video_card" }
                    ) { song ->
                        VideoItemCard(
                            song = song,
                            isPlaying = song.id == currentPlayingSongId,
                            onClick = { onSongClick(song) },
                            onLongClick = { onMenuClick(song) }
                        )
                    }
                }
            }
        } else {
            item(key = "catalog_song_rows_$sectionIndex", contentType = "catalog_song_rows") {
                val visibleSongs = remember(section.songs) { section.songs.take(5) }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp, bottom = if (!hasCards) 22.dp else 2.dp)
                ) {
                    visibleSongs.forEach { song ->
                        CompactSongRow(
                            song = song,
                            isPlaying = song.id == currentPlayingSongId,
                            onClick = { onSongClick(song) },
                            onLongClick = { onMenuClick(song) }
                        )
                    }
                }
            }
        }
    }

    if (hasCards) {
        item(key = "catalog_card_row_$sectionIndex", contentType = "catalog_card_row") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(top = 4.dp, bottom = 22.dp)
            ) {
                items(
                    items = section.albums,
                    key = { "album_${sectionIndex}_${it.id}" },
                    contentType = { "collection_card" }
                ) { album ->
                    CollectionSquareCard(
                        title = album.title,
                        subtitle = album.artistNames + (album.year?.let { " • $it" } ?: ""),
                        artworkUrl = album.artworkUrl,
                        onClick = { onAlbumClick(album) }
                    )
                }
                items(
                    items = section.playlists,
                    key = { "playlist_${sectionIndex}_${it.id}" },
                    contentType = { "collection_card" }
                ) { playlist ->
                    CollectionSquareCard(
                        title = playlist.title,
                        subtitle = playlist.author ?: "Playlist",
                        artworkUrl = playlist.artworkUrl,
                        onClick = { onPlaylistClick(playlist) }
                    )
                }
            }
        }
    }
}

@Composable
internal fun CatalogShimmerShelf() {
    val brush = rememberShimmerBrush()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 14.dp)
    ) {
        Box(
            modifier = Modifier
                .padding(horizontal = 10.dp, vertical = 6.dp)
                .width(150.dp)
                .height(17.dp)
                .shimmerBackground(brush, RoundedCornerShape(4.dp))
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(top = 4.dp)
        ) {
            items(4) {
                Column(modifier = Modifier.width(122.dp)) {
                    Box(
                        modifier = Modifier
                            .size(122.dp)
                            .shimmerBackground(brush, RoundedCornerShape(8.dp))
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.8f)
                            .height(12.dp)
                            .shimmerBackground(brush, RoundedCornerShape(4.dp))
                    )
                }
            }
        }
    }
}

@Composable
internal fun PodcastShimmerShelf(isWidescreen: Boolean = true) {
    val brush = rememberShimmerBrush()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 14.dp)
    ) {
        Box(
            modifier = Modifier
                .padding(horizontal = 10.dp, vertical = 6.dp)
                .width(140.dp)
                .height(17.dp)
                .shimmerBackground(brush, RoundedCornerShape(4.dp))
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(top = 4.dp)
        ) {
            items(4) {
                Column(modifier = Modifier.width(if (isWidescreen) 150.dp else 122.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (isWidescreen) Modifier.aspectRatio(16f / 9f)
                                else Modifier.size(122.dp)
                            )
                            .shimmerBackground(brush, RoundedCornerShape(8.dp))
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.82f)
                            .height(12.dp)
                            .shimmerBackground(brush, RoundedCornerShape(4.dp))
                    )
                }
            }
        }
    }
}

@Composable
internal fun StateErrorView(
    icon: ImageVector,
    title: String,
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = DesignTokens.Spacing.xxl)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = OpenMusicTheme.colors.textMuted,
                modifier = Modifier.size(34.dp)
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = OpenMusicTheme.colors.textPrimary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = message,
                color = OpenMusicTheme.colors.textSecondary,
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(20.dp))
            Button(
                onClick = onRetry,
                colors = ButtonDefaults.buttonColors(
                    containerColor = OpenMusicTheme.colors.accent,
                    contentColor = OpenMusicTheme.colors.onAccent
                ),
                shape = RoundedCornerShape(999.dp),
                contentPadding = PaddingValues(horizontal = 22.dp, vertical = 10.dp)
            ) {
                Text("Try Again", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
