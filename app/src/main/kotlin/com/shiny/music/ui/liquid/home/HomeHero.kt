package com.shiny.music.ui.liquid.home

import coil3.imageLoader
import coil3.request.ImageRequest
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import coil3.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.em
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.graphics.TransformOrigin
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
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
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
import androidx.compose.runtime.mutableStateMapOf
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
import com.shiny.music.ui.liquid.LiquidActions
import com.shiny.music.ui.liquid.LiquidTypography
import com.shiny.music.ui.liquid.NeutralTones
import com.shiny.music.ui.liquid.PageMargin
import com.shiny.music.ui.liquid.SkeletonBlock
import com.shiny.music.ui.liquid.cachedArtworkTones
import com.shiny.music.ui.liquid.loadArtworkTones
import com.shiny.music.ui.liquid.rememberArtworkTones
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
private val AmbienceHeight = 640.dp
private val ExpoOut = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
private const val TonePx = 240

@Stable
internal class HomeHeroState(val list: LazyListState) {
    val tones = mutableStateMapOf<Int, HeroTone>()
    val pos = Animatable(0f)

    private var lastAmbienceColor = Color.Unspecified
    private var lastAmbienceHeight = -1f
    private var lastAmbienceBrush: Brush? = null

    fun position(): Float = pos.value

    fun field(pale: Boolean): Color {
        val at = position().coerceAtLeast(0f)
        val before = tones[floor(at).toInt()] ?: NeutralHeroTone
        val after = tones[ceil(at).toInt()] ?: before
        return if (pale) {
            lerp(before.paleField, after.paleField, at - floor(at))
        } else {
            lerp(before.field, after.field, at - floor(at))
        }
    }

    fun cachedAmbienceBrush(colour: Color, height: Float): Brush {
        val existing = lastAmbienceBrush
        if (existing != null && colour == lastAmbienceColor && height == lastAmbienceHeight) return existing
        lastAmbienceColor = colour
        lastAmbienceHeight = height
        return Brush.verticalGradient(
            0f to colour,
            0.42f to colour.copy(alpha = 0.62f),
            1f to colour.copy(alpha = 0f),
        ).also { lastAmbienceBrush = it }
    }
}

@Composable
internal fun BoxScope.HomeAmbience(hero: HomeHeroState, page: LazyListState, reduceMotion: Boolean) {
    val pale = !Liquid.colors.isDark
    val fadeOverPx = with(LocalDensity.current) { 460.dp.toPx() }
    val appear = remember { Animatable(if (reduceMotion) 1f else 0f) }
    val toned = hero.tones.isNotEmpty()
    LaunchedEffect(toned) {
        if (toned) appear.animateTo(1f, tween(900, easing = ExpoOut))
    }
    Spacer(
        Modifier
            .align(Alignment.TopCenter)
            .fillMaxWidth()
            .height(AmbienceHeight)
            .graphicsLayer {
                val scrolled = when (page.firstVisibleItemIndex) {
                    0 -> page.firstVisibleItemScrollOffset.toFloat()
                    1 -> page.firstVisibleItemScrollOffset + 60.dp.toPx()
                    else -> fadeOverPx
                }
                translationY = -scrolled * 0.55f
                alpha = appear.value * (1f - scrolled / fadeOverPx).coerceIn(0f, 1f)
            }
            .drawBehind {
                val colour = hero.field(pale)
                val brush = hero.cachedAmbienceBrush(colour, size.height)
                drawRect(brush)
            },
    )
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
    val rise = with(LocalDensity.current) { 20.dp.toPx() }
    return Modifier.graphicsLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * rise
    }
}

internal val RevealEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
internal const val RevealMs = 520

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
        return minOf(burst++, 6) * 60
    }
}

// a card fades and rises the first time it shows, each a beat after the one before it
@Composable
internal fun Modifier.cardReveal(key: String, index: Int): Modifier {
    val already = remember(key) { key in HomeReveal.seenCards }
    if (already) return this
    val progress = remember(key) { Animatable(0f) }
    LaunchedEffect(key) {
        HomeReveal.markCardSeen(key)
        progress.animateTo(1f, tween(RevealMs, delayMillis = minOf(index, 4) * 60, easing = RevealEasing))
    }
    val rise = with(LocalDensity.current) { 20.dp.toPx() }
    return graphicsLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * rise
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
    renderEffect = if (soft > 0.5f && com.shiny.music.ui.liquid.customize.CustomizeLook.elementBlur) BlurEffectCache.get(soft) else null
}.drawWithContent {
    drawContent()
    val p = progress()
    if (p > 0f) drawRect(Color.Black.copy(alpha = 0.22f * p))
}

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
    val art: String?,
    val mediaId: String?,
    val metadata: MediaMetadata? = null,
    val collage: List<String> = emptyList(),
    val play: () -> Unit,
)

