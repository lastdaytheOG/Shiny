package com.shiny.music.ui.liquid.player

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.shiny.music.ui.liquid.ArtworkTones
import com.shiny.music.ui.liquid.NeutralTones
import com.shiny.music.ui.liquid.rememberArtworkTones
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

@Stable
class LyricsStage {
    internal var motion by mutableStateOf<LyricsMotion?>(null)
}

@Composable
internal fun LyricsStageBackdrop(stage: LyricsStage, artworkUrl: String?, visible: Boolean) {
    val current = stage.motion
    var last by remember { mutableStateOf<LyricsMotion?>(null) }
    if (current != null && current !== last) last = current
    val shown = visible && current != null
    val presence = animateFloatAsState(if (shown) 1f else 0f, tween(if (shown) 520 else 260), label = "lyricsBackdrop")
    val drawn by remember { derivedStateOf { presence.value > 0f } }
    val motion = last ?: return
    if (!shown && !drawn) return
    LyricsBackdrop(motion, artworkUrl, Modifier.graphicsLayer { alpha = presence.value })
}

@Composable
internal fun LyricsBackdrop(motion: LyricsMotion, artworkUrl: String?, modifier: Modifier = Modifier) {
    when (LyricsFx.effects.background) {
        LyricsBackground.Player -> Unit
        LyricsBackground.Drift -> LyricsDrift(artworkUrl, motion, modifier)
        LyricsBackground.Scenes -> LyricsScenes(artworkUrl, motion, modifier)
    }
}

internal fun ArtworkTones.underMoonlight(): ArtworkTones = if (!isMonochrome) this else copy(
    deep = lerp(deep, Color(0xFF141B2E), 0.75f),
    vivid = lerp(vivid, Color(0xFF5B6E9C), 0.70f),
    accent = lerp(accent, Color(0xFF9388C2), 0.65f),
)

@Composable
private fun LyricsDrift(artworkUrl: String?, motion: LyricsMotion, modifier: Modifier) {
    val tones = rememberArtworkTones(artworkUrl, NeutralTones).underMoonlight()
    val lines = motion.timeline.size.coerceAtLeast(1)
    val still = com.shiny.music.ui.liquid.appearance.rememberReducedMotion() ||
        !com.shiny.music.ui.liquid.customize.CustomizeLook.animations
    val ground = tones.dusk().third
    val glows = remember(tones) { tones.dusk().let { (low, middle, _) -> listOf(low, tones.accent.rich(1.1f, 0.18f), middle) } }
    Box(modifier.fillMaxSize().drawBehind { drawRect(ground) }) {
        glows.forEachIndexed { index, color ->
            Spacer(
                Modifier.fillMaxSize().graphicsLayer {
                    val through = if (still) 0.3f else ((motion.cursor + 1f) / lines).coerceIn(0f, 1f)
                    val turn = (through * 2.2f + index / 3f) * 2f * PI.toFloat()
                    translationX = size.width * 0.34f * sin(turn)
                    translationY = size.height * (0.10f + 0.24f * (index - 1) + 0.12f * sin(turn * 0.7f + index))
                }.drawWithCache {
                    val radius = size.width * 1.05f
                    val center = Offset(size.width / 2f, size.height * 0.45f)
                    val brush = Brush.radialGradient(
                        0f to color.copy(alpha = 0.62f), 0.35f to color.copy(alpha = 0.40f),
                        0.7f to color.copy(alpha = 0.12f), 1f to color.copy(alpha = 0f),
                        center = center, radius = radius,
                    )
                    onDrawBehind { drawCircle(brush, radius, center) }
                },
            )
        }
    }
}

@Composable
private fun LyricsScenes(artworkUrl: String?, motion: LyricsMotion, modifier: Modifier) {
    val sections = remember(motion.timeline) { lyricSections(motion.timeline) }
    if (sections.seeds.isEmpty()) return
    val tones = rememberArtworkTones(artworkUrl, NeutralTones).underMoonlight()
    val seed by remember(motion, sections) {
        derivedStateOf { sections.seeds[sections.sectionOf[motion.line.coerceIn(0, sections.sectionOf.lastIndex)]] }
    }
    Crossfade(targetState = seed, animationSpec = tween(1400), label = "lyricScene", modifier = modifier.fillMaxSize()) { shown ->
        Spacer(Modifier.fillMaxSize().graphicsLayer().lyricScene(shown, tones))
    }
}

private fun ridge(random: Random, steps: Int, roughness: Float): FloatArray {
    val out = FloatArray(steps + 1)
    out[0] = random.nextFloat()
    out[steps] = random.nextFloat()
    var span = steps
    var reach = 0.55f
    while (span > 1) {
        var at = 0
        while (at < steps) {
            out[at + span / 2] = (out[at] + out[at + span]) / 2f + (random.nextFloat() - 0.5f) * reach
            at += span
        }
        span /= 2
        reach *= roughness
    }
    return out
}

private fun sunsetHue(hue: Float): Float = when (hue) {
    in 32f..80f -> 26f + (hue - 32f) * 0.14f
    in 80f..150f -> 142f + (hue - 80f) * 0.3f
    else -> hue
}

private fun Color.hsv(): FloatArray = FloatArray(3).also { android.graphics.Color.colorToHSV(toArgb(), it) }

private fun Color.rich(boost: Float, top: Float): Color {
    val (hue, strength, value) = hsv()
    val shade = sunsetHue(hue)
    val full = (strength * boost).coerceIn(0f, 0.88f)
    var bright = value.coerceIn(0.35f, 0.95f)
    var tone = Color.hsv(shade, full, bright)
    while (tone.luminance() > top && bright > 0.1f) {
        bright -= 0.02f
        tone = Color.hsv(shade, full, bright)
    }
    return tone
}

