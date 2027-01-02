package com.shiny.music.ui.liquid.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistMotionTest {
    @Test fun titleFadeClampsAtBothEnds() {
        assertEquals(0f, playlistProgress(-60f, -30f, 0f), 0f)
        assertEquals(1f, playlistProgress(12f, -30f, 0f), 0f)
    }

    @Test fun scrollIsMonotonicAndReversible() {
        val steps = (0..100).map { playlistProgress(it.toFloat(), 0f, 100f) }
        assertTrue(steps.zipWithNext().all { (a, b) -> b >= a })
        steps.indices.forEach { assertEquals(1f, steps[it] + steps[100-it], .00001f) }
    }

    @Test fun buttonsWaitForTitleAndFinishTogether() {
        assertEquals(0f, playlistProgress(.2f, .26f, 1f), 0f)
        assertTrue(playlistProgress(.2f, .12f, 1f) > 0f)
        assertEquals(1f, playlistProgress(1f, .26f, 1f), 0f)
    }
}
