package com.shiny.music.sessions

import com.shiny.music.db.entities.ListeningSession
import com.shiny.music.db.entities.ListeningSessionEntry
import com.shiny.music.playback.queues.ListQueue
import com.shiny.music.playback.queues.Queue
import com.shiny.music.playback.queues.QueueBookmark
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExecutorCoroutineDispatcher
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.util.concurrent.Executors

private class FakeStore : SessionStore {
    val sessions = LinkedHashMap<String, ListeningSession>()
    val entries = HashMap<String, List<ListeningSessionEntry>>()
    val songs = HashMap<String, com.shiny.music.db.entities.ListeningSessionSong>()
    var failSaves = 0
    var saves = 0
    var lastSongs = emptyList<com.shiny.music.db.entities.ListeningSessionSong>()
    var positions = 0
    val gates = HashMap<String, CompletableDeferred<Unit>>()

    override suspend fun sessions() = sessions.values.toList()
    override suspend fun active() = sessions.values.firstOrNull { it.active }
    override suspend fun empty() = sessions.values.lastOrNull { !it.active && entries[it.id].isNullOrEmpty() }
    override suspend fun latestExcept(ids: List<String>) =
        sessions.values.filter { it.id !in ids && !entries[it.id].isNullOrEmpty() }.maxByOrNull { it.lastAccessedAt }
    override suspend fun entries(id: String) = entries[id].orEmpty()
    override suspend fun load(id: String): StoredSession? {
        gates[id]?.await()
        return sessions[id]?.let { session ->
            val own = entries[id].orEmpty()
            StoredSession(session, own, own.associate { it.mediaId to songs.getValue(it.mediaId) })
        }
    }
    override suspend fun create(session: ListeningSession, replacing: List<String>) {
        replacing.forEach { sessions.remove(it); entries.remove(it) }
        sessions[session.id] = session
        if (session.active) mark(session.id)
    }
    override suspend fun save(state: ListeningSession, changes: SessionChanges, active: Boolean): Boolean {
        delay(1)
        if (failSaves > 0) {
            failSaves--
            throw IOException("disk full")
        }
        val row = sessions[state.id] ?: return false
        saves++
        val kept = if (changes.emptied) emptyList() else entries[state.id].orEmpty().filter { it.entryId !in changes.removed }
        val changed = changes.changed.associateBy { it.entryId }
        changes.songs.forEach { songs[it.mediaId] = it }
        lastSongs = changes.songs
        entries[state.id] = (kept.map { changed[it.entryId] ?: it } + changes.changed.filter { new -> kept.none { it.entryId == new.entryId } })
            .sortedBy { it.queuePosition }
        sessions[state.id] = state.copy(
            name = row.name, createdAt = row.createdAt, lastAccessedAt = row.lastAccessedAt, pinned = row.pinned, active = row.active, spare = row.spare,
        )
        if (active) mark(state.id)
        return true
    }
    override suspend fun savePosition(id: String, entryId: Long?, positionMs: Long, at: Long) {
        positions++
        sessions.computeIfPresent(id) { _, old -> old.copy(currentEntryId = entryId, positionMs = positionMs, updatedAt = at) }
    }
    override suspend fun activate(id: String, at: Long) {
        mark(id)
        sessions.computeIfPresent(id) { _, old -> old.copy(lastAccessedAt = at) }
    }
    override suspend fun clearActive() = sessions.replaceAll { _, old -> old.copy(active = false) }
    override suspend fun setName(id: String, name: String?) { sessions.computeIfPresent(id) { _, old -> old.copy(name = name) } }
    override suspend fun setPinned(id: String, pinned: Boolean) { sessions.computeIfPresent(id) { _, old -> old.copy(pinned = pinned) } }
    override suspend fun duplicate(from: String, copy: ListeningSession) {
        sessions[copy.id] = copy
        entries[copy.id] = entries.getValue(from).map { it.copy(sessionId = copy.id) }
    }
    override suspend fun close(ids: List<String>, next: String?, at: Long) {
        ids.forEach { sessions.remove(it); entries.remove(it) }
        if (next != null) activate(next, at)
    }
    var failReopen = 0
    override suspend fun reopen(sessions: List<StoredSession>) = sessions.forEach {
        if (failReopen > 0) {
            failReopen--
            throw IOException("busy")
        }
        this.sessions[it.session.id] = it.session.copy(active = false)
        entries[it.session.id] = it.entries
    }
    private fun mark(id: String) = sessions.replaceAll { key, old -> old.copy(active = key == id) }
}

