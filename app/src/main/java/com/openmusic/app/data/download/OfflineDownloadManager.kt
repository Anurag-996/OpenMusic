package com.openmusic.app.data.download

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.openmusic.app.R
import com.openmusic.app.data.settings.AppSettings
import com.openmusic.app.data.settings.DownloadSettings
import com.openmusic.app.domain.model.Song
import com.openmusic.app.network.NetworkStateMonitor
import com.openmusic.app.playback.stream.StreamResolver
import com.openmusic.app.util.resize
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap

/**
 * Persisted record for a completed offline song download.
 */
@Serializable
data class DownloadedSongRecord(
    val song: Song,
    val fileName: String,
    val sizeBytes: Long,
    val mimeType: String? = null,
    val bitrate: Long? = null,
    val downloadedAt: Long,
    val artworkFileName: String? = null
)

/**
 * Live state for an in-flight (or recently failed) download.
 */
data class DownloadProgress(
    val song: Song,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val error: String? = null
) {
    val fraction: Float
        get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

/**
 * Sort options for the Downloads screen.
 */
enum class DownloadsSort(val label: String) {
    RECENT("Recently Downloaded"),
    TITLE("Title A–Z"),
    ARTIST("Artist A–Z"),
    SIZE("Largest First")
}

// ── Pure testable helpers ────────────────────────────────────────────────────

internal fun sanitizeDownloadFileId(songId: String): String =
    songId.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "track" }

internal fun audioExtensionForMime(mimeType: String?): String {
    val lower = mimeType?.lowercase().orEmpty()
    return when {
        "mp4" in lower || "m4a" in lower || "aac" in lower -> "m4a"
        "webm" in lower || "opus" in lower -> "webm"
        else -> "audio"
    }
}

internal fun shouldBlockDownloadForCellular(
    downloadUsingCellular: Boolean,
    isMetered: Boolean
): Boolean = !downloadUsingCellular && isMetered

internal fun applyDownloadSave(
    current: List<DownloadedSongRecord>,
    record: DownloadedSongRecord
): List<DownloadedSongRecord> =
    (listOf(record) + current.filterNot { it.song.id == record.song.id })
        .sortedByDescending { it.downloadedAt }

internal fun applyDownloadRemove(
    current: List<DownloadedSongRecord>,
    songId: String
): Pair<List<DownloadedSongRecord>, DownloadedSongRecord?> {
    val removed = current.firstOrNull { it.song.id == songId } ?: return current to null
    return current.filterNot { it.song.id == songId } to removed
}

internal fun sortDownloadedRecords(
    records: List<DownloadedSongRecord>,
    sort: DownloadsSort
): List<DownloadedSongRecord> = when (sort) {
    DownloadsSort.RECENT -> records.sortedByDescending { it.downloadedAt }
    DownloadsSort.TITLE -> records.sortedBy { it.song.title.lowercase() }
    DownloadsSort.ARTIST -> records.sortedBy { it.song.artistNames.lowercase() }
    DownloadsSort.SIZE -> records.sortedByDescending { it.sizeBytes }
}

/**
 * Manages offline audio downloads in app-private `filesDir/offline_downloads`
 * (kept separate from `cacheDir` so Clear Cache never removes downloads).
 *
 * Uses chunked 512 KiB `Range` requests matching [com.openmusic.app.playback.stream.YouTubeChunkedDataSource]
 * so YouTube's CDN does not throttle or reject full-file requests with HTTP 403.
 */
