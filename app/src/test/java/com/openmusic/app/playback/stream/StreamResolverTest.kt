package com.openmusic.app.playback.stream

import com.openmusic.app.playback.cipher.CipherService
import com.openmusic.app.playback.cipher.PoTokenPair
import com.openmusic.innertube.client.InnerTubeClient
import com.openmusic.innertube.client.YouTubeClientConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.util.concurrent.atomic.AtomicBoolean
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamResolverTest {

    private class FakeCipherService : CipherService {
        var nTransformCalls = 0
        var refreshCalls = 0
        var lastSessionId: String? = null
        override val lastUsedPlayerHash: String? = null

        override suspend fun getSignatureTimestamp(): Int = 20800

        override suspend fun deobfuscateStreamUrl(signatureCipher: String, videoId: String): String =
            "https://cdn.example.com/videoplayback?n=rawN&id=$videoId"

        override suspend fun transformNParam(streamUrl: String): String {
            nTransformCalls++
            return streamUrl.replace("n=rawN", "n=transformedN")
        }

        override suspend fun getPoTokens(videoId: String, sessionId: String): PoTokenPair {
            lastSessionId = sessionId
            return PoTokenPair(playerRequestPoToken = "sessionPot", streamingDataPoToken = "videoPot")
        }

        override suspend fun prewarm() = Unit

        override suspend fun refreshAfterStreamRejection(): Boolean {
            refreshCalls++
            return false
        }
    }

    private fun okPlayerJson(streamUrl: String, contentLength: Long = 3_500_000L): String = """
        {
          "playabilityStatus": {"status": "OK"},
          "streamingData": {
            "expiresInSeconds": 21540,
            "adaptiveFormats": [
              {
                "itag": 251,
                "url": "$streamUrl",
                "mimeType": "audio/webm; codecs=\"opus\"",
                "bitrate": 140000,
                "contentLength": $contentLength
              }
            ]
          }
        }
    """.trimIndent()

    private fun httpResponse(
        chain: Interceptor.Chain,
        code: Int,
        body: String = "",
        mediaType: String = "application/json"
    ): Response = Response.Builder()
        .request(chain.request())
        .protocol(Protocol.HTTP_1_1)
        .code(code)
        .message(if (code in 200..299) "OK" else "Error")
        .body(body.toResponseBody(mediaType.toMediaType()))
        .build()

    @Test
    fun `visionOS preserves raw URL without n-transform and falls back to 1_03 when 1_02 fails`() = runBlocking {
        val playerCalls = mutableListOf<Pair<String, String>>()
        val interceptor = Interceptor { chain ->
            val req = chain.request()
            val url = req.url.toString()
            when {
                url.contains("/youtubei/v1/player") -> {
                    val clientName = req.header("X-YouTube-Client-Name").orEmpty()
                    val clientVersion = req.header("X-YouTube-Client-Version").orEmpty()
                    playerCalls += clientName to clientVersion
                    if (clientVersion == "1.02") {
                        httpResponse(
                            chain,
                            400,
                            """{"error":{"code":400,"message":"FAILED_PRECONDITION"}}"""
                        )
                    } else {
                        httpResponse(chain, 200, okPlayerJson("https://cdn.example.com/vision103?n=rawN"))
                    }
                }
                url.startsWith("https://cdn.example.com/") -> {
                    httpResponse(chain, 206, "ok", "audio/webm")
                }
                else -> httpResponse(chain, 404)
            }
        }

        val okHttp = OkHttpClient.Builder().addInterceptor(interceptor).build()
        val innerTube = InnerTubeClient(okHttp).apply { visitorData = "CgtTestVisitor%3D%3D" }
        val cipher = FakeCipherService()
        val resolver = StreamResolver(innerTube, cipher)

        val resolved = resolver.resolveStream("vid123")

        assertEquals(YouTubeClientConfig.VISIONOS.clientName, resolved.clientUsed)
        assertEquals("VISIONOS:1.03", resolved.clientKey)
        assertEquals("https://cdn.example.com/vision103?n=rawN", resolved.streamUrl)
        assertEquals(0, cipher.nTransformCalls)
        assertTrue(playerCalls.contains("101" to "1.02"))
        assertTrue(playerCalls.contains("101" to "1.03"))

        // Excluding the newly-failed 1.03 client still allows 1.01 without skipping it as "VISIONOS".
        resolver.markClientFailed("vid123", resolved.clientKey)
        val retryResolved = resolver.resolveStream("vid123", excludeFailed = true)
        assertEquals("VISIONOS:1.01", retryResolved.clientKey)
    }

    @Test
    fun `probe rejects client whose CDN 206s initial window but 403s past 1 MiB`() = runBlocking {
        val interceptor = Interceptor { chain ->
            val req = chain.request()
            val url = req.url.toString()
            when {
                url.contains("/youtubei/v1/player") -> {
                    val clientVersion = req.header("X-YouTube-Client-Version").orEmpty()
                    val streamUrl = when (clientVersion) {
                        "1.02" -> "https://cdn.example.com/gated?n=rawN"
                        "1.03" -> "https://cdn.example.com/full?n=rawN"
                        else -> "https://cdn.example.com/fallback?n=rawN"
                    }
                    httpResponse(chain, 200, okPlayerJson(streamUrl, contentLength = 3_500_000L))
                }
                url.startsWith("https://cdn.example.com/gated") -> {
                    val range = req.header("Range").orEmpty()
                    if (range.startsWith("bytes=1048576-") || range.startsWith("bytes=1572864-")) {
                        httpResponse(chain, 403)
                    } else {
                        httpResponse(chain, 206, "init", "audio/webm")
                    }
                }
                url.startsWith("https://cdn.example.com/full") -> {
                    httpResponse(chain, 206, "ok", "audio/webm")
                }
                else -> httpResponse(chain, 404)
            }
        }

        val okHttp = OkHttpClient.Builder().addInterceptor(interceptor).build()
        val innerTube = InnerTubeClient(okHttp).apply { visitorData = "CgtTestVisitor%3D%3D" }
        val resolver = StreamResolver(innerTube, FakeCipherService())

        val resolved = resolver.resolveStream("vidGate")

        assertEquals("VISIONOS:1.03", resolved.clientKey)
        assertFalse(resolved.streamUrl.contains("/gated"))
    }

    @Test
    fun `cancelling resolveStream rethrows CancellationException without marking client failed or refreshing cipher`() = runBlocking {
        val cancelOnFirstRequest = AtomicBoolean(true)
        val playerCalls = mutableListOf<String>()
        var caughtError: Throwable? = null
        lateinit var job: Job

        val interceptor = Interceptor { chain ->
            val req = chain.request()
            val url = req.url.toString()
            when {
                url.contains("/youtubei/v1/player") -> {
                    val clientVersion = req.header("X-YouTube-Client-Version").orEmpty()
                    synchronized(playerCalls) { playerCalls += clientVersion }
                    if (cancelOnFirstRequest.compareAndSet(true, false)) {
                        job.cancel()
                    }
                    httpResponse(chain, 200, okPlayerJson("https://cdn.example.com/ok"))
                }
                url.startsWith("https://cdn.example.com/") -> {
                    httpResponse(chain, 206, "ok", "audio/webm")
                }
                else -> httpResponse(chain, 404)
            }
        }

        val okHttp = OkHttpClient.Builder().addInterceptor(interceptor).build()
        val innerTube = InnerTubeClient(okHttp).apply { visitorData = "CgtTestVisitor%3D%3D" }
        val cipher = FakeCipherService()
        val resolver = StreamResolver(innerTube, cipher)

        job = launch(start = CoroutineStart.LAZY) {
            try {
                resolver.resolveStream("vidCancel")
            } catch (e: Throwable) {
                caughtError = e
                throw e
            }
        }
        job.start()
        job.join()

        assertTrue(job.isCancelled)
        assertTrue(
            "Expected CancellationException but got $caughtError",
            caughtError is CancellationException
        )
        assertEquals(listOf("1.02"), playerCalls)
        assertEquals(0, cipher.refreshCalls)

        // Confirm the cancelled client was not poisoned on the 5-minute cooldown.
        val afterCancel = resolver.resolveStream("vidCancel", excludeFailed = true)
        assertEquals("VISIONOS:1.02", afterCancel.clientKey)
    }

    @Test
    fun `visionOS rotates poisoned visitorData on 403 past free window and recovers cleanly`() = runBlocking {
        val visitorCounter = java.util.concurrent.atomic.AtomicInteger(0)
        val seenVisitorHeaders = mutableListOf<String?>()
        val interceptor = Interceptor { chain ->
            val req = chain.request()
            val url = req.url.toString()
            when {
                url.contains("/youtubei/v1/visitor_id") -> {
                    val id = visitorCounter.incrementAndGet()
                    httpResponse(
                        chain,
                        200,
                        """{"responseContext":{"visitorData":"CgtFreshVisitor$id%3D%3D"}}"""
                    )
                }
                url.contains("/youtubei/v1/player") -> {
                    val vd = req.header("X-Goog-Visitor-Id")
                    synchronized(seenVisitorHeaders) { seenVisitorHeaders += vd }
                    val streamUrl = if (vd?.contains("Visitor1") == true) {
                        "https://cdn.example.com/poisoned"
                    } else {
                        "https://cdn.example.com/healthy"
                    }
                    httpResponse(chain, 200, okPlayerJson(streamUrl, contentLength = 3_500_000L))
                }
                url.startsWith("https://cdn.example.com/poisoned") -> {
                    val range = req.header("Range").orEmpty()
                    if (range.startsWith("bytes=1572864-") || range.startsWith("bytes=1048576-")) {
                        httpResponse(chain, 403)
                    } else {
                        httpResponse(chain, 206, "init", "audio/webm")
                    }
                }
                url.startsWith("https://cdn.example.com/healthy") -> {
                    httpResponse(chain, 206, "ok", "audio/webm")
                }
                else -> httpResponse(chain, 404)
            }
        }

        val okHttp = OkHttpClient.Builder().addInterceptor(interceptor).build()
        val innerTube = InnerTubeClient(okHttp).apply { visitorData = "CgtBrowseVisitor%3D%3D" }
        val resolver = StreamResolver(innerTube, FakeCipherService())

        val resolved = resolver.resolveStream("vidRotate")

        assertEquals("VISIONOS:1.02", resolved.clientKey)
        assertEquals("https://cdn.example.com/healthy", resolved.streamUrl)
        assertEquals(2, visitorCounter.get())
        assertEquals("CgtBrowseVisitor%3D%3D", innerTube.visitorData)
        assertTrue(seenVisitorHeaders.any { it == "CgtFreshVisitor1%3D%3D" })
        assertTrue(seenVisitorHeaders.any { it == "CgtFreshVisitor2%3D%3D" })
    }
}
