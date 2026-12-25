package com.shiny.music.intelligence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpNextOrderTest {
    private fun song(id: String, title: String = "title $id", artist: String = "artist_$id") =
        UpNextSong(id, listOf(artist), SongIdentity.of(title, listOf(artist)))

    private fun songs(vararg ids: String) = ids.map { song(it) }

    private fun heard(vararg at: Pair<UpNextSong, Long>) =
        HeardSongs.of(at.associate { it.first.id to it.second }, at.associate { it.first.id to it.first.identity })

    @Test
    fun keepsYouTubesOrderWhenNothingWasHeard() {
        assertEquals(listOf(0, 1, 2, 3, 4), UpNextOrder.keep(songs("e", "a", "d", "b", "c")))
    }

    @Test
    fun dropsRepeatsAndBlankIds() {
        assertEquals(listOf(0, 1, 4), UpNextOrder.keep(songs("a", "b", "a", "", "c", "b")))
    }

    @Test
    fun dropsWhatTheListenerTurnedDown() {
        val kept = UpNextOrder.keep(songs("a", "b", "c", "d")) { id, artists -> id == "b" || "artist_d" in artists }
        assertEquals(listOf(0, 2), kept)
    }

    @Test
    fun aSongHeardLatelyIsHeldBackInAnyVersion() {
        val page = (0 until 20).map { song("s$it") } + song("other", "Hello (Live)", "Adele")
        val kept = UpNextOrder.keep(page, heard(song("s3") to 1L, song("x", "Hello", "Adele") to 2L))
        assertEquals((0 until 20).filter { it != 3 }, kept)
    }

    @Test
    fun whenTooFewAreLeftTheLongestAgoComeBackFirst() {
        val page = (0 until 12).map { song("s$it") }
        val kept = UpNextOrder.keep(page, heard(*(0 until 6).map { song("s$it") to 100L - it }.toTypedArray()))
        assertEquals(listOf(6, 7, 8, 9, 10, 11, 5, 4, 3, 2), kept)
    }

    @Test
    fun aRejectedSongNeverComesBackToFillTheQueue() {
        val page = songs("a", "b")
        assertEquals(listOf(0), UpNextOrder.keep(page, heard(page[1] to 1L)) { id, _ -> id == "b" })
    }

    @Test
    fun anotherVersionOfAQueuedSongIsLeftOut() {
        val page = listOf(song("v2", "Hello (Official Video)", "Adele"), song("b"), song("b2", "title b (Remix)", "artist_b"))
        val kept = UpNextOrder.keep(page, queued = listOf(song("v1", "Hello", "Adele")))
        assertEquals(listOf(1), kept)
    }

    @Test
    fun aHeavyDayOfListeningStillLeavesAQueue() {
        val page = (0 until 50).map { song("s$it") }
        val kept = UpNextOrder.keep(page, heard(*page.map { it to it.id.drop(1).toLong() }.toTypedArray()))
        assertEquals((0 until 10).toList(), kept)
        assertTrue(UpNextOrder.keep(emptyList()).isEmpty())
        assertFalse(50 in kept)
    }
}
