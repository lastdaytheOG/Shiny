package com.shiny.music.ui.liquid

import android.content.Context
import android.util.LruCache
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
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
    var tones by remember(url) { mutableStateOf(url?.let(::cachedArtworkTones)) }
    LaunchedEffect(url) {
        if (url == null || tones != null) return@LaunchedEffect
        loadArtworkTones(context, url)?.let { tones = it }
    }
    val target = tones ?: fallback
    val deep by animateColorAsState(target.deep, tween(450), label = "toneDeep")
    val vivid by animateColorAsState(target.vivid, tween(450), label = "toneVivid")
    val accent by animateColorAsState(target.accent, tween(450), label = "toneAccent")
    return ArtworkTones(deep = deep, vivid = vivid, accent = accent, isMonochrome = target.isMonochrome)
}

/** The tones already extracted for [url], if it has been read before. Never touches the image. */
fun cachedArtworkTones(url: String): ArtworkTones? = toneCache.get(url)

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
            tonesFromSwatches(swatches, fallbackRgb)
        }.getOrNull()
    }
    if (extracted != null) toneCache.put(url, extracted)
    return extracted
}

val NeutralTones = ArtworkTones(
    deep = Color(0xFF0E0F13),
    vivid = Color(0xFF3E4250),
    accent = Color(0xFF565B6C),
    isMonochrome = true,
)
