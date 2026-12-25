package com.shiny.music.ui.liquid.player

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.graphics.Color
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.shiny.music.extensions.toEnum
import com.shiny.music.utils.PreferencesSnapshot
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

object LyricsFxPrefs {
    val Layout = stringPreferencesKey("lyricsFxLayout")
    val Spring = booleanPreferencesKey("lyricsFxSpring")
    val Breathe = booleanPreferencesKey("lyricsFxBreathe")
    val Syllables = booleanPreferencesKey("lyricsFxSyllables")
    val Background = stringPreferencesKey("lyricsFxBackground")
    val Duet = booleanPreferencesKey("lyricsFxDuet")
    val Voice = booleanPreferencesKey("lyricsFxVoice")
    val TapWord = booleanPreferencesKey("lyricsFxTapWord")
    val ShapedBar = booleanPreferencesKey("lyricsFxShapedBar")
    val HoldToShare = booleanPreferencesKey("lyricsFxHoldToShare")
    val LockScreen = booleanPreferencesKey("lyricsFxLockScreen")
}

enum class LyricsLayout(val title: String) {
    Page("Page"),
    Single("Single line"),
    Cards("Cards"),
}

enum class LyricsBackground(val title: String) {
    Player("Player"),
    Drift("Drift"),
    Scenes("Scenes"),
}

@Immutable
data class LyricsEffects(
    val layout: LyricsLayout = LyricsLayout.Page,
    val spring: Boolean = false,
    val breathe: Boolean = false,
    val syllables: Boolean = false,
    val background: LyricsBackground = LyricsBackground.Player,
    val duet: Boolean = false,
    val voice: Boolean = false,
    val tapWord: Boolean = false,
    val holdToShare: Boolean = false,
) {
    fun still() = copy(spring = false, breathe = false)
}

object LyricsFx {
    private fun on(key: androidx.datastore.preferences.core.Preferences.Key<Boolean>) = PreferencesSnapshot.read(key, false)

    private val effectsState = derivedStateOf {
        LyricsEffects(
            layout = PreferencesSnapshot.readString(LyricsFxPrefs.Layout).toEnum(LyricsLayout.Page),
            spring = on(LyricsFxPrefs.Spring),
            breathe = on(LyricsFxPrefs.Breathe),
            syllables = on(LyricsFxPrefs.Syllables),
            background = PreferencesSnapshot.readString(LyricsFxPrefs.Background).toEnum(LyricsBackground.Player),
            duet = on(LyricsFxPrefs.Duet),
            voice = on(LyricsFxPrefs.Voice),
            tapWord = on(LyricsFxPrefs.TapWord),
            holdToShare = on(LyricsFxPrefs.HoldToShare),
        )
    }
    private val shapedBarState = derivedStateOf { on(LyricsFxPrefs.ShapedBar) }

    val effects: LyricsEffects get() = effectsState.value
    val shapedBar: Boolean get() = shapedBarState.value
}

internal const val WordSpringMs = 450.0

internal fun wordSpring(sinceStart: Double): Float {
    if (sinceStart <= 0.0 || sinceStart >= WordSpringMs) return 0f
    return (sin(2 * PI * sinceStart / 300.0) * exp(-sinceStart / 130.0) * (1 - sinceStart / WordSpringMs)).toFloat()
}

private const val Vowels = "aeiouyàáâãäåæèéêëìíîïòóôõöøœùúûüýÿ"

internal fun syllableCuts(word: String): List<Int> {
    if (word.length < 4 || word.any { it.isLetter() && Character.UnicodeScript.of(it.code) != Character.UnicodeScript.LATIN }) return emptyList()
    val lower = word.lowercase()
    val nuclei = ArrayList<IntRange>()
    var i = 0
    while (i < lower.length) {
        if (lower[i] in Vowels) {
            val from = i
            while (i + 1 < lower.length && lower[i + 1] in Vowels) i++
            nuclei += from..i
        }
        i++
    }
    val lastLetter = lower.indexOfLast { it.isLetter() }
    if (nuclei.size > 1 && nuclei.last().first == lastLetter && lower[lastLetter] == 'e' && !lower.endsWith("le")) {
        nuclei.removeAt(nuclei.lastIndex)
    }
    return nuclei.zipWithNext { a, b ->
        val consonants = b.first - a.last - 1
        if (consonants <= 1) b.first - consonants else b.first - 1
    }
}

