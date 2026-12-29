package com.shiny.music.widget

import com.shiny.music.ui.utils.resize
import com.shiny.music.ui.liquid.loadArtworkTones
import coil3.toBitmap
import coil3.request.allowHardware
import coil3.request.ImageRequest
import coil3.imageLoader
import androidx.core.graphics.createBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Color
import android.view.View
import android.graphics.Shader
import android.graphics.Paint
import android.graphics.Canvas
import android.graphics.BitmapShader
import android.graphics.Bitmap
import android.content.res.ColorStateList
import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.shiny.music.MainActivity
import com.shiny.music.R
import com.shiny.music.db.MusicDatabase
import com.shiny.music.lyrics.LyricsUtils
import com.shiny.music.ui.liquid.player.LyricsFxPrefs
import com.shiny.music.utils.dataStore
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class LyricsWidgetReceiver : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        manager.updateAppWidget(ids, lyricsViews(context, LyricsTicker.shown, LyricsTicker.cover))
    }
}

internal class WidgetCover(val image: Bitmap?, val ground: Int?)

internal data class TickerLine(val line: String, val next: String)

internal fun tickerIndex(times: LongArray, position: Long, lead: Long = 250L): Int {
    val at = times.binarySearch(position + lead)
    return if (at >= 0) at else -at - 2
}

internal class TickerLyrics(private val lines: List<String>, private val times: LongArray, private val offset: Long) {
    val isEmpty get() = lines.isEmpty()

    fun lineAt(position: Long): TickerLine? {
        val at = tickerIndex(times, position + offset)
        return if (at < 0) null else TickerLine(lines[at], lines.getOrNull(at + 1).orEmpty())
    }

    fun opening(title: String) = TickerLine(title, lines.firstOrNull().orEmpty())

    fun waitAfter(position: Long): Long? {
        val next = times.getOrNull(tickerIndex(times, position + offset) + 1) ?: return null
        return (next - 250L - position - offset).coerceAtLeast(30L)
    }

    companion object {
        val None = TickerLyrics(emptyList(), LongArray(0), 0L)
    }
}

private fun openApp(context: Context) = PendingIntent.getActivity(
    context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
)

private fun lyricsViews(context: Context, shown: TickerLine?, cover: WidgetCover?) = RemoteViews(context.packageName, R.layout.widget_lyrics).apply {
    setTextViewText(R.id.widget_lyrics_line, shown?.line ?: "Play a song with lyrics")
    val next = shown?.next.orEmpty()
    setTextViewText(R.id.widget_lyrics_next, next)
    setViewVisibility(R.id.widget_lyrics_next, if (next.isBlank()) View.GONE else View.VISIBLE)
    setViewVisibility(R.id.widget_lyrics_cover, if (cover?.image == null) View.GONE else View.VISIBLE)
    cover?.image?.let { setImageViewBitmap(R.id.widget_lyrics_cover, it) }
    if (Build.VERSION.SDK_INT >= 31) {
        setColorStateList(R.id.widget_lyrics_root, "setBackgroundTintList", cover?.ground?.let(ColorStateList::valueOf))
    }
    setOnClickPendingIntent(R.id.widget_lyrics_root, openApp(context))
}

