package com.shiny.music.ui.liquid

import com.shiny.music.ui.liquid.player.paneOpacity
import com.shiny.music.ui.liquid.player.transportOpacity
import com.shiny.music.ui.liquid.screens.relatedSearch
import com.shiny.music.ui.liquid.screens.SearchPreview
import com.music.innertube.models.ArtistItem
import org.junit.Assert.*
import org.junit.Test

class PremiumMotionTest {
    @Test fun paneAndTransportDoNotBleedThroughEachOther() {
        for (i in -20..120) {
            val p = i / 100f
            assertTrue(paneOpacity(p) in 0f..1f)
            assertTrue(transportOpacity(p) in 0f..1f)
            assertEquals(0f, paneOpacity(p) * transportOpacity(p), .00001f)
        }
    }

    @Test fun panesSettleAndReverseWithoutAJump() {
        assertEquals(1f, paneOpacity(1f), .00001f)
        assertEquals(1f, transportOpacity(0f), .00001f)
        for (i in 100 downTo 1) {
            val p = i / 100f
            assertTrue(paneOpacity(p) - paneOpacity(p - .01f) in 0f..0.023f)
            assertTrue(transportOpacity(p - .01f) - transportOpacity(p) in 0f..0.023f)
        }
    }

    @Test fun searchKeepsOnlyRelatedEdits() {
        assertTrue(relatedSearch("Moon", "moonlight"))
        assertTrue(relatedSearch("moonlight", " Moon "))
        assertFalse(relatedSearch("moon", "sun"))
        assertFalse(relatedSearch("moon", " "))
        assertFalse(relatedSearch("", "moon"))
    }

    @Test fun searchHandoffIsBoundedAndQuerySpecific() {
        val preview = SearchPreview()
        val rows = (0..6).map {
            ArtistItem(it.toString(), "Artist", null, shuffleEndpoint = null, radioEndpoint = null)
        }
        preview.submit("moon", listOf(rows[0]) + rows)
        assertTrue(preview.forQuery("sun").isEmpty())
        preview.clear("sun")
        assertEquals(rows.take(4), preview.forQuery("moon"))
        preview.clear("moon")
        assertTrue(preview.forQuery("moon").isEmpty())
    }
}
