

package com.shiny.music.playback.queues

import androidx.media3.common.MediaItem
import com.shiny.music.db.entities.RecSurface
import com.shiny.music.extensions.metadata
import com.shiny.music.models.MediaMetadata

data class PlaybackOrigin(
    val surface: RecSurface,
    val sources: Map<String, String> = emptyMap(),
)

data class QueueBookmark(val kind: String, val id: String, val page: String)

interface Queue {
    val preloadItem: MediaMetadata?

    val origin: PlaybackOrigin? get() = null

    suspend fun getInitialStatus(): Status

    fun hasNextPage(): Boolean

    val pagesAreSource: Boolean get() = false

    suspend fun nextPage(): List<MediaItem>

    val bookmark: QueueBookmark? get() = null

    data class Status(
        val title: String?,
        val items: List<MediaItem>,
        val mediaItemIndex: Int,
        val position: Long = 0L,
    ) {
        fun filterExplicit(enabled: Boolean = true) =
            if (enabled) {
                withFilteredItems(items.filterExplicit())
            } else {
                this
            }

        fun filterVideoSongs(disableVideos: Boolean = false) =
            if (disableVideos) {
                withFilteredItems(items.filterVideoSongs(true))
            } else {
                this
            }

        /**
         * Re-points [mediaItemIndex] at the item it originally selected (matched by
         * mediaId) after [newItems] has had entries removed, instead of leaving it as
         * a raw position into a now-shorter list — which would silently select and
         * play a different song than the one the user tapped.
         *
         * Matches by occurrence rather than the first same-mediaId hit, so a queue with
         * the same song listed more than once still re-points at the exact occurrence
         * that was selected instead of always snapping to the first one.
         */
        private fun withFilteredItems(newItems: List<MediaItem>): Status {
            val currentItem = items.getOrNull(mediaItemIndex)
            val newIndex = if (currentItem != null) {
                val occurrence = items.take(mediaItemIndex + 1).count { it.mediaId == currentItem.mediaId } - 1
                newItems.withIndex()
                    .filter { (_, item) -> item.mediaId == currentItem.mediaId }
                    .getOrNull(occurrence)
                    ?.index
                    ?: -1
            } else {
                -1
            }
            return copy(
                items = newItems,
                mediaItemIndex = if (newIndex >= 0) newIndex else mediaItemIndex.coerceIn(0, (newItems.size - 1).coerceAtLeast(0)),
            )
        }
    }
}

fun List<MediaItem>.filterExplicit(enabled: Boolean = true) =
    if (enabled) {
        filterNot {
            it.metadata?.explicit == true
        }
    } else {
        this
    }

fun List<MediaItem>.filterVideoSongs(disableVideos: Boolean = false) =
    if (disableVideos) {
        filterNot { it.metadata?.isVideoSong == true }
    } else {
        this
    }
