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
    val evidence: IdentityEvidence? = null,
    val direct: String? = null,
) {
    val key get() = direct ?: encryptedUrl
}

internal fun suppliedSaavnUrl(more: JsonObject): String? {
    val links = (more["downloadUrl"] as? JsonArray).orEmpty().take(12).mapNotNull {
        val item = it as? JsonObject ?: return@mapNotNull null
        val rate = item.string("quality").lowercase().removeSuffix("kbps").trim().toIntOrNull() ?: return@mapNotNull null
        if (rate !in 160..320) return@mapNotNull null
        rate to item.string("url").ifBlank { item.string("link") }
    }.sortedByDescending { it.first }.map { it.second } + more.string("media_url")
    return links.firstOrNull {
        val url = it.toHttpUrlOrNull()
        url != null && url.safeHttps() && saavnHost(url.host) && url.port == 443 && url.fragment == null
    }
}

internal const val SAAVN_AUDIO_HOST = "aac.saavncdn.com"
internal const val SAAVN_SEARCH_HOST = "www.jiosaavn.com"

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

internal data class SaavnQuery(val text: String, val count: Int, val page: Int = 1)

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

private fun saavnRecording(row: JsonObject, more: JsonObject, seconds: Int): Recording {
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
        val artistField = more.singingCredits()?.let(::unescapeSaavnHtml) ?: if (mappedArtists.isNotEmpty()) {
            mappedArtists.distinct().joinToString(";")
        } else {
            unescapeSaavnHtml(row.string("subtitle").substringBefore(" - ").trim())
        }
        return Recording.of(title, artistField, seconds, album, more.string("isrc").ifBlank { row.string("isrc") }, row.explicitFlag() ?: more.explicitFlag())
}

internal fun rankSaavnCandidates(results: JsonArray, target: Recording): List<SaavnCandidate> {
    return results.asSequence().take(40).mapNotNull { el ->
        val row = el as? JsonObject ?: return@mapNotNull null
        if (!row.string("type").equals("song", true)) return@mapNotNull null
        val more = row["more_info"] as? JsonObject ?: return@mapNotNull null
        val rightsCode = (more["rights"] as? JsonObject)?.string("code").orEmpty()
        if (rightsCode.isNotBlank() && rightsCode != "0") return@mapNotNull null
        val encrypted = if (more.string("320kbps").equals("true", true)) more.string("encrypted_media_url").trim() else ""
        val direct = if (encrypted.isBlank()) suppliedSaavnUrl(more) else null
        if (encrypted.isBlank() && direct == null) return@mapNotNull null
        val seconds = more.string("duration").toDoubleOrNull()?.toInt() ?: return@mapNotNull null
        val slip = abs(seconds - target.seconds)
        if (slip > LISTED_SLIP_SECONDS) return@mapNotNull null
        val rec = saavnRecording(row, more, seconds)
        val matchScore = target.catalogueRank(rec) ?: return@mapNotNull null
        val plays = row.string("play_count").toLongOrNull()?.coerceIn(0L, 999_999_999L) ?: 0L
        val id = row.string("id").ifBlank { encrypted.take(16) }
        SaavnCandidate(id = id, encryptedUrl = encrypted, rank = matchScore.toLong() * 1_000_000_000L - plays, listedWrong = slip > 2, evidence = IdentityEvidence(rec, matchScore), direct = direct)
    }.sortedBy { it.rank }.distinctBy { it.key }.toList()
        .partition { it.listedWrong }.let { (listedWrong, sure) -> sure.take(6) + listedWrong.take(4) }
}

internal class JioSaavnSource(private val desk: MatchDesk? = null) {
    private val openingFiles = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    fun opening(id: String): Boolean = id in openingFiles