class OfflineDownloadManager(
    context: Context,
    private val streamResolver: StreamResolver,
    private val okHttpClient: OkHttpClient,
    private val appSettings: AppSettings,
    private val downloadSettings: DownloadSettings
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val downloadsDir: File = File(appContext.filesDir, DOWNLOADS_DIR_NAME).apply { mkdirs() }
    private val artworkDir: File = File(downloadsDir, ARTWORK_DIR_NAME).apply { mkdirs() }
    private val activeJobs = ConcurrentHashMap<String, Job>()

    private val _downloadsFlow = MutableStateFlow<List<DownloadedSongRecord>>(emptyList())
    val downloadsFlow: StateFlow<List<DownloadedSongRecord>> = _downloadsFlow.asStateFlow()

    private val _downloadedIdsFlow = MutableStateFlow<Set<String>>(emptySet())
    val downloadedIdsFlow: StateFlow<Set<String>> = _downloadedIdsFlow.asStateFlow()

    private val _progressFlow = MutableStateFlow<Map<String, DownloadProgress>>(emptyMap())
    val progressFlow: StateFlow<Map<String, DownloadProgress>> = _progressFlow.asStateFlow()

    init {
        loadIndex()
        createNotificationChannel()
    }

    private fun loadIndex() {
        try {
            val raw = prefs.getString(KEY_DOWNLOADS, null) ?: return
            val decoded = json.decodeFromString<List<DownloadedSongRecord>>(raw)
            // Drop stale index rows whose underlying file was removed externally.
            val valid = decoded
                .distinctBy { it.song.id }
                .filter { File(downloadsDir, it.fileName).let { f -> f.exists() && f.length() > 0L } }
                .sortedByDescending { it.downloadedAt }
            _downloadsFlow.value = valid
            _downloadedIdsFlow.value = valid.mapTo(HashSet(valid.size)) { it.song.id }
            if (valid.size != decoded.size) {
                persistIndex(valid)
            }
            Timber.tag(TAG).d("Loaded %d offline downloads", valid.size)
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Failed to load offline downloads index")
        }
    }

    @Synchronized
    private fun persistIndex(list: List<DownloadedSongRecord>) {
        _downloadsFlow.value = list
        _downloadedIdsFlow.value = list.mapTo(HashSet(list.size)) { it.song.id }
        try {
            prefs.edit().putString(KEY_DOWNLOADS, json.encodeToString(list)).apply()
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Failed to persist offline downloads index")
        }
    }

    fun isDownloaded(songId: String): Boolean = songId in _downloadedIdsFlow.value

    fun isDownloading(songId: String): Boolean = activeJobs[songId]?.isActive == true

    /**
     * Returns the persisted [DownloadedSongRecord] if its audio file exists on disk.
     */
    fun getPlayableLocalFile(songId: String): DownloadedSongRecord? {
        val record = _downloadsFlow.value.firstOrNull { it.song.id == songId } ?: return null
        val file = File(downloadsDir, record.fileName)
        return if (file.exists() && file.length() > 0L) record else null
    }

    fun audioFileFor(record: DownloadedSongRecord): File = File(downloadsDir, record.fileName)

    fun artworkFileFor(record: DownloadedSongRecord): File? {
        val name = record.artworkFileName ?: return null
        val f = File(artworkDir, name)
        return if (f.exists() && f.length() > 0L) f else null
    }

    fun totalDownloadsBytes(): Long = directorySize(downloadsDir)

    /**
     * Starts downloading [song] offline at the configured [DownloadSettings.quality].
     * Returns `true` if queued, or `false` with a user-facing toast if blocked.
     */
    fun enqueueDownload(song: Song, showFeedback: Boolean = true): Boolean {
        if (isDownloaded(song.id)) {
            if (showFeedback) showToast("Already downloaded")
            return false
        }
        if (isDownloading(song.id)) {
            if (showFeedback) showToast("Download already in progress")
            return false
        }
        if (appSettings.offlineMode.value) {
            if (showFeedback) showToast("Turn off Offline Mode to download songs")
            return false
        }
        if (shouldBlockDownloadForCellular(
                downloadUsingCellular = appSettings.downloadUsingCellular.value,
                isMetered = NetworkStateMonitor.isMeteredConnection(appContext)
            )
        ) {
            if (showFeedback) showToast("Connect to Wi-Fi or enable Download Using Cellular")
            return false
        }

        _progressFlow.update { it + (song.id to DownloadProgress(song = song)) }
        if (showFeedback) showToast("Downloading \"${song.title}\"")

        val job = scope.launch {
            runDownload(song)
        }
        activeJobs[song.id] = job
        return true
    }

    fun enqueueBatch(songs: List<Song>) {
        if (songs.isEmpty()) return
        if (appSettings.offlineMode.value) {
            showToast("Turn off Offline Mode to download songs")
            return
        }
        if (shouldBlockDownloadForCellular(
                downloadUsingCellular = appSettings.downloadUsingCellular.value,
                isMetered = NetworkStateMonitor.isMeteredConnection(appContext)
            )
        ) {
            showToast("Connect to Wi-Fi or enable Download Using Cellular")
            return
        }
        val toQueue = songs.distinctBy { it.id }
            .filterNot { isDownloaded(it.id) || isDownloading(it.id) }
        if (toQueue.isEmpty()) {
            showToast("All songs are already downloaded")
            return
        }
        toQueue.forEach { enqueueDownload(it, showFeedback = false) }
        showToast("Downloading ${toQueue.size} ${if (toQueue.size == 1) "song" else "songs"}")
    }

    fun cancelDownload(songId: String) {
        activeJobs.remove(songId)?.cancel()
        _progressFlow.update { it - songId }
        val safeId = sanitizeDownloadFileId(songId)
        downloadsDir.listFiles { f -> f.name.startsWith("$safeId.") && f.name.endsWith(".part") }
            ?.forEach { runCatching { it.delete() } }
        cancelNotification(songId)
    }

    fun removeDownload(songId: String) {
        cancelDownload(songId)
        val (updated, removed) = applyDownloadRemove(_downloadsFlow.value, songId)
        if (removed != null) {
            runCatching { File(downloadsDir, removed.fileName).delete() }
            removed.artworkFileName?.let { runCatching { File(artworkDir, it).delete() } }
            persistIndex(updated)
        }
    }

    suspend fun removeAllDownloads(): Long = withContext(Dispatchers.IO) {
        val freed = directorySize(downloadsDir)
        activeJobs.values.forEach { it.cancel() }
        activeJobs.clear()
        _progressFlow.value = emptyMap()
        runCatching {
            downloadsDir.listFiles()?.forEach { child ->
                if (child.isDirectory) child.deleteRecursively() else child.delete()
            }
            artworkDir.mkdirs()
        }
        persistIndex(emptyList())
        freed
    }

    private suspend fun runDownload(song: Song) {
        val safeId = sanitizeDownloadFileId(song.id)
        var partFile: File? = null
        try {
            updateNotification(song, 0, indeterminate = true, text = "Preparing download...")
            val quality = downloadSettings.quality.value
            val streamInfo = streamResolver.resolveStream(
                videoId = song.id,
                excludeFailed = false,
                quality = quality
            )
            val ext = audioExtensionForMime(streamInfo.mimeType)
            val finalFile = File(downloadsDir, "$safeId.$ext")
            partFile = File(downloadsDir, "$safeId.$ext.part")
            if (partFile.exists()) partFile.delete()

            val totalBytes = downloadStreamInChunks(
                song = song,
                url = streamInfo.streamUrl,
                userAgent = streamInfo.userAgent,
                origin = streamInfo.origin,
                referer = streamInfo.referer,
                knownContentLength = streamInfo.contentLength ?: 0L,
                targetFile = partFile
            )

            if (totalBytes <= 0L || !partFile.exists() || partFile.length() <= 0L) {
                throw IllegalStateException("Downloaded file is empty")
            }

            if (finalFile.exists()) finalFile.delete()
            if (!partFile.renameTo(finalFile)) {
                partFile.copyTo(finalFile, overwrite = true)
                partFile.delete()
            }

            val artworkFileName = downloadCoverArtwork(song.artworkUrl, safeId)
            val record = DownloadedSongRecord(
                song = song,
                fileName = finalFile.name,
                sizeBytes = finalFile.length(),
                mimeType = streamInfo.mimeType,
                bitrate = streamInfo.bitrate,
                downloadedAt = System.currentTimeMillis(),
                artworkFileName = artworkFileName
            )
            synchronized(this) {
                persistIndex(applyDownloadSave(_downloadsFlow.value, record))
            }
            _progressFlow.update { it - song.id }
            updateNotification(song, 100, indeterminate = false, text = "Downloaded for offline listening", ongoing = false)
            Timber.tag(TAG).i("Downloaded '%s' (%d bytes) as %s", song.title, record.sizeBytes, finalFile.name)
        } catch (e: CancellationException) {
            partFile?.let { runCatching { it.delete() } }
            _progressFlow.update { it - song.id }
            cancelNotification(song.id)
            throw e
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Failed to download '%s'", song.title)
            partFile?.let { runCatching { it.delete() } }
            _progressFlow.update { it - song.id }
            updateNotification(song, 0, indeterminate = false, text = "Download failed", ongoing = false)
            showToast("Couldn't download \"${song.title}\"")
        } finally {
            activeJobs.remove(song.id)
        }
    }

    private fun downloadStreamInChunks(
        song: Song,
        url: String,
        userAgent: String,
        origin: String?,
        referer: String?,
        knownContentLength: Long,
        targetFile: File
    ): Long {
        var offset = 0L
        var total = knownContentLength.coerceAtLeast(0L)
        var lastPct = -1

        FileOutputStream(targetFile).use { output ->
            while (true) {
                val end = if (total > 0L) {
                    minOf(offset + CHUNK_BYTES - 1L, total - 1L)
                } else {
                    offset + CHUNK_BYTES - 1L
                }
                val reqBuilder = Request.Builder()
                    .url(url)
                    .header("Range", "bytes=$offset-$end")
                    .header("User-Agent", userAgent)
                if (!origin.isNullOrBlank()) reqBuilder.header("Origin", origin)
                if (!referer.isNullOrBlank()) reqBuilder.header("Referer", referer)

                var chunkRead = 0L
                var done = false
                okHttpClient.newCall(reqBuilder.build()).execute().use { resp ->
                    if (!resp.isSuccessful && resp.code != 206) {
                        throw IllegalStateException("HTTP ${resp.code} while downloading")
                    }
                    // Parse total length from Content-Range: bytes start-end/total
                    val contentRange = resp.header("Content-Range")
                    if (total <= 0L && contentRange != null) {
                        contentRange.substringAfterLast('/').toLongOrNull()?.let { total = it }
                    }
                    if (total <= 0L && resp.code == 200) {
                        resp.body?.contentLength()?.takeIf { it > 0L }?.let { total = it }
                        done = true
                    }
                    val bodyStream = resp.body?.byteStream()
                        ?: throw IllegalStateException("Empty response body")
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = bodyStream.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        chunkRead += read
                    }
                    if (resp.code == 200) done = true
                }

                offset += chunkRead
                _progressFlow.update {
                    it + (song.id to DownloadProgress(song = song, downloadedBytes = offset, totalBytes = total))
                }
                if (total > 0L) {
                    val pct = ((offset * 100L) / total).toInt().coerceIn(0, 99)
                    if (pct != lastPct && pct % 5 == 0) {
                        lastPct = pct
                        updateNotification(song, pct, indeterminate = false, text = "Downloading • $pct%")
                    }
                }
                if (done || chunkRead == 0L || (total > 0L && offset >= total)) {
                    break
                }
            }
            output.flush()
        }
        return offset
    }

    private fun downloadCoverArtwork(artworkUrl: String?, safeId: String): String? {
        if (artworkUrl.isNullOrBlank()) return null
        return try {
            val req = Request.Builder().url(artworkUrl.resize(1080, 1080)).build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val bytes = resp.body?.bytes() ?: return null
                val file = File(artworkDir, "$safeId.jpg")
                file.writeBytes(bytes)
                file.name
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun showToast(message: String) {
        scope.launch(Dispatchers.Main) {
            Toast.makeText(appContext, message, Toast.LENGTH_SHORT).show()
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Offline Downloads",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Download progress and completion status"
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun updateNotification(
        song: Song,
        progressPct: Int,
        indeterminate: Boolean,
        text: String,
        ongoing: Boolean = true
    ) {
        if (!appSettings.notifMaster.value || !appSettings.notifDownloads.value) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        runCatching {
            val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val builder = NotificationCompat.Builder(appContext, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_openmusic)
                .setContentTitle(song.title)
                .setContentText(text)
                .setOnlyAlertOnce(true)
                .setOngoing(ongoing)
                .setPriority(NotificationCompat.PRIORITY_LOW)
            if (ongoing) {
                builder.setProgress(100, progressPct, indeterminate)
            } else {
                builder.setProgress(0, 0, false).setAutoCancel(true)
            }
            nm.notify(notificationIdFor(song.id), builder.build())
        }
    }

    private fun cancelNotification(songId: String) {
        runCatching {
            val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            nm.cancel(notificationIdFor(songId))
        }
    }

    private fun notificationIdFor(songId: String): Int =
        NOTIFICATION_BASE_ID + (songId.hashCode() and 0x7FFF)

    companion object {
        private const val TAG = "OM-Downloads"
        private const val PREFS_NAME = "openmusic_downloads_prefs"
        private const val KEY_DOWNLOADS = "downloads_json"
        const val DOWNLOADS_DIR_NAME = "offline_downloads"
        private const val ARTWORK_DIR_NAME = "art"
        private const val CHANNEL_ID = "openmusic_downloads_channel"
        private const val NOTIFICATION_BASE_ID = 2000
        private const val CHUNK_BYTES = 512L * 1024L // 512 KiB

        fun downloadsDirectory(context: Context): File =
            File(context.applicationContext.filesDir, DOWNLOADS_DIR_NAME)

        fun directorySize(dir: File): Long {
            val children = dir.listFiles() ?: return 0L
            var sum = 0L
            for (child in children) {
                sum += if (child.isDirectory) directorySize(child) else child.length()
            }
            return sum
        }
    }
}
