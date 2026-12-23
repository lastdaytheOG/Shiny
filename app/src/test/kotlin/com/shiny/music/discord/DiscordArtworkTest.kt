package com.shiny.music.discord

import com.shiny.music.db.entities.ArtistEntity
import com.shiny.music.db.entities.Song
import com.shiny.music.db.entities.SongEntity
import com.shiny.music.utils.discordSongActivity
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.IOException

class DiscordArtworkTest {
    private val track = "https://lh3.googleusercontent.com/track=w512-h512"
    private val album = "https://lh3.googleusercontent.com/album"
    private val cached = "https://i.ytimg.com/vi/abcdefghijk/hqdefault.jpg"

    @Test fun validatesDiscordMediaPaths() {
        val path = "external/proxy-id/https/i.ytimg.com/vi/abcdefghijk/hqdefault.jpg"
        assertEquals("mp:$path", DiscordArtAssets.mediaImage(path))
        assertNull(DiscordArtAssets.mediaImage(null))
        assertNull(DiscordArtAssets.mediaImage("file:///cover.jpg"))
        assertNull(DiscordArtAssets.mediaImage("external/"))
    }

    @Test fun prefersTrackAndReusesValidatedCovers() = runBlocking {
        val checks = mutableListOf<String>()
        val resolver = DiscordArtwork(available = { checks.add(it) })
        for (url in listOf(track, album, track)) {
            assertEquals(url, resolver.resolve("id", false, url, album, cached))
        }
        assertEquals(listOf(track, album), checks)
    }

    @Test fun failedTrackFallsBackAndRecovers() = runBlocking {
        var now = 0L
        val resolver = DiscordArtwork(available = {
            if (it == track && now == 0L) throw IOException()
            true
        }, clock = { now })
        assertEquals(album, resolver.resolve("id", false, track, album, cached))
        now = 61_000L
        assertEquals(track, resolver.resolve("id", false, track, album, cached))
    }

    @Test fun localPathsAndSensitiveLinksAreNeverSent() = runBlocking {
        val resolver = DiscordArtwork(available = { error("Unexpected request") })
        for (value in listOf(null, "file:///cover.jpg", "content://media/3", "http://127.0.0.1/",
            "https://i.ytimg.com.evil.example/cover", "https://i.ytimg.com/x?token=secret")) {
            assertEquals(DiscordArtwork.FALLBACK, resolver.resolve("abcdefghijk", true, value, null, null))
        }
    }

    @Test fun cachedThumbnailAndVideoFallback() = runBlocking {
        val resolver = DiscordArtwork(available = { it == cached })
        assertEquals(cached, resolver.resolve("local", true, null, null, cached))
        assertEquals(cached, resolver.resolve("abcdefghijk", false, null, null, null))
        assertEquals(DiscordArtwork.FALLBACK, resolver.resolve("id", false, track, album, null))
    }

    @Test fun rapidSkipsCancelOlderArtwork() = runBlocking {
        val waiting = CompletableDeferred<Unit>()
        val resolver = DiscordArtwork(available = {
            if (it != cached) waiting.await()
            true
        })
        val sent = mutableListOf<String>()
        for (url in listOf(track, album)) {
            val job = launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                sent += resolver.resolve("old", false, url, null, null)
            }
            job.cancelAndJoin()
        }
        sent += resolver.resolve("latest", false, cached, null, null)
        waiting.complete(Unit)
        assertEquals(listOf(cached), sent)
    }

    @Test fun activityKeepsMetadataAndPauseStateTogether() {
        val songs = listOf(
            Song(SongEntity("a", "First", duration = 120, thumbnailUrl = track), listOf(ArtistEntity("1", "Artist A"))),
            Song(SongEntity("b", "Second", duration = 180, thumbnailUrl = album), listOf(ArtistEntity("2", "Artist B"))),
        )
        for (song in listOf(songs[0], songs[1], songs[0])) {
            for (paused in listOf(false, true, false)) {
                val activity = discordSongActivity(song, song.song.thumbnailUrl!!, 5000L, paused, 10000L, emptyList())
                assertEquals(song.title, activity.details)
                assertEquals(song.artists.first().name, activity.state)
                assertEquals(song.song.thumbnailUrl, activity.assets.largeImage)
                if (paused) {
                    assertEquals("Paused", activity.assets.largeText)
                    assertNull(activity.timestamps.startMs)
                    assertNull(activity.timestamps.endMs)
                } else {
                    assertEquals(5000L, activity.timestamps.startMs)
                    assertEquals(5000L + song.song.duration * 1000L, activity.timestamps.endMs)
                }
            }
        }
    }
}
