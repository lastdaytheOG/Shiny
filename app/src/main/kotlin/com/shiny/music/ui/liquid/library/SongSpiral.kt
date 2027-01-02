package com.shiny.music.ui.liquid.library

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.zIndex
import com.shiny.music.R
import com.shiny.music.ui.liquid.Artwork
import com.shiny.music.ui.liquid.ArtworkTones
import com.shiny.music.ui.liquid.InterDisplay
import com.shiny.music.ui.liquid.InterText
import com.shiny.music.ui.liquid.Liquid
import com.shiny.music.ui.liquid.LiquidBackButton
import com.shiny.music.ui.liquid.LiquidTypography
import com.shiny.music.ui.liquid.NavBarHeight
import com.shiny.music.ui.liquid.PageMargin
import com.shiny.music.ui.liquid.cachedArtworkTones
import com.shiny.music.ui.liquid.artworkPalette
import com.shiny.music.ui.liquid.artworkMotion
import com.shiny.music.ui.liquid.customize.CustomizeLook
import com.shiny.music.ui.liquid.liquidBottomPadding
import com.shiny.music.ui.liquid.loadArtworkTones
import com.shiny.music.ui.liquid.statusBarHeight
import com.shiny.music.ui.theme.pressScale
import com.shiny.music.ui.utils.resize
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sin

private val PillHeight = 60.dp
private val PillRadius = 17.dp
private val PillShape = RoundedCornerShape(PillRadius)
private val PillArtSize = 42.dp
private val PillArtShape = RoundedCornerShape(8.dp)
private val SpiralFieldHeight = 48.dp
private val SpiralHeaderEase = CubicBezierEasing(0.55f, 0.5f, 0f, 1f)

private const val WindowBehind = 4
private const val WindowAhead = 30
private const val DepthK = 0.105f

private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

private fun spiralPillColors(tones: ArtworkTones?): Pair<Color, Color> {
    if (tones == null) return Color(0xFF42454E) to Color(0xFF2B2D34)
    var base = lerp(tones.vivid, tones.deep, 0.18f)
    var guard = 0
    while (base.luminance() < 0.08f && guard < 8) {
        base = lerp(base, Color(0xFF565B68), 0.22f)
        guard++
    }
    guard = 0
    while (base.luminance() > 0.44f && guard < 8) {
        base = lerp(base, Color.Black, 0.14f)
        guard++
    }
    val light = lerp(base, Color.White, 0.16f)
    val dark = lerp(base, Color.Black, 0.22f)
    return light to dark
}

