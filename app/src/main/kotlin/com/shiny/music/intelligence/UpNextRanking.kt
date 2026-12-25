package com.shiny.music.intelligence

import com.shiny.music.db.entities.CandidateSource
import kotlin.math.max

object UpNextRanking {
    const val MAX_CLIMB = 5
    private const val MAX_DROP = 12.0
    private const val PLACES_PER_POINT = 5.0
    private const val CLOSE_ARTIST = 2.0
    private const val SAME_ARTIST_GAP = 3.0
    private const val HEARD_ARTIST = 2.0
    private const val BAD_TRANSITION = 3.0
    private const val ARTIST_MEMORY = 3

    fun order(
        songs: List<Candidate>,
        current: Candidate?,
        snapshot: IntelligenceSnapshot,
        recentArtists: List<String> = emptyList(),
    ): List<Int> {
        if (!snapshot.enabled || songs.size < 2) return songs.indices.toList()
        val context = snapshot.rankContext(current, recentArtists)
        val runLength = max(1, context.plan.artistRunLength)
        val scores = songs.map { Ranker.score(it.copy(hits = evenHit), snapshot.taste, context).score }
        val middle = scores.sorted()[scores.size / 2]
        val wanted = songs.mapIndexed { index, song ->
            val taste = ((scores[index] - middle) * PLACES_PER_POINT).coerceIn(-MAX_DROP, MAX_CLIMB.toDouble())
            index - taste - closeness(current, song, context.graph) * CLOSE_ARTIST
        }
        val remaining = songs.indices.toMutableList()
        val out = ArrayList<Int>(songs.size)
        val lately = ArrayDeque(recentArtists.take(ARTIST_MEMORY))
        var previous = current
        var run = 1
        while (remaining.isNotEmpty()) {
            val reachable = out.size + MAX_CLIMB
            val pick = remaining.asSequence().takeWhile { it <= reachable }.minByOrNull { index ->
                val song = songs[index]
                val before = previous
                val again = before != null && before.leadArtist == song.leadArtist
                wanted[index] +
                    (if (again && run >= runLength) SAME_ARTIST_GAP else 0.0) +
                    (if (!again && song.leadArtist in lately) HEARD_ARTIST else 0.0) +
                    (before?.let { badTransition(it, song, context) } ?: 0.0) * BAD_TRANSITION
            } ?: remaining.first()
            remaining.remove(pick)
            out += pick
            val song = songs[pick]
            run = if (previous?.leadArtist == song.leadArtist) run + 1 else 1
            lately.addFirst(song.leadArtist)
            if (lately.size > ARTIST_MEMORY) lately.removeLast()
            previous = song
        }
        return out
    }

    private val evenHit = listOf(SourceHit(CandidateSource.YouTubeRadio, 0.5))

    private fun closeness(current: Candidate?, song: Candidate, graph: MusicGraph): Double {
        if (current == null) return 0.0
        if (song.artistIds.any { it in current.artistIds }) return 1.0
        return current.artistIds.maxOfOrNull { a -> song.artistIds.maxOfOrNull { b -> graph.strength(a, b) } ?: 0.0 } ?: 0.0
    }

    private fun badTransition(from: Candidate, to: Candidate, context: RankContext): Double =
        from.artistIds.maxOfOrNull { a -> to.artistIds.maxOfOrNull { b -> context.badTransitions["$a>$b"] ?: 0.0 } ?: 0.0 } ?: 0.0
}
