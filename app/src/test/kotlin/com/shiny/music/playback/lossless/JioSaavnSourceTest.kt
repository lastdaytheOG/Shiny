package com.shiny.music.playback.lossless

import com.shiny.music.models.MediaMetadata
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer

class JioSaavnSourceTest {
    private fun box(type: String, payload: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(ByteBuffer.allocate(4).putInt(8 + payload.size).array())
        out.write(type.toByteArray(Charsets.US_ASCII))
        out.write(payload)
        return out.toByteArray()
    }

    private fun sampleAacMp4(rate: Int, durationSec: Int, entryType: String = "mp4a"): ByteArray {
        val ftyp = box("ftyp", "M4A \u0000\u0000\u0000\u0000M4A mp42".toByteArray(Charsets.ISO_8859_1))
        val mdhd = box(
            "mdhd",
            ByteBuffer.allocate(24)
                .putInt(0)
                .putInt(0).putInt(0)
                .putInt(1000)
                .putInt(durationSec * 1000)
                .putInt(0)
                .array(),
        )
        val entryHeader = ByteBuffer.allocate(28)
            .put(ByteArray(6))
            .putShort(1)
            .put(ByteArray(8))
            .putShort(2)
            .putShort(16)
            .putInt(0)
            .putInt(rate shl 16)
            .array()
        val entry = box(entryType, entryHeader)
        val stsd = box("stsd", ByteBuffer.allocate(8).putInt(0).putInt(1).array() + entry)
        val moov = box("moov", box("trak", box("mdia", mdhd + box("minf", box("stbl", stsd)))))
        return ftyp + moov
    }

    @Test fun decryptsRealSaavnCiphertextTo320KbpsHttpsUrl() {
        val cipher = "ID2ieOjCrwfgWvL5sXl4B1ImC5QfbsDyryhkSYK5IH2E7FCO52VR6yhNbcEbes5iCcja4+W8xhE0SwtCJToN4Bw7tS9a8Gtq"
        assertEquals(
            "https://aac.saavncdn.com/871/c2febd353f3a076a406fa37510f31f9f_320.mp4",
            decryptSaavnUrl(cipher),
        )
        assertNull(decryptSaavnUrl("not-base64!!!"))
    }

    private fun song(title: String, vararg artists: String, seconds: Int = 200) =
        MediaMetadata("yt", title, artists.map { MediaMetadata.Artist(null, it) }, seconds)

    private fun row(id: String, title: String, artist: String, seconds: Int) =
        """{"id":"$id","type":"song","title":"$title","more_info":{"duration":"$seconds","320kbps":"true",
            "encrypted_media_url":"$id","rights":{"code":"0"},"artistMap":{"primary_artists":[{"name":"$artist"}]}}}"""

    private fun rows(vararg items: String) = Json.parseToJsonElement(items.joinToString(",", "[", "]")).jsonArray

    @Test fun looksDeeperWhenTheFirstSearchFindsNothing() {
        assertEquals(
            listOf(SaavnQuery("Pal Pal Dil Ke Paas Kishore Kumar", 10), SaavnQuery("Pal Pal Dil Ke Paas", 40)),
            saavnQueries(song("Pal Pal Dil Ke Paas (from Blackmail)", "Kishore Kumar")),
        )
        val others = Array(38) { row("other$it", "Pal Pal", "Someone $it", 200) }
        val found = rankSaavnCandidates(
            rows(*others, row("right", "Pal Pal Dil Ke Paas", "Kishore Kumar", 201)),
            Recording.of(song("Pal Pal Dil Ke Paas", "Kishore Kumar")),
        )
        assertEquals(listOf("right"), found.map { it.id })
    }

    @Test fun aWrongListedLengthIsTriedLastAndTheFileStillDecides() {
        val target = Recording.of(song("Wish You Were Here", "Pink Floyd", seconds = 335))
        val found = rankSaavnCandidates(
            rows(
                row("listedWrong", "Wish You Were Here", "Pink Floyd", 330),
                row("tooFar", "Wish You Were Here", "Pink Floyd", 324),
                row("cover", "Wish You Were Here", "Someone Else", 335),
                row("live", "Wish You Were Here (Live)", "Pink Floyd", 335),
                row("listedRight", "Wish You Were Here", "Pink Floyd", 334),
            ),
            target,
        )
        assertEquals(listOf("listedRight", "listedWrong"), found.map { it.id })
        assertNotNull(FlacInfo.aacFromMp4Prefix(sampleAacMp4(44_100, 335), 335))
        assertNull(FlacInfo.aacFromMp4Prefix(sampleAacMp4(44_100, 330), 335))
    }

    @Test fun sureMatchesFromEverySearchComeBeforeDoubtfulOnes() = runBlocking {
        val asked = song("O Mere Dil Ke Chain", "Kishore Kumar", seconds = 274)
        val target = Recording.of(asked)
        val first = rows(row("doubtful", "O Mere Dil Ke Chain", "Kishore Kumar", 278))
        val second = rows(row("sure", "O Mere Dil Ke Chain", "Kishore Kumar", 273))
        val opened = mutableListOf<String>()
        suspend fun play(deeper: JsonArray?, works: Set<String>): String? {
            opened.clear()
            return firstPlayable(saavnQueries(asked), target, { true }, { if (it.count == 10) first else deeper }) {
                opened += it.id
                if (it.id !in works) throw java.io.IOException()
                it.id
            }
        }
        assertEquals("sure", play(second, setOf("sure", "doubtful")))
        assertEquals(listOf("sure"), opened)
        assertEquals("doubtful", play(second, setOf("doubtful")))
        assertEquals(listOf("sure", "doubtful"), opened)
        assertEquals("doubtful", play(null, setOf("doubtful")))
        assertNull(play(first, emptySet()))
        assertEquals(listOf("doubtful"), opened)
    }

