package com.openmusic.app.ui.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForwardIos
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.openmusic.app.domain.model.MoodGenreItem
import com.openmusic.app.ui.theme.OpenMusicTheme
import com.openmusic.app.ui.theme.DesignTokens

/**
 * Shared minimal mood/genre category chip used on Home and every show-all grid.
 * Quiet obsidian tile, semibold label, faint chevron — one implementation,
 * one look, everywhere.
 *
 * @param item Category data.
 * @param onClick Invoked when tapped.
 * @param modifier Composable modifier.
 * @param height Card height (42dp everywhere for a single consistent size).
 */
@Composable
fun MoodGenreCard(
    item: MoodGenreItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 42.dp
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = OpenMusicTheme.colors.surfaceElevated,
        border = BorderStroke(0.75.dp, OpenMusicTheme.colors.border),
        modifier = modifier.height(height)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    letterSpacing = (-0.1).sp
                ),
                color = OpenMusicTheme.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForwardIos,
                contentDescription = null,
                tint = OpenMusicTheme.colors.textMuted,
                modifier = Modifier.size(10.dp)
            )
        }
    }
}
