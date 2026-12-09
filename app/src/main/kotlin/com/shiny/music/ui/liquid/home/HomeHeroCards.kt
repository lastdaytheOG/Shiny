package com.shiny.music.ui.liquid.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.res.stringResource
import com.music.innertube.models.AlbumItem
import com.music.innertube.models.ArtistItem
import com.music.innertube.models.PlaylistItem
import com.music.innertube.models.SongItem
import com.music.innertube.models.YTItem
import com.shiny.music.R
import com.shiny.music.db.entities.PlaylistEntity
import com.shiny.music.db.entities.Song
import com.shiny.music.home.HomeLive
import com.shiny.music.models.MediaMetadata
import com.shiny.music.models.toMediaMetadata
import com.shiny.music.LocalDatabase
import com.shiny.music.ui.liquid.LiquidActions
import com.shiny.music.ui.utils.resize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun line(title: String, artists: String) = if (artists.isBlank()) title else "$title - $artists"

private fun Song.card(key: String, label: String, actions: LiquidActions) = HeroCard(
    key = key,
    label = label,
    labelCover = null,
    labelName = null,
    roundCover = false,
    title = line(title, artists.joinToString { it.name }),
    art = thumbnailUrl?.resize(1200, 1200),
    mediaId = id,
    metadata = toMediaMetadata(),
    play = { actions.open(this) },
)

private fun YTItem.card(key: String, label: String, cover: String?, name: String?, round: Boolean, actions: LiquidActions): HeroCard {
    val songMeta: MediaMetadata? = (this as? SongItem)?.toMediaMetadata()
    return HeroCard(
        opensPage = this !is SongItem,
        key = key,
        label = label,
        labelCover = cover,
        labelName = name,
        roundCover = round,
        title = when (this) {
            is SongItem -> line(title, artists.joinToString { it.name })
            is AlbumItem -> line(title, artists?.joinToString { it.name }.orEmpty())
            is PlaylistItem -> line(title, author?.name.orEmpty())
            is ArtistItem -> title
        },
        art = thumbnail?.resize(1200, 1200),
        mediaId = id,
        metadata = songMeta,
        play = { actions.open(this) },
    )
}

