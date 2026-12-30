package com.openmusic.app.data.history

import android.content.Context
import android.content.SharedPreferences
import com.openmusic.app.domain.model.Song
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import timber.log.Timber

/**
 * Persisted snapshot of a liked track and when it was liked.
 */
@Serializable
data class LikedSongRecord(
    val song: Song,
    val likedAt: Long
)

/**
 * Sorting choices for the Liked Songs playlist view.
 */
enum class LikedSongsSort(val label: String) {
    RECENT("Recently Liked"),
    TITLE("Title A–Z"),
    ARTIST("Artist A–Z")
}

/**
 * Pure helper to order [records] according to [sort].
 */
fun sortLikedSongRecords(
    records: List<LikedSongRecord>,
    sort: LikedSongsSort
): List<LikedSongRecord> = when (sort) {
    LikedSongsSort.RECENT -> records.sortedByDescending { it.likedAt }
    LikedSongsSort.TITLE -> records.sortedBy { it.song.title.lowercase() }
    LikedSongsSort.ARTIST -> records.sortedBy { it.song.artistNames.lowercase() }
}

/**
 * Pure helper applying a like toggle to an existing newest-first list.
 * Returns `(updatedList, isNowLiked)`.
 */
fun applyLikeToggle(
    current: List<LikedSongRecord>,
    song: Song,
    nowMs: Long,
    maxItems: Int = LikedSongsManager.MAX_LIKED_SONGS
): Pair<List<LikedSongRecord>, Boolean> {
    val existingIndex = current.indexOfFirst { it.song.id == song.id }
    return if (existingIndex != -1) {
        current.filterNot { it.song.id == song.id } to false
    } else {
        val next = (listOf(LikedSongRecord(song = song.copy(isLiked = true), likedAt = nowMs)) + current)
            .let { list -> if (list.size > maxItems) list.take(maxItems) else list }
        next to true
    }
}

/**
 * Manages persistent storage and reactive updates for Liked Songs.
 *
 * Kept separate from [ListeningHistoryManager] so clearing listening history
 * never removes the user's liked songs.
 */
class LikedSongsManager(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val _likedFlow = MutableStateFlow<List<LikedSongRecord>>(emptyList())
    val likedFlow: StateFlow<List<LikedSongRecord>> = _likedFlow.asStateFlow()

    private val _likedIdsFlow = MutableStateFlow<Set<String>>(emptySet())
    val likedIdsFlow: StateFlow<Set<String>> = _likedIdsFlow.asStateFlow()

    init {
        loadLikedSongs()
    }

    private fun loadLikedSongs() {
        try {
            val raw = prefs.getString(KEY_LIKED_SONGS, null)
            if (!raw.isNullOrBlank()) {
                val list = json.decodeFromString<List<LikedSongRecord>>(raw)
                val normalized = list
                    .distinctBy { it.song.id }
                    .sortedByDescending { it.likedAt }
                    .map { it.copy(song = it.song.copy(isLiked = true)) }
                _likedFlow.value = normalized
                _likedIdsFlow.value = normalized.mapTo(HashSet(normalized.size)) { it.song.id }
                Timber.tag(TAG).d("Loaded %d liked songs", normalized.size)
            }
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Failed to load liked songs from preferences")
        }
    }

    private fun saveLikedSongs(list: List<LikedSongRecord>) {
        _likedFlow.value = list
        _likedIdsFlow.value = list.mapTo(HashSet(list.size)) { it.song.id }
        try {
            val raw = json.encodeToString(list)
            prefs.edit().putString(KEY_LIKED_SONGS, raw).apply()
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Failed to persist liked songs")
        }
    }

    fun isLiked(songId: String): Boolean = songId in _likedIdsFlow.value

    /**
     * Toggles the liked state for [song]. Returns `true` if the song is now liked.
     */
    @Synchronized
    fun toggleLike(song: Song): Boolean {
        val (updated, nowLiked) = applyLikeToggle(
            current = _likedFlow.value,
            song = song,
            nowMs = System.currentTimeMillis()
        )
        saveLikedSongs(updated)
        return nowLiked
    }

    /**
     * Marks [song] as liked without toggling it off if already present.
     */
    @Synchronized
    fun like(song: Song) {
        if (isLiked(song.id)) return
        val (updated, _) = applyLikeToggle(
            current = _likedFlow.value,
            song = song,
            nowMs = System.currentTimeMillis()
        )
        saveLikedSongs(updated)
    }

    /**
     * Removes [songId] from liked songs.
     */
    @Synchronized
    fun unlike(songId: String) {
        val current = _likedFlow.value
        if (current.none { it.song.id == songId }) return
        saveLikedSongs(current.filterNot { it.song.id == songId })
    }

    /**
     * Clears every liked song.
     */
    @Synchronized
    fun clearAll() {
        saveLikedSongs(emptyList())
    }

    companion object {
        private const val TAG = "OM-Likes"
        private const val PREFS_NAME = "openmusic_likes_prefs"
        private const val KEY_LIKED_SONGS = "liked_songs_json"
        const val MAX_LIKED_SONGS = 1000
    }
}
