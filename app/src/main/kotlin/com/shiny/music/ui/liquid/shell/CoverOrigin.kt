package com.shiny.music.ui.liquid.shell

import android.os.SystemClock
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection

internal class TappedCover(val model: Any, val bounds: Rect, val shape: Shape, val at: Long)

internal class TappedCovers(private val now: () -> Long = SystemClock::uptimeMillis) {
    private var last: TappedCover? = null

    fun put(model: Any?, bounds: Rect?, shape: Shape) {
        last = if (model == null || bounds == null || bounds.isEmpty) null else TappedCover(model, bounds, shape, now())
    }

    fun take(): TappedCover? {
        val cover = last
        last = null
        return cover?.takeIf { now() - it.at <= FRESH_MS }
    }

    companion object {
        const val FRESH_MS = 250L
        val shared = TappedCovers()
    }
}

internal class CoverOrigin {
    internal var node: CoverOriginNode? = null

    fun mark(model: Any?, shape: Shape) = TappedCovers.shared.put(model, bounds(), shape)

    private fun bounds(): Rect? {
        val coordinates = node?.takeIf { it.isAttached }?.requireLayoutCoordinates()?.takeIf { it.isAttached } ?: return null
        val end = Offset(coordinates.size.width.toFloat(), coordinates.size.height.toFloat())
        return Rect(coordinates.localToWindow(Offset.Zero), coordinates.localToWindow(end))
    }
}

internal fun Modifier.coverOrigin(origin: CoverOrigin): Modifier = this then CoverOriginElement(origin)

private data class CoverOriginElement(val origin: CoverOrigin) : ModifierNodeElement<CoverOriginNode>() {
    override fun create() = CoverOriginNode(origin)

    override fun update(node: CoverOriginNode) {
        if (node.origin === origin) return
        if (node.origin.node === node) node.origin.node = null
        node.origin = origin
        origin.node = node
    }
}

internal class CoverOriginNode(var origin: CoverOrigin) : Modifier.Node() {
    override fun onAttach() {
        origin.node = this
    }

    override fun onDetach() {
        if (origin.node === this) origin.node = null
    }
}

internal fun opensCoverPage(route: String?): Boolean =
    route != null && CoverPages.any { route.startsWith(it) }

private val CoverPages = listOf("album/", "online_playlist/", "local_playlist/")

internal fun coverFlightFrame(from: Rect, to: Rect, host: Rect, t: Float): Rect {
    val resting = to.translate(host.center.x - to.center.x, 0f)
    return lerp(from, lerp(resting, to, t), t)
}

internal fun Shape.cornerPx(size: Size, density: Density): Float =
    when (val outline = createOutline(size, LayoutDirection.Ltr, density)) {
        is Outline.Rounded -> outline.roundRect.topLeftCornerRadius.x
        else -> 0f
    }
