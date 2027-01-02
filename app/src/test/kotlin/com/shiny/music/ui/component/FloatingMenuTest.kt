package com.shiny.music.ui.component

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.*
import org.junit.Test

class FloatingMenuTest {
    @Test fun panelStaysInsideSafeBounds() {
        for (area in listOf(IntSize(320, 720), IntSize(720, 320), IntSize(240, 260), IntSize(1200, 900))) {
            val panel = IntSize(minOf(area.width, 312), minOf(area.height, 680))
            for (x in -10..area.width + 10 step 15) for (y in -10..area.height + 10 step 15) {
                val pos = songPanelPosition(Offset(x.toFloat(), y.toFloat()), area, panel, 10)
                assertTrue(pos.x >= 0 && pos.x + panel.width <= area.width)
                assertTrue(pos.y >= 0 && pos.y + panel.height <= area.height)
            }
        }
    }

    @Test fun shortPanelOpensTowardAvailableSpace() {
        val area = IntSize(400, 820)
        val panel = IntSize(300, 260)
        assertEquals(IntOffset(70, 50), songPanelPosition(Offset(360f, 40f), area, panel, 10))
        assertEquals(IntOffset(10, 490), songPanelPosition(Offset(20f, 760f), area, panel, 10))
    }

    @Test fun sheetAndSongMenuAreMutuallyExclusive() {
        val state = MenuState()
        state.showFloating {}
        assertTrue(state.floating && state.isVisible)
        state.dismiss()
        assertFalse(state.isVisible)
        state.show {}
        assertTrue(state.isVisible && !state.floating)
    }
}
