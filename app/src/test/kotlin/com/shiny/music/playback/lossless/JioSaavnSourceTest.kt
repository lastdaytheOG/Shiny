package com.shiny.music.playback.lossless

import com.shiny.music.models.MediaMetadata
import kotlinx.serialization.json.Json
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
