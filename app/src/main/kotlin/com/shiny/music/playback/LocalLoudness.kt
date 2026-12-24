package com.shiny.music.playback

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.extractor.mp4.Mp4Extractor
import androidx.media3.extractor.text.SubtitleParser
import com.shiny.music.intelligence.PcmFrames
import com.shiny.music.playback.lossless.AlacConfig
import com.shiny.music.playback.lossless.AlacDecoder
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.tan

internal class LoudnessMeter(sampleRate: Int, private val channels: Int) {
    private class Filter(val b0: Double, val b1: Double, val b2: Double, val a1: Double, val a2: Double) {
        private var z1 = 0.0
        private var z2 = 0.0
        fun next(x: Double): Double {
            val y = b0 * x + z1
            z1 = b1 * x - a1 * y + z2
            z2 = b2 * x - a2 * y
            return y
        }

        fun clear() {
            z1 = 0.0
            z2 = 0.0
        }
    }

    private val shelves = List(channels) { shelf(sampleRate) }
    private val lowCuts = List(channels) { lowCut(sampleRate) }
    private val stepFrames = maxOf(1, sampleRate / 10)
    private val steps = ArrayDeque<Double>()
    private val blocks = mutableListOf<Double>()
    private var energy = 0.0
    private var frames = 0

    fun add(pcm: PcmFrames) {
        for (frame in 0 until pcm.count) {
            for (channel in 0 until channels) {
                if (channels >= 6 && channel == 3) continue
                val y = lowCuts[channel].next(shelves[channel].next(pcm.at(frame, channel).toDouble()))
                energy += y * y
            }
            if (++frames == stepFrames) {
                steps.addLast(energy / frames)
                if (steps.size > 4) steps.removeFirst()
                if (steps.size == 4) blocks += steps.average()
                energy = 0.0
                frames = 0
            }
        }
    }

    fun gap() {
        steps.clear()
        energy = 0.0
        frames = 0
        shelves.forEach(Filter::clear)
        lowCuts.forEach(Filter::clear)
    }

    fun loudness(): Double? {
        val audible = blocks.filter { it > 0 && toLufs(it) > -70 }
        if (audible.isEmpty()) return null
        val gate = toLufs(audible.average()) - 10
        return toLufs(audible.filter { toLufs(it) > gate }.average())
    }

    private fun toLufs(power: Double) = -0.691 + 10 * log10(power)

    private companion object {
        fun shelf(rate: Int): Filter {
            val k = tan(PI * 1681.974450955533 / rate)
            val q = 0.7071752369554196
            val high = 10.0.pow(3.999843853973347 / 20)
            val band = high.pow(0.4996667741545416)
            val a0 = 1 + k / q + k * k
            return Filter(
                (high + band * k / q + k * k) / a0, 2 * (k * k - high) / a0, (high - band * k / q + k * k) / a0,
                2 * (k * k - 1) / a0, (1 - k / q + k * k) / a0,
            )
        }

        fun lowCut(rate: Int): Filter {
            val k = tan(PI * 38.13547087602444 / rate)
            val q = 0.5003270373238773
            val a0 = 1 + k / q + k * k
            return Filter(1.0, -2.0, 1.0, 2 * (k * k - 1) / a0, (1 - k / q + k * k) / a0)
        }
    }
}

internal object LocalLoudness {
    const val STREAMING_LUFS = -14.0
    private const val WINDOW_US = 10_000_000L
    private const val WHOLE_SONG_US = 60_000_000L
    private val Positions = listOf(0.1, 0.3, 0.5, 0.7, 0.9)

    fun measure(context: Context, uri: Uri, keepGoing: () -> Boolean): Double? {
        val own = context.openLocalAudio(uri) { file -> measureFile(file, keepGoing) }
        return if (own == null || own.handled) own?.lufs else measureWithCodec(context, uri, keepGoing)
    }

    class Outcome(val handled: Boolean, val lufs: Double? = null)

    private fun windows(durationUs: Long): List<LongRange> =
        if (durationUs <= WHOLE_SONG_US) listOf(0L..Long.MAX_VALUE)
        else Positions.map { val start = (durationUs * it).toLong() - WINDOW_US / 2; start..start + WINDOW_US }

