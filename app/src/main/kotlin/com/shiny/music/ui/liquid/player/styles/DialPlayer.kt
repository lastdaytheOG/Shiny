package com.shiny.music.ui.liquid.player.styles

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableLongState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import com.shiny.music.LocalPlayerConnection
import com.shiny.music.R
import com.shiny.music.lyrics.LyricsEntry
import com.shiny.music.ui.liquid.Artwork
import com.shiny.music.ui.liquid.Liquid
import com.shiny.music.ui.liquid.appearance.rememberReducedMotion
import com.shiny.music.ui.liquid.customize.LocalPreviewOnly
import com.shiny.music.ui.liquid.player.AudioQualityIndicator
import com.shiny.music.ui.liquid.player.coverSwipe
import com.shiny.music.ui.liquid.player.formatTime
import com.shiny.music.ui.liquid.player.rememberCoverSwipe
import com.shiny.music.ui.liquid.player.repeatLabel
import com.shiny.music.ui.liquid.player.titleMarquee
import com.shiny.music.ui.utils.resize
import kotlin.math.abs
import kotlin.math.hypot

private val DialGround = Color(0xFF131315)
private val TickBand = 20.dp
private const val DialJump = 0.012f

@Composable
internal fun DialPlayer(song: StyleSong) {
    val preview = LocalPreviewOnly.current
    val accent = remember(song.tones) {
        song.tones.vivid.let { if (it.luminance() < 0.2f) lerp(it, Color.White, 0.34f) else it }
    }
    val ground = lerp(if (Liquid.colors.themed) Liquid.colors.background else DialGround, song.tones.dark, 0.3f)
    val scrub = remember { mutableLongStateOf(-1L) }
    val lines = rememberSyncedLines(song.metadata)

    Box(Modifier.fillMaxSize().background(ground)) {
        if (styleIsWide()) {
            Row(Modifier.fillMaxSize().stylePage(), verticalAlignment = Alignment.CenterVertically) {
                BoxWithConstraints(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                    Dial(song, accent, scrub, minOf(maxWidth - 32.dp, maxHeight - 20.dp, 520.dp).coerceAtLeast(120.dp))
                }
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(bottom = LocalStyleBottomReserve.current),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    DialHead(song, titled = lines.isNotEmpty(), Modifier.padding(top = 8.dp))
                    DialWords(song, lines, scrub, Modifier.fillMaxWidth().weight(1f).padding(horizontal = 20.dp))
                    DialTransport(song, accent, play = 60.dp, Modifier.padding(vertical = 6.dp))
                }
            }
        } else {
            BoxWithConstraints(
                Modifier
                    .fillMaxSize()
                    .stylePage()
                    .padding(bottom = LocalStyleBottomReserve.current),
            ) {
                val head = if (preview) 62.dp else 84.dp
                val transport = 96.dp
                val dial = minOf(maxWidth - 28.dp, maxHeight - head - transport - 150.dp, 520.dp).coerceAtLeast(150.dp)
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                    DialHead(song, titled = lines.isNotEmpty(), Modifier.height(head))
                    DialWords(song, lines, scrub, Modifier.fillMaxWidth().weight(1f).padding(horizontal = 20.dp))
                    DialTransport(song, accent, play = 72.dp, Modifier.height(transport))
                    Dial(song, accent, scrub, dial, Modifier.padding(bottom = 12.dp))
                }
            }
        }
    }
}

@Composable
private fun DialHead(song: StyleSong, titled: Boolean, modifier: Modifier) {
    val preview = LocalPreviewOnly.current
    val shown = animateFloatAsState(if (titled) 1f else 0f, tween(260), label = "dialHead")
    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 76.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.graphicsLayer { alpha = shown.value }, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                song.title,
                color = StyleInk,
                fontSize = 17.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.titleMarquee(),
            )
            Text(
                song.artist,
                color = StyleInkSoft,
                fontSize = 14.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (!preview) {
            AudioQualityIndicator(Modifier.padding(top = 6.dp), TextStyle(fontSize = 11.sp, lineHeight = 14.sp), StyleInkSoft)
        }
    }
}

@Composable
private fun DialWords(song: StyleSong, lines: List<LyricsEntry>, scrub: MutableLongState, modifier: Modifier) {
    Crossfade(lines.isEmpty(), modifier, tween(280), label = "dialWords") { empty ->
        if (empty) {
            Column(
                Modifier.fillMaxSize().padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    song.title,
                    color = StyleInk,
                    fontSize = 30.sp,
                    lineHeight = 35.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.8).sp,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    song.artist,
                    color = StyleInkSoft,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        } else {
            DialLines(song, lines, scrub)
        }
    }
}

