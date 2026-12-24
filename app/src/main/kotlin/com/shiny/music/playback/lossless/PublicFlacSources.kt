package com.shiny.music.playback.lossless

import com.shiny.music.models.MediaMetadata
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.IOException

private fun String.searchTerms() = replace(Regex("[^\\p{L}\\p{M}\\p{N}]+"), " ").trim().take(150)

internal fun archiveHost(host: String) =
    host == "archive.org" || Regex("""(?:ia|dn)\d+(?:\.[a-z0-9-]+)?\.archive\.org""").matches(host)

internal class ArchiveSource(private val proxy: SourceProxySpec? = null) : FlacProvider {
    override val name = "Internet Archive"
    override suspend fun lookup(song: MediaMetadata, allowed: () -> Boolean): PreparedFlac? {
        val target = Recording.of(song)
        val query = """mediatype:audio AND format:"Flac" AND (${target.artists.take(5).joinToString(" OR ") { "creator:\"${it.searchTerms()}\"" }}) AND title:"${target.title.searchTerms()}""""
        val url = "https://archive.org/advancedsearch.php".toHttpUrl().newBuilder()
            .addQueryParameter("q", query).addQueryParameter("fl[]", "identifier")
            .addQueryParameter("rows", "2").addQueryParameter("output", "json").build()
        val docs = FlacHttp.json(url, proxy = proxy).jsonObject["response"]?.jsonObject?.get("docs")?.jsonArray
            ?: throw IOException("Archive search unavailable")
        for (doc in docs) {
            val id = doc.jsonObject.string("identifier")
            if (!id.matches(Regex("[a-zA-Z0-9_][a-zA-Z0-9._-]{0,150}"))) continue
            if (!allowed()) return null
            val item = FlacHttp.json("https://archive.org/metadata/$id".toHttpUrl(), proxy = proxy).jsonObject
            val metadata = item["metadata"]?.jsonObject ?: continue
            if (metadata.string("access-restricted-item") == "true") continue
            val creator = metadata["creator"].let { if (it is JsonArray) it.joinToString(";") { v -> v.toString().trim('"') } else it }
                ?.toString()?.trim('"').orEmpty()
            for (entry in item["files"]?.jsonArray.orEmpty()) {
                val file = entry.jsonObject
                val path = file.string("name")
                if (!path.endsWith(".flac", true) || file.string("private") == "true" ||
                    path.split('/').any { it == ".." || it == "." || it.isBlank() }
                ) continue
                val title = file.string("title").ifBlank { path.substringAfterLast('/').dropLast(5) }
                val artist = file.string("artist").ifBlank { creator }
                val seconds = file.string("length").toDoubleOrNull()?.toInt() ?: song.duration
                if (!target.matches(Recording.of(title, artist, seconds, file.string("album"), file.string("isrc")))) continue
                if (!allowed()) return null
                val media = "https://archive.org/download/$id/".toHttpUrl().newBuilder()
                    .addPathSegments(path).build()
                return FlacHttp.prepare(media, song.duration, name, proxy = proxy) { archiveHost(it) }
            }
        }
        return null
    }
}

internal class CommonsSource(private val proxy: SourceProxySpec? = null) : FlacProvider {
    override val name = "Wikimedia Commons"

    override suspend fun lookup(song: MediaMetadata, allowed: () -> Boolean): PreparedFlac? {
        val target = Recording.of(song)
        val search = """intitle:"${target.title.searchTerms()}""""
        val url = "https://commons.wikimedia.org/w/api.php".toHttpUrl().newBuilder()
            .addQueryParameter("action", "query").addQueryParameter("format", "json")
            .addQueryParameter("formatversion", "2").addQueryParameter("generator", "search")
            .addQueryParameter("gsrnamespace", "6").addQueryParameter("gsrlimit", "3")
            .addQueryParameter("prop", "imageinfo").addQueryParameter("iiprop", "url|mime|metadata")
            .addQueryParameter("gsrsearch", search).build()
        val data = FlacHttp.json(url, proxy = proxy).jsonObject
        if ("error" in data) throw IOException("Commons search unavailable")
        if ("query" !in data && "batchcomplete" !in data) throw IOException("Missing search results")
        val pages = data["query"]?.jsonObject?.get("pages")?.jsonArray ?: return null
        for (page in pages) {
            val info = page.jsonObject["imageinfo"]?.jsonArray?.firstOrNull()?.jsonObject ?: continue
            if (info.string("mime") !in setOf("audio/flac", "audio/x-flac")) continue
            val meta = info["metadata"]
            val seconds = meta.field("playtime_seconds")?.toString()?.toDoubleOrNull()?.toInt() ?: continue
            val tags = meta.field("flac").field("comments")
            val recording = Recording.of(tags.tag("title"), tags.tag("artist"), seconds, tags.tag("album"), tags.tag("isrc"))
            if (!target.matches(recording)) continue
            val media = info.string("url").toHttpUrlOrNull() ?: continue
            if (!allowed()) return null
            return FlacHttp.prepare(media, song.duration, name, proxy = proxy) { it == "upload.wikimedia.org" }
        }
        return null
    }

    private fun JsonElement?.field(key: String) = (this as? JsonArray)?.firstOrNull {
        (it as? JsonObject)?.string("name") == key
    }?.jsonObject?.get("value")

    private fun JsonElement?.tag(key: String) =
        (field(key) as? JsonArray)?.firstOrNull()?.jsonObject?.string("value").orEmpty()
}
