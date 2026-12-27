package com.shiny.music.ui.liquid

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

internal suspend fun Lifecycle.pollWhileVisible(everyMs: Long, read: suspend () -> Unit) {
    repeatOnLifecycle(Lifecycle.State.STARTED) {
        while (currentCoroutineContext().isActive) {
            read()
            delay(everyMs)
        }
    }
}
