package com.shiny.music.playback.lossless

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.audio.AudioProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

internal class FloatEffects(
    private val beforeSkipping: List<AudioProcessor> = emptyList(),
    private val afterSkipping: List<AudioProcessor> = emptyList(),
) {
    private val skipper = FloatSilenceSkipper()
    private var encoding = C.ENCODING_PCM_FLOAT
    private var sampleRate = 0
    private var inputChannels = 0
    private var outputChannels = 0
    private var scratch = EMPTY
    @Volatile var skipSilence = false

    val outputTimeUs: Long get() = skipper.outputTimeUs

    fun configure(format: Format, restart: Boolean): Int {
        encoding = format.pcmEncoding
        if (!restart && format.sampleRate == sampleRate && format.channelCount == inputChannels) return outputChannels
        sampleRate = format.sampleRate
        inputChannels = format.channelCount
        val input = AudioProcessor.AudioFormat(sampleRate, inputChannels, C.ENCODING_PCM_FLOAT)
        val skipped = configure(beforeSkipping, input)
        skipper.configure(skipped.sampleRate, skipped.channelCount)
        outputChannels = configure(afterSkipping, skipped).channelCount
        return outputChannels
    }

    private fun configure(processors: List<AudioProcessor>, input: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        var format = input
        for (processor in processors) {
            val next = processor.configure(format)
            processor.flush()
            if (processor.isActive) format = next
        }
        return format
    }

    fun process(input: ByteBuffer, timeUs: Long): ByteBuffer {
        skipper.enabled = skipSilence
        val ready = run(beforeSkipping, toFloat(input))
        return run(afterSkipping, skipper.process(ready, timeUs))
    }

    private fun run(processors: List<AudioProcessor>, input: ByteBuffer): ByteBuffer {
        var data = input
        for (processor in processors) {
            if (!data.hasRemaining()) return data
            if (!processor.isActive) continue
            processor.queueInput(data)
            data = processor.output
        }
        return data
    }

    private fun toFloat(input: ByteBuffer): ByteBuffer {
        val source = input.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        if (encoding == C.ENCODING_PCM_FLOAT) return source
        val width = if (encoding == C.ENCODING_PCM_24BIT) 3 else 4
        val samples = source.remaining() / width
        if (scratch.capacity() < samples * 4) scratch = ByteBuffer.allocateDirect(samples * 4).order(ByteOrder.LITTLE_ENDIAN)
        scratch.clear()
        repeat(samples) {
            scratch.putFloat(
                if (width == 3) {
                    val low = source.getShort().toInt() and 0xFFFF
                    ((source.get().toInt() shl 16) or low) / 8_388_608f
                } else {
                    source.getInt() / 2_147_483_648f
                },
            )
        }
        scratch.flip()
        return scratch
    }

    fun mediaTimeUs(sinkTimeUs: Long): Long = skipper.mediaTimeUs(sinkTimeUs)

    fun flush() {
        skipper.flush()
        for (processor in beforeSkipping + afterSkipping) processor.flush()
    }

    fun reset() {
        sampleRate = 0
        scratch = EMPTY
        skipper.flush()
        for (processor in beforeSkipping + afterSkipping) processor.reset()
    }

    private companion object {
        val EMPTY: ByteBuffer = ByteBuffer.allocateDirect(0).order(ByteOrder.LITTLE_ENDIAN)
    }
}

internal class FloatSilenceSkipper {
    var enabled = false
    var outputTimeUs = 0L
        private set
    private var sampleRate = 0
    private var channels = 0
    private var minimumFrames = 0
    private var edgeFrames = 0
    private var held = FloatArray(0)
    private var heldFrames = 0
    private var skipping = false
    private var dropped = 0L
    private var skippedFrames = 0L
    private var audibleSkipUs = 0L
    private val cuts = ArrayDeque<Pair<Long, Long>>()
    private var input = FloatArray(0)
    private var output = FloatArray(0)
    private var written = 0
    private var buffer = ByteBuffer.allocateDirect(0)

    fun configure(sampleRate: Int, channels: Int) {
        this.sampleRate = sampleRate
        this.channels = channels
        minimumFrames = sampleRate * 2
        edgeFrames = sampleRate / 50
        held = FloatArray(0)
        flush()
    }

    fun flush() {
        heldFrames = 0
        skipping = false
        dropped = 0
        skippedFrames = 0
        audibleSkipUs = 0
        cuts.clear()
    }

    fun process(source: ByteBuffer, timeUs: Long): ByteBuffer {
        outputTimeUs = timeUs - toUs(skippedFrames + dropped + heldFrames)
        if (!enabled && heldFrames == 0) return source
        val count = source.remaining() / 4
        val frames = count / channels
        if (input.size < count) input = FloatArray(count)
        source.asFloatBuffer().get(input, 0, count)
        source.position(source.limit())
        val room = (heldFrames + frames) * channels
        if (output.size < room) output = FloatArray(room)
        written = 0
        for (frame in 0 until frames) {
            if (enabled && isSilent(frame)) hold(frame) else {
                release()
                input.copyInto(output, written, frame * channels, (frame + 1) * channels)
                written += channels
            }
        }
        if (buffer.capacity() < written * 4) buffer = ByteBuffer.allocateDirect(written * 4).order(ByteOrder.LITTLE_ENDIAN)
        buffer.clear()
        buffer.asFloatBuffer().put(output, 0, written)
        buffer.limit(written * 4)
        return buffer
    }

    private fun isSilent(frame: Int): Boolean {
        for (at in frame * channels until (frame + 1) * channels) if (abs(input[at]) >= THRESHOLD) return false
        return true
    }

    private fun hold(frame: Int) {
        if (held.isEmpty()) held = FloatArray(minimumFrames * channels)
        input.copyInto(held, heldFrames * channels, frame * channels, (frame + 1) * channels)
        heldFrames++
        if (heldFrames < if (skipping) edgeFrames * 2 else minimumFrames) return
        if (!skipping) {
            emitHeld(edgeFrames)
            dropped = (heldFrames - edgeFrames * 2).toLong()
            skipping = true
        } else {
            dropped += edgeFrames
        }
        held.copyInto(held, 0, (heldFrames - edgeFrames) * channels, heldFrames * channels)
        heldFrames = edgeFrames
    }

    private fun release() {
        if (heldFrames == 0) return
        if (skipping) {
            val extra = heldFrames - edgeFrames
            held.copyInto(held, 0, extra * channels, heldFrames * channels)
            dropped += extra
            heldFrames = edgeFrames
            skippedFrames += dropped
            cuts.addLast(outputTimeUs + toUs((written / channels).toLong()) to toUs(skippedFrames))
            dropped = 0
            skipping = false
        }
        emitHeld(heldFrames)
        heldFrames = 0
    }

    private fun emitHeld(frames: Int) {
        val end = written + frames * channels
        if (output.size < end) output = output.copyOf(end + input.size)
        held.copyInto(output, written, 0, frames * channels)
        written = end
    }

    fun mediaTimeUs(sinkTimeUs: Long): Long {
        while (cuts.isNotEmpty() && cuts.first().first <= sinkTimeUs) audibleSkipUs = cuts.removeFirst().second
        return sinkTimeUs + audibleSkipUs
    }

    private fun toUs(frames: Long) = if (sampleRate == 0) 0L else frames * C.MICROS_PER_SECOND / sampleRate

    private companion object {
        const val THRESHOLD = 256f / 32_768f
    }
}
