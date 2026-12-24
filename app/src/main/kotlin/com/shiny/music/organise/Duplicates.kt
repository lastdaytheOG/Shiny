package com.shiny.music.organise

import com.shiny.music.artwork.ArtworkMatcher
import com.shiny.music.db.entities.LibrarySongRow
import java.text.Normalizer
import kotlin.math.abs

data class DuplicateGroup(val key: String, val songs: List<LibrarySongRow>)

object Duplicates {
    private const val LENGTH_SLACK_SECONDS = 3

    private val credit = Regex("""[(\[]\s*(feat\.?|ft\.?|featuring|with)\s[^)\]]*[)\]]|\s(feat\.?|ft\.?|featuring)\s.*$""", RegexOption.IGNORE_CASE)
    private val videoNote = Regex("""[(\[]\s*(official\s*)?(music\s*|lyrics?\s*)?(video|audio|lyrics?|visuali[sz]er)\s*[)\]]""", RegexOption.IGNORE_CASE)
    private val artistBreak = Regex("""\s*[,;/&]\s*|\s+(feat\.?|ft\.?|featuring|x)\s+""", RegexOption.IGNORE_CASE)
    private val topic = Regex("""\s+-\s+Topic$""", RegexOption.IGNORE_CASE)

    fun find(songs: List<LibrarySongRow>, ignored: Set<String> = emptySet()): List<DuplicateGroup> =
        songs.filter { it.local || it.inLibrary || it.liked || it.downloaded }
            .distinctBy { it.id }
            .groupBy(::name)
            .filterKeys { it != null }
            .flatMap { (_, sameName) -> byLength(sameName) }
            .filter { it.size > 1 }
            .map { group -> DuplicateGroup(group.map { it.id }.sorted().joinToString("|"), group.sortedWith(best)) }
            .filterNot { it.key in ignored }
            .sortedBy { it.songs.first().title.lowercase() }

    private fun name(song: LibrarySongRow): String? {
        val title = normal(videoNote.replace(credit.replace(song.title, " "), " "))
        val artist = normal(artistBreak.split(topic.replace(song.artist.orEmpty(), "").trim()).firstOrNull().orEmpty())
        if (title.isEmpty() || artist.isEmpty() || artist == "unknownartist") return null
        return "$title|$artist"
    }

    private fun normal(text: String): String =
        ArtworkMatcher.key(text).ifEmpty { Normalizer.normalize(text, Normalizer.Form.NFKC).trim().lowercase() }

    private fun byLength(songs: List<LibrarySongRow>): List<List<LibrarySongRow>> {
        val groups = mutableListOf<MutableList<LibrarySongRow>>()
        for (song in songs.filter { it.duration > 0 }.sortedBy { it.duration }) {
            val open = groups.lastOrNull()
            if (open != null && abs(song.duration - open.first().duration) <= LENGTH_SLACK_SECONDS) open += song else groups += mutableListOf(song)
        }
        return groups
    }

    private val best = compareByDescending<LibrarySongRow> { quality(it) }
        .thenByDescending { it.liked }
        .thenByDescending { it.plays }
        .thenBy { it.addedAt ?: Long.MAX_VALUE }
        .thenBy { it.id }

    private fun quality(song: LibrarySongRow): Int = when {
        song.local && isLossless(song.mimeType) -> 3
        song.local -> 2
        song.downloaded -> 1
        else -> 0
    }

    fun isLossless(mimeType: String?): Boolean {
        val type = mimeType?.lowercase() ?: return false
        return listOf("flac", "wav", "aiff", "alac").any { it in type }
    }
}
