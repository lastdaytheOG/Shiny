package com.shiny.music.together

import android.content.Context
import android.os.SystemClock
import androidx.datastore.preferences.core.edit
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.exoplayer.ExoPlayer
import com.shiny.music.R
import com.shiny.music.constants.AccountNameKey
import com.shiny.music.constants.ListenTogetherUsernameKey
import com.shiny.music.constants.TogetherDeviceIdKey
import com.shiny.music.constants.TogetherLatencyKey
import com.shiny.music.constants.TogetherModeKey
import com.shiny.music.constants.TogetherResumeKey
import com.shiny.music.extensions.currentMetadata
import com.shiny.music.extensions.getCurrentQueueIndex
import com.shiny.music.extensions.getQueueWindows
import com.shiny.music.extensions.metadata
import com.shiny.music.extensions.toMediaItem
import com.shiny.music.models.MediaMetadata
import com.shiny.music.playback.PlaybackGate
import com.shiny.music.playback.PlayerConnection
import com.shiny.music.playback.QueueEdit
import com.shiny.music.playback.TransportAction
import com.shiny.music.playback.queues.ListQueue
import com.shiny.music.playback.queues.Queue
import com.shiny.music.utils.dataStore
import com.shiny.music.utils.get
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

/**
 * Listen Together, the engine.
 *
 * The host's phone conducts: whatever it plays is published to the room as a position at a
 * moment of server time, together with the upcoming songs and who added them. A guest either
 * plays along on their own phone — loading the same song and holding it within a few tens of
 * milliseconds of the host by bending the playback speed — or keeps their phone as a remote
 * while the host's speaker plays. Picking a song as a guest adds it to the shared queue; the
 * host's phone puts it in its player, credited to whoever added it.
 */
