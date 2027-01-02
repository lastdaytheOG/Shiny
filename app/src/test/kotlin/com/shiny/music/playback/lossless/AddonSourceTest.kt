package com.shiny.music.playback.lossless

import com.shiny.music.models.MediaMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer

class AddonSourceTest {
    private val song = MediaMetadata(
        "id",
        "Kesariya",
        listOf(MediaMetadata.Artist(null, "Arijit Singh")),
        268,
        album = MediaMetadata.Album("alb", "Brahmastra"),
    )

    private fun box(type: String, payload: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(ByteBuffer.allocate(4).putInt(8 + payload.size).array())
        out.write(type.toByteArray(Charsets.US_ASCII))
        out.write(payload)
        return out.toByteArray()
    }

    private fun sampleMp4(codecType: String, rate: Int, bits: Int, durationSec: Int): ByteArray {
        val ftyp = box("ftyp", "M4A \u0000\u0000\u0000\u0000M4A mp42".toByteArray(Charsets.ISO_8859_1))
        val mdhdPayload = ByteBuffer.allocate(24)
            .putInt(0) // version + flags
            .putInt(0).putInt(0)
            .putInt(1000) // timescale
            .putInt(durationSec * 1000) // duration ticks
            .putInt(0)
            .array()
        val mdhd = box("mdhd", mdhdPayload)

        val cookiePayload = ByteArray(28)
        cookiePayload[4 + 5] = bits.toByte()
        cookiePayload[4 + 9] = 2
        ByteBuffer.wrap(cookiePayload, 4 + 20, 4).putInt(rate)
        val innerAlac = box("alac", cookiePayload)

        val sampleEntryHeader = ByteBuffer.allocate(28)
            .put(ByteArray(6))
            .putShort(1) // dataRefIndex
            .put(ByteArray(8))
            .putShort(2) // channels
            .putShort(bits.toShort())
            .putInt(0)
            .putInt(rate shl 16)
            .array()
        val entry = box(codecType, sampleEntryHeader + innerAlac)
        val stsd = box("stsd", ByteBuffer.allocate(8).putInt(0).putInt(1).array() + entry)
        val stbl = box("stbl", stsd)
        val minf = box("minf", stbl)
        val mdia = box("mdia", mdhd + minf)
        val trak = box("trak", mdia)
        val moov = box("moov", trak)
        return ftyp + moov
    }

    @Test fun normalizeAndBaseUrlHandleQueryParamsAndLanHttpSafely() {
        assertEquals(
            "https://addon.example:8443/bridge/manifest.json",
            normalizeAddonManifestUrl("https://addon.example:8443/bridge")?.toString(),
        )
        assertEquals(
            "https://addon.example/manifest.json",
            normalizeAddonManifestUrl("https://addon.example/")?.toString(),
        )
        assertEquals(
            "https://addon.example/secret/manifest.json?token=abc",
            normalizeAddonManifestUrl("https://addon.example/secret/manifest.json?token=abc")?.toString(),
        )
        assertNull(normalizeAddonManifestUrl("http://addon.example/manifest.json"))
        assertNull(normalizeAddonManifestUrl("http://addon.example/manifest.json", allowInsecureLocal = true))
        assertNull(normalizeAddonManifestUrl("http://1.1.1.1:8080/manifest.json", allowInsecureLocal = true))
        assertNull(normalizeAddonManifestUrl("https://user:pass@addon.example/manifest.json"))
        assertNotNull(normalizeAddonManifestUrl("http://192.168.1.50:3000/manifest.json", allowInsecureLocal = true))
        assertNotNull(normalizeAddonManifestUrl("http://100.80.1.5:3000/manifest.json", allowInsecureLocal = true))
        assertNotNull(normalizeAddonManifestUrl("http://localhost:8080/manifest.json", allowInsecureLocal = true))
        assertNotNull(normalizeAddonManifestUrl("http://nas.local:4000/manifest.json", allowInsecureLocal = true))
        val base = addonBaseUrl(normalizeAddonManifestUrl("https://addon.example:8443/bridge/manifest.json?token=abc")!!)
        assertEquals("https://addon.example:8443/bridge", base.toString())
    }

