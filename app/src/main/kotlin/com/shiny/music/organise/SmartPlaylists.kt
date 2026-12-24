package com.shiny.music.organise

import android.content.Context
import com.shiny.music.constants.LocalSongsHiddenIdsKey
import com.shiny.music.db.MusicDatabase
import com.shiny.music.db.entities.LibrarySongRow
import com.shiny.music.db.entities.PlaylistEntity
import com.shiny.music.db.entities.PlaylistSongMap
import com.shiny.music.db.entities.SMART_PLAYLIST_PREFIX
import com.shiny.music.db.entities.SmartPlaylistEntity
import com.shiny.music.utils.dataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SmartPlaylists @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: MusicDatabase,
) {
    private val refreshing = Mutex()

    suspend fun songs(): List<LibrarySongRow> = withContext(Dispatchers.IO) {
        val hidden = context.dataStore.data.first()[LocalSongsHiddenIdsKey].orEmpty()
        database.organiseDao.librarySongs().filterNot { it.id in hidden }
    }

    suspend fun save(id: String?, name: String, rules: SmartRules): String = withContext(Dispatchers.IO) {
        val playlistId = id ?: (SMART_PLAYLIST_PREFIX + UUID.randomUUID().toString().replace("-", "").take(12))
        database.withTransaction {
            val existing = getPlaylistByIdBlocking(playlistId)?.playlist
            if (existing == null) {
                insert(PlaylistEntity(id = playlistId, name = name, bookmarkedAt = LocalDateTime.now(), isEditable = false, isLocal = true))
            } else {
                update(existing.copy(name = name, lastUpdateTime = LocalDateTime.now()))
            }
            organiseDao.upsert(SmartPlaylistEntity(playlistId, rules.encode()))
        }
        refresh(playlistId)
        playlistId
    }

    suspend fun delete(id: String) = withContext(Dispatchers.IO) {
        database.withTransaction { getPlaylistByIdBlocking(id)?.playlist?.let { delete(it) } }
    }

    suspend fun refresh(id: String) = withContext(Dispatchers.IO) {
        database.organiseDao.smartPlaylist(id)?.let { refresh(listOf(it)) }
        Unit
    }

    suspend fun refreshAll() = withContext(Dispatchers.IO) {
        refresh(database.organiseDao.allSmartPlaylists())
    }

    private suspend fun refresh(playlists: List<SmartPlaylistEntity>) = refreshing.withLock {
        if (playlists.isEmpty()) return@withLock
        val songs = songs()
        val now = now()
        for (playlist in playlists) {
            val rules = SmartRules.decode(playlist.rules) ?: continue
            val wanted = rules.evaluate(songs, now, playlist.playlistId.hashCode()).map { it.id }
            if (database.organiseDao.playlistSongIds(playlist.playlistId) == wanted) continue
            database.withTransaction {
                if (organiseDao.smartPlaylist(playlist.playlistId) == null) return@withTransaction
                val present = wanted.chunked(900).flatMapTo(HashSet()) { organiseDao.existingSongIds(it) }
                clearPlaylist(playlist.playlistId)
                organiseDao.insertMaps(
                    wanted.filter { it in present }.mapIndexed { index, songId ->
                        PlaylistSongMap(playlistId = playlist.playlistId, songId = songId, position = index)
                    },
                )
            }
        }
    }

    companion object {
        fun now(): Long = LocalDateTime.now().toInstant(ZoneOffset.UTC).toEpochMilli()

        fun isSmart(id: String) = id.startsWith(SMART_PLAYLIST_PREFIX)
    }
}
