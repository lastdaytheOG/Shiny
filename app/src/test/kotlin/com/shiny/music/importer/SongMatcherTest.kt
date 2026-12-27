package com.shiny.music.importer

import com.music.innertube.models.Album
import com.music.innertube.models.Artist
import com.music.innertube.models.SongItem
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SongMatcherTest {
    private fun song(id: String, title: String, artist: String, seconds: Int?, album: String? = null, type: String? = "MUSIC_VIDEO_TYPE_ATV") =
        SongItem(id, title, artist.split(", ").map { Artist(it, null) }, album?.let { Album(it, "a") }, seconds, type, thumbnail = "")

    private fun wanted(title: String, artist: String, seconds: Int = 0, album: String? = null) = WantedSong(title, artist, album, seconds)

    private fun sure(wanted: WantedSong, vararg songs: SongItem) = (SongMatcher.match(wanted, songs.toList()) as? SongMatch.Sure)?.song?.id

    @Test
    fun `the same recording is taken`() {
        assertEquals("a", sure(wanted("Blinding Lights", "The Weeknd", 200), song("a", "Blinding Lights", "The Weeknd", 201)))
        assertEquals("a", sure(wanted("Beauty And A Beat", "Justin Bieber, Nicki Minaj", 227), song("a", "Beauty And A Beat (feat. Nicki Minaj)", "Justin Bieber", 228)))
        assertEquals("a", sure(wanted("Creep - Remastered 2009", "Radiohead", 238), song("a", "Creep", "Radiohead", 239)))
    }

    @Test
    fun `another version is never taken silently`() {
        val original = wanted("Blinding Lights", "The Weeknd", 200)
        for (title in listOf("Blinding Lights (Live)", "Blinding Lights (Sped Up)", "Blinding Lights (Slowed + Reverb)", "Blinding Lights (Remix)", "Blinding Lights (Instrumental)", "Blinding Lights (Karaoke Version)")) {
            assertEquals(title, null, sure(original, song("x", title, "The Weeknd", 200)))
        }
        assertEquals(null, sure(wanted("Blinding Lights (Live)", "The Weeknd", 220), song("x", "Blinding Lights", "The Weeknd", 220)))
    }

    @Test
    fun `another artist or a cover is never taken silently`() {
        assertEquals(null, sure(wanted("Hurt", "Johnny Cash", 218), song("x", "Hurt", "Nine Inch Nails", 218)))
        assertEquals(null, sure(wanted("Hallelujah", "Jeff Buckley", 413), song("x", "Hallelujah (Jeff Buckley Cover)", "Some Singer", 413)))
        assertEquals(null, sure(wanted("Home", "Edward Sharpe", 306), song("x", "Homecoming", "Edward Sharpe", 306)))
    }

    @Test
    fun `a very different length needs a person to look`() {
        val result = SongMatcher.match(wanted("Intro", "The xx", 128), listOf(song("x", "Intro", "The xx", 420)))
        assertTrue(result is SongMatch.Unsure)
        assertEquals("x", result.options.single().id)
    }

    @Test
    fun `length picks between two edits and unknown length still matches`() {
        val short = song("radio", "One More Time", "Daft Punk", 235)
        val long = song("album", "One More Time", "Daft Punk", 320, "Discovery")
        assertEquals("album", sure(wanted("One More Time", "Daft Punk", 320), short, long))
        assertEquals("radio", sure(wanted("One More Time", "Daft Punk", 234), long, short))
        assertEquals("radio", sure(wanted("One More Time", "Daft Punk"), short, long))
    }

    @Test
    fun `an upload is offered but not taken`() {
        val result = SongMatcher.match(wanted("Rare Song", "Small Band", 180), listOf(song("u", "Rare Song", "Small Band", 180, type = "MUSIC_VIDEO_TYPE_UGC")))
        assertTrue(result is SongMatch.Unsure)
    }

    @Test
    fun `unrelated results are nothing`() {
        assertEquals(SongMatch.None, SongMatcher.match(wanted("Blinding Lights", "The Weeknd", 200), listOf(song("x", "Levitating", "Dua Lipa", 203))))
    }

    @Test
    fun `the finder widens the search only when it has to`() = runBlocking {
        val asked = ArrayList<String>()
        val hit = song("v", "Deep Cut", "Small Band", 180, type = "MUSIC_VIDEO_TYPE_OMV")
        val finder = SongFinder(object : SongSearch {
            override suspend fun songs(query: String) = emptyList<SongItem>().also { asked += "s:$query" }
            override suspend fun videos(query: String) = listOf(hit).also { asked += "v:$query" }
            override suspend fun byIds(ids: List<String>) = emptyList<SongItem>()
        })
        assertEquals("v", (finder.find(wanted("Deep Cut", "Small Band, Guest", 181, "Record")) as SongMatch.Sure).song.id)
        assertEquals(listOf("s:Small Band Deep Cut", "s:Small Band Deep Cut Record", "v:Small Band Deep Cut"), asked)
    }
}
