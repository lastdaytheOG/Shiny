package com.shiny.music.playback.lossless

import android.content.Context
import android.media.AudioFormat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.datasource.AssetDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HighResOutputTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val tests = InstrumentationRegistry.getInstrumentation().context
    @Volatile private var processing = false
    private val encodings = java.util.concurrent.CopyOnWriteArrayList<Int>()
    private lateinit var output: HighResAudioSink

    private fun factory() = object : DefaultRenderersFactory(context) {
        private fun sink() = DefaultAudioSink.Builder(this@HighResOutputTest.context).setAudioTrackProvider { config, attributes, session ->
            encodings += config.encoding
            DefaultAudioSink.AudioTrackProvider.DEFAULT.getAudioTrack(config, attributes, session)
        }

        override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean): AudioSink =
            HighResAudioSink(sink().build(), sink().setEnableFloatOutput(true).setEnableAudioTrackPlaybackParams(true).build()) { processing }
                .also { output = it }

        override fun buildAudioRenderers(
            context: Context, extensionRendererMode: Int, mediaCodecSelector: MediaCodecSelector, enableDecoderFallback: Boolean,
            audioSink: AudioSink, eventHandler: android.os.Handler, eventListener: AudioRendererEventListener, out: ArrayList<Renderer>,
        ) {
            out += HighResAudioRenderer(context, codecAdapterFactory, mediaCodecSelector, enableDecoderFallback, eventHandler,
                eventListener, audioSink as HighResAudioSink)
        }
    }

    private fun play(vararg assets: String, block: suspend (ExoPlayer) -> Unit) = runBlocking {
        withContext(Dispatchers.Main) {
            val player = ExoPlayer.Builder(context, factory())
                .setMediaSourceFactory(DefaultMediaSourceFactory(DataSource.Factory { AssetDataSource(tests) })).build()
            try {
                player.setMediaItems(assets.map { MediaItem.fromUri("asset:///$it") })
                player.prepare()
                player.play()
                block(player)
                assertNull(player.playerError)
            } finally {
                player.release()
            }
        }
    }

    private suspend fun ExoPlayer.reach(index: Int, ms: Long) = withTimeout(20_000) {
        while (playerError == null && (currentMediaItemIndex < index || currentPosition < ms)) delay(20)
        playerError?.let { throw it }
    }

    @Test fun switchesBitDepthBetweenSongsAndPlaysToTheEnd() = play("seek-test.flac", "hires-test.flac", "seek-test.flac") { player ->
        player.reach(0, 300)
        assertEquals(listOf(AudioFormat.ENCODING_PCM_16BIT), encodings.toList())
        player.seekTo(0, 4_000)
        player.reach(1, 500)
        assertEquals(AudioFormat.ENCODING_PCM_FLOAT, encodings.last())
        player.seekTo(1, 5_000)
        player.reach(2, 500)
        assertEquals(AudioFormat.ENCODING_PCM_16BIT, encodings.last())
        player.seekTo(2, 4_000)
        withTimeout(10_000) { while (player.playbackState != Player.STATE_ENDED) delay(20) }
    }

    @Test fun effectsMoveHighResSongToTheProcessingOutputAndBack() = play("hires-test.flac") { player ->
        player.reach(0, 300)
        assertEquals(AudioFormat.ENCODING_PCM_FLOAT, encodings.last())
        assertFalse(output.outdated)
        processing = true
        assertTrue(output.outdated)
        player.seekTo(player.currentPosition)
        player.reach(0, 1_500)
        assertEquals(AudioFormat.ENCODING_PCM_16BIT, encodings.last())
        processing = false
        player.seekTo(player.currentPosition)
        player.reach(0, 2_800)
        assertEquals(AudioFormat.ENCODING_PCM_FLOAT, encodings.last())
    }

    @Test fun speedNudgeWorksInHighRes() = play("hires-test.flac") { player ->
        player.reach(0, 200)
        val from = player.currentPosition
        val start = System.nanoTime()
        player.setPlaybackSpeed(1.5f)
        delay(2_000)
        val rate = (player.currentPosition - from) * 1_000_000f / (System.nanoTime() - start)
        assertTrue("rate $rate", rate > 1.3f)
        assertEquals(AudioFormat.ENCODING_PCM_FLOAT, encodings.last())
    }
}
