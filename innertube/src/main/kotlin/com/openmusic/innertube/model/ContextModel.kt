package com.openmusic.innertube.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * InnerTube context payload defining client emulation, user configuration, and third-party details.
 *
 * @property client Emulated client device and platform metadata.
 * @property user Optional user session settings.
 * @property thirdParty Optional embedding referer details.
 */
@Serializable
data class InnerTubeContext(
    val client: ClientInfo,
    val user: UserInfo? = null,
    val thirdParty: ThirdPartyInfo? = null
) {
    /**
     * Device, OS, and client version information sent in the InnerTube context.
     */
    @Serializable
    data class ClientInfo(
        val clientName: String,
        val clientVersion: String,
        @SerialName("clientScreen")
        val clientScreen: String? = null,
        @SerialName("deviceMake")
        val deviceMake: String? = null,
        @SerialName("deviceModel")
        val deviceModel: String? = null,
        @SerialName("osName")
        val osName: String? = null,
        @SerialName("osVersion")
        val osVersion: String? = null,
        @SerialName("androidSdkVersion")
        val androidSdkVersion: Int? = null,
        val platform: String = "DESKTOP",
        val hl: String = "en",
        val gl: String = "US",
        val visitorData: String? = null,
        val userAgent: String? = null
    )

    /**
     * User safety mode settings.
     */
    @Serializable
    data class UserInfo(
        val lockedSafetyMode: Boolean = false
    )

    /**
     * Third-party embed origin metadata.
     */
    @Serializable
    data class ThirdPartyInfo(
        val embedUrl: String = "https://www.youtube.com"
    )
}
