package com.shiny.music.ui.liquid.home

import com.shiny.music.ui.liquid.customize.meltIntoScene
import coil3.imageLoader
import coil3.request.ImageRequest
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import coil3.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.em
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.spring
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import com.music.innertube.models.SongItem
import com.music.innertube.models.YTItem
import com.shiny.music.constants.DataSaverEnabledKey
import com.shiny.music.models.MediaMetadata
import com.shiny.music.ui.liquid.LiquidPrefs
import com.shiny.music.ui.liquid.player.rememberMotionArtwork
import com.shiny.music.ui.player.CanvasArtworkPlayer
import com.shiny.music.utils.rememberPreference
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import com.shiny.music.ui.liquid.LocalPageCovered
import com.shiny.music.ui.liquid.player.styles.ring.BlurEffectCache
import kotlinx.coroutines.CoroutineStart
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shiny.music.R
import com.shiny.music.db.entities.RecSurface
import com.shiny.music.db.entities.Song
import com.shiny.music.home.AroundNowSection
import com.shiny.music.home.Daypart
import com.shiny.music.home.DiscoveryMixSection
import com.shiny.music.home.HeroMixSection
import com.shiny.music.home.HomeSection
import com.shiny.music.home.RediscoverSection
import com.shiny.music.home.StartHereSection
import com.shiny.music.home.barCovers
import com.shiny.music.home.pickSongs
import com.shiny.music.home.topPickCovers
import com.shiny.music.playback.queues.PlaybackOrigin
import com.shiny.music.ui.liquid.Artwork
import com.shiny.music.ui.liquid.customize.withCoverRounding
import com.shiny.music.ui.liquid.GlassIconButton
import com.shiny.music.ui.liquid.GlassKind
import com.shiny.music.ui.liquid.Liquid
import com.shiny.music.ui.liquid.ArtworkPalette
import com.shiny.music.ui.liquid.NeutralTones
import com.shiny.music.ui.liquid.rememberArtworkPalette
import com.shiny.music.ui.liquid.LiquidActions
import com.shiny.music.ui.liquid.LiquidTypography
import com.shiny.music.ui.liquid.PageMargin
import com.shiny.music.ui.liquid.SkeletonBlock
import com.shiny.music.ui.theme.pressScale
import com.shiny.music.ui.utils.resize
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor

private val MixOrigin = PlaybackOrigin(RecSurface.HomeMix)
private val AroundNowOrigin = PlaybackOrigin(RecSurface.HomeAroundNow)
private val RediscoverOrigin = PlaybackOrigin(RecSurface.HomeRediscover)
private val HeroMaxWidth = 340.dp
private val HeroGap = 12.dp
private val HeroOverlap = 64.dp
private val HeroShape = RoundedCornerShape(22.dp)
private val HeroDisc = 50.dp
private val HeroTitleStyle = LiquidTypography.title1.copy(fontSize = 26.sp, lineHeight = 31.sp)
private val HeroArtistsStyle = LiquidTypography.subheadline.copy(fontSize = 14.sp, lineHeight = 18.sp)
@Stable
internal class HomeHeroState(val list: LazyListState) {
    val pos = Animatable(0f)
    val glow = Animatable(1f)
    var tone by mutableStateOf(NeutralHeroTone)

    suspend fun afterglow() {
        glow.snapTo(0f)
        glow.animateTo(1f, tween(820, easing = androidx.compose.animation.core.LinearEasing))
    }
}

@Composable
internal fun BoxScope.HomeAmbience(hero: HomeHeroState, page: LazyListState, reduceMotion: Boolean) {
    val colors = Liquid.colors
    val tint = animateColorAsState(
        homeLight(hero.tone, colors),
        if (reduceMotion) snap() else tween(1200, easing = CubicBezierEasing(.16f, 1f, .3f, 1f)), label = "coverLight",
    )
    // Anchor the spill to the measured item, including reordered or resized tops.
    // Scrolling moves the layer without rebuilding a gradient at every pixel.
    Spacer(Modifier.fillMaxWidth().height(300.dp)
        .graphicsLayer {
            val top = page.layoutInfo.visibleItemsInfo.firstOrNull {
                it.key == "hero" || (it.key as? String)?.startsWith("home_top_") == true
            }
            if (top == null) alpha = 0f else {
                translationY = top.offset + top.size - 110.dp.toPx()
                alpha = (1f + top.offset.toFloat() / top.size.coerceAtLeast(1)).coerceIn(0f, 1f)
            }
        }
        .drawWithCache {
            val light = Brush.verticalGradient(
                0f to Color.Transparent, .25f to tint.value,
                .43f to tint.value.copy(alpha = tint.value.alpha * .66f), 1f to Color.Transparent,
            )
            onDrawBehind { drawRect(light) }
        })
}

