package com.shiny.music.ui.liquid.screens

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.shiny.music.ui.liquid.appearance.rememberReducedMotion
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.edit
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil3.compose.AsyncImage
import com.music.innertube.YouTube
import com.music.innertube.models.AlbumItem
import com.music.innertube.models.ArtistItem
import com.music.innertube.models.SongItem
import com.shiny.music.R
import com.shiny.music.constants.HomeChartsCountryKey
import com.shiny.music.constants.PickArtistsDismissedKey
import com.shiny.music.db.MusicDatabase
import com.shiny.music.db.entities.ArtistEntity
import com.shiny.music.discover.AppleChartsRepository
import com.shiny.music.discover.ChartArtist
import com.shiny.music.discover.ChartArtistRanking
import com.shiny.music.discover.ChartKind
import com.shiny.music.discover.ChartRegions
import com.shiny.music.discover.ChartResolver
import com.shiny.music.discover.Resolution
import com.shiny.music.home.HomeRemoteRepository
import com.shiny.music.intelligence.FeedbackKind
import com.shiny.music.intelligence.IntelligenceRepository
import com.shiny.music.ui.component.backdrop.backdrops.layerBackdrop
import com.shiny.music.ui.component.backdrop.backdrops.rememberLayerBackdrop
import com.shiny.music.ui.liquid.ButtonTone
import com.shiny.music.ui.liquid.Liquid
import com.shiny.music.ui.liquid.LiquidButton
import com.shiny.music.ui.liquid.LiquidSearchField
import com.shiny.music.ui.liquid.LiquidTypography
import com.shiny.music.ui.liquid.home.HomeInset
import com.shiny.music.ui.liquid.statusBarHeight
import com.shiny.music.ui.theme.pressScale
import com.shiny.music.ui.utils.resize
import com.shiny.music.utils.dataStore
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDateTime
import java.util.Locale
import javax.inject.Inject
import kotlin.math.roundToInt

private const val MIN_REQUIRED_ARTISTS = 3
private const val MAX_SUGGESTED_ARTISTS = 36

private val NON_ARTIST_NAME_TOKENS = setOf(
    "artists",
    "playlist",
    "playlists",
    "mix",
    "mixes",
    "radio",
    "compilation",
    "compilations",
    "various artists",
    "top hits",
)

@Immutable
data class OnboardingArtist(
    val stableKey: String,
    val resolvedId: String?,
    val name: String,
    val thumbnailUrl: String?,
    val channelId: String? = null,
    val chartArtist: ChartArtist? = null,
)

