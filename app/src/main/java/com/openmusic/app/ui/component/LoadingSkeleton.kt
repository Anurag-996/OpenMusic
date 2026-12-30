package com.openmusic.app.ui.component

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.openmusic.app.ui.theme.OpenMusicTheme
import com.openmusic.app.ui.theme.DesignTokens

/**
 * Stable handle for the shimmer animation.
 *
 * The animated translation is exposed as [State] and only read from the draw
 * phase in [shimmerBackground], so the shimmer repaints each frame without
 * invalidating composition (which previously re-composed entire skeletons at
 * display refresh rate while scrolling).
 */
@Stable
class Shimmer internal constructor(
    private val translate: State<Float>,
    internal val baseColor: Color,
    internal val highlightColor: Color
) {
    internal fun offset(): Float = translate.value
}

/**
 * Creates an animated linear gradient shimmer with smooth 1400ms looping translation.
 *
 * The returned [Shimmer] holds animation state; it does not snapshot the
 * current frame, so callers never recompose as the animation advances.
 */
@Composable
fun rememberShimmerBrush(): Shimmer {
    val transition = rememberInfiniteTransition(label = "ShimmerTransition")
    val translateAnim = transition.animateFloat(
        initialValue = 0f,
        targetValue = 1100f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ShimmerTranslate"
    )

    val isOled = OpenMusicTheme.colors.background == Color.Black
    // Use translucent white over the active surface so skeletons remain clearly
    // legible on pure #000000 OLED black instead of multiplying #16161A down to #0A0A0C.
    val baseColor = if (isOled) {
        Color.White.copy(alpha = 0.062f)
    } else {
        Color.White.copy(alpha = 0.052f)
    }
    val highlightColor = if (isOled) {
        Color.White.copy(alpha = 0.132f)
    } else {
        Color.White.copy(alpha = 0.108f)
    }

    return remember(translateAnim, baseColor, highlightColor) {
        Shimmer(translateAnim, baseColor, highlightColor)
    }
}

/**
 * Clips to [shape] and draws the animated shimmer gradient in the draw phase.
 */
fun Modifier.shimmerBackground(
    shimmer: Shimmer,
    shape: Shape = RoundedCornerShape(DesignTokens.CornerRadius.sm)
): Modifier = this
    .clip(shape)
    .drawBehind {
        val translate = shimmer.offset()
        // Reading the animation state above happens inside the draw scope, so
        // each frame only invalidates drawing for this node.
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(
                    shimmer.baseColor,
                    shimmer.highlightColor,
                    shimmer.baseColor
                ),
                start = Offset(translate - 350f, translate - 350f),
                end = Offset(translate, translate)
            )
        )
    }

/**
 * Skeleton placeholder imitating a [SongItemRow] with pixel-matched geometry:
 * 16dp horizontal / 6dp vertical padding, 48dp thumb at 10dp radius,
 * title/subtitle line heights, optional track number and overflow slot.
 *
 * @param brush Shimmer brush to apply.
 * @param modifier Composable modifier.
 * @param showArtwork Whether to reserve the thumbnail slot.
 * @param showTrackNumber Whether to reserve the 28dp track-number slot.
 * @param titleFraction Width fraction of the title line for natural variance.
 * @param subtitleFraction Width fraction of the subtitle line.
 * @param isCircular Whether the thumbnail slot is a circle (artist rows).
 * @param showTrailing Whether to reserve the 48dp trailing action slot.
 * @param thumbSize Thumbnail slot dimension (48dp for songs, 54dp for artists).
 */
