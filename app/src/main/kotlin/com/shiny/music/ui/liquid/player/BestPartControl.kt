package com.shiny.music.ui.liquid.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shiny.music.LocalPlayerConnection
import com.shiny.music.ui.liquid.LiquidPrefs
import com.shiny.music.utils.rememberPreference
import androidx.media3.common.Player
import com.shiny.music.lyrics.LyricsUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun highlightTime(lines: List<Pair<Long, String>>, duration: Long): Long? {
    val clean = Regex("""[^\p{L}\p{M}\p{N}]+""")
    val timed = lines.filter { it.first in 1 until duration }.sortedBy { it.first }
    val words = timed.map { it.second.lowercase().replace(clean, " ").trim() }
    var best = 0
    var target: Long? = null
    for (i in timed.indices) {
        val time = timed[i].first
        if (time !in duration / 10..duration * 7 / 10 || words[i].length < 4) continue
        var score = 0
        for (j in i + 1 until timed.size) {
            if (timed[j].first - time < 18000 || words[i] != words[j]) continue
            var run = 1
            while (run < 6 && j + run < words.size && words[i + run].isNotEmpty() &&
                words[i + run] == words[j + run]) run++
            if (run >= 2) score += run * run
        }
        if (score > best) {
            best = score
            target = time
        }
    }
    return target?.minus(1500L)
}

@Composable
internal fun BestPartControl(duration: Long, position: () -> Long, seek: (Long) -> Unit, preview: (Float?) -> Unit) {
    val connection = LocalPlayerConnection.current ?: return
    val enabled by rememberPreference(LiquidPrefs.BestPart, false)
    if (!enabled) return
    val song by connection.mediaMetadata.collectAsState()
    val id = song?.id ?: return
    val lyrics by connection.currentLyrics.collectAsState()
    val raw = lyrics?.takeIf { it.id == id }?.lyrics
    key(id) {
        var dismissed by remember { mutableStateOf(false) }
        val playback by connection.playbackState.collectAsState()
        LaunchedEffect(playback) { if (playback == Player.STATE_ENDED) dismissed = false }
        val audio by produceState<Long?>(null, duration) {

            value = try {
                connection.service.audioHighlight(id, duration)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                timber.log.Timber.d(e, "Best part analysis unavailable")
                null
            }
        }
        val lyricHighlight by produceState<Long?>(null, raw, duration) {
            value = withContext(Dispatchers.Default) {
                raw?.let {
                    runCatching {
                        highlightTime(LyricsUtils.parseLyrics(it).take(600).map { line -> line.time to line.text }, duration)
                    }.getOrNull()
                }
            }
        }
        val highlight = audio ?: lyricHighlight
        val target = highlight ?: (duration * 3 / 10).coerceAtMost(90000L)
        val scope = rememberCoroutineScope()
        var moving by remember { mutableStateOf(false) }
        val ink = if (moving) Color(0xFF8CE8D2) else Color.White
        if (!dismissed) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Row(
                Modifier.clip(CircleShape).background(if (moving) Color(0xFF143A35) else Color(0x55000000))
                    .clickable(enabled = !moving) {
                        moving = true
                        dismissed = true
                        scope.launch {
                            try {
                                val sweep = launch {
                                    Animatable((position().toFloat() / duration).coerceIn(0f, 1f))
                                        .animateTo(target.toFloat() / duration, tween(320)) { preview(value) }
                                }
                                connection.service.glideToHighlight(id) { seek(target) }
                                sweep.join()
                            } finally {
                                preview(null)
                                moving = false
                            }
                        }
                    }.padding(horizontal = 13.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Text("✦", color = Color(0xFF8CE8D2), fontSize = 14.sp)
                Text("Best part", color = ink, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                Text((if (highlight == null) "≈ " else "") + formatTime(target),
                    color = ink.copy(alpha = 0.78f), fontSize = 12.sp)
            }
        }
    }
}
