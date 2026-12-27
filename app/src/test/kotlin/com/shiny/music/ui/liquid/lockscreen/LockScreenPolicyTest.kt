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

    private val ready = LockAccess(allowed = true, notifications = true, channel = true, fullScreen = true, overlay = true, brand = LockBrand.Oppo)

    @Test
    fun asksForNothingUntilThePhoneRefuses() {
        assertEquals(null, LockScreenPolicy.nextStep(ready.copy(brandSwitch = false), refused = false))
        assertEquals(null, LockScreenPolicy.nextStep(ready.copy(notifications = false), refused = false))
    }

    @Test
    fun namesTheSwitchThatIsReallyOff() {
        fun step(access: LockAccess) = LockScreenPolicy.nextStep(access, refused = true)
        assertEquals(LockStep.Notifications, step(ready.copy(notifications = false, fullScreen = false)))
        assertEquals(LockStep.Channel, step(ready.copy(channel = false)))
        assertEquals(LockStep.FullScreen, step(ready.copy(fullScreen = false)))
        assertEquals(LockStep.Overlay, step(ready.copy(overlay = false)))
        assertEquals(LockStep.PopUps, step(ready))
        assertEquals(LockStep.PopUps, step(ready.copy(brandSwitch = false)))
        assertEquals(LockStep.Phone, step(ready.copy(brandSwitch = true)))
        assertEquals(LockStep.Phone, step(ready.copy(brand = LockBrand.Other)))
    }

    @Test
    fun xiaomiPhonesAreAskedUpFrontOnlyWhileTheirSwitchesAreOff() {
        val xiaomi = ready.copy(brand = LockBrand.Xiaomi)
        assertEquals(LockStep.Xiaomi, LockScreenPolicy.nextStep(xiaomi.copy(brandSwitch = false), refused = false))
        assertEquals(null, LockScreenPolicy.nextStep(xiaomi.copy(brandSwitch = true), refused = false))
        assertEquals(null, LockScreenPolicy.nextStep(xiaomi.copy(brandSwitch = null), refused = false))
    }

    @Test
    fun knowsPhoneFamiliesHoweverTheNameIsWritten() {
        listOf("realme", "OPPO", "OnePlus").forEach { assertEquals(LockBrand.Oppo, LockScreenPolicy.brand(it)) }
        listOf("Xiaomi", "Redmi", "POCO").forEach { assertEquals(LockBrand.Xiaomi, LockScreenPolicy.brand(it)) }
        listOf("samsung", "Google", "").forEach { assertEquals(LockBrand.Other, LockScreenPolicy.brand(it)) }
    }

    @Test
    fun theCardLeavesOnceThereIsNothingLeftToCheck() {
        fun again(asked: LockStep?, next: LockStep?, access: LockAccess = ready) = LockScreenPolicy.worthAnotherTry(asked, next, access)
        assertTrue(again(LockStep.PopUps, LockStep.PopUps))
        assertTrue(again(LockStep.Notifications, LockStep.PopUps))
        assertTrue(again(LockStep.FullScreen, LockStep.Overlay))
        assertFalse(again(LockStep.Overlay, LockStep.Overlay))
        assertFalse(again(LockStep.Notifications, LockStep.Notifications))
        assertFalse(again(LockStep.Notifications, LockStep.FullScreen))
        assertFalse(again(LockStep.PopUps, LockStep.PopUps, ready.copy(brandSwitch = false)))
        assertTrue(again(LockStep.PopUps, LockStep.Phone, ready.copy(brandSwitch = true)))
        assertFalse(again(null, LockStep.PopUps))
    }

    @Test
    fun staysAwayWhenAQuickTouchUnlockedThePhoneFirst() {
        assertTrue(LockScreenPolicy.alreadyUnlocked(lit = true, locked = false))
        assertFalse(LockScreenPolicy.alreadyUnlocked(lit = false, locked = false))
        assertFalse(LockScreenPolicy.alreadyUnlocked(lit = false, locked = true))
        assertFalse(LockScreenPolicy.alreadyUnlocked(lit = true, locked = true))
    }

    @Test
    fun aQuickUnlockOrDoNotDisturbIsNotARefusal() {
        fun refused(showing: Boolean = false, announced: Boolean = true, locked: Boolean = true, lit: Boolean = true, quiet: Boolean = false) =
            LockScreenPolicy.refused(showing, announced, locked, lit, quiet)
        assertTrue(refused())
        assertTrue(refused(announced = false, lit = false))
        assertFalse(refused(showing = true))
        assertFalse(refused(locked = false))
        assertFalse(refused(lit = false))
        assertFalse(refused(quiet = true))
    }
}
