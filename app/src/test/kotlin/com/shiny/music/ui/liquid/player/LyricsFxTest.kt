package com.shiny.music.ui.liquid.player

import com.shiny.music.lyrics.LyricsEntry
import com.shiny.music.lyrics.WordTimestamp
import com.shiny.music.widget.TickerLine
import com.shiny.music.widget.TickerLyrics
import com.shiny.music.widget.tickerIndex
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsFxTest {
    private fun split(word: String): List<String> =
        (listOf(0) + syllableCuts(word) + word.length).zipWithNext { a, b -> word.substring(a, b) }

    @Test
    fun `every effect is off until chosen`() {
        assertEquals(LyricsEffects(LyricsLayout.Page, false, false, false, LyricsBackground.Player, false, false, false), LyricsEffects())
        assertEquals("Page", LyricsLayout.entries.first().title)
    }

    @Test
    fun `words split into syllables`() {
        assertEquals(listOf("sun", "rise"), split("sunrise"))
        assertEquals(listOf("to", "mor", "row"), split("tomorrow"))
        assertEquals(listOf("love"), split("love"))
        assertEquals(listOf("तुम्हारे"), split("तुम्हारे"))
    }

    @Test
    fun `syllables keep the word's own time and letters`() {
        val entries = listOf(
            LyricsEntry(1000, "tomorrow morning", listOf(WordTimestamp("tomorrow", 1.0, 1.9), WordTimestamp("morning", 2.0, 2.8))),
        )
        val whole = buildTimeline(entries).lines[0]
        val cut = whole.withSyllables()
        assertEquals(5, cut.pieceCount)
        assertEquals(whole.end, cut.end)
        assertEquals(1000L, cut.pieceStart.first())
        assertEquals(2000L, cut.pieceStart[3])
        assertEquals("tomorrowmorning", (0 until cut.pieceCount).joinToString("") { cut.text.substring(cut.pieceFrom[it], cut.pieceTo[it]) })
        assertArrayEquals(intArrayOf(0, 0, 0, 3, 3), cut.wordFirst)
        for (i in 1 until cut.pieceCount) assertTrue(cut.pieceStart[i] >= cut.pieceStart[i - 1])
    }

    @Test
    fun `a sprung word starts and ends at rest`() {
        assertEquals(0f, wordSpring(0.0))
        assertEquals(0f, wordSpring(WordSpringMs))
        assertTrue(kotlin.math.abs(wordSpring(WordSpringMs - 1)) < 0.001f)
        assertTrue(wordSpring(60.0) > 0.3f)
        assertTrue(WordSpringMs <= GlowReleaseMs + 80)
    }

    @Test
    fun `the seek bar is tall where lines are long and flat in the gaps`() {
        val timeline = buildTimeline(listOf(LyricsEntry(0, "a long line of words sung here"), LyricsEntry(50_000, "short")))
        val bars = lyricProfile(timeline, 100_000, 10)!!
        assertEquals(1f, bars[0])
        assertEquals(0f, bars[3])
        assertTrue(bars[5] in 0.25f..0.5f)
        assertNull(lyricProfile(timeline, 0, 10))
    }

    @Test
    fun `only a second singer changes colour`() {
        val singers = listOf("v1", "v2")
        assertNull(singerColor("v1", singers))
        assertNotNull(singerColor("v2", singers))
        assertNull(singerColor("v1", listOf("v1")))
        assertNull(singerColor(null, singers))
    }

    @Test
    fun `the widget shows the line being sung`() {
        val times = longArrayOf(1000, 5000, 9000)
        assertEquals(-1, tickerIndex(times, 0))
        assertEquals(0, tickerIndex(times, 750))
        assertEquals(0, tickerIndex(times, 4000))
        assertEquals(1, tickerIndex(times, 4750))
        assertEquals(2, tickerIndex(times, 60_000))
    }

    @Test
    fun `the widget copes with a song that has no lyrics`() {
        assertNull(TickerLyrics.None.lineAt(5000))
        assertNull(TickerLyrics.None.waitAfter(5000))
        assertEquals(TickerLine("Song", ""), TickerLyrics.None.opening("Song"))
    }

    @Test
    fun `the widget waits for the next line`() {
        val lyrics = TickerLyrics(listOf("one", "two"), longArrayOf(1000, 5000), 0)
        assertEquals(TickerLine("Song", "one"), lyrics.lineAt(0) ?: lyrics.opening("Song"))
        assertEquals(750L, lyrics.waitAfter(0))
        assertEquals(TickerLine("one", "two"), lyrics.lineAt(1000))
        assertEquals(3750L, lyrics.waitAfter(1000))
        assertNull(lyrics.waitAfter(5000))
    }
}
