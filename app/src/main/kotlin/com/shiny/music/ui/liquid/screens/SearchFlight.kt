package com.shiny.music.ui.liquid.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.util.lerp
import androidx.navigation.NavController
import com.shiny.music.ui.liquid.Liquid
import androidx.compose.ui.platform.LocalDensity
import com.shiny.music.LocalPlayerConnection
import com.shiny.music.ui.liquid.Artwork
import com.shiny.music.ui.liquid.appearance.rememberReducedMotion
import com.shiny.music.ui.liquid.customize.CustomizeLook
import com.shiny.music.ui.liquid.shell.LiquidNav
import com.shiny.music.ui.liquid.shell.TappedCovers
import com.shiny.music.ui.liquid.shell.cornerPx
import com.shiny.music.ui.liquid.shell.coverFlightFrame
import com.shiny.music.ui.liquid.shell.opensCoverPage
import com.shiny.music.ui.player.LocalPlayerExpansion
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

internal class SearchFlight {
    enum class Target { Player, Album, Field }
    class Request(val id: String, val model: Any, val from: Rect, val target: Target, val shape: Shape, val reverse: Boolean = false)
    class Landing(val bounds: Rect, val shape: Shape, val exact: Boolean)
    var enabled = true
    var atStart: (() -> Boolean)? = null
    var origin: Request? = null
    var resting: Landing? = null
    var album by mutableStateOf<Landing?>(null)
    var field by mutableStateOf<Rect?>(null)
    var request by mutableStateOf<Request?>(null)
    fun start(id: String?, model: Any?, from: Rect?, target: Target = Target.Player, shape: Shape = RowCorners) {
        album = null
        if (enabled && id != null && model != null && from != null && !from.isEmpty) request = Request(id, model, from, target, shape)
    }
    fun cancelAlbum() {
        if (request?.target == Target.Album) request = null
    }
}

private val RowCorners = RoundedCornerShape(8.dp)

internal val LocalSearchFlight = staticCompositionLocalOf<SearchFlight?> { null }

@Composable
internal fun SearchFlightOverlay() {
    val state = LocalSearchFlight.current ?: return
    val request = state.request ?: return
    val expansion = LocalPlayerExpansion.current
    val reduced = rememberReducedMotion()
    if (request.target == SearchFlight.Target.Album) {
        key(request) { AlbumFlight(state, request) { expansion == null || expansion.progress < 0.02f } }
        return
    }
    if (expansion == null) return
    val player = LocalPlayerConnection.current ?: return
    val field = request.target == SearchFlight.Target.Field
    val destination = {
        when (request.target) {
            SearchFlight.Target.Player -> expansion.miniBounds
            SearchFlight.Target.Album -> null
            SearchFlight.Target.Field -> state.field
        }
    }
    val progress = remember(request) { Animatable(0f) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    LaunchedEffect(request) {
        try {
            if (reduced) return@LaunchedEffect
            withTimeoutOrNull(1100) {
                if (request.target == SearchFlight.Target.Player) player.mediaMetadata.first { it?.id == request.id }
                androidx.compose.runtime.snapshotFlow { destination() }.first { it != null && !it.isEmpty }
                progress.animateTo(1f, tween(if (field) 290 else 340))
            }
        } finally {
            if (state.request === request) state.request = null
        }
    }
    val start = request.from
    val side = with(LocalDensity.current) { start.width.toDp() }
    Box(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInWindow() }) {
        val moving = Modifier.size(side).graphicsLayer {
            val dest = destination()
            val t = progress.value
            alpha = 0f
            if (dest != null && t > 0f && expansion.progress < 0.02f) {
                alpha = ((1f - t) * 5f).coerceIn(0f, 1f)
                transformOrigin = TransformOrigin(0f, 0f)
                translationX = start.left + (dest.left - start.left) * t - origin.x
                translationY = start.top + (dest.top - start.top) * t - origin.y - 20f * density * 4f * t * (1f - t)
                scaleX = 1f + (dest.width / start.width - 1f) * t
                scaleY = 1f + (dest.height / start.height - 1f) * t
            }
        }
        if (field) {
            Box(moving.background(Liquid.colors.secondaryGroupedBackground, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Search, null, Modifier.size(22.dp).graphicsLayer {
                    val dest = destination()
                    if (dest != null) scaleX = 1f / (1f + (dest.width / start.width - 1f) * progress.value)
                }, tint = Liquid.colors.label)
            }
        } else Artwork(request.model, moving, hairline = false, placeholderContent = {})
    }
}

