package com.shiny.music.intelligence

import com.shiny.music.db.entities.ArtistEdgeRow
import com.shiny.music.db.entities.HomeArtistStat
import com.shiny.music.db.entities.MusicFeedback
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class UpNextRankingTest {
    private val now = 1_800_000_000_000L

    private fun song(id: String, artist: String = "artist_$id") = Candidate(id, id, listOf(ArtistRef(artist, artist)))

    private fun page(count: Int) = (0 until count).map { song("s$it") }

    private fun loved(vararg artists: String) = artists.map { HomeArtistStat(it, 60, 8, 20, now - 40 * 86_400_000L, 12) }

    private fun snapshot(
        style: RecommendationStyle = RecommendationStyle.Balanced,
        graph: MusicGraph = MusicGraph.Empty,
        input: TasteInputs.() -> TasteInputs = { this },
    ) = IntelligenceSnapshot.Neutral.copy(
        enabled = true,
        style = style,
        graph = graph,
        taste = TasteProfileBuilder.build(TasteInputs(confidence = 0.8, nowMs = now).input()),
    )

    @Test
    fun `a new listener gets YouTube's order`() {
        assertEquals((0 until 20).toList(), UpNextRanking.order(page(20), null, snapshot()))
        assertEquals(listOf(0, 1), UpNextRanking.order(page(2), null, IntelligenceSnapshot.Neutral))
    }

    @Test
    fun `a favourite moves up but never more than five places`() {
        val taste = snapshot { copy(artistStats = loved("artist_s9", "artist_s40")) }
        val order = UpNextRanking.order(page(50), null, taste)
        assertTrue("$order", order.indexOf(9) in 4..6)
        assertTrue("$order", order.indexOf(40) in 35..38)
    }

    @Test
    fun `no song climbs past the limit whatever the taste`() {
        repeat(200) { round ->
            val random = Random(round)
            val songs = (0 until 50).map { song("s$it", "a${random.nextInt(12)}") }
            val taste = snapshot(RecommendationStyle.entries[round % 5]) {
                copy(
                    artistStats = loved(*(0 until 12).filter { random.nextBoolean() }.map { "a$it" }.toTypedArray()),
                    feedback = listOf(MusicFeedback("artist", "a${random.nextInt(12)}", FeedbackKind.LessLikeThis.name, null, now, null)),
                )
            }
            val order = UpNextRanking.order(songs, songs[0], taste, listOf("a1", "a2"))
            assertEquals((0 until 50).toList(), order.sorted())
            order.forEachIndexed { place, index -> assertTrue("$index at $place", index - place <= UpNextRanking.MAX_CLIMB) }
        }
    }

    @Test
    fun `closeness to the current song beats an equal song further away`() {
        val graph = MusicGraph.build(listOf(ArtistEdgeRow("now", "artist_s3", 8f, RelationKind.CoListen.name, "x")))
        val order = UpNextRanking.order(page(10), song("playing", "now"), snapshot(graph = graph))
        assertTrue("$order", order.indexOf(3) < 3)
        assertEquals(0, order.first())
    }

    @Test
    fun `less like this drops back`() {
        val taste = snapshot { copy(feedback = listOf(MusicFeedback("artist", "artist_s0", FeedbackKind.LessLikeThis.name, null, now, null))) }
        assertTrue(UpNextRanking.order(page(20), null, taste).indexOf(0) >= 4)
    }

    @Test
    fun `the same artist does not play twice in a row when another is near`() {
        val songs = listOf(song("a", "x"), song("b", "x"), song("c"), song("d"))
        val order = UpNextRanking.order(songs, null, snapshot())
        assertEquals(0, order.first())
        assertTrue("$order", order[1] != 1)
    }

    @Test
    fun `style changes the order`() {
        val taste: TasteInputs.() -> TasteInputs = { copy(artistStats = loved("artist_s5", "artist_s8", "artist_s12")) }
        val comfort = UpNextRanking.order(page(20), null, snapshot(RecommendationStyle.Comfort, input = taste))
        val adventure = UpNextRanking.order(page(20), null, snapshot(RecommendationStyle.Adventure, input = taste))
        assertTrue("$comfort / $adventure", comfort.indexOf(8) < adventure.indexOf(8))
    }
}
