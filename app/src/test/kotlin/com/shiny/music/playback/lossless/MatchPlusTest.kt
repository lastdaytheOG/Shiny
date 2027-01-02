package com.shiny.music.playback.lossless

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class MatchPlusTest {
    @Test fun priorComparisonCases() {
        val samples = checkNotNull(javaClass.getResourceAsStream("/recording-samples.tsv"))
            .bufferedReader().use { it.readLines() }
        assertEquals(24, samples.size)
        samples.forEach { line ->
            val row = line.split('\t')
            val target = Recording.of(row[2], row[3], 220, "Blue Sky", "USABC2400001", row[9].toBooleanStrictOrNull())
            val other = Recording.of(row[4], row[5], row[6].toInt(), row[7], row[8], row[10].toBooleanStrictOrNull())
            assertEquals(row.first(), row[1] == "1", target.catalogueRank(other) != null)
        }
    }

    @Test fun generatedRecordingPairs() {
        repeat(100) { index ->
            val title = "Neon Horizon $index"
            val artist = "Asha $index"
            val album = "Film $index"
            val code = "INABC" + index.toString().padStart(7, '0')
            val original = Recording.of(title, "$artist;Composer", 190, album, code, true)
            val variants = listOf(
                Recording.of(title, artist, 190, album),
                Recording.of(title.uppercase(), artist, 191, album, code, true),
                Recording.of(title, artist, 189),
                Recording.of(title, "Other Singer;Composer", 190, album),
                Recording.of(title, artist, 190, album, code, false),
                Recording.of("$title (Live)", artist, 190, album, code),
                Recording.of(title, artist, 190, album, "INXYZ1234567"),
                Recording.of(title, artist, 250, album)
            )
            variants.forEachIndexed { position, variant ->
                assertEquals("$index / $position", position < 3, original.catalogueRank(variant) != null)
            }
        }
    }

    @Test fun vocalistAndAdvisoryWinOverSharedComposer() {
        val payload = Json.parseToJsonElement("""{"title":"Northern Sky","explicit_content":"1","artists":[
            {"name":"Neel","role":"composer"},{"name":"Anu","role":"singer"}]}""").jsonObject
        val row = payload.addonRecording(187)
        assertEquals("anu", row.artist)
        assertEquals(true, row.explicit)
        assertNull(Recording.of("Northern Sky", "Neel", 187).catalogueRank(row))
        assertNull(Recording.of("Northern Sky", "Anu", 187, explicit = false).catalogueRank(row))
    }

    @Test fun conflictingEditionsRequireAChoice() {
        val first = Recording.of("Ocean", "Veda", 199, "First", "INABC1234567")
        val second = first.copy(isrc = "INABC1234568")
        assertTrue(uncertain(listOf(IdentityEvidence(first, 10), IdentityEvidence(second, 12))))
        assertFalse(uncertain(listOf(IdentityEvidence(first, 0), IdentityEvidence(second, 18))))
        assertFalse(uncertain(listOf(IdentityEvidence(first, 10), IdentityEvidence(first, 10))))
    }

    @Test fun compilationCopiesAreTheSameRecording() {
        val film = Recording.of("Ocean", "Veda;Ravi", 262, "Ocean Film")
        val best = Recording.of("Ocean", "Ravi;Veda", 261, "Best of Ravi")
        val monsoon = Recording.of("Ocean", "Veda", 263, "Monsoon Hits")
        assertFalse(uncertain(listOf(film, best, monsoon).map { IdentityEvidence(it, 17) }))
    }

    @Test fun differentSingersLengthsAndRemastersStillCompete() {
        val film = Recording.of("Ocean", "Veda", 262, "Ocean Film")
        val others = listOf(
            Recording.of("Ocean", "Kabir", 262, "Covers"),
            Recording.of("Ocean", "Veda", 268, "Live Nights"),
            film.copy(album = "Ocean Again", remaster = true),
        )
        others.forEach { assertTrue(uncertain(listOf(IdentityEvidence(film, 17), IdentityEvidence(it, 18)))) }
    }

    @Test fun conflictStopsFallback() = runBlocking {
        var count = 0
        try {
            verifyBatches(listOf(listOf("one"), listOf("two")), { true }, {
                count++
                it
            }, { it }) { throw AmbiguousRecording() }
        } catch (_: AmbiguousRecording) {
            assertEquals(1, count)
            return@runBlocking
        }
        fail()
    }

    @Test fun suppliedSaavnLinksStayOnProviderAndRespectRights() {
        fun rows(rights: Int, host: String) = Json.parseToJsonElement("""[{"id":"id","type":"song",
            "title":"Morning","more_info":{"duration":205,"rights":{"code":$rights},
            "artistMap":{"primary_artists":[{"name":"Veda","role":"singer"}]},
            "downloadUrl":[{"quality":"160kbps","url":"https://$host/file.mp4"}]}}]""").jsonArray
        val target = Recording.of("Morning", "Veda", 205)
        assertEquals("https://aac.saavncdn.com/file.mp4", rankSaavnCandidates(rows(0, "aac.saavncdn.com"), target).single().direct)
        assertTrue(rankSaavnCandidates(rows(1, "aac.saavncdn.com"), target).isEmpty())
        assertTrue(rankSaavnCandidates(rows(0, "saavncdn.com.invalid"), target).isEmpty())
    }

    @Test fun githubLocations() {
        val repo = "https://github.com/example/collection"
        val raw = "https://raw.githubusercontent.com/example/collection"
        assertEquals("$raw/HEAD/manifest.json", normalizeExtensionUrl(repo).toString())
        assertEquals("$raw/main/modules/manifest.json", normalizeExtensionUrl("$repo/tree/main/modules").toString())
        assertEquals("$raw/main/song.js", normalizeExtensionUrl("$repo/blob/main/song.js?raw=1#L2").toString())
        assertEquals("$raw/refs/heads/main/song.js", normalizeExtensionUrl("$repo/raw/refs/heads/main/song.js").toString())
        assertEquals("$raw/main/custom.json", normalizeAddonManifestUrl("$raw/main/custom.json").toString())
        assertEquals("$repo/releases/download/v2/list.json", normalizeExtensionUrl("$repo/releases/download/v2/list.json").toString())
        assertNull(normalizeExtensionUrl("$repo/issues/1"))
        assertNull(normalizeExtensionUrl("https://name:secret@github.com/example/collection"))
        assertNull(normalizeExtensionUrl("http://github.com/example/collection"))
    }

    @Test fun nestedPackLinks() {
        val manifest = checkNotNull(normalizeExtensionUrl("https://github.com/example/collection/blob/main/packs/list.json"))
        val payload = Json.parseToJsonElement("""{"modules":[
            {"name":"Relative","download":"../first.js"},
            {"name":"External","url":"https://github.com/example/second/blob/stable/module.js"},
            {"name":"Invalid","url":"http://example.org/third.js"}]}""").jsonObject
        val pack = checkNotNull(parseJsModulePack(payload, manifest))
        assertEquals(listOf("https://raw.githubusercontent.com/example/collection/main/first.js",
            "https://raw.githubusercontent.com/example/second/stable/module.js"), pack.modules.map { it.downloadUrl })
    }

    @Test fun nestedCatalogueAndCodecHints() {
        val payload = Json.parseToJsonElement("""{"response":{"data":{"songs":{"items":[
            {"song_id":"abc","title":"Summer","artist_name":"Mira","length_ms":177000,"album_name":"Dream"}
        ]}}}}""")
        val row = extractAddonRows(payload).single().jsonObject
        assertEquals("abc", row.providerTrackId())
        assertEquals(Recording.of("Summer", "Mira", 177, "Dream"), row.addonRecording(row.extractDurationSeconds()!!))
        assertTrue("audio/mp4; codecs=mp4a.40.2".aacLabel())
        assertTrue("AAC-LC".aacLabel())
        assertFalse("mp3".aacLabel())
        assertFalse("ALAC".aacLabel())
    }
}
