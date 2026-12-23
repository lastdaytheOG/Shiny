package com.shiny.music.playback

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.net.Uri
import android.os.IBinder
import androidx.datastore.preferences.core.edit
import androidx.media3.common.Player
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.shiny.music.constants.CrossfadeDurationKey
import com.shiny.music.constants.CrossfadeEnabledKey
import com.shiny.music.constants.CrossfadeTransitionMode
import com.shiny.music.constants.CrossfadeTransitionModeKey
import com.shiny.music.constants.RepeatModeKey
import com.shiny.music.extensions.toMediaItem
import com.shiny.music.models.MediaMetadata
import com.shiny.music.utils.dataStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin

@RunWith(AndroidJUnit4::class)
class RepeatOneQueueTest {
    @Test fun repeatAcrossCrossfades() = checkQueue(true)
    @Test fun repeatWithoutCrossfade() = checkQueue(false)

    private fun checkQueue(blend: Boolean) = runBlocking {
        assumeTrue(InstrumentationRegistry.getArguments().getString("isolatedQueue") == "true")
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val ready = CompletableDeferred<MusicService>()
        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName, binder: IBinder) {
                ready.complete((binder as MusicService.MusicBinder).service)
            }
            override fun onServiceDisconnected(name: ComponentName) = Unit
        }
        val files = (1..3).map { File(context.cacheDir, "repeat-test-$it.wav") }
        val items = files.mapIndexed { index, file ->
            val samples = 44100 * 6
            val bytes = ByteBuffer.allocate(44 + samples * 2).order(ByteOrder.LITTLE_ENDIAN)
            bytes.put("RIFF".toByteArray()).putInt(samples * 2 + 36).put("WAVEfmt ".toByteArray())
                .putInt(16).putShort(1).putShort(1).putInt(44100).putInt(88200).putShort(2).putShort(16)
                .put("data".toByteArray()).putInt(samples * 2)
            repeat(samples) { bytes.putShort((4000 * sin(2 * PI * (220 + 40 * index) * it / 44100)).toInt().toShort()) }
            file.writeBytes(bytes.array())
            MediaMetadata(Uri.fromFile(file).toString(), "Repeat test $index", emptyList(), 6).toMediaItem()
        }
        context.dataStore.edit {
            it[CrossfadeEnabledKey] = blend
            it[CrossfadeTransitionModeKey] = if (blend) CrossfadeTransitionMode.Manual.name else CrossfadeTransitionMode.Off.name
            it[CrossfadeDurationKey] = 2f
            it[RepeatModeKey] = Player.REPEAT_MODE_OFF
        }
        assertTrue(context.bindService(Intent(context, MusicService::class.java), connection, Context.BIND_AUTO_CREATE))
        try {
            val service = withTimeout(30000) { ready.await().also { it.isPlayerReady.first { value -> value } } }
            withContext(Dispatchers.Main) {
                delay(1000)
                val initial = service.player
                try {
                    initial.shuffleModeEnabled = false
                    initial.setMediaItems(items, 1, 0L)
                    initial.prepare()
                    initial.play()
                    withTimeout(15000) { while (!initial.isPlaying) delay(100) }
                    delay(500)
                    initial.repeatMode = Player.REPEAT_MODE_ONE
                    var last = initial
                    var position = initial.currentPosition
                    var loops = 0
                    var swaps = 0
                    withTimeout(45000) {
                        while (loops < 4) {
                            delay(100)
                            val active = service.player
                            assertEquals(1, active.currentMediaItemIndex)
                            assertEquals(items[1].mediaId, active.currentMediaItem?.mediaId)
                            assertEquals(Player.REPEAT_MODE_ONE, active.repeatMode)
                            assertEquals(3, active.mediaItemCount)
                            if (active !== last) swaps++
                            if (active.currentPosition + 1500 < position) loops++
                            last = active
                            position = active.currentPosition
                        }
                    }
                    assertEquals(if (blend) 4 else 0, swaps)
                    delay(2500)
                    assertEquals(Player.REPEAT_MODE_ONE, context.dataStore.data.first()[RepeatModeKey])
                    service.player.repeatMode = Player.REPEAT_MODE_OFF
                    withTimeout(15000) { while (service.player.currentMediaItemIndex == 1) delay(100) }
                    assertEquals(2, service.player.currentMediaItemIndex)
                } finally {
                    service.player.stop()
                    service.player.clearMediaItems()
                }
            }
        } finally {
            context.unbindService(connection)
            files.forEach { it.delete() }
        }
    }
}
