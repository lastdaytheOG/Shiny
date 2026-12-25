package com.shiny.music.playback.lossless

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import com.shiny.music.eq.audio.CustomEqualizerAudioProcessor
import com.shiny.music.eq.fx.SoundFxAudioProcessor
import com.shiny.music.eq.fx.SoundFxEngine
import com.shiny.music.eq.fx.SoundFxSettings
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class FloatEffectsTest {
    private val rate = 48_000

    @Before
    fun resetEngine() {
        SoundFxEngine.update { SoundFxSettings() }
        SoundFxEngine.setEnabled(false)
        SoundFxEngine.setOriginal(false)
        SoundFxEngine.eqHeadroomDb = 0f
    }

    private fun format(encoding: Int, channels: Int = 1) = Format.Builder().setSampleMimeType(MimeTypes.AUDIO_RAW)
        .setPcmEncoding(encoding).setSampleRate(rate).setChannelCount(channels).build()

    private fun pcm(samples: List<Float>): ByteBuffer = ByteBuffer.allocateDirect(samples.size * 4).order(ByteOrder.LITTLE_ENDIAN).apply {
        samples.forEach(::putFloat)
        flip()
    }

    private fun floats(data: ByteBuffer) = data.duplicate().order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().let { b -> List(b.remaining()) { b.get() } }

    @Test fun neutralEffectsKeepEveryTwentyFourBitSample() {
        val effects = FloatEffects(listOf(CustomEqualizerAudioProcessor()), listOf(SoundFxAudioProcessor()))
        assertEquals(2, effects.configure(format(C.ENCODING_PCM_24BIT, 2), true))
        val samples = List(2_000) { (it * 7_919 % 16_777_216) - 8_388_608 }
        val input = ByteBuffer.allocateDirect(samples.size * 3).order(ByteOrder.LITTLE_ENDIAN)
        samples.forEach { input.put(it.toByte()).put((it shr 8).toByte()).put((it shr 16).toByte()) }
        input.flip()
        val out = floats(effects.process(input, 0))
        assertEquals(samples, out.map { (it * 8_388_608f).toInt() })
    }

    @Test fun cutsLongSilenceAndKeepsTheClockRight() {
        val effects = FloatEffects()
        effects.configure(format(C.ENCODING_PCM_FLOAT), true)
        effects.skipSilence = true
        val song = List(rate) { 0.5f } + List(rate * 5) { 0f } + List(rate) { 0.25f }
        val heard = mutableListOf<Float>()
        var at = 0
        var expectedUs = 0L
        for (part in song.chunked(4_800)) {
            val out = floats(effects.process(pcm(part), at * 1_000_000L / rate))
            if (out.isNotEmpty()) assertEquals(expectedUs.toDouble(), effects.outputTimeUs.toDouble(), 2.0)
            heard += out
            expectedUs = heard.size * 1_000_000L / rate
            at += part.size
        }
        assertEquals(rate * 2 + 2 * rate / 50, heard.size)
        assertEquals(500_000L, effects.mediaTimeUs(500_000))
        assertEquals(1_010_000L, effects.mediaTimeUs(1_010_000))
        assertEquals(6_500_000.0, effects.mediaTimeUs(1_540_000).toDouble(), 2.0)
    }

    @Test fun keepsShortSilenceAndReleasesItWhenSwitchedOff() {
        val effects = FloatEffects()
        effects.configure(format(C.ENCODING_PCM_FLOAT), true)
        effects.skipSilence = true
        val quiet = List(rate) { 0f }
        assertEquals(0, effects.process(pcm(quiet), 0).remaining())
        effects.skipSilence = false
        assertEquals(rate + 10, floats(effects.process(pcm(List(10) { 0f }), 1_000_000)).size)
        assertEquals(0L, effects.outputTimeUs)
        assertEquals(1_000L, effects.mediaTimeUs(1_000))
    }
}
