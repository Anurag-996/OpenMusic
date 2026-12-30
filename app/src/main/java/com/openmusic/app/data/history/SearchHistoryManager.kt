package com.openmusic.app.data.history

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import timber.log.Timber

/**
 * Manages persistent storage and reactive querying of recent search history queries.
 *
 * Persists recent search queries to [SharedPreferences] via kotlinx.serialization,
 * maintaining a recency-ordered, deduplicated list of search terms.
 *
 * @param context Application context used to access SharedPreferences.
 */
class SearchHistoryManager(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val _historyFlow = MutableStateFlow<List<String>>(emptyList())

    /**
     * Observable stream of recent search queries ordered by recency.
     */
    val historyFlow: StateFlow<List<String>> = _historyFlow.asStateFlow()

    private val _paused = MutableStateFlow(prefs.getBoolean(KEY_PAUSED, false))

    /** Whether new queries are currently ignored. */
    val paused: StateFlow<Boolean> = _paused.asStateFlow()

    init {
        loadHistory()
    }

    private fun loadHistory() {
        try {
            val raw = prefs.getString(KEY_SEARCH_HISTORY, null)
            if (!raw.isNullOrBlank()) {
                val list = json.decodeFromString<List<String>>(raw)
                _historyFlow.value = list
                Timber.tag(TAG).d("Loaded %d search history items", list.size)
            }
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Failed to load search history from preferences")
        }
    }

    private fun saveHistory(list: List<String>) {
        _historyFlow.value = list
        try {
            val raw = json.encodeToString(list)
            prefs.edit().putString(KEY_SEARCH_HISTORY, raw).apply()
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Failed to persist search history")
        }
    }

    /**
     * Adds or promotes [query] to the top of the recent search history.
     *
     * @param query Search query string to record.
     */
    @Synchronized
    fun addQuery(query: String) {
        if (_paused.value) return
        val trimmed = query.trim()
        if (trimmed.isBlank()) return

        val current = _historyFlow.value.toMutableList()
        current.removeAll { it.equals(trimmed, ignoreCase = true) }
        current.add(0, trimmed)

        val bounded = if (current.size > MAX_SEARCH_HISTORY) {
            current.take(MAX_SEARCH_HISTORY)
        } else {
            current
        }
        saveHistory(bounded)
    }

    /**
     * Removes an individual [query] from the search history.
     *
     * @param query Search query string to remove.
     */
    @Synchronized
    fun removeQuery(query: String) {
        val current = _historyFlow.value.toMutableList()
        val removed = current.removeAll { it.equals(query.trim(), ignoreCase = true) }
        if (removed) {
            saveHistory(current)
        }
    }

    /**
     * Clears all recorded search history.
     */
    @Synchronized
    fun clearAll() {
        saveHistory(emptyList())
    }

    /**
     * Enables or disables recording of new queries. Existing history is kept.
     */
    fun setPaused(paused: Boolean) {
        prefs.edit().putBoolean(KEY_PAUSED, paused).apply()
        _paused.value = paused
    }

    companion object {
        private const val TAG = "OM-SearchHistory"
        private const val PREFS_NAME = "openmusic_search_history"
        private const val KEY_SEARCH_HISTORY = "search_history_v1"
        private const val KEY_PAUSED = "search_paused_v1"
        private const val MAX_SEARCH_HISTORY = 40
    }
}
