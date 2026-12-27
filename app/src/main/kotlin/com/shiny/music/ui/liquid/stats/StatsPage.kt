package com.shiny.music.ui.liquid.stats

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.shiny.music.R
import com.shiny.music.db.MusicDatabase
import com.shiny.music.db.entities.Song
import com.shiny.music.stats.ImportedShare
import com.shiny.music.stats.PeriodTotal
import com.shiny.music.stats.StatsPeriod
import com.shiny.music.stats.StatsReport
import com.shiny.music.ui.liquid.EmptyState
import com.shiny.music.ui.liquid.LargeTitlePage
import com.shiny.music.ui.liquid.LiquidBackButton
import com.shiny.music.ui.liquid.Liquid
import com.shiny.music.ui.liquid.LiquidSegmentedControl
import com.shiny.music.ui.liquid.LiquidTypography
import com.shiny.music.ui.liquid.PageMargin
import com.shiny.music.ui.liquid.appearance.rememberReducedMotion
import com.shiny.music.ui.liquid.importing.listened

internal fun importedLine(ms: Long, share: ImportedShare): String {
    val about = if (share.estimated) "about " else ""
    return "Includes $about${listened(ms)} from ${share.sources.distinct().joinToString(" and ")}"
}

private const val TopSongsPreview = 10

private fun rowDelay(order: Int) = 180 + 40 * order.coerceAtMost(9)

