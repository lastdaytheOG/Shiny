package com.shiny.music.playback.lossless

import com.shiny.music.models.MediaMetadata
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException
import java.net.InetAddress
import java.net.Proxy
import java.net.ServerSocket
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

class SourceRecoveryTest {
    @get:Rule val folder = TemporaryFolder()
    private val song = MediaMetadata("id", "My Song", listOf(MediaMetadata.Artist(null, "Asha")), 221)

    private val flac = ByteArray(200).apply {
        "fLaC".toByteArray().copyInto(this)
        this[7] = 34
        var n = (44_100L shl 44) or (1L shl 41) or (15L shl 36) or (221L * 44_100)
        for (i in 25 downTo 18) {
            this[i] = n.toByte()
            n = n ushr 8
        }
    }

    private class Local(private val answer: (String) -> Pair<String, ByteArray>?) : AutoCloseable {
        private val server = ServerSocket(0, 20, InetAddress.getByName("127.0.0.1"))
        val url = "http://127.0.0.1:${server.localPort}"
        val paths = CopyOnWriteArrayList<String>()

        init {
            thread(isDaemon = true) {
                while (!server.isClosed) runCatching {
                    server.accept().use { socket ->
                        val input = socket.getInputStream().bufferedReader()
                        val path = input.readLine().split(' ')[1]
                        while (!input.readLine().isNullOrEmpty()) Unit
                        paths += path
                        val reply = answer(path)
                        val body = reply?.second ?: ByteArray(0)
                        val status = when {
                            reply == null -> "404 Not Found"
                            reply.first == "audio/flac" -> "206 Partial Content\r\nContent-Range: bytes 0-${body.lastIndex}/${body.size}"
                            else -> "200 OK"
                        }
                        socket.getOutputStream().write(
                            "HTTP/1.1 $status\r\nConnection: close\r\nContent-Type: ${reply?.first ?: "text/plain"}\r\nContent-Length: ${body.size}\r\n\r\n"
                                .toByteArray() + body,
                        )
                    }
                }
            }
        }

        override fun close() = server.close()
    }

    @Test fun laterPhraseRecoversWhenEveryInitialCandidateFails() = runBlocking {
        Local { path ->
            when {
                path.contains("/search") -> {
                    val key = if (path.contains("SoundtrackName")) "good" else "dead"
                    "application/json" to
                        """{"tracks":[{"id":"$key","title":"My Song","artist":"Asha","duration":224,"format":"flac"}]}""".toByteArray()
                }
                path.contains("/stream/good") -> "audio/flac" to flac
                else -> null
            }
        }.use { server ->
            val source = AddonSource(ProviderSettings(SourceType.Addon, name = "Fixture",
                endpoint = server.url + "/manifest.json", allowInsecureLocal = true), folder.root)
            val track = song.copy(album = MediaMetadata.Album("album", "SoundtrackName"))
            assertNotNull(source.lookup(track) { true })
            assertEquals(1, server.paths.count { it.contains("/stream/dead") })
            assertEquals("good", VerifiedRecordings(folder.root).read(Recording.of(track)))
        }
    }

    @Test fun staleAddonIdFallsBackToFreshSearch() = runBlocking {
        Local { path ->
            when {
                path.contains("/search") -> "application/json" to
                    """{"tracks":[{"id":"fresh","title":"My Song","artist":"Asha","duration":221,"format":"flac"}]}""".toByteArray()
                path.contains("/stream/fresh") -> "audio/flac" to flac
                else -> null
            }
        }.use { server ->
            VerifiedRecordings(folder.root).write(Recording.of(song), "stale")
            val source = AddonSource(
                ProviderSettings(SourceType.Addon, name = "Addon", endpoint = "${server.url}/manifest.json", allowInsecureLocal = true),
                folder.root, acceptAlac = { false },
            )
            assertNotNull(source.lookup(song) { true })
            assertTrue(server.paths.first().contains("/stream/stale"))
            assertEquals("fresh", VerifiedRecordings(folder.root).read(Recording.of(song)))
        }
    }

    @Test fun nullModuleStreamIsUnavailableNotAMiss() = runBlocking {
        val script = """module.exports = {
            async searchTracks() { return [{ id: 'x', title: 'My Song', artist: 'Asha', duration: 221, format: 'flac' }]; },
            async getTrackStreamUrl() { return null; } }"""
        val config = ProviderSettings(SourceType.JsModule, name = "Module", id = "module")
        jsModuleFile(folder.root, config.id).apply { parentFile?.mkdirs() }.writeText(script)
        val source = JsModuleSource(config, folder.root, acceptAlac = { false })
        assertTrue(runCatching { source.lookup(song) { true } }.exceptionOrNull() is NoStream)
        val search = FlacSearch(listOf(source), staggerMs = 1, backoffMs = 1)
        repeat(3) { assertEquals(FlacStatus.Unavailable, search.find(song, { true }, false) { _, _ -> }.status) }
    }

    @Test fun loopingModuleDoesNotBlockOthersAndIsQuarantined() = runBlocking {
        suspend fun run(script: String) = JsModuleSandbox.invokeSearch(script, "q", 1, emptyMap(), false, null, 2_000)
        val loop = "module.exports = { async searchTracks() { while(true){} } }"
        val stuck = async { runCatching { run(loop) }.exceptionOrNull() }
        delay(200)
        val started = System.nanoTime()
        assertEquals("[]", run("module.exports = { async searchTracks() { return []; } }").toString())
        assertTrue(System.nanoTime() - started < 1_800_000_000L)
        assertTrue(stuck.await() is IOException)
        delay(2_600)
        assertTrue(runCatching { run(loop) }.exceptionOrNull()!!.message!!.contains("stopped responding"))
    }

    @Test fun brokenServerRowsDoNotHideGoodOnes() {
        val source = ServerSource(ProviderSettings(SourceType.Subsonic, endpoint = "https://example.test", user = "u", secret = "p"))
        val response = Json.parseToJsonElement("""{"subsonic-response":{"status":"ok","searchResult3":{"song":[
            7, {"id":"none","title":"My Song","artist":"Asha","suffix":"flac"},
            {"title":"My Song","artist":"Asha","duration":221,"suffix":"flac"},
            {"id":"good","title":"My Song","artist":"Asha","duration":221,"suffix":"flac"}]}}}""").jsonObject
        assertEquals(listOf("good"), source.candidates(response, Recording.of(song)))
    }

    @Test fun removedSourceTypesAreDroppedFromSavedSettings() {
        val kept = ProviderSettings(SourceType.Archive, id = "archive", name = "Archive", priority = 4)
        val saved = Json.encodeToString(listOf(kept)).removePrefix("[")
        assertEquals(listOf(kept), decodeSources("""[{"type":"Catalogue","id":"catalogue"},$saved"""))
        assertTrue(defaultSources.none { it.id == "catalogue" })
    }

    @Test fun directBypassesProxyAndSocksLoginsStaySeparate() {
        assertEquals(Proxy.NO_PROXY, FlacHttp.playbackClientFor(SourceProxySpec(SourceProxyMode.Direct)).proxy)
        SocksLogin.setApp("app", "a")
        SocksLogin.register("Proxy.Example", 1080, "source", "s")
        assertEquals("source", SocksLogin.find("proxy.example", 1080)?.userName)
        assertEquals("app", SocksLogin.find("other.example", 1080)?.userName)
        java.net.Authenticator.setDefault(null)
    }
}
