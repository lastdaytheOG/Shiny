package com.shiny.music.together

import android.os.SystemClock
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * The server's clock, estimated from ping/pong the way NTP does: each round trip gives an
 * offset (server time minus the local time at the midpoint), and the round trip with the
 * least delay is the one to believe, because its midpoint guess can be off by at most half
 * of that delay.
 */
class TogetherClock {
    private val samples = ArrayDeque<Sample>()

    private data class Sample(val rtt: Long, val offset: Long)

    @Volatile
    var offsetMs: Long = 0L
        private set

    @Volatile
    var rttMs: Long = -1L
        private set

    val synced: Boolean get() = rttMs >= 0

    @Synchronized
    fun onPong(clientSent: Long, server: Long, clientReceived: Long) {
        val rtt = clientReceived - clientSent
        if (rtt < 0 || rtt > 15_000) return
        samples.addLast(Sample(rtt, server - (clientSent + rtt / 2)))
        while (samples.size > MaxSamples) samples.removeFirst()
        val best = samples.minBy { it.rtt }
        offsetMs = best.offset
        rttMs = best.rtt
    }

    /** A server timestamp that arrived without a round trip (welcome): good until pings land. */
    @Synchronized
    fun seed(server: Long, clientReceived: Long) {
        if (!synced) offsetMs = server - clientReceived
    }

    @Synchronized
    fun reset() {
        samples.clear()
        offsetMs = 0L
        rttMs = -1L
    }

    fun serverNow(local: Long = SystemClock.elapsedRealtime()): Long = local + offsetMs

    private companion object {
        const val MaxSamples = 10
    }
}

object TogetherSyncPolicy {
    const val InSyncMs = 30L
    const val JumpMs = 450L
    const val FreshJumpMs = 200L
    const val AudioBufferMs = 1_300L
    const val DefaultLeadMs = 150L
    const val MaxLeadMs = 900L

    sealed interface Step {
        data object Hold : Step
        data class Bend(val factor: Float, val forMs: Long) : Step
        data object Jump : Step
    }

    fun expectedPosition(playback: TogetherPlayback, serverNow: Long): Long {
        if (!playback.playing || playback.buffering) return playback.positionMs
        val elapsed = (serverNow - playback.at).coerceAtLeast(0L)
        return playback.positionMs + (elapsed * playback.rate.toDouble()).roundToLong()
    }

    fun step(driftMs: Long, justStarted: Boolean = false): Step {
        val size = abs(driftMs)
        return when {
            size <= InSyncMs -> Step.Hold
            size > (if (justStarted) FreshJumpMs else JumpMs) -> Step.Jump
            else -> {
                val bend = when {
                    size <= 60 -> 0.01f
                    size <= 200 -> 0.03f
                    else -> 0.05f
                }
                Step.Bend(
                    factor = if (driftMs > 0) 1f - bend else 1f + bend,
                    forMs = (size / bend.toDouble()).roundToLong(),
                )
            }
        }
    }

    fun nextLead(leadMs: Long, landedMs: Long): Long =
        if (abs(landedMs) > MaxLeadMs) leadMs
        else (leadMs - (landedMs * 0.7).roundToLong()).coerceIn(0L, MaxLeadMs)
}

class PositionEnvelope {
    private var start = Double.NEGATIVE_INFINITY
    private var firstAt = 0L

    fun add(positionMs: Long, atMs: Long, rate: Float) {
        if (start == Double.NEGATIVE_INFINITY) firstAt = atMs
        start = maxOf(start, positionMs - (atMs - firstAt) * rate.toDouble())
    }

    fun at(atMs: Long, rate: Float): Long = (start + (atMs - firstAt) * rate.toDouble()).roundToLong()
}

interface FollowedPlayer {
    val nowMs: Long
    val positionMs: Long
    val steady: Boolean
    val rate: Float
    fun setRate(rate: Float)
    fun jumpTo(positionMs: Long)
}

suspend fun FollowedPlayer.measure(sleep: suspend (Long) -> Unit, forMs: Long = MeasureMs): Long? {
    val envelope = PositionEnvelope()
    val from = nowMs
    val rate = rate
    while (nowMs - from <= forMs) {
        if (!steady || this.rate != rate) return null
        envelope.add(positionMs, nowMs, rate)
        sleep(MeasureStepMs)
    }
    return if (steady) envelope.at(nowMs, rate) else null
}

private const val DoubtMs = 60L
private const val MeasureMs = 900L
private const val MeasureStepMs = 20L

class TogetherFollower(
    private val player: FollowedPlayer,
    private val sleep: suspend (Long) -> Unit,
    private val roomRate: () -> Float,
    private val roomPosition: () -> Long?,
    private val onDrift: (Long) -> Unit,
) {
    private var leadMs = TogetherSyncPolicy.DefaultLeadMs

    fun leadFor(roomPositionMs: Long): Long = roomPositionMs + (leadMs * roomRate()).toLong()

    suspend fun follow(justStarted: Boolean) {
        var fresh = justStarted
        var landed = false
        var jumps = 0
        var calm = 0
        val bent = player.rate != roomRate()
        player.setRate(roomRate())
        if (bent) sleep(TogetherSyncPolicy.AudioBufferMs)
        while (true) {
            val here = player.measure(sleep)
            val room = roomPosition()
            if (here == null || room == null) {
                sleep(200)
                continue
            }
            var drift = here - room
            if (abs(drift) in TogetherSyncPolicy.InSyncMs + 1..DoubtMs) {
                sleep(600)
                val again = player.measure(sleep)
                val roomAgain = roomPosition()
                if (again != null && roomAgain != null) drift = (drift + again - roomAgain) / 2
            }
            onDrift(drift)
            if (landed) leadMs = TogetherSyncPolicy.nextLead(leadMs, drift)
            landed = false
            when (val step = TogetherSyncPolicy.step(drift, fresh && jumps < 2)) {
                TogetherSyncPolicy.Step.Hold -> {
                    fresh = false
                    jumps = 0
                    sleep(if (calm++ < 2) 1_500 else 6_000)
                }
                is TogetherSyncPolicy.Step.Bend -> {
                    calm = 0
                    fresh = false
                    player.setRate(roomRate() * step.factor)
                    sleep(step.forMs)
                    player.setRate(roomRate())
                    sleep(TogetherSyncPolicy.AudioBufferMs)
                }
                TogetherSyncPolicy.Step.Jump -> {
                    calm = 0
                    if (jumps >= 3) sleep(2_000L shl (jumps - 3).coerceAtMost(2))
                    jumps++
                    val target = roomPosition() ?: continue
                    player.jumpTo(leadFor(target).coerceAtLeast(0L))
                    awaitSteady()
                    sleep(TogetherSyncPolicy.AudioBufferMs)
                    landed = true
                }
            }
        }
    }

    private suspend fun awaitSteady() {
        var waited = 0L
        while (!player.steady && waited < 10_000) {
            sleep(50)
            waited += 50
        }
    }
}
