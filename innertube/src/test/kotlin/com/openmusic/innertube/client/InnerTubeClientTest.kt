package com.openmusic.innertube.client

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class InnerTubeClientTest {

    private val client = InnerTubeClient()

    @Test
    fun parseSwJsData_extractsVisitorDataAndClientVersion() {
        val sample = """
            )]}'

            [["yt.sw.adr",null,[[["en-GB","IN",null,"203.0.113.10",null,null,null,null,null,null,null,"","","CgtMYm51QlVjNzdhay%3D%3D","Mozilla/5.0",67,"1.20261213.16.00","Windows"]],"AIzaDummyKey",null,null,"","token","CgtMYm51QlVjNzdhay%3D%3D"],"V86f3a301||"]]
        """.trimIndent()

        val (visitorData, clientVersion) = client.parseSwJsData(sample)

        assertEquals("CgtMYm51QlVjNzdhay%3D%3D", visitorData)
        assertEquals("1.20261213.16.00", clientVersion)
    }

    @Test
    fun parseSwJsData_fallsBackToPayloadSlotSixWhenClientInfoShort() {
        val sample = """
            )]}'
            [["yt.sw.adr",null,[[["en-US"]],null,null,null,null,null,"CgtFallbackToken%3D%3D"]]]
        """.trimIndent()

        val (visitorData, clientVersion) = client.parseSwJsData(sample)

        assertEquals("CgtFallbackToken%3D%3D", visitorData)
        assertNull(clientVersion)
    }

    @Test
    fun parseSwJsData_returnsNullsOnMalformedPayload() {
        val (visitorData, clientVersion) = client.parseSwJsData("not json at all")

        assertNull(visitorData)
        assertNull(clientVersion)
    }

    @Test
    fun buildContext_omitsClientScreenByDefaultAndIncludesWhenRequested() {
        val nonPlayer = client.buildContext(YouTubeClientConfig.WEB_REMIX)
        val player = client.buildContext(YouTubeClientConfig.WEB_REMIX, includeClientScreen = true)

        assertNull(nonPlayer.client.clientScreen)
        assertEquals("WATCH", player.client.clientScreen)
    }
}
