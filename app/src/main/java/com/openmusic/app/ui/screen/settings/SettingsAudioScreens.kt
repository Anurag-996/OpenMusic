package com.openmusic.app.ui.screen.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.openmusic.app.data.lyrics.LyricsProvider
import com.openmusic.app.data.settings.*
import com.openmusic.app.playback.PlaybackManager
import com.openmusic.app.ui.theme.OpenMusicTheme
import kotlinx.coroutines.delay

/**
 * 1. Data Saver flat sub-page matching HTML lines 1612–1639.
 */
@Composable
fun SettingsDataSaverScreen(
    appSettings: AppSettings,
    themeSettings: ThemeSettings,
    playbackManager: PlaybackManager?,
    onBackClick: () -> Unit,
    focusKey: String? = null,
    modifier: Modifier = Modifier
) {
    val pureOled by themeSettings.pureOledBlack.collectAsState()
    val compactRows by themeSettings.compactLibraryRows.collectAsState()
    val dsAudio by appSettings.dataSaverAudio.collectAsState()
    val dsDlOnly by appSettings.dataSaverDownloadAudioOnly.collectAsState()
    val dsCanvas by appSettings.dataSaverPauseCanvas.collectAsState()
    var toastMessage by remember { mutableStateOf<String?>(null) }

    val keyIndices = remember {
        mapOf("r-ds-audio" to 0, "r-ds-dl" to 1, "r-ds-canvas" to 2)
    }

    FlatSubScaffold(
        title = "Data Saver",
        pureOled = pureOled,
        onBackClick = onBackClick,
        focusKey = focusKey,
        keyIndexLookup = { keyIndices[it] },
        toastMessage = toastMessage,
        onClearToast = { toastMessage = null },
        modifier = modifier
    ) {
        item(key = "ds_audio") {
            FlatSwitchRow(
                title = "Audio Quality Saver",
                subtitle = "Sets cellular streaming to Low (~48–96 kbps) and disables animated artwork.",
                checked = dsAudio,
                compactRows = compactRows,
                highlightPulse = focusKey == "r-ds-audio",
                onCheckedChange = {
                    appSettings.setDataSaverAudio(it)
                    playbackManager?.invalidateStreamCache()
                    toastMessage = "Audio Quality Saver ${if (it) "On" else "Off"}"
                }
            )
        }
        item(key = "ds_dl") {
            FlatSwitchRow(
                title = "Download Audio Only",
                subtitle = "Reduces metadata and canvas cache during offline sync.",
                checked = dsDlOnly,
                compactRows = compactRows,
                highlightPulse = focusKey == "r-ds-dl",
                onCheckedChange = {
                    appSettings.setDataSaverDownloadAudioOnly(it)
                    toastMessage = "Download Audio Only ${if (it) "On" else "Off"}"
                }
            )
        }
        item(key = "ds_canvas") {
            FlatSwitchRow(
                title = "Pause Canvas & Motion on Cellular",
                subtitle = "Stops background loops when not connected to Wi-Fi.",
                checked = dsCanvas,
                compactRows = compactRows,
                highlightPulse = focusKey == "r-ds-canvas",
                onCheckedChange = {
                    appSettings.setDataSaverPauseCanvas(it)
                    toastMessage = "Pause Canvas on Cellular ${if (it) "On" else "Off"}"
                }
            )
        }
        item(key = "ds_div") { FlatDivider() }
        item(key = "ds_help") {
            FlatHelperCaption(
                text = "Data Saver helps reduce mobile data usage by lowering cellular audio bitrates and deferring high-resolution artwork pre-fetching until you reconnect to Wi-Fi."
            )
        }
    }
}

/**
 * 2. Playback flat sub-page matching HTML lines 1640–1745 plus interactive Equalizer,
 * Turntable & Vinyl speed/inertia, Speed & Sleep Timer pickers.
 */
