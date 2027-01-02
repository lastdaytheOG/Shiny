package com.shiny.music.ui.liquid

import android.content.Context
import android.util.LruCache
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.snap
import com.shiny.music.ui.utils.resize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.palette.graphics.Palette
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import com.shiny.music.ui.liquid.appearance.AppearanceColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The colours a page takes from a piece of artwork. */
data class ArtworkTones(
    /** A deep velvet colour white type reads on — card panels, page grounds. */
    val deep: Color,
    /** The most characterful jewel colour in the image, for accents and glows. */
    val vivid: Color,
    /** A distinct secondary highlight colour for multi-point ambient lighting. */
    val accent: Color = vivid,
    /** True when the image is predominantly greyscale/monochrome. */
    val isMonochrome: Boolean = false,
    /** Mean colour just above the bottom edge, excluding transparent pixels and borders. */
    val edge: Color = deep,
)

private val toneCache = LruCache<String, ArtworkTones>(160)

/**
 * The artwork's colours, extracted once per URL from a tiny decode and cached. Returns
 * [fallback] until the image has been read, then animates to the real tones, so a page
 * never waits on its palette to draw.
 */
@Composable
fun rememberArtworkTones(url: String?, fallback: ArtworkTones): ArtworkTones {
    val context = LocalContext.current
    // Keep the previous palette during a cache miss. Clear it if loading fails.
    var loaded by remember { mutableStateOf<ArtworkTones?>(null) }
    val hit = remember(url) { url?.let(::cachedArtworkTones) }
    LaunchedEffect(url) {
        loaded = hit ?: url?.let { loadArtworkTones(context, it) }
    }
    val target = if (url == null) fallback else hit ?: loaded ?: fallback
    val transition = if (artworkMotion()) tween<Color>(420) else snap<Color>()
    val deep by animateColorAsState(target.deep, transition, label = "toneDeep")
    val vivid by animateColorAsState(target.vivid, transition, label = "toneVivid")
    val accent by animateColorAsState(target.accent, transition, label = "toneAccent")
    val edge by animateColorAsState(target.edge, transition, label = "toneEdge")
    return ArtworkTones(deep, vivid, accent, target.isMonochrome, edge)
}

/** The tones already extracted for [url], if it has been read before. Never touches the image. */
fun cachedArtworkTones(url: String): ArtworkTones? = toneCache.get(url.resize(160, 160))

// Small and large decodes can yield different dominant swatches. Keep the first
// complete sample for the lifetime of the entry, including concurrent loads.
internal fun cacheArtworkTones(url: String, tones: ArtworkTones): ArtworkTones {
    val key = url.resize(160, 160)
    return synchronized(toneCache) {
        toneCache.get(key) ?: tones.also { toneCache.put(key, it) }
    }
}

internal fun ArtworkTones.withCoverEdge(bitmap: android.graphics.Bitmap): ArtworkTones {
    val w = bitmap.width
    val h = bitmap.height
    // Ignore a decoder that did not honour the small image request.
    if (w > 512 || h > 512 || bitmap.config == android.graphics.Bitmap.Config.HARDWARE) return this
    val start = h * 4 / 5
    val rows = (h * 19 / 20 - start).coerceAtLeast(1)
    val strip = IntArray(w * rows)
    bitmap.getPixels(strip, 0, w, 0, start, w, rows)
    return copy(edge = edgeColour(strip, deep))
}

internal fun edgeColour(pixels: IntArray, fallback: Color): Color {
    var red = 0
    var green = 0
    var blue = 0
    var total = 0
    for (pixel in pixels) {
        val alpha = pixel ushr 24
        if (alpha < 128) continue
        val r = pixel ushr 16 and 255
        val g = pixel ushr 8 and 255
        val b = pixel and 255
        // Reduce the influence of lettering, borders and narrow black bars.
        val weight = if (maxOf(r, g, b) < 18 || minOf(r, g, b) > 235) 1 else 4
        red += r * weight
        green += g * weight
        blue += b * weight
        total += weight
    }
    return if (total == 0) fallback else Color(red / total, green / total, blue / total)
}

internal fun tonesFromSwatches(swatches: List<Pair<Int, Int>>, fallbackArgb: Int): ArtworkTones {
    val tones = AppearanceColor.stageTonesOf(swatches, fallbackArgb)
    return ArtworkTones(
        deep = Color(tones.deepBase),
        vivid = Color(tones.primaryOrb),
        accent = Color(tones.accentOrb),
        isMonochrome = tones.monochrome,
    )
}

/**
 * Reads the tones of [url] from a tiny decode, off the main thread, and remembers them. Null
 * when the image cannot be read or has no colour worth taking.
 */
suspend fun loadArtworkTones(context: Context, url: String): ArtworkTones? {
    cachedArtworkTones(url)?.let { return it }
    val extracted = withContext(Dispatchers.IO) {
        runCatching {
            val request = ImageRequest.Builder(context)
                .data(url)
                .size(112, 112)
                .allowHardware(false)
                .build()
            val bitmap = context.imageLoader.execute(request).image?.toBitmap() ?: return@runCatching null
            val palette = Palette.from(bitmap).maximumColorCount(12).generate()
            val swatches = palette.swatches.map { it.rgb to it.population }
            if (swatches.isEmpty()) return@runCatching null
            val fallbackRgb = palette.dominantSwatch?.rgb ?: swatches.first().first
            tonesFromSwatches(swatches, fallbackRgb).withCoverEdge(bitmap)
        }.getOrNull()
    }
    return extracted?.let { cacheArtworkTones(url, it) } ?: cachedArtworkTones(url)
}

val NeutralTones = ArtworkTones(
    deep = Color(0xFF0E0F13),
    vivid = Color(0xFF3E4250),
    accent = Color(0xFF565B6C),
    isMonochrome = true,
)
