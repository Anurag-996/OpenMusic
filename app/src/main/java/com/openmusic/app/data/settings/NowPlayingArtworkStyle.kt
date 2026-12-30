package com.openmusic.app.data.settings

/**
 * How the Now Playing screen presents the current album cover.
 *
 * Vinyl is the signature OpenMusic presentation and remains the default so
 * existing installs keep the same player look after upgrading.
 *
 * @property storageKey Stable value persisted in SharedPreferences.
 * @property displayName Human-readable label shown in Settings.
 * @property description Short supporting line shown below the label.
 */
enum class NowPlayingArtworkStyle(
    val storageKey: String,
    val displayName: String,
    val description: String
) {
    VINYL_DISC(
        storageKey = "vinyl_disc",
        displayName = "Vinyl disc",
        description = "Spinning picture disc with grooves"
    ),
    ALBUM_ART(
        storageKey = "album_art",
        displayName = "Album artwork",
        description = "Still cover with soft depth"
    );

    companion object {
        /** Resolves a persisted key, falling back to the signature vinyl disc. */
        fun fromStorage(value: String?): NowPlayingArtworkStyle =
            entries.firstOrNull { it.storageKey == value } ?: VINYL_DISC
    }
}
