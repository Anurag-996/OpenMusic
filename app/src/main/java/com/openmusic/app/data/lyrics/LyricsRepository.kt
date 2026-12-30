package com.openmusic.app.data.lyrics

import android.content.Context
import com.openmusic.app.data.settings.AppSettings
import com.openmusic.app.domain.model.Song
import com.openmusic.innertube.client.InnerTubeClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber
import java.io.File
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * Selectable lyrics sources tried in priority order (with automatic fallback).
 */
enum class LyricsProvider(
    val storageKey: String,
    val title: String,
    val subtitle: String
) {
    LRCLIB(
        storageKey = "lrclib",
        title = "LRCLIB",
        subtitle = "Open-source time-synced LRC lyrics (recommended)"
    ),
    SIMP_MUSIC(
        storageKey = "simpmusic",
        title = "SimpMusic",
        subtitle = "Synced lyrics matched by YouTube video ID"
    ),
    KUGOU(
        storageKey = "kugou",
        title = "KuGou",
        subtitle = "Synced LRC database for global & Asian tracks"
    ),
    YOUTUBE_MUSIC(
        storageKey = "youtube_music",
        title = "YouTube Music",
        subtitle = "Time-synced & plain lyrics via InnerTube"
    );

    companion object {
        fun fromStorage(key: String?): LyricsProvider =
            entries.firstOrNull { it.storageKey == key } ?: LRCLIB
    }
}

@Serializable
data class SyncedLyricLine(
    val timeMs: Long,
    val text: String
)

@Serializable
data class LyricsResult(
    val songId: String,
    val providerKey: String,
    val providerLabel: String,
    val syncedLines: List<SyncedLyricLine> = emptyList(),
    val plainLyrics: String? = null,
    val isInstrumental: Boolean = false,
    val cachedAtMs: Long = 0L,
    val schemaVersion: Int = 1
) {
    val isSynced: Boolean get() = syncedLines.isNotEmpty()
    val hasContent: Boolean get() = isInstrumental || syncedLines.isNotEmpty() || !plainLyrics.isNullOrBlank()
}

// ── Pure testable helpers ────────────────────────────────────────────────────

private val LRC_TAG_REGEX = Regex("\\[(\\d{1,2}):(\\d{2})(?:[.:](\\d{1,3}))?]")
private val LRC_OFFSET_REGEX = Regex("\\[offset:\\s*(-?\\d+)\\s*]", RegexOption.IGNORE_CASE)
private val LRC_META_REGEX = Regex("^\\[(ti|ar|al|by|re|ve|length|id|hash|sign|qq|total|offset):.*]", RegexOption.IGNORE_CASE)
private val TITLE_NOISE_REGEX = Regex(
    "\\s*[\\[(](official\\s*(music\\s*)?(video|audio|lyric|lyrics|visualizer|hd|4k)|lyrics?|audio|mv|full\\s*song|video\\s*song|4k|hd)[\\])]",
    RegexOption.IGNORE_CASE
)

internal fun sanitizeLyricsCacheKey(songId: String): String =
    songId.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "track" }

internal fun cleanTrackTitleForLyrics(rawTitle: String): String =
    rawTitle
        .replace(TITLE_NOISE_REGEX, "")
        .substringBefore(" | ")
        .trim()
        .ifBlank { rawTitle.trim() }

internal fun providerAttemptOrder(preferred: LyricsProvider): List<LyricsProvider> {
    // Remaining providers ordered best-to-worst for reliability, sync quality, and exact ID matching.
    val defaults = listOf(
        LyricsProvider.LRCLIB,
        LyricsProvider.YOUTUBE_MUSIC,
        LyricsProvider.SIMP_MUSIC,
        LyricsProvider.KUGOU
    )
    return (listOf(preferred) + defaults).distinct()
}

