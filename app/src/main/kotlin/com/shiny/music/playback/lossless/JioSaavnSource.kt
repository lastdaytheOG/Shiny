package com.shiny.music.playback.lossless

import android.os.SystemClock
import androidx.datastore.preferences.core.booleanPreferencesKey
import com.shiny.music.models.MediaMetadata
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec
import kotlin.math.abs

internal val JioSaavnEnabledKey = booleanPreferencesKey("jioSaavnEnabled")

internal data class SaavnCandidate(
    val id: String,
    val encryptedUrl: String,
    val rank: Long,
    val listedWrong: Boolean = false,
)

internal fun saavnHost(host: String): Boolean {
    val h = host.lowercase()
    return h == "saavncdn.com" || h.endsWith(".saavncdn.com")
}

internal fun unescapeSaavnHtml(text: String): String = text
    .replace("&quot;", "\"")
    .replace("&amp;", "&")
    .replace("&lt;", "<")
    .replace("&gt;", ">")
    .replace("&#039;", "'")
    .replace("&#39;", "'")
    .replace("&apos;", "'")
    .replace(Regex("""&#(\d+);""")) { m ->
        val code = m.groupValues[1].toIntOrNull()
        if (code != null && code in 1..0x10FFFF) String(Character.toChars(code)) else m.value
    }

