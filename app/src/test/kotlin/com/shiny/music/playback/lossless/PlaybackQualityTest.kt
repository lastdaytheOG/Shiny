package com.shiny.music.playback.lossless

import org.junit.Assert.*
import org.junit.Test

class PlaybackQualityTest {
    private val opus = PlaybackQuality(
        "id", "YouTube Music", "Opus", 48000, null, 128000, false, 2, null, FlacStatus.Searching
    )

    @Test fun lateMatchKeepsActiveCodecUntilSelected() {
        assertEquals("Opus · Checking…", opus.label)
        val ready = opus.copy(status = FlacStatus.Ready)
        assertFalse(ready.lossless)
        assertEquals("Opus · 128 kbps", ready.label)
        val playing = ready.copy(codec = "FLAC", bits = 24, sampleRate = 96000, verified = true, status = null)
        assertTrue(playing.lossless)
        assertEquals("Hi-Res Lossless · 24/96", playing.label)
    }

    @Test fun estimatesOnlyFromKnownLengthAndDuration() {
        assertNull(averageBitrate(null, 180000))
        assertNull(averageBitrate(10, -1))
        assertEquals(128000, averageBitrate(2880000, 180000))
        assertEquals("≈128 kbps", opus.copy(estimated = true).bitrateLabel)
    }

    @Test fun offsetCountsOnlyOnceBothPlayersAdvanceSteadily() {
        val sync = SyncWindow()
        assertNull(sync.steady(-140f, true))
        assertNull(sync.steady(55f, true))
        repeat(2) { assertNull(sync.steady(90f, true)) }
        assertNull(sync.steady(96f, true))
        assertEquals(91.5f, sync.steady(90f, true)!!, 0.01f)
        assertNull(sync.steady(0f, false))
        repeat(3) { assertNull(sync.steady(4f, true)) }
        assertEquals(4f, sync.steady(4f, true)!!, 0.01f)
        sync.clear()
        assertNull(sync.steady(4f, true))
    }

    @Test fun switchAcceptsALooserMatchRatherThanStayingOnTheOldAudio() {
        assertEquals(16f, syncTolerance(0), 0f)
        assertEquals(32f, syncTolerance(1_500), 0f)
        assertEquals(60f, syncTolerance(9_000), 0f)
    }

    @Test fun lateFlacSeeksInsideTheBufferWithHeadroom() {
        assertEquals(14_350L, catchUpTarget(14_000, 8_000, 18_000, 1f))
        assertEquals(14_700L, catchUpTarget(14_000, 8_000, 18_000, 2f))
        assertNull(catchUpTarget(14_000, 8_000, 15_000, 1f))
        assertNull(catchUpTarget(14_000, 14_360, 20_000, 1f))
        assertEquals(14_200L, catchUpTarget(14_000, 14_010, 20_000, 1f, 200f))
    }

    @Test fun onlyPlayerSideFailuresReuseTheMatch() {
        assertTrue(FlacStatus.SwitchFailed.canReuseMatch)
        assertTrue(FlacStatus.SwitchBuffering.canReuseMatch)
        assertTrue(FlacStatus.SwitchDecoder.canReuseMatch)
        assertFalse(FlacStatus.SwitchSource.canReuseMatch)
        assertFalse(FlacStatus.Expired.canReuseMatch)
        assertTrue(FlacStatus.SwitchSource.canRetry)
        assertFalse(FlacStatus.Switching.canRetry)
    }

    @Test fun neverInfersLosslessFromSampleRate() {
        assertFalse(opus.copy(sampleRate = 192000).lossless)
        assertEquals("AAC", streamCodec("audio/mp4a-latm"))
        assertEquals("Opus", streamCodec("audio/opus"))
        assertFalse(opus.copy(codec = "FLAC", bits = 24, sampleRate = 96000).lossless)
        assertEquals("Lossless · 16/44.1", opus.copy(codec = "FLAC", bits = 16, sampleRate = 44100, verified = true).label)
        assertEquals("Lossless · 24/48", opus.copy(codec = "ALAC", bits = 24, verified = true).label)
        assertEquals("Opus · 128 kbps", opus.copy(status = FlacStatus.SwitchFailed).label)
    }
}
