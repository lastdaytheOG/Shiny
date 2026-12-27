package com.shiny.music.ui.liquid.lockscreen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LockScreenPolicyTest {
    private fun wanted(
        enabled: Boolean = true,
        allowed: Boolean = true,
        inCall: Boolean = false,
        hasSong: Boolean = true,
        playing: Boolean = true,
        pausedForMs: Long? = null,
    ) = LockScreenPolicy.wanted(enabled, allowed, inCall, hasSong, playing, pausedForMs)

    @Test
    fun showsOnlyWhenTurnedOnAllowedAndPlaying() {
        assertTrue(wanted())
        assertFalse(wanted(enabled = false))
        assertFalse(wanted(allowed = false))
        assertFalse(wanted(hasSong = false))
        assertFalse(wanted(playing = false))
    }

    @Test
    fun neverCoversACall() {
        assertFalse(wanted(inCall = true))
        assertFalse(wanted(inCall = true, playing = false, pausedForMs = 1_000L))
    }

    @Test
    fun aPausedSongStaysForAWhileThenLeaves() {
        assertTrue(wanted(playing = false, pausedForMs = 30_000L))
        assertTrue(wanted(playing = false, pausedForMs = LockScreenPolicy.PausedStayMs))
        assertFalse(wanted(playing = false, pausedForMs = LockScreenPolicy.PausedStayMs + 1))
    }

    @Test
    fun layoutFollowsTheSongOnlyWhenAsked() {
        val fixed = LockScreenLook(layout = LockLayout.Vinyl)
        assertEquals(LockLayout.Vinyl, fixed.layoutFor("abc"))
        val changing = fixed.copy(changeWithSong = true)
        assertEquals(LockLayout.Vinyl, changing.layoutFor(null))
        assertEquals(changing.layoutFor("abc"), changing.layoutFor("abc"))
        assertTrue((0..40).map { changing.layoutFor("song$it") }.toSet().size == LockLayout.entries.size)
    }
}
