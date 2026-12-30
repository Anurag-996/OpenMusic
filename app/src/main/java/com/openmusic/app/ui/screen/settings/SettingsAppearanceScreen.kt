package com.openmusic.app.ui.screen.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.openmusic.app.data.settings.NowPlayingArtworkStyle
import com.openmusic.app.data.settings.ThemeSettings
import com.openmusic.app.ui.theme.OpenMusicThemeId

private data class ThemeOptionMeta(
    val id: OpenMusicThemeId,
    val name: String,
    val desc: String,
    val swatchColor: Color
)

private val APPEARANCE_THEMES = listOf(
    ThemeOptionMeta(
        id = OpenMusicThemeId.EMERALD,
        name = "Emerald",
        desc = "Original OpenMusic green",
        swatchColor = Color(0xFF10B981)
    ),
    ThemeOptionMeta(
        id = OpenMusicThemeId.OCEAN,
        name = "Midnight",
        desc = "Deep sapphire blue",
        swatchColor = Color(0xFF3B82F6)
    ),
    ThemeOptionMeta(
        id = OpenMusicThemeId.RUBY,
        name = "Ruby",
        desc = "Bold crimson red",
        swatchColor = Color(0xFFF43F5E)
    )
)

/**
 * Flat edge-to-edge Appearance sub-page matching HTML lines 1871–1921:
 * Accent Theme swatch dot rows with trailing checkmarks + Surface & Display switches
 * + Now Playing Centerpiece flat selector.
 */
