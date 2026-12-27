package com.shiny.music.ui.liquid.lockscreen

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shiny.music.LocalPlayerConnection
import com.shiny.music.R
import com.shiny.music.lyrics.LyricsEntry
import com.shiny.music.ui.component.backdrop.backdrops.layerBackdrop
import com.shiny.music.ui.component.backdrop.backdrops.rememberLayerBackdrop
import com.shiny.music.ui.liquid.Artwork
import com.shiny.music.ui.liquid.InterDisplay
import com.shiny.music.ui.liquid.InterText
import com.shiny.music.ui.liquid.appearance.Atmosphere as PlayerAtmosphere
import com.shiny.music.ui.liquid.appearance.posterTitleScrim
import com.shiny.music.ui.liquid.appearance.rememberReducedMotion
import com.shiny.music.ui.liquid.customize.CustomizeLook
import com.shiny.music.ui.liquid.customize.LocalPreviewOnly
import com.shiny.music.ui.liquid.player.CoverSwipe
import com.shiny.music.ui.liquid.player.LiquidLyricsPane
import com.shiny.music.ui.liquid.player.LiquidScrubber
import com.shiny.music.ui.liquid.player.LivingArtwork
import com.shiny.music.ui.liquid.player.LyricsFx
import com.shiny.music.ui.liquid.player.PosterGeometry
import com.shiny.music.ui.liquid.player.brightEnd
import com.shiny.music.ui.liquid.player.coverSwipe
import com.shiny.music.ui.liquid.player.formatTime
import com.shiny.music.ui.liquid.player.rememberCoverSwipe
import com.shiny.music.ui.liquid.player.rememberPosterSource
import com.shiny.music.ui.liquid.player.rememberPosterStage
import com.shiny.music.ui.liquid.player.scrubGesture
import com.shiny.music.ui.liquid.player.styles.StyleGlyphButton
import com.shiny.music.ui.liquid.player.styles.StyleLikeButton
import com.shiny.music.ui.liquid.player.styles.StylePlayButton
import com.shiny.music.ui.liquid.player.styles.StyleSong
import com.shiny.music.ui.liquid.player.styles.rememberLineIndex
import com.shiny.music.ui.liquid.player.styles.rememberStyleLike
import com.shiny.music.ui.liquid.player.titleMarquee
import com.shiny.music.ui.utils.resize
import java.io.File
import kotlinx.coroutines.launch

private val Ink = Color.White
private val SoftInk = Color.White.copy(alpha = 0.72f)
private val Margin = 28.dp
private val ContentMax = 460.dp
private val LineStyle = TextStyle(
    fontFamily = InterText,
    fontWeight = FontWeight.SemiBold,
    fontSize = 17.sp,
    lineHeight = 22.sp,
    letterSpacing = (-0.2).sp,
    shadow = Shadow(Color.Black.copy(alpha = 0.28f), Offset(0f, 1f), 10f),
)
private val TimeStyle = LineStyle.copy(fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.sp, fontFeatureSettings = "tnum")

@Immutable
internal data class LockNext(val title: String, val artist: String, val artwork: String?)

private enum class LockRhythm(val words: Dp, val bar: Dp, val keys: Dp, val next: Dp, val foot: Dp, val play: Dp) {
    Roomy(words = 22.dp, bar = 12.dp, keys = 14.dp, next = 20.dp, foot = 54.dp, play = 76.dp),
    Tight(words = 12.dp, bar = 4.dp, keys = 4.dp, next = 10.dp, foot = 38.dp, play = 64.dp),
}

@Composable
private fun rememberLockRhythm(): LockRhythm =
    if (LocalPreviewOnly.current || LocalConfiguration.current.screenHeightDp >= 700) LockRhythm.Roomy else LockRhythm.Tight