@Composable
private fun AlbumFlight(state: SearchFlight, request: SearchFlight.Request, shown: () -> Boolean) {
    val progress = remember { Animatable(0f) }
    var host by remember { mutableStateOf(Rect.Zero) }
    LaunchedEffect(Unit) {
        try {
            withTimeoutOrNull(320) { snapshotFlow { state.album }.first { it != null } } ?: return@LaunchedEffect
            progress.animateTo(1f, LiquidNav.pushSpec())
        } finally {
            if (state.request === request) state.request = null
        }
    }
    val from = request.from
    val density = LocalDensity.current
    val fromCorner = remember { request.shape.cornerPx(from.size, density) }
    Box(Modifier.fillMaxSize().onGloballyPositioned { host = Rect(it.positionInWindow(), it.size.toSize()) }) {
        Artwork(
            model = request.model,
            fallbackModel = request.model,
            shape = RectangleShape,
            scaleCorners = false,
            hairline = false,
            placeholderContent = {},
            modifier = Modifier
                .size(with(density) { from.width.toDp() }, with(density) { from.height.toDp() })
                .graphicsLayer {
                    val landing = state.album
                    alpha = 0f
                    if (landing == null || !shown()) return@graphicsLayer
                    val t = if (request.reverse) 1f - progress.value else progress.value
                    val frame = coverFlightFrame(from, landing.bounds, host, t)
                    alpha = when {
                        request.reverse -> (t * 8f).coerceIn(0f, 1f)
                        landing.exact -> 1f
                        else -> ((1f - t) * 5f).coerceIn(0f, 1f)
                    }
                    transformOrigin = TransformOrigin(0f, 0f)
                    translationX = frame.left - host.left
                    translationY = frame.top - host.top
                    scaleX = frame.width / from.width
                    scaleY = frame.height / from.height
                    val corner = lerp(fromCorner, landing.shape.cornerPx(landing.bounds.size, this), t)
                    shape = RoundedCornerShape((corner / scaleX).coerceAtLeast(0f))
                    clip = true
                },
        )
    }
}

@Composable
internal fun Modifier.albumFlightTarget(shape: Shape, exact: Boolean): Modifier {
    val flight = LocalSearchFlight.current ?: return this
    val arriving = remember { flight.request?.takeIf { it.target == SearchFlight.Target.Album && !it.reverse } }
        ?: return this
    val active = flight.request
    val tracked = flight.origin === arriving
    if (!tracked && active !== arriving && active?.reverse != true) return this
    val report = onGloballyPositioned {
        if (it.size.width > 0 && it.size.height > 0) {
            val landing = SearchFlight.Landing(Rect(it.positionInWindow(), it.size.toSize()), shape, exact)
            if (flight.request === arriving) flight.album = landing
            if (flight.origin === arriving) flight.resting = landing
        }
    }
    return if ((exact && active === arriving) || active?.reverse == true) report.graphicsLayer { alpha = 0f } else report
}

@Composable
internal fun CoverFlights(navController: NavController) {
    val flight = LocalSearchFlight.current ?: return
    val moving = !rememberReducedMotion() && CustomizeLook.animations
    SideEffect { flight.enabled = moving }
    DisposableEffect(navController, flight) {
        var parent: androidx.navigation.NavBackStackEntry? = null
        val listener = NavController.OnDestinationChangedListener { controller, destination, _ ->
            val cover = TappedCovers.shared.take()
            val source = flight.origin
            val target = flight.resting
            val returning = parent != null && parent === controller.currentBackStackEntry
            parent = null
            flight.origin = null
            flight.resting = null
            flight.cancelAlbum()
            if (flight.enabled && returning && source != null && target != null &&
                flight.atStart?.invoke() == true && cover == null) {
                flight.album = target
                flight.request = SearchFlight.Request(source.id, source.model, source.from,
                    SearchFlight.Target.Album, source.shape, reverse = true)
            } else if (opensCoverPage(destination.route) && cover != null && flight.enabled) {
                flight.start(destination.route, cover.model, cover.bounds, SearchFlight.Target.Album, cover.shape)
                if (destination.route?.contains("playlist/") == true) {
                    parent = controller.previousBackStackEntry
                    flight.origin = flight.request
                }
            }
        }
        navController.addOnDestinationChangedListener(listener)
        onDispose { navController.removeOnDestinationChangedListener(listener) }
    }
}
