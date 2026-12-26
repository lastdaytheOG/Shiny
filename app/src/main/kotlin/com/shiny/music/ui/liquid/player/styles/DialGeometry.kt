package com.shiny.music.ui.liquid.player.styles

import androidx.compose.ui.geometry.Offset
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.exp

internal const val DialTicks = 120

internal fun dialFractionAt(point: Offset, center: Offset): Float {
    val degrees = Math.toDegrees(atan2((point.y - center.y).toDouble(), (point.x - center.x).toDouble())).toFloat()
    return (((degrees + 90f) % 360f + 360f) % 360f) / 360f
}

internal fun dialFractionHeld(previous: Float, raw: Float): Float = when {
    previous > 0.75f && raw < 0.25f -> 1f
    previous < 0.25f && raw > 0.75f -> 0f
    else -> raw
}

internal fun dialSwell(tick: Int, fraction: Float): Float {
    val gap = abs(tick - fraction * DialTicks)
    val around = minOf(gap, DialTicks - gap)
    return exp(-(around * around) / 14f)
}