    suspend fun browse(query: String, target: Recording): List<CatalogueRow> =
        searchApi(SaavnQuery(query, 40)).orEmpty().mapNotNull { item ->
            val row = item as? JsonObject ?: return@mapNotNull null
            if (!row.string("type").equals("song", true)) return@mapNotNull null
            val more = row["more_info"] as? JsonObject ?: return@mapNotNull null
            val rights = (more["rights"] as? JsonObject)?.string("code").orEmpty()
            val rec = saavnRecording(row, more, more.string("duration").toDoubleOrNull()?.toInt() ?: 0)
            val high = more.string("320kbps").equals("true", true)
            val reason = when {
                rights.isNotBlank() && rights != "0" -> "Restricted"
                !high && suppliedSaavnUrl(more) == null -> "No supported stream"
                more.string("encrypted_media_url").isBlank() && suppliedSaavnUrl(more) == null -> "No playable source"
                rec.seconds <= 0 -> "Missing duration"
                else -> ""
            }
            CatalogueRow(row.string("id"), rec, if (high) "320 advertised" else "", target.catalogueRank(rec), reason.isEmpty(), reason)
        }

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
            .addQueryParameter("p", query.page.toString())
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
        if (!allowed() || desk?.policy == UpgradePolicy.LosslessOnly) return null
        val target = Recording.of(song)
        if (target.title.isBlank() || target.seconds <= 0) return null
        val nowMs = System.nanoTime() / 1_000_000L
        val cached = synchronized(urlCache) { urlCache[target]?.takeIf { it.second > nowMs }?.first }
        val choice = desk?.choice(song.id)
        if (choice != null && choice.source != SAAVN_SOURCE) {
            if (!choice.aac || choice.id in desk.excluded(song.id, choice.source)) return null
            val source = desk.providers.singleOrNull { it.key == choice.source && it.usable } ?: return null
            val stream = source.selectedAac(target, choice) ?: return null
            if (!allowed() || desk.choice(song.id) != choice) return null
            stream.evidence?.let { desk.recordSpelling(song, choice.source, it.recording) }
            return stream
        }
        FlacHttp.preconnect(SAAVN_AUDIO_HOST)
        val skip = desk?.excluded(song.id, SAAVN_SOURCE).orEmpty()
        if (cached != null && choice == null && skip.isEmpty()) {
            val parsed = cached.toHttpUrlOrNull()
            if (parsed != null) {
                val prepared = runCatching {
                    FlacHttp.prepareAacStream(parsed, song.duration, "JioSaavn") { saavnHost(it) }
                }.getOrNull()
                if (prepared != null) return prepared
                synchronized(urlCache) { urlCache.remove(target) }
            }
        }
        val initial = saavnQueries(song)
        val queries = if (choice != null) listOf(SaavnQuery(choice.query, 40)) else
            (initial + (desk?.phrases(song, SAAVN_SOURCE) ?: expandedPhrases(song)).map { SaavnQuery(it, 25) }).distinctBy { it.text.lowercase() }.take(7) +
                initial.filter { it.count == 40 }.map { it.copy(page = 2) }
        val full = hashSetOf<String>()
        val prepared = firstPlayable(queries, target, allowed, { q ->
            if (q.page > 1 && q.text !in full) null else search(q)?.let { rows ->
                if (rows.size >= q.count) full.add(q.text)
                if (choice == null && skip.isEmpty()) rows else JsonArray(rows.filter {
                    val id = (it as? JsonObject)?.string("id")
                    id !in skip && (choice == null || choice.id == id)
                })
            }
        }) { candidate ->
            (candidate.direct ?: decryptSaavnUrl(candidate.encryptedUrl))?.toHttpUrlOrNull()?.let { url ->
                openingFiles += song.id
                val stream = try {
                    FlacHttp.prepareAacStream(url, song.duration, "JioSaavn",
                        minBitrateBps = if (candidate.direct == null) 256_000 else 144_000) { saavnHost(it) }
                } finally {
                    openingFiles -= song.id
                }
                if (choice != null) candidate.evidence?.let { desk?.recordSpelling(song, SAAVN_SOURCE, it.recording) }
                stream.copy(evidence = candidate.evidence)
            }
        } ?: return null
        if (choice == null && skip.isEmpty() && prepared.length * 8L / song.duration >= 256_000) synchronized(urlCache) { urlCache[target] = prepared.url to (nowMs + 1_800_000L) }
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
            if (!allowed() || tried.size >= 10) return null
            if (!tried.add(candidate.key)) continue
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
        if (!allowed() || tried.size >= 10) return null
        val rows = try {
            search(query)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        } ?: continue
        val (listedWrong, sure) = rankSaavnCandidates(rows, target).partition { it.listedWrong }
        if (uncertain(sure.mapNotNull { it.evidence })) return null
        doubtful += listedWrong
        play(sure.sortedBy { it.direct != null })?.let { return it }
    }
    if (uncertain(doubtful.mapNotNull { it.evidence })) return null
    return play(doubtful.sortedBy { it.rank }.distinctBy { it.key }.take(3))
}

