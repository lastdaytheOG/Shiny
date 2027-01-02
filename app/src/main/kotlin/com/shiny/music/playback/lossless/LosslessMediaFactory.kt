package com.shiny.music.playback.lossless

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import com.shiny.music.extensions.metadata
import com.shiny.music.playback.LocalExtractorsFactory
import com.shiny.music.utils.isLocalMediaId

internal class LosslessMediaFactory(
    private val context: Context,
    private val standard: DataSource.Factory,
    private val resolver: LosslessCandidates,
    private val downloaded: (String) -> Boolean,
    private val selected: (String, FlacInfo?, Boolean) -> Unit,
    private val normal: DefaultMediaSourceFactory = DefaultMediaSourceFactory(standard, LocalExtractorsFactory()),
    private val saavnFallback: (String) -> PreparedFlac? = { null },
    private val saavnPending: (String) -> kotlinx.coroutines.Job? = { null },
    private val saavnOpening: (String) -> Boolean = { false },
    private val saavnCanStream: (String) -> Boolean = { false },
    private val sharedRecording: () -> Boolean = { false },
) : MediaSource.Factory by normal {
    override fun createMediaSource(mediaItem: MediaItem): MediaSource {
        val track = mediaItem.metadata
        if (track == null || track.id.isLocalMediaId() || track.isVideoSong ||
            mediaItem.localConfiguration?.uri?.host != "music.youtube.com"
        ) return normal.createMediaSource(mediaItem)

        return ProgressiveMediaSource.Factory(DataSource.Factory {
            val fallback = standard.createDataSource()
            if (sharedRecording()) {
                selected(track.id, null, false)
                return@Factory fallback
            }
            val recording = resolver.complete(track)
            val eligibleLossless = resolver.eligible(recording)
            val hasSaavn = saavnFallback(track.id) != null || saavnPending(track.id) != null
            if (!eligibleLossless && !hasSaavn) {
                selected(track.id, null, false)
                fallback
            } else {
                LosslessDataSource(
                    context = context,
                    standard = fallback,
                    resolver = resolver,
                    track = recording,
                    downloaded = { downloaded(track.id) },
                    saavnFallback = { saavnFallback(track.id) },
                    saavnPending = { saavnPending(track.id) },
                    saavnOpening = { saavnOpening(track.id) },
                    saavnCanStream = { saavnCanStream(track.id) },
                ) { info, online ->
                    selected(track.id, info, online)
                }
            }
        }).setLoadErrorHandlingPolicy(policy).createMediaSource(mediaItem)
    }

    private val policy = object : DefaultLoadErrorHandlingPolicy() {
        override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long =
            if (loadErrorInfo.exception is LosslessReadFailure) C.TIME_UNSET
            else super.getRetryDelayMsFor(loadErrorInfo)
    }
}

internal data class LosslessPlayback(val info: FlacInfo, val online: Boolean)

internal class ObservedSource(
    private val source: DataSource,
    private val opened: (String, Long?) -> Unit,
) : DataSource by source {
    override fun open(dataSpec: androidx.media3.datasource.DataSpec): Long {
        val length = source.open(dataSpec)
        if (dataSpec.position == 0L && dataSpec.length == C.LENGTH_UNSET.toLong()) {
            val total = source.responseHeaders.entries.firstOrNull { it.key.equals("Content-Range", true) }
                ?.value?.firstOrNull()?.substringAfterLast('/')?.toLongOrNull()
                ?: length.takeIf { it > 0 }
                ?: source.uri?.takeIf { it.isHierarchical }?.getQueryParameter("clen")?.toLongOrNull()
            dataSpec.key?.let { opened(it, total) }
        }
        return length
    }
}
