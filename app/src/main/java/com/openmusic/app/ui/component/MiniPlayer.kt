package com.openmusic.app.ui.component

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.openmusic.app.domain.model.Song
import com.openmusic.app.ui.theme.OpenMusicTheme
import com.openmusic.app.util.resize
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import kotlinx.coroutines.isActive
import kotlin.math.abs

/**
 * 56dp floating mini player from the OpenMusic design: 42dp artwork, title /
 * artist stack, heart and play controls, plus a 2dp accent progress line.
 *
 * Horizontal swipes still skip tracks, and tapping the card opens Now Playing.
 *
 * @param song Currently active track.
 * @param isPlaying Whether playback is actively progressing.
 * @param totalDurationMs Duration of the active track in milliseconds.
 * @param currentPositionMs Position state read only by the progress line, so
 *   position ticks never recompose the player chrome.
 * @param onPlayPauseClick Invoked to toggle play/pause state.
 * @param onSkipNextClick Invoked when swiping left.
 * @param onClick Invoked to open the full-screen Now Playing screen.
 * @param modifier Composable modifier.
 * @param onSkipPreviousClick Invoked when swiping right.
 * @param hazeState Optional backdrop-blur state. When null, the card uses its
 *   translucent fallback without a blur layer.
 */
@Composable
fun MiniPlayer(
    song: Song,
    isPlaying: Boolean,
    totalDurationMs: Long,
    currentPositionMs: State<Long>,
    onPlayPauseClick: () -> Unit,
    onSkipNextClick: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onSkipPreviousClick: () -> Unit = {},
    isLiked: Boolean = false,
    onToggleLike: () -> Unit = {},
    hazeState: HazeState? = null
) {
    val colors = OpenMusicTheme.colors
    val shape = RoundedCornerShape(12.dp)
    // Minimal, dark frosted blur: avoids chalky noise or bright washes while
    // keeping subtle movement from artwork scrolling behind the card.
    val hazeStyle = remember(colors.navSurface, colors.surface) {
        HazeStyle(
            backgroundColor = colors.navSurface,
            tint = HazeTint(colors.surface.copy(alpha = 0.76f)),
            blurRadius = 9.dp,
            noiseFactor = 0f
        )
    }
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 10.dp, end = 10.dp, top = 2.dp, bottom = 6.dp)
            .height(56.dp)
            .shadow(
                elevation = 8.dp,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = 0.55f),
                spotColor = Color.Black.copy(alpha = 0.55f)
            )
            .clip(shape)
            .then(
                if (hazeState != null) {
                    Modifier.hazeEffect(state = hazeState, style = hazeStyle)
                } else {
                    Modifier.background(colors.glassSurface.copy(alpha = 0.95f))
                }
            )
            .border(
                width = 0.75.dp,
                color = colors.border,
                shape = shape
            )
            .pointerInput(Unit) {
                val touchSlopPx = viewConfiguration.touchSlop
                val skipThresholdPx = 56.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var totalDrag = 0f
                    var isDrag = false

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (change.changedToUp()) {
                            if (isDrag) {
                                if (totalDrag < -skipThresholdPx) onSkipNextClick()
                                else if (totalDrag > skipThresholdPx) onSkipPreviousClick()
                            } else if (!change.isConsumed) {
                                onClick()
                            }
                            break
                        }
                        val dx = change.position.x - down.position.x
                        totalDrag = dx
                        if (abs(totalDrag) > touchSlopPx) {
                            isDrag = true
                            change.consume()
                        }
                    }
                }
            },
        color = Color.Transparent
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 8.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    OpenMusicTheme.colors.artworkGradientTop,
                                    OpenMusicTheme.colors.artworkGradientBottom
                                )
                            )
                        )
                        .border(0.75.dp, OpenMusicTheme.colors.border, RoundedCornerShape(7.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (!song.artworkUrl.isNullOrBlank()) {
                        val context = LocalContext.current
                        val highResArtwork = remember(song.artworkUrl) {
                            song.artworkUrl?.resize(544, 544)
                        }
                        val imageRequest = remember(highResArtwork) {
                            ImageRequest.Builder(context)
                                .data(highResArtwork)
                                .crossfade(true)
                                .memoryCachePolicy(CachePolicy.ENABLED)
                                .diskCachePolicy(CachePolicy.ENABLED)
                                .build()
                        }
                        AsyncImage(
                            model = imageRequest,
                            contentDescription = song.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = "Music",
                            tint = OpenMusicTheme.colors.textSecondary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = song.title,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 13.5.sp,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold
                        ),
                        maxLines = 1,
                        color = OpenMusicTheme.colors.textPrimary,
                        modifier = Modifier.slidingTrackMarquee()
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (song.isExplicit) {
                            ExplicitBadge(size = 12.dp, fontSize = 8.sp)
                            Spacer(modifier = Modifier.width(4.dp))
                        }
                        Text(
                            text = song.artistNames,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                            maxLines = 1,
                            color = OpenMusicTheme.colors.textSecondary,
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .slidingTrackMarquee()
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    val haptics = LocalHapticFeedback.current
                    val likeScale by animateFloatAsState(
                        targetValue = if (isLiked) 1.12f else 1f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMedium
                        ),
                        label = "MiniPlayerLikeScale"
                    )
                    IconButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleLike()
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = if (isLiked) "Remove from Liked Songs" else "Like track",
                            tint = if (isLiked) OpenMusicTheme.colors.accent else OpenMusicTheme.colors.textSecondary,
                            modifier = Modifier
                                .size(18.dp)
                                .scale(likeScale)
                        )
                    }
                    IconButton(
                        onClick = onPlayPauseClick,
                        modifier = Modifier.size(36.dp)
                    ) {
                        AnimatedContent(
                            targetState = isPlaying,
                            transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(160)) },
                            label = "MiniPlayerPlayPauseAnim"
                        ) { playing ->
                            Icon(
                                imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (playing) "Pause" else "Play",
                                tint = OpenMusicTheme.colors.textPrimary,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                }
            }

            MiniPlayerProgress(
                songId = song.id,
                isPlaying = isPlaying,
                currentPositionMs = currentPositionMs,
                totalDurationMs = totalDurationMs,
                color = OpenMusicTheme.colors.accent,
                trackColor = OpenMusicTheme.colors.trackInactive,
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }
}