internal fun decryptSaavnUrl(encryptedBase64: String): String? {
    val cleaned = encryptedBase64.trim()
    if (cleaned.isEmpty()) return null
    val decoded = runCatching { Base64.getDecoder().decode(cleaned) }.getOrNull() ?: return null
    val plain = runCatching {
        val key = SecretKeySpec("38346591".toByteArray(Charsets.UTF_8), "DES")
        val cipher = Cipher.getInstance("DES/ECB/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE, key)
        cipher.doFinal(decoded).toString(Charsets.UTF_8).trim()
    }.getOrNull() ?: return null
    val upgraded = plain
        .replace(Regex("""_96\.mp4(\?.*)?$"""), "_320.mp4$1")
        .replace(Regex("""_160\.mp4(\?.*)?$"""), "_320.mp4$1")
    val parsed = upgraded.toHttpUrlOrNull() ?: return null
    if (!parsed.safeHttps() || !saavnHost(parsed.host) || parsed.fragment != null) return null
    return parsed.toString()
}

private const val LISTED_SLIP_SECONDS = 10

internal data class SaavnQuery(val text: String, val count: Int)

internal fun saavnQueries(song: MediaMetadata): List<SaavnQuery> {
    val title = Recording.clean(song.title)
    val roman = Recording.romanized(song.title)
    val artist = song.artists.firstOrNull { it.name.isNotBlank() }?.name.orEmpty()
    return listOfNotNull(
        SaavnQuery("$title $artist".trim(), 10),
        roman?.let { SaavnQuery("$it $artist".trim(), 10) },
        SaavnQuery(title, 40),
    ).filter { it.text.isNotBlank() }.distinctBy { it.text }
}

internal fun rankSaavnCandidates(results: JsonArray, target: Recording): List<SaavnCandidate> {
    return results.asSequence().take(40).mapNotNull { el ->
        val row = el as? JsonObject ?: return@mapNotNull null
        if (!row.string("type").equals("song", true)) return@mapNotNull null
        val more = row["more_info"] as? JsonObject ?: return@mapNotNull null
        val rightsCode = (more["rights"] as? JsonObject)?.string("code").orEmpty()
        if (rightsCode.isNotBlank() && rightsCode != "0") return@mapNotNull null
        if (!more.string("320kbps").equals("true", true)) return@mapNotNull null
        val encrypted = more.string("encrypted_media_url").trim()
        if (encrypted.isBlank()) return@mapNotNull null
        val seconds = more.string("duration").toDoubleOrNull()?.toInt() ?: return@mapNotNull null
        val slip = abs(seconds - target.seconds)
        if (slip > LISTED_SLIP_SECONDS) return@mapNotNull null
        val title = unescapeSaavnHtml(row.string("title"))
        val album = unescapeSaavnHtml(more.string("album"))
        val artistMap = more["artistMap"] as? JsonObject
        val mappedArtists = buildList {
            (artistMap?.get("primary_artists") as? JsonArray)?.forEach { item ->
                (item as? JsonObject)?.string("name")?.takeIf(String::isNotBlank)?.let { add(unescapeSaavnHtml(it)) }
            }
            (artistMap?.get("featured_artists") as? JsonArray)?.forEach { item ->
                (item as? JsonObject)?.string("name")?.takeIf(String::isNotBlank)?.let { add(unescapeSaavnHtml(it)) }
            }
        }
        val artistField = if (mappedArtists.isNotEmpty()) {
            mappedArtists.distinct().joinToString(";")
        } else {
            unescapeSaavnHtml(row.string("subtitle").substringBefore(" - ").trim())
        }
        val rec = Recording.of(title, artistField, if (slip > 2) target.seconds else seconds, album)
        val matchScore = (target.score(rec) ?: return@mapNotNull null) + if (slip > 2) 100 + slip else 0
        val plays = row.string("play_count").toLongOrNull()?.coerceIn(0L, 999_999_999L) ?: 0L
        val id = row.string("id").ifBlank { encrypted.take(16) }
        SaavnCandidate(id = id, encryptedUrl = encrypted, rank = matchScore.toLong() * 1_000_000_000L - plays, listedWrong = slip > 2)
    }.sortedBy { it.rank }.distinctBy { it.encryptedUrl }.toList()
        .partition { it.listedWrong }.let { (listedWrong, sure) -> sure.take(2) + listedWrong.take(3) }
}

internal class JioSaavnSource {
    private val endpoint = "https://www.jiosaavn.com/api.php".toHttpUrl()
    private val urlCache = object : LinkedHashMap<Recording, Pair<String, Long>>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Recording, Pair<String, Long>>) = size > 64
    }

    private suspend fun searchApi(query: SaavnQuery): JsonArray? {
        val url = endpoint.newBuilder()
            .addQueryParameter("__call", "search.getResults")
            .addQueryParameter("_format", "json")
            .addQueryParameter("_marker", "0")
            .addQueryParameter("api_version", "4")
            .addQueryParameter("ctx", "web6dot0")
            .addQueryParameter("p", "1")
            .addQueryParameter("n", query.count.toString())
            .addQueryParameter("q", query.text)
            .build()
        val data = FlacHttp.json(url) { next ->
            next.safeHttps() && (next.host == "www.jiosaavn.com" || next.host == "jiosaavn.com")
        }
        return (data as? JsonObject)?.get("results") as? JsonArray
    }

    private suspend fun search(query: SaavnQuery): JsonArray? {
        repeat(2) { attempt ->
            try {
                return searchApi(query)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (attempt == 1) throw e
                delay(800)
            }
        }
        return null
    }

    suspend fun lookup(song: MediaMetadata, allowed: () -> Boolean): PreparedFlac? {
        if (!allowed()) return null
        val target = Recording.of(song)
        if (target.title.isBlank() || target.seconds <= 0) return null
        val nowMs = System.nanoTime() / 1_000_000L
        val cached = synchronized(urlCache) { urlCache[target]?.takeIf { it.second > nowMs }?.first }
        if (cached != null) {
            val parsed = cached.toHttpUrlOrNull()
            if (parsed != null) {
                val prepared = runCatching {
                    FlacHttp.prepareAacStream(parsed, song.duration, "JioSaavn") { saavnHost(it) }
                }.getOrNull()
                if (prepared != null) return prepared
                synchronized(urlCache) { urlCache.remove(target) }
            }
        }
        val prepared = firstPlayable(saavnQueries(song), target, allowed, ::search) { candidate ->
            decryptSaavnUrl(candidate.encryptedUrl)?.toHttpUrlOrNull()?.let { url ->
                FlacHttp.prepareAacStream(url, song.duration, "JioSaavn") { saavnHost(it) }
            }
        } ?: return null
        synchronized(urlCache) { urlCache[target] = prepared.url to (nowMs + 1_800_000L) }
        return prepared
    }
}

