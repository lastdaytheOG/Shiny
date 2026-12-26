package com.shiny.music.ui.liquid.player.styles

import androidx.compose.ui.geometry.Offset
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

internal const val OuterGroove = 0.9f
internal const val InnerGroove = 0.47f

internal class TurntableGeometry(val deck: Float) {
    val center = Offset(deck * 0.45f, deck * 0.54f)
    val radius = deck * 0.405f
    val pivot = Offset(deck * 0.9f, deck * 0.135f)
    val unit = deck * 0.0027f
    private val distance = hypot(center.x - pivot.x, center.y - pivot.y)
    val length = distance * 0.98f

    private val start = angleAtRadius(OuterGroove)
    private val end = angleAtRadius(InnerGroove)

    fun angleFor(fraction: Float): Float = start + (end - start) * fraction.coerceIn(0f, 1f)

    fun needleAt(angle: Float): Offset {
        val a = Math.toRadians(angle.toDouble())
        return Offset(pivot.x - length * sin(a).toFloat(), pivot.y + length * cos(a).toFloat())
    }

    fun fractionOf(angle: Float): Float = ((angle - start) / (end - start)).coerceIn(0f, 1f)

    fun bearingOf(point: Offset): Float =
        Math.toDegrees(atan2(-(point.x - pivot.x).toDouble(), (point.y - pivot.y).toDouble())).toFloat()

    fun distanceToHead(point: Offset, angle: Float): Float {
        val tip = needleAt(angle)
        val from = pivot + (tip - pivot) * 0.82f
        val line = tip - from
        val along = (((point.x - from.x) * line.x + (point.y - from.y) * line.y) /
            (line.x * line.x + line.y * line.y)).coerceIn(0f, 1f)
        val nearest = from + line * along
        return hypot(point.x - nearest.x, point.y - nearest.y)
    }

    private fun angleAtRadius(share: Float): Float {
        val groove = radius * share
        val cosine = (distance * distance + length * length - groove * groove) / (2f * distance * length)
        val bearing = atan2(pivot.x - center.x, center.y - pivot.y)
        return Math.toDegrees((bearing - acos(cosine.coerceIn(-1f, 1f))).toDouble()).toFloat()
    }
}
