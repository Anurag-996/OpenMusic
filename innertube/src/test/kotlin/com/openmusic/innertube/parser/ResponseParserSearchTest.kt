package com.openmusic.innertube.parser

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Sanity tests for shelf-aware search parsing:
 * top-result card priority, podcast-shelf exclusion, dedup, relevance ranking.
 */
class ResponseParserSearchTest {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private fun songItem(videoId: String, title: String, artist: String?, duration: String?): String {
        val artistRuns = if (artist != null) {
            """, {"text": " • "}, {"text": "$artist", "navigationEndpoint": {"browseEndpoint": {"browseId": "UC_ARTIST"}}}"""
        } else ""
        val durationRun = if (duration != null) """, {"text": " • "}, {"text": "$duration"}""" else ""
        return """{"musicResponsiveListItemRenderer": {
            "flexColumns": [
                {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": "$title"}]}}},
                {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": "Song"}$artistRuns$durationRun]}}}
            ],
            "thumbnail": {"thumbnails": [{"url": "https://img/$videoId"}]},
            "navigationEndpoint": {"watchEndpoint": {"videoId": "$videoId"}}
        }}"""
    }

    private fun artistTwoRow(browseId: String, name: String): String {
        return """{"musicTwoRowItemRenderer": {
            "title": {"runs": [{"text": "$name"}]},
            "subtitle": {"runs": [{"text": "Artist"}]},
            "thumbnail": {"thumbnails": [{"url": "https://img/$browseId"}]},
            "navigationEndpoint": {"browseEndpoint": {"browseId": "$browseId"}}
        }}"""
    }

    private fun searchRoot(vararg sections: String): String {
        return """{"contents": {"tabbedSearchResultsRenderer": {"tabs": [
            {"tabRenderer": {"content": {"sectionListRenderer": {"contents": [${sections.joinToString(",")}]}}}}
        ]}}}"""
    }

    @Test
    fun topResultCard_isPrioritized_whenQueryMatchesNothing() {
        val root = json.parseToJsonElement(
            searchRoot(
                """{"musicCardShelfRenderer": {
                    "title": {"runs": [{"text": "Top Pick Song"}]},
                    "subtitle": {"runs": [{"text": "Song"}]},
                    "thumbnail": {"thumbnails": [{"url": "https://img/top"}]},
                    "navigationEndpoint": {"watchEndpoint": {"videoId": "TOP1"}}
                }}""",
                """{"musicShelfRenderer": {
                    "title": {"runs": [{"text": "Songs"}]},
                    "contents": [${songItem("VID9", "Unrelated Track", "Someone", "3:30")}]
                }}"""
            )
        ).jsonObject

        val res = ResponseParser.parseSearch(root, "something else entirely xyz")
        assertEquals("TOP1", res.songs.firstOrNull()?.id)
    }

    @Test
    fun podcastShelf_isExcluded_andDuplicatesRemoved_andServerOrderPreserved() {
        val root = json.parseToJsonElement(
            searchRoot(
                """{"musicShelfRenderer": {
                    "title": {"runs": [{"text": "Songs"}]},
                    "contents": [
                        ${songItem("VID1", "Something Else", "Other Artist", "3:30")},
                        ${songItem("VID2", "Tum Hi Ho", "Arijit Singh", "4:22")},
                        ${songItem("VID2", "Tum Hi Ho", "Arijit Singh", "4:22")},
                        ${songItem("VID3", "Tum Hi Ho (1 Hour Loop)", "Arijit Singh", "65:00")}
                    ]
                }}""",
                """{"musicCarouselShelfRenderer": {
                    "header": {"musicCarouselShelfHeaderRenderer": {"title": {"runs": [{"text": "Podcasts"}]}}},
                    "contents": [${songItem("POD1", "Tum Hi Ho Podcast Episode", "Podcaster", "65:00")}]
                }}""",
                """{"musicCarouselShelfRenderer": {
                    "header": {"musicCarouselShelfHeaderRenderer": {"title": {"runs": [{"text": "Artists"}]}}},
                    "contents": [${artistTwoRow("UC_ARIJIT", "Arijit Singh")}]
                }}"""
            )
        ).jsonObject

        val res = ResponseParser.parseSearch(root, "tum hi ho")

        // Podcast episode must not leak into songs.
        assertTrue(res.songs.none { it.id == "POD1" })
        // Duplicate collapsed.
        assertEquals(1, res.songs.count { it.id == "VID2" })
        // Server order is strictly preserved (no artificial client re-ranking).
        assertEquals("VID1", res.songs.firstOrNull()?.id)
        assertEquals("VID2", res.songs.getOrNull(1)?.id)
        assertEquals("VID3", res.songs.lastOrNull()?.id)
        // Artist shelf still parsed.
        assertEquals("UC_ARIJIT", res.artists.firstOrNull()?.id)
    }

