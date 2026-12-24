package com.shiny.music.organise

import com.shiny.music.db.entities.LibrarySongRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

internal fun row(
    id: String,
    title: String = id,
    artist: String? = "Artist",
    album: String? = null,
    genre: String? = null,
    year: Int? = null,
    duration: Int = 200,
    liked: Boolean = false,
    downloaded: Boolean = false,
    local: Boolean = false,
    inLibrary: Boolean = true,
    addedAt: Long? = 0,
    plays: Int = 0,
    lastPlayedAt: Long? = null,
    mimeType: String? = null,
) = LibrarySongRow(id, title, artist, album, genre, year, duration, liked, downloaded, local, inLibrary, addedAt, plays, lastPlayedAt, mimeType, null, null)

class SmartRulesTest {
    private val day = 86_400_000L
    private val now = 1_000 * day

    private fun ids(rules: SmartRules, vararg songs: LibrarySongRow, seed: Int = 0, at: Long = now) = rules.evaluate(songs.toList(), at, seed).map { it.id }

    private fun rule(field: SmartField, test: SmartTest, value: String = "") = SmartRules(listOf(SmartRule(field, test, value)), order = SmartOrder.Title)

    @Test
    fun `text rules ignore case and treat a missing value as empty`() {
        val rock = row("a", genre = "Indie Rock")
        val none = row("b")
        assertEquals(listOf("a"), ids(rule(SmartField.Genre, SmartTest.Contains, "rock"), rock, none))
        assertEquals(listOf("b"), ids(rule(SmartField.Genre, SmartTest.NotContains, "rock"), rock, none))
        assertEquals(emptyList<String>(), ids(rule(SmartField.Genre, SmartTest.Is, "rock"), rock, none))
    }

    @Test
    fun `a song with no year never matches a year rule`() {
        assertEquals(listOf("old"), ids(rule(SmartField.Year, SmartTest.AtMost, "1999"), row("old", year = 1984), row("none"), row("new", year = 2020)))
    }

    @Test
    fun `never played counts as not played recently`() {
        val songs = arrayOf(row("recent", lastPlayedAt = now - day), row("old", lastPlayedAt = now - 100 * day), row("never"))
        assertEquals(listOf("never", "old"), ids(rule(SmartField.LastPlayed, SmartTest.NotInLastDays, "90"), *songs))
        assertEquals(listOf("recent"), ids(rule(SmartField.LastPlayed, SmartTest.InLastDays, "90"), *songs))
    }

    @Test
    fun `every rule or any rule`() {
        val songs = arrayOf(row("a", liked = true, plays = 5), row("b", liked = true), row("c", plays = 5), row("d"))
        val rules = SmartRules(listOf(SmartRule(SmartField.Liked, SmartTest.Yes), SmartRule(SmartField.Plays, SmartTest.AtLeast, "5")), order = SmartOrder.Title)
        assertEquals(listOf("a"), ids(rules, *songs))
        assertEquals(listOf("a", "b", "c"), ids(rules.copy(matchAll = false), *songs))
    }

    @Test
    fun `an unfinished rule is left out`() {
        assertEquals(listOf("a", "b"), ids(rule(SmartField.Artist, SmartTest.Contains, " "), row("a"), row("b")))
        assertEquals(listOf("a"), ids(rule(SmartField.Plays, SmartTest.AtLeast, "99999999999"), row("a")))
    }

    @Test
    fun `the limit is taken after ordering`() {
        val rules = SmartRules(order = SmartOrder.MostPlayed, limit = 2)
        assertEquals(listOf("c", "b"), ids(rules, row("a", plays = 1), row("b", plays = 5), row("c", plays = 9)))
    }

    @Test
    fun `daily shuffle holds for a day and then changes`() {
        val songs = (1..40).map { row("s$it") }.toTypedArray()
        val rules = SmartRules(order = SmartOrder.Random)
        assertEquals(ids(rules, *songs, seed = 7), ids(rules, *songs.reversedArray(), seed = 7, at = now + day / 2))
        assertNotEquals(ids(rules, *songs, seed = 7), ids(rules, *songs, seed = 7, at = now + day))
    }

    @Test
    fun `rules survive being stored`() {
        val rules = SmartRules(listOf(SmartRule(SmartField.Title, SmartTest.Is, "a \"b\"")), false, SmartOrder.Year, 50)
        assertEquals(rules, SmartRules.decode(rules.encode()))
        assertNull(SmartRules.decode("nonsense"))
    }
}
