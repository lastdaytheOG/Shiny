package com.shiny.music.ui.liquid.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavController
import com.shiny.music.R
import com.shiny.music.constants.HomeChartsCountryKey
import com.shiny.music.home.AdjacentSection
import com.shiny.music.home.AppleSection
import com.shiny.music.home.FeaturedSection
import com.shiny.music.home.FreshSection
import com.shiny.music.home.HomeCharts
import com.shiny.music.home.NewReason
import com.shiny.music.home.NewRelease
import com.shiny.music.home.NewSection
import com.shiny.music.home.YourArtistsSection
import com.shiny.music.ui.liquid.Artwork
import com.shiny.music.ui.liquid.EmptyState
import com.shiny.music.ui.liquid.LargeTitlePage
import com.shiny.music.ui.liquid.Liquid
import com.shiny.music.ui.liquid.LiquidActions
import com.shiny.music.ui.liquid.LiquidTypography
import com.shiny.music.ui.liquid.MediaTile
import com.shiny.music.ui.liquid.PageMargin
import com.shiny.music.ui.liquid.Shelf
import com.shiny.music.ui.liquid.ShelfGap
import com.shiny.music.ui.liquid.artworkRadius
import com.shiny.music.ui.liquid.SkeletonShelf
import com.shiny.music.ui.liquid.rememberListState
import com.shiny.music.ui.liquid.rememberLiquidActions
import com.shiny.music.ui.liquid.subtitleText
import com.shiny.music.ui.theme.pressScale
import com.shiny.music.ui.utils.resize
import com.shiny.music.ui.liquid.appearance.rememberReducedMotion
import com.shiny.music.ui.liquid.discover.DiscoverEyebrow
import com.shiny.music.ui.liquid.discover.DiscoverHeader
import com.shiny.music.ui.liquid.discover.DiscoverEvents
import com.shiny.music.ui.liquid.discover.DiscoverLifecycle
import com.shiny.music.ui.liquid.discover.DiscoverNoticeHost
import com.shiny.music.ui.liquid.discover.DiscoverChartSelection
import com.shiny.music.ui.liquid.discover.DiscoverRegionSheet
import com.shiny.music.ui.liquid.discover.DISCOVER_ALBUMS
import com.shiny.music.ui.liquid.discover.DISCOVER_ARTISTS
import com.shiny.music.ui.liquid.discover.DISCOVER_SONGS
import com.shiny.music.ui.liquid.discover.discoverCharts
import com.shiny.music.ui.liquid.discover.rememberDiscoverUi
import com.shiny.music.viewmodels.DiscoverViewModel
import com.shiny.music.viewmodels.NewViewModel
import com.shiny.music.discover.ChartRegions
import com.shiny.music.utils.rememberPreference

