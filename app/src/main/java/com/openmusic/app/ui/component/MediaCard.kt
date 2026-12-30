package com.openmusic.app.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.openmusic.app.ui.theme.OpenMusicTheme
import com.openmusic.app.ui.theme.DesignTokens

/**
 * Clean media card item for horizontal shelves and grids (albums, playlists, and artists).
 *
 * Supports circular framing for artists and 12dp rounded corners for albums/playlists.
 *
 * @param title Primary title text.
 * @param subtitle Secondary subtitle or artist attribution text.
 * @param imageUrl Cover art or avatar image URL.
 * @param onClick Invoked when the card is tapped.
 * @param modifier Composable modifier.
 * @param size Card square dimension, defaulting to 136dp.
 * @param isCircular Whether to clip the artwork as a circle (e.g. for artists).
 */
@Composable
fun MediaCard(
    title: String,
    subtitle: String,
    imageUrl: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 140.dp,
    isCircular: Boolean = false
) {
    val imageShape = if (isCircular) CircleShape else RoundedCornerShape(DesignTokens.CornerRadius.sm)

    Column(
        modifier = modifier
            .width(size)
            .clickable(onClick = onClick),
        horizontalAlignment = if (isCircular) Alignment.CenterHorizontally else Alignment.Start
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(imageShape)
                .background(OpenMusicTheme.colors.surfaceElevated)
                .border(
                    width = 0.5.dp,
                    color = OpenMusicTheme.colors.border,
                    shape = imageShape
                ),
            contentAlignment = Alignment.Center
        ) {
            AsyncImage(
                model = imageUrl,
                contentDescription = title,
                contentScale = if (isCircular) ContentScale.Crop else ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        }

        Spacer(modifier = Modifier.height(DesignTokens.Spacing.sm))

        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.5.sp,
                letterSpacing = (-0.15).sp
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = if (isCircular) TextAlign.Center else TextAlign.Start,
            color = OpenMusicTheme.colors.textPrimary,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(2.dp))

        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 12.sp,
                fontWeight = FontWeight.Normal
            ),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = if (isCircular) TextAlign.Center else TextAlign.Start,
            color = OpenMusicTheme.colors.textSecondary,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
