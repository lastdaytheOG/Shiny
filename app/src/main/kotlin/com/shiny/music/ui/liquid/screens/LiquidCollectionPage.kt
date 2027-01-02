package com.shiny.music.ui.liquid.screens

import com.shiny.music.ui.liquid.customize.PlaylistStyle
import com.shiny.music.ui.liquid.SongRow
import com.shiny.music.models.MediaMetadata
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.ui.semantics.Role
import com.shiny.music.ui.liquid.Liquid
import androidx.compose.ui.graphics.RectangleShape
import com.shiny.music.ui.liquid.listRowMotion
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.shiny.music.R
import com.shiny.music.ui.component.backdrop.backdrops.layerBackdrop
import com.shiny.music.ui.component.backdrop.backdrops.rememberLayerBackdrop
import com.shiny.music.ui.liquid.ArtworkTones
import com.shiny.music.ui.liquid.Artwork
import com.shiny.music.ui.liquid.customize.withCoverRounding
import com.shiny.music.ui.liquid.DetailTopBar
import com.shiny.music.ui.liquid.LiquidTypography
import com.shiny.music.ui.liquid.LocalLiquidBackdrop
import com.shiny.music.ui.liquid.PageMargin
import com.shiny.music.ui.liquid.glassPressScale
import com.shiny.music.ui.liquid.liquidBottomPadding
import com.shiny.music.ui.liquid.rememberArtworkTones
import com.shiny.music.ui.liquid.rememberGlassPress
import com.shiny.music.ui.liquid.smartShuffleGlyph
import com.shiny.music.ui.liquid.statusBarHeight
import com.shiny.music.ui.liquid.ActivityIndicator
import com.shiny.music.ui.liquid.NavPeek
import com.shiny.music.ui.utils.resize

/** Ink for white type on an artwork-coloured page. */
@Immutable
data class CollectionInk(
    val primary: Color = Color.White,
    val secondary: Color = Color.White.copy(alpha = 0.68f),
    val tertiary: Color = Color.White.copy(alpha = 0.42f),
    val separator: Color = Color.White.copy(alpha = 0.16f),
    val fill: Color = Color.White.copy(alpha = 0.14f),
    val action: Color = Color.White,
    val edge: Color = Color.Black,
)

val DefaultCollectionInk = CollectionInk()

internal fun com.shiny.music.ui.liquid.ArtworkPalette.collectionInk() =
    CollectionInk(title, metadata, title.copy(alpha = .58f), rule, fill, action, tones.edge)

@Composable
internal fun collectionInk(palette: com.shiny.music.ui.liquid.ArtworkPalette) =
    if (Liquid.colors.themed) palette.collectionInk() else DefaultCollectionInk.copy(edge = palette.tones.edge)

/**
 * An album or playlist, laid out as the Music app lays them out: the cover centred high
 * on a page that has taken the cover's colour, the title and who made it underneath, the
 * paired Play and Shuffle buttons (and, for playlists, the round Smart Shuffle button), an
 * editorial note, then the tracks — and a quiet footer of facts. Everything below the
 * header is supplied by the caller.
 */