@Composable
fun SkeletonSongRow(
    brush: Shimmer = rememberShimmerBrush(),
    modifier: Modifier = Modifier,
    showArtwork: Boolean = true,
    showTrackNumber: Boolean = false,
    titleFraction: Float = 0.6f,
    subtitleFraction: Float = 0.35f,
    isCircular: Boolean = false,
    showTrailing: Boolean = true,
    thumbSize: Dp = 48.dp
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (showTrackNumber) {
            Box(
                modifier = Modifier
                    .width(28.dp)
                    .padding(end = DesignTokens.Spacing.xs),
                contentAlignment = Alignment.CenterStart
            ) {
                Box(
                    modifier = Modifier
                        .width(14.dp)
                        .height(14.dp)
                        .shimmerBackground(brush, RoundedCornerShape(DesignTokens.CornerRadius.xs))
                )
            }
        }

        if (showArtwork) {
            Box(
                modifier = Modifier
                    .size(thumbSize)
                    .shimmerBackground(
                        brush,
                        if (isCircular) CircleShape else RoundedCornerShape(10.dp)
                    )
            )

            Spacer(modifier = Modifier.width(DesignTokens.Spacing.md))
        }

        Column(modifier = Modifier.weight(1f)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(titleFraction)
                    .height(14.dp)
                    .shimmerBackground(brush, RoundedCornerShape(DesignTokens.CornerRadius.xs))
            )
            Spacer(modifier = Modifier.height(5.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth(subtitleFraction)
                    .height(11.dp)
                    .shimmerBackground(brush, RoundedCornerShape(DesignTokens.CornerRadius.xs))
            )
        }

        // Reserves the 48dp overflow ripple target so rows don't shift when content loads.
        if (showTrailing) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .offset(x = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .shimmerBackground(brush, CircleShape)
                )
            }
        }
    }
}

/**
 * Skeleton placeholder imitating a [MediaCard].
 *
 * @param brush Shimmer brush to apply.
 * @param size Card square dimension.
 * @param modifier Composable modifier.
 */
@Composable
fun SkeletonMediaCard(
    brush: Shimmer = rememberShimmerBrush(),
    size: Dp = 124.dp,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.width(size)) {
        Box(
            modifier = Modifier
                .size(size)
                .shimmerBackground(brush, RoundedCornerShape(DesignTokens.CornerRadius.md))
        )
        Spacer(modifier = Modifier.height(DesignTokens.Spacing.sm))
        Box(
            modifier = Modifier
                .fillMaxWidth(0.8f)
                .height(12.dp)
                .shimmerBackground(brush, RoundedCornerShape(DesignTokens.CornerRadius.xs))
        )
        Spacer(modifier = Modifier.height(DesignTokens.Spacing.xs))
        Box(
            modifier = Modifier
                .fillMaxWidth(0.5f)
                .height(10.dp)
                .shimmerBackground(brush, RoundedCornerShape(DesignTokens.CornerRadius.xs))
        )
    }
}

/**
 * Skeleton placeholder imitating a 16:9 widescreen video or podcast episode card.
 *
 * @param brush Shimmer brush to apply.
 * @param modifier Composable modifier.
 */
@Composable
fun SkeletonVideoCard(
    brush: Shimmer = rememberShimmerBrush(),
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.width(136.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .shimmerBackground(brush, RoundedCornerShape(DesignTokens.CornerRadius.sm))
        )
        Spacer(modifier = Modifier.height(DesignTokens.Spacing.xs))
        Box(
            modifier = Modifier
                .fillMaxWidth(0.85f)
                .height(13.dp)
                .shimmerBackground(brush, RoundedCornerShape(DesignTokens.CornerRadius.xs))
        )
        Spacer(modifier = Modifier.height(3.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth(0.55f)
                .height(11.dp)
                .shimmerBackground(brush, RoundedCornerShape(DesignTokens.CornerRadius.xs))
        )
    }
}

/**
 * Skeleton placeholder imitating a horizontal content shelf with title and media cards.
 *
 * @param brush Shimmer brush to apply.
 * @param modifier Composable modifier.
 */
@Composable
fun SkeletonShelf(
    brush: Shimmer = rememberShimmerBrush(),
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = DesignTokens.Spacing.md)
    ) {
        Box(
            modifier = Modifier
                .padding(horizontal = DesignTokens.Spacing.xl, vertical = DesignTokens.Spacing.xs)
                .width(140.dp)
                .height(18.dp)
                .shimmerBackground(brush, RoundedCornerShape(DesignTokens.CornerRadius.xs))
        )

        Spacer(modifier = Modifier.height(DesignTokens.Spacing.sm))

        LazyRow(
            contentPadding = PaddingValues(horizontal = DesignTokens.Spacing.xl),
            horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)
        ) {
            items(4) {
                SkeletonMediaCard(brush = brush)
            }
        }
    }
}

