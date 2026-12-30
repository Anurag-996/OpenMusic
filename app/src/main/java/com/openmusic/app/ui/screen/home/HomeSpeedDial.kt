package com.openmusic.app.ui.screen.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.openmusic.app.domain.model.Song
import com.openmusic.app.ui.component.AnimatedEqualizerWave
import com.openmusic.app.ui.theme.OpenMusicTheme
import com.openmusic.app.ui.theme.DesignTokens
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Speed Dial shelf providing fast 1-tap playback in a 3x3 square paginated grid.
 * Page 0 includes 8 top tracks with the animated Lucky Die shuffle tile in the 9th slot.
 */
@Composable
internal fun SpeedDialShelf(
    items: List<SpeedDialItem>,
    currentPlayingSongId: String?,
    refreshTrigger: Int = 0,
    onItemClick: (SpeedDialItem) -> Unit,
    onMenuClick: (SpeedDialItem) -> Unit = {}
) {
    if (items.isEmpty()) return

    val pages = remember(items) { items.chunked(9) }
    val pagerState = rememberPagerState(pageCount = { pages.size })

    // Snap back to page 0 ONLY on manual pull-to-refresh, never during song playback changes
    LaunchedEffect(refreshTrigger) {
        if (refreshTrigger > 0 && pagerState.currentPage != 0) {
            pagerState.scrollToPage(0)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 8.dp)
    ) {
        // Sleek minimal section header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Speed dial",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.3).sp
                ),
                color = OpenMusicTheme.colors.textPrimary
            )
        }

        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxWidth()
        ) { pageIndex ->
            val pageItems = pages.getOrElse(pageIndex) { emptyList() }
            val rows = remember(pageItems) { pageItems.chunked(3) }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                rows.forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        rowItems.forEach { item ->
                            if (item.isLucky) {
                                SpeedDialDieCard(
                                    onClick = { onItemClick(item) },
                                    modifier = Modifier.weight(1f)
                                )
                            } else {
                                val isPlaying = item.song?.id == currentPlayingSongId
                                SpeedDialSquareCard(
                                    item = item,
                                    isPlaying = isPlaying,
                                    onClick = { onItemClick(item) },
                                    onLongClick = { onMenuClick(item) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        for (i in rowItems.size until 3) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        // Pager indicator dots (shown when more than 1 page exists)
        if (pages.size > 1) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(pages.size) { iteration ->
                    val isCurrent = pagerState.currentPage == iteration
                    val width by animateDpAsState(
                        targetValue = if (isCurrent) 14.dp else 5.dp,
                        label = "dot_width"
                    )
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 3.dp)
                            .height(5.dp)
                            .width(width)
                            .clip(CircleShape)
                            .background(
                                if (isCurrent) OpenMusicTheme.colors.textPrimary
                                else OpenMusicTheme.colors.textMuted.copy(alpha = 0.35f)
                            )
                    )
                }
            }
        }
    }
}

/**
 * Minimalist Speed Dial Song Card.
 * Displays artwork with subtle multi-stop scrim, a crisp single-line title at the bottom,
 * and a discreet mini-equalizer badge when actively playing.
 */
@Composable
internal fun SpeedDialSquareCard(
    item: SpeedDialItem,
    isPlaying: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = OpenMusicTheme.colors.surfaceElevated,
        border = BorderStroke(
            width = if (isPlaying) 1.5.dp else 0.5.dp,
            color = if (isPlaying) OpenMusicTheme.colors.accentBright else OpenMusicTheme.colors.border
        ),
        modifier = modifier
            .aspectRatio(1f)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (!item.artworkUrl.isNullOrBlank()) {
                AsyncImage(
                    model = item.artworkUrl,
                    contentDescription = item.title,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = OpenMusicTheme.colors.textMuted,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }

            // Multi-stop clean vignette scrim (ensures single-line title readability)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.28f),
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.45f),
                                Color.Black.copy(alpha = 0.88f)
                            )
                        )
                    )
            )

            // Minimalist single-line bold title
            Text(
                text = item.title,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.5.sp,
                    letterSpacing = (-0.2).sp
                ),
                color = if (isPlaying) OpenMusicTheme.colors.accentBright else Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 7.dp)
            )

            // Discreet floating equalizer badge in top-right when playing
            if (isPlaying) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(5.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.Black.copy(alpha = 0.70f))
                        .padding(horizontal = 5.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    AnimatedEqualizerWave(
                        isAnimating = true,
                        modifier = Modifier.size(13.dp, 10.dp),
                        barColor = OpenMusicTheme.colors.accentBright
                    )
                }
            }
        }
    }
}

/**
 * Minimalist Animated Randomize / Lucky Shuffle Die Card.
 * Classic 5-dot die aesthetic with a premium dark obsidian surface
 * and interactive roll animation on tap.
 */
@Composable
internal fun SpeedDialDieCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val coroutineScope = rememberCoroutineScope()
    val dotOffsetMultiplier = remember { Animatable(1f) }
    var isRolling by remember { mutableStateOf(false) }

    Surface(
        onClick = {
            if (!isRolling) {
                isRolling = true
                coroutineScope.launch {
                    dotOffsetMultiplier.animateTo(0f, tween(160))
                    dotOffsetMultiplier.animateTo(
                        1f,
                        spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow)
                    )
                    isRolling = false
                }
                onClick()
            }
        },
        shape = RoundedCornerShape(10.dp),
        color = OpenMusicTheme.colors.surfaceElevated,
        border = BorderStroke(0.5.dp, OpenMusicTheme.colors.borderStrong),
        modifier = modifier.aspectRatio(1f)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            OpenMusicTheme.colors.surfaceElevated,
                            OpenMusicTheme.colors.surface
                        )
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            val dotColor = OpenMusicTheme.colors.textPrimary
            val dotSize = 12.dp
            val padding = 22.dp
            val multiplier = dotOffsetMultiplier.value

            // 5 Die Dots in classic domino arrangement
            // Top Left
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .offset {
                        IntOffset(
                            (-padding.toPx() * multiplier).roundToInt(),
                            (-padding.toPx() * multiplier).roundToInt()
                        )
                    }
                    .size(dotSize)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            // Top Right
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .offset {
                        IntOffset(
                            (padding.toPx() * multiplier).roundToInt(),
                            (-padding.toPx() * multiplier).roundToInt()
                        )
                    }
                    .size(dotSize)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            // Center
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(dotSize)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            // Bottom Left
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .offset {
                        IntOffset(
                            (-padding.toPx() * multiplier).roundToInt(),
                            (padding.toPx() * multiplier).roundToInt()
                        )
                    }
                    .size(dotSize)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            // Bottom Right
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .offset {
                        IntOffset(
                            (padding.toPx() * multiplier).roundToInt(),
                            (padding.toPx() * multiplier).roundToInt()
                        )
                    }
                    .size(dotSize)
                    .clip(CircleShape)
                    .background(dotColor)
            )
        }
    }
}