private data object GachaKey

// Showcase top of Home: full-bleed cross-blurring slides with Jump Back In collage, Random Plays reel,
// motion artwork, velocity-aware swipe gestures, and seamless melt into the shelves below.
@Composable
internal fun HeroCarousel(
    modifier: Modifier = Modifier,
    hero: HomeHeroState,
    cards: List<HeroCard>,
    gacha: List<HeroCard>,
    immersive: Boolean = true,
    activeId: String?,
    isPlaying: Boolean,
    reduceMotion: Boolean,
    actions: LiquidActions,
    scrollProgress: () -> Float = { 0f },
) {
    val pages: List<Any> = remember(cards, gacha) {
        buildList {
            addAll(cards)
            if (gacha.size >= 4) {
                val hasJump = cards.any { it.isJumpBackIn }
                add(minOf(if (hasJump) 2 else 1, size), GachaKey)
            }
        }
    }
    if (pages.isEmpty()) return
    val n = pages.size
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    var dragging by remember { mutableStateOf(false) }
    var touched by remember { mutableStateOf(false) }
    var manualBrowsing by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val height = LocalConfiguration.current.screenHeightDp.dp * HeroHeightFraction

    fun distance(i: Int): Float {
        val raw = (i - hero.pos.value) % n
        return ((raw + n + n / 2f) % n) - n / 2f
    }
    val visible by remember(n) { derivedStateOf { (0 until n).filter { abs(distance(it)) < 0.999f } } }

    val context = LocalContext.current
    val covered by LocalPageCovered.current
    val current by remember(n) { derivedStateOf { Math.floorMod(hero.pos.value.roundToInt(), n) } }
    LaunchedEffect(n, reduceMotion, dragging, touched, manualBrowsing, busy, covered) {
        if (reduceMotion || n < 2 || dragging || touched || manualBrowsing || covered) return@LaunchedEffect
        while (true) {
            val onGacha = pages[current] !is HeroCard
            // Random Plays waits longer, and holds while spinning or landed briefly.
            if (onGacha && busy) return@LaunchedEffect
            delay(if (onGacha) 12_000L else 7_000L)
            // Paused while scrolled away so the showcase stays still behind the fading chrome.
            if (scrollProgress() > HeroStillFrom) continue
            hero.pos.animateTo(hero.pos.value.roundToInt() + 1f, HeroFade)
        }
    }
    // Warm the current and next cover so neither frame 0 nor auto-advance fades in from nothing.
    LaunchedEffect(current, pages) {
        (pages[current] as? HeroCard)?.art?.let { url ->
            context.imageLoader.enqueue(ImageRequest.Builder(context).data(url).build())
        }
        (pages[Math.floorMod(current + 1, n)] as? HeroCard)?.art?.let { url ->
            context.imageLoader.enqueue(ImageRequest.Builder(context).data(url).build())
        }
    }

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
                        busy = false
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
                    scope.launch { hero.pos.animateTo(target, HeroSettle) }
                },
                onDragCancel = {
                    dragging = false
                    scope.launch { hero.pos.animateTo(hero.pos.value.roundToInt().toFloat(), HeroSettle) }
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

    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(height)
            .clipToBounds()
            .then(swipeModifier),
    ) {
        visible.forEach { index ->
            val page = pages[index]
            key(if (page is HeroCard) page.key else "gacha") {
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val away = abs(distance(index)).coerceAtMost(1f)
                            alpha = 1f - away
                            val scale = 1f + away * 0.04f
                            scaleX = scale
                            scaleY = scale
                            renderEffect = heroBlur(away * 28f)
                        },
                ) {
                    if (page is HeroCard) {
                        val playing = page.mediaId != null && page.mediaId == activeId
                        HeroArtSlide(
                            card = page,
                            playing = playing && isPlaying,
                            immersive = immersive,
                            motionAllowed = !reduceMotion && !dragging && !covered && scrollProgress() < HeroStillFrom && abs(distance(index)) < 0.05f,
                            onPlay = { if (playing) actions.togglePlayPause() else page.play() },
                        )
                    } else {
                        HeroGacha(pool = gacha, activeId = activeId, isPlaying = isPlaying, actions = actions, onBusy = { busy = it })
                    }
                }
            }
        }
    }
}

private fun heroBlur(radius: Float) =
    if (radius > 0.5f && com.shiny.music.ui.liquid.customize.CustomizeLook.elementBlur) BlurEffectCache.get(radius) else null

