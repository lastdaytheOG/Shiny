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
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.shiny.music.constants.AutoLoadMoreKey
import com.shiny.music.extensions.toMediaItem
import com.shiny.music.models.MediaMetadata
import com.shiny.music.playback.queues.ListQueue
import com.shiny.music.preview.PreviewPhase
import com.shiny.music.utils.dataStore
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import androidx.datastore.preferences.core.edit
import com.shiny.music.constants.HideExplicitKey
import com.shiny.music.playback.queues.Queue
import com.shiny.music.sessions.ListeningSessions
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

@RunWith(AndroidJUnit4::class)
class SessionsAndPreviewTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val files = (1..4).map { File(context.cacheDir, "session-test-$it.wav") }
    private lateinit var songs: List<MediaMetadata>
    private lateinit var service: MusicService
    private var bound = false
    private var autoplay = true
    private val connected = CompletableDeferred<MusicService>()
    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, binder: IBinder) {
            connected.complete((binder as MusicService.MusicBinder).service)
        }
        override fun onServiceDisconnected(name: ComponentName) = Unit
    }

    @Before
    fun connect() = runBlocking {
        assumeTrue(InstrumentationRegistry.getArguments().getString("isolatedQueue") == "true")
        songs = files.mapIndexed { index, file ->
            val seconds = 70
            val rate = 8_000
            val samples = rate * seconds
            val bytes = ByteBuffer.allocate(44 + samples * 2).order(ByteOrder.LITTLE_ENDIAN)
            bytes.put("RIFF".toByteArray()).putInt(samples * 2 + 36).put("WAVEfmt ".toByteArray())
                .putInt(16).putShort(1).putShort(1).putInt(rate).putInt(rate * 2).putShort(2).putShort(16)
                .put("data".toByteArray()).putInt(samples * 2)
            repeat(samples) { bytes.putShort((3000 * sin(2 * PI * (220 + 60 * index) * it / rate)).toInt().toShort()) }
            file.writeBytes(bytes.array())
            MediaMetadata(Uri.fromFile(file).toString(), "Session test ${index + 1}", emptyList(), seconds)
        }
        bound = context.bindService(Intent(context, MusicService::class.java), connection, Context.BIND_AUTO_CREATE)
        assertTrue(bound)
        service = withTimeout(30_000) { connected.await().also { it.isPlayerReady.first { ready -> ready } } }
        delay(1_000)
        autoplay = context.dataStore.data.first()[AutoLoadMoreKey] ?: true
        onMain {
            service.setAutoplayEnabled(false)
            clean()
        }
    }

    @After
    fun disconnect() = runBlocking {
        if (!bound) return@runBlocking
        onMain {
            clean()
            service.setAutoplayEnabled(autoplay)
        }
        context.unbindService(connection)
        files.forEach { it.delete() }
        Unit
    }

    private suspend fun clean() {
        service.preview.giveWay()
        service.player.pause()
        service.sessions.control.forgetClosed()
        service.database.sessionDao.sessions().forEach { service.database.sessionDao.setPinned(it.id, false) }
        service.database.sessionDao.deleteSessions(service.database.sessionDao.sessions().map { it.id })
        service.database.sessionDao.deleteUnusedSongs()
        service.clearSession()
        delay(1_200)
    }

    private suspend fun <T> onMain(block: suspend () -> T): T = withContext(Dispatchers.Main) { block() }

    private suspend fun until(what: String, ms: Long = 15_000, check: () -> Boolean) {
        val end = SystemClock.elapsedRealtime() + ms
        while (!check()) {
            assertTrue("Timed out waiting for: $what", SystemClock.elapsedRealtime() < end)
            delay(20)
        }
    }

    private fun items(vararg at: Int): List<MediaItem> = at.map { songs[it].toMediaItem() }
    private val player get() = service.player
    private fun queue() = List(player.mediaItemCount) { player.getMediaItemAt(it).mediaId }
    private fun playOrder() = service.playOrderNow().toList()

    private suspend fun play(title: String, vararg at: Int, index: Int = 0, position: Long = 0) {
        service.playQueue(ListQueue(title = title, items = items(*at), startIndex = index, position = position))
        until("$title plays") { player.isPlaying && player.mediaItemCount == at.size }
    }

    @Test
    fun aSessionComesBackExactlyAsItWas() = runBlocking {
        onMain {
            val control = service.sessions.control
            play("First", 0, 1, 0, 2, 3, index = 2, position = 20_000)
            player.repeatMode = Player.REPEAT_MODE_ALL
            player.shuffleModeEnabled = true
            delay(300)
            val order = playOrder()
            val engine = player
            control.open().join()
            val first = control.active.value!!
            val sessionsBefore = service.database.sessionDao.count()

            val leftAt = player.currentPosition
            control.start(ListQueue(title = "Second", items = items(3)), "Second").join()
            until("second plays") { player.isPlaying && queue() == listOf(songs[3].id) }
            assertEquals(sessionsBefore + 1, service.database.sessionDao.count())
            val second = control.active.value!!
            assertTrue(first != second)
            player.repeatMode = Player.REPEAT_MODE_OFF
            player.shuffleModeEnabled = false
            delay(1_000)

            val started = SystemClock.elapsedRealtime()
            control.resume(first).join()
            until("first plays again") { player.isPlaying }
            println("sessions: switch to playing took ${SystemClock.elapsedRealtime() - started} ms")
            assertEquals(listOf(0, 1, 0, 2, 3).map { songs[it].id }, queue())
            assertEquals(2, player.currentMediaItemIndex)
            assertEquals(Player.REPEAT_MODE_ALL, player.repeatMode)
            assertTrue(player.shuffleModeEnabled)
            assertEquals(order, playOrder())
            assertTrue("was $leftAt now ${player.currentPosition}", abs(player.currentPosition - leftAt) < 2_500)
            assertTrue("one engine", engine === player)

            player.pause()
            control.resume(second).join()
            delay(300)
            assertEquals(listOf(songs[3].id), queue())
            assertFalse(player.playWhenReady)
            assertFalse(player.shuffleModeEnabled)
            assertEquals(Player.REPEAT_MODE_OFF, player.repeatMode)
        }
    }

    @Test
    fun aPinnedSessionSurvivesANormalPlayAndRapidSwitching() = runBlocking {
        onMain {
            val control = service.sessions.control
            play("Pinned", 0, 1, 2, index = 1, position = 15_000)
            control.open().join()
            val pinned = control.active.value!!
            control.pin(pinned, true).join()
            play("Other", 3)
            until("the pinned one is left") { control.active.value != pinned }
            delay(1_500)
            val saved = service.database.sessionDao
            assertEquals(3, saved.entries(pinned).size)
            val other = control.active.value!!
            repeat(12) { control.resume(if (it % 2 == 0) pinned else other); delay(15) }
            control.resume(pinned).join()
            until("settled") { control.active.value == pinned && queue() == listOf(0, 1, 2).map { songs[it].id } }
            delay(1_200)
            assertEquals(1, player.currentMediaItemIndex)
            assertEquals(1, saved.sessions().count { it.active })
            assertEquals(1, saved.entries(other).size)
            assertEquals(3, saved.entries(pinned).size)
        }
    }

    @Test
    fun closingAndUndoing() = runBlocking {
        onMain {
            val control = service.sessions.control
            play("Keep", 0, 1)
            control.open().join()
            val keep = control.active.value!!
            control.start(ListQueue(title = "Close me", items = items(2, 3)), "Close me").join()
            until("new session plays") { player.isPlaying && queue() == listOf(songs[2].id, songs[3].id) }
            val closing = control.active.value!!
            control.close(closing).join()
            delay(300)
            assertEquals(keep, control.active.value)
            assertEquals(listOf(songs[0].id, songs[1].id), queue())
            assertFalse("closing never starts music", player.playWhenReady)
            assertNotNull(control.closed.value)
            control.undoClose().join()
            until("undo brings it back") { player.isPlaying && queue() == listOf(songs[2].id, songs[3].id) }
            assertEquals(closing, control.active.value)
        }
    }

    @Test
    fun anInterruptionStopsThePreviewAndTheMusicComesBack() = runBlocking {
        onMain {
            play("Music", 0, 1, index = 0, position = 10_000)
            val preview = service.preview.control
            preview.start(songs[3])
            until("preview plays") { preview.state.value?.phase == PreviewPhase.Playing }
            val heldAt = player.currentPosition
            val audio = context.getSystemService(AudioManager::class.java)
            val call = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE).build())
                .setOnAudioFocusChangeListener({}, Handler(Looper.getMainLooper()))
                .build()
            assertEquals(AudioManager.AUDIOFOCUS_REQUEST_GRANTED, audio.requestAudioFocus(call))
            until("preview stops") { preview.state.value == null }
            delay(600)
            assertFalse(player.playWhenReady)
            audio.abandonAudioFocusRequest(call)
            until("music is back") { player.isPlaying }
            assertEquals(songs[0].id, player.currentMediaItem?.mediaId)
            assertTrue(player.currentPosition - heldAt in -200..2_000)
        }
    }

    @Test
    fun aPreviewLeavesPlayingMusicWhereItWas() = runBlocking {
        onMain {
            play("Music", 0, 1, 2, index = 1, position = 10_000)
            player.shuffleModeEnabled = true
            player.repeatMode = Player.REPEAT_MODE_ALL
            val order = playOrder()
            val preview = service.preview.control
            val plays = events()
            val engine = player
            val asked = SystemClock.elapsedRealtime()
            preview.start(songs[3])
            until("preview plays") { preview.state.value?.phase == PreviewPhase.Playing }
            println("preview: ready after ${SystemClock.elapsedRealtime() - asked} ms")
            assertFalse("never both at once", player.isPlaying)
            val heldAt = player.currentPosition
            assertEquals(songs[1].id, service.player.currentMediaItem?.mediaId)
            delay(1_500)
            assertTrue(preview.playedMs() in 900..2_600)
            preview.toggle()
            delay(150)
            val paused = preview.playedMs()
            assertTrue(paused in 900..2_600)
            delay(500)
            assertEquals(paused, preview.playedMs())
            assertFalse(player.isPlaying)
            preview.toggle()
            delay(300)
            preview.stop()
            until("music is back") { player.isPlaying }
            until("volume is back") { player.volume > 0.9f * service.musicVolume() }
            assertTrue("held $heldAt now ${player.currentPosition}", player.currentPosition - heldAt in -200..2_000)
            assertEquals(listOf(0, 1, 2).map { songs[it].id }, queue())
            assertEquals(1, player.currentMediaItemIndex)
            assertEquals(order, playOrder())
            assertEquals(Player.REPEAT_MODE_ALL, player.repeatMode)
            assertTrue(engine === player)
            assertNull(preview.state.value)
            assertEquals(plays, events())
        }
    }

    @Test
    fun aPreviewEndsByItselfAndPausedMusicStaysPaused() = runBlocking {
        onMain {
            play("Music", 0, 1)
            player.pause()
            delay(200)
            val at = player.currentPosition
            val preview = service.preview.control
            preview.start(songs[2])
            until("preview plays") { preview.state.value?.phase == PreviewPhase.Playing }
            until("preview ends", 32_000) { preview.state.value == null }
            delay(500)
            assertFalse(player.playWhenReady)
            assertEquals(at, player.currentPosition)
        }
    }

    @Test
    fun aPlayDuringAPreviewWins() = runBlocking {
        onMain {
            play("Music", 0, 1)
            val preview = service.preview.control
            preview.start(songs[2])
            until("preview plays") { preview.state.value?.phase == PreviewPhase.Playing }
            service.playQueue(ListQueue(title = "New", items = items(3)))
            until("the new music plays") { player.isPlaying && queue() == listOf(songs[3].id) }
            assertNull(preview.state.value)
            assertFalse(preview.holdsMusic)
            delay(500)
            assertEquals(service.musicVolume(), player.volume, 0.01f)

            repeat(8) { preview.start(songs[it % 3]); delay(30) }
            until("last preview plays") { preview.state.value?.let { it.songId == songs[1].id && it.phase == PreviewPhase.Playing } == true }
            preview.stop(songs[1].id)
            until("music is back") { player.isPlaying }
            assertEquals(listOf(songs[3].id), queue())
        }
    }

    private class SlowQueue(override val preloadItem: MediaMetadata?, private val wait: Long, private val answer: () -> List<MediaItem>) : Queue {
        override suspend fun getInitialStatus(): Queue.Status {
            delay(wait)
            return Queue.Status("Slow", answer(), 0)
        }
        override fun hasNextPage() = false
        override suspend fun nextPage(): List<MediaItem> = emptyList()
    }

    private fun ids(vararg at: Int) = at.map { songs[it].id }
    private suspend fun saved(id: String) = service.database.sessionDao.entries(id).map { it.mediaId }

    private suspend fun pinned(control: ListeningSessions): String {
        play("Pinned", 0, 1, 2, index = 1, position = 15_000)
        control.open().join()
        val id = control.active.value!!
        control.pin(id, true).join()
        delay(1_200)
        assertEquals(ids(0, 1, 2), saved(id))
        return id
    }

    @Test
    fun playNextAfterARestartAddsToTheQueue() = runBlocking {
        onMain {
            val control = service.sessions.control
            val id = pinned(control)
            service.clearSession()
            delay(1_500)
            service.database.sessionDao.markActive(id)
            assertTrue(control.restore(null, 0, 0, 0))
            service.playNext(items(3))
            assertEquals(ids(0, 1, 3, 2), queue())
            delay(1_500)
            assertFalse("play next never starts music", player.playWhenReady)
            assertEquals(1, player.currentMediaItemIndex)
            assertEquals(ids(0, 1, 3, 2), saved(id))
        }
    }

    @Test
    fun playNextOnAnEmptyPlayerPlaysInItsOwnSession() = runBlocking {
        onMain {
            val control = service.sessions.control
            val id = pinned(control)
            control.create().join()
            val waiting = control.ready.value!!
            player.clearMediaItems()
            delay(1_200)
            service.playNext(items(3))
            until("the song plays") { player.isPlaying && queue() == ids(3) }
            delay(1_500)
            assertEquals(waiting, control.active.value)
            assertEquals(ids(3), saved(waiting))
            assertEquals(ids(0, 1, 2), saved(id))
        }
    }

    @Test
    fun switchingWhileATappedSongLoadsKeepsBothSessions() = runBlocking {
        onMain {
            val control = service.sessions.control
            val id = pinned(control)
            control.start(ListQueue(title = "Other", items = items(3)), "Other").join()
            until("other plays") { player.isPlaying && queue() == ids(3) }
            val other = control.active.value!!
            delay(1_200)
            control.resume(id).join()
            until("pinned plays") { player.isPlaying && queue() == ids(0, 1, 2) }
            delay(1_200)
            service.playQueue(SlowQueue(songs[3], 4_000) { items(3, 0) })
            delay(1_200)
            control.resume(other).join()
            delay(4_500)
            assertEquals(other, control.active.value)
            assertEquals(ids(3), queue())
            assertEquals(ids(0, 1, 2), saved(id))
            assertEquals("Pinned", service.database.sessionDao.session(id)!!.title)

            control.resume(id).join()
            until("pinned plays again") { player.isPlaying && queue() == ids(0, 1, 2) }
            service.playQueue(SlowQueue(null, 3_000) { items(3, 0) })
            delay(500)
            control.resume(other).join()
            delay(3_500)
            assertEquals(ids(3), queue())
            assertEquals(ids(0, 1, 2), saved(id))
            assertEquals("Pinned", service.database.sessionDao.session(id)!!.title)
        }
    }

    @Test
    fun aQueueThatFailsToLoadChangesNothing() = runBlocking {
        onMain {
            val control = service.sessions.control
            val id = pinned(control)
            player.shuffleModeEnabled = true
            delay(1_500)
            val order = playOrder()
            val before = service.database.sessionDao.session(id)!!
            val places = service.database.sessionDao.entries(id).map { it.playPosition }
            service.playQueue(SlowQueue(null, 300) { error("offline") })
            delay(1_000)
            assertTrue(player.isPlaying)
            assertEquals("Pinned", service.queueTitle)
            assertTrue(player.shuffleModeEnabled)
            assertEquals(order, playOrder())
            player.pause()
            delay(1_500)
            val after = service.database.sessionDao.session(id)!!
            assertEquals(id, control.active.value)
            assertEquals(Triple(before.title, before.shuffleEnabled, before.sourceSize), Triple(after.title, after.shuffleEnabled, after.sourceSize))
            assertEquals(places, service.database.sessionDao.entries(id).map { it.playPosition })
            assertEquals(1, service.database.sessionDao.count())
        }
    }

    @Test
    fun closingTheNewSessionWhileItLoadsGoesBack() = runBlocking {
        onMain {
            val control = service.sessions.control
            val id = pinned(control)
            service.playQueue(SlowQueue(null, 2_000) { items(3, 0) })
            delay(500)
            control.close(control.active.value!!).join()
            delay(2_500)
            assertEquals(id, control.active.value)
            assertEquals(ids(0, 1, 2), queue())
            assertTrue(player.isPlaying)
            service.playQueue(SlowQueue(songs[3], 2_000) { items(3, 0) })
            delay(1_000)
            control.close(control.active.value!!).join()
            delay(2_500)
            assertEquals(id, control.active.value)
            assertEquals(ids(0, 1, 2), queue())
            assertEquals(ids(0, 1, 2), saved(id))
        }
    }

    @Test
    fun hidingExplicitSongsKeepsThemInTheSession() = runBlocking {
        val was = context.dataStore.data.first()[HideExplicitKey] ?: false
        try {
            onMain {
                val control = service.sessions.control
                val list = listOf(songs[0], songs[1].copy(explicit = true), songs[2])
                service.playQueue(ListQueue(title = "Pinned", items = list.map { it.toMediaItem() }))
                until("plays") { player.isPlaying && player.mediaItemCount == 3 }
                control.open().join()
                val id = control.active.value!!
                control.start(ListQueue(title = "Other", items = items(3)), "Other").join()
                delay(1_500)
                val other = control.active.value!!
                context.dataStore.edit { it[HideExplicitKey] = true }
                delay(1_000)
                control.resume(id).join()
                until("hidden") { queue() == ids(0, 2) }
                player.seekToNext()
                delay(1_500)
                assertEquals(ids(0, 1, 2), saved(id))
                control.resume(other).join()
                context.dataStore.edit { it[HideExplicitKey] = false }
                delay(1_000)
                control.resume(id).join()
                until("all back") { queue() == ids(0, 1, 2) }
                assertEquals(2, player.currentMediaItemIndex)
            }
        } finally {
            context.dataStore.edit { it[HideExplicitKey] = was }
        }
    }

    @Test
    fun savingGoesOnAfterPlayNextDuringALoad() = runBlocking {
        onMain {
            val control = service.sessions.control
            pinned(control)
            player.clearMediaItems()
            delay(300)
            service.playQueue(SlowQueue(null, 1_500) { items(3, 0) })
            delay(300)
            service.playNext(items(2))
            delay(3_000)
            player.addMediaItem(songs[1].toMediaItem())
            delay(1_500)
            assertEquals(ids(2, 1), queue())
            assertEquals(queue(), saved(control.active.value!!))
        }
    }

    @Test
    fun aQueueFromTheCarIsItsOwn() = runBlocking {
        onMain {
            val control = service.sessions.control
            val id = pinned(control)
            service.sessions.queueArriving()
            player.setMediaItems(items(3))
            player.prepare()
            delay(2_000)
            val now = service.database.sessionDao.session(control.active.value!!)!!
            assertTrue(now.id != id)
            assertNull(now.title)
            assertNull(service.queueTitle)
            assertEquals(ids(3), saved(now.id))
            assertEquals("Pinned", service.database.sessionDao.session(id)!!.title)
        }
    }

    private suspend fun events() = withContext(Dispatchers.IO) {
        service.database.openHelper.readableDatabase.query("SELECT COUNT(*) FROM event").use { it.moveToFirst(); it.getInt(0) }
    }
}
