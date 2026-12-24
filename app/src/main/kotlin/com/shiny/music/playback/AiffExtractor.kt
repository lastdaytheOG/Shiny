package com.shiny.music.playback

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.DataReader
import androidx.media3.common.Format
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Metadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.ParserException
import androidx.media3.common.util.ParsableByteArray
import androidx.media3.extractor.ConstantBitrateSeekMap
import androidx.media3.extractor.DefaultExtractorInput
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.DiscardingTrackOutput
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorInput
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.TrackOutput
import androidx.media3.extractor.metadata.id3.Id3Decoder
import java.io.EOFException
import java.io.FileInputStream
import java.nio.ByteBuffer
import kotlin.math.pow
import kotlin.math.roundToInt

internal class LocalExtractorsFactory : ExtractorsFactory {
    private val standard = DefaultExtractorsFactory()
    override fun createExtractors(): Array<Extractor> = arrayOf(AiffExtractor(), *standard.createExtractors())
    override fun createExtractors(uri: Uri, responseHeaders: Map<String, List<String>>): Array<Extractor> =
        arrayOf(AiffExtractor(), *standard.createExtractors(uri, responseHeaders))
}

internal data class AiffFormat(
    val channels: Int,
    val sampleRate: Int,
    val sampleBytes: Int,
    val isFloat: Boolean,
    val littleEndian: Boolean,
) {
    val frameBytes get() = channels * sampleBytes
    val encoding: Int
        get() = when {
            isFloat -> C.ENCODING_PCM_FLOAT
            sampleBytes == 1 -> C.ENCODING_PCM_8BIT
            sampleBytes == 2 -> C.ENCODING_PCM_16BIT
            sampleBytes == 3 -> C.ENCODING_PCM_24BIT
            else -> C.ENCODING_PCM_32BIT
        }

    fun toLittleEndian(data: ByteArray, size: Int) {
        if (sampleBytes == 1) {
            for (at in 0 until size) data[at] = (data[at].toInt() xor 0x80).toByte()
        } else if (!littleEndian) {
            for (sample in 0..size - sampleBytes step sampleBytes) {
                var low = sample
                var high = sample + sampleBytes - 1
                while (low < high) {
                    val swap = data[low]
                    data[low++] = data[high]
                    data[high--] = swap
                }
            }
        }
    }

    companion object {
        fun parse(comm: ByteArray, compressed: Boolean): AiffFormat? {
            if (comm.size < if (compressed) 22 else 18) return null
            val data = ByteBuffer.wrap(comm)
            val channels = data.getShort(0).toInt()
            val bits = data.getShort(6).toInt()
            val exponent = (data.getShort(8).toInt() and 0x7FFF) - 16383
            val mantissa = data.getInt(10).toLong() and 0xFFFFFFFFL
            val rate = (mantissa * 2.0.pow(exponent - 31)).takeIf { it in 1.0..1_536_000.0 }?.roundToInt() ?: return null
            val type = if (compressed) String(comm, 18, 4, Charsets.ISO_8859_1) else "NONE"
            val isFloat = type.equals("fl32", ignoreCase = true)
            if (!isFloat && type !in setOf("NONE", "twos", "sowt", "in24", "in32")) return null
            if (channels !in 1..8 || bits !in 1..32 || isFloat && bits != 32) return null
            return AiffFormat(channels, rate, (bits + 7) / 8, isFloat, type == "sowt")
        }
    }
}

internal class AiffExtractor : Extractor {
    private lateinit var output: ExtractorOutput
    private lateinit var track: TrackOutput
    private var compressed = false
    private var formReached = false
    private var format: AiffFormat? = null
    private var tags: Metadata? = null
    private var dataStart = C.INDEX_UNSET.toLong()
    private var dataEnd = 0L
    private var prepared = false
    private val packet = ParsableByteArray()

