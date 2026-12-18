package com.shiny.music.ui.liquid.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import com.shiny.music.ui.liquid.Liquid
import androidx.compose.ui.platform.LocalDensity
import com.shiny.music.LocalPlayerConnection
import com.shiny.music.ui.liquid.Artwork
import com.shiny.music.ui.liquid.appearance.rememberReducedMotion
import com.shiny.music.ui.player.LocalPlayerExpansion
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

internal class SearchFlight {
    enum class Target { Player, Album, Field }
    class Request(val id: String, val model: Any, val from: Rect, val target: Target)
    var album by mutableStateOf<Rect?>(null)
    var field by mutableStateOf<Rect?>(null)
    var request by mutableStateOf<Request?>(null)
    fun start(id: String?, model: Any?, from: Rect?, target: Target = Target.Player) {
        album = null
        if (id != null && model != null && from != null && !from.isEmpty) request = Request(id, model, from, target)
    }
}

internal val LocalSearchFlight = staticCompositionLocalOf<SearchFlight?> { null }

@Composable
internal fun SearchFlightOverlay() {
    val state = LocalSearchFlight.current ?: return
    val request = state.request ?: return
    val player = LocalPlayerConnection.current ?: return
    val expansion = LocalPlayerExpansion.current ?: return
    val reduced = rememberReducedMotion()
    val field = request.target == SearchFlight.Target.Field
    val destination = {
        when (request.target) {
            SearchFlight.Target.Player -> expansion.miniBounds
            SearchFlight.Target.Album -> state.album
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
internal fun Modifier.albumFlightTarget(): Modifier {
    val flight = LocalSearchFlight.current ?: return this
    if (flight.request?.target != SearchFlight.Target.Album) return this
    return onGloballyPositioned { flight.album = it.boundsInWindow() }
}
