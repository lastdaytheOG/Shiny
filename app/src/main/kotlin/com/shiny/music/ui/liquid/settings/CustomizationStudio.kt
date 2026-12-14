package com.shiny.music.ui.liquid.settings

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.snapshotFlow
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.navigation.NavController
import com.shiny.music.LocalPlayerConnection
import com.shiny.music.R
import com.shiny.music.constants.LiquidGlassGlobalEnabledKey
import com.shiny.music.constants.SwipeToSongKey
import com.shiny.music.ui.component.backdrop.backdrops.layerBackdrop
import com.shiny.music.ui.component.backdrop.backdrops.rememberLayerBackdrop
import com.shiny.music.ui.liquid.Artwork
import com.shiny.music.ui.liquid.GlassKind
import com.shiny.music.ui.liquid.Hairline
import com.shiny.music.ui.liquid.InterDisplay
import com.shiny.music.ui.liquid.InterText
import com.shiny.music.ui.liquid.Liquid
import com.shiny.music.ui.liquid.LiquidBackButton
import com.shiny.music.ui.liquid.LocalPageCovered
import com.shiny.music.ui.liquid.liquidGlass
import com.shiny.music.ui.liquid.customize.AnimationSpeeds
import com.shiny.music.ui.liquid.customize.BlurQuality
import com.shiny.music.ui.liquid.customize.CustomizePrefs
import com.shiny.music.ui.liquid.customize.DefaultSwipeLeft
import com.shiny.music.ui.liquid.customize.DefaultSwipeRight
import com.shiny.music.ui.liquid.customize.HomeLayoutPrefs
import com.shiny.music.ui.liquid.customize.HomePart
import com.shiny.music.ui.liquid.customize.HomeStyle
import com.shiny.music.ui.liquid.customize.LocalPreviewArtist
import com.shiny.music.ui.liquid.customize.LocalPreviewArtwork
import com.shiny.music.ui.liquid.customize.LocalPreviewTitle
import com.shiny.music.ui.liquid.customize.LyricsStyle
import com.shiny.music.ui.liquid.customize.PlayerStyle
import com.shiny.music.ui.liquid.customize.PlaylistStyle
import com.shiny.music.ui.liquid.customize.SongListStyle
import androidx.compose.ui.platform.LocalContext
import com.shiny.music.ui.liquid.customize.PlayerStyleTiles
import com.shiny.music.ui.liquid.customize.PreviewArtwork
import com.shiny.music.ui.liquid.customize.HomeShowcaseHeroPreview
import com.shiny.music.ui.liquid.customize.SongSwipeAction
import com.shiny.music.ui.liquid.customize.animationSpeedLabel
import com.shiny.music.ui.liquid.customize.choosePlayerStyle
import com.shiny.music.ui.liquid.customize.rememberCustomisePreviewSong
import com.shiny.music.ui.liquid.customize.rememberPlayerStyle
import com.shiny.music.ui.liquid.appearance.LocalShinyAppearance
import com.shiny.music.ui.liquid.appearance.PageTransitions
import com.shiny.music.ui.liquid.appearance.rememberReducedMotion
import com.shiny.music.ui.liquid.glassPressScale
import com.shiny.music.ui.liquid.liquidBottomPadding
import com.shiny.music.ui.liquid.player.styles.ring.BlurEffectCache
import com.shiny.music.ui.liquid.rememberGlassPress
import com.shiny.music.ui.liquid.statusBarHeight
import com.shiny.music.ui.theme.AppMotion
import com.shiny.music.ui.theme.pressScale
import com.shiny.music.utils.rememberEnumPreference
import com.shiny.music.utils.dataStore
import com.shiny.music.utils.rememberPreference
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private val PageMargin = 20.dp
private val PageMaxWidth = 680.dp
private val CardPadding = 20.dp
private const val MaxCoverRadius = 45f
private val CardShape = RoundedCornerShape(22.dp)
private val SliderCardShape = RoundedCornerShape(20.dp)
private val StyleCardHeight = 204.dp
private val CardTextInset = 20.dp
private val HighlightColor = Color.White.copy(alpha = 0.9f)
private val PreviewWidth = 130.dp
private val BlurPreviewWidth = 104.dp
private val FrameShape = RoundedCornerShape(topStart = 15.dp, topEnd = 15.dp)
private val FloatingFrameShape = RoundedCornerShape(15.dp)
private val FrameFill = Color(0xFF232326)
private val ArtFill = Brush.verticalGradient(listOf(Color(0xFF56565B), Color(0xFF343438)))
private val SoftArtFill = Brush.verticalGradient(listOf(Color(0xFF48484D), FrameFill))
private val ArtLight = Color(0xFF7C7C7E)
private val Ink = Color.White.copy(alpha = 0.92f)
private val Bone = Color.White.copy(alpha = 0.2f)
private val BoneDim = Color.White.copy(alpha = 0.1f)
private val Pill = RoundedCornerShape(50)
private val PillShape = RoundedCornerShape(14.dp)
private val CardFill = Color(0xFF19191C)
private val RowFill = Color(0xFF26262A)
private val Secondary = Color(0xFF9A9AA0)
private val PreviewArt = Brush.linearGradient(listOf(Color(0xFFF28BA8), Color(0xFF8C9EF2), Color(0xFFF2A46B)))
private val PreviewTile = Brush.linearGradient(listOf(Color(0xFF6BD9C4), Color(0xFFB98CF2)))
private val NavPreviewScreen = Brush.verticalGradient(0f to FrameFill, 0.13f to Color(0xFF545456))
private val NavPreviewLip = Color(0xFF414143)
private val NavPreviewIcon = Color(0xFFD9D9D9)

private val PageTitleStyle = TextStyle(fontFamily = InterDisplay, fontWeight = FontWeight.Bold, fontSize = 34.sp, lineHeight = 38.sp, letterSpacing = (-0.04).em)
private val CardLabelStyle = TextStyle(fontFamily = InterText, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 14.sp, letterSpacing = (-0.03).em)
private val CardValueStyle = TextStyle(fontFamily = InterDisplay, fontWeight = FontWeight.Bold, fontSize = 32.sp, lineHeight = 34.sp, letterSpacing = (-0.045).em, color = Color.White)
private val SmallLabelStyle = TextStyle(fontFamily = InterText, fontWeight = FontWeight.Medium, fontSize = 9.sp, letterSpacing = (-0.01).em)
private val CaptionStyle = TextStyle(fontFamily = InterText, fontWeight = FontWeight.Medium, fontSize = 10.sp, letterSpacing = (-0.01).em)
private val SliderTitleStyle = TextStyle(fontFamily = InterText, fontWeight = FontWeight.Bold, fontSize = 13.sp, letterSpacing = (-0.03).em)
private val PillTextStyle = TextStyle(fontFamily = InterText, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, letterSpacing = (-0.02).em)
private val SectionTitleStyle = TextStyle(fontFamily = InterDisplay, fontWeight = FontWeight.Bold, fontSize = 24.sp, letterSpacing = (-0.05).em)
private val SwipeTitleStyle = TextStyle(fontFamily = InterText, fontWeight = FontWeight.Bold, fontSize = 20.sp, letterSpacing = (-0.02).em)
private val SwipeSubtitleStyle = TextStyle(fontFamily = InterText, fontWeight = FontWeight.Medium, fontSize = 13.sp)

private enum class CustomiseSection(val title: String, val words: String) {
    Rounding("Cover rounding", "cover rounding corner radius square rounded art"),
    Playlist("Playlist styles", "playlist styles flow classic minimal header"),
    Player("Player styles", "player styles shiny turntable poster timeline lyrics video bedside clock editor customize"),
    Home("Home styles", "home styles poster hop in showcase quick play shortcuts custom home screen sections shelves show hide liked songs downloads on this device recently added recently played most played frequently listened recommendations because you like more like because you listen to new from your artists try something new community jump back in history listening history artists playlists forget youtube hits"),
    SongList("Song lists", "song lists songs recently added liked history downloaded stack carousel posters cards records spiral ribbon pills 3d pinch fan list rows"),
    Blur("Blur", "blur glass frosted progressive flat quality low high strength px"),
    ElementBlur("Element blur", "element blur lyrics lines cover zoom titles menus page swipes"),
    Animation("Animation", "animation speed motion transitions off faster slower"),
    Lyrics("Lyrics animation", "lyrics animation style shiny rise calm plain glow wave"),
    TopBar("Top Bar on player", "top bar status bar player clock battery icons hide"),
    BottomBar("Bottom Bar on player", "bottom bar navigation bar nav buttons gesture handle back home recents player hide"),
    Gesture("Gesture", "gesture swipe left right slide songs player close down");

    fun matches(query: String): Boolean {
        val words = query.trim().lowercase().split(' ').filter { it.isNotBlank() }
        if (words.isEmpty()) return true
        val haystack = (this.words + " " + title).lowercase()
        return words.all { it in haystack }
    }
}

@Composable
fun CustomizeStudioScreen(navController: NavController) {
    var query by rememberSaveable { mutableStateOf("") }
    val connection = LocalPlayerConnection.current
    val metadata = connection?.mediaMetadata?.collectAsState()?.value
    val shown = remember(query) { CustomiseSection.entries.filter { it.matches(query) } }
    var selectedSection by rememberSaveable { mutableStateOf(CustomiseSection.Rounding) }
    val activeSection = shown.firstOrNull { it == selectedSection } ?: shown.firstOrNull()
    val reduceMotion = rememberReducedMotion() || !com.shiny.music.ui.liquid.customize.CustomizeLook.animations
    val pageScrollState = rememberScrollState()
    var tabsTopPx by remember { mutableIntStateOf(0) }
    var focusPlayerTrigger by remember { mutableIntStateOf(0) }
    val topBarHeight = statusBarHeight()
    val safeTabsTopPx = with(LocalDensity.current) { (topBarHeight + 14.dp).roundToPx() }
    LaunchedEffect(focusPlayerTrigger) {
        if (focusPlayerTrigger > 0) {
            delay(50)
            val target = (tabsTopPx - safeTabsTopPx).coerceIn(0, pageScrollState.maxValue)
            pageScrollState.animateScrollTo(
                value = target,
                animationSpec = if (reduceMotion) snap() else tween(320, easing = FastOutSlowInEasing),
            )
        }
    }

    CompositionLocalProvider(
        LocalPreviewArtwork provides metadata?.thumbnailUrl,
        LocalPreviewTitle provides (metadata?.title?.takeIf { it.isNotBlank() } ?: "Shiny Music"),
        LocalPreviewArtist provides (metadata?.artists?.joinToString { it.name }.orEmpty()),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            Box(
                contentAlignment = Alignment.TopCenter,
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(pageScrollState),
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = PageMaxWidth)
                        .fillMaxWidth()
                        .padding(horizontal = PageMargin)
                        .padding(top = topBarHeight + 18.dp, bottom = liquidBottomPadding() + 32.dp),
                ) {
                    LiquidBackButton(onClick = { navController.navigateUp() })
                    Spacer(Modifier.height(14.dp))
                    Text(text = "Customise", style = PageTitleStyle, color = Color.White)
                    Spacer(Modifier.height(16.dp))
                    CustomiseSearchBar(query = query, onQueryChange = { query = it })
                    Spacer(Modifier.height(14.dp))
                    CustomiseSectionTabs(
                        sections = shown,
                        selected = activeSection,
                        reduceMotion = reduceMotion,
                        onSelect = { section ->
                            selectedSection = section
                            if (section == CustomiseSection.Player) {
                                focusPlayerTrigger++
                            }
                        },
                        modifier = Modifier.onGloballyPositioned { tabsTopPx = it.positionInParent().y.roundToInt() },
                    )
                    Spacer(Modifier.height(if (activeSection == CustomiseSection.Player) 14.dp else 24.dp))
                    if (shown.isEmpty()) {
                        Text(
                            text = "Nothing here matches “$query”. Try another word.",
                            fontFamily = InterText,
                            fontSize = 15.sp,
                            color = Color.White.copy(alpha = 0.6f),
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 12.dp),
                        )
                    } else if (reduceMotion) {
                        activeSection?.let { CustomiseSectionContent(it, navController) }
                    }
                    if (!reduceMotion && activeSection != null) {
                        AnimatedContent(
                            targetState = activeSection,
                            transitionSpec = {
                                (fadeIn(tween(240, delayMillis = 35)) + slideInVertically(
                                    animationSpec = tween(320, easing = FastOutSlowInEasing),
                                    initialOffsetY = { it / 28 },
                                )) togetherWith (fadeOut(tween(140)) + slideOutVertically(
                                    animationSpec = tween(180, easing = FastOutSlowInEasing),
                                    targetOffsetY = { -it / 32 },
                                ))
                            },
                            label = "customiseSection",
                        ) { section ->
                            CustomiseSectionContent(section, navController)
                        }
                    }
                }
            }
            // Keep system status-bar legibility clean as content scrolls or focuses Player styles.
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(topBarHeight + 22.dp)
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Black,
                            0.68f to Color.Black,
                            1f to Color.Transparent,
                        ),
                    ),
            )
        }
    }
}