internal fun ArtworkTones.dusk(): Triple<Color, Color, Color> {
    val low = vivid.rich(1.15f, 0.27f)
    val (hue, strength) = low.hsv()
    val turn = if (hue < 60f || hue > 290f) -48f else if (hue < 200f) 42f else 34f
    val middle = Color.hsv((hue + turn + 360f) % 360f, (strength * 0.92f).coerceAtMost(0.8f), 0.50f).let {
        var tone = it
        while (tone.luminance() > 0.085f) tone = lerp(tone, Color.Black, 0.06f)
        tone
    }
    val (dusk, depth) = middle.hsv()
    return Triple(low, middle, Color.hsv((dusk + turn * 0.6f + 360f) % 360f, (depth * 0.95f).coerceAtMost(0.75f), 0.13f))
}

private fun Modifier.lyricScene(seed: Int, tones: ArtworkTones): Modifier = drawWithCache {
    val random = Random(seed)
    val w = size.width
    val h = size.height
    val kind = Math.floorMod(seed, 3)
    val (haze, middle, zenith) = tones.dusk()
    val horizon = h * (if (kind == 2) 0.565f else 0.66f)
    val sky = Brush.verticalGradient(
        0f to zenith,
        0.30f to lerp(zenith, middle, 0.45f),
        0.68f to middle,
        1f to haze,
        endY = horizon,
    )
    val orb = when (kind) {
        0 -> Offset(w * (0.22f + 0.56f * random.nextFloat()), h * 0.52f)
        1 -> Offset(w * (0.70f + 0.14f * random.nextFloat()), h * 0.19f)
        else -> Offset(w * (0.30f + 0.40f * random.nextFloat()), horizon)
    }
    val orbRadius = w * (if (kind == 1) 0.035f else 0.115f)
    val light = lerp(haze, Color.White, 0.68f)
    val glow = Brush.radialGradient(
        0f to light.copy(alpha = 0.42f), 0.3f to light.copy(alpha = 0.16f), 1f to light.copy(alpha = 0f),
        center = orb, radius = w * 0.85f,
    )
    val disc = Brush.radialGradient(
        0f to light.copy(alpha = 0.95f), 0.86f to light.copy(alpha = 0.88f), 1f to light.copy(alpha = 0f),
        center = orb, radius = orbRadius,
    )
    val stars = List(if (kind == 1) 70 else 0) {
        Triple(Offset(random.nextFloat() * w, random.nextFloat() * h * 0.55f), 0.4f + random.nextFloat() * 0.7f, 0.15f + random.nextFloat() * 0.4f)
    }
    val steps = 128
    val layers = if (kind == 2) emptyList() else List(4) { layer ->
        val base = h * (0.53f + layer * 0.085f)
        val tall = h * (if (kind == 0) 0.15f - layer * 0.02f else 0.06f)
        val phase = random.nextFloat() * 2f * PI.toFloat()
        val heights = if (kind == 0) {
            ridge(random, steps, 0.52f)
        } else {
            FloatArray(steps + 1) { 0.5f + 0.5f * sin(it / steps.toFloat() * (2.2f + layer * 0.7f) * PI.toFloat() + phase) }
        }
        val path = Path().apply {
            moveTo(0f, h)
            heights.forEachIndexed { i, y -> lineTo(w * i / steps, base + tall * (0.5f - y)) }
            lineTo(w, h)
            close()
        }
        val far = lerp(haze, zenith, 0.28f + layer * 0.24f)
        path to Brush.verticalGradient(listOf(far, lerp(far, zenith, 0.55f)), startY = base - tall, endY = base + h * 0.2f)
    }
    val sea = Brush.verticalGradient(listOf(lerp(haze, middle, 0.55f), lerp(middle, zenith, 0.7f), lerp(zenith, Color.Black, 0.45f)), startY = horizon, endY = h)
    val path = Brush.radialGradient(
        0f to light.copy(alpha = 0.34f), 0.5f to light.copy(alpha = 0.10f), 1f to light.copy(alpha = 0f),
        center = Offset(orb.x, horizon), radius = w * 0.42f,
    )
    val glints = List(if (kind == 2) 22 else 0) { i ->
        val f = i / 21f
        val y = horizon + (h - horizon) * 0.62f * f * f + 4.dp.toPx()
        val wide = w * (0.16f - 0.10f * f) * (0.5f + random.nextFloat() * 0.7f)
        Triple(Offset(orb.x - wide / 2f + (random.nextFloat() - 0.5f) * w * 0.06f, y), wide, 0.55f * (1f - f) * (1f - f))
    }
    val veil = Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.14f), 0.5f to Color.Black.copy(alpha = 0.16f), 1f to Color.Black.copy(alpha = 0.34f))
    val dot = 1.dp.toPx()
    onDrawBehind {
        drawRect(sky)
        stars.forEach { (at, r, a) -> drawCircle(Color.White.copy(alpha = a), r * dot, at) }
        drawRect(glow)
        if (kind != 0) drawCircle(disc, orbRadius, orb)
        layers.forEach { (path, brush) -> drawPath(path, brush) }
        if (kind == 2) {
            drawRect(sea, Offset(0f, horizon), Size(w, h - horizon))
            withTransform({ scale(0.55f, 2.4f, Offset(orb.x, horizon)) }) {
                drawRect(path, Offset(orb.x - w * 0.42f, horizon), Size(w * 0.84f, w * 0.42f))
            }
            glints.forEach { (at, wide, a) ->
                drawOval(light.copy(alpha = a), at, Size(wide, 2.4f * dot))
            }
        }
        drawRect(veil)
    }
}

internal object LyricsSky {
    fun of(tones: ArtworkTones): Triple<Color, Color, Color> = tones.underMoonlight().dusk()
}