private class FakeHost : SessionHost {
    var queue: SessionQueue? = null
    override var playing = false
    override var away = false
    var together = false
    var failShow = false
    var offlineIds: Set<String>? = null
    var loads = 0
    var onReplacing: (Boolean) -> Unit = {}
    var onReplaced: (Boolean) -> Unit = {}
    var onChanged: () -> Unit = {}
    var loadFails = false
    var startBreaks = false
    var cancelled = 0
    var allowed: (com.shiny.music.models.MediaMetadata) -> Boolean = { true }
    override var loading = false
    override val empty get() = queue == null
    override fun blocked() = if (together) SessionNotice.Together else null
    override fun capture() = PreparedSession(queue!!, emptyList())
    override fun position() = queue!!.index to queue!!.positionMs
    override fun source(): Queue? = null
    override suspend fun offline() = offlineIds
    override suspend fun prepare(queue: SessionQueue) =
        PreparedSession(queue.keeping(allowed), emptyList(), queue.songs.filterNot(allowed).mapTo(HashSet()) { it.id })
    override fun show(session: PreparedSession, source: Queue?, play: Boolean, load: Boolean) {
        require(!session.queue.isEmpty) { "Nothing to restore" }
        if (failShow) {
            failShow = false
            throw IllegalStateException("player broke")
        }
        loads++
        queue = session.queue
        playing = play
    }
    override fun cancelLoad() { cancelled++ }
    override fun start(queue: Queue, title: String?) {
        check(!startBreaks) { "player broke" }
        onReplacing(false)
        val list = queue as ListQueue
        if (!loadFails) {
            this.queue = SessionQueue(list.title.orEmpty().split(",").map { song(it) }, 0, 0)
            playing = true
            onChanged()
        }
        onReplaced(!loadFails)
    }
    override fun play() { playing = true }
    override fun clear() { queue = null; playing = false }
}

class ListeningSessionsTest {
    private lateinit var main: ExecutorCoroutineDispatcher
    private lateinit var scope: CoroutineScope
    private val store = FakeStore()
    private val host = FakeHost()
    private val errors = ArrayList<Throwable>()
    private val heard = ArrayList<SessionNotice>()
    private var clock = 1_000L
    private var ids = 0
    private var limit = 8
    private lateinit var sessions: ListeningSessions

    @Before
    fun start() {
        main = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
        sessions = make()
    }

    private fun make(): ListeningSessions {
        scope = CoroutineScope(SupervisorJob() + main)
        return ListeningSessions(
            scope, CoroutineScope(SupervisorJob() + main), host, store, { limit }, { errors += it }, { ++clock }, { "s${++ids}" }, saveDelayMs = 5L,
        ).also { made ->
            host.onReplacing = made::onQueueReplacing
            host.onReplaced = made::onQueueReplaced
            host.onChanged = { made.changed(queue = true) }
            scope.launch { made.notices.toList(heard) }
        }
    }

    @After
    fun stop() {
        scope.cancel()
        main.close()
    }

    private fun test(block: suspend () -> Unit) = runBlocking { withContext(main) { block() } }

    private fun play(vararg ids: String) = host.start(ListQueue(title = ids.joinToString(","), items = emptyList()), null)

    private fun queued() = host.queue!!.songs.map { it.id }

    private suspend fun settle() = delay(60)

    @Test
    fun `switching away and back returns to the exact spot`() = test {
        host.queue = SessionQueue(songs("a", "b", "a", "c"), 2, 134_000, shuffle = true, order = intArrayOf(3, 2, 0, 1), repeatMode = 2, title = "Midnight Drive")
        host.playing = true
        sessions.start(ListQueue(title = "gym1,gym2", items = emptyList())).join()
        settle()
        val first = store.sessions.values.single { it.title == "Midnight Drive" }.id
        assertEquals(listOf("gym1", "gym2"), queued())
        assertEquals(2, store.sessions.size)

        host.queue = host.queue!!.at(1, 30_000)
        sessions.resume(first).join()
        assertEquals(listOf("a", "b", "a", "c"), queued())
        assertEquals(2, host.queue!!.index)
        assertEquals(134_000, host.queue!!.positionMs)
        assertArrayEquals(intArrayOf(3, 2, 0, 1), host.queue!!.order)
        assertEquals(2, host.queue!!.repeatMode)
        assertTrue(host.playing)

        val second = store.sessions.values.single { it.id != first }
        assertEquals(30_000, second.positionMs)
        assertEquals(first, sessions.active.value)
        assertEquals(listOf(first), store.sessions.values.filter { it.active }.map { it.id })
        assertTrue(errors.isEmpty())
    }

    @Test
    fun `a paused player stays paused when switching`() = test {
        host.queue = SessionQueue(songs("a"), 0, 10)
        sessions.start(ListQueue(title = "b", items = emptyList())).join()
        settle()
        host.playing = false
        sessions.resume("s1").join()
        assertFalse(host.playing)
        sessions.resume("s1", play = true).join()
        assertTrue(host.playing)
    }

