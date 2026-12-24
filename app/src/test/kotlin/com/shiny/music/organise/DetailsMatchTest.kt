package com.shiny.music.organise

import com.shiny.music.artwork.CatalogCandidate
import com.shiny.music.db.entities.SongDetails
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DetailsMatchTest {
    private fun hit(name: String, artist: String = "SZA", album: String = "SOS", ms: Long = 153_000) = CatalogCandidate(
        trackId = 1, trackName = name, artistName = artist, collectionName = album, trackTimeMillis = ms, artworkUrl100 = "https://x/100x100bb.jpg",
        primaryGenreName = "R&B/Soul", releaseDate = "2022-12-09T12:00:00Z", trackNumber = 2, discNumber = 1,
    )

    private fun choose(vararg hits: CatalogCandidate, title: String = "Kill Bill (Official Video)", seconds: Int = 154) =
        DetailsMatch.choose(hits.toList(), title, listOf("SZA"), null, seconds)

    @Test
    fun `the same song is taken and described`() {
        val found = DetailsMatch.describe(choose(hit("Kill Bill"))!!)
        assertEquals("R&B/Soul", found.genre)
        assertEquals(2022, found.year)
        assertEquals(2, found.trackNumber)
        assertEquals("SOS", found.album)
    }

    @Test
    fun `a similar name, another artist or another length is refused`() {
        assertNull(choose(hit("Kill Bill Vol 2")))
        assertNull(choose(hit("Kill Bill", artist = "Someone Else")))
        assertNull(choose(hit("Kill Bill", ms = 300_000)))
    }

    @Test
    fun `track numbers written as part of a total are read`() {
        assertEquals(3, DetailsMatch.leadingNumber("3/12"))
        assertNull(DetailsMatch.leadingNumber("0"))
        assertNull(DetailsMatch.leadingNumber(null))
    }

    @Test
    fun `an untouched name keeps following the file and a cleared one goes back to it`() {
        val shown = TagForm(title = "Song", artist = "A", album = "Old", year = "1999")
        val saved = shown.copy(album = "New", genre = " Pop ", year = "").toDetails("id", shown, null, 5)
        assertEquals(SongDetails("id", album = "New", genre = "Pop", edited = true, checkedAt = 5), saved)
        val second = shown.copy(album = "New")
        assertEquals("New", second.copy(title = "T").toDetails("id", second, saved, 6).album)
        assertNull(second.copy(album = "").toDetails("id", second, saved, 6).album)
        assertTrue(saved.edited)
    }
}
