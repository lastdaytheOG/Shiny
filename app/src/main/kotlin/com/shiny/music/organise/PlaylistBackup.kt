package com.shiny.music.organise

import com.shiny.music.db.MusicDatabase
import com.shiny.music.db.entities.AlbumEntity
import com.shiny.music.db.entities.ArtistEntity
import com.shiny.music.db.entities.PlaylistEntity
import com.shiny.music.db.entities.PlaylistFolder
import com.shiny.music.db.entities.PlaylistFolderItem
import com.shiny.music.db.entities.PlaylistSongMap
import com.shiny.music.db.entities.SmartPlaylistEntity
import com.shiny.music.db.entities.Song
import com.shiny.music.db.entities.SongAlbumMap
import com.shiny.music.db.entities.SongArtistMap
import com.shiny.music.db.entities.SongEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.IOException
import java.time.LocalDateTime
import java.util.UUID
import javax.inject.Inject
import kotlin.math.abs

@Serializable
data class BackupArtist(val id: String, val name: String)

@Serializable
data class BackupSong(
    val id: String,
    val title: String,
    val artists: List<BackupArtist> = emptyList(),
    val album: String? = null,
    val albumId: String? = null,
    val seconds: Int = -1,
    val cover: String? = null,
    val year: Int? = null,
    val explicit: Boolean = false,
    val video: Boolean = false,
    val local: Boolean = false,
)

@Serializable
data class BackupPlaylist(
    val id: String,
    val name: String,
    val browseId: String? = null,
    val cover: String? = null,
    val editable: Boolean = true,
    val local: Boolean = false,
    val folder: String? = null,
    val smart: String? = null,
    val songs: List<String> = emptyList(),
)

@Serializable
data class BackupFolder(val id: String, val name: String)

@Serializable
data class PlaylistBackupFile(
    val format: String = FORMAT,
    val version: Int = VERSION,
    val folders: List<BackupFolder> = emptyList(),
    val playlists: List<BackupPlaylist> = emptyList(),
    val songs: List<BackupSong> = emptyList(),
) {
    fun encode(): String = json.encodeToString(this)

    companion object {
        const val FORMAT = "shiny-playlists"
        const val VERSION = 1
        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; explicitNulls = false }

        fun decode(text: String): PlaylistBackupFile {
            val file = runCatching { json.decodeFromString<PlaylistBackupFile>(text) }.getOrNull()
            if (file == null || file.format != FORMAT) throw IOException("This isn't a Shiny playlist backup.")
            if (file.version > VERSION) throw IOException("This backup was made by a newer version of Shiny.")
            return file
        }
    }
}

data class PlaylistRestoreResult(val created: Int, val updated: Int, val songsAdded: Int, val songsMissing: Int)

object LocalSongMatch {
    data class Candidate(val id: String, val title: String, val artist: String, val seconds: Int)

    fun find(song: BackupSong, candidates: List<Candidate>): String? {
        val artist = song.artists.joinToString(", ") { it.name }
        fun same(c: Candidate) = c.title.trim().equals(song.title.trim(), ignoreCase = true) &&
            c.artist.trim().equals(artist.trim(), ignoreCase = true) && abs(c.seconds - song.seconds) <= 2
        return candidates.firstOrNull { it.id == song.id && same(it) }?.id ?: candidates.firstOrNull(::same)?.id
    }

    fun additions(current: List<String>, backup: List<String>): List<String> {
        val left = current.groupingBy { it }.eachCount().toMutableMap()
        return backup.filter { id ->
            val count = left[id] ?: 0
            if (count > 0) left[id] = count - 1
            count == 0
        }
    }
}

class PlaylistBackup @Inject constructor(private val database: MusicDatabase) {

    suspend fun create(): PlaylistBackupFile = withContext(Dispatchers.IO) {
        val dao = database.organiseDao
        val folderOf = dao.allFolderItems().associate { it.playlistId to it.folderId }
        val rulesOf = dao.allSmartPlaylists().associate { it.playlistId to it.rules }
        val playlists = dao.playlists().first().map { row ->
            val p = row.playlist
            val smart = rulesOf[p.id]
            BackupPlaylist(
                id = p.id, name = p.name, browseId = p.browseId, cover = p.thumbnailUrl, editable = p.isEditable, local = p.isLocal,
                folder = folderOf[p.id], smart = smart, songs = if (smart != null) emptyList() else dao.playlistSongIds(p.id),
            )
        }
        val songs = playlists.flatMap { it.songs }.distinct().chunked(900).flatMap { database.getSongsByIds(it) }
        PlaylistBackupFile(
            folders = dao.allFolders().map { BackupFolder(it.id, it.name) },
            playlists = playlists,
            songs = songs.map(::describe),
        )
    }

