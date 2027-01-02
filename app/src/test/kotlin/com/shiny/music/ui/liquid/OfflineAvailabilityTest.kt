package com.shiny.music.ui.liquid

import org.junit.Assert.*
import org.junit.Test

class OfflineAvailabilityTest {
    @Test fun partialStreamsAndUnknownLengthsDoNotCount() {
        assertFalse(completeMedia(100, 30) { length -> length <= 30 })
        assertFalse(completeMedia(-1, null) { true })
        assertFalse(completeMedia(0, 0) { true })
        assertTrue(completeMedia(-1, 400) { it == 400L })
        assertTrue(completeMedia(500, 200) { it == 500L })
    }

    @Test fun followsShuffleWithoutRemovingEntriesOrWrapping() {
        val order = listOf(2, 0, 3, 1)
        fun next(i: Int) = order.getOrNull(order.indexOf(i) + 1) ?: -1
        assertEquals(3, nextPlayableIndex(2, order.size, ::next) { it == 3 || it == 1 })
        assertNull(nextPlayableIndex(1, order.size, ::next) { true })
        assertNull(nextPlayableIndex(0, 1, { 0 }) { true })
        assertNull(nextPlayableIndex(0, 3, { (it + 1) % 3 }) { it == 0 })
        assertNull(nextPlayableIndex(0, 0, { 1 }) { true })
    }
}
