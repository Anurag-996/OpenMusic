package com.openmusic.app.ui.component

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.openmusic.app.domain.model.Song
import com.openmusic.app.ui.theme.OpenMusicTheme
import com.openmusic.app.ui.theme.DesignTokens

/**
 * Dynamic 4-bar animated equalizer wave indicator for currently playing tracks.
 * Replaces static icons with a fluid, organic audio visualizer animation.
 *
 * The bars are painted on a [Canvas] and animation state is read in the draw
 * phase, so the wave never recomposes its row while scrolling. When
 * [isAnimating] is false no animation is scheduled at all and the bars settle
 * into their static shape.
 */
@Composable
fun AnimatedEqualizerWave(
    isAnimating: Boolean,
    modifier: Modifier = Modifier,
    barColor: Color = OpenMusicTheme.colors.accentBright
) {
    val barWidth = 2.5.dp
    val barSpacing = 2.dp
    val maxHeight = 16.dp
    val totalWidth = barWidth * 4 + barSpacing * 3
    // Caller modifiers (e.g. compact badge sizes) win over the defaults,
    // matching the previous layout ordering.
    val waveModifier = Modifier
        .width(totalWidth)
        .then(modifier)
        .height(maxHeight)

    if (isAnimating) {
        val infiniteTransition = rememberInfiniteTransition(label = "EqualizerWaveAnim")

        val bar1Fraction = infiniteTransition.animateFloat(
            initialValue = 0.25f,
            targetValue = 0.95f,
            animationSpec = infiniteRepeatable(
                animation = tween(420, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "EqualizerBar1"
        )

        val bar2Fraction = infiniteTransition.animateFloat(
            initialValue = 0.90f,
            targetValue = 0.20f,
            animationSpec = infiniteRepeatable(
                animation = tween(520, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "EqualizerBar2"
        )

        val bar3Fraction = infiniteTransition.animateFloat(
            initialValue = 0.35f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(380, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "EqualizerBar3"
        )

        val bar4Fraction = infiniteTransition.animateFloat(
            initialValue = 0.75f,
            targetValue = 0.30f,
            animationSpec = infiniteRepeatable(
                animation = tween(460, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "EqualizerBar4"
        )

        // Reused between frames so the playing row does not allocate a new
        // FloatArray on every draw pass while the list scrolls.
        val fractions = remember { FloatArray(4) }
        Canvas(modifier = waveModifier) {
            // State reads happen inside the draw scope, so only the canvas
            // repaints each frame instead of the enclosing composables.
            fractions[0] = bar1Fraction.value
            fractions[1] = bar2Fraction.value
            fractions[2] = bar3Fraction.value
            fractions[3] = bar4Fraction.value
            drawEqualizerBars(fractions = fractions, barColor = barColor)
        }
    } else {
        Canvas(modifier = waveModifier) {
            drawEqualizerBars(
                fractions = idleEqualizerFractions,
                barColor = barColor
            )
        }
    }
}

private val idleEqualizerFractions = floatArrayOf(0.35f, 0.70f, 0.50f, 0.30f)

private fun DrawScope.drawEqualizerBars(
    fractions: FloatArray,
    barColor: Color
) {
    // 2dp gap for a 2.5dp bar, scaled to whatever width the slot allows.
    val gapRatio = 2f / 2.5f
    val unitCount = fractions.size + (fractions.size - 1) * gapRatio
    val barWidthPx = size.width / unitCount
    val barSpacingPx = barWidthPx * gapRatio
    val baseline = size.height

    fractions.forEachIndexed { index, fraction ->
        val barHeight = baseline * fraction.coerceIn(0f, 1f)
        drawRoundRect(
            color = barColor,
            topLeft = Offset(index * (barWidthPx + barSpacingPx), baseline - barHeight),
            size = Size(barWidthPx, barHeight),
            cornerRadius = CornerRadius(barWidthPx / 2f)
        )
    }
}

/**
 * High-density song row item displaying thumbnail, active equalizer overlay when playing,
 * track title, artist attribution, duration, optional track number, and more options button.
 *
 * @param song Target [Song] data.
 * @param isPlayingCurrent Whether this song is currently loaded/playing.
 * @param onClick Invoked when row is clicked.
 * @param onMoreClick Optional callback when the three-dot overflow button is clicked.
 * @param trackNumber Optional 1-based track number index for album/playlist tracklists.
 * @param isPlaybackActive Whether playback is actively running (controls equalizer animation).
 * @param modifier Composable modifier.
 */
@Composable
fun SongItemRow(
    song: Song,
    isPlayingCurrent: Boolean = false,
    onClick: () -> Unit,
    onMoreClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    trackNumber: Int? = null,
    isPlaybackActive: Boolean = true,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Optional Track Number for Albums/Playlists
        if (trackNumber != null) {
            Text(
                text = "$trackNumber",
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = if (isPlayingCurrent) FontWeight.Bold else FontWeight.Normal,
                    fontSize = 13.5.sp
                ),
                color = if (isPlayingCurrent) OpenMusicTheme.colors.accentBright else OpenMusicTheme.colors.textMuted,
                modifier = Modifier
                    .width(28.dp)
                    .padding(end = DesignTokens.Spacing.xs)
            )
        }

        // Thumbnail with Clean Playing Indicator (hidden when the song
        // carries no artwork, e.g. album track rows — number/title carry it)
        if (!song.artworkUrl.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(OpenMusicTheme.colors.surfaceElevated)
                    .border(
                        width = 0.75.dp,
                        color = OpenMusicTheme.colors.border,
                        shape = RoundedCornerShape(10.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                AsyncImage(
                    model = song.artworkUrl,
                    contentDescription = song.title,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )

                if (isPlayingCurrent) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.60f)),
                        contentAlignment = Alignment.Center
                    ) {
                        AnimatedEqualizerWave(
                            isAnimating = isPlaybackActive,
                            barColor = OpenMusicTheme.colors.accentBright
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(DesignTokens.Spacing.md))
        }

        // Title and Artist Info
        Column(
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = song.title,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = if (isPlayingCurrent) FontWeight.SemiBold else FontWeight.Medium,
                    fontSize = 14.5.sp,
                    letterSpacing = (-0.15).sp
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = if (isPlayingCurrent) OpenMusicTheme.colors.accentBright else OpenMusicTheme.colors.textPrimary
            )

            Spacer(modifier = Modifier.height(2.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (song.isExplicit) {
                    ExplicitBadge(size = 13.dp, fontSize = 8.5.sp)
                    Spacer(modifier = Modifier.width(5.dp))
                }
                Text(
                    text = song.artistNames,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Normal
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = OpenMusicTheme.colors.textSecondary,
                    modifier = Modifier.weight(1f, fill = false)
                )

                if (song.durationText != null) {
                    Text(
                        text = " • ${song.durationText}",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Normal
                        ),
                        color = OpenMusicTheme.colors.textMuted
                    )
                }
            }
        }

        // More Options (48dp circular ripple target, nudged to the edge)
        if (onMoreClick != null) {
            IconButton(
                onClick = onMoreClick,
                modifier = Modifier
                    .size(48.dp)
                    .offset(x = 8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "Options",
                    tint = OpenMusicTheme.colors.textMuted,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}
