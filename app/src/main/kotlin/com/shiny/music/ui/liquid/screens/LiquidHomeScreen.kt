package com.shiny.music.ui.liquid.screens

import com.shiny.music.ui.liquid.home.JumpBackInShelf
import com.shiny.music.ui.liquid.home.heroScrollAway
import com.shiny.music.LocalDatabase
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.PhoneAndroid
import com.shiny.music.ui.liquid.home.LibrarySongShelf
import com.shiny.music.ui.liquid.home.MostPlayedShelf
import com.shiny.music.ui.liquid.home.ForgottenShelf
import com.shiny.music.ui.liquid.home.HistoryRows
import com.shiny.music.ui.liquid.home.CommunityShelf
import com.shiny.music.ui.liquid.home.YourPlaylistsShelf
import com.shiny.music.ui.liquid.home.YouTubeShelfRow
import com.shiny.music.ui.liquid.home.HitsShelf
import com.shiny.music.ui.liquid.home.rememberHeroCards
import com.shiny.music.home.HistorySection
import com.shiny.music.home.ArtistListSection
import com.shiny.music.ui.liquid.home.HistoryShelf
import com.shiny.music.ui.liquid.home.ArtistListShelf
import com.shiny.music.ui.liquid.home.HomePage
import com.shiny.music.ui.liquid.home.HeroHeightFraction
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import com.shiny.music.home.RecommendationRowSection
import com.shiny.music.ui.liquid.home.RecommendationShelf
import androidx.activity.compose.ReportDrawnWhen
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavController
import com.music.innertube.models.ArtistItem
import com.music.innertube.models.YTItem
import com.music.innertube.utils.parseCookieString
import com.shiny.music.R
import com.shiny.music.constants.InnerTubeCookieKey
import com.shiny.music.db.entities.Artist
import com.shiny.music.db.entities.LocalItem
import com.shiny.music.db.entities.Playlist
import com.shiny.music.home.ContinueSection
import com.shiny.music.home.DeepDiveSection
import com.shiny.music.home.DiscoverSection
import com.shiny.music.home.HeroMixSection
import com.shiny.music.home.HomeInterest
import com.shiny.music.home.HomeSection
import com.shiny.music.home.LatelySection
import com.shiny.music.home.MoreLikeSection
import com.shiny.music.home.OfflineNoticeSection
import com.shiny.music.home.PickArtistsSection
import com.shiny.music.home.PinnedSection
import com.shiny.music.home.RecentArtistsSection
import com.shiny.music.home.RotationSection
import com.shiny.music.home.ShortcutsSection
import com.shiny.music.home.SpotifySection
import com.shiny.music.home.StartHereSection
import com.shiny.music.home.YouTubeSection
import com.shiny.music.home.barCovers
import com.shiny.music.home.isTopPick
import com.shiny.music.home.moreLikeLists
import com.shiny.music.ui.component.LocalMenuState
import com.shiny.music.ui.liquid.ActivityIndicator
import com.shiny.music.ui.liquid.Artwork
import com.shiny.music.ui.liquid.LargeTitlePage
import com.shiny.music.ui.liquid.Liquid
import com.shiny.music.ui.liquid.LiquidActions
import com.shiny.music.ui.liquid.MediaTile
import com.shiny.music.ui.liquid.SkeletonShelf
import com.shiny.music.ui.liquid.appearance.LocalShinyAppearance
import com.shiny.music.ui.liquid.appearance.PageTransitions
import com.shiny.music.ui.liquid.home.ContinueShelf
import com.shiny.music.ui.liquid.home.DiscoverShelf
import com.shiny.music.ui.liquid.home.HeroCarousel
import com.shiny.music.ui.liquid.home.HeroSkeleton
import com.shiny.music.ui.liquid.home.JumpBackInSheet
import com.shiny.music.ui.liquid.home.ShowcaseHeroSkeleton
import com.shiny.music.ui.liquid.home.HomeAmbience
import com.shiny.music.ui.liquid.home.HomeHeroState
import com.shiny.music.ui.liquid.home.rememberReveal
import com.shiny.music.ui.liquid.home.MoreFromArtistShelf
import com.shiny.music.ui.liquid.home.MoreLikeShelf
import com.shiny.music.ui.liquid.home.OfflineNotice
import com.shiny.music.ui.liquid.home.PickArtistsCard
import com.shiny.music.ui.liquid.home.PinnedShelf
import com.shiny.music.ui.liquid.home.QuietStart
import com.shiny.music.ui.liquid.home.RecentArtistsShelf
import com.shiny.music.ui.liquid.home.RecentlyPlayedShelf
import com.shiny.music.ui.liquid.home.RecommendationStyleSheet
import com.shiny.music.ui.liquid.home.RotationGrid
import com.shiny.music.ui.liquid.home.ShortcutsRow
import com.shiny.music.ui.liquid.home.SpotifyShelf
import com.shiny.music.ui.liquid.home.YouTubeShelf
import com.shiny.music.ui.liquid.rememberLiquidActions
import com.shiny.music.ui.liquid.rememberListState
import com.shiny.music.ui.liquid.statusBarHeight
import com.shiny.music.ui.liquid.subtitleText
import com.shiny.music.ui.theme.pressScale
import com.shiny.music.ui.utils.resize
import com.shiny.music.utils.PerfTrace
import com.shiny.music.ui.liquid.customize.HomeLayoutPrefs
import com.shiny.music.ui.liquid.customize.HomePart
import com.shiny.music.ui.liquid.customize.homePart
import com.shiny.music.utils.rememberPreference
import com.shiny.music.viewmodels.HomeViewModel
import kotlinx.coroutines.delay

