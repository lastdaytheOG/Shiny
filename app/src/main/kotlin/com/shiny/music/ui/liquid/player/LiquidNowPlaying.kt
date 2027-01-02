package com.shiny.music.ui.liquid.player

import com.shiny.music.ui.liquid.pollWhileVisible
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.withFrameMillis
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.material3.Icon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.shiny.music.R
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import androidx.core.view.WindowCompat
import androidx.navigation.NavController
import com.shiny.music.constants.TogetherPlayerReactionsKey
import com.shiny.music.together.TogetherSession
import com.shiny.music.ui.liquid.together.LocalTogether
import com.shiny.music.ui.liquid.together.TogetherPlayerBadge
import com.shiny.music.ui.liquid.together.TogetherReactionsLayer
import com.shiny.music.LocalPlayerConnection
import com.shiny.music.constants.PlayerBackgroundStyle
import com.shiny.music.extensions.metadata
import com.shiny.music.shinymusic.AudioDeviceBottomSheet
import com.shiny.music.ui.component.BottomSheetState
import com.shiny.music.ui.component.LocalMenuState
import com.shiny.music.ui.component.backdrop.backdrops.layerBackdrop
import com.shiny.music.ui.component.backdrop.backdrops.rememberLayerBackdrop
import com.shiny.music.ui.liquid.Artwork
import com.shiny.music.ui.liquid.GlassIconButton
import com.shiny.music.ui.liquid.GlassKind
import com.shiny.music.ui.liquid.LiquidTypography
import com.shiny.music.ui.liquid.LocalLiquidBackdrop
import com.shiny.music.ui.menu.PlayerMenu
import com.shiny.music.ui.player.ArtworkAnchor
import com.shiny.music.ui.player.LocalPlayerExpansion
import com.shiny.music.ui.player.playerArtworkAnchor
import com.shiny.music.ui.player.rememberPlayerBackdrop
import com.shiny.music.ui.player.PlayerBackdrop
import com.shiny.music.ui.liquid.artworkPalette
import com.shiny.music.ui.liquid.artworkMotion
import com.shiny.music.ui.liquid.appearance.ArtworkPresentation
import com.shiny.music.ui.liquid.appearance.FullScreenCoverAspect
import com.shiny.music.ui.liquid.appearance.Atmosphere
import com.shiny.music.ui.liquid.appearance.LocalShinyAppearance
import com.shiny.music.ui.liquid.appearance.atmosphereSaturation
import com.shiny.music.ui.liquid.appearance.atmosphereScrim
import com.shiny.music.ui.liquid.appearance.posterTopScrim
import com.shiny.music.ui.liquid.appearance.glowPauseFactor
import com.shiny.music.ui.liquid.appearance.posterMelt
import com.shiny.music.ui.liquid.appearance.strength
import com.shiny.music.ui.liquid.LiquidPrefs
import com.shiny.music.utils.rememberPreference
import com.shiny.music.constants.KeepScreenOn
import androidx.compose.ui.unit.IntSize
import com.shiny.music.constants.DataSaverEnabledKey
import com.shiny.music.artwork.ArtworkMatcher
import com.shiny.music.ui.liquid.appearance.posterCoverHeight
import com.shiny.music.ui.liquid.appearance.rememberReducedMotion
import androidx.compose.ui.platform.LocalConfiguration
import com.shiny.music.ui.utils.resize
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import androidx.datastore.preferences.core.edit
import com.shiny.music.utils.dataStore
import com.shiny.music.ui.liquid.customize.choosePlayerStyle
import com.shiny.music.ui.liquid.player.studio.studioSheetLayer
import kotlin.math.roundToInt

enum class NowPlayingMode { Stage, Lyrics, Queue }

private const val TopCloseZone = 0.45f

private tailrec fun android.content.Context.findActivity(): android.app.Activity? = when (this) {
    is android.app.Activity -> this
    is android.content.ContextWrapper -> baseContext?.findActivity()
    else -> null
}

/**
 * The full-screen player, riding [state]: a card that rises from the mini player, follows
 * the finger when pulled down, and dims the app behind it as it comes up.
 */
