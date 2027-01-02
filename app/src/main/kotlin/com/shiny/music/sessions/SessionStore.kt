package com.shiny.music.sessions

import com.shiny.music.db.daos.SessionDao
import com.shiny.music.db.entities.ListeningSession
import com.shiny.music.db.entities.ListeningSessionEntry

interface SessionStore {
    suspend fun sessions(): List<ListeningSession>
    suspend fun active(): ListeningSession?
    suspend fun empty(): ListeningSession?
    suspend fun latestExcept(ids: List<String>): ListeningSession?
    suspend fun entries(id: String): List<ListeningSessionEntry>
    suspend fun load(id: String): StoredSession?
    suspend fun create(session: ListeningSession, replacing: List<String> = emptyList())
    suspend fun save(state: ListeningSession, changes: SessionChanges, active: Boolean): Boolean
    suspend fun savePosition(id: String, entryId: Long?, positionMs: Long, at: Long)
    suspend fun activate(id: String, at: Long)
    suspend fun clearActive()
    suspend fun setName(id: String, name: String?)
    suspend fun setPinned(id: String, pinned: Boolean)
    suspend fun duplicate(from: String, copy: ListeningSession)
    suspend fun close(ids: List<String>, next: String?, at: Long)
    suspend fun reopen(sessions: List<StoredSession>)
}

class RoomSessionStore(private val source: () -> SessionDao) : SessionStore {
    private val dao get() = source()

    override suspend fun sessions() = dao.sessions()
    override suspend fun active() = dao.active()
    override suspend fun empty() = dao.empty()
    override suspend fun latestExcept(ids: List<String>) = dao.latestExcept(ids)
    override suspend fun entries(id: String) = dao.entries(id)

    override suspend fun load(id: String): StoredSession? {
        val session = dao.session(id) ?: return null
        return StoredSession(session, dao.entries(id), dao.songs(id).associateBy { it.mediaId })
    }

    override suspend fun create(session: ListeningSession, replacing: List<String>) = dao.create(session, replacing)

    override suspend fun save(state: ListeningSession, changes: SessionChanges, active: Boolean) =
        dao.saveQueue(state, changes.removed, changes.emptied, changes.changed, changes.songs, active)

    override suspend fun savePosition(id: String, entryId: Long?, positionMs: Long, at: Long) = dao.setPosition(id, entryId, positionMs, at)
    override suspend fun activate(id: String, at: Long) = dao.activate(id, at)
    override suspend fun clearActive() = dao.clearActive()
    override suspend fun setName(id: String, name: String?) = dao.setName(id, name)
    override suspend fun setPinned(id: String, pinned: Boolean) = dao.setPinned(id, pinned)
    override suspend fun duplicate(from: String, copy: ListeningSession) = dao.duplicate(from, copy)
    override suspend fun close(ids: List<String>, next: String?, at: Long) = dao.close(ids, next, at)

    override suspend fun reopen(sessions: List<StoredSession>) = dao.reopen(
        sessions.map { it.session },
        sessions.flatMap { it.entries },
        sessions.flatMap { it.songs.values }.distinctBy { it.mediaId },
    )
}
