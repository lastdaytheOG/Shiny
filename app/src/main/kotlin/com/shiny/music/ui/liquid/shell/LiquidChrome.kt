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
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.layout.layout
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
import androidx.compose.ui.util.lerp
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
private val TabLabelGap = 2.dp

@Immutable
data class LiquidTab(
    val route: String,
    val label: String,
    val icon: ImageVector,
)

/**
 * Whether the tab bar is minimised, driven by the direction content is being scrolled.
 *
 * iOS 26 shrinks the tab bar to a single button while you read downwards and restores
 * it the moment you scroll back up; the mini player slides into the space it frees.
 */
@Stable
class LiquidChromeState internal constructor() {
    internal val collapse = Animatable(0f)
    var collapsed by mutableStateOf(false)
        private set
    private var accumulated = 0f

    val progress: Float get() = collapse.value

    val nestedScrollConnection = object : NestedScrollConnection {
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            if (source != NestedScrollSource.UserInput && source != NestedScrollSource.SideEffect) return Offset.Zero
            val dy = consumed.y
            if (dy == 0f) return Offset.Zero
            if ((dy < 0f && accumulated > 0f) || (dy > 0f && accumulated < 0f)) accumulated = 0f
            accumulated += dy
            if (accumulated < -ThresholdPx && !collapsed) {
                collapsed = true
                accumulated = 0f
            } else if (accumulated > ThresholdPx && collapsed) {
                collapsed = false
                accumulated = 0f
            }
            return Offset.Zero
        }
    }

    fun expand() {
        collapsed = false
        accumulated = 0f
    }

    private companion object {
        const val ThresholdPx = 60f
    }
}

