package com.openmusic.app.ui.screen.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.openmusic.app.data.lyrics.LyricsProvider
import com.openmusic.app.data.lyrics.LyricsResult
import com.openmusic.app.data.lyrics.findActiveLyricIndex
import com.openmusic.app.data.settings.NowPlayingArtworkStyle
import com.openmusic.app.domain.model.PlaybackStatus
import com.openmusic.app.domain.model.PlayerState
import com.openmusic.app.domain.model.RepeatMode
import com.openmusic.app.domain.model.Song
import com.openmusic.app.ui.component.AnimatedEqualizerWave
import com.openmusic.app.ui.component.slidingTrackMarquee
import com.openmusic.app.ui.component.ExplicitBadge
import com.openmusic.app.ui.theme.OpenMusicTheme
import kotlinx.coroutines.isActive
import kotlin.math.abs

/**
 * The stage centerpiece doubles as a quiet switcher between the vinyl, the
 * lyrics panel, and the up-next queue, matching the OpenMusic design.
 */
private enum class NowPlayingPanel { VINYL, LYRICS, QUEUE }

/**
 * Full-screen playback interface modelled on the OpenMusic design: a compact
 * "playing from" masthead, a 264dp picture disc, an editorial title block, a
 * hairline scrubber, and a quiet transport row with a white play pebble.
 *
 * @param playbackStatus Current active [PlaybackStatus] snapshot.
 * @param onPlayPauseClick Invoked when play/pause toggle is clicked.
 * @param onSkipNextClick Invoked when skip next button is clicked.
 * @param onSkipPreviousClick Invoked when skip previous button is clicked.
 * @param onSeekTo Invoked when the user completes seeking to a position in milliseconds.
 * @param onToggleShuffle Invoked to toggle queue shuffle state.
 * @param onToggleRepeat Invoked to cycle through repeat modes.
 * @param onCollapseClick Invoked to dismiss the full-screen player.
 * @param onLyricsClick Invoked to open the full lyrics screen.
 * @param artworkStyle Whether the centerpiece is the spinning vinyl disc or a
 *   still square album cover.
 * @param lyricsResult Synced or plain lyrics payload for the current track, when available.
 * @param isLyricsLoading Whether lyrics are still being fetched.
 * @param onQueueSongClick Invoked with a queue index to play that track.
 * @param onMoveQueueItem Invoked to reorder the active queue.
 * @param modifier Composable modifier.
 */
