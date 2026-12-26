package com.shiny.music.ui.liquid.recap

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import android.widget.Toast
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import com.shiny.music.R
import com.shiny.music.stats.RecapChapter
import com.shiny.music.stats.RecapReport
import com.shiny.music.ui.liquid.ArtworkTones
import com.shiny.music.ui.liquid.NeutralTones
import com.shiny.music.ui.liquid.loadArtworkTones
import com.shiny.music.ui.utils.resize
import java.io.File
import java.time.DayOfWeek
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

internal enum class PosterLook { Days, Songs }

private const val PosterWidth = 1080
private const val PosterHeight = 1920
private const val Margin = 84f
private val Fade = listOf(0f to 0f, 0.15f to 0.03f, 0.32f to 0.14f, 0.5f to 0.36f, 0.68f to 0.66f, 0.84f to 0.90f, 1f to 1f)

internal fun recapGround(tones: ArtworkTones): Color {
    var ground = lerp(tones.deep, tones.vivid, 0.55f)
    var guard = 0
    while (ground.luminance() > 0.1f && guard++ < 12) ground = lerp(ground, Color.Black, 0.12f)
    return ground
}

internal fun posterLooks(report: RecapReport): List<PosterLook> =
    PosterLook.entries.filter { it != PosterLook.Days || RecapChapter.Days in report.chapters }

internal suspend fun Context.recapPoster(report: RecapReport, look: PosterLook, voice: RecapVoice, firstDay: DayOfWeek): Bitmap =
    withContext(Dispatchers.IO) {
        val lead = report.topSongs.first().song
        val tones = lead.thumbnailUrl?.let { loadArtworkTones(this@recapPoster, it) } ?: NeutralTones
        Poster(this@recapPoster, recapGround(tones)).run {
            when (look) {
                PosterLook.Days -> drawDays(report, voice, firstDay)
                PosterLook.Songs -> drawSongs(report, voice)
            }
            image
        }
    }