@Composable
fun LiquidCollectionPage(
    title: String,
    subtitle: String?,
    meta: String?,
    artwork: Any?,
    toneSource: String?,
    onBack: () -> Unit,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    modifier: Modifier = Modifier,
    previewArtwork: String? = null,
    collage: List<String>? = null,
    placeholder: ImageVector? = null,
    placeholderTint: Color? = null,
    description: String? = null,
    onSubtitleClick: (() -> Unit)? = null,
    playEnabled: Boolean = true,
    listState: LazyListState = rememberLazyListState(),
    playlistNav: androidx.navigation.NavController? = null,
    headerExtra: (@Composable () -> Unit)? = null,
    onSmartShuffle: (() -> Unit)? = null,
    topActions: @Composable RowScope.(CollectionInk) -> Unit = {},
    content: LazyListScope.(CollectionInk) -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val raw = rememberArtworkTones(
        toneSource,
        ArtworkTones(
            deep = placeholderTint ?: Color(0xFF0E0F13),
            vivid = Color(0xFF282C36),
            accent = Color(0xFF3A3F4E),
            isMonochrome = placeholderTint == null,
        ),
    )
    val palette = com.shiny.music.ui.liquid.rememberArtworkPalette(raw)
    val tones = palette.tones
    val ink = collectionInk(palette)

    val pageColor = tones.deep
    DisposableEffect(Unit) {
        val window = (context as? android.app.Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        val previous = controller?.isAppearanceLightStatusBars
        controller?.isAppearanceLightStatusBars = false
        onDispose { if (previous != null) controller.isAppearanceLightStatusBars = previous }
    }

    val pageBackdrop = rememberLayerBackdrop {
        drawRect(pageColor)
        drawContent()
    }
    val topInset = statusBarHeight()
    val style by com.shiny.music.utils.rememberEnumPreference(
        com.shiny.music.ui.liquid.customize.CustomizePrefs.PlaylistStyle,
        com.shiny.music.ui.liquid.customize.PlaylistStyle.Classic,
    )
    val flowCover = style == com.shiny.music.ui.liquid.customize.PlaylistStyle.Flow && (artwork != null || !collage.isNullOrEmpty())
    val minimal = style == com.shiny.music.ui.liquid.customize.PlaylistStyle.Minimal
    val motion = rememberPlaylistMotion(playlistNav, listState, minimal)
    if (motion != null) {
        motion.barBottom = with(density) { (topInset + 46.dp).toPx() }
        motion.blendDistance = with(density) { 30.dp.toPx() }
    }
    val screenWidth = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp

    Box(
        modifier
            .fillMaxSize()
            .background(pageColor)
    ) {
        CompositionLocalProvider(LocalPlaylistMotion provides motion) {
            if (!flowCover) CollectionGlow(
                tones = tones,
                pageColor = pageColor,
                minimal = minimal,
                scrolled = { if (listState.firstVisibleItemIndex == 0) listState.firstVisibleItemScrollOffset.toFloat() else null },
            )

            CompositionLocalProvider(LocalLiquidBackdrop provides null) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .layerBackdrop(pageBackdrop),
                    contentPadding = PaddingValues(bottom = liquidBottomPadding()),
                ) {
                    item(key = "collection_header") {
                        if (flowCover) {
                            FlowHeader(
                                title = title,
                                subtitle = subtitle,
                                meta = meta,
                                artwork = artwork,
                                previewArtwork = previewArtwork,
                                collage = collage,
                                placeholder = placeholder,
                                description = description,
                                pageColor = pageColor,
                                onSubtitleClick = onSubtitleClick,
                                playEnabled = playEnabled,
                                onPlay = onPlay,
                                onShuffle = onShuffle,
                                onSmartShuffle = onSmartShuffle,
                                ink = ink,
                                extra = headerExtra,
                                scrollOffset = {
                                    if (listState.firstVisibleItemIndex == 0) listState.firstVisibleItemScrollOffset else 0
                                },
                            )
                            return@item
                        }
                        CollectionHeader(
                            title = title,
                            subtitle = subtitle,
                            meta = meta,
                            artwork = artwork,
                            previewArtwork = previewArtwork,
                            collage = collage,
                            placeholder = placeholder,
                            description = description,
                            onSubtitleClick = onSubtitleClick,
                            playEnabled = playEnabled,
                            onPlay = onPlay,
                            onShuffle = onShuffle,
                            onSmartShuffle = onSmartShuffle,
                            topInset = topInset,
                            ink = ink,
                            extra = headerExtra,
                            showCover = !minimal,
                        )
                    }
                    content(ink)
                }
            }
        }
        val headerPx = with(density) {
            when {
                flowCover -> screenWidth.toPx() + 40.dp.toPx()
                minimal -> 150.dp.toPx()
                else -> 380.dp.toPx()
            }
        }
        DetailTopBar(
            backdrop = pageBackdrop,
            edgeBackdrop = pageBackdrop,
            edgeBackground = pageColor,
            title = title,
            onBack = onBack,
            contentColor = ink.primary,
            titleAlpha = {
                if (motion?.enabled == true) motion.collapse
                else if (listState.firstVisibleItemIndex > 0) 1f
                else ((listState.firstVisibleItemScrollOffset - headerPx * 0.7f) / (headerPx * 0.15f)).coerceIn(0f, 1f)
            },
            actions = { topActions(ink) },
        )
    }
}

/**
 * The page a tapped tile opens, before its tracks arrive: the title, maker and cover the
 * tile already showed, on the cover's colour, with the tracks still loading below.
 */
