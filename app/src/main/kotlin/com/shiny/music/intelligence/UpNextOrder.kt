package com.shiny.music.intelligence

data class UpNextSong(val id: String, val artistIds: List<String>, val identity: SongIdentity)

object UpNextOrder {
    const val MIN_KEPT = 10

    fun keep(
        songs: List<UpNextSong>,
        heard: HeardSongs = HeardSongs.None,
        queued: List<UpNextSong> = emptyList(),
        minimum: Int = MIN_KEPT,
        rejected: (id: String, artists: List<String>) -> Boolean = { _, _ -> false },
    ): List<Int> {
        val seen = queued.mapTo(HashSet()) { it.id }
        val inQueue = HeardSongs.of(queued.associate { it.id to 0L }, queued.associate { it.id to it.identity })
        val onPage = HashMap<String, MutableList<Set<String>>>()
        val fresh = ArrayList<Int>()
        val played = ArrayList<Pair<Int, Long>>()
        songs.forEachIndexed { index, song ->
            if (song.id.isBlank() || !seen.add(song.id) || rejected(song.id, song.artistIds)) return@forEachIndexed
            val identity = song.identity
            if (identity.title.isNotEmpty() && identity.artists.isNotEmpty()) {
                if (inQueue.lastHeard(song.id, identity) != null) return@forEachIndexed
                val same = onPage.getOrPut(identity.title) { ArrayList() }
                if (same.any { artists -> artists.any { it in identity.artists } }) return@forEachIndexed
                same += identity.artists
            }
            val at = heard.lastHeard(song.id, identity)
            if (at == null) fresh += index else played += index to at
        }
        val missing = minimum - fresh.size
        if (missing <= 0) return fresh
        return fresh + played.sortedBy { it.second }.take(missing).map { it.first }
    }
}
