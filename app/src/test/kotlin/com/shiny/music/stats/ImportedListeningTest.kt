package com.shiny.music.stats

import com.shiny.music.db.entities.ArtistEntity
import com.shiny.music.db.entities.Event
import com.shiny.music.db.entities.EventWithSong
import com.shiny.music.db.entities.HomeArtistStat
import com.shiny.music.db.entities.HomeSongStat
import com.shiny.music.db.entities.ImportedArtistStat
import com.shiny.music.db.entities.ImportedRecentStat
import com.shiny.music.db.entities.ImportedSongStat
import com.shiny.music.db.entities.PlayTiming
import com.shiny.music.db.entities.Song
import com.shiny.music.db.entities.SongEntity
import com.shiny.music.importer.ImportedTaste
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset

class ImportedListeningTest {
    private val today = LocalDate.of(2026, 12, 20)

    private fun song(id: String, artist: String = "Artist $id") =
        Song(SongEntity(id = id, title = id, thumbnailUrl = "https://c/$id"), artists = listOf(ArtistEntity(id = "UC$artist", name = artist)))

    private fun own(id: Long, song: Song, at: LocalDateTime, minutes: Long) = EventWithSong(Event(id, song.id, at, minutes * 60_000), song)

    private class Row(val track: Int, val at: LocalDateTime, val minutes: Long, val plays: Int = 1, val timing: Int = PlayTiming.EXACT)

    private fun heard(tracks: List<HeardTrack>, vararg rows: Row) = ImportedListening(
        tracks,
        IntArray(rows.size) { rows[it].track },
        LongArray(rows.size) { rows[it].at.toInstant(ZoneOffset.UTC).toEpochMilli() },
        LongArray(rows.size) { rows[it].minutes * 60_000 },
        IntArray(rows.size) { rows[it].plays },
        ByteArray(rows.size) { rows[it].timing.toByte() },
        listOf("Spotify"),
    )

    private val a = song("a")
    private val b = song("b")
    private val tracks = listOf(HeardTrack("a", a, "Artist a"), HeardTrack("lost|artist a", null, "Artist a"), HeardTrack("gone|nobody", null, "Nobody"))

    @Test
    fun `imported plays join totals and top songs`() {
        val imported = heard(
            tracks,
            Row(0, today.atTime(9, 0), 10),
            Row(1, today.minusDays(3).atTime(9, 0), 20),
            Row(2, LocalDateTime.of(2020, 5, 1, 9, 0), 30),
        )
        val summary = StatsReport.summarise(listOf(own(1, a, today.atTime(8, 0), 5), own(2, b, today.atTime(7, 0), 6)), today, imported = imported)
        val totals = summary.totals.associateBy { it.period }
        assertEquals(21L, totals.getValue(StatsPeriod.Today).minutes)
        assertEquals(71L, totals.getValue(StatsPeriod.All).minutes)
        assertEquals(4, totals.getValue(StatsPeriod.All).songs)
        assertEquals(3, totals.getValue(StatsPeriod.All).artists)
        val top = summary.topSongs.getValue(StatsPeriod.All)
        assertEquals(listOf("a" to 15L, "b" to 6L), top.map { it.song.id to it.listenedMs / 60_000 })
        assertEquals(2, top.first().plays)
        assertEquals(60L * 60_000, summary.imported!!.ms.getValue(StatsPeriod.All))
    }

    @Test
    fun `without an import nothing changes`() {
        val events = listOf(own(1, a, today.atTime(8, 0), 5))
        val summary = StatsReport.summarise(events, today)
        assertNull(summary.imported)
        assertEquals(5L, summary.totals.first { it.period == StatsPeriod.All }.minutes)
        assertTrue(StatsReport.summarise(emptyList(), today).isEmpty)
        assertFalse(StatsReport.summarise(emptyList(), today, imported = heard(tracks, Row(0, today.atTime(9, 0), 1))).isEmpty)
    }

