package com.shiny.music.ui.liquid.screens

import com.shiny.music.models.toMediaMetadata

import androidx.compose.foundation.horizontalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.semantics.Role
import com.shiny.music.constants.DataSaverEnabledKey
import com.shiny.music.ui.liquid.artworkMotion
import com.shiny.music.ui.liquid.artworkHue
import com.shiny.music.ui.liquid.rememberArtworkPalette
import com.shiny.music.ui.liquid.rememberArtworkTones
import com.shiny.music.ui.liquid.NeutralTones
import com.shiny.music.ui.liquid.library.LocalLibraryLighting
import com.shiny.music.ui.liquid.library.rememberLibraryLighting
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.FilterList
import com.shiny.music.ui.liquid.library.LibrarySearchField
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.unit.Dp
import com.shiny.music.ui.liquid.prewarmOnTouch
import com.shiny.music.ui.liquid.ExplicitBadge
import com.shiny.music.ui.liquid.library.libraryReveal
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.music.innertube.models.AlbumItem
import com.music.innertube.models.PlaylistItem
import com.shiny.music.ui.liquid.library.LibraryScaffold
import com.shiny.music.ui.liquid.library.LibraryAvatar
import com.shiny.music.ui.liquid.library.LibraryChips
import com.music.innertube.utils.parseCookieString
import com.shiny.music.constants.InnerTubeCookieKey
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.produceState
import kotlinx.coroutines.flow.first
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NorthWest
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.alpha
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import com.music.innertube.YouTube
import com.music.innertube.models.ArtistItem
import com.music.innertube.models.SongItem
import com.music.innertube.models.WatchEndpoint
import com.music.innertube.models.YTItem
import com.music.innertube.utils.YouTubeUrlParser
import com.shiny.music.LocalDatabase
import com.shiny.music.R
import com.shiny.music.constants.PauseSearchHistoryKey
import com.shiny.music.db.entities.Album
import com.shiny.music.db.entities.Artist
import com.shiny.music.db.entities.LocalItem
import com.shiny.music.db.entities.Playlist
import com.shiny.music.db.entities.SearchHistory
import com.shiny.music.db.entities.Song
import com.shiny.music.playback.queues.YouTubeQueue
import com.shiny.music.search.SearchKind
import com.shiny.music.search.SearchShelf
import com.shiny.music.search.searchKind
import com.shiny.music.ui.liquid.Artwork
import com.shiny.music.ui.liquid.EmptyState
import com.shiny.music.ui.liquid.Liquid
import com.shiny.music.ui.liquid.LiquidActions
import com.shiny.music.ui.liquid.LiquidTypography
import com.shiny.music.ui.liquid.PageMargin
import com.shiny.music.ui.liquid.SongRow
import com.shiny.music.ui.liquid.rememberLiquidActions
import com.shiny.music.ui.liquid.rememberRowHighlight
import com.shiny.music.ui.liquid.subtitleText
import com.shiny.music.ui.theme.pressScale
import com.shiny.music.ui.utils.resize
import com.shiny.music.utils.rememberPreference
import com.shiny.music.viewmodels.LocalFilter
import com.shiny.music.viewmodels.LocalSearchResult
import com.shiny.music.viewmodels.LocalSearchViewModel
import com.shiny.music.viewmodels.OnlineSearchSuggestionViewModel
import com.shiny.music.viewmodels.OnlineSearchViewModel
import com.shiny.music.viewmodels.SearchSuggestionViewState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import com.shiny.music.viewmodels.SearchScope

/**
 * Where a search looks.
 *
 * Deliberately *not* a stored preference. Shiny used to keep this choice in DataStore, so a
 * listener who narrowed one search to their library narrowed every search they made
 * afterwards, with nothing on screen to say so. Every search starts at [All].
 */
internal val LocalRecentArt = androidx.compose.runtime.staticCompositionLocalOf {
    androidx.compose.runtime.mutableStateMapOf<String, Pair<String?, Boolean>>()
}

private data class Marks(val saved: Set<String>, val offline: Set<String>)
private val LocalMarks = androidx.compose.runtime.compositionLocalOf { Marks(emptySet(), emptySet()) }

@Composable
private fun searchMarks(): Marks {
    val db = LocalDatabase.current
    val saved by remember(db) { db.librarySongIds() }.collectAsState(initial = emptyList())
    val offline by remember(db) { db.downloadedSongIdsForSearch() }.collectAsState(initial = emptyList())
    return remember(saved, offline) { Marks(saved.toHashSet(), offline.toHashSet()) }
}


