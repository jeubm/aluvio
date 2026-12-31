package com.nuvio.app.features.player

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertTrue

class VoiceBoostAudioProcessorTest {

    /** Settled peak of a quiet mono tone after the processor, relative to its input peak. */
    private fun gainAt(hz: Double, boost: VoiceBoost): Float {
        val processor = VoiceBoostAudioProcessor { boost }.apply {
            configure(AudioProcessor.AudioFormat(48_000, 1, C.ENCODING_PCM_FLOAT))
            flush()
        }
        val input = ByteBuffer.allocateDirect(9_600 * 4).order(ByteOrder.nativeOrder())
        repeat(9_600) { input.putFloat((0.1 * sin(2 * PI * hz * it / 48_000)).toFloat()) }
        input.flip()
        processor.queueInput(input)
        val output = processor.output.order(ByteOrder.nativeOrder())
        val samples = FloatArray(output.remaining() / 4) { output.float }
        return samples.drop(4_800).maxOf { abs(it) } / 0.1f
    }

    @Test
    fun liftsSpeechAndLeavesBassAlone() {
        assertTrue(gainAt(2_000.0, VoiceBoost.SOFT) in 1.5f..1.65f)
        assertTrue(gainAt(2_000.0, VoiceBoost.STRONG) in 2.4f..2.6f)
        assertTrue(gainAt(60.0, VoiceBoost.STRONG) < 1.1f)
        assertTrue(gainAt(2_000.0, VoiceBoost.OFF) in 0.99f..1.01f)
    }
}
