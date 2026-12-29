package com.shiny.music.utils

import timber.log.Timber

// Set from a background thread at startup and read from any thread.
@Volatile
var exceptionReporter: ((Throwable) -> Unit)? = null

@Volatile
var crashNote: ((String, String) -> Unit)? = null

@Volatile
var crashScreen: String? = null

fun noteCrash(thread: Thread, throwable: Throwable) {
    val note = crashNote ?: return
    runCatching {
        note("crash_thread", thread.name)
        note("crash_screen", crashScreen ?: "none")
        note("crash_frames", throwable.stackTrace.size.toString())
    }
}

fun reportException(throwable: Throwable) {
    Timber.e(throwable)
    exceptionReporter?.invoke(throwable)
}
