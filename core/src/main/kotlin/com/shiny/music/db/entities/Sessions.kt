package com.shiny.music.db.entities

import androidx.compose.runtime.Immutable
import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey

@Immutable
@Entity(tableName = "listening_session")
data class ListeningSession(
    @PrimaryKey val id: String,
    val name: String? = null,
    val title: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val lastAccessedAt: Long,
    val currentEntryId: Long? = null,
    @ColumnInfo(defaultValue = "0") val positionMs: Long = 0,
    @ColumnInfo(defaultValue = "0") val shuffleEnabled: Boolean = false,
    @ColumnInfo(defaultValue = "0") val repeatMode: Int = 0,
    @ColumnInfo(defaultValue = "0") val preShuffled: Boolean = false,
    @ColumnInfo(defaultValue = "0") val sourceSize: Int = 0,
    val sourceKind: String? = null,
    val sourceId: String? = null,
    val sourcePage: String? = null,
    @ColumnInfo(defaultValue = "0") val pinned: Boolean = false,
    @ColumnInfo(defaultValue = "0") val active: Boolean = false,
    @ColumnInfo(defaultValue = "0") val spare: Boolean = false,
) {
    val kept: Boolean get() = pinned || name != null
}

@Immutable
@Entity(tableName = "listening_session_song")
data class ListeningSessionSong(
    @PrimaryKey val mediaId: String,
    val title: String,
    val artists: String,
    val duration: Int,
    val thumbnailUrl: String? = null,
    val albumId: String? = null,
    val albumTitle: String? = null,
    val setVideoId: String? = null,
    val musicVideoType: String? = null,
    @ColumnInfo(defaultValue = "0") val explicit: Boolean = false,
    val isrc: String? = null,
) {
    fun filledFrom(known: ListeningSessionSong) = copy(
        duration = if (duration > 0) duration else known.duration,
        thumbnailUrl = thumbnailUrl ?: known.thumbnailUrl,
    )
}

@Immutable
@Entity(
    tableName = "listening_session_entry",
    primaryKeys = ["sessionId", "entryId"],
    foreignKeys = [
        ForeignKey(entity = ListeningSession::class, parentColumns = ["id"], childColumns = ["sessionId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = ListeningSessionSong::class, parentColumns = ["mediaId"], childColumns = ["mediaId"]),
    ],
)
data class ListeningSessionEntry(
    val sessionId: String,
    val entryId: Long,
    @ColumnInfo(index = true) val mediaId: String,
    val queuePosition: Int,
    val playPosition: Int? = null,
    @ColumnInfo(defaultValue = "0") val autoplay: Boolean = false,
)

@Immutable
data class ListeningSessionRow(
    @Embedded val session: ListeningSession,
    val songs: Int,
    val queuePosition: Int?,
    val playPosition: Int?,
    val songTitle: String?,
    val songArtists: String?,
    val songDuration: Int?,
    val artwork: String?,
)

data class ListeningSessionMedia(val sessionId: String, val mediaId: String)

@Immutable
data class ListeningSessionQueueRow(
    val entryId: Long,
    @Embedded val song: ListeningSessionSong,
)