/**
 * Full-screen skeleton loading view displayed while loading the Home feed.
 *
 * @param modifier Composable modifier.
 */
@Composable
fun HomeSkeletonView(modifier: Modifier = Modifier) {
    val brush = rememberShimmerBrush()

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(top = DesignTokens.Spacing.xl)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = DesignTokens.Spacing.xl, vertical = DesignTokens.Spacing.xs)
        ) {
            Box(
                modifier = Modifier
                    .width(160.dp)
                    .height(24.dp)
                    .shimmerBackground(brush, RoundedCornerShape(DesignTokens.CornerRadius.xs))
            )
        }

        Spacer(modifier = Modifier.height(DesignTokens.Spacing.md))

        repeat(3) {
            SkeletonSongRow(brush = brush)
        }

        Spacer(modifier = Modifier.height(DesignTokens.Spacing.lg))

        SkeletonShelf(brush = brush)
        SkeletonShelf(brush = brush)
    }
}

/**
 * Shared centered pill pair mirroring [DetailAccentPill] ("Play") and
 * [DetailSurfacePill] ("Shuffle") in [DetailHero].
 */
@Composable
private fun SkeletonDetailActionPills(
    brush: Shimmer,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(96.dp)
                .height(40.dp)
                .shimmerBackground(brush, RoundedCornerShape(DesignTokens.CornerRadius.full))
        )
        Box(
            modifier = Modifier
                .width(114.dp)
                .height(40.dp)
                .shimmerBackground(brush, RoundedCornerShape(DesignTokens.CornerRadius.full))
        )
    }
}

private val detailTitleFractions = listOf(0.62f, 0.48f, 0.58f, 0.66f, 0.52f, 0.60f, 0.44f, 0.56f)
private val detailSubtitleFractions = listOf(0.34f, 0.28f, 0.40f, 0.30f, 0.36f, 0.26f, 0.32f, 0.38f)

/**
 * Skeleton track row mirroring [DetailTrackRow] geometry:
 * 10dp start / 2dp end visual gutter (with 8dp inner IconButton inset = 10dp dot margin),
 * 46dp artwork at 6dp radius, 11dp gap, title/artist lines, duration slot, and 34dp trailing menu dot.
 */
@Composable
private fun SkeletonDetailTrackRow(
    brush: Shimmer,
    titleFraction: Float,
    subtitleFraction: Float
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 2.dp)
            .padding(start = 6.dp, end = 0.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .shimmerBackground(brush, RoundedCornerShape(6.dp))
        )

        Spacer(modifier = Modifier.width(11.dp))

        Column(modifier = Modifier.weight(1f)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(titleFraction)
                    .height(14.dp)
                    .shimmerBackground(brush, RoundedCornerShape(DesignTokens.CornerRadius.xs))
            )
            Spacer(modifier = Modifier.height(5.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth(subtitleFraction)
                    .height(11.dp)
                    .shimmerBackground(brush, RoundedCornerShape(DesignTokens.CornerRadius.xs))
            )
        }

        Box(
            modifier = Modifier
                .padding(start = 8.dp)
                .width(30.dp)
                .height(11.dp)
                .shimmerBackground(brush, RoundedCornerShape(DesignTokens.CornerRadius.xs))
        )

        Box(
            modifier = Modifier.size(34.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .shimmerBackground(brush, CircleShape)
            )
        }
    }
}

/**
 * Shared hero + tracklist skeleton matching [DetailHero] and [DetailTrackRow]
 * used by both [AlbumScreen] and [PlaylistScreen].
 */