@Composable
private fun CustomiseSectionTabs(
    sections: List<CustomiseSection>,
    selected: CustomiseSection?,
    reduceMotion: Boolean,
    onSelect: (CustomiseSection) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Liquid.colors
    val listState = rememberLazyListState()
    LaunchedEffect(selected, sections) {
        val index = selected?.let(sections::indexOf) ?: -1
        if (index >= 0) {
            if (reduceMotion) listState.scrollToItem(index) else listState.animateScrollToItem(index)
        }
    }
    Box(modifier = modifier.bleedHorizontally(PageMargin)) {
        LazyRow(
            state = listState,
            contentPadding = PaddingValues(horizontal = PageMargin),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    val fadePx = 24.dp.toPx()
                    if (listState.canScrollBackward) {
                        drawRect(
                            brush = Brush.horizontalGradient(
                                0f to Color.Transparent,
                                1f to Color.Black,
                                startX = 0f,
                                endX = fadePx,
                            ),
                            size = Size(fadePx, size.height),
                            blendMode = BlendMode.DstIn,
                        )
                    }
                    if (listState.canScrollForward) {
                        drawRect(
                            brush = Brush.horizontalGradient(
                                0f to Color.Black,
                                1f to Color.Transparent,
                                startX = size.width - fadePx,
                                endX = size.width,
                            ),
                            topLeft = Offset(size.width - fadePx, 0f),
                            size = Size(fadePx, size.height),
                            blendMode = BlendMode.DstIn,
                        )
                    }
                },
        ) {
            items(sections, key = { it.name }) { section ->
                val active = section == selected
                val interaction = remember(section) { MutableInteractionSource() }
                val bg by animateColorAsState(
                    targetValue = if (active) Color.White else CardFill,
                    animationSpec = if (reduceMotion) snap() else tween(160),
                    label = "customiseTabBg",
                )
                val ink by animateColorAsState(
                    targetValue = if (active) Color(0xFF0A0A0C) else Color.White.copy(alpha = 0.78f),
                    animationSpec = if (reduceMotion) snap() else tween(160),
                    label = "customiseTabText",
                )
                val borderBrush = remember(active) {
                    if (active) Brush.linearGradient(listOf(Color.White, Color.White))
                    else Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.05f)))
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .height(38.dp)
                        .pressScale(interaction, 0.96f)
                        .clip(CircleShape)
                        .background(bg)
                        .border(0.75.dp, borderBrush, CircleShape)
                        .clickable(interactionSource = interaction, indication = null) { onSelect(section) }
                        .padding(horizontal = 16.dp),
                ) {
                    Text(
                        text = section.title,
                        fontFamily = InterText,
                        fontSize = 13.5.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        color = ink,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

@Composable
private fun CustomiseSectionContent(section: CustomiseSection, navController: NavController) {
    val pagerBleed = Modifier.bleedHorizontally(PageMargin)
    val (rounding, setRounding) = rememberPreference(CustomizePrefs.CoverRounding, CustomizePrefs.CoverRoundingDefault)
    val coverRadius = rounding.dp
    when (section) {
        CustomiseSection.Rounding -> CoverRoundingSection(rounding, setRounding)
        CustomiseSection.Playlist -> {
            val (style, setStyle) = rememberEnumPreference(CustomizePrefs.PlaylistStyle, PlaylistStyle.Classic)
            StylePagerSection("Playlist styles", PlaylistStyle.entries, style, { it.title }, setStyle, pagerBleed) {
                PlaylistStylePreview(it, coverRadius)
            }
        }
        CustomiseSection.Player -> {
            val activeStyle by rememberPlayerStyle()
            var focusedStyle by remember { mutableStateOf(activeStyle) }
            LaunchedEffect(activeStyle) { focusedStyle = activeStyle }
            val previewSong = rememberCustomisePreviewSong()
            val connection = LocalPlayerConnection.current
            val context = LocalContext.current
            val haptic = LocalHapticFeedback.current
            val scope = rememberCoroutineScope()
            val openEditor = {
                if (connection?.player?.currentMediaItem != null) {
                    com.shiny.music.ui.liquid.player.studio.PlayerStudioRequests.request()
                } else {
                    navController.navigate("settings/customize/player")
                }
            }
            Column(Modifier.fillMaxWidth()) {
                PlayerStyleTiles(
                    selected = activeStyle,
                    modifier = pagerBleed,
                    previewSong = previewSong,
                    onFocusedChange = { focusedStyle = it },
                )
                StyleCaption("Swipe to compare · Tap to select", Modifier.padding(top = 4.dp))
                Spacer(Modifier.height(12.dp))
                PlayerStyleDetailCard(
                    focusedStyle = focusedStyle,
                    isActive = focusedStyle == activeStyle,
                    onApply = {
                        if (focusedStyle != activeStyle) {
                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            scope.launch { context.dataStore.edit { it.choosePlayerStyle(focusedStyle) } }
                        }
                    },
                    onOpenEditor = openEditor,
                )
            }
        }
        CustomiseSection.Home -> {
            val (style, setStyle) = rememberEnumPreference(CustomizePrefs.HomeStyle, HomeStyle.Hero)
            var viewing by remember { mutableStateOf(style) }
            Column {
                StylePagerSection("Home styles", HomeStyle.entries, style, { it.title }, setStyle, pagerBleed, onPage = { viewing = it }) {
                    HomePreview(it, coverRadius)
                }
                Spacer(Modifier.height(26.dp))
                HomeScreenSection(viewing, inUse = viewing == style)
            }
        }
        CustomiseSection.SongList -> {
            val (style, setStyle) = rememberEnumPreference(CustomizePrefs.SongListStyle, SongListStyle.List)
            StylePagerSection("Song lists", SongListStyle.entries, style, { it.title }, setStyle, pagerBleed) {
                SongListStylePreview(it, coverRadius)
            }
        }
        CustomiseSection.Blur -> BlurSection()
        CustomiseSection.ElementBlur -> ElementBlurSection()
        CustomiseSection.Animation -> AnimationSection()
        CustomiseSection.Lyrics -> {
            val (style, setStyle) = rememberEnumPreference(CustomizePrefs.LyricsStyle, LyricsStyle.Shiny)
            StylePagerSection("Lyrics\nAnimation", LyricsStyle.entries, style, { it.title }, setStyle, pagerBleed) {
                LyricsLivePreview(it)
            }
        }
        CustomiseSection.TopBar -> {
            val (on, setOn) = rememberPreference(CustomizePrefs.PlayerStatusBar, true)
            EffectCard(title = "Top Bar on player", checked = on, onCheckedChange = setOn, preview = { StatusBarPreview(on) }) {
                Text("The phone's clock and icons over the open player", style = CaptionStyle, color = Color.White.copy(alpha = 0.5f))
            }
        }
        CustomiseSection.BottomBar -> {
            val (on, setOn) = rememberPreference(CustomizePrefs.PlayerNavBar, true)
            EffectCard(title = "Bottom Bar on player", checked = on, onCheckedChange = setOn, floatingPreview = true, preview = { NavBarPreview(on) }) {
                Text("The phone's navigation buttons under the open player. Off, the player runs to the bottom of the screen", style = CaptionStyle, color = Color.White.copy(alpha = 0.5f))
            }
        }
        CustomiseSection.Gesture -> GestureSection()
    }
}

private fun Modifier.bleedHorizontally(amount: Dp): Modifier = layout { measurable, constraints ->
    val extra = (amount * 2).roundToPx()
    val placeable = measurable.measure(constraints.copy(minWidth = constraints.maxWidth + extra, maxWidth = constraints.maxWidth + extra))
    layout(constraints.maxWidth, placeable.height) { placeable.place(-amount.roundToPx(), 0) }
}

@Composable
private fun CustomiseSearchBar(query: String, onQueryChange: (String) -> Unit) {
    val rim = remember {
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.14f), Color.White.copy(alpha = 0.04f)))
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(CircleShape)
            .background(CardFill)
            .border(0.5.dp, rim, CircleShape)
            .padding(start = 16.dp, end = 8.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.5f),
                modifier = Modifier.size(19.dp),
            )
            Spacer(Modifier.width(10.dp))
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = TextStyle(fontFamily = InterText, fontSize = 16.sp, color = Color.White),
                cursorBrush = SolidColor(Color.White),
                modifier = Modifier.weight(1f),
                decorationBox = { inner ->
                    if (query.isEmpty()) Text("Search settings", fontFamily = InterText, fontSize = 16.sp, color = Color.White.copy(alpha = 0.5f))
                    inner()
                },
            )
            AnimatedVisibility(visible = query.isNotEmpty(), enter = fadeIn(), exit = fadeOut()) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .clickable { onQueryChange("") },
                ) {
                    Icon(
                        painter = painterResource(R.drawable.close),
                        contentDescription = "Clear search",
                        tint = Color.White.copy(alpha = 0.7f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun CoverRoundingSection(radiusPx: Float, onRadiusChange: (Float) -> Unit) {
    val colors = Liquid.colors
    val haptic = LocalHapticFeedback.current
    var lastTick by remember { mutableIntStateOf((radiusPx / 5f).roundToInt()) }
    var dragging by remember { mutableStateOf<Float?>(null) }
    val shownRadius = dragging ?: radiusPx
    val roundedDisplay = shownRadius.roundToInt()
    val rim = remember {
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.15f), Color.White.copy(alpha = 0.04f)))
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CardShape)
            .background(CardFill)
            .border(0.5.dp, rim, CardShape),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = CardTextInset, end = CardTextInset, top = 18.dp, bottom = 14.dp),
        ) {
            Text(
                text = "Cover rounding",
                style = CardLabelStyle.copy(fontSize = 16.sp),
                color = Color.White,
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(colors.accent.copy(alpha = 0.16f))
                    .border(0.75.dp, colors.accent.copy(alpha = 0.4f), CircleShape)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(
                    text = "${roundedDisplay} px",
                    fontFamily = InterText,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                )
            }
        }

        CoverRoundingAppStage(
            radiusPx = shownRadius,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
        )

        Spacer(Modifier.height(14.dp))
        Hairline(startIndent = CardTextInset, color = colors.panelSeparator, modifier = Modifier.padding(end = CardTextInset))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = CardTextInset, vertical = 14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Corner radius",
                    style = SliderTitleStyle,
                    color = Color.White.copy(alpha = 0.88f),
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "${roundedDisplay} px",
                    style = SliderTitleStyle.copy(fontFeatureSettings = "tnum"),
                    color = colors.accent,
                )
            }
            Spacer(Modifier.height(4.dp))
            BareSlider(
                fraction = shownRadius / MaxCoverRadius,
                onFractionChange = { f ->
                    val next = f * MaxCoverRadius
                    val tick = (next / 5f).roundToInt()
                    if (tick != lastTick) {
                        lastTick = tick
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    }
                    dragging = next
                },
                onFinished = {
                    dragging?.let { onRadiusChange(it.roundToInt().toFloat()) }
                    dragging = null
                },
                enabled = true,
            )
            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text("Sharp · 0 px", style = SmallLabelStyle.copy(fontSize = 11.sp), color = Secondary)
                Text("Rounded · 45 px", style = SmallLabelStyle.copy(fontSize = 11.sp), color = Secondary)
            }
        }
    }
}

