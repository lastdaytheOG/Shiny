package com.shiny.music.playback.lossless

import java.io.IOException
import java.nio.ByteBuffer

internal class AlacConfig private constructor(
    val frameLength: Int,
    val bits: Int,
    val historyMultiplier: Int,
    val initialHistory: Int,
    val riceLimit: Int,
    val channels: Int,
    val sampleRate: Int,
) {
    val outputBytes get() = if (bits == 16) 2 else if (bits == 32) 4 else 3

    companion object {
        private const val SIZE = 24

        fun parse(data: ByteArray?): AlacConfig? {
            if (data == null || data.size < SIZE) return null
            val at = data.size - SIZE
            val buffer = ByteBuffer.wrap(data)
            fun byte(offset: Int) = data[at + offset].toInt() and 0xFF
            val config = AlacConfig(buffer.getInt(at), byte(5), byte(6), byte(7), byte(8), byte(9), buffer.getInt(at + 20))
            return config.takeIf {
                byte(4) == 0 && it.frameLength in 1..65_536 && it.bits in setOf(16, 20, 24, 32) &&
                    it.channels in 1..2 && it.sampleRate in 1..768_000 && it.riceLimit in 1..30
            }
        }
    }
}

internal class AlacDecoder(private val config: AlacConfig) {
    private class Predictor(val mode: Int, val shift: Int, val riceFactor: Int, val coefficients: IntArray)

    private var data = ByteArray(0)
    private var bitPosition = 0L
    private var bitLimit = 0L
    private val residual = IntArray(config.frameLength)
    private val channels = Array(2) { IntArray(config.frameLength) }
    private val lowBits = Array(2) { IntArray(config.frameLength) }

    fun decode(packet: ByteArray, size: Int, output: ByteBuffer): Int {
        data = packet
        bitPosition = 0
        bitLimit = size * 8L
        while (true) {
            when (val tag = bits(3)) {
                TAG_MONO, TAG_STEREO -> {
                    if (tag == TAG_STEREO != (config.channels == 2)) fail()
                    val frames = element(config.channels)
                    write(frames, output)
                    return frames
                }
                TAG_DATA -> skipData()
                TAG_FILL -> skipFill()
                else -> fail()
            }
        }
    }

    private fun skipData() {
        bits(4)
        val align = bits(1) == 1
        var count = bits(8)
        if (count == 255) count += bits(8)
        if (align) bitPosition = (bitPosition + 7) / 8 * 8
        skip(count * 8L)
    }

    private fun skipFill() {
        var count = bits(4)
        if (count == 15) count += bits(8) - 1
        skip(count * 8L)
    }

    private fun element(count: Int): Int {
        bits(4)
        if (bits(12) != 0) fail()
        val partial = bits(1) == 1
        val lowWidth = bits(2) * 8
        val raw = bits(1) == 1
        val frames = if (partial) bits(32) else config.frameLength
        if (frames !in 1..config.frameLength) fail()
        if (raw) {
            for (frame in 0 until frames) for (channel in 0 until count) channels[channel][frame] = signed(config.bits)
            return frames
        }
        val width = config.bits - lowWidth + count - 1
        if (width !in 1..32) fail()
        val mixShift = bits(8)
        val mixWeight = signed(8)
        val predictors = Array(count) {
            val mode = bits(4)
            val shift = bits(4)
            val riceFactor = bits(3)
            Predictor(mode, shift, riceFactor, IntArray(bits(5)) { signed(16) })
        }
        if (lowWidth > 0) {
            for (frame in 0 until frames) for (channel in 0 until count) lowBits[channel][frame] = bits(lowWidth)
        }
        for (channel in 0 until count) {
            val predictor = predictors[channel]
            readResidual(frames, width, config.historyMultiplier * predictor.riceFactor / 4)
            if (predictor.mode != 0) integrate(residual, residual, frames, width)
            predict(predictor, channels[channel], frames, width)
        }
        if (count == 2 && mixWeight != 0) {
            val (left, right) = channels
            for (frame in 0 until frames) {
                val sum = left[frame]
                val difference = right[frame]
                val first = sum + difference - (mixWeight * difference shr mixShift)
                left[frame] = first
                right[frame] = first - difference
            }
        }
        if (lowWidth > 0) {
            for (channel in 0 until count) {
                val high = channels[channel]
                val low = lowBits[channel]
                for (frame in 0 until frames) high[frame] = high[frame] shl lowWidth or low[frame]
            }
        }
        return frames
    }