internal suspend fun <T : Any> firstPlayable(
    queries: List<SaavnQuery>,
    target: Recording,
    allowed: () -> Boolean,
    search: suspend (SaavnQuery) -> JsonArray?,
    open: suspend (SaavnCandidate) -> T?,
): T? {
    val tried = mutableSetOf<String>()
    val doubtful = mutableListOf<SaavnCandidate>()

    suspend fun play(candidates: List<SaavnCandidate>): T? {
        for (candidate in candidates) {
            if (!allowed()) return null
            if (!tried.add(candidate.encryptedUrl)) continue
            try {
                open(candidate)?.let { return it }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
        return null
    }

    for (query in queries) {
        if (!allowed()) return null
        val rows = try {
            search(query)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        } ?: continue
        val (listedWrong, sure) = rankSaavnCandidates(rows, target).partition { it.listedWrong }
        doubtful += listedWrong
        play(sure)?.let { return it }
    }
    return play(doubtful.sortedBy { it.rank }.distinctBy { it.encryptedUrl }.take(3))
}

internal class JioSaavnResolver(
    private val scope: CoroutineScope,
    private val source: JioSaavnSource = JioSaavnSource(),
    private val canStreamNow: () -> Boolean,
    private val onReady: (String) -> Unit,
) {
    @Volatile var enabled = false
        private set
    private val slot = Semaphore(1)
    private val prepared = linkedMapOf<String, PreparedFlac>()
    private val attempts = mutableMapOf<String, Long>()
    private val jobs = mutableMapOf<String, Job>()

    fun configure(active: Boolean) {
        synchronized(this) {
            enabled = active
            if (!active) {
                jobs.values.forEach { it.cancel() }
                jobs.clear()
                prepared.clear()
                attempts.clear()
            }
        }
    }

    fun canStream(): Boolean = enabled && canStreamNow()

    @Synchronized
    fun ready(id: String): PreparedFlac? = if (canStream()) prepared[id] else null

    @Synchronized
    fun retain(current: String?) {
        val stale = jobs.filterKeys { it != current }
        stale.forEach { (k, job) ->
            if (job.isActive) attempts.remove(k)
            job.cancel()
            jobs.remove(k)
        }
    }

    @Synchronized
    fun reject(id: String) {
        prepared.remove(id)
        jobs.remove(id)?.cancel()
        attempts[id] = SystemClock.elapsedRealtime() + 120_000L
    }

    @Synchronized
    fun warm(track: MediaMetadata) {
        if (!canStream() || track.isVideoSong || track.duration <= 0 ||
            track.title.isBlank() || track.artists.none { it.name.isNotBlank() }
        ) return
        val id = track.id
        if (prepared[id] != null) return
        if (jobs[id]?.isActive == true) return
        val now = SystemClock.elapsedRealtime()
        val retryAfter = attempts[id]
        if (retryAfter != null && now < retryAfter) return
        if (prepared.size >= 8) prepared.remove(prepared.keys.first())
        attempts[id] = now + 45_000L
        jobs[id] = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            val result = try {
                slot.withPermit {
                    withContext(Dispatchers.IO) {
                        source.lookup(track) { isActive && canStream() }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            val shouldNotify = synchronized(this@JioSaavnResolver) {
                jobs.remove(id)
                if (result != null && isActive && canStream()) {
                    prepared[id] = result
                    true
                } else false
            }
            if (shouldNotify) onReady(id)
        }
    }
}
