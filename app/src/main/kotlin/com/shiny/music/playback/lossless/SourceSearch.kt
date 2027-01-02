package com.shiny.music.playback.lossless

import com.shiny.music.models.MediaMetadata
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.onTimeout
import kotlinx.coroutines.selects.select
import java.io.IOException

private val brackets = Regex("""\s*[(\[][^)\]]*[)\]]\s*""")

internal fun String.withoutBrackets() = replace(brackets, " ").trim().ifEmpty { this }

internal fun searchPhrases(song: MediaMetadata): List<String> {
    val title = Recording.clean(song.title)
    val artists = song.artists.map { it.name.trim() }.filter(String::isNotEmpty)
    val bare = title.withoutBrackets()
    val roman = Recording.romanized(song.title)
    return listOfNotNull(
        "$title ${artists.firstOrNull().orEmpty()}",
        roman?.let { "$it ${artists.firstOrNull().orEmpty()}" },
        title,
        "$bare ${artists.firstOrNull().orEmpty()}",
        artists.getOrNull(1)?.let { "$bare $it" },
        song.album?.title?.let(Recording::clean)?.takeIf { it.isNotBlank() && !it.equals(bare, true) }?.let { "$bare $it" },
    ).map(String::trim).filter(String::isNotEmpty).distinctBy(String::lowercase).take(6)
}

@OptIn(ExperimentalCoroutinesApi::class)
internal suspend fun <T, R> firstWorking(items: List<T>, hedgeMs: Long, open: suspend (T) -> R): Pair<T, R> = coroutineScope {
    require(items.isNotEmpty())
    val results = Channel<Result<Pair<T, R>>>(Channel.UNLIMITED)
    val jobs = mutableListOf<Job>()
    var pending = 0
    fun startNext() {
        val item = items[jobs.size]
        pending++
        jobs += launch {
            results.send(
                try {
                    Result.success(item to open(item))
                } catch (e: TimeoutCancellationException) {
                    Result.failure(IOException("Timed out", e))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Result.failure(e)
                },
            )
        }
    }
    startNext()
    try {
        var found: Pair<T, R>? = null
        while (found == null) {
            val more = jobs.size < items.size
            val result = select<Result<Pair<T, R>>?> {
                results.onReceive { it }
                if (more) onTimeout(hedgeMs) { null }
            }
            if (result == null) {
                startNext()
                continue
            }
            pending--
            found = result.getOrNull()
            if (found != null) continue
            if (more) startNext() else if (pending == 0) throw checkNotNull(result.exceptionOrNull())
        }
        found
    } finally {
        jobs.forEach { it.cancel() }
    }
}
