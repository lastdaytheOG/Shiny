package com.shiny.music.together

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class TogetherFollowerTest {

    private class Phone(seed: Int, var position: Double, private val seekGapMs: Long, private val crystal: Double = 1.0) : FollowedPlayer {
        private val random = Random(seed)
        var now = 0L
        private var reported = position.toLong()
        private var nextReportAt = 0L
        private var heardRate = 1f
        private val pending = ArrayDeque<Pair<Long, Float>>()
        private var silentUntil = 0L
        var jumps = 0
        var rateChanges = 0

        override val nowMs get() = now
        override val positionMs get() = reported
        override val steady get() = now >= silentUntil
        override var rate = 1f
            private set

        override fun setRate(rate: Float) {
            if (rate == this.rate) return
            this.rate = rate
            rateChanges++
            pending += now + 1_000 to rate
        }

        override fun jumpTo(positionMs: Long) {
            jumps++
            position = positionMs.toDouble()
            reported = positionMs
            silentUntil = now + seekGapMs + random.nextLong(0, 60)
            pending.clear()
            heardRate = rate
        }

        fun stall(ms: Long) {
            silentUntil = now + ms
        }

        fun advance(ms: Long) {
            repeat(ms.toInt()) {
                now++
                while (pending.isNotEmpty() && pending.first().first <= now) heardRate = pending.removeFirst().second
                if (now >= silentUntil) position += heardRate * crystal
                if (now >= nextReportAt) {
                    reported = position.toLong()
                    nextReportAt = now + random.nextLong(100, 376)
                }
            }
        }
    }

    private class Run(val errors: List<Double>, val phone: Phone) {
        fun worst(fromMs: Int) = errors.subList(fromMs / 10, errors.size).maxOf { abs(it) }
        fun firstSettled(limit: Double) = errors.indices.first { i -> errors.subList(i, minOf(i + 200, errors.size)).all { abs(it) <= limit } } * 10
    }

    private fun session(
        startGap: Double,
        seekGapMs: Long = 220,
        seconds: Int = 90,
        anchorNoiseMs: Int = 12,
        seed: Int = 1,
        crystal: Double = 1.0,
        fresh: Boolean = true,
        rate: Float = 1f,
        events: Map<Long, (Phone) -> Unit> = emptyMap(),
    ): Run {
        val phone = Phone(seed, 30_000 + startGap, seekGapMs, crystal)
        val noise = Random(seed + 100)
        val errors = ArrayList<Double>()
        fun room(at: Long) = 30_000 + at * rate.toDouble()
        val due = events.toSortedMap().entries.toMutableList()
        var anchor = 0
        val follower = TogetherFollower(
            player = phone,
            sleep = { ms ->
                var left = ms
                while (left > 0) {
                    val slice = minOf(10L, left)
                    phone.advance(slice)
                    left -= slice
                    while (due.isNotEmpty() && due.first().key <= phone.now) due.removeAt(0).value(phone)
                    if (phone.now % 5_000 < slice) anchor = noise.nextInt(-anchorNoiseMs, anchorNoiseMs + 1)
                    if (phone.now / 10 > errors.size) errors += phone.position - room(phone.now)
                }
                if (phone.now > seconds * 1000L) throw CancellationException()
            },
            roomRate = { rate },
            roomPosition = { room(phone.now).toLong() + anchor },
            onDrift = {},
        )
        runBlocking { runCatching { follower.follow(fresh) } }
        return Run(errors, phone)
    }

    @Test
    fun `a phone that starts late lands in time and stays there`() {
        for (seed in 1..40) {
            val run = session(startGap = -2_400.0, seed = seed)
            assertTrue("seed $seed settled at ${run.firstSettled(60.0)}", run.firstSettled(60.0) < 20_000)
            assertTrue("seed $seed worst ${run.worst(25_000)}", run.worst(25_000) <= 60)
            assertTrue("seed $seed jumped ${run.phone.jumps}", run.phone.jumps <= 3)
        }
    }

    @Test
    fun `a phone already in time is left alone`() {
        for (seed in 1..40) {
            val run = session(startGap = 0.0, seed = seed)
            assertTrue("seed $seed jumped", run.phone.jumps == 0)
            assertTrue("seed $seed bent ${run.phone.rateChanges}", run.phone.rateChanges <= 4)
            assertTrue("seed $seed worst ${run.worst(0)}", run.worst(0) <= 60)
        }
    }

    @Test
    fun `a small gap closes without a jump or an overshoot`() {
        for (seed in 1..40) for (gap in listOf(-320.0, -90.0, 90.0, 320.0)) {
            val run = session(startGap = gap, seed = seed, fresh = false)
            assertTrue("jumped", run.phone.jumps == 0)
            assertTrue("gap $gap seed $seed settled ${run.firstSettled(60.0)}", run.firstSettled(60.0) < 14_000)
            assertTrue("gap $gap seed $seed worst ${run.worst(16_000)}", run.worst(16_000) <= 60)
        }
    }

    @Test
    fun `a slow phone learns how long its seeks take`() {
        for (seed in 1..40) {
            val run = session(startGap = -3_000.0, seekGapMs = 700, seed = seed)
            assertTrue("seed $seed worst ${run.worst(30_000)}", run.worst(30_000) <= 60)
        }
    }

    @Test
    fun `a stall in the network is caught up once`() {
        for (seed in 1..40) {
            val run = session(startGap = 0.0, seed = seed, events = mapOf(30_000L to { it.stall(3_000) }))
            assertTrue("seed $seed worst ${run.worst(55_000)}", run.worst(55_000) <= 60)
            assertTrue("seed $seed jumped ${run.phone.jumps}", run.phone.jumps <= 2)
        }
    }

    @Test
    fun `phones whose clocks run apart stay together for an hour`() {
        val run = session(startGap = 0.0, seconds = 3_600, crystal = 1.00008, seed = 3)
        assertTrue("worst ${run.worst(0)}", run.worst(0) <= 70)
        assertTrue("jumped", run.phone.jumps == 0)
    }

    @Test
    fun `a slowed-down song is followed at its own speed`() {
        val run = session(startGap = 0.0, rate = 0.85f, seed = 5)
        assertTrue("worst ${run.worst(30_000)}", run.worst(30_000) <= 60)
    }
}