@Composable
fun SettingsPlaybackScreen(
    appSettings: AppSettings,
    themeSettings: ThemeSettings,
    playbackManager: PlaybackManager?,
    onBackClick: () -> Unit,
    focusKey: String? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val playerSettings = remember(context) { PlayerSettings(context) }

    val pureOled by themeSettings.pureOledBlack.collectAsState()
    val compactRows by themeSettings.compactLibraryRows.collectAsState()
    val is45Rpm by themeSettings.vinylRpm45.collectAsState()
    val spinInertia by themeSettings.spinInertia.collectAsState()

    val gapless by appSettings.gaplessPlayback.collectAsState()
    val automix by appSettings.automix.collectAsState()
    val crossfade by appSettings.crossfadeSeconds.collectAsState()
    val normalize by appSettings.normalizeVolume.collectAsState()
    val volumeLevel by appSettings.volumeLevel.collectAsState()
    val monoAudio by appSettings.monoAudio.collectAsState()
    val eqPreset by appSettings.eqPreset.collectAsState()
    val eqBands by appSettings.eqBands.collectAsState()

    val autoplay by playerSettings.autoplayEnabled.collectAsState()
    val playbackSpeed by playerSettings.playbackSpeed.collectAsState()
    val rememberModes by playerSettings.rememberModes.collectAsState()

    val sleepEndsAt by playbackManager?.sleepTimerEndsAtMs?.collectAsState()
        ?: remember { mutableStateOf<Long?>(null) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(sleepEndsAt) {
        if (sleepEndsAt != null) {
            nowMs = System.currentTimeMillis()
            while (true) {
                delay(15_000L)
                nowMs = System.currentTimeMillis()
            }
        }
    }

    var showSpeedSheet by remember { mutableStateOf(false) }
    var showSleepSheet by remember { mutableStateOf(false) }
    var toastMessage by remember { mutableStateOf<String?>(null) }

    val speedLabel = if (playbackSpeed % 1f == 0f) "${playbackSpeed.toInt()}x" else "${playbackSpeed}x"
    val sleepLabel = sleepEndsAt?.let { endsAt ->
        val mins = ((endsAt - nowMs) / 60_000L).coerceAtLeast(1L)
        "${mins}m left"
    } ?: "Off"

    val keyIndices = remember {
        mapOf(
            "r-pb-gapless" to 0,
            "r-pb-automix" to 1,
            "r-pb-crossfade" to 2,
            "r-pb-autoplay" to 3,
            "r-pb-rpm" to 6,
            "r-pb-inertia" to 8,
            "r-pb-norm" to 11,
            "r-pb-vol" to 12,
            "r-pb-mono" to 14,
            "r-pb-eq" to 15,
            "r-pb-speed" to 18,
            "r-pb-sleep" to 19
        )
    }

    FlatSubScaffold(
        title = "Playback",
        pureOled = pureOled,
        onBackClick = onBackClick,
        focusKey = focusKey,
        keyIndexLookup = { keyIndices[it] },
        toastMessage = toastMessage,
        onClearToast = { toastMessage = null },
        modifier = modifier
    ) {
        item(key = "pb_gapless") {
            FlatSwitchRow(
                title = "Gapless Playback",
                subtitle = "Allow seamless transitions between consecutive album tracks.",
                checked = gapless,
                compactRows = compactRows,
                highlightPulse = focusKey == "r-pb-gapless",
                onCheckedChange = {
                    appSettings.setGaplessPlayback(it)
                    playbackManager?.setGaplessPlayback(it)
                    toastMessage = "Gapless Playback ${if (it) "On" else "Off"}"
                }
            )
        }
        item(key = "pb_automix") {
            FlatSwitchRow(
                title = "Automix",
                subtitle = "Allow smooth transitions between songs in curated playlists.",
                checked = automix,
                compactRows = compactRows,
                highlightPulse = focusKey == "r-pb-automix",
                onCheckedChange = {
                    appSettings.setAutomix(it)
                    playbackManager?.setAutomixEnabled(it)
                    toastMessage = "Automix ${if (it) "On" else "Off"}"
                }
            )
        }
        item(key = "pb_crossfade") {
            FlatSliderRow(
                title = "Crossfade",
                valueText = if (crossfade == 0) "Off" else "${crossfade}s",
                currentStep = crossfade,
                maxStep = 12,
                ticks = listOf("0s", "6s", "12s"),
                highlightPulse = focusKey == "r-pb-crossfade",
                onStepChange = { sec ->
                    appSettings.setCrossfadeSeconds(sec)
                    playbackManager?.setCrossfadeSeconds(sec)
                }
            )
        }
        item(key = "pb_autoplay") {
            FlatSwitchRow(
                title = "Autoplay Similar Content",
                subtitle = "Keep playing similar tracks when your queue ends.",
                checked = autoplay,
                compactRows = compactRows,
                highlightPulse = focusKey == "r-pb-autoplay",
                onCheckedChange = {
                    playerSettings.setAutoplayEnabled(it)
                    toastMessage = "Autoplay Similar Content ${if (it) "On" else "Off"}"
                }
            )
        }

        item(key = "div_turntable") { FlatDivider() }
        item(key = "sec_turntable") { FlatSectionHeader(text = "Turntable & Vinyl") }

        item(key = "pb_rpm_33") {
            FlatRadioRow(
                title = "33⅓ RPM",
                subtitle = "Standard LP rotation cadence",
                selected = !is45Rpm,
                compactRows = compactRows,
                highlightPulse = focusKey == "r-pb-rpm",
                onClick = {
                    themeSettings.setVinylRpm45(false)
                    toastMessage = "Vinyl speed: 33⅓ RPM"
                }
            )
        }
        item(key = "pb_rpm_45") {
            FlatRadioRow(
                title = "45 RPM",
                subtitle = "Brisk 7-inch single cadence",
                selected = is45Rpm,
                compactRows = compactRows,
                highlightPulse = focusKey == "r-pb-rpm",
                onClick = {
                    themeSettings.setVinylRpm45(true)
                    toastMessage = "Vinyl speed: 45 RPM"
                }
            )
        }
        item(key = "pb_inertia") {
            FlatSwitchRow(
                title = "Spin Inertia Physics",
                subtitle = "Smooth turntable spin-up and braking on play/pause.",
                checked = spinInertia,
                compactRows = compactRows,
                highlightPulse = focusKey == "r-pb-inertia",
                onCheckedChange = {
                    themeSettings.setSpinInertia(it)
                    toastMessage = "Spin Inertia Physics ${if (it) "On" else "Off"}"
                }
            )
        }

        item(key = "div_audio_proc") { FlatDivider() }
        item(key = "sec_audio_proc") { FlatSectionHeader(text = "Audio Processing") }

        item(key = "pb_norm") {
            FlatSwitchRow(
                title = "Normalize Volume",
                subtitle = "Set the same volume level for all tracks.",
                checked = normalize,
                compactRows = compactRows,
                highlightPulse = focusKey == "r-pb-norm",
                onCheckedChange = {
                    appSettings.setNormalizeVolume(it)
                    playbackManager?.applyAudioEffects()
                    toastMessage = "Normalize Volume ${if (it) "On" else "Off"}"
                }
            )
        }
        item(key = "pb_vol_hdr") {
            FlatSectionHeader(
                text = "Volume Level",
                modifier = Modifier
                    .graphicsLayer { alpha = if (normalize) 1f else 0.38f }
                    .hitPulseHighlight(focusKey == "r-pb-vol")
                    .padding(top = 0.dp)
            )
        }
        item(key = "pb_vol_seg") {
            FlatSegmentedRow(
                options = VolumeLevel.entries.map { it to it.label },
                selected = volumeLevel,
                enabled = normalize,
                onSelect = { lvl ->
                    appSettings.setVolumeLevel(lvl)
                    playbackManager?.applyAudioEffects()
                    toastMessage = "Volume level: ${lvl.label}"
                }
            )
        }
        item(key = "pb_mono") {
            FlatSwitchRow(
                title = "Mono Audio",
                subtitle = "Makes the left and right speakers play the same audio.",
                checked = monoAudio,
                compactRows = compactRows,
                highlightPulse = focusKey == "r-pb-mono",
                onCheckedChange = {
                    appSettings.setMonoAudio(it)
                    playbackManager?.setMonoAudio(it)
                    toastMessage = "Mono Audio ${if (it) "On" else "Off"}"
                }
            )
        }
        item(key = "pb_eq") {
            FlatEqualizerSection(
                activePreset = eqPreset,
                bandGainsDb = eqBands,
                highlightPulse = focusKey == "r-pb-eq",
                onPresetSelected = { preset ->
                    appSettings.selectEqPreset(preset)
                    playbackManager?.applyAudioEffects()
                },
                onBandGainChanged = { idx, gainDb ->
                    appSettings.setEqBand(idx, gainDb)
                    playbackManager?.applyAudioEffects()
                }
            )
        }

        item(key = "div_session") { FlatDivider() }
        item(key = "sec_session") { FlatSectionHeader(text = "Pace & Session") }

        item(key = "pb_speed") {
            FlatSubRow(
                title = "Playback Speed",
                subtitle = "Applies smoothly across tracks and restarts.",
                rightValue = speedLabel,
                showChevron = true,
                compactRows = compactRows,
                highlightPulse = focusKey == "r-pb-speed",
                onClick = { showSpeedSheet = true }
            )
        }
        item(key = "pb_sleep") {
            FlatSubRow(
                title = "Sleep Timer",
                subtitle = "Pause playback automatically after a countdown.",
                rightValue = sleepLabel,
                showChevron = true,
                compactRows = compactRows,
                highlightPulse = focusKey == "r-pb-sleep",
                onClick = { showSleepSheet = true }
            )
        }
        item(key = "pb_remember") {
            FlatSwitchRow(
                title = "Remember Shuffle & Repeat",
                subtitle = "Restore queue playback modes after restarting.",
                checked = rememberModes,
                compactRows = compactRows,
                onCheckedChange = {
                    playerSettings.setRememberModes(it)
                    toastMessage = "Remember Shuffle & Repeat ${if (it) "On" else "Off"}"
                }
            )
        }
    }

    if (showSpeedSheet) {
        val speeds = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)
        FlatPickerBottomSheet(
            title = "Playback Speed",
            pureOled = pureOled,
            onDismissRequest = { showSpeedSheet = false }
        ) {
            speeds.forEach { sp ->
                val label = if (sp % 1f == 0f) "${sp.toInt()}x" else "${sp}x"
                FlatRadioRow(
                    title = label,
                    subtitle = if (sp == 1f) "Default pace" else null,
                    selected = playbackSpeed == sp,
                    compactRows = compactRows,
                    onClick = {
                        playerSettings.setPlaybackSpeed(sp)
                        playbackManager?.setPlaybackSpeed(sp)
                        showSpeedSheet = false
                        toastMessage = "Playback speed: $label"
                    }
                )
            }
        }
    }

    if (showSleepSheet) {
        val options = listOf(5, 15, 30, 45, 60, 90)
        FlatPickerBottomSheet(
            title = "Sleep Timer",
            pureOled = pureOled,
            onDismissRequest = { showSleepSheet = false }
        ) {
            if (sleepEndsAt != null) {
                FlatSubRow(
                    title = "Cancel Active Timer",
                    destructive = true,
                    compactRows = compactRows,
                    onClick = {
                        playbackManager?.cancelSleepTimer()
                        showSleepSheet = false
                        toastMessage = "Sleep timer cancelled"
                    }
                )
            }
            options.forEach { mins ->
                FlatSubRow(
                    title = "$mins minutes",
                    compactRows = compactRows,
                    onClick = {
                        playbackManager?.startSleepTimer(mins)
                        showSleepSheet = false
                        toastMessage = "Sleep timer set for $mins min"
                    }
                )
            }
        }
    }
}

