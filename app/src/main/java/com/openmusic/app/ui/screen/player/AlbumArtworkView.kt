package com.openmusic.app.ui.screen.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.openmusic.app.ui.theme.OpenMusicTheme
import com.openmusic.app.util.resize

/**
 * Square album-cover presentation for the Now Playing screen.
 *
 * Mirrors the artwork loading quality of the vinyl disc (1080px request,
 * crossfade, memory/disk/network caches) while replacing the rotating picture
 * disc with a still, softly elevated cover.
 *
 * @param artworkUrl URL of the album cover art.
 * @param songTitle Song title for accessibility descriptions.
 * @param size Square dimension of the cover.
 * @param modifier Composable modifier.
 */
@Composable
internal fun AlbumArtworkView(
    artworkUrl: String?,
    songTitle: String?,
    size: Dp,
    modifier: Modifier = Modifier
) {
    val colors = OpenMusicTheme.colors
    val shape = RoundedCornerShape(size * 0.055f)

    val context = LocalContext.current
    val highResArtworkUrl = remember(artworkUrl) {
        artworkUrl?.resize(1080, 1080)
    }
    val imageRequest = remember(highResArtworkUrl, context) {
        highResArtworkUrl?.let { url ->
            ImageRequest.Builder(context)
                .data(url)
                .crossfade(true)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .networkCachePolicy(CachePolicy.ENABLED)
                .build()
        }
    }

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        // Ambient accent glow that anchors the cover to the room lighting.
        Canvas(modifier = Modifier.size(size * 1.2f)) {
            val radius = this.size.minDimension / 2f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        colors.accent.copy(alpha = 0.10f),
                        colors.accent.copy(alpha = 0.03f),
                        Color.Transparent
                    ),
                    center = this.center,
                    radius = radius
                ),
                radius = radius,
                center = this.center
            )
        }

        Box(
            modifier = Modifier
                .size(size)
                .shadow(
                    elevation = 26.dp,
                    shape = shape,
                    ambientColor = Color.Black.copy(alpha = 0.55f),
                    spotColor = colors.accent.copy(alpha = 0.30f)
                )
                .clip(shape)
                // Pure black letterbox so fitted artwork never shows theme-colored bars.
                .background(Color.Black)
                .border(1.dp, colors.borderStrong, shape)
        ) {
            AnimatedContent(
                targetState = imageRequest,
                transitionSpec = {
                    fadeIn(animationSpec = tween(450)) togetherWith
                        fadeOut(animationSpec = tween(450))
                },
                label = "AlbumArtworkCrossfade",
                modifier = Modifier.fillMaxSize()
            ) { request ->
                if (request != null) {
                    AsyncImage(
                        model = request,
                        contentDescription = songTitle,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    AlbumArtworkFallback(
                        songTitle = songTitle,
                        coverSize = size
                    )
                }
            }

            // Soft overhead sheen so the cover reads as a physical print.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.White.copy(alpha = 0.055f),
                            0.28f to Color.Transparent
                        )
                    )
            )
        }
    }
}

@Composable
private fun AlbumArtworkFallback(
    songTitle: String?,
    coverSize: Dp
) {
    val colors = OpenMusicTheme.colors

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    listOf(colors.surfaceElevated, colors.surfaceCard)
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(coverSize * 0.22f)
                .clip(CircleShape)
                .background(colors.accentSoft)
                .border(1.dp, colors.accent.copy(alpha = 0.30f), CircleShape)
                .padding(coverSize * 0.045f),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = songTitle,
                tint = colors.accentBright,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
