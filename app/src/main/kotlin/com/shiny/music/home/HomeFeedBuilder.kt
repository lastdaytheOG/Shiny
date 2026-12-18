package com.shiny.music.home

import com.shiny.music.db.entities.HomeArtistStat
import com.shiny.music.db.entities.Song
import com.shiny.music.home.HomeRanking.capPerArtist
import com.shiny.music.home.HomeRanking.primaryArtistKey
import com.shiny.music.home.HomeRanking.rotateHead
import com.shiny.music.home.HomeRanking.spreadArtists
import com.shiny.music.intelligence.DiscoveryMix
import com.shiny.music.intelligence.IntelligenceSnapshot
import com.shiny.music.intelligence.Reason
import com.shiny.music.intelligence.RecommendationEngine
import com.shiny.music.intelligence.RecommendationStyle
import kotlin.math.ln
import kotlin.math.roundToInt

/**
 * Assembles Home from real signals. A pure function of the listen history, the cached
 * network content, what the listener reaches for and the moment — no I/O — so every
 * listener shape can be tested.
 *
 * Three rules run through all of it:
 *
 * - **A section exists only when it has enough real content.** Nothing is padded, nothing
 *   is invented, and an empty shelf is never drawn because the layout expects one.
 *
 * - **Personalisation is a slope, not a door.** There is no play count at which Home
 *   becomes personal. Every threshold below is scaled by [HomeTasteProfile.confidence],
 *   which moves from the first counted play, so a section appears at the moment it has
 *   something true to say and then grows into its full shape. What changes between a new
 *   listener and a long-standing one is the *balance* of Home — editorial content leading
 *   at first, personal content leading later — not whether personal content is allowed.
 *
 * - **The order is chosen, not fixed.** [HomeOrder] scores every section from the
 *   listener's own behaviour: album listeners see releases earlier, chart readers see
 *   charts earlier, people who mostly play downloads see those first.
 */
object HomeFeedBuilder {

    // Section minimums. Each pair is (while Shiny is still learning, once it knows them):
    // the low number is what it takes for a section to be worth showing at all, the high
    // number is the shape it settles into. See HomeTaste.minimum.
    const val MIN_ROTATION_LOW = 2
    const val MIN_ROTATION_HIGH = 4
    const val MIN_AROUND_NOW_LOW = 5
    const val MIN_AROUND_NOW_HIGH = 8
    const val MIN_DAYPART_DAYS_LOW = 2
    const val MIN_DAYPART_DAYS_HIGH = 4
    const val MIN_DISCOVER_LOW = 3
    const val MIN_DISCOVER_HIGH = 5
    const val MIN_REDISCOVER = 5
    const val MIN_SPOTIFY_MIX_SONGS = 5
    const val MAX_PINNED = 12
    const val MAX_RECENT_ARTISTS = 10
    private const val RECENT_WINDOW_MS = 21 * HOME_DAY_MS
    const val MIN_DISCOVERY_MIX = 8
    const val MIN_MORE_LIKE = 4

    /** Saved songs by one artist before they count as one of the listener's artists. */
    const val MIN_SAVED_ARTIST_SONGS = 3
    const val MIN_HERO_LOW = 6
    const val MIN_HERO_HIGH = 10
    const val MIN_CONTINUE = 4
    const val HERO_SIZE = 24

    /** Above this the listener has better sections than "more of what you just played". */
    const val CONTINUE_RETIRES_AT = 0.45
    const val PICK_ARTISTS_BELOW = 0.2
    const val MIN_SEED_ARTISTS = 3

    /**
     * A name for the whole listener, derived from the same weights everything else uses.
     * Kept for the New tab and for describing Home's own shape — nothing is gated on it.
     */
    fun profile(signals: HomeSignals): ListenerProfile =
        profileOf(HomeTaste.of(signals, HomeInterest.Empty, homeWallNowMs()), signals)

    private fun profileOf(taste: HomeTasteProfile, signals: HomeSignals): ListenerProfile {
        if (taste.confidence < 0.20) return ListenerProfile.New
        if (signals.monthPlays >= 10 && taste.offlineLean >= 0.6) return ListenerProfile.LocalHeavy
        return ListenerProfile.Established
    }

