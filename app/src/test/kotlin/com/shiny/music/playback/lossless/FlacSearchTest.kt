package com.shiny.music.playback.lossless

import com.shiny.music.models.MediaMetadata
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import java.net.SocketTimeoutException

class FlacSearchTest {
    private val song = MediaMetadata("id", "Test", listOf(MediaMetadata.Artist(null, "Artist")), 180)
    private val audio = PreparedFlac("https://example.invalid/song", byteArrayOf(), 1, "Backup")

    private fun provider(label: String, find: suspend () -> PreparedFlac?) = object : FlacProvider {
        override val name = label
        override suspend fun lookup(song: MediaMetadata, allowed: () -> Boolean) = find()
    }

    private suspend fun FlacSearch.search(force: Boolean = false) = find(song, { true }, force) { _, _ -> }

    @Test fun firstValidResponseCancelsSlowRequests() = runBlocking {
        var cancelled = false
        val slow = provider("Slow") {
            try { awaitCancellation() } finally { cancelled = true }
        }
        val sources = listOf(slow, provider("Empty") { null }, provider("Backup") { audio })
        val result = withTimeout(1000) { FlacSearch(sources, staggerMs = 5).search() }
        assertEquals(audio, result.audio)
        assertTrue(cancelled)
    }

    @Test fun timeoutRetriesThenSucceeds() = runBlocking {
        var attempt = 0
        val source = provider("Slow") { if (++attempt == 1) throw SocketTimeoutException() else audio }
        val states = mutableListOf<FlacStatus>()
        val result = FlacSearch(listOf(source), backoffMs = 1).find(song, { true }, false) { s, _ -> states += s }
        assertEquals(listOf(FlacStatus.Searching, FlacStatus.Retrying), states)
        assertEquals(FlacStatus.Ready, result.status)
    }

    @Test fun healthIsIndependentAndManualRetryBypassesCooldown() = runBlocking {
        var time = 0L
        var failures = 0
        var healthy = 0
        val flaky = provider("Flaky") { failures++; throw SocketTimeoutException() }
        val empty = provider("No result") { healthy++; null }
        val search = FlacSearch(listOf(flaky, empty), { time }, 0, 0)
        assertEquals(FlacStatus.Timeout, search.search().status)
        assertEquals(FlacStatus.Busy, search.search().status)
        assertEquals(2, failures)
        assertEquals(1, healthy)
        assertEquals(FlacStatus.Timeout, search.search(force = true).status)
        assertEquals(4, failures)
        time = 150_000
        assertEquals(FlacStatus.Timeout, search.search().status)
        assertEquals(6, failures)
    }

    @Test fun badFlacDoesNotPauseTheProvider() = runBlocking {
        var calls = 0
        val source = FlacSearch(listOf(provider("Broken") { calls++; throw InvalidFlac() }), backoffMs = 1)
        repeat(4) { assertEquals(FlacStatus.Invalid, source.search().status) }
        assertEquals(4, calls)
    }

    @Test fun readyBackupWaitsOnlyBrieflyForSlowPreferredSource() = runBlocking {
        fun ranked(label: String, rank: Int, find: suspend () -> PreparedFlac?) = object : FlacProvider {
            override val name = label
            override val priority = rank
            override suspend fun lookup(song: MediaMetadata, allowed: () -> Boolean) = find()
        }
        val backup = ranked("Backup", 5) { audio }
        val stalled = ranked("Preferred", 1) { awaitCancellation() }
        val quick = ranked("Preferred", 1) { kotlinx.coroutines.delay(60); audio.copy(provider = "Preferred") }
        assertEquals("Backup", withTimeout(2000) {
            FlacSearch(listOf(stalled, backup), staggerMs = 1, priorityGraceMs = 150).search().audio?.provider
        })
        assertEquals("Preferred", FlacSearch(listOf(quick, backup), staggerMs = 1, priorityGraceMs = 1500).search().audio?.provider)
    }

    @Test fun badFlacDoesNotWinOrRetry() = runBlocking {
        var calls = 0
        val invalid = provider("Broken") { calls++; throw InvalidFlac() }
        val source = FlacSearch(listOf(invalid, provider("Backup") { audio }), staggerMs = 1)
        assertEquals("Backup", source.search().audio?.provider)
        assertEquals(1, calls)
    }

    @Test fun noNetworkWhenPolicyBlocks() = runBlocking {
        val search = FlacSearch(listOf(provider("Blocked") { fail("network call"); null }))
        assertNull(search.find(song, { false }, false) { _, _ -> }.audio)
    }

    @Test fun missesExpireAndOnlySkipThatProvider() = runBlocking {
        var calls = 0
        var time = 0L
        val source = provider("Miss") { calls++; null }
        val search = FlacSearch(listOf(source), { time })
        repeat(2) { assertEquals(FlacStatus.NoMatch, search.search().status) }
        assertEquals(1, calls)
        time += 86_400_001
        search.search()
        search.search(force = true)
        assertEquals(3, calls)
    }