@Composable
fun LiquidPlayerSheet(
    state: BottomSheetState,
    navController: NavController,
    modifier: Modifier = Modifier,
) {
    LocalPlayerConnection.current ?: return
    val density = LocalDensity.current

    val anywhere by androidx.compose.runtime.rememberUpdatedState(
        rememberPreference(com.shiny.music.ui.liquid.customize.CustomizePrefs.SwipeDownAnywhere, true).value,
    )
    val statusBarShown by rememberPreference(com.shiny.music.ui.liquid.customize.CustomizePrefs.PlayerStatusBar, true)
    val navBarShown by rememberPreference(com.shiny.music.ui.liquid.customize.CustomizePrefs.PlayerNavBar, true)
    val hostContext = androidx.compose.ui.platform.LocalContext.current
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val barsHiddenZone by remember(state) { androidx.compose.runtime.derivedStateOf { state.progress > 0.5f } }
    DisposableEffect(barsHiddenZone, statusBarShown, navBarShown, lifecycleOwner) {
        val window = hostContext.findActivity()?.window
        val controller = window?.let { androidx.core.view.WindowCompat.getInsetsController(it, it.decorView) }
        val hideTop = barsHiddenZone && !statusBarShown && controller != null
        val hideBottom = barsHiddenZone && !navBarShown && controller != null
        fun applyHiddenBars() {
            if (!hideTop && !hideBottom) return
            controller.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (hideTop) controller.hide(androidx.core.view.WindowInsetsCompat.Type.statusBars())
            if (hideBottom) controller.hide(androidx.core.view.WindowInsetsCompat.Type.navigationBars())
        }
        applyHiddenBars()
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                applyHiddenBars()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            if (hideTop) controller.show(androidx.core.view.WindowInsetsCompat.Type.statusBars())
            if (hideBottom) controller.show(androidx.core.view.WindowInsetsCompat.Type.navigationBars())
        }
    }

    val studio = com.shiny.music.ui.liquid.player.studio.rememberPlayerStudioState()
    val studioConnection = LocalPlayerConnection.current
    LaunchedEffect(state, studio) {
        val seen = com.shiny.music.ui.liquid.player.studio.PlayerStudioRequests.requests.value
        com.shiny.music.ui.liquid.player.studio.PlayerStudioRequests.requests.collect { request ->
            if (request <= seen || request == 0L) return@collect
            if (studioConnection?.player?.currentMediaItem == null) return@collect
            if (!state.isExpanded) state.expandSoft()
            androidx.compose.runtime.snapshotFlow { state.isExpanded }.first { it }
            studio.open(com.shiny.music.ui.liquid.customize.currentPlayerStyle())
        }
    }
    var retainStage by remember(state) { mutableStateOf(false) }
    var stageVisible by remember(state) { mutableStateOf(false) }
    LaunchedEffect(state.isCollapsed) {
        if (state.isCollapsed) {
            studio.reset()
            if (retainStage) {
                delay(4500L)
                retainStage = false
                stageVisible = false
            }
        } else {
            retainStage = true
        }
    }

    Box(modifier.fillMaxSize()) {
        if (state.isCollapsed && (!retainStage || !stageVisible || SongVideoState.view != VideoView.Off)) return@Box

        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                    alpha = state.progress.coerceIn(0f, 1f)
                }
                .background(Color.Black.copy(alpha = 0.5f))
        )

        val velocityTracker = remember { VelocityTracker() }
        val openShape = remember { RoundedCornerShape(topStart = 34.dp, topEnd = 34.dp) }
        Box(
            Modifier
                .fillMaxSize()
                .layout { measurable, constraints ->
                    val sheet = measurable.measure(constraints)
                    layout(sheet.width, sheet.height) {
                        if (!state.isCollapsed) sheet.place(0, 0)
                    }
                }
                .graphicsLayer {
                    translationY = (state.expandedBound - state.value).toPx().coerceAtLeast(0f)
                    val p = state.progress.coerceIn(0f, 1f)
                    val radius = ((1f - p) / 0.06f).coerceIn(0f, 1f)
                    shape = if (radius == 1f) openShape else RoundedCornerShape(topStart = 34.dp * radius, topEnd = 34.dp * radius)
                    clip = radius > 0f
                }
                .pointerInput(state) {
                    var follows = true
                    detectVerticalDragGestures(
                        onDragStart = { start -> follows = !studio.engaged && (anywhere || start.y < size.height * TopCloseZone) },
                        onVerticalDrag = { change, dragAmount ->
                            if (!follows) return@detectVerticalDragGestures
                            velocityTracker.addPointerInputChange(change)
                            state.dispatchRawDelta(dragAmount)
                        },
                        onDragCancel = {
                            velocityTracker.resetTracking()
                            if (follows) state.snapTo(state.expandedBound)
                        },
                        onDragEnd = {
                            val velocity = -velocityTracker.calculateVelocity().y
                            velocityTracker.resetTracking()
                            if (follows) state.performFling(velocity, null)
                        },
                    )
                },
        ) {
            val style by com.shiny.music.ui.liquid.customize.rememberPlayerStyle()
            val studioScope = rememberCoroutineScope()
            val studioContext = androidx.compose.ui.platform.LocalContext.current
            val editPlayer = remember(studio) { { studio.open(com.shiny.music.ui.liquid.customize.currentPlayerStyle()) } }
            val chooseStyle: suspend (com.shiny.music.ui.liquid.customize.PlayerStyle) -> Unit = { picked ->
                studioContext.dataStore.edit { it.choosePlayerStyle(picked) }
                kotlinx.coroutines.withTimeoutOrNull(800) {
                    androidx.compose.runtime.snapshotFlow { com.shiny.music.ui.liquid.customize.currentPlayerStyle() }.first { it == picked }
                }
            }
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                Box(Modifier.fillMaxSize().studioSheetLayer(studio)) {
                    androidx.compose.runtime.CompositionLocalProvider(com.shiny.music.ui.liquid.player.styles.LocalEditPlayer provides editPlayer) {
                        if (style.alternate) {
                            androidx.compose.runtime.SideEffect { stageVisible = false }
                            com.shiny.music.ui.liquid.player.styles.AlternatePlayer(style = style, sheet = state, navController = navController, swipeAnywhere = anywhere)
                        } else {
                            NowPlaying(sheet = state, navController = navController, swipeAnywhere = anywhere, onStage = { stageVisible = it })
                        }
                    }
                }
                com.shiny.music.ui.liquid.player.studio.PlayerSelectorOverlay(
                    studio = studio,
                    onSet = { picked, velocity ->
                        val restyled = picked != com.shiny.music.ui.liquid.customize.currentPlayerStyle()
                        studio.settleOn(
                            index = com.shiny.music.ui.liquid.player.studio.StudioStyles.indexOf(picked),
                            restyled = restyled,
                            velocity = velocity,
                            ready = { if (restyled) chooseStyle(picked) },
                        )
                    },
                    onEdit = { picked ->
                        studioScope.launch {
                            if (picked != com.shiny.music.ui.liquid.customize.currentPlayerStyle()) chooseStyle(picked)
                            studio.reset()
                            state.collapseSoft()
                            navController.navigate("settings/customize/player")
                        }
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NowPlaying(
    onStage: (Boolean) -> Unit,
    sheet: BottomSheetState,
    navController: NavController,
    swipeAnywhere: Boolean = true,
) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val context = LocalContext.current
    val density = LocalDensity.current
    val view = LocalView.current
    val menuState = LocalMenuState.current
    val editMenuPlayer = com.shiny.music.ui.liquid.player.styles.LocalEditPlayer.current
    val scope = rememberCoroutineScope()
    val together = LocalTogether.current
    val togetherState by (together?.state?.collectAsState() ?: remember { mutableStateOf(TogetherSession.State()) })
    // A guest the host hasn't handed control to still has a pause (for this phone) and a
    // next (a vote to skip) while following; as a remote, the controls are the host's.
    val controlsEnabled = !(togetherState.isGuest && !togetherState.canControl && !togetherState.following)
    val floatReactions by rememberPreference(TogetherPlayerReactionsKey, true)
    val openTogether = {
        sheet.collapseSoft()
        navController.navigate("together")
    }

    val metadata by playerConnection.mediaMetadata.collectAsState()
    val currentSong by playerConnection.currentSong.collectAsState()
    val isPlaying by playerConnection.isPlaying.collectAsState()
    val canSkipPrevious by playerConnection.canSkipPrevious.collectAsState()
    val canSkipNext by playerConnection.canSkipNext.collectAsState()

    var mode by rememberSaveable { mutableStateOf(NowPlayingMode.Stage) }
    androidx.compose.runtime.SideEffect { onStage(mode == NowPlayingMode.Stage) }
    val animatePanes = artworkMotion()
    val paneTransition = updateTransition(mode, label = "playerPanes")
    val modeProgress = paneTransition.animateFloat(
        transitionSpec = { if (animatePanes) PlayerMotion.modeSpring else androidx.compose.animation.core.snap() },
        label = "paneProgress",
    ) { if (it == NowPlayingMode.Stage) 0f else 1f }
    val queueCompact = paneTransition.animateFloat(
        transitionSpec = { if (animatePanes) PlayerMotion.modeSpring else androidx.compose.animation.core.snap() },
        label = "queueCompact",
    ) { if (it == NowPlayingMode.Queue) 1f else 0f }
    val showOverlay by remember(modeProgress) {
        androidx.compose.runtime.derivedStateOf { modeProgress.value > 0.001f }
    }
    val coverSwipe = rememberCoverSwipe()
    val neighbours = rememberQueueNeighbours(playerConnection)
    BackHandler(enabled = sheet.isExpanded && mode != NowPlayingMode.Stage) { mode = NowPlayingMode.Stage }
    BackHandler(enabled = sheet.isExpanded && mode == NowPlayingMode.Stage) { sheet.collapseSoft() }

    // The player background is always dark, so the status bar icons turn light while it is up.
    val applied = sheet.isExpanded
    DisposableEffect(applied) {
        val window = (context as? android.app.Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        val wasLight = controller?.isAppearanceLightStatusBars
        if (applied) controller?.isAppearanceLightStatusBars = false
        onDispose {
            if (wasLight != null && applied) controller.isAppearanceLightStatusBars = wasLight
        }
    }
    val paneNestedScroll = remember(swipeAnywhere, sheet) {
        if (swipeAnywhere) sheet.preUpPostDownNestedScrollConnection
        else object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {}
    }

    // Position: polled from the player — the one authority on where playback is — and
    // published as plain numbers the scrubber and the lyrics read in their own draw and
    // effect scopes. Everything downstream anchors to this; nothing keeps a clock of its
    // own that could drift away from the audio.
    val position = remember { mutableLongStateOf(0L) }
    val duration = remember { mutableLongStateOf(0L) }
    val savedDuration = (metadata?.duration?.takeIf { it > 0 }
        ?: currentSong?.takeIf { it.id == metadata?.id }?.song?.duration?.takeIf { it > 0 }
        ?: 0) * 1000L
    // Keyed on the track as well as the surface state. Without the track in the key, a
    // song change left the last poll's value standing for up to half a second — the
    // previous track's position, read against the new track's lyrics, which resolved to
    // the last line and sent the lyrics page to the very bottom of a song that had not
    // started yet. From there nothing brought it back, because a position before the
    // first line produced no line change to scroll to.
    DisposableEffect(playerConnection, metadata?.id, savedDuration) {
        val player = playerConnection.player
        fun syncOnce() {
            position.longValue = player.currentPosition
            duration.longValue = player.duration.takeIf { it > 0 } ?: savedDuration
        }
        syncOnce()
        val listener = object : androidx.media3.common.Player.Listener {
            override fun onPositionDiscontinuity(
                oldPosition: androidx.media3.common.Player.PositionInfo,
                newPosition: androidx.media3.common.Player.PositionInfo,
                reason: Int,
            ) {
                syncOnce()
            }
            override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
                syncOnce()
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
    val clockLifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(sheet.isExpanded, isPlaying, mode, metadata?.id, savedDuration, clockLifecycle) {
        position.longValue = playerConnection.player.currentPosition
        duration.longValue = playerConnection.player.duration.takeIf { it > 0 } ?: savedDuration
        if (!sheet.isExpanded || !isPlaying) return@LaunchedEffect
        val step = if (mode == NowPlayingMode.Lyrics) 80L else 200L
        clockLifecycle.pollWhileVisible(step) {
            position.longValue = playerConnection.player.currentPosition
            duration.longValue = playerConnection.player.duration.takeIf { it > 0 } ?: savedDuration
        }
    }
    val positionProvider = remember { { position.longValue } }
    val durationProvider = remember { { duration.longValue } }
    val onSeek: (Long) -> Unit = remember {
        { target ->
            position.longValue = target
            playerConnection.seekTo(target)
        }
    }

    var showOutputSheet by remember { mutableStateOf(false) }
    val motionPref by rememberPreference(LiquidPrefs.PlayerMotion, true)
    val breathePref by rememberPreference(LiquidPrefs.ArtworkBreathe, true)
    val livingPref by rememberPreference(LiquidPrefs.LivingArtwork, LiquidPrefs.LivingArtworkDefault)
    val motionVideoPref by rememberPreference(LiquidPrefs.MotionArtwork, true)
    val showVolume by rememberPreference(LiquidPrefs.ShowVolume, true)
    val reducedMotion = rememberReducedMotion()
    val keepScreenOn by rememberPreference(KeepScreenOn, false)
    DisposableEffect(keepScreenOn, isPlaying, sheet.isExpanded) {
        val window = (context as? android.app.Activity)?.window
        if (keepScreenOn && isPlaying && sheet.isExpanded) window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
    if (showOutputSheet) {
        AudioDeviceBottomSheet(onDismiss = { showOutputSheet = false })
    }

    val liked = currentSong?.song?.liked == true
    val songVideo = rememberSongVideo(metadata)
    val videoTrack = rememberVideoTrack(songVideo)
    BackHandler(enabled = sheet.isExpanded && SongVideoState.view == VideoView.Full) { SongVideoState.view = VideoView.Inline }
    val haptic = LocalHapticFeedback.current
    val artUrl = metadata?.thumbnailUrl
    val appearance = LocalShinyAppearance.current

    // This alternate player treats ordinary square covers as full-stage artwork while
    // the richer artwork loads.
    val posterChosen = appearance.artwork == ArtworkPresentation.Poster || appearance.softPlayer
    val screenPx = remember(context) {
        context.resources.displayMetrics.let { minOf(it.widthPixels, it.heightPixels) }
    }
    // A cover is asked for at about the number of pixels it covers: fewer would be drawn
    // enlarged, and more cannot be shown.
    val portrait = LocalConfiguration.current.let { it.screenWidthDp <= it.screenHeightDp }
    val fullScreen = posterChosen && portrait
    val coverSide = if (fullScreen) (screenPx / FullScreenCoverAspect).roundToInt() else screenPx
    val coverPx = remember(coverSide) { ArtworkMatcher.sizeFor(coverSide) }

    // ---- Apple's artwork (see the artwork package) -----------------------------------------
    // The song's own artwork is what shows first, always. A song that only has a music
    // video's still gets its real cover once that has been found and is ready to draw.
    val appleCoversPref by rememberPreference(LiquidPrefs.AppleCovers, true)
    val dataSaver by rememberPreference(DataSaverEnabledKey, false)
    val appleCover = rememberAppleCover(
        metadata = metadata,
        next = {
            val player = playerConnection.player
            val index = player.nextMediaItemIndex
            if (index in 0 until player.mediaItemCount) player.getMediaItemAt(index).metadata else null
        },
        enabled = appleCoversPref,
        sizePx = coverPx,
    )
    // The Poster hangs an album's portrait artwork edge to edge: the picture Apple made for
    // the head of a phone, in its own shape, at the screen's own pixels, with its clip playing
    // over its still. A song whose album has none, or whose portrait artwork is still on its
    // way, hangs its square cover in the same place, so the player never changes shape.
    val stageMotion = rememberMotionArtwork(
        metadata,
        enabled = fullScreen && !appearance.softPlayer && !dataSaver && (motionVideoPref || appleCoversPref),
    )
    val tallPoster = rememberTallPoster(stageMotion, enabled = fullScreen, widthPx = screenPx)
    // The portrait artwork is known of but its picture has not arrived yet. Not waited for for
    // ever: a picture that will not load leaves the square cover.
    var posterPatience by remember(metadata?.id) { mutableStateOf(true) }
    LaunchedEffect(metadata?.id) {
        delay(4_000)
        posterPatience = false
    }
    val awaitingPoster = fullScreen && posterPatience && tallPoster == null && stageMotion?.tallAnimated != null
    val stageCover = tallPoster ?: appleCover
    val ownPx = if (fullScreen) maxOf(coverSide, 1080) else 1080
    val hiRes = remember(artUrl, stageCover, ownPx) { stageCover?.large ?: artUrl?.resize(ownPx, ownPx) }
    // What the stage's colours are read from: the cover that is actually on it.
    val stageArtUrl = stageCover?.small ?: artUrl

    // Glass buttons in the player refract the player's own background, never the app.
    val playerBackdrop = rememberLayerBackdrop()

    // One extraction per artwork feeds both the background and the glow behind the cover.
    val artworkBackdrop = rememberNowPlayingBackdrop(stageArtUrl)
    val glowColor = rememberArtworkGlowColor(artworkBackdrop, appearance.glow)

    val wantsPoster = appearance.softPlayer || fullScreen
    // Light spilling past the cover's edge only means anything while the cover has an edge.
    val glowStrength = if (wantsPoster) 0f else appearance.glow.strength

    // What still picture the stage is given, and where it came from (adb logcat -s Artwork).
    LaunchedEffect(metadata?.id, hiRes, wantsPoster) {
        val title = metadata?.title ?: return@LaunchedEffect
        val from = when {
            tallPoster != null -> "Apple's portrait still, ${"%.3f".format(tallPoster?.aspect)} wide:high"
            appleCover != null -> "Apple's cover"
            else -> "the song's own artwork"
        }
        com.shiny.music.artwork.Artworks.log(
            "stage     '$title' shows ${hiRes ?: artUrl} ($from) as ${if (wantsPoster) "POSTER" else "CARD"}"
        )
    }

    val containerCoords = remember { arrayOfNulls<LayoutCoordinates>(1) }
    BoxWithConstraints(Modifier.fillMaxSize().onGloballyPositioned { containerCoords[0] = it }) {
        val topInset = WindowInsets.statusBars.union(WindowInsets.displayCutout.only(WindowInsetsSides.Top)).asPaddingValues().calculateTopPadding()
        val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val width = maxWidth
        val height = maxHeight
        val stageSize = minOf(width - 56.dp, height * 0.40f)
        val controlsBlockHeight = if (appearance.softPlayer) AlternateControlsBlockHeight else ControlsBlockHeight

        var stageRect by remember { mutableStateOf<Rect?>(null) }
        var compactRect by remember { mutableStateOf<Rect?>(null) }
        var controlsTop by remember { mutableFloatStateOf(0f) }
        var paneControlsTop by remember { mutableFloatStateOf(0f) }
        // where the soft look's lyrics preview sits, so the full lyrics can rise out of it
        var softDockTop by remember { mutableFloatStateOf(0f) }

        // the queue's top section scrolls away with its list; it is always whole outside the queue
        val queueCollapse = rememberQueueHeaderCollapse()
        LaunchedEffect(mode) { if (mode != NowPlayingMode.Queue) queueCollapse.animateTo(0f) }
        val queueHeaderAlpha = remember(queueCollapse) {
            { (1f - queueCollapse.offset / queueCollapse.headerBlock.coerceAtLeast(1f)).coerceIn(0f, 1f) }
        }

        // ---- Poster: portrait artwork at the head of the player, its foot going out of focus
        // into its own colours. Portrait only: landscape already gives the cover a whole half
        // of the window. The picture hangs without a card: no shadow, no rounding, and no
        // settling back on pause. `FlyingArtwork` measures its child to whatever rect it is
        // given, so the rect is the entire change of shape: no second artwork, no second
        // flight, no change to the transition into lyrics or the queue.
        val poster = wantsPoster && width <= height
        // The alternate cover has a cinematic 4:5 header; an actual portrait cover keeps
        // its natural aspect in Shiny's Poster look.
        val posterAspect = if (appearance.softPlayer) 0.8f else tallPoster?.aspect ?: FullScreenCoverAspect
        val posterRect = remember(width, height, posterAspect, density) {
            with(density) { Rect(0f, 0f, width.toPx(), posterCoverHeight(width.toPx(), height.toPx(), posterAspect)) }
        }
        var posterTitleTop by remember { mutableFloatStateOf(0f) }
        val posterGeometry = if (poster) {
            val widthPx = constraints.maxWidth
            val heightPx = constraints.maxHeight
            // Measured once the title has been laid out; until then, where it is about to be.
            val titleTop = if (posterTitleTop > 0f) {
                posterTitleTop
            } else {
                with(density) {
                    val controls = if (controlsTop > 0f) controlsTop else heightPx - (controlsBlockHeight + bottomInset + 14.dp).toPx()
                    controls - (6.dp + PosterTitleHeight).toPx()
                }
            }
            val squareCover = tallPoster == null && !appearance.softPlayer
            remember(widthPx, heightPx, titleTop, posterRect, squareCover, density) {
                val melt = posterMelt(coverSide = posterRect.height, titleTop = titleTop, gap = with(density) { 10.dp.toPx() })
                val coverBottom = if (squareCover) squareCoverBottom(posterRect.height, widthPx) else posterRect.height
                PosterGeometry(widthPx, heightPx, coverBottom, melt.start, melt.end, titleTop)
            }
        } else {
            null
        }
        val posterStage = rememberPosterStage(
            artworkUrl = stageArtUrl,
            geometry = posterGeometry,
            atmosphere = appearance.atmosphere,
            amoled = appearance.amoled,
            enabled = posterChosen,
            aspect = posterAspect,
        )
        // Both read in the draw phase only. The ground is there as soon as it has been made,
        // and leaves with the stage when the lyrics or the queue take over. The veil waits
        // for the cover to land: while the sheet is still rising, the copy of the cover that
        // flies up from the mini player is drawn over all of this, and a foot already melted
        // would snap soft the moment the real cover took its place.
        val posterPresence = animateFloatAsState(if (poster && posterStage.ready) 1f else 0f, tween(380), label = "posterPresence")
        val posterSettle = animateFloatAsState(if (sheet.isExpanded) 1f else 0f, tween(420), label = "posterSettle")
        val posterGroundAlpha = remember(posterPresence) {
            { posterPresence.value * (1f - modeProgress.value * 2.4f).coerceIn(0f, 1f) }
        }
        val posterVeilAlpha = remember(posterGroundAlpha, posterSettle) {
            { posterGroundAlpha() * posterSettle.value }
        }

        // ---- Background -------------------------------------------------------------
        // Still while the lyrics are up: under lyrics that move every frame, the field's slow
        // turn made every frame redraw the backdrop each glass button refracts. The turn is
        // imperceptible behind the words; the cost was dropped frames (phone, 2026-09-30).
        val fieldPlaying = isPlaying && sheet.isExpanded && motionPref && !reducedMotion && mode != NowPlayingMode.Lyrics
        val lyricsStage = remember { LyricsStage() }
        val lyricsBackdrop = LyricsFx.effects.background != LyricsBackground.Player
        if (posterChosen) {
            // The poster's ground is part of the background the glass refracts, so a glass
            // button over the cover shows the cover's own blur and not some other picture.
            Box(Modifier.fillMaxSize().layerBackdrop(playerBackdrop)) {
                NowPlayingBackground(
                    backdrop = artworkBackdrop,
                    // Under the ground the field cannot be seen: there it neither turns nor draws.
                    playing = fieldPlaying && !(poster && mode == NowPlayingMode.Stage),
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = if (posterGroundAlpha() >= 0.999f) 0f else 1f },
                )
                if (poster) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .drawBehind { with(posterStage) { drawPosterGround(posterGroundAlpha()) } }
                    )
                }
                if (lyricsBackdrop) LyricsStageBackdrop(lyricsStage, artUrl, visible = mode == NowPlayingMode.Lyrics)
            }
        } else if (lyricsBackdrop) {
            Box(Modifier.fillMaxSize().layerBackdrop(playerBackdrop)) {
                NowPlayingBackground(backdrop = artworkBackdrop, playing = fieldPlaying, modifier = Modifier.fillMaxSize())
                LyricsStageBackdrop(lyricsStage, artUrl, visible = mode == NowPlayingMode.Lyrics)
            }
        } else {
            NowPlayingBackground(
                backdrop = artworkBackdrop,
                playing = fieldPlaying,
                modifier = Modifier
                    .fillMaxSize()
                    .layerBackdrop(playerBackdrop),
            )
        }
        Box(
            Modifier
                .fillMaxSize()
                // the soft look keeps its artwork colours under the queue
                .drawBehind { drawRect(Color.Black, alpha = (if (appearance.softPlayer) 0.55f else 0.9f) * queueCompact.value) }
        )

        if (width > height) {
            // iOS 27 landscape: the artwork on one side, the controls — or the lyrics
            // and queue — on the other.
            CompositionLocalProvider(LocalLiquidBackdrop provides playerBackdrop, LocalStageInk provides (artworkBackdrop.value.metadataInk ?: NowPlayingInk.secondary)) {
                NowPlayingLandscape(
                    title = metadata?.title.orEmpty(),
                    artist = metadata?.artists?.joinToString { it.name }.orEmpty(),
                    artwork = hiRes ?: artUrl,
                    thumbnail = artUrl,
                    metadata = metadata,
                    living = livingPref,
                    motionVideos = motionVideoPref,
                    glowColor = glowColor,
                    glowStrength = glowStrength,
                    liked = liked,
                    isPlaying = isPlaying,
                    canSkipPrevious = canSkipPrevious,
                    canSkipNext = canSkipNext,
                    controlsEnabled = controlsEnabled,
                    mode = mode,
                    onMode = { mode = it },
                    positionProvider = positionProvider,
                    durationProvider = durationProvider,
                    onSeek = onSeek,
                    onLike = { playerConnection.toggleLike() },
                    onMore = {
                        menuState.showFloating {
                            PlayerMenu(
                                editPlayer = editMenuPlayer,
                                mediaMetadata = metadata,
                                navController = navController,
                                playerBottomSheetState = sheet,
                                onDismiss = menuState::dismiss,
                            )
                        }
                    },
                    onOutput = { showOutputSheet = true },
                    onPrevious = { playerConnection.seekToPrevious() },
                    onPlayPause = { playerConnection.togglePlayPause() },
                    onNext = { playerConnection.seekToNext() },
                    onClose = { sheet.collapseSoft() },
                    lyricsPane = { padding ->
                        LiquidLyricsPane(
                            metadata = metadata,
                            positionProvider = positionProvider,
                            onSeek = { if (controlsEnabled) onSeek(it) },
                            contentPadding = padding,
                            nestedScrollConnection = paneNestedScroll,
                            horizontalPadding = 8.dp,
                            stage = lyricsStage,
                        )
                    },
                    queuePane = { padding ->
                        LiquidQueuePane(
                            contentPadding = padding,
                            nestedScrollConnection = paneNestedScroll,
                            backdrop = playerBackdrop,
                            enabled = controlsEnabled,
                            compact = true,
                        )
                    },
                )
            }
            return@BoxWithConstraints
        }

        CompositionLocalProvider(LocalLiquidBackdrop provides playerBackdrop, LocalStageInk provides (artworkBackdrop.value.metadataInk ?: NowPlayingInk.secondary)) {
            // The grabber and the Listen Together badge, at the head of the player. A cover
            // that reaches the top of the screen would lie over them where they have always
            // been drawn, so for those presentations they are drawn after it instead.
            val stageHead: @Composable () -> Unit = {
                Box(Modifier.height(26.dp), contentAlignment = Alignment.Center) { Grabber() }
                if (togetherState.isLive && together != null) {
                    TogetherPlayerBadge(
                        session = together,
                        state = togetherState,
                        onOpen = openTogether,
                        modifier = Modifier
                            .padding(top = 4.dp)
                            .graphicsLayer { alpha = (1f - modeProgress.value * 2.2f).coerceIn(0f, 1f) },
                    )
                }
            }

            Column(
                Modifier
                    .fillMaxSize()
                    .padding(top = topInset),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (!poster) {
                    stageHead()
                    Spacer(Modifier.height(8.dp))
                    BoxWithConstraints(
                        Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 28.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        val artSide = minOf(maxWidth, maxHeight, stageSize)
                        Box(
                            Modifier
                                .size(artSide)
                                .onGloballyPositioned { c -> stageRect = c.rectIn(containerCoords[0]) }
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    StageTitleRow(
                        title = metadata?.title.orEmpty(),
                        artist = metadata?.artists?.joinToString { it.name }.orEmpty(),
                        liked = liked,
                        onLike = { playerConnection.toggleLike() },
                        onMore = {
                            menuState.showFloating {
                                PlayerMenu(
                                    editPlayer = editMenuPlayer,
                                    mediaMetadata = metadata,
                                    navController = navController,
                                    playerBottomSheetState = sheet,
                                    onDismiss = menuState::dismiss,
                                )
                            }
                        },
                        onQueue = { mode = if (mode == NowPlayingMode.Queue) NowPlayingMode.Stage else NowPlayingMode.Queue },
                        onArtist = {
                            metadata?.artists?.firstOrNull()?.id?.let { id ->
                                sheet.collapseSoft()
                                navController.navigate("artist/$id")
                            }
                        },
                        modifier = Modifier
                            .padding(horizontal = 28.dp)
                            .graphicsLayer {
                                val p = modeProgress.value
                                alpha = (1f - p * 2.2f).coerceIn(0f, 1f)
                                translationY = -24.dp.toPx() * p
                            },
                    )
                    Spacer(Modifier.height(6.dp))
                    // The controls block reserves its space here; the real one is drawn on top
                    // so it can also sit over the lyrics and queue.
                    val reserved = if (controlsTop > 0f) (height - with(density) { controlsTop.toDp() }) else controlsBlockHeight + bottomInset + 14.dp
                    Spacer(Modifier.height(reserved.coerceAtLeast(0.dp)))
                }
            }

            val headerTop = topInset + 26.dp + 8.dp
            val compactHeaderHeight = if (appearance.softPlayer) 104.dp else 56.dp
            val contentTop = headerTop + compactHeaderHeight
            // collapsed, the list stops just under the grabber
            val headerBlockPx = with(density) { (contentTop - topInset - 32.dp).toPx() }
            SideEffect { queueCollapse.headerBlock = headerBlockPx }
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val p = modeProgress.value
                        alpha = paneOpacity(p)
                    },
            ) {
                if (showOverlay || mode != NowPlayingMode.Stage) {
                    // the queue has no row under it: it runs to the foot of the screen, its last song above the system bar
                    val paneBottom = (height - with(density) { paneControlsTop.toDp() }).coerceAtLeast(0.dp) * (1f - queueCompact.value.coerceIn(0f, 1f))
                    val listPadding = PaddingValues(top = 18.dp, bottom = 56.dp)
                    Box(
                        Modifier
                            .fillMaxSize()
                            .padding(top = contentTop, bottom = paneBottom)
                            .graphicsLayer {
                                val rise = if (appearance.softPlayer && mode == NowPlayingMode.Lyrics && softDockTop > 0f) {
                                    // soft look: the page comes up from the preview line that was tapped
                                    ((softDockTop - contentTop.toPx()) * 0.45f).coerceAtLeast(60.dp.toPx())
                                } else {
                                    60.dp.toPx()
                                }
                                translationY = rise * (1f - modeProgress.value)
                            },
                    ) {
                        // Each pane keeps its own saved state — chiefly its scroll position
                        // — while it is off screen. Crossfade disposes the pane it leaves,
                        // and without this holder the lyrics came back at the very top and
                        // then visibly slid down to the current line every time the user
                        // looked at the queue and back. Purely a state-retention wrapper:
                        // the Crossfade, its timing and the panes themselves are unchanged.
                        val paneStateHolder = rememberSaveableStateHolder()
                        Crossfade(targetState = mode, animationSpec = if (animatePanes) PlayerMotion.queue() else androidx.compose.animation.core.snap(), label = "pane") { pane ->
                            paneStateHolder.SaveableStateProvider(pane) {
                            when (pane) {
                                NowPlayingMode.Lyrics -> LiquidLyricsPane(
                                    metadata = metadata,
                                    positionProvider = positionProvider,
                                    onSeek = { if (controlsEnabled) onSeek(it) },
                                    contentPadding = listPadding,
                                    nestedScrollConnection = paneNestedScroll,
                                    stage = lyricsStage,
                                )

                                // The lyrics fade their own lines at the edges; the queue, which
                                // only moves when it is scrolled, keeps the mask.
                                NowPlayingMode.Queue -> LiquidQueuePane(
                                    contentPadding = PaddingValues(top = 4.dp, bottom = bottomInset + 24.dp),
                                    nestedScrollConnection = paneNestedScroll,
                                    backdrop = playerBackdrop,
                                    enabled = controlsEnabled && mode == NowPlayingMode.Queue,
                                    collapse = queueCollapse,
                                )

                                NowPlayingMode.Stage -> Box(Modifier.fillMaxSize())
                            }
                            }
                        }
                    }
                }

                CompactHeader(
                    title = metadata?.title.orEmpty(),
                    artist = metadata?.artists?.joinToString { it.name }.orEmpty(),
                    liked = liked,
                    onLike = { playerConnection.toggleLike() },
                    onMore = {
                        menuState.showFloating {
                            PlayerMenu(
                                editPlayer = editMenuPlayer,
                                mediaMetadata = metadata,
                                navController = navController,
                                playerBottomSheetState = sheet,
                                onDismiss = menuState::dismiss,
                            )
                        }
                    },
                    onArtworkSlot = { c -> compactRect = c.rectIn(containerCoords[0]) },
                    onClick = { mode = NowPlayingMode.Stage },
                    isPlaying = isPlaying,
                    // the soft look's full lyrics hide the transport, so the header carries play/pause there too
                    onPlayPause = if ((mode == NowPlayingMode.Queue || (appearance.softPlayer && mode == NowPlayingMode.Lyrics)) && controlsEnabled) ({ playerConnection.togglePlayPause() }) else null,
                    modifier = Modifier
                        .padding(top = headerTop)
                        .padding(horizontal = 20.dp)
                        .graphicsLayer {
                            translationY = -queueCollapse.offset
                            alpha = queueHeaderAlpha()
                        },
                )
            }

            val carouselOn = !poster && !appearance.softPlayer
            FlyingArtwork(
                model = hiRes ?: artUrl,
                // The copy that flies up from the mini player lands on this same picture.
                thumbModel = stageCover?.large ?: artUrl,
                stageRect = if (poster) posterRect else stageRect,
                compactRect = compactRect,
                compactLift = { queueCollapse.offset },
                progress = { modeProgress.value },
                playing = isPlaying || !breathePref,
                metadata = metadata,
                animate = isPlaying && sheet.isExpanded && mode == NowPlayingMode.Stage,
                // The Poster is hung at its own pixels and promises never to be enlarged, so the
                // drift and zoom of a living cover are not put on it.
                living = livingPref && !poster,
                motionVideos = motionVideoPref,
                // While the Poster's own picture is on its way, the square clip is not started
                // in its place only to be dropped a moment later for the portrait one.
                videoVisible = sheet.isExpanded && !awaitingPoster,
                glowColor = glowColor,
                glowStrength = glowStrength,
                bleed = poster,
                tall = poster,
                // A clip plays at the pixels it covers: the poster's, or the card's on the stage.
                sharpPx = if (poster) {
                    IntSize(posterRect.width.roundToInt(), posterRect.height.roundToInt())
                } else {
                    stageRect?.let { IntSize(it.width.roundToInt(), it.height.roundToInt()) }
                },
                // The picture changing to Apple's sharper cover eases from the one it replaces.
                dissolve = poster || appleCover != null,
                coverAlpha = queueHeaderAlpha,
                onTap = { if (mode != NowPlayingMode.Stage) mode = NowPlayingMode.Stage },
                swipe = coverSwipe,
                revealedByRight = if (carouselOn) neighbours.second else null,
                revealedByLeft = if (carouselOn) neighbours.first else null,
                onSwipeLeft = if (mode == NowPlayingMode.Stage && controlsEnabled && canSkipPrevious) ({
                    if (carouselOn && neighbours.first != null) playerConnection.seekToPreviousItem(keepPaused = true) else playerConnection.seekToPrevious()
                }) else null,
                onSwipeRight = if (mode == NowPlayingMode.Stage && controlsEnabled && canSkipNext) ({
                    if (carouselOn && neighbours.second != null) playerConnection.seekToNextItem(keepPaused = true) else playerConnection.seekToNext()
                }) else null,
                onDoubleTap = if (mode == NowPlayingMode.Stage) ({
                    // Likes, never un-likes: a double tap is a gesture of approval.
                    if (!liked) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        playerConnection.toggleLike()
                    }
                }) else null,
            )

            val inlineRect = if (poster) posterRect else stageRect
            // the video takes the artwork's exact place and crops to cover it; until its first
            // frame arrives the artwork underneath stays in view
            if (videoTrack != null && sheet.isExpanded && SongVideoState.view == VideoView.Inline && mode == NowPlayingMode.Stage && inlineRect != null) {
                val r = inlineRect
                Box(
                    Modifier
                        .offset { IntOffset(r.left.roundToInt(), r.top.roundToInt()) }
                        .size(with(density) { r.width.toDp() }, with(density) { r.height.toDp() })
                        .graphicsLayer {
                            translationX = coverSwipe.value
                            alpha = queueHeaderAlpha()
                        }
                        .clip(RoundedCornerShape(if (poster) 0.dp else 12.dp * com.shiny.music.ui.liquid.customize.CustomizeLook.coverScale))
                ) {
                    SongVideoSurface(track = videoTrack, slot = VideoSlot.Inline, leader = { playerConnection.player }, modifier = Modifier.fillMaxSize())
                }
            }

            // ---- Poster: the veil over the picture's foot, then the title -----------------
            //
            // Drawn after the picture and before the controls. Both fade out as the picture
            // leaves for the lyrics or the queue, where the blurred field takes the stage back.
            if (poster) {
                val topScrim = remember(appearance.atmosphere) { posterTopScrim(appearance.atmosphere) }
                val stageAlpha = { (1f - modeProgress.value * 2.4f).coerceIn(0f, 1f) }
                // The poster darkens nothing over the cover: its ground carries its own
                // shade, under the type only. What is drawn here is the veil that takes
                // the cover's foot out of focus, and a little shade at the very head for
                // the grabber and the status bar. Two draws, no layer.
                val headPx = with(density) { (topInset + 46.dp).toPx() }
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer { translationX = coverSwipe.value }
                        .drawWithCache {
                            val head = Brush.verticalGradient(
                                0f to Color.Black.copy(alpha = topScrim),
                                1f to Color.Transparent,
                                endY = headPx,
                            )
                            onDrawBehind {
                                with(posterStage) { drawPosterVeil(posterVeilAlpha()) }
                                drawRect(
                                    head,
                                    topLeft = Offset(-size.width * 2f, 0f),
                                    size = Size(size.width * 5f, headPx),
                                    alpha = stageAlpha(),
                                )
                            }
                        }
                )
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = topInset),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) { stageHead() }
                val controlsHeight = if (controlsTop > 0f) {
                    (height - with(density) { controlsTop.toDp() }).coerceAtLeast(0.dp)
                } else {
                    controlsBlockHeight + bottomInset + 14.dp
                }
                // The poster's dissolve is laid out against where the title actually begins,
                // so this box reports it. The fade and the lift on the way to the lyrics are
                // on the row inside, where they cannot move what is measured here.
                Box(
                    Modifier
                        .align(Alignment.BottomStart)
                        .padding(bottom = controlsHeight + 6.dp)
                        .padding(horizontal = 28.dp)
                        .then(
                            if (poster) {
                                Modifier.onGloballyPositioned { c ->
                                    val top = c.rectIn(containerCoords[0]).top
                                    if (kotlin.math.abs(top - posterTitleTop) > 0.5f) posterTitleTop = top
                                }
                            } else {
                                Modifier
                            }
                        )
                ) {
                    StageTitleRow(
                        title = metadata?.title.orEmpty(),
                        artist = metadata?.artists?.joinToString { it.name }.orEmpty(),
                        liked = liked,
                        onLike = { playerConnection.toggleLike() },
                        onMore = {
                            menuState.showFloating {
                                PlayerMenu(
                                    editPlayer = editMenuPlayer,
                                    mediaMetadata = metadata,
                                    navController = navController,
                                    playerBottomSheetState = sheet,
                                    onDismiss = menuState::dismiss,
                                )
                            }
                        },
                        onQueue = { mode = if (mode == NowPlayingMode.Queue) NowPlayingMode.Stage else NowPlayingMode.Queue },
                        onArtist = {
                            metadata?.artists?.firstOrNull()?.id?.let { id ->
                                sheet.collapseSoft()
                                navController.navigate("artist/$id")
                            }
                        },
                        modifier = Modifier
                            .graphicsLayer {
                                alpha = stageAlpha()
                                translationY = -24.dp.toPx() * modeProgress.value
                            },
                    )
                }
            }

            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .then(if (appearance.softPlayer) Modifier.height(AlternateControlsBlockHeight) else Modifier)
                    .onGloballyPositioned { c ->
                        val top = c.rectIn(containerCoords[0]).top
                        // the soft look's panes reach down to its button row instead, reported by the dock
                        if (!appearance.softPlayer) paneControlsTop = top
                        if (queueCompact.value <= 0f || controlsTop == 0f) controlsTop = top
                    }
                    .padding(horizontal = 28.dp)
                    .padding(bottom = bottomInset + 14.dp),
                verticalArrangement = if (appearance.softPlayer) Arrangement.Bottom else Arrangement.Top,
            ) {
                AnimatedVisibility(
                    // the soft look's lyrics and queue both take the whole screen down to the dock's row
                    visible = if (appearance.softPlayer) mode == NowPlayingMode.Stage else mode != NowPlayingMode.Queue,
                    modifier = (if (appearance.softPlayer) Modifier.weight(1f) else Modifier)
                        .graphicsLayer { alpha = transportOpacity(queueCompact.value) },
                    enter = if (animatePanes) fadeIn(PlayerMotion.queue()) + expandVertically(PlayerMotion.queue()) else androidx.compose.animation.EnterTransition.None,
                    exit = if (animatePanes) fadeOut(PlayerMotion.small()) + shrinkVertically(PlayerMotion.queue()) else androidx.compose.animation.ExitTransition.None,
                ) {
                    Column {
                        androidx.compose.runtime.key(metadata?.id) {
                            LiquidScrubber(
                                positionProvider = positionProvider,
                                durationProvider = durationProvider,
                                onSeek = onSeek,
                                enabled = controlsEnabled,
                            )
                        }
                        Spacer(Modifier.height(if (appearance.softPlayer) 16.dp else 20.dp))
                        if (appearance.softPlayer) Spacer(Modifier.weight(1f))
                        LiquidTransport(
                            isPlaying = isPlaying,
                            canSkipPrevious = canSkipPrevious,
                            canSkipNext = canSkipNext,
                            onPrevious = { playerConnection.seekToPrevious() },
                            onPlayPause = { playerConnection.togglePlayPause() },
                            onNext = { playerConnection.seekToNext() },
                            enabled = controlsEnabled,
                        )
                        if (showVolume && !appearance.softPlayer) {
                            Spacer(Modifier.height(18.dp))
                            LiquidVolumeSlider()
                        }
                        Spacer(Modifier.height(if (appearance.softPlayer) 6.dp else 20.dp))
                    }
                }
                // the queue keeps no row of buttons under it
                if (appearance.softPlayer) AnimatedVisibility(
                    visible = mode != NowPlayingMode.Queue,
                    modifier = Modifier.graphicsLayer { alpha = transportOpacity(queueCompact.value) },
                    enter = if (animatePanes) fadeIn(PlayerMotion.queue()) + expandVertically(PlayerMotion.queue()) else androidx.compose.animation.EnterTransition.None,
                    exit = if (animatePanes) fadeOut(PlayerMotion.small()) + shrinkVertically(PlayerMotion.queue()) else androidx.compose.animation.ExitTransition.None,
                ) {
                    SoftLyricsDock(
                        metadata = metadata,
                        positionProvider = positionProvider,
                        mode = mode,
                        onLyrics = { mode = if (mode == NowPlayingMode.Lyrics) NowPlayingMode.Stage else NowPlayingMode.Lyrics },
                        onOutput = { showOutputSheet = true },
                        onQueue = { mode = if (mode == NowPlayingMode.Queue) NowPlayingMode.Stage else NowPlayingMode.Queue },
                        onRowPlaced = { c ->
                            val top = c.rectIn(containerCoords[0]).top
                            if (kotlin.math.abs(top - paneControlsTop) > 0.5f) paneControlsTop = top
                            if (mode == NowPlayingMode.Stage) softDockTop = top
                        },
                    )
                } else AnimatedVisibility(
                    visible = mode != NowPlayingMode.Queue,
                    modifier = Modifier.graphicsLayer { alpha = transportOpacity(queueCompact.value) },
                    enter = if (animatePanes) fadeIn(PlayerMotion.queue()) + expandVertically(PlayerMotion.queue()) else androidx.compose.animation.EnterTransition.None,
                    exit = if (animatePanes) fadeOut(PlayerMotion.small()) + shrinkVertically(PlayerMotion.queue()) else androidx.compose.animation.ExitTransition.None,
                ) {
                    NowPlayingUtilityRow(
                        lyricsActive = mode == NowPlayingMode.Lyrics,
                        queueActive = mode == NowPlayingMode.Queue,
                        onLyrics = { mode = if (mode == NowPlayingMode.Lyrics) NowPlayingMode.Stage else NowPlayingMode.Lyrics },
                        onOutput = { showOutputSheet = true },
                        onQueue = { mode = if (mode == NowPlayingMode.Queue) NowPlayingMode.Stage else NowPlayingMode.Queue },
                    )
                }
            }

            if (togetherState.isLive && floatReactions && together != null) {
                TogetherReactionsLayer(session = together, modifier = Modifier.fillMaxSize())
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = videoTrack != null && SongVideoState.view == VideoView.Full,
                enter = fadeIn(tween(320)) + androidx.compose.animation.scaleIn(tween(320), initialScale = 0.96f),
                exit = fadeOut(tween(240)) + androidx.compose.animation.scaleOut(tween(240), targetScale = 0.96f),
            ) {
                val shown = remember { mutableStateOf(videoTrack) }
                videoTrack?.let { shown.value = it }
                FullVideo(track = shown.value ?: return@AnimatedVisibility, leader = { playerConnection.player }, onClose = { SongVideoState.view = VideoView.Inline })
            }
        }
    }
}