internal suspend fun Context.sharePoster(image: Bitmap) {
    try {
        val file = withContext(Dispatchers.IO) {
            val folder = File(cacheDir, "recap_cards").apply { mkdirs() }
            File(folder, "recap.png").also { out -> out.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        }
        val uri = FileProvider.getUriForFile(this, "$packageName.FileProvider", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri(null, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Toast.makeText(this, R.string.recap_share_failed, Toast.LENGTH_SHORT).show()
    }
}

private class Poster(private val context: Context, private val ground: Color) {
    val image: Bitmap = Bitmap.createBitmap(PosterWidth, PosterHeight, Bitmap.Config.ARGB_8888)
    private val canvas = Canvas(image).apply { drawColor(ground.toArgb()) }
    private val inter = ResourcesCompat.getFont(context, R.font.inter_variable) ?: Typeface.SANS_SERIF
    private val textWidth = PosterWidth - Margin * 2

    private suspend fun cover(url: String, px: Int): Bitmap? = listOf(url.resize(px, px), url).distinct().firstNotNullOfOrNull { source ->
        val request = ImageRequest.Builder(context).data(source).size(px, px).allowHardware(false).build()
        context.imageLoader.execute(request).image?.toBitmap()
    }

    private suspend fun covers(urls: List<String>, px: Int): Map<String, Bitmap> = coroutineScope {
        urls.distinct().map { url -> async { cover(url, px)?.let { url to it } } }.awaitAll().filterNotNull().toMap()
    }

    private fun paint(size: Float, bold: Boolean, alpha: Int = 255) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        this.alpha = alpha
        textSize = size
        typeface = inter
        fontVariationSettings = if (bold) "'wght' 750, 'opsz' 32" else "'wght' 500, 'opsz' 20"
        letterSpacing = if (bold) -0.03f else -0.01f
    }

    private fun text(value: String, x: Float, baseline: Float, width: Float, paint: TextPaint, shrinkTo: Float = paint.textSize) {
        while (paint.measureText(value) > width && paint.textSize > shrinkTo) paint.textSize -= 4f
        canvas.drawText(TextUtils.ellipsize(value, paint, width, TextUtils.TruncateAt.END).toString(), x, baseline, paint)
    }

    private fun picture(bitmap: Bitmap, box: RectF, corner: Float) {
        val scale = maxOf(box.width() / bitmap.width, box.height() / bitmap.height)
        val shader = BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            setLocalMatrix(Matrix().apply {
                setScale(scale, scale)
                postTranslate(box.centerX() - bitmap.width * scale / 2f, box.centerY() - bitmap.height * scale / 2f)
            })
        }
        canvas.drawRoundRect(box, corner, corner, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { this.shader = shader })
    }

    private fun box(cx: Float, cy: Float, size: Float) = RectF(cx - size / 2f, cy - size / 2f, cx + size / 2f, cy + size / 2f)

    private fun mark(top: Int = 92) {
        ResourcesCompat.getDrawable(context.resources, R.drawable.ic_launcher_nobg, null)?.mutate()?.let {
            it.setTint(android.graphics.Color.WHITE)
            it.alpha = 220
            it.setBounds((PosterWidth - Margin - 80).toInt(), top, (PosterWidth - Margin).toInt(), top + 80)
            it.draw(canvas)
        }
    }

    suspend fun drawDays(report: RecapReport, voice: RecapVoice, firstDay: DayOfWeek) {
        text(voice.name(report.period), Margin, 162f, textWidth - 120f, paint(88f, true), 52f)
        mark()
        val scene = RecapStage.scene(RecapChapter.Days, report, Frame(Margin, 270f, textWidth, 1010f), firstDay)
        val pictures = covers(scene.slots.map { it.url }, scene.slots.maxOfOrNull { it.place.size }?.toInt() ?: 1)
        val empty = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE; alpha = 20 }
        val filled = scene.slots.associateBy { it.tag }
        scene.spots.forEach { spot ->
            val area = box(spot.x, spot.y, spot.size)
            val bitmap = filled[spot.tag]?.let { pictures[it.url] }
            if (bitmap != null) picture(bitmap, area, spot.size * 0.1f) else canvas.drawRoundRect(area, spot.size * 0.1f, spot.size * 0.1f, empty)
        }
        text(voice.minuteCount(report.minutes), Margin, 1440f, textWidth, paint(116f, true), 64f)
        text(voice.totals(report), Margin, 1508f, textWidth, paint(42f, false, 190))
        val half = (textWidth - 40f) / 2f
        fact(context.getString(R.string.recap_top_artist), report.topArtists.firstOrNull()?.name, Margin, half)
        fact(context.getString(R.string.recap_top_song), report.topSongs.first().song.title, Margin + half + 40f, half)
    }

    private fun fact(label: String, value: String?, x: Float, width: Float) {
        if (value.isNullOrBlank()) return
        text(label, x, 1680f, width, paint(36f, false, 170))
        text(value, x, 1742f, width, paint(50f, true), 40f)
    }

    suspend fun drawSongs(report: RecapReport, voice: RecapVoice) {
        val lead = report.topSongs.first().song.thumbnailUrl?.takeIf(String::isNotBlank)
        lead?.let { cover(it, PosterWidth) }?.let { bitmap ->
            picture(bitmap, RectF(0f, 0f, PosterWidth.toFloat(), PosterWidth.toFloat()), 0f)
            val from = PosterWidth * 0.3f
            val shade = Paint().apply {
                shader = LinearGradient(
                    0f, from, 0f, PosterWidth.toFloat(),
                    Fade.map { ground.copy(alpha = it.second).toArgb() }.toIntArray(),
                    Fade.map { it.first }.toFloatArray(), Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRect(0f, from, PosterWidth.toFloat(), PosterWidth + 2f, shade)
        }
        val songs = report.topSongs.take(5)
        val row = 150f
        val top = PosterHeight - 100f - row * songs.size
        text(voice.name(report.period), Margin, top - 126f, textWidth - 120f, paint(104f, true), 56f)
        text(voice.minuteCount(report.minutes), Margin, top - 56f, textWidth, paint(44f, false, 200))
        val thumbs = covers(songs.mapNotNull { it.song.thumbnailUrl?.takeIf(String::isNotBlank) }, 240)
        songs.forEachIndexed { i, entry ->
            val y = top + row * i + row / 2f
            entry.song.thumbnailUrl?.let(thumbs::get)?.let { picture(it, box(Margin + 58f, y, 116f), 14f) }
            val x = Margin + 150f
            text(entry.song.title, x, y - 4f, PosterWidth - Margin - x, paint(46f, true))
            text(entry.song.artists.joinToString { it.name }, x, y + 46f, PosterWidth - Margin - x, paint(36f, false, 180))
        }
        mark((top - 200f).toInt())
    }
}
