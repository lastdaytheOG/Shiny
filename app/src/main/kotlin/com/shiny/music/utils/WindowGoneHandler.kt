package com.shiny.music.utils

import android.view.WindowManager
import kotlinx.coroutines.CoroutineExceptionHandler

fun windowGoneHandler(
    onWindowGone: (Throwable) -> Unit,
    onCrash: (Throwable) -> Unit = { error ->
        val thread = Thread.currentThread()
        thread.uncaughtExceptionHandler?.uncaughtException(thread, error)
    },
) = CoroutineExceptionHandler { _, error ->
    if (error is WindowManager.BadTokenException) onWindowGone(error) else onCrash(error)
}
