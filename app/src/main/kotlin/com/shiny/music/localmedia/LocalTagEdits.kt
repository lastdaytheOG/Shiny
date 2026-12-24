package com.shiny.music.localmedia

import com.shiny.music.db.entities.SongDetails
import com.shiny.music.localmedia.LocalSongScanner.LocalArtistRecord
import com.shiny.music.localmedia.LocalSongScanner.LocalTrackRecord

internal object LocalTagEdits {
    fun apply(
        tracks: List<LocalTrackRecord>,
        details: Map<String, SongDetails>,
        splitArtists: (String) -> List<String>,
        artistId: (name: String, index: Int) -> String,
        albumId: (name: String, primaryArtistId: String?) -> String,
    ): List<LocalTrackRecord> {
        if (details.isEmpty()) return tracks
        val knownArtists = HashMap<String, String>()
        val knownAlbums = HashMap<Pair<String, String?>, String>()
        tracks.forEach { track ->
            val own = details[track.id]
            if (own?.artist == null) track.artists.forEach { knownArtists.putIfAbsent(it.name.lowercase(), it.id) }
            if (own?.artist == null && own?.album == null && track.albumName != null && track.albumId != null) {
                knownAlbums.putIfAbsent(track.albumName.lowercase() to track.artists.firstOrNull()?.id, track.albumId)
            }
        }
        return tracks.map { track ->
            val own = details[track.id] ?: return@map track
            val artists = own.artist?.let { text ->
                splitArtists(text).mapIndexed { index, name -> LocalArtistRecord(knownArtists[name.lowercase()] ?: artistId(name, index), name) }
                    .distinctBy { it.id }
            } ?: track.artists
            val album = own.album ?: track.albumName
            track.copy(
                title = own.title ?: track.title,
                artists = artists,
                albumName = album,
                albumId = when {
                    album == null -> null
                    own.album == null && own.artist == null -> track.albumId
                    else -> {
                        val primary = artists.firstOrNull()?.id
                        knownAlbums[album.lowercase() to primary] ?: albumId(album, primary)
                    }
                },
                year = if (own.edited) own.year ?: track.year else track.year ?: own.year,
            )
        }
    }
}
