package com.shiny.music.playback.lossless

import android.os.SystemClock
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

private const val MIN_BUFFER_MS = 1_800L
private const val LEAD_MS = 600L
private const val TICK_MS = 20L

internal class SyncWindow {
    private val recent = ArrayDeque<Float>()

    fun clear() = recent.clear()

    fun steady(deltaMs: Float, advancing: Boolean): Float? {
        if (!advancing) {
            recent.clear()
            return null
        }
        recent.addLast(deltaMs)
        if (recent.size > 4) recent.removeFirst()
        if (recent.size < 4 || recent.max() - recent.min() > 12f) return null
        return recent.average().toFloat()
    }
}

internal fun syncTolerance(elapsedMs: Long): Float = when {
    elapsedMs < 1_500 -> 16f
    elapsedMs < 3_000 -> 32f
    else -> 60f
}

internal fun catchUpTarget(playing: Long, staged: Long, buffered: Long, speed: Float, leadMs: Float = 350f): Long? {
    val target = playing + (leadMs * speed).toLong()
    return target.takeIf { target > staged && buffered - target >= MIN_BUFFER_MS }
}

private fun ExoPlayer.refreshPosition() {
    createMessage { _, _ -> }.send()
}

internal suspend fun alignAndBlend(
    outgoing: ExoPlayer,
    incoming: ExoPlayer,
    volume: () -> Float,
    valid: () -> Boolean,
    acceptedMimes: Set<String> = setOf("audio/flac", "audio/alac"),
): FlacStatus? {
    val parameters = outgoing.playbackParameters
    val speed = parameters.speed
    fun healthy() = valid() && incoming.playerError == null && outgoing.isPlaying &&
        outgoing.playbackParameters == parameters && incoming.currentMediaItemIndex == outgoing.currentMediaItemIndex
    fun buffered() = incoming.playbackState == Player.STATE_READY &&
        incoming.bufferedPosition - incoming.currentPosition >= MIN_BUFFER_MS
    fun offset() = (incoming.currentPosition - outgoing.currentPosition) / speed
    suspend fun tick(ms: Long = TICK_MS) {
        outgoing.refreshPosition()
        incoming.refreshPosition()
        delay(ms)
    }
    var failure = FlacStatus.SwitchBuffering
    var fading = false
    var completed = false
    incoming.volume = 0f
    try {
        completed = withTimeoutOrNull(36_000L) {
            outgoing.refreshPosition()
            delay(TICK_MS)
            incoming.playbackParameters = parameters
            incoming.seekTo(outgoing.currentPosition + (LEAD_MS * speed).toLong())
            incoming.prepare()
            var head = 200f
            var resumeCost = 15f
            var firstStart = 0L
            attempts@ for (attempt in 0..5) {
                if (!healthy()) return@withTimeoutOrNull false
                incoming.pause()
                var corrections = 0
                var begunAt = 0f
                while (healthy()) {
                    tick(10)
                    val delta = offset()
                    begunAt = delta
                    if (delta < head / 2) {
                        val target = catchUpTarget(outgoing.currentPosition, incoming.currentPosition,
                            incoming.bufferedPosition, speed, head + 150f)
                        if (target != null && corrections < 3) {
                            corrections++
                            incoming.seekTo(target)
                        } else if (target != null) {
                            failure = FlacStatus.SwitchBuffering
                            continue@attempts
                        } else if (delta < -6_000 && corrections == 0) {
                            corrections++
                            incoming.seekTo(outgoing.currentPosition + (4_500 * speed).toLong())
                        }
                    } else if (delta <= head && buffered() && incoming.audioFormat != null) break
                }
                if (!healthy()) return@withTimeoutOrNull false
                if (incoming.duration <= 0 || outgoing.duration <= 0 ||
                    abs(incoming.duration - outgoing.duration) > 2_000 ||
                    incoming.audioFormat?.sampleMimeType !in acceptedMimes) {
                    failure = FlacStatus.SwitchSource
                    return@withTimeoutOrNull false
                }
                failure = FlacStatus.SwitchFailed
                val start = incoming.currentPosition
                incoming.play()
                if (firstStart == 0L) firstStart = SystemClock.elapsedRealtime()
                val sync = SyncWindow()
                var expected: Float? = null
                for (sample in 1..120) {
                    tick()
                    if (!healthy()) return@withTimeoutOrNull false
                    if (!buffered()) {
                        failure = FlacStatus.SwitchBuffering
                        break
                    }
                    val advancing = incoming.isPlaying && incoming.currentPosition > start
                    val steady = sync.steady(offset(), advancing) ?: continue
                    expected?.let { resumeCost = (resumeCost + it - steady).coerceIn(0f, 120f) }
                    expected = null
                    val tolerance = syncTolerance(SystemClock.elapsedRealtime() - firstStart)
                    if (steady < -tolerance) {
                        head = (begunAt - steady + 30f).coerceIn(60f, 600f)
                        break
                    }
                    if (steady > tolerance) {
                        if (steady > resumeCost) {
                            incoming.pause()
                            delay((steady - resumeCost).toLong())
                            incoming.play()
                            expected = 0f
                        }
                        sync.clear()
                        continue
                    }
                    timber.log.Timber.tag("FlacHandoff").d("Aligned before blend, delta=%.1f ms", steady)
                    fading = true
                    for (step in 1..5) {
                        if (!healthy() || !incoming.isPlaying) return@withTimeoutOrNull false
                        val gain = volume()
                        incoming.volume = gain * (step / 5f)
                        outgoing.volume = gain * (1 - step / 5f)
                        if (step < 5) delay(10)
                    }
                    return@withTimeoutOrNull true
                }
            }
            false
        } ?: false
    } finally {
        if (fading && !completed) {
            incoming.volume = 0f
            if (valid()) outgoing.volume = volume()
        }
    }
    if (completed) return null
    return when (incoming.playerError?.errorCode ?: return failure) {
        in 2000..3999 -> FlacStatus.SwitchSource
        in 4000..5999 -> FlacStatus.SwitchDecoder
        else -> FlacStatus.SwitchSetup
    }
}