private const val IMPRESSION_DELAY_MS = 1_000L

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiquidHomeScreen(
    navController: NavController,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val actions = rememberLiquidActions(navController) ?: return
    val menuState = LocalMenuState.current
    val playerConnection = actions.playerConnection
    val isPlaying by playerConnection.isPlaying.collectAsState()
    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()
    val queueTitle by playerConnection.queueTitle.collectAsState()

    val feed by viewModel.homeFeed.collectAsState()
    val source by viewModel.live.collectAsState()
    val offline = com.shiny.music.ui.liquid.LocalOffline.current
    val live = remember(source, offline) {
        if (offline == null) source else {
            val history = source.history.filter { it.id in offline.ids }
            com.shiny.music.home.HomeLive(
                lastPlayed = source.lastPlayed?.takeIf { it.id in offline.ids } ?: history.firstOrNull(),
                mostPlayed = offline.songs.take(12),
                history = history,
                forgotten = source.forgotten.filter { it.id in offline.ids },
                localPlaylists = source.localPlaylists.filter { it.id in offline.playlists },
                loaded = offline.ready,
            )
        }
    }
    val accountName by viewModel.accountName.collectAsState()
    LaunchedEffect(playerConnection) { viewModel.attachPlayer(playerConnection) }
    var showJumpBackIn by remember { mutableStateOf(false) }
    val heroCards = rememberHeroCards(live, actions, onOpenJumpBackIn = { showJumpBackIn = true })
    if (showJumpBackIn && live.jumpBackIn.isNotEmpty()) {
        JumpBackInSheet(
            items = live.jumpBackIn,
            actions = actions,
            onDismiss = { showJumpBackIn = false },
        )
    }
    ReportDrawnWhen {
        (feed != null).also { ready -> if (ready) PerfTrace.homeReadyEnd() }
    }
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val accountImageUrl by viewModel.accountImageUrl.collectAsState()
    val cookie by rememberPreference(InnerTubeCookieKey, "")
    val isLoggedIn = remember(cookie) { "SAPISID" in parseCookieString(cookie) }
    val reduceMotion = LocalShinyAppearance.current.transitions == PageTransitions.Instant ||
        !com.shiny.music.ui.liquid.customize.CustomizeLook.animations || !android.animation.ValueAnimator.areAnimatorsEnabled()
    val homeStyle by com.shiny.music.utils.rememberEnumPreference(
        com.shiny.music.ui.liquid.customize.CustomizePrefs.HomeStyle,
        com.shiny.music.ui.liquid.customize.HomeStyle.Hero,
    )

    val changedParts by rememberPreference(HomeLayoutPrefs.changed(homeStyle), emptySet())
    val rawOrder by rememberPreference(HomeLayoutPrefs.order(homeStyle), "")
    val orderedParts = remember(rawOrder, homeStyle) { HomeLayoutPrefs.decodeOrder(rawOrder, homeStyle) }
    val hasCustomOrder = rawOrder.isNotBlank()
    val orderedTop = remember(orderedParts, homeStyle) { HomeLayoutPrefs.topOrder(orderedParts, homeStyle) }
    val picksOrder = remember(orderedParts, homeStyle) { HomeLayoutPrefs.childOrder(orderedParts, HomePart.Picks, homeStyle) }
    val hopInOrder = remember(orderedParts, homeStyle) { HomeLayoutPrefs.childOrder(orderedParts, HomePart.Top, homeStyle) }
    fun shows(part: HomePart) = part.shownWith(changedParts, homeStyle)
    val asShelves = homeStyle != com.shiny.music.ui.liquid.customize.HomeStyle.HopIn
    val database = LocalDatabase.current
    val likedSongs = rememberShelfSongs(asShelves && shows(HomePart.LikedSongs)) { database.latestLikedSongs(ShelfSize) }
    val downloadedSongs = rememberShelfSongs(asShelves && shows(HomePart.Downloads)) { database.latestDownloadedSongs(ShelfSize) }
    val deviceSongs = rememberShelfSongs(asShelves && shows(HomePart.OnDevice)) { database.latestLocalSongs(ShelfSize) }
    val addedSongs = rememberShelfSongs(asShelves && shows(HomePart.RecentlyAdded)) { database.latestLibrarySongs(ShelfSize) }
    val onlineScroll = rememberListState(viewModel.scroll)
    val offlineScroll = rememberLazyListState()
    val listState = if (offline == null) onlineScroll else offlineScroll
    val pullState = rememberPullToRefreshState()
    val heroHeight = com.shiny.music.ui.liquid.home.heroHeight()
    val heroHeightPx = with(LocalDensity.current) { heroHeight.toPx() }
    val hero = remember(listState, homeStyle) { HomeHeroState(listState) }

    val (topPicks, shelves) = remember(feed) { feed?.sections.orEmpty().partition { it.isTopPick } }
    val mix = remember(shelves, offline) {
        shelves.filterIsInstance<HeroMixSection>().firstOrNull()?.let { original ->
            if (offline == null) original else original.copy(songs = original.songs.filter { it.id in offline.ids }, offlineOnly = true)
        }
    }
    val mixCovers = remember(mix) { mix?.barCovers().orEmpty() }
    val listShelves = remember(shelves) { moreLikeLists(shelves.filterNot { it is OfflineNoticeSection || it is HeroMixSection }) }
    val likelyIds = remember(feed) {
        feed?.sections.orEmpty().mapNotNull { section ->
            when (section) {
                is HeroMixSection -> section.songs.firstOrNull()?.id
                is ContinueSection -> section.songs.firstOrNull()?.id
                is RotationSection -> section.songs.firstOrNull()?.song?.id
                else -> null
            }
        }
    }
    LaunchedEffect(likelyIds, offline) {
        if (offline != null) return@LaunchedEffect
        com.shiny.music.playback.PlaybackPrewarm.likely(likelyIds)
    }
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
        isRefreshing = isRefreshing,
        onRefresh = viewModel::refresh,
        state = pullState,
        indicator = { RefreshIndicator(pullState, isRefreshing) },
        modifier = Modifier.fillMaxSize(),
    ) {
        val welcome = LocalFirstListen.current.takeIf { offline == null }
        val firstArtists = welcome?.firstArtists?.collectAsState()?.value.orEmpty()
        val firstSession = firstArtists.isNotEmpty()
        val showTop = shows(HomePart.Top) && !firstSession
        LaunchedEffect(firstSession) {
            if (firstSession) listState.scrollToItem(0)
        }
        val hasShowcaseOverlay = showTop &&
            (!hasCustomOrder || orderedTop.firstOrNull() == HomePart.Top) &&
            homeStyle == com.shiny.music.ui.liquid.customize.HomeStyle.Hero &&
            (heroCards.isNotEmpty() || !live.loaded)
        HomePage(
            state = listState,
            heroHeightPx = heroHeightPx,
            navController = navController,
            heroOverlay = hasShowcaseOverlay,
            behind = { if (showTop) HomeAmbience(hero, listState, reduceMotion) },
            glow = { if (reduceMotion) 1f else hero.glow.value },
            avatar = {
                AccountAvatar(
                    imageUrl = if (isLoggedIn) accountImageUrl else null,
                    onClick = { navController.navigate("hub") },
                )
            },
        ) {
            if (welcome != null && firstArtists.isNotEmpty()) {
                item("first_mix") {
                    Spacer(Modifier.height(statusBarHeight() + 62.dp))
                    FirstListenMix(welcome, firstArtists, actions)
                }
            }
            if (!firstSession && feed == null && !live.loaded && live.categories.isEmpty() && heroCards.isEmpty() && live.mostPlayed.isEmpty() && live.history.isEmpty()) {
                item(key = "skeleton_hero", contentType = "skeleton_hero") {
                    if (homeStyle == com.shiny.music.ui.liquid.customize.HomeStyle.Hero) {
                        ShowcaseHeroSkeleton()
                    } else {
                        HeroSkeleton()
                    }
                }
                item(key = "skeleton_shelf", contentType = "skeleton") { SkeletonShelf(tile = 156.dp) }
                return@HomePage
            }

            if (offline == null && OfflineNoticeSection in shelves) {
                item(key = OfflineNoticeSection.key, contentType = "offline") {
                    HomeItem(reduceMotion, OfflineNoticeSection.key, viewModel.revealed) { OfflineNotice() }
                }
            }

            val activeId = mediaMetadata?.id
            val feedShortcuts = shelves.filterIsInstance<ShortcutsSection>().firstOrNull() ?: feed?.sections.orEmpty().filterIsInstance<ShortcutsSection>().firstOrNull()
            val shortcuts = hopInTiles(feedShortcuts?.tiles.orEmpty(), hopInOrder, ::shows).takeIf { it.isNotEmpty() }?.let(::ShortcutsSection)
            val compactTop = showTop && when (homeStyle) {
                com.shiny.music.ui.liquid.customize.HomeStyle.ListenNow -> (mix?.songs.orEmpty() + live.mostPlayed + live.history).isNotEmpty()
                com.shiny.music.ui.liquid.customize.HomeStyle.HopIn -> shortcuts != null
                com.shiny.music.ui.liquid.customize.HomeStyle.Hero -> false
            }
            val showcase = showTop && homeStyle == com.shiny.music.ui.liquid.customize.HomeStyle.Hero
            val heroShown = showcase && heroCards.isNotEmpty()
            val heroLoading = showcase && !heroShown && !live.loaded
            val topBlockShown = firstSession || compactTop || heroShown || heroLoading

            fun renderTopSection() {
                if (compactTop) {
                    item(key = "home_top_${homeStyle.name}", contentType = "home_top") {
                        HomeItem(reduceMotion, "home_top_${homeStyle.name}", viewModel.revealed) {
                            if (homeStyle == com.shiny.music.ui.liquid.customize.HomeStyle.ListenNow) {
                                com.shiny.music.ui.liquid.home.ListenNowTop(
                                    title = homeStyle.title,
                                    hero = hero,
                                    reduceMotion = reduceMotion,
                                    mix = mix?.songs.orEmpty(),
                                    fallback = live.mostPlayed + live.history,
                                    activeId = activeId,
                                    playing = isPlaying,
                                    actions = actions,
                                )
                            } else if (shortcuts != null) {
                                com.shiny.music.ui.liquid.home.HopInTop(
                                    title = homeStyle.title,
                                    hero = hero,
                                    reduceMotion = reduceMotion,
                                    section = shortcuts,
                                    playingId = activeId.takeIf { isPlaying },
                                    glowFrom = mediaMetadata?.thumbnailUrl ?: live.lastPlayed?.thumbnailUrl
                                        ?: mixCovers.firstOrNull() ?: live.history.firstOrNull()?.thumbnailUrl,
                                    actions = actions,
                                )
                            }
                        }
                    }
                } else if (heroShown) {
                    item(key = "hero", contentType = "hero") {
                        HomeItem(reduceMotion, "hero", viewModel.revealed) {
                            val heroProgress = {
                                val info = listState.layoutInfo
                                val item = info.visibleItemsInfo.firstOrNull { it.key == "hero" }
                                if (item == null) 1f else (-item.offset / heroHeightPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
                            }
                            HeroCarousel(
                                modifier = if (reduceMotion) Modifier else Modifier.heroScrollAway(heroProgress),
                                scrollProgress = heroProgress,
                                hero = hero,
                                cards = heroCards,
                                activeId = activeId,
                                isPlaying = isPlaying,
                                reduceMotion = reduceMotion,
                                actions = actions,
                            )
                        }
                    }
                } else if (heroLoading) {
                    item(key = "skeleton_hero_wait", contentType = "skeleton_hero") { ShowcaseHeroSkeleton() }
                }
            }

            fun block(key: String, content: @Composable () -> Unit) {
                item(key = key, contentType = key) {
                    HomeItem(reduceMotion, key, viewModel.revealed) { content() }
                }
            }

            val byCategoryOrder = picksOrder.withIndex().associate { (i, part) -> part to i }
            val newReleases = live.categories.firstOrNull { it.kind.homePart() == HomePart.NewFromArtists }
            fun releases() {
                if (newReleases != null && shows(HomePart.NewFromArtists)) {
                    block("new_from_artists") { RecommendationShelf(newReleases, activeId, actions) }
                }
            }
            val cats = if (shows(HomePart.Picks)) {
                live.categories
                    .filter { it.kind.homePart() != HomePart.NewFromArtists && shows(it.kind.homePart()) }
                    .sortedBy { byCategoryOrder[it.kind.homePart()] ?: Int.MAX_VALUE }
            } else {
                emptyList()
            }
            var next = 0
            fun picks(count: Int = 1) = repeat(count) {
                val row = cats.getOrNull(next) ?: return@repeat
                next++
                item(key = row.key, contentType = "rec") {
                    HomeItem(reduceMotion, row.key, viewModel.revealed) { RecommendationShelf(row, activeId, actions) }
                }
            }

            if (offline != null) {
                if (!topBlockShown) item("home_top_space") { Spacer(Modifier.height(statusBarHeight() + 46.dp)) }
                renderTopSection()
                if (offline.ready && offline.songs.isEmpty()) block("offline_empty") { QuietStart(false) }
                if (offline.songs.isNotEmpty()) {
                    val recent = live.history.take(ShelfSize)
                    if (recent.isNotEmpty() && shows(HomePart.RecentlyPlayed)) block("offline_continue") {
                        LibrarySongShelf("Continue listening", recent, "offline_music", androidx.compose.material.icons.Icons.Rounded.LibraryAdd, activeId, actions)
                    }
                    block("available_here") {
                        LibrarySongShelf("Available offline", offline.songs.take(ShelfSize), "offline_music",
                            androidx.compose.material.icons.Icons.Rounded.DownloadDone, activeId, actions)
                    }
                    if (live.forgotten.isNotEmpty() && shows(HomePart.DontForget)) block("dont_forget") {
                        ForgottenShelf(live.forgotten, activeId, actions)
                    }
                    if (live.localPlaylists.isNotEmpty() && shows(HomePart.Playlists)) block("your_playlists") {
                        YourPlaylistsShelf(accountName.orEmpty(), accountImageUrl, emptyList(), live.localPlaylists, actions)
                    }
                    if (offline.downloads.isNotEmpty() && shows(HomePart.Downloads)) block("lib_downloads") {
                        LibrarySongShelf(stringResource(R.string.home_tile_downloads), offline.savedSongs.take(ShelfSize),
                            "auto_playlist/downloaded", androidx.compose.material.icons.Icons.Rounded.DownloadDone, activeId, actions)
                    }
                    if (offline.songs.any { it.song.isLocal } && shows(HomePart.OnDevice)) block("lib_device") {
                        LibrarySongShelf(stringResource(R.string.liquid_local_files), offline.deviceSongs.take(ShelfSize),
                            "local_songs", androidx.compose.material.icons.Icons.Rounded.PhoneAndroid, activeId, actions)
                    }
                }
            } else if (hasCustomOrder) {
                if (!firstSession && (orderedTop.firstOrNull() != HomePart.Top || !topBlockShown)) {
                    item(key = "home_top_space", contentType = "home_top_space") {
                        Spacer(Modifier.height(statusBarHeight() + 46.dp))
                    }
                }
                val startHere = shelves.filterIsInstance<StartHereSection>().firstOrNull()?.takeIf { !firstSession && cats.isEmpty() && newReleases == null && !heroShown && live.history.isEmpty() && live.mostPlayed.isEmpty() }
                val showPickArtists = !firstSession && shelves.any { it is PickArtistsSection }
                var startInjected = false
                fun emitStarterIfPending() {
                    if (startInjected) return
                    startInjected = true
                    startHere?.let { start -> block("start_here") { QuietStart(start.online) } }
                    if (showPickArtists) {
                        block("pick_artists") {
                            PickArtistsCard(
                                onPick = { navController.navigate("settings/recommendations/artists") },
                                onDismiss = viewModel::dismissPickArtists,
                            )
                        }
                    }
                }
                if (orderedTop.firstOrNull() != HomePart.Top || !topBlockShown) emitStarterIfPending()
                orderedTop.forEach { part ->
                    when (part) {
                        HomePart.Top -> {
                            renderTopSection()
                            emitStarterIfPending()
                        }
                        HomePart.LikedSongs -> likedSongs?.takeIf { it.isNotEmpty() }?.let { songs -> block("lib_liked") { LibrarySongShelf(stringResource(R.string.liquid_liked_songs), songs, "auto_playlist/liked", androidx.compose.material.icons.Icons.Rounded.Favorite, activeId, actions) } }
                        HomePart.RecentlyAdded -> addedSongs?.takeIf { it.isNotEmpty() }?.let { songs -> block("lib_added") { LibrarySongShelf(stringResource(R.string.liquid_recently_added), songs, "recently_added", androidx.compose.material.icons.Icons.Rounded.LibraryAdd, activeId, actions) } }
                        HomePart.Downloads -> downloadedSongs?.takeIf { it.isNotEmpty() }?.let { songs -> block("lib_downloads") { LibrarySongShelf(stringResource(R.string.home_tile_downloads), songs, "auto_playlist/downloaded", androidx.compose.material.icons.Icons.Rounded.DownloadDone, activeId, actions) } }
                        HomePart.OnDevice -> deviceSongs?.takeIf { it.isNotEmpty() }?.let { songs -> block("lib_device") { LibrarySongShelf(stringResource(R.string.liquid_local_files), songs, "local_songs", androidx.compose.material.icons.Icons.Rounded.PhoneAndroid, activeId, actions) } }
                        HomePart.RecentlyPlayed -> shelves.filterIsInstance<LatelySection>().firstOrNull()?.takeIf { shows(HomePart.RecentlyPlayed) }?.let { lately ->
                            block("recently_played") { RecentlyPlayedShelf(lately, actions) }
                        }
                        HomePart.MostPlayed -> if (shows(HomePart.MostPlayed) && live.mostPlayed.isNotEmpty()) block("most_played") { MostPlayedShelf(live.mostPlayed, activeId, actions) }
                        HomePart.Picks -> picks(cats.size)
                        HomePart.NewFromArtists -> releases()
                        HomePart.Community -> if (shows(HomePart.Community) && live.community.isNotEmpty()) block("community") { CommunityShelf(live.community, actions) }
                        HomePart.JumpBackIn -> if (shows(HomePart.JumpBackIn) && live.jumpBackIn.isNotEmpty()) block("jump_back_in") { JumpBackInShelf(live.jumpBackIn, activeId, actions) }
                        HomePart.History -> if (shows(HomePart.History) && live.history.isNotEmpty()) block("history") { HistoryRows(live.history, activeId, actions) }
                        HomePart.Artists -> if (shows(HomePart.Artists) && live.artistGroups.isNotEmpty()) block("artist_list") { ArtistListShelf(live.artistGroups, actions) }
                        HomePart.Playlists -> if (shows(HomePart.Playlists) && (live.accountPlaylists.isNotEmpty() || live.localPlaylists.isNotEmpty())) {
                            block("your_playlists") {
                                YourPlaylistsShelf(
                                    accountName = if (isLoggedIn) accountName else stringResource(R.string.home_guest),
                                    accountImage = if (isLoggedIn) accountImageUrl else null,
                                    online = live.accountPlaylists,
                                    local = live.localPlaylists,
                                    actions = actions,
                                )
                            }
                        }
                        HomePart.DontForget -> if (shows(HomePart.DontForget) && live.forgotten.isNotEmpty()) block("dont_forget") { ForgottenShelf(live.forgotten, activeId, actions) }
                        HomePart.YouTube -> if (shows(HomePart.YouTube)) {
                            live.shelves.forEachIndexed { index, shelf -> block("yt_${index}_${shelf.title}") { YouTubeShelfRow(shelf, activeId, actions) } }
                        }
                        HomePart.Hits -> if (shows(HomePart.Hits) && live.hits.isNotEmpty()) block("all_time_hits") { HitsShelf(live.hits, activeId, actions) }
                        HomePart.BecauseYouLike, HomePart.MoreLike, HomePart.BecauseYouListen, HomePart.TrySomethingNew -> Unit
                    }
                }
            } else {
                if (!topBlockShown) {
                    item(key = "home_top_space", contentType = "home_top_space") {
                        Spacer(Modifier.height(statusBarHeight() + 46.dp))
                    }
                }
                renderTopSection()
                shelves.filterIsInstance<StartHereSection>().firstOrNull()?.takeIf { !firstSession && cats.isEmpty() && newReleases == null && !heroShown && live.history.isEmpty() && live.mostPlayed.isEmpty() }?.let { start ->
                    block("start_here") { QuietStart(start.online) }
                }
                if (!firstSession && shelves.any { it is PickArtistsSection }) {
                    block("pick_artists") {
                        PickArtistsCard(
                            onPick = { navController.navigate("settings/recommendations/artists") },
                            onDismiss = viewModel::dismissPickArtists,
                        )
                    }
                }
                shelves.filterIsInstance<LatelySection>().firstOrNull()?.takeIf { shows(HomePart.RecentlyPlayed) }?.let { lately ->
                    block("recently_played") { RecentlyPlayedShelf(lately, actions) }
                }
                releases()
                picks()
                if (shows(HomePart.MostPlayed) && live.mostPlayed.isNotEmpty()) block("most_played") { MostPlayedShelf(live.mostPlayed, activeId, actions) }
                picks()
                likedSongs?.takeIf { it.isNotEmpty() }?.let { songs -> block("lib_liked") { LibrarySongShelf(stringResource(R.string.liquid_liked_songs), songs, "auto_playlist/liked", androidx.compose.material.icons.Icons.Rounded.Favorite, activeId, actions) } }
                addedSongs?.takeIf { it.isNotEmpty() }?.let { songs -> block("lib_added") { LibrarySongShelf(stringResource(R.string.liquid_recently_added), songs, "recently_added", androidx.compose.material.icons.Icons.Rounded.LibraryAdd, activeId, actions) } }
                downloadedSongs?.takeIf { it.isNotEmpty() }?.let { songs -> block("lib_downloads") { LibrarySongShelf(stringResource(R.string.home_tile_downloads), songs, "auto_playlist/downloaded", androidx.compose.material.icons.Icons.Rounded.DownloadDone, activeId, actions) } }
                deviceSongs?.takeIf { it.isNotEmpty() }?.let { songs -> block("lib_device") { LibrarySongShelf(stringResource(R.string.liquid_local_files), songs, "local_songs", androidx.compose.material.icons.Icons.Rounded.PhoneAndroid, activeId, actions) } }
                if (shows(HomePart.Community) && live.community.isNotEmpty()) block("community") { CommunityShelf(live.community, actions) }
                if (shows(HomePart.JumpBackIn) && live.jumpBackIn.isNotEmpty()) block("jump_back_in") { JumpBackInShelf(live.jumpBackIn, activeId, actions) }
                if (shows(HomePart.History) && live.history.isNotEmpty()) block("history") { HistoryRows(live.history, activeId, actions) }
                picks()
                if (shows(HomePart.Artists) && live.artistGroups.isNotEmpty()) block("artist_list") { ArtistListShelf(live.artistGroups, actions) }
                picks()
                if (shows(HomePart.DontForget) && live.forgotten.isNotEmpty()) block("dont_forget") { ForgottenShelf(live.forgotten, activeId, actions) }
                picks()
                if (shows(HomePart.Playlists) && (live.accountPlaylists.isNotEmpty() || live.localPlaylists.isNotEmpty())) {
                    block("your_playlists") {
                        YourPlaylistsShelf(
                            accountName = if (isLoggedIn) accountName else stringResource(R.string.home_guest),
                            accountImage = if (isLoggedIn) accountImageUrl else null,
                            online = live.accountPlaylists,
                            local = live.localPlaylists,
                            actions = actions,
                        )
                    }
                }
                picks()
                picks(cats.size)
                live.shelves.firstOrNull()?.takeIf { shows(HomePart.YouTube) }?.let { first -> block("yt_0_${first.title}") { YouTubeShelfRow(first, activeId, actions) } }
                if (shows(HomePart.Hits) && live.hits.isNotEmpty()) block("all_time_hits") { HitsShelf(live.hits, activeId, actions) }
                live.shelves.drop(1).takeIf { shows(HomePart.YouTube) }.orEmpty().forEachIndexed { index, shelf -> block("yt_${index + 1}_${shelf.title}") { YouTubeShelfRow(shelf, activeId, actions) } }
            }

            item(key = "home_footer") { Spacer(Modifier.height(20.dp)) }
        }
    }
}

