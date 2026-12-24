package com.shiny.music.organise

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.music.innertube.SharedHttp
import com.shiny.music.artwork.AppleCatalog
import com.shiny.music.artwork.ArtworkMatcher
import com.shiny.music.artwork.Artworks
import com.shiny.music.artwork.CatalogCandidate
import com.shiny.music.db.MusicDatabase
import com.shiny.music.db.entities.SongDetails
import com.shiny.music.db.entities.SongToDescribe
import com.shiny.music.localmedia.LocalSongScanner
import com.shiny.music.localmedia.currentLocalScanConfig
import com.shiny.music.utils.PreferencesSnapshot
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import okhttp3.Request
import timber.log.Timber
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext
import kotlin.math.abs

data class FoundDetails(
    val title: String,
    val artist: String,
    val album: String?,
    val albumArtist: String?,
    val genre: String?,
    val year: Int?,
    val trackNumber: Int?,
    val discNumber: Int?,
    val composer: String?,
    val coverUrl: String?,
)

data class DetailsRun(val checked: Int, val filled: Int, val covers: Int, val offline: Boolean, val more: Boolean)

object DetailsMatch {
    private val artistBreak = Regex("[,;/&]|\\bfeat\\.?\\b|\\bft\\.?\\b", RegexOption.IGNORE_CASE)

    fun artists(text: String?): List<String> = text.orEmpty().split(artistBreak).map(String::trim).filter(String::isNotBlank)

    fun choose(candidates: List<CatalogCandidate>, title: String, artists: List<String>, album: String?, seconds: Int): CatalogCandidate? {
        val wanted = ArtworkMatcher.key(ArtworkMatcher.songTitle(title, artists))
        if (wanted.isEmpty()) return null
        val exact = candidates.filter { candidate ->
            ArtworkMatcher.key(ArtworkMatcher.songTitle(candidate.trackName, listOf(candidate.artistName))) == wanted &&
                (seconds <= 0 || candidate.trackTimeMillis <= 0 || abs(candidate.trackTimeMillis / 1000 - seconds) <= 8)
        }
        return ArtworkMatcher.choose(exact, title, artists, album, seconds)
    }

    fun describe(candidate: CatalogCandidate): FoundDetails = FoundDetails(
        title = candidate.trackName,
        artist = candidate.artistName,
        album = candidate.collectionName.ifBlank { null },
        albumArtist = candidate.collectionArtistName.ifBlank { null },
        genre = candidate.primaryGenreName.trim().takeUnless { it.isEmpty() || it.equals("Music", ignoreCase = true) },
        year = candidate.releaseDate.take(4).toIntOrNull()?.takeIf { it in 1000..9999 },
        trackNumber = candidate.trackNumber.takeIf { it > 0 },
        discNumber = candidate.discNumber.takeIf { it > 0 },
        composer = candidate.composerName.ifBlank { null },
        coverUrl = candidate.artworkUrl100.ifBlank { null },
    )

    fun leadingNumber(text: String?): Int? = text?.trim()?.takeWhile(Char::isDigit)?.toIntOrNull()?.takeIf { it > 0 }
}