    @Test
    fun `opening the list does not touch the player`() = test {
        host.queue = SessionQueue(songs("a"), 0, 10)
        sessions.open().join()
        sessions.open().join()
        assertEquals(0, host.loads)
        assertFalse(host.playing)
        assertEquals(1, store.sessions.size)
    }

    @Test
    fun `only the last of many quick taps wins`() = test {
        host.queue = SessionQueue(songs("a"), 0, 10)
        sessions.start(ListQueue(title = "b", items = emptyList())).join(); settle()
        sessions.start(ListQueue(title = "c", items = emptyList())).join(); settle()
        val loads = host.loads
        val jobs = List(20) { sessions.resume(if (it % 2 == 0) "s1" else "s2") }
        jobs.forEach { it.join() }
        assertEquals(listOf("b"), queued())
        assertEquals("s2", sessions.active.value)
        assertEquals(loads + 1, host.loads)
        assertEquals(listOf("a"), store.load("s1")!!.queue().songs.map { it.id })
        assertEquals(listOf("c"), store.load("s3")!!.queue().songs.map { it.id })
    }

    @Test
    fun `a slow switch never replaces a newer one`() = test {
        host.queue = SessionQueue(songs("a"), 0, 10)
        sessions.start(ListQueue(title = "b", items = emptyList())).join(); settle()
        sessions.start(ListQueue(title = "c", items = emptyList())).join(); settle()
        val gate = CompletableDeferred<Unit>()
        store.gates["s1"] = gate
        val slow = sessions.resume("s1")
        delay(20)
        val newer = sessions.resume("s2")
        gate.complete(Unit)
        slow.join(); newer.join()
        assertEquals(listOf("b"), queued())
        assertEquals("s2", sessions.active.value)
    }

    @Test
    fun `pressing play on something else cancels a switch that is still loading`() = test {
        host.queue = SessionQueue(songs("a"), 0, 10)
        sessions.start(ListQueue(title = "b", items = emptyList())).join(); settle()
        val gate = CompletableDeferred<Unit>()
        store.gates["s1"] = gate
        val slow = sessions.resume("s1")
        delay(20)
        play("new")
        gate.complete(Unit)
        slow.join(); settle()
        assertEquals(listOf("new"), queued())
        assertEquals("s2", sessions.active.value)
        store.gates.clear()
        assertEquals(listOf("a"), store.load("s1")!!.queue().songs.map { it.id })
    }

    @Test
    fun `if saving fails the current music is left alone`() = test {
        host.queue = SessionQueue(songs("a"), 0, 10)
        sessions.start(ListQueue(title = "b", items = emptyList())).join(); settle()
        host.queue = host.queue!!.at(0, 77)
        store.failSaves = 1
        sessions.resume("s1").join()
        assertEquals(listOf("b"), queued())
        assertEquals(77, host.queue!!.positionMs)
        assertTrue(host.playing)
        assertEquals("s2", sessions.active.value)
        assertTrue(SessionNotice.Failed in heard)
        sessions.resume("s1").join()
        assertEquals(listOf("a"), queued())
    }

    @Test
    fun `if the player refuses the new queue the old one comes back`() = test {
        host.queue = SessionQueue(songs("a"), 0, 10)
        sessions.start(ListQueue(title = "b", items = emptyList())).join(); settle()
        host.queue = host.queue!!.at(0, 55)
        host.failShow = true
        sessions.resume("s1").join()
        assertEquals(listOf("b"), queued())
        assertEquals(55, host.queue!!.positionMs)
        assertTrue(host.playing)
        assertEquals("s2", sessions.active.value)
    }

    @Test
    fun `a failed background save is tried again`() = test {
        host.queue = SessionQueue(songs("a"), 0, 10)
        sessions.open().join()
        store.failSaves = 1
        host.queue = SessionQueue(songs("a", "b"), 1, 20)
        sessions.changed(queue = true); settle()
        assertEquals(1, store.entries.getValue("s1").size)
        sessions.changed(queue = false); settle()
        assertEquals(2, store.entries.getValue("s1").size)
        assertEquals(1, errors.size)
    }

    @Test
    fun `moving through a song saves the place without rewriting the queue`() = test {
        host.queue = SessionQueue(List(5_000) { song("x$it") }, 0, 0)
        sessions.open().join()
        val saves = store.saves
        host.queue = host.queue!!.at(4_321, 65_000)
        sessions.changed(queue = false); settle()
        assertEquals(saves, store.saves)
        assertEquals(1, store.positions)
        val back = store.load("s1")!!.queue()
        assertEquals("x4321", back.songs[back.index].id)
        assertEquals(65_000, back.positionMs)
    }