    fun build(
        signals: HomeSignals,
        remote: HomeRemote?,
        ctx: HomeContext,
        interest: HomeInterest = HomeInterest.Empty,
        spotifyMixes: List<HomeSpotifyMix> = emptyList(),
    ): HomeFeed {
        val taste = HomeTaste.of(signals, interest, ctx.nowMs, remote?.artistIds.orEmpty())
        val confidence = taste.confidence
        val profile = profileOf(taste, signals)
        val stats = signals.songStats
        val intel = signals.intelligence

        fun playable(song: Song) = ctx.online || song.song.isLocal || song.song.isDownloaded
        fun rejected(song: Song) = intel.isRejected(song.id, song.artists.map { it.id })
        fun allowed(song: Song) = !(ctx.hideVideoSongs && song.song.isVideo) && playable(song) && !rejected(song)
        fun resolve(ids: List<String>) = ids.mapNotNull { signals.songs[it] }.filter(::allowed)
        fun ranked(song: Song) = stats[song.id].let {
            RankedSong(song, it?.plays ?: 0, it?.monthPlays ?: 0, it?.weekPlays ?: 0, it?.lastPlayed ?: 0L)
        }

        val rotationSongs = resolve(signals.rotationIds)
            .sortedByDescending { song ->
                val st = stats.getValue(song.id)
                HomeRanking.rotationScore(st) * HomeRanking.completionFactor(song, st) *
                    RecommendationEngine.rankingFactor(song.id, song.artists.map { it.id }, intel)
            }
            .let { capPerArtist(it, 2, ::primaryArtistKey) }
        val rotation = rotationSongs.take(10).map(::ranked)

        val minDaypartDays = HomeTaste.minimum(confidence, MIN_DAYPART_DAYS_LOW, MIN_DAYPART_DAYS_HIGH)
        val daypartSongs = if (signals.daypartDays >= minDaypartDays) {
            resolve(signals.daypartIds)
                .let { capPerArtist(it, 3, ::primaryArtistKey) }
                .let { rotateHead(it, 12, ctx.seed) }
                .take(25)
        } else {
            emptyList()
        }

        val rediscoverAll = resolve(signals.rediscoverIds)
            .filterNot { intel.taste.song(it.id)?.fadedOut == true }
            .let { rotateHead(it, 24, ctx.seed) }
            .let { capPerArtist(it, 2, ::primaryArtistKey) }
        val rediscover = rediscoverAll.take(10)

        val recentIds = signals.recentIds.take(12).toHashSet()
        val discoverAll = if (!ctx.online) emptyList() else {
            signals.discovery.mapNotNull { link ->
                val song = signals.songs[link.songId] ?: return@mapNotNull null
                val because = signals.songs[link.seedId]
                val recommendation = signals.recommendations[link.songId]
                if (because == null && recommendation == null) return@mapNotNull null
                DiscoverPick(song, because, recommendation?.reason, recommendation?.source)
            }.filter {
                !(ctx.hideVideoSongs && it.song.song.isVideo) && !(ctx.hideExplicit && it.song.song.explicit) && !rejected(it.song)
            }.distinctBy { it.song.id }.partition { it.song.id !in recentIds }.let { (fresh, recent) -> fresh + recent }
        }

        val continueSection = if (confidence < CONTINUE_RETIRES_AT) {
            keepListening(signals, discoverAll, taste, ctx, ::allowed)
        } else {
            null
        }
        val continueIds = continueSection?.songs?.map { it.id }.orEmpty().toSet()

        val discover = run {
            val eligible = discoverAll.filterNot { it.song.id in continueIds }
            val fresh = eligible.takeWhile { it.song.id !in recentIds }
            val unique = capPerArtist(fresh, 1) { primaryArtistKey(it.song) }
            val chosen = if (unique.size >= 8) unique else capPerArtist(fresh, 2) { primaryArtistKey(it.song) }
            val minimum = HomeTaste.minimum(confidence, MIN_DISCOVER_LOW, MIN_DISCOVER_HIGH)
            val ranked = rotateHead(chosen, 16, ctx.seed).take(12)
            val filled = if (ranked.size >= minimum) ranked else {
                capPerArtist(ranked + eligible.drop(fresh.size), 2) { primaryArtistKey(it.song) }.take(minimum)
            }
            spreadArtists(filled, artistOf = { primaryArtistKey(it.song) })
        }

        val hero = buildHero(
            ctx = ctx,
            confidence = confidence,
            intel = intel,
            rotation = rotationSongs,
            daypart = daypartSongs,
            rediscover = rediscoverAll,
            recent = resolve(signals.recentIds),
            offline = signals.offlineSongs.filter(::allowed),
            unexplored = signals.unexplored.filter(::allowed),
            fresh = discoverAll.map { it.song }.filterNot { s -> s.id in continueIds || s.id in recentIds || discover.any { it.song.id == s.id } }
                .ifEmpty { discover.map { it.song } },
        )

        val sections = linkedMapOf<HomeSlot, HomeSection>()

        if (!ctx.online) sections[HomeSlot.OfflineNotice] = OfflineNoticeSection

        val pins = pinTiles(signals, ctx)
        val (pinnedPlaylists, otherPins) = pins.partition { it is PlaylistTile || (it as? PinnedTile)?.item?.type == "PLAYLIST" }
        val shortcuts = buildList {
            val spotifyLikes = signals.spotifyLiked?.songCount ?: 0
            if (signals.counts.likedSongs > 0) {
                add(LikedTile(signals.counts.likedSongs))
            } else if (spotifyLikes > 0) {
                add(LikedTile(spotifyLikes, fromSpotify = true))
            }
            if (signals.counts.downloadedSongs > 0) {
                add(DownloadsTile(signals.counts.downloadedSongs, signals.offlineSongs.firstOrNull { it.song.isDownloaded }?.thumbnailUrl))
            }
            if (signals.counts.localSongs > 0) {
                add(DeviceTile(signals.counts.localSongs, signals.offlineSongs.firstOrNull { it.song.isLocal }?.thumbnailUrl))
            }
            if (signals.counts.librarySongs > 0 || signals.counts.playlists > 0) add(RecentlyAddedTile(signals.latestAddedCover))
            if (signals.counts.events > 0) {
                add(HistoryTile(signals.recentIds.firstNotNullOfOrNull { signals.songs[it]?.thumbnailUrl }))
            }
            addAll(pinnedPlaylists)
        }
        if (shortcuts.isNotEmpty()) sections[HomeSlot.Shortcuts] = ShortcutsSection(shortcuts)

        if (otherPins.isNotEmpty()) sections[HomeSlot.Pinned] = PinnedSection(otherPins)
        recentArtists(signals, remote, ctx)?.let { sections[HomeSlot.RecentArtists] = it }

        val wantsNew = !(intel.enabled && intel.style == RecommendationStyle.Comfort)
        val onDisplay = discover.map { it.song.id }.toSet() + continueIds + hero?.songs?.map { it.id }.orEmpty()
        val unused = discoverAll.filterNot { it.song.id in onDisplay }
        var moreLike = if (wantsNew) moreLike(unused) else emptyList()
        fun leftForMix() = moreLike.flatMap { it.picks }.map { it.song.id }.toSet().let { shelved ->
            unused.filterNot { it.song.id in shelved }
        }
        while (moreLike.isNotEmpty() && leftForMix().size < MIN_DISCOVERY_MIX) moreLike = moreLike.dropLast(1)
        val mixPicks = leftForMix()
        if (wantsNew && mixPicks.size >= MIN_DISCOVERY_MIX) {
            sections[HomeSlot.DiscoveryMix] = DiscoveryMixSection(
                spreadArtists(rotateHead(mixPicks, mixPicks.size, ctx.seed + 2).take(HERO_SIZE), artistOf = { primaryArtistKey(it.song) }),
            )
        }
        moreLike.forEachIndexed { index, section ->
            sections[if (index == 0) HomeSlot.MoreLikeFirst else HomeSlot.MoreLikeSecond] = section
        }

        if (hero != null) {
            sections[HomeSlot.Opening] = hero
        } else {
            val device = signals.offlineSongs.filter(::allowed)
            if (device.isNotEmpty()) {
                sections[HomeSlot.Opening] = StartHereSection(deviceSongs = device.take(30), online = ctx.online)
            }
        }

        continueSection?.let { sections[HomeSlot.Continue] = it }

        if (intel.enabled && !ctx.pickArtistsDismissed && ctx.online && confidence < PICK_ARTISTS_BELOW &&
            intel.taste.seedArtists.size < MIN_SEED_ARTISTS
        ) {
            sections[HomeSlot.PickArtists] = PickArtistsSection
        }
        // ---- Each connected service's own row: its liked songs, then its mixes -----------
        // Everything in them streams from YouTube, so like the charts they need the network.
        val spotify = if (ctx.online) spotifySection(signals, spotifyMixes) else null
        val youtube = if (ctx.online) youtubeSection(signals, remote, ctx) else null

        // Lately leaves out what a service row already leads with.
        lately(
            signals, ctx,
            playlistsShown = setOfNotNull(signals.spotifyLiked?.id?.takeIf { spotify?.liked != null }) +
                youtube?.playlists.orEmpty().map { it.id },
            recentSongs = resolve(signals.recentIds),
        )?.let { sections[HomeSlot.Lately] = it }

        if (rotation.size >= HomeTaste.minimum(confidence, MIN_ROTATION_LOW, MIN_ROTATION_HIGH)) {
            sections[HomeSlot.Rotation] = RotationSection(rotation)
        }

        if (daypartSongs.size >= HomeTaste.minimum(confidence, MIN_AROUND_NOW_LOW, MIN_AROUND_NOW_HIGH)) {
            sections[HomeSlot.AroundNow] = AroundNowSection(ctx.daypart, daypartSongs)
        }

        if (discover.size >= HomeTaste.minimum(confidence, MIN_DISCOVER_LOW, MIN_DISCOVER_HIGH)) {
            sections[HomeSlot.Discover] = DiscoverSection(discover)
        }

        if (ctx.online && remote != null) {
            deepDives(signals, remote, ctx, taste, intel).forEachIndexed { index, section ->
                sections[if (index == 0) HomeSlot.DeepDive else HomeSlot.DeepDiveSecond] = section
            }
        }

        spotify?.let { sections[HomeSlot.Spotify] = it }
        youtube?.takeUnless { it.promptOnly }?.let { sections[HomeSlot.YouTube] = it }

        if (rediscover.size >= MIN_REDISCOVER) sections[HomeSlot.Rediscover] = RediscoverSection(rediscover.map(::ranked))

        if (sections.keys.all { it == HomeSlot.OfflineNotice || it == HomeSlot.PickArtists }) {
            sections[HomeSlot.Opening] = StartHereSection(deviceSongs = emptyList(), online = ctx.online)
        }

        youtube?.let { sections[HomeSlot.YouTube] = it }

        val feed = HomeOrder.order(sections.keys, ctx, taste).mapNotNull { sections[it] }
        return HomeFeed(feed, profile, ctx.daypart, ctx.online, taste)
    }

