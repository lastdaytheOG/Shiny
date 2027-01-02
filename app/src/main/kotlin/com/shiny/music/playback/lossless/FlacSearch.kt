package com.shiny.music.playback.lossless

import androidx.annotation.StringRes
import com.shiny.music.R
import com.shiny.music.models.MediaMetadata
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.InterruptedIOException

internal enum class LosslessSelectionMode(@StringRes val label: Int) {
    StrictPriority(R.string.lossless_mode_priority),
    BestQuality(R.string.lossless_mode_best),
    Fastest(R.string.lossless_mode_fastest),
}

internal enum class LosslessQualityCeiling(@StringRes val label: Int, val maxBits: Int, val maxRate: Int) {
    Auto(R.string.lossless_ceiling_auto, Int.MAX_VALUE, Int.MAX_VALUE),
    HiRes(R.string.lossless_ceiling_hires, Int.MAX_VALUE, Int.MAX_VALUE),
    Cd(R.string.lossless_ceiling_cd, 16, 48_000),
}

internal data class QualityCeiling(val maxBits: Int = Int.MAX_VALUE, val maxRate: Int = Int.MAX_VALUE) {
    fun allows(audio: PreparedFlac): Boolean = this == Uncapped ||
        audio.info?.let { it.bits <= maxBits && it.rate <= maxRate } == true

    companion object {
        val Uncapped = QualityCeiling()
        val Cd = QualityCeiling(16, 48_000)
    }
}

enum class SourceHealthState { Idle, Healthy, Cooldown, Skipped }

data class SourceHealthSnapshot(
    val key: String,
    val name: String,
    val state: SourceHealthState = SourceHealthState.Idle,
    val lastLatencyMs: Long? = null,
    val failures: Int = 0,
    val resumeAtMs: Long = 0L,
    val lastHitAtMs: Long = 0L,
    val detail: String? = null,
)

internal interface FlacProvider {
    val hasCatalogue: Boolean get() = false
    suspend fun selectedAac(target: Recording, pick: MatchChoice): PreparedFlac? = null
    suspend fun browse(query: String, target: Recording): List<CatalogueRow> = emptyList()
    val name: String
    val lookupTimeoutMs: Long get() = 8_000
    val tier: Int get() = 3
    val priority: Int get() = 0
    val explicitRank: Int? get() = null
    val key: String get() = name
    val usable: Boolean get() = true
    val skipReason: String? get() = null
    fun remembers(target: Recording): Boolean = false
    suspend fun lookup(song: MediaMetadata, allowed: () -> Boolean): PreparedFlac?
    suspend fun lookup(song: MediaMetadata, allowed: () -> Boolean, ceiling: QualityCeiling): PreparedFlac? =
        lookup(song, allowed)
}

internal data class SearchResult(
    val status: FlacStatus,
    val audio: PreparedFlac? = null,
    val skippedSources: List<String> = emptyList(),
)