    @Test
    fun `normal play replaces an ordinary session but never a pinned one`() = test {
        host.queue = SessionQueue(songs("a"), 0, 10)
        sessions.open().join()
        play("b"); settle()
        assertEquals(1, store.sessions.size)
        assertEquals(listOf("b"), store.load("s1")!!.queue().songs.map { it.id })

        sessions.pin("s1", true).join()
        host.queue = host.queue!!.at(0, 42)
        play("c"); settle()
        assertEquals(2, store.sessions.size)
        assertEquals(listOf("b"), store.load("s1")!!.queue().songs.map { it.id })
        assertEquals(42, store.sessions.getValue("s1").positionMs)
        assertEquals(listOf("c"), store.load(sessions.active.value!!)!!.queue().songs.map { it.id })
    }

    @Test
    fun `a renamed session is protected too`() = test {
        host.queue = SessionQueue(songs("a"), 0, 10)
        sessions.open().join()
        sessions.rename("s1", "  Workout  ").join()
        assertEquals("Workout", store.sessions.getValue("s1").name)
        play("b"); settle()
        assertEquals(listOf("a"), store.load("s1")!!.queue().songs.map { it.id })
    }

    @Test
    fun `a new empty session waits for the next thing played`() = test {
        host.queue = SessionQueue(songs("a"), 0, 10)
        host.playing = true
        sessions.create().join()
        sessions.create().join()
        assertEquals(2, store.sessions.size)
        assertEquals(listOf("a"), queued())
        assertEquals("s2", sessions.ready.value)
        play("b"); settle()
        assertEquals("s2", sessions.active.value)
        assertNull(sessions.ready.value)
        assertEquals(listOf("a"), store.load("s1")!!.queue().songs.map { it.id })
        assertEquals(listOf("b"), store.load("s2")!!.queue().songs.map { it.id })
        assertEquals(2, store.sessions.size)
    }

    @Test
    fun `a new session that cannot load falls back to the old one`() = test {
        host.queue = SessionQueue(songs("a"), 0, 10)
        host.loadFails = true
        sessions.start(ListQueue(title = "b", items = emptyList())).join(); settle()
        assertEquals("s1", sessions.active.value)
        assertEquals(listOf("s1"), store.sessions.keys.toList())
        assertEquals(listOf("a"), store.load("s1")!!.queue().songs.map { it.id })
    }

    @Test
    fun `a copy is its own session`() = test {
        host.queue = SessionQueue(songs("a", "b"), 1, 500)
        sessions.open().join()
        host.queue = host.queue!!.at(1, 900)
        sessions.duplicate("s1", "Copy").join()
        val copy = store.load("s2")!!
        assertEquals(900, copy.queue().positionMs)
        assertEquals("Copy", copy.session.name)
        host.queue = SessionQueue(songs("a", "b", "c"), 2, 1)
        sessions.changed(queue = true)
        kotlinx.coroutines.withTimeout(2_000L) {
            while (store.load("s1")!!.entries.size != 3) delay(5)
        }
        assertEquals(listOf("a", "b"), store.load("s2")!!.queue().songs.map { it.id })
        assertEquals(3, store.load("s1")!!.entries.size)
    }

    @Test
    fun `closing the playing session moves to the last one without starting it`() = test {
        host.queue = SessionQueue(songs("a"), 0, 10)
        sessions.start(ListQueue(title = "b", items = emptyList())).join(); settle()
        host.queue = host.queue!!.at(0, 66)
        sessions.close("s2").join()
        assertEquals(listOf("a"), queued())
        assertFalse(host.playing)
        assertEquals(setOf("s1"), store.sessions.keys)
        sessions.undoClose().join()
        assertEquals(listOf("b"), queued())
        assertEquals(66, host.queue!!.positionMs)
        assertTrue(host.playing)
        assertEquals("s2", sessions.active.value)
        assertEquals(setOf("s1", "s2"), store.sessions.keys)
    }

    @Test
    fun `closing the only session empties the player and undo brings it back`() = test {
        host.queue = SessionQueue(songs("a", "b"), 1, 10)
        sessions.open().join()
        sessions.close("s1").join()
        assertTrue(host.empty)
        assertNull(sessions.active.value)
        sessions.undoClose().join()
        assertEquals(1, host.queue!!.index)
        assertEquals("s1", sessions.active.value)
    }

    @Test
    fun `a pinned session cannot be closed by accident`() = test {
        host.queue = SessionQueue(songs("a"), 0, 10)
        sessions.start(ListQueue(title = "b", items = emptyList())).join(); settle()
        sessions.pin("s1", true).join()
        sessions.close("s1").join()
        sessions.closeOthers().join()
        assertTrue("s1" in store.sessions)
        assertTrue(SessionNotice.Pinned in heard)
    }

