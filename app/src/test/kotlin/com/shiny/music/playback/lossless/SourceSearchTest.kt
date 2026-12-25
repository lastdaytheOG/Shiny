package com.shiny.music.playback.lossless

import com.shiny.music.models.MediaMetadata
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList

class SourceSearchTest {
    private fun song(title: String, vararg artists: String, album: String? = null) = MediaMetadata(
        "id", title, artists.map { MediaMetadata.Artist(null, it) }, 200, album = album?.let { MediaMetadata.Album("a", it) },
    )

    private fun same(title: String, artist: String, otherTitle: String, otherArtist: String) =
        Recording.of(title, artist, 200).matches(Recording.of(otherTitle, otherArtist, 200))

    @Test fun oneSlowCopyDoesNotHoldBackTheNext() = runBlocking {
        val result = withTimeout(1_000) {
            firstWorking(listOf("slow", "good"), hedgeMs = 30) { if (it == "slow") awaitCancellation() else it.uppercase() }
        }
        assertEquals("good" to "GOOD", result)
    }

    @Test fun aFailedCopyMovesOnAtOnceAndTheFirstChoiceWinsWhenItWorks() = runBlocking {
        val opened = CopyOnWriteArrayList<Int>()
        val moved = withTimeout(1_000) {
            firstWorking(listOf(1, 2, 3), hedgeMs = 60_000) { opened += it; if (it == 1) throw IOException("gone") else it }
        }
        assertEquals(2, moved.first)
        assertEquals(listOf(1, 2), opened)
        opened.clear()
        assertEquals(1, firstWorking(listOf(1, 2), hedgeMs = 5_000) { opened += it; delay(20); it }.first)
        assertEquals(listOf(1), opened)
    }

    @Test fun aCopyThatTimesOutMovesOn() = runBlocking {
        val result = withTimeout(1_000) {
            firstWorking(listOf(1, 2), hedgeMs = 60_000) { if (it == 1) withTimeout(20) { awaitCancellation() } else it }
        }
        assertEquals(2, result.second)
    }

    @Test fun songsThatMatchShareALibraryKey() {
        for ((a, b) in listOf("The Hills" to "Hills", "Pyaar Hua" to "Pyar Hua", "Dil Se Re" to "Dilse Re")) {
            assertEquals(Recording.of(a, "X", 200).titleKey, Recording.of(b, "X", 200).titleKey)
        }
    }

    @Test fun everyCopyFailingReportsTheFailure() = runBlocking {
        val error = runCatching { firstWorking<Int, Int>(listOf(1, 2), hedgeMs = 5) { throw InvalidFlac() } }.exceptionOrNull()
        assertTrue(error is InvalidFlac)
    }

    @Test fun phrasesStartExactAndGetSimpler() {
        assertEquals(
            listOf("Tu Hi Re Hariharan", "Tu Hi Re", "Tu Hi Re Kavita Krishnamurthy", "Tu Hi Re Bombay"),
            searchPhrases(song("Tu Hi Re (From \"Bombay\")", "Hariharan", "Kavita Krishnamurthy", album = "Bombay (Original Motion Picture Soundtrack)")),
        )
        assertEquals(listOf("Yellow Coldplay", "Yellow"), searchPhrases(song("Yellow", "Coldplay", album = "Yellow")))
        assertTrue("Changes 2Pac" in searchPhrases(song("Changes (Live)", "2Pac")))
    }

    @Test fun sameSongWrittenDifferentlyMatches() {
        assertTrue(same("Jai Ho", "A.R. Rahman", "Jai Ho", "AR Rahman"))
        assertTrue(same("Weightless", "The Weeknd", "Weightless", "Weeknd"))
        assertTrue(same("Dil Se Re", "A. R. Rahman", "Dilse Re", "A.R.Rahman"))
        assertTrue(same("Kesariya", "Arijit Singh - Topic", "Kesariya (From Brahmastra)", "Arijit Singh"))
        assertTrue(same("Kesariya", "Arijit Singh", "Kesariya - From \"Brahmastra\"", "Pritam / Arijit Singh"))
        assertTrue(same("São Paulo", "The Weeknd;Anitta", "São Paulo", "The Weeknd & Anitta"))
        assertTrue(same("São Paulo", "The Weeknd", "São Paulo", "Anitta & The Weeknd"))
        assertTrue(same("NORMAL (Explicit Ver.)", "BTS", "NORMAL", "BTS"))
        assertTrue(same("Pyaar Hua Ikraar Hua", "Lata Mangeshkar", "Pyar Hua Ikrar Hua", "Lata Mangeshkar"))
        assertTrue(same("Jeena Jeena", "Atif Aslam", "Jina Jina", "Atif Aslam"))
        assertTrue(same("Song", "Drake", "Song (Album Version) [Explicit]", "Drake featuring Rihanna"))
    }

    @Test fun aBracketThatOnlyNamesTheAlbumIsIgnored() {
        val plain = Recording.of("Tajdar-e-Haram", "Atif Aslam", 617, "Coke Studio Season 8")
        assertTrue(plain.matches(Recording.of("Tajdar-E-Haram (Coke Studio Season 8)", "Atif Aslam", 616, "Coke Studio: Season 8")))
        assertFalse(plain.matches(Recording.of("Tajdar-E-Haram (Live at Home)", "Atif Aslam", 616, "Live at Home")))
        assertFalse(plain.matches(Recording.of("Tajdar-E-Haram (Remix)", "Atif Aslam", 616, "Remix")))
    }

    @Test fun anExactSpellingBeatsASimilarOne() {
        val target = Recording.of("Pyaar", "Asha", 200)
        assertTrue(target.score(Recording.of("Pyaar", "Asha", 201))!! < target.score(Recording.of("Pyar", "Asha", 200))!!)
    }

    @Test fun otherVersionsStillDoNotMatch() {
        for (version in listOf("(Live)", "(From Live at Wembley)", "(From the Paris Concert)", "- Live", "(Remix)", "(Hindi)", "(Slowed)",
            "(Taylor's Version)", "(Clean)", "(Radio Edit)", "(Acoustic)", "- Reprise")) {
            assertFalse(version, same("Song", "Drake", "Song $version", "Drake"))
        }
        assertFalse(same("Song", "Drake", "Song", "Drakeo the Ruler"))
        assertFalse(same("Hot", "Drake", "Hoot", "Drake"))
        assertFalse(same("Bridge", "Simon", "Bridge", "Garfunkel and the Simons"))
        assertFalse(same("Theme", "The Band", "Theme", "Band of Horses"))
    }

    @Test fun rowsWithoutALengthAreTriedAfterRowsWithOne() {
        val source = AddonSource(ProviderSettings(SourceType.Addon, name = "Addon", endpoint = "https://a.example/manifest.json"))
        val rows = Json.parseToJsonElement("""[
            {"id":"unknown","title":"Song","artist":"Drake","format":"flac"},
            {"id":"other","title":"Song (Live)","artist":"Drake","format":"flac"},
            {"id":"known","title":"Song","artist":"Drake","duration":201,"format":"LOSSLESS"}]""")
        assertEquals(listOf("known", "unknown"),
            source.matchingCandidates(rows, Recording.of("Song", "Drake", 200), allowAlac = false).map { it.id })
    }
}
