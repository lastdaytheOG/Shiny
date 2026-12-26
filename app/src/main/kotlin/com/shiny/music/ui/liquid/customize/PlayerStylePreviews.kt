package com.shiny.music.ui.liquid.customize

import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import com.shiny.music.ui.liquid.appearance.ArtworkPresentation
import com.shiny.music.ui.liquid.appearance.FullScreenCoverAspect
import com.shiny.music.ui.liquid.appearance.posterMelt
import com.shiny.music.ui.liquid.player.PosterGeometry
import com.shiny.music.ui.liquid.player.rememberPosterStage
import com.shiny.music.ui.liquid.player.squareCoverBottom
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shiny.music.LocalPlayerConnection
import com.shiny.music.models.MediaMetadata
import com.shiny.music.ui.liquid.Artwork
import com.shiny.music.ui.liquid.ButtonTone
import com.shiny.music.ui.liquid.Liquid
import com.shiny.music.ui.liquid.LiquidButton
import com.shiny.music.ui.liquid.LiquidPrefs
import com.shiny.music.ui.liquid.LiquidTypography
import com.shiny.music.ui.liquid.appearance.LocalShinyAppearance
import com.shiny.music.ui.liquid.appearance.PlayerLook
import com.shiny.music.ui.liquid.appearance.rememberReducedMotion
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
import com.shiny.music.ui.utils.resize
import com.shiny.music.utils.rememberPreference
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private val VirtualPhoneWidth = 390.dp
private const val FallbackDurationMs = 218_000L

