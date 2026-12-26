package com.shiny.music.ui.liquid.player.styles

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shiny.music.ui.liquid.Artwork
import com.shiny.music.ui.liquid.appearance.rememberReducedMotion
import com.shiny.music.ui.liquid.customize.CustomizeLook
import com.shiny.music.ui.liquid.customize.LocalPreviewOnly
import com.shiny.music.ui.liquid.customize.PlayerStylePrefs
import com.shiny.music.ui.liquid.customize.PreviewArtwork
import com.shiny.music.ui.liquid.player.LiquidScrubber
import com.shiny.music.ui.liquid.player.coverSwipe
import com.shiny.music.ui.liquid.player.formatTime
import com.shiny.music.ui.liquid.player.rememberCoverSwipe
import com.shiny.music.ui.utils.resize
import com.shiny.music.utils.rememberPreference
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

private const val DegreesPerSecond = 200f
private const val LabelShare = 0.41f
private const val RecordBleed = 1.1f
private const val NeedleJump = 0.012f
private const val SeekNotchMs = 5_000L

@Composable
internal fun TurntablePlayer(song: StyleSong, showing: () -> Boolean = { true }) {
    val spin by rememberPreference(PlayerStylePrefs.TurntableSpin, true)
    val armSeeks by rememberPreference(PlayerStylePrefs.TurntableArmSeeks, true)

    if (styleIsWide()) {
        Row(Modifier.fillMaxSize().stylePage(), verticalAlignment = Alignment.CenterVertically) {
            DeckStage(song, spin, armSeeks, showing, Modifier.weight(1f).fillMaxHeight().padding(start = 20.dp, top = 12.dp, bottom = 12.dp))
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(start = 24.dp, end = 44.dp, top = 44.dp, bottom = LocalStyleBottomReserve.current),
                verticalArrangement = Arrangement.Center,
            ) {
                TurntableControls(song, play = 60.dp, Modifier.fillMaxWidth())
            }
        }
        return
    }

    Column(Modifier.fillMaxSize().stylePage()) {
        StyleTopBar(onClose = song.actions.close, onMore = song.actions.more, modifier = Modifier.padding(top = 8.dp))
        DeckStage(song, spin, armSeeks, showing, Modifier.fillMaxWidth().weight(1f).padding(vertical = 10.dp))
        TurntableControls(
            song,
            play = 72.dp,
            Modifier.fillMaxWidth().padding(start = 28.dp, end = 28.dp, bottom = 22.dp + LocalStyleBottomReserve.current),
        )
    }
}

@Composable
private fun TurntableControls(song: StyleSong, play: Dp, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        StyleTitleRow(song)
        Spacer(Modifier.height(14.dp))
        LiquidScrubber(
            positionProvider = { song.clock.positionMs },
            durationProvider = { song.clock.durationMs },
            onSeek = song.actions.seek,
            modifier = Modifier.heightIn(min = 52.dp),
        )
        StyleTransport(
            isPlaying = song.isPlaying,
            canPrevious = song.canPrevious,
            canNext = song.canNext,
            actions = song.actions,
            size = play,
            gap = 32.dp,
            modifier = Modifier.padding(top = 10.dp),
        )
    }
}

@Composable
private fun DeckStage(song: StyleSong, spin: Boolean, armSeeks: Boolean, showing: () -> Boolean, modifier: Modifier) {
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val deck = minOf(maxWidth - 32.dp, maxHeight, 560.dp).coerceAtLeast(0.dp)
        if (deck > 80.dp) Deck(song, spin, armSeeks, deck, showing)
    }
}

