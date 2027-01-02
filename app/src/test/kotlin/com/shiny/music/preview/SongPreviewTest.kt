package com.shiny.music.preview

import com.shiny.music.models.MediaMetadata
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExecutorCoroutineDispatcher
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.Executors

class SongPreviewTest {
    private lateinit var main: ExecutorCoroutineDispatcher
    private lateinit var scope: CoroutineScope
    private lateinit var preview: SongPreview

    private var musicPlaying = false
    private var overlap = false
    private var woken = 0
    private var silenced = 0
    private var focus = true
    private var mayResume = true
    private var length = 250L
    private var best: Long? = null
    private var problem: PreviewProblem? = null
    private val decks = ArrayList<Deck>()
    private var build: (Deck) -> Unit = {}
    private val errors = ArrayList<Throwable>()

    inner class Deck(val song: MediaMetadata, val unplug: () -> Unit) : PreviewDeck {
        var gate: CompletableDeferred<Boolean>? = null
        var total = 200_000L
        var playing = false
        var released = false
        var startedAt = 0L
        var loudest = 0f
        private var base = 0L
        private var since = 0L
        override val positionMs get() = base + if (playing) (System.nanoTime() - since) / 1_000_000 else 0L
        override val durationMs get() = total
        override val seekable = true
        override val ended get() = total > 0 && positionMs >= total
        override var failed = false
        override var volume = 1f
            set(value) { field = value; if (playing) loudest = maxOf(loudest, value) }
        override suspend fun prepare(startMs: Long): Boolean {
            base = startMs; startedAt = startMs
            return gate?.await() ?: true
        }
        override fun seekTo(positionMs: Long) { base = positionMs; startedAt = positionMs }
        override fun play() {
            if (musicPlaying) overlap = true
            since = System.nanoTime(); playing = true
        }
        override fun pause() { base = positionMs; playing = false }
        override fun release() { playing = false; released = true }
    }

    private val host = object : PreviewHost {
        override val musicPlaying get() = this@SongPreviewTest.musicPlaying
        override fun musicMayResume() = mayResume
        override fun volume() = 0.8f
        override suspend fun problem(song: MediaMetadata) = this@SongPreviewTest.problem
        override suspend fun bestPart(song: MediaMetadata) = best
        override suspend fun lengthMs() = length
        override fun open(song: MediaMetadata, onUnplugged: () -> Unit) = Deck(song, onUnplugged).also { build(it); decks += it }
        override fun claimAudio() = focus
        override suspend fun quietMusic() { delay(5); this@SongPreviewTest.musicPlaying = false }
        override suspend fun wakeMusic() { woken++; this@SongPreviewTest.musicPlaying = true }
        override fun releaseAudio() { silenced++ }
    }

    @Before
    fun start() {
        main = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
        scope = CoroutineScope(SupervisorJob() + main)
        preview = SongPreview(scope, host, report = { errors += it })
    }

    @After
    fun stop() {
        scope.cancel()
        main.close()
    }

    private fun song(id: String, seconds: Int = 200) = MediaMetadata(id, id, emptyList(), seconds)

    private fun test(block: suspend () -> Unit) = runBlocking { withTimeout(20_000) { withContext(main) { block() } } }

    private suspend fun until(check: () -> Boolean) = withTimeout(5_000) { while (!check()) delay(3) }

    private suspend fun playing(id: String) = until { preview.state.value?.let { it.songId == id && it.phase == PreviewPhase.Playing } == true }

    @Test
    fun `music that was playing comes back when the preview ends`() = test {
        musicPlaying = true
        preview.start(song("a"))
        playing("a")
        assertFalse(musicPlaying)
        assertTrue(preview.keepsMusicWaiting)
        until { preview.state.value == null && woken == 1 }
        assertTrue(musicPlaying)
        assertTrue(decks.single().released)
        assertEquals(0.8f, decks.single().loudest, 0.01f)
        assertFalse(overlap)
        assertFalse(preview.holdsMusic)
        assertTrue(errors.isEmpty())
    }

    @Test
    fun `paused music stays paused`() = test {
        preview.start(song("a"))
        playing("a")
        until { preview.state.value == null }
        delay(30)
        assertEquals(0, woken)
        assertEquals(1, silenced)
        assertFalse(musicPlaying)
    }

    @Test
    fun `music keeps playing until the preview is ready`() = test {
        musicPlaying = true
        val gate = CompletableDeferred<Boolean>()
        build = { it.gate = gate }
        preview.start(song("a"))
        delay(60)
        assertTrue(musicPlaying)
        assertEquals(PreviewPhase.Preparing, preview.state.value?.phase)
        gate.complete(true)
        playing("a")
        assertFalse(musicPlaying)
    }

    @Test
    fun `a preview that cannot load never interrupts the music`() = test {
        musicPlaying = true
        build = { it.gate = CompletableDeferred(false) }
        preview.start(song("a"))
        until { preview.state.value?.phase == PreviewPhase.Failed }
        assertEquals(PreviewProblem.Unavailable, preview.state.value?.problem)
        assertTrue(musicPlaying)
        assertEquals(0, woken)
        assertTrue(decks.single().released)
    }

    @Test
    fun `an unavailable song is refused before anything opens`() = test {
        musicPlaying = true
        problem = PreviewProblem.Offline
        preview.start(song("a"))
        until { preview.state.value?.problem == PreviewProblem.Offline }
        assertTrue(decks.isEmpty())
        assertTrue(musicPlaying)
    }

