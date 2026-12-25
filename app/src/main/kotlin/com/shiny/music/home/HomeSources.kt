package com.shiny.music.home

import android.content.Context
import com.music.innertube.YouTube
import com.music.innertube.models.AlbumItem
import com.music.innertube.models.ArtistItem
import com.music.innertube.models.PlaylistItem
import com.music.innertube.models.SongItem
import com.music.innertube.models.WatchEndpoint
import com.music.innertube.models.YTItem
import com.music.innertube.pages.ArtistPage
import com.music.innertube.pages.ArtistSection
import com.music.innertube.pages.ChartsPage
import com.shiny.music.constants.ArtistSortType
import com.shiny.music.db.MusicDatabase
import com.shiny.music.db.entities.Album
import com.shiny.music.db.entities.Artist
import com.shiny.music.db.entities.Playlist
import com.shiny.music.db.entities.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.concurrent.ConcurrentHashMap

// a hero card grown from one of your songs
data class HeroDiscoverPick(val seed: Song, val pick: SongItem)

// one of your artists, albums or songs and what grew out of it
data class SimilarRow(val seedArtist: Artist?, val seedAlbum: Album?, val seedSong: Song?, val items: List<YTItem>) {
    val seedId: String get() = seedArtist?.id ?: seedAlbum?.id ?: seedSong?.id.orEmpty()
}

@Serializable
data class CommunityPlaylist(val playlist: PlaylistItem, val songs: List<SongItem>)

@Serializable
data class HomeVideo(val item: SongItem, val title: String, val subtitle: String)

@Serializable
data class HomeShelf(val title: String, val items: List<YTItem>, val browseId: String? = null, val params: String? = null, val label: String? = null)

// one artist and up to five things around them, for a box in the artist list
data class ArtistGroup(val artistId: String?, val artistName: String, val artistPhoto: String?, val items: List<YTItem>)

// what a box showed, handed to the similar page it opens so that page leads with the same things
object SimilarPicks {
    private val picks = ConcurrentHashMap<String, ArtistGroup>()
    fun put(id: String, group: ArtistGroup) {
        picks[id] = group
    }
    fun get(id: String): ArtistGroup? = picks[id]
}

// the similar rows regrouped by artist: an artist's own row stays theirs, a song's or an
// album's picks go to whoever made each pick
fun artistGroups(rows: List<SimilarRow>): List<ArtistGroup> {
    class Acc(val id: String?, val name: String, var photo: String?, val items: MutableList<YTItem> = mutableListOf())
    val groups = LinkedHashMap<String, Acc>()
    fun add(key: String, name: String, photo: String?, id: String?, item: YTItem?) {
        val g = groups.getOrPut(key) { Acc(id, name, photo) }
        if (photo != null && g.photo == null) g.photo = photo
        if (item != null && g.items.none { it.id == item.id }) g.items += item
    }
    rows.forEach { row ->
        row.items.forEach { item ->
            val seed = row.seedArtist
            when {
                item is ArtistItem -> add(item.id, item.title, item.thumbnail, item.id, null)
                seed != null -> add(seed.id, seed.title, seed.thumbnailUrl, seed.id, item)
                else -> {
                    val a = when (item) {
                        is SongItem -> item.artists.firstOrNull()
                        is AlbumItem -> item.artists?.firstOrNull()
                        else -> null
                    } ?: return@forEach
                    add(a.id ?: a.name, a.name, null, a.id, item)
                }
            }
        }
    }
    return groups.values.filter { it.items.isNotEmpty() }.map { ArtistGroup(it.id, it.name, it.photo, it.items.take(5)) }.shuffled().take(15)
}

// a song by one of the artists in the library, for a new install's hero
data class StarterPick(val song: SongItem, val artistName: String, val artistPhoto: String?)

// everything home shows that isn't the old local feed. empty lists mean not loaded or nothing yet
data class HomeLive(
    val lastPlayed: Song? = null,
    val mostPlayed: List<Song> = emptyList(),
    val history: List<Song> = emptyList(),
    val forgotten: List<Song> = emptyList(),
    val keepListening: List<Song> = emptyList(),
    val jumpBackIn: List<YTItem> = emptyList(),
    val localPlaylists: List<Playlist> = emptyList(),
    val discover: List<HeroDiscoverPick> = emptyList(),
    val similar: List<SimilarRow> = emptyList(),
    val artistGroups: List<ArtistGroup> = emptyList(),
    val community: List<CommunityPlaylist> = emptyList(),
    val musicVideos: List<HomeVideo> = emptyList(),
    val categories: List<RecommendationRowSection> = emptyList(),
    val accountPlaylists: List<PlaylistItem> = emptyList(),
    val shelves: List<HomeShelf> = emptyList(),
    val hits: List<YTItem> = emptyList(),
    val starter: List<StarterPick> = emptyList(),
    val loaded: Boolean = false,
)

