package com.shiny.music.ui.liquid.recap

import android.content.Context
import android.media.AudioFocusRequest
import android.media.AudioManager
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MediaSource
import com.shiny.music.db.entities.Song
import com.shiny.music.extensions.toMediaItem
import com.shiny.music.playback.MusicService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.pow

@OptIn(UnstableApi::class)
internal class RecapSound(private val context: Context, private val service: MusicService, private val scope: CoroutineScope) {
    private class Deck(val player: ExoPlayer) {
        var id: String? = null
        var level = 1f
        var job: Job? = null
    }

    private val sources: MediaSource.Factory = service.snippetSources()
    private val decks = List(2) { Deck(build()) }
    private var live = 0
    private var wanted: String? = null
    private var held = false
    private var lostFocus = false
    private var turn: Job? = null

    var muted = false
        set(value) {
            if (field == value) return
            field = value
            val deck = decks[live]
            if (deck.id != null && deck.id == wanted) ramp(deck, if (value) 0f else deck.level, 220)
        }

    private val manager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(
            android.media.AudioAttributes.Builder()
                .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC)
                .build(),
        )
        .setOnAudioFocusChangeListener { change ->
            lostFocus = change != AudioManager.AUDIOFOCUS_GAIN
            settle()
        }
        .build()

    private var focused = manager.requestAudioFocus(focus) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED

    private fun build() = ExoPlayer.Builder(context).setMediaSourceFactory(sources).build().apply {
        setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), false)
        setHandleAudioBecomingNoisy(true)
        repeatMode = Player.REPEAT_MODE_ONE
        volume = 0f
    }

    fun play(song: Song?, next: Song?) {
        if (wanted == song?.id && song != null) return
        wanted = song?.id
        turn?.cancel()
        turn = scope.launch {
            val old = decks[live]
            if (old.id != null) ramp(old, 0f, 420) { if (old !== decks[live] || wanted != old.id) old.player.pause() }
            if (song != null) {
                val deck = decks[1 - live]
                live = 1 - live
                if (deck.id != song.id) load(deck, song)
                settle()
                var waited = 0
                while (deck.player.playbackState != Player.STATE_READY && waited < 12_000) {
                    delay(50)
                    waited += 50
                }
                if (deck.player.playbackState == Player.STATE_READY) ramp(deck, if (muted) 0f else deck.level, 900)
            }
            delay(600)
            if (next != null && next.id != song?.id) load(decks[1 - live], next)
        }
    }

    fun hold(value: Boolean) {
        held = value
        settle()
    }

    private fun settle() {
        val quiet = held || lostFocus || !focused
        decks.forEachIndexed { i, deck ->
            if (quiet) deck.player.playWhenReady = false
            else if (i == live && deck.id != null && deck.id == wanted) deck.player.playWhenReady = true
        }
    }

    private suspend fun load(deck: Deck, song: Song) {
        deck.job?.cancel()
        deck.player.pause()
        deck.player.volume = 0f
        deck.id = null
        val start = service.snippetStart(song)
        if (start == null) {
            deck.player.clearMediaItems()
            return
        }
        deck.id = song.id
        deck.level = song.format?.loudnessDb?.takeIf { it > 0 }?.let { 10.0.pow(-it / 20.0).toFloat() } ?: 1f
        deck.player.setMediaItem(song.toMediaItem(), start)
        deck.player.prepare()
    }

    private fun ramp(deck: Deck, to: Float, ms: Long, then: () -> Unit = {}) {
        deck.job?.cancel()
        deck.job = scope.launch {
            val from = deck.player.volume
            val steps = (ms / 20).toInt().coerceAtLeast(1)
            for (i in 1..steps) {
                deck.player.volume = from + (to - from) * i / steps
                delay(20)
            }
            then()
        }
    }

    fun release() {
        turn?.cancel()
        decks.forEach {
            it.job?.cancel()
            it.player.release()
        }
        manager.abandonAudioFocusRequest(focus)
    }
}
