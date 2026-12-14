package com.shiny.music.ui.liquid.discover

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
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
import com.shiny.music.ui.liquid.Shelf
import com.shiny.music.ui.liquid.ShelfGap
import com.shiny.music.ui.liquid.SongGrid
import com.shiny.music.viewmodels.DiscoverCharts
import com.shiny.music.viewmodels.DiscoverViewModel

@Stable
internal class DiscoverUi(
    val viewModel: DiscoverViewModel,
    val actions: LiquidActions,
    val reduceMotion: Boolean,
    val listState: LazyListState? = null,
) {
    fun navigate(route: String) = actions.navController.navigate(route)

    val heroDrift: (() -> Float)? = listState?.takeUnless { reduceMotion }?.let { state -> { heroDrift(state) } }
}

@Composable
internal fun rememberDiscoverUi(
    viewModel: DiscoverViewModel,
    actions: LiquidActions,
    reduceMotion: Boolean,
    listState: LazyListState? = null,
): DiscoverUi = remember(viewModel, actions, reduceMotion, listState) { DiscoverUi(viewModel, actions, reduceMotion, listState) }

private const val HERO_KEY = "dc_hero"

private fun heroDrift(state: LazyListState): Float {
    val items = state.layoutInfo.visibleItemsInfo
    for (i in items.indices) {
        val item = items[i]
        if (item.key == HERO_KEY) return (-item.offset.toFloat() / item.size).coerceIn(0f, 1f)
    }
    return if (state.firstVisibleItemIndex > 1) 1f else 0f
}

internal const val DISCOVER_SONGS = "discover/songs"
internal const val DISCOVER_ALBUMS = "discover/albums"
internal const val DISCOVER_ARTISTS = "discover/artists"

internal const val ARTIST_SHELF = 8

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

    when (selection) {
        DiscoverChartSelection.Songs -> {
            val songs = charts.songs.entries
            item(key = "dc_songs", contentType = "dc_song_grid") {
                val title = stringResource(R.string.discover_chart_queue_title, ChartRegions.name(charts.region.storefront))
                val preview = remember(songs) { songs.take(12) }
                SongGrid(items = preview, key = { it.id }, rows = 3, rowHeight = ChartRowHeight, peek = 36.dp) { entry, _, modifier, last ->
                    val active = activeId != null && vm.playingId(entry) == activeId
                    ChartSongRow(
                        entry = entry,
                        isActive = active,
                        isPlaying = isPlaying,
                        busy = busy == vm.songKey(entry),
                        onClick = { if (active) ui.actions.togglePlayPause() else vm.playSong(entry, songs, title) },
                        onMore = { vm.songMenu(entry) },
                        showSeparator = !last,
                        startPadding = 0.dp,
                        highestRank = preview.size,
                        modifier = modifier,
                    )
                }
            }
        }

        DiscoverChartSelection.Artists -> {
            val artists = charts.artists
            item(key = "dc_artists", contentType = "dc_artist_shelf") {
                val shown = remember(artists) { artists.take(ARTIST_SHELF).withIndex().toList() }
                LaunchedEffect(artists) { vm.ensureArtists(artists.take(ARTIST_SHELF)) }
                BoxWithConstraints {
                    val width = peekWidth(maxWidth, visible = 3.2f, gap = 14.dp, min = 84.dp, max = 128.dp)
                    Shelf(items = shown, key = { it.value.key }, gap = 14.dp) { (index, artist) ->
                        ArtistTile(
                            artist = artist,
                            rank = index + 1,
                            photo = artistItems[artist.key],
                            busy = busy == vm.artistKey(artist),
                            onClick = { vm.openArtist(artist) },
                            width = width,
                        )
                    }
                }
            }
        }

        DiscoverChartSelection.Albums -> {
            val albums = charts.albums.entries
            item(key = "dc_albums", contentType = "dc_album_shelf") {
                BoxWithConstraints {
                    val preview = remember(albums) { albums.take(8) }
                    val width = peekWidth(maxWidth, visible = 2.2f, gap = ShelfGap, min = 128.dp, max = 196.dp)
                    Shelf(items = preview, key = { it.id }) { entry ->
                        AlbumTile(
                            entry = entry,
                            busy = busy == vm.albumKey(entry),
                            onClick = { vm.openAlbum(entry) },
                            width = width,
                        )
                    }
                }
            }
        }
    }
}
