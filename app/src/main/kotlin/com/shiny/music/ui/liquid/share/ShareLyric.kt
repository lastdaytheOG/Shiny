package com.shiny.music.ui.liquid.share

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.widget.Toast
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import com.shiny.music.R
import com.shiny.music.models.MediaMetadata
import com.shiny.music.ui.liquid.NeutralTones
import com.shiny.music.ui.liquid.loadArtworkTones
import com.shiny.music.ui.utils.resize
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val CardWidth = 1080
private const val CardHeight = 1620
private val FadeSteps = listOf(0f to 0f, 0.15f to 0.03f, 0.32f to 0.14f, 0.5f to 0.36f, 0.68f to 0.66f, 0.84f to 0.90f, 1f to 1f)

suspend fun Context.shareLyric(text: String, metadata: MediaMetadata?) {
    try {
        val file = withContext(Dispatchers.IO) {
            val url = metadata?.thumbnailUrl
            val tones = url?.let { loadArtworkTones(this@shareLyric, it) } ?: NeutralTones
            val cover = url?.let {
                val request = ImageRequest.Builder(this@shareLyric).data(it.resize(CardWidth, CardWidth)).allowHardware(false).build()
                imageLoader.execute(request).image?.toBitmap()
            }
            val image = lyricCard(text, metadata, cover, tones.deep)
            val folder = File(cacheDir, "lyric_cards").apply { mkdirs() }
            File(folder, "lyric.png").also { out -> out.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        }
        val uri = FileProvider.getUriForFile(this, "$packageName.FileProvider", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = android.content.ClipData.newRawUri(null, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Toast.makeText(this, "Couldn't make the lyric image", Toast.LENGTH_SHORT).show()
    }
}

private fun Context.lyricCard(text: String, metadata: MediaMetadata?, cover: Bitmap?, deep: Color): Bitmap {
    val image = Bitmap.createBitmap(CardWidth, CardHeight, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(image)
    val ground = lerp(deep, Color.Black, 0.35f)
    canvas.drawColor(ground.toArgb())
    val margin = 84f
    val textWidth = (CardWidth - margin * 2).toInt()
    if (cover != null) {
        val fit = minOf(1f, CardWidth / cover.width.toFloat(), CardWidth / cover.height.toFloat())
        val w = cover.width * fit
        val h = cover.height * fit
        val left = (CardWidth - w) / 2f
        val top = (CardWidth - h) / 2f
        if (w >= CardWidth - 1f) {
            canvas.drawBitmap(cover, null, android.graphics.RectF(left, top, left + w, top + h), Paint(Paint.FILTER_BITMAP_FLAG))
            val fade = Paint().apply {
                shader = LinearGradient(
                    0f, top + h * 0.16f, 0f, top + h,
                    FadeSteps.map { ground.copy(alpha = it.second).toArgb() }.toIntArray(),
                    FadeSteps.map { it.first }.toFloatArray(), Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRect(0f, top + h * 0.16f, CardWidth.toFloat(), CardHeight.toFloat(), fade)
        } else {
            val frame = android.graphics.RectF(margin, margin, margin + w, margin + h)
            canvas.save()
            canvas.clipPath(android.graphics.Path().apply { addRoundRect(frame, 40f, 40f, android.graphics.Path.Direction.CW) })
            canvas.drawBitmap(cover, null, frame, Paint(Paint.FILTER_BITMAP_FLAG))
            canvas.restore()
        }
    }
    val inter = ResourcesCompat.getFont(this, R.font.inter_variable) ?: Typeface.SANS_SERIF
    fun paint(size: Float, alpha: Int, bold: Boolean) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        this.alpha = alpha
        textSize = size
        typeface = inter
        fontVariationSettings = if (bold) "'wght' 700, 'opsz' 32" else "'wght' 500, 'opsz' 20"
        letterSpacing = if (bold) -0.03f else -0.01f
    }
    fun block(value: String, paint: TextPaint, maxLines: Int = Int.MAX_VALUE) =
        StaticLayout.Builder.obtain(value, 0, value.length, paint, textWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setMaxLines(maxLines)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()
    var size = 92f
    var words = block(text, paint(size, 255, true))
    while (words.height > 620 && size > 40f) {
        size -= 6f
        words = block(text, paint(size, 255, true))
    }
    val credit = listOfNotNull(metadata?.title, metadata?.artists?.joinToString { it.name }).filter { it.isNotBlank() }.joinToString(" · ")
    val foot = block(credit, paint(38f, 190, false), 2)
    val footTop = CardHeight - margin - foot.height
    canvas.save()
    canvas.translate(margin, footTop)
    foot.draw(canvas)
    canvas.restore()
    canvas.save()
    canvas.translate(margin, footTop - 56f - words.height)
    words.draw(canvas)
    canvas.restore()
    ResourcesCompat.getDrawable(resources, R.drawable.ic_launcher_nobg, null)?.mutate()?.let { mark ->
        mark.setTint(android.graphics.Color.WHITE)
        mark.alpha = 200
        mark.setBounds((CardWidth - margin - 72).toInt(), margin.toInt(), (CardWidth - margin).toInt(), (margin + 72).toInt())
        mark.draw(canvas)
    }
    return image
}
