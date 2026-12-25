package com.shiny.music.playback.lossless

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class VerifiedRecordingsTest {
    @get:Rule val folder = TemporaryFolder()
    private val song = Recording.of("Cry For Me", "The Weeknd", 224)

    @Test fun remembersOnlyExactRecordingAcrossRestartsAndExpiresIt() {
        var now = System.currentTimeMillis()
        val cache = VerifiedRecordings(folder.root) { now }
        cache.write(song, "id_2")
        val reopened = VerifiedRecordings(folder.root) { now }
        assertEquals("id_2", reopened.read(song))
        assertNull(reopened.read(song.copy(artist = "other")))
        assertNull(reopened.read(song.copy(seconds = 223)))
        now += 7 * 86_400_000L
        assertEquals("id_2", reopened.read(song))
        now += 24 * 86_400_000L
        assertNull(reopened.read(song))
        reopened.write(song, "id_3")
        reopened.write(song, null)
        assertNull(reopened.read(song))
    }

    @Test fun missesAreForgottenAfterSixHours() {
        var now = System.currentTimeMillis()
        val misses = VerifiedRecordings(folder.root, VerifiedRecordings.KEEP_MISS_MS) { now }
        misses.write(song, "miss")
        now += 5 * 3_600_000L
        assertEquals("miss", misses.read(song))
        now += 2 * 3_600_000L
        assertNull(misses.read(song))
    }

    @Test fun titleOnlyResultsStillRequireArtistDurationAndFormat() {
        val rows = Json.parseToJsonElement("""[
            {"id":"wrong","title":"Cry For Me","artist":"TWICE","duration":224,"format":"flac"},
            {"id":"lossy","title":"Cry For Me","artist":"The Weeknd","duration":224,"format":"mp3"},
            {"id":"edited","title":"Cry For Me","artist":"The Weeknd","duration":200,"format":"flac"},
            {"id":"variant","title":"Cry For Me (live)","artist":"The Weeknd","duration":224,"format":"flac"},
            {"id":"backup","title":"Cry For Me","artist":"The Weeknd","duration":225,"format":"flac"},
            {"id":"best","title":"Cry For Me","artist":"The Weeknd","duration":224,"format":"FLAC"},
            {"id":"best","title":"Cry For Me","artist":"The Weeknd","duration":224,"format":"FLAC"}
        ]""").jsonArray
        val source = AddonSource(ProviderSettings(SourceType.Addon, name = "Addon", endpoint = "https://a.example/manifest.json"))
        assertEquals(listOf("best", "backup"), source.matchingCandidates(rows, song, allowAlac = false).map { it.id }.distinct())
    }
}
