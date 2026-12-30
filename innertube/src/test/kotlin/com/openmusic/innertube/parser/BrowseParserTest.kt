package com.openmusic.innertube.parser

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Album/playlist detail parsing: track rows without their own thumbnail
 * inherit the header artwork instead of ending up imageless.
 */
class BrowseParserTest {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    @Test
    fun albumTracks_inheritHeaderArtwork() {
        val root = json.parseToJsonElement(
            """{
                "header": {"musicDetailHeaderRenderer": {
                    "title": {"runs": [{"text": "After Hours"}]},
                    "subtitle": {"runs": [{"text": "Prisman"}]},
                    "thumbnail": {"thumbnails": [{"url": "https://img/header"}]}
                }},
                "contents": {"sectionListRenderer": {"contents": [{
                    "musicShelfRenderer": {
                        "title": {"runs": [{"text": "Tracks"}]},
                        "contents": [{
                            "musicResponsiveListItemRenderer": {
                                "flexColumns": [
                                    {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": "Dreamscape"}]}}},
                                    {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": "Song"}, {"text": " • "}, {"text": "Prisman"}, {"text": " • "}, {"text": "1:19"}]}}}
                                ],
                                "navigationEndpoint": {"watchEndpoint": {"videoId": "VID1"}}
                            }
                        }]
                    }
                }]}}
            }"""
        ).jsonObject

        val album = ResponseParser.parseAlbumOrPlaylist(root)!!
        assertEquals("https://img/header", album.thumbnail)
        assertEquals(1, album.songs.size)
        assertEquals("https://img/header", album.songs.first().thumbnail)
    }
}