@Composable
internal fun rememberCustomisePreviewSong(): StyleSong {
    val connection = LocalPlayerConnection.current
    val liveMetadata = connection?.mediaMetadata?.collectAsState()?.value
    val fallbackMetadata = remember {
        MediaMetadata(
            id = "customise_preview_track",
            title = "Shiny Music",
            artists = listOf(MediaMetadata.Artist(id = null, name = "Now Playing")),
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
    animatePreview: Boolean = false,
) {
    when (style) {
        PlayerStyle.Shiny -> {
            val appearance = LocalShinyAppearance.current
            CompositionLocalProvider(LocalShinyAppearance provides appearance.copy(playerLook = PlayerLook.Shiny)) {
                ShinyActualStagePreview(song, modifier, animatePreview)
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
                        PlayerStyle.Turntable -> TurntablePlayer(song, showing = { animatePreview })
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
private fun ShinyActualStagePreview(song: StyleSong, modifier: Modifier, animatePreview: Boolean) {
    val volume by rememberPreference(LiquidPrefs.ShowVolume, true)
    val breathe by rememberPreference(LiquidPrefs.ArtworkBreathe, true)
    val showVolume = volume && !LocalShinyAppearance.current.softPlayer
    val instant = rememberReducedMotion() || !CustomizeLook.animations
    val coverScale = remember { Animatable(1f) }
    LaunchedEffect(animatePreview, breathe, instant) {
        if (animatePreview && breathe && !instant) {
            coverScale.animateTo(0.88f, tween(350))
            coverScale.animateTo(1f, tween(480))
        } else coverScale.snapTo(1f)
    }
    val backdrop = rememberNowPlayingBackdrop(song.artwork)
    val density = LocalDensity.current
    BoxWithConstraints(modifier.fillMaxSize()) {
        val w = maxWidth
        val h = maxHeight
        val appearance = LocalShinyAppearance.current
        val fullScreen = appearance.artwork == ArtworkPresentation.Poster && !song.artwork.isNullOrBlank()
        var titleTop by remember { mutableFloatStateOf(0f) }
        NowPlayingBackground(backdrop = backdrop, playing = false, modifier = Modifier.fillMaxSize())
        if (fullScreen) {
            val widthPx = constraints.maxWidth
            val heightPx = constraints.maxHeight
            val geometry = remember(widthPx, heightPx, titleTop) {
                if (titleTop <= 0f) return@remember null
                val cover = widthPx / FullScreenCoverAspect
                val melt = posterMelt(cover, titleTop, gap = with(density) { 10.dp.toPx() })
                PosterGeometry(widthPx, heightPx, squareCoverBottom(cover, widthPx), melt.start, melt.end, titleTop)
            }
            val stage = rememberPosterStage(
                artworkUrl = song.artwork,
                geometry = geometry,
                atmosphere = appearance.atmosphere,
                amoled = appearance.amoled,
                enabled = true,
                aspect = FullScreenCoverAspect,
            )
            val sidePx = (widthPx / FullScreenCoverAspect).roundToInt()
            Box(Modifier.fillMaxSize().drawBehind { with(stage) { drawPosterGround(1f) } })
            Artwork(
                model = song.artwork?.resize(sidePx, sidePx),
                shape = RoundedCornerShape(0.dp),
                hairline = false,
                scaleCorners = false,
                modifier = Modifier.fillMaxWidth().height(w / FullScreenCoverAspect),
            )
            Box(Modifier.fillMaxSize().drawBehind { with(stage) { drawPosterVeil(1f) } })
        }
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
                    .size(coverSize)
                    .graphicsLayer {
                        scaleX = coverScale.value
                        scaleY = scaleX
                    },
            ) {
                if (fullScreen) {
                    Unit
                } else if (!song.artwork.isNullOrBlank()) {
                    Artwork(
                        model = song.artwork?.resize(coverPx, coverPx),
                        shape = coverShape,
                        scaleCorners = false,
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
                    .onGloballyPositioned { titleTop = it.positionInParent().y }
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
                AnimatedVisibility(
                    visible = showVolume,
                    enter = fadeIn(tween(if (instant) 0 else 180)),
                    exit = fadeOut(tween(if (instant) 0 else 110)),
                ) {
                    LiquidVolumeSlider(Modifier.padding(top = 18.dp))
                }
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

@Composable
internal fun PlayerStyleTiles(
    selected: PlayerStyle,
    onSelect: (PlayerStyle) -> Unit,
    onEdit: (() -> Unit)?,
    options: @Composable (PlayerStyle) -> Unit,
    modifier: Modifier = Modifier,
) {
    val styles = PlayerStyle.entries
    val song = rememberCustomisePreviewSong()
    val pager = rememberPagerState(initialPage = selected.ordinal) { styles.size }
    val scope = rememberCoroutineScope()
    val colors = Liquid.colors
    val instant = rememberReducedMotion() || !CustomizeLook.animations
    val height = LocalConfiguration.current.screenHeightDp.dp
    val focused = styles[pager.currentPage]
    val active = focused == selected
    val haptic = LocalHapticFeedback.current

    fun choose(style: PlayerStyle) {
        if (selected != style) {
            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
            onSelect(style)
        }
        if (pager.currentPage != style.ordinal) scope.launch {
            if (instant) pager.scrollToPage(style.ordinal)
            else pager.animateScrollToPage(style.ordinal, animationSpec = tween(240))
        }
    }

    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val width = minOf(maxWidth * 0.60f, (height * 0.28f).coerceIn(164.dp, 266.dp))
            HorizontalPager(
                state = pager,
                pageSize = PageSize.Fixed(width),
                contentPadding = PaddingValues(horizontal = (maxWidth - width) / 2, vertical = 10.dp),
                pageSpacing = 14.dp,
                key = { styles[it].name },
                modifier = Modifier.fillMaxWidth(),
            ) { index ->
                val style = styles[index]
                val interaction = remember { MutableInteractionSource() }
                val pressed by interaction.collectIsPressedAsState()
                val scale by animateFloatAsState(
                    if (pressed && !instant) 0.975f else 1f, tween(if (pressed) 80 else 170), label = "playerPress",
                )
                val shape = RoundedCornerShape(width * 0.115f)
                Box(
                    Modifier.fillMaxWidth().aspectRatio(0.51f)
                        .graphicsLayer {
                            val distance = abs(pager.getOffsetDistanceInPages(index)).coerceAtMost(1f)
                            val zoom = if (instant) 1f else scale * (1f - 0.105f * distance)
                            scaleX = zoom
                            scaleY = zoom
                            alpha = if (instant) 1f else 1f - 0.46f * distance
                        }
                        .clip(shape).background(Color(0xFF151517))
                        .border(1.dp, Color.White.copy(alpha = 0.16f), shape),
                ) {
                    ScaledPlayerViewport(Modifier.fillMaxSize().clearAndSetSemantics { }) {
                        FaithfulPlayerPreview(style, song, animatePreview = pager.settledPage == index)
                    }
                    Box(
                        Modifier.matchParentSize().semantics { contentDescription = style.title }
                            .selectable(
                                selected = selected == style,
                                interactionSource = interaction,
                                indication = null,
                                role = Role.RadioButton,
                                onClick = { choose(style) },
                            ),
                    )
                }
            }
        }
        Canvas(Modifier.size(100.dp, 18.dp)) {
            val gap = 13.dp.toPx()
            val start = center.x - gap * (styles.size - 1) / 2f
            repeat(styles.size) { i ->
                drawCircle(colors.label.copy(alpha = 0.22f), 2.5.dp.toPx(), center.copy(x = start + i * gap))
            }
            val position = pager.currentPage + if (instant) 0f else pager.currentPageOffsetFraction
            val sign = if (layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl) -1 else 1
            drawCircle(colors.label, 3.5.dp.toPx(), center.copy(x = center.x + sign * (position - styles.lastIndex / 2f) * gap))
        }
        AnimatedContent(
            targetState = focused to active,
            transitionSpec = {
                (fadeIn(tween(if (instant) 0 else 160)) togetherWith fadeOut(tween(if (instant) 0 else 90))).using(null)
            },
            contentAlignment = Alignment.Center,
            label = "styleName",
        ) { (style, applied) ->
            Row(
                Modifier.padding(top = 10.dp, bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(style.title, style = LiquidTypography.title2, color = colors.label)
                if (applied) Icon(Icons.Rounded.Check, "Selected", tint = colors.accent, modifier = Modifier.size(22.dp))
            }
        }
        if (!active) {
            LiquidButton("Use ${focused.title}", { choose(focused) }, Modifier.padding(horizontal = 20.dp).fillMaxWidth(), tone = ButtonTone.Filled)
        } else if (onEdit != null) {
            LiquidButton("Edit player", onEdit, Modifier.padding(horizontal = 20.dp).fillMaxWidth(), contentColor = colors.label)
        }
        options(focused)
    }
}
