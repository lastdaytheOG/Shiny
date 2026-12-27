package com.shiny.music.ui.liquid.lockscreen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LockChoreographyTest {
    @Test
    fun everyPartStartsHiddenAndEndsInPlace() {
        LockPart.entries.forEach { part ->
            assertEquals(0f, LockChoreography.appeared(part, 0f), 0f)
            assertEquals(0f, LockChoreography.arrived(part, 0f), 0f)
            assertEquals(1f, LockChoreography.appeared(part, 1f), 0.001f)
            assertEquals(1f, LockChoreography.arrived(part, 1f), 0.001f)
        }
        assertEquals(1f, LockChoreography.groundScale(1f), 0.001f)
    }

    @Test
    fun theClockLeadsAndTheControlsFollow() {
        val shown = LockPart.entries.map { LockChoreography.arrived(it, 0.3f) }
        assertEquals(shown.sortedDescending(), shown)
        assertTrue(shown.first() > shown.last())
    }

    @Test
    fun theBackgroundOnlyDissolvesOverALitScreen() {
        assertEquals(1f, LockChoreography.groundAlpha(0f, dissolves = false), 0f)
        assertEquals(0f, LockChoreography.groundAlpha(0f, dissolves = true), 0f)
        assertEquals(1f, LockChoreography.groundAlpha(0.4f, dissolves = true), 0f)
    }
}
