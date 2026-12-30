package com.openmusic.app.ui.screen.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.StatFs
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import coil.imageLoader
import com.openmusic.app.R
import com.openmusic.app.data.history.ListeningHistoryManager
import com.openmusic.app.data.history.SearchHistoryManager
import com.openmusic.app.data.settings.AppSettings
import com.openmusic.app.data.settings.PlayerSettings
import com.openmusic.app.data.settings.ThemeSettings
import com.openmusic.app.data.update.AppUpdateChecker
import com.openmusic.app.data.update.AppUpdateInfo
import com.openmusic.app.data.update.UpdateCheckResult
import com.openmusic.app.playback.PlaybackManager
import com.openmusic.app.ui.theme.OpenMusicTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

internal data class DeviceStorageUsage(
    val downloadsBytes: Long = 0L,
    val artworkBytes: Long = 0L,
    val audioBytes: Long = 0L,
    val appBytes: Long = 0L,
    val freeBytes: Long = 0L
) {
    val cacheBytes: Long get() = artworkBytes + audioBytes
    val totalBytes: Long get() = downloadsBytes + cacheBytes + appBytes
}

@OptIn(coil.annotation.ExperimentalCoilApi::class)
internal suspend fun measureDeviceUsage(context: Context): DeviceStorageUsage =
    withContext(Dispatchers.IO) {
        val coilCache = context.imageLoader.diskCache
        val artBytes = runCatching { coilCache?.size ?: 0L }.getOrDefault(0L)
        val coilDir = runCatching { coilCache?.directory?.toFile()?.canonicalFile }.getOrNull()
        val tempBytes = runCatching {
            listOfNotNull(context.cacheDir, context.externalCacheDir)
                .distinctBy { it.canonicalPath }
                .sumOf { directorySizeExcluding(it, coilDir) }
        }.getOrDefault(0L)
        val apkBytes = runCatching {
            File(context.applicationInfo.sourceDir).length()
        }.getOrDefault(0L)
        val availBytes = runCatching {
            StatFs(context.filesDir.absolutePath).availableBytes
        }.getOrDefault(0L)
        val downloadsBytes = runCatching {
            com.openmusic.app.data.download.OfflineDownloadManager.directorySize(
                com.openmusic.app.data.download.OfflineDownloadManager.downloadsDirectory(context)
            )
        }.getOrDefault(0L)
        DeviceStorageUsage(
            downloadsBytes = downloadsBytes,
            artworkBytes = artBytes,
            audioBytes = tempBytes,
            appBytes = apkBytes,
            freeBytes = availBytes
        )
    }

private fun directorySizeExcluding(dir: File, excluded: File?): Long {
    val canonicalDir = runCatching { dir.canonicalFile }.getOrNull() ?: return 0L
    if (excluded != null && canonicalDir == excluded) return 0L
    val children = canonicalDir.listFiles() ?: return 0L
    var total = 0L
    for (child in children) {
        total += if (child.isDirectory) directorySizeExcluding(child, excluded) else child.length()
    }
    return total
}

@OptIn(coil.annotation.ExperimentalCoilApi::class)
private fun trimTempCacheToLimit(context: Context, limitBytes: Long) {
    val coilDir = runCatching {
        context.imageLoader.diskCache?.directory?.toFile()?.canonicalFile
    }.getOrNull()
    val files = mutableListOf<File>()
    listOfNotNull(context.cacheDir, context.externalCacheDir)
        .distinctBy { runCatching { it.canonicalPath }.getOrNull() }
        .forEach { dir ->
            collectCacheFiles(dir, coilDir, files)
        }
    var total = files.sumOf { it.length() }
    if (total <= limitBytes) return
    files.sortBy { it.lastModified() }
    for (file in files) {
        if (total <= limitBytes) break
        val size = file.length()
        if (file.delete()) total -= size
    }
}

private fun collectCacheFiles(dir: File, excluded: File?, out: MutableList<File>) {
    val canonicalDir = runCatching { dir.canonicalFile }.getOrNull() ?: return
    if (excluded != null && canonicalDir == excluded) return
    canonicalDir.listFiles()?.forEach { child ->
        if (child.isDirectory) collectCacheFiles(child, excluded, out) else out.add(child)
    }
}

@OptIn(coil.annotation.ExperimentalCoilApi::class)
private fun clearTempCacheFiles(context: Context) {
    val coilDir = runCatching {
        context.imageLoader.diskCache?.directory?.toFile()?.canonicalFile
    }.getOrNull()
    listOfNotNull(context.cacheDir, context.externalCacheDir)
        .distinctBy { runCatching { it.canonicalPath }.getOrNull() }
        .forEach { dir ->
            dir.listFiles()?.forEach { child ->
                val canonicalChild = runCatching { child.canonicalFile }.getOrNull()
                if (coilDir == null || canonicalChild != coilDir) {
                    child.deleteRecursively()
                }
            }
        }
}

internal fun formatStorageSize(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return "${(kb * 10).toInt() / 10.0} KB"
    val mb = kb / 1024.0
    if (mb < 1024.0) return "${(mb * 10).toInt() / 10.0} MB"
    return String.format("%.2f GB", mb / 1024.0)
}

/**
 * 4. Downloads & Storage flat sub-page matching HTML lines 1814–1870.
 */
