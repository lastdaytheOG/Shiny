package com.shiny.music.importer

import com.music.innertube.SharedHttp
import com.music.innertube.YouTube
import com.music.innertube.utils.completed
import com.shiny.music.canvas.AppleMusicToken
import com.shiny.music.spotifyimport.SpotifyPlaylistLink
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.client.statement.request
import io.ktor.http.isSuccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.URI
import javax.inject.Inject

sealed interface ImportLink {
    data class Spotify(val kind: String, val id: String) : ImportLink
    data class Apple(val country: String, val kind: String, val id: String, val song: String? = null) : ImportLink
    data class Deezer(val kind: String, val id: String) : ImportLink
    data class YouTubeList(val id: String) : ImportLink
    data class Short(val url: String) : ImportLink

    companion object {
        private val url = Regex("https?://\\S+")
        private val appleKinds = mapOf("playlist" to "playlists", "album" to "albums")

        fun parse(text: String): ImportLink? {
            val pasted = text.trim()
            if (pasted.startsWith("spotify:", ignoreCase = true)) {
                val parts = pasted.split(':')
                return if (parts.size >= 3 && parts[1] in listOf("playlist", "album")) Spotify(parts[1], parts[2]) else null
            }
            val found = url.find(pasted)?.value ?: "https://$pasted"
            val uri = runCatching { URI(found.trimEnd('.', ',', ')')) }.getOrNull() ?: return null
            val host = uri.host?.lowercase()?.removePrefix("www.") ?: return null
            val path = uri.path.orEmpty().split('/').filter { it.isNotEmpty() }
            val query = uri.rawQuery.orEmpty().split('&').associate { it.substringBefore('=') to it.substringAfter('=', "") }
            fun after(kind: String) = path.indexOf(kind).takeIf { it >= 0 }?.let { path.getOrNull(it + 1) }
            return when {
                host == "open.spotify.com" || host == "play.spotify.com" ->
                    SpotifyPlaylistLink.idOf(found)?.let { Spotify("playlist", it) }
                        ?: after("album")?.takeIf { it.length == 22 }?.let { Spotify("album", it) }
                host == "spotify.link" || host == "spotify.app.link" || host == "deezer.page.link" || host == "link.deezer.com" -> Short(found)
                host == "music.apple.com" || host == "embed.music.apple.com" || host == "geo.music.apple.com" -> {
                    val at = path.indexOfFirst { it in appleKinds }
                    val id = path.lastOrNull()
                    if (at < 0 || id == null || at == path.lastIndex) null
                    else Apple(path.first().takeIf { it.length == 2 } ?: "us", appleKinds.getValue(path[at]), id, query["i"])
                }
                host == "deezer.com" ->
                    (after("playlist")?.let { "playlist" to it } ?: after("album")?.let { "album" to it })
                        ?.takeIf { (_, id) -> id.all(Char::isDigit) }?.let { (kind, id) -> Deezer(kind, id) }
                host == "youtube.com" || host.endsWith(".youtube.com") || host == "youtu.be" || host == "shinymusic.in" ->
                    query["list"]?.takeIf { it.isNotEmpty() && !it.startsWith("RD") }?.let(::YouTubeList)
                        ?: after("browse")?.takeIf { it.startsWith("VL") }?.let { YouTubeList(it.removePrefix("VL")) }
                else -> null
            }
        }
    }
}

class LinkReader @Inject constructor() {
    private val client by lazy {
        HttpClient(OkHttp) {
            engine { config { dispatcher(SharedHttp.ktorDispatcher()) } }
            install(HttpTimeout) {
                connectTimeoutMillis = 15_000
                requestTimeoutMillis = 30_000
                socketTimeoutMillis = 30_000
            }
            expectSuccess = false
        }
    }

    suspend fun read(text: String): ReadImport = withContext(Dispatchers.IO) {
        when (val link = follow(ImportLink.parse(text))) {
            is ImportLink.Spotify -> spotify(link)
            is ImportLink.Apple -> apple(link)
            is ImportLink.Deezer -> deezer(link)
            is ImportLink.YouTubeList -> youtube(link)
            else -> throw ImportException("Paste a playlist or album link from Spotify, Apple Music, Deezer or YouTube Music.")
        }
    }

    private suspend fun follow(link: ImportLink?): ImportLink? {
        if (link !is ImportLink.Short) return link
        val response = client.get(link.url) { header("User-Agent", BROWSER) }
        return ImportLink.parse(response.request.url.toString()) ?: LinkPages.linkInside(response.bodyAsText())
    }

