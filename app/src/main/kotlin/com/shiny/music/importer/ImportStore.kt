package com.shiny.music.importer

import com.music.innertube.models.SongItem
import com.shiny.music.db.MusicDatabase
import com.shiny.music.db.entities.ImportBatch
import com.shiny.music.db.entities.ImportState
import com.shiny.music.db.entities.ImportTrack
import com.shiny.music.db.entities.ImportedPlay
import com.shiny.music.db.entities.PlayTiming
import com.shiny.music.db.entities.PlaylistEntity
import com.shiny.music.db.entities.PlaylistSongMap
import com.shiny.music.db.entities.Song
import com.shiny.music.models.MediaMetadata
import com.shiny.music.models.toMediaMetadata
import com.shiny.music.spotifyimport.SpotifyMatchCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

data class SavedImport(
    val batchIds: List<String>,
    val playlists: Int,
    val alreadyThere: Int,
)

sealed interface Resolution {
    val trackId: Long

    data class Found(override val trackId: Long, val song: MediaMetadata, val options: List<ImportOption>) : Resolution
    data class Unsure(override val trackId: Long, val options: List<ImportOption>) : Resolution
    data class Nothing(override val trackId: Long) : Resolution
    data class Failed(override val trackId: Long) : Resolution
}

@Singleton
class ImportStore @Inject constructor(
    private val database: MusicDatabase,
    private val spotifyMatches: SpotifyMatchCache,
) {
    private val writing = Mutex()

    suspend fun save(
        read: ReadImport,
        playlists: List<ReadPlaylist> = read.playlists,
        withHistory: Boolean = true,
        localId: (ReadPlaylist) -> String = { playlistIdFor(read.sourceKey, it.id) },
        mirror: Boolean = false,
    ): SavedImport = withContext(Dispatchers.IO) {
        writing.withLock {
            val batches = ArrayList<String>(2)
            var saved = 0
            var there = 0
            val wanted = playlists.filter { it.tracks.isNotEmpty() }
            if (wanted.isNotEmpty()) {
                val batchId = "playlists:${read.sourceKey}"
                val known = knownSongs(wanted.flatMap { it.tracks })
                val taken = HashSet<String>()
                wanted.forEach { playlist ->
                    if (playlist.browseId != null && database.playlistByBrowseId(playlist.browseId).first() != null) {
                        there++
                    } else {
                        var id = localId(playlist)
                        var copy = 2
                        while (!taken.add(id)) id = playlistIdFor(read.sourceKey, "${playlist.id}#${copy++}")
                        savePlaylist(batchId, read, playlist, id, known, mirror)
                        saved++
                    }
                }
                if (saved > 0) batches += batchId
            }
            if (withHistory) {
                read.history?.takeIf { it.size > 0 }?.let { batches += saveHistory(read, it) }
            }
            spotifyMatches.save()
            SavedImport(batches, saved, there)
        }
    }

    private suspend fun knownSongs(tracks: List<ReadTrack>): Map<String, Song> {
        val ids = tracks.mapNotNullTo(HashSet()) { it.videoId ?: it.spotifyId?.let(spotifyMatches::get) }
        return ids.chunked(500).flatMap { database.getSongsByIds(it) }.associateBy { it.id }
    }

    private suspend fun savePlaylist(
        batchId: String,
        read: ReadImport,
        playlist: ReadPlaylist,
        playlistId: String,
        known: Map<String, Song>,
        mirror: Boolean,
    ) {
        database.withTransaction {
            val now = LocalDateTime.now()
            val existing = getPlaylistByIdBlocking(playlistId)?.playlist
            val entity = existing?.copy(
                name = if (mirror) playlist.name else existing.name,
                bookmarkedAt = existing.bookmarkedAt ?: now,
                lastUpdateTime = now,
                thumbnailUrl = playlist.cover ?: existing.thumbnailUrl,
                isEditable = true,
            ) ?: PlaylistEntity(
                id = playlistId,
                name = playlist.name,
                bookmarkedAt = now,
                lastUpdateTime = now,
                thumbnailUrl = playlist.cover,
                isEditable = true,
            )
            if (existing == null) insert(entity) else update(entity)
            importDao.upsert(batch(batchId, read, history = false))

            val before = importDao.playlistTracks(playlistId)
            val decided = HashMap<String, ArrayDeque<ImportTrack>>()
            before.filter { it.state != ImportState.Pending.name }.forEach { decided.getOrPut(it.trackKey) { ArrayDeque() }.addLast(it) }
            val arrived = playlist.tracks.mapIndexed { position, track ->
                val old = decided[track.key]?.removeFirstOrNull()
                val songId = when {
                    old != null -> null
                    track.videoId != null -> track.videoId.takeIf { it in known || track.described }
                    else -> track.spotifyId?.let { trusted(track, known) }
                }
                if (songId != null && songId !in known) insert(track.toMetadata())
                ImportTrack(
                    batchId = batchId,
                    playlistId = playlistId,
                    trackKey = track.key,
                    position = position,
                    title = track.title,
                    artist = track.artist,
                    album = track.album,
                    seconds = track.seconds,
                    explicit = track.explicit,
                    videoId = track.videoId,
                    state = old?.state ?: (if (songId != null) ImportState.Matched else ImportState.Pending).name,
                    songId = old?.songId ?: songId,
                    options = old?.options,
                )
            }
            val kept = if (mirror) emptyList() else {
                val counts = arrived.groupingBy { it.trackKey }.eachCount().toMutableMap()
                before.filter { old ->
                    val left = counts[old.trackKey] ?: 0
                    if (left > 0) counts[old.trackKey] = left - 1
                    left == 0
                }.mapIndexed { index, old -> old.copy(id = 0, batchId = batchId, position = arrived.size + index) }
            }
            val rows = arrived + kept
            val maps = importDao.playlistMaps(playlistId)
            val mine = PlaylistOrder.slots(maps.map { it.id to it.songId }, before.placed())
            val arriving = rows.placed().map { it.first }
            val inside = arriving.toHashSet()
            val own = if (mirror && before.isEmpty()) emptyList() else mine.filter { it.position == null && it.songId !in inside }.map { it.songId }
            importDao.deletePlaylistTracks(playlistId)
            importDao.insertTracks(rows)
            importDao.clearMaps(playlistId)
            val order = arriving + own
            importDao.insertMaps(order.mapIndexed { index, songId -> PlaylistSongMap(playlistId = playlistId, songId = songId, position = index) })
            importDao.deleteEmptyBatches()
        }
    }

    private fun trusted(track: ReadTrack, known: Map<String, Song>): String? {
        val spotifyId = track.spotifyId ?: return null
        val videoId = spotifyMatches.get(spotifyId) ?: return null
        val song = known[videoId] ?: return null
        if (spotifyMatches.isChecked(spotifyId)) return videoId
        val same = SongMatcher.agrees(track.wanted(), song.toMediaMetadata())
        if (same) spotifyMatches.put(spotifyId, videoId) else spotifyMatches.forget(spotifyId)
        return videoId.takeIf { same }
    }

    private suspend fun saveHistory(read: ReadImport, history: ReadHistory): String {
        val batchId = "history:${read.historyKey}"
        val known = knownSongs(history.tracks)
        val wallNow = ReadHistory.wallMs(Instant.now(), ZoneId.systemDefault())
        database.withTransaction {
            importDao.upsert(batch(batchId, read, history = true, estimated = history.estimated))
            val ids = importDao.historyTracks(batchId).associateTo(HashMap()) { it.trackKey to it.id }
            val fresh = history.tracks.filter { it.historyKey !in ids }.distinctBy { it.historyKey }
            fresh.chunked(CHUNK).forEach { chunk ->
                val inserted = importDao.insertTracks(
                    chunk.mapIndexed { index, track ->
                        val songId = if (track.videoId != null) track.videoId.takeIf { it in known || track.described } else trusted(track, known)
                        if (songId != null && songId !in known) insert(track.toMetadata())
                        ImportTrack(
                            batchId = batchId,
                            trackKey = track.historyKey,
                            position = index,
                            title = track.title,
                            artist = track.artist,
                            album = track.album,
                            seconds = track.seconds,
                            explicit = track.explicit,
                            videoId = track.videoId,
                            state = (if (songId != null) ImportState.Matched else ImportState.Idle).name,
                            songId = songId,
                        )
                    },
                )
                chunk.forEachIndexed { index, track -> ids[track.historyKey] = inserted[index] }
            }
            val rowOf = LongArray(history.tracks.size) { ids.getValue(history.tracks[it].historyKey) }
            val before = HashMap<Pair<Long, Long>, Pair<Long, Int>>()
            importDao.playKeys(batchId).forEach { before[it.trackId to it.playKey] = it.playTime to it.plays }
            val pending = ArrayList<ImportedPlay>(CHUNK)
            history.forEach { track, key, at, ms, plays, timing ->
                val old = before[rowOf[track] to key]
                if (old == null || ms > old.first || plays > old.second) {
                    pending += ImportedPlay(rowOf[track], key, at, maxOf(ms, old?.first ?: 0L), maxOf(plays, old?.second ?: 0), timing)
                    if (pending.size == CHUNK) {
                        importDao.insertPlays(pending)
                        pending.clear()
                    }
                }
            }
            if (pending.isNotEmpty()) importDao.insertPlays(pending)
            settle(batchId, history.estimated, wallNow)
            importDao.historySources().filter { it.id != batchId }.forEach { settleOverlap(it.id, wallNow) }
            importDao.queueHistory(batchId, MAX_HISTORY_MATCHES)
            importDao.deleteEmptyBatches()
            importDao.touch(listOf(batchId))
        }
        return batchId
    }

    private val ReadTrack.historyKey: String get() = videoId ?: TrackKeys.of(title, artist)

    private fun MusicDatabase.settle(batchId: String, estimated: Boolean, wallNow: Long) {
        removeOverlap(batchId)
        if (estimated) importDao.timedTracks(batchId).forEach { importDao.capPlays(it.id, it.seconds * 1000L) }
        recount(batchId, wallNow)
    }

    private fun MusicDatabase.settleOverlap(batchId: String, wallNow: Long) {
        if (removeOverlap(batchId) > 0) recount(batchId, wallNow)
    }

    private fun MusicDatabase.recount(batchId: String, wallNow: Long) {
        importDao.recount(batchId)
        importDao.deleteUnplayed(batchId)
        val weights = HashMap<Long, Double>()
        importDao.plays(batchId).forEach { weights.merge(it.trackId, ReadHistory.weight(it.plays, it.at, wallNow), Double::plus) }
        weights.forEach { (id, weight) -> importDao.setWeight(id, weight) }
    }

    private fun MusicDatabase.removeOverlap(batchId: String): Int {
        val mine = importDao.playRefs(batchId)
        if (mine.isEmpty()) return 0
        val batches = importDao.historySources().map { it.id }
        val stronger = batches.filter { rank(it) < rank(batchId) || (rank(it) == rank(batchId) && it < batchId) }
        val index = PlayOverlap.Index()
        importDao.countedPlays(mine.minOf { it.at } - PlayOverlap.NEAR_MS, mine.maxOf { it.at } + PlayOverlap.NEAR_MS)
            .forEach { index.add(it.songId, it.at, PlayTiming.EXACT) }
        stronger.forEach { other -> importDao.playRefs(other).forEach { index.add(it.songId, it.at, it.timing) } }
        val doubled = mine.filter { index.covers(it.songId, it.at, it.timing) }
        doubled.forEach { importDao.deletePlay(it.trackId, it.playKey) }
        return doubled.size
    }

    private fun rank(batchId: String): Int = when (batchId.removePrefix("history:")) {
        AppBackupReader.SHINY_KEY, BACKUP_KEY -> 0
        ImportSource.BitChord.name -> 1
        ImportSource.Spotify.name -> 2
        else -> 3
    }

    suspend fun apply(results: List<Resolution>) = withContext(Dispatchers.IO) {
        if (results.isEmpty()) return@withContext
        writing.withLock {
            database.withTransaction {
                val placed = LinkedHashMap<String, ArrayList<PlaylistOrder.Slot>>()
                val histories = HashSet<String>()
                results.forEach { result ->
                    val track = importDao.track(result.trackId)?.takeIf { it.state == ImportState.Pending.name } ?: return@forEach
                    when (result) {
                        is Resolution.Found -> {
                            insert(result.song)
                            describe(track, result.song)
                            importDao.resolve(track.id, ImportState.Matched.name, result.song.id, encode(result.options))
                            val playlistId = track.playlistId
                            if (playlistId != null) {
                                placed.getOrPut(playlistId) { ArrayList() } += PlaylistOrder.Slot(null, result.song.id, track.position)
                            } else {
                                histories += track.batchId
                                recountTrack(track, result.song.duration)
                            }
                            remember(track, result.song.id)
                        }
                        is Resolution.Unsure -> importDao.resolve(track.id, ImportState.Check.name, null, encode(result.options))
                        is Resolution.Nothing -> importDao.resolve(track.id, ImportState.Missing.name, null, null)
                        is Resolution.Failed -> importDao.failed(track.id)
                    }
                }
                placed.forEach { (playlistId, slots) -> place(playlistId, slots) }
                if (histories.isNotEmpty()) importDao.touch(histories.toList())
            }
            spotifyMatches.save()
        }
    }

    suspend fun finishHistories() = withContext(Dispatchers.IO) {
        writing.withLock {
            val wallNow = ReadHistory.wallMs(Instant.now(), ZoneId.systemDefault())
            database.withTransaction { importDao.historySources().forEach { settleOverlap(it.id, wallNow) } }
        }
    }

    private fun MusicDatabase.recountTrack(track: ImportTrack, seconds: Int) {
        if (seconds <= 0 || importDao.batch(track.batchId)?.estimated != true) return
        importDao.capPlays(track.id, seconds * 1000L)
        importDao.recountTrack(track.id)
    }

    private fun MusicDatabase.describe(track: ImportTrack, song: MediaMetadata) {
        val exact = track.videoId == song.id
        if (!exact && track.seconds > 0) return
        importDao.describe(
            id = track.id,
            title = if (exact) song.title else track.title,
            artist = if (exact) song.artists.joinToString(", ") { it.name }.ifEmpty { track.artist } else track.artist,
            seconds = song.duration.coerceAtLeast(0),
        )
    }

    private fun remember(track: ImportTrack, songId: String) {
        if (track.trackKey.length == SPOTIFY_ID_LENGTH && track.trackKey.all(Char::isLetterOrDigit)) spotifyMatches.put(track.trackKey, songId)
    }

    private fun MusicDatabase.place(playlistId: String, added: List<PlaylistOrder.Slot>) {
        val placed = importDao.playlistTracks(playlistId).placed().toMutableList()
        added.forEach { slot -> placed.remove(slot.songId to slot.position) }
        val maps = importDao.playlistMaps(playlistId)
        val slots = PlaylistOrder.slots(maps.map { it.id to it.songId }, placed)
        val next = PlaylistOrder.insert(slots, added)
        val positions = maps.associate { it.id to it.position }
        val fresh = ArrayList<PlaylistSongMap>()
        next.forEachIndexed { index, slot ->
            val mapId = slot.mapId
            if (mapId == null) fresh += PlaylistSongMap(playlistId = playlistId, songId = slot.songId, position = index)
            else if (positions[mapId] != index) importDao.setMapPosition(mapId, index)
        }
        importDao.insertMaps(fresh)
    }

    suspend fun choose(trackId: Long, option: ImportOption) = withContext(Dispatchers.IO) {
        writing.withLock {
            database.withTransaction { choose(trackId, option)?.let { importDao.touch(listOf(it)) } }
            spotifyMatches.save()
        }
    }

    suspend fun chooseAll(batchId: String) = withContext(Dispatchers.IO) {
        writing.withLock {
            database.withTransaction {
                importDao.tracksNow(batchId, ImportState.Check.name).forEach { track ->
                    decode(track.options).firstOrNull()?.let { choose(track.id, it) }
                }
                importDao.touch(listOf(batchId))
            }
            spotifyMatches.save()
        }
    }

    private fun MusicDatabase.choose(trackId: Long, option: ImportOption): String? {
        val track = importDao.track(trackId) ?: return null
        if (track.state == ImportState.Matched.name && track.songId == option.id) return null
        insert(option.toMetadata())
        val options = (listOf(option) + decode(track.options)).distinctBy { it.id }.take(SongMatcher.MAX_OPTIONS)
        val old = track.songId.takeIf { track.state == ImportState.Matched.name }
        val playlistId = track.playlistId
        val swapped = if (old != null && playlistId != null) {
            val placed = importDao.playlistTracks(playlistId).placed()
            PlaylistOrder.slots(importDao.playlistMaps(playlistId).map { it.id to it.songId }, placed)
                .firstOrNull { it.songId == old && it.position == track.position }?.mapId
        } else {
            null
        }
        importDao.resolve(track.id, ImportState.Matched.name, option.id, encode(options))
        remember(track, option.id)
        if (playlistId == null) {
            recountTrack(track, option.seconds)
            return track.batchId
        }
        if (swapped != null) importDao.setMapSong(swapped, option.id)
        else place(playlistId, listOf(PlaylistOrder.Slot(null, option.id, track.position)))
        return null
    }

    suspend fun leaveOut(trackId: Long) = withContext(Dispatchers.IO) {
        writing.withLock { database.withTransaction { importDao.setState(trackId, ImportState.Dismissed.name) } }
    }

    suspend fun lookAgain(batchId: String) = withContext(Dispatchers.IO) {
        writing.withLock { database.withTransaction { importDao.restate(batchId, ImportState.Missing.name, ImportState.Pending.name) } }
    }

    suspend fun remove(batchId: String) = withContext(Dispatchers.IO) {
        writing.withLock { database.withTransaction { importDao.deleteBatch(batchId) } }
    }

    suspend fun remapSong(oldId: String, newId: String) = withContext(Dispatchers.IO) {
        writing.withLock { database.withTransaction { importDao.remapSong(oldId, newId) } }
    }

    private fun List<ImportTrack>.placed(): List<Pair<String, Int>> =
        mapNotNull { track -> track.songId?.takeIf { track.state == ImportState.Matched.name }?.let { it to track.position } }

    private fun batch(id: String, read: ReadImport, history: Boolean, estimated: Boolean = false): ImportBatch {
        val old = database.importDao.batch(id)
        return ImportBatch(
            id = id,
            source = read.source.name,
            title = read.title,
            createdAt = System.currentTimeMillis(),
            history = history,
            estimated = estimated,
            revision = old?.revision ?: 0,
        )
    }

    companion object {
        const val BACKUP_KEY = "backup"
        private const val CHUNK = 1000
        private const val MAX_HISTORY_MATCHES = 3000
        private const val SPOTIFY_ID_LENGTH = 22
        private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
        private val optionList = ListSerializer(ImportOption.serializer())

        fun encode(options: List<ImportOption>): String? = if (options.isEmpty()) null else json.encodeToString(optionList, options)

        fun decode(text: String?): List<ImportOption> = text?.let { runCatching { json.decodeFromString(optionList, it) }.getOrNull() }.orEmpty()
    }
}

