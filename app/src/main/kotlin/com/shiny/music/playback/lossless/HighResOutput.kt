package com.shiny.music.playback.lossless

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.MediaFormat
import android.os.Handler
import androidx.media3.common.AudioAttributes
import androidx.media3.common.AuxEffectInfo
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.util.Clock
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.analytics.PlayerId
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import androidx.media3.exoplayer.audio.MediaCodecAudioRenderer
import androidx.media3.exoplayer.mediacodec.MediaCodecAdapter
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import com.shiny.music.eq.fx.SoundFxEngine
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

internal fun losslessBits(format: Format): Int = when (format.sampleMimeType) {
    MimeTypes.AUDIO_FLAC -> format.initializationData.firstNotNullOfOrNull { FlacInfo.parse(it, 0)?.bits } ?: 16
    MimeTypes.AUDIO_ALAC -> format.initializationData.firstOrNull { it.size >= 24 }
        ?.let { it[it.size - 24 + 5].toInt() and 0xFF } ?: 16
    MimeTypes.AUDIO_RAW -> rawBits(format.pcmEncoding)
    else -> 16
}

internal fun rawBits(encoding: Int): Int = when (encoding) {
    C.ENCODING_PCM_8BIT -> 8
    C.ENCODING_PCM_24BIT, C.ENCODING_PCM_24BIT_BIG_ENDIAN -> 24
    C.ENCODING_PCM_32BIT, C.ENCODING_PCM_32BIT_BIG_ENDIAN, C.ENCODING_PCM_FLOAT -> 32
    else -> 16
}

/** Sends untouched >16-bit audio to a float track. Everything else keeps the 16-bit sink, whose processors need it. */
internal class HighResAudioSink(
    private val standard: AudioSink,
    private val precise: AudioSink,
    private val processing: () -> Boolean,
) : ForwardingAudioSink(standard) {
    private class Pending(val sink: AudioSink, val format: Format, val bufferSize: Int, val channels: IntArray?)

    private var active = standard
    private var pending: Pending? = null
    private var current: Pending? = null
    private var playing = false
    @Volatile private var skipSilence = false
    @Volatile private var codecSource: Format? = null
    @Volatile private var codecPrecise = false
    @Volatile private var rawSource: Format? = null

    val outdated: Boolean get() {
        val raw = rawSource
        return if (raw != null) sinkFor(raw) !== (pending?.sink ?: active)
        else codecSource?.let { wants(it) != codecPrecise } == true
    }

    fun wants(source: Format): Boolean = !processing() && !skipSilence && losslessBits(source) > 16

    fun canReuse(next: Format): Boolean = wants(next) == codecPrecise

    fun prepareCodec(source: Format) {
        rawSource = null
        codecSource = source
        codecPrecise = wants(source)
    }

    fun prepareRaw(source: Format) {
        codecSource = null
        codecPrecise = false
        rawSource = source
    }

    private fun sinkFor(raw: Format) = if (wants(raw)) precise else standard

    private fun both(block: AudioSink.() -> Unit) {
        standard.block()
        precise.block()
    }

    override fun getFormatSupport(format: Format): Int =
        if (codecPrecise && format.isFloat()) precise.getFormatSupport(format) else standard.getFormatSupport(format)

    override fun supportsFormat(format: Format) = getFormatSupport(format) != AudioSink.SINK_FORMAT_UNSUPPORTED

    override fun configure(inputFormat: Format, specifiedBufferSize: Int, outputChannels: IntArray?) {
        val target = rawSource?.let(::sinkFor) ?: if (codecPrecise && inputFormat.isFloat()) precise else standard
        val next = Pending(target, inputFormat, specifiedBufferSize, outputChannels)
        when {
            pending == null && next.sink === active -> {
                current = next
                active.configure(inputFormat, specifiedBufferSize, outputChannels)
            }
            active.hasPendingData() -> pending = next
            else -> start(next)
        }
    }

    private fun start(next: Pending) {
        pending = null
        active.flush()
        active = next.sink
        current = next
        active.configure(next.format, next.bufferSize, next.channels)
        if (playing) active.play()
    }

    override fun handleBuffer(buffer: ByteBuffer, presentationTimeUs: Long, encodedAccessUnitCount: Int): Boolean {
        pending?.let {
            active.playToEndOfStream()
            if (!active.isEnded) return false
            start(it)
        }
        if (active === precise) meter(buffer)
        return active.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
    }

    private fun meter(buffer: ByteBuffer) {
        val samples = buffer.duplicate().order(ByteOrder.nativeOrder()).asFloatBuffer()
        var peak = 0f
        for (at in 0 until samples.remaining() step maxOf(1, samples.remaining() / 32)) peak = maxOf(peak, abs(samples.get(at)))
        SoundFxEngine.liveLevel = (peak + (SoundFxEngine.liveLevel - peak) * 0.72f).coerceIn(0f, 1f)
        SoundFxEngine.lastAudioNanos = System.nanoTime()
    }

    override fun play() {
        playing = true
        active.play()
    }

    override fun pause() {
        playing = false
        active.pause()
    }

    override fun flush() {
        both { flush() }
        pending?.let(::start)
        val raw = rawSource ?: return
        val playingNow = current ?: return
        val target = sinkFor(raw)
        if (target !== active) start(Pending(target, playingNow.format, playingNow.bufferSize, playingNow.channels))
    }

    override fun reset() {
        pending = null
        current = null
        rawSource = null
        playing = false
        both { reset() }
        active = standard
        codecSource = null
        codecPrecise = false
    }

    override fun setSkipSilenceEnabled(skipSilenceEnabled: Boolean) {
        skipSilence = skipSilenceEnabled
        both { setSkipSilenceEnabled(skipSilenceEnabled) }
    }

    override fun getSkipSilenceEnabled() = skipSilence
    override fun getCurrentPositionUs(sourceEnded: Boolean) = active.getCurrentPositionUs(sourceEnded)
    override fun handleDiscontinuity() = active.handleDiscontinuity()
    override fun playToEndOfStream() = active.playToEndOfStream()
    override fun isEnded() = active.isEnded
    override fun hasPendingData() = active.hasPendingData()
    override fun getAudioTrackBufferSizeUs() = active.audioTrackBufferSizeUs
    override fun getPlaybackParameters(): PlaybackParameters = active.playbackParameters
    override fun setPlaybackParameters(playbackParameters: PlaybackParameters) = both { setPlaybackParameters(playbackParameters) }
    override fun setListener(listener: AudioSink.Listener) = both { setListener(listener) }
    override fun setPlayerId(playerId: PlayerId?) = both { setPlayerId(playerId) }
    override fun setClock(clock: Clock) = both { setClock(clock) }
    override fun setAudioAttributes(audioAttributes: AudioAttributes) = both { setAudioAttributes(audioAttributes) }
    override fun setAudioSessionId(audioSessionId: Int) = both { setAudioSessionId(audioSessionId) }
    override fun setAuxEffectInfo(auxEffectInfo: AuxEffectInfo) = both { setAuxEffectInfo(auxEffectInfo) }
    override fun setPreferredDevice(audioDeviceInfo: AudioDeviceInfo?) = both { setPreferredDevice(audioDeviceInfo) }
    override fun setOutputStreamOffsetUs(outputStreamOffsetUs: Long) = both { setOutputStreamOffsetUs(outputStreamOffsetUs) }
    override fun setVolume(volume: Float) = both { setVolume(volume) }
    override fun release() = both { release() }

    private fun Format.isFloat() = sampleMimeType == MimeTypes.AUDIO_RAW && pcmEncoding == C.ENCODING_PCM_FLOAT
}

