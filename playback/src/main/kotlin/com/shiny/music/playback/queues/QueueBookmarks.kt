package com.shiny.music.playback.queues

import com.music.innertube.models.WatchEndpoint

fun QueueBookmark.reopen(title: String?): Queue? = when (kind) {
    YouTubePlaylistQueue.KIND -> YouTubePlaylistQueue(playlistId = id, playlistTitle = title, initialContinuation = page)
    YouTubeQueue.KIND -> YouTubeQueue(WatchEndpoint(playlistId = id), resumeAt = page)
    else -> null
}