    /**
     * The day's mix.
     *
     * The familiar pool is filled from the strongest evidence down: the rotation and the
     * hour's pattern first, then old favourites, then simply what was played lately, then
     * the listener's own downloads and device files, then their library. A listener with
     * one counted play falls through to the last rungs and still gets a mix; a listener
     * with none at all but a full phone gets a mix of their phone. Only someone with
     * nothing at all gets no mix, and they get [StartHereSection] instead.
     */
    private fun buildHero(
        ctx: HomeContext,
        confidence: Double,
        intel: IntelligenceSnapshot,
        rotation: List<Song>,
        daypart: List<Song>,
        rediscover: List<Song>,
        recent: List<Song>,
        offline: List<Song>,
        unexplored: List<Song>,
        fresh: List<Song>,
    ): HeroMixSection? {
        val nightish = ctx.daypart == Daypart.Evening || ctx.daypart == Daypart.Night
        var familiarPool = (if (nightish) daypart + rotation else rotation + daypart).distinctBy { it.id }
        fun topUp(more: List<Song>) {
            if (familiarPool.size < 16) familiarPool = (familiarPool + more).distinctBy { it.id }
        }
        topUp(rediscover)
        // A young history has no rotation yet; what was played lately is still the listener's own.
        topUp(recent)
        // And so is everything they downloaded or put on the phone, network or not.
        topUp(offline)
        topUp(unexplored)

        val daypartShare = if (!ctx.online) 0.0 else when (ctx.daypart) {
            Daypart.Morning -> 0.3
            Daypart.Afternoon -> 0.5
            Daypart.Evening -> 0.4
            Daypart.Night -> 0.2
        }
        // Knowing less is a reason to offer more, not less (see HomeTaste.freshShare).
        val freshShare = HomeTaste.freshShare(daypartShare, confidence).let { share ->
            if (intel.enabled) DiscoveryMix.freshShare(share, intel.style, intel.taste) else share
        }
        val familiarIds = familiarPool.mapTo(HashSet()) { it.id }
        val freshPool = fresh.distinctBy { it.id }.filterNot { it.id in familiarIds }
        val freshCount = (HERO_SIZE * freshShare).roundToInt().coerceAtMost(freshPool.size)
        val familiar = rotateHead(familiarPool, familiarPool.size, ctx.seed).take(HERO_SIZE - freshCount)
        val minHero = HomeTaste.minimum(confidence, MIN_HERO_LOW, MIN_HERO_HIGH)
        val freshWanted = if (intel.enabled) maxOf(freshCount, minHero - familiar.size) else freshCount
        val freshPicks = rotateHead(freshPool, freshPool.size, ctx.seed + 1).take(freshWanted)

        // At least one song has to be theirs, or this is not a mix, it is a recommendation.
        if (familiar.isEmpty() || familiar.size + freshPicks.size < minHero) return null

        // Weave: two familiar, one new, so discovery arrives between songs the listener knows.
        val woven = ArrayList<Song>(familiar.size + freshPicks.size)
        val f = familiar.iterator()
        val n = freshPicks.iterator()
        while (f.hasNext() || n.hasNext()) {
            repeat(2) { if (f.hasNext()) woven += f.next() }
            if (n.hasNext()) woven += n.next()
        }
        return HeroMixSection(
            daypart = ctx.daypart,
            songs = spreadArtists(woven, artistOf = ::primaryArtistKey),
            familiar = familiar.size,
            fresh = freshPicks.size,
            offlineOnly = !ctx.online,
            confidence = confidence,
            styleable = intel.enabled,
        )
    }

