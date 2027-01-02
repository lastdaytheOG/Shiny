package com.shiny.music.playback.lossless

import com.shiny.music.models.MediaMetadata
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap

class JioSaavnResolverTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val searches = Collections.synchronizedList(mutableListOf<String>())
    private val ready = Collections.synchronizedList(mutableListOf<String>())
    private val gates = ConcurrentHashMap<String, CompletableDeferred<Unit>>()
    private val resolver = JioSaavnResolver(
        scope = scope,
        find = { track, _ ->
            searches += track.id
            gates[track.id]?.await()
            PreparedFlac("https://aac.saavncdn.com/${track.id}.mp4", ByteArray(0), 8_000_000)
        },
        canStreamNow = { true },
        now = { 0L },
        onReady = { ready += it },
    ).apply { configure(true) }

    private fun song(id: String) = MediaMetadata(id, "Song $id", listOf(MediaMetadata.Artist(null, "Singer")), 200)

    private suspend fun until(check: () -> Boolean) = withTimeout(5_000) {
        while (!check()) delay(5)
    }

    @After fun stop() = scope.cancel()

    @Test fun theNextSongIsReadyBeforeItStarts() = runBlocking {
        resolver.warm(song("next"), queued = true)
        until { resolver.ready("next") != null }
        resolver.retain("next")
        resolver.warm(song("next"))
        delay(50)
        assertEquals(listOf("next"), searches.toList())
        assertEquals(listOf("next"), ready.toList())
    }

    @Test fun lookingAheadNeverHoldsUpTheSongThatIsPlaying() = runBlocking {
        gates["next"] = CompletableDeferred()
        resolver.warm(song("next"), queued = true)
        until { "next" in searches }
        resolver.warm(song("playing"))
        until { resolver.ready("playing") != null }
        assertNull(resolver.ready("next"))
    }

    @Test fun aWaitingSongIsSearchedAtOnceWhenItStartsPlaying() = runBlocking {
        gates["first"] = CompletableDeferred()
        resolver.warm(song("first"), queued = true)
        until { "first" in searches }
        resolver.warm(song("second"), queued = true)
        delay(50)
        assertEquals(listOf("first"), searches.toList())
        resolver.warm(song("second"))
        until { resolver.ready("second") != null }
    }

    @Test fun aSearchAlreadyRunningIsKeptWhenTheSongStarts() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        gates["next"] = gate
        resolver.warm(song("next"), queued = true)
        until { "next" in searches }
        resolver.retain("next", setOf("later"))
        resolver.warm(song("next"))
        gate.complete(Unit)
        until { resolver.ready("next") != null }
        assertEquals(listOf("next"), searches.toList())
    }

    @Test fun songsThatLeaveTheQueueAreDropped() = runBlocking {
        gates["gone"] = CompletableDeferred()
        resolver.warm(song("gone"), queued = true)
        until { "gone" in searches }
        resolver.retain("playing", setOf("next"))
        resolver.warm(song("next"), queued = true)
        until { resolver.ready("next") != null }
        gates.remove("gone")
        resolver.warm(song("gone"))
        until { resolver.ready("gone") != null }
    }

    @Test fun aTouchedSongIsSearchedWhileAnotherPlays() = runBlocking {
        gates["playing"] = CompletableDeferred()
        resolver.warm(song("playing"))
        until { "playing" in searches }
        resolver.touch(song("touched"))
        until { resolver.ready("touched") != null }
        resolver.retain("touched")
        resolver.warm(song("touched"))
        delay(50)
        assertEquals(1, searches.count { it == "touched" })
    }

    @Test fun aTouchSurvivesQueueChangesUntilAnotherSongIsTouched() = runBlocking {
        gates["first"] = CompletableDeferred()
        resolver.touch(song("first"))
        until { "first" in searches }
        resolver.retain("playing", setOf("next"))
        assertNotNull(resolver.pending("first"))
        resolver.touch(song("second"))
        until { resolver.ready("second") != null }
        assertNull(resolver.pending("first"))
    }

    @Test fun aTouchNeverStopsTheSearchForTheSongThatIsPlaying() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        gates["playing"] = gate
        resolver.warm(song("playing"))
        until { "playing" in searches }
        resolver.touch(song("playing"))
        resolver.touch(song("other"))
        assertNotNull(resolver.pending("playing"))
        gate.complete(Unit)
        until { resolver.ready("playing") != null }
    }

    @Test fun clearingForgetsEveryMatch() = runBlocking {
        resolver.warm(song("one"))
        until { resolver.ready("one") != null }
        resolver.clear()
        assertNull(resolver.ready("one"))
        resolver.warm(song("one"))
        until { resolver.ready("one") != null }
        assertNotNull(resolver.ready("one"))
        assertTrue(searches.size == 2)
    }
}
