package com.shiny.music.stats

import androidx.compose.runtime.Immutable
import com.shiny.music.db.entities.EventWithSong
import com.shiny.music.db.entities.Song
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale

enum class RecapSpan(val unit: ChronoUnit) { Week(ChronoUnit.WEEKS), Month(ChronoUnit.MONTHS), Year(ChronoUnit.YEARS) }

@Immutable
data class RecapPeriod(val span: RecapSpan, val start: LocalDate) {
    val end: LocalDate get() = start.plus(1, span.unit)
    val key: String get() = "${span.name}_$start"
    val previous: RecapPeriod get() = RecapPeriod(span, start.minus(1, span.unit))

    operator fun contains(date: LocalDate): Boolean = !date.isBefore(start) && date.isBefore(end)

    companion object {
        fun of(span: RecapSpan, date: LocalDate, firstDay: DayOfWeek): RecapPeriod = RecapPeriod(
            span,
            when (span) {
                RecapSpan.Week -> date.with(TemporalAdjusters.previousOrSame(firstDay))
                RecapSpan.Month -> date.withDayOfMonth(1)
                RecapSpan.Year -> date.withDayOfYear(1)
            },
        )

        fun parse(key: String?): RecapPeriod? = runCatching {
            val (span, start) = key.orEmpty().split('_', limit = 2)
            RecapPeriod(RecapSpan.valueOf(span), LocalDate.parse(start))
        }.getOrNull()
    }
}

@Immutable
class RecapSong(val song: Song, val ms: Long, val plays: Int)

@Immutable
class RecapArtist(val id: String?, val name: String, val photo: String?, val ms: Long, val songs: Int, val topSong: Song, val covers: List<String>)

@Immutable
class RecapCell(val date: LocalDate, val ms: Long, val standout: Song?, val ahead: Boolean)

@Immutable
class RecapHour(val hour: Int, val ms: Long, val standout: Song?)

@Immutable
class RecapRepeat(val song: Song, val date: LocalDate, val plays: Int)

@Immutable
class RecapSummary(val period: RecapPeriod, val ms: Long, val songs: Int, val covers: List<String>)

enum class RecapChapter { Open, Days, Clock, Artist, Guess, Song, Repeat, New, Card }

@Immutable
class RecapReport(
    val period: RecapPeriod,
    val ms: Long,
    val songCount: Int,
    val artistCount: Int,
    val topSongs: List<RecapSong>,
    val topArtists: List<RecapArtist>,
    val cells: List<RecapCell>,
    val hours: List<RecapHour>,
    val repeat: RecapRepeat?,
    val newSongs: List<RecapSong>,
    val change: Int?,
    val firstHeard: LocalDate?,
) {
    val minutes: Long get() = ms / 60_000
    val busiest: RecapCell? = cells.filter { it.ms > 0 }.maxByOrNull { it.ms }
    val peak: RecapHour? = hours.filter { it.ms > 0 }.maxByOrNull { it.ms }
    val guess: List<Song> = guessFrom(topSongs, period)

    val chapters: List<RecapChapter> = RecapChapter.entries.filter { chapter ->
        when (chapter) {
            RecapChapter.Open, RecapChapter.Card -> true
            RecapChapter.Days -> cells.count { it.ms > 0 } >= 3
            RecapChapter.Clock -> ms >= 60 * 60_000L && hours.count { it.ms > 0 } >= 3
            RecapChapter.Artist -> topArtists.isNotEmpty()
            RecapChapter.Guess -> guess.isNotEmpty()
            RecapChapter.Song -> topSongs.isNotEmpty()
            RecapChapter.Repeat -> repeat != null
            RecapChapter.New -> newSongs.size >= 3
        }
    }

    fun songFor(chapter: RecapChapter): Song? = when (chapter) {
        RecapChapter.Open -> (topSongs.getOrNull(1) ?: topSongs.firstOrNull())?.song
        RecapChapter.Days -> busiest?.standout
        RecapChapter.Clock -> peak?.standout
        RecapChapter.Artist -> topArtists.firstOrNull()?.topSong
        RecapChapter.Guess -> null
        RecapChapter.Song, RecapChapter.Card -> topSongs.firstOrNull()?.song
        RecapChapter.Repeat -> repeat?.song
        RecapChapter.New -> newSongs.firstOrNull()?.song
    }

    private companion object {
        fun guessFrom(top: List<RecapSong>, period: RecapPeriod): List<Song> {
            val choices = top.filter { !it.song.thumbnailUrl.isNullOrBlank() }.distinctBy { it.song.thumbnailUrl }.take(4)
            if (choices.size < 4 || choices[0] !== top[0] || choices[0].plays <= choices[1].plays) return emptyList()
            return choices.map { it.song }.shuffled(kotlin.random.Random(period.start.toEpochDay() * 31 + period.span.ordinal))
        }
    }
}