@Composable
private fun DialLines(song: StyleSong, lines: List<LyricsEntry>, scrub: MutableLongState) {
    val connection = LocalPlayerConnection.current
    val offset = (connection?.currentSong?.collectAsState()?.value?.song?.lyricsOffset ?: 0).toLong()
    val index by rememberLineIndex(lines, song.clock, offset, preview = { scrub.longValue.takeIf { it >= 0L } })
    val state = rememberLazyListState()
    val instant = rememberReducedMotion()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val half = maxHeight / 2
        LaunchedEffect(lines, index, half) {
            val target = index.coerceAtLeast(0)
            if (target > lines.lastIndex) return@LaunchedEffect
            if (state.layoutInfo.visibleItemsInfo.none { it.index == target }) state.scrollToItem(target)
            val info = state.layoutInfo.visibleItemsInfo.firstOrNull { it.index == target } ?: return@LaunchedEffect
            val centre = (state.layoutInfo.viewportStartOffset + state.layoutInfo.viewportEndOffset) / 2f
            val delta = info.offset + info.size / 2f - centre
            if (abs(delta) > 0.5f) {
                val millis = if (instant || scrub.longValue >= 0L) 0 else 520
                state.animateScrollBy(delta, tween(millis, easing = FastOutSlowInEasing))
            }
        }
        LazyColumn(
            state = state,
            userScrollEnabled = false,
            contentPadding = PaddingValues(vertical = half),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithCache {
                    val mask = Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.26f to Color.Black,
                        0.74f to Color.Black,
                        1f to Color.Transparent,
                    )
                    onDrawWithContent {
                        drawContent()
                        drawRect(mask, blendMode = BlendMode.DstIn)
                    }
                },
        ) {
            itemsIndexed(lines, key = { i, line -> "$i:${line.time}" }) { i, line ->
                val focus = animateFloatAsState(if (i == index) 1f else 0f, tween(320, easing = FastOutSlowInEasing), label = "dialLine")
                Text(
                    line.text,
                    color = StyleInk,
                    fontSize = 21.sp,
                    lineHeight = 26.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.3).sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(remember { MutableInteractionSource() }, indication = null) {
                            song.actions.seek((line.time - offset).coerceAtLeast(0L))
                        }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                        .graphicsLayer {
                            alpha = 0.34f + 0.66f * focus.value
                            val s = 0.93f + 0.07f * focus.value
                            scaleX = s
                            scaleY = s
                        },
                )
            }
        }
    }
}