internal fun parseLrcLyrics(raw: String): List<SyncedLyricLine> {
    if (raw.isBlank()) return emptyList()
    val offsetMs = LRC_OFFSET_REGEX.find(raw)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
    val result = mutableListOf<SyncedLyricLine>()

    for (rawLine in raw.lineSequence()) {
        val trimmed = rawLine.trim()
        if (trimmed.isEmpty() || LRC_META_REGEX.matches(trimmed)) continue

        val matches = LRC_TAG_REGEX.findAll(trimmed).toList()
        if (matches.isEmpty()) continue

        val text = trimmed.replace(LRC_TAG_REGEX, "").trim()
        if (text.isEmpty()) continue

        for (match in matches) {
            val mins = match.groupValues[1].toLongOrNull() ?: continue
            val secs = match.groupValues[2].toLongOrNull() ?: continue
            val fracStr = match.groupValues.getOrNull(3).orEmpty()
            val fracMs = when (fracStr.length) {
                0 -> 0L
                1 -> (fracStr.toLongOrNull() ?: 0L) * 100L
                2 -> (fracStr.toLongOrNull() ?: 0L) * 10L
                else -> fracStr.take(3).toLongOrNull() ?: 0L
            }
            val timeMs = (mins * 60_000L + secs * 1_000L + fracMs + offsetMs).coerceAtLeast(0L)
            result.add(SyncedLyricLine(timeMs = timeMs, text = text))
        }
    }
    return result.sortedBy { it.timeMs }
}

internal fun findActiveLyricIndex(lines: List<SyncedLyricLine>, positionMs: Long): Int {
    if (lines.isEmpty() || positionMs < lines.first().timeMs) return -1
    var lo = 0
    var hi = lines.lastIndex
    var best = 0
    while (lo <= hi) {
        val mid = (lo + hi) ushr 1
        if (lines[mid].timeMs <= positionMs) {
            best = mid
            lo = mid + 1
        } else {
            hi = mid - 1
        }
    }
    return best
}

/**
 * Multi-provider lyrics repository supporting LRCLIB, SimpMusic, KuGou, and
 * YouTube Music (InnerTube `MPLYt_...` fixed lookup), with automatic fallback
 * and persistent offline disk caching under `filesDir/lyrics_cache`.
 */