@Composable
internal fun LockScreenStage(
    song: StyleSong,
    look: LockScreenLook,
    lines: List<LyricsEntry>,
    next: LockNext?,
    visible: Boolean,
    modifier: Modifier = Modifier,
    motion: LockMotion = LockMotion.Still,
    onOpen: (() -> Unit)? = null,
) {
    val preview = LocalPreviewOnly.current
    val clockPart = Modifier.lockPart(LockPart.Clock, motion)
    val middlePart = Modifier.lockPart(LockPart.Middle, motion)
    val footPart = Modifier.lockPart(LockPart.Foot, motion)
    val facts = rememberLockFacts(look, ticking = visible)
    val layout = look.layoutFor(song.metadata?.id)
    val ink = lockClockInk(look, song.tones.vivid)
    val backdrop = rememberLayerBackdrop { drawContent() }
    val wide = !preview && LocalConfiguration.current.let { it.screenWidthDp > it.screenHeightDp }
    val rhythm = rememberLockRhythm()
    val swipe = rememberCoverSwipe()

    Box(if (motion === LockMotion.Still) modifier.fillMaxSize().background(Color.Black) else modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().lockGround(motion).layerBackdrop(backdrop)) {
            Crossfade(layout == LockLayout.Full && !wide, animationSpec = tween(420), label = "lockGround") { full ->
                if (full) FullCover(song, look, visible, swipe) else Ground(song, look, even = wide || layout == LockLayout.Lyrics)
            }
        }
        val glass = backdrop.takeIf { look.fill == LockClockFill.Glass && !preview }
        val frame = Modifier
            .fillMaxSize()
            .then(if (preview) Modifier.padding(top = 44.dp) else Modifier.windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout)))
        if (wide) {
            val timed = look.showsClock(layout)
            Row(frame.padding(horizontal = 32.dp), horizontalArrangement = Arrangement.spacedBy(36.dp)) {
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                    when {
                        timed -> Head(facts, look.copy(stretch = look.stretch.coerceAtMost(1.35f)), ink, glass, clockPart.padding(horizontal = 12.dp))
                        layout == LockLayout.Lyrics -> LockWords(song, lines, Modifier.fillMaxSize().then(middlePart))
                        else -> BoxWithConstraints(Modifier.fillMaxSize().then(middlePart), contentAlignment = Alignment.Center) {
                            val side = minOf(maxWidth, maxHeight - 40.dp, 420.dp)
                            if (side >= 72.dp) {
                                if (layout == LockLayout.Vinyl) Record(song, visible, side) else SongCover(song, look, visible, side, Modifier)
                            }
                        }
                    }
                }
                Column(Modifier.weight(1f).fillMaxHeight().then(footPart).padding(bottom = 20.dp), verticalArrangement = Arrangement.Center) {
                    Controls(song, look, lines, next, onOpen, rhythm, words = timed || layout != LockLayout.Lyrics, art = timed)
                }
            }
        } else {
            Crossfade(layout, frame, tween(320), label = "lockLayout") { shown ->
                val timed = look.showsClock(shown)
                Column(Modifier.fillMaxSize().padding(bottom = rhythm.foot), horizontalAlignment = Alignment.CenterHorizontally) {
                    AnimatedVisibility(
                        visible = timed,
                        enter = fadeIn(tween(260)) + expandVertically(tween(360, easing = FastOutSlowInEasing)),
                        exit = fadeOut(tween(160)) + shrinkVertically(tween(320, easing = FastOutSlowInEasing)),
                    ) {
                        Head(facts, look, ink, glass, clockPart.padding(horizontal = 34.dp).padding(top = if (shown == LockLayout.Minimal) 64.dp else 18.dp))
                    }
                    when (shown) {
                        LockLayout.Cover -> {
                            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                val side = minOf(maxWidth - Margin * 2, maxHeight - 44.dp, 420.dp)
                                if (side >= 72.dp) SongCover(song, look, visible, side, middlePart)
                            }
                            Column(footPart.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                                Controls(song, look, lines, next, onOpen, rhythm, words = true)
                            }
                        }
                        LockLayout.Full -> {
                            val sung = look.words && lines.isNotEmpty()
                            Box(Modifier.weight(1f).fillMaxWidth().fullSwipe(song, swipe), contentAlignment = Alignment.BottomCenter) {
                                if (sung) {
                                    LeadLines(song, lines, footPart.widthIn(max = ContentMax).padding(horizontal = Margin).padding(bottom = rhythm.words + 4.dp).swipeAlong(swipe))
                                }
                            }
                            Column(footPart.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                                Controls(song, look, lines, next, onOpen, rhythm, words = false, big = !sung, swipe = swipe)
                            }
                        }
                        LockLayout.Lyrics -> {
                            LockWords(song, lines, Modifier.weight(1f).fillMaxWidth().then(middlePart).padding(top = 18.dp, bottom = 14.dp))
                            Column(footPart.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                                Controls(song, look, lines, next, onOpen, rhythm, words = false, art = true)
                            }
                        }
                        LockLayout.Vinyl -> {
                            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().then(middlePart), contentAlignment = Alignment.Center) {
                                val side = minOf(maxWidth - 40.dp, maxHeight - 32.dp, 440.dp)
                                if (side >= 72.dp) Record(song, visible, side)
                            }
                            Column(footPart.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                                Controls(song, look, lines, next, onOpen, rhythm, words = true)
                            }
                        }
                        LockLayout.Minimal -> {
                            Box(Modifier.weight(1f).fillMaxWidth().fullSwipe(song, swipe), contentAlignment = Alignment.BottomCenter) {
                                if (look.words && lines.isNotEmpty()) {
                                    LeadLines(song, lines, middlePart.widthIn(max = ContentMax).padding(horizontal = Margin).padding(bottom = rhythm.words + 4.dp).swipeAlong(swipe))
                                }
                            }
                            Column(footPart.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                                Card(song, look, next, onOpen)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Head(
    facts: LockFacts,
    look: LockScreenLook,
    ink: Color,
    backdrop: com.shiny.music.ui.component.backdrop.backdrops.LayerBackdrop?,
    modifier: Modifier,
) {
    val line = facts.line(look)
    Column(modifier.widthIn(max = 520.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (line.isNotEmpty()) {
            Text(
                line,
                style = LineStyle.copy(fontSize = 18.sp),
                color = lerp(ink, Color.White, 0.35f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(bottom = 14.dp),
            )
        }
        LockClock(facts.time, look, ink, backdrop)
    }
}

@Composable
private fun BoxScope.Dim(amount: Float) {
    if (amount > 0f) Spacer(Modifier.matchParentSize().background(Color.Black.copy(alpha = amount)))
}

@Composable
private fun Ground(song: StyleSong, look: LockScreenLook, even: Boolean) {
    val shade = rememberGroundShade(song, look)
    Box(Modifier.fillMaxSize()) {
        val photo = look.photo.takeIf { look.backdrop == LockBackdrop.Photo && it.isNotEmpty() }
        when {
            photo != null -> Artwork(
                model = File(photo), shape = RoundedCornerShape(0), hairline = false, scaleCorners = false, modifier = Modifier.fillMaxSize(),
            )
            look.backdrop == LockBackdrop.Black -> Unit
            look.backdrop == LockBackdrop.Color -> Spacer(
                Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(lerp(song.tones.light, song.tones.vivid, 0.3f), song.tones.dark))),
            )
            else -> {
                Spacer(Modifier.fillMaxSize().background(song.tones.dark))
                Artwork(
                    model = song.artwork?.resize(160, 160),
                    shape = RoundedCornerShape(0),
                    hairline = false,
                    dissolve = true,
                    scaleCorners = false,
                    modifier = Modifier.fillMaxSize().graphicsLayer {
                        scaleX = 1.25f
                        scaleY = 1.25f
                    }.blur(70.dp),
                )
            }
        }
        Dim(look.dim)
        Spacer(
            Modifier.fillMaxSize().drawBehind {
                val whole = shade.whole.value
                val low = shade.low.value
                fun ink(amount: Float) = Color.Black.copy(alpha = amount.coerceIn(0f, 0.9f))
                drawRect(
                    if (even) Brush.verticalGradient(0f to ink(whole), 0.5f to ink(whole), 1f to ink(maxOf(whole, low + 0.08f)))
                    else Brush.verticalGradient(0f to ink(maxOf(0.16f, whole * 0.6f)), 0.3f to ink(whole * 0.35f), 0.52f to ink(low), 1f to ink(low + 0.1f)),
                )
            },
        )
    }
}

private class GroundShade(val whole: State<Float>, val low: State<Float>)

@Composable
private fun rememberGroundShade(song: StyleSong, look: LockScreenLook): GroundShade {
    val blurred = look.backdrop == LockBackdrop.Blur || (look.backdrop == LockBackdrop.Photo && look.photo.isEmpty())
    val source by rememberPosterSource(song.artwork?.resize(160, 160), enabled = blurred, aspect = 1f)
    val (whole, low) = remember(source, look.dim) {
        val cover = source ?: return@remember 0.2f to 0.28f
        fun needed(fromRow: Int): Float {
            val scrim = posterTitleScrim(PlayerAtmosphere.Balanced, brightEnd(cover.pixels, cover.columns, cover.rows, fromRow, cover.coverRows))
            return (1f - (1f - scrim) / (1f - look.dim)).coerceAtLeast(0f)
        }
        needed(0) to needed(cover.coverRows * 2 / 5)
    }
    return GroundShade(
        whole = animateFloatAsState(whole, tween(450), label = "groundShade"),
        low = animateFloatAsState(low, tween(450), label = "groundShadeLow"),
    )
}

@Composable
private fun FullCover(song: StyleSong, look: LockScreenLook, visible: Boolean, swipe: CoverSwipe) {
    val preview = LocalPreviewOnly.current
    BoxWithConstraints(Modifier.fillMaxSize().background(song.tones.dark)) {
        val tall = minOf(maxWidth * 1.36f, maxHeight)
        val aspect = maxWidth / tall
        val density = LocalDensity.current
        val px = with(density) { IntSize(maxWidth.roundToPx(), tall.roundToPx()) }
        val side = if (preview) 480 else px.height.coerceAtMost(1440)
        val cover = song.artwork?.resize(side, side)
        if (!preview) SideEffect {
            LockWarmth.remember(side)
            LockWarmth.rememberWash(side, aspect)
        }
        val geometry = remember(constraints.maxWidth, constraints.maxHeight, px, density) {
            val foot = px.height.toFloat()
            PosterGeometry(
                widthPx = constraints.maxWidth,
                heightPx = constraints.maxHeight,
                coverBottomPx = foot,
                meltStartPx = foot * 0.52f,
                meltEndPx = foot * 0.94f,
                titleTopPx = (constraints.maxHeight - with(density) { 350.dp.toPx() }).coerceAtLeast(foot * 0.6f),
            )
        }
        val stage = rememberPosterStage(cover, geometry, PlayerAtmosphere.Balanced, amoled = false, enabled = true, aspect = aspect)
        val ready = animateFloatAsState(if (stage.ready) 1f else 0f, tween(240), label = "lockCoverReady")
        Spacer(Modifier.fillMaxSize().drawBehind { with(stage) { drawPosterGround(1f) } })
        LivingArtwork(
            model = cover,
            metadata = song.metadata,
            animate = song.isPlaying && visible && !preview,
            living = false,
            motionVideos = look.motion && !preview,
            videoVisible = visible && !preview,
            dissolve = true,
            tall = true,
            sharpPx = px,
            modifier = Modifier
                .fillMaxWidth()
                .height(tall)
                .graphicsLayer {
                    translationX = swipe.value
                    alpha = ready.value * (1f - 0.55f * swipe.progress())
                },
        )
        Spacer(Modifier.fillMaxSize().drawBehind { with(stage) { drawPosterVeil(1f) } })
        Dim(look.dim * 0.6f)
        val glow = song.tones.light
        Spacer(
            Modifier.fillMaxSize().drawWithCache {
                val top = Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.34f), 1f to Color.Transparent, endY = size.height * 0.3f)
                val dark = (1f - maxOf(glow.red, glow.green, glow.blue) / 0.3f).coerceIn(0f, 1f)
                val rise = Brush.verticalGradient(0f to Color.Transparent, 1f to lerp(glow, Color.White, 0.3f).copy(alpha = 0.5f * dark), startY = size.height * 0.36f, endY = size.height)
                onDrawBehind {
                    drawRect(top)
                    drawRect(rise)
                }
            },
        )
    }
}

@Composable
private fun Modifier.likeOnDoubleTap(): Modifier {
    if (LocalPreviewOnly.current) return this
    val like by rememberUpdatedState(rememberStyleLike())
    val haptics = LocalHapticFeedback.current
    return pointerInput(Unit) {
        detectTapGestures(onDoubleTap = {
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            like.approve()
        })
    }
}

@Composable
private fun Modifier.skipOnSwipe(song: StyleSong, swipe: CoverSwipe, travel: Dp): Modifier {
    if (LocalPreviewOnly.current) return this
    val px = with(LocalDensity.current) { travel.toPx() }
    SideEffect {
        swipe.travel = px
        swipe.songKey = song.metadata?.id
    }
    return coverSwipe(
        swipe,
        onLeft = if (song.canPrevious) song.actions.previous else null,
        onRight = if (song.canNext) song.actions.next else null,
    )
}

@Composable
private fun Modifier.fullSwipe(song: StyleSong, swipe: CoverSwipe): Modifier =
    likeOnDoubleTap().skipOnSwipe(song, swipe, LocalConfiguration.current.screenWidthDp.dp)

private fun Modifier.swipeAlong(swipe: CoverSwipe): Modifier = graphicsLayer {
    translationX = swipe.value * 0.22f
    alpha = 1f - (swipe.progress() * 1.5f).coerceAtMost(1f)
}

@Composable
private fun Modifier.songGesturesFor(song: StyleSong, travel: Dp): Modifier {
    val swipe = rememberCoverSwipe()
    return likeOnDoubleTap().skipOnSwipe(song, swipe, travel).graphicsLayer {
        translationX = swipe.value
        val s = 1f - 0.05f * swipe.progress()
        scaleX = s
        scaleY = s
        alpha = 1f - 0.5f * swipe.progress()
    }
}

@Composable
private fun SongCover(song: StyleSong, look: LockScreenLook, visible: Boolean, side: Dp, modifier: Modifier) {
    val preview = LocalPreviewOnly.current
    val still = rememberReducedMotion()
    val px = with(LocalDensity.current) { side.roundToPx() }
    if (!preview) SideEffect { LockWarmth.remember(px) }
    val breath = animateFloatAsState(
        if (song.isPlaying || preview || still) 1f else 0.9f,
        spring(dampingRatio = 0.78f, stiffness = 190f),
        label = "lockCover",
    )
    Box(modifier.then(if (preview) Modifier else Modifier.songGesturesFor(song, side + 80.dp))) {
        LivingArtwork(
            model = song.artwork?.resize(px, px),
            metadata = song.metadata,
            animate = song.isPlaying && visible && !preview,
            living = false,
            motionVideos = look.motion && !preview,
            videoVisible = visible && !preview,
            dissolve = true,
            sharpPx = IntSize(px, px),
            modifier = Modifier
                .size(side)
                .graphicsLayer {
                    scaleX = breath.value
                    scaleY = breath.value
                    shadowElevation = 22.dp.toPx()
                    shape = RoundedCornerShape((22f * CustomizeLook.coverScale).coerceAtMost(side.value / 2f).dp)
                    clip = true
                },
        )
    }
}

@Composable
private fun Record(song: StyleSong, visible: Boolean, side: Dp) {
    val preview = LocalPreviewOnly.current
    val still = rememberReducedMotion() || !CustomizeLook.animations
    val angle = remember { mutableFloatStateOf(-18f) }
    val turning = song.isPlaying && visible && !preview && !still
    LaunchedEffect(turning) {
        if (!turning) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            angle.floatValue = (angle.floatValue + (now - last) / 1_000_000_000f * 40f) % 360f
            last = now
        }
    }
    val label = side * 0.56f
    val px = with(LocalDensity.current) { label.roundToPx() }
    if (!preview) SideEffect { LockWarmth.remember(px) }
    val played = lerp(song.tones.vivid, Color.White, 0.82f)
    Box(
        Modifier.size(side).then(if (preview) Modifier else Modifier.songGesturesFor(song, side + 60.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val rim = 5.dp.toPx()
            val ring = Stroke(rim, cap = StrokeCap.Round)
            val inset = rim / 2f
            val box = Size(size.width - rim, size.height - rim)
            drawArc(Color.White.copy(alpha = 0.16f), -90f, 360f, false, Offset(inset, inset), box, style = Stroke(rim))
            drawArc(played, -90f, 360f * song.clock.fraction, false, Offset(inset, inset), box, style = ring)
        }
        Canvas(Modifier.fillMaxSize().padding(12.dp)) {
            val r = size.minDimension / 2f
            drawCircle(Color(0xFF0B0B0D), r)
            var groove = r * 0.98f
            while (groove > r * 0.6f) {
                drawCircle(Color.White.copy(alpha = 0.045f), groove, style = Stroke(1f))
                groove -= 3.4.dp.toPx()
            }
            val shine = Color.White.copy(alpha = 0.13f)
            drawCircle(
                Brush.sweepGradient(
                    0f to Color.Transparent, 0.09f to shine, 0.18f to Color.Transparent, 0.5f to Color.Transparent,
                    0.59f to shine, 0.68f to Color.Transparent, 1f to Color.Transparent,
                ),
                r,
            )
        }
        Artwork(
            model = song.artwork?.resize(px, px),
            shape = CircleShape,
            dissolve = true,
            scaleCorners = false,
            modifier = Modifier.size(label).graphicsLayer { rotationZ = angle.floatValue },
        )
        Box(Modifier.size(side * 0.045f).background(Color(0xFF0B0B0D), CircleShape))
    }
}

@Composable
private fun LockWords(song: StyleSong, lines: List<LyricsEntry>, modifier: Modifier) {
    if (!LocalPreviewOnly.current) {
        val still = remember { object : NestedScrollConnection {} }
        LiquidLyricsPane(
            metadata = song.metadata,
            positionProvider = { song.clock.positionMs },
            onSeek = song.actions.seek,
            contentPadding = PaddingValues(top = 12.dp, bottom = 40.dp),
            nestedScrollConnection = still,
            horizontalPadding = 8.dp,
            modifier = modifier,
        )
        return
    }
    val index by rememberLineIndex(lines, song.clock)
    val shown = remember(lines, index) {
        if (lines.isEmpty()) PreviewWords else lines.drop(index.coerceAtLeast(0)).take(5).map { it.text }
    }
    Column(modifier.padding(horizontal = Margin), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        shown.forEachIndexed { i, text ->
            Text(
                text,
                fontFamily = InterDisplay,
                fontWeight = FontWeight.Bold,
                fontSize = 28.sp,
                lineHeight = 33.sp,
                letterSpacing = (-0.6).sp,
                color = Ink.copy(alpha = if (i == 0) 1f else 0.4f - 0.05f * i),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private val PreviewWords = listOf("The words of your song", "light up right here", "line after line", "as they are sung")

@Composable
private fun rememberSungIndex(song: StyleSong, lines: List<LyricsEntry>): State<Int> {
    val offset = (LocalPlayerConnection.current?.currentSong?.collectAsState()?.value?.song?.lyricsOffset ?: 0).toLong()
    return rememberLineIndex(lines, song.clock, offset)
}

private fun <T> AnimatedContentTransitionScope<T>.lineChange(still: Boolean) =
    ((fadeIn(tween(320, 70)) + slideInVertically(tween(420, easing = FastOutSlowInEasing)) { if (still) 0 else it / 5 }) togetherWith
        (fadeOut(tween(170)) + slideOutVertically(tween(300)) { if (still) 0 else -it / 7 })).using(null)

@Composable
private fun LeadLines(song: StyleSong, lines: List<LyricsEntry>, modifier: Modifier) {
    val index by rememberSungIndex(song, lines)
    val still = rememberReducedMotion()
    AnimatedContent(
        targetState = index,
        transitionSpec = { lineChange(still) },
        contentAlignment = Alignment.BottomStart,
        modifier = modifier.fillMaxWidth(),
        label = "leadLines",
    ) { at ->
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            lines.getOrNull(at)?.let {
                Text(
                    it.text,
                    style = LineStyle.copy(fontFamily = InterDisplay, fontWeight = FontWeight.Bold, fontSize = 29.sp, lineHeight = 34.sp, letterSpacing = (-0.6).sp),
                    color = Ink,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            lines.getOrNull(at + 1)?.let {
                Text(it.text, style = LineStyle.copy(fontSize = 18.sp, lineHeight = 23.sp), color = Ink.copy(alpha = 0.55f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun SungLine(song: StyleSong, lines: List<LyricsEntry>, modifier: Modifier) {
    val index by rememberSungIndex(song, lines)
    val still = rememberReducedMotion()
    AnimatedContent(
        targetState = lines.getOrNull(index)?.text.orEmpty(),
        transitionSpec = { lineChange(still) },
        contentAlignment = Alignment.BottomStart,
        modifier = modifier.fillMaxWidth().height(48.dp),
        label = "sungLine",
    ) { text ->
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomStart) {
            Text(text, style = LineStyle.copy(fontSize = 18.sp, lineHeight = 23.sp), color = Ink.copy(alpha = 0.9f), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun ColumnScope.Controls(
    song: StyleSong,
    look: LockScreenLook,
    lines: List<LyricsEntry>,
    next: LockNext?,
    onOpen: (() -> Unit)?,
    rhythm: LockRhythm,
    words: Boolean,
    art: Boolean = false,
    big: Boolean = false,
    swipe: CoverSwipe? = null,
) {
    Column(
        Modifier.align(Alignment.CenterHorizontally).widthIn(max = ContentMax).fillMaxWidth().padding(horizontal = Margin),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (words && look.words && lines.isNotEmpty()) SungLine(song, lines, Modifier.padding(bottom = rhythm.words))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (art) {
                Artwork(song.artwork?.resize(160, 160), Modifier.padding(end = 14.dp).size(54.dp), RoundedCornerShape(12.dp), dissolve = true)
            }
            SongName(song, onOpen, Modifier.weight(1f).then(if (swipe == null) Modifier else Modifier.swipeAlong(swipe)), big = big)
            if (look.like) StyleLikeButton(Modifier.padding(start = 8.dp).offset(x = 12.dp), size = 50.dp, fill = Color.Transparent)
        }
        if (look.progress) {
            Spacer(Modifier.height(rhythm.bar))
            LockScrubber(song)
        }
        Spacer(Modifier.height(if (look.progress) rhythm.keys else rhythm.words))
        Transport(song, rhythm.play)
        if (look.upNext && next != null) NextSong(next, Modifier.padding(top = rhythm.next))
    }
}

@Composable
private fun Transport(song: StyleSong, play: Dp) {
    val preview = LocalPreviewOnly.current
    Row(horizontalArrangement = Arrangement.spacedBy(30.dp), verticalAlignment = Alignment.CenterVertically) {
        StyleGlyphButton(Icons.Rounded.SkipPrevious, stringResource(R.string.previous), song.actions.previous, size = 60.dp, iconSize = 42.dp, fill = Color.Transparent, enabled = song.canPrevious)
        StylePlayButton(
            song.isPlaying || preview,
            song.actions.playPause,
            size = play,
            fill = lerp(song.tones.vivid, Color.White, 0.8f),
            ink = lerp(song.tones.dark, Color.Black, 0.45f),
        )
        StyleGlyphButton(Icons.Rounded.SkipNext, stringResource(R.string.next), song.actions.next, size = 60.dp, iconSize = 42.dp, fill = Color.Transparent, enabled = song.canNext)
    }
}

@Composable
private fun NextSong(next: LockNext, modifier: Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Artwork(next.artwork?.resize(120, 120), Modifier.size(38.dp), RoundedCornerShape(9.dp), dissolve = true)
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text("Next", style = TimeStyle, color = SoftInk)
            Text(
                if (next.artist.isEmpty()) next.title else "${next.title} · ${next.artist}",
                style = LineStyle.copy(fontSize = 15.sp, lineHeight = 19.sp),
                color = Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun LockScrubber(song: StyleSong) {
    val clock = song.clock
    if (LyricsFx.shapedBar) {
        LiquidScrubber(positionProvider = { clock.positionMs }, durationProvider = { clock.durationMs }, onSeek = song.actions.seek)
        return
    }
    val preview = LocalPreviewOnly.current
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    var held by remember { mutableStateOf<Float?>(null) }
    val swell = remember { Animatable(0f) }
    val seek by rememberUpdatedState(song.actions.seek)
    val played by remember(clock) { derivedStateOf { (held?.let { (it * clock.durationMs).toLong() } ?: clock.positionMs) / 1000L } }
    val total by remember(clock) { derivedStateOf { clock.durationMs / 1000L } }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(formatTime(played * 1000L), style = TimeStyle, color = SoftInk, modifier = Modifier.widthIn(min = 42.dp))
        Canvas(
            Modifier
                .weight(1f)
                .height(40.dp)
                .semantics {
                    val length = total.coerceAtLeast(1L).toFloat()
                    progressBarRangeInfo = ProgressBarRangeInfo(played.toFloat().coerceIn(0f, length), 0f..length)
                    setProgress { to ->
                        seek((to * 1000f).toLong())
                        true
                    }
                }
                .scrubGesture(
                    enabled = !preview && total > 0L,
                    startFraction = { clock.fraction },
                    onStart = { scope.launch { swell.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = 700f)) } },
                    onFraction = { to ->
                        if (held == null) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        held = to
                    },
                    onEnd = { committed, to ->
                        if (committed) seek((to * clock.durationMs).toLong())
                        held = null
                        scope.launch { swell.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = 420f)) }
                    },
                ),
        ) {
            val s = swell.value
            val thick = 4.dp.toPx() + 6.dp.toPx() * s
            val top = (size.height - thick) / 2f
            val round = CornerRadius(thick / 2f)
            drawRoundRect(Color.White.copy(alpha = 0.24f), Offset(0f, top), Size(size.width, thick), round)
            drawRoundRect(Color.White.copy(alpha = 0.95f), Offset(0f, top), Size((size.width * (held ?: clock.fraction)).coerceAtLeast(thick), thick), round)
        }
        Text(
            if (total <= 0L) "–:––" else formatTime(total * 1000L),
            style = TimeStyle,
            color = SoftInk,
            textAlign = TextAlign.End,
            modifier = Modifier.widthIn(min = 42.dp),
        )
    }
}

@Immutable
private data class NameShown(val title: String, val artist: String, val big: Boolean)

@Composable
private fun SongName(song: StyleSong, onOpen: (() -> Unit)?, modifier: Modifier, big: Boolean = false) {
    val still = rememberReducedMotion()
    AnimatedContent(
        targetState = NameShown(song.title, song.artist, big),
        transitionSpec = { (fadeIn(tween(if (still) 0 else 300, if (still) 0 else 80)) togetherWith fadeOut(tween(if (still) 0 else 140))).using(SizeTransform(clip = false)) },
        contentAlignment = Alignment.BottomStart,
        modifier = modifier.then(
            if (onOpen == null) Modifier else Modifier.clickable(remember { MutableInteractionSource() }, null, onClickLabel = "Open Shiny", onClick = onOpen),
        ),
        label = "lockName",
    ) { name ->
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(if (name.big) 5.dp else 2.dp)) {
            if (name.big) {
                Text(
                    name.title,
                    style = LineStyle.copy(fontFamily = InterDisplay, fontSize = 33.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.8).sp),
                    color = Ink,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            } else {
                Text(name.title, style = LineStyle.copy(fontSize = 21.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold), color = Ink, maxLines = 1, softWrap = false, modifier = Modifier.titleMarquee())
            }
            Text(
                name.artist,
                style = LineStyle.copy(fontSize = if (name.big) 18.sp else 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium),
                color = SoftInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun Card(song: StyleSong, look: LockScreenLook, next: LockNext?, onOpen: (() -> Unit)?) {
    val shape = RoundedCornerShape(32.dp)
    Column(
        Modifier
            .padding(horizontal = 14.dp)
            .widthIn(max = ContentMax)
            .fillMaxWidth()
            .clip(shape)
            .background(Color.White.copy(alpha = 0.13f))
            .border(1.dp, Color.White.copy(alpha = 0.1f), shape)
            .padding(horizontal = 18.dp)
            .padding(top = 18.dp, bottom = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Artwork(song.artwork?.resize(160, 160), Modifier.size(58.dp), RoundedCornerShape(14.dp), dissolve = true)
            SongName(song, onOpen, Modifier.weight(1f).padding(start = 14.dp))
            if (look.like) StyleLikeButton(Modifier.padding(start = 6.dp).offset(x = 8.dp), size = 48.dp, fill = Color.Transparent)
        }
        if (look.progress) {
            Spacer(Modifier.height(6.dp))
            LockScrubber(song)
        } else {
            Spacer(Modifier.height(10.dp))
        }
        Transport(song, 62.dp)
        if (look.upNext && next != null) NextSong(next, Modifier.padding(top = 14.dp, bottom = 4.dp))
    }
}
