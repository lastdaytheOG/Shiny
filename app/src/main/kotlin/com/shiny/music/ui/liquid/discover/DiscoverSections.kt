package com.shiny.music.ui.liquid.discover

import com.shiny.music.ui.liquid.LiquidButton
import com.shiny.music.ui.liquid.Liquid
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*
import com.shiny.music.ui.liquid.PageMargin
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.music.innertube.models.ArtistItem
import com.shiny.music.R
import com.shiny.music.discover.ChartRegion
import com.shiny.music.discover.ChartRegions
import com.shiny.music.ui.liquid.EmptyState
import com.shiny.music.ui.liquid.LiquidActions
import com.shiny.music.ui.liquid.ShelfGap
import com.shiny.music.viewmodels.DiscoverCharts
import com.shiny.music.viewmodels.DiscoverViewModel

@Stable
internal class DiscoverUi(
    val viewModel: DiscoverViewModel,
    val actions: LiquidActions,
    val reduceMotion: Boolean,
) {
    fun navigate(route: String) = actions.navController.navigate(route)
}

@Composable
internal fun rememberDiscoverUi(
    viewModel: DiscoverViewModel,
    actions: LiquidActions,
    reduceMotion: Boolean,
): DiscoverUi = remember(viewModel, actions, reduceMotion) { DiscoverUi(viewModel, actions, reduceMotion) }

private const val HERO_KEY = "dc_hero"

internal const val DISCOVER_SONGS = "discover/songs"
internal const val DISCOVER_ALBUMS = "discover/albums"
internal const val DISCOVER_ARTISTS = "discover/artists"

internal const val ARTIST_SHELF = 10

internal fun LazyListScope.discoverCharts(
    charts: DiscoverCharts?,
    region: ChartRegion?,
    ui: DiscoverUi,
    selection: DiscoverChartSelection,
    onSelectionChange: (DiscoverChartSelection) -> Unit,
    onRegionClick: () -> Unit,
    onSeeAll: (DiscoverChartSelection) -> Unit,
    activeId: String?,
    isPlaying: Boolean,
    busy: String?,
    artistItems: Map<String, ArtistItem>,
) {
    val vm = ui.viewModel
    if (region != null) {
        item(key = "dc_trending_controls", contentType = "dc_controls") {
            DiscoverChartControls(
                region = charts?.region ?: region,
                selection = selection,
                reduceMotion = ui.reduceMotion,
                onSelectionChange = onSelectionChange,
                onRegionClick = onRegionClick,
                onSeeAll = { onSeeAll(selection) },
            )
        }
    }

    val isSelectedEmpty = when (selection) {
        DiscoverChartSelection.Songs -> charts?.songs?.entries.isNullOrEmpty()
        DiscoverChartSelection.Artists -> charts?.artists.isNullOrEmpty()
        DiscoverChartSelection.Albums -> charts?.albums?.entries.isNullOrEmpty()
    }
    val isSelectedLoading = when (selection) {
        DiscoverChartSelection.Songs -> charts?.songs?.loading == true
        DiscoverChartSelection.Artists -> charts?.songs?.loading == true
        DiscoverChartSelection.Albums -> charts?.albums?.loading == true
    }
    val selectedError = when (selection) {
        DiscoverChartSelection.Songs -> charts?.songs?.error
        DiscoverChartSelection.Artists -> charts?.songs?.error
        DiscoverChartSelection.Albums -> charts?.albums?.error
    }

    if (charts == null || (isSelectedEmpty && isSelectedLoading)) {
        item(key = "dc_chart_skeleton", contentType = "dc_chart_skeleton") {
            DiscoverChartLoading(selection)
        }
        return
    }
    if (isSelectedEmpty) {
        item(key = "dc_unavailable", contentType = "dc_unavailable") {
            EmptyState(
                icon = Icons.Rounded.BarChart,
                title = stringResource(R.string.discover_unavailable_title),
                message = if (selectedError == null) {
                    stringResource(R.string.discover_empty_chart)
                } else {
                    stringResource(R.string.discover_unavailable_body, ChartRegions.name(charts.region.storefront))
                },
                actionLabel = stringResource(R.string.retry),
                onAction = vm::refresh,
            )
        }
        return
    }

    item(key = HERO_KEY, contentType = "dc_chart") {
        AnimatedContent(
            targetState = selection,
            transitionSpec = {
                val direction = if (targetState.ordinal > initialState.ordinal) 1 else -1
                val ms = if (ui.reduceMotion) 0 else 220
                ((fadeIn(tween(ms)) + slideInHorizontally(tween(ms)) { direction * it / 10 }) togetherWith
                    fadeOut(tween(ms / 2))).using(null)
            },
            label = "chartSelection",
        ) { tab ->
            when (tab) {
                DiscoverChartSelection.Songs -> {
                    val songs = charts.songs.entries
                    val title = stringResource(R.string.discover_chart_queue_title, ChartRegions.name(charts.region.storefront))
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        songs.take(10).forEachIndexed { index, entry ->
                            val active = activeId != null && vm.playingId(entry) == activeId
                            val waiting = busy == vm.songKey(entry)
                            val play: () -> Unit = { if (active) ui.actions.togglePlayPause() else vm.playSong(entry, songs, title) }
                            if (index == 0) {
                                LaunchedEffect(entry.id) { vm.warm(entry) }
                                ChartHero(entry, active && isPlaying, waiting, play) { ui.actions.chartSongMenu(entry, vm) }
                            } else {
                                ChartSongRow(entry, active, isPlaying, waiting, play, { ui.actions.chartSongMenu(entry, vm) },
                                    showSeparator = false, artworkSize = 52.dp, highestRank = 10)
                            }
                        }
                    }
                }
                DiscoverChartSelection.Artists -> {
                    val artists = charts.artists.take(ARTIST_SHELF)
                    LaunchedEffect(artists) { vm.ensureArtists(artists) }
                    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = PageMargin)) {
                        val columns = if (maxWidth >= 540.dp) 4 else 2
                        val width = (maxWidth - 20.dp * (columns - 1)) / columns
                        Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
                            artists.withIndex().chunked(columns).forEach { group ->
                                Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                                    group.forEach { (index, artist) ->
                                        ArtistTile(artist, index + 1, artistItems[artist.key], busy == vm.artistKey(artist),
                                            { vm.openArtist(artist) }, width)
                                    }
                                }
                            }
                        }
                    }
                }
                DiscoverChartSelection.Albums -> {
                    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = PageMargin)) {
                        val columns = if (maxWidth >= 540.dp) 4 else 2
                        val width = (maxWidth - ShelfGap * (columns - 1)) / columns
                        Column(verticalArrangement = Arrangement.spacedBy(22.dp)) {
                            charts.albums.entries.take(10).chunked(columns).forEach { group ->
                                Row(horizontalArrangement = Arrangement.spacedBy(ShelfGap)) {
                                    group.forEach { entry ->
                                        AlbumTile(entry, busy == vm.albumKey(entry), { vm.openAlbum(entry) }, width)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    item(key = "dc_see_all", contentType = "dc_see_all") {
        LiquidButton(
            text = stringResource(R.string.liquid_see_all),
            onClick = { onSeeAll(selection) },
            contentColor = Liquid.colors.label,
            modifier = Modifier.fillMaxWidth().padding(horizontal = PageMargin).padding(top = 22.dp),
        )
    }
}