@OptIn(ExperimentalLayoutApi::class, coil.annotation.ExperimentalCoilApi::class)
@Composable
fun SettingsStorageScreen(
    appSettings: AppSettings,
    themeSettings: ThemeSettings,
    playbackManager: PlaybackManager?,
    onBackClick: () -> Unit,
    focusKey: String? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = OpenMusicTheme.colors
    val coroutineScope = rememberCoroutineScope()

    val pureOled by themeSettings.pureOledBlack.collectAsState()
    val compactRows by themeSettings.compactLibraryRows.collectAsState()
    val cacheLimitIdx by appSettings.cacheLimitIndex.collectAsState()
    val offlineMode by appSettings.offlineMode.collectAsState()

    var usage by remember { mutableStateOf(DeviceStorageUsage()) }
    var confirmTarget by remember { mutableStateOf<String?>(null) }
    var toastMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        usage = measureDeviceUsage(context)
    }

    val total = usage.totalBytes
    val scale = (total + 50L * 1024L * 1024L).coerceAtLeast(100L * 1024L * 1024L).toFloat()
    val freeText = if (usage.freeBytes > 0L) "${formatStorageSize(usage.freeBytes)} free" else "On device"

    val keyIndices = remember {
        mapOf(
            "r-st-sum" to 0,
            "r-st-limit" to 1,
            "r-st-offline" to 3,
            "r-st-clear" to 4,
            "r-st-remove" to 5
        )
    }

    FlatSubScaffold(
        title = "Downloads & Storage",
        pureOled = pureOled,
        onBackClick = onBackClick,
        focusKey = focusKey,
        keyIndexLookup = { keyIndices[it] },
        toastMessage = toastMessage,
        onClearToast = { toastMessage = null },
        modifier = modifier
    ) {
        item(key = "st_summary") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .hitPulseHighlight(focusKey == "r-st-sum")
                    .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 14.dp)
            ) {
                Text(
                    text = formatStorageSize(total),
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.6).sp,
                        fontFeatureSettings = "tnum"
                    ),
                    color = Color.White
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Used on device · $freeText",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                    color = Color(0xFF8E8E93)
                )
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.10f)),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (usage.downloadsBytes > 0L) {
                        Box(
                            modifier = Modifier
                                .weight((usage.downloadsBytes / scale).coerceAtLeast(0.02f))
                                .fillMaxHeight()
                                .background(colors.accent)
                        )
                    }
                    if (usage.audioBytes > 0L) {
                        Box(
                            modifier = Modifier
                                .weight((usage.audioBytes / scale).coerceAtLeast(0.02f))
                                .fillMaxHeight()
                                .background(Color(0xFFA1A1AA))
                        )
                    }
                    if (usage.artworkBytes > 0L) {
                        Box(
                            modifier = Modifier
                                .weight((usage.artworkBytes / scale).coerceAtLeast(0.02f))
                                .fillMaxHeight()
                                .background(Color(0xFF52525B))
                        )
                    }
                    if (usage.appBytes > 0L) {
                        Box(
                            modifier = Modifier
                                .weight((usage.appBytes / scale).coerceAtLeast(0.02f))
                                .fillMaxHeight()
                                .background(Color(0xFF3F3F46))
                        )
                    }
                    val unusedWeight = ((scale - total) / scale).coerceAtLeast(0f)
                    if (unusedWeight > 0.01f) {
                        Spacer(modifier = Modifier.weight(unusedWeight))
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StorageLegendDot(colors.accent, "Downloads (${formatStorageSize(usage.downloadsBytes)})")
                    StorageLegendDot(Color(0xFFA1A1AA), "Audio Cache (${formatStorageSize(usage.audioBytes)})")
                    StorageLegendDot(Color(0xFF52525B), "Artwork (${formatStorageSize(usage.artworkBytes)})")
                    StorageLegendDot(Color(0xFF3F3F46), "App (${formatStorageSize(usage.appBytes)})")
                }
            }
        }

        item(key = "st_limit") {
            FlatSliderRow(
                title = "Maximum Cache Limit",
                valueText = AppSettings.CACHE_LIMIT_LABELS[cacheLimitIdx],
                currentStep = cacheLimitIdx,
                maxStep = AppSettings.CACHE_LIMIT_LABELS.lastIndex,
                ticks = listOf("128 MB", "1 GB", "8 GB"),
                highlightPulse = focusKey == "r-st-limit",
                onStepChange = { idx ->
                    appSettings.setCacheLimitIndex(idx)
                    coroutineScope.launch(Dispatchers.IO) {
                        trimTempCacheToLimit(context, appSettings.cacheLimitBytes())
                        val refreshed = measureDeviceUsage(context)
                        withContext(Dispatchers.Main) { usage = refreshed }
                    }
                }
            )
        }

        item(key = "st_div") { FlatDivider() }

        item(key = "st_offline") {
            FlatSwitchRow(
                title = "Offline Mode",
                subtitle = "Disables streaming and plays downloaded music only.",
                checked = offlineMode,
                compactRows = compactRows,
                highlightPulse = focusKey == "r-st-offline",
                onCheckedChange = {
                    appSettings.setOfflineMode(it)
                    toastMessage = "Offline Mode ${if (it) "On" else "Off"}"
                }
            )
        }

        item(key = "st_clear") {
            FlatSubRow(
                title = "Clear Cache",
                subtitle = "Frees ${formatStorageSize(usage.cacheBytes)} without removing your downloads.",
                showChevron = true,
                compactRows = compactRows,
                highlightPulse = focusKey == "r-st-clear",
                onClick = {
                    if (usage.cacheBytes <= 0L) {
                        toastMessage = "Cache is already empty"
                    } else {
                        confirmTarget = "clear_cache"
                    }
                }
            )
        }

        item(key = "st_remove") {
            FlatSubRow(
                title = "Remove All Downloads",
                subtitle = if (usage.downloadsBytes > 0L) {
                    "Deletes ${formatStorageSize(usage.downloadsBytes)} of offline music from this device."
                } else {
                    "No offline downloads stored on this device."
                },
                destructive = true,
                compactRows = compactRows,
                highlightPulse = focusKey == "r-st-remove",
                onClick = {
                    if (usage.downloadsBytes <= 0L) {
                        toastMessage = "No downloads to remove"
                    } else {
                        confirmTarget = "remove_downloads"
                    }
                }
            )
        }
    }

    when (confirmTarget) {
        "clear_cache" -> {
            val freedLabel = formatStorageSize(usage.cacheBytes)
            FlatConfirmBottomSheet(
                title = "Clear Cache?",
                message = "This will free $freedLabel of temporary audio and artwork cache. Your downloaded music will not be affected.",
                confirmLabel = "Clear Cache",
                destructive = false,
                pureOled = pureOled,
                onDismissRequest = { confirmTarget = null },
                onConfirm = {
                    confirmTarget = null
                    coroutineScope.launch {
                        withContext(Dispatchers.IO) {
                            runCatching {
                                context.imageLoader.diskCache?.clear()
                                context.imageLoader.memoryCache?.clear()
                                clearTempCacheFiles(context)
                            }
                        }
                        playbackManager?.invalidateStreamCache()
                        usage = measureDeviceUsage(context)
                        toastMessage = "Cleared $freedLabel of cache"
                    }
                }
            )
        }
        "remove_downloads" -> {
            FlatConfirmBottomSheet(
                title = "Remove All Downloads?",
                message = "This will delete all offline tracks from this device.",
                confirmLabel = "Remove All",
                destructive = true,
                pureOled = pureOled,
                onDismissRequest = { confirmTarget = null },
                onConfirm = {
                    confirmTarget = null
                    coroutineScope.launch {
                        val freed = (context.applicationContext as? com.openmusic.app.OpenMusicApplication)
                            ?.offlineDownloadManager
                            ?.removeAllDownloads()
                            ?: 0L
                        usage = measureDeviceUsage(context)
                        toastMessage = if (freed > 0L) {
                            "Removed ${formatStorageSize(freed)} of downloads"
                        } else {
                            "All downloads removed"
                        }
                    }
                }
            )
        }
    }
}

