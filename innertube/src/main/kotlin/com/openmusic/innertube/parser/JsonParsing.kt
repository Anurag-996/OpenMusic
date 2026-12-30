package com.openmusic.innertube.parser

import kotlinx.serialization.json.*
import kotlinx.serialization.json.jsonPrimitive

/**
 * Shared low-level JSON traversal and text-extraction primitives used by every
 * response parser. Kept allocation-light: single-pass recursion, no intermediate
 * collections beyond the result.
 */
internal fun findObjectsRecursively(element: JsonElement, targetKey: String, onFound: (JsonObject) -> Unit) {
    when (element) {
        is JsonObject -> {
            if (element.containsKey(targetKey)) {
                val target = element[targetKey]
                if (target is JsonObject) onFound(target)
            }
            for (child in element.values) {
                findObjectsRecursively(child, targetKey, onFound)
            }
        }
        is JsonArray -> {
            for (child in element) {
                findObjectsRecursively(child, targetKey, onFound)
            }
        }
        else -> {}
    }
}

internal fun JsonElement.findObject(targetKey: String): JsonObject? {
    if (this is JsonObject) {
        val direct = get(targetKey)
        if (direct is JsonObject) return direct
        for (value in values) {
            val res = value.findObject(targetKey)
            if (res != null) return res
        }
    } else if (this is JsonArray) {
        for (item in this) {
            val res = item.findObject(targetKey)
            if (res != null) return res
        }
    }
    return null
}

internal fun JsonElement.findArray(targetKey: String): JsonArray? {
    if (this is JsonObject) {
        val direct = get(targetKey)
        if (direct is JsonArray) return direct
        for (value in values) {
            val res = value.findArray(targetKey)
            if (res != null) return res
        }
    } else if (this is JsonArray) {
        for (item in this) {
            val res = item.findArray(targetKey)
            if (res != null) return res
        }
    }
    return null
}

internal fun JsonElement.extractText(): String? {
    if (this is JsonObject) {
        val simpleText = get("simpleText")?.jsonPrimitive?.contentOrNull
        if (simpleText != null) return simpleText

        val runs = get("runs")?.jsonArray
        if (runs != null) {
            val sb = StringBuilder()
            for (run in runs) {
                if (run is JsonObject) {
                    val text = run["text"]?.jsonPrimitive?.contentOrNull
                    if (text != null) sb.append(text)
                }
            }
            val str = sb.toString().trim()
            if (str.isNotEmpty()) return str
        }

        get("text")?.extractText()?.let { if (it.isNotBlank()) return it }
        get("title")?.extractText()?.let { if (it.isNotBlank()) return it }

        for (entry in entries) {
            if (entry.key != "navigationEndpoint" && entry.key != "command" && entry.key != "trackingParams") {
                val childText = entry.value.extractText()
                if (!childText.isNullOrBlank()) return childText
            }
        }
    } else if (this is JsonArray) {
        val sb = StringBuilder()
        for (elem in this) {
            val t = elem.extractText()
            if (t != null) sb.append(t)
        }
        val str = sb.toString().trim()
        if (str.isNotEmpty()) return str
    }
    return null
}

internal fun JsonElement.extractThumbnail(): String? {
    val thumbnails = findArray("thumbnails")
    val last = thumbnails?.lastOrNull()
    if (last is JsonObject) {
        var url = last["url"]?.jsonPrimitive?.contentOrNull
        if (url != null && url.startsWith("//")) {
            url = "https:$url"
        }
        return url
    }
    return null
}

internal fun parseDurationToSeconds(durationText: String?): Int? {
    if (durationText.isNullOrBlank()) return null
    val clean = durationText.trim()
    if (clean.contains("hr") || clean.contains("min") || clean.contains("sec")) {
        var total = 0
        val hrMatch = Regex("(\\d+)\\s*(?:hr|hours|hour)").find(clean)
        val minMatch = Regex("(\\d+)\\s*(?:min|minutes|minute)").find(clean)
        val secMatch = Regex("(\\d+)\\s*(?:sec|seconds|second)").find(clean)
        hrMatch?.groupValues?.get(1)?.toIntOrNull()?.let { total += it * 3600 }
        minMatch?.groupValues?.get(1)?.toIntOrNull()?.let { total += it * 60 }
        secMatch?.groupValues?.get(1)?.toIntOrNull()?.let { total += it }
        if (total > 0) return total
    }
    val parts = clean.split(":").mapNotNull { it.toIntOrNull() }
    return when (parts.size) {
        2 -> parts[0] * 60 + parts[1]
        3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
        else -> null
    }
}

internal fun isDurationText(text: String): Boolean {
    val clean = text.trim()
    if (clean.matches(Regex("^\\d+:\\d+(?::\\d+)?$"))) return true
    if (Regex("^\\d+\\s*(?:hr|hours|hour|min|minutes|minute|sec|seconds|second)(?:\\s+\\d+\\s*(?:min|minutes|minute|sec|seconds|second))?$", RegexOption.IGNORE_CASE).matches(clean)) return true
    return false
}

internal val METADATA_NOISE_REGEX = Regex("^(?:\\d+:\\d+|\\d{4}|.*\\b\\d+[\\d,.]*[KMB]?\\s*(?:views|plays|view|play)\\b.*|song|single|album|ep|video|official|music|•|·|-|/)$", RegexOption.IGNORE_CASE)

internal fun isArtistText(text: String): Boolean {
    val trimmed = text.trim()
    if (trimmed.isBlank() || trimmed == "•" || trimmed == "·" || trimmed == "|" || trimmed == "-" || trimmed == "/" || trimmed == "&" || trimmed == ",") return false
    if (isDurationText(trimmed)) return false
    if (METADATA_NOISE_REGEX.matches(trimmed)) return false
    return true
}

/**
 * Returns `true` when YouTube Music marks this item with its official
 * `MUSIC_EXPLICIT_BADGE` inline badge (never guesses from track title text).
 */
internal fun JsonObject.hasExplicitBadge(): Boolean {
    val badgeArrays = listOfNotNull(
        get("badges")?.jsonArray,
        get("subtitleBadges")?.jsonArray,
        get("titleBadges")?.jsonArray
    )
    for (array in badgeArrays) {
        for (elem in array) {
            val inlineBadge = (elem as? JsonObject)
                ?.get("musicInlineBadgeRenderer")
                ?.jsonObject
                ?: continue
            val iconType = inlineBadge["icon"]
                ?.jsonObject
                ?.get("iconType")
                ?.jsonPrimitive
                ?.contentOrNull
            if (iconType == "MUSIC_EXPLICIT_BADGE") return true
        }
    }
    return false
}
