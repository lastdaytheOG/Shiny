package com.shiny.music.widget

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
import com.shiny.music.lyrics.LyricsEntry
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
        manager.updateAppWidget(ids, lyricsViews(context, LyricsTicker.shown))
    }
}

internal data class TickerLine(val line: String, val next: String)

internal fun tickerIndex(times: LongArray, position: Long, lead: Long = 250L): Int {
    val at = times.binarySearch(position + lead)
    return if (at >= 0) at else -at - 2
}

private fun openApp(context: Context) = PendingIntent.getActivity(
    context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
)

private fun lyricsViews(context: Context, shown: TickerLine?) = RemoteViews(context.packageName, R.layout.widget_lyrics).apply {
    setTextViewText(R.id.widget_lyrics_line, shown?.line ?: "Play a song with lyrics")
    setTextViewText(R.id.widget_lyrics_next, shown?.next.orEmpty())
    setOnClickPendingIntent(R.id.widget_lyrics_root, openApp(context))
}

class LyricsTicker(private val context: Context, private val database: MusicDatabase) {
    @OptIn(ExperimentalCoroutinesApi::class)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1))
    private var job: Job? = null
    private var songId: String? = null
    private var lines: List<LyricsEntry> = emptyList()
    private var times = LongArray(0)
    private var offset = 0L
    private var anchorPosition = 0L
    private var anchorAt = 0L
    private var running = false
    private var active = false
    private var lockScreen = false
    private var widgets = IntArray(0)
    private var notified = false
    private var posted: TickerLine? = null
    private var postedAt = 0L
    private val power = context.getSystemService(PowerManager::class.java)

    fun update(id: String?, title: String, artist: String, position: Long, playing: Boolean) {
        scope.launch { runCatching { tick(id, title, artist, position, playing, SystemClock.elapsedRealtime()) } }
    }

    private suspend fun tick(id: String?, title: String, artist: String, position: Long, playing: Boolean, now: Long) {
        val manager = AppWidgetManager.getInstance(context)
        widgets = manager.getAppWidgetIds(ComponentName(context, LyricsWidgetReceiver::class.java)) ?: IntArray(0)
        lockScreen = context.dataStore.data.first()[LyricsFxPrefs.LockScreen] == true
        if (widgets.isEmpty() && !lockScreen) {
            if (active) stop()
            return
        }
        if (!lockScreen) dismiss()
        active = true
        val changed = id != songId
        if (changed || lines.isEmpty()) {
            songId = id
            load(id)
        }
        val expected = anchorPosition + if (running) now - anchorAt else 0L
        val steady = !changed && playing == running && abs(position - expected) < 400L && job?.isActive == playing
        if (steady && lines.isNotEmpty()) return
        anchorPosition = position
        anchorAt = now
        running = playing
        job?.cancel()
        if (lines.isEmpty()) {
            dismiss()
            show(TickerLine(title, artist), notify = false)
            return
        }
        if (!playing) {
            dismiss()
            lineAt(position)?.let { show(it, notify = false) }
            return
        }
        job = scope.launch {
            while (power?.isInteractive != false) {
                val t = anchorPosition + SystemClock.elapsedRealtime() - anchorAt
                show(lineAt(t) ?: TickerLine(title, lines.first().text), notify = lockScreen)
                val next = tickerIndex(times, t + offset) + 1
                if (next > times.lastIndex) break
                delay((times[next] - 250L - t - offset).coerceAtLeast(30L))
            }
        }
    }

    private suspend fun load(id: String?) {
        lines = emptyList()
        times = LongArray(0)
        val raw = id?.let { database.lyrics(it).first()?.lyrics?.trim() } ?: return
        if (!raw.startsWith("[")) return
        lines = LyricsUtils.parseLyrics(raw).filter { it.text.isNotBlank() }.sortedBy { it.time }
        times = LongArray(lines.size) { lines[it].time }
        offset = (database.song(id).first()?.song?.lyricsOffset ?: 0).toLong()
    }

    private fun lineAt(position: Long): TickerLine? {
        val at = tickerIndex(times, position + offset)
        return if (at < 0) null else TickerLine(lines[at].text, lines.getOrNull(at + 1)?.text.orEmpty())
    }

    private fun show(value: TickerLine, notify: Boolean) {
        if (notify) post(value)
        if (value == shown && !notify) {
            if (widgets.isEmpty()) return
        }
        shown = value
        if (widgets.isNotEmpty()) AppWidgetManager.getInstance(context).updateAppWidget(widgets, lyricsViews(context, value))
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
        lines = emptyList()
        dismiss()
    }

    companion object {
        private const val Channel = "lyrics_line"
        private const val NotificationId = 7421

        @Volatile
        internal var shown: TickerLine? = null
            private set
    }
}
