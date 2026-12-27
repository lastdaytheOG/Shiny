package com.shiny.music.ui.liquid.lockscreen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LockNumeralsTest {
    private fun points(glyph: Glyph) = glyph.steps.flatMap {
        when (it) {
            is InkStep.Move -> listOf(it.x to it.y)
            is InkStep.Line -> listOf(it.x to it.y)
            is InkStep.Curve -> listOf(it.x to it.y)
            is InkStep.Dot -> listOf(it.x to it.y)
        }
    }

    @Test
    fun everyDigitStaysInsideItsBoxAtEveryStretch() {
        for (stretch in listOf(1f, 1.35f, 2f, 2.6f)) for (stroke in listOf(4f, 12f, 20f)) for (face in LockClockFace.entries) {
            val height = LockNumerals.BaseHeight * stretch
            for (c in '0'..'9') {
                val glyph = LockNumerals.glyph(c, LockNumerals.BaseWidth, height, stroke, face.roundness)
                assertTrue("$c has ink", glyph.steps.isNotEmpty())
                points(glyph).forEach { (x, y) ->
                    assertTrue("$c x=$x at $stretch", x in -0.5f..LockNumerals.BaseWidth * 1.05f)
                    assertTrue("$c y=$y at $stretch", y in stroke / 2f - 0.5f..height + stroke / 2f + 0.5f)
                }
                assertTrue("$c is finite", points(glyph).all { it.first.isFinite() && it.second.isFinite() })
            }
        }
    }

    @Test
    fun digitsReachBothEndsSoRowsAlign() {
        val height = LockNumerals.BaseHeight * 2f
        for (c in '0'..'9') {
            val ys = points(LockNumerals.glyph(c, LockNumerals.BaseWidth, height, 10f, 1f)).map { it.second }
            assertEquals("$c top", 5f, ys.min(), 0.6f)
            assertEquals("$c bottom", height + 5f, ys.max(), 0.6f)
        }
    }

    @Test
    fun stretchingChangesHeightButNotWidth() {
        val short = LockNumerals.line("21:48", 1f, 12f, 1f)
        val tall = LockNumerals.line("21:48", 2.4f, 12f, 1f)
        assertEquals(short.width, tall.width, 0.01f)
        assertTrue(tall.height > short.height * 2f)
    }
}
