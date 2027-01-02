package com.shiny.music.playback.lossless

import android.os.SystemClock
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.shiny.music.db.entities.Song
import kotlinx.coroutines.flow.Flow
import com.shiny.music.models.MediaMetadata
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

internal val PreferLossless = booleanPreferencesKey("preferLossless")
internal val OnlineLossless = booleanPreferencesKey("onlineLossless")
internal val AutoLossless = booleanPreferencesKey("autoLossless")
internal val MeteredLossless = booleanPreferencesKey("meteredLossless")
internal val LosslessSelectionModeKey = stringPreferencesKey("losslessSelectionMode")
internal val LosslessQualityCeilingKey = stringPreferencesKey("losslessQualityCeiling")
internal val BitPerfectUsbKey = booleanPreferencesKey("bitPerfectUsb")

internal interface LosslessCandidates {
    fun complete(track: MediaMetadata): MediaMetadata = track
    fun eligible(track: MediaMetadata): Boolean
    fun local(track: MediaMetadata): List<String>
    fun canStream(): Boolean
    fun remote(track: MediaMetadata): String?
    fun prepared(id: String): PreparedFlac? = null
    fun pending(id: String): Job? = null
    fun opening(id: String): Boolean = false
    fun report(id: String, status: FlacStatus) {}
}

