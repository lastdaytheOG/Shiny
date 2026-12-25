package com.shiny.music.intelligence

import java.text.Normalizer

data class SongIdentity(val title: String, val artists: Set<String>) {
    companion object {
        private val brackets = Regex("""\([^()]*\)|\[[^\[\]]*]|【[^】]*】""")
        private val keptBracket = Regex("""\b(pt|part|vol|volume|chapter|no)\b\.?\s*\w+""")
        private val credit = Regex("""\s(feat|ft|featuring)\b\.?\s.*$""")
        private val dash = Regex("""\s+[-–—]\s+""")
        private val versionWord = Regex(
            """\b(remaster(ed)?|remix(ed)?|mix|edit|version|live|acoustic|unplugged|instrumental|karaoke|slowed|reverb|sped up|lo-?fi|lyrics?|lyrical|audio|video|visuali[sz]er|official|from|reprise|cover|mono|stereo|single|bonus)\b""",
        )
        private val artistBreak = Regex("""\s*[,;/&]\s*|\s+(feat|ft|featuring|x|and)\b\.?\s+""")
        private val topic = Regex("""\s+-\s+topic$""")
        private val punctuation = Regex("""[^\p{L}\p{M}\p{N}]+""")

        fun of(title: String, artists: Collection<String>): SongIdentity {
            val names = artists.flatMapTo(HashSet()) { name ->
                val whole = topic.replace(clean(name), "")
                (artistBreak.split(whole) + whole).map(::letters)
            }.apply { remove("") }
            val full = clean(title)
            val pipe = full.substringBefore(" | ").ifBlank { full }
            val parts = dash.split(pipe).toMutableList()
            if (parts.size > 1) {
                val lead = artistBreak.split(parts.first()).map(::letters)
                if (letters(parts.first()) in names || lead.any { it in names }) parts.removeAt(0)
            }
            while (parts.size > 1 && versionWord.containsMatchIn(parts.last())) parts.removeAt(parts.lastIndex)
            val joined = parts.joinToString(" - ")
            val open = brackets.replace(joined) { if (keptBracket.containsMatchIn(it.value)) it.value else " " }
            val core = letters(credit.replace(open, ""))
            return SongIdentity(core.ifEmpty { letters(full) }, names)
        }

        private fun clean(text: String) = Normalizer.normalize(text, Normalizer.Form.NFKC).lowercase().trim()

        private fun letters(text: String) = punctuation.replace(text, "")
    }
}

class HeardSongs private constructor(
    private val ids: Map<String, Long>,
    private val titles: Map<String, List<Pair<Set<String>, Long>>>,
) {
    fun lastHeard(id: String, identity: SongIdentity): Long? {
        val direct = ids[id]
        val version = titles[identity.title]?.filter { (artists, _) -> artists.any { it in identity.artists } }?.maxOfOrNull { it.second }
        return listOfNotNull(direct, version).maxOrNull()
    }

    companion object {
        val None = HeardSongs(emptyMap(), emptyMap())

        fun of(at: Map<String, Long>, identities: Map<String, SongIdentity>) = HeardSongs(
            at,
            identities.entries
                .filter { it.value.title.isNotEmpty() && it.value.artists.isNotEmpty() }
                .groupBy({ it.value.title }) { it.value.artists to (at[it.key] ?: 0L) },
        )
    }
}
