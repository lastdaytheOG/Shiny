package com.shiny.music.db.daos

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import com.shiny.music.db.entities.CountedPlay
import com.shiny.music.db.entities.HistorySource
import com.shiny.music.db.entities.ImportBatch
import com.shiny.music.db.entities.ImportBatchRow
import com.shiny.music.db.entities.ImportTrack
import com.shiny.music.db.entities.ImportTrackRef
import com.shiny.music.db.entities.ImportedAlbumStat
import com.shiny.music.db.entities.ImportedArtistStat
import com.shiny.music.db.entities.ImportedPlay
import com.shiny.music.db.entities.ImportedPlayKey
import com.shiny.music.db.entities.ImportedPlayRef
import com.shiny.music.db.entities.ImportedPlayRow
import com.shiny.music.db.entities.ImportedRecentStat
import com.shiny.music.db.entities.ImportedSongStat
import com.shiny.music.db.entities.ImportedTrackRow
import com.shiny.music.db.entities.PlaylistSongMap
import com.shiny.music.db.entities.TimedTrack
import kotlinx.coroutines.flow.Flow

private const val HEARD = "t.playlistId IS NULL AND t.songId IS NOT NULL AND t.state = 'Matched' AND t.plays > 0"

private const val BATCH_ROW =
    "SELECT b.id AS id, b.source AS source, b.title AS title, b.createdAt AS createdAt, b.history AS history, b.estimated AS estimated, " +
        "COUNT(t.id) AS tracks, IFNULL(SUM(t.state = 'Matched'), 0) AS matched, IFNULL(SUM(t.state = 'Pending'), 0) AS pending, " +
        "IFNULL(SUM(t.state = 'Check'), 0) AS toCheck, IFNULL(SUM(t.state = 'Missing'), 0) AS missing, " +
        "IFNULL(SUM(t.plays), 0) AS plays, IFNULL(SUM(t.listenedMs), 0) AS listenedMs, " +
        "MIN(CASE WHEN t.listenedMs > 0 THEN t.firstAt END) AS firstAt, MAX(CASE WHEN t.listenedMs > 0 THEN t.lastAt END) AS lastAt " +
        "FROM import_batch b LEFT JOIN import_track t ON t.batchId = b.id"

@Dao
interface ImportDao {
    @Upsert
    fun upsert(batch: ImportBatch)

    @Query("SELECT * FROM import_batch WHERE id = :id")
    fun batch(id: String): ImportBatch?

    @Query("$BATCH_ROW GROUP BY b.id HAVING COUNT(t.id) > 0 ORDER BY b.createdAt DESC")
    fun batches(): Flow<List<ImportBatchRow>>

    @Query("$BATCH_ROW WHERE b.id = :id GROUP BY b.id")
    fun batchRow(id: String): Flow<ImportBatchRow?>

    @Query("UPDATE import_batch SET revision = revision + 1 WHERE id IN (:ids)")
    fun touch(ids: List<String>)

    @Query("DELETE FROM import_batch WHERE id = :id")
    fun deleteBatch(id: String)

    @Query("DELETE FROM import_batch WHERE history = 1")
    fun deleteHistories()

    @Insert
    fun insertTracks(tracks: List<ImportTrack>): List<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertPlays(plays: List<ImportedPlay>)

    @Query("SELECT id, trackKey FROM import_track WHERE batchId = :batchId AND playlistId IS NULL")
    fun historyTracks(batchId: String): List<ImportTrackRef>

    @Query("DELETE FROM import_track WHERE playlistId = :playlistId")
    fun deletePlaylistTracks(playlistId: String)

    @Query("SELECT * FROM import_track WHERE playlistId = :playlistId ORDER BY position")
    fun playlistTracks(playlistId: String): List<ImportTrack>

    @Query("DELETE FROM import_batch WHERE id NOT IN (SELECT batchId FROM import_track)")
    fun deleteEmptyBatches()

    @Query("SELECT * FROM import_track WHERE id = :id")
    fun track(id: Long): ImportTrack?

    @Query("SELECT * FROM import_track WHERE state = 'Pending' ORDER BY playlistId IS NULL, attempts, weight DESC, id LIMIT :limit")
    fun pending(limit: Int): List<ImportTrack>

    @Query("SELECT COUNT(*) FROM import_track WHERE state = 'Pending'")
    fun pendingCount(): Int

    @Query("SELECT COUNT(*) FROM import_track WHERE state = 'Pending'")
    fun pendingFlow(): Flow<Int>

    @Query("SELECT * FROM import_track WHERE batchId = :batchId AND state = :state ORDER BY plays DESC, playlistId, position LIMIT :limit")
    fun tracks(batchId: String, state: String, limit: Int): Flow<List<ImportTrack>>

