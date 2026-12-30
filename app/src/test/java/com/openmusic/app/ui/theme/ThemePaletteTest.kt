package com.openmusic.app.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Verifies the contract between persisted theme identifiers and the semantic
 * dark-only palettes consumed by the UI.
 */
class ThemePaletteTest {

    @Test
    fun `storage keys resolve to their matching theme`() {
        assertEquals(OpenMusicThemeId.EMERALD, OpenMusicThemeId.fromStorage("emerald"))
        assertEquals(OpenMusicThemeId.OCEAN, OpenMusicThemeId.fromStorage("ocean"))
        assertEquals(OpenMusicThemeId.RUBY, OpenMusicThemeId.fromStorage("ruby"))
    }

    @Test
    fun `unknown or missing storage keys fall back to emerald`() {
        assertEquals(OpenMusicThemeId.EMERALD, OpenMusicThemeId.fromStorage(null))
        assertEquals(OpenMusicThemeId.EMERALD, OpenMusicThemeId.fromStorage(""))
        assertEquals(OpenMusicThemeId.EMERALD, OpenMusicThemeId.fromStorage("sapphire"))
    }

    @Test
    fun `every theme resolves to its dark palette`() {
        assertSame(EmeraldDarkPalette, paletteFor(OpenMusicThemeId.EMERALD))
        assertSame(OceanDarkPalette, paletteFor(OpenMusicThemeId.OCEAN))
        assertSame(RubyDarkPalette, paletteFor(OpenMusicThemeId.RUBY))
    }

    @Test
    fun `every theme uses a dark background`() {
        OpenMusicThemeId.entries.forEach { themeId ->
            val background = paletteFor(themeId).background
            assertTrue(background.red < 0.2f)
            assertTrue(background.green < 0.2f)
            assertTrue(background.blue < 0.2f)
        }
    }

    @Test
    fun `ocean resolves to the deep midnight palette`() {
        val ocean = paletteFor(OpenMusicThemeId.OCEAN)

        assertEquals(Color(0xFF101012), ocean.background)
        assertEquals(Color(0xFF19191C), ocean.surface)
        assertEquals(Color(0xFF222226), ocean.surfaceElevated)
        assertEquals(Color(0xFF3B82F6), ocean.accent)
        assertEquals(Color(0xFF60A5FA), ocean.accentBright)
        assertEquals(Color(0xFF60A5FA), ocean.secondaryAccent)
        assertEquals(Color(0xFFF5F5F7), ocean.textPrimary)
        assertEquals(Color(0xFF9A9AA4), ocean.textSecondary)
        assertEquals(Color(0x0FFFFFFF), ocean.border)
        assertEquals(Color(0x0FFFFFFF), ocean.divider)
        assertEquals(Color(0xFF222226), ocean.surfaceSelected)
        assertEquals(Color(0xFF041024), ocean.onAccent)
        assertEquals(Color(0xFF041024), ocean.onSecondaryAccent)
    }

    @Test
    fun `pure oled mode switches surfaces to true black`() {
        OpenMusicThemeId.entries.forEach { themeId ->
            val oled = paletteFor(themeId, pureOled = true)
            assertEquals(Color(0xFF000000), oled.background)
            assertEquals(Color(0xFF0D0D10), oled.surface)
            assertEquals(Color(0xFF16161A), oled.surfaceElevated)
        }
    }

    @Test
    fun `every palette reports the theme that produced it`() {
        OpenMusicThemeId.entries.forEach { themeId ->
            assertEquals(themeId, paletteFor(themeId).themeId)
        }
    }

    @Test
    fun `only the three supported themes are exposed`() {
        assertEquals(3, OpenMusicThemeId.entries.size)
        assertEquals(
            listOf(OpenMusicThemeId.EMERALD, OpenMusicThemeId.OCEAN, OpenMusicThemeId.RUBY),
            OpenMusicThemeId.entries
        )
    }

    @Test
    fun `every theme defines a complete semantic palette`() {
        OpenMusicThemeId.entries.forEach { themeId ->
            val palette = paletteFor(themeId)

            assertTrue(palette.accent.alpha > 0f)
            assertTrue(palette.textPrimary.alpha > 0f)
            assertTrue(palette.background.alpha > 0f)
            assertTrue(palette.vinyl.baseStops.isNotEmpty())
            assertTrue(palette.vinyl.labelStops.isNotEmpty())
            assertTrue(palette.vinyl.spindleStops.isNotEmpty())
            assertTrue(palette.vinyl.pinStops.isNotEmpty())
            assertTrue(palette.vinyl.accent.alpha > 0f)
            assertTrue(palette.vinyl.sheenAccent.alpha > 0f)
        }
    }
}