object Recap {
    const val MinSongs = 5
    const val MinMs = 15 * 60_000L
    private const val MinRepeats = 4
    private const val MinCompareMs = 60 * 60_000L

    private class Tally(var song: Song) {
        var ms = 0L
        var plays = 0
        var last: LocalDateTime = LocalDateTime.MIN

        fun add(e: EventWithSong, played: Long) {
            ms += played
            plays++
            if (e.event.timestamp >= last) {
                last = e.event.timestamp
                song = e.song
            }
        }

        fun add(from: Song, at: LocalDateTime, played: Long, times: Int) {
            ms += played
            plays += times
            if (at >= last) {
                last = at
                song = from
            }
        }

        fun toSong() = RecapSong(song, ms, plays)
    }

    private val byPlays = compareByDescending<Tally> { it.plays }.thenByDescending { it.ms }.thenByDescending { it.last }

    internal fun songKey(song: Song): String {
        val title = song.title.trim().lowercase(Locale.ROOT)
        if (title.isEmpty()) return song.id
        return title + "|" + song.artists.firstOrNull()?.name?.trim()?.lowercase(Locale.ROOT).orEmpty()
    }

    fun available(events: List<EventWithSong>, today: LocalDate, firstDay: DayOfWeek, live: Map<Long, Long> = emptyMap(), imported: ImportedListening = ImportedListening.None): List<RecapSummary> {
        val oldestWeek = RecapPeriod.of(RecapSpan.Week, today, firstDay).start.minusWeeks(1)
        val totals = HashMap<RecapPeriod, HashMap<String, Tally>>()
        events.forEach { e ->
            val date = e.event.timestamp.toLocalDate()
            if (date.isAfter(today)) return@forEach
            val key = songKey(e.song)
            RecapSpan.entries.forEach { span ->
                if (span != RecapSpan.Week || !date.isBefore(oldestWeek)) {
                    totals.getOrPut(RecapPeriod.of(span, date, firstDay)) { HashMap() }
                        .getOrPut(key) { Tally(e.song) }
                        .add(e, heard(e, live))
                }
            }
        }
        val unknownMs = HashMap<RecapPeriod, Long>()
        val unknownSongs = HashMap<RecapPeriod, HashSet<String>>()
        val keys = arrayOfNulls<String>(imported.tracks.size)
        for (i in imported.at.indices) {
            val date = LocalDate.ofEpochDay(imported.day(i))
            if (date.isAfter(today)) continue
            val heard = imported.tracks[imported.track[i]]
            val song = heard.song
            val key = keys[imported.track[i]] ?: (song?.let(::songKey) ?: heard.key).also { keys[imported.track[i]] = it }
            RecapSpan.entries.forEach { span ->
                if (span == RecapSpan.Week && (imported.byMonth(i) || date.isBefore(oldestWeek))) return@forEach
                val period = RecapPeriod.of(span, date, firstDay)
                if (song != null) {
                    totals.getOrPut(period) { HashMap() }.getOrPut(key) { Tally(song) }.add(song, wall(imported.at[i]), imported.ms[i], imported.plays[i])
                } else {
                    unknownMs.merge(period, imported.ms[i], Long::plus)
                    unknownSongs.getOrPut(period) { HashSet() } += key
                }
            }
        }
        return totals.mapNotNull { (period, songs) ->
            val ms = songs.values.sumOf { it.ms } + (unknownMs[period] ?: 0L)
            if (songs.size < MinSongs || ms < MinMs) return@mapNotNull null
            val covers = songs.values.sortedWith(byPlays).mapNotNull { it.song.thumbnailUrl?.takeIf(String::isNotBlank) }.distinct().take(5)
            RecapSummary(period, ms, songs.size + (unknownSongs[period]?.count { it !in songs } ?: 0), covers)
        }.sortedWith(compareBy<RecapSummary> { it.period.span }.thenByDescending { it.period.start })
    }

