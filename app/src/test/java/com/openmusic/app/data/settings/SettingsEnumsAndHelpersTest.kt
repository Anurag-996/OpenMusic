package com.openmusic.app.data.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Verifies pure enum mappings and constants exposed by [AppSettings],
 * [StreamQualityTier], and [VolumeLevel].
 */
class SettingsEnumsAndHelpersTest {

    @Test
    fun `stream quality storage keys round-trip and fall back cleanly`() {
        StreamQualityTier.entries.forEach { tier ->
            assertEquals(tier, StreamQualityTier.fromStorage(tier.storageKey))
        }
        assertEquals(StreamQualityTier.VERY_HIGH, StreamQualityTier.fromStorage(null))
        assertEquals(StreamQualityTier.VERY_HIGH, StreamQualityTier.fromStorage("unknown_tier"))
    }

    @Test
    fun `low and normal streaming tiers map to bitrate ceilings while high tiers stay uncapped`() {
        assertEquals(DownloadQuality.LOW, StreamQualityTier.LOW.mappedCeiling)
        assertEquals(DownloadQuality.MEDIUM, StreamQualityTier.NORMAL.mappedCeiling)
        assertEquals(DownloadQuality.HIGH, StreamQualityTier.HIGH.mappedCeiling)
        assertNull(StreamQualityTier.AUTOMATIC.mappedCeiling)
        assertNull(StreamQualityTier.VERY_HIGH.mappedCeiling)
    }

    @Test
    fun `volume levels map to monotonic LoudnessEnhancer gain targets`() {
        assertEquals(VolumeLevel.QUIET, VolumeLevel.fromStorage("QUIET"))
        assertEquals(VolumeLevel.NORMAL, VolumeLevel.fromStorage(null))
        assertTrue(VolumeLevel.QUIET.targetGainMb < VolumeLevel.NORMAL.targetGainMb)
        assertTrue(VolumeLevel.NORMAL.targetGainMb < VolumeLevel.LOUD.targetGainMb)
    }

    @Test
    fun `equalizer presets and cache limit constants maintain consistent sizes`() {
        assertEquals(5, AppSettings.EQ_HZ_LABELS.size)
        assertEquals(5, AppSettings.EQ_CENTER_FREQS_HZ.size)
        AppSettings.EQ_PRESETS.values.forEach { bands ->
            assertEquals(5, bands.size)
            assertTrue(bands.all { it in -6f..6f })
        }
        assertEquals(AppSettings.CACHE_LIMIT_LABELS.size, AppSettings.CACHE_LIMIT_BYTES.size)
        assertEquals(7, AppSettings.CACHE_LIMIT_LABELS.size)
        assertEquals("128 MB", AppSettings.CACHE_LIMIT_LABELS.first())
        assertEquals("8 GB", AppSettings.CACHE_LIMIT_LABELS.last())
        assertEquals("2 GB", AppSettings.CACHE_LIMIT_LABELS[AppSettings.DEFAULT_CACHE_LIMIT_INDEX])
        assertEquals(128L * 1024L * 1024L, AppSettings.CACHE_LIMIT_BYTES.first())
        assertEquals(8L * 1024L * 1024L * 1024L, AppSettings.CACHE_LIMIT_BYTES.last())
        assertTrue(AppSettings.CACHE_LIMIT_BYTES.zipWithNext().all { (a, b) -> a < b })
    }

    @Test
    fun `main player artwork scale constants stay symmetric around default 100 percent`() {
        assertEquals(85, ThemeSettings.MIN_ARTWORK_PERCENT)
        assertEquals(100, ThemeSettings.DEFAULT_ARTWORK_PERCENT)
        assertEquals(115, ThemeSettings.MAX_ARTWORK_PERCENT)
        assertEquals(5, ThemeSettings.ARTWORK_PERCENT_STEP)
        assertEquals(
            ThemeSettings.DEFAULT_ARTWORK_PERCENT - ThemeSettings.MIN_ARTWORK_PERCENT,
            ThemeSettings.MAX_ARTWORK_PERCENT - ThemeSettings.DEFAULT_ARTWORK_PERCENT
        )
    }
}
