package com.shiny.music.stats

import com.shiny.music.db.entities.ArtistEntity
import com.shiny.music.db.entities.Event
import com.shiny.music.db.entities.EventWithSong
import com.shiny.music.db.entities.Song
import com.shiny.music.db.entities.SongEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class RecapTest {
    private val today = LocalDate.of(2026, 12, 20)
    private val december = RecapPeriod(RecapSpan.Month, LocalDate.of(2026, 12, 1))
    private var nextId = 1L

    private fun song(title: String, artist: String = "Artist $title", id: String = title, cover: String? = "https://covers/$title") = Song(
        SongEntity(id = id, title = title, thumbnailUrl = cover),
        artists = listOf(ArtistEntity(id = "UC$artist", name = artist)),
    )

    private fun play(song: Song, date: LocalDate, minutes: Long = 3, hour: Int = 12) =
        EventWithSong(Event(nextId++, song.id, date.atTime(hour, 0), minutes * 60_000), song)

    private fun day(n: Int) = LocalDate.of(2026, 12, n)

    @Test
    fun `each day carries its own most played song`() {
        val a = song("a")
        val b = song("b")
        val report = Recap.report(listOf(play(a, day(1)), play(a, day(1)), play(b, day(1)), play(b, day(2))), december, today)!!
        assertEquals(31, report.cells.size)
        assertEquals("a", report.cells[0].standout?.id)
        assertEquals("b", report.cells[1].standout?.id)
        assertNull(report.cells[2].standout)
        assertFalse(report.cells[19].ahead)
        assertTrue(report.cells[20].ahead)
        assertEquals(day(1), report.busiest?.date)
    }

    @Test
    fun `one favourite does not fill the whole calendar`() {
        val favourite = song("favourite")
        val plays = (1..10).flatMap { n -> listOf(play(favourite, day(n)), play(favourite, day(n)), play(song("only$n"), day(n))) }
        val report = Recap.report(plays, december, today)!!
        assertEquals("favourite", report.topSongs.first().song.id)
        assertEquals((1..10).map { "only$it" }, report.cells.take(10).map { it.standout?.id })
    }

    @Test
    fun `a year has twelve cells and a week has seven`() {
        val plays = listOf(play(song("a"), day(16)))
        assertEquals(12, Recap.report(plays, RecapPeriod(RecapSpan.Year, LocalDate.of(2026, 1, 1)), today)!!.cells.size)
        assertEquals(7, Recap.report(plays, RecapPeriod(RecapSpan.Week, day(14)), today)!!.cells.size)
    }

    @Test
    fun `the same song under two ids is one song`() {
        val report = Recap.report(
            listOf(play(song("Yellow", "Coldplay", "video"), day(3)), play(song("yellow ", "coldplay", "audio"), day(4))), december, today,
        )!!
        assertEquals(1, report.songCount)
        assertEquals(2, report.topSongs.single().plays)
        assertEquals(1, report.artistCount)
    }

    @Test
    fun `an unfinished month is compared with the same days of the last one`() {
        val a = song("a")
        val november = (1..30).map { play(a, LocalDate.of(2026, 11, it), minutes = 10) }
        val december20 = (1..20).map { play(a, day(it), minutes = 11) }
        assertEquals(10, Recap.report(november + december20, december, today)!!.change)
    }

    @Test
    fun `no comparison with a month hardly listened in`() {
        val a = song("a")
        val plays = listOf(play(a, LocalDate.of(2026, 11, 2), minutes = 5)) + (1..20).map { play(a, day(it), minutes = 30) }
        assertNull(Recap.report(plays, december, today)!!.change)
    }

    @Test
    fun `new songs need an older history to be new against`() {
        val old = song("old")
        val fresh = (1..4).map { song("fresh$it") }
        val now = fresh.map { play(it, day(5)) } + play(old, day(5))
        assertTrue(Recap.report(now, december, today)!!.newSongs.isEmpty())
        val report = Recap.report(now + play(old, LocalDate.of(2026, 10, 1)), december, today)!!
        assertEquals(fresh.map { it.id }.toSet(), report.newSongs.map { it.song.id }.toSet())
        assertTrue(RecapChapter.New in report.chapters)
    }

    @Test
    fun `a repeat is a song played at least four times in one day`() {
        val a = song("a")
        assertNull(Recap.report(List(3) { play(a, day(2)) } + List(3) { play(a, day(3)) }, december, today)!!.repeat)
        val repeat = Recap.report(List(3) { play(a, day(2)) } + List(5) { play(a, day(3)) }, december, today)!!.repeat!!
        assertEquals(5, repeat.plays)
        assertEquals(day(3), repeat.date)
    }

    @Test
    fun `the guess has one right answer and stays in the same order`() {
        val songs = listOf(6, 4, 3, 2, 1).mapIndexed { i, n -> song("s$i") to n }
        val plays = songs.flatMap { (song, n) -> (1..n).map { play(song, day(it)) } }
        val report = Recap.report(plays, december, today)!!
        assertEquals(setOf("s0", "s1", "s2", "s3"), report.guess.map { it.id }.toSet())
        assertEquals(report.guess.map { it.id }, Recap.report(plays, december, today)!!.guess.map { it.id })
        val tied = songs.take(4).flatMap { (song, _) -> (1..3).map { play(song, day(it)) } }
        assertFalse(RecapChapter.Guess in Recap.report(tied, december, today)!!.chapters)
    }

    @Test
    fun `a thin history tells only what it can`() {
        val report = Recap.report(listOf(play(song("a"), day(2))), december, today)!!
        assertEquals(listOf(RecapChapter.Open, RecapChapter.Artist, RecapChapter.Song, RecapChapter.Card), report.chapters)
        assertNull(Recap.report(emptyList(), december, today))
    }

    @Test
    fun `only periods with enough music are offered`() {
        val songs = (1..6).map { song("s$it") }
        val plays = songs.map { play(it, day(18)) } + play(songs[0], LocalDate.of(2026, 9, 1))
        val offered = Recap.available(plays, today, DayOfWeek.MONDAY).map { it.period.key }
        assertEquals(listOf("Week_2026-12-14", "Month_2026-12-01", "Year_2026-01-01"), offered)
    }

    @Test
    fun `december leads with the year and a new month with the one just finished`() {
        fun summary(key: String) = RecapSummary(RecapPeriod.parse(key)!!, 1L, 5, emptyList())
        val all = listOf("Month_2026-12-01", "Month_2026-11-01", "Month_2026-06-01", "Month_2026-05-01", "Year_2026-01-01").map(::summary)
        assertEquals("Year_2026-01-01", Recap.featured(all, today)?.period?.key)
        assertEquals("Year_2026-01-01", Recap.featured(all, LocalDate.of(2027, 1, 10))?.period?.key)
        val june = all.filter { it.period.start.monthValue <= 6 }
        assertEquals("Month_2026-05-01", Recap.featured(june, LocalDate.of(2026, 6, 3))?.period?.key)
        assertEquals("Month_2026-06-01", Recap.featured(june, LocalDate.of(2026, 6, 20))?.period?.key)
    }

    @Test
    fun `a period survives its route`() {
        assertEquals(december, RecapPeriod.parse(december.key))
        assertNull(RecapPeriod.parse("nonsense"))
        assertNull(RecapPeriod.parse(null))
    }
}
