package com.shiny.music.db.daos

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.shiny.music.db.entities.LibrarySongRow
import com.shiny.music.db.entities.Playlist
import com.shiny.music.db.entities.PlaylistFolder
import com.shiny.music.db.entities.PlaylistFolderItem
import com.shiny.music.db.entities.PlaylistFolderRow
import com.shiny.music.db.entities.PlaylistSongMap
import com.shiny.music.db.entities.SmartPlaylistEntity
import com.shiny.music.db.entities.SmartPlaylistRow
import com.shiny.music.db.entities.SongDetails
import com.shiny.music.db.entities.SongToDescribe
import kotlinx.coroutines.flow.Flow

private const val ARTIST_NAMES =
    "(SELECT GROUP_CONCAT(name, ', ') FROM (SELECT a.name AS name FROM song_artist_map m JOIN artist a ON a.id = m.artistId WHERE m.songId = s.id ORDER BY m.position))"

private const val IN_A_PLAYLIST =
    "s.id IN (SELECT psm.songId FROM playlist_song_map psm JOIN playlist p ON p.id = psm.playlistId " +
        "WHERE p.bookmarkedAt IS NOT NULL AND p.id NOT LIKE 'SMART_PLAYLIST_%')"

private const val OWNED =
    "s.liked = 1 OR s.inLibrary IS NOT NULL OR s.isDownloaded = 1 OR s.isLocal = 1 OR $IN_A_PLAYLIST"

@Dao
interface OrganiseDao {
    @Query(
        "SELECT s.id AS id, s.title AS title, $ARTIST_NAMES AS artist, " +
            "COALESCE(d.album, (SELECT al.title FROM album al WHERE al.id = s.albumId), s.albumName) AS album, " +
            "d.genre AS genre, COALESCE(d.year, s.year) AS year, s.duration AS duration, s.liked AS liked, " +
            "s.isDownloaded AS downloaded, s.isLocal AS local, (s.inLibrary IS NOT NULL) AS inLibrary, " +
            "COALESCE(s.inLibrary, s.dateDownload, s.likedDate, s.dateModified) AS addedAt, " +
            "IFNULL(e.plays, 0) AS plays, e.lastPlayedAt AS lastPlayedAt, " +
            "f.mimeType AS mimeType, f.bitrate AS bitrate, f.contentLength AS sizeBytes " +
            "FROM song s LEFT JOIN song_details d ON d.songId = s.id LEFT JOIN format f ON f.id = s.id " +
            "LEFT JOIN (SELECT songId, COUNT(*) AS plays, MAX(timestamp) AS lastPlayedAt FROM event GROUP BY songId) e ON e.songId = s.id " +
            "WHERE $OWNED OR e.songId IS NOT NULL",
    )
    suspend fun librarySongs(): List<LibrarySongRow>

    @Query("SELECT * FROM song_details WHERE songId = :songId")
    fun details(songId: String): SongDetails?

    @Query("SELECT * FROM song_details WHERE songId IN (SELECT id FROM song WHERE isLocal = 1)")
    fun localDetails(): List<SongDetails>

    @Query("SELECT songId FROM song_details WHERE edited = 1")
    fun editedIds(): Flow<List<String>>

    @Upsert
    fun upsert(details: SongDetails)

    @Query("DELETE FROM song_details WHERE songId = :songId")
    fun deleteDetails(songId: String)

    @Query("UPDATE OR REPLACE song_details SET songId = :toId WHERE songId = :fromId")
    fun moveDetails(fromId: String, toId: String)

    @Query(
        "SELECT s.id AS id, s.title AS title, $ARTIST_NAMES AS artist, " +
            "COALESCE((SELECT al.title FROM album al WHERE al.id = s.albumId), s.albumName) AS album, " +
            "s.duration AS duration, s.isLocal AS local FROM song s LEFT JOIN song_details d ON d.songId = s.id " +
            "WHERE ($OWNED) AND (d.songId IS NULL OR (d.edited = 0 AND (d.checkedAt IS NULL OR (d.genre IS NULL AND d.checkedAt < :retryBefore)))) " +
            "ORDER BY s.isLocal DESC, s.totalPlayTime DESC LIMIT :limit",
    )
    suspend fun songsToDescribe(retryBefore: Long, limit: Int): List<SongToDescribe>

    @Query("SELECT COUNT(*) FROM song_details WHERE genre IS NOT NULL")
    fun describedCount(): Flow<Int>

    @Upsert
    fun upsert(smart: SmartPlaylistEntity)

    @Query("SELECT * FROM smart_playlist WHERE playlistId = :playlistId")
    fun smartPlaylist(playlistId: String): SmartPlaylistEntity?

    @Query("SELECT * FROM smart_playlist")
    fun allSmartPlaylists(): List<SmartPlaylistEntity>

    @Query(
        "SELECT sp.playlistId AS playlistId, p.name AS name, sp.rules AS rules, " +
            "(SELECT COUNT(*) FROM playlist_song_map WHERE playlistId = p.id) AS songCount " +
            "FROM smart_playlist sp JOIN playlist p ON p.id = sp.playlistId ORDER BY p.name COLLATE NOCASE",
    )
    fun smartPlaylists(): Flow<List<SmartPlaylistRow>>

    @Query("SELECT songId FROM playlist_song_map WHERE playlistId = :playlistId ORDER BY position, id")
    fun playlistSongIds(playlistId: String): List<String>

    @Query("SELECT id FROM song WHERE id IN (:ids)")
    fun existingSongIds(ids: List<String>): List<String>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    fun insertMaps(maps: List<PlaylistSongMap>)

    @Query("SELECT f.id AS id, f.name AS name, (SELECT COUNT(*) FROM playlist_folder_item i WHERE i.folderId = f.id) AS playlistCount FROM playlist_folder f ORDER BY f.name COLLATE NOCASE")
    fun folders(): Flow<List<PlaylistFolderRow>>

    @Query("SELECT * FROM playlist_folder")
    fun allFolders(): List<PlaylistFolder>

    @Query("SELECT * FROM playlist_folder WHERE id = :id")
    fun folder(id: String): Flow<PlaylistFolder?>

    @Upsert
    fun upsert(folder: PlaylistFolder)

    @Query("DELETE FROM playlist_folder WHERE id = :id")
    fun deleteFolder(id: String)

    @Upsert
    fun upsert(item: PlaylistFolderItem)

    @Query("DELETE FROM playlist_folder_item WHERE playlistId = :playlistId")
    fun removeFromFolder(playlistId: String)

    @Query("SELECT * FROM playlist_folder_item")
    fun folderItems(): Flow<List<PlaylistFolderItem>>

    @Query("SELECT * FROM playlist_folder_item")
    fun allFolderItems(): List<PlaylistFolderItem>

    @Transaction
    @Query("SELECT *, (SELECT COUNT(*) FROM playlist_song_map WHERE playlistId = playlist.id) AS songCount FROM playlist WHERE bookmarkedAt IS NOT NULL OR isLocal = 1 ORDER BY name COLLATE NOCASE")
    fun playlists(): Flow<List<Playlist>>

    @Query("UPDATE playlist_song_map SET songId = :toId WHERE songId = :fromId AND playlistId IN (SELECT id FROM playlist WHERE browseId IS NULL) AND playlistId NOT IN (SELECT playlistId FROM playlist_song_map WHERE songId = :toId)")
    fun replaceInOwnPlaylists(fromId: String, toId: String)
}
