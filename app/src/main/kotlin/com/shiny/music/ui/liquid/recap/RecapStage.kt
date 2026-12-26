package com.shiny.music.ui.liquid.recap

import androidx.compose.runtime.Immutable
import com.shiny.music.stats.RecapChapter
import com.shiny.music.stats.RecapReport
import com.shiny.music.stats.RecapSpan
import java.time.DayOfWeek
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

@Immutable
data class Frame(val left: Float, val top: Float, val width: Float, val height: Float) {
    val cx: Float get() = left + width / 2f
    val cy: Float get() = top + height / 2f
    val unit: Float get() = minOf(width, height)
}

@Immutable
data class Place(val x: Float, val y: Float, val size: Float, val turn: Float = 0f, val alpha: Float = 1f)

@Immutable
data class Slot(val url: String, val place: Place, val tag: Int = -1)

@Immutable
data class Spot(val tag: Int, val x: Float, val y: Float, val size: Float)

@Immutable
class Scene(val slots: List<Slot>, val spots: List<Spot> = emptyList())

@Immutable
class Flight(val id: String, val url: String, val from: Place, val to: Place, val tag: Int, val order: Int)

private const val StaggerShare = 0.3f

internal fun mix(a: Place, b: Place, t: Float) = Place(
    x = a.x + (b.x - a.x) * t,
    y = a.y + (b.y - a.y) * t,
    size = a.size + (b.size - a.size) * t,
    turn = a.turn + (b.turn - a.turn) * t,
    alpha = (a.alpha + (b.alpha - a.alpha) * t).coerceIn(0f, 1f),
)

internal fun staggered(progress: Float, order: Int, count: Int): Float {
    if (count <= 1) return progress.coerceIn(0f, 1f)
    val delay = StaggerShare * (order.toFloat() / (count - 1)).coerceIn(0f, 1f)
    return ((progress - delay) / (1f - StaggerShare)).coerceIn(0f, 1f)
}

internal fun flights(from: Map<String, Pair<String, Place>>, to: Scene): List<Flight> {
    val seen = HashMap<String, Int>()
    val arriving = to.slots.mapIndexed { order, slot ->
        val nth = seen.merge(slot.url, 1, Int::plus)
        val id = "${slot.url}#$nth"
        val start = from[id]?.second ?: slot.place.copy(size = slot.place.size * 0.6f, alpha = 0f)
        Flight(id, slot.url, start, slot.place, slot.tag, order)
    }
    val staying = arriving.mapTo(HashSet()) { it.id }
    val leaving = from.filterKeys { it !in staying }.map { (id, was) ->
        val (url, place) = was
        Flight(id, url, place, place.copy(size = place.size * 0.6f, alpha = 0f), -1, 0)
    }
    return leaving + arriving
}

internal object RecapStage {

    fun scenes(report: RecapReport, frame: Frame, firstDay: DayOfWeek, face: Boolean = false): Map<RecapChapter, Scene> =
        report.chapters.associateWith { scene(it, report, frame, firstDay, face) }

    fun scene(chapter: RecapChapter, report: RecapReport, frame: Frame, firstDay: DayOfWeek, face: Boolean = false): Scene = when (chapter) {
        RecapChapter.Open -> fan(covers(report).take(7), frame)
        RecapChapter.Days -> days(report, frame, firstDay)
        RecapChapter.Clock -> clock(report, frame)
        RecapChapter.Artist -> artist(report, frame, face)
        RecapChapter.Guess -> guess(report, frame)
        RecapChapter.Song -> song(report, frame)
        RecapChapter.Repeat -> repeat(report, frame)
        RecapChapter.New -> new(report, frame)
        RecapChapter.Card -> Scene(emptyList())
    }

    private fun covers(report: RecapReport): List<String> =
        report.topSongs.mapNotNull { it.song.thumbnailUrl?.takeIf(String::isNotBlank) }.distinct()

    private fun fan(urls: List<String>, f: Frame): Scene {
        val middle = (urls.size - 1) / 2f
        val size = f.unit * 0.5f
        val spread = if (urls.size <= 1) 0f else minOf(f.width * 0.86f - size, size * 0.34f * (urls.size - 1)) / (urls.size - 1)
        val slots = urls.mapIndexed { i, url ->
            val side = if (i == 0) 0f else (if (i % 2 == 1) 1f else -1f) * ((i + 1) / 2)
            val far = side / middle.coerceAtLeast(1f)
            Slot(url, Place(f.cx + side * spread, f.cy + far * far * size * 0.16f, size * (1f - 0.09f * kotlin.math.abs(side)), side * 5f))
        }
        return Scene(slots.reversed())
    }

    private fun days(report: RecapReport, f: Frame, firstDay: DayOfWeek): Scene {
        val columns: Int
        val lead: Int
        when (report.period.span) {
            RecapSpan.Year -> { columns = if (f.width > f.height * 1.4f) 6 else 4; lead = 0 }
            RecapSpan.Month -> { columns = 7; lead = (report.period.start.dayOfWeek.value - firstDay.value + 7) % 7 }
            RecapSpan.Week -> { columns = 3; lead = 0 }
        }
        val cells = report.cells
        val rows = (lead + cells.size + columns - 1) / columns
        val step = minOf(f.width / columns, f.height / rows)
        val size = step * 0.9f
        val left = f.cx - step * columns / 2f
        val top = f.cy - step * rows / 2f
        val spots = cells.mapIndexed { i, _ ->
            val at = lead + i
            val row = at / columns
            val inRow = if (report.period.span == RecapSpan.Week && row == rows - 1) cells.size - row * columns else columns
            val shift = (columns - inRow) * step / 2f
            Spot(i, left + shift + step * (at % columns + 0.5f), top + step * (row + 0.5f), size)
        }
        val slots = cells.mapIndexedNotNull { i, cell ->
            val url = cell.standout?.thumbnailUrl?.takeIf(String::isNotBlank) ?: return@mapIndexedNotNull null
            Slot(url, Place(spots[i].x, spots[i].y, size), tag = i)
        }
        return Scene(slots, spots)
    }