    @Test fun alacMp4PrefixAcceptsRealAlacAndRejectsAacOrBadDuration() {
        val valid = sampleMp4("alac", rate = 96_000, bits = 24, durationSec = 268)
        val info = FlacInfo.alacFromMp4Prefix(valid, 268)
        assertNotNull(info)
        assertEquals("ALAC", info?.codec)
        assertEquals(24, info?.bits)
        assertEquals(96_000, info?.rate)

        val aac = sampleMp4("mp4a", rate = 44_100, bits = 16, durationSec = 268)
        assertNull(FlacInfo.alacFromMp4Prefix(aac, 268))

        val wrongDuration = sampleMp4("alac", rate = 44_100, bits = 16, durationSec = 200)
        assertNull(FlacInfo.alacFromMp4Prefix(wrongDuration, 268))
    }

    private fun mp4Box(type: String, payload: ByteArray) =
        ByteBuffer.allocate(8 + payload.size).putInt(8 + payload.size).put(type.toByteArray()).put(payload).array()

    private fun splitMp4(): Pair<ByteArray, ByteArray> {
        val whole = sampleMp4("alac", rate = 44_100, bits = 16, durationSec = 268)
        val head = ByteBuffer.wrap(whole).int
        return whole.copyOf(head) to whole.copyOfRange(head, whole.size)
    }

    @Test fun alacIndexAfterTheAudioIsFound() {
        val (ftyp, moov) = splitMp4()
        val audio = mp4Box("mdat", ByteArray(300_000))
        val file = ftyp + audio + moov
        val head = file.copyOf(98_304)
        assertNull(FlacInfo.alacFromMp4Prefix(head, 268))
        val at = FlacInfo.lateMp4Index(head, file.size.toLong())
        assertEquals((ftyp.size + audio.size).toLong(), at)
        assertEquals("ALAC", FlacInfo.alacFromLateIndex(head, moov, 268)?.codec)
        assertNull(FlacInfo.alacFromLateIndex(head, moov, 200))
        assertNull(FlacInfo.lateMp4Index(head, head.size.toLong()))
        assertNull(FlacInfo.lateMp4Index(ftyp + moov + audio, file.size.toLong()))
    }

    @Test fun alacWithALargeCoverIsReadBeforeTheWholeIndexArrives() {
        val (ftyp, moov) = splitMp4()
        val index = mp4Box("moov", moov.copyOfRange(8, moov.size) + mp4Box("udta", ByteArray(900_000)))
        val head = (ftyp + index).copyOf(98_304)
        assertEquals(44_100, FlacInfo.alacFromMp4Prefix(head, 268)?.rate)
    }

    @Test fun addonAlacWithItsIndexAtTheEndIsAccepted() {
        val (ftyp, moov) = splitMp4()
        val file = ftyp + mp4Box("mdat", ByteArray(300_000)) + moov
        val ranges = java.util.Collections.synchronizedList(mutableListOf<String>())
        java.net.ServerSocket(0, 4, java.net.InetAddress.getByName("127.0.0.1")).use { server ->
            kotlin.concurrent.thread(isDaemon = true) {
                while (true) {
                    val socket = runCatching { server.accept() }.getOrNull() ?: break
                    socket.use {
                        val input = it.getInputStream().bufferedReader()
                        val range = generateSequence { input.readLine()?.takeIf(String::isNotEmpty) }.toList()
                            .first { line -> line.startsWith("Range:", true) }.substringAfter("bytes=")
                        ranges += range
                        val (from, to) = range.split('-').map(String::toInt)
                        it.getOutputStream().write(("HTTP/1.1 206 Partial Content\r\nConnection: close\r\nContent-Type: audio/mp4\r\n" +
                            "Content-Range: bytes $from-${minOf(to, file.lastIndex)}/${file.size}\r\n" +
                            "Content-Length: ${minOf(to, file.lastIndex) - from + 1}\r\n\r\n").toByteArray() +
                            file.copyOfRange(from, minOf(to, file.lastIndex) + 1))
                    }
                }
            }
            val url = "http://127.0.0.1:${server.localPort}/stream/1".toHttpUrl()
            var opened = 0
            val audio = kotlinx.coroutines.runBlocking(MatchOpening { opened++ }) {
                FlacHttp.prepareAddonStream(url, 268, "Test", url, allowInsecureLocal = true)
            }
            assertEquals("ALAC", audio.codec)
            assertEquals(file.size.toLong(), audio.length)
            assertEquals((file.size - moov.size).toLong(), audio.indexAt)
            assertTrue(moov.contentEquals(audio.index!!))
            assertEquals(listOf("0-98303", "${audio.indexAt}-${file.lastIndex}"), ranges.toList())
            assertEquals(1, opened)
        }
    }

