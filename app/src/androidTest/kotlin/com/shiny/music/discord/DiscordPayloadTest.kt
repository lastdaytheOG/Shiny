package com.shiny.music.discord

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.shiny.music.db.entities.ArtistEntity
import com.shiny.music.db.entities.Song
import com.shiny.music.db.entities.SongEntity
import com.shiny.music.utils.discordSongActivity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DiscordPayloadTest {
    @Test fun changesTrackAndClearsTimingOnPause() = runBlocking {
        val covers = DiscordArtwork(available = { true })
        for ((id, title, artist) in listOf(
            Triple("bpOSxM0rNPM", "Do I Wanna Know?", "Arctic Monkeys"),
            Triple("4NRXx6U8ABQ", "Blinding Lights", "The Weeknd"),
        )) {
            val song = Song(SongEntity(id, title, duration = 200), listOf(ArtistEntity(id, artist)))
            val image = covers.resolve(id, false, null, null, null)
            for (paused in listOf(false, true, false)) {
                val activity = discordSongActivity(song, image, 1200L, paused, 5000L, emptyList())
                val json = DiscordSocialPresenceClient.buildPresencePayload(activity)
                    .getJSONArray("activities").getJSONObject(0)
                assertEquals(title, json.getString("details"))
                assertEquals(artist, json.getString("state"))
                assertEquals("https://i.ytimg.com/vi/$id/hqdefault.jpg", json.getJSONObject("assets").getString("large_image"))
                assertEquals(!paused, json.has("timestamps"))
                if (paused) assertEquals("Paused", json.getJSONObject("assets").getString("large_text"))
            }
        }
    }

    @Test fun checksPublicCoversOnDevice() = runBlocking {
        assumeTrue(InstrumentationRegistry.getArguments().getString("checkCovers") == "true")
        val covers = DiscordArtwork()
        for (id in listOf("bpOSxM0rNPM", "4NRXx6U8ABQ")) {
            val image = covers.resolve(id, false, null, null, null)
            assertEquals("https://i.ytimg.com/vi/$id/hqdefault.jpg", image)
        }
        val fallback = covers.resolve("local", true, "content://media/3", null, null)
        assertEquals(DiscordArtwork.FALLBACK, fallback)
        assertFalse(fallback.contains("content:"))
    }
}