@Composable
private fun CoverRoundingAppStage(radiusPx: Float, modifier: Modifier = Modifier) {
    val colors = Liquid.colors
    val ratio = (radiusPx / CustomizePrefs.CoverRoundingDefault).coerceIn(0f, MaxCoverRadius / CustomizePrefs.CoverRoundingDefault)
    val playerRadius = (12f * ratio).coerceIn(0f, 22f).dp
    val tileRadius = (10f * ratio).coerceIn(0f, 18f).dp
    val rowRadius = (6f * ratio).coerceIn(0f, 12f).dp
    val stageShape = RoundedCornerShape(16.dp)

    BoxWithConstraints(
        modifier = modifier
            .clip(stageShape)
            .background(Color(0xFF101013))
            .border(0.5.dp, Color.White.copy(alpha = 0.08f), stageShape)
            .padding(14.dp),
    ) {
        val wide = maxWidth >= 300.dp
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            // 1. Now Playing card representation
            Column(
                modifier = Modifier
                    .weight(1.05f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF1A1A1E))
                    .padding(10.dp),
            ) {
                PreviewArtwork(
                    shape = RoundedCornerShape(playerRadius),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (wide) 92.dp else 78.dp),
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = LocalPreviewTitle.current,
                    fontFamily = InterText,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = LocalPreviewArtist.current.ifBlank { "Now Playing" },
                    fontFamily = InterText,
                    fontSize = 10.sp,
                    color = Secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(6.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(2.5.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.16f)),
                ) {
                    Box(Modifier.fillMaxWidth(0.42f).fillMaxHeight().background(colors.accent, CircleShape))
                }
            }

            // 2. Home tile + track list row representation
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF1A1A1E))
                        .padding(10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PreviewArtwork(
                            shape = RoundedCornerShape(tileRadius),
                            modifier = Modifier.size(44.dp),
                        )
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Home card", fontFamily = InterText, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1)
                            Bar(42.dp, 4.dp, Bone)
                        }
                    }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF1A1A1E))
                        .padding(10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PreviewArtwork(
                            shape = RoundedCornerShape(rowRadius),
                            modifier = Modifier.size(34.dp),
                        )
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("List track", fontFamily = InterText, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = Color.White, maxLines = 1)
                            Bar(36.dp, 3.5.dp, BoneDim)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CustomiseSliderCard(
    title: String,
    startLabel: String,
    endLabel: String,
    fraction: Float,
    onFractionChange: (Float) -> Unit,
    onFinished: () -> Unit,
    valueText: String? = null,
    enabled: Boolean = true,
) {
    val rim = remember {
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.14f), Color.White.copy(alpha = 0.04f)))
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(SliderCardShape)
            .background(CardFill)
            .border(0.5.dp, rim, SliderCardShape)
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f }
            .padding(start = CardTextInset, end = CardTextInset, top = 14.dp, bottom = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(text = title, style = SliderTitleStyle, color = Color.White, modifier = Modifier.weight(1f))
            if (valueText != null) {
                Text(
                    text = valueText,
                    style = SliderTitleStyle.copy(fontFeatureSettings = "tnum"),
                    color = Liquid.colors.accent,
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        BareSlider(fraction = fraction, onFractionChange = onFractionChange, onFinished = onFinished, enabled = enabled)
        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text(startLabel, style = SmallLabelStyle.copy(fontSize = 11.sp), color = Secondary)
            Text(endLabel, style = SmallLabelStyle.copy(fontSize = 11.sp), color = Secondary)
        }
    }
}

@Composable
private fun BareSlider(fraction: Float, onFractionChange: (Float) -> Unit, onFinished: () -> Unit, enabled: Boolean) {
    val colors = Liquid.colors
    val reduceMotion = rememberReducedMotion()
    var widthPx by remember { mutableFloatStateOf(1f) }
    val shown = fraction.coerceIn(0f, 1f)
    val currentShown by rememberUpdatedState(shown)
    val currentOnChange by rememberUpdatedState(onFractionChange)
    val currentFinished by rememberUpdatedState(onFinished)
    var dragging by remember { mutableStateOf(false) }
    val thumbDiameter by animateDpAsState(
        targetValue = if (dragging) 22.dp else 18.dp,
        animationSpec = if (reduceMotion) snap() else AppMotion.ControlDp,
        label = "studioSliderThumb",
    )
    fun updateFromX(x: Float) = currentOnChange((x / widthPx).coerceIn(0f, 1f))
    var dragX by remember { mutableFloatStateOf(0f) }
    val dragState = rememberDraggableState { delta ->
        dragX += delta
        updateFromX(dragX)
    }
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(36.dp)
            .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(enabled) {
                if (enabled) detectTapGestures { offset ->
                    updateFromX(offset.x)
                    currentFinished()
                }
            }
            .draggable(
                state = dragState,
                orientation = Orientation.Horizontal,
                enabled = enabled,
                onDragStarted = {
                    dragging = true
                    dragX = currentShown * widthPx
                },
                onDragStopped = {
                    dragging = false
                    currentFinished()
                },
            ),
    ) {
        val y = size.height / 2f
        val thumbPx = thumbDiameter.toPx()
        val trackHeight = 4.5.dp.toPx()
        val usable = (size.width - thumbPx).coerceAtLeast(1f)
        val thumbX = thumbPx / 2f + usable * shown

        drawRoundRect(
            color = Color.White.copy(alpha = 0.18f),
            topLeft = Offset(0f, y - trackHeight / 2f),
            size = Size(size.width, trackHeight),
            cornerRadius = CornerRadius(trackHeight / 2f),
        )
        drawRoundRect(
            color = colors.accent,
            topLeft = Offset(0f, y - trackHeight / 2f),
            size = Size(thumbX, trackHeight),
            cornerRadius = CornerRadius(trackHeight / 2f),
        )
        drawCircle(
            color = Color.Black.copy(alpha = 0.28f),
            radius = thumbPx / 2f + 1.5.dp.toPx(),
            center = Offset(thumbX, y + 1.dp.toPx()),
        )
        drawCircle(
            color = Color.White,
            radius = thumbPx / 2f,
            center = Offset(thumbX, y),
        )
    }
}

@Composable
private fun <T> StylePagerSection(
    category: String,
    styles: List<T>,
    selected: T,
    nameOf: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    onPage: ((T) -> Unit)? = null,
    preview: @Composable BoxScope.(T) -> Unit,
) {
    val pagerState = rememberPagerState(initialPage = styles.indexOf(selected).coerceAtLeast(0)) { styles.size }
    if (onPage != null) {
        LaunchedEffect(pagerState) {
            snapshotFlow { pagerState.currentPage }.collect { onPage(styles[it]) }
        }
    }
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    Column(modifier = modifier.fillMaxWidth()) {
        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(start = PageMargin, end = PageMargin + 4.dp),
            pageSpacing = 16.dp,
            modifier = Modifier.fillMaxWidth(),
        ) { page ->
            val style = styles[page]
            StyleCard(
                category = category,
                title = nameOf(style),
                highlighted = style == selected,
                onClick = {
                    if (style != selected) {
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        onSelect(style)
                    }
                    if (pagerState.currentPage != page) scope.launch { pagerState.animateScrollToPage(page) }
                },
            ) { preview(style) }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = PageMargin, end = PageMargin, top = 10.dp),
        ) {
            Text("Swipe to compare · Tap to select", style = CaptionStyle.copy(fontSize = 11.sp), color = Color.White.copy(alpha = 0.52f))
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                styles.forEachIndexed { i, style ->
                    val current = pagerState.currentPage == i
                    val active = style == selected
                    Box(
                        Modifier
                            .size(width = if (current) 14.dp else 5.dp, height = 5.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    active -> Liquid.colors.accent
                                    current -> Color.White.copy(alpha = 0.65f)
                                    else -> Color.White.copy(alpha = 0.20f)
                                },
                            ),
                    )
                }
            }
        }
    }
}

