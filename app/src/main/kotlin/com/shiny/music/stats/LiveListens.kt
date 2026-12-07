package com.shiny.music.stats

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.CopyOnWriteArraySet

object LiveListens {
    private val plays = CopyOnWriteArraySet<PlayCounter.Play<*>>()
    private val version = MutableStateFlow(0L)

    fun changes(): StateFlow<Long> = version.asStateFlow()

    fun hasActive(): Boolean = plays.isNotEmpty()

    fun add(play: PlayCounter.Play<*>) {
        if (plays.add(play)) {
            version.update { it + 1L }
        }
    }

    fun remove(play: PlayCounter.Play<*>) {
        if (plays.remove(play)) {
            version.update { it + 1L }
        }
    }

    fun heard(): Map<Long, Long> = buildMap {
        plays.forEach { play -> play.eventId?.let { put(it, play.heardMs()) } }
    }
}
