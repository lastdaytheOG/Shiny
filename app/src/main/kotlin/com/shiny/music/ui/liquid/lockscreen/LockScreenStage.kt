package com.shiny.music.ui.liquid.lockscreen

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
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
import com.shiny.music.ui.liquid.appearance.rememberReducedMotion
import com.shiny.music.ui.liquid.customize.CustomizeLook
import com.shiny.music.ui.liquid.customize.LocalPreviewOnly
import com.shiny.music.ui.liquid.player.LiquidLyricsPane
import com.shiny.music.ui.liquid.player.LiquidScrubber
import com.shiny.music.ui.liquid.player.LivingArtwork
import com.shiny.music.ui.liquid.player.coverSwipe
import com.shiny.music.ui.liquid.player.rememberCoverSwipe
import com.shiny.music.ui.liquid.player.styles.StyleGlyphButton
import com.shiny.music.ui.liquid.player.styles.StyleLikeButton
import com.shiny.music.ui.liquid.player.styles.StylePlayButton
import com.shiny.music.ui.liquid.player.styles.StyleSong
import com.shiny.music.ui.liquid.player.styles.rememberLineIndex
import com.shiny.music.ui.liquid.player.styles.rememberStyleLike
import com.shiny.music.ui.liquid.player.titleMarquee
import com.shiny.music.ui.utils.resize
import java.io.File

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

@Composable
internal fun LockScreenStage(
    song: StyleSong,
    look: LockScreenLook,
    lines: List<LyricsEntry>,
    nextTitle: String?,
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

    Box(if (motion === LockMotion.Still) modifier.fillMaxSize().background(Color.Black) else modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().lockGround(motion).layerBackdrop(backdrop)) {
            Crossfade(layout == LockLayout.Full, animationSpec = tween(420), label = "lockGround") { full ->
                if (full) FullCover(song, look, visible) else Ground(song, look)
            }
        }
        val glass = backdrop.takeIf { look.fill == LockClockFill.Glass && !preview }
        val frame = Modifier
            .fillMaxSize()
            .then(if (preview) Modifier.padding(top = 44.dp) else Modifier.windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout)))
        if (wide) {
            Row(frame.padding(horizontal = 32.dp), horizontalArrangement = Arrangement.spacedBy(36.dp)) {
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Center) {
                    Head(facts, look.copy(stretch = look.stretch.coerceAtMost(1.35f)), ink, glass, clockPart.padding(horizontal = 12.dp))
                }
                Column(Modifier.weight(1f).fillMaxHeight().then(footPart).padding(bottom = 20.dp), verticalArrangement = Arrangement.Center) {
                    Controls(song, look, lines, nextTitle, onOpen, words = true, art = layout != LockLayout.Full)
                }
            }
        } else {
            Crossfade(layout, frame, tween(320), label = "lockLayout") { shown ->
                Column(Modifier.fillMaxSize().padding(bottom = 34.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Head(facts, look, ink, glass, clockPart.padding(horizontal = 34.dp).padding(top = if (shown == LockLayout.Minimal) 64.dp else 18.dp))
                    when (shown) {
                        LockLayout.Cover -> {
                            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                                val side = minOf(maxWidth - Margin * 2, maxHeight - 34.dp, 420.dp)
                                if (side >= 72.dp) SongCover(song, look, visible, side, middlePart.padding(bottom = 20.dp))
                            }
                            Column(footPart.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                                Controls(song, look, lines, nextTitle, onOpen, words = true)
                            }
                        }
                        LockLayout.Full -> {
                            Spacer(Modifier.weight(1f).fillMaxWidth().songGestures(song))
                            Column(footPart.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                                Controls(song, look, lines, nextTitle, onOpen, words = true)
                            }
                        }
                        LockLayout.Lyrics -> {
                            LockWords(song, lines, Modifier.weight(1f).fillMaxWidth().then(middlePart).padding(top = 18.dp, bottom = 14.dp))
                            Column(footPart.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                                Controls(song, look, lines, nextTitle, onOpen, words = false, art = true)
                            }
                        }
                        LockLayout.Vinyl -> {
                            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().then(middlePart), contentAlignment = Alignment.Center) {
                                val side = minOf(maxWidth - 40.dp, maxHeight - 28.dp, 440.dp)
                                if (side >= 72.dp) Record(song, visible, side)
                            }
                            Column(footPart.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                                Controls(song, look, lines, nextTitle, onOpen, words = true)
                            }
                        }
                        LockLayout.Minimal -> {
                            Spacer(Modifier.weight(1f).fillMaxWidth().songGestures(song))
                            if (look.words && lines.isNotEmpty()) SungLine(song, lines, middlePart.widthIn(max = ContentMax).padding(horizontal = Margin).padding(bottom = 18.dp))
                            Column(footPart.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                                Capsule(song, look, onOpen)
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
private fun Ground(song: StyleSong, look: LockScreenLook) {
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
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.16f), 0.3f to Color.Transparent, 0.6f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.34f)),
            ),
        )
    }
}