    @Test
    fun `closing the others can be undone`() = test {
        host.queue = SessionQueue(songs("a"), 0, 10)
        sessions.start(ListQueue(title = "b", items = emptyList())).join(); settle()
        sessions.start(ListQueue(title = "c", items = emptyList())).join(); settle()
        sessions.closeOthers().join()
        assertEquals(setOf("s3"), store.sessions.keys)
        assertEquals(2, sessions.closed.value!!.sessions.size)
        sessions.undoClose().join()
        assertEquals(setOf("s1", "s2", "s3"), store.sessions.keys)
        assertEquals(listOf("c"), queued())
    }

    @Test
    fun `the limit refuses new sessions and deletes nothing`() = test {
        limit = 2
        host.queue = SessionQueue(songs("a"), 0, 10)
        sessions.start(ListQueue(title = "b", items = emptyList())).join(); settle()
        sessions.start(ListQueue(title = "c", items = emptyList())).join(); settle()
        sessions.create().join()
        sessions.duplicate("s1", "Copy").join()
        assertEquals(listOf("b"), queued())
        assertEquals(setOf("s1", "s2"), store.sessions.keys)
        assertEquals(3, heard.count { it == SessionNotice.Limit(2) })
    }

    @Test
    fun `plain play over a pinned session stays bounded`() = test {
        limit = 3
        host.queue = SessionQueue(songs("a"), 0, 10)
        sessions.open().join()
        sessions.pin("s1", true).join()
        repeat(12) {
            play("p$it"); settle()
            sessions.resume("s1").join(); settle()
        }
        assertTrue(store.sessions.size <= 4)
        assertEquals(listOf("a"), store.load("s1")!!.queue().songs.map { it.id })
    }

    @Test
    fun `listening together blocks switching`() = test {
        host.queue = SessionQueue(songs("a"), 0, 10)
        sessions.start(ListQueue(title = "b", items = emptyList())).join(); settle()
        host.together = true
        sessions.resume("s1").join()
        sessions.close("s2").join()
        assertEquals(listOf("b"), queued())
        assertTrue(SessionNotice.Together in heard)
    }

    @Test
    fun `a room's queue is never saved over a session`() = test {
        host.queue = SessionQueue(songs("a"), 0, 10)
        sessions.open().join()
        host.away = true
        host.queue = SessionQueue(songs("room"), 0, 10)
        sessions.changed(queue = true); settle()
        assertEquals(listOf("a"), store.load("s1")!!.queue().songs.map { it.id })
        host.away = false
        host.queue = SessionQueue(songs("a", "b"), 0, 10)
        sessions.changed(queue = true); settle()
        assertEquals(2, store.load("s1")!!.entries.size)
    }

    @Test
    fun `offline with nothing saved keeps the music going`() = test {
        host.queue = SessionQueue(songs("a"), 0, 10)
        sessions.start(ListQueue(title = "b", items = emptyList())).join(); settle()
        host.offlineIds = setOf("b")
        sessions.resume("s1").join()
        assertEquals(listOf("b"), queued())
        assertTrue(SessionNotice.NothingOffline in heard)
        host.offlineIds = setOf("a", "b")
        sessions.resume("s1").join()
        assertEquals(listOf("a"), queued())
        assertEquals(1, store.load("s1")!!.entries.size)
    }

    @Test
    fun `an app restart brings the session back paused`() = test {
        host.queue = SessionQueue(songs("a", "b", "c"), 1, 77, shuffle = true, order = intArrayOf(2, 1, 0))
        host.playing = true
        sessions.open().join()
        scope.cancel()
        host.queue = null
        host.playing = false
        val again = make()
        assertTrue(again.restore(null, 0, 0, 0))
        assertFalse(host.playing)
        assertEquals(1, host.queue!!.index)
        assertArrayEquals(intArrayOf(2, 1, 0), host.queue!!.order)
        assertEquals("s1", again.active.value)
    }

    @Test
    fun `a newer saved place wins after a force stop`() = test {
        host.queue = SessionQueue(songs("a", "b", "c"), 1, 77)
        sessions.open().join()
        host.queue = null
        val again = make()
        assertTrue(again.restore(listOf("a", "b", "c"), 2, 5_000, Long.MAX_VALUE))
        assertEquals(2, host.queue!!.index)
        assertEquals(5_000, host.queue!!.positionMs)
    }

    @Test
    fun `a newer plain queue is kept instead of an older session save`() = test {
        host.queue = SessionQueue(songs("a"), 0, 77)
        sessions.open().join()
        host.queue = null
        val again = make()
        assertFalse(again.restore(listOf("z"), 0, 5, Long.MAX_VALUE))
        assertEquals("s1", again.active.value)
        host.queue = SessionQueue(songs("z"), 0, 5)
        again.changed(queue = true); settle()
        assertEquals(listOf("z"), store.load("s1")!!.queue().songs.map { it.id })
    }