// home's network rows, kept so the next launch shows the last feed straight away
class HomeFeedStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("home_feed_store", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    fun restore(into: HomeLive): HomeLive = into.copy(
        community = load("community") ?: into.community,
        musicVideos = load("videos") ?: into.musicVideos,
        categories = load("categories") ?: into.categories,
        shelves = load("shelves") ?: into.shelves,
        hits = load("hits") ?: into.hits,
    )

    fun saveCommunity(v: List<CommunityPlaylist>) = save("community", v)
    fun saveVideos(v: List<HomeVideo>) = save("videos", v)
    fun saveCategories(v: List<RecommendationRowSection>) = save("categories", v)
    fun saveShelves(v: List<HomeShelf>) = save("shelves", v)
    fun saveHits(v: List<YTItem>) = save("hits", v)

    private inline fun <reified T> load(key: String): T? =
        prefs.getString(key, null)?.let { raw -> runCatching { json.decodeFromString<T>(raw) }.getOrNull() }

    private inline fun <reified T> save(key: String, value: T) {
        runCatching { prefs.edit().putString(key, json.encodeToString(value)).apply() }
    }
}

// fetches each home row. every artist page is asked for once per load and shared
class HomeSources(
    private val database: MusicDatabase,
    private val rules: suspend () -> HomeRules = { HomeRules.None },
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val pages = ConcurrentHashMap<String, Deferred<ArtistPage?>>()
    val recommender = HomeRecommender(database, ::artistPage, rules)

    suspend fun artistPage(id: String): ArtistPage? =
        pages.computeIfAbsent(id) { scope.async { runCatching { YouTube.artist(id).getOrNull() }.getOrNull() } }.await()

    fun forgetPages() = pages.clear()

    suspend fun local(into: HomeLive): HomeLive = coroutineScope {
        val since = daysAgo(14)
        val historyDef = async { database.libraryDao.recentHistory(15).first() }
        val mostPlayedDef = async { database.mostPlayedSongs(fromTimeStamp = daysAgo(30), limit = 20).first().distinctBy { it.id }.take(20) }
        val forgottenDef = async { database.forgottenFavorites().first().distinctBy { it.id }.shuffled().take(20) }
        val keepDef = async { database.mostPlayedSongs(fromTimeStamp = since, limit = 15, offset = 5).first().shuffled().take(10) }
        val playlistsDef = async { database.playlistsByUpdatedDateAsc().first().distinctBy { it.id } }
        val albumsDef = async { database.mostPlayedAlbums(fromTimeStamp = since, limit = 8, offset = 2).first().filter { it.album.thumbnailUrl != null }.shuffled().take(5) }
        val artistsDef = async { database.mostPlayedArtists(fromTimeStamp = since).first().filter { it.artist.isYouTubeArtist && it.artist.thumbnailUrl != null }.shuffled().take(5) }
        val pinnedDef = async { runCatching { database.speedDialDao.getAll().first().map { it.toYTItem() } }.getOrDefault(emptyList()) }

        val history = historyDef.await().distinctBy { song ->
            val title = song.song.title.trim().lowercase()
            if (title.isEmpty()) song.id
            else "$title|${song.artists.firstOrNull()?.name?.trim()?.lowercase().orEmpty()}"
        }
        val mostPlayed = mostPlayedDef.await()
        val forgotten = forgottenDef.await()
        val keep = keepDef.await()
        val playlists = playlistsDef.await()
        val albums = albumsDef.await()
        val artists = artistsDef.await()
        val pinned = pinnedDef.await()
        // pins first, then what you've had on these two weeks, topped up with your most played
        val keepItems = (keep.map { it.asItem() } + albums.map { it.asItem() } + artists.map { it.asItem() }).shuffled()
        val jump = (pinned + keepItems + mostPlayed.map { it.asItem() }).distinctBy { it.id }.take(27)
        into.copy(
            jumpBackIn = jump,
            lastPlayed = history.firstOrNull(),
            history = history,
            mostPlayed = mostPlayed,
            forgotten = forgotten,
            keepListening = keep,
            localPlaylists = playlists,
        )
    }

    // seeds from three directions so the cards don't all orbit one song: something you liked,
    // something you play all the time, something you played just now. one per artist
    suspend fun discover(): List<HeroDiscoverPick> {
        val events = database.events().first()
        val liked = database.likedSongsByCreateDateAsc().first()
        val rules = rules()
        val recent = events.map { it.song }.distinctBy { it.id }
        if (recent.isEmpty() && liked.isEmpty()) return emptyList()
        val counts = events.groupingBy { it.song.id }.eachCount()
        val most = recent.sortedByDescending { counts[it.id] ?: 0 }
        val seeds = buildList<Song> {
            fun takeFrom(songs: List<Song>, n: Int) {
                songs.shuffled()
                    .filter { s -> rules.growsFrom(s) && none { it.id == s.id } && none { it.artists.firstOrNull()?.id == s.artists.firstOrNull()?.id } }
                    .take(n)
                    .forEach(::add)
            }
            takeFrom(liked, 2)
            takeFrom(most.take(20), 2)
            takeFrom(recent.take(15), 2)
            if (size < 5) takeFrom(recent, 5 - size)
        }
        val heard = recent.mapTo(HashSet()) { it.id }
        val found = coroutineScope {
            seeds.map { seed ->
                async(Dispatchers.IO) {
                    val endpoint = YouTube.next(WatchEndpoint(videoId = seed.id)).getOrNull()?.relatedEndpoint ?: return@async null
                    val page = YouTube.related(endpoint).getOrNull() ?: return@async null
                    val candidates = page.songs.filter { it.id != seed.id && rules.allows(it) }
                    val pick = candidates.filter { it.id !in heard && rules.lastHeard(it) == null }.shuffled().firstOrNull()
                        ?: candidates.filter { rules.lastHeard(it) == null }.shuffled().firstOrNull()
                        ?: candidates.shuffled().firstOrNull()
                    pick?.let { HeroDiscoverPick(seed, it) }
                }
            }.awaitAll().filterNotNull()
        }
        // one card per artist, so one act can't take over the hero
        return found.distinctBy { it.pick.id }.distinctBy { it.pick.artists.firstOrNull()?.name ?: it.pick.id }.shuffled()
    }

    suspend fun similar(): List<SimilarRow> = coroutineScope {
        val since = daysAgo(14)
        val artists = database.mostPlayedArtists(fromTimeStamp = since, limit = 15).first()
            .filter { it.artist.isYouTubeArtist }.shuffled().take(4)
            .map { artist ->
                async(Dispatchers.IO) {
                    val items = artistPage(artist.id)?.sections.orEmpty().takeLast(3).flatMap { it.items }
                    items.distinctBy { it.id }.shuffled().take(12).takeIf { it.isNotEmpty() }?.let { SimilarRow(artist, null, null, it) }
                }
            }
        val songs = database.mostPlayedSongs(fromTimeStamp = since, limit = 15).first()
            .filter { it.album != null }.shuffled().take(3)
            .map { song ->
                async(Dispatchers.IO) {
                    val endpoint = YouTube.next(WatchEndpoint(videoId = song.id)).getOrNull()?.relatedEndpoint ?: return@async null
                    val page = YouTube.related(endpoint).getOrNull() ?: return@async null
                    val items = (page.songs.shuffled().take(10) + page.albums.shuffled().take(5) + page.artists.shuffled().take(3) + page.playlists.shuffled().take(3))
                        .distinctBy { it.id }.shuffled()
                    items.takeIf { it.isNotEmpty() }?.let { SimilarRow(null, null, song, it) }
                }
            }
        val albums = database.mostPlayedAlbums(fromTimeStamp = since, limit = 10).first()
            .filter { it.album.thumbnailUrl != null }.shuffled().take(2)
            .map { album ->
                async(Dispatchers.IO) {
                    val items = ArrayList<YTItem>()
                    YouTube.album(album.id).getOrNull()?.let { items += it.otherVersions }
                    album.artists.firstOrNull()?.id?.let { id -> artistPage(id)?.sections?.lastOrNull()?.items?.let { items += it } }
                    items.distinctBy { it.id }.shuffled().take(10).takeIf { it.isNotEmpty() }?.let { SimilarRow(null, album, null, it) }
                }
            }
        (artists + songs + albums).awaitAll().filterNotNull().shuffled()
    }

    suspend fun community(): List<CommunityPlaylist> {
        val since = daysAgo(28)
        val artistSeeds = database.mostPlayedArtists(fromTimeStamp = since, limit = 10).first().filter { it.artist.isYouTubeArtist }.shuffled().take(3)
        val songSeeds = database.mostPlayedSongs(fromTimeStamp = since, limit = 5).first().shuffled().take(2)
        fun ok(p: PlaylistItem, artistName: String? = null) =
            p.author?.name !in setOf("YouTube Music", "YouTube", "Playlist") && p.author?.name != artistName &&
                !p.id.startsWith("RD") && !p.id.startsWith("OLAK")
        val candidates = coroutineScope {
            val a = artistSeeds.map { seed ->
                async(Dispatchers.IO) {
                    artistPage(seed.id)?.sections.orEmpty().flatMap { it.items.filterIsInstance<PlaylistItem>() }.filter { ok(it, seed.artist.name) }
                }
            }
            val b = songSeeds.map { seed ->
                async(Dispatchers.IO) {
                    val endpoint = YouTube.next(WatchEndpoint(videoId = seed.id)).getOrNull()?.relatedEndpoint ?: return@async emptyList()
                    YouTube.related(endpoint).getOrNull()?.playlists.orEmpty().filter { ok(it) }
                }
            }
            (a + b).awaitAll().flatten()
        }.distinctBy { it.id }.shuffled().take(5)
        return coroutineScope {
            candidates.map { p ->
                async(Dispatchers.IO) {
                    val page = YouTube.playlist(p.id).getOrNull() ?: return@async null
                    val songs = page.songs.take(10)
                    if (songs.isEmpty()) null else CommunityPlaylist(p.copy(songCountText = page.playlist.songCountText ?: p.songCountText), songs)
                }
            }.awaitAll().filterNotNull().shuffled()
        }
    }

    // "music videos": the video shelves off the pages of who you play most this
    // month, a few each, dealt out one artist at a time
    suspend fun artistVideos(): List<HomeVideo> {
        val artists = database.mostPlayedArtists(fromTimeStamp = daysAgo(30), limit = 10).first()
            .filter { it.artist.isYouTubeArtist }
            .sortedByDescending { it.timeListened ?: 0 }
            .take(6)
        if (artists.isEmpty()) return emptyList()
        val per = coroutineScope {
            artists.map { artist ->
                async(Dispatchers.IO) {
                    ArtistVideos.musicVideos(artistPage(artist.id)?.sections.orEmpty())
                        .take(6).shuffled().take(3).map { ArtistVideos.video(it, artist.artist.name) }
                }
            }.awaitAll()
        }
        return ArtistVideos.interleave(per, 12).distinctBy { it.item.id }
    }

    suspend fun hits(): List<YTItem> {
        fun top(page: ChartsPage?) = page?.sections?.firstOrNull { it.chartType == ChartsPage.ChartType.TOP } ?: page?.sections?.firstOrNull { it.items.isNotEmpty() }
        var section = top(YouTube.getChartsPage().onFailure { android.util.Log.w("HomeFeed", "charts failed", it) }.getOrNull())
        if (section == null) {
            delay(1500)
            section = top(YouTube.getChartsPage().getOrNull())
        }
        return section?.items?.distinctBy { it.id }?.take(20).orEmpty()
    }

    // youtube's own home shelves, minus trending and community ones
    suspend fun youtubeHome(): List<HomeShelf> {
        val first = YouTube.home().onFailure { android.util.Log.w("HomeFeed", "youtube home failed", it) }.getOrNull() ?: return emptyList()
        // a signed-out first page can come back as chips only, the shelves follow in the continuation
        var sections = first.sections
        var cont = first.continuation
        var pages = 0
        while (sections.size < 4 && cont != null && pages < 2) {
            val more = YouTube.home(continuation = cont).getOrNull() ?: break
            sections = sections + more.sections
            cont = more.continuation
            pages++
        }
        android.util.Log.d("HomeFeed", "youtube home: ${first.sections.size} then ${sections.size} sections")
        return sections.mapNotNull { s ->
            val t = s.title.lowercase()
            if ("trending" in t || "community" in t || "music video" in t) return@mapNotNull null
            val items = s.items.distinctBy { it.id }
            if (items.isEmpty()) null else HomeShelf(s.title, items, s.endpoint?.browseId, s.endpoint?.params, s.label?.takeIf { it.isNotBlank() })
        }
    }

    suspend fun accountPlaylists(): List<PlaylistItem> =
        YouTube.library("FEmusic_liked_playlists").getOrNull()?.items.orEmpty()
            .filterIsInstance<PlaylistItem>().distinctBy { it.id }.filterNot { it.id == "SE" }

    suspend fun starter(seedArtistIds: List<String> = emptyList()): List<StarterPick> {
        if (database.eventCount().first() > 0) return emptyList()
        val dbArtists = database.artists(ArtistSortType.CREATE_DATE, true).first()
            .filter { it.artist.isYouTubeArtist }
            .associateBy { it.id }
        val targetIds = (seedArtistIds + dbArtists.keys).distinct().take(5)
        if (targetIds.isEmpty()) return emptyList()
        return coroutineScope {
            targetIds.map { artistId ->
                async(Dispatchers.IO) {
                    val page = artistPage(artistId) ?: return@async null
                    val top = page.sections.orEmpty().firstNotNullOfOrNull { s ->
                        s.items.filterIsInstance<SongItem>().filter { !it.thumbnail.isNullOrEmpty() }.takeIf { it.isNotEmpty() }
                            ?: s.items.filterIsInstance<SongItem>().takeIf { it.isNotEmpty() }
                    } ?: return@async null
                    val known = dbArtists[artistId]
                    val name = known?.artist?.name?.takeIf { it.isNotBlank() } ?: page.artist.title
                    val photo = known?.artist?.thumbnailUrl ?: page.artist.thumbnail
                    StarterPick(top.take(3).random(), name, photo)
                }
            }.awaitAll().filterNotNull()
        }
    }
}

