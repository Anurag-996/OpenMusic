package com.openmusic.innertube.client

import kotlinx.serialization.Serializable

/**
 * Configuration persona defining headers, client identifiers, and platform attributes
 * sent to YouTube InnerTube endpoints.
 *
 * InnerTube returns different responses, format availability, and playability statuses depending
 * on which client identity is emulated.
 *
 * @property clientName Canonical YouTube client name (e.g. "WEB_REMIX", "VISIONOS").
 * @property clientVersion Version string associated with this client.
 * @property clientScreen Screen identifier (e.g. "WATCH").
 * @property deviceMake Device manufacturer brand name.
 * @property deviceModel Device hardware model name.
 * @property osName Operating system name.
 * @property osVersion Operating system version.
 * @property platform Client platform category (e.g. "DESKTOP", "TV").
 * @property userAgent User-Agent header string.
 * @property referer HTTP Referer header string.
 * @property origin HTTP Origin header string.
 * @property useWebPoTokens Whether Proof of Origin (PO) tokens should be attached to player requests.
 * @property loginRequired Whether this client persona requires an active authentication session.
 * @property loginSupported Whether authenticated cookies should be attached for this client persona.
 * @property useWebUrlTransforms Whether web cipher n-parameter transforms should be applied to stream URLs.
 */
