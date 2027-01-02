package com.shiny.music.sessions

import androidx.media3.common.MediaItem
import com.shiny.music.db.entities.ListeningSession
import com.shiny.music.db.entities.ListeningSessionEntry
import com.shiny.music.models.MediaMetadata
import com.shiny.music.playback.queues.Queue
import com.shiny.music.playback.queues.QueueBookmark
import com.shiny.music.playback.queues.reopen
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.UUID

const val DEFAULT_SESSION_LIMIT = 8
const val SESSION_UNDO_MS = 6_000L

class PreparedSession(val queue: SessionQueue, val items: List<MediaItem>, val hidden: Set<String> = emptySet())

interface SessionHost {
    val empty: Boolean
    val playing: Boolean
    val away: Boolean
    val loading: Boolean
    fun blocked(): SessionNotice?
    fun capture(): PreparedSession
    fun position(): Pair<Int, Long>
    fun source(): Queue?
    suspend fun offline(): Set<String>?
    suspend fun prepare(queue: SessionQueue): PreparedSession
    fun show(session: PreparedSession, source: Queue?, play: Boolean, load: Boolean = true)
    fun start(queue: Queue, title: String?)
    fun cancelLoad()
    fun play()
    fun clear()
}

sealed interface SessionNotice {
    data class Limit(val limit: Int) : SessionNotice
    data object Together : SessionNotice
    data object NothingOffline : SessionNotice
    data object Gone : SessionNotice
    data object Failed : SessionNotice
    data object NotStarted : SessionNotice
    data object Pinned : SessionNotice
    data object Ready : SessionNotice
    data object Started : SessionNotice
}

class ClosedSessions(val sessions: List<StoredSession>, val active: String?, val playing: Boolean)

