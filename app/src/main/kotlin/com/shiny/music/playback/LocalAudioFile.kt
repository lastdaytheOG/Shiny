package com.shiny.music.playback

import android.content.Context
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.DataReader
import androidx.media3.common.Format
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.ParsableByteArray
import androidx.media3.extractor.DefaultExtractorInput
import androidx.media3.extractor.DiscardingTrackOutput
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.TrackOutput
import java.io.FileInputStream

internal data class LocalFileTags(val durationMs: Long, val metadata: MediaMetadata)

internal fun <T> Context.openLocalAudio(uri: Uri, block: (FileInputStream) -> T): T? =
    contentResolver.openFileDescriptor(uri, "r")?.use { file -> FileInputStream(file.fileDescriptor).use(block) }

internal fun isPcmFile(name: String?): Boolean =
    name?.substringAfterLast('.', "")?.lowercase() in setOf("wav", "wave", "aif", "aiff", "aifc")

internal fun readPcmFileTags(file: FileInputStream): LocalFileTags? {
    val run = ExtractorRun(file, PcmFileExtractor())
    if (!run.sniff()) return null
    while (run.durationUs == null) if (!run.step()) return null
    val tags = MediaMetadata.Builder().apply { run.format?.metadata?.let(::populateFromMetadata) }.build()
    return LocalFileTags(maxOf(0L, run.durationUs ?: 0L) / 1000, tags)
}

internal class ExtractorRun(
    private val file: FileInputStream,
    private val extractor: Extractor,
    private val onSample: (ByteArray, Int, Long) -> Unit = { _, _, _ -> },
) : ExtractorOutput {
    private val length = file.channel.size()
    private val reader = DataReader { buffer, offset, count -> file.read(buffer, offset, count) }
    private val holder = PositionHolder()
    private var input = inputAt(0)
    private var seekMap: SeekMap? = null
    private var audioTrack: Int? = null
    var format: Format? = null
        private set
    val durationUs: Long? get() = seekMap?.durationUs

    private fun inputAt(position: Long): DefaultExtractorInput {
        file.channel.position(position)
        return DefaultExtractorInput(reader, position, length)
    }

    fun sniff(): Boolean {
        val matches = runCatching { extractor.sniff(input) }.getOrDefault(false)
        input = inputAt(0)
        if (matches) extractor.init(this)
        return matches
    }

    fun step(): Boolean = when (extractor.read(input, holder)) {
        Extractor.RESULT_END_OF_INPUT -> false
        Extractor.RESULT_SEEK -> {
            input = inputAt(holder.position)
            true
        }
        else -> true
    }

    fun seekTo(timeUs: Long) {
        val point = seekMap?.getSeekPoints(timeUs)?.first ?: return
        input = inputAt(point.position)
        extractor.seek(point.position, point.timeUs)
    }

    override fun track(id: Int, type: Int): TrackOutput {
        if (type != C.TRACK_TYPE_AUDIO || audioTrack != null && audioTrack != id) return DiscardingTrackOutput()
        audioTrack = id
        return Collector()
    }

    override fun endTracks() = Unit

    override fun seekMap(value: SeekMap) {
        seekMap = value
    }

    private inner class Collector : TrackOutput {
        private var data = ByteArray(0)
        private var size = 0

        override fun format(value: Format) {
            format = value
        }

        private fun reserve(count: Int) {
            if (data.size < size + count) data = data.copyOf(maxOf(size + count, data.size * 2))
        }

        override fun sampleData(input: DataReader, length: Int, allowEndOfInput: Boolean, part: Int): Int {
            reserve(length)
            val read = input.read(data, size, length)
            if (read > 0) size += read
            return read
        }

        override fun sampleData(input: ParsableByteArray, length: Int, part: Int) {
            reserve(length)
            input.readBytes(data, size, length)
            size += length
        }

        override fun sampleMetadata(timeUs: Long, flags: Int, sampleSize: Int, offset: Int, crypto: TrackOutput.CryptoData?) {
            val start = size - offset - sampleSize
            onSample(if (start == 0) data else data.copyOfRange(start, start + sampleSize), sampleSize, timeUs)
            data.copyInto(data, 0, size - offset, size)
            size = offset
        }
    }
}