    private suspend fun spotify(link: ImportLink.Spotify): ReadImport {
        val response = client.get("https://open.spotify.com/embed/${link.kind}/${link.id}") { header("User-Agent", BROWSER) }
        val playlist = LinkPages.spotify(response.textOr("Spotify"), "${link.kind}:${link.id}") ?: throw gone("Spotify")
        val capped = link.kind == "playlist" && playlist.tracks.size >= SPOTIFY_OPEN_LIMIT
        return ReadImport(
            source = ImportSource.Spotify,
            playlists = listOf(playlist),
            note = if (capped) SPOTIFY_NOTE else null,
        )
    }

    private suspend fun apple(link: ImportLink.Apple): ReadImport {
        val base = "$APPLE/v1/catalog/${link.country}/${link.kind}/${link.id}"
        val first = appleJson(base)
        val item = first.array("data")?.firstOrNull() as? JsonObject ?: throw gone("Apple Music")
        val name = item.child("attributes")?.text("name") ?: "Apple Music"
        val tracks = ArrayList<ReadTrack>()
        var page = item.child("relationships")?.child("tracks")
        while (page != null) {
            page.array("data").orEmpty().forEach { LinkPages.appleTrack(it, link.song)?.let(tracks::add) }
            page = page.text("next")?.let { appleJson(APPLE + it) }
        }
        if (tracks.isEmpty()) throw gone("Apple Music")
        val cover = item.child("attributes")?.child("artwork")?.text("url")?.replace("{w}", "600")?.replace("{h}", "600")?.replace("{f}", "jpg")?.replace("{c}", "bb")
        return ReadImport(ImportSource.AppleMusic, playlists = listOf(ReadPlaylist("${link.kind}:${link.id}", name, tracks, cover)))
    }

    private suspend fun appleJson(url: String): JsonObject {
        repeat(2) {
            val token = AppleMusicToken.get() ?: throw ImportException("Apple Music can't be reached right now. Try again in a little while.")
            val response = client.get(url) {
                header("Authorization", "Bearer $token")
                header("Origin", "https://music.apple.com")
                header("Referer", "https://music.apple.com/")
                header("User-Agent", BROWSER)
            }
            if (response.status.value == 401 || response.status.value == 403) AppleMusicToken.refused(token)
            else return json.parseToJsonElement(response.textOr("Apple Music")).jsonObject
        }
        throw ImportException("Apple Music can't be reached right now. Try again in a little while.")
    }

    private suspend fun deezer(link: ImportLink.Deezer): ReadImport {
        val about = deezerJson("https://api.deezer.com/${link.kind}/${link.id}")
        val name = about.text("title") ?: "Deezer"
        val album = name.takeIf { link.kind == "album" }
        val tracks = ArrayList<ReadTrack>()
        var next: String? = "https://api.deezer.com/${link.kind}/${link.id}/tracks?limit=100&index=0"
        while (next != null) {
            val page = deezerJson(next)
            val found = page.array("data").orEmpty().mapNotNull { LinkPages.deezerTrack(it, album) }
            tracks += found
            next = page.text("next")?.takeIf { found.isNotEmpty() }?.replace("http://", "https://")
        }
        if (tracks.isEmpty()) throw gone("Deezer")
        val cover = about.text("picture_xl") ?: about.text("cover_xl")
        return ReadImport(ImportSource.Deezer, playlists = listOf(ReadPlaylist("${link.kind}:${link.id}", name, tracks, cover)))
    }

    private suspend fun deezerJson(url: String): JsonObject {
        val body = json.parseToJsonElement(client.get(url).textOr("Deezer")).jsonObject
        if (body["error"] != null) throw gone("Deezer")
        return body
    }

    private suspend fun youtube(link: ImportLink.YouTubeList): ReadImport {
        val page = YouTube.playlist(link.id).completed(requireComplete = true).getOrThrow()
        val tracks = page.songs.map { song ->
            val option = song.toOption()
            ReadTrack(
                title = option.title,
                artists = option.artists.mapIndexed { index, name -> ReadArtist(option.artistIds.getOrNull(index), name) },
                album = option.album,
                albumId = option.albumId,
                seconds = option.seconds,
                explicit = option.explicit,
                videoId = option.id,
                cover = option.cover,
                video = song.isVideoSong,
            )
        }
        if (tracks.isEmpty()) throw gone("YouTube Music")
        return ReadImport(
            ImportSource.YouTubeMusic,
            playlists = listOf(ReadPlaylist(link.id, page.playlist.title, tracks, page.playlist.thumbnail, browseId = link.id)),
        )
    }

