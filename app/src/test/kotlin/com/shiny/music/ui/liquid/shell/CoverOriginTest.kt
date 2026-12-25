package com.shiny.music.ui.liquid.shell

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.Density
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverOriginTest {
    private val tile = Rect(40f, 900f, 440f, 1300f)
    private val host = Rect(0f, 0f, 1080f, 2400f)
    private val cover = Rect(180f, 300f, 900f, 1020f)

    @Test
    fun flightStartsOnTheTileAndEndsOnTheCover() {
        assertEquals(tile, coverFlightFrame(tile, cover, host, 0f))
        assertEquals(cover, coverFlightFrame(tile, cover, host, 1f))
    }

    @Test
    fun coverStillSlidingInDoesNotPullTheFlightSideways() {
        val sliding = cover.translate(1080f, 0f)
        val early = coverFlightFrame(tile, sliding, host, 0.05f)
        assertTrue(early.left < tile.left + 30f)
    }

    @Test
    fun flightLandsOnACoverThatIsNotCentred() {
        val beside = cover.translate(120f, 0f)
        assertEquals(beside, coverFlightFrame(tile, beside, host, 1f))
    }

    @Test
    fun tapIsUsedOnceAndOnlyWhileFresh() {
        var now = 1_000L
        val taps = TappedCovers { now }
        taps.put("cover", tile, RectangleShape)
        assertNotNull(taps.take())
        assertNull(taps.take())
        taps.put("cover", tile, RectangleShape)
        now += TappedCovers.FRESH_MS + 1
        assertNull(taps.take())
    }

    @Test
    fun tapWithoutACoverClearsTheLastOne() {
        val taps = TappedCovers { 0L }
        taps.put("cover", tile, RectangleShape)
        taps.put(null, tile, RectangleShape)
        assertNull(taps.take())
    }

    @Test
    fun onlyPagesWithACoverReceiveFlights() {
        assertTrue(opensCoverPage("album/{albumId}"))
        assertTrue(opensCoverPage("online_playlist/{playlistId}"))
        assertTrue(opensCoverPage("local_playlist/{playlistId}"))
        assertFalse(opensCoverPage("artist/{artistId}/albums"))
        assertFalse(opensCoverPage("home"))
        assertFalse(opensCoverPage(null))
    }

    @Test
    fun cornersComeFromTheShape() {
        val size = Size(400f, 400f)
        assertEquals(24f, RoundedCornerShape(24f).cornerPx(size, Density(1f)), 0f)
        assertEquals(0f, RectangleShape.cornerPx(size, Density(1f)), 0f)
    }
}