@Composable
private fun PlayerStyleDetailCard(
    focusedStyle: PlayerStyle,
    isActive: Boolean,
    onApply: () -> Unit,
    onOpenEditor: () -> Unit,
) {
    val detailShape = RoundedCornerShape(24.dp)
    val detailBackdrop = rememberLayerBackdrop()
    val ambientBrush = remember {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.08f),
                Color.White.copy(alpha = 0.02f),
                Color.Transparent,
            ),
        )
    }
    val cardRim = remember(isActive) {
        Brush.linearGradient(
            if (isActive) listOf(Color.White.copy(alpha = 0.44f), Color.White.copy(alpha = 0.12f), Color.White.copy(alpha = 0.24f))
            else listOf(Color.White.copy(alpha = 0.18f), Color.White.copy(alpha = 0.05f)),
        )
    }
    val interaction = remember { MutableInteractionSource() }
    val press = rememberGlassPress(interaction)

    Box(modifier = Modifier.fillMaxWidth()) {
        Box(
            Modifier
                .matchParentSize()
                .clip(detailShape)
                .layerBackdrop(detailBackdrop)
                .drawWithCache { onDrawBehind { drawRect(ambientBrush) } },
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .glassPressScale(press, 0.015f)
                .clip(detailShape)
                .liquidGlass(
                    shape = detailShape,
                    kind = GlassKind.Regular,
                    tint = Color.White.copy(alpha = if (isActive) 0.085f else 0.05f),
                    backdrop = detailBackdrop,
                    pressProgress = { press.value },
                )
                .border(if (isActive) 1.25.dp else 1.dp, cardRim, detailShape)
                .clickable(interactionSource = interaction, indication = null, onClick = onOpenEditor)
                .padding(16.dp),
        ) {
            AnimatedContent(
                targetState = focusedStyle to isActive,
                transitionSpec = {
                    (fadeIn(tween(220, delayMillis = 30)) + slideInVertically(tween(240, easing = FastOutSlowInEasing)) { it / 18 }) togetherWith
                        (fadeOut(tween(130)) + slideOutVertically(tween(160, easing = FastOutSlowInEasing)) { -it / 18 })
                },
                label = "playerDetailPanel",
            ) { (shownStyle, shownActive) ->
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "Player style",
                            style = CardLabelStyle,
                            color = Color.White.copy(alpha = 0.56f),
                        )
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .liquidGlass(
                                    shape = CircleShape,
                                    kind = GlassKind.Clear,
                                    tint = Color.White.copy(alpha = if (shownActive) 0.18f else 0.07f),
                                    backdrop = detailBackdrop,
                                    shadow = false,
                                )
                                .border(
                                    width = 1.dp,
                                    color = Color.White.copy(alpha = if (shownActive) 0.44f else 0.14f),
                                    shape = CircleShape,
                                )
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                if (shownActive) {
                                    Box(
                                        Modifier
                                            .size(5.dp)
                                            .clip(CircleShape)
                                            .background(Color.White),
                                    )
                                }
                                Text(
                                    text = if (shownActive) "Active" else "Preview",
                                    fontFamily = InterText,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (shownActive) Color.White else Color.White.copy(alpha = 0.72f),
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))

                    BasicText(
                        text = shownStyle.title,
                        style = CardValueStyle.copy(fontSize = 24.sp, lineHeight = 27.sp),
                        maxLines = 1,
                        autoSize = TextAutoSize.StepBased(minFontSize = 18.sp, maxFontSize = 24.sp),
                    )

                    Spacer(Modifier.height(5.dp))

                    Text(
                        text = shownStyle.blurb,
                        fontFamily = InterText,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Medium,
                        color = Secondary,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )

                    Spacer(Modifier.height(14.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (!shownActive) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .liquidGlass(
                                        shape = CircleShape,
                                        kind = GlassKind.Clear,
                                        tint = Color.White.copy(alpha = 0.22f),
                                        backdrop = detailBackdrop,
                                        shadow = false,
                                    )
                                    .border(1.dp, Color.White.copy(alpha = 0.56f), CircleShape)
                                    .clickable(onClick = onApply)
                                    .padding(horizontal = 16.dp, vertical = 9.dp),
                            ) {
                                Text(
                                    text = "Use ${shownStyle.title}",
                                    fontFamily = InterText,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .liquidGlass(
                                    shape = CircleShape,
                                    kind = GlassKind.Regular,
                                    tint = Color.White.copy(alpha = 0.08f),
                                    backdrop = detailBackdrop,
                                    shadow = false,
                                )
                                .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                                .clickable(onClick = onOpenEditor)
                                .padding(horizontal = 16.dp, vertical = 9.dp),
                        ) {
                            Text(
                                text = "Customise",
                                fontFamily = InterText,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White.copy(alpha = 0.92f),
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StyleCaption(text: String, modifier: Modifier = Modifier) {
    Text(text = text, style = CaptionStyle, color = Color.White.copy(alpha = 0.45f), modifier = modifier.padding(top = 10.dp))
}

@Composable
private fun StyleCard(
    category: String,
    title: String,
    highlighted: Boolean,
    onClick: () -> Unit,
    preview: @Composable BoxScope.() -> Unit,
) {
    val colors = Liquid.colors
    val reduceMotion = rememberReducedMotion()
    val ring by animateColorAsState(
        targetValue = if (highlighted) colors.accent else Color.White.copy(alpha = 0.10f),
        animationSpec = if (reduceMotion) snap() else tween(180),
        label = "styleHighlight",
    )
    val interaction = remember { MutableInteractionSource() }
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(StyleCardHeight)
            .pressScale(interaction, 0.98f)
            .clip(CardShape)
            .background(CardFill)
            .border(if (highlighted) 1.75.dp else 0.75.dp, ring, CardShape)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
    ) {
        val previewW = (maxWidth * 0.36f).coerceIn(104.dp, PreviewWidth)
        PreviewFrame(width = previewW, top = 50.dp, modifier = Modifier.align(Alignment.BottomEnd), content = preview)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = CardTextInset, top = CardTextInset, end = 18.dp),
        ) {
            Text(
                text = category,
                style = CardLabelStyle,
                color = Color.White.copy(alpha = 0.78f),
                modifier = Modifier.weight(1f),
            )
            if (highlighted) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(colors.accent),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Selected",
                        tint = colors.onAccent,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
        BasicText(
            text = title,
            style = CardValueStyle,
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = 18.sp, maxFontSize = 30.sp),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = CardTextInset, bottom = 24.dp, end = previewW + 26.dp),
        )
    }
}

@Composable
private fun PreviewFrame(
    modifier: Modifier = Modifier,
    width: Dp = PreviewWidth,
    top: Dp = 23.dp,
    floating: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .padding(top = top, end = 18.dp, bottom = if (floating) 18.dp else 0.dp)
            .width(width)
            .fillMaxHeight()
            .clip(if (floating) FloatingFrameShape else FrameShape)
            .background(FrameFill)
            .then(if (floating) Modifier else SinkingFoot),
        content = content,
    )
}

private val SinkingFoot = Modifier.drawWithCache {
    val top = size.height * 0.72f
    val foot = Brush.verticalGradient(0f to Color.Transparent, 1f to CardFill, startY = top, endY = size.height)
    onDrawWithContent {
        drawContent()
        drawRect(foot, topLeft = Offset(0f, top))
    }
}

@Composable
private fun BlurSection() {
    val supported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val (glass, setGlass) = rememberPreference(LiquidGlassGlobalEnabledKey, true)
    val (progressive, setProgressive) = rememberPreference(CustomizePrefs.ProgressiveBlur, true)
    val (quality, setQuality) = rememberEnumPreference(CustomizePrefs.BlurQuality, BlurQuality.High)
    val (strength, setStrength) = rememberPreference(CustomizePrefs.BlurStrength, CustomizePrefs.BlurStrengthDefault)
    val effectiveGlass = supported && glass
    val haptic = LocalHapticFeedback.current
    var dragging by remember { mutableStateOf<Float?>(null) }
    val shownStrength = dragging ?: strength
    var lastTick by remember { mutableIntStateOf((strength / 5f).roundToInt()) }
    val min = CustomizePrefs.BlurStrengthMin
    val max = CustomizePrefs.BlurStrengthMax
    Column(Modifier.fillMaxWidth()) {
        EffectCard(
            title = "Blur",
            checked = effectiveGlass,
            onCheckedChange = { if (supported) setGlass(it) },
            preview = { BlurLivePreview(effectiveGlass, progressive, quality, shownStrength) },
            previewWidth = BlurPreviewWidth,
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.graphicsLayer { alpha = if (effectiveGlass) 1f else 0.45f },
            ) {
                PillSwitchRow(title = "Progressive blur", checked = progressive, onCheckedChange = setProgressive, enabled = effectiveGlass)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(PillShape)
                        .background(RowFill)
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                ) {
                    Text("Blur quality", style = PillTextStyle, color = Color.White)
                    Spacer(Modifier.height(7.dp))
                    MiniSegmented(
                        options = listOf("Low", "High"),
                        selectedIndex = if (quality == BlurQuality.Low) 0 else 1,
                        onSelect = { setQuality(if (it == 0) BlurQuality.Low else BlurQuality.High) },
                        enabled = effectiveGlass,
                    )
                }
                if (!supported) {
                    Text("Requires Android 12 or newer", style = CaptionStyle, color = Color.White.copy(alpha = 0.5f))
                }
            }
        }
        Spacer(Modifier.height(11.dp))
        CustomiseSliderCard(
            title = "Blur strength",
            valueText = "${shownStrength.roundToInt()}px",
            startLabel = "${min.roundToInt()}px",
            endLabel = "${max.roundToInt()}px",
            fraction = (shownStrength - min) / (max - min),
            onFractionChange = { f ->
                val next = min + f * (max - min)
                val tick = (next / 5f).roundToInt()
                if (tick != lastTick) {
                    lastTick = tick
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                }
                dragging = next
            },
            onFinished = {
                dragging?.let { setStrength(it.roundToInt().toFloat()) }
                dragging = null
            },
            enabled = effectiveGlass,
        )
    }
}

@Composable
private fun ElementBlurSection() {
    val supported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val (on, setOn) = rememberPreference(CustomizePrefs.ElementBlur, true)
    val effectiveOn = supported && on
    EffectCard(title = "Element blur", checked = effectiveOn, onCheckedChange = { if (supported) setOn(it) }, preview = { ElementBlurPreview(effectiveOn) }) {
        Text(
            if (supported) "Lyrics, cover zoom, titles, menus and page swipes" else "Requires Android 12 or newer",
            style = CaptionStyle,
            color = Color.White.copy(alpha = 0.5f),
        )
    }
}

@Composable
private fun AnimationSection() {
    val (enabled, setEnabled) = rememberPreference(CustomizePrefs.Animations, true)
    val (speed, setSpeed) = rememberPreference(CustomizePrefs.AnimationSpeed, 1f)
    val haptic = LocalHapticFeedback.current
    val stops = AnimationSpeeds
    val index = stops.indexOfFirst { it >= speed - 0.01f }.takeIf { it >= 0 } ?: stops.lastIndex
    Column(Modifier.fillMaxWidth()) {
        EffectCard(
            title = "Animation",
            checked = enabled,
            onCheckedChange = setEnabled,
            value = if (enabled) animationSpeedLabel(speed) else "Off",
            preview = { AnimationPreview(enabled) },
        ) {
            Text(
                text = if (speed == 1f) "Follows your phone's animation speed" else "On top of your phone's animation speed",
                style = CaptionStyle,
                color = Color.White.copy(alpha = 0.5f),
            )
        }
        Spacer(Modifier.height(11.dp))
        CustomiseSliderCard(
            title = "Animation speed",
            valueText = animationSpeedLabel(speed),
            startLabel = "Slower",
            endLabel = "Faster",
            fraction = index / stops.lastIndex.toFloat(),
            onFractionChange = { f ->
                val next = stops[(f * stops.lastIndex).roundToInt()]
                if (next != speed) {
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    setSpeed(next)
                }
            },
            onFinished = {},
            enabled = enabled,
        )
    }
}

@Composable
private fun EffectCard(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    value: String? = null,
    previewWidth: Dp = PreviewWidth,
    floatingPreview: Boolean = false,
    preview: @Composable BoxScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val rim = remember {
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.14f), Color.White.copy(alpha = 0.04f)))
    }
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(StyleCardHeight)
            .clip(CardShape)
            .background(CardFill)
            .border(0.5.dp, rim, CardShape),
    ) {
        val responsivePreview = (maxWidth * 0.34f).coerceIn(92.dp, previewWidth)
        PreviewFrame(
            modifier = Modifier.align(Alignment.BottomEnd),
            width = responsivePreview,
            top = 58.dp,
            floating = floatingPreview,
            content = preview,
        )
        Text(
            text = title,
            style = CardLabelStyle,
            color = Color.White.copy(alpha = 0.9f),
            modifier = Modifier.padding(start = CardTextInset, top = CardTextInset),
        )
        SettingsSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.align(Alignment.TopEnd).padding(top = 16.dp, end = 18.dp),
        )
        Column(
            modifier = Modifier.padding(start = CardTextInset, top = 52.dp, end = responsivePreview + 26.dp),
            content = content,
        )
        if (value != null) {
            BasicText(
                text = value,
                style = CardValueStyle,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = CardTextInset, bottom = 24.dp),
            )
        }
    }
}

