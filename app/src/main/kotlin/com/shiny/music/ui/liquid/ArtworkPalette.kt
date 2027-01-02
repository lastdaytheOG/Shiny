package com.shiny.music.ui.liquid

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.shiny.music.ui.liquid.appearance.rememberReducedMotion
import com.shiny.music.ui.liquid.customize.CustomizeLook

/** Dark artwork stages use light ink even when the surrounding app is light. */
@Immutable
internal data class ArtworkPalette(
    val tones: ArtworkTones,
    val title: Color,
    val metadata: Color,
    val rule: Color,
    val fill: Color,
    val action: Color,
)

@Composable
internal fun artworkMotion() = CustomizeLook.animations && !rememberReducedMotion()

// Keep the cover's hue. Roll off highly saturated artwork before it competes with
// the controls, then fold in the theme. Minimal and black surfaces take less colour.
internal fun LiquidColors.artworkHue(source: Color): Color {
    if (!themed) return source
    val peak = maxOf(source.red, source.green, source.blue)
    val span = peak - minOf(source.red, source.green, source.blue)
    val neutral = Color(peak, peak, peak)
    val muted = lerp(source, neutral, if (airy) .77f else ((span - .45f) * .46f).coerceIn(0f, .24f))
    val anchor = scene?.first ?: if (airy) label else accent
    return lerp(muted, anchor, when {
        airy -> .045f
        span < .05f -> .045f
        scene != null -> .16f
        else -> .09f
    })
}

internal fun Color.limitPeak(limit: Float): Color {
    val peak = maxOf(red, green, blue)
    if (peak <= limit) return this
    val factor = limit / peak
    return Color(red * factor, green * factor, blue * factor, alpha)
}

internal fun LiquidColors.artworkPalette(raw: ArtworkTones): ArtworkPalette {
    if (!themed) return ArtworkPalette(
        raw.copy(edge = raw.deep),
        title = Color.White,
        metadata = Color.White.copy(alpha = .8f),
        rule = Color.White.copy(alpha = .16f),
        fill = Color.White.copy(alpha = .16f),
        action = Color.White,
    )
    val quiet = raw.isMonochrome
    val black = isDark && background == Color.Black
    val base = if (isDark) background else Color(0xFF14131A)
    val hue = artworkHue(if (quiet) raw.deep else raw.vivid)
    val reflected = if (quiet) raw.deep else lerp(raw.deep, raw.edge, .19f)
    val deep = lerp(base, reflected, when {
        black -> 0f
        airy -> .12f
        else -> .53f
    })
    // Lower bright covers proportionally so the red, green and blue ratios survive.
    val page = deep.limitPeak(.22f)
    val seam = lerp(page, raw.edge.limitPeak(.38f), when {
        quiet || airy -> .12f
        black -> .24f
        else -> .58f
    }).limitPeak(.26f)
    val amount = when {
        quiet -> .14f
        airy -> .19f
        black -> .32f
        else -> .78f
    }
    val key = lerp(page, hue, amount)
    val echo = if (quiet) key else lerp(key, artworkHue(raw.accent), amount * .47f)
    val pearl = lerp(Color.White, hue, if (quiet) .06f else .18f)
    return ArtworkPalette(
        ArtworkTones(page, key, echo, quiet, seam),
        title = lerp(Color.White, pearl, .34f),
        metadata = pearl.copy(alpha = .82f),
        rule = pearl.copy(alpha = .17f),
        fill = pearl.copy(alpha = .14f),
        action = lerp(Color.White, hue, if (quiet || airy) .10f else .30f),
    )
}

@Composable
internal fun rememberArtworkPalette(raw: ArtworkTones): ArtworkPalette {
    val colors = Liquid.colors
    return remember(colors, raw) { colors.artworkPalette(raw) }
}