@Composable
private fun DetailCollectionSkeletonView(modifier: Modifier = Modifier) {
    val brush = rememberShimmerBrush()

    Column(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 10.dp, top = 20.dp, bottom = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(184.dp)
                    .shimmerBackground(brush, RoundedCornerShape(12.dp))
            )

            Spacer(modifier = Modifier.height(16.dp))

            Box(
                modifier = Modifier
                    .width(204.dp)
                    .height(21.dp)
                    .shimmerBackground(brush, RoundedCornerShape(DesignTokens.CornerRadius.xs))
            )

            Spacer(modifier = Modifier.height(7.dp))

            Box(
                modifier = Modifier
                    .width(148.dp)
                    .height(12.dp)
                    .shimmerBackground(brush, RoundedCornerShape(DesignTokens.CornerRadius.xs))
            )

            Spacer(modifier = Modifier.height(15.dp))

            SkeletonDetailActionPills(brush = brush)
        }

        detailTitleFractions.forEachIndexed { index, titleFraction ->
            SkeletonDetailTrackRow(
                brush = brush,
                titleFraction = titleFraction,
                subtitleFraction = detailSubtitleFractions[index % detailSubtitleFractions.size]
            )
        }
    }
}

/**
 * Full-screen skeleton mirroring [PlaylistScreen]: 184dp hero artwork at 12dp radius,
 * title + metadata stack, centered Play / Shuffle pills, then compact 46dp artwork rows.
 *
 * @param modifier Composable modifier.
 */
@Composable
fun PlaylistSkeletonView(modifier: Modifier = Modifier) {
    DetailCollectionSkeletonView(modifier = modifier)
}

/**
 * Full-screen skeleton mirroring [AlbumScreen]: 184dp cover at 12dp radius,
 * title + metadata stack, centered Play / Shuffle pills, then compact 46dp artwork rows.
 *
 * @param modifier Composable modifier.
 */
@Composable
fun AlbumSkeletonView(modifier: Modifier = Modifier) {
    DetailCollectionSkeletonView(modifier = modifier)
}

/**
 * Full-screen skeleton mirroring [ArtistScreen]: full-bleed 340dp banner with
 * bottom background fade, overlay back button and bottom-aligned name/stats,
 * Radio pill + 52dp shuffle FAB action row, Top songs section with compact
 * 46dp detail rows, then an Albums card shelf.
 *
 * @param modifier Composable modifier.
 */
@Composable
fun ArtistSkeletonView(modifier: Modifier = Modifier) {
    val brush = rememberShimmerBrush()
    val backgroundColor = OpenMusicTheme.colors.background

    Column(modifier = modifier.fillMaxSize()) {
        // Full-bleed banner portrait with bottom fade into background.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(340.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .shimmerBackground(brush, RectangleShape)
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Transparent,
                            0.55f to Color.Black.copy(alpha = 0.35f),
                            1.0f to backgroundColor
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .statusBarsPadding()
                    .padding(start = 10.dp, top = 6.dp)
                    .size(40.dp)
                    .shimmerBackground(brush, CircleShape)
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 10.dp, vertical = 12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(200.dp)
                        .height(28.dp)
                        .shimmerBackground(brush, RoundedCornerShape(DesignTokens.CornerRadius.xs))
                )
                Spacer(modifier = Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .width(140.dp)
                        .height(13.dp)
                        .shimmerBackground(brush, RoundedCornerShape(DesignTokens.CornerRadius.xs))
                )
            }
        }

        // Action row: Radio pill + shuffle FAB, shared 52dp height.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(110.dp)
                    .fillMaxHeight()
                    .shimmerBackground(brush, RoundedCornerShape(DesignTokens.CornerRadius.full))
            )
            Spacer(modifier = Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .shimmerBackground(brush, CircleShape)
            )
        }

        // Top songs section header + 5 DetailTrackRows.
        Box(
            modifier = Modifier
                .padding(start = 10.dp, end = 10.dp, top = 20.dp, bottom = 8.dp)
                .width(116.dp)
                .height(19.dp)
                .shimmerBackground(brush, RoundedCornerShape(DesignTokens.CornerRadius.xs))
        )

        detailTitleFractions.take(5).forEachIndexed { index, titleFraction ->
            SkeletonDetailTrackRow(
                brush = brush,
                titleFraction = titleFraction,
                subtitleFraction = detailSubtitleFractions[index % detailSubtitleFractions.size]
            )
        }

        // Discography / Albums shelf below top songs.
        Box(
            modifier = Modifier
                .padding(start = 10.dp, end = 10.dp, top = 20.dp, bottom = 10.dp)
                .width(92.dp)
                .height(19.dp)
                .shimmerBackground(brush, RoundedCornerShape(DesignTokens.CornerRadius.xs))
        )

        LazyRow(
            contentPadding = PaddingValues(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(4) {
                SkeletonMediaCard(brush = brush, size = 122.dp)
            }
        }
    }
}

