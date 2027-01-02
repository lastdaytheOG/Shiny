package com.shiny.music.sessions

import com.shiny.music.models.MediaMetadata
import com.shiny.music.playback.queues.QueueBookmark
import com.shiny.music.playback.queues.YouTubePlaylistQueue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

internal fun song(id: String, explicit: Boolean = false) = MediaMetadata(
    id = id,
    title = "Title $id",
    artists = listOf(MediaMetadata.Artist("artist-$id", "Artist \"$id\""), MediaMetadata.Artist(null, "Guest")),
    duration = 200,
    thumbnailUrl = "https://example.com/$id.jpg",
    album = MediaMetadata.Album("album-$id", "Album $id"),
    explicit = explicit,
    libraryAddToken = "secret-add",
    libraryRemoveToken = "secret-remove",
)

internal fun songs(vararg ids: String) = ids.map { song(it) }

internal fun stored(id: String, queue: SessionQueue): StoredSession {
    val entries = sessionEntries(id, emptyList(), queue)
    return StoredSession(sessionState(id, entries, queue, 1L), entries, queue.songs.associate { it.id to it.toSessionSong() })
}

class SessionQueueTest {
    @Test
    fun `a queue comes back with the same songs place order and modes`() {
        val queue = SessionQueue(
            songs = songs("a", "b", "a", "c", "d"),
            index = 2,
            positionMs = 134_000,
            shuffle = true,
            order = intArrayOf(3, 0, 2, 4, 1),
            repeatMode = 2,
            title = "Midnight Drive",
            preShuffled = true,
            sourceSize = 4,
            autoplay = setOf("d"),
            bookmark = QueueBookmark("playlist", "PL1", "next"),
        )
        val back = stored("s", queue).queue()
        assertEquals(listOf("a", "b", "a", "c", "d"), back.songs.map { it.id })
        assertEquals(2, back.index)
        assertEquals(134_000, back.positionMs)
        assertTrue(back.shuffle)
        assertArrayEquals(intArrayOf(3, 0, 2, 4, 1), back.order)
        assertEquals(2, back.repeatMode)
        assertEquals("Midnight Drive", back.title)
        assertTrue(back.preShuffled)
        assertEquals(4, back.sourceSize)
        assertEquals(setOf("d"), back.autoplay)
        assertEquals(QueueBookmark("playlist", "PL1", "next"), back.bookmark)
    }

    @Test
    fun `the second copy of a song stays the current one`() {
        val entries = sessionEntries("s", emptyList(), SessionQueue(songs("x", "y", "x"), 2, 0))
        assertEquals(3, entries.map { it.entryId }.toSet().size)
        assertEquals(entries[2].entryId, sessionState("s", entries, SessionQueue(songs("x", "y", "x"), 2, 0), 1L).currentEntryId)
    }

    @Test
    fun `song details survive but account tokens are never stored`() {
        val saved = song("a", explicit = true).toSessionSong()
        val back = saved.toMetadata()
        assertEquals(song("a", explicit = true).copy(libraryAddToken = null, libraryRemoveToken = null), back)
        assertTrue("secret" !in saved.toString())
    }

    @Test
    fun `moving one song rewrites only the rows it moved past`() {
        val first = sessionEntries("s", emptyList(), SessionQueue(songs("a", "b", "c", "d", "e"), 0, 0))
        val moved = SessionQueue(songs("a", "c", "b", "d", "e"), 0, 0)
        val next = sessionEntries("s", first, moved)
        val changes = sessionChanges(first, next, moved.songs)
        assertEquals(setOf("b", "c"), changes.changed.map { it.mediaId }.toSet())
        assertTrue(changes.removed.isEmpty())
        assertTrue(changes.songs.isEmpty())
        assertEquals(first.associate { it.mediaId to it.entryId }, next.associate { it.mediaId to it.entryId })
    }

    @Test
    fun `an untouched queue writes nothing`() {
        val queue = SessionQueue(List(5_000) { song("s$it") }, 4_000, 0)
        val first = sessionEntries("s", emptyList(), queue)
        val changes = sessionChanges(first, sessionEntries("s", first, queue), queue.songs)
        assertTrue(changes.changed.isEmpty() && changes.removed.isEmpty() && changes.songs.isEmpty() && !changes.emptied)
    }

