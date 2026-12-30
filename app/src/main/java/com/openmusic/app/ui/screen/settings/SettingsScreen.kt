package com.openmusic.app.ui.screen.settings

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Explicit
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Lyrics
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.openmusic.app.data.settings.AppSettings
import com.openmusic.app.data.settings.ThemeSettings
import com.openmusic.app.navigation.Screen
import com.openmusic.app.ui.theme.DesignTokens
import com.openmusic.app.ui.theme.OpenMusicTheme
import kotlinx.coroutines.launch

private data class SettingsSearchEntry(
    val routeBuilder: (String?) -> String,
    val category: String,
    val focusKey: String,
    val title: String,
    val keywords: String
)

private val SETTINGS_SEARCH_INDEX = listOf(
    SettingsSearchEntry(Screen.SettingsDataSaver::createRoute, "Data Saver", "r-ds-audio", "Audio Quality Saver", "data saver cellular low 96 kbps"),
    SettingsSearchEntry(Screen.SettingsDataSaver::createRoute, "Data Saver", "r-ds-dl", "Download Audio Only", "metadata canvas cache offline sync"),
    SettingsSearchEntry(Screen.SettingsDataSaver::createRoute, "Data Saver", "r-ds-canvas", "Pause Canvas & Motion on Cellular", "animation motion cellular"),

    SettingsSearchEntry(Screen.SettingsPlayback::createRoute, "Playback", "r-pb-gapless", "Gapless Playback", "seamless transitions album"),
    SettingsSearchEntry(Screen.SettingsPlayback::createRoute, "Playback", "r-pb-automix", "Automix", "smooth transitions playlists"),
    SettingsSearchEntry(Screen.SettingsPlayback::createRoute, "Playback", "r-pb-crossfade", "Crossfade", "fade seconds overlap"),
    SettingsSearchEntry(Screen.SettingsPlayback::createRoute, "Playback", "r-pb-autoplay", "Autoplay Similar Content", "queue discovery innertube radio"),
    SettingsSearchEntry(Screen.SettingsPlayback::createRoute, "Playback", "r-pb-rpm", "Vinyl Speed (33⅓ / 45 RPM)", "turntable disc rotation speed"),
    SettingsSearchEntry(Screen.SettingsPlayback::createRoute, "Playback", "r-pb-inertia", "Spin Inertia Physics", "vinyl braking momentum"),
    SettingsSearchEntry(Screen.SettingsPlayback::createRoute, "Playback", "r-pb-norm", "Normalize Volume", "loudness level"),
    SettingsSearchEntry(Screen.SettingsPlayback::createRoute, "Playback", "r-pb-vol", "Volume Level", "quiet normal loud"),
    SettingsSearchEntry(Screen.SettingsPlayback::createRoute, "Playback", "r-pb-mono", "Mono Audio", "stereo channels"),
    SettingsSearchEntry(Screen.SettingsPlayback::createRoute, "Playback", "r-pb-eq", "Equalizer", "eq 5-band bass vocal acoustic electronic"),
    SettingsSearchEntry(Screen.SettingsPlayback::createRoute, "Playback", "r-pb-speed", "Playback Speed", "tempo rate 0.5 1.5 2x"),
    SettingsSearchEntry(Screen.SettingsPlayback::createRoute, "Playback", "r-pb-sleep", "Sleep Timer", "countdown auto pause stop"),
    SettingsSearchEntry(Screen.SettingsPlayback::createRoute, "Playback", "r-pb-remember", "Remember Shuffle & Repeat", "modes queue restart"),

    SettingsSearchEntry(Screen.SettingsLyrics::createRoute, "Lyrics", "r-ly-provider", "Lyrics Provider", "lrclib simpmusic kugou youtube music synced lrc lyrics"),
    SettingsSearchEntry(Screen.SettingsLyrics::createRoute, "Lyrics", "r-ly-awake", "Keep Screen Awake", "display timeout sleep reading lyrics"),
    SettingsSearchEntry(Screen.SettingsLyrics::createRoute, "Lyrics", "r-ly-font", "Lyrics Font Size", "text scale bigger smaller visibility"),

    SettingsSearchEntry(Screen.SettingsQuality::createRoute, "Audio Quality", "r-aq-wifi", "Wi-Fi Streaming Quality", "opus high very high automatic low normal bitrate"),
    SettingsSearchEntry(Screen.SettingsQuality::createRoute, "Audio Quality", "r-aq-cell", "Cellular Streaming Quality", "mobile data bitrate"),
    SettingsSearchEntry(Screen.SettingsQuality::createRoute, "Audio Quality", "r-aq-auto", "Auto Adjust Quality", "buffering network"),
    SettingsSearchEntry(Screen.SettingsQuality::createRoute, "Audio Quality", "r-aq-dl", "Download Quality", "offline opus balanced data saver"),
    SettingsSearchEntry(Screen.SettingsQuality::createRoute, "Audio Quality", "r-aq-dlcell", "Download Using Cellular", "mobile data offline"),

    SettingsSearchEntry(Screen.SettingsStorage::createRoute, "Downloads & Storage", "r-st-sum", "Storage Breakdown", "gb mb space downloads cache"),
    SettingsSearchEntry(Screen.SettingsStorage::createRoute, "Downloads & Storage", "r-st-limit", "Maximum Cache Limit", "512 mb 1 gb 2 gb 4 gb 8 gb"),
    SettingsSearchEntry(Screen.SettingsStorage::createRoute, "Downloads & Storage", "r-st-offline", "Offline Mode", "downloaded music only"),
    SettingsSearchEntry(Screen.SettingsStorage::createRoute, "Downloads & Storage", "r-st-clear", "Clear Cache", "free space audio artwork"),
    SettingsSearchEntry(Screen.SettingsStorage::createRoute, "Downloads & Storage", "r-st-remove", "Remove All Downloads", "delete offline"),

    SettingsSearchEntry(Screen.SettingsAppearance::createRoute, "Appearance", "r-ap-theme", "Accent Theme", "emerald midnight ruby green blue red"),
    SettingsSearchEntry(Screen.SettingsAppearance::createRoute, "Appearance", "r-ap-oled", "Pure OLED Black", "amoled true black dark"),
    SettingsSearchEntry(Screen.SettingsAppearance::createRoute, "Appearance", "r-ap-glow", "Subtle Artwork Glow", "backdrop tint"),
    SettingsSearchEntry(Screen.SettingsAppearance::createRoute, "Appearance", "r-ap-badges", "Show Audio Quality Badges", "opus adaptive lossless"),
    SettingsSearchEntry(Screen.SettingsAppearance::createRoute, "Appearance", "r-ap-compact", "Compact List Rows", "density row height 46dp 54dp"),
    SettingsSearchEntry(Screen.SettingsAppearance::createRoute, "Appearance", "r-ap-centerpiece", "Now Playing Centerpiece", "vinyl disc album art cover"),
    SettingsSearchEntry(Screen.SettingsAppearance::createRoute, "Appearance", "r-ap-artsize", "Main Player Artwork Size", "vinyl cover scale size slider percentage"),

    SettingsSearchEntry(Screen.SettingsExplicit::createRoute, "Explicit Content", "r-ex-allow", "Allow Explicit Content", "restricted clean filter"),
    SettingsSearchEntry(Screen.SettingsExplicit::createRoute, "Explicit Content", "r-ex-hide", "Hide Unplayable Songs", "unavailable tracks"),

    SettingsSearchEntry(Screen.SettingsDevices::createRoute, "Devices & Output", "r-dev-out", "Output Device", "headphones bluetooth speaker cast"),
    SettingsSearchEntry(Screen.SettingsDevices::createRoute, "Devices & Output", "r-dev-local", "Show Local Devices Only", "wifi network"),
    SettingsSearchEntry(Screen.SettingsDevices::createRoute, "Devices & Output", "r-dev-bg", "Background Playback", "minimize audio"),
    SettingsSearchEntry(Screen.SettingsDevices::createRoute, "Devices & Output", "r-dev-lock", "Lock Screen Controls", "notification player"),
    SettingsSearchEntry(Screen.SettingsDevices::createRoute, "Devices & Output", "r-dev-task", "Stop on Task Clear", "swipe kill background"),

    SettingsSearchEntry(Screen.SettingsCarMode::createRoute, "Car Mode", "r-car-auto", "Turn On Automatically", "bluetooth driving auto"),
    SettingsSearchEntry(Screen.SettingsCarMode::createRoute, "Car Mode", "r-car-awake", "Keep Screen Awake in Car View", "display sleep"),
    SettingsSearchEntry(Screen.SettingsCarMode::createRoute, "Car Mode", "r-car-touch", "Large Touch Controls", "driving buttons"),

    SettingsSearchEntry(Screen.SettingsNotifications::createRoute, "Notifications", "r-no-master", "Allow Notifications", "alerts push"),
    SettingsSearchEntry(Screen.SettingsNotifications::createRoute, "Notifications", "r-no-dl", "Offline Download Status", "downloads complete"),

    SettingsSearchEntry(Screen.SettingsPrivacy::createRoute, "Privacy & Listening History", "r-pr-sess", "Private Session", "incognito hide"),
    SettingsSearchEntry(Screen.SettingsPrivacy::createRoute, "Privacy & Listening History", "r-pr-pause", "Pause Listening History", "recording pause"),
    SettingsSearchEntry(Screen.SettingsPrivacy::createRoute, "Privacy & Listening History", "r-pr-person", "Personalized Discovery", "recommendations mixes quick picks"),
    SettingsSearchEntry(Screen.SettingsPrivacy::createRoute, "Privacy & Listening History", "r-pr-hist", "Clear Listening History", "delete history"),
    SettingsSearchEntry(Screen.SettingsPrivacy::createRoute, "Privacy & Listening History", "r-pr-search", "Clear Search History", "delete search queries"),

    SettingsSearchEntry(Screen.SettingsAbout::createRoute, "About OpenMusic", "r-ab-upd", "Check for Updates", "version updates"),
    SettingsSearchEntry(Screen.SettingsAbout::createRoute, "About OpenMusic", "r-ab-lic", "Open Source Licenses", "kotlin compose media3 coil zemer")
)

