package com.shiny.music.importer

import com.music.innertube.models.Album
import com.music.innertube.models.Artist
import com.music.innertube.models.SongItem
import com.shiny.music.discover.Assessment
import com.shiny.music.discover.CandidateKind
import com.shiny.music.discover.ChartMatcher
import com.shiny.music.discover.ChartResolver
import com.shiny.music.discover.Fit
import com.shiny.music.discover.MatchTarget
import com.shiny.music.models.MediaMetadata
import com.shiny.music.playback.lossless.Recording
import kotlin.math.abs

data class WantedSong(
    val title: String,
    val artist: String,
    val album: String? = null,
    val seconds: Int = 0,
    val explicit: Boolean = false,
)

sealed interface SongMatch {
    val options: List<SongItem>

    data class Sure(val song: SongItem, override val options: List<SongItem>) : SongMatch
    data class Unsure(override val options: List<SongItem>) : SongMatch
    data object None : SongMatch {
        override val options: List<SongItem> = emptyList()
    }
}

object SongMatcher {
    const val MAX_OPTIONS = 5
    private const val SAME_LENGTH = 3
    private const val NEAR_LENGTH = 10
    private const val OTHER_EDIT = 45
    private const val UPLOAD = 0.3

    private class Judged(val song: SongItem, val sure: Boolean, val score: Double)

    fun match(wanted: WantedSong, candidates: List<SongItem>): SongMatch {
        val judged = candidates.distinctBy { it.id }.mapIndexedNotNull { rank, song -> judge(wanted, song, rank) }.sortedByDescending { it.score }
        val options = judged.map { it.song }.take(MAX_OPTIONS)
        val sure = judged.filter { it.sure }.maxByOrNull { it.score }
        return when {
            sure != null -> SongMatch.Sure(sure.song, (listOf(sure.song) + options).distinctBy { it.id }.take(MAX_OPTIONS))
            options.isNotEmpty() -> SongMatch.Unsure(options)
            else -> SongMatch.None
        }
    }

    fun agrees(wanted: WantedSong, song: MediaMetadata): Boolean {
        val offered = SongItem(
            id = song.id,
            title = song.title,
            artists = song.artists.map { Artist(name = it.name, id = it.id) },
            album = song.album?.let { Album(name = it.title, id = it.id) },
            duration = song.duration.takeIf { it > 0 },
            musicVideoType = song.musicVideoType,
            thumbnail = song.thumbnailUrl.orEmpty(),
            explicit = song.explicit,
        )
        return judge(wanted, offered, 0)?.sure == true
    }

    private fun judge(wanted: WantedSong, song: SongItem, rank: Int): Judged? {
        val candidate = ChartResolver.candidate(song)
        val upload = candidate.kind == CandidateKind.Other
        val offered = if (upload) candidate.copy(kind = CandidateKind.OfficialVideo) else candidate
        val length = song.duration ?: 0
        val apart = if (wanted.seconds > 0 && length > 0) abs(wanted.seconds - length) else null
        val target = MatchTarget(title = wanted.title, credit = wanted.artist.ifBlank { "Various Artists" }, explicit = wanted.explicit)
        val fit = ChartMatcher.assess(target, offered)
        val twin = isTwin(wanted, song, apart)
        val sureTitle = (fit.fit == Fit.Exact && fit.artistKnown) || twin
        val maybe = sureTitle || fit.fit != Fit.None || sameLength(wanted, song, apart)
        if (!maybe) return null
        val score = score(fit, twin, apart, wanted, song, rank) - if (upload) UPLOAD else 0.0
        val lengthAgrees = apart == null || apart <= NEAR_LENGTH
        return Judged(song, sureTitle && lengthAgrees && !upload, score)
    }

    private fun isTwin(wanted: WantedSong, song: SongItem, apart: Int?): Boolean {
        if (apart == null || apart > SAME_LENGTH || wanted.artist.isBlank()) return false
        val mine = Recording.of(wanted.title, wanted.artist, wanted.seconds)
        val other = Recording.of(song.title, song.artists.joinToString(";") { it.name }, song.duration ?: 0)
        if (!mine.matchesTitleArtist(other)) return false
        val asked = ChartMatcher.tags(wanted.title)
        val given = ChartMatcher.tags(song.title)
        return asked.hard == given.hard && asked.performance == given.performance
    }

    private fun sameLength(wanted: WantedSong, song: SongItem, apart: Int?): Boolean =
        apart != null && apart <= 1 && wanted.artist.isNotBlank() &&
            ChartMatcher.artistScore(wanted.artist, null, song.artists.map { it.name }) == 1.0

    private fun score(fit: Assessment, twin: Boolean, apart: Int?, wanted: WantedSong, song: SongItem, rank: Int): Double {
        val base = when {
            fit.fit == Fit.Exact -> 1.0 + fit.score
            twin -> 1.8
            fit.fit == Fit.Alternative -> 0.9 + fit.score / 10
            fit.fit == Fit.Partial -> 0.6 + fit.score / 10
            else -> 0.4
        }
        val length = when {
            apart == null -> 0.0
            apart <= 1 -> 0.3
            apart <= SAME_LENGTH -> 0.25
            apart <= NEAR_LENGTH -> 0.05
            apart <= OTHER_EDIT -> -0.2
            else -> -0.4
        }
        val album = song.album?.name
        val sameAlbum = if (wanted.album != null && album != null && ChartMatcher.similarity(wanted.album, album) >= 0.8) 0.08 else 0.0
        return base + length + sameAlbum - rank * 0.004
    }
}
