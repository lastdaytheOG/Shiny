package com.shiny.music.importer

import com.shiny.music.db.entities.PlayTiming
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.DecodeSequenceMode
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.decodeToSequence
import java.io.InputStream
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

@Serializable
private data class SpotifyStream(
    val ts: String? = null,
    @SerialName("ms_played") val msPlayed: Long = 0,
    @SerialName("master_metadata_track_name") val track: String? = null,
    @SerialName("master_metadata_album_artist_name") val artist: String? = null,
    @SerialName("master_metadata_album_album_name") val album: String? = null,
    @SerialName("spotify_track_uri") val uri: String? = null,
)

@Serializable
private data class SpotifyRecentStream(
    val endTime: String? = null,
    val artistName: String? = null,
    val trackName: String? = null,
    val msPlayed: Long = 0,
)

@Serializable
private data class SpotifyListTrack(
    val trackName: String? = null,
    val artistName: String? = null,
    val albumName: String? = null,
    val trackUri: String? = null,
)

@Serializable
private data class SpotifyListItem(val track: SpotifyListTrack? = null)

@Serializable
private data class SpotifyList(val name: String? = null, val items: List<SpotifyListItem> = emptyList())

@Serializable
private data class SpotifyLists(val playlists: List<SpotifyList> = emptyList())

@Serializable
private data class SpotifyLibraryTrack(val artist: String? = null, val album: String? = null, val track: String? = null, val uri: String? = null)

@Serializable
private data class SpotifyLibrary(val tracks: List<SpotifyLibraryTrack> = emptyList())

@Serializable
private data class WatchedBy(val name: String? = null)

@Serializable
private data class Watched(
    val header: String? = null,
    val title: String? = null,
    val titleUrl: String? = null,
    val subtitles: List<WatchedBy> = emptyList(),
    val time: String? = null,
)

@Serializable
private data class BitChordDay(val ms: Long = 0, val plays: Int = 0)

@Serializable
private data class BitChordTrack(
    val id: String = "",
    val title: String = "",
    val artist: String = "",
    val album: String? = null,
    val albumId: String? = null,
    val artistId: String? = null,
    val art: String? = null,
    val ms: Long = 0,
    val plays: Int = 0,
    val days: Map<String, BitChordDay> = emptyMap(),
    val podcast: Boolean = false,
)

@Serializable
private data class BitChordMonth(val month: String = "", val tracks: List<BitChordTrack> = emptyList())

@Serializable
private data class BitChordFile(val app: String = "", val listening: List<BitChordMonth> = emptyList())

private val json = Json {
    ignoreUnknownKeys = true
    isLenient = true
    coerceInputValues = true
    explicitNulls = false
}

@OptIn(ExperimentalSerializationApi::class)
class SpotifyHistoryReader(private val zone: ZoneId) {
    private val builder = ReadHistory.Builder()
    private var records = 0
    private val minutes = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

    fun full(input: InputStream) = json.decodeToSequence<SpotifyStream>(input, DecodeSequenceMode.ARRAY_WRAPPED).forEach { row ->
        val at = row.ts?.let { runCatching { Instant.parse(it) }.getOrNull() }
        add(row.track, row.artist, row.album, TrackKeys.spotifyId(row.uri), at, row.msPlayed)
    }

    fun recent(input: InputStream) = json.decodeToSequence<SpotifyRecentStream>(input, DecodeSequenceMode.ARRAY_WRAPPED).forEach { row ->
        val at = row.endTime?.let { runCatching { LocalDateTime.parse(it.take(16), minutes).toInstant(ZoneOffset.UTC) }.getOrNull() }
        add(row.trackName, row.artistName, null, null, at, row.msPlayed)
    }

    private fun add(title: String?, artist: String?, album: String?, id: String?, at: Instant?, ms: Long) {
        if (title.isNullOrBlank() || artist.isNullOrBlank() || at == null) return
        records++
        if (ms < ReadHistory.MIN_PLAY_MS) return
        val minute = Math.floorDiv(at.epochSecond, 60L)
        val track = builder.track(ReadTrack.named(title, artist, album, spotifyId = id), TrackKeys.of(title, artist))
        builder.played(track, minute, ReadHistory.wallMs(Instant.ofEpochSecond(minute * 60), zone), ms)
    }

    fun build(): ReadHistory? = if (records == 0) null else builder.build()
}

