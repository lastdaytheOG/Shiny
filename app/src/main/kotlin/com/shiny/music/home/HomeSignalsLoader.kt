package com.shiny.music.home

import com.shiny.music.db.MusicDatabase
import com.shiny.music.db.entities.HomeRelatedLink
import com.shiny.music.db.entities.HomeSavedArtist
import com.shiny.music.db.entities.HomeSongStat
import com.shiny.music.intelligence.FeedbackKind
import com.shiny.music.intelligence.IntelligenceRepository
import com.shiny.music.intelligence.IntelligenceSnapshot
import com.shiny.music.intelligence.Recommendation
import com.shiny.music.intelligence.RecommendationEngine
import com.shiny.music.spotifyimport.SpotifyImportRepository
import com.shiny.music.utils.PerfTrace
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import timber.log.Timber

/**
 * Reads everything Home is built from in one pass on IO.
 *
 * The history is read as aggregates (one row per song, artist or album), ranked in memory
 * by [HomeRanking], and only then are full `Song` rows loaded — for the few hundred ids that
 * can actually appear. A listener with 100 000 counted plays costs a handful of GROUP BY
 * scans, not 100 000 relation loads.
 */
class HomeSignalsLoader(
    private val database: MusicDatabase,
    private val intelligence: IntelligenceRepository? = null,
) {
    private companion object {
        /** Saved songs read per load; the strongest 25 seeds are drawn from these. */
        const val SAVED_SEED_POOL = 200

        /** Covers on the Liked Songs tile. */
        const val LIKED_COVERS = 4
        const val DISCOVERY_LIMIT = 60
    }


    suspend fun load(ctx: HomeContext): HomeSignals = PerfTrace.async(PerfTrace.HOME_LOAD) { read(ctx) }

    private suspend fun read(ctx: HomeContext): HomeSignals = withContext(Dispatchers.IO) {
        val started = System.nanoTime()
        val pendingSnapshot = async { intelligence?.snapshot() ?: IntelligenceSnapshot.Neutral }
        val now = ctx.nowMs
        val weekFrom = now - HomeRanking.WEEK_DAYS * HOME_DAY_MS
        val monthFrom = now - HomeRanking.MONTH_DAYS * HOME_DAY_MS
        val daypartFrom = now - HomeRanking.DAYPART_WINDOW_DAYS * HOME_DAY_MS
        val hours = ctx.daypart.hours

        val ownCounts = database.homeLibraryCounts(ctx.hideExplicit, ctx.hideVideoSongs)
        val pinned = database.speedDialDao.getAll().first()
        val pinnedPlaylists = pinned.filter { it.type == "PLAYLIST" }
            .mapNotNull { database.getPlaylistById(it.id) }
            .associateBy { it.id }
        val allPlaylists = database.playlistsByUpdatedDateAsc().first().asReversed()
        val playlists = allPlaylists.take(3)
        val youtubePlaylists = allPlaylists.filter { it.playlist.browseId != null && !it.playlist.isLocal }.take(12)
        val latestAddedCover = database.latestLibraryCover()
        // What leads each service's row: the imported Spotify Liked Songs and the likes' covers.
        val spotifyLiked = database.getPlaylistById(SpotifyImportRepository.LIKED_SONGS_PLAYLIST_ID)
        val likedCovers = if (ownCounts.likedSongs > 0) database.homeLikedCovers(limit = LIKED_COVERS) else emptyList()

        // What the listener chose without playing: the taste Shiny can read on day one.
        // Read before the first-launch check, since a Spotify or YouTube import can bring
        // playlists and nothing else.
        val saved = HomeRanking.mergeSaved(
            database.homeSavedSongs(limit = SAVED_SEED_POOL),
            database.homeSpotifyLikedSongs(limit = SAVED_SEED_POOL),
            SAVED_SEED_POOL,
        )

        val snapshot = pendingSnapshot.await()
        val counts = ownCounts.copy(events = ownCounts.events + (snapshot.homeReads?.importedPlays ?: 0))
        if (counts.events == 0 && counts.localSongs == 0 && counts.downloadedSongs == 0 &&
            counts.librarySongs == 0 && counts.likedSongs == 0 && saved.isEmpty() &&
            snapshot.taste.seedArtists.isEmpty()
        ) {
            // A first launch: nothing to aggregate.
            return@withContext HomeSignals.Empty.copy(
                counts = counts,
                pinned = pinned,
                pinnedPlaylists = pinnedPlaylists,
                playlists = playlists,
                youtubePlaylists = youtubePlaylists,
                latestAddedCover = latestAddedCover,
                likedCovers = likedCovers,
                spotifyLiked = spotifyLiked,
                intelligence = snapshot,
            )
        }

        val reads = snapshot.homeReads?.takeIf { it.daypart == ctx.daypart }
        val statList = reads?.songStats ?: if (counts.events > 0) database.homeSongStats(weekFrom, monthFrom, daypartFrom, hours) else emptyList()
        val stats = statList.associateBy { it.songId }
        val artistStats = reads?.artistStats ?: if (counts.events > 0) database.homeArtistStats(weekFrom, monthFrom, limit = 300) else emptyList()
        val albumStats = reads?.albumStats ?: if (counts.events > 0) database.homeAlbumStats(limit = 60) else emptyList()
        val daypartDays = reads?.daypartDays ?: if (counts.events > 0) database.homeDaypartDays(daypartFrom, hours) else 0
        val monthOfflinePlays = if (counts.events > 0) database.homeOfflinePlays(monthFrom) else 0

        val savedSeeds = HomeRanking.savedSeedWeights(saved)
        val feedback = if (snapshot.enabled) database.intelligenceDao.activeFeedback(System.currentTimeMillis()) else emptyList()
        val chosenArtists = feedback.filter { it.kind == FeedbackKind.SeedArtist.name }
            .map { HomeSavedArtist(it.targetId, it.label.orEmpty(), songs = 3, liked = 1) }
        val savedArtists = (database.homeSavedArtists(limit = 40) + chosenArtists).distinctBy { it.artistId }
        val seeds = HomeRanking.mergeSeeds(HomeRanking.seedWeights(statList), savedSeeds)

        val rotationIds = HomeRanking.rotation(statList, now)
        val daypartIds = HomeRanking.daypart(statList)
        val rediscoverIds = HomeRanking.rediscover(statList, now)
        val recentIds = HomeRanking.recent(statList)
        val heuristic = discovery(statList, seeds, ctx).filterNot { it.songId in savedSeeds }
        val recommendations = recommend(snapshot, seeds, statList, savedSeeds.keys, heuristic, ctx)
        val discovery = if (recommendations.isEmpty()) {
            heuristic
        } else {
            recommendations.map { rec ->
                HomeRelatedLink(seedId = rec.song.bestHitVia(), songId = rec.song.songId)
            }
        }

        val songIds = buildSet {
            addAll(rotationIds)
            addAll(daypartIds)
            addAll(rediscoverIds)
            addAll(recentIds)
            discovery.forEach { add(it.songId); add(it.seedId) }
        }
        val songs = songIds.chunked(500).flatMap { database.getSongsByIds(it) }.associateBy { it.id }

        val artistIds = buildSet {
            artistStats.take(40).forEach { add(it.artistId) }
            artistStats.sortedByDescending { it.monthPlays }.take(20).forEach { add(it.artistId) }
            artistStats.maxByOrNull { it.weekPlays }?.let { add(it.artistId) }
        }
        val artists = if (artistIds.isEmpty()) emptyMap() else database.homeArtists(artistIds.toList()).associateBy { it.id }
        val albums = if (albumStats.isEmpty()) emptyMap() else database.homeAlbums(albumStats.map { it.albumId }).associateBy { it.id }

        val hasOffline = counts.localSongs + counts.downloadedSongs > 0
        HomeSignals(
            counts = counts,
            songStats = stats,
            artistStats = artistStats,
            albumStats = albumStats,
            daypartDays = daypartDays,
            monthOfflinePlays = monthOfflinePlays,
            rotationIds = rotationIds,
            daypartIds = daypartIds,
            rediscoverIds = rediscoverIds,
            recentIds = recentIds,
            discovery = discovery,
            songs = songs,
            artists = artists,
            albums = albums,
            offlineSongs = if (hasOffline) database.homeOfflineSongs(limit = 120) else emptyList(),
            unexplored = database.homeUnexploredLibrary(seed = unexploredSeed(ctx.seed), limit = 40),
            playlists = playlists,
            youtubePlaylists = youtubePlaylists,
            latestAddedCover = latestAddedCover,
            pinned = pinned,
            pinnedPlaylists = pinnedPlaylists,
            seeds = seeds,
            savedSongs = savedSeeds.size,
            savedArtists = savedArtists,
            likedCovers = likedCovers,
            spotifyLiked = spotifyLiked,
            intelligence = snapshot,
            recommendations = recommendations.associateBy { it.song.songId },
        ).also {
            Timber.tag(IntelligenceRepository.TAG).d(
                "home signals %d ms, personalised=%b",
                (System.nanoTime() - started) / 1_000_000,
                snapshot.enabled,
            )
        }
    }

    private suspend fun recommend(
        snapshot: IntelligenceSnapshot,
        seeds: Map<String, Double>,
        stats: List<HomeSongStat>,
        savedIds: Set<String>,
        heuristic: List<HomeRelatedLink>,
        ctx: HomeContext,
    ): List<Recommendation> {
        val repository = intelligence ?: return emptyList()
        if (!snapshot.enabled) return emptyList()
        val focus = if (ctx.discoverFromLastSong) {
            HomeRanking.lastPlayed(stats)?.songId?.takeIf(HomeRanking::isStreamableId)
                ?.takeIf { last -> heuristic.count { it.seedId == last } >= 6 }
                ?.let { mapOf(it to 1.0) }
        } else {
            null
        }
        val heard = stats.mapTo(HashSet()) { it.songId }
        val (candidates, titles) = repository.discoveryCandidates(snapshot, focus ?: seeds, heard + savedIds)
        if (candidates.isEmpty()) return emptyList()
        return RecommendationEngine.discover(candidates, snapshot, titles, DISCOVERY_LIMIT)
    }

    /**
     * Discovery candidates from the related-song graph `MusicService` fills while songs play,
     * so Discover costs no request of its own. The "Quick picks" content setting chooses the
     * seeds: the listener's weighted favourites, or only the last song they heard (falling
     * back to favourites when that one song has too little related to it).
     */
    private suspend fun discovery(stats: List<HomeSongStat>, seeds: Map<String, Double>, ctx: HomeContext) =
        run {
            val favourites = seeds
            val last = HomeRanking.lastPlayed(stats)?.songId?.takeIf(HomeRanking::isStreamableId)
            val fromLast = if (ctx.discoverFromLastSong && last != null) {
                HomeRanking.discovery(database.homeRelatedLinks(listOf(last)), mapOf(last to 1.0))
            } else {
                emptyList()
            }
            if (fromLast.size >= 6 || favourites.isEmpty()) {
                fromLast
            } else {
                HomeRanking.discovery(database.homeRelatedLinks(favourites.keys.toList()), favourites)
            }
        }

    /** Seeds that need related songs fetched: favourites the graph knows nothing about yet. */
    suspend fun seedsWithoutRelated(signals: HomeSignals, limit: Int): List<String> = withContext(Dispatchers.IO) {
        signals.seeds.keys.take(12)
            .filterNot { database.hasRelatedSongs(it) }
            .take(limit)
    }

    private fun unexploredSeed(seed: Long): Long = 1L + Math.floorMod(seed * 7919L, 1_000_002L)
}