    /**
     * More of whatever was played last — the first personal section any listener sees.
     *
     * It prefers the artist, because "more by this artist" is the strongest claim one play
     * supports, and falls back to the related-song graph, which `MusicService` fills the
     * first time each song plays. The [AffinityTier] it carries is what stops the copy
     * from overclaiming: one listen is framed as one listen.
     */
    private fun keepListening(
        signals: HomeSignals,
        discoverAll: List<DiscoverPick>,
        taste: HomeTasteProfile,
        ctx: HomeContext,
        allowed: (Song) -> Boolean,
    ): ContinueSection? {
        val seed = signals.recentIds.firstNotNullOfOrNull { signals.songs[it] }?.takeIf(allowed) ?: return null
        val seedArtist = seed.artists.firstOrNull()
        val played = signals.songStats.keys

        // Songs by the same artist that are not the seed itself.
        val byArtist = if (seedArtist == null) emptyList() else {
            signals.songs.values
                .filter { song ->
                    song.id != seed.id && allowed(song) &&
                        song.artists.any { it.id == seedArtist.id || it.name.equals(seedArtist.name, ignoreCase = true) }
                }
                // What they have not heard leads; what they have heard follows.
                .sortedBy { it.id in played }
                .take(12)
        }
        if (byArtist.size >= MIN_CONTINUE) {
            val affinity = taste.artists.firstOrNull { it.artistId == seedArtist?.id }
            return ContinueSection(
                seed = seed,
                kind = ContinueKind.Artist,
                songs = byArtist,
                throughName = seedArtist?.name,
                throughId = seedArtist?.id,
                tier = affinity?.tier ?: AffinityTier.Exploring,
            )
        }

        val related = discoverAll.filter { it.because?.id == seed.id }.map { it.song }
            .let { capPerArtist(it, 2, ::primaryArtistKey) }
            .take(12)
        if (related.size >= MIN_CONTINUE) {
            return ContinueSection(
                seed = seed,
                kind = ContinueKind.Related,
                songs = related,
                throughName = seedArtist?.name,
                throughId = seedArtist?.id,
                tier = AffinityTier.Exploring,
            )
        }
        return null
    }