/**
 * Search: find something fast, or find something to look for.
 *
 * At rest it shows what was searched before and YouTube's browse catalogue, grouped as
 * YouTube itself groups it. While typing, the listener's own music answers first — it is on
 * the device, so it is instant and certain — then completions, then the catalogue.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LiquidSearchScreen(
    navController: NavController,
    suggestionViewModel: OnlineSearchSuggestionViewModel = hiltViewModel(),
    localViewModel: LocalSearchViewModel = hiltViewModel(),
    discover: com.shiny.music.viewmodels.DiscoverViewModel = hiltViewModel(),
    accountImageUrl: String? = null,
) {
    val actions = rememberLiquidActions(navController) ?: return
    val database = LocalDatabase.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    val mediaMetadata by actions.playerConnection.mediaMetadata.collectAsState()
    val isPlaying by actions.playerConnection.isPlaying.collectAsState()

    var query by rememberSaveable { mutableStateOf("") }

    var preferredScope by rememberSaveable { mutableStateOf(SearchScope.All) }
    val offline = com.shiny.music.ui.liquid.LocalOffline.current
    val searchScope = if (offline == null) preferredScope else SearchScope.Library
    val pauseHistory by rememberPreference(PauseSearchHistoryKey, false)
    val viewState by suggestionViewModel.viewState.collectAsState()
    val local by localViewModel.result.collectAsState()
    val charts by discover.charts.collectAsState()
    val recentArt = LocalRecentArt.current
    LaunchedEffect(pauseHistory) { if (pauseHistory) recentArt.clear() }

    LaunchedEffect(query, searchScope) {
        suggestionViewModel.query.value = if (searchScope == SearchScope.Library) "" else query
        localViewModel.query.value = if (!searchScope.local) "" else query
    }
    LaunchedEffect(searchScope) {
        localViewModel.wide.value = searchScope == SearchScope.Library
    }

    val preview = LocalSearchPreview.current
    var previous by remember(searchScope) { mutableStateOf<SearchSuggestionViewState?>(null) }
    val pending = searchScope.online && (viewState.term != query || viewState.loading)
    val retained = previous?.takeIf { pending && relatedSearch(it.term, query) }
    val visibleSuggestions = if (pending) retained ?: SearchSuggestionViewState(loading = true) else viewState
    LaunchedEffect(query, viewState, searchScope) {
        if (query.isBlank() || searchScope == SearchScope.Library) previous = null
        else if (!pending) previous = viewState.takeIf { !it.failed && it.items.isNotEmpty() }
        else if (retained == null) previous = null
    }

    val submit: (String) -> Unit = { text ->
        val q = text.trim()
        if (q.isNotEmpty()) {
            focusManager.clearFocus()
            keyboard?.hide()
            when (val parsed = if (searchScope == SearchScope.Library) null else YouTubeUrlParser.parse(q)) {
                is YouTubeUrlParser.ParsedUrl.Video ->
                    actions.playerConnection.playQueue(YouTubeQueue(WatchEndpoint(videoId = parsed.id)))

                is YouTubeUrlParser.ParsedUrl.Artist -> navController.navigate("artist/${parsed.id}")
                null -> {
                    val exact = viewState.term == q && !viewState.loading && searchScope.online
                    preview.submit(q, if (exact) viewState.items else emptyList())
                    navController.navigate(searchScope.route(q))
                }
            }
            if (!pauseHistory) {
                scope.launch(Dispatchers.IO) { database.query { insert(SearchHistory(query = q)) } }
            }
        }
    }

    val searchFlight = LocalSearchFlight.current
    val typing = query.isNotBlank()

    val listState = rememberLazyListState()
    var lastTerm by rememberSaveable { mutableStateOf(query) }
    LaunchedEffect(query, searchScope) {
        if (query != lastTerm) listState.scrollToItem(0)
        lastTerm = query
    }
    val cookie by rememberPreference(InnerTubeCookieKey, "")
    val loggedIn = remember(cookie) { "SAPISID" in parseCookieString(cookie) }
    var active by rememberSaveable { mutableStateOf(false) }
    val engaged = active || typing
    val reveal = remember { Animatable(1f) }
    val seen = remember { booleanArrayOf(engaged) }
    val motion = artworkMotion()
    LaunchedEffect(engaged, motion) {
        if (!motion) reveal.snapTo(1f)
        if (seen[0] == engaged) return@LaunchedEffect
        seen[0] = engaged
        listState.scrollToItem(0)
        if (motion) {
            reveal.snapTo(0f)
            reveal.animateTo(1f, tween(190))
        }
    }
    val progress = { reveal.value }

    // back steps out of typing before it leaves the page
    BackHandler(enabled = active && !typing) {
        active = false
        focusManager.clearFocus()
    }

    val saver by rememberPreference(DataSaverEnabledKey, false)
    val lastCover = if (pauseHistory || typing) null else viewState.history.firstOrNull()?.let { recentArt[it.query]?.first }
    if (!engaged && !saver && searchScope.online) {
        androidx.compose.runtime.DisposableEffect(discover) {
            val viewer = Any()
            discover.setVisible(viewer, true)
            onDispose { discover.setVisible(viewer, false) }
        }
    }
    val lighting = rememberLibraryLighting(lastCover ?: charts?.songs?.entries?.firstOrNull()?.artwork, saver || engaged)
    CompositionLocalProvider(LocalLibraryLighting provides lighting, LocalMarks provides searchMarks()) {
        LibraryScaffold(
            title = stringResource(R.string.liquid_search),
            state = listState,
            query = query,
            onQueryChange = { query = it },
            placeholder = stringResource(R.string.liquid_search_placeholder),
            onSearch = submit,
            scrollToTopSignal = navController,
            collapsed = engaged,
            fieldModifier = Modifier.onGloballyPositioned { coordinates -> searchFlight?.field = coordinates.boundsInWindow() },
            compactSearch = true,
            focusRequester = focusRequester,
            onFieldFocus = { if (it) active = true },
            avatar = if (engaged) null else ({
                LibraryAvatar(
                    imageUrl = if (loggedIn) accountImageUrl else null,
                    onClick = { navController.navigate("hub") },
                )
            }),
            fieldLeading = if (engaged) {
                {
                    RowGlyph(Icons.AutoMirrored.Rounded.ArrowBack, size = 20.dp) {
                        query = ""
                        active = false
                        focusManager.clearFocus()
                        keyboard?.hide()
                    }
                }
            } else {
                null
            },
            fieldTrailing = {
                Box(
                    Modifier
                        .size(44.dp)
                        .combinedClickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { navController.navigate("recognition") },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Mic, stringResource(R.string.recognition), tint = Liquid.colors.secondaryLabel, modifier = Modifier.size(20.dp))
                }
            },
        ) {
            when {
                typing -> typeaheadContent(
                    query = query,
                    searchScope = searchScope,
                    onScope = { preferredScope = it; listState.requestScrollToItem(0) },
                    viewState = visibleSuggestions,
                    pending = pending,
                    retry = suggestionViewModel::retry,
                    local = local,
                    actions = actions,
                    activeId = mediaMetadata?.id,
                    isPlaying = isPlaying,
                    onSubmit = submit,
                    onFill = { query = it },
                    reveal = progress,
                )
                active && !pauseHistory && viewState.history.isNotEmpty() -> historyContent(
                    history = viewState.history,
                    reveal = progress,
                    onSubmit = submit,
                    onFill = { query = it },
                    onDelete = { h -> recentArt.remove(h.query); scope.launch(Dispatchers.IO) { database.query { delete(h) } } },
                    onClear = { recentArt.clear(); scope.launch(Dispatchers.IO) { database.query { clearSearchHistory() } } },
                )
                offline != null -> item("offline_library") {
                    if (offline.songs.isEmpty()) {
                        if (offline.ready) com.shiny.music.ui.liquid.home.QuietStart(false)
                    } else com.shiny.music.ui.liquid.home.LibrarySongShelf(
                        "Available offline", offline.songs.take(16), "offline_music",
                        Icons.Rounded.DownloadDone, mediaMetadata?.id, actions)
                }
                else -> restingContent(
                    history = if (pauseHistory) emptyList() else viewState.history,
                    trends = if (searchScope == SearchScope.Library) emptyList() else charts?.songs?.entries.orEmpty().take(5),
                    artistQueries = viewState.history.filter { recentArt[it.query]?.second == true }.take(6),
                    onSubmit = submit,
                    onDeleteHistory = { h -> recentArt.remove(h.query); scope.launch(Dispatchers.IO) { database.query { delete(h) } } },
                    onClearHistory = { recentArt.clear(); scope.launch(Dispatchers.IO) { database.query { clearSearchHistory() } } },
                    onBrowse = { navController.navigate("mood_and_genres") },
                )
            }
        }
    }
}

private fun LazyListScope.historyContent(
    history: List<SearchHistory>,
    reveal: () -> Float,
    onSubmit: (String) -> Unit,
    onFill: (String) -> Unit,
    onDelete: (SearchHistory) -> Unit,
    onClear: () -> Unit,
) {
    if (history.isEmpty()) return
    item(key = "history_header") {
        SearchHeader(
            title = stringResource(R.string.liquid_recent_searches),
            modifier = Modifier.libraryReveal(reveal, 0),
            trailing = {
                Text(
                    stringResource(R.string.liquid_clear),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Liquid.colors.accent,
                    modifier = Modifier.combinedClickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onClear,
                    ),
                )
            },
        )
    }
    items(history.take(12), key = { "h_${it.id}_${it.query}" }) { h ->
        HistoryRow(
            text = h.query,
            onClick = { onSubmit(h.query) },
            onDelete = { onDelete(h) },
            onFill = { onFill(h.query) },
            modifier = Modifier.libraryReveal(reveal, 1),
        )
    }
}

/** Recent searches, then the catalogue to browse. Two sections, each earning its place. */
private fun LazyListScope.restingContent(
    history: List<SearchHistory>,
    trends: List<com.shiny.music.discover.ChartEntry>,
    artistQueries: List<SearchHistory>,
    onSubmit: (String) -> Unit,
    onDeleteHistory: (SearchHistory) -> Unit,
    onClearHistory: () -> Unit,
    onBrowse: () -> Unit,
) {
    item("moods") { BrowseMoodsLink(onBrowse) }
    val otherHistory = history.filterNot { it in artistQueries }
    if (history.isNotEmpty()) {
        item("recent_strip") {
            val database = LocalDatabase.current
            val recentArt = LocalRecentArt.current
            SearchHeader(stringResource(R.string.liquid_recent_searches), ruleAbove = false, trailing = {
                Text(stringResource(R.string.liquid_clear), color = Liquid.colors.secondaryLabel,
                    modifier = Modifier.clickable(onClick = onClearHistory).padding(vertical = 12.dp))
            })
            if (otherHistory.isNotEmpty()) LazyRow(contentPadding = PaddingValues(horizontal = PageMargin), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                items(otherHistory.take(10), key = { it.id }) { entry ->
                    val art by produceState<Pair<String?, Boolean>?>(recentArt[entry.query], entry.query, recentArt[entry.query]) {
                        val cached = recentArt[entry.query]
                        if (cached != null) {
                            value = cached
                            return@produceState
                        }
                        val artist = database.searchArtists(entry.query, 1).first().firstOrNull()
                        val song = if (artist == null) database.searchSongs(entry.query, 1).first().firstOrNull() else null
                        value = (artist?.thumbnailUrl ?: song?.thumbnailUrl) to (artist != null)
                    }
                    val press = remember { MutableInteractionSource() }
                    Column(Modifier.width(104.dp).pressScale(press, 0.97f).combinedClickable(
                        interactionSource = press, indication = null,
                        onClick = { onSubmit(entry.query) }, onLongClick = { onDeleteHistory(entry) },
                    ), horizontalAlignment = Alignment.CenterHorizontally) {
                        Artwork(art?.first?.resize(320, 320), Modifier.size(104.dp),
                            shape = if (art?.second == true) CircleShape else RoundedCornerShape(16.dp),
                            dissolve = true, placeholderContent = {
                                Text(entry.query.take(1).uppercase(), Modifier.align(Alignment.Center), color = Liquid.colors.secondaryLabel, fontSize = 26.sp)
                            })
                        Text(entry.query, Modifier.padding(top = 8.dp), color = Liquid.colors.label,
                            fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
    if (artistQueries.isNotEmpty()) item("recent_artists") {
        SearchHeader(stringResource(R.string.search_recent_artists))
        val art = LocalRecentArt.current
        LazyRow(contentPadding = PaddingValues(horizontal = PageMargin), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            items(artistQueries, key = { it.id }) { entry ->
                Column(Modifier.width(84.dp).combinedClickable(onClick = { onSubmit(entry.query) }, onLongClick = { onDeleteHistory(entry) }), horizontalAlignment = Alignment.CenterHorizontally) {
                    Artwork(art[entry.query]?.first?.resize(200, 200), Modifier.size(76.dp), shape = CircleShape)
                    Text(entry.query, Modifier.padding(vertical = 8.dp), color = Liquid.colors.label,
                        fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
    if (trends.isNotEmpty()) {
        item("trends") { SearchHeader(stringResource(R.string.search_chart_trends)) }
        itemsIndexed(trends, key = { i, _ -> "trend_" + i }) { _, song ->
            Row(Modifier.fillMaxWidth().clickable { onSubmit(song.title + " " + song.artist) }
                .padding(horizontal = PageMargin, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(song.position.toString(), Modifier.width(26.dp), color = Liquid.colors.accent)
                Artwork(song.artwork, Modifier.size(46.dp), shape = RoundedCornerShape(10.dp))
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(song.title, color = Liquid.colors.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(song.artist, color = Liquid.colors.secondaryLabel, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Icon(Icons.Rounded.Search, null, tint = Liquid.colors.secondaryLabel, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
internal fun BrowseMoodsLink(open: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = PageMargin, vertical = 8.dp)
        .clip(RoundedCornerShape(16.dp)).background(Liquid.colors.accent.copy(alpha = .10f))
        .clickable(onClick = open).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.LibraryMusic, null, tint = Liquid.colors.accent)
        Text(stringResource(R.string.liquid_moods), Modifier.weight(1f).padding(horizontal = 12.dp),
            color = Liquid.colors.label, fontWeight = FontWeight.SemiBold)
        Icon(Icons.Rounded.ChevronRight, null, tint = Liquid.colors.secondaryLabel)
    }
}

private fun LazyListScope.typeaheadContent(
    query: String,
    searchScope: SearchScope,
    onScope: (SearchScope) -> Unit,
    viewState: SearchSuggestionViewState,
    pending: Boolean,
    retry: () -> Unit,
    local: LocalSearchResult,
    actions: LiquidActions,
    activeId: String?,
    isPlaying: Boolean,
    onSubmit: (String) -> Unit,
    onFill: (String) -> Unit,
    reveal: () -> Float,
) {
    item(key = "scopes") {
        if (com.shiny.music.ui.liquid.LocalOffline.current != null) {
            Text("Available offline", color = Liquid.colors.accent, modifier = Modifier.padding(horizontal = PageMargin, vertical = 12.dp))
        } else LibraryChips(
            labels = SearchScope.entries.map { s ->
                when (s) {
                    SearchScope.All -> stringResource(R.string.liquid_search_scope_all)
                    SearchScope.Catalogue -> stringResource(R.string.search_shiny_online)
                    SearchScope.Library -> stringResource(R.string.liquid_library)
                }
            },
            selected = SearchScope.entries.indexOf(searchScope),
            onSelect = { onScope(SearchScope.entries[it]) },
            modifier = Modifier.padding(start = PageMargin, end = PageMargin, top = 2.dp, bottom = 14.dp),
        )
    }

    if (query.isNotBlank() && searchScope != SearchScope.Library) item(key = "sourceFinder") {
        com.shiny.music.ui.liquid.player.ProviderFinder(query, onSubmit)
    }
    val wantsLibrary = searchScope.local
    val libraryHits = if (!wantsLibrary || local.query != query) {
        emptyList()
    } else {
        listOf(LocalFilter.SONG, LocalFilter.ALBUM, LocalFilter.ARTIST, LocalFilter.PLAYLIST)
            .flatMap { local.map[it].orEmpty() }
    }
    val shownLibrary = if (searchScope == SearchScope.Library) libraryHits else libraryHits.take(4)
    val lyricHits = when {
        !wantsLibrary || local.query != query -> emptyList()
        searchScope == SearchScope.Library -> local.lyrics
        else -> local.lyrics.take(3)
    }
    val online = searchScope.online
    val suggestions = if (online && !pending) viewState.suggestions.distinct().take(2) else emptyList()
    val topItems = if (online) viewState.items.distinctBy { it.id }
        .filterNot { hit -> shownLibrary.any { it.id == hit.id } } else emptyList()
    var first = true

    if (shownLibrary.isNotEmpty()) {
        val ruleAbove = !first
        item(key = "lib_header") {
            Spacer(Modifier.height(10.dp))
            SearchHeader(stringResource(R.string.liquid_search_in_library), Modifier.libraryReveal(reveal, 2), ruleAbove = ruleAbove, library = true)
        }
        itemsIndexed(shownLibrary, key = { index, item -> "lib_${item.id}_$index" }) { _, item ->
            LocalSearchRow(item, actions, isActive = item.id == activeId, match = query, modifier = (if (artworkMotion()) Modifier.animateItem(fadeInSpec = tween(150), placementSpec = null) else Modifier).libraryReveal(reveal, 3))
        }
        first = false
    }

    if (topItems.isNotEmpty()) {
        val ruleAbove = !first
        item(key = "items_header") {
            Spacer(Modifier.height(10.dp))
            Box {
                SearchHeader(stringResource(R.string.liquid_top_result), Modifier.libraryReveal(reveal, 1), ruleAbove = ruleAbove)
                if (pending) SearchPending(Modifier.align(Alignment.CenterEnd))
            }
        }
        items(topItems.take(1), key = { "i_${it.id}" }) { item ->
            YouTubeResultRow(
                item, actions, isActive = item.id == activeId, rule = false, match = query,
                enabled = !pending,
                modifier = (if (artworkMotion()) Modifier.animateItem(fadeInSpec = tween(140), placementSpec = null, fadeOutSpec = null)
                    else Modifier).libraryReveal(reveal, 2),
            )
        }
        val groups = topItems.drop(1).groupBy { row ->
            when (row) {
                is SongItem -> if (row.searchKind().widePreview()) R.string.liquid_videos else R.string.songs
                is ArtistItem -> R.string.artists
                is AlbumItem -> R.string.albums
                is PlaylistItem -> R.string.playlists
            }
        }
        groups.forEach { (label, rows) ->
            item("group_" + label) { SearchHeader(stringResource(label)) }
            items(rows, key = { "i_" + it.id }) { item ->
                YouTubeResultRow(item, actions, item.id == activeId, match = query, enabled = !pending)
            }
        }
        first = false
    }

    if (suggestions.isNotEmpty()) {
        item(key = "sug_header") {
            SearchHeader(stringResource(R.string.liquid_search_suggestions), Modifier.libraryReveal(reveal, 0), ruleAbove = false)
        }
        items(suggestions, key = { "sg_$it" }) { text ->
            SuggestionPill(text = text, query = query, onClick = { onSubmit(text) }, onFill = { onFill(text) }, modifier = Modifier.libraryReveal(reveal, 1))
        }
        first = false
    }

    if (lyricHits.isNotEmpty()) {
        val ruleAbove = !first
        item(key = "lyric_header") {
            Spacer(Modifier.height(10.dp))
            SearchHeader(stringResource(R.string.liquid_search_in_lyrics), ruleAbove = ruleAbove)
        }
        items(lyricHits, key = { "ly_${it.id}" }) { song ->
            LocalSearchRow(song, actions, isActive = song.id == activeId, match = query, lyric = cachedLyricExcerpt(song.id, query))
        }
        first = false
    }

    if (online && viewState.failed) {
        item("retry_online") { SearchRetry(retry) }
    } else if (first) {
        item(key = "waiting") {
            if ((!online || !viewState.loading) && local.query == query) SearchEmpty() else SearchSkeleton()
        }
    }
}

@Composable
private fun SearchHeader(
    title: String,
    modifier: Modifier = Modifier,
    ruleAbove: Boolean = true,
    library: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = PageMargin),
    ) {
        if (ruleAbove) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(.5.dp)
                    .background(Liquid.colors.panelSeparator),
            )
            Spacer(Modifier.height(18.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (library) {
                Icon(Icons.Rounded.LibraryMusic, null, tint = Liquid.colors.accent, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text = title,
                color = Liquid.colors.label,
                fontSize = if (library) 18.sp else 21.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.6).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            trailing?.invoke()
        }
        Spacer(Modifier.height(14.dp))
    }
}

@Composable
private fun RowGlyph(icon: ImageVector, size: Dp = 16.dp, onClick: () -> Unit) {
    Box(
        Modifier
            .size(44.dp)
            .clip(CircleShape)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, stringResource(when (icon) {
            Icons.Rounded.MoreVert -> R.string.search_row_actions
            Icons.Rounded.FilterList -> R.string.search_within_loaded
            Icons.Rounded.Close -> R.string.search_delete
            Icons.Rounded.NorthWest -> R.string.search_fill
            else -> R.string.search_back
        }), tint = Liquid.colors.secondaryLabel, modifier = Modifier.size(size))
    }
}

// a suggestion sits on its own soft pill, the arrow drops it into the field to keep typing
@Composable
private fun SuggestionPill(text: String, query: String, onClick: () -> Unit, onFill: () -> Unit, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = PageMargin, vertical = 4.dp)
            .pressScale(interaction, 0.98f)
            .clip(CircleShape)
            .background(Liquid.colors.quaternaryFill)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(start = 16.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val colors = Liquid.colors
        Icon(Icons.Rounded.Search, null, tint = colors.secondaryLabel, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Text(
            text = remember(text, query, colors.label) { highlightedMatch(text, query, colors.label) },
            color = Liquid.colors.label,
            fontSize = 15.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(12.dp))
        RowGlyph(Icons.Rounded.NorthWest, onClick = onFill)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HistoryRow(text: String, onClick: () -> Unit, onDelete: () -> Unit, onFill: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = rememberRowHighlight(),
                onClick = onClick,
            )
            .padding(horizontal = PageMargin, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.History, null, tint = Liquid.colors.secondaryLabel, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(14.dp))
        Text(
            text = text,
            color = Liquid.colors.label,
            fontSize = 15.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        RowGlyph(Icons.Rounded.Close, onClick = onDelete)
        Spacer(Modifier.width(4.dp))
        RowGlyph(Icons.Rounded.NorthWest, onClick = onFill)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SearchResultRow(
    title: String,
    subtitle: String?,
    artwork: Any?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    round: Boolean = false,
    video: Boolean = false,
    lyric: String? = null,
    active: Boolean = false,
    explicit: Boolean = false,
    artSize: Dp = 54.dp,
    rule: Boolean = true,
    songId: String? = null,
    track: com.shiny.music.models.MediaMetadata? = null,
    albumId: String? = null,
    enabled: Boolean = true,
    match: String = "",
) {
    val flight = LocalSearchFlight.current
    val press = remember { MutableInteractionSource() }
    val bounds = remember { arrayOfNulls<androidx.compose.ui.geometry.Rect>(1) }
    val colors = Liquid.colors
    val height = if (round) 62.dp else artSize
    val width = if (video) height * (16f / 9f) else height
    val shape = if (round) CircleShape else RoundedCornerShape(12.dp)
    val haptics = LocalHapticFeedback.current
    Column(modifier) {
        Row(
            Modifier
                .fillMaxWidth()
                .prewarmOnTouch(if (enabled) songId else null, track)
                .pressScale(press, 0.985f)
                .combinedClickable(
                    interactionSource = press,
                    indication = rememberRowHighlight(),
                    enabled = enabled,
                    onClick = {
                        if (albumId != null) flight?.start(albumId, artwork, bounds[0], SearchFlight.Target.Album, shape)
                        else if (!active) flight?.start(songId, artwork, bounds[0], shape = shape)
                        onClick()
                    },
                    onLongClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onLongClick()
                    },
                )
                .padding(horizontal = PageMargin, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Artwork(
                model = artwork,
                shape = shape,
                scaleCorners = !round,
                modifier = Modifier.size(width, height).onGloballyPositioned { bounds[0] = it.boundsInWindow() },
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = remember(title, match, active, colors) {
                        highlightedMatch(title, match, if (active) colors.accent else colors.label)
                    },
                    color = if (active) colors.accent else colors.label,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.3).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank() || explicit) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (explicit) {
                            ExplicitBadge(color = colors.secondaryLabel)
                            Spacer(Modifier.width(5.dp))
                        }
                        Text(
                            text = subtitle.orEmpty(),
                            color = colors.secondaryLabel,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (lyric != null) {
                    Text(
                        text = remember(lyric, match, colors.label) { highlightedMatch(lyric, match, colors.label) },
                        color = colors.secondaryLabel, style = LiquidTypography.footnote,
                        modifier = Modifier.padding(top = 4.dp), maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (songId != null) {
                val marks = LocalMarks.current
                if (songId in marks.offline || songId in marks.saved) {
                    Icon(if (songId in marks.offline) Icons.Rounded.DownloadDone else Icons.Rounded.LibraryMusic,
                        stringResource(if (songId in marks.offline) R.string.search_offline_mark else R.string.liquid_search_in_library),
                        tint = colors.accent, modifier = Modifier.size(16.dp))
                }
            }
            if (enabled) RowGlyph(Icons.Rounded.MoreVert, 20.dp, onLongClick)
        }
        if (rule) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(start = PageMargin + width + 14.dp, end = PageMargin)
                    .height(.5.dp)
                    .background(Liquid.colors.panelSeparator),
            )
        }
    }
}

private fun clock(seconds: Int): String = "%d:%02d".format(seconds / 60, seconds % 60)

@Composable
private fun ytSubtitle(item: YTItem): String {
    val dot = " · "
    return when (item) {
        is SongItem -> listOfNotNull(stringResource(when (item.searchKind()) {
            SearchKind.MusicVideo -> R.string.liquid_music_video
            SearchKind.Video -> R.string.liquid_video
            else -> R.string.liquid_song
        }), item.artists.joinToString { it.name }.takeIf { it.isNotBlank() }, item.duration?.let(::clock)).joinToString(dot)
        is AlbumItem -> listOfNotNull(stringResource(R.string.liquid_album), item.artists?.joinToString { it.name }?.takeIf { it.isNotBlank() }).joinToString(dot)
        is ArtistItem -> stringResource(R.string.liquid_artist)
        is PlaylistItem -> listOfNotNull(stringResource(R.string.liquid_playlist), item.author?.name).joinToString(dot)
    }
}

@Composable
private fun YouTubeResultRow(
    item: YTItem,
    actions: LiquidActions,
    isActive: Boolean,
    modifier: Modifier = Modifier,
    artSize: Dp = 54.dp,
    rule: Boolean = true,
    match: String = "",
    enabled: Boolean = true,
) {
    SearchResultRow(
        enabled = enabled,
        match = match,
        title = item.title,
        subtitle = ytSubtitle(item),
        artwork = item.thumbnail?.resize(240, 240),
        round = item is ArtistItem,
        video = item.searchKind().widePreview(),
        active = isActive,
        explicit = item.explicit,
        artSize = artSize,
        rule = rule,
        songId = (item as? SongItem)?.id,
        track = androidx.compose.runtime.remember(item) { (item as? SongItem)?.toMediaMetadata() },
        albumId = (item as? AlbumItem)?.id,
        onClick = { actions.open(item) },
        onLongClick = { actions.menu(item) },
        modifier = if (enabled) modifier else modifier.alpha(.58f),
    )
}

@Composable
private fun LocalSearchRow(item: LocalItem, actions: LiquidActions, isActive: Boolean, modifier: Modifier = Modifier, rule: Boolean = false, match: String = "", lyric: String? = null) {
    SearchResultRow(
        lyric = lyric,
        video = item is Song && item.song.isVideo,
        match = match,
        title = item.title,
        subtitle = when (item) {
            is Song -> item.artists.joinToString { it.name }
            is Album -> listOf(stringResource(R.string.liquid_album), item.artists.joinToString { it.name }).filter { it.isNotBlank() }.joinToString(" · ")
            is Playlist -> pluralStringResource(R.plurals.liquid_songs_count, item.songCount, item.songCount)
            is Artist -> stringResource(R.string.liquid_artist)
        },
        artwork = when (item) {
            is Playlist -> item.thumbnails.firstOrNull()
            else -> item.thumbnailUrl
        },
        round = item is Artist,
        active = isActive,
        artSize = 54.dp,
        rule = rule,
        songId = (item as? Song)?.id,
        albumId = (item as? Album)?.id,
        onClick = { actions.open(item) },
        onLongClick = { actions.menu(item) },
        modifier = modifier,
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SuggestionRow(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    onFill: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val colors = Liquid.colors
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier
            .fillMaxWidth()
            .combinedClickable(
                interactionSource = interaction,
                indication = rememberRowHighlight(),
                onClick = onClick,
                onLongClick = onLongClick,
            ),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(48.dp)
                .padding(start = PageMargin, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, tint = colors.secondaryLabel, modifier = Modifier.size(20.dp))
            Text(
                text = text,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = colors.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 14.dp),
            )
            Box(
                Modifier
                    .size(44.dp)
                    .combinedClickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onFill,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.NorthWest, null, tint = colors.tertiaryLabel, modifier = Modifier.size(18.dp))
            }
        }
    }
}

/** A YouTube result: the right artwork shape and subtitle for what it is. */
@Composable
internal fun ResultRow(item: YTItem, actions: LiquidActions, isActive: Boolean, isPlaying: Boolean) {
    val kind = when (item.searchKind()) {
        SearchKind.Song -> stringResource(R.string.liquid_song)
        SearchKind.MusicVideo -> stringResource(R.string.liquid_music_video)
        SearchKind.Video, SearchKind.Unsupported -> stringResource(R.string.liquid_video)
        SearchKind.Album -> stringResource(R.string.liquid_album)
        SearchKind.Artist -> stringResource(R.string.liquid_artist)
        SearchKind.Playlist -> stringResource(R.string.liquid_playlist)
    }
    SongRow(
        songId = (item as? SongItem)?.id,
        swipe = androidx.compose.runtime.remember(item) { (item as? SongItem)?.toMediaMetadata() },
        title = item.title,
        subtitle = listOfNotNull(kind, item.subtitleText()?.takeIf { it.isNotBlank() }).joinToString(" · "),
        artwork = item.thumbnail?.resize(240, 240),
        circularArtwork = item is ArtistItem,
        isActive = isActive,
        isPlaying = isPlaying,
        explicit = item.explicit,
        onClick = { actions.open(item) },
        onLongClick = { actions.menu(item) },
        onMore = if (item is ArtistItem) null else ({ actions.menu(item) }),
        trailing = if (item is ArtistItem) {
            { Icon(Icons.Rounded.ChevronRight, null, tint = Liquid.colors.tertiaryLabel, modifier = Modifier.size(24.dp)) }
        } else {
            null
        },
    )
}

@Composable
private fun LocalResultRow(item: LocalItem, actions: LiquidActions, isActive: Boolean, isPlaying: Boolean) {
    SongRow(
        songId = (item as? com.shiny.music.db.entities.Song)?.id,
        swipe = androidx.compose.runtime.remember(item) { (item as? com.shiny.music.db.entities.Song)?.toMediaMetadata() },
        title = item.title,
        subtitle = when (item) {
            is Song -> item.artists.joinToString { it.name }
            is Album -> item.artists.joinToString { it.name }
            is Playlist -> pluralStringResource(R.plurals.liquid_songs_count, item.songCount, item.songCount)
            is Artist -> null
        },
        artwork = when (item) {
            is Playlist -> item.thumbnails.firstOrNull()
            else -> item.thumbnailUrl
        },
        circularArtwork = item is Artist,
        isActive = isActive,
        isPlaying = isPlaying,
        onClick = { actions.open(item) },
        onLongClick = { actions.menu(item) },
        onMore = { actions.menu(item) },
    )
}

private data class Scope(val label: String, val filter: YouTube.SearchFilter?)

@Composable
private fun shelfTitle(shelf: SearchShelf) = when (shelf) {
    SearchShelf.Songs -> stringResource(R.string.songs)
    SearchShelf.Videos -> stringResource(R.string.liquid_videos)
    SearchShelf.Albums -> stringResource(R.string.albums)
    SearchShelf.Artists -> stringResource(R.string.artists)
    SearchShelf.Playlists -> stringResource(R.string.playlists)
}

@Composable
fun LiquidSearchResultScreen(
    navController: NavController,
    viewModel: OnlineSearchViewModel = hiltViewModel(),
    localViewModel: LocalSearchViewModel = hiltViewModel(),
    accountImageUrl: String? = null,
) {
    val actions = rememberLiquidActions(navController) ?: return
    val mediaMetadata by actions.playerConnection.mediaMetadata.collectAsState()
    val isPlaying by actions.playerConnection.isPlaying.collectAsState()
    val filter by viewModel.filter.collectAsState()
    val local by localViewModel.result.collectAsState()
    val listState = rememberLazyListState()
    val database = LocalDatabase.current
    val scope = rememberCoroutineScope()
    val pauseHistory by rememberPreference(PauseSearchHistoryKey, false)
    val cookie by rememberPreference(InnerTubeCookieKey, "")
    val loggedIn = remember(cookie) { "SAPISID" in parseCookieString(cookie) }
    var field by rememberSaveable { mutableStateOf(viewModel.query) }
    val recentArt = LocalRecentArt.current
    val preview = LocalSearchPreview.current
    val previewRows = remember(viewModel) { preview.forQuery(viewModel.query) }
    LaunchedEffect(viewModel) { preview.clear(viewModel.query) }
    val topHit = viewModel.summary?.top
    LaunchedEffect(topHit, pauseHistory) {
        if (!pauseHistory && topHit?.thumbnail != null) {
            if (recentArt.size >= 12) recentArt.keys.firstOrNull()?.let { recentArt.remove(it) }
            recentArt[viewModel.query] = topHit.thumbnail to (topHit is ArtistItem)
        }
    }

    val scopeName by viewModel.searchScope.collectAsState()
    val offline = com.shiny.music.ui.liquid.LocalOffline.current
    val searchScope = if (offline == null) SearchScope.from(scopeName) else SearchScope.Library
    var expanded by remember { mutableStateOf(false) }
    var filtering by rememberSaveable { mutableStateOf(false) }
    var within by rememberSaveable { mutableStateOf("") }
    val needle = within.trim()
    LaunchedEffect(viewModel.query, searchScope) {
        localViewModel.wide.value = searchScope == SearchScope.Library
        localViewModel.query.value = if (!searchScope.local) "" else viewModel.query
    }
    val scopeLabels = listOf(stringResource(R.string.liquid_search_scope_all),
        stringResource(R.string.search_shiny_online), stringResource(R.string.liquid_library))

    val scopes = listOf(
        Scope(stringResource(R.string.liquid_search_scope_all), null),
        Scope(stringResource(R.string.songs), YouTube.SearchFilter.FILTER_SONG),
        Scope(stringResource(R.string.artists), YouTube.SearchFilter.FILTER_ARTIST),
        Scope(stringResource(R.string.liquid_videos), YouTube.SearchFilter.FILTER_VIDEO),
        Scope(stringResource(R.string.albums), YouTube.SearchFilter.FILTER_ALBUM),
        Scope(stringResource(R.string.playlists), YouTube.SearchFilter.FILTER_COMMUNITY_PLAYLIST),
        Scope(stringResource(R.string.library_search_featured), YouTube.SearchFilter.FILTER_FEATURED_PLAYLIST),
    )

    LaunchedEffect(listState, filter, searchScope, needle) {
        if (searchScope == SearchScope.Library || needle.isNotEmpty()) return@LaunchedEffect
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index }
            .collect { last ->
                val total = listState.layoutInfo.totalItemsCount
                if (filter != null && last != null && total > 0 && last >= total - 5) viewModel.loadMore()
            }
    }

    // a new search from this page replaces it instead of stacking another results page on top
    val resubmit: (String) -> Unit = { text ->
        val q = text.trim()
        if (q.isNotEmpty() && q != viewModel.query) {
            if (!pauseHistory) scope.launch(Dispatchers.IO) { database.query { insert(SearchHistory(query = q)) } }
            navController.popBackStack()
            navController.navigate(searchScope.route(q))
        }
    }

    CompositionLocalProvider(LocalMarks provides searchMarks()) {
        LibraryScaffold(
            title = stringResource(R.string.liquid_search),
            state = listState,
            query = field,
            onQueryChange = { field = it },
            placeholder = stringResource(R.string.liquid_search_placeholder),
            onSearch = resubmit,
            clearOnBack = false,
            collapsed = true,
            compactSearch = true,
            fieldLeading = {
                RowGlyph(Icons.AutoMirrored.Rounded.ArrowBack, size = 20.dp) { navController.navigateUp() }
            },
            below = {
                Row(Modifier.fillMaxWidth().padding(start = PageMargin), verticalAlignment = Alignment.CenterVertically) {
                    Box {
                        if (offline != null) Text("Available offline", color = Liquid.colors.accent,
                            modifier = Modifier.padding(vertical = 12.dp))
                        else Text(scopeLabels[searchScope.ordinal] + " ▾", color = Liquid.colors.accent,
                            fontWeight = FontWeight.SemiBold, maxLines = 1,
                            modifier = Modifier.clickable { expanded = true }.padding(vertical = 12.dp, horizontal = 4.dp))
                        androidx.compose.material3.DropdownMenu(expanded && offline == null, { expanded = false },
                            containerColor = Liquid.colors.sheetBackground, shape = RoundedCornerShape(20.dp)) {
                            SearchScope.entries.forEach { option ->
                                androidx.compose.material3.DropdownMenuItem(text = { Text(scopeLabels[option.ordinal], color = if (option == searchScope) Liquid.colors.accent else Liquid.colors.label) }, onClick = {
                                    expanded = false
                                    viewModel.changeScope(option.name)
                                    listState.requestScrollToItem(0)
                                })
                            }
                        }
                    }
                    Box(Modifier.weight(1f).horizontalScroll(rememberScrollState())) {
                        if (searchScope.online) LibraryChips(
                            labels = scopes.map { it.label },
                            selected = scopes.indexOfFirst { it.filter?.value == filter?.value }.coerceAtLeast(0),
                            onSelect = { viewModel.filter.value = scopes[it].filter; listState.requestScrollToItem(0) },
                            modifier = Modifier.padding(horizontal = 8.dp),
                        )
                    }
                    RowGlyph(if (filtering) Icons.Rounded.Close else Icons.Rounded.FilterList, 20.dp) {
                        filtering = !filtering
                        within = ""
                        listState.requestScrollToItem(0)
                    }
                }
            },
        ) {
            if (filtering) item("within") {
                LibrarySearchField(within, { within = it }, stringResource(R.string.search_within_loaded),
                    Modifier.padding(horizontal = PageMargin, vertical = 8.dp))
            }
            val libraryOnly = searchScope == SearchScope.Library
            val localReady = local.query == viewModel.query
            val libraryHits = if (!searchScope.local || !localReady) emptyList() else
                listOf(LocalFilter.SONG, LocalFilter.ALBUM, LocalFilter.ARTIST, LocalFilter.PLAYLIST)
                    .flatMap { local.map[it].orEmpty() }
                    .filter { it.title.contains(needle, true) || (it is Song && it.artists.any { a -> a.name.contains(needle, true) }) }
                    .take(if (libraryOnly) Int.MAX_VALUE else 4)
            if (!libraryOnly) viewModel.corrections[filter?.value.orEmpty()]?.takeIf {
                it.isNotBlank() && !it.equals(viewModel.query, true)
            }?.let { correction ->
                item("correction") {
                    Text(stringResource(R.string.search_correction_prompt, correction), color = Liquid.colors.accent,
                        modifier = Modifier.fillMaxWidth().clickable { resubmit(correction) }.padding(horizontal = PageMargin, vertical = 12.dp))
                }
            }
            if (filter == null || libraryOnly) {
                if (libraryHits.isNotEmpty()) {
                    item(key = "lib_header") { SearchHeader(stringResource(R.string.liquid_search_in_library), ruleAbove = false, library = true) }
                    itemsIndexed(libraryHits, key = { index, item -> "lib_${item.id}_$index" }) { _, item ->
                        LocalSearchRow(item, actions, isActive = item.id == mediaMetadata?.id, rule = true, match = viewModel.query)
                    }
                    item(key = "lib_gap") { Spacer(Modifier.height(18.dp)) }
                }

                if (libraryOnly) {
                    val lyrics = if (localReady) local.lyrics.filter { it.title.contains(needle, true) } else emptyList()
                    if (!localReady) item("local_loading") { SearchSkeleton() }
                    else if (lyrics.isEmpty() && libraryHits.isEmpty()) item("local_empty") { SearchEmpty() }
                    if (lyrics.isNotEmpty()) item("local_lyrics") { SearchHeader(stringResource(R.string.liquid_search_in_lyrics)) }
                    items(lyrics, key = { "lyrics_" + it.id }) { song ->
                        LocalSearchRow(song, actions, song.id == mediaMetadata?.id, match = viewModel.query,
                            lyric = cachedLyricExcerpt(song.id, viewModel.query))
                    }
                    return@LibraryScaffold
                }
                val summary = viewModel.summary
                val top = summary?.top
                if (needle.isNotEmpty() && summary != null) {
                    val matches = (listOfNotNull(top) + summary.sections.flatMap { it.items })
                        .distinctBy { it.id }.filter { it.matchesWithin(needle) }
                    if (matches.isEmpty() && libraryHits.isEmpty()) item("empty_matches") { SearchEmpty() }
                    items(matches, key = { "match_" + it.id }) { row ->
                        YouTubeResultRow(row, actions, row.id == mediaMetadata?.id, match = needle)
                    }
                    return@LibraryScaffold
                }
                when {
                    viewModel.failed -> item("retry") { SearchRetry(viewModel::retry) }
                    summary == null && previewRows.isNotEmpty() -> {
                        item(key = "preview_heading") {
                            Box {
                                SearchHeader(stringResource(R.string.liquid_top_results), ruleAbove = libraryHits.isNotEmpty())
                                SearchPending(Modifier.align(Alignment.CenterEnd))
                            }
                        }
                        items(previewRows, key = { "preview_" + it.id }) { row ->
                            YouTubeResultRow(row, actions, isActive = false, rule = false, enabled = false)
                        }
                    }
                    summary == null -> item(key = "loading") {
                        SearchSkeleton(featured = true)
                    }

                    top == null -> if (libraryHits.isEmpty()) {
                        item(key = "empty") { SearchEmpty() }
                    }

                    else -> {
                        item(key = "top_header") {
                            SearchHeader(stringResource(R.string.liquid_top_results), ruleAbove = libraryHits.isNotEmpty())
                        }
                        item(key = "top_card") {
                            TopResultCard(top, actions, active = top.id == mediaMetadata?.id, playing = isPlaying)
                            Spacer(Modifier.height(22.dp))
                        }
                        summary.sections.forEachIndexed { sectionIndex, section ->
                            val rows = section.items.filter { it.id != top.id }
                            if (rows.isNotEmpty()) {
                                // A YouTube shelf can contain the same item more than once. Compose
                                // requires LazyList keys to identify an occurrence, not just the item.
                                item(key = "sum_header_${sectionIndex}_${section.shelf}") { SearchHeader(shelfTitle(section.shelf)) }
                                if (section.shelf.artworkShelf()) {
                                    item(key = "sum_covers_$sectionIndex") {
                                        SearchCoverShelf(rows, actions, viewModel.query)
                                    }
                                } else {
                                    itemsIndexed(rows, key = { itemIndex, item ->
                                        "sum_${sectionIndex}_${section.shelf}_${item.id}_$itemIndex"
                                    }) { _, item ->
                                        YouTubeResultRow(item, actions, isActive = item.id == mediaMetadata?.id, match = viewModel.query)
                                    }
                                }
                                item(key = "sum_gap_${sectionIndex}_${section.shelf}") { Spacer(Modifier.height(18.dp)) }
                            }
                        }
                    }
                }
            } else {
                val page = viewModel.viewStateMap[filter?.value]
                val shown = page?.items.orEmpty().let { rows -> if (needle.isEmpty()) rows else rows.filter { it.matchesWithin(needle) } }
                when {
                    viewModel.failed -> item("retry") { SearchRetry(viewModel::retry) }
                    page == null -> item(key = "loading_f") {
                        SearchSkeleton()
                    }

                    shown.isEmpty() -> item(key = "empty_f") { SearchEmpty() }

                    else -> itemsIndexed(shown, key = { index, item -> "f_${item.id}_$index" }) { _, item ->
                        YouTubeResultRow(item, actions, isActive = item.id == mediaMetadata?.id, match = viewModel.query)
                    }
                }
                if (viewModel.moreFailed) item("more_retry") { SearchRetry { viewModel.loadMore(true) } }
            }
        }
    }
}

private fun YTItem.matchesWithin(term: String): Boolean = title.contains(term, true) || when (this) {
    is SongItem -> artists.any { it.name.contains(term, true) }
    is AlbumItem -> artists?.any { it.name.contains(term, true) } == true
    is PlaylistItem -> author?.name?.contains(term, true) == true
    else -> false
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SearchCoverShelf(rows: List<YTItem>, actions: LiquidActions, query: String) {
    val flight = LocalSearchFlight.current
    val colors = Liquid.colors
    val haptics = LocalHapticFeedback.current
    val width = ((androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp - 60.dp) / 2.1f)
        .coerceIn(134.dp, 174.dp)
    LazyRow(
        contentPadding = PaddingValues(horizontal = PageMargin),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        itemsIndexed(rows, key = { index, item -> "${item.id}_$index" }) { _, item ->
            val bounds = remember { arrayOfNulls<androidx.compose.ui.geometry.Rect>(1) }
            val press = remember { MutableInteractionSource() }
            val cover = remember(item.thumbnail) { item.thumbnail?.resize(480, 480) }
            val shape = RoundedCornerShape(16.dp)
            Column(Modifier.width(width).pressScale(press, .965f)
                .combinedClickable(
                    interactionSource = press, indication = null, role = Role.Button,
                    onClick = {
                        if (item is AlbumItem) flight?.start(item.id, cover, bounds[0], SearchFlight.Target.Album, shape)
                        actions.open(item)
                    },
                    onLongClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        actions.menu(item)
                    },
                )) {
                Artwork(cover, Modifier.size(width).onGloballyPositioned { bounds[0] = it.boundsInWindow() },
                    shape = shape, placeholder = Icons.Rounded.LibraryMusic)
                Spacer(Modifier.height(9.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (item.explicit) ExplicitBadge(Modifier.padding(end = 4.dp))
                    Text(remember(item.title, query, colors.label) { highlightedMatch(item.title, query, colors.label) },
                        style = LiquidTypography.subheadline.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.label, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Text(ytSubtitle(item), color = colors.secondaryLabel, style = LiquidTypography.footnote,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TopResultCard(item: YTItem, actions: LiquidActions, active: Boolean, playing: Boolean) {
    val flight = LocalSearchFlight.current
    val bounds = remember { arrayOfNulls<androidx.compose.ui.geometry.Rect>(1) }
    val video = item.searchKind().widePreview()
    val shape = if (item is ArtistItem) CircleShape else RoundedCornerShape(16.dp)
    val cover = remember(item.thumbnail, video) {
        item.thumbnail?.resize(if (video) 640 else 400, 400)
    }
    val open = {
        if (item is AlbumItem) flight?.start(item.id, cover, bounds[0], SearchFlight.Target.Album, shape)
        if (!active && item is SongItem) flight?.start(item.id, cover, bounds[0], shape = shape)
        actions.open(item)
    }
    val interaction = remember { MutableInteractionSource() }
    val saver by rememberPreference(DataSaverEnabledKey, false)
    val raw = if (saver) {
        remember(cover) { cover?.let { com.shiny.music.ui.liquid.cachedArtworkTones(it) } ?: NeutralTones }
    } else rememberArtworkTones(cover, NeutralTones)
    val palette = rememberArtworkPalette(raw)
    val tones = palette.tones
    val kind = when (item.searchKind()) {
        SearchKind.Song -> stringResource(R.string.liquid_song)
        SearchKind.MusicVideo -> stringResource(R.string.liquid_music_video)
        SearchKind.Video, SearchKind.Unsupported -> stringResource(R.string.liquid_video)
        SearchKind.Album -> stringResource(R.string.liquid_album)
        SearchKind.Artist -> stringResource(R.string.liquid_artist)
        SearchKind.Playlist -> stringResource(R.string.liquid_playlist)
    }
    val detail = listOfNotNull(
        kind,
        item.subtitleText()?.takeIf { it.isNotBlank() },
        (item as? SongItem)?.duration?.let(::clock),
    ).joinToString(" · ")
    Box(
        Modifier
            .padding(horizontal = PageMargin)
            .fillMaxWidth()
            .pressScale(interaction, 0.98f)
            .clip(RoundedCornerShape(24.dp))
            .drawWithCache {
                val x = if (layoutDirection == androidx.compose.ui.unit.LayoutDirection.Ltr) .19f else .81f
                val glow = Brush.radialGradient(
                    0f to tones.vivid, .68f to tones.accent, 1f to tones.deep,
                    center = Offset(size.width * x, size.height * .18f), radius = size.width * .96f,
                )
                val shade = Brush.verticalGradient(
                    0f to tones.deep.copy(alpha = .08f),
                    .48f to tones.deep.copy(alpha = .35f),
                    .65f to tones.deep.copy(alpha = .92f),
                    1f to tones.deep,
                    endY = minOf(size.height, 238.dp.toPx()),
                )
                onDrawBehind {
                    drawRect(glow)
                    drawRect(shade)
                }
            }
            .border(.75.dp, palette.rule, RoundedCornerShape(24.dp))
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = open,
                onLongClick = { actions.menu(item) },
            ),
    ) {
        Column(Modifier.padding(18.dp)) {
            Artwork(
                model = cover, shape = shape, scaleCorners = item !is ArtistItem,
                modifier = Modifier.size(if (video) 234.67.dp else 132.dp, 132.dp)
                    .onGloballyPositioned { bounds[0] = it.boundsInWindow() },
            )
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (item.explicit) ExplicitBadge(Modifier.padding(end = 6.dp), color = palette.metadata)
                        Text(
                            text = item.title,
                            color = palette.title,
                            fontSize = 21.sp, lineHeight = 25.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.4).sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = detail,
                        color = palette.metadata,
                        fontSize = 14.sp, lineHeight = 19.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (item !is ArtistItem) {
                    val play = remember { MutableInteractionSource() }
                    Spacer(Modifier.width(12.dp))
                    Box(
                        Modifier
                            .size(52.dp)
                            .pressScale(play, 0.9f)
                            .clip(CircleShape)
                            .background(palette.action)
                            .clickable(interactionSource = play, indication = null) {
                                if (active) actions.togglePlayPause() else open()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (active && playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = stringResource(if (active && playing) R.string.pause else R.string.play),
                            tint = Color.Black,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchRetry(retry: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = PageMargin, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.search_unavailable), Modifier.weight(1f), color = Liquid.colors.secondaryLabel, fontSize = 15.sp)
        Text(stringResource(R.string.retry), Modifier.clickable(onClick = retry).padding(14.dp), color = Liquid.colors.label, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun SearchPending(modifier: Modifier) {
    val dot = modifier.padding(end = PageMargin).size(14.dp)
    if (artworkMotion()) {
        androidx.compose.material3.CircularProgressIndicator(modifier = dot, color = Liquid.colors.accent, strokeWidth = 2.dp)
    } else {
        Text("...", modifier.padding(end = PageMargin), color = Liquid.colors.secondaryLabel)
    }
}