    @Test fun manifestParserReadsFlagsResourcesAndSettings() {
        val obj = Json.parseToJsonElement(
            """
            {
              "id": "app.example.flac",
              "name": "Example Bridge",
              "version": "1.2.0",
              "description": "Private FLAC bridge",
              "resources": ["search", {"name": "stream"}],
              "allowDownloads": 0,
              "checkValidLossless": 1,
              "settings": [
                {"key": "quality", "type": "select", "default": "lossless",
                 "options": [{"label": "Lossless", "value": "lossless"}, {"label": "Hi-Res", "value": "hires"}]},
                {"key": "q", "type": "text", "default": "ignored"}
              ]
            }
            """.trimIndent(),
        ).jsonObject
        val manifest = parseAddonManifest(obj, "addon.example")
        assertEquals("app.example.flac", manifest.id)
        assertEquals("Example Bridge", manifest.name)
        assertEquals("1.2.0", manifest.version)
        assertFalse(manifest.allowDownloads)
        assertTrue(manifest.checkValidLossless)
        assertEquals(1, manifest.settings.size)
        assertEquals("quality", manifest.settings.first().key)
        assertEquals(2, manifest.settings.first().options.size)
    }

    @Test fun manifestRejectsMissingStreamOrSearchResource() {
        val obj = Json.parseToJsonElement(
            """{"name":"Broken","resources":["search"]}""",
        ).jsonObject
        assertTrue(runCatching { parseAddonManifest(obj, "addon.example") }.isFailure)

        val missingResources = Json.parseToJsonElement(
            """{"name":"NoResources","version":"1.0.0"}""",
        ).jsonObject
        assertTrue(runCatching { parseAddonManifest(missingResources, "addon.example") }.isFailure)

        val jsModulePack = Json.parseToJsonElement(
            """
            {
              "id": "art.example.pack",
              "name": "JS Module Pack",
              "version": "1.7.0",
              "category:music": [{"id":"m1","type":"MODULE","download":"modules/example.js"}]
            }
            """.trimIndent(),
        ).jsonObject
        val err = runCatching { parseAddonManifest(jsModulePack, "raw.githubusercontent.com") }.exceptionOrNull()
        assertNotNull(err)
        assertTrue(err!!.message!!.contains("JavaScript module pack"))
    }

    @Test fun explicitSortOrderNeverSnapsBackBehindPinnedSource() {
        val pinned = ProviderSettings(SourceType.Addon, name = "Pinned", endpoint = "https://a.example/manifest.json", id = "a", priorityPinned = true, sortOrder = 1)
        val draggedAbove = ProviderSettings(SourceType.Commons, name = "Top", id = "c", priorityPinned = false, sortOrder = 0)
        assertEquals(listOf("c", "a"), listOf(pinned, draggedAbove).orderedForLossless().map { it.id })
    }

