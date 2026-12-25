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
import com.shiny.music.playback.VoiceMeter
import java.nio.ByteBuffer

internal fun losslessBits(format: Format): Int = when (format.sampleMimeType) {
    MimeTypes.AUDIO_FLAC -> format.initializationData.firstNotNullOfOrNull { FlacInfo.parse(it, 0)?.bits } ?: 16
    MimeTypes.AUDIO_ALAC -> format.initializationData.firstOrNull { it.size >= 24 }
        ?.let { it[it.size - 24 + 5].toInt() and 0xFF } ?: 16
    MimeTypes.AUDIO_RAW -> rawBits(format.pcmEncoding)
    else -> 16
}

internal fun rawBits(encoding: Int): Int = when (encoding) {
    C.ENCODING_PCM_8BIT -> 8
    C.ENCODING_PCM_24BIT -> 24
    C.ENCODING_PCM_32BIT, C.ENCODING_PCM_FLOAT -> 32
    else -> 16
}

/** Sends >16-bit audio through [FloatEffects] to a float track. Everything else, and changed speed or pitch, keeps the 16-bit sink. */
internal class HighResAudioSink(
    private val standard: AudioSink,
    private val precise: AudioSink,
    private val effects: FloatEffects = FloatEffects(),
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
    private var output: ByteBuffer? = null

    val outdated: Boolean get() {
        val raw = rawSource
        return if (raw != null) sinkFor(raw) !== (pending?.sink ?: active)
        else codecSource?.let { wants(it) != codecPrecise } == true
    }

    fun wants(source: Format): Boolean = !processing() && losslessBits(source) > 16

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
                configureActive(next, restart = false)
            }
            active.hasPendingData() -> pending = next
            else -> start(next)
        }
    }

    private fun start(next: Pending) {
        pending = null
        output = null
        active.flush()
        active = next.sink
        configureActive(next, restart = true)
        if (playing) active.play()
    }

    private fun configureActive(next: Pending, restart: Boolean) {
        current = next
        if (active !== precise) return active.configure(next.format, next.bufferSize, next.channels)
        val channels = effects.configure(next.format, restart)
        val format = next.format.buildUpon().setPcmEncoding(C.ENCODING_PCM_FLOAT).setChannelCount(channels).build()
        precise.configure(format, 0, next.channels.takeIf { channels == next.format.channelCount })
    }

    override fun handleBuffer(buffer: ByteBuffer, presentationTimeUs: Long, encodedAccessUnitCount: Int): Boolean {
        pending?.let {
            active.playToEndOfStream()
            if (!active.isEnded) return false
            start(it)
        }
        VoiceMeter.buffer(this, buffer, presentationTimeUs, current?.format)
        if (active !== precise) return active.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
        val processed = output ?: effects.process(buffer, presentationTimeUs).also { output = it }
        if (processed.hasRemaining() && !precise.handleBuffer(processed, effects.outputTimeUs, encodedAccessUnitCount)) return false
        output = null
        buffer.position(buffer.limit())
        return true
    }

    override fun play() {
        playing = true
        VoiceMeter.own(this)
        active.play()
    }

    override fun pause() {
        playing = false
        active.pause()
    }

    override fun flush() {
        output = null
        VoiceMeter.flushed(this)
        both { flush() }
        effects.flush()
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
        output = null
        both { reset() }
        effects.reset()
        active = standard
        codecSource = null
        codecPrecise = false
    }

    override fun setSkipSilenceEnabled(skipSilenceEnabled: Boolean) {
        skipSilence = skipSilenceEnabled
        effects.skipSilence = skipSilenceEnabled
        both { setSkipSilenceEnabled(skipSilenceEnabled) }
    }

    override fun getSkipSilenceEnabled() = skipSilence
    override fun getCurrentPositionUs(sourceEnded: Boolean): Long {
        val position = active.getCurrentPositionUs(sourceEnded)
        if (position == AudioSink.CURRENT_POSITION_NOT_SET) return position
        val media = if (active !== precise) position else effects.mediaTimeUs(position)
        VoiceMeter.position(this, media)
        return media
    }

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
    override fun release() {
        VoiceMeter.release(this)
        both { release() }
    }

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
