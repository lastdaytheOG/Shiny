package com.shiny.music.ui.liquid.player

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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import com.shiny.music.ui.liquid.ArtworkTones
import com.shiny.music.ui.liquid.NeutralTones
import com.shiny.music.ui.liquid.rememberArtworkTones
import kotlin.math.PI
import kotlin.math.sin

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
    }
}

internal fun ArtworkTones.underMoonlight(): ArtworkTones = if (!isMonochrome) this else copy(
    deep = lerp(deep, Color(0xFF141B2E), 0.75f),
    vivid = lerp(vivid, Color(0xFF5B6E9C), 0.70f),
    accent = lerp(accent, Color(0xFF9388C2), 0.65f),
)

@Composable
private fun LyricsDrift(artworkUrl: String?, motion: LyricsMotion, modifier: Modifier) {
    val source = rememberArtworkTones(artworkUrl, NeutralTones).underMoonlight()
    val tones = com.shiny.music.ui.liquid.rememberArtworkPalette(source).tones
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

internal object LyricsSky {
    fun of(tones: ArtworkTones): Triple<Color, Color, Color> = tones.underMoonlight().dusk()
}
