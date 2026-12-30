package com.openmusic.app.data.settings

import android.content.Context
import android.content.SharedPreferences
import com.openmusic.app.data.lyrics.LyricsProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Streaming audio quality tiers matching the flat hybrid Settings UI and mapping
 * directly to [DownloadQuality] caps over OpenMusic's InnerTube Opus/AAC resolver.
 */
enum class StreamQualityTier(
    val storageKey: String,
    val title: String,
    val description: String,
    val cellularAllowed: Boolean,
    val mappedCeiling: DownloadQuality?
) {
    AUTOMATIC(
        storageKey = "automatic",
        title = "Automatic",
        description = "Adapts to your network connection",
        cellularAllowed = true,
        mappedCeiling = null
    ),
    LOW(
        storageKey = "low",
        title = "Low",
        description = "AAC ~48–96 kbps · Minimal data",
        cellularAllowed = true,
        mappedCeiling = DownloadQuality.LOW
    ),
    NORMAL(
        storageKey = "normal",
        title = "Normal",
        description = "AAC ~128 kbps · Standard quality",
        cellularAllowed = true,
        mappedCeiling = DownloadQuality.MEDIUM
    ),
    HIGH(
        storageKey = "high",
        title = "High",
        description = "Opus ~160 kbps · Crisp adaptive audio",
        cellularAllowed = true,
        mappedCeiling = DownloadQuality.HIGH
    ),
    VERY_HIGH(
        storageKey = "very_high",
        title = "Very High",
        description = "Highest adaptive bitrate returned by CDN",
        cellularAllowed = true,
        mappedCeiling = null
    );

    companion object {
        fun fromStorage(key: String?): StreamQualityTier =
            entries.firstOrNull { it.storageKey == key } ?: VERY_HIGH
    }
}

/**
 * Relative normalization target levels in LoudnessEnhancer millibels.
 */
enum class VolumeLevel(val label: String, val targetGainMb: Int) {
    QUIET("Quiet", -300),
    NORMAL("Normal", 0),
    LOUD("Loud", 450);

    companion object {
        fun fromStorage(key: String?): VolumeLevel =
            entries.firstOrNull { it.name == key } ?: NORMAL
    }
}

/**
 * Centralized SharedPreferences-backed settings store covering all 12 Settings sub-pages
 * (Data Saver, Playback/EQ, Audio Quality, Storage Limits, Language, Explicit Content,
 * Devices & Output, Car Mode, Notifications, and Discovery Privacy).
 */