@Composable
private fun StorageLegendDot(dotColor: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 12.sp,
                fontFeatureSettings = "tnum"
            ),
            color = Color(0xFF8E8E93)
        )
    }
}

/**
 * 7. Explicit Content flat sub-page matching HTML lines 1943–1959.
 */
@Composable
fun SettingsExplicitScreen(
    appSettings: AppSettings,
    themeSettings: ThemeSettings,
    onBackClick: () -> Unit,
    focusKey: String? = null,
    modifier: Modifier = Modifier
) {
    val pureOled by themeSettings.pureOledBlack.collectAsState()
    val compactRows by themeSettings.compactLibraryRows.collectAsState()
    val allowExplicit by appSettings.allowExplicit.collectAsState()
    val hideUnplayable by appSettings.hideUnplayable.collectAsState()
    var toastMessage by remember { mutableStateOf<String?>(null) }

    FlatSubScaffold(
        title = "Explicit Content",
        pureOled = pureOled,
        onBackClick = onBackClick,
        focusKey = focusKey,
        keyIndexLookup = {
            when (it) {
                "r-ex-allow" -> 0
                "r-ex-hide" -> 1
                else -> null
            }
        },
        toastMessage = toastMessage,
        onClearToast = { toastMessage = null },
        modifier = modifier
    ) {
        item(key = "ex_allow") {
            FlatSwitchRow(
                title = "Allow Explicit Content",
                subtitle = if (allowExplicit) {
                    "Explicit tracks can be played across OpenMusic."
                } else {
                    "Explicit songs are skipped and hidden from discovery."
                },
                checked = allowExplicit,
                compactRows = compactRows,
                highlightPulse = focusKey == "r-ex-allow",
                onCheckedChange = {
                    appSettings.setAllowExplicit(it)
                    toastMessage = "Explicit Content ${if (it) "On" else "Off"}"
                }
            )
        }
        item(key = "ex_hide") {
            FlatSwitchRow(
                title = "Hide Unplayable Songs",
                subtitle = "Hide tracks that are unavailable in your region or offline.",
                checked = hideUnplayable,
                compactRows = compactRows,
                highlightPulse = focusKey == "r-ex-hide",
                onCheckedChange = {
                    appSettings.setHideUnplayable(it)
                    toastMessage = "Hide Unplayable Songs ${if (it) "On" else "Off"}"
                }
            )
        }
    }
}

private data class OutputRouteItem(val name: String, val detail: String)

private fun openSystemMediaOutputSwitcher(context: Context): Boolean {
    val candidates = listOf(
        Intent("com.android.settings.panel.action.MEDIA_OUTPUT"),
        Intent(Settings.Panel.ACTION_VOLUME),
        Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
    )
    for (intent in candidates) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (runCatching { context.startActivity(intent) }.isSuccess) {
            return true
        }
    }
    return false
}

private fun queryAndroidOutputRoutes(context: Context): List<OutputRouteItem> {
    val routes = mutableListOf(OutputRouteItem("This Phone", "Internal Speaker"))
    runCatching {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).forEach { dev ->
            val label = dev.productName?.toString()?.trim()?.takeIf { it.isNotEmpty() }
            when (dev.type) {
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ->
                    routes.add(OutputRouteItem(label ?: "Bluetooth Audio", "Bluetooth A2DP · Connected"))
                AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLE_SPEAKER ->
                    routes.add(OutputRouteItem(label ?: "BLE Audio", "Bluetooth LE · Connected"))
                AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES ->
                    routes.add(OutputRouteItem(label ?: "Wired Headphones", "3.5mm / Jack · Connected"))
                AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE ->
                    routes.add(OutputRouteItem(label ?: "USB Audio", "USB DAC · Connected"))
                else -> {}
            }
        }
    }
    return routes.distinctBy { it.name }
}

