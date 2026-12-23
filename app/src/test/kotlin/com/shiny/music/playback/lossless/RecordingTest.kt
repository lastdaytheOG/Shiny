package com.shiny.music.playback.lossless

import org.junit.Assert.*
import org.junit.Test

class RecordingTest {
    private val track = Recording.of("My Song!", "Asha", 221)

    @Test fun matchesWhitespaceCreditsAndRounding() {
        assertTrue(track.matches(Recording.of("MY   SONG", "Asha feat. Dev", 219)))
        assertTrue(track.matches(Recording.of("my song", "Asha, Dev", 223)))
        assertTrue(
            Recording.of("Kesariya", "Arijit Singh", 268)
                .matches(Recording.of("Kesariya", "Pritam~Amitabh Bhattacharya~Arijit Singh", 269)),
        )
        assertTrue(track.matches(Recording.of("My Song", "Asha • Dev", 221)))
        assertTrue(track.matchesTitleArtist(Recording.of("My Song", "Asha · Dev", 0)))
        assertFalse(track.matchesTitleArtist(Recording.of("Other Song", "Asha", 0)))
    }

    @Test fun rejectsWrongRecording() {
        for (version in listOf("Live", "Remix", "Instrumental", "2", "Acoustic")) {
            assertFalse(track.matches(Recording.of("My Song ($version)", "Asha", 221)))
        }
        assertFalse(track.matches(Recording.of("My Song", "Ash", 221)))
        assertFalse(track.matches(Recording.of("My Song", "Asha", 218)))
        assertFalse(track.matches(Recording.of("My Song", "Asha", -1)))
        assertFalse(Recording.of("🎵", "Asha", 222).let { it.matches(it) })
    }

    @Test fun retainsIndicVowelMarks() {
        assertFalse(Recording.of("दिल", "गीत", 210).matches(Recording.of("दल", "गीत", 210)))
    }

    private fun header(rate: Int, bits: Int, duration: Int) = ByteArray(42).apply {
        "fLaC".toByteArray().copyInto(this)
        this[7] = 34
        var n = (rate.toLong() shl 44) or (1L shl 41) or ((bits - 1L) shl 36) or (duration.toLong() * rate)
        for (i in 25 downTo 18) {
            this[i] = n.toByte()
            n = n ushr 8
        }
    }

    @Test fun parsesCdAndHighResolutionFormats() {
        for ((rate, bits) in listOf(44100 to 16, 96000 to 24, 192000 to 24)) {
            assertEquals(FlacInfo(rate, bits, rate * 221L), FlacInfo.parse(header(rate, bits, 221), 221))
        }
    }

    @Test fun rejectsTruncatedSpoofedAndWrongDuration() {
        val good = header(44100, 16, 221)
        assertNull(FlacInfo.parse(good.copyOf(41), 221))
        assertNull(FlacInfo.parse(good, 225))
        assertNull(FlacInfo.parse(header(0, 16, 221), 221))
        assertNull(FlacInfo.parse(good.clone().apply { this[7] = 1 }, 221))
        assertNull(FlacInfo.parse(good.clone().apply { this[0] = 1 }, 221))
    }

    @Test fun restrictsStreamHosts() {
        assertTrue(catalogueHost("stream1.pencarimovie.com"))
        assertFalse(catalogueHost("stream1.pencarimovie.com.example.com"))
        assertFalse(catalogueHost("other.pencarimovie.com"))
        assertTrue(trustedStreamHost("pms2-9988e27a23a0.herokuapp.com"))
        assertFalse(trustedStreamHost("pms2-9988e27a23a0.herokuapp.com.example.com"))
        assertFalse(trustedStreamHost("localhost"))
    }
}