@Composable
fun SettingsAppearanceScreen(
    themeSettings: ThemeSettings,
    onBackClick: () -> Unit,
    focusKey: String? = null,
    modifier: Modifier = Modifier
) {
    val selectedTheme by themeSettings.theme.collectAsState()
    val pureOled by themeSettings.pureOledBlack.collectAsState()
    val artGlow by themeSettings.subtleArtworkGlow.collectAsState()
    val qualityBadges by themeSettings.showAudioQualityBadges.collectAsState()
    val compactRows by themeSettings.compactLibraryRows.collectAsState()
    val artworkStyle by themeSettings.nowPlayingArtworkStyle.collectAsState()
    val artworkPercent by themeSettings.mainPlayerArtworkPercent.collectAsState()

    var toastMessage by remember { mutableStateOf<String?>(null) }

    val keyIndices = remember {
        mapOf(
            "r-ap-theme" to 0,
            "r-ap-oled" to 6,
            "r-ap-glow" to 7,
            "r-ap-badges" to 8,
            "r-ap-compact" to 9,
            "r-ap-centerpiece" to 11,
            "r-ap-artsize" to 14
        )
    }

    FlatSubScaffold(
        title = "Appearance",
        pureOled = pureOled,
        onBackClick = onBackClick,
        focusKey = focusKey,
        keyIndexLookup = { keyIndices[it] },
        toastMessage = toastMessage,
        onClearToast = { toastMessage = null },
        modifier = modifier
    ) {
        item(key = "sec_theme") {
            FlatSectionHeader(
                text = "Accent Theme",
                modifier = Modifier.hitPulseHighlight(focusKey == "r-ap-theme")
            )
        }

        APPEARANCE_THEMES.forEach { option ->
            item(key = "theme_${option.id.storageKey}") {
                FlatRadioRow(
                    title = option.name,
                    subtitle = option.desc,
                    selected = selectedTheme == option.id,
                    compactRows = compactRows,
                    leading = {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(option.swatchColor)
                        )
                    },
                    onClick = {
                        themeSettings.setTheme(option.id)
                        toastMessage = "Theme: ${option.name}"
                    }
                )
            }
        }

        item(key = "div_appearance") { FlatDivider() }

        item(key = "sec_surface") {
            FlatSectionHeader(text = "Surface & Display")
        }

        item(key = "ap_oled") {
            FlatSwitchRow(
                title = "Pure OLED Black",
                subtitle = "Switch background surface to true #000000 black.",
                checked = pureOled,
                compactRows = compactRows,
                highlightPulse = focusKey == "r-ap-oled",
                onCheckedChange = { enabled ->
                    themeSettings.setPureOledBlack(enabled)
                    toastMessage = if (enabled) "Pure OLED Black enabled" else "Dark surface restored"
                }
            )
        }

        item(key = "ap_glow") {
            FlatSwitchRow(
                title = "Subtle Artwork Glow",
                subtitle = "Tint Now Playing backdrop from active album cover.",
                checked = artGlow,
                compactRows = compactRows,
                highlightPulse = focusKey == "r-ap-glow",
                onCheckedChange = { enabled ->
                    themeSettings.setSubtleArtworkGlow(enabled)
                    toastMessage = "Subtle Artwork Glow ${if (enabled) "On" else "Off"}"
                }
            )
        }

        item(key = "ap_badges") {
            FlatSwitchRow(
                title = "Show Audio Quality Badges",
                subtitle = "Display Opus and bitrate indicators in player.",
                checked = qualityBadges,
                compactRows = compactRows,
                highlightPulse = focusKey == "r-ap-badges",
                onCheckedChange = { enabled ->
                    themeSettings.setShowAudioQualityBadges(enabled)
                    toastMessage = "Audio Quality Badges ${if (enabled) "On" else "Off"}"
                }
            )
        }

        item(key = "ap_compact") {
            FlatSwitchRow(
                title = "Compact List Rows",
                subtitle = "Tightens list row height from 54dp to 46dp.",
                checked = compactRows,
                compactRows = compactRows,
                highlightPulse = focusKey == "r-ap-compact",
                onCheckedChange = { enabled ->
                    themeSettings.setCompactLibraryRows(enabled)
                    toastMessage = if (enabled) "Compact list rows enabled" else "Standard list rows restored"
                }
            )
        }

        item(key = "div_centerpiece") { FlatDivider() }

        item(key = "sec_centerpiece") {
            FlatSectionHeader(text = "Now Playing Centerpiece")
        }

        NowPlayingArtworkStyle.entries.forEach { style ->
            item(key = "centerpiece_${style.storageKey}") {
                FlatRadioRow(
                    title = style.displayName,
                    subtitle = style.description,
                    selected = artworkStyle == style,
                    compactRows = compactRows,
                    highlightPulse = focusKey == "r-ap-centerpiece",
                    onClick = {
                        themeSettings.setNowPlayingArtworkStyle(style)
                        toastMessage = "Centerpiece: ${style.displayName}"
                    }
                )
            }
        }

        item(key = "ap_artsize") {
            val maxSteps = (ThemeSettings.MAX_ARTWORK_PERCENT - ThemeSettings.MIN_ARTWORK_PERCENT) /
                ThemeSettings.ARTWORK_PERCENT_STEP
            val currentStep = ((artworkPercent - ThemeSettings.MIN_ARTWORK_PERCENT) /
                ThemeSettings.ARTWORK_PERCENT_STEP).coerceIn(0, maxSteps)
            FlatSliderRow(
                title = "Main Player Artwork Size",
                valueText = "$artworkPercent%",
                currentStep = currentStep,
                maxStep = maxSteps,
                ticks = listOf(
                    "${ThemeSettings.MIN_ARTWORK_PERCENT}%",
                    "${ThemeSettings.DEFAULT_ARTWORK_PERCENT}%",
                    "${ThemeSettings.MAX_ARTWORK_PERCENT}%"
                ),
                highlightPulse = focusKey == "r-ap-artsize",
                onStepChange = { step ->
                    val nextPercent = ThemeSettings.MIN_ARTWORK_PERCENT + step * ThemeSettings.ARTWORK_PERCENT_STEP
                    themeSettings.setMainPlayerArtworkPercent(nextPercent)
                }
            )
        }
    }
}
