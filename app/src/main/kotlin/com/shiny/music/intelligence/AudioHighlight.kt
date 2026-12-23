package com.shiny.music.intelligence

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.sqrt

internal object AudioHighlight {
    fun detect(samples: FloatArray): Long? {
        val count = samples.size / 2000
        if (count < 80) return null
        val energy = DoubleArray(count)
        val bass = DoubleArray(count)
        val brightness = DoubleArray(count)
        val pulse = DoubleArray(count)
        var low = 0.0
        var previous = 0.0
        for (i in 0 until count) {
            var total = 0.0
            var bottom = 0.0
            var high = 0.0
            var segment = 0.0
            var peak = 0.0
            for (j in 0 until 2000) {
                val x = samples[i * 2000 + j].toDouble()
                low += 0.20 * (x - low)
                bottom += low * low
                high += (x - previous) * (x - previous)
                previous = x
                total += x * x
                segment += x * x
                if (j % 200 == 199) {
                    peak = maxOf(peak, segment)
                    segment = 0.0
                }
            }
            energy[i] = ln(total + 0.0001)
            bass[i] = bottom / (total + 0.0001)
            brightness[i] = high / (total + 0.0001)
            pulse[i] = peak / (total + 0.0001)
        }
        if (energy.max() < -4 || energy.max() - energy.min() < 0.15) return null
        val features = arrayOf(energy, bass, brightness, pulse)
        for (values in features) {
            val mean = values.average()
            val scale = sqrt(values.sumOf { (it - mean) * (it - mean) } / count).coerceAtLeast(0.03)
            for (i in values.indices) values[i] = ((values[i] - mean) / scale).coerceIn(-3.0, 3.0)
        }
        var best = 0.0
        var start = -1
        for (i in 12..count - 24 step 2) {
            var level = 0.0
            var buildup = 0.0
            for (k in 0 until 20) level += energy[i + k] / 20
            for (k in 1..8) buildup += energy[i - k] / 8
            if (level < -0.25) continue
            var nearest = 80.0
            for (j in 0..count - 20) {
                if (abs(j - i) < 36) continue
                var distance = 0.0
                for (k in 0 until 20) {
                    for (v in features) distance += abs(v[i + k] - v[j + k])
                    if (distance >= nearest) break
                }
                nearest = minOf(nearest, distance)
            }
            val score = 2.4 * (1 - nearest / 80) + level + 0.65 * (level - buildup).coerceIn(-1.0, 1.5)
            if (score > best) {
                best = score
                start = i
            }
        }
        return if (start < 0 || best < 0.45) null else start * 500L - 1500L
    }
}