internal fun LyricLineTiming.withSyllables(): LyricLineTiming {
    val starts = ArrayList<Long>()
    val ends = ArrayList<Long>()
    val from = ArrayList<Int>()
    val to = ArrayList<Int>()
    var changed = false
    for (i in 0 until pieceCount) {
        val a = pieceFrom[i]
        val b = pieceTo[i]
        val span = pieceEnd[i] - pieceStart[i]
        val whole = wordFirst[i] == i && (i == pieceCount - 1 || wordFirst[i + 1] == i + 1)
        val cuts = if (whole && b > a && span >= 240L) syllableCuts(text.substring(a, b)) else emptyList()
        if (cuts.isEmpty()) {
            starts += pieceStart[i]; ends += pieceEnd[i]; from += a; to += b
            continue
        }
        changed = true
        val edges = listOf(0) + cuts + (b - a)
        val weights = edges.zipWithNext().mapIndexed { n, (x, y) -> (y - x) * if (n == edges.size - 2) 1.5 else 1.0 }
        val total = weights.sum()
        var passed = 0.0
        weights.forEachIndexed { n, weight ->
            starts += pieceStart[i] + (span * passed / total).toLong()
            passed += weight
            ends += pieceStart[i] + (span * passed / total).toLong()
            from += a + edges[n]
            to += a + edges[n + 1]
        }
    }
    if (!changed) return this
    return LyricLineTiming(
        text, start, nextStart, starts.toLongArray(), ends.toLongArray(), from.toIntArray(), to.toIntArray(), agent,
    )
}

internal fun LyricTimeline.withSyllables() = LyricTimeline(lines.map { it.withSyllables() })

internal class LyricSections(val sectionOf: IntArray, val seeds: IntArray)

internal fun lyricSections(timeline: LyricTimeline, minLines: Int = 3): LyricSections {
    fun key(text: String) = text.lowercase().filter { it.isLetterOrDigit() }
    val keys = timeline.lines.map { key(it.text) }
    val counts = keys.groupingBy { it }.eachCount()
    val sectionOf = IntArray(keys.size)
    val seeds = ArrayList<Int>()
    var startedAt = 0
    keys.forEachIndexed { i, k ->
        val repeated = (counts[k] ?: 0) > 1
        val afterBreak = i > 0 && timeline.lines[i - 1].interlude
        val turned = i > 0 && repeated != ((counts[keys[i - 1]] ?: 0) > 1)
        if (i == 0 || afterBreak || (turned && i - startedAt >= minLines)) {
            seeds += k.hashCode()
            startedAt = i
        }
        sectionOf[i] = seeds.lastIndex
    }
    return LyricSections(sectionOf, seeds.toIntArray())
}

internal fun lyricProfile(timeline: LyricTimeline, durationMs: Long, buckets: Int): FloatArray? {
    if (durationMs <= 0L || timeline.size == 0 || buckets <= 0) return null
    val out = FloatArray(buckets)
    val longest = timeline.lines.maxOf { it.text.length }.coerceAtLeast(1)
    timeline.lines.forEach { line ->
        val first = (line.start * buckets / durationMs).toInt().coerceIn(0, buckets - 1)
        val last = (line.end * buckets / durationMs).toInt().coerceIn(first, buckets - 1)
        val height = 0.25f + 0.75f * line.text.length / longest
        for (b in first..last) out[b] = maxOf(out[b], height)
    }
    return out
}

private val DuetInks = listOf(Color(0xFF9AD8FF), Color(0xFFFFC48F), Color(0xFFCDB8FF))

internal fun singersOf(timeline: LyricTimeline): List<String> = timeline.lines.mapNotNull { it.agent }.distinct()

internal fun singerColor(agent: String?, singers: List<String>): Color? {
    if (singers.size < 2 || agent == null) return null
    val at = singers.indexOf(agent)
    return if (at <= 0) null else DuetInks[(at - 1) % DuetInks.size]
}
