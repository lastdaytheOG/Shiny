package com.shiny.music.ui.liquid.recap

import android.content.Context
import android.text.format.DateFormat
import android.text.format.DateUtils
import com.shiny.music.R
import com.shiny.music.stats.RecapChapter
import com.shiny.music.stats.RecapPeriod
import com.shiny.music.stats.RecapReport
import com.shiny.music.stats.RecapSpan
import com.shiny.music.ui.liquid.stats.count
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

internal data class Words(val head: String, val lines: List<String> = emptyList())

internal class RecapVoice(private val context: Context) {
    private val locale: Locale = context.resources.configuration.locales[0]

    private fun quantity(id: Int, n: Long): String =
        context.resources.getQuantityString(id, n.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), count(n))

    fun minutes(ms: Long): String = quantity(R.plurals.recap_minutes, (ms / 60_000).coerceAtLeast(1))
    fun minuteCount(minutes: Long): String = quantity(R.plurals.recap_minutes, minutes)
    fun songs(n: Int): String = quantity(R.plurals.recap_songs, n.toLong())
    fun artists(n: Int): String = quantity(R.plurals.recap_artists, n.toLong())
    fun plays(n: Int): String = quantity(R.plurals.recap_plays, n.toLong())

    private fun format(date: LocalDate, skeleton: String): String =
        date.format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale))

    fun day(date: LocalDate): String = format(date, "MMMMd")

    private fun month(date: LocalDate): String =
        date.month.getDisplayName(TextStyle.FULL_STANDALONE, locale).replaceFirstChar { it.titlecase(locale) }

    fun name(period: RecapPeriod, today: LocalDate = LocalDate.now()): String = when (period.span) {
        RecapSpan.Year -> period.start.year.toString()
        RecapSpan.Month -> if (period.start.year == today.year) month(period.start) else format(period.start, "MMMMyyyy")
        RecapSpan.Week -> {
            val zone = ZoneId.systemDefault()
            fun noon(date: LocalDate) = date.atTime(LocalTime.NOON).atZone(zone).toInstant().toEpochMilli()
            DateUtils.formatDateRange(
                context, noon(period.start), noon(period.end.minusDays(1)),
                DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH or DateUtils.FORMAT_NO_YEAR,
            )
        }
    }

    fun recapName(period: RecapPeriod): String = context.getString(R.string.recap_named, name(period))

    fun hour(hour: Int): String =
        LocalTime.of(hour, 0).format(DateTimeFormatter.ofPattern(if (DateFormat.is24HourFormat(context)) "HH:mm" else "h a", locale))

    fun totals(report: RecapReport): String =
        context.getString(R.string.recap_pair, songs(report.songCount), artists(report.artistCount))

    private fun change(report: RecapReport, today: LocalDate): String? {
        val change = report.change ?: return null
        val unfinished = report.period.end.isAfter(today)
        val before = name(report.period.previous, today)
        val id = when {
            change > 0 -> if (unfinished) R.string.recap_more_so_far else R.string.recap_more
            else -> if (unfinished) R.string.recap_less_so_far else R.string.recap_less
        }
        return context.getString(id, kotlin.math.abs(change), before)
    }

    fun cell(report: RecapReport, index: Int): Words {
        val cell = report.cells[index]
        val head = if (report.period.span == RecapSpan.Year) month(cell.date) else day(cell.date)
        if (cell.ms <= 0 || cell.standout == null) return Words(head, listOf(context.getString(R.string.recap_quiet)))
        return Words(head, listOf(minutes(cell.ms), context.getString(R.string.recap_mostly, cell.standout.title)))
    }

    fun hourCell(report: RecapReport, index: Int): Words {
        val hour = report.hours[index]
        if (hour.ms <= 0) return Words(hour(index), listOf(context.getString(R.string.recap_quiet)))
        return Words(hour(index), listOfNotNull(minutes(hour.ms), hour.standout?.let { context.getString(R.string.recap_mostly, it.title) }))
    }

    fun chapter(chapter: RecapChapter, report: RecapReport, today: LocalDate, answered: Int?): Words = when (chapter) {
        RecapChapter.Open -> Words(minuteCount(report.minutes), listOfNotNull(totals(report), change(report, today)))
        RecapChapter.Days -> {
            val best = report.busiest!!
            val year = report.period.span == RecapSpan.Year
            Words(
                if (year) month(best.date) else day(best.date),
                listOf(
                    context.getString(if (year) R.string.recap_big_month else R.string.recap_big_day, minutes(best.ms)),
                    context.getString(R.string.recap_hold),
                ),
            )
        }
        RecapChapter.Clock -> {
            val peak = report.peak!!
            Words(
                context.getString(R.string.recap_hour, hour(peak.hour)),
                listOf(
                    peak.standout?.let { context.getString(R.string.recap_hour_detail, minutes(peak.ms), it.title) } ?: minutes(peak.ms),
                    context.getString(R.string.recap_hold),
                ),
            )
        }
        RecapChapter.Artist -> {
            val artist = report.topArtists.first()
            Words(
                artist.name,
                listOfNotNull(
                    context.getString(R.string.recap_artist_detail, minutes(artist.ms)),
                    report.topArtists.drop(1).take(2).map { it.name }.ifEmpty { null }?.let { context.getString(R.string.recap_then, it.joinToString()) },
                ),
            )
        }
        RecapChapter.Guess -> {
            val top = report.topSongs.first().song
            Words(
                context.getString(R.string.recap_guess),
                when (answered) {
                    null -> emptyList()
                    report.guess.indexOf(top) -> listOf(context.getString(R.string.recap_guess_right))
                    else -> listOf(context.getString(R.string.recap_guess_wrong, top.title))
                },
            )
        }
        RecapChapter.Song -> {
            val top = report.topSongs.first()
            val artist = top.song.artists.joinToString { it.name }
            Words(
                top.song.title,
                listOfNotNull(
                    if (artist.isBlank()) plays(top.plays) else context.getString(R.string.recap_song_detail, artist, plays(top.plays)),
                    report.firstHeard?.let { context.getString(R.string.recap_song_first, format(it, if (it.year == today.year) "MMMMd" else "MMMMdyyyy")) },
                ),
            )
        }
        RecapChapter.Repeat -> {
            val repeat = report.repeat!!
            Words(
                context.getString(R.string.recap_repeat, repeat.plays),
                listOf(context.getString(R.string.recap_repeat_detail, repeat.song.title, day(repeat.date))),
            )
        }
        RecapChapter.New -> Words(
            quantity(R.plurals.recap_new_songs, report.newSongs.size.toLong()),
            listOf(context.getString(R.string.recap_new_detail, report.newSongs.first().song.title)),
        )
        RecapChapter.Card -> Words(recapName(report.period))
    }
}