    private fun describe(song: Song) = BackupSong(
        id = song.id,
        title = song.song.title,
        artists = song.artists.map { BackupArtist(it.id, it.name) },
        album = song.album?.title ?: song.song.albumName,
        albumId = song.album?.id ?: song.song.albumId,
        seconds = song.song.duration,
        cover = song.song.thumbnailUrl.takeUnless { song.song.isLocal },
        year = song.song.year,
        explicit = song.song.explicit,
        video = song.song.isVideo,
        local = song.song.isLocal,
    )

    suspend fun restore(file: PlaylistBackupFile): PlaylistRestoreResult = withContext(Dispatchers.IO) {
        val described = file.songs.associateBy { it.id }
        val candidates = if (file.songs.none { it.local }) emptyList() else {
            database.localSongs().first().map { song ->
                LocalSongMatch.Candidate(song.id, song.song.title, song.artists.joinToString(", ") { it.name }, song.song.duration)
            }
        }
        val localIds = file.songs.filter { it.local }.associate { it.id to LocalSongMatch.find(it, candidates) }
        val missing = HashSet<String>()
        var created = 0
        var updated = 0
        var songsAdded = 0
        database.withTransaction {
            val folderIds = file.folders.associate { it.id to it.id }
            file.folders.forEach { folder ->
                if (organiseDao.allFolders().none { it.id == folder.id }) {
                    organiseDao.upsert(PlaylistFolder(folder.id.ifBlank { UUID.randomUUID().toString() }, folder.name, System.currentTimeMillis()))
                }
            }
            for (playlist in file.playlists) {
                val existing = getPlaylistByIdBlocking(playlist.id)?.playlist
                    ?: playlist.browseId?.let { playlistByBrowseId(it).first()?.playlist }
                val id = existing?.id ?: playlist.id
                if (existing == null) {
                    insert(
                        PlaylistEntity(
                            id = id, name = playlist.name, browseId = playlist.browseId, thumbnailUrl = playlist.cover,
                            isEditable = playlist.editable, isLocal = playlist.local, bookmarkedAt = LocalDateTime.now(),
                        ),
                    )
                    created++
                }
                playlist.folder?.let(folderIds::get)?.let { folder ->
                    if (organiseDao.allFolderItems().none { it.playlistId == id }) organiseDao.upsert(PlaylistFolderItem(id, folder))
                }
                if (playlist.smart != null) {
                    if (organiseDao.smartPlaylist(id) == null && SmartRules.decode(playlist.smart) != null) {
                        organiseDao.upsert(SmartPlaylistEntity(id, playlist.smart))
                    }
                    continue
                }
                if (existing?.browseId != null) continue
                val wanted = playlist.songs.mapNotNull { songId ->
                    val song = described[songId]
                    when {
                        song == null -> null
                        song.local -> localIds[songId]
                        else -> songId.also { store(song) }
                    }.also { if (it == null) missing += songId }
                }
                val current = organiseDao.playlistSongIds(id)
                val additions = LocalSongMatch.additions(current, wanted)
                val start = current.size
                organiseDao.insertMaps(additions.mapIndexed { index, songId -> PlaylistSongMap(playlistId = id, songId = songId, position = start + index) })
                songsAdded += additions.size
                if (existing != null && additions.isNotEmpty()) updated++
            }
        }
        PlaylistRestoreResult(created, updated, songsAdded, missing.size)
    }

    private fun MusicDatabase.store(song: BackupSong) {
        if (organiseDao.existingSongIds(listOf(song.id)).isNotEmpty()) return
        insert(
            SongEntity(
                id = song.id, title = song.title, duration = song.seconds, thumbnailUrl = song.cover, albumId = song.albumId,
                albumName = song.album, year = song.year, explicit = song.explicit, isVideo = song.video,
            ),
        )
        song.artists.forEachIndexed { index, artist ->
            insert(ArtistEntity(id = artist.id, name = artist.name))
            insert(SongArtistMap(songId = song.id, artistId = artist.id, position = index))
        }
        if (song.albumId != null && song.album != null) {
            insert(AlbumEntity(id = song.albumId, title = song.album, year = song.year, thumbnailUrl = song.cover, songCount = 0, duration = 0))
            insert(SongAlbumMap(songId = song.id, albumId = song.albumId, index = 0))
        }
    }
}