@Composable
fun NowPlayingScreen(
    playbackStatus: PlaybackStatus,
    onPlayPauseClick: () -> Unit,
    onSkipNextClick: () -> Unit,
    onSkipPreviousClick: () -> Unit,
    onSeekTo: (Long) -> Unit,
    livePositionMsProvider: (() -> Long)? = null,
    onToggleShuffle: () -> Unit,
    onToggleRepeat: () -> Unit,
    onCollapseClick: () -> Unit,
    onLyricsClick: () -> Unit,
    artworkStyle: NowPlayingArtworkStyle = NowPlayingArtworkStyle.VINYL_DISC,
    artworkGlowEnabled: Boolean = true,
    is45Rpm: Boolean = false,
    spinInertia: Boolean = true,
    artworkScalePercent: Int = 100,
    pauseMotion: Boolean = false,
    showAudioQualityBadges: Boolean = true,
    largeTouchControls: Boolean = false,
    onToggleRpm: () -> Unit = {},
    lyricsResult: LyricsResult? = null,
    isLyricsLoading: Boolean = false,
    lyricsKeepScreenAwake: Boolean = true,
    lyricsFontPercent: Int = 100,
    lyricsProvider: LyricsProvider = LyricsProvider.LRCLIB,
    onSelectLyricsProvider: (LyricsProvider) -> Unit = {},
    onQueueSongClick: (Int) -> Unit = {},
    onMoveQueueItem: (Int, Int) -> Unit = { _, _ -> },
    onMenuClick: () -> Unit = {},
    isLiked: Boolean = false,
    onToggleLike: () -> Unit = {},
    dragHandleModifier: Modifier = Modifier,
    modifier: Modifier = Modifier
) {
    val song = playbackStatus.currentSong
    val colors = OpenMusicTheme.colors

    var panel by remember { mutableStateOf(NowPlayingPanel.VINYL) }

    // Scrubber state management
    var isDraggingSlider by remember { mutableStateOf(false) }
    var sliderPositionMs by remember { mutableFloatStateOf(0f) }
    val smoothPositionMs = remember { mutableFloatStateOf(0f) }
    val latestReportedPositionMs = rememberUpdatedState(playbackStatus.currentPositionMs)
    val latestPositionProvider = rememberUpdatedState(livePositionMsProvider)

    LaunchedEffect(song?.id) {
        val pos = (latestPositionProvider.value?.invoke() ?: playbackStatus.currentPositionMs).toFloat()
        sliderPositionMs = pos
        smoothPositionMs.floatValue = pos
    }

    LaunchedEffect(playbackStatus.currentPositionMs) {
        if (!isDraggingSlider) {
            sliderPositionMs = playbackStatus.currentPositionMs.toFloat()
        }
    }

    val totalDurationMs = playbackStatus.totalDurationMs.coerceAtLeast(1L)

    // Suspend the disc and frame-interpolated scrubber while backgrounded.
    val lifecycleOwner = LocalLifecycleOwner.current
    var isScreenResumed by remember { mutableStateOf(true) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            isScreenResumed = event.targetState.isAtLeast(Lifecycle.State.RESUMED)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // 60/120 Hz draw/layout-phase clock reading ExoPlayer's live audio position
    // directly on the main thread when available (zero 250–500 ms polling lag).
    val canInterpolateProgress = playbackStatus.isPlaying &&
        playbackStatus.playerState != PlayerState.BUFFERING &&
        !isDraggingSlider &&
        isScreenResumed
    LaunchedEffect(playbackStatus.currentPositionMs, canInterpolateProgress, isDraggingSlider) {
        if (!canInterpolateProgress && !isDraggingSlider) {
            smoothPositionMs.floatValue = (latestPositionProvider.value?.invoke() ?: playbackStatus.currentPositionMs)
                .toFloat()
                .coerceIn(0f, totalDurationMs.toFloat())
        }
    }
    LaunchedEffect(song?.id, canInterpolateProgress, totalDurationMs, isDraggingSlider) {
        if (isDraggingSlider) {
            smoothPositionMs.floatValue = sliderPositionMs
            return@LaunchedEffect
        }
        var anchorPosMs = latestPositionProvider.value?.invoke() ?: latestReportedPositionMs.value
        var anchorNanos = System.nanoTime()
        smoothPositionMs.floatValue = anchorPosMs.toFloat().coerceIn(0f, totalDurationMs.toFloat())

        if (!canInterpolateProgress) return@LaunchedEffect

        while (isActive) {
            withFrameNanos { frameNanos ->
                val liveProvider = latestPositionProvider.value
                val displayMs = if (liveProvider != null) {
                    liveProvider.invoke().coerceIn(0L, totalDurationMs)
                } else {
                    val latestPosMs = latestReportedPositionMs.value
                    val predictedMs = anchorPosMs + ((frameNanos - anchorNanos) / 1_000_000L).coerceAtLeast(0L)
                    if (abs(latestPosMs - predictedMs) > 450L || latestPosMs > predictedMs) {
                        anchorPosMs = latestPosMs
                        anchorNanos = frameNanos
                    }
                    (anchorPosMs + ((frameNanos - anchorNanos) / 1_000_000L).coerceAtLeast(0L))
                        .coerceIn(0L, totalDurationMs)
                }
                smoothPositionMs.floatValue = displayMs.toFloat()
            }
        }
    }

    // Continuous rotation, persisted across backstack navigation. Held as a
    // state object so per-frame writes only invalidate the disc's GPU layer.
    val vinylRotation = rememberSaveable { mutableFloatStateOf(0f) }
    val angularVelocity = remember { mutableFloatStateOf(0f) }

    LaunchedEffect(playbackStatus.isPlaying, isScreenResumed, artworkStyle, is45Rpm, spinInertia, pauseMotion) {
        if (artworkStyle != NowPlayingArtworkStyle.VINYL_DISC || !isScreenResumed || pauseMotion) {
            angularVelocity.floatValue = 0f
            return@LaunchedEffect
        }
        val targetDegPerSec = if (playbackStatus.isPlaying) {
            if (is45Rpm) 40.5f else 30f
        } else {
            0f
        }
        if (!spinInertia) {
            angularVelocity.floatValue = targetDegPerSec
        }
        var lastFrameTimeNanos = withFrameNanos { it }
        while (isActive) {
            withFrameNanos { currentFrameTimeNanos ->
                val dt = ((currentFrameTimeNanos - lastFrameTimeNanos) / 1_000_000_000f).coerceIn(0f, 0.1f)
                lastFrameTimeNanos = currentFrameTimeNanos
                if (spinInertia) {
                    val accelRate = if (playbackStatus.isPlaying) 3.2f else 2.6f
                    val step = (targetDegPerSec - angularVelocity.floatValue) * (dt * accelRate).coerceAtMost(1f)
                    angularVelocity.floatValue += step
                }
                if (angularVelocity.floatValue > 0.25f) {
                    vinylRotation.floatValue = (vinylRotation.floatValue + dt * angularVelocity.floatValue) % 360f
                }
            }
            if (!playbackStatus.isPlaying && angularVelocity.floatValue <= 0.25f) {
                angularVelocity.floatValue = 0f
                break
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        // Barely-there accent bloom behind the disc, like the prototype tint.
        if (artworkGlowEnabled) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(420.dp)
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                colors.accent.copy(alpha = 0.12f),
                                Color.Transparent
                            )
                        )
                    )
            )
        }

        if (song == null) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No track playing",
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.textSecondary
                )
            }
            return@Box
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            NowPlayingMasthead(
                source = resolveNowPlayingSource(
                    playbackSource = playbackStatus.playbackSource,
                    albumTitle = song.album?.title
                ),
                onCollapseClick = onCollapseClick,
                onMenuClick = onMenuClick,
                modifier = dragHandleModifier
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(bottom = 36.dp)
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val stageWidth = maxWidth
                    val stageHeight = maxHeight
                    val baseSize = minOf(stageWidth, stageHeight, 330.dp)
                    val scale = (artworkScalePercent / 100f).coerceIn(0.85f, 1.15f)
                    val recordSize = (baseSize * scale)
                        .coerceIn(180.dp, minOf(stageWidth, stageHeight))
                    val panelHeight = minOf(stageHeight, 332.dp).coerceAtLeast(180.dp)

                    val smoothEnterEasing = remember { CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }
                    val smoothExitEasing = remember { CubicBezierEasing(0.4f, 0f, 1f, 1f) }

                    AnimatedContent(
                        targetState = panel,
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                        transitionSpec = {
                            when {
                                // Disc / Artwork -> Queue or Lyrics: unified rise-in + disc recede
                                initialState == NowPlayingPanel.VINYL && targetState != NowPlayingPanel.VINYL -> {
                                    (fadeIn(tween(260, easing = smoothEnterEasing)) +
                                        slideInVertically(tween(340, easing = smoothEnterEasing)) {
                                            (it * 0.07f).roundToInt()
                                        } +
                                        scaleIn(
                                            initialScale = 0.93f,
                                            animationSpec = tween(340, easing = smoothEnterEasing)
                                        )) togetherWith (
                                        fadeOut(tween(200, easing = FastOutSlowInEasing)) +
                                            scaleOut(
                                                targetScale = 0.90f,
                                                animationSpec = tween(260, easing = smoothExitEasing)
                                            )
                                        )
                                }
                                // Queue or Lyrics -> Disc / Artwork: exact mirror sink-down + disc bloom
                                initialState != NowPlayingPanel.VINYL && targetState == NowPlayingPanel.VINYL -> {
                                    (fadeIn(tween(260, easing = smoothEnterEasing)) +
                                        scaleIn(
                                            initialScale = 0.90f,
                                            animationSpec = tween(340, easing = smoothEnterEasing)
                                        )) togetherWith (
                                        fadeOut(tween(200, easing = FastOutSlowInEasing)) +
                                            slideOutVertically(tween(260, easing = smoothExitEasing)) {
                                                (it * 0.07f).roundToInt()
                                            } +
                                            scaleOut(
                                                targetScale = 0.93f,
                                                animationSpec = tween(260, easing = smoothExitEasing)
                                            )
                                        )
                                }
                                // Direct switch between Queue and Lyrics
                                else -> {
                                    val toQueue = targetState == NowPlayingPanel.QUEUE
                                    val enterOffset: (Int) -> Int = { if (toQueue) (it * 0.06f).roundToInt() else -(it * 0.06f).roundToInt() }
                                    val exitOffset: (Int) -> Int = { if (toQueue) -(it * 0.06f).roundToInt() else (it * 0.06f).roundToInt() }
                                    (fadeIn(tween(240, easing = smoothEnterEasing)) +
                                        slideInHorizontally(tween(300, easing = smoothEnterEasing), enterOffset)) togetherWith
                                        (fadeOut(tween(180, easing = FastOutSlowInEasing)) +
                                            slideOutHorizontally(tween(240, easing = smoothExitEasing), exitOffset))
                                }
                            }.using(SizeTransform(clip = false))
                        },
                        label = "NowPlayingStage"
                    ) { activePanel ->
                        when (activePanel) {
                            NowPlayingPanel.VINYL -> {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Crossfade(
                                        targetState = artworkStyle,
                                        animationSpec = tween(240),
                                        label = "NowPlayingArtworkStyle"
                                    ) { style ->
                                        when (style) {
                                            NowPlayingArtworkStyle.VINYL_DISC -> VinylRecordView(
                                                artworkUrl = song.artworkUrl,
                                                songTitle = song.title,
                                                rotation = vinylRotation,
                                                size = recordSize,
                                                is45Rpm = is45Rpm
                                            )

                                            NowPlayingArtworkStyle.ALBUM_ART -> AlbumArtworkView(
                                                artworkUrl = song.artworkUrl,
                                                songTitle = song.title,
                                                size = recordSize
                                            )
                                        }
                                    }
                                }
                            }

                            NowPlayingPanel.LYRICS -> LyricsPanel(
                                lyricsResult = lyricsResult,
                                positionMsState = smoothPositionMs,
                                isLoading = isLyricsLoading,
                                keepScreenAwake = lyricsKeepScreenAwake,
                                fontPercent = lyricsFontPercent,
                                preferredProvider = lyricsProvider,
                                onSelectProvider = onSelectLyricsProvider,
                                onSeekTo = { targetMs ->
                                    smoothPositionMs.floatValue = targetMs.toFloat()
                                    sliderPositionMs = targetMs.toFloat()
                                    onSeekTo(targetMs)
                                },
                                onOpenFullClick = onLyricsClick,
                                onDoneClick = { panel = NowPlayingPanel.VINYL },
                                height = panelHeight,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )

                            NowPlayingPanel.QUEUE -> QueuePanel(
                                queue = playbackStatus.queue,
                                queueIndex = playbackStatus.queueIndex,
                                isPlaybackActive = playbackStatus.isPlaying,
                                onSongClick = onQueueSongClick,
                                onMoveItem = onMoveQueueItem,
                                onDoneClick = { panel = NowPlayingPanel.VINYL },
                                height = panelHeight,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp)
                ) {
                    // 1. Track Info Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 18.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 12.dp)
                        ) {
                            Text(
                                text = song.title,
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 20.sp,
                                    lineHeight = 23.6.sp,
                                    letterSpacing = (-0.56).sp
                                ),
                                maxLines = 1,
                                color = colors.textPrimary,
                                modifier = Modifier.slidingTrackMarquee()
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                if (song.isExplicit) {
                                    ExplicitBadge(size = 14.dp, fontSize = 9.sp)
                                    Spacer(modifier = Modifier.width(6.dp))
                                }
                                Text(
                                    text = song.artistNames,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontSize = 14.sp,
                                        letterSpacing = (-0.1).sp
                                    ),
                                    maxLines = 1,
                                    color = colors.textSecondary,
                                    modifier = Modifier
                                        .weight(1f, fill = false)
                                        .slidingTrackMarquee()
                                )
                                val qualityBadge = playbackStatus.streamQualityBadge
                                if (showAudioQualityBadges && !qualityBadge.isNullOrBlank()) {
                                    val isOfflineBadge = qualityBadge.equals("OFFLINE", ignoreCase = true)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(colors.accent.copy(alpha = 0.14f))
                                            .border(
                                                0.5.dp,
                                                colors.accent.copy(alpha = 0.4f),
                                                RoundedCornerShape(4.dp)
                                            )
                                            .padding(horizontal = 5.dp, vertical = 1.5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        if (isOfflineBadge) {
                                            Icon(
                                                imageVector = Icons.Rounded.CheckCircle,
                                                contentDescription = "Downloaded",
                                                tint = colors.accent,
                                                modifier = Modifier.size(10.dp)
                                            )
                                        }
                                        Text(
                                            text = if (isOfflineBadge) "Offline" else qualityBadge,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                letterSpacing = 0.3.sp
                                            ),
                                            color = colors.accent,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }

                        val haptics = LocalHapticFeedback.current
                        val likeScale by animateFloatAsState(
                            targetValue = if (isLiked) 1.16f else 1f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMedium
                            ),
                            label = "NowPlayingLikeScale"
                        )
                        IconButton(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleLike()
                            },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = if (isLiked) Icons.Rounded.Favorite
                                else Icons.Rounded.FavoriteBorder,
                                contentDescription = if (isLiked) "Remove from Liked Songs" else "Favorite",
                                tint = if (isLiked) colors.accent else Color(0xFF63636D),
                                modifier = Modifier
                                    .size(23.dp)
                                    .scale(likeScale)
                            )
                        }
                    }

                    // 2. Precision Scrubber (Elapsed + Remaining)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 18.dp)
                    ) {
                        NowPlayingProgressBar(
                            positionMs = smoothPositionMs,
                            totalDurationMs = totalDurationMs,
                            accentColor = colors.accent,
                            onValueChange = {
                                isDraggingSlider = true
                                sliderPositionMs = it
                                smoothPositionMs.floatValue = it
                            },
                            onValueChangeFinished = {
                                isDraggingSlider = false
                                smoothPositionMs.floatValue = sliderPositionMs
                                onSeekTo(sliderPositionMs.toLong())
                            }
                        )

                        val elapsedMs = sliderPositionMs.toLong().coerceAtLeast(0L)
                        val remainingMs = (totalDurationMs - elapsedMs).coerceAtLeast(0L)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = formatTime(elapsedMs),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Normal,
                                    fontSize = 11.sp,
                                    letterSpacing = 0.2.sp
                                ),
                                color = colors.textSecondary
                            )
                            Text(
                                text = "-${formatTime(remainingMs)}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Normal,
                                    fontSize = 11.sp,
                                    letterSpacing = 0.2.sp
                                ),
                                color = colors.textSecondary
                            )
                        }
                    }

                    // 3. Main Transport Row (64dp Play Pebble)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 22.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TransportIcon(
                            icon = Icons.Rounded.Shuffle,
                            contentDescription = "Shuffle",
                            iconSize = 19.dp,
                            active = playbackStatus.shuffleEnabled,
                            onClick = onToggleShuffle
                        )

                        val skipBtnSize = if (largeTouchControls) 56.dp else 44.dp
                        val skipIconSize = if (largeTouchControls) 32.dp else 25.dp
                        val playPebbleSize = if (largeTouchControls) 76.dp else 64.dp
                        val playIconSize = if (largeTouchControls) 34.dp else 28.dp

                        TransportIcon(
                            icon = Icons.Rounded.SkipPrevious,
                            contentDescription = "Previous",
                            iconSize = skipIconSize,
                            buttonSize = skipBtnSize,
                            tint = colors.textPrimary,
                            onClick = onSkipPreviousClick
                        )

                        Box(
                            modifier = Modifier
                                .size(playPebbleSize)
                                .shadow(
                                    elevation = 12.dp,
                                    shape = CircleShape,
                                    ambientColor = Color.Black.copy(alpha = 0.45f),
                                    spotColor = Color.Black.copy(alpha = 0.55f)
                                )
                                .clip(CircleShape)
                                .background(Color(0xFFF5F5F7))
                                .clickable(onClick = onPlayPauseClick),
                            contentAlignment = Alignment.Center
                        ) {
                            AnimatedContent(
                                targetState = playbackStatus.isPlaying,
                                transitionSpec = {
                                    fadeIn(tween(160)) togetherWith fadeOut(tween(160))
                                },
                                label = "NowPlayingPlayPauseAnim"
                            ) { isPlaying ->
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (isPlaying) "Pause" else "Play",
                                    tint = Color(0xFF09090B),
                                    modifier = Modifier.size(playIconSize)
                                )
                            }
                        }

                        TransportIcon(
                            icon = Icons.Rounded.SkipNext,
                            contentDescription = "Next",
                            iconSize = skipIconSize,
                            buttonSize = skipBtnSize,
                            tint = colors.textPrimary,
                            onClick = onSkipNextClick
                        )

                        RepeatTransportButton(
                            repeatMode = playbackStatus.repeatMode,
                            onClick = onToggleRepeat
                        )
                    }

                    // 4. Minimal Bottom Utility Strip (Icon-only Lyrics & Queue + RPM Pill)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        UtilityIconButton(
                            icon = Icons.Rounded.Lyrics,
                            contentDescription = "Lyrics",
                            active = panel == NowPlayingPanel.LYRICS,
                            onClick = {
                                panel = if (panel == NowPlayingPanel.LYRICS) {
                                    NowPlayingPanel.VINYL
                                } else {
                                    NowPlayingPanel.LYRICS
                                }
                            }
                        )

                        RpmQualityPill(
                            text = if (is45Rpm) "Opus · 45 RPM" else "Opus · 33⅓ RPM",
                            onClick = onToggleRpm
                        )

                        UtilityIconButton(
                            icon = Icons.AutoMirrored.Rounded.QueueMusic,
                            contentDescription = "Up Next Queue",
                            active = panel == NowPlayingPanel.QUEUE,
                            onClick = {
                                panel = if (panel == NowPlayingPanel.QUEUE) {
                                    NowPlayingPanel.VINYL
                                } else {
                                    NowPlayingPanel.QUEUE
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

internal fun resolveNowPlayingSource(
    playbackSource: String?,
    albumTitle: String?
): String? =
    playbackSource?.trim()?.takeIf { it.isNotEmpty() }
        ?: albumTitle?.trim()?.takeIf { it.isNotEmpty() }

@Composable
private fun NowPlayingMasthead(
    source: String?,
    onCollapseClick: () -> Unit,
    onMenuClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = OpenMusicTheme.colors

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
            .height(48.dp)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .clickable(onClick = onCollapseClick),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = "Collapse",
                tint = colors.textSecondary,
                modifier = Modifier.size(22.dp)
            )
        }

        Row(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (source.isNullOrBlank()) {
                Text(
                    text = "NOW PLAYING",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 10.5.sp,
                        letterSpacing = 0.84.sp
                    ),
                    color = colors.textMuted,
                    maxLines = 1
                )
            } else {
                Text(
                    text = "PLAYING FROM · ",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 10.5.sp,
                        letterSpacing = 0.84.sp
                    ),
                    color = colors.textMuted,
                    maxLines = 1
                )
                Text(
                    text = source.uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 10.5.sp,
                        letterSpacing = 0.42.sp
                    ),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .clickable(onClick = onMenuClick),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.MoreHoriz,
                contentDescription = "More options",
                tint = colors.textSecondary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun TransportIcon(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    active: Boolean = false,
    tint: Color = OpenMusicTheme.colors.textSecondary,
    iconSize: Dp = 19.dp,
    buttonSize: Dp = 34.dp
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(buttonSize)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (active) OpenMusicTheme.colors.accent else tint,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
private fun RepeatTransportButton(
    repeatMode: RepeatMode,
    onClick: () -> Unit
) {
    val colors = OpenMusicTheme.colors
    val active = repeatMode != RepeatMode.OFF

    Box(
        modifier = Modifier.size(34.dp),
        contentAlignment = Alignment.Center
    ) {
        IconButton(
            onClick = onClick,
            modifier = Modifier.size(34.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Repeat,
                contentDescription = "Repeat",
                tint = if (active) colors.accent else colors.textSecondary,
                modifier = Modifier.size(19.dp)
            )
        }
        if (repeatMode == RepeatMode.ONE) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 3.dp, end = 3.dp)
                    .size(13.dp)
                    .clip(CircleShape)
                    .background(colors.accent),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "1",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 8.5.sp,
                        lineHeight = 9.sp
                    ),
                    color = colors.onAccent
                )
            }
        }
    }
}

