package com.shiny.music.playback

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.Metadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.ParserException
import androidx.media3.common.util.ParsableByteArray
import androidx.media3.extractor.ConstantBitrateSeekMap
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorInput
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.TrackOutput
import androidx.media3.extractor.metadata.id3.Id3Decoder
import androidx.media3.extractor.metadata.id3.TextInformationFrame
import java.io.EOFException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.CharacterCodingException
import kotlin.math.pow
import kotlin.math.roundToInt

internal class LocalExtractorsFactory : ExtractorsFactory {
    private val standard = DefaultExtractorsFactory()
    override fun createExtractors(): Array<Extractor> = arrayOf(PcmFileExtractor(), *standard.createExtractors())
    override fun createExtractors(uri: Uri, responseHeaders: Map<String, List<String>>): Array<Extractor> =
        arrayOf(PcmFileExtractor(), *standard.createExtractors(uri, responseHeaders))
}

internal data class PcmLayout(
    val channels: Int,
    val sampleRate: Int,
    val sampleBytes: Int,
    val isFloat: Boolean,
    val bigEndian: Boolean = false,
    val signedBytes: Boolean = false,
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

    fun normalise(data: ByteArray, size: Int) {
        if (sampleBytes == 1) {
            if (signedBytes) for (at in 0 until size) data[at] = (data[at].toInt() xor 0x80).toByte()
        } else if (bigEndian) {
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

    private fun valid() = channels in 1..8 && sampleRate in 1..1_536_000 && sampleBytes in 1..4 && (!isFloat || sampleBytes == 4)

    companion object {
        fun aiff(comm: ByteArray, compressed: Boolean): PcmLayout? {
            if (comm.size < if (compressed) 22 else 18) return null
            val data = ByteBuffer.wrap(comm)
            val bits = data.getShort(6).toInt()
            val exponent = (data.getShort(8).toInt() and 0x7FFF) - 16383
            val mantissa = data.getInt(10).toLong() and 0xFFFFFFFFL
            val rate = (mantissa * 2.0.pow(exponent - 31)).takeIf { it in 1.0..1_536_000.0 }?.roundToInt() ?: return null
            val type = if (compressed) String(comm, 18, 4, Charsets.ISO_8859_1) else "NONE"
            val isFloat = type.equals("fl32", ignoreCase = true)
            if (!isFloat && type !in setOf("NONE", "twos", "sowt", "in24", "in32")) return null
            return PcmLayout(data.getShort(0).toInt(), rate, (bits + 7) / 8, isFloat, type != "sowt", true).takeIf { it.valid() }
        }

        fun wav(fmt: ByteArray): PcmLayout? {
            if (fmt.size < 16) return null
            val data = ByteBuffer.wrap(fmt).order(ByteOrder.LITTLE_ENDIAN)
            var type = data.getShort(0).toInt() and 0xFFFF
            if (type == WAV_EXTENSIBLE) type = if (fmt.size >= 26) data.getShort(24).toInt() and 0xFFFF else return null
            if (type != WAV_PCM && type != WAV_FLOAT) return null
            val channels = data.getShort(2).toInt()
            val frameBytes = data.getShort(12).toInt()
            if (channels !in 1..8 || frameBytes % channels != 0) return null
            return PcmLayout(channels, data.getInt(4), frameBytes / channels, type == WAV_FLOAT).takeIf { it.valid() }
        }

        private const val WAV_PCM = 1
        private const val WAV_FLOAT = 3
        private const val WAV_EXTENSIBLE = 0xFFFE
    }
}

internal class PcmFileExtractor : Extractor {
    private enum class Container { Wav, Aiff, Aifc }

    private lateinit var output: ExtractorOutput
    private lateinit var track: TrackOutput
    private var container: Container? = null
    private var layout: PcmLayout? = null
    private var infoTags: Metadata? = null
    private var id3Tags: Metadata? = null
    private var dataStart = UNKNOWN
    private var dataEnd = 0L
    private var prepared = false
    private val packet = ParsableByteArray()

    override fun sniff(input: ExtractorInput): Boolean {
        val head = ByteArray(12)
        if (!input.peekFully(head, 0, 12, true)) return false
        val kind = containerOf(head) ?: return false
        if (kind != Container.Wav) return true
        val chunk = ByteArray(8)
        var peeked = 0L
        while (peeked < MAX_SNIFF_BYTES && input.peekFully(chunk, 0, 8, true)) {
            val size = chunkSize(chunk, kind)
            when (chunkName(chunk)) {
                "fmt " -> {
                    if (size > MAX_HEADER_BYTES) return false
                    val body = ByteArray(size.toInt())
                    return input.peekFully(body, 0, body.size, true) && PcmLayout.wav(body) != null
                }
                "data" -> return false
            }
            val padded = size + (size and 1L)
            peeked += padded + 8
            if (peeked >= MAX_SNIFF_BYTES || !input.advancePeekPosition(padded.toInt(), true)) return false
        }
        return false
    }

    private fun containerOf(head: ByteArray): Container? {
        val text = String(head, Charsets.ISO_8859_1)
        return when {
            text.startsWith("RIFF") && text.endsWith("WAVE") -> Container.Wav
            text.startsWith("FORM") && text.endsWith("AIFF") -> Container.Aiff
            text.startsWith("FORM") && text.endsWith("AIFC") -> Container.Aifc
            else -> null
        }
    }

    private fun chunkName(header: ByteArray) = String(header, 0, 4, Charsets.ISO_8859_1)

    private fun chunkSize(header: ByteArray, kind: Container): Long =
        ByteBuffer.wrap(header).order(if (kind == Container.Wav) ByteOrder.LITTLE_ENDIAN else ByteOrder.BIG_ENDIAN)
            .getInt(4).toLong() and 0xFFFFFFFFL

    override fun init(output: ExtractorOutput) {
        this.output = output
        track = output.track(0, C.TRACK_TYPE_AUDIO)
        output.endTracks()
    }

    override fun read(input: ExtractorInput, seekPosition: PositionHolder): Int {
        if (!prepared) {
            val next = try {
                readChunk(input)
            } catch (e: EOFException) {
                if (layout == null || dataStart < 0) throw e
                END
            }
            if (next == CONTINUE) return Extractor.RESULT_CONTINUE
            if (next != END) {
                seekPosition.position = next
                return Extractor.RESULT_SEEK
            }
            prepare(input.length)
            if (input.position != dataStart) {
                seekPosition.position = dataStart
                return Extractor.RESULT_SEEK
            }
        }
        if (input.position < dataStart) {
            seekPosition.position = dataStart
            return Extractor.RESULT_SEEK
        }
        return readSamples(input)
    }

    private fun readChunk(input: ExtractorInput): Long {
        val kind = container ?: ByteArray(12).let { head ->
            input.readFully(head, 0, 12)
            containerOf(head) ?: throw ParserException.createForMalformedContainer("Not a WAV or AIFF file", null)
        }.also { container = it }
        val header = ByteArray(8)
        if (!input.readFully(header, 0, 8, true)) return END
        val name = chunkName(header)
        val size = chunkSize(header, kind)
        val start = input.position
        val length = input.length
        var end = start + size + (size and 1L)
        when {
            name == "fmt " && kind == Container.Wav && size <= MAX_HEADER_BYTES -> layout = PcmLayout.wav(body(input, size)) ?: unsupported()
            name == "COMM" && kind != Container.Wav && size <= MAX_HEADER_BYTES ->
                layout = PcmLayout.aiff(body(input, size), kind == Container.Aifc) ?: unsupported()
            name.equals("ID3 ", ignoreCase = true) && size <= MAX_TAG_BYTES -> {
                val body = body(input, size)
                id3Tags = Id3Decoder().decode(body, body.size)
            }
            name == "LIST" && size <= MAX_LIST_BYTES -> infoTags = readInfo(body(input, size)) ?: infoTags
            name == "data" && kind == Container.Wav || name == "SSND" && kind != Container.Wav -> {
                dataStart = start
                if (kind != Container.Wav) dataStart += 8 + (ByteBuffer.wrap(body(input, 8)).getInt(0).toLong() and 0xFFFFFFFFL)
                val open = size == 0L || size == 0xFFFFFFFFL
                dataEnd = if (open) Long.MAX_VALUE else start + size
                if (open || length == UNKNOWN && layout != null) return END
            }
        }
        if (length != UNKNOWN && end >= length) return END
        return if (end == input.position) CONTINUE else end
    }

    private fun body(input: ExtractorInput, size: Long) = ByteArray(size.toInt()).also { input.readFully(it, 0, it.size) }

    private fun unsupported(): Nothing = throw ParserException.createForUnsupportedContainerFeature("Unsupported PCM encoding")

    private fun readInfo(body: ByteArray): Metadata? {
        if (body.size < 4 || String(body, 0, 4, Charsets.ISO_8859_1) != "INFO") return null
        val data = ByteBuffer.wrap(body).order(ByteOrder.LITTLE_ENDIAN)
        val frames = mutableListOf<Metadata.Entry>()
        var at = 4
        while (at + 8 <= body.size) {
            val size = data.getInt(at + 4)
            if (size < 0 || size > body.size - at - 8) break
            val frame = InfoFrames[String(body, at, 4, Charsets.ISO_8859_1)]
            val text = text(body, at + 8, size)
            if (frame != null && text.isNotEmpty()) frames += TextInformationFrame(frame, null, listOf(text))
            at += 8 + size + (size and 1)
        }
        return if (frames.isEmpty()) null else Metadata(frames)
    }

    private fun text(body: ByteArray, at: Int, size: Int): String {
        val raw = ByteBuffer.wrap(body, at, size)
        val decoded = try {
            Charsets.UTF_8.newDecoder().decode(raw).toString()
        } catch (_: CharacterCodingException) {
            String(body, at, size, Charsets.ISO_8859_1)
        }
        return decoded.substringBefore('\u0000').trim()
    }

    private fun prepare(length: Long) {
        val audio = layout
        if (audio == null || dataStart < 0) throw ParserException.createForMalformedContainer("No PCM audio", null)
        if (length != UNKNOWN) dataEnd = minOf(dataEnd, length)
        val bitrate = audio.frameBytes * audio.sampleRate * 8
        track.format(
            Format.Builder()
                .setContainerMimeType(if (container == Container.Wav) MimeTypes.AUDIO_WAV else "audio/aiff")
                .setSampleMimeType(MimeTypes.AUDIO_RAW)
                .setAverageBitrate(bitrate)
                .setPeakBitrate(bitrate)
                .setMaxInputSize(packetBytes(audio))
                .setChannelCount(audio.channels)
                .setSampleRate(audio.sampleRate)
                .setPcmEncoding(audio.encoding)
                .setMetadata(infoTags?.copyWithAppendedEntriesFrom(id3Tags) ?: id3Tags)
                .build(),
        )
        val end = if (dataEnd == Long.MAX_VALUE) UNKNOWN
        else dataStart + (dataEnd - dataStart).coerceAtLeast(0) / audio.frameBytes * audio.frameBytes
        output.seekMap(ConstantBitrateSeekMap(end, dataStart, bitrate, audio.frameBytes))
        prepared = true
    }

    private fun packetBytes(audio: PcmLayout) = maxOf(1, audio.sampleRate / PACKETS_PER_SECOND) * audio.frameBytes

    private fun readSamples(input: ExtractorInput): Int {
        val audio = layout ?: return Extractor.RESULT_END_OF_INPUT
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
        audio.normalise(packet.data, size)
        track.sampleData(packet, size)
        val timeUs = offset / audio.frameBytes * C.MICROS_PER_SECOND / audio.sampleRate
        track.sampleMetadata(timeUs, C.BUFFER_FLAG_KEY_FRAME, size, 0, null)
        return Extractor.RESULT_CONTINUE
    }

    override fun seek(position: Long, timeUs: Long) {
        if (!prepared && position == 0L) {
            container = null
            layout = null
            infoTags = null
            id3Tags = null
            dataStart = UNKNOWN
        }
    }

    override fun release() = Unit

    private companion object {
        const val UNKNOWN = -1L
        const val CONTINUE = -1L
        const val END = -2L
        const val MAX_SNIFF_BYTES = 64L * 1024
        const val MAX_HEADER_BYTES = 1024L
        const val MAX_LIST_BYTES = 256L * 1024
        const val MAX_TAG_BYTES = 16L * 1024 * 1024
        const val PACKETS_PER_SECOND = 10
        val InfoFrames = mapOf("INAM" to "TIT2", "IART" to "TPE1", "IPRD" to "TALB", "ICRD" to "TDRC", "ITRK" to "TRCK", "IGNR" to "TCON")
    }
}
