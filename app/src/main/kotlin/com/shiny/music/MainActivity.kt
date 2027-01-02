

package com.shiny.music
import com.shiny.music.ui.liquid.shell.openTab
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.calculateEndPadding
import com.shiny.music.R
import com.shiny.music.BuildConfig
import com.shiny.music.ui.component.floatingtabbar.rememberFloatingTabBarScrollConnection
import com.shiny.music.constants.OnboardingCompletedKey
import com.shiny.music.constants.UseFloatingNavBarKey
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll

import android.Manifest
import android.annotation.SuppressLint
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.flow.first
import android.app.PendingIntent
import android.content.ComponentName
import android.animation.ValueAnimator
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.os.IBinder
import android.view.View
import android.view.WindowManager
import android.view.animation.LinearInterpolator
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.platform.createLifecycleAwareWindowRecomposer
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.Button

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalView
import android.view.HapticFeedbackConstants
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.util.fastAny
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.core.util.Consumer
import androidx.core.view.WindowCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.coroutineScope
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.withResumed
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import coil3.compose.AsyncImage
import com.music.innertube.YouTube
import com.music.innertube.models.SongItem
import com.music.innertube.models.WatchEndpoint
import com.shiny.music.constants.AppBarHeight
import com.shiny.music.constants.AppLanguageKey
import com.shiny.music.constants.DefaultOpenTabKey
import com.shiny.music.constants.DisableScreenshotKey
import com.shiny.music.constants.DynamicThemeKey
import com.shiny.music.constants.EnableHighRefreshRateKey
import com.shiny.music.constants.FloatingToolbarBottomPadding
import com.shiny.music.constants.FloatingToolbarHorizontalPadding
import com.shiny.music.constants.ListenTogetherInTopBarKey
import com.shiny.music.constants.MiniPlayerBottomSpacing
import com.shiny.music.constants.MiniPlayerHeight
import com.shiny.music.constants.NavigationBarAnimationSpec
import com.shiny.music.constants.NavigationBarHeight
import com.shiny.music.shinymusic.updater.checkForUpdate
import com.shiny.music.shinymusic.updater.getAutoUpdateCheckSetting
import com.shiny.music.shinymusic.updater.isNewerVersion
import com.shiny.music.shinymusic.updater.saveAvailableUpdate
import com.shiny.music.shinymusic.updater.getUpdateNotificationsSetting
import com.shiny.music.shinymusic.UpdateNotificationHelper
import android.util.Log
import androidx.compose.ui.platform.LocalContext
import com.shiny.music.constants.PauseListenHistoryKey
import com.shiny.music.constants.PauseSearchHistoryKey
import com.shiny.music.constants.PureBlackKey
import com.shiny.music.constants.SYSTEM_DEFAULT
import com.shiny.music.constants.SelectedThemeColorKey
import com.shiny.music.constants.UseNewMiniPlayerDesignKey
import com.shiny.music.constants.*
import com.shiny.music.ui.component.shimmer.getShimmerTheme
import com.shiny.music.db.MusicDatabase
import com.shiny.music.db.entities.SearchHistory
import com.shiny.music.extensions.toEnum
import com.shiny.music.models.toMediaMetadata
import com.shiny.music.playback.DownloadUtil
import com.shiny.music.playback.MusicService
import com.shiny.music.playback.MusicService.MusicBinder
import com.shiny.music.playback.PlayerConnection
import com.shiny.music.playback.queues.YouTubeQueue
import com.shiny.music.ui.component.*
import com.shiny.music.ui.component.backdrop.backdrops.rememberLayerBackdrop
import com.shiny.music.ui.component.backdrop.backdrops.layerBackdrop
import com.shiny.music.ui.menu.YouTubeSongMenu
import com.shiny.music.ui.liquid.LocalLiquidBottomInset
import com.shiny.music.ui.liquid.LocalPageCovered
import com.shiny.music.ui.liquid.player.LiquidPlayerSheet
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.shiny.music.ui.component.songMenuAnchor
import com.shiny.music.ui.component.FloatingSongSurface
import com.shiny.music.ui.liquid.appearance.ArtworkAccent
import com.shiny.music.ui.liquid.appearance.LocalShinyAppearance
import com.shiny.music.ui.liquid.appearance.PageTransitions
import com.shiny.music.ui.liquid.shell.LiquidNav
import com.shiny.music.ui.liquid.shell.isTabSwitch
import com.shiny.music.ui.liquid.shell.LiquidChromeBottomMargin
import com.shiny.music.ui.liquid.shell.LiquidTab
import com.shiny.music.ui.liquid.shell.LiquidTabBar
import com.shiny.music.ui.liquid.shell.LiquidRail
import com.shiny.music.ui.liquid.shell.chromeReservedHeight
import com.shiny.music.ui.liquid.shell.liquidTabIcon
import com.shiny.music.ui.liquid.shell.rememberLiquidChromeState
import com.shiny.music.ui.liquid.shell.LiquidTopLevelPager
import com.shiny.music.ui.liquid.shell.rememberLiquidTabSwipeState
import com.shiny.music.ui.player.LocalPlayerExpansion
import com.shiny.music.ui.player.PlayerArtworkFlight
import com.shiny.music.ui.player.rememberPlayerExpansionState
import com.shiny.music.ui.screens.Screens
import com.shiny.music.ui.screens.navigationBuilder
import com.shiny.music.ui.screens.settings.NavigationTab
import com.shiny.music.ui.theme.ColorSaver
import com.shiny.music.ui.theme.DefaultThemeColor
import com.shiny.music.ui.theme.ShinyTheme
import com.shiny.music.ui.utils.appBarScrollBehavior
import com.shiny.music.ui.utils.resetHeightOffset
import com.shiny.music.utils.SyncUtils
import com.shiny.music.utils.PreferencesSnapshot
import com.shiny.music.utils.dataStore
import com.shiny.music.utils.get
import com.shiny.music.utils.rememberEnumPreference
import com.shiny.music.utils.rememberPreference
import com.shiny.music.utils.reportException
import com.shiny.music.utils.setAppLocale
import com.shiny.music.viewmodels.HomeViewModel
import com.valentinilk.shimmer.LocalShimmerTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale
import javax.inject.Inject
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shiny.music.utils.getOrNull

