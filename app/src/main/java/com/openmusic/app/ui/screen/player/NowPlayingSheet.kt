package com.openmusic.app.ui.screen.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import com.openmusic.app.data.lyrics.LyricsProvider
import com.openmusic.app.data.lyrics.LyricsResult
import com.openmusic.app.data.settings.NowPlayingArtworkStyle
import com.openmusic.app.domain.model.PlaybackStatus
import kotlinx.coroutines.launch

/**
 * Full-screen overlay sheet for [NowPlayingScreen].
 *
 * Smooth physics and gesture interactions:
 * - Buttery slide-up from bottom on open using a signature cubic-bezier curve.
 * - Interactive 1:1 drag-down to dismiss gesture tracking user finger movement.
 * - Velocity-aware fling dismiss: flicking downward closes the sheet seamlessly.
 * - Snap-back spring physics if released before the dismissal threshold.
 * - Dynamic translucent scrim behind the sheet that fades smoothly with drag progression.
 * - Built-in [BackHandler] to dismiss cleanly on device back gesture/button.
 * - Completely unmounts the player composable when dismissed to conserve GPU/CPU resources.
 *
 * @param isExpanded Whether the full-screen player is currently expanded.
 * @param playbackStatus Current active [PlaybackStatus].
 * @param onDismiss Invoked when the user dismisses or collapses the player.
 * @param onPlayPauseClick Toggle playback.
 * @param onSkipNextClick Skip to next track.
 * @param onSkipPreviousClick Skip to previous track.
 * @param onSeekTo Seek to target position in ms.
 * @param onToggleShuffle Toggle shuffle mode.
 * @param onToggleRepeat Cycle repeat modes.
 * @param onLyricsClick Navigate to the full lyrics screen.
 * @param artworkStyle Whether the player shows the vinyl disc or album artwork.
 * @param lyricsResult Synced or plain lyrics payload for the current track, when available.
 * @param isLyricsLoading Whether lyrics are still being fetched.
 * @param onQueueSongClick Play a track at the given queue index.
 * @param onMoveQueueItem Reorder the active queue.
 * @param modifier Composable modifier.
 */