@Composable
private fun PillSwitchRow(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit, enabled: Boolean) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(PillShape)
            .background(RowFill)
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
    ) {
        Text(title, style = PillTextStyle, color = Color.White, modifier = Modifier.weight(1f))
        Box(Modifier.size(width = 38.dp, height = 24.dp), contentAlignment = Alignment.Center) {
            SettingsSwitch(
                checked = checked,
                onCheckedChange = if (enabled) onCheckedChange else null,
                enabled = enabled,
                modifier = Modifier.scale(0.72f),
            )
        }
    }
}

@Composable
private fun MiniSegmented(options: List<String>, selectedIndex: Int, onSelect: (Int) -> Unit, enabled: Boolean) {
    val reduceMotion = rememberReducedMotion()
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(24.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(CardFill)
            .padding(2.dp),
    ) {
        val segment = maxWidth / options.size
        val offset by animateDpAsState(
            targetValue = segment * selectedIndex,
            animationSpec = if (reduceMotion) snap() else AppMotion.ControlDp,
            label = "miniSegment",
        )
        Box(
            Modifier
                .offset(x = offset)
                .width(segment)
                .fillMaxHeight()
                .clip(RoundedCornerShape(10.dp))
                .background(Color.White),
        )
        Row(Modifier.fillMaxWidth().fillMaxHeight()) {
            options.forEachIndexed { index, label ->
                val color by animateColorAsState(
                    targetValue = if (index == selectedIndex) Color(0xFF0A0A0C) else Color.White,
                    animationSpec = if (reduceMotion) snap() else tween(150),
                    label = "miniSegmentText",
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(remember { MutableInteractionSource() }, null, enabled = enabled) { onSelect(index) },
                ) {
                    Text(label, style = PillTextStyle, color = color)
                }
            }
        }
    }
}

@Composable
private fun HomeScreenSection(style: HomeStyle, inUse: Boolean) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val changedKey = HomeLayoutPrefs.changed(style)
    val orderKey = HomeLayoutPrefs.order(style)
    val changed by rememberPreference(changedKey, emptySet())
    val rawOrder by rememberPreference(orderKey, "")
    val savedOrder = remember(rawOrder, style) { HomeLayoutPrefs.decodeOrder(rawOrder, style) }

    fun writeChanged(change: (Set<String>) -> Set<String>) {
        scope.launch { context.dataStore.edit { it[changedKey] = change(it[changedKey].orEmpty()) } }
    }
    fun writeOrder(parts: List<HomePart>) {
        scope.launch {
            context.dataStore.edit { prefs ->
                val encoded = HomeLayoutPrefs.encodeOrder(parts)
                if (parts == HomeLayoutPrefs.defaultOrder(style)) {
                    prefs.remove(orderKey)
                } else {
                    prefs[orderKey] = encoded
                }
            }
        }
    }

    var draggingPart by remember(style) { mutableStateOf<HomePart?>(null) }
    var dragOffsetY by remember(style) { mutableFloatStateOf(0f) }
    var liveOrder by remember(style, savedOrder) { mutableStateOf(savedOrder) }
    val blockHeights = remember(style) { mutableStateMapOf<HomePart, Float>() }
    val rowHeights = remember(style) { mutableStateMapOf<HomePart, Float>() }

    fun beginDrag(part: HomePart) {
        draggingPart = part
        dragOffsetY = 0f
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    fun stepDrag(part: HomePart, dy: Float) {
        if (draggingPart != part) return
        dragOffsetY += dy
        val parent = part.parentFor(style)
        val siblings = if (parent == null) {
            HomeLayoutPrefs.topOrder(liveOrder, style)
        } else {
            HomeLayoutPrefs.childOrder(liveOrder, parent, style)
        }
        val heights = if (parent == null) blockHeights else rowHeights
        var index = siblings.indexOf(part)
        while (index > 0 && dragOffsetY < 0f) {
            val prev = siblings[index - 1]
            val prevH = heights[prev]?.coerceAtLeast(1f) ?: break
            if (-dragOffsetY < prevH * 0.52f) break
            liveOrder = HomeLayoutPrefs.movePart(liveOrder, part, prev, style)
            dragOffsetY += prevH
            index--
            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
        }
        val currentSiblings = if (parent == null) {
            HomeLayoutPrefs.topOrder(liveOrder, style)
        } else {
            HomeLayoutPrefs.childOrder(liveOrder, parent, style)
        }
        index = currentSiblings.indexOf(part)
        while (index >= 0 && index < currentSiblings.lastIndex && dragOffsetY > 0f) {
            val next = currentSiblings[index + 1]
            val nextH = heights[next]?.coerceAtLeast(1f) ?: break
            if (dragOffsetY < nextH * 0.52f) break
            liveOrder = HomeLayoutPrefs.movePart(liveOrder, part, next, style)
            dragOffsetY -= nextH
            index++
            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
        }
    }

    fun finishDrag() {
        val dropped = draggingPart ?: return
        draggingPart = null
        dragOffsetY = 0f
        val committed = liveOrder
        if (dropped in committed) {
            writeOrder(committed)
        }
    }

    val hasEdits = changed.isNotEmpty() || rawOrder.isNotBlank()
    Column {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().height(34.dp)) {
            Text(text = "Home screen", style = SectionTitleStyle, color = Color.White, modifier = Modifier.weight(1f))
            AnimatedVisibility(visible = hasEdits, enter = fadeIn(), exit = fadeOut()) {
                Text(
                    text = "Reset",
                    style = PillTextStyle.copy(fontSize = 13.sp),
                    color = Color.Black,
                    modifier = Modifier
                        .clip(PillShape)
                        .background(Color.White)
                        .clickable {
                            draggingPart = null
                            dragOffsetY = 0f
                            liveOrder = HomeLayoutPrefs.defaultOrder(style)
                            scope.launch {
                                context.dataStore.edit {
                                    it.remove(changedKey)
                                    it.remove(orderKey)
                                }
                            }
                        }
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                )
            }
        }
        AnimatedContent(
            targetState = style to inUse,
            transitionSpec = { fadeIn(tween(220, delayMillis = 60)) togetherWith fadeOut(tween(120)) },
            label = "homeScreenStyle",
        ) { (shownStyle, used) ->
            Text(
                text = if (used) "For ${shownStyle.title} · in use · Hold or drag handle to reorder" else "For ${shownStyle.title} · Hold or drag handle to reorder",
                style = SwipeSubtitleStyle,
                color = Color.White.copy(alpha = 0.5f),
                modifier = Modifier.padding(top = 2.dp, bottom = 14.dp),
            )
        }
        LabCard {
            val topParts = HomeLayoutPrefs.topOrder(liveOrder, style)
            topParts.forEach { topPart ->
                val isGroupDragged = draggingPart == topPart
                val childParts = HomeLayoutPrefs.childOrder(liveOrder, topPart, style)
                key(topPart) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .zIndex(if (isGroupDragged) 2f else 0f)
                            .onSizeChanged { blockHeights[topPart] = it.height.toFloat() }
                            .graphicsLayer {
                                if (isGroupDragged) {
                                    translationY = dragOffsetY
                                    scaleX = 1.02f
                                    scaleY = 1.02f
                                }
                            }
                            .then(
                                if (isGroupDragged) {
                                    Modifier
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color.White.copy(alpha = 0.08f))
                                } else {
                                    Modifier
                                }
                            ),
                    ) {
                        val topEnabled = topPart.parentFor(style)?.shownWith(changed, style) ?: true
                        HomePartRow(
                            part = topPart,
                            title = topPart.label(style),
                            shown = topPart.shownWith(changed, style),
                            enabled = topEnabled,
                            indented = false,
                            dragging = isGroupDragged,
                            dragOffsetY = 0f,
                            onGrabStart = { beginDrag(topPart) },
                            onGrabDelta = { dy -> stepDrag(topPart, dy) },
                            onGrabEnd = { finishDrag() },
                            onShownChange = { _ -> writeChanged { if (topPart.name in it) it - topPart.name else it + topPart.name } },
                        )
                        childParts.forEach { childPart ->
                            val isChildDragged = draggingPart == childPart
                            key(childPart) {
                                val childEnabled = childPart.parentFor(style)?.shownWith(changed, style) ?: true
                                HomePartRow(
                                    part = childPart,
                                    title = childPart.label(style),
                                    shown = childPart.shownWith(changed, style),
                                    enabled = childEnabled,
                                    indented = true,
                                    dragging = isChildDragged,
                                    dragOffsetY = if (isChildDragged) dragOffsetY else 0f,
                                    onMeasuredHeight = { h -> rowHeights[childPart] = h },
                                    onGrabStart = { beginDrag(childPart) },
                                    onGrabDelta = { dy -> stepDrag(childPart, dy) },
                                    onGrabEnd = { finishDrag() },
                                    onShownChange = { _ -> writeChanged { if (childPart.name in it) it - childPart.name else it + childPart.name } },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomePartRow(
    part: HomePart,
    title: String,
    shown: Boolean,
    enabled: Boolean = true,
    indented: Boolean = false,
    dragging: Boolean = false,
    dragOffsetY: Float = 0f,
    onMeasuredHeight: ((Float) -> Unit)? = null,
    onGrabStart: () -> Unit,
    onGrabDelta: (Float) -> Unit,
    onGrabEnd: () -> Unit,
    onShownChange: (Boolean) -> Unit,
) {
    val fade by animateFloatAsState(
        targetValue = when {
            !enabled -> 0.28f
            shown -> 1f
            else -> 0.42f
        },
        tween(220),
        label = "homePart",
    )
    val latestStart by rememberUpdatedState(onGrabStart)
    val latestDelta by rememberUpdatedState(onGrabDelta)
    val latestEnd by rememberUpdatedState(onGrabEnd)
    val interaction = remember { MutableInteractionSource() }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .zIndex(if (dragging) 2f else 0f)
            .then(
                if (onMeasuredHeight != null) {
                    Modifier.onSizeChanged { onMeasuredHeight(it.height.toFloat()) }
                } else {
                    Modifier
                }
            )
            .graphicsLayer {
                if (dragOffsetY != 0f) {
                    translationY = dragOffsetY
                    scaleX = 1.02f
                    scaleY = 1.02f
                }
            }
            .then(
                if (dragging && indented) {
                    Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                } else {
                    Modifier
                }
            )
            .pointerInput(part) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { latestStart() },
                    onDragEnd = { latestEnd() },
                    onDragCancel = { latestEnd() },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        latestDelta(dragAmount.y)
                    },
                )
            }
            .clickable(interaction, indication = null, enabled = enabled) { onShownChange(!shown) }
            .padding(start = if (indented) 16.dp else 0.dp, top = 7.dp, bottom = 7.dp),
    ) {
        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier
                .size(width = 28.dp, height = 32.dp)
                .pointerInput(part) {
                    detectVerticalDragGestures(
                        onDragStart = { latestStart() },
                        onDragEnd = { latestEnd() },
                        onDragCancel = { latestEnd() },
                        onVerticalDrag = { change, dragAmount ->
                            change.consume()
                            latestDelta(dragAmount)
                        },
                    )
                },
        ) {
            Icon(
                imageVector = Icons.Rounded.DragHandle,
                contentDescription = "Reorder $title",
                tint = Color.White.copy(alpha = if (dragging) 0.92f else 0.36f * fade),
                modifier = Modifier.size(18.dp),
            )
        }
        Text(
            text = title,
            style = SwipeSubtitleStyle.copy(
                fontSize = if (indented) 15.sp else 16.sp,
                fontWeight = if (indented) FontWeight.Medium else FontWeight.SemiBold,
            ),
            color = Color.White,
            modifier = Modifier.weight(1f).graphicsLayer { alpha = fade },
        )
        SettingsSwitch(
            checked = shown,
            onCheckedChange = if (enabled) onShownChange else null,
            enabled = enabled,
        )
    }
}

