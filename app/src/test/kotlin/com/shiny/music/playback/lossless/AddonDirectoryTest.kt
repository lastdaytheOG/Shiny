package com.shiny.music.playback.lossless

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.*
import org.junit.Test

class AddonDirectoryTest {
    @Test fun albumFilesRequireMatchingArtistDurationAndLicence() {
        val album = DirectoryAlbum.Albums
        val source = AlbumSource(album)
        val target = Recording.of(album.sample())
        val payload = """{"metadata":{"creator":"Nine Inch Nails","licenseurl":"https://creativecommons.org/licenses/by/4.0/"},
            "files":[{"name":"01_999999.flac","title":"999,999","length":"85.16"}]}"""
        fun match(text: String) = source.matchingFile(Json.parseToJsonElement(text).jsonObject, target)
        assertEquals("01_999999.flac", match(payload))
        assertNull(match(payload.replace("85.16", "123")))
        assertNull(match(payload.replace("Nine Inch Nails", "Cover band")))
        assertNull(match(payload.replace("creativecommons.org", "unverified.invalid")))
        assertNull(match(payload.replace("01_", "../")))
        assertNull(match(payload.replace("length", "private\":true,\"length")))
    }

    @Test fun netlabelCanMatchAnUntaggedTrackFromItsFilename() {
        val album = DirectoryAlbum.Labels
        val path = "Boogie_Belgique_-_01_-_Forever_and_Ever.flac"
        val item = Json.parseToJsonElement("""{"metadata":{"creator":"Boogie Belgique"},
            "files":[{"name":"$path","length":"350.09"}]}""").jsonObject
        assertEquals(path, AlbumSource(album).matchingFile(item, Recording.of(album.sample())))
    }

    @Test fun directorySourcesRoundTripWithoutUrlsOrCredentials() {
        for (entry in DirectoryAlbum.entries) {
            val config = ProviderSettings(entry.type)
            assertTrue(config.valid())
            val json = Json.encodeToString(ProviderSettings.serializer(), config)
            val restored = Json.decodeFromString(ProviderSettings.serializer(), json)
            assertEquals(entry, restored.directoryAlbum)
            assertEquals(config.id, restored.id)
            assertTrue(restored.endpoint.isEmpty())
        }
    }
}
