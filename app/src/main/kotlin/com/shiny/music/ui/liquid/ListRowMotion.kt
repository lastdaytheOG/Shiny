package com.shiny.music.ui.liquid

import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import com.shiny.music.ui.liquid.appearance.rememberReducedMotion
import com.shiny.music.ui.liquid.customize.CustomizeLook

private val RowSettle = spring(dampingRatio = 0.9f, stiffness = 420f, visibilityThreshold = IntOffset(1, 1))

fun LazyItemScope.listRowMotion(): Modifier =
    Modifier.animateItem(fadeInSpec = null, placementSpec = RowSettle, fadeOutSpec = tween(150))

@Composable
fun listMotionAllowed(): Boolean = !rememberReducedMotion() && CustomizeLook.animations

@Stable
class ListRowMotion internal constructor(private val allowed: () -> Boolean) {
    var armed by mutableStateOf(false)
        private set

    fun arm() {
        if (allowed()) armed = true
    }
}

@Composable
fun rememberListRowMotion(): ListRowMotion {
    val reduced = rememberReducedMotion()
    return remember(reduced) { ListRowMotion { !reduced && CustomizeLook.animations } }
}