    fun featured(available: List<RecapSummary>, today: LocalDate): RecapSummary? {
        fun latest(span: RecapSpan) = available.filter { it.period.span == span }.maxByOrNull { it.period.start }
        val yearSeason = today.monthValue == 12 || (today.monthValue == 1 && today.dayOfMonth <= 15)
        if (yearSeason) {
            val year = if (today.monthValue == 12) today.year else today.year - 1
            available.firstOrNull { it.period.span == RecapSpan.Year && it.period.start.year == year }?.let { return it }
        }
        if (today.dayOfMonth <= 7) {
            val last = today.withDayOfMonth(1).minusMonths(1)
            available.firstOrNull { it.period.span == RecapSpan.Month && it.period.start == last }?.let { return it }
        }
        return latest(RecapSpan.Month) ?: latest(RecapSpan.Week) ?: latest(RecapSpan.Year)
    }

    fun report(events: List<EventWithSong>, period: RecapPeriod, today: LocalDate, live: Map<Long, Long> = emptyMap(), imported: ImportedListening = ImportedListening.None): RecapReport? {
        val songs = HashMap<String, Tally>()
        val cellSongs = HashMap<LocalDate, HashMap<String, Tally>>()
        val daySongs = HashMap<LocalDate, HashMap<String, Tally>>()
        val hourSongs = Array(24) { HashMap<String, Tally>() }
        val firstSeen = HashMap<String, LocalDate>()
        val previous = period.previous
        val elapsed = ChronoUnit.DAYS.between(period.start, minOf(today.plusDays(1), period.end))
        val previousEnd = minOf(previous.start.plusDays(elapsed), previous.end)
        var previousMs = 0L
        var ms = 0L

        events.forEach { e ->
            val date = e.event.timestamp.toLocalDate()
            val key = songKey(e.song)
            firstSeen.merge(key, date) { a, b -> if (a.isBefore(b)) a else b }
            val played = heard(e, live)
            if (!date.isBefore(previous.start) && date.isBefore(previousEnd)) previousMs += played
            if (date !in period || date.isAfter(today)) return@forEach
            ms += played
            val cell = if (period.span == RecapSpan.Year) date.withDayOfMonth(1) else date
            songs.getOrPut(key) { Tally(e.song) }.add(e, played)
            cellSongs.getOrPut(cell) { HashMap() }.getOrPut(key) { Tally(e.song) }.add(e, played)
            daySongs.getOrPut(date) { HashMap() }.getOrPut(key) { Tally(e.song) }.add(e, played)
            hourSongs[e.event.timestamp.hour].getOrPut(key) { Tally(e.song) }.add(e, played)
        }
        val unknown = HashSet<String>()
        val unknownArtists = HashSet<String>()
        val unknownCells = HashMap<LocalDate, Long>()
        val unknownHours = LongArray(24)
        val importedKeys = arrayOfNulls<String>(imported.tracks.size)
        for (i in imported.at.indices) {
            val date = LocalDate.ofEpochDay(imported.day(i))
            val heard = imported.tracks[imported.track[i]]
            val song = heard.song
            val key = importedKeys[imported.track[i]] ?: (song?.let(::songKey) ?: heard.key).also { importedKeys[imported.track[i]] = it }
            firstSeen.merge(key, date) { a, b -> if (a.isBefore(b)) a else b }
            val loose = imported.byMonth(i)
            if (loose && period.span == RecapSpan.Week) continue
            val played = imported.ms[i]
            if (!date.isBefore(previous.start) && date.isBefore(previousEnd)) previousMs += played
            if (date !in period || date.isAfter(today)) continue
            ms += played
            val cell = if (period.span == RecapSpan.Year) date.withDayOfMonth(1) else date
            val placed = !loose || period.span == RecapSpan.Year
            val hour = imported.hour(i)
            if (song == null) {
                unknown += key
                artistKey(heard.artistName)?.let(unknownArtists::add)
                if (placed) unknownCells.merge(cell, played, Long::plus)
                if (hour >= 0) unknownHours[hour] += played
                continue
            }
            val at = wall(imported.at[i])
            val times = imported.plays[i]
            songs.getOrPut(key) { Tally(song) }.add(song, at, played, times)
            if (placed) cellSongs.getOrPut(cell) { HashMap() }.getOrPut(key) { Tally(song) }.add(song, at, played, times)
            if (!loose) daySongs.getOrPut(date) { HashMap() }.getOrPut(key) { Tally(song) }.add(song, at, played, times)
            if (hour >= 0) hourSongs[hour].getOrPut(key) { Tally(song) }.add(song, at, played, times)
        }
        if (songs.isEmpty()) return null

        val ranked = songs.values.sortedWith(byPlays)
        val oldest = firstSeen.values.minOrNull()
        val knownBefore = oldest != null && oldest.isBefore(period.start.minusDays(6))
        val fresh = if (knownBefore) songs.entries.filter { firstSeen[it.key]?.isBefore(period.start) == false }.map { it.value }.sortedWith(byPlays) else emptyList()
        val step = if (period.span == RecapSpan.Year) ChronoUnit.MONTHS else ChronoUnit.DAYS
        fun standout(tallies: Map<String, Tally>?): Song? = tallies?.entries?.sortedWith(
            compareByDescending<Map.Entry<String, Tally>> { it.value.plays.toDouble() * it.value.plays / (songs[it.key]?.plays ?: 1) }
                .thenByDescending { it.value.ms }.thenBy { it.key },
        )?.firstOrNull()?.value?.song
        val cells = generateSequence(period.start) { it.plus(1, step) }.takeWhile { it.isBefore(period.end) }.map { date ->
            val inside = cellSongs[date]
            RecapCell(date, (inside?.values?.sumOf { it.ms } ?: 0L) + (unknownCells[date] ?: 0L), standout(inside), date.isAfter(today))
        }.toList()
        val repeat = daySongs.flatMap { (date, tallies) -> tallies.values.map { date to it } }
            .filter { it.second.plays >= MinRepeats }
            .maxWithOrNull(compareBy({ it.second.plays }, { it.first }))
            ?.let { (date, tally) -> RecapRepeat(tally.song, date, tally.plays) }
        val change = if (previousMs >= MinCompareMs && ms >= MinCompareMs) {
            (((ms - previousMs) * 100.0) / previousMs).toInt().takeIf { it in -95..300 && it != 0 }
        } else null

        return RecapReport(
            period = period,
            ms = ms,
            songCount = songs.size + unknown.count { it !in songs },
            artistCount = songs.values.flatMapTo(unknownArtists) { t -> t.song.artists.mapNotNull { artistKey(it.name) } }.size,
            topSongs = ranked.take(50).map { it.toSong() },
            topArtists = artists(ranked),
            cells = cells,
            hours = hourSongs.mapIndexed { hour, tallies ->
                RecapHour(hour, tallies.values.sumOf { it.ms } + unknownHours[hour], standout(tallies))
            },
            repeat = repeat,
            newSongs = fresh.map { it.toSong() },
            change = change,
            firstHeard = if (knownBefore) firstSeen[songKey(ranked.first().song)] else null,
        )
    }