class ListeningSessions(
    private val scope: CoroutineScope,
    private val lastWrites: CoroutineScope,
    private val host: SessionHost,
    private val store: SessionStore,
    private val limit: suspend () -> Int,
    private val report: (Throwable) -> Unit = {},
    private val now: () -> Long = System::currentTimeMillis,
    private val newId: () -> String = { UUID.randomUUID().toString() },
    private val saveDelayMs: Long = 800L,
    private val positionEveryMs: Long = 30_000L,
    private val lock: Mutex = Mutex(),
) {
    private class Move(val from: String?, var fromKept: Boolean, val created: Boolean, val asked: Boolean = false, var filled: Boolean = false)
    private class SessionGone : IllegalStateException("The session is no longer saved")

    private var ticket = 0
    private var entries: List<ListeningSessionEntry> = emptyList()
    private var entriesOf: String? = null
    private var details: List<MediaMetadata> = emptyList()
    private val hidden = HashMap<String, Set<Long>>()
    private var kept = false
    private var readyKept = false
    private var queueChanged = false
    private var starting = false
    private var move: Move? = null
    private var saveJob: Job? = null
    private var tickJob: Job? = null
    private var undoJob: Job? = null
    private var undoing: Job? = null
    private val sources = HashMap<String, Queue>()

    private val _active = MutableStateFlow<String?>(null)
    val active = _active.asStateFlow()
    private val _ready = MutableStateFlow<String?>(null)
    val ready = _ready.asStateFlow()
    private val _closed = MutableStateFlow<ClosedSessions?>(null)
    val closed = _closed.asStateFlow()
    private val _notices = MutableSharedFlow<SessionNotice>(extraBufferCapacity = 8)
    val notices = _notices.asSharedFlow()

    fun open(): Job = run { track() }

    fun changed(queue: Boolean) {
        if (_active.value == null) return
        if (queue) queueChanged = true
        if (move?.filled == false) return
        saveJob?.cancel()
        saveJob = scope.launch {
            delay(saveDelayMs)
            withContext(NonCancellable) { lock.withLock { flush() } }
        }
    }

    fun resume(id: String, play: Boolean? = null): Job = request { mine -> switch(id, play, mine) }

    fun start(queue: Queue, title: String? = null): Job = request { mine ->
        if (refused()) return@request
        keep()
        if (full()) return@request
        if (mine != ticket) return@request
        val id = newId()
        val at = now()
        store.create(ListeningSession(id, title = title, createdAt = at, updatedAt = at, lastAccessedAt = at, active = true))
        if (mine != ticket || host.blocked() != null) {
            withContext(NonCancellable) { store.close(listOf(id), _active.value, at) }
            return@request
        }
        val pending = move?.takeUnless { it.filled }
        val unused = _active.value.takeIf { pending?.created == true }
        val from = owner()
        val last = if (from == null || host.empty) null else host.capture().queue
        remember(from, last?.bookmark)
        move = Move(from, if (pending != null) pending.fromKept else kept, created = true, asked = true)
        enter(id, keep = false)
        starting = true
        try {
            host.start(queue, title)
        } catch (error: Exception) {
            move?.let { ended ->
                val abandoned = fallBack(ended)
                withContext(NonCancellable) {
                    attempt { forgetMove(ended, abandoned) }
                    if (unused != null) attempt { store.close(listOf(unused), null, now()) }
                }
            }
            throw error
        } finally {
            starting = false
        }
        withContext(NonCancellable) {
            if (from != null && last != null) attempt { write(from, last, active = false) }
            if (unused != null) attempt { store.close(listOf(unused), null, now()) }
        }
    }

    fun create(): Job = run {
        if (refused()) return@run
        track()
        val waiting = store.empty()
        val id = if (waiting != null) {
            waiting.id
        } else {
            if (full()) return@run
            val at = now()
            newId().also { store.create(ListeningSession(it, createdAt = at, updatedAt = at, lastAccessedAt = at)) }
        }
        readyKept = waiting?.kept == true
        _ready.value = id
        say(SessionNotice.Ready)
    }

    fun duplicate(id: String, name: String): Job = run {
        track()
        if (full()) return@run
        if (id == owner()) keep()
        val original = store.load(id)?.session ?: return@run say(SessionNotice.Gone)
        val at = now()
        store.duplicate(id, original.copy(id = newId(), name = name, createdAt = at, updatedAt = at, lastAccessedAt = at, pinned = false, active = false, spare = false))
    }

    fun rename(id: String, name: String): Job = run {
        val clean = name.trim().take(60).ifEmpty { null }
        store.setName(id, clean)
        refreshKept(id)
    }

    fun pin(id: String, pinned: Boolean): Job = run {
        store.setPinned(id, pinned)
        refreshKept(id)
    }

    fun close(id: String): Job = run {
        val closing = store.sessions().firstOrNull { it.id == id } ?: return@run
        if (closing.pinned) return@run say(SessionNotice.Pinned)
        if (id != _active.value) {
            val saved = store.load(id) ?: return@run
            store.close(listOf(id), null, now())
            if (_ready.value == id) _ready.value = null
            drop(id)
            offerUndo(ClosedSessions(listOf(saved), null, false))
            return@run
        }
        if (refused()) return@run
        val pending = move?.takeUnless { it.filled }
        if (pending != null) {
            host.cancelLoad()
            fallBack(pending)
            if (_ready.value == id) _ready.value = null
            withContext(NonCancellable) { store.close(listOf(id), pending.from, now()) }
            return@run
        }
        val asked = ticket
        if (!host.empty) write(id, host.capture().queue, active = true)
        val saved = store.load(id) ?: return@run
        var next: StoredSession? = null
        var prepared: PreparedSession? = null
        val passed = arrayListOf(id)
        while (prepared == null) {
            val found = store.latestExcept(passed) ?: break
            passed += found.id
            val other = store.load(found.id) ?: continue
            val shown = host.prepare(withContext(Dispatchers.Default) { other.queue() })
            if (shown.queue.isEmpty) continue
            next = other
            prepared = shown
        }
        if (asked != ticket) return@run
        val playing = host.playing
        val last = if (host.empty) null else host.capture()
        val lastSource = host.source()
        ticket++
        move = null
        try {
            if (next != null && prepared != null) {
                host.show(prepared, sourceOf(next), play = false)
                enter(next, prepared)
            } else {
                _active.value = null
                host.clear()
            }
        } catch (error: Exception) {
            report(error)
            _active.value = id
            if (last != null) putBack(last, lastSource, playing)
            return@run say(SessionNotice.Failed)
        }
        withContext(NonCancellable) { store.close(listOf(id), next?.session?.id, now()) }
        drop(id)
        offerUndo(ClosedSessions(listOf(saved), id, playing))
    }

    fun closeOthers(): Job = run {
        val others = store.sessions().filter { it.id != _active.value && !it.pinned }.mapNotNull { store.load(it.id) }
        if (others.isEmpty()) return@run
        store.close(others.map { it.session.id }, null, now())
        others.forEach { drop(it.session.id) }
        if (others.any { it.session.id == _ready.value }) _ready.value = null
        offerUndo(ClosedSessions(others, null, false))
    }

    fun undoClose(): Job {
        undoing?.takeIf { it.isActive }?.let { return it }
        undoJob?.cancel()
        val mine = ++ticket
        return run {
            val back = _closed.value ?: return@run
            try {
                store.reopen(back.sessions)
            } catch (error: Exception) {
                offerUndo(back)
                throw error
            }
            _closed.value = null
            back.active?.let { switch(it, back.playing, mine) }
        }.also { undoing = it }
    }

    fun forgetClosed() {
        undoJob?.cancel()
        _closed.value = null
    }

    suspend fun load(id: String): StoredSession? {
        if (id == _active.value) lock.withLock { flush() }
        return store.load(id)
    }

    fun keepPlace() {
        val id = owner() ?: return
        if (host.empty) return
        val queue = host.capture().queue
        later { write(id, queue, active = id == _active.value) }
    }

    fun onQueueReplacing(fills: Boolean) {
        if (!starting) ticket++
        move?.let { pending ->
            if (fills) pending.filled = true
            return
        }
        if (host.away) return
        val from = _active.value
        val to = _ready.value
        if (to == null && (from == null || !kept)) {
            if (fills) hidden.remove(from)
            return
        }
        val leaving = if (host.empty) null else host.capture().queue
        val owner = from ?: leaving?.let { newId() }
        val next = to ?: newId()
        remember(owner, leaving?.bookmark)
        move = Move(owner, fromKept = from != null && kept, created = to == null, filled = fills)
        _ready.value = null
        enter(next, keep = to != null && readyKept)
        scope.launch {
            withContext(NonCancellable) {
                lock.withLock {
                    if (owner != null && leaving != null) {
                        if (from == null) attempt { adopt(owner, leaving.title, active = false) }
                        attempt { write(owner, leaving, active = false) }
                    }
                    attempt {
                        val at = now()
                        if (to == null) store.create(spare(next, null, at, active = true), replaceable()) else store.activate(next, at)
                    }
                }
            }
        }
    }

    fun onQueueReplaced(loaded: Boolean) {
        val ended = move
        if (ended == null) {
            if (loaded) hidden.remove(_active.value)
            return
        }
        if (loaded || ended.filled) {
            move = null
            if (ended.asked) say(SessionNotice.Started)
        } else {
            val abandoned = fallBack(ended)
            if (ended.asked) say(SessionNotice.NotStarted)
            later { forgetMove(ended, abandoned) }
        }
        changed(queue = true)
    }

    fun onQueueAdopted() {
        if (_active.value == null) return
        val id = newId()
        move = null
        enter(id, keep = false)
        later { store.create(spare(id, null, now(), active = true), replaceable()) }
        changed(queue = true)
    }

    suspend fun restore(lastIds: List<String>?, lastIndex: Int, lastPositionMs: Long, lastSavedAt: Long): Boolean = lock.withLock {
        val stored = store.active()?.let { store.load(it.id) } ?: return false
        val session = stored.session
        if (stored.entries.isEmpty() || !host.empty || host.loading) {
            store.clearActive()
            return false
        }
        var prepared = host.prepare(withContext(Dispatchers.Default) { stored.queue() })
        if (!host.empty || host.loading) {
            store.clearActive()
            return false
        }
        if (lastIds != null && lastSavedAt > maxOf(session.updatedAt, session.lastAccessedAt)) {
            val shown = prepared.queue.songs
            if (lastIds.size == shown.size && shown.indices.all { shown[it].id == lastIds[it] }) {
                prepared = PreparedSession(prepared.queue.at(lastIndex, lastPositionMs), prepared.items, prepared.hidden)
            } else if (!session.kept) {
                enter(session.id, keep = false)
                entries = stored.entries
                entriesOf = session.id
                details = emptyList()
                queueChanged = true
                return false
            }
        }
        if (prepared.queue.isEmpty) {
            store.clearActive()
            return false
        }
        host.show(prepared, sourceOf(stored), play = false, load = false)
        enter(stored, prepared)
        true
    }

    suspend fun detach() = lock.withLock { store.clearActive() }

    fun release() {
        val unused = _active.value.takeIf { move?.let { it.created && !it.filled } == true }
        val id = owner()
        val last = if (id != null && !host.away && !host.empty) host.capture().queue else null
        scope.cancel()
        if (unused == null && last == null) return
        lastWrites.launch {
            lock.withLock {
                if (unused != null) attempt { store.close(listOf(unused), null, now()) }
                if (id != null && last != null) attempt { write(id, last, active = true) }
            }
        }
    }

    private suspend fun switch(id: String, play: Boolean?, mine: Int) {
        val pending = move?.takeUnless { it.filled }
        if (id == _active.value) {
            if (play == true && pending == null) host.play()
            return
        }
        if (refused()) return
        if (pending != null && id == pending.from) {
            host.cancelLoad()
            val abandoned = fallBack(pending)
            withContext(NonCancellable) { attempt { forgetMove(pending, abandoned) } }
            if (play == true) host.play()
            return
        }
        val target = store.load(id) ?: return say(SessionNotice.Gone)
        if (target.entries.isEmpty()) {
            readyKept = target.session.kept
            _ready.value = id
            return say(SessionNotice.Ready)
        }
        val wanted = withContext(Dispatchers.Default) { target.queue() }
        val offline = host.offline()
        if (offline != null && host.playing && wanted.songs.none { it.id in offline }) return say(SessionNotice.NothingOffline)
        val prepared = host.prepare(wanted)
        if (prepared.queue.isEmpty) return say(SessionNotice.Failed)
        if (mine != ticket) return
        keep()
        if (mine != ticket || host.blocked() != null) return

        val ended = move
        val unused = _active.value.takeIf { ended != null && ended.created && !ended.filled }
        val from = owner()
        val last = if (host.empty) null else host.capture()
        val lastSource = host.source()
        val playing = host.playing
        try {
            host.show(prepared, sourceOf(target), play ?: playing)
        } catch (error: Exception) {
            report(error)
            if (last != null) putBack(last, lastSource, playing)
            if (ended != null && !ended.filled) {
                val abandoned = fallBack(ended)
                withContext(NonCancellable) { attempt { forgetMove(ended, abandoned) } }
            }
            move = null
            return say(SessionNotice.Failed)
        }
        move = null
        remember(from, last?.queue?.bookmark, lastSource)
        sources.remove(id)
        enter(target, prepared)
        _ready.value = null
        withContext(NonCancellable) {
            if (from != null && last != null) attempt { write(from, last.queue, active = false) }
            if (unused != null) attempt { store.close(listOf(unused), null, now()) }
            attempt { store.activate(id, now()) }
        }
        if (_active.value == id) cache(target, prepared)
    }

    private fun owner(): String? = move.let { if (it != null && !it.filled) it.from else _active.value }

    private suspend fun keep() {
        val pending = move?.filled == false
        val id = (if (pending) owner() else track()) ?: return
        if (host.empty) return
        try {
            write(id, host.capture().queue, active = !pending)
        } catch (_: SessionGone) {
            if (_active.value != id) return
            _active.value = null
            track()
        }
    }

    private suspend fun track(): String? {
        _active.value?.let { return it }
        if (host.empty || host.away) return null
        val id = newId()
        adopt(id, host.capture().queue.title, active = true)
        _active.value?.let { taken ->
            store.close(listOf(id), taken, now())
            return taken
        }
        enter(id, keep = false)
        queueChanged = true
        flush()
        return id
    }

    private suspend fun adopt(id: String, title: String?, active: Boolean): String {
        store.create(spare(id, title, now(), active), replaceable())
        return id
    }

    private fun spare(id: String, title: String?, at: Long, active: Boolean) =
        ListeningSession(id, title = title, createdAt = at, updatedAt = at, lastAccessedAt = at, active = active, spare = true)

    private suspend fun replaceable(): List<String> {
        val all = store.sessions()
        if (all.size < limit()) return emptyList()
        return listOfNotNull(all.filter { it.spare && !it.kept && it.id != _active.value && it.id != owner() }.minByOrNull { it.lastAccessedAt }?.id)
    }

    private suspend fun write(id: String, queue: SessionQueue, active: Boolean) {
        val cached = entriesOf == id
        val before = if (cached) entries else store.entries(id)
        val known = if (cached) details else emptyList()
        val unseen = hidden[id].orEmpty()
        val at = now()
        val save = withContext(Dispatchers.Default) { sessionSave(id, before, queue, unseen, known, at) }
        if (!store.save(save.state, save.changes, active)) throw SessionGone()
        entries = save.entries
        entriesOf = id
        details = queue.songs
    }

    private suspend fun flush() {
        val id = _active.value ?: return
        if (host.away || move?.filled == false) return
        if (host.empty) {
            _active.value = null
            attempt { store.clearActive() }
            return
        }
        val whole = queueChanged
        try {
            val queue = if (whole || entriesOf != id) host.capture().queue else null
            if (queue != null) {
                queueChanged = false
                write(id, queue, active = true)
            } else {
                val (index, position) = host.position()
                val unseen = hidden[id].orEmpty()
                val shown = if (unseen.isEmpty()) entries else entries.filter { it.entryId !in unseen }
                store.savePosition(id, shown.getOrNull(index)?.entryId, position, now())
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: SessionGone) {
            if (_active.value == id) _active.value = null
        } catch (error: Exception) {
            queueChanged = queueChanged || whole
            report(error)
        }
    }

    private fun enter(stored: StoredSession, shown: PreparedSession) {
        enter(stored.session.id, stored.session.kept)
        if (shown.hidden.isNotEmpty()) {
            hidden[stored.session.id] = stored.entries.filter { it.mediaId in shown.hidden }.mapTo(HashSet()) { it.entryId }
        }
        cache(stored, shown)
    }

    private fun cache(stored: StoredSession, shown: PreparedSession) {
        entries = stored.entries
        entriesOf = stored.session.id
        details = shown.queue.songs
    }

    private fun enter(id: String, keep: Boolean) {
        _active.value = id
        kept = keep
        queueChanged = false
        hidden.remove(id)
        saveJob?.cancel()
        if (tickJob == null) {
            tickJob = scope.launch {
                while (true) {
                    delay(positionEveryMs)
                    if (_active.value != null && host.playing) changed(queue = false)
                }
            }
        }
    }

    private fun fallBack(ended: Move): String? {
        val abandoned = _active.value
        move = null
        if (!ended.created && _ready.value == null) {
            readyKept = kept
            _ready.value = abandoned
        }
        _active.value = ended.from
        kept = ended.fromKept
        queueChanged = true
        return abandoned
    }

    private suspend fun forgetMove(ended: Move, abandoned: String?) {
        if (ended.created && abandoned != null) store.close(listOf(abandoned), ended.from, now())
        else if (ended.from != null) store.activate(ended.from, now())
        else store.clearActive()
    }

    private fun putBack(last: PreparedSession, source: Queue?, playing: Boolean) {
        runCatching { host.show(last, source ?: last.queue.bookmark?.reopen(last.queue.title), playing) }.onFailure(report)
    }

    private fun drop(id: String) {
        sources.remove(id)
        hidden.remove(id)
    }

    private fun remember(id: String?, place: QueueBookmark?, source: Queue? = host.source()) {
        if (id == null) return
        if (source != null && source.hasNextPage() && source.bookmark == place) sources[id] = source else sources.remove(id)
    }

    private fun sourceOf(stored: StoredSession): Queue? =
        sources[stored.session.id] ?: stored.bookmark?.reopen(stored.session.title)

    private suspend fun refreshKept(id: String) {
        val session = store.sessions().firstOrNull { it.id == id } ?: return
        if (id == _active.value) kept = session.kept
        move?.takeIf { it.from == id }?.fromKept = session.kept
        if (id == _ready.value) readyKept = session.kept
    }

    private fun refused(): Boolean = host.blocked()?.also(::say) != null

    private suspend fun full(): Boolean {
        val most = limit()
        if (store.sessions().size < most) return false
        say(SessionNotice.Limit(most))
        return true
    }

    private fun offerUndo(closed: ClosedSessions) {
        undoJob?.cancel()
        _closed.value = closed
        undoJob = scope.launch {
            delay(SESSION_UNDO_MS)
            if (_closed.value === closed) _closed.value = null
        }
    }

    private fun say(notice: SessionNotice) {
        _notices.tryEmit(notice)
    }

    private suspend fun attempt(times: Int = 3, block: suspend () -> Unit) {
        for (left in times - 1 downTo 0) {
            try {
                return block()
            } catch (error: CancellationException) {
                throw error
            } catch (_: SessionGone) {
                return
            } catch (error: Exception) {
                if (left == 0) return report(error)
                delay(250)
            }
        }
    }

    private fun later(block: suspend () -> Unit) {
        scope.launch { withContext(NonCancellable) { lock.withLock { attempt(block = block) } } }
    }

    private fun request(block: suspend (Int) -> Unit): Job {
        val mine = ++ticket
        return run { if (mine == ticket) block(mine) }
    }

    private fun run(block: suspend () -> Unit): Job = scope.launch {
        lock.withLock {
            try {
                block()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                report(error)
                say(SessionNotice.Failed)
            }
        }
    }
}
