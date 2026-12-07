package com.shiny.music.spotifyimport

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import timber.log.Timber
import java.io.File
import java.util.concurrent.ConcurrentHashMap

@Serializable
data class SpotifyTrackMeta(
    val title: String,
    val artist: String,
    val durationMs: Int = 0,
)

internal class SpotifyMatchCache(context: Context) {
    private companion object {
        const val FILE = "spotify_matches.json"
        const val META_FILE = "spotify_track_meta.json"
        const val MAX_ENTRIES = 8_000
    }

    private val file = File(context.filesDir, FILE)
    private val metaFile = File(context.filesDir, META_FILE)
    private val serializer = MapSerializer(String.serializer(), String.serializer())
    private val metaSerializer = MapSerializer(String.serializer(), SpotifyTrackMeta.serializer())
    private val json = Json { ignoreUnknownKeys = true }
    private val entries: ConcurrentHashMap<String, String> by lazy {
        val stored = runCatching { json.decodeFromString(serializer, file.readText()) }
            .onFailure { if (file.exists()) Timber.tag("SpotifyMatchCache").w(it, "unreadable, starting empty") }
            .getOrNull()
            .orEmpty()
        ConcurrentHashMap(stored)
    }
    private val metaEntries: ConcurrentHashMap<String, SpotifyTrackMeta> by lazy {
        val stored = runCatching { json.decodeFromString(metaSerializer, metaFile.readText()) }
            .getOrNull()
            .orEmpty()
        ConcurrentHashMap(stored)
    }

    @Volatile
    private var dirty = false

    @Volatile
    private var metaDirty = false

    fun get(spotifyTrackId: String): String? =
        spotifyTrackId.takeIf { it.isNotBlank() }?.let { entries[it] }

    fun put(spotifyTrackId: String, videoId: String) {
        if (spotifyTrackId.isBlank()) return
        if (entries.put(spotifyTrackId, videoId) != videoId) dirty = true
    }

    fun putMeta(spotifyTrackId: String, title: String, artist: String, durationMs: Int) {
        if (spotifyTrackId.isBlank() || title.isBlank()) return
        val meta = SpotifyTrackMeta(title = title, artist = artist, durationMs = durationMs)
        if (metaEntries.put(spotifyTrackId, meta) != meta) metaDirty = true
    }

    fun findOriginForVideo(videoId: String): SpotifyTrackMeta? {
        if (videoId.isBlank()) return null
        val spotifyId = entries.entries.firstOrNull { it.value == videoId }?.key ?: return null
        return metaEntries[spotifyId]
    }

    fun remapVideoId(oldVideoId: String, newVideoId: String) {
        if (oldVideoId.isBlank() || newVideoId.isBlank() || oldVideoId == newVideoId) return
        var changed = false
        entries.forEach { (spotifyId, videoId) ->
            if (videoId == oldVideoId) {
                entries[spotifyId] = newVideoId
                changed = true
            }
        }
        if (changed) {
            dirty = true
            save()
        }
    }

    @Synchronized
    fun save() {
        if (dirty) {
            dirty = false
            val snapshot = entries.entries.take(MAX_ENTRIES).associate { it.key to it.value }
            runCatching {
                val tmp = File(file.parentFile, "$FILE.tmp")
                tmp.writeText(json.encodeToString(serializer, snapshot))
                tmp.renameTo(file) || run { file.delete(); tmp.renameTo(file) }
            }.onFailure { Timber.tag("SpotifyMatchCache").w(it, "save failed") }
        }
        if (metaDirty) {
            metaDirty = false
            val snapshot = metaEntries.entries.take(MAX_ENTRIES).associate { it.key to it.value }
            runCatching {
                val tmp = File(metaFile.parentFile, "$META_FILE.tmp")
                tmp.writeText(json.encodeToString(metaSerializer, snapshot))
                tmp.renameTo(metaFile) || run { metaFile.delete(); tmp.renameTo(metaFile) }
            }.onFailure { Timber.tag("SpotifyMatchCache").w(it, "meta save failed") }
        }
    }
}