@HiltViewModel
class LiquidOnboardingViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val intelligence: IntelligenceRepository,
    private val remote: HomeRemoteRepository,
    private val database: MusicDatabase,
    private val charts: AppleChartsRepository,
    private val resolver: ChartResolver,
) : ViewModel() {

    val countryName = MutableStateFlow<String?>(null)
    val suggested = MutableStateFlow<List<OnboardingArtist>>(emptyList())
    val searchResults = MutableStateFlow<List<OnboardingArtist>>(emptyList())
    val loading = MutableStateFlow(true)
    val searching = MutableStateFlow(false)
    val selected = MutableStateFlow<Map<String, OnboardingArtist>>(emptyMap())
    val saving = MutableStateFlow(false)

    private val listMutex = Mutex()
    private var loadJob: Job? = null
    private var searchJob: Job? = null

    init {
        loadCountryArtists()
    }

    fun retryLoad() {
        if (loading.value) return
        loadCountryArtists()
    }

    private fun loadCountryArtists() {
        loadJob?.cancel()
        loading.value = true
        loadJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                val setting = runCatching { context.dataStore.data.first()[HomeChartsCountryKey] }.getOrNull()
                val region = ChartRegions.resolve(setting, ChartRegions.detect(ChartRegions.candidates(context)))
                val displayCountry = ChartRegions.name(region.storefront)
                countryName.value = displayCountry

                coroutineScope {
                    // Race Apple Country Charts (~200-400ms single JSON) and YouTube Localized Charts concurrently.
                    val appleJob = async {
                        val ranked = fetchAppleCountryChart(region.storefront)
                        if (ranked.isEmpty()) return@async emptyList<ChartArtist>()

                        val immediate = ranked.mapNotNull { chartArtist ->
                            if (chartArtist.name.isBlank() || !isValidArtistName(chartArtist.name)) return@mapNotNull null
                            OnboardingArtist(
                                stableKey = "chart:${chartArtist.key}",
                                resolvedId = null,
                                name = chartArtist.name,
                                thumbnailUrl = upgradeArtworkSize(chartArtist.artwork),
                                chartArtist = chartArtist,
                            )
                        }
                        if (immediate.isNotEmpty()) {
                            mergeSuggested(immediate)
                            loading.value = false
                        }
                        ranked
                    }

                    val ytJob = async {
                        if (YouTube.visitorData.isNullOrBlank()) {
                            withTimeoutOrNull(2_500L) {
                                YouTube.visitorData = YouTube.visitorData().getOrNull()
                            }
                        }
                        val ytCharts = fetchYouTubeChartArtists()
                        if (ytCharts.directArtists.isNotEmpty()) {
                            mergeSuggested(ytCharts.directArtists)
                            loading.value = false
                        }
                        ytCharts
                    }

                    val rankedApple = appleJob.await()
                    val ytCharts = ytJob.await()

                    // Hydrate YouTube channel IDs & high-res artist photos silently in parallel without jumping the grid.
                    if (rankedApple.isNotEmpty()) {
                        launch {
                            hydrateAppleChartArtists(rankedApple)
                        }
                    }

                    // Only fall back to home/search resolution if neither chart source yielded enough artists.
                    if (suggested.value.size < 18) {
                        val candidateNames = if (ytCharts.songArtistNames.isNotEmpty()) {
                            ytCharts.songArtistNames
                        } else {
                            fetchCountryHomeArtistNames()
                        }
                        if (candidateNames.isNotEmpty()) {
                            val resolved = resolveNamedArtists(candidateNames.take(18))
                            if (resolved.isNotEmpty()) {
                                mergeSuggested(resolved)
                            }
                        }
                    }

                    if (suggested.value.isEmpty()) {
                        val fallback = fetchSearchArtists("Top artists $displayCountry", limit = 18)
                        if (fallback.isNotEmpty()) {
                            mergeSuggested(fallback)
                        }
                    }
                }
            } finally {
                loading.value = false
            }
        }
    }

    private suspend fun hydrateAppleChartArtists(ranked: List<ChartArtist>) = coroutineScope {
        val gate = Semaphore(8)
        ranked.forEach { chartArtist ->
            launch {
                val found = gate.withPermit {
                    withTimeoutOrNull(4_500L) {
                        (resolver.artist(chartArtist) as? Resolution.Found)?.item
                    }
                } ?: return@launch
                if (found.id.isBlank()) return@launch
                applyHydratedArtist(
                    stableKey = "chart:${chartArtist.key}",
                    resolved = found,
                )
            }
        }
    }

    private suspend fun applyHydratedArtist(stableKey: String, resolved: ArtistItem) {
        val bestThumb = resolved.thumbnail?.takeIf { it.isNotBlank() }
        listMutex.withLock {
            val current = suggested.value
            val index = current.indexOfFirst { it.stableKey == stableKey }
            if (index >= 0) {
                val updated = current.toMutableList()
                val existing = updated[index]
                updated[index] = existing.copy(
                    resolvedId = resolved.id,
                    channelId = resolved.channelId ?: existing.channelId,
                    thumbnailUrl = bestThumb ?: existing.thumbnailUrl,
                )
                suggested.value = updated
            }

            val sel = selected.value[stableKey]
            if (sel != null) {
                val nextSel = LinkedHashMap(selected.value)
                nextSel[stableKey] = sel.copy(
                    resolvedId = resolved.id,
                    channelId = resolved.channelId ?: sel.channelId,
                    thumbnailUrl = bestThumb ?: sel.thumbnailUrl,
                )
                selected.value = nextSel
            }
        }
    }

    private suspend fun mergeSuggested(incoming: List<OnboardingArtist>) {
        if (incoming.isEmpty()) return
        listMutex.withLock {
            val combined = ArrayList(suggested.value)
            val nameToIndex = HashMap<String, Int>(combined.size + incoming.size)
            val seenKeys = HashSet<String>(combined.size + incoming.size)

            combined.forEachIndexed { idx, item ->
                seenKeys.add(item.stableKey)
                nameToIndex[item.name.trim().lowercase(Locale.ROOT)] = idx
            }

            for (item in incoming) {
                val norm = item.name.trim().lowercase(Locale.ROOT)
                val existingIdx = nameToIndex[norm]
                if (existingIdx != null) {
                    val current = combined[existingIdx]
                    if (current.resolvedId == null && item.resolvedId != null) {
                        combined[existingIdx] = current.copy(
                            resolvedId = item.resolvedId,
                            channelId = item.channelId ?: current.channelId,
                            thumbnailUrl = item.thumbnailUrl?.takeIf { it.isNotBlank() } ?: current.thumbnailUrl,
                        )
                    }
                    continue
                }
                if (combined.size >= MAX_SUGGESTED_ARTISTS) break
                if (seenKeys.add(item.stableKey)) {
                    nameToIndex[norm] = combined.size
                    combined.add(item)
                }
            }
            suggested.value = combined
        }
    }

    private suspend fun fetchAppleCountryChart(storefront: String): List<ChartArtist> =
        withTimeoutOrNull(10_000L) {
            runCatching {
                val chart = charts.cached(storefront, ChartKind.Songs)
                    ?: charts.get(storefront, ChartKind.Songs).chart
                    ?: return@runCatching emptyList()
                ChartArtistRanking.rank(chart.entries).take(MAX_SUGGESTED_ARTISTS)
            }.getOrDefault(emptyList())
        }.orEmpty()

    private data class YouTubeChartArtists(
        val directArtists: List<OnboardingArtist>,
        val songArtistNames: List<String>,
    )

    private suspend fun fetchYouTubeChartArtists(): YouTubeChartArtists =
        withTimeoutOrNull(5_500L) {
            runCatching {
                val sections = YouTube.getChartsPage().getOrNull()?.sections.orEmpty()
                val items = sections.flatMap { it.items }
                val direct = items.filterIsInstance<ArtistItem>().mapNotNull { toOnboardingArtist(it) }
                val songArtists = items.flatMap { item ->
                    when (item) {
                        is SongItem -> item.artists.map { it.name }
                        is AlbumItem -> item.artists?.map { it.name }.orEmpty()
                        else -> emptyList()
                    }
                }.map { it.trim() }.filter { it.isNotBlank() && isValidArtistName(it) }.distinct()
                YouTubeChartArtists(directArtists = direct, songArtistNames = songArtists)
            }.getOrNull() ?: YouTubeChartArtists(emptyList(), emptyList())
        } ?: YouTubeChartArtists(emptyList(), emptyList())

    private suspend fun fetchCountryHomeArtistNames(): List<String> =
        withTimeoutOrNull(5_000L) {
            runCatching {
                val sections = YouTube.home().getOrNull()?.sections.orEmpty()
                sections.flatMap { it.items }.flatMap { item ->
                    when (item) {
                        is ArtistItem -> listOf(item.title)
                        is SongItem -> item.artists.map { it.name }
                        is AlbumItem -> item.artists?.map { it.name }.orEmpty()
                        else -> emptyList()
                    }
                }.map { it.trim() }.filter { it.isNotBlank() && isValidArtistName(it) }.distinct()
            }.getOrDefault(emptyList())
        }.orEmpty()

    private suspend fun resolveNamedArtists(names: List<String>): List<OnboardingArtist> {
        val gate = Semaphore(6)
        return coroutineScope {
            names.map { name ->
                async {
                    gate.withPermit {
                        withTimeoutOrNull(3_500L) {
                            val items = YouTube.search(name, YouTube.SearchFilter.FILTER_ARTIST)
                                .getOrNull()
                                ?.items
                                .orEmpty()
                                .filterIsInstance<ArtistItem>()
                            val best = items.firstOrNull { it.title.equals(name, ignoreCase = true) }
                                ?: items.firstOrNull { isValidArtistName(it.title) }
                            best?.let { toOnboardingArtist(it) }
                        }
                    }
                }
            }.awaitAll().filterNotNull()
        }
    }

    private suspend fun fetchSearchArtists(query: String, limit: Int): List<OnboardingArtist> =
        withTimeoutOrNull(4_500L) {
            runCatching {
                YouTube.search(query, YouTube.SearchFilter.FILTER_ARTIST)
                    .getOrNull()
                    ?.items
                    .orEmpty()
                    .filterIsInstance<ArtistItem>()
                    .mapNotNull { toOnboardingArtist(it) }
                    .take(limit)
            }.getOrDefault(emptyList())
        }.orEmpty()

    fun search(query: String) {
        searchJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            searchResults.value = emptyList()
            searching.value = false
            return
        }
        searching.value = true
        searchJob = viewModelScope.launch(Dispatchers.IO) {
            delay(250)
            val found = runCatching {
                YouTube.search(trimmed, YouTube.SearchFilter.FILTER_ARTIST)
                    .getOrNull()
                    ?.items
                    .orEmpty()
                    .filterIsInstance<ArtistItem>()
                    .mapNotNull { item ->
                        if (item.id.isBlank() || item.title.isBlank()) null
                        else OnboardingArtist(
                            stableKey = item.id,
                            resolvedId = item.id,
                            name = item.title,
                            thumbnailUrl = item.thumbnail,
                            channelId = item.channelId,
                        )
                    }
                    .distinctBy { it.stableKey }
                    .take(24)
            }.getOrDefault(emptyList())
            searchResults.value = found
            searching.value = false
        }
    }

    fun isSelected(artist: OnboardingArtist, map: Map<String, OnboardingArtist>): Boolean {
        if (artist.stableKey in map) return true
        val rid = artist.resolvedId
        if (!rid.isNullOrBlank() && map.values.any { it.resolvedId == rid }) return true
        val norm = artist.name.trim().lowercase(Locale.ROOT)
        return map.values.any { it.name.trim().lowercase(Locale.ROOT) == norm }
    }

    fun toggleArtist(artist: OnboardingArtist) {
        if (saving.value) return
        val next = LinkedHashMap(selected.value)
        val norm = artist.name.trim().lowercase(Locale.ROOT)
        val matchingKey = next.entries.firstOrNull { (k, v) ->
            k == artist.stableKey ||
                (!artist.resolvedId.isNullOrBlank() && v.resolvedId == artist.resolvedId) ||
                v.name.trim().lowercase(Locale.ROOT) == norm
        }?.key
        if (matchingKey != null) {
            next.remove(matchingKey)
        } else {
            next[artist.stableKey] = artist
        }
        selected.value = next
    }

    fun skip(onFinish: () -> Unit) {
        if (saving.value) return
        onFinish()
    }

    fun saveAndFinish(onFinish: () -> Unit) {
        if (saving.value) return
        val picked = selected.value.values.toList()
        if (picked.isEmpty()) {
            onFinish()
            return
        }
        saving.value = true
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val resolvedPicked = coroutineScope {
                        picked.map { artist ->
                            async {
                                if (!artist.resolvedId.isNullOrBlank()) return@async artist
                                val found = withTimeoutOrNull(3_500L) {
                                    artist.chartArtist?.let { (resolver.artist(it) as? Resolution.Found)?.item }
                                        ?: YouTube.search(artist.name, YouTube.SearchFilter.FILTER_ARTIST)
                                            .getOrNull()
                                            ?.items
                                            ?.filterIsInstance<ArtistItem>()
                                            ?.firstOrNull { it.id.isNotBlank() }
                                }
                                found?.let {
                                    artist.copy(
                                        resolvedId = it.id,
                                        channelId = it.channelId ?: artist.channelId,
                                        thumbnailUrl = it.thumbnail?.takeIf { u -> u.isNotBlank() } ?: artist.thumbnailUrl,
                                    )
                                }
                            }
                        }.awaitAll().filterNotNull().distinctBy { it.resolvedId ?: it.stableKey }
                    }

                    val now = LocalDateTime.now()
                    val saveable = resolvedPicked.filter { !it.resolvedId.isNullOrBlank() }
                    database.query {
                        saveable.forEachIndexed { index, artist ->
                            val id = artist.resolvedId ?: return@forEachIndexed
                            val existing = getArtistById(id)
                            if (existing == null) {
                                insert(
                                    ArtistEntity(
                                        id = id,
                                        name = artist.name,
                                        thumbnailUrl = artist.thumbnailUrl,
                                        channelId = artist.channelId,
                                        bookmarkedAt = now.minusSeconds(index.toLong()),
                                    )
                                )
                            } else if (existing.bookmarkedAt == null || (existing.thumbnailUrl == null && artist.thumbnailUrl != null)) {
                                update(
                                    existing.copy(
                                        thumbnailUrl = existing.thumbnailUrl ?: artist.thumbnailUrl,
                                        channelId = existing.channelId ?: artist.channelId,
                                        bookmarkedAt = existing.bookmarkedAt ?: now.minusSeconds(index.toLong()),
                                    )
                                )
                            }
                        }
                    }
                    saveable.forEach { artist ->
                        val id = artist.resolvedId ?: return@forEach
                        intelligence.setFeedback(FeedbackKind.SeedArtist, id, artist.name)
                    }
                    context.dataStore.edit { prefs ->
                        prefs[PickArtistsDismissedKey] = true
                    }
                    val ids = saveable.mapNotNull { it.resolvedId }
                    if (ids.isNotEmpty()) {
                        withTimeoutOrNull(4_000L) {
                            remote.fetchArtistSongs(ids)
                        }
                    }
                }
            } finally {
                saving.value = false
                onFinish()
            }
        }
    }

    private fun toOnboardingArtist(item: ArtistItem, fallbackArtwork: String? = null): OnboardingArtist? {
        if (item.id.isBlank() || item.title.isBlank()) return null
        if (!isValidArtistName(item.title)) return null
        val photo = item.thumbnail?.takeIf { it.isNotBlank() } ?: fallbackArtwork?.takeIf { it.isNotBlank() } ?: return null
        return OnboardingArtist(
            stableKey = item.id,
            resolvedId = item.id,
            name = item.title,
            thumbnailUrl = photo,
            channelId = item.channelId,
        )
    }

    private fun upgradeArtworkSize(url: String?): String? {
        if (url.isNullOrBlank()) return url
        return url
            .replace("/100x100bb.", "/300x300bb.")
            .replace("/100x100bb-", "/300x300bb-")
    }

    private fun isValidArtistName(name: String): Boolean {
        val lower = name.trim().lowercase(Locale.ROOT)
        if (lower.isEmpty()) return false
        return NON_ARTIST_NAME_TOKENS.none { token ->
            lower == token || lower.endsWith(" $token")
        }
    }
}

