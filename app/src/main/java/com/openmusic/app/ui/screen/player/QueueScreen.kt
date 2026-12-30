package com.openmusic.app.ui.screen.player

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import com.openmusic.app.ui.component.ExplicitBadge
import com.openmusic.app.ui.screen.content.DetailTopBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.openmusic.app.domain.model.Song
import com.openmusic.app.ui.theme.DesignTokens
import com.openmusic.app.ui.theme.OpenMusicTheme

/**
 * Full playing-queue destination in the OpenMusic design language: a 52dp
 * slide-over bar, uppercase section labels, and compact queue rows with
 * reorder and remove actions.
 *
 * @param queue Current playback queue.
 * @param queueIndex Index of the active track within [queue].
 * @param currentSong Fallback active track when the queue index is unavailable.
 * @param onSongClick Invoked when a song in the queue is clicked.
 * @param onRemoveIndex Invoked to remove a song at the specified queue index.
 * @param onMoveIndex Invoked to reorder a queue item from one index to another.
 * @param onBackClick Invoked when the back button is tapped.
 * @param modifier Composable modifier.
 */
@Composable
fun QueueScreen(
    queue: List<Song>,
    queueIndex: Int,
    currentSong: Song?,
    onSongClick: (Int) -> Unit,
    onRemoveIndex: (Int) -> Unit,
    onMoveIndex: (Int, Int) -> Unit = { _, _ -> },
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val currentIndex = queueIndex
    val historyTracks = if (currentIndex in 1..queue.lastIndex) {
        queue.subList(0, currentIndex)
    } else {
        emptyList()
    }
    val activeSong = if (currentIndex in queue.indices) queue[currentIndex] else currentSong
    val upNextTracks = if (currentIndex in 0 until queue.lastIndex) {
        queue.subList(currentIndex + 1, queue.size)
    } else {
        emptyList()
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = OpenMusicTheme.colors.background,
        topBar = {
            DetailTopBar(kind = "Playing Queue", onBackClick = onBackClick)
        }
    ) { innerPadding ->
        if (queue.isEmpty() && activeSong == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(OpenMusicTheme.colors.surface),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                            contentDescription = null,
                            tint = OpenMusicTheme.colors.textMuted,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "Queue is empty",
                        style = MaterialTheme.typography.titleLarge,
                        color = OpenMusicTheme.colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Play a song or album to populate the queue.",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                        color = OpenMusicTheme.colors.textSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(
                    start = 12.dp,
                    end = 12.dp,
                    top = 14.dp,
                    bottom = DesignTokens.Layout.dockClearance
                )
            ) {
                if (historyTracks.isNotEmpty()) {
                    item(key = "queue_history_header", contentType = "queue_header") {
                        QueueSectionLabel(text = "History")
                    }
                    itemsIndexed(
                        historyTracks,
                        key = { index, song -> "queue_history_${song.id}_$index" },
                        contentType = { _, _ -> "queue_history_row" }
                    ) { index, song ->
                        QueueTrackRow(
                            song = song,
                            isCurrent = false,
                            onPlay = { onSongClick(index) },
                            onRemove = { onRemoveIndex(index) },
                            onMoveUp = if (index > 0) {
                                { onMoveIndex(index, index - 1) }
                            } else {
                                null
                            },
                            onMoveDown = { onMoveIndex(index, index + 1) }
                        )
                    }
                }

                if (activeSong != null) {
                    item(key = "queue_now_playing_header", contentType = "queue_header") {
                        QueueSectionLabel(
                            text = "Now Playing",
                            accent = true,
                            modifier = Modifier.padding(top = 12.dp)
                        )
                    }
                    item(key = "queue_now_playing", contentType = "queue_now_playing") {
                        QueueTrackRow(
                            song = activeSong,
                            isCurrent = true,
                            onPlay = { onSongClick(currentIndex) },
                            onRemove = { onRemoveIndex(currentIndex) },
                            onMoveUp = if (currentIndex > 0) {
                                { onMoveIndex(currentIndex, currentIndex - 1) }
                            } else {
                                null
                            },
                            onMoveDown = if (currentIndex in 0 until queue.lastIndex) {
                                { onMoveIndex(currentIndex, currentIndex + 1) }
                            } else {
                                null
                            }
                        )
                    }
                }

                item(key = "queue_up_next_header", contentType = "queue_header") {
                    QueueSectionLabel(
                        text = "Up Next",
                        modifier = Modifier.padding(top = 14.dp)
                    )
                }

                if (upNextTracks.isEmpty()) {
                    item(key = "queue_up_next_empty", contentType = "queue_empty") {
                        Text(
                            text = "No upcoming tracks",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                            color = OpenMusicTheme.colors.textMuted,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp)
                        )
                    }
                } else {
                    itemsIndexed(
                        upNextTracks,
                        key = { index, song -> "queue_up_next_${song.id}_$index" },
                        contentType = { _, _ -> "queue_up_next_row" }
                    ) { upNextIndex, song ->
                        val actualIndex = currentIndex + 1 + upNextIndex
                        QueueTrackRow(
                            song = song,
                            isCurrent = false,
                            onPlay = { onSongClick(actualIndex) },
                            onRemove = { onRemoveIndex(actualIndex) },
                            onMoveUp = { onMoveIndex(actualIndex, actualIndex - 1) },
                            onMoveDown = if (actualIndex < queue.lastIndex) {
                                { onMoveIndex(actualIndex, actualIndex + 1) }
                            } else {
                                null
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QueueSectionLabel(
    text: String,
    modifier: Modifier = Modifier,
    accent: Boolean = false
) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall.copy(
            fontWeight = FontWeight.SemiBold,
            fontSize = 10.sp,
            lineHeight = 13.sp,
            letterSpacing = 0.8.sp
        ),
        color = if (accent) OpenMusicTheme.colors.accent else OpenMusicTheme.colors.textMuted,
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 6.dp, end = 6.dp, bottom = 6.dp)
    )
}

@Composable
private fun QueueTrackRow(
    song: Song,
    isCurrent: Boolean,
    onPlay: () -> Unit,
    onRemove: () -> Unit,
    onMoveUp: (() -> Unit)?,
    onMoveDown: (() -> Unit)?
) {
    val colors = OpenMusicTheme.colors
    val shape = RoundedCornerShape(8.dp)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (isCurrent) colors.accentSoft else Color.Transparent)
            .clickable(onClick = onPlay)
            .padding(horizontal = 6.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(colors.surfaceElevated)
                .border(
                    width = 0.75.dp,
                    color = if (isCurrent) colors.accent.copy(alpha = 0.45f) else colors.border,
                    shape = RoundedCornerShape(5.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = colors.textMuted.copy(alpha = 0.5f),
                modifier = Modifier.size(16.dp)
            )
            AsyncImage(
                model = song.artworkUrl,
                contentDescription = song.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        Spacer(modifier = Modifier.width(10.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.title,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = 13.sp,
                    lineHeight = 17.sp
                ),
                color = if (isCurrent) colors.accent else colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(1.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (song.isExplicit) {
                    ExplicitBadge(size = 12.dp, fontSize = 8.sp)
                    Spacer(modifier = Modifier.width(4.dp))
                }
                Text(
                    text = song.artistNames,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 11.5.sp,
                        lineHeight = 15.sp
                    ),
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
            }
        }

        Spacer(modifier = Modifier.width(4.dp))

        QueueActionButton(
            icon = Icons.Rounded.KeyboardArrowUp,
            contentDescription = "Move up",
            enabled = onMoveUp != null,
            onClick = { onMoveUp?.invoke() }
        )
        QueueActionButton(
            icon = Icons.Rounded.KeyboardArrowDown,
            contentDescription = "Move down",
            enabled = onMoveDown != null,
            onClick = { onMoveDown?.invoke() }
        )
        QueueActionButton(
            icon = Icons.Rounded.Close,
            contentDescription = "Remove from queue",
            onClick = onRemove
        )
    }
}

@Composable
private fun QueueActionButton(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(26.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = OpenMusicTheme.colors.textMuted.copy(alpha = if (enabled) 1f else 0.25f),
            modifier = Modifier.size(13.dp)
        )
    }
}
