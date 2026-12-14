package com.shiny.music.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.launch
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.scale
import androidx.compose.ui.unit.Dp
import com.shiny.music.ui.liquid.appearance.rememberReducedMotion

/**
 * Shiny Music's motion language.
 *
 * Every spec here is a spring tuned for calm physical settle rather than toy bounce.
 */
object AppMotion {

    /** Immediate press catch. */
    val PressIn: AnimationSpec<Float> = spring(
        dampingRatio = 1f,
        stiffness = 1400f,
    )

    /** Calm, settled release with no overshoot bounce. */
    val PressOut: AnimationSpec<Float> = spring(
        dampingRatio = 0.85f,
        stiffness = 560f,
    )

    /** Shared control spec for switches, slider emphasis, chevrons and choice strips. */
    val Control: AnimationSpec<Float> = spring(
        dampingRatio = 0.86f,
        stiffness = 520f,
    )

    /** Dp-typed counterpart to [Control] for gliding indicators and slider thumbs. */
    val ControlDp: AnimationSpec<Dp> = spring(
        dampingRatio = 0.86f,
        stiffness = 520f,
    )

    /** Taps, toggles, selection changes — settles fast enough to feel instantaneous. */
    val Snappy: AnimationSpec<Float> = spring(
        dampingRatio = 0.9f,
        stiffness = Spring.StiffnessHigh,
    )

    /** The default. Content swaps, expansions, most state changes. */
    val Standard: AnimationSpec<Float> = spring(
        dampingRatio = 0.85f,
        stiffness = Spring.StiffnessMediumLow,
    )

    /** Large surfaces — sheets, the player, anything the size of the screen. */
    val Gentle: AnimationSpec<Float> = spring(
        dampingRatio = 1f,
        stiffness = 260f,
    )

    /** A single, deliberate settle. */
    val Expressive: AnimationSpec<Float> = spring(
        dampingRatio = 0.72f,
        stiffness = 480f,
    )
}

/**
 * Scales the composable down gently while [interactionSource] reports a press.
 */
fun Modifier.pressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.96f,
): Modifier = composed {
    if (rememberReducedMotion()) return@composed this
    val targetScale = pressedScale.coerceIn(0.92f, 0.985f)
    val scale = remember { Animatable(1f) }
    LaunchedEffect(interactionSource, targetScale) {
        var held = 0
        interactionSource.interactions.collect { interaction ->
            when (interaction) {
                is PressInteraction.Press -> {
                    held++
                    launch { scale.animateTo(targetScale, AppMotion.PressIn) }
                }
                is PressInteraction.Release, is PressInteraction.Cancel -> {
                    held = (held - 1).coerceAtLeast(0)
                    if (held == 0) {
                        launch {
                            if (scale.value > targetScale + (1f - targetScale) * 0.35f) scale.animateTo(targetScale, tween(60))
                            scale.animateTo(1f, AppMotion.PressOut)
                        }
                    }
                }
            }
        }
    }
    graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }
}

/** Convenience for call sites that only need the animated value. */
@Composable
fun rememberPressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.96f,
): Float {
    if (rememberReducedMotion()) return 1f
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale.coerceIn(0.92f, 0.985f) else 1f,
        animationSpec = if (pressed) AppMotion.PressIn else AppMotion.PressOut,
        label = "pressScale",
    )
    return scale
}