/**
 * First-run experience: Shiny's emblem launches centered, glides smoothly into Home's
 * top-left corner, and opens the country-based Build your Home artist picker (with Skip).
 */
@Composable
fun LiquidOnboarding(
    onFinish: () -> Unit,
    viewModel: LiquidOnboardingViewModel = hiltViewModel(),
) {
    val colors = Liquid.colors
    val density = LocalDensity.current
    val topInset = statusBarHeight()
    val navBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val countryName by viewModel.countryName.collectAsState()
    val suggested by viewModel.suggested.collectAsState()
    val searchResults by viewModel.searchResults.collectAsState()
    val loading by viewModel.loading.collectAsState()
    val searching by viewModel.searching.collectAsState()
    val selected by viewModel.selected.collectAsState()
    val saving by viewModel.saving.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }

    // Animation timeline: emblem center entrance -> smooth flight to top-left -> artist picker reveal.
    val emblemAlpha = remember { Animatable(0f) }
    val emblemScale = remember { Animatable(0.84f) }
    val flight = remember { Animatable(0f) }
    val contentReveal = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        launch { emblemAlpha.animateTo(1f, tween(220, easing = FastOutSlowInEasing)) }
        emblemScale.animateTo(1f, tween(260, easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)))
        delay(160)
        launch {
            flight.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 720, easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)),
            )
        }
        delay(320)
        contentReveal.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 440, easing = CubicBezierEasing(0.2f, 0.9f, 0.3f, 1f)),
        )
    }

    val gridState: LazyGridState = rememberLazyGridState()
    val hideRangePx = with(density) { 160.dp.toPx() }
    val headerAlpha by remember(hideRangePx) {
        derivedStateOf {
            if (gridState.firstVisibleItemIndex > 0) 0f
            else (1f - (gridState.firstVisibleItemScrollOffset / hideRangePx) * 1.15f).coerceIn(0f, 1f)
        }
    }

    val backdrop = rememberLayerBackdrop {
        drawRect(colors.background)
        drawContent()
    }

    val extraSelected = remember(selected, suggested) {
        val suggestedKeys = suggested.mapTo(HashSet()) { it.stableKey }
        val suggestedResolved = suggested.mapNotNullTo(HashSet()) { it.resolvedId }
        val suggestedNames = suggested.mapTo(HashSet()) { it.name.trim().lowercase(Locale.ROOT) }
        selected.values.filterNot {
            it.stableKey in suggestedKeys ||
                (!it.resolvedId.isNullOrBlank() && it.resolvedId in suggestedResolved) ||
                it.name.trim().lowercase(Locale.ROOT) in suggestedNames
        }
    }
    val displayedArtists = if (query.isNotBlank()) searchResults else extraSelected + suggested
    val blockUnderlyingClicks = remember { MutableInteractionSource() }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .clickable(interactionSource = blockUnderlyingClicks, indication = null) {},
    ) {
        val startSize = 114.dp
        val endSize = 34.dp
        val startX = (maxWidth - startSize) / 2f
        val startY = (maxHeight - startSize) / 2f
        val endX = HomeInset - 8.dp
        val endY = topInset + 14.dp

        val flightProgress = flight.value
        val currentSize = lerp(startSize, endSize, flightProgress)
        val arcLift = kotlin.math.sin(flightProgress * Math.PI).toFloat() * 14f
        val currentX = lerp(startX, endX, flightProgress)
        val currentY = lerp(startY, endY, flightProgress) - arcLift.dp

        if (flightProgress < 0.98f) {
            val haloAlpha = emblemAlpha.value * (1f - flightProgress) * if (colors.isDark) 0.24f else 0.16f
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(colors.accent.copy(alpha = haloAlpha), Color.Transparent),
                            radius = with(density) { 210.dp.toPx() },
                        )
                    )
            )
        }

        val reduceMotion = rememberReducedMotion()
        val fontScale = density.fontScale
        val columns = when {
            maxWidth < 360.dp || fontScale >= 1.3f -> 2
            maxWidth >= 600.dp -> 4
            else -> 3
        }
        val horizontalPad = if (maxWidth < 360.dp) 14.dp else 20.dp
        val bubbleSize = ((maxWidth - horizontalPad * 2 - 10.dp * (columns - 1)) / columns * 0.84f)
            .coerceIn(72.dp, 96.dp)
        val nameMaxLines = if (fontScale >= 1.3f) 3 else 2

        val reveal = contentReveal.value
        if (reveal > 0.01f) {
            // Captured scrollable grid (header, subtitle, and search bar scroll smoothly out on scroll).
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .layerBackdrop(backdrop)
                    .graphicsLayer {
                        alpha = reveal
                        translationY = with(density) { ((1f - reveal) * 24.dp.toPx()) }
                    },
            ) {
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Fixed(columns),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = horizontalPad,
                        end = horizontalPad,
                        top = topInset + endSize + 24.dp,
                        bottom = navBottomInset + 108.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item(
                        key = "onboarding_header",
                        span = { GridItemSpan(maxLineSpan) },
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                                .graphicsLayer {
                                    alpha = headerAlpha
                                    val lift = (1f - headerAlpha) * with(density) { 18.dp.toPx() }
                                    translationY = -lift
                                },
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp)) {
                                Text(
                                    text = stringResource(R.string.onboarding_artists_title),
                                    style = LiquidTypography.title1,
                                    color = colors.label,
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = countryName?.let {
                                        stringResource(R.string.onboarding_artists_subtitle_country, it)
                                    } ?: stringResource(R.string.onboarding_artists_subtitle),
                                    style = LiquidTypography.subheadline,
                                    color = colors.secondaryLabel,
                                )
                            }

                            Spacer(Modifier.height(16.dp))

                            LiquidSearchField(
                                value = query,
                                onValueChange = {
                                    query = it
                                    viewModel.search(it)
                                },
                                placeholder = stringResource(R.string.onboarding_artists_search),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(0.75.dp, colors.glassRim, CircleShape),
                            )
                        }
                    }

                    if ((loading || searching) && displayedArtists.isEmpty()) {
                        items(12) {
                            OnboardingArtistSkeleton(bubbleSize = bubbleSize, reduceMotion = reduceMotion)
                        }
                    } else if (displayedArtists.isEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 48.dp, horizontal = 16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = stringResource(
                                        if (query.isNotBlank()) R.string.onboarding_artists_no_matches
                                        else R.string.onboarding_artists_empty
                                    ),
                                    style = LiquidTypography.subheadline,
                                    color = colors.secondaryLabel,
                                    textAlign = TextAlign.Center,
                                )
                                if (query.isBlank()) {
                                    Spacer(Modifier.height(14.dp))
                                    LiquidButton(
                                        text = stringResource(R.string.onboarding_artists_retry),
                                        tone = ButtonTone.Tinted,
                                        height = 38.dp,
                                        onClick = { viewModel.retryLoad() },
                                    )
                                }
                            }
                        }
                    } else {
                        items(displayedArtists, key = { it.stableKey }) { artist ->
                            val isSelected = viewModel.isSelected(artist, selected)
                            OnboardingArtistBubble(
                                artist = artist,
                                selected = isSelected,
                                bubbleSize = bubbleSize,
                                nameMaxLines = nameMaxLines,
                                reduceMotion = reduceMotion,
                                onClick = { viewModel.toggleArtist(artist) },
                            )
                        }
                    }
                }
            }

            // Minimal pinned top bar with logo space + Skip glass button (sits ABOVE layerBackdrop).
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .graphicsLayer { alpha = reveal }
                    .background(
                        Brush.verticalGradient(
                            0f to colors.background,
                            0.72f to colors.background.copy(alpha = 0.9f),
                            1f to Color.Transparent,
                        )
                    )
                    .padding(top = topInset + 14.dp, start = HomeInset, end = 24.dp, bottom = 14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Spacer(Modifier.size(endSize))
                    LiquidButton(
                        text = stringResource(R.string.onboarding_artists_skip),
                        tone = ButtonTone.Glass,
                        height = 34.dp,
                        backdrop = backdrop,
                        enabled = !saving,
                        onClick = { viewModel.skip(onFinish) },
                    )
                }
            }

            // Bottom floating Glass CTA dock sits ABOVE layerBackdrop.
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .graphicsLayer {
                        alpha = reveal
                        translationY = with(density) { ((1f - reveal) * 24.dp.toPx()) }
                    }
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            0.38f to colors.background.copy(alpha = 0.84f),
                            1f to colors.background,
                        )
                    )
                    .padding(
                        start = 24.dp,
                        end = 24.dp,
                        top = 20.dp,
                        bottom = navBottomInset + 16.dp,
                    ),
            ) {
                val count = selected.size
                val remaining = (MIN_REQUIRED_ARTISTS - count).coerceAtLeast(0)
                val ready = remaining == 0
                val label = when {
                    saving -> stringResource(R.string.onboarding_artists_saving)
                    count == 0 -> stringResource(R.string.onboarding_artists_pick_n, MIN_REQUIRED_ARTISTS)
                    !ready -> stringResource(R.string.onboarding_artists_more_n, remaining)
                    else -> stringResource(R.string.onboarding_artists_continue, count)
                }

                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    LiquidButton(
                        text = label,
                        tone = if (ready) ButtonTone.Filled else ButtonTone.Glass,
                        height = 54.dp,
                        enabled = ready && !saving,
                        contentColor = if (ready) colors.onAccent else colors.secondaryLabel,
                        backdrop = backdrop,
                        onClick = { viewModel.saveAndFinish(onFinish) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (saving) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 22.dp),
                            horizontalArrangement = Arrangement.Start,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = colors.onAccent,
                                strokeWidth = 2.dp,
                            )
                        }
                    }
                }
            }
        }

        // Animated winged Shiny emblem rendered sharp from center to exact Home top-left slot.
        Icon(
            painter = painterResource(R.drawable.ic_launcher_nobg),
            contentDescription = stringResource(R.string.liquid_home),
            tint = colors.label,
            modifier = Modifier
                .align(Alignment.TopStart)
                .offset {
                    IntOffset(
                        x = with(density) { currentX.toPx() }.roundToInt(),
                        y = with(density) { currentY.toPx() }.roundToInt(),
                    )
                }
                .size(currentSize)
                .graphicsLayer {
                    alpha = emblemAlpha.value
                    val s = emblemScale.value
                    scaleX = s
                    scaleY = s
                },
        )
    }
}

