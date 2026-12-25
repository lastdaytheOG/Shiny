package com.shiny.music.intelligence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SongIdentityTest {
    private fun same(a: Pair<String, List<String>>, b: Pair<String, List<String>>): Boolean {
        val heard = HeardSongs.of(mapOf("a" to 5L), mapOf("a" to SongIdentity.of(a.first, a.second)))
        return heard.lastHeard("b", SongIdentity.of(b.first, b.second)) != null
    }

    @Test
    fun `other versions of a song are the same song`() {
        val song = "Blinding Lights" to listOf("The Weeknd")
        listOf(
            "Blinding Lights (Official Video)" to listOf("The Weeknd"),
            "The Weeknd - Blinding Lights (Official Audio)" to listOf("The Weeknd"),
            "Blinding Lights (Remix) [feat. ROSALÍA]" to listOf("The Weeknd", "ROSALÍA"),
            "Blinding Lights - Live" to listOf("The Weeknd"),
            "Blinding Lights ft. Someone" to listOf("The Weeknd - Topic"),
        ).forEach { assertEquals(it.toString(), true, same(song, it)) }
        assertEquals(true, same("Kesariya (From \"Brahmastra\")" to listOf("Pritam", "Arijit Singh"), "Kesariya | Full Song" to listOf("Arijit Singh & Amitabh Bhattacharya")))
    }

    @Test
    fun `different songs stay different`() {
        assertEquals(false, same("Hello" to listOf("Adele"), "Hello" to listOf("Lionel Richie")))
        assertEquals(false, same("Runaway (Part 1)" to listOf("X"), "Runaway (Part 2)" to listOf("X")))
        assertEquals(false, same("Interlude - Rain" to listOf("X"), "Interlude - Sun" to listOf("X")))
        assertEquals(false, same("" to listOf("X"), "" to listOf("X")))
    }

    @Test
    fun `hindi vowel signs and bracket-only titles survive`() {
        assertNotEquals(SongIdentity.of("दिल", listOf("A")).title, SongIdentity.of("दाल", listOf("A")).title)
        assertEquals("intro", SongIdentity.of("(Intro)", listOf("A")).title)
    }

    @Test
    fun `the latest listen of any version counts`() {
        val id = SongIdentity.of("Song", listOf("A"))
        val heard = HeardSongs.of(mapOf("a" to 5L, "b" to 9L), mapOf("a" to id, "b" to id))
        assertEquals(9L, heard.lastHeard("a", id))
        assertNotNull(HeardSongs.of(mapOf("a" to 5L), emptyMap()).lastHeard("a", id))
        assertNull(HeardSongs.None.lastHeard("a", id))
    }
}