@Singleton
class TogetherSession @Inject constructor(
    @ApplicationContext private val context: Context,
) : PlaybackGate {

    enum class Phase { Idle, Starting, Joining, Waiting, Live }

    enum class Ending { Left, HostEnded, Removed, Blocked, Declined, Full, NoSession, Unreachable }

    data class State(
        val phase: Phase = Phase.Idle,
        val code: String? = null,
        val room: TogetherRoom? = null,
        val meId: String? = null,
        /** Live, but the connection dropped and is coming back. */
        val reconnecting: Boolean = false,
        /** While waiting to be let in: the host's name. */
        val waitingFor: String? = null,
        /** Why the last session attempt or session ended, for the lobby to say. */
        val ending: Ending? = null,
        /** When [ending] happened, so the lobby tells each failure once. */
        val endedAt: Long = 0L,
        val mode: String = MODE_PHONE,
        /** A guest who paused on their own phone; the room plays on without them. */
        val locallyPaused: Boolean = false,
        /** How far this phone is from the room (following guests only). */
        val driftMs: Long? = null,
        val unreadChat: Int = 0,
        val inviteUrl: String? = null,
        val pickedBy: String? = null,
    ) {
        val isLive: Boolean get() = phase == Phase.Live && room != null
        val isHost: Boolean get() = isLive && room?.hostId == meId
        val isGuest: Boolean get() = isLive && room?.hostId != meId
        val me: TogetherMember? get() = room?.members?.firstOrNull { it.id == meId }
        val host: TogetherMember? get() = room?.members?.firstOrNull { it.id == room.hostId }
        val listeners: Int get() = room?.members?.count { it.connected } ?: 0
        val canControl: Boolean get() = isHost || (isGuest && room?.settings?.guestsCanControl == true)
        val canAdd: Boolean get() = isHost || (isGuest && room?.settings?.guestsCanAdd == true)

        /** This phone plays the room's music. */
        val following: Boolean get() = isGuest && mode == MODE_PHONE

        /** In, or on the way in. */
        val active: Boolean get() = phase != Phase.Idle
    }

    private val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
    private val http = TogetherSocket.httpClient()
    private val api = TogetherApi(http)
    val clock = TogetherClock()
    private val socket = TogetherSocket(http, scope, clock)

    private val _state = MutableStateFlow(State(mode = MODE_PHONE))
    val state: StateFlow<State> = _state.asStateFlow()

    @Volatile private var prefsLoaded = false
    @Volatile private var cachedLatencyMs: Long = 0L
    @Volatile private var cachedMode: String = MODE_PHONE
    @Volatile private var cachedUsername: String = ""
    @Volatile private var cachedDeviceId: String = ""
    @Volatile private var cachedAccountName: String = ""
    @Volatile private var cachedResume: String = ""
    @Volatile private var cachedDeviceFallbackName: String? = null

    private val _reactions = MutableSharedFlow<TogetherReaction>(extraBufferCapacity = 64)
    val reactions: SharedFlow<TogetherReaction> = _reactions

    /** Short things to tell the person: "Ana added Espresso", "You're the host now". */
    private val _notices = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val notices: SharedFlow<String> = _notices

    private var playerConnection: PlayerConnection? = null
    private var playerFlowJob: Job? = null
    @Volatile private var listenedPlayer: Player? = null
    private var token: String? = null
    private var hostKey: String? = null
    private var base: String? = null
    private var joinFailures = 0

    private val attribution = HashMap<String, TogetherPerson>()
    private val credits = HashMap<String, String>()
    private var carriedPicks: List<MediaItem> = emptyList()
    private var carriedAt = 0L
    private val outbox = ArrayDeque<JsonObject>()
    private val quietEchoes = HashMap<String, Long>()
    private val guestAdds = LinkedHashMap<String, MutableList<String>>()
    private var guestAddsJob: Job? = null

    private class OwnQueue(val items: List<MediaItem>, val index: Int, val positionMs: Long, val title: String?)

    private var ownQueue: OwnQueue? = null
    private var followJob: Job? = null
    private var follower: TogetherFollower? = null
    private var wantPlaying = false
    private var expectedSeekMs = C.TIME_UNSET
    private var savedParameters: PlaybackParameters? = null
    private var savedSkipSilence: Boolean? = null
    private var savedRepeat: Int? = null
    private var savedShuffle: Boolean? = null
    private var failedTrackId: String? = null
    private var localNoticeFor: String? = null

    // Hosting
    private var publishPlaybackJob: Job? = null
    private var stalledBufferingJob: Job? = null
    @Volatile private var publishBufferingTrue = false
    private var publishQueueJob: Job? = null
    private var heartbeatJob: Job? = null
    private var lastPublishedQueue: List<Pair<String, String?>>? = null
    private var resumeSavedAt = 0L
    private var networkCallback: android.net.ConnectivityManager.NetworkCallback? = null

    private var reactionKey = 0L
    var chatOpen = false
        set(value) {
            field = value
            if (value) _state.update { it.copy(unreadChat = 0) }
        }

    val notifications = TogetherNotifications(context)

    init {
        scope.launch { socket.events.collect(::onSocketEvent) }
        scope.launch {
            context.dataStore.data.collect { prefs ->
                val mode = prefs[TogetherModeKey]?.takeIf { it == MODE_REMOTE } ?: MODE_PHONE
                cachedLatencyMs = (prefs[TogetherLatencyKey] ?: 0).toLong()
                cachedMode = mode
                cachedUsername = prefs[ListenTogetherUsernameKey].orEmpty()
                cachedDeviceId = prefs[TogetherDeviceIdKey].orEmpty()
                cachedAccountName = prefs[AccountNameKey].orEmpty()
                cachedResume = prefs[TogetherResumeKey].orEmpty()
                if (!prefsLoaded) {
                    prefsLoaded = true
                    if (_state.value.phase == Phase.Idle && _state.value.mode != mode) {
                        _state.update { if (it.phase == Phase.Idle) it.copy(mode = mode) else it }
                    }
                }
            }
        }
    }

    val serverConfigured: Boolean get() = TogetherServer.base(context) != null

    val displayName: String
        get() = (if (prefsLoaded) cachedUsername else context.dataStore.get(ListenTogetherUsernameKey, ""))
            .trim()
            .ifEmpty { defaultName() }

    /** Invites live on Shiny's site (shinymusic.in/j/CODE), whichever server runs the session. */
    fun inviteUrl(code: String): String = com.shiny.music.social.ShinyLinks.room(code)

    /** Starts a session with whatever is playing now. */
    fun start() {
        if (_state.value.active) return
        val server = TogetherServer.base(context) ?: return fail(Ending.Unreachable)
        base = server
        token = null
        joinFailures = 0
        _state.value = State(phase = Phase.Starting, mode = MODE_PHONE)
        scope.launch {
            runCatching { api.create(server) }
                .onSuccess { created ->
                    hostKey = created.hostKey
                    _state.update { it.copy(code = created.code, inviteUrl = inviteUrl(created.code)) }
                    connect(server, created.code)
                }
                .onFailure {
                    Timber.tag(TAG).w(it, "create failed")
                    fail(Ending.Unreachable)
                }
        }
    }

    /** Joins by code (any case, spaces and dashes ignored). */
    fun join(rawCode: String, resumeToken: String? = null) {
        val code = normalizeCode(rawCode) ?: return fail(Ending.NoSession)
        val current = _state.value
        if (current.active && current.code == code) return
        if (current.active) leave()
        val server = TogetherServer.base(context) ?: return fail(Ending.Unreachable)
        base = server
        hostKey = null
        token = resumeToken
        joinFailures = 0
        _state.value = State(
            phase = Phase.Joining,
            code = code,
            mode = savedMode(),
            inviteUrl = inviteUrl(code),
        )
        connect(server, code)
    }

    suspend fun preview(rawCode: String): TogetherPreview? {
        val code = normalizeCode(rawCode) ?: return null
        val server = TogetherServer.base(context) ?: return null
        return runCatching { api.preview(server, code) }.getOrNull()
    }

    /** Leaves; the room carries on without you (and hands itself on if you hosted). */
    fun leave() {
        if (!_state.value.active) return
        send("leave")
        finish(Ending.Left)
    }

    /** Ends the session for everyone. Host only. */
    fun end() {
        if (!_state.value.isHost) return
        send("end")
        finish(Ending.Left)
    }

    fun cancelJoin() {
        if (_state.value.phase == Phase.Live) return
        finish(null)
    }

    fun setMode(mode: String) {
        if (mode != MODE_PHONE && mode != MODE_REMOTE) return
        cachedMode = mode
        scope.launch(Dispatchers.IO) { context.dataStore.edit { it[TogetherModeKey] = mode } }
        val was = _state.value
        _state.update { it.copy(mode = mode, locallyPaused = false) }
        if (was.isLive) send("mode") { put("mode", mode) }
        if (was.isGuest) {
            if (mode == MODE_PHONE) startFollowing() else stopFollowing(pause = true)
        }
    }

    fun rename(name: String) {
        val clean = name.trim().take(24)
        cachedUsername = clean
        scope.launch(Dispatchers.IO) { context.dataStore.edit { it[ListenTogetherUsernameKey] = clean } }
        if (_state.value.isLive && clean.isNotEmpty()) send("rename") { put("name", clean) }
    }

    fun add(songs: List<MediaMetadata>, next: Boolean) {
        val st = _state.value
        if (!st.isLive || songs.isEmpty()) return
        if (!st.canAdd) {
            notice(context.getString(R.string.together_notice_adding_off))
            return
        }
        if (st.isHost) {
            val me = TogetherPerson(id = st.meId, name = st.me?.name ?: displayName)
            place(songs.map { it.copy(suggestedBy = me.name).toMediaItem() }, next, me)
            notice(addedNotice(songs, next))
            return
        }
        val shareable = songs.filter { isShareable(it.id) }.take(MaxGuestAdd)
        if (shareable.isEmpty()) {
            notice(context.getString(R.string.together_notice_only_here))
            return
        }
        if (shareable.size > 1) {
            val until = SystemClock.elapsedRealtime() + 20_000
            shareable.forEach { quietEchoes[it.id] = until }
            notice(addedNotice(shareable, next))
        }
        (if (next) shareable.asReversed() else shareable).forEach { song ->
            sendOrKeep("add") {
                put("track", song.toTogetherTrack().toJson())
                put("next", next)
            }
        }
    }

    private fun addedNotice(songs: List<MediaMetadata>, next: Boolean): String =
        if (songs.size == 1) context.getString(if (next) R.string.together_notice_added_next else R.string.together_notice_added, songs.first().title)
        else context.getString(R.string.together_notice_added_many, songs.size)

    /**
     * Plays [song] for the whole room now, for the host or a guest the host lets drive. What
     * was playing stays behind it and Up Next keeps its order; the song is credited like any
     * other pick. Anyone else can only put it next.
     */
    fun playNow(song: MediaMetadata) {
        val st = _state.value
        if (!st.isLive) return
        if (!st.canControl) {
            add(listOf(song), next = true)
            return
        }
        if (!st.isHost && !isShareable(song.id)) {
            notice(context.getString(R.string.together_notice_only_here))
            return
        }
        if (st.isHost) {
            val player = playerConnection?.player ?: return
            val me = TogetherPerson(id = st.meId, name = st.me?.name ?: displayName)
            val empty = player.mediaItemCount == 0
            place(listOf(song.copy(suggestedBy = me.name).toMediaItem()), next = true, by = me)
            if (!empty) applyControl("next", null)
            notice(context.getString(R.string.together_notice_playing, song.title))
            publishQueueSoon()
            return
        }
        // A guest who drives: the song goes in next, then the room skips to it. The server
        // hands both to the host in the order they were sent (the add is stored first, and
        // a Durable Object takes no new message while it stores), so the skip lands on it.
        if (!st.canAdd) {
            notice(context.getString(R.string.together_notice_adding_off))
            return
        }
        playingNowId = song.id
        add(listOf(song), next = true)
        control("next")
    }

    /** A guest's play-now pick, so its "added" echo says it is playing rather than next. */
    private var playingNowId: String? = null

    fun remove(item: TogetherQueueItem) = sendOrKeep("remove") { put("uid", item.uid) }

    fun vote(trackId: String, on: Boolean) = sendOrKeep("vote") {
        put("trackId", trackId)
        put("on", on)
    }

    fun voteSkip(on: Boolean = true) = send("skip") { put("on", on) }

    fun react(emoji: String) {
        if (emoji !in TogetherReactions) return
        send("react") { put("emoji", emoji) }
    }

    fun chat(text: String, replyTo: TogetherChatMessage? = null) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        sendOrKeep("chat") {
            put("text", clean.take(500))
            if (replyTo != null) put("replyTo", buildJsonObject {
                put("id", replyTo.id)
                put("name", replyTo.from.name)
                put("text", replyTo.text.take(140))
            })
        }
    }

    /** Room-wide transport, for the host or a guest the host lets drive. */
    fun control(action: String, positionMs: Long? = null) {
        val st = _state.value
        if (!st.isLive) return
        if (st.isHost) {
            applyControl(action, positionMs)
            return
        }
        if (!st.canControl) {
            notice(context.getString(R.string.together_notice_host_controls))
            return
        }
        send("control") {
            put("action", action)
            if (positionMs != null) put("positionMs", positionMs)
        }
    }

    /** A following guest who paused on their own jumps back to where the room is. */
    fun catchUp() {
        _state.update { it.copy(locallyPaused = false) }
        refollow(justStarted = true)
    }

    fun approve(id: String) {
        send("approve") { put("id", id) }
        notifications.cancelRequest(id)
    }

    fun deny(id: String, block: Boolean = false) {
        send("deny") {
            put("id", id)
            put("block", block)
        }
        notifications.cancelRequest(id)
    }

    fun removeMember(id: String, block: Boolean) = send("kick") {
        put("id", id)
        put("block", block)
    }

    fun makeHost(id: String) = send("host") { put("id", id) }

    fun updateSettings(
        approval: String? = null,
        guestsCanAdd: Boolean? = null,
        guestsCanControl: Boolean? = null,
        votesReorder: Boolean? = null,
    ) = send("settings") {
        approval?.let { put("approval", it) }
        guestsCanAdd?.let { put("guestsCanAdd", it) }
        guestsCanControl?.let { put("guestsCanControl", it) }
        votesReorder?.let { put("votesReorder", it) }
    }

    /** The activity's player connection, or null when it goes away. */
    fun attach(connection: PlayerConnection?) {
        if (playerConnection === connection) return
        playerFlowJob?.cancel()
        playerFlowJob = null
        detachPlayerListeners()
        playerConnection?.let { old ->
            if (old.gate === this) old.gate = null
        }
        playerConnection = connection
        if (connection == null) return
        connection.gate = this
        playerFlowJob = scope.launch {
            connection.service.playerFlow.collect { newPlayer ->
                if (newPlayer == null || newPlayer === listenedPlayer) return@collect
                val st = _state.value
                if (st.isHost) becomeHost(announce = false)
                else if (st.following) startFollowing()
            }
        }
        val st = _state.value
        if (st.isHost) becomeHost(announce = false)
        else if (st.following) startFollowing()
        if (st.active) socket.wake() else resumeIfRecent()
    }

    fun onQueueReplacing(player: Player) {
        if (!_state.value.isHost || player.mediaItemCount == 0) return
        val picks = upcoming(player).map { it.mediaItem }.filter { it.isPick() }
        carriedPicks = (carriedPicks + picks).distinctBy { it.mediaId }
        carriedAt = SystemClock.elapsedRealtime()
    }

    fun onQueueReplaced() {
        val picks = carriedPicks
        carriedPicks = emptyList()
        if (!_state.value.isHost) return
        val player = playerConnection?.player ?: return
        val now = player.currentMediaItem?.mediaId
        val back = picks.filter { it.mediaId != now }
        if (back.isNotEmpty() && player.mediaItemCount > 0) {
            val ids = back.mapTo(HashSet()) { it.mediaId }
            removeUpcoming(player, upcoming(player).indices.filter { upcoming(player)[it].mediaItem.mediaId in ids })
            playerConnection?.service?.addSessionPicks(back, 0)
        }
        publishQueueSoon()
    }

    private fun MediaItem.isPick() = mediaId in attribution || metadata?.suggestedBy != null

    private fun upcoming(player: Player): List<Timeline.Window> =
        player.getQueueWindows().drop(player.getCurrentQueueIndex() + 1)

    private fun removeUpcoming(player: Player, slots: List<Int>) {
        if (slots.isEmpty()) return
        val windows = upcoming(player)
        slots.map { windows[it].firstPeriodIndex }.sortedDescending().forEach(player::removeMediaItem)
    }

    /** True while this phone follows the room, so the service's own queue top-ups stay out. */
    val isFollowing: Boolean get() = _state.value.following

    fun shouldSkipOnError(): Boolean = !_state.value.following

    fun onGuestTrackFailed(mediaId: String?) {
        if (!_state.value.following || mediaId == null) return
        if (mediaId == _state.value.room?.playback?.track?.id) {
            failedTrackId = mediaId
            refollow(justStarted = false)
        }
    }

    override val inSession: Boolean get() = _state.value.active

    override fun interceptPlay(queue: Queue): Boolean {
        if (!_state.value.isGuest) return false
        scope.launch {
            val song = queue.preloadItem ?: runCatching {
                withContext(Dispatchers.IO) { queue.getInitialStatus() }
            }.getOrNull()?.let { status -> status.items.getOrNull(status.mediaItemIndex)?.metadata }
            if (song == null) return@launch
            if (_state.value.canControl) playNow(song) else add(listOf(song), next = false)
        }
        return true
    }

    override fun interceptEnqueue(items: List<MediaItem>, next: Boolean): Boolean {
        val st = _state.value
        if (!st.isLive) return false
        val songs = items.mapNotNull { it.metadata }
        if (st.isHost) {
            val me = TogetherPerson(id = st.meId, name = st.me?.name ?: displayName)
            place(songs.map { it.copy(suggestedBy = me.name).toMediaItem() }, next, me)
        } else {
            add(songs, next)
        }
        return true
    }

    override fun interceptQueueEdit(edit: QueueEdit): Boolean {
        val st = _state.value
        if (!st.following) return false
        val player = playerConnection?.player ?: return true
        fun song(index: Int) = index.takeIf { it in 0 until player.mediaItemCount }?.let { player.getMediaItemAt(it) }
        when (edit) {
            is QueueEdit.Play -> {
                if (edit.index == player.currentMediaItemIndex) return true
                if (st.canControl) song(edit.index)?.metadata?.let(::playNow)
                else notice(context.getString(R.string.together_notice_vote_skip))
            }
            is QueueEdit.PlayNext -> song(edit.index)?.metadata?.let { add(listOf(it), next = true) }
            is QueueEdit.Remove -> {
                val id = song(edit.index)?.mediaId ?: return true
                val copies = st.room?.queue.orEmpty().filter { it.track.id == id }
                val item = copies.firstOrNull { it.addedBy?.id != null && it.addedBy.id == st.meId } ?: copies.firstOrNull() ?: return true
                if (item.addedBy?.id != null && item.addedBy.id == st.meId) remove(item)
                else notice(context.getString(R.string.together_notice_not_yours))
            }
            is QueueEdit.Move, QueueEdit.Clear -> notice(context.getString(R.string.together_notice_host_queue))
        }
        return true
    }

    override fun interceptTransport(action: TransportAction, positionMs: Long): Boolean {
        val st = _state.value
        if (!st.isGuest) return false
        val player = playerConnection?.player
        if (action == TransportAction.Radio) {
            notice(context.getString(R.string.together_notice_radio))
            return true
        }
        if (action == TransportAction.Mode) {
            notice(context.getString(R.string.together_notice_host_queue))
            return true
        }
        if (st.canControl) {
            val playing = st.room?.playback?.playing == true
            when (action) {
                TransportAction.Toggle -> control(if (playing) "pause" else "play")
                TransportAction.Play -> control("play")
                TransportAction.Pause -> control("pause")
                TransportAction.Seek -> control("seek", positionMs)
                TransportAction.Next -> control("next")
                TransportAction.Previous -> control("prev")
                TransportAction.Radio, TransportAction.Mode -> Unit
            }
            return true
        }
        if (!st.following || player == null) {
            notice(context.getString(R.string.together_notice_host_controls))
            return true
        }
        when (action) {
            TransportAction.Pause -> pauseForMe()
            TransportAction.Play -> catchUp()
            TransportAction.Toggle -> if (st.locallyPaused || !player.playWhenReady) catchUp() else pauseForMe()
            else -> notice(context.getString(R.string.together_notice_vote_skip))
        }
        return true
    }

    /** A following guest steps out for a moment; the room plays on. */
    fun pauseForMe() {
        _state.update { it.copy(locallyPaused = true) }
        refollow(justStarted = false)
    }

    private fun connect(server: String, code: String) {
        clock.reset()
        outbox.clear()
        watchNetwork()
        socket.hello = ::helloFrame
        socket.open(TogetherServer.socketUrl(server, code))
    }

    private fun helloFrame(): JsonObject = buildJsonObject {
        put("t", "hello")
        put("v", 1)
        put("name", displayName)
        put("device", deviceId())
        put("mode", _state.value.mode)
        token?.let { put("token", it) }
        if (token == null) hostKey?.let { put("hostKey", it) }
    }

    private fun onSocketEvent(event: TogetherSocket.Event) {
        when (event) {
            is TogetherSocket.Event.Opened -> joinFailures = 0
            is TogetherSocket.Event.Dropped -> onDropped(event)
            is TogetherSocket.Event.Message -> runCatching { onMessage(event.type, event.body) }
                .onFailure { Timber.tag(TAG).w(it, "bad ${event.type}") }
        }
    }

    private fun onDropped(event: TogetherSocket.Event.Dropped) {
        val st = _state.value
        if (!st.active) return
        if (!event.retrying) {
            // A deliberate close from the server arrives after its explanation (removed,
            // declined, ended); only an unexplained one needs saying here.
            if (st.active) finish(if (st.phase == Phase.Live) Ending.Unreachable else Ending.NoSession)
            return
        }
        if (st.phase == Phase.Live) {
            _state.update { it.copy(reconnecting = true) }
        } else if (++joinFailures >= 4) {
            finish(Ending.Unreachable)
        }
    }

    private fun onMessage(type: String, body: JsonObject) {
        when (type) {
            "welcome" -> onWelcome(body)
            "waiting" -> _state.update {
                it.copy(phase = Phase.Waiting, waitingFor = body["host"]?.jsonPrimitive?.contentOrNull)
            }
            "denied" -> finish(
                when (body.str("reason")) {
                    "blocked" -> Ending.Blocked
                    "full" -> Ending.Full
                    else -> Ending.Declined
                }
            )
            "room" -> onRoom(body)
            "playback" -> {
                val playback = body.decode("playback", TogetherPlayback.serializer()) ?: return
                onPlayback(playback)
            }
            "queue" -> {
                val queue = body.decode("queue", ListSerializer(TogetherQueueItem.serializer())) ?: return
                val arranged = TogetherQueue.arranged(queue)
                rememberCredits(arranged)
                updateRoom { it.copy(queue = arranged) }
                if (_state.value.following) mirrorQueue()
            }
            "votes" -> {
                val votes = body.decode("votes", MapSerializer(String.serializer(), ListSerializer(String.serializer()))) ?: return
                updateRoom { it.copy(votes = votes) }
                if (_state.value.isHost) reorderByVotes()
            }
            "skip" -> {
                val skip = body.decode("skip", TogetherSkip.serializer()) ?: return
                updateRoom { it.copy(skip = skip) }
                if (body["passed"]?.jsonPrimitive?.booleanOrNull == true) {
                    notice(context.getString(R.string.together_notice_skipped))
                }
            }
            "react" -> {
                val emoji = body.str("emoji") ?: return
                val from = body["from"]?.jsonObject
                val fromId = from?.get("id")?.jsonPrimitive?.contentOrNull
                _reactions.tryEmit(
                    TogetherReaction(
                        emoji = emoji,
                        from = from?.get("name")?.jsonPrimitive?.contentOrNull.orEmpty(),
                        mine = fromId == _state.value.meId,
                        key = ++reactionKey,
                    )
                )
            }
            "chat" -> {
                val message = body.decode("message", TogetherChatMessage.serializer()) ?: return
                updateRoom { it.copy(chat = (it.chat + message).takeLast(80)) }
                if (!chatOpen && message.from.id != _state.value.meId) {
                    _state.update { it.copy(unreadChat = it.unreadChat + 1) }
                }
            }
            "add" -> onHostAdd(body)
            "remove" -> onHostRemove(body)
            "control" -> {
                val action = body.str("action") ?: return
                applyControl(action, body["positionMs"]?.jsonPrimitive?.longOrNull)
                val who = body["from"]?.takeIf { it is JsonObject }?.jsonObject?.get("name")?.jsonPrimitive?.contentOrNull
                if (who != null && action in listOf("next", "prev")) {
                    notice(context.getString(R.string.together_notice_changed_by, who))
                }
            }
            "added" -> {
                val track = body["track"]?.jsonObject
                val title = track?.get("title")?.jsonPrimitive?.contentOrNull ?: return
                val next = body["next"]?.jsonPrimitive?.booleanOrNull == true
                val id = track["id"]?.jsonPrimitive?.contentOrNull
                if (next && id == playingNowId) {
                    playingNowId = null
                    notice(context.getString(R.string.together_notice_playing, title))
                    return
                }
                if ((quietEchoes.remove(id) ?: 0L) > SystemClock.elapsedRealtime()) return
                notice(context.getString(if (next) R.string.together_notice_added_next else R.string.together_notice_added, title))
            }
            "request" -> {
                val id = body.str("id") ?: return
                val name = body.str("name") ?: return
                updateRoom { it.copy(requests = (it.requests.filterNot { r -> r.id == id } + TogetherRequest(id, name))) }
                notifications.showRequest(id, name)
            }
            "request.cancel" -> {
                val id = body.str("id") ?: return
                updateRoom { it.copy(requests = it.requests.filterNot { r -> r.id == id }) }
                notifications.cancelRequest(id)
            }
            "notice" -> if (body.str("kind") == "host_changed") {
                val name = body.str("name") ?: return
                if (name != displayName) notice(context.getString(R.string.together_notice_new_host, name))
            }
            "removed" -> finish(if (body["blocked"]?.jsonPrimitive?.booleanOrNull == true) Ending.Blocked else Ending.Removed)
            "ended" -> finish(Ending.HostEnded)
            "error" -> onServerError(body)
        }
    }

    private fun onWelcome(body: JsonObject) {
        val you = body["you"]?.jsonObject ?: return
        val room = body.decode("room", TogetherRoom.serializer()) ?: return
        body["s"]?.jsonPrimitive?.longOrNull?.let { clock.seed(it, SystemClock.elapsedRealtime()) }
        token = you.str("token")
        val meId = you.str("id")
        val wasHost = _state.value.isHost
        val wasGuest = _state.value.isGuest
        val wasFollowing = _state.value.following
        rememberCredits(room.queue)
        val firstWelcome = _state.value.phase != Phase.Live
        _state.update {
            it.copy(
                phase = Phase.Live,
                code = room.code,
                room = room.copy(queue = TogetherQueue.arranged(room.queue)),
                pickedBy = room.playback?.track?.id?.let(credits::get) ?: it.pickedBy,
                meId = meId,
                reconnecting = false,
                waitingFor = null,
                ending = null,
                inviteUrl = inviteUrl(room.code),
            )
        }
        saveResume()
        val st = _state.value
        if (st.isHost) {
            if (wasGuest) adoptRoom(wasFollowing)
            becomeHost(announce = !firstWelcome && !wasHost)
        } else {
            becomeGuest()
        }
        while (outbox.isNotEmpty()) socket.send(outbox.removeFirst())
        if (st.isHost) st.room?.requests?.forEach { notifications.showRequest(it.id, it.name) }
    }

    private fun onRoom(body: JsonObject) {
        val before = _state.value
        val hostId = body.str("hostId")
        val settings = body.decode("settings", TogetherSettings.serializer())
        val members = body.decode("members", ListSerializer(TogetherMember.serializer()))
        val requests = body.decode("requests", ListSerializer(TogetherRequest.serializer()))
        val skip = body.decode("skip", TogetherSkip.serializer())
        updateRoom { room ->
            room.copy(
                hostId = hostId ?: room.hostId,
                settings = settings ?: room.settings,
                members = members ?: room.members,
                requests = requests ?: room.requests,
                skip = skip ?: room.skip,
            )
        }
        val after = _state.value
        if (!before.isHost && after.isHost) {
            adoptRoom(before.following)
            becomeHost(announce = true)
        }
        else if (before.isHost && !after.isHost) becomeGuest()
        else if (after.isHost && settings != null && settings.votesReorder && before.room?.settings?.votesReorder == false) reorderByVotes()
        if (after.isHost && after.listeners > before.listeners) startHeartbeat()
        // Requests the host already dealt with elsewhere leave the shade too.
        val gone = before.room?.requests.orEmpty().map { it.id } - after.room?.requests.orEmpty().map { it.id }.toSet()
        gone.forEach(notifications::cancelRequest)
    }

    private fun onServerError(body: JsonObject) {
        val code = body.str("code")
        val message = body.str("message")
        when (code) {
            "no_room" -> finish(Ending.NoSession)
            "ended" -> finish(Ending.HostEnded)
            "not_allowed", "slow_down", "bad_track" -> message?.let(::notice)
            else -> Timber.tag(TAG).d("server error $code: $message")
        }
    }

    private fun finish(ending: Ending?) {
        socket.close()
        socket.hello = null
        unwatchNetwork()
        stopHosting()
        val wasGuest = _state.value.isGuest
        stopFollowing(pause = false)
        if (wasGuest) returnOwnQueue()
        ownQueue = null
        credits.clear()
        carriedPicks = emptyList()
        outbox.clear()
        quietEchoes.clear()
        guestAdds.clear()
        notifications.cancelAll()
        clearResume()
        token = null
        hostKey = null
        attribution.clear()
        lastPublishedQueue = null
        _state.value = State(ending = ending, endedAt = System.currentTimeMillis(), mode = savedMode())
    }

    private fun fail(ending: Ending) {
        _state.value = State(ending = ending, endedAt = System.currentTimeMillis(), mode = savedMode())
    }

    private fun attachPlayerListeners(player: Player, asHost: Boolean, asGuest: Boolean) {
        detachPlayerListeners()
        listenedPlayer = player
        if (asHost) player.addListener(hostListener)
        else if (asGuest) player.addListener(guestListener)
    }

    private fun detachPlayerListeners() {
        listenedPlayer?.let { p ->
            p.removeListener(hostListener)
            p.removeListener(guestListener)
        }
        listenedPlayer = null
    }

    private fun becomeHost(announce: Boolean) {
        stopFollowing(pause = false)
        ownQueue = null
        val connection = playerConnection ?: return
        connection.service.playSharedRecording()
        attachPlayerListeners(connection.player, asHost = true, asGuest = false)
        lastPublishedQueue = null
        publishBufferingTrue = false
        publishPlayback()
        publishQueue()
        startHeartbeat()
        if (announce) notice(context.getString(R.string.together_notice_you_host))
    }

    private fun stopHosting() {
        if (listenedPlayer === playerConnection?.player) {
            listenedPlayer?.removeListener(hostListener)
        } else {
            detachPlayerListeners()
        }
        publishPlaybackJob?.cancel()
        stalledBufferingJob?.cancel()
        stalledBufferingJob = null
        publishBufferingTrue = false
        publishQueueJob?.cancel()
        heartbeatJob?.cancel()
    }

    private val hostListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            if (!_state.value.isHost) return
            if (events.containsAny(
                    Player.EVENT_MEDIA_ITEM_TRANSITION,
                    Player.EVENT_PLAY_WHEN_READY_CHANGED,
                    Player.EVENT_PLAYBACK_STATE_CHANGED,
                    Player.EVENT_POSITION_DISCONTINUITY,
                    Player.EVENT_PLAYBACK_PARAMETERS_CHANGED,
                )
            ) publishPlaybackSoon()
            if (events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION)) player.currentMediaItem?.let(::onHostSongStarts)
            if (events.containsAny(Player.EVENT_TIMELINE_CHANGED, Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED)) {
                publishQueueSoon()
            }
        }
    }

    private fun onHostSongStarts(item: MediaItem) {
        val by = attribution.remove(item.mediaId)?.name ?: item.metadata?.suggestedBy
        _state.update { it.copy(pickedBy = by) }
    }

    private fun publishPlaybackSoon() {
        val player = playerConnection?.player
        val buffering = player != null && player.playbackState == Player.STATE_BUFFERING && player.playWhenReady
        if (!buffering) {
            stalledBufferingJob?.cancel()
            stalledBufferingJob = null
            publishBufferingTrue = false
        } else if (stalledBufferingJob?.isActive != true && !publishBufferingTrue) {
            val newSong = player?.currentMediaItem?.mediaId != _state.value.room?.playback?.track?.id
            stalledBufferingJob = scope.launch {
                delay(if (newSong) 0L else 800L)
                val current = playerConnection?.player ?: return@launch
                if (_state.value.isHost && current.playbackState == Player.STATE_BUFFERING && current.playWhenReady) {
                    publishBufferingTrue = true
                    publishPlayback()
                }
            }
        }
        publishPlaybackJob?.cancel()
        publishPlaybackJob = scope.launch {
            delay(40)
            publishPlayback()
            startHeartbeat()
        }
    }

    private fun publishQueueSoon() {
        publishQueueJob?.cancel()
        publishQueueJob = scope.launch {
            delay(300)
            publishQueue()
        }
    }

    private fun startHeartbeat() {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch {
            delay(100)
            while (isActive) {
                val st = _state.value
                val player = playerConnection?.player
                if (st.isHost && player != null && st.listeners > 1) {
                    SessionPlayer(player).measure(::delay)?.let(::publishPlayback)
                }
                if (SystemClock.elapsedRealtime() - resumeSavedAt > 60_000) saveResume()
                delay(4_000)
            }
        }
    }

    private fun publishPlayback(measuredMs: Long? = null) {
        val st = _state.value
        if (!st.isHost) return
        val player = playerConnection?.player ?: return
        val metadata = player.currentMetadata
        // The player's own length when it knows it: listings round, and some are simply wrong.
        val playerDuration = player.duration.takeIf { it != C.TIME_UNSET && it > 0 }
        val track = metadata?.let {
            it.toTogetherTrack(local = !isShareable(it.id)).shareableId()
                .let { t -> if (playerDuration != null) t.copy(durationMs = playerDuration) else t }
        }
        val playback = TogetherPlayback(
            track = track,
            playing = track != null && player.playWhenReady,
            buffering = player.playbackState == Player.STATE_BUFFERING && publishBufferingTrue,
            positionMs = ((measuredMs ?: player.currentPosition) - latencyMs()).coerceAtLeast(0L),
            at = clock.serverNow(),
            rate = player.playbackParameters.speed,
        )
        updateRoom { it.withPlayback(playback) }
        send("playback") {
            put("track", track?.toJson() ?: kotlinx.serialization.json.JsonNull)
            put("playing", playback.playing)
            put("buffering", playback.buffering)
            put("positionMs", playback.positionMs)
            put("at", playback.at)
            put("rate", playback.rate)
            put("pitch", player.playbackParameters.pitch)
        }
    }

    private fun TogetherRoom.withPlayback(playback: TogetherPlayback): TogetherRoom {
        val id = playback.track?.id
        if (id == this.playback?.track?.id) return copy(playback = playback)
        return copy(playback = playback, votes = votes - setOfNotNull(id), skip = TogetherSkip(trackId = id, needed = skip.needed))
    }

    private fun publishQueue() {
        if (!_state.value.isHost) return
        val player = playerConnection?.player ?: return
        if (carriedPicks.isNotEmpty() && SystemClock.elapsedRealtime() - carriedAt < 10_000) return
        val upcoming = upcoming(player).take(100).mapNotNull { it.mediaItem.metadata }
        val signature = upcoming.map { it.id to attributionFor(it)?.name }
        if (signature == lastPublishedQueue) return
        lastPublishedQueue = signature
        send("queue") {
            put("items", buildJsonArray {
                upcoming.forEach { song ->
                    add(buildJsonObject {
                        put("track", song.toTogetherTrack(local = !isShareable(song.id)).shareableId().toJson())
                        attributionFor(song)?.let { person ->
                            put("addedBy", buildJsonObject {
                                person.id?.let { put("id", it) }
                                put("name", person.name)
                            })
                        }
                    })
                }
            })
        }
    }

    private fun attributionFor(song: MediaMetadata): TogetherPerson? =
        attribution[song.id] ?: song.suggestedBy?.let { TogetherPerson(name = it) }

    /** A guest's pick arrives: into the host's player, credited to them. */
    private fun onHostAdd(body: JsonObject) {
        if (!_state.value.isHost) return
        val track = body.decode("track", TogetherTrack.serializer()) ?: return
        val by = body.decode("addedBy", TogetherPerson.serializer())
        val next = body["next"]?.jsonPrimitive?.booleanOrNull == true
        val item = track.toMediaMetadata(addedBy = by?.name).toMediaItem()
        place(listOf(item), next, by)
        if (by != null && by.id != _state.value.meId) announceAdd(by.name, track.title)
    }

    private fun announceAdd(name: String, title: String) {
        guestAdds.getOrPut(name) { mutableListOf() } += title
        guestAddsJob?.cancel()
        guestAddsJob = scope.launch {
            delay(400)
            guestAdds.forEach { (who, titles) ->
                notice(
                    if (titles.size == 1) context.getString(R.string.together_notice_guest_added, who, titles[0])
                    else context.getString(R.string.together_notice_guest_added_many, who, titles.size)
                )
            }
            guestAdds.clear()
        }
    }

    private fun place(items: List<MediaItem>, next: Boolean, by: TogetherPerson?) {
        val connection = playerConnection ?: return
        val player = connection.player
        if (items.isEmpty()) return
        if (player.mediaItemCount == 0) {
            by?.let { person -> items.drop(1).forEach { attribution[it.mediaId] = person } }
            connection.service.playQueue(ListQueue(title = context.getString(R.string.listen_together), items = items))
            return
        }
        val waiting = upcoming(player).map { it.mediaItem }
        val picks = waiting.filter { it.isPick() }.mapTo(HashSet()) { it.mediaId }
        val plan = TogetherQueue.place(waiting.map { it.mediaId }, picks::contains, items.map { it.mediaId }, next)
        removeUpcoming(player, plan.removeSlots)
        val adding = plan.add.map { id -> items.first { it.mediaId == id } }
        by?.let { person -> plan.add.forEach { if (it !in picks) attribution[it] = person } }
        val ended = player.playbackState == Player.STATE_ENDED
        connection.service.addSessionPicks(adding, plan.slot)
        if (ended && adding.isNotEmpty() && player.hasNextMediaItem()) {
            player.seekToNextMediaItem()
            player.prepare()
            player.playWhenReady = true
        } else if (player.playbackState == Player.STATE_IDLE) {
            player.prepare()
        }
        publishQueueSoon()
    }

    private fun onHostRemove(body: JsonObject) {
        if (!_state.value.isHost) return
        val trackId = body.str("trackId") ?: return
        val player = playerConnection?.player ?: return
        val slot = TogetherQueue.slotOf(upcoming(player).map { it.mediaItem.mediaId }, body.str("uid").orEmpty(), trackId)
        if (slot < 0) return
        attribution.remove(trackId)
        removeUpcoming(player, listOf(slot))
        publishQueueSoon()
    }

    private fun applyControl(action: String, positionMs: Long?) {
        val connection = playerConnection ?: return
        val player = connection.player
        when (action) {
            "play" -> {
                if (player.playbackState == Player.STATE_IDLE || player.playbackState == Player.STATE_ENDED) player.prepare()
                player.playWhenReady = true
            }
            "pause" -> player.playWhenReady = false
            "seek" -> positionMs?.let {
                if (player.playbackState == Player.STATE_IDLE || player.playbackState == Player.STATE_ENDED) player.prepare()
                player.seekTo(it.coerceAtLeast(0L))
            }
            "next" -> if (player.hasNextMediaItem()) {
                player.seekToNextMediaItem()
                if (player.playbackState == Player.STATE_IDLE || player.playbackState == Player.STATE_ENDED) player.prepare()
                player.playWhenReady = true
            }
            "prev" -> if (player.currentPosition > 3_000 || !player.hasPreviousMediaItem()) {
                player.seekTo(0)
                if (player.playbackState == Player.STATE_IDLE || player.playbackState == Player.STATE_ENDED) player.prepare()
            } else {
                player.seekToPreviousMediaItem()
                if (player.playbackState == Player.STATE_IDLE || player.playbackState == Player.STATE_ENDED) player.prepare()
            }
        }
        publishPlaybackSoon()
    }

    private fun reorderByVotes() {
        val st = _state.value
        val room = st.room ?: return
        if (!st.isHost || !room.settings.votesReorder) return
        val connection = playerConnection ?: return
        val moves = TogetherQueue.voteMoves(upcoming(connection.player).map { it.mediaItem.mediaId }, room.votes)
        if (moves.isEmpty()) return
        moves.forEach { (from, to) ->
            connection.service.moveUpcoming(upcoming(connection.player)[from].firstPeriodIndex, to)
        }
        publishQueueSoon()
    }

    private fun becomeGuest() {
        stopHosting()
        if (_state.value.mode == MODE_PHONE) startFollowing() else stopFollowing(pause = true)
    }

    private class SessionPlayer(
        private val player: ExoPlayer,
        private val pitch: () -> Float = { 1f },
        private val matches: () -> Boolean = { true },
        private val seek: (Long) -> Unit = {},
    ) : FollowedPlayer {
        override val nowMs: Long get() = SystemClock.elapsedRealtime()
        override val positionMs: Long get() = player.currentPosition
        override val steady: Boolean get() = player.isPlaying && matches()
        override val rate: Float get() = player.playbackParameters.speed

        override fun setRate(rate: Float) {
            val current = player.playbackParameters
            val wantedPitch = pitch()
            if (abs(current.speed - rate) < 0.0005f && abs(current.pitch - wantedPitch) < 0.0005f) return
            player.playbackParameters = PlaybackParameters(rate, wantedPitch)
        }

        override fun jumpTo(positionMs: Long) = seek(positionMs)
    }

    private fun startFollowing() {
        val connection = playerConnection ?: return
        val player = connection.player
        if (savedParameters == null) savedParameters = player.playbackParameters
        if (savedSkipSilence == null) savedSkipSilence = player.skipSilenceEnabled
        if (savedRepeat == null) savedRepeat = player.repeatMode
        if (savedShuffle == null) savedShuffle = player.shuffleModeEnabled
        if (ownQueue == null) {
            connection.service.sessions.control.keepPlace()
            ownQueue = OwnQueue(
                items = List(player.mediaItemCount) { player.getMediaItemAt(it) },
                index = player.currentMediaItemIndex,
                positionMs = player.currentPosition.coerceAtLeast(0L),
                title = connection.service.queueTitle,
            )
        }
        player.skipSilenceEnabled = false
        player.repeatMode = Player.REPEAT_MODE_OFF
        player.shuffleModeEnabled = false
        wantPlaying = player.playWhenReady
        attachPlayerListeners(player, asHost = false, asGuest = true)
        localNoticeFor = null
        failedTrackId = null
        follower = newFollower(player)
        refollow(justStarted = true)
    }

    private fun newFollower(player: ExoPlayer) = TogetherFollower(
        player = SessionPlayer(
            player = player,
            pitch = { _state.value.room?.playback?.pitch ?: 1f },
            matches = { player.currentMediaItem?.mediaId == _state.value.room?.playback?.track?.id },
            seek = { seekOwn(player, player.currentMediaItemIndex, it) },
        ),
        sleep = { delay(it) },
        roomRate = { _state.value.room?.playback?.rate ?: 1f },
        roomPosition = {
            val playback = _state.value.room?.playback
            val target = playback?.takeIf { it.moving }?.let(::targetPosition)
            val length = player.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: Long.MAX_VALUE
            target?.takeIf { it < length - 500 }
        },
        onDrift = { drift ->
            Timber.tag(TAG).d("drift $drift ms (rtt ${clock.rttMs})")
            _state.update { if (it.following) it.copy(driftMs = drift) else it }
        },
    )

    private val TogetherPlayback.moving: Boolean get() = playing && !buffering

    private fun stopFollowing(pause: Boolean) {
        followJob?.cancel()
        followJob = null
        follower = null
        failedTrackId = null
        val player = playerConnection?.player
        detachPlayerListeners()
        if (pause && player != null && player.currentMediaItem?.mediaId == _state.value.room?.playback?.track?.id) {
            player.playWhenReady = false
        }
        restoreParameters()
        _state.update { it.copy(driftMs = null) }
    }

    private fun restoreParameters() {
        val player = playerConnection?.player
        if (player != null) {
            savedParameters?.let { if (player.playbackParameters != it) player.playbackParameters = it }
            savedSkipSilence?.let { player.skipSilenceEnabled = it }
            savedRepeat?.let { player.repeatMode = it }
            savedShuffle?.let { player.shuffleModeEnabled = it }
        }
        savedParameters = null
        savedSkipSilence = null
        savedRepeat = null
        savedShuffle = null
    }

    private fun returnOwnQueue() {
        val own = ownQueue ?: return
        ownQueue = null
        val connection = playerConnection ?: return
        val player = connection.player
        if (own.items.isEmpty()) return
        val index = own.index.coerceIn(own.items.indices)
        if (player.playWhenReady && player.mediaItemCount > 0 && player.playbackState != Player.STATE_ENDED) {
            val at = player.currentMediaItemIndex
            if (player.mediaItemCount > at + 1) player.removeMediaItems(at + 1, player.mediaItemCount)
            if (at > 0) player.removeMediaItems(0, at)
            player.addMediaItems(own.items.drop(index))
            player.addMediaItems(0, own.items.take(index))
        } else {
            player.setMediaItems(own.items, index, own.positionMs)
            player.playWhenReady = false
            player.prepare()
        }
        connection.service.queueTitle = own.title
    }

    private fun adoptRoom(wasFollowing: Boolean) {
        val room = _state.value.room ?: return
        val connection = playerConnection ?: return
        val player = connection.player
        room.queue.forEach { item -> item.addedBy?.let { attribution[item.track.id] = it } }
        val playback = room.playback
        val track = playback?.track
        stopFollowing(pause = false)
        connection.service.takeOverQueue()
        connection.service.sessions.control.onQueueAdopted()
        val onIt = wasFollowing && track != null && player.currentMediaItem?.mediaId == track.id
        val aheadOfIt = wasFollowing && player.currentMediaItem?.mediaId in room.queue.map { it.track.id }
        if (!onIt && !aheadOfIt) {
            val songs = listOfNotNull(track?.takeIf { !it.local }?.toMediaMetadata(_state.value.pickedBy)?.toMediaItem()) + mirrorItems(room)
            if (songs.isEmpty()) return
            val start = if (track?.local == false && playback != null) targetPosition(playback).coerceAtLeast(0L) else 0L
            player.setMediaItems(songs, 0, start)
            player.prepare()
        }
        if (playback?.playing == true && connection.service.ensureAudioFocusForPlayback()) {
            if (player.playbackState == Player.STATE_IDLE) player.prepare()
            player.playWhenReady = true
        }
        _state.update { it.copy(locallyPaused = false) }
    }

    private fun onPlayback(playback: TogetherPlayback) {
        val before = _state.value.room?.playback
        val newSong = before?.track?.id != playback.track?.id
        updateRoom { it.withPlayback(playback) }
        if (newSong) _state.update { it.copy(pickedBy = playback.track?.id?.let(credits::get)) }
        if (!_state.value.following) return
        val now = clock.serverNow()
        val moved = if (before == null) Long.MAX_VALUE else {
            abs(TogetherSyncPolicy.expectedPosition(playback, now) - TogetherSyncPolicy.expectedPosition(before, now))
        }
        when {
            newSong || before?.moving != playback.moving || moved > TogetherSyncPolicy.JumpMs -> refollow(justStarted = true)
            before.rate != playback.rate || before.pitch != playback.pitch || moved > 60 -> refollow(justStarted = false)
        }
    }

    private fun refollow(justStarted: Boolean) {
        followJob?.cancel()
        if (!_state.value.following) return
        followJob = scope.launch { followRoom(justStarted) }
    }

    private suspend fun followRoom(justStarted: Boolean) {
        val connection = playerConnection ?: return
        val player = connection.player
        val follower = follower ?: return
        val playback = _state.value.room?.playback
        val track = playback?.track
        if (track == null) {
            setPlaying(player, false)
            return
        }
        if (track.id != failedTrackId) failedTrackId = null
        if (track.local) {
            setPlaying(player, false)
            _state.update { it.copy(driftMs = null) }
            if (localNoticeFor != track.id) {
                localNoticeFor = track.id
                notice(context.getString(R.string.together_notice_local_song))
            }
            return
        }
        if (track.id == failedTrackId) {
            setPlaying(player, false)
            _state.update { it.copy(driftMs = null) }
            return
        }
        var started = justStarted
        if (player.currentMediaItem?.mediaId != track.id) {
            val seamless = playback.moving && !_state.value.locallyPaused && letItRunOut(player, track.id)
            if (!seamless) {
                started = true
                _state.update { it.copy(driftMs = null) }
                bringUp(player, track, playback)
            }
        }
        mirrorQueue()
        if (!playback.moving || _state.value.locallyPaused) {
            setPlaying(player, false)
            if (!playback.moving) {
                val target = targetPosition(playback).coerceAtLeast(0L)
                if (abs(player.currentPosition - target) > 40) seekOwn(player, player.currentMediaItemIndex, target)
                _state.update { it.copy(driftMs = 0L) }
            }
            return
        }
        if (!player.playWhenReady || player.playbackState != Player.STATE_READY) {
            awaitReady(player)
            while (!connection.service.ensureAudioFocusForPlayback()) delay(1_500)
            val target = targetPosition(playback)
            val length = player.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: Long.MAX_VALUE
            if (!player.isPlaying && target < length - 1_000) {
                seekOwn(player, player.currentMediaItemIndex, follower.leadFor(target).coerceAtLeast(0L))
            }
            setPlaying(player, true)
        }
        follower.follow(started)
    }

    private suspend fun letItRunOut(player: ExoPlayer, nextId: String): Boolean {
        val next = player.nextMediaItemIndex
        if (!player.isPlaying || next == C.INDEX_UNSET || player.getMediaItemAt(next).mediaId != nextId) return false
        val left = player.duration - player.currentPosition
        if (player.duration == C.TIME_UNSET || left !in 0..RunOutMs) return false
        repeat(((left + 600) / 40).toInt()) {
            if (player.currentMediaItem?.mediaId == nextId) return true
            delay(40)
        }
        return player.currentMediaItem?.mediaId == nextId
    }

    private suspend fun bringUp(player: ExoPlayer, track: TogetherTrack, playback: TogetherPlayback) {
        val target = targetPosition(playback).coerceAtLeast(0L)
        val start = if (track.durationMs > 0) target.coerceAtMost((track.durationMs - 1_000).coerceAtLeast(0L)) else target
        val waiting = (player.currentMediaItemIndex + 1 until player.mediaItemCount)
            .firstOrNull { player.getMediaItemAt(it).mediaId == track.id }
        setPlaying(player, false)
        if (waiting != null) {
            seekOwn(player, waiting, start)
            if (player.playbackState == Player.STATE_IDLE) player.prepare()
        } else {
            val item = track.toMediaMetadata(_state.value.pickedBy).toMediaItem()
            expectedSeekMs = start
            player.setMediaItems(listOf(item) + mirrorItems(_state.value.room), 0, start)
            player.prepare()
        }
        playerConnection?.service?.queueTitle = context.getString(R.string.together_queue_title, _state.value.host?.name.orEmpty())
        awaitReady(player)
    }

    private suspend fun awaitReady(player: ExoPlayer) {
        if (player.playbackState == Player.STATE_IDLE || player.playbackState == Player.STATE_ENDED) player.prepare()
        while (player.playbackState != Player.STATE_READY) delay(40)
    }

    private fun setPlaying(player: ExoPlayer, playing: Boolean) {
        wantPlaying = playing
        if (player.playWhenReady != playing) player.playWhenReady = playing
    }

    private fun seekOwn(player: ExoPlayer, index: Int, positionMs: Long) {
        expectedSeekMs = positionMs
        player.seekTo(index, positionMs)
    }

    private fun mirrorItems(room: TogetherRoom?): List<MediaItem> {
        val playing = room?.playback?.track?.id
        return room?.queue.orEmpty()
            .filterNot { it.track.local }
            .let { if (it.firstOrNull()?.track?.id == playing) it.drop(1) else it }
            .take(100)
            .map { it.track.toMediaMetadata(it.addedBy?.name).toMediaItem() }
    }

    private fun mirrorQueue() {
        val st = _state.value
        if (!st.following) return
        val player = playerConnection?.player ?: return
        val current = player.currentMediaItemIndex
        if (player.mediaItemCount == 0 || player.currentMediaItem?.mediaId != st.room?.playback?.track?.id) return
        val want = mirrorItems(st.room)
        val have = (current + 1 until player.mediaItemCount).map { player.getMediaItemAt(it).mediaId }
        val same = TogetherQueue.shared(have, want.map { it.mediaId })
        if (same == have.size && same == want.size) return
        if (same < have.size) player.removeMediaItems(current + 1 + same, player.mediaItemCount)
        if (same < want.size) player.addMediaItems(want.drop(same))
    }

    private fun targetPosition(playback: TogetherPlayback): Long =
        TogetherSyncPolicy.expectedPosition(playback, clock.serverNow()) + latencyMs()

    private fun pastItsEnd(playback: TogetherPlayback): Boolean {
        val length = playback.track?.durationMs?.takeIf { it > 0 } ?: return false
        return targetPosition(playback) >= length - 6_000
    }

    private val guestListener = object : Player.Listener {
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            val st = _state.value
            if (!st.following || playWhenReady == wantPlaying) return
            val connection = playerConnection ?: return
            val playback = st.room?.playback
            if (!playWhenReady) {
                if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM || playback?.moving != true) return
                if (connection.service.isInternalPlaybackHold() || connection.player.playerError != null || failedTrackId == playback.track?.id) return
                _state.update { it.copy(locallyPaused = true) }
                refollow(justStarted = false)
            } else if (st.locallyPaused) {
                catchUp()
            } else {
                if (st.canControl && playback?.playing == false) control("play")
                refollow(justStarted = true)
            }
        }

        override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
            val st = _state.value
            if (!st.following || reason != Player.DISCONTINUITY_REASON_SEEK) return
            if (oldPosition.mediaItemIndex != newPosition.mediaItemIndex) return
            if (abs(newPosition.positionMs - expectedSeekMs) < 50 || abs(newPosition.positionMs - oldPosition.positionMs) < 1_500) return
            if (st.canControl) control("seek", newPosition.positionMs) else refollow(justStarted = true)
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val st = _state.value
            val playback = st.room?.playback ?: return
            if (!st.following || mediaItem?.mediaId == playback.track?.id) return
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                scope.launch {
                    delay(4_000)
                    val now = _state.value
                    val room = now.room?.playback ?: return@launch
                    if (now.following && playerConnection?.player?.currentMediaItem?.mediaId != room.track?.id && !pastItsEnd(room)) {
                        refollow(justStarted = true)
                    }
                }
                return
            }
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK) {
                if (st.canControl) control(if (mediaItem?.mediaId == st.room.queue.firstOrNull()?.track?.id) "next" else "prev")
                else notice(context.getString(R.string.together_notice_vote_skip))
            }
            scope.launch { refollow(justStarted = true) }
        }
    }

    private fun saveResume() {
        resumeSavedAt = SystemClock.elapsedRealtime()
        val st = _state.value
        val code = st.code ?: return
        val tok = token ?: return
        val serverBase = base ?: return
        scope.launch(Dispatchers.IO) {
            context.dataStore.edit { it[TogetherResumeKey] = "$code|$tok|${System.currentTimeMillis()}|$serverBase" }
        }
    }

    private fun clearResume() {
        cachedResume = ""
        scope.launch(Dispatchers.IO) { context.dataStore.edit { it.remove(TogetherResumeKey) } }
    }

    private fun resumeIfRecent() {
        val saved = if (prefsLoaded) cachedResume else context.dataStore.get(TogetherResumeKey, "")
        val parts = saved.split("|")
        if (parts.size < 4) return
        val at = parts[2].toLongOrNull() ?: return
        if (System.currentTimeMillis() - at > ResumeWindowMs) {
            clearResume()
            return
        }
        if (parts[3] != TogetherServer.base(context)) return
        join(parts[0], resumeToken = parts[1])
    }

    private inline fun send(type: String, crossinline fields: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit = {}): Boolean =
        socket.send(buildJsonObject {
            put("t", type)
            fields()
        })

    private inline fun sendOrKeep(type: String, crossinline fields: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit) {
        val message = buildJsonObject {
            put("t", type)
            fields()
        }
        val connected = !_state.value.reconnecting && socket.send(message)
        if (!connected && outbox.size < MaxOutbox) outbox += message
    }

    private fun watchNetwork() {
        if (networkCallback != null) return
        val manager = context.getSystemService(android.net.ConnectivityManager::class.java) ?: return
        val callback = object : android.net.ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: android.net.Network) {
                scope.launch(Dispatchers.Main) { if (_state.value.active) socket.wake() }
            }
        }
        if (runCatching { manager.registerDefaultNetworkCallback(callback) }.isSuccess) networkCallback = callback
    }

    private fun unwatchNetwork() {
        val callback = networkCallback ?: return
        networkCallback = null
        runCatching { context.getSystemService(android.net.ConnectivityManager::class.java)?.unregisterNetworkCallback(callback) }
    }

    private fun rememberCredits(queue: List<TogetherQueueItem>) {
        queue.forEach { item -> item.addedBy?.let { credits[item.track.id] = it.name } }
    }

    private fun updateRoom(transform: (TogetherRoom) -> TogetherRoom) {
        _state.update { st -> st.room?.let { st.copy(room = transform(it)) } ?: st }
    }

    private fun notice(text: String) {
        _notices.tryEmit(text)
    }

    private fun latencyMs(): Long =
        if (prefsLoaded) cachedLatencyMs else context.dataStore.get(TogetherLatencyKey, 0).toLong()

    private fun savedMode(): String =
        if (prefsLoaded) cachedMode else context.dataStore.get(TogetherModeKey, MODE_PHONE).takeIf { it == MODE_REMOTE } ?: MODE_PHONE

    private fun deviceId(): String {
        val existing = if (prefsLoaded) cachedDeviceId else context.dataStore.get(TogetherDeviceIdKey, "")
        if (existing.isNotEmpty()) return existing
        val fresh = UUID.randomUUID().toString()
        cachedDeviceId = fresh
        scope.launch(Dispatchers.IO) { context.dataStore.edit { it[TogetherDeviceIdKey] = fresh } }
        return fresh
    }

    /** Your YouTube Music first name, else the phone's own name ("Ana's Pixel"), else the model. */
    private fun defaultName(): String {
        val account = (if (prefsLoaded) cachedAccountName else context.dataStore.get(AccountNameKey, ""))
            .trim()
            .split(" ")
            .firstOrNull()
            .orEmpty()
        if (account.isNotEmpty() && account != "Guest") return account.take(24)
        cachedDeviceFallbackName?.let { return it }
        val deviceName = runCatching {
            android.provider.Settings.Global.getString(context.contentResolver, "device_name")
        }.getOrNull()?.trim().orEmpty()
        val resolved = if (deviceName.isNotEmpty()) deviceName.take(24)
        else android.os.Build.MODEL?.trim().orEmpty().ifEmpty { "Guest" }.take(24)
        cachedDeviceFallbackName = resolved
        return resolved
    }

    private fun TogetherTrack.toJson(): JsonObject = TogetherJson.encodeToJsonElement(TogetherTrack.serializer(), this).jsonObject

    /** A local file's id is a content URI; the room only needs something stable to call it. */
    private fun TogetherTrack.shareableId(): TogetherTrack =
        if (local) copy(id = "local-" + abs(id.hashCode()), thumbnail = null) else this

    private fun <T> JsonObject.decode(key: String, serializer: kotlinx.serialization.KSerializer<T>): T? =
        get(key)?.let { runCatching { TogetherJson.decodeFromJsonElement(serializer, it) }.getOrNull() }

    private fun JsonObject.str(key: String): String? = (get(key) as? JsonPrimitive)?.contentOrNull

    companion object {
        private const val TAG = "ShinyTogether"
        private const val ResumeWindowMs = 10 * 60_000L
        private const val MaxGuestAdd = 25
        private const val MaxOutbox = 40
        private const val RunOutMs = 900L

        private val CodeAlphabet = Regex("[A-HJ-NP-Z2-9]{6}")
        private val InviteLinkRegex = Regex("""(?:/j/|[?&](?:code|room)=)([A-Za-z0-9]{6})""")
        private val ShareableIdRegex = Regex("[A-Za-z0-9_-]{11}")

        /** "abc-123", " ABC 123 " and a pasted invite link all come out as ABC123. */
        fun normalizeCode(raw: String): String? {
            val fromLink = InviteLinkRegex.find(raw)?.groupValues?.get(1)
            val code = (fromLink ?: raw.filter { it.isLetterOrDigit() }).uppercase()
            return code.takeIf { CodeAlphabet.matches(it) }
        }

        fun isShareable(id: String) = ShareableIdRegex.matches(id)
    }
}