    @Test fun addonAppliesSettingsAndManifestTokenOnlyOnSameOrigin() {
        val config = ProviderSettings(
            type = SourceType.Addon,
            name = "Bridge",
            endpoint = "https://addon.example:8443/s/manifest.json?key=secret123",
            addonSettingsSchema = listOf(AddonSettingSpec("quality", "select", "Quality", "hires")),
            addonSettings = mapOf("quality" to "hires", "q" to "bad"),
        )
        val source = AddonSource(config)
        val payload = Json.parseToJsonElement(
            """
            {
              "results": [
                {"id": "mp3", "title": "Kesariya", "artist": "Arijit Singh", "duration": 268, "format": "mp3"},
                {"id": "cd", "title": "Kesariya", "artist": "Arijit Singh", "duration": 268, "format": "alac", "bitDepth": 16, "sampleRate": 44100},
                {"id": "hires", "track": "Kesariya — Arijit Singh", "durationMs": 268000, "format": "audio/flac", "bitDepth": 24, "sampleRate": 96000}
              ]
            }
            """.trimIndent(),
        )
        val matches = source.matchingCandidates(payload, Recording.of(song), allowAlac = true)
        assertEquals(listOf("hires", "cd"), matches.map { it.id })
        val searchUrl = source.searchUrl("Kesariya")
        assertEquals("/s/search", searchUrl.encodedPath)
        assertEquals("secret123", searchUrl.queryParameter("key"))
        assertEquals("hires", searchUrl.queryParameter("quality"))
        assertEquals("Kesariya", searchUrl.queryParameter("q"))
        val streamUrl = source.streamUrl(matches.first())
        assertEquals("/s/stream/hires", streamUrl.encodedPath)
        assertEquals("secret123", streamUrl.queryParameter("key"))
        assertEquals("hires", streamUrl.queryParameter("quality"))
        val externalUrl = source.streamUrl(AddonCandidate("ext", directUrl = "https://cdn.other.example/song.flac"))
        assertNull(externalUrl.queryParameter("key"))
    }

    @Test fun unifiedReorderingCrossesTiersAndPinningPromotesToTop() {
        val addon = ProviderSettings(SourceType.Addon, name = "A", endpoint = "https://a.example/manifest.json", id = "a")
        val builtin = ProviderSettings(SourceType.Commons, name = "Commons", id = "c", priority = 2)
        val archive = ProviderSettings(SourceType.Archive, name = "Archive", id = "r")

        val pinnedA = listOf(builtin, archive, addon).setPriorityPinned("a", true)
        assertEquals(listOf("a", "c", "r"), pinnedA.orderedForLossless().map { it.id })

        val movedArchiveUp = pinnedA.moveUnified("r", -1)
        assertEquals(listOf("a", "r", "c"), movedArchiveUp.orderedForLossless().map { it.id })

        val movedArchiveTop = movedArchiveUp.moveUnified("r", -1)
        assertEquals(listOf("r", "a", "c"), movedArchiveTop.orderedForLossless().map { it.id })
        assertTrue(movedArchiveTop.first { it.id == "r" }.priorityPinned)
    }

    @Test fun bestQualityPicksHiResOverFasterCdAndReportsSkippedSources() = runBlocking {
        val cdHit = PreparedFlac(
            "https://cd.example/s.flac",
            byteArrayOf(),
            1,
            "CdSource",
            info = FlacInfo(44_100, 16, 1000L, codec = "FLAC"),
        )
        val hiResHit = PreparedFlac(
            "https://hr.example/s.flac",
            byteArrayOf(),
            1,
            "HiResSource",
            info = FlacInfo(96_000, 24, 1000L, codec = "FLAC"),
        )
        val skipped = object : FlacProvider {
            override val name = "WiredOnly"
            override val skipReason = "Requires wired, USB, or HDMI lossless output"
            override val usable = false
            override suspend fun lookup(song: MediaMetadata, allowed: () -> Boolean): PreparedFlac? = null
        }
        val fastCd = object : FlacProvider {
            override val name = "CdSource"
            override val tier = 1
            override val explicitRank = 0
            override suspend fun lookup(song: MediaMetadata, allowed: () -> Boolean): PreparedFlac = cdHit
        }
        val slowerHiRes = object : FlacProvider {
            override val name = "HiResSource"
            override val tier = 1
            override val explicitRank = 1
            override suspend fun lookup(song: MediaMetadata, allowed: () -> Boolean): PreparedFlac {
                delay(50)
                return hiResHit
            }
        }
        val search = FlacSearch(
            providers = listOf(skipped, fastCd, slowerHiRes),
            staggerMs = 5,
            qualityGraceMs = 400,
            selectionMode = LosslessSelectionMode.BestQuality,
        )
        val result = withTimeout(1500) { search.find(song, { true }, false) { _, _ -> } }
        assertEquals("HiResSource", result.audio?.provider)
        assertTrue(result.skippedSources.any { it.contains("WiredOnly") })
        assertEquals(SourceHealthState.Skipped, search.healthSnapshots.value["WiredOnly"]?.state)
    }

