package com.shiny.music.playback.lossless

import com.shiny.music.models.MediaMetadata
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.*
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.UUID

private fun JsonElement?.names(): String = (this as? JsonArray)?.mapNotNull {
    (it as? JsonPrimitive)?.contentOrNull ?: (it as? JsonObject)?.string("name")
}?.joinToString(";").orEmpty()

internal fun JsonObject.recording(seconds: Int): Recording {
    val artists = listOf(string("artist"), this["artists"].names(), this["Artists"].names())
        .filter { it.isNotBlank() }.joinToString(";")
    val code = string("isrc").ifBlank { (this["ProviderIds"] as? JsonObject)?.string("ISRC").orEmpty() }
    return Recording.of(string("title").ifBlank { string("Name") }, artists, seconds,
        string("album").ifBlank { string("Album") }, code)
}

internal class ServerSource(private val config: ProviderSettings, directory: File? = null) : FlacProvider {
    override val name = config.name
    private val verified = VerifiedRecordings(directory)
    private val root = config.endpoint.trimEnd('/').toHttpUrl()
    private val headers = when (config.type) {
        SourceType.Jellyfin -> mapOf("X-Emby-Token" to config.secret)
        SourceType.Api -> if (config.secret.isEmpty()) emptyMap() else mapOf("Authorization" to "Bearer ${config.secret}")
        else -> emptyMap()
    }

    private fun subsonic(method: String): HttpUrl.Builder {
        val salt = UUID.randomUUID().toString().replace("-", "")
        val token = MessageDigest.getInstance("MD5").digest((config.secret + salt).toByteArray())
            .joinToString("") { "%02x".format(it) }
        return root.newBuilder().addPathSegments("rest/$method.view")
            .addQueryParameter("u", config.user).addQueryParameter("t", token).addQueryParameter("s", salt)
            .addQueryParameter("v", "1.16.1").addQueryParameter("c", "Shiny").addQueryParameter("f", "json")
    }

    private fun phrases(song: MediaMetadata): List<String> {
        val title = Recording.clean(song.title)
        val roman = Recording.romanized(song.title)
        return when (config.type) {
            SourceType.Subsonic -> (listOf(title) + searchPhrases(song)).distinct().take(4)
            SourceType.Jellyfin -> listOfNotNull(title, title.withoutBrackets(), roman).distinct()
            else -> listOfNotNull(title, roman)
        }
    }

    internal fun query(song: MediaMetadata, title: String = Recording.clean(song.title)): HttpUrl {
        return when (config.type) {
            SourceType.Subsonic -> subsonic("search3").addQueryParameter("query", title)
                .addQueryParameter("artistCount", "0").addQueryParameter("albumCount", "0")
                .addQueryParameter("songCount", "40")
            SourceType.Jellyfin -> root.newBuilder().addPathSegment("Items")
                .addQueryParameter("SearchTerm", title).addQueryParameter("IncludeItemTypes", "Audio")
                .addQueryParameter("Recursive", "true").addQueryParameter("Limit", "40")
                .addQueryParameter("Fields", "ProviderIds")
            else -> root.newBuilder().addQueryParameter("title", title)
                .addQueryParameter("duration", song.duration.toString()).apply {
                    for (artist in song.artists) addQueryParameter("artist", artist.name)
                    song.album?.let { addQueryParameter("album", it.title) }
                    Recording.of(song).isrc?.let { addQueryParameter("isrc", it) }
                }
        }.build()
    }

    internal fun media(id: String): HttpUrl {
        if (id.isBlank() || id == "." || id == "..") throw InvalidFlac()
        val url = when (config.type) {
            SourceType.Subsonic -> subsonic("stream").addQueryParameter("id", id)
                .addQueryParameter("format", "raw").build()
            SourceType.Jellyfin -> root.newBuilder().addPathSegment("Audio").addPathSegment(id)
                .addPathSegment("stream").addQueryParameter("static", "true").build()
            else -> root.resolve(id) ?: throw InvalidFlac()
        }
        if (!root.accepts(url)) throw InvalidFlac()
        return url
    }

    internal fun candidates(result: JsonObject, target: Recording): List<String> {
        val rows = when (config.type) {
            SourceType.Subsonic -> {
                val response = result["subsonic-response"]?.jsonObject ?: throw IOException()
                if (response.string("status") != "ok") throw IOException()
                val found = response["searchResult3"]?.jsonObject ?: throw IOException()
                found["song"]?.jsonArray ?: return emptyList()
            }
            SourceType.Jellyfin -> result["Items"]?.jsonArray
            else -> result["tracks"]?.jsonArray
        } ?: throw IOException("Missing tracks")
        return rows.take(40).mapNotNull { item ->
            val row = item as? JsonObject ?: return@mapNotNull null
            val id = when (config.type) {
                SourceType.Subsonic -> row.string("id")
                SourceType.Jellyfin -> row.string("Id")
                else -> row.string("url")
            }
            val format = row.string("suffix").ifBlank { row.string("Container") }.ifBlank { row.string("format") }
            if (format.isNotEmpty() && !format.endsWith("flac", true)) return@mapNotNull null
            val seconds = row.string("duration").toDoubleOrNull()?.toInt()
                ?: row.string("RunTimeTicks").toLongOrNull()?.div(10_000_000L)?.toInt()
                ?: return@mapNotNull null
            if (id.isBlank()) return@mapNotNull null
            val score = target.score(row.recording(seconds)) ?: return@mapNotNull null
            id to score
        }.sortedBy { it.second }.map { it.first }.distinct()
    }

    override fun remembers(target: Recording): Boolean = config.type != SourceType.Api && verified.read(target) != null

    override suspend fun lookup(song: MediaMetadata, allowed: () -> Boolean): PreparedFlac? {
        val target = Recording.of(song)
        val proxy = config.proxySpec()
        suspend fun open(id: String) = FlacHttp.prepare(media(id), song.duration, name, headers, root, proxy) { it == root.host }
        if (config.type != SourceType.Api && allowed()) verified.read(target)?.let { id ->
            try {
                return open(id)
            } catch (e: CancellationException) {
                throw e
            } catch (_: IOException) {
                verified.write(target, null)
            }
        }
        var rows = emptyList<String>()
        for (phrase in phrases(song)) {
            if (!allowed()) return null
            rows = candidates(FlacHttp.json(query(song, phrase), headers = headers, origin = root, proxy = proxy).jsonObject, target)
            if (rows.isNotEmpty()) break
        }
        if (rows.isEmpty() || !allowed()) return null
        val (id, audio) = firstWorking(rows.take(3), 1_200) { open(it) }
        if (config.type != SourceType.Api) verified.write(target, id)
        return audio
    }
}
