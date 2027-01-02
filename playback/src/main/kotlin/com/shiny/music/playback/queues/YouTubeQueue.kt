package com.shiny.music.playback.queues

import androidx.media3.common.MediaItem
import com.music.innertube.YouTube
import com.music.innertube.models.WatchEndpoint
import com.music.innertube.pages.NextResult
import com.shiny.music.extensions.toMediaItem
import com.shiny.music.models.MediaMetadata
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException

class YouTubeQueue(
    private var endpoint: WatchEndpoint,
    override val preloadItem: MediaMetadata? = null,
    override val origin: PlaybackOrigin? = null,
    resumeAt: String? = null,
) : Queue {
    private var continuation: String? = resumeAt
    private var retryCount = 0
    private val maxRetries = 3

    private var pendingAutomix: List<MediaItem> = emptyList()

    val isListedMix: Boolean = endpoint.playlistId?.let { isListedMixId(it) } == true

    fun putBack(items: List<MediaItem>) {
        pendingAutomix = items + pendingAutomix
    }

    override suspend fun getInitialStatus(): Queue.Status {
        return withContext(IO) {
            var lastException: Throwable? = null


            for (attempt in 0..maxRetries) {
                try {
                    var nextResult = YouTube.next(endpoint, continuation).getOrThrow()
                    // a bare song with no account behind it often comes back as just itself, with
                    // nothing after it: that queue would end at once, so its radio is used instead
                    val videoId = endpoint.videoId
                    if (endpoint.playlistId == null && videoId != null && nextResult.continuation == null && nextResult.items.size <= 1) {
                        YouTube.next(WatchEndpoint(videoId = videoId, playlistId = "RDAMVM$videoId")).getOrNull()
                            ?.takeIf { it.items.size > nextResult.items.size }
                            ?.let { nextResult = it }
                    }
                    val source = pagesAreSource
                    endpoint = nextResult.endpoint
                    continuation = nextResult.continuation
                    retryCount = 0
                    val items = ownItems(nextResult, source)
                    return@withContext Queue.Status(
                        title = nextResult.title,
                        items = items,
                        mediaItemIndex = nextResult.currentIndex
                            ?: videoId?.let { id -> items.indexOfFirst { it.mediaId == id }.takeIf { it >= 0 } }
                            ?: 0,
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    lastException = e

                    if (attempt == 0 && endpoint.videoId != null && endpoint.playlistId == null) {
                        endpoint = WatchEndpoint(
                            videoId = endpoint.videoId,
                            playlistId = "RDAMVM${endpoint.videoId}"
                        )
                    }
                }
            }
            throw lastException ?: Exception("Failed to get initial status")
        }
    }

    override fun hasNextPage(): Boolean = pendingAutomix.isNotEmpty() || continuation != null

    val isRadio: Boolean
        get() = endpoint.playlistId?.let { isRadioPlaylistId(it) } ?: true

    override val pagesAreSource: Boolean
        get() = pendingAutomix.isEmpty() && endpoint.playlistId?.let { !isRadioPlaylistId(it) } == true

    override val bookmark: QueueBookmark?
        get() {
            val playlist = endpoint.playlistId ?: return null
            val page = continuation ?: return null
            return if (pagesAreSource) QueueBookmark(KIND, playlist, page) else null
        }

    override suspend fun nextPage(): List<MediaItem> {
        if (pendingAutomix.isNotEmpty()) {
            return pendingAutomix.also { pendingAutomix = emptyList() }
        }
        return withContext(IO) {
            var lastException: Throwable? = null

            for (attempt in 0..maxRetries) {
                try {
                    val nextResult = YouTube.next(endpoint, continuation).getOrThrow()
                    val source = pagesAreSource
                    endpoint = nextResult.endpoint
                    continuation = nextResult.continuation
                    retryCount = 0
                    return@withContext ownItems(nextResult, source)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    lastException = e
                    retryCount++
                    if (retryCount >= maxRetries) {
                        continuation = null
                    }
                }
            }
            throw lastException ?: Exception("Failed to get next page")
        }
    }

    private fun ownItems(result: NextResult, source: Boolean): List<MediaItem> {
        val items = result.items.map { it.toMediaItem() }
        val automixFrom = result.automixStartIndex?.coerceIn(0, items.size)
        if (!source || automixFrom == null) return items
        pendingAutomix = items.subList(automixFrom, items.size).toList()
        return items.subList(0, automixFrom).toList()
    }

    companion object {
        const val KIND = "watch"

        fun radio(song: MediaMetadata, origin: PlaybackOrigin? = null): YouTubeQueue {
            return YouTubeQueue(
                WatchEndpoint(videoId = song.id),
                song,
                origin,
            )
        }

        // RDCLAK5uy_ ids are curated playlists, not radios
        fun isRadioPlaylistId(playlistId: String): Boolean =
            playlistId.startsWith("RD") && !playlistId.startsWith("RDCLAK")

        fun isListedMixId(playlistId: String): Boolean =
            isRadioPlaylistId(playlistId) && startedFromSeed.none { playlistId.startsWith(it) }

        private val startedFromSeed = listOf("RDAMVM", "RDAMPL", "RDEM")
    }
}
