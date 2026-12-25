package com.shiny.music.playback

import androidx.media3.common.C
import androidx.media3.common.Format
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceMeterTest {
    private val format = Format.Builder().setSampleMimeType("audio/raw").setPcmEncoding(C.ENCODING_PCM_16BIT)
        .setChannelCount(2).setSampleRate(44_100).build()

    private fun tone(hz: Double, gain: Double) = ByteBuffer.allocateDirect(2048 * 4).order(ByteOrder.nativeOrder()).apply {
        repeat(2048) { i ->
            val v = (sin(2 * PI * hz * i / 44_100) * gain * 32767).toInt().toShort()
            putShort(v); putShort(v)
        }
        flip()
    }

    @After
    fun off() {
        VoiceMeter.enabled = false
        VoiceMeter.release(this)
    }

    @Test
    fun `off it reads nothing and never moves the buffer`() {
        VoiceMeter.own(this)
        val buffer = tone(800.0, 0.5)
        VoiceMeter.buffer(this, buffer, 0, format)
        VoiceMeter.position(this, 0)
        assertFalse(VoiceMeter.read(VoiceMeter.Reading()))
        assertEquals(0, buffer.position())
    }

    @Test
    fun `it reports what is heard now, not what is buffered ahead`() {
        VoiceMeter.enabled = true
        VoiceMeter.own(this)
        val loud = tone(800.0, 0.8)
        VoiceMeter.buffer(this, loud, 1_000_000, format)
        VoiceMeter.buffer(this, tone(800.0, 0.05), 3_000_000, format)
        assertEquals(0, loud.position())
        val reading = VoiceMeter.Reading()
        VoiceMeter.position(this, 1_000_000)
        assertTrue(VoiceMeter.read(reading))
        assertTrue(reading.level > 0.8f)
        VoiceMeter.position(this, 3_000_000)
        assertTrue(VoiceMeter.read(reading))
        assertTrue(reading.level < 0.2f)
    }

    @Test
    fun `a player that is not the one playing is ignored`() {
        VoiceMeter.enabled = true
        VoiceMeter.own(this)
        VoiceMeter.buffer("other", tone(800.0, 0.8), 0, format)
        VoiceMeter.position(this, 0)
        assertFalse(VoiceMeter.read(VoiceMeter.Reading()))
    }
}