    @Test fun aSkippedSongStopsSearching() = runBlocking {
        val asked = song("Kesariya", "Arijit Singh")
        var searches = 0
        val none = firstPlayable(saavnQueries(asked), Recording.of(asked), { searches < 1 }, { searches++; null }) { it.id }
        assertNull(none)
        assertEquals(1, searches)
    }

    @Test fun movieNameInBracketsDoesNotHideTheSong() {
        val target = Recording.of(song("Humsafar (Movie: Saiyaara)", "Sachet Tandon", seconds = 323))
        assertEquals(1, rankSaavnCandidates(rows(row("a", "Humsafar", "Sachet Tandon", 322)), target).size)
        assertEquals("Humsafar (Movie Version)", Recording.clean("Humsafar (Movie Version)"))
    }

    @Test fun titlesWrittenInTwoScriptsMatchTheRomanOne() {
        val twice = song("まつり - Matsuri", "Fujii Kaze", seconds = 226)
        assertEquals("Matsuri", Recording.romanized(twice.title))
        assertEquals(listOf("まつり - Matsuri Fujii Kaze", "Matsuri Fujii Kaze", "まつり - Matsuri"), saavnQueries(twice).map { it.text })
        val match = rows(row("a", "Matsuri", "Fujii Kaze", 225))
        assertEquals(1, rankSaavnCandidates(match, Recording.of(twice)).size)
        assertNull(Recording.romanized("Kesariya - Lofi"))
        assertNull(Recording.romanized("花 - Hana (Live)"))
        assertNull(Recording.romanized("花 - Live"))
        assertNull(Recording.romanized("केसरिया"))
    }

    @Test fun unescapesHtmlEntitiesAndChecksHosts() {
        assertEquals("Don't \"Stop\" & Go", unescapeSaavnHtml("Don&#039;t &quot;Stop&quot; &amp; Go"))
        assertTrue(saavnHost("aac.saavncdn.com"))
        assertTrue(saavnHost("saavncdn.com"))
        assertTrue(!saavnHost("evil-saavncdn.com"))
    }

    @Test fun ranksStudioMatchAboveCoverAndRejectsLowBitrateOrRestricted() {
        val target = Recording.of(
            MediaMetadata(
                "yt",
                "Kesariya",
                listOf(MediaMetadata.Artist(null, "Arijit Singh")),
                268,
                album = MediaMetadata.Album("alb", "Brahmastra"),
            ),
        )
        val results = Json.parseToJsonElement(
            """
            [
              {
                "id": "low",
                "type": "song",
                "title": "Kesariya",
                "play_count": "99999999",
                "more_info": {
                  "album": "Brahmastra",
                  "duration": "268",
                  "320kbps": "false",
                  "encrypted_media_url": "AAA",
                  "rights": {"code": "0"},
                  "artistMap": {"primary_artists": [{"name": "Arijit Singh"}]}
                }
              },
              {
                "id": "restricted",
                "type": "song",
                "title": "Kesariya",
                "play_count": "99999999",
                "more_info": {
                  "album": "Brahmastra",
                  "duration": "268",
                  "320kbps": "true",
                  "encrypted_media_url": "BBB",
                  "rights": {"code": "1"},
                  "artistMap": {"primary_artists": [{"name": "Arijit Singh"}]}
                }
              },
              {
                "id": "compilation",
                "type": "song",
                "title": "Kesariya",
                "play_count": "5000",
                "more_info": {
                  "album": "Best Hits 2024",
                  "duration": "268",
                  "320kbps": "true",
                  "encrypted_media_url": "CCC",
                  "rights": {"code": "0"},
                  "artistMap": {"primary_artists": [{"name": "Arijit Singh"}]}
                }
              },
              {
                "id": "studio",
                "type": "song",
                "title": "Kesariya",
                "play_count": "215000000",
                "more_info": {
                  "album": "Brahmastra",
                  "duration": "268",
                  "320kbps": "true",
                  "encrypted_media_url": "DDD",
                  "rights": {"code": "0"},
                  "artistMap": {"primary_artists": [{"name": "Pritam"}, {"name": "Arijit Singh"}]}
                }
              },
              {
                "id": "remix",
                "type": "song",
                "title": "Kesariya (Remix)",
                "play_count": "1000",
                "more_info": {
                  "album": "Brahmastra",
                  "duration": "268",
                  "320kbps": "true",
                  "encrypted_media_url": "EEE",
                  "rights": {"code": "0"},
                  "artistMap": {"primary_artists": [{"name": "Arijit Singh"}]}
                }
              }
            ]
            """.trimIndent(),
        ).jsonArray

        val ranked = rankSaavnCandidates(results, target)
        assertEquals(listOf("studio", "compilation"), ranked.map { it.id })
    }

    @Test fun parsesAacMp4PrefixAndRejectsWrongDurationOrCodec() {
        val valid = sampleAacMp4(rate = 44_100, durationSec = 268)
        val info = FlacInfo.aacFromMp4Prefix(valid, 268)
        assertNotNull(info)
        assertEquals("AAC", info?.codec)
        assertEquals(44_100, info?.rate)
        assertEquals(0, info?.bits)
        assertNull(FlacInfo.aacFromMp4Prefix(valid, 200))
        assertNull(FlacInfo.aacFromMp4Prefix(sampleAacMp4(44_100, 268, entryType = "alac"), 268))
        assertNull(FlacInfo.parseAny(valid, 268, acceptAlac = true))
    }
}
