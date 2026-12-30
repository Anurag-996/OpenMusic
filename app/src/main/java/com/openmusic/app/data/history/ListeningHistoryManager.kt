package com.openmusic.app.data.history

import android.content.Context
import android.content.SharedPreferences
import com.openmusic.app.domain.model.Song
import com.openmusic.app.playback.PlaybackManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import timber.log.Timber

/**
 * Persisted record of a played song including timestamp and cumulative play count.
 *
 * @property song Full metadata snapshot of the played track.
 * @property timestamp Epoch timestamp in milliseconds when this track was last played.
 * @property playCount Total recorded play count for this track.
 */
@Serializable
data class PlayRecord(
    val song: Song,
    val timestamp: Long,
    val playCount: Int = 1
)

/**
 * Aggregated artist listening data derived from playback history.
 *
 * @property id Channel or browse identifier.
 * @property name Artist name.
 * @property artworkUrl Artist or album artwork URL associated with their songs.
 * @property playCount Cumulative play count across all tracks by this artist.
 */
@Serializable
data class ArtistHistoryItem(
    val id: String,
    val name: String,
    val artworkUrl: String? = null,
    val playCount: Int = 1
)

/**
 * Manages persistent storage and reactive querying of user listening history.
 *
 * Persists playback records to [SharedPreferences] via kotlinx.serialization,
 * enables progressive personalization on the Home feed, and provides instant
 * reactive updates whenever new tracks are played or completed.
 *
 * @param context Application context used to access SharedPreferences.
 */
class ListeningHistoryManager(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val _historyFlow = MutableStateFlow<List<PlayRecord>>(emptyList())

    /**
     * Observable stream of all recorded playback history records ordered by recency.
     */
    val historyFlow: StateFlow<List<PlayRecord>> = _historyFlow.asStateFlow()

    private val _paused = MutableStateFlow(prefs.getBoolean(KEY_PAUSED, false))

    /** Whether new plays are currently ignored. */
    val paused: StateFlow<Boolean> = _paused.asStateFlow()

    init {
        loadHistory()
    }

    private fun loadHistory() {
        try {
            val raw = prefs.getString(KEY_HISTORY, null)
            if (!raw.isNullOrBlank()) {
                val list = json.decodeFromString<List<PlayRecord>>(raw)
                _historyFlow.value = list
                Timber.tag(TAG).d("Loaded %d listening history records", list.size)
            }
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Failed to load listening history from preferences")
        }
    }

    private fun saveHistory(list: List<PlayRecord>) {
        _historyFlow.value = list
        try {
            val raw = json.encodeToString(list)
            prefs.edit().putString(KEY_HISTORY, raw).apply()
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Failed to persist listening history")
        }
    }

    /**
     * Records a playback event for [song], incrementing play count and updating timestamp.
     *
     * @param song Track that was played.
     */
    @Synchronized
    fun recordPlay(song: Song) {
        if (_paused.value) return
        val current = _historyFlow.value.toMutableList()
        val existingIndex = current.indexOfFirst { it.song.id == song.id }
        val now = System.currentTimeMillis()
        val mostRecent = current.firstOrNull()

        // Avoid double-counting when UI tap and playback observer fire together for the same start.
        if (mostRecent != null && mostRecent.song.id == song.id && (now - mostRecent.timestamp) < DUPLICATE_PLAY_DEBOUNCE_MS) {
            current[0] = mostRecent.copy(timestamp = now, song = song)
            saveHistory(current)
            return
        }

        if (existingIndex != -1) {
            val existing = current.removeAt(existingIndex)
            current.add(0, existing.copy(
                timestamp = now,
                playCount = existing.playCount + 1,
                song = song
            ))
        } else {
            current.add(0, PlayRecord(
                song = song,
                timestamp = now,
                playCount = 1
            ))
        }

        val trimmed = if (current.size > MAX_HISTORY_ITEMS) current.take(MAX_HISTORY_ITEMS) else current
        saveHistory(trimmed)
    }

    /**
     * Returns distinct recently played tracks ordered chronologically (most recent first).
     *
     * @param limit Maximum number of tracks to return.
     */
    fun getRecentlyPlayed(limit: Int = 20): List<Song> {
        return _historyFlow.value
            .sortedByDescending { it.timestamp }
            .map { it.song }
            .distinctBy { it.id }
            .take(limit)
    }

    /**
     * Returns the single most recently played track, or null if history is empty.
     */
    fun getLastPlayedSong(): Song? {
        return _historyFlow.value
            .maxByOrNull { it.timestamp }
            ?.song
    }

    /**
     * Returns songs played 2 or more times, sorted by play count descending.
     *
     * @param limit Maximum number of tracks to return.
     */
    fun getHeavyRotation(limit: Int = 10): List<Song> {
        return _historyFlow.value
            .filter { it.playCount >= 2 }
            .sortedByDescending { it.playCount }
            .map { it.song }
            .distinctBy { it.id }
            .take(limit)
    }

    /**
     * Returns top artists derived from playback history, weighted by cumulative play counts.
     * Sourced with real artwork from the tracks the user played.
     *
     * @param limit Maximum number of artists to return.
     */
    fun getTopArtists(limit: Int = 8): List<ArtistHistoryItem> {
        val artistMap = mutableMapOf<String, Pair<String, String?>>() // id -> Pair(name, artworkUrl)
        val artistPlayCounts = mutableMapOf<String, Int>()

        _historyFlow.value.forEach { record ->
            record.song.artists.forEach { artist ->
                val count = artistPlayCounts[artist.id] ?: 0
                artistPlayCounts[artist.id] = count + record.playCount
                if (!artistMap.containsKey(artist.id) || artistMap[artist.id]?.second == null) {
                    artistMap[artist.id] = Pair(artist.name, record.song.artworkUrl)
                }
            }
        }

        return artistPlayCounts.entries
            .sortedByDescending { it.value }
            .take(limit)
            .mapNotNull { entry ->
                val info = artistMap[entry.key] ?: return@mapNotNull null
                ArtistHistoryItem(
                    id = entry.key,
                    name = info.first,
                    artworkUrl = info.second,
                    playCount = entry.value
                )
            }
    }

    /**
     * Subscribes to [PlaybackManager.playbackStatus] and records a play only after
     * the track has genuinely played for at least [MIN_QUALIFIED_PLAY_MS] (15 seconds).
     * Quick skips (< 15s) are ignored so they don't distort history or recommendations.
     *
     * @param playbackManager Playback coordinator to observe.
     * @param scope Coroutine scope for observation.
     */
    fun startObserving(playbackManager: PlaybackManager, scope: CoroutineScope) {
        scope.launch {
            val tracker = PlayQualificationTracker()
            var qualifiedJob: Job? = null

            playbackManager.playbackStatus
                .collect { status ->
                    val now = System.currentTimeMillis()
                    val song = status.currentSong
                    val remainingMs = tracker.onStateChanged(
                        songId = song?.id,
                        isPlaying = status.isPlaying,
                        nowMs = now
                    )
                    qualifiedJob?.cancel()
                    qualifiedJob = null

                    if (song != null && remainingMs != null) {
                        if (remainingMs <= 0L) {
                            if (tracker.markRecorded(song.id)) {
                                recordPlay(song)
                                Timber.tag(TAG).d("Qualified play recorded: %s", song.title)
                            }
                        } else {
                            qualifiedJob = scope.launch {
                                delay(remainingMs)
                                if (tracker.markRecorded(song.id)) {
                                    recordPlay(song)
                                    Timber.tag(TAG).d("Qualified play recorded after 15s: %s", song.title)
                                }
                            }
                        }
                    }
                }
        }
    }

    /**
     * Clears all recorded listening history.
     */
    fun clearHistory() {
        saveHistory(emptyList())
    }

    /**
     * Enables or disables recording of new plays. Existing history is kept.
     */
    fun setPaused(paused: Boolean) {
        prefs.edit().putBoolean(KEY_PAUSED, paused).apply()
        _paused.value = paused
    }

    /**
     * Retrieves the persisted Speed Dial discovery songs from disk cache.
     */
    fun getCachedSpeedDial(): List<Song> {
        return try {
            val raw = prefs.getString(KEY_SPEED_DIAL_CACHE, null)
            if (!raw.isNullOrBlank()) {
                json.decodeFromString<List<Song>>(raw)
            } else {
                emptyList()
            }
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Failed to load cached speed dial from preferences")
            emptyList()
        }
    }

    /**
     * Persists the current Speed Dial discovery songs to disk cache.
     */
    fun saveCachedSpeedDial(songs: List<Song>) {
        try {
            val raw = json.encodeToString(songs)
            prefs.edit().putString(KEY_SPEED_DIAL_CACHE, raw).apply()
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Failed to persist cached speed dial")
        }
    }

    companion object {
        private const val TAG = "OM-History"
        private const val PREFS_NAME = "openmusic_listening_history"
        private const val KEY_HISTORY = "history_records_v1"
        private const val KEY_PAUSED = "history_paused_v1"
        private const val KEY_SPEED_DIAL_CACHE = "speed_dial_cache_v2"
        internal const val MIN_QUALIFIED_PLAY_MS = 15_000L
        private const val DUPLICATE_PLAY_DEBOUNCE_MS = 5_000L
        private const val MAX_HISTORY_ITEMS = 150
    }
}