@Composable
fun LiquidCollectionPlaceholder(peek: NavPeek.Peek, onBack: () -> Unit) {
    LiquidCollectionPage(
        title = peek.title,
        subtitle = peek.subtitle,
        meta = null,
        artwork = peek.artwork?.resize(1080, 1080),
        toneSource = peek.artwork?.resize(544, 544),
        playEnabled = false,
        onBack = onBack,
        onPlay = {},
        onShuffle = {},
    ) { ink ->
        item(key = "loading") {
            Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                ActivityIndicator(color = ink.secondary)
            }
        }
    }
}


@Composable
private fun CollectionGlow(tones: ArtworkTones, pageColor: Color, minimal: Boolean, scrolled: () -> Float?) {
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(if (minimal) 440.dp else 580.dp)
            .playlistReveal()
            .graphicsLayer {
                val offset = scrolled() ?: size.height
                translationY = -offset * 0.5f
                alpha = (1f - offset / size.height).coerceIn(0f, 1f)
            },
    ) {
        val w = size.width
        val h = size.height
        val maxDim = maxOf(w, h)
        val monoScale = if (tones.isMonochrome) 0.55f else 1f
        val pAlpha = (if (minimal) 0.58f else 0.44f) * monoScale
        val aAlpha = (if (minimal) 0.42f else 0.32f) * monoScale

        val c1 = Offset(w * 0.25f, h * 0.22f)
        val r1 = maxDim * 0.85f
        drawCircle(
            brush = Brush.radialGradient(
                0f to tones.vivid.copy(alpha = pAlpha),
                0.55f to tones.vivid.copy(alpha = pAlpha * 0.38f),
                1f to Color.Transparent,
                center = c1,
                radius = r1,
            ),
            radius = r1,
            center = c1,
        )

        val c2 = Offset(w * 0.84f, h * 0.34f)
        val r2 = maxDim * 0.72f
        drawCircle(
            brush = Brush.radialGradient(
                0f to tones.accent.copy(alpha = aAlpha),
                0.55f to tones.accent.copy(alpha = aAlpha * 0.34f),
                1f to Color.Transparent,
                center = c2,
                radius = r2,
            ),
            radius = r2,
            center = c2,
        )

        drawRect(
            Brush.verticalGradient(
                0.55f to Color.Transparent,
                1f to pageColor,
            )
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CollectionHeader(
    title: String,
    subtitle: String?,
    meta: String?,
    artwork: Any?,
    previewArtwork: String?,
    collage: List<String>?,
    placeholder: ImageVector?,
    description: String?,
    onSubtitleClick: (() -> Unit)?,
    playEnabled: Boolean,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    onSmartShuffle: (() -> Unit)?,
    topInset: Dp,
    ink: CollectionInk,
    extra: (@Composable () -> Unit)?,
    showCover: Boolean = true,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val align = if (showCover) TextAlign.Center else TextAlign.Start
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val coverSize = (maxWidth * 0.64f).coerceAtMost(300.dp)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = topInset + 66.dp),
        ) {
            val motionCollage = LocalPlaylistMotion.current != null && artwork == null && (collage?.size ?: 0) >= 4
            val coverShape = RoundedCornerShape(20.dp).withCoverRounding()
            if (showCover) Box(
                Modifier
                    .align(Alignment.CenterHorizontally)
                    .size(coverSize)
                    .playlistCover()
                    .albumFlightTarget(coverShape, exact = !motionCollage)
                    .shadow(28.dp, coverShape, ambientColor = Color.Black, spotColor = Color.Black)
                    .clip(coverShape),
            ) {
                if (!collage.isNullOrEmpty() && collage.size >= 4 && artwork == null) {
                    CollageCover(collage.take(4), Modifier.fillMaxSize())
                } else {
                    Artwork(
                        model = artwork ?: previewArtwork ?: collage?.firstOrNull(),
                        fallbackModel = previewArtwork,
                        shape = coverShape,
                        scaleCorners = false,
                        placeholder = placeholder ?: androidx.compose.material.icons.Icons.Rounded.PlayArrow,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            Spacer(Modifier.height(if (showCover) 22.dp else 34.dp))
            Text(
                text = title,
                color = ink.primary,
                fontSize = if (showCover) 24.sp else 36.sp,
                lineHeight = if (showCover) 29.sp else 41.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = if (showCover) (-0.5).sp else (-0.9).sp,
                textAlign = align,
                maxLines = if (showCover) 2 else 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(horizontal = HeaderInset).playlistReveal(.12f, 9, title = true),
            )
            if (!subtitle.isNullOrBlank()) {
                val interaction = remember { MutableInteractionSource() }
                Text(
                    text = subtitle,
                    color = ink.primary.copy(alpha = 0.86f),
                    fontSize = 15.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.3).sp,
                    textAlign = align,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.playlistReveal(.18f, 8)
                        .fillMaxWidth()
                        .padding(horizontal = HeaderInset, vertical = 3.dp)
                        .then(
                            if (onSubtitleClick != null) {
                                Modifier.combinedClickable(interactionSource = interaction, indication = null, onClick = onSubtitleClick)
                            } else {
                                Modifier
                            }
                        ),
                )
            }
            if (!meta.isNullOrBlank()) {
                Text(
                    text = meta,
                    color = ink.secondary,
                    fontSize = 13.sp,
                    lineHeight = 17.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = align,
                    maxLines = 1,
                    modifier = Modifier.playlistReveal(.18f, 8).fillMaxWidth().padding(horizontal = HeaderInset, vertical = 3.dp),
                )
            }
            Spacer(Modifier.height(16.dp))
            CollectionActions(ink, onPlay, onShuffle, onSmartShuffle, playEnabled)
            extra?.invoke()
            if (!description.isNullOrBlank()) {
                val interaction = remember { MutableInteractionSource() }
                Text(
                    text = description,
                    style = LiquidTypography.subheadline,
                    color = ink.secondary,
                    maxLines = if (expanded) Int.MAX_VALUE else 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = PageMargin)
                        .padding(top = 18.dp)
                        .combinedClickable(interactionSource = interaction, indication = null) { expanded = !expanded },
                )
            }
            Spacer(Modifier.height(18.dp))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FlowHeader(
    title: String,
    subtitle: String?,
    meta: String?,
    artwork: Any?,
    previewArtwork: String?,
    collage: List<String>?,
    placeholder: ImageVector?,
    description: String?,
    pageColor: Color,
    onSubtitleClick: (() -> Unit)?,
    playEnabled: Boolean,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    onSmartShuffle: (() -> Unit)?,
    ink: CollectionInk,
    extra: (@Composable () -> Unit)?,
    scrollOffset: () -> Int,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val widthPx = with(LocalDensity.current) { androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp.roundToPx() }
    val motion = LocalPlaylistMotion.current
    val sharp = remember(artwork, widthPx) { (artwork as? String)?.resize(widthPx, widthPx) ?: artwork }
    Column(Modifier.fillMaxWidth()) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val y = if (motion?.enabled == false) 0f else scrollOffset().toFloat()
                        if (motion?.enabled == true) {
                            val t = playlistProgress(y, 0f, size.height.coerceAtLeast(1f))
                            scaleX = 1.035f - t * .035f
                            scaleY = scaleX
                        }
                        translationY = y * 0.45f
                        alpha = (1f - y / size.height).coerceIn(0f, 1f)
                    },
            ) {
                if (!collage.isNullOrEmpty() && collage.size >= 4 && artwork == null) {
                    CollageCover(collage.take(4), Modifier.fillMaxSize().albumFlightTarget(RectangleShape, exact = false))
                } else {
                    Artwork(
                        model = sharp ?: previewArtwork ?: collage?.firstOrNull(),
                        fallbackModel = previewArtwork,
                        shape = RoundedCornerShape(0.dp),
                        hairline = false,
                        scaleCorners = false,
                        placeholder = placeholder ?: Icons.Rounded.PlayArrow,
                        modifier = Modifier.fillMaxSize().albumFlightTarget(RectangleShape, exact = false),
                    )
                }
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Black.copy(alpha = 0.5f),
                                0.22f to Color.Transparent,
                                0.5f to Color.Transparent,
                                0.72f to ink.edge.copy(alpha = .68f),
                                0.86f to pageColor.copy(alpha = 0.90f),
                                1f to pageColor,
                            )
                        )
                )
            }
            Column(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(horizontal = HeaderInset),
            ) {
                Text(
                    text = title,
                    color = ink.primary,
                    modifier = Modifier.playlistReveal(.12f, 9, title = true),
                    fontSize = 34.sp,
                    lineHeight = 38.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.8).sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    val interaction = remember { MutableInteractionSource() }
                    Text(
                        text = subtitle,
                        color = ink.primary.copy(alpha = 0.86f),
                        fontSize = 15.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.3).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.playlistReveal(.18f, 8)
                            .padding(vertical = 3.dp)
                            .then(
                                if (onSubtitleClick != null) {
                                    Modifier.combinedClickable(interactionSource = interaction, indication = null, onClick = onSubtitleClick)
                                } else {
                                    Modifier
                                }
                            ),
                    )
                }
                if (!meta.isNullOrBlank()) {
                    Text(
                        text = meta,
                        color = ink.secondary,
                        fontSize = 13.sp,
                        lineHeight = 17.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        modifier = Modifier.playlistReveal(.18f, 8).padding(vertical = 2.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        CollectionActions(ink, onPlay, onShuffle, onSmartShuffle, playEnabled)
        extra?.invoke()
        if (!description.isNullOrBlank()) {
            val interaction = remember { MutableInteractionSource() }
            Text(
                text = description,
                style = LiquidTypography.subheadline,
                color = ink.secondary,
                maxLines = if (expanded) Int.MAX_VALUE else 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = PageMargin)
                    .padding(top = 18.dp)
                    .combinedClickable(interactionSource = interaction, indication = null) { expanded = !expanded },
            )
        }
        Spacer(Modifier.height(18.dp))
    }
}

