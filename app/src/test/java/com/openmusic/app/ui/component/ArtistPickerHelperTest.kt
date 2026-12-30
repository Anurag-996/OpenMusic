package com.openmusic.app.ui.component

import com.openmusic.app.domain.model.ArtistRef
import com.openmusic.app.domain.model.Song
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Verifies multi-artist discovery and deduplication for the "Go to artist"
 * picker popup across credited refs, featured title tags, and fallback strings.
 */
class ArtistPickerHelperTest {

    @Test
    fun `keeps credited artists and skips splitting direct channel IDs containing commas`() {
        val song = Song(
            id = "song_1",
            title = "See You Again",
            artists = listOf(
                ArtistRef("UC123456", "Tyler, The Creator"),
                ArtistRef("UC654321", "Kali Uchis")
            )
        )

        val resolved = resolveSelectableArtists(song)

        assertEquals(
            listOf(
                ArtistRef("UC123456", "Tyler, The Creator"),
                ArtistRef("UC654321", "Kali Uchis")
            ),
            resolved
        )
    }

    @Test
    fun `extracts featured artists from title and deduplicates case insensitively`() {
        val song = Song(
            id = "song_2",
            title = "Till I Collapse (feat. Nate Dogg & eminem)",
            artists = listOf(ArtistRef("UC_EMINEM", "Eminem"))
        )

        val resolved = resolveSelectableArtists(song)

        assertEquals(
            listOf(
                ArtistRef("UC_EMINEM", "Eminem"),
                ArtistRef("", "Nate Dogg")
            ),
            resolved
        )
    }

    @Test
    fun `ignores non-feature brackets such as remix or movie tags`() {
        val song = Song(
            id = "song_3",
            title = "Maniac - Bonus Track [From \"Glory\"]",
            artists = listOf(ArtistRef("UC_HS", "Yo Yo Honey Singh"))
        )

        val resolved = resolveSelectableArtists(song)

        assertEquals(listOf(ArtistRef("UC_HS", "Yo Yo Honey Singh")), resolved)
    }

    @Test
    fun `splits unlinked comma artist strings cleanly and upgrades synthetic IDs`() {
        val song = Song(
            id = "song_4",
            title = "Despacito",
            artists = listOf(
                ArtistRef("", "Luis Fonsi, Daddy Yankee"),
                ArtistRef("UC_DF", "Daddy Yankee")
            )
        )

        val resolved = resolveSelectableArtists(song)

        assertEquals(
            listOf(
                ArtistRef("", "Luis Fonsi"),
                ArtistRef("UC_DF", "Daddy Yankee")
            ),
            resolved
        )
    }
}
