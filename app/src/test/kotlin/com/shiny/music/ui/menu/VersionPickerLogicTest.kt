package com.shiny.music.ui.menu

import com.music.innertube.models.Artist
import com.music.innertube.models.SongItem
import com.music.innertube.models.WatchEndpoint.WatchEndpointMusicSupportedConfigs.WatchEndpointMusicConfig.Companion.MUSIC_VIDEO_TYPE_ATV
import com.music.innertube.models.WatchEndpoint.WatchEndpointMusicSupportedConfigs.WatchEndpointMusicConfig.Companion.MUSIC_VIDEO_TYPE_OMV
import com.music.innertube.models.WatchEndpoint.WatchEndpointMusicSupportedConfigs.WatchEndpointMusicConfig.Companion.MUSIC_VIDEO_TYPE_PODCAST_EPISODE
import com.music.innertube.models.WatchEndpoint.WatchEndpointMusicSupportedConfigs.WatchEndpointMusicConfig.Companion.MUSIC_VIDEO_TYPE_UGC
import com.music.innertube.pages.SearchResult
import com.music.innertube.pages.SearchSummary
import com.music.innertube.pages.SearchSummaryPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionPickerLogicTest {

    private fun song(
        id: String,
        title: String,
        vararg artists: String,
        duration: Int? = 210,
        type: String? = MUSIC_VIDEO_TYPE_ATV,
    ) = SongItem(
        id = id,
        title = title,
        artists = artists.map { Artist(name = it, id = null) },
        duration = duration,
        musicVideoType = type,
        thumbnail = "https://example.com/$id.jpg",
    )

    private fun spec(
        title: String,
        artist: String,
        albumName: String? = null,
        durationSec: Int = 210,
        localOrigin: VersionOriginMeta? = null,
    ) = buildVersionQuerySpec(
        title = title,
        artist = artist,
        albumName = albumName,
        durationSec = durationSec,
        spotifyOrigin = null,
        localOrigin = localOrigin,
    )

    @Test
    fun `rejects different songs with the same title by unrelated artists`() {
        val current = song("id-adele", "Hello", "Adele", duration = 295)
        val s = spec(title = "Hello", artist = "Adele", durationSec = 295)

        val fetched = buildVersionFetchResult(
            spec = s,
            currentItem = current,
            songsPrimary = SearchResult(
                items = listOf(
                    current,
                    song("id-live", "Hello (Live at the Royal Albert Hall)", "Adele", duration = 310),
                    song("id-lionel", "Hello", "Lionel Richie", duration = 250),
                    song("id-solveig", "Hello", "Martin Solveig", "Dragonette", duration = 191),
                    song("id-beatles", "Hello, Goodbye", "The Beatles", duration = 207),
                    song("id-ep", "Hello Podcast Episode", "Adele", duration = 1800, type = MUSIC_VIDEO_TYPE_PODCAST_EPISODE),
                ),
            ),
            videosPrimary = SearchResult(
                items = listOf(
                    song("id-mv", "Adele - Hello (Official Music Video)", "AdeleVEVO", duration = 366, type = MUSIC_VIDEO_TYPE_OMV),
                    song("id-ugc", "Adele - Hello (Slowed + Reverb)", "Slowed Vibes", duration = 330, type = MUSIC_VIDEO_TYPE_UGC),
                ),
            ),
        )

        val ids = fetched.items.map { it.id }
        assertTrue("id-adele" in ids)
        assertTrue("id-live" in ids)
        assertTrue("id-mv" in ids)
        assertTrue("id-ugc" in ids)
        assertFalse("id-lionel" in ids)
        assertFalse("id-solveig" in ids)
        assertFalse("id-beatles" in ids)
        assertFalse("id-ep" in ids)
    }

    @Test
    fun `keeps single songs, year remasters, collaborations, and derivative edits`() {
        val current = song("cur", "Kesariya (From \"Brahmastra\")", "Pritam, Arijit Singh", duration = 268)
        val s = spec(title = current.title, artist = "Pritam, Arijit Singh", albumName = "Brahmastra", durationSec = 268)

        val fetched = buildVersionFetchResult(
            spec = s,
            currentItem = current,
            songsPrimary = SearchResult(
                items = listOf(
                    song("single-orig", "Kesariya", "Pritam", "Arijit Singh", duration = 268),
                    song("co-artist", "Kesariya (Acoustic)", "Arijit Singh", duration = 240),
                    song("dance-mix", "Kesariya - Dance Mix", "Pritam", "Arijit Singh", duration = 220),
                    song("lofi-unbracketed", "Kesariya Lofi", "Arijit Singh", duration = 250),
                    song("remaster-year", "Kesariya - 2024 Remaster", "Pritam", "Arijit Singh", duration = 268),
                    song("unrelated", "Kesariya", "Random Singer", duration = 260),
                ),
            ),
        )

        val ids = fetched.items.map { it.id }
        assertTrue("single-orig" in ids)
        assertTrue("co-artist" in ids)
        assertTrue("dance-mix" in ids)
        assertTrue("lofi-unbracketed" in ids)
        assertTrue("remaster-year" in ids)
        assertFalse("unrelated" in ids)
    }

    @Test
    fun `ranks songs by closest matching artist name before partial co-artists and channel uploads`() {
        val current = song("orig", "Blinding Lights", "The Weeknd", duration = 200)
        val s = spec(title = "Blinding Lights", artist = "The Weeknd", durationSec = 200)

        val exactSong = song("exact-song", "Blinding Lights", "The Weeknd", duration = 200, type = MUSIC_VIDEO_TYPE_ATV)
        val exactCollab = song("exact-collab", "Blinding Lights (with ROSALÍA)", "The Weeknd", "ROSALÍA", duration = 216, type = MUSIC_VIDEO_TYPE_ATV)
        val topicVariant = song("topic-song", "Blinding Lights (Instrumental)", "The Weeknd - Topic", duration = 200, type = MUSIC_VIDEO_TYPE_ATV)
        val officialMv = song("official-mv", "The Weeknd - Blinding Lights (Official Video)", "TheWeekndVEVO", duration = 262, type = MUSIC_VIDEO_TYPE_OMV)
        val channelUpload = song("channel-ugc", "The Weeknd - Blinding Lights (Slowed + Reverb)", "7clouds", duration = 230, type = MUSIC_VIDEO_TYPE_UGC)

        val fetched = buildVersionFetchResult(
            spec = s,
            currentItem = current,
            songsPrimary = SearchResult(items = listOf(channelUpload, officialMv, topicVariant, exactCollab, exactSong)),
        )

        val orderedIds = fetched.items.map { it.id }
        assertTrue(orderedIds.indexOf("exact-song") < orderedIds.indexOf("exact-collab"))
        assertTrue(orderedIds.indexOf("exact-collab") < orderedIds.indexOf("official-mv"))
        assertTrue(orderedIds.indexOf("official-mv") < orderedIds.indexOf("channel-ugc"))
    }

    @Test
    fun `multi-artist ranking puts full artist roster above single co-artist`() {
        val current = song("cur", "One Kiss", "Calvin Harris, Dua Lipa", duration = 214)
        val s = spec(title = "One Kiss", artist = "Calvin Harris, Dua Lipa", durationSec = 214)

        val fullRoster = song("full", "One Kiss", "Calvin Harris", "Dua Lipa", duration = 214)
        val primaryPlusExtra = song("extra", "One Kiss (Extended Mix)", "Calvin Harris", "Dua Lipa", "DJ Remixer", duration = 260)
        val secondaryOnly = song("dua-only", "One Kiss (Live)", "Dua Lipa", duration = 210)
        val uploadTitleOnly = song("ugc", "Calvin Harris & Dua Lipa - One Kiss (Slowed)", "Slowed Nation", duration = 240, type = MUSIC_VIDEO_TYPE_UGC)

        val fetched = buildVersionFetchResult(
            spec = s,
            currentItem = current,
            songsPrimary = SearchResult(items = listOf(uploadTitleOnly, secondaryOnly, primaryPlusExtra, fullRoster)),
        )

        assertEquals(
            listOf("cur", "full", "extra", "dua-only", "ugc"),
            fetched.items.map { it.id },
        )
    }

    @Test
    fun `reopening choose different version after selecting label video still finds real singles`() {
        // Simulates switching earlier to a music video whose metadata was "Artist - Title" & label uploader "T-Series"
        val pickedVideo = song(
            id = "mv-1",
            title = "Tum Hi Ho Full Video | Aashiqui 2",
            artists = arrayOf("T-Series"),
            duration = 262,
            type = MUSIC_VIDEO_TYPE_OMV,
        )
        val rememberedOrigin = VersionOriginMeta(
            title = "Tum Hi Ho",
            artist = "Arijit Singh",
            durationSec = 262,
        )
        val s = spec(
            title = pickedVideo.title,
            artist = "T-Series",
            durationSec = 262,
            localOrigin = rememberedOrigin,
        )

        val singleSong = song("single-1", "Tum Hi Ho", "Arijit Singh", duration = 262)
        val lofiSong = song("lofi-1", "Tum Hi Ho (Lofi Mix)", "Arijit Singh", duration = 240)
        val wrongSong = song("wrong-1", "Tum Hi Ho", "Random Artist", duration = 200)

        val fetched = buildVersionFetchResult(
            spec = s,
            currentItem = pickedVideo,
            songsPrimary = SearchResult(items = listOf(singleSong, lofiSong, wrongSong)),
        )

        val ids = fetched.items.map { it.id }
        assertTrue("single-1" in ids)
        assertTrue("lofi-1" in ids)
        assertFalse("wrong-1" in ids)
        assertEquals("single-1", fetched.items.first().id)
    }

    @Test
    fun `artist-dash title without saved origin parses artist and rescues official songs`() {
        val pickedVideo = song(
            id = "ugc-1",
            title = "Arijit Singh - Tum Hi Ho (Official Video) | Aashiqui 2",
            artists = arrayOf("T-Series"),
            duration = 262,
            type = MUSIC_VIDEO_TYPE_UGC,
        )
        val s = spec(title = pickedVideo.title, artist = "T-Series", durationSec = 262)

        assertTrue(s.baseRefTitle.equals("Tum Hi Ho", ignoreCase = true))
        assertTrue(s.expectedArtists.any { it.contains("Arijit Singh", ignoreCase = true) })

        val officialSingle = song("single-arijit", "Tum Hi Ho", "Arijit Singh", duration = 262)
        val wrongSong = song("wrong", "Tum Hi Ho", "Someone Else", duration = 250)

        val fetched = buildVersionFetchResult(
            spec = s,
            currentItem = pickedVideo,
            summary = SearchSummaryPage(
                summaries = listOf(SearchSummary("Songs", listOf(officialSingle, wrongSong))),
            ),
        )

        val ids = fetched.items.map { it.id }
        assertTrue("single-arijit" in ids)
        assertFalse("wrong" in ids)
    }

    @Test
    fun `short artist names do not cause substring false positives and bogus view counts are ignored`() {
        val current = song("cur-sia", "Chandelier", "Sia", "12M views", "3:36", duration = 216)
        val s = spec(title = "Chandelier", artist = "Sia, 12M views, 3:36", durationSec = 216)

        val legit = song("legit-sia", "Chandelier (Piano Version)", "Sia", duration = 240)
        val unrelatedSubstring = song("false-sia", "Chandelier", "Asian Beats", duration = 210)
        val extraWordTitle = song("false-title", "Chandelier Lights", "Sia", duration = 210)

        val fetched = buildVersionFetchResult(
            spec = s,
            currentItem = current,
            songsPrimary = SearchResult(items = listOf(legit, unrelatedSubstring, extraWordTitle)),
        )

        val ids = fetched.items.map { it.id }
        assertTrue("legit-sia" in ids)
        assertFalse("false-sia" in ids)
        assertFalse("false-title" in ids)
        assertEquals(listOf("Sia"), sanitizeArtists(current.artists).map { it.name })
    }

    @Test
    fun `unmatched consensus fallback rescues single when current item has uploader channel without title artist`() {
        val labelVideo = song(
            id = "label-mv",
            title = "Tum Hi Ho (Full Video)",
            artists = arrayOf("T-Series"),
            duration = 262,
            type = MUSIC_VIDEO_TYPE_OMV,
        )
        val s = spec(title = labelVideo.title, artist = "T-Series", durationSec = 262)
        val singleSong = song("official-song", "Tum Hi Ho", "Arijit Singh", duration = 262)
        val remixedByOfficial = song("official-slowed", "Tum Hi Ho (Slowed)", "Arijit Singh", duration = 280)
        val unrelatedArtist = song("other-song", "Tum Hi Ho", "Other Artist", duration = 262)

        val fetched = buildVersionFetchResult(
            spec = s,
            currentItem = labelVideo,
            songsPrimary = SearchResult(items = emptyList()),
            broadSongs = SearchResult(items = listOf(singleSong, remixedByOfficial, unrelatedArtist)),
            allowUnmatchedConsensusFallback = true,
        )

        val ids = fetched.items.map { it.id }
        assertTrue("official-song" in ids)
        assertTrue("official-slowed" in ids)
        assertFalse("other-song" in ids)
    }
}
