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

    @Test fun matchesSpellingAndEditionDifferences() {
        fun same(a: Recording, b: Recording) = assertTrue("$a / $b", a.matches(b) && b.matches(a))
        same(Recording.of("Don't Stop", "Beyoncé", 200), Recording.of("Dont Stop", "Beyonce", 200))
        same(Recording.of("Don’t Stop", "Simon & Garfunkel", 200), Recording.of("Don't Stop", "Simon and Garfunkel", 200))
        same(Recording.of("Bridge", "Simon & Garfunkel", 200), Recording.of("Bridge", "Simon", 200))
        same(Recording.of("Jóga", "Björk", 200), Recording.of("Joga", "Bjork", 200))
        same(Recording.of("Song", "Mø", 200), Recording.of("Song", "Mo", 200))
        for (edition in listOf("(Remastered 2011)", "[Remastered]", "- 2011 Remaster", "(2009 Digital Remaster)")) {
            same(Recording.of("Yellow", "Coldplay", 200), Recording.of("Yellow $edition", "Coldplay", 200))
        }
        val plain = Recording.of("Yellow", "Coldplay", 200)
        assertTrue(plain.score(plain)!! < plain.score(Recording.of("Yellow (Remastered)", "Coldplay", 200))!!)
        assertFalse(plain.matches(Recording.of("Yellow (Live Remastered)", "Coldplay", 200)))
        assertFalse(plain.matches(Recording.of("Yellow - Live (Remastered)", "Coldplay", 200)))
        assertFalse(Recording.of("Song", "Florence and the Machine", 200).matches(Recording.of("Song", "Florence", 200)))
    }
}
