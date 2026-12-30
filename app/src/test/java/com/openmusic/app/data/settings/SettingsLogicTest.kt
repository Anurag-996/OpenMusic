package com.openmusic.app.data.settings

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import com.openmusic.app.domain.model.Song
import com.openmusic.app.playback.MonoAudioProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsLogicTest {

    @Test
    fun `resolveAdaptiveQualityCeiling adapts AUTOMATIC and autoAdjust to bandwidth and respects Data Saver`() {
        // Metered Data Saver always forces LOW regardless of bandwidth.
        assertEquals(
            DownloadQuality.LOW,
            AppSettings.resolveAdaptiveQualityCeiling(
                tier = StreamQualityTier.VERY_HIGH,
                autoAdjust = true,
                isMetered = true,
                dataSaverAudio = true,
                bandwidthKbps = 50_000
            )
        )

        // AUTOMATIC adapts by downstream bandwidth.
        assertEquals(
            DownloadQuality.LOW,
            AppSettings.resolveAdaptiveQualityCeiling(StreamQualityTier.AUTOMATIC, autoAdjust = false, isMetered = false, dataSaverAudio = false, bandwidthKbps = 180)
        )
        assertEquals(
            DownloadQuality.MEDIUM,
            AppSettings.resolveAdaptiveQualityCeiling(StreamQualityTier.AUTOMATIC, autoAdjust = false, isMetered = false, dataSaverAudio = false, bandwidthKbps = 640)
        )
        assertNull(
            AppSettings.resolveAdaptiveQualityCeiling(StreamQualityTier.AUTOMATIC, autoAdjust = false, isMetered = false, dataSaverAudio = false, bandwidthKbps = 12_000)
        )

        // HIGH on fast Wi-Fi with autoAdjust preserves user's HIGH cap instead of exceeding it.
        assertEquals(
            DownloadQuality.HIGH,
            AppSettings.resolveAdaptiveQualityCeiling(StreamQualityTier.HIGH, autoAdjust = true, isMetered = false, dataSaverAudio = false, bandwidthKbps = 20_000)
        )
    }

    @Test
    fun `isSongExplicit relies strictly on YouTube Music explicit badge flag`() {
        assertTrue(AppSettings.isSongExplicit(Song(id = "1", title = "Clean Title", isExplicit = true)))
        assertFalse(AppSettings.isSongExplicit(Song(id = "2", title = "Track (Explicit)", isExplicit = false)))
        assertFalse(AppSettings.isSongExplicit(Song(id = "3", title = "Normal Track")))
    }

    @Test
    fun `formatStreamBadge formats codec and rounded kbps`() {
        assertEquals("OPUS · 140 kbps", AppSettings.formatStreamBadge("audio/webm; codecs=\"opus\"", 140_200L))
        assertEquals("AAC · 128 kbps", AppSettings.formatStreamBadge("audio/mp4; codecs=\"mp4a.40.2\"", 128_000L))
        assertEquals("OPUS", AppSettings.formatStreamBadge("audio/webm; codecs=\"opus\"", 0L))
    }

    @Test
    fun `MonoAudioProcessor averages stereo PCM-16 and PCM-float samples`() {
        val processor = MonoAudioProcessor(enabled = true)

        // PCM-16 stereo (L=1000, R=-200 -> mono=400 on both channels)
        processor.configure(AudioProcessor.AudioFormat(44_100, 2, C.ENCODING_PCM_16BIT))
        processor.flush()
        val pcm16 = ByteBuffer.allocateDirect(4).order(ByteOrder.nativeOrder()).apply {
            putShort(1000)
            putShort(-200)
            flip()
        }
        processor.queueInput(pcm16)
        val out16 = processor.output.order(ByteOrder.nativeOrder())
        assertEquals(400.toShort(), out16.short)
        assertEquals(400.toShort(), out16.short)

        // PCM-float stereo (L=0.8f, R=0.2f -> mono=0.5f on both channels)
        processor.configure(AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_FLOAT))
        processor.flush()
        val pcmFloat = ByteBuffer.allocateDirect(8).order(ByteOrder.nativeOrder()).apply {
            putFloat(0.8f)
            putFloat(0.2f)
            flip()
        }
        processor.queueInput(pcmFloat)
        val outFloat = processor.output.order(ByteOrder.nativeOrder())
        assertEquals(0.5f, outFloat.float, 0.0001f)
        assertEquals(0.5f, outFloat.float, 0.0001f)
    }
}
