package com.shiny.music.playback

import kotlin.math.abs
import kotlin.math.floor

internal data class TransitionTiming(
    val bpm: Float?,
    val confidence: Float,
    val outroMs: Long?,
)

internal data class TransitionPlan(
    val overlapMs: Long,
    val blendStartMs: Long?,
    val tempoRatio: Float,
)

internal object TransitionPlanner {
    const val BEATS_PER_BAR = 4
    const val MAX_BARS = 8
    const val MIN_CONFIDENCE = 0.5f
    const val MAX_TEMPO_STRETCH = 0.06f
    const val MAX_OUTRO_BLEND_MS = 16_000L
    private const val MIN_BPM = 60f
    private const val MAX_BPM = 190f

    fun plan(outgoing: TransitionTiming?, incoming: TransitionTiming?, maxOverlapMs: Long, outgoingDurationMs: Long): TransitionPlan {
        val outBpm = outgoing?.bpm?.takeIf { outgoing.confidence >= MIN_CONFIDENCE && it in MIN_BPM..MAX_BPM }
        val inBpm = incoming?.bpm?.takeIf { incoming.confidence >= MIN_CONFIDENCE && it in MIN_BPM..MAX_BPM }
        val ratio = if (outBpm != null && inBpm != null) outBpm / inBpm else 1f
        val tempoRatio = if (abs(ratio - 1f) <= MAX_TEMPO_STRETCH) ratio else 1f

        val overlap = if (outBpm != null) {
            val barMs = BEATS_PER_BAR * 60_000.0 / outBpm
            val bars = floor(maxOverlapMs / barMs).toInt().coerceIn(1, MAX_BARS)
            (bars * barMs).toLong().takeIf { it <= maxOverlapMs } ?: maxOverlapMs
        } else {
            maxOverlapMs
        }

        val outro = outgoing?.outroMs?.takeIf { it > 0 && it < outgoingDurationMs }
        val tail = outro?.let { outgoingDurationMs - it }
        val blendStart = if (outro != null && tail != null &&
            tail >= overlap && tail <= minOf(maxOverlapMs * 2, MAX_OUTRO_BLEND_MS)
        ) outro else null
        val finalOverlap = if (blendStart != null) tail!! else overlap

        return TransitionPlan(overlapMs = finalOverlap, blendStartMs = blendStart, tempoRatio = tempoRatio)
    }
}