@Composable
internal fun rememberReveal(key: String, seen: MutableSet<String>, reduceMotion: Boolean): Modifier {
    if (reduceMotion) return Modifier
    val already = remember(key) { key in seen }
    if (already) return Modifier
    val progress = remember(key) { Animatable(0f) }
    LaunchedEffect(key) {
        // marked first, so a fling that drops the row mid-reveal doesn't replay it
        seen.add(key)
        progress.animateTo(1f, tween(RevealMs, delayMillis = HomeReveal.burstDelay(), easing = RevealEasing))
    }
    val rise = with(LocalDensity.current) { 10.dp.toPx() }
    return Modifier.graphicsLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * rise
    }
}

internal val RevealEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
internal const val RevealMs = 330

// reveals that start together (a page of rows landing at once) go one after another
internal object HomeReveal {
    private const val MaxSeenCards = 400
    private var burstAt = 0L
    private var burst = 0
    val seenCards = LinkedHashSet<String>()

    fun markCardSeen(key: String) {
        if (seenCards.add(key) && seenCards.size > MaxSeenCards) {
            val it = seenCards.iterator()
            if (it.hasNext()) {
                it.next()
                it.remove()
            }
        }
    }

    fun burstDelay(): Int {
        val now = android.os.SystemClock.uptimeMillis()
        if (now - burstAt > 120) {
            burstAt = now
            burst = 0
        }
        return minOf(burst++, 3) * 32
    }
}

// a card fades and rises the first time it shows, each a beat after the one before it
@Composable
internal fun Modifier.cardReveal(key: String, index: Int): Modifier {
    if (com.shiny.music.ui.liquid.appearance.rememberReducedMotion() ||
        !com.shiny.music.ui.liquid.customize.CustomizeLook.animations) return this
    val already = remember(key) { key in HomeReveal.seenCards }
    if (already) return this
    val progress = remember(key) { Animatable(0f) }
    LaunchedEffect(key) {
        HomeReveal.markCardSeen(key)
        progress.animateTo(1f, tween(RevealMs, delayMillis = minOf(index, 3) * 28, easing = RevealEasing))
    }
    val rise = with(LocalDensity.current) { 10.dp.toPx() }
    return graphicsLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * rise
        scaleX = 0.975f + progress.value * 0.025f
        scaleY = scaleX
    }
}

// scrolling away the hero rides up a little, zooms, dims and fades, like a playlist cover
internal fun Modifier.heroScrollAway(progress: () -> Float): Modifier = graphicsLayer {
    val p = progress()
    translationY = p * size.height * 0.2f
    val zoom = 1f + p * 0.22f
    scaleX = zoom
    scaleY = zoom
    transformOrigin = TransformOrigin(0.5f, 0.35f)
    alpha = 1f - smoothstep(0.2f, 0.85f, p)
    // softens as it goes, from just past rest to a little over half way
    val soft = 30f * smoothstep(HeroStillFrom, 0.55f, p)
    renderEffect = if (alpha > 0f && soft > 0.5f && com.shiny.music.ui.liquid.customize.CustomizeLook.elementBlur) BlurEffectCache.get(soft) else null
}.drawWithContent {
    val p = progress()
    if (p >= 0.85f) return@drawWithContent
    drawContent()
    if (p > 0f) drawRect(Color.Black.copy(alpha = 0.22f * p))
}.graphicsLayer()

