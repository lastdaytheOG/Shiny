package com.shiny.music.playback

import androidx.media3.common.C
import com.shiny.music.intelligence.PcmFrames
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin

class LocalLoudnessTest {
    private fun tone(rate: Int, seconds: Int, db: Double) = ByteBuffer.allocate(rate * seconds * 4).order(ByteOrder.LITTLE_ENDIAN).apply {
        val level = 10.0.pow(db / 20) * 32_767
        repeat(rate * seconds) {
            val value = (level * sin(2 * PI * 997 * it / rate)).toInt().toShort()
            putShort(value).putShort(value)
        }
        flip()
    }

    private fun frames(data: ByteBuffer) = PcmFrames(data, 2, C.ENCODING_PCM_16BIT)

    @Test fun matchesTheStandardCalibrationTone() {
        for (rate in listOf(44_100, 48_000, 96_000)) {
            val meter = LoudnessMeter(rate, 2)
            meter.add(frames(tone(rate, 5, -20.0)))
            assertEquals(-20.0, meter.loudness()!!, 0.1)
        }
    }

    @Test fun ignoresQuietPassages() {
        val meter = LoudnessMeter(48_000, 2)
        meter.add(frames(tone(48_000, 5, -20.0)))
        meter.add(frames(tone(48_000, 20, -50.0)))
        assertEquals(-20.0, meter.loudness()!!, 0.3)
        assertNull(LoudnessMeter(48_000, 2).loudness())
    }

    @Test fun measuresWholeFilesAndSampledWindows() {
        for (seconds in listOf(4, 90)) {
            val audio = tone(8_000, seconds, -20.0).array()
            val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).put("RIFF".toByteArray()).putInt(36 + audio.size)
                .put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(2).putInt(8_000).putInt(32_000).putShort(4).putShort(16)
                .put("data".toByteArray()).putInt(audio.size).array()
            val file = File.createTempFile("shiny", ".wav")
            try {
                file.writeBytes(header + audio)
                val outcome = file.inputStream().use { LocalLoudness.measureFile(it) }
                assertTrue(outcome.handled)
                assertEquals(-20.0, outcome.lufs!!, 0.5)
            } finally {
                file.delete()
            }
        }
    }
}
