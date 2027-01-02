package com.shiny.music.ui.liquid.shell

import com.shiny.music.ui.liquid.player.titleMarquee
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import com.shiny.music.ui.liquid.artworkMotion
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import com.shiny.music.constants.DataSaverEnabledKey
import com.shiny.music.utils.rememberPreference
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.layout
import androidx.compose.ui.util.lerp
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import com.shiny.music.ui.liquid.screens.LocalSearchFlight
import com.shiny.music.ui.liquid.screens.SearchFlight
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.shiny.music.LocalPlayerConnection
import com.shiny.music.R
import com.shiny.music.ui.component.backdrop.Backdrop
import com.shiny.music.ui.liquid.Artwork
import com.shiny.music.ui.liquid.GlassKind
import com.shiny.music.ui.liquid.Liquid
import com.shiny.music.ui.liquid.LiquidTypography
import com.shiny.music.ui.liquid.LocalLiquidBackdrop
import com.shiny.music.ui.liquid.glassPressScale
import com.shiny.music.ui.liquid.liquidGlass
import com.shiny.music.ui.liquid.opticalGlassEnabled
import com.shiny.music.ui.liquid.opticalPanel
import com.shiny.music.ui.liquid.opticalMotionEnabled
import com.shiny.music.ui.liquid.lensTravel
import com.shiny.music.ui.liquid.rememberGlassPress
import com.shiny.music.ui.player.ArtworkAnchor
import com.shiny.music.ui.player.playerArtworkAnchor
import com.shiny.music.ui.theme.pressScale
import androidx.compose.runtime.mutableFloatStateOf
import androidx.lifecycle.repeatOnLifecycle
import com.shiny.music.extensions.metadata
import com.shiny.music.ui.utils.resize
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

val TabBarHeight = 62.dp
val AccessoryHeight = 54.dp
val ChromeGap = 8.dp
private val HomeChrome = androidx.compose.runtime.compositionLocalOf { false }
private val TabLabelGap = 2.dp

@Immutable
data class LiquidTab(
    val route: String,
    val label: String,
    val icon: ImageVector,
)

