package com.shiny.music.organise

import android.content.Context
import com.shiny.music.db.MusicDatabase
import com.shiny.music.db.entities.Song
import com.shiny.music.db.entities.SongDetails
import com.shiny.music.localmedia.LocalSongScanner
import com.shiny.music.localmedia.currentLocalScanConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class TagForm(
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val albumArtist: String = "",
    val genre: String = "",
    val year: String = "",
    val track: String = "",
    val disc: String = "",
    val composer: String = "",
) {
    fun with(found: FoundDetails) = TagForm(
        title = found.title.ifBlank { title },
        artist = found.artist.ifBlank { artist },
        album = found.album ?: album,
        albumArtist = found.albumArtist ?: albumArtist,
        genre = found.genre ?: genre,
        year = found.year?.toString() ?: year,
        track = found.trackNumber?.toString() ?: track,
        disc = found.discNumber?.toString() ?: disc,
        composer = found.composer ?: composer,
    )

    fun toDetails(songId: String, shown: TagForm, stored: SongDetails?, now: Long): SongDetails {
        fun name(new: String, old: String, kept: String?) = if (new.trim() == old.trim()) kept else new.trim().ifEmpty { null }
        return SongDetails(
            songId = songId,
            title = name(title, shown.title, stored?.title),
            artist = name(artist, shown.artist, stored?.artist),
            album = name(album, shown.album, stored?.album),
            albumArtist = albumArtist.trim().ifEmpty { null },
            genre = genre.trim().ifEmpty { null },
            year = year.trim().toIntOrNull()?.takeIf { it > 0 },
            trackNumber = track.trim().toIntOrNull()?.takeIf { it > 0 },
            discNumber = disc.trim().toIntOrNull()?.takeIf { it > 0 },
            composer = composer.trim().ifEmpty { null },
            edited = true,
            checkedAt = now,
        )
    }

    companion object {
        fun of(song: Song, details: SongDetails) = TagForm(
            title = song.song.title,
            artist = song.artists.joinToString(", ") { it.name },
            album = song.album?.title ?: song.song.albumName.orEmpty(),
            albumArtist = details.albumArtist.orEmpty(),
            genre = details.genre.orEmpty(),
            year = (details.year ?: song.song.year)?.toString().orEmpty(),
            track = details.trackNumber?.toString().orEmpty(),
            disc = details.discNumber?.toString().orEmpty(),
            composer = details.composer.orEmpty(),
        )
    }
}

class TagEditor @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: MusicDatabase,
    private val scanner: LocalSongScanner,
    private val finder: SongDetailsFinder,
    private val smartPlaylists: SmartPlaylists,
) {
    suspend fun load(songId: String): TagForm? = withContext(Dispatchers.IO) {
        val song = database.getSongByIdBlocking(songId)?.takeIf { it.song.isLocal } ?: return@withContext null
        TagForm.of(song, database.organiseDao.details(songId) ?: finder.fileDetails(songId))
    }

    suspend fun save(songId: String, form: TagForm, shown: TagForm, cover: ByteArray?) = withContext(Dispatchers.IO) {
        if (cover != null) SongCovers.save(context, songId, cover)
        if (form != shown || cover != null) {
            database.withTransaction {
                organiseDao.upsert(form.toDetails(songId, shown, organiseDao.details(songId), System.currentTimeMillis()))
            }
            applyToLibrary()
        }
    }

    suspend fun reset(songId: String) = withContext(Dispatchers.IO) {
        SongCovers.remove(context, songId)
        database.withTransaction { organiseDao.deleteDetails(songId) }
        applyToLibrary()
    }

    private suspend fun applyToLibrary() {
        scanner.scanDevice(currentLocalScanConfig(), automatic = true)
        smartPlaylists.refreshAll()
    }
}
