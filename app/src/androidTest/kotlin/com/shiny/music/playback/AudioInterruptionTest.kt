package com.shiny.music.playback

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.Uri
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.shiny.music.extensions.toMediaItem
import com.shiny.music.models.MediaMetadata
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin

@RunWith(AndroidJUnit4::class)
class AudioInterruptionTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val audio = context.getSystemService(AudioManager::class.java)
    private val file = File(context.cacheDir, "interruption-test.wav")
    private val connected = CompletableDeferred<MusicService>()
    private lateinit var service: MusicService
    private var bound = false
    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, binder: IBinder) {
            connected.complete((binder as MusicService.MusicBinder).service)
        }
        override fun onServiceDisconnected(name: ComponentName) = Unit
    }
    private val player get() = service.player

    @Before
    fun play() = runBlocking {
        assumeTrue(InstrumentationRegistry.getArguments().getString("isolatedQueue") == "true")
        val rate = 8_000
        val samples = rate * 60
        val bytes = ByteBuffer.allocate(44 + samples * 2).order(ByteOrder.LITTLE_ENDIAN)
        bytes.put("RIFF".toByteArray()).putInt(samples * 2 + 36).put("WAVEfmt ".toByteArray())
            .putInt(16).putShort(1).putShort(1).putInt(rate).putInt(rate * 2).putShort(2).putShort(16)
            .put("data".toByteArray()).putInt(samples * 2)
        repeat(samples) { bytes.putShort((3000 * sin(2 * PI * 220 * it / rate)).toInt().toShort()) }
        file.writeBytes(bytes.array())
        bound = context.bindService(Intent(context, MusicService::class.java), connection, Context.BIND_AUTO_CREATE)
        assertTrue(bound)
        service = withTimeout(30_000) { connected.await().also { it.isPlayerReady.first { ready -> ready } } }
        delay(1_000)
        onMain {
            player.setMediaItems(listOf(MediaMetadata(Uri.fromFile(file).toString(), "Interruption test", emptyList(), 60).toMediaItem()))
            player.prepare()
            player.play()
        }
        until("music plays") { player.isPlaying }
    }

    @After
    fun stop() = runBlocking {
        if (!bound) return@runBlocking
        onMain {
            player.pause()
            player.stop()
            player.clearMediaItems()
        }
        context.unbindService(connection)
        file.delete()
        Unit
    }

    private suspend fun <T> onMain(block: suspend () -> T): T = withContext(Dispatchers.Main) { block() }

    private suspend fun until(what: String, check: () -> Boolean) {
        val end = SystemClock.elapsedRealtime() + 6_000
        while (!onMain { check() }) {
            assertTrue("Timed out waiting for: $what", SystemClock.elapsedRealtime() < end)
            delay(20)
        }
    }

    private fun takeFocus(gain: Int): AudioFocusRequest {
        val request = AudioFocusRequest.Builder(gain)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE).build())
            .setOnAudioFocusChangeListener({}, Handler(Looper.getMainLooper()))
            .build()
        assertEquals(AudioManager.AUDIOFOCUS_REQUEST_GRANTED, audio.requestAudioFocus(request))
        return request
    }

    private suspend fun staysPaused() {
        delay(1_500)
        assertFalse(onMain { player.playWhenReady })
    }

    @Test
    fun musicComesBackAfterAnInterruption() = runBlocking {
        val call = takeFocus(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        until("music pauses") { !player.playWhenReady }
        val position = onMain { player.currentPosition }
        delay(500)
        audio.abandonAudioFocusRequest(call)
        until("music resumes") { player.isPlaying }
        assertTrue(onMain { player.currentPosition } >= position)
    }

    @Test
    fun musicComesBackAfterTwoInterruptionsInARow() = runBlocking {
        val first = takeFocus(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        until("music pauses") { !player.playWhenReady }
        audio.abandonAudioFocusRequest(first)
        delay(100)
        val second = takeFocus(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        delay(600)
        assertFalse(onMain { player.playWhenReady })
        audio.abandonAudioFocusRequest(second)
        until("music resumes") { player.isPlaying }
    }

    @Test
    fun musicPausedByHandStaysPaused() = runBlocking {
        onMain { player.pause() }
        val call = takeFocus(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        delay(300)
        audio.abandonAudioFocusRequest(call)
        staysPaused()
    }

    @Test
    fun aPauseAfterAnInterruptionStillSticks() = runBlocking {
        val first = takeFocus(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        until("music pauses") { !player.playWhenReady }
        audio.abandonAudioFocusRequest(first)
        until("music resumes") { player.isPlaying }
        onMain { player.pause() }
        val second = takeFocus(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        delay(300)
        audio.abandonAudioFocusRequest(second)
        staysPaused()
    }

    @Test
    fun anotherMusicAppTakingOverKeepsItPaused() = runBlocking {
        val other = takeFocus(AudioManager.AUDIOFOCUS_GAIN)
        until("music pauses") { !player.playWhenReady }
        audio.abandonAudioFocusRequest(other)
        staysPaused()
    }

    @Test
    fun aSleepTimerThatEndsDuringTheInterruptionWins() = runBlocking {
        val call = takeFocus(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        until("music pauses") { !player.playWhenReady }
        onMain { service.sleepTimer.start(0) }
        until("the timer ends") { !service.sleepTimer.isActive }
        audio.abandonAudioFocusRequest(call)
        staysPaused()
    }
}
