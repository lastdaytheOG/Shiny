package com.shiny.music.stats

import com.shiny.music.db.MusicDatabase
import com.shiny.music.db.entities.PlayTiming
import com.shiny.music.db.entities.Song
import com.shiny.music.utils.reportException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import java.time.LocalDate
import java.util.Locale

class HeardTrack(val key: String, val song: Song?, val artistName: String)

class ImportedListening(
    val tracks: List<HeardTrack>,
    val track: IntArray,
    val at: LongArray,
    val ms: LongArray,
    val plays: IntArray,
    val timing: ByteArray,
    val sources: List<String> = emptyList(),
    val estimated: Boolean = false,
) {
    val isEmpty: Boolean get() = at.isEmpty()

    fun day(index: Int): Long = Math.floorDiv(at[index], DAY_MS)

    fun hour(index: Int): Int = if (timing[index].toInt() == PlayTiming.EXACT) (Math.floorMod(at[index], DAY_MS) / HOUR_MS).toInt() else -1

    fun byMonth(index: Int): Boolean = timing[index].toInt() == PlayTiming.MONTH

    @Volatile
    private var summed: ImportedTotals? = null

    fun totals(starts: Map<StatsPeriod, LocalDate>, today: LocalDate): ImportedTotals {
        summed?.let { if (it.today == today && it.starts == starts) return it }
        return ImportedTotals.of(this, starts, today).also { summed = it }
    }

    companion object {
        const val DAY_MS = 86_400_000L
        private const val HOUR_MS = 3_600_000L
        val None = ImportedListening(emptyList(), IntArray(0), LongArray(0), LongArray(0), IntArray(0), ByteArray(0))

        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        private var source: MusicDatabase? = null
        private var shared: Flow<ImportedListening>? = null

        @OptIn(ExperimentalCoroutinesApi::class)
        @Synchronized
        fun flow(database: MusicDatabase): Flow<ImportedListening> {
            shared?.let { if (source === database) return it }
            source = database
            val dao = database.importDao
            return combine(dao.historyVersion().distinctUntilChanged(), dao.histories()) { _, batches -> batches }
                .conflate()
                .map { batches ->
                    if (batches.isEmpty()) None else read(database, batches.map { it.title }, batches.any { it.estimated })
                }
                .catch { error ->
                    reportException(error)
                    emit(None)
                }
                .shareIn(scope, SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000, replayExpirationMillis = 0), replay = 1)
                .also { shared = it }
        }

        private suspend fun read(database: MusicDatabase, sources: List<String>, estimated: Boolean): ImportedListening {
            val rows = database.importDao.heardTracks()
            val songs = rows.mapNotNull { it.songId }.distinct().chunked(500).flatMap { database.getSongsByIds(it) }.associateBy { it.id }
            val indexOf = HashMap<Long, Int>(rows.size * 2)
            val tracks = rows.mapIndexed { index, row ->
                indexOf[row.id] = index
                val song = row.songId?.let(songs::get)
                HeardTrack(song?.id ?: "${row.title}|${row.artist}".lowercase(Locale.ROOT), song, row.artist)
            }
            val plays = database.importDao.allPlays().filter { it.trackId in indexOf }
            return ImportedListening(
                tracks = tracks,
                track = IntArray(plays.size) { indexOf.getValue(plays[it].trackId) },
                at = LongArray(plays.size) { plays[it].at },
                ms = LongArray(plays.size) { plays[it].playTime },
                plays = IntArray(plays.size) { plays[it].plays },
                timing = ByteArray(plays.size) { plays[it].timing.toByte() },
                sources = sources,
                estimated = estimated,
            )
        }
    }
}

class ImportedTotals(
    val today: LocalDate,
    val starts: Map<StatsPeriod, LocalDate>,
    private val periods: Map<StatsPeriod, Period>,
) {
    class Song(val song: com.shiny.music.db.entities.Song, var ms: Long = 0, var plays: Int = 0, var last: Long = Long.MIN_VALUE)

    class Period {
        var ms = 0L
        val tracks = HashSet<String>()
        val artistIds = HashSet<String>()
        val artistNames = HashSet<String>()
        val albums = HashSet<String>()
        val songs = HashMap<String, Song>()
    }

    operator fun get(period: StatsPeriod): Period? = periods[period]

    companion object {
        fun of(heard: ImportedListening, starts: Map<StatsPeriod, LocalDate>, today: LocalDate): ImportedTotals {
            val periods = StatsPeriod.entries.associateWith { Period() }
            val end = today.toEpochDay()
            val from = StatsPeriod.entries.associateWith { starts.getValue(it).let { date -> if (date == LocalDate.MIN) Long.MIN_VALUE else date.toEpochDay() } }
            val named = HashSet<String>()
            heard.tracks.forEach { track -> track.song?.artists?.forEach { named += it.name.trim().lowercase(Locale.ROOT) } }
            for (i in heard.at.indices) {
                val day = heard.day(i)
                val track = heard.tracks[heard.track[i]]
                StatsPeriod.entries.forEach { period ->
                    if (period != StatsPeriod.All && (day < from.getValue(period) || day > end)) return@forEach
                    if (heard.byMonth(i) && (period == StatsPeriod.Today || period == StatsPeriod.Week)) return@forEach
                    val into = periods.getValue(period)
                    into.ms += heard.ms[i]
                    into.tracks += track.key
                    val song = track.song
                    if (song == null) {
                        track.artistName.trim().lowercase(Locale.ROOT).takeIf { it.isNotEmpty() && it !in named }?.let(into.artistNames::add)
                    } else {
                        song.artists.forEach { if (it.id.isNotBlank()) into.artistIds += it.id }
                        song.album?.id?.takeIf(String::isNotBlank)?.let(into.albums::add)
                        val total = into.songs.getOrPut(song.id) { Song(song) }
                        total.ms += heard.ms[i]
                        total.plays += heard.plays[i]
                        if (heard.at[i] > total.last) total.last = heard.at[i]
                    }
                }
            }
            return ImportedTotals(today, starts, periods)
        }
    }
}