@Composable
private fun FullCover(song: StyleSong, look: LockScreenLook, visible: Boolean) {
    val preview = LocalPreviewOnly.current
    BoxWithConstraints(Modifier.fillMaxSize().background(song.tones.dark)) {
        val tall = minOf(maxWidth * 1.36f, maxHeight)
        val px = with(LocalDensity.current) { IntSize(maxWidth.roundToPx(), tall.roundToPx()) }
        val side = if (preview) 480 else px.height.coerceAtMost(1440)
        if (!preview) SideEffect { LockWarmth.remember(side) }
        val foot = song.tones.dark
        Box(
            Modifier
                .fillMaxWidth()
                .height(tall)
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithCache {
                    val fade = Brush.verticalGradient(0f to Color.Black, 0.7f to Color.Black, 1f to Color.Transparent)
                    onDrawWithContent {
                        drawContent()
                        drawRect(fade, blendMode = BlendMode.DstIn)
                    }
                },
        ) {
            LivingArtwork(
                model = song.artwork?.resize(side, side),
                metadata = song.metadata,
                animate = song.isPlaying && visible && !preview,
                living = false,
                motionVideos = look.motion && !preview,
                videoVisible = visible && !preview,
                dissolve = true,
                tall = true,
                sharpPx = px,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Dim(look.dim)
        Spacer(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.3f), 0.26f to Color.Transparent, 0.46f to Color.Transparent, 0.8f to foot.copy(alpha = 0.9f), 1f to foot),
            ),
        )
    }
}

@Composable
private fun Modifier.songGestures(song: StyleSong): Modifier {
    if (LocalPreviewOnly.current) return this
    val like by rememberUpdatedState(rememberStyleLike())
    val haptics = LocalHapticFeedback.current
    return pointerInput(Unit) {
        detectTapGestures(onDoubleTap = {
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            like.approve()
        })
    }.swipeToSkip(song, null)
}

