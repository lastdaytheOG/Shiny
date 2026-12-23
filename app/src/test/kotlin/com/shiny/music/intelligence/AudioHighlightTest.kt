package com.shiny.music.intelligence

import kotlin.math.PI
import kotlin.math.sin
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioHighlightTest {
    @Test fun rejectsSilenceAndSteadyTone() {
        assertNull(AudioHighlight.detect(FloatArray(240000)))
        assertNull(AudioHighlight.detect(FloatArray(240000) { sin(it * PI / 10).toFloat() }))
    }

    @Test fun locatesRepeatedInstrumentalAfterQuietVerse() {
        val pcm = FloatArray(480000) { sample ->
            val seconds = sample / 4000
            val beat = seconds % 50
            val hook = beat in 26..37
            val amplitude = when {
                hook -> if (sample % 2000 < 400) 0.8 else 0.45
                seconds == 16 -> 0.95
                else -> 0.08
            }
            val hz = if (hook) 120 + beat * 8 else 220
            (amplitude * sin(2 * PI * hz * sample / 4000)).toFloat()
        }
        val time = AudioHighlight.detect(pcm) ?: error("No highlight")
        assertTrue("Selected $time", time in 22500L..26500L || time in 72500L..76500L)
    }
}
