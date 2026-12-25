package com.shiny.music.home

import com.music.innertube.models.AlbumItem
import com.music.innertube.models.Artist
import com.music.innertube.models.SongItem
import com.shiny.music.db.entities.MusicFeedback
import com.shiny.music.intelligence.FeedbackKind
import com.shiny.music.intelligence.HeardSongs
import com.shiny.music.intelligence.SongIdentity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class HomeRulesTest {
    private fun song(id: String, artist: String = "A$id", title: String = "Title $id") =
        SongItem(id = id, title = title, artists = listOf(Artist(artist, "id_$artist")), thumbnail = "")

    private fun feedback(kind: FeedbackKind, id: String) = MusicFeedback(kind.targetType, id, kind.name, null, 1L, null)

    private fun heard(vararg songs: SongItem) = HeardSongs.of(
        songs.withIndex().associate { (i, s) -> s.id to i + 1L },
        songs.associate { s -> s.id to SongIdentity.of(s.title, s.artists.map { it.name }) },
    )

    private fun pick(pool: List<SongItem>, rules: HomeRules, known: Set<String> = emptySet()) =
        TasteMath.pick(pool, known, emptySet(), emptySet(), limit = 10, perArtist = 2, random = Random(1), rules = rules)

    @Test
    fun `blocked songs and hidden artists never reach a row`() {
        val rules = HomeRules.of(
            listOf(feedback(FeedbackKind.BlockSong, "1"), feedback(FeedbackKind.NotInterested, "2"), feedback(FeedbackKind.HideArtist, "id_A3")),
        )
        val out = pick((1..6).map { song("$it") }, rules).map { it.id }
        assertEquals(setOf("4", "5", "6"), out.toSet())
        assertFalse(rules.allows(AlbumItem(browseId = "b", playlistId = "p", title = "t", artists = listOf(Artist("A3", "id_A3")), thumbnail = "")))
    }

    @Test
    fun `songs heard today wait, in any version`() {
        val pool = (1..12).map { song("$it") } + song("live", "A1", "Title 1 (Live)")
        val out = pick(pool, HomeRules.of(emptyList(), heard(song("1"), song("2"))), known = setOf("1", "2", "3")).map { it.id }
        assertTrue("$out", out.none { it in setOf("1", "2", "live") })
        assertEquals(10, out.size)
    }

    @Test
    fun `a row that would run short takes back what was heard longest ago`() {
        val pool = (1..8).map { song("$it") }
        val kept = HomeRules.of(emptyList(), heard(*(1..5).map { song("$it") }.toTypedArray())).fresh(pool, 6).map { it.id }
        assertEquals(listOf("6", "7", "8", "1", "2", "3"), kept)
    }

    @Test
    fun `hiding an artist clears their row and their songs from what is on screen`() {
        val rules = HomeRules.of(listOf(feedback(FeedbackKind.HideArtist, "id_A1"), feedback(FeedbackKind.BlockSong, "9")))
        fun row(kind: RecRowKind, id: String, browseId: String? = null) =
            RecommendationRowSection(kind, "s", null, (1..5).map { song("$it") }, id, browseId)
        assertNull(rules.visible(row(RecRowKind.MoreLike, "more_like_id_A1", "id_A1")))
        assertNull(rules.visible(row(RecRowKind.BecauseYouLike, "because_9")))
        assertEquals(listOf("2", "3", "4", "5"), rules.visible(row(RecRowKind.Genre, "genre_x", "x"))!!.items.map { it.id })
        val live = rules.visible(HomeLive(artistGroups = listOf(ArtistGroup("id_A1", "A1", null, listOf(song("7"))), ArtistGroup("id_B", "B", null, listOf(song("1"), song("7"))))))
        assertEquals(listOf("7"), live.artistGroups.single().items.map { it.id })
    }

    @Test
    fun `less like this stops seeding rows but does not block the song`() {
        val rules = HomeRules.of(listOf(feedback(FeedbackKind.LessLikeThis, "id_A1")))
        assertFalse(rules.growsFrom("id_A1"))
        assertTrue(rules.allows(song("1")))
    }

    @Test
    fun `no rules leaves the picks as they were`() {
        val pool = (1..12).map { song("$it") }
        val before = TasteMath.pick(pool, setOf("1"), emptySet(), emptySet(), limit = 10, perArtist = 2, random = Random(4))
        val after = TasteMath.pick(pool, setOf("1"), emptySet(), emptySet(), limit = 10, perArtist = 2, random = Random(4), rules = HomeRules.of(emptyList()))
        assertEquals(before, after)
    }
}
