package com.openmusic.app.playback.stream

import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * Resolved streaming media metadata ready for ExoPlayer playback.
 *
 * @property videoId YouTube video identifier.
 * @property streamUrl Fully deciphered direct playback URL.
 * @property itag Format identifier code.
 * @property mimeType Media MIME container type (e.g. "audio/mp4", "audio/webm").
 * @property bitrate Audio bitrate in bits per second.
 * @property expiresInSeconds Stream URL expiration period in seconds.
 * @property clientUsed InnerTube client profile used to extract the stream.
 */
data class StreamInfo(
    val videoId: String,
    val streamUrl: String,
    val itag: Int,
    val mimeType: String,
    val bitrate: Long,
    val expiresInSeconds: Int,
    val clientUsed: String,
    val userAgent: String = "",
    val origin: String? = null,
    val referer: String? = null,
    val contentLength: Long? = null,
    val clientKey: String = clientUsed
)

/**
 * Categorized classifications of failures encountered during stream resolution.
 */
sealed class StreamErrorType {
    /** Failed to resolve hostname via system or resilient DNS resolvers. */
    object DnsFailure : StreamErrorType()

    /** Network interface disconnected or socket connection refused. */
    object NetworkUnavailable : StreamErrorType()

    /** Network socket or read timeout exceeded. */
    object Timeout : StreamErrorType()

    /** Non-200 HTTP response returned by InnerTube. */
    data class HttpFailure(val code: Int) : StreamErrorType()

    /** Video is blocked, unplayable, age-restricted, or country-gated. */
    data class PlayabilityFailure(val reason: String, val status: String? = null) : StreamErrorType()

    /** No compatible or playable audio stream formats were found in the response. */
    object NoPlayableFormats : StreamErrorType()

    /** Uncategorized failure. */
    object Unknown : StreamErrorType()
}

/**
 * Exception thrown when InnerTube reports a non-OK playability status (e.g. UNPLAYABLE, LOGIN_REQUIRED).
 *
 * @property reason Human-readable playability error reason.
 * @property status Raw playability status string from YouTube.
 */
class PlayabilityException(
    val reason: String,
    val status: String? = null
) : Exception("Playability error: $reason (status=$status)")

/**
 * Exception thrown when stream resolution fails across all attempted client configurations.
 *
 * @property message Descriptive failure message.
 * @property cause Underlying exception trigger.
 * @property errorType Categorized classification of the root cause.
 */
class StreamResolutionException(
    message: String,
    cause: Throwable? = null,
    val errorType: StreamErrorType = categorizeCause(cause)
) : Exception(message, cause) {
    companion object {
        /**
         * Inspects an underlying throwable to classify it into a known [StreamErrorType].
         *
         * @param cause The root cause exception.
         * @return Categorized [StreamErrorType].
         */
        fun categorizeCause(cause: Throwable?): StreamErrorType {
            return when (cause) {
                is UnknownHostException -> StreamErrorType.DnsFailure
                is ConnectException -> StreamErrorType.NetworkUnavailable
                is SocketTimeoutException -> StreamErrorType.Timeout
                is PlayabilityException -> StreamErrorType.PlayabilityFailure(cause.reason, cause.status)
                else -> StreamErrorType.Unknown
            }
        }
    }
}
