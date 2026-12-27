package com.shiny.music.intelligence

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.media3.common.MediaItem
import com.shiny.music.constants.IntelligenceGraphAtKey
import com.shiny.music.constants.PauseListenHistoryKey
import com.shiny.music.constants.PersonalisedRecommendationsKey
import com.shiny.music.constants.RecommendationStyleKey
import com.shiny.music.db.MusicDatabase
import com.shiny.music.db.entities.CandidateSource
import com.shiny.music.db.entities.ListenOutcome
import com.shiny.music.db.entities.MusicFeedback
import com.shiny.music.db.entities.MusicRelation
import com.shiny.music.db.entities.RecSurface
import com.shiny.music.db.entities.RecommendationImpression
import com.shiny.music.db.entities.Song
import com.shiny.music.extensions.metadata
import com.shiny.music.home.Daypart
import com.shiny.music.home.HOME_DAY_MS
import com.shiny.music.home.HomeArtistDigest
import com.shiny.music.home.HomeRanking
import com.shiny.music.home.HomeRules
import com.shiny.music.home.HomeSignals
import com.shiny.music.home.HomeTaste
import com.shiny.music.importer.ImportedTaste
import com.shiny.music.home.homeWallNowMs
import com.shiny.music.models.MediaMetadata
import com.shiny.music.utils.PerfTrace
import com.shiny.music.utils.dataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.ln

data class ImpressionItem(
    val songId: String,
    val source: CandidateSource? = null,
    val reason: Reason? = null,
)

data class NewToYouPick(
    val song: Song,
    val recommendation: Recommendation,
)

data class UpNextPick(
    val item: MediaItem,
    val source: CandidateSource?,
)

