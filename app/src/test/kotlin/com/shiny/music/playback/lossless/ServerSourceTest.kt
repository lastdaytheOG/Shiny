package com.shiny.music.playback.lossless

import com.shiny.music.models.MediaMetadata
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.*
import org.junit.Test

class ServerSourceTest {
    private val song = MediaMetadata("x", """Kesariya (From "Brahmastra") [HD]""",
        listOf(MediaMetadata.Artist(null, "Pritam"), MediaMetadata.Artist(null, "Arijit Singh")), 268,
        album = MediaMetadata.Album("album", "Brahmastra"), isrc = "IN-A12-22-00001")
    private val target = Recording.of(song)
    private fun server(type: SourceType) = ServerSource(ProviderSettings(type, endpoint = "https://example.test:8443/music",
        user = "listener", secret = "private"))
    private fun json(s: String) = Json.parseToJsonElement(s).jsonObject

    @Test fun matchingUsesCodesArtistsVersionsAndAlbum() {
        assertTrue(target.matches(Recording.of("Different spelling", "Someone", 268, isrc = "INA122200001")))
        assertFalse(target.matches(Recording.of("Kesariya", "Pritam", 268, isrc = "INA122200002")))
        assertFalse(target.matches(Recording.of("Kesariya", "Pritam", 271, isrc = "INA122200001")))
        for (tag in listOf("(Official Audio)", "(Official Video)", "(Official Lyric Video)", "ft. X", "- T-Series")) {
            assertTrue(tag, target.matches(Recording.of("Kesariya $tag", "Arijit Singh", 268)))
        }
        assertFalse(target.matches(Recording.of("Kesariya (Live)", "Arijit Singh", 268)))
        val album = Recording.of("Kesariya", "Arijit Singh", 269, "Brahmastra")
        assertTrue(target.score(album)!! < target.score(album.copy(album = "compilation", seconds = 268))!!)
    }

    @Test fun subsonicChecksStatusAndRequestsRawOriginal() {
        val source = server(SourceType.Subsonic)
        val response = json("""{"subsonic-response":{"status":"ok","searchResult3":{"song":[
            {"id":"first","title":"Kesariya","artist":"Arijit Singh","duration":269,"suffix":"flac"},
            {"id":"exact","isrc":"INA122200001","duration":268,"suffix":"flac"}]}}}""")
        assertEquals(listOf("exact", "first"), source.candidates(response, target))
        assertEquals("/music/rest/search3.view", source.query(song).encodedPath)
        assertFalse(source.query(song).toString().contains("private"))
        assertEquals("raw", source.media("first").queryParameter("format"))
        assertTrue(runCatching { source.candidates(json("""{"subsonic-response":{"status":"failed"}}"""), target) }.isFailure)
    }

    @Test fun jellyfinUsesTicksAndMultipleArtists() {
        val source = server(SourceType.Jellyfin)
        val response = json("""{"Items":[{"Id":"song","Name":"Kesariya","Container":"flac",
            "Artists":["Guest","Arijit Singh"],"RunTimeTicks":2680000000}]}""")
        assertEquals(listOf("song"), source.candidates(response, target))
        assertEquals("true", source.media("song").queryParameter("static"))
        assertEquals("/music/Audio/song/stream", source.media("song").encodedPath)
    }

    @Test fun customApiKeepsCredentialsAtConfiguredOrigin() {
        val source = server(SourceType.Api)
        assertEquals(listOf("Pritam", "Arijit Singh"), source.query(song).queryParameterValues("artist"))
        assertEquals("INA122200001", source.query(song).queryParameter("isrc"))
        assertEquals("example.test", source.media("/track.flac").host)
        for (url in listOf("http://example.test:8443/a", "//evil.test/x", "https://example.test/a", "https://user@example.test:8443/x")) {
            assertTrue(url, runCatching { source.media(url) }.isFailure)
        }
    }

    @Test fun alacRequiresValidConfigurationAndDuration() {
        val config = ByteArray(24)
        config[5] = 24
        config[9] = 2
        java.nio.ByteBuffer.wrap(config, 20, 4).putInt(96000)
        assertEquals(24, FlacInfo.alac(config, 96000, 268000000, 268)?.bits)
        assertNull(FlacInfo.alac(config, 44100, 268000000, 268))
        assertNull(FlacInfo.alac(config, 96000, 225000000, 268))
    }
}