@Composable
private fun GestureSection() {
    val (swipeOn, setSwipeOn) = rememberPreference(SwipeToSongKey, true)
    val (right, setRight) = rememberEnumPreference(CustomizePrefs.SwipeRight, DefaultSwipeRight)
    val (left, setLeft) = rememberEnumPreference(CustomizePrefs.SwipeLeft, DefaultSwipeLeft)
    Column {
        Text(text = "Gesture", style = SectionTitleStyle, color = Color.White)
        Spacer(Modifier.height(14.dp))
        SwipeCard("Swipe right", "Slide a song in any list to the right", toRight = true, action = right, enabled = swipeOn, onPick = setRight)
        Spacer(Modifier.height(14.dp))
        SwipeCard("Swipe left", "Slide a song in any list to the left", toRight = false, action = left, enabled = swipeOn, onPick = setLeft)
        Spacer(Modifier.height(14.dp))
        PlayerGestureCard(swipeOn, setSwipeOn)
    }
}

@Composable
private fun LabCard(content: @Composable ColumnScope.() -> Unit) {
    val rim = remember {
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.14f), Color.White.copy(alpha = 0.04f)))
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(CardFill)
            .border(0.5.dp, rim, RoundedCornerShape(20.dp))
            .padding(CardPadding),
        content = content,
    )
}

@Composable
private fun SwipeCard(
    title: String,
    subtitle: String,
    toRight: Boolean,
    action: SongSwipeAction,
    enabled: Boolean,
    onPick: (SongSwipeAction) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val dim by animateFloatAsState(if (enabled) 1f else 0.45f, tween(200), label = "swipeCardDim")
    LabCard {
        Column(Modifier.graphicsLayer { alpha = dim }) {
            Text(title, style = SwipeTitleStyle, color = Color.White)
            Text(subtitle, style = SwipeSubtitleStyle, color = Secondary, modifier = Modifier.padding(top = 2.dp))
            Spacer(Modifier.height(20.dp))
            SwipePreview(action, toRight, enabled = enabled, Modifier.bleedHorizontally(CardPadding))
            Spacer(Modifier.height(20.dp))
            ActionDropdown(action, open, enabled) { open = !open }
            AnimatedVisibility(
                visible = open && enabled,
                enter = expandVertically(spring(dampingRatio = 0.9f, stiffness = 380f)) + fadeIn(),
                exit = shrinkVertically(spring(dampingRatio = 1f, stiffness = 500f)) + fadeOut(),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 10.dp)) {
                    SongSwipeAction.entries.forEach { option ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .clip(RoundedCornerShape(24.dp))
                                .background(RowFill)
                                .clickable {
                                    onPick(option)
                                    open = false
                                }
                                .padding(horizontal = 14.dp),
                        ) {
                            ActionOptionBadge(option)
                            Text(
                                option.title,
                                fontFamily = InterText,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.sp,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(start = 12.dp),
                            )
                            if (option == action) {
                                Icon(painterResource(R.drawable.check), contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActionDropdown(action: SongSwipeAction, open: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val turn by animateFloatAsState(if (open) 180f else 0f, spring(dampingRatio = 0.8f, stiffness = 420f), label = "dropdownTurn")
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(RowFill)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp),
    ) {
        ActionOptionBadge(action)
        Crossfade(targetState = action, animationSpec = tween(180), modifier = Modifier.weight(1f), label = "swipeAction") { shown ->
            Text(
                shown.title,
                fontFamily = InterText,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
                letterSpacing = (-0.01).em,
                color = Color.White,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Icon(
            imageVector = androidx.compose.material.icons.Icons.Rounded.KeyboardArrowDown,
            contentDescription = null,
            tint = Secondary,
            modifier = Modifier.size(20.dp).graphicsLayer { rotationZ = turn },
        )
    }
}

@Composable
private fun ActionOptionBadge(action: SongSwipeAction) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(action.color.copy(alpha = 0.22f)),
    ) {
        Icon(painter = painterResource(action.icon), contentDescription = null, tint = action.color, modifier = Modifier.size(16.dp))
    }
}

@Composable
private fun PlayerGestureCard(swipeOn: Boolean, setSwipeOn: (Boolean) -> Unit) {
    val (anywhere, setAnywhere) = rememberPreference(CustomizePrefs.SwipeDownAnywhere, true)
    LabCard {
        Text("Player", style = SwipeTitleStyle, color = Color.White)
        Text("How the open player answers your swipes", style = SwipeSubtitleStyle, color = Secondary, modifier = Modifier.padding(top = 2.dp))
        Spacer(Modifier.height(14.dp))
        GestureToggleRow("Swipe down anywhere to close", "Otherwise only from the top of the player and its cover", anywhere, setAnywhere)
        GestureToggleRow("Swipe songs in lists", "Off, a song row only taps and holds", swipeOn, setSwipeOn)
    }
}

@Composable
private fun GestureToggleRow(title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 6.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontFamily = InterText, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = Color.White)
            Text(subtitle, fontFamily = InterText, fontWeight = FontWeight.Medium, fontSize = 12.sp, color = Secondary, modifier = Modifier.padding(top = 2.dp))
        }
        Spacer(Modifier.width(12.dp))
        SettingsSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

private const val LoopSeconds = 4f
private const val RestSeconds = 0.5f
private const val PullSeconds = 0.9f
private const val HoldUntil = 3f
private const val ReturnSeconds = 0.7f
private val SwipeRowHeight = 60.dp
private val SlabInset = 6.dp

private fun pullAt(seconds: Float): Float {
    val t = seconds.mod(LoopSeconds)
    return when {
        t < RestSeconds -> 0f
        t < RestSeconds + PullSeconds -> FastOutSlowInEasing.transform((t - RestSeconds) / PullSeconds)
        t < HoldUntil -> 1f
        t < HoldUntil + ReturnSeconds -> 1f - FastOutSlowInEasing.transform((t - HoldUntil) / ReturnSeconds)
        else -> 0f
    }
}

@Composable
private fun loopSeconds(periodSeconds: Float, active: Boolean = true): () -> Float {
    val covered = LocalPageCovered.current.value
    val reduceMotion = rememberReducedMotion()
    if (covered || !active || reduceMotion) return { if (!active) 0f else 1.4f }
    val infinite = rememberInfiniteTransition(label = "customiseLoop")
    val t = infinite.animateFloat(
        initialValue = 0f,
        targetValue = periodSeconds,
        animationSpec = infiniteRepeatable(tween((periodSeconds * 1000).roundToInt(), easing = LinearEasing)),
        label = "customiseLoopTime",
    )
    return { t.value }
}

@Composable
private fun SwipePreview(action: SongSwipeAction, toRight: Boolean, enabled: Boolean = true, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val time = loopSeconds(LoopSeconds, active = enabled)
    var width by remember { mutableIntStateOf(0) }
    val line = (width * 0.42f).coerceIn(with(density) { 150.dp.toPx() }, with(density) { 200.dp.toPx() })
    val pull = { pullAt(time()) }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(SwipeRowHeight)
            .onSizeChanged { width = it.width },
    ) {
        SwipeDemoPill(action, toRight, pull, line, Modifier.fillMaxSize())
        SampleRow(Modifier.graphicsLayer { translationX = (if (toRight) 1f else -1f) * pull() * line })
    }
}

@Composable
private fun SwipeDemoPill(action: SongSwipeAction, atStart: Boolean, pull: () -> Float, line: Float, modifier: Modifier) {
    val icon = painterResource(action.icon)
    val label = action.pill
    val density = LocalDensity.current
    val inset = with(density) { (SlabInset + 4.dp).toPx() }
    val labelRoom = with(density) { 104.dp.toPx() }
    Box(
        modifier.drawBehind {
            val p = pull()
            val w = (p * line - inset * 1.6f).coerceAtLeast(0f)
            if (w <= 0f) return@drawBehind
            val h = size.height * 0.68f
            val top = (size.height - h) / 2f
            val left = if (atStart) inset else size.width - inset - w
            val armed = p >= 0.999f
            drawRoundRect(
                color = if (armed) action.color else Color.White.copy(alpha = 0.16f),
                topLeft = Offset(left, top),
                size = Size(w, h),
                cornerRadius = CornerRadius(h / 2f),
            )
        },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .align(if (atStart) Alignment.CenterStart else Alignment.CenterEnd)
                .padding(horizontal = SlabInset + 16.dp)
                .graphicsLayer {
                    val p = pull()
                    alpha = ((p * line - labelRoom * 0.5f) / (labelRoom * 0.5f)).coerceIn(0f, 1f)
                },
        ) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
            Text(label, fontFamily = InterText, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = Color.White, maxLines = 1, modifier = Modifier.padding(start = 6.dp))
        }
    }
}

@Composable
private fun SampleRow(modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxSize()
            .drawBehind {
                val inset = SlabInset.toPx()
                drawRoundRect(
                    color = Color(0xFF2E2E31),
                    topLeft = Offset(inset, 0f),
                    size = Size(size.width - inset * 2f, size.height),
                    cornerRadius = CornerRadius(size.height / 2f),
                )
            }
            .padding(horizontal = SlabInset + 10.dp),
    ) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(11.dp)).background(Color.White.copy(alpha = 0.14f)))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Box(Modifier.fillMaxWidth(0.55f).height(8.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.22f)))
            Box(Modifier.fillMaxWidth(0.32f).height(8.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.13f)))
        }
        Spacer(Modifier.width(12.dp))
        Box(Modifier.size(26.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.5f)))
    }
}

private fun scaledRadius(coverRadius: Dp, scale: Float): Dp = (coverRadius * scale).coerceIn(0.dp, 14.dp)

@Composable
private fun Bar(width: Dp, height: Dp, color: Color = Ink) {
    Box(Modifier.size(width, height).background(color, Pill))
}

@Composable
private fun TitleBars(modifier: Modifier = Modifier) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = modifier) {
        Bar(42.dp, 4.5.dp)
        Bar(30.dp, 4.5.dp)
    }
}

@Composable
private fun PlaylistStylePreview(style: PlaylistStyle, coverRadius: Dp) {
    when (style) {
        PlaylistStyle.Flow -> Box(Modifier.fillMaxSize()) {
            PreviewArtwork(Modifier.fillMaxSize(), RoundedCornerShape(0.dp))
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, FrameFill.copy(alpha = 0.85f)))))
            TitleBars(Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = 38.dp))
        }
        PlaylistStyle.Classic -> Column(Modifier.fillMaxSize().background(SoftArtFill).padding(top = 14.dp)) {
            PreviewArtwork(
                shape = RoundedCornerShape(scaledRadius(coverRadius, 0.28f)),
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .size(78.dp),
            )
            Spacer(Modifier.height(10.dp))
            TitleBars(Modifier.padding(start = 12.dp))
        }
        PlaylistStyle.Minimal -> Column(Modifier.fillMaxSize().padding(start = 12.dp, end = 12.dp, top = 16.dp)) {
            Bar(56.dp, 7.dp)
            Spacer(Modifier.height(5.dp))
            Bar(26.dp, 8.dp)
            Spacer(Modifier.height(12.dp))
            repeat(4) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PreviewArtwork(Modifier.size(16.dp), RoundedCornerShape(scaledRadius(coverRadius, 0.12f)))
                    Spacer(Modifier.width(6.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Bar(48.dp, 4.dp)
                        Bar(30.dp, 3.dp, BoneDim)
                    }
                }
                Spacer(Modifier.height(7.dp))
            }
        }
    }
}