internal class JioSaavnResolver(
    private val scope: CoroutineScope,
    private val find: suspend (MediaMetadata, () -> Boolean) -> PreparedFlac?,
    private val canStreamNow: () -> Boolean,
    private val addonAllowed: (String) -> Boolean? = { null },
    private val currentPick: (String) -> MatchChoice? = { null },
    private val now: () -> Long = SystemClock::elapsedRealtime,
    private val onReady: (String) -> Unit,
) {
    @Volatile var enabled = false
        private set
    private class Lookup(val queued: Boolean) {
        var running = false
        var touched = false
        var job: Job? = null
    }

    private val activeSlot = Semaphore(2)
    private val queueSlot = Semaphore(1)
    private var touched: String? = null
    private val prepared = linkedMapOf<String, Pair<MatchChoice?, PreparedFlac>>()
    private val attempts = mutableMapOf<String, Long>()
    private val jobs = mutableMapOf<String, Lookup>()

    fun configure(active: Boolean) {
        synchronized(this) {
            if (enabled == active) return
            enabled = active
            if (!active) clear()
        }
    }

    @Synchronized
    fun clear() {
        jobs.values.forEach { it.job?.cancel() }
        jobs.clear()
        prepared.clear()
        attempts.clear()
    }

    fun canStream(): Boolean = enabled && canStreamNow()

    fun canStream(id: String): Boolean = canStreamNow() && (addonAllowed(id) ?: enabled)

    @Synchronized
    fun ready(id: String): PreparedFlac? {
        val cached = prepared[id] ?: return null
        return cached.second.takeIf { canStream(id) && cached.first == currentPick(id) }
    }

    @Synchronized
    fun pending(id: String): Job? = jobs[id]?.job?.takeIf { it.isActive }

    @Synchronized
    fun touch(track: MediaMetadata) {
        val previous = touched
        touched = track.id
        if (previous != null && previous != track.id) jobs[previous]?.takeIf { !it.queued && it.touched }?.let { lookup ->
            lookup.job?.cancel()
            jobs.remove(previous)
            attempts.remove(previous)
        }
        val known = track.id in jobs
        warm(track)
        if (!known) jobs[track.id]?.touched = true
    }

    @Synchronized
    fun retain(current: String?, upcoming: Set<String> = emptySet()) {
        if (current != null) jobs[current]?.touched = false
        if (current == touched) touched = null
        val stale = jobs.filterKeys { it != current && it !in upcoming && it != touched }
        stale.forEach { (k, lookup) ->
            if (lookup.job?.isActive == true) attempts.remove(k)
            lookup.job?.cancel()
            jobs.remove(k)
        }
    }

    @Synchronized
    fun reset(id: String) {
        prepared.remove(id)
        jobs.remove(id)?.job?.cancel()
        attempts.remove(id)
    }

    @Synchronized
    fun reject(id: String) {
        prepared.remove(id)
        jobs.remove(id)?.job?.cancel()
        attempts[id] = now() + 120_000L
    }

    @Synchronized
    fun warm(track: MediaMetadata, queued: Boolean = false) {
        if (!canStream(track.id) || track.isVideoSong || track.duration <= 0 ||
            track.title.isBlank() || track.artists.none { it.name.isNotBlank() }
        ) return
        val id = track.id
        val pick = currentPick(id)
        if (prepared[id]?.first == pick && id in prepared) return
        if (prepared.remove(id) != null) attempts.remove(id)
        jobs[id]?.takeIf { it.job?.isActive == true }?.let { previous ->
            if (queued || !previous.queued || previous.running) return
            previous.job?.cancel()
            jobs.remove(id)
            attempts.remove(id)
        }
        val startedAt = now()
        val retryAfter = attempts[id]
        if (retryAfter != null && startedAt < retryAfter) return
        if (prepared.size >= 12) prepared.keys.first().let { oldest ->
            prepared.remove(oldest)
            attempts.remove(oldest)
        }
        attempts[id] = startedAt + 45_000L
        val lookup = Lookup(queued)
        jobs[id] = lookup
        lookup.job = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            val result = try {
                (if (queued) queueSlot else activeSlot).withPermit {
                    synchronized(this@JioSaavnResolver) { lookup.running = true }
                    kotlinx.coroutines.withTimeoutOrNull(18_000L) {
                        withContext(Dispatchers.IO) {
                            find(track) { isActive && canStream(id) }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            val shouldNotify = synchronized(this@JioSaavnResolver) {
                if (jobs[id] === lookup) jobs.remove(id)
                if (result != null && isActive && canStream(id) && pick == currentPick(id)) {
                    prepared[id] = pick to result
                    true
                } else false
            }
            if (shouldNotify) onReady(id)
        }
    }
}
