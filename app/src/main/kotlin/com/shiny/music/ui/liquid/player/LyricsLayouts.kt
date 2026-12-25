package com.shiny.music.ui.liquid.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.shiny.music.ui.liquid.LiquidTypography
import com.shiny.music.ui.liquid.appearance.rememberReducedMotion
import com.shiny.music.ui.liquid.customize.CustomizeLook
import kotlin.math.abs
import kotlinx.coroutines.flow.collectLatest

@Stable
internal class LyricsKit(
    val motion: LyricsMotion,
    val measurer: TextMeasurer,
    val glow: Boolean,
    val rise: Boolean,
    val look: LyricsLook,
    val fx: LyricsEffects,
    val voice: LyricsVoice?,
    val singers: List<String>,
    val onSeekLine: (Int) -> Unit,
    val onSeekTime: (Long) -> Unit,
    val onShare: ((Int) -> Unit)?,
) {
    fun styleFor(index: Int, base: TextStyle): TextStyle {
        val style = look.apply(base)
        val singer = if (fx.duet) singerColor(motion.timeline.lines[index].agent, singers) else null
        return if (singer == null) style else style.copy(color = singer)
    }
}

@Composable
internal fun InkLine(kit: LyricsKit, index: Int, style: TextStyle, modifier: Modifier = Modifier) {
    val line = kit.motion.timeline.lines[index]
    val touch = remember { InkTouch() }
    val taps = if (!kit.fx.tapWord) Modifier else Modifier.pointerInput(kit, index) {
        detectTapGestures(
            onLongPress = kit.onShare?.let { share -> { share(index) } },
            onTap = { at ->
                val piece = touch.ink?.pieceAt(at.x, at.y) ?: -1
                if (piece < 0) kit.onSeekLine(index) else kit.onSeekTime(line.pieceStart[line.wordFirst[piece]])
            },
        )
    }
    Spacer(
        modifier
            .then(taps)
            .lyricInk(line, index, kit.motion, kit.measurer, style, kit.glow, kit.rise, kit.fx.spring, kit.voice, touch)
            .clearAndSetSemantics { contentDescription = line.text },
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun Modifier.lyricTap(kit: LyricsKit, index: Int): Modifier {
    val interaction = remember { MutableInteractionSource() }
    return combinedClickable(
        interactionSource = interaction,
        indication = null,
        onLongClick = kit.onShare?.let { share -> { share(index) } },
        onClick = { kit.onSeekLine(index) },
    )
}

private fun Modifier.lineInkAlpha(kit: LyricsKit, index: Int): Modifier = graphicsLayer {
    val motion = kit.motion
    val line = motion.timeline.lines[index]
    val live = motion.isLive(index)
    val t = if (live && line.interlude) motion.time else motion.timeNow
    alpha = lineAlpha(line, index, motion.cursor, live, t, motion.words, 0f)
    compositingStrategy = CompositingStrategy.ModulateAlpha
}

@Composable
internal fun SingleLineLyrics(kit: LyricsKit, contentPadding: PaddingValues, horizontalPadding: Dp) {
    val motion = kit.motion
    val lines = motion.timeline.lines
    val current by remember(motion) { derivedStateOf { motion.line } }
    val instant = rememberReducedMotion() || !CustomizeLook.animations
    AnimatedContent(
        targetState = current,
        transitionSpec = {
            if (instant) {
                fadeIn(snap()) togetherWith fadeOut(snap())
            } else {
                (fadeIn(tween(300, delayMillis = 60)) + slideInVertically(tween(420)) { it / 14 }) togetherWith
                    (fadeOut(tween(180)) + slideOutVertically(tween(300)) { -it / 14 })
            }
        },
        label = "singleLyric",
        modifier = Modifier.fillMaxSize().padding(contentPadding),
    ) { index ->
        Column(
            Modifier.fillMaxSize().padding(horizontal = horizontalPadding),
            verticalArrangement = Arrangement.Center,
        ) {
            val base = LiquidTypography.lyrics
            if (index in lines.indices) {
                val factor = when (lines[index].text.length) {
                    in 0..32 -> 1.45f
                    in 33..64 -> 1.2f
                    else -> 1f
                }
                val large = remember(kit, index) {
                    kit.styleFor(index, base.copy(fontSize = base.fontSize * factor, lineHeight = base.lineHeight * factor))
                }
                Box(Modifier.fillMaxWidth().lyricTap(kit, index).lineInkAlpha(kit, index).breathing(kit, index)) {
                    InkLine(kit, index, large)
                }
            }
            val next = index + 1
            if (next in lines.indices) {
                Spacer(Modifier.height(26.dp))
                val small = remember(kit, next) {
                    kit.styleFor(next, base.copy(fontSize = base.fontSize * 0.72f, lineHeight = base.lineHeight * 0.76f))
                }
                androidx.compose.material3.Text(
                    text = lines[next].text,
                    style = small,
                    maxLines = 3,
                    modifier = Modifier.lyricTap(kit, next).graphicsLayer { alpha = 0.34f },
                )
            }
        }
    }
}

internal fun Modifier.breathing(kit: LyricsKit, index: Int): Modifier =
    if (!kit.fx.breathe) this else graphicsLayer {
        val near = 1f - abs(index - kit.motion.cursor)
        if (near > 0f) {
            val wave = kotlin.math.sin(kit.motion.time / 1000.0 * 2.0 * Math.PI / 3.2).toFloat()
            val s = 1f + near * (0.006f + 0.006f * wave)
            scaleX = s
            scaleY = s
            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f)
        }
        compositingStrategy = CompositingStrategy.ModulateAlpha
    }

@Composable
internal fun CardLyrics(
    kit: LyricsKit,
    following: MutableState<Boolean>,
    contentPadding: PaddingValues,
    horizontalPadding: Dp,
    resync: @Composable (above: () -> Boolean, modifier: Modifier) -> Unit,
) {
    val motion = kit.motion
    val lines = motion.timeline.lines
    if (lines.isEmpty()) return
    val pager = rememberPagerState(initialPage = motion.line.coerceIn(0, lines.lastIndex)) { lines.size }
    val instant = rememberReducedMotion() || !CustomizeLook.animations
    LaunchedEffect(pager, following) {
        pager.interactionSource.interactions.collect { if (it is DragInteraction.Start) following.value = false }
    }
    LaunchedEffect(pager, motion, following) {
        var seeks = motion.seeks
        snapshotFlow { Triple(motion.line, following.value, motion.seeks) }.collectLatest { (line, follow, seen) ->
            if (seen != seeks) {
                seeks = seen
                following.value = true
            } else if (!follow) {
                return@collectLatest
            }
            val target = line.coerceIn(0, lines.lastIndex)
            if (instant || abs(target - pager.currentPage) > 3) pager.scrollToPage(target)
            else pager.animateScrollToPage(target, animationSpec = spring(dampingRatio = 0.86f, stiffness = 260f))
        }
    }
    val shape = RoundedCornerShape(30.dp)
    val card = remember(kit.look) { lerp(kit.look.artwork, Color(0xFF17171B), 0.80f) }
    BoxWithConstraints(Modifier.fillMaxSize().padding(contentPadding), contentAlignment = Alignment.Center) {
        val cardHeight = (maxHeight * 0.74f).coerceIn(150.dp, 380.dp)
        HorizontalPager(
            state = pager,
            beyondViewportPageCount = 3,
            key = { it },
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            Box(
                Modifier
                    .zIndex(-page.toFloat())
                    .fillMaxSize()
                    .graphicsLayer {
                        val depth = page - pager.currentPage - pager.currentPageOffsetFraction
                        if (depth > 0f) {
                            translationX = -depth * size.width
                            translationY = depth.coerceAtMost(3f) * 17.dp.toPx()
                            val s = 1f - 0.055f * depth.coerceAtMost(3f)
                            scaleX = s
                            scaleY = s
                            alpha = (3f - depth).coerceIn(0f, 1f)
                        } else {
                            rotationZ = depth.coerceAtLeast(-1f) * 9f
                        }
                    }
                    .padding(horizontal = horizontalPadding),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(cardHeight)
                        .clip(shape)
                        .background(card)
                        .border(1.dp, Color.White.copy(alpha = 0.12f), shape)
                        .lyricTap(kit, page)
                        .padding(26.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    val base = LiquidTypography.lyrics
                    val factor = if (lines[page].text.length > 70) 0.8f else 1f
                    val style = remember(kit, page) {
                        kit.styleFor(page, base.copy(fontSize = base.fontSize * factor, lineHeight = base.lineHeight * factor))
                    }
                    Box(Modifier.lineInkAlpha(kit, page).breathing(kit, page)) { InkLine(kit, page, style) }
                }
            }
        }
        resync({ motion.line < pager.currentPage }, Modifier.align(Alignment.BottomCenter))
    }
}