object PlayOverlap {
    const val NEAR_MS = 10 * 60_000L
    private const val DAY_MS = 86_400_000L

    class Index {
        private val exact = HashMap<String, HashSet<Long>>()
        private val times = HashMap<String, ArrayList<Long>>()
        private val days = HashMap<String, HashSet<Long>>()

        fun add(songId: String, at: Long, timing: Int) {
            when (timing) {
                PlayTiming.EXACT -> {
                    exact.getOrPut(songId) { HashSet() } += Math.floorDiv(at, NEAR_MS)
                    times.getOrPut(songId) { ArrayList() } += at
                }
                PlayTiming.DAY -> days.getOrPut(songId) { HashSet() } += Math.floorDiv(at, DAY_MS)
            }
        }

        fun covers(songId: String, at: Long, timing: Int): Boolean {
            if (timing != PlayTiming.EXACT) return false
            if (days[songId]?.contains(Math.floorDiv(at, DAY_MS)) == true) return true
            val slot = Math.floorDiv(at, NEAR_MS)
            val near = exact[songId] ?: return false
            if (slot !in near && slot - 1 !in near && slot + 1 !in near) return false
            return times[songId].orEmpty().any { abs(it - at) <= NEAR_MS }
        }
    }
}

fun ReadTrack.wanted() = WantedSong(title, artist, album, seconds, explicit)

