package com.shiny.music.home

import com.music.innertube.models.AlbumItem
import com.music.innertube.models.ArtistItem
import com.music.innertube.models.SongItem
import com.music.innertube.models.YTItem
import com.shiny.music.db.entities.MusicFeedback
import com.shiny.music.db.entities.Song
import com.shiny.music.intelligence.FeedbackKind
import com.shiny.music.intelligence.HeardSongs
import com.shiny.music.intelligence.SongIdentity

class HomeRules(
    private val songs: Set<String> = emptySet(),
    private val artists: Set<String> = emptySet(),
    private val quietArtists: Set<String> = emptySet(),
    private val heard: HeardSongs = HeardSongs.None,
) {
    fun allows(item: YTItem): Boolean = when (item) {
        is SongItem -> item.id !in songs && item.artists.none { it.id in artists }
        is AlbumItem -> item.artists.orEmpty().none { it.id in artists }
        is ArtistItem -> item.id !in artists
        else -> true
    }

    fun growsFrom(song: Song): Boolean = song.id !in songs && song.artists.all { growsFrom(it.id) }

    fun growsFrom(artistId: String): Boolean = artistId !in artists && artistId !in quietArtists

    fun lastHeard(song: SongItem): Long? =
        heard.lastHeard(song.id, SongIdentity.of(song.title, song.artists.map { it.name }))

    fun fresh(items: List<SongItem>, minimum: Int): List<SongItem> {
        val (open, played) = items.map { it to lastHeard(it) }.partition { it.second == null }
        val missing = minimum - open.size
        if (missing <= 0) return open.map { it.first }
        return (open + played.sortedBy { it.second }.take(missing)).map { it.first }
    }

    fun visible(row: RecommendationRowSection): RecommendationRowSection? {
        if (row.browseId in artists) return null
        if (row.kind == RecRowKind.BecauseYouLike && row.id.removePrefix("because_") in songs) return null
        return row.copy(items = row.items.filter(::allows))
    }

    fun visible(live: HomeLive): HomeLive = live.copy(
        discover = live.discover.filter { growsFrom(it.seed) && allows(it.pick) },
        similar = live.similar.mapNotNull { row ->
            if (row.seedId in artists || row.seedId in songs) null
            else row.copy(items = row.items.filter(::allows)).takeIf { it.items.isNotEmpty() }
        },
        artistGroups = live.artistGroups.mapNotNull { group ->
            if (group.artistId in artists) null
            else group.copy(items = group.items.filter(::allows)).takeIf { it.items.isNotEmpty() }
        },
    )

    companion object {
        val None = HomeRules()

        fun of(feedback: List<MusicFeedback>, heard: HeardSongs = HeardSongs.None): HomeRules {
            fun ids(vararg kinds: FeedbackKind) = kinds.mapTo(HashSet()) { it.name }.let { names ->
                feedback.filter { it.kind in names }.mapTo(HashSet()) { it.targetId }
            }
            return HomeRules(
                songs = ids(FeedbackKind.BlockSong, FeedbackKind.NotInterested),
                artists = ids(FeedbackKind.HideArtist),
                quietArtists = ids(FeedbackKind.LessLikeThis),
                heard = heard,
            )
        }
    }
}