@OptIn(ExperimentalSerializationApi::class)
object SpotifyAccountFiles {
    fun playlists(input: InputStream): List<ReadPlaylist> =
        json.decodeFromStream<SpotifyLists>(input).playlists.mapIndexedNotNull { index, list ->
            val name = list.name?.trim().orEmpty().ifEmpty { "Playlist ${index + 1}" }
            val tracks = list.items.mapNotNull { it.track }.mapNotNull { named(it.trackName, it.artistName, it.albumName, it.trackUri) }
            tracks.takeIf { it.isNotEmpty() }?.let { ReadPlaylist(id = name, name = name, tracks = it) }
        }

    fun library(input: InputStream): ReadPlaylist? {
        val tracks = json.decodeFromStream<SpotifyLibrary>(input).tracks.mapNotNull { named(it.track, it.artist, it.album, it.uri) }
        return tracks.takeIf { it.isNotEmpty() }?.let { ReadPlaylist(id = CsvTable.LIKED, name = "Spotify Liked Songs", tracks = it) }
    }

    private fun named(title: String?, artist: String?, album: String?, uri: String?): ReadTrack? =
        if (title.isNullOrBlank() || artist.isNullOrBlank()) null else ReadTrack.named(title, artist, album, spotifyId = TrackKeys.spotifyId(uri))
}

@OptIn(ExperimentalSerializationApi::class)
object WatchHistoryReader {
    private const val USUAL_SONG_MS = 210_000L

    private class Seen(val videoId: String, val title: String, val artist: String, val at: Instant)

    fun read(input: InputStream, zone: ZoneId): ReadHistory? {
        val seen = ArrayList<Seen>()
        json.decodeToSequence<Watched>(input, DecodeSequenceMode.ARRAY_WRAPPED).forEach { row ->
            if (row.header != "YouTube Music") return@forEach
            val videoId = TrackKeys.youtubeId(row.titleUrl) ?: return@forEach
            val at = row.time?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: return@forEach
            seen += Seen(videoId, row.title.orEmpty().removePrefix("Watched ").trim(), row.subtitles.firstOrNull()?.name.orEmpty().removeSuffix(" - Topic"), at)
        }
        if (seen.isEmpty()) return null
        seen.sortBy { it.at }
        val builder = ReadHistory.Builder(estimated = true)
        seen.forEachIndexed { index, play ->
            val gap = seen.getOrNull(index + 1)?.let { it.at.toEpochMilli() - play.at.toEpochMilli() } ?: USUAL_SONG_MS
            if (gap < ReadHistory.MIN_PLAY_MS) return@forEachIndexed
            val track = builder.track(ReadTrack.named(play.title.ifEmpty { play.videoId }, play.artist, videoId = play.videoId).copy(described = false))
            builder.played(track, Math.floorDiv(play.at.epochSecond, 60L), ReadHistory.wallMs(play.at, zone), minOf(gap, USUAL_SONG_MS))
        }
        return builder.build()
    }
}

@OptIn(ExperimentalSerializationApi::class)
object BitChordBackupReader {
    fun read(input: InputStream): ReadHistory? {
        val file = json.decodeFromStream<BitChordFile>(input)
        if (file.app != "bitchord") return null
        val builder = ReadHistory.Builder()
        for (bucket in file.listening) {
            val month = runCatching { YearMonth.parse(bucket.month) }.getOrNull() ?: continue
            for (entry in bucket.tracks) {
                if (entry.podcast || entry.title.isBlank()) continue
                val track = builder.track(
                    ReadTrack(
                        title = entry.title,
                        artists = listOf(ReadArtist(entry.artistId?.takeIf { it.startsWith("UC") }, entry.artist)),
                        album = entry.album?.ifBlank { null },
                        albumId = entry.albumId?.ifBlank { null },
                        videoId = TrackKeys.youtubeId(entry.id),
                        cover = entry.art?.takeIf { it.startsWith("https://") },
                        described = entry.artist.isNotBlank(),
                    ),
                )
                var ms = entry.ms
                var plays = entry.plays
                entry.days.forEach { (day, heard) ->
                    val date = runCatching { LocalDate.parse(day) }.getOrNull() ?: return@forEach
                    ms -= heard.ms
                    plays -= heard.plays
                    builder.played(track, ReadHistory.dayKey(date), ReadHistory.noon(date), heard.ms, heard.plays.coerceAtLeast(0), PlayTiming.DAY)
                }
                if (ms > 0 && (plays > 0 || entry.days.isEmpty())) {
                    builder.played(track, ReadHistory.monthKey(month), ReadHistory.noon(month.atDay(15)), ms, plays.coerceAtLeast(0), PlayTiming.MONTH)
                }
            }
        }
        return builder.build()
    }
}
