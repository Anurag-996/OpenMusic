package com.openmusic.app.playback

import com.openmusic.app.domain.model.Song
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackQueueHelpersTest {

    private fun song(id: String) = Song(id = id, title = "Song $id")

    @Test
    fun appendNovelRelatedTracks_deduplicatesAndNeverReAddsExisting() {
        val current = listOf(song("a"), song("b"), song("c"))
        val candidates = listOf(song("b"), song("c"), song("d"), song("e"), song("d"))

        val expanded = appendNovelRelatedTracks(current, candidates, limit = 6)
        assertEquals(listOf("a", "b", "c", "d", "e"), expanded.map { it.id })

        val alreadyPresent = appendNovelRelatedTracks(expanded, listOf(song("a"), song("d")), limit = 6)
        assertEquals(expanded.map { it.id }, alreadyPresent.map { it.id })
    }

    @Test
    fun trimPlayedQueuePrefix_capsHistoryAndShiftsActiveIndex() {
        val queue = (0 until 30).map { song("s$it") }

        val noTrim = trimPlayedQueuePrefix(queue, queueIndex = 15, maxHistoryBeforeCurrent = 20)
        assertEquals(0, noTrim.droppedCount)
        assertEquals(30, noTrim.queue.size)
        assertEquals(15, noTrim.queueIndex)

        val trimmed = trimPlayedQueuePrefix(queue, queueIndex = 25, maxHistoryBeforeCurrent = 20)
        assertEquals(5, trimmed.droppedCount)
        assertEquals(25, trimmed.queue.size)
        assertEquals(20, trimmed.queueIndex)
        assertEquals("s5", trimmed.queue.first().id)
        assertEquals("s25", trimmed.queue[trimmed.queueIndex].id)
        assertEquals("s29", trimmed.queue.last().id)
    }
}