@Composable
fun <T> SpiralStackPage(
    title: String,
    items: List<T>,
    keyOf: (T) -> String,
    titleOf: (T) -> String,
    artistOf: (T) -> String,
    artworkOf: (T) -> String?,
    matches: (T, String) -> Boolean,
    placeholder: String,
    onOpen: (List<T>, Int) -> Unit,
    onMenu: (T) -> Unit,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: List<StackAction> = emptyList(),
    rail: PosterRail? = null,
    captionOf: ((T) -> String?)? = null,
) {
    val colors = Liquid.colors
    val density = LocalDensity.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    var query by rememberSaveable { mutableStateOf("") }
    var fieldFocused by remember { mutableStateOf(false) }
    var settled by remember { mutableStateOf(query.trim()) }
    LaunchedEffect(query) {
        val q = query.trim()
        if (q.isEmpty()) settled = "" else if (q != settled) {
            delay(200)
            settled = q
        }
    }
    val searching = fieldFocused || query.isNotEmpty()
    val searchAnim = animateFloatAsState(if (searching) 1f else 0f, tween(380, easing = SpiralHeaderEase), label = "spiralSearch")

    val mainScroll = remember { Animatable(0f) }
    val mainSpread = remember { Animatable(0f) }
    var mainSpreadTarget by remember { mutableFloatStateOf(0f) }

    BackHandler(enabled = searching || mainSpreadTarget > 0.05f) {
        if (searching) {
            query = ""
            focusManager.clearFocus()
        } else {
            mainSpreadTarget = 0f
            scope.launch { mainSpread.animateTo(0f, spring(dampingRatio = 0.82f, stiffness = 260f)) }
        }
    }

    val status = statusBarHeight()
    val topBar = if (onBack != null) NavBarHeight else 18.dp
    val titleBlock = if (subtitle != null || captionOf != null) 78.dp else 62.dp
    val headerBottom = status + topBar + titleBlock + SpiralFieldHeight + 14.dp
    val travelPx = with(density) { titleBlock.toPx() }
    val blurs = remember { HashMap<Int, RenderEffect>() }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val viewport = maxHeight
        val focusedIndex by remember(items) {
            derivedStateOf {
                floor(mainScroll.value + 0.5f).toInt().coerceIn(0, (items.size - 1).coerceAtLeast(0))
            }
        }
        val collapsed by remember {
            var last = false
            derivedStateOf {
                val p = mainScroll.value
                last = when {
                    p > 0.4f -> true
                    p < 0.1f -> false
                    else -> last
                }
                last
            }
        }
        val collapseAnim = animateFloatAsState(if (collapsed) 1f else 0f, tween(620, easing = SpiralHeaderEase), label = "spiralCollapse")
        val chromeAlpha by remember {
            derivedStateOf { (1f - (mainSpread.value * 3.8f)).coerceIn(0f, 1f) }
        }

        SpiralAmbientBackdrop(artworkOf = { items.getOrNull(focusedIndex)?.let(artworkOf) })

        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val p = searchAnim.value
                    if (p <= 0f) return@graphicsLayer
                    val s = 1f - 0.04f * p
                    scaleX = s
                    scaleY = s
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && CustomizeLook.elementBlur) {
                        val step = ((p * 28f) / 4f).toInt() * 4
                        renderEffect = if (step > 0) {
                            blurs.getOrPut(step) {
                                val px = with(density) { step.dp.toPx() }
                                android.graphics.RenderEffect
                                    .createBlurEffect(px, px, android.graphics.Shader.TileMode.CLAMP)
                                    .asComposeRenderEffect()
                            }
                        } else {
                            null
                        }
                    }
                },
        ) {
            if (items.isEmpty()) {
                Text(
                    text = stringResource(R.string.liquid_library_empty_title),
                    color = colors.secondaryLabel,
                    fontSize = 15.sp,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = headerBottom + 24.dp),
                )
            }
            SpiralCanvas(
                items = items,
                scroll = mainScroll,
                spread = mainSpread,
                spreadTarget = mainSpreadTarget,
                onSpreadTargetChange = { mainSpreadTarget = it },
                topAnchor = headerBottom + 12.dp - titleBlock * collapseAnim.value,
                keyOf = keyOf,
                titleOf = titleOf,
                artistOf = artistOf,
                artworkOf = artworkOf,
                onOpen = { onOpen(items, it) },
                onMenu = onMenu,
                enabled = !searching,
            )
        }

        if (searching || searchAnim.value > 0f) {
            Box(
                Modifier
                    .fillMaxSize()
                    .drawBehind { drawRect(colors.background.copy(alpha = 0.5f * searchAnim.value)) }
                    .then(
                        if (searching) {
                            Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                                if (query.isEmpty()) focusManager.clearFocus()
                            }
                        } else {
                            Modifier
                        },
                    ),
            )
        }

        AnimatedContent(
            targetState = settled,
            transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(180)) },
            label = "spiralResults",
            modifier = Modifier.fillMaxSize(),
        ) { q ->
            if (q.isNotEmpty()) {
                val results = remember(items, q) { items.filter { matches(it, q) } }
                val resScroll = remember(q) { Animatable(0f) }
                val resSpread = remember(q) { Animatable(0f) }
                var resSpreadTarget by remember(q) { mutableFloatStateOf(0f) }
                Box(Modifier.fillMaxSize()) {
                    if (results.isEmpty()) {
                        Text(
                            text = stringResource(R.string.library_no_results, q),
                            color = colors.secondaryLabel,
                            fontSize = 15.sp,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = headerBottom + 24.dp, start = PageMargin, end = PageMargin),
                        )
                    }
                    SpiralCanvas(
                        items = results,
                        scroll = resScroll,
                        spread = resSpread,
                        spreadTarget = resSpreadTarget,
                        onSpreadTargetChange = { resSpreadTarget = it },
                        topAnchor = headerBottom + 12.dp - titleBlock,
                        keyOf = keyOf,
                        titleOf = titleOf,
                        artistOf = artistOf,
                        artworkOf = artworkOf,
                        onOpen = { index ->
                            focusManager.clearFocus()
                            onOpen(results, index)
                        },
                        onMenu = onMenu,
                        onInteractionStart = { focusManager.clearFocus() },
                    )
                }
            } else {
                Box(Modifier)
            }
        }

        // Header wash + chrome fade cleanly away while fanned/scattered so the spiral commands the stage.
        var cachedWashBg by remember { mutableStateOf(Color.Unspecified) }
        var cachedWashEnd by remember { mutableFloatStateOf(-1f) }
        var cachedWashBrush by remember { mutableStateOf<Brush?>(null) }
        Box(
            Modifier
                .fillMaxWidth()
                .height(headerBottom + 36.dp)
                .graphicsLayer { alpha = chromeAlpha }
                .drawBehind {
                    val end = size.height - collapseAnim.value * travelPx
                    val brush = cachedWashBrush
                    val resolved = if (brush != null && cachedWashBg == colors.background && abs(cachedWashEnd - end) < 0.5f) {
                        brush
                    } else {
                        val knee = ((end - 44.dp.toPx()) / end).coerceIn(0.1f, 0.95f)
                        Brush.verticalGradient(
                            0f to colors.background,
                            knee * 0.6f to colors.background.copy(alpha = 0.92f),
                            knee to colors.background.copy(alpha = 0.65f),
                            1f to Color.Transparent,
                            endY = end,
                        ).also {
                            cachedWashBg = colors.background
                            cachedWashEnd = end
                            cachedWashBrush = it
                        }
                    }
                    drawRect(resolved)
                },
        )

        if (chromeAlpha > 0.05f) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .layout { measurable, constraints ->
                        val h = (headerBottom.toPx() - travelPx * maxOf(collapseAnim.value, searchAnim.value)).roundToInt().coerceAtLeast(0)
                        val placeable = measurable.measure(Constraints.fixed(constraints.maxWidth, h))
                        layout(constraints.maxWidth, h) { placeable.place(0, 0) }
                    }
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
            )
        }

        Box(
            Modifier
                .padding(top = status + topBar)
                .height(titleBlock)
                .fillMaxWidth()
                .padding(start = PageMargin, end = PageMargin)
                .graphicsLayer {
                    val p = maxOf(collapseAnim.value, searchAnim.value)
                    alpha = (1f - p * 1.6f).coerceIn(0f, 1f) * chromeAlpha
                    translationY = -p * travelPx
                    val s = 1f - p * 0.18f
                    scaleX = s
                    scaleY = s
                    transformOrigin = TransformOrigin(0f, 0.5f)
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                    Text(
                        text = title,
                        style = LiquidTypography.largeTitle,
                        color = colors.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    SpiralCaption { items.getOrNull(focusedIndex)?.let { captionOf?.invoke(it) } ?: subtitle }
                }
                if (onBack == null && actions.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { actions.forEach { SpiralRoundButton(it) } }
                }
            }
        }

        Box(
            Modifier
                .padding(top = status + topBar + titleBlock, start = PageMargin, end = PageMargin)
                .fillMaxWidth()
                .graphicsLayer {
                    translationY = -maxOf(collapseAnim.value, searchAnim.value) * travelPx
                    alpha = chromeAlpha
                },
        ) {
            LibrarySearchField(
                value = query,
                onValueChange = { query = it },
                placeholder = placeholder,
                onFocusChange = { fieldFocused = it },
            )
        }

        if (onBack != null) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = status)
                    .height(NavBarHeight)
                    .padding(horizontal = 14.dp)
                    .graphicsLayer { alpha = chromeAlpha },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LiquidBackButton(onClick = onBack)
                Spacer(Modifier.weight(1f))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.graphicsLayer { alpha = 1f - searchAnim.value },
                ) { actions.forEach { SpiralRoundButton(it) } }
            }
        }

        if (rail != null && !searching && chromeAlpha > 0.25f) {
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = chromeAlpha }) {
                LibraryIndexRail(
                    sections = rail.sections,
                    onSelect = { key ->
                        rail.positions[key]?.let { index ->
                            scope.launch {
                                scrollJump(mainScroll, index.toFloat())
                            }
                        }
                    },
                    topInset = headerBottom,
                    bottomInset = liquidBottomPadding(),
                )
            }
        }
    }
}

