package com.shiny.music.ui.liquid.library

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.shiny.music.ui.liquid.ArtworkTones
import com.shiny.music.ui.liquid.Liquid
import com.shiny.music.ui.liquid.LiquidColors
import com.shiny.music.ui.liquid.appearance.AppearanceColor
import com.shiny.music.ui.liquid.artworkMotion
import com.shiny.music.ui.liquid.artworkPalette
import com.shiny.music.ui.liquid.cachedArtworkTones
import com.shiny.music.ui.liquid.loadArtworkTones
import com.shiny.music.ui.theme.trackPress
import com.shiny.music.ui.utils.resize
import com.shiny.music.viewmodels.LibraryCovers

internal fun LibraryCovers.libraryCover(): String? =
    liked.firstOrNull() ?: songs.firstOrNull() ?: albums.firstOrNull()
        ?: playlists.firstOrNull() ?: artists.firstOrNull()

@Immutable
internal data class LibraryLight(val tint: Color, val heart: Color, val intensity: Float)

internal fun LiquidColors.libraryLight(raw: ArtworkTones?): LibraryLight {
    val palette = raw?.let { artworkPalette(it) }
    val tint = when {
        palette == null || palette.tones.isMonochrome -> accent
        !themed -> palette.tones.vivid
        isDark -> lerp(palette.tones.vivid, palette.action, .29f)
        else -> lerp(palette.tones.vivid, accent, .14f)
    }
    val intensity = when {
        airy -> .045f
        themed && background == Color.Black -> .055f
        scene != null -> .105f
        isDark -> .17f
        else -> .12f
    }
    val surface = tertiaryFill.compositeOver(background)
    val heart = if (AppearanceColor.contrast(accent.toArgb(), surface.toArgb()) >= 3.0) accent
        else lerp(accent, label, .68f)
    return LibraryLight(tint, heart, intensity)
}

internal class LibraryLighting(val tint: State<Color>, val light: LibraryLight)
internal val LocalLibraryLighting = compositionLocalOf<LibraryLighting?> { null }

@Composable
internal fun rememberLibraryLighting(cover: String?, saver: Boolean): LibraryLighting {
    val context = LocalContext.current
    val colors = Liquid.colors
    val url = remember(cover) { cover?.resize(160, 160) }
    var tones by remember { mutableStateOf<ArtworkTones?>(null) }
    LaunchedEffect(url, saver) {
        tones = url?.let {
            cachedArtworkTones(it) ?: if (!saver || it.startsWith("content:") || it.startsWith("file:"))
                loadArtworkTones(context, it) else null
        }
    }
    val light = remember(tones, colors) { colors.libraryLight(tones) }
    val tint = animateColorAsState(light.tint, if (artworkMotion()) tween(420) else snap(), label = "libraryTint")
    return remember(tint, light) { LibraryLighting(tint, light) }
}

// Paint below the list, in a layer of its own: collapsing only changes that layer's alpha.
@Composable
internal fun LibraryHeaderGlow(height: Dp, collapse: () -> Float) {
    val lighting = LocalLibraryLighting.current ?: return
    Spacer(Modifier.fillMaxWidth().height(height + 112.dp).graphicsLayer {
        alpha = 1f - collapse()
        compositingStrategy = CompositingStrategy.ModulateAlpha
    }.drawWithCache {
        val color = lighting.tint.value
        val x = if (layoutDirection == LayoutDirection.Ltr) .17f else .83f
        val brush = Brush.radialGradient(
            0f to color, .52f to color.copy(alpha = .46f), 1f to color.copy(alpha = 0f),
            center = Offset(size.width * x, size.height * .18f), radius = size.height * .82f,
        )
        onDrawBehind { drawRect(brush, alpha = lighting.light.intensity) }
    })
}

@Composable
internal fun Modifier.libraryGlow(): Modifier {
    val lighting = LocalLibraryLighting.current ?: return this
    return drawWithCache {
        val tint = lighting.tint.value
        val reach = size.height / 2f
        val x = 48.dp.toPx().let { if (layoutDirection == LayoutDirection.Rtl) size.width - it else it }
        val center = Offset(x, reach)
        // Ends at the top and bottom of the list, so no edge shows on any ground.
        val brush = Brush.radialGradient(
            0f to tint, .45f to tint.copy(alpha = .42f), .78f to tint.copy(alpha = .08f), 1f to tint.copy(alpha = 0f),
            center = center, radius = reach.coerceAtLeast(1f),
        )
        onDrawBehind {
            scale(1.9f, 1f, center) { drawRect(brush, alpha = lighting.light.intensity) }
        }
    }
}

@Composable
internal fun Modifier.libraryDepth(): Modifier {
    val lighting = LocalLibraryLighting.current ?: return this
    val colors = Liquid.colors
    return drawWithCache {
        val tint = lighting.tint.value
        val rtl = layoutDirection == LayoutDirection.Rtl
        val intensity = lighting.light.intensity
        val start = colors.tertiaryFill
        val end = tint.copy(alpha = intensity * 1.65f)
        val brush = Brush.horizontalGradient(if (rtl) listOf(end, start) else listOf(start, end))
        onDrawBehind { drawRect(brush) }
    }
}

@Composable
internal fun libraryPress(source: InteractionSource): () -> Float {
    if (!artworkMotion()) return { 0f }
    val amount = remember(source) { Animatable(0f) }
    LaunchedEffect(source) {
        source.trackPress { down, cancelled ->
            when {
                cancelled -> amount.animateTo(0f, tween(90))
                down -> amount.animateTo(1f, spring(1f, 1800f))
                else -> {
                    if (amount.value < .52f) amount.animateTo(.72f, tween(44))
                    amount.animateTo(0f, spring(.76f, 530f))
                }
            }
        }
    }
    return remember(amount) { { amount.value.coerceIn(-.08f, 1f) } }
}

internal fun Modifier.libraryScale(press: () -> Float, amount: Float) = graphicsLayer {
    scaleX = 1f - amount * press()
    scaleY = scaleX
}
