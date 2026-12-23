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

    @Test fun waitsForStableClockAfterChangingSpeed() {
        val sync = SyncWindow()
        assertTrue(sync.sample(-140f, true) > 1f)
        assertTrue(sync.sample(55f, true) < 1f)
        repeat(3) { sync.sample(9f, true) }
        assertFalse(sync.ready)
        sync.sample(32f, true)
        repeat(3) { sync.sample(1f, true) }
        assertFalse(sync.ready)
        sync.sample(3f, true)
        assertTrue(sync.ready)
        sync.sample(0f, false)
        assertFalse(sync.ready)
    }

    @Test fun lateFlacSeeksInsideTheBufferWithHeadroom() {
        assertEquals(14_350L, catchUpTarget(14_000, 8_000, 18_000, 1f))
        assertEquals(14_700L, catchUpTarget(14_000, 8_000, 18_000, 2f))
        assertNull(catchUpTarget(14_000, 8_000, 15_000, 1f))
        assertNull(catchUpTarget(14_000, 14_010, 20_000, 1f))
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