    @Test
    fun cardShelf_withoutOwnEndpoint_ignoresNestedButtonEndpoint() {
        // This card carries NO own navigationEndpoint — only its play button
        // does (a watchEndpoint). A recursive endpoint lookup would misclassify
        // it as a song titled "Arijit Singh"; the card must be skipped instead.
        val root = json.parseToJsonElement(
            searchRoot(
                """{"musicCardShelfRenderer": {
                    "title": {"runs": [{"text": "Arijit Singh"}]},
                    "subtitle": {"runs": [{"text": "Artist"}, {"text": " • "}, {"text": "10M subscribers"}]},
                    "thumbnail": {"thumbnails": [{"url": "https://img/a"}]},
                    "buttons": [{"buttonRenderer": {"navigationEndpoint": {"watchEndpoint": {"videoId": "TRAPVID"}}}}]
                }}"""
            )
        ).jsonObject

        val res = ResponseParser.parseSearch(root, "arijit singh")
        assertTrue(res.songs.none { it.id == "TRAPVID" })
        assertTrue(res.songs.none { it.title == "Arijit Singh" })
    }

    @Test
    fun serverOrder_preservedForArtists_andTopResultMatched() {
        val root = json.parseToJsonElement(
            searchRoot(
                """{"musicCarouselShelfRenderer": {
                    "header": {"musicCarouselShelfHeaderRenderer": {"title": {"runs": [{"text": "Artists"}]}}},
                    "contents": [
                        ${artistTwoRow("UC_OTHER", "Singh Is King")},
                        ${artistTwoRow("UC_ARIJIT", "Arijit Singh")}
                    ]
                }}"""
            )
        ).jsonObject

        val res = ResponseParser.parseSearch(root, "arijit singh")
        // Exact server order preserved in artists list
        assertEquals("UC_OTHER", res.artists.firstOrNull()?.id)
        assertEquals("UC_ARIJIT", res.artists.getOrNull(1)?.id)
        // Top result matches exact name
        assertEquals("UC_ARIJIT", res.topResult?.id)
    }

    @Test
    fun continuationResponse_parsesItemsAndNextToken() {
        val root = json.parseToJsonElement(
            """{"continuationContents": {"musicShelfContinuation": {
                "contents": [
                    ${songItem("VID9", "Extra Track", "Someone", "3:11")},
                    ${songItem("VID2", "Tum Hi Ho", "Arijit Singh", "4:22")}
                ],
                "continuations": [{"nextContinuationData": {"continuation": "NEXT_TOKEN"}}]
            }}}"""
        ).jsonObject

        val res = ResponseParser.parseSearchContinuation(root, "tum hi ho")
        assertEquals(listOf("VID9", "VID2"), res.songs.map { it.id })
        assertEquals("NEXT_TOKEN", res.continuation)
    }

    @Test
    fun shelfContinuation_tokenExtractedFromInitialResponse() {
        val root = json.parseToJsonElement(
            searchRoot(
                """{"musicShelfRenderer": {
                    "title": {"runs": [{"text": "Songs"}]},
                    "contents": [${songItem("VID1", "Something Else", "Other Artist", "3:30")}],
                    "continuations": [{"nextContinuationData": {"continuation": "TOKEN_1"}}]
                }}"""
            )
        ).jsonObject

        val res = ResponseParser.parseSearch(root, "something else")
        assertEquals("TOKEN_1", res.continuation)
    }

    @Test
    fun explicitBadge_setsExplicitOnlyFromMusicExplicitBadge_notTitle() {
        val root = json.parseToJsonElement(
            searchRoot(
                """{"musicShelfRenderer": {
                    "title": {"runs": [{"text": "Songs"}]},
                    "contents": [
                        {"musicResponsiveListItemRenderer": {
                            "flexColumns": [
                                {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": "Clean Title"}]}}},
                                {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": "Song • Artist • 3:00"}]}}}
                            ],
                            "badges": [{"musicInlineBadgeRenderer": {"icon": {"iconType": "MUSIC_EXPLICIT_BADGE"}}}],
                            "thumbnail": {"thumbnails": [{"url": "https://img/E1"}]},
                            "navigationEndpoint": {"watchEndpoint": {"videoId": "E1"}}
                        }},
                        ${songItem("C1", "Explicit Word In Title", "Artist", "3:00")}
                    ]
                }}"""
            )
        ).jsonObject

        val res = ResponseParser.parseSearch(root, "test")
        assertTrue(res.songs.first { it.id == "E1" }.explicit)
        assertTrue(!res.songs.first { it.id == "C1" }.explicit)
    }
}
