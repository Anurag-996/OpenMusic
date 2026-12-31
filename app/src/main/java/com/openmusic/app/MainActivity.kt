package com.openmusic.app

import android.Manifest
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import com.openmusic.app.ui.OpenMusicApp
import com.openmusic.app.ui.theme.OpenMusicTheme

/**
 * Single-activity host for the OpenMusic Jetpack Compose UI.
 *
 * Configures edge-to-edge system bars, manages runtime notification permissions
 * on Android 13+ (API 33, TIRAMISU), and initializes the root [OpenMusicApp] composable
 * within the application theme.
 */
class MainActivity : ComponentActivity() {

    /**
     * Activity result launcher requesting the POST_NOTIFICATIONS runtime permission on Android 13+.
     */
    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
            // Permission result handled by system
        }

    /**
     * Initializes activity window flags, checks/requests notification permissions,
     * and sets the Compose content hierarchy.
     */
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Lock portrait on phones only; allow tablets and unfolded foldables
        // (smallestScreenWidthDp >= 600) to rotate freely per Android 16+ guidance.
        requestedOrientation = if (resources.configuration.smallestScreenWidthDp < 600) {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        } else {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
        // Dark-only app: force dark system-bar styling regardless of the
        // device's light/dark setting.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        val themeSettings = (application as OpenMusicApplication).themeSettings

        setContent {
            val selectedTheme by themeSettings.theme.collectAsState()
            val pureOled by themeSettings.pureOledBlack.collectAsState()
            OpenMusicTheme(themeId = selectedTheme, pureOled = pureOled) {
                OpenMusicApp()
            }
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations &&
            !com.openmusic.app.data.settings.AppSettings.isBackgroundPlaybackEnabled(this)
        ) {
            (application as OpenMusicApplication).playbackManager.pausePlayback()
        }
    }
}