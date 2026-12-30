package com.openmusic.innertube.parser

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PlaybackParserTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun parseLyrics_parsesAndroidMusicTimedLyricsData() {
        val raw = """
            {
              "contents": {
                "elementRenderer": {
                  "newElement": {
                    "type": {
                      "componentType": {
                        "model": {
                          "timedLyricsModel": {
                            "lyricsData": {
                              "timedLyricsData": [
                                {
                                  "lyricLine": "Second line",
                                  "cueRange": {
                                    "startTimeMilliseconds": "12500",
                                    "endTimeMilliseconds": "15500"
                                  }
                                },
                                {
                                  "lyricLine": "First line",
                                  "cueRange": {
                                    "startTimeMilliseconds": "4200",
                                    "endTimeMilliseconds": "8000"
                                  }
                                }
                              ]
                            }
                          }
                        }
                      }
                    }
                  }
                }
              }
            }
        """.trimIndent()

        val parsed = PlaybackParser.parseLyrics(json.parseToJsonElement(raw).jsonObject)
        assertNotNull(parsed)
        val synced = parsed!!.syncedLyrics
        assertNotNull(synced)
        assertEquals(2, synced!!.size)
        assertEquals(4_200L, synced[0].timeMs)
        assertEquals("First line", synced[0].text)
        assertEquals(12_500L, synced[1].timeMs)
        assertEquals("Second line", synced[1].text)
        assertEquals("First line\nSecond line", parsed.plainLyrics)
    }

    @Test
    fun parseLyrics_supportsBadgedRunsAndPlainFallback() {
        val badged = """
            {
              "timedLyricsData": [
                {
                  "badgedLyrics": {
                    "runs": [{ "text": "Hello " }, { "text": "world" }]
                  },
                  "startTimeMs": 3100
                }
              ]
            }
        """.trimIndent()
        val parsedBadged = PlaybackParser.parseLyrics(json.parseToJsonElement(badged).jsonObject)
        assertEquals(1, parsedBadged?.syncedLyrics?.size)
        assertEquals(3_100L, parsedBadged?.syncedLyrics?.first()?.timeMs)
        assertEquals("Hello world", parsedBadged?.syncedLyrics?.first()?.text)

        val plain = """
            {
              "musicDescriptionShelfRenderer": {
                "description": {
                  "runs": [{ "text": "Plain verse line" }]
                }
              }
            }
        """.trimIndent()
        val parsedPlain = PlaybackParser.parseLyrics(json.parseToJsonElement(plain).jsonObject)
        assertNull(parsedPlain?.syncedLyrics)
        assertEquals("Plain verse line", parsedPlain?.plainLyrics)
    }
}
