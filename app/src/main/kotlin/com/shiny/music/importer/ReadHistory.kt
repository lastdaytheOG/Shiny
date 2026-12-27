package com.shiny.music.importer

import com.shiny.music.db.entities.PlayTiming
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.math.pow

class ReadHistory(val tracks: List<ReadTrack>, val estimated: Boolean, private val rows: Rows) {
    val size: Int get() = rows.size
    val plays: Int by lazy { (0 until rows.size).sumOf { rows.plays[it] } }
    val listenedMs: Long by lazy { (0 until rows.size).sumOf { rows.ms[it] } }
    val first: LocalDate? by lazy { (0 until rows.size).minOfOrNull { rows.at[it] }?.let(::wallDate) }
    val last: LocalDate? by lazy { (0 until rows.size).maxOfOrNull { rows.at[it] }?.let(::wallDate) }

    inline fun forEach(block: (track: Int, key: Long, at: Long, ms: Long, plays: Int, timing: Int) -> Unit) {
        for (i in 0 until size) block(track(i), key(i), at(i), ms(i), plays(i), timing(i))
    }

    fun track(i: Int) = rows.track[i]
    fun key(i: Int) = rows.key[i]
    fun at(i: Int) = rows.at[i]
    fun ms(i: Int) = rows.ms[i]
    fun plays(i: Int) = rows.plays[i]
    fun timing(i: Int) = rows.timing[i].toInt()

    class Rows {
        var size = 0
            private set
        var track = IntArray(1024)
            private set
        var key = LongArray(1024)
            private set
        var at = LongArray(1024)
            private set
        var ms = LongArray(1024)
            private set
        var plays = IntArray(1024)
            private set
        var timing = ByteArray(1024)
            private set

        fun add(track: Int, key: Long, at: Long, ms: Long, plays: Int, timing: Int): Int {
            if (size == this.track.size) {
                val next = size * 2
                this.track = this.track.copyOf(next)
                this.key = this.key.copyOf(next)
                this.at = this.at.copyOf(next)
                this.ms = this.ms.copyOf(next)
                this.plays = this.plays.copyOf(next)
                this.timing = this.timing.copyOf(next)
            }
            this.track[size] = track
            this.key[size] = key
            this.at[size] = at
            this.ms[size] = ms
            this.plays[size] = plays
            this.timing[size] = timing.toByte()
            return size++
        }

        fun grow(row: Int, ms: Long, plays: Int) {
            this.ms[row] += ms
            this.plays[row] += plays
        }
    }

    class Builder(private val estimated: Boolean = false) {
        private val tracks = ArrayList<ReadTrack>()
        private val index = HashMap<String, Int>()
        private val seen = HashMap<Long, HashMap<Int, Int>>()
        private val rows = Rows()

        fun track(track: ReadTrack, key: String = track.key): Int {
            val known = index[key]
            if (known != null) {
                val old = tracks[known]
                if (old.spotifyId == null && track.spotifyId != null) tracks[known] = old.copy(spotifyId = track.spotifyId)
                return known
            }
            tracks += track
            index[key] = tracks.lastIndex
            return tracks.lastIndex
        }

        fun played(track: Int, key: Long, at: Long, ms: Long, plays: Int = 1, timing: Int = PlayTiming.EXACT) {
            if (ms <= 0 || plays < 0 || at <= 0) return
            val byTrack = seen.getOrPut(key) { HashMap(2) }
            val row = byTrack[track]
            if (row != null) rows.grow(row, ms, plays) else byTrack[track] = rows.add(track, key, at, ms, plays, timing)
        }

        fun build() = ReadHistory(tracks, estimated, rows)
    }

    companion object {
        const val MIN_PLAY_MS = 30_000L
        private const val DAY_MS = 86_400_000L
        private const val HALF_LIFE_DAYS = 365.0

        fun wallMs(instant: Instant, zone: ZoneId): Long =
            LocalDateTime.ofInstant(instant, zone).toInstant(ZoneOffset.UTC).toEpochMilli()

        fun wallDate(at: Long): LocalDate = LocalDate.ofEpochDay(Math.floorDiv(at, DAY_MS))

        fun noon(date: LocalDate): Long = date.toEpochDay() * DAY_MS + DAY_MS / 2

        fun dayKey(date: LocalDate): Long = date.toEpochDay()

        fun monthKey(month: YearMonth): Long = -(month.year * 12L + month.monthValue)

        fun weight(plays: Int, at: Long, wallNow: Long): Double =
            plays * 0.5.pow((wallNow - at).coerceAtLeast(0) / DAY_MS / HALF_LIFE_DAYS)
    }
}
