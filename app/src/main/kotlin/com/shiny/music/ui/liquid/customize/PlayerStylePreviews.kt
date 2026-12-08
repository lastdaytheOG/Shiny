package com.shiny.music.ui.liquid.customize

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.datastore.preferences.core.edit
import com.shiny.music.LocalPlayerConnection
import com.shiny.music.models.MediaMetadata
import com.shiny.music.ui.component.backdrop.backdrops.LayerBackdrop
import com.shiny.music.ui.component.backdrop.backdrops.layerBackdrop
import com.shiny.music.ui.component.backdrop.backdrops.rememberLayerBackdrop
import com.shiny.music.ui.liquid.Artwork
import com.shiny.music.ui.liquid.GlassKind
import com.shiny.music.ui.liquid.InterText
import com.shiny.music.ui.liquid.appearance.LocalShinyAppearance
import com.shiny.music.ui.liquid.appearance.PlayerLook
import com.shiny.music.ui.liquid.glassPressScale
import com.shiny.music.ui.liquid.liquidGlass
import com.shiny.music.ui.liquid.player.LiquidScrubber
import com.shiny.music.ui.liquid.player.LiquidTransport
import com.shiny.music.ui.liquid.player.LiquidVolumeSlider
import com.shiny.music.ui.liquid.player.NowPlayingBackground
import com.shiny.music.ui.liquid.player.NowPlayingUtilityRow
import com.shiny.music.ui.liquid.player.rememberNowPlayingBackdrop
import com.shiny.music.ui.liquid.player.styles.BedsidePlayer
import com.shiny.music.ui.liquid.player.styles.BedsideTilesPlayer
import com.shiny.music.ui.liquid.player.styles.DialPlayer
import com.shiny.music.ui.liquid.player.styles.LocalStyleBottomReserve
import com.shiny.music.ui.liquid.player.styles.PosterPlayer
import com.shiny.music.ui.liquid.player.styles.StyleActions
import com.shiny.music.ui.liquid.player.styles.StyleClock
import com.shiny.music.ui.liquid.player.styles.StyleRowHeight
import com.shiny.music.ui.liquid.player.styles.StyleSong
import com.shiny.music.ui.liquid.player.styles.TurntablePlayer
import com.shiny.music.ui.liquid.player.styles.rememberStyleTones
import com.shiny.music.ui.liquid.player.styles.rememberSyncedLines
import com.shiny.music.ui.liquid.player.styles.ring.RingPosterPlayer
import com.shiny.music.ui.liquid.rememberGlassPress
import com.shiny.music.ui.utils.resize
import com.shiny.music.utils.dataStore
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private val GlassSelectedRim = Brush.linearGradient(
    listOf(
        Color.White.copy(alpha = 0.62f),
        Color.White.copy(alpha = 0.16f),
        Color.White.copy(alpha = 0.38f),
    ),
)
private val GlassIdleRim = Brush.linearGradient(
    listOf(
        Color.White.copy(alpha = 0.16f),
        Color.White.copy(alpha = 0.05f),
    ),
)
private val VirtualPhoneWidth = 390.dp
private const val PreviewCardAspect = 0.58f
private const val FallbackDurationMs = 218_000L
private const val FallbackPositionMs = 82_000L

@Composable
internal fun rememberCustomisePreviewSong(): StyleSong {
    val connection = LocalPlayerConnection.current
    val liveMetadata = connection?.mediaMetadata?.collectAsState()?.value
    val fallbackMetadata = remember {
        MediaMetadata(
            id = "customise_preview_track",
            title = "Midnight Echoes",
            artists = listOf(MediaMetadata.Artist(id = null, name = "SHINY")),
            duration = (FallbackDurationMs / 1000L).toInt(),
            thumbnailUrl = null,
        )
    }
    val metadata = liveMetadata?.takeIf { it.title.isNotBlank() } ?: fallbackMetadata
    val tones = rememberStyleTones(metadata.thumbnailUrl)
    val clock = remember(metadata.id, liveMetadata?.duration) {
        val player = connection?.player
        val totalMs = player?.duration?.takeIf { it > 0L }
            ?: (metadata.duration.takeIf { it > 0 }?.times(1000L))
            ?: FallbackDurationMs
        val currentMs = if (liveMetadata != null && player != null) {
            player.currentPosition.coerceIn(0L, totalMs).takeIf { it > 0L } ?: (totalMs * 0.38f).toLong()
        } else {
            (totalMs * 0.38f).toLong()
        }
        StyleClock(mutableLongStateOf(currentMs), mutableLongStateOf(totalMs))
    }
    val actions = remember { StyleActions(previous = {}, playPause = {}, next = {}, seek = {}, close = {}, more = {}) }
    return remember(metadata, tones, clock, actions) {
        StyleSong(
            metadata = metadata,
            isPlaying = false,
            canPrevious = true,
            canNext = true,
            clock = clock,
            tones = tones,
            actions = actions,
        )
    }
}

