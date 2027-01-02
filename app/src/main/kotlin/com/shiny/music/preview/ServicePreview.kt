package com.shiny.music.preview

import android.media.audiofx.LoudnessEnhancer
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import com.shiny.music.constants.AudioNormalizationKey
import com.shiny.music.constants.PreviewSecondsKey
import com.shiny.music.extensions.toMediaItem
import com.shiny.music.models.MediaMetadata
import com.shiny.music.playback.MusicService
import com.shiny.music.utils.dataStore
import com.shiny.music.utils.get
import com.shiny.music.utils.reportException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

class ServicePreview(private val service: MusicService) : PreviewHost, Player.Listener {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var watched: Player? = null
    private var sleepAt = -1L

    val control = SongPreview(scope, this, report = ::reportException)

    override val musicPlaying get() = service.player.playWhenReady && service.player.playbackState != Player.STATE_ENDED

    override fun musicMayResume(): Boolean {
        val due = sleepAt
        return due <= 0L || service.sleepTimer.triggerTime > 0L || System.currentTimeMillis() < due
    }

    override fun volume() = service.musicVolume() * if (service.audioDucked) 0.2f else 1f

    override suspend fun problem(song: MediaMetadata): PreviewProblem? = when {
        service.isPhoneCallActive() -> PreviewProblem.InCall
        !service.connectivityObserver.isCurrentlyConnected() && !service.isStoredHere(song.id) -> PreviewProblem.Offline
        else -> null
    }

    override suspend fun bestPart(song: MediaMetadata): Long? = service.previewHighlight(song)

    override suspend fun lengthMs(): Long = withContext(Dispatchers.IO) {
        service.dataStore.get(PreviewSecondsKey, DEFAULT_PREVIEW_SECONDS).coerceIn(PREVIEW_SECONDS.first(), PREVIEW_SECONDS.last()) * 1_000L
    }

    override fun open(song: MediaMetadata, onUnplugged: () -> Unit): PreviewDeck = Deck(song) {
        val held = control.holdsMusic
        watch(null)
        onUnplugged()
        if (held) settle()
        service.releaseFocusIfSilent()
    }

    override fun claimAudio() = service.ensureAudioFocusForPlayback()

    override suspend fun quietMusic() {
        if (service.musicHushed) return
        val player = service.player
        watch(player)
        if (!musicPlaying) return
        sleepAt = service.sleepTimer.triggerTime
        val room = service.together.state.value.active
        if (!service.isCrossfading.value) ramp(player, service.musicVolume(), 0f)
        if (room) {
            service.musicHushed = true
            return
        }
        if (!musicPlaying) return
        player.pause()
        if (!service.isCrossfading.value) player.volume = service.musicVolume()
    }

    override suspend fun wakeMusic() {
        val player = service.player
        watch(null)
        if (service.musicHushed) {
            service.musicHushed = false
            ramp(player, 0f, service.musicVolume())
            return
        }
        if (service.isPhoneCallActive()) return service.holdPlaybackForCall()
        if (!service.ensureAudioFocusForPlayback()) return
        try {
            if (!service.isCrossfading.value) player.volume = 0f
            service.resumePlayback()
            withTimeoutOrNull(1_500L) { while (player.playWhenReady && !player.isPlaying) delay(16) }
            if (!service.isCrossfading.value) ramp(player, 0f, service.musicVolume())
        } finally {
            if (!service.isCrossfading.value) player.volume = service.musicVolume()
        }
    }

    override fun releaseAudio() {
        watch(null)
        service.releaseFocusIfSilent()
    }

    fun giveWay(): Boolean {
        val held = control.holdsMusic
        watch(null)
        val playing = control.giveWay()
        if (!held) return false
        val room = service.musicHushed
        settle()
        return playing && !room
    }

    private fun settle() {
        service.musicHushed = false
        if (!service.isCrossfading.value) service.player.volume = service.musicVolume()
    }

    fun commanded(command: Int) {
        if (!control.holdsMusic) return
        when (command) {
            Player.COMMAND_PLAY_PAUSE, Player.COMMAND_STOP -> giveWay()
            Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
            Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
            -> control.stop()
        }
    }

    fun release() {
        giveWay()
        scope.cancel()
    }

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        if (playWhenReady) giveWay()
    }

    private fun watch(player: Player?) {
        watched?.removeListener(this)
        watched = player
        player?.addListener(this)
    }

    private suspend fun ramp(player: Player, from: Float, to: Float) {
        for (step in 1..RAMP_STEPS) {
            player.volume = from + (to - from) * step / RAMP_STEPS
            delay(RAMP_STEP_MS)
        }
    }

    private inner class Deck(private val song: MediaMetadata, private val onUnplugged: () -> Unit) : PreviewDeck, Player.Listener {
        private val ready = CompletableDeferred<Boolean>()
        private var loudness: LoudnessEnhancer? = null
        private var released = false
        private val player: ExoPlayer = service.openPreviewPlayer(
            DefaultLoadControl.Builder().setBufferDurationsMs(12_000, 20_000, 400, 1_000).setPrioritizeTimeOverSizeThresholds(true).build(),
        ).also { it.addListener(this) }

        override val positionMs get() = player.currentPosition
        override val durationMs get() = player.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L
        override val seekable get() = player.isCurrentMediaItemSeekable
        override val ended get() = player.playbackState == Player.STATE_ENDED
        override val failed get() = player.playerError != null
        override var volume: Float
            get() = player.volume
            set(value) { player.volume = value.coerceIn(0f, 1f) }

        override suspend fun prepare(startMs: Long): Boolean {
            player.volume = 0f
            player.setMediaSource(service.snippetSources().createMediaSource(song.toMediaItem()), startMs)
            player.playWhenReady = false
            player.prepare()
            if (withTimeoutOrNull(PREPARE_MS) { ready.await() } != true) return false
            level()
            return !released
        }

        private suspend fun level() {
            val gain = withContext(Dispatchers.IO) {
                if (!service.dataStore.get(AudioNormalizationKey, true)) return@withContext null
                service.database.format(song.id).first()?.let { it.loudnessDb ?: it.perceptualLoudnessDb }
            } ?: return
            if (released) return
            loudness = runCatching {
                LoudnessEnhancer(player.audioSessionId).apply {
                    setTargetGain((-gain.toFloat() * 100).toInt().coerceIn(-1500, 300))
                    enabled = true
                }
            }.getOrNull()
        }

        override fun seekTo(positionMs: Long) = player.seekTo(positionMs)
        override fun play() = player.play()
        override fun pause() = player.pause()

        override fun release() {
            if (released) return
            released = true
            ready.complete(false)
            player.removeListener(this)
            runCatching { loudness?.release() }
            loudness = null
            service.closePreviewPlayer(player)
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_READY) ready.complete(true)
        }

        override fun onPlayerError(error: PlaybackException) {
            ready.complete(false)
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY) scope.launch { onUnplugged() }
        }
    }

    private companion object {
        const val PREPARE_MS = 12_000L
        const val RAMP_STEPS = 9
        const val RAMP_STEP_MS = 16L
    }
}