    /** An artist's photo from the library, else from their cached artist page. */
    private fun artistImage(signals: HomeSignals, remote: HomeRemote?, artistId: String): String? =
        signals.artists[artistId]?.artist?.thumbnailUrl ?: remote?.artists?.get(artistId)?.thumbnail

    private fun pinnedIds(signals: HomeSignals, ctx: HomeContext): Set<String> =
        if (ctx.showPinned) signals.pinned.map { it.id }.toSet() else emptySet()

    /**
     * A pinned library playlist is that playlist, marked pinned: it opens its songs and plays
     * offline. Other pins are YouTube items, which offline would open to nothing.
     */
    private fun pinTiles(signals: HomeSignals, ctx: HomeContext): List<LatelyTile> {
        if (!ctx.showPinned) return emptyList()
        return signals.pinned.take(MAX_PINNED).mapNotNull { pin ->
            val local = signals.pinnedPlaylists[pin.id]
            when {
                local != null -> PlaylistTile(local)
                ctx.online -> PinnedTile(pin)
                else -> null
            }
        }
    }

    /** Only artists with a photo: the shelf would otherwise show blank circles. */
    private fun recentArtists(signals: HomeSignals, remote: HomeRemote?, ctx: HomeContext): RecentArtistsSection? {
        val pinned = pinnedIds(signals, ctx)
        val tiles = signals.artistStats
            .filter { ctx.nowMs - it.lastPlayed <= RECENT_WINDOW_MS && it.songs >= 2 && it.artistId !in pinned }
            .sortedByDescending { it.lastPlayed }
            .mapNotNull { st ->
                val artist = signals.artists[st.artistId] ?: return@mapNotNull null
                if (!ctx.online && !artist.artist.isLocal) return@mapNotNull null
                val image = artistImage(signals, remote, st.artistId) ?: return@mapNotNull null
                ArtistTile(artist, image)
            }
            .take(MAX_RECENT_ARTISTS)
        return tiles.takeIf { it.size >= 2 }?.let(::RecentArtistsSection)
    }