private fun smoothstep(from: Float, to: Float, x: Float): Float {
    val t = ((x - from) / (to - from)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun OnColorButton(
    text: String,
    icon: ImageVector,
    primary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .heightIn(min = 44.dp)
            .pressScale(interaction, 0.95f)
            .clip(CircleShape)
            .background(if (primary) Color.White else Color.White.copy(alpha = 0.18f))
            .combinedClickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        val content = if (primary) Color.Black else Color.White
        Icon(icon, null, tint = content, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, style = LiquidTypography.headline, color = content, maxLines = 1)
    }
}

@Composable
private fun cardTitle(section: HomeSection): String = when (section) {
    is HeroMixSection -> stringResource(
        if (section.offlineOnly) R.string.home_mix_offline else when (section.daypart) {
            Daypart.Morning -> R.string.home_mix_morning
            Daypart.Afternoon -> R.string.home_mix_afternoon
            Daypart.Evening -> R.string.home_mix_evening
            Daypart.Night -> R.string.home_mix_night
        },
    )
    is AroundNowSection -> stringResource(
        when (section.daypart) {
            Daypart.Morning -> R.string.home_around_morning
            Daypart.Afternoon -> R.string.home_around_afternoon
            Daypart.Evening -> R.string.home_around_evening
            Daypart.Night -> R.string.home_around_night
        },
    )
    is DiscoveryMixSection -> stringResource(R.string.home_discovery_mix)
    is RediscoverSection -> stringResource(R.string.home_rediscover)
    else -> stringResource(R.string.home_start_device_title)
}

private fun artistsLine(songs: List<Song>): String =
    songs.asSequence()
        .flatMap { it.artists.asSequence().take(1) }
        .map { it.name }
        .filter { it.isNotBlank() }
        .distinct()
        .take(3)
        .joinToString()

// One slide at the top of home: what it is, why it's there, optional motion artwork, and what primary action does.
internal class HeroCard(
    val opensPage: Boolean = false,
    val isJumpBackIn: Boolean = false,
    val key: String,
    val label: String,
    val labelCover: String?,
    val labelName: String?,
    val roundCover: Boolean,
    val title: String,
    val byline: String = "",
    val art: String?,
    val mediaId: String?,
    val metadata: MediaMetadata? = null,
    val collage: List<String> = emptyList(),
    val play: () -> Unit,
)

// Showcase top of Home: full-bleed cross-blurring slides with Jump Back In collage,
// motion artwork, velocity-aware swipe gestures, and seamless melt into the shelves below.
@Composable
internal fun HeroCarousel(
    modifier: Modifier = Modifier,
    hero: HomeHeroState,
    cards: List<HeroCard>,
    activeId: String?,
    isPlaying: Boolean,
    reduceMotion: Boolean,
    actions: LiquidActions,
    scrollProgress: () -> Float = { 0f },
) {
    if (cards.isEmpty()) return
    val n = cards.size
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    var dragging by remember { mutableStateOf(false) }
    var touched by remember { mutableStateOf(false) }
    var manualBrowsing by remember { mutableStateOf(false) }
    val height = heroHeight()

    fun distance(i: Int): Float {
        val raw = (i - hero.pos.value) % n
        return ((raw + n + n / 2f) % n) - n / 2f
    }
    val visible by remember(hero, n) { derivedStateOf { (0 until n).filter { abs(distance(it)) < 0.999f } } }
    val latestProgress by androidx.compose.runtime.rememberUpdatedState(scrollProgress)
    val nearTop by remember { derivedStateOf { latestProgress() < HeroStillFrom } }

    val context = LocalContext.current
    val pageCovered by LocalPageCovered.current
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    val lifecycleState by lifecycle.currentStateFlow.collectAsState()
    val covered = pageCovered || !lifecycleState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)
    val dataSaver by rememberPreference(DataSaverEnabledKey, false)
    val current by remember(n) { derivedStateOf { Math.floorMod(hero.pos.value.roundToInt(), n) } }
    LaunchedEffect(n, reduceMotion, dragging, touched, manualBrowsing, covered, nearTop) {
        if (dragging || touched || manualBrowsing) return@LaunchedEffect
        // A press or lifecycle change can interrupt an automatic dissolve.
        val nearest = hero.pos.value.roundToInt().toFloat()
        if (hero.pos.value != nearest) {
            if (reduceMotion || covered || !nearTop) hero.pos.snapTo(nearest)
            else hero.pos.animateTo(nearest, HeroSettle)
        }
        if (reduceMotion || n < 2 || covered || !nearTop) return@LaunchedEffect
        while (true) {
            delay(13_000L)
            // Paused while scrolled away so the showcase stays still behind the fading chrome.
            if (!nearTop || hero.list.isScrollInProgress) continue
            hero.pos.animateTo(hero.pos.value.roundToInt() + 1f, HeroFade)
        }
    }
    // Warm the current and next cover so neither frame 0 nor auto-advance fades in from nothing.
    LaunchedEffect(current, cards, dataSaver, covered) {
        if (covered || dataSaver) return@LaunchedEffect
        cards[current].art?.let { url ->
            context.imageLoader.enqueue(ImageRequest.Builder(context).data(url).build())
        }
        cards[Math.floorMod(current + 1, n)].art?.let { url ->
            context.imageLoader.enqueue(ImageRequest.Builder(context).data(url).build())
        }
    }

    val instant by androidx.compose.runtime.rememberUpdatedState(reduceMotion)
    val flickThresholdPx = with(LocalDensity.current) { 360.dp.toPx() }
    val swipeModifier = if (n > 1) {
        Modifier
            .pointerInput(n) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    touched = true
                    try {
                        do {
                            val event = awaitPointerEvent()
                        } while (event.changes.any { it.pressed })
                    } finally {
                        touched = false
                    }
                }
            }
            .pointerInput(n) {
                val velocityTracker = VelocityTracker()
                detectHorizontalDragGestures(
                    onDragStart = {
                        velocityTracker.resetTracking()
                        dragging = true
                        manualBrowsing = true
                    },
                onDragEnd = {
                    dragging = false
                    val vx = velocityTracker.calculateVelocity().x
                    val pos = hero.pos.value
                    val target = when {
                        vx < -flickThresholdPx -> floor(pos) + 1f
                        vx > flickThresholdPx -> ceil(pos) - 1f
                        else -> pos.roundToInt().toFloat()
                    }
                    haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    scope.launch { if (instant) hero.pos.snapTo(target) else hero.pos.animateTo(target, HeroSettle) }
                },
                onDragCancel = {
                    dragging = false
                    scope.launch {
                        val target = hero.pos.value.roundToInt().toFloat()
                        if (instant) hero.pos.snapTo(target) else hero.pos.animateTo(target, HeroSettle)
                    }
                },
            ) { change, dx ->
                change.consume()
                velocityTracker.addPointerInputChange(change)
                scope.launch(start = CoroutineStart.UNDISPATCHED) {
                    hero.pos.snapTo(hero.pos.value - dx / size.width.toFloat())
                }
                }
            }
    } else {
        Modifier
    }

    val selected = cards[current]
    val selectedPalette = rememberArtworkPalette(hero.tone.cover ?: NeutralTones)
    val themed = Liquid.colors.themed
    val active = selected.mediaId != null && selected.mediaId == activeId
    val selectedPlaying = active && isPlaying
    val scrolling by remember(hero) { derivedStateOf { hero.list.isScrollInProgress } }
    val allowEffects = !reduceMotion && !covered && nearTop && !scrolling
    Box(modifier.fillMaxWidth().height(height).clipToBounds().then(swipeModifier)) {
        // Mask the composited covers once so the shelf light stays steady
        // during a dissolve, even when both slides are visible.
        val melt = if (Liquid.colors.scene != null) Modifier.meltIntoScene(.84f)
        else Modifier.graphicsLayer {
            compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen
        }.drawWithCache {
            val mask = Brush.verticalGradient(.84f to Color.Black, 1f to Color.Transparent)
            onDrawWithContent {
                drawContent()
                drawRect(mask, blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
            }
        }
        Box(Modifier.fillMaxSize().then(melt)) {
            visible.forEachIndexed { layer, index ->
                val card = cards[index]
                key(card.key) {
                    val centered by remember(hero, index, n) { derivedStateOf { abs(distance(index)) < 0.05f } }
                    val frame = rememberHeroFrame(card.art, !dataSaver && !covered)
                    if (current == index) {
                        LaunchedEffect(frame.tone) { hero.tone = frame.tone }
                    }
                    Box(Modifier.fillMaxSize().graphicsLayer {
                        val away = abs(distance(index)).coerceAtMost(1f)
                        // An opaque base avoids a dip to black at the midpoint.
                        alpha = if (layer == 0) 1f else 1f - away
                        val scale = if (reduceMotion) 1f else 1f + away * .025f
                        scaleX = scale
                        scaleY = scale
                        renderEffect = if (reduceMotion || dragging || away > .96f) null else heroBlur(away * 12f)
                    }) {
                        HeroArtSlide(card, false,
                            allowEffects && !dragging && centered,
                            onPlay = {}, frame = frame, artOnly = true, reduceMotion = reduceMotion)
                    }
                }
            }
        }
        if (allowEffects) {
            Spacer(Modifier.fillMaxSize().drawWithCache {
                val glow = Brush.radialGradient(
                    listOf(lerp(if (themed) selectedPalette.tones.vivid else hero.tone.field, selectedPalette.title, .36f), Color.Transparent),
                    center = Offset(size.width * .26f, size.height * .52f), radius = size.maxDimension * .68f)
                onDrawBehind {
                    val t = hero.glow.value
                    if (t < 1f) {
                        val wave = kotlin.math.sin(t * Math.PI).toFloat()
                        withTransform({
                            translate(top = (t - .32f) * size.height * .55f)
                            scale(.7f + t, .7f + t)
                        }) { drawRect(glow, alpha = wave * .23f) }
                    }
                }
            })
        }
        HeroCaption(selectedPalette, selected, selectedPlaying, reduceMotion, {
            if (!selectedPlaying && !selected.opensPage && allowEffects) scope.launch {
                hero.afterglow()
            }
            if (active) actions.togglePlayPause() else selected.play()
        }, Modifier.align(Alignment.BottomStart))
    }
}