/**
 * Pure state machine tracking accumulated listening time per active track so
 * quick skips don't count as plays and pauses resume cleanly without polling.
 */
internal class PlayQualificationTracker(
    private val minQualifiedMs: Long = ListeningHistoryManager.MIN_QUALIFIED_PLAY_MS
) {
    private var currentSongId: String? = null
    private var accumulatedMs: Long = 0L
    private var playingStartedAtMs: Long? = null
    private var recordedForCurrent: Boolean = false

    /**
     * Advances tracker state and returns remaining milliseconds until the track
     * qualifies as a real play, or `null` if no timer should run (paused, idle, or already recorded).
     */
    @Synchronized
    fun onStateChanged(songId: String?, isPlaying: Boolean, nowMs: Long): Long? {
        if (songId != currentSongId) {
            currentSongId = songId
            accumulatedMs = 0L
            playingStartedAtMs = null
            recordedForCurrent = false
        }
        if (songId == null || recordedForCurrent) {
            playingStartedAtMs = null
            return null
        }

        if (isPlaying) {
            if (playingStartedAtMs == null) {
                playingStartedAtMs = nowMs
            }
            val elapsed = accumulatedMs + (nowMs - (playingStartedAtMs ?: nowMs)).coerceAtLeast(0L)
            return (minQualifiedMs - elapsed).coerceAtLeast(0L)
        } else {
            playingStartedAtMs?.let { start ->
                accumulatedMs += (nowMs - start).coerceAtLeast(0L)
            }
            playingStartedAtMs = null
            return null
        }
    }

    /**
     * Marks [songId] as recorded if it is still the active unrecorded track.
     * Returns `true` only once per track session.
     */
    @Synchronized
    fun markRecorded(songId: String): Boolean {
        if (songId != currentSongId || recordedForCurrent) return false
        recordedForCurrent = true
        playingStartedAtMs = null
        return true
    }
}