    @Test
    fun `music already playing at start is not replaced`() = test {
        host.queue = SessionQueue(songs("a"), 0, 77)
        sessions.open().join()
        host.queue = SessionQueue(songs("other"), 0, 0)
        val again = make()
        assertFalse(again.restore(null, 0, 0, 0))
        assertEquals(listOf("other"), queued())
        assertNull(store.active())
    }

    @Test
    fun `closing the app saves the last place`() = test {
        host.queue = SessionQueue(songs("a", "b"), 0, 1)
        sessions.open().join()
        host.queue = host.queue!!.at(1, 99_000)
        sessions.release(); settle()
        assertEquals(99_000, store.sessions.getValue("s1").positionMs)
        assertNotNull(store.active())
    }

    @Test
    fun `a song removed from storage only drops that song`() = test {
        host.queue = SessionQueue(songs("a", "gone", "c"), 2, 50)
        val saved = stored("s", host.queue!!)
        val back = StoredSession(saved.session, saved.entries, saved.songs - "gone").queue()
        assertEquals(listOf("a", "c"), back.songs.map { it.id })
        assertEquals(1, back.index)
        assertEquals(50, back.positionMs)
    }

    private suspend fun saved(id: String) = store.load(id)!!.queue().songs.map { it.id }

    private suspend fun pinnedAndOther() {
        host.queue = SessionQueue(
            songs("a", "b", "c"), 1, 77, shuffle = true, order = intArrayOf(2, 1, 0), title = "Pinned", bookmark = QueueBookmark("playlist", "PL", "next"),
        )
        host.playing = true
        sessions.open().join()
        sessions.pin("s1", true).join()
        sessions.start(ListQueue(title = "x,y", items = emptyList())).join(); settle()
        sessions.resume("s1").join(); settle()
        assertEquals("s1", sessions.active.value)
    }

    private fun tapASong() {
        sessions.onQueueReplacing(fills = true)
        host.queue = SessionQueue(songs("new"), 0, 0)
        sessions.changed(queue = true)
    }

    @Test
    fun `switching while a tapped song is still loading keeps both sessions`() = test {
        pinnedAndOther()
        tapASong(); settle()
        val tapped = sessions.active.value!!
        sessions.resume("s2").join(); settle()
        assertEquals(listOf("a", "b", "c"), saved("s1"))
        assertEquals(listOf("new"), saved(tapped))
        assertEquals(listOf("x", "y"), queued())
        assertEquals("s2", sessions.active.value)
        sessions.changed(queue = true); settle()
        assertEquals(listOf("x", "y"), saved("s2"))
        assertTrue(errors.isEmpty())
    }

    @Test
    fun `switching while a whole queue is still loading leaves no empty session behind`() = test {
        pinnedAndOther()
        sessions.onQueueReplacing(fills = false); settle()
        host.queue = host.queue!!.at(2, 5_000)
        sessions.resume("s2").join(); settle()
        assertEquals(setOf("s1", "s2"), store.sessions.keys)
        val pinned = store.load("s1")!!.queue()
        assertEquals(listOf("a", "b", "c"), pinned.songs.map { it.id })
        assertEquals(listOf(2, 5_000L, "Pinned"), listOf(pinned.index, pinned.positionMs, pinned.title))
        assertArrayEquals(intArrayOf(2, 1, 0), pinned.order)
    }

    @Test
    fun `going back to the session that is still playing stops the load`() = test {
        pinnedAndOther()
        val loads = host.loads
        sessions.onQueueReplacing(fills = false); settle()
        sessions.resume("s1").join(); settle()
        assertEquals(1, host.cancelled)
        assertEquals(loads, host.loads)
        assertEquals("s1", sessions.active.value)
        assertEquals(setOf("s1", "s2"), store.sessions.keys)
    }

    @Test
    fun `closing the new session while it loads goes back to the pinned one`() = test {
        pinnedAndOther()
        sessions.onQueueReplacing(fills = false); settle()
        sessions.close(sessions.active.value!!).join()
        assertEquals(1, host.cancelled)
        assertEquals("s1", sessions.active.value)
        tapASong()
        sessions.close(sessions.active.value!!).join()
        sessions.onQueueReplaced(loaded = true); settle()
        assertEquals(listOf("a", "b", "c"), saved("s1"))
        assertEquals(setOf("s1", "s2"), store.sessions.keys)
    }