@Composable
fun rememberLiquidChromeState(): LiquidChromeState {
    val state = remember { LiquidChromeState() }
    LaunchedEffect(state.collapsed) {
        state.collapse.animateTo(
            if (state.collapsed) 1f else 0f,
            spring(dampingRatio = 0.82f, stiffness = 360f),
        )
    }
    return state
}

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
    val density = LocalDensity.current
    val colors = Liquid.colors
    val selectedIndex = tabs.indexOfFirst { it.route == selectedRoute }
    val searchSelected = searchRoute != null && selectedRoute == searchRoute
    // Written by the bar's own measure pass, read by the capsule's, within the same pass.
    val expandedTabsWidth = remember { IntArray(1) }

    CompositionLocalProvider(LocalLiquidBackdrop provides backdrop) {
        Layout(
            modifier = modifier.fillMaxWidth(),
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
                        collapse = { chromeState.progress },
                        expandedWidth = { expandedTabsWidth[0] },
                        onTabClick = { tab, reselect ->
                            chromeState.expand()
                            onTabClick(tab, reselect)
                        },
                        onCollapsedClick = { chromeState.expand() },
                        modifier = Modifier.layoutId("tabs"),
                    )
                    if (searchRoute != null) {
                        SearchOrb(
                            selected = searchSelected,
                            onClick = { onSearchClick(searchSelected) },
                            modifier = Modifier.layoutId("search"),
                        )
                    }
                }
                AnimatedVisibility(
                    visible = showAccessory,
                    enter = fadeIn() + scaleIn(initialScale = 0.94f) + slideInVertically { it / 3 },
                    exit = fadeOut() + scaleOut(targetScale = 0.94f) + slideOutVertically { it / 3 },
                    modifier = Modifier.layoutId("accessory"),
                ) {
                    MiniPlayerAccessory(
                        onClick = onAccessoryClick,
                        compact = { if (showTabs) chromeState.progress else 0f },
                    )
                }
            },
        ) { measurables, constraints ->
            val width = constraints.maxWidth
            val tabH = TabBarHeight.roundToPx()
            val accH = AccessoryHeight.roundToPx()
            val gap = ChromeGap.roundToPx()
            val orb = tabH
            val c = if (showTabs) chromeState.progress else 0f

            val tabsM = measurables.firstOrNull { it.layoutId == "tabs" }
            val searchM = measurables.firstOrNull { it.layoutId == "search" }
            val accM = measurables.firstOrNull { it.layoutId == "accessory" }

            val searchWidth = if (searchM != null) orb + gap else 0
            val tabsFull = width - searchWidth
            expandedTabsWidth[0] = tabsFull
            val tabsWidth = lerp(tabsFull.toFloat(), orb.toFloat(), c).roundToInt()
            val tabsP = tabsM?.measure(Constraints.fixed(tabsWidth.coerceAtLeast(orb), tabH))
            val searchP = searchM?.measure(Constraints.fixed(orb, orb))

            val accExpandedW = width
            val accCollapsedW = (width - (orb + gap) - searchWidth).coerceAtLeast(orb)
            val accW = if (showTabs) lerp(accExpandedW.toFloat(), accCollapsedW.toFloat(), c).roundToInt() else width
            val accHeightNow = if (showTabs) lerp(accH.toFloat(), tabH.toFloat(), c).roundToInt() else accH
            val accP = accM?.measure(Constraints.fixed(accW, accHeightNow))

            val hasTabs = tabsP != null
            val hasAcc = accP != null
            val totalH = when {
                hasTabs && hasAcc -> lerp((tabH + gap + accH).toFloat(), tabH.toFloat(), c).roundToInt()
                hasTabs -> tabH
                hasAcc -> accH
                else -> 0
            }

            layout(width, totalH) {
                val tabsY = totalH - tabH
                tabsP?.placeRelative(0, tabsY)
                searchP?.placeRelative(width - orb, tabsY)
                if (accP != null) {
                    if (hasTabs) {
                        val expandedX = 0f
                        val collapsedX = (orb + gap).toFloat()
                        val x = lerp(expandedX, collapsedX, c).roundToInt()
                        val expandedY = 0f
                        val collapsedY = (totalH - accHeightNow).toFloat()
                        val y = lerp(expandedY, collapsedY, c).roundToInt()
                        accP.placeRelative(x, y)
                    } else {
                        accP.placeRelative(0, 0)
                    }
                }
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
    onTabClick: (LiquidTab, Boolean) -> Unit,
    onCollapsedClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Liquid.colors
    val indicator = remember { Animatable(selectedIndex.coerceAtLeast(0).toFloat()) }
    LaunchedEffect(selectedIndex, indicatorProgress == null) {
        if (indicatorProgress == null && selectedIndex >= 0) {
            indicator.animateTo(selectedIndex.toFloat(), spring(dampingRatio = 0.72f, stiffness = 420f))
        }
    }
    val outer = remember { MutableInteractionSource() }
    val press = rememberGlassPress(outer)
    val lozenge = if (colors.isDark) Color.White.copy(alpha = 0.13f) else Color.Black.copy(alpha = 0.07f)
    val indicatorWidthPx = remember { IntArray(1) }
    val indicatorInteraction = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .glassPressScale(press, 0.03f)
            .liquidGlass(CircleShape, GlassKind.Regular, pressProgress = { press.value }),
    ) {
        // The tabs are always laid out at the bar's full width and slid so the selected
        // one is centred as the capsule shrinks to a single button — the capsule's clip
        // does the hiding, so the icons never squash. Everything that moves is read at
        // placement or in a layer, so a collapse recomposes nothing.
        Layout(
            modifier = Modifier.fillMaxSize(),
            content = {
                Box(
                    Modifier
                        .clip(CircleShape)
                        .background(lozenge)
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
                                    val c = collapse()
                                    alpha = if (selected || (selectedIndex < 0 && index == 0)) 1f else (1f - c * 2.2f).coerceIn(0f, 1f)
                                }
                                .pressScale(interaction, 0.9f)
                                .combinedClickable(
                                    interactionSource = interaction,
                                    indication = null,
                                    onClick = {
                                        if (collapse() > 0.5f) onCollapsedClick() else onTabClick(tab, selected)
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
                                        alpha = (1f - collapse() * 2.5f).coerceIn(0f, 1f)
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
                                    if (collapse() > 0.5f) onCollapsedClick()
                                    else tabs.getOrNull(selectedIndex)?.let { onTabClick(it, true) }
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
            val full = maxOf(expandedWidth(), width)
            val inset = 4.dp.roundToPx()
            val count = tabs.size.coerceAtLeast(1)
            val tabW = (full - inset * 2) / count
            indicatorWidthPx[0] = tabW
            val lozengeP = measurables[0].measure(Constraints.fixed(tabW, (height - inset * 2).coerceAtLeast(0)))
            val trailP = measurables[1].measure(Constraints.fixed(tabW, (height - inset * 2).coerceAtLeast(0)))
            val rowP = measurables[2].measure(Constraints.fixed(tabW * count, height))
            val handleP = measurables.getOrNull(3)?.measure(Constraints.fixed(tabW, (height - inset * 2).coerceAtLeast(0)))
            layout(width, height) {
                val c = collapse()
                val selected = selectedIndex.coerceAtLeast(0)
                val selectedCenter = inset + tabW * selected + tabW / 2f
                val shift = lerp(0f, width / 2f - selectedCenter, c).roundToInt()
                val indicatorPosition = indicatorProgress?.invoke() ?: indicator.value
                val trailAlpha = if (indicatorProgress == null) 0f else {
                    (abs(indicatorPosition - selected.toFloat()) * 1.6f).coerceIn(0f, 0.34f)
                }
                trailP.placeRelativeWithLayer(inset + (tabW * indicatorPosition).roundToInt() + shift, inset) {
                    alpha = trailAlpha
                }
                lozengeP.placeRelativeWithLayer(inset + (tabW * indicatorPosition).roundToInt() + shift, inset) {
                    alpha = if (selectedIndex < 0) 0f else (1f - c * 1.6f).coerceIn(0f, 1f)
                }
                rowP.placeRelative(inset + shift, 0)
                handleP?.placeRelative(
                    inset + (tabW * indicatorPosition).roundToInt() + shift,
                    inset,
                )
            }
        }
    }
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
            .liquidGlass(CircleShape, GlassKind.Regular, pressProgress = { press.value })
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
 * The now-playing accessory. Tap or swipe up to open the player; swipe sideways to change
 * track — the title follows the finger and the next one slides in behind it.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MiniPlayerAccessory(
    onClick: () -> Unit,
    compact: () -> Float,
    modifier: Modifier = Modifier,
) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val colors = Liquid.colors
    val density = LocalDensity.current
    val metadata by playerConnection.mediaMetadata.collectAsState()
    val isPlaying by playerConnection.isPlaying.collectAsState()
    val canSkipNext by playerConnection.canSkipNext.collectAsState()
    val scope = rememberCoroutineScope()
    var drag by remember { mutableFloatStateOf(0f) }
    var settle by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val canSkipPrevious by playerConnection.canSkipPrevious.collectAsState()
    val nextAllowed by rememberUpdatedState(canSkipNext)
    val previousAllowed by rememberUpdatedState(canSkipPrevious)
    val fraction = remember { mutableFloatStateOf(0f) }
    val fallbackMs = (metadata?.duration ?: 0) * 1000L
    var neighbour by remember { mutableStateOf<String?>(null) }
    val player = playerConnection.player
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    androidx.compose.runtime.DisposableEffect(player, fallbackMs) {
        val observer = object : androidx.media3.common.Player.Listener {
            override fun onEvents(source: androidx.media3.common.Player, events: androidx.media3.common.Player.Events) {
                val length = source.duration.takeIf { it > 0L } ?: fallbackMs
                fraction.floatValue = if (length > 0) (source.currentPosition.toFloat() / length).coerceIn(0f, 1f) else 0f
            }
        }
        player.addListener(observer)
        onDispose { player.removeListener(observer) }
    }
    LaunchedEffect(player, lifecycle, metadata?.id, isPlaying, fallbackMs) {
        lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            do {
                val length = player.duration.takeIf { it > 0L } ?: fallbackMs
                fraction.floatValue = if (length > 0) (player.currentPosition.toFloat() / length).coerceIn(0f, 1f) else 0f
                if (isPlaying) kotlinx.coroutines.delay(1000)
            } while (isPlaying)
        }
    }
    val interaction = remember { MutableInteractionSource() }
    val press = rememberGlassPress(interaction)
    val thresholdPx = with(density) { 72.dp.toPx() }
    val openPlayer by rememberUpdatedState(onClick)
    val currentCompact by rememberUpdatedState(compact)
    val nextVisible by remember { androidx.compose.runtime.derivedStateOf { currentCompact() < 0.625f } }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current

    Box(
        modifier = modifier
            .glassPressScale(press, 0.025f)
            .liquidGlass(CircleShape, GlassKind.Regular, pressProgress = { press.value })
            .drawBehind {
                val inset = size.height * 0.5f
                val width = (size.width - 2f * inset).coerceAtLeast(0f)
                val y = size.height - 1.5.dp.toPx()
                drawLine(colors.label.copy(alpha = 0.12f), Offset(inset, y), Offset(inset + width, y), 1.5.dp.toPx())
                drawLine(colors.label.copy(alpha = 0.72f), Offset(inset, y), Offset(inset + width * fraction.floatValue, y), 1.5.dp.toPx())
            }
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
            .pointerInput(player, thresholdPx, haptic) {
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
                        if (commit && allowed && (crossed || flick) && startIndex == player.currentMediaItemIndex) {
                            androidx.compose.animation.core.animate(drag, direction * thresholdPx * 2.4f,
                                animationSpec = androidx.compose.animation.core.tween(115)) { x, _ -> drag = x }
                            neighbour = null
                            val stillAllowed = if (direction < 0) nextAllowed else previousAllowed
                            if (stillAllowed && startIndex == player.currentMediaItemIndex) {
                                if (direction < 0) playerConnection.seekToNext() else playerConnection.seekToPrevious()
                                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                                drag = -direction * thresholdPx * 1.5f
                            }
                        }
                        androidx.compose.animation.core.animate(drag, 0f,
                            animationSpec = spring(dampingRatio = 0.92f, stiffness = 520f)) { x, _ -> drag = x }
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
            .combinedClickable(interactionSource = interaction, indication = null, onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 8.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val miniCorner = 8.dp * com.shiny.music.ui.liquid.customize.CustomizeLook.coverScale
            Box(Modifier.size(40.dp).graphicsLayer {
                translationX = drag * 0.13f
                rotationZ = drag / thresholdPx * 2.5f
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
                    .graphicsLayer {
                        translationX = drag
                        alpha = (1f - abs(drag) / (thresholdPx * 2.4f)).coerceIn(0f, 1f)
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
                Text(
                    text = metadata?.artists?.joinToString { it.name }.orEmpty(),
                    style = LiquidTypography.footnote,
                    color = colors.secondaryLabel,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.layout { measurable, constraints ->
                        val artist = measurable.measure(constraints)
                        val height = (artist.height * (1f - compact()).coerceIn(0f, 1f)).roundToInt()
                        layout(artist.width, height) {
                            if (height > 0) artist.placeRelative(0, 0)
                        }
                    }.graphicsLayer { alpha = (1f - compact() * 1.4f).coerceIn(0f, 1f) },
                )
            }
            ChromeGlyphButton(
                playing = isPlaying,
                icon = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                label = stringResource(if (isPlaying) R.string.pause else R.string.play),
                onClick = { playerConnection.togglePlayPause() },
                size = 30.dp,
            )
            Box(
                Modifier.layout { measurable, constraints ->
                    val next = measurable.measure(constraints)
                    val width = (next.width * (1f - compact()).coerceIn(0f, 1f)).roundToInt()
                    layout(width, next.height) {
                        if (width > 0) next.placeRelative(0, 0)
                    }
                }.graphicsLayer {
                    val c = compact()
                    alpha = (1f - c * 1.6f).coerceIn(0f, 1f)
                }
            ) {
                ChromeGlyphButton(
                    icon = Icons.Rounded.FastForward,
                    label = stringResource(R.string.next),
                    onClick = { playerConnection.seekToNext() },
                    size = 28.dp,
                    enabled = canSkipNext && nextVisible,
                )
            }
        }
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
            val morph = androidx.compose.animation.core.animateFloatAsState(if (playing) 0f else 1f, label = "miniPlayback")
            Box(Modifier.semantics { contentDescription = label }) {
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
