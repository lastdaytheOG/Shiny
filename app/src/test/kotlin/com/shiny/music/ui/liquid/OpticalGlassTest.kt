package com.shiny.music.ui.liquid

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OpticalGlassTest {
    @Test fun indicatorSettlesExactlyAtEveryTab() {
        for (i in 0..8) {
            assertEquals(0f, lensTravel(i.toFloat()), 0f)
            assertEquals(1f, lensTravel(i + 0.5f), 0f)
        }
    }

    @Test fun indicatorIsBoundedAndReversibleThroughSpringOvershoot() {
        for (i in -100..800) {
            val position = i / 100f
            assertTrue(lensTravel(position) in 0f..1f)
            assertEquals(lensTravel(position), lensTravel(-position), 0.00001f)
        }
    }
}
