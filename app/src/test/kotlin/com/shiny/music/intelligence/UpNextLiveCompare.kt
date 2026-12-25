package com.shiny.music.intelligence

import com.music.innertube.YouTube
import com.music.innertube.models.SongItem
import com.music.innertube.models.WatchEndpoint
import com.shiny.music.db.entities.HomeArtistStat
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class UpNextLiveCompare {
    private val seeds = listOf(
        "Blinding Lights The Weeknd", "Shape of You Ed Sheeran", "Someone Like You Adele", "Levitating Dua Lipa", "Karma Police Radiohead",
        "Kesariya Arijit Singh", "Tum Hi Ho Arijit Singh", "Apna Bana Le", "Channa Mereya", "Brown Munde AP Dhillon",
    )

    private fun candidate(song: SongItem) = Candidate(song.id, song.title, song.artists.map { ArtistRef(it.id ?: it.name, it.name) })
    private fun upNext(song: SongItem) = UpNextSong(song.id, song.artists.mapNotNull { it.id }, SongIdentity.of(song.title, song.artists.map { it.name }))
    private fun line(song: SongItem) = "${song.title.take(34)} / ${song.artists.firstOrNull()?.name}"

    @Test
    fun `the same radio twice, before and after`() = runBlocking {
        assumeTrue(System.getenv("SHINY_UPNEXT_LIVE") == "1")
        val now = System.currentTimeMillis()
        val radios = seeds.map { query ->
            async {
                val song = YouTube.search(query, YouTube.SearchFilter.FILTER_SONG).getOrThrow().items.filterIsInstance<SongItem>().first()
                val endpoint = WatchEndpoint(videoId = song.id, playlistId = "RDAMVM${song.id}")
                suspend fun ask() = YouTube.next(endpoint).getOrThrow().items.filter { it.id != song.id }
                Triple(song, ask(), ask())
            }
        }.awaitAll()
        val fans = radios.flatMap { it.second }.flatMap { it.artists }.mapNotNull { it.id }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(6).map { it.key }
        val taste = TasteProfileBuilder.build(TasteInputs(confidence = 0.8, nowMs = now, artistStats = fans.map { HomeArtistStat(it, 60, 8, 20, now - 2 * 86_400_000L, 12) }))
        val snapshot = IntelligenceSnapshot.Neutral.copy(enabled = true, taste = taste)
        radios.forEach { (seed, first, second) ->
            val heard = first.take(15)
            val memory = HeardSongs.of(heard.associate { it.id to now }, heard.associate { it.id to upNext(it).identity })
            val kept = UpNextOrder.keep(second.map(::upNext), memory, listOf(upNext(seed)))
            val order = UpNextRanking.order(kept.map { candidate(second[it]) }, candidate(seed), snapshot).map { kept[it] }
            val ids = heard.mapTo(HashSet()) { it.id }
            val old = second.take(15)
            val new = order.take(15).map { second[it] }
            println("CMP ## ${line(seed)}: repeats in next 15 before ${old.count { it.id in ids }}, after ${new.count { it.id in ids }}; kept ${kept.size}/${second.size}; deepest YouTube place used ${order.take(15).max() + 1}")
            repeat(8) { println("CMP   ${old.getOrNull(it)?.let(::line).orEmpty().padEnd(58)} | ${new.getOrNull(it)?.let(::line).orEmpty()}") }
            assertTrue(new.none { it.id in ids } || kept.size <= UpNextOrder.MIN_KEPT)
        }
    }
}
