package com.shiny.music.ui.theme

import com.shiny.music.ui.liquid.customize.CustomizeLook
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.launch
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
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
        stiffness = 1900f,
    )

    /** Calm, settled release with no overshoot bounce. */
    val PressOut: AnimationSpec<Float> = spring(
        dampingRatio = 0.92f,
        stiffness = 640f,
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
    val progress = rememberPressProgress(interactionSource, false)
    graphicsLayer {
        val scale = 1f - (1f - targetScale) * progress.value
        scaleX = scale
        scaleY = scale
    }
}

@Composable
fun rememberPressScale(interactionSource: InteractionSource, pressedScale: Float = 0.96f): Float {
    if (rememberReducedMotion()) return 1f
    val progress = rememberPressProgress(interactionSource, false)
    return 1f - (1f - pressedScale.coerceIn(0.92f, 0.985f)) * progress.value
}

internal suspend fun InteractionSource.trackPress(
    onChange: suspend (pressed: Boolean, cancelled: Boolean) -> Unit,
) = kotlinx.coroutines.coroutineScope {
    val active = mutableSetOf<PressInteraction.Press>()
    var animation: kotlinx.coroutines.Job? = null
    interactions.collect { event ->
        when (event) {
            is PressInteraction.Press -> if (!active.add(event) || active.size != 1) return@collect
            is PressInteraction.Release -> if (!active.remove(event.press) || active.isNotEmpty()) return@collect
            is PressInteraction.Cancel -> if (!active.remove(event.press) || active.isNotEmpty()) return@collect
            else -> return@collect
        }
        animation?.cancel()
        animation = launch { onChange(active.isNotEmpty(), event is PressInteraction.Cancel) }
    }
}

@Composable
internal fun rememberPressProgress(source: InteractionSource, reduced: Boolean): Animatable<Float, *> {
    val progress = remember(source, reduced) { Animatable(0f) }
    LaunchedEffect(source, reduced) {
        source.trackPress { pressed, cancelled ->
            when {
                reduced -> progress.snapTo(if (pressed) 1f else 0f)
                pressed -> progress.animateTo(1f, AppMotion.PressIn)
                cancelled -> progress.animateTo(0f, tween(110))
                else -> {
                    if (progress.value < 0.65f) progress.animateTo(1f, tween(55))
                    progress.animateTo(0f, AppMotion.PressOut)
                }
            }
        }
    }
    return progress
}

@Composable
fun Modifier.dialogEntrance(): Modifier {
    if (rememberReducedMotion() || !CustomizeLook.animations) return this
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, spring(dampingRatio = 0.9f, stiffness = 520f)) }
    return graphicsLayer {
        val p = appear.value
        scaleX = 1.12f - 0.12f * p
        scaleY = scaleX
        alpha = p.coerceIn(0f, 1f)
    }
}