/**
 * Dedicated Lyrics flat sub-page letting the user choose their preferred lyrics source
 * (with automatic fallback across remaining providers and offline disk caching).
 */
@Composable
fun SettingsLyricsScreen(
    appSettings: AppSettings,
    themeSettings: ThemeSettings,
    onBackClick: () -> Unit,
    focusKey: String? = null,
    modifier: Modifier = Modifier
) {
    val pureOled by themeSettings.pureOledBlack.collectAsState()
    val compactRows by themeSettings.compactLibraryRows.collectAsState()
    val lyricsProvider by appSettings.lyricsProvider.collectAsState()
    val keepScreenAwake by appSettings.lyricsKeepScreenAwake.collectAsState()
    val fontPercent by appSettings.lyricsFontPercent.collectAsState()
    var toastMessage by remember { mutableStateOf<String?>(null) }

    val keyIndices = remember {
        mapOf(
            "r-ly-provider" to 0,
            "r-ly-awake" to 7,
            "r-ly-font" to 8
        )
    }

    FlatSubScaffold(
        title = "Lyrics",
        pureOled = pureOled,
        onBackClick = onBackClick,
        focusKey = focusKey,
        keyIndexLookup = { keyIndices[it] },
        toastMessage = toastMessage,
        onClearToast = { toastMessage = null },
        modifier = modifier
    ) {
        item(key = "sec_lyrics_provider") {
            FlatRadioSectionHeader(
                title = "Lyrics provider",
                subtitle = "Choose which source is tried first when loading lyrics.",
                modifier = Modifier.hitPulseHighlight(focusKey == "r-ly-provider")
            )
        }
        LyricsProvider.entries.forEach { provider ->
            item(key = "ly_provider_${provider.storageKey}") {
                FlatRadioRow(
                    title = provider.title,
                    subtitle = provider.subtitle,
                    selected = lyricsProvider == provider,
                    compactRows = compactRows,
                    onClick = {
                        appSettings.setLyricsProvider(provider)
                        toastMessage = "Lyrics provider: ${provider.title}"
                    }
                )
            }
        }
        item(key = "ly_div_display") { FlatDivider() }
        item(key = "sec_lyrics_display") { FlatSectionHeader(text = "Display") }
        item(key = "ly_keep_awake") {
            FlatSwitchRow(
                title = "Keep Screen Awake",
                subtitle = "Prevent the display from turning off while reading lyrics.",
                checked = keepScreenAwake,
                compactRows = compactRows,
                highlightPulse = focusKey == "r-ly-awake",
                onCheckedChange = { enabled ->
                    appSettings.setLyricsKeepScreenAwake(enabled)
                    toastMessage = "Keep Screen Awake ${if (enabled) "On" else "Off"}"
                }
            )
        }
        item(key = "ly_font_size") {
            val maxSteps = (AppSettings.MAX_LYRICS_FONT_PERCENT - AppSettings.MIN_LYRICS_FONT_PERCENT) /
                AppSettings.LYRICS_FONT_PERCENT_STEP
            val currentStep = ((fontPercent - AppSettings.MIN_LYRICS_FONT_PERCENT) /
                AppSettings.LYRICS_FONT_PERCENT_STEP).coerceIn(0, maxSteps)
            FlatSliderRow(
                title = "Font Size",
                valueText = "$fontPercent%",
                currentStep = currentStep,
                maxStep = maxSteps,
                ticks = listOf(
                    "${AppSettings.MIN_LYRICS_FONT_PERCENT}%",
                    "${AppSettings.DEFAULT_LYRICS_FONT_PERCENT}%",
                    "${AppSettings.MAX_LYRICS_FONT_PERCENT}%"
                ),
                highlightPulse = focusKey == "r-ly-font",
                onStepChange = { step ->
                    val nextPercent = AppSettings.MIN_LYRICS_FONT_PERCENT +
                        step * AppSettings.LYRICS_FONT_PERCENT_STEP
                    appSettings.setLyricsFontPercent(nextPercent)
                }
            )
        }
        item(key = "ly_font_preview") {
            val colors = OpenMusicTheme.colors
            val scale = (fontPercent / 100f).coerceIn(0.8f, 1.2f)
            val previewShape = RoundedCornerShape(14.dp)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .clip(previewShape)
                    .background(colors.surface)
                    .border(0.75.dp, colors.border, previewShape)
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Text(
                    text = "Previous line stays dimmed",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = (18f * scale).sp,
                        lineHeight = (26f * scale).sp,
                        letterSpacing = (-0.3).sp
                    ),
                    color = colors.textSecondary.copy(alpha = 0.45f)
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Current lyric line preview",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = (22f * scale).sp,
                        lineHeight = (30f * scale).sp,
                        letterSpacing = (-0.5).sp
                    ),
                    color = colors.accent
                )
            }
        }
        item(key = "ly_div") { FlatDivider() }
        item(key = "ly_help") {
            FlatHelperCaption(
                text = "If your selected provider does not have lyrics for a song, OpenMusic automatically tries the other providers and caches the result offline on your device."
            )
        }
    }
}