    fun measureFile(file: FileInputStream, keepGoing: () -> Boolean = { true }): Outcome {
        var sink: (ByteArray, Int, Long) -> Unit = { _, _, _ -> }
        val run = listOf(PcmFileExtractor(), Mp4Extractor(SubtitleParser.Factory.UNSUPPORTED)).firstNotNullOfOrNull { extractor ->
            ExtractorRun(file, extractor) { data, size, time -> sink(data, size, time) }.takeIf { it.sniff() }
        } ?: return Outcome(false)
        while (run.format == null || run.durationUs == null) if (!run.step()) return Outcome(false)
        val format = run.format!!
        val decode = decoderFor(format) ?: return Outcome(false)
        val meter = LoudnessMeter(format.sampleRate, format.channelCount)
        for (window in windows(run.durationUs!!)) {
            var done = false
            sink = { data, size, time -> if (time >= window.last) done = true else meter.add(decode(data, size)) }
            if (window.first > 0) run.seekTo(window.first)
            while (!done && run.step()) if (!keepGoing()) return Outcome(true)
            meter.gap()
        }
        return Outcome(true, meter.loudness())
    }

    private fun decoderFor(format: Format): ((ByteArray, Int) -> PcmFrames)? = when (format.sampleMimeType) {
        MimeTypes.AUDIO_RAW -> { data, size ->
            PcmFrames(ByteBuffer.wrap(data, 0, size).order(ByteOrder.LITTLE_ENDIAN), format.channelCount, format.pcmEncoding)
        }
        MimeTypes.AUDIO_ALAC -> AlacConfig.parse(format.initializationData.firstOrNull())?.let { config ->
            val decoder = AlacDecoder(config)
            val output = ByteBuffer.allocate(config.frameLength * config.channels * config.outputBytes).order(ByteOrder.LITTLE_ENDIAN)
            val encoding = when (config.outputBytes) {
                2 -> C.ENCODING_PCM_16BIT
                3 -> C.ENCODING_PCM_24BIT
                else -> C.ENCODING_PCM_32BIT
            }
            val decode: (ByteArray, Int) -> PcmFrames = { data, size ->
                output.clear()
                decoder.decode(data, size, output)
                output.flip()
                PcmFrames(output, config.channels, encoding)
            }
            decode
        }
        else -> null
    }

    private fun measureWithCodec(context: Context, uri: Uri, keepGoing: () -> Boolean): Double? {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, uri, null)
            val index = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return null
            extractor.selectTrack(index)
            val format = extractor.getTrackFormat(index)
            val duration = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else 0L
            val codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
            try {
                codec.configure(format, null, null, 0)
                codec.start()
                return CodecRun(extractor, codec, format, keepGoing).measure(windows(duration))
            } finally {
                runCatching { codec.stop() }
                codec.release()
            }
        } finally {
            extractor.release()
        }
    }

    private class CodecRun(
        private val extractor: MediaExtractor,
        private val codec: MediaCodec,
        input: MediaFormat,
        private val keepGoing: () -> Boolean,
    ) {
        private var rate = input.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        private var channels = input.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        private var encoding = AudioFormat.ENCODING_PCM_16BIT
        private var meter: LoudnessMeter? = null

        fun measure(windows: List<LongRange>): Double? {
            for (window in windows) {
                if (window.first > 0) {
                    extractor.seekTo(window.first, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                    codec.flush()
                }
                if (!run(window.last)) return null
                meter?.gap()
            }
            return meter?.loudness()
        }

        private fun run(endUs: Long): Boolean {
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            while (true) {
                if (!keepGoing()) return false
                if (!inputDone) {
                    val slot = codec.dequeueInputBuffer(TIMEOUT_US)
                    if (slot >= 0) {
                        val size = extractor.readSampleData(codec.getInputBuffer(slot)!!, 0)
                        inputDone = size < 0 || extractor.sampleTime >= endUs
                        codec.queueInputBuffer(
                            slot, 0, maxOf(size, 0), maxOf(extractor.sampleTime, 0),
                            if (inputDone) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0,
                        )
                        if (!inputDone) extractor.advance()
                    }
                }
                val slot = codec.dequeueOutputBuffer(info, TIMEOUT_US)
                if (slot == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val format = codec.outputFormat
                    val newRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    val newChannels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    if (newRate != rate || newChannels != channels) meter = null
                    rate = newRate
                    channels = newChannels
                    if (format.containsKey(MediaFormat.KEY_PCM_ENCODING)) encoding = format.getInteger(MediaFormat.KEY_PCM_ENCODING)
                } else if (slot >= 0) {
                    if (info.size > 0) {
                        val data = codec.getOutputBuffer(slot)!!.order(ByteOrder.LITTLE_ENDIAN)
                        val target = meter ?: LoudnessMeter(rate, channels).also { meter = it }
                        target.add(PcmFrames(data, channels, encoding))
                    }
                    codec.releaseOutputBuffer(slot, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return true
                }
            }
        }

        private companion object {
            const val TIMEOUT_US = 10_000L
        }
    }
}