private fun Song.asItem(): YTItem = SongItem(
    id = id,
    title = title,
    artists = artists.map { com.music.innertube.models.Artist(name = it.name, id = it.id) },
    thumbnail = thumbnailUrl.orEmpty(),
    explicit = song.explicit,
)

private fun Album.asItem(): YTItem = AlbumItem(
    browseId = id,
    playlistId = album.playlistId.orEmpty(),
    title = title,
    artists = artists.map { com.music.innertube.models.Artist(name = it.name, id = it.id) },
    year = album.year,
    thumbnail = thumbnailUrl.orEmpty(),
)

private fun Artist.asItem(): YTItem = ArtistItem(
    id = id,
    title = title,
    thumbnail = thumbnailUrl,
    shuffleEndpoint = null,
    radioEndpoint = null,
)

object ArtistVideos {
    // audio-only tracks are ATV, podcasts have their own type
    private val VideoTypes = setOf("MUSIC_VIDEO_TYPE_OMV", "MUSIC_VIDEO_TYPE_UGC", "MUSIC_VIDEO_TYPE_OFFICIAL_SOURCE_MUSIC")
    private val LiveTitle = Regex("\\b(live|langsung|en vivo|ao vivo|en directo|en direct|dal vivo|konser|concerts?)\\b|라이브|ライブ|现场|現場", RegexOption.IGNORE_CASE)
    private val NotAVideo = Regex("\\b(lyrics?|lirik|audio|visuali[sz]er|teaser|trailer|behind the scenes|making of|shorts|dance practice)\\b", RegexOption.IGNORE_CASE)
    private val Tags = Regex("\\s*[(\\[][^)\\]]*\\b(official|mv|m/v|music video|video|4k|hd)\\b[^)\\]]*[)\\]]", RegexOption.IGNORE_CASE)

