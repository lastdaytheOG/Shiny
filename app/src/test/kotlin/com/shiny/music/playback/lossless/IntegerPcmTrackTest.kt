package com.shiny.music.playback.lossless

import android.media.AudioFormat
import org.junit.Assert.assertEquals
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class IntegerPcmTrackTest {
    private val samples = intArrayOf(-8_388_608, -8_388_607, -1, 0, 1, 255, 256, 65_535, 1_234_567, 8_388_606, 8_388_607)

    private fun buffer(size: Int) = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN)

    @Test fun everyTwentyFourBitValueSurvivesTheFloatTrip() {
        val input = buffer(samples.size * 4)
        samples.forEach { input.putFloat(it / 8_388_608f) }
        input.flip()
        val packed = buffer(samples.size * 3)
        widenPcm(input, AudioFormat.ENCODING_PCM_FLOAT, packed, AudioFormat.ENCODING_PCM_24BIT_PACKED, samples.size)
        samples.forEachIndexed { index, expected ->
            val at = index * 3
            val value = (packed.get(at).toInt() and 0xFF) or ((packed.get(at + 1).toInt() and 0xFF) shl 8) or (packed.get(at + 2).toInt() shl 16)
            assertEquals(expected, value)
        }
        input.rewind()
        val wide = buffer(samples.size * 4)
        widenPcm(input, AudioFormat.ENCODING_PCM_FLOAT, wide, AudioFormat.ENCODING_PCM_32BIT, samples.size)
        samples.forEachIndexed { index, expected -> assertEquals(expected shl 8, wide.getInt(index * 4)) }
    }

    @Test fun sixteenBitIsPaddedNotScaled() {
        val input = buffer(4).putShort(-32_768).putShort(12_345)
        input.flip()
        val output = buffer(8)
        widenPcm(input, AudioFormat.ENCODING_PCM_16BIT, output, AudioFormat.ENCODING_PCM_32BIT, 2)
        assertEquals(-32_768 shl 16, output.getInt(0))
        assertEquals(12_345 shl 16, output.getInt(4))
    }
}