    @Query("SELECT * FROM import_track WHERE batchId = :batchId AND state = :state ORDER BY plays DESC, playlistId, position")
    fun tracksNow(batchId: String, state: String): List<ImportTrack>

    @Query("UPDATE import_track SET state = :state, songId = :songId, options = :options, attempts = attempts + 1 WHERE id = :id")
    fun resolve(id: Long, state: String, songId: String?, options: String?)

    @Query("UPDATE import_track SET attempts = attempts + 1 WHERE id = :id")
    fun failed(id: Long)

    @Query("UPDATE import_track SET state = :to, attempts = 0 WHERE batchId = :batchId AND state = :from")
    fun restate(batchId: String, from: String, to: String)

    @Query("UPDATE import_track SET state = :state WHERE id = :id")
    fun setState(id: Long, state: String)

    @Query(
        "UPDATE import_track SET title = :title, artist = :artist, seconds = CASE WHEN :seconds > 0 THEN :seconds ELSE seconds END WHERE id = :id",
    )
    fun describe(id: Long, title: String, artist: String, seconds: Int)

    @Query("UPDATE imported_play SET playTime = :limitMs * plays WHERE trackId = :trackId AND playTime > :limitMs * plays")
    fun capPlays(trackId: Long, limitMs: Long)

    @Query(
        "UPDATE import_track SET " +
            "plays = (SELECT IFNULL(SUM(p.plays), 0) FROM imported_play p WHERE p.trackId = import_track.id), " +
            "listenedMs = (SELECT IFNULL(SUM(p.playTime), 0) FROM imported_play p WHERE p.trackId = import_track.id), " +
            "firstAt = (SELECT IFNULL(MIN(p.at), 0) FROM imported_play p WHERE p.trackId = import_track.id), " +
            "lastAt = (SELECT IFNULL(MAX(p.at), 0) FROM imported_play p WHERE p.trackId = import_track.id) " +
            "WHERE batchId = :batchId AND playlistId IS NULL",
    )
    fun recount(batchId: String)

    @Query("UPDATE import_track SET listenedMs = (SELECT IFNULL(SUM(p.playTime), 0) FROM imported_play p WHERE p.trackId = import_track.id) WHERE id = :id")
    fun recountTrack(id: Long)

    @Query("DELETE FROM import_track WHERE batchId = :batchId AND playlistId IS NULL AND listenedMs = 0")
    fun deleteUnplayed(batchId: String)

    @Query("SELECT p.trackId AS trackId, p.at AS at, p.playTime AS playTime, p.plays AS plays, p.timing AS timing FROM imported_play p JOIN import_track t ON t.id = p.trackId WHERE t.batchId = :batchId")
    fun plays(batchId: String): List<ImportedPlayRow>

    @Query("UPDATE import_track SET weight = :weight WHERE id = :id")
    fun setWeight(id: Long, weight: Double)

    @Query("UPDATE import_track SET state = 'Pending' WHERE id IN (SELECT id FROM import_track WHERE batchId = :batchId AND playlistId IS NULL AND state = 'Idle' AND (plays >= 2 OR weight >= 0.5) ORDER BY weight DESC LIMIT :limit)")
    fun queueHistory(batchId: String, limit: Int)

    @Query("SELECT p.trackId AS trackId, p.playKey AS playKey, p.at AS at, p.timing AS timing, COALESCE(t.songId, t.videoId) AS songId FROM imported_play p JOIN import_track t ON t.id = p.trackId WHERE t.batchId = :batchId AND COALESCE(t.songId, t.videoId) IS NOT NULL")
    fun playRefs(batchId: String): List<ImportedPlayRef>

    @Query("SELECT songId, timestamp AS at FROM event WHERE timestamp BETWEEN :from AND :to")
    fun countedPlays(from: Long, to: Long): List<CountedPlay>

    @Query("SELECT p.trackId AS trackId, p.playKey AS playKey, p.playTime AS playTime, p.plays AS plays FROM imported_play p JOIN import_track t ON t.id = p.trackId WHERE t.batchId = :batchId")
    fun playKeys(batchId: String): List<ImportedPlayKey>

    @Query("SELECT id, seconds FROM import_track WHERE batchId = :batchId AND playlistId IS NULL AND seconds > 0")
    fun timedTracks(batchId: String): List<TimedTrack>

    @Query("UPDATE import_track SET songId = :newId WHERE songId = :oldId")
    fun remapSong(oldId: String, newId: String)

