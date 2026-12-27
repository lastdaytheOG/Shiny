package com.shiny.music.importer

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable
import java.io.IOException

enum class ImportSource(val label: String) {
    Spotify("Spotify"),
    AppleMusic("Apple Music"),
    Deezer("Deezer"),
    YouTubeMusic("YouTube Music"),
    BitChord("BitChord"),
    AppBackup("Another music app"),
    File("File"),
}

open class ImportException(message: String) : IOException(message)

data class ReadArtist(val id: String?, val name: String)

data class ReadTrack(
    val title: String,
    val artists: List<ReadArtist>,
    val album: String? = null,
    val albumId: String? = null,
    val seconds: Int = 0,
    val explicit: Boolean = false,
    val videoId: String? = null,
    val spotifyId: String? = null,
    val cover: String? = null,
    val video: Boolean = false,
    val described: Boolean = true,
) {
    val artist: String get() = artists.joinToString(", ") { it.name }
    val key: String get() = videoId ?: spotifyId ?: TrackKeys.of(title, artist)

    companion object {
        fun named(title: String, artist: String, album: String? = null, seconds: Int = 0, videoId: String? = null, spotifyId: String? = null, cover: String? = null, explicit: Boolean = false) =
            ReadTrack(title.trim(), listOf(ReadArtist(null, artist.trim())), album?.trim()?.ifEmpty { null }, null, seconds, explicit, videoId, spotifyId, cover)
    }
}

data class ReadPlaylist(
    val id: String,
    val name: String,
    val tracks: List<ReadTrack>,
    val cover: String? = null,
    val browseId: String? = null,
    val note: String? = null,
)

data class ReadImport(
    val source: ImportSource,
    val title: String = source.label,
    val sourceKey: String = source.name,
    val historyKey: String = sourceKey,
    val playlists: List<ReadPlaylist> = emptyList(),
    val history: ReadHistory? = null,
    val note: String? = null,
) {
    val isEmpty: Boolean get() = playlists.all { it.tracks.isEmpty() } && (history == null || history.size == 0)
}

@Immutable
@Serializable
data class ImportOption(
    val id: String,
    val title: String,
    val artists: List<String>,
    val artistIds: List<String?> = emptyList(),
    val album: String? = null,
    val albumId: String? = null,
    val seconds: Int = 0,
    val cover: String? = null,
    val explicit: Boolean = false,
    val videoType: String? = null,
) {
    val artist: String get() = artists.joinToString(", ")
}

object TrackKeys {
    private val spaces = Regex("\\s+")

    fun of(title: String, artist: String): String = "${plain(title)}|${plain(artist)}"

    private fun plain(text: String) = text.trim().lowercase().replace(spaces, " ")

    fun youtubeId(text: String?): String? {
        val value = text?.trim().orEmpty()
        if (value.isEmpty()) return null
        if (value.length == 11 && value.all(::isIdChar)) return value
        val host = value.substringAfter("://", "").substringBefore('/').lowercase()
        val id = when {
            host == "youtu.be" -> value.substringAfter("youtu.be/").takeWhile(::isIdChar)
            host == "youtube.com" || host.endsWith(".youtube.com") -> Regex("[?&]v=([A-Za-z0-9_-]+)").find(value)?.groupValues?.get(1)
            else -> null
        }
        return id?.takeIf { it.length == 11 }
    }

    fun spotifyId(text: String?): String? {
        val value = text?.trim().orEmpty()
        val id = when {
            value.startsWith("spotify:track:") -> value.removePrefix("spotify:track:")
            "open.spotify.com" in value && "/track/" in value -> value.substringAfter("/track/")
            else -> return null
        }.takeWhile { it.isLetterOrDigit() }
        return id.takeIf { it.length == 22 }
    }

    private fun isIdChar(c: Char) = c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c == '-' || c == '_'
}

fun playlistIdFor(source: String, id: String): String {
    var hash = -3750763034362895579L
    "$source\u0000$id".forEach { hash = (hash xor it.code.toLong()) * 1099511628211L }
    var left = hash ushr 1
    val letters = ('a'..'z') + ('A'..'Z')
    return "LP" + buildString { repeat(10) { append(letters[(left % 52).toInt()]); left /= 52 } }
}
