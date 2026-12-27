package com.shiny.music.importer

import com.shiny.music.db.entities.PlayTiming
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class HistoryFilesTest {
    @get:Rule
    val folder = TemporaryFolder()
    private val india = ZoneId.of("Asia/Kolkata")

    private fun stream(ts: String, ms: Long, track: String?, artist: String? = "The Weeknd", id: String = "0VjIjW4GlUZAMYd2vXMi3b") =
        """{"ts":"$ts","platform":"android","ms_played":$ms,"conn_country":"IN","ip_addr":"0","master_metadata_track_name":${track?.let { "\"$it\"" }},"master_metadata_album_artist_name":${artist?.let { "\"$it\"" }},"master_metadata_album_album_name":"After Hours","spotify_track_uri":"spotify:track:$id","episode_name":null,"skipped":false}"""

    private fun read(vararg files: Pair<String, String>): List<ReadImport> {
        val reader = FileReader(folder.root, india)
        files.forEach { (name, text) -> reader.add(folder.newFile().apply { writeText(text) }, name) }
        return reader.result()
    }

    private fun zip(vararg files: Pair<String, String>): File = folder.newFile().also { file ->
        ZipOutputStream(file.outputStream()).use { zip ->
            files.forEach { (name, text) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray())
            }
        }
    }

    @Test
    fun `spotify plays keep their real time and skip short ones and podcasts`() {
        val file = "[" + listOf(
            stream("2024-03-01T19:30:10Z", 200_000, "Blinding Lights"),
            stream("2024-03-01T19:31:00Z", 4_000, "Save Your Tears"),
            stream("2024-03-02T10:00:00Z", 1_800_000, null, null),
        ).joinToString(",") + "]"
        val history = read("Streaming_History_Audio_2024_0.json" to file).single().history!!
        assertEquals(1, history.plays)
        assertEquals(200_000L, history.listenedMs)
        assertEquals(LocalDate.of(2024, 3, 2), history.first)
        assertEquals(1, (history.at(0) / 3_600_000 % 24).toInt())
        assertEquals("0VjIjW4GlUZAMYd2vXMi3b", history.tracks.first().spotifyId)
        assertFalse(history.estimated)
    }

    @Test
    fun `the same spotify play in two exports has one key`() {
        val full = SpotifyHistoryReader(ZoneOffset.UTC).apply { full("[${stream("2024-03-01T19:30:10Z", 200_000, "Blinding Lights")}]".byteInputStream()) }.build()!!
        val recent = SpotifyHistoryReader(ZoneOffset.UTC).apply {
            recent("""[{"endTime":"2024-03-01 19:30","artistName":"The Weeknd","trackName":"Blinding Lights","msPlayed":200000}]""".byteInputStream())
        }.build()!!
        assertEquals(full.key(0), recent.key(0))
        assertEquals(TrackKeys.of(full.tracks[0].title, full.tracks[0].artist), TrackKeys.of(recent.tracks[0].title, recent.tracks[0].artist))
    }

    @Test
    fun `a spotify zip gives history and playlists together`() {
        val file = zip(
            "Spotify Account Data/StreamingHistory_music_0.json" to """[{"endTime":"2024-03-01 19:30","artistName":"A","trackName":"B","msPlayed":90000}]""",
            "Spotify Account Data/Playlist1.json" to """{"playlists":[{"name":"Gym","lastModifiedDate":"2024-01-01","items":[{"track":{"trackName":"One","artistName":"X","albumName":"Y","trackUri":"spotify:track:0VjIjW4GlUZAMYd2vXMi3b"},"episode":null},{"track":null}]}]}""",
            "Spotify Account Data/YourLibrary.json" to """{"tracks":[{"artist":"X","album":"Y","track":"Two","uri":"spotify:track:0VjIjW4GlUZAMYd2vXMi3c"}],"albums":[]}""",
            "Spotify Account Data/Userdata.json" to """{"username":"x"}""",
        )
        val read = FileReader(folder.root, india).apply { add(file, "my_spotify_data.zip") }.result().single()
        assertEquals(ImportSource.Spotify, read.source)
        assertEquals(listOf("Gym", "Spotify Liked Songs"), read.playlists.map { it.name })
        assertEquals(1, read.history!!.plays)
    }

    @Test
    fun `youtube counts only music and estimates the time`() {
        fun row(header: String, id: String, time: String) =
            """{"header":"$header","title":"Watched Song $id","titleUrl":"https://www.youtube.com/watch?v=$id","subtitles":[{"name":"Artist - Topic","url":"u"}],"time":"$time","products":["YouTube"]}"""
        val text = "[" + listOf(
            row("YouTube Music", "aaaaaaaaaa3", "2024-03-01T10:10:00.123Z"),
            row("YouTube", "aaaaaaaaaa9", "2024-03-01T10:05:00Z"),
            row("YouTube Music", "aaaaaaaaaa2", "2024-03-01T10:01:40Z"),
            row("YouTube Music", "aaaaaaaaaa1", "2024-03-01T10:01:30Z"),
        ).joinToString(",") + "]"
        val read = read("watch-history.json" to text).single()
        val history = read.history!!
        assertEquals(ImportSource.YouTubeMusic, read.source)
        assertTrue(history.estimated)
        assertEquals(listOf("aaaaaaaaaa2", "aaaaaaaaaa3"), history.tracks.map { it.videoId })
        assertEquals("Song aaaaaaaaaa2" to "Artist", history.tracks[0].title to history.tracks[0].artist)
        assertEquals(420_000L, history.listenedMs)
    }

    @Test
    fun `an html takeout says what to do instead`() {
        val error = runCatching {
            FileReader(folder.root, india).apply { add(zip("Takeout/YouTube/history/watch-history.html" to "<html><div class=\"mdl-grid\">"), "takeout.zip") }.result()
        }.exceptionOrNull()
        assertEquals(FileReader.TAKEOUT_HTML, error?.message)
    }

    @Test
    fun `bitchord keeps days and puts the rest on the month`() {
        val text = """{ "app": "bitchord", "version": 1, "settings": {"a":1}, "listening":[{"version":1,"month":"2024-03","tracks":[
            {"id":"aaaaaaaaaa1","title":"One","artist":"A","ms":500000,"plays":3,"last":1,"days":{"2024-03-02":{"ms":200000,"plays":1}}},
            {"id":"aaaaaaaaaa2","title":"Two","artist":"B","ms":100000,"plays":1,"last":1},
            {"id":"p","title":"Talk","artist":"C","ms":900000,"plays":1,"podcast":true}]}]}"""
        val read = read("bitchord.json" to text).single()
        val history = read.history!!
        assertEquals(ImportSource.BitChord, read.source)
        assertEquals(4, history.plays)
        assertEquals(600_000L, history.listenedMs)
        assertEquals(listOf(PlayTiming.DAY, PlayTiming.MONTH, PlayTiming.MONTH), (0 until history.size).map(history::timing))
        assertEquals(LocalDate.of(2024, 3, 2), ReadHistory.wallDate(history.at(0)))
    }

    @Test
    fun `an unknown or empty file changes nothing and says so`() {
        for (text in listOf("{\"hello\":1}", "", "words only")) {
            assertEquals(FileReader.NOTHING, runCatching { read("x.dat" to text) }.exceptionOrNull()?.message)
        }
        val broken = runCatching { read("Streaming_History_Audio_1.json" to "[" + stream("2024-03-01T19:30:10Z", 200_000, "B") + ",{\"ts\":") }.exceptionOrNull()
        assertTrue(broken is ImportException)
    }

    @Test
    fun `old plays weigh less than new ones`() {
        val now = 2_000L * 86_400_000
        assertEquals(4.0, ReadHistory.weight(4, now, now), 0.001)
        assertEquals(2.0, ReadHistory.weight(4, now - 365L * 86_400_000, now), 0.001)
        assertEquals(1.0, ReadHistory.weight(4, now - 730L * 86_400_000, now), 0.001)
    }

    @Test
    fun `a play already counted elsewhere is recognised`() {
        val index = PlayOverlap.Index()
        val at = 1_700_000_000_000L
        index.add("a", at, PlayTiming.EXACT)
        index.add("b", at, PlayTiming.DAY)
        assertTrue(index.covers("a", at + 9 * 60_000, PlayTiming.EXACT))
        assertTrue(index.covers("a", at - 9 * 60_000, PlayTiming.EXACT))
        assertFalse(index.covers("a", at + 11 * 60_000, PlayTiming.EXACT))
        assertFalse(index.covers("a", at, PlayTiming.DAY))
        assertTrue(index.covers("b", at + 60_000, PlayTiming.EXACT))
        assertFalse(index.covers("b", at + 86_400_000L, PlayTiming.EXACT))
        assertFalse(index.covers("c", at, PlayTiming.EXACT))
    }

    @Test
    fun `late matches land where the playlist had them`() {
        val slots = PlaylistOrder.slots(listOf(1 to "a", 2 to "mine", 3 to "d"), listOf("a" to 0, "d" to 3))
        assertEquals(listOf(0, null, 3), slots.map { it.position })
        val next = PlaylistOrder.insert(slots, listOf(PlaylistOrder.Slot(null, "c", 2), PlaylistOrder.Slot(null, "b", 1), PlaylistOrder.Slot(null, "e", 4)))
        assertEquals(listOf("a", "b", "c", "mine", "d", "e"), next.map { it.songId })
        assertEquals(listOf("x", "y"), PlaylistOrder.insert(emptyList(), listOf(PlaylistOrder.Slot(null, "y", 8), PlaylistOrder.Slot(null, "x", 2))).map { it.songId })
        assertEquals(listOf(0, 1), PlaylistOrder.slots(listOf(1 to "a", 2 to "a"), listOf("a" to 0, "a" to 1)).map { it.position })
    }

    @Test
    fun `shiny knows its newest database`() {
        val folder = generateSequence(File("").absoluteFile) { it.parentFile }.map { File(it, "core/schemas/com.shiny.music.db.InternalDatabase") }.first { it.exists() }
        val newest = folder.listFiles()!!.maxOf { it.nameWithoutExtension.toInt() }
        ShinyBackup.schemas.forEach { (version, hash) -> assertTrue("$version", File(folder, "$version.json").readText().contains(hash)) }
        assertEquals(newest, ShinyBackup.schemas.keys.max())
    }

    @Test
    fun `a page without its data is not a playlist`() {
        assertNull(LinkPages.spotify("<html></html>", "x"))
        val html = """<script id="__NEXT_DATA__" type="application/json">{"props":{"pageProps":{"state":{"data":{"entity":{"type":"playlist","name":"Mix","trackList":[{"uri":"spotify:track:190jyVPHYjAqEaOGmMzdyk","title":"Beauty And A Beat","subtitle":"Justin Bieber,${'\u00A0'}Nicki Minaj","isExplicit":false,"duration":227986,"entityType":"track"},{"title":"Talk","entityType":"episode"}],"coverArt":{"sources":[{"url":"https://c"}]}}}}}}}</script>"""
        val list = LinkPages.spotify(html, "playlist:1")!!
        assertEquals("Mix", list.name)
        assertEquals("Justin Bieber, Nicki Minaj", list.tracks.single().artist)
        assertEquals(227, list.tracks.single().seconds)
    }
}