internal class HighResAudioRenderer(
    context: Context,
    adapterFactory: MediaCodecAdapter.Factory,
    selector: MediaCodecSelector,
    decoderFallback: Boolean,
    handler: Handler,
    listener: AudioRendererEventListener,
    private val sink: HighResAudioSink,
) : MediaCodecAudioRenderer(context, adapterFactory, selector, decoderFallback, handler, listener, sink) {
    override fun getMediaFormat(format: Format, codecMimeType: String, codecMaxInputSize: Int, codecOperatingRate: Float): MediaFormat {
        sink.prepareCodec(format)
        return super.getMediaFormat(format, codecMimeType, codecMaxInputSize, codecOperatingRate)
    }

    override fun onOutputFormatChanged(format: Format, mediaFormat: MediaFormat?) {
        if (mediaFormat == null && codec == null && format.sampleMimeType == MimeTypes.AUDIO_RAW) sink.prepareRaw(format)
        super.onOutputFormatChanged(format, mediaFormat)
    }

    override fun flushOrReleaseCodec(): Boolean {
        if (codec == null || !sink.outdated) return super.flushOrReleaseCodec()
        releaseCodec()
        return true
    }

    override fun canReuseCodec(codecInfo: MediaCodecInfo, oldFormat: Format, newFormat: Format): DecoderReuseEvaluation =
        if (sink.canReuse(newFormat)) super.canReuseCodec(codecInfo, oldFormat, newFormat)
        else DecoderReuseEvaluation(codecInfo.name, oldFormat, newFormat, DecoderReuseEvaluation.REUSE_RESULT_NO,
            DecoderReuseEvaluation.DISCARD_REASON_APP_OVERRIDE)
}
