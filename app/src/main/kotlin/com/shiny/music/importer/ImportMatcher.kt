package com.shiny.music.importer

import com.music.innertube.YouTube
import com.music.innertube.models.SongItem
import com.shiny.music.db.MusicDatabase
import com.shiny.music.db.entities.ImportTrack
import com.shiny.music.db.entities.Song
import com.shiny.music.models.toMediaMetadata
import com.shiny.music.spotifyimport.SpotifyMatchCache
import com.shiny.music.spotifyimport.isTransientNetworkFailure
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import kotlin.math.abs

interface SongSearch {
    suspend fun songs(query: String): List<SongItem>
    suspend fun videos(query: String): List<SongItem>
    suspend fun byIds(ids: List<String>): List<SongItem>
}

class YouTubeSongSearch @Inject constructor() : SongSearch {
    override suspend fun songs(query: String) = find(query, YouTube.SearchFilter.FILTER_SONG)
    override suspend fun videos(query: String) = find(query, YouTube.SearchFilter.FILTER_VIDEO)
    override suspend fun byIds(ids: List<String>) = YouTube.queue(videoIds = ids).getOrThrow()

    private suspend fun find(query: String, filter: YouTube.SearchFilter) =
        YouTube.search(query, filter).getOrThrow().items.filterIsInstance<SongItem>().distinctBy { it.id }
}

class SongFinder(private val search: SongSearch) {
    suspend fun find(wanted: WantedSong): SongMatch {
        val lead = leadArtist(wanted.artist)
        val query = listOf(lead, wanted.title).filter { it.isNotBlank() }.joinToString(" ")
        if (query.isBlank()) return SongMatch.None
        val pool = LinkedHashMap<String, SongItem>()
        search.songs(query).forEach { pool.putIfAbsent(it.id, it) }
        var match = SongMatcher.match(wanted, pool.values.toList())
        if (match is SongMatch.Sure) return match
        if (!wanted.album.isNullOrBlank()) {
            search.songs("$query ${wanted.album}").forEach { pool.putIfAbsent(it.id, it) }
            match = SongMatcher.match(wanted, pool.values.toList())
            if (match is SongMatch.Sure) return match
        }
        search.videos(query).forEach { pool.putIfAbsent(it.id, it) }
        return SongMatcher.match(wanted, pool.values.toList())
    }

    companion object {
        private val separators = Regex("\\s*[,;/]\\s*|\\s+(?:feat\\.?|ft\\.?|featuring|with|x|&)\\s+", RegexOption.IGNORE_CASE)

        fun leadArtist(artist: String): String = separators.split(artist.trim(), 2).first().ifBlank { artist.trim() }
    }
}

