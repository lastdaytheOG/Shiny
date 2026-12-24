package com.shiny.music.playback

import androidx.media3.common.Metadata
import androidx.media3.extractor.metadata.id3.InternalFrame
import androidx.media3.extractor.metadata.id3.TextInformationFrame
import androidx.media3.extractor.metadata.vorbis.VorbisComment
import org.junit.Assert.*
import org.junit.Test

class ReplayGainTest {
    @Test fun readsEveryTagStyle() {
        val entries = listOf(
            VorbisComment("REPLAYGAIN_TRACK_GAIN", "-8.50 dB"),
            TextInformationFrame("TXXX", "replaygain_track_gain", listOf("-8.50 dB")),
            InternalFrame("com.apple.iTunes", "replaygain_track_gain", "-8.50 dB"),
        )
        for (entry in entries) assertEquals(-4.5f, ReplayGain.from(Metadata(entry))!!.gainDb(false)!!, 0.001f)
    }

    @Test fun choosesAlbumOrTrackAndFallsBack() {
        val both = ReplayGain(trackGain = -6f, albumGain = -9f)
        assertEquals(-2f, both.gainDb(false)!!, 0.001f)
        assertEquals(-5f, both.gainDb(true)!!, 0.001f)
        assertEquals(-2f, ReplayGain(trackGain = -6f).gainDb(true)!!, 0.001f)
        assertEquals(-5f, ReplayGain(albumGain = -9f).gainDb(false)!!, 0.001f)
    }

    @Test fun neverBoostsPastThePeak() {
        assertEquals(0f, ReplayGain(trackGain = 5f, trackPeak = 1f).gainDb(false)!!, 0.001f)
        assertEquals(6.02f, ReplayGain(trackGain = 5f, trackPeak = 0.5f).gainDb(false)!!, 0.01f)
    }

    @Test fun readsOpusGainAndIgnoresJunk() {
        assertEquals(-5f, ReplayGain.parse(mapOf("r128_track_gain" to "-2560"))!!.trackGain!!, 0.001f)
        assertNull(ReplayGain.parse(mapOf("replaygain_track_gain" to "none")))
        assertNull(ReplayGain.parse(mapOf("replaygain_track_gain" to "900 dB")))
        assertNull(ReplayGain.from(null))
    }
}
