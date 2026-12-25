package com.shiny.music.playback

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sqrt

object VoiceMeter {
    private const val Slots = 512
    private const val FreshUs = 400_000L

    class Reading {
        var level = 0f
        var brightness = 0f
    }

    @Volatile var enabled = false
    @Volatile private var owner: Any? = null
    @Volatile private var positionUs = Long.MIN_VALUE
    @Volatile private var positionAt = 0L
    @Volatile private var written = 0
    private val times = LongArray(Slots)
    private val levels = FloatArray(Slots)
    private val brightness = FloatArray(Slots)
    private var lastTimeUs = Long.MIN_VALUE
    private var low = 0f
    private var voice = 0f
    private var peak = 0.05f

    fun own(sink: Any) {
        if (owner === sink) return
        owner = sink
        clear()
    }

    fun release(sink: Any) {
        if (owner === sink) owner = null
    }

    fun flushed(sink: Any) {
        if (owner === sink) clear()
    }

    private fun clear() {
        written = 0
        positionUs = Long.MIN_VALUE
        lastTimeUs = Long.MIN_VALUE
        low = 0f
        voice = 0f
        peak = 0.05f
    }

    fun position(sink: Any, us: Long) {
        if (!enabled || owner !== sink || us == positionUs) return
        positionUs = us
        positionAt = System.nanoTime()
    }

    fun buffer(sink: Any, source: ByteBuffer, timeUs: Long, format: Format?) {
        if (!enabled || owner !== sink || timeUs == lastTimeUs || format == null) return
        if (format.sampleMimeType != MimeTypes.AUDIO_RAW || format.channelCount <= 0 || format.sampleRate <= 0) return
        val float = format.pcmEncoding == C.ENCODING_PCM_FLOAT
        if (!float && format.pcmEncoding != C.ENCODING_PCM_16BIT) return
        lastTimeUs = timeUs
        val data = source.duplicate().order(ByteOrder.nativeOrder())
        val sampleBytes = if (float) 4 else 2
        val frameBytes = sampleBytes * format.channelCount
        val frames = data.remaining() / frameBytes
        if (frames == 0) return
        val rate = format.sampleRate.toFloat()
        val lowK = (2 * PI * 200 / rate).toFloat().coerceAtMost(1f)
        val voiceK = (2 * PI * 3500 / rate).toFloat().coerceAtMost(1f)
        var sum = 0f
        var crossings = 0
        var previous = voice
        var at = data.position()
        repeat(frames) {
            var x = if (float) data.getFloat(at) else data.getShort(at) / 32768f
            if (format.channelCount > 1) {
                val right = if (float) data.getFloat(at + 4) else data.getShort(at + 2) / 32768f
                x = (x + right) * 0.5f
            }
            low += (x - low) * lowK
            voice += (x - low - voice) * voiceK
            sum += voice * voice
            if ((voice >= 0f) != (previous >= 0f)) crossings++
            previous = voice
            at += frameBytes
        }
        val rms = sqrt(sum / frames)
        peak = maxOf(rms, peak * 0.9995f, 0.02f)
        val slot = written % Slots
        times[slot] = timeUs
        levels[slot] = (rms / peak).coerceIn(0f, 1f)
        val pitch = crossings * rate / (2f * frames)
        brightness[slot] = ((pitch - 250f) / 1500f).coerceIn(0f, 1f)
        written++
    }

    fun read(into: Reading): Boolean {
        val count = written
        val from = positionUs
        if (!enabled || count == 0 || from == Long.MIN_VALUE) return false
        val now = from + ((System.nanoTime() - positionAt) / 1000L).coerceIn(0L, 600_000L)
        for (back in 1..minOf(count, Slots)) {
            val slot = (count - back) % Slots
            val time = times[slot]
            if (time > now) continue
            if (now - time > FreshUs) return false
            into.level = levels[slot]
            into.brightness = brightness[slot]
            return true
        }
        return false
    }
}
