package com.shiny.music.ui.liquid.importing

import com.shiny.music.db.entities.ImportBatchRow
import com.shiny.music.importer.FoundHistory
import com.shiny.music.stats.ImportedShare
import com.shiny.music.ui.liquid.stats.importedLine
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.util.Locale

class ImportTextTest {
    private val locale = Locale.getDefault()

    @Before
    fun english() = Locale.setDefault(Locale.US)

    @After
    fun restore() = Locale.setDefault(locale)

    private fun batch(history: Boolean = false, matched: Int = 0, pending: Int = 0, toCheck: Int = 0, missing: Int = 0, listenedMs: Long = 0, estimated: Boolean = false) =
        ImportBatchRow("b", "Spotify", "Spotify", 0, history, estimated, 1_250, matched, pending, toCheck, missing, 0, listenedMs, null, null)

    @Test
    fun `an import says how far it is and what is left`() {
        assertEquals("Finding songs, 1,200 to go", batchLine(batch(matched = 50, pending = 1_200)))
        assertEquals("1,250 of 1,250 songs", batchLine(batch(matched = 1_250)))
        assertEquals("1,240 of 1,250 songs · 7 to check · 3 not found", batchLine(batch(matched = 1_240, toCheck = 7, missing = 3)))
    }

    @Test
    fun `an estimate is always called about`() {
        val hour = 3_600_000L
        assertEquals("Listening history · 300 hours", batchLine(batch(history = true, listenedMs = 300 * hour)))
        assertEquals("Listening history · about 300 hours", batchLine(batch(history = true, listenedMs = 300 * hour, estimated = true)))
        assertEquals("1 play · about 90 min · 2024", historyLine(FoundHistory("k", 1, 90, "2024", true)))
        assertEquals("Includes about 3 hours from Spotify and YouTube Music", importedLine(3 * hour, ImportedShare(emptyMap(), listOf("Spotify", "YouTube Music", "Spotify"), true)))
        assertEquals("Includes 45 min from Spotify", importedLine(45 * 60_000L, ImportedShare(emptyMap(), listOf("Spotify"), false)))
    }

    @Test
    fun `lengths and counts read naturally`() {
        assertEquals("3:05", length(185))
        assertNull(length(0))
        assertEquals("1 song", songs(1))
        assertEquals("119 min", listened(119 * 60_000L))
        assertEquals("2 hours", listened(120 * 60_000L))
    }
}