@Composable
private fun HomePreview(style: HomeStyle, coverRadius: Dp) {
    val radius = RoundedCornerShape(scaledRadius(coverRadius, 0.2f))
    when (style) {
        HomeStyle.Hero -> Column(Modifier.fillMaxSize()) {
            HomeShowcaseHeroPreview(
                Modifier.fillMaxWidth().height(108.dp),
                LocalPreviewTitle.current,
                LocalPreviewArtist.current.ifBlank { "Shiny Music" },
                immersive = true,
            )
            Spacer(Modifier.height(10.dp))
            Shelf(radius, Modifier.padding(start = 12.dp))
        }
        HomeStyle.Poster -> Column(Modifier.fillMaxSize()) {
            HomeShowcaseHeroPreview(
                Modifier.fillMaxWidth().height(108.dp),
                LocalPreviewTitle.current,
                LocalPreviewArtist.current.ifBlank { "Shiny Music" },
                immersive = false,
            )
            Spacer(Modifier.height(10.dp))
            Shelf(radius, Modifier.padding(start = 12.dp))
        }
        HomeStyle.ListenNow -> Column(Modifier.fillMaxSize().padding(start = 12.dp, end = 10.dp, top = 16.dp)) {
            Bar(62.dp, 6.dp)
            Spacer(Modifier.height(9.dp))
            repeat(3) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Box(Modifier.size(22.dp).background(Bone, radius))
                    Spacer(Modifier.width(6.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.weight(1f)) {
                        Bar(52.dp, 4.dp)
                        Bar(24.dp, 3.dp, BoneDim)
                    }
                    Box(Modifier.size(7.dp).background(Bone, CircleShape))
                }
                Spacer(Modifier.height(7.dp))
            }
            Spacer(Modifier.height(4.dp))
            Bar(44.dp, 5.dp)
            Spacer(Modifier.height(6.dp))
            Shelf(radius)
        }
        HomeStyle.HopIn -> Column(Modifier.fillMaxSize().padding(start = 10.dp, end = 10.dp, top = 16.dp)) {
            Bar(34.dp, 6.dp)
            Spacer(Modifier.height(9.dp))
            repeat(2) {
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
                    repeat(2) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f).height(24.dp).clip(radius).background(BoneDim),
                        ) {
                            Box(Modifier.size(24.dp).background(Bone))
                            Spacer(Modifier.width(4.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Bar(18.dp, 3.5.dp)
                                Bar(12.dp, 3.dp, BoneDim)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(5.dp))
            }
            Spacer(Modifier.height(6.dp))
            Bar(44.dp, 5.dp)
            Spacer(Modifier.height(6.dp))
            Shelf(radius)
        }
    }
}

@Composable
private fun SongListStylePreview(style: SongListStyle, coverRadius: Dp) {
    val radius = RoundedCornerShape(scaledRadius(coverRadius, 0.2f))
    when (style) {
        SongListStyle.List -> Column(Modifier.fillMaxSize().padding(start = 12.dp, end = 10.dp, top = 16.dp)) {
            Bar(48.dp, 6.dp)
            Spacer(Modifier.height(10.dp))
            repeat(5) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    PreviewArtwork(Modifier.size(20.dp), radius)
                    Spacer(Modifier.width(6.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Bar(56.dp, 4.dp)
                        Bar(28.dp, 3.dp, BoneDim)
                    }
                }
                Spacer(Modifier.height(7.dp))
            }
        }
        SongListStyle.Stack -> Box(Modifier.fillMaxSize()) {
            val cards = listOf(
                Triple(Color(0xFF5A4A3A), 0.80f, 6.dp),
                Triple(Color(0xFF6B4A2E), 0.87f, 22.dp),
                Triple(Color(0xFF2E3F78), 0.94f, 38.dp),
            )
            cards.forEach { (fill, scale, top) ->
                StackPreviewCard(fill, scale, top, 40.dp)
            }
            Box(Modifier.align(Alignment.TopCenter).padding(top = 132.dp)) {
                StackPreviewCard(Color(0xFF6E2F2C), 0.94f, 0.dp, 36.dp)
            }
            StackPreviewCard(Color(0xFF6A5E1C), 1f, 56.dp, 74.dp, focused = true)
        }
        SongListStyle.Spiral -> Box(Modifier.fillMaxSize().padding(top = 14.dp), contentAlignment = Alignment.TopCenter) {
            SpiralPreviewPills.asReversed().forEachIndexed { revIdx, pill ->
                val idx = SpiralPreviewPills.lastIndex - revIdx
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .padding(top = pill.topDp)
                        .graphicsLayer {
                            translationX = pill.xOffDp * density
                            scaleX = pill.scale
                            scaleY = pill.scale
                            rotationZ = pill.rot
                            alpha = pill.alpha
                        }
                        .width(82.dp)
                        .height(20.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(pill.fill)
                        .padding(horizontal = 3.dp),
                ) {
                    Box(Modifier.size(13.dp).clip(RoundedCornerShape(3.dp)).background(ArtLight))
                    Spacer(Modifier.width(4.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Bar(32.dp, 3.dp)
                        Bar(20.dp, 2.dp, Color.White.copy(alpha = 0.55f))
                    }
                }
            }
        }
    }
}

@Composable
private fun StackPreviewCard(fill: Color, scale: Float, top: Dp, height: Dp, focused: Boolean = false) {
    Box(
        Modifier
            .padding(top = top)
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)
            }
            .height(height)
            .clip(RoundedCornerShape(9.dp))
            .background(fill),
    ) {
        Column(Modifier.padding(start = 8.dp, top = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Bar(if (focused) 40.dp else 32.dp, if (focused) 6.dp else 5.dp)
            if (focused) Bar(26.dp, 3.5.dp, Color.White.copy(alpha = 0.5f))
        }
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .padding(top = if (focused) 12.dp else 8.dp, end = 7.dp)
                .size(if (focused) 46.dp else 40.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(ArtLight),
        )
    }
}

@Composable
private fun Shelf(shape: RoundedCornerShape, modifier: Modifier = Modifier) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = modifier) {
        repeat(3) { Box(Modifier.size(34.dp).background(Bone, shape)) }
    }
}

@Composable
private fun BlurLivePreview(on: Boolean, progressive: Boolean, quality: BlurQuality, strength: Float) {
    val radius = if (on) (strength * (if (quality == BlurQuality.Low) 0.3f else 0.5f)).dp else 0.dp
    Box(Modifier.fillMaxSize()) {
        BlurPreviewPage(Modifier.fillMaxSize())
        Box(
            Modifier
                .fillMaxWidth()
                .height(40.dp)
                .clip(RoundedCornerShape(0.dp)),
        ) {
            BlurPreviewPage(
                Modifier
                    .fillMaxWidth()
                    .height(200.dp)
                    .graphicsLayer {
                        val r = radius.toPx()
                        renderEffect = if (r > 0f) BlurEffectCache.get(r) else null
                    },
            )
            Box(
                Modifier.fillMaxSize().background(
                    if (!on) {
                        SolidColor(FrameFill)
                    } else if (progressive) {
                        Brush.verticalGradient(listOf(FrameFill.copy(alpha = 0.55f), Color.Transparent))
                    } else {
                        SolidColor(Color.Black.copy(alpha = 0.18f))
                    },
                ),
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(start = 9.dp, end = 9.dp, top = 13.dp),
        ) {
            Box(Modifier.size(13.dp).background(Ink.copy(alpha = 0.7f), CircleShape))
            Spacer(Modifier.weight(1f))
            Bar(16.dp, 4.dp, Ink.copy(alpha = 0.7f))
        }
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 26.dp)
                .size(width = 80.dp, height = 20.dp)
                .clip(Pill)
                .background(if (on) Color.White.copy(alpha = 0.22f) else Color(0xFF3A3A3C)),
        )
    }
}

@Composable
private fun BlurPreviewPage(modifier: Modifier) {
    Canvas(modifier) {
        drawRect(FrameFill)
        val side = 9.dp.toPx()
        drawRoundRect(
            brush = PreviewArt,
            topLeft = Offset(side, 6.dp.toPx()),
            size = Size(size.width - side * 2, 64.dp.toPx()),
            cornerRadius = CornerRadius(8.dp.toPx()),
        )
        var y = 78.dp.toPx()
        repeat(4) { row ->
            drawRoundRect(
                brush = if (row == 3) PreviewTile else SolidColor(Bone),
                topLeft = Offset(side, y),
                size = Size(14.dp.toPx(), 14.dp.toPx()),
                cornerRadius = CornerRadius(3.dp.toPx()),
            )
            drawRoundRect(
                color = Ink.copy(alpha = 0.6f),
                topLeft = Offset(side + 19.dp.toPx(), y + 2.dp.toPx()),
                size = Size(38.dp.toPx(), 4.dp.toPx()),
                cornerRadius = CornerRadius(2.dp.toPx()),
            )
            drawRoundRect(
                color = BoneDim,
                topLeft = Offset(side + 19.dp.toPx(), y + 8.dp.toPx()),
                size = Size(24.dp.toPx(), 3.dp.toPx()),
                cornerRadius = CornerRadius(1.5f.dp.toPx()),
            )
            y += 20.dp.toPx()
        }
    }
}

@Composable
private fun ElementBlurPreview(on: Boolean) {
    val reduceMotion = rememberReducedMotion()
    val focus = remember { Animatable(if (reduceMotion) 1f else 0f) }
    val blurOn by rememberUpdatedState(on)
    val covered by LocalPageCovered.current
    LaunchedEffect(covered, reduceMotion) {
        if (covered || reduceMotion) {
            focus.snapTo(1f)
            return@LaunchedEffect
        }
        while (true) {
            focus.animateTo(1f, tween(700, easing = FastOutSlowInEasing))
            delay(900)
            focus.animateTo(0f, tween(700, easing = FastOutSlowInEasing))
            delay(500)
        }
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .offset(y = (-14).dp)
                .size(64.dp)
                .graphicsLayer {
                    val f = focus.value
                    val zoom = 0.62f + 0.38f * f
                    scaleX = zoom
                    scaleY = zoom
                    alpha = 0.35f + 0.65f * f
                    val r = (1f - f) * 10.dp.toPx()
                    renderEffect = if (blurOn && r > 0.5f) BlurEffectCache.get(r) else null
                }
                .drawBehind { drawCircle(Color.White, radius = 13.dp.toPx()) },
        )
    }
}

