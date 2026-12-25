package com.shiny.music.ui.liquid.customize

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Density
import com.shiny.music.ui.liquid.Liquid

enum class ThemeBackdrop(val title: String) {
    Plain("Plain"),
    Glow("Glow"),
    Horizon("Horizon"),
}

@Immutable
data class ThemeScene(val kind: ThemeBackdrop, val first: Color, val second: Color, val third: Color)

internal fun glowPeak(color: Color): Float = 0.34f * (1f - 0.8f * color.luminance())

class ScenePainter(private val scene: ThemeScene?, private val ground: Color) {
    private var size = Size.Unspecified
    private var paint: DrawScope.() -> Unit = {}

    fun draw(scope: DrawScope) {
        if (scene == null || scene.kind == ThemeBackdrop.Plain) {
            scope.drawRect(ground)
            return
        }
        if (scope.size != size) {
            size = scope.size
            paint = if (scene.kind == ThemeBackdrop.Glow) glow(scope.size, scene, ground) else horizon(scope.size, scene, ground, scope)
        }
        paint(scope)
    }
}

private fun halo(color: Color, peak: Float, center: Offset, radius: Float) = Brush.radialGradient(
    0f to color.copy(alpha = peak),
    0.35f to color.copy(alpha = peak * 0.62f),
    0.7f to color.copy(alpha = peak * 0.18f),
    1f to color.copy(alpha = 0f),
    center = center,
    radius = radius.coerceAtLeast(1f),
)

private fun glow(size: Size, scene: ThemeScene, ground: Color): DrawScope.() -> Unit {
    val w = size.width
    val h = size.height
    val halos = listOf(
        halo(scene.first, glowPeak(scene.first), Offset(w * 0.02f, h * 0.10f), h * 0.52f),
        halo(scene.second, glowPeak(scene.second) * 0.85f, Offset(w * 1.05f, h * 0.50f), h * 0.46f),
        halo(scene.third, glowPeak(scene.third) * 0.80f, Offset(w * 0.10f, h * 0.98f), h * 0.44f),
    )
    return {
        drawRect(ground)
        halos.forEach { drawRect(it) }
    }
}

private fun horizon(size: Size, scene: ThemeScene, ground: Color, density: Density): DrawScope.() -> Unit {
    val w = size.width
    val h = size.height
    val line = h * 0.70f
    val hair = with(density) { 1f * this.density }
    val sky = halo(scene.second, 0.30f, Offset(w * 0.5f, line), w * 0.95f)
    val high = halo(scene.first, 0.16f, Offset(w * 0.9f, 0f), w * 1.1f)
    val floor = Brush.verticalGradient(
        0f to scene.first.copy(alpha = 0.22f), 0.35f to scene.first.copy(alpha = 0.09f), 1f to scene.first.copy(alpha = 0.05f),
        startY = line, endY = h,
    )
    val rim = Brush.horizontalGradient(
        0f to Color.Transparent, 0.5f to scene.first.copy(alpha = 0.55f), 1f to Color.Transparent,
    )
    val depth = h - line
    val rows = List(9) { val t = (it + 1) / 9f; line + depth * t * t }
    val columns = (-9..9).map { Offset(w * (0.5f + it * 0.055f), line) to Offset(w * (0.5f + it * 0.34f), h) }
    return {
        drawRect(ground)
        drawRect(high)
        drawRect(sky)
        rows.forEach { drawLine(floor, Offset(0f, it), Offset(w, it), hair) }
        columns.forEach { (from, to) -> drawLine(floor, from, to, hair) }
        drawRect(rim, Offset(0f, line - hair / 2f), Size(w, hair))
    }
}

@Composable
fun Modifier.pageGround(ground: Color = Liquid.colors.background): Modifier {
    val scene = Liquid.colors.scene?.takeIf { ground == Liquid.colors.background }
    return drawWithCache {
        val painter = ScenePainter(scene, ground)
        onDrawBehind { painter.draw(this) }
    }
}

@Composable
fun Modifier.meltIntoScene(from: Float = 0.62f): Modifier {
    if (Liquid.colors.scene == null) return this
    return graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        drawRect(Brush.verticalGradient(from to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
    }
}
