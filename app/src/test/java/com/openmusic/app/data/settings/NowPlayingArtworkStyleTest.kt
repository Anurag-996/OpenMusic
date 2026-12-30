package com.openmusic.app.data.settings

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Verifies the persisted Now Playing artwork identifiers stay stable and that
 * older installs without the preference keep the signature vinyl disc.
 */
class NowPlayingArtworkStyleTest {

    @Test
    fun `storage keys resolve to their matching artwork style`() {
        assertEquals(
            NowPlayingArtworkStyle.VINYL_DISC,
            NowPlayingArtworkStyle.fromStorage("vinyl_disc")
        )
        assertEquals(
            NowPlayingArtworkStyle.ALBUM_ART,
            NowPlayingArtworkStyle.fromStorage("album_art")
        )
    }

    @Test
    fun `missing or unknown storage keys fall back to the vinyl disc`() {
        assertEquals(
            NowPlayingArtworkStyle.VINYL_DISC,
            NowPlayingArtworkStyle.fromStorage(null)
        )
        assertEquals(
            NowPlayingArtworkStyle.VINYL_DISC,
            NowPlayingArtworkStyle.fromStorage("")
        )
        assertEquals(
            NowPlayingArtworkStyle.VINYL_DISC,
            NowPlayingArtworkStyle.fromStorage("compact_disc")
        )
    }

    @Test
    fun `only the two supported artwork styles are exposed`() {
        assertEquals(2, NowPlayingArtworkStyle.entries.size)
        assertEquals(
            listOf(NowPlayingArtworkStyle.VINYL_DISC, NowPlayingArtworkStyle.ALBUM_ART),
            NowPlayingArtworkStyle.entries
        )
    }
}