    private fun lately(
        signals: HomeSignals,
        ctx: HomeContext,
        playlistsShown: Set<String>,
        recentSongs: List<Song>,
    ): LatelySection? {
        val pinned = pinnedIds(signals, ctx)
        val tiles = mutableListOf<LatelyTile>()
        signals.albumStats.sortedByDescending { it.lastPlayed }.forEach { st ->
            if (tiles.size >= 6 || ctx.nowMs - st.lastPlayed > RECENT_WINDOW_MS || st.albumId in pinned) return@forEach
            val album = signals.albums[st.albumId] ?: return@forEach
            if (!ctx.online && !album.album.isLocal) return@forEach
            tiles += AlbumTile(album)
        }
        val shownAlbums = tiles.filterIsInstance<AlbumTile>().map { it.album.id }.toSet()
        recentSongs.asSequence()
            .filter { it.id !in pinned && it.song.albumId !in shownAlbums }
            .take((6 - tiles.size).coerceAtLeast(0))
            .forEach { tiles += SongTile(it) }
        signals.playlists.filterNot { it.id in playlistsShown || it.id in pinned }.take(2).forEach { tiles += PlaylistTile(it) }

        return tiles.distinctBy { it.key }.take(8).takeIf { it.size >= 2 }?.let(::LatelySection)
    }

    private fun moreLike(pool: List<DiscoverPick>): List<MoreLikeSection> =
        pool.groupBy(::seedArtist)
            .mapNotNull { (artist, picks) ->
                val shown = capPerArtist(picks, 2) { primaryArtistKey(it.song) }.take(8)
                if (artist.isNullOrBlank() || shown.size < MIN_MORE_LIKE) null
                else MoreLikeSection(artist, spreadArtists(shown, artistOf = { primaryArtistKey(it.song) }))
            }
            .sortedByDescending { it.picks.size }
            .take(2)

    private fun seedArtist(pick: DiscoverPick): String? = when (val reason = pick.reason) {
        is Reason.SimilarToArtist -> reason.artist
        else -> pick.because?.artists?.firstOrNull()?.name
    }

    private fun deepDives(
        signals: HomeSignals,
        remote: HomeRemote,
        ctx: HomeContext,
        taste: HomeTasteProfile,
        intel: IntelligenceSnapshot,
    ): List<DeepDiveSection> {
        val strong = taste.favourites.map { it.artistId }.toSet() - intel.taste.hiddenArtists
        val digests = topArtists(signals, artistIds = remote.artistIds)
            .filter { it.artistId in strong }
            .mapNotNull { remote.artists[it.artistId] }
        if (digests.isEmpty()) return emptyList()
        val first = Math.floorMod(ctx.seed / 4, digests.size.toLong()).toInt()
        val heardAlbums = signals.albumStats.map { it.albumId }.toSet()
        val listened = signals.artistStats.map { it.artistId }.toSet()
        return (digests.drop(first) + digests.take(first)).mapNotNull { digest ->
            val albums = (listOfNotNull(digest.latest) + digest.albums)
                .distinctBy { it.id }
                .filter { it.id !in heardAlbums && !(ctx.hideExplicit && it.explicit) }
                .take(8)
            val related = digest.related.filter { it.id !in listened && it.id !in intel.taste.hiddenArtists }.take(10)
            if (albums.size + related.size < 4) null else DeepDiveSection(digest, albums, related)
        }.take(2)
    }