    override fun sniff(input: ExtractorInput): Boolean {
        val head = ByteArray(12)
        return input.peekFully(head, 0, 12, true) && isAiff(head)
    }

    private fun isAiff(head: ByteArray): Boolean {
        val text = String(head, Charsets.ISO_8859_1)
        return text.startsWith("FORM") && (text.endsWith("AIFF") || text.endsWith("AIFC"))
    }

    override fun init(output: ExtractorOutput) {
        this.output = output
        track = output.track(0, C.TRACK_TYPE_AUDIO)
        output.endTracks()
    }

    override fun read(input: ExtractorInput, seekPosition: PositionHolder): Int {
        if (!prepared) {
            val jump = try {
                readChunk(input)
            } catch (e: EOFException) {
                if (format == null || dataStart < 0) throw e
                END
            }
            when (jump) {
                CONTINUE -> return Extractor.RESULT_CONTINUE
                END -> {
                    prepare(input.length)
                    if (input.position != dataStart) {
                        seekPosition.position = dataStart
                        return Extractor.RESULT_SEEK
                    }
                }
                else -> {
                    seekPosition.position = jump
                    return Extractor.RESULT_SEEK
                }
            }
        }
        if (input.position < dataStart) {
            seekPosition.position = dataStart
            return Extractor.RESULT_SEEK
        }
        return readSamples(input)
    }

    private fun readChunk(input: ExtractorInput): Long {
        if (!formReached) {
            val head = ByteArray(12)
            input.readFully(head, 0, 12)
            if (!isAiff(head)) throw ParserException.createForMalformedContainer("Not an AIFF file", null)
            compressed = head[11] == 'C'.code.toByte()
            formReached = true
        }
        val header = ByteArray(8)
        if (!input.readFully(header, 0, 8, true)) return END
        val name = String(header, 0, 4, Charsets.ISO_8859_1)
        val size = ByteBuffer.wrap(header).getInt(4).toLong() and 0xFFFFFFFFL
        val start = input.position
        val end = start + size + (size and 1L)
        when {
            name == "COMM" && size <= MAX_COMM_BYTES -> {
                val body = ByteArray(size.toInt())
                input.readFully(body, 0, body.size)
                format = AiffFormat.parse(body, compressed)
                    ?: throw ParserException.createForUnsupportedContainerFeature("Unsupported AIFF encoding")
            }
            (name == "ID3 " || name == "id3 ") && size <= MAX_TAG_BYTES -> {
                val body = ByteArray(size.toInt())
                input.readFully(body, 0, body.size)
                tags = Id3Decoder().decode(body, body.size)
            }
            name == "SSND" -> {
                val body = ByteArray(8)
                input.readFully(body, 0, 8)
                dataStart = start + 8 + (ByteBuffer.wrap(body).getInt(0).toLong() and 0xFFFFFFFFL)
                dataEnd = if (size > 8) start + size else Long.MAX_VALUE
                if (input.length == C.LENGTH_UNSET.toLong() && format != null) return END
            }
        }
        val length = input.length
        return when {
            length != C.LENGTH_UNSET.toLong() && end >= length -> END
            end == input.position -> CONTINUE
            else -> end
        }
    }

    private fun prepare(length: Long) {
        val audio = format
        if (audio == null || dataStart < 0) throw ParserException.createForMalformedContainer("AIFF without audio", null)
        if (length != C.LENGTH_UNSET.toLong()) dataEnd = minOf(dataEnd, length)
        val bitrate = audio.frameBytes * audio.sampleRate * 8
        track.format(
            Format.Builder()
                .setContainerMimeType("audio/aiff")
                .setSampleMimeType(MimeTypes.AUDIO_RAW)
                .setAverageBitrate(bitrate)
                .setPeakBitrate(bitrate)
                .setMaxInputSize(packetBytes(audio))
                .setChannelCount(audio.channels)
                .setSampleRate(audio.sampleRate)
                .setPcmEncoding(audio.encoding)
                .setMetadata(tags)
                .build(),
        )
        val end = if (dataEnd == Long.MAX_VALUE) C.LENGTH_UNSET.toLong()
        else dataStart + (dataEnd - dataStart).coerceAtLeast(0) / audio.frameBytes * audio.frameBytes
        output.seekMap(ConstantBitrateSeekMap(end, dataStart, bitrate, audio.frameBytes))
        prepared = true
    }

