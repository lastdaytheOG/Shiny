package com.shiny.music.db.daos

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.shiny.music.db.entities.ListeningSession
import com.shiny.music.db.entities.ListeningSessionEntry
import com.shiny.music.db.entities.ListeningSessionMedia
import com.shiny.music.db.entities.ListeningSessionQueueRow
import com.shiny.music.db.entities.ListeningSessionRow
import com.shiny.music.db.entities.ListeningSessionSong
import kotlinx.coroutines.flow.Flow

private const val CHUNK = 400

@Dao
interface SessionDao {
    @Query(
        "SELECT s.*, (SELECT COUNT(*) FROM listening_session_entry c WHERE c.sessionId = s.id) AS songs, " +
            "e.queuePosition AS queuePosition, e.playPosition AS playPosition, m.title AS songTitle, m.artists AS songArtists, " +
            "m.duration AS songDuration, m.thumbnailUrl AS artwork FROM listening_session s " +
            "LEFT JOIN listening_session_entry e ON e.sessionId = s.id AND e.entryId = s.currentEntryId " +
            "LEFT JOIN listening_session_song m ON m.mediaId = e.mediaId " +
            "ORDER BY s.active DESC, s.pinned DESC, s.lastAccessedAt DESC, s.createdAt DESC",
    )
    fun rows(): Flow<List<ListeningSessionRow>>

    @Query("SELECT COUNT(*) FROM listening_session")
    fun countFlow(): Flow<Int>

    @Query("SELECT COUNT(*) FROM listening_session")
    suspend fun count(): Int

    @Query("SELECT * FROM listening_session")
    suspend fun sessions(): List<ListeningSession>

    @Query("SELECT * FROM listening_session WHERE id = :id")
    suspend fun session(id: String): ListeningSession?

    @Query("SELECT * FROM listening_session WHERE active = 1 LIMIT 1")
    suspend fun active(): ListeningSession?

    @Query("SELECT * FROM listening_session_entry WHERE sessionId = :id ORDER BY queuePosition")
    suspend fun entries(id: String): List<ListeningSessionEntry>

    @Query("SELECT * FROM listening_session_song WHERE mediaId IN (SELECT mediaId FROM listening_session_entry WHERE sessionId = :id)")
    suspend fun songs(id: String): List<ListeningSessionSong>

    @Query(
        "SELECT e.entryId AS entryId, m.* FROM listening_session_entry e JOIN listening_session_song m ON m.mediaId = e.mediaId " +
            "WHERE e.sessionId = :id ORDER BY CASE WHEN e.playPosition IS NULL THEN e.queuePosition ELSE e.playPosition END",
    )
    suspend fun queue(id: String): List<ListeningSessionQueueRow>

    @Query("SELECT sessionId, mediaId FROM listening_session_entry")
    suspend fun queueMedia(): List<ListeningSessionMedia>

    @Query(
        "SELECT s.* FROM listening_session s WHERE s.id NOT IN (:except) AND EXISTS " +
            "(SELECT 1 FROM listening_session_entry e WHERE e.sessionId = s.id) ORDER BY s.lastAccessedAt DESC LIMIT 1",
    )
    suspend fun latestExcept(except: List<String>): ListeningSession?

    @Query(
        "SELECT s.* FROM listening_session s WHERE s.active = 0 AND NOT EXISTS " +
            "(SELECT 1 FROM listening_session_entry e WHERE e.sessionId = s.id) ORDER BY s.createdAt DESC LIMIT 1",
    )
    suspend fun empty(): ListeningSession?

    @Insert
    suspend fun insert(session: ListeningSession)

    @Query("SELECT * FROM listening_session_song WHERE mediaId IN (:ids)")
    suspend fun songsById(ids: List<String>): List<ListeningSessionSong>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addMissingSongs(songs: List<ListeningSessionSong>)

    @Upsert
    suspend fun upsertSongs(songs: List<ListeningSessionSong>)

    @Upsert
    suspend fun upsertEntries(entries: List<ListeningSessionEntry>)

    @Query(
        "UPDATE listening_session SET title = :title, currentEntryId = :entryId, positionMs = :positionMs, shuffleEnabled = :shuffle, " +
            "repeatMode = :repeatMode, preShuffled = :preShuffled, sourceSize = :sourceSize, sourceKind = :sourceKind, sourceId = :sourceId, " +
            "sourcePage = :sourcePage, updatedAt = :at WHERE id = :id",
    )
    suspend fun setState(
        id: String,
        title: String?,
        entryId: Long?,
        positionMs: Long,
        shuffle: Boolean,
        repeatMode: Int,
        preShuffled: Boolean,
        sourceSize: Int,
        sourceKind: String?,
        sourceId: String?,
        sourcePage: String?,
        at: Long,
    ): Int

