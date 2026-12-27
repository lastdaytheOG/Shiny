package com.shiny.music.playback

import androidx.media3.common.MediaItem
import com.shiny.music.playback.queues.Queue

/**
 * A say over playback requests before they reach the player. Listen Together installs one:
 * while you are a guest, a song you pick goes into the session's shared queue instead of
 * replacing what the room is hearing, and the transport becomes the room's.
 *
 * Every method returns true when it took the request, so the caller must not act on it.
 */
interface PlaybackGate {
    val inSession: Boolean get() = false
    fun interceptPlay(queue: Queue): Boolean
    fun interceptEnqueue(items: List<MediaItem>, next: Boolean): Boolean
    fun interceptTransport(action: TransportAction, positionMs: Long = 0L): Boolean
    fun interceptQueueEdit(edit: QueueEdit): Boolean = false
}

sealed interface QueueEdit {
    data class Play(val index: Int) : QueueEdit
    data class PlayNext(val index: Int) : QueueEdit
    data class Move(val index: Int) : QueueEdit
    data class Remove(val index: Int) : QueueEdit
    data object Clear : QueueEdit
}

enum class TransportAction { Toggle, Play, Pause, Seek, Next, Previous, Radio, Mode }