class AppSettings(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    // ── 1. Data Saver ───────────────────────────────────────────────────────
    private val _dataSaverAudio = MutableStateFlow(prefs.getBoolean(KEY_DS_AUDIO, false))
    val dataSaverAudio: StateFlow<Boolean> = _dataSaverAudio.asStateFlow()

    private val _dataSaverDownloadAudioOnly = MutableStateFlow(prefs.getBoolean(KEY_DS_DL_ONLY, false))
    val dataSaverDownloadAudioOnly: StateFlow<Boolean> = _dataSaverDownloadAudioOnly.asStateFlow()

    private val _dataSaverPauseCanvas = MutableStateFlow(prefs.getBoolean(KEY_DS_PAUSE_CANVAS, false))
    val dataSaverPauseCanvas: StateFlow<Boolean> = _dataSaverPauseCanvas.asStateFlow()

    fun setDataSaverAudio(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DS_AUDIO, enabled).apply()
        _dataSaverAudio.value = enabled
    }

    fun setDataSaverDownloadAudioOnly(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DS_DL_ONLY, enabled).apply()
        _dataSaverDownloadAudioOnly.value = enabled
    }

    fun setDataSaverPauseCanvas(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DS_PAUSE_CANVAS, enabled).apply()
        _dataSaverPauseCanvas.value = enabled
    }

    // ── 2. Playback & Equalizer ─────────────────────────────────────────────
    private val _gaplessPlayback = MutableStateFlow(prefs.getBoolean(KEY_PB_GAPLESS, true))
    val gaplessPlayback: StateFlow<Boolean> = _gaplessPlayback.asStateFlow()

    private val _automix = MutableStateFlow(prefs.getBoolean(KEY_PB_AUTOMIX, true))
    val automix: StateFlow<Boolean> = _automix.asStateFlow()

    private val _crossfadeSeconds = MutableStateFlow(prefs.getInt(KEY_PB_CROSSFADE, 3).coerceIn(0, 12))
    val crossfadeSeconds: StateFlow<Int> = _crossfadeSeconds.asStateFlow()

    private val _normalizeVolume = MutableStateFlow(prefs.getBoolean(KEY_PB_NORMALIZE, true))
    val normalizeVolume: StateFlow<Boolean> = _normalizeVolume.asStateFlow()

    private val _volumeLevel = MutableStateFlow(VolumeLevel.fromStorage(prefs.getString(KEY_PB_VOL_LEVEL, null)))
    val volumeLevel: StateFlow<VolumeLevel> = _volumeLevel.asStateFlow()

    private val _monoAudio = MutableStateFlow(prefs.getBoolean(KEY_PB_MONO, false))
    val monoAudio: StateFlow<Boolean> = _monoAudio.asStateFlow()

    private val _eqPreset = MutableStateFlow(prefs.getString(KEY_EQ_PRESET, "Flat") ?: "Flat")
    val eqPreset: StateFlow<String> = _eqPreset.asStateFlow()

    private val _eqBands = MutableStateFlow(loadEqBands(prefs))
    val eqBands: StateFlow<List<Float>> = _eqBands.asStateFlow()

    private val _lyricsProvider = MutableStateFlow(
        LyricsProvider.fromStorage(prefs.getString(KEY_PB_LYRICS_PROVIDER, null))
    )
    val lyricsProvider: StateFlow<LyricsProvider> = _lyricsProvider.asStateFlow()

    private val _lyricsKeepScreenAwake = MutableStateFlow(prefs.getBoolean(KEY_LY_KEEP_AWAKE, true))
    val lyricsKeepScreenAwake: StateFlow<Boolean> = _lyricsKeepScreenAwake.asStateFlow()

    private val _lyricsFontPercent = MutableStateFlow(
        prefs.getInt(KEY_LY_FONT_PERCENT, DEFAULT_LYRICS_FONT_PERCENT)
            .coerceIn(MIN_LYRICS_FONT_PERCENT, MAX_LYRICS_FONT_PERCENT)
    )
    val lyricsFontPercent: StateFlow<Int> = _lyricsFontPercent.asStateFlow()

    fun setGaplessPlayback(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_PB_GAPLESS, enabled).apply()
        _gaplessPlayback.value = enabled
    }

    fun setAutomix(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_PB_AUTOMIX, enabled).apply()
        _automix.value = enabled
    }

    fun setCrossfadeSeconds(seconds: Int) {
        val clamped = seconds.coerceIn(0, 12)
        prefs.edit().putInt(KEY_PB_CROSSFADE, clamped).apply()
        _crossfadeSeconds.value = clamped
    }

    fun setNormalizeVolume(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_PB_NORMALIZE, enabled).apply()
        _normalizeVolume.value = enabled
    }

    fun setVolumeLevel(level: VolumeLevel) {
        prefs.edit().putString(KEY_PB_VOL_LEVEL, level.name).apply()
        _volumeLevel.value = level
    }

    fun setMonoAudio(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_PB_MONO, enabled).apply()
        _monoAudio.value = enabled
    }

    fun setLyricsProvider(provider: LyricsProvider) {
        prefs.edit().putString(KEY_PB_LYRICS_PROVIDER, provider.storageKey).apply()
        _lyricsProvider.value = provider
    }

    fun setLyricsKeepScreenAwake(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LY_KEEP_AWAKE, enabled).apply()
        _lyricsKeepScreenAwake.value = enabled
    }

    fun setLyricsFontPercent(percent: Int) {
        val clamped = percent.coerceIn(MIN_LYRICS_FONT_PERCENT, MAX_LYRICS_FONT_PERCENT)
        prefs.edit().putInt(KEY_LY_FONT_PERCENT, clamped).apply()
        _lyricsFontPercent.value = clamped
    }

    fun selectEqPreset(preset: String) {
        val gains = EQ_PRESETS[preset] ?: _eqBands.value
        saveEqState(preset, gains)
    }

    fun setEqBand(index: Int, gainDb: Float) {
        if (index !in 0..4) return
        val updated = _eqBands.value.toMutableList()
        updated[index] = gainDb.coerceIn(-6f, 6f)
        val presetName = if (updated.all { kotlin.math.abs(it) < 0.05f }) "Flat" else "Custom"
        saveEqState(presetName, updated)
    }

    private fun saveEqState(preset: String, gains: List<Float>) {
        prefs.edit()
            .putString(KEY_EQ_PRESET, preset)
            .putString(KEY_EQ_BANDS, gains.joinToString(","))
            .apply()
        _eqPreset.value = preset
        _eqBands.value = gains
    }

    // ── 3. Audio Quality ────────────────────────────────────────────────────
    private val _wifiQuality = MutableStateFlow(StreamQualityTier.fromStorage(prefs.getString(KEY_AQ_WIFI, null)))
    val wifiQuality: StateFlow<StreamQualityTier> = _wifiQuality.asStateFlow()

    private val _cellularQuality = MutableStateFlow(
        StreamQualityTier.fromStorage(prefs.getString(KEY_AQ_CELL, StreamQualityTier.HIGH.storageKey))
    )
    val cellularQuality: StateFlow<StreamQualityTier> = _cellularQuality.asStateFlow()

    private val _autoAdjustQuality = MutableStateFlow(prefs.getBoolean(KEY_AQ_AUTO, true))
    val autoAdjustQuality: StateFlow<Boolean> = _autoAdjustQuality.asStateFlow()

    private val _downloadUsingCellular = MutableStateFlow(prefs.getBoolean(KEY_AQ_DL_CELL, false))
    val downloadUsingCellular: StateFlow<Boolean> = _downloadUsingCellular.asStateFlow()

    fun setWifiQuality(tier: StreamQualityTier) {
        prefs.edit().putString(KEY_AQ_WIFI, tier.storageKey).apply()
        _wifiQuality.value = tier
    }

    fun setCellularQuality(tier: StreamQualityTier) {
        prefs.edit().putString(KEY_AQ_CELL, tier.storageKey).apply()
        _cellularQuality.value = tier
    }

    fun setAutoAdjustQuality(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AQ_AUTO, enabled).apply()
        _autoAdjustQuality.value = enabled
    }

    fun setDownloadUsingCellular(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AQ_DL_CELL, enabled).apply()
        _downloadUsingCellular.value = enabled
    }

    // ── 4. Downloads & Storage ──────────────────────────────────────────────
    private val _cacheLimitIndex = MutableStateFlow(loadInitialCacheLimitIndex())
    val cacheLimitIndex: StateFlow<Int> = _cacheLimitIndex.asStateFlow()

    private val _offlineMode = MutableStateFlow(prefs.getBoolean(KEY_ST_OFFLINE, false))
    val offlineMode: StateFlow<Boolean> = _offlineMode.asStateFlow()

    private fun loadInitialCacheLimitIndex(): Int {
        if (prefs.contains(KEY_ST_LIMIT_IDX_V2)) {
            return prefs.getInt(KEY_ST_LIMIT_IDX_V2, DEFAULT_CACHE_LIMIT_INDEX)
                .coerceIn(0, CACHE_LIMIT_LABELS.lastIndex)
        }
        val migrated = if (prefs.contains(KEY_ST_LIMIT_IDX)) {
            (prefs.getInt(KEY_ST_LIMIT_IDX, 2).coerceIn(0, 4) + 2)
                .coerceIn(0, CACHE_LIMIT_LABELS.lastIndex)
        } else {
            DEFAULT_CACHE_LIMIT_INDEX
        }
        prefs.edit().putInt(KEY_ST_LIMIT_IDX_V2, migrated).apply()
        return migrated
    }

    fun setCacheLimitIndex(index: Int) {
        val clamped = index.coerceIn(0, CACHE_LIMIT_LABELS.lastIndex)
        prefs.edit().putInt(KEY_ST_LIMIT_IDX_V2, clamped).apply()
        _cacheLimitIndex.value = clamped
    }

    fun setOfflineMode(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ST_OFFLINE, enabled).apply()
        _offlineMode.value = enabled
    }

    fun cacheLimitBytes(): Long = CACHE_LIMIT_BYTES[_cacheLimitIndex.value]

    // ── 7. Explicit Content ─────────────────────────────────────────────────
    private val _allowExplicit = MutableStateFlow(prefs.getBoolean(KEY_EX_ALLOW, true))
    val allowExplicit: StateFlow<Boolean> = _allowExplicit.asStateFlow()

    private val _hideUnplayable = MutableStateFlow(prefs.getBoolean(KEY_EX_HIDE, false))
    val hideUnplayable: StateFlow<Boolean> = _hideUnplayable.asStateFlow()

    fun setAllowExplicit(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_EX_ALLOW, enabled).apply()
        _allowExplicit.value = enabled
    }

    fun setHideUnplayable(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_EX_HIDE, enabled).apply()
        _hideUnplayable.value = enabled
    }

    // ── 8. Devices & Output ─────────────────────────────────────────────────
    private val _selectedDeviceName = MutableStateFlow(prefs.getString(KEY_DEV_NAME, "This Phone") ?: "This Phone")
    val selectedDeviceName: StateFlow<String> = _selectedDeviceName.asStateFlow()

    private val _localDevicesOnly = MutableStateFlow(prefs.getBoolean(KEY_DEV_LOCAL, false))
    val localDevicesOnly: StateFlow<Boolean> = _localDevicesOnly.asStateFlow()

    private val _backgroundPlayback = MutableStateFlow(prefs.getBoolean(KEY_DEV_BG, true))
    val backgroundPlayback: StateFlow<Boolean> = _backgroundPlayback.asStateFlow()

    private val _lockScreenControls = MutableStateFlow(prefs.getBoolean(KEY_DEV_LOCK, true))
    val lockScreenControls: StateFlow<Boolean> = _lockScreenControls.asStateFlow()

    fun setSelectedDeviceName(name: String) {
        prefs.edit().putString(KEY_DEV_NAME, name).apply()
        _selectedDeviceName.value = name
    }

    fun setLocalDevicesOnly(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DEV_LOCAL, enabled).apply()
        _localDevicesOnly.value = enabled
    }

    fun setBackgroundPlayback(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DEV_BG, enabled).apply()
        _backgroundPlayback.value = enabled
    }

    fun setLockScreenControls(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DEV_LOCK, enabled).apply()
        _lockScreenControls.value = enabled
    }

    // ── 9. Car Mode ─────────────────────────────────────────────────────────
    private val _carAuto = MutableStateFlow(prefs.getBoolean(KEY_CAR_AUTO, true))
    val carAuto: StateFlow<Boolean> = _carAuto.asStateFlow()

    private val _carKeepAwake = MutableStateFlow(prefs.getBoolean(KEY_CAR_AWAKE, true))
    val carKeepAwake: StateFlow<Boolean> = _carKeepAwake.asStateFlow()

    private val _carLargeTouch = MutableStateFlow(prefs.getBoolean(KEY_CAR_TOUCH, true))
    val carLargeTouch: StateFlow<Boolean> = _carLargeTouch.asStateFlow()

    fun setCarAuto(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CAR_AUTO, enabled).apply()
        _carAuto.value = enabled
    }

    fun setCarKeepAwake(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CAR_AWAKE, enabled).apply()
        _carKeepAwake.value = enabled
    }

    fun setCarLargeTouch(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CAR_TOUCH, enabled).apply()
        _carLargeTouch.value = enabled
    }

    // ── 10. Notifications ───────────────────────────────────────────────────
    private val _notifMaster = MutableStateFlow(prefs.getBoolean(KEY_NO_MASTER, true))
    val notifMaster: StateFlow<Boolean> = _notifMaster.asStateFlow()

    private val _notifReleases = MutableStateFlow(prefs.getBoolean(KEY_NO_REL, true))
    val notifReleases: StateFlow<Boolean> = _notifReleases.asStateFlow()

    private val _notifPlaylists = MutableStateFlow(prefs.getBoolean(KEY_NO_PL, true))
    val notifPlaylists: StateFlow<Boolean> = _notifPlaylists.asStateFlow()

    private val _notifArtist = MutableStateFlow(prefs.getBoolean(KEY_NO_ARTIST, false))
    val notifArtist: StateFlow<Boolean> = _notifArtist.asStateFlow()

    private val _notifDownloads = MutableStateFlow(prefs.getBoolean(KEY_NO_DL, true))
    val notifDownloads: StateFlow<Boolean> = _notifDownloads.asStateFlow()

    fun setNotifMaster(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NO_MASTER, enabled).apply()
        _notifMaster.value = enabled
    }

    fun setNotifReleases(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NO_REL, enabled).apply()
        _notifReleases.value = enabled
    }

    fun setNotifPlaylists(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NO_PL, enabled).apply()
        _notifPlaylists.value = enabled
    }

    fun setNotifArtist(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NO_ARTIST, enabled).apply()
        _notifArtist.value = enabled
    }

    fun setNotifDownloads(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NO_DL, enabled).apply()
        _notifDownloads.value = enabled
    }

    // ── 11. Privacy Additions ───────────────────────────────────────────────
    private val _privateSession = MutableStateFlow(prefs.getBoolean(KEY_PR_PRIVATE, false))
    val privateSession: StateFlow<Boolean> = _privateSession.asStateFlow()

    private val _personalizedDiscovery = MutableStateFlow(prefs.getBoolean(KEY_PR_PERSON, true))
    val personalizedDiscovery: StateFlow<Boolean> = _personalizedDiscovery.asStateFlow()

    fun setPrivateSession(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_PR_PRIVATE, enabled).apply()
        _privateSession.value = enabled
    }

    fun setPersonalizedDiscovery(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_PR_PERSON, enabled).apply()
        _personalizedDiscovery.value = enabled
    }

    companion object {
        private const val PREFS_NAME = "openmusic_app_settings"

        private const val KEY_DS_AUDIO = "ds_audio"
        private const val KEY_DS_DL_ONLY = "ds_dl_only"
        private const val KEY_DS_PAUSE_CANVAS = "ds_pause_canvas"

        private const val KEY_PB_GAPLESS = "pb_gapless"
        private const val KEY_PB_AUTOMIX = "pb_automix"
        private const val KEY_PB_CROSSFADE = "pb_crossfade"
        private const val KEY_PB_NORMALIZE = "pb_normalize"
        private const val KEY_PB_VOL_LEVEL = "pb_vol_level"
        private const val KEY_PB_MONO = "pb_mono"
        private const val KEY_PB_LYRICS_PROVIDER = "pb_lyrics_provider"
        private const val KEY_LY_KEEP_AWAKE = "ly_keep_awake"
        private const val KEY_LY_FONT_PERCENT = "ly_font_percent"
        const val MIN_LYRICS_FONT_PERCENT = 80
        const val DEFAULT_LYRICS_FONT_PERCENT = 100
        const val MAX_LYRICS_FONT_PERCENT = 120
        const val LYRICS_FONT_PERCENT_STEP = 5
        private const val KEY_EQ_PRESET = "eq_preset"
        private const val KEY_EQ_BANDS = "eq_bands"

        private const val KEY_AQ_WIFI = "aq_wifi"
        private const val KEY_AQ_CELL = "aq_cell"
        private const val KEY_AQ_AUTO = "aq_auto"
        private const val KEY_AQ_DL_CELL = "aq_dl_cell"

        private const val KEY_ST_LIMIT_IDX = "st_limit_idx"
        private const val KEY_ST_LIMIT_IDX_V2 = "st_limit_idx_v2"
        private const val KEY_ST_OFFLINE = "st_offline"

        private const val KEY_EX_ALLOW = "ex_allow"
        private const val KEY_EX_HIDE = "ex_hide"

        private const val KEY_DEV_NAME = "dev_name"
        private const val KEY_DEV_LOCAL = "dev_local"
        private const val KEY_DEV_BG = "dev_bg"
        private const val KEY_DEV_LOCK = "dev_lock"

        private const val KEY_CAR_AUTO = "car_auto"
        private const val KEY_CAR_AWAKE = "car_awake"
        private const val KEY_CAR_TOUCH = "car_touch"

        private const val KEY_NO_MASTER = "no_master"
        private const val KEY_NO_REL = "no_releases"
        private const val KEY_NO_PL = "no_playlists"
        private const val KEY_NO_ARTIST = "no_artist"
        private const val KEY_NO_DL = "no_downloads"

        private const val KEY_PR_PRIVATE = "pr_private"
        private const val KEY_PR_PERSON = "pr_personalized"

        const val DEFAULT_CACHE_LIMIT_INDEX = 4
        val CACHE_LIMIT_LABELS = listOf("128 MB", "256 MB", "512 MB", "1 GB", "2 GB", "4 GB", "8 GB")
        val CACHE_LIMIT_BYTES = listOf(
            128L * 1024L * 1024L,
            256L * 1024L * 1024L,
            512L * 1024L * 1024L,
            1024L * 1024L * 1024L,
            2L * 1024L * 1024L * 1024L,
            4L * 1024L * 1024L * 1024L,
            8L * 1024L * 1024L * 1024L
        )

        val EQ_HZ_LABELS = listOf("60Hz", "230Hz", "910Hz", "3.6kHz", "14kHz")
        val EQ_CENTER_FREQS_HZ = listOf(60, 230, 910, 3600, 14000)

        val EQ_PRESETS: Map<String, List<Float>> = linkedMapOf(
            "Flat" to listOf(0f, 0f, 0f, 0f, 0f),
            "Bass Boost" to listOf(5f, 3f, 0f, 0.5f, 1f),
            "Vocal" to listOf(-1.5f, 0.5f, 3.5f, 2.5f, 0.5f),
            "Acoustic" to listOf(2f, 1f, 0.5f, 2f, 1.5f),
            "Late Night" to listOf(2f, 0.5f, -1f, -0.5f, -1.5f),
            "Electronic" to listOf(4f, 1.5f, -1f, 2.5f, 4f)
        )

        private fun prefsOf(context: Context): SharedPreferences =
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        private fun loadEqBands(prefs: SharedPreferences): List<Float> {
            val raw = prefs.getString(KEY_EQ_BANDS, null) ?: return listOf(0f, 0f, 0f, 0f, 0f)
            val parsed = raw.split(",").mapNotNull { it.toFloatOrNull()?.coerceIn(-6f, 6f) }
            return if (parsed.size == 5) parsed else listOf(0f, 0f, 0f, 0f, 0f)
        }

        fun isGaplessEnabled(context: Context): Boolean =
            prefsOf(context).getBoolean(KEY_PB_GAPLESS, true)

        fun isAutomixEnabled(context: Context): Boolean =
            prefsOf(context).getBoolean(KEY_PB_AUTOMIX, true)

        fun crossfadeSecondsSnapshot(context: Context): Int =
            prefsOf(context).getInt(KEY_PB_CROSSFADE, 3).coerceIn(0, 12)

        fun isMonoAudioEnabled(context: Context): Boolean =
            prefsOf(context).getBoolean(KEY_PB_MONO, false)

        fun isBackgroundPlaybackEnabled(context: Context): Boolean =
            prefsOf(context).getBoolean(KEY_DEV_BG, true)

        fun isLockScreenControlsEnabled(context: Context): Boolean =
            prefsOf(context).getBoolean(KEY_DEV_LOCK, true)

        fun isOfflineModeEnabled(context: Context): Boolean =
            prefsOf(context).getBoolean(KEY_ST_OFFLINE, false)

        fun isAllowExplicitEnabled(context: Context): Boolean =
            prefsOf(context).getBoolean(KEY_EX_ALLOW, true)

        fun isHideUnplayableEnabled(context: Context): Boolean =
            prefsOf(context).getBoolean(KEY_EX_HIDE, false)

        fun isPauseCanvasOnCellularEnabled(context: Context): Boolean =
            prefsOf(context).getBoolean(KEY_DS_PAUSE_CANVAS, false)

        fun isDownloadAudioOnlyEnabled(context: Context): Boolean =
            prefsOf(context).getBoolean(KEY_DS_DL_ONLY, false)

        fun isPersonalizedDiscoveryEnabled(context: Context): Boolean =
            prefsOf(context).getBoolean(KEY_PR_PERSON, true)

        fun isPrivateSessionEnabled(context: Context): Boolean =
            prefsOf(context).getBoolean(KEY_PR_PRIVATE, false)

        /** Strictly checks YouTube Music's `MUSIC_EXPLICIT_BADGE` metadata flag. */
        fun isSongExplicit(song: com.openmusic.app.domain.model.Song): Boolean =
            song.isExplicit

        fun formatStreamBadge(mimeType: String, bitrateBps: Long): String? {
            val codec = when {
                mimeType.contains("opus", ignoreCase = true) -> "OPUS"
                mimeType.contains("mp4", ignoreCase = true) || mimeType.contains("aac", ignoreCase = true) -> "AAC"
                mimeType.contains("webm", ignoreCase = true) -> "WEBM"
                else -> "AUDIO"
            }
            val kbps = (bitrateBps / 1000L).toInt()
            return if (kbps > 0) "$codec · ${kbps} kbps" else codec
        }

        fun eqBandsSnapshot(context: Context): List<Float> =
            loadEqBands(prefsOf(context))

        fun normalizeGainMbSnapshot(context: Context): Int? {
            val p = prefsOf(context)
            if (!p.getBoolean(KEY_PB_NORMALIZE, true)) return null
            return VolumeLevel.fromStorage(p.getString(KEY_PB_VOL_LEVEL, null)).targetGainMb
        }

        /**
         * Pure adaptive ceiling resolver used by both [effectiveStreamQualityCeiling] and unit tests.
         */
        fun resolveAdaptiveQualityCeiling(
            tier: StreamQualityTier,
            autoAdjust: Boolean,
            isMetered: Boolean,
            dataSaverAudio: Boolean,
            bandwidthKbps: Int?
        ): DownloadQuality? {
            if (isMetered && dataSaverAudio) return DownloadQuality.LOW
            if (tier == StreamQualityTier.AUTOMATIC || autoAdjust) {
                val adaptive = when {
                    bandwidthKbps != null && bandwidthKbps < 256 -> DownloadQuality.LOW
                    bandwidthKbps != null && bandwidthKbps < 1024 -> DownloadQuality.MEDIUM
                    isMetered -> DownloadQuality.HIGH
                    else -> null
                }
                return when {
                    tier == StreamQualityTier.AUTOMATIC -> adaptive
                    tier.mappedCeiling == null -> adaptive
                    adaptive == null -> tier.mappedCeiling
                    else -> listOf(tier.mappedCeiling, adaptive).minByOrNull { it.maxBps ?: Long.MAX_VALUE }
                }
            }
            return tier.mappedCeiling
        }

        fun effectiveStreamQualityCeiling(
            context: Context,
            isMetered: Boolean,
            bandwidthKbps: Int? = null
        ): DownloadQuality? {
            val p = prefsOf(context)
            val dataSaverAudio = p.getBoolean(KEY_DS_AUDIO, false)
            val autoAdjust = p.getBoolean(KEY_AQ_AUTO, true)
            val key = if (isMetered) {
                p.getString(KEY_AQ_CELL, StreamQualityTier.HIGH.storageKey)
            } else {
                p.getString(KEY_AQ_WIFI, StreamQualityTier.VERY_HIGH.storageKey)
            }
            return resolveAdaptiveQualityCeiling(
                tier = StreamQualityTier.fromStorage(key),
                autoAdjust = autoAdjust,
                isMetered = isMetered,
                dataSaverAudio = dataSaverAudio,
                bandwidthKbps = bandwidthKbps
            )
        }
    }
}
