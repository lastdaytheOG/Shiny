package com.shiny.music.ui.liquid.lockscreen

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.runtime.Stable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

internal const val ArrivalMs = 880

private val Settle = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)

internal enum class LockPart(
    val start: Float,
    val length: Float,
    val rise: Dp,
    val from: Float,
    val follow: Float,
    val fade: Float,
    val origin: TransformOrigin,
) {
    Clock(0.02f, 0.72f, (-16).dp, 0.92f, 0.42f, 1.5f, TransformOrigin(0.5f, 0f)),
    Middle(0.1f, 0.78f, 26.dp, 0.9f, 0.7f, 1.25f, TransformOrigin.Center),
    Foot(0.18f, 0.82f, 44.dp, 0.97f, 1f, 1.05f, TransformOrigin(0.5f, 1f)),
}

@Stable
internal class LockMotion(
    val arrival: () -> Float,
    val lifted: () -> Float,
    val dissolves: () -> Boolean,
) {
    companion object {
        val Still = LockMotion({ 1f }, { 0f }, { false })
    }
}

internal object LockChoreography {
    fun arrived(part: LockPart, time: Float): Float =
        Settle.transform(((time - part.start) / part.length).coerceIn(0f, 1f))

    fun appeared(part: LockPart, time: Float): Float =
        ((time - part.start) / (part.length * 0.42f)).coerceIn(0f, 1f)

    fun groundAlpha(time: Float, dissolves: Boolean): Float =
        if (dissolves) (time / 0.36f).coerceIn(0f, 1f).let { it * it * (3f - 2f * it) } else 1f

    fun groundScale(time: Float): Float = 1.07f - 0.07f * Settle.transform(time.coerceIn(0f, 1f))

    fun lifting(distance: Float, height: Float): Float =
        if (height <= 0f) 0f else (distance / (height * 0.42f)).coerceIn(0f, 1f)
}

internal fun Modifier.lockPart(part: LockPart, motion: LockMotion): Modifier =
    if (motion === LockMotion.Still) this else graphicsLayer { place(part, motion) }

private fun GraphicsLayerScope.place(part: LockPart, motion: LockMotion) {
    val time = motion.arrival()
    val here = LockChoreography.arrived(part, time)
    val lift = motion.lifted()
    val scale = part.from + (1f - part.from) * here
    transformOrigin = part.origin
    scaleX = scale
    scaleY = scale
    translationY = part.rise.toPx() * (1f - here) - lift * LiftTravel.toPx() * part.follow
    alpha = LockChoreography.appeared(part, time) * (1f - lift * part.fade).coerceIn(0f, 1f)
}

internal fun Modifier.lockGround(motion: LockMotion): Modifier =
    if (motion === LockMotion.Still) this else graphicsLayer {
        val scale = LockChoreography.groundScale(motion.arrival()) + 0.05f * motion.lifted()
        scaleX = scale
        scaleY = scale
        alpha = LockChoreography.groundAlpha(motion.arrival(), motion.dissolves())
    }

private val LiftTravel = 330.dp