    @Test fun tierThenPriorityWithImmediateFailover() = runBlocking {
        val order = mutableListOf<String>()
        fun source(label: String, rank: Int, weight: Int) = object : FlacProvider {
            override val tier = rank
            override val priority = weight
            override val name = label
            override suspend fun lookup(song: MediaMetadata, allowed: () -> Boolean): PreparedFlac? {
                order += name
                return null
            }
        }
        val search = FlacSearch(listOf(source("archive", 3, 1), source("api", 2, 3),
            source("second", 1, 6), source("first", 1, 2)), staggerMs = 2000)
        withTimeout(900) { search.search() }
        assertEquals(listOf("first", "second", "api", "archive"), order)
    }

    @Test fun confirmedMissSurvivesRestartButRetryCanReplaceIt() = runBlocking {
        val dir = kotlin.io.path.createTempDirectory().toFile()
        try {
            var calls = 0
            val api = provider("API") { if (++calls == 1) null else audio }
            fun reopen() = FlacSearch(listOf(api), missRoot = dir)
            assertEquals(FlacStatus.NoMatch, reopen().search().status)
            assertEquals(FlacStatus.NoMatch, reopen().search().status)
            assertEquals(1, calls)
            assertEquals(audio, reopen().search(force = true).audio)
            assertEquals(audio, reopen().search().audio)
            assertEquals(3, calls)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun aDeadlineDoesNotStartAnotherFullBudgetOrCacheAMiss() = runBlocking {
        var calls = 0
        val provider = object : FlacProvider {
            override val name = "Deadline"
            override val lookupTimeoutMs = 80L
            override suspend fun lookup(song: MediaMetadata, allowed: () -> Boolean): PreparedFlac {
                if (++calls == 1) awaitCancellation()
                return audio
            }
        }
        val search = FlacSearch(listOf(provider))
        assertEquals(FlacStatus.Timeout, search.search().status)
        assertEquals(1, calls)
        assertEquals(audio, search.search().audio)
    }

    @Test fun strictPriorityKeepsReadyBackupUntilPinnedSourceCompletes() = runBlocking {
        var backupReady = false
        val preferred = object : FlacProvider {
            override val name = "Pinned"
            override val tier = 0
            override suspend fun lookup(song: MediaMetadata, allowed: () -> Boolean): PreparedFlac {
                kotlinx.coroutines.delay(120)
                return audio.copy(provider = name)
            }
        }
        val backup = provider("Backup") { backupReady = true; audio }
        val search = FlacSearch(listOf(backup, preferred), staggerMs = 1, priorityHeadStartMs = 1)
        assertEquals("Pinned", search.search().audio?.provider)
        assertTrue(backupReady)
        search.selectionMode = LosslessSelectionMode.Fastest
        assertEquals("Backup", search.search().audio?.provider)
    }

    @Test fun aStuckPinnedSourceOnlyHoldsAReadyBackupBriefly() = runBlocking {
        val stuck = object : FlacProvider {
            override val name = "Pinned"
            override val tier = 0
            override suspend fun lookup(song: MediaMetadata, allowed: () -> Boolean): PreparedFlac? = awaitCancellation()
        }
        val search = FlacSearch(listOf(stuck, provider("Backup") { audio }), staggerMs = 1, priorityHeadStartMs = 1,
            priorityGraceMs = 20, pinnedGraceMs = 120)
        assertEquals("Backup", withTimeout(1_000) { search.search().audio?.provider })
    }

    @Test fun aSourceThatRemembersTheSongStartsAtOnce() = runBlocking {
        val first = provider("First") { awaitCancellation() }
        val knows = object : FlacProvider {
            override val name = "Knows"
            override fun remembers(target: Recording) = target == Recording.of(song)
            override suspend fun lookup(song: MediaMetadata, allowed: () -> Boolean) = audio
        }
        val search = FlacSearch(listOf(first, knows), staggerMs = 60_000)
        assertEquals(audio, withTimeout(1_000) { search.search().audio })
    }

    @Test fun ceilingAppliesToOrdinaryProvidersAndDoesNotCachePolicyRejections() = runBlocking {
        val high = audio.copy(info = FlacInfo(96000, 24, 17280000))
        val cd = audio.copy(info = FlacInfo(44100, 16, 7938000))
        val source = provider("Server") { high }
        val search = FlacSearch(listOf(source))
        assertEquals(FlacStatus.AboveCeiling,
            search.find(song, { true }, false, QualityCeiling.Cd) { _, _ -> }.status)
        assertSame(high, search.search().audio)
        val fallback = FlacSearch(listOf(source, provider("CD") { cd }), staggerMs = 1)
        assertSame(cd, fallback.find(song, { true }, false, QualityCeiling.Cd) { _, _ -> }.audio)
    }

    @Test fun bestQualityAllowsHigherRateWithinGracePeriod() = runBlocking {
        val first = audio.copy(info = FlacInfo(96000, 24, 17280000))
        val best = audio.copy(info = FlacInfo(192000, 24, 34560000))
        val search = FlacSearch(listOf(provider("A") { first }, provider("B") {
            kotlinx.coroutines.delay(25)
            best
        }), staggerMs = 1, selectionMode = LosslessSelectionMode.BestQuality)
        assertSame(best, search.search().audio)
    }

    @Test fun archiveRedirectsAreRestricted() {
        assertTrue(archiveHost("ia801601.us.archive.org"))
        assertTrue(archiveHost("dn720006.ca.archive.org"))
        assertFalse(archiveHost("archive.org.attacker.example"))
        assertFalse(archiveHost("unrelated.archive.org"))
    }
}