@Singleton
class IntelligenceRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: MusicDatabase,
) {
    private val dao get() = database.intelligenceDao
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val snapshotLock = Mutex()
    private var cachedKey: String? = null
    private var cached: IntelligenceSnapshot? = null
    private var buildingKey: String? = null
    private var building: Deferred<IntelligenceSnapshot>? = null
    @Volatile private var bundle: GraphBundle? = null
    private val graphEpoch = AtomicInteger()
    private val impressionLock = Mutex()
    @Volatile private var lastPositive: PositiveListen? = null
    private val heardNow = HashMap<String, Long>()
    private var pruned = false
    private val materializing = AtomicBoolean()
    @Volatile private var lastSimilarArtists = 0

    private fun List<MusicRelation>.hashCodeOfIdentity(): Int =
        fold(size) { hash, row -> 31 * (31 * hash + row.fromId.hashCode()) + row.toId.hashCode() + row.toName.hashCode() }

    private class GraphBundle(val key: String, val graph: MusicGraph, val badTransitions: Map<String, Double>)

    private data class PositiveListen(val sessionId: Long, val artistId: String)

    val style: Flow<RecommendationStyle> = context.dataStore.data
        .map { styleOf(it[RecommendationStyleKey]) }
        .distinctUntilChanged()

    val enabled: Flow<Boolean> = context.dataStore.data
        .map { it[PersonalisedRecommendationsKey] ?: true }
        .distinctUntilChanged()

    private fun styleOf(name: String?) =
        name?.let { runCatching { RecommendationStyle.valueOf(it) }.getOrNull() } ?: RecommendationStyle.Balanced

    suspend fun setStyle(style: RecommendationStyle) {
        context.dataStore.edit { it[RecommendationStyleKey] = style.name }
    }

    suspend fun snapshot(): IntelligenceSnapshot = withContext(Dispatchers.IO) {
        val pending = snapshotLock.withLock {
            val prefs = context.dataStore.data.first()
            if (prefs[PersonalisedRecommendationsKey] == false) return@withContext IntelligenceSnapshot.Neutral
            val style = styleOf(prefs[RecommendationStyleKey])
            val now = System.currentTimeMillis()
            val wallNow = homeWallNowMs()
            val daypart = Daypart.of(LocalDateTime.now().hour)
            val graphKey = graphKey(now)
            val key = "${database.tasteVersion()}|$graphKey|$style|$daypart|${now / HOME_DAY_MS}"
            cached?.takeIf { cachedKey == key }?.let { return@withContext it }
            building?.takeIf { buildingKey == key }
                ?: scope.async { buildAndKeep(key, graphKey, style, now, wallNow, daypart) }.also {
                    building = it
                    buildingKey = key
                }
        }
        pending.await()
    }

    private suspend fun buildAndKeep(key: String, graphKey: String, style: RecommendationStyle, now: Long, wallNow: Long, daypart: Daypart): IntelligenceSnapshot {
        var built: IntelligenceSnapshot? = null
        try {
            val started = System.nanoTime()
            return PerfTrace.async(PerfTrace.SNAPSHOT_BUILD) { build(graphKey, style, now, wallNow, daypart) }.also {
                built = it
                Timber.tag(TAG).d(
                    "snapshot %d ms: %d artists, %d songs, %d graph nodes",
                    (System.nanoTime() - started) / 1_000_000,
                    it.taste.artists.size,
                    it.taste.songs.size,
                    it.graph.nodeCount,
                )
            }
        } finally {
            snapshotLock.withLock {
                if (buildingKey == key) {
                    building = null
                    buildingKey = null
                    built?.let {
                        cachedKey = key
                        cached = it
                        maintain(now)
                    }
                }
            }
        }
    }

    private suspend fun build(graphKey: String, style: RecommendationStyle, now: Long, wallNow: Long, daypart: Daypart): IntelligenceSnapshot = coroutineScope {
        val weekFrom = wallNow - HomeRanking.WEEK_DAYS * HOME_DAY_MS
        val monthFrom = wallNow - HomeRanking.MONTH_DAYS * HOME_DAY_MS
        val daypartFrom = wallNow - HomeRanking.DAYPART_WINDOW_DAYS * HOME_DAY_MS
        val ownCounts = database.homeLibraryCounts(hideExplicit = false, hideVideos = false)
        val played = ownCounts.events > 0
        val pendingImported = async { ImportedTaste.read(database.importDao, weekFrom, monthFrom) }
        val bucketMs = TasteProfileBuilder.BUCKET_DAYS * HOME_DAY_MS
        val pendingSongStats = async { if (played) database.homeSongStats(weekFrom, monthFrom, daypartFrom, daypart.hours) else emptyList() }
        val pendingArtistStats = async { if (played) database.homeArtistStats(weekFrom, monthFrom, limit = 300) else emptyList() }
        val pendingAlbumStats = async { if (played) database.homeAlbumStats(limit = 60) else emptyList() }
        val pendingDaypartDays = async { if (played) database.homeDaypartDays(daypartFrom, daypart.hours) else 0 }
        val pendingSaved = async {
            HomeRanking.mergeSaved(
                database.homeSavedSongs(limit = SAVED_POOL),
                database.homeSpotifyLikedSongs(limit = SAVED_POOL),
                SAVED_POOL,
            )
        }
        val pendingSavedArtists = async { database.homeSavedArtists(limit = 60) }
        val pendingSongOutcomes = async { dao.songOutcomeBuckets(now, bucketMs, TasteProfileBuilder.MAX_BUCKET) }
        val pendingArtistOutcomes = async { dao.artistOutcomeBuckets(now, bucketMs, TasteProfileBuilder.MAX_BUCKET) }
        val pendingSourceStats = async { dao.sourceOutcomeStats() }
        val pendingDiscovery = async { dao.discoveryOutcomes(now - 30 * HOME_DAY_MS) }
        val pendingFeedback = async { dao.activeFeedback(now) }
        val pendingDaypart = async { if (played) dao.artistDaypartStats(daypartFrom, daypart.hours) else emptyList() }
        val pendingImpressions = async { dao.impressionFatigue(now - 30 * HOME_DAY_MS) }
        val pendingFeatures = async { dao.songFeatures() }
        val pendingSearches = async { dao.recentSearches(limit = 8) }
        val pendingBundle = async { graphBundle(graphKey) }

        val imported = pendingImported.await()
        val counts = if (imported.plays == 0) ownCounts else ownCounts.copy(events = ownCounts.events + imported.plays)
        val songStats = imported.songs(pendingSongStats.await())
        val artistStats = imported.artists(pendingArtistStats.await(), limit = 300)
        val albumStats = imported.albums(pendingAlbumStats.await(), limit = 60)
        val daypartDays = pendingDaypartDays.await()
        val saved = pendingSaved.await()

        val confidence = HomeTaste.confidence(
            HomeSignals.Empty.copy(
                counts = counts,
                songStats = songStats.associateBy { it.songId },
                artistStats = artistStats,
                daypartDays = daypartDays,
                savedSongs = saved.size,
            ),
        )

        val taste = TasteProfileBuilder.build(
            TasteInputs(
                confidence = confidence,
                songStats = songStats,
                artistStats = artistStats,
                albumStats = albumStats,
                savedSongs = saved,
                savedArtists = pendingSavedArtists.await(),
                songOutcomes = pendingSongOutcomes.await(),
                artistOutcomes = pendingArtistOutcomes.await(),
                sourceStats = pendingSourceStats.await(),
                discovery = pendingDiscovery.await(),
                feedback = pendingFeedback.await(),
                daypart = pendingDaypart.await(),
                impressions = pendingImpressions.await(),
                features = pendingFeatures.await(),
                recentSearches = pendingSearches.await(),
                nowMs = now,
                wallNowMs = wallNow,
            ),
        )
        val bundle = pendingBundle.await()
        val seeds = RecommendationEngine.seedWeights(taste)
        val plan = StylePlan.of(style)
        IntelligenceSnapshot(
            enabled = true,
            style = style,
            taste = taste,
            graph = bundle.graph,
            reach = bundle.graph.reach(seeds, plan.graphHops),
            embeddings = ArtistEmbeddings.Empty,
            tasteVector = null,
            badTransitions = bundle.badTransitions,
            homeReads = HomeReads(daypart, songStats, artistStats, albumStats, daypartDays, imported.plays),
        )
    }

    private suspend fun graphKey(now: Long) =
        "${graphEpoch.get()}:${dao.relationCount() / GRAPH_REBUILD_EVERY}:${now / GRAPH_MAX_AGE_MS}"

    private suspend fun graphBundle(key: String): GraphBundle {
        bundle?.takeIf { it.key == key }?.let { return it }
        val rows = dao.relationEdges(GRAPH_KINDS, GRAPH_EDGES)
        val names = dao.artistNames().associate { it.id to it.name }
        val bad = dao.relationEdges(listOf(SKIP_AFTER), BAD_TRANSITIONS)
            .associate { "${it.fromId}>${it.toId}" to (ln(1.0 + it.weight) / ln(5.0)).coerceIn(0.0, 1.0) }
        return GraphBundle(key, MusicGraph.build(rows, names), bad).also { bundle = it }
    }

    private fun maintain(now: Long) {
        if (pruned) return
        pruned = true
        database.query {
            intelligenceDao.pruneFeedback(now)
            intelligenceDao.pruneOutcomes(now - OUTCOME_RETENTION_DAYS * HOME_DAY_MS)
            intelligenceDao.pruneImpressions(now - IMPRESSION_RETENTION_DAYS * HOME_DAY_MS)
        }
    }

    fun refreshGraphFacts(digests: Collection<HomeArtistDigest>) {
        if (!materializing.compareAndSet(false, true)) return
        scope.launch {
            try {
                val now = System.currentTimeMillis()
                val rows = digests.flatMap { digest ->
                    digest.related.map { related ->
                        MusicRelation(digest.artistId, related.id, RelationKind.SimilarArtist.name, 4f, 1, related.title, now)
                    }
                }
                val fingerprint = rows.hashCodeOfIdentity()
                if (rows.isNotEmpty() && fingerprint != lastSimilarArtists) {
                    dao.keepRelations(rows, now - HOME_DAY_MS)
                    lastSimilarArtists = fingerprint
                }
                val prefs = context.dataStore.data.first()
                if (now - (prefs[IntelligenceGraphAtKey] ?: 0L) < GRAPH_REFRESH_MS) return@launch
                val top = RecommendationEngine.seedWeights(snapshot().taste).keys.toList()
                val related = dao.relatedArtistEdges(RELATED_EDGES)
                val playlist = if (top.isEmpty()) emptyList() else dao.playlistArtistEdges(top, PLAYLIST_EDGES)
                val relations = (related + playlist).map { edge ->
                    MusicRelation(edge.fromId, edge.toId, edge.kind, edge.weight, edge.weight.toInt(), edge.toName, now)
                }
                database.withTransaction {
                    intelligenceDao.clearRelations(listOf(RelationKind.RelatedSong.name, RelationKind.Playlist.name))
                    if (relations.isNotEmpty()) intelligenceDao.upsertRelations(relations)
                }
                context.dataStore.edit { it[IntelligenceGraphAtKey] = now }
                graphEpoch.incrementAndGet()
                Timber.tag(TAG).d("graph facts: %d related, %d playlist", related.size, playlist.size)
            } catch (error: Exception) {
                Timber.tag(TAG).w(error, "graph facts not refreshed")
            } finally {
                materializing.set(false)
            }
        }
    }

    fun record(draft: ListenDraft) {
        val zoneOffset = ZoneId.systemDefault().rules.getOffset(java.time.Instant.ofEpochMilli(draft.startedAt)).totalSeconds / 60
        database.query {
            val dao = intelligenceDao
            val track = draft.track
            val wallStart = draft.startedAt + zoneOffset * 60_000L
            val lastOutcome = dao.lastOutcomeAt(track.songId)
            val lastEvent = dao.lastEventBefore(track.songId, wallStart)?.let { it - zoneOffset * 60_000L }
            val lastHeard = listOfNotNull(lastOutcome, lastEvent).maxOrNull()
            val impressionId = if (track.surface.recommended) {
                dao.openImpression(track.songId, track.surface.name, draft.startedAt - IMPRESSION_WINDOW_MS)
            } else {
                null
            }
            try {
                dao.insertOutcome(
                    ListenOutcome(
                        songId = track.songId,
                        sessionId = draft.sessionId,
                        startedAt = draft.startedAt,
                        endedAt = draft.endedAt,
                        zoneOffsetMinutes = zoneOffset,
                        listenedMs = draft.listenedMs,
                        durationMs = track.durationMs,
                        completion = draft.completion.toFloat(),
                        endReason = draft.reason.name,
                        kind = draft.kind.name,
                        surface = track.surface.name,
                        pickSource = track.pickSource,
                        selection = track.selection.name,
                        queuePosition = track.queuePosition,
                        firstListen = lastHeard == null,
                        replayGapDays = lastHeard?.let { ((draft.startedAt - it) / HOME_DAY_MS).toInt() },
                        impressionId = impressionId,
                    ),
                )
            } catch (error: android.database.SQLException) {
                Timber.tag(TAG).d(error, "no song row for %s", track.songId)
                return@query
            }
            if (impressionId != null) {
                if (track.selection == Selection.Manual) dao.markImpressionSelected(impressionId, draft.startedAt)
                dao.markImpressionPlayed(impressionId, draft.startedAt, draft.kind.name)
            }
            learnTransition(draft)
        }
    }

    private fun MusicDatabase.learnTransition(draft: ListenDraft) {
        val artist = intelligenceDao.leadArtist(draft.track.songId) ?: return
        val previous = lastPositive?.takeIf { it.sessionId == draft.sessionId }
        val at = draft.endedAt
        if (previous != null && previous.artistId != artist) {
            when {
                draft.kind.positive -> intelligenceDao.addRelationEvidence(
                    MusicRelation(previous.artistId, artist, RelationKind.CoListen.name, 1f, 1, null, at),
                )
                draft.kind == ListenKind.Skipped && draft.track.selection != Selection.Manual -> intelligenceDao.addRelationEvidence(
                    MusicRelation(previous.artistId, artist, SKIP_AFTER, 1f, 1, null, at),
                )
            }
        }
        if (draft.kind.positive) lastPositive = PositiveListen(draft.sessionId, artist)
    }

    fun logImpressions(surface: RecSurface, items: List<ImpressionItem>) {
        if (items.isEmpty()) return
        scope.launch {
            val prefs = context.dataStore.data.first()
            if (prefs[PauseListenHistoryKey] == true || prefs[PersonalisedRecommendationsKey] == false) return@launch
            val now = System.currentTimeMillis()
            impressionLock.withLock {
                val seen = dao.recentlyShown(surface.name, now - IMPRESSION_DEDUPE_MS).toHashSet()
                val rows = items.withIndex().filter { (_, item) -> item.songId !in seen }.map { (index, item) ->
                    RecommendationImpression(
                        songId = item.songId,
                        surface = surface.name,
                        shownAt = now,
                        position = index,
                        candidateSource = item.source?.name,
                        reason = item.reason?.code,
                        sessionId = now / IMPRESSION_SESSION_MS,
                    )
                }
                if (rows.isNotEmpty()) dao.insertImpressions(rows)
            }
        }
    }

    suspend fun discoveryCandidates(
        snapshot: IntelligenceSnapshot,
        seeds: Map<String, Double>,
        excludeIds: Set<String>,
    ): Pair<List<Candidate>, Map<String, String>> = withContext(Dispatchers.IO) {
        val hits = HashMap<String, MutableList<SourceHit>>()
        fun hit(songId: String, source: SourceHit) {
            if (songId !in excludeIds) hits.getOrPut(songId) { ArrayList() }.add(source)
        }

        val seedIds = seeds.keys.toList()
        val reached = snapshot.reach.values
            .filter { snapshot.taste.artist(it.artistId)?.heard != true }
            .sortedByDescending { it.score }
            .take(GRAPH_ARTISTS)
        val graphByArtist = reached.associateBy { it.artistId }
        val chosenArtists = (snapshot.taste.seedArtists + snapshot.taste.boostedArtists).toList()

        val pendingLinks = async { if (seedIds.isEmpty()) emptyList() else database.homeRelatedLinks(seedIds) }
        val pendingNeighbours = async { if (seedIds.isEmpty()) emptyList() else dao.playlistNeighbours(seedIds.take(10), PLAYLIST_NEIGHBOURS) }
        val pendingTitles = async { if (seedIds.isEmpty()) emptyList() else dao.songTitles(seedIds) }
        val pendingGraph = async { if (reached.isEmpty()) emptyList() else dao.unheardSongsByArtistRows(reached.map { it.artistId }, GRAPH_SONGS) }
        val pendingChosen = async { if (chosenArtists.isEmpty()) emptyList() else dao.unheardSongsByArtists(chosenArtists, CHOSEN_SONGS) }

        val maxSeed = seeds.values.maxOrNull()?.takeIf { it > 0.0 } ?: 1.0
        pendingLinks.await().groupBy { it.songId }.forEach { (songId, edges) ->
            val best = edges.maxBy { seeds[it.seedId] ?: 0.0 }
            val total = edges.sumOf { seeds[it.seedId] ?: 0.0 }
            hit(songId, SourceHit(CandidateSource.RelatedSong, (total / (maxSeed * 2.0)).coerceIn(0.05, 1.0), viaSong = best.seedId))
        }
        pendingNeighbours.await().forEach { hit(it, SourceHit(CandidateSource.PlaylistNeighbour, 0.3)) }
        val titles = pendingTitles.await().associate { it.id to it.title }
        pendingGraph.await().forEach { row ->
            val reach = graphByArtist[row.artistId] ?: return@forEach
            val (source, strength) = RecommendationEngine.graphSources(reach)
            hit(row.songId, SourceHit(source, strength, viaArtist = reach.via))
        }
        pendingChosen.await().forEach { hit(it, SourceHit(CandidateSource.SeedArtist, 0.6)) }

        val rows = hits.keys.chunked(400).flatMap { dao.candidateRows(it) }
        CandidateAdapters.fromRows(rows, hits) to titles
    }

    suspend fun planUpNext(
        current: MediaMetadata?,
        items: List<MediaItem>,
        queued: List<MediaMetadata>,
        surface: RecSurface,
        adapt: Boolean = true,
    ): List<UpNextPick> {
        if (items.isEmpty()) return emptyList()
        val snapshot = runCatching { snapshot() }.onFailure { Timber.tag(TAG).w(it, "keeping the provider's order") }.getOrNull()
        val heard = if (adapt && snapshot?.enabled != false) heardLately() else HeardSongs.None
        val recent = if (adapt && snapshot?.enabled == true) recentArtists() else emptyList()
        val kept = withContext(Dispatchers.Default) {
            val songs = items.map { item -> upNextSong(item.mediaId, item.metadata) }
            val plain = !adapt || snapshot?.enabled == false
            val chosen = if (plain) {
                val seen = HashSet<String>()
                songs.indices.filter { i -> songs[i].id.isNotBlank() && seen.add(songs[i].id) && snapshot?.isRejected(songs[i].id, songs[i].artistIds) != true }
            } else {
                UpNextOrder.keep(songs, heard, queued.map { upNextSong(it.id, it) }) { id, artists ->
                    snapshot?.isRejected(id, artists) == true
                }
            }
            val candidates = chosen.map { items[it].metadata?.let { song -> CandidateAdapters.of(song) } }
            val ordered = if (plain || snapshot == null || candidates.any { it == null }) {
                chosen
            } else {
                UpNextRanking.order(candidates.filterNotNull(), current?.let { CandidateAdapters.of(it) }, snapshot, recent).map { chosen[it] }
            }
            ordered.map { items[it] }
        }
        logImpressions(surface, kept.take(UP_NEXT_IMPRESSIONS).map { ImpressionItem(it.mediaId, CandidateSource.YouTubeRadio) })
        return kept.map { UpNextPick(it, CandidateSource.YouTubeRadio) }
    }

    private fun upNextSong(id: String, song: MediaMetadata?) = UpNextSong(
        id,
        song?.artists.orEmpty().mapNotNull { it.id },
        SongIdentity.of(song?.title.orEmpty(), song?.artists.orEmpty().map { it.name }),
    )

    fun noteHeard(draft: ListenDraft) {
        if (draft.kind != ListenKind.Skipped && draft.listenedMs < ListenClassifier.ACCIDENTAL_MS) return
        synchronized(heardNow) {
            heardNow[draft.track.songId] = draft.startedAt
            heardNow.values.removeAll { it < draft.startedAt - REPEAT_WINDOW_MS }
        }
    }

    val homeRules: Flow<HomeRules> = combine(enabled, feedback()) { on, rows -> if (on) HomeRules.of(rows) else HomeRules.None }

    suspend fun homeRulesNow(): HomeRules =
        if (enabled.first()) HomeRules.of(dao.activeFeedback(System.currentTimeMillis()), heardLately()) else HomeRules.None

    private suspend fun heardLately(): HeardSongs = withContext(Dispatchers.IO) {
        runCatching {
            val from = System.currentTimeMillis() - REPEAT_WINDOW_MS
            val at = HashMap<String, Long>()
            dao.heardSince(from, ListenClassifier.ACCIDENTAL_MS).forEach { at[it.songId] = it.at }
            synchronized(heardNow) { heardNow.filterValues { it >= from } }.forEach { (id, time) -> at.merge(id, time, ::maxOf) }
            val identities = at.keys.chunked(400).flatMap { dao.candidateRows(it) }.groupBy { it.songId }
                .mapValues { (_, rows) -> SongIdentity.of(rows.first().title, rows.mapNotNull { it.artistName }) }
            HeardSongs.of(at, identities)
        }.onFailure { Timber.tag(TAG).w(it, "recent songs not read") }.getOrDefault(HeardSongs.None)
    }

    suspend fun offlineNext(
        current: MediaMetadata?,
        songs: List<Song>,
        queued: Set<String>,
        count: Int,
    ): List<Song> {
        val pool = songs.filter { it.id !in queued }
        if (pool.isEmpty() || count <= 0) return emptyList()
        val snapshot = runCatching { snapshot() }.getOrDefault(IntelligenceSnapshot.Neutral)
        if (!snapshot.enabled) {
            val artists = current?.artists.orEmpty().mapTo(HashSet()) { it.name }
            val (same, rest) = pool.partition { song -> song.artists.any { it.name in artists } }
            return (same.shuffled() + rest.shuffled()).take(count)
        }
        return withContext(Dispatchers.Default) {
            val byId = pool.associateBy { it.id }
            val shuffled = pool.shuffled()
            val candidates = shuffled.mapIndexed { index, song ->
                CandidateAdapters.of(song, SourceHit(CandidateSource.OnDevice, 0.3 + 0.2 * (1.0 - index.toDouble() / shuffled.size)))
            }
            val ordered = RecommendationEngine.upNext(current?.let { CandidateAdapters.of(it) }, candidates, snapshot, recentArtists(), count)
            logImpressions(RecSurface.OfflineAutoplay, ordered.map { ImpressionItem(it.song.songId, it.source, it.reason) })
            ordered.mapNotNull { byId[it.song.songId] }
        }
    }

    suspend fun newToYou(limit: Int): List<NewToYouPick> {
        val snapshot = snapshot()
        if (!snapshot.enabled) return emptyList()
        val taste = snapshot.taste
        val heard = taste.songs.values.filter { it.heard }
        val seeds = heard.asSequence()
            .filter { HomeRanking.isStreamableId(it.songId) && !it.fadedOut }
            .sortedByDescending { it.plays + it.positive }
            .take(25)
            .associate { it.songId to ln(2.0 + it.plays + it.positive) }
        val (candidates, titles) = discoveryCandidates(snapshot, seeds, heard.mapTo(HashSet()) { it.songId })
        val unfamiliar = candidates.filter { candidate -> candidate.artists.none { taste.artist(it.id)?.heard == true } }
        val picks = withContext(Dispatchers.Default) { RecommendationEngine.discover(unfamiliar, snapshot, titles, limit) }
        if (picks.isEmpty()) return emptyList()
        val songs = withContext(Dispatchers.IO) { database.getSongsByIds(picks.map { it.song.songId }) }.associateBy { it.id }
        return picks.mapNotNull { rec -> songs[rec.song.songId]?.let { NewToYouPick(it, rec) } }
    }

    suspend fun artistsNeedingSongs(limit: Int): List<String> {
        val snapshot = snapshot()
        if (!snapshot.enabled) return emptyList()
        val wanted = (
            snapshot.taste.seedArtists + snapshot.taste.boostedArtists +
                snapshot.reach.values
                    .filter { snapshot.taste.artist(it.artistId)?.heard != true && HomeRanking.isStreamableId(it.artistId) }
                    .sortedByDescending { it.score }
                    .take(GRAPH_ARTISTS / 2)
                    .map { it.artistId }
            ).toList()
        if (wanted.isEmpty()) return emptyList()
        val known = dao.unheardSongsByArtistRows(wanted, GRAPH_SONGS).groupingBy { it.artistId }.eachCount()
        return wanted.filter { (known[it] ?: 0) < 2 }.take(limit)
    }

    private suspend fun recentArtists(): List<String> = runCatching {
        dao.recentListens(System.currentTimeMillis() - RECENT_WINDOW_MS, RECENT_LISTENS).mapNotNull { it.artistId }
    }.getOrDefault(emptyList())

    fun setFeedback(kind: FeedbackKind, targetId: String, label: String?) {
        val now = System.currentTimeMillis()
        database.query {
            intelligenceDao.upsertFeedback(
                MusicFeedback(kind.targetType, targetId, kind.name, label, now, kind.ttlDays?.let { now + it * HOME_DAY_MS }),
            )
        }
    }

    fun removeFeedback(kind: FeedbackKind, targetId: String) {
        database.query { intelligenceDao.deleteFeedback(kind.targetType, targetId, kind.name) }
    }

    fun feedback(): Flow<List<MusicFeedback>> = dao.activeFeedbackFlow(System.currentTimeMillis())

    fun clearLearned() {
        database.query {
            intelligenceDao.clearOutcomes()
            intelligenceDao.clearImpressions()
            intelligenceDao.clearRelations(listOf(RelationKind.CoListen.name, SKIP_AFTER))
        }
        lastPositive = null
        synchronized(heardNow) { heardNow.clear() }
    }

    fun clearFeedback() {
        database.query { intelligenceDao.clearFeedback() }
    }

    suspend fun surfaceReports(days: Int = 30): List<SurfaceReport> = withContext(Dispatchers.IO) {
        val from = System.currentTimeMillis() - days * HOME_DAY_MS
        RecommendationMetrics.reports(dao.surfaceMetrics(from), dao.surfaceListens(from))
    }

    suspend fun insights(): List<TasteInsight> {
        val snapshot = snapshot()
        if (!snapshot.enabled) return emptyList()
        return withContext(Dispatchers.Default) {
            val stat = dao.discoveryOutcomes(System.currentTimeMillis() - 30 * HOME_DAY_MS)
            TasteInsights.build(snapshot.taste, snapshot.reach, snapshot.graph.names, stat)
        }
    }

    companion object {
        const val TAG = "Intelligence"
        const val SKIP_AFTER = "SkipAfter"
        private val GRAPH_KINDS = listOf(
            RelationKind.CoListen.name,
            RelationKind.SimilarArtist.name,
            RelationKind.RelatedSong.name,
            RelationKind.Playlist.name,
        )
        private const val SAVED_POOL = 200
        private const val GRAPH_EDGES = 12_000
        private const val BAD_TRANSITIONS = 2_000
        private const val RELATED_EDGES = 8_000
        private const val PLAYLIST_EDGES = 1_500
        private const val PLAYLIST_NEIGHBOURS = 120
        private const val GRAPH_ARTISTS = 40
        private const val GRAPH_SONGS = 240
        private const val CHOSEN_SONGS = 80
        private const val UP_NEXT_IMPRESSIONS = 20
        private const val RECENT_LISTENS = 12
        private const val REPEAT_WINDOW_MS = 30L * 60 * 60 * 1000
        private const val RECENT_WINDOW_MS = 2L * 60 * 60 * 1000
        private const val GRAPH_REFRESH_MS = 12L * 60 * 60 * 1000
        private const val GRAPH_REBUILD_EVERY = 25
        private const val GRAPH_MAX_AGE_MS = 6L * 60 * 60 * 1000
        private const val IMPRESSION_WINDOW_MS = 48L * 60 * 60 * 1000
        private const val IMPRESSION_DEDUPE_MS = 12L * 60 * 60 * 1000
        private const val IMPRESSION_SESSION_MS = 30L * 60 * 1000
        private const val OUTCOME_RETENTION_DAYS = 540L
        private const val IMPRESSION_RETENTION_DAYS = 120L
    }
}