@Suppress("DEPRECATION", "ASSIGNED_BUT_NEVER_ACCESSED_VARIABLE")
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    companion object {

        @Volatile
        private var localLibraryChecked = false
        private const val LOCAL_LIBRARY_CHECK_DELAY_MS = 10_000L

        const val ACTION_SEARCH = "com.shiny.music.action.SEARCH"
        const val ACTION_LIBRARY = "com.shiny.music.action.LIBRARY"
        const val ACTION_RECOGNITION = "com.shiny.music.action.RECOGNITION"
        const val ACTION_OPEN_UPDATE = "com.shiny.music.action.OPEN_UPDATE"
        const val ACTION_LOCK_SCREEN = "com.shiny.music.action.LOCK_SCREEN"
        const val EXTRA_AUTO_START_RECOGNITION = "auto_start_recognition"

        private val LinkIdPattern = Regex("[A-Za-z0-9_.-]+")

        private const val SPLASH_MAX_HOLD_MS = 1000L

        private const val SPLASH_EXIT_FADE_MS = 180L

        private const val SPLASH_TO_ARTWORK_FADE_MS = 280L

        private const val ARTWORK_DECODE_MAX_WAIT_MS = 250L

        private const val FIRST_BIND_MAX_DELAY_MS = 500L

        private const val DOWNLOAD_RESUME_DELAY_MS = 3_000L
    }

    @Inject
    lateinit var database: MusicDatabase

    @Inject
    lateinit var offlineAvailability: com.shiny.music.ui.liquid.OfflineAvailabilityRepository

    @Inject
    lateinit var intelligence: com.shiny.music.intelligence.IntelligenceRepository

    @Inject
    lateinit var downloadUtil: dagger.Lazy<DownloadUtil>

    @Inject
    lateinit var syncUtils: SyncUtils

    @Inject
    lateinit var together: com.shiny.music.together.TogetherSession

    @Inject
    lateinit var localSongScanner: dagger.Lazy<com.shiny.music.localmedia.LocalSongScanner>
    private var pendingIntent: Intent? = null

    private var newIntentListenerRegistered = false

    private var launchStartedAt = 0L

    private var contentReadyForDisplay = false

    private var contentReadyAt = 0L

    private var splashHandedOver = false

    private var launchArtVisible by mutableStateOf(false)

    private var splashLeaving by mutableStateOf(false)

    private var launchArtCoversApp by mutableStateOf(false)

    private var requestedDarkBars: Boolean? = null

    private var playerConnection by mutableStateOf<PlayerConnection?>(null)

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            if (service is MusicBinder) {

                service.service.onUiAttached()
                try {
                    playerConnection = PlayerConnection(this@MainActivity, service, database, lifecycleScope)
                    Timber.tag("MainActivity").d("PlayerConnection created successfully")
                    together.attach(playerConnection)
                } catch (e: Exception) {
                    Timber.tag("MainActivity").e(e, "Failed to create PlayerConnection")

                    lifecycleScope.launch {
                        delay(500)
                        try {
                            playerConnection = PlayerConnection(this@MainActivity, service, database, lifecycleScope)
                            together.attach(playerConnection)
                        } catch (e2: Exception) {
                            Timber.tag("MainActivity").e(e2, "Failed to create PlayerConnection on retry")
                        }
                    }
                }
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            together.attach(null)
            playerConnection?.dispose()
            playerConnection = null
        }
    }

    override fun onStart() {
        super.onStart()

        if (!isChangingConfigurations) com.shiny.music.eq.fx.SoundFxEngine.onAppOpened(quietMs = 120_000L)

        if (hasStartedBefore) {
            bindPlaybackService(requireStarted = false)
        } else {

            android.os.Looper.myQueue().addIdleHandler {
                bindPlaybackService(requireStarted = true)
                false
            }
            window.decorView.postDelayed({ bindPlaybackService(requireStarted = true) }, FIRST_BIND_MAX_DELAY_MS)
        }
        hasStartedBefore = true

        lifecycleScope.launch(Dispatchers.IO) {
            delay(DOWNLOAD_RESUME_DELAY_MS)
            if (lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) {
                downloadUtil.get().resumeUnfinished()
            }
        }
    }

    private var serviceBound = false

    private var hasStartedBefore = false

    private fun bindPlaybackService(requireStarted: Boolean) {
        if (serviceBound) return

        if (requireStarted && !lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) return
        bindService(
            Intent(this, MusicService::class.java),
            serviceConnection,
            BIND_AUTO_CREATE
        )
        serviceBound = true
    }

    override fun onStop() {
        if (serviceBound) {
            unbindService(serviceConnection)
            serviceBound = false
        }
        super.onStop()
    }

    override fun onDestroy() {
        super.onDestroy()

        if (launchArtVisible) {
            launchArtVisible = false
            com.shiny.music.ui.liquid.launch.LaunchArt.release()
        }

    }

    override fun onNewIntent(intent: Intent) {

        super.onNewIntent(intent)

        setIntent(intent)

        if (!newIntentListenerRegistered) {
            pendingIntent = intent
        }
    }

    private var isPlaying = false

    override fun startForegroundService(service: Intent): android.content.ComponentName? {
        return try {
            super.startForegroundService(service)
        } catch (e: Exception) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && e is android.app.ForegroundServiceStartNotAllowedException) {
                Timber.e(e, "Suppressed ForegroundServiceStartNotAllowedException in MainActivity")
                null
            } else {
                throw e
            }
        }
    }

    @SuppressLint("UnusedMaterial3ScaffoldPaddingParameter")
    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {

        val splashScreen = installSplashScreen()

        if (savedInstanceState == null) com.shiny.music.eq.fx.SoundFxEngine.onAppOpened()

        PreferencesSnapshot.start(this)

        com.shiny.music.ui.liquid.CoverWarmup.start(this, (application as App).applicationScope)

        launchStartedAt = SystemClock.uptimeMillis()

        launchArtVisible = savedInstanceState == null &&
            intent?.action == Intent.ACTION_MAIN &&
            intent?.hasCategory(Intent.CATEGORY_LAUNCHER) == true &&
            Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
            ValueAnimator.areAnimatorsEnabled()

        splashScreen.setKeepOnScreenCondition {
            val now = SystemClock.uptimeMillis()
            if (!contentReadyForDisplay) {
                now - launchStartedAt < SPLASH_MAX_HOLD_MS
            } else {
                launchArtVisible &&
                    com.shiny.music.ui.liquid.launch.LaunchArt.image.value == null &&
                    now - contentReadyAt < ARTWORK_DECODE_MAX_WAIT_MS
            }
        }

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {

            splashScreen.setOnExitAnimationListener { splashProvider ->
                if (launchArtVisible && com.shiny.music.ui.liquid.launch.LaunchArt.image.value == null) {
                    finishLaunchArt()
                }
                splashLeaving = true

                val fadeMs = if (launchArtVisible) SPLASH_TO_ARTWORK_FADE_MS else SPLASH_EXIT_FADE_MS

                val handOver = Runnable {
                    if (!splashHandedOver) {
                        splashHandedOver = true
                        splashProvider.remove()
                    }
                }
                splashProvider.view
                    .animate()
                    .alpha(0f)
                    .setDuration(fadeMs)
                    .setInterpolator(LinearInterpolator())
                    .withEndAction(handOver)
                    .start()
                splashProvider.view.postDelayed(handOver, fadeMs * 2)
            }
        }

        super.onCreate(savedInstanceState)

        lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) { downloadUtil.get() }
        scheduleLocalLibraryCheck()
        window.decorView.layoutDirection = View.LAYOUT_DIRECTION_LTR
        WindowCompat.setDecorFitsSystemWindows(window, false)

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {

            val languageTag =
                if (PreferencesSnapshot.isLoaded) {
                    PreferencesSnapshot.readString(AppLanguageKey)
                } else {
                    dataStore[AppLanguageKey]
                }
            val locale = languageTag
                ?.takeUnless { it == SYSTEM_DEFAULT }
                ?.let { Locale.forLanguageTag(it) }
                ?: Locale.getDefault()
            setAppLocale(this, locale)
        }

        if (java.io.File(filesDir, "clear_export_state").exists()) {
            lifecycleScope.launch {
                dataStore.edit { preferences ->
                    preferences.remove(com.shiny.music.constants.ExportingSongIdsKey)
                    preferences.remove(com.shiny.music.constants.ExportedSongIdsKey)
                    preferences.remove(com.shiny.music.constants.ExportProgressKey)
                }
                java.io.File(filesDir, "clear_export_state").delete()
            }
        }

        lifecycleScope.launch {
            dataStore.data
                .map { it.getOrNull(DisableScreenshotKey) ?: false }
                .distinctUntilChanged()
                .collectLatest {
                    if (it) {
                        window.setFlags(
                            WindowManager.LayoutParams.FLAG_SECURE,
                            WindowManager.LayoutParams.FLAG_SECURE,
                        )
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    }
                }
        }

        com.shiny.music.ui.liquid.customize.CustomizeLook.followSystemScale(this)
        val motionRecomposer = window.decorView.createLifecycleAwareWindowRecomposer(
            com.shiny.music.ui.liquid.customize.CustomizeLook.durationScale + com.shiny.music.utils.windowGoneHandler(
                onWindowGone = { error ->
                    reportException(error)
                    finish()
                },
            ),
            lifecycle,
        )
        setContent(parent = motionRecomposer) {
            Box(Modifier.fillMaxSize(), propagateMinConstraints = true) {

                val preferencesReady = PreferencesSnapshot.hasValue
                var deadlineElapsed by remember { mutableStateOf(false) }

                if (!preferencesReady && !deadlineElapsed) {
                    LaunchedEffect(Unit) {
                        val remaining =
                            SPLASH_MAX_HOLD_MS - (SystemClock.uptimeMillis() - launchStartedAt)
                        if (remaining > 0) delay(remaining)
                        deadlineElapsed = true
                    }
                }

                if (preferencesReady || deadlineElapsed) {
                    Box(
                        modifier = Modifier.graphicsLayer {
                            alpha = if (launchArtVisible && launchArtCoversApp) 0f else 1f
                        },
                        propagateMinConstraints = true,
                    ) {
                        ShinyApp(
                            playerConnection = playerConnection,
                            database = database,
                            downloadUtil = downloadUtil.get(),
                            syncUtils = syncUtils,
                        )
                    }

                    SideEffect {
                        if (!contentReadyForDisplay) {
                            if (!PreferencesSnapshot.read(OnboardingCompletedKey, false)) {
                                launchArtVisible = false
                                launchArtCoversApp = false
                            }
                            contentReadyForDisplay = true
                            contentReadyAt = SystemClock.uptimeMillis()
                            if (launchArtVisible) com.shiny.music.ui.liquid.launch.LaunchArt.load(this@MainActivity)
                        }
                    }
                }

                if (launchArtVisible && splashLeaving) {
                    val art by com.shiny.music.ui.liquid.launch.LaunchArt.image.collectAsState()
                    art?.let { image ->
                        com.shiny.music.ui.liquid.launch.LaunchArtwork(
                            image = image,
                            onCoversApp = { launchArtCoversApp = it },
                            onFinished = ::finishLaunchArt,
                        )
                    }
                }
            }
        }
    }

    private fun finishLaunchArt() {
        if (!launchArtVisible) return
        launchArtCoversApp = false
        launchArtVisible = false
        com.shiny.music.ui.liquid.launch.LaunchArt.release()
        requestedDarkBars?.let(::setSystemBarAppearance)
    }

    @SuppressLint("UnusedMaterial3ScaffoldPaddingParameter")
    @OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
    @Composable
    private fun ShinyApp(
        playerConnection: PlayerConnection?,
        database: MusicDatabase,
        downloadUtil: DownloadUtil,
        syncUtils: SyncUtils,
    ) {
        val enableDynamicTheme by rememberPreference(DynamicThemeKey, defaultValue = false)
        val enableHighRefreshRate by rememberPreference(EnableHighRefreshRateKey, defaultValue = true)
        val context = LocalContext.current
        var showUpdateDialog by remember { androidx.compose.runtime.mutableStateOf(false) }
        var availableUpdateVersion by remember { androidx.compose.runtime.mutableStateOf("") }
        var availableUpdateChangelog by remember { androidx.compose.runtime.mutableStateOf<List<com.shiny.music.shinymusic.updater.ChangelogSection>>(emptyList()) }
        var availableUpdateDescription by remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
        var notice by remember { androidx.compose.runtime.mutableStateOf<com.shiny.music.shinymusic.updater.AppNotice?>(null) }

        LaunchedEffect(Unit) {
            if (getAutoUpdateCheckSetting(context) &&
                com.shiny.music.shinymusic.updater.claimStartupUpdateCheck(context)
            ) {

                delay(2000L)
                checkForUpdate(
                    context = context,
                    onSuccess = { latestVersion, isAvailable, changelog, _, _, description, _, _ ->
                        val currentVersion = BuildConfig.VERSION_NAME
                        Log.d("UpdateCheck", "Startup check success. Latest: $latestVersion, Current: $currentVersion, isAvailable: $isAvailable")
                        saveAvailableUpdate(context, latestVersion.takeIf { isAvailable })

                        if (isAvailable) {
                            availableUpdateVersion = latestVersion
                            availableUpdateChangelog = changelog
                            availableUpdateDescription = description
                            showUpdateDialog = true
                        }

                        if (isAvailable &&
                            getUpdateNotificationsSetting(context) &&
                            com.shiny.music.shinymusic.updater.shouldNotifyAboutUpdate(
                                latestVersion,
                                currentVersion,
                                com.shiny.music.shinymusic.updater.getLastNotifiedUpdate(context),
                            ) &&
                            UpdateNotificationHelper.showUpdateNotification(context, latestVersion)
                        ) {
                            com.shiny.music.shinymusic.updater.saveLastNotifiedUpdate(context, latestVersion)
                        }
                    },
                    onError = {
                        com.shiny.music.shinymusic.updater.retryStartupUpdateCheck(context)
                        Log.e("UpdateCheck", "Startup check failed")

                    }
                )
                notice = com.shiny.music.shinymusic.updater.newNotice(context)
                withContext(Dispatchers.IO) { com.shiny.music.shinymusic.updater.clearOldUpdateFiles(context) }
            }
        }

        LaunchedEffect(enableHighRefreshRate) {
            val window = this@MainActivity.window
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val layoutParams = window.attributes
                if (enableHighRefreshRate) {
                    layoutParams.preferredDisplayModeId = 0
                } else {
                    val modes = window.windowManager.defaultDisplay.supportedModes
                    val mode60 = modes.firstOrNull { kotlin.math.abs(it.refreshRate - 60f) < 1f }
                        ?: modes.minByOrNull { kotlin.math.abs(it.refreshRate - 60f) }

                    if (mode60 != null) {
                        layoutParams.preferredDisplayModeId = mode60.modeId
                    }
                }
                window.attributes = layoutParams
            } else {
                val params = window.attributes
                if (enableHighRefreshRate) {
                    params.preferredRefreshRate = 0f
                } else {
                    params.preferredRefreshRate = 60f
                }
                window.attributes = params
            }
        }

        val useDarkTheme = true

        LaunchedEffect(useDarkTheme) {
            setSystemBarAppearance(useDarkTheme)
        }

        val pureBlackEnabled by rememberPreference(PureBlackKey, defaultValue = false)
        val themeLook = com.shiny.music.ui.liquid.customize.CustomizeLook.themeLook
        val pureBlack = themeLook?.amoled ?: (pureBlackEnabled && useDarkTheme)

        val (selectedThemeColorInt) = rememberPreference(SelectedThemeColorKey, defaultValue = DefaultThemeColor.toArgb())
        val selectedThemeColor = Color(selectedThemeColorInt)

        var themeColor by rememberSaveable(stateSaver = ColorSaver) {
            mutableStateOf(selectedThemeColor)
        }

        LaunchedEffect(selectedThemeColor) {
            if (!enableDynamicTheme) {
                themeColor = selectedThemeColor
            }
        }

        LaunchedEffect(playerConnection, enableDynamicTheme, selectedThemeColor) {
            val playerConnection = playerConnection
            if (!enableDynamicTheme || playerConnection == null) {
                themeColor = selectedThemeColor
                return@LaunchedEffect
            }

            playerConnection.service.currentMediaMetadata
                .map { it?.thumbnailUrl }
                .distinctUntilChanged()
                .collectLatest { url ->
                    themeColor = url?.let { ArtworkAccent.of(this@MainActivity, it) } ?: DefaultThemeColor
                }
        }

        val (enableHaptics) = rememberPreference(com.shiny.music.constants.EnableHapticsKey, defaultValue = false)
        val view = LocalView.current
        var lastScrollHapticTime by remember { mutableStateOf(0L) }

        ShinyTheme(
            darkTheme = useDarkTheme,
            pureBlack = pureBlack,
            themeColor = themeColor,
            look = themeLook,
        ) {

        val windowSurface = if (pureBlack) Color.Black else MaterialTheme.colorScheme.surface
        SideEffect {
            if (!contentReadyForDisplay) {
                window.setBackgroundDrawable(ColorDrawable(windowSurface.toArgb()))

                setSystemBarAppearance(useDarkTheme)
            }
        }

        if (showUpdateDialog) {
            com.shiny.music.ui.liquid.UpdateSheet(
                version = availableUpdateVersion,
                description = availableUpdateDescription,
                changelog = availableUpdateChangelog,
                onDismiss = { showUpdateDialog = false }
            )
        }

        notice?.takeUnless { showUpdateDialog }?.let { shown ->
            com.shiny.music.ui.liquid.LiquidAlert(
                title = shown.title,
                message = shown.text,
                confirmLabel = shown.button,
                dismissLabel = stringResource(R.string.close),
                onConfirm = {
                    runCatching { startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(shown.link))) }
                },
                onDismiss = {
                    com.shiny.music.shinymusic.updater.markNoticeSeen(context, shown)
                    notice = null
                },
            )
        }

        com.shiny.music.export.AudioExportHost()
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .background(if (pureBlack) Color.Black else MaterialTheme.colorScheme.surface)
                    .pointerInput(enableHaptics) {
                        if (enableHaptics) {
                            awaitPointerEventScope {
                                var pointerDown = false
                                var moved = false
                                while (true) {
                                    val event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                                    if (event.changes.any { it.changedToDown() }) {
                                        pointerDown = true
                                        moved = false
                                    }
                                    val hasMovement = event.changes.any { it.pressed && it.positionChange() != Offset.Zero }
                                    if (hasMovement) moved = true
                                    val isVerticalScroll = event.changes.any {
                                        val delta = it.positionChange()
                                        it.pressed && delta != Offset.Zero && kotlin.math.abs(delta.y) > kotlin.math.abs(delta.x)
                                    }
                                    if (isVerticalScroll) {
                                        val currentTime = System.currentTimeMillis()
                                        if (currentTime - lastScrollHapticTime > 100) {
                                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                            lastScrollHapticTime = currentTime
                                        }
                                    }
                                    if (pointerDown && event.changes.any { it.changedToUp() }) {
                                        if (!moved) view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                                        pointerDown = false
                                    }
                                }
                            }
                        }
                    }
            ) {
                val density = LocalDensity.current
                val configuration = LocalWindowInfo.current
                val windowsInsets = WindowInsets.systemBars
                val bottomInset = with(density) { windowsInsets.getBottom(density).toDp() }

                val navController = rememberNavController()
                val homeViewModel: HomeViewModel = hiltViewModel()
                val navBackStackEntry by navController.currentBackStackEntryAsState()
                SideEffect { com.shiny.music.utils.crashScreen = navBackStackEntry?.destination?.route }
                val (previousTab, setPreviousTab) = rememberSaveable { mutableStateOf("home") }

                val (listenTogetherInTopBar) = rememberPreference(ListenTogetherInTopBarKey, defaultValue = true)
                val navigationItems = remember(listenTogetherInTopBar) { 
                    if (listenTogetherInTopBar) {
                        Screens.MainScreens.filter { it != Screens.ListenTogether }
                    } else {
                        Screens.MainScreens
                    }
                }
                val defaultOpenTab = remember {
                    PreferencesSnapshot.readString(DefaultOpenTabKey)
                        .toEnum(defaultValue = NavigationTab.HOME)
                }
                val tabOpenedFromShortcut = remember {
                    when (intent?.action) {
                        ACTION_SEARCH -> NavigationTab.LIBRARY
                        ACTION_LIBRARY -> NavigationTab.SEARCH
                        else -> null
                    }
                }

                val (query, onQueryChange) = rememberSaveable(stateSaver = TextFieldValue.Saver) {
                    mutableStateOf(TextFieldValue())
                }

                val onSearch: (String) -> Unit = remember {
                    { searchQuery ->
                        if (searchQuery.isNotEmpty()) {
                            navController.navigate("search/${URLEncoder.encode(searchQuery, "UTF-8")}")

                            if (!PreferencesSnapshot.read(PauseSearchHistoryKey, false)) {
                                lifecycleScope.launch(Dispatchers.IO) {
                                    database.query {
                                        insert(SearchHistory(query = searchQuery))
                                    }
                                }
                            }
                        }
                    }
                }

                val currentRoute by remember {
                    derivedStateOf { navBackStackEntry?.destination?.route }
                }

                val inSearchScreen by remember {
                    derivedStateOf { currentRoute?.startsWith("search/") == true }
                }
                val navigationItemRoutes = remember(navigationItems) {
                    navigationItems.map { it.route }.toSet()
                }

                val shouldShowNavigationBar = remember(currentRoute, navigationItemRoutes) {
                    currentRoute == null ||
                        navigationItemRoutes.contains(currentRoute) ||
                        currentRoute!!.startsWith("search/") ||
                        currentRoute!!.startsWith("album/") ||
                        currentRoute!!.startsWith("online_playlist/") ||
                        currentRoute!!.startsWith("shared_playlist/") ||
                        currentRoute!!.startsWith("local_playlist/") ||
                        currentRoute!!.startsWith("artist/")
                }

                val isLandscape = configuration.containerDpSize.width > configuration.containerDpSize.height

                val showRail = isLandscape && !inSearchScreen && currentRoute != "ambient_mode" && currentRoute?.startsWith("recap/") != true
                val sides = WindowInsets.systemBars.union(WindowInsets.displayCutout).asPaddingValues()
                val sideInset = if (isLandscape) sides.calculateEndPadding(androidx.compose.ui.unit.LayoutDirection.Ltr) else 0.dp
                val railSpace = when {
                    !isLandscape -> 0.dp
                    showRail -> sides.calculateStartPadding(androidx.compose.ui.unit.LayoutDirection.Ltr) + com.shiny.music.ui.liquid.shell.RailWidth
                    else -> sides.calculateStartPadding(androidx.compose.ui.unit.LayoutDirection.Ltr)
                }

                val (useFloatingNavBar) = rememberPreference(UseFloatingNavBarKey, defaultValue = true)

                val playerBottomSheetState = rememberBottomSheetState(
                    dismissedBound = 0.dp,

                    collapsedBound = 0.dp,
                    expandedBound = maxHeight,
                )

                val playerExpansionState = rememberPlayerExpansionState(playerBottomSheetState)

                val liveMediaMetadata by (playerConnection?.mediaMetadata?.collectAsState()
                    ?: remember { mutableStateOf(null) })
                val hasMedia = liveMediaMetadata != null
                val showLiquidTabs = shouldShowNavigationBar && !showRail
                val routePath = currentRoute?.substringBefore('?')
                val chromeHidden = routePath == "update" ||
                    currentRoute == "together/chat" ||
                    currentRoute == "login" ||
                    currentRoute == "ambient_mode" ||
                    currentRoute?.startsWith("recap/") == true ||
                    currentRoute == "uptime" ||
                    currentRoute == "recognition"
                val inSettings = when (routePath?.substringBefore('/')) {
                    "settings", "hub", "account", "friends", "login", "uptime", "update" -> true
                    else -> false
                }
                val showLiquidAccessory = hasMedia && !chromeHidden && !inSettings
                val liquidChromeState = rememberLiquidChromeState(currentRoute, showLiquidTabs && showLiquidAccessory)
                val liquidSwipeRoutes = remember {
                    listOf(Screens.Home.route, Screens.Explore.route, Screens.Library.route)
                }
                val liquidSwipeIndex = liquidSwipeRoutes.indexOf(currentRoute).takeIf { it >= 0 }
                val liquidSwipeState = rememberLiquidTabSwipeState(liquidSwipeRoutes.size)
                val heldPagerIndex = remember { intArrayOf(0) }

                val liquidBottomInset = bottomInset + LiquidChromeBottomMargin +
                    chromeReservedHeight(showLiquidTabs, showLiquidAccessory)

                val playerAwareWindowInsets = remember(liquidBottomInset) {
                    windowsInsets
                        .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)
                        .add(WindowInsets(top = AppBarHeight, bottom = liquidBottomInset))
                }

                val topAppBarScrollBehavior = appBarScrollBehavior(
                    canScroll = {
                        !inSearchScreen &&
                            (playerBottomSheetState.isCollapsed || playerBottomSheetState.isDismissed)
                    },
                )

                LaunchedEffect(navBackStackEntry) {
                    if (inSearchScreen) {
                        val searchQuery = withContext(Dispatchers.IO) {
                            val rawQuery = navBackStackEntry?.arguments?.getString("query")!!
                            try {
                                URLDecoder.decode(rawQuery, "UTF-8")
                            } catch (e: IllegalArgumentException) {
                                rawQuery
                            }
                        }
                        onQueryChange(
                            TextFieldValue(
                                searchQuery,
                                TextRange(searchQuery.length)
                            )
                        )
                    } else if (navigationItems.fastAny { it.route == navBackStackEntry?.destination?.route }) {
                        onQueryChange(TextFieldValue())
                    }

                    if (navigationItems.fastAny { it.route == navBackStackEntry?.destination?.route }) {
                        if (navigationItems.fastAny { it.route == previousTab }) {
                            topAppBarScrollBehavior.state.resetHeightOffset()
                        }
                    }

                    topAppBarScrollBehavior.state.resetHeightOffset()

                    navController.currentBackStackEntry?.destination?.route?.let {
                        setPreviousTab(it)
                    }
                }

                LaunchedEffect(playerConnection) {
                    val player = playerConnection?.player ?: return@LaunchedEffect
                    if (player.currentMediaItem == null) {
                        if (!playerBottomSheetState.isDismissed) {
                            playerBottomSheetState.dismiss()
                        }
                    } else {
                        if (playerBottomSheetState.isDismissed) {
                            playerBottomSheetState.collapseSoft()
                        }
                    }
                }

                DisposableEffect(playerConnection, playerBottomSheetState) {
                    val player = playerConnection?.player ?: return@DisposableEffect onDispose { }
                    val listener = object : Player.Listener {
                        override fun onMediaItemTransition(
                            mediaItem: MediaItem?,
                            reason: Int,
                        ) {
                            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED &&
                                mediaItem != null &&
                                playerBottomSheetState.isDismissed
                            ) {
                                playerBottomSheetState.collapseSoft()
                            }
                        }
                    }
                    player.addListener(listener)
                    onDispose {
                        player.removeListener(listener)
                    }
                }

                val coroutineScope = rememberCoroutineScope()
                var sharedSong: SongItem? by remember {
                    mutableStateOf(null)
                }
                val snackbarHostState = remember { SnackbarHostState() }

                val audioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    android.Manifest.permission.READ_MEDIA_AUDIO
                } else {
                    android.Manifest.permission.READ_EXTERNAL_STORAGE
                }
                var audioAccessRefused by remember { mutableStateOf(false) }
                val audioAccessLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                    androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
                ) { granted ->
                    if (granted) {

                        playerConnection?.player?.let { player ->
                            player.prepare()
                            player.play()
                        }
                        refreshLocalLibrary()
                    } else {

                        audioAccessRefused = true
                    }
                }
                if (audioAccessRefused) {
                    com.shiny.music.ui.liquid.LiquidAlert(
                        title = stringResource(R.string.audio_access_title),
                        message = stringResource(R.string.playback_needs_audio_access),
                        confirmLabel = stringResource(R.string.settings),
                        onConfirm = {
                            runCatching {
                                startActivity(
                                    Intent(
                                        android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                        android.net.Uri.fromParts("package", packageName, null),
                                    )
                                )
                            }
                        },
                        onDismiss = { audioAccessRefused = false },
                    )
                }

                LaunchedEffect(snackbarHostState) {
                    com.shiny.music.utils.PlaybackHealth.notices.collect { notice ->
                        if (notice.needsAudioAccess) {

                            lifecycle.withResumed { audioAccessLauncher.launch(audioPermission) }
                            return@collect
                        }
                        val title = notice.title?.takeIf { it.isNotBlank() }
                            ?: getString(R.string.playback_failed_untitled)
                        val message = getString(
                            when {
                                notice.unavailable && notice.skipped -> R.string.playback_unavailable_skipped
                                notice.unavailable -> R.string.playback_unavailable_stopped
                                notice.skipped -> R.string.playback_failed_skipped
                                else -> R.string.playback_failed_stopped
                            },
                            title,
                        )

                        android.widget.Toast.makeText(this@MainActivity, message, android.widget.Toast.LENGTH_LONG).show()
                    }
                }

                val (onboardingCompleted, setOnboardingCompleted) = rememberPreference(OnboardingCompletedKey, false)

                val firstListen = hiltViewModel<com.shiny.music.ui.liquid.screens.LiquidOnboardingViewModel>()
                LaunchedEffect(onboardingCompleted, playerConnection) {
                    if (Build.VERSION.SDK_INT < 33 || !onboardingCompleted) return@LaunchedEffect
                    val connection = playerConnection ?: return@LaunchedEffect
                    if (ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return@LaunchedEffect
                    val prefs = getSharedPreferences("playback_prompt", MODE_PRIVATE)
                    if (prefs.getBoolean("asked", false)) return@LaunchedEffect
                    connection.isPlaying.first { it }
                    if (lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) {
                        prefs.edit().putBoolean("asked", true).apply()
                        ActivityCompat.requestPermissions(this@MainActivity, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1000)
                    }
                }

                var launchIntentHandled by rememberSaveable { mutableStateOf(false) }
                LaunchedEffect(Unit) {
                    if (launchIntentHandled) return@LaunchedEffect
                    launchIntentHandled = true

                    val queued = pendingIntent
                    if (queued != null) {
                        pendingIntent = null
                        handleLaunchIntent(queued, navController)
                    } else if (intent != null && (intent.action == Intent.ACTION_VIEW || intent.action == Intent.ACTION_SEND)) {
                        handleDeepLinkIntent(intent, navController)
                    } else if (intent != null && intent.action == ACTION_OPEN_UPDATE) {
                        handleUpdateIntent(intent, navController)
                    } else if (intent != null && intent.action == ACTION_LOCK_SCREEN) {
                        handleLockScreenIntent(intent, navController)
                    } else if (intent != null && intent.action == ACTION_RECOGNITION) {
                        handleRecognitionIntent(intent, navController)
                    } else if (intent != null && intent.action == android.provider.MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH) {
                        handleAssistantSearchIntent(intent, navController)
                    }
                }

                DisposableEffect(Unit) {
                    val listener = Consumer<Intent> { intent ->
                        handleLaunchIntent(intent, navController)
                    }

                    addOnNewIntentListener(listener)
                    newIntentListenerRegistered = true
                    onDispose {
                        newIntentListenerRegistered = false
                        removeOnNewIntentListener(listener)
                    }
                }

                val (glassPreference) = rememberPreference(LiquidGlassGlobalEnabledKey, defaultValue = true)
                val liquidGlassGlobalEnabled = glassPreference && !com.shiny.music.ui.liquid.customize.CustomizeLook.themeIsSolid
                val glassEffectConfig = remember(liquidGlassGlobalEnabled, useFloatingNavBar) {
                    GlassEffectConfig(
                        globalEnabled = liquidGlassGlobalEnabled && useFloatingNavBar,
                        glassAvailable = liquidGlassGlobalEnabled,
                    )
                }

                val baseBg = if (pureBlack) Color.Black else MaterialTheme.colorScheme.background
                val appBackdrop = rememberLayerBackdrop {
                    drawRect(baseBg)
                    drawContent()
                }

                CompositionLocalProvider(
                    com.shiny.music.ui.liquid.LocalOffline provides offlineAvailability.state.collectAsStateWithLifecycle().value,
                    com.shiny.music.ui.liquid.screens.LocalFirstListen provides firstListen,
                    com.shiny.music.ui.liquid.screens.LocalSearchPreview provides remember { com.shiny.music.ui.liquid.screens.SearchPreview() },
                    com.shiny.music.ui.liquid.screens.LocalRecentArt provides remember { androidx.compose.runtime.mutableStateMapOf<String, Pair<String?, Boolean>>() },
                    LocalMenuState provides remember { com.shiny.music.ui.component.MenuState() },
                    LocalBottomSheetPageState provides remember { com.shiny.music.ui.component.BottomSheetPageState() },
                    LocalDatabase provides database,
                    LocalIntelligence provides intelligence,
                    LocalContentColor provides if (pureBlack) Color.White else contentColorFor(MaterialTheme.colorScheme.surface),
                    LocalPlayerConnection provides playerConnection,
                    LocalPlayerAwareWindowInsets provides playerAwareWindowInsets,
                    LocalDownloadUtil provides downloadUtil,
                    LocalShimmerTheme provides getShimmerTheme(),
                    LocalSyncUtils provides syncUtils,
                    com.shiny.music.ui.liquid.together.LocalTogether provides together,
                    LocalGlassEffectConfig provides glassEffectConfig,
                    LocalAppBackdrop provides appBackdrop,
                    LocalPlayerExpansion provides playerExpansionState,
                    com.shiny.music.ui.liquid.screens.LocalSearchFlight provides remember { com.shiny.music.ui.liquid.screens.SearchFlight() },
                    LocalLiquidBottomInset provides liquidBottomInset,
                ) {

                    val songMenu = LocalMenuState.current
                    val menuBackdrop = rememberLayerBackdrop()
                    val underMenu = if (songMenu.floating) Modifier.layerBackdrop(menuBackdrop)
                        .then(Modifier.clearAndSetSemantics { }) else Modifier
                    SharedTransitionLayout(modifier = Modifier.fillMaxSize()
                        .songMenuAnchor(songMenu).then(underMenu)) {
                        CompositionLocalProvider(
                            LocalSharedTransitionScope provides this,
                        ) {
                            val onNavItemClick: (Screens, Boolean) -> Unit = remember(navController, coroutineScope, topAppBarScrollBehavior, playerBottomSheetState) {
                                { screen: Screens, isSelected: Boolean ->
                                    if (playerBottomSheetState.isExpanded) {
                                        playerBottomSheetState.collapseSoft()
                                    }

                                    if (isSelected) {
                                        navController.currentBackStackEntry?.savedStateHandle?.set("scrollToTop", true)
                                        coroutineScope.launch {
                                            topAppBarScrollBehavior.state.resetHeightOffset()
                                        }
                                    } else {
                                        navController.openTab(screen.route)
                                    }
                                }
                            }
                            val liquidPagerInstant = !com.shiny.music.ui.liquid.artworkMotion()
                            val commitLiquidPage: (Int) -> Unit = remember(onNavItemClick, enableHaptics) {
                                { target ->
                                    val screen = when (target) {
                                        0 -> Screens.Home
                                        1 -> Screens.Explore
                                        else -> Screens.Library
                                    }
                                    onNavItemClick(screen, false)
                                    if (enableHaptics) {
                                        view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                                    }
                                }
                            }

                            var lastTabRoute by rememberSaveable { mutableStateOf(Screens.Home.route) }
                            val matchedRoute = navigationItems.firstOrNull { screen ->
                                currentRoute == screen.route
                            }?.route ?: if (currentRoute?.startsWith("search/") == true) Screens.Search.route else null
                            LaunchedEffect(matchedRoute) {
                                if (matchedRoute != null) lastTabRoute = matchedRoute
                            }

                            Scaffold(
                                snackbarHost = { SnackbarHost(snackbarHostState) },

                                topBar = {},
                                bottomBar = {
                                    if (!chromeHidden) {
                                        Box(Modifier.fillMaxWidth()) {
                                            val tabScreens = remember(navigationItems) {
                                                navigationItems.filter { it != Screens.Search }
                                            }
                                            val tabLabels = tabScreens.map { stringResource(it.titleId) }
                                            val liquidTabs = remember(tabScreens, tabLabels) {
                                                tabScreens.mapIndexed { index, screen ->
                                                    LiquidTab(screen.route, tabLabels[index], liquidTabIcon(screen))
                                                }
                                            }

                                            val indicatorDragEnabled = liquidSwipeIndex != null && tabScreens.map { it.route } == liquidSwipeRoutes
                                            val indicatorDragStart = if (indicatorDragEnabled) remember(liquidSwipeState, liquidSwipeIndex) {
                                                { liquidSwipeState.beginDragImmediately(liquidSwipeIndex) }
                                            } else null
                                            val indicatorDragDelta = if (indicatorDragEnabled) remember(liquidSwipeState) {
                                                { delta: Float, tabWidth: Float ->
                                                    coroutineScope.launch { liquidSwipeState.dragBy(delta, tabWidth) }
                                                    Unit
                                                }
                                            } else null
                                            val indicatorDragEnd = if (indicatorDragEnabled) remember(liquidSwipeState, liquidPagerInstant, commitLiquidPage) {
                                                { velocity: Float ->
                                                    coroutineScope.launch {
                                                        liquidSwipeState.settle(velocity, liquidPagerInstant, commitLiquidPage)
                                                    }
                                                    Unit
                                                }
                                            } else null
                                            val indicatorDragCancel = if (indicatorDragEnabled) remember(liquidSwipeState, liquidPagerInstant) {
                                                {
                                                    coroutineScope.launch { liquidSwipeState.cancel(liquidPagerInstant) }
                                                    Unit
                                                }
                                            } else null
                                            LiquidTabBar(
                                                tabs = liquidTabs,
                                                selectedRoute = matchedRoute ?: lastTabRoute,
                                                searchRoute = if (navigationItems.contains(Screens.Search)) Screens.Search.route else null,
                                                indicatorProgress = if (liquidSwipeIndex != null && tabScreens.map { it.route } == liquidSwipeRoutes) {
                                                    { liquidSwipeState.progress }
                                                } else null,
                                                indicatorDragStart = indicatorDragStart,
                                                indicatorDragDelta = indicatorDragDelta,
                                                indicatorDragEnd = indicatorDragEnd,
                                                indicatorDragCancel = indicatorDragCancel,
                                                onTabClick = { tab, reselect ->
                                                    tabScreens.firstOrNull { it.route == tab.route }?.let { onNavItemClick(it, reselect && matchedRoute != null) }
                                                },
                                                onSearchClick = { reselect -> onNavItemClick(Screens.Search, reselect && matchedRoute != null) },
                                                backdrop = appBackdrop,
                                                chromeState = liquidChromeState,
                                                showTabs = showLiquidTabs,
                                                showAccessory = showLiquidAccessory,
                                                onAccessoryClick = { playerBottomSheetState.expandSoft() },
                                                modifier = Modifier
                                                    .align(Alignment.BottomCenter)
                                                    .padding(start = railSpace, end = sideInset)
                                                    .padding(horizontal = 14.dp)
                                                    .padding(bottom = bottomInset + LiquidChromeBottomMargin)
                                                    .graphicsLayer {

                                                        val p = playerBottomSheetState.progress.coerceIn(0f, 1f)
                                                        translationY = p * (size.height + (bottomInset + LiquidChromeBottomMargin).toPx())
                                                        alpha = (1f - p * 1.6f).coerceIn(0f, 1f)
                                                    },
                                            )

                                            LiquidPlayerSheet(
                                                state = playerBottomSheetState,
                                                navController = navController,
                                            )
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxSize()
                                    .nestedScroll(topAppBarScrollBehavior.nestedScrollConnection)
                                    .nestedScroll(liquidChromeState.nestedScrollConnection)
                            ) {

                                val pageCovered = remember(playerBottomSheetState, playerConnection) {
                                    derivedStateOf { playerConnection != null && playerBottomSheetState.isExpanded }
                                }
                                CompositionLocalProvider(LocalPageCovered provides pageCovered) {
                                    Row(
                                        Modifier
                                            .fillMaxSize()
                                            .graphicsLayer {

                                                alpha = if (playerConnection != null && playerBottomSheetState.isExpanded) 0f else 1f
                                            }
                                    ) {
                                        val onRailItemClick: (Screens, Boolean) -> Unit = remember(navController, coroutineScope, topAppBarScrollBehavior, playerBottomSheetState) {
                                            { screen: Screens, isSelected: Boolean ->
                                                if (playerBottomSheetState.isExpanded) {
                                                    playerBottomSheetState.collapseSoft()
                                                }

                                                if (isSelected) {
                                                    navController.currentBackStackEntry?.savedStateHandle?.set("scrollToTop", true)
                                                    coroutineScope.launch {
                                                        topAppBarScrollBehavior.state.resetHeightOffset()
                                                    }
                                                } else {
                                                    navController.openTab(screen.route, atRoot = true)
                                                }
                                            }
                                        }

                                        val onRailSearchLongClick: () -> Unit = remember(navController) {
                                            {
                                                navController.navigate("recognition") {
                                                    launchSingleTop = true
                                                }
                                            }
                                        }

                                        if (showRail && routePath != "update") {
                                            LiquidRail(
                                                items = navigationItems,
                                                currentRoute = currentRoute,
                                                highlighted = matchedRoute ?: lastTabRoute,
                                                onItemClick = onRailItemClick,
                                                onSearchLongClick = onRailSearchLongClick,
                                            )
                                        }
                                        Box(Modifier.weight(1f)) {

                                            // Keep tab state alive while a detail destination owns the screen.
                                            val tabStates = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
                                            val pageTransitions = if (com.shiny.music.ui.liquid.artworkMotion())
                                                LocalShinyAppearance.current.transitions else PageTransitions.Instant
                                            val rootModifier = Modifier
                                                .fillMaxSize()
                                                .layerBackdrop(appBackdrop)
                                                .nestedScroll(topAppBarScrollBehavior.nestedScrollConnection)
                                            liquidSwipeIndex?.let { heldPagerIndex[0] = it }
                                            AnimatedContent(
                                                targetState = liquidSwipeIndex != null && !showRail,
                                                transitionSpec = {
                                                    if (targetState) {
                                                        LiquidNav.returnToTabs(pageTransitions)
                                                    } else {
                                                        LiquidNav.leaveTabs(pageTransitions, currentRoute in navigationItemRoutes)
                                                    }
                                                },
                                                modifier = rootModifier,
                                                label = "tabsOrPages",
                                            ) { pagerShown ->
                                                if (pagerShown) {
                                                    val returning = pageTransitions != PageTransitions.Instant &&
                                                        transition.currentState != EnterExitState.Visible
                                                    if (!returning) LiquidTopLevelPager(
                                                        navController = navController,
                                                        homeViewModel = homeViewModel,
                                                        selectedIndex = liquidSwipeIndex ?: heldPagerIndex[0],
                                                        swipeState = liquidSwipeState,
                                                        stateHolder = tabStates,
                                                        onPageCommitted = commitLiquidPage,
                                                        modifier = Modifier.fillMaxSize(),
                                                    )
                                                } else {
                                                    NavHost(
                                                        navController = navController,
                                                        startDestination = when (tabOpenedFromShortcut ?: defaultOpenTab) {
                                                            NavigationTab.HOME -> Screens.Home
                                                            NavigationTab.LIBRARY -> Screens.Library
                                                            else -> Screens.Home
                                                        }.route,

                                                        enterTransition = {
                                                            LiquidNav.enter(pageTransitions, isTabSwitch(initialState.destination.route, targetState.destination.route, navigationItems))
                                                        },
                                                        exitTransition = {
                                                            LiquidNav.exit(pageTransitions, isTabSwitch(initialState.destination.route, targetState.destination.route, navigationItems))
                                                        },
                                                        popEnterTransition = {
                                                            LiquidNav.popEnter(pageTransitions, isTabSwitch(initialState.destination.route, targetState.destination.route, navigationItems))
                                                        },
                                                        popExitTransition = {
                                                            LiquidNav.popExit(pageTransitions, isTabSwitch(initialState.destination.route, targetState.destination.route, navigationItems))
                                                        },
                                                        modifier = Modifier.fillMaxSize(),
                                                    ) {
                                                        navigationBuilder(
                                                            navController = navController,
                                                            scrollBehavior = topAppBarScrollBehavior,
                                                            activity = this@MainActivity,
                                                            snackbarHostState = snackbarHostState
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    PlayerArtworkFlight()
                    com.shiny.music.ui.liquid.screens.SearchFlightOverlay()
                    com.shiny.music.ui.liquid.screens.CoverFlights(navController)

                    if (songMenu.floating) {
                        FloatingSongSurface(songMenu, menuBackdrop)
                    }
                    com.shiny.music.ui.liquid.sessions.SessionNotices()
                    BottomSheetMenu(
                        state = LocalMenuState.current,
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )

                    BottomSheetPage(
                        state = LocalBottomSheetPageState.current,
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )

                    com.shiny.music.export.RingtoneStudioHost()

                    com.shiny.music.ui.liquid.together.TogetherNotices(together)

                    sharedSong?.let { song ->
                        playerConnection?.let {
                            Dialog(
                                onDismissRequest = { sharedSong = null },
                                properties = DialogProperties(usePlatformDefaultWidth = false),
                            ) {
                                Surface(
                                    modifier = Modifier.padding(24.dp),
                                    shape = RoundedCornerShape(16.dp),
                                    color = AlertDialogDefaults.containerColor,
                                    tonalElevation = AlertDialogDefaults.TonalElevation,
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        YouTubeSongMenu(
                                            song = song,
                                            navController = navController,
                                            onDismiss = { sharedSong = null },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    AnimatedVisibility(
                        visible = !onboardingCompleted,
                        enter = androidx.compose.animation.EnterTransition.None,
                        exit = fadeOut(androidx.compose.animation.core.tween(320)),
                    ) {
                        com.shiny.music.ui.liquid.screens.LiquidOnboarding(
                            viewModel = firstListen,
                            onFinish = {
                                setOnboardingCompleted(true)
                            }
                        )
                    }
                }
            }
        }
    }

    private fun handleLaunchIntent(intent: Intent, navController: NavHostController) {
        when {
            intent.action == ACTION_OPEN_UPDATE -> handleUpdateIntent(intent, navController)
            intent.action == ACTION_LOCK_SCREEN -> handleLockScreenIntent(intent, navController)
            intent.action == Intent.ACTION_VIEW || intent.action == Intent.ACTION_SEND -> handleDeepLinkIntent(intent, navController)
            intent.action == ACTION_RECOGNITION -> handleRecognitionIntent(intent, navController)
            intent.action == android.provider.MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH -> handleAssistantSearchIntent(intent, navController)
        }
    }

    private fun handleLockScreenIntent(intent: Intent, navController: NavHostController) {
        intent.action = null
        navController.navigate("settings/lockscreen") { launchSingleTop = true }
    }

    private fun handleUpdateIntent(intent: Intent, navController: NavHostController) {
        if (intent.action != ACTION_OPEN_UPDATE) return
        intent.action = null
        navController.navigate("update?check=true") {
            launchSingleTop = true
        }
    }

    private fun scheduleLocalLibraryCheck() {
        if (localLibraryChecked) return
        localLibraryChecked = true
        lifecycleScope.launch(Dispatchers.IO) {
            delay(LOCAL_LIBRARY_CHECK_DELAY_MS)
            val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                android.Manifest.permission.READ_MEDIA_AUDIO
            } else {
                android.Manifest.permission.READ_EXTERNAL_STORAGE
            }
            if (ContextCompat.checkSelfPermission(this@MainActivity, permission) != PackageManager.PERMISSION_GRANTED) return@launch
            if (database.localSongIds().isEmpty()) return@launch
            while (!com.shiny.music.utils.PreferencesSnapshot.isLoaded) delay(250)
            runCatching {
                val scanner = localSongScanner.get()
                val config = com.shiny.music.localmedia.currentLocalScanConfig()
                if (scanner.needsScan(config)) scanner.scanDevice(config, automatic = true)
            }.onFailure { Timber.tag("LocalLibrary").w(it, "Background library check failed") }
        }
    }

    private fun refreshLocalLibrary() {
        lifecycleScope.launch(Dispatchers.IO) {
            runCatching {
                val scanner = localSongScanner.get()
                val config = com.shiny.music.localmedia.currentLocalScanConfig()
                if (scanner.needsScan(config)) scanner.scanDevice(config, automatic = true)
            }.onFailure { Timber.tag("LocalLibrary").w(it, "Library refresh failed") }
        }
    }

    private fun handleDeepLinkIntent(intent: Intent, navController: NavHostController) {
        val sharedText = intent.extras?.getString(Intent.EXTRA_TEXT)
        var uri = intent.data
        if (uri == null) {
            val extraText = intent.extras?.getString(Intent.EXTRA_TEXT)
            if (extraText != null) {
                val urlRegex = "(https?://[^\\s]+)".toRegex()
                val match = urlRegex.find(extraText)
                if (match != null) {
                    uri = match.value.toUri()
                }
            }
        }
        if (uri == null) return

        if (uri.scheme == "shinymusic" && uri.host.equals("together", ignoreCase = true)) {
            intent.data = null
            navController.navigate("together")
            return
        }

        if (uri.scheme == "shinymusic" && uri.host != null && !uri.host.equals("listen", ignoreCase = true)) {
            uri = uri.buildUpon()
                .scheme("https")
                .authority(com.shiny.music.social.ShinyLinks.WEB_HOST)
                .path("/${uri.host}${uri.path.orEmpty()}")
                .build()
        }

        intent.data = null
        intent.removeExtra(Intent.EXTRA_TEXT)
        val coroutineScope = lifecycle.coroutineScope

        val listenCode = uri.getQueryParameter("code")
            ?: uri.getQueryParameter("room")
            ?: uri.pathSegments.getOrNull(1)
        val isListenLink = uri.pathSegments.firstOrNull() == "listen" ||
            uri.pathSegments.firstOrNull() == "j" ||
            uri.host?.equals("listen", ignoreCase = true) == true
        if (!listenCode.isNullOrBlank() && isListenLink) {
            together.join(listenCode)
            navController.navigate("together")
            return
        }

        val sharedHost = uri.host.orEmpty().lowercase()
        if (sharedHost.contains("amazon.") || sharedHost.startsWith("amzn.") || sharedHost == "music.apple.com") {
            sharedSongQuery(sharedText)?.let { query ->
                navController.navigate("search/${URLEncoder.encode(query, "UTF-8")}")
            }
            return
        }

        fun String?.linkId(): String? = this?.trim()?.takeIf { LinkIdPattern.matches(it) && !it.equals("null", ignoreCase = true) }
        fun open(route: String) {
            runCatching { navController.navigate(route) }.onFailure { reportException(it) }
        }

        when (val path = uri.pathSegments.firstOrNull()) {
            "playlist" -> uri.getQueryParameter("list").linkId()?.let { playlistId ->
                if (playlistId.startsWith("OLAK5uy_")) {
                    coroutineScope.launch(Dispatchers.IO) {
                        YouTube.albumSongs(playlistId).onSuccess { songs ->
                            songs.firstOrNull()?.album?.id.linkId()?.let { browseId ->
                                withContext(Dispatchers.Main) {
                                    open("album/$browseId")
                                }
                            }
                        }.onFailure { reportException(it) }
                    }
                } else {
                    open("online_playlist/$playlistId")
                }
            }

            "p" -> uri.pathSegments.getOrNull(1).linkId()?.let { shareId ->
                open("shared_playlist/$shareId")
            }

            "browse" -> uri.lastPathSegment.linkId()?.let { browseId ->
                open("album/$browseId")
            }

            "u" -> uri.pathSegments.getOrNull(1)?.let { username ->
                open("friends?add=${android.net.Uri.encode(username)}")
            }

            "channel", "c" -> uri.lastPathSegment.linkId()?.let { artistId ->
                open("artist/$artistId")
            }

            "search" -> {
                uri.getQueryParameter("q")?.let {
                    open("search/${URLEncoder.encode(it, "UTF-8")}")
                }
            }

            else -> {
                val videoId = when {
                    path == "watch" -> uri.getQueryParameter("v")
                    uri.host == "youtu.be" || uri.host == "share.shinymusic.in" -> uri.pathSegments.firstOrNull()
                    else -> null
                }.linkId()

                val playlistId = uri.getQueryParameter("list").linkId()

                val startPositionMs = uri.getQueryParameter("t")?.removeSuffix("s")?.toLongOrNull()
                    ?.takeIf { it > 0L }?.times(1000L) ?: 0L

                if (videoId != null) {
                    com.shiny.music.playback.PlaybackPrewarm.touched(null)
                    coroutineScope.launch(Dispatchers.IO) {
                        YouTube.queue(listOf(videoId), playlistId).onSuccess { queue ->
                            withContext(Dispatchers.Main) {
                                var attempts = 0
                                while (playerConnection == null && attempts < 20) {
                                    delay(100)
                                    attempts++
                                }
                                playerConnection?.playQueue(
                                    YouTubeQueue(
                                        WatchEndpoint(videoId = queue.firstOrNull()?.id, playlistId = playlistId),
                                        queue.firstOrNull()?.toMediaMetadata()
                                    ),
                                    startPositionMs = startPositionMs,
                                )
                            }
                        }.onFailure {
                            reportException(it)
                        }
                    }
                } else if (playlistId != null) {
                    coroutineScope.launch(Dispatchers.IO) {
                        YouTube.queue(null, playlistId).onSuccess { queue ->
                            val firstItem = queue.firstOrNull()
                            withContext(Dispatchers.Main) {
                                var attempts = 0
                                while (playerConnection == null && attempts < 20) {
                                    delay(100)
                                    attempts++
                                }
                                playerConnection?.playQueue(
                                    YouTubeQueue(
                                        WatchEndpoint(videoId = firstItem?.id, playlistId = playlistId),
                                        firstItem?.toMediaMetadata()
                                    )
                                )
                            }
                        }.onFailure {
                            reportException(it)
                        }
                    }
                }
            }
        }
    }

    private fun sharedSongQuery(text: String?): String? {
        val cleaned = text.orEmpty()
            .replace(Regex("""https?://\S+"""), " ")
            .replace(Regex("""(?i)\bon (amazon|apple) music\b"""), " ")
            .replace(Regex("""(?i)^\s*(check out|listen to|i'm listening to|i am listening to|listening to)\s+"""), "")
            .replace(Regex("""[“”"«»]"""), " ")
            .replace(Regex("""(?i)\s+by\s+"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim(' ', '.', '!', ':', '-', '–')
        return cleaned.takeIf { it.length >= 2 }
    }

    @SuppressLint("ObsoleteSdkInt")
    private fun setSystemBarAppearance(isDark: Boolean) {
        requestedDarkBars = isDark
        WindowCompat.getInsetsController(window, window.decorView.rootView).apply {

            isAppearanceLightStatusBars = if (launchArtVisible) true else !isDark
            isAppearanceLightNavigationBars = if (launchArtVisible) false else !isDark
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            window.statusBarColor = (if (isDark) Color.Transparent else Color.Black.copy(alpha = 0.2f)).toArgb()
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            window.navigationBarColor = (if (isDark) Color.Transparent else Color.Black.copy(alpha = 0.2f)).toArgb()
        }
    }
    private fun handleRecognitionIntent(
        intent: Intent,
        navController: NavHostController,
    ) {
        if (intent.action != ACTION_RECOGNITION) return
        val autoStart = intent.getBooleanExtra(EXTRA_AUTO_START_RECOGNITION, false)

        intent.removeExtra(EXTRA_AUTO_START_RECOGNITION)
        navController.navigate(if (autoStart) "recognition?autoStart=true" else "recognition") {
            launchSingleTop = true
        }
    }

    private fun handleAssistantSearchIntent(
        intent: Intent,
        navController: NavHostController,
    ) {
        if (intent.action == android.provider.MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH) {
            val query = intent.getStringExtra(android.app.SearchManager.QUERY) ?: return
            navController.navigate("search/${URLEncoder.encode(query, "UTF-8")}")
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedTransitionScope = staticCompositionLocalOf<SharedTransitionScope?> { null }

val LocalDatabase = staticCompositionLocalOf<MusicDatabase> { error("No database provided") }

val LocalIntelligence = staticCompositionLocalOf<com.shiny.music.intelligence.IntelligenceRepository> { error("No intelligence provided") }

val LocalPlayerConnection = staticCompositionLocalOf<PlayerConnection?> { error("No PlayerConnection provided") }

val LocalPlayerAwareWindowInsets = compositionLocalOf<WindowInsets> { error("No WindowInsets provided") }
val LocalDownloadUtil = staticCompositionLocalOf<DownloadUtil> { error("No DownloadUtil provided") }
val LocalSyncUtils = staticCompositionLocalOf<SyncUtils> { error("No SyncUtils provided") }
val LocalIsPlayerExpanded = compositionLocalOf { false }