internal class LosslessResolver(
    private val scope: CoroutineScope,
    private val localSongs: () -> Flow<List<Song>>,
    @Volatile private var search: FlacSearch,
    private val saved: (String) -> String? = { null },
    private val preloadAllowed: () -> Boolean = { true },
    private val activeTrack: (String) -> Boolean = { true },
    private val savedDuration: (String) -> Int? = { null },
    private val history: (() -> Flow<List<com.shiny.music.db.entities.RecognitionHistory>>)? = null,
    private val ceilingProvider: () -> QualityCeiling = { QualityCeiling.Uncapped },
    private val blocked: () -> FlacStatus?,
) : LosslessCandidates {
    @Volatile var enabled = false
        private set
    @Volatile var online = false
        private set
    @Volatile var metered = false
        private set
    @Volatile private var library = emptyMap<String, List<Pair<Recording, String>>>()
    private var watch: Job? = null
    @Volatile private var recordingCodes = emptyMap<String, String>()
    private class Lookup(val started: Long, val queued: Boolean) {
        var provider: String? = null
        var running = false
        var job: Job? = null
        var prepared: PreparedFlac? = null
        var openingSince = 0L
        val settled = Job()
    }
    @Volatile private var usualOpenMs = 0L
    val statuses = MutableStateFlow<Map<String, FlacStatus>>(emptyMap())
    val providerChanges = MutableStateFlow(0L)
    val healthSnapshots = MutableStateFlow<Map<String, SourceHealthSnapshot>>(emptyMap())
    private val skippedByTrack = mutableMapOf<String, List<String>>()

    fun skipped(id: String): List<String> = synchronized(this) { skippedByTrack[id].orEmpty() }

    @Synchronized
    fun resetSourceHealth(key: String? = null) {
        search.resetHealth(key)
        healthSnapshots.value = search.healthSnapshots.value
        failures.clear()
        lookups.values.forEach { it.job?.cancel() }
        lookups.clear()
        statuses.value = emptyMap()
        skippedByTrack.clear()
        providerChanges.value++
    }

    @Synchronized
    fun setSelectionMode(mode: LosslessSelectionMode, ceilingChanged: Boolean = false) {
        if (!ceilingChanged && search.selectionMode == mode) return
        search.selectionMode = mode
        replaceSearch(search)
    }

    @Synchronized
    override fun report(id: String, status: FlacStatus) {
        val updated = LinkedHashMap(statuses.value)
        updated.remove(id)
        updated[id] = status
        if (updated.size > 64) updated.remove(updated.keys.first())
        statuses.value = updated
    }
    private val lookups = linkedMapOf<String, Lookup>()
    private val knownDurations = android.util.LruCache<String, Int>(128)
    private val failures = mutableMapOf<String, Long>()
    private val queueSlot = Semaphore(2)
    private val activeSlot = Semaphore(1)

    @Synchronized
    fun replaceSearch(next: FlacSearch) {
        lookups.values.forEach { it.job?.cancel() }
        lookups.clear()
        statuses.value = emptyMap()
        skippedByTrack.clear()
        search = next
        healthSnapshots.value = next.healthSnapshots.value
        providerChanges.value++
    }

    @Synchronized
    fun provider(id: String) = lookups[id]?.provider

    @Synchronized
    fun retain(current: String?, upcoming: Set<String>) {
        val stale = lookups.filter { (id, entry) ->
            entry.loading() && id != current && id !in upcoming
        }
        for ((id, entry) in stale) {
            lookups.remove(id)
            entry.job?.cancel()
            statuses.value -= id
        }
    }

    @Synchronized
    fun recheck(track: MediaMetadata) {
        lookups.remove(track.id)?.job?.cancel()
        failures.remove(track.id)
        if (enabled && canStream()) warm(track, force = true)
    }

    @Synchronized
    fun retry(track: MediaMetadata) {
        if (!canStream() || statuses.value[track.id]?.canRetry != true) return
        if (statuses.value[track.id]?.canReuseMatch == true && prepared(track.id) != null) {
            report(track.id, FlacStatus.Ready)
            return
        }
        failures.remove(track.id)
        lookups.remove(track.id)?.job?.cancel()
        warm(track, force = true)
    }

    fun rememberDuration(track: MediaMetadata, durationMs: Long) {
        if (track.duration <= 0 && durationMs in 1000L..Int.MAX_VALUE.toLong()) {
            knownDurations.put(track.id, ((durationMs + 500) / 1000).toInt())
        }
    }

    override fun complete(track: MediaMetadata): MediaMetadata {
        val code = track.isrc ?: recordingCodes[track.id]
        val duration = track.duration.takeIf { it > 0 } ?: knownDurations.get(track.id)
            ?: savedDuration(track.id) ?: track.duration
        return if (code == track.isrc && duration == track.duration) track else track.copy(isrc = code, duration = duration)
    }

    @Synchronized
    fun configure(prefer: Boolean, network: Boolean, allowMetered: Boolean) {
        enabled = prefer
        online = prefer && network
        metered = allowMetered
        if (!online || blocked() != null) {
            statuses.value = emptyMap()
            lookups.values.forEach { it.job?.cancel() }
            lookups.clear()
        }
        if (!enabled) {
            watch?.cancel()
            watch = null
            library = emptyMap()
            recordingCodes = emptyMap()
        } else if (watch?.isActive != true) {
            watch = scope.launch {
                history?.let { read ->
                    launch {
                        read().catch { emit(emptyList()) }.collect { rows ->
                            recordingCodes = buildMap {
                                for (row in rows) {
                                    val id = row.youtubeVideoId ?: continue
                                    val code = row.isrc ?: continue
                                    putIfAbsent(id, code)
                                }
                            }
                        }
                    }
                }
                localSongs().distinctUntilChanged().catch { emit(emptyList()) }.collect { songs ->
                    library = songs.mapNotNull {
                        val artist = it.artists.joinToString(";") { a -> a.name }
                        Recording.of(it.song.title, artist, it.song.duration, it.song.albumName.orEmpty()) to it.song.id
                    }.groupBy { it.first.titleKey }
                }
            }
        }
    }

    @Synchronized
    fun reject(id: String) {
        failures[id] = SystemClock.elapsedRealtime() + 120_000
        lookups.remove(id)?.job?.cancel()
        report(id, FlacStatus.Interrupted)
    }

    @Synchronized
    override fun eligible(track: MediaMetadata): Boolean {
        failures.entries.removeAll { it.value <= SystemClock.elapsedRealtime() }
        return enabled && !track.isVideoSong && track.duration > 0 && track.id !in failures &&
            track.title.isNotBlank() && track.artists.any { it.name.isNotBlank() }
    }

    override fun local(track: MediaMetadata): List<String> =
        (listOfNotNull(saved(track.id)) + inLibrary(track)).distinct()

    fun inLibrary(track: MediaMetadata): List<String> {
        val target = Recording.of(track)
        return target.titleKeys.flatMap { library[it].orEmpty() }.mapNotNull { (row, uri) ->
            target.score(row)?.let { it to uri }
        }.sortedBy { it.first }.take(3).map { it.second }
    }

    override fun canStream() = online && blocked() == null

    fun status(track: MediaMetadata): FlacStatus = when {
        !enabled -> FlacStatus.Disabled
        track.isVideoSong -> FlacStatus.Video
        !eligible(track) -> statuses.value[track.id] ?: FlacStatus.Metadata
        !online -> FlacStatus.LocalOnly
        else -> blocked() ?: statuses.value[track.id] ?: FlacStatus.Searching
    }

    @Synchronized
    override fun prepared(id: String): PreparedFlac? = lookups[id]?.prepared?.takeIf { ceilingProvider().allows(it) }

    @Synchronized
    override fun pending(id: String): Job? = lookups[id]?.settled?.takeIf { it.isActive }

    @Synchronized
    override fun opening(id: String): Boolean {
        val entry = lookups[id] ?: return false
        return entry.settled.isActive && entry.openingSince > 0 && usualOpenMs <= WORTH_WAITING_MS
    }

    private fun noteOpen(entry: Lookup) = synchronized(this) {
        if (entry.openingSince == 0L) entry.openingSince = SystemClock.elapsedRealtime()
    }

    private fun settle(entry: Lookup) {
        if (entry.openingSince > 0) {
            val took = SystemClock.elapsedRealtime() - entry.openingSince
            usualOpenMs = if (usualOpenMs == 0L) took else (usualOpenMs + took) / 2
        }
        entry.settled.complete()
    }

    override fun remote(track: MediaMetadata): String? {
        if (activeTrack(track.id)) warm(track)
        else if (!preloadAllowed()) return null
        return prepared(track.id)?.url
    }

    @Synchronized
    fun warm(track: MediaMetadata, queued: Boolean = false, force: Boolean = false) {
        if (!eligible(track) || !canStream() || (queued && !preloadAllowed())) return
        val now = SystemClock.elapsedRealtime()
        val id = track.id
        val previous = lookups[id]
        if (previous != null) {
            if (previous.prepared != null && prepared(id) == null) {
                previous.job?.cancel()
                lookups.remove(id)
            } else if (previous.prepared != null) {
                if (statuses.value[id] == null) report(id, FlacStatus.Ready)
                return
            } else if (previous.loading()) {
                if (!previous.queued || queued || previous.running) return
                previous.job?.cancel()
            } else if (now - previous.started < 45_000 && statuses.value[id] != null) return
        }
        if (lookups.size >= 8) {
            val oldest = lookups.entries.firstOrNull { !it.value.loading() }?.key ?: lookups.keys.first()
            lookups.remove(oldest)?.job?.cancel()
            report(oldest, FlacStatus.Expired)
        }
        val entry = Lookup(now, queued)
        lookups[id] = entry
        report(id, FlacStatus.Searching)
        entry.job = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            suspend fun look(forced: Boolean) = (if (queued) queueSlot else activeSlot).withPermit {
                synchronized(this@LosslessResolver) { entry.running = true }
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO + MatchOpening { noteOpen(entry) }) {
                    search.find(track, { isActive && canStream() && (!queued || preloadAllowed()) }, forced, ceilingProvider()) { status, source ->
                        synchronized(this@LosslessResolver) {
                            if (isActive && lookups[id] === entry) {
                                entry.provider = source
                                report(id, status)
                                healthSnapshots.value = search.healthSnapshots.value
                                providerChanges.value++
                            }
                        }
                    }
                }
            }
            var result = look(force)
            for (wait in RETRY_WAITS_MS) {
                if (result.audio != null || !result.status.isPassing) break
                synchronized(this@LosslessResolver) {
                    if (!isActive || lookups[id] !== entry) return@launch
                    entry.running = false
                    healthSnapshots.value = search.healthSnapshots.value
                    report(id, result.status)
                    settle(entry)
                }
                delay(wait)
                if (!canStream()) break
                result = look(false)
            }
            synchronized(this@LosslessResolver) {
                if (queued && !preloadAllowed() && lookups[id] === entry) {
                    lookups.remove(id)
                    statuses.value -= id
                    return@launch
                }
                if (!isActive || lookups[id] !== entry) return@launch
                entry.prepared = result.audio
                entry.provider = result.audio?.provider ?: entry.provider.takeUnless { result.status == FlacStatus.NoMatch }
                if (result.skippedSources.isEmpty()) skippedByTrack.remove(id) else skippedByTrack[id] = result.skippedSources
                healthSnapshots.value = search.healthSnapshots.value
                report(id, result.status)
                settle(entry)
            }
            if (result.audio != null) {
                delay(600_000)
                synchronized(this@LosslessResolver) {
                    if (lookups[id] === entry) {
                        lookups.remove(id)
                        report(id, FlacStatus.Expired)
                    }
                }
            }
        }
        entry.job?.invokeOnCompletion { entry.settled.complete() }
    }

    private val FlacStatus.isPassing
        get() = this == FlacStatus.Timeout || this == FlacStatus.Unavailable || this == FlacStatus.Busy

    private companion object {
        val RETRY_WAITS_MS = longArrayOf(32_000, 95_000)
        const val WORTH_WAITING_MS = 400L
    }

    private fun Lookup.loading() = prepared == null && job?.isActive == true
}
