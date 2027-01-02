package com.shiny.music.sessions

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import com.shiny.music.constants.ListeningSessionLimitKey
import com.shiny.music.extensions.metadata
import com.shiny.music.extensions.toMediaItem
import com.shiny.music.models.PersistPlayerState
import com.shiny.music.models.PersistQueue
import com.shiny.music.playback.MusicService
import com.shiny.music.playback.queues.Queue
import com.shiny.music.utils.dataStore
import com.shiny.music.utils.get
import com.shiny.music.utils.reportException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

class ServiceSessionHost(private val service: MusicService) : SessionHost {
    private val player get() = service.player

    override val empty get() = player.mediaItemCount == 0
    override val playing get() = service.musicWanted
    override val away get() = service.together.state.value.isGuest
    override val loading get() = service.queueLoading

    override fun blocked(): SessionNotice? = if (service.together.state.value.active) SessionNotice.Together else null

    override fun capture(): PreparedSession {
        val count = player.mediaItemCount
        val current = player.currentMediaItemIndex
        val length = player.duration.takeIf { it != C.TIME_UNSET }?.let { (it / 1_000L).toInt() } ?: 0
        val place = IntArray(count) { -1 }
        val items = ArrayList<MediaItem>(count)
        val songs = ArrayList<com.shiny.music.models.MediaMetadata>(count)
        for (i in 0 until count) {
            val item = player.getMediaItemAt(i)
            val song = item.metadata?.let { if (i == current && it.duration <= 0 && length > 0) it.copy(duration = length) else it } ?: continue
            place[i] = items.size
            items += item
            songs += song
        }
        val (index, position) = position()
        val shuffled = service.queueIsShuffled
        val order = if (shuffled) service.playOrderNow().map { place[it] }.filter { it >= 0 }.toIntArray() else null
        return PreparedSession(
            SessionQueue(
                songs = songs,
                index = index,
                positionMs = position,
                shuffle = shuffled,
                order = order?.takeIf { it.size == songs.size },
                repeatMode = player.repeatMode,
                title = service.queueName,
                preShuffled = service.queueKeepsItsOrder,
                sourceSize = service.sourceQueueSize,
                autoplay = service.autoplaySongs,
                bookmark = service.queueBookmark,
            ),
            items,
        )
    }

    override fun position(): Pair<Int, Long> {
        var index = 0
        for (i in 0 until player.currentMediaItemIndex.coerceAtMost(player.mediaItemCount)) {
            if (player.getMediaItemAt(i).metadata != null) index++
        }
        return index to if (player.playbackState == Player.STATE_ENDED) 0L else player.currentPosition.coerceAtLeast(0L)
    }

    override fun source(): Queue? {
        val queue = service.queueSource
        val place = service.queueBookmark ?: return queue
        return queue.takeIf { !service.queuePageLoading && it.bookmark == place }
    }

    override suspend fun offline(): Set<String>? {
        if (service.connectivityObserver.isCurrentlyConnected()) return null
        return withTimeoutOrNull(OFFLINE_WAIT_MS) { service.offlineAvailability.state.filterNotNull().first { it.ready } }?.ids
    }

    override suspend fun prepare(queue: SessionQueue): PreparedSession = withContext(Dispatchers.Default) {
        val hidden = queue.songs.filterNot(service::allowsSong).mapTo(HashSet()) { it.id }
        val wanted = if (hidden.isEmpty()) queue else queue.keeping { it.id !in hidden }
        PreparedSession(wanted, wanted.songs.map { it.toMediaItem() }, hidden)
    }

    override fun show(session: PreparedSession, source: Queue?, play: Boolean, load: Boolean) = service.showSession(session, source, play, load)
    override fun start(queue: Queue, title: String?) {
        service.playQueue(queue)
        if (service.queueTitle == null) service.queueTitle = title
    }
    override fun cancelLoad() = service.cancelQueueLoad()
    override fun play() = service.resumePlayback()
    override fun clear() = service.clearSession()

    private companion object {
        const val OFFLINE_WAIT_MS = 2_500L
    }
}

class ServiceSessions(private val service: MusicService) : Player.Listener {
    private val preferences = service.getSharedPreferences("listening_sessions", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var watched: Player? = null
    private var arriving: Job? = null

    val control = ListeningSessions(
        scope = scope,
        lastWrites = lastWrites,
        host = ServiceSessionHost(service),
        store = RoomSessionStore { service.database.sessionDao },
        limit = { withContext(Dispatchers.IO) { service.dataStore.get(ListeningSessionLimitKey, DEFAULT_SESSION_LIMIT) } },
        report = ::reportException,
        lock = lock,
    )

    init {
        scope.launch {
            control.active.filterNotNull().first()
            preferences.edit().putBoolean(USED, true).apply()
        }
    }

    fun watch(player: Player?) {
        watched?.removeListener(this)
        watched = player
        player?.addListener(this)
    }

    suspend fun restore(queue: PersistQueue?, state: PersistPlayerState?): Boolean {
        if (!withContext(Dispatchers.IO) { preferences.getBoolean(USED, false) }) return false
        return runCatching {
            control.restore(
                lastIds = queue?.items?.map { it.id },
                lastIndex = state?.currentMediaItemIndex ?: queue?.mediaItemIndex ?: 0,
                lastPositionMs = state?.currentPosition ?: queue?.position ?: 0L,
                lastSavedAt = state?.timestamp ?: 0L,
            )
        }.onFailure(::reportException).getOrDefault(false)
    }

    fun detach() {
        scope.launch {
            if (withContext(Dispatchers.IO) { preferences.getBoolean(USED, false) }) runCatching { control.detach() }.onFailure(::reportException)
        }
    }

    fun release() {
        control.release()
        watch(null)
    }

    fun queueStarting(fills: Boolean) {
        arriving?.cancel()
        arriving = null
        control.onQueueReplacing(fills)
    }

    fun queueArriving() {
        service.preview.giveWay()
        arriving?.cancel()
        control.onQueueReplacing(fills = false)
        arriving = scope.launch {
            delay(ARRIVAL_WAIT_MS)
            arriving = null
            control.onQueueReplaced(loaded = false)
        }
    }

    override fun onTimelineChanged(timeline: Timeline, reason: Int) {
        if (reason != Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) {
            if ((service.player.currentMediaItem?.metadata?.duration ?: 1) <= 0) control.changed(queue = true)
            return
        }
        arriving?.let {
            it.cancel()
            arriving = null
            control.onQueueReplaced(loaded = true)
            service.takeOverQueue()
        }
        control.changed(queue = true)
    }

    override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) = control.changed(queue = true)
    override fun onRepeatModeChanged(repeatMode: Int) = control.changed(queue = true)
    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = control.changed(queue = false)
    override fun onPlayerError(error: PlaybackException) = control.changed(queue = false)

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        if (!playWhenReady) control.changed(queue = false)
    }

    override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
        if (reason == Player.DISCONTINUITY_REASON_SEEK && newPosition.positionMs != C.TIME_UNSET) control.changed(queue = false)
    }

    private companion object {
        const val USED = "used"
        const val ARRIVAL_WAIT_MS = 10_000L
        val lock = Mutex()
        val lastWrites = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    }
}