    private suspend fun HttpResponse.textOr(service: String): String {
        if (status.isSuccess()) return bodyAsText()
        throw if (status.value == 404) gone(service) else ImportException("$service can't be reached right now. Try again in a little while.")
    }

    private fun gone(service: String) = ImportException("$service didn't show any songs for this link. Check that the playlist is public.")

    companion object {
        const val SPOTIFY_OPEN_LIMIT = 100
        const val SPOTIFY_NOTE = "Without a login, Spotify only shows the first 100 songs of a playlist."
        private const val APPLE = "https://amp-api.music.apple.com"
        private const val BROWSER = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Safari/537.36"
        private val json = Json { ignoreUnknownKeys = true }
    }
}

object LinkPages {
    private const val DATA = "<script id=\"__NEXT_DATA__\""
    private val json = Json { ignoreUnknownKeys = true }
    private val inside = Regex("https://(?:open\\.spotify\\.com|www\\.deezer\\.com)/[^\"'\\s<>\\\\]+")

    fun linkInside(html: String): ImportLink? =
        inside.findAll(html).mapNotNull { ImportLink.parse(it.value.replace("&amp;", "&")) }.firstOrNull { it !is ImportLink.Short }

    fun spotify(html: String, id: String): ReadPlaylist? {
        val from = html.indexOf(DATA).takeIf { it >= 0 } ?: return null
        val start = html.indexOf('>', from) + 1
        val end = html.indexOf("</script>", start).takeIf { it > start } ?: return null
        val entity = runCatching { json.parseToJsonElement(html.substring(start, end)).jsonObject }.getOrNull()
            ?.child("props")?.child("pageProps")?.child("state")?.child("data")?.child("entity") ?: return null
        val name = entity.text("name") ?: entity.text("title") ?: return null
        val album = name.takeIf { entity.text("type") == "album" }
        val tracks = entity.array("trackList").orEmpty().mapNotNull { row ->
            val track = row as? JsonObject ?: return@mapNotNull null
            val title = track.text("title")?.trim()?.ifEmpty { null } ?: return@mapNotNull null
            if (track.text("entityType").let { it != null && it != "track" }) return@mapNotNull null
            val artists = track.text("subtitle").orEmpty().replace("\u00A0", " ").split(',').map { it.trim() }.filter { it.isNotEmpty() }
            ReadTrack(
                title = title,
                artists = artists.map { ReadArtist(null, it) },
                album = album,
                seconds = (track.number("duration") ?: 0) / 1000,
                explicit = track.flag("isExplicit"),
                spotifyId = TrackKeys.spotifyId(track.text("uri")),
            )
        }
        val cover = entity.child("coverArt")?.array("sources")?.mapNotNull { (it as? JsonObject)?.text("url") }?.lastOrNull()
        return tracks.takeIf { it.isNotEmpty() }?.let { ReadPlaylist(id, name, it, cover) }
    }

    fun appleTrack(element: JsonElement, only: String?): ReadTrack? {
        val item = element as? JsonObject ?: return null
        if (only != null && item.text("id") != only) return null
        val about = item.child("attributes") ?: return null
        return ReadTrack.named(
            title = about.text("name") ?: return null,
            artist = about.text("artistName") ?: return null,
            album = about.text("albumName"),
            seconds = (about.number("durationInMillis") ?: 0) / 1000,
            explicit = about.text("contentRating") == "explicit",
        )
    }

    fun deezerTrack(element: JsonElement, album: String?): ReadTrack? {
        val item = element as? JsonObject ?: return null
        return ReadTrack.named(
            title = item.text("title") ?: return null,
            artist = item.child("artist")?.text("name") ?: return null,
            album = item.child("album")?.text("title") ?: album,
            seconds = item.number("duration") ?: 0,
            explicit = item.flag("explicit_lyrics"),
        )
    }
}

private fun JsonObject.child(name: String): JsonObject? = this[name] as? JsonObject
private fun JsonObject.array(name: String): JsonArray? = this[name] as? JsonArray
private fun JsonObject.text(name: String): String? = this[name]?.let { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() }
private fun JsonObject.number(name: String): Int? = this[name]?.let { runCatching { it.jsonPrimitive.intOrNull }.getOrNull() }
private fun JsonObject.flag(name: String): Boolean = this[name]?.let { runCatching { it.jsonPrimitive.booleanOrNull }.getOrNull() } == true