class ImportMatcher(
    private val database: MusicDatabase,
    private val store: ImportStore,
    private val spotifyMatches: SpotifyMatchCache,
    private val search: SongSearch,
) {
    @Inject
    constructor(database: MusicDatabase, store: ImportStore, spotifyMatches: SpotifyMatchCache, search: YouTubeSongSearch) :
        this(database, store, spotifyMatches, search as SongSearch)

    sealed interface Outcome {
        data object Done : Outcome
        data object MoreToDo : Outcome
        data object TryLater : Outcome
    }

    suspend fun run(untilMs: Long, now: () -> Long = System::currentTimeMillis): Outcome {
        val finder = SongFinder(search)
        val local = localSongs()
        val troubles = AtomicInteger(0)
        while (now() < untilMs) {
            val batch = database.importDao.pending(BATCH)
            if (batch.isEmpty()) {
                store.finishHistories()
                return Outcome.Done
            }
            val (known, unknown) = batch.partition { it.videoId != null }
            val described = try {
                byId(known.mapNotNull { it.videoId })
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                if (error.isTransientNetworkFailure()) return Outcome.TryLater
                emptyMap()
            }
            val direct = known.mapNotNull { track ->
                described[track.videoId]?.let { Resolution.Found(track.id, it.toMediaMetadata(), listOf(it.toOption())) }
            }
            store.apply(direct)
            val toFind = unknown + known.filter { it.videoId !in described }
            for (chunk in toFind.chunked(CHUNK)) {
                if (now() >= untilMs) return Outcome.MoreToDo
                val results = resolve(chunk, finder, local, troubles)
                store.apply(results.filterNotNull())
                if (results.any { it == null } || troubles.get() >= MAX_TROUBLES) return Outcome.TryLater
            }
        }
        return Outcome.MoreToDo
    }

    private suspend fun byId(ids: List<String>): Map<String, SongItem> =
        ids.distinct().chunked(ID_CHUNK).flatMap { search.byIds(it) }.associateBy { it.id }

    private suspend fun resolve(
        tracks: List<ImportTrack>,
        finder: SongFinder,
        local: Map<String, List<Song>>,
        troubles: AtomicInteger,
    ): List<Resolution?> = coroutineScope {
        val gate = Semaphore(AT_ONCE)
        val shared = tracks.groupBy { TrackKeys.of(it.title, it.artist) + it.seconds }
        shared.values.map { same ->
            async { gate.withPermit { val first = one(same.first(), finder, local, troubles); same.map { track -> first?.on(track.id) } } }
        }.awaitAll().flatten()
    }

    private suspend fun one(track: ImportTrack, finder: SongFinder, local: Map<String, List<Song>>, troubles: AtomicInteger): Resolution? {
        cached(track)?.let { return Resolution.Found(track.id, it.toMediaMetadata(), emptyList()) }
        onDevice(track, local)?.let { return Resolution.Found(track.id, it.toMediaMetadata(), emptyList()) }
        if (track.title.isBlank()) return Resolution.Nothing(track.id)
        return try {
            val match = finder.find(track.wanted())
            troubles.set(0)
            when (match) {
                is SongMatch.Sure -> Resolution.Found(track.id, match.song.toMediaMetadata(), match.options.map { it.toOption() })
                is SongMatch.Unsure -> Resolution.Unsure(track.id, match.options.map { it.toOption() })
                SongMatch.None -> Resolution.Nothing(track.id)
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            if (error.isTransientNetworkFailure()) return null
            troubles.incrementAndGet()
            if (track.attempts + 1 >= MAX_ATTEMPTS) Resolution.Nothing(track.id) else Resolution.Failed(track.id)
        }
    }

    private suspend fun cached(track: ImportTrack): Song? {
        if (track.playlistId == null || !spotifyMatches.isChecked(track.trackKey)) return null
        return spotifyMatches.get(track.trackKey)?.let { database.getSongsByIds(listOf(it)).firstOrNull() }
    }

    private suspend fun localSongs(): Map<String, List<Song>> =
        database.localSongs().first().groupBy { TrackKeys.of(it.song.title, "") }

    private fun onDevice(track: ImportTrack, local: Map<String, List<Song>>): Song? {
        if (local.isEmpty() || track.artist.isBlank() || track.seconds <= 0) return null
        return local[TrackKeys.of(track.title, "")].orEmpty().firstOrNull { song ->
            abs(song.song.duration - track.seconds) <= 2 &&
                song.artists.joinToString(", ") { it.name }.equals(track.artist, ignoreCase = true)
        }
    }

    private fun Resolution.on(id: Long): Resolution = when (this) {
        is Resolution.Found -> copy(trackId = id)
        is Resolution.Unsure -> copy(trackId = id)
        is Resolution.Nothing -> copy(trackId = id)
        is Resolution.Failed -> copy(trackId = id)
    }

    private companion object {
        const val BATCH = 200
        const val CHUNK = 40
        const val ID_CHUNK = 50
        const val AT_ONCE = 4
        const val MAX_ATTEMPTS = 3
        const val MAX_TROUBLES = 8
    }
}