@Composable
fun StatsPage(
    database: MusicDatabase,
    onBack: () -> Unit,
    onPlay: (List<Song>, Int, String) -> Unit,
    onMenu: (Song) -> Unit,
    profileHeader: (@Composable () -> Unit)? = null,
) {
    val summary by remember(database) { StatsReport.summary(database) }.collectAsState(initial = null)
    val state = rememberLazyListState()
    val clock = rememberStatsClock()
    val reducedMotion = rememberReducedMotion()
    var selectedPeriod by rememberSaveable { mutableStateOf(if (profileHeader == null) StatsPeriod.Today else StatsPeriod.All) }
    val total = summary?.totals?.firstOrNull { it.period == selectedPeriod }
        ?: PeriodTotal(selectedPeriod, 0L, 0)
    val topSongs = summary?.topSongs?.get(selectedPeriod).orEmpty()
    var showAll by rememberSaveable(selectedPeriod) { mutableStateOf(false) }
    val shownSongs = remember(topSongs, showAll) { if (showAll) topSongs else topSongs.take(TopSongsPreview) }
    val longestListen = topSongs.maxOfOrNull { it.listenedMs }?.coerceAtLeast(1L) ?: 1L
    val topSongsQueue = remember(shownSongs) { shownSongs.map { it.song } }
    val rangeLabels = listOf(
        stringResource(R.string.stats_today),
        stringResource(R.string.liquid_range_week),
        stringResource(R.string.liquid_range_month),
        stringResource(R.string.liquid_range_year),
        stringResource(R.string.liquid_range_all),
    )
    val topSongsTitle = stringResource(R.string.liquid_top_songs)

    CompositionLocalProvider(
        LocalStatsClock provides clock,
        LocalStatsReducedMotion provides reducedMotion,
    ) {
        LargeTitlePage(
            title = stringResource(if (profileHeader == null) R.string.stats_title else R.string.shiny_your_profile),
            state = state,
            navigationButton = { LiquidBackButton(onClick = onBack) },
            behind = {
                StatsAmbient(
                    scrolled = {
                        if (state.firstVisibleItemIndex == 0) state.firstVisibleItemScrollOffset.toFloat() else 100_000f
                    },
                )
            },
        ) {
            if (profileHeader != null) {
                item(key = "profile") { Rise(0) { profileHeader() } }
                item(key = "listening") {
                    Text(
                        stringResource(R.string.stats_title),
                        style = LiquidTypography.title2,
                        color = Liquid.colors.label,
                        modifier = Modifier.padding(horizontal = PageMargin).padding(top = 24.dp),
                    )
                }
            }
            item(key = "range", contentType = "range") {
                Rise(0, Modifier.padding(horizontal = PageMargin).padding(top = 10.dp)) {
                    LiquidSegmentedControl(
                        items = rangeLabels,
                        selectedIndex = StatsPeriod.entries.indexOf(selectedPeriod).coerceAtLeast(0),
                        onSelect = { selectedPeriod = StatsPeriod.entries[it] },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            item(key = "summary", contentType = "summary") {
                Rise(60, Modifier.padding(horizontal = PageMargin).padding(top = 14.dp)) {
                    StatsHeroCard(total, leader = topSongs.firstOrNull())
                }
            }

            val loaded = summary ?: return@LargeTitlePage
            loaded.imported?.let { share ->
                val ms = share.ms[selectedPeriod] ?: 0L
                if (ms >= 60_000) item(key = "imported", contentType = "imported") {
                    Text(
                        importedLine(ms, share),
                        style = LiquidTypography.footnote,
                        color = Liquid.colors.secondaryLabel,
                        modifier = Modifier.padding(horizontal = PageMargin).padding(top = 10.dp),
                    )
                }
            }
            if (loaded.isEmpty) {
                item(key = "empty", contentType = "empty") {
                    Rise(140) {
                        EmptyState(
                            icon = Icons.Rounded.BarChart,
                            title = stringResource(R.string.stats_empty),
                            message = stringResource(R.string.stats_empty_hint),
                            modifier = Modifier.padding(top = 12.dp),
                        )
                    }
                }
                return@LargeTitlePage
            }

            item(key = "top_songs", contentType = "top_songs_title") { Rise(120) { TopSongsTitle() } }
            if (topSongs.isEmpty()) {
                item(key = "period_empty", contentType = "period_empty") {
                    Text(
                        stringResource(R.string.stats_period_empty),
                        style = LiquidTypography.body,
                        color = Liquid.colors.secondaryLabel,
                        modifier = Modifier.padding(horizontal = PageMargin, vertical = 12.dp),
                    )
                }
            } else {
                itemsIndexed(
                    shownSongs,
                    key = { _, topSong -> "top-${topSong.song.id}" },
                    contentType = { _, _ -> "top_song" },
                ) { index, topSong ->
                    Rise(
                        rowDelay(index),
                        if (reducedMotion) Modifier else Modifier.animateItem(
                            fadeInSpec = androidx.compose.animation.core.tween(180),
                            placementSpec = androidx.compose.animation.core.spring(dampingRatio = 0.94f, stiffness = 480f),
                            fadeOutSpec = androidx.compose.animation.core.tween(110),
                        ),
                    ) {
                        TopSongRow(
                            topSong = topSong,
                            relativeTime = topSong.listenedMs.toFloat() / longestListen,
                            rank = index + 1,
                            onClick = { onPlay(topSongsQueue, index, topSongsTitle) },
                            onLongClick = { onMenu(topSong.song) },
                            showSeparator = index != shownSongs.lastIndex,
                        )
                    }
                }
                if (topSongs.size > TopSongsPreview) {
                    item(key = "top_songs_toggle", contentType = "top_songs_toggle") {
                        Rise(
                            rowDelay(TopSongsPreview),
                            if (reducedMotion) Modifier else Modifier.animateItem(
                                fadeInSpec = androidx.compose.animation.core.tween(180),
                                placementSpec = androidx.compose.animation.core.spring(dampingRatio = 0.94f, stiffness = 480f),
                                fadeOutSpec = androidx.compose.animation.core.tween(110),
                            ),
                        ) {
                            ShowAllSongsButton(
                                total = topSongs.size,
                                expanded = showAll,
                                onClick = { showAll = !showAll },
                                modifier = Modifier.padding(horizontal = PageMargin).padding(top = 16.dp),
                            )
                        }
                    }
                }
            }

            item(key = "end", contentType = "end") { Box(Modifier.padding(bottom = 24.dp)) }
        }
    }
}