    @Test
    fun `adding and removing touch only those songs`() {
        val first = sessionEntries("s", emptyList(), SessionQueue(songs("a", "b", "c"), 0, 0))
        val queue = SessionQueue(songs("a", "b", "new"), 0, 0)
        val next = sessionEntries("s", first, queue)
        val changes = sessionChanges(first, next, queue.songs)
        assertEquals(listOf(first[2].entryId), changes.removed)
        assertEquals(listOf("new"), changes.changed.map { it.mediaId })
        assertEquals(listOf("new"), changes.songs.map { it.mediaId })
        assertTrue(next.last().entryId !in first.map { it.entryId })
    }

    @Test
    fun `a whole new queue clears the old rows at once`() {
        val first = sessionEntries("s", emptyList(), SessionQueue(songs("a", "b"), 0, 0))
        val queue = SessionQueue(songs("c", "d", "d"), 0, 0)
        val changes = sessionChanges(first, sessionEntries("s", first, queue), queue.songs)
        assertTrue(changes.emptied)
        assertEquals(3, changes.changed.size)
        assertEquals(2, changes.songs.size)
    }

    @Test
    fun `a broken shuffle order is not trusted`() {
        val queue = SessionQueue(songs("a", "b", "c"), 0, 0, shuffle = true, order = intArrayOf(2, 1, 0))
        val entries = sessionEntries("s", emptyList(), queue)
        assertArrayEquals(intArrayOf(2, 1, 0), playOrder(entries))
        assertNull(playOrder(entries.map { it.copy(playPosition = 1) }))
        assertNull(playOrder(entries.mapIndexed { i, entry -> if (i == 1) entry.copy(playPosition = null) else entry }))
        assertNull(playOrder(emptyList()))
    }

    @Test
    fun `hiding songs keeps the place and the remaining shuffle order`() {
        val all = listOf(song("a"), song("b", explicit = true), song("c"), song("d", explicit = true), song("e"))
        val queue = SessionQueue(all, 2, 9_000, shuffle = true, order = intArrayOf(4, 1, 2, 3, 0), sourceSize = 3)
        val clean = queue.keeping { !it.explicit }
        assertEquals(listOf("a", "c", "e"), clean.songs.map { it.id })
        assertEquals(1, clean.index)
        assertEquals(9_000, clean.positionMs)
        assertArrayEquals(intArrayOf(2, 1, 0), clean.order)
        assertEquals(2, clean.sourceSize)
    }

    @Test
    fun `hiding the current song moves to the next one in play order`() {
        val all = listOf(song("a"), song("b", explicit = true), song("c"), song("d"))
        val queue = SessionQueue(all, 1, 9_000, shuffle = true, order = intArrayOf(0, 1, 3, 2)).keeping { !it.explicit }
        assertEquals("d", queue.songs[queue.index].id)
        assertEquals(0, queue.positionMs)
    }

    @Test
    fun `a missing current entry falls back to the start`() {
        val saved = stored("s", SessionQueue(songs("a", "b"), 1, 5_000))
        val back = StoredSession(saved.session.copy(currentEntryId = 99), saved.entries, saved.songs).queue()
        assertEquals(0, back.index)
        assertEquals(0, back.positionMs)
    }

    @Test
    fun `stopping a page load keeps the rest of the playlist reachable`() = runBlocking {
        val queue = YouTubePlaylistQueue(playlistId = "PL", initialContinuation = "next")
        val load = CoroutineScope(SupervisorJob()).launch { queue.nextPage() }
        delay(30)
        load.cancelAndJoin()
        assertTrue(queue.hasNextPage())
        assertEquals("next", queue.bookmark?.page)
    }

    @Test
    fun `hidden songs never pile up over many saves`() {
        val all = listOf(song("h", explicit = true), song("a"), song("b"), song("h", explicit = true))
        var entries = sessionEntries("s", emptyList(), SessionQueue(all, 1, 0))
        val hidden = entries.filter { it.mediaId == "h" }.map { it.entryId }.toSet()
        repeat(5) { entries = sessionSave("s", entries, SessionQueue(songs("b", "a"), 0, 0), hidden, emptyList(), 1).entries }
        assertEquals(listOf("h", "b", "h", "a"), entries.map { it.mediaId })
        assertEquals(4, entries.map { it.entryId }.toSet().size)
        assertEquals(listOf(0, 1, 2, 3), entries.map { it.queuePosition })
        val added = sessionSave("s", entries, SessionQueue(listOf(song("b"), song("h", explicit = true)), 0, 0), hidden, emptyList(), 1).entries
        assertEquals(3, added.count { it.mediaId == "h" })
        assertEquals(added, sessionSave("s", added, SessionQueue(listOf(song("b"), song("h", explicit = true)), 0, 0), hidden, emptyList(), 1).entries)
    }
}
