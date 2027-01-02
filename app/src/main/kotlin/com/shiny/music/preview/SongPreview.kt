package com.shiny.music.preview

import com.shiny.music.models.MediaMetadata
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

const val DEFAULT_PREVIEW_SECONDS = 20
val PREVIEW_SECONDS = listOf(10, 15, 20, 30)

private const val SHORTEST_TO_SKIP_INTO_MS = 45_000L
private const val LATEST_START_MS = 90_000L
private const val TICK_MS = 40L
private const val FADE_STEP_MS = 15L
private const val FADE_IN_MS = 150L
private const val FADE_OUT_MS = 120L
private const val PROBLEM_SHOWN_MS = 4_000L

enum class PreviewPhase { Preparing, Playing, Paused, Failed }

enum class PreviewProblem { Offline, Unavailable, InCall }

data class PreviewState(
    val songId: String,
    val phase: PreviewPhase,
    val lengthMs: Long,
    val problem: PreviewProblem? = null,
)

fun previewStart(durationMs: Long, lengthMs: Long, best: Long?): Long {
    if (durationMs < SHORTEST_TO_SKIP_INTO_MS) return 0L
    val wanted = best?.takeIf { it in 0 until durationMs } ?: (durationMs * 3 / 10).coerceAtMost(LATEST_START_MS)
    return wanted.coerceAtMost((durationMs - lengthMs - 1_000L).coerceAtLeast(0L))
}

interface PreviewDeck {
    val positionMs: Long
    val durationMs: Long
    val seekable: Boolean
    val ended: Boolean
    val failed: Boolean
    var volume: Float
    suspend fun prepare(startMs: Long): Boolean
    fun seekTo(positionMs: Long)
    fun play()
    fun pause()
    fun release()
}

interface PreviewHost {
    val musicPlaying: Boolean
    fun musicMayResume(): Boolean
    fun volume(): Float
    suspend fun problem(song: MediaMetadata): PreviewProblem?
    suspend fun bestPart(song: MediaMetadata): Long?
    suspend fun lengthMs(): Long
    fun open(song: MediaMetadata, onUnplugged: () -> Unit): PreviewDeck
    fun claimAudio(): Boolean
    suspend fun quietMusic()
    suspend fun wakeMusic()
    fun releaseAudio()
}

class SongPreview(
    private val scope: CoroutineScope,
    private val host: PreviewHost,
    private val report: (Throwable) -> Unit = {},
) {
    private class Hold(val playing: Boolean)

    private var job: Job? = null
    private var closing: Job? = null
    private var deck: PreviewDeck? = null
    private var hold: Hold? = null
    private var startedAt = 0L

    private val _state = MutableStateFlow<PreviewState?>(null)
    val state = _state.asStateFlow()

    val holdsMusic: Boolean get() = hold != null
    val keepsMusicWaiting: Boolean get() = hold?.playing == true

    fun playedMs(): Long = deck?.let { (it.positionMs - startedAt).coerceAtLeast(0L) } ?: 0L

    fun start(song: MediaMetadata) {
        val before = listOfNotNull(job, closing)
        closing = null
        _state.value = PreviewState(song.id, PreviewPhase.Preparing, 0L)
        job = scope.launch {
            before.forEach { it.cancelAndJoin() }
            deck?.let(::drop)
            preview(song)
        }
    }

    fun toggle() {
        val current = _state.value ?: return
        val open = deck ?: return
        when (current.phase) {
            PreviewPhase.Playing -> {
                open.pause()
                _state.value = current.copy(phase = PreviewPhase.Paused)
            }
            PreviewPhase.Paused -> if (host.claimAudio()) {
                open.play()
                _state.value = current.copy(phase = PreviewPhase.Playing)
            }
            else -> Unit
        }
    }

    fun stop(songId: String? = null) {
        val current = _state.value
        if (songId != null && current?.songId != songId) return
        if (job == null && hold == null) {
            _state.value = null
            return
        }
        if (closing?.isActive == true) return
        val running = job
        job = null
        _state.value = null
        closing = scope.launch {
            deck?.takeIf { current?.phase == PreviewPhase.Playing }?.let { fade(it, from = it.volume, to = 0f, FADE_OUT_MS) }
            running?.cancelAndJoin()
            deck?.let(::drop)
            restore()
        }
    }

    fun giveWay(): Boolean {
        val wasPlaying = hold?.playing == true
        hold = null
        job?.cancel()
        job = null
        closing?.cancel()
        closing = null
        deck?.let(::drop)
        _state.value = null
        return wasPlaying
    }

    private suspend fun preview(song: MediaMetadata) {
        try {
            host.problem(song)?.let { return fail(song, it) }
            val length = host.lengthMs()
            val open = host.open(song, onUnplugged = { giveWay() })
            deck = open
            val best = host.bestPart(song)
            val known = song.duration * 1_000L
            val start = previewStart(known, length, best)
            if (!open.prepare(start)) return fail(song, PreviewProblem.Unavailable)
            startedAt = start
            if (known <= 0L && open.seekable) {
                startedAt = previewStart(open.durationMs, length, best)
                if (startedAt > 0L) open.seekTo(startedAt)
            }
            val total = open.durationMs.takeIf { it > 0L }?.let { minOf(length, (it - startedAt).coerceAtLeast(1_000L)) } ?: length
            if (!host.claimAudio()) return fail(song, PreviewProblem.InCall)
            if (hold == null) hold = Hold(host.musicPlaying)
            host.quietMusic()
            open.volume = 0f
            open.play()
            _state.value = PreviewState(song.id, PreviewPhase.Playing, total)
            fade(open, 0f, host.volume(), FADE_IN_MS)
            while (!open.ended && playedMs() < total - FADE_OUT_MS) {
                if (open.failed) return fail(song, PreviewProblem.Unavailable)
                if (hold?.playing == true && !host.musicMayResume()) return finish()
                if (_state.value?.phase == PreviewPhase.Playing) open.volume = host.volume()
                delay(TICK_MS)
            }
            fade(open, open.volume, 0f, FADE_OUT_MS)
            finish()
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            report(error)
            fail(song, PreviewProblem.Unavailable)
        }
    }

    private suspend fun finish() {
        deck?.let(::drop)
        _state.value = null
        restore()
        job = null
    }

    private suspend fun fail(song: MediaMetadata, problem: PreviewProblem) {
        deck?.let(::drop)
        _state.value = PreviewState(song.id, PreviewPhase.Failed, 0L, problem)
        restore()
        delay(PROBLEM_SHOWN_MS)
        _state.value = null
        job = null
    }

    private suspend fun restore() {
        val held = hold ?: return
        hold = null
        if (held.playing && host.musicMayResume()) {
            withContext(NonCancellable) { host.wakeMusic() }
        } else {
            host.releaseAudio()
        }
    }

    private suspend fun fade(open: PreviewDeck, from: Float, to: Float, ms: Long) {
        val steps = (ms / FADE_STEP_MS).toInt().coerceAtLeast(1)
        for (step in 1..steps) {
            if (deck !== open) return
            open.volume = from + (to - from) * step / steps
            delay(FADE_STEP_MS)
        }
    }

    private fun drop(open: PreviewDeck) {
        if (deck === open) deck = null
        runCatching { open.volume = 0f }
        runCatching { open.release() }.onFailure(report)
    }
}