/**
 * 8. Devices & Output flat sub-page matching HTML lines 1960–2005 with live AudioManager routing.
 */
@Composable
fun SettingsDevicesScreen(
    appSettings: AppSettings,
    themeSettings: ThemeSettings,
    onBackClick: () -> Unit,
    focusKey: String? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val playerSettings = remember(context) { PlayerSettings(context) }
    val colors = OpenMusicTheme.colors

    val pureOled by themeSettings.pureOledBlack.collectAsState()
    val compactRows by themeSettings.compactLibraryRows.collectAsState()
    val activeDevice by appSettings.selectedDeviceName.collectAsState()
    val localOnly by appSettings.localDevicesOnly.collectAsState()
    val bgPlayback by appSettings.backgroundPlayback.collectAsState()
    val lockControls by appSettings.lockScreenControls.collectAsState()
    val stopOnTaskClear by playerSettings.stopOnTaskClear.collectAsState()

    val routes = remember(context) { queryAndroidOutputRoutes(context) }
    val effectiveActive = if (routes.any { it.name == activeDevice }) activeDevice else "This Phone"
    var toastMessage by remember { mutableStateOf<String?>(null) }

    val keyIndices = remember {
        mapOf(
            "r-dev-out" to 0,
            "r-dev-local" to routes.size + 2,
            "r-dev-bg" to routes.size + 3,
            "r-dev-lock" to routes.size + 4,
            "r-dev-task" to routes.size + 5
        )
    }

    FlatSubScaffold(
        title = "Devices & Output",
        pureOled = pureOled,
        onBackClick = onBackClick,
        focusKey = focusKey,
        keyIndexLookup = { keyIndices[it] },
        toastMessage = toastMessage,
        onClearToast = { toastMessage = null },
        modifier = modifier
    ) {
        item(key = "sec_out") {
            FlatSectionHeader(
                text = "Select Output",
                modifier = Modifier.hitPulseHighlight(focusKey == "r-dev-out")
            )
        }
        routes.forEach { dev ->
            item(key = "dev_${dev.name}") {
                val active = effectiveActive == dev.name
                FlatRadioRow(
                    title = if (active) "${dev.name} · Active" else dev.name,
                    subtitle = dev.detail,
                    titleColor = if (active) colors.accent else colors.textPrimary,
                    titleWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                    selected = active,
                    compactRows = compactRows,
                    onClick = {
                        appSettings.setSelectedDeviceName(dev.name)
                        val switched = openSystemMediaOutputSwitcher(context)
                        toastMessage = if (switched) "Opening system audio output" else "Selected: ${dev.name}"
                    }
                )
            }
        }

        item(key = "div_dev") { FlatDivider() }

        item(key = "dev_local") {
            FlatSwitchRow(
                title = "Show Local Devices Only",
                subtitle = "Only show devices connected to your current Wi-Fi network.",
                checked = localOnly,
                compactRows = compactRows,
                highlightPulse = focusKey == "r-dev-local",
                onCheckedChange = {
                    appSettings.setLocalDevicesOnly(it)
                    toastMessage = "Local Devices Only ${if (it) "On" else "Off"}"
                }
            )
        }
        item(key = "dev_bg") {
            FlatSwitchRow(
                title = "Background Playback",
                subtitle = "Keep audio playing when OpenMusic is minimized.",
                checked = bgPlayback,
                compactRows = compactRows,
                highlightPulse = focusKey == "r-dev-bg",
                onCheckedChange = {
                    appSettings.setBackgroundPlayback(it)
                    toastMessage = "Background Playback ${if (it) "On" else "Off"}"
                }
            )
        }
        item(key = "dev_lock") {
            FlatSwitchRow(
                title = "Lock Screen Controls",
                subtitle = "Show artwork and playback controls on lock screen.",
                checked = lockControls,
                compactRows = compactRows,
                highlightPulse = focusKey == "r-dev-lock",
                onCheckedChange = {
                    appSettings.setLockScreenControls(it)
                    com.openmusic.app.playback.service.OpenMusicPlaybackService.refreshLockScreenVisibility(context)
                    toastMessage = "Lock Screen Controls ${if (it) "On" else "Off"}"
                }
            )
        }
        item(key = "dev_task") {
            FlatSwitchRow(
                title = "Stop on Task Clear",
                subtitle = "Stop playing when OpenMusic is swiped from recents.",
                checked = stopOnTaskClear,
                compactRows = compactRows,
                highlightPulse = focusKey == "r-dev-task",
                onCheckedChange = {
                    playerSettings.setStopOnTaskClear(it)
                    toastMessage = "Stop on Task Clear ${if (it) "On" else "Off"}"
                }
            )
        }
    }
}

/**
 * 9. Car Mode flat sub-page matching HTML lines 2006–2029.
 */
