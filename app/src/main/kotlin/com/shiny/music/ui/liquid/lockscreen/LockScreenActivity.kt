package com.shiny.music.ui.liquid.lockscreen

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.ServiceConnection
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.PowerManager
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.withFrameNanos
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import com.shiny.music.LocalDatabase
import com.shiny.music.LocalPlayerConnection
import com.shiny.music.MainActivity
import com.shiny.music.R
import com.shiny.music.constants.DisableScreenshotKey
import com.shiny.music.constants.LiquidGlassGlobalEnabledKey
import com.shiny.music.db.MusicDatabase
import com.shiny.music.extensions.metadata
import com.shiny.music.playback.MusicService
import com.shiny.music.playback.PlayerConnection
import com.shiny.music.ui.component.GlassEffectConfig
import com.shiny.music.ui.component.LocalGlassEffectConfig
import com.shiny.music.ui.liquid.InterText
import com.shiny.music.ui.liquid.appearance.rememberReducedMotion
import com.shiny.music.ui.liquid.customize.CustomizeLook
import com.shiny.music.ui.liquid.player.styles.StyleActions
import com.shiny.music.ui.liquid.player.styles.StyleSong
import com.shiny.music.ui.liquid.player.styles.rememberStyleClock
import com.shiny.music.ui.liquid.player.styles.rememberStyleTones
import com.shiny.music.ui.liquid.player.styles.rememberSyncedLines
import com.shiny.music.ui.theme.ShinyTheme
import com.shiny.music.utils.PreferencesSnapshot
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import timber.log.Timber

@AndroidEntryPoint
class LockScreenActivity : ComponentActivity() {

    @Inject
    lateinit var database: MusicDatabase

    private var connection by mutableStateOf<PlayerConnection?>(null)
    private var awake by mutableStateOf(false)
    private var wakes by mutableIntStateOf(0)
    private var trying by mutableStateOf(false)
    private var lifted by mutableIntStateOf(0)
    private val arrival = mutableFloatStateOf(0f)
    private var dissolves = false
    private var bound = false
    private var unlockWatch: Job? = null
    private var destination: Intent? = null