    @Test
    fun `a queue that fails to load leaves the pinned session as it was`() = test {
        pinnedAndOther()
        sessions.onQueueReplacing(fills = false); settle()
        sessions.onQueueReplaced(loaded = false); settle()
        val now = store.load("s1")!!.queue()
        assertEquals("s1", sessions.active.value)
        assertEquals(listOf("Pinned", true, "next"), listOf(now.title, now.shuffle, now.bookmark?.page))
        assertEquals(setOf("s1", "s2"), store.sessions.keys)
    }

    @Test
    fun `a failed second tap never puts the first song into the pinned session`() = test {
        pinnedAndOther()
        tapASong()
        sessions.onQueueReplacing(fills = false)
        sessions.onQueueReplaced(loaded = false); settle()
        assertEquals(listOf("a", "b", "c"), saved("s1"))
        assertEquals(listOf("new"), saved(sessions.active.value!!))
    }

    @Test
    fun `a waiting session still waits when its first queue fails`() = test {
        host.queue = SessionQueue(songs("a"), 0, 10)
        sessions.create().join()
        host.loadFails = true
        play("b"); settle()
        assertEquals("s1", sessions.active.value)
        assertEquals("s2", sessions.ready.value)
        host.loadFails = false
        play("c"); settle()
        assertEquals("s2", sessions.active.value)
        assertEquals(listOf("a"), saved("s1"))
        assertEquals(listOf("c"), saved("s2"))
    }

    @Test
    fun `a pin set while another queue loads still protects after the load fails`() = test {
        host.queue = SessionQueue(songs("a"), 0, 10)
        sessions.create().join()
        sessions.onQueueReplacing(fills = false)
        sessions.pin("s1", true).join()
        sessions.onQueueReplaced(loaded = false); settle()
        sessions.close("s2").join()
        play("b"); settle()
        assertEquals(listOf("a"), saved("s1"))
    }

    @Test
    fun `songs hidden by a setting stay in the session`() = test {
        host.queue = SessionQueue(
            listOf(song("a"), song("b", explicit = true), song("c"), song("d")), 2, 10, shuffle = true, order = intArrayOf(3, 1, 2, 0), sourceSize = 3,
        )
        host.playing = true
        sessions.open().join()
        sessions.start(ListQueue(title = "x,y", items = emptyList())).join(); settle()
        host.allowed = { !it.explicit }
        sessions.resume("s1").join(); settle()
        assertEquals(listOf("a", "c", "d"), queued())
        host.queue = host.queue!!.at(2, 400)
        sessions.changed(queue = false); settle()
        assertEquals("d", store.entries("s1").single { it.entryId == store.sessions.getValue("s1").currentEntryId }.mediaId)
        host.queue = SessionQueue(songs("a", "c", "new", "d"), 1, 20, shuffle = true, order = intArrayOf(3, 1, 0, 2), sourceSize = 2)
        sessions.changed(queue = true); settle()
        sessions.changed(queue = true); settle()
        sessions.resume("s2").join(); settle()
        host.allowed = { true }
        sessions.resume("s1").join()
        assertEquals(listOf("a", "b", "c", "new", "d"), queued())
        assertEquals("c", host.queue!!.let { it.songs[it.index].id })
        assertEquals(listOf("d", "b", "c", "a", "new"), host.queue!!.order!!.map { host.queue!!.songs[it].id })
        assertEquals(3, host.queue!!.sourceSize)
    }

    @Test
    fun `playing something new does not bring hidden songs along`() = test {
        host.queue = SessionQueue(listOf(song("a"), song("b", explicit = true)), 0, 10)
        sessions.start(ListQueue(title = "x,y", items = emptyList())).join(); settle()
        host.allowed = { !it.explicit }
        sessions.resume("s1").join(); settle()
        play("a", "z"); settle()
        assertEquals("s1", sessions.active.value)
        assertEquals(listOf("a", "z"), saved("s1"))
    }

    @Test
    fun `closing skips a session whose songs are all hidden`() = test {
        host.queue = SessionQueue(songs("old"), 0, 10)
        sessions.start(ListQueue(title = "e", items = emptyList())).join(); settle()
        sessions.start(ListQueue(title = "x,y", items = emptyList())).join(); settle()
        host.allowed = { it.id != "e" }
        sessions.close("s3").join()
        assertEquals(listOf("old"), queued())
        assertEquals("s1", sessions.active.value)
        assertNotNull(sessions.closed.value)
        host.allowed = { it.id == "old" }
        sessions.close("s1").join()
        assertTrue(host.empty)
        assertEquals(setOf("s2"), store.sessions.keys)
        sessions.undoClose().join()
        assertEquals(listOf("old"), queued())
    }

