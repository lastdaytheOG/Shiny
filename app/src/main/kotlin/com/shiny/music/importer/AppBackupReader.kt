package com.shiny.music.importer

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import java.io.File

object AppBackupReader {
    const val SHINY_KEY = "shiny"
    private val SKIPPED = setOf("LP_LIKED", "LP_DOWNLOADED")
    private val PLAIN_NAMES = setOf("backup", "song", "file", "document", "msf", "download")

    fun read(file: File, name: String): ReadImport {
        val db = try {
            SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.NO_LOCALIZED_COLLATORS) { }
        } catch (error: Exception) {
            throw ImportException("This backup can't be opened. It may be damaged.")
        }
        return try {
            db.use { read(it, name) }
        } catch (error: SQLiteException) {
            throw ImportException("This backup can't be read. It may be damaged.")
        }
    }

    private fun read(db: SQLiteDatabase, name: String): ReadImport {
        val song = db.columns("song")
        if (!song.containsAll(listOf("id", "title"))) throw ImportException("This backup isn't from a music app Shiny can read.")
        val artists = HashMap<String, ArrayList<ReadArtist>>()
        if (db.columns("song_artist_map").containsAll(listOf("songId", "artistId")) && "name" in db.columns("artist")) {
            val order = if ("position" in db.columns("song_artist_map")) "m.position" else "m.rowid"
            db.each("SELECT m.songId, a.id, a.name FROM song_artist_map m JOIN artist a ON a.id = m.artistId ORDER BY $order") {
                artists.getOrPut(it.getString(0)) { ArrayList(1) } += ReadArtist(it.getString(1)?.takeIf { id -> id.startsWith("UC") }, it.getString(2).orEmpty())
            }
        }
        fun column(name: String, otherwise: String = "NULL") = if (name in song) "s.`$name`" else otherwise
        val tracks = LinkedHashMap<String, ReadTrack>()
        db.each(
            "SELECT s.id, s.title, ${column("duration", "0")}, ${column("thumbnailUrl")}, ${column("albumId")}, ${column("albumName")}, " +
                "${column("explicit", "0")}, ${column("isLocal", "0")}, ${column("isVideo", "0")} FROM song s",
        ) {
            val id = it.getString(0) ?: return@each
            val local = it.getInt(7) == 1
            val by = artists[id].orEmpty()
            tracks[id] = ReadTrack(
                title = it.getString(1).orEmpty(),
                artists = by,
                album = it.getString(5)?.ifBlank { null },
                albumId = it.getString(4)?.takeIf { albumId -> !local && albumId.startsWith("MPRE") },
                seconds = it.getInt(2).coerceAtLeast(0),
                explicit = it.getInt(6) == 1,
                videoId = if (local) null else TrackKeys.youtubeId(id),
                cover = it.getString(3)?.takeIf { url -> url.startsWith("https://") },
                video = it.getInt(8) == 1,
                described = it.getString(1).orEmpty().isNotBlank() && by.isNotEmpty(),
            )
        }
        val playlists = ArrayList<ReadPlaylist>()
        fun songs(sql: String, vararg args: String): List<ReadTrack> = buildList { db.each(sql, *args) { tracks[it.getString(0)]?.let(::add) } }
        if ("liked" in song) {
            val order = if ("likedDate" in song) "likedDate DESC" else "rowid DESC"
            songs("SELECT id FROM song WHERE liked = 1 ORDER BY $order").takeIf { it.isNotEmpty() }
                ?.let { playlists += ReadPlaylist("liked", CsvTable.LIKED, it) }
        }
        val list = db.columns("playlist")
        if (list.containsAll(listOf("id", "name")) && db.columns("playlist_song_map").containsAll(listOf("playlistId", "songId", "position"))) {
            val shown = if ("bookmarkedAt" in list) "WHERE bookmarkedAt IS NOT NULL" else ""
            val cover = if ("thumbnailUrl" in list) "thumbnailUrl" else "NULL"
            val browse = if ("browseId" in list) "browseId" else "NULL"
            db.each("SELECT id, name, $cover, $browse FROM playlist $shown ORDER BY rowid") {
                val id = it.getString(0) ?: return@each
                if (id in SKIPPED || id.startsWith("SMART_PLAYLIST_")) return@each
                val inside = songs("SELECT songId FROM playlist_song_map WHERE playlistId = ? ORDER BY position, rowid", id)
                if (inside.isEmpty()) return@each
                playlists += ReadPlaylist(
                    id = id,
                    name = it.getString(1).orEmpty().ifBlank { "Playlist" },
                    tracks = inside,
                    cover = it.getString(2)?.takeIf { url -> url.startsWith("https://") },
                    browseId = it.getString(3)?.ifBlank { null },
                )
            }
        }
        val history = if (db.columns("event").containsAll(listOf("songId", "timestamp", "playTime"))) {
            val builder = ReadHistory.Builder()
            val at = HashMap<String, Int>()
            db.each("SELECT songId, timestamp, playTime FROM event ORDER BY timestamp") {
                val id = it.getString(0) ?: return@each
                val track = at[id] ?: tracks[id]?.let { known -> builder.track(known) }?.also { index -> at[id] = index } ?: return@each
                builder.played(track, it.getLong(1), it.getLong(1), it.getLong(2))
            }
            builder.build().takeIf { it.size > 0 }
        } else {
            null
        }
        val own = ShinyBackup.isShiny(db)
        val app = name.substringAfterLast('/').takeWhile { it.isLetter() || it == ' ' || it == '-' }.trim(' ', '-')
        val title = when {
            own -> "Shiny backup"
            app.length < 3 || app.lowercase() in PLAIN_NAMES -> ImportSource.AppBackup.label
            else -> app.replaceFirstChar(Char::uppercase)
        }
        return ReadImport(
            source = ImportSource.AppBackup,
            title = title,
            sourceKey = if (own) SHINY_KEY else "${ImportStore.BACKUP_KEY}:${title.lowercase()}",
            historyKey = if (own) SHINY_KEY else ImportStore.BACKUP_KEY,
            playlists = playlists,
            history = history,
        )
    }

    private fun SQLiteDatabase.columns(table: String): Set<String> = buildSet {
        runCatching { each("PRAGMA table_info(`$table`)") { add(it.getString(1)) } }
    }

    private inline fun SQLiteDatabase.each(sql: String, vararg args: String, block: (Cursor) -> Unit) {
        rawQuery(sql, args).use { while (it.moveToNext()) block(it) }
    }
}
