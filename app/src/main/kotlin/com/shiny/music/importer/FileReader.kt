package com.shiny.music.importer

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.shiny.music.organise.PlaylistBackupFile
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import timber.log.Timber
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.time.ZoneId
import java.util.UUID
import java.util.zip.ZipException
import java.util.zip.ZipFile
import javax.inject.Inject

class UnknownColumns(val table: CsvTable) : ImportException("Shiny can't tell which column holds the song and which the artist.")

enum class FileKind { Zip, Database, Json, Html, M3u, Table, Unknown }

object FileSniffer {
    fun kind(head: ByteArray, name: String): FileKind {
        if (head.size >= 4 && head[0] == 'P'.code.toByte() && head[1] == 'K'.code.toByte() && head[2].toInt() == 3) return FileKind.Zip
        if (head.decodeToString().startsWith("SQLite format 3")) return FileKind.Database
        val text = text(head).trimStart('\uFEFF', ' ', '\n', '\r', '\t')
        val extension = name.substringAfterLast('.', "").lowercase()
        return when {
            text.startsWith("{") || text.startsWith("[") -> FileKind.Json
            text.startsWith("#EXTM3U", ignoreCase = true) || extension == "m3u" || extension == "m3u8" -> FileKind.M3u
            text.startsWith("<") -> FileKind.Html
            head.any { it.toInt() == 0 } && !utf16(head) -> FileKind.Unknown
            text.any { it == ',' || it == ';' || it == '\t' } -> FileKind.Table
            else -> FileKind.Unknown
        }
    }

    fun text(bytes: ByteArray): String = when {
        bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte() -> String(bytes, Charsets.UTF_16LE)
        bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte() -> String(bytes, Charsets.UTF_16BE)
        else -> bytes.decodeToString()
    }

    private fun utf16(head: ByteArray) =
        head.size >= 2 && ((head[0] == 0xFF.toByte() && head[1] == 0xFE.toByte()) || (head[0] == 0xFE.toByte() && head[1] == 0xFF.toByte()))
}

class FileReader(private val work: File, private val zone: ZoneId = ZoneId.systemDefault()) {
    private val spotify = SpotifyHistoryReader(zone)
    private var spotifySeen = false
    private val accountLists = ArrayList<ReadPlaylist>()
    private val fileLists = ArrayList<ReadPlaylist>()
    private val found = ArrayList<ReadImport>()
    private var watchPage = false
    private var fileName = ""

    fun add(file: File, name: String) {
        if (fileName.isEmpty()) fileName = name.substringBeforeLast('.')
        when (kindOf(file, name)) {
            FileKind.Zip -> zip(file, name)
            FileKind.Database -> found += AppBackupReader.read(file, name)
            FileKind.Json -> if (!json(name) { file.inputStream() }) throw unknown()
            FileKind.Html -> html(file.inputStream().use { it.head() }.decodeToString())
            FileKind.M3u -> list(name, readText(file.length(), file.inputStream()))
            FileKind.Table -> table(name, readText(file.length(), file.inputStream()), strict = true)
            FileKind.Unknown -> throw unknown()
        }
    }

    fun result(): List<ReadImport> {
        val history = spotify.build()
        if (history != null || accountLists.isNotEmpty()) {
            found += ReadImport(ImportSource.Spotify, playlists = accountLists.toList(), history = history)
        }
        if (fileLists.isNotEmpty()) {
            found += ReadImport(ImportSource.File, title = fileName, sourceKey = "file:$fileName", playlists = fileLists.toList())
        }
        val useful = found.filterNot { it.isEmpty }
        if (useful.isEmpty()) {
            throw ImportException(
                when {
                    watchPage -> TAKEOUT_HTML
                    spotifySeen -> "This export has no songs that were played for at least 30 seconds."
                    else -> NOTHING
                },
            )
        }
        return if (watchPage) useful.map { if (it.source == ImportSource.YouTubeMusic || it.source == ImportSource.File) it.copy(note = TAKEOUT_HTML) else it } else useful
    }