    @Test
    fun `leaving while it loads changes nothing`() = test {
        musicPlaying = true
        build = { it.gate = CompletableDeferred() }
        preview.start(song("a"))
        until { decks.size == 1 }
        preview.stop("a")
        until { decks.single().released }
        delay(30)
        assertNull(preview.state.value)
        assertTrue(musicPlaying)
        assertEquals(0, woken)
    }

    @Test
    fun `stopping early brings the music back once`() = test {
        musicPlaying = true
        length = 5_000
        preview.start(song("a"))
        playing("a")
        preview.stop("a")
        preview.stop("a")
        preview.stop()
        until { woken == 1 }
        delay(60)
        assertEquals(1, woken)
        assertTrue(decks.single().released)
        assertTrue(musicPlaying)
    }

    @Test
    fun `closing another song's menu does not stop this preview`() = test {
        length = 5_000
        preview.start(song("a"))
        playing("a")
        preview.stop("b")
        delay(20)
        assertEquals("a", preview.state.value?.songId)
    }

    @Test
    fun `a second preview remembers the music from before the first`() = test {
        musicPlaying = true
        length = 5_000
        preview.start(song("a"))
        playing("a")
        length = 200
        preview.start(song("b"))
        playing("b")
        assertEquals(0, woken)
        assertTrue(decks.first().released)
        until { woken == 1 }
        assertTrue(musicPlaying)
        assertFalse(overlap)
    }

    @Test
    fun `many quick previews leave one player and one restore`() = test {
        musicPlaying = true
        repeat(25) { preview.start(song("s$it")); if (it % 4 == 0) delay(7) }
        playing("s24")
        assertEquals(1, decks.count { !it.released })
        until { preview.state.value == null }
        delay(60)
        assertTrue(musicPlaying)
        assertFalse(overlap)
        assertTrue(decks.all { it.released })
    }

    @Test
    fun `pausing holds only the preview`() = test {
        musicPlaying = true
        length = 300
        preview.start(song("a"))
        playing("a")
        preview.toggle()
        assertEquals(PreviewPhase.Paused, preview.state.value?.phase)
        val at = preview.playedMs()
        delay(400)
        assertEquals(at, preview.playedMs())
        assertFalse(musicPlaying)
        preview.toggle()
        assertEquals(PreviewPhase.Playing, preview.state.value?.phase)
        until { woken == 1 }
    }

    @Test
    fun `a newer play command ends the preview and is not fought`() = test {
        musicPlaying = true
        length = 5_000
        preview.start(song("a"))
        playing("a")
        assertTrue(preview.giveWay())
        musicPlaying = true
        delay(80)
        assertEquals(0, woken)
        assertTrue(decks.single().released)
        assertNull(preview.state.value)
        assertFalse(preview.giveWay())
    }

    @Test
    fun `unplugging headphones stops everything and resumes nothing`() = test {
        musicPlaying = true
        length = 5_000
        preview.start(song("a"))
        playing("a")
        decks.single().unplug()
        delay(80)
        assertFalse(musicPlaying)
        assertEquals(0, woken)
        assertTrue(decks.single().released)
    }

    @Test
    fun `a call keeps the preview from starting`() = test {
        musicPlaying = true
        focus = false
        preview.start(song("a"))
        until { preview.state.value?.problem == PreviewProblem.InCall }
        assertTrue(musicPlaying)
        assertTrue(decks.single().released)
    }

    @Test
    fun `a sleep timer that ran out is respected`() = test {
        musicPlaying = true
        length = 5_000
        preview.start(song("a"))
        playing("a")
        mayResume = false
        until { preview.state.value == null }
        delay(40)
        assertEquals(0, woken)
        assertFalse(musicPlaying)
        assertTrue(decks.single().released)
        assertEquals(1, silenced)
    }

    @Test
    fun `losing the stream half way restores the music`() = test {
        musicPlaying = true
        length = 5_000
        preview.start(song("a"))
        playing("a")
        decks.single().failed = true
        until { woken == 1 }
        assertEquals(PreviewPhase.Failed, preview.state.value?.phase)
        assertTrue(musicPlaying)
    }

    @Test
    fun `a very short song plays from its start and ends with it`() = test {
        length = 20_000
        build = { it.total = 180 }
        preview.start(song("a", seconds = 1))
        playing("a")
        assertEquals(0, decks.single().startedAt)
        until { preview.state.value == null }
    }

    @Test
    fun `an unknown length is settled once the song opens`() = test {
        length = 200
        build = { it.total = 200_000 }
        preview.start(song("a", seconds = -1))
        playing("a")
        assertEquals(60_000, decks.single().startedAt)
        until { preview.state.value == null }
    }

    @Test
    fun `the starting point stays inside the song`() {
        assertEquals(0, previewStart(0, 20_000, null))
        assertEquals(0, previewStart(-1_000, 20_000, 5_000))
        assertEquals(0, previewStart(30_000, 20_000, 10_000))
        assertEquals(60_000, previewStart(200_000, 20_000, null))
        assertEquals(90_000, previewStart(3_600_000, 20_000, null))
        assertEquals(72_000, previewStart(200_000, 20_000, 72_000))
        assertEquals(179_000, previewStart(200_000, 20_000, 195_000))
        assertEquals(60_000, previewStart(200_000, 20_000, 400_000))
        assertEquals(15_000, previewStart(46_000, 30_000, 40_000))
    }
}
