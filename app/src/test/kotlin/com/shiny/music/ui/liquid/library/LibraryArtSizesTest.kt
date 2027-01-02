package com.shiny.music.ui.liquid.library

import androidx.compose.ui.unit.dp
import com.shiny.music.ui.liquid.PageMargin
import org.junit.Assert.*
import org.junit.Test

class LibraryArtSizesTest {
    @org.junit.Test
    fun secondaryLibrarySectionsReturnToTheirParent() {
        org.junit.Assert.assertEquals(LibraryTab.Playlists, LibraryTab.Imported.parent)
        org.junit.Assert.assertEquals(listOf(LibraryTab.Downloads, LibraryTab.Device, LibraryTab.Cached),
            LibraryTab.entries.filter { it.offline })
        LibraryTab.entries.filter { it.offline }.forEach { org.junit.Assert.assertEquals(LibraryTab.All, it.parent) }
    }

    private val phones = listOf(360, 375, 393, 412, 430).map { it.dp }

    @Test fun shelvesShowTwoWholeCoversAndPartOfTheNext() {
        for (width in phones) {
            val sizes = libraryArtSizes(width, 1f)
            for (cover in listOf(sizes.pinned, sizes.recent)) {
                val glimpse = width - PageMargin - cover * 2 - 28.dp
                assertTrue("$width leaves $glimpse", glimpse >= 12.dp && glimpse < cover)
            }
        }
    }

    @Test fun shelfCoversAreLargerThanBefore() {
        for (width in phones) {
            val sizes = libraryArtSizes(width, 1f)
            assertTrue(sizes.pinned > 128.dp)
            assertTrue(sizes.recent > 118.dp)
        }
    }

    @Test fun coversFitTheirRowsAndCards() {
        for (width in listOf(280, 320, 360, 412, 800).map { it.dp }) for (scale in listOf(1f, 1.3f, 1.7f, 2f)) {
            val sizes = libraryArtSizes(width, scale)
            assertTrue(sizes.liked <= 88.dp)
            assertTrue(sizes.wide <= 104.dp)
            assertTrue(sizes.grid <= 78.dp)
            assertTrue(sizes.hero <= 112.dp)
        }
    }

    @Test fun textGetsTheRoomBackOnSmallScreensAndLargeType() {
        val normal = libraryArtSizes(393.dp, 1f)
        for (tight in listOf(libraryArtSizes(320.dp, 1f), libraryArtSizes(393.dp, 1.5f))) {
            assertTrue(tight.reveal < normal.reveal)
            assertTrue(tight.liked < normal.liked)
            assertTrue(tight.wide < normal.wide)
            assertTrue(tight.hero < normal.hero)
        }
        assertEquals(0.dp, libraryArtSizes(300.dp, 1f).reveal)
    }
}