private fun heroBlur(radius: Float) =
    if (radius > 0.5f && com.shiny.music.ui.liquid.customize.CustomizeLook.elementBlur) BlurEffectCache.get(radius) else null

internal const val HeroHeightFraction = 0.6f

@Composable
internal fun heroHeight(): androidx.compose.ui.unit.Dp {
    val screen = LocalConfiguration.current
    val wide = screen.screenWidthDp > screen.screenHeightDp
    return screen.screenHeightDp.dp * (if (wide) 0.84f else HeroHeightFraction)
}

private val HeroFade = tween<Float>(1300, easing = CubicBezierEasing(0.32f, 0f, 0.15f, 1f))
internal const val HeroStillFrom = 0.08f
private val HeroSettle = tween<Float>(600, easing = FastOutSlowInEasing)


private enum class HeroPillKind { Play, Pause, View, Open }

private val HeroPillInk = Color(0xFF1F1F23)

@Composable
internal fun HeroArtSlide(
    card: HeroCard,
    playing: Boolean,
    motionAllowed: Boolean,
    onPlay: () -> Unit,
    frame: HeroFrame = HeroFrame(),
    artOnly: Boolean = false,
    reduceMotion: Boolean = true,
) {
    val background = Liquid.colors.background
    val dataSaver by rememberPreference(DataSaverEnabledKey, false)
    val motionPref by rememberPreference(LiquidPrefs.MotionArtwork, true)
    val motionEnabled = !reduceMotion && !card.isJumpBackIn && card.metadata != null && motionPref && !dataSaver
    val motion = if (motionEnabled) rememberMotionArtwork(card.metadata, enabled = true) else null
    var mediaPx by remember { mutableStateOf(IntSize.Zero) }
    var videoUnavailable by remember(motion) { mutableStateOf(false) }

    val dark = Liquid.colors.isDark
    val palette = rememberArtworkPalette(frame.tone.cover ?: NeutralTones)
    val themed = Liquid.colors.themed
    val scrim = remember(background, frame.brightness, dark, palette, themed) {
        val shadeColor = if (themed) lerp(Color.Black, palette.tones.edge, .65f) else Color.Black
        val shade = .49f + .30f * frame.brightness
        Brush.verticalGradient(
            0f to Color.Black.copy(alpha = 0.72f),
            0.22f to Color.Black.copy(alpha = 0.42f),
            0.40f to Color.Black.copy(alpha = 0.08f),
            0.55f to Color.Black.copy(alpha = shade * .79f),
            0.69f to shadeColor.copy(alpha = shade),
            0.82f to shadeColor.copy(alpha = if (dark) .88f else .75f),
            0.98f to background,
            1f to background,
        )
    }

    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize()
            .then(if (artOnly) Modifier else Modifier.meltIntoScene(.84f))
            .background(background)) {
            if (card.isJumpBackIn && card.collage.isNotEmpty()) {
                HeroCollageSlide(covers = card.collage, modifier = Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(scrim))
            } else {
                Box(
                    Modifier
                        .fillMaxSize()
                        .onSizeChanged { mediaPx = it },
                ) {
                    val video = motion != null && motion.preferredAnimationUrl != null && !videoUnavailable
                    val aspect = if (mediaPx.height > 0) mediaPx.width.toFloat() / mediaPx.height else 1f
                    val protect = !video && frame.haze != null && frame.protect(aspect)
                    if (protect) {
                        androidx.compose.foundation.Image(frame.haze, null,
                            modifier = Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .38f)))
                    }
                    val drift = remember { Animatable(0f) }
                    val breathe = motionAllowed && motionPref && !video && !dataSaver &&
                        !protect && !frame.busy && !frame.closeUp && frame.haze != null
                    LaunchedEffect(breathe) {
                        if (breathe) while (android.animation.ValueAnimator.areAnimatorsEnabled()) {
                            drift.animateTo(1f, tween(20_000, easing = FastOutSlowInEasing))
                            drift.animateTo(0f, tween(20_000, easing = FastOutSlowInEasing))
                        }
                    }
                    AsyncImage(
                        model = card.art,
                        contentDescription = null,
                        alignment = if (protect) Alignment.Center else androidx.compose.ui.BiasAbsoluteAlignment(
                            cropBias(frame.focusX, aspect / frame.aspect),
                            cropBias(frame.focusY, frame.aspect / aspect)),
                        contentScale = if (protect) ContentScale.Fit else ContentScale.Crop,
                        modifier = if (protect) Modifier.align(Alignment.TopCenter).padding(top = 48.dp)
                            .fillMaxWidth(.80f).fillMaxHeight(.62f).clip(RoundedCornerShape(18.dp))
                        else Modifier.fillMaxSize().graphicsLayer {
                            val t = if (reduceMotion || video) 0f else drift.value
                            scaleX = 1f + .035f * t
                            scaleY = scaleX
                            translationX = 2.dp.toPx() * t
                            translationY = -3.dp.toPx() * t
                        },
                    )
                    if (video && mediaPx.width > 0 && mediaPx.height > 0) {
                        CanvasArtworkPlayer(
                            primaryUrl = motion.animated,
                            fallbackUrl = motion.videoUrl,
                            sharpFor = mediaPx,
                            isPlaying = motionAllowed,
                            modifier = Modifier.fillMaxSize(),
                            onUnavailable = { videoUnavailable = true },
                        )
                    }
                }
                Box(Modifier.fillMaxSize().background(scrim))
            }
        }
        if (!artOnly) HeroCaption(palette, card, playing, reduceMotion, onPlay, Modifier.align(Alignment.BottomStart))
    }
}

