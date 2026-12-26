package com.shiny.music.ui.liquid.recap

import com.shiny.music.db.entities.ArtistEntity
import com.shiny.music.db.entities.Event
import com.shiny.music.db.entities.EventWithSong
import com.shiny.music.db.entities.Song
import com.shiny.music.db.entities.SongEntity
import com.shiny.music.stats.Recap
import com.shiny.music.stats.RecapChapter
import com.shiny.music.stats.RecapPeriod
import com.shiny.music.stats.RecapReport
import com.shiny.music.stats.RecapSpan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class RecapStageTest {
    private val today = LocalDate.of(2026, 12, 31)
    private val frames = listOf(Frame(48f, 300f, 984f, 1180f), Frame(120f, 160f, 1000f, 800f), Frame(20f, 100f, 300f, 340f))

    private fun report(span: RecapSpan, songs: Int): RecapReport {
        var id = 1L
        val events = (0 until songs).flatMap { i ->
            val song = Song(
                SongEntity(id = "s$i", title = "Song $i", thumbnailUrl = "https://covers/$i"),
                artists = listOf(ArtistEntity(id = "a${i % 3}", name = "Artist ${i % 3}", thumbnailUrl = if (i % 2 == 0) "https://faces/$i" else null)),
            )
            (0..(songs - i)).map { n ->
                val date = if (n < 5 && i == 0) today else today.minusDays((n * 3L + i) % 28)
                EventWithSong(Event(id++, song.id, date.atTime((n * 5 + i) % 24, 10), 240_000), song)
            }
        } + EventWithSong(
            Event(id, "old", LocalDate.of(2024, 1, 1).atTime(8, 0), 60_000),
            Song(SongEntity(id = "old", title = "Old"), artists = emptyList()),
        )
        return Recap.report(events, RecapPeriod.of(span, today, DayOfWeek.MONDAY), today)!!
    }

    @Test
    fun `every cover stays inside its frame on every screen`() {
        for (span in RecapSpan.entries) for (songs in listOf(1, 4, 12, 40)) {
            val report = report(span, songs)
            for (frame in frames) for (face in listOf(true, false)) RecapStage.scenes(report, frame, DayOfWeek.SUNDAY, face).forEach { (chapter, scene) ->
                scene.slots.forEach { slot ->
                    val half = slot.place.size / 2f
                    val where = "$span $songs songs $chapter $frame ${slot.place}"
                    assertTrue(where, slot.place.x - half >= frame.left - 1f && slot.place.x + half <= frame.left + frame.width + 1f)
                    assertTrue(where, slot.place.y - half >= frame.top - 1f && slot.place.y + half <= frame.top + frame.height + 1f)
                    assertTrue(where, slot.place.size > 0f)
                }
            }
        }
    }

    @Test
    fun `days sit under their weekday`() {
        val report = report(RecapSpan.Month, 12)
        val scene = RecapStage.scene(RecapChapter.Days, report, frames[0], DayOfWeek.MONDAY)
        assertEquals(31, scene.spots.size)
        assertEquals(scene.spots[6].x, scene.spots[13].x, 0.5f)
        assertEquals(scene.spots[0].y, scene.spots[5].y, 0.5f)
        assertTrue(scene.spots[6].y > scene.spots[5].y)
    }

    @Test
    fun `a cover in both chapters flies and the rest fade`() {
        val before = Scene(listOf(Slot("a", Place(0f, 0f, 10f)), Slot("b", Place(5f, 5f, 10f))))
        val now = flights(emptyMap(), before).associate { it.id to (it.url to it.to) }
        val next = flights(now, Scene(listOf(Slot("a", Place(100f, 0f, 20f)), Slot("a", Place(200f, 0f, 20f)))))
        val first = next.single { it.id == "a#1" }
        assertEquals(0f, first.from.x, 0f)
        assertEquals(100f, first.to.x, 0f)
        assertEquals(0f, next.single { it.id == "a#2" }.from.alpha, 0f)
        assertEquals(0f, next.single { it.id == "b#1" }.to.alpha, 0f)
        assertEquals(next.size, next.map { it.id }.toSet().size)
    }

    @Test
    fun `every cover starts at rest and arrives`() {
        for (count in listOf(1, 2, 31)) for (order in 0 until count) {
            assertEquals(0f, staggered(0f, order, count), 0f)
            assertEquals(1f, staggered(1f, order, count), 0.001f)
        }
    }
}
