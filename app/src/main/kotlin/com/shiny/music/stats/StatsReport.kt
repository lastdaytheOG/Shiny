package com.shiny.music.stats

import androidx.compose.runtime.Immutable
import com.shiny.music.db.MusicDatabase
import com.shiny.music.db.entities.EventWithSong
import com.shiny.music.db.entities.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.transformLatest
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.temporal.TemporalAdjusters
import java.time.temporal.WeekFields
import java.util.Locale

enum class StatsPeriod { Today, Week, Month, Year, All }

@Immutable
class PeriodTotal(
    val period: StatsPeriod,
    val ms: Long,
    val songs: Int,
    val artists: Int = 0,
    val albums: Int = 0,
) {
    val minutes get() = ms / 60_000
}

@Immutable
data class PeriodTopSong(val song: Song, val listenedMs: Long, val plays: Int)

@Immutable
class HistoryPlay(val eventId: Long, val song: Song, val at: LocalDateTime)

@Immutable
class HistoryDay(val date: LocalDate, val ms: Long, val plays: List<HistoryPlay>) {
    val minutes get() = ms / 60_000
}

@Immutable
class ImportedShare(val ms: Map<StatsPeriod, Long>, val sources: List<String>, val estimated: Boolean)

@Immutable
class ListeningSummary(
    val totals: List<PeriodTotal>,
    val days: List<HistoryDay>,
    val topSongs: Map<StatsPeriod, List<PeriodTopSong>> = emptyMap(),
    val imported: ImportedShare? = null,
) {
    val isEmpty get() = days.isEmpty() && imported == null
}

private data class MutableSongTotal(
    val song: Song,
    var listenedMs: Long = 0L,
    var plays: Int = 0,
    var lastPlayed: LocalDateTime = LocalDateTime.MIN,
)

@OptIn(ExperimentalCoroutinesApi::class)
object StatsReport {
    private const val REFRESH_MS = 5_000L

    fun summary(database: MusicDatabase): Flow<ListeningSummary> =
        combine(PlayHistory.events(database), ImportedListening.flow(database), clock()) { events, imported, (today, live) ->
            summarise(events, today, live, imported)
        }
            .flowOn(Dispatchers.Default)

    private fun clock(): Flow<Pair<LocalDate, Map<Long, Long>>> =
        LiveListens.changes().transformLatest {
            if (LiveListens.hasActive()) {
                while (true) {
                    emit(LocalDate.now() to LiveListens.heard())
                    delay(REFRESH_MS)
                }
            } else {
                while (true) {
                    val now = LocalDateTime.now()
                    val today = now.toLocalDate()
                    emit(today to emptyMap())
                    val untilMidnight = Duration.between(now, today.plusDays(1).atStartOfDay())
                        .toMillis()
                        .coerceAtLeast(1_000L)
                    delay(untilMidnight)
                }
            }
        }.distinctUntilChanged()

