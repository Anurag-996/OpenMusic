package com.openmusic.app.ui.screen.library

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.openmusic.app.domain.model.Song
import com.openmusic.app.ui.component.AnimatedEqualizerWave
import com.openmusic.app.ui.component.ExplicitBadge
import com.openmusic.app.ui.theme.OpenMusicTheme

private val LibraryRowHorizontalPadding = 20.dp
private val LibraryRowArtworkSize = 48.dp
private val LibraryRowTextStart = LibraryRowHorizontalPadding + LibraryRowArtworkSize + 12.dp

/**
 * Fixed Library masthead: identity, real-history summary, actions, and the
 * horizontally scrolling category filters. Kept outside the scrolling content
 * so orientation is never lost while browsing.
 */
@Composable
internal fun LibraryHeader(
    summary: String,
    selectedFilter: LibraryFilter,
    sort: LibrarySort,
    showSortAction: Boolean,
    onFilterSelected: (LibraryFilter) -> Unit,
    onSearchClick: () -> Unit,
    onSortClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(OpenMusicTheme.colors.background)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = LibraryRowHorizontalPadding, end = 6.dp, top = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(bottom = 2.dp)
            ) {
                Text(
                    text = "OPENMUSIC",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.5.sp,
                        letterSpacing = 1.9.sp
                    ),
                    color = OpenMusicTheme.colors.accent
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = "Your Library",
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 29.sp,
                        lineHeight = 33.sp,
                        letterSpacing = (-0.8).sp
                    ),
                    color = OpenMusicTheme.colors.textPrimary
                )

                Spacer(modifier = Modifier.height(3.dp))

                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                    color = OpenMusicTheme.colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            LibraryHeaderAction(
                icon = Icons.Rounded.Search,
                contentDescription = "Search OpenMusic",
                onClick = onSearchClick
            )

            if (showSortAction) {
                LibraryHeaderAction(
                    icon = Icons.AutoMirrored.Rounded.Sort,
                    contentDescription = "Sort library, currently ${sort.label}",
                    onClick = onSortClick
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        LibraryFilterRow(
            selectedFilter = selectedFilter,
            onFilterSelected = onFilterSelected
        )

        Spacer(modifier = Modifier.height(2.dp))
    }
}

@Composable
private fun LibraryHeaderAction(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(42.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = OpenMusicTheme.colors.textSecondary,
            modifier = Modifier.size(21.dp)
        )
    }
}

/**
 * Compact, horizontally scrolling category pills with a single accent-filled
 * selection and quiet outlined neighbours.
 */
@Composable
internal fun LibraryFilterRow(
    selectedFilter: LibraryFilter,
    onFilterSelected: (LibraryFilter) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = LibraryRowHorizontalPadding),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(
            items = LibraryFilter.entries,
            key = { it.name },
            contentType = { "library_filter" }
        ) { filter ->
            val isSelected = filter == selectedFilter
            Box(
                modifier = Modifier
                    .height(48.dp)
                    .clip(CircleShape)
                    .clickable { onFilterSelected(filter) },
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (isSelected) {
                        OpenMusicTheme.colors.accent
                    } else {
                        OpenMusicTheme.colors.chipSurface
                    },
                    border = if (isSelected) {
                        null
                    } else {
                        BorderStroke(0.75.dp, OpenMusicTheme.colors.chipBorder)
                    },
                    modifier = Modifier.height(36.dp)
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 15.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = filter.label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 13.sp
                            ),
                            color = if (isSelected) {
                                OpenMusicTheme.colors.onAccent
                            } else {
                                OpenMusicTheme.colors.chipText
                            }
                        )
                    }
                }
            }
        }
    }
}

/**
 * Section heading with an optional live count/subtitle and a compact active
 * sort control. The selected ordering is written out so it is always legible.
 */
@Composable
internal fun LibrarySectionHeader(
    title: String,
    subtitle: String? = null,
    sort: LibrarySort? = null,
    onSortClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                start = LibraryRowHorizontalPadding,
                end = LibraryRowHorizontalPadding,
                top = 22.dp,
                bottom = 10.dp
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 17.sp,
                    letterSpacing = (-0.25).sp
                ),
                color = OpenMusicTheme.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    color = OpenMusicTheme.colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (sort != null && onSortClick != null) {
            Row(
                modifier = Modifier
                    .heightIn(min = 36.dp)
                    .clip(CircleShape)
                    .background(OpenMusicTheme.colors.accentSubtle)
                    .clickable(onClick = onSortClick)
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = sort.label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.5.sp
                    ),
                    color = OpenMusicTheme.colors.accent,
                    maxLines = 1
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Sort,
                    contentDescription = null,
                    tint = OpenMusicTheme.colors.accent,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

/**
 * Artwork surface with a quiet fallback note, optional live equalizer overlay,
 * and a single consistent shape for the whole Library.
 */
@Composable
internal fun LibraryArtwork(
    artworkUrl: String?,
    title: String,
    shape: Shape,
    modifier: Modifier = Modifier,
    iconSize: Dp = 20.dp,
    isPlaying: Boolean = false,
    isPlaybackActive: Boolean = true
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(OpenMusicTheme.colors.surfaceElevated),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.MusicNote,
            contentDescription = null,
            tint = OpenMusicTheme.colors.textMuted.copy(alpha = 0.55f),
            modifier = Modifier.size(iconSize)
        )

        AsyncImage(
            model = artworkUrl,
            contentDescription = title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        if (isPlaying) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.56f)),
                contentAlignment = Alignment.Center
            ) {
                AnimatedEqualizerWave(
                    isAnimating = isPlaybackActive,
                    barColor = OpenMusicTheme.colors.accentBright
                )
            }
        }
    }
}