    private fun zip(file: File, name: String) {
        val archive = try {
            ZipFile(file)
        } catch (error: ZipException) {
            throw ImportException("This ZIP file is damaged or incomplete. Download it again.")
        }
        archive.use { zip ->
            val entries = zip.entries().asSequence().filterNot { it.isDirectory || it.name.startsWith("__MACOSX") }.take(MAX_ENTRIES).toList()
            val database = entries.filter { it.name.endsWith(".db", ignoreCase = true) }.maxByOrNull { it.size }
            if (database != null) {
                val copy = File(work, "${UUID.randomUUID()}.db")
                try {
                    zip.getInputStream(database).use { input -> copy.outputStream().use { input.copyLimited(it, MAX_DATABASE) } }
                    if (kindOf(copy, copy.name) != FileKind.Database) throw unknown()
                    found += AppBackupReader.read(copy, name)
                } finally {
                    work.listFiles { child -> child.name.startsWith(copy.name) }?.forEach { it.delete() }
                }
                return
            }
            for (entry in entries) {
                val short = entry.name.substringAfterLast('/')
                when (short.substringAfterLast('.', "").lowercase()) {
                    "json" -> json(short) { zip.getInputStream(entry) }
                    "csv", "tsv", "txt" -> table(short, readText(entry.size, zip.getInputStream(entry)), strict = false)
                    "m3u", "m3u8" -> list(short, readText(entry.size, zip.getInputStream(entry)))
                    "html" -> html(zip.getInputStream(entry).use { it.head() }.decodeToString())
                }
            }
        }
    }

    private fun json(name: String, open: () -> InputStream): Boolean {
        val head = open().use { it.head() }.decodeToString()
        val compact = head.filterNot(Char::isWhitespace)
        return try {
            when {
                "\"ms_played\"" in head && "\"ts\"" in head -> open().use(spotify::full).also { spotifySeen = true }
                "\"msPlayed\"" in head && "\"endTime\"" in head -> open().use(spotify::recent).also { spotifySeen = true }
                "\"app\":\"bitchord\"" in compact -> open().use(BitChordBackupReader::read)?.let { found += ReadImport(ImportSource.BitChord, history = it) }
                "\"format\":\"${PlaylistBackupFile.FORMAT}\"" in compact -> shiny(PlaylistBackupFile.decode(open().use { it.readBytes() }.decodeToString()))
                "\"titleUrl\"" in head && "\"header\"" in head ->
                    open().use { WatchHistoryReader.read(it, zone) }?.let { found += ReadImport(ImportSource.YouTubeMusic, history = it) }
                compact.startsWith("{\"playlists\":[") -> accountLists += open().use(SpotifyAccountFiles::playlists)
                compact.startsWith("{\"tracks\":[") -> open().use(SpotifyAccountFiles::library)?.let(accountLists::add)
                else -> return false
            }
            true
        } catch (error: SerializationException) {
            Timber.w(error, "unreadable export %s", name)
            throw ImportException("$name is damaged or incomplete. Download it again.")
        }
    }

    private fun shiny(file: PlaylistBackupFile) {
        val songs = file.songs.associateBy { it.id }
        val lists = file.playlists.filter { it.smart == null }.map { list ->
            ReadPlaylist(
                id = list.id,
                name = list.name,
                cover = list.cover,
                browseId = list.browseId,
                tracks = list.songs.mapNotNull(songs::get).map { song ->
                    ReadTrack(
                        title = song.title,
                        artists = song.artists.map { ReadArtist(it.id.takeIf { id -> id.startsWith("UC") }, it.name) },
                        album = song.album,
                        albumId = song.albumId,
                        seconds = song.seconds.coerceAtLeast(0),
                        explicit = song.explicit,
                        videoId = song.id.takeUnless { song.local }?.let(TrackKeys::youtubeId),
                        cover = song.cover,
                        video = song.video,
                    )
                },
            )
        }
        found += ReadImport(ImportSource.File, title = "Shiny playlists", sourceKey = AppBackupReader.SHINY_KEY, playlists = lists)
    }