@Composable
private fun OnboardingArtistBubble(
    artist: OnboardingArtist,
    selected: Boolean,
    bubbleSize: Dp,
    nameMaxLines: Int,
    reduceMotion: Boolean,
    onClick: () -> Unit,
) {
    val colors = Liquid.colors
    val interaction = remember { MutableInteractionSource() }
    val selectedScale by animateFloatAsState(
        targetValue = if (!reduceMotion && selected) 1.04f else 1f,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMedium),
        label = "artistSelectScale",
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(interactionSource = interaction)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            ),
    ) {
        Box(
            modifier = Modifier
                .size(bubbleSize)
                .graphicsLayer {
                    scaleX = selectedScale
                    scaleY = selectedScale
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(colors.secondaryGroupedBackground)
                    .border(
                        width = if (selected) 2.5.dp else 0.75.dp,
                        color = if (selected) colors.accent else colors.glassRim,
                        shape = CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = artist.name.take(2).uppercase(),
                    style = LiquidTypography.title3.copy(fontSize = 18.sp),
                    color = colors.secondaryLabel,
                )
                if (!artist.thumbnailUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = artist.thumbnailUrl.resize(300, 300),
                        contentDescription = artist.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                if (selected) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(colors.accent.copy(alpha = 0.18f)),
                    )
                }
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = selected,
                enter = if (reduceMotion) fadeIn(tween(120)) else scaleIn(spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMedium)) + fadeIn(tween(150)),
                exit = if (reduceMotion) fadeOut(tween(100)) else scaleOut(tween(120)) + fadeOut(tween(100)),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(2.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(colors.accent)
                        .border(2.dp, colors.background, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = colors.onAccent,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        Text(
            text = artist.name,
            style = LiquidTypography.footnote.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = if (selected) colors.label else colors.secondaryLabel,
            maxLines = nameMaxLines,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

@Composable
private fun OnboardingArtistSkeleton(
    bubbleSize: Dp,
    reduceMotion: Boolean,
) {
    val colors = Liquid.colors
    val pulse = if (reduceMotion) {
        0.5f
    } else {
        rememberInfiniteTransition(label = "skeletonPulse").animateFloat(
            initialValue = 0.35f,
            targetValue = 0.72f,
            animationSpec = infiniteRepeatable(
                animation = tween(850, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "alpha",
        ).value
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(
            modifier = Modifier
                .size(bubbleSize)
                .clip(CircleShape)
                .background(colors.tertiaryFill.copy(alpha = pulse))
                .border(0.75.dp, colors.glassRim, CircleShape),
        )
        Spacer(Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .width(64.dp)
                .height(12.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(colors.tertiaryFill.copy(alpha = pulse)),
        )
    }
}