@Composable
fun SettingsCarModeScreen(
    appSettings: AppSettings,
    themeSettings: ThemeSettings,
    onBackClick: () -> Unit,
    focusKey: String? = null,
    modifier: Modifier = Modifier
) {
    val pureOled by themeSettings.pureOledBlack.collectAsState()
    val compactRows by themeSettings.compactLibraryRows.collectAsState()
    val carAuto by appSettings.carAuto.collectAsState()
    val carAwake by appSettings.carKeepAwake.collectAsState()
    val carTouch by appSettings.carLargeTouch.collectAsState()
    var toastMessage by remember { mutableStateOf<String?>(null) }

    val keyIndices = remember {
        mapOf("r-car-auto" to 0, "r-car-awake" to 1, "r-car-touch" to 2)
    }

    FlatSubScaffold(
        title = "Car Mode",
        pureOled = pureOled,
        onBackClick = onBackClick,
        focusKey = focusKey,
        keyIndexLookup = { keyIndices[it] },
        toastMessage = toastMessage,
        onClearToast = { toastMessage = null },
        modifier = modifier
    ) {
        item(key = "car_auto") {
            FlatSwitchRow(
                title = "Turn On Automatically",
                subtitle = "Launch Car Mode when connected to car Bluetooth.",
                checked = carAuto,
                compactRows = compactRows,
                highlightPulse = focusKey == "r-car-auto",
                onCheckedChange = {
                    appSettings.setCarAuto(it)
                    toastMessage = "Car Mode Auto ${if (it) "On" else "Off"}"
                }
            )
        }
        item(key = "car_awake") {
            FlatSwitchRow(
                title = "Keep Screen Awake in Car View",
                subtitle = "Prevent the screen from dimming while driving.",
                checked = carAwake,
                compactRows = compactRows,
                highlightPulse = focusKey == "r-car-awake",
                onCheckedChange = {
                    appSettings.setCarKeepAwake(it)
                    toastMessage = "Keep Screen Awake ${if (it) "On" else "Off"}"
                }
            )
        }
        item(key = "car_touch") {
            FlatSwitchRow(
                title = "Large Touch Controls",
                subtitle = "Use oversized transport controls for safer eyes-free taps.",
                checked = carTouch,
                compactRows = compactRows,
                highlightPulse = focusKey == "r-car-touch",
                onCheckedChange = {
                    appSettings.setCarLargeTouch(it)
                    toastMessage = "Large Touch Controls ${if (it) "On" else "Off"}"
                }
            )
        }
    }
}

/**
 * 10. Notifications flat sub-page matching HTML lines 2030–2069 with Android permission awareness.
 */
