package com.shiny.music.playback

import androidx.media3.common.C
import androidx.media3.common.DataReader
import androidx.media3.common.Format
import androidx.media3.common.util.ParsableByteArray
import androidx.media3.extractor.DefaultExtractorInput
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.TrackOutput
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File

class AiffExtractorTest {
    private fun chunk(name: String, body: ByteArray) = ByteArrayOutputStream().also { bytes ->
        DataOutputStream(bytes).apply {
            write(name.toByteArray())
            writeInt(body.size)
            write(body)
            if (body.size % 2 == 1) write(0)
        }
    }.toByteArray()

    private fun aiff(audio: ByteArray, bits: Int, type: String? = null, rate: Int = 44_100, tag: ByteArray? = null): ByteArray {
        val comm = ByteArrayOutputStream().also { bytes ->
            DataOutputStream(bytes).apply {
                writeShort(2)
                writeInt(audio.size / (2 * ((bits + 7) / 8)))
                writeShort(bits)
                val exponent = 31 - Integer.numberOfLeadingZeros(rate)
                writeShort(16383 + exponent)
                writeInt(rate shl (31 - exponent))
                writeInt(0)
                type?.let { write(it.toByteArray()); writeShort(0) }
            }
        }.toByteArray()
        val body = (if (type == null) "AIFF" else "AIFC").toByteArray() + chunk("COMM", comm) +
            chunk("SSND", ByteArray(8) + audio) + (tag?.let { chunk("ID3 ", it) } ?: ByteArray(0))
        return chunk("FORM", body)
    }

    private fun id3(vararg frames: Pair<String, String>): ByteArray {
        val body = ByteArrayOutputStream().also { bytes ->
            DataOutputStream(bytes).apply {
                for ((id, text) in frames) {
                    write(id.toByteArray())
                    writeInt(text.length + 1)
                    writeShort(0)
                    write(0)
                    write(text.toByteArray(Charsets.ISO_8859_1))
                }
            }
        }.toByteArray()
        check(body.size < 128)
        return "ID3".toByteArray() + byteArrayOf(3, 0, 0, 0, 0, 0, body.size.toByte()) + body
    }

    private class Result(val format: Format, val map: SeekMap, val audio: ByteArray, val times: List<Long>)

    private fun play(file: ByteArray): Result {
        val audio = ByteArrayOutputStream()
        val times = mutableListOf<Long>()
        var format: Format? = null
        var map: SeekMap? = null
        val extractor = AiffExtractor()
        extractor.init(object : ExtractorOutput {
            override fun track(id: Int, type: Int) = object : TrackOutput {
                override fun format(value: Format) { format = value }
                override fun sampleData(input: DataReader, length: Int, allowEndOfInput: Boolean, part: Int) = error("unused")
                override fun sampleData(data: ParsableByteArray, length: Int, part: Int) {
                    audio.write(data.data, data.position, length)
                    data.skipBytes(length)
                }
                override fun sampleMetadata(timeUs: Long, flags: Int, size: Int, offset: Int, crypto: TrackOutput.CryptoData?) {
                    times += timeUs
                }
            }
            override fun endTracks() = Unit
            override fun seekMap(value: SeekMap) { map = value }
        })
        fun open(position: Long): DefaultExtractorInput {
            val stream = ByteArrayInputStream(file, position.toInt(), file.size)
            return DefaultExtractorInput({ b, o, n -> stream.read(b, o, n) }, position, file.size.toLong())
        }
        assertTrue(extractor.sniff(open(0)))
        var input = open(0)
        val holder = PositionHolder()
        repeat(10_000) {
            when (extractor.read(input, holder)) {
                Extractor.RESULT_SEEK -> input = open(holder.position)
                Extractor.RESULT_END_OF_INPUT -> return Result(format!!, map!!, audio.toByteArray(), times)
            }
        }
        error("never ended")
    }

    @Test fun playsTwentyFourBitWithTagsAfterTheAudio() {
        val audio = ByteArray(96_000 * 6) { (it * 7).toByte() }
        val played = play(aiff(audio, 24, rate = 96_000, tag = id3("TIT2" to "Song", "TXXX" to "replaygain_track_gain\u0000-7.0 dB")))
        assertEquals(C.ENCODING_PCM_24BIT, played.format.pcmEncoding)
        assertEquals(96_000, played.format.sampleRate)
        assertEquals(1_000_000L, played.map.durationUs)
        assertEquals(audio.size, played.audio.size)
        for (at in audio.indices step 3) {
            assertEquals(audio[at], played.audio[at + 2])
            assertEquals(audio[at + 2], played.audio[at])
        }
        assertEquals((0 until 10).map { it * 100_000L }, played.times)
        assertEquals(-7f, ReplayGain.from(played.format.metadata)!!.trackGain!!, 0.001f)
    }

    @Test fun handlesLittleEndianFloatAndEightBit() {
        val audio = ByteArray(800) { it.toByte() }
        assertArrayEquals(audio, play(aiff(audio, 16, "sowt")).audio)
        assertEquals(C.ENCODING_PCM_FLOAT, play(aiff(audio, 32, "fl32")).format.pcmEncoding)
        assertEquals(0x80.toByte(), play(aiff(ByteArray(800), 8)).audio[0])
    }

    @Test fun rejectsCompressedAudio() {
        assertThrows(Exception::class.java) { play(aiff(ByteArray(800), 16, "ima4")) }
    }

    @Test fun scannerReadsLengthAndTags() {
        val file = File.createTempFile("shiny", ".aiff")
        try {
            file.writeBytes(aiff(ByteArray(44_100 * 4 * 2), 16, tag = id3("TIT2" to "Song", "TPE1" to "Singer", "TALB" to "Album")))
            val tags = file.inputStream().use(::readAiffTags)!!
            assertEquals(2_000L, tags.durationMs)
            assertEquals("Song", tags.metadata.title.toString())
            assertEquals("Singer", tags.metadata.artist.toString())
            assertEquals("Album", tags.metadata.albumTitle.toString())
        } finally {
            file.delete()
        }
    }
}
