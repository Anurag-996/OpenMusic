package com.openmusic.app.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer

/**
 * Lightweight ExoPlayer [AudioProcessor] that sums stereo PCM-16 or PCM-float
 * channels to dual-mono (`(L + R) / 2`) in real time when [enabled] is true.
 */
@UnstableApi
internal class MonoAudioProcessor(
    @Volatile var enabled: Boolean = false
) : BaseAudioProcessor() {

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        val supportedEncoding = inputAudioFormat.encoding == C.ENCODING_PCM_16BIT ||
            inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        return if (supportedEncoding && inputAudioFormat.channelCount == 2) {
            inputAudioFormat
        } else {
            AudioProcessor.AudioFormat.NOT_SET
        }
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val outputBuffer = replaceOutputBuffer(remaining)
        if (!enabled || inputAudioFormat.channelCount != 2) {
            outputBuffer.put(inputBuffer)
            outputBuffer.flip()
            return
        }

        when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_16BIT -> {
                val frameCount = remaining / 4 // 2 channels * 2 bytes
                repeat(frameCount) {
                    val left = inputBuffer.short.toInt()
                    val right = inputBuffer.short.toInt()
                    val mono = ((left + right) / 2)
                        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                        .toShort()
                    outputBuffer.putShort(mono)
                    outputBuffer.putShort(mono)
                }
                repeat(remaining % 4) { outputBuffer.put(inputBuffer.get()) }
            }
            C.ENCODING_PCM_FLOAT -> {
                val frameCount = remaining / 8 // 2 channels * 4 bytes
                repeat(frameCount) {
                    val left = inputBuffer.float
                    val right = inputBuffer.float
                    val mono = ((left + right) * 0.5f).coerceIn(-1f, 1f)
                    outputBuffer.putFloat(mono)
                    outputBuffer.putFloat(mono)
                }
                repeat(remaining % 8) { outputBuffer.put(inputBuffer.get()) }
            }
            else -> outputBuffer.put(inputBuffer)
        }
        outputBuffer.flip()
    }
}