internal class FlacSearch(
    providers: List<FlacProvider> = listOf(ArchiveSource(), CommonsSource()),
    private val now: () -> Long = { System.nanoTime() / 1_000_000 },
    private val staggerMs: Long = 100,
    private val backoffMs: Long = 250,
    private val missRoot: java.io.File? = null,
    private val priorityHeadStartMs: Long = 400,
    private val qualityGraceMs: Long = 900,
    private val priorityGraceMs: Long = 800,
    private val pinnedGraceMs: Long = 2_500,
    private val desk: MatchDesk? = null,
    @Volatile var selectionMode: LosslessSelectionMode = LosslessSelectionMode.StrictPriority,
) {
    private class Health(val source: FlacProvider) {
        var failures = 0
        var resumeAt = 0L
        var latency = 0L
        var lastLatencyMs: Long? = null
        var lastHitAtMs = 0L
        var lastError: String? = null
    }

    private val health = providers.map(::Health)
    val healthSnapshots = MutableStateFlow<Map<String, SourceHealthSnapshot>>(emptyMap())

    private val misses = object : LinkedHashMap<Pair<String, Recording>, Long>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Pair<String, Recording>, Long>) = size > 256
    }

    init {
        publishHealth()
    }

    private fun cached(source: FlacProvider, target: Recording): Boolean {
        val expiry = synchronized(misses) { misses[source.key to target] }
        if (expiry != null) return now() < expiry
        return missRoot != null && misses(missRoot, source).read(target) == "miss"
    }

    private fun misses(root: java.io.File, source: FlacProvider) =
        VerifiedRecordings(java.io.File(root, source.key), VerifiedRecordings.KEEP_MISS_MS)

    private fun remember(source: FlacProvider, target: Recording, miss: Boolean) {
        synchronized(misses) {
            if (miss) misses[source.key to target] = now() + VerifiedRecordings.KEEP_MISS_MS else misses.remove(source.key to target)
        }
        if (missRoot != null) misses(missRoot, source).write(target, if (miss) "miss" else null)
    }

    @Synchronized
    fun resetHealth(key: String? = null) {
        health.filter { key == null || it.source.key == key }.forEach {
            it.failures = 0
            it.resumeAt = 0L
            it.latency = 0L
            it.lastError = null
        }
        synchronized(misses) {
            if (key == null) misses.clear() else misses.keys.removeAll { it.first == key }
        }
        missRoot?.let { root ->
            if (key == null) {
                runCatching { root.listFiles()?.forEach { it.deleteRecursively() } }
            } else {
                runCatching { java.io.File(root, key).deleteRecursively() }
            }
        }
        publishHealth()
    }

    @Synchronized
    private fun publishHealth() {
        val ts = now()
        healthSnapshots.value = health.associate { h ->
            val skip = h.source.skipReason
            val state = when {
                skip != null -> SourceHealthState.Skipped
                h.resumeAt > ts -> SourceHealthState.Cooldown
                h.lastHitAtMs > 0L || (h.lastLatencyMs != null && h.failures == 0) -> SourceHealthState.Healthy
                else -> SourceHealthState.Idle
            }
            val detail = skip ?: h.lastError
            h.source.key to SourceHealthSnapshot(
                key = h.source.key,
                name = h.source.name,
                state = state,
                lastLatencyMs = h.lastLatencyMs,
                failures = h.failures,
                resumeAtMs = if (h.resumeAt > ts) h.resumeAt - ts else 0L,
                lastHitAtMs = h.lastHitAtMs,
                detail = detail,
            )
        }
    }

    @Synchronized
    private fun ranked(force: Boolean): List<FlacProvider> {
        val useExplicit = health.any { it.source.explicitRank != null }
        val eligible = health.filter { force || it.resumeAt <= now() }
        val sorted = if (useExplicit) {
            eligible.sortedWith(
                compareBy(
                    { it.source.explicitRank ?: Int.MAX_VALUE },
                    { if (it.source.tier == 0) 0 else 1 },
                    { it.source.tier },
                    { it.source.priority },
                    { it.failures * 20_000L + it.latency },
                ),
            )
        } else {
            eligible.sortedWith(compareBy({ it.source.tier }, { it.source.priority }, { it.failures * 20_000L + it.latency }))
        }
        return sorted.map { it.source }
    }

    @Synchronized
    private fun record(source: FlacProvider, status: FlacStatus, elapsed: Long, errorNote: String? = null) {
        val h = health.first { it.source === source }
        if (status == FlacStatus.Ready || status == FlacStatus.NoMatch) {
            h.failures = 0
            h.resumeAt = 0L
            h.lastLatencyMs = elapsed.coerceAtLeast(1L)
            h.lastError = null
            if (status == FlacStatus.Ready) {
                h.lastHitAtMs = now()
                h.latency = elapsed.coerceAtMost(18_000) - 19_000
            }
        } else {
            h.latency = 0
            h.failures++
            h.lastError = errorNote ?: status.name
            if (h.failures >= 2) h.resumeAt = now() + 30_000L * (h.failures - 1).coerceAtMost(4)
        }
        publishHealth()
    }

    suspend fun find(
        song: MediaMetadata,
        allowed: () -> Boolean,
        force: Boolean,
        ceiling: QualityCeiling = QualityCeiling.Uncapped,
        progress: (FlacStatus, String) -> Unit,
    ): SearchResult = coroutineScope {
        val target = Recording.of(song)
        val skippedLabels = health.mapNotNull { h ->
            h.source.skipReason?.let { reason -> "${h.source.name} ($reason)" }
        }
        publishHealth()
        val healthy = ranked(force)
        val selection = desk?.choice(song.id)
        if (selection?.aac == true) return@coroutineScope SearchResult(FlacStatus.NoMatch)
        val preferred = selection?.source
        val available = healthy.filter { it.usable && (preferred == null || preferred == it.key) }
        val usableCount = health.count { it.source.usable }
        if (health.isEmpty()) return@coroutineScope SearchResult(FlacStatus.NoSources, skippedSources = skippedLabels)
        if (healthy.isEmpty()) return@coroutineScope SearchResult(FlacStatus.Busy, skippedSources = skippedLabels)
        if (available.isEmpty()) return@coroutineScope SearchResult(FlacStatus.NoSources, skippedSources = skippedLabels)
        val sources = available.filterNot { !force && preferred == null && cached(it, target) }
        if (sources.isEmpty() && available.size == usableCount) {
            return@coroutineScope SearchResult(FlacStatus.NoMatch, skippedSources = skippedLabels)
        }
        if (sources.isEmpty()) return@coroutineScope SearchResult(FlacStatus.Busy, skippedSources = skippedLabels)

        val mode = selectionMode
        val effectiveStagger = if (mode == LosslessSelectionMode.Fastest) minOf(staggerMs, 150L) else staggerMs
        val events = Channel<Pair<FlacProvider, SearchResult>>(Channel.UNLIMITED)
        val gates = sources.map { CompletableDeferred<Unit>() }
        val hasPinnedPriority = mode == LosslessSelectionMode.StrictPriority && sources.first().tier == 0
        val jobs = sources.mapIndexed { index, source ->
            launch {
                if (index > 0 && !source.remembers(target)) {
                    val baseDelay = effectiveStagger * index.coerceAtMost(5)
                    val waitMs = if (hasPinnedPriority && source.tier > 0) priorityHeadStartMs + baseDelay else baseDelay
                    withTimeoutOrNull(waitMs) { gates[index].await() }
                }
                val deadline = now() + source.lookupTimeoutMs
                for (attempt in 0..1) {
                    if (!allowed()) {
                        events.send(source to SearchResult(FlacStatus.Unavailable))
                        break
                    }
                    progress(if (attempt == 0) FlacStatus.Searching else FlacStatus.Retrying, source.name)
                    val start = now()
                    var skipHealthPenalty = false
                    var errorNote: String? = null
                    val result = try {
                        withTimeoutOrNull(deadline - now()) {
                            val audio = source.lookup(song, allowed, ceiling)
                            if (audio != null && !ceiling.allows(audio)) {
                                throw QualityAboveCeiling(audio.info ?: throw InvalidFlac())
                            }
                            when {
                                !allowed() -> SearchResult(FlacStatus.Unavailable)
                                audio != null -> SearchResult(FlacStatus.Ready, audio)
                                else -> SearchResult(FlacStatus.NoMatch)
                            }
                        } ?: SearchResult(FlacStatus.Timeout)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: QualityAboveCeiling) {
                        skipHealthPenalty = true
                        errorNote = "Above quality ceiling (${e.info.bits}/${e.info.rate / 1000.0} kHz)"
                        SearchResult(FlacStatus.AboveCeiling)
                    } catch (_: AmbiguousRecording) {
                        skipHealthPenalty = true
                        errorNote = "Conflicting recordings. Choose a version manually."
                        SearchResult(FlacStatus.NoMatch)
                    } catch (_: InvalidFlac) {
                        skipHealthPenalty = true
                        SearchResult(FlacStatus.Invalid)
                    } catch (_: NoStream) {
                        skipHealthPenalty = true
                        SearchResult(FlacStatus.Unavailable)
                    } catch (_: InterruptedIOException) {
                        SearchResult(FlacStatus.Timeout)
                    } catch (e: Exception) {
                        errorNote = e.message?.take(60)
                        SearchResult(FlacStatus.Unavailable)
                    }
                    if (result.audio == null || mode == LosslessSelectionMode.BestQuality) {
                        gates.getOrNull(index + 1)?.complete(Unit)
                    }
                    if (allowed() && !skipHealthPenalty) {
                        record(source, result.status, now() - start, errorNote)
                        if (result.status == FlacStatus.NoMatch || result.audio != null) {
                            remember(source, target, result.status == FlacStatus.NoMatch)
                        }
                    }
                    if (attempt == 0 && !skipHealthPenalty && now() + backoffMs < deadline &&
                        result.status in listOf(FlacStatus.Timeout, FlacStatus.Unavailable)
                    ) {
                        delay(backoffMs)
                    } else {
                        events.send(source to result)
                        break
                    }
                }
            }
        }
        val completed = mutableMapOf<FlacProvider, SearchResult>()
        val winners = mutableListOf<Pair<FlacProvider, SearchResult>>()
        try {
            if (mode == LosslessSelectionMode.BestQuality && sources.size > 1) {
                var graceDeadline = Long.MAX_VALUE
                var received = 0
                while (received < sources.size) {
                    val remainingWait = if (winners.isEmpty()) Long.MAX_VALUE else (graceDeadline - now()).coerceAtLeast(0L)
                    val item = if (winners.isEmpty()) {
                        events.receive()
                    } else {
                        if (remainingWait == 0L) break
                        withTimeoutOrNull(remainingWait) { events.receive() } ?: break
                    }
                    received++
                    val (provider, result) = item
                    if (result.audio != null) {
                        if (winners.isEmpty()) graceDeadline = now() + qualityGraceMs
                        winners += provider to result
                    } else {
                        completed[provider] = result
                    }
                }
                if (winners.isNotEmpty()) {
                    if (uncertain(winners.mapNotNull { it.second.audio?.evidence })) {
                        return@coroutineScope SearchResult(FlacStatus.NoMatch, skippedSources = skippedLabels + "Conflicting recordings")
                    }
                    val best = winners.minWithOrNull(
                        compareBy<Pair<FlacProvider, SearchResult>> { it.second.audio?.evidence?.rank ?: 13 }
                            .thenByDescending { it.second.audio?.info?.qualityRank ?: 0L }
                    )!!.second
                    return@coroutineScope best.copy(skippedSources = skippedLabels)
                }
            } else {
                var graceDeadline = Long.MAX_VALUE
                while (completed.size < sources.size) {
                    val event = if (graceDeadline == Long.MAX_VALUE) events.receive()
                        else withTimeoutOrNull((graceDeadline - now()).coerceAtLeast(0L)) { events.receive() }
                    event?.let { (provider, result) -> completed[provider] = result }
                    if (mode == LosslessSelectionMode.Fastest && event?.second?.audio != null) {
                        return@coroutineScope event.second.copy(skippedSources = skippedLabels)
                    }
                    val winner = sources.firstOrNull { completed[it]?.audio != null } ?: continue
                    val waiting = sources.takeWhile { it !== winner }.filter { prior ->
                        prior !in completed && (prior.tier == 0 || prior.explicitRank != null || winner.explicitRank != null ||
                            prior.tier != winner.tier || prior.priority != winner.priority)
                    }
                    if (waiting.isEmpty() || event == null) {
                        if (uncertain(completed.values.mapNotNull { it.audio?.evidence })) {
                            return@coroutineScope SearchResult(FlacStatus.NoMatch, skippedSources = skippedLabels + "Conflicting recordings")
                        }
                        return@coroutineScope completed.getValue(winner).copy(skippedSources = skippedLabels)
                    }
                    val grace = if (waiting.any { it.tier == 0 }) maxOf(pinnedGraceMs, priorityGraceMs) else priorityGraceMs
                    graceDeadline = minOf(graceDeadline, now() + grace)
                }
            }
            val first = sources.firstOrNull { completed[it]?.status != FlacStatus.NoMatch }
            if (first == null && available.size < usableCount) {
                SearchResult(FlacStatus.Busy, skippedSources = skippedLabels)
            } else if (first == null) {
                SearchResult(FlacStatus.NoMatch, skippedSources = skippedLabels)
            } else {
                completed.getValue(first).copy(skippedSources = skippedLabels).also { progress(it.status, first.name) }
            }
        } finally {
            jobs.forEach { it.cancel() }
        }
    }
}