@Composable
private fun DialTransport(song: StyleSong, accent: Color, play: Dp, modifier: Modifier) {
    val side = play * 0.72f
    Row(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(36.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StyleGlyphButton(
            Icons.Rounded.SkipPrevious,
            stringResource(R.string.previous),
            song.actions.previous,
            size = side,
            iconSize = side * 0.54f,
            fill = Color.White.copy(alpha = 0.09f),
        )
        StylePlayButton(
            isPlaying = song.isPlaying,
            onClick = song.actions.playPause,
            size = play,
            fill = accent,
            ink = if (accent.luminance() > 0.42f) Color.Black else Color.White,
        )
        StyleGlyphButton(
            Icons.Rounded.SkipNext,
            stringResource(R.string.next),
            song.actions.next,
            size = side,
            iconSize = side * 0.54f,
            fill = Color.White.copy(alpha = 0.09f),
            enabled = song.canNext,
        )
    }
}

@Composable
private fun Dial(song: StyleSong, accent: Color, scrub: MutableLongState, diameter: Dp, modifier: Modifier = Modifier) {
    val preview = LocalPreviewOnly.current
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val instant = rememberReducedMotion()
    val currentLike by rememberUpdatedState(rememberStyleLike())
    val cover = diameter - (TickBand + 6.dp) * 2
    val coverPx = with(density) { cover.roundToPx() }
    val model = remember(song.artwork, coverPx) { song.artwork?.resize(coverPx, coverPx) }
    val swipe = rememberCoverSwipe()
    val travel = with(density) { diameter.toPx() } * 1.1f
    SideEffect {
        swipe.travel = travel
        swipe.songKey = song.metadata?.id
    }
    val breath = animateFloatAsState(
        if (song.isPlaying || preview || instant) 1f else 0.95f,
        spring(dampingRatio = 0.82f, stiffness = 170f),
        label = "dialBreath",
    )
    val holding by remember { derivedStateOf { scrub.longValue >= 0L } }
    val hold = animateFloatAsState(if (holding) 1f else 0f, tween(170), label = "dialHold")

    Box(modifier.size(diameter)) {
        Box(Modifier.fillMaxSize().dialGesture(song, scrub, enabled = !preview), contentAlignment = Alignment.Center) {
            DialRing(song, accent, scrub, { hold.value }, Modifier.fillMaxSize())
            Box(
                Modifier
                    .size(cover)
                    .then(
                        if (preview) {
                            Modifier
                        } else {
                            Modifier
                                .pointerInput(Unit) {
                                    detectTapGestures(onDoubleTap = {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        currentLike.approve()
                                    })
                                }
                                .coverSwipe(
                                    swipe,
                                    onLeft = if (song.canPrevious) song.actions.previous else null,
                                    onRight = if (song.canNext) song.actions.next else null,
                                )
                        }
                    )
                    .graphicsLayer {
                        translationX = swipe.value
                        val s = breath.value * (1f - 0.06f * swipe.progress())
                        scaleX = s
                        scaleY = s
                    },
            ) {
                Artwork(
                    model = model,
                    shape = CircleShape,
                    hairline = true,
                    dissolve = true,
                    scaleCorners = false,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            DialReadout(song, scrub, { hold.value }, cover)
        }
        DialRepeat(Modifier.align(Alignment.TopStart))
        StyleLikeButton(Modifier.align(Alignment.TopEnd), fill = Color.White.copy(alpha = 0.09f))
        DialTime(Modifier.align(Alignment.BottomStart).padding(start = 2.dp)) {
            formatTime(scrub.longValue.takeIf { it >= 0L } ?: song.clock.positionMs)
        }
        DialTime(Modifier.align(Alignment.BottomEnd).padding(end = 2.dp)) {
            val at = scrub.longValue.takeIf { it >= 0L } ?: song.clock.positionMs
            "−" + formatTime((song.clock.durationMs / 1000L - at / 1000L).coerceAtLeast(0L) * 1000L)
        }
    }
}

@Composable
private fun DialTime(modifier: Modifier, read: () -> String) {
    val current by rememberUpdatedState(read)
    val text by remember { derivedStateOf { current() } }
    Text(
        text,
        color = StyleInkSoft,
        style = TextStyle(fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"),
        maxLines = 1,
        softWrap = false,
        modifier = modifier,
    )
}

@Composable
private fun DialReadout(song: StyleSong, scrub: MutableLongState, hold: () -> Float, cover: Dp) {
    val last = remember { mutableLongStateOf(0L) }
    val text by remember(song.clock) {
        derivedStateOf { formatTime(scrub.longValue.takeIf { it >= 0L } ?: last.longValue) }
    }
    LaunchedEffect(scrub) {
        snapshotFlow { scrub.longValue }.collect { if (it >= 0L) last.longValue = it }
    }
    Box(
        Modifier
            .size(cover)
            .graphicsLayer { alpha = hold() }
            .background(Color.Black.copy(alpha = 0.58f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = Color.White,
            style = TextStyle(
                fontSize = 56.sp,
                lineHeight = 60.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-2).sp,
                fontFeatureSettings = "tnum",
            ),
            maxLines = 1,
        )
    }
}

@Composable
private fun DialRepeat(modifier: Modifier) {
    val connection = LocalPlayerConnection.current
    val repeat = connection?.repeatMode?.collectAsState()?.value ?: Player.REPEAT_MODE_OFF
    val on = repeat != Player.REPEAT_MODE_OFF
    StyleGlyphButton(
        if (repeat == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
        stringResource(repeatLabel(repeat)),
        onClick = {
            val player = connection?.player ?: return@StyleGlyphButton
            player.repeatMode = when (player.repeatMode) {
                Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                else -> Player.REPEAT_MODE_OFF
            }
        },
        size = 44.dp,
        iconSize = 21.dp,
        fill = if (on) Color.White.copy(alpha = 0.92f) else Color.White.copy(alpha = 0.09f),
        tint = if (on) Color.Black else StyleInk,
        modifier = modifier,
    )
}

@Composable
private fun Modifier.dialGesture(song: StyleSong, scrub: MutableLongState, enabled: Boolean): Modifier {
    if (!enabled) return this
    val haptics = LocalHapticFeedback.current
    val current by rememberUpdatedState(song)
    val label = stringResource(R.string.seek_position)
    val shown by remember(song.clock) { derivedStateOf { (song.clock.fraction * 100f).toInt() } }
    val played by rememberPlayedText(song.clock)
    val reserve = with(LocalDensity.current) { 96.dp.toPx() }
    return this
        .systemGestureExclusion { area ->
            val middle = area.size.height / 2f
            Rect(0f, middle - reserve, area.size.width.toFloat(), middle + reserve)
        }
        .semantics {
            contentDescription = label
            stateDescription = played
            progressBarRangeInfo = ProgressBarRangeInfo(shown / 100f, 0f..1f)
            setProgress { to ->
                val duration = current.clock.durationMs
                if (duration <= 0L) return@setProgress false
                current.actions.seek((to.coerceIn(0f, 1f) * duration).toLong())
                true
            }
        }
        .pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = true)
                val center = Offset(size.width / 2f, size.height / 2f)
                val rim = minOf(size.width, size.height) / 2f - TickBand.toPx() / 2f
                val reach = hypot(down.position.x - center.x, down.position.y - center.y)
                val duration = current.clock.durationMs
                if (abs(reach - rim) > 22.dp.toPx() || duration <= 0L) return@awaitEachGesture
                down.consume()
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                var fraction = dialFractionAt(down.position, center)
                var notch = (fraction * DialTicks).toInt()
                var released = false
                scrub.longValue = (fraction * duration).toLong()
                try {
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        change.consume()
                        if (!change.pressed) {
                            released = true
                            break
                        }
                        fraction = dialFractionHeld(fraction, dialFractionAt(change.position, center))
                        scrub.longValue = (fraction * duration).toLong()
                        val now = (fraction * DialTicks).toInt()
                        if (now != notch) {
                            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            notch = now
                        }
                    }
                    if (released) current.actions.seek(scrub.longValue.coerceIn(0L, duration))
                } finally {
                    scrub.longValue = -1L
                }
            }
        }
}

@Composable
private fun DialRing(song: StyleSong, accent: Color, scrub: MutableLongState, hold: () -> Float, modifier: Modifier) {
    val instant = rememberReducedMotion()
    val shown = remember { Animatable(song.clock.fraction) }
    LaunchedEffect(song.clock, instant) {
        snapshotFlow {
            val held = scrub.longValue
            val duration = song.clock.durationMs
            if (held >= 0L && duration > 0L) held.toFloat() / duration to true else song.clock.fraction to false
        }.collect { (target, held) ->
            if (held || instant || abs(target - shown.value) < DialJump) {
                shown.snapTo(target)
            } else {
                shown.animateTo(target, spring(dampingRatio = 1f, stiffness = 210f, visibilityThreshold = 0.0008f))
            }
        }
    }
    val pointer = remember(accent) { lerp(accent, Color.White, 0.18f) }
    Canvas(modifier.graphicsLayer { }) {
        val fraction = shown.value.coerceIn(0f, 1f)
        val grown = hold()
        val at = fraction * DialTicks
        val outer = size.minDimension / 2f - 1.dp.toPx()
        val inner = outer - TickBand.toPx()
        val thin = 2.dp.toPx()
        for (i in 0 until DialTicks) {
            val lit = (at - i).coerceIn(0f, 1f)
            val swell = dialSwell(i, fraction) * grown
            val rest = (if (i % 10 == 0) 11.dp else 7.dp).toPx()
            val length = rest + (TickBand.toPx() - 2.dp.toPx() - rest) * swell
            rotate(i * 360f / DialTicks) {
                drawLine(
                    Color.White.copy(alpha = 0.2f + 0.72f * lit),
                    Offset(center.x, center.y - inner - 1.dp.toPx() - length),
                    Offset(center.x, center.y - inner - 1.dp.toPx()),
                    thin,
                    StrokeCap.Round,
                )
            }
        }
        rotate(fraction * 360f) {
            drawLine(
                pointer,
                Offset(center.x, center.y - outer + 1.dp.toPx()),
                Offset(center.x, center.y - inner),
                (4f + 1.5f * grown).dp.toPx(),
                StrokeCap.Round,
            )
        }
    }
}
