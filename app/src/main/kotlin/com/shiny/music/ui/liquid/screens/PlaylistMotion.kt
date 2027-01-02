package com.shiny.music.ui.liquid.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import androidx.navigation.compose.currentBackStackEntryAsState
import com.shiny.music.ui.liquid.listMotionAllowed

internal fun playlistProgress(value: Float, start: Float, end: Float): Float {
    val t = ((value - start) / (end - start)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

internal class PlaylistMotion(val list: LazyListState, val light: Boolean, val enabled: Boolean) {
    val reveal = Animatable(if (enabled) 0f else 1f)
    var titleBottom by mutableFloatStateOf(Float.MAX_VALUE)
    var barBottom = 0f
    var blendDistance = 1f
    val collapse: Float get() = if (list.firstVisibleItemIndex != 0) 1f else
        playlistProgress(barBottom - titleBottom, -blendDistance, 0f)
    val scroll: Float get() = if (list.firstVisibleItemIndex == 0) list.firstVisibleItemScrollOffset.toFloat() else Float.MAX_VALUE
}

internal val LocalPlaylistMotion = staticCompositionLocalOf<PlaylistMotion?> { null }

@Composable
internal fun rememberPlaylistMotion(nav: NavController?, list: LazyListState, minimal: Boolean): PlaylistMotion? {
    if (nav == null) return null
    val enabled = listMotionAllowed()
    val motion = remember(list, minimal, enabled) { PlaylistMotion(list, minimal, enabled) }
    val current by nav.currentBackStackEntryAsState()
    val parent = remember(nav) { nav.previousBackStackEntry }
    val leaving = parent != null && current === parent
    val flight = LocalSearchFlight.current
    DisposableEffect(motion, flight) {
        val check = { motion.enabled && motion.scroll < 1f }
        flight?.atStart = check
        onDispose { if (flight?.atStart === check) flight.atStart = null }
    }
    LaunchedEffect(motion, leaving) {
        if (enabled) motion.reveal.animateTo(if (leaving) 0f else 1f,
            tween(if (leaving) 210 else if (minimal) 245 else 390, easing = androidx.compose.animation.core.LinearEasing))
    }
    return motion
}

@Composable
internal fun Modifier.playlistReveal(delay: Float = 0f, distance: Int = 0, title: Boolean = false): Modifier {
    val motion = LocalPlaylistMotion.current ?: return this
    if (!motion.enabled) return this
    val tracked = if (title) onGloballyPositioned {
        motion.titleBottom = it.positionInRoot().y + it.size.height
    } else this
    return tracked.graphicsLayer {
        val progress = playlistProgress(motion.reveal.value, delay, 1f)
        val collapse = if (title) motion.collapse else 0f
        alpha = progress * (1f - collapse)
        translationY = distance.dp.toPx() * (1f - progress) * (if (motion.light) .5f else 1f)
        if (title) {
            scaleX = 1f - .035f * collapse
            scaleY = scaleX
        }
    }
}

@Composable
internal fun Modifier.playlistCover(): Modifier {
    val motion = LocalPlaylistMotion.current ?: return this
    if (!motion.enabled) return this
    return graphicsLayer {
        val progress = playlistProgress(motion.scroll, 0f, size.height.coerceAtLeast(1f))
        scaleX = 1f - .065f * progress
        scaleY = scaleX
        translationY = size.height * .025f * progress
    }
}
