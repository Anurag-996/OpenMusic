package com.openmusic.app.data.download

import com.openmusic.app.domain.model.ArtistRef
import com.openmusic.app.domain.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineDownloadLogicTest {

    private fun sampleRecord(
        id: String,
        title: String,
        artist: String,
        sizeBytes: Long,
        downloadedAt: Long
    ) = DownloadedSongRecord(
        song = Song(id = id, title = title, artists = listOf(ArtistRef("UC1", artist))),
        fileName = "$id.webm",
        sizeBytes = sizeBytes,
        downloadedAt = downloadedAt
    )

    @Test
    fun sanitizeAndExtension_produceSafeNames() {
        assertEquals("abc_123-xy_z", sanitizeDownloadFileId("abc/123-xy:z"))
        assertEquals("m4a", audioExtensionForMime("audio/mp4; codecs=\"mp4a.40.2\""))
        assertEquals("webm", audioExtensionForMime("audio/webm; codecs=\"opus\""))
        assertEquals("audio", audioExtensionForMime(null))
    }

    @Test
    fun cellularBlocking_respectsSettingAndMeteredState() {
        assertTrue(shouldBlockDownloadForCellular(downloadUsingCellular = false, isMetered = true))
        assertFalse(shouldBlockDownloadForCellular(downloadUsingCellular = false, isMetered = false))
        assertFalse(shouldBlockDownloadForCellular(downloadUsingCellular = true, isMetered = true))
    }

    @Test
    fun saveRemoveAndSort_behaveConsistently() {
        val r1 = sampleRecord("1", "Beta", "Zed", sizeBytes = 2000, downloadedAt = 100)
        val r2 = sampleRecord("2", "Alpha", "Amy", sizeBytes = 5000, downloadedAt = 200)
        val r1Updated = r1.copy(sizeBytes = 3500, downloadedAt = 300)

        val saved = applyDownloadSave(applyDownloadSave(listOf(r1), r2), r1Updated)
        assertEquals(listOf("1", "2"), saved.map { it.song.id })
        assertEquals(3500L, saved.first().sizeBytes)

        assertEquals(listOf("2", "1"), sortDownloadedRecords(saved, DownloadsSort.TITLE).map { it.song.id })
        assertEquals(listOf("2", "1"), sortDownloadedRecords(saved, DownloadsSort.ARTIST).map { it.song.id })
        assertEquals(listOf("2", "1"), sortDownloadedRecords(saved, DownloadsSort.SIZE).map { it.song.id })

        val (afterRemove, removed) = applyDownloadRemove(saved, "2")
        assertNotNull(removed)
        assertEquals(listOf("1"), afterRemove.map { it.song.id })

        val (unchanged, missing) = applyDownloadRemove(afterRemove, "999")
        assertNull(missing)
        assertEquals(1, unchanged.size)
    }
}