/**
 * Root Settings screen following the flat edge-to-edge Spotify + YouTube hybrid layout:
 * sticky top header with inline search transformation, zero boxed cards, zero profile banner,
 * and 4 hairline-divided groups covering all 12 Settings sub-pages.
 */
@Composable
fun SettingsScreen(
    onBackClick: () -> Unit,
    onNavigateRoute: (String) -> Unit,
    themeSettings: ThemeSettings,
    appSettings: AppSettings,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()
    val colors = OpenMusicTheme.colors
    val appVersion = rememberAppVersion()

    val selectedTheme by themeSettings.theme.collectAsState()
    val pureOled by themeSettings.pureOledBlack.collectAsState()
    val compactRows by themeSettings.compactLibraryRows.collectAsState()

    val dsAudio by appSettings.dataSaverAudio.collectAsState()
    val dsDlOnly by appSettings.dataSaverDownloadAudioOnly.collectAsState()
    val dsCanvas by appSettings.dataSaverPauseCanvas.collectAsState()
    val wifiQuality by appSettings.wifiQuality.collectAsState()
    val lyricsProvider by appSettings.lyricsProvider.collectAsState()
    val allowExplicit by appSettings.allowExplicit.collectAsState()
    val carAuto by appSettings.carAuto.collectAsState()

    var totalStorageLabel by remember { mutableStateOf("0 MB") }
    LaunchedEffect(Unit) {
        totalStorageLabel = formatStorageSize(measureDeviceUsage(context).totalBytes)
    }
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                coroutineScope.launch {
                    totalStorageLabel = formatStorageSize(measureDeviceUsage(context).totalBytes)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }

    BackHandler(enabled = searchOpen) {
        searchOpen = false
        searchQuery = ""
    }

    val trimmed = searchQuery.trim()
    val searchHits = remember(trimmed) {
        if (trimmed.isEmpty()) {
            emptyList()
        } else {
            val q = trimmed.lowercase()
            SETTINGS_SEARCH_INDEX.filter { entry ->
                entry.title.lowercase().contains(q) ||
                    entry.category.lowercase().contains(q) ||
                    entry.keywords.lowercase().contains(q)
            }
        }
    }

    val bgColor by animateColorAsState(
        targetValue = rememberSettingsBackgroundColor(pureOled),
        animationSpec = tween(200),
        label = "SettingsRootBg"
    )
    val dsActive = dsAudio || dsDlOnly || dsCanvas

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = bgColor,
        topBar = {
            FlatSettingsTopBar(
                title = "Settings",
                pureOled = pureOled,
                onBackClick = {
                    if (searchOpen) {
                        searchOpen = false
                        searchQuery = ""
                    } else {
                        onBackClick()
                    }
                },
                searchOpen = searchOpen,
                searchQuery = searchQuery,
                onSearchOpenClick = { searchOpen = true },
                onSearchQueryChange = { searchQuery = it },
                onSearchCancel = {
                    searchOpen = false
                    searchQuery = ""
                }
            )
        }
    ) { innerPadding ->
        if (searchOpen && trimmed.isNotEmpty()) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .background(bgColor),
                contentPadding = PaddingValues(
                    top = 6.dp,
                    bottom = DesignTokens.Layout.dockClearance
                )
            ) {
                if (searchHits.isEmpty()) {
                    item(key = "no_hits") {
                        Text(
                            text = "No settings match \"$trimmed\"",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                            color = Color(0xFF71717A),
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 44.dp)
                        )
                    }
                } else {
                    items(searchHits, key = { it.focusKey }) { hit ->
                        FlatSubRow(
                            title = hit.title,
                            subtitle = hit.category,
                            subtitleColor = colors.accent,
                            showChevron = true,
                            compactRows = compactRows,
                            onClick = {
                                searchOpen = false
                                searchQuery = ""
                                onNavigateRoute(hit.routeBuilder(hit.focusKey))
                            }
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .background(bgColor),
                contentPadding = PaddingValues(
                    top = 6.dp,
                    bottom = DesignTokens.Layout.dockClearance
                )
            ) {
                // Group 1
                item(key = "row_datasaver") {
                    FlatRootRow(
                        title = "Data Saver",
                        icon = Icons.Outlined.WaterDrop,
                        rightValue = if (dsActive) "On" else "Off",
                        compactRows = compactRows,
                        onClick = { onNavigateRoute(Screen.SettingsDataSaver.createRoute(null)) }
                    )
                }
                item(key = "row_playback") {
                    FlatRootRow(
                        title = "Playback",
                        icon = Icons.Outlined.PlayCircle,
                        compactRows = compactRows,
                        onClick = { onNavigateRoute(Screen.SettingsPlayback.createRoute(null)) }
                    )
                }
                item(key = "row_lyrics") {
                    FlatRootRow(
                        title = "Lyrics",
                        icon = Icons.Outlined.Lyrics,
                        rightValue = lyricsProvider.title,
                        compactRows = compactRows,
                        onClick = { onNavigateRoute(Screen.SettingsLyrics.createRoute(null)) }
                    )
                }
                item(key = "row_quality") {
                    FlatRootRow(
                        title = "Audio Quality",
                        icon = Icons.Rounded.GraphicEq,
                        rightValue = wifiQuality.title,
                        compactRows = compactRows,
                        onClick = { onNavigateRoute(Screen.SettingsQuality.createRoute(null)) }
                    )
                }
                item(key = "row_storage") {
                    FlatRootRow(
                        title = "Downloads & Storage",
                        icon = Icons.Outlined.FileDownload,
                        rightValue = totalStorageLabel,
                        compactRows = compactRows,
                        onClick = { onNavigateRoute(Screen.SettingsStorage.createRoute(null)) }
                    )
                }

                item(key = "div_1") { FlatDivider() }

                // Group 2
                item(key = "row_appearance") {
                    FlatRootRow(
                        title = "Appearance",
                        icon = Icons.Outlined.DarkMode,
                        inlineValue = selectedTheme.displayName,
                        compactRows = compactRows,
                        onClick = { onNavigateRoute(Screen.SettingsAppearance.createRoute(null)) }
                    )
                }
                item(key = "row_explicit") {
                    FlatRootRow(
                        title = "Explicit Content",
                        icon = Icons.Outlined.Explicit,
                        inlineValue = if (allowExplicit) "Allow" else "Restricted",
                        compactRows = compactRows,
                        onClick = { onNavigateRoute(Screen.SettingsExplicit.createRoute(null)) }
                    )
                }

                item(key = "div_2") { FlatDivider() }

                // Group 3
                item(key = "row_devices") {
                    FlatRootRow(
                        title = "Devices & Output",
                        icon = Icons.Outlined.Devices,
                        compactRows = compactRows,
                        onClick = { onNavigateRoute(Screen.SettingsDevices.createRoute(null)) }
                    )
                }
                item(key = "row_carmode") {
                    FlatRootRow(
                        title = "Car Mode",
                        icon = Icons.Outlined.DirectionsCar,
                        rightValue = if (carAuto) "Auto" else "Off",
                        compactRows = compactRows,
                        onClick = { onNavigateRoute(Screen.SettingsCarMode.createRoute(null)) }
                    )
                }
                item(key = "row_notifications") {
                    FlatRootRow(
                        title = "Notifications",
                        icon = Icons.Outlined.Notifications,
                        compactRows = compactRows,
                        onClick = { onNavigateRoute(Screen.SettingsNotifications.createRoute(null)) }
                    )
                }
                item(key = "row_privacy") {
                    FlatRootRow(
                        title = "Privacy & Listening History",
                        icon = Icons.Outlined.Shield,
                        compactRows = compactRows,
                        onClick = { onNavigateRoute(Screen.SettingsPrivacy.createRoute(null)) }
                    )
                }

                item(key = "div_3") { FlatDivider() }

                // Group 4
                item(key = "row_about") {
                    FlatRootRow(
                        title = "About OpenMusic",
                        iconContent = {
                            OpenMusicGlyphIcon(
                                accent = Color(0xFFD4D4D8),
                                centerColor = Color(0xFFD4D4D8),
                                showInnerRing = false,
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        rightValue = "v$appVersion",
                        compactRows = compactRows,
                        onClick = { onNavigateRoute(Screen.SettingsAbout.createRoute(null)) }
                    )
                }
            }
        }
    }
}
