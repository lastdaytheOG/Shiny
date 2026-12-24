package com.shiny.music.organise

import com.shiny.music.db.entities.LibrarySongRow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.concurrent.TimeUnit
import kotlin.random.Random

enum class SmartField(val label: String, val kind: Kind) {
    Title("Title", Kind.Text),
    Artist("Artist", Kind.Text),
    Album("Album", Kind.Text),
    Genre("Genre", Kind.Text),
    Year("Year", Kind.Number),
    Plays("Times played", Kind.Number),
    Minutes("Length in minutes", Kind.Number),
    Added("Date added", Kind.Days),
    LastPlayed("Last played", Kind.Days),
    Liked("Liked", Kind.Flag),
    Downloaded("Downloaded", Kind.Flag),
    OnDevice("On this device", Kind.Flag);

    enum class Kind { Text, Number, Days, Flag }
}

enum class SmartTest(val label: String, val kind: SmartField.Kind) {
    Contains("contains", SmartField.Kind.Text),
    NotContains("doesn't contain", SmartField.Kind.Text),
    Is("is", SmartField.Kind.Text),
    AtLeast("is at least", SmartField.Kind.Number),
    AtMost("is at most", SmartField.Kind.Number),
    Exactly("is exactly", SmartField.Kind.Number),
    InLastDays("in the last (days)", SmartField.Kind.Days),
    NotInLastDays("not in the last (days)", SmartField.Kind.Days),
    Yes("yes", SmartField.Kind.Flag),
    No("no", SmartField.Kind.Flag);

    companion object {
        fun of(kind: SmartField.Kind) = entries.filter { it.kind == kind }
    }
}

enum class SmartOrder(val label: String) {
    RecentlyAdded("Recently added"),
    MostPlayed("Most played"),
    LeastPlayed("Least played"),
    RecentlyPlayed("Recently played"),
    Title("Title"),
    Artist("Artist"),
    Year("Newest first"),
    Random("Shuffled daily"),
}

@Serializable
data class SmartRule(val field: SmartField, val test: SmartTest, val value: String = "") {
    val complete: Boolean
        get() = when (this.field.kind) {
            SmartField.Kind.Flag -> true
            SmartField.Kind.Text -> value.isNotBlank()
            SmartField.Kind.Number, SmartField.Kind.Days -> value.trim().toIntOrNull()?.let { it >= 0 } == true
        }
}

@Serializable
data class SmartRules(
    val rules: List<SmartRule> = emptyList(),
    val matchAll: Boolean = true,
    val order: SmartOrder = SmartOrder.RecentlyAdded,
    val limit: Int = 0,
) {
    fun encode(): String = json.encodeToString(this)

    fun evaluate(songs: List<LibrarySongRow>, now: Long, seed: Int = 0): List<LibrarySongRow> {
        val active = rules.filter { it.complete }
        val matching = when {
            active.isEmpty() -> songs
            matchAll -> songs.filter { song -> active.all { matches(it, song, now) } }
            else -> songs.filter { song -> active.any { matches(it, song, now) } }
        }
        val ordered = when (order) {
            SmartOrder.RecentlyAdded -> matching.sortedWith(compareByDescending<LibrarySongRow> { it.addedAt ?: 0 }.thenBy { it.id })
            SmartOrder.MostPlayed -> matching.sortedWith(compareByDescending<LibrarySongRow> { it.plays }.thenByDescending { it.lastPlayedAt ?: 0 }.thenBy { it.id })
            SmartOrder.LeastPlayed -> matching.sortedWith(compareBy<LibrarySongRow> { it.plays }.thenBy { it.lastPlayedAt ?: 0 }.thenBy { it.id })
            SmartOrder.RecentlyPlayed -> matching.sortedWith(compareByDescending<LibrarySongRow> { it.lastPlayedAt ?: 0 }.thenBy { it.id })
            SmartOrder.Title -> matching.sortedWith(compareBy<LibrarySongRow, String>(String.CASE_INSENSITIVE_ORDER) { it.title }.thenBy { it.id })
            SmartOrder.Artist -> matching.sortedWith(
                compareBy<LibrarySongRow, String>(String.CASE_INSENSITIVE_ORDER) { it.artist.orEmpty() }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title }.thenBy { it.id },
            )
            SmartOrder.Year -> matching.sortedWith(compareByDescending<LibrarySongRow> { it.year ?: 0 }.thenBy { it.id })
            SmartOrder.Random -> matching.sortedBy { it.id }.shuffled(Random(seed * 31L + TimeUnit.MILLISECONDS.toDays(now)))
        }
        return if (limit > 0) ordered.take(limit) else ordered
    }

    private fun matches(rule: SmartRule, song: LibrarySongRow, now: Long): Boolean = when (rule.field) {
        SmartField.Title -> text(rule, song.title)
        SmartField.Artist -> text(rule, song.artist)
        SmartField.Album -> text(rule, song.album)
        SmartField.Genre -> text(rule, song.genre)
        SmartField.Year -> song.year?.takeIf { it > 0 }?.let { number(rule, it.toDouble()) } ?: false
        SmartField.Plays -> number(rule, song.plays.toDouble())
        SmartField.Minutes -> song.duration > 0 && number(rule, if (rule.test == SmartTest.Exactly) (song.duration / 60).toDouble() else song.duration / 60.0)
        SmartField.Added -> days(rule, song.addedAt, now)
        SmartField.LastPlayed -> days(rule, song.lastPlayedAt, now)
        SmartField.Liked -> song.liked == (rule.test == SmartTest.Yes)
        SmartField.Downloaded -> song.downloaded == (rule.test == SmartTest.Yes)
        SmartField.OnDevice -> song.local == (rule.test == SmartTest.Yes)
    }

    private fun text(rule: SmartRule, value: String?): Boolean {
        val wanted = rule.value.trim()
        val actual = value.orEmpty()
        return when (rule.test) {
            SmartTest.NotContains -> !actual.contains(wanted, ignoreCase = true)
            SmartTest.Is -> actual.trim().equals(wanted, ignoreCase = true)
            else -> actual.contains(wanted, ignoreCase = true)
        }
    }

    private fun number(rule: SmartRule, actual: Double): Boolean {
        val wanted = rule.value.trim().toDouble()
        return when (rule.test) {
            SmartTest.AtMost -> actual <= wanted
            SmartTest.Exactly -> actual == wanted
            else -> actual >= wanted
        }
    }

    private fun days(rule: SmartRule, at: Long?, now: Long): Boolean {
        val recent = at != null && at >= now - TimeUnit.DAYS.toMillis(rule.value.trim().toLong())
        return if (rule.test == SmartTest.NotInLastDays) !recent else recent
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

        fun decode(text: String): SmartRules? = runCatching { json.decodeFromString<SmartRules>(text) }.getOrNull()
    }
}