class LyricsTicker(private val context: Context, private val database: MusicDatabase) {
    @OptIn(ExperimentalCoroutinesApi::class)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1))
    private var job: Job? = null
    private var songId: String? = null
    private var lyrics = TickerLyrics.None
    private var anchorPosition = 0L
    private var anchorAt = 0L
    private var running = false
    private var active = false
    private var lockScreen = false
    private var widgets = IntArray(0)
    private var dressedFor: String? = null
    private var notified = false
    private var posted: TickerLine? = null
    private var postedAt = 0L
    private val power = context.getSystemService(PowerManager::class.java)

    fun update(id: String?, title: String, artist: String, artwork: String?, position: Long, playing: Boolean) {
        scope.launch { runCatching { tick(id, title, artist, artwork, position, playing, SystemClock.elapsedRealtime()) } }
    }

    private suspend fun tick(id: String?, title: String, artist: String, artwork: String?, position: Long, playing: Boolean, now: Long) {
        val manager = AppWidgetManager.getInstance(context)
        widgets = manager.getAppWidgetIds(ComponentName(context, LyricsWidgetReceiver::class.java)) ?: IntArray(0)
        lockScreen = context.dataStore.data.first()[LyricsFxPrefs.LockScreen] == true
        if (widgets.isEmpty() && !lockScreen) {
            if (active) stop()
            return
        }
        if (!lockScreen) dismiss()
        active = true
        if (widgets.isNotEmpty()) dress(artwork)
        val changed = id != songId
        if (changed || lyrics.isEmpty) {
            songId = id
            job?.cancel()
            lyrics = TickerLyrics.None
            val loaded = load(id)
            if (songId != id) return
            lyrics = loaded
        }
        val expected = anchorPosition + if (running) now - anchorAt else 0L
        val steady = !changed && playing == running && abs(position - expected) < 400L && job?.isActive == playing
        if (steady && !lyrics.isEmpty) return
        anchorPosition = position
        anchorAt = now
        running = playing
        job?.cancel()
        if (lyrics.isEmpty) {
            dismiss()
            show(TickerLine(title, artist), notify = false)
            return
        }
        if (!playing) {
            dismiss()
            lyrics.lineAt(position)?.let { show(it, notify = false) }
            return
        }
        val current = lyrics
        job = scope.launch {
            while (power?.isInteractive != false) {
                val t = anchorPosition + SystemClock.elapsedRealtime() - anchorAt
                show(current.lineAt(t) ?: current.opening(title), notify = lockScreen)
                delay(current.waitAfter(t) ?: break)
            }
        }
    }

    private suspend fun dress(artwork: String?) {
        if (artwork == dressedFor && cover != null) return
        dressedFor = artwork
        val image = artwork?.let {
            val request = ImageRequest.Builder(context).data(it.resize(192, 192)).size(192, 192).allowHardware(false).build()
            runCatching { context.imageLoader.execute(request).image?.toBitmap() }.getOrNull()
        }
        val ground = artwork?.let { loadArtworkTones(context, it) }?.let { lerp(it.deep, Color.Black, 0.25f).toArgb() }
        cover = WidgetCover(image?.let(::rounded), ground)
        shown?.let { AppWidgetManager.getInstance(context).updateAppWidget(widgets, lyricsViews(context, it, cover)) }
    }

    private fun rounded(source: Bitmap): Bitmap {
        val out = createBitmap(source.width, source.height)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = BitmapShader(source, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
        val radius = minOf(source.width, source.height) * 0.22f
        Canvas(out).drawRoundRect(0f, 0f, source.width.toFloat(), source.height.toFloat(), radius, radius, paint)
        return out
    }

    private suspend fun load(id: String?): TickerLyrics {
        val raw = id?.let { database.lyrics(it).first()?.lyrics?.trim() } ?: return TickerLyrics.None
        if (!raw.startsWith("[")) return TickerLyrics.None
        val lines = LyricsUtils.parseLyrics(raw).filter { it.text.isNotBlank() }.sortedBy { it.time }
        val offset = (database.song(id).first()?.song?.lyricsOffset ?: 0).toLong()
        return TickerLyrics(lines.map { it.text }, LongArray(lines.size) { lines[it].time }, offset)
    }

    private fun show(value: TickerLine, notify: Boolean) {
        if (notify) post(value)
        if (value == shown && !notify) {
            if (widgets.isEmpty()) return
        }
        shown = value
        if (widgets.isNotEmpty()) AppWidgetManager.getInstance(context).updateAppWidget(widgets, lyricsViews(context, value, cover))
    }

    private fun post(value: TickerLine) {
        val now = SystemClock.elapsedRealtime()
        if (notified && value == posted && now - postedAt < 120_000L) return
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val notifications = context.getSystemService(NotificationManager::class.java) ?: return
        if (!notified) {
            notifications.createNotificationChannel(
                NotificationChannel(Channel, "Lyrics", NotificationManager.IMPORTANCE_LOW).apply {
                    lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
                    setShowBadge(false)
                },
            )
        }
        notified = true
        posted = value
        postedAt = now
        notifications.notify(
            NotificationId,
            NotificationCompat.Builder(context, Channel)
                .setSmallIcon(R.drawable.music_note)
                .setContentTitle(value.line)
                .setContentText(value.next)
                .setContentIntent(openApp(context))
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setShowWhen(false)
                .setTimeoutAfter(180_000L)
                .build(),
        )
    }

    private fun dismiss() {
        if (!notified) return
        notified = false
        context.getSystemService(NotificationManager::class.java)?.cancel(NotificationId)
    }

    private fun stop() {
        active = false
        running = false
        job?.cancel()
        songId = null
        lyrics = TickerLyrics.None
        dismiss()
    }

    companion object {
        private const val Channel = "lyrics_line"
        private const val NotificationId = 7421

        @Volatile
        internal var shown: TickerLine? = null
            private set

        @Volatile
        internal var cover: WidgetCover? = null
            private set
    }
}