/**
 * Dense, artwork-led song row used for every song list in the Library.
 * Long-press and overflow both open the shared song menu.
 */
@Composable
internal fun LibrarySongRow(
    item: LibrarySong,
    isPlayingCurrent: Boolean,
    showDivider: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier,
    isPlaybackActive: Boolean = true
) {
    val song = item.song
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = onLongClick
                )
                .padding(
                    start = LibraryRowHorizontalPadding,
                    end = 8.dp,
                    top = 8.dp,
                    bottom = 8.dp
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LibraryArtwork(
                artworkUrl = song.artworkUrl,
                title = song.title,
                shape = RoundedCornerShape(9.dp),
                modifier = Modifier.size(LibraryRowArtworkSize),
                iconSize = 18.dp,
                isPlaying = isPlayingCurrent,
                isPlaybackActive = isPlaybackActive
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = song.title,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = if (isPlayingCurrent) FontWeight.SemiBold else FontWeight.Medium,
                        fontSize = 14.5.sp,
                        letterSpacing = (-0.15).sp
                    ),
                    color = if (isPlayingCurrent) {
                        OpenMusicTheme.colors.accentBright
                    } else {
                        OpenMusicTheme.colors.textPrimary
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(2.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (song.isExplicit) {
                        ExplicitBadge(size = 13.dp, fontSize = 8.5.sp)
                        Spacer(modifier = Modifier.width(5.dp))
                    }
                    Text(
                        text = song.artistNames,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                        color = OpenMusicTheme.colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )

                    if (!song.durationText.isNullOrBlank()) {
                        Text(
                            text = " · ${song.durationText}",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                            color = OpenMusicTheme.colors.textMuted,
                            maxLines = 1
                        )
                    }
                }
            }

            IconButton(
                onClick = onMoreClick,
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "More options for ${song.title}",
                    tint = OpenMusicTheme.colors.textMuted,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(start = LibraryRowTextStart, end = LibraryRowHorizontalPadding),
                thickness = 0.75.dp,
                color = OpenMusicTheme.colors.divider
            )
        }
    }
}

/**
 * Square artwork card for the "On repeat" horizontal shelf.
 */