/**
 * Skeleton placeholder mirroring a search section header
 * (16dp start / 8dp end gutters, 16sp title + quiet count/action slots).
 * Filter tabs show the count beside the title with an empty top-right;
 * ALL-tab headers show the "See all" action at the top-right instead.
 */
@Composable
fun SkeletonSearchHeader(
    brush: Shimmer,
    modifier: Modifier = Modifier,
    topPadding: Dp = 20.dp,
    trailingWidth: Dp = 56.dp,
    showTrailing: Boolean = true
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 8.dp, top = topPadding, bottom = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f, fill = false),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(96.dp)
                    .height(17.dp)
                    .shimmerBackground(brush, RoundedCornerShape(DesignTokens.CornerRadius.xs))
            )
            if (!showTrailing) {
                Spacer(modifier = Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .width(20.dp)
                        .height(13.dp)
                        .shimmerBackground(brush, RoundedCornerShape(DesignTokens.CornerRadius.xs))
                )
            }
        }
        if (showTrailing) {
            Box(
                modifier = Modifier
                    .width(trailingWidth)
                    .height(13.dp)
                    .shimmerBackground(brush, RoundedCornerShape(DesignTokens.CornerRadius.xs))
            )
        }
    }
}

/**
 * Full-screen skeleton mirroring the search results list layout: slim minimal
 * top-result card (label + 52dp thumb + title/subtitle + quiet trailing
 * chevron inside a 14dp card), then Songs and subsequent sections with 46dp
 * list rows.
 *
 * @param modifier Composable modifier.
 */
@Composable
fun SearchResultsSkeletonView(modifier: Modifier = Modifier) {
    val brush = rememberShimmerBrush()
    val colors = OpenMusicTheme.colors

    Column(modifier = modifier.fillMaxSize()) {
        // Slim minimal Top result card skeleton
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(68.dp)
                    .height(13.dp)
                    .shimmerBackground(brush, RoundedCornerShape(DesignTokens.CornerRadius.xs))
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.surface)
                    .border(0.75.dp, colors.border, RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .shimmerBackground(brush, RoundedCornerShape(8.dp))
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.55f)
                            .height(15.5.dp)
                            .shimmerBackground(brush, RoundedCornerShape(DesignTokens.CornerRadius.xs))
                    )
                    Spacer(modifier = Modifier.height(5.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.36f)
                            .height(12.dp)
                            .shimmerBackground(brush, RoundedCornerShape(DesignTokens.CornerRadius.xs))
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .shimmerBackground(brush, CircleShape)
                )
            }
        }

        // Songs section (14dp header offset, 4 rows, no trailing slot).
        SkeletonSearchHeader(brush = brush, topPadding = 14.dp)
        SkeletonSongRow(brush = brush, thumbSize = 46.dp, showTrailing = false, titleFraction = 0.62f, subtitleFraction = 0.34f)
        SkeletonSongRow(brush = brush, thumbSize = 46.dp, showTrailing = false, titleFraction = 0.48f, subtitleFraction = 0.28f)
        SkeletonSongRow(brush = brush, thumbSize = 46.dp, showTrailing = false, titleFraction = 0.58f, subtitleFraction = 0.40f)
        SkeletonSongRow(brush = brush, thumbSize = 46.dp, showTrailing = false, titleFraction = 0.52f, subtitleFraction = 0.30f)

        // Next section (default 20dp header offset, rows without trailing slot).
        SkeletonSearchHeader(brush = brush)
        SkeletonSongRow(brush = brush, thumbSize = 46.dp, showTrailing = false, titleFraction = 0.55f, subtitleFraction = 0.36f)
        SkeletonSongRow(brush = brush, thumbSize = 46.dp, showTrailing = false, titleFraction = 0.66f, subtitleFraction = 0.26f)
        SkeletonSongRow(brush = brush, thumbSize = 46.dp, showTrailing = false, titleFraction = 0.44f, subtitleFraction = 0.32f)
    }
}