/**
 * Smooth continuous horizontal marquee for single-line track titles and artist names
 * that exceed their available width, matching Spotify/YouTube Music behavior.
 */
internal fun Modifier.slidingTrackMarquee(): Modifier = this.basicMarquee(
    iterations = Int.MAX_VALUE,
    initialDelayMillis = 1200,
    repeatDelayMillis = 1600,
    velocity = 28.dp
)

/**
 * Isolated progress line. Only this leaf observes position updates, and the
 * animated fraction is read in the draw phase, so the rest of the mini player
 * keeps its composition while the track plays.
 */
@Composable
private fun MiniPlayerProgress(
    songId: String,
    isPlaying: Boolean,
    currentPositionMs: State<Long>,
    totalDurationMs: Long,
    color: Color,
    trackColor: Color,
    modifier: Modifier = Modifier
) {
    val safeDuration = totalDurationMs.coerceAtLeast(1L).toFloat()
    val smoothFraction = remember { mutableFloatStateOf(0f) }

    // Reset immediately on track change so the bar never glides backward from the previous song.
    LaunchedEffect(songId, totalDurationMs) {
        smoothFraction.floatValue = (currentPositionMs.value.toFloat() / safeDuration).coerceIn(0f, 1f)
    }

    LaunchedEffect(songId, isPlaying, totalDurationMs) {
        var anchorPosMs = currentPositionMs.value
        var anchorNanos = System.nanoTime()
        smoothFraction.floatValue = (anchorPosMs.toFloat() / safeDuration).coerceIn(0f, 1f)

        if (!isPlaying || totalDurationMs <= 0L) return@LaunchedEffect

        while (isActive) {
            withFrameNanos { frameNanos ->
                val latestPosMs = currentPositionMs.value
                val predictedMs = anchorPosMs + ((frameNanos - anchorNanos) / 1_000_000L).coerceAtLeast(0L)
                // Re-anchor on seeks/large jumps or when player advances past prediction;
                // ignore tiny backward jitter so the bar never steps back 1px.
                if (abs(latestPosMs - predictedMs) > 450L || latestPosMs > predictedMs) {
                    anchorPosMs = latestPosMs
                    anchorNanos = frameNanos
                }
                val displayMs = (anchorPosMs + ((frameNanos - anchorNanos) / 1_000_000L).coerceAtLeast(0L))
                    .coerceIn(0L, totalDurationMs)
                smoothFraction.floatValue = (displayMs.toFloat() / safeDuration).coerceIn(0f, 1f)
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(2.dp)
            .background(trackColor)
            .drawBehind {
                val width = size.width * smoothFraction.floatValue.coerceIn(0f, 1f)
                if (width > 0f) {
                    drawRoundRect(
                        color = color,
                        size = size.copy(width = width),
                        cornerRadius = CornerRadius(size.height / 2f, size.height / 2f)
                    )
                }
            }
    )
}