    private fun isVideo(s: SongItem) = s.musicVideoType in VideoTypes || (s.musicVideoType == null && s.album == null)

    // shelf titles come in the user's language, so shelves are found by what's in them: rows of
    // videos, skipping live-performance shelves so music videos stay clean
    fun musicVideos(sections: List<ArtistSection>): List<SongItem> {
        val videoShelves = sections.filter { s ->
            val n = s.items.count { it is SongItem && isVideo(it) && it.album == null }
            n > 0 && n * 4 >= s.items.size * 3
        }
        val live = videoShelves.firstOrNull { LiveTitle.containsMatchIn(it.title) } ?: videoShelves.getOrNull(1)
        val videos = videoShelves.firstOrNull { it !== live }
        return videos?.items.orEmpty().filterIsInstance<SongItem>()
            .filter { isVideo(it) && !NotAVideo.containsMatchIn(it.title) }
            .distinctBy { it.title.lowercase() }
    }

    fun video(item: SongItem, artistName: String): HomeVideo {
        val title = item.title.replace(Tags, "").trim().removePrefix("$artistName - ").ifBlank { item.title }
        return HomeVideo(item, title, item.artists.joinToString { it.name }.ifBlank { artistName })
    }

    // one from each list in turn
    fun <T> interleave(lists: List<List<T>>, limit: Int): List<T> = buildList {
        var i = 0
        while (size < limit && lists.any { i < it.size }) {
            lists.forEach { l -> if (i < l.size && size < limit) add(l[i]) }
            i++
        }
    }
}
