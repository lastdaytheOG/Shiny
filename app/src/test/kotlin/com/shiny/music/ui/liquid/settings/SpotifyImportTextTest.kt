package com.shiny.music.ui.liquid.settings

import com.shiny.music.spotifyimport.SpotifyImportProgressUi
import com.shiny.music.spotifyimport.SpotifyImportSourceSummaryUi
import com.shiny.music.spotifyimport.SpotifyImportSourceType
import com.shiny.music.spotifyimport.SpotifyImportSourceUi
import org.junit.Assert.assertEquals
import org.junit.Test

class SpotifyImportTextTest {
    private fun source(subtitle: String, count: Int?) =
        SpotifyImportSourceUi("id", "Title", subtitle, null, count, SpotifyImportSourceType.PLAYLIST)

    private fun progress(done: Int, sources: Int) = SpotifyImportProgressUi("Road trip", done, sources)

    @Test
    fun `a source says what it is and how big`() {
        assertEquals("Playlist · 42 songs", sourceSubtitle(source("Playlist", 42)))
        assertEquals("Playlist · 1 song", sourceSubtitle(source("Playlist", 1)))
        assertEquals("Playlist", sourceSubtitle(source("Playlist", null)))
        assertEquals("0 songs", sourceSubtitle(source(" ", 0)))
        assertEquals("", sourceSubtitle(source("", null)))
    }

    @Test
    fun `progress names the source in turn only when there are several`() {
        assertEquals("Reading the playlist", progressLine(progress(done = 0, sources = 1)))
        assertEquals("Reading playlist 1 of 3", progressLine(progress(done = 0, sources = 3)))
        assertEquals("Reading playlist 3 of 3", progressLine(progress(done = 3, sources = 3)))
    }

    @Test
    fun `the summary admits what could not be read`() {
        assertEquals("10 songs", summaryValue(SpotifyImportSourceSummaryUi("A", totalTracks = 10)))
        assertEquals("Couldn't be read", summaryValue(SpotifyImportSourceSummaryUi("C", totalTracks = 0, failed = true)))
    }
}
