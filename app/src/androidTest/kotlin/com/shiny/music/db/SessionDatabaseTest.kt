package com.shiny.music.db

import android.database.sqlite.SQLiteConstraintException
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.shiny.music.db.entities.ListeningSession
import com.shiny.music.db.entities.ListeningSessionEntry
import com.shiny.music.importer.ShinyBackup
import com.shiny.music.models.MediaMetadata
import com.shiny.music.sessions.RoomSessionStore
import com.shiny.music.sessions.SessionQueue
import com.shiny.music.sessions.StoredSession
import com.shiny.music.sessions.sessionChanges
import com.shiny.music.sessions.sessionEntries
import com.shiny.music.sessions.sessionState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SessionDatabaseTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "session-test.db"
    private lateinit var internal: InternalDatabase
    private lateinit var store: RoomSessionStore

    @Before
    fun openMigrated() {
        context.deleteDatabase(name)
        val file = context.getDatabasePath(name)
        file.parentFile?.mkdirs()
        val schema = InstrumentationRegistry.getInstrumentation().context.assets.open("schema45.sql").bufferedReader().readLines()
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            schema.filter { it.isNotBlank() }.forEach(db::execSQL)
            db.execSQL("INSERT INTO song (id, title, duration, liked, totalPlayTime, isLocal, romanizeLyrics, isDownloaded, isUploaded, isVideo, lyricsOffset, explicit) VALUES ('kept', 'Kept song', 200, 1, 77, 0, 1, 0, 0, 0, 0, 0)")
            db.version = 45
        }
        open()
    }

    private fun open() {
        internal = Room.databaseBuilder(context, InternalDatabase::class.java, name).addMigrations(*allMigrations()).allowMainThreadQueries().build()
        store = RoomSessionStore { internal.sessionDao }
    }

    @After
    fun close() {
        internal.close()
        context.deleteDatabase(name)
    }

    private fun song(id: String) = MediaMetadata(id, "Title $id", listOf(MediaMetadata.Artist("a", "Artist")), 200, "https://example.com/$id")

    private suspend fun create(id: String, queue: SessionQueue, active: Boolean = false) {
        store.create(ListeningSession(id, createdAt = 1, updatedAt = 1, lastAccessedAt = 1, active = active))
        write(id, queue, active)
    }

    private suspend fun write(id: String, queue: SessionQueue, active: Boolean = false) {
        val before = store.entries(id)
        val after = sessionEntries(id, before, queue)
        assertTrue(store.save(sessionState(id, after, queue, 2), sessionChanges(before, after, queue.songs), active))
    }

    private fun count(table: String) = internal.openHelper.readableDatabase.query("SELECT COUNT(*) FROM $table").use { it.moveToFirst(); it.getInt(0) }

    @Test
    fun theUpgradeKeepsTheLibraryAndMatchesTheBackupList() {
        val db = internal.openHelper.writableDatabase
        assertEquals(50, db.version)
        db.query("SELECT title, totalPlayTime FROM song WHERE id = 'kept'").use {
            assertTrue(it.moveToFirst())
            assertEquals("Kept song", it.getString(0))
            assertEquals(77, it.getInt(1))
        }
        db.query("PRAGMA foreign_key_check").use { assertFalse(it.moveToFirst()) }
        db.query("SELECT identity_hash FROM room_master_table WHERE id = 42").use {
            it.moveToFirst()
            assertEquals(ShinyBackup.schemas[50], it.getString(0))
        }
    }

    @Test
    fun aQueueSurvivesClosingAndOpeningTheDatabase() = runBlocking {
        create("s", SessionQueue(listOf("a", "b", "a").map(::song), 2, 134_000, shuffle = true, order = intArrayOf(1, 2, 0), repeatMode = 2, title = "Midnight Drive"), active = true)
        internal.close()
        open()
        val back = store.load(store.active()!!.id)!!.queue()
        assertEquals(listOf("a", "b", "a"), back.songs.map { it.id })
        assertEquals(2, back.index)
        assertEquals(134_000, back.positionMs)
        assertArrayEquals(intArrayOf(1, 2, 0), back.order)
        assertEquals(2, back.repeatMode)
        assertEquals("Artist", back.songs[0].artists.single().name)
    }

    @Test
    fun theListShowsTheCurrentSongOfEachSession() = runBlocking {
        create("one", SessionQueue(listOf("a", "b", "c").map(::song), 1, 5_000), active = true)
        create("two", SessionQueue(listOf("c", "d").map(::song), 1, 0))
        store.setPinned("two", true)
        store.create(ListeningSession("blank", createdAt = 1, updatedAt = 1, lastAccessedAt = 1))
        val rows = internal.sessionDao.rows().first()
        assertEquals(listOf("one", "two", "blank"), rows.map { it.session.id })
        assertEquals(listOf(3, 2, 0), rows.map { it.songs })
        assertEquals(listOf("Title b", "Title d", null), rows.map { it.songTitle })
        assertEquals(1, rows[0].queuePosition)
        assertEquals("blank", store.empty()!!.id)
        assertEquals("two", store.latestExcept(listOf("one"))!!.id)
    }

    @Test
    fun closingRemovesOnlyItsOwnSongsAndUndoBringsThemBack() = runBlocking {
        create("one", SessionQueue(listOf("a", "b").map(::song), 0, 0), active = true)
        create("two", SessionQueue(listOf("b", "c").map(::song), 1, 3_000))
        val saved: StoredSession = store.load("two")!!
        store.close(listOf("two"), null, 5)
        assertEquals(2, count("listening_session_song"))
        assertEquals(2, count("listening_session_entry"))
        assertEquals(1, count("song"))
        store.reopen(listOf(saved))
        val back = store.load("two")!!.queue()
        assertEquals(listOf("b", "c"), back.songs.map { it.id })
        assertEquals(3_000, back.positionMs)
        assertEquals("one", store.active()!!.id)
    }

    @Test
    fun aCopyIsSeparate() = runBlocking {
        create("one", SessionQueue(listOf("a", "b").map(::song), 1, 900))
        store.duplicate("one", store.load("one")!!.session.copy(id = "two", name = "Copy"))
        write("one", SessionQueue(listOf(song("z")), 0, 0))
        assertEquals(listOf("a", "b"), store.load("two")!!.queue().songs.map { it.id })
        assertEquals(900, store.load("two")!!.queue().positionMs)
        assertEquals(3, count("listening_session_song"))
    }

    @Test
    fun onlyOneSessionIsEverActive() = runBlocking {
        create("one", SessionQueue(listOf(song("a")), 0, 0), active = true)
        create("two", SessionQueue(listOf(song("b")), 0, 0), active = true)
        assertEquals(listOf("two"), store.sessions().filter { it.active }.map { it.id })
        store.activate("one", 9)
        assertEquals(listOf("one"), store.sessions().filter { it.active }.map { it.id })
        store.clearActive()
        assertNull(store.active())
    }

    @Test
    fun aFailedSaveLeavesTheOldQueueWhole() = runBlocking {
        create("one", SessionQueue(listOf("a", "b").map(::song), 1, 900))
        val state = store.load("one")!!.session.copy(positionMs = 1)
        val broken = ListeningSessionEntry("one", 50, "never-saved", 0)
        try {
            internal.sessionDao.saveQueue(state, emptyList(), true, listOf(broken), emptyList(), true)
            fail("A song that was never stored must be refused")
        } catch (expected: SQLiteConstraintException) {
        }
        val back = store.load("one")!!.queue()
        assertEquals(listOf("a", "b"), back.songs.map { it.id })
        assertEquals(900, back.positionMs)
        assertNull(store.active())
    }

    @Test
    fun savingAClosedSessionDoesNotBringItBack() = runBlocking {
        create("one", SessionQueue(listOf(song("a")), 0, 0))
        val state = store.load("one")!!.session
        store.close(listOf("one"), null, 1)
        assertFalse(internal.sessionDao.saveQueue(state, emptyList(), false, emptyList(), emptyList(), true))
        assertEquals(0, count("listening_session"))
    }

    @Test
    fun aVeryLongQueueSavesAndLoads() = runBlocking {
        val many = List(6_000) { song("x$it") }
        create("big", SessionQueue(many, 5_432, 1_000, shuffle = true, order = IntArray(6_000) { 5_999 - it }))
        val started = System.nanoTime()
        val edited = many.toMutableList().apply { add(0, removeAt(5_999)) }
        write("big", SessionQueue(edited, 5_433, 1_000))
        val saveMs = (System.nanoTime() - started) / 1_000_000
        val loading = System.nanoTime()
        val back = store.load("big")!!.queue()
        val loadMs = (System.nanoTime() - loading) / 1_000_000
        println("sessions: 6000 songs, whole reorder saved in $saveMs ms, loaded in $loadMs ms")
        assertEquals(edited.map { it.id }, back.songs.map { it.id })
        assertEquals("x5432", back.songs[back.index].id)
        assertTrue("save took $saveMs ms", saveMs < 5_000)
        assertTrue("load took $loadMs ms", loadMs < 5_000)
    }

    @Test
    fun aPoorerCopyOfASongNeverReplacesItsDetails() = runBlocking {
        val dao = internal.sessionDao
        val full = com.shiny.music.db.entities.ListeningSessionSong("a", "A", "[]", 200, "https://example.com/a.jpg")
        for (id in listOf("one", "two")) dao.create(com.shiny.music.db.entities.ListeningSession(id, createdAt = 1, updatedAt = 1, lastAccessedAt = 1), emptyList())
        suspend fun save(id: String, song: com.shiny.music.db.entities.ListeningSessionSong) = dao.saveQueue(
            com.shiny.music.db.entities.ListeningSession(id, createdAt = 1, updatedAt = 2, lastAccessedAt = 1, currentEntryId = 0),
            emptyList(), false, listOf(com.shiny.music.db.entities.ListeningSessionEntry(id, 0, "a", 0)), listOf(song), false,
        )
        save("one", full)
        save("two", full.copy(title = "A (new)", duration = -1, thumbnailUrl = null))
        assertEquals(full.copy(title = "A (new)"), dao.songs("one").single())
        val closed = dao.session("two")!!
        val entries = dao.entries("two")
        dao.close(listOf("two"), null, 3)
        dao.reopen(listOf(closed), entries, listOf(full.copy(duration = 1)))
        assertEquals(200, dao.songs("two").single().duration)
    }
}
