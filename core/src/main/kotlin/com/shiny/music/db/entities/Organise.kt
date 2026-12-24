package com.shiny.music.db.entities

import androidx.compose.runtime.Immutable
import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey

const val SMART_PLAYLIST_PREFIX = "SMART_PLAYLIST_"

@Immutable
@Entity(
    tableName = "song_details",
    foreignKeys = [
        ForeignKey(entity = SongEntity::class, parentColumns = ["id"], childColumns = ["songId"], onDelete = ForeignKey.CASCADE),
    ],
)
data class SongDetails(
    @PrimaryKey val songId: String,
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val albumArtist: String? = null,
    val genre: String? = null,
    val year: Int? = null,
    val trackNumber: Int? = null,
    val discNumber: Int? = null,
    val composer: String? = null,
    @ColumnInfo(defaultValue = "0") val edited: Boolean = false,
    val checkedAt: Long? = null,
)

@Entity(
    tableName = "smart_playlist",
    foreignKeys = [
        ForeignKey(entity = PlaylistEntity::class, parentColumns = ["id"], childColumns = ["playlistId"], onDelete = ForeignKey.CASCADE),
    ],
)
data class SmartPlaylistEntity(
    @PrimaryKey val playlistId: String,
    val rules: String,
)

@Immutable
@Entity(tableName = "playlist_folder")
data class PlaylistFolder(
    @PrimaryKey val id: String,
    val name: String,
    val createdAt: Long,
)

@Entity(
    tableName = "playlist_folder_item",
    foreignKeys = [
        ForeignKey(entity = PlaylistEntity::class, parentColumns = ["id"], childColumns = ["playlistId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = PlaylistFolder::class, parentColumns = ["id"], childColumns = ["folderId"], onDelete = ForeignKey.CASCADE),
    ],
)
data class PlaylistFolderItem(
    @PrimaryKey val playlistId: String,
    @ColumnInfo(index = true) val folderId: String,
)

data class SmartPlaylistRow(val playlistId: String, val name: String, val rules: String, val songCount: Int)

data class PlaylistFolderRow(val id: String, val name: String, val playlistCount: Int)

@Immutable
data class LibrarySongRow(
    val id: String,
    val title: String,
    val artist: String?,
    val album: String?,
    val genre: String?,
    val year: Int?,
    val duration: Int,
    val liked: Boolean,
    val downloaded: Boolean,
    val local: Boolean,
    val inLibrary: Boolean,
    val addedAt: Long?,
    val plays: Int,
    val lastPlayedAt: Long?,
    val mimeType: String?,
    val bitrate: Int?,
    val sizeBytes: Long?,
)

data class SongToDescribe(
    val id: String,
    val title: String,
    val artist: String?,
    val album: String?,
    val duration: Int,
    val local: Boolean,
)
