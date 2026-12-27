

package com.shiny.music.viewmodels

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.datasource.cache.SimpleCache
import com.shiny.music.constants.HideExplicitKey
import com.shiny.music.constants.HideVideoSongsKey
import com.shiny.music.db.MusicDatabase
import com.shiny.music.db.entities.Song
import com.shiny.music.di.DownloadCache
import com.shiny.music.di.PlayerCache
import com.shiny.music.extensions.filterExplicit
import com.shiny.music.extensions.filterVideoSongs
import com.shiny.music.utils.dataStore
import com.shiny.music.utils.get
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import java.time.LocalDateTime
import javax.inject.Inject

@HiltViewModel
class CachePlaylistViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: MusicDatabase,
    @PlayerCache private val playerCache: SimpleCache,
    @DownloadCache private val downloadCache: SimpleCache,
    private val downloadFolderStore: com.shiny.music.downloads.DownloadFolderStore,
) : ViewModel() {

    val cachedSongs: StateFlow<List<Song>> = flow {
        var seen: Any? = null
        while (currentCoroutineContext().isActive) {
            val hideExplicit = context.dataStore.get(HideExplicitKey, false)
            val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)
            val downloaded = downloadCache.keys.toSet() + downloadFolderStore.entries.value.keys
            val ids = playerCache.keys.toSet() - downloaded
            val now = listOf(ids, playerCache.cacheSpace, hideExplicit, hideVideoSongs)
            if (now != seen) {
                seen = now
                emit(load(ids, hideExplicit, hideVideoSongs))
            }
            delay(2_000)
        }
    }.flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private suspend fun load(ids: Set<String>, hideExplicit: Boolean, hideVideoSongs: Boolean): List<Song> {
        if (ids.isEmpty()) return emptyList()
        val complete = database.getSongsByIds(ids.toList()).filter {
            val length = it.format?.contentLength
            length != null && playerCache.isCached(it.song.id, 0, length)
        }
        val now = LocalDateTime.now()
        val undated = complete.filter { it.song.dateDownload == null }
        if (undated.isNotEmpty()) {
            database.query { undated.forEach { update(it.song.copy(dateDownload = now)) } }
        }
        return complete
            .sortedByDescending { it.song.dateDownload ?: now }
            .filterExplicit(hideExplicit)
            .filterVideoSongs(hideVideoSongs)
    }

    fun removeSongFromCache(songId: String) {
        playerCache.removeResource(songId)
    }
}