/**
 * 3. Audio Quality flat sub-page styled after Spotify's circular radio quality selector.
 */
private fun StreamQualityTier.spotifySubtitle(): String = when (this) {
    StreamQualityTier.AUTOMATIC -> "Adjusts your quality to suit your connection."
    StreamQualityTier.LOW -> "AAC ~48 kbps • 0.02 GB/hr"
    StreamQualityTier.NORMAL -> "AAC ~128 kbps • 0.06 GB/hr"
    StreamQualityTier.HIGH -> "Opus ~160 kbps • 0.07 GB/hr"
    StreamQualityTier.VERY_HIGH -> "Highest adaptive bitrate available (Opus/AAC)"
}

@Composable
fun SettingsQualityScreen(
    appSettings: AppSettings,
    themeSettings: ThemeSettings,
    playbackManager: PlaybackManager?,
    onBackClick: () -> Unit,
    focusKey: String? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val downloadSettings = remember(context) { DownloadSettings(context) }

    val pureOled by themeSettings.pureOledBlack.collectAsState()
    val compactRows by themeSettings.compactLibraryRows.collectAsState()

    val dsAudio by appSettings.dataSaverAudio.collectAsState()
    val wifiQuality by appSettings.wifiQuality.collectAsState()
    val cellQuality by appSettings.cellularQuality.collectAsState()
    val autoAdjust by appSettings.autoAdjustQuality.collectAsState()
    val dlUsingCell by appSettings.downloadUsingCellular.collectAsState()
    val dlQuality by downloadSettings.quality.collectAsState()

    var toastMessage by remember { mutableStateOf<String?>(null) }

    val wifiTiers = StreamQualityTier.entries
    val cellTiers = StreamQualityTier.entries.filter { it.cellularAllowed }

    val keyIndices = remember {
        mapOf(
            "r-aq-wifi" to 0,
            "r-aq-cell" to 7,
            "r-aq-auto" to 14,
            "r-aq-dl" to 16,
            "r-aq-dlcell" to 20
        )
    }

    FlatSubScaffold(
        title = "Audio Quality",
        pureOled = pureOled,
        onBackClick = onBackClick,
        focusKey = focusKey,
        keyIndexLookup = { keyIndices[it] },
        toastMessage = toastMessage,
        onClearToast = { toastMessage = null },
        modifier = modifier
    ) {
        item(key = "sec_wifi") {
            FlatRadioSectionHeader(
                title = "Wi-Fi streaming quality",
                subtitle = "Choose the quality of your audio streaming when you're connected to Wi-Fi.",
                modifier = Modifier.hitPulseHighlight(focusKey == "r-aq-wifi")
            )
        }
        wifiTiers.forEach { tier ->
            item(key = "wifi_${tier.storageKey}") {
                FlatRadioRow(
                    title = tier.title,
                    subtitle = tier.spotifySubtitle(),
                    selected = wifiQuality == tier,
                    compactRows = compactRows,
                    onClick = {
                        appSettings.setWifiQuality(tier)
                        playbackManager?.invalidateStreamCache()
                        toastMessage = "Wi-Fi streaming: ${tier.title}"
                    }
                )
            }
        }

        item(key = "div_cell") { FlatDivider() }
        item(key = "sec_cell") {
            FlatRadioSectionHeader(
                title = "Cellular streaming quality",
                subtitle = "Choose the quality of your audio streaming when you're using mobile data.",
                accentNote = if (dsAudio) "Overridden by Data Saver (Low)" else null,
                modifier = Modifier.hitPulseHighlight(focusKey == "r-aq-cell")
            )
        }
        cellTiers.forEach { tier ->
            item(key = "cell_${tier.storageKey}") {
                val active = if (dsAudio) tier == StreamQualityTier.LOW else cellQuality == tier
                FlatRadioRow(
                    title = tier.title,
                    subtitle = tier.spotifySubtitle(),
                    selected = active,
                    compactRows = compactRows,
                    modifier = Modifier.graphicsLayer { alpha = if (dsAudio) 0.45f else 1f },
                    onClick = {
                        if (dsAudio) {
                            toastMessage = "Disable Audio Quality Saver to change cellular quality"
                        } else {
                            appSettings.setCellularQuality(tier)
                            playbackManager?.invalidateStreamCache()
                            toastMessage = "Cellular streaming: ${tier.title}"
                        }
                    }
                )
            }
        }

        item(key = "div_auto") { FlatDivider() }
        item(key = "aq_auto") {
            FlatSwitchRow(
                title = "Auto Adjust Quality",
                subtitle = "Recommended setting: lowers quality when your connection is slow.",
                checked = autoAdjust,
                compactRows = compactRows,
                highlightPulse = focusKey == "r-aq-auto",
                onCheckedChange = {
                    appSettings.setAutoAdjustQuality(it)
                    playbackManager?.invalidateStreamCache()
                    toastMessage = "Auto Adjust Quality ${if (it) "On" else "Off"}"
                }
            )
        }

        item(key = "div_dl_q") { FlatDivider() }
        item(key = "sec_dl_q") {
            FlatRadioSectionHeader(
                title = "Download quality",
                subtitle = "Choose the audio quality used for songs saved offline.",
                modifier = Modifier.hitPulseHighlight(focusKey == "r-aq-dl")
            )
        }
        DownloadQuality.entries.forEach { dq ->
            item(key = "dl_${dq.name}") {
                FlatRadioRow(
                    title = dq.title,
                    subtitle = dq.subtitle,
                    selected = dlQuality == dq,
                    compactRows = compactRows,
                    onClick = {
                        downloadSettings.setQuality(dq)
                        toastMessage = "Download quality: ${dq.title}"
                    }
                )
            }
        }
        item(key = "aq_dl_cell") {
            FlatSwitchRow(
                title = "Download Using Cellular",
                subtitle = "Allow offline downloads over mobile data.",
                checked = dlUsingCell,
                compactRows = compactRows,
                highlightPulse = focusKey == "r-aq-dlcell",
                onCheckedChange = {
                    appSettings.setDownloadUsingCellular(it)
                    toastMessage = "Download Using Cellular ${if (it) "On" else "Off"}"
                }
            )
        }
    }
}
