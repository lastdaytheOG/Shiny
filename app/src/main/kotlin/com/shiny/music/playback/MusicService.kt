

@file:Suppress("DEPRECATION")

package com.shiny.music.playback

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.SQLException
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.audiofx.AudioEffect
import android.media.audiofx.LoudnessEnhancer
import android.net.ConnectivityManager
import android.os.Binder
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.getSystemService
import androidx.core.net.toUri
import androidx.datastore.preferences.core.edit
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Player.EVENT_POSITION_DISCONTINUITY
import androidx.media3.common.Player.EVENT_TIMELINE_CHANGED
import androidx.media3.common.Player.REPEAT_MODE_ALL
import androidx.media3.common.Player.REPEAT_MODE_OFF
import androidx.media3.common.Player.REPEAT_MODE_ONE
import androidx.media3.common.Player.STATE_IDLE
import androidx.media3.common.Timeline
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlaybackException
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.DefaultAudioTrackBufferSizeProvider
import androidx.media3.exoplayer.audio.SilenceSkippingAudioProcessor
import com.shiny.music.playback.lossless.AudioRoute
import com.shiny.music.playback.lossless.BitPerfectUsbKey
import com.shiny.music.playback.lossless.LosslessQualityCeiling
import com.shiny.music.playback.lossless.LosslessQualityCeilingKey
import com.shiny.music.playback.lossless.LosslessSelectionMode
import com.shiny.music.playback.lossless.LosslessSelectionModeKey
import com.shiny.music.playback.lossless.QualityCeiling
import com.shiny.music.playback.lossless.AlacRenderer
import com.shiny.music.playback.lossless.FloatEffects
import com.shiny.music.playback.lossless.IntegerPcmTrack
import com.shiny.music.playback.lossless.UsbBitPerfect
import com.shiny.music.playback.lossless.rawBits
import com.shiny.music.playback.lossless.ProviderStore
import com.shiny.music.playback.lossless.LosslessDownloads
import com.shiny.music.playback.lossless.FlacInfo
import com.shiny.music.playback.lossless.FlacSearch
import com.shiny.music.playback.lossless.AutoLossless
import com.shiny.music.playback.lossless.HighResAudioRenderer
import com.shiny.music.playback.lossless.HighResAudioSink
import com.shiny.music.playback.lossless.JioSaavnEnabledKey
import com.shiny.music.playback.lossless.JioSaavnResolver
import com.shiny.music.playback.lossless.MatchDesk
import com.shiny.music.playback.lossless.UpgradePolicy
import com.shiny.music.playback.lossless.JioSaavnSource
import com.shiny.music.playback.lossless.MatchChoice
import com.shiny.music.playback.lossless.CataloguePage
import com.shiny.music.playback.lossless.SwitchTries
import com.shiny.music.playback.lossless.canSwitchAgain
import com.shiny.music.playback.lossless.canRetry
import com.shiny.music.playback.lossless.canReuseMatch
import com.shiny.music.playback.lossless.alignAndBlend
import com.shiny.music.playback.lossless.LosslessMediaFactory
import com.shiny.music.playback.lossless.LosslessPlayback
import com.shiny.music.playback.lossless.LosslessResolver
import com.shiny.music.playback.lossless.MeteredLossless
import com.shiny.music.playback.lossless.OnlineLossless
import com.shiny.music.playback.lossless.PreferLossless
import com.shiny.music.playback.lossless.FlacStatus
import com.shiny.music.playback.lossless.PlaybackQuality
import com.shiny.music.playback.lossless.streamCodec
import com.shiny.music.playback.lossless.averageBitrate
import com.shiny.music.playback.lossless.ObservedSource
import androidx.media3.exoplayer.source.ShuffleOrder.DefaultShuffleOrder
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.mkv.MatroskaExtractor
import androidx.media3.extractor.mp4.FragmentedMp4Extractor
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaController
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.music.innertube.YouTube
import com.music.innertube.models.SongItem
import com.music.innertube.models.WatchEndpoint
import com.shiny.music.MainActivity
import com.shiny.music.R
import com.shiny.music.constants.AudioNormalizationKey
import com.shiny.music.constants.AudioOffload
import com.shiny.music.constants.AudioQualityKey
import com.shiny.music.constants.AutoDownloadOnLikeKey
import com.shiny.music.constants.AutoLoadMoreKey
import com.shiny.music.constants.AutoSkipNextOnErrorKey
import com.shiny.music.constants.CrossfadeCurveStyle
import com.shiny.music.constants.CrossfadeCurveStyleKey
import com.shiny.music.constants.CrossfadeDurationKey
import com.shiny.music.constants.CrossfadeEnabledKey
import com.shiny.music.constants.CrossfadeGaplessKey
import com.shiny.music.constants.CrossfadeTransitionMode
import com.shiny.music.constants.CrossfadeTransitionModeKey
import com.shiny.music.db.entities.BeatInfoEntity
import com.shiny.music.constants.DisableLoadMoreWhenRepeatAllKey
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.widget.Toast
import com.shiny.music.constants.DiscordActivityNameKey
import com.shiny.music.constants.DiscordActivityTypeKey
import com.shiny.music.constants.DiscordListenAlongButtonKey
import com.shiny.music.constants.DiscordShowWhenPausedKey
import com.shiny.music.constants.DiscordTokenKey
import com.shiny.music.constants.EnableDiscordRPCKey
import com.shiny.music.constants.HideExplicitKey
import com.shiny.music.constants.HideVideoSongsKey
import com.shiny.music.constants.HistoryDuration
import com.shiny.music.constants.MediaSessionConstants.CommandToggleLike
import com.shiny.music.constants.MediaSessionConstants.CommandToggleRepeatMode
import com.shiny.music.constants.MediaSessionConstants.CommandToggleShuffle
import com.shiny.music.constants.MediaSessionConstants.CommandToggleStartRadio
import com.shiny.music.constants.PauseListenHistoryKey
import com.shiny.music.constants.PauseOnMute
import com.shiny.music.constants.PersistentQueueKey
import com.shiny.music.constants.PersistentShuffleAcrossQueuesKey
import com.shiny.music.constants.PlayerVolumeKey

import com.shiny.music.constants.RememberShuffleAndRepeatKey
import com.shiny.music.constants.RepeatModeKey
import com.shiny.music.constants.ResumeOnBluetoothConnectKey
import com.shiny.music.constants.ShowLyricsKey
import com.shiny.music.constants.ShuffleModeKey
import com.shiny.music.constants.ShufflePlaylistFirstKey
import com.shiny.music.constants.PreloadLyricsEnabledKey
import com.shiny.music.constants.PreloadNextSongEnabledKey
import com.shiny.music.constants.PreloadNextSongLimitKey
import com.shiny.music.constants.PreventDuplicateTracksInQueueKey
import com.shiny.music.constants.SimilarContent
import com.shiny.music.constants.SkipSilenceInstantKey
import com.shiny.music.constants.SkipSilenceKey
import com.shiny.music.constants.StopMusicOnTaskClearKey
import com.shiny.music.constants.IpVersionKey
import com.music.innertube.models.IpVersion
import okhttp3.Dns
import java.net.InetAddress
import java.net.Inet4Address
import java.net.Inet6Address
import com.shiny.music.db.MusicDatabase
import com.shiny.music.db.entities.Event
import com.shiny.music.db.entities.FormatEntity
import com.shiny.music.db.entities.LyricsEntity
import com.shiny.music.db.entities.RelatedSongMap
import com.shiny.music.db.entities.Song
import com.shiny.music.di.DownloadCache
import com.shiny.music.di.PlayerCache
import com.shiny.music.eq.EqualizerService
import com.shiny.music.eq.audio.CustomEqualizerAudioProcessor
import com.shiny.music.eq.data.EQProfileRepository
import com.shiny.music.extensions.SilentHandler
import com.shiny.music.extensions.collect
import com.shiny.music.extensions.collectLatest
import com.shiny.music.extensions.currentMetadata
import com.shiny.music.extensions.findNextMediaItemById
import com.shiny.music.extensions.mediaItems
import com.shiny.music.extensions.metadata
import com.shiny.music.extensions.setOffloadEnabled
import com.shiny.music.extensions.toEnum
import com.shiny.music.extensions.toMediaItem
import com.shiny.music.playback.toPersistQueue
import com.shiny.music.playback.toQueue
import com.shiny.music.shinymusic.updater.downloadmanager.ShinyNotificationProvider
import com.shiny.music.lyrics.LyricsHelper
import com.shiny.music.lyrics.LyricsPick
import com.shiny.music.models.PersistPlayerState
import com.shiny.music.models.PersistQueue
import com.shiny.music.models.QueueData
import com.shiny.music.models.QueueType
import com.shiny.music.models.toMediaMetadata
import com.shiny.music.models.toSongEntity
import com.shiny.music.db.entities.ArtistEntity
import com.shiny.music.playback.audio.SilenceDetectorAudioProcessor
import com.shiny.music.db.entities.CandidateSource
import com.shiny.music.db.entities.RecSurface
import com.shiny.music.intelligence.EndReason
import com.shiny.music.intelligence.ListenSessionTracker
import com.shiny.music.intelligence.Selection
import com.shiny.music.playback.queues.EmptyQueue
import com.shiny.music.playback.queues.PlaybackOrigin
import com.shiny.music.playback.queues.ListQueue
import com.shiny.music.playback.queues.Queue
import com.shiny.music.playback.queues.QueueBookmark
import com.shiny.music.playback.queues.YouTubeQueue
import com.shiny.music.playback.queues.filterExplicit
import com.shiny.music.playback.queues.filterVideoSongs
import com.shiny.music.playback.scrobble.ListenBrainzScrobbler
import coil3.imageLoader
import coil3.request.ImageRequest
import com.shiny.music.artwork.Artworks
import com.shiny.music.ui.utils.resize
import com.shiny.music.utils.CoilBitmapLoader
import com.shiny.music.ui.screens.settings.DiscordPresenceManager
import com.shiny.music.utils.NetworkConnectivityObserver

import com.shiny.music.utils.YTPlayerUtils
import com.shiny.music.utils.PlaybackHealth
import com.shiny.music.utils.dataStore
import com.shiny.music.utils.get
import com.shiny.music.utils.reportException
import com.shiny.music.widget.ShinyWidgetManager
import com.shiny.music.widget.MusicWidgetReceiver
import dagger.hilt.android.AndroidEntryPoint
import com.shiny.music.utils.isLocalMediaId
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import timber.log.Timber
import java.io.ObjectInputStream
import java.io.ObjectOutputStream
import java.time.LocalDateTime
import javax.inject.Inject
import kotlin.coroutines.coroutineContext
import kotlin.time.Duration.Companion.seconds
import com.shiny.music.utils.getOrNull

private const val INSTANT_SILENCE_SKIP_STEP_MS = 15_000L
private const val INSTANT_SILENCE_SKIP_SETTLE_MS = 350L

data class QueuePageStatus(
    val hasMore: Boolean = false,
    val isLoading: Boolean = false,
    val error: String? = null,
)

