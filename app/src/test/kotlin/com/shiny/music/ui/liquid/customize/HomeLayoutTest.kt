package com.shiny.music.ui.liquid.customize

import com.shiny.music.home.RecRowKind
import com.shiny.music.extensions.toEnum
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeLayoutTest {
    @Test
    fun discoveryShelvesRememberMovesAcrossStyles() {
        HomeStyle.entries.forEach { style ->
            val initial = HomeLayoutPrefs.defaultOrder(style)
            listOf(HomePart.NewFromArtists, HomePart.DontForget, HomePart.Playlists).forEach { shelf ->
                assertTrue(shelf.shownWith(setOf(HomePart.Picks.name), style))
                assertFalse(shelf.shownWith(setOf(shelf.name), style))
                val moved = HomeLayoutPrefs.movePart(initial, shelf, HomePart.RecentlyPlayed, style)
                assertTrue(moved.indexOf(shelf) < moved.indexOf(HomePart.RecentlyPlayed))
                assertEquals(moved, HomeLayoutPrefs.decodeOrder(HomeLayoutPrefs.encodeOrder(moved), style))
                assertEquals(initial.toSet(), moved.toSet())
                assertEquals(initial.size, moved.size)
                val down = HomeLayoutPrefs.movePart(moved, shelf, HomePart.Hits, style)
                assertTrue(down.indexOf(shelf) > down.indexOf(HomePart.RecentlyPlayed))
            }
        }
    }

    @Test
    fun homePickerContainsOnlySupportedStyles() {
        assertEquals(listOf("Showcase", "Quick Play", "Minimal"), HomeStyle.entries.map { it.title })
        assertEquals(HomeStyle.Hero, "Poster".toEnum(HomeStyle.Hero))
        HomeStyle.entries.forEach { assertEquals(it, it.name.toEnum(HomeStyle.Hero)) }
    }

    @Test
    fun `recommendation rows default on and toggle independently`() {
        val empty = emptySet<String>()
        HomeStyle.entries.forEach { style ->
            RecRowKind.entries.forEach { kind ->
                assertTrue(kind.homePart().shownWith(empty, style))
            }
        }

        val hideBecause = setOf(HomePart.BecauseYouLike.name)
        assertFalse(RecRowKind.BecauseYouLike.homePart().shownWith(hideBecause, HomeStyle.Hero))
        assertTrue(RecRowKind.MoreLike.homePart().shownWith(hideBecause, HomeStyle.Hero))
        assertTrue(RecRowKind.Genre.homePart().shownWith(hideBecause, HomeStyle.Hero))
        assertTrue(RecRowKind.NewReleases.homePart().shownWith(hideBecause, HomeStyle.Hero))
        assertTrue(RecRowKind.NewGenre.homePart().shownWith(hideBecause, HomeStyle.Hero))
    }

    @Test
    fun `turning off Recommendations hides all recommendation sub-options while preserving own state`() {
        val changed = setOf(HomePart.Picks.name, HomePart.MoreLike.name)
        assertFalse(HomePart.Picks.shownWith(changed, HomeStyle.Hero))
        assertFalse(HomePart.BecauseYouLike.shownWith(changed, HomeStyle.Hero))
        assertFalse(HomePart.MoreLike.shownWith(changed, HomeStyle.Hero))
        assertTrue(HomePart.BecauseYouLike.ownShownWith(changed, HomeStyle.Hero))
        assertFalse(HomePart.MoreLike.ownShownWith(changed, HomeStyle.Hero))

        val reopened = changed - HomePart.Picks.name
        assertTrue(HomePart.BecauseYouLike.shownWith(reopened, HomeStyle.Hero))
        assertFalse(HomePart.MoreLike.shownWith(reopened, HomeStyle.Hero))
    }

    @Test
    fun `every RecRowKind maps to its corresponding HomePart`() {
        assertEquals(HomePart.BecauseYouLike, RecRowKind.BecauseYouLike.homePart())
        assertEquals(HomePart.MoreLike, RecRowKind.MoreLike.homePart())
        assertEquals(HomePart.BecauseYouListen, RecRowKind.Genre.homePart())
        assertEquals(HomePart.NewFromArtists, RecRowKind.NewReleases.homePart())
        assertEquals(HomePart.TrySomethingNew, RecRowKind.NewGenre.homePart())
    }

    @Test
    fun `reordering top-level part moves it cleanly and carries children with parent`() {
        val initial = HomeLayoutPrefs.defaultOrder(HomeStyle.Hero)
        val movedDownloads = HomeLayoutPrefs.movePart(initial, HomePart.Downloads, HomePart.Top, HomeStyle.Hero)
        val topOrder = HomeLayoutPrefs.topOrder(movedDownloads, HomeStyle.Hero)
        assertEquals(HomePart.Top, topOrder.first())
        assertEquals(HomePart.Downloads, topOrder[1])

        val movedPicks = HomeLayoutPrefs.movePart(movedDownloads, HomePart.Picks, HomePart.LikedSongs, HomeStyle.Hero)
        val picksIdx = movedPicks.indexOf(HomePart.Picks)
        assertTrue(picksIdx >= 0)
        assertEquals(HomePart.BecauseYouLike, movedPicks[picksIdx + 1])

        val decoded = HomeLayoutPrefs.decodeOrder(HomeLayoutPrefs.encodeOrder(movedPicks) + ",RemovedLegacyPart", HomeStyle.Hero)
        assertEquals(movedPicks, decoded)
    }

    @Test
    fun `reordering child parts stays scoped within parent group`() {
        val initial = HomeLayoutPrefs.defaultOrder(HomeStyle.Hero)
        val reordered = HomeLayoutPrefs.movePart(initial, HomePart.TrySomethingNew, HomePart.BecauseYouLike, HomeStyle.Hero)
        val children = HomeLayoutPrefs.childOrder(reordered, HomePart.Picks, HomeStyle.Hero)
        assertEquals(HomePart.TrySomethingNew, children.first())
        assertEquals(HomePart.Picks, reordered[reordered.indexOf(HomePart.TrySomethingNew) - 1])

        // Moving across different parents is ignored cleanly.
        val crossParent = HomeLayoutPrefs.movePart(reordered, HomePart.TrySomethingNew, HomePart.Downloads, HomeStyle.Hero)
        assertEquals(reordered, crossParent)
    }
}
