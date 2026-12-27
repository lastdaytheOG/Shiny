package com.shiny.music.importer

import androidx.compose.runtime.Immutable

@Immutable
data class CsvColumns(val title: Int, val artist: Int) {
    val complete: Boolean get() = title >= 0 && artist >= 0 && title != artist
}

class CsvTable private constructor(private val rows: List<List<String>>, private val header: List<String>?, private val name: String) {
    private val width = rows.maxOfOrNull { it.size } ?: 0
    private val titleAt = find("track name", "trackname", "title", "song title", "song name", "song", "track", "name")
    private val artistAt = find("artist name(s)", "artist name", "artistname", "artist names", "artists", "artist", "creator", "performer")
    private val albumAt = find("album", "album name", "album title")
    private val listAt = find("playlist name", "playlistname", "playlist")
    private val typeAt = find("type")
    private val videoAt = find("video id", "videoid", "youtube id", "youtube video id", "song url", "youtube url")
    private val spotifyAt = find("spotify - id", "spotify id", "track uri", "spotify uri", "spotify track uri", "uri")
    private val coverAt = find("thumbnail", "thumbnail url", "cover")
    private val millisAt = find("duration (ms)", "track duration (ms)", "duration_ms", "duration ms")
    private val lengthAt = find("duration", "length", "time")
    private val explicitAt = find("explicit")

    val columns = CsvColumns(titleAt, artistAt)
    val readable: Boolean get() = columns.complete || videoAt >= 0

    val columnNames: List<String> = (0 until width).map { at ->
        header?.getOrNull(at)?.ifBlank { null } ?: rows.firstOrNull()?.getOrNull(at)?.ifBlank { null } ?: "Column ${at + 1}"
    }

    val guess: CsvColumns
        get() = if (columns.complete) columns else {
            val title = titleAt.takeIf { it >= 0 } ?: (0 until width).firstOrNull { it != artistAt } ?: 0
            CsvColumns(title, artistAt.takeIf { it >= 0 } ?: (0 until width).firstOrNull { it != title } ?: -1)
        }

    fun read(chosen: CsvColumns = columns): List<ReadPlaylist> {
        val lists = LinkedHashMap<String, ArrayList<ReadTrack>>()
        for (row in rows) {
            fun cell(at: Int) = row.getOrNull(at)?.trim().orEmpty()
            val list = when {
                cell(typeAt).equals("Favorite", ignoreCase = true) -> LIKED
                listAt >= 0 -> cell(listAt).ifEmpty { if (typeAt >= 0) LIKED else name }
                else -> name
            }
            val tracks = lists.getOrPut(list) { ArrayList() }
            val videoId = TrackKeys.youtubeId(cell(videoAt))
            val title = cell(chosen.title)
            val artist = cell(chosen.artist).split(';').map { it.trim() }.filter { it.isNotEmpty() }
            if (title.isEmpty() && videoId == null) continue
            tracks += ReadTrack(
                title = title.ifEmpty { videoId.orEmpty() },
                artists = artist.map { ReadArtist(null, it) },
                album = cell(albumAt).ifEmpty { null },
                seconds = cell(millisAt).toDoubleOrNull()?.let { (it / 1000).toInt() } ?: seconds(cell(lengthAt)),
                explicit = cell(explicitAt).equals("true", ignoreCase = true),
                videoId = videoId,
                spotifyId = TrackKeys.spotifyId(cell(spotifyAt)) ?: cell(spotifyAt).takeIf { it.length == 22 && it.all(Char::isLetterOrDigit) },
                cover = cell(coverAt).takeIf { it.startsWith("https://") },
                described = title.isNotEmpty() && artist.isNotEmpty(),
            )
        }
        return lists.map { (name, tracks) -> ReadPlaylist(id = name, name = name, tracks = tracks) }
    }

    private fun find(vararg names: String): Int {
        val known = header?.map(::plain) ?: return -1
        return names.firstNotNullOfOrNull { wanted -> known.indexOf(wanted).takeIf { it >= 0 } } ?: -1
    }

    companion object {
        const val LIKED = "Liked Songs"
        private val spaces = Regex("[\\s_]+")

        private fun plain(name: String) = name.trim().lowercase().replace(spaces, " ")

        private val KNOWN = setOf(
            "track name", "trackname", "title", "song title", "song name", "song", "track", "name", "artist name(s)", "artist name",
            "artistname", "artists", "artist", "album", "album name", "playlist name", "video id", "track uri", "uri", "isrc",
        )

        fun parse(text: String, name: String): CsvTable? {
            val rows = CsvReader.rows(text)
            if (rows.isEmpty()) return null
            val hasHeader = rows.first().any { plain(it) in KNOWN }
            val body = if (hasHeader) rows.drop(1) else rows
            if (body.isEmpty() && !hasHeader) return null
            if (!hasHeader && rows.maxOf { it.size } < 2) return null
            return CsvTable(body, rows.first().takeIf { hasHeader }, name)
        }

        fun seconds(text: String): Int {
            val parts = text.split(':').map { it.trim().toDoubleOrNull() ?: return 0 }
            val total = when (parts.size) {
                1 -> if (parts[0] > 10_000) parts[0] / 1000 else parts[0]
                2 -> parts[0] * 60 + parts[1]
                3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
                else -> 0.0
            }
            return total.toInt().coerceAtLeast(0)
        }
    }
}

object M3uFile {
    fun parse(text: String, name: String): ReadPlaylist? {
        val tracks = ArrayList<ReadTrack>()
        var title: String? = null
        var artist = ""
        var length = 0
        var listName = name
        for (raw in text.removePrefix("\uFEFF").lineSequence()) {
            val line = raw.trim()
            when {
                line.isEmpty() -> Unit
                line.startsWith("#PLAYLIST:", ignoreCase = true) -> line.substringAfter(':').trim().takeIf { it.isNotEmpty() }?.let { listName = it }
                line.startsWith("#EXTINF:", ignoreCase = true) -> {
                    val info = line.substringAfter(':')
                    val label = info.substringAfter(',', "").trim()
                    length = info.takeWhile { it.isDigit() }.toIntOrNull() ?: 0
                    val split = label.split(" - ", limit = 2)
                    title = split.last().trim()
                    artist = if (split.size == 2) split[0].trim() else ""
                }
                line.startsWith("#") -> Unit
                else -> {
                    val videoId = TrackKeys.youtubeId(line)
                    val file = decoded(line).substringAfterLast('/').substringAfterLast('\\').substringBeforeLast('.')
                        .replace(Regex("^\\d{1,3}[ ._-]+(?=\\S)"), "")
                    val named = title ?: file.substringAfter(" - ").trim()
                    val by = if (title != null) artist else file.substringBefore(" - ", "").trim()
                    if (named.isNotEmpty() || videoId != null) {
                        tracks += ReadTrack(
                            title = named.ifEmpty { videoId.orEmpty() },
                            artists = by.split(';').map { it.trim() }.filter { it.isNotEmpty() }.map { ReadArtist(null, it) },
                            seconds = length,
                            videoId = videoId,
                            described = named.isNotEmpty() && by.isNotEmpty() && title != null,
                        )
                    }
                    title = null
                    artist = ""
                    length = 0
                }
            }
        }
        return tracks.takeIf { it.isNotEmpty() }?.let { ReadPlaylist(id = listName, name = listName, tracks = it) }
    }

    private fun decoded(line: String) = if ('%' in line) runCatching { java.net.URLDecoder.decode(line.replace("+", "%2B"), "UTF-8") }.getOrDefault(line) else line
}
