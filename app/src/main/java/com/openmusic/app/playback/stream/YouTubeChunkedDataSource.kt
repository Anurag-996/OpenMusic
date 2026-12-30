package com.openmusic.app.playback.stream

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceException
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.HttpUtil
import timber.log.Timber
import java.io.IOException
import kotlin.math.min

/**
 * [DataSource] that transparently slices unbounded media reads into bounded HTTP
 * byte-range chunks (`Range: bytes=start-end`).
 *
 * YouTube's web CDN (`c=WEB_REMIX` / `c=WEB`) frequently rejects full-file un-ranged
 * `GET` requests with HTTP `403 Forbidden` while serving `206 Partial Content` cleanly
 * for ranged chunk requests. Wrapping [upstreamFactory] here lets ExoPlayer issue standard
 * ranged requests across progressive/adaptive streams without cutting off playback early.
 */
@UnstableApi
class YouTubeChunkedDataSource private constructor(
    private val upstream: DataSource,
    private val chunkSizeBytes: Long
) : BaseDataSource(/* isNetwork = */ true) {

    class Factory(
        private val upstreamFactory: DataSource.Factory,
        private val chunkSizeBytes: Long = DEFAULT_CHUNK_SIZE_BYTES
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource {
            return YouTubeChunkedDataSource(
                upstream = upstreamFactory.createDataSource(),
                chunkSizeBytes = chunkSizeBytes
            )
        }
    }

    companion object {
        const val DEFAULT_CHUNK_SIZE_BYTES: Long = 512L * 1024L
    }

    private var baseDataSpec: DataSpec? = null
    private var currentPosition: Long = 0L
    private var remainingRequested: Long = C.LENGTH_UNSET.toLong()
    private var knownTotalLength: Long = C.LENGTH_UNSET.toLong()
    private var bytesRemainingInChunk: Long = 0L
    private var currentChunkRequestedBytes: Long = 0L
    private var currentChunkBytesRead: Long = 0L
    private var singleResponsePassthrough: Boolean = false
    private var upstreamOpened: Boolean = false
    private var opened: Boolean = false

    override fun open(dataSpec: DataSpec): Long {
        baseDataSpec = dataSpec
        currentPosition = dataSpec.position
        remainingRequested = dataSpec.length
        knownTotalLength = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
            dataSpec.position + dataSpec.length
        } else {
            C.LENGTH_UNSET.toLong()
        }
        bytesRemainingInChunk = 0L
        currentChunkRequestedBytes = 0L
        currentChunkBytesRead = 0L
        singleResponsePassthrough = false

        transferInitializing(dataSpec)

        if (dataSpec.length == 0L) {
            opened = true
            transferStarted(dataSpec)
            return 0L
        }

        val firstChunkOpenedBytes = openChunk(isFirstChunk = true)
        opened = true
        transferStarted(dataSpec)

        return when {
            singleResponsePassthrough -> firstChunkOpenedBytes
            knownTotalLength != C.LENGTH_UNSET.toLong() -> {
                val available = (knownTotalLength - dataSpec.position).coerceAtLeast(0L)
                if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
                    min(dataSpec.length, available)
                } else {
                    available
                }
            }
            dataSpec.length != C.LENGTH_UNSET.toLong() -> dataSpec.length
            else -> C.LENGTH_UNSET.toLong()
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0

        while (true) {
            if (remainingRequested == 0L) {
                return C.RESULT_END_OF_INPUT
            }
            if (!singleResponsePassthrough &&
                knownTotalLength != C.LENGTH_UNSET.toLong() &&
                currentPosition >= knownTotalLength
            ) {
                return C.RESULT_END_OF_INPUT
            }

            if (!upstreamOpened || (!singleResponsePassthrough && bytesRemainingInChunk == 0L)) {
                closeUpstreamQuietly()
                val nextBytes = openChunk(isFirstChunk = false)
                if (nextBytes == 0L) {
                    return C.RESULT_END_OF_INPUT
                }
            }

            val toRead = if (bytesRemainingInChunk != C.LENGTH_UNSET.toLong()) {
                min(length.toLong(), bytesRemainingInChunk).toInt()
            } else {
                length
            }

            val read = upstream.read(buffer, offset, toRead)
            if (read == C.RESULT_END_OF_INPUT) {
                if (singleResponsePassthrough) {
                    return C.RESULT_END_OF_INPUT
                }
                // Server ended early within a chunk (actual end of stream).
                if (currentChunkBytesRead < currentChunkRequestedBytes) {
                    closeUpstreamQuietly()
                    return C.RESULT_END_OF_INPUT
                }
                bytesRemainingInChunk = 0L
                continue
            }

            currentPosition += read
            currentChunkBytesRead += read
            if (bytesRemainingInChunk != C.LENGTH_UNSET.toLong()) {
                bytesRemainingInChunk = (bytesRemainingInChunk - read).coerceAtLeast(0L)
            }
            if (remainingRequested != C.LENGTH_UNSET.toLong()) {
                remainingRequested = (remainingRequested - read).coerceAtLeast(0L)
            }
            bytesTransferred(read)
            return read
        }
    }

    override fun getUri(): Uri? = upstream.uri ?: baseDataSpec?.uri

    override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders

    override fun close() {
        baseDataSpec = null
        closeUpstreamQuietly()
        if (opened) {
            opened = false
            transferEnded()
        }
    }

    @Throws(IOException::class)
    private fun openChunk(isFirstChunk: Boolean): Long {
        val spec = baseDataSpec ?: return 0L

        var nextLength = chunkSizeBytes
        if (remainingRequested != C.LENGTH_UNSET.toLong()) {
            nextLength = min(nextLength, remainingRequested)
        }
        if (knownTotalLength != C.LENGTH_UNSET.toLong()) {
            val left = (knownTotalLength - currentPosition).coerceAtLeast(0L)
            nextLength = min(nextLength, left)
        }
        if (nextLength <= 0L) {
            return 0L
        }

        val chunkSpec = spec.buildUpon()
            .setPosition(currentPosition)
            .setLength(nextLength)
            .build()

        val openedBytes = try {
            upstream.open(chunkSpec)
        } catch (e: HttpDataSource.InvalidResponseCodeException) {
            if (!isFirstChunk && e.responseCode == 416) {
                return 0L
            }
            Timber.tag("OM-Stream").w(
                "Chunk open failed: HTTP %d at range=%d-%d (knownTotal=%d, first=%b)",
                e.responseCode,
                currentPosition,
                currentPosition + nextLength - 1,
                knownTotalLength,
                isFirstChunk
            )
            throw e
        } catch (e: DataSourceException) {
            if (!isFirstChunk && e.reason == PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE) {
                return 0L
            }
            throw e
        }

        upstreamOpened = true
        currentChunkRequestedBytes = nextLength
        currentChunkBytesRead = 0L

        val contentRangeHeader = upstream.responseHeaders.entries
            .firstOrNull { it.key.equals("Content-Range", ignoreCase = true) }
            ?.value
            ?.firstOrNull()

        if (contentRangeHeader != null) {
            val docSize = HttpUtil.getDocumentSize(contentRangeHeader)
            if (docSize != C.LENGTH_UNSET.toLong() && knownTotalLength == C.LENGTH_UNSET.toLong()) {
                knownTotalLength = docSize
            }
            bytesRemainingInChunk = if (openedBytes != C.LENGTH_UNSET.toLong()) openedBytes else nextLength
        } else {
            // Upstream returned a full non-ranged response (e.g., 200 OK).
            singleResponsePassthrough = true
            bytesRemainingInChunk = openedBytes
        }

        return bytesRemainingInChunk
    }

    private fun closeUpstreamQuietly() {
        if (upstreamOpened) {
            upstreamOpened = false
            runCatching { upstream.close() }
        }
    }
}
