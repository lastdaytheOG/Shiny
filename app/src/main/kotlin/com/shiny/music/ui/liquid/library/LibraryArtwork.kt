package com.shiny.music.ui.liquid.library

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.shiny.music.ui.liquid.Artwork
import com.shiny.music.ui.liquid.Liquid
import com.shiny.music.ui.liquid.PageMargin
import com.shiny.music.ui.liquid.customize.withCoverRounding
import com.shiny.music.ui.utils.resize

@Immutable
internal data class LibraryArtSizes(
    val pinned: Dp,
    val recent: Dp,
    val reveal: Dp,
    val liked: Dp,
    val overlapStep: Dp,
    val wide: Dp,
    val grid: Dp,
    val hero: Dp,
)

// Leave two whole covers and a glimpse of the next one on ordinary phone widths.
// Give space back to the text before shrinking any touch target.
internal fun libraryArtSizes(width: Dp, fontScale: Float): LibraryArtSizes {
    val compact = width < 360.dp || fontScale >= 1.3f
    val narrow = width < 320.dp || fontScale >= 1.65f
    val shelf = ((width - PageMargin * 2 - 28.dp) / 2.12f).coerceIn(124.dp, 174.dp)
    return LibraryArtSizes(
        pinned = shelf + 8.dp,
        recent = shelf,
        reveal = if (narrow) 0.dp else if (compact) 14.dp else 21.dp,
        liked = if (narrow) 56.dp else if (compact) 64.dp else 72.dp,
        overlapStep = if (narrow) 8.dp else if (compact) 15.dp else 22.dp,
        wide = if (compact) 64.dp else 82.dp,
        grid = if (compact) 46.dp else 56.dp,
        hero = if (narrow) 56.dp else if (compact) 72.dp else 84.dp,
    )
}

@Composable
internal fun rememberLibraryArtSizes(): LibraryArtSizes {
    val width = LocalConfiguration.current.screenWidthDp.dp
    val scale = LocalDensity.current.fontScale
    return remember(width, scale) { libraryArtSizes(width, scale) }
}

// Tilted covers are drawn into one picture and reused while scrolling, instead of having their
// corners cut again every frame. The outset leaves room for the tilt without changing the layout.
internal fun Modifier.coverStackLayer(outset: Dp = 8.dp) = layout { measurable, constraints ->
    val extra = outset.roundToPx()
    val stack = measurable.measure(constraints.offset(extra * 2, extra * 2))
    layout(stack.width - extra * 2, stack.height - extra * 2) { stack.place(-extra, -extra) }
}.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.padding(outset)

@Composable
internal fun BoxScope.LibraryShelfEdge(width: Dp) {
    val shape = RoundedCornerShape(width * .115f).withCoverRounding()
    Spacer(Modifier.matchParentSize().border(.65.dp, Liquid.colors.panelSeparator, shape))
}

@Composable
internal fun CategoryArtwork(
    covers: List<String>,
    placeholder: ImageVector,
    round: Boolean,
    reveal: Dp,
    saver: Boolean,
    press: () -> Float,
) {
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    val shape = if (round) CircleShape else RoundedCornerShape(12.dp)
    val urls = remember(covers, saver, reveal) {
        covers.asSequence().filter { it.isNotBlank() }.distinct()
            .take(if (saver || reveal == 0.dp) 1 else 2).map { it.resize(180, 180) }.toList()
    }
    // Shared footprint keeps all four labels aligned, including empty collections.
    val layer = if (urls.size > 1) Modifier.coverStackLayer() else Modifier
    Box(layer.size(54.dp + reveal, 54.dp), contentAlignment = Alignment.CenterStart) {
        if (urls.size > 1) {
            Artwork(
                model = urls[1], shape = shape, scaleCorners = !round, placeholder = placeholder,
                modifier = Modifier.align(Alignment.CenterEnd).size(48.dp).graphicsLayer {
                    rotationZ = if (round) 0f else direction * (4f + 2f * press())
                    translationX = direction * 3.dp.toPx() * press()
                },
            )
        }
        Artwork(
            model = urls.firstOrNull(), shape = shape, scaleCorners = !round, placeholder = placeholder,
            modifier = Modifier.size(54.dp),
        )
    }
}
