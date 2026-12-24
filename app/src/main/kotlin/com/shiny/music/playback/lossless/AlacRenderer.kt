package com.shiny.music.playback.lossless

import android.os.Handler
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.decoder.CryptoConfig
import androidx.media3.decoder.DecoderException
import androidx.media3.decoder.DecoderInputBuffer
import androidx.media3.decoder.SimpleDecoder
import androidx.media3.decoder.SimpleDecoderOutputBuffer
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.audio.DecoderAudioRenderer
import java.nio.ByteOrder

@Suppress("UNCHECKED_CAST")
internal class AlacStreamDecoder(private val config: AlacConfig, inputSize: Int) :
    SimpleDecoder<DecoderInputBuffer, SimpleDecoderOutputBuffer, DecoderException>(
        arrayOfNulls<DecoderInputBuffer>(BUFFERS) as Array<DecoderInputBuffer>,
        arrayOfNulls<SimpleDecoderOutputBuffer>(BUFFERS) as Array<SimpleDecoderOutputBuffer>,
    ) {
    private val decoder = AlacDecoder(config)
    private var packet = ByteArray(0)

    val outputFormat: Format = Format.Builder()
        .setSampleMimeType(MimeTypes.AUDIO_RAW)
        .setChannelCount(config.channels)
        .setSampleRate(config.sampleRate)
        .setPcmEncoding(
            when (config.outputBytes) {
                2 -> C.ENCODING_PCM_16BIT
                3 -> C.ENCODING_PCM_24BIT
                else -> C.ENCODING_PCM_32BIT
            },
        ).build()

    init {
        setInitialInputBufferSize(inputSize)
    }

    override fun getName() = "ShinyAlac"
    override fun createInputBuffer() = DecoderInputBuffer(DecoderInputBuffer.BUFFER_REPLACEMENT_MODE_DIRECT)
    override fun createOutputBuffer() = SimpleDecoderOutputBuffer(::releaseOutputBuffer)
    override fun createUnexpectedDecodeException(error: Throwable) = DecoderException("ALAC decoding failed", error)

    override fun decode(input: DecoderInputBuffer, output: SimpleDecoderOutputBuffer, reset: Boolean): DecoderException? {
        val source = input.data ?: return DecoderException("Empty ALAC packet")
        val size = source.remaining()
        if (packet.size < size) packet = ByteArray(size)
        source.get(packet, 0, size)
        val target = output.init(input.timeUs, config.frameLength * config.channels * config.outputBytes)
        target.order(ByteOrder.LITTLE_ENDIAN)
        return try {
            decoder.decode(packet, size, target)
            target.flip()
            null
        } catch (error: Exception) {
            DecoderException("ALAC decoding failed", error)
        }
    }

    private companion object {
        const val BUFFERS = 8
    }
}

internal class AlacRenderer(
    handler: Handler,
    listener: AudioRendererEventListener,
    private val sink: HighResAudioSink,
) : DecoderAudioRenderer<AlacStreamDecoder>(handler, listener, sink) {
    override fun getName() = "AlacRenderer"

    override fun supportsFormatInternal(format: Format): Int = when {
        format.sampleMimeType != MimeTypes.AUDIO_ALAC -> C.FORMAT_UNSUPPORTED_TYPE
        configOf(format) == null -> C.FORMAT_UNSUPPORTED_SUBTYPE
        format.cryptoType != C.CRYPTO_TYPE_NONE -> C.FORMAT_UNSUPPORTED_DRM
        else -> C.FORMAT_HANDLED
    }

    override fun createDecoder(format: Format, cryptoConfig: CryptoConfig?): AlacStreamDecoder {
        val config = configOf(format) ?: throw DecoderException("Unsupported ALAC configuration")
        val largest = config.frameLength * config.channels * 4 + 64
        return AlacStreamDecoder(config, maxOf(format.maxInputSize, largest))
    }

    override fun getOutputFormat(decoder: AlacStreamDecoder): Format = decoder.outputFormat.also(sink::prepareRaw)

    private fun configOf(format: Format) = AlacConfig.parse(format.initializationData.firstOrNull())
}
