package com.shiny.music.ui.liquid.customize

import com.shiny.music.home.RecRowKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeLayoutTest {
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
}