    @Test fun proxyEndpointParserAndManifestMetadataWork() {
        val http = parseProxyEndpoint("127.0.0.1:7890")
        assertNotNull(http)
        assertNull(http?.first)
        assertEquals("127.0.0.1" to 7890, http?.second)

        val socks = parseProxyEndpoint("socks5://proxy.local:1080")
        assertEquals(java.net.Proxy.Type.SOCKS, socks?.first)
        assertEquals("proxy.local" to 1080, socks?.second)

        val ipv6 = parseProxyEndpoint("[::1]:8080")
        assertEquals("::1" to 8080, ipv6?.second)

        assertNull(parseProxyEndpoint("bad-host"))
        assertNull(parseProxyEndpoint("host:99999"))

        val manifest = parseAddonManifest(
            Json.parseToJsonElement(
                """
                {
                  "name": "Hi-Res Bridge",
                  "version": "2.0.0",
                  "resources": ["search", "stream"],
                  "formats": ["flac", "alac"],
                  "capabilities": ["Lossless", "Hi-Res"]
                }
                """.trimIndent(),
            ).jsonObject,
            "bridge.example",
        )
        assertEquals(listOf("FLAC", "ALAC"), manifest.formats)
        assertEquals(listOf("Lossless", "Hi-Res"), manifest.capabilities)
    }

    @Test fun jsModulePackParsesModulesAndRunsInQuickJsSandbox() = runBlocking {
        val packJson = Json.parseToJsonElement(
            """
            {
              "id": "art.example.pack",
              "name": "Example Pack",
              "version": "1.7.0",
              "allowDownloads": 1,
              "category:music": [
                {
                  "id": "mod-1",
                  "name": "Demo Lossless",
                  "author": "Dev",
                  "version": "0.6.0",
                  "type": "MODULE",
                  "download": "modules/demo.js",
                  "tags": ["lossless", "flac", "hi-res"]
                }
              ]
            }
            """.trimIndent(),
        ).jsonObject
        val url = normalizeExtensionUrl("https://raw.githubusercontent.com/example/repo/main/manifest.json")!!
        val pack = parseJsModulePack(packJson, url)
        assertNotNull(pack)
        assertEquals(1, pack!!.modules.size)
        assertEquals("https://raw.githubusercontent.com/example/repo/main/modules/demo.js", pack.modules.first().downloadUrl)
        assertEquals(listOf("FLAC"), pack.modules.first().formats)
        assertEquals(listOf("Lossless", "Hi-Res"), pack.modules.first().capabilities)

        val script = """
            module.exports = {
              async searchTracks(q, limit, ctx) {
                var p = new URLSearchParams({ q: q, q2: ctx.settings.quality || '' });
                var u = new URL('https://example.org/api?' + p.toString());
                var h = new Headers({ 'X-Test': 'ok' });
                return { tracks: [{ id: btoa(q), title: 'Kesariya', artist: 'Arijit Singh', duration: 268, format: 'flac', extra: u.searchParams.get('q2'), hdr: h.get('x-test'), lim: limit }] };
              },
              async getTrackStreamUrl(id, quality) {
                return { streamUrl: 'https://example.org/' + atob(id) + '.flac?q=' + quality };
              }
            }
        """.trimIndent()
        val searchRes = JsModuleSandbox.invokeSearch(
            script = script,
            query = "Kesariya",
            limit = 10,
            settings = mapOf("quality" to "hires"),
            allowInsecureLocal = false,
            proxy = null,
        )
        assertTrue(searchRes.toString().contains("Kesariya"))
        assertTrue(searchRes.toString().contains("\"extra\":\"hires\""))
        assertTrue(searchRes.toString().contains("\"hdr\":\"ok\""))
        assertTrue(searchRes.toString().contains("\"lim\":10"))

        val twoArgScript = """
            module.exports = {
              async searchTracks(q, limit) {
                return [{ id: '1', title: q, limit: limit }];
              }
            }
        """.trimIndent()
        val twoArgRes = JsModuleSandbox.invokeSearch(
            script = twoArgScript,
            query = "Test",
            limit = 7,
            settings = emptyMap(),
            allowInsecureLocal = false,
            proxy = null,
        )
        assertTrue(twoArgRes.toString().contains("\"limit\":7"))

        val streamRes = JsModuleSandbox.invokeStream(
            script = script,
            trackId = "S2VzYXJpeWE=",
            quality = "HI_RES",
            settings = emptyMap(),
            allowInsecureLocal = false,
            proxy = null,
        )
        assertTrue(streamRes.toString().contains("https://example.org/Kesariya.flac?q=HI_RES"))
    }