    private val playback = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            if (service !is MusicService.MusicBinder) return
            connection = runCatching { PlayerConnection(this@LockScreenActivity, service, database, lifecycleScope) }
                .onFailure { Timber.tag("LockScreen").e(it, "Could not reach the player") }
                .getOrNull()
            if (connection == null) finish()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            connection?.dispose()
            connection = null
            finish()
        }
    }

    private val screen = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_USER_PRESENT -> unlocked()
                Intent.ACTION_SCREEN_ON -> wake()
                Intent.ACTION_SCREEN_OFF -> {
                    awake = false
                    arrival.floatValue = 0f
                    dissolves = false
                    settleWindow()
                    if (trying) finish()
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        trying = intent.getBooleanExtra(ExtraTry, false)
        dissolves = getSystemService(PowerManager::class.java)?.isInteractive == true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) setShowWhenLocked(true)
        if (!trying) LockScreenGate.opened(this)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.navigationBars())
        }
        if (PreferencesSnapshot.read(DisableScreenshotKey, false)) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        CustomizeLook.followSystemScale(this)
        ContextCompat.registerReceiver(
            this,
            screen,
            IntentFilter().apply {
                addAction(Intent.ACTION_USER_PRESENT)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_SCREEN_OFF)
            },
            ContextCompat.RECEIVER_EXPORTED,
        )
        bound = bindService(Intent(this, MusicService::class.java), playback, BIND_AUTO_CREATE)
        setContent {
            ShinyTheme(darkTheme = true, look = CustomizeLook.themeLook) {
                val glass = PreferencesSnapshot.read(LiquidGlassGlobalEnabledKey, true) && !CustomizeLook.themeIsSolid
                CompositionLocalProvider(
                    LocalDatabase provides database,
                    LocalPlayerConnection provides connection,
                    LocalGlassEffectConfig provides remember(glass) { GlassEffectConfig(globalEnabled = glass, glassAvailable = glass) },
                ) {
                    Box(Modifier.fillMaxSize()) {
                        connection?.let { LockScreen(it) }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        trying = intent.getBooleanExtra(ExtraTry, false)
        if (trying) return
        LockScreenGate.opened(this)
        LockScreenGate.shown(this, lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }

    override fun onStart() {
        super.onStart()
        LockScreenGate.shown(this, true)
    }

    override fun onStop() {
        LockScreenGate.shown(this, false)
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        wake()
    }

    override fun onPause() {
        awake = false
        super.onPause()
    }

    override fun onDestroy() {
        LockScreenGate.closed(this)
        runCatching { unregisterReceiver(screen) }
        connection?.dispose()
        connection = null
        if (bound) unbindService(playback)
        bound = false
        super.onDestroy()
    }

    private fun wake() {
        if (!isLit()) return
        if (!trying && !isLocked()) {
            unlocked()
            return
        }
        watchForUnlock()
        if (!awake) {
            awake = true
            wakes++
        }
    }

    private fun isLit() = getSystemService(PowerManager::class.java)?.isInteractive == true

    private fun isLocked() = getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true

    private fun watchForUnlock() {
        if (trying || unlockWatch?.isActive == true) return
        unlockWatch = lifecycleScope.launch {
            while (isLit()) {
                if (!isLocked()) {
                    unlocked()
                    break
                }
                delay(UnlockCheckMs)
            }
        }
    }

    private fun unlocked() {
        val next = destination
        destination = null
        if (next != null) runCatching { startActivity(next) }
        leave()
    }

    private fun settleWindow() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) setTranslucent(false)
    }

    private fun leave() {
        if (isFinishing) return
        LockScreenGate.leaving(this)
        finish()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, R.anim.lock_screen_leave)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, R.anim.lock_screen_leave)
        }
    }

    private fun unlock(then: Intent? = null) {
        val keyguard = getSystemService(KeyguardManager::class.java)
        if (keyguard == null || !keyguard.isKeyguardLocked || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            destination = then
            unlocked()
            return
        }
        destination = then
        keyguard.requestDismissKeyguard(
            this,
            object : KeyguardManager.KeyguardDismissCallback() {
                override fun onDismissSucceeded() = unlocked()

                override fun onDismissCancelled() {
                    destination = null
                    lifted++
                }

                override fun onDismissError() {
                    destination = null
                    lifted++
                }
            },
        )
    }

    private fun openApp(action: String? = null) = Intent(this, MainActivity::class.java)
        .setAction(action ?: Intent.ACTION_MAIN)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)

    @Composable
    private fun LockScreen(playback: PlayerConnection) {
        val metadata by playback.mediaMetadata.collectAsState()
        val isPlaying by playback.isPlaying.collectAsState()
        val canPrevious by playback.canSkipPrevious.collectAsState()
        val canNext by playback.canSkipNext.collectAsState()
        val index by playback.currentMediaItemIndex.collectAsState()
        val windows by playback.queueWindows.collectAsState()
        val shuffled by playback.shuffleModeEnabled.collectAsState()
        val look by LockScreenLook.current
        val clock = rememberStyleClock(awake, isPlaying, metadata, fast = true)
        val tones = rememberStyleTones(metadata?.thumbnailUrl)
        val lines = rememberSyncedLines(metadata)
        val next = remember(index, windows, shuffled, metadata?.id) {
            runCatching {
                val player = playback.player
                player.nextMediaItemIndex.takeIf { it in 0 until player.mediaItemCount }?.let { player.getMediaItemAt(it).metadata }?.let { LockNext(it.title, it.artists.joinToString { artist -> artist.name }, it.thumbnailUrl) }
            }.getOrNull()
        }
        val actions = remember(playback, clock) {
            StyleActions(
                previous = { playback.seekToPrevious() },
                playPause = { playback.togglePlayPause() },
                next = { playback.seekToNext() },
                seek = { target ->
                    clock.moved(target)
                    playback.seekTo(target)
                },
                close = ::leave,
                more = {},
            )
        }
        val keepOn = look.awake && isPlaying && awake
        LaunchedEffect(keepOn) {
            if (keepOn) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        BackHandler { leave() }
        Lift(
            onUnlock = { unlock() },
            onEdit = { unlock(openApp(MainActivity.ACTION_LOCK_SCREEN)) },
        ) { motion ->
            LockScreenStage(
                song = StyleSong(metadata, isPlaying, canPrevious, canNext, clock, tones, actions),
                look = look,
                lines = lines,
                next = next,
                visible = awake,
                motion = motion,
                onOpen = { unlock(openApp()) },
            )
        }
    }

    @Composable
    private fun Lift(onUnlock: () -> Unit, onEdit: () -> Unit, content: @Composable (LockMotion) -> Unit) {
        val scope = rememberCoroutineScope()
        val haptics = LocalHapticFeedback.current
        val still = rememberReducedMotion() || !CustomizeLook.animations
        val lift = remember { Animatable(0f) }
        val press = remember { Animatable(0f) }
        var hint by remember { mutableStateOf(true) }
        LaunchedEffect(lifted) { if (lift.value != 0f) lift.animateTo(0f, spring(dampingRatio = 0.82f, stiffness = 320f)) }
        LaunchedEffect(wakes) {
            lift.snapTo(0f)
            hint = false
            if (still) {
                arrival.floatValue = 1f
            } else {
                awaitSteadyFrames()
                animate(0f, 1f, animationSpec = tween(ArrivalMs, easing = LinearEasing)) { value, _ -> arrival.floatValue = value }
            }
            settleWindow()
            hint = true
            delay(3_200)
            hint = false
        }
        val hintAlpha = animateFloatAsState(if (hint) 0.8f else 0f, tween(500), label = "unlockHint")
        var height by remember { mutableIntStateOf(0) }
        val motion = remember {
            LockMotion(
                arrival = { arrival.floatValue },
                lifted = { LockChoreography.lifting(-lift.value, height.toFloat()) },
                dissolves = { dissolves },
            )
        }
        Box(
            Modifier
                .fillMaxSize()
                .onSizeChanged { height = it.height }
                .semantics {
                    customActions = listOf(
                        CustomAccessibilityAction("Unlock") { onUnlock(); true },
                        CustomAccessibilityAction("Customise lock screen") { onEdit(); true },
                    )
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onPress = {
                            scope.launch { press.animateTo(1f, tween(520, delayMillis = 140)) }
                            tryAwaitRelease()
                            scope.launch { press.animateTo(0f, spring(dampingRatio = 0.7f, stiffness = 420f)) }
                        },
                        onLongPress = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onEdit()
                        },
                    )
                }
                .pointerInput(Unit) {
                    val tracker = VelocityTracker()
                    fun back() = scope.launch { lift.animateTo(0f, spring(dampingRatio = 0.82f, stiffness = 380f)) }
                    detectVerticalDragGestures(
                        onDragStart = { tracker.resetTracking() },
                        onDragCancel = { back() },
                        onDragEnd = {
                            val speed = tracker.calculateVelocity().y
                            if (-lift.value > size.height * 0.16f || (speed < -1_400f && lift.value < -40f)) {
                                haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                                scope.launch {
                                    lift.animateTo(-size.height * 0.42f, spring(dampingRatio = 1f, stiffness = 260f), initialVelocity = speed.coerceAtMost(0f))
                                }
                                onUnlock()
                            } else {
                                back()
                            }
                        },
                    ) { change, amount ->
                        change.consume()
                        tracker.addPointerInputChange(change)
                        val to = (lift.value + amount).coerceAtMost(0f)
                        scope.launch { lift.snapTo(to) }
                    }
                },
        ) {
            Box(
                Modifier.fillMaxSize().graphicsLayer {
                    val held = press.value
                    if (held > 0f) {
                        scaleX = 1f - 0.05f * held
                        scaleY = 1f - 0.05f * held
                        shape = RoundedCornerShape((52f * held).dp)
                        clip = true
                    }
                },
            ) { content(motion) }
            Column(
                Modifier.align(Alignment.BottomCenter).lockPart(LockPart.Foot, motion).padding(bottom = 9.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    "Swipe up to unlock",
                    fontFamily = InterText,
                    fontWeight = FontWeight.Medium,
                    fontSize = 12.sp,
                    lineHeight = 14.sp,
                    color = Color.White,
                    modifier = Modifier.graphicsLayer { alpha = hintAlpha.value },
                )
                Box(Modifier.size(132.dp, 5.dp).background(Color.White.copy(alpha = 0.8f), CircleShape))
            }
        }
    }

    private suspend fun awaitSteadyFrames() {
        var last = withFrameNanos { it }
        var steady = 0
        var seen = 0
        while (steady < 2 && seen < 14) {
            val now = withFrameNanos { it }
            steady = if (now - last < SteadyFrameNanos) steady + 1 else 0
            last = now
            seen++
        }
    }

    companion object {
        private const val SteadyFrameNanos = 21_000_000L
        private const val ExtraTry = "try"
        private const val UnlockCheckMs = 250L

        fun tryIntent(context: Context): Intent = Intent(context, LockScreenActivity::class.java).putExtra(ExtraTry, true)
    }
}