@Composable
private fun HeroCaption(palette: ArtworkPalette, card: HeroCard, playing: Boolean, reduceMotion: Boolean, onPlay: () -> Unit, modifier: Modifier) {
    HeroInfo(
        palette = palette,
        byline = card.byline,
        reduceMotion = reduceMotion,
        kicker = if (playing) stringResource(R.string.home_now_playing) else card.label,
        labelName = if (playing) null else card.labelName,
        labelCover = card.labelCover,
        roundCover = card.roundCover,
        title = card.title,
        pill = when {
            card.isJumpBackIn -> HeroPillKind.Open
            card.opensPage -> HeroPillKind.View
            playing -> HeroPillKind.Pause
            else -> HeroPillKind.Play
        },
        onPillClick = onPlay,
        modifier = modifier,
    )
}

@Composable
private fun HeroCollageSlide(covers: List<String>, modifier: Modifier = Modifier) {
    BoxWithConstraints(
        modifier
            .background(Color(0xFF0E0F12))
            .clipToBounds(),
        contentAlignment = Alignment.Center,
    ) {
        val tileSide = (maxWidth / 3.4f).coerceAtLeast(88.dp)
        val shape = RoundedCornerShape(16.dp).withCoverRounding()
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.graphicsLayer {
                rotationZ = -11f
                scaleX = 1.18f
                scaleY = 1.18f
                translationY = -10.dp.toPx()
            },
        ) {
            for (row in 0 until 4) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.graphicsLayer {
                        translationX = if (row % 2 == 0) -18.dp.toPx() else 18.dp.toPx()
                    },
                ) {
                    for (col in 0 until 4) {
                        val url = covers[(row * 4 + col) % covers.size]
                        Artwork(
                            model = url,
                            shape = shape,
                            hairline = false,
                            modifier = Modifier.size(tileSide),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroInfo(
    palette: ArtworkPalette,
    byline: String,
    reduceMotion: Boolean,
    kicker: String?,
    labelName: String?,
    labelCover: String?,
    roundCover: Boolean,
    title: String,
    pill: HeroPillKind,
    onPillClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val compact = heroHeight().value / LocalDensity.current.fontScale < 368f
    val inline = byline.isNotBlank() && (compact || title.length + byline.length <= 14)
    val headline = if (inline) "$title · $byline" else title
    val credit = if (inline) "" else byline
    Column(modifier.padding(start = HomeHeroInset, end = HomeHeroInset, bottom = if (compact) 24.dp else 46.dp)) {
        if (kicker != null || labelName != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (kicker != null) Text(kicker, style = HeroKickerStyle, color = palette.metadata.copy(alpha = .92f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (labelName != null) {
                    Spacer(Modifier.width(5.dp))
                    if (labelCover != null) {
                        Artwork(
                            model = labelCover.resize(60, 60),
                            shape = if (roundCover) CircleShape else RoundedCornerShape(4.dp),
                            hairline = false,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                    }
                    Text(labelName, style = HeroKickerStyle.copy(fontWeight = FontWeight.Bold), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.height(4.dp))
        }
        val rise = with(LocalDensity.current) { 6.dp.roundToPx() }
        AnimatedContent(
            targetState = headline to credit,
            transitionSpec = {
                if (reduceMotion) (fadeIn(snap()) togetherWith fadeOut(snap())).using(null)
                else ((slideInVertically(tween(350, 105)) { rise } + fadeIn(tween(275, 105)))
                    togetherWith fadeOut(tween(100))).using(null)
            },
            contentAlignment = Alignment.BottomStart,
            label = "heroTitle",
        ) { (name, artist) ->
            Column {
                Text(name, style = HomeTitleStyle.copy(
                    fontSize = if (compact) 24.sp else 28.sp,
                    lineHeight = if (compact) 28.sp else 32.sp,
                    letterSpacing = (-.04).em,
                ), color = palette.title, maxLines = if (compact) 1 else 2, overflow = TextOverflow.Ellipsis)
                if (artist.isNotEmpty()) {
                    val reveal = remember { Animatable(if (reduceMotion) 1f else 0f) }
                    LaunchedEffect(reduceMotion) {
                        if (reduceMotion) reveal.snapTo(1f) else reveal.animateTo(1f, tween(300, 150))
                    }
                    Text(artist, style = HeroKickerStyle.copy(fontSize = 16.sp, lineHeight = 21.sp),
                        color = palette.metadata.copy(alpha = .94f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp).graphicsLayer { alpha = reveal.value })
                }
            }
        }
        Spacer(Modifier.height(if (compact) 4.dp else 9.dp))
        HeroPill(fill = palette.action, kind = pill, reduceMotion = reduceMotion, onClick = onPillClick)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HeroPill(
    fill: Color,
    kind: HeroPillKind,
    reduceMotion: Boolean,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val showArrow = kind == HeroPillKind.View || kind == HeroPillKind.Open
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .combinedClickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(vertical = 4.dp)
            .then(if (reduceMotion) Modifier else Modifier.pressScale(interaction, .94f))
            .clip(CircleShape)
            .background(fill.copy(alpha = .96f)),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = kind,
            transitionSpec = { if (reduceMotion) (fadeIn(snap()) togetherWith fadeOut(snap())).using(null) else heroPillSwap() },
            label = "heroPill",
        ) { current ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .heightIn(min = 40.dp)
                    .padding(
                        start = 18.dp,
                        end = if (showArrow) 15.dp else 18.dp,
                    ),
            ) {
                when (current) {
                    HeroPillKind.Play, HeroPillKind.Pause -> {
                        Icon(
                            imageVector = if (current == HeroPillKind.Pause) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = HeroPillInk,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    HeroPillKind.View, HeroPillKind.Open -> Unit
                }
                Text(
                    text = when (current) {
                        HeroPillKind.Play -> stringResource(R.string.liquid_play)
                        HeroPillKind.Pause -> stringResource(R.string.pause)
                        HeroPillKind.View -> stringResource(R.string.home_hero_view)
                        HeroPillKind.Open -> stringResource(R.string.home_hero_open)
                    },
                    style = HeroKickerStyle.copy(fontWeight = FontWeight.Bold),
                    color = HeroPillInk,
                )
                if (current == HeroPillKind.View || current == HeroPillKind.Open) {
                    Spacer(Modifier.width(5.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        tint = HeroPillInk,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }
    }
}

private fun <S> AnimatedContentTransitionScope<S>.heroPillSwap(): ContentTransform =
    (scaleIn(initialScale = 0.7f, animationSpec = spring(dampingRatio = 0.6f, stiffness = 620f)) + fadeIn(tween(130)))
        .togetherWith(scaleOut(targetScale = 0.7f, animationSpec = tween(100)) + fadeOut(tween(90)))
        .using(SizeTransform(clip = false) { _, _ -> spring(dampingRatio = 0.75f, stiffness = 520f) })

private val HeroKickerStyle = TextStyle(fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 17.sp, letterSpacing = (-0.03).em)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StyleButton(onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val label = stringResource(R.string.style_choose)
    Box(
        Modifier
            .padding(end = 4.dp)
            .size(HeroDisc)
            .pressScale(interaction, 0.88f)
            .clip(CircleShape)
            .combinedClickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Rounded.Tune, null, tint = Liquid.colors.label, modifier = Modifier.size(24.dp))
    }
}

@Composable
internal fun ShowcaseHeroSkeleton() {
    val height = heroHeight()
    val compact = height.value / LocalDensity.current.fontScale < 368f
    val background = Liquid.colors.background
    Box(
        Modifier
            .fillMaxWidth()
            .height(height)
            .meltIntoScene()
            .background(
                Brush.verticalGradient(
                    0f to Color.White.copy(alpha = 0.06f),
                    0.55f to Color.White.copy(alpha = 0.03f),
                    1f to background,
                ),
            ),
    ) {
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .padding(start = HomeHeroInset, end = HomeHeroInset, bottom = if (compact) 28.dp else 50.dp),
        ) {
            SkeletonBlock(Modifier.size(width = 110.dp, height = 14.dp), shape = CircleShape)
            Spacer(Modifier.height(10.dp))
            SkeletonBlock(Modifier.fillMaxWidth(0.72f).height(26.dp), shape = RoundedCornerShape(8.dp))
            if (!compact) {
                Spacer(Modifier.height(6.dp))
                SkeletonBlock(Modifier.size(width = 132.dp, height = 17.dp), shape = CircleShape)
            }
            Spacer(Modifier.height(if (compact) 8.dp else 13.dp))
            SkeletonBlock(Modifier.size(width = 96.dp, height = 40.dp), shape = CircleShape)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
internal fun JumpBackInSheet(
    items: List<YTItem>,
    actions: LiquidActions,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val colors = Liquid.colors
    val songs = remember(items) { items.filterIsInstance<SongItem>() }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.secondaryGroupedBackground,
        contentColor = colors.label,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = PageMargin)
                .padding(bottom = 20.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.home_jump_back_in), style = LiquidTypography.title2, color = colors.label)
                if (songs.isNotEmpty()) {
                    val interaction = remember { MutableInteractionSource() }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .pressScale(interaction, 0.94f)
                            .clip(CircleShape)
                            .background(colors.accent.copy(alpha = 0.16f))
                            .combinedClickable(
                                interactionSource = interaction,
                                indication = null,
                                onClick = {
                                    actions.playSongItems(title = null, songs = songs, shuffle = true)
                                    onDismiss()
                                },
                            )
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                    ) {
                        Icon(Icons.Rounded.Shuffle, null, tint = colors.accent, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(stringResource(R.string.home_jump_random), style = HeroKickerStyle.copy(fontWeight = FontWeight.SemiBold), color = colors.accent)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp),
            ) {
                items(items, key = { it.id }) { item ->
                    val interaction = remember { MutableInteractionSource() }
                    Column(
                        Modifier
                            .pressScale(interaction, 0.95f)
                            .combinedClickable(
                                interactionSource = interaction,
                                indication = null,
                                onClick = {
                                    actions.open(item)
                                    onDismiss()
                                },
                                onLongClick = { actions.menu(item) },
                            ),
                    ) {
                        Artwork(
                            model = item.thumbnail?.resize(360, 360),
                            shape = RoundedCornerShape(14.dp).withCoverRounding(),
                            modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = item.title,
                            style = HomeCardTitleStyle,
                            color = colors.label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        item.cardSubtitle()?.let { sub ->
                            Text(
                                text = sub,
                                style = HomeCardSubtitleStyle,
                                color = colors.secondaryLabel,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun HeroSkeleton() {
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .padding(top = 10.dp),
    ) {
        val width = (maxWidth * 0.78f).coerceAtMost(HeroMaxWidth)
        LazyRow(
            contentPadding = PaddingValues(horizontal = (maxWidth - width) / 2),
            horizontalArrangement = Arrangement.spacedBy(HeroGap),
            userScrollEnabled = false,
        ) {
            items(2) {
                SkeletonBlock(Modifier.size(width = width, height = width + HeroOverlap), shape = HeroShape)
            }
        }
    }
}

@Composable
internal fun QuietStart(online: Boolean) {
    val colors = Liquid.colors
    Column(
        Modifier
            .padding(horizontal = PageMargin)
            .padding(top = 24.dp, bottom = 6.dp)
            .fillMaxWidth(),
    ) {
        Text(
            text = stringResource(if (online) R.string.home_quiet_title else R.string.home_quiet_offline_title),
            style = LiquidTypography.title2,
            color = colors.label,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = stringResource(if (online) R.string.home_quiet_body else R.string.home_quiet_offline_body),
            style = LiquidTypography.subheadline,
            color = colors.secondaryLabel,
        )
    }
}

@Composable
internal fun OfflineNotice() {
    val colors = Liquid.colors
    Row(
        Modifier
            .padding(horizontal = PageMargin)
            .padding(top = 6.dp)
            .fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.CloudOff, null, tint = colors.secondaryLabel, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            text = stringResource(R.string.home_offline_title),
            style = LiquidTypography.footnote,
            color = colors.secondaryLabel,
        )
    }
}