internal const val HeroHeightFraction = 0.6f
private val HeroFade = tween<Float>(1150, easing = CubicBezierEasing(0.32f, 0f, 0.15f, 1f))
internal const val HeroStillFrom = 0.08f
private val HeroSettle = tween<Float>(600, easing = FastOutSlowInEasing)
private val GachaPointerColor = Color(0xFFF0908D)
private val GachaRoll = CubicBezierEasing(0.15f, 0.45f, 0.2f, 1f)
private const val HeroDim = 0.36f

private enum class HeroPillKind { Play, Pause, View, Open, Roll, Rolling }

private val HeroPillFill = Color.White.copy(alpha = 0.82f)
private val HeroPillInk = Color(0xFF1F1F23)

@Composable
private fun HeroArtSlide(
    card: HeroCard,
    playing: Boolean,
    immersive: Boolean,
    motionAllowed: Boolean,
    onPlay: () -> Unit,
) {
    val background = Liquid.colors.background
    val dataSaver by rememberPreference(DataSaverEnabledKey, false)
    val motionPref by rememberPreference(LiquidPrefs.MotionArtwork, true)
    val motionEnabled = immersive && !card.isJumpBackIn && card.metadata != null && motionPref && !dataSaver
    val motion = if (motionEnabled) rememberMotionArtwork(card.metadata, enabled = true) else null
    var mediaPx by remember { mutableStateOf(IntSize.Zero) }
    var videoUnavailable by remember(motion) { mutableStateOf(false) }

    val scrim = remember(background) {
        Brush.verticalGradient(
            0f to Color.Black.copy(alpha = 0.72f),
            0.22f to Color.Black.copy(alpha = 0.42f),
            0.46f to Color.Black.copy(alpha = 0.08f),
            0.54f to Color.Black.copy(alpha = 0.14f),
            0.76f to background.copy(alpha = 0.76f),
            0.98f to background,
            1f to background,
        )
    }

    Box(Modifier.fillMaxSize().background(background)) {
        if (card.isJumpBackIn && card.collage.isNotEmpty()) {
            HeroCollageSlide(covers = card.collage, modifier = Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(scrim))
        } else if (immersive) {
            Box(
                Modifier
                    .fillMaxSize()
                    .onSizeChanged { mediaPx = it },
            ) {
                AsyncImage(
                    model = card.art,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                if (motion != null && motion.preferredAnimationUrl != null && !videoUnavailable && mediaPx.width > 0 && mediaPx.height > 0) {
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
        } else {
            val posterTones = rememberArtworkTones(card.art?.resize(240, 240), NeutralTones)
            val monoScale = if (posterTones.isMonochrome) 0.50f else 1f
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val maxDim = maxOf(w, h)
                val c1 = Offset(w * 0.25f, h * 0.28f)
                val r1 = maxDim * 0.78f
                drawCircle(
                    brush = Brush.radialGradient(
                        0f to posterTones.vivid.copy(alpha = 0.46f * monoScale),
                        0.55f to posterTones.vivid.copy(alpha = 0.18f * monoScale),
                        1f to Color.Transparent,
                        center = c1,
                        radius = r1,
                    ),
                    radius = r1,
                    center = c1,
                )
                val c2 = Offset(w * 0.78f, h * 0.40f)
                val r2 = maxDim * 0.66f
                drawCircle(
                    brush = Brush.radialGradient(
                        0f to posterTones.accent.copy(alpha = 0.34f * monoScale),
                        0.55f to posterTones.accent.copy(alpha = 0.12f * monoScale),
                        1f to Color.Transparent,
                        center = c2,
                        radius = r2,
                    ),
                    radius = r2,
                    center = c2,
                )
                drawRect(scrim)
            }
            BoxWithConstraints(Modifier.fillMaxWidth().align(Alignment.TopCenter).padding(top = 35.dp)) {
                val artSize = maxWidth * 0.66f
                AsyncImage(
                    model = card.art,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.align(Alignment.TopCenter).size(artSize).clip(RoundedCornerShape(28.dp).withCoverRounding()),
                )
            }
        }
        HeroInfo(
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
            modifier = Modifier.align(Alignment.BottomStart),
        )
    }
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
    kicker: String?,
    labelName: String?,
    labelCover: String?,
    roundCover: Boolean,
    title: String,
    pill: HeroPillKind,
    onPillClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.padding(start = HomeInset, end = HomeInset, bottom = 58.dp)) {
        if (kicker != null || labelName != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (kicker != null) Text(kicker, style = HeroKickerStyle, color = Color.White.copy(alpha = 0.72f), maxLines = 1)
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
        AnimatedContent(
            targetState = title,
            transitionSpec = { heroTitleSwap() },
            label = "heroTitle",
        ) { shownTitle ->
            Text(shownTitle, style = HomeTitleStyle, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(12.dp))
        HeroPill(kind = pill, onClick = onPillClick)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HeroPill(
    kind: HeroPillKind,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val showDie = kind == HeroPillKind.Roll || kind == HeroPillKind.Rolling
    val showArrow = kind == HeroPillKind.View || kind == HeroPillKind.Open
    Box(
        modifier = Modifier
            .pressScale(interaction, 0.94f)
            .height(34.dp)
            .clip(CircleShape)
            .background(HeroPillFill)
            .combinedClickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = kind,
            transitionSpec = { heroPillSwap() },
            label = "heroPill",
        ) { current ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .height(34.dp)
                    .padding(
                        start = if (showDie) 12.dp else 18.dp,
                        end = if (showArrow || showDie) 15.dp else 18.dp,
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
                    HeroPillKind.Roll, HeroPillKind.Rolling -> {
                        HeroDieIcon(spinning = current == HeroPillKind.Rolling)
                        Spacer(Modifier.width(7.dp))
                    }
                    HeroPillKind.View, HeroPillKind.Open -> Unit
                }
                Text(
                    text = when (current) {
                        HeroPillKind.Play -> stringResource(R.string.liquid_play)
                        HeroPillKind.Pause -> stringResource(R.string.pause)
                        HeroPillKind.View -> stringResource(R.string.home_hero_view)
                        HeroPillKind.Open -> stringResource(R.string.home_hero_open)
                        HeroPillKind.Roll -> stringResource(R.string.home_hero_roll)
                        HeroPillKind.Rolling -> stringResource(R.string.home_hero_rolling)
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

@Composable
private fun HeroDieIcon(spinning: Boolean) {
    val angle = if (spinning) {
        val transition = rememberInfiniteTransition(label = "dieSpin")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(650, easing = LinearEasing), RepeatMode.Restart),
            label = "dieAngle",
        ).value
    } else {
        0f
    }
    Canvas(
        Modifier
            .size(16.dp)
            .graphicsLayer { rotationZ = angle },
    ) {
        val r = 3.dp.toPx()
        drawRoundRect(
            color = HeroPillInk,
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r),
            style = Stroke(width = 1.6.dp.toPx()),
        )
        val dotR = 1.25.dp.toPx()
        drawCircle(HeroPillInk, dotR, Offset(size.width * 0.34f, size.height * 0.34f))
        drawCircle(HeroPillInk, dotR, Offset(size.width * 0.66f, size.height * 0.66f))
        drawCircle(HeroPillInk, dotR, Offset(size.width * 0.5f, size.height * 0.5f))
    }
}

private fun <S> AnimatedContentTransitionScope<S>.heroPillSwap(): ContentTransform =
    (scaleIn(initialScale = 0.7f, animationSpec = spring(dampingRatio = 0.6f, stiffness = 620f)) + fadeIn(tween(130)))
        .togetherWith(scaleOut(targetScale = 0.7f, animationSpec = tween(100)) + fadeOut(tween(90)))
        .using(SizeTransform(clip = false) { _, _ -> spring(dampingRatio = 0.75f, stiffness = 520f) })

private fun <S> AnimatedContentTransitionScope<S>.heroTitleSwap(): ContentTransform =
    (slideInVertically(spring(dampingRatio = 0.82f, stiffness = 420f)) { it / 3 } + fadeIn(tween(220)))
        .togetherWith(slideOutVertically(tween(150)) { -it / 3 } + fadeOut(tween(140)))
        .using(SizeTransform(clip = false))

private val HeroKickerStyle = TextStyle(fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 17.sp, letterSpacing = (-0.03).em)

// Random Plays slide: a stack of covers along the right edge and a pointer at focus.
// Roll spins the reel, eases to a stop on a pick, and starts its radio queue.
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HeroGacha(
    pool: List<HeroCard>,
    activeId: String?,
    isPlaying: Boolean,
    actions: LiquidActions,
    onBusy: (Boolean) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val spin = remember { Animatable(0f) }
    var rolling by remember { mutableStateOf(false) }
    var landed by remember { mutableStateOf<HeroCard?>(null) }
    val n = pool.size
    val playingIt = landed?.mediaId != null && landed?.mediaId == activeId

    fun roll() {
        if (rolling || n < 2) return
        rolling = true
        landed = null
        onBusy(true)
        scope.launch {
            val target = spin.value.roundToInt() + 18 + kotlin.random.Random.nextInt(n)
            spin.animateTo(target.toFloat(), tween(4200, easing = GachaRoll))
            val card = pool[Math.floorMod(target, n)]
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            landed = card
            rolling = false
            card.play()
            delay(4000)
            onBusy(false)
        }
    }
    val tap = { if (playingIt && isPlaying) actions.togglePlayPause() else roll() }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(GachaGlow),
    ) {
        val density = LocalDensity.current
        val unit = maxWidth / 402.dp
        val side = 221.dp * unit
        val unitPx = with(density) { (1.dp * unit).toPx() }
        val widthPx = with(density) { maxWidth.toPx() }
        val shape = remember(unit) { RoundedCornerShape(25.dp * unit) }.withCoverRounding()
        val base by remember { derivedStateOf { spin.value.roundToInt() } }
        if (n > 0) {
            for (k in -2..2) {
                val slot = base + k
                key(slot) {
                    val card = pool[Math.floorMod(slot, n)]
                    val interaction = remember { MutableInteractionSource() }
                    Box(
                        Modifier
                            .size(side)
                            .graphicsLayer {
                                val d = slot - spin.value
                                val away = abs(d)
                                val near = away.coerceAtMost(1f)
                                val scale = 1f - (1f - 187f / 221f) * near
                                scaleX = scale
                                scaleY = scale
                                transformOrigin = TransformOrigin(1f, 0.5f)
                                translationX = widthPx + 28f * unitPx - 221f * unitPx
                                val offset = (near * 221f + (away - 1f).coerceAtLeast(0f) * 207f) * unitPx
                                translationY = 230.5f * unitPx - 110.5f * unitPx + if (d < 0) -offset else offset
                                this.shape = shape
                                clip = true
                            }
                            .drawWithContent {
                                drawContent()
                                val near = abs(slot - spin.value).coerceAtMost(1f)
                                if (near > 0f) drawRect(Color.Black, alpha = HeroDim * near)
                            }
                            .combinedClickable(interactionSource = interaction, indication = null, onClick = tap),
                    ) {
                        Artwork(model = card.art?.resize(600, 600), shape = shape, scaleCorners = false, hairline = false, modifier = Modifier.fillMaxSize())
                    }
                }
            }
        }
        val pointer = remember { MutableInteractionSource() }
        Box(
            Modifier
                .offset(x = 86.dp * unit, y = 198.5.dp * unit)
                .size(68.dp * unit, 75.dp * unit)
                .pressScale(pointer, 0.9f)
                .combinedClickable(interactionSource = pointer, indication = null, role = Role.Button, onClick = tap)
                .drawWithCache {
                    val r = size.minDimension * 0.16f
                    val path = Path().apply {
                        moveTo(r, r)
                        lineTo(size.width - r, size.height / 2f)
                        lineTo(r, size.height - r)
                        close()
                    }
                    val stroke = Stroke(width = r * 2f, join = StrokeJoin.Round)
                    onDrawBehind {
                        drawPath(path, GachaPointerColor)
                        drawPath(path, GachaPointerColor, style = stroke)
                    }
                },
        )
        val card = landed
        HeroInfo(
            kicker = if (card != null) stringResource(if (playingIt && isPlaying) R.string.home_now_playing else R.string.home_gacha_got) else null,
            labelName = null,
            labelCover = null,
            roundCover = false,
            title = card?.title ?: stringResource(R.string.home_gacha_title),
            pill = when {
                rolling -> HeroPillKind.Rolling
                playingIt && isPlaying -> HeroPillKind.Pause
                else -> HeroPillKind.Roll
            },
            onPillClick = tap,
            modifier = Modifier.align(Alignment.BottomStart),
        )
    }
}

private val GachaGlow = Brush.verticalGradient(
    0f to Color(0xFF8E7F87),
    0.45f to Color(0xFF5B5059),
    0.8f to Color(0xFF231F23),
    1f to Color.Transparent,
)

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
    val height = LocalConfiguration.current.screenHeightDp.dp * HeroHeightFraction
    val background = Liquid.colors.background
    Box(
        Modifier
            .fillMaxWidth()
            .height(height)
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
                .padding(start = HomeInset, end = HomeInset, bottom = 58.dp),
        ) {
            SkeletonBlock(Modifier.size(width = 110.dp, height = 14.dp), shape = CircleShape)
            Spacer(Modifier.height(10.dp))
            SkeletonBlock(Modifier.fillMaxWidth(0.72f).height(26.dp), shape = RoundedCornerShape(8.dp))
            Spacer(Modifier.height(14.dp))
            SkeletonBlock(Modifier.size(width = 96.dp, height = 34.dp), shape = CircleShape)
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
