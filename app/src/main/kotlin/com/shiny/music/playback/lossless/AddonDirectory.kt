package com.shiny.music.playback.lossless

import androidx.annotation.StringRes
import com.shiny.music.R
import com.shiny.music.models.MediaMetadata
import kotlinx.serialization.json.*
import okhttp3.HttpUrl.Companion.toHttpUrl
import java.io.IOException

internal enum class DirectoryAlbum(
    val type: SourceType, @StringRes val description: Int, val filter: String,
    val artist: String, val album: String, val title: String, val seconds: Int, val item: String,
) {
    Albums(SourceType.OpenAlbums, R.string.lossless_directory_albums,
        "licenseurl:* AND NOT collection:netlabels", "Nine Inch Nails", "The Slip", "999,999", 85, "nine_inch_nails_the_slip"),
    Labels(SourceType.Netlabels, R.string.lossless_directory_labels,
        "collection:netlabels", "Boogie Belgique", "Nightwalker (Vol. 1)", "Forever and Ever", 350, "DWK217");

    fun sample() = MediaMetadata("sample", title, listOf(MediaMetadata.Artist(null, artist)), seconds,
        album = MediaMetadata.Album("sample-album", album))
}

internal val ProviderSettings.directoryAlbum get() = DirectoryAlbum.entries.firstOrNull { it.type == type }

internal class AlbumSource(
    private val collection: DirectoryAlbum,
    private val proxy: SourceProxySpec? = null,
) : FlacProvider {
    override val name = collection.type.label
    private val base = "https://archive.org/".toHttpUrl()
    private val sample = Recording.of(collection.sample())

    private suspend fun items(target: Recording): List<String> {
        if (sample.artist in target.artists && (target.album == sample.album || sample.matches(target))) {
            return listOf(collection.item)
        }
        if (target.album.isBlank()) return emptyList()
        val artists = target.artists.take(4).joinToString(" OR ") { "creator:\"$it\"" }
        val query = """mediatype:audio AND format:Flac AND ${collection.filter} AND ($artists) AND title:"${target.album}""""
        val url = base.newBuilder().addPathSegment("advancedsearch.php")
            .addQueryParameter("q", query).addQueryParameter("fl[]", "identifier")
            .addQueryParameter("rows", "3").addQueryParameter("output", "json").build()
        val docs = FlacHttp.json(url, proxy = proxy).jsonObject["response"]?.jsonObject?.get("docs")?.jsonArray
            ?: throw IOException("Album search failed")
        return docs.map { it.jsonObject.string("identifier") }.filter { it.matches(Regex("[a-zA-Z0-9_][a-zA-Z0-9._-]{0,150}")) }
    }

    internal fun matchingFile(item: JsonObject, target: Recording): String? {
        val metadata = item["metadata"]?.jsonObject ?: throw IOException("Missing album metadata")
        if (metadata.string("access-restricted-item") == "true") return null
        if (collection == DirectoryAlbum.Albums &&
            !metadata.string("licenseurl").substringAfter("://").startsWith("creativecommons.org/")) return null
        val creator = when (val value = metadata["creator"]) {
            is JsonArray -> value.joinToString(";") { it.jsonPrimitive.content }
            else -> metadata.string("creator")
        }
        return item["files"]?.jsonArray.orEmpty().mapNotNull { row ->
            val file = row.jsonObject
            val path = file.string("name")
            if (file.string("private") == "true" || !path.endsWith(".flac", true) ||
                path.split('/').any { it.isBlank() || it == "." || it == ".." }) return@mapNotNull null
            val title = file.string("title").ifBlank {
                path.substringAfterLast('/').dropLast(5).replace('_', ' ')
                    .replace(Regex("""^.*? - \d{1,3} - |^\d{1,3}[. -]+"""), "")
            }
            val seconds = file.string("length").toDoubleOrNull()?.toInt() ?: return@mapNotNull null
            val record = Recording.of(title, file.string("artist").ifBlank { creator }, seconds,
                file.string("album").ifBlank { metadata.string("title") }, file.string("isrc"))
            target.score(record)?.let { path to it }
        }.minByOrNull { it.second }?.first
    }

    override suspend fun lookup(song: MediaMetadata, allowed: () -> Boolean): PreparedFlac? {
        if (!allowed()) return null
        val target = Recording.of(song)
        for (id in items(target)) {
            if (!allowed()) return null
            val item = FlacHttp.json(base.newBuilder().addPathSegments("metadata/$id").build(), proxy = proxy).jsonObject
            val file = matchingFile(item, target) ?: continue
            if (!allowed()) return null
            val url = base.newBuilder().addPathSegments("download/$id").addPathSegments(file).build()
            return FlacHttp.prepare(url, song.duration, name, proxy = proxy) { archiveHost(it) }
        }
        return null
    }
}

internal suspend fun checkAlbum(collection: DirectoryAlbum, proxy: SourceProxySpec? = null): SourceProbeResult {
    val start = System.nanoTime()
    val audio = AlbumSource(collection, proxy).lookup(collection.sample()) { true } ?: throw InvalidFlac()
    val info = audio.info ?: throw InvalidFlac()
    val elapsed = (System.nanoTime() - start) / 1_000_000
    return SourceProbeResult(true, elapsed, "Verified FLAC · ${info.bits}-bit / ${info.rate / 1000.0} kHz",
        listOf(ProbeStep("Recording", true, "${collection.title} · ${collection.artist}"),
            ProbeStep("Stream 206", true, "Header and duration verified · $elapsed ms")))
}
