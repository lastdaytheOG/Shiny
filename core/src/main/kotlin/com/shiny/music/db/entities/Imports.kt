package com.shiny.music.db.entities

import androidx.compose.runtime.Immutable
import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class ImportState { Pending, Matched, Check, Missing, Idle, Dismissed }

@Immutable
@Entity(tableName = "import_batch")
data class ImportBatch(
    @PrimaryKey val id: String,
    val source: String,
    val title: String,
    val createdAt: Long,
    @ColumnInfo(defaultValue = "0") val history: Boolean = false,
    @ColumnInfo(defaultValue = "0") val estimated: Boolean = false,
    @ColumnInfo(defaultValue = "0") val revision: Long = 0,
)

@Immutable
@Entity(
    tableName = "import_track",
    foreignKeys = [
        ForeignKey(entity = ImportBatch::class, parentColumns = ["id"], childColumns = ["batchId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = PlaylistEntity::class, parentColumns = ["id"], childColumns = ["playlistId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("batchId", "state"), Index("playlistId"), Index("songId"), Index("state")],
)
data class ImportTrack(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val batchId: String,
    val playlistId: String? = null,
    val trackKey: String,
    val position: Int = 0,
    val title: String,
    val artist: String,
    val album: String? = null,
    val seconds: Int = 0,
    @ColumnInfo(defaultValue = "0") val explicit: Boolean = false,
    val videoId: String? = null,
    val state: String,
    val songId: String? = null,
    val options: String? = null,
    @ColumnInfo(defaultValue = "0") val attempts: Int = 0,
    @ColumnInfo(defaultValue = "0") val plays: Int = 0,
    @ColumnInfo(defaultValue = "0") val listenedMs: Long = 0,
    @ColumnInfo(defaultValue = "0") val weight: Double = 0.0,
    @ColumnInfo(defaultValue = "0") val firstAt: Long = 0,
    @ColumnInfo(defaultValue = "0") val lastAt: Long = 0,
)

@Entity(
    tableName = "imported_play",
    primaryKeys = ["trackId", "playKey"],
    foreignKeys = [
        ForeignKey(entity = ImportTrack::class, parentColumns = ["id"], childColumns = ["trackId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("at")],
)
data class ImportedPlay(
    val trackId: Long,
    val playKey: Long,
    val at: Long,
    val playTime: Long,
    val plays: Int,
    val timing: Int,
)

object PlayTiming {
    const val EXACT = 0
    const val DAY = 1
    const val MONTH = 2
}

@Immutable
data class ImportBatchRow(
    val id: String,
    val source: String,
    val title: String,
    val createdAt: Long,
    val history: Boolean,
    val estimated: Boolean,
    val tracks: Int,
    val matched: Int,
    val pending: Int,
    val toCheck: Int,
    val missing: Int,
    val plays: Int,
    val listenedMs: Long,
    val firstAt: Long?,
    val lastAt: Long?,
)

data class ImportTrackRef(val id: Long, val trackKey: String)

data class ImportedTrackRow(
    val id: Long,
    val songId: String?,
    val title: String,
    val artist: String,
)

data class ImportedPlayRow(val trackId: Long, val at: Long, val playTime: Long, val plays: Int, val timing: Int)

data class ImportedPlayRef(val trackId: Long, val playKey: Long, val at: Long, val timing: Int, val songId: String)

data class CountedPlay(val songId: String, val at: Long)

data class HistorySource(val id: String, val source: String)

data class ImportedPlayKey(val trackId: Long, val playKey: Long, val playTime: Long, val plays: Int)

data class TimedTrack(val id: Long, val seconds: Int)

data class ImportedArtistStat(val artistId: String, val plays: Double, val weekPlays: Int, val monthPlays: Int, val lastPlayed: Long, val songs: Int)

data class ImportedAlbumStat(val albumId: String, val songsPlayed: Int, val plays: Double, val lastPlayed: Long)

data class ImportedSongStat(
    val songId: String,
    val plays: Double,
    val playTime: Long,
    val firstPlayed: Long,
    val lastPlayed: Long,
)

data class ImportedRecentStat(
    val songId: String,
    val weekPlays: Int,
    val weekPlayTime: Long,
    val monthPlays: Int,
)