@Composable
fun NowPlayingSheet(
    isExpanded: Boolean,
    playbackStatus: PlaybackStatus,
    onDismiss: () -> Unit,
    onPlayPauseClick: () -> Unit,
    onSkipNextClick: () -> Unit,
    onSkipPreviousClick: () -> Unit,
    onSeekTo: (Long) -> Unit,
    livePositionMsProvider: (() -> Long)? = null,
    onToggleShuffle: () -> Unit,
    onToggleRepeat: () -> Unit,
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
    fadeOutOnDismiss: Boolean = false,
    onDismissFadeComplete: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    // 0f = fully open at top, 1f = fully collapsed below screen
    val sheetOffsetFraction = remember { Animatable(1f) }
    val sheetAlpha = remember { Animatable(1f) }
    val coroutineScope = rememberCoroutineScope()

    // Easing curve with responsive deceleration
    val sheetEasing = remember { CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f) }

    // Synchronize expansion state with animation
    LaunchedEffect(isExpanded) {
        if (isExpanded) {
            sheetAlpha.snapTo(1f)
            sheetOffsetFraction.animateTo(
                targetValue = 0f,
                animationSpec = tween(
                    durationMillis = 360,
                    easing = sheetEasing
                )
            )
        } else {
            if (sheetOffsetFraction.value < 1f) {
                if (fadeOutOnDismiss) {
                    // Seamless cross-fade out when expanding directly into full-screen Lyrics
                    sheetAlpha.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(
                            durationMillis = 190,
                            easing = CubicBezierEasing(0.4f, 0f, 1f, 1f)
                        )
                    )
                    sheetOffsetFraction.snapTo(1f)
                    sheetAlpha.snapTo(1f)
                    onDismissFadeComplete()
                } else {
                    sheetOffsetFraction.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(
                            durationMillis = 300,
                            easing = sheetEasing
                        )
                    )
                }
            } else if (fadeOutOnDismiss) {
                onDismissFadeComplete()
            }
        }
    }

    // Intercept hardware/gesture back to smoothly collapse Now Playing
    BackHandler(enabled = isExpanded) {
        onDismiss()
    }

    // Only render when expanded or actively transitioning to zero out idle overhead
    if (isExpanded || sheetOffsetFraction.value < 1f) {
        BoxWithConstraints(modifier = modifier.fillMaxSize()) {
            val fullHeightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)

            // Dynamic scrim that darkens the background screen as player slides up
            val scrimAlpha = ((1f - sheetOffsetFraction.value) * 0.5f * sheetAlpha.value).coerceIn(0f, 0.5f)
            if (scrimAlpha > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = scrimAlpha))
                )
            }

            // Velocity & drag tracking state
            var lastDragTimestamp by remember { mutableLongStateOf(0L) }
            var downwardVelocity by remember { mutableFloatStateOf(0f) }

            // Drag-to-dismiss lives on the masthead, not the whole screen, so
            // the lyrics list, queue list, and scrubber keep their gestures.
            val dragHandleModifier = Modifier.pointerInput(fullHeightPx) {
                detectVerticalDragGestures(
                    onDragStart = {
                        lastDragTimestamp = System.currentTimeMillis()
                        downwardVelocity = 0f
                    },
                    onDragEnd = {
                        coroutineScope.launch {
                            // Dismiss if dragged > 16% or swiped down with velocity
                            val shouldDismiss = sheetOffsetFraction.value > 0.16f || downwardVelocity > 900f

                            if (shouldDismiss) {
                                sheetOffsetFraction.animateTo(
                                    targetValue = 1f,
                                    animationSpec = tween(
                                        durationMillis = 260,
                                        easing = sheetEasing
                                    )
                                )
                                onDismiss()
                            } else {
                                // Snap back to fully open with smooth spring physics
                                sheetOffsetFraction.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioLowBouncy,
                                        stiffness = Spring.StiffnessMediumLow
                                    )
                                )
                            }
                        }
                    },
                    onDragCancel = {
                        coroutineScope.launch {
                            sheetOffsetFraction.animateTo(0f)
                        }
                    },
                    onVerticalDrag = { change, dragAmount ->
                        val now = System.currentTimeMillis()
                        val dt = (now - lastDragTimestamp).coerceAtLeast(1L)
                        downwardVelocity = (dragAmount / dt) * 1000f
                        lastDragTimestamp = now

                        // Allow dragging downward, or back upward towards 0
                        if (dragAmount > 0f || sheetOffsetFraction.value > 0f) {
                            change.consume()
                            val delta = dragAmount / fullHeightPx
                            val target = (sheetOffsetFraction.value + delta).coerceIn(0f, 1f)
                            coroutineScope.launch {
                                sheetOffsetFraction.snapTo(target)
                            }
                        }
                    }
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationY = sheetOffsetFraction.value * fullHeightPx
                        alpha = sheetAlpha.value
                    }
            ) {
                NowPlayingScreen(
                    playbackStatus = playbackStatus,
                    onPlayPauseClick = onPlayPauseClick,
                    onSkipNextClick = onSkipNextClick,
                    onSkipPreviousClick = onSkipPreviousClick,
                    onSeekTo = onSeekTo,
                    livePositionMsProvider = livePositionMsProvider,
                    onToggleShuffle = onToggleShuffle,
                    onToggleRepeat = onToggleRepeat,
                    onCollapseClick = onDismiss,
                    onLyricsClick = onLyricsClick,
                    artworkStyle = artworkStyle,
                    artworkGlowEnabled = artworkGlowEnabled,
                    is45Rpm = is45Rpm,
                    spinInertia = spinInertia,
                    artworkScalePercent = artworkScalePercent,
                    pauseMotion = pauseMotion,
                    showAudioQualityBadges = showAudioQualityBadges,
                    largeTouchControls = largeTouchControls,
                    onToggleRpm = onToggleRpm,
                    lyricsResult = lyricsResult,
                    isLyricsLoading = isLyricsLoading,
                    lyricsKeepScreenAwake = lyricsKeepScreenAwake,
                    lyricsFontPercent = lyricsFontPercent,
                    lyricsProvider = lyricsProvider,
                    onSelectLyricsProvider = onSelectLyricsProvider,
                    onQueueSongClick = onQueueSongClick,
                    onMoveQueueItem = onMoveQueueItem,
                    onMenuClick = onMenuClick,
                    isLiked = isLiked,
                    onToggleLike = onToggleLike,
                    dragHandleModifier = dragHandleModifier
                )
            }
        }
    }
}
