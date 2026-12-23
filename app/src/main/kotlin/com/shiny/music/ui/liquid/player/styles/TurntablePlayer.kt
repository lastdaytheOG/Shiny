package com.shiny.music.ui.liquid.player.styles

import com.shiny.music.ui.liquid.player.titleMarquee
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shiny.music.ui.liquid.Artwork
import com.shiny.music.ui.liquid.appearance.rememberReducedMotion
import com.shiny.music.ui.liquid.customize.PlayerStylePrefs
import com.shiny.music.ui.liquid.customize.PreviewArtwork
import com.shiny.music.ui.liquid.player.LiquidScrubber
import com.shiny.music.ui.utils.resize
import com.shiny.music.utils.rememberPreference
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

private const val DegreesPerSecond = 200f

private const val OuterGroove = 0.9f
private const val InnerGroove = 0.47f

@Composable
internal fun TurntablePlayer(song: StyleSong, showing: () -> Boolean = { true }) {
    val preview = com.shiny.music.ui.liquid.customize.LocalPreviewOnly.current
    val spinPref by rememberPreference(PlayerStylePrefs.TurntableSpin, true)
    val armSeeks by rememberPreference(PlayerStylePrefs.TurntableArmSeeks, true)

    Column(
        Modifier
            .fillMaxSize()
            .then(
                if (preview) {
                    Modifier.padding(top = 18.dp, bottom = 14.dp)
                } else {
                    Modifier
                        .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout.only(WindowInsetsSides.Top)))
                        .navigationBarsPadding()
                }
            ),
    ) {
        StyleTopBar(onClose = song.actions.close, onMore = song.actions.more, modifier = Modifier.padding(top = 8.dp))
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center,
        ) {
            val deck = minOf(maxWidth - 32.dp, maxHeight - 12.dp).coerceAtLeast(0.dp)
            if (deck > 0.dp) Deck(song = song, spin = spinPref, armSeeks = armSeeks, deck = deck, showing = showing)
        }
        Column(Modifier.padding(horizontal = 28.dp)) {
            Text(
                song.title,
                color = StyleInk,
                fontSize = 24.sp,
                lineHeight = 28.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.6).sp,
                maxLines = 1,
                modifier = Modifier.titleMarquee(),
            )
            Text(
                song.artist,
                color = StyleInkSoft,
                fontSize = 17.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
            Spacer(Modifier.height(14.dp))
            LiquidScrubber(
                positionProvider = { song.clock.positionMs },
                durationProvider = { song.clock.durationMs },
                onSeek = song.actions.seek,
            )
        }
        StyleTransport(
            isPlaying = song.isPlaying,
            canPrevious = song.canPrevious,
            canNext = song.canNext,
            actions = song.actions,
            size = 68.dp,
            gap = 30.dp,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .padding(top = 10.dp, bottom = 26.dp + LocalStyleBottomReserve.current),
        )
    }
}

