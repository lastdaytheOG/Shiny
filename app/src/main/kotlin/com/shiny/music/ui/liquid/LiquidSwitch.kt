package com.shiny.music.ui.liquid

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.SwitchColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.shiny.music.ui.liquid.appearance.rememberReducedMotion
import com.shiny.music.ui.theme.AppMotion

/**
 * The iOS switch: a 51x31 capsule that turns accent, a white knob that glides across and
 * stretches gently while held. Signature-compatible with Material's `Switch`.
 */
@Composable
fun LiquidSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    thumbContent: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    colors: SwitchColors? = null,
    interactionSource: MutableInteractionSource? = null,
) {
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val reduceMotion = rememberReducedMotion()
    val c = Liquid.colors
    val position by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = if (reduceMotion) snap() else AppMotion.Control,
        label = "switchPosition",
    )
    val stretch by animateFloatAsState(
        targetValue = if (!reduceMotion && pressed) 1f else 0f,
        animationSpec = if (reduceMotion) snap() else AppMotion.Snappy,
        label = "switchStretch",
    )
    val track by animateColorAsState(
        targetValue = if (checked) c.accent else c.fill,
        animationSpec = if (reduceMotion) snap() else tween(160),
        label = "switchTrack",
    )
    Canvas(
        modifier = modifier
            .size(width = 51.dp, height = 31.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f }
            .then(
                if (onCheckedChange != null) {
                    Modifier.toggleable(
                        value = checked,
                        enabled = enabled,
                        role = Role.Switch,
                        interactionSource = source,
                        indication = null,
                        onValueChange = onCheckedChange,
                    )
                } else {
                    Modifier
                }
            ),
    ) {
        val h = size.height
        drawRoundRect(color = track, size = size, cornerRadius = CornerRadius(h / 2f))
        val inset = 2.dp.toPx()
        val knob = h - inset * 2
        val knobWidth = knob + 7.dp.toPx() * stretch
        val travel = size.width - inset * 2 - knobWidth
        val x = inset + travel * position
        // A soft shadow under the knob, then the knob.
        drawRoundRect(
            color = Color.Black.copy(alpha = 0.12f),
            topLeft = Offset(x, inset + 1.5.dp.toPx()),
            size = Size(knobWidth, knob),
            cornerRadius = CornerRadius(knob / 2f),
        )
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(x, inset),
            size = Size(knobWidth, knob),
            cornerRadius = CornerRadius(knob / 2f),
        )
    }
}