    private fun wall(at: Long): LocalDateTime = LocalDateTime.ofEpochSecond(Math.floorDiv(at, 1000L), 0, ZoneOffset.UTC)

    private fun heard(e: EventWithSong, live: Map<Long, Long>): Long = maxOf(e.event.playTime, live[e.event.id] ?: 0L, 0L)

    private fun artistKey(name: String): String? = name.trim().lowercase(Locale.ROOT).ifEmpty { null }

    private fun artists(ranked: List<Tally>): List<RecapArtist> {
        class Total(val id: String?, val name: String, val topSong: Song) {
            var photo: String? = null
            var ms = 0L
            var songs = 0
            val covers = LinkedHashSet<String>()
        }
        val totals = LinkedHashMap<String, Total>()
        ranked.forEach { tally ->
            tally.song.artists.distinctBy { artistKey(it.name) }.forEach { artist ->
                val key = artistKey(artist.name) ?: return@forEach
                val total = totals.getOrPut(key) { Total(artist.id.takeIf { artist.isYouTubeArtist }, artist.name.trim(), tally.song) }
                if (total.photo == null) total.photo = artist.thumbnailUrl?.takeIf(String::isNotBlank)
                total.ms += tally.ms
                total.songs++
                tally.song.thumbnailUrl?.takeIf(String::isNotBlank)?.let { if (total.covers.size < 6) total.covers += it }
            }
        }
        return totals.values.sortedByDescending { it.ms }.take(5).map { RecapArtist(it.id, it.name, it.photo, it.ms, it.songs, it.topSong, it.covers.toList()) }
    }
}
