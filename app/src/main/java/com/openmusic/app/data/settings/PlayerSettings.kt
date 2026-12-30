package com.openmusic.app.data.settings

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Persisted player behavior preferences (SharedPreferences + hot StateFlows).
 *
 * The playback engine and service read snapshots directly via the companion
 * helpers so background decisions never depend on a UI-bound instance.
 */
class PlayerSettings(context: Context) {

    private val prefs: android.content.SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _autoplayEnabled = MutableStateFlow(
        prefs.getBoolean(KEY_AUTOPLAY, true)
    )

    /** Whether the queue continues with related tracks when it runs out. */
    val autoplayEnabled: StateFlow<Boolean> = _autoplayEnabled.asStateFlow()

    private val _playbackSpeed = MutableStateFlow(
        prefs.getFloat(KEY_PLAYBACK_SPEED, 1f).coerceIn(0.5f, 2f)
    )

    /** Active playback speed multiplier. */
    val playbackSpeed: StateFlow<Float> = _playbackSpeed.asStateFlow()

    private val _rememberModes = MutableStateFlow(
        prefs.getBoolean(KEY_REMEMBER_MODES, true)
    )

    /** Whether shuffle and repeat modes survive restarts. */
    val rememberModes: StateFlow<Boolean> = _rememberModes.asStateFlow()

    private val _stopOnTaskClear = MutableStateFlow(
        prefs.getBoolean(KEY_STOP_ON_TASK_CLEAR, false)
    )

    /** Whether swiping the app away stops playback. */
    val stopOnTaskClear: StateFlow<Boolean> = _stopOnTaskClear.asStateFlow()

    fun setAutoplayEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTOPLAY, enabled).apply()
        _autoplayEnabled.value = enabled
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2f)
        prefs.edit().putFloat(KEY_PLAYBACK_SPEED, clamped).apply()
        _playbackSpeed.value = clamped
    }

    fun setRememberModes(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_REMEMBER_MODES, enabled).apply()
        _rememberModes.value = enabled
    }

    fun setStopOnTaskClear(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_STOP_ON_TASK_CLEAR, enabled).apply()
        _stopOnTaskClear.value = enabled
    }

    fun setShufflePersisted(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SHUFFLE, enabled).apply()
    }

    fun setRepeatModePersisted(modeName: String) {
        prefs.edit().putString(KEY_REPEAT_MODE, modeName).apply()
    }

    companion object {
        private const val PREFS_NAME = "player_settings"
        private const val KEY_AUTOPLAY = "autoplay_enabled"
        private const val KEY_PLAYBACK_SPEED = "playback_speed"
        private const val KEY_REMEMBER_MODES = "remember_modes"
        private const val KEY_STOP_ON_TASK_CLEAR = "stop_on_task_clear"
        private const val KEY_SHUFFLE = "shuffle_enabled"
        private const val KEY_REPEAT_MODE = "repeat_mode"

        private fun prefsOf(context: Context) =
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        fun isAutoplayEnabled(context: Context): Boolean =
            prefsOf(context).getBoolean(KEY_AUTOPLAY, true)

        fun persistedSpeed(context: Context): Float =
            prefsOf(context).getFloat(KEY_PLAYBACK_SPEED, 1f).coerceIn(0.5f, 2f)

        fun isRememberModes(context: Context): Boolean =
            prefsOf(context).getBoolean(KEY_REMEMBER_MODES, true)

        fun isStopOnTaskClear(context: Context): Boolean =
            prefsOf(context).getBoolean(KEY_STOP_ON_TASK_CLEAR, false)

        fun persistedShuffle(context: Context): Boolean =
            prefsOf(context).getBoolean(KEY_SHUFFLE, false)

        fun persistedRepeatMode(context: Context): String? =
            prefsOf(context).getString(KEY_REPEAT_MODE, null)
    }
}
