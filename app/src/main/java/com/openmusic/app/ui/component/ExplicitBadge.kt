package com.openmusic.app.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.openmusic.app.ui.theme.OpenMusicTheme

/**
 * Compact Spotify / YouTube Music-style `E` badge shown before the artist
 * subtitle when YouTube Music marks a track with `MUSIC_EXPLICIT_BADGE`.
 */
@Composable
fun ExplicitBadge(
    modifier: Modifier = Modifier,
    size: Dp = 13.dp,
    fontSize: TextUnit = 8.5.sp
) {
    val colors = OpenMusicTheme.colors
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(2.5.dp))
            .background(colors.textSecondary.copy(alpha = 0.85f))
            .semantics { contentDescription = "Explicit" },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "E",
            style = TextStyle(
                color = colors.background,
                fontSize = fontSize,
                fontWeight = FontWeight.ExtraBold,
                lineHeight = fontSize,
                platformStyle = PlatformTextStyle(includeFontPadding = false)
            ),
            maxLines = 1
        )
    }
}