    /**
     * The artists the listener plays most this month, most first, topped up with the artists
     * their saved music is strongest in. A saved artist comes as a stat with no plays, and
     * `songs` counting their saved songs — callers tell the two apart by `plays == 0`.
     */
    fun topArtists(signals: HomeSignals, limit: Int = 8, artistIds: Map<String, String> = emptyMap()): List<HomeArtistStat> {
        val played = signals.artistStats
            .filter { HomeRanking.isStreamableId(it.artistId) && it.monthPlays > 0 }
            .sortedByDescending { it.monthPlays * 2.0 + ln(1.0 + it.plays) }
            .take(limit)
        if (played.size >= limit) return played
        val have = played.map { it.artistId }.toSet()
        val saved = savedArtistStats(signals, artistIds)
            .filter { it.artistId !in have && it.songs >= MIN_SAVED_ARTIST_SONGS }
        return played + saved.take(limit - played.size)
    }

    /** The saved artists as play-less stats, strongest first (see [topArtists]). */
    fun savedArtistStats(signals: HomeSignals, artistIds: Map<String, String>): List<HomeArtistStat> =
        HomeTaste.savedArtists(signals, artistIds).map {
            HomeArtistStat(artistId = it.artistId, plays = 0, weekPlays = 0, monthPlays = 0, lastPlayed = 0, songs = it.songs)
        }

    /**
     * Saved artists whose names a device file gave but whose YouTube channel is not known
     * yet: what `HomeRemoteRepository.resolveArtists` should look up next.
     */
    fun unresolvedSavedArtists(signals: HomeSignals, artistIds: Map<String, String>, limit: Int): List<String> =
        signals.savedArtists
            .filter { !HomeRanking.isStreamableId(it.artistId) && it.songs >= MIN_SAVED_ARTIST_SONGS }
            .map { it.name.trim() }
            .filter { it.isNotBlank() && it.lowercase() !in artistIds && !it.equals("unknown artist", ignoreCase = true) && !it.equals("<unknown>", ignoreCase = true) }
            .distinctBy { it.lowercase() }
            .take(limit)

    /**
     * Spotify's section: the imported Liked Songs and the mixes whose songs are matched, then
     * its discovery playlists in a row of their own.
     */
    private fun spotifySection(signals: HomeSignals, mixes: List<HomeSpotifyMix>): SpotifySection? {
        val liked = signals.spotifyLiked?.takeIf { it.songCount > 0 }
            ?.let { HomeLikedSongs(it.songCount, it.songThumbnails.filterNotNull().distinct().take(4)) }
        val (discoveries, own) = mixes.filter { it.songCount >= MIN_SPOTIFY_MIX_SONGS }.partition { isDiscoveryPlaylist(it.name) }
        if (liked == null && own.isEmpty() && discoveries.isEmpty()) return null
        return SpotifySection(liked, own, discoveries)
    }

    /**
     * YouTube Music's section: the account's liked songs (synced into Shiny's likes) and the
     * mixes YouTube Music made for it, its discovery mixes, then its playlists. Signed out, it
     * offers to sign in.
     */
    private fun youtubeSection(signals: HomeSignals, remote: HomeRemote?, ctx: HomeContext): YouTubeSection? {
        if (!ctx.youtubeSignedIn) return if (ctx.offerYouTube) YouTubeSection(null, emptyList(), signIn = true) else null
        val liked = signals.counts.likedSongs.takeIf { it > 0 }?.let { HomeLikedSongs(it, signals.likedCovers) }
        val (discoveries, mixes) = remote?.youtubeMixes.orEmpty().partition { isDiscoveryPlaylist(it.title) }
        val pinned = pinnedIds(signals, ctx)
        val playlists = signals.youtubePlaylists.filterNot { it.id in pinned }
        if (liked == null && mixes.isEmpty() && discoveries.isEmpty() && playlists.isEmpty()) return null
        return YouTubeSection(liked, mixes, discoveries, playlists)
    }
}
