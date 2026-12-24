package com.shiny.music.organise

import com.shiny.music.artwork.AppleMusicCatalogSearch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assume.assumeTrue
import org.junit.Test

class DetailsLiveTest {
    @Test
    fun `a well known song is described by the live catalogue`() = runBlocking {
        assumeTrue(System.getenv("SHINY_ARTWORK_LIVE") == "1")
        val hits = AppleMusicCatalogSearch.songs("Blinding Lights The Weeknd", "us")
        assertNotNull("the catalogue could not be asked", hits)
        val found = DetailsMatch.describe(DetailsMatch.choose(hits!!, "Blinding Lights", listOf("The Weeknd"), "After Hours", 200)!!)
        println(found)
        assertEquals("After Hours", found.album)
        assertNotNull(found.genre)
        assertNotNull(found.year)
        assertNotNull(found.trackNumber)
    }
}
