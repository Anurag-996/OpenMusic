package com.openmusic.app.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

/**
 * Builds a semantic Material 3 scheme from the active OpenMusic palette so
 * stock Material components inherit the selected identity automatically.
 */
private fun OpenMusicColors.toColorScheme(): ColorScheme {
    return darkColorScheme(
        primary = accent,
        onPrimary = onAccent,
        primaryContainer = accentContainer,
        onPrimaryContainer = onAccentContainer,
        inversePrimary = accentBright,
        secondary = secondaryAccent,
        onSecondary = onSecondaryAccent,
        secondaryContainer = surfaceElevated,
        onSecondaryContainer = textPrimary,
        tertiary = accentBright,
        onTertiary = onAccent,
        tertiaryContainer = accentSoft,
        onTertiaryContainer = accentBright,
        background = background,
        onBackground = textPrimary,
        surface = surface,
        onSurface = textPrimary,
        surfaceVariant = surfaceElevated,
        onSurfaceVariant = textSecondary,
        surfaceTint = surfaceTint,
        inverseSurface = textPrimary,
        inverseOnSurface = background,
        error = error,
        onError = onError,
        errorContainer = error.copy(alpha = 0.16f),
        onErrorContainer = error,
        outline = border,
        outlineVariant = borderStrong,
        scrim = Color.Black,
        surfaceBright = surfaceElevated,
        surfaceDim = background,
        surfaceContainerLowest = background,
        surfaceContainerLow = surface,
        surfaceContainer = surface,
        surfaceContainerHigh = surfaceElevated,
        surfaceContainerHighest = surfaceElevated
    )
}

/**
 * Root theme composable for OpenMusic.
 *
 * Applies the selected dark-only identity instantly. The vinyl centerpiece,
 * typography and component styling remain unchanged between themes.
 *
 * @param themeId Selected OpenMusic identity. Defaults to the signature Emerald.
 * @param content The composable content hierarchy wrapped by this theme.
 */
@Composable
fun OpenMusicTheme(
    themeId: OpenMusicThemeId = OpenMusicThemeId.EMERALD,
    pureOled: Boolean = false,
    content: @Composable () -> Unit
) {
    val palette = remember(themeId, pureOled) { paletteFor(themeId, pureOled) }
    val colorScheme = remember(palette) { palette.toColorScheme() }

    ApplySystemBarAppearance()

    CompositionLocalProvider(LocalOpenMusicColors provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}

/**
 * Keeps status and navigation bar icons light on the app's dark surfaces.
 */
@Composable
private fun ApplySystemBarAppearance() {
    val view = LocalView.current
    if (view.isInEditMode) return

    SideEffect {
        val activity = view.context.findActivity() ?: return@SideEffect
        WindowCompat.getInsetsController(activity.window, view).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