@Singleton
class SongDetailsFinder @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: MusicDatabase,
    private val scanner: LocalSongScanner,
) {
    private val running = Mutex()

    suspend fun lookUp(title: String, artist: String?, album: String?, seconds: Int): FoundDetails? = withContext(Dispatchers.IO) {
        val artists = DetailsMatch.artists(artist)
        if (title.isBlank() || artists.isEmpty()) return@withContext null
        val term = "${ArtworkMatcher.songTitle(title, artists)} ${artists.first()}".trim()
        val candidates = AppleCatalog.songs(term, Artworks.storefront()) ?: throw IOException("The catalogue couldn't be reached")
        DetailsMatch.choose(candidates, title, artists, album, seconds)?.let(DetailsMatch::describe)
    }

    fun fileDetails(songId: String): SongDetails {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, Uri.parse(songId))
            fun text(key: Int) = retriever.extractMetadata(key)?.trim()?.takeIf(String::isNotEmpty)
            SongDetails(
                songId = songId,
                albumArtist = text(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST),
                genre = text(MediaMetadataRetriever.METADATA_KEY_GENRE),
                year = (text(MediaMetadataRetriever.METADATA_KEY_YEAR) ?: text(MediaMetadataRetriever.METADATA_KEY_DATE))?.take(4)?.toIntOrNull()?.takeIf { it > 0 },
                trackNumber = DetailsMatch.leadingNumber(text(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER)),
                discNumber = DetailsMatch.leadingNumber(text(MediaMetadataRetriever.METADATA_KEY_DISC_NUMBER)),
                composer = text(MediaMetadataRetriever.METADATA_KEY_COMPOSER),
            )
        } catch (e: Exception) {
            Timber.tag(TAG).d(e, "could not read a file's tags")
            SongDetails(songId = songId)
        } finally {
            runCatching { retriever.release() }
        }
    }

    suspend fun saveCover(songId: String, coverUrl: String): Boolean = withContext(Dispatchers.IO) {
        val url = ArtworkMatcher.sized(coverUrl, COVER_PX) ?: return@withContext false
        try {
            val bytes = SharedHttp.client.newCall(Request.Builder().url(url).build()).execute().use { response ->
                if (response.isSuccessful) response.body.bytes() else null
            } ?: return@withContext false
            SongCovers.save(context, songId, bytes)
            true
        } catch (e: IOException) {
            Timber.tag(TAG).d(e, "cover not saved")
            false
        }
    }

    suspend fun fillMissing(limit: Int, onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }): DetailsRun? = withContext(Dispatchers.IO) {
        if (!running.tryLock()) return@withContext null
        try {
            val now = System.currentTimeMillis()
            val songs = database.organiseDao.songsToDescribe(now - TimeUnit.DAYS.toMillis(RETRY_DAYS), limit + 1)
            val batch = songs.take(limit)
            var filled = 0
            var covers = 0
            var offline = false
            var checked = 0
            var libraryChanged = false
            for (song in batch) {
                coroutineContext.ensureActive()
                onProgress(checked, batch.size)
                val file = if (song.local) fileDetails(song.id) else null
                val needsCover = song.local && SongCovers.file(context, song.id)?.exists() == false &&
                    runCatching { !SongCovers.hasOwnPicture(context, song.id) }.getOrDefault(false)
                val complete = file != null && file.genre != null && file.year != null && song.album != null && !needsCover
                val found = if (complete) null else {
                    try {
                        lookUp(song.title, song.artist, song.album, song.duration)
                    } catch (e: IOException) {
                        offline = true
                        break
                    }.also { delay(PAUSE_MS) }
                }
                val details = merge(song, file, found, now)
                if (!store(details)) continue
                checked++
                if (song.local && (details.album != null || details.year != null)) libraryChanged = true
                if (details.genre != null || details.year != null) filled++
                if (needsCover && found?.coverUrl != null && saveCover(song.id, found.coverUrl)) covers++
            }
            onProgress(checked, batch.size)
            if (libraryChanged && PreferencesSnapshot.isLoaded) scanner.scanDevice(currentLocalScanConfig(), automatic = true)
            DetailsRun(checked, filled, covers, offline, songs.size > limit)
        } finally {
            running.unlock()
        }
    }

    private fun merge(song: SongToDescribe, file: SongDetails?, found: FoundDetails?, now: Long) = SongDetails(
        songId = song.id,
        album = if (song.local && song.album == null) found?.album else null,
        albumArtist = file?.albumArtist ?: found?.albumArtist,
        genre = file?.genre ?: found?.genre,
        year = file?.year ?: found?.year,
        trackNumber = file?.trackNumber ?: found?.trackNumber,
        discNumber = file?.discNumber ?: found?.discNumber,
        composer = file?.composer ?: found?.composer,
        checkedAt = now,
    )

    private suspend fun store(details: SongDetails): Boolean {
        var stored = false
        database.withTransaction {
            if (organiseDao.existingSongIds(listOf(details.songId)).isEmpty()) return@withTransaction
            if (organiseDao.details(details.songId)?.edited == true) return@withTransaction
            organiseDao.upsert(details)
            stored = true
        }
        return stored
    }

    private companion object {
        const val TAG = "SongDetails"
        const val PAUSE_MS = 1_200L
        const val RETRY_DAYS = 30L
        const val COVER_PX = 1000
    }
}
