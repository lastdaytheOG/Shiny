package com.shiny.music.playback.lossless

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.exoplayer.audio.AudioSink
import org.junit.Assert.*
import org.junit.Test
import java.lang.reflect.Proxy
import java.nio.ByteBuffer

class HighResAudioSinkTest {
    private class Fake {
        val calls = mutableListOf<String>()
        var pending = false
        var ended = false
        val sink = Proxy.newProxyInstance(AudioSink::class.java.classLoader, arrayOf(AudioSink::class.java)) { _, method, _ ->
            calls += method.name
            when (method.name) {
                "hasPendingData" -> pending
                "isEnded" -> ended
                "handleBuffer" -> true
                "flush", "reset" -> { pending = false; null }
                "getFormatSupport" -> AudioSink.SINK_FORMAT_SUPPORTED_DIRECTLY
                else -> when (method.returnType) {
                    Boolean::class.java -> false
                    Long::class.java -> 0L
                    Int::class.java -> 0
                    else -> null
                }
            }
        } as AudioSink
    }

    private val standard = Fake()
    private val precise = Fake()
    private var processing = false
    private val effects = FloatEffects()
    private val output = HighResAudioSink(standard.sink, precise.sink, effects) { processing }

    private fun flac(bits: Int) = Format.Builder().setSampleMimeType(MimeTypes.AUDIO_FLAC).setInitializationData(listOf(
        ByteArray(42).apply {
            "fLaC".toByteArray().copyInto(this)
            this[4] = 0x80.toByte()
            this[7] = 34
            var n = (96_000L shl 44) or (1L shl 41) or ((bits - 1L) shl 36) or 960_000L
            for (i in 25 downTo 18) {
                this[i] = n.toByte()
                n = n ushr 8
            }
        },
    )).build()

    private fun pcm(encoding: Int) = Format.Builder().setSampleMimeType(MimeTypes.AUDIO_RAW).setPcmEncoding(encoding)
        .setChannelCount(2).setSampleRate(96_000).build()

    private fun start(bits: Int) {
        output.prepareCodec(flac(bits))
        output.configure(pcm(if (output.wants(flac(bits))) C.ENCODING_PCM_FLOAT else C.ENCODING_PCM_16BIT), 0, null)
    }

    private fun feed() = output.handleBuffer(ByteBuffer.allocateDirect(64), 0, 1)

    @Test fun picksOutputFromSourceDepthAndProcessing() {
        assertTrue(output.wants(flac(24)))
        assertFalse(output.wants(flac(16)))
        assertFalse(output.wants(Format.Builder().setSampleMimeType(MimeTypes.AUDIO_OPUS).build()))
        processing = true
        assertFalse(output.wants(flac(24)))
        processing = false
        output.setSkipSilenceEnabled(true)
        assertTrue(output.wants(flac(24)))
    }

    @Test fun finishesTheOldSongBeforeChangingOutput() {
        output.play()
        start(16)
        assertTrue(feed())
        standard.pending = true
        start(24)
        assertFalse(feed())
        assertTrue("playToEndOfStream" in standard.calls)
        assertFalse("configure" in precise.calls)
        standard.ended = true
        assertTrue(feed())
        assertTrue(precise.calls.containsAll(listOf("configure", "play", "handleBuffer")))
    }

    @Test fun seekDuringAChangeUsesTheNewOutput() {
        start(24)
        precise.pending = true
        start(16)
        output.flush()
        assertTrue(feed())
        assertTrue("handleBuffer" in standard.calls)
        assertFalse("handleBuffer" in precise.calls)
    }

    @Test fun reportsWhenEffectsMakeTheCurrentOutputStale() {
        start(24)
        assertFalse(output.outdated)
        processing = true
        assertTrue(output.outdated)
        assertFalse(output.canReuse(flac(24)))
        start(24)
        assertFalse(output.outdated)
        assertTrue(output.canReuse(flac(16)))
    }

    @Test fun keepsFullDepthForRawFiles() {
        assertTrue(output.wants(pcm(C.ENCODING_PCM_24BIT)))
        assertTrue(output.wants(pcm(C.ENCODING_PCM_FLOAT)))
        assertFalse(output.wants(pcm(C.ENCODING_PCM_16BIT)))
        output.prepareRaw(pcm(C.ENCODING_PCM_24BIT))
        output.configure(pcm(C.ENCODING_PCM_24BIT), 0, null)
        assertTrue(feed())
        assertTrue("handleBuffer" in precise.calls)
        assertFalse(output.outdated)
        processing = true
        assertTrue(output.outdated)
        output.flush()
        assertFalse(output.outdated)
        assertTrue(feed())
        assertTrue("handleBuffer" in standard.calls)
        start(16)
        assertFalse(output.outdated)
    }
}
