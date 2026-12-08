package com.shiny.music.eq

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import com.shiny.music.eq.audio.BiquadFilter
import com.shiny.music.eq.data.FilterType
import com.shiny.music.eq.data.ParametricEQBand
import com.shiny.music.eq.fx.EffectPreset
import com.shiny.music.eq.fx.SoundFxAudioProcessor
import com.shiny.music.eq.fx.SoundFxEngine
import com.shiny.music.eq.fx.SoundFxSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin

class ShinyAudioDspTest {
    private val sampleRate = 48_000

    @Before
    fun resetEngine() {
        SoundFxEngine.update { SoundFxSettings() }
        SoundFxEngine.setEnabled(false)
        SoundFxEngine.setOriginal(false)
        SoundFxEngine.eqHeadroomDb = 0f
    }

    @Test
    fun `low pass and high pass biquad filters attenuate stopband cleanly`() {
        val lowPass = BiquadFilter(sampleRate, frequency = 1_000.0, gain = 0.0, q = 0.707, filterType = FilterType.LPQ)
        assertTrue("LPQ passband near 0 dB", abs(lowPass.magnitudeDb(100.0)) < 0.25)
        assertTrue("LPQ attenuates 10kHz strongly", lowPass.magnitudeDb(10_000.0) < -30.0)

        val highPass = BiquadFilter(sampleRate, frequency = 1_000.0, gain = 0.0, q = 0.707, filterType = FilterType.HPQ)
        assertTrue("HPQ passband near 0 dB", abs(highPass.magnitudeDb(10_000.0)) < 0.25)
        assertTrue("HPQ attenuates 100Hz strongly", highPass.magnitudeDb(100.0) < -30.0)
    }

    @Test
    fun `built in EQ presets compute valid response curves`() {
        val freqs = EqResponseCurve.logSpaced(128)
        val curve = EqResponseCurve(freqs, sampleRate)
        val bassBoost = ShinyEqPresets.BuiltIn.first { it.id == "bass_boost" }
        val resp = curve.response(bassBoost.nodes)
        val idx31 = freqs.indices.minBy { abs(freqs[it] - 31.0) }
        val idx16k = freqs.indices.minBy { abs(freqs[it] - 16_000.0) }
        assertTrue("Bass boost elevates 31Hz (${resp[idx31]} dB) well above 16kHz (${resp[idx16k]} dB)", resp[idx31] > resp[idx16k] + 4.5)

        val flat = curve.response(ShinyEqPresets.flatNodes())
        assertTrue("Flat curve stays near 0 dB", flat.all { abs(it) < 0.05 })
    }

    @Test
    fun `combined spatial crossfeed loudness and fx never clip`() {
        SoundFxEngine.update {
            EffectPreset.EightDSlowedReverb.settings(it).copy(
                loudnessEnabled = true,
                loudnessBoostDb = 12f,
                loudnessCompression = 1f,
                spatialEnabled = true,
                spatialAmount = 1f,
                bassDb = 12f,
                clarityDb = 6f,
            )
        }
        SoundFxEngine.eqHeadroomDb = 10f

        val processor = SoundFxAudioProcessor()
        processor.configure(AudioProcessor.AudioFormat(sampleRate, 2, C.ENCODING_PCM_16BIT))
        processor.flush()

        val frames = sampleRate * 2
        val input = ShortArray(frames * 2) { idx ->
            val frame = idx / 2
            val t = frame.toDouble() / sampleRate
            val wave = sin(2 * PI * 60 * t) * 0.7 + sin(2 * PI * 180 * t) * 0.3
            (wave * 32_767).toInt().toShort()
        }

        val out = processChunked(processor, input)
        var maxRun = 0
        var run = 0
        for (sample in out) {
            run = if (abs(sample.toInt()) >= 32_766) run + 1 else 0
            maxRun = max(maxRun, run)
        }
        assertTrue("Limiter prevented sustained clipping: run=$maxRun", maxRun < 3)
    }

    @Test
    fun `mono downmix equates left and right channels smoothly`() {
        SoundFxEngine.update { SoundFxSettings(mono = true) }
        val processor = SoundFxAudioProcessor()
        processor.configure(AudioProcessor.AudioFormat(sampleRate, 2, C.ENCODING_PCM_16BIT))
        processor.flush()

        val frames = sampleRate
        val input = ShortArray(frames * 2) { idx ->
            if (idx % 2 == 0) (sin(2 * PI * 300 * (idx / 2) / sampleRate) * 16_000).toInt().toShort() else 0
        }
        val out = processChunked(processor, input)
        // Inspect the tail after smoothing settles.
        val tailStart = out.size - 1_000
        for (i in tailStart until out.size step 2) {
            val diff = abs(out[i].toInt() - out[i + 1].toInt())
            assertTrue("Expected mono channel parity after settle, diff=$diff", diff <= 4)
        }
    }

    private fun processChunked(processor: SoundFxAudioProcessor, input: ShortArray): ShortArray {
        val out = ShortArray(input.size)
        var offset = 0
        val chunkShorts = 2_048
        while (offset < input.size) {
            val count = minOf(chunkShorts, input.size - offset)
            val buf = ByteBuffer.allocateDirect(count * 2).order(ByteOrder.nativeOrder())
            for (i in 0 until count) buf.putShort(input[offset + i])
            buf.flip()
            processor.queueInput(buf)
            val result = processor.output
            val got = result.remaining() / 2
            result.asShortBuffer().get(out, offset, got)
            offset += count
        }
        return out
    }
}