private const val ShelfSize = 20

@Composable
private fun rememberShelfSongs(enabled: Boolean, query: () -> kotlinx.coroutines.flow.Flow<List<com.shiny.music.db.entities.Song>>): List<com.shiny.music.db.entities.Song>? {
    val flow = remember(enabled) { if (enabled) query() else kotlinx.coroutines.flow.flowOf(null) }
    return flow.collectAsState(initial = null).value
}

private fun hopInTiles(
    base: List<com.shiny.music.home.LatelyTile>,
    order: List<HomePart>,
    shows: (HomePart) -> Boolean,
): List<com.shiny.music.home.LatelyTile> {
    val tileForPart = mapOf(
        HomePart.LikedSongs to (base.firstOrNull { it is com.shiny.music.home.LikedTile } ?: com.shiny.music.home.LikedTile(0)),
        HomePart.Downloads to (base.firstOrNull { it is com.shiny.music.home.DownloadsTile } ?: com.shiny.music.home.DownloadsTile(0)),
        HomePart.OnDevice to (base.firstOrNull { it is com.shiny.music.home.DeviceTile } ?: com.shiny.music.home.DeviceTile(0)),
        HomePart.RecentlyAdded to (base.firstOrNull { it is com.shiny.music.home.RecentlyAddedTile } ?: com.shiny.music.home.RecentlyAddedTile()),
        HomePart.History to (base.firstOrNull { it is com.shiny.music.home.HistoryTile } ?: com.shiny.music.home.HistoryTile()),
    )
    val orderedLibrary = (order + tileForPart.keys).distinct()
    val kept = orderedLibrary.mapNotNull { part -> tileForPart[part]?.takeIf { shows(part) } }
    val others = base.filter { tile -> tileForPart.values.none { it::class == tile::class } }
    return kept + others
}

