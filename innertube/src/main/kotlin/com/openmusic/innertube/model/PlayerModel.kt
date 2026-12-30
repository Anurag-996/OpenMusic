package com.openmusic.innertube.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Request body for the InnerTube `player` endpoint.
 *
 * @property context Client context metadata.
 * @property videoId Target video ID.
 * @property playlistId Optional playlist context.
 * @property playbackContext Playback flags including signature timestamp.
 * @property contentCheckOk Content confirmation flag.
 * @property racyCheckOk Mature content confirmation flag.
 * @property serviceIntegrityDimensions Attestation tokens (e.g. PO token).
 */
@Serializable
data class PlayerRequestBody(
    val context: InnerTubeContext,
    val videoId: String,
    val playlistId: String? = null,
    val playbackContext: PlaybackContext? = null,
    val contentCheckOk: Boolean = true,
    val racyCheckOk: Boolean = true,
    val serviceIntegrityDimensions: ServiceIntegrityDimensions? = null
) {
    /**
     * Playback context container.
     */
    @Serializable
    data class PlaybackContext(
        val contentPlaybackContext: ContentPlaybackContext
    ) {
        /**
         * Specific content playback preferences.
         */
        @Serializable
        data class ContentPlaybackContext(
            val signatureTimestamp: Int? = null,
            val html5Preference: String = "HTML5_PREF_WANTS"
        )
    }

    /**
     * Service integrity dimensions including Web PO token.
     */
    @Serializable
    data class ServiceIntegrityDimensions(
        val poToken: String? = null
    )
}

/**
 * Parsed response from the InnerTube `player` endpoint.
 *
 * @property playabilityStatus Playability status and reason.
 * @property videoDetails Video title, channel, duration, and artwork.
 * @property streamingData Available media formats and streams.
 * @property playerConfig Audio configuration and loudness normalization values.
 */
@Serializable
data class PlayerResponse(
    val playabilityStatus: PlayabilityStatus,
    val videoDetails: VideoDetails? = null,
    val streamingData: StreamingData? = null,
    val playerConfig: PlayerConfig? = null
) {
    /**
     * Playability status info returned by YouTube.
     *
     * @property status Status code string (e.g. "OK", "UNPLAYABLE", "LOGIN_REQUIRED").
     * @property reason Human-readable failure explanation.
     * @property playableInEmbed Whether video can be played embedded.
     */
    @Serializable
    data class PlayabilityStatus(
        val status: String,
        val reason: String? = null,
        val playableInEmbed: Boolean? = null
    ) {
        /** Returns `true` if playback is permitted. */
        val isOk: Boolean get() = status.equals("OK", ignoreCase = true)
    }

    /**
     * Video metadata including author, channel ID, length, and thumbnails.
     */
    @Serializable
    data class VideoDetails(
        val videoId: String,
        val title: String? = null,
        val lengthSeconds: String? = null,
        val channelId: String? = null,
        val isOwnerViewing: Boolean? = null,
        val isCrawlable: Boolean? = null,
        val thumbnail: ThumbnailSet? = null,
        val author: String? = null,
        val isPrivate: Boolean? = null,
        val isLiveContent: Boolean? = null
    ) {
        /**
         * Set of thumbnails at different resolutions.
         */
        @Serializable
        data class ThumbnailSet(
            val thumbnails: List<ThumbnailItem> = emptyList()
        ) {
            /**
             * A single thumbnail variant.
             */
            @Serializable
            data class ThumbnailItem(
                val url: String,
                val width: Int? = null,
                val height: Int? = null
            )
        }
    }

    /**
     * Streaming data containing direct or ciphered audio/video stream formats.
     *
     * @property expiresInSeconds Format URL lifetime in seconds.
     * @property formats Combined audio+video muxed stream formats.
     * @property adaptiveFormats Adaptive separate audio-only and video-only stream formats.
     */
    @Serializable
    data class StreamingData(
        val expiresInSeconds: Int? = null,
        val formats: List<Format> = emptyList(),
        val adaptiveFormats: List<Format> = emptyList()
    ) {
        /**
         * A single audio or video media stream format description.
         *
         * @property itag Unique format identifier.
         * @property url Direct playable URL (if unciphered).
         * @property mimeType Container MIME type and codec string.
         * @property bitrate Bitrate in bps.
         * @property signatureCipher Obfuscated signature cipher string requiring deciphering.
         * @property cipher Legacy cipher property.
         */
        @Serializable
        data class Format(
            val itag: Int,
            val url: String? = null,
            val mimeType: String,
            val bitrate: Long = 0,
            val averageBitrate: Long? = null,
            val contentLength: Long? = null,
            val audioQuality: String? = null,
            val audioSampleRate: String? = null,
            val audioChannels: Int? = null,
            val signatureCipher: String? = null,
            val cipher: String? = null,
            val loudnessDb: Double? = null
        ) {
            /** Whether this format is an audio stream. */
            val isAudio: Boolean
                get() = mimeType.startsWith("audio/")

            /** Whether this format is a video stream. */
            val isVideo: Boolean
                get() = mimeType.startsWith("video/")

            /** Resolves the raw cipher parameter string from either property name. */
            val resolvedCipherString: String?
                get() = signatureCipher ?: cipher
        }
    }

    /**
     * Player configuration including loudness normalization data.
     */
    @Serializable
    data class PlayerConfig(
        val audioConfig: AudioConfig? = null
    ) {
        /**
         * Audio loudness configuration.
         */
        @Serializable
        data class AudioConfig(
            val loudnessDb: Double? = null,
            val perceptualLoudnessDb: Double? = null
        )
    }
}
