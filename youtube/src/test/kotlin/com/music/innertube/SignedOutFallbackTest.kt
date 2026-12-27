package com.music.innertube

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class SignedOutFallbackTest {
    private class Refused(val status: Int) : Exception()

    private val tries = mutableListOf<Boolean>()

    private fun ask(signedIn: Boolean, status: Int): String = runBlocking {
        orSignedOut(signedIn, { (it as? Refused)?.status }) { login ->
            tries += login
            if (login || !signedIn) throw Refused(status)
            "found"
        }
    }

    @Test
    fun aRefusedSignInIsTriedAgainSignedOut() {
        assertEquals("found", ask(signedIn = true, status = 401))
        assertEquals("found", ask(signedIn = true, status = 403))
        assertEquals(listOf(true, false, true, false), tries)
    }

    @Test
    fun otherFailuresAreNotTriedAgain() {
        assertThrows(Refused::class.java) { ask(signedIn = true, status = 500) }
        assertThrows(Refused::class.java) { ask(signedIn = false, status = 401) }
        assertEquals(listOf(true, false), tries)
    }
}
