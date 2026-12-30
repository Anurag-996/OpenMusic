package com.openmusic.app.ui.theme

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Centralized Design Tokens for OpenMusic.
 * Premium Green brand identity with architectural restraint.
 * Hierarchy driven by typography, spacing, and surface contrast — not decorative clutter.
 */
object DesignTokens {

    /**
     * Standardized layout spacing tokens.
     */
    object Spacing {
        val xxs: Dp = 2.dp
        val xs: Dp = 4.dp
        val sm: Dp = 8.dp
        val md: Dp = 12.dp
        val lg: Dp = 16.dp
        val xl: Dp = 20.dp
        val xxl: Dp = 24.dp
        val xxxl: Dp = 32.dp
    }

    /**
     * Standardized corner radius tokens.
     */
    object CornerRadius {
        val xs: Dp = 4.dp
        val sm: Dp = 8.dp
        val md: Dp = 12.dp
        val lg: Dp = 16.dp
        val full: Dp = 999.dp
    }

    /**
     * Tonal elevation tokens.
     */
    object Elevation {
        val none: Dp = 0.dp
        val low: Dp = 2.dp
        val medium: Dp = 4.dp
        val high: Dp = 8.dp
    }

    /**
     * Layout constants shared across screens.
     */
    object Layout {
        /**
         * Bottom clearance reserved at the end of scrollable content so the
         * last item always clears the floating overlay dock
         * (MiniPlayer + bottom nav + system bars).
         */
        val dockClearance: Dp = 144.dp
    }

    /**
     * Animation duration constants in milliseconds.
     */
    object Animation {
        const val FastMs: Int = 150
        const val StandardMs: Int = 250
        const val SmoothMs: Int = 350
    }
}