class QueueUndo internal constructor(
    val id: Long,
    val title: String?,
    val count: Int,
    internal val removed: List<Pair<Int, MediaItem>>,
    internal val previousOrder: IntArray?,
    internal val itemsAfter: List<MediaItem>,
    internal val pausedQueue: Queue? = null,
)

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@androidx.annotation.OptIn(UnstableApi::class)
@AndroidEntryPoint
class MusicService :
    MediaLibraryService(),
    Player.Listener {
    @Inject
    lateinit var database: MusicDatabase

    @Inject
    lateinit var offlineAvailability: com.shiny.music.ui.liquid.OfflineAvailabilityRepository

    @Inject
    lateinit var lyricsHelper: com.shiny.music.lyrics.LyricsHelper

    private val lyricsRechecked = HashSet<String>()

    @Inject
    lateinit var syncUtils: com.shiny.music.utils.SyncUtils

    @Inject
    lateinit var mediaLibrarySessionCallback: MediaLibrarySessionCallback

    @Inject
    lateinit var equalizerService: EqualizerService

    @Inject
    lateinit var shinyEqStore: com.shiny.music.eq.ShinyEqStore

    @Inject
    lateinit var eqProfileRepository: EQProfileRepository

    @Inject
    lateinit var widgetManager: com.shiny.music.widget.ShinyWidgetManager

    @Inject
    lateinit var together: com.shiny.music.together.TogetherSession

    @Inject
    lateinit var socialPresencePublisher: com.shiny.music.social.SocialPresencePublisher

    @Inject
    lateinit var intelligence: com.shiny.music.intelligence.IntelligenceRepository

    private lateinit var audioManager: AudioManager

    private var wifiLock: android.net.wifi.WifiManager.WifiLock? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var lastAudioFocusState = AudioManager.AUDIOFOCUS_NONE
    private var wasPlayingBeforeAudioFocusLoss = false
    private var pausedUntilFocusReturns = false
    private var hasAudioFocus = false
    private var waitingForDelayedAudioFocus = false
    private var reentrantFocusGain = false
    private var focusGainJob: Job? = null
    private var callHoldJob: Job? = null
    private var audioModeFailureLogged = false
    private var wasPlayingBeforeVolumeMute = false
    private var isPausedByVolumeMute = false

    private val _preferredDeviceId = MutableStateFlow<Int?>(null)
    val preferredDeviceId: kotlinx.coroutines.flow.StateFlow<Int?> = _preferredDeviceId.asStateFlow()

    private var crossfadeEnabled = false
    private var crossfadeDuration = 5000f
    private var crossfadeGapless = true
    private var crossfadeSmart = false
    private var blendTempoRatio = 1f
    private var crossfadeCurveStyle = CrossfadeCurveStyle.EqualPower
    private var crossfadeTriggerJob: Job? = null

    private data class PrebufferedTransition(
        val player: ExoPlayer,
        val targetMediaId: String,
    )
    private var prebuffered: PrebufferedTransition? = null

    private val secondaryPlayerListener = object : Player.Listener {
        override fun onPlayerError(error: PlaybackException) {
            Timber.tag(TAG).e(error, "Secondary player error")
            secondaryPlayer?.stop()
            secondaryPlayer?.clearMediaItems()
            secondaryPlayer = null
        }
    }

    private var scope = CoroutineScope(Dispatchers.Main) + Job()

    private val binder = MusicBinder()

    inner class MusicBinder : Binder() {
        val service: MusicService
            get() = this@MusicService
    }

    private lateinit var connectivityManager: ConnectivityManager
    lateinit var connectivityObserver: NetworkConnectivityObserver
    val waitingForNetworkConnection = MutableStateFlow(false)
    private val isNetworkConnected = MutableStateFlow(false)

    private lateinit var audioQuality: com.shiny.music.constants.AudioQuality
    private lateinit var ipVersion: IpVersion

    private var currentQueue: Queue = EmptyQueue
    var queueTitle: String? = null
    val queuePageStatus = MutableStateFlow(QueuePageStatus())
    val queueSessionId = MutableStateFlow(0L)
    private var queuePageLoadJob: Job? = null
    val queueUndo = MutableStateFlow<QueueUndo?>(null)
    private var queueUndoId = 0L

    val currentMediaMetadata = MutableStateFlow<com.shiny.music.models.MediaMetadata?>(null)
    private val currentSong =
        currentMediaMetadata
            .flatMapLatest { mediaMetadata ->
                database.song(mediaMetadata?.id)
            }.stateIn(scope, SharingStarted.Lazily, null)
    private val currentFormat =
        currentMediaMetadata.flatMapLatest { mediaMetadata ->
            database.format(mediaMetadata?.id)
        }

    lateinit var playerVolume: MutableStateFlow<Float>
    val isMuted = MutableStateFlow(false)

    private fun restorePlayerVolume(volume: Float): Float =
        if (volume.isNaN() || volume <= 0f) 1f else volume.coerceAtMost(1f)

    fun toggleMute() {
        val newMutedState = !isMuted.value
        isMuted.value = newMutedState

        player.volume = if (newMutedState) 0f else playerVolume.value
    }

    fun setMuted(muted: Boolean) {
        isMuted.value = muted

        player.volume = if (muted) 0f else playerVolume.value
    }

    fun setPreferredAudioDevice(deviceId: Int?): Boolean {
        val deviceInfo = deviceId?.let { id ->
            audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).firstOrNull { it.id == id }
        }
        if (deviceId != null && deviceInfo == null) return false
        player.setPreferredAudioDevice(deviceInfo)

        secondaryPlayer?.setPreferredAudioDevice(deviceInfo)
        _preferredDeviceId.value = deviceId
        return true
    }

    private fun preferredAudioDevice(): AudioDeviceInfo? {
        val id = _preferredDeviceId.value ?: return null
        return audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).firstOrNull { it.id == id }
    }

    lateinit var sleepTimer: SleepTimer

    @Inject
    @PlayerCache
    lateinit var playerCache: SimpleCache

    @Inject
    @DownloadCache
    lateinit var downloadCache: SimpleCache

    @Inject
    lateinit var downloadFolderStore: com.shiny.music.downloads.DownloadFolderStore

    lateinit var player: ExoPlayer
        private set
    private var secondaryPlayer: ExoPlayer? = null
    private var fadingPlayer: ExoPlayer? = null
    val isCrossfading = MutableStateFlow(false)

    private var blendOverlapMs = 0L

    @Volatile private var blendInterrupted = false
    private var crossfadeJob: Job? = null

    private lateinit var mediaSession: MediaLibrarySession

    private val playerInitialized = MutableStateFlow(false)
    val isPlayerReady: kotlinx.coroutines.flow.StateFlow<Boolean> = playerInitialized.asStateFlow()

    private val _playerFlow = MutableStateFlow<ExoPlayer?>(null)
    val playerFlow = _playerFlow.asStateFlow()

    private val playerSilenceProcessors = HashMap<Player, SilenceDetectorAudioProcessor>()
    private val playerEqProcessors = HashMap<Player, CustomEqualizerAudioProcessor>()

    private val listenRecorders = HashMap<Player, ListenRecorder>()

    private data class UpNextOrigin(val surface: RecSurface, val source: String?)

    private val upNextOrigins = HashMap<String, UpNextOrigin>()
    private var queueOrigin: PlaybackOrigin? = null
    private var queueHeadPending = false
    private var autoplayRadio = false
    private var lastListenIndex = C.INDEX_UNSET

    private val listenTracker = ListenSessionTracker(
        uptimeMs = android.os.SystemClock::elapsedRealtime,
        wallTimeMs = System::currentTimeMillis,
    ) { draft ->
        intelligence.noteHeard(draft)
        if (!cachedPauseListenHistory && !together.isFollowing) intelligence.record(draft)
    }

    private val instantSilenceSkipEnabled = MutableStateFlow(false)

    private var isAudioEffectSessionOpened = false
    private var loudnessEnhancer: LoudnessEnhancer? = null

    private var fadingLoudnessEnhancer: LoudnessEnhancer? = null

    private var lastPlaybackSpeed = 1.0f
    private var discordUpdateJob: kotlinx.coroutines.Job? = null

    private lateinit var listenBrainz: ListenBrainzScrobbler
    private lateinit var audioscrobbler: com.shiny.music.playback.scrobble.AudioscrobblerScrobbler

    private var cachedRepeatMode: Int = REPEAT_MODE_OFF
    private var cachedShuffleEnabled: Boolean = false
    private var cachedPreloadEnabled: Boolean = true
    private var cachedPreloadLimit: Int = 1
    private var cachedPreloadLyrics: Boolean = true
    @Volatile private var cachedSkipSilence: Boolean = false
    @Volatile private var cachedSkipSilenceInstant: Boolean = false
    @Volatile private var cachedAudioOffload: Boolean = false
    @Volatile private var cachedCrossfadeEnabled: Boolean = false
    @Volatile private var cachedPersistentQueue: Boolean = true
    @Volatile private var cachedAutoLoadMore: Boolean = true

    private var autoplayRequestVersion: Long = 0L
    @Volatile private var cachedDisableLoadMoreWhenRepeatAll: Boolean = false
    @Volatile private var cachedHideExplicit: Boolean = false
    @Volatile private var cachedHideVideoSongs: Boolean = false
    @Volatile private var cachedDataSaver: Boolean = false
    @Volatile private var cachedShufflePlaylistFirst: Boolean = false
    @Volatile private var cachedPersistShuffleAcrossQueues: Boolean = false
    @Volatile private var cachedHistoryDuration: Float = 30f
    @Volatile private var cachedPauseListenHistory: Boolean = false
    @Volatile private var cachedStopOnTaskClear: Boolean = false
    @Volatile private var cachedRememberShuffleAndRepeat: Boolean = true
    @Volatile private var cachedResumeOnBluetoothConnect: Boolean = false
    @Volatile private var cachedSimilarContent: Boolean = true
    @Volatile private var cachedPreventDuplicateTracks: Boolean = false
    @Volatile private var cachedAutoDownloadOnLike: Boolean = false
    @Volatile private var cachedAutoSkipNextOnError: Boolean = true
    @Volatile private var cachedPauseOnMute: Boolean = false
    @Volatile private var cachedDiscordEnabled: Boolean = true
    @Volatile private var cachedDiscordConnected: Boolean = false
    @Volatile private var cachedDiscordShowWhenPaused: Boolean = false
    private var cachedInitialPlayerVolume: Float = 1f
    private var currentWakeMode: Int = C.WAKE_MODE_LOCAL

    private val cachedHideVideoSongsEffective: Boolean
        get() = cachedHideVideoSongs || cachedDataSaver

    private var saveQueueJob: Job? = null

    val automixItems = MutableStateFlow<List<MediaItem>>(emptyList())

    private var originalQueueSize: Int = 0

    private var consecutivePlaybackErr = 0
    private var retryJob: Job? = null
    private var retryCount = 0
    private var silenceSkipJob: Job? = null

    private val songUrlCache = java.util.concurrent.ConcurrentHashMap<String, Pair<String, Long>>()

    private lateinit var urlStore: StreamUrlStore

    private fun forgetStreamUrl(key: String) {
        songUrlCache.remove(key)
        urlStore.remove(key)
    }

    private fun forgetStreamUrlsForMedia(mediaId: String) {
        val prefix = "${mediaId}_"
        songUrlCache.keys.filter { it.startsWith(prefix) }.forEach(::forgetStreamUrl)
    }

    internal fun resumePlayback() {
        if (waitingForNetworkConnection.value && connectivityObserver.isCurrentlyConnected()) {
            isNetworkConnected.value = true
            triggerRetry(resume = true)
            return
        }
        if (player.playbackState == Player.STATE_IDLE && player.mediaItemCount > 0) {
            restoredQueueAwaitingPrepare = false
            player.prepare()
        }
        player.play()
    }

    private val resolveScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    internal val losslessDownloads by lazy { LosslessDownloads(applicationContext) }
    private val audioRoutes = java.util.Collections.synchronizedMap(java.util.WeakHashMap<Player, AudioRoute>())
    private val usbBitPerfect by lazy { UsbBitPerfect(applicationContext) }
    @Volatile private var cachedSelectionMode = LosslessSelectionMode.StrictPriority
    @Volatile private var cachedQualityCeiling = LosslessQualityCeiling.Auto
    @Volatile private var cachedBitPerfectUsb = false

    internal val losslessHealth get() = lossless.healthSnapshots

    internal fun resetLosslessHealth(key: String? = null) {
        resolveScope.launch { lossless.resetSourceHealth(key) }
    }

    internal fun supportsLosslessOutput() = (audioRoutes[player] ?: AudioRoute()).isLosslessOutput(this)

    internal fun usbBitPerfectStatus(): String = usbBitPerfect.status(cachedBitPerfectUsb)

    internal fun signalPath(rate: Int?, bluetoothCodec: String? = null): com.shiny.music.playback.lossless.SignalPath {
        val fx = com.shiny.music.eq.fx.SoundFxEngine
        val effects = buildList {
            if (fx.eqActive.value) add(getString(R.string.path_eq))
            if (fx.enabled.value && !fx.original.value && fxNeedsProcessing(fx.settings.value)) add(getString(R.string.path_effects))
            if (runCatching { loudnessEnhancer?.enabled }.getOrNull() == true) add(getString(R.string.path_levelling))
            if (player.skipSilenceEnabled) add(getString(R.string.path_skip_silence))
            if (player.playbackParameters != PlaybackParameters.DEFAULT) add(getString(R.string.path_speed))
            if (player.volume < 0.999f) add(getString(R.string.path_volume, (player.volume * 100).roundToInt()))
        }
        val route = audioRoutes[player] ?: AudioRoute()
        val path = route.describe(this, rate, effects, bluetoothCodec)
        return if (path.isUsb && usbBitPerfect.isActiveOn(path.deviceId, route.format())) {
            route.describe(this, rate, effects, bluetoothCodec, true)
        } else path
    }

    private fun refreshBitPerfect(rebuild: Boolean = false) {
        val track = audioRoutes[player]?.format()
        if (rebuild && cachedBitPerfectUsb && track != null && player.playbackState == Player.STATE_READY &&
            !isCrossfading.value && handoff?.isActive != true && !together.state.value.active &&
            usbBitPerfect.target(track)?.let { it.encoding != track.encoding } == true
        ) {
            player.seekTo(player.currentPosition)
            return
        }
        usbBitPerfect.apply(cachedBitPerfectUsb, audioRoutes[player]?.format())
    }

    private fun changesSpeed(): Boolean {
        val fx = com.shiny.music.eq.fx.SoundFxEngine
        val settings = fx.settings.value
        return fx.enabled.value && (settings.speed != 1f || settings.playerPitch != 1f)
    }

    internal fun canSaveFlac(id: String): Boolean =
        android.os.Build.VERSION.SDK_INT >= 29 && player.currentMediaItem?.mediaId == id &&
            lossless.canStream() && lossless.prepared(id)?.allowDownload == true

    internal fun saveFlac(id: String) {
        if (!canSaveFlac(id)) return
        val ready = lossless.prepared(id) ?: return
        val track = player.currentMediaItem?.metadata?.let(lossless::complete) ?: return
        if (!losslessDownloads.start(id)) return
        resolveScope.launch {
            var success = false
            try {
                losslessDownloads.save(id, track.title, track.duration, ready) { lossless.canStream() }
                success = true
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                // Signed stream URLs and credentials must never reach crash reports.
            } finally {
                losslessDownloads.finish(id, success)
            }
        }
    }

    private fun preloadNetworkAllowed(): Boolean {
        if (!::connectivityManager.isInitialized) return false
        if (lossless.metered) return true
        return connectivityManager.getNetworkCapabilities(connectivityManager.activeNetwork)
            ?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) == true
    }

    @Volatile private var currentLosslessId: String? = null
    private val lossless: LosslessResolver by lazy {
        LosslessResolver(resolveScope, database::localSongs, FlacSearch(emptyList()),
            losslessDownloads::local, ::preloadNetworkAllowed, { it == currentLosslessId },
            losslessDownloads::duration, database::recognitionHistory,
            ceilingProvider = {
                when (cachedQualityCeiling) {
                    LosslessQualityCeiling.Cd -> QualityCeiling.Cd
                    LosslessQualityCeiling.HiRes -> QualityCeiling.Uncapped
                    LosslessQualityCeiling.Auto -> {
                        val metered = runCatching {
                            ::connectivityManager.isInitialized && connectivityManager.isActiveNetworkMetered
                        }.getOrDefault(false)
                        if (metered) QualityCeiling.Cd else QualityCeiling.Uncapped
                    }
                }
            }) {
            when {
                cachedDataSaver -> FlacStatus.DataSaver
                !isNetworkConnected.value || !::connectivityManager.isInitialized -> FlacStatus.Offline
                !lossless.metered && connectivityManager.isActiveNetworkMetered -> FlacStatus.Metered
                else -> null
            }
        }
    }
    internal val saavnDiscoveryEnabled get() = jioSaavn.enabled
    internal val matchDesk by lazy { MatchDesk(applicationContext) }
    private val saavnCatalogue by lazy { JioSaavnSource(matchDesk) }

    internal fun canBrowseSources() = jioSaavn.canStream() || (lossless.enabled && lossless.canStream() &&
        matchDesk.providers.any { it.hasCatalogue && it.usable })

    internal suspend fun browseMatches(id: String?, query: String): List<CataloguePage> {
        val target = if (id == null) com.shiny.music.playback.lossless.Recording.of(query, "", 0)
        else {
            val track = player.currentMediaItem?.metadata?.takeIf { it.id == id } ?: return emptyList()
            com.shiny.music.playback.lossless.Recording.of(lossless.complete(track))
        }
        val addons = lossless.enabled && lossless.canStream()
        val jio = if (jioSaavn.canStream()) saavnCatalogue else null
        return matchDesk.browse(target, query, jio, addons)
    }

    internal fun changeUpgradePolicy(id: String, policy: UpgradePolicy) {
        matchDesk.policy = policy
        val track = player.currentMediaItem?.metadata?.takeIf { it.id == id } ?: return
        val complete = lossless.complete(track)
        jioSaavn.clear()
        aacTries.reset()
        lossless.recheck(complete)
        if (policy != UpgradePolicy.LosslessOnly) jioSaavn.warm(complete)
        preloadUpcomingItems()
    }

    internal fun changeMatch(id: String, pick: MatchChoice?, reject: Boolean = false) {
        val track = player.currentMediaItem?.metadata?.takeIf { it.id == id } ?: return
        if (pick == null) matchDesk.reset(id, com.shiny.music.playback.lossless.Recording.of(track).artist) else matchDesk.choose(id, pick, reject)
        val complete = lossless.complete(track)
        jioSaavn.reset(id)
        aacTries.reset()
        lossless.recheck(complete)
        if (jioSaavn.canStream(id)) jioSaavn.warm(complete)
    }

    private val jioSaavn: JioSaavnResolver by lazy {
        JioSaavnResolver(
            scope = resolveScope,
            find = saavnCatalogue::lookup,
            currentPick = matchDesk::choice,
            addonAllowed = { id ->
                matchDesk.choice(id)?.takeIf { it.aac }?.let { pick ->
                    lossless.enabled && lossless.canStream() &&
                        matchDesk.providers.any { it.key == pick.source && it.usable }
                }
            },
            canStreamNow = {
                !cachedDataSaver && isNetworkConnected.value && ::connectivityManager.isInitialized
            },
            onReady = { id ->
                scope.launch(Dispatchers.Main) {
                    if (player.currentMediaItem?.mediaId == id) maybeUpgrade()
                }
            },
        )
    }
    private val upgrades = android.util.LruCache<String, LosslessPlayback>(32)
    private data class OpenedAudio(val bytes: Long?, val downloaded: Boolean)
    private val openedAudio = android.util.LruCache<String, OpenedAudio>(48)
    val playbackQuality = MutableStateFlow<PlaybackQuality?>(null)

    private fun selectAudio(id: String, info: FlacInfo?, online: Boolean) {
        if (info == null) {
            upgrades.remove(id)
        } else {
            upgrades.put(id, LosslessPlayback(info, online))
            scope.launch {
                withContext(Dispatchers.IO) { recoverSong(id, isOfflinePlayback = true) }
                if (online) levelWhenKnown(id)
            }
        }
    }

    private suspend fun levelWhenKnown(id: String) {
        val known = withContext(Dispatchers.IO) { database.format(id).first() }
        if (known != null) return
        kotlinx.coroutines.withTimeoutOrNull(8_000) { database.format(id).first { it != null } } ?: return
        if (player.currentMediaItem?.mediaId == id) setupLoudnessEnhancer()
    }

    override fun onTracksChanged(tracks: androidx.media3.common.Tracks) {
        val quality = activeQuality(tracks)
        playbackQuality.value = quality
        if (cachedBitPerfectUsb) refreshBitPerfect()
        if (isAudioEffectSessionOpened && player.currentMediaItem?.mediaId?.isLocalMediaId() == true) setupLoudnessEnhancer()
    }

    private fun selectedAudioFormat(tracks: androidx.media3.common.Tracks): androidx.media3.common.Format? {
        val group = tracks.groups.firstOrNull { it.type == C.TRACK_TYPE_AUDIO && it.isSelected } ?: return null
        return (0 until group.length).firstOrNull(group::isTrackSelected)?.let(group::getTrackFormat)
    }

    private fun replayGainDb(): Float? =
        ReplayGain.from(selectedAudioFormat(player.currentTracks)?.metadata)?.gainDb(album = playsAlbumInOrder())

    private fun playsAlbumInOrder(): Boolean {
        val current = player.currentMediaItem ?: return false
        if (player.shuffleModeEnabled) return false
        return listOf(player.previousMediaItemIndex, player.nextMediaItemIndex)
            .any { it != C.INDEX_UNSET && it != player.currentMediaItemIndex && sameAlbum(current, player.getMediaItemAt(it)) }
    }

    private fun sameAlbum(first: MediaItem, second: MediaItem): Boolean {
        val title = first.mediaMetadata.albumTitle ?: return false
        if (title != second.mediaMetadata.albumTitle) return false
        if (!first.mediaId.isLocalMediaId()) return true
        val firstId = first.metadata?.album?.id
        return second.mediaId.isLocalMediaId() && firstId != null && firstId == second.metadata?.album?.id
    }

    private fun currentFileHasAlbumTag(): Boolean {
        val tags = selectedAudioFormat(player.currentTracks)?.metadata ?: return false
        return !androidx.media3.common.MediaMetadata.Builder().populateFromMetadata(tags).build().albumTitle.isNullOrBlank()
    }

    private fun activeQuality(tracks: androidx.media3.common.Tracks): PlaybackQuality? {
        val item = player.currentMediaItem ?: return null
        val id = item.mediaId
        val group = tracks.groups.firstOrNull { it.type == C.TRACK_TYPE_AUDIO && it.isSelected } ?: return null
        val format = group.getTrackFormat((0 until group.length).firstOrNull(group::isTrackSelected) ?: return null)
        val codec = streamCodec(format.sampleMimeType ?: return null)
        val upgrade = upgrades.get(id)?.takeIf { it.info.codec == codec }
        val isAacUpgrade = upgrade?.info?.codec == "AAC"
        val local = id.isLocalMediaId() || upgrade?.online == false
        val original = if (upgrade == null) openedAudio.get(id) else null
        val bytes = upgrade?.info?.bytes ?: original?.bytes
        val durationMs = player.duration.takeIf { it > 0 } ?: (item.metadata?.duration ?: 0) * 1000L
        val info = upgrade?.info ?: if (local && durationMs > 0) {
            val seconds = ((durationMs + 500) / 1000).toInt()
            format.initializationData.firstNotNullOfOrNull { header ->
                when (codec) {
                    "FLAC" -> FlacInfo.parse(header, seconds)
                    "ALAC" -> FlacInfo.alac(header, format.sampleRate, durationMs * 1000, seconds)
                    else -> null
                }
            }
        } else null
        val reported = format.averageBitrate.takeIf { it > 0 }
        val estimated = averageBitrate(bytes, durationMs)
        val provider = when {
            local -> "File on this device"
            upgrade != null -> upgrade.info.provider ?: "Online FLAC"
            original?.downloaded == true -> "YouTube Music · Download"
            else -> "YouTube Music"
        }
        val status = when {
            local || (upgrade != null && !isAacUpgrade) -> null
            original?.downloaded == true -> FlacStatus.Download
            isAacUpgrade && !lossless.enabled -> null
            else -> item.metadata?.let { tag ->
                lossless.rememberDuration(tag, durationMs)
                val track = lossless.complete(tag)
                val state = lossless.status(track)
                if ((state == FlacStatus.Searching && lossless.statuses.value[id] == null) ||
                    (state == FlacStatus.Expired && player.isPlaying)
                ) {
                    resolveScope.launch { lossless.warm(track) }
                }
                if (isAacUpgrade && state !in setOf(
                        FlacStatus.Searching,
                        FlacStatus.Retrying,
                        FlacStatus.Switching,
                        FlacStatus.Ready,
                    )
                ) null else state
            } ?: if (isAacUpgrade) null else FlacStatus.Metadata
        }
        if (!local && upgrade == null && original?.downloaded != true && jioSaavn.canStream(id) &&
            lossless.prepared(id) == null
        ) {
            item.metadata?.let { tag ->
                lossless.rememberDuration(tag, durationMs)
                val track = lossless.complete(tag)
                jioSaavn.warm(track)
            }
        }
        return PlaybackQuality(
            id, provider, codec, format.sampleRate.takeIf { it > 0 } ?: info?.rate,
            info?.bits?.takeIf { it > 0 } ?: rawBits(format.pcmEncoding).takeIf { codec == "PCM" }, reported ?: estimated, reported == null && estimated != null,
            format.channelCount.takeIf { it > 0 }, bytes, status, status?.let { lossless.provider(id) },
            verified = codec == "PCM" || info != null && info.codec != "AAC" && (format.sampleRate <= 0 || format.sampleRate == info.rate),
            online = upgrade?.online == true,
            skippedSources = lossless.skipped(id),
        )
    }

    fun retryFlac(id: String) {
        val track = player.currentMediaItem?.metadata ?: return
        if (track.id == id && playbackQuality.value?.status?.canRetry == true) {
            lossless.retry(lossless.complete(track))
            if (lossless.statuses.value[id] == FlacStatus.Ready) {
                playbackQuality.value = activeQuality(player.currentTracks)
                switchToPreparedFlac(id)
            }
        }
    }

    // Explicit user action only. A device with a single usable decoder can still play
    // the verified stream, with a short rebuffer at the current timestamp.
    fun playPreparedFlacNow(id: String) {
        val current = player
        if (current.currentMediaItem?.mediaId != id || isCrossfading.value || together.state.value.active ||
            handoff?.isActive == true || playbackQuality.value?.status?.canReuseMatch != true ||
            lossless.prepared(id) == null || !lossless.canStream()
        ) return
        val index = current.currentMediaItemIndex
        val position = current.currentPosition.coerceAtLeast(0)
        lossless.report(id, FlacStatus.Ready)
        current.stop()
        current.seekTo(index, position)
        current.prepare()
    }
    private var autoLossless = false
    private var handoff: Job? = null

    private fun maybeUpgrade() {
        if (!isRunning || !player.isPlaying || handoff?.isActive == true) return
        val quality = playbackQuality.value ?: return
        if (autoLossless && quality.status == FlacStatus.Ready) switchToPreparedFlac(quality.id, automatic = true)
        if (handoff?.isActive != true) maybeUseJioSaavn(quality)
    }

    private val aacTries = SwitchTries()
    private val flacTries = SwitchTries()

    private fun maybeUseJioSaavn(quality: PlaybackQuality) {
        val id = quality.id
        if (matchDesk.policy == UpgradePolicy.LosslessOnly) return
        if (matchDesk.policy == UpgradePolicy.PreferLossless &&
            quality.status in listOf(FlacStatus.Searching, FlacStatus.Retrying, FlacStatus.Switching)) return
        val duration = player.duration
        val prepared = jioSaavn.ready(id) ?: return
        if (duration <= 0) return
        val incoming = prepared.length * 8000L / duration
        val playing = upgrades.get(id)
        if (playing?.info?.bytes == prepared.length) return
        if (playing == null && matchDesk.choice(id) == null &&
            ((quality.bitrate ?: 0) >= incoming || (quality.bitrate ?: 0) <= 0 && incoming < 256_000)) return
        if (player.currentMediaItem?.mediaId != id || quality.lossless ||
            openedAudio.get(id)?.downloaded == true || jioSaavn.ready(id) == null || lossless.prepared(id) != null || aacTries.spent(id)
        ) return
        switchToPreparedFlac(id, automatic = true, aacOnly = true)
    }

    private fun noteAacSwitchFailure(id: String, cost: Int) {
        if (!aacTries.failed(id, cost)) return
        scope.launch {
            delay(5_000)
            maybeUpgrade()
        }
    }

    private fun trySwitchingToFlacLater(id: String, failure: FlacStatus) {
        if (!failure.canSwitchAgain || !flacTries.failed(id)) return
        scope.launch {
            delay(8_000)
            if (lossless.statuses.value[id] == failure && lossless.prepared(id) != null) lossless.report(id, FlacStatus.Ready)
        }
    }

    fun switchToPreparedFlac(id: String, automatic: Boolean = false, aacOnly: Boolean = false) {
        val old = player
        val index = old.currentMediaItemIndex
        val settings = old.playbackParameters
        fun valid() = isRunning && player === old && old.currentMediaItem?.mediaId == id &&
            old.currentMediaItemIndex == index && old.isPlaying && !isCrossfading.value &&
            !together.state.value.active && prebuffered == null && (aacOnly || !automatic || autoLossless) &&
            old.playbackParameters == settings && old.duration - old.currentPosition > 8_000 &&
            (sleepTimer.triggerTime < 0 || sleepTimer.triggerTime - System.currentTimeMillis() > 10_000) &&
            if (aacOnly) {
                matchDesk.policy != UpgradePolicy.LosslessOnly && jioSaavn.canStream(id) && jioSaavn.ready(id) != null &&
                    lossless.prepared(id) == null && playbackQuality.value?.lossless != true
            } else {
                lossless.online && isNetworkConnected.value && !cachedDataSaver
            }
        val canStart = if (aacOnly) {
            handoff?.isActive != true && jioSaavn.ready(id) != null && valid()
        } else {
            handoff?.isActive != true && playbackQuality.value?.status == FlacStatus.Ready &&
                lossless.prepared(id) != null && valid() && lossless.canStream()
        }
        if (!canStart) return
        val acceptedMimes = if (aacOnly) setOf("audio/mp4a-latm", "audio/aac") else setOf("audio/flac", "audio/alac")
        handoff = scope.launch {
            if (!valid()) return@launch
            if (!aacOnly) lossless.report(id, FlacStatus.Switching)
            var candidate: ExoPlayer? = null
            var stagedLoudness: LoudnessEnhancer? = null
            val promoted = java.util.concurrent.atomic.AtomicBoolean()
            val selected = java.util.concurrent.atomic.AtomicReference<FlacInfo?>()
            var cancelled = false
            var failure = FlacStatus.SwitchSetup
            try {
                val next = createExoPlayer(staging = true) { mediaId, info, online ->
                    if (promoted.get() || mediaId != id) selectAudio(mediaId, info, online)
                    else if (online) selected.set(info)
                }
                candidate = next
                next.volume = 0f
                next.setOffloadEnabled(false)
                stagedLoudness = runCatching {
                    loudnessEnhancer?.takeIf { it.enabled }?.let { current ->
                        LoudnessEnhancer(next.audioSessionId).apply {
                            setTargetGain(current.targetGain.roundToInt())
                            enabled = true
                        }
                    }
                }.getOrNull()
                val items = List(old.mediaItemCount) { old.getMediaItemAt(it) }
                val order = currentPlayOrder()
                next.setMediaItems(items, index, old.currentPosition)
                if (order.size == items.size) next.setShuffleOrder(DefaultShuffleOrder(order, System.currentTimeMillis()))
                next.repeatMode = old.repeatMode
                next.shuffleModeEnabled = old.shuffleModeEnabled
                val reason = alignAndBlend(old, next, ::blendTargetVolume, ::valid, acceptedMimes = acceptedMimes)
                if (reason != null) {
                    failure = reason
                    return@launch
                }
                val info = selected.get() ?: return@launch
                val streamStillAllowed = if (aacOnly) jioSaavn.canStream(id) else lossless.canStream()
                if (!valid() || !streamStillAllowed || old.mediaItemCount != items.size ||
                    items.indices.any { items[it] != old.getMediaItemAt(it) } ||
                    !order.contentEquals(currentPlayOrder())
                ) return@launch
                next.repeatMode = old.repeatMode
                next.shuffleModeEnabled = old.shuffleModeEnabled
                (mediaSession as MediaSession).player = next
                promoted.set(true)
                closeAudioEffectSession()
                loudnessEnhancer = stagedLoudness
                stagedLoudness = null
                old.removeListener(this@MusicService)
                old.removeListener(sleepTimer)
                listenRecorders.remove(old)?.let { recorder ->
                    recorder.transferTo(next)
                    listenRecorders[next] = recorder
                }
                player = next
                _playerFlow.value = next
                next.addListener(this@MusicService)
                sleepTimer.player = next
                next.addListener(sleepTimer)
                listenBrainz.attach(next, sameRecording = true)
                audioscrobbler.attach(next, sameRecording = true)
                selectAudio(id, info, true)
                onTracksChanged(next.currentTracks)
                openAudioEffectSession()
                scheduleCrossfade()
            } catch (e: kotlinx.coroutines.CancellationException) {
                cancelled = true
                throw e
            } catch (e: Exception) {
                Timber.tag(TAG).w(e, "Could not transfer audio to ${if (aacOnly) "JioSaavn AAC" else "FLAC"}")
            } finally {
                runCatching { stagedLoudness?.release() }
                val switched = player === candidate
                if (!switched && isRunning && player === old && !isCrossfading.value) old.volume = blendTargetVolume()
                val discard = if (switched) old else candidate
                discard?.let {
                    playerSilenceProcessors.remove(it)
                    playerEqProcessors.remove(it)?.let { processor -> equalizerService.removeAudioProcessor(processor) }
                    runCatching { it.release() }
                }
                if (aacOnly && !switched && !cancelled && valid()) noteAacSwitchFailure(id, cost = if (failure == FlacStatus.SwitchSource) 2 else 1)
                if (!aacOnly && lossless.statuses.value[id] == FlacStatus.Switching) {
                    val failed = !switched && !cancelled && valid()
                    lossless.report(id, if (failed) failure else FlacStatus.Ready)
                    if (failed && automatic) trySwitchingToFlacLater(id, failure)
                }
            }
        }
    }

    private val inFlightResolves =
        java.util.concurrent.ConcurrentHashMap<String, Deferred<Result<YTPlayerUtils.PlaybackData>>>()

    private val bypassCacheForQualityChange = mutableSetOf<String>()

    private var currentMediaIdRetryCount = mutableMapOf<String, Int>()
    private val MAX_RETRY_PER_SONG = 3
    private val RETRY_DELAY_MS = 1000L

    private val recentlyFailedSongs = mutableSetOf<String>()
    private var failedSongsClearJob: Job? = null
    private var retryBudgetJob: Job? = null

    private val screenStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF, Intent.ACTION_SCREEN_ON -> scheduleDiscordPresenceSync()
            }
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> offerLockScreen()
                Intent.ACTION_SCREEN_ON -> com.shiny.music.ui.liquid.lockscreen.LockScreenGate.onScreenOn(context, ::isPhoneCallActive)
                Intent.ACTION_USER_PRESENT -> com.shiny.music.ui.liquid.lockscreen.LockScreenGate.onUnlocked(context)
            }
        }
    }

    private fun offerLockScreen() {
        if (!::player.isInitialized) return
        com.shiny.music.ui.liquid.lockscreen.LockScreenGate.onScreenOff(
            context = this,
            playing = player.playWhenReady && (player.playbackState == Player.STATE_READY || player.playbackState == Player.STATE_BUFFERING),
            hasSong = player.currentMediaItem != null,
            calling = ::isPhoneCallActive,
            artwork = player.currentMediaItem?.metadata?.thumbnailUrl,
        )
    }

    private val audioDeviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            super.onAudioDevicesAdded(addedDevices)
            if (cachedBitPerfectUsb) refreshBitPerfect(rebuild = true)
            val hasBluetooth = addedDevices?.any { CallAudioPolicy.isMusicHeadphones(it.type) } == true

            if (hasBluetooth && !isPhoneCallActive()) {
                if (cachedResumeOnBluetoothConnect) {
                    val canResume = player.playbackState == Player.STATE_READY ||
                        (player.playbackState == Player.STATE_IDLE && player.mediaItemCount > 0 &&
                            (restoredQueueAwaitingPrepare || player.playerError != null))
                    if (canResume && !player.isPlaying) {
                        resumePlayback()
                    }
                }
            }
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            super.onAudioDevicesRemoved(removedDevices)
            if (cachedBitPerfectUsb) refreshBitPerfect()

            val chosen = _preferredDeviceId.value ?: return
            if (removedDevices?.any { it.id == chosen } == true) setPreferredAudioDevice(null)
        }
    }

    override fun startForegroundService(service: Intent): android.content.ComponentName? {
        return try {
            super.startForegroundService(service)
        } catch (e: Exception) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && e is android.app.ForegroundServiceStartNotAllowedException) {
                Timber.e(e, "Suppressed ForegroundServiceStartNotAllowedException in MusicService")
                null
            } else {
                throw e
            }
        }
    }

    private var notificationProvider: ShinyNotificationProvider? = null

    private var foregroundSettleJob: Job? = null

    private fun placeholderNotification(): Notification {
        getSystemService(NotificationManager::class.java)?.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                getString(R.string.music_player),
                NotificationManager.IMPORTANCE_LOW
            )
        )
        val pending = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.music_player))
            .setContentText("")
            .setSmallIcon(R.drawable.music_note)
            .setContentIntent(pending)
            .setOngoing(true)
            .build()
    }

    private fun enterForeground(): Exception? = try {
        startForeground(NOTIFICATION_ID, notificationProvider?.latest ?: placeholderNotification())
        null
    } catch (e: Exception) {
        Timber.tag(TAG).e(e, "Could not enter the foreground")
        e
    }

    private fun answerForegroundStart() {
        if (isPlaybackOngoing) return
        enterForeground()
        foregroundSettleJob?.cancel()
        foregroundSettleJob = scope.launch {
            delay(FOREGROUND_SETTLE_MS)
            if (!shuttingDown && !isPlaybackOngoing && !player.playWhenReady) onUpdateNotification(mediaSession, false)
        }
    }

    private fun stopSelfSafely() {
        foregroundSettleJob?.cancel()
        if (!isPlaybackOngoing) enterForeground()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun seedCachedPreferences() {
        val prefs = runCatching {
            runBlocking(Dispatchers.IO) { dataStore.data.first() }
        }.getOrNull() ?: return
        fun <T> read(key: androidx.datastore.preferences.core.Preferences.Key<T>, default: T): T =
            runCatching { prefs[key] }.getOrNull() ?: default

        cachedRepeatMode = read(RepeatModeKey, REPEAT_MODE_OFF)
        cachedShuffleEnabled = read(ShuffleModeKey, false)
        cachedSkipSilence = read(SkipSilenceKey, false)
        cachedSkipSilenceInstant = read(SkipSilenceInstantKey, false)
        cachedAudioOffload = read(AudioOffload, false)
        cachedCrossfadeEnabled = read(CrossfadeEnabledKey, false) ||
            runCatching { prefs[CrossfadeTransitionModeKey] }.getOrNull().toEnum(CrossfadeTransitionMode.Off) != CrossfadeTransitionMode.Off
        cachedPersistentQueue = read(PersistentQueueKey, true)
        cachedAutoLoadMore = read(AutoLoadMoreKey, true)
        cachedDisableLoadMoreWhenRepeatAll = read(DisableLoadMoreWhenRepeatAllKey, false)
        cachedHideExplicit = read(HideExplicitKey, false)
        cachedHideVideoSongs = read(HideVideoSongsKey, false)
        cachedDataSaver = read(com.shiny.music.constants.DataSaverEnabledKey, false)
        lossless.configure(
            read(PreferLossless, false), read(OnlineLossless, false),
            read(MeteredLossless, false),
        )
        jioSaavn.configure(read(JioSaavnEnabledKey, false))
        cachedShufflePlaylistFirst = read(ShufflePlaylistFirstKey, false)
        cachedPersistShuffleAcrossQueues = read(PersistentShuffleAcrossQueuesKey, false)
        cachedHistoryDuration = read(HistoryDuration, 30f)
        cachedPauseListenHistory = read(PauseListenHistoryKey, false)
        cachedStopOnTaskClear = read(StopMusicOnTaskClearKey, false)
        cachedPreloadLyrics = read(PreloadLyricsEnabledKey, true)
        cachedPreloadLimit = read(PreloadNextSongLimitKey, 1)
        cachedPreloadEnabled = if (cachedDataSaver) false else read(PreloadNextSongEnabledKey, true)
        cachedRememberShuffleAndRepeat = read(RememberShuffleAndRepeatKey, true)
        cachedResumeOnBluetoothConnect = read(ResumeOnBluetoothConnectKey, false)
        cachedSimilarContent = read(SimilarContent, true)
        cachedPreventDuplicateTracks = read(PreventDuplicateTracksInQueueKey, false)
        cachedAutoDownloadOnLike = read(AutoDownloadOnLikeKey, false)
        cachedAutoSkipNextOnError = read(AutoSkipNextOnErrorKey, true)
        cachedPauseOnMute = read(PauseOnMute, false)
        cachedDiscordEnabled = read(EnableDiscordRPCKey, true)
        cachedDiscordConnected = !read(DiscordTokenKey, "").isNullOrBlank()
        cachedDiscordShowWhenPaused = read(DiscordShowWhenPausedKey, false)
        cachedInitialPlayerVolume = read(PlayerVolumeKey, 1f)
        val rawQuality = runCatching { prefs[AudioQualityKey] }.getOrNull().toEnum(com.shiny.music.constants.AudioQuality.OPUS)
        audioQuality = if (cachedDataSaver) com.shiny.music.constants.AudioQuality.OPUS else rawQuality
        ipVersion = runCatching { prefs[IpVersionKey] }.getOrNull().toEnum(IpVersion.AUTO)
    }

    private fun observeCachedPreferences() {
        dataStore.data.distinctUntilChanged().collect(scope) { prefs ->
            fun <T> read(key: androidx.datastore.preferences.core.Preferences.Key<T>, default: T): T =
                runCatching { prefs[key] }.getOrNull() ?: default

            cachedSkipSilence = read(SkipSilenceKey, false)
            cachedSkipSilenceInstant = read(SkipSilenceInstantKey, false)
            cachedAudioOffload = read(AudioOffload, false)
            cachedCrossfadeEnabled = read(CrossfadeEnabledKey, false) ||
                runCatching { prefs[CrossfadeTransitionModeKey] }.getOrNull().toEnum(CrossfadeTransitionMode.Off) != CrossfadeTransitionMode.Off
            cachedPersistentQueue = read(PersistentQueueKey, true)
            updateAutoplayEnabled(read(AutoLoadMoreKey, true))
            cachedDisableLoadMoreWhenRepeatAll = read(DisableLoadMoreWhenRepeatAllKey, false)
            cachedHideExplicit = read(HideExplicitKey, false)
            cachedHideVideoSongs = read(HideVideoSongsKey, false)
            val dataSaver = read(com.shiny.music.constants.DataSaverEnabledKey, false)
            cachedDataSaver = dataSaver
            lossless.configure(
                read(PreferLossless, false), read(OnlineLossless, false),
                read(MeteredLossless, false),
            )
            jioSaavn.configure(read(JioSaavnEnabledKey, false))
            cachedShufflePlaylistFirst = read(ShufflePlaylistFirstKey, false)
            cachedPersistShuffleAcrossQueues = read(PersistentShuffleAcrossQueuesKey, false)
            cachedHistoryDuration = read(HistoryDuration, 30f)
            cachedPauseListenHistory = read(PauseListenHistoryKey, false)
            listenRecorders.values.forEach { it.setAllowed(!cachedPauseListenHistory) }
            cachedStopOnTaskClear = read(StopMusicOnTaskClearKey, false)
            cachedRepeatMode = read(RepeatModeKey, REPEAT_MODE_OFF)
            cachedShuffleEnabled = read(ShuffleModeKey, false)
            cachedPreloadEnabled = if (dataSaver) false else read(PreloadNextSongEnabledKey, true)
            cachedPreloadLimit = read(PreloadNextSongLimitKey, 1)
            cachedPreloadLyrics = read(PreloadLyricsEnabledKey, true)
            if (::player.isInitialized && player.isPlaying) {
                if (!cachedPreloadEnabled || !lossless.canStream()) clearFlacPreload()
                else if (upcomingFlacIds.isEmpty()) preloadUpcomingItems()
                if (!cachedPreloadEnabled || !jioSaavn.canStream()) clearSaavnPreload()
                else if (upcomingSaavnIds.isEmpty()) preloadUpcomingItems()
            }
            cachedRememberShuffleAndRepeat = read(RememberShuffleAndRepeatKey, true)
            cachedResumeOnBluetoothConnect = read(ResumeOnBluetoothConnectKey, false)
            cachedSimilarContent = read(SimilarContent, true)
            cachedPreventDuplicateTracks = read(PreventDuplicateTracksInQueueKey, false)
            cachedAutoDownloadOnLike = read(AutoDownloadOnLikeKey, false)
            cachedAutoSkipNextOnError = read(AutoSkipNextOnErrorKey, true)
            cachedPauseOnMute = read(PauseOnMute, false)
            cachedDiscordEnabled = read(EnableDiscordRPCKey, true)
            cachedDiscordConnected = !read(DiscordTokenKey, "").isNullOrBlank()
            cachedDiscordShowWhenPaused = read(DiscordShowWhenPausedKey, false)
        }
    }

    override fun onCreate() {
        enterForeground()?.let(::reportException)
        super.onCreate()
        isRunning = true

        seedCachedPreferences()
        observeCachedPreferences()

        com.shiny.music.eq.fx.SoundFxEngine.init(this)

        setListener(object : Listener {
            override fun onForegroundServiceStartNotAllowedException() {
                Timber.tag(TAG).e("ForegroundServiceStartNotAllowedException caught by MediaSessionService listener")
                reportException(Exception("ForegroundServiceStartNotAllowedException caught by MediaSessionService listener"))
            }
        })

        playerInitialized.value = false

        val provider = ShinyNotificationProvider(
            this,
            { NOTIFICATION_ID },
            CHANNEL_ID,
            R.string.music_player
        ).apply { setSmallIcon(R.drawable.music_note) }
        notificationProvider = provider
        setMediaNotificationProvider(provider)
        player = createExoPlayer()
        resolveScope.launch {
            ProviderStore.revision.collect {
                val sources = runCatching { ProviderStore.read(this@MusicService) }.getOrDefault(emptyList())
                val modulesDir = java.io.File(noBackupFilesDir, "js-modules")
                val providers = sources.filter { it.enabled && it.valid() }.map {
                    it.provider(cacheDir, modulesDir, desk = matchDesk) { (audioRoutes[player] ?: AudioRoute()).isLosslessOutput(this@MusicService) }
                }
                matchDesk.providers = providers
                lossless.replaceSearch(
                    FlacSearch(
                        providers = providers,
                        desk = matchDesk,
                        missRoot = java.io.File(cacheDir, "flac-misses"),
                        selectionMode = cachedSelectionMode,
                    ),
                )
                withContext(Dispatchers.Main) {
                    clearFlacPreload()
                    if (player.isPlaying) preloadUpcomingItems()
                }
            }
        }
        _playerFlow.value = player
        player.addListener(this@MusicService)
        resolveScope.launch(Dispatchers.Main) {
            combine(
                lossless.statuses,
                lossless.providerChanges,
                isNetworkConnected,
                dataStore.data.map {
                    listOf(
                        it[PreferLossless],
                        it[OnlineLossless],
                        it[MeteredLossless],
                        it[com.shiny.music.constants.DataSaverEnabledKey],
                        it[AutoLossless],
                        it[LosslessSelectionModeKey],
                        it[LosslessQualityCeilingKey],
                        it[BitPerfectUsbKey],
                        it[JioSaavnEnabledKey],
                    )
                }.distinctUntilChanged(),
            ) { _, _, _, prefs ->
                val modeName = prefs[5] as? String
                val ceilingName = prefs[6] as? String
                val usbOn = prefs[7] as? Boolean ?: false
                Triple(
                    (prefs[4] as? Boolean) ?: true,
                    LosslessSelectionMode.entries.firstOrNull { it.name == modeName } ?: LosslessSelectionMode.StrictPriority,
                    (LosslessQualityCeiling.entries.firstOrNull { it.name == ceilingName } ?: LosslessQualityCeiling.Auto) to usbOn,
                )
            }.collect { (auto, mode, ceilingAndUsb) ->
                autoLossless = auto
                val ceilingChanged = cachedQualityCeiling != ceilingAndUsb.first
                cachedSelectionMode = mode
                cachedQualityCeiling = ceilingAndUsb.first
                val usbChanged = cachedBitPerfectUsb != ceilingAndUsb.second
                cachedBitPerfectUsb = ceilingAndUsb.second
                lossless.setSelectionMode(mode, ceilingChanged)
                val q = activeQuality(player.currentTracks)
                playbackQuality.value = q
                if (player.isPlaying && upcomingFlacIds.any { lossless.statuses.value[it] == FlacStatus.Expired }) preloadUpcomingItems()
                refreshBitPerfect(rebuild = usbChanged)
                if (usbChanged && isAudioEffectSessionOpened) setupLoudnessEnhancer()
                maybeUpgrade()
            }
        }

        player.addAnalyticsListener(object : androidx.media3.exoplayer.analytics.AnalyticsListener {
            override fun onAudioPositionAdvancing(
                eventTime: androidx.media3.exoplayer.analytics.AnalyticsListener.EventTime,
                playoutStartSystemTimeMs: Long,
            ) {
                com.shiny.music.utils.PlaybackTrace.audible()

                Timber.tag("fix403").d("audio.advancing item=${player.currentMediaItem?.mediaId}")
            }
        })
        sleepTimer = SleepTimer(scope, player, ::stayPaused)
        player.addListener(sleepTimer)
        listenBrainz = ListenBrainzScrobbler(this) { scope }.also { it.attach(player) }
        audioscrobbler = com.shiny.music.playback.scrobble.AudioscrobblerScrobbler(this) { scope }.also { it.attach(player) }
        playerInitialized.value = true
        Timber.tag(TAG).d("Player successfully initialized")

        socialPresencePublisher.attach(::socialPlaybackSnapshot)
        together.state
            .map { it.room?.code }
            .distinctUntilChanged()
            .collect(scope) { socialPresencePublisher.notifyChanged() }

        combine(
            com.shiny.music.eq.fx.SoundFxEngine.settings,
            com.shiny.music.eq.fx.SoundFxEngine.original,
            com.shiny.music.eq.fx.SoundFxEngine.enabled,
            together.state.map { it.active }.distinctUntilChanged(),
            _playerFlow,
        ) { _, _, _, _, current -> current }
            .collectLatest(scope) { current -> if (current != null) glideToFxParameters(current) }

        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        abandonAudioFocus()
        setupAudioFocusRequest()

        mediaLibrarySessionCallback.apply {
            toggleLike = ::toggleLike
            toggleStartRadio = ::toggleStartRadio
            toggleLibrary = ::toggleLibrary
            onExternalCommand = { preview.commanded(it) }
        }
        mediaSession =
            MediaLibrarySession
                .Builder(this, player, mediaLibrarySessionCallback)
                .setId("shiny-${java.util.UUID.randomUUID()}")
                .setSessionActivity(
                    PendingIntent.getActivity(
                        this,
                        0,
                        Intent(this, MainActivity::class.java),
                        PendingIntent.FLAG_IMMUTABLE,
                    ),
                ).setBitmapLoader(CoilBitmapLoader(this, scope))
                .build()
        player.repeatMode = cachedRepeatMode

        if (cachedRememberShuffleAndRepeat) {
            player.shuffleModeEnabled = cachedShuffleEnabled
        }

        holdSelfController()

        connectivityManager = getSystemService()!!
        connectivityObserver = NetworkConnectivityObserver(this)

        val screenStateFilter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        registerReceiver(screenStateReceiver, screenStateFilter)

        audioManager.registerAudioDeviceCallback(audioDeviceCallback, null)

        com.shiny.music.utils.StreamHttp.ipVersion = ipVersion
        urlStore = StreamUrlStore(this)
        scope.launch(Dispatchers.IO) {
            val restored = urlStore.restore()

            restored.forEach { (key, entry) -> songUrlCache.putIfAbsent(key, entry) }
            Timber.tag(TAG).d("Restored ${restored.size} stream URLs from disk")
        }
        PlaybackPrewarm.target = prewarmTarget
        playerVolume = MutableStateFlow(restorePlayerVolume(cachedInitialPlayerVolume))

        scope.launch {
            shinyEqStore.eq.collect { eqSettings ->
                val parametric = shinyEqStore.design(eqSettings)
                com.shiny.music.eq.fx.SoundFxEngine.setEqActive(parametric != null)
                equalizerService.applyParametric(parametric)
            }
        }

        scope.launch {
            connectivityObserver.networkStatus.collect { isConnected ->
                isNetworkConnected.value = isConnected
                if (!isConnected) clearFlacPreload()
                else if (player.isPlaying) preloadUpcomingItems()
                if (isConnected && waitingForNetworkConnection.value) {
                    triggerRetry(resume = player.playWhenReady)
                }

                if (isConnected) scheduleDiscordPresenceSync()
            }
        }

        scope.launch {
            dataStore.data
                .map { prefs ->
                    listOf(
                        runCatching { prefs[EnableDiscordRPCKey] }.getOrNull(),
                        runCatching { prefs[DiscordTokenKey] }.getOrNull(),
                        runCatching { prefs[DiscordShowWhenPausedKey] }.getOrNull(),
                        runCatching { prefs[DiscordListenAlongButtonKey] }.getOrNull(),
                    )
                }
                .distinctUntilChanged()
                .collect { values ->
                    cachedDiscordEnabled = values[0] != false
                    cachedDiscordConnected = !(values[1] as? String).isNullOrBlank()
                    cachedDiscordShowWhenPaused = values[2] == true
                    scheduleDiscordPresenceSync(delayMs = 0L)
                }
        }

        var isFirstQualityEmit = true
        scope.launch {
            dataStore.data
                .map { 
                    val qualityStr = it.getOrNull(AudioQualityKey)
                    val quality = qualityStr?.let { value ->
                        com.shiny.music.constants.AudioQuality.entries.find { enumVal -> enumVal.name == value }
                    } ?: com.shiny.music.constants.AudioQuality.OPUS
                    val dataSaver = it[com.shiny.music.constants.DataSaverEnabledKey] ?: false
                    if (dataSaver) com.shiny.music.constants.AudioQuality.OPUS else quality
                }
                .distinctUntilChanged()
                .collect { newQuality ->
                    val oldQuality = audioQuality
                    audioQuality = newQuality

                    if (isFirstQualityEmit) {
                        isFirstQualityEmit = false
                        Timber.tag("MusicService").i("QUALITY INIT: $newQuality")
                        return@collect
                    }

                    Timber.tag("MusicService").i("QUALITY CHANGED: $oldQuality -> $newQuality")

                    Timber.tag("MusicService").i("QUALITY CHANGED: $oldQuality -> $newQuality. Will take effect starting from the next song.")

                    val currentMediaId = player.currentMediaItem?.mediaId
                    val currentCachedEntry = currentMediaId?.let { mediaId ->
                        songUrlCache.filter { it.key.startsWith("${mediaId}_") }
                    }
                    songUrlCache.clear()
                    urlStore.clear()
                    if (currentCachedEntry != null) {
                        songUrlCache.putAll(currentCachedEntry)
                    }

                    preloadJob?.cancel()
                    preloadUpcomingItems()
                }
        }

        scope.launch {
            dataStore.data
                .map { it.getOrNull(IpVersionKey)?.toEnum(IpVersion.AUTO) ?: IpVersion.AUTO }
                .distinctUntilChanged()
                .collect { newIpVersion ->
                    val oldIpVersion = ipVersion
                    ipVersion = newIpVersion
                    com.shiny.music.utils.StreamHttp.ipVersion = newIpVersion

                    if (isFirstQualityEmit) return@collect

                    Timber.tag("MusicService").i("IP VERSION CHANGED: $oldIpVersion -> $newIpVersion")

                    val mediaId = player.currentMediaItem?.mediaId ?: return@collect
                    val currentPosition = player.currentPosition
                    val currentIndex = player.currentMediaItemIndex
                    val wasPlaying = player.isPlaying

                    forgetStreamUrlsForMedia(mediaId)

                    player.stop()
                    player.seekTo(currentIndex, currentPosition)
                    player.prepare()
                    if (wasPlaying) {
                        player.play()
                    }
                }
        }

        combine(playerVolume, isMuted) { volume, muted ->
            if (muted) 0f else volume
        }.collectLatest(scope) {

            if (!isCrossfading.value && !musicHushed) player.volume = it
        }

        currentSong.map { song ->
            song?.let { Triple(it.id, it.song.thumbnailUrl, it.album?.thumbnailUrl) }
        }.distinctUntilChanged().collect(scope) {
            if (cachedDiscordConnected) scheduleDiscordPresenceSync()
        }

        currentSong.debounce(1000).collect(scope) { song ->
            updateNotification()
            updateWidgetUI(player.isPlaying)
        }

        combine(
            currentMediaMetadata.distinctUntilChangedBy { it?.id },
            dataStore.data.map {
                !(it[com.shiny.music.constants.DataSaverEnabledKey] ?: false)
            }.distinctUntilChanged(),
        ) { mediaMetadata, fetchAllowed ->
            mediaMetadata to fetchAllowed
        }.collectLatest(scope) { (mediaMetadata, showLyrics) ->
            if (!showLyrics || mediaMetadata == null) return@collectLatest
            val stored = database.lyrics(mediaMetadata.id).first()
            val recheck = stored != null &&
                stored.lyrics.isNotBlank() && stored.lyrics != LyricsEntity.LYRICS_NOT_FOUND &&
                !LyricsPick.isStudioTimed(stored.provider) &&
                lyricsRechecked.add(mediaMetadata.id)
            if (stored == null || recheck) {

                val metadataForLookup = if (mediaMetadata.duration > 0) mediaMetadata else {
                    val playerDuration = withContext(Dispatchers.Main) {
                        player.duration.takeIf { it != androidx.media3.common.C.TIME_UNSET && it > 0 }
                    }
                    playerDuration?.let { mediaMetadata.copy(duration = (it / 1000).toInt()) } ?: mediaMetadata
                }
                val lyricsWithProvider = lyricsHelper.getLyrics(metadataForLookup)
                val found = lyricsWithProvider.lyrics.orEmpty()
                val better = LyricsPick.isStudioTimed(lyricsWithProvider.providerName) &&
                    LyricsPick.looksSynced(found) && LyricsPick.hasRealTimings(found) &&
                    LyricsPick.fitsRecording(found, metadataForLookup.duration)
                if (stored == null || better) {
                    database.query {
                        upsert(
                            LyricsEntity(
                                id = mediaMetadata.id,
                                lyrics = found,
                                provider = lyricsWithProvider.providerName,
                            ),
                        )
                    }
                }
            }
        }

        dataStore.data
            .map { (it.getOrNull(SkipSilenceKey) ?: false) to (it.getOrNull(SkipSilenceInstantKey) ?: false) }
            .distinctUntilChanged()
            .combine(together.state.map { it.following }.distinctUntilChanged()) { pair, following ->
                pair to following
            }
            .collectLatest(scope) { (pair, following) ->
                val (skipSilence, instantSkip) = pair
                val effectiveSkip = skipSilence && !following
                player.skipSilenceEnabled = effectiveSkip
                secondaryPlayer?.skipSilenceEnabled = effectiveSkip

                val enableInstant = effectiveSkip && instantSkip
                instantSilenceSkipEnabled.value = enableInstant

                playerSilenceProcessors.values.forEach { processor ->
                    processor.instantModeEnabled = enableInstant
                    if (!enableInstant) {
                        processor.resetTracking()
                    }
                }

                if (!enableInstant) {
                    silenceSkipJob?.cancel()
                }
            }

        combine(
            currentFormat,
            dataStore.data
                .map { it.getOrNull(AudioNormalizationKey) ?: true }
                .distinctUntilChanged(),
        ) { format, normalizeAudio ->
            format to normalizeAudio
        }.collectLatest(scope) { (format, normalizeAudio) -> setupLoudnessEnhancer()}

        combine(
            com.shiny.music.eq.fx.SoundFxEngine.settings,
            com.shiny.music.eq.fx.SoundFxEngine.enabled,
        ) { _, _ -> changesSpeed() }
            .combine(_playerFlow) { processed, current -> processed to current }
            .distinctUntilChanged()
            .collectLatest(scope) { (_, current) ->
                delay(150)
                if (current != null && current === player && !isCrossfading.value && handoff?.isActive != true &&
                    audioRoutes[current]?.outdated == true
                ) current.seekTo(current.currentPosition)
            }

        combine(
            dataStore.data.map { it.getOrNull(AudioOffload) ?: false },
            dataStore.data.map { prefs ->
                val mode = prefs[CrossfadeTransitionModeKey].toEnum(CrossfadeTransitionMode.Off)
                val legacyOn = prefs[CrossfadeEnabledKey] ?: false
                mode != CrossfadeTransitionMode.Off || legacyOn
            },

            combine(
                com.shiny.music.eq.fx.SoundFxEngine.settings,
                com.shiny.music.eq.fx.SoundFxEngine.enabled,
                com.shiny.music.eq.fx.SoundFxEngine.eqActive,
            ) { fx, on, eqOn ->
                eqOn || (on && fxNeedsProcessing(fx))
            }.distinctUntilChanged(),
        ) { offloadPref, crossfadeEnabled, fxOn ->
             if (crossfadeEnabled || fxOn) false else offloadPref
        }.distinctUntilChanged()
        .collectLatest(scope) { useOffload ->
             player.setOffloadEnabled(useOffload)
             secondaryPlayer?.setOffloadEnabled(useOffload)
        }

        combine(
            dataStore.data.map { prefs ->
                val legacyEnabled = prefs[CrossfadeEnabledKey] ?: false
                val storedMode = prefs[CrossfadeTransitionModeKey].toEnum(CrossfadeTransitionMode.Off)
                val effectiveMode = if (storedMode == CrossfadeTransitionMode.Off && legacyEnabled) {
                    CrossfadeTransitionMode.Manual
                } else {
                    storedMode
                }
                val curve = prefs[CrossfadeCurveStyleKey].toEnum(CrossfadeCurveStyle.EqualPower)
                val rawDuration = prefs[CrossfadeDurationKey] ?: 5f
                val seconds = when (effectiveMode) {
                    CrossfadeTransitionMode.Off -> 0f
                    CrossfadeTransitionMode.Auto -> AUTO_MAX_OVERLAP_SEC
                    CrossfadeTransitionMode.Manual, CrossfadeTransitionMode.SmartBlend -> rawDuration.coerceIn(1f, 20f)
                }
                val smart = effectiveMode == CrossfadeTransitionMode.Auto || effectiveMode == CrossfadeTransitionMode.SmartBlend
                Triple(
                    effectiveMode != CrossfadeTransitionMode.Off,
                    Triple(seconds, curve, smart),
                    prefs[CrossfadeGaplessKey] ?: true,
                )
            },
            together.state.map { it.active }.distinctUntilChanged()
        ) { (enabled, settings, gapless), inSession ->

            Triple(enabled && !inSession, settings, gapless)
        }
            .distinctUntilChanged()
            .collect(scope) { (enabled, settings, gapless) ->
                val (durationSec, curve, smart) = settings
                crossfadeEnabled = enabled
                crossfadeDuration = (durationSec * 1000f).coerceAtLeast(1000f)
                crossfadeCurveStyle = curve
                crossfadeGapless = gapless
                crossfadeSmart = smart
                if (enabled) {
                    scheduleCrossfade()
                } else {
                    crossfadeTriggerJob?.cancel()
                    crossfadeTriggerJob = null
                }
            }

        if (cachedPersistentQueue) {
            scope.launch {
                data class Restored(
                    val queue: PersistQueue?,
                    val automix: PersistQueue?,
                    val playerState: PersistPlayerState?,
                    val corrupt: Boolean,
                )

                val restored = withContext(Dispatchers.IO) {
                    var corrupt = false
                    fun <T> readFile(name: String): T? {
                        val file = filesDir.resolve(name)
                        if (!file.exists()) return null
                        return runCatching {
                            file.inputStream().use { fis ->
                                ObjectInputStream(fis).use { ois ->
                                    @Suppress("UNCHECKED_CAST")
                                    ois.readObject() as T
                                }
                            }
                        }.onFailure { error ->
                            Timber.tag(TAG).w(error, "Failed to read $name")
                            corrupt = true
                        }.getOrNull()
                    }
                    Restored(
                        queue = readFile(PERSISTENT_QUEUE_FILE),
                        automix = readFile(PERSISTENT_AUTOMIX_FILE),
                        playerState = readFile(PERSISTENT_PLAYER_STATE_FILE),
                        corrupt = corrupt,
                    )
                }

                if (restored.corrupt) clearPersistedQueueFiles()

                restored.automix?.let { queue ->
                    runCatching { automixItems.value = queue.items.map { it.toMediaItem() } }
                        .onFailure { error ->
                            Timber.tag(TAG).w(error, "Failed to restore automix queue, clearing data")
                            clearPersistedQueueFiles()
                        }
                }

                playerInitialized.first { it }
                val sessionRestored = sessions.restore(restored.queue, restored.playerState)

                var restoredQueue: Queue? = null
                restored.queue?.takeUnless { sessionRestored }?.let { queue ->
                    runCatching {
                        val persistedQueue = queue.toQueue()
                        playerInitialized.first { it }

                        if (isActive && player.mediaItemCount == 0 && queueLoadsInFlight == 0) {

                            playQueue(queue = persistedQueue, playWhenReady = false, prepare = false)
                            restoredQueue = persistedQueue
                        }
                    }.onFailure { error ->
                        Timber.tag(TAG).w(error, "Failed to restore persisted queue, clearing data")
                        clearPersistedQueueFiles()
                    }
                }

                restored.playerState?.let { playerState ->

                    delay(1000)
                    playerVolume.value = restorePlayerVolume(playerState.volume)

                    if (restoredQueue != null && currentQueue === restoredQueue &&
                        playerState.currentMediaItemIndex < player.mediaItemCount
                    ) {
                        player.seekTo(playerState.currentMediaItemIndex, playerState.currentPosition)
                    }
                }
            }
        }

        if (!cachedPersistentQueue) sessions.detach()
        _playerFlow.collect(scope) { sessions.watch(it) }

        scope.launch {
            var savedPosition = -1L
            while (isActive) {
                delay(30.seconds)
                if (!cachedPersistentQueue) continue
                val position = player.currentPosition
                if (player.isPlaying || position != savedPosition) {
                    if (queueFingerprint() == savedQueueFingerprint) savePlayerStateToDisk() else saveQueueToDisk()
                    savedPosition = position
                }
            }
        }
    }

    internal val preview by lazy { com.shiny.music.preview.ServicePreview(this) }

    internal var musicHushed = false

    internal fun openPreviewPlayer(buffers: DefaultLoadControl): ExoPlayer =
        createExoPlayer(staging = true, buffers = buffers) { _, _, _ -> }.also { opened ->
            playerSilenceProcessors.remove(opened)?.instantModeEnabled = false
            opened.skipSilenceEnabled = false
            opened.setOffloadEnabled(false)
            opened.playbackParameters = fxPlaybackParameters() ?: PlaybackParameters.DEFAULT
        }

    internal fun closePreviewPlayer(opened: ExoPlayer) {
        playerSilenceProcessors.remove(opened)
        playerEqProcessors.remove(opened)?.let { equalizerService.removeAudioProcessor(it) }
        audioRoutes.remove(opened)
        runCatching { opened.release() }
    }

    internal val musicWanted: Boolean
        get() = (player.playWhenReady && player.playbackState != Player.STATE_ENDED) || preview.control.keepsMusicWaiting

    internal val audioDucked get() = lastAudioFocusState == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK

    internal fun releaseFocusIfSilent() {
        if (!isPlayingOrAboutTo() && !wasPlayingBeforeAudioFocusLoss) abandonAudioFocus()
    }

    private fun createExoPlayer(
        staging: Boolean = false,
        buffers: DefaultLoadControl? = null,
        selected: (String, FlacInfo?, Boolean) -> Unit = ::selectAudio,
    ): ExoPlayer {
        val eqProcessor = CustomEqualizerAudioProcessor()
        equalizerService.addAudioProcessor(eqProcessor)

        val silenceProcessor = SilenceDetectorAudioProcessor { handleLongSilenceDetected() }

        silenceProcessor.instantModeEnabled = cachedSkipSilence && cachedSkipSilenceInstant

        val route = AudioRoute()
        val player = ExoPlayer.Builder(this)

            .experimentalSetDynamicSchedulingEnabled(true)
            .setMediaSourceFactory(createMediaSourceFactory(selected))
            .setRenderersFactory(createRenderersFactory(eqProcessor, silenceProcessor, route))
            .setLoadControl(
                buffers ?: DefaultLoadControl.Builder()
                    .setBufferDurationsMs(50_000, 75_000, 450, 1_250)
                    .setPrioritizeTimeOverSizeThresholds(true)
                    .build()
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                false,
            )
            .setSeekBackIncrementMs(5000)
            .setSeekForwardIncrementMs(5000)
            .setDeviceVolumeControlEnabled(true)
            .build()

        audioRoutes[player] = route
        playerSilenceProcessors[player] = silenceProcessor
        playerEqProcessors[player] = eqProcessor
        preferredAudioDevice()?.let { player.setPreferredAudioDevice(it) }

        player.apply {
            setOffloadEnabled(
                if (cachedCrossfadeEnabled ||
                    com.shiny.music.eq.fx.SoundFxEngine.eqActive.value ||
                    (com.shiny.music.eq.fx.SoundFxEngine.enabled.value && fxNeedsProcessing(com.shiny.music.eq.fx.SoundFxEngine.settings.value))
                ) false
                else cachedAudioOffload
            )
            skipSilenceEnabled = cachedSkipSilence && !together.isFollowing
            if (!staging) listenRecorders[this] = ListenRecorder(
                player = this,
                database = database,
                thresholdMs = { (cachedHistoryDuration * 1000f).toLong() },
                allowed = !cachedPauseListenHistory,
                onFinished = ::registerListen,
            )
        }

        return player
    }

    private fun setupAudioFocusRequest() {
        audioFocusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setOnAudioFocusChangeListener { focusChange ->
                handleAudioFocusChange(focusChange)
            }
            .setAcceptsDelayedFocusGain(true)
            .build()
    }

    private fun handleAudioFocusChange(focusChange: Int) {
        when (focusChange) {

            AudioManager.AUDIOFOCUS_GAIN,
            AudioManager.AUDIOFOCUS_GAIN_TRANSIENT -> {
                hasAudioFocus = true
                waitingForDelayedAudioFocus = false

                if (wasPlayingBeforeAudioFocusLoss && !player.isPlaying && player.mediaItemCount > 0 && !reentrantFocusGain) {
                    reentrantFocusGain = true
                    focusGainJob?.cancel()
                    focusGainJob = scope.launch {
                        try {
                            delay(300)
                            if (hasAudioFocus && wasPlayingBeforeAudioFocusLoss && !player.isPlaying) {
                                if (isPhoneCallActive()) {
                                    holdPlaybackForCall()
                                } else {
                                    wasPlayingBeforeAudioFocusLoss = false
                                    resumePlayback()
                                }
                            }
                        } finally {
                            reentrantFocusGain = false
                        }
                    }
                }

                lastAudioFocusState = focusChange
                player.volume = blendTargetVolume()
            }

            AudioManager.AUDIOFOCUS_LOSS -> {
                focusGainJob?.cancel()
                hasAudioFocus = false
                waitingForDelayedAudioFocus = false
                val held = preview.giveWay()
                wasPlayingBeforeAudioFocusLoss = isPlayingOrAboutTo() || held
                if (isPlayingOrAboutTo()) {
                    player.pause()
                }
                abandonAudioFocus()
                lastAudioFocusState = focusChange
            }

            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                focusGainJob?.cancel()
                hasAudioFocus = false
                waitingForDelayedAudioFocus = false
                val held = preview.giveWay()
                if (isPlayingOrAboutTo()) {
                    pauseUntilFocusReturns()
                } else if (held || player.playWhenReady) {
                    wasPlayingBeforeAudioFocusLoss = held
                }
                lastAudioFocusState = focusChange
            }

            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                hasAudioFocus = false
                wasPlayingBeforeAudioFocusLoss = player.isPlaying
                if (player.isPlaying) {
                    player.volume = if (isMuted.value || musicHushed) 0f else (playerVolume.value * 0.2f)
                }
                lastAudioFocusState = focusChange
            }

            AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK -> {
                hasAudioFocus = true
                lastAudioFocusState = focusChange
                player.volume = blendTargetVolume()
            }
        }
    }

    internal fun isPhoneCallActive(): Boolean = try {
        CallAudioPolicy.isPhoneCall(audioManager.mode).also {
            audioModeFailureLogged = false
        }
    } catch (e: RuntimeException) {

        if (!audioModeFailureLogged) {
            Timber.tag(TAG).w(e, "Unable to read audio mode; relying on audio focus")
            audioModeFailureLogged = true
        }
        false
    }

    private fun isPlayingOrAboutTo(): Boolean =
        player.isPlaying || (player.playWhenReady && player.playbackState == Player.STATE_BUFFERING)

    private fun pauseUntilFocusReturns() {
        wasPlayingBeforeAudioFocusLoss = true
        if (!player.playWhenReady) return
        pausedUntilFocusReturns = true
        player.pause()
    }

    private fun stayPaused() {
        wasPlayingBeforeAudioFocusLoss = false
        waitingForDelayedAudioFocus = false
        focusGainJob?.cancel()
        callHoldJob?.cancel()
    }

    internal fun holdPlaybackForCall() {
        pauseUntilFocusReturns()
        if (callHoldJob?.isActive == true) return
        callHoldJob = scope.launch {

            while (isPhoneCallActive()) delay(1_000)
            delay(300)

            if (wasPlayingBeforeAudioFocusLoss && !player.isPlaying && player.mediaItemCount > 0 && requestAudioFocus()) {
                wasPlayingBeforeAudioFocusLoss = false
                resumePlayback()
            }
        }
    }

    fun isInternalPlaybackHold(): Boolean =
        wasPlayingBeforeAudioFocusLoss ||
            waitingForDelayedAudioFocus ||
            callHoldJob?.isActive == true ||
            isPausedByVolumeMute ||
            retryJob?.isActive == true

    fun isRetryingPlayback(mediaId: String): Boolean =
        retryJob?.isActive == true && player.currentMediaItem?.mediaId == mediaId

    fun ensureAudioFocusForPlayback(): Boolean = !isPhoneCallActive() && requestAudioFocus()

    private fun requestAudioFocusStatus(): Int {
        if (hasAudioFocus) return AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        val request = audioFocusRequest ?: return AudioManager.AUDIOFOCUS_REQUEST_FAILED
        val result = audioManager.requestAudioFocus(request)
        hasAudioFocus = result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        waitingForDelayedAudioFocus = result == AudioManager.AUDIOFOCUS_REQUEST_DELAYED
        return result
    }

    private fun requestAudioFocus(): Boolean =
        requestAudioFocusStatus() == AudioManager.AUDIOFOCUS_REQUEST_GRANTED

    private fun abandonAudioFocus() {
        if (hasAudioFocus) {
            audioFocusRequest?.let { request ->
                audioManager.abandonAudioFocusRequest(request)
                hasAudioFocus = false
            }
        }
    }

    private fun acquireWifiLock() {
        if (wifiLock == null) {
            val wifiManager = applicationContext.getSystemService(android.net.wifi.WifiManager::class.java)
            wifiLock = wifiManager?.createWifiLock(
                android.net.wifi.WifiManager.WIFI_MODE_FULL_HIGH_PERF,
                "shiny_music:wifi_lock"
            )
        }
        if (wifiLock?.isHeld == false) {
            wifiLock?.acquire()
            Timber.tag(TAG).d("Wi-Fi lock acquired")
        }
    }

    private fun isCurrentTrackNetworkStream(): Boolean {
        val mediaId = player.currentMediaItem?.mediaId ?: return false
        upgrades.get(mediaId)?.let { return it.online }
        if (mediaId.isLocalMediaId()) return false
        if (downloadFolderStore.contains(mediaId)) return false
        val dlLength = androidx.media3.datasource.cache.ContentMetadata.getContentLength(downloadCache.getContentMetadata(mediaId))
        if (dlLength > 0 && downloadCache.isCached(mediaId, 0, dlLength)) return false
        val cacheLength = androidx.media3.datasource.cache.ContentMetadata.getContentLength(playerCache.getContentMetadata(mediaId))
        if (cacheLength > 0 && playerCache.isCached(mediaId, 0, cacheLength)) return false
        return true
    }

    private fun updateWakeAndWifiLock() {
        val active = player.playWhenReady && (player.playbackState == Player.STATE_READY || player.playbackState == Player.STATE_BUFFERING)
        val needNetwork = active && (isCrossfading.value || (player.isLoading && isCurrentTrackNetworkStream()))
        val wantedWakeMode = if (needNetwork) C.WAKE_MODE_NETWORK else C.WAKE_MODE_LOCAL
        if (currentWakeMode != wantedWakeMode) {
            currentWakeMode = wantedWakeMode
            player.setWakeMode(wantedWakeMode)
        }
        if (needNetwork) acquireWifiLock() else releaseWifiLock()
    }

    private fun releaseWifiLock() {
        if (wifiLock?.isHeld == true) {
            wifiLock?.release()
            Timber.tag(TAG).d("Wi-Fi lock released")
        }
    }

    fun clearPersistedQueueFiles(): Boolean {
        val queueDeleted = runCatching {
            val file = filesDir.resolve(PERSISTENT_QUEUE_FILE)
            if (!file.exists()) true else file.delete()
        }.getOrDefault(false)

        runCatching {
            val file = filesDir.resolve(PERSISTENT_AUTOMIX_FILE)
            if (file.exists()) file.delete()
        }

        runCatching {
            val file = filesDir.resolve(PERSISTENT_PLAYER_STATE_FILE)
            if (file.exists()) file.delete()
        }

        if (!queueDeleted) {
            runCatching {
                filesDir.resolve(PERSISTENT_QUEUE_FILE).writeBytes(byteArrayOf())
            }
        }

        return queueDeleted
    }

    fun hasAudioFocusForPlayback(): Boolean {
        return hasAudioFocus
    }

    private fun waitOnNetworkError() {
        val resumeAfterReconnect = player.playWhenReady
        if (waitingForNetworkConnection.value) {
            if (connectivityObserver.isCurrentlyConnected()) {
                isNetworkConnected.value = true
                triggerRetry(resume = resumeAfterReconnect)
            }
            return
        }

        if (retryCount >= MAX_RETRY_COUNT) {
            Timber.tag(TAG).w("Max retry count ($MAX_RETRY_COUNT) reached, stopping playback")
            stopOnError()
            retryCount = 0
            return
        }

        waitingForNetworkConnection.value = true

        retryJob?.cancel()
        retryJob = scope.launch {
            val delayMs = minOf(3000L * (1 shl retryCount), 30000L)
            Timber.tag(TAG).d("Waiting ${delayMs}ms before retry attempt ${retryCount + 1}/$MAX_RETRY_COUNT")
            delay(delayMs)

            if (!waitingForNetworkConnection.value) return@launch
            val connected = isNetworkConnected.value || connectivityObserver.isCurrentlyConnected()
            if (connected) {
                isNetworkConnected.value = true
                retryCount++
                triggerRetry(resume = resumeAfterReconnect)
            }
            // If still offline, keep waitingForNetworkConnection = true so connectivityObserver
            // retries automatically once the network returns (and manual Play re-checks it).
        }
    }

    private fun triggerRetry(resume: Boolean = false) {
        waitingForNetworkConnection.value = false
        retryJob?.cancel()

        if (player.currentMediaItem != null) {
            if (retryCount > 3 || player.playerError != null) {
                Timber.tag(TAG).d("Refreshing stream position/URL during retry (retryCount=$retryCount)")
                val currentPosition = player.currentPosition.coerceAtLeast(0L)
                player.seekTo(player.currentMediaItemIndex, currentPosition)
            }
            player.prepare()
            if (resume) player.play()
        }
    }

    private fun skipOnError(): Boolean {

        consecutivePlaybackErr += 2
        val nextWindowIndex = player.nextMediaItemIndex

        if (consecutivePlaybackErr <= MAX_CONSECUTIVE_ERR && nextWindowIndex != C.INDEX_UNSET) {
            player.seekTo(nextWindowIndex, C.TIME_UNSET)
            player.prepare()
            player.play()
            return true
        }

        player.pause()
        consecutivePlaybackErr = 0
        return false
    }

    private fun stopOnError() {
        player.pause()
    }

    private fun updateNotification() {
        mediaSession.setCustomLayout(
            listOf(
                CommandButton
                    .Builder()
                    .setDisplayName(
                        getString(
                            if (currentSong.value?.song?.liked ==
                                true
                            ) {
                                R.string.action_remove_like
                            } else {
                                R.string.action_like
                            },
                        ),
                    )
                    .setIconResId(if (currentSong.value?.song?.liked == true) R.drawable.ic_heart else R.drawable.ic_heart_outline)
                    .setSessionCommand(CommandToggleLike)
                    .setEnabled(currentSong.value != null)
                    .build(),
                CommandButton
                    .Builder()
                    .setDisplayName(
                        getString(
                            when (player.repeatMode) {
                                REPEAT_MODE_OFF -> R.string.repeat_mode_off
                                REPEAT_MODE_ONE -> R.string.repeat_mode_one
                                REPEAT_MODE_ALL -> R.string.repeat_mode_all
                                else -> throw IllegalStateException()
                            },
                        ),
                    ).setIconResId(
                        when (player.repeatMode) {
                            REPEAT_MODE_OFF -> R.drawable.repeat
                            REPEAT_MODE_ONE -> R.drawable.repeat_one_on
                            REPEAT_MODE_ALL -> R.drawable.repeat_on
                            else -> throw IllegalStateException()
                        },
                    ).setSessionCommand(CommandToggleRepeatMode)
                    .build(),
                CommandButton
                    .Builder()
                    .setDisplayName(getString(if (player.shuffleModeEnabled) R.string.action_shuffle_off else R.string.action_shuffle_on))
                    .setIconResId(if (player.shuffleModeEnabled) R.drawable.shuffle_on else R.drawable.shuffle)
                    .setSessionCommand(CommandToggleShuffle)
                    .build(),
                CommandButton.Builder()
                    .setDisplayName(getString(R.string.start_radio))
                    .setIconResId(R.drawable.radio)
                    .setSessionCommand(CommandToggleStartRadio)
                    .setEnabled(currentSong.value != null)
                    .build(),
            ),
        )
    }

    private suspend fun recoverSong(
        mediaId: String,
        playbackData: YTPlayerUtils.PlaybackData? = null,
        isOfflinePlayback: Boolean = false
    ) {
        val song = database.song(mediaId).first()
        val mediaMetadata = withContext(Dispatchers.Main) {
            player.findNextMediaItemById(mediaId)?.metadata
        } ?: return
        val duration = song?.song?.duration?.takeIf { it != -1 }
            ?: mediaMetadata.duration.takeIf { it != -1 }
            ?: if (isOfflinePlayback) -1 else (playbackData?.videoDetails ?: YTPlayerUtils.playerResponseForMetadata(mediaId, null)
                .getOrNull()?.videoDetails)?.lengthSeconds?.toInt()
            ?: -1
        database.query {
            if (song == null) insert(mediaMetadata.copy(duration = duration))
            else {
                var updatedSong = song.song
                if (song.song.duration == -1) {
                    updatedSong = updatedSong.copy(duration = duration)
                }

                if (song.song.isVideo != mediaMetadata.isVideoSong) {
                    updatedSong = updatedSong.copy(isVideo = mediaMetadata.isVideoSong)
                }
                if (updatedSong != song.song) {
                    update(updatedSong)
                }
            }
        }
        if (isNetworkConnected.value && !mediaId.isLocalMediaId() && !database.hasRelatedSongs(mediaId)) {
            val relatedEndpoint =
                YouTube.next(WatchEndpoint(videoId = mediaId)).getOrNull()?.relatedEndpoint
                    ?: return
            val relatedPage = YouTube.related(relatedEndpoint).getOrNull() ?: return
            database.query {
                relatedPage.songs
                    .map(SongItem::toMediaMetadata)
                    .onEach(::insert)
                    .map {
                        RelatedSongMap(
                            songId = mediaId,
                            relatedSongId = it.id
                        )
                    }
                    .forEach(::insert)
                intelligenceDao.addSimilarArtists(mediaId, relatedPage.artists.map { it.id to it.title }, System.currentTimeMillis())
            }
        }
    }

    fun playQueue(
        queue: Queue,
        playWhenReady: Boolean = true,
        prepare: Boolean = true,
        startPositionMs: Long = 0L,
    ) {
        if (!scope.isActive) scope = CoroutineScope(Dispatchers.Main) + Job()

        if (!playerInitialized.value) {
            Timber.tag(TAG).w("playQueue called before player initialization, queuing request")
            scope.launch {
                playerInitialized.first { it }
                playQueue(queue, playWhenReady, prepare, startPositionMs)
            }
            return
        }

        preview.giveWay()
        together.onQueueReplacing(player)
        sessions.queueStarting(fills = queue.preloadItem != null)
        queueBeforeLoad = if (queue.preloadItem != null) null else queueBeforeLoad ?: queueDetails()
        restoredQueueAwaitingPrepare = false
        queuePageLoadJob?.cancel()
        queuePageLoadJob = null
        currentQueue = queue
        autoplaySeeds.clear()
        autoplayAdded.clear()
        forgetAutoplayFailures()
        queueSessionId.value++
        queuePageStatus.value = QueuePageStatus()
        queueUndo.value = null
        queueIsPreShuffled = (queue as? ListQueue)?.preShuffled == true
        queueOrigin = queue.origin
        queueHeadPending = playWhenReady
        autoplayRadio = false
        upNextOrigins.clear()
        val generation = ++playQueueGeneration
        autoplayFoundNothingFor = null
        queueTitle = null
        val persistShuffleAcrossQueues = cachedPersistShuffleAcrossQueues
        val previousShuffleEnabled = player.shuffleModeEnabled
        if (!persistShuffleAcrossQueues) {
            player.shuffleModeEnabled = false
        }

        originalQueueSize = 0
        if (queue.preloadItem != null) {

            lookUpBetter(queue.preloadItem)
            player.setMediaItem(queue.preloadItem!!.toMediaItem(), startPositionMs.coerceAtLeast(0L))
            player.prepare()
            player.playWhenReady = playWhenReady
        }
        queueLoadsInFlight++
        var replaced = queue.preloadItem != null
        scope.launch(SilentHandler) {
            try {
                val initialStatus =
                    withContext(Dispatchers.IO) {
                        queue.getInitialStatus()
                            .filterExplicit(cachedHideExplicit)
                            .filterVideoSongs(cachedHideVideoSongsEffective)
                    }.let { personaliseRadioHead(queue, it) }

                if (generation != playQueueGeneration) return@launch

                if (queue.preloadItem != null && player.currentMediaItem?.mediaId != queue.preloadItem?.id) return@launch
                if (initialStatus.title != null) {
                    queueTitle = initialStatus.title
                }
                if (initialStatus.items.isEmpty()) {
                    updateQueuePageStatus(queue)
                    return@launch
                }

                originalQueueSize = initialStatus.items.size
                if (queue is YouTubeQueue && !queue.pagesAreSource && !queue.isListedMix) {
                    val chosen = queue.preloadItem?.id ?: initialStatus.items.getOrNull(initialStatus.mediaItemIndex)?.mediaId
                    initialStatus.items.mapNotNullTo(autoplayAdded) { item -> item.mediaId.takeIf { it != chosen } }
                }
                if (queue.preloadItem != null) {

                    val items = initialStatus.items
                    val at = items.indexOfFirst { it.mediaId == queue.preloadItem?.id }
                    if (at >= 0) {
                        player.addMediaItems(0, items.subList(0, at))
                        player.addMediaItems(items.subList(at + 1, items.size))
                    } else {
                        player.addMediaItems(items)
                    }
                } else {
                    val safeIndex = initialStatus.mediaItemIndex.coerceIn(0, (initialStatus.items.size - 1).coerceAtLeast(0))
                    queueBeforeLoad = null
                    if (prepare) lookUpBetter(initialStatus.items.getOrNull(safeIndex)?.metadata)
                    player.setMediaItems(
                        initialStatus.items,
                        safeIndex,
                        initialStatus.position,
                    )
                    replaced = true
                    if (prepare) {
                        player.prepare()
                    } else {
                        restoredQueueAwaitingPrepare = true
                    }
                    player.playWhenReady = playWhenReady
                }

                if (player.shuffleModeEnabled) {
                    val shufflePlaylistFirst = cachedShufflePlaylistFirst
                    applyShuffleOrder(player.currentMediaItemIndex, player.mediaItemCount, shufflePlaylistFirst)
                }
                updateQueuePageStatus(queue)
            } finally {
                queueLoadsInFlight--

                if (isActive && generation == playQueueGeneration) {
                    if (replaced) markSource(queue) else putBackQueueDetails()
                    together.onQueueReplaced()
                    sessions.control.onQueueReplaced(replaced)
                    loadQueuePageIfRunningLow()
                    continueWhenRunningOut()
                } else if (isActive && queueLoadsInFlight == 0) {
                    loadQueuePageIfRunningLow()
                    continueWhenRunningOut()
                }
            }
        }
    }

    private class QueueDetails(
        val queue: Queue,
        val title: String?,
        val sourceSize: Int,
        val preShuffled: Boolean,
        val origin: PlaybackOrigin?,
        val autoplay: Set<String>,
        val autoplaySeeds: Set<String>,
        val upNextOrigins: Map<String, UpNextOrigin>,
        val autoplayRadio: Boolean,
        val shuffle: Boolean,
        val bookmark: QueueBookmark?,
    )

    private var queueBeforeLoad: QueueDetails? = null

    private val sourceMarks = java.util.WeakHashMap<Queue, QueueBookmark>()

    private fun markSource(queue: Queue) {
        val place = queue.bookmark
        if (place != null) sourceMarks[queue] = place else sourceMarks.remove(queue)
    }

    private fun queueDetails() = QueueDetails(
        currentQueue, queueTitle, originalQueueSize, queueIsPreShuffled, queueOrigin, autoplayAdded.toSet(), autoplaySeeds.toSet(),
        HashMap(upNextOrigins), autoplayRadio, player.shuffleModeEnabled, sourceMarks[currentQueue],
    )

    private fun putBackQueueDetails() {
        val before = queueBeforeLoad ?: return
        queueBeforeLoad = null
        currentQueue = before.queue
        queueTitle = before.title
        originalQueueSize = before.sourceSize
        queueIsPreShuffled = before.preShuffled
        queueOrigin = before.origin
        queueHeadPending = false
        autoplayRadio = before.autoplayRadio
        autoplayAdded.clear()
        autoplayAdded += before.autoplay
        autoplaySeeds.clear()
        autoplaySeeds += before.autoplaySeeds
        upNextOrigins.clear()
        upNextOrigins += before.upNextOrigins
        showingSession = true
        try {
            player.shuffleModeEnabled = before.shuffle
        } finally {
            showingSession = false
        }
        updateQueuePageStatus()
    }

    internal fun cancelQueueLoad() {
        if (queueBeforeLoad == null) return
        playQueueGeneration++
        putBackQueueDetails()
    }

    internal fun takeOverQueue() {
        detachFromSourceQueue()
        queueTitle = null
        originalQueueSize = player.mediaItemCount
        queueOrigin = null
        queueHeadPending = false
        autoplayRadio = false
        autoplayAdded.clear()
        autoplaySeeds.clear()
        upNextOrigins.clear()
        autoplayFoundNothingFor = null
    }

    internal val sessions by lazy { com.shiny.music.sessions.ServiceSessions(this) }

    private var showingSession = false

    internal val queueSource: Queue get() = queueBeforeLoad?.queue ?: currentQueue

    internal val queueBookmark: QueueBookmark? get() = queueBeforeLoad.let { if (it != null) it.bookmark else sourceMarks[currentQueue] }

    internal val queueName: String? get() = queueBeforeLoad.let { if (it != null) it.title else queueTitle }

    internal val queueIsShuffled: Boolean get() = queueBeforeLoad?.shuffle ?: player.shuffleModeEnabled

    internal val queueKeepsItsOrder: Boolean get() = queueBeforeLoad?.preShuffled ?: queueIsPreShuffled

    internal val sourceQueueSize: Int get() = queueBeforeLoad?.sourceSize ?: originalQueueSize

    internal val autoplaySongs: Set<String> get() = queueBeforeLoad?.autoplay ?: autoplayAdded.toSet()

    internal val queuePageLoading: Boolean get() = queuePageLoadJob?.isActive == true

    internal val queueLoading: Boolean get() = queueLoadsInFlight > 0

    internal fun playOrderNow(): IntArray = currentPlayOrder()

    internal fun allowsSong(song: com.shiny.music.models.MediaMetadata): Boolean =
        !(cachedHideExplicit && song.explicit) && !(cachedHideVideoSongsEffective && song.isVideoSong)

    internal fun showSession(session: com.shiny.music.sessions.PreparedSession, source: Queue?, play: Boolean, load: Boolean) {
        val saved = session.queue
        require(session.items.isNotEmpty() && session.items.size == saved.songs.size) { "Nothing to restore" }
        preview.giveWay()
        listenTracker.end(EndReason.Stopped)
        if (isCrossfading.value) blendInterrupted = true
        retryJob?.cancel()
        waitingForNetworkConnection.value = false
        queuePageLoadJob?.cancel()
        queuePageLoadJob = null
        queueBeforeLoad = null
        currentQueue = source ?: ListQueue(title = saved.title, items = emptyList(), preShuffled = saved.preShuffled)
        markSource(currentQueue)
        autoplaySeeds.clear()
        autoplayAdded.clear()
        autoplayAdded += saved.autoplay
        forgetAutoplayFailures()
        queueSessionId.value++
        queueUndo.value = null
        queueOrigin = currentQueue.origin
        queueHeadPending = false
        autoplayRadio = false
        upNextOrigins.clear()
        playQueueGeneration++
        autoplayFoundNothingFor = null
        queueTitle = saved.title
        originalQueueSize = saved.sourceSize
        queueIsPreShuffled = saved.preShuffled
        showingSession = true
        try {
            player.repeatMode = saved.repeatMode
            player.shuffleModeEnabled = saved.shuffle
            player.setMediaItems(session.items, saved.index, saved.positionMs)
            if (saved.shuffle) {
                saved.order?.takeIf { it.size == session.items.size }?.let(::setPlayOrder)
                    ?: applyShuffleOrder(saved.index, session.items.size, cachedShufflePlaylistFirst)
            }
        } finally {
            showingSession = false
        }
        restoredQueueAwaitingPrepare = !load
        if (load) player.prepare()
        player.playWhenReady = play
        updateQueuePageStatus()
        if (load) {
            loadQueuePageIfRunningLow()
            continueWhenRunningOut()
        }
        if (cachedPersistentQueue) saveQueueToDisk()
    }

    internal fun clearSession() {
        preview.giveWay()
        listenTracker.end(EndReason.Stopped)
        if (isCrossfading.value) blendInterrupted = true
        retryJob?.cancel()
        waitingForNetworkConnection.value = false
        queuePageLoadJob?.cancel()
        queuePageLoadJob = null
        playQueueGeneration++
        queueBeforeLoad = null
        currentQueue = EmptyQueue
        queueTitle = null
        originalQueueSize = 0
        autoplayAdded.clear()
        queueUndo.value = null
        player.playWhenReady = false
        player.stop()
        player.clearMediaItems()
        updateQueuePageStatus()
        if (cachedPersistentQueue) saveQueueToDisk()
    }

    private var restoredQueueAwaitingPrepare = false

    private var queueIsPreShuffled = false

    private var playQueueGeneration = 0

    @Volatile private var fillingUpNext = false

    private var queueLoadsInFlight = 0

    private fun autoplayAllowed() = canAutoplay(cachedAutoLoadMore, together.isFollowing, player.repeatMode)

    private fun queuePageAllowed(queue: Queue = currentQueue) =
        !together.isFollowing && canLoadQueuePage(queue.hasNextPage(), queue.pagesAreSource, autoplayAllowed())

    private fun updateQueuePageStatus(
        queue: Queue = currentQueue,
        loading: Boolean = false,
        error: String? = null,
    ) {
        if (playerInitialized.value && queue === currentQueue) {
            queuePageStatus.value = QueuePageStatus(
                hasMore = queuePageAllowed(queue),
                isLoading = loading,
                error = error,
            )
        }
    }

    private fun loadQueuePageIfRunningLow(isRepeatTransition: Boolean = false) {
        val queue = currentQueue
        val shufflingSource = player.shuffleModeEnabled && queue.pagesAreSource && queue.hasNextPage()
        if (shufflingSource || shouldLoadQueuePage(
                upcomingInPlayOrder(QUEUE_PAGE_LOAD_BELOW + 1),
                queue.hasNextPage(),
                queue.pagesAreSource,
                autoplayAllowed(),
                isRepeatTransition,
            )
        ) {
            loadMoreQueuePage()
        }
    }

    fun loadMoreQueuePage() {
        if (!playerInitialized.value || queueLoadsInFlight > 0 || fillingUpNext) return
        if (queuePageLoadJob?.isActive == true) return
        val queue = currentQueue
        if (!queuePageAllowed(queue)) {
            updateQueuePageStatus(queue)
            return
        }
        val source = queue.pagesAreSource
        val generation = playQueueGeneration
        updateQueuePageStatus(queue, loading = true)
        fun wanted() = generation == playQueueGeneration && queue === currentQueue && !together.isFollowing
        queuePageLoadJob = scope.launch(SilentHandler) {
            var appended = false
            try {
                val page = withContext(Dispatchers.IO) {
                    queue.nextPage()
                        .filterExplicit(cachedHideExplicit)
                        .filterVideoSongs(cachedHideVideoSongsEffective)
                }
                if (!wanted()) return@launch
                if (source || autoplayAllowed()) {
                    val items = if (source) page else personalise(page.filter { it.mediaId !in queuedMediaIds() }, upNextSurface(), queue = queue)
                    if (!wanted()) return@launch
                    if (!source && !autoplayAllowed()) return@launch
                    if (!source) items.mapTo(autoplayAdded) { it.mediaId }
                    appendToQueue(items, if (source) ShufflePlacement.Mixed else ShufflePlacement.End)
                    appended = items.isNotEmpty()
                }
                markSource(queue)
                updateQueuePageStatus(queue)
            } catch (error: Throwable) {
                if (error is kotlinx.coroutines.CancellationException) throw error
                if (generation == playQueueGeneration && queue === currentQueue) {
                    updateQueuePageStatus(queue, error = error.message ?: "Unable to load more songs")
                }
            } finally {
                if (generation == playQueueGeneration && queue === currentQueue) {
                    queuePageLoadJob = null
                    if (appended) loadQueuePageIfRunningLow()
                }
            }
        }
    }

    private fun queuedMediaIds(): HashSet<String> =
        (0 until player.mediaItemCount).mapTo(HashSet()) { player.getMediaItemAt(it).mediaId }

    private fun currentPlayOrder(): IntArray {
        val timeline = player.currentTimeline
        if (timeline.isEmpty) return IntArray(0)
        val order = IntArray(timeline.windowCount)
        var index = timeline.getFirstWindowIndex(true)
        var position = 0
        while (index != C.INDEX_UNSET && position < order.size) {
            order[position++] = index
            index = timeline.getNextWindowIndex(index, REPEAT_MODE_OFF, true)
        }
        return if (position == order.size) order else IntArray(0)
    }

    private fun setPlayOrder(order: IntArray) {
        if (order.size == player.mediaItemCount && order.isNotEmpty()) {
            player.setShuffleOrder(DefaultShuffleOrder(order, System.currentTimeMillis()))
        }
    }

    private fun placeInShuffle(inserted: IntRange, placement: ShufflePlacement) {
        if (!player.shuffleModeEnabled || inserted.isEmpty()) return
        if (queueIsPreShuffled) {
            setPlayOrder(IntArray(player.mediaItemCount) { it })
            return
        }
        val order = currentPlayOrder()
        if (order.isEmpty()) return
        setPlayOrder(playOrderWithInserted(order, player.currentMediaItemIndex, inserted, placement))
    }

    private fun insertIntoQueue(index: Int, items: List<MediaItem>, placement: ShufflePlacement) {
        if (items.isEmpty()) return
        val at = index.coerceIn(0, player.mediaItemCount)
        player.addMediaItems(at, items)
        placeInShuffle(at until at + items.size, placement)
        if (cachedPersistentQueue) saveQueueToDisk()
    }

    private fun appendToQueue(items: List<MediaItem>, placement: ShufflePlacement) =
        insertIntoQueue(player.mediaItemCount, items, placement)

    private var autoplayFoundNothingFor: String? = null

    private val autoplaySeeds = HashSet<String>()

    private val autoplayAdded = HashSet<String>()

    private var autoplayFailures = 0

    private var autoplayRetryJob: Job? = null

    private fun forgetAutoplayFailures() {
        autoplayFailures = 0
        autoplayRetryJob?.cancel()
        autoplayRetryJob = null
    }

    private fun retryAutoplayLater() {
        val wait = autoplayRetryDelayMs(++autoplayFailures) ?: return
        autoplayRetryJob?.cancel()
        autoplayRetryJob = scope.launch {
            delay(wait)
            continueWhenRunningOut()
        }
    }

    private fun dropAutoplaySongs() {
        val timeline = player.currentTimeline
        var index = player.currentMediaItemIndex
        if (autoplayAdded.isEmpty() || together.isFollowing || timeline.isEmpty || index !in 0 until timeline.windowCount) return
        val upcoming = mutableListOf<Pair<Int, String>>()
        while (true) {
            index = timeline.getNextWindowIndex(index, REPEAT_MODE_OFF, player.shuffleModeEnabled)
            if (index == C.INDEX_UNSET) break
            upcoming += index to player.getMediaItemAt(index).mediaId
        }
        val leftovers = autoplayLeftovers(upcoming, autoplayAdded)
        if (leftovers.isNotEmpty()) removeQueueItems(leftovers, null)
    }

    private fun nextAutoplaySeed(): com.shiny.music.models.MediaMetadata? {
        for (i in player.mediaItemCount - 1 downTo 0) {
            val metadata = player.getMediaItemAt(i).metadata ?: continue
            if (metadata.id.isLocalMediaId() || metadata.id in autoplaySeeds) continue
            return metadata
        }
        return null
    }

    private class AutoplayFind(val items: List<MediaItem>, val radio: YouTubeQueue?, val reached: Boolean = true)

    private suspend fun autoplayCandidates(seed: com.shiny.music.models.MediaMetadata, hideExplicit: Boolean, hideVideos: Boolean): AutoplayFind =
        withContext(Dispatchers.IO) {
            val radio = YouTubeQueue(WatchEndpoint(videoId = seed.id, playlistId = "RDAMVM${seed.id}"), seed)
            val station = runCatching { radio.getInitialStatus().items }
            val fromRadio = station.getOrDefault(emptyList())
                .filter { it.mediaId != seed.id }
                .filterExplicit(hideExplicit).filterVideoSongs(hideVideos)
            if (fromRadio.isNotEmpty()) return@withContext AutoplayFind(fromRadio, radio)
            val related = runCatching {
                val endpoint = YouTube.next(WatchEndpoint(videoId = seed.id)).getOrNull()?.relatedEndpoint
                endpoint?.let { YouTube.related(it).getOrNull()?.songs }.orEmpty().map { it.toMediaItem() }
            }.getOrDefault(emptyList())
                .filter { it.mediaId != seed.id }
                .filterExplicit(hideExplicit).filterVideoSongs(hideVideos)
            if (related.isNotEmpty()) return@withContext AutoplayFind(related, null)
            val byArtist = runCatching {
                val artistId = seed.artists.firstNotNullOfOrNull { it.id } ?: return@runCatching emptyList()
                YouTube.artist(artistId).getOrNull()?.sections.orEmpty()
                    .flatMap { it.items }
                    .filterIsInstance<SongItem>()
                    .map { it.toMediaItem() }
            }.getOrDefault(emptyList())
                .filter { it.mediaId != seed.id }
                .filterExplicit(hideExplicit).filterVideoSongs(hideVideos)
            AutoplayFind(byArtist, null, reached = station.isSuccess || byArtist.isNotEmpty())
        }

    private fun upcomingInPlayOrder(limit: Int): Int {
        val timeline = player.currentTimeline
        var index = player.currentMediaItemIndex
        if (timeline.isEmpty || index !in 0 until timeline.windowCount) return 0
        var count = 0
        while (count < limit) {
            index = timeline.getNextWindowIndex(index, REPEAT_MODE_OFF, player.shuffleModeEnabled)
            if (index == C.INDEX_UNSET) break
            count++
        }
        return count
    }

    private fun continueWhenRunningOut() {
        if (!playerInitialized.value || !canAutoplay(cachedAutoLoadMore, together.isFollowing, player.repeatMode)) return
        if (!player.playWhenReady) return
        val current = player.currentMetadata?.id ?: return
        val offline = current.isLocalMediaId() || !isNetworkConnected.value
        if (currentQueue.hasNextPage() && !offline) return
        if (current == autoplayFoundNothingFor) return
        if (upcomingInPlayOrder(AUTOPLAY_TOP_UP_BELOW) >= AUTOPLAY_TOP_UP_BELOW) return
        if (offline) continueOffline() else ensureUpNext()
    }

    private fun continueOffline(minimum: Int = 15) {
        if (!playerInitialized.value || fillingUpNext || queueLoadsInFlight > 0) return
        val current = player.currentMetadata ?: return
        val requestVersion = autoplayRequestVersion
        val generation = playQueueGeneration
        fillingUpNext = true
        scope.launch(SilentHandler) {
            try {
                val songs = offlineAvailability.available()?.songs?.take(500).orEmpty()
                if (!isCurrentAutoplayRequest(cachedAutoLoadMore, requestVersion, autoplayRequestVersion) || together.isFollowing) return@launch
                if (generation != playQueueGeneration || player.currentMetadata?.id != current.id) return@launch
                val queued = queuedMediaIds()
                val pool = songs.filter { !(cachedHideExplicit && it.song.explicit) && !(cachedHideVideoSongsEffective && it.song.isVideo) }
                val fresh = intelligence.offlineNext(current, pool, queued, minimum + 5 - upcomingInPlayOrder(minimum))
                if (generation != playQueueGeneration || player.currentMetadata?.id != current.id) return@launch
                if (fresh.isNotEmpty()) {
                    fresh.forEach { upNextOrigins[it.id] = UpNextOrigin(RecSurface.OfflineAutoplay, CandidateSource.OnDevice.name) }
                    fresh.mapTo(autoplayAdded) { it.id }
                    appendToQueue(fresh.map { it.toMediaItem() }, ShufflePlacement.End)
                    updateQueuePageStatus()
                }
            } finally {
                fillingUpNext = false
            }
        }
    }

    fun ensureUpNext(minimum: Int = 15) {
        if (!playerInitialized.value || fillingUpNext || queueLoadsInFlight > 0 || queuePageLoadJob?.isActive == true) return

        if (!canAutoplay(cachedAutoLoadMore, together.isFollowing, player.repeatMode)) return
        if (cachedDisableLoadMoreWhenRepeatAll && player.repeatMode == REPEAT_MODE_ALL) return
        val current = player.currentMetadata ?: return
        val requestVersion = autoplayRequestVersion

        fun upcoming() = upcomingInPlayOrder(minimum)
        if (upcoming() >= minimum) return
        if (current.id.isLocalMediaId() || !isNetworkConnected.value) {
            continueOffline(minimum)
            return
        }
        fillingUpNext = true
        scope.launch(SilentHandler) {
            try {
                fun requestIsCurrent() = isCurrentAutoplayRequest(
                    cachedAutoLoadMore,
                    requestVersion,
                    autoplayRequestVersion,
                ) && !together.isFollowing
                val hideExplicit = cachedHideExplicit
                val hideVideos = cachedHideVideoSongsEffective
                val generation = playQueueGeneration
                var pages = 0
                while (requestIsCurrent() && upcoming() < minimum && currentQueue.hasNextPage() && pages++ < 3) {
                    val queue = currentQueue
                    val source = queue.pagesAreSource
                    val page = withContext(Dispatchers.IO) {
                        queue.nextPage().filterExplicit(hideExplicit).filterVideoSongs(hideVideos)
                    }
                    if (!requestIsCurrent() || generation != playQueueGeneration || queue !== currentQueue) return@launch
                    val items = if (source) page else personalise(page.filter { it.mediaId !in queuedMediaIds() }, upNextSurface(), queue = queue)
                    if (!requestIsCurrent() || generation != playQueueGeneration || queue !== currentQueue) return@launch
                    if (items.isEmpty()) break
                    if (!source) items.mapTo(autoplayAdded) { it.mediaId }
                    appendToQueue(items, if (source) ShufflePlacement.Mixed else ShufflePlacement.End)
                    updateQueuePageStatus()
                }

                if (requestIsCurrent() && upcoming() < minimum && player.currentMetadata?.id == current.id &&
                    !current.id.isLocalMediaId() && isNetworkConnected.value
                ) {
                    var added = false
                    var unreachable = false
                    var tries = 0

                    while (!added && tries++ < 4 && requestIsCurrent() && generation == playQueueGeneration) {
                        val seed = nextAutoplaySeed() ?: break
                        autoplaySeeds += seed.id
                        val found = autoplayCandidates(seed, hideExplicit, hideVideos)
                        if (!requestIsCurrent() || generation != playQueueGeneration) return@launch
                        if (!found.reached) {
                            autoplaySeeds -= seed.id
                            unreachable = true
                            break
                        }
                        val queued = queuedMediaIds()
                        val offered = found.items.filter { it.mediaId !in queued }.distinctBy { it.mediaId }
                        val usable = personalise(offered, RecSurface.Autoplay, seed = seed)
                        val fresh = usable.take(minimum + 5 - upcoming())
                        if (!requestIsCurrent() || generation != playQueueGeneration) return@launch
                        if (fresh.isEmpty()) continue
                        fresh.mapTo(autoplayAdded) { it.mediaId }
                        appendToQueue(fresh, ShufflePlacement.End)
                        added = true

                        val radio = found.radio
                        val left = usable.drop(fresh.size).mapTo(HashSet()) { it.mediaId }
                        radio?.putBack(offered.filter { it.mediaId in left })
                        if (radio != null && !currentQueue.hasNextPage()) {
                            currentQueue = radio
                            autoplayRadio = true
                        }
                        updateQueuePageStatus()
                    }
                    when {
                        added -> forgetAutoplayFailures()
                        unreachable -> retryAutoplayLater()
                        else -> autoplayFoundNothingFor = current.id
                    }
                }
            } finally {
                fillingUpNext = false
            }
        }
    }

    fun toggleAutoplay(): Boolean {
        val choice = autoplayTapped(cachedAutoLoadMore, player.repeatMode)
        if (player.repeatMode != choice.repeatMode) player.repeatMode = choice.repeatMode
        setAutoplayEnabled(choice.enabled)
        return choice.enabled
    }

    fun setAutoplayEnabled(enabled: Boolean) {
        updateAutoplayEnabled(enabled)
        scope.launch {
            dataStore.edit { settings -> settings[AutoLoadMoreKey] = enabled }
        }
    }

    private fun updateAutoplayEnabled(enabled: Boolean) {
        if (cachedAutoLoadMore == enabled) return
        cachedAutoLoadMore = enabled
        autoplayRequestVersion++
        if (enabled) {
            autoplayFoundNothingFor = null
            forgetAutoplayFailures()
            loadQueuePageIfRunningLow()
            continueWhenRunningOut()
        } else {
            autoplayRetryJob?.cancel()
            dropAutoplaySongs()
        }
        updateQueuePageStatus()
    }

    fun startRadioSeamlessly() {

        if (!playerInitialized.value) {
            Timber.tag(TAG).w("startRadioSeamlessly called before player initialization")
            return
        }

        val currentMediaMetadata = player.currentMetadata ?: return

        val currentIndex = player.currentMediaItemIndex
        val currentMediaId = currentMediaMetadata.id

        scope.launch(SilentHandler) {

            val radioQueue = YouTubeQueue(
                endpoint = WatchEndpoint(
                    videoId = currentMediaId
                )
            )

            try {
                val initialStatus = withContext(Dispatchers.IO) {
                    radioQueue.getInitialStatus()
                        .filterExplicit(cachedHideExplicit)
                        .filterVideoSongs(cachedHideVideoSongsEffective)
                }

                if (initialStatus.title != null) {
                    queueTitle = initialStatus.title
                }

                val radioItems = personalise(
                    initialStatus.items.filter { item -> item.mediaId != currentMediaId },
                    RecSurface.Radio,
                    kept = player.currentMediaItemIndex + 1,
                )

                if (radioItems.isNotEmpty()) {
                    val itemCount = player.mediaItemCount

                    if (itemCount > currentIndex + 1) {
                        player.removeMediaItems(currentIndex + 1, itemCount)
                    }
                    queueIsPreShuffled = false

                    player.addMediaItems(currentIndex + 1, radioItems)
                    if (player.shuffleModeEnabled) {
                        val shufflePlaylistFirst = cachedShufflePlaylistFirst
                        applyShuffleOrder(player.currentMediaItemIndex, player.mediaItemCount, shufflePlaylistFirst)
                    }
                }

                currentQueue = radioQueue
                updateQueuePageStatus()
            } catch (e: Exception) {

                try {
                    val nextResult = withContext(Dispatchers.IO) {
                        YouTube.next(WatchEndpoint(videoId = currentMediaId)).getOrNull()
                    }
                    nextResult?.relatedEndpoint?.let { relatedEndpoint ->
                        val relatedPage = withContext(Dispatchers.IO) {
                            YouTube.related(relatedEndpoint).getOrNull()
                        }
                        relatedPage?.songs?.let { songs ->
                            val radioItems = songs
                                .filter { it.id != currentMediaId }
                                .map { it.toMediaItem() }
                                .filterExplicit(cachedHideExplicit)
                                .filterVideoSongs(cachedHideVideoSongsEffective)

                            if (radioItems.isNotEmpty()) {
                                val itemCount = player.mediaItemCount
                                if (itemCount > currentIndex + 1) {
                                    player.removeMediaItems(currentIndex + 1, itemCount)
                                }
                                player.addMediaItems(currentIndex + 1, radioItems)
                                if (player.shuffleModeEnabled) {
                                    val shufflePlaylistFirst = cachedShufflePlaylistFirst
                                    applyShuffleOrder(player.currentMediaItemIndex, player.mediaItemCount, shufflePlaylistFirst)
                                }
                            }
                        }
                    }
                } catch (_: Exception) {

                }
            }
        }
    }

    fun getAutomixAlbum(albumId: String) {
        scope.launch(SilentHandler) {
            YouTube
                .album(albumId)
                .onSuccess {
                    getAutomix(it.album.playlistId)
                }
        }
    }

    fun getAutomix(playlistId: String) {
        if (cachedSimilarContent &&
            !(cachedDisableLoadMoreWhenRepeatAll && player.repeatMode == REPEAT_MODE_ALL)) {
            scope.launch(SilentHandler) {
                try {

                    YouTube.next(WatchEndpoint(playlistId = playlistId))
                        .onSuccess { firstResult ->
                            YouTube.next(WatchEndpoint(playlistId = firstResult.endpoint.playlistId))
                                .onSuccess { secondResult ->
                                    automixItems.value = secondResult.items.map { song ->
                                        song.toMediaItem()
                                    }
                                }
                                .onFailure {

                                    if (firstResult.items.isNotEmpty()) {
                                        automixItems.value = firstResult.items.map { song ->
                                            song.toMediaItem()
                                        }
                                    }
                                }
                        }
                        .onFailure {

                            val currentSong = player.currentMetadata
                            if (currentSong != null) {

                                YouTube.next(WatchEndpoint(
                                    videoId = currentSong.id
                                )).onSuccess { radioResult ->
                                    val filteredItems = radioResult.items
                                        .filter { it.id != currentSong.id }
                                        .map { it.toMediaItem() }
                                    if (filteredItems.isNotEmpty()) {
                                        automixItems.value = filteredItems
                                    }
                                }.onFailure {

                                    YouTube.next(WatchEndpoint(videoId = currentSong.id)).getOrNull()?.relatedEndpoint?.let { relatedEndpoint ->
                                        YouTube.related(relatedEndpoint).onSuccess { relatedPage ->
                                            val relatedItems = relatedPage.songs
                                                .filter { it.id != currentSong.id }
                                                .map { it.toMediaItem() }
                                            if (relatedItems.isNotEmpty()) {
                                                automixItems.value = relatedItems

                                            }
                                        }
                                    }
                                }
                            }
                        }
                } catch (_: Exception) {

                }
            }
        }
    }

    fun addToQueueAutomix(
        item: MediaItem,
        position: Int,
    ) {
        automixItems.value =
            automixItems.value.toMutableList().apply {
                removeAt(position)
            }
        addToQueue(listOf(item))
    }

    fun playNextAutomix(
        item: MediaItem,
        position: Int,
    ) {
        automixItems.value =
            automixItems.value.toMutableList().apply {
                removeAt(position)
            }
        playNext(listOf(item))
    }

    fun clearAutomix() {
        automixItems.value = emptyList()
    }

    fun playNext(items: List<MediaItem>) {
        if (items.isEmpty()) return
        items.forEach { autoplayAdded -= it.mediaId }
        if (player.mediaItemCount == 0) {
            sessions.queueStarting(fills = true)
            detachFromSourceQueue()
            player.setMediaItems(items)
            player.prepare()
            player.play()
            sessions.control.onQueueReplaced(loaded = true)
            return
        }
        removeQueuedDuplicatesOf(items)
        insertIntoQueue(player.currentMediaItemIndex + 1, items, ShufflePlacement.Next)
        player.prepare()
    }

    fun addToQueue(items: List<MediaItem>) {
        items.forEach { autoplayAdded -= it.mediaId }
        if (items.isEmpty()) return
        removeQueuedDuplicatesOf(items)
        appendToQueue(items, ShufflePlacement.End)
        player.prepare()
    }

    fun addSessionPicks(items: List<MediaItem>, slot: Int) {
        if (items.isEmpty() || player.mediaItemCount == 0) return
        items.forEach { autoplayAdded -= it.mediaId }
        val current = player.currentMediaItemIndex
        if (!player.shuffleModeEnabled) {
            insertIntoQueue(current + 1 + slot, items, ShufflePlacement.Next)
            return
        }
        val from = player.mediaItemCount
        insertIntoQueue(from, items, ShufflePlacement.Next)
        if (slot > 0) {
            repeat(items.size) { offset ->
                setPlayOrder(playOrderWithMoved(currentPlayOrder(), current, from + offset, slot + items.size - 1))
            }
        }
    }

    fun playSharedRecording() {
        val current = player
        if (playbackQuality.value?.let { it.online && it.id == current.currentMediaItem?.mediaId } != true) return
        handoff?.cancel()
        val index = current.currentMediaItemIndex
        val position = current.currentPosition.coerceAtLeast(0)
        current.stop()
        current.seekTo(index, position)
        current.prepare()
    }

    fun replaceQueueItem(oldId: String, newItem: MediaItem, playIfCurrent: Boolean = false): Boolean {
        val count = player.mediaItemCount
        if (count == 0) return false
        val current = player.currentMediaItemIndex
        val newId = newItem.mediaId
        if (oldId == newId) {
            var present = false
            for (i in 0 until count) {
                if (player.getMediaItemAt(i).mediaId == oldId) {
                    present = true
                    if (i == current && playIfCurrent && !player.playWhenReady) {
                        if (player.playbackState == STATE_IDLE || player.playbackState == Player.STATE_ENDED) {
                            player.prepare()
                        }
                        player.play()
                    }
                    break
                }
            }
            return present
        }

        val wasPlaying = player.playWhenReady
        var replaced = false
        var currentWasReplaced = false
        for (i in 0 until count) {
            if (player.getMediaItemAt(i).mediaId == oldId) {
                replaced = true
                if (i == current) {
                    currentWasReplaced = true
                    blendInterrupted = true
                }
                player.replaceMediaItem(i, newItem)
            }
        }
        if (!replaced) return false

        if (cachedPreventDuplicateTracks) {
            val activeIndex = player.currentMediaItemIndex
            var keptOne = activeIndex in 0 until player.mediaItemCount &&
                player.getMediaItemAt(activeIndex).mediaId == newId
            for (i in player.mediaItemCount - 1 downTo 0) {
                if (player.getMediaItemAt(i).mediaId == newId && i != activeIndex) {
                    if (!keptOne) {
                        keptOne = true
                    } else {
                        player.removeMediaItem(i)
                    }
                }
            }
        }

        if (currentWasReplaced) {
            val updatedCurrent = player.currentMediaItemIndex
            if (updatedCurrent in 0 until player.mediaItemCount) {
                player.seekTo(updatedCurrent, 0L)
            }
            player.prepare()
            currentMediaMetadata.value = player.currentMetadata
            if (playIfCurrent || wasPlaying) {
                player.play()
            }
        }
        if (cachedPersistentQueue) saveQueueToDisk()
        return true
    }

    private fun removeQueuedDuplicatesOf(items: List<MediaItem>) {
        if (!cachedPreventDuplicateTracks) return
        val ids = items.mapTo(HashSet()) { it.mediaId }
        val current = player.currentMediaItemIndex
        for (i in player.mediaItemCount - 1 downTo 0) {
            if (i != current && player.getMediaItemAt(i).mediaId in ids) player.removeMediaItem(i)
        }
    }

    private fun detachFromSourceQueue() {
        queuePageLoadJob?.cancel()
        queuePageLoadJob = null
        queueBeforeLoad = null
        currentQueue = EmptyQueue
        playQueueGeneration++
        queueSessionId.value++
        queueIsPreShuffled = false
        queueUndo.value = null
        updateQueuePageStatus()
        sessions.control.onQueueReplaced(loaded = false)
    }

    fun moveUpcoming(mediaIndex: Int, toUpcomingSlot: Int) {
        val current = player.currentMediaItemIndex
        if (mediaIndex !in 0 until player.mediaItemCount || mediaIndex == current) return
        autoplayAdded -= player.getMediaItemAt(mediaIndex).mediaId
        if (player.shuffleModeEnabled) {
            val order = currentPlayOrder()
            if (order.isEmpty()) return
            setPlayOrder(playOrderWithMoved(order, current, mediaIndex, toUpcomingSlot))
        } else {
            val removedBefore = if (mediaIndex < current) 1 else 0
            val target = (current - removedBefore + 1 + toUpcomingSlot).coerceIn(0, player.mediaItemCount - 1)
            if (target != mediaIndex) player.moveMediaItem(mediaIndex, target)
        }
        queueUndo.value = null
        if (cachedPersistentQueue) saveQueueToDisk()
    }

    fun playQueueItemNext(mediaIndex: Int) = moveUpcoming(mediaIndex, 0)

    fun removeQueueItem(mediaIndex: Int) {
        if (mediaIndex !in 0 until player.mediaItemCount || mediaIndex == player.currentMediaItemIndex) return
        removeQueueItems(listOf(mediaIndex), player.getMediaItemAt(mediaIndex).metadata?.title)
    }

    fun clearUpcoming() {
        val timeline = player.currentTimeline
        var index = player.currentMediaItemIndex
        if (timeline.isEmpty || index !in 0 until timeline.windowCount) return
        val upcoming = mutableListOf<Int>()
        while (true) {
            index = timeline.getNextWindowIndex(index, REPEAT_MODE_OFF, player.shuffleModeEnabled)
            if (index == C.INDEX_UNSET) break
            upcoming += index
        }
        if (upcoming.isEmpty()) return
        val source = currentQueue.takeIf { it.hasNextPage() }
        if (source != null) {
            queuePageLoadJob?.cancel()
            queuePageLoadJob = null
            currentQueue = EmptyQueue
            updateQueuePageStatus()
        }
        removeQueueItems(upcoming, null, source)
    }

    private fun removeQueueItems(indices: List<Int>, title: String?, pausedQueue: Queue? = null) {
        val previousOrder = if (player.shuffleModeEnabled) currentPlayOrder().takeIf { it.isNotEmpty() } else null
        val ascending = indices.distinct().sorted()
        val removed = ascending.map { it to player.getMediaItemAt(it) }
        if (ascending.last() - ascending.first() + 1 == ascending.size) {
            player.removeMediaItems(ascending.first(), ascending.last() + 1)
        } else {
            ascending.asReversed().forEach { player.removeMediaItem(it) }
        }
        queueUndo.value = QueueUndo(
            id = ++queueUndoId,
            title = title,
            count = removed.size,
            removed = removed,
            previousOrder = previousOrder,
            itemsAfter = List(player.mediaItemCount) { player.getMediaItemAt(it) },
            pausedQueue = pausedQueue,
        )
        if (cachedPersistentQueue) saveQueueToDisk()
    }

    private fun QueueUndo.stillApplies(): Boolean {
        if (player.mediaItemCount < itemsAfter.size) return false
        return itemsAfter.indices.all { player.getMediaItemAt(it) === itemsAfter[it] }
    }

    fun undoQueueEdit(id: Long) {
        val undo = queueUndo.value?.takeIf { it.id == id } ?: return
        queueUndo.value = null
        if (!undo.stillApplies()) return
        val appendedFrom = undo.itemsAfter.size
        val appendedCount = player.mediaItemCount - appendedFrom
        undo.removed.forEach { (index, item) -> player.addMediaItem(index, item) }
        val previousOrder = undo.previousOrder
        if (player.shuffleModeEnabled && previousOrder != null) {
            val restoredCount = appendedFrom + undo.removed.size
            setPlayOrder(previousOrder + IntArray(appendedCount) { restoredCount + it })
        }
        if (undo.pausedQueue != null && currentQueue === EmptyQueue) {
            currentQueue = undo.pausedQueue
            updateQueuePageStatus()
        }
        if (player.playbackState == STATE_IDLE) player.prepare()
        if (cachedPersistentQueue) saveQueueToDisk()
    }

    fun dismissQueueUndo(id: Long) {
        if (queueUndo.value?.id == id) queueUndo.value = null
    }

    fun toggleLibrary() {
        scope.launch {
            val songToToggle = currentSong.first()
            songToToggle?.let {
                val isInLibrary = it.song.inLibrary != null
                val token = if (isInLibrary) it.song.libraryRemoveToken else it.song.libraryAddToken

                token?.let { feedbackToken ->
                    YouTube.feedback(listOf(feedbackToken))
                }

                database.query {
                    update(it.song.toggleLibrary())
                }
                currentMediaMetadata.value = player.currentMetadata
            }
        }
    }

    fun toggleLike() {
        scope.launch {
            val songToToggle = currentSong.first()
            songToToggle?.let {
                val song = it.song.toggleLike()
                database.query {
                    update(song)
                    syncUtils.likeSong(song)

                    if (cachedAutoDownloadOnLike && song.liked) {

                        val downloadRequest =
                            androidx.media3.exoplayer.offline.DownloadRequest
                                .Builder(song.id, song.id.toUri())
                                .setCustomCacheKey(song.id)
                                .setData(song.title.toByteArray())
                                .build()
                        androidx.media3.exoplayer.offline.DownloadService.sendAddDownload(
                            this@MusicService,
                            ExoDownloadService::class.java,
                            downloadRequest,
                            false
                        )
                    }
                }
                currentMediaMetadata.value = player.currentMetadata
            }
        }
    }

    fun toggleStartRadio() {
        startRadioSeamlessly()
    }

    private val loudnessTried = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private var loudnessJob: Job? = null
    private var gainJob: Job? = null
    private var gainSongId: String? = null
    private var gainTarget = 0

    private fun measureLocalLoudness() {
        val next = player.nextMediaItemIndex.takeIf { it != C.INDEX_UNSET }?.let(player::getMediaItemAt)
        val ids = listOfNotNull(player.currentMediaItem?.mediaId, next?.mediaId).filter { it.isLocalMediaId() && it !in loudnessTried }
        if (ids.isEmpty()) return
        val running = loudnessJob
        loudnessJob = resolveScope.launch {
            running?.join()
            if (dataStore.data.first().getOrNull(AudioNormalizationKey) == false) return@launch
            for (id in ids) {
                if (!loudnessTried.add(id)) continue
                try {
                    if (database.formatsByIds(listOf(id)).firstOrNull()?.loudnessDb != null) continue
                    val lufs = LocalLoudness.measure(this@MusicService, id.toUri()) { isActive } ?: continue
                    database.setMeasuredLoudness(id, lufs - LocalLoudness.STREAMING_LUFS)
                    Timber.tag(TAG).d("Measured a local song at %.1f LUFS", lufs)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Timber.tag(TAG).d(e, "Could not measure a local song")
                }
            }
        }
    }

    private fun applyGain(songId: String, target: Int) {
        val enhancer = loudnessEnhancer ?: return
        if (gainSongId == songId && gainTarget == target && (gainJob?.isActive == true || enhancer.enabled)) return
        val from = if (gainSongId == songId) gainTarget else target
        gainJob?.cancel()
        gainSongId = songId
        gainTarget = target
        val steps = if (player.isPlaying) (kotlin.math.abs(target - from) / GAIN_STEP_MB).coerceAtMost(40) else 0
        enhancer.setTargetGain(if (steps > 0) from else target)
        enhancer.enabled = true
        if (steps == 0) return
        gainJob = scope.launch {
            for (step in 1..steps) {
                delay(50)
                if (loudnessEnhancer !== enhancer) return@launch
                runCatching { enhancer.setTargetGain(from + (target - from) * step / steps) }
            }
        }
    }

    private fun clearGain(songId: String?) {
        gainJob?.cancel()
        gainSongId = songId
        gainTarget = 0
        loudnessEnhancer?.enabled = false
    }

    private fun setupLoudnessEnhancer() {
        val audioSessionId = player.audioSessionId

        if (audioSessionId == C.AUDIO_SESSION_ID_UNSET || audioSessionId <= 0) {
            Timber.tag(TAG).w("setupLoudnessEnhancer: invalid audioSessionId ($audioSessionId), cannot create effect yet")
            return
        }

        if (loudnessEnhancer == null) {
            try {
                loudnessEnhancer = LoudnessEnhancer(audioSessionId)
                Timber.tag(TAG).d("LoudnessEnhancer created for sessionId=$audioSessionId")
            } catch (e: Exception) {
                reportException(e)
                loudnessEnhancer = null
                return
            }
        }

        scope.launch {
            try {
                val currentMediaId = withContext(Dispatchers.Main) {
                    player.currentMediaItem?.mediaId
                }
                val albumId = withContext(Dispatchers.Main) {
                    player.currentMediaItem?.takeIf { it.mediaId.isLocalMediaId() && playsAlbumInOrder() && currentFileHasAlbumTag() }
                        ?.metadata?.album?.id
                }

                val normalizeAudio = withContext(Dispatchers.IO) {
                    dataStore.data.map { it.getOrNull(AudioNormalizationKey) ?: true }.first()
                }

                if (normalizeAudio && currentMediaId != null && !(cachedBitPerfectUsb && usbBitPerfect.engaged)) {
                    val format = withContext(Dispatchers.IO) {
                        database.format(currentMediaId).first()
                    }

                    Timber.tag(TAG).d("Audio normalization enabled: $normalizeAudio")
                    Timber.tag(TAG).d("Format loudnessDb: ${format?.loudnessDb}, perceptualLoudnessDb: ${format?.perceptualLoudnessDb}")

                    val ownLoudness = format?.loudnessDb ?: format?.perceptualLoudnessDb
                    val loudness = ownLoudness?.let { own ->
                        albumId?.let { withContext(Dispatchers.IO) { database.loudestInLocalAlbum(it) } } ?: own
                    }

                    withContext(Dispatchers.Main) {
                        if (player.currentMediaItem?.mediaId != currentMediaId) return@withContext
                        val measuredDb = loudness?.let { -it.toFloat() }
                        val gainDb = if (currentMediaId.isLocalMediaId()) replayGainDb() ?: measuredDb else measuredDb ?: replayGainDb()
                        if (gainDb != null) {
                            val targetGain = (gainDb * 100).toInt()
                            val clampedGain = targetGain.coerceIn(MIN_GAIN_MB, MAX_GAIN_MB)

                            Timber.tag(TAG).d("Calculated raw normalization gain: $targetGain mB")

                            try {
                                applyGain(currentMediaId, clampedGain)
                                Timber.tag(TAG).i("LoudnessEnhancer gain applied: $clampedGain mB")
                            } catch (e: Exception) {
                                Timber.tag(TAG).e(e, "Failed to apply loudness enhancement")
                                reportException(e)
                                releaseLoudnessEnhancer()
                            }
                        } else {
                            clearGain(currentMediaId)
                            Timber.tag(TAG).w("Normalization enabled but no loudness data available - no normalization applied")
                        }
                    }
                } else {
                    withContext(Dispatchers.Main) {
                        clearGain(currentMediaId)
                        Timber.tag(TAG).d("setupLoudnessEnhancer: normalization disabled or mediaId unavailable")
                    }
                }
            } catch (e: Exception) {
                reportException(e)
                releaseLoudnessEnhancer()
            }
        }
    }

    private fun releaseLoudnessEnhancer() {
        try {
            loudnessEnhancer?.release()
            Timber.tag(TAG).d("LoudnessEnhancer released")
        } catch (e: Exception) {
            reportException(e)
            Timber.tag(TAG).e(e, "Error releasing LoudnessEnhancer: ${e.message}")
        } finally {
            loudnessEnhancer = null
        }
    }

    private fun openAudioEffectSession() {
        if (isAudioEffectSessionOpened) return
        isAudioEffectSessionOpened = true
        setupLoudnessEnhancer()
        sendBroadcast(
            Intent(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION).apply {
                putExtra(AudioEffect.EXTRA_AUDIO_SESSION, player.audioSessionId)
                putExtra(AudioEffect.EXTRA_PACKAGE_NAME, packageName)
                putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
            },
        )
    }

    private fun closeAudioEffectSession() {
        if (!isAudioEffectSessionOpened) return
        isAudioEffectSessionOpened = false
        releaseLoudnessEnhancer()
        sendBroadcast(
            Intent(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION).apply {
                putExtra(AudioEffect.EXTRA_AUDIO_SESSION, player.audioSessionId)
                putExtra(AudioEffect.EXTRA_PACKAGE_NAME, packageName)
            },
        )
    }

    override fun onMediaItemTransition(
        mediaItem: MediaItem?,
        reason: Int,
    ) {
        handoff?.cancel()
        currentLosslessId = mediaItem?.mediaId
        lossless.retain(mediaItem?.mediaId, upcomingFlacIds)
        jioSaavn.retain(mediaItem?.mediaId, upcomingSaavnIds)
        lookUpBetter(mediaItem?.metadata)

        Timber.tag("fix403").d("media.transition item=${mediaItem?.mediaId} reason=$reason")
        socialPresencePublisher.notifyChanged()

        lastPlaybackSpeed = -1.0f 

        noteListenTransition(mediaItem, reason)
        onTracksChanged(player.currentTracks)
        preloadUpcomingItems()
        setupLoudnessEnhancer()
        measureLocalLoudness()

        discordUpdateJob?.cancel()

        loadQueuePageIfRunningLow(isRepeatTransition = reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT)
        if (reason != Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) continueWhenRunningOut()

        if (cachedPersistentQueue) {
            saveQueueToDisk()
        }
    }

    override fun onPlaybackStateChanged(
        @Player.State playbackState: Int,
    ) {

        if (playbackState == Player.STATE_ENDED) {
            if (player.repeatMode == REPEAT_MODE_ALL && player.mediaItemCount > 0) {

                val first = player.currentTimeline.getFirstWindowIndex(player.shuffleModeEnabled)
                player.seekTo(if (first == C.INDEX_UNSET) 0 else first, 0)
                player.prepare()
                player.play()
            } else {
                listenTracker.end(EndReason.Finished)
            }
        }

        if (cachedPersistentQueue && !isSilenceSkipping) {
            saveQueueToDisk()
        }

        if (playbackState == Player.STATE_IDLE) shutDownIfStoppedWithoutUi()

        if (playbackState == Player.STATE_READY) {
            consecutivePlaybackErr = 0
            retryCount = 0
            waitingForNetworkConnection.value = false
            retryJob?.cancel()
            if (listenTracker.current == null) beginListen(player.currentMediaItem)
            player.duration.takeIf { it != C.TIME_UNSET }?.let(listenTracker::setDuration)

            player.currentMediaItem?.mediaId?.let { mediaId ->
                if ((currentMediaIdRetryCount[mediaId] ?: 0) == 0) return@let
                retryBudgetJob?.cancel()
                retryBudgetJob = scope.launch {
                    delay(RETRY_BUDGET_REFILL_MS)
                    if (player.currentMediaItem?.mediaId == mediaId && player.playerError == null) {
                        resetRetryCount(mediaId)
                        Timber.tag(TAG).d("$mediaId played $RETRY_BUDGET_REFILL_MS ms without an error, reset retry count")
                    }
                }
            }
            scheduleCrossfade()
        }
    }

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        com.shiny.music.ui.liquid.lockscreen.LockScreenGate.onPlayingChanged(playWhenReady)

        if (playWhenReady && player.playbackState == STATE_IDLE && player.mediaItemCount > 0 &&
            (restoredQueueAwaitingPrepare || player.playerError != null)
        ) {
            restoredQueueAwaitingPrepare = false
            player.prepare()
        }

        if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST) {
            if (playWhenReady) {
                isPausedByVolumeMute = false
                if (waitingForNetworkConnection.value && connectivityObserver.isCurrentlyConnected()) {
                    isNetworkConnected.value = true
                    triggerRetry(resume = true)
                }
            }

            if (!playWhenReady && pausedUntilFocusReturns) {
                pausedUntilFocusReturns = false
            } else if (!playWhenReady && !isPausedByVolumeMute) {
                wasPlayingBeforeVolumeMute = false
                waitingForDelayedAudioFocus = false
                wasPlayingBeforeAudioFocusLoss = false
            }
        }

        if (playWhenReady) {
            setupLoudnessEnhancer()
        }
        if (headless) watchHeadlessPause()
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        listenTracker.setPlaying(isPlaying)
        if (isPlaying) {
            if (playbackQuality.value?.status == FlacStatus.Expired) playbackQuality.value = activeQuality(player.currentTracks)
            preloadUpcomingItems()

            continueWhenRunningOut()
        }
        socialPresencePublisher.notifyChanged()
    }

    override fun onTimelineChanged(timeline: Timeline, reason: Int) {
        if (reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) handoff?.cancel()
        if (reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED && player.isPlaying) {
            preloadUpcomingItems()
        }
        if (reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED && queueUndo.value?.stillApplies() == false) {
            queueUndo.value = null
        }
    }

    override fun onEvents(
        player: Player,
        events: Player.Events,
    ) {
        if (player === this.player && events.containsAny(
                Player.EVENT_TRACKS_CHANGED, Player.EVENT_PLAYBACK_STATE_CHANGED,
                Player.EVENT_MEDIA_ITEM_TRANSITION, EVENT_TIMELINE_CHANGED
            )
        ) playbackQuality.value = activeQuality(player.currentTracks)
        if (player === this.player && events.containsAny(Player.EVENT_IS_PLAYING_CHANGED,
                Player.EVENT_TRACKS_CHANGED, Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_TIMELINE_CHANGED,
                Player.EVENT_POSITION_DISCONTINUITY, Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED,
                Player.EVENT_REPEAT_MODE_CHANGED, Player.EVENT_PLAYBACK_PARAMETERS_CHANGED)
        ) {
            if (events.containsAny(Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED, Player.EVENT_REPEAT_MODE_CHANGED)) {
                scheduleCrossfade()
                preloadUpcomingItems()
            }
            maybeUpgrade()
        }
        if (events.containsAny(
                Player.EVENT_PLAYBACK_STATE_CHANGED,
                Player.EVENT_PLAY_WHEN_READY_CHANGED,
                Player.EVENT_MEDIA_ITEM_TRANSITION,
                EVENT_TIMELINE_CHANGED,
                EVENT_POSITION_DISCONTINUITY
            )
        ) {
            scheduleCrossfade()
            val isBufferingOrReady =
                player.playbackState == Player.STATE_BUFFERING || player.playbackState == Player.STATE_READY
            if (isBufferingOrReady && player.playWhenReady) {
                if (isPhoneCallActive()) {
                    holdPlaybackForCall()
                } else {
                    when (requestAudioFocusStatus()) {
                        AudioManager.AUDIOFOCUS_REQUEST_GRANTED -> openAudioEffectSession()
                        AudioManager.AUDIOFOCUS_REQUEST_DELAYED -> {
                            waitingForDelayedAudioFocus = true
                            pauseUntilFocusReturns()
                        }
                        else -> holdPlaybackForCall()
                    }
                }
            } else {
                closeAudioEffectSession()
            }
        }
        if (events.containsAny(EVENT_TIMELINE_CHANGED, EVENT_POSITION_DISCONTINUITY)) {
            currentMediaMetadata.value = player.currentMetadata
        }

        if (events.containsAny(Player.EVENT_IS_PLAYING_CHANGED)) {
            updateWidgetUI(player.isPlaying)
            if (player.isPlaying) {
                startWidgetUpdates()
            } else {
                stopWidgetUpdates()
            }
            updateWakeAndWifiLock()
        } else if (events.containsAny(Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_PLAYBACK_STATE_CHANGED, Player.EVENT_IS_LOADING_CHANGED)) {
            updateWakeAndWifiLock()
        }

        if (events.containsAny(
                Player.EVENT_IS_PLAYING_CHANGED,
                Player.EVENT_PLAY_WHEN_READY_CHANGED,
                Player.EVENT_PLAYBACK_STATE_CHANGED,
                Player.EVENT_MEDIA_ITEM_TRANSITION,
                Player.EVENT_MEDIA_METADATA_CHANGED,
                EVENT_POSITION_DISCONTINUITY,
            )
        ) {
            scheduleDiscordPresenceSync()
        }
    }

    override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
        updateNotification()
        if (shuffleModeEnabled && !showingSession) {

            queueIsPreShuffled = false
            if (player.mediaItemCount == 0) return

            val shufflePlaylistFirst = cachedShufflePlaylistFirst
            val currentIndex = player.currentMediaItemIndex
            val totalCount = player.mediaItemCount

            applyShuffleOrder(currentIndex, totalCount, shufflePlaylistFirst, keepPlayed = true)
            loadQueuePageIfRunningLow()
        }
        queueUndo.value = null

        if (cachedRememberShuffleAndRepeat) {
            scope.launch {
                dataStore.edit { settings ->
                    settings[ShuffleModeKey] = shuffleModeEnabled
                }
            }
        }

        if (cachedPersistentQueue) {
            saveQueueToDisk()
        }
    }

    override fun onRepeatModeChanged(repeatMode: Int) {

        cachedRepeatMode = repeatMode
        updateNotification()
        if (repeatMode == REPEAT_MODE_OFF && !showingSession) {
            loadQueuePageIfRunningLow()
            continueWhenRunningOut()
        }
        updateQueuePageStatus()
        scope.launch {
            dataStore.edit { settings ->
                settings[RepeatModeKey] = repeatMode
            }
        }

        if (cachedPersistentQueue) {
            saveQueueToDisk()
        }
    }

    private fun applyShuffleOrder(
        currentIndex: Int,
        totalCount: Int,
        shufflePlaylistFirst: Boolean,
        keepPlayed: Boolean = false,
    ) {
        if (currentIndex !in 0 until totalCount) return

        if (queueIsPreShuffled) {

            player.setShuffleOrder(DefaultShuffleOrder(IntArray(totalCount) { it }, System.currentTimeMillis()))
            return
        }

        val order = shuffleOrderFrom(
            totalCount = totalCount,
            currentIndex = currentIndex,
            keepPlayed = keepPlayed,
            originalSize = if (shufflePlaylistFirst) originalQueueSize else 0,
        )
        player.setShuffleOrder(DefaultShuffleOrder(order, System.currentTimeMillis()))
    }

    override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
        super.onPlaybackParametersChanged(playbackParameters)
        if (playbackParameters.speed != lastPlaybackSpeed) {
            lastPlaybackSpeed = playbackParameters.speed

            scheduleDiscordPresenceSync(delayMs = 1_000L)
        }
    }

    private fun getHttpResponseCode(error: PlaybackException): Int? {
        var cause: Throwable? = error.cause
        while (cause != null) {
            if (cause is HttpDataSource.InvalidResponseCodeException) {
                return cause.responseCode
            }
            cause = cause.cause
        }
        return null
    }

    private fun isExpiredUrlError(error: PlaybackException): Boolean {
        val responseCode = getHttpResponseCode(error)
        return responseCode == 403 || responseCode == 410
    }

    private fun isRangeNotSatisfiableError(error: PlaybackException): Boolean {
        val responseCode = getHttpResponseCode(error)
        return responseCode == 416
    }

    private fun isPageReloadError(error: PlaybackException): Boolean {
        val errorMessage = error.message?.lowercase() ?: ""
        val causeMessage = error.cause?.message?.lowercase() ?: ""
        val innerCauseMessage = error.cause?.cause?.message?.lowercase() ?: ""

        val reloadKeywords = listOf(
            "page needs to be reloaded",
            "pagina deve essere ricaricata",
            "la pagina deve essere ricaricata",
            "page must be reloaded",
            "reload",
            "ricaricata"
        )

        return reloadKeywords.any { keyword ->
            errorMessage.contains(keyword) ||
            causeMessage.contains(keyword) ||
            innerCauseMessage.contains(keyword)
        }
    }

    private fun networkCauseIn(error: PlaybackException): Throwable? {
        var cause: Throwable? = error
        var depth = 0
        while (cause != null && depth++ < 12) {
            when {
                cause is java.net.UnknownHostException ||
                    cause is java.net.ConnectException ||
                    cause is java.net.NoRouteToHostException ||
                    cause is java.net.SocketTimeoutException -> return cause
                cause is PlaybackException && (
                    cause.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                        cause.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT
                    ) -> return cause
            }
            cause = cause.cause
        }
        return null
    }

    private fun securityCauseIn(error: PlaybackException): Boolean {
        var cause: Throwable? = error
        var depth = 0
        while (cause != null && depth++ < 12) {
            if (cause is SecurityException) return true
            cause = cause.cause
        }
        return false
    }

    private fun isNetworkRelatedError(error: PlaybackException): Boolean {

        if (isExpiredUrlError(error) || isRangeNotSatisfiableError(error) || isPageReloadError(error)) {
            return false
        }
        return error.errorCode == PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE ||
                networkCauseIn(error) != null
    }

    private fun isAudioRendererError(error: PlaybackException): Boolean {
        return error.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED ||
                error.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED ||
                (error.cause as? PlaybackException)?.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED ||
                (error.cause as? PlaybackException)?.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED ||
                error.errorCode == PlaybackException.ERROR_CODE_FAILED_RUNTIME_CHECK
    }

    private fun isCacheOrStreamCorruptionError(error: PlaybackException): Boolean {
        return error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED ||
                error.errorCode == PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE ||
                error.errorCode == PlaybackException.ERROR_CODE_IO_UNSPECIFIED
    }

    override fun onPlayerError(error: PlaybackException) {
        super.onPlayerError(error)

        if (!playerInitialized.value) {
            Timber.tag(TAG).e(error, "Player error occurred but player not initialized")
            return
        }

        val mediaId = player.currentMediaItem?.mediaId
        listenTracker.end(EndReason.Failed)
        val removedUpgrade = if (mediaId != null) upgrades.remove(mediaId) else null
        if (mediaId != null && removedUpgrade != null) {
            // The fallback has a different container and byte offsets. Reprepare at a time, never a byte.
            if (removedUpgrade.info.codec == "AAC") jioSaavn.reject(mediaId) else lossless.reject(mediaId)
            playbackQuality.value = null
            retryBudgetJob?.cancel()
            retryJob?.cancel()
            val failedPlayer = player
            val index = player.currentMediaItemIndex
            val position = player.currentPosition.coerceAtLeast(0)
            retryJob = scope.launch {
                kotlinx.coroutines.yield()
                if (player === failedPlayer && player.currentMediaItemIndex == index &&
                    player.currentMediaItem?.mediaId == mediaId && player.playerError != null
                ) {
                    player.seekTo(index, position)
                    player.prepare()
                }
            }
            return
        }
        Timber.tag(TAG).w(error, "Player error occurred for $mediaId: errorCode=${error.errorCode}, message=${error.message}")

        val resolveFailure = PlaybackHealth.resolveFailureIn(error)
        val isFallbackError = error.message?.contains("fallback", ignoreCase = true) == true
        if (!isFallbackError && resolveFailure == null) {
            reportException(error)
        }
        retryBudgetJob?.cancel()

        if (mediaId != null && mediaId.isLocalMediaId() &&
            (error as? ExoPlaybackException)?.type == ExoPlaybackException.TYPE_SOURCE
        ) {
            if (error.errorCode == PlaybackException.ERROR_CODE_IO_NO_PERMISSION || securityCauseIn(error)) {

                Timber.tag(TAG).w("No access to the phone's audio for $mediaId, asking for it")
                player.pause()
                PlaybackHealth.record(PlaybackHealth.Event.GaveUp(error.errorCodeName, "noAudioAccess", "stopped"))
                PlaybackHealth.notify(
                    PlaybackHealth.Notice(
                        title = player.currentMediaItem?.mediaMetadata?.title?.toString(),
                        skipped = false,
                        unavailable = false,
                        needsAudioAccess = true,
                    )
                )
                return
            }
            Timber.tag(TAG).w("Local file $mediaId can't be read, not retrying")
            markSongAsFailed(mediaId)
            handleFinalFailure(error, why = "localFile", unavailable = true)
            return
        }

        if (!connectivityObserver.isCurrentlyConnected() || networkCauseIn(error) is java.net.UnknownHostException) {
            if (!connectivityObserver.isCurrentlyConnected()) {
                isNetworkConnected.value = false
            }
            if (!isNetworkConnected.value && cachedAutoSkipNextOnError && !together.isFollowing && player.playWhenReady &&
                player.repeatMode != Player.REPEAT_MODE_ONE && player.hasNextMediaItem()
            ) {
                val failed = player
                val start = failed.currentMediaItemIndex
                val generation = playQueueGeneration
                retryJob?.cancel()
                retryJob = scope.launch {
                    kotlinx.coroutines.yield()
                    val available = offlineAvailability.available()
                    if (player !== failed || generation != playQueueGeneration || player.currentMediaItemIndex != start ||
                        player.currentMediaItem?.mediaId != mediaId || player.playerError == null || !player.playWhenReady) return@launch
                    val timeline = player.currentTimeline
                    if (available != null && !together.isFollowing) {
                        val next = com.shiny.music.ui.liquid.nextPlayableIndex(start, timeline.windowCount,
                            next = { timeline.getNextWindowIndex(it, REPEAT_MODE_OFF, player.shuffleModeEnabled) },
                            playable = { player.getMediaItemAt(it).mediaId in available.ids })
                        if (next != null) {
                            player.seekTo(next, C.TIME_UNSET)
                            player.prepare()
                            return@launch
                        }
                    }
                    if (connectivityObserver.isCurrentlyConnected()) player.prepare() else waitOnNetworkError()
                }
                return
            }
            Timber.tag(TAG).d("No usable network, waiting for connection")
            PlaybackHealth.record(PlaybackHealth.Event.Recovering(error.errorCodeName, "waitForNetwork", retryCount))
            waitOnNetworkError()
            return
        }

        if (mediaId != null && resolveFailure?.permanent == true) {
            Timber.tag(TAG).w("Song $mediaId is unavailable (${resolveFailure.status}: ${resolveFailure.reason}), not retrying")
            markSongAsFailed(mediaId)
            handleFinalFailure(error, why = "unavailable", unavailable = true)
            return
        }

        if (mediaId != null && hasExceededRetryLimit(mediaId)) {
            Timber.tag(TAG).w("Song $mediaId has exceeded retry limit, skipping")
            markSongAsFailed(mediaId)
            handleFinalFailure(error, why = resolveFailure?.why ?: "retryLimit")
            return
        }

        when {
            resolveFailure != null -> {
                Timber.tag(TAG).d("Stream resolution failed (${resolveFailure.why}), resolving again")
                handleGenericIOError(mediaId, error, action = "reresolve", clearCache = false)
                return
            }
            isAudioRendererError(error) -> {
                Timber.tag(TAG).d("AudioTrack error detected (${error.errorCode}), performing safe recovery")
                handleAudioRendererError(mediaId)
                return
            }
            isRangeNotSatisfiableError(error) -> {
                Timber.tag(TAG).d("Range Not Satisfiable (416) detected, performing strict recovery")
                handleRangeNotSatisfiableError(mediaId)
                return
            }
            isExpiredUrlError(error) -> {
                Timber.tag(TAG).d("Expired URL (403) detected, refreshing stream URL")
                handleExpiredUrlError(mediaId, error, action = "refreshUrl")
                return
            }
            isPageReloadError(error) -> {
                Timber.tag(TAG).d("Page reload error detected, performing strict recovery")
                handlePageReloadError(mediaId)
                return
            }
            isNetworkRelatedError(error) -> {
                Timber.tag(TAG).d("Network-related error detected, retrying with the cache kept")
                handleGenericIOError(mediaId, error, action = "network", clearCache = false)
                return
            }

            isCacheOrStreamCorruptionError(error) -> {
                Timber.tag(TAG).d("Cache or stream corruption detected, clearing cache and refreshing URL")
                if (mediaId != null) performAggressiveCacheClear(mediaId)
                handleExpiredUrlError(mediaId, error, action = "corruption")
                return
            }
        }

        if (error.errorCode == PlaybackException.ERROR_CODE_IO_UNSPECIFIED ||
            error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS) {
            Timber.tag(TAG).d("IO error detected (${error.errorCode}), attempting recovery")
            handleGenericIOError(mediaId, error, action = "io", clearCache = true)
            return
        }

        handleFinalFailure(error, why = "unrecoverable")
    }

    private fun recordRecovery(error: PlaybackException?, action: String, mediaId: String) {
        PlaybackHealth.record(
            PlaybackHealth.Event.Recovering(
                errorCode = error?.errorCodeName ?: "none",
                action = action,
                attempt = currentMediaIdRetryCount[mediaId] ?: 0,
            )
        )
    }

    private fun performAggressiveCacheClear(mediaId: String) {
        Timber.tag(TAG).d("Performing aggressive cache clear for $mediaId")

        forgetStreamUrlsForMedia(mediaId)

        try {
            playerCache.removeResource(mediaId)
            Timber.tag(TAG).d("Cleared player cache for $mediaId")
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Failed to clear player cache for $mediaId")
        }

        try {
            YTPlayerUtils.forceRefreshForVideo(mediaId)
            Timber.tag(TAG).d("Cleared decryption caches for $mediaId")
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Failed to clear decryption caches for $mediaId")
        }
    }

    private fun hasExceededRetryLimit(mediaId: String): Boolean {
        val currentRetries = currentMediaIdRetryCount[mediaId] ?: 0
        return currentRetries >= MAX_RETRY_PER_SONG
    }

    private fun incrementRetryCount(mediaId: String) {
        val currentRetries = currentMediaIdRetryCount[mediaId] ?: 0
        currentMediaIdRetryCount[mediaId] = currentRetries + 1
        Timber.tag(TAG).d("Retry count for $mediaId: ${currentRetries + 1}/$MAX_RETRY_PER_SONG")
    }

    private fun resetRetryCount(mediaId: String) {
        currentMediaIdRetryCount.remove(mediaId)
        recentlyFailedSongs.remove(mediaId)
    }

    private fun markSongAsFailed(mediaId: String) {
        recentlyFailedSongs.add(mediaId)
        currentMediaIdRetryCount.remove(mediaId)

        failedSongsClearJob?.cancel()
        failedSongsClearJob = scope.launch {
            delay(5 * 60 * 1000L) 
            recentlyFailedSongs.clear()
            Timber.tag(TAG).d("Cleared recently failed songs list")
        }
    }

    private fun handleAudioRendererError(mediaId: String?) {
        if (mediaId == null) {
            handleFinalFailure()
            return
        }

        incrementRetryCount(mediaId)
        recordRecovery(player.playerError, "audioTrack", mediaId)

        retryJob?.cancel()
        retryJob = scope.launch {
            try {

                val wasPlaying = player.playWhenReady
                player.pause()
                Timber.tag(TAG).d("Paused playback due to AudioTrack error")

                delay(RETRY_DELAY_MS * 3) 

                if (!playerInitialized.value) {
                    Timber.tag(TAG).w("Player no longer initialized, aborting AudioTrack recovery")
                    return@launch
                }

                val currentIndex = player.currentMediaItemIndex
                if (currentIndex != C.INDEX_UNSET) {

                    val currentPosition = player.currentPosition
                    player.seekTo(currentIndex, currentPosition)
                    player.prepare()

                    Timber.tag(TAG).d("Retrying playback for $mediaId after AudioTrack error")

                    if (wasPlaying) {
                        delay(500) 
                        if (hasAudioFocus && playerInitialized.value) {
                            player.play()
                        }
                    }
                } else {
                    Timber.tag(TAG).w("Invalid media item index during AudioTrack recovery")
                    handleFinalFailure()
                }
            } catch (e: Exception) {
                Timber.tag(TAG).e(e, "Error during AudioTrack error recovery")
                handleFinalFailure()
            }
        }
    }

    private fun handleRangeNotSatisfiableError(mediaId: String?) {
        if (mediaId == null) {
            handleFinalFailure()
            return
        }

        incrementRetryCount(mediaId)
        recordRecovery(player.playerError, "range416", mediaId)

        retryJob?.cancel()
        retryJob = scope.launch {

            performAggressiveCacheClear(mediaId)

            val currentIndex = player.currentMediaItemIndex
            player.seekTo(currentIndex, 0)
            player.prepare()

            Timber.tag(TAG).d("Retrying playback for $mediaId after 416 error (from position 0)")
        }
    }

    private fun handlePageReloadError(mediaId: String?) {
        if (mediaId == null) {
            handleFinalFailure()
            return
        }

        incrementRetryCount(mediaId)
        recordRecovery(player.playerError, "pageReload", mediaId)

        retryJob?.cancel()
        retryJob = scope.launch {
            Timber.tag(TAG).d("Handling page reload error for $mediaId")

            performAggressiveCacheClear(mediaId)

            val currentPosition = player.currentPosition
            val currentIndex = player.currentMediaItemIndex
            player.seekTo(currentIndex, currentPosition)
            player.prepare()

            Timber.tag(TAG).d("Retrying playback for $mediaId after page reload error")
        }
    }

    private fun handleExpiredUrlError(mediaId: String?, error: PlaybackException?, action: String) {
        if (mediaId == null) {
            handleFinalFailure(error)
            return
        }

        incrementRetryCount(mediaId)
        recordRecovery(error, action, mediaId)

        forgetStreamUrlsForMedia(mediaId)
        Timber.tag(TAG).d("Cleared cached URL for $mediaId")

        try {
            YTPlayerUtils.forceRefreshForVideo(mediaId)
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Failed to clear decryption caches")
        }

        retryJob?.cancel()
        retryJob = scope.launch {

            val currentPosition = player.currentPosition
            val currentIndex = player.currentMediaItemIndex
            player.seekTo(currentIndex, currentPosition)
            player.prepare()

            Timber.tag(TAG).d("Retrying playback for $mediaId after 403 error")
        }
    }

    private fun handleGenericIOError(
        mediaId: String?,
        error: PlaybackException?,
        action: String,
        clearCache: Boolean,
    ) {
        if (mediaId == null) {
            handleFinalFailure(error)
            return
        }

        incrementRetryCount(mediaId)
        recordRecovery(error, action, mediaId)
        val attempt = currentMediaIdRetryCount[mediaId] ?: 1

        retryJob?.cancel()
        retryJob = scope.launch {
            if (clearCache) {
                performAggressiveCacheClear(mediaId)
            } else {

                forgetStreamUrlsForMedia(mediaId)
            }

            delay(RETRY_DELAY_MS / 2 * (1L shl (attempt - 1).coerceIn(0, 3)))

            val currentPosition = player.currentPosition
            val currentIndex = player.currentMediaItemIndex
            player.seekTo(currentIndex, currentPosition)
            player.prepare()

            Timber.tag(TAG).d("Retrying playback for $mediaId after generic IO error")
        }
    }

    private fun handleFinalFailure(
        error: PlaybackException? = player.playerError,
        why: String = "recoveryFailed",
        unavailable: Boolean = false,
    ) {
        val mediaId = player.currentMediaItem?.mediaId
        val title = player.currentMediaItem?.mediaMetadata?.title?.toString()
        val skipped = if (!together.shouldSkipOnError()) {
            Timber.tag(TAG).d("Following Together session; holding instead of auto-skipping failed track")
            together.onGuestTrackFailed(mediaId)
            stopOnError()
            false
        } else if (cachedAutoSkipNextOnError) {
            Timber.tag(TAG).d("All recovery attempts exhausted, auto-skipping to next track")
            skipOnError()
        } else {
            Timber.tag(TAG).d("All recovery attempts exhausted, stopping playback")
            stopOnError()
            false
        }
        PlaybackHealth.record(
            PlaybackHealth.Event.GaveUp(
                errorCode = error?.errorCodeName ?: "none",
                why = why,
                outcome = if (skipped) "skipped" else "stopped",
            )
        )
        PlaybackHealth.notify(PlaybackHealth.Notice(title, skipped = skipped, unavailable = unavailable))
    }

    override fun onDeviceVolumeChanged(volume: Int, muted: Boolean) {
        super.onDeviceVolumeChanged(volume, muted)
        val pauseOnMute = cachedPauseOnMute

        if ((volume == 0 || muted) && pauseOnMute) {
            if (player.isPlaying) {
                wasPlayingBeforeVolumeMute = true
                isPausedByVolumeMute = true
                player.pause()
            }
        } else if (volume > 0 && !muted && pauseOnMute) {
            if (wasPlayingBeforeVolumeMute && !player.isPlaying) {
                wasPlayingBeforeVolumeMute = false
                isPausedByVolumeMute = false
                resumePlayback()
            }
        }
    }

    private fun createCacheDataSource(): CacheDataSource.Factory =
        CacheDataSource
            .Factory()
            .setCache(downloadCache)
            .setUpstreamDataSourceFactory(
                CacheDataSource
                    .Factory()
                    .setCache(playerCache)
                    .setUpstreamDataSourceFactory(

                        com.shiny.music.utils.StreamTransport.dataSourceFactory
                    )
            ).setCacheWriteDataSinkFactory(null)
            .setFlags(FLAG_IGNORE_CACHE_ON_ERROR)

    private var isSilenceSkipping = false

    private fun handleLongSilenceDetected() {
        if (!instantSilenceSkipEnabled.value || together.isFollowing) return
        if (silenceSkipJob?.isActive == true) return

        silenceSkipJob = scope.launch {

            delay(200)
            performInstantSilenceSkip()
        }
    }

    private suspend fun performInstantSilenceSkip() {
        val duration = player.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: return
        if (duration <= INSTANT_SILENCE_SKIP_STEP_MS) return

        isSilenceSkipping = true
        try {
            var hops = 0
            val silenceProcessor = playerSilenceProcessors[player] ?: return
            while (coroutineContext.isActive && instantSilenceSkipEnabled.value && silenceProcessor.isCurrentlySilent()) {
                val current = player.currentPosition
                val target = (current + INSTANT_SILENCE_SKIP_STEP_MS).coerceAtMost(duration - 500)

                if (target <= current) break

                silenceProcessor.resetTracking()
                player.seekTo(target)
                hops++

                if (hops >= 80 || target >= duration - 500) break

                delay(INSTANT_SILENCE_SKIP_SETTLE_MS)
            }
            if (hops > 0) {
                Timber.tag(TAG).d("Silence skip: jumped $hops times")
            }
        } finally {
            isSilenceSkipping = false
        }
    }

    private fun currentPresenceSong(): Song? {
        val mediaId = player.currentMediaItem?.mediaId ?: return null
        val cached = currentSong.value?.takeIf { it.id == mediaId }
        val metadata = player.currentMetadata?.takeIf { it.id == mediaId } ?: return cached
        val entity = metadata.toSongEntity().copy(
            isLocal = cached?.song?.isLocal == true || mediaId.isLocalMediaId(),
            thumbnailUrl = metadata.thumbnailUrl?.takeIf { it.isNotBlank() } ?: cached?.song?.thumbnailUrl,
            albumName = metadata.album?.title ?: cached?.song?.albumName,
        )
        val artists = metadata.artists.map { ArtistEntity(it.id.orEmpty(), it.name) }
        return Song(entity, artists.ifEmpty { cached?.artists.orEmpty() }, cached?.album)
    }

    private fun socialPlaybackSnapshot(): com.shiny.music.social.PlaybackSnapshot? {
        val metadata = player.currentMetadata ?: return null
        return com.shiny.music.social.PlaybackSnapshot(
            trackId = metadata.id,
            title = metadata.title,
            artist = metadata.artists.joinToString { it.name }.ifBlank { null },
            album = metadata.album?.title,
            thumbnail = metadata.thumbnailUrl,
            durationMs = player.duration.takeIf { it != C.TIME_UNSET && it > 0L }
                ?: metadata.duration.takeIf { it > 0 }?.times(1000L),
            positionMs = player.currentPosition,
            isPlaying = player.isPlaying,
            roomCode = together.state.value.room?.code,
        )
    }

    private fun scheduleDiscordPresenceSync(delayMs: Long = 750L) {
        discordUpdateJob?.cancel()
        DiscordPresenceManager.cancelPending()
        discordUpdateJob = scope.launch {
            delay(delayMs)
            syncDiscordPresence()
        }
    }

    private suspend fun syncDiscordPresence() {
        val state = player.playbackState
        val hasTrack = player.currentMediaItem != null && state != Player.STATE_IDLE && state != Player.STATE_ENDED
        val paused = !player.playWhenReady
        val enabled = cachedDiscordEnabled
        val connected = cachedDiscordConnected
        val showWhenPaused = cachedDiscordShowWhenPaused

        if (!enabled || !connected || !hasTrack || (paused && !showWhenPaused)) {
            DiscordPresenceManager.stop()
            return
        }
        if (!DiscordPresenceManager.restart()) {
            DiscordPresenceManager.start(
                context = this,
                songProvider = { currentPresenceSong() },
                thumbnailProvider = { currentSong.value?.takeIf { it.id == player.currentMediaItem?.mediaId }?.song?.thumbnailUrl },
                positionProvider = { player.currentPosition },
                isPausedProvider = { !player.playWhenReady },
            )
        }
    }

    private fun createDataSourceFactory(): DataSource.Factory {
        return ResolvingDataSource.Factory(
            com.shiny.music.downloads.OfflineFileDataSource.Factory(
                this,
                downloadFolderStore,
                DefaultDataSource.Factory(this, createCacheDataSource()),
            )
        ) { dataSpec ->
            val mediaId = dataSpec.key ?: error("No media id")
            if (mediaId.isLocalMediaId()) {
                val localUri = android.net.Uri.parse(mediaId)
                try {
                    contentResolver.openFileDescriptor(localUri, "r")?.close()
                } catch (e: java.io.FileNotFoundException) {
                    throw androidx.media3.common.PlaybackException("Local file deleted", e, androidx.media3.common.PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND)
                }

                return@Factory dataSpec
            }

            val offline = !connectivityObserver.isCurrentlyConnected()
            var shouldBypassCache = !offline && bypassCacheForQualityChange.contains(mediaId)
            var verifyCachedFormat = false

            val dbFormat = runBlocking(Dispatchers.IO) { database.format(mediaId).firstOrNull() }

            val cachedLength = androidx.media3.datasource.cache.ContentMetadata.getContentLength(downloadCache.getContentMetadata(mediaId))
                .takeIf { it != androidx.media3.common.C.LENGTH_UNSET.toLong() } ?: dbFormat?.contentLength ?: -1L
            val isFullyDownloaded = cachedLength > 0 && downloadCache.isCached(mediaId, 0, cachedLength)

            val activeQualityInCache = songUrlCache.keys.find { it.startsWith("${mediaId}_") }?.substringAfter("_")?.let {
                runCatching { com.shiny.music.constants.AudioQuality.valueOf(it) }.getOrNull()
            }
            val lockedQuality = activeQualityInCache ?: audioQuality

            if (!shouldBypassCache) {

                if (downloadFolderStore.readableDocument(mediaId) != null) {
                    scope.launch(Dispatchers.IO) { recoverSong(mediaId, isOfflinePlayback = true) }
                    return@Factory dataSpec.withUri(com.shiny.music.downloads.DownloadFolderStore.playbackUri(mediaId))
                }

                if (isFullyDownloaded) {
                    scope.launch(Dispatchers.IO) { recoverSong(mediaId, isOfflinePlayback = true) }
                    return@Factory dataSpec
                }

                // Fully cached streams can be played even after the signed URL expires.
                if (offline) {
                    val length = com.shiny.music.ui.liquid.completeLength(
                        androidx.media3.datasource.cache.ContentMetadata.getContentLength(playerCache.getContentMetadata(mediaId)),
                        dbFormat?.contentLength)
                    if (length != null && playerCache.isCached(mediaId, 0, length)) {
                        scope.launch(Dispatchers.IO) { recoverSong(mediaId, isOfflinePlayback = true) }
                        return@Factory dataSpec
                    }
                    throw java.net.UnknownHostException("Track is unavailable offline")
                }
                val cachedUrl = usableCachedUrl("${mediaId}_${lockedQuality.name}", dbFormat?.contentLength)

                if (downloadCache.isCached(
                        mediaId,
                        dataSpec.position,
                        if (dataSpec.length >= 0) dataSpec.length else 1
                    )
                ) {
                    cachedUrl?.let {
                        scope.launch(Dispatchers.IO) { recoverSong(mediaId, isOfflinePlayback = true) }
                        return@Factory dataSpec.withUri(it.toUri())
                    }

                }

                if (playerCache.isCached(mediaId, dataSpec.position, CHUNK_LENGTH)) {
                    cachedUrl?.let {
                        scope.launch(Dispatchers.IO) { recoverSong(mediaId, isOfflinePlayback = true) }
                        return@Factory dataSpec.withUri(it.toUri())
                    }

                    verifyCachedFormat = true
                }

                cachedUrl?.let {
                        scope.launch(Dispatchers.IO) { recoverSong(mediaId, isOfflinePlayback = true) }
                        return@Factory dataSpec.withUri(it.toUri())
                }
            } else {
                Timber.tag("MusicService").i("BYPASSING CACHE for $mediaId due to quality change")
            }

            Timber.tag("MusicService").i("FETCHING STREAM: $mediaId | quality=$lockedQuality")
            val playbackData = com.shiny.music.utils.PlaybackTrace.section(com.shiny.music.utils.PlaybackTrace.RESOLVE) {
                runBlocking(Dispatchers.IO) {
                    resolveStream(mediaId, lockedQuality, source = "play")
                }
            }.getOrElse { throwable ->
                when (throwable) {
                    is PlaybackException -> throw throwable

                    is com.shiny.music.utils.StreamResolveException -> throw throwable

                    is java.net.ConnectException, is java.net.UnknownHostException -> {
                        throw PlaybackException(
                            getString(R.string.error_no_internet),
                            throwable,
                            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED
                        )
                    }

                    is java.net.SocketTimeoutException -> {
                        throw PlaybackException(
                            getString(R.string.error_timeout),
                            throwable,
                            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT
                        )
                    }

                    else -> throw PlaybackException(
                        getString(R.string.error_unknown),
                        throwable,
                        PlaybackException.ERROR_CODE_REMOTE_ERROR
                    )
                }
            }

            val nonNullPlayback = requireNotNull(playbackData) {
                getString(R.string.error_unknown)
            }
            run {
                val format = nonNullPlayback.format
                if (verifyCachedFormat) {

                    val cachedLength = androidx.media3.datasource.cache.ContentMetadata.getContentLength(playerCache.getContentMetadata(mediaId))
                    if (cachedLength > 0 && cachedLength == format.contentLength) {
                        Timber.tag(TAG).d("Cached audio kept for $mediaId: length $cachedLength matches the resolved format")
                    } else {
                        Timber.tag(TAG).w("Ghost cache entry for $mediaId: cached length $cachedLength, resolved ${format.contentLength}, re-fetching")
                        playerCache.removeResource(mediaId)
                    }
                }

                var targetCacheKey = mediaId

                if (dbFormat != null && shouldBypassCache) {
                    Timber.tag(TAG).i("Bypassed cache. Using custom cache key to prevent intercept.")
                    targetCacheKey = "${mediaId}_diff"
                }

                val loudnessDb = nonNullPlayback.audioConfig?.loudnessDb
                val perceptualLoudnessDb = nonNullPlayback.audioConfig?.perceptualLoudnessDb

                Timber.tag(TAG).d("Storing format for $mediaId with loudnessDb: $loudnessDb, perceptualLoudnessDb: $perceptualLoudnessDb")
                if (loudnessDb == null && perceptualLoudnessDb == null) {
                    Timber.tag(TAG).w("No loudness data available from YouTube for video: $mediaId")
                }

                if (!isFullyDownloaded || targetCacheKey == mediaId) {
                    database.query {
                        upsert(
                            FormatEntity(
                                id = mediaId,
                                itag = format.itag,
                                mimeType = format.mimeType.split(";")[0],
                                codecs = format.mimeType.substringAfter("codecs=", "\"\"").substringBefore(";").removeSurrounding("\"").takeIf { it.isNotEmpty() } ?: "unknown",
                                bitrate = format.bitrate,
                                sampleRate = format.audioSampleRate,
                                contentLength = format.contentLength ?: 0L,
                                loudnessDb = loudnessDb,
                                perceptualLoudnessDb = perceptualLoudnessDb,
                                playbackUrl = nonNullPlayback.playbackTracking?.videostatsPlaybackUrl?.baseUrl
                            )
                        )
                    }
                }
                scope.launch(Dispatchers.IO) { recoverSong(mediaId, nonNullPlayback) }

                if (bypassCacheForQualityChange.remove(mediaId)) {
                    Timber.tag("MusicService").d("Cleared bypass cache flag for $mediaId after fresh fetch")
                }

                val streamUrl = nonNullPlayback.streamUrl

                return@Factory dataSpec.buildUpon().setKey(targetCacheKey).setUri(streamUrl.toUri()).build()
            }
        }
    }

    private fun createMediaSourceFactory(selected: (String, FlacInfo?, Boolean) -> Unit): LosslessMediaFactory {
        val standard = createDataSourceFactory()
        val observed = DataSource.Factory {
            ObservedSource(standard.createDataSource()) { id, bytes ->
                openedAudio.put(id, OpenedAudio(bytes, !id.isLocalMediaId() && isDownloaded(id)))
            }
        }
        return LosslessMediaFactory(
            this,
            observed,
            lossless,
            ::isDownloaded,
            selected,
            saavnFallback = jioSaavn::ready,
            saavnPending = jioSaavn::pending,
            saavnOpening = saavnCatalogue::opening,
            saavnCanStream = jioSaavn::canStream,
            sharedRecording = { together.state.value.active },
        )
    }

    private fun createRenderersFactory(
        eqProcessor: CustomEqualizerAudioProcessor,
        silenceProcessor: SilenceDetectorAudioProcessor,
        route: AudioRoute,
    ) =
        object : DefaultRenderersFactory(this) {
            private fun sink() = DefaultAudioSink.Builder(this@MusicService).setAudioTrackBufferSizeProvider(
                DefaultAudioTrackBufferSizeProvider.Builder()
                    .setMinPcmBufferDurationUs(750_000)
                    .setMaxPcmBufferDurationUs(1_000_000)
                    .build()
            ).setAudioTrackProvider { config, attributes, session ->
                val source = if (!cachedBitPerfectUsb || config.offload || config.tunneling) null else runCatching {
                    android.media.AudioFormat.Builder().setEncoding(config.encoding)
                        .setSampleRate(config.sampleRate).setChannelMask(config.channelConfig).build()
                }.getOrNull()
                val integer = source?.let(usbBitPerfect::target)?.takeIf { it.encoding != config.encoding }?.let { target ->
                    runCatching {
                        IntegerPcmTrack(attributes.audioAttributesV21.audioAttributes, config, target, session)
                    }.getOrNull()?.let { track ->
                        track.takeIf { it.state == android.media.AudioTrack.STATE_INITIALIZED } ?: run { track.release(); null }
                    }
                }
                if (cachedBitPerfectUsb && ::player.isInitialized && audioRoutes[player] === route) {
                    usbBitPerfect.apply(true, integer?.format ?: source)
                    scope.launch { if (isAudioEffectSessionOpened) setupLoudnessEnhancer() }
                }
                (integer ?: DefaultAudioSink.AudioTrackProvider.DEFAULT.getAudioTrack(config, attributes, session)).also(route::attach)
            }

            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): HighResAudioSink {
                val standard = sink()
                    .setEnableFloatOutput(false)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessorChain(
                        FxAudioProcessorChain(
                            arrayOf(
                                eqProcessor,
                                silenceProcessor,
                            ),
                            SilenceSkippingAudioProcessor(2_000_000, 20_000, 256),
                            SonicAudioProcessor(),
                            com.shiny.music.eq.fx.SoundFxAudioProcessor(),
                        ),
                    ).build()
                val precise = sink().setEnableFloatOutput(true).setEnableAudioTrackPlaybackParams(true).build()
                val effects = FloatEffects(
                    listOf(eqProcessor, silenceProcessor),
                    listOf(com.shiny.music.eq.fx.SoundFxAudioProcessor()),
                )
                return HighResAudioSink(standard, precise, effects, ::changesSpeed).also(route::attach)
            }

            override fun buildAudioRenderers(
                context: Context,
                extensionRendererMode: Int,
                mediaCodecSelector: androidx.media3.exoplayer.mediacodec.MediaCodecSelector,
                enableDecoderFallback: Boolean,
                audioSink: androidx.media3.exoplayer.audio.AudioSink,
                eventHandler: android.os.Handler,
                eventListener: androidx.media3.exoplayer.audio.AudioRendererEventListener,
                out: java.util.ArrayList<androidx.media3.exoplayer.Renderer>,
            ) {
                val alac = AlacRenderer(eventHandler, eventListener, audioSink as HighResAudioSink)
                out += HighResAudioRenderer(context, codecAdapterFactory, mediaCodecSelector, enableDecoderFallback,
                    eventHandler, eventListener, audioSink)
                out += alac
            }
        }

    private fun fxNeedsProcessing(fx: com.shiny.music.eq.fx.SoundFxSettings): Boolean =
        fx.needsDsp || fx.speed != 1f || fx.playerPitch != 1f

    private fun fxPlaybackParameters(): PlaybackParameters? {
        if (together.state.value.active) return null
        if (!com.shiny.music.eq.fx.SoundFxEngine.enabled.value) return PlaybackParameters.DEFAULT
        if (com.shiny.music.eq.fx.SoundFxEngine.original.value) return PlaybackParameters.DEFAULT
        val fx = com.shiny.music.eq.fx.SoundFxEngine.settings.value
        return PlaybackParameters(
            fx.speed.coerceIn(com.shiny.music.eq.fx.SoundFxSettings.MIN_SPEED, com.shiny.music.eq.fx.SoundFxSettings.MAX_SPEED),
            fx.playerPitch.coerceIn(0.25f, 4f),
        )
    }

    private suspend fun glideToFxParameters(target: ExoPlayer) {
        val wanted = fxPlaybackParameters() ?: return
        val from = try { target.playbackParameters } catch (e: Exception) { return }
        if (from == wanted) return
        val delta = maxOf(kotlin.math.abs(wanted.speed - from.speed), kotlin.math.abs(wanted.pitch - from.pitch))
        val steps = if (target.isPlaying) (delta / 0.05f).toInt().coerceIn(1, 6) else 1
        for (step in 1..steps) {
            val t = step.toFloat() / steps
            target.playbackParameters = PlaybackParameters(
                from.speed + (wanted.speed - from.speed) * t,
                from.pitch + (wanted.pitch - from.pitch) * t,
            )
            if (step < steps) delay(70)
        }
    }

    private fun noteListenTransition(mediaItem: MediaItem?, reason: Int) {
        val movedBack = lastListenIndex != C.INDEX_UNSET && player.nextMediaItemIndex == lastListenIndex
        listenTracker.end(
            when (reason) {
                Player.MEDIA_ITEM_TRANSITION_REASON_AUTO -> EndReason.Finished
                Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT -> EndReason.Repeated
                Player.MEDIA_ITEM_TRANSITION_REASON_SEEK -> if (movedBack) EndReason.SkippedBack else EndReason.SkippedNext
                else -> EndReason.Replaced
            },
        )
        beginListen(mediaItem)
    }

    private fun beginListen(item: MediaItem?) {
        val id = item?.mediaId ?: return
        val head = queueHeadPending
        queueHeadPending = false
        lastListenIndex = player.currentMediaItemIndex
        val picked = upNextOrigins[id]?.takeUnless { head }
        val origin = queueOrigin
        val surface = when {
            picked != null -> picked.surface
            origin != null -> origin.surface
            head && currentQueue is YouTubeQueue -> RecSurface.Direct
            (currentQueue as? YouTubeQueue)?.isRadio == true -> RecSurface.Radio
            else -> RecSurface.Collection
        }
        listenTracker.start(
            ListenSessionTracker.Track(
                songId = id,
                durationMs = item.metadata?.duration?.takeIf { it > 0 }?.times(1000L) ?: -1L,
                surface = surface,
                pickSource = picked?.source ?: origin?.sources?.get(id),
                selection = when {
                    head -> Selection.Manual
                    picked != null -> Selection.Autoplay
                    else -> Selection.QueueAdvance
                },
                queuePosition = player.currentMediaItemIndex,
            ),
            playing = player.isPlaying,
        )
    }

    private fun upNextSurface() = if (autoplayRadio) RecSurface.Autoplay else RecSurface.Radio

    private suspend fun personalise(
        items: List<MediaItem>,
        surface: RecSurface,
        seed: com.shiny.music.models.MediaMetadata? = player.currentMetadata,
        queue: Queue? = null,
        kept: Int = player.mediaItemCount,
    ): List<MediaItem> {
        if (items.isEmpty()) return emptyList()
        val queued = (0 until kept).mapNotNull { player.getMediaItemAt(it).metadata }
        val picks = intelligence.planUpNext(seed, items, queued, surface, adapt = (queue as? YouTubeQueue)?.isListedMix != true)
        picks.forEach { upNextOrigins[it.item.mediaId] = UpNextOrigin(surface, it.source?.name) }
        return picks.map { it.item }
    }

    private suspend fun personaliseRadioHead(queue: Queue, status: Queue.Status): Queue.Status {
        if ((queue as? YouTubeQueue)?.isRadio != true || status.items.size < 3) return status
        val head = status.mediaItemIndex.coerceIn(0, status.items.lastIndex)
        val tail = status.items.subList(head + 1, status.items.size)
        val before = status.items.subList(0, head + 1).mapNotNull { it.metadata }
        val picks = intelligence.planUpNext(before.lastOrNull(), tail, before, RecSurface.Radio, adapt = !queue.isListedMix)
        picks.forEach { upNextOrigins[it.item.mediaId] = UpNextOrigin(RecSurface.Radio, it.source?.name) }
        return status.copy(items = status.items.subList(0, head + 1) + picks.map { it.item })
    }

    private fun registerListen(mediaId: String) {

        if (!mediaId.isLocalMediaId() && !cachedPauseListenHistory) {
            CoroutineScope(Dispatchers.IO).launch {
                val playbackUrl = database.format(mediaId).first()?.playbackUrl
                    ?: YTPlayerUtils.playerResponseForMetadata(mediaId, null)
                        .getOrNull()?.playbackTracking?.videostatsPlaybackUrl?.baseUrl
                playbackUrl?.let {
                    YouTube.registerPlayback(null, playbackUrl)
                        .onFailure {
                            reportException(it)
                        }
                }
            }
        }
    }

    private fun saveQueueToDisk() {
        val snapshot = queueSnapshot() ?: return
        saveQueueJob?.cancel()
        saveQueueJob = scope.launch(Dispatchers.IO) {

            delay(QUEUE_SAVE_DEBOUNCE_MS)
            writeQueueSnapshot(snapshot)
        }
    }

    private var savedQueueFingerprint = 0

    private fun queueFingerprint(): Int {
        var hash = 31 * player.currentMediaItemIndex + automixItems.value.size
        for (i in 0 until player.mediaItemCount) hash = 31 * hash + player.getMediaItemAt(i).mediaId.hashCode()
        return hash
    }

    private fun savedQueueIndex(): Int {
        var saved = 0
        for (i in 0 until player.currentMediaItemIndex.coerceAtMost(player.mediaItemCount)) {
            if (player.getMediaItemAt(i).metadata != null) saved++
        }
        return saved
    }

    private fun playerStateNow(savedIndex: Int) = PersistPlayerState(
        playWhenReady = player.playWhenReady,
        repeatMode = player.repeatMode,
        shuffleModeEnabled = player.shuffleModeEnabled,
        volume = restorePlayerVolume(playerVolume.value),
        currentPosition = player.currentPosition,
        currentMediaItemIndex = savedIndex,
        playbackState = player.playbackState,
    )

    private fun savePlayerStateToDisk() {
        if (player.mediaItemCount == 0) return
        val state = playerStateNow(savedQueueIndex())
        scope.launch(Dispatchers.IO) { writePlayerState(state) }
    }

    private fun writePlayerState(state: PersistPlayerState) {
        runCatching {
            val temporary = filesDir.resolve("$PERSISTENT_PLAYER_STATE_FILE.tmp")
            temporary.outputStream().use { fos ->
                ObjectOutputStream(fos).use { oos -> oos.writeObject(state) }
            }
            check(temporary.renameTo(filesDir.resolve(PERSISTENT_PLAYER_STATE_FILE))) { "player state not moved into place" }
            Timber.tag(TAG).d("Player state saved successfully")
        }.onFailure {
            Timber.tag(TAG).e(it, "Failed to save player state")
            reportException(it)
        }
    }

    private fun queueSnapshot(): QueueSnapshot? {
        savedQueueFingerprint = queueFingerprint()
        if (player.mediaItemCount == 0) {
            Timber.tag(TAG).d("Clearing persisted queue - no media items")
            saveQueueJob?.cancel()
            clearPersistedQueueFiles()
            return null
        }

        return try {
            val current = player.currentMediaItemIndex
            val items = ArrayList<com.shiny.music.models.MediaMetadata>(player.mediaItemCount)
            var savedIndex = 0
            for (i in 0 until player.mediaItemCount) {
                val metadata = player.getMediaItemAt(i).metadata ?: continue
                if (i < current) savedIndex++
                items += metadata
            }
            QueueSnapshot(
                queue = currentQueue.toPersistQueue(
                    title = queueTitle,
                    items = items,
                    mediaItemIndex = savedIndex.coerceAtMost((items.size - 1).coerceAtLeast(0)),
                    position = player.currentPosition,
                ).let { queue ->

                    if (queueIsPreShuffled && queue.queueType is QueueType.LIST) {
                        queue.copy(queueData = QueueData.PreShuffled)
                    } else {
                        queue
                    }
                },
                automix = PersistQueue(
                    title = "automix",
                    items = automixItems.value.mapNotNull { it.metadata },
                    mediaItemIndex = 0,
                    position = 0,
                ),
                playerState = playerStateNow(savedIndex),
            )
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Error snapshotting queue for save")
            reportException(e)
            null
        }
    }

    private data class QueueSnapshot(
        val queue: PersistQueue,
        val automix: PersistQueue,
        val playerState: PersistPlayerState,
    )

    private fun writeQueueSnapshot(snapshot: QueueSnapshot) {
        try {
            val persistQueue = snapshot.queue
            val persistAutomix = snapshot.automix
            val persistPlayerState = snapshot.playerState

            runCatching {
                filesDir.resolve(PERSISTENT_QUEUE_FILE).outputStream().use { fos ->
                    ObjectOutputStream(fos).use { oos ->
                        oos.writeObject(persistQueue)
                    }
                }
                Timber.tag(TAG).d("Queue saved successfully")
            }.onFailure {
                Timber.tag(TAG).e(it, "Failed to save queue")
                reportException(it)
            }

            runCatching {
            filesDir.resolve(PERSISTENT_AUTOMIX_FILE).outputStream().use { fos ->
                ObjectOutputStream(fos).use { oos ->
                        oos.writeObject(persistAutomix)
                    }
                }
                Timber.tag(TAG).d("Automix saved successfully")
            }.onFailure {
                Timber.tag(TAG).e(it, "Failed to save automix")
                reportException(it)
            }

            writePlayerState(persistPlayerState)
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Error during queue save operation")
            reportException(e)
        }
    }

    override fun onDestroy() {
        isRunning = false
        foregroundSettleJob?.cancel()
        handoff?.cancel()
        if (PlaybackPrewarm.target === prewarmTarget) PlaybackPrewarm.target = null
        likelyJob?.cancel()
        releasePrebuffered()

        try {
            unregisterReceiver(screenStateReceiver)
        } catch (e: Exception) {

        }
        audioManager.unregisterAudioDeviceCallback(audioDeviceCallback)
        usbBitPerfect.clear()
        preview.release()
        sessions.release()
        if (cachedPersistentQueue) {

            saveQueueJob?.cancel()
            queueSnapshot()?.let { writeQueueSnapshot(it) }
        }
        DiscordPresenceManager.stop()
        socialPresencePublisher.detach()
        connectivityObserver.unregister()
        releaseWifiLock()
        abandonAudioFocus()
        releaseLoudnessEnhancer()
        try {
            fadingLoudnessEnhancer?.release()
        } catch (e: Exception) {
            Timber.tag(TAG).d(e, "Failed releasing fading enhancer on destroy")
        } finally {
            fadingLoudnessEnhancer = null
        }
        mediaSession.release()
        listenTracker.end(EndReason.Stopped)
        player.removeListener(this)
        player.removeListener(sleepTimer)
        listenBrainz.release()
        audioscrobbler.release()
        playerSilenceProcessors.remove(player)
        playerEqProcessors.remove(player)?.let { equalizerService.removeAudioProcessor(it) }
        listenRecorders.values.forEach { it.release() }
        listenRecorders.clear()

        player.release()
        discordUpdateJob?.cancel()
        resolveScope.cancel()
        releaseSelfController()
        super.onDestroy()

        getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID)
    }

    override fun onBind(intent: Intent?) = super.onBind(intent) ?: binder

    private var selfController: ListenableFuture<MediaController>? = null

    private fun holdSelfController() {
        if (selfController != null) return
        val sessionToken = SessionToken(this, ComponentName(this, MusicService::class.java))
        selfController = MediaController.Builder(this, sessionToken).buildAsync()
    }

    private fun releaseSelfController() {
        selfController?.let { MediaController.releaseFuture(it) }
        selfController = null
    }

    private var headless = false

    private var shuttingDown = false

    private var headlessPauseJob: Job? = null

    fun onUiAttached() {
        headless = false
        shuttingDown = false
        headlessPauseJob?.cancel()
        setForegroundServiceTimeoutMs(DEFAULT_FOREGROUND_SERVICE_TIMEOUT_MS)
        holdSelfController()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (rootIntent?.component?.className == com.shiny.music.ui.liquid.lockscreen.LockScreenActivity::class.java.name) return

        if (!::player.isInitialized) {
            stopSelfSafely()
            return
        }
        val playing = player.isPlaying ||
            (player.playWhenReady && player.playbackState == Player.STATE_BUFFERING)
        if (playing && !cachedStopOnTaskClear) {

            headless = true
            setForegroundServiceTimeoutMs(0)
            Timber.tag(TAG).d("App task removed while playing; playback continues")
            return
        }
        Timber.tag(TAG).d("App task removed (playing=$playing); stopping service")
        shutDownWithoutUi()
    }

    private fun shutDownWithoutUi() {
        if (shuttingDown) return
        shuttingDown = true

        if (isSessionAdded(mediaSession)) removeSession(mediaSession)

        player.pause()
        player.stop()

        restoredQueueAwaitingPrepare = true

        val notifications = getSystemService(NotificationManager::class.java)
        notifications?.cancel(NOTIFICATION_ID)

        Handler(Looper.getMainLooper()).post { notifications?.cancel(NOTIFICATION_ID) }

        releaseSelfController()
        stopSelfSafely()
    }

    private fun watchHeadlessPause() {
        headlessPauseJob?.cancel()
        if (!headless || shuttingDown || player.playWhenReady) return
        headlessPauseJob = scope.launch {
            delay(DEFAULT_FOREGROUND_SERVICE_TIMEOUT_MS)
            val resumesByItself = wasPlayingBeforeAudioFocusLoss ||
                callHoldJob?.isActive == true ||
                together.state.value.active
            if (headless && !shuttingDown && !player.playWhenReady && !resumesByItself) {
                Timber.tag(TAG).d("Left paused with no app task; stopping service")
                shutDownWithoutUi()
            }
        }
    }

    private fun shutDownIfStoppedWithoutUi() {
        if (!headless || shuttingDown) return
        scope.launch {
            delay(HEADLESS_STOP_GRACE_MS)
            if (headless && !shuttingDown &&
                player.playbackState == Player.STATE_IDLE &&
                player.playerError == null &&
                !player.playWhenReady
            ) {
                Timber.tag(TAG).d("Stopped with no app task; stopping service")
                shutDownWithoutUi()
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = mediaSession

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == Intent.ACTION_MEDIA_BUTTON) answerForegroundStart()
        when (intent?.action) {
            MusicWidgetReceiver.ACTION_PLAY_PAUSE -> {
                if (player.isPlaying) player.pause() else resumePlayback()
                updateWidgetUI(player.isPlaying)
            }
            MusicWidgetReceiver.ACTION_LIKE -> {
                toggleLike()
            }
            MusicWidgetReceiver.ACTION_NEXT -> {
                player.seekToNext()
                updateWidgetUI(player.isPlaying)
            }
            MusicWidgetReceiver.ACTION_PREVIOUS -> {
                player.seekToPrevious()
                updateWidgetUI(player.isPlaying)
            }
            MusicWidgetReceiver.ACTION_UPDATE_WIDGET -> {
                updateWidgetUI(player.isPlaying)
            }
            "com.shiny.music.ACTION_CLEAR_SONG_CACHE" -> {
                val songId = intent.getStringExtra("songId")
                if (songId != null) {
                    songUrlCache.keys.filter { it.startsWith("${songId}_") }.forEach {
                        forgetStreamUrl(it)
                    }
                }
            }
        }

        return super.onStartCommand(intent, flags, startId)
    }

    private fun updateWidgetUI(isPlaying: Boolean, progressOnly: Boolean = false) {
        scope.launch {
            try {
                val songData = currentSong.value
                val song = songData?.song
                val songTitle = song?.title ?: getString(R.string.no_song_playing)
                val artistName = songData?.artists?.joinToString(", ") { it.name } ?: getString(R.string.tap_to_open)
                val isLiked = songData?.song?.liked == true

                widgetManager.updateWidgets(
                    title = songTitle,
                    artist = artistName,
                    artworkUri = song?.thumbnailUrl,
                    isPlaying = isPlaying,
                    isLiked = isLiked,
                    duration = if (player.duration != C.TIME_UNSET) player.duration else 0,
                    currentPosition = player.currentPosition,
                    progressOnly = progressOnly,
                    songId = song?.id,
                )
            } catch (e: Exception) {

            }
        }
    }

    private var widgetUpdateJob: Job? = null

    private fun startWidgetUpdates() {
        widgetUpdateJob?.cancel()
        val power = getSystemService(Context.POWER_SERVICE) as PowerManager
        widgetUpdateJob = scope.launch {
            while (isActive) {
                delay(if (power.isInteractive) 1_000 else 4_000)
                if (player.isPlaying && power.isInteractive) updateWidgetUI(true, progressOnly = true)
            }
        }
    }

    private fun stopWidgetUpdates() {
        widgetUpdateJob?.cancel()
        widgetUpdateJob = null
    }

    private fun shareSong() {
        val songData = currentSong.value
        val songId = songData?.song?.id ?: return

        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "${com.shiny.music.social.ShinyLinks.WEB_BASE}/watch?v=$songId")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startActivity(Intent.createChooser(shareIntent, null).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }

    override fun onPositionDiscontinuity(
        oldPosition: Player.PositionInfo,
        newPosition: Player.PositionInfo,
        reason: Int
    ) {
        if (reason == Player.DISCONTINUITY_REASON_SEEK) {
            handoff?.cancel()
            scheduleCrossfade()

            socialPresencePublisher.notifyChanged()
        }
    }

    internal suspend fun audioHighlight(id: String, duration: Long): Long? = withContext(Dispatchers.IO) {
        if (duration !in 45000L..1200000L || dataStore.data.first()[com.shiny.music.constants.AudioAnalysisEnabledKey] == false) return@withContext null
        val prefs = getSharedPreferences("audio_highlights", MODE_PRIVATE)
        val key = "$id:${duration / 1000}"
        prefs.getLong(key, -1).takeIf { it in 1 until duration }?.let { return@withContext it }
        val deps = dagger.hilt.android.EntryPointAccessors.fromApplication(applicationContext, com.shiny.music.intelligence.AudioAnalysisEntryPoint::class.java)
        val uri = id.toUri()
        val local = uri.scheme == "content" || uri.scheme == "file"
        val stored = if (local) null else com.shiny.music.intelligence.AudioAnalysisWorker.storedCopy(applicationContext, deps, id)
            ?: database.format(id).first()?.contentLength?.takeIf { it > 0 }?.let { size ->
                listOf(downloadCache, playerCache).firstOrNull { it.isCached(id, 0, size) }?.let { cache ->
                    com.shiny.music.intelligence.DataSourceAudio(CacheDataSource(cache, null), "shiny-analysis://$id".toUri(), id, size)
                }
            }
        fun online() = !cachedDataSaver && ::connectivityManager.isInitialized && !connectivityManager.isActiveNetworkMetered
        val source = if (local || stored != null) stored else {
            if (!online() || !::audioQuality.isInitialized) return@withContext null
            val entry = songUrlCache["${id}_${audioQuality.name}"] ?: return@withContext null
            if (entry.second <= System.currentTimeMillis()) return@withContext null
            val url = entry.first.toUri()
            val size = url.getQueryParameter("clen")?.toLongOrNull() ?: database.format(id).first()?.contentLength ?: return@withContext null
            if (size !in 1L..16000000L) return@withContext null
            val data = CacheDataSource.Factory().setCache(playerCache).setCacheWriteDataSinkFactory(null)
                .setUpstreamDataSourceFactory(com.shiny.music.utils.StreamTransport.dataSourceFactory).createDataSource()
            com.shiny.music.intelligence.DataSourceAudio(data, url, id, size, 512L * 1024)
        }
        val job = coroutineContext[kotlinx.coroutines.Job]
        var checkAt = 0L
        val samples = source.use {
            com.shiny.music.intelligence.AudioDecoder.fullTrack((duration / 1000).toInt(), {
                val now = android.os.SystemClock.elapsedRealtime()
                val allowed = local || stored != null || now < checkAt || online().also { checkAt = now + 1000 }
                allowed && job?.isActive == true
            }) { extractor ->
                if (source == null) extractor.setDataSource(this@MusicService, uri, null) else extractor.setDataSource(source)
            }
        } ?: return@withContext null
        Timber.d("Best part decoded %d ms of %d ms", samples.size / 4, duration)
        if (samples.size / 4 < duration - 3000) return@withContext null
        val target = com.shiny.music.intelligence.AudioHighlight.detect(samples) ?: return@withContext null
        prefs.edit().putLong(key, target).apply()
        target
    }

    internal fun snippetSources(): androidx.media3.exoplayer.source.MediaSource.Factory =
        androidx.media3.exoplayer.source.DefaultMediaSourceFactory(createDataSourceFactory())

    internal suspend fun isStoredHere(id: String): Boolean = withContext(Dispatchers.IO) {
        if (id.isLocalMediaId()) {
            return@withContext runCatching { contentResolver.openFileDescriptor(id.toUri(), "r")?.use { it.statSize != 0L } == true }.getOrDefault(false)
        }
        if (isDownloaded(id)) return@withContext true
        val known = androidx.media3.datasource.cache.ContentMetadata.getContentLength(playerCache.getContentMetadata(id))
        val length = if (known > 0) known else database.format(id).first()?.contentLength ?: 0L
        length > 0 && playerCache.isCached(id, 0, length)
    }

    internal suspend fun previewHighlight(song: com.shiny.music.models.MediaMetadata): Long? = withContext(Dispatchers.IO) {
        val duration = song.duration * 1000L
        if (duration <= 0L) return@withContext null
        getSharedPreferences("audio_highlights", MODE_PRIVATE).getLong("${song.id}:${duration / 1000}", -1).takeIf { it in 1 until duration }
            ?: database.lyrics(song.id).first()?.lyrics?.let { raw ->
                runCatching {
                    com.shiny.music.ui.liquid.player.highlightTime(
                        com.shiny.music.lyrics.LyricsUtils.parseLyrics(raw).take(600).map { it.time to it.text }, duration,
                    )
                }.getOrNull()
            }
    }

    internal suspend fun snippetStart(song: com.shiny.music.db.entities.Song): Long? = withContext(Dispatchers.IO) {
        val id = song.id
        val length = song.format?.contentLength ?: 0L
        val here = id.isLocalMediaId() || isDownloaded(id) ||
            (length > 0 && playerCache.isCached(id, 0, length)) || downloadFolderStore.readableDocument(id) != null
        if (!here && cachedDataSaver) return@withContext null
        val duration = song.song.duration * 1000L
        if (duration < 45_000L) return@withContext 0L
        getSharedPreferences("audio_highlights", MODE_PRIVATE).getLong("$id:${duration / 1000}", -1)
            .takeIf { it in 1 until duration }?.let { return@withContext it }
        val sung = database.lyrics(id).first()?.lyrics?.let { raw ->
            runCatching {
                com.shiny.music.ui.liquid.player.highlightTime(
                    com.shiny.music.lyrics.LyricsUtils.parseLyrics(raw).take(600).map { it.time to it.text }, duration,
                )
            }.getOrNull()
        }
        sung ?: (duration * 3 / 10).coerceAtMost(90_000L)
    }

    internal suspend fun glideToHighlight(id: String, seek: () -> Unit) {
        val current = player
        if (current.currentMediaItem?.mediaId != id || !current.isCurrentMediaItemSeekable ||
            isCrossfading.value || handoff?.isActive == true) return
        val index = current.currentMediaItemIndex
        val start = current.currentPosition
        val playing = current.isPlaying
        fun valid() = player === current && current.currentMediaItemIndex == index &&
            current.currentMediaItem?.mediaId == id && !isCrossfading.value && handoff?.isActive != true
        try {
            for (step in 1..10) {
                if (!valid() || kotlin.math.abs(current.currentPosition - start) > 1200) return
                if (playing) current.volume = blendTargetVolume() * (1f - step / 10f)
                delay(17)
            }
            if (!valid() || kotlin.math.abs(current.currentPosition - start) > 1200) return
            seek()
            if (!playing) return
            delay(35)
            kotlinx.coroutines.withTimeoutOrNull(1500L) {
                while (valid() && current.playWhenReady && !current.isPlaying) delay(16)
            }
            for (step in 1..15) {
                if (!valid()) return
                current.volume = blendTargetVolume() * (step / 15f)
                delay(16)
            }
        } finally {
            if (playing && player === current && !isCrossfading.value) current.volume = blendTargetVolume()
        }
    }

    internal fun musicVolume(): Float = if (isMuted.value) 0f else blendVolume()

    private fun blendTargetVolume(): Float = if (musicHushed) 0f else musicVolume()

    private fun blendVolume(): Float = when {
        lastAudioFocusState == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> playerVolume.value * 0.2f
        else -> playerVolume.value
    }

    private fun effectiveOverlapMs(trackDurationMs: Long): Long? {
        if (trackDurationMs == C.TIME_UNSET || trackDurationMs <= 0) return null
        val overlap = minOf(crossfadeDuration.toLong(), trackDurationMs / 3)
        return overlap.takeIf { it >= MIN_BLEND_MS }
    }

    private suspend fun awaitIncomingReady(outgoingMediaId: String?): Boolean {
        if (prebuffered == null) prebufferSecondaryPlayer()
        var waitedMs = 0L
        while (true) {
            val pb = prebuffered ?: return false
            if (player.currentMediaItem?.mediaId != outgoingMediaId) return false
            if (pb.player.playerError != null) {
                Timber.tag(CROSSFADE_TAG).w("Incoming track failed to prepare; normal transition")
                releasePrebuffered()
                return false
            }
            if (pb.player.playbackState == Player.STATE_READY) {
                if (waitedMs > 0) Timber.tag(CROSSFADE_TAG).d("Incoming track ready after %d ms", waitedMs)
                return true
            }
            val remaining = player.duration - player.currentPosition
            if (remaining < MIN_BLEND_MS) {
                Timber.tag(CROSSFADE_TAG).w("Incoming track not ready with %d ms left; normal transition", remaining)
                releasePrebuffered()
                return false
            }
            delay(READY_POLL_MS)
            waitedMs += READY_POLL_MS
        }
    }

    private fun scheduleCrossfade() {
        crossfadeTriggerJob?.cancel()
        crossfadeTriggerJob = null
        releasePrebuffered()
        if (!crossfadeEnabled || together.isFollowing) return
        val overlap = effectiveOverlapMs(player.duration) ?: return
        if (player.repeatMode != REPEAT_MODE_ONE) {
            if (!player.hasNextMediaItem() || (crossfadeGapless && isNextItemGapless())) return
        }

        val triggerTime = player.duration - overlap
        if (triggerTime - player.currentPosition <= 0) return

        val targetMediaId = player.currentMediaItem?.mediaId
        val outgoingDuration = player.duration

        crossfadeTriggerJob = scope.launch {
            val plan = if (crossfadeSmart) smartPlan(outgoingDuration, overlap) else null
            val blendOverlap = plan?.overlapMs ?: overlap
            blendTempoRatio = plan?.tempoRatio ?: 1f
            val planned = plan?.blendStartMs?.takeIf { it > player.currentPosition }
            val triggerAt = planned ?: (outgoingDuration - blendOverlap)
            if (triggerAt - player.currentPosition <= 0) return@launch

            var prebufferStarted = false
            while (isActive) {
                if (player.currentMediaItem?.mediaId != targetMediaId) return@launch
                val remaining = triggerAt - player.currentPosition
                if (remaining <= 0) break
                if (!prebufferStarted && remaining <= PREBUFFER_LEAD_MS) {
                    prebufferStarted = true
                    prebufferSecondaryPlayer()
                    Timber.tag(CROSSFADE_TAG).d("Preparing the next track %d ms before the blend", remaining)
                }

                delay(minOf(remaining, if (remaining <= 1_000L) 20L else 250L))
            }
            if (isActive && !(player.isPlaying && player.currentMediaItem?.mediaId == targetMediaId && !sleepTimer.pauseWhenSongEnd)) {
                Timber.tag(CROSSFADE_TAG).d(
                    "Blend point reached but not blending: playing=%s sameTrack=%s sleepAtEnd=%s",
                    player.isPlaying, player.currentMediaItem?.mediaId == targetMediaId, sleepTimer.pauseWhenSongEnd,
                )
            }
            if (isActive && player.isPlaying && player.currentMediaItem?.mediaId == targetMediaId && !sleepTimer.pauseWhenSongEnd) {
                if (!awaitIncomingReady(targetMediaId)) return@launch
                if (!isActive || !player.isPlaying || player.currentMediaItem?.mediaId != targetMediaId) return@launch

                val remaining = player.duration - player.currentPosition
                startCrossfade(overlapMs = minOf(blendOverlap, remaining).coerceAtLeast(MIN_BLEND_MS))
            }
        }
    }

    private suspend fun smartPlan(outgoingDuration: Long, overlap: Long): TransitionPlan? {
        val nextIndex = automaticTransitionIndex(player.repeatMode, player.currentMediaItemIndex, player.nextMediaItemIndex)
        if (nextIndex == C.INDEX_UNSET) return null
        val outgoingId = player.currentMediaItem?.mediaId ?: return null
        val incomingId = player.getMediaItemAt(nextIndex).mediaId
        val dao = database.intelligenceDao
        fun BeatInfoEntity.timing() = TransitionTiming(
            bpm = bpm.takeIf { it > 0f },
            confidence = confidence,
            outroMs = mixOutPointMs?.takeIf { it > 0L },
        )
        return TransitionPlanner.plan(
            outgoing = dao.beatInfo(outgoingId)?.timing(),
            incoming = dao.beatInfo(incomingId)?.timing(),
            maxOverlapMs = overlap,
            outgoingDurationMs = outgoingDuration,
        )
    }

    private fun isNextItemGapless(): Boolean {
        val current = player.currentMediaItem ?: return false
        val nextIndex = player.nextMediaItemIndex
        if (nextIndex == C.INDEX_UNSET || !sameAlbum(current, player.getMediaItemAt(nextIndex))) return false
        return !current.mediaId.isLocalMediaId() || currentFileHasAlbumTag()
    }

    private fun releasePrebuffered() {
        val pb = prebuffered ?: return
        prebuffered = null
        playerSilenceProcessors.remove(pb.player)
        playerEqProcessors.remove(pb.player)?.let { equalizerService.removeAudioProcessor(it) }
        listenRecorders.remove(pb.player)?.release()
        try {
            pb.player.removeListener(secondaryPlayerListener)
            pb.player.stop()
            pb.player.clearMediaItems()
            pb.player.release()
        } catch (e: Exception) {
            Timber.tag(TAG).d(e, "Failed to release prebuffered crossfade player")
        }
    }

    private fun prebufferSecondaryPlayer() {
        if (isCrossfading.value || secondaryPlayer != null || prebuffered != null) return

        val targetIndex = automaticTransitionIndex(player.repeatMode, player.currentMediaItemIndex, player.nextMediaItemIndex)
        if (targetIndex == C.INDEX_UNSET) return
        val targetMediaId = player.getMediaItemAt(targetIndex).mediaId

        val secPlayer = createExoPlayer()
        secPlayer.addListener(secondaryPlayerListener)

        val itemCount = player.mediaItemCount
        val items = mutableListOf<MediaItem>()
        for (i in 0 until itemCount) items.add(player.getMediaItemAt(i))
        secPlayer.setMediaItems(items)
        currentPlayOrder().takeIf { it.size == itemCount }?.let { order ->
            secPlayer.setShuffleOrder(DefaultShuffleOrder(order, System.currentTimeMillis()))
        }

        secPlayer.seekTo(targetIndex, 0)
        fxPlaybackParameters()?.let { if (it != PlaybackParameters.DEFAULT) secPlayer.playbackParameters = it }
        secPlayer.volume = 0f
        secPlayer.repeatMode = player.repeatMode
        secPlayer.shuffleModeEnabled = player.shuffleModeEnabled
        secPlayer.prepare()

        prebuffered = PrebufferedTransition(secPlayer, targetMediaId)
    }

    private fun startCrossfade(overlapMs: Long) {
        if (isCrossfading.value) return

        val targetIndex = automaticTransitionIndex(player.repeatMode, player.currentMediaItemIndex, player.nextMediaItemIndex)
        if (targetIndex == C.INDEX_UNSET) return
        val targetMediaId = player.getMediaItemAt(targetIndex).mediaId

        val pb = prebuffered
        if (pb == null || pb.targetMediaId != targetMediaId ||
            pb.player.currentMediaItemIndex != targetIndex || pb.player.repeatMode != player.repeatMode ||
            pb.player.shuffleModeEnabled != player.shuffleModeEnabled ||
            pb.player.playbackState != Player.STATE_READY || pb.player.playerError != null
        ) {
            Timber.tag(CROSSFADE_TAG).w("No ready incoming player for %s; normal transition", targetMediaId)
            releasePrebuffered()
            return
        }
        val secPlayer = pb.player
        prebuffered = null

        blendOverlapMs = overlapMs
        blendInterrupted = false
        secondaryPlayer = secPlayer
        secPlayer.playWhenReady = true
        Timber.tag(CROSSFADE_TAG).d(
            "Start: outgoing=%s incoming=%s overlap=%d ms at %d/%d ms",
            player.currentMediaItem?.mediaId, targetMediaId, overlapMs,
            player.currentPosition, player.duration,
        )

        performCrossfadeSwap()
    }

    private fun performCrossfadeSwap() {
        isCrossfading.value = true
        val nextPlayer = secondaryPlayer ?: return
        val currentPlayer = player

        currentPlayer.removeListener(this)
        currentPlayer.removeListener(sleepTimer)
        listenRecorders.remove(currentPlayer)?.release()
        fadingPlayer = currentPlayer
        player = nextPlayer
        _playerFlow.value = player
        secondaryPlayer = null

        try {
            val idx = currentPlayer.currentMediaItemIndex
            if (idx != C.INDEX_UNSET && idx + 1 < currentPlayer.mediaItemCount) {
                currentPlayer.removeMediaItems(idx + 1, currentPlayer.mediaItemCount)
            }
            currentPlayer.repeatMode = REPEAT_MODE_OFF
        } catch (e: Exception) {
            Timber.tag(TAG).d(e, "Failed to truncate fading player's playlist")
        }

        player.addListener(object : Player.Listener {

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (isCrossfading.value && fadingPlayer != null) {
                    try {
                        fadingPlayer?.playWhenReady = playWhenReady
                    } catch (e: Exception) {
                        Timber.tag(TAG).e(e, "Error syncing fadingPlayer play state")
                    }
                } else {
                    player.removeListener(this)
                }
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int,
            ) {
                if (!isCrossfading.value) {
                    player.removeListener(this)
                    return
                }
                if (reason == Player.DISCONTINUITY_REASON_SEEK ||
                    reason == Player.DISCONTINUITY_REASON_SEEK_ADJUSTMENT
                ) {
                    blendInterrupted = true
                }
            }
        })

        nextPlayer.removeListener(secondaryPlayerListener)
        nextPlayer.addListener(this)
        nextPlayer.addListener(sleepTimer)

        sleepTimer.player = player
        listenBrainz.attach(player)
        audioscrobbler.attach(player)

        try {
            (mediaSession as MediaSession).player = player
        } catch (e: Exception) {
            timber.log.Timber.e(e, "Failed to swap player in MediaSession")
        }

        currentMediaMetadata.value = player.currentMetadata
        listenTracker.end(EndReason.Finished)
        onTracksChanged(player.currentTracks)
        beginListen(player.currentMediaItem)
        listenTracker.setPlaying(true)
        val oldSessionId = fadingPlayer?.audioSessionId

        try {
            fadingLoudnessEnhancer?.release()
        } catch (e: Exception) {
            Timber.tag(TAG).d(e, "Failed releasing stale fading enhancer")
        }
        fadingLoudnessEnhancer = loudnessEnhancer
        loudnessEnhancer = null
        if (isAudioEffectSessionOpened) {
            if (oldSessionId != null && oldSessionId != C.AUDIO_SESSION_ID_UNSET && oldSessionId > 0) {
                sendBroadcast(
                    Intent(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION).apply {
                        putExtra(AudioEffect.EXTRA_AUDIO_SESSION, oldSessionId)
                        putExtra(AudioEffect.EXTRA_PACKAGE_NAME, packageName)
                    },
                )
            }
            isAudioEffectSessionOpened = false
            openAudioEffectSession()
        } else {
            setupLoudnessEnhancer()
        }

        crossfadeJob?.cancel()
        crossfadeJob = scope.launch {
            val duration = blendOverlapMs.coerceAtLeast(MIN_BLEND_MS)

            val incoming = nextPlayer
            val outgoing = currentPlayer
            val incomingItemId = incoming.currentMediaItem?.mediaId

            val tempoRatio = blendTempoRatio
            blendTempoRatio = 1f
            val basePlayback = fxPlaybackParameters() ?: PlaybackParameters.DEFAULT
            if (tempoRatio != 1f) {
                runCatching { incoming.playbackParameters = PlaybackParameters(basePlayback.speed * tempoRatio, basePlayback.pitch) }
            }

            val incomingStart = try { incoming.currentPosition } catch (e: Exception) { 0L }
            val speed = (try { incoming.playbackParameters.speed } catch (e: Exception) { 1f })
                .takeIf { it > 0f } ?: 1f

            val activeCurve = crossfadeCurveStyle
            fun gainIn(x: Float): Float {
                val t = x.coerceIn(0f, 1f)
                return when (activeCurve) {
                    CrossfadeCurveStyle.EqualPower -> kotlin.math.sin(t * (Math.PI / 2.0).toFloat())
                    CrossfadeCurveStyle.SmoothDip -> (0.5f * (1f - kotlin.math.cos(t * Math.PI.toFloat()))).coerceIn(0f, 1f)
                    CrossfadeCurveStyle.QuickDrop -> {
                        val s = ((t - 0.3f) / 0.7f).coerceIn(0f, 1f)
                        kotlin.math.sin(s * (Math.PI / 2.0).toFloat())
                    }
                }
            }
            fun gainOut(x: Float): Float {
                val t = x.coerceIn(0f, 1f)
                return when (activeCurve) {
                    CrossfadeCurveStyle.EqualPower -> kotlin.math.cos(t * (Math.PI / 2.0).toFloat())
                    CrossfadeCurveStyle.SmoothDip -> (0.5f * (1f + kotlin.math.cos(t * Math.PI.toFloat()))).coerceIn(0f, 1f)
                    CrossfadeCurveStyle.QuickDrop -> {
                        val s = ((t - 0.45f) / 0.55f).coerceIn(0f, 1f)
                        kotlin.math.cos(s * (Math.PI / 2.0).toFloat())
                    }
                }
            }

            fun superseded(): Boolean =
                player !== incoming ||
                    (incomingItemId != null && incoming.currentMediaItem?.mediaId != incomingItemId)

            var abandoned = false
            var lastLogAt = -1L
            try {
                while (true) {
                    if (!isActive) break
                    if (superseded() || blendInterrupted) {
                        abandoned = true
                        break
                    }

                    if (!incoming.playWhenReady) {
                        delay(100)
                        continue
                    }

                    val elapsed = ((incoming.currentPosition - incomingStart).coerceAtLeast(0L) / speed).toLong()
                    val progress = (elapsed.toFloat() / duration).coerceIn(0f, 1f)
                    val target = blendTargetVolume()
                    val outgoingLeft = try { outgoing.duration - outgoing.currentPosition } catch (e: Exception) { 0L }
                    try {
                        incoming.volume = target * gainIn(progress)

                        outgoing.volume = if (outgoingLeft <= 0L) 0f else target * gainOut(progress)
                    } catch (e: Exception) { break }

                    if (elapsed - lastLogAt >= 1000L || progress >= 1f) {
                        lastLogAt = elapsed
                        Timber.tag(CROSSFADE_TAG).d(
                            "Blend %.2f: out=%.2f@%d in=%.2f@%d target=%.2f",
                            progress, outgoing.volume, outgoing.currentPosition,
                            incoming.volume, incoming.currentPosition, target,
                        )
                    }

                    if (progress >= 1f) break
                    delay(BLEND_STEP_MS)
                }
                if (tempoRatio != 1f && !abandoned) {
                    for (step in 1..TEMPO_RAMP_STEPS) {
                        if (!isActive || player !== incoming) break
                        val ramped = tempoRatio + (1f - tempoRatio) * (step / TEMPO_RAMP_STEPS.toFloat())
                        runCatching { incoming.playbackParameters = PlaybackParameters(basePlayback.speed * ramped, basePlayback.pitch) }
                        delay(TEMPO_RAMP_STEP_MS)
                    }
                }
            } finally {
                if (tempoRatio != 1f && player === incoming) {
                    runCatching { incoming.playbackParameters = basePlayback }
                }

                val ownsBlend = fadingPlayer === outgoing

                try {
                    outgoing.volume = 0f
                } catch (e: Exception) {
                    Timber.tag(TAG).d(e, "Crossfade volume reset skipped, player likely released")
                }

                if (ownsBlend) {

                    try {
                        player.volume = blendTargetVolume()
                    } catch (e: Exception) {
                        Timber.tag(TAG).d(e, "Crossfade volume restore skipped, player likely released")
                    }
                }
                Timber.tag(CROSSFADE_TAG).d(
                    if (abandoned) "End: abandoned (%s)" else "End: complete (%s)",
                    when {
                        !abandoned -> "overlap done"
                        superseded() -> "skip or queue change"
                        blendInterrupted -> "seek"
                        else -> "cancelled"
                    },
                )
                blendInterrupted = false
                cleanupCrossfade(outgoing)
            }
        }
    }

    private fun cleanupCrossfade(expectedFading: ExoPlayer?) {
        if (expectedFading != null && fadingPlayer !== expectedFading) {
            Timber.tag(TAG).d("Stale crossfade cleanup ignored; a newer blend owns the fading player")
            return
        }
        try {
            fadingLoudnessEnhancer?.release()
        } catch (e: Exception) {
            Timber.tag(TAG).d(e, "Failed releasing fading enhancer")
        } finally {
            fadingLoudnessEnhancer = null
        }
        fadingPlayer?.let { fp ->
            playerSilenceProcessors.remove(fp)
            playerEqProcessors.remove(fp)?.let { equalizerService.removeAudioProcessor(it) }
        }
        fadingPlayer?.stop()
        fadingPlayer?.clearMediaItems()
        fadingPlayer?.release()
        fadingPlayer = null
        isCrossfading.value = false
        sleepTimer.notifySongTransition()

        if (scope.isActive) {
            scheduleCrossfade()
            maybeUpgrade()
        }
    }

    companion object {
        const val ROOT = "root"
        const val SONG = "song"
        const val ARTIST = "artist"
        const val ALBUM = "album"
        const val PLAYLIST = "playlist"
        const val YOUTUBE_PLAYLIST = "youtube_playlist"
        const val SEARCH = "search"
        const val SHUFFLE_ACTION = "__shuffle__"

        const val CHANNEL_ID = "music_channel_01"
        const val NOTIFICATION_ID = 888
        const val ERROR_CODE_NO_STREAM = 1000001
        const val CHUNK_LENGTH = 512 * 1024L
        const val PERSISTENT_QUEUE_FILE = "persistent_queue.data"
        const val PERSISTENT_AUTOMIX_FILE = "persistent_automix.data"

        const val PREBUFFER_LEAD_MS = 8000L
        private const val AUTO_MAX_OVERLAP_SEC = 8f
        private const val TEMPO_RAMP_STEPS = 20
        private const val TEMPO_RAMP_STEP_MS = 60L

        const val MIN_BLEND_MS = 1000L

        const val BLEND_STEP_MS = 15L

        const val READY_POLL_MS = 50L

        private const val CROSSFADE_TAG = "Crossfade"

        const val QUEUE_SAVE_DEBOUNCE_MS = 400L
        const val PERSISTENT_PLAYER_STATE_FILE = "persistent_player_state.data"
        const val MAX_CONSECUTIVE_ERR = 5

        const val AUTOPLAY_TOP_UP_BELOW = 5
        const val MAX_RETRY_COUNT = 10

        private const val URL_EXPIRY_MARGIN_S = 300

        private const val PRECONNECT_INTERVAL_MS = 60_000L

        private const val LIKELY_PRECACHE_COUNT = 3
        private const val LIKELY_PRECACHE_DELAY_MS = 2_000L

        private const val SMALL_STREAM_TTL_MS = 15 * 60_000L

        private const val WEAK_LINK_KBPS = 1_000

        private const val RETRY_BUDGET_REFILL_MS = 30_000L

        private const val HEADLESS_STOP_GRACE_MS = 600L

        private const val FOREGROUND_SETTLE_MS = 8_000L

        private const val MAX_GAIN_MB = 300 
        private const val GAIN_STEP_MB = 25
        private const val MIN_GAIN_MB = -1500 

        private const val TAG = "MusicService"

        @Volatile
        var isRunning = false
            private set
    }

    private suspend fun resolveStream(
        mediaId: String,
        quality: com.shiny.music.constants.AudioQuality,
        source: String,
    ): Result<YTPlayerUtils.PlaybackData> {
        val key = "${mediaId}_${quality.name}"
        val created = resolveScope.async(start = CoroutineStart.LAZY) {
            val startedAt = PlaybackHealth.now()
            val result = try {
                YTPlayerUtils.playerResponseForPlayback(
                    videoId = mediaId,
                    audioQuality = quality,
                    connectivityManager = connectivityManager,
                    preferSmallStream = isWeakNetwork(),
                )
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
            val ms = PlaybackHealth.now() - startedAt
            result.onSuccess { data ->
                if (data.smallStream) {

                    songUrlCache[key] = data.streamUrl to minOf(
                        urlExpiry(data.streamExpiresInSeconds),
                        System.currentTimeMillis() + SMALL_STREAM_TTL_MS,
                    )
                    urlStore.remove(key)
                } else {
                    val expiry = urlExpiry(data.streamExpiresInSeconds)
                    songUrlCache[key] = data.streamUrl to expiry
                    urlStore.put(key, data.streamUrl, expiry)
                }

                if (source != "play") storeStreamFormat(mediaId, data)
                PlaybackHealth.record(PlaybackHealth.Event.Resolved(source, data.client, ms))
            }.onFailure { e ->
                val failure = PlaybackHealth.resolveFailureIn(e)
                PlaybackHealth.record(
                    PlaybackHealth.Event.ResolveFailed(
                        source = source,
                        why = failure?.why ?: e.javaClass.simpleName,
                        permanent = failure?.permanent == true,
                        status = failure?.status,
                        cascade = failure?.cascade.orEmpty(),
                        ms = ms,
                    )
                )
            }
            result
        }
        val existing = inFlightResolves.putIfAbsent(key, created)
        val deferred = if (existing != null) {
            created.cancel()
            Timber.tag(TAG).d("Joining the resolution already running for $mediaId ($source)")
            existing
        } else {
            created.invokeOnCompletion { inFlightResolves.remove(key, created) }
            created.start()
            created
        }
        return deferred.await()
    }

    private fun storeStreamFormat(mediaId: String, data: YTPlayerUtils.PlaybackData) {
        if (downloadCache.getCachedSpans(mediaId).isNotEmpty() || downloadFolderStore.contains(mediaId)) return
        val format = data.format
        database.query {
            upsert(
                FormatEntity(
                    id = mediaId,
                    itag = format.itag,
                    mimeType = format.mimeType.split(";")[0],
                    codecs = format.mimeType.substringAfter("codecs=", "\"\"").substringBefore(";").removeSurrounding("\"").takeIf { it.isNotEmpty() } ?: "unknown",
                    bitrate = format.bitrate,
                    sampleRate = format.audioSampleRate,
                    contentLength = format.contentLength ?: 0L,
                    loudnessDb = data.audioConfig?.loudnessDb,
                    perceptualLoudnessDb = data.audioConfig?.perceptualLoudnessDb,
                    playbackUrl = data.playbackTracking?.videostatsPlaybackUrl?.baseUrl,
                )
            )
        }
    }

    private fun usableCachedUrl(key: String, contentLength: Long?): String? {
        val (url, expiry) = songUrlCache[key] ?: return null
        if (expiry <= System.currentTimeMillis()) return null
        if (!urlStore.needsCheck(key)) return url
        val startedAt = android.os.SystemClock.uptimeMillis()
        val valid = YTPlayerUtils.isStreamUrlStillValid(url, contentLength?.takeIf { it > 0 })
        Timber.tag("fix403").i(
            "stored.url key=$key valid=$valid ms=${android.os.SystemClock.uptimeMillis() - startedAt}"
        )
        if (!valid) {
            forgetStreamUrl(key)
            return null
        }
        urlStore.markChecked(key)
        return url
    }

    private fun isWeakNetwork(): Boolean = runCatching {
        com.shiny.music.utils.DebugFaults.weakNetworkOverride?.let { return it }
        val caps = connectivityManager.getNetworkCapabilities(connectivityManager.activeNetwork)
            ?: return false
        if (!caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR)) return false
        val linkKbps = caps.linkDownstreamBandwidthKbps
        val weak = linkKbps in 1 until WEAK_LINK_KBPS
        if (weak) Timber.tag("fix403").i("network.weak linkKbps=$linkKbps")
        weak
    }.getOrDefault(false)

    private fun urlExpiry(expiresInSeconds: Int): Long {
        val marginSeconds = minOf(URL_EXPIRY_MARGIN_S, expiresInSeconds / 4)
        return System.currentTimeMillis() + (expiresInSeconds - marginSeconds) * 1000L
    }

    private var preloadJob: kotlinx.coroutines.Job? = null
    private var preloadTargets: List<String> = emptyList()

    @Volatile
    private var lastPreconnectAt = 0L
    private var likelyJob: Job? = null

    private val prewarmTarget = object : PlaybackPrewarm.Target {
        override fun touched(mediaId: String?, track: com.shiny.music.models.MediaMetadata?) {
            resolveScope.launch {
                if (mediaId == null || mediaId.isLocalMediaId()) {
                    if (mediaId == null && jioSaavn.canStream()) {
                        com.shiny.music.playback.lossless.FlacHttp.preconnect(com.shiny.music.playback.lossless.SAAVN_SEARCH_HOST)
                        com.shiny.music.playback.lossless.FlacHttp.preconnect(com.shiny.music.playback.lossless.SAAVN_AUDIO_HOST)
                    }
                    preconnect()
                    return@launch
                }
                if (jioSaavn.canStream(mediaId) && !together.state.value.active) launch {
                    val song = track ?: database.song(mediaId).first()?.toMediaMetadata()
                    if (song != null && !isDownloaded(mediaId) && mayUseSaavn(mediaId)) jioSaavn.touch(lossless.complete(song))
                }
                val quality = audioQuality
                if (songUrlCache["${mediaId}_${quality.name}"]?.let { it.second > System.currentTimeMillis() } == true) return@launch
                if (isDownloaded(mediaId)) return@launch

                resolveStream(mediaId, quality, source = "touch")
            }
        }

        override fun likely(mediaIds: List<String>) {

            if (!cachedPreloadEnabled) return
            likelyJob?.cancel()
            likelyJob = resolveScope.launch {

                delay(LIKELY_PRECACHE_DELAY_MS)
                if (jioSaavn.canStream()) {
                    com.shiny.music.playback.lossless.FlacHttp.preconnect(com.shiny.music.playback.lossless.SAAVN_SEARCH_HOST)
                    com.shiny.music.playback.lossless.FlacHttp.preconnect(com.shiny.music.playback.lossless.SAAVN_AUDIO_HOST)
                }
                Timber.tag(TAG).d("Likely songs: $mediaIds")
                for (mediaId in mediaIds.distinct().take(LIKELY_PRECACHE_COUNT)) {
                    if (mediaId.isLocalMediaId() || isDownloaded(mediaId)) continue

                    if (connectivityManager.isActiveNetworkMetered) return@launch
                    val busy = withContext(Dispatchers.Main) {
                        player.isPlaying || player.playbackState == Player.STATE_BUFFERING
                    }
                    if (busy) {
                        Timber.tag(TAG).d("Likely songs: stopped, the player is busy")
                        return@launch
                    }
                    val quality = audioQuality
                    val known = database.format(mediaId).first()?.contentLength?.takeIf { it > 0 }

                    var url = usableCachedUrl("${mediaId}_${quality.name}", known)
                    var length = known
                    if (url == null) {
                        val data = resolveStream(mediaId, quality, source = "likely").getOrNull() ?: continue
                        url = data.streamUrl
                        length = data.format.contentLength
                    }
                    precacheStart(mediaId, url, length)
                    if (jioSaavn.canStream(mediaId) && mayUseSaavn(mediaId)) {
                        database.song(mediaId).first()?.let { jioSaavn.warm(lossless.complete(it.toMediaMetadata()), queued = true) }
                    }
                }
            }
        }
    }

    private fun lookUpBetter(track: com.shiny.music.models.MediaMetadata?) {
        if (track == null || track.id.isLocalMediaId()) return
        val wantsSaavn = jioSaavn.canStream(track.id) && mayUseSaavn(track.id)
        val wantsLossless = lossless.canStream() && !together.state.value.active && !losslessDownloads.knows(track.id)
        if (!wantsSaavn && !wantsLossless || isDownloaded(track.id)) return
        val complete = lossless.complete(track)
        if (wantsSaavn) jioSaavn.warm(complete)
        if (wantsLossless && lossless.inLibrary(complete).isEmpty()) lossless.warm(complete)
    }

    private fun mayUseSaavn(id: String) = upgrades.get(id).let { it == null || it.info.codec == "AAC" }

    private fun isDownloaded(mediaId: String): Boolean {
        if (downloadFolderStore.contains(mediaId)) return true
        val length = androidx.media3.datasource.cache.ContentMetadata.getContentLength(downloadCache.getContentMetadata(mediaId))
        return length > 0 && downloadCache.isCached(mediaId, 0, length)
    }

    private suspend fun preconnect() {
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - lastPreconnectAt < PRECONNECT_INTERVAL_MS) return
        lastPreconnectAt = now
        val startedAt = android.os.SystemClock.uptimeMillis()
        YouTube.preconnect()
            .onSuccess { Timber.tag("fix403").d("preconnect ms=${android.os.SystemClock.uptimeMillis() - startedAt}") }
    }

    @Volatile private var upcomingFlacIds = emptySet<String>()
    private var flacQueueJob: Job? = null
    private var upcomingSaavnIds = emptySet<String>()
    private var saavnQueueJob: Job? = null

    private fun clearSaavnPreload() {
        saavnQueueJob?.cancel()
        upcomingSaavnIds = emptySet()
        jioSaavn.retain(player.currentMediaItem?.mediaId)
    }

    private fun warmUpcomingSaavn(tracks: List<com.shiny.music.models.MediaMetadata>) {
        val wanted = tracks.filter { jioSaavn.canStream(it.id) && !it.id.isLocalMediaId() && mayUseSaavn(it.id) }
        saavnQueueJob?.cancel()
        upcomingSaavnIds = wanted.mapTo(HashSet()) { it.id }
        jioSaavn.retain(player.currentMediaItem?.mediaId, upcomingSaavnIds)
        if (wanted.isEmpty()) return
        saavnQueueJob = resolveScope.launch {
            delay(650)
            for (next in wanted) {
                if (!isActive) break
                if (!isDownloaded(next.id)) jioSaavn.warm(lossless.complete(next), queued = true)
            }
        }
    }

    private fun clearFlacPreload() {
        flacQueueJob?.cancel()
        upcomingFlacIds = emptySet()
        lossless.retain(player.currentMediaItem?.mediaId, emptySet())
    }

    private fun preloadUpcomingItems() {
        if (!isNetworkConnected.value || player.repeatMode == REPEAT_MODE_ONE) {
            preloadJob?.cancel()
            preloadTargets = emptyList()
            if (upcomingFlacIds.isNotEmpty()) clearFlacPreload()
            if (upcomingSaavnIds.isNotEmpty()) clearSaavnPreload()
            return
        }
        val preloadEnabled = cachedPreloadEnabled
        if (!preloadEnabled) return

        if (!player.isPlaying) return

        val preloadLimit = cachedPreloadLimit
        val preloadLyrics = cachedPreloadLyrics

        val currentIndex = player.currentMediaItemIndex
        val timeline = player.currentTimeline
        if (currentIndex == androidx.media3.common.C.INDEX_UNSET || timeline.isEmpty) return

        val repeat = if (player.repeatMode == REPEAT_MODE_ALL) REPEAT_MODE_ALL else REPEAT_MODE_OFF
        val upcomingMediaIds = mutableListOf<String>()
        var firstNextMeta: com.shiny.music.models.MediaMetadata? = null
        var index = currentIndex
        val flacQueue = mutableListOf<com.shiny.music.models.MediaMetadata>()
        val flacLimit = if (lossless.canStream() && preloadNetworkAllowed()) preloadLimit.coerceIn(2, 3) else 0
        val saavnLimit = when {
            !jioSaavn.canStream() || matchDesk.policy == UpgradePolicy.LosslessOnly || together.state.value.active -> 0
            connectivityManager.isActiveNetworkMetered -> 1
            else -> 2
        }
        val saavnQueue = mutableListOf<com.shiny.music.models.MediaMetadata>()
        val count = maxOf(preloadLimit, flacLimit, saavnLimit)
        var visited = 0
        while (visited++ < count) {
            index = timeline.getNextWindowIndex(index, repeat, player.shuffleModeEnabled)
            if (index == C.INDEX_UNSET || index == currentIndex) break
            val item = player.getMediaItemAt(index)
            if (firstNextMeta == null) firstNextMeta = item.metadata
            if (visited <= flacLimit) item.metadata?.let { flacQueue.add(lossless.complete(it)) }
            if (visited <= saavnLimit) item.metadata?.let(saavnQueue::add)
            if (visited <= preloadLimit) upcomingMediaIds.add(item.mediaId)
        }
        warmUpcomingSaavn(saavnQueue)
        val ids = flacQueue.map { it.id }.toSet()
        if (ids != upcomingFlacIds || ids.any { lossless.statuses.value[it] == FlacStatus.Expired }) {
            flacQueueJob?.cancel()
            upcomingFlacIds = ids
            lossless.retain(player.currentMediaItem?.mediaId, ids)
            flacQueueJob = resolveScope.launch {
                delay(650)
                for (next in flacQueue) {
                    if (!isActive || !lossless.canStream() || !preloadNetworkAllowed()) break
                    if (!next.id.isLocalMediaId() && lossless.eligible(next) &&
                        lossless.local(next).none { losslessDownloads.isLossless(it, next.duration) } &&
                        !isDownloaded(next.id) && isActive
                    ) lossless.warm(next, queued = true)
                }
            }
        }
        if (upcomingMediaIds.isEmpty()) return

        if (preloadJob?.isActive == true && upcomingMediaIds == preloadTargets) return
        preloadTargets = upcomingMediaIds

        preloadJob?.cancel()
        preloadJob = scope.launch(kotlinx.coroutines.Dispatchers.IO) {
            for (mediaId in upcomingMediaIds) {

                val downloadLength = androidx.media3.datasource.cache.ContentMetadata.getContentLength(
                    downloadCache.getContentMetadata(mediaId)
                )
                val isFullyDownloaded = (downloadLength > 0 && downloadCache.isCached(mediaId, 0, downloadLength)) ||
                    downloadFolderStore.contains(mediaId)
                if (!mediaId.isLocalMediaId() && !isFullyDownloaded) {
                    val quality = audioQuality
                    val key = "${mediaId}_${quality.name}"
                    kotlin.runCatching {
                        if (mediaId == upcomingMediaIds.first()) {

                            val known = database.format(mediaId).first()?.contentLength?.takeIf { it > 0 }
                            val cached = usableCachedUrl(key, known)
                            if (cached != null) {
                                precacheStart(mediaId, cached, known, nextInQueue = true)
                            } else {
                                Timber.tag(TAG).d("Preloading stream for $mediaId")

                                resolveStream(mediaId, quality, source = "prefetch").getOrNull()?.let { data ->
                                    Timber.tag(TAG).d("Preloaded stream for $mediaId")
                                    precacheStart(mediaId, data.streamUrl, data.format.contentLength, nextInQueue = true)
                                }
                            }
                        } else if (songUrlCache[key]?.let { it.second > System.currentTimeMillis() } != true) {

                            Timber.tag(TAG).d("Preloading stream for $mediaId")
                            resolveStream(mediaId, quality, source = "prefetch")
                        }
                    }
                }

                if (mediaId == upcomingMediaIds.first() && !cachedDataSaver && !isWeakNetwork()) {
                    val nextMeta = firstNextMeta
                    val thumb = nextMeta?.thumbnailUrl
                    if (!thumb.isNullOrBlank()) {
                        val loader = applicationContext.imageLoader
                        loader.enqueue(ImageRequest.Builder(applicationContext).data(thumb).build())
                        val hi = thumb.resize(1080, 1080)
                        if (hi != thumb) {
                            loader.enqueue(ImageRequest.Builder(applicationContext).data(hi).build())
                        }
                    }
                    if (nextMeta != null && !connectivityManager.isActiveNetworkMetered) {
                        kotlin.runCatching {
                            Artworks.resolver(applicationContext).resolve(Artworks.query(nextMeta), withMotion = true)
                        }
                    }
                }

                if (preloadLyrics) {
                    val dbLyrics = database.lyrics(mediaId).firstOrNull()
                    if (dbLyrics == null) {
                        Timber.tag(TAG).d("Preloading lyrics for $mediaId")
                        val dbSong = database.song(mediaId).firstOrNull()
                        if (dbSong != null) {
                            kotlin.runCatching {
                                val metadata = com.shiny.music.models.MediaMetadata(
                                    id = dbSong.song.id,
                                    title = dbSong.song.title,
                                    artists = dbSong.artists.map { artist -> com.shiny.music.models.MediaMetadata.Artist(artist.id, artist.name) },
                                    duration = dbSong.song.duration,
                                    thumbnailUrl = dbSong.thumbnailUrl
                                )
                                val lyricsResult = lyricsHelper.getLyrics(metadata)
                                database.query {
                                    upsert(com.shiny.music.db.entities.LyricsEntity(id = mediaId, lyrics = lyricsResult.lyrics ?: "", provider = lyricsResult.providerName))
                                }
                                Timber.tag(TAG).d("Preloaded lyrics for $mediaId")
                            }
                        }
                    }
                }
            }
        }
    }

    private suspend fun precacheStart(
        mediaId: String,
        streamUrl: String,
        contentLength: Long?,
        nextInQueue: Boolean = false,
    ) {
        if (contentLength == null || contentLength <= 0) {
            Timber.tag(TAG).d("No pre-cache for $mediaId: length unknown")
            return
        }
        if (connectivityManager.isActiveNetworkMetered) {
            val systemDataSaver = connectivityManager.restrictBackgroundStatus ==
                android.net.ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED
            if (!nextInQueue || systemDataSaver || isWeakNetwork()) return
        }
        val length = minOf(CHUNK_LENGTH, contentLength)
        if (playerCache.isCached(mediaId, 0, length)) {
            Timber.tag(TAG).d("No pre-cache for $mediaId: already cached")
            return
        }
        val startedAt = android.os.SystemClock.uptimeMillis()
        try {

            val cachedLength = androidx.media3.datasource.cache.ContentMetadata.getContentLength(
                playerCache.getContentMetadata(mediaId)
            )
            if (cachedLength != contentLength && playerCache.getCachedSpans(mediaId).isNotEmpty()) {
                playerCache.removeResource(mediaId)
            }
            val dataSource = CacheDataSource.Factory()
                .setCache(playerCache)
                .setUpstreamDataSourceFactory(com.shiny.music.utils.StreamTransport.dataSourceFactory)
                .createDataSource()
            val spec = androidx.media3.datasource.DataSpec.Builder()
                .setUri(streamUrl)
                .setKey(mediaId)
                .setPosition(0)
                .setLength(length)
                .build()
            kotlinx.coroutines.runInterruptible {
                androidx.media3.datasource.cache.CacheWriter(dataSource, spec, null, null).cache()
            }
            playerCache.applyContentMetadataMutations(
                mediaId,
                androidx.media3.datasource.cache.ContentMetadataMutations().also {
                    androidx.media3.datasource.cache.ContentMetadataMutations.setContentLength(it, contentLength)
                },
            )
            Timber.tag(TAG).d("Pre-cached start of $mediaId: $length bytes in ${android.os.SystemClock.uptimeMillis() - startedAt} ms")
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.tag(TAG).w(e, "Pre-cache of $mediaId failed")
        }
    }
}
