package com.shiny.music.viewmodels

import com.shiny.music.home.artistGroups
import com.shiny.music.home.HomeSources
import com.shiny.music.home.HomeFeedStore
import com.shiny.music.home.HomeLive
import com.shiny.music.home.RecRowKind
import com.shiny.music.home.RecommendationRowSection
import com.shiny.music.home.HomeRules
import com.shiny.music.home.TasteMath
import com.shiny.music.home.ListeningSignals
import com.shiny.music.playback.PlayerConnection
import com.shiny.music.models.MediaMetadata
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.update
import android.os.SystemClock
import java.util.concurrent.ConcurrentHashMap
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.music.innertube.YouTube
import com.music.innertube.utils.parseCookieString
import androidx.datastore.preferences.core.edit
import com.shiny.music.constants.HideExplicitKey
import com.shiny.music.constants.PersonalisedRecommendationsKey
import com.shiny.music.constants.PickArtistsDismissedKey
import com.shiny.music.constants.RecommendationStyleKey
import com.shiny.music.constants.HideVideoSongsKey
import com.shiny.music.constants.HomeChartsCountryKey
import com.shiny.music.constants.HomeChartsGlobalKey
import com.shiny.music.constants.InnerTubeCookieKey
import com.shiny.music.constants.QuickPicks
import com.shiny.music.constants.QuickPicksKey
import com.shiny.music.constants.ShowSpeedDialKey
import com.shiny.music.db.MusicDatabase
import com.shiny.music.extensions.toEnum
import com.shiny.music.home.Daypart
import com.shiny.music.home.HomeCharts
import com.shiny.music.home.HomeContext
import com.shiny.music.home.HomeFeed
import com.shiny.music.home.HomeFeedBuilder
import com.shiny.music.home.HomeInterest
import com.shiny.music.home.HomeInterestStore
import com.shiny.music.home.HomeImpressions
import com.shiny.music.home.HomeRemoteRepository
import com.shiny.music.home.HomeSection
import com.shiny.music.intelligence.IntelligenceRepository
import com.shiny.music.spotifyimport.SpotifyMixesRepository
import com.shiny.music.constants.SpotifyHomeMixesKey
import com.shiny.music.constants.SpotifySpDcKey
import com.shiny.music.home.HomeSignals
import com.shiny.music.home.HomeSignalsLoader
import com.shiny.music.home.homeOnlineFlow
import com.shiny.music.home.homeWallNowMs
import com.shiny.music.utils.PerfTrace
import com.shiny.music.utils.SyncUtils
import com.shiny.music.utils.dataStore
import com.shiny.music.utils.reportException
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDateTime
import javax.inject.Inject

