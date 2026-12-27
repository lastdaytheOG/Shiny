package com.shiny.music.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.shiny.music.db.entities.Event
import com.shiny.music.db.entities.ImportState
import com.shiny.music.db.entities.PlayTiming
import com.shiny.music.db.entities.SongEntity
import com.shiny.music.importer.AppBackupReader
import com.shiny.music.importer.ImportOption
import com.shiny.music.importer.ImportSource
import com.shiny.music.importer.ImportStore
import com.shiny.music.importer.ImportedTaste
import com.shiny.music.importer.ReadArtist
import com.shiny.music.importer.ReadHistory
import com.shiny.music.importer.ReadImport
import com.shiny.music.importer.ReadPlaylist
import com.shiny.music.importer.ReadTrack
import com.shiny.music.importer.Resolution
import com.shiny.music.importer.ShinyBackup
import com.shiny.music.importer.toMetadata
import com.shiny.music.spotifyimport.SpotifyMatchCache
import com.shiny.music.stats.ImportedListening
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.Timeout
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(AndroidJUnit4::class)
class ImportDatabaseTest {
    @get:Rule
    val limit: Timeout = Timeout.seconds(60)

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "import-test.db"
    private val folder = File(context.cacheDir, "import-test")
    private lateinit var internal: InternalDatabase
    private lateinit var database: MusicDatabase
    private lateinit var store: ImportStore

    private class Apart(context: Context, private val files: File) : android.content.ContextWrapper(context) {
        override fun getFilesDir(): File = files
    }