    private fun table(name: String, text: String, strict: Boolean) {
        val table = CsvTable.parse(text, listName(name))
        when {
            table == null -> if (strict) throw unknown()
            table.readable -> fileLists += table.read().filter { it.tracks.isNotEmpty() }
            strict -> throw UnknownColumns(table)
        }
    }

    private fun list(name: String, text: String) {
        M3uFile.parse(text, listName(name))?.let(fileLists::add)
    }

    private fun html(head: String) {
        watchPage = watchPage || "mdl-" in head || "outer-cell" in head || "watch" in head
    }

    private fun listName(name: String) = name.substringBeforeLast('.').removeSuffix("-videos").replace('_', ' ').trim().ifEmpty { "Playlist" }

    private fun readText(size: Long, stream: InputStream): String = stream.use {
        if (size > MAX_TEXT) throw ImportException("This file is too big to be a playlist.")
        val out = java.io.ByteArrayOutputStream()
        it.copyLimited(out, MAX_TEXT)
        FileSniffer.text(out.toByteArray())
    }

    private fun kindOf(file: File, name: String) = FileSniffer.kind(file.inputStream().use { it.head() }, name)

    private fun unknown() = ImportException(NOTHING)

    companion object {
        private const val HEAD = 16_384
        private const val MAX_TEXT = 40L * 1024 * 1024
        private const val MAX_DATABASE = 2L * 1024 * 1024 * 1024
        private const val MAX_ENTRIES = 5_000
        const val NOTHING = "Shiny can't find playlists or listening history in this file."
        const val TAKEOUT_HTML = "The YouTube history in this export is a web page. In Google Takeout, choose JSON as the history format and export it again."

        private fun InputStream.head(): ByteArray {
            val buffer = ByteArray(HEAD)
            var size = 0
            while (size < HEAD) {
                val read = read(buffer, size, HEAD - size)
                if (read < 0) break
                size += read
            }
            return buffer.copyOf(size)
        }

        fun InputStream.copyLimited(out: OutputStream, limit: Long) {
            val buffer = ByteArray(64 * 1024)
            var total = 0L
            while (true) {
                val read = read(buffer)
                if (read < 0) return
                total += read
                if (total > limit) throw ImportException("This file is too big to import.")
                out.write(buffer, 0, read)
            }
        }
    }
}

class ImportFiles @Inject constructor(@ApplicationContext private val context: Context) {
    suspend fun read(uris: List<Uri>): List<ReadImport> = withContext(Dispatchers.IO) {
        val folder = File(context.cacheDir, "import").apply {
            deleteRecursively()
            mkdirs()
        }
        try {
            val reader = FileReader(folder)
            uris.forEachIndexed { index, uri ->
                val copy = File(folder, "picked$index")
                val stream = context.contentResolver.openInputStream(uri) ?: throw ImportException("This file can't be opened.")
                stream.use { input -> copy.outputStream().use { with(FileReader) { input.copyLimited(it, MAX_FILE) } } }
                reader.add(copy, nameOf(uri))
                copy.delete()
            }
            reader.result()
        } catch (error: CancellationException) {
            throw error
        } catch (error: ImportException) {
            throw error
        } catch (error: OutOfMemoryError) {
            throw ImportException("This file is too big for this phone to read at once.")
        } catch (error: Exception) {
            Timber.w(error, "import file unreadable")
            throw ImportException("This file can't be read. It may be damaged.")
        } finally {
            folder.deleteRecursively()
        }
    }

    private fun nameOf(uri: Uri): String =
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
        }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/') ?: "file"

    private companion object {
        const val MAX_FILE = 3L * 1024 * 1024 * 1024
    }
}
