package com.shiny.music.importer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistFilesTest {
    @Test
    fun `quoted cells may hold commas quotes and line breaks`() {
        assertEquals(
            listOf(listOf("a", "b,c", "d \"e\"\nf"), listOf("1", "2", "3")),
            CsvReader.rows("a,\"b,c\",\"d \"\"e\"\"\nf\"\r\n1,2,3\r\n\r\n"),
        )
        assertEquals(listOf(listOf("a", "b, c"), listOf("1", "2")), CsvReader.rows("\uFEFFa;b, c\n1;2"))
    }

    @Test
    fun `an exportify file is read by its headers`() {
        val text = "Track URI,Track Name,Album Name,Artist Name(s),Release Date,Duration (ms),Popularity,Explicit\n" +
            "spotify:track:190jyVPHYjAqEaOGmMzdyk,\"Beauty, And A Beat\",Believe,Justin Bieber;Nicki Minaj,2012,227986,70,true\n"
        val track = CsvTable.parse(text, "Road")!!.read().single().tracks.single()
        assertEquals("Beauty, And A Beat", track.title)
        assertEquals(listOf("Justin Bieber", "Nicki Minaj"), track.artists.map { it.name })
        assertEquals("Believe", track.album)
        assertEquals(227, track.seconds)
        assertEquals("190jyVPHYjAqEaOGmMzdyk", track.spotifyId)
        assertTrue(track.explicit)
    }

    @Test
    fun `one file with several playlists keeps them apart and in order`() {
        val text = "Type,Playlist name,Track name,Artist name,Album,Duration (ms),Video ID,Thumbnail\n" +
            "Favorite,,One,A,X,1000,aaaaaaaaaa1,https://i/1\n" +
            "Playlist,Gym,Two,B,,180000,aaaaaaaaaa2,\n" +
            "Playlist,Sleep,Three,C,,,aaaaaaaaaa3,\n" +
            "Playlist,Gym,Four,D,,,aaaaaaaaaa4,\n"
        val lists = CsvTable.parse(text, "file")!!.read()
        assertEquals(listOf("Liked Songs", "Gym", "Sleep"), lists.map { it.name })
        assertEquals(listOf("aaaaaaaaaa2", "aaaaaaaaaa4"), lists[1].tracks.map { it.videoId })
    }

    @Test
    fun `a takeout playlist of ids alone is readable`() {
        val table = CsvTable.parse("Video ID,Playlist Video Creation Timestamp\ndQw4w9WgXcQ,2024-01-01T00:00:00+00:00\n", "Mix")!!
        assertTrue(table.readable)
        val track = table.read().single().tracks.single()
        assertEquals("dQw4w9WgXcQ", track.videoId)
        assertFalse(track.described)
    }

    @Test
    fun `a file without known headers asks for its columns`() {
        val table = CsvTable.parse("The Weeknd,Blinding Lights,3:20\nDua Lipa,Levitating,3:23\n", "songs")!!
        assertFalse(table.readable)
        val tracks = table.read(CsvColumns(title = 1, artist = 0)).single().tracks
        assertEquals(listOf("Blinding Lights", "Levitating"), tracks.map { it.title })
        assertEquals("Dua Lipa", tracks[1].artist)
        assertNull(CsvTable.parse("just words", "x"))
    }

    @Test
    fun `m3u entries carry title artist and length`() {
        val list = M3uFile.parse("#EXTM3U\n#PLAYLIST:Drive\n#EXTINF:200,The Weeknd - Blinding Lights\nC:\\Music\\a.mp3\n03 - Dua%20Lipa - Levitating.mp3\nhttps://youtu.be/dQw4w9WgXcQ\n", "f")!!
        assertEquals("Drive", list.name)
        assertEquals("Blinding Lights" to "The Weeknd", list.tracks[0].title to list.tracks[0].artist)
        assertEquals(200, list.tracks[0].seconds)
        assertEquals("Levitating", list.tracks[1].title)
        assertEquals("dQw4w9WgXcQ", list.tracks[2].videoId)
        assertNull(M3uFile.parse("#EXTM3U\n", "f"))
    }

    @Test
    fun `ids are only read from where they belong`() {
        assertEquals("dQw4w9WgXcQ", TrackKeys.youtubeId("https://music.youtube.com/watch?v=dQw4w9WgXcQ&list=x"))
        assertNull(TrackKeys.youtubeId("https://example.com/watch?v=dQw4w9WgXcQ"))
        assertNull(TrackKeys.youtubeId("LA12"))
        assertEquals("190jyVPHYjAqEaOGmMzdyk", TrackKeys.spotifyId("https://open.spotify.com/track/190jyVPHYjAqEaOGmMzdyk?si=1"))
        assertNull(TrackKeys.spotifyId("spotify:local:a:b:c:1"))
        assertEquals(playlistIdFor("a", "b"), playlistIdFor("a", "b"))
        assertNotEquals(playlistIdFor("a", "b"), playlistIdFor("ab", ""))
        assertTrue(Regex("LP[a-zA-Z]{10}").matches(playlistIdFor("a", "b")))
    }

    @Test
    fun `links are recognised`() {
        assertEquals(ImportLink.Spotify("playlist", "37i9dQZF1DX5Ejj0EkURtP"), ImportLink.parse("Listen: https://open.spotify.com/intl-de/playlist/37i9dQZF1DX5Ejj0EkURtP?si=x"))
        assertEquals(ImportLink.Spotify("album", "4aawyAB9vmqN3uQ7FjRGTy"), ImportLink.parse("spotify:album:4aawyAB9vmqN3uQ7FjRGTy"))
        assertEquals(ImportLink.Apple("in", "playlists", "pl.f4d106fed2bd41149aaacabb233eb5eb"), ImportLink.parse("https://music.apple.com/in/playlist/todays-hits/pl.f4d106fed2bd41149aaacabb233eb5eb"))
        assertEquals(ImportLink.Apple("us", "albums", "1440", "1441"), ImportLink.parse("music.apple.com/us/album/x/1440?i=1441"))
        assertEquals(ImportLink.Deezer("playlist", "3155776842"), ImportLink.parse("https://www.deezer.com/en/playlist/3155776842"))
        assertEquals(ImportLink.YouTubeList("PLabc"), ImportLink.parse("https://music.youtube.com/playlist?list=PLabc&si=1"))
        assertTrue(ImportLink.parse("https://link.deezer.com/s/abc") is ImportLink.Short)
        assertNull(ImportLink.parse("https://example.com/playlist/1"))
        assertNull(ImportLink.parse("hello there"))
    }
}