class LyricsRepository(
    context: Context,
    baseHttpClient: OkHttpClient,
    private val innerTubeClient: InnerTubeClient,
    private val appSettings: AppSettings
) {
    private val cacheDir: File = File(context.applicationContext.filesDir, "lyrics_cache").apply { mkdirs() }
    private val memoryCache = ConcurrentHashMap<String, LyricsResult>()
    private val httpClient: OkHttpClient = baseHttpClient.newBuilder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun getLyrics(song: Song): LyricsResult? = withContext(Dispatchers.IO) {
        val preferred = appSettings.lyricsProvider.value
        val cached = memoryCache[song.id] ?: loadFromDisk(song.id)
        val isStaleYouTubePlain = cached != null &&
            cached.providerKey == LyricsProvider.YOUTUBE_MUSIC.storageKey &&
            !cached.isSynced &&
            cached.schemaVersion < CURRENT_CACHE_SCHEMA
        if (cached != null) {
            memoryCache[song.id] = cached
            val offline = appSettings.offlineMode.value
            // Serve cached lyrics immediately if offline or already from the user's preferred provider
            // (re-fetching legacy pre-timed YouTube Music plain caches once when online).
            if (offline || (cached.providerKey == preferred.storageKey && !isStaleYouTubePlain)) {
                return@withContext cached
            }
        }
        if (appSettings.offlineMode.value) {
            return@withContext cached
        }

        val order = providerAttemptOrder(preferred)
        var plainFallback: LyricsResult? = null

        for (provider in order) {
            val fetched = runCatching {
                when (provider) {
                    LyricsProvider.LRCLIB -> fetchFromLrcLib(song)
                    LyricsProvider.SIMP_MUSIC -> fetchFromSimpMusic(song)
                    LyricsProvider.KUGOU -> fetchFromKuGou(song)
                    LyricsProvider.YOUTUBE_MUSIC -> fetchFromYouTubeMusic(song)
                }
            }.onFailure { e ->
                Timber.tag(TAG).d(e, "Lyrics provider %s failed for %s", provider.storageKey, song.title)
            }.getOrNull()

            if (fetched != null && fetched.hasContent) {
                if (fetched.isSynced || fetched.isInstrumental || provider == preferred) {
                    saveToCache(fetched)
                    return@withContext fetched
                }
                if (plainFallback == null) {
                    plainFallback = fetched
                }
            }
        }

        val finalResult = plainFallback ?: cached
        if (finalResult != null) {
            saveToCache(finalResult)
        }
        finalResult
    }

    private fun fetchFromLrcLib(song: Song): LyricsResult? {
        val cleanTitle = cleanTrackTitleForLyrics(song.title)
        val primaryArtist = song.artists.firstOrNull()?.name?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: song.artistNames.substringBefore(",").trim()

        // 1. Exact signature lookup (/api/get)
        val exactBuilder = "https://lrclib.net/api/get".toHttpUrl().newBuilder()
            .addQueryParameter("track_name", cleanTitle)
            .addQueryParameter("artist_name", primaryArtist)
        song.album?.title?.takeIf { it.isNotBlank() }?.let {
            exactBuilder.addQueryParameter("album_name", it)
        }
        song.durationSeconds?.takeIf { it > 0 }?.let {
            exactBuilder.addQueryParameter("duration", it.toString())
        }
        executeJsonGet(exactBuilder.build().toString(), LRCLIB_USER_AGENT)?.let { body ->
            parseLrcLibRecord(song.id, body)?.let { return it }
        }

        // 2. Fuzzy search fallback (/api/search) for YouTube duration variance
        val searchUrl = "https://lrclib.net/api/search".toHttpUrl().newBuilder()
            .addQueryParameter("q", "$cleanTitle $primaryArtist")
            .build()
            .toString()
        val rawArray = executeJsonGet(searchUrl, LRCLIB_USER_AGENT) ?: return null
        val arr = runCatching { json.parseToJsonElement(rawArray).jsonArray }.getOrNull() ?: return null
        val targetDur = song.durationSeconds?.toDouble()
        val candidates = arr.mapNotNull { el ->
            val obj = el.jsonObject
            val synced = obj["syncedLyrics"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            val plain = obj["plainLyrics"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            val instrumental = obj["instrumental"]?.jsonPrimitive?.booleanOrNull == true
            if (synced == null && plain == null && !instrumental) return@mapNotNull null
            val dur = obj["duration"]?.jsonPrimitive?.doubleOrNull
            val durDiff = if (targetDur != null && dur != null) abs(targetDur - dur) else 10.0
            Triple(obj, if (synced != null) 0 else 1, durDiff)
        }.sortedWith(compareBy({ it.second }, { it.third }))

        val best = candidates.firstOrNull { it.third <= 15.0 } ?: candidates.firstOrNull() ?: return null
        return parseLrcLibObject(song.id, best.first)
    }

    private fun parseLrcLibRecord(songId: String, rawJson: String): LyricsResult? {
        val obj = runCatching { json.parseToJsonElement(rawJson).jsonObject }.getOrNull() ?: return null
        return parseLrcLibObject(songId, obj)
    }

    private fun parseLrcLibObject(songId: String, obj: kotlinx.serialization.json.JsonObject): LyricsResult? {
        val instrumental = obj["instrumental"]?.jsonPrimitive?.booleanOrNull == true
        val syncedRaw = obj["syncedLyrics"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val plain = obj["plainLyrics"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        val syncedLines = parseLrcLyrics(syncedRaw)
        if (!instrumental && syncedLines.isEmpty() && plain == null) return null
        return LyricsResult(
            songId = songId,
            providerKey = LyricsProvider.LRCLIB.storageKey,
            providerLabel = LyricsProvider.LRCLIB.title,
            syncedLines = syncedLines,
            plainLyrics = plain,
            isInstrumental = instrumental,
            cachedAtMs = System.currentTimeMillis()
        )
    }

    private fun fetchFromSimpMusic(song: Song): LyricsResult? {
        // 1. Direct YouTube videoId lookup
        val byIdUrl = "https://api-lyrics.simpmusic.org/v1/${song.id}"
        executeJsonGet(byIdUrl, APP_USER_AGENT)?.let { raw ->
            parseSimpMusicPayload(song.id, raw)?.let { return it }
        }

        // 2. Fallback keyword search
        val query = "${cleanTrackTitleForLyrics(song.title)} ${song.artistNames.substringBefore(",")}"
        val searchUrl = "https://api-lyrics.simpmusic.org/v1/search".toHttpUrl().newBuilder()
            .addQueryParameter("q", query.trim())
            .addQueryParameter("limit", "5")
            .build()
            .toString()
        val raw = executeJsonGet(searchUrl, APP_USER_AGENT) ?: return null
        return parseSimpMusicPayload(song.id, raw)
    }

    private fun parseSimpMusicPayload(songId: String, rawJson: String): LyricsResult? {
        val root = runCatching { json.parseToJsonElement(rawJson).jsonObject }.getOrNull() ?: return null
        val data = root["data"] ?: return null
        val entries = when (data) {
            is kotlinx.serialization.json.JsonArray -> data.mapNotNull { it as? kotlinx.serialization.json.JsonObject }
            is kotlinx.serialization.json.JsonObject -> listOf(data)
            else -> emptyList()
        }
        val best = entries.sortedBy {
            if (!it["syncedLyric"]?.jsonPrimitive?.contentOrNull.isNullOrBlank()) 0 else 1
        }.firstOrNull() ?: return null
        val syncedRaw = best["syncedLyric"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val plain = best["plainLyric"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        val lines = parseLrcLyrics(syncedRaw)
        if (lines.isEmpty() && plain == null) return null
        return LyricsResult(
            songId = songId,
            providerKey = LyricsProvider.SIMP_MUSIC.storageKey,
            providerLabel = LyricsProvider.SIMP_MUSIC.title,
            syncedLines = lines,
            plainLyrics = plain,
            cachedAtMs = System.currentTimeMillis()
        )
    }

    private fun fetchFromKuGou(song: Song): LyricsResult? {
        val cleanTitle = cleanTrackTitleForLyrics(song.title)
        val primaryArtist = song.artistNames.substringBefore(",").trim()
        val keyword = "$cleanTitle $primaryArtist".trim()
        val durationMs = (song.durationSeconds ?: 0) * 1000L

        val searchUrl = "https://mobileservice.kugou.com/api/v3/search/song".toHttpUrl().newBuilder()
            .addQueryParameter("version", "9108")
            .addQueryParameter("plat", "0")
            .addQueryParameter("keyword", keyword)
            .addQueryParameter("pagesize", "5")
            .build()
            .toString()
        val searchRaw = executeJsonGet(searchUrl, APP_USER_AGENT) ?: return null
        val infoList = runCatching {
            json.parseToJsonElement(searchRaw).jsonObject["data"]?.jsonObject?.get("info")?.jsonArray
        }.getOrNull() ?: return null

        val firstHash = infoList.firstNotNullOfOrNull { item ->
            item.jsonObject["hash"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        } ?: return null

        val krcSearchBuilder = "https://krcs.kugou.com/search".toHttpUrl().newBuilder()
            .addQueryParameter("ver", "1")
            .addQueryParameter("man", "yes")
            .addQueryParameter("client", "mobi")
            .addQueryParameter("hash", firstHash)
        if (durationMs > 0L) {
            krcSearchBuilder.addQueryParameter("duration", durationMs.toString())
        }
        val krcRaw = executeJsonGet(krcSearchBuilder.build().toString(), APP_USER_AGENT) ?: return null
        val candidates = runCatching {
            json.parseToJsonElement(krcRaw).jsonObject["candidates"]?.jsonArray
        }.getOrNull() ?: return null
        val cand = candidates.firstOrNull()?.jsonObject ?: return null
        val id = cand["id"]?.jsonPrimitive?.contentOrNull ?: return null
        val accessKey = cand["accesskey"]?.jsonPrimitive?.contentOrNull ?: return null

        val downloadUrl = "https://krcs.kugou.com/download".toHttpUrl().newBuilder()
            .addQueryParameter("ver", "1")
            .addQueryParameter("client", "pc")
            .addQueryParameter("fmt", "lrc")
            .addQueryParameter("id", id)
            .addQueryParameter("accesskey", accessKey)
            .build()
            .toString()
        val dlRaw = executeJsonGet(downloadUrl, APP_USER_AGENT) ?: return null
        val encoded = runCatching {
            json.parseToJsonElement(dlRaw).jsonObject["content"]?.jsonPrimitive?.contentOrNull
        }.getOrNull() ?: return null
        val decoded = runCatching {
            String(Base64.getMimeDecoder().decode(encoded), Charsets.UTF_8)
        }.getOrNull() ?: return null

        val lines = parseLrcLyrics(decoded)
        val plain = decoded.lines()
            .map { it.replace(LRC_TAG_REGEX, "").trim() }
            .filter { it.isNotEmpty() && !LRC_META_REGEX.matches(it) }
            .joinToString("\n")
            .takeIf { it.isNotBlank() }
        if (lines.isEmpty() && plain == null) return null

        return LyricsResult(
            songId = song.id,
            providerKey = LyricsProvider.KUGOU.storageKey,
            providerLabel = LyricsProvider.KUGOU.title,
            syncedLines = lines,
            plainLyrics = plain,
            cachedAtMs = System.currentTimeMillis()
        )
    }

    private suspend fun fetchFromYouTubeMusic(song: Song): LyricsResult? {
        val yt = innerTubeClient.lyricsForVideo(song.id).getOrNull() ?: return null
        val synced = yt.syncedLyrics.orEmpty()
            .filter { it.text.isNotBlank() }
            .map { SyncedLyricLine(timeMs = it.timeMs.coerceAtLeast(0L), text = it.text.trim()) }
            .sortedBy { it.timeMs }
        val plain = yt.plainLyrics?.takeIf { it.isNotBlank() }
            ?: synced.takeIf { it.isNotEmpty() }?.joinToString("\n") { it.text }
        if (synced.isEmpty() && plain == null) return null
        return LyricsResult(
            songId = song.id,
            providerKey = LyricsProvider.YOUTUBE_MUSIC.storageKey,
            providerLabel = LyricsProvider.YOUTUBE_MUSIC.title,
            syncedLines = synced,
            plainLyrics = plain,
            cachedAtMs = System.currentTimeMillis(),
            schemaVersion = CURRENT_CACHE_SCHEMA
        )
    }

    private fun executeJsonGet(url: String, userAgent: String): String? {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            .build()
        return httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            resp.body?.string()?.takeIf { it.isNotBlank() }
        }
    }

    private fun cacheFile(songId: String): File =
        File(cacheDir, "${sanitizeLyricsCacheKey(songId)}.json")

    private fun loadFromDisk(songId: String): LyricsResult? = try {
        val file = cacheFile(songId)
        if (!file.exists()) null
        else json.decodeFromString(LyricsResult.serializer(), file.readText())
    } catch (_: Exception) {
        null
    }

    private fun saveToCache(result: LyricsResult) {
        memoryCache[result.songId] = result
        runCatching {
            cacheFile(result.songId).writeText(json.encodeToString(result))
        }
    }

    companion object {
        private const val TAG = "OM-Lyrics"
        private const val CURRENT_CACHE_SCHEMA = 2
        private const val LRCLIB_USER_AGENT = "OpenMusic/1.0 (https://github.com/OpenMusic)"
        private const val APP_USER_AGENT = "OpenMusic/1.0 (Android)"
    }
}
