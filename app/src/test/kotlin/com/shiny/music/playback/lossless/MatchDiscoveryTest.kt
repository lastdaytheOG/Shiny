package com.shiny.music.playback.lossless

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class MatchDiscoveryTest {
    private val target = Recording.of("City Lights", "A. R. Example", 234, "Blue Sky", "USABC2400001")
    private fun other(title: String = "City Lights", artist: String = "AR Example",
        duration: Int = 234, album: String = "Blue Sky", code: String? = null) =
        Recording.of(title, artist, duration, album, code)

    @Test fun catalogueDriftDoesNotRelaxPlayback() {
        assertNotNull(target.catalogueRank(other(duration = 238)))
        assertNotNull(target.catalogueRank(other(duration = 242)))
        assertNull(target.catalogueRank(other(duration = 242, album = "Another")))
        assertNull(target.catalogueRank(other(duration = 245)))
        assertFalse(target.matches(other(duration = 238)))
    }

    @Test fun conflictingCodesOrCreditsAreNeverIgnored() {
        assertNull(target.catalogueRank(other(code = "USABC2400002")))
        assertNull(target.catalogueRank(other(artist = "Other")))
        assertNull(target.catalogueRank(other(title = "Other", code = target.isrc)))
        assertTrue(target.catalogueRank(other(code = target.isrc))!! < target.catalogueRank(other())!!)
    }

    @Test fun versionsCannotBorrowTheOriginalCode() {
        for (label in listOf("Slowed", "Remix", "Live", "Karaoke", "Cover", "Acoustic", "Instrumental", "Sped Up")) {
            assertNull(label, target.catalogueRank(other("City Lights ($label)", code = target.isrc)))
        }
    }

    @Test fun soundtrackSuffixMustBeTheAlbum() {
        assertNotNull(target.catalogueRank(other("City Lights - Blue Sky")))
        assertNull(target.catalogueRank(other("City Lights - Another")))
    }

    @Test fun nestedRowsAndFormattedClockReachFourthCandidate() {
        val payload = Json.parseToJsonElement("""{"data":{"tracks":[""" +
            (1..5).joinToString(",") { """{"trackId":"t$it","name":"City Lights","artist":{"name":"AR Example"},"duration":"3:54","format":"FLAC"}""" } +
            "]}}")
        val source = AddonSource(ProviderSettings(SourceType.Addon, name = "Mock", endpoint = "https://a.example/manifest.json"))
        assertEquals(5, source.matchingCandidates(payload, target).size)
    }

    @Test fun brokenFirstBatchCannotHideNextQuery() = runBlocking {
        val opened = mutableListOf<String>()
        val result = verifyBatches(listOf(listOf("a"), listOf("b")), { true },
            { if (it.first() == "a") listOf("1","2","3") else listOf("3","4") }, { it }) { batch ->
            opened.addAll(batch)
            if ("4" !in batch) throw IOException()
            "4"
        }
        assertEquals("4", result)
        assertEquals(listOf("1","2","3","4"), opened)
    }

    @Test fun verificationHasABudget() = runBlocking {
        var attempts = 0
        val result = runCatching {
            verifyBatches<String, String>(listOf(listOf("a")), { true },
                { (1..50).map { it.toString() } }, { it }) { attempts += it.size; throw IOException() }
        }
        assertTrue(result.exceptionOrNull() is IOException)
        assertEquals(10, attempts)
    }

    @Test fun cancellationDoesNotStartFallback() = runBlocking {
        var searches = 0
        val failure = runCatching {
            verifyBatches<String, String>(listOf(listOf("a"), listOf("b")), { true },
                { searches++; it }, { it }) { throw CancellationException() }
        }.exceptionOrNull()
        assertTrue(failure is CancellationException)
        assertEquals(1, searches)
    }
}