    @Query("UPDATE listening_session SET currentEntryId = :entryId, positionMs = :positionMs, updatedAt = :at WHERE id = :id")
    suspend fun setPosition(id: String, entryId: Long?, positionMs: Long, at: Long)

    @Query("UPDATE listening_session SET name = :name WHERE id = :id")
    suspend fun setName(id: String, name: String?)

    @Query("UPDATE listening_session SET pinned = :pinned WHERE id = :id")
    suspend fun setPinned(id: String, pinned: Boolean)

    @Query("UPDATE listening_session SET active = (id = :id) WHERE active != (id = :id)")
    suspend fun markActive(id: String)

    @Query("UPDATE listening_session SET active = 0 WHERE active = 1")
    suspend fun clearActive()

    @Query("UPDATE listening_session SET lastAccessedAt = :at WHERE id = :id")
    suspend fun touch(id: String, at: Long)

    @Query("DELETE FROM listening_session_entry WHERE sessionId = :id AND entryId IN (:entryIds)")
    suspend fun deleteEntries(id: String, entryIds: List<Long>)

    @Query("DELETE FROM listening_session_entry WHERE sessionId = :id")
    suspend fun deleteAllEntries(id: String)

    @Query("DELETE FROM listening_session WHERE id IN (:ids)")
    suspend fun deleteSessions(ids: List<String>)

    @Query("DELETE FROM listening_session_song WHERE NOT EXISTS (SELECT 1 FROM listening_session_entry e WHERE e.mediaId = listening_session_song.mediaId)")
    suspend fun deleteUnusedSongs()

    @Query(
        "INSERT INTO listening_session_entry (sessionId, entryId, mediaId, queuePosition, playPosition, autoplay) " +
            "SELECT :to, entryId, mediaId, queuePosition, playPosition, autoplay FROM listening_session_entry WHERE sessionId = :from",
    )
    suspend fun copyEntries(from: String, to: String)

    @Transaction
    suspend fun saveQueue(
        state: ListeningSession,
        removed: List<Long>,
        emptied: Boolean,
        changed: List<ListeningSessionEntry>,
        songs: List<ListeningSessionSong>,
        active: Boolean,
    ): Boolean {
        val found = setState(
            state.id, state.title, state.currentEntryId, state.positionMs, state.shuffleEnabled, state.repeatMode, state.preShuffled,
            state.sourceSize, state.sourceKind, state.sourceId, state.sourcePage, state.updatedAt,
        )
        if (found == 0) return false
        if (emptied) deleteAllEntries(state.id) else removed.chunked(CHUNK).forEach { deleteEntries(state.id, it) }
        if (songs.isNotEmpty()) {
            val thin = songs.filter { it.duration <= 0 || it.thumbnailUrl == null }.map { it.mediaId }
            val known = thin.chunked(CHUNK).flatMap { songsById(it) }.associateBy { it.mediaId }
            upsertSongs(songs.map { song -> known[song.mediaId]?.let(song::filledFrom) ?: song })
        }
        if (changed.isNotEmpty()) upsertEntries(changed)
        if (emptied || removed.isNotEmpty()) deleteUnusedSongs()
        if (active) markActive(state.id)
        return true
    }

    @Transaction
    suspend fun activate(id: String, at: Long) {
        markActive(id)
        touch(id, at)
    }

    @Transaction
    suspend fun create(session: ListeningSession, replacing: List<String>) {
        if (replacing.isNotEmpty()) {
            deleteSessions(replacing)
            deleteUnusedSongs()
        }
        insert(session)
        if (session.active) markActive(session.id)
    }

    @Transaction
    suspend fun duplicate(from: String, copy: ListeningSession) {
        insert(copy)
        copyEntries(from, copy.id)
    }

    @Transaction
    suspend fun close(ids: List<String>, next: String?, at: Long) {
        deleteSessions(ids)
        deleteUnusedSongs()
        if (next != null) activate(next, at)
    }

    @Transaction
    suspend fun reopen(sessions: List<ListeningSession>, entries: List<ListeningSessionEntry>, songs: List<ListeningSessionSong>) {
        addMissingSongs(songs)
        sessions.forEach { insert(it.copy(active = false)) }
        upsertEntries(entries)
    }
}
