package com.shiny.music.ui.liquid.recap

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Add
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.shiny.music.LocalDatabase
import com.shiny.music.R
import com.shiny.music.db.MusicDatabase
import com.shiny.music.db.entities.PlaylistEntity
import com.shiny.music.db.entities.PlaylistSongMap
import com.shiny.music.stats.RecapReport
import com.shiny.music.ui.liquid.LiquidButton
import java.time.DayOfWeek
import java.time.LocalDateTime
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun RecapEnding(
    report: RecapReport,
    voice: RecapVoice,
    firstDay: DayOfWeek,
    onPlay: () -> Unit,
    onAgain: () -> Unit,
    modifier: Modifier,
) {
    val context = LocalContext.current
    val database = LocalDatabase.current
    val scope = rememberCoroutineScope()
    val looks = remember(report) { posterLooks(report) }
    val pager = rememberPagerState { looks.size }
    val posters by produceState(emptyMap<PosterLook, Bitmap>(), report) {
        looks.forEach { look -> value = value + (look to context.recapPoster(report, look, voice, firstDay)) }
    }
    var saved by remember { mutableStateOf(false) }

    BoxWithConstraints(modifier) {
        val room = maxWidth
        val wide = maxWidth > maxHeight
        val poster = if (wide) maxHeight - 24.dp else minOf(maxHeight - 156.dp, (maxWidth - 72.dp) * 16f / 9f)
        val pages = @Composable { span: Dp ->
            HorizontalPager(
                state = pager,
                pageSize = androidx.compose.foundation.pager.PageSize.Fixed(poster * 9f / 16f),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = ((span - poster * 9f / 16f) / 2f).coerceAtLeast(0.dp)),
                pageSpacing = 14.dp,
                modifier = Modifier.width(span),
            ) { page ->
                Box(
                    Modifier.size(poster * 9f / 16f, poster).graphicsLayer {
                        val away = abs(pager.currentPage - page + pager.currentPageOffsetFraction).coerceIn(0f, 1f)
                        alpha = 1f - 0.45f * away
                        val s = 1f - 0.06f * away
                        scaleX = s
                        scaleY = s
                    }.clip(RoundedCornerShape(22.dp)).background(Color.White.copy(alpha = 0.08f)),
                ) {
                    posters[looks[page]]?.let {
                        Image(remember(it) { it.asImageBitmap() }, voice.recapName(report.period), Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                    }
                }
            }
        }
        val buttons = @Composable { shape: Modifier ->
            Column(shape, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                LiquidButton(
                    text = stringResource(R.string.recap_share),
                    icon = Icons.Rounded.IosShare,
                    onClick = { posters[looks[pager.currentPage]]?.let { scope.launch { context.sharePoster(it) } } },
                    containerColor = Color.White,
                    contentColor = Color.Black,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    val quiet = Color.White.copy(alpha = 0.16f)
                    LiquidButton(
                        text = stringResource(if (saved) R.string.recap_saved else R.string.recap_save),
                        icon = if (saved) Icons.Rounded.Check else Icons.Rounded.Add,
                        onClick = {
                            if (!saved) scope.launch {
                                saveRecapPlaylist(database, report, voice.recapName(report.period))
                                saved = true
                            }
                        },
                        containerColor = quiet,
                        contentColor = Color.White,
                        modifier = Modifier.weight(1.5f),
                    )
                    LiquidButton(
                        text = stringResource(R.string.liquid_play),
                        icon = Icons.Rounded.PlayArrow,
                        onClick = onPlay,
                        containerColor = quiet,
                        contentColor = Color.White,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (wide) LiquidButton(
                    text = stringResource(R.string.recap_replay),
                    icon = Icons.Rounded.Replay,
                    onClick = onAgain,
                    containerColor = Color.Transparent,
                    contentColor = Color.White,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        if (wide) {
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                pages(room / 2f)
                buttons(Modifier.weight(1f).padding(horizontal = 32.dp))
            }
        } else {
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween) {
                pages(room)
                buttons(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 16.dp))
            }
        }
    }
}

internal suspend fun saveRecapPlaylist(database: MusicDatabase, report: RecapReport, name: String) = withContext(Dispatchers.IO) {
    val id = "LPrecap" + report.period.key.filter(Char::isLetterOrDigit)
    val songs = report.topSongs.map { it.song.id }
    database.withTransaction {
        if (getPlaylistByIdBlocking(id) == null) {
            insert(PlaylistEntity(id = id, name = name, bookmarkedAt = LocalDateTime.now(), isEditable = true, isLocal = true))
        } else {
            clearPlaylist(id)
        }
        songs.forEachIndexed { position, songId -> insert(PlaylistSongMap(playlistId = id, songId = songId, position = position)) }
    }
}
