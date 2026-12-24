package com.shiny.music.organise

import android.content.Context
import androidx.datastore.preferences.core.edit
import com.shiny.music.constants.IgnoredDuplicatesKey
import com.shiny.music.db.MusicDatabase
import com.shiny.music.db.entities.LibrarySongRow
import com.shiny.music.localmedia.LocalSongScanner
import com.shiny.music.localmedia.currentLocalScanConfig
import com.shiny.music.utils.dataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import javax.inject.Inject

class DuplicateCleaner @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: MusicDatabase,
    private val smartPlaylists: SmartPlaylists,
    private val scanner: LocalSongScanner,
) {
    suspend fun find(): List<DuplicateGroup> = withContext(Dispatchers.Default) {
        Duplicates.find(smartPlaylists.songs(), context.dataStore.data.first()[IgnoredDuplicatesKey].orEmpty())
    }

    suspend fun ignore(group: DuplicateGroup) {
        context.dataStore.edit { it[IgnoredDuplicatesKey] = it[IgnoredDuplicatesKey].orEmpty() + group.key }
    }

    suspend fun removeFromLibrary(song: LibrarySongRow, keep: LibrarySongRow) = withContext(Dispatchers.IO) {
        handOver(song, keep)
        val current = database.getSongByIdBlocking(song.id)?.song ?: return@withContext
        database.withTransaction {
            if (current.inLibrary != null) update(current.toggleLibrary()) else if (current.liked) update(current.toggleLike())
        }
    }

    suspend fun fileDeleted(song: LibrarySongRow, keep: LibrarySongRow) = withContext(Dispatchers.IO) {
        handOver(song, keep)
        SongCovers.remove(context, song.id)
        database.withTransaction { deleteSongsByIds(listOf(song.id)) }
        scanner.scanDevice(currentLocalScanConfig(), automatic = true)
        Unit
    }

    private suspend fun handOver(from: LibrarySongRow, to: LibrarySongRow) {
        database.withTransaction {
            organiseDao.replaceInOwnPlaylists(from.id, to.id)
            moveEvents(from.id, to.id)
            movePlayCounts(from.id, to.id)
            addTotalPlayTimeFrom(from.id, to.id)
            intelligenceDao.moveOutcomes(from.id, to.id)
            intelligenceDao.moveImpressions(from.id, to.id)
            getSongByIdBlocking(from.id)?.song?.let { update(it.copy(totalPlayTime = 0)) }
            val kept = getSongByIdBlocking(to.id)?.song
            if (from.liked && kept != null && !kept.liked) update(kept.localToggleLike())
        }
    }
}
