package com.shiny.music.playback.lossless

import com.shiny.music.models.MediaMetadata
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

internal class PencariSource(directory: java.io.File? = null) : FlacProvider {
    override val name = "PencariMusic"
    override val lookupTimeoutMs = 20_000L
    private val base = "https://stream.pencarimovie.com/66ff097863dedb7ccd8401d5ffe616f3/music".toHttpUrl()
    private val verified = VerifiedRecordings(directory)
    private data class Recent(val ids: List<String>, val expires: Long)
    private val recent = object : LinkedHashMap<Recording, Recent>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Recording, Recent>) = size > 32
    }

    private suspend fun get(url: HttpUrl) = FlacHttp.json(url) { next ->
        catalogueHost(next.host) || (url.pathSegments.dropLast(1).lastOrNull() == "stream" &&
            trustedStreamHost(next.host) && next.pathSegments.last() == url.pathSegments.last())
    }

    override suspend fun lookup(song: MediaMetadata, allowed: () -> Boolean): PreparedFlac? {
        val title = Recording.clean(song.title)
        val artist = song.artists.firstOrNull { it.name.isNotBlank() }?.name.orEmpty()
        val target = Recording.of(song)
        if (!allowed()) return null
        val cached = verified.read(target)
        val backup = synchronized(recent) { recent.remove(target) }?.takeIf { it.expires > System.nanoTime() }
        val candidates = (backup?.ids.orEmpty() + listOfNotNull(cached)).distinct().ifEmpty {
            findRecordings(title, artist, target, allowed)
        }
        val id = candidates.firstOrNull() ?: return null
        if (!allowed()) return null
        synchronized(recent) {
            recent[target] = Recent(candidates.drop(1) + id, System.nanoTime() + 120_000_000_000L)
        }
        try {
            val result = get(base.newBuilder().addPathSegment("stream").addPathSegment(id).build()).jsonObject
            val url = result.string("url").toHttpUrlOrNull() ?: throw java.io.IOException("Stream unavailable")
            if (!allowed()) return null
            val prepared = FlacHttp.prepare(url, song.duration, name) { trustedStreamHost(it) }
            verified.write(target, id)
            synchronized(recent) { recent.remove(target) }
            return prepared
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (e is InvalidFlac) synchronized(recent) { recent.remove(target) }
            if (cached != null) verified.write(target, null)
            throw e
        }
    }

    private suspend fun findRecordings(
        title: String, artist: String, target: Recording, allowed: () -> Boolean,
    ): List<String> = coroutineScope {
        val results = Channel<Result<List<String>>>(2)
        val primaryDone = CompletableDeferred<Unit>()
        val jobs = listOf("$title $artist", title).mapIndexed { index, query ->
            launch {
                if (index == 1) withTimeoutOrNull(800L) { primaryDone.await() }
                val result: Result<List<String>> = try {
                    Result.success(if (allowed()) search(query, target) else emptyList())
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Result.failure(e)
                }
                results.send(result)
                if (index == 0 && result.getOrNull().isNullOrEmpty()) primaryDone.complete(Unit)
            }
        }
        var error: Throwable? = null
        try {
            repeat(jobs.size) {
                val result = results.receive()
                result.exceptionOrNull()?.let { error = it }
                val matches = result.getOrNull()
                if (!matches.isNullOrEmpty()) return@coroutineScope matches
            }
            error?.let { throw it }
            emptyList()
        } finally {
            jobs.forEach { it.cancel() }
        }
    }

    private suspend fun search(query: String, target: Recording): List<String> {
        val search = base.newBuilder().addPathSegment("search")
            .addQueryParameter("q", query).build()
        val tracks = get(search).jsonObject["tracks"]?.jsonArray ?: throw java.io.IOException("Missing tracks")
        return matchingIds(tracks, target)
    }

    internal fun matchingIds(tracks: List<kotlinx.serialization.json.JsonElement>, target: Recording): List<String> {
        return tracks.asSequence().take(30).mapNotNull { row ->
            val track = row as? JsonObject ?: return@mapNotNull null
            val duration = track.string("duration").toDoubleOrNull()?.toInt() ?: return@mapNotNull null
            val seconds = if (duration > 10000) duration / 1000 else duration
            val recording = track.recording(seconds)
            val id = track.string("id")
            val score = target.score(recording) ?: return@mapNotNull null
            if (id.isBlank() || !track.string("format").endsWith("flac", true)) {
                return@mapNotNull null
            }
            id to score
        }.sortedBy { it.second }.map { it.first }.distinct().take(2).toList()
    }
}