@Composable
private fun NoteShown(section: HomeSection, viewModel: HomeViewModel) {
    LaunchedEffect(section) {
        delay(IMPRESSION_DELAY_MS)
        viewModel.noteShown(section)
    }
}

@Composable
private fun LazyItemScope.HomeItem(reduceMotion: Boolean, key: String, revealed: MutableSet<String>, content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .then(rememberReveal(key, revealed, reduceMotion))
            .then(
                if (reduceMotion) {
                    Modifier
                } else {
                    Modifier.animateItem(
                        fadeInSpec = spring(stiffness = 300f),
                        placementSpec = spring(dampingRatio = 0.9f, stiffness = 380f),
                        fadeOutSpec = spring(stiffness = 600f),
                    )
                }
            ),
    ) { content() }
}

@Composable
private fun HomeShelf(
    section: HomeSection,
    asList: Boolean,
    actions: LiquidActions,
    activeId: String?,
    isPlaying: Boolean,
    onPlayedDiscovery: () -> Unit,
    onPickArtists: () -> Unit,
    onDismissPickArtists: () -> Unit,
) {
    when (section) {
        is StartHereSection -> QuietStart(section.online)
        is ShortcutsSection -> ShortcutsRow(section, actions)
        is PinnedSection -> PinnedShelf(section, actions)
        is RecentArtistsSection -> RecentArtistsShelf(section, actions)
        is LatelySection -> RecentlyPlayedShelf(section, actions)
        is ContinueSection -> ContinueShelf(section, activeId, actions)
        is RotationSection -> RotationGrid(section, activeId, isPlaying, actions)
        is DiscoverSection -> DiscoverShelf(section, activeId, actions, onPlayedDiscovery)
        is MoreLikeSection -> MoreLikeShelf(section, asList, activeId, isPlaying, actions, onPlayedDiscovery)
        is DeepDiveSection -> MoreFromArtistShelf(section, actions)
        is SpotifySection -> SpotifyShelf(section, actions)
        is YouTubeSection -> YouTubeShelf(section, actions)
        is RecommendationRowSection -> RecommendationShelf(section, activeId, actions)
        is HistorySection -> HistoryShelf(section, activeId, actions)
        is ArtistListSection -> Unit
        PickArtistsSection -> PickArtistsCard(onPick = onPickArtists, onDismiss = onDismissPickArtists)
        else -> Unit
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun AccountAvatar(imageUrl: String?, onClick: () -> Unit) {
    val colors = Liquid.colors
    val interaction = remember { MutableInteractionSource() }
    val label = stringResource(R.string.settings)
    Box(
        modifier = Modifier
            .size(36.dp)
            .pressScale(interaction, 0.9f)
            .clip(CircleShape)
            .background(colors.gray5)
            .combinedClickable(interactionSource = interaction, indication = null, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        if (imageUrl != null) {
            Artwork(model = imageUrl, shape = CircleShape, modifier = Modifier.fillMaxSize(), placeholder = Icons.Rounded.Person)
        } else {
            Icon(Icons.Rounded.Person, null, tint = colors.gray, modifier = Modifier.size(24.dp))
        }
    }
}

@Composable
internal fun YouTubeTile(
    item: YTItem,
    actions: LiquidActions,
    isActive: Boolean = false,
    width: androidx.compose.ui.unit.Dp = 164.dp,
) {
    com.shiny.music.ui.liquid.home.HomeCard(
        songId = (item as? com.music.innertube.models.SongItem)?.id,
        title = item.title,
        subtitle = item.subtitleText(),
        artwork = item.thumbnail?.resize(544, 544),
        circular = item is ArtistItem,
        width = width,
        onClick = { actions.open(item) },
        onLongClick = { actions.menu(item) },
        titleColor = if (isActive) Liquid.colors.accent else Liquid.colors.label,
    )
}

@Composable
internal fun LocalTile(item: LocalItem, actions: LiquidActions, width: androidx.compose.ui.unit.Dp = 164.dp) {
    com.shiny.music.ui.liquid.home.HomeCard(
        songId = (item as? com.shiny.music.db.entities.Song)?.id,
        title = item.title,
        subtitle = item.subtitleText(),
        artwork = when (item) {
            is Playlist -> item.thumbnails.firstOrNull()
            else -> item.thumbnailUrl?.resize(544, 544)
        },
        circular = item is Artist,
        width = width,
        onClick = { actions.open(item) },
        onLongClick = { actions.menu(item) },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BoxScope.RefreshIndicator(state: PullToRefreshState, refreshing: Boolean) {
    val top = statusBarHeight()
    Box(
        Modifier
            .align(Alignment.TopCenter)
            .padding(top = top + 10.dp)
            .graphicsLayer {
                val f = if (refreshing) 1f else state.distanceFraction.coerceIn(0f, 1f)
                alpha = f
                val s = 0.6f + 0.4f * f
                scaleX = s
                scaleY = s
            },
    ) {
        // An invisible infinite spinner would still redraw the window sixty times a second.
        if (refreshing || state.distanceFraction > 0f) ActivityIndicator(size = 28.dp)
    }
}
