package com.shiny.music.ui.liquid.shell

import org.junit.Assert.*
import org.junit.Test

class ChromeCollapseTest {
    private fun frame(p: Float, width: Int = 336, search: Boolean = true, extra: Int = 0) =
        ChromeFrame(p, width, 62, 54, 8, extra, search, 128)

    @Test fun restoredBarMatchesExistingDimensions() {
        val expanded = frame(0f)
        assertEquals(54, expanded.height)
        assertEquals(336, expanded.playerWidth)
        assertEquals(266, expanded.tabs)
        assertEquals(62, expanded.rowTop)
        assertEquals(65, frame(0f, extra = 3).rowTop)
        val compact = frame(1f)
        assertEquals(62, compact.height)
        assertEquals(62, compact.tabs)
        assertEquals(70, compact.start)
        assertEquals(196, compact.playerWidth)
        assertEquals(0, compact.rowTop)
    }

    @Test fun playerClearsTabsAndSearchDuringDescentAndReturn() {
        for (width in listOf(216, 252, 292, 336, 412, 700)) {
            for (search in listOf(true, false)) {
                var previous = frame(0f, width, search)
                for (i in 0..1000) {
                    val f = frame(i / 1000f, width, search)
                    assertTrue(f.playerWidth >= 128)
                    assertTrue(f.rowTop <= previous.rowTop)
                    assertTrue(f.playerWidth <= previous.playerWidth)
                    assertTrue(f.height >= previous.height)
                    if (f.height > f.rowTop) {
                        assertTrue(f.start >= f.tabs + 8)
                        if (search) assertTrue(f.start + f.playerWidth <= width - f.orb - 8)
                    }
                    previous = f
                }
            }
        }
    }

    @Test fun libraryTapNeverHitsActiveTransportInCompactState() {
        val compact = frame(1f)
        val libraryCentre = frame(0f).tabs * 5 / 6
        assertTrue(libraryCentre in compact.start until compact.start + compact.playerWidth)
        assertTrue(chromeControlsLocked(1f))
        for (i in 999 downTo 1) assertTrue(chromeControlsLocked(i / 1000f))
        assertFalse(chromeControlsLocked(0f))
    }

    @Test fun flickDirectionOverridesPartialDrag() {
        assertEquals(1f, chromeDestination(.12f, -700f), 0f)
        assertEquals(0f, chromeDestination(.88f, 700f), 0f)
        assertEquals(1f, chromeDestination(.6f, 20f), 0f)
        assertEquals(0f, chromeDestination(.4f, -20f), 0f)
    }
}
