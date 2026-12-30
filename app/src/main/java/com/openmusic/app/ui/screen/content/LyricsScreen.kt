package com.openmusic.app.ui.screen.content

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.openmusic.app.data.lyrics.LyricsRepository
import com.openmusic.app.data.lyrics.LyricsResult
import com.openmusic.app.data.lyrics.SyncedLyricLine
import com.openmusic.app.data.lyrics.findActiveLyricIndex
import com.openmusic.app.data.settings.AppSettings
import com.openmusic.app.domain.model.Song
import com.openmusic.app.ui.component.slidingTrackMarquee
import com.openmusic.app.ui.theme.DesignTokens
import com.openmusic.app.ui.theme.OpenMusicTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.isActive
import kotlin.math.abs

/**
 * Dedicated lyrics destination for the active [song], supporting real time-synced
 * LRC lines with zero-polling boundary scheduling against ExoPlayer's live audio
 * clock, auto-scroll, active-line highlighting, tap-to-seek, instrumental detection,
 * provider source attribution, and plain-lyrics fallback.
 *
 * Playback position ticks are collected exclusively inside [SyncedLyricsContent]
 * so the surrounding scaffold and header never recompose on progress updates.
 */
@Composable
fun LyricsScreen(
    song: Song?,
    lyricsRepository: LyricsRepository,
    appSettings: AppSettings,
    positionMsFlow: Flow<Long>,
    isPlayingFlow: Flow<Boolean>,
    initialPositionMs: Long = 0L,
    initialIsPlaying: Boolean = false,
    livePositionMsProvider: (() -> Long)? = null,
    playbackSpeedProvider: (() -> Float)? = null,
    onSeekTo: (Long) -> Unit = {},
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val preferredProvider by appSettings.lyricsProvider.collectAsState()
    val lyricsKeepAwake by appSettings.lyricsKeepScreenAwake.collectAsState()
    val lyricsFontPercent by appSettings.lyricsFontPercent.collectAsState()
    val view = LocalView.current
    DisposableEffect(lyricsKeepAwake, view) {
        val prev = view.keepScreenOn
        if (lyricsKeepAwake) {
            view.keepScreenOn = true
        }
        onDispose { view.keepScreenOn = prev }
    }
    val fontScale = (lyricsFontPercent / 100f).coerceIn(0.8f, 1.2f)
    var lyricsResult by remember { mutableStateOf<LyricsResult?>(null) }
    var isLoading by remember { mutableStateOf(true) }

    LaunchedEffect(song?.id, preferredProvider, lyricsRepository) {
        if (song == null) {
            lyricsResult = null
            isLoading = false
            return@LaunchedEffect
        }
        isLoading = true
        lyricsResult = lyricsRepository.getLyrics(song)
        isLoading = false
    }

    val colors = OpenMusicTheme.colors

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colors.background,
        topBar = {
            DetailTopBar(
                kind = "Lyrics",
                onBackClick = onBackClick
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(start = 10.dp, end = 10.dp, top = 16.dp, bottom = 12.dp)
        ) {
            if (song != null) {
                Text(
                    text = song.title,
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 21.sp,
                        lineHeight = 25.sp,
                        letterSpacing = (-0.6).sp
                    ),
                    color = colors.textPrimary,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .fillMaxWidth()
                        .slidingTrackMarquee()
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = song.artistNames,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                    color = colors.textSecondary,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .fillMaxWidth()
                        .slidingTrackMarquee()
                )
                val activeResult = lyricsResult
                if (activeResult != null && activeResult.hasContent && !isLoading) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = if (activeResult.isSynced) {
                            Arrangement.SpaceBetween
                        } else {
                            Arrangement.Start
                        }
                    ) {
                        if (activeResult.isSynced) {
                            Text(
                                text = "Tap any line to jump to that moment",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                color = colors.textMuted,
                                maxLines = 1,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp)
                            )
                        }
                        val badgeLabel = when {
                            activeResult.isInstrumental -> "Instrumental · ${activeResult.providerLabel}"
                            activeResult.isSynced -> "Synced · ${activeResult.providerLabel}"
                            else -> activeResult.providerLabel
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(colors.surfaceElevated)
                                .border(0.75.dp, colors.border, RoundedCornerShape(999.dp))
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = badgeLabel,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.2.sp
                                ),
                                color = if (activeResult.isSynced) colors.accent else colors.textMuted,
                                maxLines = 1
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
            }

            val shape = RoundedCornerShape(16.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(shape)
                    .background(colors.surface)
                    .border(0.75.dp, colors.border, shape)
            ) {
                val result = lyricsResult
                when {
                    song == null -> {
                        EmptyLyricsState(
                            title = "Nothing playing",
                            subtitle = "Start a track to see its lyrics."
                        )
                    }

                    isLoading -> {
                        CircularProgressIndicator(
                            color = colors.accent,
                            strokeWidth = 2.dp,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(24.dp)
                        )
                    }

                    result == null || !result.hasContent -> {
                        EmptyLyricsState(
                            title = "Lyrics unavailable",
                            subtitle = "OpenMusic could not find lyrics for this track across available providers."
                        )
                    }

                    result.isInstrumental -> {
                        EmptyLyricsState(
                            title = "Instrumental track",
                            subtitle = "No vocals to display.",
                            isInstrumental = true
                        )
                    }

                    result.isSynced -> {
                        SyncedLyricsContent(
                            lines = result.syncedLines,
                            positionMsFlow = positionMsFlow,
                            isPlayingFlow = isPlayingFlow,
                            initialPositionMs = initialPositionMs,
                            initialIsPlaying = initialIsPlaying,
                            fontScale = fontScale,
                            livePositionMsProvider = livePositionMsProvider,
                            playbackSpeedProvider = playbackSpeedProvider,
                            onSeekTo = onSeekTo
                        )
                    }

                    else -> {
                        val lines = remember(result.plainLyrics) {
                            result.plainLyrics.orEmpty()
                                .split("\n")
                                .map { it.trim() }
                                .filter { it.isNotEmpty() }
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            lines.forEach { line ->
                                Text(
                                    text = line,
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = (18f * fontScale).sp,
                                        lineHeight = (26f * fontScale).sp,
                                        letterSpacing = (-0.3).sp
                                    ),
                                    color = colors.textSecondary
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(DesignTokens.Spacing.sm))
        }
    }
}

@Composable
private fun SyncedLyricsContent(
    lines: List<SyncedLyricLine>,
    positionMsFlow: Flow<Long>,
    isPlayingFlow: Flow<Boolean>,
    initialPositionMs: Long,
    initialIsPlaying: Boolean,
    fontScale: Float,
    livePositionMsProvider: (() -> Long)?,
    playbackSpeedProvider: (() -> Float)?,
    onSeekTo: (Long) -> Unit
) {
    val colors = OpenMusicTheme.colors
    val reportedPositionMs by positionMsFlow.collectAsState(initial = initialPositionMs)
    val isPlaying by isPlayingFlow.collectAsState(initial = initialIsPlaying)
    val latestPositionProvider = rememberUpdatedState(livePositionMsProvider)
    val latestSpeedProvider = rememberUpdatedState(playbackSpeedProvider)

    var activeIndex by remember(lines) {
        val startPos = latestPositionProvider.value?.invoke() ?: initialPositionMs
        mutableIntStateOf(findActiveLyricIndex(lines, startPos))
    }

    // Wake up on the exact millisecond the next lyric starts using ExoPlayer's
    // live clock (re-anchored automatically on ticks, seeks, or play/pause changes).
    LaunchedEffect(lines, isPlaying, reportedPositionMs) {
        val liveNow = latestPositionProvider.value?.invoke() ?: reportedPositionMs
        var currentIndex = findActiveLyricIndex(lines, liveNow)
        activeIndex = currentIndex

        if (!isPlaying || lines.isEmpty()) return@LaunchedEffect

        while (isActive) {
            val nextIndex = currentIndex + 1
            if (nextIndex >= lines.size) break

            val nowMs = latestPositionProvider.value?.invoke() ?: liveNow
            val resolvedIndex = findActiveLyricIndex(lines, nowMs)
            if (resolvedIndex != currentIndex) {
                currentIndex = resolvedIndex
                activeIndex = currentIndex
                continue
            }

            val speed = (latestSpeedProvider.value?.invoke() ?: 1f).coerceAtLeast(0.25f)
            val waitMs = ((lines[nextIndex].timeMs - nowMs) / speed).toLong().coerceAtLeast(16L)
            delay(waitMs)

            val afterMs = latestPositionProvider.value?.invoke() ?: lines[nextIndex].timeMs
            currentIndex = findActiveLyricIndex(lines, afterMs)
            activeIndex = currentIndex
        }
    }

    val listState = rememberLazyListState()
    var hasAlignedOnce by remember(lines) { mutableStateOf(false) }

    LaunchedEffect(activeIndex, lines) {
        if (activeIndex >= 0 && !listState.isScrollInProgress) {
            val target = (activeIndex - 2).coerceAtLeast(0)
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
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 22.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        itemsIndexed(
            items = lines,
            key = { index, line -> "full_sync_${index}_${line.timeMs}" }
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
                label = "FullSyncedLyricColor"
            )
            Text(
                text = line.text,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                    fontSize = (if (isActive) 22f else 18f).times(fontScale).sp,
                    lineHeight = (if (isActive) 30f else 26f).times(fontScale).sp,
                    letterSpacing = if (isActive) (-0.5).sp else (-0.3).sp
                ),
                color = lineColor,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable {
                        activeIndex = index
                        onSeekTo(line.timeMs)
                    }
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
private fun EmptyLyricsState(
    title: String,
    subtitle: String,
    isInstrumental: Boolean = false
) {
    val colors = OpenMusicTheme.colors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(colors.surfaceElevated),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isInstrumental) Icons.Rounded.MusicNote else Icons.Rounded.Lyrics,
                contentDescription = null,
                tint = if (isInstrumental) colors.accent else colors.textMuted,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = colors.textPrimary
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
            color = colors.textMuted,
            textAlign = TextAlign.Center
        )
    }
}
