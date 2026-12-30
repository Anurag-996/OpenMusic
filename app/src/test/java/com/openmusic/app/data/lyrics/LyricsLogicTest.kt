package com.openmusic.app.data.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsLogicTest {

    @Test
    fun parseLrcLyrics_parsesTimestampsOffsetAndMultiTags() {
        val raw = """
            [ti:Sample Song]
            [ar:Test Artist]
            [offset:500]
            [00:10.25] First line
            [00:20.123][00:40.0] Chorus
            [00:30] Middle line
        """.trimIndent()

        val lines = parseLrcLyrics(raw)
        assertEquals(4, lines.size)
        assertEquals(10_750L, lines[0].timeMs)
        assertEquals("First line", lines[0].text)
        assertEquals(20_623L, lines[1].timeMs)
        assertEquals("Chorus", lines[1].text)
        assertEquals(30_500L, lines[2].timeMs)
        assertEquals("Middle line", lines[2].text)
        assertEquals(40_500L, lines[3].timeMs)
        assertEquals("Chorus", lines[3].text)
    }

    @Test
    fun findActiveLyricIndex_handlesBeforeMiddleAndAfter() {
        val lines = listOf(
            SyncedLyricLine(5_000L, "Line 1"),
            SyncedLyricLine(12_000L, "Line 2"),
            SyncedLyricLine(20_000L, "Line 3")
        )
        assertEquals(-1, findActiveLyricIndex(lines, 1_000L))
        assertEquals(0, findActiveLyricIndex(lines, 5_000L))
        assertEquals(0, findActiveLyricIndex(lines, 11_999L))
        assertEquals(1, findActiveLyricIndex(lines, 15_000L))
        assertEquals(2, findActiveLyricIndex(lines, 99_000L))
        assertEquals(-1, findActiveLyricIndex(emptyList(), 5_000L))
    }

    @Test
    fun providerAttemptOrder_putsPreferredFirstThenBestToWorst() {
        assertEquals(
            listOf(LyricsProvider.KUGOU, LyricsProvider.LRCLIB, LyricsProvider.YOUTUBE_MUSIC, LyricsProvider.SIMP_MUSIC),
            providerAttemptOrder(LyricsProvider.KUGOU)
        )
        assertEquals(
            listOf(LyricsProvider.LRCLIB, LyricsProvider.YOUTUBE_MUSIC, LyricsProvider.SIMP_MUSIC, LyricsProvider.KUGOU),
            providerAttemptOrder(LyricsProvider.LRCLIB)
        )
        assertEquals(
            listOf(LyricsProvider.YOUTUBE_MUSIC, LyricsProvider.LRCLIB, LyricsProvider.SIMP_MUSIC, LyricsProvider.KUGOU),
            providerAttemptOrder(LyricsProvider.YOUTUBE_MUSIC)
        )
        assertEquals(
            listOf(LyricsProvider.SIMP_MUSIC, LyricsProvider.LRCLIB, LyricsProvider.YOUTUBE_MUSIC, LyricsProvider.KUGOU),
            providerAttemptOrder(LyricsProvider.SIMP_MUSIC)
        )
    }

    @Test
    fun cleanTrackTitleForLyrics_stripsVideoNoise() {
        assertEquals("On My Way", cleanTrackTitleForLyrics("On My Way (Official Music Video)"))
        assertEquals("Arz Kiya Hai", cleanTrackTitleForLyrics("Arz Kiya Hai | Coke Studio Bharat"))
        assertEquals("Starboy", cleanTrackTitleForLyrics("Starboy [Official Audio]"))
    }
}
