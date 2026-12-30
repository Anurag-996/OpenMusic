package com.openmusic.app.util

import kotlin.math.roundToInt

private val GOOGLEUSERCONTENT_SIZE_PATTERN =
    Regex("^(https://(?:lh3|yt3)\\.googleusercontent\\.com/[^?]*?)=w(\\d+)-h(\\d+)[^?]*(\\?.*)?$")
private val GGPHT_SIZE_PATTERN =
    Regex("^(https://yt3\\.ggpht\\.com/[^?=]+)=(?:s\\d+|w\\d+-h\\d+)[^?]*(\\?.*)?$")

/**
 * Resizes YouTube/Google hosted thumbnail URLs to the requested dimensions.
 * Uses high-quality image resizing to ensure crystal-clear 1080x1080 artwork.
 *
 * @param width Target width in pixels.
 * @param height Target height in pixels.
 * @return Resized image URL.
 */
fun String.resize(
    width: Int? = null,
    height: Int? = null,
): String {
    if (width == null && height == null) return this

    GOOGLEUSERCONTENT_SIZE_PATTERN
        .matchEntire(this)
        ?.groupValues
        ?.let { group ->
            val originalWidth = group[2].toInt()
            val originalHeight = group[3].toInt()
            val query = group[4] ?: ""
            val targetWidth = width ?: ((height!!.toDouble() * originalWidth) / originalHeight).roundToInt()
            val targetHeight = height ?: ((width!!.toDouble() * originalHeight) / originalWidth).roundToInt()
            return "${group[1]}=w${targetWidth.coerceAtLeast(1)}-h${targetHeight.coerceAtLeast(1)}-p-l90-rj$query"
        }

    GGPHT_SIZE_PATTERN.matchEntire(this)?.groupValues?.let { group ->
        val query = group[2] ?: ""
        return if (width != null && height != null) {
            "${group[1]}=w$width-h$height-p-l90-rj$query"
        } else {
            "${group[1]}=s${width ?: height}$query"
        }
    }

    // Also handle general googleusercontent or ggpht URLs with existing parameters
    if (this.contains("googleusercontent.com") || this.contains("ggpht.com")) {
        if (this.contains("=")) {
            val base = this.substringBeforeLast("=")
            val targetSize = width ?: height ?: 1080
            return "$base=w$targetSize-h$targetSize-p-l90-rj"
        }
    }

    // YouTube video thumbnails: safely upgrade low-res 120x90 defaults to hqdefault.jpg (guaranteed available)
    if (this.contains("i.ytimg.com/vi/")) {
        return this.replace(Regex("/(default|mqdefault)\\.jpg"), "/hqdefault.jpg")
    }

    return this
}
