package com.shiny.music.export

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RingtoneWindowTest {
    private fun pcm(vararg blocks: Pair<Float, Int>): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        for ((seconds, value) in blocks) repeat((seconds * RINGTONE_LEVEL_RATE).toInt()) {
            out.write(value and 0xFF)
            out.write(value shr 8)
        }
        return out.toByteArray()
    }

    @Test
    fun `the clip never leaves the song`() {
        assertEquals(170f, ringtoneStart(400f, 30f, 200f), 0f)
        assertEquals(0f, ringtoneStart(-5f, 30f, 200f), 0f)
        assertEquals(0f, ringtoneStart(4f, 12f, 12f), 0f)
        assertEquals(12f, ringtoneLength(30f, 12f), 0f)
    }

    @Test
    fun `the best part is the loudest stretch`() {
        val levels = ringtoneLevelsOf(pcm(20f to 1000, 10f to 20000, 20f to 1000))
        assertEquals(50 * RINGTONE_LEVELS_PER_SECOND, levels.size)
        assertEquals(1f, levels.max(), 0.001f)
        assertEquals(20f, loudestStart(levels, 10f), 0.2f)
    }

    @Test
    fun `silence and short songs start at the beginning`() {
        assertEquals(0f, loudestStart(ringtoneLevelsOf(pcm(30f to 0)), 10f), 0f)
        assertEquals(0f, loudestStart(ringtoneLevelsOf(pcm(4f to 5000)), 10f), 0f)
        assertEquals(0f, loudestStart(FloatArray(0), 10f), 0f)
    }

    @Test
    fun `negative samples count as sound`() {
        assertEquals(1f, ringtoneLevelsOf(pcm(1f to -12000)).max(), 0.001f)
    }

    @Test
    fun `the preview fades like the saved clip`() {
        assertEquals(0f, ringtoneVolume(0f, 30f, true), 0f)
        assertEquals(1f, ringtoneVolume(15f, 30f, true), 0f)
        assertEquals(0.5f, ringtoneVolume(29f, 30f, true), 0.01f)
        assertEquals(1f, ringtoneVolume(0f, 30f, false), 0f)
        assertTrue(ringtoneFadeOut(10f) < 2f)
    }

    @Test
    fun `times read to a tenth`() {
        assertEquals("1:04.5", ringtoneClock(64.5f))
        assertEquals("0:00.0", ringtoneClock(-1f))
        assertEquals("1:00.0", ringtoneClock(59.96f))
    }
}
