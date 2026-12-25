package com.shiny.music.intelligence

import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sin

class OutroDetectorTest {
    private val rate = 11_025

    private fun track(bodySeconds: Int, fadeSeconds: Int, silenceSeconds: Int = 0): FloatArray {
        val total = (bodySeconds + fadeSeconds + silenceSeconds) * rate
        return FloatArray(total) { i ->
            val t = i / rate.toDouble()
            val amp = when {
                t < bodySeconds -> 0.5
                t < bodySeconds + fadeSeconds -> 0.5 * (1 - (t - bodySeconds) / fadeSeconds)
                else -> 0.0
            }
            (amp * sin(2 * Math.PI * 220 * t)).toFloat()
        }
    }

    @Test fun fadingOutroIsFoundAtTheBodyEnd() {
        val outro = OutroDetector.outroMs(track(60, 10, 3), rate)
        assertTrue("was $outro", outro != null && outro in 60_000L..70_000L)
    }

    @Test fun abruptEndingHasNoOutro() {
        assertNull(OutroDetector.outroMs(track(60, 0), rate))
    }

    @Test fun silenceOrAmbienceIsNotAnalysed() {
        val quiet = FloatArray(60 * rate) { (0.00001 * sin(it * 0.01)).toFloat() }
        assertNull(OutroDetector.outroMs(quiet, rate))
    }
}
