package com.shiny.music.localmedia

import com.shiny.music.db.entities.SongDetails
import com.shiny.music.localmedia.LocalSongScanner.LocalArtistRecord
import com.shiny.music.localmedia.LocalSongScanner.LocalTrackRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class LocalTagEditsTest {
    private fun track(id: String, artist: String = "Adele", artistId: String = "AR1", album: String? = "25", albumId: String? = "AL1", year: Int? = null) =
        LocalTrackRecord(id, "Title $id", listOf(LocalArtistRecord(artistId, artist)), albumId, album, 200, year, null, 1, "audio/mpeg", null)

    private fun apply(tracks: List<LocalTrackRecord>, vararg details: SongDetails) = LocalTagEdits.apply(
        tracks, details.associateBy { it.songId }, { text -> text.split(",").map(String::trim).filter(String::isNotEmpty) },
        { name, index -> "NEW_$name$index" }, { name, artist -> "NEW_$name/$artist" },
    )

    @Test
    fun `nothing edited changes nothing`() {
        val tracks = listOf(track("a"))
        assertSame(tracks, apply(tracks))
    }

    @Test
    fun `an edited song joins the artist and album already there`() {
        val result = apply(listOf(track("a"), track("b", "unknown", "AR9", null, null)), SongDetails("b", artist = "adele", album = "25", edited = true))[1]
        assertEquals("AR1", result.artists.single().id)
        assertEquals("AL1", result.albumId)
    }

    @Test
    fun `new names get ids of their own`() {
        val result = apply(listOf(track("a")), SongDetails("a", title = "T", artist = "X, Y", album = "Z", edited = true)).single()
        assertEquals("T", result.title)
        assertEquals(listOf("NEW_X0", "NEW_Y1"), result.artists.map { it.id })
        assertEquals("NEW_Z/NEW_X0", result.albumId)
    }

    @Test
    fun `an edited year wins, a looked-up one only fills a gap`() {
        assertEquals(2001, apply(listOf(track("a", year = 1990)), SongDetails("a", year = 2001, edited = true)).single().year)
        assertEquals(1990, apply(listOf(track("a", year = 1990)), SongDetails("a", year = 2001)).single().year)
        assertEquals(2001, apply(listOf(track("a")), SongDetails("a", year = 2001)).single().year)
        assertNull(apply(listOf(track("a", album = null, albumId = null)), SongDetails("a", genre = "Pop")).single().albumId)
    }
}