@Composable
private fun Deck(song: StyleSong, spin: Boolean, armSeeks: Boolean, deck: Dp, showing: () -> Boolean) {
    val density = LocalDensity.current
    val preview = LocalPreviewOnly.current
    val haptics = LocalHapticFeedback.current
    val instant = rememberReducedMotion() || CustomizeLook.effectiveSpeed <= 0f
    val like = rememberStyleLike()
    val currentSong by rememberUpdatedState(song)
    val currentLike by rememberUpdatedState(like)

    val deckPx = with(density) { deck.toPx() }
    val geometry = remember(deckPx) { TurntableGeometry(deckPx) }
    val turn = rememberPlatterTurn(song, spin && !instant, showing)

    val swipe = rememberCoverSwipe()
    SideEffect {
        swipe.travel = deckPx * 1.15f
        swipe.songKey = song.metadata?.id
    }

    val seat = remember { Animatable(if (song.isPlaying || preview) 1f else 0f) }
    val needle = remember { Animatable(song.clock.fraction) }
    var swinging by remember { mutableStateOf(false) }
    var tracking by remember { mutableStateOf(false) }
    var held by remember { mutableStateOf<Float?>(null) }

    LaunchedEffect(song.isPlaying, preview, instant) {
        val target = if (song.isPlaying || preview) 1f else 0f
        if (instant) {
            seat.snapTo(target)
            return@LaunchedEffect
        }
        if (seat.value == target) return@LaunchedEffect
        try {
            swinging = true
            delay(110)
            seat.animateTo(target, spring(dampingRatio = 1f, stiffness = 90f, visibilityThreshold = 0.002f))
        } finally {
            swinging = false
        }
    }
    LaunchedEffect(song.clock, instant) {
        snapshotFlow { held to song.clock.fraction }.collect { (grabbed, playing) ->
            when {
                grabbed != null -> needle.snapTo(grabbed)
                instant || abs(playing - needle.value) < NeedleJump -> needle.snapTo(playing)
                else -> try {
                    tracking = true
                    delay(90)
                    needle.animateTo(song.clock.fraction, spring(dampingRatio = 1f, stiffness = 130f, visibilityThreshold = 0.001f))
                } finally {
                    tracking = false
                }
            }
        }
    }
    val lift = animateFloatAsState(
        if (held != null || swinging || tracking) 1f else 0f,
        spring(dampingRatio = 0.9f, stiffness = 320f),
        label = "armLift",
    )
    val armAngle = {
        if (held != null) geometry.angleFor(needle.value)
        else geometry.angleFor(needle.value) * seat.value * (1f - (swipe.progress() * 4.5f).coerceAtMost(1f))
    }

    val tint = song.tones.vivid
    val recordBox = with(density) { (geometry.radius * 2f * RecordBleed).toDp() }
    val label = with(density) { (geometry.radius * 2f * LabelShare).toDp() }
    val labelPx = with(density) { label.roundToPx() }
    val labelModel = remember(song.artwork, labelPx) { song.artwork?.resize(labelPx, labelPx) }

    Box(
        Modifier
            .size(deck)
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
                        .pointerInput(geometry, armSeeks) {
                            if (!armSeeks) return@pointerInput
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val duration = currentSong.clock.durationMs
                                val near = geometry.distanceToHead(down.position, armAngle()) < 26.dp.toPx()
                                if (duration <= 0L || !near) return@awaitEachGesture
                                down.consume()
                                val grip = geometry.bearingOf(down.position) - armAngle()
                                var moved = false
                                var notch = -1L
                                var released = false
                                try {
                                    while (true) {
                                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                        if (!change.pressed) {
                                            change.consume()
                                            released = true
                                            break
                                        }
                                        if (!moved && (change.position - down.position).getDistance() < viewConfiguration.touchSlop) {
                                            change.consume()
                                            continue
                                        }
                                        if (!moved) {
                                            moved = true
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        }
                                        change.consume()
                                        val fraction = geometry.fractionOf(geometry.bearingOf(change.position) - grip)
                                        held = fraction
                                        val now = (fraction * duration).toLong() / SeekNotchMs
                                        if (notch != -1L && now != notch) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                        notch = now
                                    }
                                    val target = held
                                    if (released && target != null) currentSong.actions.seek((target * duration).toLong())
                                } finally {
                                    held = null
                                }
                            }
                        }
                }
            ),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .shadow(28.dp, RoundedCornerShape(deck * 0.085f), ambientColor = Color.Black, spotColor = Color.Black)
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .deckSurface(geometry, song.tones),
        )
        PowerLight(song.isPlaying, tint, Modifier.align(AbsoluteAlignment.BottomRight).padding(deck * 0.05f))

        Box(
            Modifier
                .absoluteOffset(
                    x = with(density) { geometry.center.x.toDp() } - recordBox / 2,
                    y = with(density) { geometry.center.y.toDp() } - recordBox / 2,
                )
                .size(recordBox)
                .graphicsLayer {
                    translationX = swipe.value
                    val rise = 1f + 0.03f * (swipe.progress() * 4f).coerceAtMost(1f)
                    scaleX = rise
                    scaleY = rise
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .vinylSurface(tint),
            )
            Box(Modifier.size(label).graphicsLayer { rotationZ = turn() }) {
                if (preview && labelModel.isNullOrBlank()) {
                    PreviewArtwork(Modifier.fillMaxSize(), CircleShape)
                } else {
                    Artwork(
                        model = labelModel,
                        shape = CircleShape,
                        hairline = false,
                        dissolve = true,
                        scaleCorners = false,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            Canvas(Modifier.size(label)) {
                val r = size.minDimension / 2f
                drawCircle(Color.Black.copy(alpha = 0.4f), r * 0.985f, style = Stroke(r * 0.03f))
                drawCircle(Color.White.copy(alpha = 0.14f), r * 0.955f, style = Stroke(r * 0.008f))
                drawCircle(Color.Black.copy(alpha = 0.42f), r * 0.1f, center + Offset(0f, r * 0.012f))
                drawCircle(Metal, r * 0.066f)
                drawCircle(Color.White.copy(alpha = 0.9f), r * 0.02f, center - Offset(r * 0.02f, r * 0.022f))
            }
        }

        val arm = remember(geometry, tint) { ArmParts(geometry, tint) }
        Canvas(Modifier.fillMaxSize().graphicsLayer { }) {
            val raised = maxOf(lift.value, (swipe.progress() * 5f).coerceAtMost(1f))
            drawTonearm(arm, armAngle(), raised)
        }
        HeldTime(
            held = { held },
            durationMs = { song.clock.durationMs },
            modifier = Modifier.graphicsLayer {
                val tip = geometry.needleAt(armAngle())
                translationX = (tip.x - size.width - 34.dp.toPx()).coerceAtLeast(8.dp.toPx())
                translationY = tip.y - size.height * 1.4f
            },
        )
    }
}

@Composable
private fun rememberPlatterTurn(song: StyleSong, spins: Boolean, showing: () -> Boolean): () -> Float {
    val preview = LocalPreviewOnly.current
    val speed = CustomizeLook.effectiveSpeed
    val turn = remember { mutableFloatStateOf(0f) }
    val velocity = remember { Animatable(0f) }
    val previewTurn = remember { Animatable(0f) }
    val audition = preview && spins && showing()
    LaunchedEffect(audition) {
        if (audition) {
            previewTurn.animateTo(360f, tween(2400))
            previewTurn.snapTo(0f)
        }
    }
    val currentShowing by rememberUpdatedState(showing)
    val wanted = !preview && song.isPlaying && spins
    LaunchedEffect(wanted, speed, spins, preview) {
        if (preview || !spins) {
            velocity.snapTo(0f)
            return@LaunchedEffect
        }
        snapshotFlow { wanted && currentShowing() }.collectLatest { turning ->
            if (!turning && velocity.value == 0f) return@collectLatest
            val ramp = launch {
                velocity.animateTo(if (turning) DegreesPerSecond * speed else 0f, spring(dampingRatio = 1f, stiffness = 18f))
            }
            var last = 0L
            while (turning || velocity.isRunning || velocity.value != 0f) {
                withFrameNanos { now ->
                    if (last != 0L && velocity.value != 0f) {
                        turn.floatValue = (turn.floatValue + velocity.value * (now - last) / 1_000_000_000f) % 360f
                    }
                    last = now
                }
            }
            ramp.join()
        }
    }
    return if (preview) ({ previewTurn.value }) else ({ turn.floatValue })
}

@Composable
private fun PowerLight(on: Boolean, tint: Color, modifier: Modifier) {
    val glow = animateFloatAsState(if (on) 1f else 0f, tween(420), label = "powerLight")
    val lit = remember(tint) { lerp(tint, Color.White, 0.35f) }
    Canvas(modifier.size(14.dp)) {
        val r = 2.5.dp.toPx()
        drawCircle(lit.copy(alpha = 0.22f * glow.value), size.minDimension / 2f)
        drawCircle(Color.Black.copy(alpha = 0.5f), r * 1.5f)
        drawCircle(lerp(Color.White.copy(alpha = 0.16f), lit, glow.value), r)
    }
}

@Composable
private fun HeldTime(held: () -> Float?, durationMs: () -> Long, modifier: Modifier) {
    val text by remember {
        derivedStateOf { held()?.let { formatTime((it * durationMs()).toLong()) } }
    }
    var last by remember { mutableStateOf("") }
    SideEffect { text?.let { last = it } }
    val shown = animateFloatAsState(if (text != null) 1f else 0f, tween(140), label = "heldTime")
    Box(
        modifier
            .graphicsLayer { alpha = shown.value }
            .background(Color.Black.copy(alpha = 0.72f), CircleShape)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(text ?: last, color = Color.White, style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"))
    }
}

private val Metal = Brush.sweepGradient(
    listOf(
        Color(0xFF69696E), Color(0xFFEDEDEB), Color(0xFF86858A), Color(0xFF36363B),
        Color(0xFFCBCCD0), Color(0xFFF6F5F2), Color(0xFF69696E),
    ),
)

private fun Modifier.deckSurface(geometry: TurntableGeometry, tones: StyleTones) = drawWithCache {
    val corner = CornerRadius(size.width * 0.085f)
    val body = lerp(Color(0xFF242428), tones.vivid, 0.16f)
    val face = Brush.linearGradient(
        listOf(lerp(body, Color.White, 0.10f), body, lerp(body, Color.Black, 0.42f)),
        start = Offset.Zero,
        end = Offset(size.width, size.height),
    )
    val rim = Brush.linearGradient(
        listOf(Color.White.copy(alpha = 0.38f), Color.White.copy(alpha = 0.06f), Color.White.copy(alpha = 0.12f)),
        start = Offset.Zero,
        end = Offset(size.width * 0.6f, size.height),
    )
    val c = geometry.center
    val r = geometry.radius
    val u = geometry.unit
    val well = Brush.radialGradient(
        0.93f to Color.Black.copy(alpha = 0.55f), 1f to Color.Transparent,
        center = c + Offset(0f, 3f * u), radius = r * 1.1f,
    )
    val platter = Brush.sweepGradient(
        listOf(
            Color(0xFF515157), Color(0xFFB9B9BE), Color(0xFF5B5B61), Color(0xFF2C2C31),
            Color(0xFF8C8C92), Color(0xFFC9C9CD), Color(0xFF515157),
        ),
        center = c,
    )
    val mat = Brush.radialGradient(listOf(Color(0xFF1D1D20), Color(0xFF101012)), center = c, radius = r)
    val seat = Brush.radialGradient(
        0.7f to Color.Black.copy(alpha = 0.4f), 1f to Color.Transparent,
        center = geometry.pivot + Offset(0f, 3f * u), radius = 28f * u,
    )
    val steel = steelAt(geometry.pivot)
    onDrawBehind {
        drawRoundRect(face, cornerRadius = corner)
        drawRoundRect(rim, topLeft = Offset(0.5f, 0.5f), size = Size(size.width - 1f, size.height - 1f), cornerRadius = corner, style = Stroke(1.dp.toPx()))

        drawCircle(well, r * 1.1f, c + Offset(0f, 3f * u))
        drawCircle(platter, r * 1.05f, c)
        for (i in 0 until 120) {
            rotate(i * 3f, c) { drawCircle(Color.Black.copy(alpha = 0.6f), 1.05f * u, Offset(c.x, c.y - r * 1.03f)) }
        }
        drawCircle(mat, r * 1.012f, c)
        for (ring in 1..5) drawCircle(Color.White.copy(alpha = 0.05f), r * (0.18f * ring), c, style = Stroke(u * 0.8f))
        drawCircle(Color.Black.copy(alpha = 0.5f), 5.5f * u, c + Offset(0f, 1.5f * u))
        drawCircle(Color(0xFFD9D9DC), 4f * u, c)

        val p = geometry.pivot
        drawCircle(seat, 28f * u, p + Offset(0f, 3f * u))
        drawCircle(steel, 22f * u, p)
        drawCircle(lerp(body, Color.Black, 0.5f), 20.6f * u, p)
        val rest = p + Offset(0f, geometry.length * 0.56f)
        drawRoundRect(Color.Black.copy(alpha = 0.45f), rest + Offset(-6f * u, -2f * u), Size(14f * u, 8f * u), CornerRadius(4f * u))
        drawRoundRect(Color(0xFF4A4A50), rest + Offset(-6f * u, -4f * u), Size(14f * u, 8f * u), CornerRadius(4f * u))
    }
}

private fun Modifier.vinylSurface(tint: Color) = drawWithCache {
    val middle = Offset(size.width / 2f, size.height / 2f)
    val r = size.minDimension * 0.5f / RecordBleed
    val black = Color(0xFF08080A)
    val glint = lerp(tint, Color.White, 0.8f)
    val sheen = Brush.sweepGradient(
        0f to Color.Transparent, 0.05f to glint.copy(alpha = 0.03f),
        0.095f to glint.copy(alpha = 0.20f), 0.112f to glint.copy(alpha = 0.27f), 0.13f to glint.copy(alpha = 0.18f),
        0.185f to Color.Transparent, 0.36f to Color.Transparent,
        0.41f to glint.copy(alpha = 0.06f), 0.47f to Color.Transparent,
        0.55f to glint.copy(alpha = 0.03f), 0.595f to glint.copy(alpha = 0.21f), 0.612f to glint.copy(alpha = 0.28f),
        0.63f to glint.copy(alpha = 0.17f), 0.685f to Color.Transparent,
        0.87f to Color.Transparent, 0.915f to glint.copy(alpha = 0.07f), 0.96f to Color.Transparent, 1f to Color.Transparent,
    )
    val edge = Brush.linearGradient(
        listOf(Color.White.copy(alpha = 0.42f), Color.White.copy(alpha = 0.03f), Color.White.copy(alpha = 0.18f)),
        start = middle - Offset(r, r), end = middle + Offset(r, r),
    )
    val groove = Stroke((r * 0.0022f).coerceAtLeast(0.6f))
    val fall = Offset(0f, r * 0.03f)
    val shadow = Brush.radialGradient(
        0.9f to Color.Black.copy(alpha = 0.6f), 1f to Color.Transparent, center = middle + fall, radius = r * 1.06f,
    )
    onDrawBehind {
        drawCircle(shadow, r * 1.06f, center + fall)
        drawCircle(black, r)
        drawCircle(lerp(black, tint, 0.05f), r * 0.965f)
        for (i in 0..96) {
            val radius = r * (0.945f - i * 0.0052f)
            when {
                i % 24 == 23 -> drawCircle(black, radius, style = Stroke(r * 0.0085f))
                i % 3 == 0 -> drawCircle(Color.White.copy(alpha = 0.075f), radius, style = groove)
                else -> drawCircle(Color.Black.copy(alpha = 0.4f), radius, style = groove)
            }
        }
        drawCircle(sheen, r * 0.965f)
        drawCircle(edge, r * 0.994f, style = Stroke(r * 0.009f))
        drawCircle(black, r * (LabelShare + 0.025f))
        drawCircle(Color.White.copy(alpha = 0.10f), r * (LabelShare + 0.025f), style = Stroke(r * 0.003f))
    }
}

private fun steelAt(at: Offset) = Brush.sweepGradient(
    listOf(Color(0xFF6E6E74), Color(0xFFF2F2F3), Color(0xFF77777D), Color(0xFF3A3A3F), Color(0xFFC6C6CB), Color(0xFF6E6E74)),
    center = at,
)

private class ArmParts(val geometry: TurntableGeometry, tint: Color) {
    val steel = steelAt(geometry.pivot)
    val accent = lerp(tint, Color.White, 0.25f)
    val tip = geometry.pivot + Offset(0f, geometry.length)
    val collar = geometry.pivot + Offset(geometry.length * 0.045f, geometry.length * 0.85f)
    val tube = Path().apply {
        val p = geometry.pivot
        val l = geometry.length
        moveTo(p.x, p.y)
        lineTo(p.x, p.y + l * 0.52f)
        cubicTo(p.x, p.y + l * 0.68f, p.x + l * 0.079f, p.y + l * 0.735f, collar.x, collar.y)
    }
    val weight = Brush.horizontalGradient(
        listOf(Color(0xFF3B3B40), Color(0xFFB7B7BC), Color(0xFFEFEFF0), Color(0xFF85858B), Color(0xFF2B2B2F)),
        startX = geometry.pivot.x - 9f * geometry.unit,
        endX = geometry.pivot.x + 9f * geometry.unit,
    )
    val shell = Brush.horizontalGradient(
        listOf(Color(0xFF4B4B51), Color(0xFF2A2A2E), Color(0xFF161618)),
        startX = tip.x - 6f * geometry.unit,
        endX = tip.x + 6f * geometry.unit,
    )
}

private const val HeadAngle = 16.7f

private fun DrawScope.drawTonearm(arm: ArmParts, angle: Float, raised: Float) {
    val g = arm.geometry
    val u = g.unit
    val p = g.pivot
    val tip = arm.tip
    fun block(at: Offset, w: Float, h: Float, round: Float, brush: Brush) =
        drawRoundRect(brush, at - Offset(w * u / 2f, h * u / 2f), Size(w * u, h * u), CornerRadius(round * u))
    fun block(at: Offset, w: Float, h: Float, round: Float, color: Color) =
        drawRoundRect(color, at - Offset(w * u / 2f, h * u / 2f), Size(w * u, h * u), CornerRadius(round * u))

    val fall = Offset((2.5f + 5f * raised) * u, (4f + 8f * raised) * u)
    val soften = 1f - 0.35f * raised
    translate(fall.x, fall.y) {
        rotate(angle, p) {
            for (pass in 0..2) {
                val wide = (6f + pass * (3f + 2f * raised)) * u
                val ink = Color.Black.copy(alpha = 0.17f * soften)
                drawPath(arm.tube, ink, style = Stroke(wide, cap = StrokeCap.Round, join = StrokeJoin.Round))
                rotate(HeadAngle, tip) {
                    val grow = pass * (3f + 2f * raised)
                    block(tip - Offset(0f, 15f * u), 12f + grow, 33f + grow, 4f, ink)
                }
            }
        }
    }

    rotate(angle, p) {
        block(p - Offset(0f, 24f * u), 5f, 22f, 2f, Color(0xFF8E8E94))
        block(p - Offset(0f, 27f * u), 18f, 15f, 3.5f, arm.weight)
        block(p - Offset(0f, 21.5f * u), 18f, 1.2f, 0.6f, Color.Black.copy(alpha = 0.55f))

        drawPath(arm.tube, Color(0xFF55555B), style = Stroke(6.2f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(arm.tube, Color(0xFFC3C3C8), style = Stroke(4.4f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
        translate(-0.9f * u, 0f) {
            drawPath(arm.tube, Color.White, style = Stroke(1.5f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }

        rotate(HeadAngle, tip) {
            val hook = tip + Offset(5f * u, -17f * u)
            val hookPath = Path().apply {
                moveTo(hook.x, hook.y)
                quadraticTo(hook.x + 9f * u, hook.y + 1f * u, hook.x + 12f * u, hook.y + 8f * u)
            }
            drawPath(hookPath, Color(0xFFB9B9BE), style = Stroke(1.7f * u, cap = StrokeCap.Round))
            block(tip - Offset(0f, 4f * u), 8.5f, 13f, 1.8f, arm.accent)
            block(tip - Offset(0f, 16f * u), 12f, 26f, 3.2f, arm.shell)
            drawRoundRect(
                Color.White.copy(alpha = 0.22f), tip - Offset(6f * u, 29f * u), Size(12f * u, 26f * u),
                CornerRadius(3.2f * u), style = Stroke(0.7f * u),
            )
            drawCircle(Color(0xFFB9B9BE), 1.2f * u, tip - Offset(2.8f * u, 12f * u))
            drawCircle(Color(0xFFB9B9BE), 1.2f * u, tip - Offset(-2.8f * u, 12f * u))
            block(tip - Offset(0f, 31f * u), 8f, 6f, 1.6f, Color(0xFF9C9CA2))
            block(tip - Offset(0f, 31f * u), 8f, 1.4f, 0.5f, Color.White.copy(alpha = 0.7f))
        }
    }

    drawCircle(Color.Black.copy(alpha = 0.35f), 13.5f * u, p + Offset(0f, 1.5f * u))
    drawCircle(arm.steel, 12.5f * u, p)
    drawCircle(Color(0xFF1E1E21), 9.4f * u, p)
    drawCircle(arm.steel, 6.2f * u, p)
    drawCircle(Color(0xFF1E1E21), 1.8f * u, p)
}