fun ImportTrack.wanted() = WantedSong(title, artist, album, seconds, explicit)

fun ReadTrack.toMetadata() = MediaMetadata(
    id = requireNotNull(videoId),
    title = title,
    artists = artists.filter { it.name.isNotBlank() }.map { MediaMetadata.Artist(it.id, it.name) },
    duration = seconds.takeIf { it > 0 } ?: -1,
    thumbnailUrl = cover ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg",
    album = if (albumId != null && album != null) MediaMetadata.Album(albumId, album) else null,
    explicit = explicit,
    musicVideoType = if (video) "MUSIC_VIDEO_TYPE_OMV" else null,
)

fun ImportOption.toMetadata() = MediaMetadata(
    id = id,
    title = title,
    artists = artists.mapIndexed { index, name -> MediaMetadata.Artist(artistIds.getOrNull(index), name) },
    duration = seconds.takeIf { it > 0 } ?: -1,
    thumbnailUrl = cover,
    album = if (albumId != null && album != null) MediaMetadata.Album(albumId, album) else null,
    explicit = explicit,
    musicVideoType = videoType,
)

fun SongItem.toOption() = ImportOption(
    id = id,
    title = title,
    artists = artists.map { it.name },
    artistIds = artists.map { it.id },
    album = album?.name,
    albumId = album?.id,
    seconds = duration ?: 0,
    cover = toMediaMetadata().thumbnailUrl,
    explicit = explicit,
    videoType = musicVideoType,
)
