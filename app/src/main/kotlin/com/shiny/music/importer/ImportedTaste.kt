package com.shiny.music.importer

import com.shiny.music.db.daos.ImportDao
import com.shiny.music.db.entities.HomeAlbumStat
import com.shiny.music.db.entities.HomeArtistStat
import com.shiny.music.db.entities.HomeSongStat
import com.shiny.music.db.entities.ImportedAlbumStat
import com.shiny.music.db.entities.ImportedArtistStat
import com.shiny.music.db.entities.ImportedRecentStat
import com.shiny.music.db.entities.ImportedSongStat
import kotlin.math.roundToInt

class ImportedTaste(
    private val songs: List<ImportedSongStat>,
    private val recent: Map<String, ImportedRecentStat>,
    private val artists: List<ImportedArtistStat>,
    private val recentArtists: Map<String, ImportedArtistStat>,
    private val albums: List<ImportedAlbumStat>,
) {
    val plays: Int = songs.sumOf { counted(it.plays) }

    fun songs(own: List<HomeSongStat>): List<HomeSongStat> {
        if (songs.isEmpty()) return own
        val merged = own.associateByTo(LinkedHashMap()) { it.songId }
        songs.forEach { stat ->
            val lately = recent[stat.songId]
            val base = merged[stat.songId]
            merged[stat.songId] = HomeSongStat(
                songId = stat.songId,
                plays = (base?.plays ?: 0) + counted(stat.plays),
                playTime = (base?.playTime ?: 0L) + stat.playTime,
                firstPlayed = minOf(base?.firstPlayed ?: Long.MAX_VALUE, stat.firstPlayed),
                lastPlayed = maxOf(base?.lastPlayed ?: 0L, stat.lastPlayed),
                weekPlays = (base?.weekPlays ?: 0) + (lately?.weekPlays ?: 0),
                weekPlayTime = (base?.weekPlayTime ?: 0L) + (lately?.weekPlayTime ?: 0L),
                monthPlays = (base?.monthPlays ?: 0) + (lately?.monthPlays ?: 0),
                daypartPlays = base?.daypartPlays ?: 0,
            )
        }
        return merged.values.toList()
    }

    fun artists(own: List<HomeArtistStat>, limit: Int): List<HomeArtistStat> {
        if (artists.isEmpty()) return own
        val merged = own.associateByTo(LinkedHashMap()) { it.artistId }
        artists.forEach { stat ->
            val lately = recentArtists[stat.artistId]
            val base = merged[stat.artistId]
            merged[stat.artistId] = HomeArtistStat(
                artistId = stat.artistId,
                plays = (base?.plays ?: 0) + counted(stat.plays),
                weekPlays = (base?.weekPlays ?: 0) + (lately?.weekPlays ?: 0),
                monthPlays = (base?.monthPlays ?: 0) + (lately?.monthPlays ?: 0),
                lastPlayed = maxOf(base?.lastPlayed ?: 0L, stat.lastPlayed),
                songs = maxOf(base?.songs ?: 0, stat.songs),
            )
        }
        return merged.values.sortedByDescending { it.lastPlayed }.take(limit * 2)
    }

    fun albums(own: List<HomeAlbumStat>, limit: Int): List<HomeAlbumStat> {
        if (albums.isEmpty()) return own
        val merged = own.associateByTo(LinkedHashMap()) { it.albumId }
        albums.forEach { stat ->
            val base = merged[stat.albumId]
            merged[stat.albumId] = HomeAlbumStat(
                albumId = stat.albumId,
                songsPlayed = maxOf(base?.songsPlayed ?: 0, stat.songsPlayed),
                plays = (base?.plays ?: 0) + counted(stat.plays),
                lastPlayed = maxOf(base?.lastPlayed ?: 0L, stat.lastPlayed),
            )
        }
        return merged.values.sortedByDescending { it.lastPlayed }.take(limit * 2)
    }

    companion object {
        val None = ImportedTaste(emptyList(), emptyMap(), emptyList(), emptyMap(), emptyList())

        private fun counted(weight: Double): Int = weight.roundToInt().coerceAtLeast(if (weight > 0) 1 else 0)

        suspend fun read(dao: ImportDao, weekFrom: Long, monthFrom: Long): ImportedTaste {
            if (!dao.hasHistory()) return None
            return ImportedTaste(
                songs = dao.songStats(),
                recent = dao.recentStats(weekFrom, monthFrom).associateBy { it.songId },
                artists = dao.artistStats(ARTISTS),
                recentArtists = dao.recentArtistStats(weekFrom, monthFrom).associateBy { it.artistId },
                albums = dao.albumStats(ALBUMS),
            )
        }

        private const val ARTISTS = 300
        private const val ALBUMS = 60
    }
}