private suspend fun scrollJump(scroll: Animatable<Float, *>, target: Float) {
    if (abs(scroll.value - target) < 12f) {
        scroll.animateTo(target, spring(dampingRatio = 0.86f, stiffness = 320f))
    } else {
        scroll.snapTo(target)
    }
}

@Composable
private fun <T> SpiralCanvas(
    items: List<T>,
    scroll: Animatable<Float, *>,
    spread: Animatable<Float, *>,
    spreadTarget: Float,
    onSpreadTargetChange: (Float) -> Unit,
    topAnchor: Dp,
    keyOf: (T) -> String,
    titleOf: (T) -> String,
    artistOf: (T) -> String,
    artworkOf: (T) -> String?,
    onOpen: (Int) -> Unit,
    onMenu: (T) -> Unit,
    enabled: Boolean = true,
    onInteractionStart: (() -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val maxIndex = (items.size - 1).coerceAtLeast(0).toFloat()

    LaunchedEffect(items.size) {
        if (scroll.value > maxIndex) scroll.snapTo(maxIndex)
        scroll.updateBounds(lowerBound = 0f, upperBound = maxIndex)
    }

    // Subtle tick haptic as songs pass the front slot while scrolling along the ribbon.
    val leadIndex by remember {
        derivedStateOf { floor(scroll.value + 0.5f).toInt() }
    }
    var lastHapticIndex by remember { mutableStateOf(leadIndex) }
    LaunchedEffect(leadIndex) {
        if (leadIndex != lastHapticIndex) {
            if (scroll.isRunning || abs(leadIndex - lastHapticIndex) == 1) {
                haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
            }
            lastHapticIndex = leadIndex
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }
        // Keep the leading card broad on phones; the old 248dp cap made the whole ribbon
        // feel like a narrow column on tall displays.
        val pillWidth = minOf(maxWidth * 0.80f, 320.dp)
        val pillWidthPx = with(density) { pillWidth.toPx() }
        val pillHeightPx = with(density) { PillHeight.toPx() }
        val stepYPx = with(density) { 46.dp.toPx() }
        val topAnchorPx = with(density) { topAnchor.toPx() }
        val waveAmpBase = with(density) { 34.dp.toPx() }
        val scrollStepPx = with(density) { 64.dp.toPx() }

        var scrollJob by remember { mutableStateOf<Job?>(null) }
        var spreadJob by remember { mutableStateOf<Job?>(null) }

        val gestureModifier = if (enabled && items.isNotEmpty()) {
            Modifier.pointerInput(items.size, widthPx, scrollStepPx) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    onInteractionStart?.invoke()
                    scrollJob?.cancel()
                    val tracker = VelocityTracker()
                    tracker.addPointerInputChange(down)

                    var isDragging = false
                    var isPinching = false
                    var prevDist = 0f
                    var prevY = down.position.y
                    var prevX = down.position.x
                    var localSpread = spreadTarget

                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) break

                        if (pressed.size >= 2) {
                            val p1 = pressed[0].position
                            val p2 = pressed[1].position
                            val dist = hypot(p2.x - p1.x, p2.y - p1.y)
                            val cy = (p1.y + p2.y) * 0.5f
                            if (!isPinching) {
                                isPinching = true
                                isDragging = true
                                prevDist = dist
                                prevY = cy
                            } else {
                                val deltaDist = dist - prevDist
                                prevDist = dist
                                // The reference opens with a modest pinch into a wide radial orbit.
                                localSpread = (localSpread + deltaDist / (widthPx * 0.78f)).coerceIn(0f, 1f)
                                onSpreadTargetChange(localSpread)
                                spreadJob?.cancel()
                                spreadJob = scope.launch(start = CoroutineStart.UNDISPATCHED) { spread.snapTo(localSpread) }
                                val dCy = cy - prevY
                                prevY = cy
                                if (abs(dCy) > 0.1f) {
                                    val nextScroll = (scroll.value - dCy / (scrollStepPx * 1.3f)).coerceIn(0f, maxIndex)
                                    scrollJob?.cancel()
                                    scrollJob = scope.launch(start = CoroutineStart.UNDISPATCHED) { scroll.snapTo(nextScroll) }
                                }
                            }
                            pressed.forEach { it.consume() }
                        } else {
                            val p = pressed[0]
                            if (isPinching) {
                                // Transition cleanly back to single-finger tracking without a position jump.
                                isPinching = false
                                prevY = p.position.y
                                prevX = p.position.x
                                tracker.resetTracking()
                            }
                            tracker.addPointerInputChange(p)
                            val dy = p.position.y - prevY
                            val dx = p.position.x - prevX
                            if (!isDragging) {
                                val moved = hypot(p.position.x - down.position.x, p.position.y - down.position.y)
                                if (moved > viewConfiguration.touchSlop) {
                                    isDragging = true
                                    prevY = p.position.y
                                    prevX = p.position.x
                                }
                            }
                            if (isDragging) {
                                prevY = p.position.y
                                prevX = p.position.x
                                val delta = dy + dx * 0.4f * localSpread
                                val nextScroll = (scroll.value - delta / scrollStepPx).coerceIn(0f, maxIndex)
                                scrollJob?.cancel()
                                scrollJob = scope.launch(start = CoroutineStart.UNDISPATCHED) { scroll.snapTo(nextScroll) }
                                p.consume()
                            }
                        }
                    }

                    if (localSpread < 0.12f) {
                        onSpreadTargetChange(0f)
                        spreadJob?.cancel()
                        spreadJob = scope.launch {
                            spread.animateTo(0f, spring(dampingRatio = 0.80f, stiffness = 280f))
                        }
                    }

                    if (isDragging && !isPinching) {
                        val vel = tracker.calculateVelocity()
                        val vScroll = -(vel.y + vel.x * 0.4f * localSpread) / scrollStepPx
                        if (abs(vScroll) > 0.35f) {
                            scrollJob = scope.launch {
                                val decay = exponentialDecay<Float>(frictionMultiplier = 1.35f)
                                scroll.animateDecay(vScroll, decay)
                            }
                        }
                    }
                }
            }
        } else {
            Modifier
        }

        Box(
            Modifier
                .fillMaxSize()
                .then(gestureModifier),
        ) {
            val anchorIndex by remember(items.size) { derivedStateOf { floor(scroll.value).toInt() } }
            val startIdx = (anchorIndex - WindowBehind).coerceAtLeast(0)
            val endIdx = (anchorIndex + WindowAhead).coerceAtMost(items.lastIndex)

            for (index in startIdx..endIdx) {
                val item = items[index]
                key(keyOf(item)) {
                    SpiralPill(
                        title = titleOf(item),
                        artist = artistOf(item),
                        artwork = artworkOf(item),
                        width = pillWidth,
                        onClick = { onOpen(index) },
                        onLongClick = { onMenu(item) },
                        modifier = Modifier
                            .zIndex(-index.toFloat())
                            .graphicsLayer {
                                val s = spread.value
                                val d = index - scroll.value

                                // --- Pose 0: Vertical S-curve helical ribbon with depth foreshortening ---
                                val scale0 = if (d >= 0f) {
                                    (1f / (1f + DepthK * d)).coerceAtLeast(0.20f)
                                } else {
                                    (1f + 0.06f * (-d)).coerceAtMost(1.12f)
                                }
                                val yRibbon = if (d >= 0f) {
                                    topAnchorPx + pillHeightPx * 0.5f + stepYPx * (ln(1f + DepthK * d) / DepthK)
                                } else {
                                    topAnchorPx + pillHeightPx * 0.5f + d * stepYPx * 1.45f
                                }
                                val waveAmp = waveAmpBase * (1f - (d / 28f).coerceIn(0f, 0.72f))
                                // A diagonal, compact helix reads as a single ribbon at rest.
                                val phase = d * 0.42f - 0.45f
                                val xRibbon = widthPx * 0.5f + sin(phase) * waveAmp
                                val rotRibbon = -13f + cos(phase) * 4f
                                val alpha0 = when {
                                    d < 0f -> (1f + d / 1.5f).coerceIn(0f, 1f)
                                    d > 12f -> (1f - (d - 12f) / 10f).coerceIn(0f, 1f)
                                    else -> 1f
                                }

                                // --- Pose 1..3: Continuous Fan -> Radial Pinwheel -> 3D Orbit Scatter ---
                                val fanT = smoothstep(0f, 0.52f, s)
                                val wheelT = smoothstep(0.28f, 0.74f, s)
                                val scatterT = smoothstep(0.66f, 1f, s)

                                val pivotX = lerp(
                                    lerp(widthPx * 0.90f, widthPx * 0.72f, wheelT),
                                    widthPx * 0.50f,
                                    scatterT,
                                )
                                val pivotY = lerp(
                                    lerp(heightPx * 0.50f, heightPx * 0.62f, wheelT),
                                    heightPx * 0.48f,
                                    scatterT,
                                )
                                val thetaStart = -0.82f
                                val angleStep = lerp(0.18f, 0.42f, wheelT) + scatterT * 0.52f
                                val theta = thetaStart - d * angleStep

                                val wheelRadiusBase = lerp(widthPx * 0.64f, widthPx * 0.51f, wheelT)
                                val rWheel = wheelRadiusBase * (1f / (1f + 0.072f * d.coerceAtLeast(0f))).coerceAtLeast(0.22f)
                                val jitter = sin(index * 2.39996f)
                                val rScatter = widthPx * (0.32f + 0.14f * abs(d) + 0.20f * jitter)
                                val r = lerp(rWheel, rScatter, scatterT)

                                val xPolar = pivotX + cos(theta) * r
                                val yPolar = pivotY + sin(theta) * r
                                // atan2(sin, |cos|) keeps every spoke continuous around 360 deg without flipping text upside down.
                                val spokeDeg = Math.toDegrees(atan2(sin(theta).toDouble(), abs(cos(theta)).toDouble())).toFloat()
                                val rotPolar = spokeDeg + scatterT * (jitter * 24f)

                                val scaleWheel = if (d >= 0f) {
                                    (1f / (1f + 0.088f * d)).coerceAtLeast(0.26f)
                                } else {
                                    (1f + 0.06f * (-d)).coerceAtMost(1.12f)
                                }
                                val scaleScatter = (0.76f + 0.30f * jitter - 0.020f * abs(d)).coerceIn(0.34f, 1.05f)
                                val scalePolar = lerp(scaleWheel, scaleScatter, scatterT)

                                val alphaPolar = when {
                                    d < -2.2f -> (1f + (d + 2.2f) / 1.5f).coerceIn(0f, 1f)
                                    d > 16f -> (1f - (d - 16f) / 8f).coerceIn(0f, 1f)
                                    else -> 1f
                                } * lerp(1f, (0.58f + 0.42f * (0.5f + 0.5f * jitter)).coerceIn(0.35f, 1f), scatterT)

                                val finalX = lerp(xRibbon, xPolar, fanT)
                                val finalY = lerp(yRibbon, yPolar, fanT)
                                val finalScale = lerp(scale0, scalePolar, fanT)
                                val finalRot = lerp(rotRibbon, rotPolar, fanT)
                                val finalAlpha = lerp(alpha0, alphaPolar, fanT)

                                transformOrigin = TransformOrigin(0.5f, 0.5f)
                                translationX = finalX - pillWidthPx * 0.5f
                                translationY = finalY - pillHeightPx * 0.5f
                                scaleX = finalScale
                                scaleY = finalScale
                                rotationZ = finalRot
                                alpha = finalAlpha
                            },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SpiralPill(
    title: String,
    artist: String,
    artwork: String?,
    width: Dp,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val tones by produceState(artwork?.let(::cachedArtworkTones), artwork) {
        value = artwork?.let { cachedArtworkTones(it) ?: loadArtworkTones(context, it) }
    }
    val colors = Liquid.colors
    val (targetLight, targetDark) = remember(tones, colors) {
        spiralPillColors(tones?.let { colors.artworkPalette(it).tones })
    }
    val light = animateColorAsState(targetLight, if (artworkMotion()) tween(420) else androidx.compose.animation.core.snap(), label = "pillLight")
    val dark = animateColorAsState(targetDark, if (artworkMotion()) tween(420) else androidx.compose.animation.core.snap(), label = "pillDark")
    val interaction = remember { MutableInteractionSource() }
    var cachedLight by remember { mutableStateOf(Color.Unspecified) }
    var cachedDark by remember { mutableStateOf(Color.Unspecified) }
    var cachedW by remember { mutableFloatStateOf(-1f) }
    var cachedH by remember { mutableFloatStateOf(-1f) }
    var cachedPillBrush by remember { mutableStateOf<Brush?>(null) }

    Row(
        modifier = modifier
            .width(width)
            .height(PillHeight)
            .pressScale(interaction, 0.96f)
            .clip(PillShape)
            .drawBehind {
                val l = light.value
                val d = dark.value
                val brush = cachedPillBrush
                val resolved = if (brush != null && cachedLight == l && cachedDark == d && cachedW == size.width && cachedH == size.height) {
                    brush
                } else {
                    Brush.linearGradient(
                        colors = listOf(l, d),
                        start = Offset.Zero,
                        end = Offset(size.width, size.height),
                    ).also {
                        cachedLight = l
                        cachedDark = d
                        cachedW = size.width
                        cachedH = size.height
                        cachedPillBrush = it
                    }
                }
                drawRect(resolved)
            }
            .border(0.75.dp, Color.White.copy(alpha = 0.16f), PillShape)
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick()
                },
            )
            .padding(start = 8.dp, end = 12.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Artwork(
            model = artwork?.resize(200, 200),
            shape = PillArtShape,
            hairline = false,
            modifier = Modifier.size(PillArtSize),
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
            Text(
                text = title,
                fontFamily = InterDisplay,
                fontWeight = FontWeight.Bold,
                fontSize = 13.5.sp,
                lineHeight = 16.sp,
                letterSpacing = (-0.2).sp,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (artist.isNotBlank()) {
                Text(
                    text = artist,
                    fontFamily = InterText,
                    fontWeight = FontWeight.Medium,
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    color = Color.White.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun SpiralAmbientBackdrop(artworkOf: () -> String?) {
    val colors = Liquid.colors
    val context = LocalContext.current
    val artwork = artworkOf()
    val tones by produceState(artwork?.let(::cachedArtworkTones), artwork) {
        if (artwork != null) value = cachedArtworkTones(artwork) ?: loadArtworkTones(context, artwork)
    }
    val baseBg = if (colors.isDark && !colors.themed) Color(0xFF141519) else colors.background
    val washTarget = tones?.let {
        lerp(baseBg, colors.artworkPalette(it).tones.vivid, if (colors.isDark) 0.16f else 0.09f)
    } ?: baseBg
    val wash = animateColorAsState(washTarget, if (artworkMotion()) tween(420) else androidx.compose.animation.core.snap(), label = "spiralWash")
    var cachedWash by remember { mutableStateOf(Color.Unspecified) }
    var cachedBase by remember { mutableStateOf(Color.Unspecified) }
    var cachedW by remember { mutableFloatStateOf(-1f) }
    var cachedH by remember { mutableFloatStateOf(-1f) }
    var cachedBgBrush by remember { mutableStateOf<Brush?>(null) }
    Box(
        Modifier
            .fillMaxSize()
            .drawBehind {
                val wColor = wash.value
                drawRect(baseBg)
                val brush = cachedBgBrush
                val resolved = if (brush != null && cachedWash == wColor && cachedBase == baseBg && cachedW == size.width && cachedH == size.height) {
                    brush
                } else {
                    Brush.radialGradient(
                        colors = listOf(wColor, baseBg),
                        center = Offset(size.width * 0.5f, size.height * 0.35f),
                        radius = maxOf(size.width, size.height) * 0.85f,
                    ).also {
                        cachedWash = wColor
                        cachedBase = baseBg
                        cachedW = size.width
                        cachedH = size.height
                        cachedBgBrush = it
                    }
                }
                drawRect(resolved)
            },
    )
}

@Composable
private fun SpiralCaption(textOf: () -> String?) {
    val text = textOf() ?: return
    Text(
        text = text,
        fontSize = 13.sp,
        color = Liquid.colors.secondaryLabel,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun SpiralRoundButton(action: StackAction) {
    val colors = Liquid.colors
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier
            .size(38.dp)
            .pressScale(interaction, 0.88f)
            .background(colors.gray5, CircleShape)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = action.onClick)
            .semantics { contentDescription = action.label },
        contentAlignment = Alignment.Center,
    ) {
        when {
            action.painter != null -> androidx.compose.foundation.Image(action.painter, null, Modifier.size(20.dp))
            action.icon != null -> Icon(action.icon, null, tint = colors.label, modifier = Modifier.size(19.dp))
        }
    }
}