@Composable
private fun UtilityIconButton(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    onClick: () -> Unit
) {
    val colors = OpenMusicTheme.colors
    Box(
        modifier = Modifier
            .width(38.dp)
            .height(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (active) colors.accent else colors.textSecondary,
            modifier = Modifier.size(19.dp)
        )
    }
}

@Composable
private fun RpmQualityPill(
    text: String,
    onClick: () -> Unit
) {
    val colors = OpenMusicTheme.colors
    val shape = RoundedCornerShape(999.dp)

    Row(
        modifier = Modifier
            .clip(shape)
            .background(colors.surface)
            .border(1.dp, colors.border, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 6.5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.5.dp)
                .clip(CircleShape)
                .background(colors.accent)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Medium,
                fontSize = 11.sp,
                letterSpacing = 0.sp,
                platformStyle = PlatformTextStyle(includeFontPadding = false)
            ),
            color = colors.textSecondary
        )
    }
}

@Composable
private fun NowPlayingProgressBar(
    positionMs: FloatState,
    totalDurationMs: Long,
    accentColor: Color,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val safeDuration = totalDurationMs.coerceAtLeast(1L).toFloat()
    val density = LocalDensity.current
    val thumbSize = 14.dp
    val thumbSizePx = with(density) { thumbSize.toPx() }
    val trackHeightPx = with(density) { 4.dp.toPx() }
    var barWidthPx by remember { mutableIntStateOf(0) }

    val latestDuration by rememberUpdatedState(safeDuration)
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    val latestOnValueChangeFinished by rememberUpdatedState(onValueChangeFinished)

    fun msForOffset(xPx: Float): Float {
        if (barWidthPx <= 0) return 0f
        val usableWidth = (barWidthPx - thumbSizePx).coerceAtLeast(1f)
        val ratio = ((xPx - thumbSizePx / 2f) / usableWidth).coerceIn(0f, 1f)
        return ratio * latestDuration
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(32.dp)
            .semantics { contentDescription = "Playback position" }
            .onSizeChanged { barWidthPx = it.width }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    latestOnValueChange(msForOffset(offset.x))
                    latestOnValueChangeFinished()
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset -> latestOnValueChange(msForOffset(offset.x)) },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        latestOnValueChange(msForOffset(change.position.x))
                    },
                    onDragEnd = { latestOnValueChangeFinished() },
                    onDragCancel = { latestOnValueChangeFinished() }
                )
            },
        contentAlignment = Alignment.CenterStart
    ) {
        // Draw both inactive and active track in the draw phase reading positionMs
        // so every 60/120 Hz frame glides with zero recomposition and exact thumb lockstep.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val ratio = (positionMs.floatValue / safeDuration).coerceIn(0f, 1f)
                    val top = (size.height - trackHeightPx) / 2f
                    val radius = CornerRadius(trackHeightPx / 2f, trackHeightPx / 2f)
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.15f),
                        topLeft = Offset(0f, top),
                        size = Size(size.width, trackHeightPx),
                        cornerRadius = radius
                    )
                    val usableWidth = (size.width - thumbSizePx).coerceAtLeast(0f)
                    val fillWidth = (thumbSizePx / 2f + usableWidth * ratio).coerceIn(0f, size.width)
                    if (fillWidth > 0f) {
                        drawRoundRect(
                            color = accentColor,
                            topLeft = Offset(0f, top),
                            size = Size(fillWidth, trackHeightPx),
                            cornerRadius = radius
                        )
                    }
                }
        )

        Box(
            modifier = Modifier
                .offset {
                    val ratio = (positionMs.floatValue / safeDuration).coerceIn(0f, 1f)
                    val usableWidth = (barWidthPx - thumbSizePx).coerceAtLeast(0f)
                    IntOffset((usableWidth * ratio).roundToInt(), 0)
                }
                .size(thumbSize)
                .shadow(
                    elevation = 4.dp,
                    shape = CircleShape,
                    ambientColor = Color.Black.copy(alpha = 0.55f),
                    spotColor = Color.Black.copy(alpha = 0.55f)
                )
                .clip(CircleShape)
                .background(Color.White)
        )
    }
}