    fun summarise(
        events: List<EventWithSong>,
        today: LocalDate,
        live: Map<Long, Long> = emptyMap(),
        imported: ImportedListening = ImportedListening.None,
    ): ListeningSummary {
        val weekStart = today.with(TemporalAdjusters.previousOrSame(WeekFields.of(Locale.getDefault()).firstDayOfWeek))
        val starts = mapOf(
            StatsPeriod.Today to today,
            StatsPeriod.Week to weekStart,
            StatsPeriod.Month to today.withDayOfMonth(1),
            StatsPeriod.Year to today.withDayOfYear(1),
            StatsPeriod.All to LocalDate.MIN,
        )
        val ms = HashMap<StatsPeriod, Long>()
        val songs = HashMap<StatsPeriod, HashSet<String>>()
        val artists = HashMap<StatsPeriod, HashSet<String>>()
        val albums = HashMap<StatsPeriod, HashSet<String>>()
        val topSongs = HashMap<StatsPeriod, HashMap<String, MutableSongTotal>>()
        val days = LinkedHashMap<LocalDate, MutableList<HistoryPlay>>()
        val seenInDay = HashMap<LocalDate, HashSet<String>>()
        val dayMs = HashMap<LocalDate, Long>()
        var lastDisplayedId: String? = null
        var lastDisplayedNameKey: String? = null

        events.sortedByDescending { it.event.timestamp }.forEach { e ->
            val date = e.event.timestamp.toLocalDate()
            val played = maxOf(e.event.playTime, live[e.event.id] ?: 0L, 0L)
            starts.forEach { (period, start) ->
                if (period == StatsPeriod.All || (!date.isBefore(start) && !date.isAfter(today))) {
                    ms.merge(period, played, Long::plus)
                    songs.getOrPut(period) { HashSet() }.add(e.song.id)
                    e.song.artists.asSequence()
                        .map { it.id }
                        .filter(String::isNotBlank)
                        .forEach { artists.getOrPut(period) { HashSet() }.add(it) }
                    e.song.album?.id?.takeIf(String::isNotBlank)?.let {
                        albums.getOrPut(period) { HashSet() }.add(it)
                    }
                    val songTotal = topSongs.getOrPut(period) { HashMap() }
                        .getOrPut(e.song.id) { MutableSongTotal(e.song) }
                    songTotal.listenedMs += played
                    songTotal.plays += 1
                    if (e.event.timestamp > songTotal.lastPlayed) songTotal.lastPlayed = e.event.timestamp
                }
            }
            val nameKey = e.song.song.title.trim().lowercase(Locale.ROOT) + "|" +
                e.song.artists.firstOrNull()?.name?.trim()?.lowercase(Locale.ROOT).orEmpty()
            val daySeen = seenInDay.getOrPut(date) { HashSet() }
            val isConsecutiveDuplicate = e.song.id == lastDisplayedId ||
                (e.song.song.title.isNotBlank() && nameKey == lastDisplayedNameKey)
            val isSameDayDuplicate = e.song.id in daySeen ||
                (e.song.song.title.isNotBlank() && nameKey in daySeen)
            if (!isConsecutiveDuplicate && !isSameDayDuplicate) {
                daySeen.add(e.song.id)
                if (e.song.song.title.isNotBlank()) daySeen.add(nameKey)
                days.getOrPut(date) { ArrayList() }.add(HistoryPlay(e.event.id, e.song, e.event.timestamp))
                lastDisplayedId = e.song.id
                lastDisplayedNameKey = nameKey
            }
            dayMs.merge(date, played, Long::plus)
        }

        val added = if (imported.isEmpty) null else imported.totals(starts, today)
        if (added != null) StatsPeriod.entries.forEach { period ->
            val extra = added[period]?.takeIf { it.tracks.isNotEmpty() } ?: return@forEach
            ms.merge(period, extra.ms, Long::plus)
            songs.getOrPut(period) { HashSet() }.addAll(extra.tracks)
            artists.getOrPut(period) { HashSet() }.apply {
                addAll(extra.artistIds)
                addAll(extra.artistNames)
            }
            albums.getOrPut(period) { HashSet() }.addAll(extra.albums)
            val into = topSongs.getOrPut(period) { HashMap() }
            extra.songs.forEach { (id, heard) ->
                val total = into.getOrPut(id) { MutableSongTotal(heard.song) }
                total.listenedMs += heard.ms
                total.plays += heard.plays
                val last = LocalDateTime.ofEpochSecond(Math.floorDiv(heard.last, 1000L), 0, ZoneOffset.UTC)
                if (last > total.lastPlayed) total.lastPlayed = last
            }
        }

        return ListeningSummary(
            imported = added?.let { totals ->
                ImportedShare(StatsPeriod.entries.associateWith { totals[it]?.ms ?: 0L }, imported.sources, imported.estimated)
            },
            totals = StatsPeriod.entries.map {
                PeriodTotal(
                    period = it,
                    ms = ms[it] ?: 0L,
                    songs = songs[it]?.size ?: 0,
                    artists = artists[it]?.size ?: 0,
                    albums = albums[it]?.size ?: 0,
                )
            },
            days = days.map { (date, plays) -> HistoryDay(date, dayMs[date] ?: 0L, plays) },
            topSongs = StatsPeriod.entries.associateWith { period ->
                topSongs[period].orEmpty().values
                    .sortedWith(
                        compareByDescending<MutableSongTotal> { it.listenedMs }
                            .thenByDescending { it.plays }
                            .thenByDescending { it.lastPlayed },
                    )
                    .take(10)
                    .map { PeriodTopSong(it.song, it.listenedMs, it.plays) }
            },
        )
    }
}
