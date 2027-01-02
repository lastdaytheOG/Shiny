package com.shiny.music.ui.liquid.screens

import androidx.compose.ui.graphics.Color
import com.shiny.music.search.SearchKind
import com.shiny.music.search.SearchShelf
import org.junit.Assert.*
import org.junit.Test

class SearchPresentationTest {
    @Test fun artworkShelvesOnlyForCollections() {
        assertEquals(listOf(SearchShelf.Albums, SearchShelf.Playlists), SearchShelf.entries.filter { it.artworkShelf() })
    }

    @Test fun videosUseWideArtwork() {
        assertEquals(setOf(SearchKind.MusicVideo, SearchKind.Video), SearchKind.entries.filter { it.widePreview() }.toSet())
    }

    @Test fun highlightsAllLiteralOccurrencesWithoutChangingDisplayCase() {
        val source = "A+B / a+b"
        val result = highlightedMatch(source, "a+b", Color.White)
        assertEquals(source, result.text)
        assertEquals(listOf(0, 6), result.spanStyles.map { it.start })
        assertTrue(highlightedMatch(source, " ", Color.White).spanStyles.isEmpty())
    }

    @Test fun removesTimingMarkersFromLocalMatches() {
        val sample = "[00:00.00]first sample\n[03:24.52]<03:24.52>Matching <03:25.12>sample"
        assertEquals("Matching sample", lyricExcerpt(sample, "matching"))
        assertNull(lyricExcerpt(sample, "03:24"))
        assertNull(lyricExcerpt(sample, "missing"))
        assertNull(lyricExcerpt(sample, " "))
    }

    @Test fun keepsMatchVisibleOnLongLines() {
        val line = "prefix ".repeat(50) + "Needle" + " suffix".repeat(50)
        val excerpt = requireNotNull(lyricExcerpt(line, "needle"))
        assertTrue("Needle" in excerpt)
        assertTrue(excerpt.startsWith("…") && excerpt.endsWith("…"))
        assertTrue(excerpt.length <= 80)
    }
}