/**
 * Renders [content] laid out at a true phone viewport width ([VirtualPhoneWidth]) and scales it
 * smoothly down to the container size via a hardware graphics layer, avoiding preview/production
 * layout or typography drift while remaining completely non-interactive.
 */
@Composable
internal fun ScaledPlayerViewport(
    modifier: Modifier = Modifier,
    virtualWidth: Dp = VirtualPhoneWidth,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val virtualWidthPx = with(density) { virtualWidth.toPx() }.coerceAtLeast(1f)
    CompositionLocalProvider(LocalPreviewOnly provides true) {
        Layout(
            modifier = modifier.clipToBounds(),
            content = content,
        ) { measurables, constraints ->
            val targetW = constraints.maxWidth.coerceAtLeast(1)
            val targetH = constraints.maxHeight.coerceAtLeast(1)
            val scale = targetW.toFloat() / virtualWidthPx
            val childW = virtualWidthPx.roundToInt().coerceAtLeast(1)
            val childH = (targetH / scale).roundToInt().coerceAtLeast(1)
            val placeables = measurables.map { it.measure(Constraints.fixed(childW, childH)) }
            layout(targetW, targetH) {
                placeables.forEach { placeable ->
                    placeable.placeWithLayer(0, 0) {
                        scaleX = scale
                        scaleY = scale
                        transformOrigin = TransformOrigin(0f, 0f)
                    }
                }
            }
        }
    }
}

/**
 * Renders a faithful miniature or detail preview of [style] reusing SHINY's actual player
 * composables, backdrop renderers, cover rounding, typography, and controls for the same [song].
 */