@Composable
private fun LyricsPanel(
    lyricsResult: LyricsResult?,
    positionMsState: FloatState,
    isLoading: Boolean,
    keepScreenAwake: Boolean,
    fontPercent: Int,
    preferredProvider: LyricsProvider,
    onSelectProvider: (LyricsProvider) -> Unit,
    onSeekTo: (Long) -> Unit,
    onOpenFullClick: () -> Unit,
    onDoneClick: () -> Unit,
    height: Dp,
    modifier: Modifier = Modifier
) {
    val colors = OpenMusicTheme.colors
    val view = LocalView.current
    DisposableEffect(keepScreenAwake, view) {
        val prev = view.keepScreenOn
        if (keepScreenAwake) {
            view.keepScreenOn = true
        }
        onDispose { view.keepScreenOn = prev }
    }
    val fontScale = (fontPercent / 100f).coerceIn(0.8f, 1.2f)
    val shape = RoundedCornerShape(18.dp)
    var showProviderMenu by remember { mutableStateOf(false) }
    val statusLabel = when {
        lyricsResult?.isInstrumental == true -> "INSTRUMENTAL"
        lyricsResult?.isSynced == true -> "SYNCED"
        else -> "LYRICS"
    }
    val activeProviderLabel = if (lyricsResult != null && lyricsResult.hasContent && !isLoading) {
        lyricsResult.providerLabel
    } else {
        preferredProvider.title
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(shape)
            .background(colors.surface)
            .border(1.dp, colors.border, shape)
            .padding(horizontal = 14.dp, vertical = 16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 10.sp,
                        letterSpacing = 0.8.sp
                    ),
                    color = colors.textMuted,
                    maxLines = 1
                )
                Spacer(modifier = Modifier.width(6.dp))
                Box {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(colors.surfaceElevated)
                            .border(0.75.dp, colors.border, RoundedCornerShape(999.dp))
                            .clickable { showProviderMenu = true }
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = activeProviderLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 10.5.sp,
                                letterSpacing = 0.2.sp
                            ),
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Change lyrics provider",
                            tint = colors.textMuted,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = showProviderMenu,
                        onDismissRequest = { showProviderMenu = false },
                        containerColor = colors.surfaceElevated,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.width(150.dp)
                    ) {
                        LyricsProvider.entries.forEach { provider ->
                            val isSelected = provider == preferredProvider
                            DropdownMenuItem(
                                modifier = Modifier.height(38.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                text = {
                                    Text(
                                        text = provider.title,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                            fontSize = 12.5.sp
                                        ),
                                        color = if (isSelected) colors.accent else colors.textPrimary,
                                        maxLines = 1
                                    )
                                },
                                trailingIcon = if (isSelected) {
                                    {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = colors.accent,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                } else null,
                                onClick = {
                                    showProviderMenu = false
                                    if (!isSelected) {
                                        onSelectProvider(provider)
                                    }
                                }
                            )
                        }
                    }
                }
            }
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onOpenFullClick),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.OpenInFull,
                    contentDescription = "Open full lyrics",
                    tint = colors.textMuted,
                    modifier = Modifier.size(14.dp)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Done",
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium
                ),
                color = colors.accent,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onDoneClick)
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        when {
            isLoading -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        color = colors.accent,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            lyricsResult == null || !lyricsResult.hasContent -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Lyrics are not available for this track.",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                        color = colors.textMuted,
                        textAlign = TextAlign.Center
                    )
                }
            }

            lyricsResult.isInstrumental -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Instrumental track",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "No vocals to display.",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                        color = colors.textMuted
                    )
                }
            }

            lyricsResult.isSynced -> {
                val syncedLines = lyricsResult.syncedLines
                // Recompute on every frame via derivedStateOf so line changes trigger
                // recomposition only on the exact boundary crossing (zero polling lag).
                val activeIndex by remember(syncedLines, positionMsState) {
                    derivedStateOf {
                        findActiveLyricIndex(syncedLines, positionMsState.floatValue.toLong())
                    }
                }
                val listState = rememberLazyListState()
                var hasAlignedOnce by remember(syncedLines) { mutableStateOf(false) }

                LaunchedEffect(activeIndex, syncedLines) {
                    if (activeIndex >= 0 && !listState.isScrollInProgress) {
                        val target = (activeIndex - 1).coerceAtLeast(0)
                        val distance = abs(target - listState.firstVisibleItemIndex)
                        if (!hasAlignedOnce || distance > 6) {
                            listState.scrollToItem(target)
                            hasAlignedOnce = true
                        } else {
                            listState.animateScrollToItem(target)
                        }
                    }
                }

                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    itemsIndexed(
                        items = syncedLines,
                        key = { index, line -> "sync_${index}_${line.timeMs}" }
                    ) { index, line ->
                        val isActive = index == activeIndex
                        val isPast = activeIndex >= 0 && index < activeIndex
                        val targetColor = when {
                            isActive -> colors.accent
                            isPast -> colors.textSecondary.copy(alpha = 0.45f)
                            else -> colors.textSecondary.copy(alpha = 0.72f)
                        }
                        val lineColor by animateColorAsState(
                            targetValue = targetColor,
                            animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing),
                            label = "SyncedLyricColor"
                        )
                        Text(
                            text = line.text,
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                                fontSize = (if (isActive) 19.5f else 16f).times(fontScale).sp,
                                lineHeight = (if (isActive) 26.5f else 23f).times(fontScale).sp,
                                letterSpacing = if (isActive) (-0.4).sp else (-0.3).sp
                            ),
                            color = lineColor,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onSeekTo(line.timeMs) }
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            else -> {
                val lines = remember(lyricsResult.plainLyrics) {
                    lyricsResult.plainLyrics.orEmpty()
                        .split("\n")
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(
                        items = lines,
                        key = { index, _ -> "lyric_$index" }
                    ) { _, line ->
                        Text(
                            text = line,
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = (16.5f * fontScale).sp,
                                lineHeight = (24f * fontScale).sp,
                                letterSpacing = (-0.3).sp
                            ),
                            color = colors.textSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QueuePanel(
    queue: List<Song>,
    queueIndex: Int,
    isPlaybackActive: Boolean,
    onSongClick: (Int) -> Unit,
    onMoveItem: (Int, Int) -> Unit,
    onDoneClick: () -> Unit,
    height: Dp,
    modifier: Modifier = Modifier
) {
    val colors = OpenMusicTheme.colors
    val shape = RoundedCornerShape(18.dp)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(shape)
            .background(colors.surface)
            .border(1.dp, colors.border, shape)
            .padding(horizontal = 10.dp, vertical = 16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "UP NEXT QUEUE",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 10.sp,
                    letterSpacing = 0.8.sp
                ),
                color = colors.textMuted,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "Done",
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium
                ),
                color = colors.accent,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onDoneClick)
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (queue.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "The queue is empty.",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                    color = colors.textMuted
                )
            }
        } else {
            // Show only NOW PLAYING + NEXT UP (Spotify style) while keeping played
            // songs inside PlaybackManager for Previous navigation.
            val visibleStart = queueIndex.coerceIn(0, queue.lastIndex)
            val visibleQueue = remember(queue, visibleStart) {
                queue.subList(visibleStart, queue.size)
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                itemsIndexed(
                    items = visibleQueue,
                    key = { offset, song -> "np_queue_${song.id}_${visibleStart + offset}" },
                    contentType = { _, _ -> "queue_song" }
                ) { offset, song ->
                    val index = visibleStart + offset
                    val isCurrent = index == queueIndex
                    if (isCurrent) {
                        Text(
                            text = "NOW PLAYING",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 9.5.sp,
                                letterSpacing = 0.8.sp
                            ),
                            color = colors.textMuted,
                            modifier = Modifier.padding(bottom = 5.dp)
                        )
                    } else if (index == queueIndex + 1 || (queueIndex < 0 && offset == 0)) {
                        Text(
                            text = "NEXT UP",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 9.5.sp,
                                letterSpacing = 0.8.sp
                            ),
                            color = colors.textMuted,
                            modifier = Modifier.padding(top = if (offset > 0) 8.dp else 0.dp, bottom = 5.dp)
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isCurrent) Color.White.copy(alpha = 0.035f) else Color.Transparent)
                            .clickable { onSongClick(index) }
                            .padding(horizontal = 6.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(colors.surfaceElevated)
                                .border(0.75.dp, colors.border, RoundedCornerShape(6.dp)),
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
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = song.title,
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontSize = 13.sp,
                                        lineHeight = 17.sp
                                    ),
                                    color = if (isCurrent) colors.accent else colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (isCurrent) {
                                    AnimatedEqualizerWave(
                                        isAnimating = isPlaybackActive,
                                        barColor = colors.accent,
                                        modifier = Modifier.height(11.dp)
                                    )
                                }
                            }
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

                        if (!song.durationText.isNullOrBlank()) {
                            Text(
                                text = song.durationText,
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                color = colors.textMuted,
                                modifier = Modifier.padding(start = 6.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(4.dp))

                        Column {
                            QueueMoveButton(
                                icon = Icons.Rounded.KeyboardArrowUp,
                                contentDescription = "Move up",
                                enabled = !isCurrent && index > visibleStart + 1,
                                onClick = { onMoveItem(index, index - 1) }
                            )
                            QueueMoveButton(
                                icon = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "Move down",
                                enabled = !isCurrent && index < queue.lastIndex,
                                onClick = { onMoveItem(index, index + 1) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QueueMoveButton(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val colors = OpenMusicTheme.colors
    Box(
        modifier = Modifier
            .size(22.dp)
            .clip(RoundedCornerShape(4.dp))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = colors.textMuted.copy(alpha = if (enabled) 1f else 0.25f),
            modifier = Modifier.size(13.dp)
        )
    }
}

/**
 * Formats a millisecond duration into a clean "M:SS" timestamp string.
 */
private fun formatTime(ms: Long): String {
    val totalSeconds = (ms / 1000).coerceAtLeast(0)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d".format(minutes, seconds)
}
