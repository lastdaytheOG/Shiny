package com.shiny.music.export

import kotlin.math.roundToInt
import kotlin.math.sqrt

internal const val RINGTONE_LEVEL_RATE = 4000
internal const val RINGTONE_LEVELS_PER_SECOND = 8
internal const val RINGTONE_FADE_IN = 0.4f
internal const val RINGTONE_MIN_SECONDS = 3f

internal val RingtoneLengths = listOf(10f, 15f, 20f, 30f)

internal fun ringtoneFadeOut(length: Float): Float = (length * 0.12f).coerceIn(0.5f, 2f)

internal fun ringtoneLength(wanted: Float, duration: Float): Float =
    if (duration <= 0f) wanted else wanted.coerceAtMost(duration)

internal fun ringtoneStart(wanted: Float, length: Float, duration: Float): Float =
    wanted.coerceIn(0f, (duration - length).coerceAtLeast(0f))

internal fun ringtoneVolume(at: Float, length: Float, fade: Boolean): Float {
    if (!fade) return 1f
    val rise = (at / RINGTONE_FADE_IN).coerceIn(0f, 1f)
    val fall = ((length - at) / ringtoneFadeOut(length)).coerceIn(0f, 1f)
    return minOf(rise, fall)
}

internal fun ringtoneLevelsOf(pcm: ByteArray): FloatArray {
    val perLevel = RINGTONE_LEVEL_RATE / RINGTONE_LEVELS_PER_SECOND
    val samples = pcm.size / 2
    val levels = FloatArray((samples + perLevel - 1) / perLevel)
    for (i in levels.indices) {
        val from = i * perLevel
        val to = minOf(from + perLevel, samples)
        var sum = 0.0
        for (n in from until to) {
            val value = ((pcm[n * 2 + 1].toInt() shl 8) or (pcm[n * 2].toInt() and 0xFF)) / 32768.0
            sum += value * value
        }
        levels[i] = sqrt(sum / (to - from)).toFloat()
    }
    val peak = levels.maxOrNull() ?: 0f
    if (peak > 0f) for (i in levels.indices) levels[i] = levels[i] / peak
    return levels
}

internal fun loudestStart(levels: FloatArray, length: Float): Float {
    val span = (length * RINGTONE_LEVELS_PER_SECOND).roundToInt()
    if (span <= 0 || levels.size <= span) return 0f
    var sum = 0.0
    for (i in 0 until span) sum += levels[i]
    var best = sum
    var bestAt = 0
    for (i in 1..levels.size - span) {
        sum += levels[i + span - 1] - levels[i - 1]
        if (sum > best + 1e-4) {
            best = sum
            bestAt = i
        }
    }
    return bestAt / RINGTONE_LEVELS_PER_SECOND.toFloat()
}

internal fun levelBetween(levels: FloatArray, from: Float, to: Float): Float {
    if (levels.isEmpty()) return 0f
    val first = (from * RINGTONE_LEVELS_PER_SECOND).toInt()
    val last = maxOf(first, (to * RINGTONE_LEVELS_PER_SECOND).toInt() - 1)
    var top = 0f
    for (i in maxOf(first, 0)..minOf(last, levels.lastIndex)) if (levels[i] > top) top = levels[i]
    return top * sqrt(top)
}

internal fun ringtoneClock(seconds: Float): String {
    val tenths = (seconds.coerceAtLeast(0f) * 10).roundToInt()
    return "%d:%02d.%d".format(java.util.Locale.ROOT, tenths / 600, tenths / 10 % 60, tenths % 10)
}
