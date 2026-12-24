package com.shiny.music.organise

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DuplicatesTest {
    private fun groups(vararg songs: com.shiny.music.db.entities.LibrarySongRow, ignored: Set<String> = emptySet()) =
        Duplicates.find(songs.toList(), ignored).map { group -> group.songs.map { it.id } }

    @Test
    fun `the same song on the phone and online is a duplicate, the better copy first`() {
        assertEquals(
            listOf(listOf("flac", "mp3", "online")),
            groups(
                row("online", "Kill Bill (Official Audio)", "SZA - Topic", duration = 154),
                row("mp3", "Kill Bill", "SZA", local = true, mimeType = "audio/mpeg", duration = 153),
                row("flac", "kill bill", "SZA, Someone", local = true, mimeType = "audio/flac", duration = 153),
            ),
        )
    }

    @Test
    fun `other versions, other artists and other lengths are kept apart`() {
        assertTrue(
            groups(
                row("a", "Hello", "Adele"), row("b", "Hello (Live)", "Adele"), row("c", "Hello (Remix)", "Adele"),
                row("d", "Hello", "Lionel Richie"), row("e", "Hello", "Adele", duration = 240),
            ).isEmpty(),
        )
    }

    @Test
    fun `lengths do not chain into one long group`() {
        assertEquals(listOf(listOf("a", "b")), groups(row("a", "S", duration = 100), row("b", "S", duration = 103), row("c", "S", duration = 106)))
    }

    @Test
    fun `names in other scripts are compared, unnamed artists are not`() {
        assertEquals(listOf(listOf("a", "b")), groups(row("a", "तुम ही हो", "अरिजीत"), row("b", "तुम ही हो", "अरिजीत")))
        assertTrue(groups(row("a", "तुम ही हो", "अरिजीत"), row("b", "तुम हो", "अरिजीत")).isEmpty())
        assertTrue(groups(row("a", "Track 1", null), row("b", "Track 1", "Unknown Artist"), row("c", "Track 1", "Unknown artist")).isEmpty())
    }

    @Test
    fun `an ignored group stays away and played-only songs are not copies`() {
        assertTrue(groups(row("a", "S"), row("b", "S"), ignored = setOf("a|b")).isEmpty())
        assertTrue(groups(row("a", "S"), row("b", "S", inLibrary = false)).isEmpty())
    }
}
