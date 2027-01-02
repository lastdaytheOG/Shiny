package com.shiny.music.ui.liquid.home

import android.graphics.Bitmap
import android.graphics.PointF
import android.media.FaceDetector
import android.util.LruCache
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.palette.graphics.Palette
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import com.shiny.music.ui.liquid.tonesFromSwatches
import com.shiny.music.ui.liquid.withCoverEdge
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

internal data class HeroFrame(
    val tone: HeroTone = NeutralHeroTone,
    val focusX: Float = .5f,
    val focusY: Float = .5f,
    val brightness: Float = 1f,
    val busy: Boolean = false,
    val closeUp: Boolean = false,
    val aspect: Float = 1f,
    val haze: ImageBitmap? = null,
) {
    fun protect(viewAspect: Float): Boolean {
        val visible = minOf(viewAspect / aspect, aspect / viewAspect)
        return visible < .48f || (busy || closeUp) && visible < .69f
    }
}

internal fun cropBias(focus: Float, visible: Float): Float {
    if (visible >= .999f) return 0f
    return ((focus - .5f) * 2 / (1 - visible)).coerceIn(-1f, 1f)
}

// Retain just a palette, focus and tiny soft backdrop. Never retain full covers.
private val frames = LruCache<String, HeroFrame>(48)

@Composable
internal fun rememberHeroFrame(url: String?, enabled: Boolean): HeroFrame {
    val context = LocalContext.current.applicationContext
    var frame by remember(url) { mutableStateOf(url?.let(frames::get)) }
    LaunchedEffect(url, enabled) {
        if (!enabled || url == null || frame != null) return@LaunchedEffect
        frame = withContext(Dispatchers.IO) {
            frames.get(url) ?: try {
                val request = ImageRequest.Builder(context).data(url)
                    .size(160, 160).allowHardware(false).build()
                val image = context.imageLoader.execute(request).image ?: return@withContext null
                val bitmap = image.toBitmap()
                withContext(Dispatchers.Default) { analyseCover(bitmap, url) }.also { frames.put(url, it) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        }
    }
    return frame ?: HeroFrame()
}

private fun analyseCover(bitmap: Bitmap, url: String): HeroFrame {
    val colors = com.shiny.music.ui.liquid.cachedArtworkTones(url) ?: run {
        val palette = Palette.from(bitmap).maximumColorCount(12).generate()
        val sampled = tonesFromSwatches(palette.swatches.map { it.rgb to it.population },
            palette.dominantSwatch?.rgb ?: 0xff242427.toInt()).withCoverEdge(bitmap)
        com.shiny.music.ui.liquid.cacheArtworkTones(url, sampled)
    }
    val sample = Bitmap.createScaledBitmap(bitmap, 64, 64, true)
    val pixels = IntArray(4096)
    sample.getPixels(pixels, 0, 64, 0, 0, 64, 64)
    val grey = pixels.map { ((it shr 16 and 255) * 54 + (it shr 8 and 255) * 183 + (it and 255) * 19) shr 8 }
    var mass = 0f
    var xSum = 0f
    var ySum = 0f
    var edges = 0
    for (y in 1..62) for (x in 1..62) {
        val i = y * 64 + x
        val energy = abs(grey[i+1] - grey[i-1]) + abs(grey[i+64] - grey[i-64])
        if (energy > 110) edges++
        val weight = energy.coerceAtMost(150).toFloat() + 2f
        mass += weight
        xSum += x * weight
        ySum += y * weight
    }
    var x = xSum / mass / 63f
    var y = ySum / mass / 63f
    var close = false
    // Android's local detector requires even width and RGB_565. Edge energy is
    // also useful for illustrations and profiles where no eyes are detected.
    if (bitmap.width >= 48 && bitmap.height >= 48) {
        val w = bitmap.width and -2
        val rgb = Bitmap.createScaledBitmap(bitmap, w, bitmap.height, true)
            .copy(Bitmap.Config.RGB_565, false)
        runCatching {
            val faces = arrayOfNulls<FaceDetector.Face>(3)
            FaceDetector(w, rgb.height, faces.size).findFaces(rgb, faces)
            val found = faces.filterNotNull().filter { it.confidence() >= .45f }
            found.maxByOrNull { it.eyesDistance() }?.let { face ->
                val point = PointF()
                face.getMidPoint(point)
                x = point.x / w
                y = (point.y + face.eyesDistance() * .55f) / rgb.height
                close = found.size > 1 || face.eyesDistance() > w * .19f
            }
        }
    }
    val lower = grey.drop(64 * 30).sorted()
    return HeroFrame(heroTone(androidx.compose.ui.graphics.lerp(colors.deep, colors.edge, .28f), colors.vivid).copy(cover = colors), x, y,
        lower[lower.size * 9 / 10] / 255f, edges > 480, close,
        bitmap.width.toFloat() / bitmap.height,
        Bitmap.createScaledBitmap(bitmap, 9, 9, true).asImageBitmap())
}
