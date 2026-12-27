package com.shiny.music.utils

import android.view.WindowManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Test

class WindowGoneHandlerTest {
    private val gone = mutableListOf<Throwable>()
    private val crashes = mutableListOf<Throwable>()

    private fun fail(error: Throwable) {
        CoroutineScope(Dispatchers.Unconfined + windowGoneHandler({ gone += it }, { crashes += it })).launch { throw error }
    }

    @Test
    fun `a sheet shown after its screen closed is not a crash`() {
        val error = WindowManager.BadTokenException()
        fail(error)
        assertEquals(listOf<Throwable>(error), gone)
        assertEquals(emptyList<Throwable>(), crashes)
    }

    @Test
    fun `every other failure still crashes`() {
        val error = IllegalStateException("broken")
        fail(error)
        assertEquals(emptyList<Throwable>(), gone)
        assertEquals(listOf<Throwable>(error), crashes)
    }
}
