package com.shiny.music.playback.lossless

import android.content.Context
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.okhttp.OkHttpDataSource
import com.shiny.music.models.MediaMetadata
import java.io.IOException

internal class LosslessReadFailure(cause: Throwable) : IOException("FLAC playback interrupted", cause)

internal class LosslessDataSource(
    private val context: Context,
    private val standard: DataSource,
    private val resolver: LosslessCandidates,
    private val track: MediaMetadata,
    private val downloaded: () -> Boolean,
    private val saavnFallback: () -> PreparedFlac? = { null },
    private val saavnCanStream: () -> Boolean = { false },
    private val onSelected: (FlacInfo?, Boolean) -> Unit,
) : DataSource {
    private val listeners = mutableListOf<TransferListener>()
    private var selected: DataSource? = null
    private var location: Uri? = null
    private var remote = false
    private var size = -1L
    private var remaining = 0L
    private var prefix: ByteArray? = null
    private var cursor = 0
    private var lastCheck = 0L
    private var continuation: DataSpec? = null
    private var usingPrefix = false
    private var buffered: PreparedFlac? = null
    private var reconnects = 0
    private var sinceReconnect = 0L
    private var entityTag: String? = null

    override fun addTransferListener(transferListener: TransferListener) {
        listeners += transferListener
        selected?.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        if (selected === standard) return standard.open(dataSpec)
        if (selected != null) return guarded { openBuffered(dataSpec) ?: openFlac(dataSpec) }

        if (dataSpec.position == 0L) {
            if (resolver.eligible(track)) {
                try {
                    for (uri in resolver.local(track)) {
                        if (trySource(uri, false, dataSpec)) return size
                    }
                    if (downloaded()) {
                        resolver.report(track.id, FlacStatus.Download)
                    } else if (resolver.canStream()) {
                        val url = resolver.remote(track)
                        if (url != null) {
                            if (trySource(url, true, dataSpec)) return size
                            resolver.report(track.id, FlacStatus.Unavailable)
                        }
                    }
                } catch (e: InterruptedException) {
                    throw java.io.InterruptedIOException()
                } catch (_: Exception) {
                    resolver.report(track.id, FlacStatus.Unavailable)
                }
            }
            if (!downloaded()) {
                val saavn = saavnFallback()
                if (saavn != null && saavnCanStream()) {
                    try {
                        if (trySource(saavn.url, true, dataSpec, preset = saavn)) return size
                    } catch (e: InterruptedException) {
                        throw java.io.InterruptedIOException()
                    } catch (_: Exception) {
                    }
                }
            }
        }
        selected = standard
        listeners.forEach(standard::addTransferListener)
        onSelected(null, false)
        return standard.open(dataSpec)
    }

    private fun trySource(uri: String, online: Boolean, spec: DataSpec, preset: PreparedFlac? = null): Boolean {
        remote = online
        location = Uri.parse(uri)
        val ready = preset ?: if (online) resolver.prepared(track.id)?.takeIf { it.url == uri } else null
        val source = if (online) {
            OkHttpDataSource.Factory(FlacHttp.playbackClientFor(ready?.proxySpec))
                .setUserAgent("ShinyMusic/1.0 (Android music player)")
                .createDataSource()
        } else {
            DefaultDataSource.Factory(context).createDataSource()
        }
        selected = source
        listeners.forEach(source::addTransferListener)
        try {
            if (ready != null) {
                val info = if (ready.codec == "AAC") {
                    ready.info ?: throw IOException("Invalid AAC stream")
                } else {
                    val parsed = ready.info ?: FlacInfo.parseAny(ready.bytes, track.duration, acceptAlac = true)
                        ?: throw IOException("Invalid lossless stream")
                    if (online && parsed.codec == "ALAC" && !hasAlacDecoder()) {
                        throw IOException("ALAC decoder unavailable")
                    }
                    parsed
                }
                buffered = ready
                entityTag = ready.tag
                size = ready.length
                checkNotNull(openBuffered(spec))
                onSelected(info.copy(bytes = size, provider = ready.provider), true)
                return true
            }
            size = openFlac(spec)
            val header = ByteArray(FlacInfo.HEADER_SIZE)
            var offset = 0
            while (offset < header.size) {
                val count = source.read(header, offset, header.size - offset)
                if (count <= 0) throw IOException("Short FLAC header")
                offset += count
            }
            val info = FlacInfo.parse(header, track.duration)
                ?: if (!online && header.decodeToString(4, 8) == "ftyp") localAlac(context, Uri.parse(uri), track.duration) else null
            if (info == null) throw IOException("Unsupported audio")
            prefix = header
            cursor = 0
            onSelected(info.copy(bytes = size), online)
            return true
        } catch (e: Exception) {
            runCatching { source.close() }
            selected = null
            buffered = null
            continuation = null
            usingPrefix = false
            prefix = null
            location = null
            size = -1L
            if (e is InterruptedException) throw e
            return false
        }
    }

    private fun openBuffered(spec: DataSpec): Long? {
        val ready = buffered ?: return null
        if (spec.position >= ready.bytes.size || spec.length != C.LENGTH_UNSET.toLong()) return null
        cursor = spec.position.toInt()
        prefix = ready.bytes
        usingPrefix = true
        remaining = size - spec.position
        continuation = if (size > ready.bytes.size) spec.subrange(ready.bytes.size.toLong() - spec.position) else null
        return remaining
    }

    private fun remoteAllowed(): Boolean =
        if (buffered?.codec == "AAC") saavnCanStream() else resolver.canStream()

    private fun openFlac(spec: DataSpec): Long {
        if (remote && !remoteAllowed()) throw IOException("Streaming disabled")
        val source = checkNotNull(selected)
        val headers = buildMap {
            buffered?.let { putAll(it.headers) }
            if (remote && spec.position == 0L && spec.length == C.LENGTH_UNSET.toLong()) put("Range", "bytes=0-")
            if (remote) entityTag?.let { put("If-Match", it) }
        }
        val request = DataSpec.Builder().setUri(checkNotNull(location)).setPosition(spec.position)
            .setLength(spec.length).setHttpRequestHeaders(headers).build()
        val length = source.open(request)
        if (length <= 0 || size > 0 && length != size - spec.position) throw IOException("Changed FLAC length")
        if (remote) {
            val range = source.responseHeaders.entries.firstOrNull { it.key.equals("Content-Range", true) }
                ?.value?.firstOrNull()
            if (range != "bytes ${spec.position}-${spec.position + length - 1}/${spec.position + length}") {
                throw IOException("Unexpected FLAC range")
            }
            val tag = source.responseHeaders.entries.firstOrNull { it.key.equals("ETag", true) }
                ?.value?.firstOrNull()?.takeIf { it.startsWith('"') && it.endsWith('"') }
            if (entityTag != null && tag != entityTag) throw IOException("Changed FLAC representation")
            entityTag = tag
        }
        remaining = length
        return length
    }

    private inline fun <T> guarded(block: () -> T): T = try {
        block()
    } catch (e: Exception) {
        throw LosslessReadFailure(e)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (selected === standard) return standard.read(buffer, offset, length)
        if (length == 0) return 0
        return guarded {
            if (remote && android.os.SystemClock.elapsedRealtime() - lastCheck > 1000) {
                lastCheck = android.os.SystemClock.elapsedRealtime()
                if (!remoteAllowed()) throw IOException("Lossless network policy changed")
            }
            val header = prefix
            val count = if (header != null) {
                val n = minOf(length, header.size - cursor)
                header.copyInto(buffer, offset, cursor, cursor + n)
                cursor += n
                if (cursor == header.size) prefix = null
                n
            } else {
                if (remaining == 0L) return@guarded C.RESULT_END_OF_INPUT
                continuation?.let {
                    try {
                        openFlac(it)
                    } catch (e: IOException) {
                        reconnect(e)
                    }
                    continuation = null
                    usingPrefix = false
                }
                readPayload(buffer, offset, length)
            }
            if (count == C.RESULT_END_OF_INPUT && remaining > 0) throw IOException("Truncated FLAC")
            if (count > 0) remaining -= count
            count
        }
    }

    private fun readPayload(buffer: ByteArray, offset: Int, length: Int): Int {
        while (true) {
            try {
                val count = checkNotNull(selected).read(buffer, offset, length)
                if (remote && count == C.RESULT_END_OF_INPUT && remaining > 0) throw java.io.EOFException()
                if (count > 0) sinceReconnect += count
                if (sinceReconnect >= 256 * 1024L) reconnects = 0
                return count
            } catch (e: IOException) {
                reconnect(e)
            }
        }
    }

    private fun reconnect(cause: IOException) {
        var failure = cause
        while (true) {
            val position = size - remaining
            if (!remote || reconnects >= 3 || !recoverable(failure) || !remoteAllowed() || position !in 0 until size) throw failure
            if (reconnects > 0) Thread.sleep(400L * reconnects)
            reconnects++
            sinceReconnect = 0
            runCatching { selected?.close() }
            try {
                openFlac(DataSpec.Builder().setUri(checkNotNull(location)).setPosition(position).build())
                return
            } catch (e: IOException) {
                failure = e
            }
        }
    }

    private fun recoverable(error: IOException): Boolean = !Thread.currentThread().isInterrupted &&
        generateSequence<Throwable>(error) { it.cause }.take(8).none {
            it is HttpDataSource.InvalidResponseCodeException && it.responseCode in 400..499 ||
                it is java.io.InterruptedIOException && it !is java.net.SocketTimeoutException
        }

    override fun getUri(): Uri? = if (usingPrefix) location else selected?.uri
    override fun getResponseHeaders() = selected?.responseHeaders.orEmpty()
    override fun close() {
        prefix = null
        continuation = null
        if (!usingPrefix) selected?.close()
        usingPrefix = false
    }

    companion object {
        internal val alacDecoderSupported: Boolean by lazy {
            runCatching {
                android.media.MediaCodecList(android.media.MediaCodecList.REGULAR_CODECS).codecInfos.any { info ->
                    !info.isEncoder && info.supportedTypes.any { it.equals("audio/alac", ignoreCase = true) }
                }
            }.getOrDefault(false)
        }
    }
}

internal fun hasAlacDecoder(): Boolean = LosslessDataSource.alacDecoderSupported

internal fun localAlac(context: Context, uri: Uri, seconds: Int): FlacInfo? {
    val extractor = android.media.MediaExtractor()
    try {
        extractor.setDataSource(context, uri, null)
        for (index in 0 until extractor.trackCount) {
            val format = extractor.getTrackFormat(index)
            if (format.getString("mime") != "audio/alac") continue
            if (android.media.MediaCodecList(0).findDecoderForFormat(format) == null) return null
            val config = format.getByteBuffer("csd-0") ?: return null
            if (config.remaining() !in 24..128) return null
            return FlacInfo.alac(ByteArray(config.remaining()).also { config.get(it) },
                format.getInteger("sample-rate"), format.getLong("durationUs"), seconds)
        }
        return null
    } finally {
        extractor.release()
    }
}