/** How far the stage artwork settles back while paused. */
private const val PausedArtworkScale = 0.82f

// The alternate poster stays nearly still when paused; it settles instead of springing back.
private const val SoftPausedArtworkScale = 0.96f

private val SoftTitleStyle = PlayerType.stageTitle.copy(fontSize = 24.sp, lineHeight = 29.sp, fontWeight = FontWeight.Bold)
private val SoftArtistStyle = PlayerType.stageArtist.copy(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold)

/** The height the controls block occupies, used to reserve room for it on the stage. */
private val ControlsBlockHeight: Dp = 30.dp + 18.dp + 14.dp + 104.dp + 12.dp + 30.dp + 16.dp + 48.dp

/** The expanded space below the alternate timeline: flat transport, then the queue peek. */
private val AlternateControlsBlockHeight: Dp = 384.dp

/** About how tall the title row is, for laying out the poster before the row has been measured. */
private val PosterTitleHeight: Dp = 112.dp

@Composable
private fun StageTitleRow(
    title: String,
    artist: String,
    liked: Boolean,
    onLike: () -> Unit,
    onMore: () -> Unit,
    onQueue: () -> Unit,
    onArtist: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val soft = LocalShinyAppearance.current.softPlayer
    Column(modifier.fillMaxWidth()) {
        Crossfade(
            targetState = title to artist,
            animationSpec = PlayerMotion.small(),
            modifier = Modifier.fillMaxWidth(),
            label = "stageTitle",
        ) { (shownTitle, shownArtist) ->
            Column {
                Text(
                    text = shownTitle,
                    modifier = Modifier.titleMarquee(),
                    style = if (soft) SoftTitleStyle else PlayerType.stageTitle,
                    color = if (soft) SoftInk.title else NowPlayingInk.primary,
                    maxLines = 1,
                    softWrap = false,
                )
                Spacer(Modifier.height(2.dp))
                val interaction = remember { MutableInteractionSource() }
                Text(
                    text = shownArtist,
                    style = if (soft) SoftArtistStyle else PlayerType.stageArtist,
                    color = if (soft) SoftInk.artist else stageMetadataInk(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.combinedClickable(interactionSource = interaction, indication = null, onClick = onArtist),
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = PlayerSpace.xs),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StageGlassButton(
                icon = if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                label = stringResource(if (liked) R.string.liked else R.string.like),
                iconSize = 20.dp,
                onClick = onLike,
            )
            Spacer(Modifier.width(PlayerSpace.s))
            Box {
                StageGlassButton(
                    icon = Icons.Rounded.MoreHoriz,
                    label = stringResource(R.string.liquid_more_options),
                    iconSize = 22.dp,
                    onClick = onMore,
                )
            }
        }
    }
}

@Composable
internal fun StageGlassButton(icon: ImageVector, label: String, iconSize: Dp, onClick: () -> Unit) {
    if (LocalShinyAppearance.current.softPlayer) {
        FrostIconButton(icon = icon, label = label, iconSize = iconSize, onClick = onClick)
        return
    }
    Box(Modifier.size(QueueMetrics.target), contentAlignment = Alignment.Center) {
        GlassIconButton(
            icon = icon,
            onClick = onClick,
            size = 40.dp,
            iconSize = iconSize,
            kind = GlassKind.Clear,
            tint = Color.White,
            contentDescription = label,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CompactHeader(
    title: String,
    artist: String,
    liked: Boolean,
    onLike: () -> Unit,
    onMore: () -> Unit,
    onArtworkSlot: (LayoutCoordinates) -> Unit,
    onClick: () -> Unit,
    isPlaying: Boolean,
    onPlayPause: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val soft = LocalShinyAppearance.current.softPlayer
    val interaction = remember { MutableInteractionSource() }
    if (soft) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .height(104.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(52.dp)
                        .onGloballyPositioned { onArtworkSlot(it) },
                )
                Crossfade(
                    targetState = title to artist,
                    animationSpec = PlayerMotion.small(),
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = PlayerSpace.m)
                        .combinedClickable(interactionSource = interaction, indication = null, onClick = onClick),
                    label = "softCompactTitle",
                ) { (shownTitle, shownArtist) ->
                    Column {
                        Text(shownTitle, style = LiquidTypography.headline, color = SoftInk.title, maxLines = 1, softWrap = false, modifier = Modifier.titleMarquee())
                        Text(shownArtist, style = LiquidTypography.subheadline, color = SoftInk.artist, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HeaderIcon(
                    icon = if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    label = stringResource(R.string.like),
                    state = if (liked) stringResource(R.string.liked) else null,
                    onClick = onLike,
                )
                if (onPlayPause != null) {
                    HeaderIcon(
                        icon = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        label = stringResource(if (isPlaying) R.string.pause else R.string.play),
                        onClick = onPlayPause,
                    )
                }
                HeaderIcon(
                    icon = Icons.Rounded.MoreHoriz,
                    label = stringResource(R.string.liquid_more_options),
                    onClick = onMore,
                )
            }
        }
        return
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(52.dp)
                .onGloballyPositioned { onArtworkSlot(it) }
        )
        Crossfade(
            targetState = title to artist,
            animationSpec = PlayerMotion.small(),
            modifier = Modifier
                .weight(1f)
                .padding(start = PlayerSpace.m, end = PlayerSpace.xs)
                .combinedClickable(interactionSource = interaction, indication = null, onClick = onClick),
            label = "compactTitle",
        ) { (shownTitle, shownArtist) ->
            Column {
                Text(shownTitle, style = LiquidTypography.headline, color = NowPlayingInk.primary, maxLines = 1, softWrap = false, modifier = Modifier.titleMarquee())
                Text(shownArtist, style = LiquidTypography.subheadline, color = stageMetadataInk(), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        HeaderIcon(
            icon = if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            label = stringResource(R.string.like),
            state = if (liked) stringResource(R.string.liked) else null,
            onClick = onLike,
        )
        if (onPlayPause != null) {
            HeaderIcon(
                icon = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                label = stringResource(if (isPlaying) R.string.pause else R.string.play),
                onClick = onPlayPause,
            )
        }
        HeaderIcon(
            icon = Icons.Rounded.MoreHoriz,
            label = stringResource(R.string.liquid_more_options),
            onClick = onMore,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HeaderIcon(icon: ImageVector, label: String, onClick: () -> Unit, state: String? = null) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Box(
        Modifier
            .size(QueueMetrics.target)
            .combinedClickable(interactionSource = interaction, indication = null, onClick = onClick)
            .semantics {
                role = Role.Button
                contentDescription = label
                if (state != null) stateDescription = state
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(40.dp)
                .background(Color.White.copy(alpha = if (pressed) 0.2f else 0.1f), CircleShape)
        )
        Icon(icon, null, tint = NowPlayingInk.primary, modifier = Modifier.size(20.dp))
    }
}

/**
 * One artwork, laid out between the stage rect and the compact header rect by the mode
 * transition's progress. Its position is resolved at layout time, so the flight
 * relayouts one box per frame and recomposes nothing. On the stage it breathes with
 * playback — full size while playing, settling back when paused — like the Music app.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FlyingArtwork(
    model: Any?,
    thumbModel: String?,
    stageRect: Rect?,
    compactRect: Rect?,
    progress: () -> Float,
    /** How far the compact header has scrolled up with the queue, in px. */
    compactLift: () -> Float = { 0f },
    playing: Boolean,
    onTap: () -> Unit,
    metadata: com.shiny.music.models.MediaMetadata?,
    animate: Boolean,
    living: Boolean,
    motionVideos: Boolean,
    videoVisible: Boolean,
    glowColor: State<Color>,
    glowStrength: Float,
    /** Hung edge to edge, without a card: the Poster. */
    bleed: Boolean,
    tall: Boolean = false,
    sharpPx: IntSize? = null,
    dissolve: Boolean = false,
    coverAlpha: () -> Float = { 1f },
    swipe: CoverSwipe? = null,
    onSwipeLeft: (() -> Unit)? = null,
    onSwipeRight: (() -> Unit)? = null,
    onDoubleTap: (() -> Unit)? = null,
    revealedByRight: CarouselCover? = null,
    revealedByLeft: CarouselCover? = null,
) {
    val density = LocalDensity.current
    val expansion = LocalPlayerExpansion.current
    val soft = LocalShinyAppearance.current.softPlayer
    val pausedScale = if (soft) SoftPausedArtworkScale else PausedArtworkScale
    val cardCorner = (if (soft) 10.dp else 12.dp) * com.shiny.music.ui.liquid.customize.CustomizeLook.coverScale
    val carousel = swipe != null && !bleed && !soft
    val geometry = remember { CarouselGeometry() }
    // A full-poster cover does not settle back on pause: there is nothing behind it to reveal,
    // so the breathe would only show a band of background around the edges.
    val restScale by animateFloatAsState(
        targetValue = if (bleed || playing) 1f else pausedScale,
        animationSpec = if (soft) tween(400, easing = FastOutSlowInEasing) else spring(dampingRatio = 0.62f, stiffness = 210f),
        label = "artRest",
    )
    val interaction = remember { MutableInteractionSource() }
    val restState = rememberUpdatedState(restScale)
    if (swipe != null) {
        SideEffect {
            swipe.songKey = metadata?.id
            swipe.revealedByRight = if (carousel) revealedByRight else null
            swipe.revealedByLeft = if (carousel) revealedByLeft else null
            swipe.landing = if (carousel) ({ geometry.distance(restState.value, pausedScale) }) else ({ 0f })
        }
    }
    val sideVisible = {
        if (expansion?.isFlying() == true) 0f else (1f - progress() * 4f).coerceIn(0f, 1f) * coverAlpha()
    }
    Layout(
        content = {
            Box(
                Modifier
                    .then(
                        if (swipe != null) {
                            Modifier
                                .coverSwipe(swipe, onSwipeLeft, onSwipeRight)
                                .graphicsLayer {
                                    translationX = swipe.value
                                    if (carousel) {
                                        val d = geometry.distance(restScale, pausedScale)
                                        val s = if (d > 0f) lerp(1f, CarouselSideScale, (abs(swipe.value) / d).coerceIn(0f, 1f)) else 1f
                                        scaleX = s
                                        scaleY = s
                                    } else if (!bleed) {
                                        val s = 1f - swipe.progress() * 0.07f
                                        scaleX = s
                                        scaleY = s
                                    }
                                }
                        } else {
                            Modifier
                        }
                    )
                    // Before the clipping layer, so the light spills past the cover's edge.
                    // It follows the cover's settle, dims with it on pause, and is gone
                    // by the time the cover reaches the lyrics / queue header.
                    .then(
                        if (glowStrength > 0f) {
                            Modifier.artworkGlow(
                                color = glowColor,
                                strength = {
                                    (if (expansion?.isFlying() == true) 0f else glowStrength) *
                                        glowPauseFactor(restScale, pausedScale) *
                                        (1f - progress() * 2.5f).coerceAtLeast(0f) *
                                        (1f - (swipe?.progress() ?: 0f) * 1.6f).coerceAtLeast(0f)
                                },
                                sizeFactor = { lerp(restScale, 1f, progress()) },
                            )
                        } else {
                            Modifier
                        }
                    )
                    .graphicsLayer {
                        val p = progress()
                        val s = lerp(restScale, 1f, p)
                        scaleX = s
                        scaleY = s
                        alpha = coverAlpha()
                        // The mode spring is underdamped, so it settles *through* its
                        // target: the flight is allowed that overshoot, but anything read
                        // off it that has a floor is not. An edge-to-edge picture rests at
                        // corner 0, and a corner a fraction of a pixel below it throws.
                        val t = p.coerceIn(0f, 1f)
                        // Hung edge to edge there is no card to raise: the shadow and the
                        // rounding arrive as the cover shrinks into the lyrics header, not before.
                        val restElevation = when {
                            bleed -> 0f
                            soft -> if (playing) 16.dp.toPx() else 10.dp.toPx()
                            playing -> 30.dp.toPx()
                            else -> 14.dp.toPx()
                        }
                        shadowElevation = if (expansion?.isFlying() == true) 0f else with(density) { lerp(restElevation, 6.dp.toPx(), t) }
                        val restCorner = if (bleed) 0f else cardCorner.toPx()
                        val corner = with(density) { lerp(restCorner, (8.dp * com.shiny.music.ui.liquid.customize.CustomizeLook.coverScale).toPx(), t) }
                        shape = RoundedCornerShape(corner)
                        clip = true
                        ambientShadowColor = Color.Black
                        spotShadowColor = Color.Black
                    }
                    .playerArtworkAnchor(
                        anchor = ArtworkAnchor.Full,
                        model = thumbModel,
                        cornerRadius = if (bleed) 0.dp else cardCorner,
                        followsSheet = true,
                    )
                    // Without onDoubleClick a tap fires at once; with it, only on the stage,
                    // where a single tap does nothing and so waiting for a second costs nothing.
                    .combinedClickable(
                        interactionSource = interaction,
                        indication = null,
                        onClick = onTap,
                        onDoubleClick = onDoubleTap,
                    ),
            ) {
                LivingArtwork(
                    model = model,
                    metadata = metadata,
                    animate = animate,
                    living = living,
                    motionVideos = motionVideos,
                    videoVisible = videoVisible,
                    modifier = Modifier.fillMaxSize(),
                    dissolve = dissolve,
                    tall = tall,
                    sharpPx = sharpPx,
                )
            }
            if (carousel && swipe != null) {
                val ghost = swipe.ghost
                val slots = buildList {
                    if (ghost != null) add(ghost to SlotRole.Ghost)
                    revealedByRight?.let { add(it to SlotRole.Left) }
                    revealedByLeft?.let { add(it to SlotRole.Right) }
                }
                for ((cover, role) in slots) {
                    key(cover.id) {
                        CarouselPoster(
                            cover = cover,
                            role = role,
                            swipe = swipe,
                            geometry = geometry,
                            rest = { restState.value },
                            pausedScale = pausedScale,
                            corner = cardCorner,
                            visible = sideVisible,
                        )
                    }
                }
            }
        },
    ) { measurables, constraints ->
        swipe?.travel = constraints.maxWidth.toFloat()
        val s = stageRect
        val c = compactRect
        if (s == null) {
            val p = measurables.first().measure(Constraints.fixed(0, 0))
            return@Layout layout(constraints.maxWidth, constraints.maxHeight) { p.place(0, 0) }
        }
        val t = if (c == null) 0f else progress()
        val target = c?.translate(0f, -compactLift()) ?: s
        val left = lerp(s.left, target.left, t)
        val top = lerp(s.top, target.top, t)
        val w = lerp(s.width, target.width, t).roundToInt().coerceAtLeast(1)
        val h = lerp(s.height, target.height, t).roundToInt().coerceAtLeast(1)
        val placeable = measurables.first().measure(Constraints.fixed(w, h))
        val fixed = Constraints.fixed(s.width.roundToInt().coerceAtLeast(1), s.height.roundToInt().coerceAtLeast(1))
        val slots = if (measurables.size > 1) measurables.drop(1).map { it.measure(fixed) } else emptyList()
        geometry.width = s.width
        geometry.edge = maxOf(s.center.x, constraints.maxWidth - s.center.x)
        geometry.gap = CarouselGap.toPx()
        layout(constraints.maxWidth, constraints.maxHeight) {
            placeable.place(left.roundToInt(), top.roundToInt())
            slots.forEach { it.place(s.left.roundToInt(), s.top.roundToInt()) }
        }
    }
}

private val CarouselGap = 16.dp

internal const val CarouselSideScale = 0.86f

private class CarouselGeometry {
    var width = 0f
    var edge = 0f
    var gap = 0f

    fun distance(rest: Float, pausedScale: Float): Float {
        if (width <= 0f) return 0f
        val side = width * rest * CarouselSideScale / 2f
        val paused = width * rest / 2f + gap + side
        val hidden = maxOf(edge + side + gap, paused)
        val pausedness = ((1f - rest) / (1f - pausedScale)).coerceIn(0f, 1f)
        return lerp(hidden, paused, pausedness)
    }
}

private enum class SlotRole { Ghost, Left, Right }

@Composable
private fun CarouselPoster(
    cover: CarouselCover,
    role: SlotRole,
    swipe: CoverSwipe,
    geometry: CarouselGeometry,
    rest: () -> Float,
    pausedScale: Float,
    corner: Dp,
    visible: () -> Float,
) {
    Box(
        Modifier.graphicsLayer {
            val r = rest()
            val d = geometry.distance(r, pausedScale)
            val x = swipe.value
            val shown = visible()
            if (d <= 0f) {
                alpha = 0f
                return@graphicsLayer
            }
            val side = r * CarouselSideScale
            when (role) {
                SlotRole.Ghost -> {
                    val s = r * lerp(1f, CarouselSideScale, (abs(x) / d).coerceIn(0f, 1f))
                    translationX = x
                    scaleX = s
                    scaleY = s
                    alpha = swipe.ghostAlpha * shown
                }
                SlotRole.Left, SlotRole.Right -> {
                    val toward = if (role == SlotRole.Left) x else -x
                    val t = (toward / d).coerceIn(0f, 1f)
                    val s = lerp(side, r, t)
                    translationX = if (role == SlotRole.Left) x - d else x + d
                    scaleX = s
                    scaleY = s
                    val pausedness = ((1f - r) / (1f - pausedScale)).coerceIn(0f, 1f)
                    val idle = pausedness < 0.002f && abs(x) < 0.5f
                    alpha = if (idle) 0f else shown * (1f - swipe.ghostAlpha)
                    shadowElevation = 10.dp.toPx()
                }
            }
            shape = RoundedCornerShape(corner)
            clip = true
            ambientShadowColor = Color.Black
            spotShadowColor = Color.Black
        }
    ) {
        Artwork(
            model = cover.model,
            shape = RoundedCornerShape(0),
            hairline = false,
            scaleCorners = false,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/**
 * The Now Playing artwork, as the background and the glow read it: one decode, one
 * palette and one pre-blurred field per artwork, cached, and held on the previous
 * artwork's answer until the next one is ready.
 */
@Composable
internal fun rememberNowPlayingBackdrop(artworkUrl: String?): State<PlayerBackdrop> {
    val source = rememberPlayerBackdrop(
        thumbnailUrl = artworkUrl,
        style = PlayerBackgroundStyle.APPLE_MUSIC,
        fallbackColor = Color(0xFF202024).toArgb(),
    )
    val colors = com.shiny.music.ui.liquid.Liquid.colors
    // The image field stays cached. Only remap the four swatches when the theme changes.
    return remember(source, colors) {
        androidx.compose.runtime.derivedStateOf {
            val item = source.value
            val stops = item.stageColors
            if (!colors.themed || stops.size < 4) return@derivedStateOf item
            val palette = colors.artworkPalette(item.cover ?: com.shiny.music.ui.liquid.ArtworkTones(
                stops[0], stops[1], stops[3], item.isMonochrome,
            ))
            val t = palette.tones
            val middle = lerp(t.vivid, t.accent, .62f)
            item.copy(
                gradient = listOf(t.vivid, middle, t.deep),
                stageColors = listOf(t.deep, t.vivid, middle, t.accent),
                halo = item.halo?.let { lerp(it, t.vivid, .54f) },
                metadataInk = palette.metadata,
            )
        }
    }
}

internal val LocalStageInk = androidx.compose.runtime.compositionLocalOf { NowPlayingInk.secondary }

@Composable
internal fun stageMetadataInk(): Color = androidx.compose.animation.animateColorAsState(
    LocalStageInk.current,
    if (artworkMotion()) tween(420) else androidx.compose.animation.core.snap(),
    label = "stageMetadata",
).value

/**
 * The artwork, dissolved into a field of its own colour: the soft blurred copy drawn huge
 * and turned very slowly while music plays — the Music app's living backdrop — under a
 * scrim deep enough for white type on any cover.
 */
@Composable
internal fun NowPlayingBackground(
    artworkUrl: String?,
    playing: Boolean,
    modifier: Modifier = Modifier,
) {
    NowPlayingBackground(
        backdrop = rememberNowPlayingBackdrop(artworkUrl),
        playing = playing,
        modifier = modifier,
    )
}

/**
 * [NowPlayingBackground] over an already-remembered [backdrop].
 *
 * The Atmosphere setting decides how much of the artwork reaches the stage. Balanced is
 * the background Shiny has always drawn; Soft and Immersive only move the scrim and the
 * field's saturation, both fixed per artwork, so they cost nothing per frame. Off draws
 * what a song without artwork has always had — and on AMOLED, that is true black.
 */
@Composable
internal fun NowPlayingBackground(
    backdrop: State<PlayerBackdrop>,
    playing: Boolean,
    modifier: Modifier = Modifier,
) {
    val appearance = LocalShinyAppearance.current
    if (appearance.softPlayer) {
        SoftBackground(backdrop = backdrop, playing = playing, modifier = modifier)
        return
    }
    val atmosphere = appearance.atmosphere
    val showField = atmosphere != Atmosphere.Off
    val current = backdrop.value

    // The field is a heavy blur, so its slow turn is stepped at ~25 fps: the steps are
    // invisible, and the window (and every glass button refracting it) redraws at less
    // than half the rate a per-frame animation would force.
    val drift = remember { mutableFloatStateOf(0f) }
    val motionSpeed = com.shiny.music.ui.liquid.customize.CustomizeLook.effectiveSpeed
    LaunchedEffect(playing && showField, motionSpeed) {
        if (playing && showField && motionSpeed > 0f) {
            var last = withFrameMillis { it }
            while (isActive) {
                delay(40)
                val now = withFrameMillis { it }
                drift.floatValue = (drift.floatValue + (now - last) * motionSpeed * 360f / 90_000f) % 360f
                last = now
            }
        }
    }
    val base = if (showField) {
        current.stageColors.getOrNull(0) ?: current.gradient.firstOrNull() ?: NeutralStage
    } else {
        NeutralStage
    }
    val balancedScrim = remember(base) { balancedScrimFor(base) }
    val scrim = atmosphereScrim(atmosphere, balancedScrim)
    val fieldFilter = remember(atmosphere) {
        atmosphereSaturation(atmosphere)?.let { ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(it) }) }
    }
    val fieldAlpha = when (atmosphere) {
        Atmosphere.Off -> 0f
        Atmosphere.Soft -> 0.28f
        Atmosphere.Balanced -> 0.44f
        Atmosphere.Immersive -> 0.58f
    }
    // With no field on screen, AMOLED keeps the stage black instead of a lifted grey.
    val ground = if (appearance.amoled && (!showField || current.field == null)) {
        Color.Black
    } else if (showField && current.stageColors.isNotEmpty()) {
        current.stageColors[0]
    } else {
        lerp(base, Color.Black, 0.72f)
    }

    // While the field is still — paused or motion off — it is drawn once into
    // a cached layer and every later frame reuses that image, so anything that moves over
    // the player (seekbar ticks or lyrics) avoids re-blending the mesh every frame.
    val still = !(playing && showField)
    Box(
        modifier
            .graphicsLayer { compositingStrategy = if (still) CompositingStrategy.Offscreen else CompositingStrategy.Auto }
            .background(ground)
    ) {
        Crossfade(
            targetState = if (showField) current else PlayerBackdrop.Empty,
            animationSpec = if (artworkMotion()) tween(420) else androidx.compose.animation.core.snap(),
            label = "npBackdrop",
        ) { b ->
            val itemGround = if (appearance.amoled && b.field == null) {
                Color.Black
            } else {
                b.stageColors.getOrNull(0) ?: ground
            }
            val field = b.field
            Box(
                Modifier
                    .fillMaxSize()
                    .background(itemGround)
            ) {
                if (field != null) {
                    // Single enriched artwork field rotated gently across the stage so blurred
                    // highlights avoid turning into a uniform muddy mid-tone.
                    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        val side = maxOf(maxWidth, maxHeight)
                        Image(
                            bitmap = field,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            colorFilter = fieldFilter,
                            modifier = Modifier
                                .requiredSize(side * 1.25f)
                                .graphicsLayer {
                                    rotationZ = drift.floatValue
                                    alpha = fieldAlpha
                                    compositingStrategy = CompositingStrategy.ModulateAlpha
                                },
                        )
                    }
                }
                val stage = b.stageColors
                if (stage.size >= 4) {
                    val monoScale = if (b.isMonochrome) 0.50f else 1f
                    val primaryAlpha = when (atmosphere) {
                        Atmosphere.Off -> 0f
                        Atmosphere.Soft -> 0.38f
                        Atmosphere.Balanced -> 0.62f
                        Atmosphere.Immersive -> 0.78f
                    } * monoScale
                    val accentAlpha = when (atmosphere) {
                        Atmosphere.Off -> 0f
                        Atmosphere.Soft -> 0.26f
                        Atmosphere.Balanced -> 0.45f
                        Atmosphere.Immersive -> 0.60f
                    } * (if (b.isMonochrome) 0.45f else 1f)
                    val secondaryAlpha = when (atmosphere) {
                        Atmosphere.Off -> 0f
                        Atmosphere.Soft -> 0.32f
                        Atmosphere.Balanced -> 0.54f
                        Atmosphere.Immersive -> 0.68f
                    } * monoScale
                    val primaryOrb = stage[1]
                    val secondaryOrb = stage[2]
                    val accentOrb = stage[3]
                    Canvas(Modifier.fillMaxSize()) {
                        val w = size.width
                        val h = size.height
                        val maxDim = maxOf(w, h)
                        val angle = drift.floatValue * 0.017453292f + b.phase

                        val c1 = Offset(
                            x = w * 0.24f + w * 0.14f * cos(angle),
                            y = h * 0.22f + h * 0.10f * sin(angle * 0.85f),
                        )
                        val r1 = maxDim * 0.78f
                        drawCircle(
                            brush = Brush.radialGradient(
                                0f to primaryOrb.copy(alpha = primaryAlpha),
                                0.55f to primaryOrb.copy(alpha = primaryAlpha * 0.42f),
                                1f to Color.Transparent,
                                center = c1,
                                radius = r1,
                            ),
                            radius = r1,
                            center = c1,
                        )

                        val c2 = Offset(
                            x = w * 0.80f + w * 0.13f * sin(angle * 1.15f + 1.2f),
                            y = h * 0.30f + h * 0.12f * cos(angle * 0.9f + 0.7f),
                        )
                        val r2 = maxDim * 0.66f
                        drawCircle(
                            brush = Brush.radialGradient(
                                0f to accentOrb.copy(alpha = accentAlpha),
                                0.55f to accentOrb.copy(alpha = accentAlpha * 0.38f),
                                1f to Color.Transparent,
                                center = c2,
                                radius = r2,
                            ),
                            radius = r2,
                            center = c2,
                        )

                        val c3 = Offset(
                            x = w * 0.50f + w * 0.16f * cos(angle * 0.75f + 2.4f),
                            y = h * 0.78f + h * 0.09f * sin(angle * 1.1f + 1.9f),
                        )
                        val r3 = maxDim * 0.82f
                        drawCircle(
                            brush = Brush.radialGradient(
                                0f to secondaryOrb.copy(alpha = secondaryAlpha),
                                0.55f to secondaryOrb.copy(alpha = secondaryAlpha * 0.40f),
                                1f to Color.Transparent,
                                center = c3,
                                radius = r3,
                            ),
                            radius = r3,
                            center = c3,
                        )
                    }
                }
            }
        }
        val overlay = remember(scrim, ground) {
            Brush.verticalGradient(
                0f to Color.Black.copy(alpha = (scrim * 0.85f).coerceIn(0f, 1f)),
                0.20f to Color.Transparent,
                0.56f to Color.Transparent,
                0.84f to ground.copy(alpha = 0.45f),
                1f to Color.Black.copy(alpha = (scrim + 0.20f).coerceIn(0f, 1f)),
            )
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(overlay)
        )
    }
}

/** The stage colour of a song without artwork, before the scrim. */
private val NeutralStage = Color(0xFF2A2A30)

/**
 * The scrim Shiny draws over this artwork's own colour, from how bright that colour is.
 */
internal fun balancedScrimFor(base: Color): Float = if (base.luminance() > 0.45f) 0.28f else 0.16f

/**
 * This node's rect in [container]'s space. Both live inside the sheet's translated layer,
 * so measuring between them cancels the sheet's own movement out of the flight path.
 */
private fun LayoutCoordinates.rectIn(container: LayoutCoordinates?): Rect {
    val origin = if (container != null && container.isAttached && isAttached) {
        container.localPositionOf(this, Offset.Zero)
    } else {
        positionInRoot()
    }
    return Rect(origin, androidx.compose.ui.geometry.Size(size.width.toFloat(), size.height.toFloat()))
}