@Composable
private fun Modifier.swipeToSkip(song: StyleSong, travel: Dp?): Modifier {
    val swipe = rememberCoverSwipe()
    val px = with(LocalDensity.current) { (travel ?: 300.dp).toPx() }
    SideEffect {
        swipe.travel = px
        swipe.songKey = song.metadata?.id
    }
    return coverSwipe(
        swipe,
        onLeft = if (song.canPrevious) song.actions.previous else null,
        onRight = if (song.canNext) song.actions.next else null,
    ).then(
        if (travel == null) Modifier else Modifier.graphicsLayer {
            translationX = swipe.value
            val s = 1f - 0.05f * swipe.progress()
            scaleX = s
            scaleY = s
            alpha = 1f - 0.5f * swipe.progress()
        },
    )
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
private fun Modifier.songGesturesFor(song: StyleSong, travel: Dp): Modifier {
    val like by rememberUpdatedState(rememberStyleLike())
    val haptics = LocalHapticFeedback.current
    return pointerInput(Unit) {
        detectTapGestures(onDoubleTap = {
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            like.approve()
        })
    }.swipeToSkip(song, travel)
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
private fun SungLine(song: StyleSong, lines: List<LyricsEntry>, modifier: Modifier) {
    val connection = LocalPlayerConnection.current
    val offset = (connection?.currentSong?.collectAsState()?.value?.song?.lyricsOffset ?: 0).toLong()
    val index by rememberLineIndex(lines, song.clock, offset)
    val still = rememberReducedMotion()
    AnimatedContent(
        targetState = lines.getOrNull(index)?.text.orEmpty(),
        transitionSpec = {
            val rise = if (still) 0 else 4
            ((fadeIn(tween(300, 60)) + slideInVertically(tween(360, easing = FastOutSlowInEasing)) { if (rise == 0) 0 else it / rise }) togetherWith
                (fadeOut(tween(200)) + slideOutVertically(tween(300)) { if (rise == 0) 0 else -it / rise })).using(null)
        },
        contentAlignment = Alignment.BottomStart,
        modifier = modifier.fillMaxWidth().height(50.dp),
        label = "sungLine",
    ) { text ->
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(text, style = LineStyle.copy(fontSize = 19.sp, lineHeight = 24.sp), color = Ink, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun ColumnScope.Controls(
    song: StyleSong,
    look: LockScreenLook,
    lines: List<LyricsEntry>,
    nextTitle: String?,
    onOpen: (() -> Unit)?,
    words: Boolean,
    art: Boolean = false,
) {
    val preview = LocalPreviewOnly.current
    Column(
        Modifier.align(Alignment.CenterHorizontally).widthIn(max = ContentMax).fillMaxWidth().padding(horizontal = Margin),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (words && look.words && lines.isNotEmpty()) SungLine(song, lines, Modifier.padding(bottom = 10.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (art) {
                Artwork(song.artwork?.resize(160, 160), Modifier.padding(end = 12.dp).size(50.dp), RoundedCornerShape(10.dp), dissolve = true)
            }
            SongName(song, onOpen, Modifier.weight(1f))
            if (look.like) StyleLikeButton(Modifier.padding(start = 12.dp), fill = Color.White.copy(alpha = 0.14f))
        }
        if (look.progress) {
            Spacer(Modifier.height(10.dp))
            LiquidScrubber(
                positionProvider = { song.clock.positionMs },
                durationProvider = { song.clock.durationMs },
                onSeek = song.actions.seek,
            )
        } else {
            Spacer(Modifier.height(14.dp))
        }
        Row(
            Modifier.padding(top = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(34.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StyleGlyphButton(Icons.Rounded.SkipPrevious, stringResource(R.string.previous), song.actions.previous, size = 60.dp, iconSize = 42.dp, fill = Color.Transparent, enabled = song.canPrevious)
            StylePlayButton(song.isPlaying || preview, song.actions.playPause, size = 72.dp, fill = Color.White.copy(alpha = 0.18f), ink = Ink)
            StyleGlyphButton(Icons.Rounded.SkipNext, stringResource(R.string.next), song.actions.next, size = 60.dp, iconSize = 42.dp, fill = Color.Transparent, enabled = song.canNext)
        }
        if (look.upNext && nextTitle != null) {
            Text(
                "Next: $nextTitle",
                style = LineStyle.copy(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium),
                color = SoftInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
    }
}

@Composable
private fun SongName(song: StyleSong, onOpen: (() -> Unit)?, modifier: Modifier) {
    Column(
        modifier.then(
            if (onOpen == null) Modifier else Modifier.clickable(remember { MutableInteractionSource() }, null, onClickLabel = "Open Shiny", onClick = onOpen),
        ),
    ) {
        Text(song.title, style = LineStyle.copy(fontSize = 20.sp, lineHeight = 25.sp, fontWeight = FontWeight.Bold), color = Ink, maxLines = 1, softWrap = false, modifier = Modifier.titleMarquee())
        Text(song.artist, style = LineStyle.copy(fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium), color = SoftInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Capsule(song: StyleSong, look: LockScreenLook, onOpen: (() -> Unit)?) {
    val preview = LocalPreviewOnly.current
    val shape = RoundedCornerShape(28.dp)
    Column(
        Modifier
            .padding(horizontal = 18.dp)
            .widthIn(max = ContentMax)
            .fillMaxWidth()
            .clip(shape)
            .background(Color.White.copy(alpha = 0.16f)),
    ) {
        Row(Modifier.padding(start = 12.dp, end = 8.dp, top = 11.dp, bottom = 11.dp), verticalAlignment = Alignment.CenterVertically) {
            Artwork(song.artwork?.resize(160, 160), Modifier.size(50.dp), RoundedCornerShape(14.dp), dissolve = true)
            SongName(song, onOpen, Modifier.weight(1f).padding(start = 12.dp, end = 6.dp))
            if (look.like) StyleLikeButton(size = 42.dp, fill = Color.Transparent)
            StylePlayButton(song.isPlaying || preview, song.actions.playPause, size = 46.dp, fill = Color.Transparent, ink = Ink)
            StyleGlyphButton(Icons.Rounded.SkipNext, stringResource(R.string.next), song.actions.next, size = 46.dp, iconSize = 32.dp, fill = Color.Transparent, enabled = song.canNext)
        }
        if (look.progress) {
            Canvas(Modifier.fillMaxWidth().height(3.dp)) {
                drawRect(Color.White.copy(alpha = 0.14f))
                drawRect(Color.White.copy(alpha = 0.85f), size = Size(size.width * song.clock.fraction, size.height))
            }
        }
    }
}