    private fun packetBytes(audio: AiffFormat) = maxOf(1, audio.sampleRate / PACKETS_PER_SECOND) * audio.frameBytes

    private fun readSamples(input: ExtractorInput): Int {
        val audio = format ?: return Extractor.RESULT_END_OF_INPUT
        val offset = input.position - dataStart
        val misaligned = (offset % audio.frameBytes).toInt()
        if (misaligned != 0) {
            input.skipFully(audio.frameBytes - misaligned)
            return Extractor.RESULT_CONTINUE
        }
        val remaining = (dataEnd - input.position).coerceAtLeast(0)
        val size = minOf(packetBytes(audio).toLong(), remaining - remaining % audio.frameBytes).toInt()
        if (size == 0) return Extractor.RESULT_END_OF_INPUT
        packet.reset(size)
        try {
            if (!input.readFully(packet.data, 0, size, true)) return Extractor.RESULT_END_OF_INPUT
        } catch (_: EOFException) {
            return Extractor.RESULT_END_OF_INPUT
        }
        audio.toLittleEndian(packet.data, size)
        track.sampleData(packet, size)
        val timeUs = offset / audio.frameBytes * C.MICROS_PER_SECOND / audio.sampleRate
        track.sampleMetadata(timeUs, C.BUFFER_FLAG_KEY_FRAME, size, 0, null)
        return Extractor.RESULT_CONTINUE
    }

    override fun seek(position: Long, timeUs: Long) {
        if (!prepared && position == 0L) {
            formReached = false
            format = null
            tags = null
            dataStart = C.INDEX_UNSET.toLong()
        }
    }

    override fun release() = Unit

    private companion object {
        const val CONTINUE = -1L
        const val END = -2L
        const val MAX_COMM_BYTES = 1024L
        const val MAX_TAG_BYTES = 16L * 1024 * 1024
        const val PACKETS_PER_SECOND = 10
    }
}

internal data class AiffTags(val durationMs: Long, val metadata: MediaMetadata)

internal fun readAiffTags(file: FileInputStream): AiffTags? {
    val channel = file.channel
    val length = channel.size()
    var format: Format? = null
    var seekMap: SeekMap? = null
    val extractor = AiffExtractor()
    extractor.init(object : ExtractorOutput {
        private val discard = DiscardingTrackOutput()
        override fun track(id: Int, type: Int): TrackOutput = object : TrackOutput by discard {
            override fun format(value: Format) {
                format = value
            }
        }

        override fun endTracks() = Unit
        override fun seekMap(value: SeekMap) {
            seekMap = value
        }
    })
    val reader = DataReader { buffer, offset, count -> file.read(buffer, offset, count) }
    val holder = PositionHolder()
    channel.position(0)
    var input = DefaultExtractorInput(reader, 0, length)
    repeat(MAX_CHUNKS) {
        val result = extractor.read(input, holder)
        val map = seekMap
        if (map != null) {
            val tags = MediaMetadata.Builder().populateFromMetadata(format?.metadata ?: Metadata()).build()
            return AiffTags(map.durationUs / 1000, tags).takeIf { it.durationMs > 0 }
        }
        if (result == Extractor.RESULT_END_OF_INPUT) return null
        if (result == Extractor.RESULT_SEEK) {
            channel.position(holder.position)
            input = DefaultExtractorInput(reader, holder.position, length)
        }
    }
    return null
}

private const val MAX_CHUNKS = 512