/**
 * Home's single source of truth: one [feed] assembled by [HomeFeedBuilder] from
 *
 * - **Room** — read by [HomeSignalsLoader] as aggregates, again only when a play, like,
 *   download, save or playlist actually changes something (`homeInvalidation`), the part of
 *   the day turns, or the listener pulls to refresh;
 * - **the network** — one cached block ([HomeRemoteRepository]) whose parts refresh on their
 *   own schedule, only while Home is on screen and the device is online;
 * - **the moment** — the part of the day, connectivity and the content filters.
 *
 * Nothing runs while nothing is watching: the feed pipeline is shared `WhileSubscribed`, so
 * the activity-scoped instance costs nothing while another tab is open.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HomeViewModel @Inject constructor(
    @ApplicationContext val context: Context,
    val database: MusicDatabase,
    val syncUtils: SyncUtils,
    /** Shared with the New tab, which reads the same cached block (see `AppModule`). */
    private val remote: HomeRemoteRepository,
    /** The listener's own Spotify mixes, when a Spotify account is connected. */
    private val spotifyMixes: SpotifyMixesRepository,
    val intelligence: IntelligenceRepository,
) : ViewModel() {
    private companion object {
        /** Failsafe ceiling on a pull to refresh; a healthy one finishes far inside it. */
        const val REFRESH_CEILING_MS = 30_000L
        const val RELATED_TOP_UP_BELOW = 12
    }

    private data class Prefs(
        val hideExplicit: Boolean,
        val hideVideoSongs: Boolean,
        val showPinned: Boolean,
        val discoverFromLastSong: Boolean,
        val chartScopes: List<String>,
        val accountKey: String?,
        /** A cookie that actually signs someone in, not merely a saved one. */
        val youtubeSignedIn: Boolean,
        val pickArtistsDismissed: Boolean,
    )

    private data class Moment(val epochDay: Long, val daypart: Daypart)

    private data class SignalsKey(
        val moment: Moment,
        val nonce: Int,
        val prefs: SignalPrefs,
        val invalidation: String,
        val localNonce: Int,
    )

    private data class SignalPrefs(
        val discoverFromLastSong: Boolean,
        val hideExplicit: Boolean,
        val hideVideoSongs: Boolean,
        val style: String?,
        val personalised: Boolean,
    )

    private val loader = HomeSignalsLoader(database, intelligence)

    /**
     * What the listener reaches for on Home. The listen history cannot see that someone
     * opens the charts every morning or lives in moods, and [HomeOrder] needs to know.
     */
    private val interest = HomeInterestStore(context, viewModelScope)

    val isRefreshing = MutableStateFlow(false)
    val accountName = MutableStateFlow("Guest")
    val accountImageUrl = MutableStateFlow<String?>(null)

    /** Set by the screen while Home is resumed; network refreshes only happen then. */
    private val visible = MutableStateFlow(false)
    private val refreshNonce = MutableStateFlow(0)
    private val localNonce = MutableStateFlow(0)
    private val lastSignals = MutableStateFlow<HomeSignals?>(null)
    private val relatedAttempted = mutableSetOf<String>()
    private val artistsAttempted = mutableSetOf<String>()

    /** Read once: the network and SIM country do not change under a running Home. */
    private val detectedCountry by lazy { HomeCharts.detectCountry(context) }

    private val prefs = context.dataStore.data.map { p ->
        Prefs(
            hideExplicit = p[HideExplicitKey] ?: false,
            hideVideoSongs = p[HideVideoSongsKey] ?: false,
            showPinned = p[ShowSpeedDialKey] ?: true,
            discoverFromLastSong = p[QuickPicksKey].toEnum(QuickPicks.QUICK_PICKS) == QuickPicks.LAST_LISTEN,
            chartScopes = HomeCharts.scopes(p[HomeChartsCountryKey], p[HomeChartsGlobalKey] ?: true, detectedCountry),
            accountKey = p[InnerTubeCookieKey]?.takeIf { it.isNotEmpty() }?.hashCode()?.toString(),
            youtubeSignedIn = p[InnerTubeCookieKey]?.let { "SAPISID" in parseCookieString(it) } == true,
            pickArtistsDismissed = p[PickArtistsDismissedKey] ?: false,
        )
    }.distinctUntilChanged()

    private val signalPrefs = context.dataStore.data.map { p ->
        SignalPrefs(
            discoverFromLastSong = p[QuickPicksKey].toEnum(QuickPicks.QUICK_PICKS) == QuickPicks.LAST_LISTEN,
            hideExplicit = p[HideExplicitKey] ?: false,
            hideVideoSongs = p[HideVideoSongsKey] ?: false,
            style = p[RecommendationStyleKey],
            personalised = p[PersonalisedRecommendationsKey] ?: true,
        )
    }.distinctUntilChanged()

    val online: StateFlow<Boolean> = context.homeOnlineFlow()
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    /** The part of the day, re-read every minute while Home is watched. */
    private val moment = flow {
        while (true) {
            val now = LocalDateTime.now()
            emit(Moment(now.toLocalDate().toEpochDay(), Daypart.of(now.hour)))
            delay(60_000)
        }
    }.distinctUntilChanged().shareIn(viewModelScope, SharingStarted.WhileSubscribed(), replay = 1)

    private val signals = combine(
        moment,
        refreshNonce,
        signalPrefs,
        database.homeInvalidation().distinctUntilChanged(),
        localNonce,
    ) { m, nonce, signalPrefs, invalidation, local -> SignalsKey(m, nonce, signalPrefs, invalidation, local) }
        .distinctUntilChanged()
        .mapLatest { key ->
            try {
                loader.load(
                    contextFor(key.moment, key.nonce, online = true, prefs = null, fromLast = key.prefs.discoverFromLastSong)
                        .copy(hideExplicit = key.prefs.hideExplicit, hideVideoSongs = key.prefs.hideVideoSongs)
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Keep what Home already shows rather than blanking it over one failed read.
                reportException(e)
                lastSignals.value ?: HomeSignals.Empty
            }
        }
        .onEach { lastSignals.value = it }

    /**
     * The moment, the refresh counter and what the listener reaches for, as one upstream.
     *
     * Noting an interest moves a saturating weight by a fraction of a percent, and
     * rebuilding the whole feed for that would be pure waste — so this only passes a change
     * on once it is large enough to reorder anything (5% of a lean).
     */
    private val occasion = combine(
        moment,
        refreshNonce,
        interest.state.distinctUntilChangedBy { i -> HomeInterest.Kind.entries.map { (i.lean(it) * 20).toInt() } },
    ) { m, nonce, interest -> Triple(m, nonce, interest) }

    /** Off when the setting is off or Spotify is logged out, without waiting for a refresh to clear the mixes. */
    private val spotifyShown = context.dataStore.data
        .map { p -> (p[SpotifyHomeMixesKey] ?: true) && !p[SpotifySpDcKey].isNullOrBlank() }
        .distinctUntilChanged()

    private val network = combine(remote.state, spotifyMixes.state, spotifyShown) { remote, spotify, shown ->
        remote to (if (shown) spotify?.mixes.orEmpty() else emptyList())
    }

    val feed: StateFlow<HomeFeed?> = combine(
        signals,
        network,
        online,
        prefs,
        occasion,
    ) { signals, (remote, spotify), online, prefs, (m, nonce, interest) ->
        PerfTrace.async(PerfTrace.FEED_BUILD) {
            HomeFeedBuilder.build(signals, remote, contextFor(m, nonce, online, prefs, prefs.discoverFromLastSong), interest, spotify)
        }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val sources = HomeSources(database, intelligence::homeRulesNow)
    @Volatile private var rules = HomeRules.None
    private val store = HomeFeedStore(context)
    val live = MutableStateFlow(HomeLive())
    private val categoryParts = ConcurrentHashMap<RecRowKind, List<RecommendationRowSection>>()
    private val loadMutex = Mutex()
    private val listeningRefresh = Mutex()
    @Volatile private var reloadRequested = false
    @Volatile private var lastLoadAt = 0L

    val homeFeed: StateFlow<HomeFeed?> get() = feed

    // init, pull to refresh and a listening refresh can all ask at once; a request landing
    // mid-load just queues one more pass
    private suspend fun load() {
        if (!loadMutex.tryLock()) {
            reloadRequested = true
            return
        }
        try {
            do {
                reloadRequested = false
                loadOnce()
            } while (reloadRequested)
        } finally {
            loadMutex.unlock()
        }
    }

    private suspend fun loadOnce() {
        ListeningSignals.markRefreshed()
        sources.forgetPages()
        loadLocal()
        if (online.value) {
            context.dataStore.data.first()[InnerTubeCookieKey]?.takeIf { it.isNotEmpty() }?.let { YouTube.cookie = it }
            // each source on its own, one failing request must not take the others down
            supervisorScope {
                launchSafely { loadDiscover() }
                launchSafely { loadSimilar() }
                launchSafely {
                    val v = sources.community()
                    if (v.isNotEmpty()) {
                        live.update { it.copy(community = v) }
                        store.saveCommunity(v)
                    }
                }
                launchSafely {
                    val v = sources.youtubeHome()
                    if (v.isNotEmpty()) {
                        live.update { it.copy(shelves = v) }
                        store.saveShelves(v)
                    }
                }
                launchSafely {
                    // youtube's chart page is empty in some regions; the charts home already keeps stand in
                    val v = sources.hits().ifEmpty { remote.state.value?.charts?.firstOrNull()?.songs?.take(20).orEmpty() }
                    if (v.isNotEmpty()) {
                        live.update { it.copy(hits = v) }
                        store.saveHits(v)
                    }
                }
                launchSafely { loadCategories() }
                launchSafely {
                    val seeds = intelligence.feedback().first()
                        .filter { it.kind == com.shiny.music.intelligence.FeedbackKind.SeedArtist.name }
                        .map { it.targetId }
                    val v = sources.starter(seeds)
                    live.update { it.copy(starter = v) }
                }
                if (YouTube.cookie != null) {
                    launchSafely {
                        val v = sources.accountPlaylists()
                        if (v.isNotEmpty()) live.update { it.copy(accountPlaylists = v) }
                    }
                }
            }
        }
        live.update { it.copy(loaded = true) }
        lastLoadAt = SystemClock.elapsedRealtime()
        live.value.let { l ->
            android.util.Log.d("HomeFeed", "loaded: discover=${l.discover.size} similar=${l.similar.size} community=${l.community.size} videos=${l.musicVideos.size} rows=${l.categories.size} shelves=${l.shelves.size} hits=${l.hits.size} playlists=${l.accountPlaylists.size}")
        }
    }

    private suspend fun loadLocal() {
        val l = sources.local(HomeLive())
        live.update {
            it.copy(
                lastPlayed = l.lastPlayed,
                history = l.history,
                mostPlayed = l.mostPlayed,
                forgotten = l.forgotten,
                keepListening = l.keepListening,
                jumpBackIn = l.jumpBackIn,
                localPlaylists = l.localPlaylists,
            )
        }
    }

    private suspend fun loadDiscover() {
        val v = sources.discover()
        if (v.isNotEmpty()) live.update { rules.visible(it.copy(discover = v)) }
    }

    private suspend fun loadSimilar() {
        val v = sources.similar()
        if (v.isNotEmpty()) live.update { rules.visible(it.copy(similar = v, artistGroups = artistGroups(v))) }
    }

    private suspend fun loadVideos() {
        val videos = sources.artistVideos()
        // nothing back keeps what's on screen
        if (videos.isNotEmpty()) {
            live.update { it.copy(musicVideos = videos) }
            store.saveVideos(videos)
        }
    }

    // each kind shows as soon as it's ready instead of waiting on the slowest
    private suspend fun loadCategories() {
        val r = sources.recommender
        val profile = r.profile()
        val artistSeeds = profile.topArtists.take(8).shuffled().take(3)
        supervisorScope {
            launchSafely { publish(RecRowKind.BecauseYouLike, r.becauseYouLike(profile, profile.songSeeds.take(4))) }
            launchSafely { publish(RecRowKind.MoreLike, r.moreLike(profile, artistSeeds)) }
            launchSafely {
                val g = r.genres(profile)
                publish(RecRowKind.Genre, g.filter { it.kind == RecRowKind.Genre })
                publish(RecRowKind.NewGenre, g.filter { it.kind == RecRowKind.NewGenre })
            }
            launchSafely { r.newFromArtists(profile)?.let { publish(RecRowKind.NewReleases, listOf(it)) } }
        }
        live.value.categories.takeIf { it.isNotEmpty() }?.let(store::saveCategories)
    }

    // an empty result is a failed request, so the rows on screen stay
    @Synchronized
    private fun publish(kind: RecRowKind, rows: List<RecommendationRowSection>) {
        if (rows.isEmpty()) return
        categoryParts[kind] = rows
        arrangeCategories()
    }

    @Synchronized
    private fun arrangeCategories() {
        val shown = categoryParts.mapValues { (_, rows) -> rows.mapNotNull(rules::visible) }
        val arranged = TasteMath.arrange(shown)
        live.update { it.copy(categories = arranged) }
    }

    private fun applyRules(latest: HomeRules) {
        rules = latest
        arrangeCategories()
        live.update(latest::visible)
    }

    private fun CoroutineScope.launchSafely(block: suspend () -> Unit) = launch(Dispatchers.IO) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.w("HomeFeed", "a home source failed", e)
            reportException(e)
        }
    }

    // home refreshes itself when listening says it's worth it: two skips or four songs heard
    // through rebuild the rows grown from listening, half an hour away reloads the whole page.
    // never more than once a minute and never on top of a load already running
    fun onListeningBreak() {
        val since = SystemClock.elapsedRealtime() - lastLoadAt
        if (lastLoadAt == 0L || since < 60_000L || loadMutex.isLocked || listeningRefresh.isLocked) return
        val stale = since > 30 * 60_000L
        val moved = ListeningSignals.skipsSinceRefresh >= 2 || ListeningSignals.playsSinceRefresh >= 4
        if (!stale && !moved) return
        viewModelScope.launch(Dispatchers.IO) { if (stale) load() else refreshFromListening() }
    }

    // only what grows from listening; youtube's feed and the charts don't change with a skip
    private suspend fun refreshFromListening() {
        if (!listeningRefresh.tryLock()) return
        try {
            ListeningSignals.markRefreshed()
            lastLoadAt = SystemClock.elapsedRealtime()
            sources.forgetPages()
            loadLocal()
            if (!online.value) return
            supervisorScope {
                launchSafely { loadDiscover() }
                launchSafely { loadCategories() }
            }
        } finally {
            listeningRefresh.unlock()
        }
    }

    private var listening: Job? = null
    private var listeningTo: PlayerConnection? = null

    // follows the player to tell skips from songs heard through
    fun attachPlayer(connection: PlayerConnection) {
        if (listeningTo === connection) return
        listeningTo = connection
        listening?.cancel()
        listening = viewModelScope.launch {
            var current: MediaMetadata? = null
            var playedMs = 0L
            var since = -1L
            combine(connection.mediaMetadata, connection.isPlaying) { m, p -> m to p }.collect { (m, playing) ->
                val now = SystemClock.elapsedRealtime()
                if (since >= 0) {
                    playedMs += now - since
                    since = -1L
                }
                if (m?.id != current?.id) {
                    current?.let { c -> ListeningSignals.onTrackLeft(c.id, c.artists.map { it.name }, c.duration * 1000L, playedMs) }
                    current = m
                    playedMs = 0L
                }
                if (playing && m != null) since = now
            }
        }
    }

    /**
     * Records that the listener reached for one kind of content, so Home can lead with it
     * next time. Cheap and debounced — safe to call straight from a tap handler.
     */
    fun note(kind: HomeInterest.Kind) = interest.note(kind)

    fun noteShown(section: HomeSection) {
        HomeImpressions.of(section)?.let { (surface, items) -> intelligence.logImpressions(surface, items) }
    }

    fun dismissPickArtists() {
        viewModelScope.launch { context.dataStore.edit { it[PickArtistsDismissedKey] = true } }
    }

    private fun contextFor(m: Moment, nonce: Int, online: Boolean, prefs: Prefs?, fromLast: Boolean) = HomeContext(
        nowMs = homeWallNowMs(),
        daypart = m.daypart,
        online = online,
        // One seed per daypart per day; each pull to refresh deals a new one.
        seed = m.epochDay * 4 + m.daypart.ordinal + nonce * 7_919L,
        hideExplicit = prefs?.hideExplicit ?: false,
        hideVideoSongs = prefs?.hideVideoSongs ?: false,
        showPinned = prefs?.showPinned ?: true,
        discoverFromLastSong = fromLast,
        chartScopes = prefs?.chartScopes,
        youtubeSignedIn = prefs?.youtubeSignedIn ?: false,
        pickArtistsDismissed = prefs?.pickArtistsDismissed ?: true,
        offerYouTube = prefs != null && !prefs.youtubeSignedIn,
    )

    val scroll = ListScroll()

    val revealed = HashSet<String>()

    private val viewers = mutableSetOf<Any>()

    fun setVisible(viewer: Any, isVisible: Boolean) {
        if (isVisible) viewers += viewer else viewers -= viewer
        visible.value = viewers.isNotEmpty()
        if (isVisible) onListeningBreak()
    }

    /**
     * Brings the network parts up to date. Without [force] every part is checked against its
     * own age and nothing is fetched that is still fresh. Also tops up the related-song graph
     * for favourites it knows nothing about, so Discover has something to offer listeners
     * whose favourites were mostly played offline.
     */
    private suspend fun refreshRemote(force: Boolean) {
        if (!online.value) return
        // Matching a mix's songs takes a while and must not hold the pull-to-refresh spinner;
        // the repository ignores the call while a refresh of its own is still running.
        val p = prefs.first()
        val signals = lastSignals.value
        try {
            // Artists known only from device files get their YouTube channel first, so the
            // digests below can already cover them.
            signals?.let { s ->
                val names = HomeFeedBuilder.unresolvedSavedArtists(s, remote.state.value?.artistIds.orEmpty(), limit = 5)
                if (names.isNotEmpty()) remote.resolveArtists(names)
            }
            val artistIds = remote.state.value?.artistIds.orEmpty()
            val topArtists = signals?.let { HomeFeedBuilder.topArtists(it, 6, artistIds).map { a -> a.artistId } }.orEmpty()
            remote.refresh(emptyList(), p.accountKey, topArtists, force)
            if (signals != null && signals.discovery.size < RELATED_TOP_UP_BELOW) {
                // An empty Discover is a listener Shiny has only just met: fill it faster.
                val limit = if (signals.discovery.isEmpty()) 6 else 3
                val seeds = loader.seedsWithoutRelated(signals, limit = limit).filter { relatedAttempted.add(it) }
                if (seeds.isNotEmpty() && remote.fetchRelated(seeds) > 0) localNonce.value++
            }
            intelligence.refreshGraphFacts(remote.state.value?.artists?.values.orEmpty())
            val artists = intelligence.artistsNeedingSongs(limit = 3).filter { artistsAttempted.add(it) }
            if (artists.isNotEmpty() && remote.fetchArtistSongs(artists) > 0) localNonce.value++
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            reportException(e)
        }
    }

    fun refresh() {
        if (isRefreshing.value) return
        viewModelScope.launch {
            try {
                isRefreshing.value = true
                refreshNonce.value++
                withTimeoutOrNull(REFRESH_CEILING_MS) { load() }
            } finally {
                isRefreshing.value = false
            }
        }
        viewModelScope.launch(Dispatchers.IO) { syncUtils.tryAutoSync() }
    }

    init {
        ListeningSignals.init(context)
        viewModelScope.launch {
            remote.state.map { it?.charts?.firstOrNull()?.songs.orEmpty() }.filter { it.isNotEmpty() }.distinctUntilChanged().collect { songs ->
                if (live.value.hits.isEmpty()) live.update { it.copy(hits = songs.take(20)) }
            }
        }
        // last launch's feed first, so home opens full
        viewModelScope.launch(Dispatchers.IO) {
            val restored = store.restore(HomeLive())
            rules = intelligence.homeRules.first()
            restored.categories.groupBy { it.kind }.forEach { (kind, rows) -> categoryParts.putIfAbsent(kind, rows) }
            live.update {
                it.copy(
                    community = it.community.ifEmpty { restored.community },
                    categories = it.categories.ifEmpty { restored.categories.mapNotNull(rules::visible).filter { row -> row.items.size >= 4 } },
                    shelves = it.shelves.ifEmpty { restored.shelves },
                    hits = it.hits.ifEmpty { restored.hits },
                )
            }
            launch { intelligence.homeRules.collect(::applyRules) }
            load()
        }
        viewModelScope.launch { remote.restore() }
        viewModelScope.launch { spotifyMixes.restore() }
        viewModelScope.launch(Dispatchers.IO) {
            intelligence.feedback()
                .map { rows -> rows.filter { it.kind == com.shiny.music.intelligence.FeedbackKind.SeedArtist.name }.map { it.targetId }.sorted() }
                .distinctUntilChanged()
                .collect { seeds ->
                    if (seeds.isNotEmpty() && online.value && live.value.history.isEmpty()) {
                        val starter = runCatching { sources.starter(seeds) }.getOrNull()
                        if (!starter.isNullOrEmpty()) live.update { it.copy(starter = starter) }
                    }
                }
        }
        // The screen subscribes to the feed only after the first frame, about a second after
        // this ViewModel exists, and the build (a ~50 ms Room read) used to wait for it. Built
        // now, Home's first composition already has the feed: no skeleton, no second pass.
        viewModelScope.launch { feed.first { it != null } }
        viewModelScope.launch { interest.restore() }

        // Stale network parts are refreshed when Home comes on screen, when the network comes
        // back, and when the listener's top artists or chosen charts change — each TTL-guarded.
        viewModelScope.launch {
            combine(
                visible,
                online,
                lastSignals.map { s -> s?.let { HomeFeedBuilder.topArtists(it, 6, remote.state.value?.artistIds.orEmpty()).map { a -> a.artistId } } }.distinctUntilChanged(),
                prefs.map { it.chartScopes to it.accountKey }.distinctUntilChanged(),
                spotifyShown,
            ) { isVisible, isOnline, _, _, _ -> isVisible && isOnline }
                .filter { it }
                .collect {
                    delay(20_000)
                    refreshRemote(force = false)
                }
        }

        viewModelScope.launch(Dispatchers.IO) { syncUtils.tryAutoSync() }

        // The signed-in account's name and avatar, for the greeting and the avatar button.
        viewModelScope.launch(Dispatchers.IO) {
            context.dataStore.data
                .map { runCatching { it[InnerTubeCookieKey] }.getOrNull() }
                .distinctUntilChanged()
                .collect { cookie ->
                    if (!cookie.isNullOrEmpty()) {
                        YouTube.cookie = cookie
                        YouTube.accountInfo().onSuccess { info ->
                            accountName.value = info.name
                            accountImageUrl.value = info.thumbnailUrl
                        }.onFailure(::reportException)
                    } else {
                        accountName.value = "Guest"
                        accountImageUrl.value = null
                    }
                }
        }
    }
}
