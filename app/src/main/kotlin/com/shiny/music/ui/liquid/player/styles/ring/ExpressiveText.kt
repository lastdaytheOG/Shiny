package com.shiny.music.ui.liquid.player.styles.ring

import com.shiny.music.ui.liquid.player.titleMarquee
import android.graphics.Shader
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.LinearGradientShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.shiny.music.lyrics.LyricsEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

internal fun posterType(size: TextUnit, weight: FontWeight = FontWeight.Bold) = TextStyle(
    fontFamily = RingFont,
    fontSize = size,
    lineHeight = size * 0.96f,
    fontWeight = weight,
    letterSpacing = (-0.035).em,
    platformStyle = PlatformTextStyle(includeFontPadding = false),
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
)

internal fun isRtlText(text: CharSequence): Boolean =
    androidx.core.text.TextDirectionHeuristicsCompat.FIRSTSTRONG_LTR.isRtl(text, 0, text.length)

internal fun wordScales(words: List<String>): FloatArray {
    val emphasised = words.withIndex()
        .filter { it.value.length >= 3 }
        .minByOrNull { it.value.length }?.index ?: -1
    return FloatArray(words.size) { i ->
        val length = words[i].length
        when {
            i == emphasised && words.size > 1 -> 1.55f
            length >= 11 -> 0.74f
            length >= 9 -> 0.86f
            else -> 1f
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExpressiveTitle(
    text: String,
    baseSize: TextUnit,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val words = remember(text) { text.split(' ').filter { it.isNotBlank() } }
    val scales = remember(words) { wordScales(words) }
    val rtl = remember(text) { isRtlText(text) }
    val enter = remember(text) { Animatable(0f) }
    BoxWithConstraints(modifier) {
        val density = LocalDensity.current
        val fontFamilyResolver = LocalFontFamilyResolver.current
        val layoutDirection = LocalLayoutDirection.current
        val maxWidth = constraints.maxWidth
        val maxHeight = constraints.maxHeight
        val fitKey = TitleFitKey(text, baseSize, maxWidth, maxHeight, density.density, density.fontScale)

        val fit = remember(text) { mutableStateOf<TextUnit?>(TitleFits.get(fitKey)) }

        LaunchedEffect(fitKey) {
            fit.value = TitleFits.get(fitKey) ?: withContext(Dispatchers.Default) {
                fitTitle(TextMeasurer(fontFamilyResolver, density, layoutDirection, 16), words, scales, text.length, baseSize, maxWidth, maxHeight, density)
            }.also { TitleFits.put(fitKey, it) }
        }
        val fitted = fit.value ?: return@BoxWithConstraints

        LaunchedEffect(text) { enter.animateTo(1f, spring(dampingRatio = 0.78f, stiffness = 180f)) }
        CompositionLocalProvider(LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
            FlowRow(
                modifier = Modifier.titleMarquee(),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(fitted.value.dp * TitleSpacing),
                itemVerticalAlignment = Alignment.Bottom,
            ) {
                words.forEachIndexed { index, word ->
                    Text(
                        text = word,
                        color = color,
                        style = titleWordStyle(fitted, scales[index]),
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.graphicsLayer {
                            val delay = index * 0.09f
                            val p = ((enter.value - delay) / (1f - delay).coerceAtLeast(0.2f)).coerceIn(0f, 1f)
                            translationY = (1f - p) * 30.dp.toPx()
                            alpha = p
                        },
                    )
                }
            }
        }
    }
}

private const val TitleSpacing = 0.24f

private data class TitleFitKey(
    val text: String,
    val baseSize: TextUnit,
    val maxWidth: Int,
    val maxHeight: Int,
    val density: Float,
    val fontScale: Float,
)

private val TitleFits = android.util.LruCache<TitleFitKey, TextUnit>(48)

private fun titleWordStyle(size: TextUnit, scale: Float) =
    posterType(size * scale, if (scale > 1f) FontWeight.Black else FontWeight.Bold)

private fun fitTitle(
    measurer: TextMeasurer,
    words: List<String>,
    scales: FloatArray,
    length: Int,
    baseSize: TextUnit,
    maxWidth: Int,
    maxHeight: Int,
    density: androidx.compose.ui.unit.Density,
): TextUnit {
    var size = baseSize * kotlin.math.sqrt((14f / length.coerceAtLeast(1)).coerceIn(0.52f, 1f))
    repeat(8) {
        if (titleFits(measurer, words, scales, size, maxWidth, maxHeight, density)) return size
        size *= 0.9f
    }
    return size
}

private fun titleFits(
    measurer: TextMeasurer,
    words: List<String>,
    scales: FloatArray,
    size: TextUnit,
    maxWidth: Int,
    maxHeight: Int,
    density: androidx.compose.ui.unit.Density,
): Boolean {
    val spacing = with(density) { (size.value * TitleSpacing).dp.toPx() }
    var rowWidth = 0f
    var rowHeight = 0f
    var total = 0f
    words.forEachIndexed { i, word ->
        val layout = measurer.measure(word, titleWordStyle(size, scales[i]), maxLines = 1, softWrap = false, constraints = Constraints())
        val w = layout.size.width.toFloat()
        if (w > maxWidth) return false
        if (rowWidth > 0f && rowWidth + spacing + w > maxWidth) {
            total += rowHeight
            rowWidth = 0f
            rowHeight = 0f
        }
        rowWidth += (if (rowWidth > 0f) spacing else 0f) + w
        rowHeight = max(rowHeight, layout.size.height.toFloat())
    }
    return total + rowHeight <= maxHeight
}

private class TimedWord(val text: String, val startMs: Long, val endMs: Long)

private fun timedWords(entry: LyricsEntry, nextStartMs: Long?): List<TimedWord> {
    val synced = entry.words?.filter { it.text.isNotBlank() }
    if (!synced.isNullOrEmpty()) {
        return synced.map { TimedWord(it.text.trim(), (it.startTime * 1_000).toLong(), (it.endTime * 1_000).toLong()) }
    }
    val words = entry.text.split(' ').filter { it.isNotBlank() }
    if (words.isEmpty()) return emptyList()
    val lineEnd = (nextStartMs ?: (entry.time + 4_000L)).coerceAtLeast(entry.time + 600L)
    val singing = ((lineEnd - entry.time) * 0.86f).coerceAtMost(words.size * 900f)
    val weights = words.map { it.length + 1.5f }
    val total = weights.sum()
    var cursor = entry.time.toFloat()
    return words.mapIndexed { i, word ->
        val length = singing * weights[i] / total
        TimedWord(word, cursor.toLong(), (cursor + length).toLong()).also { cursor += length }
    }
}

private const val EnterLeadMs = 420L

private const val EnterMs = 560f
private const val EnterStaggerMs = 65f

private const val ExitMs = 460f
private const val ExitStaggerMs = 40f

private const val RiseShare = 0.55f

private const val RiseLeadChars = 0.8f
private const val RiseSpanChars = 3.2f

private const val GapExitDelayMs = 450L

private const val ActiveFadeMs = 450f

private const val GlowAlpha = 0.55f
private const val GlowSoftness = 0.2f

private const val GlowCutoff = 0.04f

private enum class LineSide { LEFT, CENTER, RIGHT }

private fun sideOf(entry: LyricsEntry, duet: Boolean, rtl: Boolean): LineSide {
    if (duet && entry.agent == "v1000") return LineSide.CENTER
    val answering = duet && entry.agent == "v2"
    return if (answering != rtl) LineSide.RIGHT else LineSide.LEFT
}

private fun readsRightToLeft(lines: List<LyricsEntry>): Boolean =
    lines.count { isRtlText(it.text) } * 2 > lines.size

private class WordCell(
    val word: TimedWord,
    val letters: Array<TextLayoutResult>,

    val letterX: FloatArray,
    val width: Float,
    val height: Float,
    val baseline: Float,

    val rest: Float,
    val sizePx: Float,
    val row: Int,

    val charStart: Int,

    val bleed: Float,

    val rtl: Boolean,
) {
    val lift = FloatArray(letters.size)
    val zoom = FloatArray(letters.size)
    val glow = FloatArray(letters.size)
    private var plainBrushes: Array<WordRevealBrush?>? = null
    private var glowBrushes: Array<WordRevealBrush?>? = null

    fun brushFor(index: Int, isGlow: Boolean): WordRevealBrush {
        val array = if (isGlow) {
            glowBrushes ?: arrayOfNulls<WordRevealBrush>(letters.size).also { glowBrushes = it }
        } else {
            plainBrushes ?: arrayOfNulls<WordRevealBrush>(letters.size).also { plainBrushes = it }
        }
        return array[index] ?: WordRevealBrush(rtl).also { array[index] = it }
    }
}

private class WordRevealBrush(
    private val rtl: Boolean,
) : ShaderBrush() {
    private val matrix = android.graphics.Matrix()
    private var shader: Shader? = null
    private var cachedColor: Color = Color.Unspecified
    private var cachedDim: Color = Color.Unspecified
    private var cachedSoft: Float = Float.NaN

    fun configure(color: Color, dim: Color, soft: Float, litX: Float, frontX: Float): WordRevealBrush {
        val safeSoft = soft.coerceAtLeast(1e-3f)
        if (color != cachedColor || dim != cachedDim || safeSoft != cachedSoft) {
            cachedColor = color
            cachedDim = dim
            cachedSoft = safeSoft
            shader = null
        }
        matrix.setTranslate(if (rtl) frontX else litX, 0f)
        shader?.setLocalMatrix(matrix)
        return this
    }

    override fun createShader(size: Size): Shader {
        val fromX = if (rtl) cachedSoft else 0f
        val toX = if (rtl) 0f else cachedSoft
        return LinearGradientShader(
            Offset(fromX, 0f),
            Offset(toX, 0f),
            listOf(cachedColor, cachedDim),
        ).also {
            it.setLocalMatrix(matrix)
            shader = it
        }
    }
}

private enum class WordStage { Waiting, Live, Done }

private fun letterBounds(word: String, graphemes: java.text.BreakIterator): IntArray {
    if (word.isEmpty() || !splitsIntoLetters(word, 0, word.length)) {
        return intArrayOf(0, word.length)
    }
    graphemes.setText(word)
    val bounds = ArrayList<Int>(word.length + 1)
    var at = graphemes.first()
    while (at != java.text.BreakIterator.DONE) {
        bounds += at
        at = graphemes.next()
    }
    return bounds.toIntArray()
}

private fun visualOrder(words: List<TimedWord>, rows: IntArray): IntArray {
    val order = IntArray(words.size) { it }
    val joined = words.joinToString(" ") { it.text }
    if (!java.text.Bidi.requiresBidi(joined.toCharArray(), 0, joined.length)) return order
    val bidi = java.text.Bidi(joined, java.text.Bidi.DIRECTION_DEFAULT_LEFT_TO_RIGHT)
    val levels = ByteArray(words.size)
    var offset = 0
    words.forEachIndexed { i, w ->
        levels[i] = bidi.getLevelAt(offset).toByte()
        offset += w.text.length + 1
    }
    val boxed = Array<Any>(words.size) { it }
    var start = 0
    while (start < words.size) {
        var end = start
        while (end < words.size && rows[end] == rows[start]) end++
        java.text.Bidi.reorderVisually(levels, start, boxed, start, end - start)
        start = end
    }
    return IntArray(words.size) { boxed[it] as Int }
}

private class SubCell(val layout: TextLayoutResult, val alpha: Float, val bleed: Float)

private class LineCells(
    val words: List<WordCell>,
    val spacePx: Float,
    val maxWidth: Float,
    val side: LineSide,
    val subs: List<SubCell>,
    val subGapPx: Float,

    val visual: IntArray = IntArray(words.size) { it },
) {
    val chars = words.sumOf { it.letters.size }
    val x = FloatArray(words.size)
    val y = FloatArray(words.size)
    val scale = FloatArray(words.size)
    val subY = FloatArray(subs.size)

    var totalHeight = 0f
        private set
    private var frameT = Long.MIN_VALUE

    private val liveFrom = LongArray(words.size)
    private val liveUntil = LongArray(words.size)

    init {
        var settled = Long.MIN_VALUE
        words.forEachIndexed { i, cell ->
            val w = cell.word
            settled = max(settled, max(w.startMs, w.endMs))
            liveFrom[i] = w.startMs
            liveUntil[i] = maxOf(settled, w.endMs + ActiveFadeMs.toLong(), w.startMs + growSpanOf(w).toLong()) + 1L
        }
    }

    fun stageAt(index: Int, t: Long): WordStage = when {
        t < liveFrom[index] -> WordStage.Waiting
        t >= liveUntil[index] -> WordStage.Done
        else -> WordStage.Live
    }

    fun drawTimeOf(index: Int, stage: WordStage, t: Long): Long = when (stage) {
        WordStage.Waiting -> liveFrom[index] - 1L
        WordStage.Done -> liveUntil[index]
        WordStage.Live -> t
    }

    fun frameAt(t: Long) {
        if (t == frameT) return
        frameT = t
        var i = 0
        var rowTop = 0f
        var bottom = 0f
        while (i < words.size) {
            val row = words[i].row
            var j = i
            var baseline = 0f
            var height = 0f
            var rowWidth = 0f
            while (j < words.size && words[j].row == row) {
                val w = words[j]
                val s = if (w.rest >= 1f) 1f else w.rest + (1f - w.rest) * grow(w.word, t)
                scale[j] = s
                baseline = max(baseline, w.baseline * s)
                height = max(height, w.height * s)
                rowWidth += w.width * s + (if (j > i) spacePx else 0f)
                j++
            }
            var cx = when (side) {
                LineSide.LEFT -> 0f
                LineSide.CENTER -> (maxWidth - rowWidth) / 2f
                LineSide.RIGHT -> maxWidth - rowWidth
            }

            for (p in i until j) {
                val k = visual[p]
                val w = words[k]
                x[k] = cx
                y[k] = rowTop + baseline - w.baseline * scale[k]
                cx += w.width * scale[k] + spacePx
            }
            bottom = rowTop + height
            rowTop += height * 0.98f
            i = j
        }
        var subTop = bottom
        subs.forEachIndexed { k, sub ->
            subTop += subGapPx
            subY[k] = subTop
            subTop += sub.layout.size.height
        }
        totalHeight = subTop
    }

    fun headAt(t: Long): Float {
        for (w in words) {
            val n = w.letters.size
            if (t < w.word.startMs) return w.charStart.toFloat()
            if (t < w.word.endMs) {
                val span = (w.word.endMs - w.word.startMs).coerceAtLeast(1L)
                return w.charStart + n * ((t - w.word.startMs).toFloat() / span)
            }
        }
        return chars.toFloat()
    }
}

private fun grow(word: TimedWord, t: Long): Float = smootherstep((t - word.startMs) / growSpanOf(word))

private fun growSpanOf(word: TimedWord): Float = max(520f, (word.endMs - word.startMs) * 0.75f)

private fun smoothstep(x: Float): Float {
    val t = x.coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

private fun smootherstep(x: Float): Float {
    val t = x.coerceIn(0f, 1f)
    return t * t * t * (t * (t * 6f - 15f) + 10f)
}

private fun easeOutCubic(x: Float): Float {
    val u = 1f - x.coerceIn(0f, 1f)
    return 1f - u * u * u
}

private fun measureLine(
    measurer: TextMeasurer,
    entry: LyricsEntry,
    nextStartMs: Long?,
    maxWidth: Float,
    maxHeight: Float,
    basePx: Float,
    density: androidx.compose.ui.unit.Density,
    color: Color,
    side: LineSide,
    reading: String?,
    translation: String?,
): LineCells {
    val words = timedWords(entry, nextStartMs)
    val subGap = with(density) { 6.dp.toPx() }
    if (words.isEmpty()) return LineCells(emptyList(), 0f, maxWidth, side, emptyList(), subGap)

    val subPx = (basePx * 0.3f).coerceIn(with(density) { 13.sp.toPx() }, with(density) { 19.sp.toPx() })

    val align = when (side) {
        LineSide.LEFT -> TextAlign.Left
        LineSide.CENTER -> TextAlign.Center
        LineSide.RIGHT -> TextAlign.Right
    }
    val subWidth = maxWidth.roundToInt().coerceAtLeast(1)
    val subs = listOfNotNull(reading?.let { it to 0.74f }, translation?.let { it to 0.56f }).map { (text, alpha) ->
        val style = TextStyle(
            fontFamily = RingFont,
            fontSize = with(density) { subPx.toSp() },
            lineHeight = with(density) { (subPx * 1.22f).toSp() },
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.02).em,
            color = color,
            textAlign = align,
        )
        val layout = measurer.measure(
            text = text,
            style = style,
            maxLines = 2,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            constraints = Constraints(maxWidth = subWidth),
        )
        SubCell(layout, alpha, with(density) { 14.dp.toPx() })
    }
    val subsHeight = subs.sumOf { it.layout.size.height } + subs.size * subGap
    val lineHeightBudget = (maxHeight - subsHeight).coerceAtLeast(maxHeight * 0.45f)

    val scales = wordScales(words.map { it.text })
    fun style(i: Int, base: Float) = posterType(with(density) { (base * scales[i]).toSp() }, FontWeight.Bold).copy(color = color)
    var base = basePx
    var attempt = 0
    while (true) {
        val wholes = words.mapIndexed { i, w ->
            measurer.measure(w.text, style(i, base), maxLines = 1, softWrap = false, constraints = Constraints())
        }
        val space = base * 0.26f
        val rows = IntArray(words.size)
        var x = 0f
        var row = 0
        var rowHeight = 0f
        var total = 0f
        var widest = 0f
        wholes.forEachIndexed { i, layout ->
            val ww = layout.size.width.toFloat()
            if (x > 0f && x + ww > maxWidth) {
                total += rowHeight * 0.98f
                rowHeight = 0f
                x = 0f
                row++
            }
            rows[i] = row
            x += ww + space
            rowHeight = max(rowHeight, layout.size.height.toFloat())
            widest = max(widest, ww)
        }
        total += rowHeight
        if ((widest <= maxWidth && total <= lineHeightBudget) || attempt >= 10) {
            var charStart = 0
            val graphemes = java.text.BreakIterator.getCharacterInstance()
            val cells = words.mapIndexed { i, w ->
                val whole = wholes[i]
                val st = style(i, base)
                val bounds = letterBounds(w.text, graphemes)
                val pieces = bounds.size - 1
                val letters = if (pieces == 1) arrayOf(whole) else Array(pieces) { k ->
                    measurer.measure(w.text.substring(bounds[k], bounds[k + 1]), st, maxLines = 1, softWrap = false, constraints = Constraints())
                }

                val letterX = if (pieces == 1) FloatArray(1) else FloatArray(pieces) { k ->
                    whole.getHorizontalPosition(bounds[k], usePrimaryDirection = true)
                }
                val sizePx = base * scales[i]
                WordCell(
                    word = w,
                    letters = letters,
                    letterX = letterX,
                    width = whole.size.width.toFloat(),
                    height = whole.size.height.toFloat(),
                    baseline = whole.firstBaseline,
                    rest = if (scales[i] > 1f) 1f / scales[i] else 1f,
                    sizePx = sizePx,
                    row = rows[i],
                    charStart = charStart,
                    bleed = sizePx * 0.45f + with(density) { 14.dp.toPx() },
                    rtl = pieces == 1 && isRtlText(w.text),
                ).also { charStart += pieces }
            }
            return LineCells(cells, space, maxWidth, side, subs, subGap, visualOrder(words, rows))
        }
        base *= 0.88f
        attempt++
    }
}

private fun enterTimes(lines: List<LyricsEntry>): LongArray = LongArray(lines.size) { i ->
    val start = lines[i].time
    if (i == 0) (if (start < MinInterludeGapMs) 0L else start - EnterLeadMs)
    else (start - EnterLeadMs).coerceAtLeast(lines[i - 1].time)
}

private class Interlude(val startMs: Long, val endMs: Long, val afterIndex: Int, val side: LineSide)

private fun interludesOf(lines: List<LyricsEntry>, ends: LongArray, enterAts: LongArray, duet: Boolean, rtl: Boolean): List<Interlude> {
    if (lines.isEmpty()) return emptyList()
    val gaps = ArrayList<Interlude>()
    if (lines[0].time >= MinInterludeGapMs) {
        gaps += Interlude(300L, enterAts[0], -1, sideOf(lines[0], duet, rtl))
    }
    for (i in 0 until lines.lastIndex) {
        val next = i + 1
        if (lines[next].time - ends[i] >= MinInterludeGapMs) {
            val start = ends[i] + GapExitDelayMs + 250L
            if (enterAts[next] - start > 1_500L) gaps += Interlude(start, enterAts[next], i, sideOf(lines[next], duet, rtl))
        }
    }
    return gaps
}

private fun lastAtOrBefore(times: LongArray, t: Long): Int {
    var lo = 0
    var hi = times.lastIndex
    var found = -1
    while (lo <= hi) {
        val mid = (lo + hi) ushr 1
        if (times[mid] <= t) {
            found = mid
            lo = mid + 1
        } else hi = mid - 1
    }
    return found
}

private data class LineKey(val index: Int, val reading: String?, val translation: String?)

private class LineCache {
    private val measured = LinkedHashMap<LineKey, LineCells>()

    private val landed = androidx.compose.runtime.mutableIntStateOf(0)

    fun has(key: LineKey): Boolean = key in measured

    fun cellsFor(key: LineKey): LineCells? {
        landed.intValue
        return measured[key] ?: measured.entries.lastOrNull { it.key.index == key.index }?.value
    }

    fun put(key: LineKey, cells: LineCells, shows: Boolean) {
        measured[key] = cells
        if (shows) landed.intValue++
    }

    fun keepOnly(indices: IntRange) {
        measured.keys.retainAll { it.index in indices }
    }
}

private fun readingOf(roman: String?, ruby: List<RubyToken>?, text: String): String? =
    roman?.takeIf { it.isNotBlank() && it != text }
        ?: ruby?.joinToString(" ") { it.text.trim() }?.takeIf { it.isNotBlank() && it != text }

@Composable
fun ExpressiveLyrics(
    lines: List<LyricsEntry>,
    position: LivePosition,
    color: Color,
    baseSize: TextUnit,
    modifier: Modifier = Modifier,
    dimAlpha: Float = 0.32f,
) {
    val lyricStyle = com.shiny.music.ui.liquid.customize.CustomizeLook.lyricsStyle
    val glowAllowed = lyricStyle.glow && com.shiny.music.ui.liquid.customize.CustomizeLook.elementBlur
    val density = LocalDensity.current
    val fontFamilyResolver = LocalFontFamilyResolver.current
    val layoutDirection = LocalLayoutDirection.current

    val duet = remember(lines) { lines.map { it.agent ?: "v1" }.distinct().size > 1 }
    val rtl = remember(lines) { readsRightToLeft(lines) }
    val enterAts = remember(lines) { enterTimes(lines) }
    val ends = remember(lines) {
        LongArray(lines.size) { i ->
            timedWords(lines[i], lines.getOrNull(i + 1)?.time).lastOrNull()?.endMs ?: lines[i].time
        }
    }
    val interludes = remember(lines, ends, enterAts, duet, rtl) { interludesOf(lines, ends, enterAts, duet, rtl) }

    val overlaps = remember(lines, ends, enterAts) {
        BooleanArray(lines.size) { i -> i < lines.lastIndex && ends[i] - 100L > enterAts[i + 1] }
    }

    val exitAts = remember(lines, ends, enterAts, interludes, overlaps) {
        Array(lines.size) { index ->
            val next = index + 1
            when {
                next !in lines.indices -> null

                interludes.any { it.afterIndex == index } -> (ends[index] + GapExitDelayMs).coerceAtMost(enterAts[next])

                overlaps[index] -> ends[index] + 150L

                else -> (ends[index] - 100L).coerceIn(enterAts[next], max(enterAts[next], lines[next].time))
            }
        }
    }
    val shown by remember(lines, position) {
        derivedStateOf { lastAtOrBefore(enterAts, position.positionMs()) }
    }

    val first by remember(lines, position, exitAts) {
        derivedStateOf {
            val t = position.positionMs()
            val top = lastAtOrBefore(enterAts, t)
            var firstOn = top
            var j = top - 1
            while (j >= 0 && top - j <= 3) {
                val exit = exitAts[j] ?: break
                val gone = t >= exit + ExitMs + 12 * ExitStaggerMs + 120L
                if (!gone) firstOn = j else if (!overlaps[j]) break
                j--
            }
            firstOn
        }
    }
    val gap by remember(interludes, position) {
        derivedStateOf {
            val t = position.positionMs()
            interludes.firstOrNull { t >= it.startMs - 150L && t < it.endMs + 700L }
        }
    }
    BoxWithConstraints(modifier = modifier) {
        val density = LocalDensity.current
        val widthPx = constraints.maxWidth.toFloat()
        val heightPx = if (constraints.hasBoundedHeight) constraints.maxHeight.toFloat() else widthPx
        val basePx = with(density) { baseSize.toPx() }
        val stackGapPx = basePx * 0.28f
        val cache = remember(lines, widthPx, heightPx, basePx, color) { LineCache() }
        val lineMeasurer = remember(fontFamilyResolver, density, layoutDirection) {
            TextMeasurer(fontFamilyResolver, density, layoutDirection, 128)
        }

        suspend fun measure(key: LineKey): LineCells = withContext(Dispatchers.Default) {
            val index = key.index

            val shared = overlaps[index] || (index > 0 && overlaps[index - 1])
            val budget = if (shared) (heightPx * 0.94f - stackGapPx) / 2f else heightPx * 0.94f
            measureLine(
                lineMeasurer, lines[index], lines.getOrNull(index + 1)?.time,
                widthPx, budget, basePx, density, color, sideOf(lines[index], duet, rtl), key.reading, key.translation,
            )
        }

        androidx.compose.runtime.LaunchedEffect(shown, cache) {
            androidx.compose.runtime.withFrameMillis { }
            cache.keepOnly((first - 1)..(shown + 1))
            val next = shown + 1
            if (next in lines.indices) {
                val e = lines[next]
                val reading = readingOf(e.romanizedTextFlow.value, null, e.text)
                val translation = e.translatedTextFlow.value?.takeIf { it.isNotBlank() && it != e.text }
                val key = LineKey(next, reading, translation)

                if (!cache.has(key)) cache.put(key, measure(key), shows = false)
            }
        }

        gap?.let { interlude ->
            androidx.compose.runtime.key(interlude.startMs) {
                InterludeRow(interlude, position, color, baseSize)
            }
        }

        if (shown in lines.indices) {
            val above = ArrayList<LineCells>()
            val aboveExits = ArrayList<Long>()
            for (index in first.coerceAtLeast(0)..shown) {
                androidx.compose.runtime.key(index) {
                    val entry = lines[index]
                    val roman by entry.romanizedTextFlow.collectAsState()
                    val ruby: List<RubyToken>? = null
                    val translated by entry.translatedTextFlow.collectAsState()
                    val key = LineKey(
                        index,
                        readingOf(roman, ruby, entry.text),
                        translated?.takeIf { it.isNotBlank() && it != entry.text },
                    )

                    if (!cache.has(key)) {
                        androidx.compose.runtime.LaunchedEffect(key, cache) { cache.put(key, measure(key), shows = true) }
                    }
                    val cells = cache.cellsFor(key)
                    if (cells != null) {
                        val pushers = above.toList()
                        val pusherExits = aboveExits.toList()
                        LyricLine(
                            cells = cells,
                            enterAt = enterAts[index],
                            exitAt = exitAts[index],
                            position = position,
                            color = color,
                            dimAlpha = dimAlpha,
                            glowEnabled = glowAllowed,
                            offsetY = { t ->
                                var y = 0f
                                for (k in pushers.indices) {
                                    val holder = pushers[k]
                                    holder.frameAt(t)
                                    val hold = 1f - smootherstep((t - pusherExits[k]) / ExitMs)
                                    y += (holder.totalHeight + stackGapPx) * hold
                                }
                                y
                            },
                        )
                        val exit = exitAts[index]
                        if (overlaps[index] && exit != null) {
                            above += cells
                            aboveExits += exit
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InterludeRow(gap: Interlude, position: LivePosition, color: Color, baseSize: TextUnit) {
    val visible by remember(gap, position) {
        derivedStateOf {
            val t = position.positionMs()
            t >= gap.startMs && t < gap.endMs
        }
    }
    val provider = remember(position) { { position.positionMs() } }
    val scale = (baseSize.value / 30f).coerceIn(1f, 1.8f)
    val origin = when (gap.side) {
        LineSide.LEFT -> 0f
        LineSide.CENTER -> 0.5f
        LineSide.RIGHT -> 1f
    }
    LyricsInterludeDots(
        startMs = gap.startMs,
        endMs = gap.endMs,
        positionProvider = provider,
        accentColor = color,
        visible = visible,
        alignment = when (gap.side) {
            LineSide.LEFT -> LyricsAlignment.START
            LineSide.CENTER -> LyricsAlignment.CENTER
            LineSide.RIGHT -> LyricsAlignment.END
        },
        modifier = Modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(origin, 0f)
            }

            .layout { measurable, constraints ->
                val pad = LyricsHeaderArtX.roundToPx()
                val wide = constraints.maxWidth + pad * 2
                val p = measurable.measure(constraints.copy(minWidth = wide, maxWidth = wide))
                layout(constraints.maxWidth, p.height) { p.place(-pad, 0) }
            },
    )
}

@Composable
private fun LyricLine(
    cells: LineCells,
    enterAt: Long,
    exitAt: Long?,
    position: LivePosition,
    color: Color,
    dimAlpha: Float,
    glowEnabled: Boolean = true,

    offsetY: (Long) -> Float = { 0f },
) {
    val density = LocalDensity.current
    val blurIn = with(density) { 10.dp.toPx() }
    val blurOut = with(density) { 12.dp.toPx() }
    val dim = color.copy(alpha = color.alpha * dimAlpha)

    val gpuGlow = glowEnabled && android.os.Build.VERSION.SDK_INT >= 31

    fun GraphicsLayerScope.motion(order: Int, t: Long, liftPx: Float, x: Float, y: Float, bleed: Float, mayGlow: Boolean) {
        val e = easeOutCubic((t - enterAt - order * EnterStaggerMs) / EnterMs)
        val out = if (exitAt == null) 0f else smoothstep((t - exitAt - order * ExitStaggerMs) / ExitMs)
        translationX = x - bleed
        translationY = y + offsetY(t) - bleed + (1f - e) * liftPx * 0.55f - out * out * liftPx * 0.9f
        alpha = (e * (1f - out)).coerceIn(0f, 1f)
        val zoom = (0.94f + 0.06f * e) * (1f + 0.08f * out)
        scaleX = zoom
        scaleY = zoom

        renderEffect = if (android.os.Build.VERSION.SDK_INT >= 31 && com.shiny.music.ui.liquid.customize.CustomizeLook.elementBlur) {
            BlurEffectCache.get((1f - e) * blurIn + out * blurOut, Shader.TileMode.DECAL)
        } else null

        compositingStrategy = if (renderEffect == null && !mayGlow && alpha > 0.95f) CompositingStrategy.ModulateAlpha else CompositingStrategy.Auto
    }

    cells.words.forEachIndexed { w, cell ->
        androidx.compose.runtime.key(w) {
            val stage = remember(cells, w, position) { derivedStateOf { cells.stageAt(w, position.positionMs()) } }
            val glowLayer = if (gpuGlow) rememberGraphicsLayer() else null
            androidx.compose.foundation.layout.Spacer(
                modifier = Modifier
                    .layout { measurable, _ ->
                        val p = measurable.measure(
                            Constraints.fixed(
                                (cell.width + cell.bleed * 2f).roundToInt().coerceAtLeast(1),
                                (cell.height + cell.bleed * 2f).roundToInt().coerceAtLeast(1),
                            )
                        )
                        layout(0, 0) {
                            p.placeWithLayer(0, 0) {
                                val t = position.positionMs()
                                cells.frameAt(t)
                                motion(w, t, cell.sizePx, cells.x[w], cells.y[w], cell.bleed, mayGlow = stage.value == WordStage.Live)
                            }
                        }
                    }
                    .drawBehind {
                        val now = stage.value
                        val t = cells.drawTimeOf(w, now, if (now == WordStage.Live) position.positionMs() else 0L)
                        cells.frameAt(t)
                        drawWord(cell, cells.scale[w], cells.headAt(t), t, color, dim, glowLayer, glowEnabled)
                    },
            )
        }
    }
    cells.subs.forEachIndexed { k, sub ->
        androidx.compose.foundation.layout.Spacer(
            modifier = Modifier
                .layout { measurable, _ ->
                    val p = measurable.measure(
                        Constraints.fixed(
                            (sub.layout.size.width + sub.bleed * 2f).roundToInt().coerceAtLeast(1),
                            (sub.layout.size.height + sub.bleed * 2f).roundToInt().coerceAtLeast(1),
                        )
                    )
                    layout(0, 0) {
                        p.placeWithLayer(0, 0) {
                            val t = position.positionMs()
                            cells.frameAt(t)

                            motion(cells.words.size + k, t, sub.layout.size.height * 1.6f, 0f, cells.subY[k], sub.bleed, mayGlow = false)
                        }
                    }
                }
                .drawBehind {
                    drawText(sub.layout, color = color.copy(alpha = color.alpha * sub.alpha), topLeft = Offset(sub.bleed, sub.bleed), shadow = Shadow.None)
                },
        )
    }
}

private fun DrawScope.drawWord(cell: WordCell, scale: Float, head: Float, t: Long, color: Color, dim: Color, glowLayer: GraphicsLayer?, glowEnabled: Boolean) {
    val word = cell.word
    val n = cell.letters.size
    if (n == 0) return
    val k = (head - cell.charStart).coerceIn(0f, n.toFloat())
    val through = k / n
    val wordRise = smootherstep(through / 0.85f)

    val soft = cell.width / n * 1.15f
    val idx = k.toInt().coerceAtMost(n - 1)
    val letterRight = if (idx + 1 < n) cell.letterX[idx + 1] else cell.width
    val frontAtHead = if (k >= n) cell.width else cell.letterX[idx] + (letterRight - cell.letterX[idx]) * (k - idx)
    val front = frontAtHead + soft * through
    val litFrom = front - soft
    val span = (word.endMs - word.startMs).coerceAtLeast(1L).toFloat()

    val hold = smoothstep((span / n - 140f) / 200f)
    val within = ((t - word.startMs) / span).coerceIn(0f, 1f)
    val swellEnvelope = hold * smootherstep(within / 0.2f) * smootherstep((1f - within) / 0.12f)

    val active = smootherstep(through / 0.15f) * (1f - smootherstep((t - word.endMs) / ActiveFadeMs))

    var glowing = false
    for (i in 0 until n) {
        val lx = cell.letterX[i]
        val lw = cell.letters[i].size.width.toFloat()
        val c = i.toFloat()
        val letterRise = if (k >= n) 1f else smootherstep((k - c + RiseLeadChars) / RiseSpanChars)
        val rise = wordRise + (letterRise - wordRise) * RiseShare

        val d = k - (c + 0.5f)
        val wave = smootherstep((d + 1.6f) / 1.6f) * (1f - smootherstep(d / 3.2f)) * active
        val swell = swellEnvelope * smootherstep((k - c + 0.35f) / 1.4f)
        cell.lift[i] = (rise * 0.07f + wave * 0.025f + swell * 0.02f) * cell.sizePx
        cell.zoom[i] = 1f + wave * 0.035f + swell * 0.07f
        val lit = ((front - (lx + lw / 2f)) / soft).coerceIn(0f, 1f)

        val glow = if (lx >= front) 0f else (active * lit * 0.8f + swell * 0.5f).coerceIn(0f, 1f)
        cell.glow[i] = if (glow > GlowCutoff) glow else 0f
        if (glow > GlowCutoff) glowing = true
    }

    if (glowEnabled && glowing && glowLayer != null) {
        val fx = BlurEffectCache.element(cell.sizePx * GlowSoftness * scale, Shader.TileMode.DECAL)
        if (glowLayer.renderEffect !== fx) glowLayer.renderEffect = fx
        glowLayer.record { drawLetters(cell, scale, litFrom, front, soft, color, dim, LetterPass.Glow) }
        drawLayer(glowLayer)
    }
    drawLetters(cell, scale, litFrom, front, soft, color, dim, if (!glowEnabled) LetterPass.Plain else if (glowLayer == null) LetterPass.Shadowed else LetterPass.Plain)
}

private enum class LetterPass {
    Plain,

    Shadowed,

    Glow,
}

private fun DrawScope.drawLetters(cell: WordCell, scale: Float, litFrom: Float, front: Float, soft: Float, color: Color, dim: Color, pass: LetterPass) {
    withTransform({
        translate(cell.bleed, cell.bleed)
        scale(scale, scale, pivot = Offset.Zero)
    }) {
        for (i in cell.letters.indices) {
            val glow = cell.glow[i]
            if (pass == LetterPass.Glow && glow == 0f) continue
            val layout = cell.letters[i]
            val lx = cell.letterX[i]
            val lw = layout.size.width.toFloat()
            val lh = layout.size.height.toFloat()
            val zoom = cell.zoom[i]

            val shadow = if (pass == LetterPass.Shadowed && glow > 0f) {
                Shadow(color.copy(alpha = GlowAlpha * glow), Offset.Zero, cell.sizePx * GlowSoftness)
            } else Shadow.None
            withTransform({
                translate(lx, -cell.lift[i])
                scale(zoom, zoom, pivot = Offset(lw / 2f, lh * 0.85f))
            }) {
                when {
                    lx + lw <= litFrom -> drawText(
                        layout,
                        color = if (pass == LetterPass.Glow) color.copy(alpha = GlowAlpha * glow) else color,
                        shadow = shadow,
                    )
                    lx >= front -> drawText(layout, color = dim, shadow = Shadow.None)
                    else -> {
                        val litX = if (cell.rtl) cell.width - litFrom - lx else litFrom - lx
                        val frontX = if (cell.rtl) cell.width - front - lx else front - lx

                        drawText(
                            layout,
                            brush = cell.brushFor(i, isGlow = (pass == LetterPass.Glow)).configure(color, dim, soft, litX, frontX),
                            alpha = if (pass == LetterPass.Glow) GlowAlpha * glow else Float.NaN,
                            shadow = shadow,
                        )
                    }
                }
            }
        }
    }
}

internal fun Dp.asSp(density: androidx.compose.ui.unit.Density): TextUnit = with(density) { this@asSp.toSp() }

internal val LyricsBase = 46.sp