    @Test
    fun `a close that the player refuses deletes nothing`() = test {
        host.queue = SessionQueue(songs("a"), 0, 10)
        sessions.start(ListQueue(title = "x,y", items = emptyList())).join(); settle()
        host.failShow = true
        sessions.close("s2").join()
        assertEquals(setOf("s1", "s2"), store.sessions.keys)
        assertEquals(listOf("x", "y"), queued())
        assertEquals("s2", sessions.active.value)
        assertNull(sessions.closed.value)
    }

    @Test
    fun `a failed undo can be tried again and a double tap counts once`() = test {
        host.queue = SessionQueue(songs("a"), 0, 10)
        host.playing = true
        sessions.start(ListQueue(title = "x,y", items = emptyList())).join(); settle()
        sessions.close("s2").join()
        store.failReopen = 1
        sessions.undoClose().join()
        assertNotNull(sessions.closed.value)
        sessions.undoClose()
        sessions.undoClose().join()
        assertNull(sessions.closed.value)
        assertEquals("s2", sessions.active.value)
        assertEquals(listOf("x", "y"), queued())
    }

    @Test
    fun `taking over a shared room starts its own session`() = test {
        pinnedAndOther()
        host.queue = host.queue!!.at(1, 9_000)
        sessions.keepPlace()
        host.away = true
        host.queue = SessionQueue(songs("room1", "room2"), 0, 10)
        sessions.changed(queue = true); settle()
        host.away = false
        sessions.onQueueAdopted(); settle()
        assertEquals(listOf("a", "b", "c"), saved("s1"))
        assertEquals(9_000, store.sessions.getValue("s1").positionMs)
        assertEquals(listOf("room1", "room2"), saved(sessions.active.value!!))
    }

    @Test
    fun `a length learned later is saved`() = test {
        host.queue = SessionQueue(listOf(song("a").copy(duration = -1), song("b")), 0, 10)
        sessions.open().join(); settle()
        host.queue = SessionQueue(listOf(song("a"), song("b")), 0, 10)
        sessions.changed(queue = true); settle()
        assertEquals(200, store.load("s1")!!.queue().songs[0].duration)
        val saves = store.saves
        sessions.changed(queue = true); settle()
        assertEquals(saves + 1, store.saves)
        assertTrue(store.lastSongs.isEmpty())
    }

    @Test
    fun `started is only said once the music is there`() = test {
        host.queue = SessionQueue(songs("a"), 0, 10)
        host.loadFails = true
        sessions.start(ListQueue(title = "b", items = emptyList())).join(); settle()
        assertEquals(listOf<SessionNotice>(SessionNotice.NotStarted), heard)
        host.loadFails = false
        host.startBreaks = true
        sessions.start(ListQueue(title = "b", items = emptyList())).join(); settle()
        assertEquals("s1", sessions.active.value)
        assertEquals(listOf("s1"), store.sessions.keys.toList())
        host.startBreaks = false
        sessions.start(ListQueue(title = "b", items = emptyList())).join(); settle()
        assertEquals(SessionNotice.Started, heard.last())
    }

    @Test
    fun `a start that breaks during another load leaves no empty session`() = test {
        pinnedAndOther()
        sessions.onQueueReplacing(fills = false); settle()
        host.startBreaks = true
        sessions.start(ListQueue(title = "b", items = emptyList())).join(); settle()
        assertEquals("s1", sessions.active.value)
        assertEquals(setOf("s1", "s2"), store.sessions.keys)
        assertEquals(listOf("a", "b", "c"), saved("s1"))
    }

    @Test
    fun `switching with an emptied player does not empty the session`() = test {
        pinnedAndOther()
        host.queue = null
        sessions.resume("s2").join(); settle()
        assertEquals(listOf("a", "b", "c"), saved("s1"))
        assertEquals(listOf("x", "y"), queued())
    }

    @Test
    fun `a restart with hidden songs keeps the newer place and every song`() = test {
        host.queue = SessionQueue(listOf(song("a"), song("b", explicit = true), song("c")), 0, 10)
        sessions.open().join()
        sessions.release(); settle()
        host.queue = null
        host.allowed = { !it.explicit }
        val again = make()
        assertTrue(again.restore(listOf("a", "c"), 1, 5_000, Long.MAX_VALUE))
        assertEquals(listOf("a", "c"), queued())
        assertEquals(5_000, host.queue!!.positionMs)
        again.changed(queue = true); settle()
        assertEquals(listOf("a", "b", "c"), saved("s1"))
    }

    @Test
    fun `a queue already loading at start is not replaced`() = test {
        host.queue = SessionQueue(songs("a"), 0, 77)
        sessions.open().join()
        host.queue = null
        host.loading = true
        assertFalse(make().restore(null, 0, 0, 0))
        assertTrue(host.empty)
        assertEquals(listOf("a"), saved("s1"))
    }
}