    @Test
    fun `a play known only by month stays out of today and this week`() {
        val imported = heard(tracks, Row(0, today.atTime(12, 0), 40, plays = 9, timing = PlayTiming.MONTH))
        val totals = StatsReport.summarise(emptyList(), today, imported = imported).totals.associateBy { it.period }
        assertEquals(0L, totals.getValue(StatsPeriod.Today).minutes)
        assertEquals(0L, totals.getValue(StatsPeriod.Week).minutes)
        assertEquals(40L, totals.getValue(StatsPeriod.Month).minutes)
    }

    @Test
    fun `the totals are worked out once a day not on every refresh`() {
        val imported = heard(tracks, Row(0, today.atTime(9, 0), 10))
        val starts = StatsPeriod.entries.associateWith { LocalDate.MIN }
        assertSame(imported.totals(starts, today), imported.totals(starts, today))
    }

    @Test
    fun `recap counts imported plays and only clocks real times`() {
        val december = RecapPeriod(RecapSpan.Month, LocalDate.of(2026, 12, 1))
        val imported = heard(
            tracks,
            Row(0, LocalDateTime.of(2026, 12, 3, 22, 0), 30),
            Row(0, LocalDateTime.of(2026, 12, 4, 12, 0), 60, plays = 12, timing = PlayTiming.DAY),
            Row(0, LocalDateTime.of(2026, 12, 15, 12, 0), 90, plays = 20, timing = PlayTiming.MONTH),
            Row(2, LocalDateTime.of(2026, 12, 5, 22, 0), 15),
        )
        val report = Recap.report(listOf(own(1, b, LocalDateTime.of(2026, 12, 3, 8, 0), 5)), december, today, imported = imported)!!
        assertEquals(200L, report.minutes)
        assertEquals(3, report.songCount)
        assertEquals("a" to 33, report.topSongs.first().song.id to report.topSongs.first().plays)
        assertEquals(35L, report.cells[2].ms / 60_000)
        assertEquals(15L, report.cells[4].ms / 60_000)
        assertEquals(0L, report.cells[14].ms)
        assertEquals(45L, report.hours[22].ms / 60_000)
        assertEquals(0L, report.hours[12].ms)
        assertEquals(12, report.repeat!!.plays)
        val week = Recap.report(listOf(own(1, b, LocalDateTime.of(2026, 12, 15, 8, 0), 5)), RecapPeriod(RecapSpan.Week, LocalDate.of(2026, 12, 14)), today, imported = imported)!!
        assertEquals(5L, week.minutes)
    }

    @Test
    fun `old years become recaps after an import`() {
        val many = (1..6).map { HeardTrack("s$it", song("s$it"), "x") }
        val rows = Array(6) { Row(it, LocalDateTime.of(2023, 4, 1 + it, 10, 0), 10) }
        val offered = Recap.available(emptyList(), today, DayOfWeek.MONDAY, imported = heard(many, *rows)).map { it.period.key }
        assertEquals(listOf("Month_2023-04-01", "Year_2023-01-01"), offered)
    }

    @Test
    fun `taste adds imported plays to the ones shiny counted`() {
        val taste = ImportedTaste(
            songs = listOf(ImportedSongStat("a", 7.6, 1_000, 10, 500), ImportedSongStat("n", 0.2, 50, 5, 6)),
            recent = mapOf("a" to ImportedRecentStat("a", 1, 100, 3)),
            artists = listOf(ImportedArtistStat("x", 7.6, 0, 0, 500, 1)),
            recentArtists = mapOf("x" to ImportedArtistStat("x", 0.0, 1, 3, 500, 0)),
            albums = emptyList(),
        )
        val own = listOf(HomeSongStat("a", 2, 400, 100, 900, 1, 200, 2, 1))
        val merged = taste.songs(own).associateBy { it.songId }
        assertEquals(HomeSongStat("a", 10, 1_400, 10, 900, 2, 300, 5, 1), merged.getValue("a"))
        assertEquals(1, merged.getValue("n").plays)
        assertEquals(HomeArtistStat("x", 8, 1, 3, 500, 1), taste.artists(emptyList(), 10).single())
        assertSame(own, ImportedTaste.None.songs(own))
        assertEquals(9, taste.plays)
    }
}