    fun clockRadius(f: Frame): Float = f.unit * 0.42f

    private fun clock(report: RecapReport, f: Frame): Scene {
        val most = report.peak?.ms?.coerceAtLeast(1L) ?: 1L
        val radius = clockRadius(f)
        val spots = report.hours.map { hour ->
            val angle = (hour.hour / 24f) * 2f * PI.toFloat() - PI.toFloat() / 2f
            val share = sqrt(hour.ms.toFloat() / most)
            Spot(hour.hour, f.cx + cos(angle) * radius, f.cy + sin(angle) * radius, f.unit * (0.055f + 0.1f * share))
        }
        val slots = report.hours.filter { it.ms > 0 }.sortedBy { it.ms }.mapNotNull { hour ->
            val url = hour.standout?.thumbnailUrl?.takeIf(String::isNotBlank) ?: return@mapNotNull null
            val spot = spots[hour.hour]
            Slot(url, Place(spot.x, spot.y, spot.size), tag = hour.hour)
        }
        return Scene(slots, spots)
    }

    fun artistPhoto(f: Frame): Place = Place(f.cx, f.top + f.height * 0.5f - f.unit * 0.12f, f.unit * 0.66f)

    private fun artist(report: RecapReport, f: Frame, face: Boolean): Scene {
        val artist = report.topArtists.firstOrNull() ?: return Scene(emptyList())
        val photo = artistPhoto(f)
        val covers = artist.covers
        if (face) return Scene(row(covers.take(5), f, photo.y + photo.size / 2f + f.unit * 0.02f, f.unit * 0.18f))
        val lead = covers.firstOrNull() ?: return Scene(emptyList())
        return Scene(row(covers.drop(1).take(4), f, photo.y + photo.size / 2f + f.unit * 0.13f, f.unit * 0.17f) + Slot(lead, photo))
    }

    private fun row(urls: List<String>, f: Frame, y: Float, size: Float): List<Slot> {
        val step = size * 1.08f
        return urls.mapIndexed { i, url -> Slot(url, Place(f.cx + (i - (urls.size - 1) / 2f) * step, y, size)) }
    }

    private fun guess(report: RecapReport, f: Frame): Scene {
        val size = f.unit * 0.45f
        val step = f.unit * 0.245f
        val spots = report.guess.indices.map { i ->
            Spot(i, f.cx + if (i % 2 == 0) -step else step, f.cy + if (i < 2) -step else step, size)
        }
        val slots = report.guess.mapIndexed { i, song -> Slot(song.thumbnailUrl.orEmpty(), Place(spots[i].x, spots[i].y, size), tag = i) }
        return Scene(slots, spots)
    }

    private fun song(report: RecapReport, f: Frame): Scene {
        val urls = covers(report)
        val lead = report.topSongs.firstOrNull()?.song?.thumbnailUrl?.takeIf(String::isNotBlank) ?: return Scene(emptyList())
        val others = urls.filter { it != lead }.take(4)
        val size = f.unit * if (others.isEmpty()) 0.86f else 0.72f
        val small = f.unit * 0.165f
        val top = f.cy - (size + if (others.isEmpty()) 0f else small + f.unit * 0.05f) / 2f
        return Scene(row(others, f, top + size + f.unit * 0.05f + small / 2f, small) + Slot(lead, Place(f.cx, top + size / 2f, size)))
    }

    private fun repeat(report: RecapReport, f: Frame): Scene {
        val repeat = report.repeat ?: return Scene(emptyList())
        val url = repeat.song.thumbnailUrl?.takeIf(String::isNotBlank) ?: return Scene(emptyList())
        val copies = repeat.plays.coerceIn(2, 9)
        val front = f.unit * 0.58f
        val back = front * 0.42f
        val slots = (0 until copies).map { i ->
            val near = i / (copies - 1f)
            Slot(url, Place(f.cx, f.top + f.height * 0.5f - f.unit * 0.3f + f.unit * 0.42f * near, back + (front - back) * near))
        }
        return Scene(slots)
    }

    private fun new(report: RecapReport, f: Frame): Scene {
        val urls = report.newSongs.mapNotNull { it.song.thumbnailUrl?.takeIf(String::isNotBlank) }.distinct().take(9)
        if (urls.isEmpty()) return Scene(emptyList())
        val columns = if (urls.size <= 4) 2 else 3
        val rows = (urls.size + columns - 1) / columns
        val step = minOf(f.width / columns, f.height / rows, f.unit * 0.42f)
        val slots = urls.mapIndexed { i, url ->
            val row = i / columns
            val inRow = minOf(columns, urls.size - row * columns)
            val x = f.cx + (i % columns - (inRow - 1) / 2f) * step
            Slot(url, Place(x, f.cy + (row - (rows - 1) / 2f) * step, step * 0.93f))
        }
        return Scene(slots)
    }
}