    private fun readResidual(count: Int, width: Int, multiplier: Int) {
        var history = config.initialHistory
        var bias = 0
        var at = 0
        while (at < count) {
            val k = minOf(31 - Integer.numberOfLeadingZeros((history ushr 9) + 3), config.riceLimit)
            val value = rice(k, (1 shl k) - 1, width)
            val folded = value + bias
            residual[at++] = (folded ushr 1) xor -(folded and 1)
            history = if (value ushr 16 != 0) 0xFFFF else multiplier * folded + history - (multiplier * history ushr 9)
            bias = 0
            if (history ushr 7 == 0 && at < count) {
                val runK = Integer.numberOfLeadingZeros(history) - 24 + (history + 16 shr 6)
                val run = rice(runK, (1 shl runK) - 1 and (1 shl config.riceLimit) - 1, 16)
                if (run < 0 || run > count - at) fail()
                residual.fill(0, at, at + run)
                at += run
                bias = if (run < 0xFFFF) 1 else 0
                history = 0
            }
        }
    }

    private fun rice(k: Int, multiplier: Int, escapeWidth: Int): Int {
        var prefix = 0
        while (prefix < MAX_PREFIX && bits(1) == 1) prefix++
        if (prefix == MAX_PREFIX) return bits(escapeWidth)
        if (k <= 1) return prefix * multiplier
        val high = bits(k - 1)
        if (high == 0) return prefix * multiplier
        return prefix * multiplier + (high shl 1 or bits(1)) - 1
    }

    private fun integrate(input: IntArray, output: IntArray, count: Int, width: Int) {
        val pad = 32 - width
        var value = 0
        for (at in 0 until count) {
            value = value + input[at] shl pad shr pad
            output[at] = value
        }
    }

    private fun predict(predictor: Predictor, output: IntArray, count: Int, width: Int) {
        val coefficients = predictor.coefficients
        val order = coefficients.size
        if (order == 0) {
            residual.copyInto(output, 0, 0, count)
            return
        }
        if (order == 31) return integrate(residual, output, count, width)
        val pad = 32 - width
        val shift = predictor.shift
        val round = if (shift == 0) 0 else 1 shl shift - 1
        integrate(residual, output, minOf(count, order + 1), width)
        for (at in order + 1 until count) {
            val base = output[at - order - 1]
            var sum = 0
            for (tap in 0 until order) sum += coefficients[tap] * (output[at - 1 - tap] - base)
            val error = residual[at]
            output[at] = error + base + (sum + round shr shift) shl pad shr pad
            if (error == 0) continue
            val direction = if (error > 0) 1 else -1
            var left = error
            for (tap in order - 1 downTo 0) {
                val difference = base - output[at - 1 - tap]
                val sign = Integer.signum(difference) * direction
                coefficients[tap] = (coefficients[tap] - sign).toShort().toInt()
                left -= (order - tap) * (sign * difference shr shift)
                if (left * direction <= 0) break
            }
        }
    }

    private fun write(frames: Int, output: ByteBuffer) {
        for (frame in 0 until frames) {
            for (channel in 0 until config.channels) {
                val value = channels[channel][frame]
                when (config.bits) {
                    16 -> output.putShort(value.toShort())
                    32 -> output.putInt(value)
                    else -> {
                        val wide = if (config.bits == 20) value shl 4 else value
                        output.put(wide.toByte())
                        output.put((wide shr 8).toByte())
                        output.put((wide shr 16).toByte())
                    }
                }
            }
        }
    }

    private fun signed(count: Int): Int = bits(count) shl 32 - count shr 32 - count

    private fun bits(count: Int): Int {
        if (bitPosition + count > bitLimit) fail()
        var left = count
        var value = 0
        while (left > 0) {
            val offset = (bitPosition and 7).toInt()
            val take = minOf(left, 8 - offset)
            val current = data[(bitPosition ushr 3).toInt()].toInt() and 0xFF
            value = value shl take or (current shr 8 - offset - take and (1 shl take) - 1)
            bitPosition += take
            left -= take
        }
        return value
    }

    private fun skip(count: Long) {
        bitPosition += count
        if (bitPosition > bitLimit) fail()
    }

    private fun fail(): Nothing = throw IOException("Invalid ALAC packet")

    private companion object {
        const val TAG_MONO = 0
        const val TAG_STEREO = 1
        const val TAG_DATA = 4
        const val TAG_FILL = 6
        const val MAX_PREFIX = 9
    }
}