@Composable
private fun CollectionActions(ink: CollectionInk, onPlay: () -> Unit, onShuffle: () -> Unit, onSmartShuffle: (() -> Unit)?, enabled: Boolean) {
    val scope = rememberCoroutineScope()
    val spin = remember { Animatable(0f) }
    val touch = androidx.compose.ui.platform.LocalHapticFeedback.current
    val motion = LocalPlaylistMotion.current
    fun tick() {
        if (motion?.enabled == true) touch.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.SegmentTick)
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = HeaderInset).playlistReveal(.26f, 12),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CollectionButton(ink, stringResource(R.string.liquid_play), Icons.Rounded.PlayArrow, { onPlay(); tick() }, enabled, filled = true, Modifier.weight(1f))
        CollectionButton(
            ink = ink,
            text = stringResource(R.string.liquid_shuffle),
            icon = Icons.Rounded.Shuffle,
            onClick = {
                if (motion?.enabled != false) scope.launch {
                    spin.snapTo(0f)
                    spin.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = 260f))
                }
                onShuffle()
                tick()
            },
            enabled = enabled,
            filled = false,
            modifier = Modifier.weight(1f),
            turn = { spin.value * 360f },
        )
        if (onSmartShuffle != null) SmartShuffleButton(ink, onClick = { onSmartShuffle(); tick() }, enabled = enabled)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CollectionButton(
    ink: CollectionInk,
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    enabled: Boolean,
    filled: Boolean,
    modifier: Modifier = Modifier,
    turn: () -> Float = { 0f },
) {
    val interaction = remember { MutableInteractionSource() }
    val press = rememberGlassPress(interaction)
    val fg = if (filled) Color.Black else ink.primary
    Row(
        modifier = modifier
            .height(ActionHeight)
            .glassPressScale(press, -0.04f)
            .clip(CircleShape)
            .background(if (filled) ink.action else ink.fill)
            .combinedClickable(interactionSource = interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = fg, modifier = Modifier.size(if (filled) 24.dp else 20.dp).graphicsLayer { rotationZ = turn() })
        Spacer(Modifier.width(6.dp))
        Text(text, color = fg, style = LiquidTypography.headline, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private val ActionHeight = 48.dp

private val HeaderInset = PageMargin

/**
 * Smart Shuffle as a round button at the end of the Play and Shuffle pair: the mark alone,
 * in the Shuffle button's material. A long press says what it does, since there is no label.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SmartShuffleButton(ink: CollectionInk, onClick: () -> Unit, enabled: Boolean) {
    val context = LocalContext.current
    val interaction = remember { MutableInteractionSource() }
    val press = rememberGlassPress(interaction)
    // Keep vector paths stable throughout the artwork fade.
    val glyph = remember { smartShuffleGlyph(Color.White) }
    val label = stringResource(R.string.liquid_smart_shuffle)
    val explanation = stringResource(R.string.liquid_smart_shuffle_subtitle)
    Box(
        modifier = Modifier
            .size(ActionHeight)
            .glassPressScale(press, -0.08f)
            .clip(CircleShape)
            .background(ink.fill)
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClickLabel = label,
                onClick = onClick,
                onLongClick = { Toast.makeText(context, "$label · $explanation", Toast.LENGTH_SHORT).show() },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = rememberVectorPainter(glyph),
            contentDescription = label,
            modifier = Modifier
                .size(23.dp)
                .graphicsLayer { alpha = if (enabled) 1f else 0.4f },
        )
    }
}

@Composable
internal fun CollectionPagePreview(
    style: PlaylistStyle,
    title: String,
    subtitle: String,
    meta: String,
    artwork: String?,
    songs: List<MediaMetadata>,
) {
    val raw = rememberArtworkTones(
        artwork?.resize(544, 544),
        ArtworkTones(deep = Color(0xFF0E0F13), vivid = Color(0xFF282C36), accent = Color(0xFF3A3F4E), isMonochrome = true),
    )
    val palette = com.shiny.music.ui.liquid.rememberArtworkPalette(raw)
    val tones = palette.tones
    val ink = collectionInk(palette)
    val minimal = style == PlaylistStyle.Minimal
    Box(Modifier.fillMaxSize().background(tones.deep)) {
        if (style != PlaylistStyle.Flow) CollectionGlow(tones, tones.deep, minimal) { 0f }
        Column(Modifier.fillMaxSize().wrapContentHeight(Alignment.Top, unbounded = true)) {
            if (style == PlaylistStyle.Flow) {
                FlowHeader(
                    title = title, subtitle = subtitle, meta = meta, artwork = artwork, previewArtwork = null, collage = null, placeholder = null,
                    description = null, pageColor = tones.deep, onSubtitleClick = null, playEnabled = true,
                    onPlay = {}, onShuffle = {}, onSmartShuffle = {}, ink = ink, extra = null, scrollOffset = { 0 },
                )
            } else {
                CollectionHeader(
                    title = title, subtitle = subtitle, meta = meta, artwork = artwork, previewArtwork = null, collage = null, placeholder = null,
                    description = null, onSubtitleClick = null, playEnabled = true, onPlay = {}, onShuffle = {},
                    onSmartShuffle = {}, topInset = 24.dp, ink = ink, extra = null, showCover = !minimal,
                )
            }
            songs.forEach { song ->
                SongRow(
                    title = song.title,
                    subtitle = song.artists.joinToString { it.name },
                    artwork = song.thumbnailUrl,
                    onClick = {},
                    onMore = {},
                    explicit = song.explicit,
                    titleColor = ink.primary,
                    subtitleColor = ink.secondary,
                    separatorColor = ink.separator,
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 24.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            listOf(Icons.Rounded.ChevronLeft, Icons.Rounded.MoreHoriz).forEach { icon ->
                Box(Modifier.size(44.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.28f)), contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = Color.White, modifier = Modifier.size(26.dp))
                }
            }
        }
    }
}

/** Four covers in a square, for playlists that have no artwork of their own. */
@Composable
fun CollageCover(urls: List<String>, modifier: Modifier = Modifier) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        userScrollEnabled = false,
        modifier = modifier,
    ) {
        items(urls.take(4)) { url ->
            Artwork(
                model = url,
                shape = RoundedCornerShape(0.dp),
                hairline = false,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f),
            )
        }
    }
}