    @Test fun jsModuleSandboxHandlesConcurrentCallsSafely() = runBlocking {
        val script = """
            module.exports = {
              async searchTracks(q, limit) {
                return [{ id: String(limit), title: q }];
              }
            }
        """.trimIndent()
        val results = coroutineScope {
            (1..16).map { i ->
                async(Dispatchers.Default) {
                    JsModuleSandbox.invokeSearch(
                        script = script,
                        query = "Track$i",
                        limit = i,
                        settings = emptyMap(),
                        allowInsecureLocal = false,
                        proxy = null,
                    ).toString()
                }
            }.awaitAll()
        }
        results.forEachIndexed { idx, out ->
            assertTrue(out.contains("Track${idx + 1}"))
        }
    }

    @Test fun modulesOpeningAndClosingTogetherAllAnswer() = runBlocking {
        val script = "module.exports = { async searchTracks(q, limit) { return [{ id: String(limit), title: q }]; } }"
        val failures = java.util.concurrent.ConcurrentLinkedQueue<String>()
        coroutineScope {
            repeat(3) { lane ->
                launch(Dispatchers.Default) {
                    repeat(1_500) { i ->
                        runCatching { JsModuleSandbox.invokeSearch(script, "Track$lane-$i", i, emptyMap(), false, null) }
                            .onFailure { failures += it.message.orEmpty() }
                    }
                }
            }
        }
        assertEquals(emptyList<String>(), failures.toList())
    }

    @Test fun pinnedPrioritySourceGetsHeadStartAndUnusableSourceIsSkippedWithoutMissCache() = runBlocking {
        val hit = PreparedFlac("https://addon.example/s.flac", byteArrayOf(), 1, "PriorityAddon")
        var unusableCalls = 0
        var fallbackCalls = 0
        val unusable = object : FlacProvider {
            override val name = "WiredOnly"
            override val tier = 0
            override val usable = false
            override val skipReason = "Requires wired, USB, or HDMI lossless output"
            override suspend fun lookup(song: MediaMetadata, allowed: () -> Boolean): PreparedFlac? {
                unusableCalls++
                return null
            }
        }
        val priority = object : FlacProvider {
            override val name = "PriorityAddon"
            override val tier = 0
            override suspend fun lookup(song: MediaMetadata, allowed: () -> Boolean): PreparedFlac {
                delay(40)
                return hit
            }
        }
        val fallback = object : FlacProvider {
            override val name = "BuiltIn"
            override val tier = 2
            override suspend fun lookup(song: MediaMetadata, allowed: () -> Boolean): PreparedFlac? {
                fallbackCalls++
                return PreparedFlac("https://builtin.example/s.flac", byteArrayOf(), 1, "BuiltIn")
            }
        }
        val search = FlacSearch(listOf(fallback, unusable, priority), staggerMs = 5, priorityHeadStartMs = 200)
        val result = withTimeout(1000) { search.find(song, { true }, false) { _, _ -> } }
        assertNotNull(result.audio)
        assertEquals("PriorityAddon", result.audio?.provider)
        assertEquals(0, unusableCalls)
        assertEquals(0, fallbackCalls)
    }
}
