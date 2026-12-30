package com.openmusic.app.data.settings

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Offline download quality tier, expressed as a ceiling over the resolver's
 * Opus-first, highest-bitrate stream selection.
 */
enum class DownloadQuality(
    val title: String,
    val subtitle: String,
    val maxBps: Long?,
    val preferOpus: Boolean
) {
    HIGH(
        title = "High",
        subtitle = "Opus ~160 kbps • ~4 MB per song",
        maxBps = null,
        preferOpus = true
    ),
    MEDIUM(
        title = "Balanced",
        subtitle = "AAC ~128 kbps • ~3 MB per song",
        maxBps = 128_000L,
        preferOpus = false
    ),
    LOW(
        title = "Data saver",
        subtitle = "AAC ~48 kbps • ~1 MB per song",
        maxBps = 48_000L,
        preferOpus = false
    );

    companion object {
        fun fromName(name: String?): DownloadQuality =
            values().firstOrNull { it.name == name } ?: HIGH
    }
}

/**
 * Persisted download preferences (SharedPreferences + hot StateFlow).
 * Defaults to [DownloadQuality.HIGH].
 */
class DownloadSettings(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _quality = MutableStateFlow(
        DownloadQuality.fromName(prefs.getString(KEY_QUALITY, null))
    )

    /** Currently selected download quality. */
    val quality: StateFlow<DownloadQuality> = _quality.asStateFlow()

    /**
     * Persists the selected download quality.
     */
    fun setQuality(quality: DownloadQuality) {
        prefs.edit().putString(KEY_QUALITY, quality.name).apply()
        _quality.value = quality
    }

    companion object {
        private const val PREFS_NAME = "download_settings"
        private const val KEY_QUALITY = "download_quality"
    }
}