/**
 * Discover: Apple's public charts for the chosen region (see [discoverCharts]), then what is
 * worth hearing that the listener has not heard.
 *
 * Three distances, each with its own shape, so the page has a rhythm rather than five
 * carousels — one release set apart, the listener's own artists as a list to
 * read down, adjacent artists as a shelf to browse, the rest as a grid to scan, and the
 * Apple Music's current releases as a small discovery shelf.
 *
 * Every section comes from [com.shiny.music.home.NewFeedBuilder], and none of them is drawn
 * when it has nothing real in it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiquidNewScreen(
    navController: NavController,
    viewModel: NewViewModel = hiltViewModel(),
    discover: DiscoverViewModel = hiltViewModel(),
) {
    val actions = rememberLiquidActions(navController) ?: return
    val feed by viewModel.feed.collectAsState()
    val online by viewModel.online.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val mediaMetadata by actions.playerConnection.mediaMetadata.collectAsState()
    val isPlaying by actions.playerConnection.isPlaying.collectAsState()

    val charts by discover.charts.collectAsState()
    val chartRegion by discover.region.collectAsState()
    val busy by discover.busy.collectAsState()
    val notice by discover.notice.collectAsState()
    val artistItems by discover.artistItems.collectAsState()
    val chartsRefreshing by discover.isRefreshing.collectAsState()
    val reduceMotion = rememberReducedMotion()
    val listState = rememberListState(discover.scroll)
    val pullState = rememberPullToRefreshState()
    val ui = rememberDiscoverUi(discover, actions, reduceMotion, listState)
    var chartSelection by rememberSaveable { mutableStateOf(DiscoverChartSelection.Songs) }
    var showRegionSheet by remember { mutableStateOf(false) }
    var chartsCountry by rememberPreference(HomeChartsCountryKey, HomeCharts.AUTO)
    DiscoverLifecycle(discover)
    DiscoverEvents(discover, actions)

    val lifecycleOwner = LocalLifecycleOwner.current
    val viewer = remember { Any() }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> viewModel.setVisible(viewer, true)
                Lifecycle.Event.ON_PAUSE -> viewModel.setVisible(viewer, false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.setVisible(viewer, false)
        }
    }

    PullToRefreshBox(
        isRefreshing = isRefreshing || chartsRefreshing,
        onRefresh = {
            viewModel.refresh()
            discover.refresh()
        },
        state = pullState,
        indicator = { RefreshIndicator(pullState, isRefreshing || chartsRefreshing) },
        modifier = Modifier.fillMaxSize(),
    ) {
        LargeTitlePage(
            title = stringResource(R.string.liquid_tab_discover),
            state = listState,
            scrollToTopSignal = navController,
        ) {
            discoverCharts(
                charts = charts,
                region = chartRegion,
                ui = ui,
                selection = chartSelection,
                onSelectionChange = { chartSelection = it },
                onRegionClick = { showRegionSheet = true },
                onSeeAll = { selected ->
                    navController.navigate(
                        when (selected) {
                            DiscoverChartSelection.Songs -> DISCOVER_SONGS
                            DiscoverChartSelection.Artists -> DISCOVER_ARTISTS
                            DiscoverChartSelection.Albums -> DISCOVER_ALBUMS
                        }
                    )
                },
                activeId = mediaMetadata?.id,
                isPlaying = isPlaying,
                busy = busy,
                artistItems = artistItems,
            )

            val current = feed
            val chartsShown = charts?.isEmpty == false
            val visibleSections = current?.sections.orEmpty().filter { section ->
                when (section) {
                    is FeaturedSection -> section.release.reason == NewReason.Fresh
                    is YourArtistsSection, is AdjacentSection -> false
                    else -> true
                }
            }
            when {
                current == null -> item(key = "skeleton_new", contentType = "skeleton") { SkeletonShelf() }

                visibleSections.isEmpty() -> if (!chartsShown) {
                    item(key = "empty") {
                        EmptyState(
                            icon = Icons.Rounded.LibraryMusic,
                            title = stringResource(R.string.liquid_new_nothing_title),
                            message = stringResource(R.string.liquid_new_nothing_body),
                            actionLabel = if (online) stringResource(R.string.retry) else null,
                            onAction = if (online) viewModel::refresh else null,
                        )
                    }
                }

                else -> {
                    if (chartsShown) item(key = "new_gap") { Spacer(Modifier.height(34.dp)) }
                    visibleSections.forEach { section ->
                        newSection(
                            section = section,
                            actions = actions,
                            navController = navController,
                        )
                    }
                }
            }
        }
        DiscoverNoticeHost(notice, reduceMotion, navController, discover::dismissNotice, discover::choose)
        if (showRegionSheet) {
            DiscoverRegionSheet(
                currentRegion = chartRegion?.let { ChartRegions.name(it.storefront) }
                    ?: ChartRegions.name(ChartRegions.FALLBACK),
                selectedSetting = chartsCountry,
                onSelect = { chartsCountry = it },
                onDismiss = { showRegionSheet = false },
            )
        }
    }
}
private fun LazyListScope.newSection(
    section: NewSection,
    actions: LiquidActions,
    navController: NavController,
) {
    when (section) {
        is FeaturedSection -> item(key = section.key) { FeaturedRelease(section.release, actions) }

        is YourArtistsSection, is AdjacentSection -> Unit

        is FreshSection -> {
            item(key = "${section.key}_h") {
                DiscoverHeader(
                    title = stringResource(R.string.liquid_new_fresh),
                    onSeeAll = { navController.navigate("new_release") },
                )
            }
            items(section.albums.chunked(2), key = { "fresh_${it.first().id}" }) { row ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = PageMargin)
                        .padding(bottom = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(ShelfGap),
                ) {
                    row.forEach { album ->
                        Box(Modifier.weight(1f)) {
                            MediaTile(
                                title = album.title,
                                subtitle = album.subtitleText(),
                                artwork = album.thumbnail.resize(544, 544),
                                width = Dp.Unspecified,
                                onClick = { actions.open(album) },
                                onLongClick = { actions.menu(album) },
                            )
                        }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }

        is AppleSection -> {
            item(key = "${section.key}_h") {
                DiscoverHeader(title = stringResource(R.string.liquid_new_from_apple), onSeeAll = null)
            }
            item(key = section.key) {
                Shelf(items = section.albums, key = { "apple_${it.id}" }) { album ->
                    MediaTile(
                        title = album.title,
                        subtitle = album.subtitleText(),
                        artwork = album.thumbnail.resize(544, 544),
                        width = 152.dp,
                        onClick = { actions.open(album) },
                        onLongClick = { actions.menu(album) },
                    )
                }
            }
        }
    }
}

private val FeaturedArtwork = 132.dp

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FeaturedRelease(release: NewRelease, actions: LiquidActions) {
    val colors = Liquid.colors
    val album = release.album
    val interaction = remember { MutableInteractionSource() }
    val eyebrow = stringResource(R.string.liquid_new_featured)

    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 6.dp),
    ) {
        DiscoverEyebrow(eyebrow, colors.secondaryLabel, Modifier.padding(horizontal = PageMargin))
        Spacer(Modifier.height(12.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .pressScale(interaction, 0.985f)
                .combinedClickable(
                    interactionSource = interaction,
                    indication = null,
                    onClick = { actions.open(album) },
                    onLongClick = { actions.menu(album) },
                )
                .padding(horizontal = PageMargin),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Artwork(
                model = album.thumbnail.resize(544, 544),
                shape = RoundedCornerShape(artworkRadius(FeaturedArtwork)),
                modifier = Modifier.size(FeaturedArtwork),
            )
            Column(
                Modifier
                    .weight(1f)
                    .padding(start = 16.dp),
            ) {
                Text(
                    text = album.title,
                    style = LiquidTypography.title3.copy(fontWeight = FontWeight.Bold),
                    color = colors.label,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                album.subtitleText()?.takeIf { it.isNotBlank() }?.let {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = it,
                        style = LiquidTypography.subheadline,
                        color = colors.secondaryLabel,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
