package com.shiny.music.playback.lossless

import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

private const val MIN_BUFFER_MS = 1_800L

internal class SyncWindow {
    private var settled = 0
    val ready get() = settled >= 4

    fun sample(deltaMs: Float, advancing: Boolean): Float {
        val error = abs(deltaMs)
        val rate = when {
            error > 75f -> 0.10f
            error > 24f || (settled == 0 && error > 16f) -> 0.05f
            else -> 0f
        }
        settled = if (rate == 0f && advancing) settled + 1 else 0
        return if (deltaMs > 0) 1f - rate else 1f + rate
    }
}

internal fun catchUpTarget(playing: Long, staged: Long, buffered: Long, speed: Float): Long? {
    val lead = (350 * speed).toLong()
    val target = playing + lead
    return target.takeIf {
        playing - staged > 100 * speed && buffered - target >= MIN_BUFFER_MS
    }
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
    var failure = FlacStatus.SwitchBuffering
    var fading = false
    var completed = false
    incoming.volume = 0f
    try {
        completed = withTimeoutOrNull(36_000L) {
            incoming.playbackParameters = parameters
            incoming.seekTo(outgoing.currentPosition + (1_500 * speed).toLong())
            incoming.prepare()
            for (attempt in 0..2) {
                if (!healthy()) return@withTimeoutOrNull false
                incoming.pause()
                incoming.playbackParameters = parameters
                var corrections = 0
                while (healthy()) {
                    val delta = offset()
                    if (delta < -100) {
                        val target = catchUpTarget(outgoing.currentPosition, incoming.currentPosition,
                            incoming.bufferedPosition, speed)
                        if (target != null && corrections < 3) {
                            corrections++
                            incoming.seekTo(target)
                            delay(20)
                            continue
                        }
                        if (delta < -6_000 && corrections == 0) {
                            corrections++
                            incoming.seekTo(outgoing.currentPosition + (4_500 * speed).toLong())
                        }
                    } else if (delta <= 45 && buffered() && incoming.audioFormat != null) break
                    delay(if (delta in -100f..200f) 10L else 60L)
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
                val sync = SyncWindow()
                for (sample in 1..190) {
                    delay(24)
                    if (!healthy()) return@withTimeoutOrNull false
                    if (!buffered()) {
                        failure = FlacStatus.SwitchBuffering
                        break
                    }
                    val delta = offset()
                    if (abs(delta) > 500) break
                    if (incoming.currentPosition - start < 100 * speed) continue
                    val adjustment = sync.sample(delta, incoming.isPlaying)
                    val desired = if (adjustment == 1f) parameters else parameters.withSpeed(speed * adjustment)
                    if (incoming.playbackParameters != desired) incoming.playbackParameters = desired
                    if (!sync.ready || abs(delta) > 16 || incoming.playbackParameters != parameters) continue
                    timber.log.Timber.tag("FlacHandoff").d("Aligned before blend, delta=%.1f ms", delta)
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
