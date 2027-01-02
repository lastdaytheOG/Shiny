package com.shiny.music.ui.liquid.shell

import android.os.SystemClock
import androidx.compose.ui.util.lerp
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import com.shiny.music.ui.liquid.artworkMotion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal fun chromeDestination(progress: Float, velocityDp: Float): Float = when {
    velocityDp < -460f -> 1f
    velocityDp > 460f -> 0f
    progress >= .5f -> 1f
    else -> 0f
}

private fun phase(value: Float): Float {
    val t = value.coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

// Reserve the middle slot before descending past the top of the navigation row.
internal fun chromeFold(progress: Float) = phase(progress / .60f)
internal fun chromeDrop(progress: Float) = phase((progress - .50f) / .50f)

internal fun chromeControlsLocked(progress: Float) = progress != 0f

internal class ChromeFrame(
    progress: Float,
    width: Int,
    tabHeight: Int,
    playerHeight: Int,
    gap: Int,
    homeExtra: Int,
    hasSearch: Boolean,
    minContent: Int,
) {
    private val fold = chromeFold(progress)
    private val drop = chromeDrop(progress)
    private val sideCount = if (hasSearch) 2 else 1
    val orb = minOf(tabHeight, ((width - minContent) / sideCount - gap).coerceAtLeast(0))
    private val searchWidth = if (hasSearch) orb + gap else 0
    val fullTabs = (width - searchWidth).coerceAtLeast(0)
    val tabs = lerp(fullTabs, orb, fold)
    val start = lerp(0, orb + gap, fold)
    val playerWidth = (width - start - lerp(0, searchWidth, fold)).coerceAtLeast(0)
    val height = lerp(playerHeight, tabHeight, drop)
    val rowTop = lerp(playerHeight + gap + homeExtra, 0, drop)
}

@Stable
class LiquidChromeState internal constructor(
    private val scope: CoroutineScope,
    private val density: Float,
    private val enabled: Boolean,
) {
    var progress by mutableFloatStateOf(0f)
        private set
    private var settling: Job? = null
    private var idle: Job? = null
    private var lastInput = 0L
    private var tracking = false

    private fun settle(target: Float) {
        tracking = false
        idle?.cancel()
        idle = null
        settling?.cancel()
        if (progress == target) return
        settling = scope.launch {
            animate(progress, target, animationSpec = spring(dampingRatio = .96f, stiffness = 330f)) { value, _ ->
                progress = value.coerceIn(0f, 1f)
            }
            progress = target
        }
    }

    fun expand() = settle(0f)

    val nestedScrollConnection = object : NestedScrollConnection {
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            // Only follow a real vertical drag. Ignore programmatic jumps, overscroll and fling tails.
            if (!enabled || source != NestedScrollSource.UserInput || consumed.y == 0f) return Offset.Zero
            val next = (progress - consumed.y / (112f * density)).coerceIn(0f, 1f)
            if (next == progress) return Offset.Zero
            settling?.cancel()
            progress = next
            tracking = true
            lastInput = SystemClock.uptimeMillis()
            // Wheel events and interrupted gestures need a release even without a fling.
            if (idle == null) idle = scope.launch {
                do {
                    val remaining = 180L - (SystemClock.uptimeMillis() - lastInput)
                    if (remaining > 0L) delay(remaining)
                } while (SystemClock.uptimeMillis() - lastInput < 180L)
                idle = null
                settle(chromeDestination(progress, 0f))
            }
            return Offset.Zero
        }

        override suspend fun onPreFling(available: Velocity): Velocity {
            if (tracking) settle(chromeDestination(progress, available.y / density))
            return Velocity.Zero
        }
    }
}

@Composable
fun rememberLiquidChromeState(route: String?, visible: Boolean): LiquidChromeState {
    val density = LocalDensity.current.density
    val enabled = visible && artworkMotion()
    return androidx.compose.runtime.key(route, density, enabled) {
        val scope = rememberCoroutineScope()
        remember { LiquidChromeState(scope, density, enabled) }
    }
}