@Composable
private fun AnimationPreview(enabled: Boolean) {
    val travel = remember { Animatable(0f) }
    val covered by LocalPageCovered.current
    LaunchedEffect(enabled, covered) {
        if (covered) return@LaunchedEffect
        var target = if (travel.value > 0.5f) 0f else 1f
        while (true) {
            if (enabled) travel.animateTo(target, spring(dampingRatio = 0.85f, stiffness = 360f)) else travel.snapTo(target)
            delay(750)
            target = 1f - target
        }
    }
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .align(Alignment.Center)
                .offset(y = (-14).dp)
                .padding(horizontal = 16.dp)
                .fillMaxWidth()
                .height(2.dp)
                .background(BoneDim, CircleShape),
        )
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .offset {
                    val span = (PreviewWidth - 20.dp - 26.dp).toPx()
                    IntOffset((10.dp.toPx() + travel.value * span).roundToInt(), (-14).dp.roundToPx())
                }
                .size(26.dp)
                .background(Color.White, CircleShape),
        )
    }
}

private data class SpiralPreviewPill(
    val fill: Color,
    val scale: Float,
    val topDp: Dp,
    val rot: Float,
    val xOffDp: Float,
    val alpha: Float,
)

private val SpiralPreviewPills = listOf(
    Triple(Color(0xFFB5A465), 1.00f, 0.dp to (-5f)),
    Triple(Color(0xFF9C82BA), 0.90f, 18.dp to 2f),
    Triple(Color(0xFFC68A6E), 0.81f, 34.dp to 6f),
    Triple(Color(0xFF839B73), 0.72f, 48.dp to 4f),
    Triple(Color(0xFF4764C8), 0.63f, 61.dp to (-4f)),
    Triple(Color(0xFF4E8377), 0.54f, 73.dp to (-7f)),
    Triple(Color(0xFF6B4C7C), 0.45f, 84.dp to (-3f)),
    Triple(Color(0xFF3E4452), 0.36f, 94.dp to 3f),
).mapIndexed { idx, (fill, scale, pos) ->
    SpiralPreviewPill(
        fill = fill,
        scale = scale,
        topDp = pos.first,
        rot = pos.second,
        xOffDp = kotlin.math.sin(idx * 0.62 - 0.3).toFloat() * 10f,
        alpha = (1f - idx * 0.08f).coerceIn(0.3f, 1f),
    )
}

private data class PreviewLinePhase(val active: Boolean, val past: Boolean, val lit: Int)

private val PreviewLines = listOf(
    Triple(0f, 1.6f, "if i am a stone"),
    Triple(1.7f, 3.7f, "would you still love me?"),
    Triple(3.9f, 6.4f, "of course, what do you mean my love"),
)
private const val LyricsLoop = 7.4f

@Composable
private fun LyricsLivePreview(style: LyricsStyle) {
    val time = loopSeconds(LyricsLoop)
    Column(
        Modifier.fillMaxSize().padding(start = 10.dp, end = 8.dp, top = 16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        PreviewLines.forEachIndexed { index, (start, end, text) ->
            LyricPreviewLine(style, index, start, end, text, time, alignEnd = index == 2)
        }
    }
}

@Composable
private fun LyricPreviewLine(style: LyricsStyle, index: Int, start: Float, end: Float, text: String, time: () -> Float, alignEnd: Boolean) {
    val words = remember(text) { text.split(' ') }
    val phase by remember(style.words, start, end, words.size) {
        derivedStateOf {
            val now = time()
            val active = now >= start && now < end + 0.15f
            val past = now >= end + 0.15f
            val progress = ((now - start) / (end - start)).coerceIn(0f, 1f)
            val lit = if (style.words) (progress * words.size).toInt().coerceIn(0, words.size) else if (now >= start) words.size else 0
            PreviewLinePhase(active, past, lit)
        }
    }
    val lift by animateFloatAsState(if (phase.active) 1f else 0f, spring(dampingRatio = 0.8f, stiffness = 300f), label = "lyricLift")
    val delayPx = if (style.cascade) index * 2f else 0f
    val annotated = remember(words, phase, style.glow, style.rise) {
        buildAnnotatedString {
            words.forEachIndexed { i, word ->
                val on = phase.active && i < phase.lit
                withStyle(
                    SpanStyle(
                        color = when {
                            on -> Color.White
                            phase.past -> Color.White.copy(alpha = 0.3f)
                            else -> Color.White.copy(alpha = 0.32f)
                        },
                        shadow = if (on && style.glow) Shadow(Color.White.copy(alpha = 0.8f), blurRadius = 10f) else null,
                        baselineShift = if (on && style.rise) androidx.compose.ui.text.style.BaselineShift(0.08f) else null,
                    ),
                ) { append(word) }
                if (i < words.lastIndex) append(' ')
            }
        }
    }
    Text(
        text = annotated,
        fontFamily = InterDisplay,
        fontWeight = FontWeight.Bold,
        fontSize = 12.sp,
        lineHeight = 13.sp,
        letterSpacing = (-0.03).em,
        textAlign = if (alignEnd) TextAlign.End else TextAlign.Start,
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                val s = 0.94f + 0.06f * lift
                scaleX = s
                scaleY = s
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(if (alignEnd) 1f else 0f, 0.5f)
                translationY = (1f - lift) * delayPx
            },
    )
}

@Composable
private fun StatusBarPreview(shown: Boolean) {
    val reduceMotion = rememberReducedMotion()
    val visible by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = if (reduceMotion) snap() else tween(220),
        label = "statusBarPreview",
    )
    Column(Modifier.fillMaxSize()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
                .padding(horizontal = 10.dp)
                .graphicsLayer {
                    alpha = visible
                    translationY = -(1f - visible) * 8.dp.toPx()
                },
        ) {
            Bar(18.dp, 5.dp)
            Spacer(Modifier.weight(1f))
            repeat(3) { Box(Modifier.padding(start = 2.5.dp).size(4.dp).background(Ink, CircleShape)) }
        }
        PreviewArtwork(
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier
                .padding(horizontal = 10.dp)
                .fillMaxWidth()
                .height(72.dp),
        )
        Spacer(Modifier.height(10.dp))
        TitleBars(Modifier.padding(start = 10.dp))
    }
}

@Composable
private fun NavBarPreview(shown: Boolean) {
    val reduceMotion = rememberReducedMotion()
    val visible by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = if (reduceMotion) snap() else tween(220),
        label = "navBarPreview",
    )
    Spacer(
        Modifier
            .fillMaxSize()
            .drawWithCache {
                val stripHeight = 21.dp.toPx()
                val lip = 2.dp.toPx()
                val strip = Brush.verticalGradient(listOf(Color(0xFF707072), Color(0xFF505052)), startY = 0f, endY = stripHeight)
                val centerY = stripHeight / 2f
                val spacing = 38.dp.toPx()
                val recentsX = size.width / 2f - spacing
                val backX = size.width / 2f + spacing
                val lineHalf = 5.5.dp.toPx()
                val lineGap = 1.9.dp.toPx()
                val lineWidth = 1.dp.toPx()
                val back = Path().apply {
                    moveTo(backX - 4.5.dp.toPx(), centerY)
                    lineTo(backX + 4.5.dp.toPx(), centerY - 5.dp.toPx())
                    lineTo(backX + 4.5.dp.toPx(), centerY + 5.dp.toPx())
                    close()
                }
                val roundedTip = Stroke(width = 1.5.dp.toPx(), join = StrokeJoin.Round)
                onDrawBehind {
                    drawRect(NavPreviewScreen)
                    val shownBy = visible
                    if (shownBy == 0f) return@onDrawBehind
                    translate(top = size.height - stripHeight - lip + (1f - shownBy) * 8.dp.toPx()) {
                        drawRect(strip, size = Size(size.width, stripHeight), alpha = shownBy)
                        drawRect(NavPreviewLip, topLeft = Offset(0f, stripHeight), size = Size(size.width, lip), alpha = shownBy)
                        drawLine(Color.White, Offset(recentsX - lineHalf, centerY - lineGap), Offset(recentsX + lineHalf, centerY - lineGap), strokeWidth = lineWidth, alpha = shownBy)
                        drawLine(Color.White, Offset(recentsX - lineHalf, centerY + lineGap), Offset(recentsX + lineHalf, centerY + lineGap), strokeWidth = lineWidth, alpha = shownBy)
                        drawCircle(NavPreviewIcon, radius = 5.dp.toPx(), center = Offset(size.width / 2f, centerY), alpha = shownBy)
                        drawPath(back, NavPreviewIcon, alpha = shownBy)
                        drawPath(back, NavPreviewIcon, alpha = shownBy, style = roundedTip)
                    }
                }
            },
    )
}

private val StageGround = Color(0xFF0D0D0F)

@Composable
internal fun PlayerStyleShowcase(style: PlayerStyle, rounding: Float, metadata: com.shiny.music.models.MediaMetadata?) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = SettingsCardMargin, vertical = 8.dp)
            .height(216.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(StageGround),
    ) {
        PlayerStage(style, rounding, metadata)
    }
}

@Composable
private fun PlayerStage(style: PlayerStyle, rounding: Float, metadata: com.shiny.music.models.MediaMetadata?) {
    val title = metadata?.title?.takeIf { it.isNotBlank() } ?: "SHINY"
    val artist = metadata?.artists?.joinToString { it.name }?.takeIf { it.isNotBlank() } ?: style.title
    val radius = (14f * rounding / CustomizePrefs.CoverRoundingDefault).coerceIn(0f, 24f).dp
    val immersive = style in setOf(PlayerStyle.Poster, PlayerStyle.PosterRing)
    Box(Modifier.fillMaxSize()) {
        if (immersive) {
            Artwork(
                model = metadata?.thumbnailUrl,
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(0.dp),
                placeholderContent = { PreviewArtwork(Modifier.fillMaxSize(), RoundedCornerShape(0.dp)) },
                hairline = false,
            )
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.12f), Color.Black.copy(alpha = 0.3f), Color.Black.copy(alpha = 0.86f)))))
            Column(Modifier.align(Alignment.BottomStart).padding(22.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(style.title, color = Color.White.copy(alpha = 0.72f), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Text(title, color = Color.White, fontSize = 24.sp, lineHeight = 27.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(artist, color = Color.White.copy(alpha = 0.75f), fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        } else {
            Row(Modifier.fillMaxSize().padding(18.dp), horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(154.dp).clip(RoundedCornerShape(radius)).background(Color(0xFF22242A))) {
                    if (style == PlayerStyle.Turntable) {
                        Box(Modifier.fillMaxSize().background(Color(0xFF09090A), CircleShape).padding(13.dp).clip(CircleShape)) {
                            Artwork(
                                model = metadata?.thumbnailUrl,
                                modifier = Modifier.fillMaxSize(),
                                shape = CircleShape,
                                placeholderContent = { PreviewArtwork(Modifier.fillMaxSize(), CircleShape) },
                                hairline = false,
                            )
                        }
                    } else {
                        Artwork(
                            model = metadata?.thumbnailUrl,
                            modifier = Modifier.fillMaxSize(),
                            shape = RoundedCornerShape(radius),
                            placeholderContent = { PreviewArtwork(Modifier.fillMaxSize(), RoundedCornerShape(radius)) },
                            hairline = false,
                            dissolve = true,
                        )
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                    Text(style.title, color = Color.White.copy(alpha = 0.66f), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(7.dp))
                    Text(title, color = Color.White, fontSize = 20.sp, lineHeight = 23.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(artist, color = Color.White.copy(alpha = 0.68f), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp))
                    Box(Modifier.fillMaxWidth().padding(top = 17.dp).height(2.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.22f))) {
                        Box(Modifier.fillMaxWidth(0.38f).fillMaxSize().background(Liquid.colors.accent, CircleShape))
                    }
                }
            }
        }
    }
}

