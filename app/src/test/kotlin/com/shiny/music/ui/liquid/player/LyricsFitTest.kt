package com.shiny.music.ui.liquid.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsFitTest {
    private val line = { f: Float -> (600 * f).toInt() }
    private val next = { f: Float -> (200 * f).toInt() }

    @Test
    fun `keeps its size when both lines fit`() {
        assertEquals(1.2f, fitLyric(1.2f, 2000, line, next), 0f)
    }

    @Test
    fun `shrinks until the next line fits whole`() {
        val factor = fitLyric(1.45f, 850, line, next)
        assertEquals(1f, factor, 0f)
        assertTrue(line(factor) + next(factor) <= 850)
    }

    @Test
    fun `gives up the next line before the line gets small`() {
        val factor = fitLyric(1f, 560, line, next)
        assertEquals(0.86f, factor, 0f)
        assertTrue(line(factor) <= 560)
    }

    @Test
    fun `never leaves the list of sizes`() {
        assertEquals(0.44f, fitLyric(1f, 10, line, next), 0f)
    }
}
