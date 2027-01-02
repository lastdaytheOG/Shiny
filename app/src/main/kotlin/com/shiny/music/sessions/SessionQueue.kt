package com.shiny.music.sessions

import com.shiny.music.db.entities.ListeningSession
import com.shiny.music.db.entities.ListeningSessionEntry
import com.shiny.music.db.entities.ListeningSessionSong
import com.shiny.music.models.MediaMetadata
import com.shiny.music.playback.queues.QueueBookmark
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

class SessionQueue(
    val songs: List<MediaMetadata>,
    val index: Int,
    val positionMs: Long,
    val shuffle: Boolean = false,
    val order: IntArray? = null,
    val repeatMode: Int = 0,
    val title: String? = null,
    val preShuffled: Boolean = false,
    val sourceSize: Int = 0,
    val autoplay: Set<String> = emptySet(),
    val bookmark: QueueBookmark? = null,
) {
    val isEmpty: Boolean get() = songs.isEmpty()

    fun at(index: Int, positionMs: Long) = SessionQueue(
        songs, index.coerceIn(0, songs.lastIndex.coerceAtLeast(0)), positionMs.coerceAtLeast(0L), shuffle, order, repeatMode,
        title, preShuffled, sourceSize, autoplay, bookmark,
    )

    fun keeping(wanted: (MediaMetadata) -> Boolean): SessionQueue {
        val moved = IntArray(songs.size) { -1 }
        val kept = ArrayList<MediaMetadata>(songs.size)
        songs.forEachIndexed { i, song ->
            if (wanted(song)) {
                moved[i] = kept.size
                kept += song
            }
        }
        if (kept.size == songs.size) return this
        val stays = moved.getOrElse(index) { -1 } >= 0
        val next = if (stays) moved[index] else followingSong(moved)
        return SessionQueue(
            songs = kept,
            index = next.coerceIn(0, kept.lastIndex.coerceAtLeast(0)),
            positionMs = if (stays) positionMs else 0L,
            shuffle = shuffle,
            order = order?.let { all -> all.map { moved[it] }.filter { it >= 0 }.toIntArray() },
            repeatMode = repeatMode,
            title = title,
            preShuffled = preShuffled,
            sourceSize = (0 until sourceSize.coerceAtMost(songs.size)).count { moved[it] >= 0 },
            autoplay = autoplay,
            bookmark = bookmark,
        )
    }

    private fun followingSong(moved: IntArray): Int {
        val path = order ?: IntArray(songs.size) { it }
        val from = path.indexOf(index)
        for (i in from + 1 until path.size) if (moved[path[i]] >= 0) return moved[path[i]]
        for (i in from - 1 downTo 0) if (moved[path[i]] >= 0) return moved[path[i]]
        return 0
    }
}

class StoredSession(
    val session: ListeningSession,
    val entries: List<ListeningSessionEntry>,
    val songs: Map<String, ListeningSessionSong>,
) {
    fun queue(): SessionQueue {
        val present = entries.filter { it.mediaId in songs }
        val index = present.indexOfFirst { it.entryId == session.currentEntryId }
        return SessionQueue(
            songs = present.map { songs.getValue(it.mediaId).toMetadata() },
            index = index.coerceAtLeast(0),
            positionMs = if (index >= 0) session.positionMs.coerceAtLeast(0L) else 0L,
            shuffle = session.shuffleEnabled,
            order = if (session.shuffleEnabled) playOrder(present) else null,
            repeatMode = session.repeatMode,
            title = session.title,
            preShuffled = session.preShuffled,
            sourceSize = session.sourceSize,
            autoplay = present.filter { it.autoplay }.mapTo(HashSet()) { it.mediaId },
            bookmark = bookmark,
        )
    }

    val bookmark: QueueBookmark?
        get() {
            val kind = session.sourceKind ?: return null
            val id = session.sourceId ?: return null
            val page = session.sourcePage ?: return null
            return QueueBookmark(kind, id, page)
        }
}

