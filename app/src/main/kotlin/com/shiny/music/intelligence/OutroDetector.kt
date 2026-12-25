package com.shiny.music.intelligence

import kotlin.math.log10

internal object OutroDetector {
    private const val WINDOW_SECONDS = 0.5
    private const val DROP_DB = 6.0
    private const val QUIET_DB = -50.0
    private const val MAX_OUTRO_MS = 45_000L

    fun outroMs(samples: FloatArray, sampleRate: Int): Long? {
        val window = (sampleRate * WINDOW_SECONDS).toInt()
        val count = samples.size / window
        if (count < 20) return null

        val levels = DoubleArray(count) { w ->
            var sum = 0.0
            val start = w * window
            for (i in start until start + window) sum += samples[i].toDouble() * samples[i]
            10.0 * log10(sum / window + 1e-12)
        }
        val body = levels.copyOfRange(count / 5, count * 4 / 5).sorted().let { it[it.size / 2] }
        if (body < QUIET_DB) return null

        var lastLoud = -1
        for (w in count - 1 downTo 0) {
            if (levels[w] >= body - DROP_DB) {
                lastLoud = w
                break
            }
        }
        val outroStart = lastLoud + 1
        if (lastLoud < 0 || outroStart >= count) return null
        val outroMs = (outroStart * WINDOW_SECONDS * 1000).toLong()
        val tailMs = ((count - outroStart) * WINDOW_SECONDS * 1000).toLong()
        if (outroStart < count / 2 || tailMs > MAX_OUTRO_MS) return null
        return outroMs
    }
}