    @Before
    fun open() {
        context.deleteDatabase(name)
        folder.deleteRecursively()
        folder.mkdirs()
        val file = context.getDatabasePath(name)
        file.parentFile?.mkdirs()
        val schema = InstrumentationRegistry.getInstrumentation().context.assets.open("schema45.sql").bufferedReader().readLines()
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            schema.filter { it.isNotBlank() }.forEach(db::execSQL)
            db.version = 45
        }
        internal = Room.databaseBuilder(context, InternalDatabase::class.java, name).addMigrations(*allMigrations()).allowMainThreadQueries().build()
        database = MusicDatabase(internal)
        store = ImportStore(database, SpotifyMatchCache(Apart(context, folder)))
    }

    @After
    fun close() {
        internal.close()
        context.deleteDatabase(name)
        folder.deleteRecursively()
    }

    private fun known(id: String, title: String = "Song $id") =
        ReadTrack(title, listOf(ReadArtist("UCartist", "Artist")), seconds = 200, videoId = id.padEnd(11, '0'), cover = "https://c")

    private fun named(title: String) = ReadTrack.named(title, "Artist", seconds = 200)

    private fun option(id: String) = ImportOption(id.padEnd(11, '0'), "Song $id", listOf("Artist"), seconds = 200, cover = "https://c")

    private fun list(vararg tracks: ReadTrack) = ReadImport(ImportSource.File, sourceKey = "file:x", playlists = listOf(ReadPlaylist("p", "Gym", tracks.toList())))

    private fun history(source: ImportSource, key: String = source.name, estimated: Boolean = false, build: ReadHistory.Builder.() -> Unit) =
        ReadImport(source, sourceKey = key, history = ReadHistory.Builder(estimated).apply(build).build())

    private fun order(id: String) = database.importDao.playlistMaps(id).map { it.songId.trimEnd('0') }

    private fun gym() = runBlocking { database.organiseDao.playlists().first().single().playlist.id }

    private val at = LocalDateTime.of(2026, 5, 1, 20, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

    @Test
    fun knownSongsArriveAtOnceAndTheRestLandInOrder() = runBlocking {
        store.save(list(known("a"), named("two"), known("c"), named("four")))
        val playlist = gym()
        assertEquals(listOf("a", "c"), order(playlist))
        val waiting = database.importDao.pending(10)
        assertEquals(listOf("two", "four"), waiting.map { it.title })
        store.apply(
            listOf(
                Resolution.Found(waiting[1].id, option("d").toMetadata(), listOf(option("d"))),
                Resolution.Unsure(waiting[0].id, listOf(option("b"), option("z"))),
            ),
        )
        assertEquals(listOf("a", "c", "d"), order(playlist))
        store.choose(waiting[0].id, option("b"))
        assertEquals(listOf("a", "b", "c", "d"), order(playlist))
        store.choose(waiting[0].id, option("z"))
        assertEquals(listOf("a", "z", "c", "d"), order(playlist))
        val row = database.importDao.batches().first().single()
        assertEquals(listOf(4, 4, 0, 0, 0), listOf(row.tracks, row.matched, row.pending, row.toCheck, row.missing))
    }

    @Test
    fun importingAgainKeepsAnswersAndTheListenersOwnSongs() = runBlocking {
        store.save(list(known("a"), named("two"), named("three")))
        val playlist = gym()
        val (two, three) = database.importDao.pending(10)
        store.apply(listOf(Resolution.Found(two.id, option("b").toMetadata(), emptyList()), Resolution.Nothing(three.id)))
        database.withTransaction { insert(known("m").toMetadata()) }
        database.organiseDao.insertMaps(listOf(com.shiny.music.db.entities.PlaylistSongMap(playlistId = playlist, songId = "m0000000000", position = 9)))
        store.save(list(known("a"), named("new"), named("two"), named("three")))
        assertEquals(listOf("a", "b", "m"), order(playlist))
        assertEquals(listOf("new"), database.importDao.pending(10).map { it.title })
        assertEquals(1, database.organiseDao.playlists().first().size)
    }

    @Test
    fun aDeletedPlaylistTakesItsImportRowsAlong() = runBlocking {
        store.save(list(named("one")))
        val playlist = gym()
        database.withTransaction { delete(getPlaylistByIdBlocking(playlist)!!.playlist) }
        assertEquals(0, database.importDao.pendingCount())
        assertTrue(database.importDao.batches().first().isEmpty())
    }

    @Test
    fun theSameHistoryTwiceCountsOnce() = runBlocking {
        val import = history(ImportSource.Spotify) {
            val one = track(named("one"))
            played(one, 1, at, 200_000)
            played(one, 2, at + 3_600_000, 200_000)
        }
        store.save(import)
        store.save(import)
        val row = database.importDao.batches().first().single()
        assertEquals(2, row.plays)
        assertEquals(400_000L, row.listenedMs)
    }

    @Test
    fun playsShinyAlreadyCountedAreDropped() = runBlocking {
        val a = known("a")
        database.withTransaction {
            insert(a.toMetadata())
            insert(Event(songId = a.videoId!!, timestamp = LocalDateTime.of(2026, 5, 1, 20, 4), playTime = 200_000))
        }
        store.save(
            history(ImportSource.YouTubeMusic, estimated = true) {
                val one = track(a)
                played(one, 1, at, 210_000)
                played(one, 2, at + 3 * 3_600_000, 210_000)
            },
        )
        assertEquals(1, database.importDao.batches().first().single().plays)
    }

    @Test
    fun anEstimateGivesWayToAnotherAppsRealCount() = runBlocking {
        val a = known("a")
        store.save(history(ImportSource.YouTubeMusic, estimated = true) { played(track(a), 1, at, 210_000) })
        store.save(history(ImportSource.BitChord) { played(track(a), at / 86_400_000, at, 190_000, 1, PlayTiming.DAY) })
        val rows = database.importDao.batches().first()
        assertEquals(listOf("BitChord"), rows.map { it.source })
        assertEquals(190_000L, rows.single().listenedMs)
    }

    @Test
    fun historyFeedsStatsAndTasteAndLeavesWithoutATrace() = runBlocking {
        val now = System.currentTimeMillis()
        store.save(
            history(ImportSource.Spotify) {
                repeat(3) { played(track(known("a")), it.toLong(), now - it * 3_600_000L, 200_000) }
                played(track(named("lost")), 9, now, 200_000)
            },
        )
        val heard = ImportedListening.flow(database).first()
        assertEquals(4, heard.at.size)
        assertEquals(1, heard.tracks.count { it.song != null })
        val taste = ImportedTaste.read(database.importDao, now - 7 * 86_400_000L, now - 30 * 86_400_000L)
        val song = taste.songs(emptyList()).single()
        assertEquals(listOf(3, 3, 3), listOf(song.plays, song.weekPlays, song.monthPlays))
        assertEquals("UCartist", taste.artists(emptyList(), 10).single().artistId)
        store.remove("history:Spotify")
        assertFalse(database.importDao.hasHistory())
        assertTrue(database.importDao.allPlays().isEmpty())
        assertTrue(ImportedTaste.read(database.importDao, 0, 0).songs(emptyList()).isEmpty())
    }

    @Test
    fun anEstimateNeverExceedsTheSongsLength() = runBlocking {
        val bare = ReadTrack.named("one", "Artist", videoId = "a0000000000").copy(described = false)
        store.save(history(ImportSource.YouTubeMusic, estimated = true) { repeat(2) { played(track(bare), it.toLong(), at + it * 3_600_000, 210_000) } })
        val waiting = database.importDao.pending(5).single()
        store.apply(listOf(Resolution.Found(waiting.id, option("a").copy(seconds = 120).toMetadata(), emptyList())))
        assertEquals(240_000L, database.importDao.batches().first().single().listenedMs)
    }

    @Test
    fun aLargeHistoryIsStoredQuickly() = runBlocking {
        val import = history(ImportSource.Spotify) {
            val ids = (0 until 4_000).map { track(named("song $it")) }
            repeat(60_000) { played(ids[it % ids.size], it.toLong(), at + it * 240_000L, 180_000) }
        }
        val started = System.nanoTime()
        store.save(import)
        val saved = (System.nanoTime() - started) / 1_000_000
        val read = System.nanoTime()
        assertEquals(60_000, ImportedListening.flow(database).first().at.size)
        println("import-timing saved=$saved ms read=${(System.nanoTime() - read) / 1_000_000} ms")
        assertTrue("took $saved ms", saved < 60_000)
        assertEquals(3_000, database.importDao.pendingCount())
    }

    private fun foreign(version: Int, hash: String): File {
        val file = File(folder, "foreign$version.db")
        file.delete()
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            db.execSQL("CREATE TABLE room_master_table (id INTEGER PRIMARY KEY, identity_hash TEXT)")
            db.execSQL("INSERT INTO room_master_table VALUES (42, '$hash')")
            db.execSQL("CREATE TABLE song (id TEXT PRIMARY KEY, title TEXT, duration INTEGER, thumbnailUrl TEXT, albumId TEXT, liked INTEGER, likedDate INTEGER)")
            db.execSQL("CREATE TABLE artist (id TEXT PRIMARY KEY, name TEXT)")
            db.execSQL("CREATE TABLE song_artist_map (songId TEXT, artistId TEXT, position INTEGER)")
            db.execSQL("CREATE TABLE playlist (id TEXT PRIMARY KEY, name TEXT, browseId TEXT, bookmarkedAt INTEGER)")
            db.execSQL("CREATE TABLE playlist_song_map (id INTEGER PRIMARY KEY, playlistId TEXT, songId TEXT, position INTEGER)")
            db.execSQL("CREATE TABLE event (id INTEGER PRIMARY KEY, songId TEXT, timestamp INTEGER, playTime INTEGER)")
            db.execSQL("INSERT INTO song VALUES ('aaaaaaaaaaa','One',200,'https://c',NULL,1,5), ('bbbbbbbbbbb','Two',210,NULL,NULL,1,9), ('LOCAL:1','Mine',100,NULL,NULL,0,NULL)")
            db.execSQL("INSERT INTO artist VALUES ('UCx','First'), ('LAy','Second')")
            db.execSQL("INSERT INTO song_artist_map VALUES ('aaaaaaaaaaa','LAy',1), ('aaaaaaaaaaa','UCx',0), ('bbbbbbbbbbb','UCx',0)")
            db.execSQL("INSERT INTO playlist VALUES ('LP1','Gym',NULL,1), ('LP2','Hidden',NULL,NULL), ('LP_LIKED','x',NULL,1)")
            db.execSQL("INSERT INTO playlist_song_map VALUES (1,'LP1','bbbbbbbbbbb',0), (2,'LP1','aaaaaaaaaaa',1), (3,'LP2','aaaaaaaaaaa',0)")
            db.execSQL("INSERT INTO event VALUES (1,'aaaaaaaaaaa',$at,200000), (2,'aaaaaaaaaaa',${at + 400_000},150000)")
            db.version = version
        }
        return file
    }

    @Test
    fun anotherAppsBackupIsReadWhole() = runBlocking {
        val read = AppBackupReader.read(foreign(34, "x"), "Other App_20260101.backup")
        assertEquals("Other App", read.title)
        assertEquals(listOf("Liked Songs", "Gym"), read.playlists.map { it.name })
        assertEquals(listOf("bbbbbbbbbbb", "aaaaaaaaaaa"), read.playlists[0].tracks.map { it.videoId })
        assertEquals("First, Second", read.playlists[1].tracks[1].artist)
        assertEquals(2, read.history!!.plays)
        store.save(read)
        assertEquals(0, database.importDao.pendingCount())
        assertEquals(350_000L, database.importDao.batches().first().first { it.history }.listenedMs)
    }

    private fun zip(vararg files: Pair<String, ByteArray>) = ByteArrayOutputStream().also { out ->
        ZipOutputStream(out).use { zip ->
            files.forEach { (name, bytes) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
            }
        }
    }.toByteArray().let(::ByteArrayInputStream)

    @Test
    fun restoreOnlyAcceptsAShinyBackup() = runBlocking {
        val work = File(folder, "restore")
        val current = ShinyBackup.schemas.keys.max()
        val other = foreign(34, "another app").readBytes()
        assertEquals(ShinyBackup.Checked.OtherApp, ShinyBackup.check(zip(ShinyBackup.SETTINGS to ByteArray(0), "other.db" to other), work, current))
        assertEquals(ShinyBackup.Checked.OtherApp, ShinyBackup.check(zip(ShinyBackup.SETTINGS to ByteArray(0), "song.db" to other), work, current))
        assertTrue(ShinyBackup.check(zip(ShinyBackup.SETTINGS to ByteArray(0)), work, current) is ShinyBackup.Checked.Refused)
        assertTrue(ShinyBackup.check(ByteArrayInputStream("not a zip".toByteArray()), work, current) is ShinyBackup.Checked.Refused)

        val mine = foreign(48, ShinyBackup.schemas.getValue(48)).readBytes()
        assertTrue(ShinyBackup.check(zip(ShinyBackup.SETTINGS to ByteArray(0), "song.db" to mine), work, current) is ShinyBackup.Checked.Ready)
        assertTrue(ShinyBackup.check(zip(ShinyBackup.SETTINGS to byteArrayOf(9, 9, 9), "song.db" to mine), work, current) is ShinyBackup.Checked.Refused)
    }

    @Test
    fun restoreRefusesDamagedAndNewerBackups() = runBlocking {
        val work = File(folder, "restore")
        val current = ShinyBackup.schemas.keys.max()
        val mine = foreign(48, ShinyBackup.schemas.getValue(48)).readBytes()
        assertTrue(ShinyBackup.check(zip("song.db" to mine.copyOf(mine.size / 2)), work, current) is ShinyBackup.Checked.Refused)
        val newer = foreign(current + 1, "future").readBytes()
        val refused = ShinyBackup.check(zip("song.db" to newer, ShinyBackup.MARK to ByteArray(0)), work, current) as ShinyBackup.Checked.Refused
        assertEquals(ShinyBackup.NEWER, refused.message)
    }

    private class FakeSearch(var offline: Boolean = false) : com.shiny.music.importer.SongSearch {
        var asked = 0

        private fun item(id: String, title: String) = com.music.innertube.models.SongItem(
            id.padEnd(11, '0'), title, listOf(com.music.innertube.models.Artist("Artist", "UCartist")), duration = 200,
            musicVideoType = "MUSIC_VIDEO_TYPE_ATV", thumbnail = "https://c",
        )

        override suspend fun songs(query: String): List<com.music.innertube.models.SongItem> {
            if (offline) throw java.net.UnknownHostException()
            asked++
            return when {
                "missing" in query -> emptyList()
                "unsure" in query -> listOf(item("u", "unsure (Live)"))
                else -> listOf(item(query.takeLast(1), query.removePrefix("Artist ")))
            }
        }

        override suspend fun videos(query: String) = if (offline) throw java.net.UnknownHostException() else emptyList<com.music.innertube.models.SongItem>()

        override suspend fun byIds(ids: List<String>) = if (offline) throw java.net.UnknownHostException() else
            ids.filterNot { it.startsWith("gone") }.map { item(it.trimEnd('0'), "Named ${it.trimEnd('0')}") }
    }

    @Test
    fun matchingRunsToTheEndAndPicksUpAfterBeingOffline() = runBlocking {
        val search = FakeSearch(offline = true)
        val matcher = com.shiny.music.importer.ImportMatcher(database, store, SpotifyMatchCache(Apart(context, folder)), search)
        val bare = ReadTrack.named("Named k", "", videoId = "k0000000000").copy(described = false)
        store.save(list(named("song a"), bare, named("missing"), named("unsure"), named("song a"), named("song b")))
        val soon = System.currentTimeMillis() + 30_000
        assertEquals(com.shiny.music.importer.ImportMatcher.Outcome.TryLater, matcher.run(soon))
        assertEquals(6, database.importDao.pendingCount())
        search.offline = false
        assertEquals(com.shiny.music.importer.ImportMatcher.Outcome.Done, matcher.run(soon))
        assertEquals(listOf("a", "k", "a", "b"), order(gym()))
        val row = database.importDao.batches().first().single()
        assertEquals(listOf(4, 1, 1, 0), listOf(row.matched, row.toCheck, row.missing, row.pending))
        assertEquals(com.shiny.music.importer.ImportMatcher.Outcome.MoreToDo, store.lookAgain("playlists:file:x").let { matcher.run(0) })
    }

    @Test
    fun likedSongsOfTwoAppsStayApartAndNothingIsLostOnASecondImport() = runBlocking {
        fun backup(app: String, vararg tracks: ReadTrack) =
            ReadImport(ImportSource.AppBackup, sourceKey = "backup:$app", playlists = listOf(ReadPlaylist("liked", app, tracks.toList())))
        store.save(backup("one", known("a"), known("b")))
        store.save(backup("two", known("c")))
        store.save(backup("one", known("b"), known("d")))
        val lists = database.organiseDao.playlists().first().associate { it.playlist.name to order(it.playlist.id) }
        assertEquals(mapOf("one" to listOf("b", "d", "a"), "two" to listOf("c")), lists)
    }

    @Test
    fun aRestoredBackupReplacesTheOldFilesWhole() = runBlocking {
        val work = File(folder, "restore")
        val home = File(folder, "home").apply { mkdirs() }
        val path = File(home, "song.db").apply { writeText("old") }
        File(home, "song.db-wal").writeText("old")
        val settings = File(home, "datastore/${ShinyBackup.SETTINGS}")
        val mine = foreign(48, ShinyBackup.schemas.getValue(48)).readBytes()
        val ready = ShinyBackup.check(zip("song.db" to mine, ShinyBackup.SETTINGS to ByteArray(0)), work, ShinyBackup.schemas.keys.max()) as ShinyBackup.Checked.Ready
        val staged = ShinyBackup.stage(ready, path, settings)
        assertEquals("old", path.readText())
        ShinyBackup.install(staged, path, settings)
        assertFalse(File(home, "song.db-wal").exists())
        assertTrue(settings.exists())
        SQLiteDatabase.openDatabase(path.path, null, SQLiteDatabase.OPEN_READONLY).use { assertEquals(48, it.version) }
        assertEquals(setOf("song.db", "datastore"), home.list()!!.filterNot { it.endsWith("-journal") }.toSet())
    }

    @Test
    fun listeningThatOutlivesItsDatabaseDoesNotCrash() = runBlocking {
        store.save(history(ImportSource.Spotify) { played(track(known("a")), 1, at, 200_000) })
        assertEquals(1, ImportedListening.flow(database).first().at.size)
        internal.close()
        kotlinx.coroutines.delay(1_500)
    }

    @Test
    fun reachingForASongInTheLibraryNeedsNoSearch() = runBlocking {
        database.withTransaction { insert(SongEntity(id = "a0000000000", title = "One", duration = 200)) }
        store.save(list(ReadTrack.named("x", "", videoId = "a0000000000").copy(described = false)))
        assertEquals(ImportState.Matched.name, database.importDao.playlistTracks(gym()).single().state)
    }
}
