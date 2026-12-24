package com.shiny.music.db

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.shiny.music.db.entities.PlaylistEntity
import com.shiny.music.db.entities.PlaylistFolder
import com.shiny.music.db.entities.PlaylistFolderItem
import com.shiny.music.db.entities.PlaylistSongMap
import com.shiny.music.db.entities.SmartPlaylistEntity
import com.shiny.music.db.entities.SongDetails
import com.shiny.music.organise.PlaylistBackup
import com.shiny.music.organise.PlaylistBackupFile
import com.shiny.music.organise.SmartRules
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDateTime

@RunWith(AndroidJUnit4::class)
class OrganiseDatabaseTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "organise-test.db"
    private lateinit var internal: InternalDatabase
    private lateinit var database: MusicDatabase

    @Before
    fun openMigrated() {
        context.deleteDatabase(name)
        val file = context.getDatabasePath(name)
        file.parentFile?.mkdirs()
        val schema = InstrumentationRegistry.getInstrumentation().context.assets.open("schema45.sql").bufferedReader().readLines()
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            schema.filter { it.isNotBlank() }.forEach(db::execSQL)
            for ((id, liked) in listOf("a" to 1, "b" to 0)) {
                db.execSQL("INSERT INTO song (id, title, duration, liked, totalPlayTime, isLocal, romanizeLyrics, isDownloaded, isUploaded, isVideo, lyricsOffset, explicit) VALUES ('$id', 'Song $id', 200, $liked, 0, 0, 1, 0, 0, 0, 0, 0)")
            }
            db.execSQL("INSERT INTO artist (id, name, lastUpdateTime, isLocal) VALUES ('x', 'First', 0, 0), ('y', 'Second', 0, 0)")
            db.execSQL("INSERT INTO song_artist_map (songId, artistId, position) VALUES ('a', 'y', 1), ('a', 'x', 0)")
            db.execSQL("INSERT INTO event (songId, timestamp, playTime) VALUES ('a', 1000, 5), ('a', 3000, 5)")
            db.version = 45
        }
        internal = Room.databaseBuilder(context, InternalDatabase::class.java, name).addMigrations(*allMigrations()).allowMainThreadQueries().build()
        database = MusicDatabase(internal)
    }

    @After
    fun close() {
        internal.close()
        context.deleteDatabase(name)
    }

    @Test
    fun libraryRowsCarryPlaysArtistsAndDetails() = runBlocking {
        database.organiseDao.upsert(SongDetails("a", genre = "Pop", year = 1999))
        val row = database.organiseDao.librarySongs().single()
        assertEquals("First, Second", row.artist)
        assertEquals(2, row.plays)
        assertEquals(3000L, row.lastPlayedAt)
        assertEquals("Pop", row.genre)
        assertEquals(1999, row.year)
    }

    @Test
    fun lookupSkipsEditedAndRecentlyChecked() = runBlocking {
        val dao = database.organiseDao
        assertEquals(listOf("a"), dao.songsToDescribe(100, 10).map { it.id })
        dao.upsert(SongDetails("a", checkedAt = 200))
        assertTrue(dao.songsToDescribe(100, 10).isEmpty())
        assertEquals(1, dao.songsToDescribe(300, 10).size)
        dao.upsert(SongDetails("a", checkedAt = 200, edited = true))
        assertTrue(dao.songsToDescribe(300, 10).isEmpty())
    }

    @Test
    fun smartPlaylistsDoNotCountAsTaste() = runBlocking {
        val smart = PlaylistEntity(id = "SMART_PLAYLIST_1", name = "S", bookmarkedAt = LocalDateTime.now(), isEditable = false, isLocal = true)
        database.insert(smart)
        database.organiseDao.insertMaps(listOf(PlaylistSongMap(playlistId = smart.id, songId = "b")))
        assertTrue(database.homeSavedSongs(10).none { it.songId == "b" })
        assertEquals(listOf("a"), database.referencedSongIds(listOf("a", "b")))
        database.insert(PlaylistEntity(id = "own", name = "O", bookmarkedAt = LocalDateTime.now()))
        database.organiseDao.insertMaps(listOf(PlaylistSongMap(playlistId = "own", songId = "b")))
        assertTrue(database.homeSavedSongs(10).any { it.songId == "b" })
    }

    @Test
    fun deletingAPlaylistClearsItsRulesAndFolderPlaceOnly() = runBlocking {
        val dao = database.organiseDao
        val playlist = PlaylistEntity(id = "p", name = "P", bookmarkedAt = LocalDateTime.now())
        database.insert(playlist)
        dao.upsert(PlaylistFolder("f", "F", 1))
        dao.upsert(PlaylistFolderItem("p", "f"))
        dao.upsert(SmartPlaylistEntity("p", SmartRules().encode()))
        dao.upsert(PlaylistFolder("f", "Renamed", 1))
        assertEquals(1, dao.folders().first().single().playlistCount)
        database.delete(playlist)
        assertNull(dao.smartPlaylist("p"))
        assertEquals(0, dao.folders().first().single().playlistCount)
    }

    @Test
    fun aBackupRestoresDeletedPlaylistsAndNeverRemoves() = runBlocking {
        val dao = database.organiseDao
        val backup = PlaylistBackup(database)
        val playlist = PlaylistEntity(id = "p", name = "P", bookmarkedAt = LocalDateTime.now())
        database.insert(playlist)
        dao.insertMaps(listOf("b", "a").mapIndexed { i, id -> PlaylistSongMap(playlistId = "p", songId = id, position = i) })
        dao.upsert(PlaylistFolder("f", "F", 1))
        dao.upsert(PlaylistFolderItem("p", "f"))
        val file = PlaylistBackupFile.decode(backup.create().encode())

        assertEquals(0, backup.restore(file).songsAdded)
        assertEquals(listOf("b", "a"), dao.playlistSongIds("p"))

        database.delete(playlist)
        dao.deleteFolder("f")
        database.deleteSongsByIds(listOf("a"))
        val result = backup.restore(file)
        assertEquals(1, result.created)
        assertEquals(2, result.songsAdded)
        assertEquals(listOf("b", "a"), dao.playlistSongIds("p"))
        assertEquals("f", dao.allFolderItems().single().folderId)
        assertEquals(listOf("First", "Second"), database.getSongByIdBlocking("a")!!.artists.map { it.name })
    }

    @Test
    fun aRemovedCopyHandsItsPlaceToTheKeptOne() = runBlocking {
        val dao = database.organiseDao
        listOf("p", "q").forEach { database.insert(PlaylistEntity(id = it, name = it, bookmarkedAt = LocalDateTime.now())) }
        dao.insertMaps(listOf(PlaylistSongMap(playlistId = "p", songId = "a"), PlaylistSongMap(playlistId = "q", songId = "a"), PlaylistSongMap(playlistId = "q", songId = "b", position = 1)))
        dao.replaceInOwnPlaylists("a", "b")
        assertEquals(listOf("b"), dao.playlistSongIds("p"))
        assertEquals(listOf("a", "b"), dao.playlistSongIds("q"))
    }
}