internal fun playOrder(entries: List<ListeningSessionEntry>): IntArray? {
    if (entries.isEmpty() || entries.any { it.playPosition == null }) return null
    val order = entries.indices.sortedBy { entries[it].playPosition }
    if (order.zipWithNext().any { (a, b) -> entries[a].playPosition == entries[b].playPosition }) return null
    return order.toIntArray()
}

internal fun sessionEntries(
    id: String,
    before: List<ListeningSessionEntry>,
    queue: SessionQueue,
    firstNew: Long = 0L,
): List<ListeningSessionEntry> {
    val known = HashMap<String, ArrayDeque<Long>>()
    var next = firstNew
    for (entry in before) {
        known.getOrPut(entry.mediaId) { ArrayDeque() }.addLast(entry.entryId)
        if (entry.entryId >= next) next = entry.entryId + 1
    }
    val place = queue.order?.takeIf { it.size == queue.songs.size }?.let { order ->
        IntArray(order.size).also { place -> order.forEachIndexed { at, index -> place[index] = at } }
    }
    return queue.songs.mapIndexed { i, song ->
        ListeningSessionEntry(
            sessionId = id,
            entryId = known[song.id]?.removeFirstOrNull() ?: next++,
            mediaId = song.id,
            queuePosition = i,
            playPosition = place?.get(i),
            autoplay = song.id in queue.autoplay,
        )
    }
}

class SessionChanges(
    val removed: List<Long>,
    val emptied: Boolean,
    val changed: List<ListeningSessionEntry>,
    val songs: List<ListeningSessionSong>,
)

internal class SessionSave(val entries: List<ListeningSessionEntry>, val state: ListeningSession, val changes: SessionChanges)

internal fun sessionSave(
    id: String,
    before: List<ListeningSessionEntry>,
    queue: SessionQueue,
    hidden: Set<Long>,
    known: List<MediaMetadata>,
    at: Long,
): SessionSave {
    val seen = if (hidden.isEmpty()) before else before.filter { it.entryId !in hidden }
    val shown = sessionEntries(id, seen, queue, firstNew = (before.maxOfOrNull { it.entryId } ?: -1L) + 1)
    val old = seen.mapTo(HashSet()) { it.entryId }
    val sameQueue = hidden.isNotEmpty() && (old.isEmpty() || shown.any { it.entryId in old })
    val after = if (sameQueue) withHidden(before, shown, hidden) else shown
    val state = sessionState(id, shown, queue, at)
    return SessionSave(
        entries = after,
        state = if (sameQueue) state.copy(sourceSize = sourceSizeWithHidden(queue.sourceSize, shown, after)) else state,
        changes = sessionChanges(before, after, queue.songs, known),
    )
}

private fun sourceSizeWithHidden(size: Int, shown: List<ListeningSessionEntry>, all: List<ListeningSessionEntry>): Int = when {
    size <= 0 -> size
    size >= shown.size -> all.size
    else -> all.indexOfFirst { it.entryId == shown[size - 1].entryId } + 1
}

private fun withHidden(before: List<ListeningSessionEntry>, shown: List<ListeningSessionEntry>, hidden: Set<Long>): List<ListeningSessionEntry> {
    val place = if (shown.isNotEmpty() && shown.all { it.playPosition != null }) {
        val played = if (before.all { it.playPosition != null }) before.sortedBy { it.playPosition } else before
        HashMap<Long, Int>().also { place ->
            woven(played, shown.sortedBy { it.playPosition }, hidden).forEachIndexed { at, entry -> place[entry.entryId] = at }
        }
    } else {
        null
    }
    return woven(before, shown, hidden).mapIndexed { at, entry -> entry.copy(queuePosition = at, playPosition = place?.get(entry.entryId)) }
}

