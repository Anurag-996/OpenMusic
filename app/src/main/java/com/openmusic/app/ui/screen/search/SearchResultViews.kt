package com.openmusic.app.ui.screen.search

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForwardIos
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.openmusic.app.ui.component.AnimatedEqualizerWave
import com.openmusic.app.ui.component.ExplicitBadge
import com.openmusic.app.ui.component.SkeletonSearchHeader
import com.openmusic.app.ui.component.SkeletonSongRow
import com.openmusic.app.ui.component.rememberShimmerBrush
import com.openmusic.app.ui.theme.OpenMusicTheme

/**
 * Formats compact `"Type · Detail"` metadata without repeating redundant labels
 * like `"Artist · Artist"` or `"Playlist · Playlist"`.
 */
internal fun formatSearchMeta(typeLabel: String, detail: String?): String {
    val cleanDetail = detail?.trim().orEmpty()
    return when {
        cleanDetail.isEmpty() || cleanDetail.equals(typeLabel, ignoreCase = true) -> typeLabel
        else -> "$typeLabel · $cleanDetail"
    }
}

/**
 * Slim minimal top-result card with subtle accent glow, 52dp artwork, clean
 * inline metadata and a quiet trailing chevron instead of loud action buttons.
 */
@Composable
internal fun TopResultCard(
    title: String,
    subtitle: String,
    typeLabel: String,
    imageUrl: String?,
    isCircular: Boolean = false,
    isPlaying: Boolean = false,
    isExplicit: Boolean = false,
    onClick: () -> Unit
) {
    val colors = OpenMusicTheme.colors
    val metadata = formatSearchMeta(typeLabel, subtitle)
    val shape = RoundedCornerShape(14.dp)
    val thumbShape = if (isCircular) CircleShape else RoundedCornerShape(8.dp)
    val glowAlpha = if (isPlaying) 0.16f else 0.10f

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp)
    ) {
        Text(
            text = "Top result",
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.1).sp
            ),
            color = colors.textSecondary,
            modifier = Modifier.padding(bottom = 8.dp)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(colors.surface)
                .drawBehind {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                colors.accent.copy(alpha = glowAlpha),
                                Color.Transparent
                            ),
                            center = Offset(size.height * 0.55f, size.height * 0.5f),
                            radius = size.width * 0.72f
                        )
                    )
                }
                .border(
                    width = 0.75.dp,
                    color = if (isPlaying) colors.accent.copy(alpha = 0.35f) else colors.border,
                    shape = shape
                )
                .clickable(onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(thumbShape)
                    .background(colors.surfaceElevated)
                    .border(0.75.dp, colors.border, thumbShape),
                contentAlignment = Alignment.Center
            ) {
                AsyncImage(
                    model = imageUrl,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                if (isPlaying) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.45f)),
                        contentAlignment = Alignment.Center
                    ) {
                        AnimatedEqualizerWave(isAnimating = true)
                    }
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.2).sp
                    ),
                    color = if (isPlaying) colors.accent else colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isExplicit) {
                        ExplicitBadge(size = 13.dp, fontSize = 8.5.sp)
                        Spacer(modifier = Modifier.width(5.dp))
                    }
                    Text(
                        text = metadata,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = if (isPlaying) colors.accent.copy(alpha = 0.85f) else colors.textMuted,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

/** Clean editorial section header with an optional text action. */
@Composable
internal fun SearchSectionHeader(
    title: String,
    actionText: String? = null,
    onActionClick: (() -> Unit)? = null,
    topPadding: Dp = 18.dp
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 10.dp, top = topPadding, bottom = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.2).sp
            ),
            color = OpenMusicTheme.colors.textPrimary
        )
        if (actionText != null && onActionClick != null) {
            TextButton(
                onClick = onActionClick,
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = actionText,
                    style = MaterialTheme.typography.labelMedium,
                    color = OpenMusicTheme.colors.textSecondary
                )
            }
        }
    }
}

@Composable
internal fun SearchSongRow(
    title: String,
    subtitle: String,
    imageUrl: String?,
    isPlaying: Boolean,
    isLiked: Boolean,
    isExplicit: Boolean = false,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    onToggleLike: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(OpenMusicTheme.colors.surfaceElevated)
                .border(0.75.dp, OpenMusicTheme.colors.border, RoundedCornerShape(6.dp)),
            contentAlignment = Alignment.Center
        ) {
            AsyncImage(
                model = imageUrl,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            if (isPlaying) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center
                ) {
                    AnimatedEqualizerWave(isAnimating = true)
                }
            }
        }
        Spacer(modifier = Modifier.width(11.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = if (isPlaying) OpenMusicTheme.colors.accent else OpenMusicTheme.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isExplicit) {
                    ExplicitBadge(size = 12.5.dp, fontSize = 8.sp)
                    Spacer(modifier = Modifier.width(4.dp))
                }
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
        if (onToggleLike != null) {
            IconButton(
                onClick = onToggleLike,
                modifier = Modifier
                    .padding(start = 4.dp)
                    .size(34.dp)
            ) {
                Icon(
                    imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = if (isLiked) "Remove from Liked Songs" else "Like track",
                    tint = if (isLiked) OpenMusicTheme.colors.accent else OpenMusicTheme.colors.controlInactive,
                    modifier = Modifier.size(18.dp)
                )
            }
        } else {
            Icon(
                imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                contentDescription = null,
                tint = if (isLiked) OpenMusicTheme.colors.accent else OpenMusicTheme.colors.controlInactive,
                modifier = Modifier
                    .padding(start = 8.dp)
                    .size(16.dp)
            )
        }
    }
}

@Composable
internal fun SearchCollectionRow(
    title: String,
    subtitle: String,
    imageUrl: String?,
    isCircular: Boolean = false,
    onClick: () -> Unit
) {
    val shape = if (isCircular) CircleShape else RoundedCornerShape(6.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AsyncImage(
            model = imageUrl,
            contentDescription = title,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(46.dp)
                .clip(shape)
                .background(OpenMusicTheme.colors.surfaceElevated)
                .border(0.75.dp, OpenMusicTheme.colors.border, shape)
        )
        Spacer(modifier = Modifier.width(11.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = OpenMusicTheme.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = OpenMusicTheme.colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowForwardIos,
            contentDescription = null,
            tint = OpenMusicTheme.colors.controlInactive,
            modifier = Modifier
                .padding(start = 8.dp)
                .size(13.dp)
        )
    }
}

@Composable
internal fun FilterTabSkeleton(
    filter: SearchFilter,
    modifier: Modifier = Modifier
) {
    val brush = rememberShimmerBrush()
    val isArtists = filter == SearchFilter.ARTISTS
    val withTrailing = filter == SearchFilter.ALBUMS || filter == SearchFilter.PLAYLISTS
    val titleFractions = listOf(0.62f, 0.48f, 0.58f, 0.66f, 0.52f, 0.60f, 0.44f)
    val subtitleFractions = listOf(0.34f, 0.28f, 0.40f, 0.30f, 0.36f, 0.26f, 0.32f)

    Column(modifier = modifier.fillMaxSize()) {
        SkeletonSearchHeader(brush = brush, topPadding = 8.dp, showTrailing = false)
        titleFractions.forEachIndexed { index, titleFraction ->
            SkeletonSongRow(
                brush = brush,
                showArtwork = true,
                showTrackNumber = false,
                isCircular = isArtists,
                showTrailing = withTrailing,
                thumbSize = 46.dp,
                titleFraction = titleFraction,
                subtitleFraction = subtitleFractions[index % subtitleFractions.size]
            )
        }
    }
}