/** The small print under a track list: date, length, and the like. */
fun LazyListScope.collectionFooter(lines: List<String>, ink: CollectionInk, moves: Boolean = false) {
    if (lines.isEmpty()) return
    item(key = "collection_footer") {
        Column(
            (if (moves) listRowMotion() else Modifier)
                .fillMaxWidth()
                .padding(horizontal = PageMargin, vertical = 18.dp),
        ) {
            lines.forEach { line ->
                Text(line, style = LiquidTypography.footnote, color = ink.secondary)
            }
        }
    }
}

/** The neutral stand-in for a collection page while its data loads. */
@Composable
fun LiquidLoadingPage(onBack: () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(if (Liquid.colors.themed) Liquid.colors.background else Color(0xFF232327))
    ) {
        com.shiny.music.ui.liquid.ActivityIndicator(
            color = if (Liquid.colors.themed) Liquid.colors.secondaryLabel else Color.White.copy(alpha = 0.7f),
            modifier = Modifier.align(Alignment.Center),
        )
        com.shiny.music.ui.liquid.GlassIconButton(
            icon = androidx.compose.material.icons.Icons.Rounded.ChevronLeft,
            onClick = onBack,
            iconSize = 28.dp,
            tint = if (Liquid.colors.themed) Liquid.colors.label else Color.White,
            kind = com.shiny.music.ui.liquid.GlassKind.Clear,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(top = statusBarHeight() + 4.dp, start = 14.dp),
        )
    }
}
