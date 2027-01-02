package com.shiny.music.ui.liquid.shell

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.shiny.music.ui.liquid.ArtworkTones
import com.shiny.music.ui.liquid.Liquid
import com.shiny.music.ui.liquid.LiquidColors
import com.shiny.music.ui.liquid.artworkHue
import com.shiny.music.ui.liquid.cachedArtworkTones
import com.shiny.music.ui.liquid.loadArtworkTones
import com.shiny.music.ui.player.LocalPlayerExpansion
import kotlinx.coroutines.isActive

internal fun LiquidColors.miniReflection(tones: ArtworkTones?): Color {
    val source = if (tones == null || tones.isMonochrome) accent else tones.vivid
    return artworkHue(source).copy(alpha = 1f)
}

internal fun LiquidColors.miniInk(hue: Color): Color =
    lerp(label, hue, if (isDark) .16f else .08f).copy(alpha = .84f)

internal fun miniProgress(position: Long, duration: Long): Float =
    if (duration <= 0L) 0f else (position.toFloat() / duration).coerceIn(0f, 1f)

// Keep Media3 polling at 1 Hz. Only animate short forward ticks, never a seek or reset.
internal fun glideMiniTick(old: Float, new: Float): Boolean =
    old > 0f && new > old && new - old <= .025f && new < 1f

@Composable
internal fun rememberMiniProgress(sample: State<Float>, id: String?, playing: Boolean, motion: Boolean): State<Float> {
    val shown = remember(id) { Animatable(sample.value) }
    LaunchedEffect(shown, sample, playing, motion) {
        snapshotFlow { sample.value }.collectLatest { next ->
            if (playing && motion && glideMiniTick(shown.value, next)) {
                shown.animateTo(next, tween(260))
            } else shown.snapTo(next)
        }
    }
    return shown.asState()
}

@Composable
internal fun rememberMiniReflection(url: String?, saver: Boolean, motion: Boolean): State<Color> {
    val context = LocalContext.current.applicationContext
    val colors = Liquid.colors
    // Keep the old hue during a cache miss. Only the final sample changes the glass.
    val tones by produceState<ArtworkTones?>(null, url, saver) {
        value = url?.let {
            cachedArtworkTones(it) ?: if (!saver || it.startsWith("content:") || it.startsWith("file:"))
                loadArtworkTones(context, it) else null
        }
    }
    val target = remember(colors, tones) { colors.miniReflection(tones) }
    return animateColorAsState(target, if (motion) tween(360) else snap(), label = "miniReflection")
}

@Composable
internal fun rememberMiniBreath(playing: Boolean, motion: Boolean): State<Float> {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val expansion = LocalPlayerExpansion.current
    val visible by remember(expansion) { derivedStateOf { (expansion?.progress ?: 0f) < .14f } }
    val breath = remember { Animatable(0f) }
    LaunchedEffect(lifecycle, playing, motion, visible) {
        if (!motion || !visible) {
            breath.snapTo(0f)
        } else if (!playing) {
            breath.animateTo(0f, tween(220))
        } else {
            lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                while (isActive) {
                    breath.animateTo(1f, tween(2800, easing = FastOutSlowInEasing))
                    breath.animateTo(0f, tween(3200, easing = FastOutSlowInEasing))
                }
            }
        }
    }
    return breath.asState()
}

// The specular edge and the wash sit inside the existing capsule. No second backdrop.
internal fun Modifier.miniSurface(colors: LiquidColors, hue: State<Color>): Modifier = drawWithCache {
    val radius = size.height / 2f
    val corner = CornerRadius(radius)
    val start = if (layoutDirection == LayoutDirection.Rtl) size.width - radius else radius
    val intensity = when {
        colors.airy -> .11f
        colors.themed && colors.background == Color.Black -> .15f
        !colors.isDark -> .16f
        colors.scene != null -> .21f
        else -> .24f
    }
    val tint = hue.value
    val reflection = Brush.radialGradient(
        listOf(tint.copy(alpha = intensity), tint.copy(alpha = intensity * .42f), tint.copy(alpha = 0f)),
        center = Offset(start, radius * 1.22f), radius = (size.width * .69f).coerceAtLeast(1f),
    )
    val edge = Brush.verticalGradient(
        listOf(Color.White.copy(alpha = if (colors.isDark) .23f else .65f), Color.Transparent),
        endY = radius.coerceAtLeast(1f),
    )
    val rim = Stroke(.85.dp.toPx())
    val veil = colors.background.copy(alpha = if (colors.isDark) .25f else .34f)
    onDrawBehind {
        drawRoundRect(veil, cornerRadius = corner)
        drawRoundRect(reflection, cornerRadius = corner)
        drawRoundRect(edge, cornerRadius = corner, style = rim)
    }
}

// Trace the lower straight and the adjoining arcs at a constant distance from the edge.
internal fun Modifier.miniTimeline(colors: LiquidColors, hue: State<Color>, fraction: () -> Float) =
    drawWithCache {
        val center = size.height / 2f
        val r = (center - 2.dp.toPx()).coerceAtLeast(0f)
        val left = Rect(Offset(center, center), r)
        val right = Rect(Offset(size.width - center, center), r)
        val track = Path().apply {
            if (layoutDirection == LayoutDirection.Ltr) {
                arcTo(left, 130f, -40f, true)
                arcTo(right, 90f, -40f, false)
            } else {
                arcTo(right, 50f, 40f, true)
                arcTo(left, 90f, 40f, false)
            }
        }
        val measure = PathMeasure().apply { setPath(track, false) }
        val played = Path()
        val fine = Stroke(1.35.dp.toPx(), cap = StrokeCap.Round)
        val glow = Stroke(3.5.dp.toPx(), cap = StrokeCap.Round)
        val rail = colors.label.copy(alpha = .13f)
        onDrawBehind {
            drawPath(track, rail, style = fine)
            val length = measure.length * fraction().coerceIn(0f, 1f)
            if (length > 0f) {
                played.reset()
                measure.getSegment(0f, length, played, true)
                val color = hue.value
                val ink = lerp(colors.label, color, if (colors.isDark) .52f else .39f)
                drawPath(played, color.copy(alpha = .16f), style = glow)
                drawPath(played, ink, style = fine)
            }
        }
    }

internal class MiniQueuePosition {
    private var lastId: String? = null
    private var lastIndex = -1
    private var nextId: String? = null

    fun record(id: String?, index: Int, next: String?) {
        lastId = id
        lastIndex = index
        nextId = next
    }

    fun direction(id: String?, index: Int): Float = when {
        lastId == null || id == null || id == lastId -> 0f
        id == nextId -> 1f
        index >= 0 && index < lastIndex -> -1f
        else -> 1f
    }
}
