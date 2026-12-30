package com.openmusic.app.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.openmusic.app.navigation.Screen
import com.openmusic.app.ui.theme.OpenMusicTheme
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

/**
 * Sealed hierarchy defining the destinations represented in the bottom navigation bar.
 *
 * @property route Route string matching [Screen.route].
 * @property title Label text displayed under the icon.
 * @property icon Navigation item vector icon.
 */
sealed class NavItem(val route: String, val title: String, val icon: ImageVector) {
    /** Home feed tab item. */
    object Home : NavItem(Screen.Home.route, "Home", Icons.Rounded.Home)

    /** Search tab item. */
    object Search : NavItem(Screen.Search.route, "Search", Icons.Rounded.Search)

    /** User library tab item. */
    object Library : NavItem(Screen.Library.route, "Library", Icons.Rounded.LibraryMusic)

    /** Settings tab item. */
    object Settings : NavItem(Screen.Settings.route, "Settings", Icons.Rounded.Settings)
}

/**
 * Four-tab bottom navigation matching the OpenMusic design: 21dp icons,
 * 10.5sp labels and an accent tint for the active destination.
 *
 * @param hazeState Optional low-intensity backdrop blur. When null, the bar
 *   paints its flat navigation surface instead.
 */
@Composable
fun BottomNavBar(
    currentRoute: String?,
    onNavigate: (String) -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null
) {
    val items = listOf(
        NavItem.Home,
        NavItem.Search,
        NavItem.Library,
        NavItem.Settings
    )
    val colors = OpenMusicTheme.colors
    // Minimal, dark frosted blur matching the YouTube-compact dock without
    // chalky noise or washed-out light tints.
    val hazeStyle = remember(colors.navSurface) {
        HazeStyle(
            backgroundColor = colors.navSurface,
            tint = HazeTint(colors.navSurface.copy(alpha = 0.80f)),
            blurRadius = 9.dp,
            noiseFactor = 0f
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (hazeState != null) {
                    Modifier.hazeEffect(state = hazeState, style = hazeStyle)
                } else {
                    Modifier.background(colors.navSurface)
                }
            )
    ) {
        HorizontalDivider(
            color = colors.border,
            thickness = 0.75.dp
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 5.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEach { item ->
                val selected = currentRoute == item.route
                val tint = if (selected) colors.accent else colors.controlInactive
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onNavigate(item.route) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = item.title,
                        tint = tint,
                        modifier = Modifier.size(21.dp)
                    )
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 10.5.sp),
                        color = tint
                    )
                }
            }
        }
        Spacer(modifier = Modifier.navigationBarsPadding())
    }
}