@Composable
fun SettingsNotificationsScreen(
    appSettings: AppSettings,
    themeSettings: ThemeSettings,
    onBackClick: () -> Unit,
    focusKey: String? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val pureOled by themeSettings.pureOledBlack.collectAsState()
    val compactRows by themeSettings.compactLibraryRows.collectAsState()
    val notifMaster by appSettings.notifMaster.collectAsState()
    val notifDownloads by appSettings.notifDownloads.collectAsState()

    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    var systemAllowed by remember(context) {
        mutableStateOf(
            runCatching { NotificationManagerCompat.from(context).areNotificationsEnabled() }.getOrDefault(true)
        )
    }
    var toastMessage by remember { mutableStateOf<String?>(null) }

    val openSystemNotifSettings = {
        runCatching {
            val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
            context.startActivity(intent)
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        systemAllowed = granted || runCatching {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }.getOrDefault(false)
        if (systemAllowed) {
            appSettings.setNotifMaster(true)
            toastMessage = "Notifications On"
        } else {
            toastMessage = "Enable notifications in Android Settings"
            openSystemNotifSettings()
        }
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                systemAllowed = runCatching {
                    NotificationManagerCompat.from(context).areNotificationsEnabled()
                }.getOrDefault(true)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val keyIndices = remember {
        mapOf("r-no-master" to 0, "r-no-dl" to 2)
    }

    FlatSubScaffold(
        title = "Notifications",
        pureOled = pureOled,
        onBackClick = onBackClick,
        focusKey = focusKey,
        keyIndexLookup = { keyIndices[it] },
        toastMessage = toastMessage,
        onClearToast = { toastMessage = null },
        modifier = modifier
    ) {
        item(key = "no_master") {
            FlatSwitchRow(
                title = "Allow Notifications",
                subtitle = if (systemAllowed) {
                    "Enable download alerts from OpenMusic."
                } else {
                    "System notifications blocked — toggle On to allow."
                },
                checked = notifMaster && systemAllowed,
                compactRows = compactRows,
                highlightPulse = focusKey == "r-no-master",
                onCheckedChange = { enabled ->
                    if (!enabled) {
                        appSettings.setNotifMaster(false)
                        toastMessage = "Notifications Off"
                    } else if (
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                        != PackageManager.PERMISSION_GRANTED
                    ) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else if (!systemAllowed) {
                        openSystemNotifSettings()
                    } else {
                        appSettings.setNotifMaster(true)
                        toastMessage = "Notifications On"
                    }
                }
            )
        }
        item(key = "no_div") { FlatDivider() }

        val childrenEnabled = notifMaster && systemAllowed
        item(key = "no_dl") {
            FlatSwitchRow(
                title = "Offline Download Status",
                subtitle = "Notify progress and completion for offline downloads.",
                checked = notifDownloads,
                enabled = childrenEnabled,
                compactRows = compactRows,
                highlightPulse = focusKey == "r-no-dl",
                onCheckedChange = {
                    appSettings.setNotifDownloads(it)
                    toastMessage = "Download Status ${if (it) "On" else "Off"}"
                }
            )
        }
        item(key = "no_sys") {
            FlatDivider()
        }
        item(key = "no_sys_row") {
            FlatSubRow(
                title = "Android Notification Settings",
                subtitle = "Manage notification channels and lock screen visibility.",
                showChevron = true,
                compactRows = compactRows,
                onClick = { openSystemNotifSettings() }
            )
        }
    }
}

/**
 * 11. Privacy & Listening History flat sub-page matching HTML lines 2070–2103.
 */
@Composable
fun SettingsPrivacyScreen(
    listeningHistoryManager: ListeningHistoryManager,
    searchHistoryManager: SearchHistoryManager,
    appSettings: AppSettings,
    themeSettings: ThemeSettings,
    onBackClick: () -> Unit,
    focusKey: String? = null,
    modifier: Modifier = Modifier
) {
    val pureOled by themeSettings.pureOledBlack.collectAsState()
    val compactRows by themeSettings.compactLibraryRows.collectAsState()

    val privateSession by appSettings.privateSession.collectAsState()
    val personalized by appSettings.personalizedDiscovery.collectAsState()
    val pauseListen by listeningHistoryManager.paused.collectAsState()
    val pauseSearch by searchHistoryManager.paused.collectAsState()
    val listenRecords by listeningHistoryManager.historyFlow.collectAsState()
    val searchRecords by searchHistoryManager.historyFlow.collectAsState()

    var confirmTarget by remember { mutableStateOf<String?>(null) }
    var toastMessage by remember { mutableStateOf<String?>(null) }

    val keyIndices = remember {
        mapOf(
            "r-pr-sess" to 0,
            "r-pr-pause" to 1,
            "r-pr-search" to 5,
            "r-pr-hist" to 6
        )
    }

    FlatSubScaffold(
        title = "Privacy & Listening History",
        pureOled = pureOled,
        onBackClick = onBackClick,
        focusKey = focusKey,
        keyIndexLookup = { keyIndices[it] },
        toastMessage = toastMessage,
        onClearToast = { toastMessage = null },
        modifier = modifier
    ) {
        item(key = "pr_sess") {
            FlatSwitchRow(
                title = "Private Session",
                subtitle = "Temporarily pause listening history and recommendations.",
                checked = privateSession,
                compactRows = compactRows,
                highlightPulse = focusKey == "r-pr-sess",
                onCheckedChange = { enabled ->
                    appSettings.setPrivateSession(enabled)
                    listeningHistoryManager.setPaused(enabled)
                    toastMessage = "Private Session ${if (enabled) "On" else "Off"}"
                }
            )
        }
        item(key = "pr_pause") {
            FlatSwitchRow(
                title = "Pause Listening History",
                subtitle = "Stop adding played songs to Recently Played.",
                checked = pauseListen,
                compactRows = compactRows,
                highlightPulse = focusKey == "r-pr-pause",
                onCheckedChange = { enabled ->
                    listeningHistoryManager.setPaused(enabled)
                    if (!enabled && privateSession) appSettings.setPrivateSession(false)
                    toastMessage = "Pause Listening History ${if (enabled) "On" else "Off"}"
                }
            )
        }
        item(key = "pr_pause_search") {
            FlatSwitchRow(
                title = "Pause Search History",
                subtitle = "Stop saving new search queries locally.",
                checked = pauseSearch,
                compactRows = compactRows,
                onCheckedChange = { enabled ->
                    searchHistoryManager.setPaused(enabled)
                    toastMessage = "Pause Search History ${if (enabled) "On" else "Off"}"
                }
            )
        }
        item(key = "pr_person") {
            FlatSwitchRow(
                title = "Personalized Discovery",
                subtitle = "Use listening habits to power Quick Picks and mixes.",
                checked = personalized,
                compactRows = compactRows,
                onCheckedChange = { enabled ->
                    appSettings.setPersonalizedDiscovery(enabled)
                    toastMessage = "Personalized Discovery ${if (enabled) "On" else "Off"}"
                }
            )
        }

        item(key = "pr_div") { FlatDivider() }

        item(key = "pr_clr_search") {
            FlatSubRow(
                title = "Clear Search History",
                subtitle = if (searchRecords.isNotEmpty()) {
                    "Remove ${searchRecords.size} recent searches from this device."
                } else {
                    "No recent searches saved on this device."
                },
                showChevron = true,
                compactRows = compactRows,
                highlightPulse = focusKey == "r-pr-search",
                onClick = {
                    if (searchRecords.isEmpty()) {
                        toastMessage = "Search history is already empty"
                    } else {
                        confirmTarget = "clear_search"
                    }
                }
            )
        }

        item(key = "pr_clr_hist") {
            FlatSubRow(
                title = "Clear Listening History",
                subtitle = if (listenRecords.isNotEmpty()) {
                    "Remove ${listenRecords.size} tracks from Recently Played."
                } else {
                    "No listening history recorded."
                },
                destructive = true,
                showChevron = true,
                compactRows = compactRows,
                highlightPulse = focusKey == "r-pr-hist",
                onClick = {
                    if (listenRecords.isEmpty()) {
                        toastMessage = "Listening history is already empty"
                    } else {
                        confirmTarget = "clear_listen"
                    }
                }
            )
        }
    }

    when (confirmTarget) {
        "clear_search" -> {
            FlatConfirmBottomSheet(
                title = "Clear Search History?",
                message = "All recent searches will be permanently removed from this device.",
                confirmLabel = "Clear",
                destructive = true,
                pureOled = pureOled,
                onDismissRequest = { confirmTarget = null },
                onConfirm = {
                    searchHistoryManager.clearAll()
                    confirmTarget = null
                    toastMessage = "Search history cleared"
                }
            )
        }
        "clear_listen" -> {
            FlatConfirmBottomSheet(
                title = "Clear Listening History?",
                message = "All tracks will be removed from Recently Played. Liked Songs and playlists remain untouched.",
                confirmLabel = "Clear",
                destructive = true,
                pureOled = pureOled,
                onDismissRequest = { confirmTarget = null },
                onConfirm = {
                    listeningHistoryManager.clearHistory()
                    confirmTarget = null
                    toastMessage = "Listening history cleared"
                }
            )
        }
    }
}

/**
 * 12. About OpenMusic flat sub-page matching HTML lines 2104–2143.
 */
@Composable
fun SettingsAboutScreen(
    themeSettings: ThemeSettings,
    onBackClick: () -> Unit,
    onOpenLicensesClick: () -> Unit,
    focusKey: String? = null,
    modifier: Modifier = Modifier
) {
    val colors = OpenMusicTheme.colors
    val context = LocalContext.current
    val appVersion = rememberAppVersion()
    val pureOled by themeSettings.pureOledBlack.collectAsState()
    val compactRows by themeSettings.compactLibraryRows.collectAsState()

    var checkingUpdate by remember { mutableStateOf(false) }
    var availableUpdate by remember { mutableStateOf<AppUpdateInfo?>(null) }
    var toastMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(checkingUpdate) {
        if (checkingUpdate) {
            val result = AppUpdateChecker.checkForUpdate(appVersion)
            checkingUpdate = false
            when (result) {
                is UpdateCheckResult.UpdateAvailable -> availableUpdate = result.info
                is UpdateCheckResult.UpToDate ->
                    toastMessage = "You're up to date (v$appVersion)"
                is UpdateCheckResult.NoReleasesYet ->
                    toastMessage = "No published releases found yet (v$appVersion)"
                is UpdateCheckResult.Error ->
                    toastMessage = "Couldn't check for updates. Try again later."
            }
        }
    }

    val keyIndices = remember {
        mapOf("r-ab-upd" to 9, "r-ab-lic" to 10)
    }

    FlatSubScaffold(
        title = "About OpenMusic",
        pureOled = pureOled,
        onBackClick = onBackClick,
        focusKey = focusKey,
        keyIndexLookup = { keyIndices[it] },
        toastMessage = toastMessage,
        onClearToast = { toastMessage = null },
        modifier = modifier
    ) {
        item(key = "ab_hero") {
            val badgeShape = RoundedCornerShape(22.dp)
            val badgeBrush = if (pureOled) {
                Brush.verticalGradient(listOf(Color(0xFF17171B), Color(0xFF0A0A0D)))
            } else {
                Brush.verticalGradient(listOf(Color(0xFF1D1D22), Color(0xFF101012)))
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 24.dp, end = 24.dp, top = 34.dp, bottom = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .clip(badgeShape)
                        .background(badgeBrush)
                        .border(1.dp, Color.White.copy(alpha = 0.12f), badgeShape),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.openmusic_logo_mark),
                        contentDescription = "OpenMusic logo",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(50.dp)
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "OpenMusic",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.5).sp
                    ),
                    color = Color(0xFFF5F5F7)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(colors.accentSoft)
                        .border(1.dp, colors.accent.copy(alpha = 0.22f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 10.dp, vertical = 3.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Version $appVersion",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.2.sp
                        ),
                        color = colors.accent
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Modern music streaming with a vintage vinyl soul.",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 13.sp,
                        lineHeight = 19.sp
                    ),
                    color = Color(0xFF8E8E93),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
            }
        }

        item(key = "ab_div_1") { FlatDivider() }
        item(key = "ab_sec_stack") { FlatSectionHeader(text = "Built With") }

        item(key = "ab_audio") {
            FlatSubRow(
                title = "Audio",
                subtitle = "Media3 / ExoPlayer",
                compactRows = compactRows
            )
        }
        item(key = "ab_meta") {
            FlatSubRow(
                title = "Discovery & Streams",
                subtitle = "InnerTube · Zemer Cipher",
                compactRows = compactRows
            )
        }
        item(key = "ab_lyrics") {
            FlatSubRow(
                title = "Lyrics",
                subtitle = "LRCLIB · YouTube Music · SimpMusic · KuGou",
                compactRows = compactRows
            )
        }
        item(key = "ab_ui") {
            FlatSubRow(
                title = "Images & UI",
                subtitle = "Coil · Jetpack Compose · Haze",
                compactRows = compactRows
            )
        }

        item(key = "ab_div_2") { FlatDivider() }
        item(key = "ab_sec_app") { FlatSectionHeader(text = "More") }

        item(key = "ab_upd") {
            FlatSubRow(
                title = "Check for Updates",
                showChevron = !checkingUpdate,
                compactRows = compactRows,
                highlightPulse = focusKey == "r-ab-upd",
                trailing = if (checkingUpdate) {
                    {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = colors.accent,
                            trackColor = Color.White.copy(alpha = 0.18f),
                            strokeWidth = 2.dp
                        )
                    }
                } else null,
                onClick = { if (!checkingUpdate) checkingUpdate = true }
            )
        }
        item(key = "ab_lic") {
            FlatSubRow(
                title = "Open Source Licenses",
                showChevron = true,
                compactRows = compactRows,
                highlightPulse = focusKey == "r-ab-lic",
                onClick = onOpenLicensesClick
            )
        }
    }

    availableUpdate?.let { update ->
        val sizeSuffix = update.apkSizeBytes?.let { " · ${formatStorageSize(it)}" }.orEmpty()
        val message = "You have v$appVersion. Latest is v${update.versionName}$sizeSuffix."
        FlatConfirmBottomSheet(
            title = "Update Available · v${update.versionName}",
            message = message,
            confirmLabel = "Download",
            dismissLabel = "Changelog",
            destructive = false,
            pureOled = pureOled,
            onDismissRequest = { availableUpdate = null },
            onDismissAction = {
                availableUpdate = null
                runCatching {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(update.releasePageUrl))
                    context.startActivity(intent)
                }.onFailure {
                    toastMessage = "Couldn't open browser to view changelog"
                }
            },
            onConfirm = {
                availableUpdate = null
                runCatching {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(update.downloadUrl))
                    context.startActivity(intent)
                }.onFailure {
                    toastMessage = "Couldn't open browser to download update"
                }
            }
        )
    }
}

