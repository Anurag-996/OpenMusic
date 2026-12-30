package com.openmusic.app.ui.component

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.openmusic.app.domain.model.Artist
import com.openmusic.app.domain.model.ArtistRef
import com.openmusic.app.domain.model.Song
import com.openmusic.app.ui.theme.OpenMusicTheme
import kotlinx.coroutines.launch

/**
 * Minimal bottom-sheet song menu (long-press on song tiles and rows).
 *
 * Uniform icon rows with 48dp touch targets, no buttons or badges — hierarchy
 * comes from spacing and typography alone. A live equalizer marks the current
 * track, whose Play row becomes Replay.
 *
 * @param song Target song, or `null` to hide the sheet.
 * @param onDismiss Invoked when the sheet is dismissed.
 * @param onPlay Invoked for Play.
 * @param onPlayNext Invoked for Play next.
 * @param onAddToQueue Invoked for Add to queue.
 * @param onArtistClick Invoked with the resolved artist channel ID for Go to artist.
 * @param onAlbumClick Invoked for Go to album.
 * @param onResolveArtist Resolves artist channel ID and portrait image preview.
 * @param onResolveDuration Resolves missing song duration text.
 * @param isPlayingCurrent Whether this song is the currently loaded track.
 * @param isPlaybackActive Whether playback is actively running (equalizer motion).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongMenuSheet(
    song: Song?,
    onDismiss: () -> Unit,
    onPlay: (Song) -> Unit,
    onPlayNext: (Song) -> Unit,
    onAddToQueue: (Song) -> Unit,
    onArtistClick: (artistId: String) -> Unit,
    onAlbumClick: (Song) -> Unit,
    onResolveArtist: (suspend (ArtistRef) -> Artist?)? = null,
    onResolveDuration: (suspend (songId: String) -> String?)? = null,
    isPlayingCurrent: Boolean = false,
    isPlaybackActive: Boolean = true,
    isLiked: Boolean = false,
    onToggleLike: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var pendingSingleArtistLookup by remember { mutableStateOf<ArtistRef?>(null) }

    LaunchedEffect(pendingSingleArtistLookup) {
        val target = pendingSingleArtistLookup ?: return@LaunchedEffect
        val resolvedId = if (target.id.startsWith("UC")) {
            target.id
        } else {
            onResolveArtist?.invoke(target)?.id?.takeIf { it.startsWith("UC") }
        }
        pendingSingleArtistLookup = null
        if (!resolvedId.isNullOrBlank()) {
            onArtistClick(resolvedId)
        }
    }

    if (song == null) return
    val selectableArtists = remember(song.id, song.title, song.artists) {
        resolveSelectableArtists(song)
    }
    var showArtistPicker by remember(song.id) { mutableStateOf(false) }
    val artistPreviews = remember(song.id) { mutableStateMapOf<Int, Artist>() }
    val loadingArtistImages = remember(song.id) {
        mutableStateMapOf<Int, Boolean>().apply {
            selectableArtists.indices.forEach { put(it, true) }
        }
    }
    LaunchedEffect(song.id, selectableArtists) {
        if (selectableArtists.size > 1 && onResolveArtist != null) {
            selectableArtists.forEachIndexed { index, ref ->
                launch {
                    val preview = onResolveArtist.invoke(ref)
                    if (preview != null) artistPreviews[index] = preview
                    loadingArtistImages[index] = false
                }
            }
        }
    }
    var resolvedDuration by remember(song.id) { mutableStateOf(song.durationText) }
    LaunchedEffect(song.id) {
        if (resolvedDuration == null) {
            resolvedDuration = onResolveDuration?.invoke(song.id)
        }
    }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var entered by remember(song.id) { mutableStateOf(false) }
    LaunchedEffect(song.id) { entered = true }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = !showArtistPicker),
        scrimColor = Color.Black.copy(alpha = 0.55f),
        containerColor = OpenMusicTheme.colors.surface,
        contentColor = OpenMusicTheme.colors.textPrimary,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 2.dp)
                    .size(width = 40.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(OpenMusicTheme.colors.borderStrong)
            )
        },
        modifier = modifier
    ) {
        BackHandler(enabled = showArtistPicker) {
            showArtistPicker = false
        }

        AnimatedContent(
            targetState = showArtistPicker,
            transitionSpec = {
                val enter = if (targetState) {
                    slideInHorizontally(tween(240, easing = FastOutSlowInEasing)) { it / 4 } +
                        fadeIn(tween(220))
                } else {
                    slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { -it / 5 } +
                        fadeIn(tween(200))
                }
                val exit = if (targetState) {
                    slideOutHorizontally(tween(160)) { -it / 5 } + fadeOut(tween(140))
                } else {
                    slideOutHorizontally(tween(180)) { it / 4 } + fadeOut(tween(150))
                }
                (enter togetherWith exit).using(
                    SizeTransform(
                        clip = false,
                        sizeAnimationSpec = { _, _ ->
                            spring(
                                dampingRatio = 0.85f,
                                stiffness = Spring.StiffnessMediumLow
                            )
                        }
                    )
                )
            },
            label = "songMenuMorph"
        ) { isArtistStep ->
            if (isArtistStep) {
                ArtistPickerSheetContent(
                    songId = song.id,
                    artists = selectableArtists,
                    previews = artistPreviews,
                    loadingStates = loadingArtistImages,
                    onResolveArtist = onResolveArtist,
                    onSelectArtist = onArtistClick,
                    onDismissSheet = onDismiss
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(bottom = 16.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val artworkShape = RoundedCornerShape(12.dp)
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(artworkShape)
                                .background(OpenMusicTheme.colors.surfaceElevated)
                                .border(0.75.dp, OpenMusicTheme.colors.border, artworkShape),
                            contentAlignment = Alignment.Center
                        ) {
                            AsyncImage(
                                model = song.artworkUrl,
                                contentDescription = song.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            if (isPlayingCurrent) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color.Black.copy(alpha = 0.55f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    AnimatedEqualizerWave(
                                        isAnimating = isPlaybackActive,
                                        barColor = OpenMusicTheme.colors.accentBright
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = song.title,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 16.sp,
                                    letterSpacing = (-0.15).sp
                                ),
                                color = if (isPlayingCurrent) OpenMusicTheme.colors.accentBright
                                else OpenMusicTheme.colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (song.isExplicit) {
                                    ExplicitBadge(size = 13.dp, fontSize = 8.5.sp)
                                    Spacer(modifier = Modifier.width(5.dp))
                                }
                                Text(
                                    text = song.artistNames,
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                                    color = OpenMusicTheme.colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                            }
                            val details = listOfNotNull(
                                song.album?.title?.takeIf { it.isNotBlank() },
                                resolvedDuration
                            )
                            if (details.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = details.joinToString(" • "),
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                                    color = OpenMusicTheme.colors.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Uniform action rows — no buttons, no badges.
                    AnimatedVisibility(
                        visible = entered,
                        enter = fadeIn(tween(180)) + slideInVertically(tween(200)) { it / 3 }
                    ) {
                        SongMenuItem(
                            icon = Icons.Rounded.PlayArrow,
                            label = if (isPlayingCurrent) "Replay" else "Play",
                            onClick = { onPlay(song); onDismiss() }
                        )
                    }
                    SongMenuItemStaggered(
                        visible = entered,
                        index = 0,
                        icon = Icons.Rounded.SkipNext,
                        label = "Play next",
                        onClick = { onPlayNext(song); onDismiss() }
                    )
                    SongMenuItemStaggered(
                        visible = entered,
                        index = 1,
                        icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                        label = "Add to queue",
                        onClick = { onAddToQueue(song); onDismiss() }
                    )
                    if (onToggleLike != null) {
                        SongMenuItemStaggered(
                            visible = entered,
                            index = 2,
                            icon = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            label = if (isLiked) "Remove from Liked Songs" else "Like song",
                            onClick = { onToggleLike(); onDismiss() }
                        )
                    }

                    val downloadManager = (LocalContext.current.applicationContext as? com.openmusic.app.OpenMusicApplication)
                        ?.offlineDownloadManager
                    if (downloadManager != null) {
                        val downloadedIds by downloadManager.downloadedIdsFlow.collectAsState()
                        val progressMap by downloadManager.progressFlow.collectAsState()
                        val isDownloaded = song.id in downloadedIds
                        val activeProgress = progressMap[song.id]
                        val dlIcon = when {
                            activeProgress != null -> Icons.Rounded.Close
                            isDownloaded -> Icons.Rounded.CheckCircle
                            else -> Icons.Rounded.ArrowDownward
                        }
                        val dlLabel = when {
                            activeProgress != null && activeProgress.totalBytes > 0L -> {
                                val pct = (activeProgress.fraction * 100f).toInt().coerceIn(0, 100)
                                "Cancel download ($pct%)"
                            }
                            activeProgress != null -> "Cancel download"
                            isDownloaded -> "Remove download"
                            else -> "Download for offline"
                        }
                        SongMenuItemStaggered(
                            visible = entered,
                            index = 3,
                            icon = dlIcon,
                            label = dlLabel,
                            onClick = {
                                when {
                                    activeProgress != null -> downloadManager.cancelDownload(song.id)
                                    isDownloaded -> downloadManager.removeDownload(song.id)
                                    else -> downloadManager.enqueueDownload(song)
                                }
                                onDismiss()
                            }
                        )
                    }

                    if (selectableArtists.isNotEmpty() || song.album?.id?.startsWith("MPRE") == true) {
                        Spacer(modifier = Modifier.height(4.dp))
                        if (selectableArtists.isNotEmpty()) {
                            SongMenuItemStaggered(
                                visible = entered,
                                index = 2,
                                icon = Icons.Rounded.Person,
                                label = "Go to artist",
                                onClick = {
                                    if (selectableArtists.size == 1) {
                                        val single = selectableArtists.first()
                                        onDismiss()
                                        if (single.id.startsWith("UC")) {
                                            onArtistClick(single.id)
                                        } else {
                                            pendingSingleArtistLookup = single
                                        }
                                    } else {
                                        showArtistPicker = true
                                    }
                                }
                            )
                        }
                        if (song.album?.id?.startsWith("MPRE") == true) {
                            SongMenuItemStaggered(
                                visible = entered,
                                index = 3,
                                icon = Icons.Rounded.Album,
                                label = "Go to album",
                                onClick = { onAlbumClick(song); onDismiss() }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SongMenuItemStaggered(
    visible: Boolean,
    index: Int,
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(200, delayMillis = 60 + index * 45)) +
            slideInVertically(tween(220, delayMillis = 60 + index * 45)) { it / 3 }
    ) {
        SongMenuItem(
            icon = icon,
            label = label,
            onClick = onClick
        )
    }
}

@Composable
private fun SongMenuItem(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = OpenMusicTheme.colors.textPrimary,
            modifier = Modifier.size(23.dp)
        )
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = (-0.1).sp
            ),
            color = OpenMusicTheme.colors.textPrimary,
            modifier = Modifier.weight(1f)
        )
    }
}
