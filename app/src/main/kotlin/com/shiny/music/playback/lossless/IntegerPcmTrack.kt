package com.shiny.music.playback.lossless

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import androidx.media3.exoplayer.audio.AudioSink
import java.nio.ByteBuffer
import java.nio.ByteOrder

internal fun widerEncodings(encoding: Int): List<Int> = when (encoding) {
    AudioFormat.ENCODING_PCM_16BIT, AudioFormat.ENCODING_PCM_FLOAT ->
        listOf(AudioFormat.ENCODING_PCM_24BIT_PACKED, AudioFormat.ENCODING_PCM_32BIT)
    AudioFormat.ENCODING_PCM_24BIT_PACKED -> listOf(AudioFormat.ENCODING_PCM_32BIT)
    else -> emptyList()
}

internal fun pcmBytes(encoding: Int): Int = when (encoding) {
    AudioFormat.ENCODING_PCM_16BIT -> 2
    AudioFormat.ENCODING_PCM_24BIT_PACKED -> 3
    else -> 4
}

internal fun widenPcm(input: ByteBuffer, from: Int, output: ByteBuffer, to: Int, samples: Int) {
    val isFloat = from == AudioFormat.ENCODING_PCM_FLOAT
    val packed = to == AudioFormat.ENCODING_PCM_24BIT_PACKED
    repeat(samples) {
        val value = if (isFloat) {
            Math.round(input.getFloat() * 8_388_608.0).coerceIn(-8_388_608L, 8_388_607L).toInt()
        } else {
            input.getShort().toInt() shl 8
        }
        if (packed) {
            output.put(value.toByte())
            output.put((value shr 8).toByte())
            output.put((value shr 16).toByte())
        } else {
            output.putInt(value shl 8)
        }
    }
}

internal class IntegerPcmTrack(
    attributes: AudioAttributes,
    config: AudioSink.AudioTrackConfig,
    output: AudioFormat,
    session: Int,
) : AudioTrack(
    attributes,
    output,
    config.bufferSize / (pcmBytes(config.encoding) * output.channelCount) * pcmBytes(output.encoding) * output.channelCount,
    MODE_STREAM,
    session,
) {
    private val from = config.encoding
    private val to = output.encoding
    private val channels = output.channelCount
    private val inputFrame = pcmBytes(from) * channels
    private val outputFrame = pcmBytes(to) * channels
    private val scratch = ByteBuffer.allocateDirect(CHUNK_FRAMES * outputFrame).order(ByteOrder.LITTLE_ENDIAN)

    override fun write(audioData: ByteBuffer, sizeInBytes: Int, writeMode: Int): Int {
        val start = audioData.position()
        val source = audioData.duplicate().order(ByteOrder.nativeOrder())
        var done = 0
        while (done < sizeInBytes / inputFrame) {
            val frames = minOf(CHUNK_FRAMES, sizeInBytes / inputFrame - done)
            source.position(start + done * inputFrame)
            scratch.clear()
            widenPcm(source, from, scratch, to, frames * channels)
            scratch.flip()
            val written = super.write(scratch, scratch.remaining(), writeMode)
            if (written < 0) {
                if (done == 0) return written
                break
            }
            done += written / outputFrame
            if (written < frames * outputFrame) break
        }
        audioData.position(start + done * inputFrame)
        return done * inputFrame
    }

    private companion object {
        const val CHUNK_FRAMES = 1024
    }
}