private fun woven(before: List<ListeningSessionEntry>, shown: List<ListeningSessionEntry>, hidden: Set<Long>): List<ListeningSessionEntry> {
    val stays = shown.mapTo(HashSet()) { it.entryId }
    val following = HashMap<Long?, ArrayList<ListeningSessionEntry>>()
    var last: Long? = null
    for (entry in before) {
        if (entry.entryId in hidden) following.getOrPut(last) { ArrayList() } += entry
        else if (entry.entryId in stays) last = entry.entryId
    }
    return buildList(before.size + shown.size) {
        following[null]?.let(::addAll)
        for (entry in shown) {
            add(entry)
            following[entry.entryId]?.let(::addAll)
        }
    }
}

internal fun sessionChanges(
    before: List<ListeningSessionEntry>,
    after: List<ListeningSessionEntry>,
    songs: List<MediaMetadata>,
    known: List<MediaMetadata> = emptyList(),
): SessionChanges {
    val old = HashMap<Long, ListeningSessionEntry>(before.size * 2)
    before.associateByTo(old) { it.entryId }
    val stored = before.mapTo(HashSet()) { it.mediaId }
    val changed = ArrayList<ListeningSessionEntry>()
    val fresh = LinkedHashMap<String, ListeningSessionSong>()
    for (entry in after) if (old.remove(entry.entryId) != entry) changed += entry
    val last = HashMap<String, MediaMetadata>(known.size * 2)
    known.associateByTo(last) { it.id }
    for (song in songs) {
        if (song.id in fresh) continue
        val saved = last[song.id]
        val isNew = song.id !in stored
        if (isNew || (saved != null && saved !== song && saved != song && saved.toSessionSong() != song.toSessionSong())) fresh[song.id] = song.toSessionSong()
    }
    return SessionChanges(
        removed = old.keys.toList(),
        emptied = before.isNotEmpty() && old.size == before.size,
        changed = changed,
        songs = fresh.values.toList(),
    )
}

internal fun sessionState(id: String, entries: List<ListeningSessionEntry>, queue: SessionQueue, at: Long) = ListeningSession(
    id = id,
    title = queue.title,
    createdAt = at,
    updatedAt = at,
    lastAccessedAt = at,
    currentEntryId = entries.getOrNull(queue.index)?.entryId,
    positionMs = queue.positionMs,
    shuffleEnabled = queue.shuffle,
    repeatMode = queue.repeatMode,
    preShuffled = queue.preShuffled,
    sourceSize = queue.sourceSize,
    sourceKind = queue.bookmark?.kind,
    sourceId = queue.bookmark?.id,
    sourcePage = queue.bookmark?.page,
)

@Serializable
private data class SavedArtist(val id: String? = null, val name: String)

private val json = Json { ignoreUnknownKeys = true }

fun MediaMetadata.toSessionSong() = ListeningSessionSong(
    mediaId = id,
    title = title,
    artists = json.encodeToString(artists.map { SavedArtist(it.id, it.name) }),
    duration = duration,
    thumbnailUrl = thumbnailUrl,
    albumId = album?.id,
    albumTitle = album?.title,
    setVideoId = setVideoId,
    musicVideoType = musicVideoType,
    explicit = explicit,
    isrc = isrc,
)

fun sessionArtists(saved: String?): List<MediaMetadata.Artist> = saved?.let { text ->
    runCatching { json.decodeFromString<List<SavedArtist>>(text).map { MediaMetadata.Artist(it.id, it.name) } }.getOrNull()
}.orEmpty()

fun ListeningSessionSong.toMetadata() = MediaMetadata(
    id = mediaId,
    title = title,
    artists = sessionArtists(artists),
    duration = duration,
    thumbnailUrl = thumbnailUrl,
    album = albumId?.let { MediaMetadata.Album(it, albumTitle.orEmpty()) },
    setVideoId = setVideoId,
    musicVideoType = musicVideoType,
    explicit = explicit,
    isrc = isrc,
)
