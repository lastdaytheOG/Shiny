package com.shiny.music.ui.liquid

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.compositionLocalOf
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.cache.SimpleCache
import com.shiny.music.constants.*
import com.shiny.music.db.MusicDatabase
import com.shiny.music.db.entities.Song
import com.shiny.music.di.DownloadCache
import com.shiny.music.di.PlayerCache
import com.shiny.music.downloads.DownloadFolderStore
import com.shiny.music.home.hasUsableConnection
import com.shiny.music.home.homeOnlineFlow
import com.shiny.music.utils.dataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

data class OfflineMusic(
    val songs: List<Song> = emptyList(),
    val downloads: Set<String> = emptySet(),
    val cached: Set<String> = emptySet(),
    val playlists: Set<String> = emptySet(),
    val ready: Boolean = false,
) {
    val ids = songs.mapTo(hashSetOf()) { it.id }
    val savedSongs = songs.filter { it.id in downloads }
    val cachedSongs = songs.filter { it.id in cached }
    val deviceSongs = songs.filter { it.song.isLocal }
}

val LocalOffline = compositionLocalOf<OfflineMusic?> { null }

internal fun completeLength(metadata: Long, fallback: Long?): Long? =
    (metadata.takeIf { it > 0 } ?: fallback)?.takeIf { it > 0 }

internal inline fun completeMedia(metadata: Long, fallback: Long?, cached: (Long) -> Boolean): Boolean {
    val size = completeLength(metadata, fallback) ?: return false
    return cached(size)
}

internal inline fun nextPlayableIndex(
    start: Int, count: Int, next: (Int) -> Int, playable: (Int) -> Boolean,
): Int? {
    if (start !in 0 until count) return null
    var index = start
    repeat(count - 1) {
        index = next(index)
        if (index !in 0 until count || index == start) return null
        if (playable(index)) return index
    }
    return null
}

@Singleton
@OptIn(ExperimentalCoroutinesApi::class)
class OfflineAvailabilityRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: MusicDatabase,
    @PlayerCache private val streams: SimpleCache,
    @DownloadCache private val downloads: SimpleCache,
    private val folder: DownloadFolderStore,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val preferences = context.dataStore.data.map {
        Triple(it[LocalSongsHiddenIdsKey].orEmpty(), it[HideExplicitKey] ?: false, it[HideVideoSongsKey] ?: false)
    }.distinctUntilChanged()

    // Cache keys alone do not imply that the end of a stream is on disk.
    private fun SimpleCache.complete(song: Song): Boolean {
        return completeMedia(ContentMetadata.getContentLength(getContentMetadata(song.id)),
            song.format?.contentLength) { length -> isCached(song.id, 0, length) }
    }

    private fun readable(id: String) = runCatching {
        context.contentResolver.openFileDescriptor(Uri.parse(id), "r")?.use { it.statSize != 0L } == true
    }.getOrDefault(false)

    private val refreshes = MutableStateFlow(0)
    fun refresh() { refreshes.update { it + 1 } }

    private fun scan(): Flow<OfflineMusic> {
        val caches = flow {
            while (currentCoroutineContext().isActive) {
                emit(Triple(downloads.keys.toSet(), streams.keys.toSet(), downloads.cacheSpace to streams.cacheSpace))
                delay(15000)
            }
        }.distinctUntilChanged()
        return combine(db.offlineLocalIds().distinctUntilChanged(), preferences, folder.entries, caches, refreshes) {
                local, flags, files, keys, _ ->
            val (hidden, explicit, videos) = flags
            val candidates = (local + files.keys + keys.first + keys.second).distinct().filterNot { it in hidden }
            val saved = hashSetOf<String>()
            val cached = hashSetOf<String>()
            val lists = hashSetOf<String>()
            val playable = mutableListOf<Song>()
            for (batch in candidates.chunked(400)) {
                val valid = db.getSongsByIds(batch).filter { song ->
                    currentCoroutineContext().ensureActive()
                    if ((explicit && song.song.explicit) || (videos && song.song.isVideo)) return@filter false
                    runCatching {
                        when {
                            song.song.isLocal -> readable(song.id)
                            (song.id in files && files[song.id]?.let { file ->
                                context.contentResolver.openFileDescriptor(Uri.parse(file.document), "r")?.use {
                                    it.statSize == file.length && file.length > 0
                                }
                            } == true) ||
                                (song.id in keys.first && downloads.complete(song)) -> saved.add(song.id)
                            song.id in keys.second && streams.complete(song) -> cached.add(song.id)
                            else -> false
                        }
                    }.getOrDefault(false)
                }
                playable.addAll(valid)
                if (valid.isNotEmpty()) lists.addAll(db.offlinePlaylistIds(valid.map { it.id }))
            }
            OfflineMusic(playable.sortedByDescending { it.song.totalPlayTime }, saved, cached, lists, true)
        }.distinctUntilChanged()
    }

    val state: StateFlow<OfflineMusic?> = context.homeOnlineFlow().flatMapLatest { online ->
        if (online) flowOf<OfflineMusic?>(null) else scan().onStart { emit(OfflineMusic()) }
            .retryWhen { _, attempt -> delay(3000); attempt < 2 }
            .catch { emit(OfflineMusic(ready = true)) }
    }.stateIn(scope, SharingStarted.WhileSubscribed(5000),
        if (context.hasUsableConnection()) null else OfflineMusic())

    suspend fun available(): OfflineMusic? = withTimeoutOrNull(8000) {
        state.first { it == null && context.hasUsableConnection() || it?.ready == true }
    }
}
