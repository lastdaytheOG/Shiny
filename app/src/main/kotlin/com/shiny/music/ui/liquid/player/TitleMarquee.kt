package com.shiny.music.ui.liquid.player

import androidx.compose.foundation.basicMarquee
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp

@Composable
internal fun Modifier.titleMarquee(): Modifier {
    var viewport by remember { mutableIntStateOf(0) }
    var content by remember { mutableIntStateOf(0) }
    return onSizeChanged { viewport = it.width }
        .graphicsLayer {
            compositingStrategy = if (content > size.width) CompositingStrategy.Offscreen else CompositingStrategy.Auto
        }
        .drawWithCache {
            if (size.width <= 0f || content <= size.width) {
                onDrawWithContent { drawContent() }
            } else {
                val edge = (14.dp.toPx() / size.width).coerceAtMost(0.15f)
                val mask = Brush.horizontalGradient(
                    0f to Color.Transparent,
                    edge to Color.Black,
                    1f - edge to Color.Black,
                    1f to Color.Transparent,
                )
                onDrawWithContent {
                    drawContent()
                    drawRect(mask, blendMode = BlendMode.DstIn)
                }
            }
        }
        .basicMarquee(
            iterations = Int.MAX_VALUE,
            initialDelayMillis = 900,
            repeatDelayMillis = 1100,
            velocity = 30.dp,
        )
        .layout { measurable, constraints ->
            val text = measurable.measure(constraints)
            val inset = if (viewport > 0 && text.width > viewport) 14.dp.roundToPx() else 0
            layout(text.width + inset, text.height) { text.placeRelative(inset, 0) }
        }
        .onSizeChanged { content = it.width }
}