// Slides in priority order: last played/current track, Jump Back In mosaic, Random Plays reel (inserted in HeroCarousel),
// interleaved personalized picks, editable user playlists, keep-listening backfill, and brand-new-user starter/popular fallbacks.
@Composable
internal fun rememberHeroCards(
    live: HomeLive,
    actions: LiquidActions,
    onOpenJumpBackIn: () -> Unit,
): List<HeroCard> {
    val database = LocalDatabase.current
    val scope = rememberCoroutineScope()
    val sContinue = stringResource(R.string.home_hero_continue)
    val sRecent = stringResource(R.string.home_hero_recent)
    val sRepeat = stringResource(R.string.home_kicker_on_repeat)
    val sBack = stringResource(R.string.home_hero_back)
    val sMayLike = stringResource(R.string.home_hero_may_like)
    val sLike = stringResource(R.string.home_kicker_because_like)
    val sPlayed = stringResource(R.string.home_hero_played)
    val sInspired = stringResource(R.string.home_hero_inspired)
    val sListen = stringResource(R.string.home_kicker_listen)
    val sSimilar = stringResource(R.string.home_kicker_similar)
    val sFromPlaylists = stringResource(R.string.home_hero_from_playlists)
    val sPinnedRecent = stringResource(R.string.home_hero_pinned_recent)
    val sJumpBackIn = stringResource(R.string.home_jump_back_in)
    val sPopular = stringResource(R.string.home_hero_popular)

    val jumpCovers = remember(live.jumpBackIn) {
        live.jumpBackIn.mapNotNull { it.thumbnail?.takeIf(String::isNotEmpty)?.resize(400, 400) }.distinct().take(16)
    }

    return remember(
        live.lastPlayed,
        live.discover,
        live.similar,
        live.mostPlayed.firstOrNull(),
        live.forgotten.firstOrNull(),
        live.keepListening,
        live.localPlaylists,
        live.starter,
        live.hits,
        live.shelves,
        jumpCovers,
    ) {
        buildList {
            live.lastPlayed?.let { add(it.card("last_${it.id}", sContinue, actions)) }

            if (jumpCovers.isNotEmpty()) {
                add(
                    HeroCard(
                        opensPage = true,
                        isJumpBackIn = true,
                        key = "jump_back_in_hero",
                        label = sPinnedRecent,
                        labelCover = null,
                        labelName = null,
                        roundCover = false,
                        title = sJumpBackIn,
                        art = jumpCovers.firstOrNull(),
                        mediaId = null,
                        collage = jumpCovers,
                        play = onOpenJumpBackIn,
                    ),
                )
            }

            val discover = live.discover.take(4).mapIndexed { i, d ->
                val seed = d.seed
                val (label, name) = when (i % 4) {
                    0 -> sLike to seed.title
                    1 -> sMayLike to null
                    2 -> sPlayed to seed.title
                    else -> sInspired to seed.title
                }
                d.pick.card("discover_${d.pick.id}", label, if (name != null) seed.thumbnailUrl else null, name, false, actions)
            }
            val extras = buildList {
                live.similar.sortedBy { if (it.seedArtist != null) 0 else 1 }.take(4).forEach { row ->
                    val pick = row.items.firstOrNull { it is SongItem && !it.thumbnail.isNullOrEmpty() }
                        ?: row.items.firstOrNull { !it.thumbnail.isNullOrEmpty() }
                        ?: return@forEach
                    val card = when {
                        row.seedArtist != null -> pick.card("similar_${pick.id}", sListen, row.seedArtist.thumbnailUrl, row.seedArtist.title, true, actions)
                        row.seedAlbum != null -> pick.card("similar_${pick.id}", sPlayed, row.seedAlbum.thumbnailUrl, row.seedAlbum.title, false, actions)
                        else -> pick.card("similar_${pick.id}", sSimilar, row.seedSong?.thumbnailUrl, row.seedSong?.title, false, actions)
                    }
                    add(card)
                }
                live.mostPlayed.firstOrNull { !it.thumbnailUrl.isNullOrEmpty() }?.let { add(it.card("repeat_${it.id}", sRepeat, actions)) }
                live.forgotten.firstOrNull { !it.thumbnailUrl.isNullOrEmpty() }?.let { add(it.card("back_${it.id}", sBack, actions)) }
            }

            // A pick already shown on the hero isn't put forward twice
            val shown = HashSet<String>()
            live.lastPlayed?.id?.let(shown::add)
            val a = ArrayDeque(discover)
            val b = ArrayDeque(extras)
            while (a.isNotEmpty() || b.isNotEmpty()) {
                listOfNotNull(a.removeFirstOrNull(), b.removeFirstOrNull()).forEach { c ->
                    if (c.mediaId == null || shown.add(c.mediaId)) add(c)
                }
            }

            // Editable/imported user playlists surfaced in Showcase
            val playlistPicks = live.localPlaylists
                .filter { it.playlist.isEditable && it.songCount > 0 && it.id != "liked" && it.id != PlaylistEntity.LIKED_PLAYLIST_ID }
                .shuffled()
                .take(2)
            playlistPicks.forEach { playlist ->
                add(
                    HeroCard(
                        key = "playlist_${playlist.id}",
                        label = sFromPlaylists,
                        labelCover = null,
                        labelName = null,
                        roundCover = false,
                        title = playlist.title,
                        art = (playlist.playlist.thumbnailUrl ?: playlist.thumbnails.firstOrNull())?.resize(1200, 1200),
                        mediaId = null,
                        play = {
                            scope.launch(Dispatchers.IO) {
                                val songs = database.playlistSongs(playlist.id).first()
                                    .sortedBy { it.map.position }
                                    .map { it.song }
                                if (songs.isNotEmpty()) {
                                    withContext(Dispatchers.Main) { actions.playSongs(playlist.title, songs) }
                                }
                            }
                        },
                    ),
                )
            }

            val regularCount = count { !it.isJumpBackIn }
            if (regularCount < 5) {
                live.keepListening
                    .filter { s -> none { it.mediaId == s.id } }
                    .take(5 - regularCount)
                    .forEach { add(it.card("recent_${it.id}", sRecent, actions)) }
            }

            // Brand-new install fallback: local/imported playlists -> picked artist tracks -> trending/popular tracks
            if (none { !it.isJumpBackIn }) {
                live.localPlaylists
                    .filter { it.songCount > 0 && it.id != "liked" && it.id != PlaylistEntity.LIKED_PLAYLIST_ID }
                    .take(5)
                    .forEach { playlist ->
                        add(
                            HeroCard(
                                opensPage = true,
                                key = "starter_pl_${playlist.id}",
                                label = sFromPlaylists,
                                labelCover = null,
                                labelName = null,
                                roundCover = false,
                                title = playlist.title,
                                art = (playlist.thumbnails.firstOrNull() ?: playlist.playlist.thumbnailUrl)?.resize(1200, 1200),
                                mediaId = null,
                                play = { actions.open(playlist) },
                            ),
                        )
                    }
            }
            if (none { !it.isJumpBackIn }) {
                live.starter.take(5).forEach { st ->
                    add(st.song.card("starter_${st.song.id}", sListen, st.artistPhoto, st.artistName, true, actions))
                }
            }
            if (none { !it.isJumpBackIn }) {
                val starterFeedSongs = (live.hits.filterIsInstance<SongItem>() + live.shelves.flatMap { it.items }.filterIsInstance<SongItem>())
                    .filter { !it.thumbnail.isNullOrEmpty() }
                    .distinctBy { it.id }
                    .take(5)
                starterFeedSongs.forEach { song ->
                    add(song.card("starter_hit_${song.id}", sPopular, null, null, false, actions))
                }
            }
        }
    }
}

// What the Random Plays stack spins through: own library songs, discover picks, starter songs, and popular fallback on day 1
@Composable
internal fun rememberGachaPool(live: HomeLive, actions: LiquidActions): List<HeroCard> =
    remember(live.mostPlayed, live.forgotten, live.keepListening, live.history, live.discover, live.starter, live.hits, live.shelves) {
        val own = (live.mostPlayed + live.keepListening + live.forgotten + live.history)
            .distinctBy { it.id }
            .filter { !it.thumbnailUrl.isNullOrEmpty() }
        val baseCards = own.map { it.card("gacha_${it.id}", "", actions) } +
            live.discover.map { it.pick.card("gacha_${it.pick.id}", "", null, null, false, actions) } +
            live.starter.map { it.song.card("gacha_${it.song.id}", "", null, null, false, actions) }
        val deduped = baseCards.distinctBy { it.mediaId }
        val pool = if (deduped.size >= 4) {
            deduped
        } else {
            val fallback = (live.hits.filterIsInstance<SongItem>() + live.shelves.flatMap { it.items }.filterIsInstance<SongItem>())
                .filter { !it.thumbnail.isNullOrEmpty() }
                .map { it.card("gacha_${it.id}", "", null, null, false, actions) }
            (deduped + fallback).distinctBy { it.mediaId }
        }
        pool.shuffled().take(12)
    }