@Serializable
data class YouTubeClientConfig(
    val clientName: String,
    val clientId: String = "67",
    val clientVersion: String,
    val clientScreen: String? = null,
    val deviceMake: String? = null,
    val deviceModel: String? = null,
    val osName: String? = null,
    val osVersion: String? = null,
    val androidSdkVersion: Int? = null,
    val platform: String = "DESKTOP",
    val userAgent: String,
    val referer: String? = null,
    val origin: String? = null,
    val apiBaseUrl: String = "https://music.youtube.com/youtubei/v1",
    val useWebPoTokens: Boolean = false,
    val usePlaybackContext: Boolean = true,
    val loginRequired: Boolean = false,
    val loginSupported: Boolean = true,
    val useWebUrlTransforms: Boolean = false
) {
    companion object {
        /** Modern Desktop Firefox User-Agent string. */
        const val USER_AGENT_WEB =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0"

        /** Mobile Android Chrome User-Agent string for MWEB playback. */
        const val USER_AGENT_MOBILE_WEB =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

        /** Apple Vision Pro Safari User-Agent string. */
        const val USER_AGENT_VISIONOS =
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/26.0 Safari/605.1.15"

        /**
         * Standard YouTube Desktop Web client persona.
         */
        val WEB = YouTubeClientConfig(
            clientName = "WEB",
            clientId = "1",
            clientVersion = "2.20260210.01.00",
            clientScreen = "WATCH",
            platform = "DESKTOP",
            userAgent = USER_AGENT_WEB,
            referer = "https://www.youtube.com/",
            origin = "https://www.youtube.com",
            apiBaseUrl = "https://www.youtube.com/youtubei/v1",
            useWebPoTokens = true,
            usePlaybackContext = true,
            useWebUrlTransforms = true
        )

        /**
         * Mobile YouTube Web client persona.
         */
        val MWEB = YouTubeClientConfig(
            clientName = "MWEB",
            clientId = "2",
            clientVersion = "2.20260210.01.00",
            clientScreen = "WATCH",
            platform = "MOBILE",
            userAgent = USER_AGENT_MOBILE_WEB,
            referer = "https://m.youtube.com/",
            origin = "https://m.youtube.com",
            apiBaseUrl = "https://m.youtube.com/youtubei/v1",
            useWebPoTokens = true,
            usePlaybackContext = true,
            useWebUrlTransforms = true
        )

        /**
         * YouTube Music Desktop Web client persona.
         * Primary client used for music browsing, search, and web playback.
         */
        val WEB_REMIX = YouTubeClientConfig(
            clientName = "WEB_REMIX",
            clientId = "67",
            clientVersion = "1.20260707.12.00",
            clientScreen = "WATCH",
            platform = "DESKTOP",
            userAgent = USER_AGENT_WEB,
            referer = "https://music.youtube.com/",
            origin = "https://music.youtube.com",
            apiBaseUrl = "https://music.youtube.com/youtubei/v1",
            useWebPoTokens = true,
            usePlaybackContext = true,
            useWebUrlTransforms = true
        )

        /**
         * YouTube Music Android client persona.
         * Returns time-synced `timedLyricsData` for lyrics browse IDs (`MPLYt_...`).
         */
        val ANDROID_MUSIC = YouTubeClientConfig(
            clientName = "ANDROID_MUSIC",
            clientId = "21",
            clientVersion = "7.21.50",
            osName = "Android",
            osVersion = "14",
            androidSdkVersion = 34,
            platform = "MOBILE",
            userAgent = "com.google.android.apps.youtube.music/7.21.50 (Linux; U; Android 14; en_US) gzip",
            apiBaseUrl = "https://music.youtube.com/youtubei/v1",
            useWebPoTokens = false,
            usePlaybackContext = false,
            loginSupported = false
        )

        /**
         * Android VR (Quest 3) client persona.
         * Serves direct adaptive audio formats without requiring web BotGuard PoTokens.
         */
        val ANDROID_VR = YouTubeClientConfig(
            clientName = "ANDROID_VR",
            clientId = "28",
            clientVersion = "1.71.26",
            deviceMake = "Oculus",
            deviceModel = "Quest 3",
            osName = "Android",
            osVersion = "12L",
            androidSdkVersion = 32,
            platform = "MOBILE",
            userAgent = "com.google.android.apps.youtube.vr.oculus/1.71.26 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
            apiBaseUrl = "https://www.youtube.com/youtubei/v1",
            useWebPoTokens = false,
            usePlaybackContext = false,
            loginSupported = false
        )

        /**
         * Apple iOS YouTube client persona.
         * Serves clean adaptive streams without web cipher overhead.
         */
        val IOS = YouTubeClientConfig(
            clientName = "IOS",
            clientId = "5",
            clientVersion = "21.26.4",
            deviceMake = "Apple",
            deviceModel = "iPhone16,2",
            osName = "iPhone",
            osVersion = "18.1.0.22B83",
            platform = "MOBILE",
            userAgent = "com.google.ios.youtube/21.26.4 (iPhone16,2; U; CPU iOS 18_1_0 like Mac OS X;)",
            apiBaseUrl = "https://www.youtube.com/youtubei/v1",
            useWebPoTokens = false,
            usePlaybackContext = false,
            loginSupported = false
        )

        /**
         * Smart TV HTML5 client persona (Cobalt).
         */
        val TVHTML5 = YouTubeClientConfig(
            clientName = "TVHTML5",
            clientId = "7",
            clientVersion = "7.20250319.10.00",
            clientScreen = "WATCH",
            platform = "TV",
            userAgent = "Mozilla/5.0 (ChromiumStylePlatform) Cobalt/25.lts.30.1034943-gold (unlike Gecko), Unknown_TV_Unknown_0/Unknown (Unknown, Unknown)",
            referer = "https://www.youtube.com/tv",
            origin = "https://www.youtube.com",
            apiBaseUrl = "https://www.youtube.com/youtubei/v1",
            useWebPoTokens = true,
            usePlaybackContext = true,
            useWebUrlTransforms = true
        )

        /**
         * Apple VisionOS client persona (1.02 — delivers un-gated whole-song streams without PoToken/cipher).
         */
        val VISIONOS = YouTubeClientConfig(
            clientName = "VISIONOS",
            clientId = "101",
            clientVersion = "1.02",
            deviceMake = "Apple",
            deviceModel = "RealityDevice17,1",
            osName = "visionOS",
            osVersion = "26.5.23O471",
            platform = "DESKTOP",
            userAgent = USER_AGENT_VISIONOS,
            apiBaseUrl = "https://www.youtube.com/youtubei/v1",
            useWebPoTokens = false,
            usePlaybackContext = false,
            loginSupported = false,
            useWebUrlTransforms = false
        )

        /** Backup VisionOS build (1.03) in case 1.02 is retired independently. */
        val VISIONOS_1_03 = VISIONOS.copy(clientVersion = "1.03")

        /** Backup VisionOS build (1.01) in case 1.02/1.03 are retired independently. */
        val VISIONOS_1_01 = VISIONOS.copy(clientVersion = "1.01")

        /**
         * YouTube Studio / Web Creator client persona.
         */
        val WEB_CREATOR = YouTubeClientConfig(
            clientName = "WEB_CREATOR",
            clientId = "62",
            clientVersion = "1.20260210.01.00",
            platform = "DESKTOP",
            userAgent = USER_AGENT_WEB,
            referer = "https://studio.youtube.com/",
            origin = "https://studio.youtube.com",
            apiBaseUrl = "https://studio.youtube.com/youtubei/v1",
            useWebPoTokens = true,
            usePlaybackContext = true,
            loginRequired = true,
            useWebUrlTransforms = true
        )

        /**
         * Lightweight TVHTML5_SIMPLY client persona (serves ciphered adaptive formats).
         */
        val TVHTML5_SIMPLY = YouTubeClientConfig(
            clientName = "TVHTML5_SIMPLY",
            clientId = "75",
            clientVersion = "1.0",
            platform = "TV",
            userAgent = "Mozilla/5.0 (ChromiumStylePlatform) Cobalt/25.lts.30.1034943-gold (unlike Gecko), Unknown_TV_Unknown_0/Unknown (Unknown, Unknown)",
            referer = "https://www.youtube.com/tv",
            origin = "https://www.youtube.com",
            apiBaseUrl = "https://www.youtube.com/youtubei/v1",
            useWebPoTokens = true,
            usePlaybackContext = true,
            loginSupported = false,
            useWebUrlTransforms = true
        )
    }
}