@Composable
internal fun FaithfulPlayerPreview(
    style: PlayerStyle,
    song: StyleSong,
    modifier: Modifier = Modifier,
) {
    when (style) {
        PlayerStyle.Shiny -> {
            val appearance = LocalShinyAppearance.current
            CompositionLocalProvider(LocalShinyAppearance provides appearance.copy(playerLook = PlayerLook.Shiny)) {
                ShinyActualStagePreview(song, modifier)
            }
        }
        else -> {
            val tones = song.tones
            val backdrop = remember(tones.light, tones.dark) {
                Brush.verticalGradient(listOf(tones.light, tones.dark))
            }
            Box(
                modifier
                    .fillMaxSize()
                    .drawWithCache { onDrawBehind { drawRect(backdrop) } },
            ) {
                val posterLike = style == PlayerStyle.Poster || style == PlayerStyle.PosterRing
                CompositionLocalProvider(LocalStyleBottomReserve provides if (posterLike) 0.dp else StyleRowHeight) {
                    when (style) {
                        PlayerStyle.Turntable -> TurntablePlayer(song, showing = { false })
                        PlayerStyle.Poster -> PosterPlayer(song)
                        PlayerStyle.PosterRing -> {
                            val lines = rememberSyncedLines(song.metadata)
                            val sung = remember(lines) { lines.filter { !it.isBackground } }
                            RingPosterPlayer(metadata = song.metadata, lines = sung, showing = { false })
                        }
                        PlayerStyle.Dial -> DialPlayer(song)
                        PlayerStyle.Bedside -> BedsidePlayer(song, expanded = false)
                        PlayerStyle.BedsideTiles -> BedsideTilesPlayer(song, expanded = false)
                        PlayerStyle.Shiny -> Unit
                    }
                }
                if (!posterLike) {
                    NowPlayingUtilityRow(
                        lyricsActive = false,
                        queueActive = false,
                        onLyrics = {},
                        onOutput = {},
                        onQueue = {},
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(start = 44.dp, end = 44.dp, bottom = 18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ShinyActualStagePreview(song: StyleSong, modifier: Modifier = Modifier) {
    val backdrop = rememberNowPlayingBackdrop(song.artwork)
    val density = LocalDensity.current
    BoxWithConstraints(modifier.fillMaxSize()) {
        val w = maxWidth
        val h = maxHeight
        NowPlayingBackground(backdrop = backdrop, playing = false, modifier = Modifier.fillMaxSize())
        Column(
            Modifier
                .fillMaxSize()
                .padding(top = 14.dp, bottom = 14.dp),
        ) {
            Spacer(Modifier.height(h * 0.015f))
            Box(
                Modifier
                    .align(Alignment.CenterHorizontally)
                    .size(width = 38.dp, height = 5.dp)
                    .background(Color.White.copy(alpha = 0.28f), CircleShape),
            )
            Spacer(Modifier.height(h * 0.055f))
            val coverSize = (w * 0.78f).coerceAtMost(h * 0.42f)
            val coverPx = with(density) { coverSize.roundToPx() }
            val coverShape = RoundedCornerShape(12.dp).withCoverRounding()
            Box(
                Modifier
                    .align(Alignment.CenterHorizontally)
                    .size(coverSize),
            ) {
                if (!song.artwork.isNullOrBlank()) {
                    Artwork(
                        model = song.artwork?.resize(coverPx, coverPx),
                        shape = coverShape,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    PreviewArtwork(Modifier.fillMaxSize(), coverShape)
                }
            }
            Spacer(Modifier.weight(0.55f))
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        song.title,
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        song.artist.ifBlank { "SHINY" },
                        color = Color.White.copy(alpha = 0.64f),
                        fontSize = 18.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                ShinyHeaderPill(Icons.Rounded.FavoriteBorder)
                Spacer(Modifier.size(10.dp))
                ShinyHeaderPill(Icons.Rounded.MoreHoriz)
            }
            Spacer(Modifier.weight(0.45f))
            Column(Modifier.padding(horizontal = 28.dp)) {
                LiquidScrubber(
                    positionProvider = { song.clock.positionMs },
                    durationProvider = { song.clock.durationMs },
                    onSeek = {},
                    enabled = false,
                )
                Spacer(Modifier.height(20.dp))
                LiquidTransport(
                    isPlaying = song.isPlaying,
                    canSkipPrevious = true,
                    canSkipNext = true,
                    onPrevious = {},
                    onPlayPause = {},
                    onNext = {},
                )
                Spacer(Modifier.height(18.dp))
                LiquidVolumeSlider()
                Spacer(Modifier.height(18.dp))
                NowPlayingUtilityRow(
                    lyricsActive = false,
                    queueActive = false,
                    onLyrics = {},
                    onOutput = {},
                    onQueue = {},
                )
            }
        }
    }
}

@Composable
private fun ShinyHeaderPill(icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Box(
        Modifier
            .size(40.dp)
            .background(Color.White.copy(alpha = 0.12f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
    }
}

/**
 * Preserved entry point for both [CustomizeStudioScreen] and [PlayerStylesScreen]: snaps cleanly
 * across [PlayerStyle] miniatures with partial side peeking, faithful shared song previews, and
 * SHINY glass morphism selection boundaries.
 */
@Composable
internal fun PlayerStyleTiles(
    selected: PlayerStyle,
    modifier: Modifier = Modifier,
    previewSong: StyleSong = rememberCustomisePreviewSong(),
    onFocusedChange: ((PlayerStyle) -> Unit)? = null,
) {
    val styles = PlayerStyle.entries
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val initialIndex = remember(styles) { styles.indexOf(selected).coerceAtLeast(0) }
    val pagerState = rememberPagerState(initialPage = initialIndex) { styles.size }
    val carouselBackdrop = rememberLayerBackdrop()
    val ambientWash = remember(previewSong.tones.light, previewSong.tones.dark) {
        Brush.verticalGradient(
            listOf(
                previewSong.tones.light.copy(alpha = 0.15f),
                previewSong.tones.dark.copy(alpha = 0.08f),
                Color.Transparent,
            ),
        )
    }

    LaunchedEffect(selected) {
        val targetIndex = styles.indexOf(selected)
        if (targetIndex >= 0 && pagerState.currentPage != targetIndex && !pagerState.isScrollInProgress) {
            pagerState.animateScrollToPage(targetIndex)
        }
    }

    LaunchedEffect(pagerState, onFocusedChange) {
        if (onFocusedChange == null) return@LaunchedEffect
        snapshotFlow { pagerState.currentPage }.collect { page ->
            styles.getOrNull(page)?.let(onFocusedChange)
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val cardWidth = (maxWidth * 0.42f).coerceIn(146.dp, 182.dp)
            val horizontalInset = ((maxWidth - cardWidth) / 2f).coerceAtLeast(24.dp)

            Box(
                Modifier
                    .matchParentSize()
                    .layerBackdrop(carouselBackdrop)
                    .drawWithCache { onDrawBehind { drawRect(ambientWash) } },
            )

            HorizontalPager(
                state = pagerState,
                pageSize = PageSize.Fixed(cardWidth),
                contentPadding = PaddingValues(horizontal = horizontalInset, vertical = 8.dp),
                pageSpacing = 14.dp,
                beyondViewportPageCount = 1,
                flingBehavior = PagerDefaults.flingBehavior(
                    state = pagerState,
                    snapPositionalThreshold = 0.25f,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) { page ->
                val style = styles[page]
                val isSelected = style == selected
                val isCentered = pagerState.currentPage == page
                PlayerCarouselCard(
                    style = style,
                    isSelected = isSelected,
                    isCentered = isCentered,
                    backdrop = carouselBackdrop,
                    pageOffsetProvider = { abs(pagerState.getOffsetDistanceInPages(page)).coerceIn(0f, 1.5f) },
                    song = previewSong,
                    onClick = {
                        if (style != selected) {
                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            scope.launch { context.dataStore.edit { it.choosePlayerStyle(style) } }
                        }
                        if (pagerState.currentPage != page) {
                            scope.launch { pagerState.animateScrollToPage(page) }
                        }
                    },
                )
            }
        }

        // Restrained frosted white page position dots aligned under the carousel.
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
        ) {
            styles.forEachIndexed { index, style ->
                val isActiveStyle = style == selected
                val isCurrentPage = pagerState.currentPage == index
                val dotColor by animateColorAsState(
                    targetValue = when {
                        isActiveStyle -> Color.White.copy(alpha = 0.94f)
                        isCurrentPage -> Color.White.copy(alpha = 0.54f)
                        else -> Color.White.copy(alpha = 0.16f)
                    },
                    animationSpec = tween(180),
                    label = "carouselDot",
                )
                Box(
                    Modifier
                        .size(width = if (isCurrentPage) 14.dp else 5.dp, height = 5.dp)
                        .clip(CircleShape)
                        .background(dotColor),
                )
            }
        }
    }
}

@Composable
private fun PlayerCarouselCard(
    style: PlayerStyle,
    isSelected: Boolean,
    isCentered: Boolean,
    backdrop: LayerBackdrop,
    pageOffsetProvider: () -> Float,
    song: StyleSong,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val press = rememberGlassPress(interaction)
    val labelColor by animateColorAsState(
        targetValue = when {
            isSelected -> Color.White
            isCentered -> Color.White.copy(alpha = 0.88f)
            else -> Color.White.copy(alpha = 0.56f)
        },
        animationSpec = tween(200),
        label = "playerCarouselLabel",
    )
    val cardShape = RoundedCornerShape(22.dp)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                val d = pageOffsetProvider().coerceAtMost(1f)
                val s = lerp(1f, 0.91f, d)
                scaleX = s
                scaleY = s
                alpha = lerp(1f, 0.64f, d)
            }
            .semantics { this.selected = isSelected }
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.RadioButton,
                onClick = onClick,
            ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(PreviewCardAspect)
                .glassPressScale(press, 0.03f)
                .clip(cardShape)
                .liquidGlass(
                    shape = cardShape,
                    kind = if (isSelected) GlassKind.Clear else GlassKind.Regular,
                    tint = if (isSelected) Color.White.copy(alpha = 0.10f) else Color.White.copy(alpha = 0.03f),
                    backdrop = backdrop,
                    shadow = isSelected,
                    pressProgress = { press.value },
                )
                .border(
                    width = if (isSelected) 1.5.dp else 1.dp,
                    brush = if (isSelected) GlassSelectedRim else GlassIdleRim,
                    shape = cardShape,
                )
                .padding(5.dp),
        ) {
            ScaledPlayerViewport(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(17.dp))
                    .background(Color(0xFF0A0A0C)),
            ) {
                FaithfulPlayerPreview(style = style, song = song)
            }

            if (isSelected) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .size(22.dp)
                        .clip(CircleShape)
                        .liquidGlass(
                            shape = CircleShape,
                            kind = GlassKind.Clear,
                            tint = Color.White.copy(alpha = 0.24f),
                            backdrop = backdrop,
                            shadow = false,
                        )
                        .border(1.dp, Color.White.copy(alpha = 0.56f), CircleShape),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Active",
                        tint = Color.White,
                        modifier = Modifier.size(13.dp),
                    )
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
            modifier = Modifier.padding(top = 8.dp),
        ) {
            Text(
                text = style.title,
                fontFamily = InterText,
                fontSize = 13.sp,
                fontWeight = if (isSelected || isCentered) FontWeight.SemiBold else FontWeight.Medium,
                color = labelColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
            if (isSelected) {
                Box(
                    Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.9f)),
                )
            }
        }
    }
}

@Composable
internal fun PlayerStylePreview(style: PlayerStyle) {
    val song = rememberCustomisePreviewSong()
    ScaledPlayerViewport(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF0A0A0C)),
    ) {
        FaithfulPlayerPreview(style = style, song = song)
    }
}
