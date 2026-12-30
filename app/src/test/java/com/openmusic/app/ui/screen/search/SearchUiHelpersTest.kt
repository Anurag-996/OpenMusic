package com.openmusic.app.ui.screen.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Verifies pure Search UI helpers for chip visibility gating and compact
 * metadata formatting.
 */
class SearchUiHelpersTest {

    @Test
    fun `search chips stay hidden while idle or typing before a search runs`() {
        assertFalse(
            shouldShowSearchChips(
                isLoading = false,
                isFilterLoading = false,
                hasSearchResult = false,
                hasSearchError = false
            )
        )
    }

    @Test
    fun `search chips appear after a search is submitted or while switching filters`() {
        assertTrue(
            shouldShowSearchChips(
                isLoading = true,
                isFilterLoading = false,
                hasSearchResult = false,
                hasSearchError = false
            )
        )
        assertTrue(
            shouldShowSearchChips(
                isLoading = false,
                isFilterLoading = true,
                hasSearchResult = false,
                hasSearchError = false
            )
        )
        assertTrue(
            shouldShowSearchChips(
                isLoading = false,
                isFilterLoading = false,
                hasSearchResult = true,
                hasSearchError = false
            )
        )
        assertTrue(
            shouldShowSearchChips(
                isLoading = false,
                isFilterLoading = false,
                hasSearchResult = false,
                hasSearchError = true
            )
        )
    }

    @Test
    fun `formatSearchMeta skips redundant type labels and uses consistent dot separator`() {
        assertEquals("Playlist", formatSearchMeta("Playlist", null))
        assertEquals("Playlist", formatSearchMeta("Playlist", ""))
        assertEquals("Playlist", formatSearchMeta("Playlist", "playlist"))
        assertEquals("Artist", formatSearchMeta("Artist", "Artist"))
        assertEquals("Album · After Hours", formatSearchMeta("Album", "After Hours"))
        assertEquals("Song · Luis Fonsi", formatSearchMeta("Song", "  Luis Fonsi  "))
    }

    @Test
    fun `search filters expose all six category labels with matching API filters`() {
        assertEquals(6, SearchFilter.entries.size)
        assertNull(SearchFilter.ALL.apiFilter)
        assertEquals("All", SearchFilter.ALL.label)
        assertTrue(SearchFilter.entries.filter { it != SearchFilter.ALL }.all { it.apiFilter != null })
    }
}