    @Query("UPDATE playlist_song_map SET songId = :newId WHERE id = :mapId")
    fun setMapSong(mapId: Int, newId: String)

    @Query("DELETE FROM playlist_song_map WHERE playlistId = :playlistId")
    fun clearMaps(playlistId: String)

    @Query("DELETE FROM imported_play WHERE trackId = :trackId AND playKey = :playKey")
    fun deletePlay(trackId: Long, playKey: Long)

    @Query("SELECT id, source FROM import_batch WHERE history = 1")
    fun historySources(): List<HistorySource>

    @Query("SELECT * FROM playlist_song_map WHERE playlistId = :playlistId ORDER BY position, id")
    fun playlistMaps(playlistId: String): List<PlaylistSongMap>

    @Insert
    fun insertMaps(maps: List<PlaylistSongMap>)

    @Query("UPDATE playlist_song_map SET position = :position WHERE id = :id")
    fun setMapPosition(id: Int, position: Int)

    @Query("SELECT IFNULL(SUM(revision), 0) || ':' || COUNT(*) FROM import_batch WHERE history = 1")
    fun historyVersion(): Flow<String>

    @Query("SELECT EXISTS(SELECT 1 FROM import_batch WHERE history = 1)")
    suspend fun hasHistory(): Boolean

    @Query("SELECT * FROM import_batch WHERE history = 1 ORDER BY createdAt")
    fun histories(): Flow<List<ImportBatch>>

    @Query("SELECT t.id AS id, CASE WHEN t.state = 'Matched' THEN t.songId END AS songId, t.title AS title, t.artist AS artist FROM import_track t WHERE t.playlistId IS NULL AND t.listenedMs > 0")
    suspend fun heardTracks(): List<ImportedTrackRow>

    @Query("SELECT trackId, at, playTime, plays, timing FROM imported_play ORDER BY at")
    suspend fun allPlays(): List<ImportedPlayRow>

    @Query(
        "SELECT t.songId AS songId, SUM(t.weight) AS plays, SUM(t.listenedMs) AS playTime, MIN(t.firstAt) AS firstPlayed, MAX(t.lastAt) AS lastPlayed " +
            "FROM import_track t JOIN song s ON s.id = t.songId WHERE $HEARD GROUP BY t.songId",
    )
    suspend fun songStats(): List<ImportedSongStat>

    @Query(
        "SELECT t.songId AS songId, SUM(CASE WHEN p.at > :weekFrom THEN p.plays ELSE 0 END) AS weekPlays, " +
            "SUM(CASE WHEN p.at > :weekFrom THEN p.playTime ELSE 0 END) AS weekPlayTime, SUM(p.plays) AS monthPlays " +
            "FROM imported_play p JOIN import_track t ON t.id = p.trackId WHERE p.at > :monthFrom AND p.timing < 2 AND $HEARD GROUP BY t.songId",
    )
    suspend fun recentStats(weekFrom: Long, monthFrom: Long): List<ImportedRecentStat>

    @Query(
        "SELECT m.artistId AS artistId, SUM(t.weight) AS plays, 0 AS weekPlays, 0 AS monthPlays, MAX(t.lastAt) AS lastPlayed, COUNT(DISTINCT t.songId) AS songs " +
            "FROM import_track t JOIN song_artist_map m ON m.songId = t.songId WHERE $HEARD GROUP BY m.artistId ORDER BY plays DESC LIMIT :limit",
    )
    suspend fun artistStats(limit: Int): List<ImportedArtistStat>

    @Query(
        "SELECT m.artistId AS artistId, 0.0 AS plays, SUM(CASE WHEN p.at > :weekFrom THEN p.plays ELSE 0 END) AS weekPlays, SUM(p.plays) AS monthPlays, " +
            "MAX(p.at) AS lastPlayed, 0 AS songs FROM imported_play p JOIN import_track t ON t.id = p.trackId " +
            "JOIN song_artist_map m ON m.songId = t.songId WHERE p.at > :monthFrom AND p.timing < 2 AND $HEARD GROUP BY m.artistId",
    )
    suspend fun recentArtistStats(weekFrom: Long, monthFrom: Long): List<ImportedArtistStat>

    @Query(
        "SELECT s.albumId AS albumId, COUNT(DISTINCT t.songId) AS songsPlayed, SUM(t.weight) AS plays, MAX(t.lastAt) AS lastPlayed " +
            "FROM import_track t JOIN song s ON s.id = t.songId WHERE s.albumId IS NOT NULL AND $HEARD GROUP BY s.albumId ORDER BY plays DESC LIMIT :limit",
    )
    suspend fun albumStats(limit: Int): List<ImportedAlbumStat>
}