@Composable
private fun Deck(song: StyleSong, spin: Boolean, armSeeks: Boolean, deck: androidx.compose.ui.unit.Dp, showing: () -> Boolean) {
    val density = LocalDensity.current

    val turn = remember { mutableFloatStateOf(0f) }
    val velocity = remember { Animatable(0f) }
    val animSpeed = com.shiny.music.ui.liquid.customize.CustomizeLook.effectiveSpeed
    val instant = rememberReducedMotion() || animSpeed <= 0f
    val preview = com.shiny.music.ui.liquid.customize.LocalPreviewOnly.current
    val audition = preview && showing() && spin && !instant
    val previewTurn = remember { Animatable(0f) }
    LaunchedEffect(audition) {
        if (audition) {
            previewTurn.animateTo(360f, tween(2400))
            previewTurn.snapTo(0f)
        }
    }
    val shouldSpin = !preview && song.isPlaying && spin && !instant
    val currentShowing by rememberUpdatedState(showing)
    LaunchedEffect(shouldSpin, animSpeed, instant, spin) {
        if (preview || instant || !spin) {
            velocity.snapTo(0f)
            return@LaunchedEffect
        }
        snapshotFlow { shouldSpin && currentShowing() }.collectLatest { visibleSpin ->
            val target = if (visibleSpin) DegreesPerSecond * animSpeed else 0f
            if (!visibleSpin && velocity.value == 0f) return@collectLatest
            val rampJob = launch {
                velocity.animateTo(target, spring(dampingRatio = 1f, stiffness = 18f))
            }
            var last = 0L
            while (visibleSpin || velocity.isRunning || velocity.value != 0f) {
                withFrameNanos { now ->
                    if (last != 0L && velocity.value != 0f) {
                        turn.floatValue = (turn.floatValue + velocity.value * (now - last) / 1_000_000_000f) % 360f
                    }
                    last = now
                }
            }
            rampJob.join()
        }
    }

    val engaged = remember { Animatable(if (song.isPlaying || preview) 1f else 0f) }
    LaunchedEffect(song.isPlaying, preview, instant) {
        val target = if (song.isPlaying || preview) 1f else 0f
        if (instant) engaged.snapTo(target) else engaged.animateTo(
            target,
            spring(dampingRatio = 0.96f, stiffness = if (target > 0f) 124f else 168f),
        )
    }
    var dragFraction by remember { mutableStateOf<Float?>(null) }

    val record = deck * 0.87f
    val deckPx = with(density) { deck.toPx() }
    val recordPx = with(density) { record.toPx() }
    val geometry = remember(deckPx, recordPx) { ArmGeometry(deckPx, recordPx) }
    val labelPx = with(density) { (record * 0.395f).roundToPx() }
    val labelModel = remember(song.artwork, labelPx) { song.artwork?.resize(labelPx, labelPx) }

    val tint = song.tones.vivid
    Box(Modifier.size(deck)) {
        Box(
            Modifier.size(record).align(androidx.compose.ui.AbsoluteAlignment.BottomLeft).graphicsLayer { }.vinylSurface(tint),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(record * 0.395f).graphicsLayer { rotationZ = if (preview) previewTurn.value else turn.floatValue }) {
                if (preview && labelModel.isNullOrBlank()) {
                    PreviewArtwork(Modifier.fillMaxSize(), CircleShape)
                } else {
                    Artwork(
                        model = labelModel,
                        shape = CircleShape,
                        hairline = false,
                        scaleCorners = false,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            Canvas(Modifier.size(record * 0.395f)) {
                val r = size.minDimension / 2
                drawCircle(Color.Black.copy(alpha = 0.35f), r * 0.96f, style = Stroke(r * 0.016f))
                drawCircle(Color.White.copy(alpha = 0.32f), r * 0.94f, style = Stroke(r * 0.009f))
                drawCircle(Color.Black.copy(alpha = 0.55f), r * 0.105f)
                drawCircle(Metal, r * 0.074f)
                drawCircle(Color.White, r * 0.026f, center - Offset(r * 0.019f, r * 0.02f))
            }
        }

        Canvas(
            Modifier
                .fillMaxSize()
                .then(
                    if (armSeeks && !preview) {
                        Modifier.pointerInput(song.clock, geometry) {
                            var dragging = false
                            detectDragGestures(
                                onDragStart = { start ->
                                    val head = geometry.needleAt(geometry.angleFor(song.clock.fraction) * engaged.value)
                                    dragging = song.clock.durationMs > 0 && hypot(start.x - head.x, start.y - head.y) < 56.dp.toPx()
                                    if (dragging) dragFraction = song.clock.fraction
                                },
                                onDrag = { change, _ ->
                                    if (!dragging) return@detectDragGestures
                                    change.consume()
                                    dragFraction = geometry.fractionFor(change.position)
                                },
                                onDragEnd = {
                                    val f = dragFraction
                                    if (dragging && f != null) song.actions.seek((f * song.clock.durationMs).toLong())
                                    dragging = false
                                    dragFraction = null
                                },
                                onDragCancel = {
                                    dragging = false
                                    dragFraction = null
                                },
                            )
                        }
                    } else {
                        Modifier
                    }
                ),
        ) {
            val fraction = dragFraction ?: song.clock.fraction
            val angle = if (dragFraction != null) geometry.angleFor(fraction) else geometry.angleFor(fraction) * engaged.value
            drawTonearm(geometry, angle, dragFraction != null)
        }
    }
}

private val Metal = Brush.sweepGradient(
    listOf(Color(0xFF69696E), Color(0xFFEDEDEB), Color(0xFF86858A), Color(0xFF36363B),
        Color(0xFFCBCCD0), Color(0xFFF6F5F2), Color(0xFF69696E)),
)

private fun Modifier.vinylSurface(tint: Color) = drawWithCache {
    val r = size.minDimension * 0.5f
    val black = Color(0xFF09090B)
    val glint = lerp(tint, Color.White, 0.78f)
    val sheen = Brush.sweepGradient(
        0f to Color.Transparent, 0.045f to glint.copy(alpha = 0.04f),
        0.102f to glint.copy(alpha = 0.24f), 0.115f to glint.copy(alpha = 0.16f),
        0.17f to Color.Transparent, 0.36f to Color.Transparent,
        0.40f to glint.copy(alpha = 0.07f), 0.48f to Color.Transparent,
        0.54f to glint.copy(alpha = 0.04f), 0.596f to glint.copy(alpha = 0.26f),
        0.62f to glint.copy(alpha = 0.13f), 0.68f to Color.Transparent,
        0.86f to Color.Transparent, 0.91f to glint.copy(alpha = 0.09f), 1f to Color.Transparent,
    )
    val groove = Stroke((r * 0.0024f).coerceAtLeast(0.6f))
    val shadow = Brush.radialGradient(0f to Color.Black, 0.88f to Color.Black.copy(alpha = 0.55f), 1f to Color.Transparent,
        center = Offset(r, r * 1.045f), radius = r * 1.08f)
    onDrawBehind {
        drawCircle(shadow, r * 1.08f, center + Offset(0f, r * 0.045f))
        drawCircle(Metal, r)
        drawCircle(black, r * 0.989f)
        drawCircle(Metal, r * 0.973f, style = Stroke(r * 0.006f))
        drawCircle(lerp(black, tint, 0.065f), r * 0.955f)
        drawCircle(sheen, r * 0.952f)
        for (i in 0..90) {
            val radius = r * (0.935f - i * 0.0055f)
            if (i % 19 == 0) {
                drawCircle(black.copy(alpha = 0.62f), radius, style = Stroke(r * 0.009f))
            } else {
                drawCircle(if (i % 3 == 0) Color.White.copy(alpha = 0.085f) else Color.Black.copy(alpha = 0.36f), radius, style = groove)
            }
        }
        drawCircle(black, r * 0.431f)
        drawCircle(Metal, r * 0.408f, style = Stroke(r * 0.005f))
    }
}

private fun DrawScope.drawTonearm(geometry: ArmGeometry, angle: Float, held: Boolean) {
    val pivot = geometry.pivot
    val base = geometry.baseRadius
    val length = geometry.length
    val steel = geometry.steel
    val tube = geometry.tube
    val u = base / 20f
    val graphite = Color(0xFF202024)
    val shade = Color.Black.copy(alpha = 0.48f)
    drawCircle(shade, base * 1.13f, pivot + Offset(0f, 3 * u))
    drawCircle(steel, base, pivot)
    drawCircle(graphite, base * 0.94f, pivot)
    drawCircle(steel, base * 0.75f, pivot)
    rotate(angle, pivot) {
        val end = pivot + Offset(0f, length)
        fun fitting(at: Offset, w: Float, h: Float, color: Color) {
            drawRoundRect(color, at - Offset(w * u / 2f, h * u / 2f), Size(w * u, h * u), CornerRadius(2 * u))
        }
        val shadowOffset = Offset(5 * u, if (held) 11 * u else 6 * u)
        drawLine(shade, pivot + shadowOffset, end + shadowOffset, 10 * u, StrokeCap.Round)
        drawLine(tube, pivot - Offset(0f, 18 * u), end, 8 * u, StrokeCap.Round)
        fitting(pivot - Offset(0f, 17 * u), 22f, 11f, graphite)
        fitting(pivot - Offset(0f, 20 * u), 21f, 2f, Color.LightGray)
        fitting(pivot + Offset(0f, 25 * u), 11f, 12f, graphite)
        fitting(end - Offset(0f, 25 * u), 11f, 10f, graphite)
        fitting(end - Offset(0f, 22 * u), 11f, 2f, Color(0xFFC7AE83))
        fitting(end + shadowOffset, 18f, 31f, shade)
        fitting(end - Offset(0f, 5 * u), 18f, 32f, graphite)
        fitting(end - Offset(0f, 6 * u), 15f, 27f, Color(0xFF55565A))
        fitting(end - Offset(0f, 6 * u), 12f, 26f, graphite)
        drawLine(Color.LightGray, end + Offset(6 * u, -12 * u), end + Offset(21 * u, -6 * u), 2 * u, StrokeCap.Round)
        for (side in listOf(-1, 1)) drawCircle(Color.LightGray, 1.45f * u, end + Offset(side * 3 * u, -13 * u))
        fitting(end + Offset(0f, 6 * u), 13f, 8f, if (held) Color.White else Color(0xFFE65D42))
    }
    drawCircle(graphite, base * 0.49f, pivot)
    drawCircle(steel, base * 0.37f, pivot)
    drawCircle(graphite, base * 0.11f, pivot)
}

private class ArmGeometry(deck: Float, record: Float) {
    val pivot = Offset(deck * 0.9f, deck * 0.08f)
    val baseRadius = deck * 0.055f
    val steel = Brush.sweepGradient(
        listOf(Color.Gray, Color.White, Color.DarkGray, Color.LightGray, Color.Gray), center = pivot,
    )
    val tube = Brush.horizontalGradient(
        listOf(Color(0xFF676970), Color.White, Color(0xFFB0B2B9), Color(0xFF484A50)),
        startX = pivot.x - baseRadius / 5f, endX = pivot.x + baseRadius / 5f,
    )
    private val center = Offset(record / 2f, deck - record / 2f)
    private val radius = record / 2f
    private val distance = hypot(center.x - pivot.x, center.y - pivot.y)
    val length = distance * 0.98f

    fun needleAt(angle: Float): Offset {
        val a = Math.toRadians(angle.toDouble())
        return Offset(pivot.x - length * sin(a).toFloat(), pivot.y + length * cos(a).toFloat())
    }

    private fun angleAtRadius(share: Float): Float {
        val groove = radius * share
        val cosine = (distance * distance + length * length - groove * groove) / (2f * distance * length)
        val bearing = atan2(pivot.x - center.x, center.y - pivot.y)
        return Math.toDegrees((bearing - kotlin.math.acos(cosine.coerceIn(-1f, 1f))).toDouble()).toFloat()
    }

    private val start = angleAtRadius(OuterGroove)
    private val end = angleAtRadius(InnerGroove)

    fun angleFor(fraction: Float): Float = start + (end - start) * fraction.coerceIn(0f, 1f)

    fun fractionFor(point: Offset): Float {
        val angle = Math.toDegrees(atan2(-(point.x - pivot.x).toDouble(), (point.y - pivot.y).toDouble())).toFloat()
        return ((angle - start) / (end - start)).coerceIn(0f, 1f)
    }
}
