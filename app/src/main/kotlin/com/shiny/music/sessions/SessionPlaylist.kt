package com.shiny.music.sessions

import com.shiny.music.db.MusicDatabase
import com.shiny.music.db.entities.PlaylistEntity
import com.shiny.music.db.entities.PlaylistSongMap
import com.shiny.music.models.MediaMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDateTime

suspend fun saveSessionAsPlaylist(database: MusicDatabase, name: String, songs: List<MediaMetadata>) = withContext(Dispatchers.IO) {
    val playlist = PlaylistEntity(name = name, bookmarkedAt = LocalDateTime.now(), isEditable = true, isLocal = true)
    database.withTransaction {
        insert(playlist)
        songs.distinctBy { it.id }.forEach { insert(it) }
        songs.forEachIndexed { position, song -> insert(PlaylistSongMap(playlistId = playlist.id, songId = song.id, position = position)) }
    }
}