@Composable
internal fun LibrarySongCard(
    item: LibrarySong,
    isPlayingCurrent: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    isPlaybackActive: Boolean = true
) {
    val song = item.song
    Column(
        modifier = modifier
            .width(136.dp)
            .clip(RoundedCornerShape(12.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(bottom = 2.dp)
    ) {
        LibraryArtwork(
            artworkUrl = song.artworkUrl,
            title = song.title,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
            iconSize = 30.dp,
            isPlaying = isPlayingCurrent,
            isPlaybackActive = isPlaybackActive
        )

        Spacer(modifier = Modifier.height(9.dp))

        Text(
            text = song.title,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.5.sp,
                letterSpacing = (-0.15).sp
            ),
            color = if (isPlayingCurrent) {
                OpenMusicTheme.colors.accentBright
            } else {
                OpenMusicTheme.colors.textPrimary
            },
            maxLines = 1,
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
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                color = OpenMusicTheme.colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
        }
    }
}

/**
 * Circular artist tile for the All overview shelf.
 */
@Composable
internal fun LibraryArtistCard(
    artist: LibraryArtist,
    isResolving: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .width(104.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(bottom = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(modifier = Modifier.size(96.dp)) {
            LibraryArtwork(
                artworkUrl = artist.artworkUrl,
                title = artist.name,
                shape = CircleShape,
                modifier = Modifier.fillMaxSize(),
                iconSize = 26.dp
            )

            if (isResolving) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.46f)),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 1.5.dp,
                        color = OpenMusicTheme.colors.accentBright
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(9.dp))

        Text(
            text = artist.name,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                letterSpacing = (-0.1).sp
            ),
            color = OpenMusicTheme.colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(2.dp))

        Text(
            text = libraryCountLabel(artist.trackCount, "track"),
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
            color = OpenMusicTheme.colors.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/**
 * Compact artist list row with circular artwork and listening metadata.
 */
@Composable
internal fun LibraryArtistRow(
    artist: LibraryArtist,
    isResolving: Boolean,
    showDivider: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(
                    start = LibraryRowHorizontalPadding,
                    end = LibraryRowHorizontalPadding,
                    top = 8.dp,
                    bottom = 8.dp
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LibraryArtwork(
                artworkUrl = artist.artworkUrl,
                title = artist.name,
                shape = CircleShape,
                modifier = Modifier.size(LibraryRowArtworkSize),
                iconSize = 18.dp
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = artist.name,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.Medium,
                        fontSize = 14.5.sp,
                        letterSpacing = (-0.15).sp
                    ),
                    color = OpenMusicTheme.colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(2.dp))

                Text(
                    text = "${libraryCountLabel(artist.trackCount, "track")} · " +
                        libraryCountLabel(artist.playCount, "play"),
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                    color = OpenMusicTheme.colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (isResolving) {
                CircularProgressIndicator(
                    modifier = Modifier.size(17.dp),
                    strokeWidth = 1.5.dp,
                    color = OpenMusicTheme.colors.accent
                )
            } else {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = OpenMusicTheme.colors.textMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(start = LibraryRowTextStart, end = LibraryRowHorizontalPadding),
                thickness = 0.75.dp,
                color = OpenMusicTheme.colors.divider
            )
        }
    }
}

/**
 * Square album tile used by the Albums grid. No card wrapper — artwork and
 * typography carry the hierarchy.
 */
@Composable
internal fun LibraryAlbumCard(
    album: LibraryAlbum,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(bottom = 2.dp)
    ) {
        LibraryArtwork(
            artworkUrl = album.artworkUrl,
            title = album.title,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
            iconSize = 30.dp
        )

        Spacer(modifier = Modifier.height(9.dp))

        Text(
            text = album.title,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.5.sp,
                letterSpacing = (-0.15).sp
            ),
            color = OpenMusicTheme.colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(2.dp))

        Text(
            text = album.artist,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
            color = OpenMusicTheme.colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Quiet, honest empty state with optional guidance into Search.
 */
@Composable
internal fun LibraryEmptyState(
    icon: ImageVector,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(OpenMusicTheme.colors.accentSubtle),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = OpenMusicTheme.colors.accent,
                modifier = Modifier.size(24.dp)
            )
        }

        Spacer(modifier = Modifier.height(18.dp))

        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 17.sp,
                letterSpacing = (-0.25).sp
            ),
            color = OpenMusicTheme.colors.textPrimary,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 13.sp,
                lineHeight = 19.sp
            ),
            color = OpenMusicTheme.colors.textSecondary,
            textAlign = TextAlign.Center
        )

        if (actionLabel != null && onActionClick != null) {
            Spacer(modifier = Modifier.height(20.dp))

            Surface(
                onClick = onActionClick,
                shape = CircleShape,
                color = OpenMusicTheme.colors.surfaceElevated,
                border = BorderStroke(0.75.dp, OpenMusicTheme.colors.border),
                modifier = Modifier.height(40.dp)
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp
                        ),
                        color = OpenMusicTheme.colors.accent
                    )
                }
            }
        }
    }
}

/**
 * Minimal sort sheet. The active ordering is marked with an accent row and
 * check so the current mode is unmistakable.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LibrarySortSheet(
    selectedSort: LibrarySort,
    onSortSelected: (LibrarySort) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        scrimColor = Color.Black.copy(alpha = 0.55f),
        containerColor = OpenMusicTheme.colors.surface,
        contentColor = OpenMusicTheme.colors.textPrimary,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 2.dp)
                    .size(width = 40.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(OpenMusicTheme.colors.borderStrong)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, bottom = 26.dp)
        ) {
            Text(
                text = "Sort library",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 20.sp,
                    letterSpacing = (-0.35).sp
                ),
                color = OpenMusicTheme.colors.textPrimary
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "Applies to songs, albums and artists.",
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                color = OpenMusicTheme.colors.textMuted
            )

            Spacer(modifier = Modifier.height(14.dp))

            LibrarySort.entries.forEach { sort ->
                val isSelected = sort == selectedSort
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (isSelected) {
                                OpenMusicTheme.colors.accentSubtle
                            } else {
                                Color.Transparent
                            }
                        )
                        .clickable {
                            onSortSelected(sort)
                            onDismiss()
                        }
                        .padding(horizontal = 14.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = sort.label,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                fontSize = 15.sp
                            ),
                            color = if (isSelected) {
                                OpenMusicTheme.colors.accent
                            } else {
                                OpenMusicTheme.colors.textPrimary
                            }
                        )

                        Spacer(modifier = Modifier.height(2.dp))

                        Text(
                            text = sort.description,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                            color = OpenMusicTheme.colors.textMuted
                        )
                    }

                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Selected",
                            tint = OpenMusicTheme.colors.accent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
            }
        }
    }
}
