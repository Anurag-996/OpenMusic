package com.openmusic.app.ui.screen.content

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.openmusic.app.util.resize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.openmusic.app.domain.model.Song
import com.openmusic.app.ui.component.AnimatedEqualizerWave
import com.openmusic.app.ui.component.ExplicitBadge
import com.openmusic.app.ui.theme.OpenMusicTheme

/**
 * 52dp slide-over bar for collection and exploration screens: circular `ArrowBack`
 * button on the left (matching Settings & Artist), centered title, and balanced right spacer.
 */
@Composable
internal fun DetailTopBar(
    kind: String,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = OpenMusicTheme.colors
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.background)
                .statusBarsPadding()
                .height(52.dp)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable(
                        role = Role.Button,
                        onClickLabel = "Back",
                        onClick = onBackClick
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }

            Text(
                text = kind,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp,
                    letterSpacing = (-0.25).sp
                ),
                color = colors.textPrimary,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp)
            )

            Spacer(modifier = Modifier.size(40.dp))
        }
        HorizontalDivider(
            color = colors.divider,
            thickness = 0.75.dp
        )
    }
}

/**
 * Centered 184dp collection hero with artwork, title, metadata and a slot for
 * the Play / Shuffle pills.
 */
@Composable
internal fun DetailHero(
    artworkUrl: String?,
    title: String,
    subtitle: String,
    isRound: Boolean = false,
    content: @Composable () -> Unit
) {
    val shape = if (isRound) CircleShape else RoundedCornerShape(12.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 10.dp, end = 10.dp, top = 20.dp, bottom = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(184.dp)
                .shadow(
                    elevation = 22.dp,
                    shape = shape,
                    ambientColor = Color.Black.copy(alpha = 0.62f),
                    spotColor = Color.Black.copy(alpha = 0.38f)
                )
                .clip(shape)
                .background(OpenMusicTheme.colors.surfaceElevated)
                .border(0.75.dp, OpenMusicTheme.colors.borderStrong, shape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = OpenMusicTheme.colors.textMuted.copy(alpha = 0.55f),
                modifier = Modifier.size(42.dp)
            )
            val heroArtworkUrl = remember(artworkUrl) {
                artworkUrl?.resize(720, 720)
            }
            AsyncImage(
                model = heroArtworkUrl,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = title,
            style = MaterialTheme.typography.headlineLarge.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
                lineHeight = 24.sp,
                letterSpacing = (-0.5).sp
            ),
            color = OpenMusicTheme.colors.textPrimary,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(5.dp))

        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
            color = OpenMusicTheme.colors.textSecondary,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(15.dp))

        content()
    }
}

/** Accent pill used for the primary Play action. */
@Composable
internal fun DetailAccentPill(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(
            containerColor = OpenMusicTheme.colors.accent,
            contentColor = OpenMusicTheme.colors.onAccent
        ),
        shape = RoundedCornerShape(999.dp),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 10.dp),
        elevation = null,
        modifier = Modifier.height(40.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = OpenMusicTheme.colors.onAccent,
            modifier = Modifier.size(15.dp)
        )
        Spacer(modifier = Modifier.width(7.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 13.5.sp
            )
        )
    }
}

/** Quiet surface pill used for secondary collection actions. */
@Composable
internal fun DetailSurfacePill(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        border = androidx.compose.foundation.BorderStroke(0.75.dp, OpenMusicTheme.colors.borderStrong),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = OpenMusicTheme.colors.surface,
            contentColor = OpenMusicTheme.colors.textPrimary
        ),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
        modifier = Modifier.height(40.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = OpenMusicTheme.colors.textPrimary,
            modifier = Modifier.size(14.dp)
        )
        Spacer(modifier = Modifier.width(7.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.5.sp
            )
        )
    }
}

/**
 * Borderless artwork-first track row used by every collection detail.
 * 46dp artwork, 14sp title, 12sp artist line, duration and a quiet menu.
 */
@Composable
internal fun DetailTrackRow(
    song: Song,
    isPlaying: Boolean,
    isPlaybackActive: Boolean = true,
    onClick: () -> Unit,
    onMoreClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = if (onMoreClick != null) 2.dp else 4.dp)
            .clip(RoundedCornerShape(8.dp))
            .combinedClickable(onClick = onClick)
            .padding(
                start = 6.dp,
                end = if (onMoreClick != null) 0.dp else 6.dp,
                top = 5.dp,
                bottom = 5.dp
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(OpenMusicTheme.colors.surfaceElevated)
                .border(
                    width = 0.75.dp,
                    color = if (isPlaying) OpenMusicTheme.colors.accent.copy(alpha = 0.5f)
                    else OpenMusicTheme.colors.border,
                    shape = RoundedCornerShape(6.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = OpenMusicTheme.colors.textMuted.copy(alpha = 0.5f),
                modifier = Modifier.size(18.dp)
            )
            AsyncImage(
                model = song.artworkUrl,
                contentDescription = song.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            if (isPlaying) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center
                ) {
                    AnimatedEqualizerWave(
                        isAnimating = isPlaybackActive,
                        barColor = OpenMusicTheme.colors.accent,
                        modifier = Modifier.height(12.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(11.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.title,
                style = MaterialTheme.typography.titleLarge,
                color = if (isPlaying) OpenMusicTheme.colors.accent
                else OpenMusicTheme.colors.textPrimary,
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
                    style = MaterialTheme.typography.bodySmall,
                    color = OpenMusicTheme.colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
            }
        }

        if (!song.durationText.isNullOrBlank()) {
            Text(
                text = song.durationText,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                color = OpenMusicTheme.colors.textMuted,
                modifier = Modifier.padding(start = 8.dp)
            )
        }

        if (onMoreClick != null) {
            IconButton(
                onClick = onMoreClick,
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "More options for ${song.title}",
                    tint = OpenMusicTheme.colors.controlInactive,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
