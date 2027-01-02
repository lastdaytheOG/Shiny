package com.shiny.music.playback.lossless

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.PlaybackException
import androidx.media3.datasource.ByteArrayDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.exoplayer.ExoPlayer
import com.shiny.music.extensions.toMediaItem
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.shiny.music.models.MediaMetadata
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.net.ServerSocket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlin.concurrent.thread

@RunWith(AndroidJUnit4::class)
class LosslessDataSourceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    // Five seconds of stereo silence generated with FFmpeg anullsrc.
    private val flac = instrumentation.context.assets.open("seek-test.flac").use { it.readBytes() }
    private val track = MediaMetadata("sample", "Test", listOf(MediaMetadata.Artist(null, "Test")), 5)
    private val spec = DataSpec(Uri.parse("https://music.youtube.com/watch?v=sample"))
    private var paths = emptyList<String>()
    private var url: String? = null
    private var preview: PreparedFlac? = null
    private var chosen: FlacInfo? = null
    private val candidates = object : LosslessCandidates {
        override fun eligible(track: MediaMetadata) = true
        override fun local(track: MediaMetadata) = paths
        override fun canStream() = url != null
        override fun remote(track: MediaMetadata) = url
        override fun prepared(id: String) = preview
    }

    private fun source() = LosslessDataSource(
        context, ByteArrayDataSource(byteArrayOf(7, 8, 9)), candidates, track, { false }
    ) { info, _ -> chosen = info }

    private class SlowSource(private val inner: ByteArrayDataSource, private val open: () -> Unit) : DataSource by inner {
        val closed = CountDownLatch(1)
        override fun open(dataSpec: DataSpec): Long {
            open()
            return inner.open(dataSpec)
        }
        override fun close() {
            inner.close()
            closed.countDown()
        }
    }

    private fun racing(standard: DataSource, lookup: kotlinx.coroutines.Job, opening: Boolean = false, saavn: () -> PreparedFlac?) = LosslessDataSource(
        context, standard, candidates, track, { false }, saavnFallback = saavn, saavnPending = { lookup.takeIf { it.isActive } },
        saavnOpening = { opening },
        saavnCanStream = { true },
    ) { info, _ -> chosen = info }

    private val saavnCopy get() = PreparedFlac("https://aac.saavncdn.com/test.mp4", flac, flac.size.toLong(), "JioSaavn",
        info = FlacInfo(44_100, 0, 220_500, codec = "AAC"))

    @Test fun aMatchFoundWhileTheOriginalIsStillOpeningPlaysFirst() {
        val gate = CountDownLatch(1)
        val standard = SlowSource(ByteArrayDataSource(byteArrayOf(7, 8, 9))) { gate.await() }
        val lookup = kotlinx.coroutines.Job()
        var found: PreparedFlac? = null
        val finder = Thread { Thread.sleep(150); found = saavnCopy; lookup.complete() }.apply { start() }
        assertArrayEquals(flac, read(racing(standard, lookup) { found }))
        assertEquals("JioSaavn", chosen?.provider)
        finder.join()
        assertEquals(1L, standard.closed.count)
        gate.countDown()
        assertTrue(standard.closed.await(2, TimeUnit.SECONDS))
    }

    @Test fun aMatchWhoseFileIsOpeningIsWorthAShortWait() {
        val lookup = kotlinx.coroutines.Job()
        val standard = SlowSource(ByteArrayDataSource(byteArrayOf(7, 8, 9))) {}
        var found: PreparedFlac? = null
        Thread { Thread.sleep(150); found = saavnCopy; lookup.complete() }.start()
        assertArrayEquals(flac, read(racing(standard, lookup, opening = true) { found }))
        assertEquals("JioSaavn", chosen?.provider)
        assertTrue(standard.closed.await(2, TimeUnit.SECONDS))
    }

    @Test fun aSlowFileDoesNotHoldTheOriginalBack() {
        val audio = ByteArray(40_000) { (it * 31 + it / 251).toByte() }
        val lookup = kotlinx.coroutines.Job()
        val began = android.os.SystemClock.elapsedRealtime()
        assertArrayEquals(audio, read(racing(ByteArrayDataSource(audio), lookup, opening = true) { null }))
        assertTrue(android.os.SystemClock.elapsedRealtime() - began in 350..800)
        assertNull(chosen)
        lookup.cancel()
    }

    @Test fun theOriginalKeepsEveryByteAfterTheRace() {
        val audio = ByteArray(40_000) { (it * 31 + it / 251).toByte() }
        val lookup = kotlinx.coroutines.Job()
        val source = racing(ByteArrayDataSource(audio), lookup) { null }
        assertArrayEquals(audio, read(source))
        assertArrayEquals(audio.copyOfRange(5_000, audio.size), read(source, 5_000))
        assertArrayEquals(audio, read(source))
        source.open(spec)
        source.read(ByteArray(100), 0, 100)
        source.close()
        assertArrayEquals(audio.copyOfRange(20_000, audio.size), read(source, 20_000))
        lookup.cancel()
    }

    @Test fun theOriginalStartsAtOnceWhenItOpensFirst() {
        val lookup = kotlinx.coroutines.Job()
        val began = android.os.SystemClock.elapsedRealtime()
        assertArrayEquals(byteArrayOf(7, 8, 9), read(racing(ByteArrayDataSource(byteArrayOf(7, 8, 9)), lookup) { null }))
        assertTrue(android.os.SystemClock.elapsedRealtime() - began < 500)
        assertNull(chosen)
        lookup.cancel()
    }

    @Test fun noMatchKeepsTheOriginal() {
        val lookup = kotlinx.coroutines.Job()
        val standard = SlowSource(ByteArrayDataSource(byteArrayOf(7, 8, 9))) { Thread.sleep(200) }
        Thread { Thread.sleep(50); lookup.complete() }.start()
        assertArrayEquals(byteArrayOf(7, 8, 9), read(racing(standard, lookup) { null }))
        assertNull(chosen)
    }

    @Test fun aMatchStillPlaysWhenTheOriginalFails() {
        val lookup = kotlinx.coroutines.Job()
        var found: PreparedFlac? = null
        val standard = SlowSource(ByteArrayDataSource(byteArrayOf(7, 8, 9))) { throw java.io.IOException("unavailable") }
        Thread { Thread.sleep(200); found = saavnCopy; lookup.complete() }.start()
        assertArrayEquals(flac, read(racing(standard, lookup) { found }))
    }

    @Test fun theOriginalErrorIsKeptWhenNothingElseIsFound() {
        val lookup = kotlinx.coroutines.Job()
        val standard = SlowSource(ByteArrayDataSource(byteArrayOf(7, 8, 9))) { throw java.io.IOException("unavailable") }
        Thread { Thread.sleep(100); lookup.complete() }.start()
        val source = racing(standard, lookup) { null }
        val error = runCatching { source.open(spec) }.exceptionOrNull()
        source.close()
        assertEquals("unavailable", error?.message)
    }

    @Test fun skippingTheSongStopsTheWait() {
        val gate = CountDownLatch(1)
        val standard = SlowSource(ByteArrayDataSource(byteArrayOf(7, 8, 9))) { gate.await() }
        val lookup = kotlinx.coroutines.Job()
        var error: Throwable? = null
        val loader = Thread { error = runCatching { racing(standard, lookup) { null }.open(spec) }.exceptionOrNull() }.apply { start() }
        Thread.sleep(150)
        loader.interrupt()
        loader.join(1_000)
        assertTrue(error is java.io.InterruptedIOException)
        gate.countDown()
        assertTrue(standard.closed.await(2, TimeUnit.SECONDS))
        lookup.cancel()
    }

    private class Search(var ready: PreparedFlac? = null, var opening: Boolean = false) : LosslessCandidates {
        val job = kotlinx.coroutines.Job()
        override fun eligible(track: MediaMetadata) = true
        override fun local(track: MediaMetadata) = emptyList<String>()
        override fun canStream() = true
        override fun remote(track: MediaMetadata) = ready?.url
        override fun prepared(id: String) = ready
        override fun pending(id: String) = job.takeIf { it.isActive }
        override fun opening(id: String) = opening
        fun finish(after: Long, audio: PreparedFlac?) = thread { Thread.sleep(after); ready = audio; job.complete() }
    }

    private val losslessCopy get() = PreparedFlac("https://example.invalid/song", flac, flac.size.toLong(), "Addon")

    private fun racing(search: Search, standard: DataSource, saavn: () -> PreparedFlac? = { null }) = LosslessDataSource(
        context, standard, search, track, { false }, saavnFallback = saavn, saavnCanStream = { true },
    ) { info, _ -> chosen = info }

    private fun timed(source: DataSource): Pair<ByteArray, Long> {
        val began = android.os.SystemClock.elapsedRealtime()
        val length = source.open(spec).toInt()
        val took = android.os.SystemClock.elapsedRealtime() - began
        val bytes = ByteArray(length)
        var offset = 0
        while (offset < length) offset += source.read(bytes, offset, length - offset)
        source.close()
        return bytes to took
    }

    @Test fun losslessFoundWhileTheOriginalOpensPlaysFirst() {
        val gate = CountDownLatch(1)
        val standard = SlowSource(ByteArrayDataSource(byteArrayOf(7, 8, 9))) { gate.await() }
        val search = Search().apply { finish(150, losslessCopy) }
        assertArrayEquals(flac, timed(racing(search, standard)).first)
        assertEquals("Addon", chosen?.provider)
        gate.countDown()
        assertTrue(standard.closed.await(2, TimeUnit.SECONDS))
    }

    @Test fun losslessAboutToOpenIsWorthAShortWait() {
        val search = Search(opening = true).apply { finish(150, losslessCopy) }
        assertArrayEquals(flac, timed(racing(search, ByteArrayDataSource(byteArrayOf(7, 8, 9))) { saavnCopy }).first)
        assertEquals("Addon", chosen?.provider)
    }

    @Test fun aSearchStillRunningDoesNotHoldJioSaavnBack() {
        val search = Search()
        val (bytes, took) = timed(racing(search, ByteArrayDataSource(byteArrayOf(7, 8, 9))) { saavnCopy })
        assertArrayEquals(flac, bytes)
        assertEquals("JioSaavn", chosen?.provider)
        assertTrue("took $took", took < 150)
    }

    @Test fun aSlowLosslessFileGivesWayToJioSaavn() {
        val search = Search(opening = true)
        val (_, took) = timed(racing(search, ByteArrayDataSource(byteArrayOf(7, 8, 9))) { saavnCopy })
        assertEquals("JioSaavn", chosen?.provider)
        assertTrue("took $took", took in 350..700)
    }

    @Test fun noLosslessMatchKeepsTheOriginal() {
        val search = Search().apply { finish(50, null) }
        val standard = SlowSource(ByteArrayDataSource(byteArrayOf(7, 8, 9))) { Thread.sleep(200) }
        assertArrayEquals(byteArrayOf(7, 8, 9), timed(racing(search, standard)).first)
        assertNull(chosen)
    }

    @Test fun losslessStillPlaysWhenTheOriginalFails() {
        val search = Search().apply { finish(250, losslessCopy) }
        val standard = SlowSource(ByteArrayDataSource(byteArrayOf(7, 8, 9))) { throw java.io.IOException("unavailable") }
        assertArrayEquals(flac, timed(racing(search, standard)).first)
    }

    @Test fun anIndexAtTheEndIsReadFromMemory() {
        val at = flac.size - 300
        url = "http://127.0.0.1:1/never"
        preview = PreparedFlac(url!!, flac.copyOf(145), flac.size.toLong(), info = FlacInfo(44_100, 16, 220_500, codec = "ALAC"),
            index = flac.copyOfRange(at, flac.size), indexAt = at.toLong())
        val data = source()
        data.open(spec)
        data.close()
        assertArrayEquals(flac.copyOfRange(at, flac.size), read(data, at))
        assertArrayEquals(flac.copyOfRange(at + 20, flac.size), read(data, at + 20))
    }

    @Test fun lookupsSayWhenAFileIsOpening() = runBlocking {
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val opening = CompletableDeferred<Unit>()
        val finish = CompletableDeferred<Unit>()
        val provider = object : FlacProvider {
            override val name = "Test"
            override suspend fun lookup(song: MediaMetadata, allowed: () -> Boolean): PreparedFlac {
                currentCoroutineContext()[MatchOpening]!!.onOpen()
                opening.complete(Unit)
                finish.await()
                return losslessCopy
            }
        }
        val resolver = LosslessResolver(scope, { flowOf(emptyList()) }, FlacSearch(listOf(provider))) { null }
        resolver.configure(true, true, false)
        try {
            withTimeout(5000) {
                assertNull(resolver.pending(track.id))
                resolver.warm(track)
                val job = checkNotNull(resolver.pending(track.id))
                opening.await()
                assertTrue(resolver.opening(track.id))
                finish.complete(Unit)
                job.join()
                assertNotNull(resolver.prepared(track.id))
                assertNull(resolver.pending(track.id))
                assertFalse(resolver.opening(track.id))
                resolver.warm(track.copy(id = "gone"))
                val gone = checkNotNull(resolver.pending("gone"))
                resolver.retain(track.id, emptySet())
                gone.join()
            }
        } finally {
            scope.cancel()
        }
    }

    // Optional integration check. No requests leave the test device in the default suite.
    @Test fun liveFlacProbe() {
        org.junit.Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("probeFlac") == "true")
        val song = MediaMetadata("probe", "999,999", listOf(MediaMetadata.Artist(null, "Nine Inch Nails")), 85,
            album = MediaMetadata.Album("album", "The Slip"))
        preview = runBlocking { AlbumSource(DirectoryAlbum.Albums).lookup(song) { true } }
        url = preview?.url
        assertNotNull(url)
        verifyPlayback(song, 0)
        assertNotNull(chosen)
    }

    private fun read(source: DataSource, position: Int = 0): ByteArray {
        try {
            val bytes = ByteArray(source.open(spec.subrange(position.toLong())).toInt())
            var offset = 0
            while (offset < bytes.size) {
                val count = source.read(bytes, offset, minOf(19, bytes.size - offset))
                assertTrue(count > 0)
                offset += count
            }
            assertEquals(C.RESULT_END_OF_INPUT, source.read(bytes, 0, 1))
            return bytes
        } finally {
            source.close()
        }
    }

    @Test fun invalidLocalFileFallsBackAndStaysPinned() {
        val file = File(context.cacheDir, "wrong.flac")
        file.writeBytes(ByteArray(120))
        paths = listOf(Uri.fromFile(file).toString())
        val data = source()
        assertArrayEquals(byteArrayOf(7, 8, 9), read(data))
        file.writeBytes(flac)
        assertArrayEquals(byteArrayOf(8, 9), read(data, 1))
        assertNull(chosen)
    }

    @Test fun slowSearchDoesNotBlockAndNextOpenUsesPreparedFlac() = runBlocking {
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val gate = CountDownLatch(1)
        val provider = object : FlacProvider {
            override val name = "Test"
            override suspend fun lookup(song: MediaMetadata, allowed: () -> Boolean): PreparedFlac {
                gate.await(10, TimeUnit.SECONDS)
                return PreparedFlac("https://example.invalid/song", flac, flac.size.toLong(), name)
            }
        }
        val resolver = LosslessResolver(scope, { flowOf(emptyList()) }, FlacSearch(listOf(provider))) { null }
        resolver.configure(true, true, false)
        val unknown = track.copy(duration = -1)
        assertEquals(FlacStatus.Metadata, resolver.status(unknown))
        resolver.rememberDuration(unknown, 5020)
        assertEquals(track, resolver.complete(unknown))
        fun openSong() = LosslessDataSource(
            context, ByteArrayDataSource(byteArrayOf(7, 8, 9)), resolver, track, { false }
        ) { info, _ -> chosen = info }
        try {
            val initial = async(Dispatchers.IO) { read(openSong()) }
            assertArrayEquals(byteArrayOf(7, 8, 9), withTimeout(1500) { initial.await() })
            assertEquals(FlacStatus.Searching, resolver.status(track))
            gate.countDown()
            withTimeout(2500) { resolver.statuses.first { it[track.id] == FlacStatus.Ready } }
            val next = openSong()
            assertArrayEquals(flac, read(next))
            assertArrayEquals(flac.copyOfRange(25, flac.size), read(next, 25))
            assertEquals(44100, chosen?.rate)
            resolver.reject(track.id)
            assertEquals(FlacStatus.Interrupted, resolver.status(track))
            assertArrayEquals(byteArrayOf(7, 8, 9), read(openSong()))
        } finally {
            gate.countDown()
            scope.cancel()
        }
    }

    @Test fun retryAndQueuePriority() = runBlocking {
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val starts = kotlinx.coroutines.channels.Channel<String>(10)
        val gate = CompletableDeferred<Unit>()
        var attempts = 0
        val provider = object : FlacProvider {
            override val name = "Test"
            override suspend fun lookup(song: MediaMetadata, allowed: () -> Boolean): PreparedFlac? {
                starts.send(song.id)
                if (song.id == "next" || song.id == "later") gate.await()
                if (song.id == track.id && ++attempts == 1) return null
                return PreparedFlac("https://example.invalid/song", flac, flac.size.toLong(), name)
            }
        }
        val resolver = LosslessResolver(scope, { flowOf(emptyList()) }, FlacSearch(listOf(provider))) { null }
        resolver.configure(true, true, false)
        try {
            withTimeout(5000) {
                for (id in listOf("next", "later", "stale")) resolver.warm(track.copy(id = id), queued = true)
                assertEquals(setOf("next", "later"), setOf(starts.receive(), starts.receive()))
                resolver.warm(track)
                assertEquals(track.id, starts.receive())
                resolver.statuses.first { it[track.id] == FlacStatus.NoMatch }
                resolver.retry(track)
                assertEquals(track.id, starts.receive())
                resolver.statuses.first { it[track.id] == FlacStatus.Ready }
                val cached = resolver.prepared(track.id)
                resolver.report(track.id, FlacStatus.SwitchBuffering)
                resolver.retry(track)
                assertSame(cached, resolver.prepared(track.id))
                assertEquals(FlacStatus.Ready, resolver.status(track))
                resolver.retain(track.id, setOf("next", "later"))
                gate.complete(Unit)
                resolver.statuses.first { it["next"] == FlacStatus.Ready && it["later"] == FlacStatus.Ready }
                assertNull(resolver.prepared("stale"))
                assertTrue(starts.isEmpty)
                assertEquals("Test", resolver.provider(track.id))
            }
        } finally {
            scope.cancel()
        }
    }

    @Test fun bufferedFlacContinuesAtExactOffset() {
        ServerSocket(0, 1, java.net.InetAddress.getByName("127.0.0.1")).use { server ->
            url = "http://127.0.0.1:${server.localPort}/test"
            preview = PreparedFlac(url!!, flac.copyOf(145), flac.size.toLong())
            var range = ""
            val worker = thread(isDaemon = true) {
                server.accept().use { socket ->
                    val input = socket.getInputStream().bufferedReader()
                    while (true) {
                        val line = input.readLine() ?: break
                        if (line.isEmpty()) break
                        if (line.startsWith("Range:", true)) range = line.substringAfter(":").trim()
                    }
                    val output = socket.getOutputStream()
                    output.write(("HTTP/1.1 206 Partial Content\r\nConnection: close\r\n" +
                        "Content-Range: bytes 145-${flac.lastIndex}/${flac.size}\r\n" +
                        "Content-Length: ${flac.size - 145}\r\n\r\n").toByteArray())
                    output.write(flac, 145, flac.size - 145)
                }
            }
            assertArrayEquals(flac, read(source()))
            worker.join(1000)
            assertEquals("bytes=145-", range)
        }
    }

    @Test fun timeoutResumesAfterLastDeliveredByte() {
        ServerSocket(0, 2, java.net.InetAddress.getByName("127.0.0.1")).use { server ->
            url = "http://127.0.0.1:${server.localPort}/timeout"
            preview = PreparedFlac(url!!, flac.copyOf(145), flac.size.toLong())
            server.soTimeout = 15_000
            val requests = mutableListOf<String>()
            val worker = thread(isDaemon = true) {
                for (start in listOf(145, 245)) {
                    server.accept().use { socket ->
                        val input = socket.getInputStream().bufferedReader()
                        while (true) {
                            val line = input.readLine() ?: break
                            if (line.isEmpty()) break
                            if (line.startsWith("Range:", true) || line.startsWith("If-Match:", true)) {
                                requests += line.substringAfter(":").trim()
                            }
                        }
                        val output = socket.getOutputStream()
                        output.write(("HTTP/1.1 206 Partial Content\r\nConnection: close\r\nETag: \"test\"\r\n" +
                            "Content-Range: bytes $start-${flac.lastIndex}/${flac.size}\r\n" +
                            "Content-Length: ${flac.size - start}\r\n\r\n").toByteArray())
                        output.write(flac, start, if (start == 145) 100 else flac.size - start)
                        output.flush()
                        if (start == 145) Thread.sleep(9500)
                    }
                }
            }
            assertArrayEquals(flac, read(source()))
            worker.join(1000)
            assertEquals(3, requests.size)
            assertEquals("bytes=145-", requests.first())
            assertTrue("bytes=245-" in requests && "\"test\"" in requests)
        }
    }

    @Test fun providerFailureKeepsStandardPlayback() {
        ServerSocket(0, 1, java.net.InetAddress.getByName("127.0.0.1")).use { server ->
            url = "http://127.0.0.1:${server.localPort}/unavailable"
            val worker = thread(isDaemon = true) {
                server.accept().use { socket ->
                    socket.getOutputStream().write(
                        "HTTP/1.1 503 Unavailable\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray()
                    )
                }
            }
            assertArrayEquals(byteArrayOf(7, 8, 9), read(source()))
            assertNull(chosen)
            worker.join(1000)
        }
    }

    @Test fun losslessReopenNeverSplicesFallbackBytes() {
        val file = File(context.cacheDir, "test.flac")
        file.writeBytes(flac)
        paths = listOf(Uri.fromFile(file).toString())
        val data = source()
        assertArrayEquals(flac, read(data))
        assertEquals(44100, chosen?.rate)
        assertArrayEquals(flac.copyOfRange(200, flac.size), read(data, 200))
        file.delete()
        try {
            read(data, 201)
            fail("Deleted FLAC must signal reprepare")
        } catch (_: LosslessReadFailure) {}
    }

    @Test fun remoteRangeSeekAndInterruptedResponse() {
        ServerSocket(0, 3, java.net.InetAddress.getByName("127.0.0.1")).use { server ->
            url = "http://127.0.0.1:${server.localPort}/test"
            val requests = mutableListOf<String>()
            val worker = thread(isDaemon = true) {
                for (start in listOf(0, 130, 170, 270)) {
                    server.accept().use { socket ->
                        val input = socket.getInputStream().bufferedReader()
                        while (true) {
                            val line = input.readLine() ?: break
                            if (line.isEmpty()) break
                            if (line.startsWith("Range:", true)) requests += line.substringAfter(":").trim()
                        }
                        val output = socket.getOutputStream()
                        output.write(("HTTP/1.1 206 Partial Content\r\nConnection: close\r\n" +
                            "Content-Range: bytes $start-${flac.lastIndex}/${flac.size}\r\n" +
                            "Content-Length: ${flac.size - start}\r\n\r\n").toByteArray())
                        output.write(flac, start, if (start == 170) 100 else flac.size - start)
                    }
                }
            }
            val data = source()
            assertArrayEquals(flac, read(data))
            assertArrayEquals(flac.copyOfRange(130, flac.size), read(data, 130))
            assertArrayEquals(flac.copyOfRange(170, flac.size), read(data, 170))
            worker.join(1000)
            assertEquals(listOf("bytes=0-", "bytes=130-", "bytes=170-", "bytes=270-"), requests)
        }
    }

    @Test fun media3DecodesAndSeeksFlac() {
        val file = File(context.cacheDir, "decode.flac")
        file.writeBytes(flac)
        paths = listOf(Uri.fromFile(file).toString())
        verifyPlayback(track, 2000)
    }

    @Test fun simultaneousPlayersKeepOriginalUntilFlacIsSynced() = verifyHandoff(false)

    @Test fun catchUpWithAlreadyBufferedAudio() = verifyHandoff(true)

    private fun verifyHandoff(late: Boolean) = runBlocking {
        // 25 seconds of stereo silence, allowing real time for both sync attempts.
        val standard = instrumentation.context.assets.open("align.ogg").use { it.readBytes() }
        val lossless = instrumentation.context.assets.open("align.flac").use { it.readBytes() }
        withContext(Dispatchers.Main) {
            fun player(bytes: ByteArray) = ExoPlayer.Builder(context)
                .experimentalSetDynamicSchedulingEnabled(true)
                .setRenderersFactory(object : androidx.media3.exoplayer.DefaultRenderersFactory(context) {
                    override fun buildAudioSink(context: android.content.Context, float: Boolean, params: Boolean) =
                        androidx.media3.exoplayer.audio.DefaultAudioSink.Builder(context).setAudioTrackBufferSizeProvider(
                            androidx.media3.exoplayer.audio.DefaultAudioTrackBufferSizeProvider.Builder()
                                .setMinPcmBufferDurationUs(750_000).setMaxPcmBufferDurationUs(1_000_000).build()
                        ).build()
                }.forceDisableMediaCodecAsynchronousQueueing())
                .setMediaSourceFactory(androidx.media3.exoplayer.source.DefaultMediaSourceFactory(
                    DataSource.Factory { ByteArrayDataSource(bytes) }
                )).build().apply { setMediaItem(track.toMediaItem()) }
            val old = player(standard)
            val next = player(lossless)
            try {
                old.prepare()
                old.play()
                withTimeout(5000) { while (!old.isPlaying) delay(10) }
                assertEquals("audio/opus", old.audioFormat?.sampleMimeType)
                if (late) {
                    // A network seek finishes after the original player has passed the target.
                    // Delay the muted decoder until both old fixed deadlines would be missed.
                    next.addListener(object : Player.Listener {
                        override fun onPlaybackStateChanged(playbackState: Int) {
                            if (playbackState == Player.STATE_READY) {
                                next.removeListener(this)
                                next.seekTo(0)
                            }
                        }
                    })
                    old.seekTo(8_000)
                    withTimeout(5000) { while (!old.isPlaying) delay(10) }
                }
                val began = android.os.SystemClock.elapsedRealtime()
                assertNull(alignAndBlend(old, next, { 1f }, { true }))
                val took = android.os.SystemClock.elapsedRealtime() - began
                assertTrue("switched in $took ms", took < 10_000)
                assertTrue(old.isPlaying)
                assertTrue(next.isPlaying)
                assertEquals("audio/flac", next.audioFormat?.sampleMimeType)
                val offsets = List(25) {
                    listOf(old, next).forEach { player -> player.createMessage { _, _ -> }.send() }
                    delay(20)
                    next.currentPosition - old.currentPosition
                }.sorted()
                assertTrue("offsets $offsets", kotlin.math.abs(offsets[12]) < 80)
                assertEquals(0f, old.volume, 0.001f)
                assertEquals(1f, next.volume, 0.001f)
            } finally {
                old.release()
                next.release()
            }
        }
    }

    @Test fun switchFromOpusKeepsItemAndPosition() {
        verifyPlayback(track, 2000, switchFromOpus = true)
    }

    private fun verifyPlayback(song: MediaMetadata, position: Long, switchFromOpus: Boolean = false) {
        var ready = CountDownLatch(1)
        val standard = instrumentation.context.assets.open("quality-standard.ogg").use { it.readBytes() }
        var failure: PlaybackException? = null
        lateinit var player: ExoPlayer
        instrumentation.runOnMainSync {
            val factory = LosslessMediaFactory(
                context, DataSource.Factory { ByteArrayDataSource(standard) }, candidates, { false },
                { _, info, _ -> chosen = info },
            )
            player = ExoPlayer.Builder(context).setMediaSourceFactory(factory)
                .setLoadControl(androidx.media3.exoplayer.DefaultLoadControl.Builder()
                    .setBufferDurationsMs(500, 1500, 250, 500).build())
                .build()
            player.addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(state: Int) {
                    if (state == Player.STATE_READY) ready.countDown()
                }
                override fun onPlayerError(error: PlaybackException) {
                    failure = error
                    ready.countDown()
                }
            })
            player.setMediaItem(song.toMediaItem(), position)
            player.prepare()
        }
        try {
            assertTrue(ready.await(15, TimeUnit.SECONDS))
            failure?.let { throw it }
            if (switchFromOpus) {
                ready = CountDownLatch(1)
                instrumentation.runOnMainSync {
                    assertEquals("audio/opus", player.audioFormat?.sampleMimeType)
                    url = "https://example.invalid/prepared"
                    preview = PreparedFlac(url!!, flac, flac.size.toLong())
                    val resume = player.currentPosition
                    val index = player.currentMediaItemIndex
                    player.stop()
                    player.seekTo(index, resume)
                    player.prepare()
                }
                assertTrue(ready.await(15, TimeUnit.SECONDS))
                failure?.let { throw it }
            }
            instrumentation.runOnMainSync {
                assertEquals(song.id, player.currentMediaItem?.mediaId)
                assertEquals("audio/flac", player.audioFormat?.sampleMimeType)
                assertTrue(kotlin.math.abs(song.duration * 1000L - player.duration) <= 3000)
                assertEquals(position, player.currentPosition)
            }
        } finally {
            instrumentation.runOnMainSync { player.release() }
        }
    }
}