private data class LicenseEntry(
    val name: String,
    val role: String,
    val badge: String,
    val notice: String
)

private data class LicenseSection(
    val title: String,
    val entries: List<LicenseEntry>
)

private val LICENSE_SECTIONS = listOf(
    LicenseSection(
        title = "Core & UI",
        entries = listOf(
            LicenseEntry(
                name = "Kotlin & Coroutines",
                role = "Language runtime & async pipelines",
                badge = "Apache 2.0",
                notice = "Copyright JetBrains s.r.o. and contributors. Licensed under the Apache License, Version 2.0."
            ),
            LicenseEntry(
                name = "Jetpack Compose",
                role = "Declarative Android UI toolkit",
                badge = "Apache 2.0",
                notice = "Copyright The Android Open Source Project. Licensed under the Apache License, Version 2.0."
            ),
            LicenseEntry(
                name = "AndroidX Navigation",
                role = "Screen routing & transitions",
                badge = "Apache 2.0",
                notice = "Copyright The Android Open Source Project. Licensed under the Apache License, Version 2.0."
            ),
            LicenseEntry(
                name = "Coil 2.7.0",
                role = "Artwork loading & disk caching",
                badge = "Apache 2.0",
                notice = "Copyright Coil Contributors. Licensed under the Apache License, Version 2.0."
            ),
            LicenseEntry(
                name = "Haze 1.6.10",
                role = "Translucent backdrop blur",
                badge = "Apache 2.0",
                notice = "Copyright Chris Banes and contributors. Licensed under the Apache License, Version 2.0."
            )
        )
    ),
    LicenseSection(
        title = "Audio & Networking",
        entries = listOf(
            LicenseEntry(
                name = "AndroidX Media3 / ExoPlayer 1.5.1",
                role = "Audio playback engine & Android Auto session",
                badge = "Apache 2.0",
                notice = "Copyright The Android Open Source Project. Licensed under the Apache License, Version 2.0."
            ),
            LicenseEntry(
                name = "OkHttp 4.12.0",
                role = "HTTP transport & connection pooling",
                badge = "Apache 2.0",
                notice = "Copyright Square, Inc. Licensed under the Apache License, Version 2.0."
            ),
            LicenseEntry(
                name = "Kotlinx Serialization 1.7.3",
                role = "JSON parsing & offline cache storage",
                badge = "Apache 2.0",
                notice = "Copyright JetBrains s.r.o. and contributors. Licensed under the Apache License, Version 2.0."
            ),
            LicenseEntry(
                name = "Zemer Cipher",
                role = "Stream signature deobfuscation",
                badge = "GPL-3.0",
                notice = "Licensed under the GNU General Public License v3.0."
            )
        )
    ),
    LicenseSection(
        title = "Lyrics Sources",
        entries = listOf(
            LicenseEntry(
                name = "LRCLIB",
                role = "Open-source synced LRC lyrics database",
                badge = "Community",
                notice = "Public community-maintained lyrics database queried over HTTPS with no API key."
            ),
            LicenseEntry(
                name = "SimpMusic Lyrics",
                role = "Synced lyrics matched by video ID",
                badge = "Third-Party",
                notice = "Public third-party lyrics endpoint used as a selectable provider and fallback."
            ),
            LicenseEntry(
                name = "KuGou Lyrics",
                role = "Synced LRC catalog for global & Asian tracks",
                badge = "Third-Party",
                notice = "Public third-party lyrics endpoint used as a selectable provider and fallback."
            ),
            LicenseEntry(
                name = "YouTube Music",
                role = "Timed lyrics via InnerTube ANDROID_MUSIC",
                badge = "InnerTube",
                notice = "Retrieved directly from YouTube Music's public InnerTube lyrics endpoint."
            )
        )
    )
)

