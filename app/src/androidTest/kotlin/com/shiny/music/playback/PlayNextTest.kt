package com.shiny.music.playback

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.net.Uri
import android.os.IBinder
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.shiny.music.extensions.metadata
import com.shiny.music.extensions.toMediaItem
import com.shiny.music.models.MediaMetadata
import com.shiny.music.playback.queues.ListQueue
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
class PlayNextTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val file = File(context.cacheDir, "play-next-test.wav")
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
    fun connect() = runBlocking {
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

    private fun song(at: Int) = MediaMetadata("${Uri.fromFile(file)}?$at", "Song $at", emptyList(), 60).toMediaItem()
    private fun queue() = List(player.mediaItemCount) { player.getMediaItemAt(it).metadata?.title }

    @Test
    fun playNextBeforePlayIsPressedKeepsTheQueue() = runBlocking {
        onMain { service.playQueue(ListQueue(title = "Restored", items = listOf(song(1), song(2), song(3)), startIndex = 1), playWhenReady = false, prepare = false) }
        until("the queue is there") { player.mediaItemCount == 3 }
        onMain { service.playNext(listOf(song(4))) }
        delay(800)
        onMain {
            assertEquals(listOf("Song 1", "Song 2", "Song 4", "Song 3"), queue())
            assertEquals(1, player.currentMediaItemIndex)
            assertFalse(player.playWhenReady)
        }
    }

    @Test
    fun playNextWithNothingQueuedStartsTheSong() = runBlocking {
        onMain { player.clearMediaItems(); service.playNext(listOf(song(4))) }
        until("the song was started") { player.playWhenReady && queue() == listOf("Song 4") }
    }
}
