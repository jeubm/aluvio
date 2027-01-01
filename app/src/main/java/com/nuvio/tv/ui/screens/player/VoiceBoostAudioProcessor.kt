@file:androidx.annotation.OptIn(UnstableApi::class)

package com.nuvio.tv.ui.screens.player

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

/** How much voices are raised. Saved on this TV, apart from Nuvio's settings. */
internal enum class VoiceBoost(val db: Float) { OFF(0f), SOFT(4f), STRONG(8f) }

internal object VoiceBoostSetting {
    var value by mutableStateOf(VoiceBoost.OFF)
        private set

    fun load(context: Context) {
        val saved = context.getSharedPreferences("aluvio_playback", 0).getString("voice_boost", null)
        value = VoiceBoost.entries.firstOrNull { it.name == saved } ?: VoiceBoost.OFF
    }

    /** Off, soft, strong, and off again. */
    fun next(context: Context) {
        value = VoiceBoost.entries[(value.ordinal + 1) % VoiceBoost.entries.size]
        context.getSharedPreferences("aluvio_playback", 0).edit().putString("voice_boost", value.name).apply()
    }
}

/**
 * Raises the speech band: the centre channel of a surround mix, or what both stereo channels share.
 * Like [NightModeAudioProcessor] it stays active for PCM and only copies while off.
 */
internal class VoiceBoostAudioProcessor(
    private val boostProvider: () -> VoiceBoost,
) : BaseAudioProcessor() {

    private val limiter = PeakLimiter()
    private var frame = FloatArray(0)
    private var sampleRate = 0
    private var b0 = 0f
    private var a1 = 0f
    private var a2 = 0f
    private var x1 = 0f
    private var x2 = 0f
    private var y1 = 0f
    private var y2 = 0f

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat =
        when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_16BIT, C.ENCODING_PCM_FLOAT -> inputAudioFormat
            else -> AudioProcessor.AudioFormat.NOT_SET
        }

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (!inputBuffer.hasRemaining()) return
        val boost = boostProvider()
        val channels = inputAudioFormat.channelCount
        val output = replaceOutputBuffer(inputBuffer.remaining())
        if (boost == VoiceBoost.OFF || channels <= 0) {
            // Turning it back on must not start from the filter's old state.
            resetFilter()
            output.put(inputBuffer)
            output.flip()
            return
        }
        configureFor(inputAudioFormat.sampleRate)
        if (frame.size != channels) frame = FloatArray(channels)
        inputBuffer.order(ByteOrder.nativeOrder())
        output.order(ByteOrder.nativeOrder())
        val isFloat = inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        val frameBytes = channels * if (isFloat) 4 else 2
        // Android orders surround as left, right, centre.
        val hasCentre = channels == 3 || channels >= 5
        val extra = 10f.pow(boost.db / 20f) - 1f

        while (inputBuffer.remaining() >= frameBytes) {
            for (channel in 0 until channels) {
                val sample = if (isFloat) inputBuffer.float else inputBuffer.short / 32768f
                frame[channel] = if (sample.isFinite()) sample else 0f
            }
            if (hasCentre) {
                frame[2] += extra * speechBand(frame[2])
            } else {
                val shared = if (channels == 1) frame[0] else (frame[0] + frame[1]) / 2f
                val lift = extra * speechBand(shared)
                for (channel in 0 until channels) frame[channel] += lift
            }
            var peak = 0f
            for (channel in 0 until channels) peak = max(peak, abs(frame[channel]))
            val gain = limiter.gainFor(peak)
            for (channel in 0 until channels) {
                val sample = (frame[channel] * gain).coerceIn(-1f, 1f)
                if (isFloat) {
                    output.putFloat(sample)
                } else {
                    output.putShort((sample * 32768f).toInt().coerceIn(-32768, 32767).toShort())
                }
            }
        }
        if (inputBuffer.hasRemaining()) output.put(inputBuffer)
        output.flip()
    }

    override fun onFlush() = resetFilter()

    override fun onReset() {
        resetFilter()
        sampleRate = 0
    }

    /** Band-pass with 0 dB at its 2 kHz centre (RBJ cookbook), wide enough for roughly 1 to 4 kHz. */
    private fun speechBand(x: Float): Float {
        val y = b0 * (x - x2) - a1 * y1 - a2 * y2
        x2 = x1
        x1 = x
        y2 = y1
        y1 = y
        return y
    }

    private fun configureFor(rate: Int) {
        val wanted = if (rate > 0) rate else 48_000
        if (wanted == sampleRate) return
        sampleRate = wanted
        val w0 = 2.0 * PI * 2_000.0 / wanted
        val alpha = sin(w0) / (2.0 * 0.7)
        val a0 = 1.0 + alpha
        b0 = (alpha / a0).toFloat()
        a1 = (-2.0 * cos(w0) / a0).toFloat()
        a2 = ((1.0 - alpha) / a0).toFloat()
        limiter.configure(wanted)
    }

    private fun resetFilter() {
        x1 = 0f
        x2 = 0f
        y1 = 0f
        y2 = 0f
        limiter.reset()
    }
}