/**
 * Full-screen Open Source Licenses & attributions sub-page with a calm, borderless layout.
 * Tapping any row smoothly reveals its short role and license notice.
 */
@Composable
fun SettingsLicensesScreen(
    themeSettings: ThemeSettings,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = OpenMusicTheme.colors
    val pureOled by themeSettings.pureOledBlack.collectAsState()
    var expandedName by remember { mutableStateOf<String?>(null) }

    FlatSubScaffold(
        title = "Open Source Licenses",
        pureOled = pureOled,
        onBackClick = onBackClick,
        modifier = modifier
    ) {
        LICENSE_SECTIONS.forEachIndexed { sectionIndex, section ->
            if (sectionIndex > 0) {
                item(key = "lic_div_$sectionIndex") { FlatDivider() }
            }
            item(key = "lic_sec_${section.title}") {
                FlatSectionHeader(text = section.title)
            }
            section.entries.forEach { entry ->
                item(key = "lic_${entry.name}") {
                    val isExpanded = expandedName == entry.name
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                expandedName = if (isExpanded) null else entry.name
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = entry.name,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Normal
                                ),
                                color = Color.White,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = entry.badge,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Normal
                                ),
                                color = if (isExpanded) colors.accent else Color(0xFF8E8E93),
                                maxLines = 1
                            )
                        }
                        AnimatedVisibility(visible = isExpanded) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp, end = 8.dp)
                            ) {
                                Text(
                                    text = entry.role,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontSize = 12.5.sp,
                                        lineHeight = 18.sp
                                    ),
                                    color = Color(0xFFA1A1AA)
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = entry.notice,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontSize = 12.sp,
                                        lineHeight = 17.sp
                                    ),
                                    color = Color(0xFF71717A)
                                )
                            }
                        }
                    }
                }
            }
        }

        item(key = "lic_footer_pad") {
            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}