/**
 * The floating chrome: tab capsule, search button and the mini player accessory, all
 * Liquid Glass over [backdrop] (the NavHost's recorded content).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LiquidTabBar(
    tabs: List<LiquidTab>,
    selectedRoute: String?,
    searchRoute: String?,
    indicatorProgress: (() -> Float)? = null,
    indicatorDragStart: (() -> Unit)? = null,
    indicatorDragDelta: ((Float, Float) -> Unit)? = null,
    indicatorDragEnd: ((Float) -> Unit)? = null,
    indicatorDragCancel: (() -> Unit)? = null,
    onTabClick: (LiquidTab, Boolean) -> Unit,
    onSearchClick: (Boolean) -> Unit,
    backdrop: Backdrop,
    chromeState: LiquidChromeState,
    showTabs: Boolean,
    showAccessory: Boolean,
    onAccessoryClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Liquid.colors
    val selectedIndex = tabs.indexOfFirst { it.route == selectedRoute }
    val animateChrome = com.shiny.music.ui.liquid.artworkMotion()
    val searchSelected = searchRoute != null && selectedRoute == searchRoute
    val fullWidth = remember { IntArray(1) }
    val guarded by remember(chromeState) { androidx.compose.runtime.derivedStateOf { chromeControlsLocked(chromeState.progress) } }
    val fold = remember(chromeState) { { chromeFold(chromeState.progress) } }
    val onHome = selectedRoute == com.shiny.music.ui.screens.Screens.Home.route
    CompositionLocalProvider(LocalLiquidBackdrop provides backdrop, HomeChrome provides onHome) {
        Layout(
            modifier = modifier.fillMaxWidth().then(
                if (onHome) Modifier.drawBehind {
                    drawRect(Brush.verticalGradient(listOf(Color.Transparent, colors.background.copy(alpha = .62f))))
                } else Modifier
            ),
            content = {
                if (showTabs) {
                    TabCapsule(
                        tabs = tabs,
                        selectedIndex = selectedIndex,
                        indicatorProgress = indicatorProgress,
                        indicatorDragStart = indicatorDragStart,
                        indicatorDragDelta = indicatorDragDelta,
                        indicatorDragEnd = indicatorDragEnd,
                        indicatorDragCancel = indicatorDragCancel,
                        collapse = fold,
                        expandedWidth = { fullWidth[0] },
                        guarded = guarded,
                        expand = chromeState::expand,
                        onTabClick = { tab, reselect ->
                            chromeState.expand()
                            onTabClick(tab, reselect)
                        },
                        modifier = Modifier.layoutId("tabs"),
                    )
                    if (searchRoute != null) {
                        SearchOrb(
                            selected = searchSelected,
                            onClick = { chromeState.expand(); onSearchClick(searchSelected) },
                            modifier = Modifier.layoutId("search"),
                        )
                    }
                }
                AnimatedVisibility(
                    visible = showAccessory,
                    enter = if (!animateChrome) androidx.compose.animation.EnterTransition.None else fadeIn() + scaleIn(initialScale = 0.94f) + slideInVertically { it / 3 },
                    exit = if (!animateChrome) androidx.compose.animation.ExitTransition.None else fadeOut() + scaleOut(targetScale = 0.94f) + slideOutVertically { it / 3 },
                    modifier = Modifier.layoutId("accessory"),
                ) {
                    MiniPlayerAccessory(
                        onClick = onAccessoryClick,
                        compact = fold,
                        guarded = guarded,
                        expand = chromeState::expand,
                    )
                }
            },
        ) { measurables, constraints ->
            val width = constraints.maxWidth
            val tabH = TabBarHeight.roundToPx()
            val accH = AccessoryHeight.roundToPx()
            val gap = ChromeGap.roundToPx()
            val tabsM = measurables.firstOrNull { it.layoutId == "tabs" }
            val searchM = measurables.firstOrNull { it.layoutId == "search" }
            val accM = measurables.firstOrNull { it.layoutId == "accessory" }
            val progress = if (tabsM != null && accM != null) chromeState.progress else 0f
            val frame = ChromeFrame(
                progress, width, tabH, accH, gap, if (onHome) 3.dp.roundToPx() else 0,
                hasSearch = searchM != null, minContent = 128.dp.roundToPx(),
            )
            fullWidth[0] = frame.fullTabs
            val tabsP = tabsM?.measure(Constraints.fixed(frame.tabs, tabH))
            val searchP = searchM?.measure(Constraints.fixed(frame.orb, tabH))
            val accP = accM?.measure(Constraints.fixed(frame.playerWidth, frame.height))
            val hasTabs = tabsP != null
            val hasAcc = accP != null
            val totalH = when {
                hasTabs && hasAcc -> tabH + frame.rowTop
                hasTabs -> tabH
                hasAcc -> accH
                else -> 0
            }

            layout(width, totalH) {
                val tabsY = totalH - tabH
                tabsP?.placeRelative(0, tabsY)
                searchP?.placeRelative(width - frame.orb, tabsY)
                accP?.placeRelative(frame.start, 0)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TabCapsule(
    tabs: List<LiquidTab>,
    selectedIndex: Int,
    indicatorProgress: (() -> Float)?,
    indicatorDragStart: (() -> Unit)?,
    indicatorDragDelta: ((Float, Float) -> Unit)?,
    indicatorDragEnd: ((Float) -> Unit)?,
    indicatorDragCancel: (() -> Unit)?,
    collapse: () -> Float,
    expandedWidth: () -> Int,
    guarded: Boolean,
    expand: () -> Unit,
    onTabClick: (LiquidTab, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Liquid.colors
    val indicator = remember { Animatable(selectedIndex.coerceAtLeast(0).toFloat()) }
    val motion = com.shiny.music.ui.liquid.artworkMotion()
    LaunchedEffect(selectedIndex, indicatorProgress == null, motion) {
        if (indicatorProgress == null && selectedIndex >= 0) {
            if (motion) indicator.animateTo(selectedIndex.toFloat(), spring(dampingRatio = 0.9f, stiffness = 520f))
            else indicator.snapTo(selectedIndex.toFloat())
        }
    }
    val outer = remember { MutableInteractionSource() }
    val press = rememberGlassPress(outer)
    val lozenge = colors.selection ?: if (colors.isDark) Color.White.copy(alpha = 0.13f) else Color.Black.copy(alpha = 0.07f)
    val optical = opticalGlassEnabled()
    val elastic = motion && optical && opticalMotionEnabled()
    val indicatorWidthPx = remember { IntArray(1) }
    val indicatorInteraction = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .glassPressScale(press, 0.03f)
            .liquidGlass(CircleShape, GlassKind.Regular, quietRim = HomeChrome.current, pressProgress = { press.value }),
    ) {
        // Keep each original tab width and centre the active icon under the shrinking clip.
        Layout(
            modifier = Modifier.fillMaxSize().clipToBounds()
                .then(if (guarded) Modifier.clearAndSetSemantics {} else Modifier),
            content = {
                Box(
                    if (optical) Modifier.opticalPanel(CircleShape, lozenge)
                    else Modifier.clip(CircleShape).background(lozenge)
                )
                Box(
                    Modifier.drawBehind {
                        // A small, local streak gives the capsule a sense of light moving with
                        // the finger without adding a full-width blur or a second glass layer.
                        drawRoundRect(
                            color = colors.accent.copy(alpha = 0.16f),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2f),
                        )
                    }
                )
                Row {
                    tabs.forEachIndexed { index, tab ->
                        val selected = index == selectedIndex
                        val interaction = remember { MutableInteractionSource() }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .graphicsLayer {
                                    alpha = if (index == selectedIndex.coerceAtLeast(0)) 1f else (1f - collapse() * 1.7f).coerceIn(0f, 1f)
                                }
                                .pressScale(interaction, 0.9f)
                                .combinedClickable(
                                    interactionSource = interaction,
                                    indication = null,
                                    onClick = {
                                        if (guarded) expand() else onTabClick(tab, selected)
                                    },
                                ),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = tab.label,
                                tint = if (selected) colors.accent else if (colors.airy) colors.label.copy(alpha = 0.45f) else colors.label,
                                modifier = Modifier
                                    .size(25.dp)
                                    .graphicsLayer {
                                        translationY = if (colors.airy) 0f else collapse() * (TabLabelGap.toPx() + LiquidTypography.tabLabel.lineHeight.toPx()) / 2f
                                    },
                            )
                            if (!colors.airy) {
                                Spacer(Modifier.height(TabLabelGap))
                                Text(
                                    text = tab.label,
                                    style = LiquidTypography.tabLabel,
                                    color = if (selected) colors.accent else colors.label,
                                    maxLines = 1,
                                    modifier = Modifier.graphicsLayer {
                                        alpha = (1f - collapse()).coerceIn(0f, 1f)
                                    },
                                )
                            }
                        }
                    }
                }
                if (indicatorDragStart != null && indicatorDragDelta != null && indicatorDragEnd != null) {
                    val selectedLabel = tabs.getOrNull(selectedIndex)?.label
                    Box(
                        Modifier
                            .semantics {
                                if (selectedLabel != null) {
                                    contentDescription = selectedLabel
                                    selected = true
                                }
                            }
                            .combinedClickable(
                                interactionSource = indicatorInteraction,
                                indication = null,
                                onClick = {
                                    if (guarded) expand() else tabs.getOrNull(selectedIndex)?.let { onTabClick(it, true) }
                                },
                            )
                            .pointerInput(indicatorDragStart, indicatorDragDelta, indicatorDragEnd) {
                                val tracker = VelocityTracker()
                                detectHorizontalDragGestures(
                                    onDragStart = {
                                        tracker.resetTracking()
                                        indicatorDragStart()
                                    },
                                    onHorizontalDrag = { change, amount ->
                                        change.consume()
                                        tracker.addPosition(change.uptimeMillis, change.position)
                                        indicatorDragDelta(amount, indicatorWidthPx[0].toFloat())
                                    },
                                    onDragEnd = {
                                        val width = indicatorWidthPx[0].coerceAtLeast(1)
                                        indicatorDragEnd(tracker.calculateVelocity().x * tabs.size)
                                    },
                                    onDragCancel = { indicatorDragCancel?.invoke() },
                                )
                            },
                    )
                }
            },
        ) { measurables, constraints ->
            val width = constraints.maxWidth
            val height = constraints.maxHeight
            val inset = 4.dp.roundToPx()
            val count = tabs.size.coerceAtLeast(1)
            val tabW = ((expandedWidth() - inset * 2) / count).coerceAtLeast(0)
            indicatorWidthPx[0] = tabW
            val lozengeP = measurables[0].measure(Constraints.fixed(tabW, (height - inset * 2).coerceAtLeast(0)))
            val trailP = measurables[1].measure(Constraints.fixed(tabW, (height - inset * 2).coerceAtLeast(0)))
            val rowP = measurables[2].measure(Constraints.fixed(tabW * count, height))
            val handleP = measurables.getOrNull(3)?.measure(Constraints.fixed(tabW, (height - inset * 2).coerceAtLeast(0)))
            layout(width, height) {
                val c = collapse()
                val selected = selectedIndex.coerceAtLeast(0)
                val shift = ((width * .5f - inset - (selected + .5f) * tabW) * c).roundToInt()
                val indicatorPosition = indicatorProgress?.invoke() ?: indicator.value
                val trailAlpha = if (indicatorProgress == null) 0f else {
                    (abs(indicatorPosition - selected.toFloat()) * 1.6f).coerceIn(0f, 0.34f)
                }
                trailP.placeRelativeWithLayer(inset + shift + (tabW * indicatorPosition).roundToInt(), inset) {
                    alpha = trailAlpha * (1f - c)
                }
                lozengeP.placeRelativeWithLayer(inset + shift + (tabW * indicatorPosition).roundToInt(), inset) {
                    val stretch = if (elastic) lensTravel(indicatorPosition) * (1f - c) else 0f
                    scaleX = 1f + 0.105f * stretch
                    scaleY = 1f - 0.045f * stretch
                    alpha = if (selectedIndex < 0) 0f else 1f - c
                }
                rowP.placeRelative(inset + shift, 0)
                handleP?.placeRelative(
                    inset + shift + (tabW * indicatorPosition).roundToInt(),
                    inset,
                )
            }
        }
        if (guarded) ExpandChromeTarget(expand)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ExpandChromeTarget(expand: () -> Unit) {
    val label = stringResource(R.string.expand_mini_controls)
    Box(Modifier.fillMaxSize().semantics { contentDescription = label }
        .combinedClickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = expand))
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SearchOrb(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val flight = LocalSearchFlight.current
    val origin = remember { arrayOfNulls<androidx.compose.ui.geometry.Rect>(1) }
    val colors = Liquid.colors
    val interaction = remember { MutableInteractionSource() }
    val press = rememberGlassPress(interaction)
    Box(
        modifier = modifier
            .onGloballyPositioned { origin[0] = it.boundsInWindow() }
            .glassPressScale(press)
            .liquidGlass(CircleShape, GlassKind.Regular, quietRim = HomeChrome.current, pressProgress = { press.value })
            .combinedClickable(interactionSource = interaction, indication = null, onClick = {
                if (!selected) flight?.start("search", Unit, origin[0], SearchFlight.Target.Field)
                onClick()
            }),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Rounded.Search,
            contentDescription = stringResource(R.string.search),
            tint = if (selected) colors.accent else colors.label,
            modifier = Modifier.size(27.dp),
        )
    }
}

/**
 * Swipe up to open the player. Compact taps restore the controls. Horizontal track
 * gestures and transport actions are only available in the fully expanded bar.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MiniPlayerAccessory(
    onClick: () -> Unit,
    compact: () -> Float,
    guarded: Boolean,
    expand: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val colors = Liquid.colors
    val density = LocalDensity.current
    val metadata by playerConnection.mediaMetadata.collectAsState()
    val isPlaying by playerConnection.isPlaying.collectAsState()
    val saver by rememberPreference(DataSaverEnabledKey, false)
    val motion = artworkMotion()
    val sampleUrl = remember(metadata?.thumbnailUrl) { metadata?.thumbnailUrl?.resize(160, 160) }
    val hue = rememberMiniReflection(sampleUrl, saver, motion)
    val breath = rememberMiniBreath(isPlaying, motion)
    val canSkipNext by playerConnection.canSkipNext.collectAsState()
    val scope = rememberCoroutineScope()
    var drag by remember { mutableFloatStateOf(0f) }
    var settle by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val canSkipPrevious by playerConnection.canSkipPrevious.collectAsState()
    val nextAllowed by rememberUpdatedState(canSkipNext)
    val previousAllowed by rememberUpdatedState(canSkipPrevious)
    val fraction = remember(metadata?.id) { mutableFloatStateOf(0f) }
    val displayedFraction = rememberMiniProgress(fraction, metadata?.id, isPlaying, motion)
    val fallbackMs = (metadata?.duration ?: 0) * 1000L
    var neighbour by remember { mutableStateOf<String?>(null) }
    val player = playerConnection.player
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    // A swipe already has its own interactive handoff. For controls and automatic
    // changes use one incoming offset for the image, title and artist.
    val prior = remember(player) { MiniQueuePosition() }
    val entry = remember(metadata?.id, motion, player) {
        val direction = if (motion && settle?.isActive != true)
            prior.direction(metadata?.id, player.currentMediaItemIndex) else 0f
        Animatable(direction)
    }
    LaunchedEffect(entry) {
        if (entry.value != 0f) entry.animateTo(0f, androidx.compose.animation.core.tween(280))
    }
    androidx.compose.runtime.SideEffect {
        val next = player.nextMediaItemIndex
        prior.record(metadata?.id, player.currentMediaItemIndex,
            if (next in 0 until player.mediaItemCount) player.getMediaItemAt(next).mediaId else null)
    }
    androidx.compose.runtime.DisposableEffect(player, fallbackMs, fraction) {
        val observer = object : androidx.media3.common.Player.Listener {
            override fun onEvents(source: androidx.media3.common.Player, events: androidx.media3.common.Player.Events) {
                val length = source.duration.takeIf { it > 0L } ?: fallbackMs
                fraction.floatValue = miniProgress(source.currentPosition, length)
            }
        }
        player.addListener(observer)
        onDispose { player.removeListener(observer) }
    }
    LaunchedEffect(player, lifecycle, metadata?.id, isPlaying, fallbackMs) {
        lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            do {
                val length = player.duration.takeIf { it > 0L } ?: fallbackMs
                fraction.floatValue = miniProgress(player.currentPosition, length)
                if (isPlaying) kotlinx.coroutines.delay(1000)
            } while (isPlaying)
        }
    }
    val interaction = remember { MutableInteractionSource() }
    val press = rememberGlassPress(interaction)
    val controlsLocked by rememberUpdatedState(guarded)
    LaunchedEffect(guarded) {
        if (guarded) {
            settle?.cancel()
            drag = 0f
            neighbour = null
        }
    }
    val thresholdPx = with(density) { 72.dp.toPx() }
    val openPlayer by rememberUpdatedState(onClick)
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current

    Box(
        modifier = modifier
            .glassPressScale(press, 0.025f)
            .shadow(
                7.dp, CircleShape, clip = false,
                ambientColor = Color.Black.copy(alpha = .34f),
                spotColor = Color.Black.copy(alpha = if (colors.isDark) .52f else .30f),
            )
            .liquidGlass(CircleShape, GlassKind.Regular, shadow = false, quietRim = true, pressProgress = { press.value })
            .miniSurface(colors, hue)
            .miniTimeline(colors, hue) { displayedFraction.value }
            .pointerInput(Unit) {
                val openDistance = 18.dp.toPx()
                var travel = 0f
                var opened = false
                detectVerticalDragGestures(onDragStart = {
                    travel = 0f
                    opened = false
                }) { _, amount ->
                    travel += amount
                    if (!opened && travel <= -openDistance) {
                        opened = true
                        openPlayer()
                    }
                }
            }
            .pointerInput(player, thresholdPx, haptic, motion, guarded) {
                if (guarded) return@pointerInput
                var directionShown = 0
                val tracker = VelocityTracker()
                val flingSpeed = 850.dp.toPx()
                var travel = 0f
                var startIndex = -1
                fun settleSwipe(commit: Boolean) {
                    val direction = if (drag < 0) -1f else 1f
                    val allowed = if (direction < 0) nextAllowed else previousAllowed
                    val velocity = if (commit) tracker.calculateVelocity().x * direction else 0f
                    val flick = velocity >= flingSpeed && abs(drag) >= thresholdPx * 0.32f
                    val crossed = abs(drag) >= thresholdPx && velocity > -flingSpeed
                    settle = scope.launch {
                        if (!controlsLocked && commit && allowed && (crossed || flick) && startIndex == player.currentMediaItemIndex) {
                            if (motion) androidx.compose.animation.core.animate(drag, direction * thresholdPx * 2.4f,
                                animationSpec = androidx.compose.animation.core.tween(115)) { x, _ -> drag = x }
                            neighbour = null
                            val stillAllowed = if (direction < 0) nextAllowed else previousAllowed
                            if (!controlsLocked && stillAllowed && startIndex == player.currentMediaItemIndex) {
                                if (direction < 0) playerConnection.seekToNext() else playerConnection.seekToPrevious()
                                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                                drag = if (motion) -direction * thresholdPx * 1.5f else 0f
                            }
                        }
                        if (motion) androidx.compose.animation.core.animate(drag, 0f,
                            animationSpec = spring(dampingRatio = 0.92f, stiffness = 520f)) { x, _ -> drag = x } else drag = 0f
                        neighbour = null
                    }
                }
                detectHorizontalDragGestures(
                    onDragStart = {
                        settle?.cancel()
                        tracker.resetTracking()
                        startIndex = player.currentMediaItemIndex
                        travel = 0f
                        directionShown = 0
                        neighbour = null
                    },
                    onDragEnd = { settleSwipe(true) },
                    onDragCancel = { settleSwipe(false) },
                ) { change, amount ->
                    change.consume()
                    tracker.addPosition(change.uptimeMillis, change.position)
                    travel += amount
                    val allowed = if (travel < 0) nextAllowed else previousAllowed
                    val sign = if (travel < 0f) -1 else 1
                    if (directionShown != sign) {
                        directionShown = sign
                        val index = if (sign < 0) player.nextMediaItemIndex else player.previousMediaItemIndex
                        neighbour = if (allowed && index in 0 until player.mediaItemCount)
                            player.getMediaItemAt(index).metadata?.thumbnailUrl?.resize(160, 160) else null
                    }
                    val limit = thresholdPx * if (allowed) 2.4f else 0.46f
                    drag = if (allowed) (travel * 0.9f).coerceIn(-limit, limit)
                        else travel * 0.25f / (1f + abs(travel) * 0.25f / limit)
                }
            }
            .then(if (guarded) Modifier else Modifier.combinedClickable(
                interactionSource = interaction, indication = null,
                onClick = { if (!controlsLocked) onClick() },
            )),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .then(if (guarded) Modifier.clearAndSetSemantics {} else Modifier)
                .padding(start = 8.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val miniCorner = 8.dp * com.shiny.music.ui.liquid.customize.CustomizeLook.coverScale
            Box(Modifier.size(40.dp).graphicsLayer {
                translationX = drag * .13f + entry.value * 7.dp.toPx()
                rotationZ = if (motion) drag / thresholdPx * 2.5f else 0f
                val scale = 1f + .018f * breath.value - .035f * abs(entry.value)
                scaleX = scale
                scaleY = scale
            }) {
                Artwork(
                    model = metadata?.thumbnailUrl,
                    dissolve = true,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .playerArtworkAnchor(
                            anchor = ArtworkAnchor.Mini,
                            model = metadata?.thumbnailUrl,
                            cornerRadius = miniCorner,
                        ),
                )
                neighbour?.let { cover ->
                    Artwork(cover, Modifier.fillMaxSize().graphicsLayer {
                        val p = (abs(drag) / thresholdPx).coerceIn(0f, 1f)
                        alpha = p
                        translationX = (if (drag < 0f) 1f else -1f) * (1f - p) * size.width * 0.45f
                    }, shape = RoundedCornerShape(8.dp), hairline = false, placeholderContent = {})
                }
                if (com.shiny.music.ui.liquid.player.SongVideoState.view != com.shiny.music.ui.liquid.player.VideoView.Off) {
                    // lowest claim: it only shows the picture while Now Playing is not
                    val track = com.shiny.music.ui.liquid.player.rememberVideoTrack(
                        com.shiny.music.ui.liquid.player.rememberSongVideo(metadata),
                    )
                    if (track != null) {
                        com.shiny.music.ui.liquid.player.SongVideoSurface(
                            track = track,
                            slot = com.shiny.music.ui.liquid.player.VideoSlot.Mini,
                            leader = { playerConnection.player },
                            modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(miniCorner)),
                        )
                    }
                }
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 11.dp, end = 4.dp)
                    .clipToBounds()
                    .graphicsLayer {
                        translationX = drag + entry.value * 16.dp.toPx()
                        alpha = (1f - abs(drag) / (thresholdPx * 2.4f)).coerceIn(0f, 1f) *
                            (1f - .80f * abs(entry.value))
                    },
            ) {
                Text(
                    text = metadata?.title.orEmpty(),
                    modifier = Modifier.fillMaxWidth().titleMarquee(),
                    style = LiquidTypography.subheadline.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.label,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Clip,
                )
                androidx.compose.foundation.text.BasicText(
                    text = metadata?.artists?.joinToString { it.name }.orEmpty(),
                    style = LiquidTypography.footnote,
                    color = { colors.miniInk(hue.value) },
                    modifier = Modifier.clipToBounds().layout { measurable, constraints ->
                        val artist = measurable.measure(constraints)
                        val h = (artist.height * (1f - compact())).roundToInt()
                        layout(artist.width, h) { if (h > 0) artist.placeRelative(0, 0) }
                    }.graphicsLayer { alpha = (1f - 1.6f * compact()).coerceIn(0f, 1f) },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            // The compact capsule is an expand target, never a relocated transport button.
            Box(
                Modifier.clipToBounds().layout { measurable, constraints ->
                    val controls = measurable.measure(constraints.copy(minWidth = 0))
                    val width = lerp(controls.width, minOf(controls.width, 32.dp.roundToPx()), compact())
                    layout(width, controls.height) { controls.placeRelative(width - controls.width, 0) }
                },
                contentAlignment = Alignment.CenterEnd,
            ) {
                Row(Modifier.graphicsLayer { alpha = (1f - compact() * 2.4f).coerceIn(0f, 1f) }) {
                    ChromeGlyphButton(
                        playing = isPlaying,
                        icon = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        label = stringResource(if (isPlaying) R.string.pause else R.string.play),
                        onClick = { if (!controlsLocked) playerConnection.togglePlayPause() },
                        size = 30.dp,
                        enabled = !guarded,
                    )
                    ChromeGlyphButton(
                        icon = Icons.Rounded.FastForward,
                        label = stringResource(R.string.next),
                        onClick = { if (!controlsLocked) playerConnection.seekToNext() },
                        size = 28.dp,
                        enabled = canSkipNext && !guarded,
                    )
                }
                Icon(
                    Icons.Rounded.KeyboardArrowUp, contentDescription = null,
                    tint = colors.label,
                    modifier = Modifier.padding(end = 6.dp).size(22.dp).graphicsLayer {
                        alpha = ((compact() - .5f) * 2f).coerceIn(0f, 1f)
                    },
                )
            }
        }
        if (guarded) ExpandChromeTarget(expand)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChromeGlyphButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    size: Dp,
    enabled: Boolean = true,
    tint: Color = Liquid.colors.label,
    playing: Boolean? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .size(48.dp)
            .pressScale(interaction, 0.8f)
            .combinedClickable(interactionSource = interaction, indication = null, enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (playing == null) {
            Icon(icon, label, tint = if (enabled) tint else tint.copy(alpha = 0.3f), modifier = Modifier.size(size))
        } else {
            val morph = androidx.compose.animation.core.animateFloatAsState(
                targetValue = if (playing) 0f else 1f,
                animationSpec = if (artworkMotion()) androidx.compose.animation.core.tween(215)
                    else androidx.compose.animation.core.snap(),
                label = "miniPlayback",
            )
            Box(Modifier.semantics { contentDescription = label }.graphicsLayer {
                val p = morph.value
                val scale = 1f - .055f * (4f * p * (1f - p))
                scaleX = scale
                scaleY = scale
            }) {
                com.shiny.music.ui.liquid.player.TransportMark(size, tint) { morph.value }
            }
        }
    }
}

/** Chrome height to reserve at the bottom of pages, excluding the system bar. */
fun chromeReservedHeight(showTabs: Boolean, showAccessory: Boolean): Dp = when {
    showTabs && showAccessory -> TabBarHeight + ChromeGap + AccessoryHeight
    showTabs -> TabBarHeight
    showAccessory -> AccessoryHeight
    else -> 0.dp
}

@Composable
fun Dp.toPxInt(): Int = with(LocalDensity.current) { roundToPx() }

@Suppress("unused")
private val keepWidth = Modifier.width(0.dp)
